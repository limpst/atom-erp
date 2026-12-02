import 'package:material_ui/material_ui.dart';

import '../../api/http_client.dart';
import '../../api/labels.dart';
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

const qarAiCategoryLabel = <String, String>{
  'NUM_MISMATCH': '수치 불일치(물량표 · 본문)',
  'MISSING_EVIDENCE': '근거 누락(등급 근거 등)',
  'LOGIC_GAP': '논리 비약',
  'RISKY_PHRASE': '위험 표현',
  'MISSING_SECTION': '누락 항목',
};
const qarSeverityLabel = <String, String>{'CRITICAL': '치명', 'MAJOR': '중대', 'MINOR': '경미', 'INFO': '참고'};
const qarAiStatusLabel = <String, String>{'OPEN': '미결정', 'ADOPTED': '수락(코멘트 생성)', 'DISMISSED': '기각'};
const qarDismissReasonLabel = <String, String>{'FALSE_POSITIVE': '오탐', 'NOT_IMPORTANT': '중요하지 않음', 'ALREADY_FIXED': '이미 고침'};
const qarAiJobStatusLabel = <String, String>{'QUEUED': '대기', 'RUNNING': '실행 중', 'DONE': '완료', 'TIMEOUT': '시간 초과', 'FAILED': '실패'};
const qarGuardReasonLabel = <String, String>{
  'NO_CITATION': '인용 없음',
  'NO_REPORT_CITATION': '보고서 인용 없음',
  'UNKNOWN_BLOCK': '없는 블록 인용',
  'UNKNOWN_ANCHOR': '앵커 없는 블록',
  'QUOTE_NOT_FOUND': '인용문이 원문에 없음',
  'DATA_MISMATCH': '근거 데이터 값 불일치',
  'INSUFFICIENT_EVIDENCE': '수치 지적에 데이터 인용 없음',
  'INVALID_CATEGORY': '알 수 없는 분류',
  'UNKNOWN_CITATION_KIND': '알 수 없는 인용 종류',
};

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
    final hl = TextStyle(backgroundColor: toneColor(context, Tone.warn).withValues(alpha: 0.25), fontWeight: FontWeight.bold);
    final w = citationWindow(c['blockText'] as String?, c['matchStart'], c['matchEnd']);
    final where = '${c['sectionTitle'] ?? c['sectionKey'] ?? '섹션 미상'} · 블록 ${short(c['blockId'])}';
    return Container(
      margin: const EdgeInsets.only(top: 6),
      padding: const EdgeInsets.all(8),
      decoration: BoxDecoration(border: Border(left: BorderSide(color: toneColor(context, Tone.warn), width: 3))),
      child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
        Text('보고서 인용 — $where', style: t.textTheme.labelSmall),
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
          Text('원문에서 같은 글자를 찾지 못했습니다(공백 · 줄바꿈 차이). 블록 전체를 확인하세요.', style: t.textTheme.bodySmall),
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
    return Padding(
      padding: const EdgeInsets.only(top: 6),
      child: Wrap(spacing: 8, crossAxisAlignment: WrapCrossAlignment.center, children: [
        Text('근거 데이터 ${c['ref'] ?? '—'}', style: Theme.of(context).textTheme.labelMedium),
        Text('AI 인용값 ${c['claimed'] ?? '—'} · 실제값 ${c['actual'] ?? '—'}'),
        StatusBadge(ok ? '값 일치' : '값 다름', tone: ok ? Tone.ok : Tone.danger),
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
    final r = await formDialog(context, 'AI 지적 수락 — QA 코멘트로 만듭니다', [
      FSpec('severity', '심각도', kind: FKind.select, options: qarSeverityLabel, initial: '${f['severitySuggested']}'),
    ], submit: '수락');
    if (r == null || !context.mounted) return;
    await act(context, () => context.qarAi.decide('${f['id']}', {'decision': 'ADOPTED', 'severity': r['severity']}),
        ok: (x) => '수락 — 코멘트 ${short(x['adoptedCommentId'])} 생성', then: onChanged);
  }

  Future<void> _dismiss(BuildContext context) async {
    final r = await formDialog(context, 'AI 지적 기각', [
      const FSpec('reason', '기각 사유', kind: FKind.select, options: qarDismissReasonLabel),
    ], submit: '기각');
    if (r == null || !context.mounted) return;
    await act(context, () => context.qarAi.decide('${f['id']}', {'decision': 'DISMISSED', 'reason': r['reason']}), ok: (_) => '기각했습니다', then: onChanged);
  }

  Future<void> _note(BuildContext context) async {
    final r = await formDialog(context, '조치 메모', [const FSpec('body', '무엇을 고쳤나 · 왜 그대로 두나', kind: FKind.multiline, required: true)], submit: '저장');
    if (r == null || !context.mounted) return;
    await act(context, () => context.qarAi.addNote('${f['id']}', '${r['body']}'), ok: (_) => '조치 메모를 남겼습니다', then: onChanged);
  }

  @override
  Widget build(BuildContext context) {
    final status = '${f['status'] ?? 'OPEN'}';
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
            if (f['dismissReason'] != null) Text('사유: ${lbl(qarDismissReasonLabel, f['dismissReason'])}'),
            Text('모델 ${f['model'] ?? '—'}', style: Theme.of(context).textTheme.bodySmall),
          ]),
          const SizedBox(height: 6),
          Text('${f['statement']}', style: Theme.of(context).textTheme.bodyLarge),
          for (final c in cites)
            if ('${c['kind']}'.toLowerCase() == 'report') CitationHighlight(c) else DataCitationRow(c),
          if (notes.isNotEmpty) ...[
            const SizedBox(height: 8),
            Text('조치 메모 ${notes.length}건', style: Theme.of(context).textTheme.labelMedium),
            for (final n in notes) Text('· ${fmtDateTime(n['createdAt'])} ${n['body']}'),
          ],
          const SizedBox(height: 6),
          Wrap(spacing: 8, children: [
            if (canDecide && status == 'OPEN') ...[
              FilledButton(key: ValueKey('adopt-${f['id']}'), onPressed: () => _adopt(context), child: const Text('수락')),
              OutlinedButton(key: ValueKey('dismiss-${f['id']}'), onPressed: () => _dismiss(context), child: const Text('기각')),
            ],
            if (canNote) TextButton(key: ValueKey('note-${f['id']}'), onPressed: () => _note(context), child: const Text('조치 메모')),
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
    final r = await formDialog(context, 'AI 다시 검토 요청', [const FSpec('reason', '요청 사유(무엇을 고쳤나 · 왜 다시 보나)', kind: FKind.multiline, required: true)],
        submit: '요청', note: '같은 라운드에 AI 작업을 하나 더 겁니다. 검토 상태(QA 검토 중)는 바뀌지 않습니다.');
    if (r == null || !mounted) return;
    await act(context, () => context.qarAi.rerun(widget.roundId, '${r['reason']}'), ok: (j) => '다시 검토 요청 — 작업 ${short(j['id'])} 대기', then: _bump);
  }

  List<Json> _filter(List<Json> all) => all
      .where((f) => _sev.isEmpty || _sev.contains('${f['severitySuggested']}'))
      .where((f) => _status == null || '${f['status']}' == _status)
      .toList();

  Widget _findings(BuildContext context, Json b) {
    final all = asList(b['findings']);
    final shown = _filter(all);
    final isQa = context.hasRole(['QA']);
    return Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
      Wrap(spacing: 6, runSpacing: 6, crossAxisAlignment: WrapCrossAlignment.center, children: [
        for (final s in qarSeverityLabel.keys)
          FilterChip(
            key: ValueKey('sev-$s'),
            label: Text('${qarSeverityLabel[s]} ${(asJson(asJson(b['summary'])['bySeverity'])[s]) ?? 0}'),
            selected: _sev.contains(s),
            onSelected: (on) => setState(() => on ? _sev.add(s) : _sev.remove(s)),
          ),
        DropdownButton<String?>(
          key: const ValueKey('status-filter'),
          value: _status,
          hint: const Text('결정 전체'),
          items: [
            const DropdownMenuItem<String?>(value: null, child: Text('결정 전체')),
            for (final e in qarAiStatusLabel.entries) DropdownMenuItem<String?>(value: e.key, child: Text(e.value)),
          ],
          onChanged: (v) => setState(() => _status = v),
        ),
      ]),
      const SizedBox(height: 8),
      if (all.isEmpty) const Banner2('보이는 AI 지적이 없습니다. 인용 검증을 통과한 지적만 보입니다.'),
      if (all.isNotEmpty && shown.isEmpty) const Banner2('필터에 맞는 지적이 없습니다.'),
      for (final f in shown) AiFindingCard(f: f, canDecide: b['canDecide'] == true, canNote: isQa, onChanged: _bump),
    ]);
  }

  Widget _autocheck(BuildContext context) => Loader<Json>(
        deps: [_v],
        load: () => context.qarAi.autocheck(widget.roundId),
        builder: (context, r, _) => Section(
          title: 'AUTO-CHECK ${r['ruleVersion'] ?? ''} — BLOCKING ${r['blocking']} · WARNING ${r['warning']} · INFO ${r['info']}',
          child: DataTableView<Json>(rows: asList(r['results']), columns: [
            jc('규칙', 'ruleId'),
            Col('심각도', (x) => x['severity'], cell: (x) => StatusBadge('${x['severity']}', tone: x['severity'] == 'BLOCKING' ? Tone.danger : (x['severity'] == 'WARNING' ? Tone.warn : Tone.none))),
            jc('내용', 'message'),
            jc('기대값', 'expected'),
            jc('실제값', 'actual'),
            jc('예외 승인', 'waiver'),
          ]),
        ),
      );

  Widget _jobs(BuildContext context, Json b) => Section(
        title: 'AI 작업 이력',
        child: DataTableView<Json>(searchable: false, rows: asList(b['jobs']), empty: 'AI 작업이 없습니다', columns: [
          jc('요청', 'createdAt', fmt: fmtDateTime),
          jc('방식', 'requestedBy', fmt: (v) => v == 'AUTO' ? '제출 직후 자동' : '수동'),
          Col('상태', (j) => j['status'], cell: (j) => StatusBadge(lbl(qarAiJobStatusLabel, j['status']), tone: j['status'] == 'DONE' ? Tone.ok : (j['status'] == 'FAILED' || j['status'] == 'TIMEOUT' ? Tone.danger : Tone.info))),
          jc('지적 수', 'findingCount', numeric: true),
          jc('다시 검토 사유', 'rerunReason'),
          jc('끝', 'finishedAt', fmt: fmtDateTime),
          jc('오류', 'error'),
        ]),
      );

  @override
  Widget build(BuildContext context) => Loader<Json>(
        deps: [widget.roundId, _v],
        load: () => context.qarAi.board(widget.roundId),
        builder: (context, b, _) {
          final s = asJson(b['summary']);
          final hidden = asJson(s['hiddenByGuard']);
          final hiddenTotal = hidden.values.fold<int>(0, (a, x) => a + ((x as num?)?.toInt() ?? 0));
          final isQa = context.hasRole(['QA']);
          return PageScaffold(title: 'AI 검토 결과 — 라운드 ${b['roundNo']}', actions: [
            StatusBadge('${b['reviewStatus']}', tone: Tone.info),
            if (isQa && b['canRerun'] == true)
              OutlinedButton(key: const ValueKey('ai-rerun'), onPressed: _rerun, child: const Text('다시 검토 요청')),
            if (context.hasRole(['QA', 'SYSADMIN']) && b['activeJob'] == true)
              FilledButton(
                key: const ValueKey('ai-run-jobs'),
                onPressed: () => act(context, () => context.qarAi.runJobs(), ok: (r) => 'AI 작업 처리 ${r['processed']} (skip ${r['skipped']})', then: _bump),
                child: const Text('AI 작업 실행'),
              ),
          ], children: [
            if (b['aiStatus'] == 'SKIPPED') Banner2('AI 검토 미수행 — ${b['aiSkipReason'] ?? ''}', tone: Tone.warn),
            if (b['activeJob'] == true) const Banner2('AI 작업이 대기 · 실행 중입니다. 끝나면 지적이 더해집니다.'),
            if (b['currentRound'] != true) const Banner2('지난 라운드입니다. 결정 · 다시 검토는 현재 라운드에서만 합니다.', tone: Tone.warn),
            Wrap(spacing: 8, runSpacing: 8, children: [
              Kpi('보이는 지적', '${s['total'] ?? 0}'),
              Kpi('미결정', '${s['open'] ?? 0}', tone: (s['open'] ?? 0) == 0 ? Tone.ok : Tone.warn),
              Kpi('수락', '${s['adopted'] ?? 0}'),
              Kpi('기각', '${s['dismissed'] ?? 0}'),
              Kpi('인용 검증 거부(비노출)', '$hiddenTotal'),
            ]),
            if (hiddenTotal > 0)
              Text('거부 사유: ${hidden.entries.map((e) => '${lbl(qarGuardReasonLabel, e.key)} ${e.value}').join(' · ')}', style: Theme.of(context).textTheme.bodySmall),
            const SizedBox(height: 8),
            Tabs(tabs: {
              'AI 지적': (c) => _findings(c, b),
              'AUTO-CHECK': _autocheck,
              'AI 작업 이력': (c) => _jobs(c, b),
            }),
          ]);
        },
      );
}

/// /qar/ai-review — 내 QA 배정 목록에서 라운드를 골라 AI 검토 결과로 간다
class AiReviewInboxPage extends StatelessWidget {
  const AiReviewInboxPage({super.key});

  static Future<void> open(BuildContext context, String reviewId) async {
    final r = await act(context, () => context.qarAi.review(reviewId), ok: (_) => '라운드를 찾았습니다');
    if (r == null || !context.mounted) return;
    final roundId = asJson(r['round'])['id'];
    if (roundId != null) context.go('/qar/rounds/$roundId/ai-review');
  }

  @override
  Widget build(BuildContext context) => PageScaffold(title: 'AI 검토 결과', children: [
        Loader<List<Json>>(
          load: () => context.qarAi.inbox(),
          builder: (context, rows, _) => Section(
            title: '내 QA 배정',
            child: DataTableView<Json>(rows: rows, empty: '배정된 검토가 없습니다', columns: [
              jc('단계', 'stepCode'),
              jc('보고서 종류', 'reportType'),
              jc('검토 상태', 'status'),
              jc('라운드', 'roundNo', numeric: true),
              jc('Rev', 'revNo', numeric: true),
              jc('배정', 'assignedAt', fmt: fmtDateTime),
              jc('기한', 'dueAt', fmt: fmtDateTime),
            ], actions: (a) => [
              TextButton(onPressed: () => open(context, '${a['reviewId']}'), child: const Text('AI 검토 결과')),
            ]),
          ),
        ),
      ]);
}
