import 'package:material_ui/material_ui.dart';

import '../../api/http_client.dart';
import '../../widgets/common.dart';
import '../../widgets/data_table_view.dart';
import '../../widgets/line_chart.dart';
import '../../widgets/loader.dart';

/// 장애인 표준사업장 인증 유지 지표 API(서버 V0069 · /api/v1/hrq/standard-workplace).
/// module_apis.dart 는 공유 파일이라 이 화면 전용 client 를 여기에 둔다.
class StandardWorkplaceApi {
  StandardWorkplaceApi(this.c);
  final ApiClient c;
  Future<Json> metrics({String? from, String? to}) => c.obj('/hrq/standard-workplace/metrics', {'from': from, 'to': to});
  Future<List<Json>> rules() => c.list('/hrq/standard-workplace/rules');

  /// 개인별 명단(이름 가림) — 조회마다 서버 감사 로그 VIEW_PII
  Future<Json> roster(String ym) => c.obj('/hrq/standard-workplace/roster', {'ym': ym});
}

extension StandardWorkplaceApiCtx on BuildContext {
  StandardWorkplaceApi get standardWorkplace => StandardWorkplaceApi(api.client);
}

const swCheckLabels = <String, String>{
  'MIN_DISABLED_COUNT': '장애인 근로자 수',
  'MIN_DISABLED_RATIO': '장애인 비율(상시근로자 중)',
  'MIN_SEVERE_SHARE': '중증 비율(장애인 중)',
  'MIN_SEVERE_COUNT_RATIO': '중증장애인 수(상시근로자 대비)',
  'MIN_WAGE_HOURLY': '최저임금 미만 지급 인원',
};
const swStatusLabels = <String, String>{'PASS': '충족', 'FAIL': '미달', 'UNKNOWN': '판단 불가', 'EXEMPT': '적용 제외'};

Tone swTone(Object? s) => switch ('$s') {
  'PASS' => Tone.ok,
  'FAIL' => Tone.danger,
  'EXEMPT' => Tone.info,
  _ => Tone.warn,
};

/// 비율 → "44.0 %"(null 은 —)
String swPct(Object? v) {
  final n = v is num ? v : num.tryParse('$v');
  return n == null ? '—' : '${(n * 1000).round() / 10} %';
}

/// 검사 한 줄 값(인원 · 비율 · 미만 인원)
String swCheckValue(Json c) {
  final code = '${c['code']}';
  final required = c['required'];
  // V0072(법령 대조): 비율 기준은 필요 인원 = ⌊상시근로자 × 비율⌋(+ 가산 인원)으로 판정 — 서버가 required 를 준다
  if (code == 'MIN_DISABLED_RATIO' && required != null) {
    return '${swPct(c['actual'])} · 필요 $required명 (기준 ${swPct(c['threshold'])}, 소수점 버림)';
  }
  if (code == 'MIN_SEVERE_COUNT_RATIO') {
    return '${c['actual'] ?? '—'}명 (필요 ${required ?? '—'}명 · 상시근로자 × ${swPct(c['threshold'])} + 구간 가산)';
  }
  if (code == 'MIN_DISABLED_RATIO' || code == 'MIN_SEVERE_SHARE') return '${swPct(c['actual'])} (기준 ${swPct(c['threshold'])} 이상)';
  if (code == 'MIN_WAGE_HOURLY') return '${c['actual'] ?? '—'}명 (시간급 기준 ${fmtMoney(c['threshold'])}원)';
  return '${c['actual'] ?? '—'}명 (기준 ${c['threshold'] ?? '—'}명 이상)';
}

/// 규칙 행의 상시근로자 구간(V0072 중증 구간) — "100~299명", 구간 없는 행은 빈칸
String swHeadcountBand(Json r) {
  final min = r['headcountMin'] as num?;
  final max = r['headcountMax'] as num?;
  if ((min == null || min == 0) && max == null) return '';
  return max == null ? '$min명 이상' : '$min~${max - 1}명';
}

/// 장애인 표준사업장 고용 지표 대시보드(EXEC · ADMIN · AUDITOR). 개인별 명단은 ADMIN · AUDITOR 만, 누를 때마다 감사 기록.
class StandardWorkplacePage extends StatefulWidget {
  const StandardWorkplacePage({super.key});
  @override
  State<StandardWorkplacePage> createState() => _StandardWorkplacePageState();
}

class _StandardWorkplacePageState extends State<StandardWorkplacePage> {
  String? _rosterYm;

  @override
  Widget build(BuildContext context) {
    final api = context.standardWorkplace;
    final canRoster = context.hasRole(['ADMIN', 'AUDITOR']);
    final canWrite = context.hasRole(['ADMIN']);
    return PageScaffold(
      title: '표준사업장 고용 지표',
      // 입력 화면으로(2026-12-03 묶음 Q) — 장애 정보 · 월 임금 조회는 ADMIN · AUDITOR, 입력 · CSV 는 ADMIN
      actions: [
        if (canRoster) TextButton(key: const ValueKey('sw-go-disability'), onPressed: () => context.go('/hrq/disability'), child: const Text('장애 정보 입력')),
        if (canRoster) TextButton(key: const ValueKey('sw-go-wages'), onPressed: () => context.go('/hrq/wages'), child: const Text('월 임금 입력')),
        if (canWrite) TextButton(key: const ValueKey('sw-go-imports'), onPressed: () => context.go('/hrq/imports'), child: const Text('CSV 일괄 업로드')),
      ],
      children: [
        Loader<Json>(
          load: () => api.metrics(),
          builder: (c, m, _) {
            final months = [for (final x in (m['months'] as List? ?? const [])) asJson(x)];
            if (months.isEmpty) return const Banner2('계산할 달이 없습니다.');
            final last = months.last;
            final checks = [for (final x in (last['checks'] as List? ?? const [])) asJson(x)];
            return Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                if (months.any((x) => x['allRulesVerified'] != true))
                  const Banner2(
                    '⚠️ 확인 필요 — 요건 수치(인원 · 비율 · 최저임금)는 법령 · 고시 원문과 대조하기 전 값입니다. '
                    '판정은 참고용입니다. 재직자는 월말 재직 인원으로 셉니다(법령의 상시근로자 산정과 다를 수 있음).',
                    tone: Tone.warn,
                  ),
                Section(
                  title: '${_ymLabel('${last['yearMonth']}')} 현황',
                  actions: [StatusBadge('종합 ${swStatusLabels['${last['overall']}'] ?? last['overall']}', tone: swTone(last['overall']))],
                  child: Wrap(
                    spacing: 12,
                    runSpacing: 12,
                    children: [
                      Kpi('상시근로자', '${last['headcount']}명'),
                      Kpi('장애인 근로자', '${last['disabledCount']}명 · ${swPct(last['disabledRatio'])}'),
                      Kpi('중증', '${last['severeCount']}명 · ${swPct(last['severeShare'])}'),
                      Kpi(
                        '최저임금 미만',
                        '${last['wageBelowMinimum']}명',
                        tone: (last['wageBelowMinimum'] as num? ?? 0) > 0 ? Tone.danger : Tone.none,
                      ),
                      Kpi('임금 자료 없음', '${last['wageMissing']}명', tone: (last['wageMissing'] as num? ?? 0) > 0 ? Tone.warn : Tone.none),
                    ],
                  ),
                ),
                Section(
                  title: '요건별 판정',
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.stretch,
                    children: [
                      for (final ch in checks)
                        Semantics(
                          container: true,
                          label:
                              '${swCheckLabels['${ch['code']}']}: ${swCheckValue(ch)}, ${swStatusLabels['${ch['status']}']}'
                              '${ch['verified'] == true ? '' : ', 기준값 확인 필요'}',
                          child: ExcludeSemantics(
                            child: Padding(
                              padding: const EdgeInsets.symmetric(vertical: 6),
                              child: Wrap(
                                spacing: 8,
                                runSpacing: 4,
                                crossAxisAlignment: WrapCrossAlignment.center,
                                children: [
                                  StatusBadge(swStatusLabels['${ch['status']}'] ?? '${ch['status']}', tone: swTone(ch['status'])),
                                  Text('${swCheckLabels['${ch['code']}'] ?? ch['code']}: ${swCheckValue(ch)}'),
                                  if (ch['verified'] != true) const StatusBadge('⚠️ 확인 필요', tone: Tone.warn),
                                ],
                              ),
                            ),
                          ),
                        ),
                    ],
                  ),
                ),
                Section(
                  title: '월별 추이',
                  child: LineChart(
                    height: 200,
                    yTitle: '비율(%)',
                    xLabels: [for (final x in months) _ymLabel('${x['yearMonth']}')],
                    series: [
                      Series('장애인 비율(%)', [for (final x in months) _pctNum(x['disabledRatio'])], Colors.blue),
                      Series('중증 비율(%)', [for (final x in months) _pctNum(x['severeShare'])], Colors.deepOrange),
                    ],
                  ),
                ),
                Section(
                  title: '월별 표',
                  child: DataTableView<Json>(
                    rows: months,
                    columns: [
                      Col('연월', (x) => x['yearMonth']),
                      Col('재직', (x) => x['headcount'], numeric: true),
                      Col('장애인', (x) => x['disabledCount'], numeric: true),
                      Col('장애인 비율', (x) => x['disabledRatio'], text: (x) => swPct(x['disabledRatio'])),
                      Col('중증', (x) => x['severeCount'], numeric: true),
                      Col('중증 비율', (x) => x['severeShare'], text: (x) => swPct(x['severeShare'])),
                      Col('최저임금 미만', (x) => x['wageBelowMinimum'], numeric: true),
                      Col(
                        '종합',
                        (x) => x['overall'],
                        cell: (x) => StatusBadge(swStatusLabels['${x['overall']}'] ?? '${x['overall']}', tone: swTone(x['overall'])),
                      ),
                    ],
                    actions: canRoster
                        ? (x) => [TextButton(onPressed: () => _openRoster('${x['yearMonth']}'), child: const Text('명단'))]
                        : null,
                  ),
                ),
                Section(
                  title: '요건 기준값(시행일별)',
                  child: DataTableView<Json>(
                    rows: [for (final x in (m['rules'] as List? ?? const [])) asJson(x)],
                    columns: [
                      Col('항목', (r) => swCheckLabels['${r['code']}'] ?? r['code']),
                      Col('시행일', (r) => r['effectiveFrom']),
                      Col('상시 구간', swHeadcountBand),
                      Col('값', (r) => r['value']),
                      Col('가산', (r) => (r['plusPersons'] as num? ?? 0) > 0 ? '+${r['plusPersons']}명' : ''),
                      Col('단위', (r) => r['unit']),
                      Col('확인', (r) => r['verified'] == true ? '확인됨 ${r['checkedOn'] ?? ''}'.trim() : '⚠️ 확인 필요'),
                      Col('조문', (r) => r['article'] ?? ''),
                      Col('근거 메모', (r) => r['sourceNote']),
                    ],
                  ),
                ),
              ],
            );
          },
        ),
        if (canRoster && _rosterYm != null)
          Loader<Json>(
            deps: [_rosterYm],
            load: () => api.roster(_rosterYm!),
            builder: (c, r, _) => Section(
              title: '${_ymLabel('${r['yearMonth']}')} 개인별 명단(이름 가림 · 조회 기록됨)',
              actions: [TextButton(onPressed: () => setState(() => _rosterYm = null), child: const Text('닫기'))],
              child: DataTableView<Json>(
                rows: [for (final x in (r['rows'] as List? ?? const [])) asJson(x)],
                columns: [
                  Col('사번', (x) => x['empNo']),
                  Col('이름', (x) => x['maskedName']),
                  Col('장애', (x) => x['disabled'] == true ? (x['severity'] == 'SEVERE' ? '중증' : '경증') : '—'),
                  Col('시간급(원)', (x) => x['hourlyWage'], text: (x) => fmtMoney(x['hourlyWage'])),
                  Col(
                    '최저임금',
                    (x) => x['minWageStatus'],
                    cell: (x) =>
                        StatusBadge(swStatusLabels['${x['minWageStatus']}'] ?? '${x['minWageStatus']}', tone: swTone(x['minWageStatus'])),
                  ),
                ],
              ),
            ),
          ),
      ],
    );
  }

  Future<void> _openRoster(String ym) async {
    if (!await confirm(context, '개인별 명단에는 장애 정보가 있습니다. 열면 조회 기록(감사 로그)이 남습니다. 열까요?', ok: '열기')) return;
    if (mounted) setState(() => _rosterYm = ym);
  }
}

String _ymLabel(String ym) => ym.length == 6 ? '${ym.substring(0, 4)}-${ym.substring(4)}' : ym;

num? _pctNum(Object? v) {
  final n = v is num ? v : num.tryParse('$v');
  return n == null ? null : (n * 1000).round() / 10;
}
