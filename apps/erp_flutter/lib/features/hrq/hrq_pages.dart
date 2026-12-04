import 'package:material_ui/material_ui.dart';

import '../../api/labels.dart';
import '../../l10n/l10n.dart';
import '../../widgets/common.dart';
import '../../widgets/data_table_view.dart';
import '../../widgets/line_chart.dart';
import '../../widgets/loader.dart';
import '../../widgets/pickers.dart';
import '../cst/cst_pages.dart' show prevMonth, ymKey, ymLabel;
import 'hrq_l10n.dart';

const empStatusLabel = HrqLabelMap({'ACTIVE': '재직', 'LEAVE': '휴직', 'RESIGN_PLANNED': '퇴사 예정', 'RESIGNED': '퇴사'}, _empStatusTr);

String? _empStatusTr(AppLocalizations t, String c) => switch (c) {
      'ACTIVE' => t.hrqEmpActive,
      'LEAVE' => t.hrqEmpLeave,
      'RESIGN_PLANNED' => t.hrqEmpResignPlanned,
      'RESIGNED' => t.hrqEmpResigned,
      _ => null,
    };

/// 자격 만료 표시: 만료 = danger · 90일 이내 = warn
(String, Tone) credentialChip(Json c, String today) {
  final t = AppLocale.strings;
  final st = '${c['status']}';
  final exp = c['expires_on'] as String?;
  if (st == 'EXPIRED' || (exp != null && exp.compareTo(today) < 0)) return (t.hrqCredExpired, Tone.danger);
  if (st == 'PENDING') return (t.hrqCredPending, Tone.warn);
  if (st == 'REJECTED' || st == 'REVOKED') return (lbl(hrqCredStatusLabel, st), Tone.danger);
  if (exp != null) {
    final days = DateTime.parse(exp).difference(DateTime.parse(today)).inDays;
    if (days <= 90) return (t.hrqCredExpiresIn('$days'), Tone.warn);
  }
  return (lbl(hrqCredStatusLabel, st), Tone.ok);
}

/// 인력 KPI 수(erp-web HrqPeoplePage): 승인 대기 = PENDING, 90일 내 만료 = 만료 전 90일 이내(PENDING 아님), 만료 = 만료됨
({int employees, int pending, int expiring, int expired}) hrqPeopleKpi(List<Json> employees, List<Json> credentials, String today) {
  var pending = 0, expiring = 0, expired = 0;
  for (final c in credentials) {
    final st = '${c['status']}';
    if (st == 'PENDING') {
      pending++;
      continue;
    }
    if (st == 'REJECTED' || st == 'REVOKED' || st == 'SUPERSEDED') continue;
    final (_, tone) = credentialChip(c, today);
    if (tone == Tone.danger) expired++;
    if (tone == Tone.warn) expiring++;
  }
  return (employees: employees.length, pending: pending, expiring: expiring, expired: expired);
}

class HrqPeoplePage extends StatefulWidget {
  const HrqPeoplePage({super.key});
  @override
  State<HrqPeoplePage> createState() => _HrqPeoplePageState();
}

class _HrqPeoplePageState extends State<HrqPeoplePage> {
  String? _st;
  int _v = 0;
  void _bump() => setState(() => _v++);

  @override
  Widget build(BuildContext context) {
    final api = context.api.hrq;
    final today = todayIso();
    final canApprove = context.hasRole(['ADMIN', 'QA', 'SYSADMIN']);
    final t = context.l10n;
    return PageScaffold(title: t.hrqPeopleTitle, children: [
      // 인력 KPI(erp-web HrqPeoplePage, 묶음 AI): 직원 · 승인 대기 · 90일 내 만료 · 만료
      Loader<(List<Json>, List<Json>)>(
        deps: [_v],
        load: () async => (await api.employees(), await api.credentials()),
        builder: (c, d, _) {
          final k = hrqPeopleKpi(d.$1, d.$2, today);
          return Wrap(key: const ValueKey('hrq-kpis'), spacing: 8, runSpacing: 8, children: [
            Kpi(t.aiHrqKpiEmployees, t.aiHrqPersons('${k.employees}')),
            Kpi(t.aiHrqKpiPending, t.aiHrqCount('${k.pending}'), tone: k.pending > 0 ? Tone.info : Tone.none),
            Kpi(t.aiHrqKpiExpiring, t.aiHrqCount('${k.expiring}'), tone: k.expiring > 0 ? Tone.warn : Tone.none),
            Kpi(t.aiHrqKpiExpired, t.aiHrqCount('${k.expired}'), tone: k.expired > 0 ? Tone.danger : Tone.none),
          ]);
        },
      ),
      const SizedBox(height: 8),
      Tabs(tabs: {
        t.hrqTabRoster: (c) => Loader<List<Json>>(
              load: () => api.employees(),
              builder: (c, rows, _) => DataTableView<Json>(rows: rows, columns: [
                jc(t.hrqEmpNo, 'empNo'),
                jc(t.hrqName, 'name'),
                jc(t.hrqField, 'field'),
                jc(t.hrqEmployment, 'employmentType'),
                Col(t.hrqStatus, (e) => e['status'], cell: (e) => StatusBadge(empStatusLabel['${e['status']}'] ?? '${e['status']}', tone: e['status'] == 'ACTIVE' ? Tone.ok : Tone.warn)),
                Col(t.hrqRegisteredField, (e) => e['registeredField'] == true ? t.hrqYes : ''),
                jc(t.hrqHiredOn, 'hiredOn'),
                Col(t.hrqResignedOn, (e) => e['resignedOn'] ?? e['resignPlannedOn']),
              ]),
            ),
        t.hrqCredential: (c) => Loader<List<Json>>(
              deps: [_st, _v],
              load: () => api.credentials(status: _st),
              builder: (c, rows, _) => Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
                Wrap(spacing: 6, children: [
                  for (final s in [null, ...hrqCredStatusLabel.keys])
                    ChoiceChip(label: Text(s == null ? t.hrqAll : hrqCredStatusLabel[s]!), selected: _st == s, onSelected: (_) => setState(() => _st = s)),
                ]),
                const SizedBox(height: 8),
                DataTableView<Json>(rows: rows, columns: [
                  Col(t.hrqEmployee, (r) => '${r['emp_no']} ${r['employee_name']}'),
                  Col(t.hrqCredential, (r) => '${r['type_code']} ${r['type_name']}'),
                  jc(t.hrqCertNo, 'cert_no'),
                  jc(t.hrqAcquired, 'acquired_on'),
                  jc(t.hrqExpiresOn, 'expires_on'),
                  Col(t.hrqStatus, (r) => r['status'], cell: (r) {
                    final (text, tone) = credentialChip(r, today);
                    return StatusBadge(text, tone: tone);
                  }),
                  jc(t.hrqRejectReason, 'reject_reason'),
                ], actions: (r) => [
                  if (r['status'] == 'PENDING' && canApprove) ...[
                    TextButton(onPressed: () => act(c, () => api.approveCredential('${r['id']}'), ok: (_) => t.hrqApprove, then: _bump), child: Text(t.hrqApprove)),
                    TextButton(
                      onPressed: () async {
                        final f = await formDialog(c, t.hrqCredRejectTitle, [FSpec('reason', t.hrqReason, required: true)], submit: t.hrqReject);
                        if (f == null || !c.mounted) return;
                        await act(c, () => api.rejectCredential('${r['id']}', f['reason']), ok: (_) => t.hrqReject, then: _bump);
                      },
                      child: Text(t.hrqReject),
                    ),
                  ],
                ]),
              ]),
            ),
      }),
    ]);
  }
}

class HrqCompliancePage extends StatefulWidget {
  const HrqCompliancePage({super.key});
  @override
  State<HrqCompliancePage> createState() => _HrqCompliancePageState();
}

class _HrqCompliancePageState extends State<HrqCompliancePage> {
  String? _date;

  static int shortage(Json e) => asList(e['fields']).expand((f) => asList(f['outcomes'])).fold(0, (s, o) => s + ((o['shortage'] as num?)?.toInt() ?? 0));
  static int required(Json e) => asList(e['fields']).expand((f) => asList(f['outcomes'])).fold(0, (s, o) => s + ((asJson(o['rule'])['minCount'] as num?)?.toInt() ?? 0));

  @override
  Widget build(BuildContext context) {
    final api = context.api.hrq;
    final t = context.l10n;
    return PageScaffold(title: t.hrqComplianceTitle, actions: [
      SizedBox(width: 160, child: TextField(decoration: InputDecoration(isDense: true, labelText: t.hrqBaseDate, hintText: 'yyyy-MM-dd'), onSubmitted: (v) => setState(() => _date = v.trim().isEmpty ? null : v.trim()))),
    ], children: [
      Banner2(t.hrqComplianceBanner, tone: Tone.warn),
      Loader<Json>(
        deps: [_date],
        load: () => api.compliance(date: _date),
        builder: (context, e, _) => Section(
          title: t.hrqComplianceToday('${e['date']}'),
          actions: [StatusBadge(e['allSatisfied'] == true ? t.hrqAllMet : t.hrqShortBy('${shortage(e)}'), tone: e['allSatisfied'] == true ? Tone.ok : Tone.danger)],
          child: DataTableView<Json>(
            rows: [
              for (final f in asList(e['fields']))
                for (final o in asList(f['outcomes'])) {...o, '_field': f['field'], '_ok': f['satisfied']}
            ],
            columns: [
              jc(t.hrqField, '_field'),
              Col(t.hrqMinGrade, (o) => asJson(o['rule'])['minGrade'], text: (o) => lbl(hrqGradeLabel, asJson(o['rule'])['minGrade'])),
              Col(t.hrqRequired, (o) => asJson(o['rule'])['minCount'], numeric: true),
              Col(t.hrqAssignedEmpNos, (o) => ((o['assignedEmpNos'] as List?) ?? const []).join(', ')),
              jc(t.hrqShortage, 'shortage', numeric: true),
              Col(t.hrqVerdict, (o) => o['shortage'], cell: (o) => StatusBadge(((o['shortage'] as num?) ?? 0) == 0 ? t.hrqPass : t.hrqFail, tone: ((o['shortage'] as num?) ?? 0) == 0 ? Tone.ok : Tone.danger)),
              Col(t.hrqBasis, (o) => asJson(o['rule'])['legalReference']),
            ],
          ),
        ),
      ),
      Loader<Json>(
        load: () => api.forecast(),
        builder: (context, fc, _) {
          final series = asList(fc['series']);
          return Section(
            title: t.hrqForecastTitle,
            actions: [StatusBadge(fc['firstShortfall'] == null ? t.hrqNoShortfall : t.hrqFirstShortfall('${fc['firstShortfall']}'), tone: fc['firstShortfall'] == null ? Tone.ok : Tone.danger)],
            child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
              if (series.isNotEmpty)
                LineChart(
                  height: 180,
                  yTitle: t.hrqUnitPersons,
                  xLabels: [for (final s in series) '${s['date']}'],
                  series: [
                    Series(t.hrqSeriesRequired, [for (final s in series) required(s)], Colors.blue),
                    Series(t.hrqSeriesShort, [for (final s in series) shortage(s)], Colors.red),
                  ],
                ),
              DataTableView<Json>(searchable: false, rows: [for (final s in series) {'date': s['date'], 'required': required(s), 'shortage': shortage(s), 'ok': s['allSatisfied']}], columns: [
                jc(t.hrqChangePoint, 'date'), jc(t.hrqRequired, 'required', numeric: true), jc(t.hrqShortage, 'shortage', numeric: true),
                Col(t.hrqVerdict, (r) => r['ok'], text: (r) => r['ok'] == true ? t.hrqPass : t.hrqFail),
              ]),
            ]),
          );
        },
      ),
    ]);
  }
}

class HrqMonthClosePage extends StatefulWidget {
  const HrqMonthClosePage({super.key});
  @override
  State<HrqMonthClosePage> createState() => _HrqMonthClosePageState();
}

class _HrqMonthClosePageState extends State<HrqMonthClosePage> {
  int _v = 0;
  void _bump() => setState(() => _v++);

  @override
  Widget build(BuildContext context) {
    final api = context.api.hrq;
    final t = context.l10n;
    return PageScaffold(title: t.hrqMonthCloseTitle, actions: [
      if (context.hasRole(['ADMIN']))
        FilledButton(
          onPressed: () async {
            final f = await formDialog(context, t.hrqMonthCloseRunTitle, [FSpec('ym', t.hrqMonthYm, initial: prevMonth(), required: true)], submit: t.hrqCloseSubmit);
            if (f == null || !context.mounted) return;
            await act(context, () => api.closeMonth(ymKey(f['ym'])), ok: (r) => t.hrqMonthClosedMsg(ymLabel(r['yearMonth']), fmtNum(r['totalMandays']), '${r['lockedEntries']}'), then: _bump);
          },
          child: Text(t.hrqMonthCloseRun),
        ),
    ], children: [
      Banner2(t.hrqMonthCloseBanner),
      Loader<List<Json>>(
        deps: [_v],
        load: () => api.monthCloses(),
        builder: (context, rows, _) => Section(
          title: t.hrqMonthCloseHistory,
          child: DataTableView<Json>(rows: rows, columns: [
            Col(t.hrqMonth, (m) => m['year_month'], text: (m) => ymLabel(m['year_month'])),
            Col(t.hrqStatus, (m) => m['status'], cell: (m) => StatusBadge({'OPEN': t.hrqStOpen, 'CLOSED': t.hrqStClosed, 'REOPENED': t.hrqStReopened}['${m['status']}'] ?? '${m['status']}', tone: m['status'] == 'CLOSED' ? Tone.ok : Tone.warn)),
            jc(t.hrqMandays, 'total_mandays', fmt: fmtNum, numeric: true),
            jc(t.hrqClosedAt, 'closed_at', fmt: fmtDateTime),
            jc(t.hrqReopenedAt, 'reopened_at', fmt: fmtDateTime),
            jc(t.hrqReason, 'reopen_reason'),
          ], actions: (m) => [
            if (m['status'] == 'CLOSED' && context.hasRole(['SYSADMIN', 'EXEC']))
              TextButton(
                onPressed: () async {
                  final f = await formDialog(context, t.hrqReopenTitle(ymLabel(m['year_month'])), [FSpec('reason', t.hrqReason, required: true)], submit: t.hrqReopen);
                  if (f == null || !context.mounted) return;
                  await act(context, () => api.reopenMonth('${m['year_month']}', f['reason']), ok: (_) => t.hrqReopen, then: _bump);
                },
                child: Text(t.hrqReopen),
              ),
          ]),
        ),
      ),
    ]);
  }
}
