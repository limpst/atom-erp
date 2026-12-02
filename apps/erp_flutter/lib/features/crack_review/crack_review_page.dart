import 'dart:typed_data';

import 'package:material_ui/material_ui.dart';

import '../../api/fld_api.dart';
import '../../api/http_client.dart' show newIdempotencyKey;
import '../../api/labels.dart';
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
  Widget build(BuildContext context) => PageScaffold(title: 'AI 균열 검토', children: [
        const Banner2('AI 결과는 "제안" 입니다. 기술자가 수락 · 수정 · 거절해야 결함 초안 · 보고서에 들어갑니다. '
            '마커 없는 사진은 폭 숫자 없이 "현장 측정 필요" 로 표시됩니다.'),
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
                label: '조사 회차',
                width: 320,
                text: (r) => '${r['roundNo']}회차 · ${lbl(fldSurveyTypeLabel, r['surveyType'])} · ${r['status']}',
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
                title: '검증된 현장 사진 (${ok.length})',
                child: DataTableView<Json>(
                  rows: ok,
                  empty: '해시 검증(VERIFIED)이 끝난 사진이 없습니다 — 현장 앱에서 사진을 올린 뒤 다시 보세요',
                  columns: [
                    jc('결함', 'defectCode'),
                    jc('종류', 'kind'),
                    jc('촬영', 'takenAt', fmt: fmtDateTime),
                    jc('크기(B)', 'sizeBytes', numeric: true),
                    jc('sha256', 'serverSha256', fmt: short),
                  ],
                  actions: (p) => [
                    TextButton(
                      key: ValueKey('crack-pick-${p['photoId']}'),
                      onPressed: () => setState(() => _photo = p),
                      child: Text(_photo?['photoId'] == p['photoId'] ? '검토 중' : '검토'),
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
  int _v = 0;
  String? _selected;
  late final Future<Uint8List> _image = widget.api.image(_att).catchError((_) => Uint8List(0));

  String get _att => '${widget.photo['attachmentId']}';
  void _bump() => setState(() => _v++);

  Future<_Loaded> _load() async {
    final jobs = await widget.api.photoJobs(_att);
    final sugg = await widget.api.suggestions(_att);
    final reviews = await Future.wait(sugg.take(20).map((s) => widget.api.review('${s['id']}')));
    return _Loaded(jobs, reviews);
  }

  Future<void> _request() async => await act<Json>(context,
      () => widget.api.requestDetect(projectId: widget.projectId, attachmentId: _att, sha256: '${widget.photo['serverSha256']}'),
      ok: (r) => '균열 검출 요청 — ${lbl(aipJobStatus, r['status'])}${r['queuePosition'] == null ? '' : ' (대기 순번 ${r['queuePosition']})'}',
      then: _bump);

  @override
  Widget build(BuildContext context) => Loader<_Loaded>(
        deps: [_v],
        load: _load,
        builder: (context, d, reload) {
          final pending = d.jobs.where((j) => !jobFinished(j['status'])).toList();
          final sel = d.reviews.where((r) => asJson(r['suggestion'])['id'] == _selected).firstOrNull ?? d.reviews.firstOrNull;
          return Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
            Section(
              title: '균열 검출 Job',
              actions: [
                FilledButton.icon(
                  key: const ValueKey('crack-request'),
                  onPressed: pending.isEmpty ? _request : null,
                  icon: const Icon(Icons.auto_awesome, size: 18),
                  label: const Text('균열 검출 요청'),
                ),
                TextButton.icon(key: const ValueKey('crack-refresh'), onPressed: _bump, icon: const Icon(Icons.refresh, size: 18), label: const Text('새로고침')),
              ],
              child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
                if (pending.isNotEmpty)
                  Banner2('처리 중인 Job ${pending.length}건 — AI 워커가 꺼져 있으면 "대기" 로 남습니다(ERP 다른 기능은 그대로). 새로고침으로 결과를 확인하세요.'),
                DataTableView<Json>(rows: d.jobs, searchable: false, empty: '아직 검출 요청이 없습니다', columns: [
                  jc('Job', 'id', fmt: short),
                  jc('서비스', 'serviceCode', fmt: (v) => lbl(aipServiceLabel, v)),
                  Col('상태', (j) => j['status'], cell: (j) => StatusBadge(lbl(aipJobStatus, j['status']), tone: j['status'] == 'SUCCEEDED' ? Tone.ok : (j['status'] == 'DEAD' ? Tone.danger : Tone.info))),
                  Col('시도', (j) => j['attempts'], text: (j) => '${j['attempts']}/${j['maxAttempts']}'),
                  jc('요청', 'queuedAt', fmt: fmtDateTime),
                  Col('오류', (j) => asJson(j['error'])['code'] ?? ''),
                ]),
              ]),
            ),
            Section(
              title: 'AI 제안 (${d.reviews.length})',
              child: d.reviews.isEmpty
                  ? const Text('제안이 없습니다 — 검출이 끝나면 박스 · 유형 · 균열폭이 사진 위에 표시됩니다.')
                  : LayoutBuilder(builder: (context, c) {
                      final wide = c.maxWidth >= 900;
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
                          Col('유형', (r) => asJson(r['suggestion'])['defect_type']),
                          Col('최대폭(mm)', (r) => asJson(r['suggestion'])['width_max_mm'], text: (r) => fmtNum(asJson(r['suggestion'])['width_max_mm'], 3), numeric: true),
                          Col('신뢰도', (r) => asJson(r['suggestion'])['confidence'], text: (r) => fmtNum(asJson(r['suggestion'])['confidence'], 2), numeric: true),
                          Col('상태', (r) => asJson(r['suggestion'])['status'], text: (r) => lbl(aipSuggStatus, asJson(r['suggestion'])['status'])),
                          Col('결함 초안', (r) => asJson(r['suggestion'])['confirmed_defect_id'], text: (r) => asJson(r['suggestion'])['confirmed_defect_id'] == null ? '—' : '✓ 연결'),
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
        },
      );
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
    final boxes = <({String id, NormRect rect, Color color, String label})>[];
    for (final r in reviews) {
      final s = asJson(r['suggestion']);
      final j = asJson(r['job']);
      final rect = bboxToNorm(s['geometry'], j['imageWidth'] as num?, j['imageHeight'] as num?);
      if (rect == null) continue;
      final width = s['width_max_mm'] == null ? '현장 측정 필요' : '${fmtNum(s['width_max_mm'], 2)}mm';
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
                child: Text(snap.connectionState == ConnectionState.done ? '사진 원본을 불러오지 못했습니다(박스 위치만 표시)' : '사진 불러오는 중…'),
              );
              if (b == null || b.isEmpty) return placeholder;
              return Image.memory(b, semanticLabel: '균열 사진 원본(AI 제안 박스 아래)', fit: BoxFit.fill, gaplessPlayback: true, errorBuilder: (_, _, _) => placeholder);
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
                label: 'AI 제안 박스 ${x.label}',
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
    final f = await formDialog(context, 'AI 제안 수정 후 수락', [
      FSpec('defectType', '결함 유형', kind: FKind.select, initial: s['defect_type'], options: const {
        'CRACK': '균열', 'SPALL': '박락', 'SCALING': '박리', 'EFFLORESCENCE': '백태', 'REBAR': '철근 노출', 'LEAK': '누수',
      }),
      FSpec('widthMaxMm', '최대 균열폭(mm)', kind: FKind.number, initial: s['width_max_mm']),
      FSpec('lengthM', '길이(m)', kind: FKind.number, initial: s['length_m']),
      FSpec('crackPattern', '균열 패턴', initial: s['crack_pattern']),
      FSpec('bbox', '박스 px (위 행,왼쪽 열,아래 행,오른쪽 열)', initial: bboxText(s['geometry'])),
      FSpec('description', '설명', kind: FKind.multiline, initial: s['description']),
      FSpec('reasonCode', '수정 사유', kind: FKind.select, options: aipRejectReasons, initial: 'WIDTH_OFF'),
    ], submit: '수정 수락', note: '바뀐 항목만 서버에 보냅니다(전 · 후가 피드백 diff 로 남고, 동의 · 가림이 끝난 사진은 라벨 큐로 갑니다).');
    if (f == null || !context.mounted) return;
    final mod = modifiedFields(s, f);
    if (mod.isEmpty) {
      ScaffoldMessenger.maybeOf(context)?.showSnackBar(const SnackBar(content: Text('바뀐 값이 없습니다 — 그대로면 "수락" 을 누르세요')));
      return;
    }
    await act(context, () => api.decide('${s['id']}', 'MODIFIED', reasonCode: f['reasonCode'] as String?, modified: mod),
        ok: (_) => '수정 수락 (${mod.keys.join(', ')})', then: onChanged);
  }

  Future<void> _reject(BuildContext context) async {
    final f = await formDialog(context, 'AI 제안 거절', [FSpec('reasonCode', '사유', kind: FKind.select, options: aipRejectReasons)], submit: '거절');
    if (f == null || !context.mounted) return;
    await act(context, () => api.decide('${_s['id']}', 'REJECTED', reasonCode: f['reasonCode'] as String?), ok: (_) => '거절', then: onChanged);
  }

  Future<void> _draft(BuildContext context) async {
    final round = await api.round(roundId).catchError((_) => <String, dynamic>{});
    final zones = asList(round['zones']).where((z) => z['status'] != 'LOCKED').toList();
    if (!context.mounted) return;
    if (zones.isEmpty) {
      ScaffoldMessenger.maybeOf(context)?.showSnackBar(const SnackBar(content: Text('결함을 넣을 열린 구역이 없습니다')));
      return;
    }
    final f = await formDialog(context, '결함 초안 만들기', [
      FSpec('zoneId', '구역', kind: FKind.select, options: {for (final z in zones) '${z['id']}': '${z['zoneName']}'}),
    ], submit: '초안 만들기', note: '수락한 값(측정 방법 AI)으로 FLD 결함을 만들고 이 제안에 연결합니다. 도면 위치는 현장 앱에서 보정하세요.');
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
        throw ProblemError({'status': 422, 'code': '${bad.first['reason'] ?? bad.first['status']}', 'detail': '${bad.first['message'] ?? '결함 초안 op 거부'}'});
      }
      return api.linkDefect('${_s['id']}', defectId);
    }, ok: (_) => '결함 초안 연결 — ${short(defectId)}', then: onChanged);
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
    return Card(
      key: const ValueKey('crack-panel'),
      child: Padding(
        padding: const EdgeInsets.all(12),
        child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
          Row(children: [
            Expanded(child: Text('제안 ${short(s['id'])}', style: Theme.of(context).textTheme.titleMedium)),
            StatusBadge(lbl(aipSuggStatus, status), tone: status == 'SUGGESTED' ? Tone.warn : (status == 'REJECTED' ? Tone.danger : Tone.ok)),
          ]),
          const SizedBox(height: 8),
          KvList({
            '유형': s['defect_type'],
            '패턴': s['crack_pattern'],
            '최대폭': s['width_max_mm'] == null ? '현장 측정 필요' : '${fmtNum(s['width_max_mm'], 3)} mm ± ${fmtNum(s['width_uncert_mm'], 3)}',
            '길이': s['length_m'] == null ? null : '${fmtNum(s['length_m'], 3)} m',
            '스케일': '${s['scale_source'] ?? '—'}${s['mm_per_px'] == null ? '' : ' (${fmtNum(s['mm_per_px'], 4)} mm/px)'}',
            '신뢰도': fmtNum(s['confidence'], 2),
            if (flags.isNotEmpty) 'flags': flags,
            if (s['description'] != null) '설명': s['description'],
          }),
          const SizedBox(height: 8),
          if (status == 'SUGGESTED' && canEdit)
            Wrap(spacing: 8, children: [
              FilledButton(key: const ValueKey('crack-accept'), onPressed: () => act(context, () => api.decide('${s['id']}', 'ACCEPTED'), ok: (_) => '수락', then: onChanged), child: const Text('수락')),
              OutlinedButton(key: const ValueKey('crack-modify'), onPressed: () => _modify(context), child: const Text('수정…')),
              TextButton(key: const ValueKey('crack-reject'), onPressed: () => _reject(context), child: const Text('거절…')),
            ]),
          if (fb != null) ...[
            const Divider(),
            Text('결정: ${lbl(aipSuggStatus, fb['decision'])}${fb['reason_code'] == null ? '' : ' · ${lbl(aipRejectReasons, fb['reason_code'])}'} · ${fmtDateTime(fb['decided_at'])}'),
            if (fb['diff'] != null)
              for (final e in asJson(fb['diff']).entries)
                Text('  ${e.key}: ${(e.value as List).first ?? '—'} → ${(e.value as List).last}', key: ValueKey('diff-${e.key}')),
          ],
          if (status == 'ACCEPTED' || status == 'MODIFIED') ...[
            const Divider(),
            if (s['confirmed_defect_id'] == null)
              canEdit
                  ? FilledButton.tonal(key: const ValueKey('crack-draft'), onPressed: () => _draft(context), child: const Text('결함 초안 만들기…'))
                  : const Text('결함 초안: 아직 없음')
            else
              Text('결함 초안: ${short(s['confirmed_defect_id'])} (FLD 결함 — 현장조사 화면에서 위치 · 사진 보정)', key: const ValueKey('crack-linked')),
          ],
          const Divider(),
          Text('학습 데이터 경로', style: Theme.of(context).textTheme.labelLarge),
          Steps(trainingStageLabel, '${tr['stage']}'),
          if (task != null) Text('라벨 과제 ${short(task['id'])} · ${task['status']} · 우선순위 ${fmtNum(task['priority_score'], 2)}'),
          for (final b in (tr['blockers'] as List?) ?? const [])
            Text('· ${lbl(trainingBlockerLabel, b)}', style: TextStyle(color: toneColor(context, Tone.warn))),
          Text('학습 가능(training_eligible): ${tr['trainingEligible'] == true ? '예 — 데이터셋 커밋됨' : '아니오 — 검수 승인 뒤 데이터셋 커밋 때만 예'}',
              style: Theme.of(context).textTheme.bodySmall),
        ]),
      ),
    );
  }
}
