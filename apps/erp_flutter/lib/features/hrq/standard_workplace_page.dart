import 'package:material_ui/material_ui.dart';

import '../../api/http_client.dart';
import '../../l10n/l10n.dart';
import '../../widgets/common.dart';
import '../../widgets/data_table_view.dart';
import '../../widgets/line_chart.dart';
import '../../widgets/loader.dart';
import 'hrq_l10n.dart';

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

const swCheckLabels = HrqLabelMap({
  'MIN_DISABLED_COUNT': '장애인 근로자 수',
  'MIN_DISABLED_RATIO': '장애인 비율(상시근로자 중)',
  'MIN_SEVERE_SHARE': '중증 비율(장애인 중)',
  'MIN_SEVERE_COUNT_RATIO': '중증장애인 수(상시근로자 대비)',
  'MIN_WAGE_HOURLY': '최저임금 미만 지급 인원',
}, _checkTr);

String? _checkTr(AppLocalizations t, String c) => switch (c) {
      'MIN_DISABLED_COUNT' => t.hrqSwChkDisabledCount,
      'MIN_DISABLED_RATIO' => t.hrqSwChkDisabledRatio,
      'MIN_SEVERE_SHARE' => t.hrqSwChkSevereShare,
      'MIN_SEVERE_COUNT_RATIO' => t.hrqSwChkSevereCountRatio,
      'MIN_WAGE_HOURLY' => t.hrqSwChkMinWage,
      _ => null,
    };

const swStatusLabels = HrqLabelMap({'PASS': '충족', 'FAIL': '미달', 'UNKNOWN': '판단 불가', 'EXEMPT': '적용 제외'}, _statusTr);

String? _statusTr(AppLocalizations t, String c) =>
    switch (c) { 'PASS' => t.hrqPass, 'FAIL' => t.hrqFail, 'UNKNOWN' => t.hrqSwUnknown, 'EXEMPT' => t.hrqSwExempt, _ => null };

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
  final t = AppLocale.strings;
  final code = '${c['code']}';
  final required = c['required'];
  // V0072(법령 대조): 비율 기준은 필요 인원 = ⌊상시근로자 × 비율⌋(+ 가산 인원)으로 판정 — 서버가 required 를 준다
  if (code == 'MIN_DISABLED_RATIO' && required != null) {
    return t.hrqSwValRatioReq(swPct(c['actual']), '$required', swPct(c['threshold']));
  }
  if (code == 'MIN_SEVERE_COUNT_RATIO') {
    return t.hrqSwValSevereCount('${c['actual'] ?? '—'}', '${required ?? '—'}', swPct(c['threshold']));
  }
  if (code == 'MIN_DISABLED_RATIO' || code == 'MIN_SEVERE_SHARE') return t.hrqSwValRatio(swPct(c['actual']), swPct(c['threshold']));
  if (code == 'MIN_WAGE_HOURLY') return t.hrqSwValWage('${c['actual'] ?? '—'}', fmtMoney(c['threshold']));
  return t.hrqSwValCount('${c['actual'] ?? '—'}', '${c['threshold'] ?? '—'}');
}

/// 규칙 행의 상시근로자 구간(V0072 중증 구간) — "100~299명", 구간 없는 행은 빈칸
String swHeadcountBand(Json r) {
  final min = r['headcountMin'] as num?;
  final max = r['headcountMax'] as num?;
  if ((min == null || min == 0) && max == null) return '';
  final t = AppLocale.strings;
  return max == null ? t.hrqSwBandMin('$min') : t.hrqSwBandRange('$min', '${max - 1}');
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
    final t = context.l10n;
    return PageScaffold(
      title: t.hrqSwTitle,
      // 입력 화면으로(2026-12-03 묶음 Q) — 장애 정보 · 월 임금 조회는 ADMIN · AUDITOR, 입력 · CSV 는 ADMIN
      actions: [
        if (canRoster) TextButton(key: const ValueKey('sw-go-disability'), onPressed: () => context.go('/hrq/disability'), child: Text(t.hrqDisabilityInput)),
        if (canRoster) TextButton(key: const ValueKey('sw-go-wages'), onPressed: () => context.go('/hrq/wages'), child: Text(t.hrqWageInput)),
        if (canWrite) TextButton(key: const ValueKey('sw-go-imports'), onPressed: () => context.go('/hrq/imports'), child: Text(t.hrqCsvUpload)),
      ],
      children: [
        Loader<Json>(
          load: () => api.metrics(),
          builder: (c, m, _) {
            final months = [for (final x in (m['months'] as List? ?? const [])) asJson(x)];
            if (months.isEmpty) return Banner2(t.hrqSwNoMonths);
            final last = months.last;
            final checks = [for (final x in (last['checks'] as List? ?? const [])) asJson(x)];
            return Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                if (months.any((x) => x['allRulesVerified'] != true))
                  Banner2(t.hrqSwUnverifiedBanner, tone: Tone.warn),
                Section(
                  title: t.hrqSwMonthStatus(_ymLabel('${last['yearMonth']}')),
                  actions: [StatusBadge(t.hrqSwOverallBadge('${swStatusLabels['${last['overall']}'] ?? last['overall']}'), tone: swTone(last['overall']))],
                  child: Wrap(
                    spacing: 12,
                    runSpacing: 12,
                    children: [
                      Kpi(t.hrqSwHeadcount, t.hrqPersons('${last['headcount']}')),
                      Kpi(t.hrqSwDisabledWorkers, t.hrqPersonsPct('${last['disabledCount']}', swPct(last['disabledRatio']))),
                      Kpi(t.hrqSevere, t.hrqPersonsPct('${last['severeCount']}', swPct(last['severeShare']))),
                      Kpi(
                        t.hrqSwBelowMin,
                        t.hrqPersons('${last['wageBelowMinimum']}'),
                        tone: (last['wageBelowMinimum'] as num? ?? 0) > 0 ? Tone.danger : Tone.none,
                      ),
                      Kpi(t.hrqSwWageMissing, t.hrqPersons('${last['wageMissing']}'), tone: (last['wageMissing'] as num? ?? 0) > 0 ? Tone.warn : Tone.none),
                    ],
                  ),
                ),
                Section(
                  title: t.hrqSwChecksTitle,
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.stretch,
                    children: [
                      for (final ch in checks)
                        Semantics(
                          container: true,
                          label: ch['verified'] == true
                              ? t.hrqSwCheckSemantics('${swCheckLabels['${ch['code']}']}', swCheckValue(ch), '${swStatusLabels['${ch['status']}']}')
                              : t.hrqSwCheckSemanticsUnverified('${swCheckLabels['${ch['code']}']}', swCheckValue(ch), '${swStatusLabels['${ch['status']}']}'),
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
                                  if (ch['verified'] != true) StatusBadge(t.hrqSwNeedsCheck, tone: Tone.warn),
                                ],
                              ),
                            ),
                          ),
                        ),
                    ],
                  ),
                ),
                Section(
                  title: t.hrqSwTrend,
                  child: LineChart(
                    height: 200,
                    yTitle: t.hrqSwRatioPct,
                    xLabels: [for (final x in months) _ymLabel('${x['yearMonth']}')],
                    series: [
                      Series(t.hrqSwDisabledRatioPct, [for (final x in months) _pctNum(x['disabledRatio'])], Colors.blue),
                      Series(t.hrqSwSevereSharePct, [for (final x in months) _pctNum(x['severeShare'])], Colors.deepOrange),
                    ],
                  ),
                ),
                Section(
                  title: t.hrqSwMonthlyTable,
                  child: DataTableView<Json>(
                    rows: months,
                    columns: [
                      Col(t.hrqYearMonth, (x) => x['yearMonth']),
                      Col(t.hrqSwEmployed, (x) => x['headcount'], numeric: true),
                      Col(t.hrqSwDisabled, (x) => x['disabledCount'], numeric: true),
                      Col(t.hrqSwDisabledRatio, (x) => x['disabledRatio'], text: (x) => swPct(x['disabledRatio'])),
                      Col(t.hrqSevere, (x) => x['severeCount'], numeric: true),
                      Col(t.hrqSwSevereShare, (x) => x['severeShare'], text: (x) => swPct(x['severeShare'])),
                      Col(t.hrqSwBelowMin, (x) => x['wageBelowMinimum'], numeric: true),
                      Col(
                        t.hrqSwOverall,
                        (x) => x['overall'],
                        cell: (x) => StatusBadge(swStatusLabels['${x['overall']}'] ?? '${x['overall']}', tone: swTone(x['overall'])),
                      ),
                    ],
                    actions: canRoster
                        ? (x) => [TextButton(onPressed: () => _openRoster('${x['yearMonth']}'), child: Text(t.hrqSwRoster))]
                        : null,
                  ),
                ),
                Section(
                  title: t.hrqSwRulesTitle,
                  child: DataTableView<Json>(
                    rows: [for (final x in (m['rules'] as List? ?? const [])) asJson(x)],
                    columns: [
                      Col(t.hrqSwItem, (r) => swCheckLabels['${r['code']}'] ?? r['code']),
                      Col(t.hrqSwEffectiveFrom, (r) => r['effectiveFrom']),
                      Col(t.hrqSwBand, swHeadcountBand),
                      Col(t.hrqSwValue, (r) => r['value']),
                      Col(t.hrqSwPlus, (r) => (r['plusPersons'] as num? ?? 0) > 0 ? t.hrqSwPlusPersons('${r['plusPersons']}') : ''),
                      Col(t.hrqSwUnit, (r) => r['unit']),
                      Col(t.hrqSwVerified, (r) => r['verified'] == true ? t.hrqSwVerifiedOn('${r['checkedOn'] ?? ''}').trim() : t.hrqSwNeedsCheck),
                      Col(t.hrqSwArticle, (r) => r['article'] ?? ''),
                      Col(t.hrqSwSourceNote, (r) => r['sourceNote']),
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
              title: t.hrqSwRosterTitle(_ymLabel('${r['yearMonth']}')),
              actions: [TextButton(onPressed: () => setState(() => _rosterYm = null), child: Text(t.commonClose))],
              child: DataTableView<Json>(
                rows: [for (final x in (r['rows'] as List? ?? const [])) asJson(x)],
                columns: [
                  Col(t.hrqEmpNo, (x) => x['empNo']),
                  Col(t.hrqName, (x) => x['maskedName']),
                  Col(t.hrqSwDisability, (x) => x['disabled'] == true ? (x['severity'] == 'SEVERE' ? t.hrqSevere : t.hrqMild) : '—'),
                  Col(t.hrqHourlyWage, (x) => x['hourlyWage'], text: (x) => fmtMoney(x['hourlyWage'])),
                  Col(
                    t.hrqSwMinWage,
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
    final t = context.l10n;
    if (!await confirm(context, t.hrqSwRosterConfirm, ok: t.hrqOpen)) return;
    if (mounted) setState(() => _rosterYm = ym);
  }
}

String _ymLabel(String ym) => ym.length == 6 ? '${ym.substring(0, 4)}-${ym.substring(4)}' : ym;

num? _pctNum(Object? v) {
  final n = v is num ? v : num.tryParse('$v');
  return n == null ? null : (n * 1000).round() / 10;
}
