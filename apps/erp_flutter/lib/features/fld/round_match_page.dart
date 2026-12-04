import 'package:material_ui/material_ui.dart';

import '../../l10n/l10n.dart';
import '../../widgets/common.dart';
import '../../widgets/data_table_view.dart';
import '../../widgets/loader.dart';
import '../defect_trend/defect_trend_api.dart';
import '../defect_trend/defect_trend_logic.dart';

/// 연결 · 승계 상태 지정 권한(fld:lineage:link, V0061 · V0077)이 있는 역할
const kLineageLinkRoles = ['PM', 'ENG'];

/// 회차 매칭 — 이번 회차 결함 ↔ 직전 회차 결함 1:1 제안(Hungarian, TC-FLD-010) 확인 · 연결,
/// 짝이 없는 이전 결함마다 승계 상태 지정(보수 REPAIRED · 미발견 DISAPPEARED · 접근 불가 INACCESSIBLE) · 정정 · 지우기.
/// "오래된 미해결" 절: 직전보다 오래된 회차에서 접근 불가로 남은 결함(서버 staleOpen, 사용자 결정 2026-12-04)도 같은 버튼으로 다시 지정한다.
/// 회차 마지막 구역 잠금은 지정이 모두 끝나야 된다(BR-FLD-005 · TC-FLD-011, 서버 FLD-422-005).
/// [prevRoundId] 가 없으면 서버가 알려 준 직전 회차(previousRoundId)로 다시 읽는다.
class RoundMatchPage extends StatefulWidget {
  const RoundMatchPage({super.key, required this.roundId, this.prevRoundId});
  final String roundId;
  final String? prevRoundId;
  @override
  State<RoundMatchPage> createState() => _RoundMatchPageState();
}

class _RoundMatchPageState extends State<RoundMatchPage> {
  int _v = 0;
  void _bump() => setState(() => _v++);
  DefectTrendApi get _api => DefectTrendApi(context.api.client);

  Future<Json> _load() async {
    final api = _api;
    var prev = widget.prevRoundId;
    if (prev == null || prev.isEmpty) {
      final first = await api.matches(widget.roundId);
      prev = first['previousRoundId'] as String?;
      if (prev == null) return first;
    }
    return api.matches(widget.roundId, prevRoundId: prev);
  }

  String _code(Json p) => '${p['code'] ?? short('${p['defectId']}')}';

  Future<void> _link(BuildContext context, Json m) async {
    final t = context.l10n;
    final prev = asJson(m['prev']), next = asJson(m['next']);
    final f = await formDialog(context, t.trendLinkTitle, [
      FSpec('succession', t.trendSuccession, kind: FKind.select, options: linkSuccessionLabel,
          initial: linkSuccessionLabel.containsKey(m['suggestedSuccession']) ? m['suggestedSuccession'] : 'UNCHANGED'),
    ], submit: t.trendLinkSubmit, note: t.fldMatchLinkNote(_code(prev), _code(next), fmtNum(m['score'], 3), candidateLevelLabel['${m['level']}'] ?? '${m['level']}'));
    if (f == null || !context.mounted) return;
    await act(context, () => _api.link('${next['defectId']}', '${prev['defectId']}', '${f['succession']}', matchScore: m['score'] as num?),
        ok: (r) => r['replayed'] == true ? t.trendLinkReplayed : t.trendLinkSaved, then: _bump);
  }

  /// 사유 검사(접근 불가는 5자 이상) — 모자라면 알리고 false
  bool _reasonOk(BuildContext context, String status, String reason) {
    if (status != 'INACCESSIBLE' || reason.trim().length >= 5) return true;
    final scheme = Theme.of(context).colorScheme;
    // 입력 오류는 바로 보이게: 앞서 쌓인 알림(연결 저장 등)을 비우고 띄운다
    ScaffoldMessenger.maybeOf(context)
      ?..clearSnackBars()
      ..showSnackBar(SnackBar(
        backgroundColor: scheme.error, content: Text(context.l10n.fldMatchReasonShort, style: TextStyle(color: scheme.onError))));
    return false;
  }

  Future<void> _carry(BuildContext context, Json p, String status) async {
    final t = context.l10n;
    String? reason;
    if (status == 'INACCESSIBLE') {
      final f = await formDialog(context, t.fldMatchInaccessibleTitle(_code(p)), [
        FSpec('reason', t.trendReason5, kind: FKind.multiline, required: true),
      ], submit: t.fldMatchBtnInaccessibleSubmit, note: t.fldMatchInaccessibleNote);
      if (f == null || !context.mounted) return;
      reason = '${f['reason'] ?? ''}'.trim();
      if (!_reasonOk(context, status, reason)) return;
    }
    await act(context, () => _api.carry(widget.roundId, '${p['defectId']}', status, reason: reason),
        ok: (r) => r['replayed'] == true ? t.fldMatchCarryReplayed : t.fldMatchCarrySaved(_code(p), carryStatusLabel[status] ?? status), then: _bump);
  }

  Future<void> _edit(BuildContext context, Json p) async {
    final t = context.l10n;
    final f = await formDialog(context, t.fldMatchEditTitle(_code(p)), [
      FSpec('status', t.trendSuccession, kind: FKind.select, options: carryStatusLabel, initial: '${p['carryStatus']}'),
      FSpec('reason', t.fldMatchReasonOptional, kind: FKind.multiline, initial: p['carryReason'] as String?),
    ], submit: t.fldMatchEditSubmit, note: t.fldMatchEditNote);
    if (f == null || !context.mounted) return;
    final status = '${f['status']}';
    final reason = '${f['reason'] ?? ''}'.trim();
    if (!_reasonOk(context, status, reason)) return;
    await act(context, () => _api.carry(widget.roundId, '${p['defectId']}', status, reason: reason.isEmpty ? null : reason),
        ok: (r) => r['replayed'] == true ? t.fldMatchCarryReplayed : t.fldMatchCarrySaved(_code(p), carryStatusLabel[status] ?? status), then: _bump);
  }

  Future<void> _clear(BuildContext context, Json p) async {
    final t = context.l10n;
    final f = await formDialog(context, t.fldMatchClearTitle(_code(p)), [
      FSpec('reason', t.trendReason5, kind: FKind.multiline, required: true),
    ], submit: t.trendClear, note: t.trendCarryClearNote);
    if (f == null || !context.mounted) return;
    final reason = '${f['reason'] ?? ''}'.trim();
    if (!_reasonOk(context, 'INACCESSIBLE', reason)) return; // 지우기 사유도 5자 이상(서버 규칙)
    await act(context, () => _api.clearCarry(widget.roundId, '${p['defectId']}', reason), ok: (_) => t.trendCarryCleared, then: _bump);
  }

  /// 승계 상태 버튼(지정 대기면 보수 · 미발견 · 접근 불가, 지정됐으면 정정 · 지우기). [keyPrefix] 로 두 절의 위젯 키를 나눈다
  List<Widget> _carryActions(BuildContext context, Json p, bool canLink, String keyPrefix) {
    final t = context.l10n;
    if (!canLink) return const [];
    if (p['carryStatus'] != null) {
      return [
        TextButton(key: ValueKey('$keyPrefix-edit-${p['defectId']}'), onPressed: () => _edit(context, p), child: Text(t.fldMatchBtnEdit)),
        TextButton(key: ValueKey('$keyPrefix-clear-${p['defectId']}'), onPressed: () => _clear(context, p), child: Text(t.trendClearAction)),
      ];
    }
    return [
      Tooltip(
          message: t.fldMatchTipRepaired,
          child: TextButton(
              key: ValueKey('$keyPrefix-REPAIRED-${p['defectId']}'), onPressed: () => _carry(context, p, 'REPAIRED'), child: Text(t.fldMatchBtnRepaired))),
      Tooltip(
          message: t.fldMatchTipDisappeared,
          child: TextButton(
              key: ValueKey('$keyPrefix-DISAPPEARED-${p['defectId']}'),
              onPressed: () => _carry(context, p, 'DISAPPEARED'),
              child: Text(t.fldMatchBtnDisappeared))),
      Tooltip(
          message: t.fldMatchTipInaccessible,
          child: TextButton(
              key: ValueKey('$keyPrefix-INACCESSIBLE-${p['defectId']}'),
              onPressed: () => _carry(context, p, 'INACCESSIBLE'),
              child: Text(t.fldMatchBtnInaccessible))),
    ];
  }

  Widget _statusCell(BuildContext context, Json p) {
    final t = context.l10n;
    return p['carryStatus'] == null
        ? StatusBadge(t.fldMatchPending, tone: Tone.warn)
        : StatusBadge(carryStatusLabel['${p['carryStatus']}'] ?? successionText(p['carryStatus']), tone: Tone.ok);
  }

  @override
  Widget build(BuildContext context) => Loader<Json>(
        deps: [widget.roundId, widget.prevRoundId, _v],
        load: _load,
        builder: (context, m, _) {
          final t = context.l10n;
          final canLink = context.hasRole(kLineageLinkRoles);
          final proposals = asList(m['proposals']);
          final unfound = asList(m['unmatchedPrev']);
          final fresh = asList(m['unmatchedNext']);
          final linked = asList(m['alreadyLinked']);
          final stale = asList(m['staleOpen']);
          final stalePending = (m['stalePending'] as num?)?.toInt() ?? stale.where((p) => p['carryStatus'] == null).length;
          final prevId = (m['prevRoundId'] ?? m['previousRoundId']) as String?;
          final lockPending = (m['lockPending'] as num?)?.toInt() ?? (m['carryPending'] as num?)?.toInt() ?? 0;
          final prevPoint = [...proposals.map((p) => asJson(p['prev'])), ...unfound].where((p) => p['roundId'] == prevId).firstOrNull;
          final prevLabel = prevId == null
              ? '—'
              : prevPoint == null
                  ? short(prevId)
                  : t.fldMatchRoundLabel('${prevPoint['roundNo']}', fmtDate(prevPoint['observedOn']));
          return PageScaffold(title: t.fldMatchTitle, actions: [
            TextButton.icon(onPressed: () => context.go('/fld'), icon: const Icon(Icons.arrow_back, size: 18), label: Text(t.fldMatchBack)),
          ], children: [
            Banner2(t.fldMatchIntro),
            if (m['previousRoundId'] == null && widget.prevRoundId == null) Banner2(t.fldMatchNoPrevious, tone: Tone.ok),
            if (!canLink) Banner2(t.fldMatchReadOnly, tone: Tone.warn),
            Wrap(spacing: 12, runSpacing: 8, children: [
              Kpi(t.fldMatchKpiPrevRound, prevLabel),
              Kpi(t.fldMatchKpiProposals, '${proposals.length}'),
              Kpi(t.fldMatchKpiNew, '${fresh.length}'),
              Kpi(t.fldMatchKpiUnfound, '${unfound.length}'),
              Kpi(t.fldMatchKpiLockPending, '$lockPending', tone: lockPending > 0 ? Tone.warn : Tone.ok),
              if (stale.isNotEmpty) Kpi(t.fldMatchKpiStale, '$stalePending', tone: stalePending > 0 ? Tone.warn : Tone.ok),
            ]),
            Section(
              title: t.fldMatchProposalsTitle(proposals.length),
              child: DataTableView<Json>(rows: proposals, searchable: false, empty: t.fldMatchProposalsEmpty, columns: [
                Col(t.fldMatchColNext, (r) => _code(asJson(r['next']))),
                Col(t.fldMatchColPrev, (r) => _code(asJson(r['prev']))),
                Col(t.trendColMember, (r) => asJson(r['next'])['memberCode'] ?? asJson(r['next'])['floorCode']),
                Col(t.fldMatchColWidthChange, (r) => asJson(r['next'])['widthMm'],
                    text: (r) => '${fmtNum(asJson(r['prev'])['widthMm'], 2)} → ${fmtNum(asJson(r['next'])['widthMm'], 2)}'),
                jc(t.trendColScore, 'score', fmt: (v) => fmtNum(v, 3), numeric: true),
                Col(t.trendColLevel, (r) => r['level'], text: (r) => candidateLevelLabel['${r['level']}'] ?? '${r['level']}'),
                Col(t.trendColSuggested, (r) => r['suggestedSuccession'], text: (r) => successionText(r['suggestedSuccession'])),
              ], actions: (r) => [
                if (canLink)
                  TextButton(
                      key: ValueKey('match-link-${asJson(r['next'])['defectId']}'), onPressed: () => _link(context, r), child: Text(t.trendLinkAction)),
              ]),
            ),
            Section(
              title: t.fldMatchUnfoundTitle(unfound.length),
              child: DataTableView<Json>(rows: unfound, searchable: false, empty: t.fldMatchUnfoundEmpty, columns: [
                Col(t.fldMatchColPrev, (p) => _code(p)),
                jc(t.trendColRound, 'roundNo', numeric: true),
                jc(t.trendColObserved, 'observedOn', fmt: fmtDate),
                Col(t.trendColMember, (p) => p['memberCode'] ?? p['floorCode']),
                jc(t.trendColWidthMm, 'widthMm', fmt: (v) => fmtNum(v, 2), numeric: true),
                Col(t.trendColStatus, (p) => p['carryStatus'], cell: (p) => _statusCell(context, p)),
                jc(t.trendColReason, 'carryReason'),
              ], actions: (p) => _carryActions(context, p, canLink, 'match-carry')),
            ),
            // 오래된 미해결(사용자 결정 2026-12-04): 직전보다 오래된 회차에서 접근 불가로 남은 결함 — 없으면 절을 숨긴다
            if (stale.isNotEmpty)
              Section(
                key: const ValueKey('match-stale-section'),
                title: t.fldMatchStaleTitle(stale.length),
                child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
                  Banner2(t.fldMatchStaleIntro, tone: Tone.warn),
                  DataTableView<Json>(rows: stale, searchable: false, empty: t.fldMatchStaleEmpty, columns: [
                    Col(t.fldMatchColPrev, (p) => _code(p)),
                    jc(t.trendColRound, 'roundNo', numeric: true),
                    jc(t.trendColObserved, 'observedOn', fmt: fmtDate),
                    Col(t.trendColMember, (p) => p['memberCode'] ?? p['floorCode']),
                    jc(t.fldMatchColLastCarryRound, 'lastCarryRoundNo', numeric: true),
                    jc(t.fldMatchColLastCarryReason, 'lastCarryReason'),
                    Col(t.trendColStatus, (p) => p['carryStatus'], cell: (p) => _statusCell(context, p)),
                    jc(t.trendColReason, 'carryReason'),
                  ], actions: (p) => _carryActions(context, p, canLink, 'stale-carry')),
                ]),
              ),
            Section(
              title: t.fldMatchNewTitle(fresh.length),
              child: DataTableView<Json>(rows: fresh, searchable: false, empty: t.fldMatchNewEmpty, columns: [
                Col(t.fldMatchColNext, (p) => _code(p)),
                jc(t.trendColObserved, 'observedOn', fmt: fmtDate),
                Col(t.trendColMember, (p) => p['memberCode'] ?? p['floorCode']),
                jc(t.trendColWidthMm, 'widthMm', fmt: (v) => fmtNum(v, 2), numeric: true),
              ]),
            ),
            if (linked.isNotEmpty)
              Section(
                title: t.fldMatchLinkedTitle(linked.length),
                child: DataTableView<Json>(rows: linked, searchable: false, columns: [
                  Col(t.fldMatchColNext, (l) => short('${l['nextDefectId']}')),
                  Col(t.fldMatchColPrev, (l) => short('${l['prevDefectId']}')),
                  Col(t.trendColSuccession, (l) => l['succession'], text: (l) => successionText(l['succession'])),
                ], actions: (l) => [
                  TextButton(onPressed: () => context.go('/defect-trend/defects/${l['nextDefectId']}'), child: Text(t.trendView)),
                ]),
              ),
          ]);
        },
      );
}
