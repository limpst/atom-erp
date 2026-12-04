import 'dart:convert';

import 'package:material_ui/material_ui.dart';

import '../../api/labels.dart';
import '../../l10n/l10n.dart';
import '../../widgets/common.dart';
import '../../widgets/data_table_view.dart';
import '../../widgets/line_chart.dart';
import '../../widgets/loader.dart';
import '../../widgets/pickers.dart';
import '../projects/projects_page.dart' show ledgerTable;
import 'cst_fx_account_api.dart';
import 'cst_fx_account_page.dart' show showFxCloseRateMissingDialog;

String ymKey(String ym) => ym.replaceAll('-', '');
String ymLabel(Object? k) {
  final s = '$k';
  return s.length == 6 ? '${s.substring(0, 4)}-${s.substring(4)}' : s;
}

String prevMonth() {
  final n = DateTime.now();
  final d = DateTime(n.year, n.month - 1, 1);
  return '${d.year}-${d.month.toString().padLeft(2, '0')}';
}

class CstPeriodsPage extends StatefulWidget {
  const CstPeriodsPage({super.key});
  @override
  State<CstPeriodsPage> createState() => _CstPeriodsPageState();
}

class _CstPeriodsPageState extends State<CstPeriodsPage> {
  String? _sel;
  int _v = 0;
  void _bump() => setState(() => _v++);

  Future<void> _close() async {
    final t = context.l10n;
    final f = await formDialog(context, t.cstPerCloseDialog, [FSpec('ym', t.cstPerMonthField, initial: prevMonth(), required: true)], submit: t.cstPerClose);
    if (f == null || !mounted) return;
    // 묶음 V: 외화 계약 통화에 말일 유효 환율이 없으면 409 CST-409-041 → 빠진 환율 목록 + "환율 입력" 화면 이동
    ProblemError? gate;
    await act<Json>(context, () async {
      try {
        return await context.api.cst.closePeriod(ymKey(f['ym']));
      } on ProblemError catch (e) {
        if (e.code == fxCloseRateMissingCode) gate = e;
        rethrow;
      }
    }, ok: (r) {
      final bl = ((r['blockers'] as List?) ?? const []).map((b) => lbl(coreCloseBlockerLabel, b)).join(' · ');
      return r['closed'] == true ? t.cstPerClosed(ymLabel(r['periodYm'])) : t.cstPerCloseBlocked(bl);
    }, then: _bump);
    final g = gate;
    if (g != null && mounted) await showFxCloseRateMissingDialog(context, g);
  }

  Future<void> _reopen(String k) async {
    final t = context.l10n;
    final f = await formDialog(context, t.cstPerReopenDialog(ymLabel(k)), [FSpec('reason', t.cstPerReason, required: true, kind: FKind.multiline)], submit: t.cstPerReopen);
    if (f == null || !mounted) return;
    await act(context, () => context.api.cst.reopenPeriod(k, f['reason']), ok: (r) => '${ymLabel(r['periodYm'])} → ${lbl(corePeriodStatusLabel, r['status'])}', then: _bump);
  }

  @override
  Widget build(BuildContext context) {
    final t = context.l10n;
    return PageScaffold(title: t.cstPerTitle, actions: [
      if (context.hasRole(['ADMIN'])) FilledButton(onPressed: _close, child: Text(t.cstPerCloseBtn)),
    ], children: [
      Banner2(t.cstPerBanner),
      Loader<List<Json>>(
        deps: [_v],
        load: () => context.api.cst.periods(),
        builder: (context, rows, _) => Section(
          title: t.cstPerListTitle,
          child: DataTableView<Json>(rows: rows, onTap: (p) => setState(() => _sel = '${p['period_ym']}'), columns: [
            Col(t.cstPerColMonth, (p) => p['period_ym'], text: (p) => ymLabel(p['period_ym'])),
            Col(t.cstPerColStatus, (p) => p['status'], cell: (p) => StatusBadge(lbl(corePeriodStatusLabel, p['status']), tone: p['status'] == 'CLOSED' ? Tone.ok : Tone.info)),
            jc(t.cstPerColHrqClosed, 'hrq_closed_at', fmt: fmtDateTime),
            Col(t.cstPerColRecon, (p) => p['recon_status'], cell: (p) => p['recon_status'] == null
                ? const Text('—')
                : StatusBadge('${p['recon_status']}', tone: p['recon_status'] == 'MATCHED' ? Tone.ok : Tone.danger)),
            jc(t.cstPerColHrqMandays, 'hrq_total_mandays', fmt: fmtNum, numeric: true),
            jc(t.cstPerColCstMandays, 'cst_total_mandays', fmt: fmtNum, numeric: true),
            jc(t.cstPerColDiff, 'diff_mandays', fmt: fmtNum, numeric: true),
            Col(t.cstPerColCloseReopen, (p) => p['closed_at'], text: (p) => '${fmtDateTime(p['closed_at'])} / ${fmtDateTime(p['reopened_at'])} ${p['reopen_reason'] ?? ''}'),
          ], actions: (p) => [
            if (p['status'] == 'CLOSED' && context.hasRole(['SYSADMIN'])) TextButton(onPressed: () => _reopen('${p['period_ym']}'), child: Text(t.cstPerReopen)),
          ]),
        ),
      ),
      if (_sel != null)
        Loader<List<Json>>(
          deps: [_sel, _v],
          load: () => context.api.cst.reconciliations(_sel!),
          builder: (context, rs, _) => Section(
            title: t.cstPerReconDetail(ymLabel(_sel)),
            child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
              for (final r in rs) ...[
                KvList({t.cstPerColStatus: r['status'], 'HRQ': fmtNum(r['hrq_total_mandays']), 'CST': fmtNum(r['cst_total_mandays']), t.cstPerColDiff: fmtNum(r['diff_mandays']), t.cstPerTime: fmtDateTime(r['created_at'])}),
                DataTableView<Json>(searchable: false, rows: _diffs(r['detail']), empty: t.cstPerNoDiff, columns: [
                  Col(t.cstPerColProject, (d) => short(d['projectId'])),
                  Col(t.cstPerColEngineer, (d) => short(d['employeeId'])),
                  jc(t.cstPerColGrade, 'grade'),
                  jc(t.cstPerColWork, 'workType'),
                  // 서버 detail.diffs 키 = hrqMandays · cstMandays (ReconciliationService)
                  jc('HRQ', 'hrqMandays', fmt: fmtNum, numeric: true),
                  jc('CST', 'cstMandays', fmt: fmtNum, numeric: true),
                  jc(t.cstPerColDiff, 'diff', fmt: fmtNum, numeric: true),
                ]),
              ],
              if (rs.isEmpty) Text(t.cstPerNoRecon),
            ]),
          ),
        ),
    ]);
  }

  static List<Json> _diffs(Object? detail) {
    try {
      return asList(asJson(detail is String ? jsonDecode(detail) : detail)['diffs']);
    } catch (_) {
      return const [];
    }
  }
}

class CostLedgerPage extends StatefulWidget {
  const CostLedgerPage({super.key});
  @override
  State<CostLedgerPage> createState() => _CostLedgerPageState();
}

class _CostLedgerPageState extends State<CostLedgerPage> {
  String? _pid;
  String? _from, _to;
  final _fromC = TextEditingController(), _toC = TextEditingController();

  @override
  void dispose() {
    _fromC.dispose();
    _toC.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final canEvm = context.hasRole(['EXEC', 'PM', 'ADMIN', 'FIN']);
    final t = context.l10n;
    return PageScaffold(title: t.cstLedTitle, actions: [
      ProjectPicker(value: _pid, onChanged: (v) => setState(() => _pid = v)),
      SizedBox(width: 130, child: TextField(controller: _fromC, decoration: const InputDecoration(isDense: true, labelText: 'from', hintText: 'yyyy-MM-dd'))),
      SizedBox(width: 130, child: TextField(controller: _toC, decoration: const InputDecoration(isDense: true, labelText: 'to', hintText: 'yyyy-MM-dd'))),
      OutlinedButton(onPressed: () => setState(() {
            _from = _fromC.text.trim();
            _to = _toC.text.trim();
          }), child: Text(t.cstLedQuery)),
    ], children: [
      if (_pid != null) ...[
        if (canEvm)
          Loader<List<Json>>(
            deps: [_pid],
            load: () => context.api.cst.evmSnapshots(_pid!),
            builder: (context, snaps, _) => Section(
              title: t.cstLedEvmTrend('${snaps.length}'),
              child: snaps.isEmpty
                  ? Text(t.cstLedNoSnapshots)
                  : Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
                      LineChart(
                        yTitle: t.cstLedYWon,
                        xLabels: [for (final s in snaps) '${s['asOf']}'.substring(5)],
                        series: [
                          Series(t.cstLedPv, [for (final s in snaps) s['pv'] as num?], Colors.blue),
                          Series(t.cstLedEv, [for (final s in snaps) s['ev'] as num?], Colors.green),
                          Series(t.cstLedAc, [for (final s in snaps) (s['ac'] ?? s['acStd']) as num?], Colors.red),
                        ],
                      ),
                      LineChart(
                        height: 140,
                        yTitle: t.cstLedYIndex,
                        xLabels: [for (final s in snaps) '${s['asOf']}'.substring(5)],
                        series: [
                          Series('SPI', [for (final s in snaps) s['spi'] as num?], Colors.purple),
                          Series('CPI', [for (final s in snaps) (s['cpi'] ?? s['cpiStd']) as num?], Colors.orange),
                        ],
                      ),
                    ]),
            ),
          ),
        Loader<List<Json>>(
          deps: [_pid, _from, _to],
          load: () => context.api.cst.ledger(_pid!, from: (_from ?? '').isEmpty ? null : _from, to: (_to ?? '').isEmpty ? null : _to),
          builder: (context, rows, _) => Section(title: t.cstLedLedgerTitle, child: ledgerTable(rows)),
        ),
      ],
    ]);
  }
}
