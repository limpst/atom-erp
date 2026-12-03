// 결함 진행 추적 화면의 순수 계산 — 그래프 계열 · 표시 문구(서버 GET /fld/defects/{id}/lineage 응답 기준).
import '../../api/http_client.dart';

/// 승계 상태 5종(05 FSD BR-FLD-005 원문) + 옛 값 RECURRED(V0061, 표시만). 신규는 이전 결함이 없어 여기 없다.
const successionLabel = <String, String>{
  'PROGRESSED': '진전',
  'UNCHANGED': '동일',
  'REPAIRED': '보수',
  'DISAPPEARED': '미발견',
  'INACCESSIBLE': '접근 불가',
  'RECURRED': '보수 후 재발(이전 값 · 설계 5종 밖)',
};

/// 이전 결함 → 다음 결함 연결에 고르는 상태(서버 LINK_SUCCESSIONS)
const linkSuccessionLabel = <String, String>{
  'PROGRESSED': '진전',
  'UNCHANGED': '동일',
  'REPAIRED': '보수',
};

/// 다음 결함이 없는 상태(회차 단위 carry, 서버 CARRY_STATUSES). 접근 불가는 사유 5자 이상
const carryStatusLabel = <String, String>{
  'REPAIRED': '보수되어 없음',
  'DISAPPEARED': '미발견',
  'INACCESSIBLE': '접근 불가',
};

/// 승계 상태 표시 문구 — 모르는 값은 그대로, 없으면 "—"
String successionText(Object? v) => v == null ? '—' : (successionLabel['$v'] ?? '$v');

/// 진행성 판단(서버 DefectLineage.assess)
const assessmentLabel = <String, String>{
  'PROGRESSING': '진행 중',
  'STABLE': '변화 작음',
  'REPAIRED': '보수됨',
  'INSUFFICIENT': '관측 부족',
};

const candidateLevelLabel = <String, String>{'STRONG': '강', 'CANDIDATE': '후보', 'WEAK': '약'};

num? _n(Object? v) => v is num ? v : num.tryParse('${v ?? ''}');

/// 그래프 계열: x = 관측일, 폭(mm) · 길이(m) — 값 없는 회차는 null(선이 건너뛴다)
class TrendSeries {
  TrendSeries(this.labels, this.widthMm, this.lengthM);
  final List<String> labels;
  final List<num?> widthMm;
  final List<num?> lengthM;
  bool get hasWidth => widthMm.whereType<num>().isNotEmpty;
  bool get hasLength => lengthM.whereType<num>().isNotEmpty;
}

TrendSeries seriesFrom(List<Json> points) => TrendSeries(
      [for (final p in points) '${p['observedOn'] ?? ''}'],
      [for (final p in points) _n(p['widthMm'])],
      [for (final p in points) _n(p['lengthM'])],
    );

/// 속도 문구: "+0.075 mm/년" · 값 없음 "—"
String rateText(Object? v, [String unit = 'mm/년']) {
  final n = _n(v);
  if (n == null) return '—';
  final s = n.toStringAsFixed(3);
  return '${n > 0 ? '+' : ''}$s $unit';
}

/// 보고서 "진행성 판단" 근거 한 줄(사람이 고쳐 쓰는 초안) — 관측 기간 · 폭 · 길이 변화 · 속도
String evidenceSentence(Json timeline) {
  final pts = asList(timeline['points']);
  final sum = asJson(timeline['summary']);
  final rates = asJson(sum['rates']);
  if (pts.length < 2) return '이전 회차와 연결된 관측이 없어 진행성을 판단할 근거가 부족합니다.';
  final first = pts.first, last = pts.last;
  String v(Object? x, String unit, int d) => _n(x) == null ? '미측정' : '${_n(x)!.toStringAsFixed(d)}$unit';
  return '${first['observedOn']} ~ ${last['observedOn']} (${pts.length}회 관측) 균열폭 ${v(first['widthMm'], 'mm', 2)} → ${v(last['widthMm'], 'mm', 2)}'
      ' (${rateText(rates['widthMmPerYear'])}), 길이 ${v(first['lengthM'], 'm', 2)} → ${v(last['lengthM'], 'm', 2)}'
      ' (${rateText(rates['lengthMmPerYear'])}) — 판단: ${assessmentLabel['${sum['assessment']}'] ?? sum['assessment']}.';
}
