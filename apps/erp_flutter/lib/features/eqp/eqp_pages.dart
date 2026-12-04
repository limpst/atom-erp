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
      // 장비 KPI(erp-web EquipmentPage): 대수 · 교정 만료(EXPIRED + FAILED) · 60일 이내 교정 · 교정 이력 없음
      Loader<List<Json>>(
        load: () => api.calibrationStatus(),
        builder: (c, cal, _) {
          int n(String s) => cal.where((x) => x['calStatus'] == s).length;
          return Wrap(key: const ValueKey('eqp-kpis'), spacing: 8, runSpacing: 8, children: [
            Kpi(t.aiEqpKpiCount, t.aiEqpUnits('${cal.length}')),
            Kpi(t.aiEqpKpiExpired, t.aiEqpUnits('${n('EXPIRED') + n('FAILED')}'), tone: n('EXPIRED') + n('FAILED') > 0 ? Tone.danger : Tone.none),
            Kpi(t.aiEqpKpiDueSoon, t.aiEqpUnits('${n('DUE_SOON')}'), tone: n('DUE_SOON') > 0 ? Tone.warn : Tone.none),
            Kpi(t.aiEqpKpiNone, t.aiEqpUnits('${n('NONE')}')),
          ]);
        },
      ),
      const SizedBox(height: 8),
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

// ------------------------------------------------------------------ 장비 예약 · 반출 (묶음 AI: 달력 격자 · 겹침 미리 경고 · 대체 장비 · 4-eyes · 역할)

/// 예약 달력 날짜 수(erp-web ReservationsPage DAYS)
const eqpCalendarDays = 21;

/// 달력 · 겹침 검사에 쓰는 살아 있는 예약 상태(erp-web ACTIVE_RESERVATION)
const eqpActiveReservation = ['REQUESTED', 'CONFIRMED', 'IN_USE', 'OVERDUE'];

/// 409 중 화면 안 안내(대체 장비)로 보여 주는 코드(erp-web ReservationForm)
const eqpBlockedCodes = ['EQP-409-001', 'EQP-409-002', 'EQP-409-009', 'EQP-409-011'];

String eqpAddDays(String iso, int n) {
  final d = DateTime.parse(iso).add(Duration(days: n));
  return '${d.year}-${d.month.toString().padLeft(2, '0')}-${d.day.toString().padLeft(2, '0')}';
}

/// 두 기간(양 끝 포함, yyyy-MM-dd)이 겹치나
bool eqpOverlaps(String aFrom, String aTo, String bFrom, String bTo) => aFrom.compareTo(bTo) <= 0 && bFrom.compareTo(aTo) <= 0;

/// 같은 장비 · 살아 있는 상태 · 기간이 겹치는 예약(미리 경고용 — 서버가 최종 판정)
List<Json> eqpLocalOverlaps(List<Json> rs, String equipmentId, String from, String to) => [
      for (final r in rs)
        if ('${r['equipment_id']}' == equipmentId && eqpActiveReservation.contains(r['status']) && eqpOverlaps(from, to, '${r['from_date']}', '${r['to_date']}')) r,
    ];

/// 달력 칸의 예약(없으면 null)
Json? eqpCellOf(List<Json> rs, String equipmentId, String day) {
  for (final r in rs) {
    if ('${r['equipment_id']}' == equipmentId &&
        eqpActiveReservation.contains(r['status']) &&
        '${r['from_date']}'.compareTo(day) <= 0 &&
        day.compareTo('${r['to_date']}') <= 0) {
      return r;
    }
  }
  return null;
}

/// 달력 칸 누르기: 같은 장비에서 하루만 골라 둔 상태로 그 뒤 날을 누르면 기간 끝, 아니면 새로 시작(erp-web pick)
({String equipmentId, String from, String to}) eqpPick(({String equipmentId, String from, String to}) p, String equipmentId, String day) =>
    p.equipmentId == equipmentId && day.compareTo(p.from) >= 0 && p.from == p.to
        ? (equipmentId: equipmentId, from: p.from, to: day)
        : (equipmentId: equipmentId, from: day, to: day);

/// 승인: 그 프로젝트 PM 또는 ADMIN, 본인이 신청한 예약은 안 된다(EQP-01, 서버 403 EQP-403-003)
bool eqpCanApprove(Json r, String me, bool pmOrAdmin) => r['status'] == 'REQUESTED' && pmOrAdmin && '${r['requested_by']}' != me;

/// 취소: 신청자 본인 또는 PM
bool eqpCanCancel(Json r, String me, bool pm) => (r['status'] == 'REQUESTED' || r['status'] == 'CONFIRMED') && ('${r['requested_by']}' == me || pm);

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
  late final String _today = todayIso();
  late ({String equipmentId, String from, String to}) _sel = (equipmentId: '', from: _today, to: _today);
  void _bump() => setState(() => _v++);

  @override
  void dispose() {
    _qr.dispose();
    super.dispose();
  }

  Future<void> _reserve(List<Json> eqs, List<Project> ps, List<Json> rs) async {
    final t = context.l10n;
    final f = await formDialog(context, t.eqpReserve, [
      FSpec('equipmentId', t.eqpColEquipment, kind: FKind.select, initial: _sel.equipmentId.isEmpty ? null : _sel.equipmentId,
          options: {for (final e in eqs) '${e['id']}': '${e['code']} ${e['typeName']} (${lbl(eqpEquipmentStatusLabel, e['status'])})'}),
      FSpec('projectId', t.eqpColProject, kind: FKind.select, options: {for (final p in ps) p.id: '${p.projectNo} ${p.name}'}),
      FSpec('from', t.eqpFrom, kind: FKind.date, initial: _sel.from, required: true),
      FSpec('to', t.eqpTo, kind: FKind.date, initial: _sel.to, required: true),
    ], submit: t.eqpReserveSubmit);
    if (f == null || !mounted) return;
    // 겹침 미리 경고 — 서버가 거절하지만 보내기 전에 알린다
    final local = eqpLocalOverlaps(rs, '${f['equipmentId']}', '${f['from']}', '${f['to']}');
    if (local.isNotEmpty) {
      final go = await showDialog<bool>(
        context: context,
        builder: (c) => AlertDialog(
          key: const ValueKey('eqp-overlap-warning'),
          content: Text(t.aiEqpOverlapWarn(local.map((r) => '${r['from_date']}~${r['to_date']}(${lbl(eqpReservationStatusLabel, r['status'])})').join(', '))),
          actions: [
            TextButton(onPressed: () => Navigator.pop(c, false), child: Text(t.commonCancel)),
            FilledButton(onPressed: () => Navigator.pop(c, true), child: Text(t.aiEqpSendAnyway)),
          ],
        ),
      );
      if (go != true || !mounted) return;
    }
    await _send(Map<String, dynamic>.from(f), eqs);
  }

  /// 예약 요청 보내기. 409(겹침 · 교정 · 상태)면 같은 종류 대체 장비 버튼이 있는 안내 — 누르면 그 장비로 다시 보낸다.
  Future<void> _send(Json body, List<Json> eqs) async {
    final t = context.l10n;
    try {
      final r = await context.api.eqp.reserve(body);
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(r['conditional'] == true ? t.eqpReservedConditional(lbl(eqpReservationStatusLabel, r['status'])) : t.eqpReserved(lbl(eqpReservationStatusLabel, r['status'])))));
      _bump();
    } on ProblemError catch (e) {
      if (!mounted) return;
      final alts = asList(e.problem['alternatives']);
      final swap = await showDialog<String>(
        context: context,
        builder: (c) => AlertDialog(
          key: const ValueKey('eqp-blocked'),
          title: Text(e.title),
          content: Column(mainAxisSize: MainAxisSize.min, crossAxisAlignment: CrossAxisAlignment.start, children: [
            Text('${e.code ?? ''} ${e.detail}'),
            const SizedBox(height: 8),
            Text(alts.isEmpty ? t.eqpNoAlternatives : t.eqpAlternatives),
            for (final a in alts) Text(t.eqpAlternativeItem('${a['code']}', '${a['validUntil'] ?? '—'}', '${a['score']}')),
          ]),
          actions: [
            if (eqpBlockedCodes.contains(e.code))
              for (final a in alts)
                OutlinedButton(
                  key: ValueKey('eqp-swap-${a['equipmentId']}'),
                  onPressed: () => Navigator.pop(c, '${a['equipmentId']}'),
                  child: Text(t.aiEqpSwapTo('${a['code']}')),
                ),
            TextButton(onPressed: () => Navigator.pop(c), child: Text(t.eqpClose)),
          ],
        ),
      );
      if (swap == null || !mounted) return;
      setState(() => _sel = (equipmentId: swap, from: '${body['from']}', to: '${body['to']}'));
      await _send({...body, 'equipmentId': swap}, eqs);
    }
  }

  Widget _calendar(BuildContext context, List<Json> eqs, List<Json> rs, Map<String, String> pn) {
    final t = context.l10n;
    final days = [for (var i = 0; i < eqpCalendarDays; i++) eqpAddDays(_today, i)];
    Color? fill(Json? r) => switch (r?['status']) {
          'REQUESTED' => toneColor(context, Tone.warn).withValues(alpha: 0.30),
          'CONFIRMED' => toneColor(context, Tone.info).withValues(alpha: 0.35),
          'IN_USE' || 'OVERDUE' => toneColor(context, Tone.danger).withValues(alpha: 0.35),
          _ => null,
        };
    const cw = 30.0, ch = 30.0, lw = 120.0;
    final border = Theme.of(context).dividerColor;
    return Section(
      title: t.aiEqpCalendarTitle(_today, '$eqpCalendarDays'),
      child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
        SingleChildScrollView(
          key: const ValueKey('eqp-calendar'),
          scrollDirection: Axis.horizontal,
          child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
            Row(children: [
              SizedBox(width: lw, child: Text(t.eqpColEquipment, style: Theme.of(context).textTheme.labelMedium)),
              for (final d in days)
                SizedBox(
                  width: cw,
                  child: Text(d.substring(8), textAlign: TextAlign.center, style: TextStyle(fontWeight: d == _today ? FontWeight.bold : null, fontSize: 12)),
                ),
            ]),
            for (final e in eqs)
              Row(children: [
                SizedBox(width: lw, child: Text('${e['code']}', overflow: TextOverflow.ellipsis)),
                for (final d in days)
                  Builder(builder: (_) {
                    final r = eqpCellOf(rs, '${e['id']}', d);
                    final sel = _sel.equipmentId == '${e['id']}' && _sel.from.compareTo(d) <= 0 && d.compareTo(_sel.to) <= 0;
                    final tip = r == null ? t.aiEqpCellPick : '${pn['${r['project_id']}'] ?? ''} ${lbl(eqpReservationStatusLabel, r['status'])} ${r['from_date']}~${r['to_date']}';
                    return Tooltip(
                      message: tip,
                      child: Semantics(
                        button: true,
                        label: '${e['code']} $d${r == null ? '' : ' ${lbl(eqpReservationStatusLabel, r['status'])}'}',
                        child: InkWell(
                          key: ValueKey('eqp-cell-${e['id']}-$d'),
                          onTap: () => setState(() => _sel = eqpPick(_sel, '${e['id']}', d)),
                          child: Container(
                            width: cw,
                            height: ch,
                            decoration: BoxDecoration(
                              color: fill(r),
                              border: Border.all(color: sel ? Theme.of(context).colorScheme.primary : border, width: sel ? 2 : 0.5),
                            ),
                          ),
                        ),
                      ),
                    );
                  }),
              ]),
          ]),
        ),
        const SizedBox(height: 6),
        Wrap(spacing: 12, runSpacing: 4, children: [
          for (final (tone, label) in [(Tone.warn, lbl(eqpReservationStatusLabel, 'REQUESTED')), (Tone.info, lbl(eqpReservationStatusLabel, 'CONFIRMED')), (Tone.danger, lbl(eqpReservationStatusLabel, 'IN_USE'))])
            Row(mainAxisSize: MainAxisSize.min, children: [
              Container(width: 12, height: 12, color: toneColor(context, tone).withValues(alpha: 0.35)),
              const SizedBox(width: 4),
              Text(label, style: const TextStyle(fontSize: 12)),
            ]),
          Text(_sel.equipmentId.isEmpty ? t.aiEqpCalendarHint : t.aiEqpSelected('${eqs.where((e) => '${e['id']}' == _sel.equipmentId).map((e) => e['code']).firstOrNull ?? ''}', _sel.from, _sel.to),
              key: const ValueKey('eqp-selection'), style: const TextStyle(fontSize: 12)),
        ]),
      ]),
    );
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
        final me = context.me;
        final pmOrAdmin = context.hasRole(['PM', 'ADMIN']);
        final pm = context.hasRole(['PM']);
        return PageScaffold(title: t.eqpReservationsTitle, actions: [
          // 예약 요청 = PM · ENG(erp-web ReservationsPage)
          if (context.hasRole(['PM', 'ENG']))
            FilledButton.icon(key: const ValueKey('eqp-reserve'), onPressed: () => _reserve(eqs, ps, rs), icon: const Icon(Icons.add), label: Text(t.eqpReserve)),
        ], children: [
          _calendar(context, eqs, rs, pn),
          Section(
            title: t.eqpReservationList,
            child: DataTableView<Json>(rows: rs, columns: [
              Col(t.eqpColEquipment, (r) => en['${r['equipment_id']}'] ?? short(r['equipment_id'])),
              Col(t.eqpColProject, (r) => pn['${r['project_id']}'] ?? short(r['project_id'])),
              Col(t.eqpColPeriod, (r) => r['from_date'], text: (r) => '${r['from_date']} ~ ${r['to_date']}'),
              Col(t.eqpColStatus, (r) => r['status'], cell: (r) => StatusBadge(r['conditional'] == true ? t.eqpStatusConditional(lbl(eqpReservationStatusLabel, r['status'])) : lbl(eqpReservationStatusLabel, r['status']), tone: r['status'] == 'CONFIRMED' ? Tone.ok : Tone.info)),
              Col(t.eqpColRequestedBy, (r) => empName(r['requested_by'])),
            ], actions: (r) => [
              if (eqpCanApprove(r, me, pmOrAdmin))
                TextButton(key: ValueKey('eqp-approve-${r['id']}'), onPressed: () => act(context, () => api.approve('${r['id']}'), ok: (_) => t.eqpConfirmed, then: _bump), child: Text(t.eqpApprove)),
              if (r['status'] == 'REQUESTED' && pmOrAdmin && '${r['requested_by']}' == me)
                Tooltip(message: t.aiEqpSelfApprove, child: TextButton(key: ValueKey('eqp-approve-self-${r['id']}'), onPressed: null, child: Text(t.eqpApprove))),
              if (eqpCanCancel(r, me, pm))
                TextButton(key: ValueKey('eqp-cancel-${r['id']}'), onPressed: () => act(context, () => api.cancel('${r['id']}'), ok: (_) => t.eqpCancel, then: _bump), child: Text(t.eqpCancel)),
            ]),
          ),
          // QR 반출 · 반납 = 참여기술자(ENG) 현장 작업(erp-web CheckoutPanel)
          if (!context.hasRole(['ENG']))
            Section(title: t.eqpQrSection, child: Text(t.aiEqpQrEngOnly, key: const ValueKey('eqp-qr-eng-only')))
          else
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
