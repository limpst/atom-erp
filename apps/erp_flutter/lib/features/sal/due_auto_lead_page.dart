import 'package:material_ui/material_ui.dart';

import '../../api/http_client.dart';
import '../../api/labels.dart';
import '../../widgets/common.dart';
import '../../widgets/data_table_view.dart';
import '../../widgets/loader.dart';

/// 점검 주기 기반 자동 영업(서버 V0062, /api/v1/sal/due-auto-lead) — 설정 · 미리보기 · 지금 실행 · 실행 기록 · 자동 등록 기회 · 근거.
/// 서버 API 묶음(module_apis.dart)은 공유 파일이라 이 화면 전용 client 를 여기에 둔다.
class DueLeadApi {
  DueLeadApi(this.c);
  final ApiClient c;
  Future<Json> settings() => c.obj('/sal/due-auto-lead/settings');
  Future<Json> updateSettings(Json s, Json body) async =>
      asJson(await c.put('/sal/due-auto-lead/settings', body, ifMatch: vTag(s['version'])));
  Future<Json> preview() async => asJson(await c.post('/sal/due-auto-lead:preview', {}));
  Future<Json> runNow() async => asJson(await c.post('/sal/due-auto-lead:run', {}));
  Future<List<Json>> runs({int limit = 20}) => c.list('/sal/due-auto-lead/runs', {'limit': limit});
  Future<Json> evidence(String oppId) => c.obj('/sal/opportunities/$oppId/due-evidence');
  Future<List<Json>> autoLeads() => c.list('/sal/opportunities', {'page': 0, 'size': 200, 'autoLead': true});
}

extension DueLeadApiCtx on BuildContext {
  DueLeadApi get dueLeadApi => DueLeadApi(api.client);
}

/// 판정 코드 → 한국어(서버 DueLeadPolicy.Decision)
const dueLeadDecisionLabel = <String, String>{
  'CREATE': '등록',
  'ENRICH': '근거 보강',
  'SKIP_TYPE': '대상 종류 아님',
  'SKIP_DUPLICATE': '이미 등록됨',
  'SKIP_CONTRACTED': '수주 진행 중',
  'SKIP_OPEN': '진행 중 기회 있음',
};

Tone dueLeadDecisionTone(Object? d) => switch ('$d') {
      'CREATE' => Tone.ok,
      'ENRICH' => Tone.info,
      'SKIP_CONTRACTED' || 'SKIP_OPEN' => Tone.warn,
      _ => Tone.none,
    };

const dueLeadRelationLabel = <String, String>{'REPEAT': '재영업(자사 실적 있음)', 'NEW': '신규'};

/// 보드 카드 · 표에 붙이는 출처 표시
class DueAutoLeadBadge extends StatelessWidget {
  const DueAutoLeadBadge({super.key});
  @override
  Widget build(BuildContext context) => const StatusBadge('점검 도래 자동 등록', tone: Tone.info);
}

/// 근거 보기 대화상자(마지막 점검일 · 등급 · 주기 · 도래일 · 자사 실적)
Future<void> showDueEvidence(BuildContext context, String oppId) async {
  final ev = await act(context, () => context.dueLeadApi.evidence(oppId), ok: (_) => '근거를 불러왔습니다');
  if (ev == null || !context.mounted) return;
  await showDialog<void>(
    context: context,
    builder: (c) => AlertDialog(
      title: const Text('점검 도래 자동 등록 근거'),
      content: SizedBox(width: 560, child: SingleChildScrollView(child: DueEvidenceView(ev))),
      actions: [TextButton(onPressed: () => Navigator.pop(c), child: const Text('닫기'))],
    ),
  );
}

class DueEvidenceView extends StatelessWidget {
  const DueEvidenceView(this.ev, {super.key});
  final Json ev;
  @override
  Widget build(BuildContext context) {
    final cycle = ev['cycleMonths'] == null ? '—' : '${ev['cycleMonths']}개월';
    final rule = [ev['lawCode'], ev['facilityClass'], ev['ruleCode']].where((x) => x != null).join(' ');
    return Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
      Banner2('${ev['reason']}'),
      const SizedBox(height: 8),
      KvList({
        '점검 종류': lbl(facInspectionTypeLabel, ev['inspectionType']),
        '도래일': fmtDate(ev['dueDate']),
        '등록 때 남은 날': ev['daysLeftAtRegistration'] == null ? '—' : '${ev['daysLeftAtRegistration']}일',
        '마지막 점검일': fmtDate(ev['lastInspectedOn']),
        '마지막 점검 종류': ev['lastInspectionType'] == null ? '—' : lbl(facInspectionTypeLabel, ev['lastInspectionType']),
        '주기 기준일': fmtDate(ev['baseDate']),
        '기준일 출처': ev['dueBasis'] == 'APPROVAL_DATE' ? '사용승인일(최초 점검)' : (ev['basisFrom'] == null ? '—' : lbl(facInspectionTypeLabel, ev['basisFrom'])),
        '안전등급': '${ev['grade'] ?? '미정'} (${fmtDate(ev['gradePerformedOn'])})',
        '주기': rule.isEmpty ? cycle : '$cycle · $rule',
        '법령 근거': ev['legalReference'],
        '자사 수행 실적': '${ev['atomPerformedCount'] ?? 0}건 (마지막 ${fmtDate(ev['lastAtomPerformedOn'])})',
        '과거 계약': '${ev['pastContracts'] ?? 0}건',
        '구분': lbl(dueLeadRelationLabel, ev['relation']),
        '미리보기 기간': '${ev['lookaheadMonths']}개월',
        '등록 방식': ev['origin'] == 'ENRICHED' ? '기존 D-180 리드에 근거 보강' : '자동 등록',
        '멱등 키': ev['idempotencyKey'],
      }),
    ]);
  }
}

/// 영업 파이프라인의 "점검 도래 자동 등록" 탭 · /sal/due-leads 화면 본문
class DueAutoLeadPanel extends StatefulWidget {
  const DueAutoLeadPanel({super.key});
  @override
  State<DueAutoLeadPanel> createState() => _DueAutoLeadPanelState();
}

class _DueAutoLeadPanelState extends State<DueAutoLeadPanel> {
  int _v = 0;
  Json? _preview;
  String? _stage;
  void _bump() => setState(() => _v++);

  Future<void> _editSettings(Json s) async {
    final types = asList(s['availableInspectionTypes']).isEmpty
        ? const ['REGULAR', 'DETAILED', 'PRECISION_DIAG', 'BMA_CHECK']
        : (s['availableInspectionTypes'] as List).map((e) => '$e').toList();
    final on = (s['inspectionTypes'] as List? ?? const []).map((e) => '$e').toSet();
    final f = await formDialog(context, '점검 도래 자동 등록 설정', [
      FSpec('enabled', '자동 등록 켜기', kind: FKind.check, initial: s['enabled'] == true),
      FSpec('months', '미리보기 기간(개월)', kind: FKind.select, options: {for (final m in [1, 2, 3, 6, 9, 12, 18, 24]) '$m': '$m개월'}, initial: '${s['lookaheadMonths']}'),
      for (final t in types) FSpec('type_$t', '대상: ${lbl(facInspectionTypeLabel, t)}', kind: FKind.check, initial: on.contains(t)),
    ], submit: '저장', note: '매일 02:30 (KST) 실행. 도래일이 오늘부터 기간 안인 시설물을 리드로 등록합니다.');
    if (f == null || !mounted) return;
    final picked = [for (final t in types) if (f['type_$t'] == true) t];
    await act(context, () => context.dueLeadApi.updateSettings(s, {
          'enabled': f['enabled'] == true,
          'lookaheadMonths': int.tryParse('${f['months']}'),
          'inspectionTypes': picked,
        }), ok: (r) => '설정 저장 — ${r['enabled'] == true ? '켜짐' : '꺼짐'} · ${r['lookaheadMonths']}개월', then: _bump);
  }

  Widget _settings(BuildContext context) => Loader<Json>(
        deps: [_v],
        load: () => context.dueLeadApi.settings(),
        builder: (context, s, _) => Section(
          title: '설정',
          actions: [
            if (context.hasRole(['EXEC', 'SYSADMIN']))
              OutlinedButton(key: const ValueKey('due-lead-settings'), onPressed: () => _editSettings(s), child: const Text('설정 변경')),
          ],
          child: Wrap(spacing: 8, runSpacing: 8, children: [
            Kpi('자동 등록', s['enabled'] == true ? '켜짐' : '꺼짐', tone: s['enabled'] == true ? Tone.ok : Tone.warn),
            Kpi('미리보기 기간', '${s['lookaheadMonths']}개월'),
            Kpi('대상 점검', (s['inspectionTypes'] as List? ?? const []).map((t) => lbl(facInspectionTypeLabel, t)).join(' · ')),
          ]),
        ),
      );

  Widget _actions(BuildContext context) => Wrap(spacing: 8, runSpacing: 8, children: [
        OutlinedButton(
          key: const ValueKey('due-lead-preview'),
          onPressed: () async {
            final r = await act(context, () => context.dueLeadApi.preview(), ok: (r) => '미리보기 — 후보 ${r['candidates']}건 · 등록 예정 ${r['created']}건');
            if (r != null) setState(() => _preview = r);
          },
          child: const Text('미리보기'),
        ),
        if (context.hasRole(['SALES', 'EXEC', 'SYSADMIN']))
          FilledButton(
            key: const ValueKey('due-lead-run'),
            onPressed: () async {
              final r = await act(context, () => context.dueLeadApi.runNow(),
                  ok: (r) => '실행 — 등록 ${r['created']} · 보강 ${r['enriched']} · 진행 중 ${r['skippedOpen']} · 수주 ${r['skippedContracted']} · 중복 ${r['skippedDuplicate']}');
              if (r != null) {
                setState(() {
                  _preview = r;
                  _v++;
                });
              }
            },
            child: const Text('지금 실행'),
          ),
      ]);

  Widget _items(Json r) => Section(
        title: '${r['dryRun'] == true ? '미리보기' : '실행 결과'} — ${fmtDate(r['windowFrom'])} ~ ${fmtDate(r['windowTo'])} (${r['lookaheadMonths']}개월)',
        child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
          if (r['enabled'] != true) const Banner2('자동 등록이 꺼져 있습니다. 미리보기만 할 수 있습니다.', tone: Tone.warn),
          Wrap(spacing: 8, runSpacing: 8, children: [
            Kpi('후보', '${r['candidates']}'),
            Kpi('등록', '${r['created']}', tone: Tone.ok),
            Kpi('근거 보강', '${r['enriched']}'),
            Kpi('진행 중 기회', '${r['skippedOpen']}'),
            Kpi('수주 진행 중', '${r['skippedContracted']}'),
            Kpi('이미 등록', '${r['skippedDuplicate']}'),
          ]),
          const SizedBox(height: 8),
          DataTableView<Json>(rows: asList(r['items']), columns: [
            Col('판정', (i) => i['decision'], cell: (i) => StatusBadge(lbl(dueLeadDecisionLabel, i['decision']), tone: dueLeadDecisionTone(i['decision'])), text: (i) => lbl(dueLeadDecisionLabel, i['decision'])),
            jc('시설물', 'buildingName'),
            jc('점검', 'inspectionType', fmt: (v) => lbl(facInspectionTypeLabel, v)),
            jc('도래일', 'dueDate', fmt: fmtDate),
            jc('남은 날', 'daysLeft', numeric: true),
            jc('등급', 'grade'),
            jc('구분', 'relation', fmt: (v) => lbl(dueLeadRelationLabel, v)),
            jc('기회', 'oppNo'),
            jc('사유 · 근거', 'reason'),
          ]),
        ]),
      );

  Widget _leads(BuildContext context) => Loader<List<Json>>(
        deps: [_v],
        load: () => context.dueLeadApi.autoLeads(),
        builder: (context, rows, _) {
          final stages = {for (final o in rows) '${o['stage']}'};
          final shown = _stage == null ? rows : rows.where((o) => o['stage'] == _stage).toList();
          return Section(
            title: '자동 등록된 영업기회 (${rows.length})',
            actions: [
              DropdownButton<String?>(
                key: const ValueKey('due-lead-stage'),
                value: stages.contains(_stage) ? _stage : null,
                hint: const Text('단계 전체'),
                items: [
                  const DropdownMenuItem<String?>(value: null, child: Text('단계 전체')),
                  for (final s in stages) DropdownMenuItem<String?>(value: s, child: Text(lbl(salStageLabel, s))),
                ],
                onChanged: (v) => setState(() => _stage = v),
              ),
            ],
            child: DataTableView<Json>(rows: shown, empty: '자동 등록된 영업기회가 없습니다', columns: [
              jc('번호', 'oppNo'),
              jc('제목', 'title'),
              jc('점검', 'dueInspectionType', fmt: (v) => lbl(facInspectionTypeLabel, v)),
              jc('도래일', 'dueDate', fmt: fmtDate),
              Col('단계', (o) => o['stage'], text: (o) => lbl(salStageLabel, o['stage'])),
              Col('고객사', (o) => o['clientId'], text: (o) => o['clientId'] == null ? '미연결' : short(o['clientId'])),
            ], actions: (o) => [
              TextButton(onPressed: () => showDueEvidence(context, '${o['id']}'), child: const Text('근거')),
            ]),
          );
        },
      );

  Widget _runs(BuildContext context) => Loader<List<Json>>(
        deps: [_v],
        load: () => context.dueLeadApi.runs(),
        builder: (context, rows, _) => Section(
          title: '실행 기록',
          child: DataTableView<Json>(searchable: false, rows: rows, empty: '실행 기록이 없습니다', columns: [
            jc('시작', 'startedAt', fmt: fmtDateTime),
            jc('방식', 'trigger', fmt: (v) => v == 'SCHEDULE' ? '정기' : '수동'),
            Col('켜짐', (r) => r['enabled'], text: (r) => r['enabled'] == true ? '켜짐' : '꺼짐'),
            Col('구간', (r) => r['windowFrom'], text: (r) => '${fmtDate(r['windowFrom'])} ~ ${fmtDate(r['windowTo'])}'),
            jc('후보', 'candidates', numeric: true),
            jc('등록', 'created', numeric: true),
            jc('보강', 'enriched', numeric: true),
            jc('진행 중', 'skippedOpen', numeric: true),
            jc('수주', 'skippedContracted', numeric: true),
            jc('중복', 'skippedDuplicate', numeric: true),
          ]),
        ),
      );

  @override
  Widget build(BuildContext context) {
    final p = _preview;
    return Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
      _settings(context),
      _actions(context),
      const SizedBox(height: 8),
      if (p != null) _items(p),
      _leads(context),
      _runs(context),
    ]);
  }
}

/// /sal/due-leads — 단독 화면(nav)
class DueAutoLeadPage extends StatelessWidget {
  const DueAutoLeadPage({super.key});
  @override
  Widget build(BuildContext context) => const PageScaffold(title: '점검 도래 자동 영업', children: [DueAutoLeadPanel()]);
}
