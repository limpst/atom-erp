import 'package:material_ui/material_ui.dart';

import '../../api/labels.dart';
import '../../widgets/common.dart';
import '../../widgets/data_table_view.dart';
import '../../widgets/loader.dart';
import '../../widgets/pickers.dart';
import '../admin/admin_pages.dart' show empName, staffOptions;

/// 작업 패키지 선택 줄(해체 · 감리 화면 공통)
class WpSelector extends StatelessWidget {
  const WpSelector({super.key, required this.projects, required this.value, required this.onChanged});
  final List<Json> projects;
  final String? value;
  final ValueChanged<String> onChanged;
  @override
  Widget build(BuildContext context) => Wrap(spacing: 8, runSpacing: 8, children: [
        for (final p in projects)
          for (final w in asList(p['workPackages']))
            ChoiceChip(
              selected: '${w['id']}' == value,
              label: Text('${short(p['projectId'])} · ${lbl(demPackageTypeLabel, w['packageType'])} · ${lbl(demProjectStatusLabel, p['status'])}${w['supervisorGap'] == true ? ' · 감리자 공백' : ''}'),
              onSelected: (_) => onChanged('${w['id']}'),
            ),
        if (projects.isEmpty) const Text('해체 · 감리 프로젝트가 없습니다'),
      ]);
}

/// 해체 · 감리 — 감리자 · 감리일지 · 도서(리비전 · 트랜스미털 · 검토의견)
class DemPage extends StatefulWidget {
  const DemPage({super.key});
  @override
  State<DemPage> createState() => _DemPageState();
}

class _DemPageState extends State<DemPage> {
  String? _wp;
  int _v = 0;
  void _bump() => setState(() => _v++);

  @override
  Widget build(BuildContext context) => Loader<List<Json>>(
        load: () => context.api.dem.projects(),
        builder: (context, projects, _) {
          final allWp = [for (final p in projects) ...asList(p['workPackages'])];
          final wpId = _wp ?? (allWp.isEmpty ? null : '${allWp.first['id']}');
          final wp = allWp.where((w) => '${w['id']}' == wpId).firstOrNull;
          return PageScaffold(title: '해체 · 감리', children: [
            Section(title: '작업 패키지', child: WpSelector(projects: projects, value: wpId, onChanged: (v) => setState(() => _wp = v))),
            if (wp != null)
              Tabs(tabs: {
                '감리자': (c) => _supervisors(c, wpId!),
                '감리일지': (c) => _logs(c, wpId!),
                '도서 · 트랜스미털 · 검토의견': (c) => _docs(c, wpId!),
              }),
          ]);
        },
      );

  Widget _supervisors(BuildContext context, String wp) => Loader<Json>(
        deps: [wp, _v],
        load: () => context.api.dem.supervisors(wp),
        builder: (context, d, _) => Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
          for (final a in asList(d['alerts']).where((a) => a['resolvedAt'] == null))
            Banner2('${a['kind'] == 'CREDENTIAL_EXPIRED' ? '자격 만료' : '퇴사'} — ${empName(a['employeeId'])} · 대체 감리자를 정할 때까지 일지 작성이 막힙니다', tone: Tone.danger),
          Section(
            title: '감리원',
            actions: [
              FilledButton(
                key: const ValueKey('dem-assign'),
                onPressed: () async {
                  final f = await formDialog(context, '감리원 지정 (HRQ 자격 확인)', [
                    FSpec('employeeId', '감리원', kind: FKind.select, options: staffOptions),
                    const FSpec('role', '구분', kind: FKind.select, options: {'ASSISTANT': '보조', 'CHIEF': '책임'}),
                    FSpec('validFrom', '시작일', kind: FKind.date, initial: todayIso(), required: true),
                    const FSpec('reason', '사유'),
                  ], submit: '지정');
                  if (f == null || !context.mounted) return;
                  await act(context, () => context.api.dem.assign(wp, f), ok: (a) => '${empName(a['employeeId'])} ${a['role'] == 'CHIEF' ? '책임' : '보조'} 감리원 지정', then: _bump);
                },
                child: const Text('지정'),
              ),
            ],
            child: DataTableView<Json>(rows: asList(d['assignments']), columns: [
              Col('감리원', (a) => empName(a['employeeId'])),
              Col('구분', (a) => a['role'] == 'CHIEF' ? '책임' : '보조'),
              Col('기간', (a) => a['validFrom'], text: (a) => '${a['validFrom']} ~ ${a['validTo'] ?? ''}'),
              Col('상태', (a) => a['status'], cell: (a) => StatusBadge('${a['status']}', tone: a['status'] == 'ACTIVE' ? Tone.ok : Tone.none)),
              Col('자격(배정 시 확인)', (a) {
                final s = asJson(a['hrqCheckSnapshot']);
                return s.isEmpty ? '—' : '${s['qualified'] == true ? '적격' : '부적격'} · ${asList(s['credentials']).map((c) => '${c['typeCode']} ${c['status']}').join(', ')}';
              }),
            ], actions: (a) => [
              if (a['status'] == 'ACTIVE')
                TextButton(onPressed: () => act(context, () => context.api.dem.release('${a['id']}', todayIso()), ok: (_) => '해제', then: _bump), child: const Text('해제')),
            ]),
          ),
        ]),
      );

  Widget _logs(BuildContext context, String wp) => Loader<List<Json>>(
        deps: [wp, _v],
        load: () => context.api.dem.dailyLogs(wp),
        builder: (context, rows, _) => Section(
          title: '감리일지',
          actions: [TextButton(onPressed: () => context.go('/dem/logs?wp=$wp'), child: const Text('일지 작성 · 정정 →'))],
          child: DataTableView<Json>(rows: rows, onTap: (l) async {
            final d = await context.api.dem.dailyLog('${l['id']}').catchError((_) => <String, dynamic>{});
            if (context.mounted) await showJson(context, '감리일지 ${l['logDate']}', d);
          }, columns: [
            jc('일자', 'logDate'),
            jc('공정', 'phaseCode', fmt: (v) => lbl(demPhaseLabel, v)),
            jc('진척', 'progressPct', fmt: (v) => v == null ? '—' : '$v%', numeric: true),
            jc('인원', 'workersCount', numeric: true),
            Col('작성자', (l) => empName(l['authorId'])),
            Col('상태', (l) => l['status'], cell: (l) => StatusBadge('${l['status']}${l['lateSync'] == true ? ' · 늦은 동기화' : ''}', tone: l['status'] == 'LOCKED' ? Tone.ok : Tone.info)),
            jc('잠금 시각', 'lockedAt', fmt: fmtDateTime),
            jc('내용 해시', 'contentSha256', fmt: short),
            Col('정정', (l) => l['pendingAmendments'], text: (l) => '${l['amendments'] ?? 0} (대기 ${l['pendingAmendments'] ?? 0})'),
          ]),
        ),
      );

  Widget _docs(BuildContext context, String wp) => Loader<(List<Json>, List<Json>)>(
        deps: [wp, _v],
        load: () async => (await context.api.dem.documents(wp), await context.api.dem.transmittals(wp).catchError((_) => <Json>[])),
        builder: (context, d, _) {
          final (docs, trs) = d;
          final revs = [for (final doc in docs) for (final r in asList(doc['revisions'])) {...r, '_doc': doc}];
          return Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
            Section(
              title: '도서 · 리비전',
              actions: [OutlinedButton(onPressed: () => _issue(context, wp, revs), child: const Text('트랜스미털 발행'))],
              child: DataTableView<Json>(rows: revs, columns: [
                Col('도서', (r) => '${r['docNo']} ${asJson(r['_doc'])['title']}'),
                Col('분야', (r) => asJson(r['_doc'])['discipline']),
                Col('리비전', (r) => '${r['revCode']}${r['issuedRev'] == null ? '' : ' (발행 ${r['issuedRev']})'}'),
                Col('상태', (r) => r['status'], cell: (r) => StatusBadge(lbl(demRevisionStatusLabel, r['status']), tone: r['status'] == 'ISSUED' ? Tone.ok : Tone.info)),
                Col('미결 의견', (r) => asJson(r['_doc'])['unresolvedComments'], numeric: true),
                jc('발행', 'issuedAt', fmt: fmtDateTime),
              ], actions: (r) => [
                if (r['status'] == 'WIP') TextButton(onPressed: () => act(context, () => context.api.dem.revisionCommand('${r['id']}', 'request-review'), ok: (_) => '내부 검토 요청', then: _bump), child: const Text('검토 요청')),
                if (r['status'] == 'INTERNAL_REVIEW' && context.hasRole(['PM'])) ...[
                  TextButton(onPressed: () => act(context, () => context.api.dem.revisionCommand('${r['id']}', 'approve'), ok: (_) => '승인', then: _bump), child: const Text('승인')),
                  TextButton(onPressed: () => act(context, () => context.api.dem.revisionCommand('${r['id']}', 'reject'), ok: (_) => '반려', then: _bump), child: const Text('반려')),
                ],
                TextButton(onPressed: () => _comments(context, r), child: const Text('검토의견')),
              ]),
            ),
            Section(
              title: '트랜스미털 이력',
              child: DataTableView<Json>(rows: trs, columns: [
                jc('발행 번호', 'transmittalNo'),
                jc('목적', 'purpose', fmt: (v) => lbl(demPurposeLabel, v)),
                jc('수신', 'recipientName'),
                jc('발행', 'issuedAt', fmt: fmtDateTime),
                Col('리비전', (t) => asList(t['revisions']).map((r) => '${r['docNo']} ${r['issuedRev'] ?? r['revCode']}').join(', ')),
              ]),
            ),
          ]);
        },
      );

  Future<void> _issue(BuildContext context, String wp, List<Json> revs) async {
    final candidates = revs.where((r) => r['status'] == 'APPROVED').toList();
    if (candidates.isEmpty) {
      ScaffoldMessenger.of(context).showSnackBar(const SnackBar(content: Text('승인된 리비전이 없습니다')));
      return;
    }
    final f = await formDialog(context, '트랜스미털 발행', [
      const FSpec('purpose', '목적', kind: FKind.select, options: demPurposeLabel, initial: 'FOR_CONSTRUCTION'),
      for (final r in candidates) FSpec('rev:${r['id']}', '${r['docNo']} Rev.${r['revCode']} (미결 의견 ${asJson(r['_doc'])['unresolvedComments']})', kind: FKind.check, initial: true),
    ], note: '시공용(FOR_CONSTRUCTION)은 미결 검토의견이 하나라도 있으면 발행되지 않습니다.', submit: '발행');
    if (f == null || !context.mounted) return;
    final picked = [for (final e in f.entries) if (e.key.startsWith('rev:') && e.value == true) e.key.substring(4)];
    await act(context, () => context.api.dem.issue({'workPackageId': wp, 'purpose': f['purpose'], 'revisionIds': picked, 'recipientName': '(합성) 시공사 현장소장'}),
        ok: (t) => '발행 ${t['transmittalNo']}', then: _bump);
  }

  Future<void> _comments(BuildContext context, Json rev) => showDialog(
        context: context,
        builder: (c) => AlertDialog(
          title: Text('검토의견 — ${rev['docNo']} Rev.${rev['revCode']}'),
          content: SizedBox(
            width: 760,
            child: SingleChildScrollView(
              child: StatefulBuilder(
                builder: (c, setS) => Loader<List<Json>>(
                  load: () => c.api.dem.comments('${rev['id']}'),
                  builder: (c, cs, reload) => Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
                    DataTableView<Json>(searchable: false, rows: cs, empty: '의견 없음', columns: [
                      jc('번호', 'commentNo'),
                      Col('출처 · 중요도', (x) => '${x['source']} · ${x['severity']}'),
                      jc('내용', 'body'),
                      Col('상태', (x) => x['status'], cell: (x) => StatusBadge(lbl(demCommentStatusLabel, x['status']), tone: x['unresolved'] == true ? Tone.warn : Tone.ok)),
                      Col('회신', (x) => asList(x['replies']).map((r) => '${r['previousStatus']}→${r['resultingStatus']}: ${r['body']}').join(' / ')),
                    ], actions: (x) => [
                      for (final to in demCommentNext['${x['status']}'] ?? const <String>[])
                        TextButton(
                          onPressed: () async {
                            final f = await formDialog(c, '회신 → ${lbl(demCommentStatusLabel, to)}', [const FSpec('body', '내용', required: true)], submit: '회신');
                            if (f == null || !c.mounted) return;
                            await act(c, () => c.api.dem.reply('${x['id']}', {'body': f['body'], 'resultingStatus': to}), ok: (_) => '회신', then: reload);
                          },
                          child: Text(lbl(demCommentStatusLabel, to)),
                        ),
                    ]),
                    const SizedBox(height: 8),
                    Align(
                      alignment: Alignment.centerLeft,
                      child: OutlinedButton(
                        onPressed: () async {
                          final f = await formDialog(c, '의견 등록', [
                            const FSpec('severity', '중요도', kind: FKind.select, options: {'MINOR': 'MINOR', 'MAJOR': 'MAJOR', 'CRITICAL': 'CRITICAL'}),
                            const FSpec('body', '내용', required: true, kind: FKind.multiline),
                          ], submit: '등록');
                          if (f == null || !c.mounted) return;
                          await act(c, () => c.api.dem.addComment('${rev['id']}', {'source': 'INTERNAL', ...f}), ok: (_) => '의견 등록', then: () {
                            reload();
                            _bump();
                          });
                        },
                        child: const Text('의견 등록'),
                      ),
                    ),
                  ]),
                ),
              ),
            ),
          ),
          actions: [TextButton(onPressed: () => Navigator.pop(c), child: const Text('닫기'))],
        ),
      );
}
