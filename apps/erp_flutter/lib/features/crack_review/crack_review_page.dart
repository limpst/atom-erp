import 'dart:typed_data';

import 'package:material_ui/material_ui.dart';

import '../../api/fld_api.dart';
import '../../api/http_client.dart' show newIdempotencyKey;
import '../../api/labels.dart';
import '../../app/breakpoints.dart';
import '../../l10n/l10n.dart';
import '../../widgets/a11y.dart';
import '../../widgets/common.dart';
import '../../widgets/data_table_view.dart';
import '../../widgets/loader.dart';
import '../../widgets/pickers.dart';
import 'crack_review_api.dart';
import 'crack_review_logic.dart';

/// AI 균열 검토 (설계 11 SCR-AIP-01) — 현장 사진 → 균열 검출 Job → 결과 오버레이(박스 · 유형 · 균열폭) →
/// 기술자 수락 · 수정 · 거절 → FLD 결함 초안 반영. 수정 결과는 서버 피드백(diff) → 라벨 큐 → 데이터셋 커밋 경로로 간다.
class CrackReviewPage extends StatefulWidget {
  const CrackReviewPage({super.key, this.initialProject, this.initialRound});
  final String? initialProject, initialRound;
  @override
  State<CrackReviewPage> createState() => _CrackReviewPageState();
}

class _CrackReviewPageState extends State<CrackReviewPage> {
  String? _project;
  String? _round;
  Json? _photo;

  @override
  void initState() {
    super.initState();
    _project = widget.initialProject;
    _round = widget.initialRound;
  }

  CrackReviewApi get _api => CrackReviewApi(context.api.client);

  @override
  Widget build(BuildContext context) {
    final t = context.l10n;
    return PageScaffold(title: t.crackTitle, children: [
        Banner2(t.crackBanner),
        Wrap(spacing: 12, runSpacing: 8, crossAxisAlignment: WrapCrossAlignment.center, children: [
          ProjectPicker(value: _project, onChanged: (v) => setState(() {
                _project = v;
                _round = null;
                _photo = null;
              })),
          if (_project != null)
            Loader<List<Json>>(
              deps: [_project],
              load: () => _api.rounds(_project!),
              builder: (context, rounds, _) => JsonDropdown(
                key: const ValueKey('crack-round'),
                items: rounds,
                value: _round,
                label: t.crackRound,
                width: 320,
                text: (r) => t.crackRoundText('${r['roundNo']}', lbl(fldSurveyTypeLabel, r['surveyType']), '${r['status']}'),
                onChanged: (v) => setState(() {
                  _round = v;
                  _photo = null;
                }),
              ),
            ),
        ]),
        const SizedBox(height: 12),
        if (_round != null)
          Loader<List<Json>>(
            deps: [_round],
            load: () => _api.photos(_round!),
            builder: (context, photos, _) {
              final ok = photos.where((p) => p['uploadState'] == 'VERIFIED' && p['attachmentId'] != null).toList();
              return Section(
                title: t.crackVerifiedPhotos('${ok.length}'),
                child: DataTableView<Json>(
                  rows: ok,
                  empty: t.crackNoPhotos,
                  columns: [
                    jc(t.crackColDefect, 'defectCode'),
                    jc(t.crackColKind, 'kind'),
                    jc(t.crackColTaken, 'takenAt', fmt: fmtDateTime),
                    jc(t.crackColSizeB, 'sizeBytes', numeric: true),
                    jc('sha256', 'serverSha256', fmt: short),
                  ],
                  actions: (p) => [
                    TextButton(
                      key: ValueKey('crack-pick-${p['photoId']}'),
                      onPressed: () => setState(() => _photo = p),
                      child: Text(_photo?['photoId'] == p['photoId'] ? t.crackReviewing : t.crackReview),
                    ),
                  ],
                ),
              );
            },
          ),
        if (_photo != null && _project != null && _round != null)
          PhotoCrackReview(
            key: ValueKey('photo-${_photo!['attachmentId']}'),
            api: _api,
            projectId: _project!,
            roundId: _round!,
            photo: _photo!,
          ),
      ]);
  }
}

/// 사진 1장의 Job · 오버레이 · 제안 결정 · 결함 초안
class PhotoCrackReview extends StatefulWidget {
  const PhotoCrackReview({super.key, required this.api, required this.projectId, required this.roundId, required this.photo, this.draftMemo});
  final CrackReviewApi api;
  final String projectId, roundId;
  final Json photo;

  /// 진입 파라미터: 결함 초안 메모 끝에 붙일 문장(예: 드론 프레임 시간 · GPS · 고도)
  final String? draftMemo;
  @override
  State<PhotoCrackReview> createState() => _PhotoCrackReviewState();
}

class _Loaded {
  _Loaded(this.jobs, this.reviews);
  final List<Json> jobs;
  final List<Json> reviews; // 제안마다 검토 묶음(suggestion · job · feedback · labelTask · training)
}

class _PhotoCrackReviewState extends State<PhotoCrackReview> {
  String? _selected;
  late final Future<Uint8List> _image = widget.api.image(_att).catchError((_) => Uint8List(0));

  /// 마지막으로 받은 결과. 다시 읽는 동안에도 그대로 보여 준다 — 내용이 잠깐 짧아지면 바깥 ListView 의
  /// 스크롤 위치가 맨 위로 잘려 화면이 튀었다(Android 점검 2026-12-04 결함 F)
  _Loaded? _data;
  Object? _error;

  /// 지금 읽는 중인 요청(늦게 끝난 옛 요청은 버린다)
  Future<_Loaded>? _inflight;

  String get _att => '${widget.photo['attachmentId']}';

  @override
  void initState() {
    super.initState();
    _start();
  }

  /// 다시 읽기(요청 · 수락 · 수정 · 거절 · 새로 고침 뒤). 이전 결과는 새 결과가 올 때까지 남긴다.
  void _reload() => setState(_start);

  void _start() {
    final f = _load();
    _inflight = f;
    f.then((d) {
      if (!mounted || !identical(_inflight, f)) return;
      setState(() {
        _data = d;
        _error = null;
        _inflight = null;
      });
    }, onError: (Object e) {
      if (!mounted || !identical(_inflight, f)) return;
      setState(() {
        _error = e;
        _inflight = null;
      });
    });
  }

  void _bump() => _reload();

  Future<_Loaded> _load() async {
    final jobs = await widget.api.photoJobs(_att);
    final sugg = await widget.api.suggestions(_att);
    final reviews = await Future.wait(sugg.take(20).map((s) => widget.api.review('${s['id']}')));
    return _Loaded(jobs, reviews);
  }

  Future<void> _request() async {
    final t = context.l10n;
    await act<Json>(context,
        () => widget.api.requestDetect(projectId: widget.projectId, attachmentId: _att, sha256: '${widget.photo['serverSha256']}'),
        ok: (r) => r['queuePosition'] == null
            ? t.crackDetectRequested(lbl(aipJobStatus, r['status']))
            : t.crackDetectRequestedQueue(lbl(aipJobStatus, r['status']), '${r['queuePosition']}'),
        then: _bump);
  }

  @override
  Widget build(BuildContext context) {
    final d = _data;
    if (d == null) {
      // 처음 읽기: 결과가 아직 없으니 진행 표시 · 오류(다시 시도)
      if (_error != null && _inflight == null) return ProblemBox(_error!, onRetry: _reload);
      return const Padding(padding: EdgeInsets.all(16), child: Center(child: CircularProgressIndicator()));
    }
    return Column(key: const ValueKey('crack-review-body'), crossAxisAlignment: CrossAxisAlignment.stretch, children: [
      // 다시 읽는 중 표시는 높이가 늘 같은 막대(4px)로 — 내용 길이가 바뀌지 않게
      SizedBox(
        height: 4,
        child: _inflight == null ? null : const LinearProgressIndicator(key: ValueKey('crack-reloading')),
      ),
      if (_error != null) ProblemBox(_error!, onRetry: _reload),
      _body(context, d),
    ]);
  }

  Widget _body(BuildContext context, _Loaded d) {
    final pending = d.jobs.where((j) => !jobFinished(j['status'])).toList();
    final sel = d.reviews.where((r) => asJson(r['suggestion'])['id'] == _selected).firstOrNull ?? d.reviews.firstOrNull;
    final t = context.l10n;
    return Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
      Section(
        title: t.crackJobs,
        actions: [
          FilledButton.icon(
            key: const ValueKey('crack-request'),
            onPressed: pending.isEmpty ? _request : null,
            icon: const Icon(Icons.auto_awesome, size: 18),
            label: Text(t.crackRequest),
          ),
          TextButton.icon(key: const ValueKey('crack-refresh'), onPressed: _bump, icon: const Icon(Icons.refresh, size: 18), label: Text(t.crackRefresh)),
        ],
        child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
          if (pending.isNotEmpty)
            Banner2(t.crackPendingJobs('${pending.length}')),
          DataTableView<Json>(rows: d.jobs, searchable: false, empty: t.crackNoJobs, columns: [
            jc('Job', 'id', fmt: short),
            jc(t.crackColService, 'serviceCode', fmt: (v) => lbl(aipServiceLabel, v)),
            Col(t.crackColStatus, (j) => j['status'], cell: (j) => StatusBadge(lbl(aipJobStatus, j['status']), tone: j['status'] == 'SUCCEEDED' ? Tone.ok : (j['status'] == 'DEAD' ? Tone.danger : Tone.info))),
            Col(t.crackColAttempts, (j) => j['attempts'], text: (j) => '${j['attempts']}/${j['maxAttempts']}'),
            jc(t.crackColRequested, 'queuedAt', fmt: fmtDateTime),
            Col(t.crackColError, (j) => asJson(j['error'])['code'] ?? ''),
          ]),
        ]),
      ),
      Section(
        title: t.crackSuggestionsCount('${d.reviews.length}'),
        child: d.reviews.isEmpty
            ? Text(t.crackNoSuggestions)
            : LayoutBuilder(builder: (context, c) {
                final wide = isWideWidth(c.maxWidth); // 폭 기준 한 곳(lib/app/breakpoints.dart, 840dp)
                final overlay = CrackOverlay(
                  image: _image,
                  reviews: d.reviews,
                  selected: asJson(sel?['suggestion'])['id'] as String?,
                  onSelect: (id) => setState(() => _selected = id),
                );
                final panel = sel == null
                    ? const SizedBox.shrink()
                    : SuggestionPanel(
                        key: ValueKey('panel-${asJson(sel['suggestion'])['id']}'),
                        api: widget.api,
                        roundId: widget.roundId,
                        review: sel,
                        onChanged: _bump,
                        draftMemo: widget.draftMemo,
                      );
                final list = DataTableView<Json>(
                  rows: d.reviews,
                  searchable: false,
                  onTap: (r) => setState(() => _selected = asJson(r['suggestion'])['id'] as String?),
                  columns: [
                    Col(t.crackColType, (r) => asJson(r['suggestion'])['defect_type']),
                    Col(t.crackColWidthMax, (r) => asJson(r['suggestion'])['width_max_mm'], text: (r) => fmtNum(asJson(r['suggestion'])['width_max_mm'], 3), numeric: true),
                    Col(t.crackColConfidence, (r) => asJson(r['suggestion'])['confidence'], text: (r) => fmtNum(asJson(r['suggestion'])['confidence'], 2), numeric: true),
                    Col(t.crackColStatus, (r) => asJson(r['suggestion'])['status'], text: (r) => lbl(aipSuggStatus, asJson(r['suggestion'])['status'])),
                    Col(t.crackColDraft, (r) => asJson(r['suggestion'])['confirmed_defect_id'], text: (r) => asJson(r['suggestion'])['confirmed_defect_id'] == null ? '—' : t.crackLinked),
                  ],
                );
                return wide
                    ? Row(crossAxisAlignment: CrossAxisAlignment.start, children: [
                        Expanded(flex: 3, child: Column(children: [overlay, const SizedBox(height: 8), list])),
                        const SizedBox(width: 16),
                        Expanded(flex: 2, child: panel),
                      ])
                    : Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [overlay, const SizedBox(height: 8), list, const SizedBox(height: 8), panel]);
              }),
      ),
    ]);
  }
}

Color suggestionColor(Object? status) => switch ('$status') {
      'ACCEPTED' || 'MODIFIED' => Colors.green.shade600,
      'REJECTED' => Colors.red.shade400,
      'EXPIRED' => Colors.grey,
      _ => Colors.orange.shade700,
    };

/// 사진 + 제안 박스 오버레이. 이미지 크기는 검출 Job 의 measure.image(width · height) 기준(서버 review.job)
class CrackOverlay extends StatelessWidget {
  const CrackOverlay({super.key, required this.image, required this.reviews, required this.selected, required this.onSelect});
  final Future<Uint8List> image;
  final List<Json> reviews;
  final String? selected;
  final ValueChanged<String> onSelect;

  @override
  Widget build(BuildContext context) {
    final job = reviews.map((r) => asJson(r['job'])).firstWhere((j) => j['imageWidth'] != null, orElse: () => const {});
    final w = (job['imageWidth'] as num?)?.toDouble() ?? 4, h = (job['imageHeight'] as num?)?.toDouble() ?? 3;
    final t = context.l10n;
    final boxes = <({String id, NormRect rect, Color color, String label})>[];
    for (final r in reviews) {
      final s = asJson(r['suggestion']);
      final j = asJson(r['job']);
      final rect = bboxToNorm(s['geometry'], j['imageWidth'] as num?, j['imageHeight'] as num?);
      if (rect == null) continue;
      final width = s['width_max_mm'] == null ? t.crackMeasureOnSite : '${fmtNum(s['width_max_mm'], 2)}mm';
      boxes.add((id: '${s['id']}', rect: rect, color: suggestionColor(s['status']), label: '${s['defect_type']} $width'));
    }
    return AspectRatio(
      key: const ValueKey('crack-overlay'),
      aspectRatio: w / h,
      child: LayoutBuilder(builder: (context, c) {
        return Stack(fit: StackFit.expand, children: [
          FutureBuilder<Uint8List>(
            future: image,
            builder: (context, snap) {
              final b = snap.data;
              final placeholder = Container(
                color: Theme.of(context).colorScheme.surfaceContainerHighest,
                alignment: Alignment.center,
                child: Text(snap.connectionState == ConnectionState.done ? t.crackImageFailed : t.crackImageLoading),
              );
              if (b == null || b.isEmpty) return placeholder;
              return Image.memory(b, semanticLabel: t.crackImageSemantic, fit: BoxFit.fill, gaplessPlayback: true, errorBuilder: (_, _, _) => placeholder);
            },
          ),
          for (final x in boxes)
            Positioned(
              left: x.rect.left * c.maxWidth,
              top: x.rect.top * c.maxHeight,
              width: (x.rect.width * c.maxWidth).clamp(6, c.maxWidth),
              height: (x.rect.height * c.maxHeight).clamp(6, c.maxHeight),
              child: Semantics(
                button: true,
                selected: x.id == selected,
                label: t.crackBoxSemantic(x.label),
                onTap: () => onSelect(x.id),
                child: GestureDetector(
                  key: ValueKey('crack-box-${x.id}'),
                  onTap: () => onSelect(x.id),
                  child: Container(
                    decoration: BoxDecoration(border: Border.all(color: x.color, width: x.id == selected ? 3 : 1.5)),
                    alignment: Alignment.topLeft,
                    child: x.id == selected
                        ? Container(color: x.color, padding: const EdgeInsets.symmetric(horizontal: 3), child: Text(x.label, style: TextStyle(color: onColor(x.color), fontSize: 11)))
                        : null,
                  ),
                ),
              ),
            ),
        ]);
      }),
    );
  }
}

/// 제안 1건 — 값 · 결정 · 결함 초안 · 학습 데이터 경로
class SuggestionPanel extends StatelessWidget {
  const SuggestionPanel({super.key, required this.api, required this.roundId, required this.review, required this.onChanged, this.draftMemo});
  final CrackReviewApi api;
  final String roundId;
  final Json review;
  final VoidCallback onChanged;
  final String? draftMemo;

  Json get _s => asJson(review['suggestion']);

  Future<void> _modify(BuildContext context) async {
    final s = _s;
    final t = context.l10n;
    final f = await formDialog(context, t.crackModifyTitle, [
      FSpec('defectType', t.crackDefectType, kind: FKind.select, initial: s['defect_type'], options: {
        'CRACK': t.crackTypeCrack, 'SPALL': t.crackTypeSpall, 'SCALING': t.crackTypeScaling, 'EFFLORESCENCE': t.crackTypeEfflorescence, 'REBAR': t.crackTypeRebar, 'LEAK': t.crackTypeLeak,
      }),
      FSpec('widthMaxMm', t.crackWidthMaxField, kind: FKind.number, initial: s['width_max_mm']),
      FSpec('lengthM', t.crackLengthM, kind: FKind.number, initial: s['length_m']),
      FSpec('crackPattern', t.crackPatternField, initial: s['crack_pattern']),
      FSpec('bbox', t.crackBboxField, initial: bboxText(s['geometry'])),
      FSpec('description', t.crackDescription, kind: FKind.multiline, initial: s['description']),
      FSpec('reasonCode', t.crackModifyReason, kind: FKind.select, options: aipRejectReasons, initial: 'WIDTH_OFF'),
    ], submit: t.crackModifySubmit, note: t.crackModifyNote);
    if (f == null || !context.mounted) return;
    final mod = modifiedFields(s, f);
    if (mod.isEmpty) {
      ScaffoldMessenger.maybeOf(context)?.showSnackBar(SnackBar(content: Text(t.crackNoChange)));
      return;
    }
    await act(context, () => api.decide('${s['id']}', 'MODIFIED', reasonCode: f['reasonCode'] as String?, modified: mod),
        ok: (_) => t.crackModifiedMsg(mod.keys.join(', ')), then: onChanged);
  }

  Future<void> _reject(BuildContext context) async {
    final t = context.l10n;
    final f = await formDialog(context, t.crackRejectTitle, [FSpec('reasonCode', t.crackReason, kind: FKind.select, options: aipRejectReasons)], submit: t.crackReject);
    if (f == null || !context.mounted) return;
    await act(context, () => api.decide('${_s['id']}', 'REJECTED', reasonCode: f['reasonCode'] as String?), ok: (_) => t.crackReject, then: onChanged);
  }

  Future<void> _draft(BuildContext context) async {
    final round = await api.round(roundId).catchError((_) => <String, dynamic>{});
    final zones = asList(round['zones']).where((z) => z['status'] != 'LOCKED').toList();
    if (!context.mounted) return;
    final t = context.l10n;
    if (zones.isEmpty) {
      ScaffoldMessenger.maybeOf(context)?.showSnackBar(SnackBar(content: Text(t.crackNoZones)));
      return;
    }
    final f = await formDialog(context, t.crackDraftTitle, [
      FSpec('zoneId', t.crackZone, kind: FKind.select, options: {for (final z in zones) '${z['id']}': '${z['zoneName']}'}),
    ], submit: t.crackDraftSubmit, note: t.crackDraftNote);
    if (f == null || !context.mounted) return;
    final defectId = newIdempotencyKey();
    final ops = draftOps(
      defectId: defectId,
      zoneId: '${f['zoneId']}',
      suggestion: _s,
      feedback: review['feedback'] == null ? null : asJson(review['feedback']),
      clock: HlcClock('crackreview'),
      memoExtra: draftMemo,
    );
    await act(context, () async {
      final res = await api.pushDraft(roundId, ops);
      final bad = asList(res['results']).where((r) => r['status'] != 'ACCEPTED' && r['status'] != 'DUPLICATE').toList();
      if (bad.isNotEmpty) {
        throw ProblemError({'status': 422, 'code': '${bad.first['reason'] ?? bad.first['status']}', 'detail': '${bad.first['message'] ?? t.crackDraftOpRejected}'});
      }
      return api.linkDefect('${_s['id']}', defectId);
    }, ok: (_) => t.crackDraftLinked(short(defectId)), then: onChanged);
  }

  @override
  Widget build(BuildContext context) {
    final s = _s;
    final fb = review['feedback'] == null ? null : asJson(review['feedback']);
    final tr = asJson(review['training']);
    final task = review['labelTask'] == null ? null : asJson(review['labelTask']);
    final status = '${s['status']}';
    final canEdit = context.hasRole(const ['PM', 'ENG']);
    final flags = ((s['flags'] as List?) ?? const []).join(', ');
    final t = context.l10n;
    return Card(
      key: const ValueKey('crack-panel'),
      child: Padding(
        padding: const EdgeInsets.all(12),
        child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
          Row(children: [
            Expanded(child: Text(t.crackSuggestionId(short(s['id'])), style: Theme.of(context).textTheme.titleMedium)),
            StatusBadge(lbl(aipSuggStatus, status), tone: status == 'SUGGESTED' ? Tone.warn : (status == 'REJECTED' ? Tone.danger : Tone.ok)),
          ]),
          const SizedBox(height: 8),
          KvList({
            t.crackColType: s['defect_type'],
            t.crackPattern: s['crack_pattern'],
            t.crackWidthMax: s['width_max_mm'] == null ? t.crackMeasureOnSite : '${fmtNum(s['width_max_mm'], 3)} mm ± ${fmtNum(s['width_uncert_mm'], 3)}',
            t.crackLength: s['length_m'] == null ? null : '${fmtNum(s['length_m'], 3)} m',
            t.crackScale: '${s['scale_source'] ?? '—'}${s['mm_per_px'] == null ? '' : ' (${fmtNum(s['mm_per_px'], 4)} mm/px)'}',
            t.crackColConfidence: fmtNum(s['confidence'], 2),
            if (flags.isNotEmpty) 'flags': flags,
            if (s['description'] != null) t.crackDescription: s['description'],
          }),
          const SizedBox(height: 8),
          if (status == 'SUGGESTED' && canEdit)
            Wrap(spacing: 8, children: [
              FilledButton(key: const ValueKey('crack-accept'), onPressed: () => act(context, () => api.decide('${s['id']}', 'ACCEPTED'), ok: (_) => t.crackAccept, then: onChanged), child: Text(t.crackAccept)),
              OutlinedButton(key: const ValueKey('crack-modify'), onPressed: () => _modify(context), child: Text(t.crackModifyButton)),
              TextButton(key: const ValueKey('crack-reject'), onPressed: () => _reject(context), child: Text(t.crackRejectButton)),
            ]),
          if (fb != null) ...[
            const Divider(),
            Text(fb['reason_code'] == null
                ? t.crackDecision(lbl(aipSuggStatus, fb['decision']), fmtDateTime(fb['decided_at']))
                : t.crackDecisionReason(lbl(aipSuggStatus, fb['decision']), lbl(aipRejectReasons, fb['reason_code']), fmtDateTime(fb['decided_at']))),
            if (fb['diff'] != null)
              for (final e in asJson(fb['diff']).entries)
                Text('  ${e.key}: ${(e.value as List).first ?? '—'} → ${(e.value as List).last}', key: ValueKey('diff-${e.key}')),
          ],
          if (status == 'ACCEPTED' || status == 'MODIFIED') ...[
            const Divider(),
            if (s['confirmed_defect_id'] == null)
              canEdit
                  ? FilledButton.tonal(key: const ValueKey('crack-draft'), onPressed: () => _draft(context), child: Text(t.crackDraftButton))
                  : Text(t.crackDraftNone)
            else
              Text(t.crackDraftLinkedInfo(short(s['confirmed_defect_id'])), key: const ValueKey('crack-linked')),
          ],
          const Divider(),
          Text(t.crackTrainingPath, style: Theme.of(context).textTheme.labelLarge),
          Steps(trainingStageLabel, '${tr['stage']}'),
          if (task != null) Text(t.crackLabelTask(short(task['id']), '${task['status']}', fmtNum(task['priority_score'], 2))),
          for (final b in (tr['blockers'] as List?) ?? const [])
            Text('· ${lbl(trainingBlockerLabel, b)}', style: TextStyle(color: toneColor(context, Tone.warn))),
          Text(tr['trainingEligible'] == true ? t.crackEligibleYes : t.crackEligibleNo,
              style: Theme.of(context).textTheme.bodySmall),
        ]),
      ),
    );
  }
}
