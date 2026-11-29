import 'package:material_ui/material_ui.dart';

import '../../api/labels.dart';
import '../../widgets/common.dart';
import '../../widgets/data_table_view.dart';
import '../../widgets/line_chart.dart';
import '../../widgets/loader.dart';
import '../../widgets/pickers.dart';
import '../cst/cst_pages.dart' show prevMonth, ymKey, ymLabel;

const empStatusLabel = {'ACTIVE': '재직', 'LEAVE': '휴직', 'RESIGN_PLANNED': '퇴사 예정', 'RESIGNED': '퇴사'};

/// 자격 만료 표시: 만료 = danger · 90일 이내 = warn
(String, Tone) credentialChip(Json c, String today) {
  final st = '${c['status']}';
  final exp = c['expires_on'] as String?;
  if (st == 'EXPIRED' || (exp != null && exp.compareTo(today) < 0)) return ('만료', Tone.danger);
  if (st == 'PENDING') return ('승인 대기', Tone.warn);
  if (st == 'REJECTED' || st == 'REVOKED') return (lbl(hrqCredStatusLabel, st), Tone.danger);
  if (exp != null) {
    final days = DateTime.parse(exp).difference(DateTime.parse(today)).inDays;
    if (days <= 90) return ('만료 D-$days', Tone.warn);
  }
  return (lbl(hrqCredStatusLabel, st), Tone.ok);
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
    return PageScaffold(title: '인력 · 자격', children: [
      Tabs(tabs: {
        '직원 대장': (c) => Loader<List<Json>>(
              load: () => api.employees(),
              builder: (c, rows, _) => DataTableView<Json>(rows: rows, columns: [
                jc('사번', 'empNo'),
                jc('이름', 'name'),
                jc('분야', 'field'),
                jc('고용', 'employmentType'),
                Col('상태', (e) => e['status'], cell: (e) => StatusBadge(empStatusLabel['${e['status']}'] ?? '${e['status']}', tone: e['status'] == 'ACTIVE' ? Tone.ok : Tone.warn)),
                Col('등록 분야', (e) => e['registeredField'] == true ? '예' : ''),
                jc('입사', 'hiredOn'),
                Col('퇴사(예정)', (e) => e['resignedOn'] ?? e['resignPlannedOn']),
              ]),
            ),
        '자격': (c) => Loader<List<Json>>(
              deps: [_st, _v],
              load: () => api.credentials(status: _st),
              builder: (c, rows, _) => Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
                Wrap(spacing: 6, children: [
                  for (final s in [null, ...hrqCredStatusLabel.keys])
                    ChoiceChip(label: Text(s == null ? '전체' : hrqCredStatusLabel[s]!), selected: _st == s, onSelected: (_) => setState(() => _st = s)),
                ]),
                const SizedBox(height: 8),
                DataTableView<Json>(rows: rows, columns: [
                  Col('직원', (r) => '${r['emp_no']} ${r['employee_name']}'),
                  Col('자격', (r) => '${r['type_code']} ${r['type_name']}'),
                  jc('번호', 'cert_no'),
                  jc('취득', 'acquired_on'),
                  jc('만료', 'expires_on'),
                  Col('상태', (r) => r['status'], cell: (r) {
                    final (t, tone) = credentialChip(r, today);
                    return StatusBadge(t, tone: tone);
                  }),
                  jc('반려 사유', 'reject_reason'),
                ], actions: (r) => [
                  if (r['status'] == 'PENDING' && canApprove) ...[
                    TextButton(onPressed: () => act(c, () => api.approveCredential('${r['id']}'), ok: (_) => '승인', then: _bump), child: const Text('승인')),
                    TextButton(
                      onPressed: () async {
                        final f = await formDialog(c, '자격 반려', [const FSpec('reason', '사유', required: true)], submit: '반려');
                        if (f == null || !c.mounted) return;
                        await act(c, () => api.rejectCredential('${r['id']}', f['reason']), ok: (_) => '반려', then: _bump);
                      },
                      child: const Text('반려'),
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
    return PageScaffold(title: '등록요건 (안전진단전문기관)', actions: [
      SizedBox(width: 160, child: TextField(decoration: const InputDecoration(isDense: true, labelText: '기준일', hintText: 'yyyy-MM-dd'), onSubmitted: (v) => setState(() => _date = v.trim().isEmpty ? null : v.trim()))),
    ], children: [
      const Banner2('⚠️ 예시 기준 — 분야 · 등급별 최소 인원. 퇴사 예정 · 자격 만료를 반영해 1년 앞을 예측합니다.', tone: Tone.warn),
      Loader<Json>(
        deps: [_date],
        load: () => api.compliance(date: _date),
        builder: (context, e, _) => Section(
          title: '오늘 충족 현황 (분야 · 등급별) — ${e['date']}',
          actions: [StatusBadge(e['allSatisfied'] == true ? '모두 충족' : '미달 ${shortage(e)}명', tone: e['allSatisfied'] == true ? Tone.ok : Tone.danger)],
          child: DataTableView<Json>(
            rows: [
              for (final f in asList(e['fields']))
                for (final o in asList(f['outcomes'])) {...o, '_field': f['field'], '_ok': f['satisfied']}
            ],
            columns: [
              jc('분야', '_field'),
              Col('최소 등급', (o) => asJson(o['rule'])['minGrade'], text: (o) => lbl(hrqGradeLabel, asJson(o['rule'])['minGrade'])),
              Col('필요', (o) => asJson(o['rule'])['minCount'], numeric: true),
              Col('배정 사번', (o) => ((o['assignedEmpNos'] as List?) ?? const []).join(', ')),
              jc('부족', 'shortage', numeric: true),
              Col('판정', (o) => o['shortage'], cell: (o) => StatusBadge(((o['shortage'] as num?) ?? 0) == 0 ? '충족' : '미달', tone: ((o['shortage'] as num?) ?? 0) == 0 ? Tone.ok : Tone.danger)),
              Col('근거', (o) => asJson(o['rule'])['legalReference']),
            ],
          ),
        ),
      ),
      Loader<Json>(
        load: () => api.forecast(),
        builder: (context, fc, _) {
          final series = asList(fc['series']);
          return Section(
            title: '1년 예측 (변화점: 퇴사 예정일 · 자격 만료 · 등급 변경 · 규칙 시행일)',
            actions: [StatusBadge(fc['firstShortfall'] == null ? '기간 내 미달 없음' : '첫 미달 ${fc['firstShortfall']}', tone: fc['firstShortfall'] == null ? Tone.ok : Tone.danger)],
            child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
              if (series.isNotEmpty)
                LineChart(
                  height: 180,
                  yTitle: '명',
                  xLabels: [for (final s in series) '${s['date']}'],
                  series: [
                    Series('필요 인원(명)', [for (final s in series) required(s)], Colors.blue),
                    Series('미달 인원(명)', [for (final s in series) shortage(s)], Colors.red),
                  ],
                ),
              DataTableView<Json>(searchable: false, rows: [for (final s in series) {'date': s['date'], 'required': required(s), 'shortage': shortage(s), 'ok': s['allSatisfied']}], columns: [
                jc('변화점', 'date'), jc('필요', 'required', numeric: true), jc('부족', 'shortage', numeric: true),
                Col('판정', (r) => r['ok'], text: (r) => r['ok'] == true ? '충족' : '미달'),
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
    return PageScaffold(title: 'HRQ 월 마감 (타임시트 인·일)', actions: [
      if (context.hasRole(['ADMIN']))
        FilledButton(
          onPressed: () async {
            final f = await formDialog(context, '월 마감 실행 (ADMIN)', [FSpec('ym', '월(yyyy-MM)', initial: prevMonth(), required: true)], submit: '마감');
            if (f == null || !context.mounted) return;
            await act(context, () => api.closeMonth(ymKey(f['ym'])), ok: (r) => '${ymLabel(r['yearMonth'])} 마감 — ${fmtNum(r['totalMandays'])} 인·일 · 잠금 ${r['lockedEntries']}건', then: _bump);
          },
          child: const Text('월 마감 실행'),
        ),
    ], children: [
      const Banner2('마감한 달의 타임시트는 잠기고(LOCKED), 고치면 다음 열린 달에 조정으로 들어갑니다. 마감 소식은 CST 가 받아 인·일 대사만 합니다(원장에 다시 적지 않음).'),
      Loader<List<Json>>(
        deps: [_v],
        load: () => api.monthCloses(),
        builder: (context, rows, _) => Section(
          title: '월 마감 이력',
          child: DataTableView<Json>(rows: rows, columns: [
            Col('월', (m) => m['year_month'], text: (m) => ymLabel(m['year_month'])),
            Col('상태', (m) => m['status'], cell: (m) => StatusBadge({'OPEN': '열림', 'CLOSED': '마감', 'REOPENED': '재오픈'}['${m['status']}'] ?? '${m['status']}', tone: m['status'] == 'CLOSED' ? Tone.ok : Tone.warn)),
            jc('인·일', 'total_mandays', fmt: fmtNum, numeric: true),
            jc('마감', 'closed_at', fmt: fmtDateTime),
            jc('재오픈', 'reopened_at', fmt: fmtDateTime),
            jc('사유', 'reopen_reason'),
          ], actions: (m) => [
            if (m['status'] == 'CLOSED' && context.hasRole(['SYSADMIN', 'EXEC']))
              TextButton(
                onPressed: () async {
                  final f = await formDialog(context, '재오픈 — ${ymLabel(m['year_month'])}', [const FSpec('reason', '사유', required: true)], submit: '재오픈');
                  if (f == null || !context.mounted) return;
                  await act(context, () => api.reopenMonth('${m['year_month']}', f['reason']), ok: (_) => '재오픈', then: _bump);
                },
                child: const Text('재오픈'),
              ),
          ]),
        ),
      ),
    ]);
  }
}
