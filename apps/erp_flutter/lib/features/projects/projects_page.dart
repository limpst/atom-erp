import 'package:material_ui/material_ui.dart';

import '../../api/labels.dart';
import '../../api/models.dart';
import '../../auth/dev_users.dart';
import '../../widgets/common.dart';
import '../../widgets/data_table_view.dart';
import '../../widgets/loader.dart';
import '../../widgets/pickers.dart';
import '../../widgets/role_gate.dart';

const serviceTypes = {'PRECISE_DIAG': 'PRECISE_DIAG 정밀안전진단', 'PRECISE_INSP': 'PRECISE_INSP 정밀안전점검', 'SEISMIC_EVAL': 'SEISMIC_EVAL 내진성능평가'};

Tone projectTone(String s) => s == 'DELIVERED' || s == 'CLOSED' ? Tone.ok : (s == 'CANCELLED' ? Tone.danger : Tone.info);

class ProjectsPage extends StatefulWidget {
  const ProjectsPage({super.key});
  @override
  State<ProjectsPage> createState() => _ProjectsPageState();
}

class _ProjectsPageState extends State<ProjectsPage> {
  String? _status;
  int _v = 0;

  Future<void> _create(List<Client> clients) async {
    final f = await formDialog(context, '새 프로젝트 (core:project:create)', [
      const FSpec('name', '이름', required: true),
      FSpec('clientId', '고객', kind: FKind.select, options: {for (final c in clients) c.id: '${c.clientNo} ${c.name}'}),
      const FSpec('serviceType', 'Service type', kind: FKind.select, options: serviceTypes),
      const FSpec('startDate', '시작일', kind: FKind.date),
      const FSpec('endDate', '종료일', kind: FKind.date),
      const FSpec('contractAmount', '계약 금액(원)', kind: FKind.number),
    ], submit: '생성');
    if (f == null || !mounted) return;
    await act(context, () => context.api.core.createProject(CreateProjectRequest(
          name: f['name'], serviceType: f['serviceType'], clientId: f['clientId'] ?? '',
          startDate: f['startDate'], endDate: f['endDate'], contractAmount: f['contractAmount'],
        )), ok: (p) => '프로젝트 생성 ${p.projectNo}', then: () => setState(() => _v++));
  }

  @override
  Widget build(BuildContext context) => Loader<(List<Project>, List<Client>)>(
        deps: [_status, _v],
        load: () async {
          final api = context.api;
          final ps = await api.core.projects(status: _status);
          List<Client> cs = const [];
          try {
            cs = await api.core.clients();
          } catch (_) {}
          return (ps, cs);
        },
        builder: (context, d, reload) {
          final (ps, cs) = d;
          final cn = {for (final c in cs) c.id: c.name};
          return PageScaffold(title: '프로젝트', actions: [
            SizedBox(
              width: 200,
              child: DropdownButtonFormField<String?>(
                initialValue: _status,
                isExpanded: true, // 글자 200 % 에서 넘치지 않게(WCAG 1.4.4)
                decoration: const InputDecoration(labelText: '상태', isDense: true),
                items: [
                  const DropdownMenuItem(value: null, child: Text('전체')),
                  for (final e in coreProjectStatusLabel.entries) DropdownMenuItem(value: e.key, child: Text(e.value)),
                ],
                onChanged: (v) => setState(() => _status = v),
              ),
            ),
            if (context.hasRole(['SALES', 'PM']))
              FilledButton.icon(onPressed: () => _create(cs), icon: const Icon(Icons.add), label: const Text('새 프로젝트')),
          ], children: [
            Section(
              title: '프로젝트 목록',
              child: DataTableView<Project>(
                rows: ps,
                onTap: (p) => context.go('/projects/${p.id}'),
                columns: [
                  Col('번호', (p) => p.projectNo),
                  Col('이름', (p) => p.name),
                  Col('Service type', (p) => p.serviceType),
                  Col('고객', (p) => cn[p.clientId] ?? short(p.clientId)),
                  Col('상태', (p) => p.status, cell: (p) => StatusBadge(lbl(coreProjectStatusLabel, p.status), tone: projectTone(p.status))),
                  Col('기간', (p) => p.startDate, text: (p) => '${fmtDate(p.startDate)} ~ ${fmtDate(p.endDate)}'),
                  Col('계약 금액', (p) => p.contractAmount, text: (p) => fmtMoney(p.contractAmount), numeric: true),
                ],
              ),
            ),
          ]);
        },
      );
}

class ProjectDetailPage extends StatefulWidget {
  const ProjectDetailPage({super.key, required this.id});
  final String id;
  @override
  State<ProjectDetailPage> createState() => _ProjectDetailPageState();
}

class _ProjectDetailPageState extends State<ProjectDetailPage> {
  int _v = 0;
  void _bump() => setState(() => _v++);

  Future<void> _assign() async {
    final f = await formDialog(context, '인원 투입', [
      FSpec('employeeId', '직원', kind: FKind.select, options: {for (final u in devUsers.where((u) => !u.roles.contains('CUSTOMER'))) u.id: '${u.name} (${u.roles.join(',')})'}),
      FSpec('roleInProject', '역할', kind: FKind.select, options: coreRoleInProjectLabel, initial: 'PART'),
      FSpec('fromDate', '시작일', kind: FKind.date, initial: todayIso(), required: true),
      FSpec('toDate', '종료일', kind: FKind.date, initial: '${DateTime.now().year}-12-31', required: true),
    ], submit: '투입');
    if (f == null || !mounted) return;
    await act(context, () => context.api.core.assignMember(widget.id, f), ok: (_) => '투입 완료', then: _bump);
  }

  @override
  Widget build(BuildContext context) => Loader<Project>(
        deps: [widget.id, _v],
        load: () => context.api.core.project(widget.id),
        builder: (context, p, _) => PageScaffold(title: '프로젝트 ${p.projectNo}', children: [
          Section(
            title: p.name,
            actions: [StatusBadge(lbl(coreProjectStatusLabel, p.status), tone: projectTone(p.status))],
            child: KvList({
              'Service type': p.serviceType, '기간': '${fmtDate(p.startDate)} ~ ${fmtDate(p.endDate)}',
              '계약 금액': '${fmtMoney(p.contractAmount)} ${p.currency}', 'PM': short(p.pmId), 'version': p.version,
            }),
          ),
          Tabs(tabs: {
            '투입 인원': (c) => Loader<List<Json>>(
                  deps: [_v],
                  load: () => c.api.core.members(widget.id),
                  builder: (c, rows, _) => Section(
                    title: '투입 인원',
                    actions: [OutlinedButton(onPressed: _assign, child: const Text('인원 투입'))],
                    child: DataTableView<Json>(rows: rows, columns: [
                      jc('사번', 'empNo'),
                      Col('이름', (r) => devUsers.where((u) => u.id == r['employeeId']).map((u) => u.name).firstOrNull ?? short(r['employeeId'])),
                      jc('역할', 'roleInProject', fmt: (v) => lbl(coreRoleInProjectLabel, v)),
                      Col('기간', (r) => r['fromDate'], text: (r) => '${r['fromDate']} ~ ${r['toDate']}'),
                    ]),
                  ),
                ),
            '실행예산': (c) => _BudgetTab(projectId: widget.id, v: _v, onChanged: _bump),
            '수익성': (c) => Loader<Json>(
                  load: () => c.api.cst.profitability(widget.id),
                  builder: (c, d, _) => Section(
                    title: '수익성 (profitability)',
                    child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
                      Wrap(spacing: 8, runSpacing: 8, children: [
                        Kpi('계약 금액', fmtMoney(d['contractAmountKrw'])),
                        Kpi('BAC', fmtMoney(d['bacKrw'])),
                        Kpi('AC (${d['basis']})', fmtMoney(d['acKrw'])),
                        Kpi('이익', fmtMoney(d['marginKrw']), tone: ((d['marginKrw'] as num?) ?? 0) < 0 ? Tone.danger : Tone.ok),
                        Kpi('이익률', d['marginPct'] == null ? '—' : '${fmtNum(d['marginPct'])}%'),
                        Kpi('인·일', fmtNum(d['mandays'])),
                      ]),
                      const SizedBox(height: 8),
                      DataTableView<MapEntry<String, dynamic>>(
                        searchable: false,
                        rows: asJson(d['byElement']).entries.toList(),
                        columns: [Col('원가 요소', (e) => e.key), Col('금액', (e) => e.value, text: (e) => fmtMoney(e.value), numeric: true)],
                      ),
                    ]),
                  ),
                ),
            'EVM': (c) => Loader<Json>(
                  load: () => c.api.cst.evm(widget.id),
                  builder: (c, d, _) {
                    final r = asJson(d['result']);
                    final a = asJson(d['assessment']);
                    final lv = '${a['level']}';
                    return Section(
                      title: 'EVM (${d['asOf']} · Rev.${d['budgetRevNo']} · AC ${d['acBasis']})',
                      actions: [StatusBadge(lv, tone: lv == 'GREEN' ? Tone.ok : (lv == 'YELLOW' ? Tone.warn : Tone.danger))],
                      child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
                        Wrap(spacing: 8, runSpacing: 8, children: [
                          for (final k in ['bac', 'pv', 'ev', 'ac', 'cv', 'sv', 'eac', 'etc', 'vac']) Kpi(k.toUpperCase(), fmtMoney(r[k])),
                          for (final k in ['cpi', 'spi', 'tcpi']) Kpi(k.toUpperCase(), fmtNum(r[k], 3)),
                        ]),
                        const SizedBox(height: 8),
                        DataTableView<Json>(rows: asList(a['alerts']), searchable: false, empty: '경보 없음', columns: [
                          jc('코드', 'code'), jc('등급', 'level'), jc('WBS', 'wbs'), jc('내용', 'message'),
                        ]),
                      ]),
                    );
                  },
                ),
            '원가 원장': (c) => Loader<List<Json>>(
                  load: () => c.api.cst.ledger(widget.id),
                  builder: (c, rows, _) => Section(title: '원가 원장 (append-only ledger)', child: ledgerTable(rows)),
                ),
          }),
        ]),
      );
}

Widget ledgerTable(List<Json> rows) => DataTableView<Json>(rows: rows, columns: [
      jc('기간', 'periodYm'),
      jc('전기일', 'postingDate'),
      jc('출처', 'sourceType'),
      jc('원가 요소', 'costElement'),
      Col('직원', (r) => r['employeeId'], text: (r) => short(r['employeeId'])),
      jc('등급', 'gradeCode'),
      jc('시간', 'hours', fmt: fmtNum, numeric: true),
      jc('표준 금액', 'amountStdKrw', fmt: fmtMoney, numeric: true),
      Col('실 금액', (r) => r['amountKrw'], text: (r) => r['amountKrwMasked'] == true ? '(가림)' : fmtMoney(r['amountKrw']), numeric: true),
      Col('역분개', (r) => r['reversalOf'], text: (r) => r['reversalOf'] == null ? '' : '↩ ${short(r['reversalOf'])}'),
      Col('flags', (r) => asList(r['flags']).join(','), text: (r) => ((r['flags'] as List?) ?? const []).join(', ')),
    ]);

class _BudgetTab extends StatelessWidget {
  const _BudgetTab({required this.projectId, required this.v, required this.onChanged});
  final String projectId;
  final int v;
  final VoidCallback onChanged;
  @override
  Widget build(BuildContext context) => Loader<List<Json>>(
        deps: [v],
        load: () => context.api.cst.budgets(projectId),
        builder: (context, revs, _) => Section(
          title: '실행예산 (CST budget revisions)',
          child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
            if (revs.isEmpty) const Text('예산 리비전 없음(계약 서명 시 초안이 생깁니다)'),
            for (final b in revs)
              ExpansionTile(
                title: Text('Rev.${b['revNo']} · ${b['status']} · BAC ${fmtMoney(b['bacKrw'])} · 예상 이익률 ${fmtNum(b['expectedMarginPct'])}%'),
                subtitle: Text('승인 ${short(b['approvedBy'])} ${fmtDateTime(b['approvedAt'])}'),
                trailing: Wrap(spacing: 4, children: [
                  if (b['status'] == 'DRAFT' && context.hasRole(['PM', 'ADMIN', 'FIN']))
                    OutlinedButton(
                      onPressed: () => act(context, () => context.api.cst.submitBudget(projectId, b), ok: (r) => '제출 → ${r['status']}', then: onChanged),
                      child: const Text('제출'),
                    ),
                  if ((b['status'] == 'SUBMITTED' || b['status'] == 'REVIEWED') && context.hasRole(['EXEC', 'ADMIN', 'FIN']))
                    Builder(builder: (context) {
                      // CST-01: 작성 · 상신자는 결재할 수 없다(서버도 거부)
                      final block = selfApprovalBlock(context.me, [b['createdBy'], b['submittedBy']], '작성 · 상신자는 결재할 수 없습니다(CST-01)');
                      return Tooltip(
                        message: block ?? '',
                        child: FilledButton(
                          key: ValueKey('budget-approve-${b['id']}'),
                          onPressed: block != null
                              ? null
                              : () => act(context, () => context.api.cst.approveBudget(projectId, b), ok: (r) => '승인 → ${r['status']}', then: onChanged),
                          child: const Text('승인'),
                        ),
                      );
                    }),
                ]),
                children: [
                  DataTableView<Json>(searchable: false, rows: asList(b['wbs']), columns: [
                    jc('WBS', 'code'), jc('이름', 'name'), jc('비중', 'weightPct', fmt: (v) => '${fmtNum(v)}%', numeric: true),
                    jc('마일스톤', 'milestoneEvent'), jc('예산', 'budgetKrw', fmt: fmtMoney, numeric: true),
                  ]),
                ],
              ),
          ]),
        ),
      );
}
