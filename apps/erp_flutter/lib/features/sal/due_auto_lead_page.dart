import 'package:material_ui/material_ui.dart';

import '../../api/http_client.dart';
import '../../api/labels.dart';
import '../../l10n/l10n.dart';
import '../../widgets/common.dart';
import '../../widgets/data_table_view.dart';
import '../../widgets/loader.dart';

/// 점검 주기 기반 자동 영업(서버 V0062, /api/v1/sal/due-auto-lead) — 설정 · 미리보기 · 지금 실행 · 실행 기록 · 자동 등록 기회 · 근거.
/// 서버 API 묶음(module_apis.dart)은 공유 파일이라 이 화면 전용 client 를 여기에 둔다.
class DueLeadApi {
  DueLeadApi(this.c);
  final ApiClient c;
  Future<Json> settings() => c.obj('/sal/due-auto-lead/settings');
  Future<Json> updateSettings(Json s, Json body) async =>
      asJson(await c.put('/sal/due-auto-lead/settings', body, ifMatch: vTag(s['version'])));
  Future<Json> preview() async => asJson(await c.post('/sal/due-auto-lead:preview', {}));
  Future<Json> runNow() async => asJson(await c.post('/sal/due-auto-lead:run', {}));
  Future<List<Json>> runs({int limit = 20}) => c.list('/sal/due-auto-lead/runs', {'limit': limit});
  Future<Json> evidence(String oppId) => c.obj('/sal/opportunities/$oppId/due-evidence');
  Future<List<Json>> autoLeads() => c.list('/sal/opportunities', {'page': 0, 'size': 200, 'autoLead': true});
}

extension DueLeadApiCtx on BuildContext {
  DueLeadApi get dueLeadApi => DueLeadApi(api.client);
}

/// 판정 코드 → 현재 언어(서버 DueLeadPolicy.Decision). ko 는 예전 한국어 그대로(묶음 Y2)
Map<String, String> get dueLeadDecisionLabel {
  final t = AppLocale.strings;
  return {
    'CREATE': t.salDueDecCreate,
    'ENRICH': t.salDueDecEnrich,
    'SKIP_TYPE': t.salDueDecSkipType,
    'SKIP_DUPLICATE': t.salDueDecSkipDuplicate,
    'SKIP_CONTRACTED': t.salDueDecSkipContracted,
    'SKIP_OPEN': t.salDueDecSkipOpen,
  };
}

Tone dueLeadDecisionTone(Object? d) => switch ('$d') {
      'CREATE' => Tone.ok,
      'ENRICH' => Tone.info,
      'SKIP_CONTRACTED' || 'SKIP_OPEN' => Tone.warn,
      _ => Tone.none,
    };

Map<String, String> get dueLeadRelationLabel => {'REPEAT': AppLocale.strings.salDueRelRepeat, 'NEW': AppLocale.strings.salDueRelNew};

/// 보드 카드 · 표에 붙이는 출처 표시
class DueAutoLeadBadge extends StatelessWidget {
  const DueAutoLeadBadge({super.key});
  @override
  Widget build(BuildContext context) => StatusBadge(context.l10n.salDueAutoLead, tone: Tone.info);
}

/// 근거 보기 대화상자(마지막 점검일 · 등급 · 주기 · 도래일 · 자사 실적)
Future<void> showDueEvidence(BuildContext context, String oppId) async {
  final t = context.l10n;
  final ev = await act(context, () => context.dueLeadApi.evidence(oppId), ok: (_) => t.salDueEvidenceLoaded);
  if (ev == null || !context.mounted) return;
  await showDialog<void>(
    context: context,
    builder: (c) => AlertDialog(
      title: Text(t.salDueEvidenceTitle),
      content: SizedBox(width: 560, child: SingleChildScrollView(child: DueEvidenceView(ev))),
      actions: [TextButton(onPressed: () => Navigator.pop(c), child: Text(t.commonClose))],
    ),
  );
}

class DueEvidenceView extends StatelessWidget {
  const DueEvidenceView(this.ev, {super.key});
  final Json ev;
  @override
  Widget build(BuildContext context) {
    final t = context.l10n;
    final cycle = ev['cycleMonths'] == null ? '—' : t.salMonths('${ev['cycleMonths']}');
    final rule = [ev['lawCode'], ev['facilityClass'], ev['ruleCode']].where((x) => x != null).join(' ');
    return Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
      Banner2('${ev['reason']}'),
      const SizedBox(height: 8),
      KvList({
        t.salDueInspectionType: lbl(facInspectionTypeLabel, ev['inspectionType']),
        t.salDueDate: fmtDate(ev['dueDate']),
        t.salDueDaysLeftAtReg: ev['daysLeftAtRegistration'] == null ? '—' : t.salDays('${ev['daysLeftAtRegistration']}'),
        t.salDueLastInspectedOn: fmtDate(ev['lastInspectedOn']),
        t.salDueLastInspectionType: ev['lastInspectionType'] == null ? '—' : lbl(facInspectionTypeLabel, ev['lastInspectionType']),
        t.salDueBaseDate: fmtDate(ev['baseDate']),
        t.salDueBasisFrom: ev['dueBasis'] == 'APPROVAL_DATE' ? t.salDueBasisApproval : (ev['basisFrom'] == null ? '—' : lbl(facInspectionTypeLabel, ev['basisFrom'])),
        t.salDueSafetyGrade: t.salDueGradeOn('${ev['grade'] ?? t.salDueGradeUndecided}', fmtDate(ev['gradePerformedOn'])),
        t.salDueCycle: rule.isEmpty ? cycle : '$cycle · $rule',
        t.salDueLegalRef: ev['legalReference'],
        t.salDueAtomPerformed: t.salDueAtomPerformedValue('${ev['atomPerformedCount'] ?? 0}', fmtDate(ev['lastAtomPerformedOn'])),
        t.salDuePastContracts: t.salCount('${ev['pastContracts'] ?? 0}'),
        t.salKind: lbl(dueLeadRelationLabel, ev['relation']),
        t.salDueLookahead: t.salMonths('${ev['lookaheadMonths']}'),
        t.salDueOrigin: ev['origin'] == 'ENRICHED' ? t.salDueOriginEnriched : t.salDueOriginAuto,
        t.salDueIdempotencyKey: ev['idempotencyKey'],
      }),
    ]);
  }
}

/// 영업 파이프라인의 "점검 도래 자동 등록" 탭 · /sal/due-leads 화면 본문
class DueAutoLeadPanel extends StatefulWidget {
  const DueAutoLeadPanel({super.key});
  @override
  State<DueAutoLeadPanel> createState() => _DueAutoLeadPanelState();
}

class _DueAutoLeadPanelState extends State<DueAutoLeadPanel> {
  int _v = 0;
  Json? _preview;
  String? _stage;
  void _bump() => setState(() => _v++);

  Future<void> _editSettings(Json s) async {
    final types = asList(s['availableInspectionTypes']).isEmpty
        ? const ['REGULAR', 'DETAILED', 'PRECISION_DIAG', 'BMA_CHECK']
        : (s['availableInspectionTypes'] as List).map((e) => '$e').toList();
    final on = (s['inspectionTypes'] as List? ?? const []).map((e) => '$e').toSet();
    final l = context.l10n;
    final f = await formDialog(context, l.salDueSettingsTitle, [
      FSpec('enabled', l.salDueEnable, kind: FKind.check, initial: s['enabled'] == true),
      FSpec('months', l.salDueLookaheadMonths, kind: FKind.select, options: {for (final m in [1, 2, 3, 6, 9, 12, 18, 24]) '$m': l.salMonths('$m')}, initial: '${s['lookaheadMonths']}'),
      for (final t in types) FSpec('type_$t', l.salDueTarget(lbl(facInspectionTypeLabel, t)), kind: FKind.check, initial: on.contains(t)),
    ], submit: l.commonSave, note: l.salDueSettingsNote);
    if (f == null || !mounted) return;
    final picked = [for (final t in types) if (f['type_$t'] == true) t];
    await act(context, () => context.dueLeadApi.updateSettings(s, {
          'enabled': f['enabled'] == true,
          'lookaheadMonths': int.tryParse('${f['months']}'),
          'inspectionTypes': picked,
        }), ok: (r) => l.salDueSettingsSaved(r['enabled'] == true ? l.salOn : l.salOff, '${r['lookaheadMonths']}'), then: _bump);
  }

  Widget _settings(BuildContext context) => Loader<Json>(
        deps: [_v],
        load: () => context.dueLeadApi.settings(),
        builder: (context, s, _) => Section(
          title: context.l10n.salDueSettings,
          actions: [
            if (context.hasRole(['EXEC', 'SYSADMIN']))
              OutlinedButton(key: const ValueKey('due-lead-settings'), onPressed: () => _editSettings(s), child: Text(context.l10n.salDueSettingsEdit)),
          ],
          child: Wrap(spacing: 8, runSpacing: 8, children: [
            Kpi(context.l10n.salDueOriginAuto, s['enabled'] == true ? context.l10n.salOn : context.l10n.salOff, tone: s['enabled'] == true ? Tone.ok : Tone.warn),
            Kpi(context.l10n.salDueLookahead, context.l10n.salMonths('${s['lookaheadMonths']}')),
            Kpi(context.l10n.salDueTargetInspections, (s['inspectionTypes'] as List? ?? const []).map((t) => lbl(facInspectionTypeLabel, t)).join(' · ')),
          ]),
        ),
      );

  Widget _actions(BuildContext context) {
    final t = context.l10n;
    return Wrap(spacing: 8, runSpacing: 8, children: [
        OutlinedButton(
          key: const ValueKey('due-lead-preview'),
          onPressed: () async {
            final r = await act(context, () => context.dueLeadApi.preview(), ok: (r) => t.salDuePreviewDone('${r['candidates']}', '${r['created']}'));
            if (r != null) setState(() => _preview = r);
          },
          child: Text(t.salDuePreview),
        ),
        if (context.hasRole(['SALES', 'EXEC', 'SYSADMIN']))
          FilledButton(
            key: const ValueKey('due-lead-run'),
            onPressed: () async {
              final r = await act(context, () => context.dueLeadApi.runNow(),
                  ok: (r) => t.salDueRunDone('${r['created']}', '${r['enriched']}', '${r['skippedOpen']}', '${r['skippedContracted']}', '${r['skippedDuplicate']}'));
              if (r != null) {
                setState(() {
                  _preview = r;
                  _v++;
                });
              }
            },
            child: Text(t.salDueRunNow),
          ),
      ]);
  }

  Widget _items(Json r) {
    final t = AppLocale.strings;
    return Section(
        title: t.salDueItemsTitle(r['dryRun'] == true ? t.salDuePreview : t.salDueRunResult, fmtDate(r['windowFrom']), fmtDate(r['windowTo']), '${r['lookaheadMonths']}'),
        child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
          if (r['enabled'] != true) Banner2(t.salDueDisabledBanner, tone: Tone.warn),
          Wrap(spacing: 8, runSpacing: 8, children: [
            Kpi(t.salDueCandidates, '${r['candidates']}'),
            Kpi(t.salDueDecCreate, '${r['created']}', tone: Tone.ok),
            Kpi(t.salDueDecEnrich, '${r['enriched']}'),
            Kpi(t.salDueOpenOpps, '${r['skippedOpen']}'),
            Kpi(t.salDueDecSkipContracted, '${r['skippedContracted']}'),
            Kpi(t.salDueAlready, '${r['skippedDuplicate']}'),
          ]),
          const SizedBox(height: 8),
          DataTableView<Json>(rows: asList(r['items']), columns: [
            Col(t.salSimVerdict, (i) => i['decision'], cell: (i) => StatusBadge(lbl(dueLeadDecisionLabel, i['decision']), tone: dueLeadDecisionTone(i['decision'])), text: (i) => lbl(dueLeadDecisionLabel, i['decision'])),
            jc(t.salDueFacility, 'buildingName'),
            jc(t.salDueInspection, 'inspectionType', fmt: (v) => lbl(facInspectionTypeLabel, v)),
            jc(t.salDueDate, 'dueDate', fmt: fmtDate),
            jc(t.salDueDaysLeft, 'daysLeft', numeric: true),
            jc(t.salColGrade, 'grade'),
            jc(t.salKind, 'relation', fmt: (v) => lbl(dueLeadRelationLabel, v)),
            jc(t.salDueOpp, 'oppNo'),
            jc(t.salDueReasonEvidence, 'reason'),
          ]),
        ]),
      );
  }

  Widget _leads(BuildContext context) => Loader<List<Json>>(
        deps: [_v],
        load: () => context.dueLeadApi.autoLeads(),
        builder: (context, rows, _) {
          final t = context.l10n;
          final stages = {for (final o in rows) '${o['stage']}'};
          final shown = _stage == null ? rows : rows.where((o) => o['stage'] == _stage).toList();
          return Section(
            title: t.salDueLeadsTitle('${rows.length}'),
            actions: [
              DropdownButton<String?>(
                key: const ValueKey('due-lead-stage'),
                value: stages.contains(_stage) ? _stage : null,
                hint: Text(t.salDueAllStages),
                items: [
                  DropdownMenuItem<String?>(value: null, child: Text(t.salDueAllStages)),
                  for (final s in stages) DropdownMenuItem<String?>(value: s, child: Text(lbl(salStageLabel, s))),
                ],
                onChanged: (v) => setState(() => _stage = v),
              ),
            ],
            child: DataTableView<Json>(rows: shown, empty: t.salDueLeadsEmpty, columns: [
              jc(t.salNo, 'oppNo'),
              jc(t.salTitle, 'title'),
              jc(t.salDueInspection, 'dueInspectionType', fmt: (v) => lbl(facInspectionTypeLabel, v)),
              jc(t.salDueDate, 'dueDate', fmt: fmtDate),
              Col(t.salStage, (o) => o['stage'], text: (o) => lbl(salStageLabel, o['stage'])),
              Col(t.salDueClientOrg, (o) => o['clientId'], text: (o) => o['clientId'] == null ? t.salDueUnlinked : short(o['clientId'])),
            ], actions: (o) => [
              TextButton(onPressed: () => showDueEvidence(context, '${o['id']}'), child: Text(t.salDueEvidence)),
            ]),
          );
        },
      );

  Widget _runs(BuildContext context) => Loader<List<Json>>(
        deps: [_v],
        load: () => context.dueLeadApi.runs(),
        builder: (context, rows, _) {
          final t = context.l10n;
          return Section(
          title: t.salDueRuns,
          child: DataTableView<Json>(searchable: false, rows: rows, empty: t.salDueRunsEmpty, columns: [
            jc(t.salStartedAt, 'startedAt', fmt: fmtDateTime),
            jc(t.salDueTrigger, 'trigger', fmt: (v) => v == 'SCHEDULE' ? t.salDueTriggerSchedule : t.salDueTriggerManual),
            Col(t.salOn, (r) => r['enabled'], text: (r) => r['enabled'] == true ? t.salOn : t.salOff),
            Col(t.salRange, (r) => r['windowFrom'], text: (r) => '${fmtDate(r['windowFrom'])} ~ ${fmtDate(r['windowTo'])}'),
            jc(t.salDueCandidates, 'candidates', numeric: true),
            jc(t.salDueDecCreate, 'created', numeric: true),
            jc(t.salDueColEnriched, 'enriched', numeric: true),
            jc(t.salDueColOpen, 'skippedOpen', numeric: true),
            jc(t.salDueColContracted, 'skippedContracted', numeric: true),
            jc(t.salDueColDuplicate, 'skippedDuplicate', numeric: true),
          ]),
        );
        },
      );

  @override
  Widget build(BuildContext context) {
    final p = _preview;
    return Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
      _settings(context),
      _actions(context),
      const SizedBox(height: 8),
      if (p != null) _items(p),
      _leads(context),
      _runs(context),
    ]);
  }
}

/// /sal/due-leads — 단독 화면(nav)
class DueAutoLeadPage extends StatelessWidget {
  const DueAutoLeadPage({super.key});
  @override
  Widget build(BuildContext context) => PageScaffold(title: context.l10n.salDueAutoSalesTitle, children: const [DueAutoLeadPanel()]);
}
