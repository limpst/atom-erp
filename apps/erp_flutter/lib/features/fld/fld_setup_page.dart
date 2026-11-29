import 'package:material_ui/material_ui.dart';

import '../../api/http_client.dart' show newIdempotencyKey;
import '../../api/labels.dart';
import '../../widgets/common.dart';
import '../../widgets/data_table_view.dart';
import '../../widgets/loader.dart';
import '../../widgets/pickers.dart';
import '../admin/admin_pages.dart' show empName, staffOptions;

/// 조사 회차 · 구역 설정 (PM)
class FldSetupPage extends StatefulWidget {
  const FldSetupPage({super.key});
  @override
  State<FldSetupPage> createState() => _FldSetupPageState();
}

class _FldSetupPageState extends State<FldSetupPage> {
  String? _pid, _rid;
  int _v = 0;
  void _bump() => setState(() => _v++);

  Future<void> _createRound() async {
    final api = context.api;
    List<Json> buildings = const [];
    try {
      buildings = await api.fac.buildings();
    } catch (_) {}
    if (!mounted) return;
    final f = await formDialog(context, '새 조사 회차', [
      FSpec('buildingId', '시설물', kind: FKind.select, options: {for (final b in buildings) '${b['id']}': '${b['name']} ${b['dongName']}'}),
      FSpec('surveyType', '조사 종류', kind: FKind.select, options: fldSurveyTypeLabel, initial: 'PRECISE_INSPECTION'),
      const FSpec('evidenceMode', '증거 모드(사진 해시 체인 필수)', kind: FKind.check),
      FSpec('startedOn', '시작일', kind: FKind.date, initial: todayIso()),
    ], submit: '회차 만들기');
    if (f == null || !mounted) return;
    final key = newIdempotencyKey();
    await act(context, () => api.fld.createRound({'projectId': _pid, ...f}, idempotencyKey: key), ok: (r) {
      _rid = '${r['id']}';
      return '${r['roundNo']}회차 ${lbl(fldSurveyTypeLabel, r['surveyType'])} 생성';
    }, then: _bump);
  }

  Future<void> _addZone(Json round) async {
    final api = context.api;
    List<Json> tree = const [];
    List<Json> members = const [];
    try {
      tree = await api.fac.tree('${round['buildingId']}');
    } catch (_) {}
    try {
      members = await api.core.members(_pid!);
    } catch (_) {}
    if (!mounted) return;
    final floors = <String, String>{'': '(층 지정 안 함)'};
    void walk(List<Json> ns) {
      for (final n in ns) {
        if (n['nodeType'] == 'FLOOR') floors['${n['id']}'] = '${n['code']} ${n['name'] ?? ''}';
        walk(asList(n['children']));
      }
    }

    walk(tree);
    final assignees = members.isEmpty
        ? staffOptions
        : {for (final m in members) '${m['employeeId']}': '${empName(m['employeeId'])} (${lbl(coreRoleInProjectLabel, m['roleInProject'])})'};
    final f = await formDialog(context, '${round['roundNo']}회차 구역 추가', [
      const FSpec('zoneName', '구역 이름', required: true, hint: '예: 1F-A'),
      FSpec('floorNodeId', '층', kind: FKind.select, options: floors, initial: ''),
      FSpec('assigneeId', '담당 조사자', kind: FKind.select, options: assignees),
    ], submit: '구역 추가');
    if (f == null || !mounted) return;
    await act(context, () => api.fld.addZone('${round['id']}', {
          'zoneName': f['zoneName'],
          'floorNodeId': (f['floorNodeId'] as String?)?.isEmpty ?? true ? null : f['floorNodeId'],
          'assigneeId': f['assigneeId'],
        }, idempotencyKey: newIdempotencyKey()), ok: (z) => '구역 ${z['zoneName']} 추가 — 담당 ${empName(z['assigneeId'])}', then: _bump);
  }

  @override
  Widget build(BuildContext context) => PageScaffold(title: '조사 회차 · 구역 설정', children: [
        Section(title: '프로젝트', child: ProjectPicker(value: _pid, onChanged: (v) => setState(() {
                _pid = v;
                _rid = null;
              }))),
        if (_pid != null)
          Loader<List<Json>>(
            deps: [_pid, _v],
            load: () => context.api.fld.rounds(_pid!),
            builder: (context, rounds, _) {
              final round = rounds.where((r) => '${r['id']}' == _rid).firstOrNull ?? rounds.firstOrNull;
              return Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
                Section(
                  title: '조사 회차 (${rounds.length})',
                  actions: [FilledButton.icon(key: const ValueKey('round-create'), onPressed: _createRound, icon: const Icon(Icons.add), label: const Text('회차 만들기'))],
                  child: Wrap(spacing: 8, children: [
                    for (final r in rounds)
                      ChoiceChip(
                        selected: r == round,
                        label: Text('${r['roundNo']}회차 · ${lbl(fldSurveyTypeLabel, r['surveyType'])} · 구역 ${asList(r['zones']).length}'),
                        onSelected: (_) => setState(() => _rid = '${r['id']}'),
                      ),
                  ]),
                ),
                if (round != null)
                  Section(
                    title: '${round['roundNo']}회차 구역 설정 — ${lbl(fldSurveyTypeLabel, round['surveyType'])}',
                    actions: [OutlinedButton(key: const ValueKey('zone-add'), onPressed: () => _addZone(round), child: const Text('구역 추가'))],
                    child: DataTableView<Json>(rows: asList(round['zones']), empty: '구역 없음', columns: [
                      jc('구역', 'zoneName'),
                      Col('층', (z) => short(z['floorNodeId'])),
                      Col('담당', (z) => empName(z['assigneeId'])),
                      jc('상태', 'status', fmt: (v) => lbl(fldZoneStatusLabel, v)),
                      jc('결함', 'defectCount', numeric: true),
                    ]),
                  ),
              ]);
            },
          ),
      ]);
}
