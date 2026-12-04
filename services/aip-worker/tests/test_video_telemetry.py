"""텔레메트리 파싱 — DJI SRT 3형식 · 시각 맞춤 · ISO 6709. 합성 좌표만(실제 비행 기록 아님)."""
from atomeng_aip.video import telemetry as T

NEW = """1
00:00:00,000 --> 00:00:01,000
<font size="28">FrameCnt: 1, DiffTime: 1000ms
2031-03-01 10:08:00.000
[iso: 100] [shutter: 1/500.0] [fnum: 2.8] [ev: 0] [latitude: 37.503500] [longitude: 127.003500] [rel_alt: 45.000 abs_alt: 120.500] </font>

2
00:00:01,000 --> 00:00:02,000
<font size="28">FrameCnt: 2, DiffTime: 1000ms
2031-03-01 10:08:01.000
[latitude: 37.503600] [longitude: 127.003600] [rel_alt: 46.000 abs_alt: 121.500] </font>
"""

MAVIC2 = """1\r\n00:00:00,000 --> 00:00:00,033\r\nSrtCnt : 1, DiffTime : 33ms\r\n2031-03-01 10:08:00,123,456\r\n\
[iso : 100] [shutter : 1/320.0] [fnum : 280] [ev : 0] [ct : 5500] [color_md : default] [focal_len : 240] \
[latitude : 35.100001] [longtitude : 129.040002] [altitude: 31.5]\r\n\r\n"""

PHANTOM = """1
00:00:00,000 --> 00:00:01,000
HOME(129.0400,35.1000) 2031.03.01 10:08:00
GPS(129.0401,35.1002,19) BAROMETER:42.7
ISO:100 Shutter:120 EV: Fnum:F2.8
"""


def test_dji_new_format_rel_alt_first_and_camera_clock():
    cues = T.parse_srt(NEW)
    assert len(cues) == 2
    assert cues[0].fix == T.Fix(37.5035, 127.0035, 45.0)          # rel_alt 가 abs_alt 보다 먼저
    assert cues[1].start_ms == 1000 and cues[1].end_ms == 2000
    assert cues[0].stamp == "2031-03-01T10:08:00.000"


def test_dji_mavic2_longtitude_typo_crlf_and_altitude():
    cues = T.parse_srt(MAVIC2)
    assert cues[0].fix == T.Fix(35.100001, 129.040002, 31.5)
    assert cues[0].end_ms == 33


def test_dji_phantom_gps_is_lng_lat_order_and_barometer():
    fix = T.parse_srt(PHANTOM)[0].fix
    assert fix == T.Fix(35.1002, 129.0401, 42.7)


def test_zero_or_out_of_range_position_is_no_fix():
    assert T.parse_fix("[latitude: 0.000000] [longitude: 0.000000] [rel_alt: 1.0]") is None
    assert T.parse_fix("[latitude: 95.0] [longitude: 127.0]") is None
    assert T.parse_fix("[iso: 100] 위치 없음") is None


def test_cue_at_covers_then_nearest_within_tolerance():
    cues = T.parse_srt(NEW)
    assert T.cue_at(cues, 0).fix.lat == 37.5035
    assert T.cue_at(cues, 1500).fix.lat == 37.5036
    assert T.cue_at(cues, 2600).fix.lat == 37.5036      # 끝(2000) 에서 600 ms — 허용 1000 ms 안
    assert T.cue_at(cues, 3500) is None                 # 1500 ms — 허용 밖
    assert T.cue_at([], 0) is None


def test_broken_blocks_are_skipped_not_raised():
    text = "garbage\n\n1\nnot a time --> x\n\n" + NEW
    assert len(T.parse_srt(text)) == 2


def test_iso6709_location_tag():
    assert T.parse_iso6709("+37.5035+127.0035+045.000/") == T.Fix(37.5035, 127.0035, 45.0)
    assert T.parse_iso6709("-33.8688+151.2093/") == T.Fix(-33.8688, 151.2093, None)
    assert T.parse_iso6709("+00.0000+000.0000/") is None
    assert T.parse_iso6709("서울") is None
    assert T.parse_iso6709(None) is None
