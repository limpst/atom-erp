import 'package:material_ui/material_ui.dart';

import '../../l10n/l10n.dart';
import '../../widgets/common.dart';
import '../../widgets/data_table_view.dart';
import '../../widgets/line_chart.dart';
import '../../widgets/loader.dart';
import '../../widgets/pickers.dart';
import 'defect_trend_api.dart';
import 'defect_trend_logic.dart';

Tone assessmentTone(Object? a) => switch ('$a') {
      'PROGRESSING' => Tone.danger,
      'REPAIRED' => Tone.ok,
      'STABLE' => Tone.info,
      _ => Tone.none,
    };

/// 결함 진행 추적 — 시설물을 고르면 회차별로 이어진 균열(계보) 목록 · 진행 속도 · 진행성 판단
class DefectTrendPage extends StatefulWidget {
  const DefectTrendPage({super.key, this.initialBuilding});
  final String? initialBuilding;
  @override
  State<DefectTrendPage> createState() => _DefectTrendPageState();
}

class _DefectTrendPageState extends State<DefectTrendPage> {
  String? _building;

  @override
  void initState() {
    super.initState();
    _building = widget.initialBuilding;
  }

  DefectTrendApi get _api => DefectTrendApi(context.api.client);

  @override
  Widget build(BuildContext context) {
    final t = context.l10n;
    return PageScaffold(title: t.trendTitle, children: [
      Banner2(t.trendIntro),
      Loader<List<Json>>(
        load: () => _api.buildings(),
        builder: (context, list, _) => JsonDropdown(
          key: const ValueKey('trend-building'),
          items: list,
          value: _building,
          label: t.trendBuilding,
          width: 420,
          text: (b) => '${b['name'] ?? ''} ${b['dongName'] ?? ''} · ${b['roadAddress'] ?? ''}',
          onChanged: (v) => setState(() => _building = v),
        ),
      ),
      const SizedBox(height: 12),
      if (_building != null)
        Loader<List<Json>>(
          deps: [_building],
          load: () => _api.lineages(_building!),
          builder: (context, rows, _) => Section(
            title: t.trendLinkedCracks(rows.length),
            child: DataTableView<Json>(
              rows: rows,
              empty: t.trendListEmpty,
              onTap: (r) => context.go('/defect-trend/defects/${asJson(r['latest'])['defectId']}'),
              columns: [
                Col(t.trendColLatest, (r) => asJson(r['latest'])['code']),
                Col(t.trendColMember, (r) => asJson(r['latest'])['memberCode'] ?? asJson(r['latest'])['floorCode']),
                jc(t.trendColPoints, 'points', numeric: true),
                jc(t.trendColFirst, 'firstObservedOn', fmt: fmtDate),
                jc(t.trendColLast, 'lastObservedOn', fmt: fmtDate),
                Col(t.trendColLatestWidth, (r) => asJson(r['latest'])['widthMm'], text: (r) => fmtNum(asJson(r['latest'])['widthMm'], 2), numeric: true),
                Col(t.trendColWidthRate, (r) => asJson(r['rates'])['widthMmPerYear'], text: (r) => rateText(asJson(r['rates'])['widthMmPerYear']), numeric: true),
                Col(t.trendColLengthRate, (r) => asJson(r['rates'])['lengthMmPerYear'], text: (r) => rateText(asJson(r['rates'])['lengthMmPerYear']), numeric: true),
                Col(t.trendColAssessment, (r) => r['assessment'],
                    cell: (r) => StatusBadge(assessmentLabel['${r['assessment']}'] ?? '${r['assessment']}', tone: assessmentTone(r['assessment']))),
              ],
            ),
          ),
        ),
    ]);
  }
}

/// 결함 1건의 진행 그래프 · 회차별 표 · 이전 회차 연결 후보 확인
class DefectTrendDetailPage extends StatefulWidget {
  const DefectTrendDetailPage({super.key, required this.id});
  final String id;
  @override
  State<DefectTrendDetailPage> createState() => _DefectTrendDetailPageState();
}

class _DefectTrendDetailPageState extends State<DefectTrendDetailPage> {
  int _v = 0;
  void _bump() => setState(() => _v++);
  DefectTrendApi get _api => DefectTrendApi(context.api.client);

  Future<void> _confirm(BuildContext context, String next, Json c) async {
    final t = context.l10n;
    final f = await formDialog(context, t.trendLinkTitle, [
      FSpec('succession', t.trendSuccession, kind: FKind.select, options: linkSuccessionLabel,
          initial: linkSuccessionLabel.containsKey(c['suggestedSuccession']) ? c['suggestedSuccession'] : 'UNCHANGED'),
    ], submit: t.trendLinkSubmit, note: t.trendLinkNote('${c['code']}', '${c['observedOn']}', '${c['roundNo']}', fmtNum(c['widthMm'], 2),
        fmtNum(c['score'], 3), candidateLevelLabel['${c['level']}'] ?? '${c['level']}'));
    if (f == null || !context.mounted) return;
    await act(context, () => _api.link(next, '${c['defectId']}', '${f['succession']}', matchScore: c['score'] as num?),
        ok: (r) => r['replayed'] == true ? t.trendLinkReplayed : t.trendLinkSaved, then: _bump);
  }

  Future<void> _unlink(BuildContext context, Json p) async {
    final t = context.l10n;
    final f = await formDialog(context, t.trendUnlinkTitle('${p['code']}'), [
      FSpec('reason', t.trendReason5, kind: FKind.multiline, required: true),
    ], submit: t.trendUnlinkSubmit, note: t.trendUnlinkNote);
    if (f == null || !context.mounted) return;
    await act(context, () => _api.unlink('${p['defectId']}', '${f['reason']}'), ok: (_) => t.trendUnlinked, then: _bump);
  }

  Future<void> _clearCarry(BuildContext context, Json c) async {
    final t = context.l10n;
    final f = await formDialog(context, t.trendCarryClearTitle(successionText(c['status'])), [
      FSpec('reason', t.trendReason5, kind: FKind.multiline, required: true),
    ], submit: t.trendClear, note: t.trendCarryClearNote);
    if (f == null || !context.mounted) return;
    await act(context, () => _api.clearCarry('${c['roundId']}', '${c['prevDefectId']}', '${f['reason']}'),
        ok: (_) => t.trendCarryCleared, then: _bump);
  }

  @override
  Widget build(BuildContext context) => Loader<Json>(
        deps: [widget.id, _v],
        load: () => _api.timeline(widget.id),
        builder: (context, tl, _) {
          final t = context.l10n;
          final pts = asList(tl['points']);
          final sum = asJson(tl['summary']);
          final rates = asJson(sum['rates']);
          final s = seriesFrom(pts);
          final anchor = pts.firstWhere((p) => p['anchor'] == true, orElse: () => pts.isEmpty ? <String, dynamic>{} : pts.last);
          final canLink = context.hasRole(const ['PM', 'ENG']);
          return PageScaffold(title: t.trendDetailTitle('${anchor['code'] ?? short(widget.id)}'), actions: [
            if (anchor['roundId'] != null)
              TextButton.icon(
                  key: const ValueKey('trend-open-matching'),
                  onPressed: () => context.go('/fld/rounds/${anchor['roundId']}/matching'),
                  icon: const Icon(Icons.compare_arrows, size: 18),
                  label: Text(t.trendOpenMatching)),
            TextButton.icon(onPressed: () => context.go('/defect-trend'), icon: const Icon(Icons.list, size: 18), label: Text(t.trendBackToList)),
          ], children: [
            Wrap(spacing: 12, runSpacing: 8, children: [
              Kpi(t.trendColPoints, t.trendTimes(int.tryParse('${sum['points'] ?? pts.length}') ?? pts.length)),
              Kpi(t.trendPeriod, '${fmtDate(sum['firstObservedOn'])} ~ ${fmtDate(sum['lastObservedOn'])}'),
              Kpi(t.trendWidthProgress, rateText(rates['widthMmPerYear']), tone: assessmentTone(sum['assessment'])),
              Kpi(t.trendLengthProgress, rateText(rates['lengthMmPerYear'])),
              Kpi(t.trendAssessment, assessmentLabel['${sum['assessment']}'] ?? '${sum['assessment']}', tone: assessmentTone(sum['assessment'])),
            ]),
            const SizedBox(height: 8),
            Banner2(t.trendEvidenceDraft(evidenceSentence(tl)), tone: Tone.none),
            Section(
              title: t.trendChartTitle,
              child: pts.length < 2
                  ? Text(t.trendChartOne)
                  : Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
                      if (s.hasWidth)
                        LineChart(key: const ValueKey('trend-width'), xLabels: s.labels, yTitle: t.trendYWidth, height: 200,
                            series: [Series(t.trendSeriesWidth, s.widthMm, Theme.of(context).colorScheme.primary)]),
                      const SizedBox(height: 12),
                      if (s.hasLength)
                        LineChart(key: const ValueKey('trend-length'), xLabels: s.labels, yTitle: t.trendYLength, height: 160,
                            series: [Series(t.trendSeriesLength, s.lengthM, Colors.teal)]),
                    ]),
            ),
            Section(
              title: t.trendObsTitle,
              child: DataTableView<Json>(rows: pts, searchable: false, columns: [
                jc(t.trendColObserved, 'observedOn', fmt: fmtDate),
                jc(t.trendColRound, 'roundNo', numeric: true),
                jc(t.trendColDefect, 'code'),
                Col(t.trendColMember, (p) => p['memberCode'] ?? p['floorCode']),
                jc(t.trendColWidthMm, 'widthMm', fmt: (v) => fmtNum(v, 2), numeric: true),
                jc(t.trendColLengthM, 'lengthM', fmt: (v) => fmtNum(v, 2), numeric: true),
                Col(t.trendColSuccession, (p) => p['succession'], text: (p) => successionText(p['succession'])),
                Col(t.trendColSincePrevRate, (p) => asJson(p['sincePrevious'])['widthMmPerYear'],
                    text: (p) => rateText(asJson(p['sincePrevious'])['widthMmPerYear']), numeric: true),
              ], actions: (p) => [
                if ('${p['defectId']}' != widget.id) TextButton(onPressed: () => context.go('/defect-trend/defects/${p['defectId']}'), child: Text(t.trendView)),
                if (canLink && p['succession'] != null)
                  TextButton(key: ValueKey('trend-unlink-${p['defectId']}'), onPressed: () => _unlink(context, p), child: Text(t.trendUnlinkAction)),
              ]),
            ),
            if (asList(tl['carries']).isNotEmpty)
              Section(
                title: t.trendCarryTitle,
                child: DataTableView<Json>(rows: asList(tl['carries']), searchable: false, columns: [
                  Col(t.trendColPrevDefect,
                      (c) => pts.firstWhere((p) => p['defectId'] == c['prevDefectId'], orElse: () => <String, dynamic>{})['code'] ?? short('${c['prevDefectId']}')),
                  Col(t.trendColStatus, (c) => c['status'], text: (c) => carryStatusLabel['${c['status']}'] ?? successionText(c['status'])),
                  jc(t.trendColReason, 'reason'),
                  jc(t.trendColSetAt, 'setAt', fmt: fmtDateTime),
                ], actions: (c) => [
                  if (canLink)
                    TextButton(key: ValueKey('trend-carry-clear-${c['prevDefectId']}'), onPressed: () => _clearCarry(context, c), child: Text(t.trendClearAction)),
                ]),
              ),
            if (pts.isNotEmpty) _candidates(context, '${tl['rootDefectId'] ?? pts.first['defectId']}', canLink),
            if (asList(tl['events']).isNotEmpty)
              Section(
                title: t.trendEventsTitle,
                child: DataTableView<Json>(rows: asList(tl['events']), searchable: false, columns: [
                  jc('seq', 'seq', numeric: true),
                  jc(t.trendColKind, 'eventType'),
                  Col(t.trendColSuccession, (e) => e['succession'], text: (e) => successionText(e['succession'])),
                  jc(t.trendColScore, 'matchScore', fmt: (v) => fmtNum(v, 3), numeric: true),
                  jc(t.trendColReason, 'reason'),
                  jc(t.trendColAt, 'at', fmt: fmtDateTime),
                ]),
              ),
          ]);
        },
      );

  /// 계보의 가장 오래된 결함(root)에 대해 더 이전 회차 후보 — 연결하면 사슬이 과거로 늘어난다
  Widget _candidates(BuildContext context, String root, bool canLink) => Loader<Json>(
        deps: [root, _v],
        load: () => _api.candidates(root),
        builder: (context, c, _) {
          final t = context.l10n;
          final rows = asList(c['candidates']);
          final d = asJson(c['defect']);
          final th = asJson(c['thresholds']);
          return Section(
            title: t.trendCandTitle('${d['code'] ?? short(root)}', fmtDate(d['observedOn'])),
            child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
              Text(t.trendCandFormula('${th['strong']}', '${th['candidate']}', '${th['note'] ?? ''}'), style: Theme.of(context).textTheme.bodySmall),
              DataTableView<Json>(rows: rows, searchable: false, empty: t.trendCandEmpty, columns: [
                jc(t.trendColDefect, 'code'),
                jc(t.trendColObserved, 'observedOn', fmt: fmtDate),
                jc(t.trendColRound, 'roundNo', numeric: true),
                Col(t.trendColMember, (r) => r['memberCode'] ?? r['floorCode']),
                jc(t.trendColWidthMm, 'widthMm', fmt: (v) => fmtNum(v, 2), numeric: true),
                jc(t.trendColScore, 'score', fmt: (v) => fmtNum(v, 3), numeric: true),
                Col(t.trendColLevel, (r) => r['level'], text: (r) => candidateLevelLabel['${r['level']}'] ?? '${r['level']}'),
                Col(t.trendColSuggested, (r) => r['suggestedSuccession'], text: (r) => successionText(r['suggestedSuccession'])),
                Col(t.trendColWidthRate, (r) => asJson(r['rates'])['widthMmPerYear'], text: (r) => rateText(asJson(r['rates'])['widthMmPerYear']), numeric: true),
              ], actions: (r) => [
                if (r['current'] == true)
                  Padding(padding: const EdgeInsets.all(8), child: Text(t.trendLinkedMark))
                else if (canLink && c['currentPrevDefectId'] == null)
                  TextButton(key: ValueKey('trend-link-${r['defectId']}'), onPressed: () => _confirm(context, root, r), child: Text(t.trendLinkAction)),
              ]),
            ]),
          );
        },
      );
}
