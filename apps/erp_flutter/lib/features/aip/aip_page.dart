import 'package:material_ui/material_ui.dart';

import '../../api/labels.dart';
import '../../api/module_apis.dart';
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
        builder: (context, rows, _) => Section(
          title: 'Job',
          actions: [
            for (final s in [null, ...aipJobStatus.keys])
              ChoiceChip(label: Text(s == null ? '전체' : aipJobStatus[s]!), selected: _status == s, onSelected: (_) => setState(() => _status = s)),
          ],
          child: DataTableView<Json>(rows: rows, onTap: (j) async {
            final ev = await context.api.aip.events('${j['id']}').catchError((_) => <Json>[]);
            if (context.mounted) await showJson(context, 'Job ${short(j['id'])} 이벤트', {'job': j, 'events': ev});
          }, columns: [
            jc('Job', 'id', fmt: short),
            jc('서비스', 'serviceCode', fmt: (v) => lbl(aipServiceLabel, v)),
            jc('mode', 'mode'),
            jc('P', 'priority', numeric: true),
            Col('상태', (r) => r['status'], cell: (r) => StatusBadge(lbl(aipJobStatus, r['status']), tone: jobTone(r['status']))),
            Col('시도', (r) => r['attempts'], text: (r) => '${r['attempts']}/${r['maxAttempts']}'),
            jc('진행', 'progressPct', fmt: (v) => '${v ?? 0}%', numeric: true),
            jc('route', 'routeAlias'),
            jc('대기 시각', 'queuedAt', fmt: fmtDateTime),
            Col('오류', (r) => asJson(r['error'])['code'] ?? ''),
          ], actions: (j) => [
            if (j['status'] == 'QUEUED' || j['status'] == 'RUNNING')
              TextButton(onPressed: () => act(context, () => context.api.aip.cancel('${j['id']}'), ok: (_) => '취소 요청', then: _bump), child: const Text('취소')),
          ]),
        ),
      );

  Widget _models(BuildContext context) => Loader<List<Json>>(
        deps: [_v],
        load: () => context.api.aip.models(),
        builder: (context, rows, _) => Section(
          title: '모델 레지스트리',
          child: DataTableView<Json>(rows: rows, columns: [
            Col('모델', (m) => '${m['name']} ${m['version']}'),
            jc('기반', 'base_model'),
            Col('단계', (m) => m['stage'], cell: (m) => StatusBadge(lbl(aipStageLabel, m['stage']), tone: m['stage'] == 'PRODUCTION' ? Tone.ok : Tone.info)),
            Col('QA 승인', (m) => m['approved_by'], text: (m) => m['approved_by'] == null ? '—' : '✓ ${short(m['approved_by'])}'),
            Col('EXEC 승인', (m) => m['exec_approved_by'], text: (m) => m['exec_approved_by'] == null ? '—' : '✓ ${short(m['exec_approved_by'])}'),
            Col('별칭(서비스 · 트래픽)', (m) => asList(m['deployments']).map((d) => '${d['alias']}(${d['serviceCode']} ${d['trafficPct']}%)').join(', ')),
            Col('다음', (m) => (aipNextStages['${m['stage']}'] ?? const []).join(' · ')),
          ], actions: (m) => [
            for (final n in AipApi.promotionNeeds(m, aipNextStages))
              if (n.approver != null && !n.approved && context.hasRole([n.approver!]))
                TextButton(
                  onPressed: () => act(context, () => context.api.aip.approve('${m['id']}', n.approver!), ok: (_) => '${n.approver} 승인 (${n.to})', then: _bump),
                  child: Text('${n.approver} 승인'),
                ),
            if ((aipNextStages['${m['stage']}'] ?? const []).isNotEmpty)
              TextButton(
                onPressed: () async {
                  final f = await formDialog(context, '단계 전이 — ${m['name']} ${m['version']}', [
                    FSpec('targetStage', '다음 단계', kind: FKind.select, options: {for (final s in aipNextStages['${m['stage']}']!) s: lbl(aipStageLabel, s)}),
                    FSpec('serviceCode', '서비스', kind: FKind.select, options: aipServiceLabel),
                    const FSpec('trafficPct', 'canary 트래픽(%)', kind: FKind.number, initial: 10),
                  ], submit: '전이');
                  if (f == null || !context.mounted) return;
                  await act(context, () => context.api.aip.promote('${m['id']}', f['targetStage'], serviceCode: f['serviceCode'], trafficPct: f['trafficPct']),
                      ok: (r) => '→ ${r['stage']}', then: _bump);
                },
                child: const Text('단계 전이…'),
              ),
          ]),
        ),
      );

  Widget _suggestions(BuildContext context) => Loader<List<Json>>(
        deps: [_v],
        load: () => context.api.aip.suggestions(),
        builder: (context, all, _) {
          final pending = all.where((s) => s['status'] == 'SUGGESTED').toList();
          final decided = all.where((s) => s['status'] != 'SUGGESTED').toList();
          return Section(
            title: 'AI 제안',
            actions: [
              ChoiceChip(label: Text('결정 대기 (${pending.length})'), selected: !_decided, onSelected: (_) => setState(() => _decided = false)),
              ChoiceChip(label: Text('결정됨 (${decided.length})'), selected: _decided, onSelected: (_) => setState(() => _decided = true)),
            ],
            child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
              const Banner2('AI 결과는 언제나 "제안" — 기술자가 수락 · 거절해야 반영됩니다. 마커 없는 사진은 폭 숫자 없이 "현장 측정 필요".'),
              DataTableView<Json>(rows: _decided ? decided : pending, columns: [
                jc('유형', 'defect_type'),
                jc('패턴', 'crack_pattern'),
                jc('최대폭(mm)', 'width_max_mm', fmt: (v) => fmtNum(v, 3), numeric: true),
                jc('±(mm)', 'width_uncert_mm', fmt: (v) => fmtNum(v, 3), numeric: true),
                jc('길이(m)', 'length_m', fmt: (v) => fmtNum(v, 2), numeric: true),
                jc('mm/px', 'mm_per_px', fmt: (v) => fmtNum(v, 4), numeric: true),
                jc('신뢰도', 'confidence', fmt: (v) => fmtNum(v, 2), numeric: true),
                Col('flags', (s) => ((s['flags'] as List?) ?? const []).join(', ')),
                Col('상태', (s) => s['status'], text: (s) => lbl(aipSuggStatus, s['status'])),
                Col('사유', (s) => s['reason_code'], text: (s) => s['reason_code'] == null ? '' : lbl(aipRejectReasons, s['reason_code'])),
              ], actions: (s) => [
                if (s['status'] == 'SUGGESTED') ...[
                  TextButton(onPressed: () => act(context, () => context.api.aip.decide('${s['id']}', 'ACCEPTED'), ok: (_) => '수락', then: _bump), child: const Text('수락')),
                  TextButton(
                    onPressed: () async {
                      final f = await formDialog(context, 'AI 제안 거절', [FSpec('reasonCode', '사유', kind: FKind.select, options: aipRejectReasons)], submit: '거절');
                      if (f == null || !context.mounted) return;
                      await act(context, () => context.api.aip.decide('${s['id']}', 'REJECTED', reasonCode: f['reasonCode']), ok: (_) => '거절', then: _bump);
                    },
                    child: const Text('거절'),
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
          title: '추론 감사 (해시 · 메타만 표시)',
          child: DataTableView<Json>(rows: rows, columns: [
            jc('시각', 'created_at', fmt: fmtDateTime),
            jc('서비스', 'service_code'),
            Col('모델', (r) => '${r['model_name'] ?? ''} ${r['model_version'] ?? ''}'),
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
  Widget build(BuildContext context) => PageScaffold(title: 'AI Job · 모델', children: [
        Tabs(
          initial: switch (widget.initialTab) { 'models' => 1, 'suggestions' => 2, 'audit' => 3, _ => 0 },
          tabs: {'Job': _jobs, '모델 레지스트리': _models, 'AI 제안': _suggestions, '추론 감사': _audit},
        ),
      ]);
}
