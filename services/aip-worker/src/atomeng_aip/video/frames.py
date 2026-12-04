"""FRAME_EXTRACT 처리 흐름 — 저장소 읽기 → 크기 · sha256 · 형식 확인 → ffprobe 상한 → ffmpeg 프레임 → 텔레메트리 → 응답.

계약: modules/aip/contract/frame-extract.openapi.json (POST /internal/v1/video/frames). 영상 본문은 요청에 없고
워커가 저장소에서 읽는다. 임시 파일은 요청이 끝나면 지운다(성공 · 실패 모두).
"""
from __future__ import annotations

import base64
import datetime as dt
import hashlib
import os
import tempfile
from pathlib import Path
from typing import Any, Mapping

from .. import __version__
from . import errors as E
from . import telemetry as T
from .ffmpeg import MAX_FRAME_BYTES, Ffmpeg, jpeg_size
from .store import VideoStore, check_ref, free_bytes

#: mp4 위치 태그(녹화 시작 위치)를 붙이는 프레임 — 녹화 시작 1초 안의 프레임만(그 뒤는 ERP 가 비행 기록으로 보간)
MP4_LOCATION_MAX_T_MS = 1000
_HASH_CHUNK = 1024 * 1024
_MAGIC_BOXES = (b"ftyp",)


def extract(req: Mapping[str, Any], store: VideoStore | None, ff: Ffmpeg, allowed: frozenset[str],
            tmp_root: str | None = None) -> dict[str, Any]:
    """검증된 요청(dict, FrameExtractRequest.model_dump()) → 응답 dict(FrameExtractResponse 모양)."""
    video = req["video"]
    bucket, key, size, sha = video["bucket"], video["objectKey"], int(video["sizeBytes"]), video["sha256"]
    check_ref(bucket, key, allowed)
    if store is None:
        raise E.unavailable(E.STORE_NOT_CONFIGURED, "영상 저장소 미설정", "ATOM_AIP_VIDEO_STORE=s3|local")
    ff._require()   # ffmpeg 가 없으면 내려받기 전에 503
    if size > ff.limits.max_video_bytes:
        raise E.bad(E.LIMIT_EXCEEDED, "영상 크기 상한 초과", f"{size} > {ff.limits.max_video_bytes} 바이트")
    root = tmp_root or os.environ.get("ATOM_AIP_TMPDIR") or None
    with tempfile.TemporaryDirectory(prefix="aip-frames-", dir=root) as td:
        work = Path(td)
        os.chmod(work, 0o700)
        need = size + 64 * 1024 * 1024 + int(req["maxFrames"]) * 2 * 1024 * 1024
        if free_bytes(work) < need:
            raise E.unavailable(E.TEMP_DISK, "임시 디스크 공간 부족", f"필요 {need} 바이트")
        src = work / "input"
        got = store.fetch(bucket, key, size, src)
        if got != size:
            raise E.bad(E.SIZE_MISMATCH, "영상 크기가 요청 sizeBytes 와 다르다", f"저장소 {got} · 요청 {size}")
        if _sha256_file(src) != sha:
            raise E.bad(E.SHA256_MISMATCH, "영상 sha256 이 요청과 다르다", None)
        with open(src, "rb") as f:
            head = f.read(12)
        if len(head) < 8 or head[4:8] not in _MAGIC_BOXES:
            raise E.bad(E.NOT_MP4, "mp4 · mov 형식이 아니다(ftyp 없음)", None)
        probe = ff.probe(src, work)
        mode = req.get("mode") or "INTERVAL"
        extracted, expr = ff.frames(src, work, int(req["everyMs"]), int(req["maxFrames"]), int(req["maxWidth"]),
                                    mode, float(req.get("sceneThreshold") or 0.3))
        cues: list[T.Cue] = []
        if probe.subtitle_index is not None:
            text = ff.subtitles(src, work, probe.subtitle_index)
            cues = T.parse_srt(text) if text else []
        has_srt = any(c.fix is not None for c in cues)
        start_fix = None if has_srt else T.parse_iso6709(probe.location)
        telemetry = "SRT" if has_srt else ("MP4_META" if start_fix else "NONE")
        frames: list[dict[str, Any]] = []
        total = 0
        for i, x in enumerate(extracted):
            data = x.path.read_bytes()
            if len(data) > MAX_FRAME_BYTES:
                raise E.bad(E.LIMIT_EXCEEDED, "프레임 크기 상한 초과", f"프레임 {i}: {len(data)} 바이트")
            dims = jpeg_size(data)
            if dims is None:
                raise E.bad(E.DECODE_FAILED, "ffmpeg 출력이 JPEG 가 아니다", f"프레임 {i}")
            b64 = base64.b64encode(data).decode("ascii")
            total += len(b64)
            if total > ff.limits.max_total_bytes:
                raise E.bad(E.RESPONSE_TOO_LARGE, "응답 크기 상한 초과",
                            f"{ff.limits.max_total_bytes} 바이트 — maxWidth 또는 maxFrames 를 줄인다")
            fr: dict[str, Any] = {"index": i, "tMs": x.t_ms, "width": dims[0], "height": dims[1],
                                  "sha256": hashlib.sha256(data).hexdigest(), "imageB64": b64}
            fix: T.Fix | None = None
            if has_srt:
                cue = T.cue_at(cues, x.t_ms)
                if cue is not None:
                    fix = cue.fix
                    if cue.stamp:
                        fr["telemetryTime"] = cue.stamp
            elif start_fix is not None and x.t_ms <= MP4_LOCATION_MAX_T_MS:
                fix = start_fix
            if fix is not None:
                g: dict[str, Any] = {"lat": round(fix.lat, 7), "lng": round(fix.lng, 7)}
                if fix.alt_m is not None:
                    g["altM"] = round(fix.alt_m, 2)
                fr["gps"] = g
            frames.append(fr)
    meta: dict[str, Any] = {"durationMs": probe.duration_ms, "width": probe.width, "height": probe.height,
                            "codec": probe.codec, "telemetry": telemetry}
    if probe.fps is not None:
        meta["fps"] = probe.fps
    rec = _recorded_at(probe.creation_time)
    if rec:
        meta["recordedAt"] = rec
    return {
        "jobId": str(req["jobId"]),
        "video": meta,
        "frames": frames,
        "provenance": {"tool": ff.version(), "worker": f"atomeng-aip {__version__}", "mode": mode,
                       "select": expr, "telemetrySource": telemetry, "sha256Verified": True},
    }


def _sha256_file(p: Path) -> str:
    h = hashlib.sha256()
    with open(p, "rb") as f:
        for chunk in iter(lambda: f.read(_HASH_CHUNK), b""):
            h.update(chunk)
    return h.hexdigest()


def _recorded_at(tag: str | None) -> str | None:
    """컨테이너 creation_time(UTC 표기) → ISO-8601 UTC 'Z'. 비었거나 2000년 이전(기본값 1970 · 1904)이면 None."""
    if not tag:
        return None
    try:
        t = dt.datetime.fromisoformat(tag.replace("Z", "+00:00"))
    except ValueError:
        return None
    if t.tzinfo is None:
        t = t.replace(tzinfo=dt.timezone.utc)
    if t.year < 2000:
        return None
    return t.astimezone(dt.timezone.utc).strftime("%Y-%m-%dT%H:%M:%S.%f")[:-3] + "Z"
