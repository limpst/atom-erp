import 'package:material_ui/material_ui.dart';

import '../../api/labels.dart';
import '../../l10n/l10n.dart';
import '../../widgets/common.dart';
import '../../widgets/data_table_view.dart';
import '../../widgets/loader.dart';
import '../projects/projects_page.dart' show serviceTypeOptions;
import 'planned_engineers.dart';
import 'sal_pipeline_page.dart' show moveOpportunity;

Tone estimateTone(Object? s) => switch ('$s') {
      'ISSUED' || 'ACCEPTED' => Tone.ok,
      'PENDING_APPROVAL' => Tone.warn,
      'REJECTED' || 'EXPIRED' => Tone.danger,
      _ => Tone.none,
    };

String pct(Object? r) => r is num ? '${(r * 1000).round() / 10}%' : '—';

/// 대가 산정 입력(erp-web FeeForm 기본값과 같음) → FeeCalcRequest
Json feeRequest(Json f, String serviceType) => {
      'asOfDate': f['asOfDate'],
      'serviceType': serviceType,
      'facility': {
        'facilityClass': 'BUILDING', 'grossAreaM2': f['grossAreaM2'], 'structure': f['structure'], 'floors': f['floors'],
        'basementFloors': f['basementFloors'], 'completionYear': f['completionYear'], 'inUse': f['inUse'] == true,
      },
      'overheadRate': f['overheadRate'],
      'techFeeRate': f['techFeeRate'],
      'expenses': ((f['travelQty'] as num?) ?? 0) > 0 ? [{'item': 'TRAVEL', 'quantity': f['travelQty'], 'unitPrice': 150000}] : <Json>[],
      'discountRate': ((f['discountPct'] as num?) ?? 0) / 100,
    };

List<FSpec> feeFields() {
  final t = AppLocale.strings;
  return [
    FSpec('asOfDate', t.salAsOfDate, kind: FKind.date, initial: todayIso()),
    FSpec('grossAreaM2', t.salFeeGrossArea, kind: FKind.number, initial: 12000),
    FSpec('structure', t.salFeeStructure, initial: 'RC'),
    FSpec('floors', t.salFeeFloors, kind: FKind.number, initial: 5),
    FSpec('basementFloors', t.salFeeBasementFloors, kind: FKind.number, initial: 1),
    FSpec('completionYear', t.salFeeCompletionYear, kind: FKind.number, initial: 2001),
    FSpec('inUse', t.salFeeInUse, kind: FKind.check, initial: true),
    FSpec('travelQty', t.salFeeTravelQty, kind: FKind.number, initial: 4),
    FSpec('discountPct', t.salFeeDiscountPct, kind: FKind.number, initial: 3),
    FSpec('overheadRate', t.salFeeOverheadRate, kind: FKind.number, initial: 1.1),
    FSpec('techFeeRate', t.salFeeTechFeeRate, kind: FKind.number, initial: 0.2),
  ];
}

Widget feeLinesTable(List<Json> lines) {
  final t = AppLocale.strings;
  return DataTableView<Json>(searchable: false, rows: lines, columns: [
    jc(t.salKind, 'lineType'),
    jc(t.salFeeWork, 'workItem'),
    jc(t.salColGrade, 'grade'),
    jc(t.salFeeManDays, 'manDays', fmt: fmtNum, numeric: true),
    jc(t.salFeeUnitPrice, 'unitPrice', fmt: fmtMoney, numeric: true),
    jc(t.salFeeQuantity, 'quantity', fmt: fmtNum, numeric: true),
    jc(t.salAmount, 'amount', fmt: fmtMoney, numeric: true),
  ]);
}

class EstimatesPage extends StatefulWidget {
  const EstimatesPage({super.key, this.initialOpp});
  final String? initialOpp;
  @override
  State<EstimatesPage> createState() => _EstimatesPageState();
}

class _EstimatesPageState extends State<EstimatesPage> {
  late String? _opp = widget.initialOpp;
  String? _est;
  Json? _preview;
  int _v = 0;
  void _bump() => setState(() => _v++);

  Future<void> _newOpp() async {
    final t = context.l10n;
    final api = context.api;
    final clients = await api.core.clients().catchError((_) => <Never>[]);
    if (!mounted) return;
    final f = await formDialog(context, t.salOppCreateTitle, [
      FSpec('title', t.salTitle, required: true),
      FSpec('clientId', t.salClient, kind: FKind.select, options: {'': t.salUndecided, for (final c in clients) c.id: c.name}, initial: ''),
      FSpec('serviceType', 'Service type', kind: FKind.select, options: serviceTypeOptions),
      FSpec('expectedAmount', t.salExpectedAmount, kind: FKind.number),
    ], submit: t.salRegister);
    if (f == null || !mounted) return;
    await act(context, () => api.sal.createOpportunity({
          'source': 'INQUIRY', 'title': f['title'], 'clientId': (f['clientId'] as String?)?.isEmpty ?? true ? null : f['clientId'],
          'serviceType': f['serviceType'], 'expectedAmount': f['expectedAmount'], 'ownerId': context.me,
        }), ok: (o) {
      _opp = '${o['id']}';
      return t.salOppCreated('${o['oppNo']}');
    }, then: _bump);
  }

  Future<void> _calc(Json opp, {required bool create}) async {
    final t = context.l10n;
    final f = await formDialog(context, create ? t.salEstCreateVersion : t.salFeePreview, feeFields(), submit: create ? t.salEstCreate : t.salCalc);
    if (f == null || !mounted) return;
    final body = feeRequest(f, '${opp['serviceType']}');
    if (create) {
      await act(context, () => context.api.sal.createEstimate('${opp['id']}', body), ok: (e) {
        _est = '${e['id']}';
        return t.salEstCreated('${e['estimateNo']}', '${e['versionNo']}', lbl(salEstimateStatusLabel, e['status']));
      }, then: _bump);
    } else {
      final r = await act(context, () => context.api.sal.calculateFee(body), ok: (r) => t.salFeeResult(fmtMoney(r['subtotal']), '${r['ruleVersion']}'));
      if (r != null) setState(() => _preview = r);
    }
  }

  @override
  Widget build(BuildContext context) => Loader<List<Json>>(
        deps: [_v],
        load: () => context.api.sal.opportunities(),
        builder: (context, opps, _) {
          final t = context.l10n;
          final opp = opps.where((o) => '${o['id']}' == _opp).firstOrNull;
          return PageScaffold(title: t.salEstPageTitle, actions: [
            if (context.hasRole(['SALES', 'EXEC'])) FilledButton.icon(onPressed: _newOpp, icon: const Icon(Icons.add), label: Text(t.salOppCreateTitle)),
          ], children: [
            Section(
              title: t.salOppSection,
              child: DataTableView<Json>(rows: opps, onTap: (o) => setState(() {
                _opp = '${o['id']}';
                _est = null;
                _preview = null;
              }), columns: [
                jc(t.salNo, 'oppNo'),
                jc(t.salTitle, 'title'),
                jc(t.salSource, 'source'),
                jc('Service type', 'serviceType'),
                Col(t.salStage, (o) => o['stage'], cell: (o) => StatusBadge(lbl(salStageLabel, o['stage']), tone: '${o['id']}' == _opp ? Tone.info : Tone.none)),
                jc(t.salExpectedAmount, 'expectedAmount', fmt: fmtMoney, numeric: true),
                jc(t.salProbability, 'probability', fmt: (v) => v == null ? '—' : '$v%', numeric: true),
                jc(t.salDue, 'dueDate'),
              ]),
            ),
            if (opp != null) _oppPanel(context, opp),
          ]);
        },
      );

  Widget _oppPanel(BuildContext context, Json opp) {
    final t = context.l10n;
    return Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
        Section(
          title: '${opp['oppNo']} ${opp['title']}',
          actions: [StatusBadge(lbl(salStageLabel, opp['stage']), tone: Tone.info)],
          child: Wrap(spacing: 8, runSpacing: 8, children: [
            // erp-web: 단계 버튼은 SALES 만(LOST 는 보드에서), 입찰 품의 승인(BID_APPROVED)은 EXEC
            for (final to in salStageNext['${opp['stage']}'] ?? const <String>[])
              if ((to == 'BID_APPROVED' && context.hasRole(['EXEC'])) || (context.hasRole(['SALES']) && to != 'LOST' && !salSystemOnlyStages.contains(to)))
                OutlinedButton(key: ValueKey('opp-move-$to'), onPressed: () => moveOpportunity(context, opp, to, _bump), child: Text('→ ${lbl(salStageLabel, to)}')),
            OutlinedButton(onPressed: () => _calc(opp, create: false), child: Text(t.salFeePreview)),
            if (context.hasRole(['SALES'])) FilledButton(onPressed: () => _calc(opp, create: true), child: Text(t.salEstCreateVersion)),
          ]),
        ),
        PlannedEngineersSection(key: ValueKey('pe-${opp['id']}'), opp: opp),
        ContractsSection(opp: opp, onChanged: _bump),
        if (_preview != null)
          Section(
            title: t.salFeeSectionTitle('${_preview!['ruleVersion']}', '${_preview!['legalBasis']}'),
            child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
              Wrap(spacing: 8, runSpacing: 8, children: [
                Kpi(t.salFeeDirectLabor, fmtMoney(_preview!['directLabor'])),
                Kpi(t.salFeeDirectExpense, fmtMoney(_preview!['directExpense'])),
                Kpi(t.salFeeOverhead, fmtMoney(_preview!['overhead'])),
                Kpi(t.salFeeTechFee, fmtMoney(_preview!['techFee'])),
                Kpi(t.salFeeSubtotal, fmtMoney(_preview!['subtotal'])),
                Kpi('VAT', fmtMoney(_preview!['vat'])),
              ]),
              for (final w in ((_preview!['warnings'] as List?) ?? const [])) Banner2('$w', tone: Tone.warn),
              feeLinesTable(asList(_preview!['lines'])),
            ]),
          ),
        Loader<List<Json>>(
          deps: [opp['id'], _v],
          load: () => context.api.sal.estimates('${opp['id']}'),
          builder: (context, vs, _) => Section(
            title: t.salEstVersions,
            child: DataTableView<Json>(searchable: false, rows: vs, onTap: (e) => setState(() => _est = '${e['id']}'), columns: [
              jc(t.salNo, 'estimateNo'),
              jc(t.salVersion, 'versionNo', numeric: true),
              Col(t.salStatus, (e) => e['status'], cell: (e) => StatusBadge(lbl(salEstimateStatusLabel, e['status']), tone: estimateTone(e['status']))),
              jc(t.salAsOfDate, 'asOfDate'),
              jc(t.salFeeSubtotal, 'subtotal', fmt: fmtMoney, numeric: true),
              jc(t.salDiscountRate, 'discountRate', fmt: pct, numeric: true),
              jc(t.salOfferAmount, 'offerAmount', fmt: fmtMoney, numeric: true),
            ]),
          ),
        ),
        if (_est != null)
          Loader<Json>(
            deps: [_est, _v],
            load: () => context.api.sal.estimate(_est!),
            builder: (context, e, _) {
              final st = '${e['status']}';
              final api = context.api.sal;
              return Section(
                title: t.salEstTitle('${e['estimateNo']}', '${e['versionNo']}'),
                actions: [StatusBadge(lbl(salEstimateStatusLabel, st), tone: estimateTone(st))],
                child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
                  Wrap(spacing: 8, runSpacing: 8, children: [
                    Kpi(t.salFee, fmtMoney(e['subtotal'])),
                    Kpi(t.salDiscountRate, pct(e['discountRate'])),
                    Kpi(t.salAuthorDiscountLimit, pct(e['authorDiscountLimit'] ?? e['discountLimit'])),
                    Kpi(t.salOfferAmount, fmtMoney(e['offerAmount'])),
                    Kpi('VAT', fmtMoney(e['vat'])),
                    Kpi(t.salValidUntil, '${e['validUntil']}'),
                  ]),
                  const SizedBox(height: 8),
                  Wrap(spacing: 8, runSpacing: 8, children: [
                    // erp-web: 발행은 DRAFT · PENDING_APPROVAL(임원 승인 뒤 다시 발행)에서 SALES · EXEC
                    if ((st == 'DRAFT' || st == 'PENDING_APPROVAL') && context.hasRole(['SALES', 'EXEC']))
                      FilledButton(key: const ValueKey('issue-estimate'), onPressed: () => act(context, () => api.issue('${e['id']}'), ok: (r) => t.salEstIssued(lbl(salEstimateStatusLabel, r['status'])), then: _bump), child: Text(t.salEstIssue)),
                    if (st == 'PENDING_APPROVAL' && e['approvedBy'] != null)
                      Text(t.salesAiApprovedReissue, key: const ValueKey('approve-discount-done'))
                    // SAL-06 직무 분리: 본인이 작성한 견적은 승인 불가(다른 임원)
                    else if (st == 'PENDING_APPROVAL' && context.hasRole(['EXEC']) && e['createdBy'] != null && e['createdBy'] == context.me)
                      Text(t.salesAiSelfApproveBlocked, key: const ValueKey('approve-discount-self'))
                    else if (st == 'PENDING_APPROVAL' && !context.hasRole(['EXEC']))
                      Text(t.salesAiWaitingExec, key: const ValueKey('approve-discount-wait'))
                    else if (st == 'PENDING_APPROVAL' && context.hasRole(['EXEC'])) ...[
                      FilledButton(
                        key: const ValueKey('approve-discount'),
                        onPressed: () => act(context, () => api.approveDiscount(e, 'APPROVE'), ok: (r) => t.salEstDiscountApproved(lbl(salEstimateStatusLabel, r['status'])), then: _bump),
                        child: Text(t.salEstApproveDiscount),
                      ),
                      OutlinedButton(
                        onPressed: () async {
                          final f = await formDialog(context, t.salEstRejectDiscount, [FSpec('comment', t.salComment)], submit: t.salReject);
                          if (f == null || !context.mounted) return;
                          await act(context, () => api.approveDiscount(e, 'REJECT', comment: f['comment']), ok: (r) => t.salEstRejected(lbl(salEstimateStatusLabel, r['status'])), then: _bump);
                        },
                        child: Text(t.salReject),
                      ),
                    ],
                    if (st == 'ISSUED' && context.hasRole(['SALES']))
                      OutlinedButton(onPressed: () => act(context, () => api.send('${e['id']}'), ok: (_) => t.salEstSend, then: _bump), child: Text(t.salEstSend)),
                    if (st == 'SENT' && context.hasRole(['SALES'])) ...[
                      OutlinedButton(onPressed: () => act(context, () => api.accept('${e['id']}'), ok: (_) => t.salEstAccept, then: _bump), child: Text(t.salEstAccept)),
                      OutlinedButton(onPressed: () => act(context, () => api.reject('${e['id']}'), ok: (_) => t.salEstDecline, then: _bump), child: Text(t.salEstDecline)),
                    ],
                  ]),
                  const SizedBox(height: 8),
                  feeLinesTable(asList(e['lines'])),
                ]),
              );
            },
          ),
      ]);
  }
}
