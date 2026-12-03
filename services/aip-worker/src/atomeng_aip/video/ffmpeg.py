"""ffmpeg · ffprobe 호출 — subprocess(셸 없음) + 시간 · 메모리 · 파일 크기 상한 + 악성 입력 방어.

방어:
- 입력 옵션 ``-protocol_whitelist file -f mov`` — 로컬 파일 프로토콜만, 데무서는 mov/mp4 고정(HLS · concat 재생목록으로
  다른 파일 · 네트워크를 여는 공격을 막는다). mov 데무서의 외부 참조(drefs)는 ffmpeg 기본값(끔) 그대로.
- 디코딩 전에 ffprobe 로 코덱 허용 목록 · 해상도 · 길이를 확인한다(넘으면 422).
- 자식 프로세스: 새 세션(시간 초과 때 그룹째 종료), ``prlimit`` 으로 RLIMIT_AS(메모리) · RLIMIT_FSIZE(파일 1개 크기,
  stderr 기록 파일 포함) · RLIMIT_CPU(워커가 죽어 고아가 된 자식도 끊김), ``-threads`` · ``-filter_threads`` ·
  ``-max_alloc`` 제한, stdin 닫음(``-nostdin``).
- 자식 환경은 새로 만든다(child_env) — 워커 비밀을 넘기지 않고, 수치 라이브러리 스레드를 1개로 둔다.
- 실측(2026-12-03, ffmpeg 6.1.1): 메모리 상한 2 GB 에서 OpenBLAS 스레드 만들기가 실패하면 ffprobe 가 끝나지 않고 CPU 를
  썼다(OPENBLAS_NUM_THREADS=1 로 해결). 시간 상한(ATOM_AIP_FFMPEG_TIMEOUT_SEC)은 이런 멈춤도 끊는다(tests/test_video_api.py).
- 출력은 임시 폴더 안의 번호 붙은 JPEG 만(``-f image2``), 오류 메시지에서 임시 경로는 ``<input>`` 으로 바꾼다.

환경변수(기본값): ATOM_AIP_FFMPEG(ffmpeg) · ATOM_AIP_FFPROBE(ffprobe) · ATOM_AIP_FFMPEG_TIMEOUT_SEC(300) ·
ATOM_AIP_FFMPEG_MAX_MEM_MB(2048) · ATOM_AIP_FFMPEG_THREADS(2) · ATOM_AIP_VIDEO_MAX_BYTES(1073741824 = ERP 업로드 상한) ·
ATOM_AIP_VIDEO_MAX_DURATION_SEC(14400) · ATOM_AIP_VIDEO_MAX_PIXELS(33177600 = 7680×4320) ·
ATOM_AIP_VIDEO_CODECS(h264,hevc,mpeg4,av1,vp9,prores,mjpeg) · ATOM_AIP_FRAMES_MAX_TOTAL_BYTES(268435456)
"""
from __future__ import annotations

import json
import os
import re
import resource
import shutil
import signal
import subprocess
import sys
from dataclasses import dataclass, field
from pathlib import Path
from typing import Mapping

from . import errors as E

MAX_FRAME_BYTES = 15 * 1024 * 1024   # 계약: JPEG 최대 15MB(ERP DroneFrameStep 와 같은 값)
_SHOWINFO = re.compile(r"Parsed_showinfo_\d+ .*?\bn:\s*(\d+)\s+pts:\s*(-?\d+)\s+pts_time:(-?[0-9.eE+-]+)")
_VERSION = re.compile(r"^ffmpeg version (\S+)")


@dataclass(frozen=True)
class Limits:
    timeout_sec: float = 300.0
    max_mem_mb: int = 2048
    threads: int = 2
    max_video_bytes: int = 1 << 30
    max_duration_sec: float = 4 * 3600.0
    max_pixels: int = 7680 * 4320
    max_total_bytes: int = 256 * 1024 * 1024
    codecs: frozenset[str] = field(default_factory=lambda: frozenset(
        {"h264", "hevc", "mpeg4", "av1", "vp9", "prores", "mjpeg"}))

    @classmethod
    def from_env(cls, env: Mapping[str, str] = os.environ) -> "Limits":
        d = cls()
        codecs = env.get("ATOM_AIP_VIDEO_CODECS")
        return cls(
            timeout_sec=float(env.get("ATOM_AIP_FFMPEG_TIMEOUT_SEC", d.timeout_sec)),
            max_mem_mb=int(env.get("ATOM_AIP_FFMPEG_MAX_MEM_MB", d.max_mem_mb)),
            threads=int(env.get("ATOM_AIP_FFMPEG_THREADS", d.threads)),
            max_video_bytes=int(env.get("ATOM_AIP_VIDEO_MAX_BYTES", d.max_video_bytes)),
            max_duration_sec=float(env.get("ATOM_AIP_VIDEO_MAX_DURATION_SEC", d.max_duration_sec)),
            max_pixels=int(env.get("ATOM_AIP_VIDEO_MAX_PIXELS", d.max_pixels)),
            max_total_bytes=int(env.get("ATOM_AIP_FRAMES_MAX_TOTAL_BYTES", d.max_total_bytes)),
            codecs=frozenset(c.strip() for c in codecs.split(",") if c.strip()) if codecs else d.codecs,
        )


@dataclass(frozen=True)
class Probe:
    duration_ms: int
    width: int
    height: int
    fps: float | None
    codec: str
    subtitle_index: int | None      # 첫 텍스트 자막 스트림(0:s:N 의 N)
    location: str | None            # mp4 위치 태그(ISO 6709)
    creation_time: str | None       # 컨테이너 생성 시각(태그 그대로)


@dataclass(frozen=True)
class Extracted:
    t_ms: int
    path: Path


def _which(env: Mapping[str, str], var: str, name: str) -> str | None:
    p = env.get(var) or shutil.which(name)
    return p if p and os.access(p, os.X_OK) else None


class Ffmpeg:
    """ffmpeg · ffprobe 실행기. 경로가 없으면 [available] 이 False 이고 호출은 503 AIP-503-012."""

    def __init__(self, limits: Limits | None = None, env: Mapping[str, str] = os.environ):
        self.limits = limits or Limits.from_env(env)
        self.ffmpeg = _which(env, "ATOM_AIP_FFMPEG", "ffmpeg")
        self.ffprobe = _which(env, "ATOM_AIP_FFPROBE", "ffprobe")
        self._version: str | None = None

    @property
    def available(self) -> bool:
        return self.ffmpeg is not None and self.ffprobe is not None

    def _require(self) -> tuple[str, str]:
        if self.ffmpeg is None or self.ffprobe is None:
            raise E.unavailable(E.FFMPEG_MISSING, "ffmpeg 없음", "워커 기계에 ffmpeg · ffprobe 설치 필요")
        return self.ffmpeg, self.ffprobe

    def version(self) -> str:
        if self._version is None:
            ff, _ = self._require()
            try:
                r = subprocess.run([ff, "-hide_banner", "-version"], capture_output=True, text=True, timeout=20,
                                   stdin=subprocess.DEVNULL, env=child_env())
                first = r.stdout.splitlines()[0] if r.stdout else ""
            except (OSError, subprocess.TimeoutExpired):
                first = ""
            m = _VERSION.match(first)
            self._version = f"ffmpeg {m.group(1)}" if m else "ffmpeg (버전 모름)"
        return self._version

    # ---- 실행 -----------------------------------------------------------------------
    def _run(self, cmd: list[str], work: Path, tag: str, file_cap: int) -> tuple[int, str, Path]:
        """명령 실행 → (종료 코드, stderr 텍스트, stdout 파일). stdout · stderr 는 work 안 파일로(크기 상한 적용)."""
        out_p, err_p = work / f"{tag}.stdout", work / f"{tag}.stderr"
        with open(out_p, "wb") as out, open(err_p, "wb") as err:
            try:
                proc = subprocess.Popen(cmd, stdin=subprocess.DEVNULL, stdout=out, stderr=err, cwd=work,
                                        start_new_session=True, close_fds=True, env=child_env())
            except OSError as e:
                raise E.unavailable(E.FFMPEG_MISSING, "ffmpeg 실행 실패", type(e).__name__) from None
            self._limit(proc.pid, file_cap)
            try:
                rc = proc.wait(timeout=self.limits.timeout_sec)
            except subprocess.TimeoutExpired:
                _kill_group(proc)
                raise E.unavailable(E.FFMPEG_TIMEOUT, "ffmpeg 시간 초과",
                                    f"{tag} {int(self.limits.timeout_sec)}초 상한") from None
        return rc, err_p.read_text(encoding="utf-8", errors="replace"), out_p

    def _limit(self, pid: int, file_cap: int) -> None:
        if not sys.platform.startswith("linux"):
            return   # prlimit 은 리눅스 전용 — 그 밖에서는 시간 상한 · ffmpeg 옵션 상한만
        mem = self.limits.max_mem_mb * 1024 * 1024
        # CPU 초 상한 — 워커가 죽어 자식이 고아가 되어도 커널이 끊는다(스레드 합산이라 여유를 둔다)
        cpu = int(self.limits.timeout_sec * (max(1, self.limits.threads) + 2)) + 10
        try:
            resource.prlimit(pid, resource.RLIMIT_AS, (mem, mem))
            resource.prlimit(pid, resource.RLIMIT_FSIZE, (file_cap, file_cap))
            resource.prlimit(pid, resource.RLIMIT_CPU, (cpu, cpu + 5))
        except (ProcessLookupError, PermissionError, ValueError, OSError):
            pass   # 이미 끝난 짧은 프로세스

    def _input(self, path: Path) -> list[str]:
        return ["-protocol_whitelist", "file", "-f", "mov", "-i", str(path)]

    # ---- probe ----------------------------------------------------------------------
    def probe(self, path: Path, work: Path) -> Probe:
        _, fp = self._require()
        cmd = [fp, "-v", "error", "-hide_banner", "-print_format", "json", "-show_format", "-show_streams",
               *self._input(path)]
        rc, err, out = self._run(cmd, work, "probe", 8 * 1024 * 1024)
        if rc != 0:
            raise E.bad(E.DECODE_FAILED, "영상을 읽을 수 없다(ffprobe)", _tail(err, path))
        try:
            info = json.loads(out.read_text(encoding="utf-8", errors="replace"))
        except ValueError:
            raise E.bad(E.DECODE_FAILED, "영상을 읽을 수 없다(ffprobe 출력)", None) from None
        streams = info.get("streams") or []
        video = next((s for s in streams if s.get("codec_type") == "video"
                      and not (s.get("disposition") or {}).get("attached_pic")), None)
        if video is None:
            raise E.bad(E.DECODE_FAILED, "영상 스트림 없음", None)
        codec = str(video.get("codec_name") or "")
        if codec not in self.limits.codecs:
            raise E.bad(E.LIMIT_EXCEEDED, "허용하지 않는 영상 코덱", f"{codec or '?'} (허용: {', '.join(sorted(self.limits.codecs))})")
        w, h = int(video.get("width") or 0), int(video.get("height") or 0)
        if w <= 0 or h <= 0:
            raise E.bad(E.DECODE_FAILED, "영상 해상도를 읽을 수 없다", None)
        if w * h > self.limits.max_pixels:
            raise E.bad(E.LIMIT_EXCEEDED, "해상도 상한 초과", f"{w}x{h} > {self.limits.max_pixels} 픽셀")
        fmt = info.get("format") or {}
        dur = _float(video.get("duration")) or _float(fmt.get("duration")) or 0.0
        if dur > self.limits.max_duration_sec:
            raise E.bad(E.LIMIT_EXCEEDED, "영상 길이 상한 초과", f"{int(dur)}초 > {int(self.limits.max_duration_sec)}초")
        subs = [s for s in streams if s.get("codec_type") == "subtitle"]
        sub_idx = next((i for i, s in enumerate(subs) if s.get("codec_name") in ("mov_text", "subrip", "text")), None)
        tags = {str(k).lower(): v for k, v in (fmt.get("tags") or {}).items()}
        loc = tags.get("location") or tags.get("com.apple.quicktime.location.iso6709") or tags.get("location-eng")
        return Probe(int(round(dur * 1000)), w, h, _rate(video.get("avg_frame_rate")) or _rate(video.get("r_frame_rate")),
                     codec, sub_idx, str(loc) if loc else None,
                     str(tags["creation_time"]) if tags.get("creation_time") else None)

    # ---- 자막(텔레메트리) ------------------------------------------------------------
    def subtitles(self, path: Path, work: Path, index: int) -> str | None:
        ff, _ = self._require()
        out = work / "telemetry.srt"
        cmd = [ff, "-nostdin", "-hide_banner", "-nostats", "-loglevel", "error", *self._input(path),
               "-map", f"0:s:{index}", "-f", "srt", "-y", str(out)]
        rc, _, _ = self._run(cmd, work, "srt", 32 * 1024 * 1024)
        if rc != 0 or not out.is_file():
            return None   # 텔레메트리는 선택 — 실패해도 프레임 추출은 계속
        return out.read_text(encoding="utf-8", errors="replace")

    # ---- 프레임 -----------------------------------------------------------------------
    def frames(self, path: Path, work: Path, every_ms: int, max_frames: int, max_width: int,
               mode: str = "INTERVAL", scene_threshold: float = 0.3) -> tuple[list[Extracted], str]:
        """선택 필터로 프레임을 JPEG 로 뽑는다 → ([(실제 pts ms, 파일)], 쓴 select 식)."""
        ff, _ = self._require()
        out_dir = work / "frames"
        out_dir.mkdir()
        expr = select_expr(every_ms, mode, scene_threshold)
        vf = f"select='{expr}',scale=w='min(iw,{int(max_width)})':h=-2,showinfo"
        t = str(max(1, self.limits.threads))
        cmd = [ff, "-nostdin", "-hide_banner", "-nostats", "-loglevel", "info",
               "-max_alloc", str(512 * 1024 * 1024), "-filter_threads", "1", "-threads", t,
               *self._input(path), "-map", "0:v:0", "-an", "-sn", "-dn", "-vf", vf, "-fps_mode", "vfr",
               "-frames:v", str(int(max_frames)), "-threads", t, "-c:v", "mjpeg", "-q:v", "3", "-f", "image2",
               "-start_number", "0", str(out_dir / "f%05d.jpg")]
        rc, err, _ = self._run(cmd, work, "frames", MAX_FRAME_BYTES)
        if rc != 0:
            if rc == -signal.SIGXFSZ:
                raise E.bad(E.LIMIT_EXCEEDED, "프레임 크기 상한 초과", f"JPEG 1장 {MAX_FRAME_BYTES} 바이트")
            if "Cannot allocate memory" in err or rc == -signal.SIGKILL:
                raise E.bad(E.LIMIT_EXCEEDED, "ffmpeg 메모리 상한 초과", f"{self.limits.max_mem_mb} MB")
            raise E.bad(E.DECODE_FAILED, "영상을 디코딩할 수 없다(ffmpeg)", _tail(err, path))
        times = [max(0, int(round(float(m.group(3)) * 1000))) for m in _SHOWINFO.finditer(err)]
        files = sorted(out_dir.glob("f*.jpg"))
        n = min(len(times), len(files), max_frames)
        return [Extracted(times[i], files[i]) for i in range(n)], expr


def child_env() -> dict[str, str]:
    """ffmpeg 자식 환경 — 워커 비밀(ATOM_AIP_WORKER_SECRET · S3 키)을 넘기지 않는다. 수치 라이브러리 스레드는 1개.

    OPENBLAS_NUM_THREADS=1: 배포판 ffmpeg 가 끌어오는 OpenBLAS 가 기동 때 CPU 수만큼 스레드를 만들다 메모리 상한
    (RLIMIT_AS 2 GB)에 걸리면 실패한 채 멈추고 CPU 를 쓴다(2026-12-03 이 PC 실측, 없는 파일 ffprobe 도 멈춤).
    """
    keep = {k: os.environ[k] for k in ("PATH", "LD_LIBRARY_PATH", "SYSTEMROOT", "TMPDIR") if k in os.environ}
    keep.update({"LANG": "C", "LC_ALL": "C", "OPENBLAS_NUM_THREADS": "1", "OMP_NUM_THREADS": "1",
                 "MKL_NUM_THREADS": "1", "GOTO_NUM_THREADS": "1"})
    return keep


def select_expr(every_ms: int, mode: str, scene_threshold: float) -> str:
    """ffmpeg select 식. 첫 프레임은 항상 고른다(isnan(prev_selected_t)).

    - INTERVAL: everyMs 칸(⌊t/everyMs⌋)마다 그 칸의 첫 디코딩 프레임 — 실제 pts 를 쓰므로 누적 오차가 없다
      (0.5 ms 여유: 칸 경계 직전 부동소수 오차 방지)
    - SCENE: 장면 변화 점수(scene) > 임계값 이고 직전 고른 프레임과 everyMs 이상 떨어진 프레임
    """
    e = int(every_ms)
    if mode == "SCENE":
        return f"isnan(prev_selected_t)+gt(scene,{scene_threshold:.4f})*gte((t-prev_selected_t)*1000,{e})"
    return f"isnan(prev_selected_t)+gte(floor((t*1000+0.5)/{e})-floor((prev_selected_t*1000+0.5)/{e}),1)"


def jpeg_size(data: bytes) -> tuple[int, int] | None:
    """JPEG SOF 마커에서 (가로, 세로). JPEG 가 아니면 None."""
    if len(data) < 4 or data[0] != 0xFF or data[1] != 0xD8:
        return None
    i = 2
    while i + 9 < len(data):
        if data[i] != 0xFF:
            i += 1
            continue
        marker = data[i + 1]
        if marker in (0xD8, 0x01) or 0xD0 <= marker <= 0xD7 or marker == 0xFF:
            i += 1 if marker == 0xFF else 2
            continue
        seg = int.from_bytes(data[i + 2:i + 4], "big")
        if 0xC0 <= marker <= 0xCF and marker not in (0xC4, 0xC8, 0xCC):
            h = int.from_bytes(data[i + 5:i + 7], "big")
            w = int.from_bytes(data[i + 7:i + 9], "big")
            return (w, h) if w > 0 and h > 0 else None
        i += 2 + seg
    return None


def _kill_group(proc: subprocess.Popen) -> None:
    try:
        os.killpg(proc.pid, signal.SIGKILL)
    except (ProcessLookupError, PermissionError):
        proc.kill()
    proc.wait()


def _tail(err: str, path: Path) -> str:
    lines = [ln.strip() for ln in err.replace(str(path), "<input>").splitlines() if ln.strip()]
    return (lines[-1] if lines else "ffmpeg 오류")[:300]


def _float(v) -> float | None:
    try:
        f = float(v)
        return f if f >= 0 else None
    except (TypeError, ValueError):
        return None


def _rate(v) -> float | None:
    if not v or "/" not in str(v):
        return None
    a, b = str(v).split("/", 1)
    try:
        return round(int(a) / int(b), 3) if int(b) else None
    except ValueError:
        return None
