import 'dart:typed_data';

import 'package:material_ui/material_ui.dart';

import '../../api/fac_drawing_api.dart';
import '../../api/http_client.dart' show ProblemError, newIdempotencyKey;
import '../../api/labels.dart';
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
    List<Json> sheets = const [];
    try {
      sheets = await FacDrawingApi(api.client).list('${round['buildingId']}');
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
      FSpec('sheetId', '도면 시트(현장 앱이 이 그림 위에 핀)', kind: FKind.select, initial: '', options: {
        '': '(도면 없음 — 격자)',
        for (final d in sheets.where((d) => d['versionNo'] != null)) '${d['sheetId']}': '${d['title']} v${d['versionNo']} (${d['widthPx']}×${d['heightPx']})',
      }),
    ], submit: '구역 추가');
    if (f == null || !mounted) return;
    await act(context, () => api.fld.addZone('${round['id']}', {
          'zoneName': f['zoneName'],
          'floorNodeId': (f['floorNodeId'] as String?)?.isEmpty ?? true ? null : f['floorNodeId'],
          'assigneeId': f['assigneeId'],
          'sheetId': (f['sheetId'] as String?)?.isEmpty ?? true ? null : f['sheetId'],
        }, idempotencyKey: newIdempotencyKey()), ok: (z) => '구역 ${z['zoneName']} 추가 — 담당 ${empName(z['assigneeId'])}', then: _bump);
  }

  /// 회차 건물에 도면 시트 올리기(PNG · JPEG, FAC 도면 API — 도면은 FAC 가 관리)
  Future<void> _uploadSheet(Json round) async {
    final api = context.api;
    final picked = widget.filePicker != null
        ? await widget.filePicker!()
        : await pickFile(accept: 'image/png,image/jpeg') ??
            await pickPhotoWithImagePicker(camera: false).then((p) => p == null ? null : (p.name, p.bytes));
    if (picked == null || !mounted) return;
    final f = await formDialog(context, '도면 시트 올리기 — ${picked.$1}', [
      FSpec('title', '도면 이름', required: true, initial: picked.$1.replaceAll(RegExp(r'\.(png|jpe?g)$', caseSensitive: false), '')),
      FSpec('kind', '종류', kind: FKind.select, options: fldSheetKinds, initial: 'PLAN'),
    ], submit: '올리기', note: 'PNG · JPEG 20 MB 이하, 한 변 16384 px 이하. 핀 좌표는 이 그림 기준(0~1)입니다.');
    if (f == null || !mounted) return;
    await act(context, () => FacDrawingApi(api.client).upload('${round['buildingId']}', picked.$1, picked.$2, title: f['title'], kind: f['kind']),
        ok: (d) => '도면 ${d['title']} v${d['versionNo']} (${d['widthPx']}×${d['heightPx']} px) 등록', then: _bump);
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
                      Col('도면', (z) => asJson(z['sheet'])['title'] ?? '—'),
                    ]),
                  ),
                if (round != null)
                  Section(
                    title: '회차 건물의 도면 시트',
                    actions: [
                      OutlinedButton.icon(
                          key: const ValueKey('sheet-upload'), onPressed: () => _uploadSheet(round), icon: const Icon(Icons.upload_file), label: const Text('도면 올리기')),
                    ],
                    child: Loader<List<Json>>(
                      deps: [round['buildingId'], _v],
                      load: () async {
                        try {
                          return await FacDrawingApi(context.api.client).list('${round['buildingId']}');
                        } on ProblemError catch (e) {
                          return [
                            {'title': '도면 목록을 읽지 못함: $e'}
                          ];
                        }
                      },
                      builder: (context, sheets, _) => DataTableView<Json>(rows: sheets, empty: '도면 없음 — 올리면 구역에 연결할 수 있습니다', columns: [
                        jc('도면', 'title'),
                        jc('종류', 'drawingKind', fmt: (v) => lbl(fldSheetKinds, v)),
                        jc('판', 'versionNo', numeric: true),
                        Col('크기 px', (d) => d['widthPx'] == null ? '—' : '${d['widthPx']}×${d['heightPx']}'),
                        jc('방식', 'mode', fmt: (v) => v == 'SINGLE_IMAGE' ? '단일 이미지' : '$v'),
                        Col('SHA-256', (d) => short(d['sha256'], 12)),
                      ]),
                    ),
                  ),
              ]);
            },
          ),
      ]);
}

/// 도면 종류(FAC drawing_kind)
const fldSheetKinds = <String, String>{'PLAN': '평면도', 'ELEVATION': '입면도', 'SECTION': '단면도', 'STRUCT': '구조도', 'ETC': '기타'};
