import 'package:material_ui/material_ui.dart';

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
    return PageScaffold(
      title: '라벨 검수 · 할당',
      children: [
        Wrap(
          spacing: 8,
          runSpacing: 8,
          children: [
            for (final s in [null, 'OPEN', 'IN_PROGRESS', 'SUBMITTED', 'AGREED', 'ADJUDICATION', 'DONE', 'DISCARDED'])
              ChoiceChip(
                label: Text(s == null ? '판정 전 전부' : labelTaskStatusLabels[s]!),
                selected: _status == s,
                onSelected: (_) => setState(() => _status = s),
              ),
          ],
        ),
        const SizedBox(height: 12),
        Section(
          title: '라벨 큐',
          child: Loader<List<Json>>(
            deps: [_status, _v],
            load: () => api.queue(status: _status),
            builder: (c, rows, _) => DataTableView<Json>(
              rows: rows,
              columns: [
                Col('과제', (r) => short(r['id'])),
                Col(
                  '상태',
                  (r) => r['status'],
                  cell: (r) => StatusBadge(labelTaskStatusLabels['${r['status']}'] ?? '${r['status']}', tone: labelTaskTone(r['status'])),
                ),
                Col('우선순위', (r) => r['priorityScore'], numeric: true),
                Col('라벨러', (r) => '${r['assigned']}/${r['needed']}'),
                Col('제출', (r) => '${r['submitted']}/${r['needed']}'),
                Col('블러', (r) => r['blurDone'] == true ? '완료' : '미완료'),
                Col('출처', (r) => r['source']),
              ],
              actions: (r) => [TextButton(onPressed: () => setState(() => _selected = '${r['id']}'), child: const Text('열기'))],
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
    return Section(
      title: '과제 ${short(id)}',
      actions: [StatusBadge(labelTaskStatusLabels[st] ?? st, tone: labelTaskTone(st))],
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          KvList({
            '이중 라벨': task['dualLabel'] == true ? '예(2명)' : '아니오(1명)',
            '지침': task['guidelineVersion'],
            '첫 제출자': short(task['labeledBy']),
          }),
          const SizedBox(height: 8),
          if (open)
            Wrap(
              spacing: 8,
              runSpacing: 8,
              children: [
                FilledButton.icon(
                  icon: const Icon(Icons.person_add_alt),
                  label: const Text('라벨러 할당'),
                  onPressed: () async {
                    final v = await formDialog(context, '라벨러 할당', const [
                      FSpec('labelerId', '라벨러 직원 ID(UUID)', required: true),
                      FSpec('dual', '이중 라벨(2명)로 바꾸기', kind: FKind.check),
                    ], submit: '할당');
                    if (v == null || !context.mounted) return;
                    await act(
                      context,
                      () => api.assign(id, '${v['labelerId']}'.trim(), dual: v['dual'] == true),
                      ok: (_) => '할당했습니다',
                      then: onChanged,
                    );
                  },
                ),
              ],
            ),
          const SizedBox(height: 8),
          Text('제출 비교: ${agreementText(task['agreement'] == null ? null : asJson(task['agreement']))}'),
          const SizedBox(height: 8),
          DataTableView<Json>(
            rows: subs,
            columns: [
              Col('자리', (s) => s['slot'], numeric: true),
              Col('라벨러', (s) => short(s['labelerId'])),
              Col('균열 유형', (s) => crackTypeLabels['${s['crackType']}'] ?? s['crackType']),
              Col('확신도', (s) => confidenceLabels['${s['confidence']}'] ?? s['confidence']),
              Col('박스', (s) => (s['boxes'] as List?)?.length ?? 0, numeric: true),
              Col('다각형', (s) => (s['polygons'] as List?)?.length ?? 0, numeric: true),
              Col('걸린 시간(초)', (s) => s['durationSec'], numeric: true),
            ],
            actions: (s) => [
              if (reviewable)
                TextButton(
                  onPressed: () => act(
                    context,
                    () => api.review(id, true, submissionId: '${s['id']}'),
                    ok: (_) => '이 제출로 승인했습니다',
                    then: onChanged,
                  ),
                  child: Text('이 라벨로 승인(자리 ${s['slot']})'),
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
                    onPressed: () => act(context, () => api.review(id, true), ok: (_) => '승인했습니다', then: onChanged),
                    child: const Text('승인'),
                  ),
                OutlinedButton(
                  onPressed: () async {
                    final v = await formDialog(context, '반려', const [
                      FSpec('card', '반려 사유(라벨러에게 전할 말)', kind: FKind.multiline),
                    ], submit: '반려');
                    if (v == null || !context.mounted) return;
                    await act(
                      context,
                      () => api.review(id, false, card: '${v['card'] ?? ''}'),
                      ok: (_) => '반려했습니다',
                      then: onChanged,
                    );
                  },
                  child: const Text('반려'),
                ),
              ],
            ),
          if (task['adjudication'] != null) ...[
            const SizedBox(height: 8),
            Banner2(
              '판정 완료: ${asJson(task['adjudication'])['approved'] == true ? '승인' : '반려'} · ${fmtDateTime(asJson(task['adjudication'])['decided_at'])}',
              tone: Tone.ok,
            ),
          ],
        ],
      ),
    );
  }
}
