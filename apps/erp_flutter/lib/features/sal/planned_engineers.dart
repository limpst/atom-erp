import 'package:material_ui/material_ui.dart';

import '../../api/http_client.dart';
import '../../api/labels.dart';
import '../../l10n/l10n.dart';
import '../../widgets/common.dart';
import '../../widgets/data_table_view.dart';
import '../../widgets/loader.dart';

/// 제안 기술자(plannedEngineers, 서버 V0078 · 묶음 O) · 계약 서명 차단(BR-SAL-011) — 영업기회 · 견적 화면에 붙는 칸.
/// 서버 API 묶음(module_apis.dart)은 공유 파일이라 이 화면 전용 client 를 여기에 둔다.
class PlannedEngineerApi {
  PlannedEngineerApi(this.c);
  final ApiClient c;
  Future<Json> plan(String oppId) => c.obj('/sal/opportunities/$oppId/planned-engineers');
  Future<Json> replace(Json plan, List<Json> engineers) async => asJson(await c.put(
      '/sal/opportunities/${plan['opportunityId']}/planned-engineers', {'engineers': engineers},
      ifMatch: vTag(plan['version'])));
  Future<Json> feasibility(String oppId, String from, String to) =>
      c.obj('/sal/opportunities/$oppId/planned-engineers/feasibility', {'from': from, 'to': to});
  Future<List<Json>> candidates({String? on}) => c.list('/sal/planned-engineers/candidates', {'on': on});
  Future<List<Json>> contracts(String oppId) => c.list('/sal/opportunities/$oppId/contracts');
  Future<Json> createContract(Json body) async => asJson(await c.post('/sal/contracts', body));
  Future<Json> approveContract(Json ct) async => asJson(await c.post('/sal/contracts/${ct['id']}:approve', {}, null, vTag(ct['version'])));
  Future<Json> signContract(Json ct, String signedOn) async =>
      asJson(await c.post('/sal/contracts/${ct['id']}:sign', {'signedOn': signedOn}, null, vTag(ct['version'])));
}

extension PlannedEngineerApiCtx on BuildContext {
  PlannedEngineerApi get plannedApi => PlannedEngineerApi(api.client);
}

// 이 파일의 코드 라벨 표는 화면 언어를 따른다(묶음 Y2 — ARB `sal…` 키, AppLocale). ko 값은 예전 한국어 그대로.
Map<String, String> get plannedRoleLabel {
  final t = AppLocale.strings;
  return {'RESPONSIBLE': t.salRoleResponsible, 'PARTICIPANT': t.salRoleParticipant};
}

/// SAL 대가 등급(견적 산출내역과 같은 코드)
Map<String, String> get salGradeLabel {
  final t = AppLocale.strings;
  return {'SPECIAL': t.salGradeSpecial, 'ADVANCED': t.salGradeAdvanced, 'INTERMEDIATE': t.salGradeIntermediate, 'BEGINNER': t.salGradeBeginner};
}

/// HRQ 기술자 등급
Map<String, String> get hrqGradeLabel {
  final t = AppLocale.strings;
  return {'MASTER': t.salHrqGradeMaster, 'SENIOR': t.salHrqGradeSenior, 'INTER': t.salHrqGradeInter, 'JUNIOR': t.salHrqGradeJunior};
}

Map<String, String> get contractStatusLabel {
  final t = AppLocale.strings;
  return {
    'DRAFT': t.salCtStatusDraft, 'PENDING': t.salCtStatusPending, 'APPROVED': t.salCtStatusApproved, 'ACTIVE': t.salCtStatusActive,
    'COMPLETED': t.salCtStatusCompleted, 'TERMINATED': t.salCtStatusTerminated,
  };
}

/// HRQ 투입 가능성 규칙 코드 → 현재 언어(서버 FeasibilityEngine)
String? _codeLabel(String c) {
  final t = AppLocale.strings;
  return switch (c) {
    'R-RESIGNED' => t.salFeasResigned,
    'R-LOAD-150' => t.salFeasLoad150,
    'R-LOAD-100' => t.salFeasLoad100,
    'R-CAPACITY' => t.salFeasCapacity,
    'R-GRADE' => t.salFeasGrade,
    'R-INPUT' => t.salFeasInput,
    _ => null,
  };
}

String feasibilityCodeText(Object? code) {
  final c = '$code';
  if (c.startsWith('R-CONC')) return AppLocale.strings.salFeasConc(c);
  return _codeLabel(c) ?? c;
}

Tone severityTone(Object? s) => '$s' == 'HARD' ? Tone.danger : Tone.warn;

/// 서명 409 의 오류 코드 → 대화상자 제목
String signBlockTitle(String? code) => switch (code) {
      'SAL-409-003' => AppLocale.strings.salSignBlockHard,
      'SAL-409-020' => AppLocale.strings.salSignBlockCapacity,
      _ => AppLocale.strings.salSignBlock,
    };

String _pct(Object? r) => r is num ? '${(r * 100).round()}%' : '—';

String _period(Json e) => e['fromDate'] == null ? AppLocale.strings.salPeContractPeriod : '${e['fromDate']} ~ ${e['toDate']}';

/// 위반 목록 표(HARD/SOFT 배지). names = 직원 id → 표시 이름
class ViolationTable extends StatelessWidget {
  const ViolationTable(this.rows, {super.key, this.names = const {}});
  final List<Json> rows;
  final Map<String, String> names;
  @override
  Widget build(BuildContext context) {
    final t = context.l10n;
    return DataTableView<Json>(searchable: false, rows: rows, empty: t.salViolNone, columns: [
        Col(t.salColSeverity, (v) => v['severity'], cell: (v) => StatusBadge('${v['severity']}', tone: severityTone(v['severity']))),
        Col(t.salColRule, (v) => v['code'], text: (v) => feasibilityCodeText(v['code'])),
        Col(t.salColEmployee, (v) => v['employeeId'], text: (v) => v['employeeId'] == null ? '—' : (names['${v['employeeId']}'] ?? short(v['employeeId']))),
        Col(t.salColGrade, (v) => v['grade'], text: (v) => lbl(hrqGradeLabel, v['grade'])),
        jc(t.salColReason, 'reason'),
      ]);
  }
}

/// 서명 409(problem+json violations · warnings) 대화상자
Future<void> showViolationsDialog(BuildContext context, ProblemError e, {Map<String, String> names = const {}}) => showDialog<void>(
      context: context,
      builder: (c) => AlertDialog(
        key: const ValueKey('sign-violations'),
        title: Text(signBlockTitle(e.code)),
        content: SizedBox(
          width: 720,
          child: SingleChildScrollView(
            child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, mainAxisSize: MainAxisSize.min, children: [
              Banner2('${e.code} — ${e.detail}', tone: Tone.danger),
              const SizedBox(height: 8),
              Text(c.l10n.salViolBlockReasons, style: Theme.of(c).textTheme.titleSmall),
              ViolationTable(asList(e.problem['violations']), names: names),
              if (asList(e.problem['warnings']).isNotEmpty) ...[
                const SizedBox(height: 8),
                Text(c.l10n.salViolSoftWarnings, style: Theme.of(c).textTheme.titleSmall),
                ViolationTable(asList(e.problem['warnings']), names: names),
              ],
              const SizedBox(height: 8),
              Text(c.l10n.salViolHint),
            ]),
          ),
        ),
        actions: [TextButton(onPressed: () => Navigator.pop(c), child: Text(c.l10n.commonClose))],
      ),
    );

/// 제안 기술자 칸 — 명단 · 추가 · 삭제(SALES · PM) · 충돌 미리보기(HARD/SOFT)
class PlannedEngineersSection extends StatefulWidget {
  const PlannedEngineersSection({super.key, required this.opp});
  final Json opp;
  @override
  State<PlannedEngineersSection> createState() => _PlannedEngineersSectionState();
}

class _PlannedEngineersSectionState extends State<PlannedEngineersSection> {
  int _v = 0;
  Json? _preview;
  void _bump() => setState(() => _v++);

  static Json _row(Json e) => {
        'employeeId': e['employeeId'], 'role': e['role'], 'grade': e['grade'], 'ratio': e['ratio'],
        'fromDate': e['fromDate'], 'toDate': e['toDate'], 'note': e['note'],
      };

  Future<void> _add(Json plan) async {
    final t = context.l10n;
    final api = context.plannedApi;
    final cands = await api.candidates().catchError((_) => <Json>[]);
    if (!mounted) return;
    if (cands.isEmpty) {
      ScaffoldMessenger.maybeOf(context)?.showSnackBar(SnackBar(content: Text(t.salPeNoCandidates)));
      return;
    }
    final taken = {for (final e in asList(plan['engineers'])) '${e['employeeId']}'};
    final free = cands.where((c) => !taken.contains('${c['employeeId']}')).toList();
    if (free.isEmpty) return;
    final f = await formDialog(context, t.salPeAddTitle, [
      FSpec('employeeId', t.salPeEngineer, kind: FKind.select, options: {
        for (final c in free) '${c['employeeId']}': '${c['empNo']} ${c['name']} · ${lbl(hrqGradeLabel, c['hrqGrade'])}',
      }),
      FSpec('role', t.salPeRole, kind: FKind.select, options: plannedRoleLabel, initial: 'PARTICIPANT'),
      FSpec('grade', t.salPeProposedGrade, kind: FKind.select, options: {'': t.salPeGradeSameAsHrq, ...salGradeLabel}, initial: ''),
      FSpec('ratioPct', t.salPeRatioPct, kind: FKind.number, initial: 100, hint: t.salPeRatioHint),
      FSpec('fromDate', t.salPeFromDate, kind: FKind.date),
      FSpec('toDate', t.salPeToDate, kind: FKind.date),
      FSpec('note', t.salNote),
    ], submit: t.salAdd, note: t.salPeAddNote);
    if (f == null || !mounted) return;
    final pick = free.firstWhere((c) => '${c['employeeId']}' == f['employeeId']);
    final grade = (f['grade'] as String?)?.isNotEmpty == true ? f['grade'] : pick['grade'];
    final row = {
      'employeeId': f['employeeId'], 'role': f['role'], 'grade': grade, 'ratio': ((f['ratioPct'] as num?) ?? 100) / 100,
      'fromDate': f['fromDate'], 'toDate': f['toDate'], 'note': f['note'],
    };
    await act(context, () => api.replace(plan, [...asList(plan['engineers']).map(_row), row]),
        ok: (r) => t.salPeSaved('${asList(r['engineers']).length}'), then: _bump);
  }

  Future<void> _remove(Json plan, Json e) async {
    final t = context.l10n;
    final rest = asList(plan['engineers']).where((x) => x['employeeId'] != e['employeeId']).map(_row).toList();
    await act(context, () => context.plannedApi.replace(plan, rest), ok: (_) => t.salPeRemoved('${e['employeeName']}'), then: _bump);
  }

  Future<void> _check() async {
    final t = context.l10n;
    final today = DateTime.now();
    final f = await formDialog(context, t.salPeCheckTitle, [
      FSpec('from', t.salPeCheckFrom, kind: FKind.date, initial: todayIso(), required: true),
      FSpec('to', t.salPeCheckTo, kind: FKind.date, initial: today.add(const Duration(days: 89)).toIso8601String().substring(0, 10), required: true),
    ], submit: t.salPeCheckSubmit, note: t.salPeCheckNote);
    if (f == null || !mounted) return;
    final r = await act(context, () => context.plannedApi.feasibility('${widget.opp['id']}', '${f['from']}', '${f['to']}'),
        ok: (r) => r['blocking'] == true ? t.salPeWouldBlock('${r['blockCode']}') : t.salPeSignable);
    if (r != null && mounted) setState(() => _preview = r);
  }

  @override
  Widget build(BuildContext context) => Loader<Json>(
        deps: [widget.opp['id'], _v],
        load: () => context.plannedApi.plan('${widget.opp['id']}'),
        builder: (context, plan, _) {
          final t = context.l10n;
          final rows = asList(plan['engineers']);
          final locked = plan['locked'] == true;
          final canWrite = !locked && context.hasRole(['SALES', 'PM']);
          final names = {for (final e in rows) '${e['employeeId']}': '${e['empNo']} ${e['employeeName']}'};
          return Section(
            title: t.salPeSectionTitle,
            actions: [
              if (locked) StatusBadge(t.salPeLocked, tone: Tone.none),
              OutlinedButton(key: const ValueKey('pe-check'), onPressed: _check, child: Text(t.salPeCheckButton)),
              if (canWrite) FilledButton(key: const ValueKey('pe-add'), onPressed: () => _add(plan), child: Text(t.salPeAddButton)),
            ],
            child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
              DataTableView<Json>(
                searchable: false,
                rows: rows,
                empty: t.salPeEmpty,
                actions: canWrite ? (e) => [TextButton(onPressed: () => _remove(plan, e), child: Text(t.salDelete))] : null,
                columns: [
                  jc('#', 'seq', numeric: true),
                  Col(t.salPeEngineer, (e) => e['empNo'], text: (e) => '${e['empNo']} ${e['employeeName']}'),
                  Col(t.salPeRole, (e) => e['role'], text: (e) => lbl(plannedRoleLabel, e['role'])),
                  Col(t.salPeProposedGrade, (e) => e['grade'], text: (e) => lbl(salGradeLabel, e['grade'])),
                  Col(t.salPeRatio, (e) => e['ratio'], text: (e) => _pct(e['ratio']), numeric: true),
                  Col(t.salPeriod, (e) => e['fromDate'], text: _period),
                  jc(t.salNote, 'note'),
                ],
              ),
              if (_preview != null) ...[
                const SizedBox(height: 8),
                Banner2(
                  _preview!['blocking'] == true
                      ? t.salPePreviewBlocked('${_preview!['blockCode']}', '${_preview!['from']}', '${_preview!['to']}')
                      : t.salPePreviewOk('${asList(_preview!['warnings']).length}', '${_preview!['from']}', '${_preview!['to']}'),
                  tone: _preview!['blocking'] == true ? Tone.danger : Tone.ok,
                ),
                ViolationTable([...asList(_preview!['conflicts']), ...asList(_preview!['warnings'])], names: names),
              ],
            ]),
          );
        },
      );
}

/// 영업기회의 계약 칸 — 등록(SALES, WON + 수락 견적) · 사내 결재(EXEC) · 서명 기록(SALES, 409 면 위반 목록 대화상자)
class ContractsSection extends StatelessWidget {
  const ContractsSection({super.key, required this.opp, required this.onChanged});
  final Json opp;
  final VoidCallback onChanged;

  Future<void> _create(BuildContext context, Json accepted) async {
    final t = context.l10n;
    final today = DateTime.now();
    String d(Duration x) => today.add(x).toIso8601String().substring(0, 10);
    final f = await formDialog(context, t.salCtCreateTitle('${accepted['estimateNo']}', '${accepted['versionNo']}'), [
      FSpec('title', t.salCtTitle, required: true, initial: '${opp['title']}'),
      FSpec('contractMethod', t.salCtMethod, kind: FKind.select, initial: 'PRIVATE_SECTOR', options: {
        'PRIVATE_SECTOR': t.salCtMethodPrivate, 'COMPETITIVE': t.salCtMethodCompetitive, 'PRIVATE_NEGOTIATED': t.salCtMethodNegotiated, 'OVERSEAS': t.salCtMethodOverseas,
      }),
      FSpec('negotiatedReason', t.salCtNegotiatedReason),
      FSpec('amount', t.salCtAmountWon, kind: FKind.number, initial: accepted['offerAmount'], required: true),
      FSpec('signDate', t.salCtSignDate, kind: FKind.date, initial: todayIso(), required: true),
      FSpec('startDate', t.salCtStartDate, kind: FKind.date, initial: d(const Duration(days: 14)), required: true),
      FSpec('endDate', t.salCtEndDate, kind: FKind.date, initial: d(const Duration(days: 134)), required: true),
    ], submit: t.salRegister);
    if (f == null || !context.mounted) return;
    await act(context, () => context.plannedApi.createContract({...f, 'opportunityId': opp['id'], 'estimateId': accepted['id']}),
        ok: (r) => t.salCtCreated('${r['contractNo']}'), then: onChanged);
  }

  Future<void> _sign(BuildContext context, Json ct) async {
    final t = context.l10n;
    final m = ScaffoldMessenger.maybeOf(context);
    try {
      final r = await context.plannedApi.signContract(ct, todayIso());
      final warns = asList(r['feasibilityWarnings']);
      m?.showSnackBar(SnackBar(content: Text(warns.isEmpty ? t.salCtSigned('${r['projectNo']}') : t.salCtSignedWarn('${r['projectNo']}', '${warns.length}'))));
      onChanged();
    } on ProblemError catch (e) {
      if (!context.mounted) return;
      if (e.status == 409 && e.problem['violations'] is List) {
        await showViolationsDialog(context, e);
      } else {
        m?.showSnackBar(SnackBar(content: Text(e.code == null ? e.detail : '${e.code} — ${e.detail}')));
      }
    }
  }

  @override
  Widget build(BuildContext context) => Loader<List<Object>>(
        deps: [opp['id'], opp['stage'], opp['version']],
        load: () async {
          final api = context.plannedApi;
          final sal = context.api.sal;
          return [await api.contracts('${opp['id']}'), await sal.estimates('${opp['id']}')];
        },
        builder: (context, data, _) {
          final t = context.l10n;
          final cts = data[0] as List<Json>;
          final accepted = (data[1] as List<Json>).where((e) => e['status'] == 'ACCEPTED').lastOrNull;
          final canCreate = opp['stage'] == 'WON' && accepted != null && context.hasRole(['SALES']) &&
              !cts.any((c) => ['DRAFT', 'PENDING'].contains(c['status']));
          return Section(
            title: t.salCtSection,
            actions: [
              if (canCreate)
                FilledButton(key: const ValueKey('contract-create'), onPressed: () => _create(context, accepted), child: Text(t.salCtCreateButton)),
            ],
            child: DataTableView<Json>(
              searchable: false,
              rows: cts,
              empty: opp['stage'] == 'WON' ? t.salCtEmpty : t.salCtEmptyNotWon,
              actions: (c) => [
                if (c['status'] == 'DRAFT' && context.hasRole(['EXEC']))
                  TextButton(
                    onPressed: () => act(context, () => context.plannedApi.approveContract(c), ok: (_) => t.salCtApproved, then: onChanged),
                    child: Text(t.salCtApproveButton),
                  ),
                if (c['status'] == 'PENDING' && context.hasRole(['SALES']))
                  TextButton(key: ValueKey('contract-sign-${c['id']}'), onPressed: () => _sign(context, c), child: Text(t.salCtSignButton)),
              ],
              columns: [
                jc(t.salCtNo, 'contractNo'),
                Col(t.salStatus, (c) => c['status'], cell: (c) => StatusBadge(lbl(contractStatusLabel, c['status']), tone: c['status'] == 'PENDING' ? Tone.warn : Tone.none)),
                jc(t.salCtAmountKrw, 'amountKrw', fmt: fmtMoney, numeric: true),
                Col(t.salPeriod, (c) => c['startDate'], text: (c) => '${c['startDate']} ~ ${c['endDate']}'),
                Col(t.salCtProject, (c) => c['projectId'], text: (c) => c['projectId'] == null ? '—' : short(c['projectId'])),
              ],
            ),
          );
        },
      );
}
