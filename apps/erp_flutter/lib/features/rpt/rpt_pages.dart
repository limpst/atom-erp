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
    final f = await formDialog(context, '새 보고서 (rpt:report:create)', [
      const FSpec('title', '제목', initial: '(합성) 정밀안전점검 보고서', required: true),
      FSpec('reportType', '보고서 유형', kind: FKind.select, options: rptReportTypeLabel, initial: 'RT_PRC'),
      FSpec('inspectionDate', '점검일', kind: FKind.date, initial: todayIso(), required: true),
      const FSpec('locale', '보고서 언어', kind: FKind.select, options: rptLocaleLabel, initial: 'ko'),
    ], submit: '생성');
    if (f == null || !mounted) return;
    final r = await act(context, () => context.api.rpt.create({'projectId': _pid, 'facilityId': newIdempotencyKey(), ...f}),
        ok: (r) => '보고서 생성 — Rev.${r['currentRev']}', then: () => setState(() => _v++));
    if (r != null && mounted) context.go('/reports/${r['id']}');
  }

  @override
  Widget build(BuildContext context) => PageScaffold(title: '보고서 · QAR 검토', actions: [
        ProjectPicker(value: _pid, onChanged: (v) => setState(() => _pid = v)),
        if (_pid != null && context.hasRole(['PM', 'ENG']))
          FilledButton.icon(onPressed: _create, icon: const Icon(Icons.add), label: const Text('새 보고서')),
      ], children: [
        if (_pid != null)
          Loader<List<Json>>(
            deps: [_pid, _v],
            load: () => context.api.rpt.reports(_pid!),
            builder: (context, rows, _) => Section(
              title: '보고서 목록',
              child: DataTableView<Json>(rows: rows, onTap: (r) => context.go('/reports/${r['id']}'), columns: [
                jc('제목', 'title'),
                jc('유형', 'reportType', fmt: (v) => lbl(rptReportTypeLabel, v)),
                jc('점검일', 'inspectionDate'),
                Col('상태', (r) => r['status'], cell: (r) => StatusBadge('${r['status']}', tone: revTone(r['status']))),
                jc('Rev', 'currentRev', numeric: true),
                Col('템플릿', (r) => asJson(r['templateVersion'])['semver']),
              ]),
            ),
          ),
      ]);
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
          return PageScaffold(title: '${r['title']}', actions: [
            StatusBadge(status, tone: revTone(status)),
            OutlinedButton.icon(onPressed: _bump, icon: const Icon(Icons.refresh), label: const Text('새로 고침')),
          ], children: [
            Section(
              title: '리비전 Rev.${rev?['revNo'] ?? r['currentRev']}',
              child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
                Steps(rptRevSteps, status == 'SIGNING' ? 'APPROVED' : status),
                const SizedBox(height: 8),
                Wrap(spacing: 8, runSpacing: 8, children: [
                  Kpi('유형', lbl(rptReportTypeLabel, r['reportType'])),
                  Kpi('점검일', '${r['inspectionDate']}'),
                  Kpi('산정 등급', '${grade?['computedGrade'] ?? '—'}'),
                  Kpi('최종 등급', '${grade?['finalGrade'] ?? '—'}'),
                  Kpi('점수', fmtNum(grade?['weightedScore'], 3)),
                  Kpi('쪽수', '${rev?['pageCount'] ?? '—'}'),
                ]),
                const SizedBox(height: 8),
                Wrap(spacing: 8, runSpacing: 8, children: [
                  if (canWrite && ['DRAFT', 'SNAPSHOT_FROZEN'].contains(status))
                    OutlinedButton(
                      onPressed: () => act(context, () => api.freeze(widget.id, RptApi.syntheticFreeze()),
                          ok: (x) => '스냅샷 동결 — 결함 ${x['defectCount']} · BLOCKING ${x['blockingCount']}', then: _bump),
                      child: const Text('① 스냅샷 동결(합성 결함)'),
                    ),
                  if (canWrite && revId != null && ['SNAPSHOT_FROZEN', 'COMPOSING'].contains(status))
                    OutlinedButton(
                      onPressed: () => act(context, () => api.compose(revId), ok: (x) => '작성(compose) — 산정 등급 ${x['computedGrade']} (점수 ${fmtNum(x['weightedScore'])})', then: _bump),
                      child: const Text('② 작성(compose) · 등급 산정'),
                    ),
                  if (status == 'COMPOSING' && context.hasRole(['PM']) && grade != null && revId != null)
                    OutlinedButton(
                      onPressed: () async {
                        final f = await formDialog(context, '최종 등급 확정 (PUT If-Match)', [
                          FSpec('finalGrade', '최종 등급', kind: FKind.select, options: {for (final g in ['A', 'B', 'C', 'D', 'E']) g: g}, initial: '${grade['computedGrade']}'),
                          const FSpec('reason', '사유(산정 등급과 다르면 100자 이상)', kind: FKind.multiline),
                        ], submit: '확정');
                        if (f == null || !context.mounted) return;
                        await act(context, () async {
                          await api.revision(revId); // 최신 ETag 확보 → PUT If-Match 자동
                          return api.decideGrade(revId, {'finalGrade': f['finalGrade'], 'reason': f['reason'] ?? '', 'evidenceDefectIds': <String>[]});
                        }, ok: (x) => '최종 등급 ${x['finalGrade']} 확정', then: _bump);
                      },
                      child: const Text('③ 최종 등급 확정'),
                    ),
                  if (canWrite && status == 'COMPOSING' && revId != null)
                    FilledButton(
                      onPressed: () => act(context, () async {
                        final x = await api.render(revId);
                        await api.reviewRequest(revId);
                        return x;
                      }, ok: (x) => '렌더(${x['converter']}, ${x['pageCount']}쪽) → 검토 요청(IN_REVIEW)', then: _bump),
                      child: const Text('④ 렌더 · 검토 요청'),
                    ),
                  if (context.hasRole(['PM', 'EXEC']) && ['IN_REVIEW', 'APPROVED'].contains(status) && revId != null)
                    FilledButton(
                      key: const ValueKey('publish'),
                      onPressed: status != 'APPROVED' ? null : () => act(context, () => api.publish(revId), ok: (x) => '발행 완료 — Rev.${x['revNo']} PUBLISHED', then: _bump),
                      child: const Text('발행 (publish)'),
                    ),
                  if (context.hasRole(['PM', 'ADMIN']) && status == 'PUBLISHED' && revId != null)
                    OutlinedButton(
                      onPressed: () => act(context, () => api.deliver(revId, '(합성) 발주처 담당자'), ok: (_) => '납품 확인 기록', then: _bump),
                      child: const Text('납품 확인'),
                    ),
                  if (revId != null)
                    TextButton(onPressed: () => context.go('/reports/${widget.id}/revisions/$revId'), child: const Text('리비전 상세 · 파일 →')),
                ]),
                if (status == 'IN_REVIEW') const Banner2('발행은 QAR 최종 승인(qar.review.approved) 이후에만 가능합니다.'),
              ]),
            ),
            if (revId != null) QarPanel(reportId: widget.id, revisionId: revId, revStatus: status, onChanged: _bump),
            Section(
              title: '리비전 이력',
              child: DataTableView<Json>(rows: asList(r['revisions']), searchable: false, onTap: (x) => context.go('/reports/${widget.id}/revisions/${x['id']}'), columns: [
                Col('Rev', (x) => x['revNo'], numeric: true),
                Col('상태', (x) => x['status'], cell: (x) => StatusBadge('${x['status']}', tone: revTone(x['status']))),
                jc('발행', 'publishedAt', fmt: fmtDateTime),
                jc('납품', 'deliveredAt', fmt: fmtDateTime),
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
            title: 'QAR 검토',
            child: Row(children: [
              const Text('아직 검토가 없습니다. '),
              if (context.hasRole(['PM', 'ENG']))
                FilledButton(onPressed: () => act(context, () => q.create(revisionId), ok: (_) => 'QAR 검토 생성 — 자체검토(SELF_CHECK)', then: done), child: const Text('QAR 검토 시작')),
            ]),
          );
        }
        final st = '${review['status']}';
        final round = asJson(review['round']);
        final roundId = '${round['id']}';
        final qaAssignee = asList(round['assignments']).where((a) => a['step'] == 'QA_REVIEW').firstOrNull;
        return Section(
          title: 'QAR 검토 — 라운드 ${review['currentRound']}',
          actions: [StatusBadge(lbl(qarReviewSteps, st), tone: st == 'APPROVED' ? Tone.ok : (st == 'REJECTED' ? Tone.danger : Tone.info))],
          child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
            Steps(qarReviewSteps, st == 'REJECTED' ? 'QA_REVIEWING' : st),
            KvList({'AI': '${round['aiStatus'] ?? '—'} ${round['aiBadge'] ?? ''}', 'QA 담당': empName(qaAssignee?['assigneeId']), '반려 요약': round['rejectSummary']}),
            const SizedBox(height: 8),
            Wrap(spacing: 8, runSpacing: 8, children: [
              if (round['id'] != null && context.hasRole(['QA', 'SYSADMIN', 'PM', 'ENG'])) OutlinedButton(key: const ValueKey('qar-ai-review'), onPressed: () => context.go('/qar/rounds/$roundId/ai-review'), child: Text(context.l10n.rptQarAiReviewButton)),
              if (st == 'SELF_CHECK' && context.hasRole(['PM', 'ENG'])) ...[
                OutlinedButton(onPressed: () => act(context, () => q.autocheck('${review['id']}'), ok: (r) => 'AUTO-CHECK ${r['ruleVersion']}: BLOCKING ${r['blocking']} · WARNING ${r['warning']}', then: done), child: const Text('AUTO-CHECK')),
                OutlinedButton(onPressed: () => act(context, () async => answerMissing(q, await q.checklist(roundId), 'SELF'), ok: (n) => '자체검토 체크리스트 $n개 PASS', then: done), child: const Text('자체검토 체크리스트 PASS')),
                FilledButton(onPressed: () => act(context, () async => q.submit(await q.review('${review['id']}')), ok: (r) => '제출 → ${r['status']}', then: done), child: const Text('제출')),
              ],
              if ((st == 'SUBMITTED' || st == 'AI_REVIEWING') && context.hasRole(['QA']))
                OutlinedButton(onPressed: () => act(context, () => q.runAiJobs(), ok: (r) => 'AI 작업 처리 ${r['processed']} (skip ${r['skipped']}, timeout ${r['timedOut']})', then: done), child: const Text('AI 작업 실행 (ai-jobs:run)')),
              if (st == 'QA_REVIEWING' && context.hasRole(['QA'])) ...[
                OutlinedButton(onPressed: () => act(context, () async => answerMissing(q, await q.checklist(roundId), 'QA'), ok: (n) => 'QA 체크리스트 $n개 PASS', then: done), child: const Text('QA 체크리스트 PASS')),
                FilledButton(onPressed: () => act(context, () async => q.decide(await q.review('${review['id']}'), roundId, 'PASS'), ok: (r) => 'QA 통과 → ${r['status']}', then: done), child: const Text('QA 통과')),
                OutlinedButton(
                  onPressed: () async {
                    final f = await formDialog(context, '반려', [const FSpec('summary', '반려 요약', required: true, kind: FKind.multiline)], submit: '반려');
                    if (f == null || !context.mounted) return;
                    await act(context, () async => q.decide(await q.review('${review['id']}'), roundId, 'REJECT', rejectSummary: f['summary']), ok: (r) => '반려 → ${r['status']}', then: done);
                  },
                  child: const Text('반려'),
                ),
              ],
              if (st == 'PENDING_APPROVAL' && context.hasRole(['PM']))
                FilledButton(onPressed: () => act(context, () async => q.approve(await q.review('${review['id']}')), ok: (r) => '최종 승인 → ${r['status']} (qar.review.approved → RPT)', then: done), child: const Text('최종 승인')),
            ]),
            const SizedBox(height: 8),
            Loader<Json>(
              deps: [roundId, st],
              load: () => q.checklist(roundId),
              builder: (context, c, _) => ExpansionTile(
                title: Text('체크리스트 ${c['template'] ?? ''} — 자체 미답 ${((c['missingSelf'] as List?) ?? const []).length} · QA 미답 ${((c['missingQa'] as List?) ?? const []).length}'),
                children: [
                  DataTableView<Json>(rows: asList(c['items']), columns: [
                    jc('#', 'itemNo'),
                    jc('분류', 'category'),
                    jc('질문', 'question'),
                    jc('중요도', 'criticality'),
                    Col('자체', (i) => asJson(i['self'])['answer'] ?? '—'),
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
    return Loader<Json>(
      load: () => api.revision(revId),
      builder: (context, rev, reload) => PageScaffold(title: '리비전 Rev.${rev['revNo']}', actions: [
        StatusBadge('${rev['status']}', tone: revTone(rev['status'])),
        TextButton(onPressed: () => context.go('/reports/$reportId'), child: const Text('← 보고서')),
      ], children: [
        Section(
          title: '리비전 정보',
          child: KvList({
            '내용 해시': short(rev['contentHash'], 16), 'PDF sha256': short(rev['pdfSha256'], 16), 'HWPX sha256': short(rev['hwpxSha256'], 16),
            '쪽수': rev['pageCount'], '발행': fmtDateTime(rev['publishedAt']), '납품': fmtDateTime(rev['deliveredAt']), '대체': short(rev['supersededBy']),
            '변경 메모': rev['changeNote'],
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
                title: '파일 다운로드',
                child: Wrap(spacing: 8, runSpacing: 8, children: [
                  OutlinedButton(onPressed: () => downloadFrom(context, context.api.client, api.hwpxPath(revId), 'report.hwpx'), child: const Text('HWPX 보고서')),
                  for (final m in floors.values)
                    OutlinedButton(
                      onPressed: () => downloadFrom(context, context.api.client, api.dxfPath(revId, '${m['buildingCode']}', '${m['floorCode']}'), '${m['buildingCode']}-${m['floorCode']}.dxf'),
                      child: Text('DXF 망도 ${m['buildingCode']} ${m['floorCode']}'),
                    ),
                ]),
              ),
              Section(
                title: '등급 트리 (동 → 층 → 부재 · 근거) — 산정 ${g['computedGrade']} · 최종 ${g['finalGrade'] ?? '—'}',
                child: DataTableView<Json>(rows: members, columns: [
                  jc('동', 'buildingCode'),
                  jc('층', 'floorCode'),
                  jc('부재', 'memberType'),
                  jc('개수', 'count', numeric: true),
                  jc('등급', 'rating'),
                  jc('점수', 'score', fmt: (v) => fmtNum(v, 3), numeric: true),
                  jc('가중치', 'weight', fmt: (v) => fmtNum(v, 3), numeric: true),
                  Col('근거', (m) => asList(m['evidence']).map((e) => '${lbl(rptIndicatorLabel, e['indicator'])} ${e['value']}${e['unit']}→${e['rating']}').join(' · ')),
                ]),
              ),
            ]);
          },
        ),
        Loader<List<Json>>(
          load: () => api.sections(revId),
          builder: (context, secs, _) => Section(
            title: '본문 (블록 읽기 보기)',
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
                            ? (asJson(b['data'])['rows'] is List ? '표 ${(asJson(b['data'])['rows'] as List).length}행' : '(데이터)')
                            : '${b['text']}'),
                        trailing: Text('${b['source']}${b['locked'] == true ? ' (잠김)' : ''}'),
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
