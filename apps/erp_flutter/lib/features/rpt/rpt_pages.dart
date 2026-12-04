import 'package:material_ui/material_ui.dart';

import '../../api/http_client.dart' show newIdempotencyKey;
import '../../api/labels.dart';
import '../../api/module_apis.dart';
import '../../widgets/common.dart';
import '../../widgets/data_table_view.dart';
import '../../widgets/download.dart';
import '../../widgets/loader.dart';
import '../../widgets/pickers.dart';
import '../../l10n/l10n.dart';
import '../admin/admin_pages.dart' show empName;
import 'rpt_i18n_panel.dart';

Tone revTone(Object? s) => s == 'PUBLISHED' || s == 'DELIVERED' ? Tone.ok : (s == 'SUPERSEDED' ? Tone.none : Tone.info);

class ReportsPage extends StatefulWidget {
  const ReportsPage({super.key});
  @override
  State<ReportsPage> createState() => _ReportsPageState();
}

class _ReportsPageState extends State<ReportsPage> {
  String? _pid;
  int _v = 0;

  Future<void> _create() async {
    final t = context.l10n;
    final f = await formDialog(context, t.rptNewReportDialog, [
      // 기본 제목은 서버에 저장되는 합성 자료라 번역하지 않는다
      FSpec('title', t.rptTitle, initial: '(합성) 정밀안전점검 보고서', required: true),
      FSpec('reportType', t.rptReportType, kind: FKind.select, options: rptReportTypeLabel, initial: 'RT_PRC'),
      FSpec('inspectionDate', t.rptInspectionDate, kind: FKind.date, initial: todayIso(), required: true),
      FSpec('locale', t.rptReportLanguage, kind: FKind.select, options: rptLocaleLabel, initial: 'ko'),
    ], submit: t.rptCreate);
    if (f == null || !mounted) return;
    final r = await act(context, () => context.api.rpt.create({'projectId': _pid, 'facilityId': newIdempotencyKey(), ...f}),
        ok: (r) => t.rptCreated('${r['currentRev']}'), then: () => setState(() => _v++));
    if (r != null && mounted) context.go('/reports/${r['id']}');
  }

  @override
  Widget build(BuildContext context) {
    final t = context.l10n;
    return PageScaffold(title: t.rptPageTitle, actions: [
      ProjectPicker(value: _pid, onChanged: (v) => setState(() => _pid = v)),
      if (_pid != null && context.hasRole(['PM', 'ENG']))
        FilledButton.icon(onPressed: _create, icon: const Icon(Icons.add), label: Text(t.rptNewReport)),
    ], children: [
      if (_pid != null)
        Loader<List<Json>>(
          deps: [_pid, _v],
          load: () => context.api.rpt.reports(_pid!),
          builder: (context, rows, _) => Section(
            title: t.rptListTitle,
            child: DataTableView<Json>(rows: rows, onTap: (r) => context.go('/reports/${r['id']}'), columns: [
              jc(t.rptTitle, 'title'),
              jc(t.rptType, 'reportType', fmt: (v) => lbl(rptReportTypeLabel, v)),
              jc(t.rptInspectionDate, 'inspectionDate'),
              Col(t.rptStatus, (r) => r['status'], cell: (r) => StatusBadge('${r['status']}', tone: revTone(r['status']))),
              jc('Rev', 'currentRev', numeric: true),
              Col(t.rptTemplate, (r) => asJson(r['templateVersion'])['semver']),
            ]),
          ),
        ),
    ]);
  }
}

class ReportDetailPage extends StatefulWidget {
  const ReportDetailPage({super.key, required this.id});
  final String id;
  @override
  State<ReportDetailPage> createState() => _ReportDetailPageState();
}

class _ReportDetailPageState extends State<ReportDetailPage> {
  int _v = 0;
  void _bump() => setState(() => _v++);

  @override
  Widget build(BuildContext context) => Loader<(Json, Json?, Json?)>(
        deps: [widget.id, _v],
        load: () async {
          final api = context.api;
          final r = await api.rpt.report(widget.id);
          final revId = r['currentRevisionId'] as String?;
          Json? rev, grade;
          if (revId != null) {
            rev = await api.rpt.revision(revId);
            try {
              grade = await api.rpt.grade(revId);
            } catch (_) {}
          }
          return (r, rev, grade);
        },
        builder: (context, d, _) {
          final (r, rev, grade) = d;
          final revId = rev?['id'] as String?;
          final status = '${rev?['status'] ?? r['status']}';
          final canWrite = context.hasRole(['PM', 'ENG']);
          final api = context.api.rpt;
          final t = context.l10n;
          return PageScaffold(title: '${r['title']}', actions: [
            StatusBadge(status, tone: revTone(status)),
            OutlinedButton.icon(onPressed: _bump, icon: const Icon(Icons.refresh), label: Text(t.rptRefresh)),
          ], children: [
            Section(
              title: t.rptRevisionTitle('${rev?['revNo'] ?? r['currentRev']}'),
              child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
                Steps(rptRevSteps, status == 'SIGNING' ? 'APPROVED' : status),
                const SizedBox(height: 8),
                Wrap(spacing: 8, runSpacing: 8, children: [
                  Kpi(t.rptType, lbl(rptReportTypeLabel, r['reportType'])),
                  Kpi(t.rptInspectionDate, '${r['inspectionDate']}'),
                  Kpi(t.rptComputedGrade, '${grade?['computedGrade'] ?? '—'}'),
                  Kpi(t.rptFinalGrade, '${grade?['finalGrade'] ?? '—'}'),
                  Kpi(t.rptScore, fmtNum(grade?['weightedScore'], 3)),
                  Kpi(t.rptPageCount, '${rev?['pageCount'] ?? '—'}'),
                ]),
                const SizedBox(height: 8),
                Wrap(spacing: 8, runSpacing: 8, children: [
                  if (canWrite && ['DRAFT', 'SNAPSHOT_FROZEN'].contains(status))
                    OutlinedButton(
                      onPressed: () => act(context, () => api.freeze(widget.id, RptApi.syntheticFreeze()),
                          ok: (x) => t.rptFrozen('${x['defectCount']}', '${x['blockingCount']}'), then: _bump),
                      child: Text(t.rptBtnFreeze),
                    ),
                  if (canWrite && revId != null && ['SNAPSHOT_FROZEN', 'COMPOSING'].contains(status))
                    OutlinedButton(
                      onPressed: () => act(context, () => api.compose(revId), ok: (x) => t.rptComposed('${x['computedGrade']}', fmtNum(x['weightedScore'])), then: _bump),
                      child: Text(t.rptBtnCompose),
                    ),
                  if (status == 'COMPOSING' && context.hasRole(['PM']) && grade != null && revId != null)
                    OutlinedButton(
                      onPressed: () async {
                        final f = await formDialog(context, t.rptDecideGradeDialog, [
                          FSpec('finalGrade', t.rptFinalGrade, kind: FKind.select, options: {for (final g in ['A', 'B', 'C', 'D', 'E']) g: g}, initial: '${grade['computedGrade']}'),
                          FSpec('reason', t.rptGradeReason, kind: FKind.multiline),
                        ], submit: t.rptConfirm);
                        if (f == null || !context.mounted) return;
                        await act(context, () async {
                          await api.revision(revId); // 최신 ETag 확보 → PUT If-Match 자동
                          return api.decideGrade(revId, {'finalGrade': f['finalGrade'], 'reason': f['reason'] ?? '', 'evidenceDefectIds': <String>[]});
                        }, ok: (x) => t.rptGradeDecided('${x['finalGrade']}'), then: _bump);
                      },
                      child: Text(t.rptBtnDecideGrade),
                    ),
                  if (canWrite && status == 'COMPOSING' && revId != null)
                    FilledButton(
                      onPressed: () => act(context, () async {
                        final x = await api.render(revId);
                        await api.reviewRequest(revId);
                        return x;
                      }, ok: (x) => t.rptRendered('${x['converter']}', '${x['pageCount']}'), then: _bump),
                      child: Text(t.rptBtnRender),
                    ),
                  if (context.hasRole(['PM', 'EXEC']) && ['IN_REVIEW', 'APPROVED'].contains(status) && revId != null)
                    FilledButton(
                      key: const ValueKey('publish'),
                      onPressed: status != 'APPROVED' ? null : () => act(context, () => api.publish(revId), ok: (x) => t.rptPublished('${x['revNo']}'), then: _bump),
                      child: Text(t.rptBtnPublish),
                    ),
                  if (context.hasRole(['PM', 'ADMIN']) && status == 'PUBLISHED' && revId != null)
                    OutlinedButton(
                      // 받는 사람 이름은 서버에 저장되는 합성 자료라 번역하지 않는다
                      onPressed: () => act(context, () => api.deliver(revId, '(합성) 발주처 담당자'), ok: (_) => t.rptDelivered, then: _bump),
                      child: Text(t.rptBtnDeliver),
                    ),
                  if (revId != null)
                    TextButton(onPressed: () => context.go('/reports/${widget.id}/revisions/$revId'), child: Text(t.rptRevisionDetailLink)),
                ]),
                if (status == 'IN_REVIEW') Banner2(t.rptPublishNeedsQar),
              ]),
            ),
            if (revId != null) QarPanel(reportId: widget.id, revisionId: revId, revStatus: status, onChanged: _bump),
            Section(
              title: t.rptRevisionHistory,
              child: DataTableView<Json>(rows: asList(r['revisions']), searchable: false, onTap: (x) => context.go('/reports/${widget.id}/revisions/${x['id']}'), columns: [
                Col('Rev', (x) => x['revNo'], numeric: true),
                Col(t.rptStatus, (x) => x['status'], cell: (x) => StatusBadge('${x['status']}', tone: revTone(x['status']))),
                jc(t.rptColPublished, 'publishedAt', fmt: fmtDateTime),
                jc(t.rptColDelivered, 'deliveredAt', fmt: fmtDateTime),
                jc('PDF sha256', 'pdfSha256', fmt: short),
              ]),
            ),
          ]);
        },
      );
}

/// QAR 품질 관문: 자체검토 → 제출 → AI 검토 → QA 검토 → 책임기술자 승인
class QarPanel extends StatelessWidget {
  const QarPanel({super.key, required this.reportId, required this.revisionId, required this.revStatus, required this.onChanged});
  final String reportId, revisionId, revStatus;
  final VoidCallback onChanged;

  static Future<int> answerMissing(QarApi q, Json c, String stage) async {
    final missing = ((stage == 'SELF' ? c['missingSelf'] : c['missingQa']) as List? ?? const []).map((e) => '$e').toSet();
    for (final it in asList(c['items']).where((i) => missing.contains('${i['itemNo']}'))) {
      await q.answer('${c['roundId']}', '${it['itemId']}', stage, 'PASS');
    }
    return missing.length;
  }

  @override
  Widget build(BuildContext context) {
    final q = context.api.qar;
    final t = context.l10n;
    return Loader<List<Json>>(
      deps: [revisionId, revStatus],
      load: () => q.byReport(reportId),
      builder: (context, reviews, reload) {
        final review = reviews.firstOrNull;
        void done() {
          reload();
          onChanged();
        }

        if (review == null) {
          return Section(
            title: t.rptQarTitle,
            // 좁은 화면 · 긴 번역문에서 넘치지 않게 Wrap(묶음 AB)
            child: Wrap(crossAxisAlignment: WrapCrossAlignment.center, runSpacing: 4, children: [
              Text(t.rptQarNone),
              if (context.hasRole(['PM', 'ENG']))
                FilledButton(onPressed: () => act(context, () => q.create(revisionId), ok: (_) => t.rptQarCreated, then: done), child: Text(t.rptQarStart)),
            ]),
          );
        }
        final st = '${review['status']}';
        final round = asJson(review['round']);
        final roundId = '${round['id']}';
        final qaAssignee = asList(round['assignments']).where((a) => a['step'] == 'QA_REVIEW').firstOrNull;
        return Section(
          title: t.rptQarRoundTitle('${review['currentRound']}'),
          actions: [StatusBadge(lbl(qarReviewSteps, st), tone: st == 'APPROVED' ? Tone.ok : (st == 'REJECTED' ? Tone.danger : Tone.info))],
          child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
            Steps(qarReviewSteps, st == 'REJECTED' ? 'QA_REVIEWING' : st),
            KvList({'AI': '${round['aiStatus'] ?? '—'} ${round['aiBadge'] ?? ''}', t.rptQaAssignee: empName(qaAssignee?['assigneeId']), t.rptRejectSummary: round['rejectSummary']}),
            const SizedBox(height: 8),
            Wrap(spacing: 8, runSpacing: 8, children: [
              if (round['id'] != null && context.hasRole(['QA', 'SYSADMIN', 'PM', 'ENG'])) OutlinedButton(key: const ValueKey('qar-ai-review'), onPressed: () => context.go('/qar/rounds/$roundId/ai-review'), child: Text(t.rptQarAiReviewButton)),
              if (st == 'SELF_CHECK' && context.hasRole(['PM', 'ENG'])) ...[
                OutlinedButton(onPressed: () => act(context, () => q.autocheck('${review['id']}'), ok: (r) => 'AUTO-CHECK ${r['ruleVersion']}: BLOCKING ${r['blocking']} · WARNING ${r['warning']}', then: done), child: const Text('AUTO-CHECK')),
                OutlinedButton(onPressed: () => act(context, () async => answerMissing(q, await q.checklist(roundId), 'SELF'), ok: (n) => t.rptSelfChecklistPassed('$n'), then: done), child: Text(t.rptBtnSelfChecklist)),
                FilledButton(onPressed: () => act(context, () async => q.submit(await q.review('${review['id']}')), ok: (r) => t.rptSubmitted('${r['status']}'), then: done), child: Text(t.rptBtnSubmit)),
              ],
              if ((st == 'SUBMITTED' || st == 'AI_REVIEWING') && context.hasRole(['QA']))
                OutlinedButton(onPressed: () => act(context, () => q.runAiJobs(), ok: (r) => t.rptAiJobsDone('${r['processed']}', '${r['skipped']}', '${r['timedOut']}'), then: done), child: Text(t.rptBtnRunAiJobs)),
              if (st == 'QA_REVIEWING' && context.hasRole(['QA'])) ...[
                OutlinedButton(onPressed: () => act(context, () async => answerMissing(q, await q.checklist(roundId), 'QA'), ok: (n) => t.rptQaChecklistPassed('$n'), then: done), child: Text(t.rptBtnQaChecklist)),
                FilledButton(onPressed: () => act(context, () async => q.decide(await q.review('${review['id']}'), roundId, 'PASS'), ok: (r) => t.rptQaPassed('${r['status']}'), then: done), child: Text(t.rptBtnQaPass)),
                OutlinedButton(
                  onPressed: () async {
                    final f = await formDialog(context, t.rptReject, [FSpec('summary', t.rptRejectSummary, required: true, kind: FKind.multiline)], submit: t.rptReject);
                    if (f == null || !context.mounted) return;
                    await act(context, () async => q.decide(await q.review('${review['id']}'), roundId, 'REJECT', rejectSummary: f['summary']), ok: (r) => t.rptRejected('${r['status']}'), then: done);
                  },
                  child: Text(t.rptReject),
                ),
              ],
              if (st == 'PENDING_APPROVAL' && context.hasRole(['PM']))
                FilledButton(onPressed: () => act(context, () async => q.approve(await q.review('${review['id']}')), ok: (r) => t.rptApproved('${r['status']}'), then: done), child: Text(t.rptBtnApprove)),
            ]),
            const SizedBox(height: 8),
            Loader<Json>(
              deps: [roundId, st],
              load: () => q.checklist(roundId),
              builder: (context, c, _) => ExpansionTile(
                title: Text(t.rptChecklistTitle('${c['template'] ?? ''}', '${((c['missingSelf'] as List?) ?? const []).length}', '${((c['missingQa'] as List?) ?? const []).length}')),
                children: [
                  DataTableView<Json>(rows: asList(c['items']), columns: [
                    jc('#', 'itemNo'),
                    jc(t.rptColCategory, 'category'),
                    jc(t.rptColQuestion, 'question'),
                    jc(t.rptColCriticality, 'criticality'),
                    Col(t.rptColSelf, (i) => asJson(i['self'])['answer'] ?? '—'),
                    Col('QA', (i) => asJson(i['qa'])['answer'] ?? '—'),
                  ]),
                ],
              ),
            ),
          ]),
        );
      },
    );
  }
}

class RevisionDetailPage extends StatelessWidget {
  const RevisionDetailPage({super.key, required this.reportId, required this.revId});
  final String reportId, revId;

  @override
  Widget build(BuildContext context) {
    final api = context.api.rpt;
    final t = context.l10n;
    return Loader<Json>(
      load: () => api.revision(revId),
      builder: (context, rev, reload) => PageScaffold(title: t.rptRevisionTitle('${rev['revNo']}'), actions: [
        StatusBadge('${rev['status']}', tone: revTone(rev['status'])),
        TextButton(onPressed: () => context.go('/reports/$reportId'), child: Text(t.rptBackToReport)),
      ], children: [
        Section(
          title: t.rptRevInfo,
          child: KvList({
            t.rptContentHash: short(rev['contentHash'], 16), 'PDF sha256': short(rev['pdfSha256'], 16), 'HWPX sha256': short(rev['hwpxSha256'], 16),
            t.rptPageCount: rev['pageCount'], t.rptColPublished: fmtDateTime(rev['publishedAt']), t.rptColDelivered: fmtDateTime(rev['deliveredAt']), t.rptSupersededBy: short(rev['supersededBy']),
            t.rptChangeNote: rev['changeNote'],
          }),
        ),
        ReportLanguagePanel(rev: rev, onChanged: reload),
        Loader<Json>(
          load: () => api.grade(revId),
          builder: (context, g, _) {
            final members = asList(g['members']);
            final floors = <String, Json>{for (final m in members) '${m['buildingCode']}/${m['floorCode']}': m};
            return Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
              Section(
                title: t.rptFileDownload,
                child: Wrap(spacing: 8, runSpacing: 8, children: [
                  OutlinedButton(onPressed: () => downloadFrom(context, context.api.client, api.hwpxPath(revId), 'report.hwpx'), child: Text(t.rptHwpxReport)),
                  for (final m in floors.values)
                    OutlinedButton(
                      onPressed: () => downloadFrom(context, context.api.client, api.dxfPath(revId, '${m['buildingCode']}', '${m['floorCode']}'), '${m['buildingCode']}-${m['floorCode']}.dxf'),
                      child: Text(t.rptDxfFloor('${m['buildingCode']}', '${m['floorCode']}')),
                    ),
                ]),
              ),
              Section(
                title: t.rptGradeTreeTitle('${g['computedGrade']}', '${g['finalGrade'] ?? '—'}'),
                child: DataTableView<Json>(rows: members, columns: [
                  jc(t.rptColBuilding, 'buildingCode'),
                  jc(t.rptColFloor, 'floorCode'),
                  jc(t.rptColMember, 'memberType'),
                  jc(t.rptColCount, 'count', numeric: true),
                  jc(t.rptColGrade, 'rating'),
                  jc(t.rptScore, 'score', fmt: (v) => fmtNum(v, 3), numeric: true),
                  jc(t.rptColWeight, 'weight', fmt: (v) => fmtNum(v, 3), numeric: true),
                  Col(t.rptColEvidence, (m) => asList(m['evidence']).map((e) => '${lbl(rptIndicatorLabel, e['indicator'])} ${e['value']}${e['unit']}→${e['rating']}').join(' · ')),
                ]),
              ),
            ]);
          },
        ),
        Loader<List<Json>>(
          load: () => api.sections(revId),
          builder: (context, secs, _) => Section(
            title: t.rptBodyTitle,
            child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
              for (final s in secs)
                ExpansionTile(
                  title: Text('${s['orderNo']}. ${s['title']}'),
                  subtitle: Text('${s['sectionKey']} · ${s['source']} · v${s['version']}'),
                  children: [
                    for (final b in asList(s['blocks']))
                      ListTile(
                        dense: true,
                        leading: Text('${b['kind']}'),
                        title: Text(b['text'] == null
                            ? (asJson(b['data'])['rows'] is List ? t.rptTableRows('${(asJson(b['data'])['rows'] as List).length}') : t.rptData)
                            : '${b['text']}'),
                        trailing: Text('${b['source']}${b['locked'] == true ? ' ${t.rptLocked}' : ''}'),
                      ),
                  ],
                ),
            ]),
          ),
        ),
      ]),
    );
  }
}
