import 'package:flutter/services.dart';
import 'package:material_ui/material_ui.dart';

import '../../api/http_client.dart' show newIdempotencyKey;
import '../../api/labels.dart';
import '../../api/models.dart';
import '../../api/module_apis.dart';
import '../../widgets/common.dart';
import '../../widgets/data_table_view.dart';
import '../../widgets/loader.dart';
import '../../widgets/pickers.dart';
import '../admin/admin_pages.dart' show empName;

Tone calTone(Object? s) => switch ('$s') { 'VALID' || 'NOT_REQUIRED' => Tone.ok, 'DUE_SOON' => Tone.warn, 'EXPIRED' || 'FAILED' => Tone.danger, _ => Tone.none };

class EquipmentPage extends StatefulWidget {
  const EquipmentPage({super.key});
  @override
  State<EquipmentPage> createState() => _EquipmentPageState();
}

class _EquipmentPageState extends State<EquipmentPage> {
  int _within = 60;

  Future<void> _label(Json e) async {
    final r = await act(context, () => context.api.eqp.issueLabel('${e['id']}'), ok: (r) => 'QR 라벨 발급 ${r['code']}');
    if (r == null || !mounted) return;
    await showDialog(
      context: context,
      builder: (c) => AlertDialog(
        title: Text('QR 라벨 — ${r['code']}'),
        content: Column(mainAxisSize: MainAxisSize.min, crossAxisAlignment: CrossAxisAlignment.start, children: [
          const Text('서명된 토큰(위조 라벨은 거부):'),
          SelectableText('${r['token']}', style: const TextStyle(fontFamily: 'monospace')),
          const SizedBox(height: 8),
          SelectableText('${r['qrUrl']}'),
        ]),
        actions: [
          TextButton(onPressed: () => Clipboard.setData(ClipboardData(text: '${r['token']}')), child: const Text('복사')),
          TextButton(onPressed: () => Navigator.pop(c), child: const Text('닫기')),
        ],
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final api = context.api.eqp;
    return PageScaffold(title: '장비', children: [
      Tabs(tabs: {
        '장비 목록': (c) => Loader<(List<Json>, List<Json>)>(
              load: () async => (await api.equipment(), await api.calibrationStatus().catchError((_) => <Json>[])),
              builder: (c, d, _) {
                final cal = {for (final x in d.$2) '${x['equipmentId']}': x};
                return DataTableView<Json>(rows: d.$1, columns: [
                  jc('장비', 'code'),
                  Col('종류', (e) => '${e['typeCode']} ${e['typeName']}'),
                  Col('모델', (e) => '${e['manufacturer'] ?? ''} ${e['model'] ?? ''}'),
                  jc('S/N', 'serialNo'),
                  Col('장비 상태', (e) => e['status'], cell: (e) => StatusBadge(lbl(eqpEquipmentStatusLabel, e['status']), tone: e['status'] == 'AVAILABLE' ? Tone.ok : Tone.info)),
                  Col('교정 상태', (e) => cal['${e['id']}']?['calStatus'], cell: (e) {
                    final x = cal['${e['id']}'];
                    return x == null ? const Text('—') : StatusBadge(lbl(eqpCalStatus, x['calStatus']), tone: calTone(x['calStatus']));
                  }),
                  Col('차기 교정일', (e) => cal['${e['id']}']?['nextDueOn']),
                  jc('일 손료', 'dailyRate', fmt: fmtMoney, numeric: true),
                ], actions: (e) => [
                  if (c.hasRole(['ADMIN', 'QA', 'PM'])) TextButton(onPressed: () => _label(e), child: const Text('QR 라벨')),
                ]);
              },
            ),
        '교정 만료 임박': (c) => Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
              Wrap(spacing: 6, children: [
                for (final d in [7, 30, 60, 90]) ChoiceChip(label: Text('$d일 이내'), selected: _within == d, onSelected: (_) => setState(() => _within = d)),
              ]),
              const SizedBox(height: 8),
              Loader<List<Json>>(
                deps: [_within],
                load: () => api.calibrationStatus(withinDays: _within),
                builder: (c, rows, _) => DataTableView<Json>(rows: rows, columns: [
                  jc('장비', 'code'),
                  Col('종류', (e) => '${e['typeCode']} ${e['typeName']}'),
                  Col('교정 상태', (e) => e['calStatus'], cell: (e) => StatusBadge(lbl(eqpCalStatus, e['calStatus']), tone: calTone(e['calStatus']))),
                  jc('차기 교정일', 'nextDueOn'),
                  jc('남은 일', 'daysLeft', numeric: true),
                  jc('장비 상태', 'status', fmt: (v) => lbl(eqpEquipmentStatusLabel, v)),
                ]),
              ),
            ]),
      }),
    ]);
  }
}

class ReservationsPage extends StatefulWidget {
  const ReservationsPage({super.key});
  @override
  State<ReservationsPage> createState() => _ReservationsPageState();
}

class _ReservationsPageState extends State<ReservationsPage> {
  int _v = 0;
  Json? _scan;
  String? _token;
  Json? _out;
  final _qr = TextEditingController();
  void _bump() => setState(() => _v++);

  @override
  void dispose() {
    _qr.dispose();
    super.dispose();
  }

  Future<void> _reserve(List<Json> eqs, List<Project> ps) async {
    final f = await formDialog(context, '장비 예약', [
      FSpec('equipmentId', '장비', kind: FKind.select, options: {for (final e in eqs) '${e['id']}': '${e['code']} ${e['typeName']} (${lbl(eqpEquipmentStatusLabel, e['status'])})'}),
      FSpec('projectId', '프로젝트', kind: FKind.select, options: {for (final p in ps) p.id: '${p.projectNo} ${p.name}'}),
      FSpec('from', '시작일', kind: FKind.date, initial: todayIso(), required: true),
      FSpec('to', '종료일', kind: FKind.date, initial: todayIso(), required: true),
    ], submit: '예약');
    if (f == null || !mounted) return;
    try {
      final r = await context.api.eqp.reserve(f);
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text('예약 ${lbl(eqpReservationStatusLabel, r['status'])}${r['conditional'] == true ? ' (조건부)' : ''}')));
      _bump();
    } on ProblemError catch (e) {
      if (!mounted) return;
      final alts = asList(e.problem['alternatives']);
      await showDialog(
        context: context,
        builder: (c) => AlertDialog(
          title: Text(e.title),
          content: Column(mainAxisSize: MainAxisSize.min, crossAxisAlignment: CrossAxisAlignment.start, children: [
            Text('${e.code ?? ''} ${e.detail}'),
            const SizedBox(height: 8),
            Text(alts.isEmpty ? '대체 장비 없음' : '대체 장비:'),
            for (final a in alts) Text('· ${a['code']} (교정 유효 ${a['validUntil'] ?? '—'}, 점수 ${a['score']})'),
          ]),
          actions: [TextButton(onPressed: () => Navigator.pop(c), child: const Text('닫기'))],
        ),
      );
    }
  }

  @override
  Widget build(BuildContext context) {
    final api = context.api.eqp;
    return Loader<(List<Json>, List<Json>, List<Project>)>(
      deps: [_v],
      load: () async => (await api.reservations(), await api.equipment(), await context.api.core.projects().catchError((_) => <Project>[])),
      builder: (context, d, _) {
        final (rs, eqs, ps) = d;
        final en = {for (final e in eqs) '${e['id']}': '${e['code']} ${e['typeName']}'};
        final pn = {for (final p in ps) p.id: p.projectNo};
        return PageScaffold(title: '장비 예약 · 반출', actions: [
          FilledButton.icon(key: const ValueKey('eqp-reserve'), onPressed: () => _reserve(eqs, ps), icon: const Icon(Icons.add), label: const Text('장비 예약')),
        ], children: [
          Section(
            title: '예약 목록',
            child: DataTableView<Json>(rows: rs, columns: [
              Col('장비', (r) => en['${r['equipment_id']}'] ?? short(r['equipment_id'])),
              Col('프로젝트', (r) => pn['${r['project_id']}'] ?? short(r['project_id'])),
              Col('기간', (r) => r['from_date'], text: (r) => '${r['from_date']} ~ ${r['to_date']}'),
              Col('상태', (r) => r['status'], cell: (r) => StatusBadge('${lbl(eqpReservationStatusLabel, r['status'])}${r['conditional'] == true ? ' · 조건부' : ''}', tone: r['status'] == 'CONFIRMED' ? Tone.ok : Tone.info)),
              Col('요청', (r) => empName(r['requested_by'])),
            ], actions: (r) => [
              if (r['status'] == 'REQUESTED' && context.hasRole(['PM', 'ADMIN']))
                TextButton(onPressed: () => act(context, () => api.approve('${r['id']}'), ok: (_) => '확정', then: _bump), child: const Text('승인')),
              if (r['status'] == 'REQUESTED' || r['status'] == 'CONFIRMED')
                TextButton(onPressed: () => act(context, () => api.cancel('${r['id']}'), ok: (_) => '취소', then: _bump), child: const Text('취소')),
            ]),
          ),
          Section(
            title: 'QR 반출 · 반납',
            child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
              Row(children: [
                Expanded(child: TextField(controller: _qr, decoration: const InputDecoration(isDense: true, labelText: 'QR 내용(URL 또는 토큰)'))),
                const SizedBox(width: 8),
                OutlinedButton(
                  onPressed: () async {
                    final t = EqpApi.parseQrToken(_qr.text);
                    final r = await act(context, () => api.scan(t), ok: (r) => '${r['code']} — ${lbl(eqpEquipmentStatusLabel, r['status'])}');
                    if (r != null) setState(() { _scan = r; _token = t; _out = null; });
                  },
                  child: const Text('스캔'),
                ),
              ]),
              if (_scan != null) ...[
                const SizedBox(height: 8),
                KvList({'장비': '${_scan!['code']} ${_scan!['typeName']}', '상태': lbl(eqpEquipmentStatusLabel, _scan!['status']), '가능 동작': ((_scan!['actions'] as List?) ?? const []).join(', '),
                  '반출 중': asJson(_scan!['activeCheckout']).isEmpty ? '—' : '${pn[asJson(_scan!['activeCheckout'])['project_id']] ?? ''} · ${empName(asJson(_scan!['activeCheckout'])['out_by'])}'}),
                Wrap(spacing: 8, children: [
                  if (((_scan!['actions'] as List?) ?? const []).contains('CHECKOUT'))
                    FilledButton(
                      onPressed: () async {
                        final f = await formDialog(context, '반출 — 사전 점검', [
                          FSpec('projectId', '프로젝트', kind: FKind.select, options: {for (final p in ps) p.id: '${p.projectNo} ${p.name}'}),
                          if (_scan!['typeCode'] == 'NDT-RH') const FSpec('anvil', '앤빌 검정값', kind: FKind.number, required: true),
                        ], submit: '반출');
                        if (f == null || !context.mounted) return;
                        final r = await act(context, () => api.checkout({
                              'clientOpId': newIdempotencyKey(), 'qrToken': _token, 'projectId': f['projectId'],
                              'preCheck': {'exterior': 'OK', if (f['anvil'] != null) 'anvilValue': f['anvil']},
                            }), ok: (r) => '반출 ${r['result']} — ${lbl(eqpEquipmentStatusLabel, r['equipmentStatus'])}', then: _bump);
                        if (r != null) setState(() => _out = r);
                      },
                      child: const Text('반출'),
                    ),
                  if (asJson(_scan!['activeCheckout']).isNotEmpty || _out != null)
                    OutlinedButton(
                      onPressed: () async {
                        final f = await formDialog(context, '반납 — 사후 점검', [const FSpec('abnormal', '이상 있음', kind: FKind.check), const FSpec('symptom', '증상')], submit: '반납');
                        if (f == null || !context.mounted) return;
                        final id = '${_out?['checkoutId'] ?? asJson(_scan!['activeCheckout'])['id']}';
                        await act(context, () => api.giveBack(id, {'abnormal': f['abnormal'] == true, if (f['abnormal'] == true) 'symptom': f['symptom']}),
                            ok: (r) => '반납 — 사용 ${r['usageDays']}일 · ${lbl(eqpEquipmentStatusLabel, r['equipmentStatus'])}', then: () => setState(() { _scan = null; _out = null; _v++; }));
                      },
                      child: const Text('반납'),
                    ),
                ]),
              ],
            ]),
          ),
        ]);
      },
    );
  }
}
