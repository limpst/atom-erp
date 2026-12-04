import 'dart:typed_data';

import 'package:material_ui/material_ui.dart';

import '../../api/fac_drawing_api.dart';
import '../../api/http_client.dart' show ProblemError, newIdempotencyKey;
import '../../api/labels.dart';
import '../../l10n/l10n.dart';
import '../../widgets/common.dart';
import '../../widgets/data_table_view.dart';
import '../../widgets/loader.dart';
import '../../widgets/pickers.dart';
import '../../widgets/download.dart' show pickFile;
import '../admin/admin_pages.dart' show empName, staffOptions;
import 'photo_picker.dart';

/// 조사 회차 · 구역 설정 (PM)
class FldSetupPage extends StatefulWidget {
  const FldSetupPage({super.key, this.filePicker});

  /// 도면 그림 고르기(시험용 대역). 없으면 web = 파일 선택, Android = 갤러리
  final Future<(String, Uint8List)?> Function()? filePicker;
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
    final t = context.l10n;
    final f = await formDialog(context, t.fldSetNewRound, [
      FSpec('buildingId', t.fldSetBuilding, kind: FKind.select, options: {for (final b in buildings) '${b['id']}': '${b['name']} ${b['dongName']}'}),
      FSpec('surveyType', t.fldSetSurveyType, kind: FKind.select, options: fldSurveyTypeLabel, initial: 'PRECISE_INSPECTION'),
      FSpec('evidenceMode', t.fldSetEvidence, kind: FKind.check),
      FSpec('startedOn', t.fldSetStartedOn, kind: FKind.date, initial: todayIso()),
    ], submit: t.fldSetCreateRound);
    if (f == null || !mounted) return;
    final key = newIdempotencyKey();
    await act(context, () => api.fld.createRound({'projectId': _pid, ...f}, idempotencyKey: key), ok: (r) {
      _rid = '${r['id']}';
      return t.fldSetRoundCreated('${r['roundNo']}', lbl(fldSurveyTypeLabel, r['surveyType']));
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
    List<Json> sheets = const [];
    try {
      sheets = await FacDrawingApi(api.client).list('${round['buildingId']}');
    } catch (_) {}
    if (!mounted) return;
    final t = context.l10n;
    final floors = <String, String>{'': t.fldSetNoFloor};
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
    final f = await formDialog(context, t.fldSetAddZoneTitle('${round['roundNo']}'), [
      FSpec('zoneName', t.fldSetZoneName, required: true, hint: t.fldSetZoneNameHint),
      FSpec('floorNodeId', t.fldSetFloor, kind: FKind.select, options: floors, initial: ''),
      FSpec('assigneeId', t.fldSetAssignee, kind: FKind.select, options: assignees),
      FSpec('sheetId', t.fldSetSheet, kind: FKind.select, initial: '', options: {
        '': t.fldSetNoSheet,
        for (final d in sheets.where((d) => d['versionNo'] != null)) '${d['sheetId']}': '${d['title']} v${d['versionNo']} (${d['widthPx']}×${d['heightPx']})',
      }),
    ], submit: t.fldSetAddZone);
    if (f == null || !mounted) return;
    await act(context, () => api.fld.addZone('${round['id']}', {
          'zoneName': f['zoneName'],
          'floorNodeId': (f['floorNodeId'] as String?)?.isEmpty ?? true ? null : f['floorNodeId'],
          'assigneeId': f['assigneeId'],
          'sheetId': (f['sheetId'] as String?)?.isEmpty ?? true ? null : f['sheetId'],
        }, idempotencyKey: newIdempotencyKey()), ok: (z) => t.fldSetZoneAdded('${z['zoneName']}', empName(z['assigneeId'])), then: _bump);
  }

  /// 회차 건물에 도면 시트 올리기(PNG · JPEG, FAC 도면 API — 도면은 FAC 가 관리)
  Future<void> _uploadSheet(Json round) async {
    final api = context.api;
    final picked = widget.filePicker != null
        ? await widget.filePicker!()
        : await pickFile(accept: 'image/png,image/jpeg') ??
            await pickPhotoWithImagePicker(camera: false).then((p) => p == null ? null : (p.name, p.bytes));
    if (picked == null || !mounted) return;
    final t = context.l10n;
    final f = await formDialog(context, t.fldSetUploadTitle(picked.$1), [
      FSpec('title', t.fldSetSheetName, required: true, initial: picked.$1.replaceAll(RegExp(r'\.(png|jpe?g)$', caseSensitive: false), '')),
      FSpec('kind', t.fldSetKind, kind: FKind.select, options: fldSheetKinds, initial: 'PLAN'),
    ], submit: t.fldSetUpload, note: t.fldSetUploadNote);
    if (f == null || !mounted) return;
    await act(context, () => FacDrawingApi(api.client).upload('${round['buildingId']}', picked.$1, picked.$2, title: f['title'], kind: f['kind']),
        ok: (d) => t.fldSetSheetUploaded('${d['title']}', '${d['versionNo']}', '${d['widthPx']}', '${d['heightPx']}'), then: _bump);
  }

  @override
  Widget build(BuildContext context) {
    final t = context.l10n;
    return PageScaffold(title: t.fldSetTitle, children: [
        // 회차 · 구역 설정은 PM · ADMIN — 다른 역할에는 미리 알린다(서버도 거부, erp-web 과 같음)
        if (!context.hasRole(['PM', 'ADMIN'])) Banner2(t.aiFldSetupRoleWarn, key: const ValueKey('fld-setup-role-warn'), tone: Tone.warn),
        Section(title: t.fldSetProject, child: ProjectPicker(value: _pid, onChanged: (v) => setState(() {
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
                  title: t.fldSetRoundsTitle(rounds.length),
                  actions: [FilledButton.icon(key: const ValueKey('round-create'), onPressed: _createRound, icon: const Icon(Icons.add), label: Text(t.fldSetCreateRound))],
                  child: Wrap(spacing: 8, children: [
                    for (final r in rounds)
                      ChoiceChip(
                        selected: r == round,
                        label: Text(t.fldSetRoundChip('${r['roundNo']}', lbl(fldSurveyTypeLabel, r['surveyType']), asList(r['zones']).length)),
                        onSelected: (_) => setState(() => _rid = '${r['id']}'),
                      ),
                  ]),
                ),
                if (round != null)
                  Section(
                    title: t.fldSetZonesTitle('${round['roundNo']}', lbl(fldSurveyTypeLabel, round['surveyType'])),
                    actions: [OutlinedButton(key: const ValueKey('zone-add'), onPressed: () => _addZone(round), child: Text(t.fldSetAddZone))],
                    child: DataTableView<Json>(rows: asList(round['zones']), empty: t.fldSetNoZones, columns: [
                      jc(t.fldAdmColZone, 'zoneName'),
                      Col(t.fldSetFloor, (z) => short(z['floorNodeId'])),
                      Col(t.fldAdmColAssignee, (z) => empName(z['assigneeId'])),
                      jc(t.fldAdmColStatus, 'status', fmt: (v) => lbl(fldZoneStatusLabel, v)),
                      jc(t.fldAdmColDefects, 'defectCount', numeric: true),
                      Col(t.fldSetColSheet, (z) => asJson(z['sheet'])['title'] ?? '—'),
                    ]),
                  ),
                if (round != null)
                  Section(
                    title: t.fldSetSheetsTitle,
                    actions: [
                      OutlinedButton.icon(
                          key: const ValueKey('sheet-upload'), onPressed: () => _uploadSheet(round), icon: const Icon(Icons.upload_file), label: Text(t.fldSetUploadSheet)),
                    ],
                    child: Loader<List<Json>>(
                      deps: [round['buildingId'], _v],
                      load: () async {
                        try {
                          return await FacDrawingApi(context.api.client).list('${round['buildingId']}');
                        } on ProblemError catch (e) {
                          return [
                            {'title': t.fldSetSheetsLoadFailed('$e')}
                          ];
                        }
                      },
                      builder: (context, sheets, _) => DataTableView<Json>(rows: sheets, empty: t.fldSetNoSheets, columns: [
                        jc(t.fldSetColSheet, 'title'),
                        jc(t.fldSetKind, 'drawingKind', fmt: (v) => lbl(fldSheetKinds, v)),
                        jc(t.fldSetColVersion, 'versionNo', numeric: true),
                        Col(t.fldSetColSize, (d) => d['widthPx'] == null ? '—' : '${d['widthPx']}×${d['heightPx']}'),
                        jc(t.fldSetColMode, 'mode', fmt: (v) => v == 'SINGLE_IMAGE' ? t.fldSetModeSingle : '$v'),
                        Col('SHA-256', (d) => short(d['sha256'], 12)),
                      ]),
                    ),
                  ),
              ]);
            },
          ),
      ]);
  }
}

/// 도면 종류(FAC drawing_kind) — 현재 화면 언어(AppLocale)
Map<String, String> get fldSheetKinds {
  final t = AppLocale.strings;
  return {'PLAN': t.fldSheetKindPlan, 'ELEVATION': t.fldSheetKindElevation, 'SECTION': t.fldSheetKindSection, 'STRUCT': t.fldSheetKindStruct, 'ETC': t.fldSheetKindEtc};
}
