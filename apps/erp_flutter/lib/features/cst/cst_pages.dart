import 'dart:convert';

import 'package:material_ui/material_ui.dart';

import '../../api/labels.dart';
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
    final f = await formDialog(context, '회계 마감 (ADMIN)', [FSpec('ym', '월(yyyy-MM)', initial: prevMonth(), required: true)], submit: '마감');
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
      return r['closed'] == true ? '${ymLabel(r['periodYm'])} 마감' : '마감 불가 — $bl';
    }, then: _bump);
    final g = gate;
    if (g != null && mounted) await showFxCloseRateMissingDialog(context, g);
  }

  Future<void> _reopen(String k) async {
    final f = await formDialog(context, '회계 재오픈 (SYSADMIN · 사유 필수) — ${ymLabel(k)}', [const FSpec('reason', '사유', required: true, kind: FKind.multiline)], submit: '재오픈');
    if (f == null || !mounted) return;
    await act(context, () => context.api.cst.reopenPeriod(k, f['reason']), ok: (r) => '${ymLabel(r['periodYm'])} → ${lbl(corePeriodStatusLabel, r['status'])}', then: _bump);
  }

  @override
  Widget build(BuildContext context) => PageScaffold(title: '원가 회계기간 (CST)', actions: [
        if (context.hasRole(['ADMIN'])) FilledButton(onPressed: _close, child: const Text('회계 마감')),
      ], children: [
        const Banner2('마감 조건: HRQ 월 마감 수신 + HRQ↔CST 인·일 대사 MATCHED. 마감한 달에 들어오는 원가는 다음 열린 달로 넘어갑니다.'),
        Loader<List<Json>>(
          deps: [_v],
          load: () => context.api.cst.periods(),
          builder: (context, rows, _) => Section(
            title: '회계기간 · 대사 결과',
            child: DataTableView<Json>(rows: rows, onTap: (p) => setState(() => _sel = '${p['period_ym']}'), columns: [
              Col('월', (p) => p['period_ym'], text: (p) => ymLabel(p['period_ym'])),
              Col('상태', (p) => p['status'], cell: (p) => StatusBadge(lbl(corePeriodStatusLabel, p['status']), tone: p['status'] == 'CLOSED' ? Tone.ok : Tone.info)),
              jc('HRQ 마감 수신', 'hrq_closed_at', fmt: fmtDateTime),
              Col('대사', (p) => p['recon_status'], cell: (p) => p['recon_status'] == null
                  ? const Text('—')
                  : StatusBadge('${p['recon_status']}', tone: p['recon_status'] == 'MATCHED' ? Tone.ok : Tone.danger)),
              jc('HRQ 인·일', 'hrq_total_mandays', fmt: fmtNum, numeric: true),
              jc('CST 인·일', 'cst_total_mandays', fmt: fmtNum, numeric: true),
              jc('차이', 'diff_mandays', fmt: fmtNum, numeric: true),
              Col('마감 / 재오픈', (p) => p['closed_at'], text: (p) => '${fmtDateTime(p['closed_at'])} / ${fmtDateTime(p['reopened_at'])} ${p['reopen_reason'] ?? ''}'),
            ], actions: (p) => [
              if (p['status'] == 'CLOSED' && context.hasRole(['SYSADMIN'])) TextButton(onPressed: () => _reopen('${p['period_ym']}'), child: const Text('재오픈')),
            ]),
          ),
        ),
        if (_sel != null)
          Loader<List<Json>>(
            deps: [_sel, _v],
            load: () => context.api.cst.reconciliations(_sel!),
            builder: (context, rs, _) => Section(
              title: '${ymLabel(_sel)} 대사 상세',
              child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
                for (final r in rs) ...[
                  KvList({'상태': r['status'], 'HRQ': fmtNum(r['hrq_total_mandays']), 'CST': fmtNum(r['cst_total_mandays']), '차이': fmtNum(r['diff_mandays']), '시각': fmtDateTime(r['created_at'])}),
                  DataTableView<Json>(searchable: false, rows: _diffs(r['detail']), empty: '차이 없음', columns: [
                    Col('프로젝트', (d) => short(d['projectId'])),
                    Col('기술자', (d) => short(d['employeeId'])),
                    jc('등급', 'grade'),
                    jc('업무', 'workType'),
                    // 서버 detail.diffs 키 = hrqMandays · cstMandays (ReconciliationService)
                    jc('HRQ', 'hrqMandays', fmt: fmtNum, numeric: true),
                    jc('CST', 'cstMandays', fmt: fmtNum, numeric: true),
                    jc('차이', 'diff', fmt: fmtNum, numeric: true),
                  ]),
                ],
                if (rs.isEmpty) const Text('대사 결과 없음'),
              ]),
            ),
          ),
      ]);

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
    return PageScaffold(title: '원가 원장 · EVM', actions: [
      ProjectPicker(value: _pid, onChanged: (v) => setState(() => _pid = v)),
      SizedBox(width: 130, child: TextField(controller: _fromC, decoration: const InputDecoration(isDense: true, labelText: 'from', hintText: 'yyyy-MM-dd'))),
      SizedBox(width: 130, child: TextField(controller: _toC, decoration: const InputDecoration(isDense: true, labelText: 'to', hintText: 'yyyy-MM-dd'))),
      OutlinedButton(onPressed: () => setState(() {
            _from = _fromC.text.trim();
            _to = _toC.text.trim();
          }), child: const Text('조회')),
    ], children: [
      if (_pid != null) ...[
        if (canEvm)
          Loader<List<Json>>(
            deps: [_pid],
            load: () => context.api.cst.evmSnapshots(_pid!),
            builder: (context, snaps, _) => Section(
              title: 'EVM 추이 (일별 스냅샷 ${snaps.length})',
              child: snaps.isEmpty
                  ? const Text('스냅샷 없음')
                  : Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
                      LineChart(
                        yTitle: '원',
                        xLabels: [for (final s in snaps) '${s['asOf']}'.substring(5)],
                        series: [
                          Series('PV 계획가치', [for (final s in snaps) s['pv'] as num?], Colors.blue),
                          Series('EV 획득가치', [for (final s in snaps) s['ev'] as num?], Colors.green),
                          Series('AC 실제원가', [for (final s in snaps) (s['ac'] ?? s['acStd']) as num?], Colors.red),
                        ],
                      ),
                      LineChart(
                        height: 140,
                        yTitle: '지수',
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
          builder: (context, rows, _) => Section(title: '원가 원장 (append-only · 정정은 역분개 + 새 줄)', child: ledgerTable(rows)),
        ),
      ],
    ]);
  }
}
