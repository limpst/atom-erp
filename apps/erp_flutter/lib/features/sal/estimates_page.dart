import 'package:material_ui/material_ui.dart';

import '../../api/labels.dart';
import '../../widgets/common.dart';
import '../../widgets/data_table_view.dart';
import '../../widgets/loader.dart';
import '../projects/projects_page.dart' show serviceTypes;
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

List<FSpec> feeFields() => [
      FSpec('asOfDate', '기준일', kind: FKind.date, initial: todayIso()),
      const FSpec('grossAreaM2', '연면적(m2)', kind: FKind.number, initial: 12000),
      const FSpec('structure', '구조', initial: 'RC'),
      const FSpec('floors', '지상 층수', kind: FKind.number, initial: 5),
      const FSpec('basementFloors', '지하 층수', kind: FKind.number, initial: 1),
      const FSpec('completionYear', '준공 연도', kind: FKind.number, initial: 2001),
      const FSpec('inUse', '사용 중', kind: FKind.check, initial: true),
      const FSpec('travelQty', '출장(회)', kind: FKind.number, initial: 4),
      const FSpec('discountPct', '할인율(%)', kind: FKind.number, initial: 3),
      const FSpec('overheadRate', '제경비율', kind: FKind.number, initial: 1.1),
      const FSpec('techFeeRate', '기술료율', kind: FKind.number, initial: 0.2),
    ];

Widget feeLinesTable(List<Json> lines) => DataTableView<Json>(searchable: false, rows: lines, columns: [
      jc('구분', 'lineType'),
      jc('작업', 'workItem'),
      jc('등급', 'grade'),
      jc('인·일', 'manDays', fmt: fmtNum, numeric: true),
      jc('단가', 'unitPrice', fmt: fmtMoney, numeric: true),
      jc('수량', 'quantity', fmt: fmtNum, numeric: true),
      jc('금액', 'amount', fmt: fmtMoney, numeric: true),
    ]);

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
    final api = context.api;
    final clients = await api.core.clients().catchError((_) => <Never>[]);
    if (!mounted) return;
    final f = await formDialog(context, '영업기회 등록', [
      const FSpec('title', '제목', required: true),
      FSpec('clientId', '고객', kind: FKind.select, options: {'': '(미정)', for (final c in clients) c.id: c.name}, initial: ''),
      const FSpec('serviceType', 'Service type', kind: FKind.select, options: serviceTypes),
      const FSpec('expectedAmount', '예상 금액', kind: FKind.number),
    ], submit: '등록');
    if (f == null || !mounted) return;
    await act(context, () => api.sal.createOpportunity({
          'source': 'INQUIRY', 'title': f['title'], 'clientId': (f['clientId'] as String?)?.isEmpty ?? true ? null : f['clientId'],
          'serviceType': f['serviceType'], 'expectedAmount': f['expectedAmount'], 'ownerId': context.me,
        }), ok: (o) {
      _opp = '${o['id']}';
      return '영업기회 ${o['oppNo']} 등록';
    }, then: _bump);
  }

  Future<void> _calc(Json opp, {required bool create}) async {
    final f = await formDialog(context, create ? '견적 버전 만들기' : '대가 산정 미리보기', feeFields(), submit: create ? '견적 만들기' : '계산');
    if (f == null || !mounted) return;
    final body = feeRequest(f, '${opp['serviceType']}');
    if (create) {
      await act(context, () => context.api.sal.createEstimate('${opp['id']}', body), ok: (e) {
        _est = '${e['id']}';
        return '견적 ${e['estimateNo']} v${e['versionNo']} — ${lbl(salEstimateStatusLabel, e['status'])}';
      }, then: _bump);
    } else {
      final r = await act(context, () => context.api.sal.calculateFee(body), ok: (r) => '용역비 ${fmtMoney(r['subtotal'])}원 (${r['ruleVersion']})');
      if (r != null) setState(() => _preview = r);
    }
  }

  @override
  Widget build(BuildContext context) => Loader<List<Json>>(
        deps: [_v],
        load: () => context.api.sal.opportunities(),
        builder: (context, opps, _) {
          final opp = opps.where((o) => '${o['id']}' == _opp).firstOrNull;
          return PageScaffold(title: '영업기회 · 견적', actions: [
            if (context.hasRole(['SALES', 'EXEC'])) FilledButton.icon(onPressed: _newOpp, icon: const Icon(Icons.add), label: const Text('영업기회 등록')),
          ], children: [
            Section(
              title: '영업기회 (SAL opportunities)',
              child: DataTableView<Json>(rows: opps, onTap: (o) => setState(() {
                _opp = '${o['id']}';
                _est = null;
                _preview = null;
              }), columns: [
                jc('번호', 'oppNo'),
                jc('제목', 'title'),
                jc('출처', 'source'),
                jc('Service type', 'serviceType'),
                Col('단계', (o) => o['stage'], cell: (o) => StatusBadge(lbl(salStageLabel, o['stage']), tone: '${o['id']}' == _opp ? Tone.info : Tone.none)),
                jc('예상 금액', 'expectedAmount', fmt: fmtMoney, numeric: true),
                jc('확률', 'probability', fmt: (v) => v == null ? '—' : '$v%', numeric: true),
                jc('도래', 'dueDate'),
              ]),
            ),
            if (opp != null) _oppPanel(context, opp),
          ]);
        },
      );

  Widget _oppPanel(BuildContext context, Json opp) => Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
        Section(
          title: '${opp['oppNo']} ${opp['title']}',
          actions: [StatusBadge(lbl(salStageLabel, opp['stage']), tone: Tone.info)],
          child: Wrap(spacing: 8, runSpacing: 8, children: [
            for (final to in salStageNext['${opp['stage']}'] ?? const <String>[])
              if (!salSystemOnlyStages.contains(to) || (to == 'BID_APPROVED' && context.hasRole(['EXEC'])))
                OutlinedButton(onPressed: () => moveOpportunity(context, opp, to, _bump), child: Text('→ ${lbl(salStageLabel, to)}')),
            OutlinedButton(onPressed: () => _calc(opp, create: false), child: const Text('대가 산정 미리보기')),
            if (context.hasRole(['SALES'])) FilledButton(onPressed: () => _calc(opp, create: true), child: const Text('견적 버전 만들기')),
          ]),
        ),
        PlannedEngineersSection(key: ValueKey('pe-${opp['id']}'), opp: opp),
        ContractsSection(opp: opp, onChanged: _bump),
        if (_preview != null)
          Section(
            title: '대가 산정 — ${_preview!['ruleVersion']} (${_preview!['legalBasis']})',
            child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
              Wrap(spacing: 8, runSpacing: 8, children: [
                Kpi('직접인건비', fmtMoney(_preview!['directLabor'])),
                Kpi('직접경비', fmtMoney(_preview!['directExpense'])),
                Kpi('제경비', fmtMoney(_preview!['overhead'])),
                Kpi('기술료', fmtMoney(_preview!['techFee'])),
                Kpi('용역비(할인 전)', fmtMoney(_preview!['subtotal'])),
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
            title: '견적 버전',
            child: DataTableView<Json>(searchable: false, rows: vs, onTap: (e) => setState(() => _est = '${e['id']}'), columns: [
              jc('번호', 'estimateNo'),
              jc('버전', 'versionNo', numeric: true),
              Col('상태', (e) => e['status'], cell: (e) => StatusBadge(lbl(salEstimateStatusLabel, e['status']), tone: estimateTone(e['status']))),
              jc('기준일', 'asOfDate'),
              jc('용역비(할인 전)', 'subtotal', fmt: fmtMoney, numeric: true),
              jc('할인율', 'discountRate', fmt: pct, numeric: true),
              jc('제시 금액', 'offerAmount', fmt: fmtMoney, numeric: true),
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
                title: '견적 ${e['estimateNo']} v${e['versionNo']}',
                actions: [StatusBadge(lbl(salEstimateStatusLabel, st), tone: estimateTone(st))],
                child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
                  Wrap(spacing: 8, runSpacing: 8, children: [
                    Kpi('용역비', fmtMoney(e['subtotal'])),
                    Kpi('할인율', pct(e['discountRate'])),
                    Kpi('작성자 할인 한도', pct(e['authorDiscountLimit'] ?? e['discountLimit'])),
                    Kpi('제시 금액', fmtMoney(e['offerAmount'])),
                    Kpi('VAT', fmtMoney(e['vat'])),
                    Kpi('유효기한', '${e['validUntil']}'),
                  ]),
                  const SizedBox(height: 8),
                  Wrap(spacing: 8, runSpacing: 8, children: [
                    if (st == 'DRAFT' && context.hasRole(['SALES']))
                      FilledButton(onPressed: () => act(context, () => api.issue('${e['id']}'), ok: (r) => '발행 → ${lbl(salEstimateStatusLabel, r['status'])}', then: _bump), child: const Text('발행')),
                    if (st == 'PENDING_APPROVAL' && context.hasRole(['EXEC'])) ...[
                      FilledButton(
                        key: const ValueKey('approve-discount'),
                        onPressed: () => act(context, () => api.approveDiscount(e, 'APPROVE'), ok: (r) => '할인 승인 → ${lbl(salEstimateStatusLabel, r['status'])}', then: _bump),
                        child: const Text('할인 승인'),
                      ),
                      OutlinedButton(
                        onPressed: () async {
                          final f = await formDialog(context, '할인 반려', [const FSpec('comment', '의견')], submit: '반려');
                          if (f == null || !context.mounted) return;
                          await act(context, () => api.approveDiscount(e, 'REJECT', comment: f['comment']), ok: (r) => '반려 → ${lbl(salEstimateStatusLabel, r['status'])}', then: _bump);
                        },
                        child: const Text('반려'),
                      ),
                    ],
                    if (st == 'ISSUED' && context.hasRole(['SALES']))
                      OutlinedButton(onPressed: () => act(context, () => api.send('${e['id']}'), ok: (_) => '고객 송부', then: _bump), child: const Text('고객 송부')),
                    if (st == 'SENT' && context.hasRole(['SALES'])) ...[
                      OutlinedButton(onPressed: () => act(context, () => api.accept('${e['id']}'), ok: (_) => '수락 기록', then: _bump), child: const Text('수락 기록')),
                      OutlinedButton(onPressed: () => act(context, () => api.reject('${e['id']}'), ok: (_) => '거절 기록', then: _bump), child: const Text('거절 기록')),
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
