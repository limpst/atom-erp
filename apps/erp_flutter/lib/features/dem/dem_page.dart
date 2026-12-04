import 'package:material_ui/material_ui.dart';

import '../../api/labels.dart';
import '../../l10n/l10n.dart';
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
              label: Text('${short(p['projectId'])} · ${lbl(demPackageTypeLabel, w['packageType'])} · ${lbl(demProjectStatusLabel, p['status'])}${w['supervisorGap'] == true ? context.l10n.demSupervisorGapSuffix : ''}'),
              onSelected: (_) => onChanged('${w['id']}'),
            ),
        if (projects.isEmpty) Text(context.l10n.demNoProjects),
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
  /// 현재 화면 언어 문자열. 요청이 끝난 뒤(화면을 떠난 뒤) 불려도 안전하게 전역 값으로 대신한다.
  AppLocalizations get t => mounted ? context.l10n : AppLocale.strings;

  @override
  Widget build(BuildContext context) => Loader<List<Json>>(
        load: () => context.api.dem.projects(),
        builder: (context, projects, _) {
          final allWp = [for (final p in projects) ...asList(p['workPackages'])];
          final wpId = _wp ?? (allWp.isEmpty ? null : '${allWp.first['id']}');
          final wp = allWp.where((w) => '${w['id']}' == wpId).firstOrNull;
          return PageScaffold(title: t.demTitle, children: [
            Section(title: t.demWorkPackage, child: WpSelector(projects: projects, value: wpId, onChanged: (v) => setState(() => _wp = v))),
            if (wp != null)
              Tabs(tabs: {
                t.demTabSupervisors: (c) => _supervisors(c, wpId!),
                t.demDailyLog: (c) => _logs(c, wpId!),
                t.demTabDocs: (c) => _docs(c, wpId!),
              }),
          ]);
        },
      );

  Widget _supervisors(BuildContext context, String wp) => Loader<Json>(
        deps: [wp, _v],
        load: () => context.api.dem.supervisors(wp),
        builder: (context, d, _) => Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
          for (final a in asList(d['alerts']).where((a) => a['resolvedAt'] == null))
            Banner2(t.demSupervisorAlert(a['kind'] == 'CREDENTIAL_EXPIRED' ? t.demCredentialExpired : t.demResigned, empName(a['employeeId'])), tone: Tone.danger),
          Section(
            title: t.demSupervisor,
            actions: [
              FilledButton(
                key: const ValueKey('dem-assign'),
                onPressed: () async {
                  final f = await formDialog(context, t.demAssignTitle, [
                    FSpec('employeeId', t.demSupervisor, kind: FKind.select, options: staffOptions),
                    FSpec('role', t.demRole, kind: FKind.select, options: {'ASSISTANT': t.demRoleAssistant, 'CHIEF': t.demRoleChief}),
                    FSpec('validFrom', t.demValidFrom, kind: FKind.date, initial: todayIso(), required: true),
                    FSpec('reason', t.demReason),
                  ], submit: t.demAssign);
                  if (f == null || !context.mounted) return;
                  await act(context, () => context.api.dem.assign(wp, f), ok: (a) => t.demAssigned(empName(a['employeeId']), a['role'] == 'CHIEF' ? t.demRoleChief : t.demRoleAssistant), then: _bump);
                },
                child: Text(t.demAssign),
              ),
            ],
            child: DataTableView<Json>(rows: asList(d['assignments']), columns: [
              Col(t.demSupervisor, (a) => empName(a['employeeId'])),
              Col(t.demRole, (a) => a['role'] == 'CHIEF' ? t.demRoleChief : t.demRoleAssistant),
              Col(t.demPeriod, (a) => a['validFrom'], text: (a) => '${a['validFrom']} ~ ${a['validTo'] ?? ''}'),
              Col(t.demStatus, (a) => a['status'], cell: (a) => StatusBadge('${a['status']}', tone: a['status'] == 'ACTIVE' ? Tone.ok : Tone.none)),
              Col(t.demQualificationAtAssign, (a) {
                final s = asJson(a['hrqCheckSnapshot']);
                return s.isEmpty ? '—' : '${s['qualified'] == true ? t.demQualified : t.demNotQualified} · ${asList(s['credentials']).map((c) => '${c['typeCode']} ${c['status']}').join(', ')}';
              }),
            ], actions: (a) => [
              if (a['status'] == 'ACTIVE')
                TextButton(onPressed: () => act(context, () => context.api.dem.release('${a['id']}', todayIso()), ok: (_) => t.demRelease, then: _bump), child: Text(t.demRelease)),
            ]),
          ),
        ]),
      );

  Widget _logs(BuildContext context, String wp) => Loader<List<Json>>(
        deps: [wp, _v],
        load: () => context.api.dem.dailyLogs(wp),
        builder: (context, rows, _) => Section(
          title: t.demDailyLog,
          actions: [TextButton(onPressed: () => context.go('/dem/logs?wp=$wp'), child: Text(t.demGoToLogs))],
          child: DataTableView<Json>(rows: rows, onTap: (l) async {
            final d = await context.api.dem.dailyLog('${l['id']}').catchError((_) => <String, dynamic>{});
            if (context.mounted) await showJson(context, t.demLogDialogTitle('${l['logDate']}'), d);
          }, columns: [
            jc(t.demColDate, 'logDate'),
            jc(t.demColPhase, 'phaseCode', fmt: (v) => lbl(demPhaseLabel, v)),
            jc(t.demColProgress, 'progressPct', fmt: (v) => v == null ? '—' : '$v%', numeric: true),
            jc(t.demColWorkers, 'workersCount', numeric: true),
            Col(t.demColAuthor, (l) => empName(l['authorId'])),
            Col(t.demStatus, (l) => l['status'], cell: (l) => StatusBadge('${l['status']}${l['lateSync'] == true ? t.demLateSyncSuffix : ''}', tone: l['status'] == 'LOCKED' ? Tone.ok : Tone.info)),
            jc(t.demColLockedAt, 'lockedAt', fmt: fmtDateTime),
            jc(t.demColContentHash, 'contentSha256', fmt: short),
            Col(t.demColAmendments, (l) => l['pendingAmendments'], text: (l) => t.demAmendmentCount('${l['amendments'] ?? 0}', '${l['pendingAmendments'] ?? 0}')),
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
              title: t.demDocsRevisions,
              actions: [OutlinedButton(onPressed: () => _issue(context, wp, revs), child: Text(t.demIssueTransmittal))],
              child: DataTableView<Json>(rows: revs, columns: [
                Col(t.demColDoc, (r) => '${r['docNo']} ${asJson(r['_doc'])['title']}'),
                Col(t.demColDiscipline, (r) => asJson(r['_doc'])['discipline']),
                Col(t.demColRevision, (r) => r['issuedRev'] == null ? '${r['revCode']}' : t.demRevIssued('${r['revCode']}', '${r['issuedRev']}')),
                Col(t.demStatus, (r) => r['status'], cell: (r) => StatusBadge(lbl(demRevisionStatusLabel, r['status']), tone: r['status'] == 'ISSUED' ? Tone.ok : Tone.info)),
                Col(t.demColOpenComments, (r) => asJson(r['_doc'])['unresolvedComments'], numeric: true),
                jc(t.demColIssued, 'issuedAt', fmt: fmtDateTime),
              ], actions: (r) => [
                if (r['status'] == 'WIP') TextButton(onPressed: () => act(context, () => context.api.dem.revisionCommand('${r['id']}', 'request-review'), ok: (_) => t.demReviewRequested, then: _bump), child: Text(t.demRequestReview)),
                if (r['status'] == 'INTERNAL_REVIEW' && context.hasRole(['PM'])) ...[
                  TextButton(onPressed: () => act(context, () => context.api.dem.revisionCommand('${r['id']}', 'approve'), ok: (_) => t.demApprove, then: _bump), child: Text(t.demApprove)),
                  TextButton(onPressed: () => act(context, () => context.api.dem.revisionCommand('${r['id']}', 'reject'), ok: (_) => t.demReject, then: _bump), child: Text(t.demReject)),
                ],
                TextButton(onPressed: () => _comments(context, r), child: Text(t.demComments)),
              ]),
            ),
            Section(
              title: t.demTransmittalHistory,
              child: DataTableView<Json>(rows: trs, columns: [
                jc(t.demColTransmittalNo, 'transmittalNo'),
                jc(t.demColPurpose, 'purpose', fmt: (v) => lbl(demPurposeLabel, v)),
                jc(t.demColRecipient, 'recipientName'),
                jc(t.demColIssued, 'issuedAt', fmt: fmtDateTime),
                Col(t.demColRevision, (x) => asList(x['revisions']).map((r) => '${r['docNo']} ${r['issuedRev'] ?? r['revCode']}').join(', ')),
              ]),
            ),
          ]);
        },
      );

  Future<void> _issue(BuildContext context, String wp, List<Json> revs) async {
    final candidates = revs.where((r) => r['status'] == 'APPROVED').toList();
    if (candidates.isEmpty) {
      ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(t.demNoApprovedRevisions)));
      return;
    }
    final f = await formDialog(context, t.demIssueTransmittal, [
      FSpec('purpose', t.demColPurpose, kind: FKind.select, options: demPurposeLabel, initial: 'FOR_CONSTRUCTION'),
      for (final r in candidates) FSpec('rev:${r['id']}', t.demIssueRevOption('${r['docNo']}', '${r['revCode']}', '${asJson(r['_doc'])['unresolvedComments']}'), kind: FKind.check, initial: true),
    ], note: t.demIssueNote, submit: t.demIssue);
    if (f == null || !context.mounted) return;
    final picked = [for (final e in f.entries) if (e.key.startsWith('rev:') && e.value == true) e.key.substring(4)];
    await act(context, () => context.api.dem.issue({'workPackageId': wp, 'purpose': f['purpose'], 'revisionIds': picked, 'recipientName': '(합성) 시공사 현장소장'}),
        ok: (x) => t.demIssued('${x['transmittalNo']}'), then: _bump);
  }

  Future<void> _comments(BuildContext context, Json rev) => showDialog(
        context: context,
        builder: (c) => AlertDialog(
          title: Text(t.demCommentsTitle('${rev['docNo']}', '${rev['revCode']}')),
          content: SizedBox(
            width: 760,
            child: SingleChildScrollView(
              child: StatefulBuilder(
                builder: (c, setS) => Loader<List<Json>>(
                  load: () => c.api.dem.comments('${rev['id']}'),
                  builder: (c, cs, reload) => Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
                    DataTableView<Json>(searchable: false, rows: cs, empty: t.demNoComments, columns: [
                      jc(t.demColNo, 'commentNo'),
                      Col(t.demColSourceSeverity, (x) => '${x['source']} · ${x['severity']}'),
                      jc(t.demColBody, 'body'),
                      Col(t.demStatus, (x) => x['status'], cell: (x) => StatusBadge(lbl(demCommentStatusLabel, x['status']), tone: x['unresolved'] == true ? Tone.warn : Tone.ok)),
                      Col(t.demColReplies, (x) => asList(x['replies']).map((r) => '${r['previousStatus']}→${r['resultingStatus']}: ${r['body']}').join(' / ')),
                    ], actions: (x) => [
                      for (final to in demCommentNext['${x['status']}'] ?? const <String>[])
                        TextButton(
                          onPressed: () async {
                            final f = await formDialog(c, t.demReplyTitle(lbl(demCommentStatusLabel, to)), [FSpec('body', t.demColBody, required: true)], submit: t.demReply);
                            if (f == null || !c.mounted) return;
                            await act(c, () => c.api.dem.reply('${x['id']}', {'body': f['body'], 'resultingStatus': to}), ok: (_) => t.demReply, then: reload);
                          },
                          child: Text(lbl(demCommentStatusLabel, to)),
                        ),
                    ]),
                    const SizedBox(height: 8),
                    Align(
                      alignment: Alignment.centerLeft,
                      child: OutlinedButton(
                        onPressed: () async {
                          final f = await formDialog(c, t.demAddComment, [
                            FSpec('severity', t.demSeverity, kind: FKind.select, options: {'MINOR': 'MINOR', 'MAJOR': 'MAJOR', 'CRITICAL': 'CRITICAL'}),
                            FSpec('body', t.demColBody, required: true, kind: FKind.multiline),
                          ], submit: t.demRegister);
                          if (f == null || !c.mounted) return;
                          await act(c, () => c.api.dem.addComment('${rev['id']}', {'source': 'INTERNAL', ...f}), ok: (_) => t.demAddComment, then: () {
                            reload();
                            _bump();
                          });
                        },
                        child: Text(t.demAddComment),
                      ),
                    ),
                  ]),
                ),
              ),
            ),
          ),
          actions: [TextButton(onPressed: () => Navigator.pop(c), child: Text(t.demClose))],
        ),
      );
}
