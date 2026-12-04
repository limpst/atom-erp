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

/// 끝난 단계(진행 중 기회에서 뺀다) — erp-web TERMINAL
const salTerminalStages = ['WON', 'LOST', 'DROPPED', 'CONTRACTED'];

/// 화면 안 배너로 보여 주는 서버 거절(403 권한 · 409 전이 · 412 버전 · 422 규칙 · 428 If-Match 없음)
const salRefusalStatuses = [403, 409, 412, 422, 428];

/// 전이표로 미리 판단(끌어 놓기 테두리 색). 최종 판정은 서버(409 SAL-409-001).
bool salCanMove(Object? from, String to) => (salStageNext['$from'] ?? const <String>[]).contains(to);

/// 보드 KPI(erp-web Board): 진행 중 수 · 가중 예상 금액(Σ 금액 × 확률 / 100) · 수주 + 계약 수
({int open, num weighted, int won}) salBoardKpi(List<Json> opps) {
  final open = opps.where((o) => !salTerminalStages.contains('${o['stage']}')).toList();
  final weighted = open.fold<num>(0, (a, o) => a + ((o['expectedAmount'] as num?) ?? 0) * ((o['probability'] as num?) ?? 0) / 100);
  return (open: open.length, weighted: weighted, won: opps.where((o) => o['stage'] == 'WON' || o['stage'] == 'CONTRACTED').length);
}

/// 거절 배너 문구: 머리("[코드] 제목") · 본문(서버 detail — 상태별 풀이)
(String, String) salRefusalText(AppLocalizations t, ProblemError e) {
  final head = '[${e.code ?? 'HTTP ${e.status}'}] ${e.problem['title'] ?? ''}'.trim();
  final hint = switch (e.status) { 403 => t.salesAiRefused403, 412 => t.salesAiRefused412, 409 => t.salesAiRefused409, _ => null };
  return (head, [e.detail, ?hint].where((x) => x.isNotEmpty).join(' — '));
}

/// 마감까지 남은 날(올림). 마감이 없거나 읽을 수 없으면 null.
int? noticeDaysUntil(Object? closeAt, DateTime now) {
  final d = DateTime.tryParse('${closeAt ?? ''}');
  if (d == null) return null;
  return (d.difference(now).inSeconds / 86400).ceil();
}

/// 공고 화면 필터(erp-web filterNotices): 마감까지 N일 이내 · 추정가격 이상 · 정정 전 차수 · 취소 숨기기
List<Json> filterNotices(List<Json> rows, {int? closingWithin, num? minPrice, bool hideClosed = false, DateTime? now}) {
  final n = now ?? DateTime.now();
  return rows.where((x) {
    if (hideClosed && (x['status'] == 'SUPERSEDED' || x['status'] == 'CANCELLED')) return false;
    final d = noticeDaysUntil(x['closeAt'], n);
    if (closingWithin != null && (d == null || d < 0 || d > closingWithin)) return false;
    if (minPrice != null && ((x['estPrice'] as num?) ?? 0) < minPrice) return false;
    return true;
  }).toList();
}

/// 단계 이동(보드). BID_APPROVED 는 임원 승인 API, LOST · DROPPED 는 사유를 묻는다.
/// [onRefused] 가 있으면 403 · 409 · 412 · 422 · 428 거절을 SnackBar 대신 그 콜백으로 넘긴다(화면 안 배너).
Future<void> moveOpportunity(BuildContext context, Json o, String to, VoidCallback then, {void Function(ProblemError e)? onRefused}) async {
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
  final me = context.me;
  Future<Json> call() => to == 'BID_APPROVED'
      ? api.approveBid(o, note: note)
      : api.move(o, {'toStage': to, 'note': note, 'lostReason': lostReason, 'ownerId': o['ownerId'] ?? me});
  if (onRefused == null) {
    await act(context, call, ok: (r) => '${r['oppNo']} → ${lbl(salStageLabel, r['stage'])}', then: then);
    return;
  }
  try {
    final r = await call();
    if (context.mounted) ScaffoldMessenger.maybeOf(context)?.showSnackBar(SnackBar(content: Text('${r['oppNo']} → ${lbl(salStageLabel, r['stage'])}')));
    then();
  } on ProblemError catch (e) {
    if (!salRefusalStatuses.contains(e.status)) {
      if (context.mounted) await act(context, () => Future<Json>.error(e));
      return;
    }
    onRefused(e);
    if (e.status == 412) then(); // 다른 사용자가 먼저 바꿈 — 보드를 새로 읽는다
  } catch (e) {
    if (context.mounted) await act(context, () => Future<Json>.error(e));
  }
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
  // 보드 거절 배너(어느 카드 · 머리 · 본문)
  ({String oppId, String head, String detail})? _refused;
  Json? _dragging;
  // 공고 필터
  String _noticeStatus = '';
  int? _closingWithin;
  num? _minPrice;
  bool _hideClosed = false;
  void _bump() => setState(() => _v++);

  void _request(BuildContext context, Json o, String to) {
    final t = context.l10n;
    moveOpportunity(context, o, to, () {
      if (mounted) setState(() => _v++);
    }, onRefused: (e) {
      final (head, detail) = salRefusalText(t, e);
      if (mounted) setState(() => _refused = (oppId: '${o['id']}', head: head, detail: detail));
    });
  }

  Widget _oppCard(BuildContext context, Json o, {bool feedback = false}) {
    final t = context.l10n;
    final refused = _refused?.oppId == '${o['id']}';
    return Card(
      shape: refused ? RoundedRectangleBorder(borderRadius: BorderRadius.circular(8), side: BorderSide(color: Theme.of(context).colorScheme.error, width: 2)) : null,
      child: Padding(
        padding: const EdgeInsets.all(8),
        child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
          Text('${o['oppNo']}', style: Theme.of(context).textTheme.labelSmall),
          Text('${o['title']}', maxLines: 2, overflow: TextOverflow.ellipsis),
          Text(t.salBoardCardAmount(fmtMoney(o['expectedAmount']), '${o['probability'] ?? '—'}'), style: Theme.of(context).textTheme.bodySmall),
          if (o['criteriaChanged'] == true) StatusBadge(t.salBoardCriteriaChanged, tone: Tone.warn),
          if (o['lostReason'] != null) StatusBadge(lbl(salLostReasonLabel, o['lostReason']), tone: Tone.danger),
          if (o['autoLead'] == true)
            InkWell(onTap: feedback ? null : () => showDueEvidence(context, '${o['id']}'), child: const DueAutoLeadBadge()),
          if (!feedback)
            Wrap(spacing: 2, children: [
              // SAL-03: 입찰 품의(BID_APPROVED)는 EXEC 만, 수주 · 계약은 견적 수락 · 계약 서명으로만(보드에서 버튼 없음)
              for (final to in salStageNext['${o['stage']}'] ?? const <String>[])
                if (!salSystemOnlyStages.contains(to) || (to == 'BID_APPROVED' && context.hasRole(['EXEC'])))
                  TextButton(
                    key: ValueKey('move-${o['oppNo']}-$to'),
                    style: TextButton.styleFrom(visualDensity: VisualDensity.compact, padding: const EdgeInsets.symmetric(horizontal: 4)),
                    onPressed: () => _request(context, o, to),
                    child: Text(to == 'BID_APPROVED' ? t.salesAiBidApprove : '→ ${lbl(salStageLabel, to)}'),
                  ),
            ]),
        ]),
      ),
    );
  }

  Widget _board(BuildContext context) => Loader<List<Json>>(
        deps: [_v],
        load: () => context.api.sal.opportunities(),
        builder: (context, all, _) {
          final t = context.l10n;
          final opps = _autoOnly ? all.where((o) => o['autoLead'] == true).toList() : all;
          final kpi = salBoardKpi(all);
          final refused = _refused;
          final ok = Colors.green.shade600, no = Theme.of(context).colorScheme.error;
          return Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
            Wrap(spacing: 8, runSpacing: 8, children: [
              Kpi(t.salesAiKpiOpen, t.salesAiCount('${kpi.open}')),
              Kpi(t.salesAiKpiWeighted, fmtMoney(kpi.weighted.round())),
              Kpi(t.salesAiKpiWon, t.salesAiCount('${kpi.won}')),
            ]),
            const SizedBox(height: 6),
            Text(t.salesAiDragHint, style: Theme.of(context).textTheme.bodySmall),
            if (refused != null)
              Padding(
                padding: const EdgeInsets.only(top: 6),
                child: Banner2('${refused.head} ${refused.detail}', key: const ValueKey('board-refused'), tone: Tone.danger),
              ),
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
                  // 끌어 놓기: 카드를 길게 눌러 다른 열에 놓는다. 전이표 밖이어도 서버 판정을 그대로 보여 준다(화면 판단은 테두리 안내용)
                  DragTarget<Json>(
                    key: ValueKey('col-$s'),
                    onWillAcceptWithDetails: (d) => d.data['stage'] != s,
                    onAcceptWithDetails: (d) {
                      setState(() => _dragging = null);
                      _request(context, d.data, s);
                    },
                    builder: (context, cand, _) {
                      final drag = _dragging;
                      final border = drag == null || drag['stage'] == s ? null : Border.all(color: salCanMove(drag['stage'], s) ? ok : no, width: cand.isEmpty ? 1 : 3);
                      return Container(
                        width: 230,
                        margin: const EdgeInsets.only(right: 8),
                        padding: const EdgeInsets.all(8),
                        decoration: BoxDecoration(color: Theme.of(context).colorScheme.surfaceContainerHighest, borderRadius: BorderRadius.circular(8), border: border),
                        child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
                          Text('${lbl(salStageLabel, s)} (${opps.where((o) => o['stage'] == s).length})', style: const TextStyle(fontWeight: FontWeight.bold)),
                          const SizedBox(height: 6),
                          for (final o in opps.where((o) => o['stage'] == s))
                            LongPressDraggable<Json>(
                              key: ValueKey('opp-${o['oppNo']}'),
                              data: o,
                              onDragStarted: () => setState(() => _dragging = o),
                              onDragEnd: (_) => setState(() => _dragging = null),
                              feedback: Material(color: Colors.transparent, child: SizedBox(width: 214, child: _oppCard(context, o, feedback: true))),
                              childWhenDragging: Opacity(opacity: 0.4, child: _oppCard(context, o, feedback: true)),
                              child: _oppCard(context, o),
                            ),
                        ]),
                      );
                    },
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
          // 좁은 화면(360px)에서 넘치지 않게 폭을 정하고 글자는 줄임표
          SizedBox(
            width: 240,
            child: DropdownButton<String>(
              key: const ValueKey('notice-status'),
              isExpanded: true,
              value: _noticeStatus,
              items: [
                DropdownMenuItem(value: '', child: Text('${t.salStatus}: ${t.salesAiAll}', overflow: TextOverflow.ellipsis)),
                for (final k in salNoticeStatusLabel.keys)
                  DropdownMenuItem(value: k, child: Text('${t.salStatus}: ${salNoticeStatusLabel[k]}', overflow: TextOverflow.ellipsis)),
              ],
              onChanged: (v) => setState(() => _noticeStatus = v ?? ''),
            ),
          ),
          SizedBox(
            width: 150,
            child: TextField(
              key: const ValueKey('notice-within'),
              keyboardType: TextInputType.number,
              decoration: InputDecoration(isDense: true, labelText: t.salesAiClosingWithin),
              onChanged: (v) => setState(() => _closingWithin = int.tryParse(v.trim())),
            ),
          ),
          SizedBox(
            width: 170,
            child: TextField(
              key: const ValueKey('notice-min-price'),
              keyboardType: TextInputType.number,
              decoration: InputDecoration(isDense: true, labelText: t.salesAiMinPrice),
              onChanged: (v) => setState(() => _minPrice = num.tryParse(v.trim())),
            ),
          ),
          FilterChip(key: const ValueKey('notice-hide-closed'), label: Text(t.salesAiHideClosed), selected: _hideClosed, onSelected: (v) => setState(() => _hideClosed = v)),
          // erp-web: 지금 수집 = ADMIN · SYSADMIN
          if (context.hasRole(['ADMIN', 'SYSADMIN']))
            FilledButton(
              key: const ValueKey('collect-now'),
              onPressed: () => act(context, () => context.api.sal.collectNow(),
                  ok: (r) => r['success'] == true ? t.salCollectDone('${r['from']}', '${r['to']}', '${r['fetched']}', '${r['inserted']}') : t.salCollectFailed('${r['error']}'), then: _bump),
              child: Text(t.salCollectNow),
            ),
        ]),
        const SizedBox(height: 8),
        Loader<List<Json>>(
          deps: [_kw, _v, _noticeStatus],
          load: () => context.api.sal.notices(q: _kw, status: _noticeStatus.isEmpty ? null : _noticeStatus),
          builder: (context, all, _) {
            final rows = filterNotices(all, closingWithin: _closingWithin, minPrice: _minPrice, hideClosed: _hideClosed);
            return Section(
            title: t.salNoticesTitle,
            actions: [Text(t.salesAiNoticesShown('${rows.length}', '${all.length}'), key: const ValueKey('notices-shown'))],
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
              if (context.hasRole(['SALES']) && (n['status'] == 'NEW' || n['status'] == 'WATCHING'))
                TextButton(
                  onPressed: () => act(context, () => context.api.sal.createOpportunity({
                        'source': 'G2B', 'bidNoticeId': n['id'], 'serviceType': 'PRECISE_INSPECTION', 'title': n['title'],
                        'expectedAmount': n['estPrice'], 'ownerId': context.me,
                      }), ok: (o) => t.salOppCreatedLead('${o['oppNo']}'), then: _bump),
                  child: Text(t.salOppCreateButton),
                ),
            ]),
          );
          },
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
