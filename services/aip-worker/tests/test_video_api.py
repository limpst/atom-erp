"""FRAME_EXTRACT(/internal/v1/video/frames) — 합성 영상은 시험 중에 ffmpeg(lavfi testsrc2 · color)로 만든다.

- ffmpeg · ffprobe 가 없으면 이 파일 전체를 건너뛴다(계약 · 텔레메트리 파싱 시험은 따로 돈다).
- 영상 저장소는 로컬 폴더 대역(LocalVideoStore) — 외부 네트워크를 부르지 않는다.
- 응답은 ERP 계약 문서(modules/aip/contract/frame-extract.openapi.json)의 스키마로 검증한다.
- 좌표 · 시각은 합성 값(2031-03-01, 37.5035/127.0035 부근)이다.
"""
from __future__ import annotations

import base64
import hashlib
import shutil
import subprocess
import uuid
from pathlib import Path

import pytest
from fastapi.testclient import TestClient

from _schema import load_frame_contract, validate
from atomeng_aip.app import create_app
from atomeng_aip.schemas import FrameExtractRequest, FrameExtractResponse, Frame, Gps, VideoMeta, VideoRef
from atomeng_aip.video.ffmpeg import Ffmpeg, Limits, child_env, jpeg_size
from atomeng_aip.video.store import LocalVideoStore
from conftest import SECRET, HmacAuth

FFMPEG = shutil.which("ffmpeg")
pytestmark = pytest.mark.skipif(FFMPEG is None or shutil.which("ffprobe") is None,
                                reason="ffmpeg · ffprobe 없음 — 프레임 추출 시험 건너뜀")

BUCKET = "field-original"


def _srt(seconds: int) -> str:
    out = []
    for i in range(seconds):
        lat, lng = 37.5035 + i * 0.0001, 127.0035 + i * 0.0001
        out.append(f"{i + 1}\n00:00:{i:02d},000 --> 00:00:{i + 1:02d},000\n"
                   f"<font size=\"28\">FrameCnt: {i + 1}, DiffTime: 1000ms\n2031-03-01 10:08:{i:02d}.000\n"
                   f"[iso: 100] [latitude: {lat:.6f}] [longitude: {lng:.6f}] [rel_alt: {45 + i}.000 abs_alt: 120.000] "
                   f"</font>\n")
    return "\n".join(out) + "\n"


def _ff(*args: str) -> None:
    subprocess.run([FFMPEG, "-nostdin", "-v", "error", "-y", *args], check=True, timeout=120)


@pytest.fixture(scope="module")
def videos(tmp_path_factory) -> dict[str, Path]:
    d = tmp_path_factory.mktemp("videos")
    srt = d / "t.srt"
    srt.write_text(_srt(7), encoding="utf-8")
    v = {"srt": d / "srt.mp4", "scene": d / "scene.mp4", "meta": d / "meta.mp4", "plain": d / "plain.mov"}
    _ff("-f", "lavfi", "-i", "testsrc2=size=320x240:rate=30:duration=7", "-i", str(srt), "-map", "0:v", "-map", "1:s",
        "-c:v", "mpeg4", "-q:v", "5", "-c:s", "mov_text", str(v["srt"]))
    _ff("-filter_complex", "color=c=black:s=320x240:r=10:d=2[a];color=c=white:s=320x240:r=10:d=2[b];"
        "color=c=black:s=320x240:r=10:d=2[c];[a][b][c]concat=n=3:v=1:a=0[v]", "-map", "[v]", "-c:v", "mpeg4",
        str(v["scene"]))
    _ff("-f", "lavfi", "-i", "testsrc2=size=640x360:rate=25:duration=3", "-c:v", "mpeg4",
        "-metadata", "location=+37.5035+127.0035+045.000/", "-metadata", "creation_time=2031-03-01T01:08:00Z",
        str(v["meta"]))
    _ff("-f", "lavfi", "-i", "testsrc2=size=320x240:rate=30:duration=2", "-c:v", "mpeg4", str(v["plain"]))
    return v


@pytest.fixture()
def store_root(tmp_path, videos) -> Path:
    root = tmp_path / "store"
    for name, p in videos.items():
        dst = root / BUCKET / "aip-video" / "2031" / "03" / p.name
        dst.parent.mkdir(parents=True, exist_ok=True)
        shutil.copyfile(p, dst)
    return root


def _client(root: Path | None, limits: Limits | None = None, ff: Ffmpeg | None = None) -> TestClient:
    store = LocalVideoStore(root) if root is not None else None
    c = TestClient(create_app(lambda: None, secret=SECRET, video_store=store,   # type: ignore[arg-type,return-value]
                              ffmpeg=ff or Ffmpeg(limits or Limits())))
    c.auth = HmacAuth()
    return c


def _req(root: Path, name: str, **kw) -> dict:
    p = root / BUCKET / "aip-video" / "2031" / "03" / name
    data = p.read_bytes()
    body = {"jobId": str(uuid.UUID("01930000-0000-7000-8000-000000000001")),
            "video": {"bucket": BUCKET, "objectKey": f"aip-video/2031/03/{name}",
                      "sha256": hashlib.sha256(data).hexdigest(), "sizeBytes": len(data),
                      "mimeType": "video/quicktime" if name.endswith(".mov") else "video/mp4"},
            "everyMs": 2000, "maxFrames": 60, "maxWidth": 1920, "format": "jpeg"}
    for k, v in kw.items():
        if k in body["video"]:
            body["video"][k] = v
        else:
            body[k] = v
    return body


def _ok(r) -> dict:
    assert r.status_code == 200, r.text
    body = r.json()
    errs = validate(load_frame_contract(), "FrameExtractResponse", body)
    assert errs == [], errs
    return body


# ---- 성공 ------------------------------------------------------------------------------------
def test_interval_frames_with_dji_srt_telemetry(store_root):
    body = _ok(_client(store_root).post("/internal/v1/video/frames", json=_req(store_root, "srt.mp4", maxWidth=160)))
    v = body["video"]
    assert v["durationMs"] == 7000 and v["width"] == 320 and v["height"] == 240 and v["fps"] == 30
    assert v["codec"] == "mpeg4" and v["telemetry"] == "SRT"
    frames = body["frames"]
    assert [f["index"] for f in frames] == [0, 1, 2, 3]
    assert [f["tMs"] for f in frames] == [0, 2000, 4000, 6000]            # 실제 pts(30fps 에서 칸 경계와 일치)
    for f in frames:
        jpeg = base64.b64decode(f["imageB64"])
        assert jpeg[:3] == b"\xff\xd8\xff" and hashlib.sha256(jpeg).hexdigest() == f["sha256"]
        assert (f["width"], f["height"]) == (160, 120) == jpeg_size(jpeg)   # 비율 유지 축소
    assert frames[1]["gps"] == {"lat": 37.5037, "lng": 127.0037, "altM": 47.0}   # 2초 자막 블록
    assert frames[3]["telemetryTime"] == "2031-03-01T10:08:06.000"
    prov = body["provenance"]
    assert prov["tool"].startswith("ffmpeg ") and prov["mode"] == "INTERVAL" and prov["sha256Verified"] is True
    assert prov["telemetrySource"] == "SRT" and body["jobId"] == "01930000-0000-7000-8000-000000000001"


def test_max_frames_caps_and_no_upscale(store_root):
    body = _ok(_client(store_root).post("/internal/v1/video/frames",
                                        json=_req(store_root, "srt.mp4", everyMs=500, maxFrames=3, maxWidth=4096)))
    assert [f["tMs"] for f in body["frames"]] == [0, 500, 1000]
    assert body["frames"][0]["width"] == 320                               # 원본보다 크게 늘리지 않는다


def test_scene_mode_picks_black_white_changes(store_root):
    body = _ok(_client(store_root).post("/internal/v1/video/frames",
                                        json=_req(store_root, "scene.mp4", mode="SCENE", everyMs=500)))
    assert [f["tMs"] for f in body["frames"]] == [0, 2000, 4000]
    assert body["video"]["telemetry"] == "NONE" and "gps" not in body["frames"][0]
    assert body["provenance"]["mode"] == "SCENE" and "scene" in body["provenance"]["select"]


def test_mp4_location_only_on_first_second_and_recorded_at(store_root):
    body = _ok(_client(store_root).post("/internal/v1/video/frames", json=_req(store_root, "meta.mp4", everyMs=1000)))
    assert body["video"]["telemetry"] == "MP4_META"
    assert body["video"]["recordedAt"] == "2031-03-01T01:08:00.000Z"
    gps = [f.get("gps") for f in body["frames"]]
    assert gps[0] == {"lat": 37.5035, "lng": 127.0035, "altM": 45.0} and gps[1] == {"lat": 37.5035, "lng": 127.0035, "altM": 45.0}
    assert gps[2] is None                                                  # 1초 뒤는 ERP 가 비행 기록으로 보간


def test_quicktime_mime_and_temp_files_removed(store_root, tmp_path, monkeypatch):
    work = tmp_path / "work"
    work.mkdir()
    monkeypatch.setenv("ATOM_AIP_TMPDIR", str(work))
    body = _ok(_client(store_root).post("/internal/v1/video/frames", json=_req(store_root, "plain.mov")))
    assert len(body["frames"]) == 1 and body["video"]["telemetry"] == "NONE" and "recordedAt" not in body["video"]
    assert list(work.iterdir()) == []                                      # 영상 · 프레임 임시 파일 정리


# ---- 422: 재시도 무의미 -------------------------------------------------------------------------
@pytest.mark.parametrize("override,code", [
    ({"sha256": "0" * 64}, "AIP-422-013"),
    ({"sizeBytes": 10}, "AIP-422-012"),
    ({"bucket": "reports"}, "AIP-422-010"),
    ({"objectKey": "aip-video/../../etc/passwd"}, "AIP-422-011"),
    ({"objectKey": "aip-video/2031/03/none.mp4"}, "AIP-422-018"),
])
def test_reference_problems_are_422(store_root, override, code):
    r = _client(store_root).post("/internal/v1/video/frames", json=_req(store_root, "srt.mp4", **override))
    assert r.status_code == 422 and r.json()["code"] == code, r.text


def test_not_mp4_and_corrupt_mp4_are_422(store_root):
    d = store_root / BUCKET / "aip-video" / "2031" / "03"
    (d / "text.mp4").write_bytes(b"#EXTM3U\n#EXT-X-VERSION:3\nhttp://198.51.100.1/x.ts\n")   # 재생목록 위장
    (d / "broken.mp4").write_bytes((d / "srt.mp4").read_bytes()[:4096])    # 잘린 영상(moov 없음)
    c = _client(store_root)
    r1 = c.post("/internal/v1/video/frames", json=_req(store_root, "text.mp4"))
    assert r1.status_code == 422 and r1.json()["code"] == "AIP-422-014"
    r2 = c.post("/internal/v1/video/frames", json=_req(store_root, "broken.mp4"))
    assert r2.status_code == 422 and r2.json()["code"] == "AIP-422-015"
    assert str(store_root) not in r2.text and "aip-frames-" not in r2.text    # 임시 경로를 응답에 싣지 않는다


@pytest.mark.parametrize("limits,title", [
    (Limits(codecs=frozenset({"hevc"})), "코덱"),
    (Limits(max_duration_sec=1), "길이"),
    (Limits(max_pixels=320 * 200), "해상도"),
    (Limits(max_video_bytes=1000), "크기"),
])
def test_limits_are_422(store_root, limits, title):
    r = _client(store_root, limits).post("/internal/v1/video/frames", json=_req(store_root, "srt.mp4"))
    assert r.status_code == 422 and r.json()["code"] == "AIP-422-016" and title in r.json()["title"], r.text


def test_response_size_cap_is_422(store_root):
    r = _client(store_root, Limits(max_total_bytes=2000)).post("/internal/v1/video/frames",
                                                              json=_req(store_root, "srt.mp4"))
    assert r.status_code == 422 and r.json()["code"] == "AIP-422-017"


def test_request_schema_is_strict(store_root):
    c = _client(store_root)
    for bad in (_req(store_root, "srt.mp4", everyMs=100), _req(store_root, "srt.mp4", format="png"),
                _req(store_root, "srt.mp4", maxFrames=301), _req(store_root, "srt.mp4", mode="FAST")):
        assert c.post("/internal/v1/video/frames", json=bad).status_code == 422
    blob = _req(store_root, "srt.mp4")
    blob["video"]["videoB64"] = "AAAA"                                     # 영상 본문 동봉 금지
    assert c.post("/internal/v1/video/frames", json=blob).status_code == 422


# ---- 503 · 401 ---------------------------------------------------------------------------------
def test_store_not_configured_and_ffmpeg_missing_are_503(store_root, tmp_path):
    r = _client(None).post("/internal/v1/video/frames", json=_req(store_root, "srt.mp4"))
    assert r.status_code == 503 and r.json()["code"] == "AIP-503-010"
    missing = Ffmpeg(Limits(), env={"ATOM_AIP_FFMPEG": str(tmp_path / "no-ffmpeg"),
                                    "ATOM_AIP_FFPROBE": str(tmp_path / "no-ffprobe"), "PATH": ""})
    r2 = _client(store_root, ff=missing).post("/internal/v1/video/frames", json=_req(store_root, "srt.mp4"))
    assert r2.status_code == 503 and r2.json()["code"] == "AIP-503-012"


def test_env_store_misconfigured_is_503_without_secret(store_root, monkeypatch):
    monkeypatch.setenv("ATOM_AIP_VIDEO_STORE", "s3")
    monkeypatch.setenv("ATOM_AIP_VIDEO_S3_ENDPOINT", "http://s3.example.test")   # https 아님
    monkeypatch.setenv("ATOM_AIP_VIDEO_S3_SECRET_KEY", "synthetic-sk-must-not-leak")
    c = TestClient(create_app(lambda: None, secret=SECRET))   # type: ignore[arg-type,return-value]
    c.auth = HmacAuth()
    r = c.post("/internal/v1/video/frames", json=_req(store_root, "srt.mp4"))
    assert r.status_code == 503 and r.json()["code"] == "AIP-503-010"
    assert "synthetic-sk-must-not-leak" not in r.text


def test_ffmpeg_timeout_is_503(store_root):
    r = _client(store_root, Limits(timeout_sec=0.001)).post("/internal/v1/video/frames",
                                                           json=_req(store_root, "srt.mp4"))
    assert r.status_code == 503 and r.json()["code"] == "AIP-503-013"


def test_pathological_input_is_cut_by_time_limit(store_root, tmp_path, monkeypatch):
    """ftyp 뒤에 엉터리 상자(크기 0xdeaddead)가 이어지는 1 KB 파일 — 디코딩 실패(422) 또는 시간 상한(503)으로 끝난다."""
    work = tmp_path / "work"
    work.mkdir()
    monkeypatch.setenv("ATOM_AIP_TMPDIR", str(work))
    d = store_root / BUCKET / "aip-video" / "2031" / "03"
    (d / "spin.mp4").write_bytes(b"\x00\x00\x00\x18ftypisom" + b"\x00" * 12 + b"\xde\xad" * 500)
    r = _client(store_root, Limits(timeout_sec=2)).post("/internal/v1/video/frames", json=_req(store_root, "spin.mp4"))
    assert r.status_code in (422, 503), r.text
    assert r.json()["code"] in ("AIP-503-013", "AIP-422-015")
    assert list(work.iterdir()) == []                                      # 끊긴 뒤에도 임시 파일 정리


def test_unsigned_request_is_401(store_root):
    c = _client(store_root)
    c.auth = None
    r = c.post("/internal/v1/video/frames", json=_req(store_root, "srt.mp4"))
    assert r.status_code == 401 and r.json()["code"] == "AIP-401-001"


# ---- 방어 옵션 · 계약 동기 ------------------------------------------------------------------------
def test_ffmpeg_input_is_file_protocol_and_mov_demuxer_only():
    args = Ffmpeg(Limits())._input(Path("/x/in"))
    assert args[:4] == ["-protocol_whitelist", "file", "-f", "mov"]


def test_child_env_drops_worker_secrets(monkeypatch):
    monkeypatch.setenv("ATOM_AIP_WORKER_SECRET", "synthetic-secret-should-not-pass-0123456789")
    monkeypatch.setenv("ATOM_AIP_VIDEO_S3_SECRET_KEY", "synthetic-sk")
    env = child_env()
    assert "ATOM_AIP_WORKER_SECRET" not in env and "ATOM_AIP_VIDEO_S3_SECRET_KEY" not in env
    assert env["OPENBLAS_NUM_THREADS"] == "1" and "PATH" in env


def test_pydantic_models_match_erp_contract_document():
    s = load_frame_contract()["components"]["schemas"]
    pairs = {"VideoRef": VideoRef, "FrameExtractRequest": FrameExtractRequest, "Gps": Gps, "Frame": Frame,
             "VideoMeta": VideoMeta, "FrameExtractResponse": FrameExtractResponse}
    for name, model in pairs.items():
        assert set(model.model_fields) == set(s[name]["properties"]), name
        required = {k for k, f in model.model_fields.items() if f.is_required()}
        assert required == set(s[name]["required"]), name
