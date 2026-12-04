import 'package:material_ui/material_ui.dart';

import '../../l10n/l10n.dart';
import '../../widgets/common.dart';
import '../../widgets/data_table_view.dart';
import '../../widgets/loader.dart';
import '../../widgets/role_gate.dart';
import 'cst_billing_api.dart';
import 'cst_receivables_page.dart' show cstReceivableReadRoles;

const dunningLevels = ['L0', 'L1', 'L2'];
const dunningStatuses = ['DRAFT', 'APPROVED', 'SENT', 'CANCELLED'];

String dunningLevelLabel(AppLocalizations t, Object? l) => switch (l) {
      'L0' => t.cstDunL0,
      'L1' => t.cstDunL1,
      'L2' => t.cstDunL2,
      _ => '$l',
    };

String dunningStatusLabel(AppLocalizations t, Object? s) => switch (s) {
      'DRAFT' => t.cstDunDraft,
      'APPROVED' => t.cstDunApproved,
      'SENT' => t.cstDunSent,
      'CANCELLED' => t.cstDunCancelled,
      _ => '$s',
    };

Tone dunningStatusTone(Object? s) => switch (s) {
      'DRAFT' => Tone.warn,
      'APPROVED' => Tone.info,
      'SENT' => Tone.ok,
      'CANCELLED' => Tone.danger,
      _ => Tone.none,
    };

/// CST › 독촉 통지 (/cst/dunning, 4-eyes, 2026-12-03 묶음 T) — erp-web CstDunningPage 와 같은 기능 · 역할.
/// - 3단계: L0 31일+ 알림 · L1 61일+ 담당자 안내 · L2 91일+ 공문(임원 결재). 단계 칩으로 걸러 본다.
/// - 초안 만들기 · 보냄 기록 · 보류 = FIN. 결재 = EXEC · ADMIN 이고 초안 작성자 본인은 결재 불가(화면 "본인 초안", 서버 CST-403-011).
/// - 상태가 이미 바뀐 통지(다른 사람이 먼저 결재 · 입금으로 취소)는 서버 409 → 목록을 다시 읽는다.
class CstDunningPage extends StatefulWidget {
  const CstDunningPage({super.key, this.initialAsOf});
  final String? initialAsOf;
  @override
  State<CstDunningPage> createState() => _CstDunningPageState();
}

class _CstDunningPageState extends State<CstDunningPage> {
  String? _status;
  String? _level;
  late final TextEditingController _asOfC;
  int _v = 0;

  CstBillingApi get _api => context.cstBilling;
  void _bump() => setState(() => _v++);

  @override
  void initState() {
    super.initState();
    // 독촉 기준일 기본값 = 지난달 말일(월 마감 기준, 2026-12-04 묶음 AG 사용자 결정). 미수 화면은 오늘(todayYmd) 그대로.
    _asOfC = TextEditingController(text: widget.initialAsOf ?? lastDayOfPrevMonth());
  }

  @override
  void dispose() {
    _asOfC.dispose();
    super.dispose();
  }

  Future<void> _run() async {
    final t = context.l10n;
    final asOf = _asOfC.text.trim();
    if (!isIsoDate(asOf)) return;
    await act(context, () => _api.dunningRun(asOf),
        ok: (r) => t.cstDunRunDone('${r['asOf']}', '${r['created']}', '${r['cancelled']}', '${r['skippedOnHold']}'), then: _bump);
  }

  Future<void> _hold(Json n) async {
    final t = context.l10n;
    final f = await formDialog(context, t.cstDunHoldTitle('${n['clientName']}', '${n['invoiceNo']}'), [FSpec('reason', t.cstDunHoldReason, required: true, kind: FKind.multiline)],
        submit: t.cstDunHoldSubmit, note: t.cstDunHoldNote);
    if (f == null || !mounted) return;
    final reason = '${f['reason']}'.trim();
    if (reason.length < 2) return;
    await actOr409(context, () => _api.dunningHold('${n['invoiceId']}', reason.length > 300 ? reason.substring(0, 300) : reason),
        ok: (_) => t.cstDunHeldMsg, then: _bump, reload: _bump);
  }

  Future<void> _showBody(Json n) {
    final t = context.l10n;
    return showDialog<void>(
      context: context,
      builder: (c) => AlertDialog(
        title: Text('${n['clientName']} · ${n['invoiceNo']} · ${dunningLevelLabel(t, n['level'])}'),
        content: SizedBox(
          width: 640,
          child: SingleChildScrollView(
            child: Column(mainAxisSize: MainAxisSize.min, crossAxisAlignment: CrossAxisAlignment.start, children: [
              Text(t.cstDunBodyMeta(fmtDateTime(n['createdAt']), n['approvedBy'] == null ? t.cstDunNo : t.cstDunYes, fmtDateTime(n['sentAt'])),
                  style: Theme.of(c).textTheme.bodySmall),
              const SizedBox(height: 8),
              SelectableText('${n['bodyText'] ?? ''}', key: const ValueKey('dunning-body')),
            ]),
          ),
        ),
        actions: [TextButton(onPressed: () => Navigator.pop(c), child: Text(c.l10n.commonClose))],
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final t = context.l10n;
    final canWrite = context.hasRole(['FIN']);
    final canApprove = context.hasRole(['EXEC', 'ADMIN']);
    return RoleGate(
      roles: cstReceivableReadRoles,
      what: t.cstDunWhat,
      child: PageScaffold(
        title: t.cstDunTitle,
        children: [
          Banner2(t.cstDunBanner),
          Wrap(spacing: 12, runSpacing: 8, crossAxisAlignment: WrapCrossAlignment.center, children: [
            SizedBox(
              width: 200,
              child: DropdownButtonFormField<String?>(
                key: const ValueKey('dunning-status'),
                initialValue: _status,
                isExpanded: true,
                decoration: InputDecoration(isDense: true, labelText: t.cstDunStatus),
                items: [
                  DropdownMenuItem<String?>(value: null, child: Text(t.cstDunAll)),
                  for (final s in dunningStatuses) DropdownMenuItem<String?>(value: s, child: Text(dunningStatusLabel(t, s))),
                ],
                onChanged: (v) => setState(() => _status = v),
              ),
            ),
            if (canWrite) ...[
              SizedBox(
                width: 150,
                child: TextField(
                  key: const ValueKey('dunning-asof'),
                  controller: _asOfC,
                  decoration: InputDecoration(isDense: true, labelText: t.cstAsOf, hintText: 'yyyy-MM-dd'),
                ),
              ),
              FilledButton(key: const ValueKey('dunning-run'), onPressed: _run, child: Text(t.cstDunRun)),
            ],
          ]),
          const SizedBox(height: 12),
          Loader<List<Json>>(
            deps: [_status, _v],
            load: () => _api.dunningNotices(status: _status),
            builder: (context, rows, _) => _body(context, rows, canWrite: canWrite, canApprove: canApprove),
          ),
        ],
      ),
    );
  }

  Widget _body(BuildContext context, List<Json> rows, {required bool canWrite, required bool canApprove}) {
    final t = context.l10n;
    final sum = summarizeDunning(rows);
    String kv(String s) => t.cstDunKpiValue('${sum[s]!.$1}', fmtMoney(sum[s]!.$2));
    final byLevel = {for (final l in dunningLevels) l: rows.where((r) => r['level'] == l).length};
    final shown = _level == null ? rows : rows.where((r) => r['level'] == _level).toList();
    final me = context.me;
    return Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
      Wrap(key: const ValueKey('dunning-kpis'), spacing: 8, runSpacing: 8, children: [
        Kpi(t.cstDunKpiDraft, kv('DRAFT'), tone: sum['DRAFT']!.$1 > 0 ? Tone.warn : Tone.ok),
        Kpi(t.cstDunKpiApproved, kv('APPROVED')),
        Kpi(t.cstDunSent, kv('SENT'), tone: Tone.ok),
      ]),
      const SizedBox(height: 8),
      // 3단계 칩 — 단계별 건수, 누르면 그 단계만
      Wrap(spacing: 6, runSpacing: 6, crossAxisAlignment: WrapCrossAlignment.center, children: [
        Text('${t.cstDunLevel}:'),
        ChoiceChip(key: const ValueKey('level-all'), label: Text('${t.cstDunAll} ${rows.length}'), selected: _level == null, onSelected: (_) => setState(() => _level = null)),
        for (final l in dunningLevels)
          ChoiceChip(
            key: ValueKey('level-$l'),
            label: Text('${dunningLevelLabel(t, l)} ${byLevel[l]}'),
            selected: _level == l,
            onSelected: (on) => setState(() => _level = on ? l : null),
          ),
      ]),
      const SizedBox(height: 8),
      Section(
        title: t.cstDunListTitle,
        child: DataTableView<Json>(
          tableKey: const ValueKey('dunning-table'),
          rows: shown,
          empty: t.cstDunEmpty,
          columns: [
            jc(t.cstAsOf, 'asOf'),
            Col(t.cstDunLevel, (n) => n['level'], text: (n) => dunningLevelLabel(t, n['level'])),
            jc(t.cstColClient, 'clientName'),
            jc(t.cstColInvoiceNo, 'invoiceNo'),
            jc(t.cstDunColAge, 'ageDays', numeric: true),
            jc(t.cstDunColOpen, 'openKrw', fmt: fmtMoney, numeric: true),
            Col(t.cstDunStatus, (n) => n['status'], cell: (n) => StatusBadge(dunningStatusLabel(t, n['status']), tone: dunningStatusTone(n['status']))),
          ],
          actions: (n) {
            final id = '${n['id']}';
            final st = n['status'];
            final own = me.isNotEmpty && '${n['createdBy']}' == me;
            return [
              TextButton(key: ValueKey('body-$id'), onPressed: () => _showBody(n), child: Text(t.cstDunBody)),
              if (canApprove && st == 'DRAFT' && !own)
                FilledButton(
                  key: ValueKey('approve-$id'),
                  onPressed: () => actOr409(context, () => _api.dunningApprove(id), ok: (_) => t.cstDunApprovedMsg, then: _bump, reload: _bump),
                  child: Text(t.cstDunApprove),
                ),
              if (canApprove && st == 'DRAFT' && own) Padding(padding: const EdgeInsets.symmetric(horizontal: 4), child: Text(t.cstDunOwnDraft, key: ValueKey('own-$id'))),
              if (canWrite && st == 'APPROVED')
                OutlinedButton(
                  key: ValueKey('sent-$id'),
                  onPressed: () => actOr409(context, () => _api.dunningSent(id, 'EMAIL'), ok: (_) => t.cstDunSentMsg, then: _bump, reload: _bump),
                  child: Text(t.cstDunMarkSent),
                ),
              if (canWrite && (st == 'DRAFT' || st == 'APPROVED'))
                TextButton(key: ValueKey('hold-$id'), onPressed: () => _hold(n), child: Text(t.cstDunHold)),
            ];
          },
        ),
      ),
    ]);
  }
}
