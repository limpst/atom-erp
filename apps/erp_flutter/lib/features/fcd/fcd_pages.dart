import 'dart:convert';

import 'package:material_ui/material_ui.dart';

import '../../api/labels.dart';
import '../../widgets/common.dart';
import '../../widgets/data_table_view.dart';
import '../../widgets/csv_export.dart';
import '../../widgets/download.dart';
import '../../widgets/loader.dart';
import '../../widgets/pickers.dart';
import '../admin/admin_pages.dart' show empName;

Tone gradeTone(Object? g) => switch ('$g') { 'HIGH' => Tone.danger, 'EXPLAIN' => Tone.warn, 'WATCH' => Tone.info, _ => Tone.ok };

/// 카드번호는 가린 값만(앞 6 · 뒤 4 외 숫자는 *) — 서버가 이미 가리지만 화면에서 한 번 더
String safeMasked(Object? m) {
  if (m == null) return '—';
  final s = '$m';
  final digits = s.replaceAll(RegExp(r'\D'), '');
  return digits.length > 10 ? s.replaceAll(RegExp(r'\d(?=(?:\D*\d){4})'), '*') : s;
}

Future<void> uploadStatement(BuildContext context, VoidCallback then) async {
  final f = await pickFile(accept: '.csv,.xlsx,.xls,.html');
  if (f == null) {
    if (context.mounted) ScaffoldMessenger.of(context).showSnackBar(const SnackBar(content: Text('파일을 고르지 않았습니다(Android 업로드는 다음 단계 — web 에서 올리세요)')));
    return;
  }
  if (!context.mounted) return;
  await act(context, () => context.api.fcd.uploadStatement(f.$1, f.$2),
      ok: (b) => '${b['filename']} — ${lbl(fcdBatchStatusLabel, b['status'])} · 행 ${b['rows_total']} · 오류 ${b['rows_error']}', then: then);
}

class FcdCasesPage extends StatefulWidget {
  const FcdCasesPage({super.key});
  @override
  State<FcdCasesPage> createState() => _FcdCasesPageState();
}

class _FcdCasesPageState extends State<FcdCasesPage> {
  String? _sel;
  int _v = 0;
  void _bump() => setState(() => _v++);

  Future<void> _run() async {
    final f = await formDialog(context, '검토 큐 실행', [
      FSpec('ym', '기간(yyyy-MM)', initial: todayIso().substring(0, 7), required: true),
      const FSpec('policy', '정책', kind: FKind.select, options: {'MONTHLY_BUDGET': 'MONTHLY_BUDGET (1,000건당 20건)', 'THRESHOLD': 'THRESHOLD (점수 60↑)'}),
      const FSpec('kPer1000', '예외: 1,000건당 건수(비우면 기본)', kind: FKind.number),
      const FSpec('minScore', '예외: 최소 점수', kind: FKind.number),
      const FSpec('reason', '예외 사유(예외 값을 넣으면 필수)'),
    ], submit: '실행');
    if (f == null || !mounted) return;
    final override = f['kPer1000'] != null || f['minScore'] != null ? {'kPer1000': f['kPer1000'], 'minScore': f['minScore'], 'reason': f['reason'] ?? ''} : null;
    await act(context, () => context.api.fcd.runReviewQueue(f['ym'], f['policy'], override),
        ok: (r) => '검토 큐 ${r['period']}: 거래 ${r['nTxn']}건 중 ${((r['selected'] as List?) ?? const []).length}건 선정, 케이스 ${((r['casesOpened'] as List?) ?? const []).length}건 열림',
        then: _bump);
  }

  @override
  Widget build(BuildContext context) {
    final canQueue = context.hasRole(['FIN', 'AUDITOR']);
    return PageScaffold(title: '법인카드 검토 큐', actions: [
      if (canQueue) ...[
        OutlinedButton(onPressed: () => uploadStatement(context, _bump), child: const Text('명세서 업로드')),
        FilledButton(onPressed: _run, child: const Text('검토 큐 실행')),
      ],
    ], children: [
      Loader<List<Json>>(
        deps: [_v],
        load: () => context.api.fcd.cases(),
        builder: (context, rows, _) => Section(
          title: '케이스',
          child: DataTableView<Json>(rows: rows, onTap: (c) => setState(() => _sel = '${c['id']}'), columns: [
            jc('번호', 'case_no'),
            Col('상태', (c) => c['status'], cell: (c) => StatusBadge(lbl(fcdCaseStatusLabel, c['status']), tone: Tone.info)),
            Col('등급', (c) => c['grade'], cell: (c) => StatusBadge(lbl(fcdGradeLabel, c['grade']), tone: gradeTone(c['grade']))),
            jc('점수', 'score', fmt: fmtNum, numeric: true),
            Col('대상', (c) => empName(c['subject_employee_id'])),
            jc('기한', 'due_on'),
            Col('표본', (c) => c['audit_sample'] == true ? '감사 표본' : ''),
          ]),
        ),
      ),
      if (_sel != null) _CaseDetail(key: ValueKey('$_sel-$_v'), id: _sel!, onChanged: _bump),
    ]);
  }
}

class _CaseDetail extends StatelessWidget {
  const _CaseDetail({super.key, required this.id, required this.onChanged});
  final String id;
  final VoidCallback onChanged;

  @override
  Widget build(BuildContext context) {
    final api = context.api.fcd;
    return Loader<(Json, List<Json>)>(
      load: () async {
        final c = await api.caseDetail(id);
        List<Json> txns = const [];
        try {
          final all = await api.transactions();
          final ids = ((c['txnIds'] as List?) ?? const []).map((e) => '$e').toSet();
          txns = all.where((t) => ids.contains('${t['id']}')).toList();
        } catch (_) {}
        return (c, txns);
      },
      builder: (context, d, _) {
        final (c, txns) = d;
        final st = '${c['status']}';
        final mine = c['subject_employee_id'] == context.me;
        return Section(
          title: '케이스 ${c['case_no']}',
          actions: [StatusBadge(lbl(fcdCaseStatusLabel, st), tone: Tone.info), StatusBadge(lbl(fcdGradeLabel, c['grade']), tone: gradeTone(c['grade']))],
          child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
            KvList({'열린 사유': c['opened_reason'], '열림': fmtDateTime(c['opened_at']), '정지 검토': c['suspension_candidate'] == true ? '예' : '아니오', '판정': c['label'] == null ? null : lbl(fcdLabelLabel, c['label']), '판정 사유': c['resolution']}),
            const SizedBox(height: 8),
            Wrap(spacing: 8, runSpacing: 8, children: [
              if (context.hasRole(['FIN', 'AUDITOR']) && (st == 'OPEN' || st == 'OVERDUE'))
                OutlinedButton(
                  key: const ValueKey('request-explanation'),
                  onPressed: () => act(context, () => api.requestExplanation(id), ok: (r) => '소명 요청 → ${empName(r['to'])} (기한 ${r['due']})', then: onChanged),
                  child: const Text('소명 요청'),
                ),
              if (mine && (st == 'EXPLANATION_REQUESTED' || st == 'SUPPLEMENT_REQUESTED' || st == 'OVERDUE'))
                FilledButton(
                  onPressed: () async {
                    final f = await formDialog(context, '소명 제출', [
                      const FSpec('purpose', '용도', kind: FKind.select, options: {'BUSINESS': '업무 (BUSINESS)', 'MEAL': '회식 · 식대 (MEAL)', 'SUPPLIES': '물품 구매 (SUPPLIES)', 'OTHER': '기타 (OTHER)'}),
                      const FSpec('text', '소명 내용', kind: FKind.multiline, required: true),
                    ], submit: '제출');
                    if (f == null || !context.mounted) return;
                    await act(context, () => api.explain(id, {...f, 'attendees': [{'type': 'INTERNAL'}]}), ok: (_) => '소명 제출', then: onChanged);
                  },
                  child: const Text('소명 제출'),
                ),
              if (context.hasRole(['AUDITOR']) && (st == 'SUBMITTED' || st == 'ESCALATED')) ...[
                OutlinedButton(onPressed: () => act(context, () => api.requestSupplement(id), ok: (_) => '보완 요청', then: onChanged), child: const Text('보완 요청')),
                if (st == 'SUBMITTED') OutlinedButton(onPressed: () => act(context, () => api.escalate(id), ok: (_) => '상향', then: onChanged), child: const Text('상향')),
                FilledButton(
                  onPressed: () async {
                    final f = await formDialog(context, '감사 판정', [
                      FSpec('label', '판정', kind: FKind.select, options: fcdLabelLabel),
                      const FSpec('reason', '사유', required: true, kind: FKind.multiline),
                      const FSpec('recoveryAmount', '환수 금액(부정 사용일 때)', kind: FKind.number),
                    ], submit: '판정');
                    if (f == null || !context.mounted) return;
                    await act(context, () => api.resolve(id, {
                          'label': f['label'], 'reason': f['reason'],
                          if (f['label'] == 'MISUSE' && f['recoveryAmount'] != null) 'recoveryAmount': f['recoveryAmount'],
                        }), ok: (r) => '판정: ${lbl(fcdLabelLabel, r['label'])} (${lbl(fcdCaseStatusLabel, r['status'])})', then: onChanged);
                  },
                  child: const Text('판정'),
                ),
              ],
            ]),
            const SizedBox(height: 8),
            Text('거래', style: Theme.of(context).textTheme.titleSmall),
            DataTableView<Json>(rows: txns, searchable: false, onTap: (t) async {
              final rs = await api.risk('${t['id']}').catchError((_) => <Json>[]);
              if (context.mounted) await showJson(context, '탐지 규칙 (hits) — ${t['merchant_name']}', rs.map((r) => {...r, 'hits': _parse(r['hits'])}).toList());
            }, columns: [
              jc('승인 일시', 'approved_at', fmt: fmtDateTime),
              jc('가맹점', 'merchant_name'),
              jc('금액', 'amount_krw', fmt: fmtMoney, numeric: true),
              jc('카드', 'masked_no', fmt: safeMasked),
              jc('위험 점수', 'risk_score', fmt: fmtNum, numeric: true),
              jc('등급', 'risk_grade', fmt: (v) => lbl(fcdGradeLabel, v)),
            ]),
            const SizedBox(height: 8),
            Text('이력', style: Theme.of(context).textTheme.titleSmall),
            DataTableView<Json>(rows: asList(c['history']), searchable: false, columns: [
              jc('시각', 'at', fmt: fmtDateTime),
              jc('이벤트', 'event'),
              Col('상태', (h) => '${h['from_status'] ?? '—'} → ${h['to_status']}'),
              Col('처리자', (h) => empName(h['actor_id'])),
              jc('메모', 'note'),
            ]),
          ]),
        );
      },
    );
  }

  static Object? _parse(Object? s) {
    if (s is! String) return s;
    try {
      return jsonDecode(s);
    } catch (_) {
      return s;
    }
  }
}

class FcdImportsPage extends StatefulWidget {
  const FcdImportsPage({super.key});
  @override
  State<FcdImportsPage> createState() => _FcdImportsPageState();
}

class _FcdImportsPageState extends State<FcdImportsPage> {
  int _v = 0;
  void _bump() => setState(() => _v++);

  @override
  Widget build(BuildContext context) {
    final api = context.api.fcd;
    final canWrite = context.hasRole(['FIN', 'ADMIN']);
    return PageScaffold(title: '법인카드 가져오기 · 중복 확인', actions: [
      if (canWrite) FilledButton(onPressed: () => uploadStatement(context, _bump), child: const Text('명세서 업로드')),
    ], children: [
      Tabs(tabs: {
        '가져오기 배치': (c) => Loader<List<Json>>(
              deps: [_v],
              load: () => api.imports(),
              builder: (c, rows, _) => Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
                Align(
                  alignment: Alignment.centerRight,
                  child: TextButton.icon(
                    key: const ValueKey('fcd-imports-csv'),
                    onPressed: rows.isEmpty ? null : () => exportCsv(c, 'fcd-imports-${todayIso()}.csv', fcdImportCsvHeader, rows.map(fcdImportCsvRow)),
                    icon: const Icon(Icons.download),
                    label: const Text('목록 CSV'),
                  ),
                ),
                DataTableView<Json>(rows: rows, onTap: (b) async {
                final d = await api.importBatch('${b['id']}').catchError((_) => <String, dynamic>{});
                if (c.mounted) await showJson(c, '배치 ${b['filename']}', d);
              }, columns: [
                jc('파일', 'filename'),
                jc('채널', 'channel'),
                Col('상태', (b) => b['status'], cell: (b) => StatusBadge(lbl(fcdBatchStatusLabel, b['status']), tone: b['status'] == 'COMMITTED' ? Tone.ok : (b['status'] == 'FAILED' ? Tone.danger : Tone.info))),
                jc('형식', 'file_kind'),
                jc('인코딩', 'detected_encoding'),
                jc('행', 'rows_total', numeric: true),
                jc('오류', 'rows_error', numeric: true),
                jc('프로파일', 'profile_code'),
                jc('업로드', 'uploaded_at', fmt: fmtDateTime),
              ], actions: (b) => [
                TextButton(onPressed: () => downloadFrom(c, c.api.client, '/fcd/imports/${b['id']}/errors.csv', 'errors-${b['id']}.csv', accept: 'text/csv'), child: const Text('오류 CSV')),
                if (canWrite && b['status'] == 'VALIDATED') ...[
                  TextButton(onPressed: () => act(c, () => api.commitImport('${b['id']}'), ok: (r) => '확정 — ${lbl(fcdBatchStatusLabel, r['status'])}', then: _bump), child: const Text('확정')),
                  TextButton(onPressed: () => act(c, () => api.discardImport('${b['id']}'), ok: (_) => '폐기', then: _bump), child: const Text('폐기')),
                ],
              ]),
              ]),
            ),
        '중복 확인 큐': (c) => Loader<List<Json>>(
              deps: [_v],
              load: () => api.dedupCandidates(),
              builder: (c, rows, _) => DataTableView<Json>(rows: rows, empty: '확인할 중복 후보 없음', columns: [
                jc('기존 거래', 'txn_id', fmt: short),
                jc('새로 들어온 거래', 'new_txn_id', fmt: short),
                jc('점수', 'score', fmt: (v) => fmtNum(v, 3), numeric: true),
                jc('특징 점수', 'features'),
                jc('결정', 'decision'),
                jc('생성', 'created_at', fmt: fmtDateTime),
              ], actions: (d) => [
                if (d['decision'] == null) ...[
                  TextButton(onPressed: () => act(c, () => api.decideDedup('${d['id']}', 'MERGE'), ok: (_) => '같은 거래로 합침', then: _bump), child: const Text('합치기')),
                  TextButton(onPressed: () => act(c, () => api.decideDedup('${d['id']}', 'SEPARATE'), ok: (_) => '다른 거래로 유지', then: _bump), child: const Text('따로')),
                ],
              ]),
            ),
      }),
    ]);
  }
}

class FcdRulesetsPage extends StatefulWidget {
  const FcdRulesetsPage({super.key});
  @override
  State<FcdRulesetsPage> createState() => _FcdRulesetsPageState();
}

class _FcdRulesetsPageState extends State<FcdRulesetsPage> {
  int _v = 0;
  @override
  Widget build(BuildContext context) {
    final api = context.api.fcd;
    return PageScaffold(title: '부정사용 탐지 룰셋', actions: [
      if (context.hasRole(['FIN', 'AUDITOR']))
        FilledButton(
          key: const ValueKey('rs-draft'),
          onPressed: () async {
            final f = await formDialog(context, '새 버전 초안 등록 (YAML)', [const FSpec('yaml', 'YAML', kind: FKind.multiline, required: true, hint: 'version: 2026.2\nrules: ...')], submit: '초안 등록');
            if (f == null || !context.mounted) return;
            await act(context, () => api.draftRuleSet(f['yaml']), ok: (r) => '초안 ${r['version']} — 규칙 ${r['rules']}개', then: () => setState(() => _v++));
          },
          child: const Text('초안 등록'),
        ),
    ], children: [
      const Banner2('4-eyes: 작성자 본인은 승인할 수 없습니다(감사 · 임원이 승인).'),
      Loader<List<Json>>(
        deps: [_v],
        load: () => api.ruleSets(),
        builder: (context, rows, _) => Section(
          title: '버전',
          child: DataTableView<Json>(rows: rows, columns: [
            jc('버전', 'version'),
            jc('이름', 'name'),
            Col('시행', (r) => r['effective_from'], text: (r) => '${r['effective_from']} ~ ${r['effective_to'] ?? ''}'),
            Col('상태', (r) => r['status'], cell: (r) => StatusBadge('${r['status']}', tone: r['status'] == 'ACTIVE' ? Tone.ok : Tone.info)),
            Col('작성', (r) => empName(r['authored_by'])),
            Col('승인', (r) => r['approved_by'] == null ? '' : empName(r['approved_by'])),
            jc('SHA-256', 'sha256', fmt: short),
            jc('원천', 'source'),
          ], actions: (r) => [
            if ((r['status'] == 'DRAFT' || r['status'] == 'PENDING_APPROVAL') && r['authored_by'] != context.me && context.hasRole(['AUDITOR', 'EXEC']))
              TextButton(onPressed: () => act(context, () => api.approveRuleSet('${r['version']}', name: r['name'] as String?), ok: (x) => '승인 ${x['version']} → ${x['status']}', then: () => setState(() => _v++)), child: const Text('4-eyes 승인')),
          ]),
        ),
      ),
    ]);
  }
}

class FcdCardsPage extends StatelessWidget {
  const FcdCardsPage({super.key});
  @override
  Widget build(BuildContext context) => PageScaffold(title: '법인카드 목록', children: [
        Loader<List<Json>>(
          load: () => context.api.fcd.cards(),
          builder: (context, rows, _) => Section(
            title: '카드 (번호는 가린 값만 저장 · 표시)',
            child: DataTableView<Json>(rows: rows, columns: [
              jc('카드사', 'card_company'),
              jc('번호', 'masked_no', fmt: safeMasked),
              jc('별칭', 'alias'),
              jc('종류', 'card_type', fmt: (v) => lbl(fcdCardTypeLabel, v)),
              Col('소지자', (c) => empName(c['holder_employee_id'])),
              jc('부서', 'dept'),
              jc('건당 한도', 'limit_per_txn', fmt: fmtMoney, numeric: true),
              jc('일 한도', 'limit_daily', fmt: fmtMoney, numeric: true),
              jc('월 한도', 'limit_monthly', fmt: fmtMoney, numeric: true),
              jc('상태', 'status'),
              Col('정지 검토', (c) => c['deactivation_flag'] == true ? '예 — ${c['deactivation_reason'] ?? ''}' : ''),
            ]),
          ),
        ),
      ]);
}

/// 가져오기 배치 목록 CSV(erp-web FcdImportsPage 내보내기와 같은 칸)
const fcdImportCsvHeader = ['id', '파일', '채널', '상태', '형식', '인코딩', '행', '오류', '프로파일', '업로드'];
List<Object?> fcdImportCsvRow(Json b) => [
      b['id'], b['filename'], b['channel'], lbl(fcdBatchStatusLabel, b['status']), b['file_kind'], b['detected_encoding'],
      b['rows_total'], b['rows_error'], b['profile_code'], b['uploaded_at'],
    ];
