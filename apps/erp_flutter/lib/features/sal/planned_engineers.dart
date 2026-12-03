import 'package:material_ui/material_ui.dart';

import '../../api/http_client.dart';
import '../../api/labels.dart';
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

const plannedRoleLabel = <String, String>{'RESPONSIBLE': '책임기술자', 'PARTICIPANT': '참여기술자'};

/// SAL 대가 등급(견적 산출내역과 같은 코드)
const salGradeLabel = <String, String>{'SPECIAL': '특급', 'ADVANCED': '고급', 'INTERMEDIATE': '중급', 'BEGINNER': '초급'};

/// HRQ 기술자 등급
const hrqGradeLabel = <String, String>{'MASTER': '특급(MASTER)', 'SENIOR': '고급(SENIOR)', 'INTER': '중급(INTER)', 'JUNIOR': '초급(JUNIOR)'};

const contractStatusLabel = <String, String>{
  'DRAFT': '작성', 'PENDING': '고객 서명 대기', 'APPROVED': '서명 완료', 'ACTIVE': '수행 중', 'COMPLETED': '완료', 'TERMINATED': '해지',
};

/// HRQ 투입 가능성 규칙 코드 → 한국어(서버 FeasibilityEngine)
const _codeLabel = <String, String>{
  'R-RESIGNED': '퇴사(예정)',
  'R-LOAD-150': '투입률 150% 초과',
  'R-LOAD-100': '투입률 100% 초과',
  'R-CAPACITY': '등급별 여력 부족',
  'R-GRADE': 'HRQ 등급이 제안 등급보다 낮음',
  'R-INPUT': '입력 오류',
};

String feasibilityCodeText(Object? code) {
  final c = '$code';
  if (c.startsWith('R-CONC')) return '동시 수행 한도($c)';
  return _codeLabel[c] ?? c;
}

Tone severityTone(Object? s) => '$s' == 'HARD' ? Tone.danger : Tone.warn;

/// 서명 409 의 오류 코드 → 대화상자 제목
String signBlockTitle(String? code) => switch (code) {
      'SAL-409-003' => '서명 차단 — 기술자 투입 불가(HARD 위반)',
      'SAL-409-020' => '서명 차단 — 등급별 투입 여력 부족',
      _ => '서명 차단',
    };

String _pct(Object? r) => r is num ? '${(r * 100).round()}%' : '—';

String _period(Json e) => e['fromDate'] == null ? '계약 기간' : '${e['fromDate']} ~ ${e['toDate']}';

/// 위반 목록 표(HARD/SOFT 배지). names = 직원 id → 표시 이름
class ViolationTable extends StatelessWidget {
  const ViolationTable(this.rows, {super.key, this.names = const {}});
  final List<Json> rows;
  final Map<String, String> names;
  @override
  Widget build(BuildContext context) => DataTableView<Json>(searchable: false, rows: rows, empty: '위반 없음', columns: [
        Col('강도', (v) => v['severity'], cell: (v) => StatusBadge('${v['severity']}', tone: severityTone(v['severity']))),
        Col('규칙', (v) => v['code'], text: (v) => feasibilityCodeText(v['code'])),
        Col('직원', (v) => v['employeeId'], text: (v) => v['employeeId'] == null ? '—' : (names['${v['employeeId']}'] ?? short(v['employeeId']))),
        Col('등급', (v) => v['grade'], text: (v) => lbl(hrqGradeLabel, v['grade'])),
        jc('사유', 'reason'),
      ]);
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
              Text('차단 사유', style: Theme.of(c).textTheme.titleSmall),
              ViolationTable(asList(e.problem['violations']), names: names),
              if (asList(e.problem['warnings']).isNotEmpty) ...[
                const SizedBox(height: 8),
                Text('경고(SOFT — 서명은 막지 않음)', style: Theme.of(c).textTheme.titleSmall),
                ViolationTable(asList(e.problem['warnings']), names: names),
              ],
              const SizedBox(height: 8),
              const Text('제안 기술자 · 기간을 고치거나 HRQ 투입 계획을 조정한 뒤 다시 서명하세요. 계약 · 프로젝트는 만들어지지 않았습니다.'),
            ]),
          ),
        ),
        actions: [TextButton(onPressed: () => Navigator.pop(c), child: const Text('닫기'))],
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
    final api = context.plannedApi;
    final cands = await api.candidates().catchError((_) => <Json>[]);
    if (!mounted) return;
    if (cands.isEmpty) {
      ScaffoldMessenger.maybeOf(context)?.showSnackBar(const SnackBar(content: Text('지명 후보가 없습니다(HRQ 재직 · 등급 있는 기술자)')));
      return;
    }
    final taken = {for (final e in asList(plan['engineers'])) '${e['employeeId']}'};
    final free = cands.where((c) => !taken.contains('${c['employeeId']}')).toList();
    if (free.isEmpty) return;
    final f = await formDialog(context, '제안 기술자 추가', [
      FSpec('employeeId', '기술자', kind: FKind.select, options: {
        for (final c in free) '${c['employeeId']}': '${c['empNo']} ${c['name']} · ${lbl(hrqGradeLabel, c['hrqGrade'])}',
      }),
      const FSpec('role', '역할', kind: FKind.select, options: plannedRoleLabel, initial: 'PARTICIPANT'),
      FSpec('grade', '제안 등급', kind: FKind.select, options: {'': '(HRQ 등급과 같게)', ...salGradeLabel}, initial: ''),
      const FSpec('ratioPct', '투입률(%)', kind: FKind.number, initial: 100, hint: '0 초과 150 이하'),
      const FSpec('fromDate', '투입 시작(비우면 계약 기간)', kind: FKind.date),
      const FSpec('toDate', '투입 끝', kind: FKind.date),
      const FSpec('note', '메모'),
    ], submit: '추가', note: '서명 때 HRQ 가 퇴사 · 동시 수행 한도 · 투입률(100% 경고 · 150% 차단)을 검사합니다.');
    if (f == null || !mounted) return;
    final pick = free.firstWhere((c) => '${c['employeeId']}' == f['employeeId']);
    final grade = (f['grade'] as String?)?.isNotEmpty == true ? f['grade'] : pick['grade'];
    final row = {
      'employeeId': f['employeeId'], 'role': f['role'], 'grade': grade, 'ratio': ((f['ratioPct'] as num?) ?? 100) / 100,
      'fromDate': f['fromDate'], 'toDate': f['toDate'], 'note': f['note'],
    };
    await act(context, () => api.replace(plan, [...asList(plan['engineers']).map(_row), row]),
        ok: (r) => '제안 기술자 ${asList(r['engineers']).length}명 저장', then: _bump);
  }

  Future<void> _remove(Json plan, Json e) async {
    final rest = asList(plan['engineers']).where((x) => x['employeeId'] != e['employeeId']).map(_row).toList();
    await act(context, () => context.plannedApi.replace(plan, rest), ok: (_) => '${e['employeeName']} 제외', then: _bump);
  }

  Future<void> _check() async {
    final today = DateTime.now();
    final f = await formDialog(context, '충돌 미리보기 — 계약 기간', [
      FSpec('from', '시작', kind: FKind.date, initial: todayIso(), required: true),
      FSpec('to', '끝', kind: FKind.date, initial: today.add(const Duration(days: 89)).toIso8601String().substring(0, 10), required: true),
    ], submit: '검사', note: '저장하지 않습니다. 견적 인건비(등급별 인·일)와 제안 기술자로 HRQ 판정을 미리 봅니다.');
    if (f == null || !mounted) return;
    final r = await act(context, () => context.plannedApi.feasibility('${widget.opp['id']}', '${f['from']}', '${f['to']}'),
        ok: (r) => r['blocking'] == true ? '지금 서명하면 막힙니다(${r['blockCode']})' : '서명 가능');
    if (r != null && mounted) setState(() => _preview = r);
  }

  @override
  Widget build(BuildContext context) => Loader<Json>(
        deps: [widget.opp['id'], _v],
        load: () => context.plannedApi.plan('${widget.opp['id']}'),
        builder: (context, plan, _) {
          final rows = asList(plan['engineers']);
          final locked = plan['locked'] == true;
          final canWrite = !locked && context.hasRole(['SALES', 'PM']);
          final names = {for (final e in rows) '${e['employeeId']}': '${e['empNo']} ${e['employeeName']}'};
          return Section(
            title: '제안 기술자 (BR-SAL-011)',
            actions: [
              if (locked) const StatusBadge('잠김(계약 완료 · 실주 · 중단)', tone: Tone.none),
              OutlinedButton(key: const ValueKey('pe-check'), onPressed: _check, child: const Text('충돌 미리보기')),
              if (canWrite) FilledButton(key: const ValueKey('pe-add'), onPressed: () => _add(plan), child: const Text('기술자 추가')),
            ],
            child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
              DataTableView<Json>(
                searchable: false,
                rows: rows,
                empty: '제안 기술자 없음 — 서명 때 등급별 여력만 검사합니다',
                actions: canWrite ? (e) => [TextButton(onPressed: () => _remove(plan, e), child: const Text('삭제'))] : null,
                columns: [
                  jc('#', 'seq', numeric: true),
                  Col('기술자', (e) => e['empNo'], text: (e) => '${e['empNo']} ${e['employeeName']}'),
                  Col('역할', (e) => e['role'], text: (e) => lbl(plannedRoleLabel, e['role'])),
                  Col('제안 등급', (e) => e['grade'], text: (e) => lbl(salGradeLabel, e['grade'])),
                  Col('투입률', (e) => e['ratio'], text: (e) => _pct(e['ratio']), numeric: true),
                  Col('기간', (e) => e['fromDate'], text: _period),
                  jc('메모', 'note'),
                ],
              ),
              if (_preview != null) ...[
                const SizedBox(height: 8),
                Banner2(
                  _preview!['blocking'] == true
                      ? '지금 서명하면 막힙니다 — ${_preview!['blockCode']} (${_preview!['from']} ~ ${_preview!['to']})'
                      : '서명 가능 — HARD 0건, 경고 ${asList(_preview!['warnings']).length}건 (${_preview!['from']} ~ ${_preview!['to']})',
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
    final today = DateTime.now();
    String d(Duration x) => today.add(x).toIso8601String().substring(0, 10);
    final f = await formDialog(context, '계약 등록 — 견적 ${accepted['estimateNo']} v${accepted['versionNo']}', [
      FSpec('title', '계약명', required: true, initial: '${opp['title']}'),
      const FSpec('contractMethod', '계약 방법', kind: FKind.select, initial: 'PRIVATE_SECTOR', options: {
        'PRIVATE_SECTOR': '민간 계약', 'COMPETITIVE': '경쟁 입찰', 'PRIVATE_NEGOTIATED': '수의계약', 'OVERSEAS': '해외',
      }),
      const FSpec('negotiatedReason', '수의계약 사유 코드'),
      FSpec('amount', '계약 금액(원)', kind: FKind.number, initial: accepted['offerAmount'], required: true),
      FSpec('signDate', '계약일', kind: FKind.date, initial: todayIso(), required: true),
      FSpec('startDate', '시작일', kind: FKind.date, initial: d(const Duration(days: 14)), required: true),
      FSpec('endDate', '종료일', kind: FKind.date, initial: d(const Duration(days: 134)), required: true),
    ], submit: '등록');
    if (f == null || !context.mounted) return;
    await act(context, () => context.plannedApi.createContract({...f, 'opportunityId': opp['id'], 'estimateId': accepted['id']}),
        ok: (r) => '계약 ${r['contractNo']} 등록', then: onChanged);
  }

  Future<void> _sign(BuildContext context, Json ct) async {
    final m = ScaffoldMessenger.maybeOf(context);
    try {
      final r = await context.plannedApi.signContract(ct, todayIso());
      final warns = asList(r['feasibilityWarnings']);
      m?.showSnackBar(SnackBar(content: Text('서명 기록 — 프로젝트 ${r['projectNo']}${warns.isEmpty ? '' : ' · HRQ 경고 ${warns.length}건'}')));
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
          final cts = data[0] as List<Json>;
          final accepted = (data[1] as List<Json>).where((e) => e['status'] == 'ACCEPTED').lastOrNull;
          final canCreate = opp['stage'] == 'WON' && accepted != null && context.hasRole(['SALES']) &&
              !cts.any((c) => ['DRAFT', 'PENDING'].contains(c['status']));
          return Section(
            title: '계약',
            actions: [
              if (canCreate)
                FilledButton(key: const ValueKey('contract-create'), onPressed: () => _create(context, accepted), child: const Text('계약 등록')),
            ],
            child: DataTableView<Json>(
              searchable: false,
              rows: cts,
              empty: opp['stage'] == 'WON' ? '계약 없음' : '수주(WON) 뒤 계약을 등록합니다',
              actions: (c) => [
                if (c['status'] == 'DRAFT' && context.hasRole(['EXEC']))
                  TextButton(
                    onPressed: () => act(context, () => context.plannedApi.approveContract(c), ok: (_) => '사내 결재 — 고객 서명 대기', then: onChanged),
                    child: const Text('사내 결재'),
                  ),
                if (c['status'] == 'PENDING' && context.hasRole(['SALES']))
                  TextButton(key: ValueKey('contract-sign-${c['id']}'), onPressed: () => _sign(context, c), child: const Text('서명 기록')),
              ],
              columns: [
                jc('계약번호', 'contractNo'),
                Col('상태', (c) => c['status'], cell: (c) => StatusBadge(lbl(contractStatusLabel, c['status']), tone: c['status'] == 'PENDING' ? Tone.warn : Tone.none)),
                jc('금액(KRW)', 'amountKrw', fmt: fmtMoney, numeric: true),
                Col('기간', (c) => c['startDate'], text: (c) => '${c['startDate']} ~ ${c['endDate']}'),
                Col('프로젝트', (c) => c['projectId'], text: (c) => c['projectId'] == null ? '—' : short(c['projectId'])),
              ],
            ),
          );
        },
      );
}
