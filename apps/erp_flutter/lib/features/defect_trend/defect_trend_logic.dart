// 결함 진행 추적 화면의 순수 계산 — 그래프 계열 · 표시 문구(서버 GET /fld/defects/{id}/lineage 응답 기준).
// 문구는 현재 화면 언어(AppLocale, docs/I18N.md "전역 언어 값")를 따른다. ko 결과는 묶음 X 전과 같다.
import '../../api/http_client.dart';
import '../../l10n/l10n.dart';

/// 승계 상태 5종(05 FSD BR-FLD-005 원문) + 옛 값 RECURRED(V0061, 표시만). 신규는 이전 결함이 없어 여기 없다.
Map<String, String> get successionLabel {
  final t = AppLocale.strings;
  return {
    'PROGRESSED': t.trendSuccProgressed,
    'UNCHANGED': t.trendSuccUnchanged,
    'REPAIRED': t.trendSuccRepaired,
    'DISAPPEARED': t.trendSuccDisappeared,
    'INACCESSIBLE': t.trendSuccInaccessible,
    'RECURRED': t.trendSuccRecurred,
  };
}

/// 이전 결함 → 다음 결함 연결에 고르는 상태(서버 LINK_SUCCESSIONS)
Map<String, String> get linkSuccessionLabel {
  final t = AppLocale.strings;
  return {'PROGRESSED': t.trendSuccProgressed, 'UNCHANGED': t.trendSuccUnchanged, 'REPAIRED': t.trendSuccRepaired};
}

/// 다음 결함이 없는 상태(회차 단위 carry, 서버 CARRY_STATUSES). 접근 불가는 사유 5자 이상
Map<String, String> get carryStatusLabel {
  final t = AppLocale.strings;
  return {'REPAIRED': t.trendCarryRepaired, 'DISAPPEARED': t.trendSuccDisappeared, 'INACCESSIBLE': t.trendSuccInaccessible};
}

/// 승계 상태 표시 문구 — 모르는 값은 그대로, 없으면 "—"
String successionText(Object? v) => v == null ? '—' : (successionLabel['$v'] ?? '$v');

/// 진행성 판단(서버 DefectLineage.assess)
Map<String, String> get assessmentLabel {
  final t = AppLocale.strings;
  return {
    'PROGRESSING': t.trendAssessProgressing,
    'STABLE': t.trendAssessStable,
    'REPAIRED': t.trendAssessRepaired,
    'INSUFFICIENT': t.trendAssessInsufficient,
  };
}

Map<String, String> get candidateLevelLabel {
  final t = AppLocale.strings;
  return {'STRONG': t.trendLevelStrong, 'CANDIDATE': t.trendLevelCandidate, 'WEAK': t.trendLevelWeak};
}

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

/// 속도 문구: "+0.075 mm/년" · 값 없음 "—". [unit] 이 없으면 현재 언어의 mm/년
String rateText(Object? v, [String? unit]) {
  final n = _n(v);
  if (n == null) return '—';
  final s = n.toStringAsFixed(3);
  return '${n > 0 ? '+' : ''}$s ${unit ?? AppLocale.strings.trendUnitMmPerYear}';
}

/// 보고서 "진행성 판단" 근거 한 줄(사람이 고쳐 쓰는 초안) — 관측 기간 · 폭 · 길이 변화 · 속도
String evidenceSentence(Json timeline) {
  final t = AppLocale.strings;
  final pts = asList(timeline['points']);
  final sum = asJson(timeline['summary']);
  final rates = asJson(sum['rates']);
  if (pts.length < 2) return t.trendEvidenceInsufficient;
  final first = pts.first, last = pts.last;
  String v(Object? x, String unit, int d) => _n(x) == null ? t.trendNotMeasured : '${_n(x)!.toStringAsFixed(d)}$unit';
  return t.trendEvidenceSentence(
    '${first['observedOn']}',
    '${last['observedOn']}',
    pts.length,
    v(first['widthMm'], 'mm', 2),
    v(last['widthMm'], 'mm', 2),
    rateText(rates['widthMmPerYear']),
    v(first['lengthM'], 'm', 2),
    v(last['lengthM'], 'm', 2),
    rateText(rates['lengthMmPerYear']),
    assessmentLabel['${sum['assessment']}'] ?? '${sum['assessment']}',
  );
}
