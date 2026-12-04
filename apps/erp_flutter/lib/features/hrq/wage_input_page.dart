import 'package:material_ui/material_ui.dart';

import '../../l10n/l10n.dart';
import '../../widgets/common.dart';
import '../../widgets/data_table_view.dart';
import '../../widgets/loader.dart';
import '../../widgets/role_gate.dart';
import 'hrq_input_api.dart';

/// 월 임금 입력(/hrq/wages, 2026-12-03 묶음 Q) — 표준사업장 최저임금 판정 자료. 조회 ADMIN · AUDITOR, 입력 ADMIN(인사)만.
/// 등록은 그 달 행이 없을 때만, 있으면 정정(사유 필수 · 새 revision · 이전 값은 이력에 남음).
/// 최저임금 적용 제외 인가자도 판정에 넣는다(인가 수만 따로 셈) — 인가면 인가 근거 필수.
class WageInputPage extends StatefulWidget {
  const WageInputPage({super.key, this.initialYm});
  final String? initialYm;
  @override
  State<WageInputPage> createState() => _WageInputPageState();
}

class _WageInputPageState extends State<WageInputPage> {
  late String _ym;
  int _v = 0;
  void _bump() => setState(() => _v++);

  HrqInputApi get _api => context.hrqInput;

  @override
  void initState() {
    super.initState();
    final q = widget.initialYm;
    _ym = q != null && RegExp(r'^\d{4}(0[1-9]|1[0-2])$').hasMatch(q) ? q : thisMonth();
  }

  @override
  Widget build(BuildContext context) {
    final canWrite = context.hasRole(['ADMIN']);
    final latest = thisMonth();
    final t = context.l10n;
    return RoleGate(
      roles: const ['ADMIN', 'AUDITOR'],
      what: t.hrqMonthlyWage,
      child: PageScaffold(
        title: t.hrqWageInput,
        actions: [
          TextButton(onPressed: () => context.go('/hrq/standard-workplace'), child: Text(t.hrqGoStandardWorkplace)),
          if (canWrite) TextButton(onPressed: () => context.go('/hrq/imports?kind=WAGE'), child: Text(t.hrqCsvUpload)),
        ],
        children: [
          Wrap(spacing: 8, runSpacing: 8, crossAxisAlignment: WrapCrossAlignment.center, children: [
            IconButton(
              tooltip: t.hrqPrevMonth,
              onPressed: () => setState(() => _ym = shiftYm(_ym, -1)),
              icon: const Icon(Icons.chevron_left),
            ),
            Semantics(liveRegion: true, child: Text(t.hrqWageYmFor(ymText(_ym)), key: const ValueKey('wage-ym'), style: Theme.of(context).textTheme.titleMedium)),
            IconButton(
              tooltip: t.hrqNextMonth,
              onPressed: _ym.compareTo(latest) >= 0 ? null : () => setState(() => _ym = shiftYm(_ym, 1)),
              icon: const Icon(Icons.chevron_right),
            ),
          ]),
          const SizedBox(height: 8),
          Loader<List<Json>>(
            deps: [_ym, _v],
            load: () => _api.wages(_ym),
            builder: (c, rows, _) {
              final missing = rows.where((r) => r['paidAmount'] == null).length;
              return Section(
                title: t.hrqWageSection(ymText(_ym), '${rows.length}', '$missing'),
                child: DataTableView<Json>(
                  rows: rows,
                  columns: [
                    Col(t.hrqEmpNo, (r) => r['empNo']),
                    Col(t.hrqMaskedName, (r) => r['maskedName']),
                    Col(t.hrqPaidAmount, (r) => r['paidAmount'], text: (r) => fmtMoney(r['paidAmount']), numeric: true),
                    Col(t.hrqPaidHours, (r) => r['paidHours'], text: (r) => fmtNum(r['paidHours'], 1), numeric: true),
                    Col(t.hrqHourlyWage, (r) => r['hourlyWage'], text: (r) => fmtMoney(r['hourlyWage']), numeric: true),
                    Col(t.hrqWageExempt, (r) => r['minWageExempt'] == true ? t.hrqExemptShort : ''),
                    Col('revision', (r) => r['revision'] ?? '', numeric: true),
                    Col(t.hrqUpdatedAt, (r) => r['updatedAt'], text: (r) => fmtDateTime(r['updatedAt'])),
                  ],
                  actions: (r) => [
                    if (canWrite && r['paidAmount'] == null)
                      TextButton(key: ValueKey('wage-register-${r['empNo']}'), onPressed: () => _register(r), child: Text(t.hrqRegister)),
                    if (canWrite && r['paidAmount'] != null)
                      TextButton(key: ValueKey('wage-correct-${r['empNo']}'), onPressed: () => _correct(r), child: Text(t.hrqCorrect)),
                    if (r['paidAmount'] != null) TextButton(onPressed: () => _history(r), child: Text(t.hrqHistory)),
                  ],
                ),
              );
            },
          ),
        ],
      ),
    );
  }

  List<FSpec> _fields(AppLocalizations t, Json? r, {bool reason = false}) => [
        FSpec('paidAmount', t.hrqPaidAmount, kind: FKind.number, required: true, initial: r?['paidAmount']),
        FSpec('paidHours', t.hrqPaidHoursField, kind: FKind.number, required: true, initial: r?['paidHours']),
        FSpec('minWageExempt', t.hrqMinWageExemptField, kind: FKind.check, initial: r?['minWageExempt'] == true),
        FSpec('exemptBasis', t.hrqExemptBasisField, initial: r?['exemptBasis']),
        FSpec('basisNote', t.hrqBasisNoteField, initial: r?['basisNote']),
        if (reason) FSpec('reason', t.hrqCorrectReason, required: true),
      ];

  /// 입력 칸 → 요청 본문. 문제가 있으면 SnackBar 로 알리고 null
  Json? _body(Map<String, dynamic> f) {
    final problem = wageFormProblem(
      amount: f['paidAmount'] as num?,
      hours: f['paidHours'] as num?,
      exempt: f['minWageExempt'] == true,
      exemptBasis: f['exemptBasis'] as String?,
    );
    if (problem != null) {
      // 앞 알림(저장 완료 등) 뒤에 줄 서지 않게 바로 바꿔 보인다
      ScaffoldMessenger.maybeOf(context)
        ?..removeCurrentSnackBar()
        ..showSnackBar(SnackBar(content: Text(problem)));
      return null;
    }
    return {
      'paidAmount': f['paidAmount'],
      'paidHours': f['paidHours'],
      'minWageExempt': f['minWageExempt'] == true,
      'exemptBasis': f['exemptBasis'],
      'basisNote': f['basisNote'],
    };
  }

  Future<void> _register(Json r) async {
    final t = context.l10n;
    final f = await formDialog(context, t.hrqWageRegisterTitle('${r['empNo']}', ymText(_ym)), _fields(t, null), submit: t.hrqRegister);
    if (f == null || !mounted) return;
    final body = _body(f);
    if (body == null) return;
    await act(context, () => _api.registerWage('${r['employeeId']}', {...body, 'yearMonth': _ym}), ok: (_) => t.hrqRegister, then: _bump);
  }

  Future<void> _correct(Json r) async {
    final t = context.l10n;
    final f = await formDialog(context, t.hrqWageCorrectTitle('${r['empNo']}', ymText(_ym)), _fields(t, r, reason: true),
        submit: t.hrqCorrect, note: t.hrqWageCorrectNote('${(r['revision'] as num? ?? 0) + 1}'));
    if (f == null || !mounted) return;
    final body = _body(f);
    if (body == null) return;
    await act(
      context,
      () => _api.correctWage('${r['employeeId']}', _ym, {...body, 'reason': f['reason'], 'revision': r['revision']}),
      ok: (x) => t.hrqCorrectedRev('${x['revision']}'),
      then: _bump,
    );
  }

  Future<void> _history(Json r) async {
    final rows = await _api.wageRevisions('${r['employeeId']}', _ym).catchError((_) => <Json>[]);
    if (!mounted) return;
    final t = context.l10n;
    await showDialog<void>(
      context: context,
      builder: (c) => AlertDialog(
        title: Text(t.hrqWageHistoryTitle('${r['empNo']}', ymText(_ym))),
        content: SizedBox(
          width: 720,
          child: SingleChildScrollView(
            child: DataTableView<Json>(
              rows: rows,
              searchable: false,
              columns: [
                Col('revision', (x) => x['revision'], numeric: true),
                Col(t.hrqPaidAmount, (x) => x['paidAmount'], text: (x) => fmtMoney(x['paidAmount']), numeric: true),
                Col(t.hrqPaidHours, (x) => x['paidHours'], text: (x) => fmtNum(x['paidHours'], 1), numeric: true),
                Col(t.hrqExemptShort, (x) => x['minWageExempt'] == true ? t.hrqExemptShort : ''),
                Col(t.hrqReason, (x) => x['reason'] ?? ''),
                Col(t.hrqSource, (x) => inputSourceLabels['${x['source']}'] ?? x['source']),
                Col(t.hrqRecordedAt, (x) => x['recordedAt'], text: (x) => fmtDateTime(x['recordedAt'])),
              ],
            ),
          ),
        ),
        actions: [TextButton(onPressed: () => Navigator.pop(c), child: Text(t.commonClose))],
      ),
    );
  }
}
