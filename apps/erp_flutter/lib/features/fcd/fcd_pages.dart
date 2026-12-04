import 'dart:convert';
import 'dart:typed_data';

import 'package:material_ui/material_ui.dart';

import '../../api/labels.dart';
import '../../l10n/l10n.dart';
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

/// 명세서 업로드. [commit] 이면 erp-web 검토 큐 화면처럼 업로드 뒤 바로 확정한다(VALIDATED 가 아니면 확정하지 않고 상태 · 경고를 알린다).
Future<void> uploadStatement(BuildContext context, VoidCallback then, {bool commit = false}) async {
  final t = context.l10n;
  final f = await pickFile(accept: '.csv,.xlsx,.xls,.html');
  if (f == null) {
    if (context.mounted) ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(t.fcdNoFilePicked)));
    return;
  }
  if (!context.mounted) return;
  if (!commit) {
    await act(context, () => context.api.fcd.uploadStatement(f.$1, f.$2),
        ok: (b) => t.fcdUploaded('${b['filename']}', lbl(fcdBatchStatusLabel, b['status']), '${b['rows_total']}', '${b['rows_error']}'), then: then);
    return;
  }
  await uploadAndCommit(context, f.$1, f.$2, then);
}

/// 업로드 → VALIDATED 면 :commit(확정 시 자동 점수). 아니면 확정하지 않고 상태 · 경고를 알린다(erp-web FcdCasesPage 와 같음).
Future<void> uploadAndCommit(BuildContext context, String name, List<int> bytes, VoidCallback then) async {
  final t = context.l10n;
  final api = context.api.fcd;
  await act(context, () async {
    final b = await api.uploadStatement(name, Uint8List.fromList(bytes));
    if (b['status'] != 'VALIDATED') {
      // 화면 안 오류(서버 호출은 성공) — problem 꼴로 던져 act() 가 문구만 보이게
      throw ProblemError({'status': 422, 'title': '${b['status']}', 'detail': t.fcdAiUploadNotValidated('${b['status']}', ((b['warnings'] as List?) ?? const []).join(' / '))});
    }
    return api.commitImport('${b['id']}');
  }, ok: (b) => t.fcdAiUploadCommitted('${b['profile_code']}', '${b['rows_total']}'), then: then);
}

/// 중복 후보가 본인 카드 거래인가(FCD-11 직무 분리 — 서버도 403 FCD-403-004). [txns] = 거래 id → 거래.
bool dedupIsOwn(Json cand, Map<String, Json> txns, String me) => me.isNotEmpty &&
    [cand['txn_id'], cand['new_txn_id']].any((id) {
      final e = txns['$id']?['employee_id'];
      return e != null && '$e' == me;
    });

/// 검토 큐 재정의 값 확인: 범위(k 5~100 · 점수 20~60)와 사유. 문제 없으면 null.
String? queueOverrideProblem(AppLocalizations t, num? k, num? minScore, String? reason) {
  if (k == null && minScore == null) return null;
  if ((k != null && (k < 5 || k > 100)) || (minScore != null && (minScore < 20 || minScore > 60))) return t.fcdAiOverrideRange;
  if ((reason ?? '').trim().isEmpty) return t.fcdAiOverrideReasonRequired;
  return null;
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
    final t = context.l10n;
    // FCD-13: 기본값 재정의(k · 최소 점수)는 감사(AUDITOR)만, 사유 필수 — 서버 범위 k 5~100 · 점수 20~60
    final auditor = context.hasRole(['AUDITOR']);
    final f = await formDialog(context, t.fcdRunQueue, [
      FSpec('ym', t.fcdPeriodField, initial: todayIso().substring(0, 7), required: true),
      FSpec('policy', t.fcdPolicy, kind: FKind.select, options: {'MONTHLY_BUDGET': t.fcdPolicyMonthly, 'THRESHOLD': t.fcdPolicyThreshold}),
      if (auditor) ...[
        FSpec('kPer1000', t.fcdKPer1000, kind: FKind.number),
        FSpec('minScore', t.fcdMinScore, kind: FKind.number),
        FSpec('reason', t.fcdOverrideReason),
      ],
    ], submit: t.fcdRun, note: auditor ? t.fcdAiOverrideRange : t.fcdAiOverrideAuditorOnly);
    if (f == null || !mounted) return;
    final problem = queueOverrideProblem(t, f['kPer1000'] as num?, f['minScore'] as num?, f['reason'] as String?);
    if (problem != null) {
      ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(problem)));
      return;
    }
    final override = f['kPer1000'] != null || f['minScore'] != null ? {'kPer1000': f['kPer1000'], 'minScore': f['minScore'], 'reason': f['reason'] ?? ''} : null;
    await act(context, () => context.api.fcd.runReviewQueue(f['ym'], f['policy'], override),
        ok: (r) => t.fcdQueueResult('${r['period']}', '${r['nTxn']}', '${((r['selected'] as List?) ?? const []).length}', '${((r['casesOpened'] as List?) ?? const []).length}'),
        then: _bump);
  }

  @override
  Widget build(BuildContext context) {
    // erp-web: 수집 · 검토 큐 패널 = FIN · AUDITOR · ADMIN, 명세서 업로드 · 확정 = FIN · ADMIN
    final canQueue = context.hasRole(['FIN', 'AUDITOR', 'ADMIN']);
    final canUpload = context.hasRole(['FIN', 'ADMIN']);
    final t = context.l10n;
    return PageScaffold(title: t.fcdCasesTitle, actions: [
      if (canUpload) OutlinedButton(key: const ValueKey('fcd-upload-commit'), onPressed: () => uploadStatement(context, _bump, commit: true), child: Text(t.fcdAiUploadCommit)),
      if (canQueue) FilledButton(key: const ValueKey('fcd-run-queue'), onPressed: _run, child: Text(t.fcdRunQueue)),
    ], children: [
      Loader<List<Json>>(
        deps: [_v],
        load: () => context.api.fcd.cases(),
        builder: (context, rows, _) => Section(
          title: t.fcdCases,
          child: DataTableView<Json>(rows: rows, onTap: (c) => setState(() => _sel = '${c['id']}'), columns: [
            jc(t.fcdColNo, 'case_no'),
            Col(t.fcdColStatus, (c) => c['status'], cell: (c) => StatusBadge(lbl(fcdCaseStatusLabel, c['status']), tone: Tone.info)),
            Col(t.fcdColGrade, (c) => c['grade'], cell: (c) => StatusBadge(lbl(fcdGradeLabel, c['grade']), tone: gradeTone(c['grade']))),
            jc(t.fcdColScore, 'score', fmt: fmtNum, numeric: true),
            Col(t.fcdColSubject, (c) => empName(c['subject_employee_id'])),
            jc(t.fcdColDue, 'due_on'),
            Col(t.fcdColSample, (c) => c['audit_sample'] == true ? t.fcdAuditSample : ''),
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
    final t = context.l10n;
    return Loader<(Json, List<Json>)>(
      load: () async {
        final c = await api.caseDetail(id);
        List<Json> txns = const [];
        try {
          final all = await api.transactions();
          final ids = ((c['txnIds'] as List?) ?? const []).map((e) => '$e').toSet();
          txns = all.where((x) => ids.contains('${x['id']}')).toList();
        } catch (_) {}
        return (c, txns);
      },
      builder: (context, d, _) {
        final (c, txns) = d;
        final st = '${c['status']}';
        final mine = c['subject_employee_id'] == context.me;
        return Section(
          title: t.fcdCaseTitle('${c['case_no']}'),
          actions: [StatusBadge(lbl(fcdCaseStatusLabel, st), tone: Tone.info), StatusBadge(lbl(fcdGradeLabel, c['grade']), tone: gradeTone(c['grade']))],
          child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
            KvList({t.fcdOpenedReason: c['opened_reason'], t.fcdOpenedAt: fmtDateTime(c['opened_at']), t.fcdSuspension: c['suspension_candidate'] == true ? t.fcdYes : t.fcdNo, t.fcdLabel: c['label'] == null ? null : lbl(fcdLabelLabel, c['label']), t.fcdResolution: c['resolution']}),
            const SizedBox(height: 8),
            Wrap(spacing: 8, runSpacing: 8, children: [
              if (context.hasRole(['FIN', 'AUDITOR']) && (st == 'OPEN' || st == 'OVERDUE'))
                OutlinedButton(
                  key: const ValueKey('request-explanation'),
                  onPressed: () => act(context, () => api.requestExplanation(id), ok: (r) => t.fcdExplanationRequested(empName(r['to']), '${r['due']}'), then: onChanged),
                  child: Text(t.fcdRequestExplanation),
                ),
              if (mine && (st == 'EXPLANATION_REQUESTED' || st == 'SUPPLEMENT_REQUESTED' || st == 'OVERDUE'))
                FilledButton(
                  onPressed: () async {
                    final f = await formDialog(context, t.fcdSubmitExplanation, [
                      FSpec('purpose', t.fcdPurpose, kind: FKind.select, options: {'BUSINESS': t.fcdPurposeBusiness, 'MEAL': t.fcdPurposeMeal, 'SUPPLIES': t.fcdPurposeSupplies, 'OTHER': t.fcdPurposeOther}),
                      FSpec('text', t.fcdExplanationText, kind: FKind.multiline, required: true),
                    ], submit: t.fcdSubmit);
                    if (f == null || !context.mounted) return;
                    await act(context, () => api.explain(id, {...f, 'attendees': [{'type': 'INTERNAL'}]}), ok: (_) => t.fcdExplanationSubmitted, then: onChanged);
                  },
                  child: Text(t.fcdSubmitExplanation),
                ),
              if (st == 'SUBMITTED' && context.hasRole(['FIN', 'AUDITOR']))
                OutlinedButton(key: const ValueKey('fcd-supplement'), onPressed: () => act(context, () => api.requestSupplement(id), ok: (_) => t.fcdSupplementRequested, then: onChanged), child: Text(t.fcdRequestSupplement)),
              if (st == 'SUBMITTED' && context.hasRole(['AUDITOR', 'EXEC']))
                OutlinedButton(key: const ValueKey('fcd-escalate'), onPressed: () => act(context, () => api.escalate(id), ok: (_) => t.fcdEscalated, then: onChanged), child: Text(t.fcdEscalate)),
              if (context.hasRole(['AUDITOR', 'EXEC']) && (st == 'SUBMITTED' || st == 'ESCALATED')) ...[
                if (mine) Text(t.fcdAiSelfCase, key: const ValueKey('fcd-self-case'), style: TextStyle(color: Theme.of(context).colorScheme.error)),
                FilledButton(
                  key: const ValueKey('fcd-verdict'),
                  onPressed: mine ? null : () async {
                    final f = await formDialog(context, t.fcdAuditDecisionDialog, [
                      FSpec('label', t.fcdLabel, kind: FKind.select, options: fcdLabelLabel),
                      FSpec('reason', t.fcdReason, required: true, kind: FKind.multiline),
                      FSpec('recoveryAmount', t.fcdRecoveryAmount, kind: FKind.number),
                    ], submit: t.fcdLabel);
                    if (f == null || !context.mounted) return;
                    await act(context, () => api.resolve(id, {
                          'label': f['label'], 'reason': f['reason'],
                          if (f['label'] == 'MISUSE' && f['recoveryAmount'] != null) 'recoveryAmount': f['recoveryAmount'],
                        }), ok: (r) => t.fcdDecided(lbl(fcdLabelLabel, r['label']), lbl(fcdCaseStatusLabel, r['status'])), then: onChanged);
                  },
                  child: Text(t.fcdLabel),
                ),
              ],
            ]),
            const SizedBox(height: 8),
            Text(t.fcdTxns, style: Theme.of(context).textTheme.titleSmall),
            DataTableView<Json>(rows: txns, searchable: false, onTap: (x) async {
              final rs = await api.risk('${x['id']}').catchError((_) => <Json>[]);
              if (context.mounted) await showJson(context, t.fcdRiskRules('${x['merchant_name']}'), rs.map((r) => {...r, 'hits': _parse(r['hits'])}).toList());
            }, columns: [
              jc(t.fcdColApprovedAt, 'approved_at', fmt: fmtDateTime),
              jc(t.fcdColMerchant, 'merchant_name'),
              jc(t.fcdColAmount, 'amount_krw', fmt: fmtMoney, numeric: true),
              jc(t.fcdColCard, 'masked_no', fmt: safeMasked),
              jc(t.fcdColRiskScore, 'risk_score', fmt: fmtNum, numeric: true),
              jc(t.fcdColGrade, 'risk_grade', fmt: (v) => lbl(fcdGradeLabel, v)),
            ]),
            const SizedBox(height: 8),
            Text(t.fcdHistory, style: Theme.of(context).textTheme.titleSmall),
            DataTableView<Json>(rows: asList(c['history']), searchable: false, columns: [
              jc(t.fcdColTime, 'at', fmt: fmtDateTime),
              jc(t.fcdColEvent, 'event'),
              Col(t.fcdColStatus, (h) => '${h['from_status'] ?? '—'} → ${h['to_status']}'),
              Col(t.fcdColActor, (h) => empName(h['actor_id'])),
              jc(t.fcdColNote, 'note'),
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
    final t = context.l10n;
    return PageScaffold(title: t.fcdImportsTitle, actions: [
      if (canWrite) FilledButton(onPressed: () => uploadStatement(context, _bump), child: Text(t.fcdUploadStatement)),
    ], children: [
      Tabs(tabs: {
        t.fcdTabBatches: (c) => Loader<List<Json>>(
              deps: [_v],
              load: () => api.imports(),
              builder: (c, rows, _) => Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
                Align(
                  alignment: Alignment.centerRight,
                  child: TextButton.icon(
                    key: const ValueKey('fcd-imports-csv'),
                    onPressed: rows.isEmpty ? null : () => exportCsv(c, 'fcd-imports-${todayIso()}.csv', fcdImportCsvHeader, rows.map(fcdImportCsvRow)),
                    icon: const Icon(Icons.download),
                    label: Text(t.fcdListCsv),
                  ),
                ),
                DataTableView<Json>(rows: rows, onTap: (b) async {
                final d = await api.importBatch('${b['id']}').catchError((_) => <String, dynamic>{});
                if (c.mounted) await showJson(c, t.fcdBatchTitle('${b['filename']}'), d);
              }, columns: [
                jc(t.fcdColFile, 'filename'),
                jc(t.fcdColChannel, 'channel'),
                Col(t.fcdColStatus, (b) => b['status'], cell: (b) => StatusBadge(lbl(fcdBatchStatusLabel, b['status']), tone: b['status'] == 'COMMITTED' ? Tone.ok : (b['status'] == 'FAILED' ? Tone.danger : Tone.info))),
                jc(t.fcdColFormat, 'file_kind'),
                jc(t.fcdColEncoding, 'detected_encoding'),
                jc(t.fcdColRows, 'rows_total', numeric: true),
                jc(t.fcdColErrors, 'rows_error', numeric: true),
                jc(t.fcdColProfile, 'profile_code'),
                jc(t.fcdColUploaded, 'uploaded_at', fmt: fmtDateTime),
              ], actions: (b) => [
                TextButton(onPressed: () => downloadFrom(c, c.api.client, '/fcd/imports/${b['id']}/errors.csv', 'errors-${b['id']}.csv', accept: 'text/csv'), child: Text(t.fcdErrorsCsv)),
                if (canWrite && b['status'] == 'VALIDATED') ...[
                  TextButton(onPressed: () => act(c, () => api.commitImport('${b['id']}'), ok: (r) => t.fcdCommitted(lbl(fcdBatchStatusLabel, r['status'])), then: _bump), child: Text(t.fcdCommit)),
                  TextButton(onPressed: () => act(c, () => api.discardImport('${b['id']}'), ok: (_) => t.fcdDiscarded, then: _bump), child: Text(t.fcdDiscard)),
                ],
              ]),
              ]),
            ),
        t.fcdTabDedup: (c) => !c.hasRole(['FIN'])
            ? Padding(padding: const EdgeInsets.all(16), child: Text(t.fcdAiDedupFinOnly, key: const ValueKey('fcd-dedup-fin-only')))
            : Loader<(List<Json>, Map<String, Json>)>(
              deps: [_v],
              load: () async {
                final rows = await api.dedupCandidates();
                final txns = await api.transactions().catchError((_) => <Json>[]);
                return (rows, {for (final x in txns) '${x['id']}': x});
              },
              builder: (c, d, _) {
                final (rows, txns) = d;
                return Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
                Wrap(children: [Kpi(t.fcdTabDedup, t.fcdAiDedupPending('${rows.where((x) => x['decision'] == null).length}'))]),
                DataTableView<Json>(rows: rows, empty: t.fcdNoDedup, columns: [
                jc(t.fcdColExistingTxn, 'txn_id', fmt: short),
                jc(t.fcdColNewTxn, 'new_txn_id', fmt: short),
                jc(t.fcdColScore, 'score', fmt: (v) => fmtNum(v, 3), numeric: true),
                jc(t.fcdColFeatures, 'features'),
                jc(t.fcdColDecision, 'decision'),
                jc(t.fcdColCreated, 'created_at', fmt: fmtDateTime),
              ], actions: (d) {
                // FCD-11 직무 분리: 본인 카드 거래는 다른 담당자가 결정(서버도 403 FCD-403-004)
                final own = dedupIsOwn(d, txns, c.me);
                return [
                  if (d['decision'] == null) ...[
                    TextButton(key: ValueKey('dedup-merge-${d['id']}'), onPressed: own ? null : () => act(c, () => api.decideDedup('${d['id']}', 'MERGE'), ok: (_) => t.fcdMerged, then: _bump), child: Text(t.fcdMerge)),
                    TextButton(onPressed: own ? null : () => act(c, () => api.decideDedup('${d['id']}', 'SEPARATE'), ok: (_) => t.fcdKeptSeparate, then: _bump), child: Text(t.fcdSeparate)),
                    if (own) Tooltip(message: t.fcdAiDedupOwn, child: Text(t.fcdAiDedupOwn, key: ValueKey('dedup-sod-${d['id']}'), style: const TextStyle(fontSize: 12))),
                  ],
                ];
              }),
                ]);
              },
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
    final t = context.l10n;
    Future<void> draft([String? initial]) async {
      final f = await formDialog(context, t.fcdDraftDialog, [FSpec('yaml', 'YAML', kind: FKind.multiline, required: true, hint: 'version: 2026.2\nrules: ...', initial: initial)],
          submit: t.fcdDraftSubmit, note: t.fcdAiYamlHint);
      if (f == null || !context.mounted) return;
      await act(context, () => api.draftRuleSet(f['yaml']), ok: (r) => t.fcdDraftRegistered('${r['version']}', '${r['rules']}'), then: () => setState(() => _v++));
    }

    return PageScaffold(title: t.fcdRulesetsTitle, actions: [
      if (context.hasRole(['FIN', 'AUDITOR'])) ...[
        OutlinedButton.icon(
          key: const ValueKey('rs-yaml-file'),
          onPressed: () async {
            final f = await pickFile(accept: '.yaml,.yml,text/yaml');
            if (!context.mounted) return;
            if (f == null) {
              ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(t.fcdNoFilePicked)));
              return;
            }
            await draft(utf8.decode(f.$2, allowMalformed: true).replaceFirst('\uFEFF', ''));
          },
          icon: const Icon(Icons.file_open),
          label: Text(t.fcdAiYamlOpen),
        ),
        FilledButton(key: const ValueKey('rs-draft'), onPressed: draft, child: Text(t.fcdDraftSubmit)),
      ],
    ], children: [
      Banner2(t.fcdFourEyesBanner),
      Loader<List<Json>>(
        deps: [_v],
        load: () => api.ruleSets(),
        builder: (context, rows, _) => Section(
          title: t.fcdVersions,
          child: DataTableView<Json>(rows: rows, columns: [
            jc(t.fcdColVersion, 'version'),
            jc(t.fcdColName, 'name'),
            Col(t.fcdColEffective, (r) => r['effective_from'], text: (r) => '${r['effective_from']} ~ ${r['effective_to'] ?? ''}'),
            Col(t.fcdColStatus, (r) => r['status'], cell: (r) => StatusBadge('${r['status']}', tone: r['status'] == 'ACTIVE' ? Tone.ok : Tone.info)),
            Col(t.fcdColAuthor, (r) => empName(r['authored_by'])),
            Col(t.fcdColApprover, (r) => r['approved_by'] == null ? '' : empName(r['approved_by'])),
            jc('SHA-256', 'sha256', fmt: short),
            jc(t.fcdColSource, 'source'),
          ], actions: (r) => [
            if ((r['status'] == 'DRAFT' || r['status'] == 'PENDING_APPROVAL') && r['authored_by'] != context.me && context.hasRole(['AUDITOR', 'EXEC']))
              TextButton(onPressed: () => act(context, () => api.approveRuleSet('${r['version']}', name: r['name'] as String?), ok: (x) => t.fcdRulesetApproved('${x['version']}', '${x['status']}'), then: () => setState(() => _v++)), child: Text(t.fcdFourEyesApprove)),
          ]),
        ),
      ),
    ]);
  }
}

class FcdCardsPage extends StatelessWidget {
  const FcdCardsPage({super.key});
  @override
  Widget build(BuildContext context) {
    final t = context.l10n;
    return PageScaffold(title: t.fcdCardsTitle, children: [
      Loader<List<Json>>(
        load: () => context.api.fcd.cards(),
        builder: (context, rows, _) => Section(
          title: t.fcdCardsSection,
          child: DataTableView<Json>(rows: rows, columns: [
            jc(t.fcdColCardCompany, 'card_company'),
            jc(t.fcdColNo, 'masked_no', fmt: safeMasked),
            jc(t.fcdColAlias, 'alias'),
            jc(t.fcdColType, 'card_type', fmt: (v) => lbl(fcdCardTypeLabel, v)),
            Col(t.fcdColHolder, (c) => empName(c['holder_employee_id'])),
            jc(t.fcdColDept, 'dept'),
            jc(t.fcdColLimitTxn, 'limit_per_txn', fmt: fmtMoney, numeric: true),
            jc(t.fcdColLimitDaily, 'limit_daily', fmt: fmtMoney, numeric: true),
            jc(t.fcdColLimitMonthly, 'limit_monthly', fmt: fmtMoney, numeric: true),
            jc(t.fcdColStatus, 'status'),
            Col(t.fcdSuspension, (c) => c['deactivation_flag'] == true ? t.fcdDeactivationYes('${c['deactivation_reason'] ?? ''}') : ''),
          ]),
        ),
      ),
    ]);
  }
}

/// 가져오기 배치 목록 CSV(erp-web FcdImportsPage 내보내기와 같은 칸). 칸 이름은 현재 화면 언어(묶음 AB 에서 getter 로, ko 는 예전과 같음)
List<String> get fcdImportCsvHeader {
  final t = AppLocale.strings;
  return ['id', t.fcdColFile, t.fcdColChannel, t.fcdColStatus, t.fcdColFormat, t.fcdColEncoding, t.fcdColRows, t.fcdColErrors, t.fcdColProfile, t.fcdColUploaded];
}

List<Object?> fcdImportCsvRow(Json b) => [
      b['id'], b['filename'], b['channel'], lbl(fcdBatchStatusLabel, b['status']), b['file_kind'], b['detected_encoding'],
      b['rows_total'], b['rows_error'], b['profile_code'], b['uploaded_at'],
    ];
