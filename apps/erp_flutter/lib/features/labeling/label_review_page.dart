import 'package:material_ui/material_ui.dart';

import '../../l10n/l10n.dart';
import '../../widgets/common.dart';
import '../../widgets/data_table_view.dart';
import '../../widgets/loader.dart';
import 'labeling_api.dart';
import 'labeling_logic.dart';

Tone labelTaskTone(Object? s) => switch ('$s') {
  'DONE' || 'AGREED' => Tone.ok,
  'ADJUDICATION' => Tone.warn,
  'DISCARDED' => Tone.danger,
  'SUBMITTED' => Tone.info,
  _ => Tone.none,
};

/// 라벨 검수 · 할당(QA · SYSADMIN) — 큐 · 라벨러 할당(이중 라벨) · 제출 비교(합의 단순판) · 승인/반려.
/// 판정자 ≠ 라벨러(AIP-08)는 서버가 막는다(403 AIP-403-002).
class LabelReviewPage extends StatefulWidget {
  const LabelReviewPage({super.key});
  @override
  State<LabelReviewPage> createState() => _LabelReviewPageState();
}

class _LabelReviewPageState extends State<LabelReviewPage> {
  String? _status;
  String? _selected;
  int _v = 0;
  void _bump() => setState(() => _v++);

  @override
  Widget build(BuildContext context) {
    final api = context.labeling;
    final l = context.l10n;
    return PageScaffold(
      title: l.navAipLabelReview,
      children: [
        Wrap(
          spacing: 8,
          runSpacing: 8,
          children: [
            for (final s in [null, 'OPEN', 'IN_PROGRESS', 'SUBMITTED', 'AGREED', 'ADJUDICATION', 'DONE', 'DISCARDED'])
              ChoiceChip(
                label: Text(s == null ? l.labelingAllBeforeDecision : labelTaskStatusLabels[s]!),
                selected: _status == s,
                onSelected: (_) => setState(() => _status = s),
              ),
          ],
        ),
        const SizedBox(height: 12),
        Section(
          title: l.labelingQueue,
          child: Loader<List<Json>>(
            deps: [_status, _v],
            load: () => api.queue(status: _status),
            builder: (c, rows, _) => DataTableView<Json>(
              rows: rows,
              columns: [
                Col(l.labelingTask, (r) => short(r['id'])),
                Col(
                  l.labelingStatus,
                  (r) => r['status'],
                  cell: (r) => StatusBadge(labelTaskStatusLabels['${r['status']}'] ?? '${r['status']}', tone: labelTaskTone(r['status'])),
                ),
                Col(l.labelingPriority, (r) => r['priorityScore'], numeric: true),
                Col(l.labelingLabeler, (r) => '${r['assigned']}/${r['needed']}'),
                Col(l.labelingSubmitted, (r) => '${r['submitted']}/${r['needed']}'),
                Col(l.labelingBlur, (r) => r['blurDone'] == true ? l.labelingBlurDone : l.labelingBlurNotDone),
                Col(l.labelingSource, (r) => r['source']),
              ],
              actions: (r) => [TextButton(onPressed: () => setState(() => _selected = '${r['id']}'), child: Text(l.labelingOpen))],
            ),
          ),
        ),
        if (_selected != null)
          Loader<Json>(
            deps: [_selected, _v],
            load: () => api.consensus(_selected!),
            builder: (c, t, _) => _Detail(task: t, onChanged: _bump),
          ),
      ],
    );
  }
}

class _Detail extends StatelessWidget {
  const _Detail({required this.task, required this.onChanged});
  final Json task;
  final VoidCallback onChanged;

  @override
  Widget build(BuildContext context) {
    final api = context.labeling;
    final id = '${task['id']}';
    final st = '${task['status']}';
    final subs = [for (final s in (task['submissions'] as List? ?? const [])) asJson(s)];
    final open = st == 'OPEN' || st == 'IN_PROGRESS';
    final reviewable = st == 'SUBMITTED' || st == 'AGREED' || st == 'ADJUDICATION';
    final l = context.l10n;
    return Section(
      title: l.labelingTaskId(short(id)),
      actions: [StatusBadge(labelTaskStatusLabels[st] ?? st, tone: labelTaskTone(st))],
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          KvList({
            l.labelingDualLabel: task['dualLabel'] == true ? l.labelingYesTwo : l.labelingNoOne,
            l.labelingGuideline: task['guidelineVersion'],
            l.labelingFirstSubmitter: short(task['labeledBy']),
          }),
          const SizedBox(height: 8),
          if (open)
            Wrap(
              spacing: 8,
              runSpacing: 8,
              children: [
                FilledButton.icon(
                  icon: const Icon(Icons.person_add_alt),
                  label: Text(l.labelingAssign),
                  onPressed: () async {
                    final v = await formDialog(context, l.labelingAssign, [
                      FSpec('labelerId', l.labelingLabelerIdField, required: true),
                      FSpec('dual', l.labelingMakeDual, kind: FKind.check),
                    ], submit: l.labelingAssignSubmit);
                    if (v == null || !context.mounted) return;
                    await act(
                      context,
                      () => api.assign(id, '${v['labelerId']}'.trim(), dual: v['dual'] == true),
                      ok: (_) => l.labelingAssigned,
                      then: onChanged,
                    );
                  },
                ),
              ],
            ),
          const SizedBox(height: 8),
          Text(l.labelingCompare(agreementText(task['agreement'] == null ? null : asJson(task['agreement'])))),
          const SizedBox(height: 8),
          DataTableView<Json>(
            rows: subs,
            columns: [
              Col(l.labelingSlot, (s) => s['slot'], numeric: true),
              Col(l.labelingLabeler, (s) => short(s['labelerId'])),
              Col(l.labelingCrackType, (s) => crackTypeLabels['${s['crackType']}'] ?? s['crackType']),
              Col(l.labelingConfidence, (s) => confidenceLabels['${s['confidence']}'] ?? s['confidence']),
              Col(l.labelingBoxes, (s) => (s['boxes'] as List?)?.length ?? 0, numeric: true),
              Col(l.labelingPolygons, (s) => (s['polygons'] as List?)?.length ?? 0, numeric: true),
              Col(l.labelingDurationSec, (s) => s['durationSec'], numeric: true),
            ],
            actions: (s) => [
              if (reviewable)
                TextButton(
                  onPressed: () => act(
                    context,
                    () => api.review(id, true, submissionId: '${s['id']}'),
                    ok: (_) => l.labelingApprovedWith,
                    then: onChanged,
                  ),
                  child: Text(l.labelingApproveSlot('${s['slot']}')),
                ),
            ],
          ),
          const SizedBox(height: 8),
          if (reviewable)
            Wrap(
              spacing: 8,
              runSpacing: 8,
              children: [
                if (st != 'ADJUDICATION')
                  FilledButton(
                    onPressed: () => act(context, () => api.review(id, true), ok: (_) => l.labelingApproved, then: onChanged),
                    child: Text(l.labelingApprove),
                  ),
                OutlinedButton(
                  onPressed: () async {
                    final v = await formDialog(context, l.labelingReject, [
                      FSpec('card', l.labelingRejectReason, kind: FKind.multiline),
                    ], submit: l.labelingReject);
                    if (v == null || !context.mounted) return;
                    await act(
                      context,
                      () => api.review(id, false, card: '${v['card'] ?? ''}'),
                      ok: (_) => l.labelingRejected,
                      then: onChanged,
                    );
                  },
                  child: Text(l.labelingReject),
                ),
              ],
            ),
          if (task['adjudication'] != null) ...[
            const SizedBox(height: 8),
            Banner2(
              l.labelingDecided(
                asJson(task['adjudication'])['approved'] == true ? l.labelingDecisionApproved : l.labelingDecisionRejected,
                fmtDateTime(asJson(task['adjudication'])['decided_at']),
              ),
              tone: Tone.ok,
            ),
          ],
        ],
      ),
    );
  }
}
