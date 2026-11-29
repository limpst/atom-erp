import 'package:material_ui/material_ui.dart';

import '../../api/http_client.dart' show newIdempotencyKey;
import '../../api/labels.dart';
import '../../widgets/common.dart';
import '../../widgets/data_table_view.dart';
import '../../widgets/loader.dart';
import '../../widgets/pickers.dart';
import '../admin/admin_pages.dart' show empName;

String shortHash(Object? h) => h == null ? '—' : ('$h'.length > 10 ? '${'$h'.substring(0, 10)}…' : '$h');

/// 현장조사 (관리) — 회차 · 구역 잠금 · 동기화 충돌 해결 · 사진 검증
class FldAdminPage extends StatefulWidget {
  const FldAdminPage({super.key});
  @override
  State<FldAdminPage> createState() => _FldAdminPageState();
}

class _FldAdminPageState extends State<FldAdminPage> {
  String? _pid, _rid;
  int _v = 0;
  void _bump() => setState(() => _v++);

  Future<void> _resolve(Json c) async {
    final opts = {for (final r in FldApiRes.allowed(c)) r: lbl(fldResolutionLabel, r)};
    final f = await formDialog(context, '동기화 충돌 해결 — ${c['field']}', [
      FSpec('resolution', '해결 방식', kind: FKind.select, options: opts),
      FSpec('merged', '병합 값(MERGE 일 때)', initial: '${c['serverValue'] ?? ''}'),
    ], note: '서버 값: ${c['serverValue']} · 기기 값: ${c['localValue']} (${c['strategy']})', submit: '해결');
    if (f == null || !mounted) return;
    final res = f['resolution'] as String;
    final m = '${f['merged'] ?? ''}';
    await act(context, () => context.api.fld.resolve('${c['id']}', res, newIdempotencyKey(), merged: res == 'MERGE' ? {'value': num.tryParse(m) ?? m} : null),
        ok: (_) => '해결 — ${lbl(fldResolutionLabel, res)}', then: _bump);
  }

  @override
  Widget build(BuildContext context) => PageScaffold(title: '현장조사 (관리)', children: [
        Wrap(spacing: 12, runSpacing: 8, children: [
          ProjectPicker(value: _pid, onChanged: (v) => setState(() {
                _pid = v;
                _rid = null;
              })),
        ]),
        const SizedBox(height: 12),
        if (_pid != null)
          Loader<List<Json>>(
            deps: [_pid, _v],
            load: () => context.api.fld.rounds(_pid!),
            builder: (context, rounds, _) {
              if (rounds.isEmpty) return const Banner2('회차가 없습니다 — 조사 회차 · 구역 설정에서 만드세요');
              final rid = _rid ?? '${rounds.first['id']}';
              final round = rounds.firstWhere((r) => '${r['id']}' == rid, orElse: () => rounds.first);
              return Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
                Section(
                  title: '회차',
                  child: Wrap(spacing: 8, children: [
                    for (final r in rounds)
                      ChoiceChip(
                        selected: '${r['id']}' == rid,
                        label: Text('${r['roundNo']}회차 · ${lbl(fldSurveyTypeLabel, r['surveyType'])} · ${r['status']}'),
                        onSelected: (_) => setState(() => _rid = '${r['id']}'),
                      ),
                  ]),
                ),
                Section(
                  title: '구역 잠금 상태',
                  child: DataTableView<Json>(rows: asList(round['zones']), columns: [
                    jc('구역', 'zoneName'),
                    Col('담당', (z) => empName(z['assigneeId'])),
                    Col('상태', (z) => z['status'], cell: (z) => StatusBadge(lbl(fldZoneStatusLabel, z['status']), tone: z['status'] == 'LOCKED' ? Tone.ok : Tone.info)),
                    jc('결함', 'defectCount', numeric: true),
                  ], actions: (z) => [
                    TextButton(
                      onPressed: () async {
                        final chk = await act(context, () => context.api.fld.lockCheck('${z['id']}'), ok: (r) => r['ready'] == true ? '잠금 가능' : '잠금을 막는 사유 ${asList(r['issues']).length}건');
                        if (chk != null && context.mounted && chk['ready'] != true) {
                          await showDialog(
                            context: context,
                            builder: (c) => AlertDialog(
                              title: const Text('잠금을 막는 사유'),
                              content: SizedBox(
                                width: 560,
                                child: DataTableView<Json>(searchable: false, rows: asList(chk['issues']), columns: [
                                  jc('종류', 'kind', fmt: (v) => lbl(fldLockIssueLabel, v)), jc('결함', 'defectCode'), jc('사유', 'message'),
                                ]),
                              ),
                              actions: [TextButton(onPressed: () => Navigator.pop(c), child: const Text('닫기'))],
                            ),
                          );
                        }
                      },
                      child: const Text('잠금 점검'),
                    ),
                    if (z['status'] != 'LOCKED')
                      TextButton(
                        onPressed: () => act(context, () => context.api.fld.lock('${z['id']}'), ok: (_) => '구역 잠금', then: _bump),
                        child: const Text('잠금'),
                      ),
                  ]),
                ),
                Loader<List<Json>>(
                  deps: [rid, _v],
                  load: () => context.api.fld.conflicts(rid),
                  builder: (context, cs, _) => Section(
                    title: '동기화 충돌(미해결) ${cs.length}건',
                    child: DataTableView<Json>(rows: cs, empty: '미해결 충돌 없음', columns: [
                      Col('결함', (c) => short(c['defectId'])),
                      jc('항목', 'field'),
                      jc('방식', 'strategy'),
                      Col('서버(먼저 반영)', (c) => '${c['serverValue']}'),
                      Col('기기 값', (c) => '${c['localValue']}'),
                      Col('기기 · 작성자', (c) => '${short(c['localDeviceId'])} · ${empName(c['localActorId'])}'),
                      jc('HLC', 'localHlc'),
                    ], actions: (c) => [TextButton(key: ValueKey('resolve-${c['id']}'), onPressed: () => _resolve(c), child: const Text('해결'))]),
                  ),
                ),
                Loader<List<Json>>(
                  deps: [rid, _v],
                  load: () => context.api.fld.photos(rid),
                  builder: (context, ps, _) => Section(
                    title: '사진 검증 상태',
                    child: DataTableView<Json>(rows: ps, empty: '사진 없음', columns: [
                      jc('결함', 'defectCode'),
                      jc('종류', 'kind'),
                      Col('상태', (p) => p['uploadState'], cell: (p) => StatusBadge(lbl(fldUploadState, p['uploadState']),
                          tone: p['uploadState'] == 'VERIFIED' ? Tone.ok : (p['uploadState'] == 'REJECTED' ? Tone.danger : Tone.warn))),
                      Col('기기 해시', (p) => shortHash(p['deviceSha256'])),
                      Col('서버 해시', (p) => shortHash(p['serverSha256'])),
                      jc('사유', 'rejectReason'),
                    ], actions: (p) => [
                      TextButton(
                        onPressed: () => act(context, () => context.api.fld.verify('${p['photoId']}'), ok: (r) => '검증: ${r['result']}'),
                        child: const Text('검증'),
                      ),
                    ]),
                  ),
                ),
              ]);
            },
          ),
      ]);
}

class FldApiRes {
  static List<String> allowed(Json c) =>
      c['strategy'] == 'REMOVE_WINS' ? const ['KEEP_SERVER'] : const ['KEEP_SERVER', 'KEEP_CLIENT', 'MERGE'];
}
