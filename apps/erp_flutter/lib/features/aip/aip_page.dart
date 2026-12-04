import 'dart:async';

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

/// 탭별 역할(erp-web AipPage 와 같음). 보이는 탭만 그린다.
const aipTabRoles = <String, List<String>>{
  'jobs': ['EXEC', 'PM', 'ENG', 'QA'],
  'models': ['EXEC', 'PM', 'ENG', 'QA', 'SYSADMIN'],
  'suggestions': ['PM', 'ENG', 'QA', 'SYSADMIN'],
  'audit': ['AUDITOR'],
};

/// 모델 승인 4-eyes(AIP-01b): QA 승인 · EXEC 승인을 한 사람이 둘 다 할 수 없다. [approver] 단계를 [me] 가 승인할 수 있나
bool aipCanApprove(Json m, String approver, String me) => switch (approver) {
      'QA' => m['approved_by'] == null && (me.isEmpty || m['exec_approved_by'] != me),
      'EXEC' => m['exec_approved_by'] == null && (me.isEmpty || m['approved_by'] != me),
      _ => true,
    };

/// Job 목록 — 5초마다 조용히 다시 읽는다(erp-web refetchInterval 5000). 다시 읽는 동안 표를 지우지 않는다.
class AipJobsTab extends StatefulWidget {
  const AipJobsTab({super.key, this.interval = const Duration(seconds: 5)});
  final Duration interval;
  @override
  State<AipJobsTab> createState() => _AipJobsTabState();
}

class _AipJobsTabState extends State<AipJobsTab> {
  String? _status;
  List<Json>? _rows;
  Object? _error;
  Timer? _timer;
  bool _busy = false;

  @override
  void initState() {
    super.initState();
    _fetch();
    _timer = Timer.periodic(widget.interval, (_) => _fetch());
  }

  @override
  void dispose() {
    _timer?.cancel();
    super.dispose();
  }

  Future<void> _fetch() async {
    if (_busy || !mounted) return;
    _busy = true;
    final status = _status;
    try {
      final rows = await context.api.aip.jobs(status: status);
      if (mounted && status == _status) {
        setState(() {
          _rows = rows;
          _error = null;
        });
      }
    } catch (e) {
      if (mounted) setState(() => _error = e);
    } finally {
      _busy = false;
    }
  }

  @override
  Widget build(BuildContext context) {
    final t = context.l10n;
    final rows = _rows;
    return Section(
      title: 'Job',
      actions: [
        for (final s in [null, ...aipJobStatus.keys])
          ChoiceChip(label: Text(s == null ? t.aipAll : aipJobStatus[s]!), selected: _status == s, onSelected: (_) {
            setState(() {
              _status = s;
              _rows = null;
            });
            _fetch();
          }),
        Text(t.aiAipAutoRefresh, key: const ValueKey('aip-auto-refresh'), style: Theme.of(context).textTheme.labelSmall),
      ],
      child: _error != null && rows == null
          ? ProblemBox(_error!, onRetry: _fetch)
          : rows == null
              ? const Padding(padding: EdgeInsets.all(16), child: Center(child: CircularProgressIndicator()))
              : DataTableView<Json>(rows: rows, onTap: (j) async {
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
                  // Job 취소 = PM · ENG(erp-web 과 같음)
                  if ((j['status'] == 'QUEUED' || j['status'] == 'RUNNING') && context.hasRole(['PM', 'ENG']))
                    TextButton(
                        key: ValueKey('aip-cancel-${j['id']}'),
                        onPressed: () => act(context, () => context.api.aip.cancel('${j['id']}'), ok: (_) => t.aipCancelRequested, then: _fetch),
                        child: Text(t.aipCancel)),
                ]),
    );
  }
}

/// AI Job · 모델 · 제안 · 추론 감사 (AIP)
class AipPage extends StatefulWidget {
  const AipPage({super.key, this.initialTab});
  final String? initialTab;
  @override
  State<AipPage> createState() => _AipPageState();
}

class _AipPageState extends State<AipPage> {
  bool _decided = false;
  int _v = 0;
  void _bump() => setState(() => _v++);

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
                aipCanApprove(m, n.approver!, context.me)
                    ? TextButton(
                        key: ValueKey('aip-approve-${n.approver}-${m['id']}'),
                        onPressed: () => act(context, () => context.api.aip.approve('${m['id']}', n.approver!), ok: (_) => t.aipApprovedMsg('${n.approver}', n.to), then: _bump),
                        child: Text(t.aipApproveButton('${n.approver}')),
                      )
                    : Text(t.aiAipOtherStepSelf, key: ValueKey('aip-approve-self-${n.approver}-${m['id']}')),
            // 단계 전이 = SYSADMIN(erp-web 과 같음)
            if ((aipNextStages['${m['stage']}'] ?? const []).isNotEmpty && context.hasRole(['SYSADMIN']))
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
                // 제안 수용 · 거절 = PM · ENG(erp-web 과 같음)
                if (s['status'] == 'SUGGESTED' && context.hasRole(['PM', 'ENG'])) ...[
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
    // 역할별 탭(erp-web 과 같음). 요청한 탭이 안 보이면 첫 탭.
    final all = <String, (String, Widget Function(BuildContext))>{
      'jobs': ('Job', (c) => const AipJobsTab()),
      'models': (t.aipModelRegistry, _models),
      'suggestions': (t.aipSuggestions, _suggestions),
      'audit': (t.aipAuditTab, _audit),
    };
    final shown = [for (final e in all.entries) if (context.hasRole(aipTabRoles[e.key]!)) e.key];
    if (shown.isEmpty) return PageScaffold(title: t.aipPageTitle, children: [Banner2(t.aiAipNoTabs, key: const ValueKey('aip-no-tabs'), tone: Tone.warn)]);
    final initial = shown.indexOf(widget.initialTab ?? 'jobs');
    return PageScaffold(title: t.aipPageTitle, children: [
      Tabs(
        initial: initial < 0 ? 0 : initial,
        tabs: {for (final k in shown) all[k]!.$1: all[k]!.$2},
      ),
    ]);
  }
}
