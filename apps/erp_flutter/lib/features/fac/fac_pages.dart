import 'package:material_ui/material_ui.dart';

import '../../api/http_client.dart' show ProblemError, newIdempotencyKey;
import '../../api/labels.dart';
import '../../l10n/l10n.dart';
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

/// 시특법 종별 이름(현재 화면 언어)
Map<String, String> get sitbeopClassLabel {
  final t = AppLocale.strings;
  return {'CLASS1': t.facClass1, 'CLASS2': t.facClass2, 'CLASS3': t.facClass3, 'NONE': t.facClassNone};
}

/// 시설물 등록 역할(erp-web BuildingsPage)
const facRegisterRoles = ['SALES', 'PM', 'SYSADMIN'];

/// 법적 분류를 확정할 수 있는 상태(erp-web BuildingDetailPage, 역할 PM)
const facClassifiable = ['DRAFT', 'VERIFIED', 'CLASSIFIED', 'RECLASSIFY_REQUIRED', 'ACTIVE'];

/// 중복 시설물 후보 409 코드
const facDuplicateCode = 'FAC-409-001';

/// 후보 한 줄(현재 언어). PNU_DONG = PNU · 동 완전 일치(강제 등록 불가).
String facCandidateLine(AppLocalizations t, Json c) {
  final sim = c['nameSimilarity'] is num ? t.aiFacDupSimilarity('${((c['nameSimilarity'] as num) * 100).round()}') : '';
  return c['matchedBy'] == 'PNU_DONG' ? t.aiFacDupPnuDong('${c['name']}') : '${t.aiFacDupCandidate('${c['name']}', '${c['matchedBy']}')}$sim';
}

/// 중복 후보 대화상자. 강제 등록 사유(5자 이상)를 돌려준다. PNU · 동 완전 일치 후보가 있거나 취소하면 null.
Future<String?> showFacDuplicateDialog(BuildContext context, List<Json> candidates) {
  final t = context.l10n;
  final blocked = candidates.any((c) => c['matchedBy'] == 'PNU_DONG');
  final reason = TextEditingController();
  return showDialog<String>(
    context: context,
    builder: (c) => StatefulBuilder(
      builder: (c, setS) => AlertDialog(
        key: const ValueKey('fac-duplicates'),
        title: Text(t.aiFacDupTitle('${candidates.length}')),
        content: SingleChildScrollView(
          child: Column(mainAxisSize: MainAxisSize.min, crossAxisAlignment: CrossAxisAlignment.start, children: [
            for (final x in candidates) Text('• ${facCandidateLine(t, x)}'),
            const SizedBox(height: 12),
            if (blocked)
              Text(t.aiFacDupBlocked)
            else
              TextField(
                key: const ValueKey('fac-force-reason'),
                controller: reason,
                onChanged: (_) => setS(() {}),
                decoration: InputDecoration(labelText: t.aiFacForceReason),
              ),
          ]),
        ),
        actions: [
          TextButton(onPressed: () => Navigator.pop(c), child: Text(t.commonClose)),
          if (!blocked)
            FilledButton(
              key: const ValueKey('fac-force-submit'),
              onPressed: reason.text.trim().length < 5 ? null : () => Navigator.pop(c, reason.text.trim()),
              child: Text(t.aiFacForceSubmit),
            ),
        ],
      ),
    ),
  );
}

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
    final t = context.l10n;
    final mode = await showDialog<String>(
      context: context,
      builder: (c) => SimpleDialog(title: Text(t.facRegister), children: [
        SimpleDialogOption(onPressed: () => Navigator.pop(c, 'lookup'), child: Text(t.facRegisterLookupOption)),
        SimpleDialogOption(onPressed: () => Navigator.pop(c, 'manual'), child: Text(t.facRegisterManualOption)),
      ]),
    );
    if (mode == null || !mounted) return;
    final key = newIdempotencyKey();
    if (mode == 'lookup') {
      final a = await formDialog(context, t.facLookupTitle, [FSpec('address', t.facAddress, required: true, hint: t.facRoadAddress)], submit: t.facLookupSubmit);
      if (a == null || !mounted) return;
      final lv = await act(context, () => api.fac.lookup(a['address']), ok: (r) => r['failureReason'] == null ? t.facLookupDone : lbl(facLookupFailureLabel, r['failureReason']));
      if (lv == null || !mounted) return;
      final titles = asList(asJson(lv['register'])['titles']);
      if (titles.isEmpty) {
        ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(t.facNoTitleSection(lbl(facLookupFailureLabel, lv['failureReason'] ?? asJson(lv['register'])['failureReason'])))));
        return;
      }
      final sel = await formDialog(context, t.facPickTitleSection, [
        FSpec('pk', t.facDong, kind: FKind.select, options: {for (final x in titles) '${x['mgmBldrgstPk']}': '${x['buildingName']} ${x['dongName']} · ${x['mainPurposeNm'] ?? ''} · ${x['structureNm'] ?? ''}'}),
      ], submit: t.facRegisterSubmit);
      if (sel == null || !mounted) return;
      await _submit({'lookupAddress': a['address'], 'mgmBldrgstPk': sel['pk'], 'dataSource': 'REGISTER'}, key,
          (b) => t.facRegisteredLookup('${b['name']}', '${b['dongName']}'));
    } else {
      // 초기값 '본동' · '철근콘크리트구조' 는 서버에 그대로 저장되는 자료 값이라 번역하지 않는다
      final f = await formDialog(context, t.facRegisterManualTitle, [
        FSpec('name', t.facBuildingName, required: true),
        FSpec('dongName', t.facDong, initial: '본동'),
        FSpec('roadAddress', t.facRoadAddress),
        FSpec('mainPurposeNm', t.facMainPurpose),
        FSpec('structureNm', t.facStructure, initial: '철근콘크리트구조'),
        FSpec('grossFloorArea', t.facGrossFloorAreaM2, kind: FKind.number),
        FSpec('floorsAbove', t.facFloorsAbove, kind: FKind.number),
        FSpec('floorsBelow', t.facFloorsBelow, kind: FKind.number),
        FSpec('approvalDate', t.facApprovalDate, kind: FKind.date),
      ], submit: t.facRegisterSubmit);
      if (f == null || !mounted) return;
      f.removeWhere((k, v) => v == null);
      await _submit({...f, 'dataSource': 'MANUAL'}, key, (b) => t.facRegisteredManual('${b['name']}', lbl(facBuildingStatusLabel, b['status'])));
    }
  }

  /// 등록 보내기. 409 FAC-409-001(중복 시설물 후보)이면 후보를 보여 주고, PNU · 동 완전 일치가 없으면 사유(5자 이상)를 받아 강제 등록(force)한다.
  /// erp-web RegisterWizard 와 같음. 강제 등록은 새 멱등 키(다른 요청)다.
  Future<void> _submit(Json body, String key, String Function(Json b) ok) async {
    final api = context.api;
    List<Json>? candidates;
    await act<Json>(context, () async {
      try {
        return await api.fac.register(body, idempotencyKey: key);
      } on ProblemError catch (e) {
        if (e.code == facDuplicateCode) candidates = asList(e.problem['candidates']);
        rethrow;
      }
    }, ok: ok, then: () => setState(() => _v++));
    final c = candidates;
    if (c == null || !mounted) return;
    final reason = await showFacDuplicateDialog(context, c);
    if (reason == null || !mounted) return;
    await act(context, () => api.fac.register({...body, 'force': true, 'forceReason': reason}, idempotencyKey: newIdempotencyKey()), ok: ok, then: () => setState(() => _v++));
  }

  @override
  Widget build(BuildContext context) {
    final t = context.l10n;
    return PageScaffold(title: t.facBuildingsTitle, actions: [
        SizedBox(
          width: 280,
          child: TextField(
            controller: _ctrl,
            decoration: InputDecoration(isDense: true, labelText: t.facServerSearch),
            onSubmitted: (v) => setState(() => _q = v.trim()),
          ),
        ),
        OutlinedButton(onPressed: () => setState(() => _q = _ctrl.text.trim()), child: Text(t.facSearch)),
        // 등록 = SALES · PM · SYSADMIN(erp-web BuildingsPage, 서버도 같은 역할로 막는다)
        if (context.hasRole(facRegisterRoles)) FilledButton.icon(key: const ValueKey('fac-register'), onPressed: _register, icon: const Icon(Icons.add), label: Text(t.facRegister)),
      ], children: [
        Loader<List<Json>>(
          deps: [_q, _v],
          load: () => context.api.fac.buildings(q: _q),
          builder: (context, rows, _) => Section(
            title: t.facBuildingList,
            child: DataTableView<Json>(rows: rows, onTap: (b) => context.go('/fac/buildings/${b['id']}'), columns: [
              jc(t.facColName, 'name'),
              jc(t.facDong, 'dongName'),
              jc(t.facRoadAddress, 'roadAddress'),
              jc(t.facMainPurpose, 'mainPurposeNm'),
              jc(t.facStructure, 'structureNm'),
              jc(t.facGrossFloorArea, 'grossFloorArea', fmt: fmtNum, numeric: true),
              Col(t.facFloor, (b) => b['floorsAbove'], text: (b) => '${b['floorsAbove'] ?? '—'} / B${b['floorsBelow'] ?? 0}'),
              Col(t.facStatus, (b) => b['status'], cell: (b) => StatusBadge(lbl(facBuildingStatusLabel, b['status']), tone: b['status'] == 'ACTIVE' ? Tone.ok : Tone.info)),
              jc(t.facSource, 'dataSource', fmt: (v) => lbl(facDataSourceLabel, v)),
            ]),
          ),
        ),
      ]);
  }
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
    final t = context.l10n;
    final f = await formDialog(context, t.facClassifyTitle, [
      FSpec('cls', t.facClassKind, kind: FKind.select, options: sitbeopClassLabel),
      FSpec('note', t.facClassifyNote, required: true),
    ], note: t.facClassifyHint, submit: t.facClassifySubmit);
    if (f == null || !mounted) return;
    await act(context, () => context.api.fac.classify(widget.id, f['cls'], f['note']), ok: (b) => t.facClassified(lbl(facBuildingStatusLabel, b['status'])), then: _bump);
  }

  Future<void> _merge() async {
    List<Json> all = const [];
    try {
      all = await context.api.fac.buildings();
    } catch (_) {}
    if (!mounted) return;
    final t = context.l10n;
    final f = await formDialog(context, t.facMergeTitle, [
      FSpec('targetId', t.facMergeTarget, kind: FKind.select, options: {for (final b in all.where((b) => b['id'] != widget.id)) '${b['id']}': '${b['name']} ${b['dongName']} · ${b['roadAddress'] ?? ''}'}),
      FSpec('reason', t.facReason, required: true),
    ], submit: t.facMergeSubmit);
    if (f == null || !mounted) return;
    final r = await act(context, () => context.api.fac.merge(widget.id, f['targetId'], f['reason']),
        ok: (m) => t.facMerged('${m['nodes']}', '${m['drawings']}', '${m['grades']}', '${m['duesCancelled']}'));
    if (r != null && mounted) Navigator.of(context).pushReplacementNamed('/fac/buildings/${f['targetId']}');
  }

  @override
  Widget build(BuildContext context) => Loader<Json>(
        deps: [widget.id, _v],
        load: () => context.api.fac.building(widget.id),
        builder: (context, b, _) {
          final t = context.l10n;
          return PageScaffold(title: '${b['name']} ${b['dongName']}', actions: [
          StatusBadge(lbl(facBuildingStatusLabel, b['status']), tone: Tone.info),
          if (context.hasRole(['PM']) && facClassifiable.contains(b['status']))
            OutlinedButton(key: const ValueKey('fac-classify'), onPressed: _classify, child: Text(t.facClassifyButton)),
          if (context.hasRole(['PM', 'SYSADMIN']) && b['status'] != 'MERGED')
            OutlinedButton(key: const ValueKey('fac-merge-open'), onPressed: _merge, child: Text(t.facMergeButton)),
        ], children: [
          if (b['useRestrictionFlag'] == true) Banner2(t.aiFacUseRestrictionBanner, tone: Tone.danger),
          if (b['status'] == 'MERGED') Banner2(t.aiFacMergedBanner),
          Section(
            title: t.facBasicInfo,
            child: KvList({
              t.facRoadAddress: b['roadAddress'], 'PNU': b['pnu'], t.facMainPurpose: b['mainPurposeNm'], t.facStructure: b['structureNm'],
              t.facGrossFloorAreaM2: fmtNum(b['grossFloorArea']), t.facFloors: '${b['floorsAbove'] ?? '—'} / B${b['floorsBelow'] ?? 0}',
              t.facApprovalDate: b['approvalDate'], t.facSource: lbl(facDataSourceLabel, b['dataSource']), t.facUseRestriction: b['useRestrictionFlag'] == true ? t.facYes : t.facNo,
            }),
          ),
          Tabs(tabs: {
            t.facTabTree: (c) => Loader<List<Json>>(
                  load: () => c.api.fac.tree(widget.id),
                  builder: (c, nodes, _) => DataTableView<(Json, int)>(rows: flatten(nodes), columns: [
                    Col(t.facColNode, (x) => x.$1['code'], text: (x) => '${'   ' * x.$2}${x.$1['code']} ${x.$1['name'] ?? ''}'),
                    Col(t.facColKind, (x) => x.$1['nodeType'], text: (x) => '${x.$1['nodeType']}${x.$1['memberType'] == null ? '' : ' · ${x.$1['memberType']}'}'),
                    Col(t.facFloor, (x) => x.$1['floorLevel']),
                    Col('grid', (x) => x.$1['gridRef']),
                    Col(t.facColLtreePath, (x) => x.$1['path']),
                  ]),
                ),
            t.facTabGrades: (c) => Loader<List<Json>>(
                  load: () => c.api.fac.grades(widget.id),
                  builder: (c, rows, _) => DataTableView<Json>(rows: rows, columns: [
                    jc(t.facColGrade, 'grade', cell: (r) => StatusBadge('${r['grade']}', tone: '${r['grade']}'.compareTo('C') <= 0 ? Tone.ok : Tone.danger)),
                    jc(t.facColInspectionType, 'inspectionType', fmt: (v) => lbl(facInspectionTypeLabel, v)),
                    jc(t.facColPerformedOn, 'performedOn'),
                    jc(t.facColPerformer, 'performer'),
                    jc(t.facSource, 'source'),
                    jc(t.facColCorrection, 'correctionOf', fmt: (v) => v == null ? '' : t.facCorrectionOf(short(v))),
                  ]),
                ),
            t.facDuesTitle: (c) => Loader<List<Json>>(
                  load: () => c.api.fac.dues(widget.id),
                  builder: (c, rows, _) => DataTableView<Json>(rows: rows, columns: [
                    jc(t.facColInspectionType, 'inspectionType', fmt: (v) => lbl(facInspectionTypeLabel, v)),
                    jc(t.facColBaseDate, 'baseDate'),
                    jc(t.facColDueDate, 'dueDate'),
                    jc(t.facStatus, 'status', fmt: (v) => lbl(facDueStatusLabel, v)),
                    Col(t.facColRule, (r) => asJson(r['calcTrace'])['rule'] ?? asJson(r['calcTrace'])['ruleId'] ?? ''),
                  ]),
                ),
          }),
        ]);
        },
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
  Widget build(BuildContext context) {
    final t = context.l10n;
    return PageScaffold(title: t.facDuesTitle, actions: [
        for (final d in [30, 90, 180, 365])
          ChoiceChip(label: Text(t.facWithinDays('$d')), selected: _within == d, onSelected: (_) => setState(() => _within = d)),
      ], children: [
        Loader<List<Json>>(
          deps: [_within],
          load: () => context.api.fac.dueList(withinDays: _within),
          builder: (context, rows, _) => Section(
            title: t.facDueList,
            child: DataTableView<Json>(rows: rows, onTap: (r) => context.go('/fac/buildings/${r['buildingId']}'), columns: [
              Col('D-day', (r) => r['daysLeft'], cell: (r) {
                final (d, tone) = dDay(r['daysLeft'] as num?);
                return StatusBadge(d, tone: tone);
              }),
              Col(t.facColBuilding, (r) => '${r['buildingName']} ${r['dongName']}'),
              jc(t.facAddress, 'roadAddress'),
              jc(t.facColInspectionType, 'inspectionType', fmt: (v) => lbl(facInspectionTypeLabel, v)),
              jc(t.facColDueDate, 'dueDate'),
              jc(t.facStatus, 'status', fmt: (v) => lbl(facDueStatusLabel, v)),
            ]),
          ),
        ),
      ]);
  }
}
