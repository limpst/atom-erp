// 드론 점검 파이프라인 화면의 순수 계산(화면 · 서버 없이 시험) — 형식 · 해시 · 구역 입력 · KST 시각 · 상태 표시.
import 'dart:typed_data';

import 'package:crypto/crypto.dart' as crypto;

import '../../widgets/common.dart' show Tone;

/// 바이트 SHA-256(소문자 16진수) — 서버가 다시 계산해 비교한다
String sha256Hex(Uint8List bytes) => crypto.sha256.convert(bytes).toString();

/// 영상 파일 이름 → 서버가 받는 MIME(mp4 · mov). 그 밖은 mp4 로 신고(서버가 앞 바이트로 다시 확인)
String videoMimeOf(String fileName) => fileName.toLowerCase().endsWith('.mov') ? 'video/quicktime' : 'video/mp4';

/// 비행 로그 파일 이름 → MIME(core 첨부 비행 로그 용도 허용: PDF · JPEG · PNG · CSV · DAT).
/// CSV 는 서버가 UTF-8 · 수식 무력화본으로 저장하고, DAT(DJI 등 바이너리)는 확장자 .dat · 20 MiB 까지만 받는다.
String logMimeOf(String fileName) {
  final f = fileName.toLowerCase();
  if (f.endsWith('.png')) return 'image/png';
  if (f.endsWith('.jpg') || f.endsWith('.jpeg')) return 'image/jpeg';
  if (f.endsWith('.csv')) return 'text/csv';
  if (f.endsWith('.dat')) return 'application/octet-stream';
  return 'application/pdf';
}

/// 비행 로그 파일 고르기 accept(웹 파일 선택)
const flightLogAccept = 'application/pdf,image/png,image/jpeg,text/csv,.csv,.dat';

/// "yyyy-MM-dd" + "HH:mm"(KST) → UTC ISO-8601. 형식이 틀리면 null
String? kstToUtcIso(String? date, String? hhmm) {
  final d = RegExp(r'^(\d{4})-(\d{2})-(\d{2})$').firstMatch((date ?? '').trim());
  final t = RegExp(r'^(\d{1,2}):(\d{2})$').firstMatch((hhmm ?? '').trim());
  if (d == null || t == null) return null;
  final h = int.parse(t.group(1)!), m = int.parse(t.group(2)!);
  if (h > 23 || m > 59) return null;
  final utc = DateTime.utc(int.parse(d.group(1)!), int.parse(d.group(2)!), int.parse(d.group(3)!), h, m).subtract(const Duration(hours: 9));
  return utc.toIso8601String();
}

/// 서버 시각(UTC ISO) → "yyyy-MM-dd HH:mm" KST
String fmtKst(Object? iso) {
  final t = DateTime.tryParse('${iso ?? ''}');
  if (t == null) return '—';
  final k = t.toUtc().add(const Duration(hours: 9));
  String two(int v) => v.toString().padLeft(2, '0');
  return '${k.year}-${two(k.month)}-${two(k.day)} ${two(k.hour)}:${two(k.minute)}';
}

/// 구역 · 경로 입력 "lng,lat[,alt]; lng,lat[,alt]; …" → [[lng, lat(, alt)], …]. 점이 [min] 개보다 적거나 숫자가 아니면 null
List<List<double>>? parsePoints(String? text, {int min = 1}) {
  final out = <List<double>>[];
  for (final part in (text ?? '').split(RegExp(r'[;\n]'))) {
    final p = part.trim();
    if (p.isEmpty) continue;
    final xs = p.split(',').map((e) => double.tryParse(e.trim())).toList();
    if (xs.length < 2 || xs.length > 3 || xs.any((x) => x == null)) return null;
    final lng = xs[0]!, lat = xs[1]!;
    if (lng < -180 || lng > 180 || lat < -90 || lat > 90) return null;
    out.add([for (final x in xs) x!]);
  }
  return out.length < min ? null : out;
}

const flightPlanStatusLabel = <String, String>{
  'DRAFT': '작성',
  'SUBMITTED': '제출(승인 대기)',
  'APPROVED': '승인',
  'REJECTED': '반려',
  'COMPLETED': '비행 완료',
  'CANCELLED': '취소',
};

/// 상태 진행 표시용(반려 · 취소는 따로 배지)
const flightPlanSteps = <String, String>{
  'DRAFT': '작성',
  'SUBMITTED': '제출',
  'APPROVED': '승인',
  'COMPLETED': '비행 기록',
};

const flightCheckLabel = <String, String>{
  'PILOT_QUALIFICATION': '조종자 자격',
  'DRONE_INSURANCE': '기체 보험',
  'DRONE_CALIBRATION': '기체 검교정 · 상태',
  'AUTHORITY_APPROVAL': '관할 기관 비행승인',
  'ALTITUDE_LIMIT': '고도 상한',
  'RESERVATION': '장비 예약',
  'CHECKOUT': '장비 반출',
};

const videoStatusLabel = <String, String>{'UPLOADING': '업로드 대기', 'STORED': '보관(WORM)', 'REJECTED': '거부'};

const geoSourceLabel = <String, String>{'TELEMETRY': '영상 텔레메트리', 'TRACK_INTERPOLATED': '비행 기록 보간', 'NONE': '위치 없음'};

Tone planTone(Object? s) => switch ('$s') {
      'APPROVED' || 'COMPLETED' => Tone.ok,
      'SUBMITTED' => Tone.info,
      'REJECTED' || 'CANCELLED' => Tone.danger,
      _ => Tone.warn,
    };

/// 검사 1건 표시 색: 통과 ok · 실패 BLOCK danger · 실패 WARN warn
Tone checkTone(Map<String, dynamic> c) => c['ok'] == true ? Tone.ok : (c['level'] == 'BLOCK' ? Tone.danger : Tone.warn);

/// 제출 · 승인을 막는 검사(BLOCK 실패) 이름
List<String> blockingChecks(List<Map<String, dynamic>> checks) =>
    [for (final c in checks) if (c['level'] == 'BLOCK' && c['ok'] != true) '${flightCheckLabel[c['code']] ?? c['code']}'];

/// 프레임 위치 한 줄(갤러리 카드)
String geoText(Map<String, dynamic> f) {
  if (f['lat'] == null || f['lng'] == null) return '위치 없음';
  final alt = f['altM'] == null ? '' : ' · ${f['altM']} m';
  return '${f['lat']}, ${f['lng']}$alt (${geoSourceLabel[f['geoSource']] ?? f['geoSource']})';
}

/// 균열 Job · 제안 상태 한 줄
String crackText(Map<String, dynamic> f) {
  final st = '${f['crackStatus'] ?? '—'}';
  final n = f['suggestions'] ?? 0, p = f['pendingSuggestions'] ?? 0, l = f['linkedDefects'] ?? 0;
  return '균열 검출 $st · 제안 $n(검토 대기 $p) · 결함 연결 $l';
}
