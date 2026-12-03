import 'package:material_ui/material_ui.dart';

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
    return RoleGate(
      roles: const ['ADMIN', 'AUDITOR'],
      what: '월 임금',
      child: PageScaffold(
        title: '월 임금 입력',
        actions: [
          TextButton(onPressed: () => context.go('/hrq/standard-workplace'), child: const Text('표준사업장 지표로')),
          if (canWrite) TextButton(onPressed: () => context.go('/hrq/imports?kind=WAGE'), child: const Text('CSV 일괄 업로드')),
        ],
        children: [
          Wrap(spacing: 8, runSpacing: 8, crossAxisAlignment: WrapCrossAlignment.center, children: [
            IconButton(
              tooltip: '앞 달',
              onPressed: () => setState(() => _ym = shiftYm(_ym, -1)),
              icon: const Icon(Icons.chevron_left),
            ),
            Semantics(liveRegion: true, child: Text('${ymText(_ym)} 귀속', key: const ValueKey('wage-ym'), style: Theme.of(context).textTheme.titleMedium)),
            IconButton(
              tooltip: '다음 달',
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
                title: '${ymText(_ym)} 재직자 ${rows.length}명 · 임금 없음 $missing명',
                child: DataTableView<Json>(
                  rows: rows,
                  columns: [
                    Col('사번', (r) => r['empNo']),
                    Col('이름(가림)', (r) => r['maskedName']),
                    Col('지급액(원)', (r) => r['paidAmount'], text: (r) => fmtMoney(r['paidAmount']), numeric: true),
                    Col('근로시간', (r) => r['paidHours'], text: (r) => fmtNum(r['paidHours'], 1), numeric: true),
                    Col('시간급(원)', (r) => r['hourlyWage'], text: (r) => fmtMoney(r['hourlyWage']), numeric: true),
                    Col('적용 제외 인가', (r) => r['minWageExempt'] == true ? '인가' : ''),
                    Col('revision', (r) => r['revision'] ?? '', numeric: true),
                    Col('변경 시각', (r) => r['updatedAt'], text: (r) => fmtDateTime(r['updatedAt'])),
                  ],
                  actions: (r) => [
                    if (canWrite && r['paidAmount'] == null)
                      TextButton(key: ValueKey('wage-register-${r['empNo']}'), onPressed: () => _register(r), child: const Text('등록')),
                    if (canWrite && r['paidAmount'] != null)
                      TextButton(key: ValueKey('wage-correct-${r['empNo']}'), onPressed: () => _correct(r), child: const Text('정정')),
                    if (r['paidAmount'] != null) TextButton(onPressed: () => _history(r), child: const Text('이력')),
                  ],
                ),
              );
            },
          ),
        ],
      ),
    );
  }

  List<FSpec> _fields(Json? r, {bool reason = false}) => [
        FSpec('paidAmount', '지급액(원)', kind: FKind.number, required: true, initial: r?['paidAmount']),
        FSpec('paidHours', '근로시간(소정 + 유급, 시간)', kind: FKind.number, required: true, initial: r?['paidHours']),
        FSpec('minWageExempt', '최저임금 적용 제외 인가(최저임금법 제7조)', kind: FKind.check, initial: r?['minWageExempt'] == true),
        FSpec('exemptBasis', '인가 근거(인가 번호 · 일자 — 인가면 필수)', initial: r?['exemptBasis']),
        FSpec('basisNote', '근거(급여대장 등)', initial: r?['basisNote']),
        if (reason) const FSpec('reason', '정정 사유', required: true),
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
    final f = await formDialog(context, '${r['empNo']} ${ymText(_ym)} 임금 등록', _fields(null), submit: '등록');
    if (f == null || !mounted) return;
    final body = _body(f);
    if (body == null) return;
    await act(context, () => _api.registerWage('${r['employeeId']}', {...body, 'yearMonth': _ym}), ok: (_) => '등록', then: _bump);
  }

  Future<void> _correct(Json r) async {
    final f = await formDialog(context, '${r['empNo']} ${ymText(_ym)} 임금 정정', _fields(r, reason: true),
        submit: '정정', note: '지금 값은 이력에 남고 revision ${(r['revision'] as num? ?? 0) + 1} 이 생깁니다.');
    if (f == null || !mounted) return;
    final body = _body(f);
    if (body == null) return;
    await act(
      context,
      () => _api.correctWage('${r['employeeId']}', _ym, {...body, 'reason': f['reason'], 'revision': r['revision']}),
      ok: (x) => '정정(revision ${x['revision']})',
      then: _bump,
    );
  }

  Future<void> _history(Json r) async {
    final rows = await _api.wageRevisions('${r['employeeId']}', _ym).catchError((_) => <Json>[]);
    if (!mounted) return;
    await showDialog<void>(
      context: context,
      builder: (c) => AlertDialog(
        title: Text('${r['empNo']} ${ymText(_ym)} 임금 이력'),
        content: SizedBox(
          width: 720,
          child: SingleChildScrollView(
            child: DataTableView<Json>(
              rows: rows,
              searchable: false,
              columns: [
                Col('revision', (x) => x['revision'], numeric: true),
                Col('지급액(원)', (x) => x['paidAmount'], text: (x) => fmtMoney(x['paidAmount']), numeric: true),
                Col('근로시간', (x) => x['paidHours'], text: (x) => fmtNum(x['paidHours'], 1), numeric: true),
                Col('인가', (x) => x['minWageExempt'] == true ? '인가' : ''),
                Col('사유', (x) => x['reason'] ?? ''),
                Col('출처', (x) => inputSourceLabels['${x['source']}'] ?? x['source']),
                Col('기록 시각', (x) => x['recordedAt'], text: (x) => fmtDateTime(x['recordedAt'])),
              ],
            ),
          ),
        ),
        actions: [TextButton(onPressed: () => Navigator.pop(c), child: const Text('닫기'))],
      ),
    );
  }
}
