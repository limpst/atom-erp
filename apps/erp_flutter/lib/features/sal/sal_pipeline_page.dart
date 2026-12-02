import 'package:material_ui/material_ui.dart';

import '../../api/labels.dart';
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
  final api = context.api.sal;
  String? note, lostReason;
  if (to == 'LOST' || to == 'DROPPED' || to == 'BID_APPROVED') {
    final f = await formDialog(context, '${o['oppNo']} → ${lbl(salStageLabel, to)}', [
      if (to == 'LOST') FSpec('lostReason', '실주 사유', kind: FKind.select, options: salLostReasonLabel),
      const FSpec('note', '메모'),
    ], submit: '이동');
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
          final opps = _autoOnly ? all.where((o) => o['autoLead'] == true).toList() : all;
          return Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
            Wrap(children: [ // Wrap: 글자 200 % 에서 넘치지 않게(WCAG 1.4.4)
              FilterChip(
                key: const ValueKey('board-auto-only'),
                label: Text('점검 도래 자동 등록만 (${all.where((o) => o['autoLead'] == true).length})'),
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
                              Text('${fmtMoney(o['expectedAmount'])}원 · ${o['probability'] ?? '—'}%', style: Theme.of(context).textTheme.bodySmall),
                              if (o['criteriaChanged'] == true) const StatusBadge('기준 변경', tone: Tone.warn),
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

  Widget _notices(BuildContext context) => Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
        Wrap(spacing: 8, runSpacing: 8, crossAxisAlignment: WrapCrossAlignment.center, children: [
          SizedBox(width: 280, child: TextField(decoration: const InputDecoration(isDense: true, labelText: '서버 검색(제목 · 기관)'), onSubmitted: (v) => setState(() => _kw = v.trim()))),
          if (context.hasRole(['SALES', 'ADMIN']))
            FilledButton(
              key: const ValueKey('collect-now'),
              onPressed: () => act(context, () => context.api.sal.collectNow(),
                  ok: (r) => r['success'] == true ? '수집 ${r['from']}~${r['to']}: ${r['fetched']}건 · 신규 ${r['inserted']}' : '수집 실패: ${r['error']}', then: _bump),
              child: const Text('지금 수집'),
            ),
        ]),
        const SizedBox(height: 8),
        Loader<List<Json>>(
          deps: [_kw, _v],
          load: () => context.api.sal.notices(q: _kw),
          builder: (context, rows, _) => Section(
            title: '수집된 공고',
            child: DataTableView<Json>(rows: rows, columns: [
              Col('공고번호', (n) => '${n['bidNo']}-${n['bidSeq']}'),
              jc('제목', 'title'),
              Col('공고 · 수요기관', (n) => '${n['orgName'] ?? ''} / ${n['demandOrgName'] ?? ''}'),
              jc('추정가격', 'estPrice', fmt: fmtMoney, numeric: true),
              jc('마감', 'closeAt', fmt: fmtDateTime),
              jc('구분', 'noticeKind'),
              jc('적합', 'fitScore', fmt: fmtNum, numeric: true),
              Col('상태', (n) => n['status'], text: (n) => lbl(salNoticeStatusLabel, n['status'])),
            ], actions: (n) => [
              if (n['status'] == 'NEW' || n['status'] == 'WATCHING')
                TextButton(
                  onPressed: () => act(context, () => context.api.sal.createOpportunity({
                        'source': 'G2B', 'bidNoticeId': n['id'], 'serviceType': 'PRECISE_INSPECTION', 'title': n['title'],
                        'expectedAmount': n['estPrice'], 'ownerId': context.me,
                      }), ok: (o) => '영업기회 ${o['oppNo']} 생성(리드)', then: _bump),
                  child: const Text('기회 만들기'),
                ),
            ]),
          ),
        ),
        Loader<List<Json>>(
          deps: [_v],
          load: () => context.api.sal.collectLogs(),
          builder: (context, logs, _) => Section(
            title: '수집 이력(나라장터)',
            child: DataTableView<Json>(searchable: false, rows: logs, columns: [
              jc('구분', 'jobType'),
              Col('구간', (l) => '${fmtDateTime(l['rangeFrom'])} ~ ${fmtDateTime(l['rangeTo'])}'),
              jc('시작', 'startedAt', fmt: fmtDateTime),
              Col('결과', (l) => l['success'], cell: (l) => StatusBadge(l['success'] == true ? '성공' : (l['success'] == false ? '실패' : '진행'), tone: l['success'] == true ? Tone.ok : Tone.danger)),
              jc('받음', 'fetched', numeric: true),
              jc('신규', 'inserted', numeric: true),
              jc('오류', 'error'),
            ]),
          ),
        ),
      ]);

  Widget _simulation(BuildContext context) => Loader<List<Json>>(
        load: () => context.api.sal.opportunities(),
        builder: (context, opps, _) {
          final sim = _sim;
          return Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
            Wrap(spacing: 8, runSpacing: 8, crossAxisAlignment: WrapCrossAlignment.center, children: [
              JsonDropdown(items: opps, value: _simOpp, label: '영업기회', text: (o) => '${o['oppNo']} ${o['title']}', onChanged: (v) => setState(() => _simOpp = v)),
              FilledButton(
                key: const ValueKey('sim-run'),
                onPressed: _simOpp == null
                    ? null
                    : () async {
                        final f = await formDialog(context, '적격심사 시뮬레이션', [
                          FSpec('noticeDate', '공고일', kind: FKind.date, initial: todayIso()),
                          const FSpec('estPrice', '추정가격(원, 비우면 공고값)', kind: FKind.number),
                          const FSpec('bidRates', '투찰률 목록(%, 쉼표)', initial: '87.7, 88, 88.5, 90', required: true),
                          const FSpec('engineersQualified', '보유 기술자(명)', kind: FKind.number, initial: 6),
                          const FSpec('engineersRequired', '요구 기술자(명)', kind: FKind.number, initial: 5),
                          FSpec('creditGrade', '신용 등급', kind: FKind.select, options: {for (final g in ['AAA', 'AA+', 'A0', 'BBB0', 'BB0']) g: g}, initial: 'A0'),
                          const FSpec('disabled', '장애인 표준사업장', kind: FKind.check),
                        ], submit: '계산');
                        if (f == null || !context.mounted) return;
                        final r = await act(context, () => context.api.sal.simulate(_simOpp!, {
                              'noticeDate': f['noticeDate'], 'estPrice': f['estPrice'], 'bidRates': parseBidRates(f['bidRates']),
                              'engineersQualified': f['engineersQualified'], 'engineersRequired': f['engineersRequired'],
                              'creditGrade': f['creditGrade'], 'disabledStandardWorkplace': f['disabled'] == true,
                            }), ok: (r) => '계산 — 추천 투찰률 ${r['recommendedBidRate'] ?? '—'}');
                        if (r != null) setState(() => _sim = r);
                      },
                child: const Text('계산'),
              ),
            ]),
            if (sim != null) ...[
              const SizedBox(height: 8),
              if (sim['notice'] != null) Banner2('${sim['notice']}', tone: Tone.warn),
              Wrap(spacing: 8, runSpacing: 8, children: [
                Kpi('기준', '${sim['criteriaCode']}'),
                Kpi('통과 점수', fmtNum(sim['passScore'])),
                Kpi('하한율', fmtNum(sim['lowerLimitRate'], 4)),
                Kpi('수행능력 합계', fmtNum(asJson(sim['capability'])['total'])),
                Kpi('추천 투찰률', fmtNum(sim['recommendedBidRate'], 5)),
              ]),
              Section(
                title: '수행능력 항목',
                child: DataTableView<Json>(searchable: false, rows: asList(asJson(sim['capability'])['items']), columns: [
                  jc('항목', 'key', fmt: (v) => lbl(salCapabilityLabel, v)),
                  Col('입력값', (i) => '${i['raw']}'),
                  jc('비율', 'ratio', fmt: (v) => fmtNum(v, 3), numeric: true),
                  Col('점수 / 배점', (i) => i['score'], text: (i) => '${fmtNum(i['score'])} / ${fmtNum(i['max'])}'),
                ]),
              ),
              Section(
                title: '투찰률 시나리오',
                child: DataTableView<Json>(searchable: false, rows: asList(sim['scenarios']), columns: [
                  jc('투찰률', 'bidRate', fmt: (v) => fmtNum(v, 5), numeric: true),
                  jc('가격 점수', 'priceScore', fmt: fmtNum, numeric: true),
                  jc('총점', 'total', fmt: fmtNum, numeric: true),
                  Col('판정', (s) => s['pass'], cell: (s) => StatusBadge(s['belowLowerLimit'] == true ? '하한 미달' : (s['pass'] == true ? '통과' : '미달'), tone: s['pass'] == true ? Tone.ok : Tone.danger)),
                ]),
              ),
              Section(
                title: '실적증명서(performance_record)',
                child: DataTableView<Json>(searchable: false, rows: asList(asJson(sim['inputs'])['performanceRecords']), columns: [
                  jc('증명서', 'certNo'), jc('금액', 'amountKrw', fmt: fmtMoney, numeric: true), jc('지분', 'jointShare', fmt: (v) => fmtNum(v, 3), numeric: true),
                  jc('종료일', 'endDate'), jc('인정 금액', 'creditedKrw', fmt: fmtMoney, numeric: true),
                ]),
              ),
            ],
          ]);
        },
      );

  @override
  Widget build(BuildContext context) => PageScaffold(title: '영업 파이프라인 · 공고', children: [
        Tabs(
          initial: switch (widget.initialTab) { 'notices' => 1, 'sim' => 2, 'due' => 3, _ => 0 },
          tabs: {'파이프라인 보드': _board, '공고 수집': _notices, '적격심사 시뮬레이션': _simulation, '점검 도래 자동 등록': (c) => const DueAutoLeadPanel()},
        ),
      ]);
}
