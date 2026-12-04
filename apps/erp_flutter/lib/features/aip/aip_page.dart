import 'package:material_ui/material_ui.dart';

import '../../api/labels.dart';
import '../../api/module_apis.dart';
import '../../l10n/l10n.dart';
import '../../widgets/common.dart';
import '../../widgets/data_table_view.dart';
import '../../widgets/loader.dart';
import '../../widgets/pickers.dart';

Tone jobTone(Object? s) => switch ('$s') {
      'SUCCEEDED' => Tone.ok,
      'RUNNING' || 'QUEUED' => Tone.info,
      'FAILED' || 'PREEMPTED' => Tone.warn,
      'DEAD' => Tone.danger,
      _ => Tone.none,
    };

/// AI Job · 모델 · 제안 · 추론 감사 (AIP)
class AipPage extends StatefulWidget {
  const AipPage({super.key, this.initialTab});
  final String? initialTab;
  @override
  State<AipPage> createState() => _AipPageState();
}

class _AipPageState extends State<AipPage> {
  String? _status;
  bool _decided = false;
  int _v = 0;
  void _bump() => setState(() => _v++);

  Widget _jobs(BuildContext context) => Loader<List<Json>>(
        deps: [_status, _v],
        load: () => context.api.aip.jobs(status: _status),
        builder: (context, rows, _) {
          final t = context.l10n;
          return Section(
          title: 'Job',
          actions: [
            for (final s in [null, ...aipJobStatus.keys])
              ChoiceChip(label: Text(s == null ? t.aipAll : aipJobStatus[s]!), selected: _status == s, onSelected: (_) => setState(() => _status = s)),
          ],
          child: DataTableView<Json>(rows: rows, onTap: (j) async {
            final ev = await context.api.aip.events('${j['id']}').catchError((_) => <Json>[]);
            if (context.mounted) await showJson(context, t.aipJobEvents(short(j['id'])), {'job': j, 'events': ev});
          }, columns: [
            jc('Job', 'id', fmt: short),
            jc(t.aipColService, 'serviceCode', fmt: (v) => lbl(aipServiceLabel, v)),
            jc('mode', 'mode'),
            jc('P', 'priority', numeric: true),
            Col(t.aipColStatus, (r) => r['status'], cell: (r) => StatusBadge(lbl(aipJobStatus, r['status']), tone: jobTone(r['status']))),
            Col(t.aipColAttempts, (r) => r['attempts'], text: (r) => '${r['attempts']}/${r['maxAttempts']}'),
            jc(t.aipColProgress, 'progressPct', fmt: (v) => '${v ?? 0}%', numeric: true),
            jc('route', 'routeAlias'),
            jc(t.aipColQueuedAt, 'queuedAt', fmt: fmtDateTime),
            Col(t.aipColError, (r) => asJson(r['error'])['code'] ?? ''),
          ], actions: (j) => [
            if (j['status'] == 'QUEUED' || j['status'] == 'RUNNING')
              TextButton(onPressed: () => act(context, () => context.api.aip.cancel('${j['id']}'), ok: (_) => t.aipCancelRequested, then: _bump), child: Text(t.aipCancel)),
          ]),
        );
        },
      );

  Widget _models(BuildContext context) => Loader<List<Json>>(
        deps: [_v],
        load: () => context.api.aip.models(),
        builder: (context, rows, _) {
          final t = context.l10n;
          return Section(
          title: t.aipModelRegistry,
          child: DataTableView<Json>(rows: rows, columns: [
            Col(t.aipColModel, (m) => '${m['name']} ${m['version']}'),
            jc(t.aipColBase, 'base_model'),
            Col(t.aipColStage, (m) => m['stage'], cell: (m) => StatusBadge(lbl(aipStageLabel, m['stage']), tone: m['stage'] == 'PRODUCTION' ? Tone.ok : Tone.info)),
            Col(t.aipColQaApproval, (m) => m['approved_by'], text: (m) => m['approved_by'] == null ? '—' : '✓ ${short(m['approved_by'])}'),
            Col(t.aipColExecApproval, (m) => m['exec_approved_by'], text: (m) => m['exec_approved_by'] == null ? '—' : '✓ ${short(m['exec_approved_by'])}'),
            Col(t.aipColAliases, (m) => asList(m['deployments']).map((d) => '${d['alias']}(${d['serviceCode']} ${d['trafficPct']}%)').join(', ')),
            Col(t.aipColNext, (m) => (aipNextStages['${m['stage']}'] ?? const []).join(' · ')),
          ], actions: (m) => [
            for (final n in AipApi.promotionNeeds(m, aipNextStages))
              if (n.approver != null && !n.approved && context.hasRole([n.approver!]))
                TextButton(
                  onPressed: () => act(context, () => context.api.aip.approve('${m['id']}', n.approver!), ok: (_) => t.aipApprovedMsg('${n.approver}', n.to), then: _bump),
                  child: Text(t.aipApproveButton('${n.approver}')),
                ),
            if ((aipNextStages['${m['stage']}'] ?? const []).isNotEmpty)
              TextButton(
                onPressed: () async {
                  final f = await formDialog(context, t.aipPromoteTitle('${m['name']} ${m['version']}'), [
                    FSpec('targetStage', t.aipNextStage, kind: FKind.select, options: {for (final s in aipNextStages['${m['stage']}']!) s: lbl(aipStageLabel, s)}),
                    FSpec('serviceCode', t.aipColService, kind: FKind.select, options: aipServiceLabel),
                    FSpec('trafficPct', t.aipCanaryTraffic, kind: FKind.number, initial: 10),
                  ], submit: t.aipPromoteSubmit);
                  if (f == null || !context.mounted) return;
                  await act(context, () => context.api.aip.promote('${m['id']}', f['targetStage'], serviceCode: f['serviceCode'], trafficPct: f['trafficPct']),
                      ok: (r) => '→ ${r['stage']}', then: _bump);
                },
                child: Text(t.aipPromoteButton),
              ),
          ]),
        );
        },
      );

  Widget _suggestions(BuildContext context) => Loader<List<Json>>(
        deps: [_v],
        load: () => context.api.aip.suggestions(),
        builder: (context, all, _) {
          final pending = all.where((s) => s['status'] == 'SUGGESTED').toList();
          final decided = all.where((s) => s['status'] != 'SUGGESTED').toList();
          final t = context.l10n;
          return Section(
            title: t.aipSuggestions,
            actions: [
              ChoiceChip(label: Text(t.aipPendingCount('${pending.length}')), selected: !_decided, onSelected: (_) => setState(() => _decided = false)),
              ChoiceChip(label: Text(t.aipDecidedCount('${decided.length}')), selected: _decided, onSelected: (_) => setState(() => _decided = true)),
            ],
            child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
              Banner2(t.aipSuggBanner),
              DataTableView<Json>(rows: _decided ? decided : pending, columns: [
                jc(t.aipColType, 'defect_type'),
                jc(t.aipColPattern, 'crack_pattern'),
                jc(t.aipColWidthMax, 'width_max_mm', fmt: (v) => fmtNum(v, 3), numeric: true),
                jc('±(mm)', 'width_uncert_mm', fmt: (v) => fmtNum(v, 3), numeric: true),
                jc(t.aipColLength, 'length_m', fmt: (v) => fmtNum(v, 2), numeric: true),
                jc('mm/px', 'mm_per_px', fmt: (v) => fmtNum(v, 4), numeric: true),
                jc(t.aipColConfidence, 'confidence', fmt: (v) => fmtNum(v, 2), numeric: true),
                Col('flags', (s) => ((s['flags'] as List?) ?? const []).join(', ')),
                Col(t.aipColStatus, (s) => s['status'], text: (s) => lbl(aipSuggStatus, s['status'])),
                Col(t.aipColReason, (s) => s['reason_code'], text: (s) => s['reason_code'] == null ? '' : lbl(aipRejectReasons, s['reason_code'])),
              ], actions: (s) => [
                if (s['status'] == 'SUGGESTED') ...[
                  TextButton(onPressed: () => act(context, () => context.api.aip.decide('${s['id']}', 'ACCEPTED'), ok: (_) => t.aipAccept, then: _bump), child: Text(t.aipAccept)),
                  TextButton(
                    onPressed: () async {
                      final f = await formDialog(context, t.aipRejectTitle, [FSpec('reasonCode', t.aipColReason, kind: FKind.select, options: aipRejectReasons)], submit: t.aipReject);
                      if (f == null || !context.mounted) return;
                      await act(context, () => context.api.aip.decide('${s['id']}', 'REJECTED', reasonCode: f['reasonCode']), ok: (_) => t.aipReject, then: _bump);
                    },
                    child: Text(t.aipReject),
                  ),
                ],
              ]),
            ]),
          );
        },
      );

  Widget _audit(BuildContext context) => Loader<List<Json>>(
        load: () => context.api.aip.audit(),
        builder: (context, rows, _) => Section(
          title: context.l10n.aipAuditTitle,
          child: DataTableView<Json>(rows: rows, columns: [
            jc(context.l10n.aipColTime, 'created_at', fmt: fmtDateTime),
            jc(context.l10n.aipColService, 'service_code'),
            Col(context.l10n.aipColModel, (r) => '${r['model_name'] ?? ''} ${r['model_version'] ?? ''}'),
            jc('adapter', 'adapter'),
            Col('prompt', (r) => '${r['prompt_key'] ?? ''}@${r['prompt_version'] ?? ''}'),
            jc('input sha256', 'input_sha256', fmt: short),
            jc('output sha256', 'output_sha256', fmt: short),
            jc('latency ms', 'latency_ms', numeric: true),
            jc('partition', 'partition_name'),
          ]),
        ),
      );

  @override
  Widget build(BuildContext context) {
    final t = context.l10n;
    return PageScaffold(title: t.aipPageTitle, children: [
      Tabs(
        initial: switch (widget.initialTab) { 'models' => 1, 'suggestions' => 2, 'audit' => 3, _ => 0 },
        tabs: {'Job': _jobs, t.aipModelRegistry: _models, t.aipSuggestions: _suggestions, t.aipAuditTab: _audit},
      ),
    ]);
  }
}
