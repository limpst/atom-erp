import 'package:material_ui/material_ui.dart';

import '../../api/labels.dart';
import '../../l10n/l10n.dart';
import '../../widgets/common.dart';
import '../../widgets/data_table_view.dart';
import '../../widgets/loader.dart';
import '../../widgets/pickers.dart';
import '../admin/admin_pages.dart' show empName, staffOptions;

/// 감리원 자격 경고(erp-web credentialWarning 과 같음): 만료(EXPIRED · 만료 이벤트 수신 · 만료일 지남) = danger, 30일 이내 만료 = warn, 그 밖 = null
(String, Tone)? credentialWarning(Json c, String today, AppLocalizations t) {
  final exp = c['expiresOn'] as String?;
  if (c['status'] == 'EXPIRED' || c['expiredEventReceived'] == true || (exp != null && exp.compareTo(today) < 0)) return (t.aiDemCredExpired, Tone.danger);
  if (exp != null) {
    final days = DateTime.parse(exp).difference(DateTime.parse(today)).inDays;
    if (days <= 30) return (t.aiDemCredExpiring('$days'), Tone.warn);
  }
  return null;
}

/// 시공용(FOR_CONSTRUCTION) 발행을 막는 도서: 고른 리비전을 가진 도서 중 미결 검토의견이 있는 것(BR-DEM-009)
List<Json> constructionBlockers(List<Json> docs, List<String> revisionIds) => [
      for (final d in docs)
        if (asList(d['revisions']).any((r) => revisionIds.contains('${r['id']}')) && ((d['unresolvedComments'] as num?) ?? 0) > 0) d,
    ];

/// 지정 거절 사유 코드 → 현재 언어
String demRefusalReason(AppLocalizations t, Object? code) => switch ('$code') {
      'CREDENTIAL_EXPIRED' => t.aiDemCredExpired,
      'NO_VALID_QUALIFICATION' => t.aiDemReasonNoQual,
      'EMPLOYEE_TERMINATED' => t.aiDemReasonTerminated,
      _ => '$code',
    };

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
                t.demTabSupervisors: (c) => _supervisors(c, wpId!, wp),
                t.demDailyLog: (c) => _logs(c, wpId!),
                t.demTabDocs: (c) => _docs(c, wpId!),
              }),
          ]);
        },
      );

  /// 감리원 지정(PM): 고른 직원의 HRQ 자격을 먼저 보여 주고(만료 · 임박 경고), 거절(DEM-422-002 · 422-003 · 409-003)이면 사유 목록
  Future<void> _assign(BuildContext context, String wp, Set<String> activeIds) async {
    final f = await formDialog(context, t.demAssignTitle, [
      FSpec('employeeId', t.demSupervisor, kind: FKind.select, options: {for (final e in staffOptions.entries) if (!activeIds.contains(e.key)) e.key: e.value}),
      FSpec('role', t.demRole, kind: FKind.select, options: {'ASSISTANT': t.demRoleAssistant, 'CHIEF': t.demRoleChief}),
      FSpec('validFrom', t.demValidFrom, kind: FKind.date, initial: todayIso(), required: true),
      FSpec('reason', t.demReason),
    ], submit: t.demAssign);
    if (f == null || !context.mounted) return;
    // 배정 전 자격 미리 보기 — 조회 실패(권한 없음)면 건너뛰고 서버가 판정한다
    Json emp = const {};
    try {
      emp = await context.api.dem.employee('${f['employeeId']}');
    } catch (_) {}
    if (!context.mounted) return;
    final creds = asList(emp['credentials']);
    final today = todayIso();
    final warn = creds.isEmpty || creds.any((c) => credentialWarning(c, today, t) != null);
    if (emp.isNotEmpty && warn) {
      final go = await showDialog<bool>(
        context: context,
        builder: (c) => AlertDialog(
          title: Text(t.aiDemCandidateTitle),
          content: Column(key: const ValueKey('dem-candidate-creds'), mainAxisSize: MainAxisSize.min, crossAxisAlignment: CrossAxisAlignment.start, children: [
            if (creds.isEmpty) StatusBadge(t.aiDemCandidateNone, tone: Tone.warn),
            for (final cr in creds)
              Wrap(spacing: 6, crossAxisAlignment: WrapCrossAlignment.center, children: [
                Text('${cr['typeCode']} (${cr['status']}${cr['expiresOn'] == null ? '' : ' ~${cr['expiresOn']}'})'),
                if (credentialWarning(cr, today, t) case (final label, final tone)) StatusBadge(label, tone: tone),
              ]),
          ]),
          actions: [
            TextButton(onPressed: () => Navigator.pop(c, false), child: Text(t.demClose)),
            FilledButton(key: const ValueKey('dem-assign-anyway'), onPressed: () => Navigator.pop(c, true), child: Text(t.aiDemCandidateContinue)),
          ],
        ),
      );
      if (go != true || !context.mounted) return;
    }
    ProblemError? refused;
    await act(context, () async {
      try {
        return await context.api.dem.assign(wp, f);
      } on ProblemError catch (e) {
        if (const ['DEM-422-002', 'DEM-422-003', 'DEM-409-003'].contains(e.code)) refused = e;
        rethrow;
      }
    }, ok: (a) => t.demAssigned(empName(a['employeeId']), a['role'] == 'CHIEF' ? t.demRoleChief : t.demRoleAssistant), then: _bump);
    final r = refused;
    if (r != null && context.mounted) {
      final reasons = (r.problem['reasons'] as List?) ?? const [];
      await showDialog<void>(
        context: context,
        builder: (c) => AlertDialog(
          key: const ValueKey('dem-assign-refused'),
          title: Text(t.aiDemAssignRefused),
          content: Column(mainAxisSize: MainAxisSize.min, crossAxisAlignment: CrossAxisAlignment.start, children: [
            Text('[${r.code}] ${r.title}'),
            if (reasons.isNotEmpty) Text(t.aiDemRefusedReasons(reasons.map((x) => demRefusalReason(t, x)).join(', '))),
          ]),
          actions: [TextButton(onPressed: () => Navigator.pop(c), child: Text(t.demClose))],
        ),
      );
    }
  }

  Widget _supervisors(BuildContext context, String wp, Json wpInfo) => Loader<Json>(
        deps: [wp, _v],
        load: () => context.api.dem.supervisors(wp),
        builder: (context, d, _) {
          final today = todayIso();
          final active = asList(d['assignments']).where((a) => a['status'] == 'ACTIVE').toList();
          final warnCount = active.where((a) => asList(asJson(a['hrqCheckSnapshot'])['credentials']).any((c) => credentialWarning(c, today, t) != null)).length;
          return Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
          if (wpInfo['supervisorGap'] == true) Banner2(t.aiDemGapBanner, tone: Tone.danger),
          for (final a in asList(d['alerts']).where((a) => a['resolvedAt'] == null))
            Banner2(t.demSupervisorAlert(a['kind'] == 'CREDENTIAL_EXPIRED' ? t.demCredentialExpired : t.demResigned, empName(a['employeeId'])), tone: Tone.danger),
          if (warnCount > 0) Banner2(t.aiDemCredWarnBanner('$warnCount'), key: const ValueKey('dem-cred-warning'), tone: Tone.warn),
          Section(
            title: t.demSupervisor,
            actions: [
              // 감리원 지정 = PM(erp-web 과 같음)
              if (context.hasRole(['PM']))
                FilledButton(
                  key: const ValueKey('dem-assign'),
                  onPressed: () => _assign(context, wp, {for (final a in active) '${a['employeeId']}'}),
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
              }, cell: (a) {
                final s = asJson(a['hrqCheckSnapshot']);
                if (s.isEmpty) return const Text('—');
                return Wrap(spacing: 6, runSpacing: 4, crossAxisAlignment: WrapCrossAlignment.center, children: [
                  Text(s['qualified'] == true ? t.demQualified : t.demNotQualified),
                  for (final c in asList(s['credentials'])) ...[
                    Text('${c['typeCode']}${c['expiresOn'] == null ? '' : ' ~${c['expiresOn']}'}'),
                    switch (credentialWarning(c, today, t)) {
                      (final label, final tone) => StatusBadge(label, tone: tone),
                      null => StatusBadge(t.aiDemCredValid, tone: Tone.ok),
                    },
                  ],
                ]);
              }),
            ], actions: (a) => [
              if (a['status'] == 'ACTIVE' && context.hasRole(['PM']))
                TextButton(onPressed: () => act(context, () => context.api.dem.release('${a['id']}', todayIso()), ok: (_) => t.demRelease, then: _bump), child: Text(t.demRelease)),
            ]),
          ),
        ]);
        },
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
              // 트랜스미털 발행 = PM(erp-web 과 같음)
              actions: [if (context.hasRole(['PM'])) OutlinedButton(key: const ValueKey('dem-issue'), onPressed: () => _issue(context, wp, docs, revs), child: Text(t.demIssueTransmittal))],
              child: DataTableView<Json>(rows: revs, columns: [
                Col(t.demColDoc, (r) => '${r['docNo']} ${asJson(r['_doc'])['title']}'),
                Col(t.demColDiscipline, (r) => asJson(r['_doc'])['discipline']),
                Col(t.demColRevision, (r) => r['issuedRev'] == null ? '${r['revCode']}' : t.demRevIssued('${r['revCode']}', '${r['issuedRev']}')),
                Col(t.demStatus, (r) => r['status'], cell: (r) => StatusBadge(lbl(demRevisionStatusLabel, r['status']), tone: r['status'] == 'ISSUED' ? Tone.ok : Tone.info)),
                Col(t.demColOpenComments, (r) => asJson(r['_doc'])['unresolvedComments'], numeric: true),
                jc(t.demColIssued, 'issuedAt', fmt: fmtDateTime),
              ], actions: (r) => [
                if (r['status'] == 'WIP' && context.hasRole(['PM', 'ENG'])) TextButton(onPressed: () => act(context, () => context.api.dem.revisionCommand('${r['id']}', 'request-review'), ok: (_) => t.demReviewRequested, then: _bump), child: Text(t.demRequestReview)),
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

  Future<void> _alert(BuildContext context, String title, String body, {Key? key}) => showDialog<void>(
        context: context,
        builder: (c) => AlertDialog(
          key: key,
          title: Text(title),
          content: Text(body),
          actions: [TextButton(onPressed: () => Navigator.pop(c), child: Text(t.demClose))],
        ),
      );

  Future<void> _issue(BuildContext context, String wp, List<Json> docs, List<Json> revs) async {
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
    // 시공용은 미결 검토의견이 남은 도서를 보내지 않는다(서버도 DEM-409-002 로 막는다)
    final blockers = f['purpose'] == 'FOR_CONSTRUCTION' ? constructionBlockers(docs, picked) : const <Json>[];
    if (blockers.isNotEmpty) {
      await _alert(context, t.demIssueTransmittal, t.aiDemFcBlocked(blockers.map((d) => t.aiDemFcDocItem('${d['docNo']}', '${d['unresolvedComments']}')).join(', ')),
          key: const ValueKey('dem-fc-gate'));
      return;
    }
    if (!context.mounted) return;
    ProblemError? open;
    await act(context, () async {
      try {
        return await context.api.dem.issue({'workPackageId': wp, 'purpose': f['purpose'], 'revisionIds': picked, 'recipientName': '(합성) 시공사 현장소장'});
      } on ProblemError catch (e) {
        if (e.code == 'DEM-409-002') open = e;
        rethrow;
      }
    }, ok: (x) => t.demIssued('${x['transmittalNo']}'), then: _bump);
    final o = open;
    if (o != null && context.mounted) await _alert(context, t.demIssueTransmittal, t.aiDemOpenCommentsRefused('${o.problem['openCount'] ?? ''}'));
  }

  Future<void> _comments(BuildContext context, Json rev) {
    // 검토의견 쓰기 · 답변 = QA · PM · ENG. 대체된(SUPERSEDED) 리비전에는 새 의견을 달지 않는다(erp-web 과 같음)
    final canWrite = context.hasRole(['QA', 'PM', 'ENG']);
    return showDialog(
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
                      if (canWrite)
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
                    if (canWrite && rev['status'] == 'SUPERSEDED') Text(t.aiDemSupersededNoComment),
                    if (canWrite && rev['status'] != 'SUPERSEDED')
                    Align(
                      alignment: Alignment.centerLeft,
                      child: OutlinedButton(
                        key: const ValueKey('dem-add-comment'),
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
}
