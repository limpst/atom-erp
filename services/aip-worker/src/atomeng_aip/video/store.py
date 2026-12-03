"""영상 저장소 읽기 — S3 호환(경로 방식 URL · SigV4 GET) 또는 로컬 폴더(시험 · 개발).

설정(환경변수, 값은 로그 · 응답에 남기지 않는다):
    ATOM_AIP_VIDEO_STORE           s3 | local  (없으면 FRAME_EXTRACT 는 503 AIP-503-010)
    ATOM_AIP_VIDEO_BUCKETS         읽어도 되는 논리 버킷(쉼표, 기본 field-original) — 다른 버킷 요청은 422
    -- s3 --
    ATOM_AIP_VIDEO_S3_ENDPOINT     https://… (http 는 127.0.0.1 · localhost 만)
    ATOM_AIP_VIDEO_S3_REGION       기본 us-east-1
    ATOM_AIP_VIDEO_S3_BUCKET_PREFIX  실제 버킷 = 접두어 + 논리 버킷(ERP ATOM_EVIDENCE_S3_BUCKET_PREFIX 와 같게)
    ATOM_AIP_VIDEO_S3_ACCESS_KEY · ATOM_AIP_VIDEO_S3_SECRET_KEY  **읽기 전용** 자격(s3:GetObject 만, 버킷 field-original)
    ATOM_AIP_VIDEO_S3_SESSION_TOKEN  선택(임시 자격)
    ATOM_AIP_VIDEO_S3_TIMEOUT_SEC  기본 60
    -- local --
    ATOM_AIP_VIDEO_LOCAL_ROOT      <root>/<논리 버킷>/<objectKey> 를 읽는다(루트 밖 경로 거부)

리다이렉트 · 프록시는 따르지 않는다. 저장소 응답 본문 · 서명은 오류 메시지에 넣지 않는다.
"""
from __future__ import annotations

import datetime as dt
import hashlib
import hmac
import ipaddress
import os
import re
import shutil
import urllib.error
import urllib.parse
import urllib.request
from pathlib import Path
from typing import Mapping, Protocol

from . import errors as E

_BUCKET = re.compile(r"^[a-z0-9][a-z0-9.-]{1,61}[a-z0-9]$")
_KEY = re.compile(r"^[A-Za-z0-9][A-Za-z0-9/._-]{0,299}$")
_EMPTY_SHA256 = hashlib.sha256(b"").hexdigest()
CHUNK = 1024 * 1024


class VideoStore(Protocol):
    def fetch(self, bucket: str, key: str, max_bytes: int, dest: Path) -> int:
        """객체를 dest 에 쓰고 바이트 수를 돌려준다. max_bytes 를 넘으면 멈추고 FrameError(422)."""


def allowed_buckets(env: Mapping[str, str] = os.environ) -> frozenset[str]:
    raw = env.get("ATOM_AIP_VIDEO_BUCKETS", "field-original")
    return frozenset(b.strip() for b in raw.split(",") if b.strip())


def check_ref(bucket: str, key: str, allowed: frozenset[str]) -> None:
    """버킷 허용 목록 · 객체 키 형식(영문 · 숫자 · / . _ -, '..' · '//' · 맨 앞 '/' 금지)."""
    if bucket not in allowed or not _BUCKET.match(bucket):
        raise E.bad(E.BUCKET_NOT_ALLOWED, "읽을 수 없는 버킷", f"허용 버킷: {', '.join(sorted(allowed))}")
    parts = key.split("/")
    if not _KEY.match(key) or any(p in ("", ".", "..") for p in parts):
        raise E.bad(E.OBJECT_KEY_INVALID, "객체 키 형식 오류", "영문 · 숫자 · / . _ - 만, 빈 · '.' · '..' 경로 조각 금지")


def _copy_capped(src, dest: Path, max_bytes: int) -> int:
    n = 0
    with open(dest, "wb") as out:
        while True:
            chunk = src.read(CHUNK)
            if not chunk:
                break
            n += len(chunk)
            if n > max_bytes:
                raise E.bad(E.SIZE_MISMATCH, "영상 크기가 요청 sizeBytes 를 넘는다", f"상한 {max_bytes} 바이트")
            out.write(chunk)
    return n


class LocalVideoStore:
    """로컬 폴더(시험 · 개발 대역). <root>/<bucket>/<key>."""

    def __init__(self, root: Path):
        self.root = Path(root).resolve()

    def fetch(self, bucket: str, key: str, max_bytes: int, dest: Path) -> int:
        p = (self.root / bucket / key).resolve()
        if not p.is_relative_to(self.root):
            raise E.bad(E.OBJECT_KEY_INVALID, "객체 키 형식 오류", "저장소 루트 밖 경로")
        if not p.is_file():
            raise E.bad(E.OBJECT_NOT_FOUND, "영상 객체 없음", f"{bucket}/{key}")
        with open(p, "rb") as src:
            return _copy_capped(src, dest, max_bytes)


class _NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):  # noqa: D401 - urllib 훅
        return None


def _hmac(key: bytes, msg: str) -> bytes:
    return hmac.new(key, msg.encode("utf-8"), hashlib.sha256).digest()


def sigv4_headers(method: str, host: str, path: str, region: str, access_key: str, secret_key: str,
                  now: dt.datetime, session_token: str | None = None) -> dict[str, str]:
    """본문 없는 요청(GET)의 AWS SigV4 헤더. path 는 이미 URL 인코딩된 경로(/bucket/key)."""
    amz_date = now.strftime("%Y%m%dT%H%M%SZ")
    day = amz_date[:8]
    headers = {"host": host, "x-amz-content-sha256": _EMPTY_SHA256, "x-amz-date": amz_date}
    if session_token:
        headers["x-amz-security-token"] = session_token
    names = sorted(headers)
    signed = ";".join(names)
    canonical = "\n".join([method, path, "", "".join(f"{k}:{headers[k]}\n" for k in names), signed, _EMPTY_SHA256])
    scope = f"{day}/{region}/s3/aws4_request"
    to_sign = "\n".join(["AWS4-HMAC-SHA256", amz_date, scope, hashlib.sha256(canonical.encode()).hexdigest()])
    k = _hmac(_hmac(_hmac(_hmac(("AWS4" + secret_key).encode("utf-8"), day), region), "s3"), "aws4_request")
    sig = hmac.new(k, to_sign.encode("utf-8"), hashlib.sha256).hexdigest()
    out = {k2: v for k2, v in headers.items() if k2 != "host"}
    out["Authorization"] = f"AWS4-HMAC-SHA256 Credential={access_key}/{scope}, SignedHeaders={signed}, Signature={sig}"
    return out


def _loopback(host: str) -> bool:
    if host == "localhost":
        return True
    try:
        return ipaddress.ip_address(host).is_loopback
    except ValueError:
        return False


class S3VideoStore:
    """S3 호환 저장소 읽기 전용 GET(경로 방식 `endpoint/<prefix+bucket>/<key>`)."""

    def __init__(self, endpoint: str, region: str, access_key: str, secret_key: str, bucket_prefix: str = "",
                 session_token: str | None = None, timeout: float = 60.0, clock=None):
        u = urllib.parse.urlsplit(endpoint)
        if u.scheme not in ("https", "http") or not u.hostname:
            raise ValueError("ATOM_AIP_VIDEO_S3_ENDPOINT 는 https://host[:port] 형식")
        if u.scheme == "http" and not _loopback(u.hostname):
            raise ValueError("ATOM_AIP_VIDEO_S3_ENDPOINT 는 https 만(http 는 루프백 시험 대역만)")
        if not access_key or not secret_key:
            raise ValueError("ATOM_AIP_VIDEO_S3_ACCESS_KEY · SECRET_KEY 가 비어 있다")
        self._base = f"{u.scheme}://{u.netloc}"
        self._host = u.netloc
        self._region = region or "us-east-1"
        self._ak = access_key
        self._sk = secret_key
        self._token = session_token or None
        self._prefix = bucket_prefix or ""
        self._timeout = timeout
        self._clock = clock or (lambda: dt.datetime.now(dt.timezone.utc))
        self._opener = urllib.request.build_opener(urllib.request.ProxyHandler({}), _NoRedirect())

    def __repr__(self) -> str:   # 자격 증명이 repr · 로그에 나오지 않게
        return f"S3VideoStore({self._base}, region={self._region}, prefix={self._prefix!r})"

    def fetch(self, bucket: str, key: str, max_bytes: int, dest: Path) -> int:
        path = "/" + urllib.parse.quote(self._prefix + bucket, safe="") + "/" + urllib.parse.quote(key, safe="/")
        headers = sigv4_headers("GET", self._host, path, self._region, self._ak, self._sk, self._clock(), self._token)
        req = urllib.request.Request(self._base + path, headers=headers, method="GET")
        try:
            with self._opener.open(req, timeout=self._timeout) as resp:
                if resp.status != 200:
                    raise E.unavailable(E.STORE_UNAVAILABLE, "영상 저장소 응답 오류", f"HTTP {resp.status}")
                declared = resp.headers.get("Content-Length")
                if declared and declared.isdigit() and int(declared) > max_bytes:
                    raise E.bad(E.SIZE_MISMATCH, "영상 크기가 요청 sizeBytes 를 넘는다", f"Content-Length {declared}")
                return _copy_capped(resp, dest, max_bytes)
        except urllib.error.HTTPError as e:
            e.close()
            if e.code == 404:
                raise E.bad(E.OBJECT_NOT_FOUND, "영상 객체 없음", f"{bucket}/{key}") from None
            hint = " — 읽기 전용 자격 · 버킷 정책 확인" if e.code in (401, 403) else ""
            raise E.unavailable(E.STORE_UNAVAILABLE, "영상 저장소 응답 오류", f"HTTP {e.code}{hint}") from None
        except OSError as e:   # URLError · 시간 초과 · 연결 끊김
            raise E.unavailable(E.STORE_UNAVAILABLE, "영상 저장소 연결 실패", type(e).__name__) from None


def store_from_env(env: Mapping[str, str] = os.environ) -> VideoStore | None:
    kind = env.get("ATOM_AIP_VIDEO_STORE", "").strip().lower()
    if kind == "local":
        root = env.get("ATOM_AIP_VIDEO_LOCAL_ROOT", "")
        return LocalVideoStore(Path(root)) if root else None
    if kind == "s3":
        return S3VideoStore(env.get("ATOM_AIP_VIDEO_S3_ENDPOINT", ""), env.get("ATOM_AIP_VIDEO_S3_REGION", "us-east-1"),
                            env.get("ATOM_AIP_VIDEO_S3_ACCESS_KEY", ""), env.get("ATOM_AIP_VIDEO_S3_SECRET_KEY", ""),
                            env.get("ATOM_AIP_VIDEO_S3_BUCKET_PREFIX", ""),
                            env.get("ATOM_AIP_VIDEO_S3_SESSION_TOKEN") or None,
                            float(env.get("ATOM_AIP_VIDEO_S3_TIMEOUT_SEC", "60")))
    return None


def free_bytes(path: Path) -> int:
    return shutil.disk_usage(path).free
