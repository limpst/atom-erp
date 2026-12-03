"""드론 영상 텔레메트리 파싱 — DJI 자막 트랙(SRT) · mp4 위치 태그(ISO 6709).

지원 형식(합성 예시로 시험, tests/test_video_telemetry.py):
- DJI 신형(Mini · Air 2 · Mavic 3 등): ``[latitude: 37.503500] [longitude: 127.003500] [rel_alt: 45.000 abs_alt: 120.500]``
- DJI Mavic 2 계열: ``[latitude : 37.5035] [longtitude : 127.0035] [altitude: 45.0]`` (``longtitude`` 오타 그대로)
- DJI Phantom 계열: ``GPS(127.0035,37.5035,19) BAROMETER:45.0`` (GPS 괄호 안은 **경도, 위도** 순서)
- 각 자막 블록의 날짜 줄 ``2031-03-01 10:08:00.000`` = 기체 시계(시간대 없음) → ``telemetryTime`` 으로만 전달

고도(altM) 우선순위: rel_alt(이륙점 기준) → altitude → BAROMETER → abs_alt(해발). 비행 계획 고도 한도(AGL)와 같은 기준을 먼저 쓴다.
위도 · 경도가 0 · 0 이면(GPS 미수신 때 DJI 가 0 을 적는다) 위치 없음으로 본다.
"""
from __future__ import annotations

import re
from dataclasses import dataclass

_TIME = re.compile(r"(\d{1,2}):(\d{2}):(\d{2})[,.](\d{1,3})")
_ARROW = re.compile(r"^\s*(\S+)\s*-->\s*(\S+)")
_TAG = re.compile(r"<[^>]{0,200}>")
_NUM = r"([+-]?\d+(?:\.\d+)?)"
_LAT = re.compile(r"\[\s*latitude\s*:\s*" + _NUM, re.I)
_LNG = re.compile(r"\[\s*long(?:t)?itude\s*:\s*" + _NUM, re.I)
_REL_ALT = re.compile(r"rel_alt\s*:\s*" + _NUM, re.I)
_ABS_ALT = re.compile(r"abs_alt\s*:\s*" + _NUM, re.I)
_ALTITUDE = re.compile(r"\[\s*altitude\s*:\s*" + _NUM, re.I)
_GPS = re.compile(r"GPS\s*\(\s*" + _NUM + r"\s*,\s*" + _NUM + r"(?:\s*,\s*" + _NUM + r")?\s*\)", re.I)
_BARO = re.compile(r"BAROMETER\s*:\s*" + _NUM, re.I)
_STAMP = re.compile(r"(\d{4}-\d{2}-\d{2})[ T](\d{2}:\d{2}:\d{2}(?:[.,]\d{1,6})?)")
_ISO6709 = re.compile(r"^\s*([+-]\d{1,2}(?:\.\d+)?)([+-]\d{1,3}(?:\.\d+)?)([+-]\d+(?:\.\d+)?)?(?:CRS[^/]*)?/?\s*$")

#: 큰 자막 트랙 방어 — 이보다 긴 텍스트 · 블록 수는 앞부분만 본다
MAX_SRT_CHARS = 16 * 1024 * 1024
MAX_CUES = 200_000
#: 프레임 시각에 맞는 자막 블록이 없을 때 가장 가까운 블록을 쓰는 허용 차이(ms)
NEAREST_TOLERANCE_MS = 1000


@dataclass(frozen=True)
class Fix:
    lat: float
    lng: float
    alt_m: float | None


@dataclass(frozen=True)
class Cue:
    start_ms: int
    end_ms: int
    fix: Fix | None
    stamp: str | None   # 기체 시계(시간대 없음) ISO 형식 'YYYY-MM-DDTHH:MM:SS.sss'


def _ms(s: str) -> int | None:
    m = _TIME.search(s)
    if not m:
        return None
    h, mi, se, frac = m.groups()
    return ((int(h) * 60 + int(mi)) * 60 + int(se)) * 1000 + int(frac.ljust(3, "0")[:3])


def _valid(lat: float, lng: float) -> bool:
    return -90 <= lat <= 90 and -180 <= lng <= 180 and not (lat == 0 and lng == 0)


def parse_fix(text: str) -> Fix | None:
    """자막 블록 1개의 본문에서 위치 · 고도를 읽는다. 위치가 없거나 범위 밖 · 0,0 이면 None."""
    t = _TAG.sub(" ", text)
    lat = lng = None
    la, lo = _LAT.search(t), _LNG.search(t)
    if la and lo:
        lat, lng = float(la.group(1)), float(lo.group(1))
    else:
        g = _GPS.search(t)
        if g:
            lng, lat = float(g.group(1)), float(g.group(2))   # DJI 구형: GPS(경도, 위도, 위성 수)
    if lat is None or lng is None or not _valid(lat, lng):
        return None
    alt = None
    for rx in (_REL_ALT, _ALTITUDE, _BARO, _ABS_ALT):
        m = rx.search(t)
        if m:
            alt = float(m.group(1))
            break
    return Fix(lat, lng, alt)


def parse_srt(text: str) -> list[Cue]:
    """SRT 전체 → 시작 시각 순 블록 목록. 형식이 틀린 블록은 건너뛴다(예외를 내지 않는다)."""
    text = text[:MAX_SRT_CHARS].replace("\r\n", "\n").replace("\r", "\n")
    cues: list[Cue] = []
    for block in re.split(r"\n\s*\n", text):
        lines = block.strip("\n").split("\n")
        idx = next((i for i, ln in enumerate(lines[:3]) if "-->" in ln), None)
        if idx is None:
            continue
        m = _ARROW.match(lines[idx])
        if not m:
            continue
        a, b = _ms(m.group(1)), _ms(m.group(2))
        if a is None or b is None:
            continue
        body = "\n".join(lines[idx + 1:])
        st = _STAMP.search(_TAG.sub(" ", body))
        stamp = f"{st.group(1)}T{st.group(2).replace(',', '.')}" if st else None
        cues.append(Cue(a, max(a, b), parse_fix(body), stamp))
        if len(cues) >= MAX_CUES:
            break
    cues.sort(key=lambda c: c.start_ms)
    return cues


def cue_at(cues: list[Cue], t_ms: int, tolerance_ms: int = NEAREST_TOLERANCE_MS) -> Cue | None:
    """t_ms 를 덮는 블록(start ≤ t < end, 끝 블록은 end 포함) → 없으면 허용 차이 안의 가장 가까운 블록."""
    best, best_d = None, None
    for c in cues:
        if c.start_ms <= t_ms < c.end_ms or (c.start_ms == c.end_ms == t_ms):
            return c
        d = min(abs(t_ms - c.start_ms), abs(t_ms - c.end_ms))
        if best_d is None or d < best_d:
            best, best_d = c, d
    if best is not None and best_d is not None and best_d <= tolerance_ms:
        return best
    return None


def parse_iso6709(value: str | None) -> Fix | None:
    """mp4 위치 태그(예: ``+37.5035+127.0035+045.000/``) → Fix. 형식이 다르거나 0,0 이면 None."""
    if not value:
        return None
    m = _ISO6709.match(value)
    if not m:
        return None
    lat, lng = float(m.group(1)), float(m.group(2))
    if not _valid(lat, lng):
        return None
    return Fix(lat, lng, float(m.group(3)) if m.group(3) else None)
