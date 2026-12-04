import 'package:material_ui/material_ui.dart';

import '../../api/http_client.dart' show ProblemError, newIdempotencyKey;
import '../../api/labels.dart';
import '../../l10n/l10n.dart';
import '../../widgets/common.dart';
import '../../widgets/data_table_view.dart';
import '../../widgets/loader.dart';
import '../../widgets/pickers.dart';
import '../admin/admin_pages.dart' show empName;

String shortHash(Object? h) => h == null ? '—' : ('$h'.length > 10 ? '${'$h'.substring(0, 10)}…' : '$h');

/// 잠금 검증 사유 종류 표시 — LINEAGE_CARRY_PENDING(승계 미지정, 묶음 X)은 이 화면의 ARB 키, 나머지는 코드 라벨 표
String lockIssueKindText(AppLocalizations t, Object? kind) =>
    kind == 'LINEAGE_CARRY_PENDING' ? t.fldAdmIssueCarryPending : lbl(fldLockIssueLabel, kind);

/// 잠금 사유 1건의 종류 — 승계 미지정 중 stale=true 는 "오래된 미해결"(직전보다 오래된 회차의 접근 불가, 사용자 결정 2026-12-04)
String lockIssueText(AppLocalizations t, Json issue) =>
    issue['kind'] == 'LINEAGE_CARRY_PENDING' && issue['stale'] == true ? t.fldAdmIssueStaleOpen : lockIssueKindText(t, issue['kind']);

/// 잠그지 않은 구역마다 잠금 검사를 미리 읽는다(erp-web 과 같음). 값 = 검사 결과, 실패(권한 · 오류)면 null.
Future<Map<String, Json?>> preloadLockChecks(Future<Json> Function(String zoneId) check, List<Json> zones) async {
  final ids = [for (final z in zones) if (z['status'] != 'LOCKED') '${z['id']}'];
  final rs = await Future.wait([
    for (final id in ids)
      check(id).then<Json?>((r) => r, onError: (Object _) => null),
  ]);
  return {for (var i = 0; i < ids.length; i++) ids[i]: rs[i]};
}

/// 잠금 버튼을 눌러도 되나: 미리 읽은 검사가 "준비 안 됨(ready=false)"이면 막는다. 결과를 모르면(실패 · 빈 응답) 서버가 판정하게 둔다.
bool lockAllowed(Json? check) => check == null || check['ready'] != false;

/// 현장조사 (관리) — 회차 · 구역 잠금 · 동기화 충돌 해결 · 사진 검증 · 회차 매칭(승계 상태) 진입
class FldAdminPage extends StatefulWidget {
  const FldAdminPage({super.key});
  @override
  State<FldAdminPage> createState() => _FldAdminPageState();
}

class _FldAdminPageState extends State<FldAdminPage> {
  String? _pid, _rid;
  int _v = 0;
  void _bump() => setState(() => _v++);

  Future<void> _resolve(Json c) async {
    final t = context.l10n;
    final opts = {for (final r in FldApiRes.allowed(c)) r: lbl(fldResolutionLabel, r)};
    final f = await formDialog(context, t.fldAdmResolveTitle('${c['field']}'), [
      FSpec('resolution', t.fldAdmResolution, kind: FKind.select, options: opts),
      FSpec('merged', t.fldAdmMerged, initial: '${c['serverValue'] ?? ''}'),
    ], note: t.fldAdmResolveNote('${c['serverValue']}', '${c['localValue']}', '${c['strategy']}'), submit: t.fldAdmResolve);
    if (f == null || !mounted) return;
    final res = f['resolution'] as String;
    final m = '${f['merged'] ?? ''}';
    await act(context, () => context.api.fld.resolve('${c['id']}', res, newIdempotencyKey(), merged: res == 'MERGE' ? {'value': num.tryParse(m) ?? m} : null),
        ok: (_) => t.fldAdmResolved(lbl(fldResolutionLabel, res)), then: _bump);
  }

  /// 잠금을 막는 사유 목록. 승계 미지정(LINEAGE_CARRY_PENDING)이 있으면 설명 · "회차 매칭으로" 버튼(직전 회차를 넘긴다)
  Future<void> _showIssues(List<Json> issues, String roundId) async {
    final t = context.l10n;
    final carry = issues.where((i) => i['kind'] == 'LINEAGE_CARRY_PENDING').toList();
    final staleCount = carry.where((i) => i['stale'] == true).length;
    final prevCount = carry.length - staleCount;
    final prev = carry.map((i) => i['previousRoundId']).whereType<String>().firstOrNull;
    final go = await showDialog<bool>(
      context: context,
      builder: (c) => AlertDialog(
        title: Text(carry.isEmpty ? t.fldAdmIssuesTitle : t.fldAdmCarryBlockedTitle),
        content: SizedBox(
          width: 560,
          child: SingleChildScrollView(
            child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, mainAxisSize: MainAxisSize.min, children: [
              if (prevCount > 0) Banner2(t.fldAdmCarryBlockedNote(prevCount), tone: Tone.warn),
              if (staleCount > 0) Banner2(t.fldAdmCarryStaleNote(staleCount), tone: Tone.warn),
              DataTableView<Json>(searchable: false, rows: issues, columns: [
                Col(t.fldAdmColKind, (i) => i['kind'], text: (i) => lockIssueText(t, i)),
                jc(t.fldAdmColDefect, 'defectCode'),
                jc(t.trendColObserved, 'observedOn', fmt: fmtDate),
                jc(t.fldAdmColReason, 'message'),
              ]),
            ]),
          ),
        ),
        actions: [
          if (carry.isNotEmpty)
            FilledButton(key: const ValueKey('fld-go-matching'), onPressed: () => Navigator.pop(c, true), child: Text(t.fldAdmGoMatching)),
          TextButton(onPressed: () => Navigator.pop(c, false), child: Text(t.fldAdmClose)),
        ],
      ),
    );
    if (go == true && mounted) context.go('/fld/rounds/$roundId/matching${prev == null ? '' : '?prev=$prev'}');
  }

  /// 구역 잠금. 422(FLD-422-002 · FLD-422-005)면 사유 목록 대화상자 — 승계 미지정이면 회차 매칭으로 보낸다
  Future<void> _lock(Json z, String roundId) async {
    final t = context.l10n;
    final m = ScaffoldMessenger.maybeOf(context);
    final scheme = Theme.of(context).colorScheme;
    try {
      final r = await context.api.fld.lock('${z['id']}');
      // atom.fld.lineage.lock-requires-carry=false 면 승계 미지정이 있어도 잠기고 warnings 로 온다(감사 로그에 남음)
      final warnings = asList(r['warnings']);
      m?.showSnackBar(SnackBar(content: Text(warnings.isEmpty ? t.fldAdmLocked : t.fldAdmLockedWithWarnings(warnings.length))));
      _bump();
    } catch (e) {
      final issues = e is ProblemError && e.status == 422 ? asList(e.problem['issues']) : const <Json>[];
      if (issues.isNotEmpty) {
        if (mounted) await _showIssues(issues, roundId);
        return;
      }
      m?.showSnackBar(SnackBar(
          backgroundColor: scheme.error, content: Text(problemSnack(t, e), style: TextStyle(color: scheme.onError)), duration: const Duration(seconds: 6)));
    }
  }

  @override
  Widget build(BuildContext context) {
    final t = context.l10n;
    return PageScaffold(title: t.fldAdmTitle, children: [
      Wrap(spacing: 12, runSpacing: 8, children: [
        ProjectPicker(value: _pid, onChanged: (v) => setState(() {
              _pid = v;
              _rid = null;
            })),
      ]),
      const SizedBox(height: 12),
      if (_pid != null)
        Loader<List<Json>>(
          deps: [_pid, _v],
          load: () => context.api.fld.rounds(_pid!),
          builder: (context, rounds, _) {
            if (rounds.isEmpty) return Banner2(t.fldAdmNoRounds);
            final rid = _rid ?? '${rounds.first['id']}';
            final round = rounds.firstWhere((r) => '${r['id']}' == rid, orElse: () => rounds.first);
            return Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
              Section(
                title: t.fldAdmRounds,
                actions: [
                  OutlinedButton.icon(
                      key: const ValueKey('fld-round-matching'),
                      onPressed: () => context.go('/fld/rounds/$rid/matching'),
                      icon: const Icon(Icons.compare_arrows, size: 18),
                      label: Text(t.fldAdmOpenMatching)),
                ],
                child: Wrap(spacing: 8, children: [
                  for (final r in rounds)
                    ChoiceChip(
                      selected: '${r['id']}' == rid,
                      label: Text(t.fldAdmRoundChip('${r['roundNo']}', lbl(fldSurveyTypeLabel, r['surveyType']), '${r['status']}')),
                      onSelected: (_) => setState(() => _rid = '${r['id']}'),
                    ),
                ]),
              ),
              Section(
                title: t.fldAdmZonesTitle,
                child: Loader<Map<String, Json?>>(
                  deps: [rid, _v],
                  load: () => preloadLockChecks((id) => context.api.fld.lockCheck(id), asList(round['zones'])),
                  builder: (context, checks, _) => DataTableView<Json>(rows: asList(round['zones']), columns: [
                  jc(t.fldAdmColZone, 'zoneName'),
                  Col(t.fldAdmColAssignee, (z) => empName(z['assigneeId'])),
                  Col(t.fldAdmColStatus, (z) => z['status'],
                      cell: (z) => StatusBadge(lbl(fldZoneStatusLabel, z['status']), tone: z['status'] == 'LOCKED' ? Tone.ok : Tone.info)),
                  jc(t.fldAdmColDefects, 'defectCount', numeric: true),
                  Col(t.aiFldColLockCheck, (z) => checks['${z['id']}']?['ready'], cell: (z) {
                    if (z['status'] == 'LOCKED') return Text(t.aiFldLockedNote);
                    final id = '${z['id']}';
                    if (!checks.containsKey(id)) return const Text('—');
                    final ck = checks[id];
                    if (ck == null) return Text(t.aiFldNoPermission, key: ValueKey('fld-lock-pre-$id'));
                    if (ck['ready'] == true) return StatusBadge(t.fldAdmLockReady, key: ValueKey('fld-lock-pre-$id'), tone: Tone.ok);
                    final issues = asList(ck['issues']);
                    if (ck['ready'] != false) return const Text('—');
                    return Column(key: ValueKey('fld-lock-pre-$id'), crossAxisAlignment: CrossAxisAlignment.start, mainAxisSize: MainAxisSize.min, children: [
                      for (final x in issues) Text('${lockIssueText(t, x)} ${x['defectCode'] ?? ''} — ${x['message'] ?? ''}'),
                    ]);
                  }),
                ], actions: (z) => [
                  TextButton(
                    key: ValueKey('fld-lock-check-${z['id']}'),
                    onPressed: () async {
                      final chk = await act(context, () => context.api.fld.lockCheck('${z['id']}'),
                          ok: (r) => r['ready'] == true ? t.fldAdmLockReady : t.fldAdmLockIssues(asList(r['issues']).length));
                      if (chk != null && context.mounted && chk['ready'] != true) await _showIssues(asList(chk['issues']), rid);
                    },
                    child: Text(t.fldAdmLockCheck),
                  ),
                  // 잠금 = PM(erp-web 과 같음). 미리 읽은 검사가 준비 안 됨이면 비활성
                  if (z['status'] != 'LOCKED' && context.hasRole(['PM']))
                    TextButton(
                        key: ValueKey('fld-lock-${z['id']}'),
                        onPressed: lockAllowed(checks['${z['id']}']) ? () => _lock(z, rid) : null,
                        child: Text(t.fldAdmLock)),
                ]),
                ),
              ),
              Loader<List<Json>>(
                deps: [rid, _v],
                load: () => context.api.fld.conflicts(rid),
                builder: (context, cs, _) => Section(
                  title: t.fldAdmConflictsTitle(cs.length),
                  child: DataTableView<Json>(rows: cs, empty: t.fldAdmNoConflicts, columns: [
                    Col(t.fldAdmColDefect, (c) => short(c['defectId'])),
                    jc(t.fldAdmColField, 'field'),
                    jc(t.fldAdmColStrategy, 'strategy'),
                    Col(t.fldAdmColServer, (c) => '${c['serverValue']}'),
                    Col(t.fldAdmColLocal, (c) => '${c['localValue']}'),
                    Col(t.fldAdmColDeviceActor, (c) => '${short(c['localDeviceId'])} · ${empName(c['localActorId'])}'),
                    jc('HLC', 'localHlc'),
                  ], actions: (c) => [
                    // 충돌 해결 = PM · ENG(erp-web 과 같음)
                    if (context.hasRole(['PM', 'ENG'])) TextButton(key: ValueKey('resolve-${c['id']}'), onPressed: () => _resolve(c), child: Text(t.fldAdmResolve)),
                  ]),
                ),
              ),
              Loader<List<Json>>(
                deps: [rid, _v],
                load: () => context.api.fld.photos(rid),
                builder: (context, ps, _) => Section(
                  title: t.fldAdmPhotosTitle,
                  child: DataTableView<Json>(rows: ps, empty: t.fldAdmNoPhotos, columns: [
                    jc(t.fldAdmColDefect, 'defectCode'),
                    jc(t.fldAdmColKind, 'kind'),
                    Col(t.fldAdmColStatus, (p) => p['uploadState'],
                        cell: (p) => StatusBadge(lbl(fldUploadState, p['uploadState']),
                            tone: p['uploadState'] == 'VERIFIED' ? Tone.ok : (p['uploadState'] == 'REJECTED' ? Tone.danger : Tone.warn))),
                    Col(t.fldAdmColDeviceHash, (p) => shortHash(p['deviceSha256'])),
                    Col(t.fldAdmColServerHash, (p) => shortHash(p['serverSha256'])),
                    jc(t.fldAdmColReason, 'rejectReason'),
                  ], actions: (p) => [
                    // 사진 재검증 = PM · QA · AUDITOR(erp-web 과 같음)
                    if (context.hasRole(['PM', 'QA', 'AUDITOR']))
                    TextButton(
                      onPressed: () => act(context, () => context.api.fld.verify('${p['photoId']}'), ok: (r) => t.fldAdmVerified('${r['result']}')),
                      child: Text(t.fldAdmVerify),
                    ),
                  ]),
                ),
              ),
            ]);
          },
        ),
    ]);
  }
}

class FldApiRes {
  static List<String> allowed(Json c) =>
      c['strategy'] == 'REMOVE_WINS' ? const ['KEEP_SERVER'] : const ['KEEP_SERVER', 'KEEP_CLIENT', 'MERGE'];
}
