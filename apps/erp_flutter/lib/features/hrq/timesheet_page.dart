import 'package:material_ui/material_ui.dart';

import '../../api/http_client.dart' show newIdempotencyKey;
import '../../api/labels.dart';
import '../../api/models.dart';
import '../../widgets/common.dart';
import '../../widgets/data_table_view.dart';
import '../../widgets/loader.dart';
import '../../widgets/pickers.dart';

/// ISO 주(2026-W48)
String isoWeekOf(DateTime d) {
  final day = DateTime.utc(d.year, d.month, d.day);
  final thursday = day.add(Duration(days: 4 - (day.weekday)));
  final jan1 = DateTime.utc(thursday.year, 1, 1);
  final week = ((thursday.difference(jan1).inDays) / 7).floor() + 1;
  return '${thursday.year}-W${week.toString().padLeft(2, '0')}';
}

DateTime mondayOf(String isoWeek) {
  final m = RegExp(r'^(\d{4})-W(\d{2})$').firstMatch(isoWeek)!;
  final y = int.parse(m.group(1)!), w = int.parse(m.group(2)!);
  final jan4 = DateTime.utc(y, 1, 4);
  final week1Monday = jan4.subtract(Duration(days: jan4.weekday - 1));
  return week1Monday.add(Duration(days: (w - 1) * 7));
}

List<String> weekDates(String isoWeek) {
  final mon = mondayOf(isoWeek);
  return [for (var i = 0; i < 7; i++) mon.add(Duration(days: i)).toIso8601String().substring(0, 10)];
}

String shiftWeek(String isoWeek, int delta) => isoWeekOf(mondayOf(isoWeek).add(Duration(days: 7 * delta)));

Tone tsTone(Object? s) => switch ('$s') { 'APPROVED' || 'LOCKED' => Tone.ok, 'SUBMITTED' => Tone.info, 'SUPERSEDED' => Tone.none, _ => Tone.warn };

class _Line {
  _Line(this.projectId, this.workDate, this.workType, this.hours);
  String projectId, workDate, workType;
  num hours;
  Json toJson() => {'projectId': projectId, 'workDate': workDate, 'workType': workType, 'hours': hours};
}

class TimesheetPage extends StatefulWidget {
  const TimesheetPage({super.key, this.initialEmp, this.initialWeek});
  final String? initialEmp, initialWeek;
  @override
  State<TimesheetPage> createState() => _TimesheetPageState();
}

class _TimesheetPageState extends State<TimesheetPage> {
  late String _week = widget.initialWeek ?? isoWeekOf(DateTime.now());
  String? _emp;
  int _v = 0;
  List<_Line>? _lines;
  final _sel = <String>{};

  @override
  void initState() {
    super.initState();
    _emp = widget.initialEmp;
  }

  void _bump() => setState(() {
        _v++;
        _lines = null;
        _sel.clear();
      });

  Future<void> _addLine(List<Project> projects) async {
    final f = await formDialog(context, '행 추가', [
      FSpec('projectId', '프로젝트', kind: FKind.select, options: {for (final p in projects) p.id: '${p.projectNo} ${p.name}'}),
      FSpec('workDate', '일자', kind: FKind.select, options: {for (final d in weekDates(_week)) d: d}),
      FSpec('workType', '작업', kind: FKind.select, options: hrqWorkTypeLabel, initial: 'FIELD'),
      const FSpec('hours', '시간', kind: FKind.number, initial: 8, required: true),
    ], submit: '추가');
    if (f == null) return;
    setState(() => _lines!.add(_Line(f['projectId'], f['workDate'], f['workType'], f['hours'])));
  }

  @override
  Widget build(BuildContext context) {
    final emp = _emp ?? context.me;
    return Loader<(List<Json>, List<Json>, List<Project>)>(
      deps: [emp, _week, _v],
      load: () async {
        final api = context.api;
        final rows = await api.hrq.week(emp, _week);
        List<Json> emps = const [];
        List<Project> ps = const [];
        try {
          emps = await api.hrq.employees();
        } catch (_) {}
        try {
          ps = await api.core.projects();
        } catch (_) {}
        return (rows, emps, ps);
      },
      builder: (context, d, _) {
        final (rows, emps, projects) = d;
        final pn = {for (final p in projects) p.id: '${p.projectNo} ${p.name}'};
        final open = rows.where((r) => r['status'] == 'DRAFT').toList();
        _lines ??= open.map((r) => _Line('${r['projectId']}', '${r['workDate']}', '${r['workType']}', (r['hours'] as num?) ?? 0)).toList();
        final closed = rows.where((r) => r['status'] != 'DRAFT').toList();
        final submitted = rows.where((r) => r['status'] == 'SUBMITTED').toList();
        final canApprove = context.hasRole(['PM', 'ADMIN', 'EXEC']);
        final mine = emp == context.me;
        final total = _lines!.fold<num>(0, (s, l) => s + l.hours);
        return PageScaffold(title: '타임시트 $_week', actions: [
          IconButton(tooltip: '이전 주', onPressed: () => setState(() { _week = shiftWeek(_week, -1); _lines = null; }), icon: const Icon(Icons.chevron_left)),
          OutlinedButton(onPressed: () => setState(() { _week = isoWeekOf(DateTime.now()); _lines = null; }), child: const Text('이번 주')),
          IconButton(tooltip: '다음 주', onPressed: () => setState(() { _week = shiftWeek(_week, 1); _lines = null; }), icon: const Icon(Icons.chevron_right)),
          if (emps.isNotEmpty)
            JsonDropdown(
              items: emps,
              value: emp,
              label: '직원',
              text: (e) => '${e['empNo']} ${e['name']}',
              onChanged: (v) => setState(() {
                _emp = v;
                _lines = null;
              }),
            ),
        ], children: [
          Section(
            title: '주간 입력 (열린 항목 = 임시저장 · 제출) — 합계 ${fmtNum(total)}시간',
            actions: [
              if (mine) OutlinedButton(onPressed: () => _addLine(projects), child: const Text('행 추가')),
              if (mine)
                OutlinedButton(
                  onPressed: () => act(context, () => context.api.hrq.putWeek(emp, _week, {'entries': _lines!.map((l) => l.toJson()).toList(), 'submit': false}),
                      ok: (r) => '임시저장 ${r.length}건', then: _bump),
                  child: const Text('임시저장'),
                ),
              if (mine)
                FilledButton(
                  onPressed: _lines!.isEmpty
                      ? null
                      : () => act(context, () => context.api.hrq.putWeek(emp, _week, {'entries': _lines!.map((l) => l.toJson()).toList(), 'submit': true}),
                          ok: (r) => '제출 ${r.length}건 → PM 승인 대기', then: _bump),
                  child: const Text('제출'),
                ),
            ],
            child: DataTableView<_Line>(searchable: false, rows: _lines!, empty: '입력한 행이 없습니다', columns: [
              Col('프로젝트', (l) => pn[l.projectId] ?? short(l.projectId)),
              Col('일자', (l) => l.workDate),
              Col('작업', (l) => lbl(hrqWorkTypeLabel, l.workType)),
              Col('시간', (l) => l.hours, numeric: true),
            ], actions: (l) => [
              if (mine) IconButton(tooltip: '행 삭제', onPressed: () => setState(() => _lines!.remove(l)), icon: const Icon(Icons.delete_outline)),
            ]),
          ),
          if (canApprove && submitted.isNotEmpty)
            Section(
              title: '승인 · 정정 (PM · ADMIN) — 선택 ${_sel.length}',
              actions: [
                OutlinedButton(onPressed: () => setState(() => _sel.addAll(submitted.map((r) => '${r['id']}'))), child: const Text('제출분 전체 선택')),
                FilledButton(
                  key: const ValueKey('ts-approve'),
                  onPressed: _sel.isEmpty ? null : () => act(context, () => context.api.hrq.approve(_sel.toList()), ok: (r) => '승인 ${r['approved']}건', then: _bump),
                  child: const Text('승인'),
                ),
              ],
              child: DataTableView<Json>(
                searchable: false,
                rows: submitted,
                selected: _sel,
                rowKey: (r) => '${r['id']}',
                onSelect: (r, on) => setState(() => on ? _sel.add('${r['id']}') : _sel.remove('${r['id']}')),
                columns: _cols(pn),
              ),
            ),
          Section(
            title: '승인 · 마감 · 정정된 항목',
            child: DataTableView<Json>(rows: closed, columns: _cols(pn), actions: (r) => [
              if ((r['status'] == 'APPROVED' || r['status'] == 'LOCKED') && (mine || canApprove))
                TextButton(
                  onPressed: () async {
                    final f = await formDialog(context, '정정 — ${r['workDate']} ${pn[r['projectId']] ?? ''}', [
                      FSpec('hours', '새 시간', kind: FKind.number, initial: r['hours'], required: true),
                      const FSpec('reason', '사유', required: true),
                      FSpec('adjustment', '마감 월 조정(다음 열린 달에 반영)', kind: FKind.check, initial: r['status'] == 'LOCKED'),
                    ], submit: '정정');
                    if (f == null || !context.mounted) return;
                    await act(context, () => context.api.hrq.correct('${r['id']}', {'hours': f['hours'], 'reason': f['reason'], if (f['adjustment'] == true) 'adjustment': true},
                        idempotencyKey: newIdempotencyKey()), ok: (x) => '정정 Rev.${x['revisionNo']} — ${lbl(hrqTsStatusLabel, x['status'])}', then: _bump);
                  },
                  child: const Text('정정'),
                ),
              TextButton(
                onPressed: () async {
                  final rv = await context.api.hrq.revisions('${r['timesheetKey']}').catchError((_) => <Json>[]);
                  if (context.mounted) await showJson(context, '리비전 이력', rv);
                },
                child: const Text('이력'),
              ),
            ]),
          ),
        ]);
      },
    );
  }

  List<Col<Json>> _cols(Map<String, String> pn) => [
        Col('프로젝트', (r) => pn[r['projectId']] ?? short(r['projectId'])),
        jc('일자', 'workDate'),
        jc('작업', 'workType', fmt: (v) => lbl(hrqWorkTypeLabel, v)),
        jc('시간', 'hours', fmt: fmtNum, numeric: true),
        Col('상태', (r) => r['status'], cell: (r) => StatusBadge(lbl(hrqTsStatusLabel, r['status']), tone: tsTone(r['status']))),
        jc('Rev', 'revisionNo', numeric: true),
        jc('Posting', 'postingPeriod'),
        jc('사유', 'correctionReason'),
      ];
}
