import 'package:material_ui/material_ui.dart';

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
  Widget build(BuildContext context) => PageScaffold(title: '결함 진행 추적', children: [
        const Banner2('같은 균열을 점검 회차마다 이어(계보) 균열폭 · 길이 변화와 진행 속도(mm/년)를 봅니다. '
            '연결은 기술자가 확인한 것만 저장됩니다(자동 매칭은 후보 제안). 승계 상태 5종 · 매칭 임계값은 설계(05 FSD) 원문 값, '
            '점수 가중치 · 연 단위 진행 기준은 ⚠️ 확인 전 값입니다.'),
        Loader<List<Json>>(
          load: () => _api.buildings(),
          builder: (context, list, _) => JsonDropdown(
            key: const ValueKey('trend-building'),
            items: list,
            value: _building,
            label: '시설물',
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
              title: '이어진 균열 (${rows.length})',
              child: DataTableView<Json>(
                rows: rows,
                empty: '회차를 이어 둔 결함이 없습니다 — 결함 상세에서 이전 회차 후보를 확인해 연결하세요',
                onTap: (r) => context.go('/defect-trend/defects/${asJson(r['latest'])['defectId']}'),
                columns: [
                  Col('최신 결함', (r) => asJson(r['latest'])['code']),
                  Col('부재', (r) => asJson(r['latest'])['memberCode'] ?? asJson(r['latest'])['floorCode']),
                  jc('관측 수', 'points', numeric: true),
                  jc('처음', 'firstObservedOn', fmt: fmtDate),
                  jc('마지막', 'lastObservedOn', fmt: fmtDate),
                  Col('최신 폭(mm)', (r) => asJson(r['latest'])['widthMm'], text: (r) => fmtNum(asJson(r['latest'])['widthMm'], 2), numeric: true),
                  Col('폭 속도', (r) => asJson(r['rates'])['widthMmPerYear'], text: (r) => rateText(asJson(r['rates'])['widthMmPerYear']), numeric: true),
                  Col('길이 속도', (r) => asJson(r['rates'])['lengthMmPerYear'], text: (r) => rateText(asJson(r['rates'])['lengthMmPerYear']), numeric: true),
                  Col('판단', (r) => r['assessment'], cell: (r) => StatusBadge(assessmentLabel['${r['assessment']}'] ?? '${r['assessment']}', tone: assessmentTone(r['assessment']))),
                ],
              ),
            ),
          ),
      ]);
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
    final f = await formDialog(context, '이전 회차 결함과 연결', [
      FSpec('succession', '승계 상태', kind: FKind.select, options: linkSuccessionLabel,
          initial: linkSuccessionLabel.containsKey(c['suggestedSuccession']) ? c['suggestedSuccession'] : 'UNCHANGED'),
    ], submit: '연결 확인', note: '${c['code']} (${c['observedOn']} · ${c['roundNo']}회차 · 폭 ${fmtNum(c['widthMm'], 2)}mm) → 이 결함. '
        '점수 ${fmtNum(c['score'], 3)}(${candidateLevelLabel['${c['level']}'] ?? c['level']}). 연결은 이벤트로 쌓이고 덮어쓰지 않습니다.');
    if (f == null || !context.mounted) return;
    await act(context, () => _api.link(next, '${c['defectId']}', '${f['succession']}', matchScore: c['score'] as num?),
        ok: (r) => r['replayed'] == true ? '이미 같은 연결' : '연결 저장', then: _bump);
  }

  Future<void> _unlink(BuildContext context, Json p) async {
    final f = await formDialog(context, '이전 회차 연결 끊기 — ${p['code']}', [
      const FSpec('reason', '사유(5자 이상)', kind: FKind.multiline, required: true),
    ], submit: '연결 끊기', note: '끊어도 옛 연결 기록은 남습니다(해제 이벤트가 더해짐).');
    if (f == null || !context.mounted) return;
    await act(context, () => _api.unlink('${p['defectId']}', '${f['reason']}'), ok: (_) => '연결 끊음', then: _bump);
  }

  Future<void> _clearCarry(BuildContext context, Json c) async {
    final f = await formDialog(context, '확인 상태 지우기 — ${successionText(c['status'])}', [
      const FSpec('reason', '사유(5자 이상)', kind: FKind.multiline, required: true),
    ], submit: '지우기', note: '지워도 옛 지정 기록은 남습니다(해제 이벤트가 더해짐).');
    if (f == null || !context.mounted) return;
    await act(context, () => _api.clearCarry('${c['roundId']}', '${c['prevDefectId']}', '${f['reason']}'),
        ok: (_) => '확인 상태 지움', then: _bump);
  }

  @override
  Widget build(BuildContext context) => Loader<Json>(
        deps: [widget.id, _v],
        load: () => _api.timeline(widget.id),
        builder: (context, t, _) {
          final pts = asList(t['points']);
          final sum = asJson(t['summary']);
          final rates = asJson(sum['rates']);
          final s = seriesFrom(pts);
          final anchor = pts.firstWhere((p) => p['anchor'] == true, orElse: () => pts.isEmpty ? <String, dynamic>{} : pts.last);
          final canLink = context.hasRole(const ['PM', 'ENG']);
          return PageScaffold(title: '결함 진행 — ${anchor['code'] ?? short(widget.id)}', actions: [
            TextButton.icon(onPressed: () => context.go('/defect-trend'), icon: const Icon(Icons.list, size: 18), label: const Text('시설물 목록')),
          ], children: [
            Wrap(spacing: 12, runSpacing: 8, children: [
              Kpi('관측 수', '${sum['points'] ?? pts.length}회'),
              Kpi('기간', '${fmtDate(sum['firstObservedOn'])} ~ ${fmtDate(sum['lastObservedOn'])}'),
              Kpi('균열폭 진행', rateText(rates['widthMmPerYear']), tone: assessmentTone(sum['assessment'])),
              Kpi('길이 진행', rateText(rates['lengthMmPerYear'])),
              Kpi('진행성 판단', assessmentLabel['${sum['assessment']}'] ?? '${sum['assessment']}', tone: assessmentTone(sum['assessment'])),
            ]),
            const SizedBox(height: 8),
            Banner2('보고서 근거 초안: ${evidenceSentence(t)}', tone: Tone.none),
            Section(
              title: '회차별 진행 그래프',
              child: pts.length < 2
                  ? const Text('관측이 1회뿐입니다 — 아래 후보에서 이전 회차 결함을 연결하면 그래프가 그려집니다.')
                  : Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
                      if (s.hasWidth)
                        LineChart(key: const ValueKey('trend-width'), xLabels: s.labels, yTitle: '균열폭 (mm)', height: 200,
                            series: [Series('균열폭', s.widthMm, Theme.of(context).colorScheme.primary)]),
                      const SizedBox(height: 12),
                      if (s.hasLength)
                        LineChart(key: const ValueKey('trend-length'), xLabels: s.labels, yTitle: '길이 (m)', height: 160,
                            series: [Series('길이', s.lengthM, Colors.teal)]),
                    ]),
            ),
            Section(
              title: '회차별 관측',
              child: DataTableView<Json>(rows: pts, searchable: false, columns: [
                jc('관측일', 'observedOn', fmt: fmtDate),
                jc('회차', 'roundNo', numeric: true),
                jc('결함', 'code'),
                Col('부재', (p) => p['memberCode'] ?? p['floorCode']),
                jc('폭(mm)', 'widthMm', fmt: (v) => fmtNum(v, 2), numeric: true),
                jc('길이(m)', 'lengthM', fmt: (v) => fmtNum(v, 2), numeric: true),
                Col('승계', (p) => p['succession'], text: (p) => successionText(p['succession'])),
                Col('직전 대비 폭 속도', (p) => asJson(p['sincePrevious'])['widthMmPerYear'], text: (p) => rateText(asJson(p['sincePrevious'])['widthMmPerYear']), numeric: true),
              ], actions: (p) => [
                if ('${p['defectId']}' != widget.id) TextButton(onPressed: () => context.go('/defect-trend/defects/${p['defectId']}'), child: const Text('보기')),
                if (canLink && p['succession'] != null)
                  TextButton(key: ValueKey('trend-unlink-${p['defectId']}'), onPressed: () => _unlink(context, p), child: const Text('연결 끊기…')),
              ]),
            ),
            if (asList(t['carries']).isNotEmpty)
              Section(
                title: '다음 회차 확인 상태 (다음 결함 없음)',
                child: DataTableView<Json>(rows: asList(t['carries']), searchable: false, columns: [
                  Col('이전 결함', (c) => pts.firstWhere((p) => p['defectId'] == c['prevDefectId'], orElse: () => <String, dynamic>{})['code'] ?? short('${c['prevDefectId']}')),
                  Col('상태', (c) => c['status'], text: (c) => carryStatusLabel['${c['status']}'] ?? successionText(c['status'])),
                  jc('사유', 'reason'),
                  jc('지정 시각', 'setAt', fmt: fmtDateTime),
                ], actions: (c) => [
                  if (canLink)
                    TextButton(key: ValueKey('trend-carry-clear-${c['prevDefectId']}'), onPressed: () => _clearCarry(context, c), child: const Text('지우기…')),
                ]),
              ),
            if (pts.isNotEmpty) _candidates(context, '${t['rootDefectId'] ?? pts.first['defectId']}', canLink),
            if (asList(t['events']).isNotEmpty)
              Section(
                title: '연결 이력 (이벤트 — 지우지 않음)',
                child: DataTableView<Json>(rows: asList(t['events']), searchable: false, columns: [
                  jc('seq', 'seq', numeric: true),
                  jc('종류', 'eventType'),
                  Col('승계', (e) => e['succession'], text: (e) => successionText(e['succession'])),
                  jc('점수', 'matchScore', fmt: (v) => fmtNum(v, 3), numeric: true),
                  jc('사유', 'reason'),
                  jc('시각', 'at', fmt: fmtDateTime),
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
          final rows = asList(c['candidates']);
          final d = asJson(c['defect']);
          return Section(
            title: '이전 회차 연결 후보 — ${d['code'] ?? short(root)} (${fmtDate(d['observedOn'])}) 기준',
            child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
              Text('점수 = 위치(같은 부재 · 층) 0.5 + 도면 좌표 0.3 + 크기 0.2(⚠️ 설계 4항과 다름). 강 ≥ ${asJson(c['thresholds'])['strong']}, '
                  '후보 ≥ ${asJson(c['thresholds'])['candidate']} — ${asJson(c['thresholds'])['note'] ?? ''}',
                  style: Theme.of(context).textTheme.bodySmall),
              DataTableView<Json>(rows: rows, searchable: false, empty: '이전 회차에 같은 유형 후보가 없습니다', columns: [
                jc('결함', 'code'),
                jc('관측일', 'observedOn', fmt: fmtDate),
                jc('회차', 'roundNo', numeric: true),
                Col('부재', (r) => r['memberCode'] ?? r['floorCode']),
                jc('폭(mm)', 'widthMm', fmt: (v) => fmtNum(v, 2), numeric: true),
                jc('점수', 'score', fmt: (v) => fmtNum(v, 3), numeric: true),
                Col('등급', (r) => r['level'], text: (r) => candidateLevelLabel['${r['level']}'] ?? '${r['level']}'),
                Col('추천 승계', (r) => r['suggestedSuccession'], text: (r) => successionText(r['suggestedSuccession'])),
                Col('폭 속도', (r) => asJson(r['rates'])['widthMmPerYear'], text: (r) => rateText(asJson(r['rates'])['widthMmPerYear']), numeric: true),
              ], actions: (r) => [
                if (r['current'] == true)
                  const Padding(padding: EdgeInsets.all(8), child: Text('연결됨'))
                else if (canLink && c['currentPrevDefectId'] == null)
                  TextButton(key: ValueKey('trend-link-${r['defectId']}'), onPressed: () => _confirm(context, root, r), child: const Text('연결 확인…')),
              ]),
            ]),
          );
        },
      );
}
