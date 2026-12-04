"""영상 저장소 읽기 — S3 대역은 이 시험 안의 127.0.0.1 HTTP 서버(외부 네트워크 없음), 자격 증명은 합성 값."""
from __future__ import annotations

import datetime as dt
import hashlib
import threading
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

import pytest

from atomeng_aip.video import errors as E
from atomeng_aip.video.store import (LocalVideoStore, S3VideoStore, allowed_buckets, check_ref, sigv4_headers,
                                     store_from_env)

AK, SK = "synthetic-ak-video-ro", "synthetic-sk-video-ro-0123456789"
BODY = b"\x00\x00\x00\x18ftypisom" + b"synthetic-video" * 100


class _S3(BaseHTTPRequestHandler):
    seen: list[dict] = []

    def do_GET(self):  # noqa: N802 - http.server 훅
        _S3.seen.append({"path": self.path, "headers": {k.lower(): v for k, v in self.headers.items()}})
        if self.path.endswith("/missing.mp4"):
            self.send_response(404)
            self.end_headers()
            self.wfile.write(b"<Error><Code>NoSuchKey</Code><Message>secret-ish body</Message></Error>")
            return
        if self.path.endswith("/denied.mp4"):
            self.send_response(403)
            self.end_headers()
            return
        if self.path.endswith("/moved.mp4"):
            self.send_response(301)
            self.send_header("Location", "http://198.51.100.7/elsewhere")
            self.end_headers()
            return
        self.send_response(200)
        self.send_header("Content-Length", str(len(BODY)))
        self.end_headers()
        self.wfile.write(BODY)

    def log_message(self, *a):  # 시험 출력 조용히
        pass


@pytest.fixture()
def s3():
    _S3.seen = []
    srv = ThreadingHTTPServer(("127.0.0.1", 0), _S3)
    t = threading.Thread(target=srv.serve_forever, daemon=True)
    t.start()
    yield f"http://127.0.0.1:{srv.server_address[1]}"
    srv.shutdown()


def _store(endpoint: str) -> S3VideoStore:
    return S3VideoStore(endpoint, "ap-northeast-2", AK, SK, "atom-prod-",
                        clock=lambda: dt.datetime(2031, 3, 1, 1, 8, tzinfo=dt.timezone.utc))


def test_s3_get_is_path_style_sigv4_with_prefix(s3, tmp_path):
    n = _store(s3).fetch("field-original", "aip-video/2031/03/a.mp4", len(BODY), tmp_path / "v")
    assert n == len(BODY) and (tmp_path / "v").read_bytes() == BODY
    req = _S3.seen[-1]
    assert req["path"] == "/atom-prod-field-original/aip-video/2031/03/a.mp4"
    auth = req["headers"]["authorization"]
    assert auth.startswith(f"AWS4-HMAC-SHA256 Credential={AK}/20310301/ap-northeast-2/s3/aws4_request")
    assert "SignedHeaders=host;x-amz-content-sha256;x-amz-date" in auth
    assert req["headers"]["x-amz-date"] == "20310301T010800Z"
    assert all(SK not in v for v in req["headers"].values())          # 비밀 키는 보내지 않는다
    expected = sigv4_headers("GET", s3.split("//")[1], req["path"], "ap-northeast-2", AK, SK,
                             dt.datetime(2031, 3, 1, 1, 8, tzinfo=dt.timezone.utc))
    assert expected["Authorization"] == auth


def test_sigv4_matches_independent_reference():
    """서명 계산 확인 — 같은 입력이면 같은 값, 키 · 날짜 · 경로가 바뀌면 다른 값(직접 쓴 참조 계산과 비교)."""
    import hmac as _h
    now = dt.datetime(2031, 3, 1, 0, 0, tzinfo=dt.timezone.utc)
    h = sigv4_headers("GET", "s3.example.test", "/b/k.mp4", "us-east-1", AK, SK, now)
    empty = hashlib.sha256(b"").hexdigest()
    canonical = ("GET\n/b/k.mp4\n\nhost:s3.example.test\nx-amz-content-sha256:" + empty +
                 "\nx-amz-date:20310301T000000Z\n\nhost;x-amz-content-sha256;x-amz-date\n" + empty)
    sts = ("AWS4-HMAC-SHA256\n20310301T000000Z\n20310301/us-east-1/s3/aws4_request\n" +
           hashlib.sha256(canonical.encode()).hexdigest())
    k = ("AWS4" + SK).encode()
    for part in ("20310301", "us-east-1", "s3", "aws4_request"):
        k = _h.new(k, part.encode(), hashlib.sha256).digest()
    assert h["Authorization"].endswith("Signature=" + _h.new(k, sts.encode(), hashlib.sha256).hexdigest())


def test_s3_errors_map_to_422_or_503_without_body_or_secret(s3, tmp_path):
    st = _store(s3)
    with pytest.raises(E.FrameError) as e404:
        st.fetch("field-original", "aip-video/missing.mp4", 10, tmp_path / "a")
    assert e404.value.status == 422 and e404.value.code == E.OBJECT_NOT_FOUND
    assert "secret-ish" not in str(e404.value)
    with pytest.raises(E.FrameError) as e403:
        st.fetch("field-original", "aip-video/denied.mp4", 10, tmp_path / "b")
    assert e403.value.status == 503 and e403.value.code == E.STORE_UNAVAILABLE and SK not in str(e403.value)
    with pytest.raises(E.FrameError) as e301:                         # 리다이렉트는 따르지 않는다
        st.fetch("field-original", "aip-video/moved.mp4", 10, tmp_path / "c")
    assert e301.value.status == 503 and len(_S3.seen) == 3
    with pytest.raises(E.FrameError) as big:
        st.fetch("field-original", "aip-video/a.mp4", 10, tmp_path / "d")
    assert big.value.code == E.SIZE_MISMATCH


def test_s3_connection_refused_is_503(tmp_path):
    st = _store("http://127.0.0.1:9")                                 # discard 포트 — 연결 거부
    with pytest.raises(E.FrameError) as e:
        st.fetch("field-original", "aip-video/a.mp4", 10, tmp_path / "x")
    assert e.value.status == 503 and e.value.code == E.STORE_UNAVAILABLE


def test_s3_config_rules():
    with pytest.raises(ValueError):
        S3VideoStore("http://s3.example.test", "us-east-1", AK, SK)     # 루프백 밖 http 금지
    with pytest.raises(ValueError):
        S3VideoStore("https://s3.example.test", "us-east-1", "", "")
    st = S3VideoStore("https://s3.example.test", "us-east-1", AK, SK)
    assert AK not in repr(st) and SK not in repr(st)


def test_ref_rules_and_local_store(tmp_path):
    allowed = allowed_buckets({})
    assert allowed == frozenset({"field-original"})
    check_ref("field-original", "aip-video/2031/03/x/y.mp4", allowed)
    for b, k, code in [("reports", "a.mp4", E.BUCKET_NOT_ALLOWED), ("field-original", "/abs.mp4", E.OBJECT_KEY_INVALID),
                       ("field-original", "a//b.mp4", E.OBJECT_KEY_INVALID),
                       ("field-original", "a/../b.mp4", E.OBJECT_KEY_INVALID),
                       ("field-original", "a b.mp4", E.OBJECT_KEY_INVALID)]:
        with pytest.raises(E.FrameError) as e:
            check_ref(b, k, allowed)
        assert e.value.code == code, (b, k)
    (tmp_path / "field-original").mkdir()
    (tmp_path / "field-original" / "v.mp4").write_bytes(BODY)
    st = LocalVideoStore(tmp_path)
    assert st.fetch("field-original", "v.mp4", len(BODY), tmp_path / "out") == len(BODY)
    with pytest.raises(E.FrameError) as e2:
        st.fetch("field-original", "none.mp4", 10, tmp_path / "out2")
    assert e2.value.code == E.OBJECT_NOT_FOUND


def test_store_from_env(tmp_path):
    assert store_from_env({}) is None
    assert isinstance(store_from_env({"ATOM_AIP_VIDEO_STORE": "local", "ATOM_AIP_VIDEO_LOCAL_ROOT": str(tmp_path)}),
                      LocalVideoStore)
    s = store_from_env({"ATOM_AIP_VIDEO_STORE": "s3", "ATOM_AIP_VIDEO_S3_ENDPOINT": "https://s3.example.test",
                        "ATOM_AIP_VIDEO_S3_ACCESS_KEY": AK, "ATOM_AIP_VIDEO_S3_SECRET_KEY": SK})
    assert isinstance(s, S3VideoStore)
    with pytest.raises(ValueError):
        store_from_env({"ATOM_AIP_VIDEO_STORE": "s3"})
    assert Path(tmp_path).is_dir()
