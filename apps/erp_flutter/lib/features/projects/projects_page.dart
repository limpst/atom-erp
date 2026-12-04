import 'package:material_ui/material_ui.dart';

import '../../api/labels.dart';
import '../../api/models.dart';
import '../../auth/dev_users.dart';
import '../../l10n/l10n.dart';
import '../../widgets/common.dart';
import '../../widgets/data_table_view.dart';
import '../../widgets/loader.dart';
import '../../widgets/pickers.dart';
import '../../widgets/role_gate.dart';

/// 서비스 유형 선택지 — 현재 화면 언어. 키 = 서버 코드(PRECISE_DIAG · PRECISE_INSP · SEISMIC_EVAL).
/// ko 값은 예전 const serviceTypes 와 같다(예: 'PRECISE_DIAG 정밀안전진단'). sal estimates_page 도 이것을 쓴다(묶음 Y2).
Map<String, String> get serviceTypeOptions {
  final t = AppLocale.strings;
  return {'PRECISE_DIAG': t.prjServicePreciseDiag, 'PRECISE_INSP': t.prjServicePreciseInsp, 'SEISMIC_EVAL': t.prjServiceSeismicEval};
}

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
    final t = context.l10n;
    final f = await formDialog(context, t.prjCreateTitle, [
      FSpec('name', t.prjName, required: true),
      FSpec('clientId', t.prjClient, kind: FKind.select, options: {for (final c in clients) c.id: '${c.clientNo} ${c.name}'}),
      FSpec('serviceType', 'Service type', kind: FKind.select, options: serviceTypeOptions),
      FSpec('startDate', t.prjStartDate, kind: FKind.date),
      FSpec('endDate', t.prjEndDate, kind: FKind.date),
      FSpec('contractAmount', t.prjContractAmountWon, kind: FKind.number),
    ], submit: t.prjCreateSubmit);
    if (f == null || !mounted) return;
    await act(context, () => context.api.core.createProject(CreateProjectRequest(
          name: f['name'], serviceType: f['serviceType'], clientId: f['clientId'] ?? '',
          startDate: f['startDate'], endDate: f['endDate'], contractAmount: f['contractAmount'],
        )), ok: (p) => t.prjCreated(p.projectNo), then: () => setState(() => _v++));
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
          final t = context.l10n;
          final cn = {for (final c in cs) c.id: c.name};
          return PageScaffold(title: t.navProjects, actions: [
            SizedBox(
              width: 200,
              child: DropdownButtonFormField<String?>(
                initialValue: _status,
                isExpanded: true, // 글자 200 % 에서 넘치지 않게(WCAG 1.4.4)
                decoration: InputDecoration(labelText: t.prjStatus, isDense: true),
                items: [
                  DropdownMenuItem(value: null, child: Text(t.prjAll)),
                  for (final e in coreProjectStatusLabel.entries) DropdownMenuItem(value: e.key, child: Text(e.value)),
                ],
                onChanged: (v) => setState(() => _status = v),
              ),
            ),
            if (context.hasRole(['SALES', 'PM']))
              FilledButton.icon(onPressed: () => _create(cs), icon: const Icon(Icons.add), label: Text(t.prjNew)),
          ], children: [
            Section(
              title: t.prjList,
              child: DataTableView<Project>(
                rows: ps,
                onTap: (p) => context.go('/projects/${p.id}'),
                columns: [
                  Col(t.prjNo, (p) => p.projectNo),
                  Col(t.prjName, (p) => p.name),
                  Col('Service type', (p) => p.serviceType),
                  Col(t.prjClient, (p) => cn[p.clientId] ?? short(p.clientId)),
                  Col(t.prjStatus, (p) => p.status, cell: (p) => StatusBadge(lbl(coreProjectStatusLabel, p.status), tone: projectTone(p.status))),
                  Col(t.prjPeriod, (p) => p.startDate, text: (p) => '${fmtDate(p.startDate)} ~ ${fmtDate(p.endDate)}'),
                  Col(t.prjContractAmount, (p) => p.contractAmount, text: (p) => fmtMoney(p.contractAmount), numeric: true),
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
    final t = context.l10n;
    final f = await formDialog(context, t.prjAssign, [
      FSpec('employeeId', t.prjEmployee, kind: FKind.select, options: {for (final u in devUsers.where((u) => !u.roles.contains('CUSTOMER'))) u.id: '${u.name} (${u.roles.join(',')})'}),
      FSpec('roleInProject', t.prjRole, kind: FKind.select, options: coreRoleInProjectLabel, initial: 'PART'),
      FSpec('fromDate', t.prjStartDate, kind: FKind.date, initial: todayIso(), required: true),
      FSpec('toDate', t.prjEndDate, kind: FKind.date, initial: '${DateTime.now().year}-12-31', required: true),
    ], submit: t.prjAssignSubmit);
    if (f == null || !mounted) return;
    await act(context, () => context.api.core.assignMember(widget.id, f), ok: (_) => t.prjAssignDone, then: _bump);
  }

  @override
  Widget build(BuildContext context) {
    final t = context.l10n;
    return Loader<Project>(
      deps: [widget.id, _v],
      load: () => context.api.core.project(widget.id),
      builder: (context, p, _) => PageScaffold(title: t.prjDetailTitle(p.projectNo), children: [
        Section(
          title: p.name,
          actions: [StatusBadge(lbl(coreProjectStatusLabel, p.status), tone: projectTone(p.status))],
          child: KvList({
            'Service type': p.serviceType, t.prjPeriod: '${fmtDate(p.startDate)} ~ ${fmtDate(p.endDate)}',
            t.prjContractAmount: '${fmtMoney(p.contractAmount)} ${p.currency}', 'PM': short(p.pmId), 'version': p.version,
          }),
        ),
        Tabs(tabs: {
          t.prjTabMembers: (c) => Loader<List<Json>>(
                deps: [_v],
                load: () => c.api.core.members(widget.id),
                builder: (c, rows, _) => Section(
                  title: t.prjTabMembers,
                  actions: [if (c.hasRole(['EXEC', 'ADMIN', 'PM'])) OutlinedButton(key: const ValueKey('prj-assign'), onPressed: _assign, child: Text(t.prjAssign))], // 투입 배정 = EXEC · ADMIN · PM(erp-web ProjectDetailPage)
                  child: DataTableView<Json>(rows: rows, columns: [
                    jc(t.prjEmpNo, 'empNo'),
                    Col(t.prjName, (r) => devUsers.where((u) => u.id == r['employeeId']).map((u) => u.name).firstOrNull ?? short(r['employeeId'])),
                    jc(t.prjRole, 'roleInProject', fmt: (v) => lbl(coreRoleInProjectLabel, v)),
                    Col(t.prjPeriod, (r) => r['fromDate'], text: (r) => '${r['fromDate']} ~ ${r['toDate']}'),
                  ]),
                ),
              ),
          t.prjTabBudget: (c) => _BudgetTab(projectId: widget.id, v: _v, onChanged: _bump),
          t.prjTabProfit: (c) => Loader<Json>(
                load: () => c.api.cst.profitability(widget.id),
                builder: (c, d, _) => Section(
                  title: t.prjProfitTitle,
                  child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
                    Wrap(spacing: 8, runSpacing: 8, children: [
                      Kpi(t.prjContractAmount, fmtMoney(d['contractAmountKrw'])),
                      Kpi('BAC', fmtMoney(d['bacKrw'])),
                      Kpi('AC (${d['basis']})', fmtMoney(d['acKrw'])),
                      Kpi(t.prjMargin, fmtMoney(d['marginKrw']), tone: ((d['marginKrw'] as num?) ?? 0) < 0 ? Tone.danger : Tone.ok),
                      Kpi(t.prjMarginPct, d['marginPct'] == null ? '—' : '${fmtNum(d['marginPct'])}%'),
                      Kpi(t.prjMandays, fmtNum(d['mandays'])),
                    ]),
                    const SizedBox(height: 8),
                    DataTableView<MapEntry<String, dynamic>>(
                      searchable: false,
                      rows: asJson(d['byElement']).entries.toList(),
                      columns: [Col(t.prjCostElement, (e) => e.key), Col(t.prjAmount, (e) => e.value, text: (e) => fmtMoney(e.value), numeric: true)],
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
                      DataTableView<Json>(rows: asList(a['alerts']), searchable: false, empty: t.prjNoAlerts, columns: [
                        jc(t.prjCode, 'code'), jc(t.prjGrade, 'level'), jc('WBS', 'wbs'), jc(t.prjMessage, 'message'),
                      ]),
                    ]),
                  );
                },
              ),
          t.prjTabLedger: (c) => Loader<List<Json>>(
                load: () => c.api.cst.ledger(widget.id),
                builder: (c, rows, _) => Section(title: t.prjLedgerTitle, child: ledgerTable(rows)),
              ),
        }),
      ]),
    );
  }
}

/// 원가 원장 표(cst 화면도 쓴다). 칸 이름은 현재 화면 언어.
Widget ledgerTable(List<Json> rows) {
  final t = AppLocale.strings;
  return DataTableView<Json>(rows: rows, columns: [
    jc(t.prjPeriod, 'periodYm'),
    jc(t.prjPostingDate, 'postingDate'),
    jc(t.prjSource, 'sourceType'),
    jc(t.prjCostElement, 'costElement'),
    Col(t.prjEmployee, (r) => r['employeeId'], text: (r) => short(r['employeeId'])),
    jc(t.prjGrade, 'gradeCode'),
    jc(t.prjHours, 'hours', fmt: fmtNum, numeric: true),
    jc(t.prjStdAmount, 'amountStdKrw', fmt: fmtMoney, numeric: true),
    Col(t.prjActualAmount, (r) => r['amountKrw'], text: (r) => r['amountKrwMasked'] == true ? t.prjMasked : fmtMoney(r['amountKrw']), numeric: true),
    Col(t.prjReversal, (r) => r['reversalOf'], text: (r) => r['reversalOf'] == null ? '' : '↩ ${short(r['reversalOf'])}'),
    Col('flags', (r) => asList(r['flags']).join(','), text: (r) => ((r['flags'] as List?) ?? const []).join(', ')),
  ]);
}

class _BudgetTab extends StatelessWidget {
  const _BudgetTab({required this.projectId, required this.v, required this.onChanged});
  final String projectId;
  final int v;
  final VoidCallback onChanged;
  @override
  Widget build(BuildContext context) {
    final t = context.l10n;
    return Loader<List<Json>>(
      deps: [v],
      load: () => context.api.cst.budgets(projectId),
      builder: (context, revs, _) => Section(
        title: t.prjBudgetTitle,
        child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
          if (revs.isEmpty) Text(t.prjBudgetEmpty),
          for (final b in revs)
            ExpansionTile(
              title: Text(t.prjBudgetRevTitle('${b['revNo']}', '${b['status']}', fmtMoney(b['bacKrw']), fmtNum(b['expectedMarginPct']))),
              subtitle: Text(t.prjBudgetApproved(short(b['approvedBy']), fmtDateTime(b['approvedAt']))),
              trailing: Wrap(spacing: 4, children: [
                if (b['status'] == 'DRAFT' && context.hasRole(['PM', 'ADMIN', 'FIN']))
                  OutlinedButton(
                    onPressed: () => act(context, () => context.api.cst.submitBudget(projectId, b), ok: (r) => t.prjSubmitted('${r['status']}'), then: onChanged),
                    child: Text(t.prjSubmit),
                  ),
                if ((b['status'] == 'SUBMITTED' || b['status'] == 'REVIEWED') && context.hasRole(['EXEC', 'ADMIN', 'FIN']))
                  Builder(builder: (context) {
                    // CST-01: 작성 · 상신자는 결재할 수 없다(서버도 거부)
                    final block = selfApprovalBlock(context.me, [b['createdBy'], b['submittedBy']], t.prjSelfApprovalBlocked);
                    return Tooltip(
                      message: block ?? '',
                      child: FilledButton(
                        key: ValueKey('budget-approve-${b['id']}'),
                        onPressed: block != null
                            ? null
                            : () => act(context, () => context.api.cst.approveBudget(projectId, b), ok: (r) => t.prjApproved('${r['status']}'), then: onChanged),
                        child: Text(t.prjApprove),
                      ),
                    );
                  }),
              ]),
              children: [
                DataTableView<Json>(searchable: false, rows: asList(b['wbs']), columns: [
                  jc('WBS', 'code'), jc(t.prjName, 'name'), jc(t.prjWeight, 'weightPct', fmt: (v) => '${fmtNum(v)}%', numeric: true),
                  jc(t.prjMilestone, 'milestoneEvent'), jc(t.prjBudget, 'budgetKrw', fmt: fmtMoney, numeric: true),
                ]),
              ],
            ),
        ]),
      ),
    );
  }
}
