import 'package:material_ui/material_ui.dart';

import '../../api/http_client.dart';
import '../../api/labels.dart';
import '../../l10n/l10n.dart';
import '../../widgets/common.dart';
import '../../widgets/data_table_view.dart';
import '../../widgets/loader.dart';
import '../../widgets/pickers.dart';

/// 보고서 AI 검토 결과 화면(서버 V0063 · /api/v1/qar/rounds/{roundId}/ai-review).
/// 지적 목록(물량표 · 본문 수치 불일치, 등급 근거 누락 …) · 근거 블록 인용 강조 · 심각도 · 수락/기각 · 조치 메모 · 다시 검토 요청.
/// 서버 API 묶음(module_apis.dart)은 공유 파일이라 이 화면 전용 client 를 여기에 둔다.
class QarAiReviewApi {
  QarAiReviewApi(this.c);
  final ApiClient c;
  Future<Json> board(String roundId) => c.obj('/qar/rounds/$roundId/ai-review');
  Future<Json> decide(String findingId, Json body) async => asJson(await c.post('/qar/ai-findings/$findingId/decision', body));
  Future<Json> addNote(String findingId, String body) async => asJson(await c.post('/qar/ai-findings/$findingId/notes', {'body': body}));
  Future<Json> rerun(String roundId, String reason) async => asJson(await c.post('/qar/rounds/$roundId/ai-rerun', {'reason': reason}));
  Future<Json> runJobs() async => asJson(await c.post('/qar/ai-jobs:run'));
  Future<Json> autocheck(String roundId) => c.obj('/qar/rounds/$roundId/autocheck-results');
  Future<List<Json>> inbox() => c.list('/qar/inbox/assignments');
  Future<Json> review(String reviewId) => c.obj('/qar/reviews/$reviewId');
}

extension QarAiReviewApiCtx on BuildContext {
  QarAiReviewApi get qarAi => QarAiReviewApi(api.client);
}

// 코드 라벨 표 — 현재 화면 언어(AppLocale.strings). 키 순서 · ko 값은 예전 const 표와 같다(묶음 AB 에서 getter 로).
Map<String, String> get qarAiCategoryLabel {
  final t = AppLocale.strings;
  return {
    'NUM_MISMATCH': t.qarCatNumMismatch,
    'MISSING_EVIDENCE': t.qarCatMissingEvidence,
    'LOGIC_GAP': t.qarCatLogicGap,
    'RISKY_PHRASE': t.qarCatRiskyPhrase,
    'MISSING_SECTION': t.qarCatMissingSection,
  };
}

Map<String, String> get qarSeverityLabel {
  final t = AppLocale.strings;
  return {'CRITICAL': t.qarSevCritical, 'MAJOR': t.qarSevMajor, 'MINOR': t.qarSevMinor, 'INFO': t.qarSevInfo};
}

Map<String, String> get qarAiStatusLabel {
  final t = AppLocale.strings;
  return {'OPEN': t.qarStOpen, 'ADOPTED': t.qarStAdopted, 'DISMISSED': t.qarStDismissed};
}

Map<String, String> get qarDismissReasonLabel {
  final t = AppLocale.strings;
  return {'FALSE_POSITIVE': t.qarDisFalsePositive, 'NOT_IMPORTANT': t.qarDisNotImportant, 'ALREADY_FIXED': t.qarDisAlreadyFixed};
}

Map<String, String> get qarAiJobStatusLabel {
  final t = AppLocale.strings;
  return {'QUEUED': t.qarJobQueued, 'RUNNING': t.qarJobRunning, 'DONE': t.qarJobDone, 'TIMEOUT': t.qarJobTimeout, 'FAILED': t.qarJobFailed};
}

Map<String, String> get qarGuardReasonLabel {
  final t = AppLocale.strings;
  return {
    'NO_CITATION': t.qarGuardNoCitation,
    'NO_REPORT_CITATION': t.qarGuardNoReportCitation,
    'UNKNOWN_BLOCK': t.qarGuardUnknownBlock,
    'UNKNOWN_ANCHOR': t.qarGuardUnknownAnchor,
    'QUOTE_NOT_FOUND': t.qarGuardQuoteNotFound,
    'DATA_MISMATCH': t.qarGuardDataMismatch,
    'INSUFFICIENT_EVIDENCE': t.qarGuardInsufficientEvidence,
    'INVALID_CATEGORY': t.qarGuardInvalidCategory,
    'UNKNOWN_CITATION_KIND': t.qarGuardUnknownCitationKind,
  };
}

Tone qarSeverityTone(Object? s) => switch ('$s') {
      'CRITICAL' => Tone.danger,
      'MAJOR' => Tone.warn,
      'MINOR' => Tone.info,
      _ => Tone.none,
    };

Tone qarAiStatusTone(Object? s) => switch ('$s') {
      'ADOPTED' => Tone.ok,
      'DISMISSED' => Tone.none,
      _ => Tone.warn,
    };

/// 인용 강조에 보일 원문 범위 — 일치 위치 앞뒤 [around] 글자(넘치면 … 표시). 일치 위치가 없으면 null
({String before, String hit, String after})? citationWindow(String? text, Object? start, Object? end, {int around = 120}) {
  final s = start is num ? start.toInt() : int.tryParse('$start');
  final e = end is num ? end.toInt() : int.tryParse('$end');
  if (text == null || s == null || e == null || s < 0 || e > text.length || s >= e) return null;
  final from = (s - around).clamp(0, text.length);
  final to = (e + around).clamp(0, text.length);
  return (
    before: '${from > 0 ? '…' : ''}${text.substring(from, s)}',
    hit: text.substring(s, e),
    after: '${text.substring(e, to)}${to < text.length ? '…' : ''}',
  );
}

/// 보고서 인용 1개: 섹션 · 블록 원문에서 인용 부분을 강조
class CitationHighlight extends StatelessWidget {
  const CitationHighlight(this.c, {super.key});
  final Json c;
  @override
  Widget build(BuildContext context) {
    final t = Theme.of(context);
    final l = context.l10n;
    final hl = TextStyle(backgroundColor: toneColor(context, Tone.warn).withValues(alpha: 0.25), fontWeight: FontWeight.bold);
    final w = citationWindow(c['blockText'] as String?, c['matchStart'], c['matchEnd']);
    final where = l.qarCiteWhere('${c['sectionTitle'] ?? c['sectionKey'] ?? l.qarUnknownSection}', short(c['blockId']));
    return Container(
      margin: const EdgeInsets.only(top: 6),
      padding: const EdgeInsets.all(8),
      decoration: BoxDecoration(border: Border(left: BorderSide(color: toneColor(context, Tone.warn), width: 3))),
      child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
        Text(l.qarReportCitation(where), style: t.textTheme.labelSmall),
        const SizedBox(height: 2),
        if (w != null)
          Text.rich(
            key: const ValueKey('cite-hl'),
            TextSpan(style: t.textTheme.bodyMedium, children: [
              TextSpan(text: w.before),
              TextSpan(text: w.hit, style: hl),
              TextSpan(text: w.after),
            ]),
          )
        else ...[
          Text.rich(key: const ValueKey('cite-hl'), TextSpan(text: '${c['quote'] ?? ''}', style: hl)),
          Text(l.qarQuoteNotFound, style: t.textTheme.bodySmall),
        ],
      ]),
    );
  }
}

/// 데이터 인용 1개: 근거 데이터 경로 · AI 주장값 · 실제값
class DataCitationRow extends StatelessWidget {
  const DataCitationRow(this.c, {super.key});
  final Json c;
  @override
  Widget build(BuildContext context) {
    final ok = c['matches'] == true;
    final l = context.l10n;
    return Padding(
      padding: const EdgeInsets.only(top: 6),
      child: Wrap(spacing: 8, crossAxisAlignment: WrapCrossAlignment.center, children: [
        Text(l.qarEvidenceData('${c['ref'] ?? '—'}'), style: Theme.of(context).textTheme.labelMedium),
        Text(l.qarClaimedActual('${c['claimed'] ?? '—'}', '${c['actual'] ?? '—'}')),
        StatusBadge(ok ? l.qarValueMatch : l.qarValueDiffer, tone: ok ? Tone.ok : Tone.danger),
      ]),
    );
  }
}

/// AI 지적 1건 카드
class AiFindingCard extends StatelessWidget {
  const AiFindingCard({super.key, required this.f, required this.canDecide, required this.canNote, required this.onChanged});
  final Json f;
  final bool canDecide, canNote;
  final VoidCallback onChanged;

  Future<void> _adopt(BuildContext context) async {
    final t = context.l10n;
    final r = await formDialog(context, t.qarAdoptDialog, [
      FSpec('severity', t.qarSeverity, kind: FKind.select, options: qarSeverityLabel, initial: '${f['severitySuggested']}'),
    ], submit: t.qarAdopt);
    if (r == null || !context.mounted) return;
    await act(context, () => context.qarAi.decide('${f['id']}', {'decision': 'ADOPTED', 'severity': r['severity']}),
        ok: (x) => t.qarAdopted(short(x['adoptedCommentId'])), then: onChanged);
  }

  Future<void> _dismiss(BuildContext context) async {
    final t = context.l10n;
    final r = await formDialog(context, t.qarDismissDialog, [
      FSpec('reason', t.qarDismissReason, kind: FKind.select, options: qarDismissReasonLabel),
    ], submit: t.qarDismiss);
    if (r == null || !context.mounted) return;
    await act(context, () => context.qarAi.decide('${f['id']}', {'decision': 'DISMISSED', 'reason': r['reason']}), ok: (_) => t.qarDismissedToast, then: onChanged);
  }

  Future<void> _note(BuildContext context) async {
    final t = context.l10n;
    final r = await formDialog(context, t.qarNote, [FSpec('body', t.qarNoteHint, kind: FKind.multiline, required: true)], submit: t.commonSave);
    if (r == null || !context.mounted) return;
    await act(context, () => context.qarAi.addNote('${f['id']}', '${r['body']}'), ok: (_) => t.qarNoteSaved, then: onChanged);
  }

  @override
  Widget build(BuildContext context) {
    final status = '${f['status'] ?? 'OPEN'}';
    final t = context.l10n;
    final cites = asList(f['citations']);
    final notes = asList(f['notes']);
    return Card(
      key: ValueKey('finding-${f['id']}'),
      child: Padding(
        padding: const EdgeInsets.all(12),
        child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
          Wrap(spacing: 6, runSpacing: 4, crossAxisAlignment: WrapCrossAlignment.center, children: [
            StatusBadge(lbl(qarSeverityLabel, f['severitySuggested']), tone: qarSeverityTone(f['severitySuggested'])),
            StatusBadge(lbl(qarAiCategoryLabel, f['category'])),
            StatusBadge(lbl(qarAiStatusLabel, status), tone: qarAiStatusTone(status)),
            if (f['dismissReason'] != null) Text(t.qarReasonLine(lbl(qarDismissReasonLabel, f['dismissReason']))),
            Text(t.qarModel('${f['model'] ?? '—'}'), style: Theme.of(context).textTheme.bodySmall),
          ]),
          const SizedBox(height: 6),
          Text('${f['statement']}', style: Theme.of(context).textTheme.bodyLarge),
          for (final c in cites)
            if ('${c['kind']}'.toLowerCase() == 'report') CitationHighlight(c) else DataCitationRow(c),
          if (notes.isNotEmpty) ...[
            const SizedBox(height: 8),
            Text(t.qarNotesCount('${notes.length}'), style: Theme.of(context).textTheme.labelMedium),
            for (final n in notes) Text('· ${fmtDateTime(n['createdAt'])} ${n['body']}'),
          ],
          const SizedBox(height: 6),
          Wrap(spacing: 8, children: [
            if (canDecide && status == 'OPEN') ...[
              FilledButton(key: ValueKey('adopt-${f['id']}'), onPressed: () => _adopt(context), child: Text(t.qarAdopt)),
              OutlinedButton(key: ValueKey('dismiss-${f['id']}'), onPressed: () => _dismiss(context), child: Text(t.qarDismiss)),
            ],
            if (canNote) TextButton(key: ValueKey('note-${f['id']}'), onPressed: () => _note(context), child: Text(t.qarNote)),
          ]),
        ]),
      ),
    );
  }
}

/// /qar/rounds/:roundId/ai-review
class AiReviewPage extends StatefulWidget {
  const AiReviewPage({super.key, required this.roundId});
  final String roundId;
  @override
  State<AiReviewPage> createState() => _AiReviewPageState();
}

class _AiReviewPageState extends State<AiReviewPage> {
  int _v = 0;
  final Set<String> _sev = {};
  String? _status;
  void _bump() => setState(() => _v++);

  Future<void> _rerun() async {
    final t = context.l10n;
    final r = await formDialog(context, t.qarRerunDialog, [FSpec('reason', t.qarRerunReason, kind: FKind.multiline, required: true)],
        submit: t.qarRequest, note: t.qarRerunNote);
    if (r == null || !mounted) return;
    await act(context, () => context.qarAi.rerun(widget.roundId, '${r['reason']}'), ok: (j) => t.qarRerunQueued(short(j['id'])), then: _bump);
  }

  List<Json> _filter(List<Json> all) => all
      .where((f) => _sev.isEmpty || _sev.contains('${f['severitySuggested']}'))
      .where((f) => _status == null || '${f['status']}' == _status)
      .toList();

  Widget _findings(BuildContext context, Json b) {
    final all = asList(b['findings']);
    final shown = _filter(all);
    final isQa = context.hasRole(['QA']);
    final t = context.l10n;
    final sevLabels = qarSeverityLabel;
    return Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
      Wrap(spacing: 6, runSpacing: 6, crossAxisAlignment: WrapCrossAlignment.center, children: [
        for (final s in sevLabels.keys)
          FilterChip(
            key: ValueKey('sev-$s'),
            label: Text('${sevLabels[s]} ${(asJson(asJson(b['summary'])['bySeverity'])[s]) ?? 0}'),
            selected: _sev.contains(s),
            onSelected: (on) => setState(() => on ? _sev.add(s) : _sev.remove(s)),
          ),
        // 긴 번역(en "Adopted (comment created)")이 360 px 에서 넘치지 않게 폭을 정하고 말줄임(묶음 AB)
        SizedBox(
          width: 220,
          child: DropdownButton<String?>(
            key: const ValueKey('status-filter'),
            value: _status,
            isExpanded: true,
            hint: Text(t.qarAllDecisions, overflow: TextOverflow.ellipsis),
            items: [
              DropdownMenuItem<String?>(value: null, child: Text(t.qarAllDecisions, overflow: TextOverflow.ellipsis)),
              for (final e in qarAiStatusLabel.entries) DropdownMenuItem<String?>(value: e.key, child: Text(e.value, overflow: TextOverflow.ellipsis)),
            ],
            onChanged: (v) => setState(() => _status = v),
          ),
        ),
      ]),
      const SizedBox(height: 8),
      if (all.isEmpty) Banner2(t.qarNoFindings),
      if (all.isNotEmpty && shown.isEmpty) Banner2(t.qarNoFilterMatch),
      for (final f in shown) AiFindingCard(f: f, canDecide: b['canDecide'] == true, canNote: isQa, onChanged: _bump),
    ]);
  }

  Widget _autocheck(BuildContext context) => Loader<Json>(
        deps: [_v],
        load: () => context.qarAi.autocheck(widget.roundId),
        builder: (context, r, _) {
          final t = context.l10n;
          return Section(
            title: 'AUTO-CHECK ${r['ruleVersion'] ?? ''} — BLOCKING ${r['blocking']} · WARNING ${r['warning']} · INFO ${r['info']}',
            child: DataTableView<Json>(rows: asList(r['results']), columns: [
              jc(t.qarColRule, 'ruleId'),
              Col(t.qarSeverity, (x) => x['severity'], cell: (x) => StatusBadge('${x['severity']}', tone: x['severity'] == 'BLOCKING' ? Tone.danger : (x['severity'] == 'WARNING' ? Tone.warn : Tone.none))),
              jc(t.qarColMessage, 'message'),
              jc(t.qarColExpected, 'expected'),
              jc(t.qarColActual, 'actual'),
              jc(t.qarColWaiver, 'waiver'),
            ]),
          );
        },
      );

  Widget _jobs(BuildContext context, Json b) {
    final t = context.l10n;
    return Section(
      title: t.qarJobsTitle,
      child: DataTableView<Json>(searchable: false, rows: asList(b['jobs']), empty: t.qarNoJobs, columns: [
        jc(t.qarColRequestedAt, 'createdAt', fmt: fmtDateTime),
        jc(t.qarColMode, 'requestedBy', fmt: (v) => v == 'AUTO' ? t.qarModeAuto : t.qarModeManual),
        Col(t.qarColStatus, (j) => j['status'], cell: (j) => StatusBadge(lbl(qarAiJobStatusLabel, j['status']), tone: j['status'] == 'DONE' ? Tone.ok : (j['status'] == 'FAILED' || j['status'] == 'TIMEOUT' ? Tone.danger : Tone.info))),
        jc(t.qarColFindingCount, 'findingCount', numeric: true),
        jc(t.qarColRerunReason, 'rerunReason'),
        jc(t.qarColFinished, 'finishedAt', fmt: fmtDateTime),
        jc(t.qarColError, 'error'),
      ]),
    );
  }

  @override
  Widget build(BuildContext context) => Loader<Json>(
        deps: [widget.roundId, _v],
        load: () => context.qarAi.board(widget.roundId),
        builder: (context, b, _) {
          final s = asJson(b['summary']);
          final hidden = asJson(s['hiddenByGuard']);
          final hiddenTotal = hidden.values.fold<int>(0, (a, x) => a + ((x as num?)?.toInt() ?? 0));
          final isQa = context.hasRole(['QA']);
          final t = context.l10n;
          return PageScaffold(title: t.qarBoardTitle('${b['roundNo']}'), actions: [
            StatusBadge('${b['reviewStatus']}', tone: Tone.info),
            if (isQa && b['canRerun'] == true)
              OutlinedButton(key: const ValueKey('ai-rerun'), onPressed: _rerun, child: Text(t.qarBtnRerun)),
            if (context.hasRole(['QA', 'SYSADMIN']) && b['activeJob'] == true)
              FilledButton(
                key: const ValueKey('ai-run-jobs'),
                onPressed: () => act(context, () => context.qarAi.runJobs(), ok: (r) => t.qarJobsProcessed('${r['processed']}', '${r['skipped']}'), then: _bump),
                child: Text(t.qarBtnRunJobs),
              ),
          ], children: [
            if (b['aiStatus'] == 'SKIPPED') Banner2(t.qarAiSkipped('${b['aiSkipReason'] ?? ''}'), tone: Tone.warn),
            if (b['activeJob'] == true) Banner2(t.qarJobActive),
            if (b['currentRound'] != true) Banner2(t.qarPastRound, tone: Tone.warn),
            Wrap(spacing: 8, runSpacing: 8, children: [
              Kpi(t.qarKpiVisible, '${s['total'] ?? 0}'),
              Kpi(t.qarStOpen, '${s['open'] ?? 0}', tone: (s['open'] ?? 0) == 0 ? Tone.ok : Tone.warn),
              Kpi(t.qarKpiAdopted, '${s['adopted'] ?? 0}'),
              Kpi(t.qarStDismissed, '${s['dismissed'] ?? 0}'),
              Kpi(t.qarKpiHidden, '$hiddenTotal'),
            ]),
            if (hiddenTotal > 0)
              Text(t.qarHiddenReasons(hidden.entries.map((e) => '${lbl(qarGuardReasonLabel, e.key)} ${e.value}').join(' · ')), style: Theme.of(context).textTheme.bodySmall),
            const SizedBox(height: 8),
            Tabs(tabs: {
              t.qarTabFindings: (c) => _findings(c, b),
              'AUTO-CHECK': _autocheck,
              t.qarJobsTitle: (c) => _jobs(c, b),
            }),
          ]);
        },
      );
}

/// /qar/ai-review — 내 QA 배정 목록에서 라운드를 골라 AI 검토 결과로 간다
class AiReviewInboxPage extends StatelessWidget {
  const AiReviewInboxPage({super.key});

  static Future<void> open(BuildContext context, String reviewId) async {
    final r = await act(context, () => context.qarAi.review(reviewId), ok: (_) => context.l10n.qarRoundFound);
    if (r == null || !context.mounted) return;
    final roundId = asJson(r['round'])['id'];
    if (roundId != null) context.go('/qar/rounds/$roundId/ai-review');
  }

  @override
  Widget build(BuildContext context) {
    final t = context.l10n;
    return PageScaffold(title: t.qarResultsTitle, children: [
      Loader<List<Json>>(
        load: () => context.qarAi.inbox(),
        builder: (context, rows, _) => Section(
          title: t.qarMyAssignments,
          child: DataTableView<Json>(rows: rows, empty: t.qarNoAssignments, columns: [
            jc(t.qarColStep, 'stepCode'),
            jc(t.qarColReportType, 'reportType'),
            jc(t.qarColReviewStatus, 'status'),
            jc(t.qarColRound, 'roundNo', numeric: true),
            jc('Rev', 'revNo', numeric: true),
            jc(t.qarColAssigned, 'assignedAt', fmt: fmtDateTime),
            jc(t.qarColDue, 'dueAt', fmt: fmtDateTime),
          ], actions: (a) => [
            TextButton(onPressed: () => open(context, '${a['reviewId']}'), child: Text(t.qarResultsTitle)),
          ]),
        ),
      ),
    ]);
  }
}
