/// 균열 라벨링 직무 화면의 순수 로직(시험 대상) — 박스 만들기 · 제출 본문 · 검사 · 작업량 · 휴식 알림 · 단축키 표.
/// 서버 계약: /api/v1/aip/label-tasks/{id}/submission {crackType, confidence, boxes[[x0,y0,x1,y1]], polygons, durationSec}.
library;

/// 균열 유형(서버 LabelingService.CRACK_TYPES 와 같은 순서) — 단축키 1~6
const crackTypeLabels = <String, String>{
  'NONE': '균열 없음',
  'HORIZONTAL': '가로 균열',
  'VERTICAL': '세로 균열',
  'DIAGONAL': '대각선 균열',
  'MAP': '망상(그물) 균열',
  'OTHER': '기타',
};

/// 확신도 — 단축키 Q · W · E
const confidenceLabels = <String, String>{'LOW': '낮음', 'MEDIUM': '보통', 'HIGH': '높음'};
const confidenceKeys = <String, String>{'LOW': 'Q', 'MEDIUM': 'W', 'HIGH': 'E'};

const labelTaskStatusLabels = <String, String>{
  'OPEN': '대기',
  'IN_PROGRESS': '작업 중',
  'SUBMITTED': '제출(검수 대기)',
  'AGREED': '이중 라벨 합의',
  'ADJUDICATION': '불일치(검수 필요)',
  'DONE': '승인',
  'DISCARDED': '반려',
};

/// 작업 단계(한 화면에 한 단계)
enum LabelStep { locate, type, confidence, confirm }

const stepTitles = <LabelStep, String>{
  LabelStep.locate: '1. 균열 위치 표시',
  LabelStep.type: '2. 균열 유형 고르기',
  LabelStep.confidence: '3. 확신도 고르기',
  LabelStep.confirm: '4. 확인 · 제출',
};

/// 정규화 박스(사진 기준 0~1)
class NormBox {
  const NormBox(this.x0, this.y0, this.x1, this.y1);
  final double x0, y0, x1, y1;

  /// 두 점(순서 무관)으로 만든다. 0~1 밖은 잘라 낸다
  factory NormBox.fromCorners(double ax, double ay, double bx, double by) {
    double c(double v) => v < 0 ? 0 : (v > 1 ? 1 : v);
    return NormBox(c(ax < bx ? ax : bx), c(ay < by ? ay : by), c(ax < bx ? bx : ax), c(ay < by ? by : ay));
  }

  /// 너무 작은 박스(한 변 1 % 미만)는 실수로 본다
  bool get usable => x1 - x0 >= 0.01 && y1 - y0 >= 0.01;

  List<double> toJson() => [_r(x0), _r(y0), _r(x1), _r(y1)];

  static double _r(double v) => (v * 10000).roundToDouble() / 10000;

  /// 스크린리더 · 목록 표시용 설명(퍼센트)
  String describe(int index) => '박스 ${index + 1}: 가로 ${_pct(x0)} ~ ${_pct(x1)}, 세로 ${_pct(y0)} ~ ${_pct(y1)}';

  static String _pct(double v) => '${(v * 100).round()} %';
}

/// 작업 중 입력 상태
class LabelDraft {
  final boxes = <NormBox>[];
  String? crackType;
  String? confidence;

  /// 첫 번째 꼭짓점(두 번 눌러 박스 만들기 — 끌기 없이 한 손가락 · 스위치 입력도 가능, WCAG 2.5.7)
  (double, double)? pendingCorner;

  /// 사진 위를 한 번 누름: 첫 점이면 기억, 둘째 점이면 박스 추가. 반환 = 추가된 박스(없으면 null)
  NormBox? tap(double u, double v) {
    final p = pendingCorner;
    if (p == null) {
      pendingCorner = (u, v);
      return null;
    }
    pendingCorner = null;
    final b = NormBox.fromCorners(p.$1, p.$2, u, v);
    if (!b.usable) return null;
    boxes.add(b);
    return b;
  }

  /// 제출 전 확인 — 문제 문장 목록(비면 제출 가능)
  List<String> problems() {
    final out = <String>[];
    if (crackType == null) out.add('균열 유형을 고르세요.');
    if (confidence == null) out.add('확신도를 고르세요.');
    if (crackType == 'NONE' && boxes.isNotEmpty) out.add('균열 없음에는 박스를 넣지 않습니다. 박스를 지우세요.');
    if (crackType != null && crackType != 'NONE' && boxes.isEmpty) out.add('균열 위치를 박스로 1개 이상 표시하세요.');
    return out;
  }

  Map<String, dynamic> toJson(int durationSec) => {
    'crackType': crackType,
    'confidence': confidence,
    'boxes': [for (final b in boxes) b.toJson()],
    'polygons': const [],
    'durationSec': durationSec,
  };
}

/// 휴식 알림: 마지막 휴식 뒤 [everyMinutes] 분이 지나면 true
bool breakDue(DateTime lastBreak, DateTime now, int everyMinutes) =>
    everyMinutes > 0 && now.difference(lastBreak).inMinutes >= everyMinutes;

/// 오늘 작업량 한 줄(제출 n건 · 작업 m분)
String workloadText(Map<String, dynamic>? today) {
  final n = (today?['submitted'] as num?)?.toInt() ?? 0;
  final sec = (today?['activeSeconds'] as num?)?.toInt() ?? 0;
  return '오늘 제출 $n건 · 작업 ${(sec / 60).round()}분';
}

/// 이중 라벨 합의 요약(검수 화면)
String agreementText(Map<String, dynamic>? a) {
  if (a == null) return '제출이 2건이 아니라 비교하지 않습니다.';
  final same = a['sameType'] == true ? '유형 같음' : '유형 다름';
  final iou = (a['iou'] as num?)?.toDouble();
  final iouText = iou == null ? 'IoU —' : 'IoU ${iou.toStringAsFixed(3)}';
  return '$same · $iouText (기준 ${a['minIou']}) → ${a['agreed'] == true ? '합의' : '불일치'}';
}
