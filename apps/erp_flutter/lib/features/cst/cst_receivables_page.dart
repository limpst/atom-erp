import 'dart:typed_data';

import 'package:material_ui/material_ui.dart';

import '../../api/http_client.dart' show newIdempotencyKey;
import '../../l10n/l10n.dart';
import '../../widgets/common.dart';
import '../../widgets/csv_export.dart';
import '../../widgets/data_table_view.dart';
import '../../widgets/download.dart';
import '../../widgets/loader.dart';
import '../../widgets/role_gate.dart';
import 'cst_billing_api.dart';

typedef StatementPicker = Future<(String, Uint8List)?> Function();

Future<(String, Uint8List)?> pickStatementFile() => pickFile(accept: '.csv,.xlsx,.xls,text/csv');

/// 역할 — erp-web CstReceivablesPage 와 같다(서버도 같은 역할로 막는다)
const cstReceivableReadRoles = ['EXEC', 'ADMIN', 'FIN', 'AUDITOR'];

/// CST › 미수 현황 · 통장 대사 (/cst/receivables, docs/CST_BILLING_COLLECTION_DESIGN.md §10, 2026-12-03 묶음 T).
/// - 기준일(asOf)은 화면이 정한다. 서버의 "오늘" 을 쓰지 않아 같은 기준일이면 같은 숫자가 나온다.
/// - 짝 제안 · 명세 업로드 · 출금 계정 확정 = FIN. 제안 확정 · 반려 = EXEC · ADMIN(제안자 본인 제외 — 서버가 목록에서 뺀다).
/// - 통장 명세 업로드는 미리보기(기기에서만 읽음) → 확정(서버 전송) 두 단계.
class CstReceivablesPage extends StatefulWidget {
  const CstReceivablesPage({super.key, this.pickStatement = pickStatementFile, this.initialAsOf});
  final StatementPicker pickStatement;
  final String? initialAsOf;
  @override
  State<CstReceivablesPage> createState() => _CstReceivablesPageState();
}

class _CstReceivablesPageState extends State<CstReceivablesPage> {
  late String _asOf;
  late final TextEditingController _asOfC;
  int _v = 0; // 미수 · aging · 후보 · 제안 · 통장 줄 다시 읽기
  int _minScore = 60;
  late String _from;
  late final TextEditingController _fromC;
  bool _onlyOpen = true;
  final _acctC = TextEditingController();
  final _pick = <String, String>{};

  // 업로드: 고른 파일 → 미리보기 → 확정
  (String, Uint8List)? _file;
  StatementPreview? _preview;
  String? _uploadKey;
  String? _uploadMsg;
  Json? _result;
  bool _busy = false;

  CstBillingApi get _api => context.cstBilling;
  void _bump() => setState(() => _v++);

  @override
  void initState() {
    super.initState();
    _asOf = widget.initialAsOf ?? lastDayOfPrevMonth();
    _asOfC = TextEditingController(text: _asOf);
    _from = firstDayOfMonth(_asOf);
    _fromC = TextEditingController(text: _from);
  }

  @override
  void dispose() {
    _asOfC.dispose();
    _fromC.dispose();
    _acctC.dispose();
    super.dispose();
  }

  void _applyAsOf() {
    final s = _asOfC.text.trim();
    if (!isIsoDate(s)) return;
    setState(() => _asOf = s);
  }

  @override
  Widget build(BuildContext context) {
    final t = context.l10n;
    final canPropose = context.hasRole(['FIN']);
    final canConfirm = context.hasRole(['EXEC', 'ADMIN']);
    return RoleGate(
      roles: cstReceivableReadRoles,
      what: t.cstRcvWhat,
      child: PageScaffold(
        title: t.cstRcvTitle,
        actions: [
          SizedBox(
            width: 150,
            child: TextField(
              key: const ValueKey('cst-asof'),
              controller: _asOfC,
              decoration: InputDecoration(isDense: true, labelText: t.cstAsOf, hintText: 'yyyy-MM-dd'),
              onSubmitted: (_) => _applyAsOf(),
            ),
          ),
          OutlinedButton(key: const ValueKey('cst-asof-apply'), onPressed: _applyAsOf, child: Text(t.cstApply)),
        ],
        children: [
          Banner2(t.cstRcvBanner(_asOf), key: const ValueKey('cst-asof-banner')),
          Loader<List<Json>>(deps: [_asOf, _v], load: () => _api.aging(_asOf), builder: (context, rows, _) => _aging(context, rows)),
          Loader<List<Json>>(deps: [_asOf, _v], load: () => _api.openItems(_asOf), builder: (context, rows, _) => _openItems(context, rows)),
          if (canConfirm) Loader<List<Json>>(deps: [_v], load: () => _api.pendingProposals(), builder: (context, rows, _) => _pending(context, rows)),
          if (canPropose) _candidatesSection(context),
          if (canPropose) _uploadSection(context),
          _bankLinesSection(context, canPropose),
        ],
      ),
    );
  }

  // ---------------------------------------------------------------- aging
  Widget _aging(BuildContext context, List<Json> rows) {
    final t = context.l10n;
    final (total, overdue, count) = agingTotals(rows);
    final bars = agingBars(rows);
    return Section(
      title: t.cstRcvAgingTitle,
      child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
        Wrap(spacing: 8, runSpacing: 8, children: [
          Kpi(t.cstRcvKpiTotal, fmtEok(t, total), key: const ValueKey('kpi-total')),
          Kpi(t.cstRcvKpiOverdue, fmtEok(t, overdue), tone: overdue > 0 ? Tone.danger : Tone.ok, key: const ValueKey('kpi-overdue')),
          Kpi(t.cstRcvKpiCount, fmtMoney(count)),
        ]),
        const SizedBox(height: 8),
        DataTableView<AgingBar>(
          tableKey: const ValueKey('aging-table'),
          searchable: false,
          rows: bars,
          columns: [
            Col(t.cstColBucket, (b) => b.bucket, text: (b) => agingLabel(t, b.bucket)),
            Col(t.cstColCount, (b) => b.count, text: (b) => fmtMoney(b.count), numeric: true),
            Col(t.cstColOpenKrw, (b) => b.openKrw, text: (b) => fmtMoney(b.openKrw), numeric: true),
            Col(t.cstColBar, (b) => b.pct, cell: (b) => Semantics(
                  label: '${agingLabel(t, b.bucket)} ${b.pct}%',
                  child: Container(
                    height: 12,
                    width: b.pct == 0 ? 0 : (b.pct * 1.6).clamp(2, 160).toDouble(),
                    color: isOverdueBucket(b.bucket) ? Theme.of(context).colorScheme.error : Theme.of(context).colorScheme.primary,
                  ),
                )),
          ],
        ),
      ]),
    );
  }

  // ---------------------------------------------------------------- 청구서 미수 목록
  Widget _openItems(BuildContext context, List<Json> rows) {
    final t = context.l10n;
    final header = [t.cstColClient, t.cstColInvoiceNo, t.cstColIssueDate, t.cstColTotal, t.cstColAllocated, t.cstColOpen, t.cstColAge, t.cstColBucket];
    return Section(
      title: t.cstRcvOpenTitle('${rows.length}'),
      actions: [
        OutlinedButton(
          key: const ValueKey('open-items-csv'),
          onPressed: rows.isEmpty
              ? null
              : () => exportCsv(context, 'cst-open-items-$_asOf.csv', header, [
                    for (final r in rows)
                      [r['clientName'], r['invoiceNo'], r['issueDate'], r['totalKrw'], r['allocatedKrw'], r['openKrw'], r['ageDays'], agingLabel(t, r['bucket'])],
                  ]),
          child: Text(t.cstCsvExport),
        ),
      ],
      child: DataTableView<Json>(tableKey: const ValueKey('open-items'), rows: rows, columns: [
        jc(t.cstColClient, 'clientName'),
        jc(t.cstColInvoiceNo, 'invoiceNo'),
        jc(t.cstColIssueDate, 'issueDate'),
        jc(t.cstColTotal, 'totalKrw', fmt: fmtMoney, numeric: true),
        jc(t.cstColAllocated, 'allocatedKrw', fmt: fmtMoney, numeric: true),
        jc(t.cstColOpen, 'openKrw', fmt: fmtMoney, numeric: true),
        jc(t.cstColAge, 'ageDays', numeric: true),
        Col(t.cstColBucket, (r) => r['bucket'], cell: (r) {
          final age = (r['ageDays'] as num?) ?? 0;
          return StatusBadge(agingLabel(t, r['bucket']), tone: age > 90 ? Tone.danger : (age > 30 ? Tone.warn : Tone.info));
        }),
      ]),
    );
  }

  // ---------------------------------------------------------------- 확정 대기 제안(EXEC · ADMIN)
  Widget _pending(BuildContext context, List<Json> rows) {
    final t = context.l10n;
    return Section(
      title: t.cstRcvPendingTitle('${rows.length}'),
      child: DataTableView<Json>(
        tableKey: const ValueKey('pending'),
        searchable: false,
        rows: rows,
        empty: t.cstRcvPendingEmpty,
        columns: [
          Col(t.cstColScore, (p) => p['matchScore'], cell: (p) => StatusBadge('${p['matchScore']}', tone: ((p['matchScore'] as num?) ?? 0) >= 90 ? Tone.ok : Tone.warn)),
          Col(t.cstColClientInvoice, (p) => '${p['clientName']} · ${p['invoiceNo']}'),
          jc(t.cstColValueDate, 'valueDate'),
          jc(t.cstColAllocAmount, 'amountKrw', fmt: fmtMoney, numeric: true),
        ],
        actions: (p) => [
          FilledButton(
            key: ValueKey('confirm-${p['invoiceNo']}'),
            onPressed: () => actOr409(context, () => _api.confirmProposal('${p['proposalId']}'), ok: (_) => t.cstRcvConfirmed, then: _bump, reload: _bump),
            child: Text(t.cstRcvConfirm),
          ),
          const SizedBox(width: 4),
          OutlinedButton(
            key: ValueKey('reject-${p['invoiceNo']}'),
            onPressed: () async {
              final f = await formDialog(context, '${t.cstRcvReject} — ${p['clientName']} · ${p['invoiceNo']}', [FSpec('reason', t.cstRcvRejectReason, required: true, kind: FKind.multiline)],
                  submit: t.cstRcvReject);
              if (f == null || !context.mounted) return;
              await actOr409(context, () => _api.rejectProposal('${p['proposalId']}', '${f['reason']}'), ok: (_) => t.cstRcvRejected, then: _bump, reload: _bump);
            },
            child: Text(t.cstRcvReject),
          ),
        ],
      ),
    );
  }

  // ---------------------------------------------------------------- 짝 후보 · 제안(FIN)
  Widget _candidatesSection(BuildContext context) {
    final t = context.l10n;
    return Section(
      title: t.cstRcvCandTitle,
      actions: [
        SizedBox(
          width: 110,
          child: TextFormField(
            key: const ValueKey('min-score'),
            initialValue: '$_minScore',
            keyboardType: TextInputType.number,
            decoration: InputDecoration(isDense: true, labelText: t.cstRcvMinScore),
            onChanged: (v) {
              final n = int.tryParse(v.trim());
              if (n != null && n >= 0 && n <= 100) setState(() => _minScore = n);
            },
          ),
        ),
      ],
      child: Loader<List<Json>>(
        deps: [_asOf, _minScore, _v],
        load: () => _api.candidates(_asOf, _minScore),
        builder: (context, rows, _) => DataTableView<Json>(
          tableKey: const ValueKey('candidates'),
          rows: rows,
          empty: t.cstRcvCandEmpty,
          columns: [
            Col(t.cstColScore, (c) => c['score'], cell: (c) => Tooltip(
                  message: t.cstRcvScoreTip('${c['amountScore']}', '${c['nameScore']}', '${c['dateScore']}'),
                  child: StatusBadge('${c['score']}', tone: c['autoCandidate'] == true ? Tone.ok : (((c['score'] as num?) ?? 0) >= 70 ? Tone.warn : Tone.info)),
                )),
            Col(t.cstColClientInvoice, (c) => '${c['clientName']} · ${c['invoiceNo']}'),
            jc(t.cstColIssueDate, 'issueDate'),
            jc(t.cstColOpen, 'openKrw', fmt: fmtMoney, numeric: true),
            jc(t.cstColPayer, 'payerText'),
            jc(t.cstColValueDate, 'valueDate'),
            jc(t.cstColRemaining, 'remainingKrw', fmt: fmtMoney, numeric: true),
          ],
          actions: (c) => [
            OutlinedButton(
              key: ValueKey('propose-${c['invoiceNo']}'),
              onPressed: () {
                final open = (c['openKrw'] as num?) ?? 0, rem = (c['remainingKrw'] as num?) ?? 0;
                actOr409(context, () => _api.propose('${c['invoiceId']}', '${c['receiptId']}', open < rem ? open : rem),
                    ok: (p) => t.cstRcvProposed('${p['matchScore']}'), then: _bump, reload: _bump);
              },
              child: Text(t.cstRcvPropose),
            ),
          ],
        ),
      ),
    );
  }

  // ---------------------------------------------------------------- 통장 명세 올리기(FIN): 고르기 → 미리보기 → 확정
  Future<void> _pickFile() async {
    final t = context.l10n;
    final f = await widget.pickStatement();
    if (!mounted) return;
    if (f == null) {
      setState(() => _uploadMsg = t.cstUpPickUnsupported);
      return;
    }
    if (f.$2.length > statementMaxBytes) {
      setState(() {
        _file = null;
        _preview = null;
        _uploadMsg = t.cstUpTooBig;
      });
      return;
    }
    setState(() {
      _file = f;
      _preview = previewStatement(f.$1, f.$2);
      _uploadKey = newIdempotencyKey(); // 미리보기 1번에 키 1개 — 확정을 다시 눌러도 서버가 한 번만 처리
      _uploadMsg = null;
      _result = null;
    });
  }

  void _discard() => setState(() {
        _file = null;
        _preview = null;
        _uploadKey = null;
      });

  Future<void> _confirmUpload() async {
    final t = context.l10n;
    final f = _file;
    final acct = _acctC.text.trim();
    if (f == null) return;
    if (acct.isEmpty) {
      setState(() => _uploadMsg = t.cstUpAccountRequired);
      return;
    }
    setState(() => _busy = true);
    final r = await act(context, () => _api.uploadStatement(f.$1, f.$2, acct, idempotencyKey: _uploadKey),
        ok: (r) => t.cstUpDone('${r['linesStored']}', '${r['registered']}', '${r['replayed']}'));
    if (!mounted) return;
    setState(() {
      _busy = false;
      if (r != null) {
        _result = r;
        _file = null;
        _preview = null;
        _uploadKey = null;
        _v++;
      }
    });
  }

  Widget _uploadSection(BuildContext context) {
    final t = context.l10n;
    final p = _preview, f = _file, r = _result;
    return Section(
      title: t.cstUpTitle,
      child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
        Text(t.cstUpNote, style: Theme.of(context).textTheme.bodySmall),
        const SizedBox(height: 8),
        Wrap(spacing: 8, runSpacing: 8, crossAxisAlignment: WrapCrossAlignment.center, children: [
          SizedBox(
            width: 220,
            child: TextField(
              key: const ValueKey('cst-up-account'),
              controller: _acctC,
              maxLength: 40,
              onChanged: (_) => setState(() {}),
              decoration: InputDecoration(isDense: true, labelText: t.cstUpAccount, hintText: t.cstUpAccountHint, counterText: ''),
            ),
          ),
          OutlinedButton(key: const ValueKey('cst-up-pick'), onPressed: _busy ? null : _pickFile, child: Text(t.cstUpPick)),
        ]),
        if (_uploadMsg != null)
          Semantics(liveRegion: true, child: Padding(padding: const EdgeInsets.only(top: 8), child: Text(_uploadMsg!, key: const ValueKey('cst-up-msg')))),
        if (p != null && f != null) ...[
          const SizedBox(height: 12),
          Container(
            key: const ValueKey('cst-up-preview'),
            padding: const EdgeInsets.all(8),
            decoration: BoxDecoration(border: Border.all(color: Theme.of(context).colorScheme.outlineVariant), borderRadius: BorderRadius.circular(6)),
            child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
              Text(t.cstUpPreviewTitle(f.$1, fmtBytes(f.$2.length), _acctC.text.trim().isEmpty ? '—' : _acctC.text.trim()),
                  style: Theme.of(context).textTheme.titleSmall),
              const SizedBox(height: 4),
              Text(p.kind != 'CSV' ? t.cstUpPreviewXlsx : (p.utf8Ok ? t.cstUpPreviewCsv('${p.rows.length}') : t.cstUpPreviewNotUtf8)),
              if (p.rows.isNotEmpty) ...[
                const SizedBox(height: 8),
                DataTableView<List<String>>(
                  tableKey: const ValueKey('cst-up-preview-table'),
                  searchable: false,
                  rows: p.rows,
                  columns: [
                    for (var i = 0; i < p.rows.map((r) => r.length).reduce((a, b) => a > b ? a : b); i++)
                      Col<List<String>>('${i + 1}', (r) => i < r.length ? r[i] : null),
                  ],
                ),
              ],
              const SizedBox(height: 8),
              Wrap(spacing: 8, children: [
                FilledButton(
                  key: const ValueKey('cst-up-confirm'),
                  onPressed: _busy || _acctC.text.trim().isEmpty ? null : _confirmUpload,
                  child: Text(t.cstUpConfirm),
                ),
                TextButton(key: const ValueKey('cst-up-discard'), onPressed: _busy ? null : _discard, child: Text(t.cstUpDiscard)),
              ]),
              if (_acctC.text.trim().isEmpty) Text(t.cstUpAccountRequired, style: TextStyle(color: toneColor(context, Tone.warn))),
            ]),
          ),
        ],
        if (r != null) ...[
          const SizedBox(height: 12),
          _uploadResult(context, r),
        ],
      ]),
    );
  }

  Widget _uploadResult(BuildContext context, Json r) {
    final t = context.l10n;
    final review = ((r['suggested'] as num?) ?? 0) + ((r['unclassified'] as num?) ?? 0);
    final mismatch = [for (final x in (r['balanceMismatchRows'] as List? ?? const [])) '$x'];
    return Column(key: const ValueKey('cst-up-result'), crossAxisAlignment: CrossAxisAlignment.stretch, children: [
      Wrap(spacing: 8, runSpacing: 8, children: [
        Kpi(t.cstUpRows, fmtMoney(r['rowsTotal'])),
        Kpi(t.cstUpInflow, '${r['inflowLines']} · ${r['registered']}', tone: Tone.ok),
        Kpi(t.cstUpOutflow, fmtMoney(r['outflowLines'])),
        Kpi(t.cstUpAuto, fmtMoney(r['autoClassified'])),
        Kpi(t.cstUpNeedsReview, fmtMoney(review), tone: review > 0 ? Tone.warn : Tone.ok),
      ]),
      const SizedBox(height: 4),
      Text(t.cstUpMeta('${r['kind']}', '${r['encoding']}', '${r['headerRow']}', '${r['replayed']}', '${r['skipped']}'),
          style: Theme.of(context).textTheme.bodySmall),
      if (mismatch.isNotEmpty)
        Banner2(t.cstUpMismatch('${mismatch.length}', mismatch.take(10).join(', ') + (mismatch.length > 10 ? ' …' : '')), tone: Tone.warn),
      for (final w in (r['warnings'] as List? ?? const [])) Banner2('$w'),
    ]);
  }

  // ---------------------------------------------------------------- 통장 출금 계정 확정(읽기 = 조회 역할, 확정 = FIN)
  Future<void> _forceClassify(Json l, List<String> accounts) async {
    final t = context.l10n;
    final f = await formDialog(
      context,
      t.cstBlForceTitle('${l['memoText']}'),
      [
        FSpec('acct', t.cstBlPickAcct, kind: FKind.select, options: {for (final a in accounts) a: a}, initial: accounts.contains(l['confirmedAcct']) ? l['confirmedAcct'] : null),
        FSpec('reason', t.cstBlForceReason, kind: FKind.multiline, required: true),
      ],
      submit: t.cstBlForceSubmit,
      note: t.cstBlForceNote('${l['confirmedAcct'] ?? '—'}'),
    );
    if (f == null || !mounted || f['acct'] == null) return;
    await actOr409(context, () => _api.classifyLine('${l['id']}', '${f['acct']}', force: true, reason: '${f['reason']}'),
        ok: (r) => t.cstBlConfirmed('${r['confirmedAcct']}'), then: _bump, reload: _bump);
  }

  void _applyFrom() {
    final s = _fromC.text.trim();
    if (isIsoDate(s)) setState(() => _from = s);
  }

  Widget _bankLinesSection(BuildContext context, bool canClassify) {
    final t = context.l10n;
    return Section(
      title: t.cstBlTitle,
      child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
        Text(t.cstBlNote, style: Theme.of(context).textTheme.bodySmall),
        const SizedBox(height: 8),
        Wrap(spacing: 12, runSpacing: 8, crossAxisAlignment: WrapCrossAlignment.center, children: [
          SizedBox(
            width: 150,
            child: TextField(
              key: const ValueKey('bl-from'),
              controller: _fromC,
              decoration: InputDecoration(isDense: true, labelText: t.cstBlFrom, hintText: 'yyyy-MM-dd'),
              onSubmitted: (_) => _applyFrom(),
            ),
          ),
          OutlinedButton(onPressed: _applyFrom, child: Text(t.cstApply)),
          Text('~ $_asOf (${t.cstAsOf})'),
          Row(mainAxisSize: MainAxisSize.min, children: [
            Checkbox(key: const ValueKey('bl-only-open'), value: _onlyOpen, onChanged: (v) => setState(() => _onlyOpen = v ?? true)),
            Flexible(child: Text(t.cstBlOnlyOpen)),
          ]),
        ]),
        const SizedBox(height: 8),
        Loader<(List<Json>, List<String>)>(
          deps: [_from, _asOf, _onlyOpen, _v],
          load: () async => (
            await _api.bankLines(_from, _asOf, unclassifiedOnly: _onlyOpen, direction: 'OUT'),
            canClassify ? await _api.bankLineAccounts() : const <String>[],
          ),
          builder: (context, data, _) {
            final (lines, accounts) = data;
            num sum = 0;
            for (final l in lines) {
              sum += (l['amountKrw'] as num?) ?? 0;
            }
            return Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
              Align(
                alignment: Alignment.centerLeft,
                child: StatusBadge(t.cstBlSummary('${lines.length}', fmtEok(t, sum)), tone: sum > 0 ? Tone.warn : Tone.ok),
              ),
              const SizedBox(height: 8),
              DataTableView<Json>(
                tableKey: const ValueKey('bank-lines'),
                rows: lines,
                empty: t.cstBlEmpty,
                columns: [
                  jc(t.cstColTxDate, 'valueDate'),
                  jc(t.cstColAccount, 'bankAccount'),
                  jc(t.cstColMemo, 'memoText'),
                  jc(t.cstColOutflow, 'amountKrw', fmt: fmtMoney, numeric: true),
                  Col(t.cstColSuggested, (l) => l['suggestedAcct'],
                      cell: (l) => l['suggestedAcct'] == null ? Text(t.cstBlNoSuggestion) : StatusBadge('${l['suggestedAcct']}', tone: Tone.info)),
                  Col(t.cstColConfirmedAcct, (l) => l['confirmedAcct'], text: (l) => '${l['confirmedAcct'] ?? t.cstBlUnconfirmed}'),
                ],
                actions: canClassify ? (l) => _lineActions(context, l, accounts) : null,
              ),
            ]);
          },
        ),
      ]),
    );
  }

  List<Widget> _lineActions(BuildContext context, Json l, List<String> accounts) {
    final t = context.l10n;
    final id = '${l['id']}';
    if (l['confirmedAcct'] != null) {
      return [OutlinedButton(key: ValueKey('bl-change-$id'), onPressed: () => _forceClassify(l, accounts), child: Text(t.cstBlChange))];
    }
    final suggested = l['suggestedAcct'] as String?;
    final cur = _pick[id] ?? (accounts.contains(suggested) ? suggested : null);
    return [
      SizedBox(
        width: 140,
        child: DropdownButton<String>(
          key: ValueKey('bl-acct-$id'),
          isExpanded: true,
          value: cur,
          hint: Text(t.cstBlPickAcct),
          items: [for (final a in accounts) DropdownMenuItem(value: a, child: Text(a, overflow: TextOverflow.ellipsis))],
          onChanged: (v) => setState(() {
            if (v == null) {
              _pick.remove(id);
            } else {
              _pick[id] = v;
            }
          }),
        ),
      ),
      const SizedBox(width: 4),
      FilledButton(
        key: ValueKey('bl-confirm-$id'),
        onPressed: cur == null
            ? null
            : () => actOr409(context, () => _api.classifyLine(id, cur), ok: (r) => t.cstBlConfirmed('${r['confirmedAcct']}'), then: _bump, reload: _bump),
        child: Text(t.cstRcvConfirm),
      ),
    ];
  }
}
