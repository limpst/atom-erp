import 'package:material_ui/material_ui.dart';

import '../../api/labels.dart';
import '../../l10n/l10n.dart';
import '../../widgets/common.dart';
import '../../widgets/data_table_view.dart';
import '../../widgets/loader.dart';
import '../../widgets/pickers.dart';
import 'due_auto_lead_page.dart';

/// "0.877, 0.882" · "87.7 88.2" 처럼 적은 투찰률 목록 → 비율(0~1). 1 보다 큰 값은 % 로 본다(erp-web parseBidRates 와 같음)
List<double> parseBidRates(String text) => text
    .split(RegExp(r'[\s,]+'))
    .map((t) => t.trim())
    .where((t) => t.isNotEmpty)
    .map(double.tryParse)
    .whereType<double>()
    .where((n) => n.isFinite && n > 0)
    .map((n) => n > 1 ? (n * 1000).round() / 100000 : n)
    .toList();

/// 단계 이동(보드). BID_APPROVED 는 임원 승인 API, LOST · DROPPED 는 사유를 묻는다.
Future<void> moveOpportunity(BuildContext context, Json o, String to, VoidCallback then) async {
  final t = context.l10n;
  final api = context.api.sal;
  String? note, lostReason;
  if (to == 'LOST' || to == 'DROPPED' || to == 'BID_APPROVED') {
    final f = await formDialog(context, '${o['oppNo']} → ${lbl(salStageLabel, to)}', [
      if (to == 'LOST') FSpec('lostReason', t.salLostReason, kind: FKind.select, options: salLostReasonLabel),
      FSpec('note', t.salNote),
    ], submit: t.salMove);
    if (f == null) return;
    note = f['note'];
    lostReason = f['lostReason'];
  }
  if (!context.mounted) return;
  await act(context, () => to == 'BID_APPROVED'
      ? api.approveBid(o, note: note)
      : api.move(o, {'toStage': to, 'note': note, 'lostReason': lostReason, 'ownerId': o['ownerId'] ?? context.me}),
      ok: (r) => '${r['oppNo']} → ${lbl(salStageLabel, r['stage'])}', then: then);
}

class SalPipelinePage extends StatefulWidget {
  const SalPipelinePage({super.key, this.initialTab});
  final String? initialTab;
  @override
  State<SalPipelinePage> createState() => _SalPipelinePageState();
}

class _SalPipelinePageState extends State<SalPipelinePage> {
  int _v = 0;
  String? _kw;
  String? _simOpp;
  Json? _sim;
  bool _autoOnly = false;
  void _bump() => setState(() => _v++);

  Widget _board(BuildContext context) => Loader<List<Json>>(
        deps: [_v],
        load: () => context.api.sal.opportunities(),
        builder: (context, all, _) {
          final t = context.l10n;
          final opps = _autoOnly ? all.where((o) => o['autoLead'] == true).toList() : all;
          return Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
            Wrap(children: [ // Wrap: 글자 200 % 에서 넘치지 않게(WCAG 1.4.4)
              FilterChip(
                key: const ValueKey('board-auto-only'),
                label: Text(t.salBoardAutoOnly('${all.where((o) => o['autoLead'] == true).length}')),
                selected: _autoOnly,
                onSelected: (v) => setState(() => _autoOnly = v),
              ),
            ]),
            const SizedBox(height: 8),
            SingleChildScrollView(
              scrollDirection: Axis.horizontal,
              child: Row(crossAxisAlignment: CrossAxisAlignment.start, children: [
                for (final s in salBoardStages)
                  Container(
                    width: 230,
                    margin: const EdgeInsets.only(right: 8),
                    padding: const EdgeInsets.all(8),
                    decoration: BoxDecoration(color: Theme.of(context).colorScheme.surfaceContainerHighest, borderRadius: BorderRadius.circular(8)),
                    child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
                      Text('${lbl(salStageLabel, s)} (${opps.where((o) => o['stage'] == s).length})', style: const TextStyle(fontWeight: FontWeight.bold)),
                      const SizedBox(height: 6),
                      for (final o in opps.where((o) => o['stage'] == s))
                        Card(
                          child: Padding(
                            padding: const EdgeInsets.all(8),
                            child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
                              Text('${o['oppNo']}', style: Theme.of(context).textTheme.labelSmall),
                              Text('${o['title']}', maxLines: 2, overflow: TextOverflow.ellipsis),
                              Text(t.salBoardCardAmount(fmtMoney(o['expectedAmount']), '${o['probability'] ?? '—'}'), style: Theme.of(context).textTheme.bodySmall),
                              if (o['criteriaChanged'] == true) StatusBadge(t.salBoardCriteriaChanged, tone: Tone.warn),
                              if (o['autoLead'] == true)
                                InkWell(onTap: () => showDueEvidence(context, '${o['id']}'), child: const DueAutoLeadBadge()),
                              Wrap(spacing: 2, children: [
                                for (final to in salStageNext['${o['stage']}'] ?? const <String>[])
                                  if (!salSystemOnlyStages.contains(to) || to == 'BID_APPROVED')
                                    TextButton(
                                      style: TextButton.styleFrom(visualDensity: VisualDensity.compact, padding: const EdgeInsets.symmetric(horizontal: 4)),
                                      onPressed: () => moveOpportunity(context, o, to, _bump),
                                      child: Text('→ ${lbl(salStageLabel, to)}'),
                                    ),
                              ]),
                            ]),
                          ),
                        ),
                    ]),
                  ),
              ]),
            ),
          ]);
        },
      );

  Widget _notices(BuildContext context) {
    final t = context.l10n;
    return Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
        Wrap(spacing: 8, runSpacing: 8, crossAxisAlignment: WrapCrossAlignment.center, children: [
          SizedBox(width: 280, child: TextField(decoration: InputDecoration(isDense: true, labelText: t.salNoticeSearch), onSubmitted: (v) => setState(() => _kw = v.trim()))),
          if (context.hasRole(['SALES', 'ADMIN']))
            FilledButton(
              key: const ValueKey('collect-now'),
              onPressed: () => act(context, () => context.api.sal.collectNow(),
                  ok: (r) => r['success'] == true ? t.salCollectDone('${r['from']}', '${r['to']}', '${r['fetched']}', '${r['inserted']}') : t.salCollectFailed('${r['error']}'), then: _bump),
              child: Text(t.salCollectNow),
            ),
        ]),
        const SizedBox(height: 8),
        Loader<List<Json>>(
          deps: [_kw, _v],
          load: () => context.api.sal.notices(q: _kw),
          builder: (context, rows, _) => Section(
            title: t.salNoticesTitle,
            child: DataTableView<Json>(rows: rows, columns: [
              Col(t.salNoticeNo, (n) => '${n['bidNo']}-${n['bidSeq']}'),
              jc(t.salTitle, 'title'),
              Col(t.salNoticeOrgs, (n) => '${n['orgName'] ?? ''} / ${n['demandOrgName'] ?? ''}'),
              jc(t.salEstPrice, 'estPrice', fmt: fmtMoney, numeric: true),
              jc(t.salNoticeCloseAt, 'closeAt', fmt: fmtDateTime),
              jc(t.salKind, 'noticeKind'),
              jc(t.salNoticeFit, 'fitScore', fmt: fmtNum, numeric: true),
              Col(t.salStatus, (n) => n['status'], text: (n) => lbl(salNoticeStatusLabel, n['status'])),
            ], actions: (n) => [
              if (n['status'] == 'NEW' || n['status'] == 'WATCHING')
                TextButton(
                  onPressed: () => act(context, () => context.api.sal.createOpportunity({
                        'source': 'G2B', 'bidNoticeId': n['id'], 'serviceType': 'PRECISE_INSPECTION', 'title': n['title'],
                        'expectedAmount': n['estPrice'], 'ownerId': context.me,
                      }), ok: (o) => t.salOppCreatedLead('${o['oppNo']}'), then: _bump),
                  child: Text(t.salOppCreateButton),
                ),
            ]),
          ),
        ),
        Loader<List<Json>>(
          deps: [_v],
          load: () => context.api.sal.collectLogs(),
          builder: (context, logs, _) => Section(
            title: t.salCollectLogTitle,
            child: DataTableView<Json>(searchable: false, rows: logs, columns: [
              jc(t.salKind, 'jobType'),
              Col(t.salRange, (l) => '${fmtDateTime(l['rangeFrom'])} ~ ${fmtDateTime(l['rangeTo'])}'),
              jc(t.salStartedAt, 'startedAt', fmt: fmtDateTime),
              Col(t.salResult, (l) => l['success'], cell: (l) => StatusBadge(l['success'] == true ? t.salResultOk : (l['success'] == false ? t.salResultFail : t.salResultRunning), tone: l['success'] == true ? Tone.ok : Tone.danger)),
              jc(t.salFetched, 'fetched', numeric: true),
              jc(t.salInserted, 'inserted', numeric: true),
              jc(t.salError, 'error'),
            ]),
          ),
        ),
      ]);
  }

  Widget _simulation(BuildContext context) => Loader<List<Json>>(
        load: () => context.api.sal.opportunities(),
        builder: (context, opps, _) {
          final t = context.l10n;
          final sim = _sim;
          return Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
            Wrap(spacing: 8, runSpacing: 8, crossAxisAlignment: WrapCrossAlignment.center, children: [
              JsonDropdown(items: opps, value: _simOpp, label: t.salOpp, text: (o) => '${o['oppNo']} ${o['title']}', onChanged: (v) => setState(() => _simOpp = v)),
              FilledButton(
                key: const ValueKey('sim-run'),
                onPressed: _simOpp == null
                    ? null
                    : () async {
                        final f = await formDialog(context, t.salSimTitle, [
                          FSpec('noticeDate', t.salSimNoticeDate, kind: FKind.date, initial: todayIso()),
                          FSpec('estPrice', t.salSimEstPrice, kind: FKind.number),
                          FSpec('bidRates', t.salSimBidRates, initial: '87.7, 88, 88.5, 90', required: true),
                          FSpec('engineersQualified', t.salSimEngQualified, kind: FKind.number, initial: 6),
                          FSpec('engineersRequired', t.salSimEngRequired, kind: FKind.number, initial: 5),
                          FSpec('creditGrade', t.salSimCreditGrade, kind: FKind.select, options: {for (final g in ['AAA', 'AA+', 'A0', 'BBB0', 'BB0']) g: g}, initial: 'A0'),
                          FSpec('disabled', t.salSimDisabledWorkplace, kind: FKind.check),
                        ], submit: t.salCalc);
                        if (f == null || !context.mounted) return;
                        final r = await act(context, () => context.api.sal.simulate(_simOpp!, {
                              'noticeDate': f['noticeDate'], 'estPrice': f['estPrice'], 'bidRates': parseBidRates(f['bidRates']),
                              'engineersQualified': f['engineersQualified'], 'engineersRequired': f['engineersRequired'],
                              'creditGrade': f['creditGrade'], 'disabledStandardWorkplace': f['disabled'] == true,
                            }), ok: (r) => t.salSimDone('${r['recommendedBidRate'] ?? '—'}'));
                        if (r != null) setState(() => _sim = r);
                      },
                child: Text(t.salCalc),
              ),
            ]),
            if (sim != null) ...[
              const SizedBox(height: 8),
              if (sim['notice'] != null) Banner2('${sim['notice']}', tone: Tone.warn),
              Wrap(spacing: 8, runSpacing: 8, children: [
                Kpi(t.salSimCriteria, '${sim['criteriaCode']}'),
                Kpi(t.salSimPassScore, fmtNum(sim['passScore'])),
                Kpi(t.salSimLowerLimit, fmtNum(sim['lowerLimitRate'], 4)),
                Kpi(t.salSimCapabilityTotal, fmtNum(asJson(sim['capability'])['total'])),
                Kpi(t.salSimRecommendedRate, fmtNum(sim['recommendedBidRate'], 5)),
              ]),
              Section(
                title: t.salSimCapabilityItems,
                child: DataTableView<Json>(searchable: false, rows: asList(asJson(sim['capability'])['items']), columns: [
                  jc(t.salSimItem, 'key', fmt: (v) => lbl(salCapabilityLabel, v)),
                  Col(t.salSimInput, (i) => '${i['raw']}'),
                  jc(t.salSimRatio, 'ratio', fmt: (v) => fmtNum(v, 3), numeric: true),
                  Col(t.salSimScoreMax, (i) => i['score'], text: (i) => '${fmtNum(i['score'])} / ${fmtNum(i['max'])}'),
                ]),
              ),
              Section(
                title: t.salSimScenarios,
                child: DataTableView<Json>(searchable: false, rows: asList(sim['scenarios']), columns: [
                  jc(t.salSimBidRate, 'bidRate', fmt: (v) => fmtNum(v, 5), numeric: true),
                  jc(t.salSimPriceScore, 'priceScore', fmt: fmtNum, numeric: true),
                  jc(t.salSimTotal, 'total', fmt: fmtNum, numeric: true),
                  Col(t.salSimVerdict, (s) => s['pass'], cell: (s) => StatusBadge(s['belowLowerLimit'] == true ? t.salSimBelowLower : (s['pass'] == true ? t.salSimPass : t.salSimFail), tone: s['pass'] == true ? Tone.ok : Tone.danger)),
                ]),
              ),
              Section(
                title: t.salSimPerfRecords,
                child: DataTableView<Json>(searchable: false, rows: asList(asJson(sim['inputs'])['performanceRecords']), columns: [
                  jc(t.salSimCert, 'certNo'), jc(t.salAmount, 'amountKrw', fmt: fmtMoney, numeric: true), jc(t.salSimJointShare, 'jointShare', fmt: (v) => fmtNum(v, 3), numeric: true),
                  jc(t.salCtEndDate, 'endDate'), jc(t.salSimCredited, 'creditedKrw', fmt: fmtMoney, numeric: true),
                ]),
              ),
            ],
          ]);
        },
      );

  @override
  Widget build(BuildContext context) {
    final t = context.l10n;
    return PageScaffold(title: t.salPipelineTitle, children: [
        Tabs(
          initial: switch (widget.initialTab) { 'notices' => 1, 'sim' => 2, 'due' => 3, _ => 0 },
          tabs: {t.salTabBoard: _board, t.salTabNotices: _notices, t.salSimTitle: _simulation, t.salDueAutoLead: (c) => const DueAutoLeadPanel()},
        ),
      ]);
  }
}
