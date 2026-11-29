import 'package:material_ui/material_ui.dart';

import '../../api/http_client.dart' show newIdempotencyKey;
import '../../api/labels.dart';
import '../../widgets/common.dart';
import '../../widgets/data_table_view.dart';
import '../../widgets/loader.dart';
import '../../widgets/pickers.dart';

/// D-day 표시: 지남 = danger · 30일 이내 = warn
(String, Tone) dDay(num? daysLeft) {
  if (daysLeft == null) return ('—', Tone.none);
  if (daysLeft < 0) return ('D+${-daysLeft}', Tone.danger);
  if (daysLeft <= 30) return ('D-$daysLeft', Tone.warn);
  return ('D-$daysLeft', Tone.ok);
}

const sitbeopClassLabel = {'CLASS1': '1종', 'CLASS2': '2종', 'CLASS3': '3종', 'NONE': '해당 없음'};

class BuildingsPage extends StatefulWidget {
  const BuildingsPage({super.key});
  @override
  State<BuildingsPage> createState() => _BuildingsPageState();
}

class _BuildingsPageState extends State<BuildingsPage> {
  String? _q;
  final _ctrl = TextEditingController();
  int _v = 0;

  @override
  void dispose() {
    _ctrl.dispose();
    super.dispose();
  }

  Future<void> _register() async {
    final api = context.api;
    final mode = await showDialog<String>(
      context: context,
      builder: (c) => SimpleDialog(title: const Text('시설물 등록'), children: [
        SimpleDialogOption(onPressed: () => Navigator.pop(c, 'lookup'), child: const Text('주소 조회(건축물대장 자동 입력)')),
        SimpleDialogOption(onPressed: () => Navigator.pop(c, 'manual'), child: const Text('수기 입력')),
      ]),
    );
    if (mode == null || !mounted) return;
    final key = newIdempotencyKey();
    if (mode == 'lookup') {
      final a = await formDialog(context, '주소 조회', [const FSpec('address', '주소', required: true, hint: '도로명 주소')], submit: '조회');
      if (a == null || !mounted) return;
      final lv = await act(context, () => api.fac.lookup(a['address']), ok: (r) => r['failureReason'] == null ? '조회 완료' : lbl(facLookupFailureLabel, r['failureReason']));
      if (lv == null || !mounted) return;
      final titles = asList(asJson(lv['register'])['titles']);
      if (titles.isEmpty) {
        ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text('대장 표제부 없음 — ${lbl(facLookupFailureLabel, lv['failureReason'] ?? asJson(lv['register'])['failureReason'])} · 수기 입력으로 계속하세요')));
        return;
      }
      final t = await formDialog(context, '표제부 선택', [
        FSpec('pk', '동', kind: FKind.select, options: {for (final t in titles) '${t['mgmBldrgstPk']}': '${t['buildingName']} ${t['dongName']} · ${t['mainPurposeNm'] ?? ''} · ${t['structureNm'] ?? ''}'}),
      ], submit: '등록');
      if (t == null || !mounted) return;
      await act(context, () => api.fac.register({'lookupAddress': a['address'], 'mgmBldrgstPk': t['pk'], 'dataSource': 'REGISTER'}, idempotencyKey: key),
          ok: (b) => '등록 ${b['name']} ${b['dongName']}', then: () => setState(() => _v++));
    } else {
      final f = await formDialog(context, '시설물 등록 (수기 입력)', [
        const FSpec('name', '건물 이름', required: true),
        const FSpec('dongName', '동', initial: '본동'),
        const FSpec('roadAddress', '도로명 주소'),
        const FSpec('mainPurposeNm', '주용도'),
        const FSpec('structureNm', '구조', initial: '철근콘크리트구조'),
        const FSpec('grossFloorArea', '연면적(m2)', kind: FKind.number),
        const FSpec('floorsAbove', '지상 층수', kind: FKind.number),
        const FSpec('floorsBelow', '지하 층수', kind: FKind.number),
        const FSpec('approvalDate', '사용승인일', kind: FKind.date),
      ], submit: '등록');
      if (f == null || !mounted) return;
      f.removeWhere((k, v) => v == null);
      await act(context, () => api.fac.register({...f, 'dataSource': 'MANUAL'}, idempotencyKey: key),
          ok: (b) => '등록 ${b['name']} (${lbl(facBuildingStatusLabel, b['status'])})', then: () => setState(() => _v++));
    }
  }

  @override
  Widget build(BuildContext context) => PageScaffold(title: '시설물', actions: [
        SizedBox(
          width: 280,
          child: TextField(
            controller: _ctrl,
            decoration: const InputDecoration(isDense: true, labelText: '서버 검색(이름 · 주소)'),
            onSubmitted: (v) => setState(() => _q = v.trim()),
          ),
        ),
        OutlinedButton(onPressed: () => setState(() => _q = _ctrl.text.trim()), child: const Text('검색')),
        FilledButton.icon(onPressed: _register, icon: const Icon(Icons.add), label: const Text('시설물 등록')),
      ], children: [
        Loader<List<Json>>(
          deps: [_q, _v],
          load: () => context.api.fac.buildings(q: _q),
          builder: (context, rows, _) => Section(
            title: '시설물 목록',
            child: DataTableView<Json>(rows: rows, onTap: (b) => context.go('/fac/buildings/${b['id']}'), columns: [
              jc('이름', 'name'),
              jc('동', 'dongName'),
              jc('도로명 주소', 'roadAddress'),
              jc('주용도', 'mainPurposeNm'),
              jc('구조', 'structureNm'),
              jc('연면적', 'grossFloorArea', fmt: fmtNum, numeric: true),
              Col('층', (b) => b['floorsAbove'], text: (b) => '${b['floorsAbove'] ?? '—'} / B${b['floorsBelow'] ?? 0}'),
              Col('상태', (b) => b['status'], cell: (b) => StatusBadge(lbl(facBuildingStatusLabel, b['status']), tone: b['status'] == 'ACTIVE' ? Tone.ok : Tone.info)),
              jc('출처', 'dataSource', fmt: (v) => lbl(facDataSourceLabel, v)),
            ]),
          ),
        ),
      ]);
}

class BuildingDetailPage extends StatefulWidget {
  const BuildingDetailPage({super.key, required this.id});
  final String id;
  @override
  State<BuildingDetailPage> createState() => _BuildingDetailPageState();
}

class _BuildingDetailPageState extends State<BuildingDetailPage> {
  int _v = 0;
  void _bump() => setState(() => _v++);

  static List<(Json, int)> flatten(List<Json> nodes, [int depth = 0]) => [
        for (final n in nodes) ...[(n, depth), ...flatten(asList(n['children']), depth + 1)],
      ];

  Future<void> _classify() async {
    final f = await formDialog(context, '법적 분류(시특법) 확정', [
      FSpec('cls', '종별', kind: FKind.select, options: sitbeopClassLabel),
      const FSpec('note', '근거 메모', required: true),
    ], note: '확정하면 점검 도래일을 계산합니다', submit: '확정');
    if (f == null || !mounted) return;
    await act(context, () => context.api.fac.classify(widget.id, f['cls'], f['note']), ok: (b) => '분류 확정 → ${lbl(facBuildingStatusLabel, b['status'])}', then: _bump);
  }

  Future<void> _merge() async {
    List<Json> all = const [];
    try {
      all = await context.api.fac.buildings();
    } catch (_) {}
    if (!mounted) return;
    final f = await formDialog(context, '중복 시설물 병합 — 이 시설물을 대상에 합칩니다', [
      FSpec('targetId', '대상(남길 시설물)', kind: FKind.select, options: {for (final b in all.where((b) => b['id'] != widget.id)) '${b['id']}': '${b['name']} ${b['dongName']} · ${b['roadAddress'] ?? ''}'}),
      const FSpec('reason', '사유', required: true),
    ], submit: '병합');
    if (f == null || !mounted) return;
    final r = await act(context, () => context.api.fac.merge(widget.id, f['targetId'], f['reason']),
        ok: (m) => '병합 — 노드 ${m['nodes']} · 도면 ${m['drawings']} · 등급 ${m['grades']} · 도래 취소 ${m['duesCancelled']}');
    if (r != null && mounted) Navigator.of(context).pushReplacementNamed('/fac/buildings/${f['targetId']}');
  }

  @override
  Widget build(BuildContext context) => Loader<Json>(
        deps: [widget.id, _v],
        load: () => context.api.fac.building(widget.id),
        builder: (context, b, _) => PageScaffold(title: '${b['name']} ${b['dongName']}', actions: [
          StatusBadge(lbl(facBuildingStatusLabel, b['status']), tone: Tone.info),
          OutlinedButton(key: const ValueKey('fac-classify'), onPressed: _classify, child: const Text('법적 분류 확정')),
          OutlinedButton(key: const ValueKey('fac-merge-open'), onPressed: _merge, child: const Text('중복 병합…')),
        ], children: [
          Section(
            title: '기본 정보',
            child: KvList({
              '도로명 주소': b['roadAddress'], 'PNU': b['pnu'], '주용도': b['mainPurposeNm'], '구조': b['structureNm'],
              '연면적(m2)': fmtNum(b['grossFloorArea']), '층수': '${b['floorsAbove'] ?? '—'} / B${b['floorsBelow'] ?? 0}',
              '사용승인일': b['approvalDate'], '출처': lbl(facDataSourceLabel, b['dataSource']), '사용 제한': b['useRestrictionFlag'] == true ? '예' : '아니오',
            }),
          ),
          Tabs(tabs: {
            '위치 트리': (c) => Loader<List<Json>>(
                  load: () => c.api.fac.tree(widget.id),
                  builder: (c, nodes, _) => DataTableView<(Json, int)>(rows: flatten(nodes), columns: [
                    Col('위치 노드', (x) => x.$1['code'], text: (x) => '${'   ' * x.$2}${x.$1['code']} ${x.$1['name'] ?? ''}'),
                    Col('종류', (x) => x.$1['nodeType'], text: (x) => '${x.$1['nodeType']}${x.$1['memberType'] == null ? '' : ' · ${x.$1['memberType']}'}'),
                    Col('층', (x) => x.$1['floorLevel']),
                    Col('grid', (x) => x.$1['gridRef']),
                    Col('ltree 경로', (x) => x.$1['path']),
                  ]),
                ),
            '등급 이력': (c) => Loader<List<Json>>(
                  load: () => c.api.fac.grades(widget.id),
                  builder: (c, rows, _) => DataTableView<Json>(rows: rows, columns: [
                    jc('등급', 'grade', cell: (r) => StatusBadge('${r['grade']}', tone: '${r['grade']}'.compareTo('C') <= 0 ? Tone.ok : Tone.danger)),
                    jc('점검 종류', 'inspectionType', fmt: (v) => lbl(facInspectionTypeLabel, v)),
                    jc('수행일', 'performedOn'),
                    jc('수행자', 'performer'),
                    jc('출처', 'source'),
                    jc('정정', 'correctionOf', fmt: (v) => v == null ? '' : '정정 ${short(v)}'),
                  ]),
                ),
            '점검 도래': (c) => Loader<List<Json>>(
                  load: () => c.api.fac.dues(widget.id),
                  builder: (c, rows, _) => DataTableView<Json>(rows: rows, columns: [
                    jc('점검 종류', 'inspectionType', fmt: (v) => lbl(facInspectionTypeLabel, v)),
                    jc('기준일', 'baseDate'),
                    jc('도래일', 'dueDate'),
                    jc('상태', 'status', fmt: (v) => lbl(facDueStatusLabel, v)),
                    Col('근거 규칙', (r) => asJson(r['calcTrace'])['rule'] ?? asJson(r['calcTrace'])['ruleId'] ?? ''),
                  ]),
                ),
          }),
        ]),
      );
}

class DuesPage extends StatefulWidget {
  const DuesPage({super.key});
  @override
  State<DuesPage> createState() => _DuesPageState();
}

class _DuesPageState extends State<DuesPage> {
  int _within = 180;
  @override
  Widget build(BuildContext context) => PageScaffold(title: '점검 도래', actions: [
        for (final d in [30, 90, 180, 365])
          ChoiceChip(label: Text('$d일 이내'), selected: _within == d, onSelected: (_) => setState(() => _within = d)),
      ], children: [
        Loader<List<Json>>(
          deps: [_within],
          load: () => context.api.fac.dueList(withinDays: _within),
          builder: (context, rows, _) => Section(
            title: '법정 점검 도래 목록',
            child: DataTableView<Json>(rows: rows, onTap: (r) => context.go('/fac/buildings/${r['buildingId']}'), columns: [
              Col('D-day', (r) => r['daysLeft'], cell: (r) {
                final (t, tone) = dDay(r['daysLeft'] as num?);
                return StatusBadge(t, tone: tone);
              }),
              Col('건물', (r) => '${r['buildingName']} ${r['dongName']}'),
              jc('주소', 'roadAddress'),
              jc('점검 종류', 'inspectionType', fmt: (v) => lbl(facInspectionTypeLabel, v)),
              jc('도래일', 'dueDate'),
              jc('상태', 'status', fmt: (v) => lbl(facDueStatusLabel, v)),
            ]),
          ),
        ),
      ]);
}
