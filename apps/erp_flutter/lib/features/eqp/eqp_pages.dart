import 'package:flutter/services.dart';
import 'package:material_ui/material_ui.dart';

import '../../api/http_client.dart' show newIdempotencyKey;
import '../../api/labels.dart';
import '../../api/models.dart';
import '../../api/module_apis.dart';
import '../../l10n/l10n.dart';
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
    final t = context.l10n;
    final r = await act(context, () => context.api.eqp.issueLabel('${e['id']}'), ok: (r) => t.eqpLabelIssued('${r['code']}'));
    if (r == null || !mounted) return;
    await showDialog(
      context: context,
      builder: (c) => AlertDialog(
        title: Text(t.eqpLabelDialogTitle('${r['code']}')),
        content: Column(mainAxisSize: MainAxisSize.min, crossAxisAlignment: CrossAxisAlignment.start, children: [
          Text(t.eqpSignedToken),
          SelectableText('${r['token']}', style: const TextStyle(fontFamily: 'monospace')),
          const SizedBox(height: 8),
          SelectableText('${r['qrUrl']}'),
        ]),
        actions: [
          TextButton(onPressed: () => Clipboard.setData(ClipboardData(text: '${r['token']}')), child: Text(t.eqpCopy)),
          TextButton(onPressed: () => Navigator.pop(c), child: Text(t.eqpClose)),
        ],
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final api = context.api.eqp;
    final t = context.l10n;
    return PageScaffold(title: t.eqpEquipmentTitle, children: [
      Tabs(tabs: {
        t.eqpTabList: (c) => Loader<(List<Json>, List<Json>)>(
              load: () async => (await api.equipment(), await api.calibrationStatus().catchError((_) => <Json>[])),
              builder: (c, d, _) {
                final cal = {for (final x in d.$2) '${x['equipmentId']}': x};
                return DataTableView<Json>(rows: d.$1, columns: [
                  jc(t.eqpColEquipment, 'code'),
                  Col(t.eqpColType, (e) => '${e['typeCode']} ${e['typeName']}'),
                  Col(t.eqpColModel, (e) => '${e['manufacturer'] ?? ''} ${e['model'] ?? ''}'),
                  jc('S/N', 'serialNo'),
                  Col(t.eqpColEquipmentStatus, (e) => e['status'], cell: (e) => StatusBadge(lbl(eqpEquipmentStatusLabel, e['status']), tone: e['status'] == 'AVAILABLE' ? Tone.ok : Tone.info)),
                  Col(t.eqpColCalStatus, (e) => cal['${e['id']}']?['calStatus'], cell: (e) {
                    final x = cal['${e['id']}'];
                    return x == null ? const Text('—') : StatusBadge(lbl(eqpCalStatus, x['calStatus']), tone: calTone(x['calStatus']));
                  }),
                  Col(t.eqpColNextCal, (e) => cal['${e['id']}']?['nextDueOn']),
                  jc(t.eqpColDailyRate, 'dailyRate', fmt: fmtMoney, numeric: true),
                ], actions: (e) => [
                  if (c.hasRole(['ADMIN', 'QA', 'PM'])) TextButton(onPressed: () => _label(e), child: Text(t.eqpQrLabel)),
                ]);
              },
            ),
        t.eqpTabCalDue: (c) => Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
              Wrap(spacing: 6, children: [
                for (final d in [7, 30, 60, 90]) ChoiceChip(label: Text(t.eqpWithinDays('$d')), selected: _within == d, onSelected: (_) => setState(() => _within = d)),
              ]),
              const SizedBox(height: 8),
              Loader<List<Json>>(
                deps: [_within],
                load: () => api.calibrationStatus(withinDays: _within),
                builder: (c, rows, _) => DataTableView<Json>(rows: rows, columns: [
                  jc(t.eqpColEquipment, 'code'),
                  Col(t.eqpColType, (e) => '${e['typeCode']} ${e['typeName']}'),
                  Col(t.eqpColCalStatus, (e) => e['calStatus'], cell: (e) => StatusBadge(lbl(eqpCalStatus, e['calStatus']), tone: calTone(e['calStatus']))),
                  jc(t.eqpColNextCal, 'nextDueOn'),
                  jc(t.eqpColDaysLeft, 'daysLeft', numeric: true),
                  jc(t.eqpColEquipmentStatus, 'status', fmt: (v) => lbl(eqpEquipmentStatusLabel, v)),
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
    final t = context.l10n;
    final f = await formDialog(context, t.eqpReserve, [
      FSpec('equipmentId', t.eqpColEquipment, kind: FKind.select, options: {for (final e in eqs) '${e['id']}': '${e['code']} ${e['typeName']} (${lbl(eqpEquipmentStatusLabel, e['status'])})'}),
      FSpec('projectId', t.eqpColProject, kind: FKind.select, options: {for (final p in ps) p.id: '${p.projectNo} ${p.name}'}),
      FSpec('from', t.eqpFrom, kind: FKind.date, initial: todayIso(), required: true),
      FSpec('to', t.eqpTo, kind: FKind.date, initial: todayIso(), required: true),
    ], submit: t.eqpReserveSubmit);
    if (f == null || !mounted) return;
    try {
      final r = await context.api.eqp.reserve(f);
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(r['conditional'] == true ? t.eqpReservedConditional(lbl(eqpReservationStatusLabel, r['status'])) : t.eqpReserved(lbl(eqpReservationStatusLabel, r['status'])))));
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
            Text(alts.isEmpty ? t.eqpNoAlternatives : t.eqpAlternatives),
            for (final a in alts) Text(t.eqpAlternativeItem('${a['code']}', '${a['validUntil'] ?? '—'}', '${a['score']}')),
          ]),
          actions: [TextButton(onPressed: () => Navigator.pop(c), child: Text(t.eqpClose))],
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
        final t = context.l10n;
        return PageScaffold(title: t.eqpReservationsTitle, actions: [
          FilledButton.icon(key: const ValueKey('eqp-reserve'), onPressed: () => _reserve(eqs, ps), icon: const Icon(Icons.add), label: Text(t.eqpReserve)),
        ], children: [
          Section(
            title: t.eqpReservationList,
            child: DataTableView<Json>(rows: rs, columns: [
              Col(t.eqpColEquipment, (r) => en['${r['equipment_id']}'] ?? short(r['equipment_id'])),
              Col(t.eqpColProject, (r) => pn['${r['project_id']}'] ?? short(r['project_id'])),
              Col(t.eqpColPeriod, (r) => r['from_date'], text: (r) => '${r['from_date']} ~ ${r['to_date']}'),
              Col(t.eqpColStatus, (r) => r['status'], cell: (r) => StatusBadge(r['conditional'] == true ? t.eqpStatusConditional(lbl(eqpReservationStatusLabel, r['status'])) : lbl(eqpReservationStatusLabel, r['status']), tone: r['status'] == 'CONFIRMED' ? Tone.ok : Tone.info)),
              Col(t.eqpColRequestedBy, (r) => empName(r['requested_by'])),
            ], actions: (r) => [
              if (r['status'] == 'REQUESTED' && context.hasRole(['PM', 'ADMIN']))
                TextButton(onPressed: () => act(context, () => api.approve('${r['id']}'), ok: (_) => t.eqpConfirmed, then: _bump), child: Text(t.eqpApprove)),
              if (r['status'] == 'REQUESTED' || r['status'] == 'CONFIRMED')
                TextButton(onPressed: () => act(context, () => api.cancel('${r['id']}'), ok: (_) => t.eqpCancel, then: _bump), child: Text(t.eqpCancel)),
            ]),
          ),
          Section(
            title: t.eqpQrSection,
            child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
              Row(children: [
                Expanded(child: TextField(controller: _qr, decoration: InputDecoration(isDense: true, labelText: t.eqpQrInput))),
                const SizedBox(width: 8),
                OutlinedButton(
                  onPressed: () async {
                    final tok = EqpApi.parseQrToken(_qr.text);
                    final r = await act(context, () => api.scan(tok), ok: (r) => '${r['code']} — ${lbl(eqpEquipmentStatusLabel, r['status'])}');
                    if (r != null) setState(() { _scan = r; _token = tok; _out = null; });
                  },
                  child: Text(t.eqpScan),
                ),
              ]),
              if (_scan != null) ...[
                const SizedBox(height: 8),
                KvList({t.eqpColEquipment: '${_scan!['code']} ${_scan!['typeName']}', t.eqpColStatus: lbl(eqpEquipmentStatusLabel, _scan!['status']), t.eqpAllowedActions: ((_scan!['actions'] as List?) ?? const []).join(', '),
                  t.eqpCheckedOut: asJson(_scan!['activeCheckout']).isEmpty ? '—' : '${pn[asJson(_scan!['activeCheckout'])['project_id']] ?? ''} · ${empName(asJson(_scan!['activeCheckout'])['out_by'])}'}),
                Wrap(spacing: 8, children: [
                  if (((_scan!['actions'] as List?) ?? const []).contains('CHECKOUT'))
                    FilledButton(
                      onPressed: () async {
                        final f = await formDialog(context, t.eqpCheckoutTitle, [
                          FSpec('projectId', t.eqpColProject, kind: FKind.select, options: {for (final p in ps) p.id: '${p.projectNo} ${p.name}'}),
                          if (_scan!['typeCode'] == 'NDT-RH') FSpec('anvil', t.eqpAnvilValue, kind: FKind.number, required: true),
                        ], submit: t.eqpCheckout);
                        if (f == null || !context.mounted) return;
                        final r = await act(context, () => api.checkout({
                              'clientOpId': newIdempotencyKey(), 'qrToken': _token, 'projectId': f['projectId'],
                              'preCheck': {'exterior': 'OK', if (f['anvil'] != null) 'anvilValue': f['anvil']},
                            }), ok: (r) => t.eqpCheckedOutMsg('${r['result']}', lbl(eqpEquipmentStatusLabel, r['equipmentStatus'])), then: _bump);
                        if (r != null) setState(() => _out = r);
                      },
                      child: Text(t.eqpCheckout),
                    ),
                  if (asJson(_scan!['activeCheckout']).isNotEmpty || _out != null)
                    OutlinedButton(
                      onPressed: () async {
                        final f = await formDialog(context, t.eqpReturnTitle, [FSpec('abnormal', t.eqpAbnormal, kind: FKind.check), FSpec('symptom', t.eqpSymptom)], submit: t.eqpReturn);
                        if (f == null || !context.mounted) return;
                        final id = '${_out?['checkoutId'] ?? asJson(_scan!['activeCheckout'])['id']}';
                        await act(context, () => api.giveBack(id, {'abnormal': f['abnormal'] == true, if (f['abnormal'] == true) 'symptom': f['symptom']}),
                            ok: (r) => t.eqpReturnedMsg('${r['usageDays']}', lbl(eqpEquipmentStatusLabel, r['equipmentStatus'])), then: () => setState(() { _scan = null; _out = null; _v++; }));
                      },
                      child: Text(t.eqpReturn),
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
