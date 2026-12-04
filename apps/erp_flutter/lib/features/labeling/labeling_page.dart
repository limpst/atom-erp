import 'dart:async';

import 'package:flutter/services.dart';
import 'package:material_ui/material_ui.dart';

import '../../l10n/l10n.dart';
import '../../widgets/common.dart';
import 'labeling_api.dart';
import 'labeling_logic.dart';

/// 균열 라벨링 작업 화면(LABELER) — 장애인 표준사업장 × AI 직무, 접근성 우선.
/// 한 번에 과제 1건 · 한 화면에 한 단계(위치 → 유형 → 확신도 → 확인). 큰 버튼(높이 56 이상) · 스크린리더 라벨 ·
/// 키보드 단축키(1~6 유형 · Q W E 확신도 · Delete 마지막 박스 지우기 · Ctrl+Enter 다음/제출 · Esc 이전 · N 다음 과제) ·
/// 박스는 끌지 않고 두 번 눌러 만든다(WCAG 2.5.7) · 좌표를 숫자로 넣는 대체 입력 · 오늘 작업량 · 휴식 알림.
class LabelingPage extends StatefulWidget {
  const LabelingPage({super.key, this.now});

  /// 시험용 시계(없으면 DateTime.now)
  final DateTime Function()? now;
  @override
  State<LabelingPage> createState() => _LabelingPageState();
}

class _LabelingPageState extends State<LabelingPage> {
  Json? _mine;
  Json? _task;
  Uint8List? _image;
  Object? _error;
  bool _busy = false;
  LabelDraft _draft = LabelDraft();
  LabelStep _step = LabelStep.locate;
  late DateTime _startedAt;
  late DateTime _lastBreak;
  Timer? _ticker;
  String _status = '';

  /// 한 글자 단축키(N · 1~6 · Q W E) 켜기 — 끌 수 있어야 한다(WCAG 2.1.4). Ctrl+Enter · Esc · Delete 는 늘 켜짐
  bool _letterKeys = true;
  final _focus = FocusNode(debugLabel: 'labeling');

  DateTime _now() => (widget.now ?? DateTime.now)();

  @override
  void initState() {
    super.initState();
    _startedAt = _now();
    _lastBreak = _now();
    _ticker = Timer.periodic(const Duration(seconds: 30), (_) {
      if (mounted) setState(() {});
    });
    _refresh();
  }

  @override
  void dispose() {
    _ticker?.cancel();
    _focus.dispose();
    super.dispose();
  }

  LabelingApi get _api => context.labeling;

  Future<void> _refresh() async {
    try {
      final m = await _api.mine();
      final active = (m['active'] as List?) ?? const [];
      if (!mounted) return;
      setState(() {
        _mine = m;
        _error = null;
      });
      if (_task == null && active.isNotEmpty) await _open(asJson(active.first));
    } catch (e) {
      if (mounted) setState(() => _error = e);
    }
  }

  Future<void> _open(Json t) async {
    final id = '${t['id']}';
    Uint8List? img;
    try {
      img = await _api.image(id);
    } catch (_) {
      img = null; // 사진을 못 받아도 좌표 입력 · 균열 없음 제출은 할 수 있다
    }
    if (!mounted) return;
    setState(() {
      _task = t;
      _image = img;
      _draft = LabelDraft();
      _step = LabelStep.locate;
      _startedAt = _now();
      _say(context.l10n.labelingOpened('${stepTitles[_step]}'));
    });
    _focus.requestFocus();
  }

  void _say(String s) => _status = s;

  Future<void> _claim() async {
    if (_busy) return;
    setState(() => _busy = true);
    try {
      final t = await _api.claimNext();
      if (!mounted) return;
      if (t == null) {
        setState(() => _say(context.l10n.labelingNoTask));
      } else {
        await _open(t);
      }
    } catch (e) {
      if (mounted) setState(() => _error = e);
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  Future<void> _submit() async {
    final probs = _draft.problems();
    if (probs.isNotEmpty) {
      setState(() => _say(probs.join(' ')));
      return;
    }
    final t = _task;
    if (t == null || _busy) return;
    setState(() => _busy = true);
    final l = context.l10n;
    final secs = _now().difference(_startedAt).inSeconds.clamp(0, 86400);
    final r = await act(context, () => _api.submit('${t['id']}', _draft.toJson(secs)), ok: (_) => l.labelingSubmittedOk);
    if (!mounted) return;
    setState(() {
      _busy = false;
      if (r != null) {
        _task = null;
        _image = null;
        _draft = LabelDraft();
        _say(l.labelingSubmittedNext);
      }
    });
    if (r != null) await _refresh();
  }

  Future<void> _release() async {
    final t = _task;
    if (t == null) return;
    final l = context.l10n;
    if (!await confirm(context, l.labelingReleaseConfirm, ok: l.labelingRelease)) return;
    if (!mounted) return;
    final r = await act(context, () => _api.release('${t['id']}'), ok: (_) => l.labelingReleasedOk);
    if (!mounted || r == null) return;
    setState(() {
      _task = null;
      _image = null;
      _draft = LabelDraft();
      _mine = r;
      _say(l.labelingReleasedSay);
    });
  }

  void _setType(String code) => setState(() {
    _draft.crackType = code;
    if (code == 'NONE') _draft.boxes.clear();
    _say(context.l10n.labelingSayType('${crackTypeLabels[code]}'));
    if (_step == LabelStep.type) _step = LabelStep.confidence;
  });

  void _setConfidence(String code) => setState(() {
    _draft.confidence = code;
    _say(context.l10n.labelingSayConfidence('${confidenceLabels[code]}'));
    if (_step == LabelStep.confidence) _step = LabelStep.confirm;
  });

  void _next() {
    if (_task == null) return;
    if (_step == LabelStep.confirm) {
      _submit();
      return;
    }
    setState(() {
      _step = LabelStep.values[_step.index + 1];
      _say('${stepTitles[_step]}.');
    });
  }

  void _prev() {
    if (_task == null || _step == LabelStep.locate) return;
    setState(() {
      _step = LabelStep.values[_step.index - 1];
      _say('${stepTitles[_step]}.');
    });
  }

  void _removeBox(int i) => setState(() {
    _draft.boxes.removeAt(i);
    _say(context.l10n.labelingBoxRemoved('${i + 1}', '${_draft.boxes.length}'));
  });

  void _tapImage(double u, double v) => setState(() {
    final b = _draft.tap(u, v);
    if (_draft.pendingCorner != null) {
      _say(context.l10n.labelingFirstCorner);
    } else if (b == null) {
      _say(context.l10n.labelingBoxTooSmallRetry);
    } else {
      _say(context.l10n.labelingBoxAdded(b.describe(_draft.boxes.length - 1)));
    }
  });

  Future<void> _addByNumbers() async {
    final l = context.l10n;
    final v = await formDialog(context, l.labelingAddByNumbersTitle, [
      FSpec('x0', l.labelingLeftX, kind: FKind.number, required: true, hint: '0~100'),
      FSpec('y0', l.labelingTopY, kind: FKind.number, required: true, hint: '0~100'),
      FSpec('x1', l.labelingRightX, kind: FKind.number, required: true, hint: '0~100'),
      FSpec('y1', l.labelingBottomY, kind: FKind.number, required: true, hint: '0~100'),
    ], submit: l.labelingInsert);
    if (v == null || !mounted) return;
    double p(String k) => ((v[k] as num?)?.toDouble() ?? 0) / 100;
    final b = NormBox.fromCorners(p('x0'), p('y0'), p('x1'), p('y1'));
    setState(() {
      if (b.usable) {
        _draft.boxes.add(b);
        _say(l.labelingBoxAdded(b.describe(_draft.boxes.length - 1)));
      } else {
        _say(l.labelingBoxTooSmall);
      }
    });
  }

  Map<ShortcutActivator, VoidCallback> get _shortcuts => {
    if (_letterKeys) ...{
      const SingleActivator(LogicalKeyboardKey.keyN): () {
        if (_task == null) _claim();
      },
      for (final (i, code) in crackTypeLabels.keys.indexed)
        SingleActivator(_digitKeys[i]): () {
          if (_task != null) _setType(code);
        },
      for (final (code, key) in const [
        ('LOW', LogicalKeyboardKey.keyQ),
        ('MEDIUM', LogicalKeyboardKey.keyW),
        ('HIGH', LogicalKeyboardKey.keyE),
      ])
        SingleActivator(key): () {
          if (_task != null) _setConfidence(code);
        },
    },
    const SingleActivator(LogicalKeyboardKey.delete): () {
      if (_task != null && _draft.boxes.isNotEmpty) _removeBox(_draft.boxes.length - 1);
    },
    const SingleActivator(LogicalKeyboardKey.enter, control: true): _next,
    const SingleActivator(LogicalKeyboardKey.escape): _prev,
  };

  @override
  Widget build(BuildContext context) {
    final every = (_mine?['breakEveryMinutes'] as num?)?.toInt() ?? 50;
    final due = breakDue(_lastBreak, _now(), every);
    final l = context.l10n;
    return CallbackShortcuts(
      bindings: _shortcuts,
      child: Focus(
        focusNode: _focus,
        autofocus: true,
        child: PageScaffold(
          title: l.navAipLabeling,
          children: [
            if (_error != null) ProblemBox(_error!, onRetry: _refresh),
            Section(
              title: l.labelingTodayWorkload,
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(workloadText(asJson(_mine?['today'])), style: Theme.of(context).textTheme.titleMedium),
                  if (due) ...[
                    const SizedBox(height: 8),
                    Semantics(liveRegion: true, child: Banner2(l.labelingBreakBanner('$every'), tone: Tone.warn)),
                    const SizedBox(height: 8),
                    _BigButton(
                      label: l.labelingRested,
                      icon: Icons.self_improvement,
                      onPressed: () => setState(() {
                        _lastBreak = _now();
                        _say(l.labelingBreakRecorded);
                      }),
                    ),
                  ],
                ],
              ),
            ),
            Semantics(
              liveRegion: true,
              container: true,
              label: _status.isEmpty ? null : l.labelingStatusSemantics(_status),
              child: _status.isEmpty
                  ? const SizedBox.shrink()
                  : Padding(
                      padding: const EdgeInsets.only(bottom: 12),
                      child: ExcludeSemantics(child: Text(_status, style: Theme.of(context).textTheme.bodyLarge)),
                    ),
            ),
            if (_task == null) _idle() else _work(),
            _ShortcutHelp(on: _letterKeys, onChanged: (v) => setState(() => _letterKeys = v)),
          ],
        ),
      ),
    );
  }

  Widget _idle() {
    final l = context.l10n;
    return Section(
      title: l.labelingClaimSection,
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Text(l.labelingClaimInfo),
          const SizedBox(height: 12),
          _BigButton(label: l.labelingClaimNext, icon: Icons.assignment_outlined, onPressed: _busy ? null : _claim),
        ],
      ),
    );
  }

  Widget _work() {
    final t = _task!;
    final l = context.l10n;
    return Section(
      title: l.labelingTaskTitle(short(t['id']), t['dualLabel'] == true ? l.labelingDual : l.labelingSingle),
      actions: [TextButton.icon(onPressed: _busy ? null : _release, icon: const Icon(Icons.undo), label: Text(l.labelingRelease))],
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Steps({for (final s in LabelStep.values) s.name: stepTitles[s]!}, _step.name),
          const SizedBox(height: 12),
          switch (_step) {
            LabelStep.locate => _locate(),
            LabelStep.type => _choices(crackTypeLabels, _draft.crackType, _setType, keyOf: (i, _) => '${i + 1}'),
            LabelStep.confidence => _choices(confidenceLabels, _draft.confidence, _setConfidence, keyOf: (_, k) => confidenceKeys[k]!),
            LabelStep.confirm => _confirm(),
          },
          const SizedBox(height: 16),
          Wrap(
            spacing: 12,
            runSpacing: 12,
            children: [
              if (_step != LabelStep.locate) _BigButton(label: l.labelingPrevKey, icon: Icons.arrow_back, onPressed: _prev, outlined: true),
              _BigButton(
                label: _step == LabelStep.confirm ? l.labelingSubmitKey : l.labelingNextKey,
                icon: _step == LabelStep.confirm ? Icons.send : Icons.arrow_forward,
                onPressed: _busy ? null : _next,
              ),
            ],
          ),
        ],
      ),
    );
  }

  Widget _locate() {
    final img = _image;
    final n = _draft.boxes.length;
    final l = context.l10n;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Text(l.labelingLocateInfo),
        const SizedBox(height: 8),
        Semantics(
          label: _draft.pendingCorner != null ? l.labelingImageSemanticsPending('$n') : l.labelingImageSemantics('$n'),
          image: true,
          child: ConstrainedBox(
            constraints: const BoxConstraints(maxHeight: 520),
            child: AspectRatio(
              aspectRatio: 4 / 3,
              child: LayoutBuilder(
                builder: (context, c) {
                  return GestureDetector(
                    key: const ValueKey('label-image'),
                    behavior: HitTestBehavior.opaque,
                    onTapUp: (d) => _tapImage(d.localPosition.dx / c.maxWidth, d.localPosition.dy / c.maxHeight),
                    child: Stack(
                      fit: StackFit.expand,
                      children: [
                        DecoratedBox(
                          decoration: BoxDecoration(border: Border.all(color: Theme.of(context).colorScheme.outline)),
                          child: img == null || img.isEmpty
                              ? Center(child: Text(l.labelingImageFailed))
                              : Image.memory(img, fit: BoxFit.fill, gaplessPlayback: true, excludeFromSemantics: true),
                        ),
                        CustomPaint(painter: _BoxPainter(_draft.boxes, _draft.pendingCorner, Theme.of(context).colorScheme)),
                      ],
                    ),
                  );
                },
              ),
            ),
          ),
        ),
        const SizedBox(height: 12),
        Wrap(
          spacing: 12,
          runSpacing: 12,
          children: [
            _BigButton(label: l.labelingAddByNumbers, icon: Icons.keyboard, onPressed: _addByNumbers, outlined: true),
            _BigButton(
              label: l.labelingCrackNone,
              icon: Icons.block,
              outlined: true,
              onPressed: () {
                _setType('NONE');
                setState(() => _step = LabelStep.confidence);
              },
            ),
          ],
        ),
        const SizedBox(height: 8),
        for (final (i, b) in _draft.boxes.indexed)
          ListTile(
            contentPadding: EdgeInsets.zero,
            leading: const Icon(Icons.crop_square),
            title: Text(b.describe(i)),
            trailing: IconButton(tooltip: l.labelingRemoveBox('${i + 1}'), icon: const Icon(Icons.delete_outline), onPressed: () => _removeBox(i)),
          ),
      ],
    );
  }

  Widget _choices(
    Map<String, String> options,
    String? selected,
    void Function(String) onPick, {
    required String Function(int i, String key) keyOf,
  }) {
    return Wrap(
      spacing: 12,
      runSpacing: 12,
      children: [
        for (final (i, e) in options.entries.indexed)
          Semantics(
            selected: selected == e.key,
            child: _BigButton(
              label: '${e.value} (${keyOf(i, e.key)})',
              icon: selected == e.key ? Icons.check_circle : Icons.circle_outlined,
              outlined: selected != e.key,
              onPressed: () => onPick(e.key),
            ),
          ),
      ],
    );
  }

  Widget _confirm() {
    final probs = _draft.problems();
    final l = context.l10n;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        KvList({
          l.labelingCrackType: crackTypeLabels[_draft.crackType] ?? l.labelingNotChosen,
          l.labelingConfidence: confidenceLabels[_draft.confidence] ?? l.labelingNotChosen,
          l.labelingBoxes: l.labelingBoxCount('${_draft.boxes.length}'),
        }),
        const SizedBox(height: 8),
        if (probs.isNotEmpty) Banner2(probs.join(' '), tone: Tone.danger) else Banner2(l.labelingCanSubmit, tone: Tone.ok),
      ],
    );
  }
}

const _digitKeys = [
  LogicalKeyboardKey.digit1,
  LogicalKeyboardKey.digit2,
  LogicalKeyboardKey.digit3,
  LogicalKeyboardKey.digit4,
  LogicalKeyboardKey.digit5,
  LogicalKeyboardKey.digit6,
];

/// 큰 버튼(높이 56 이상 · 글자 크게) — 터치 대상 48dp 이상(WCAG 2.5.8 · Android 지침)
class _BigButton extends StatelessWidget {
  const _BigButton({required this.label, required this.icon, required this.onPressed, this.outlined = false});
  final String label;
  final IconData icon;
  final VoidCallback? onPressed;
  final bool outlined;
  @override
  Widget build(BuildContext context) {
    final style = ButtonStyle(
      minimumSize: const WidgetStatePropertyAll(Size(160, 56)),
      padding: const WidgetStatePropertyAll(EdgeInsets.symmetric(horizontal: 20, vertical: 12)),
      textStyle: WidgetStatePropertyAll(Theme.of(context).textTheme.titleMedium),
    );
    final child = Text(label);
    return outlined
        ? OutlinedButton.icon(style: style, onPressed: onPressed, icon: Icon(icon), label: child)
        : FilledButton.icon(style: style, onPressed: onPressed, icon: Icon(icon), label: child);
  }
}

class _ShortcutHelp extends StatelessWidget {
  const _ShortcutHelp({required this.on, required this.onChanged});
  final bool on;
  final ValueChanged<bool> onChanged;
  @override
  Widget build(BuildContext context) {
    final l = context.l10n;
    return Section(
      title: l.labelingShortcuts,
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Text(l.labelingShortcutHelp),
          SwitchListTile(
            contentPadding: EdgeInsets.zero,
            title: Text(l.labelingLetterKeys),
            subtitle: Text(l.labelingLetterKeysHint),
            value: on,
            onChanged: onChanged,
          ),
        ],
      ),
    );
  }
}

class _BoxPainter extends CustomPainter {
  _BoxPainter(this.boxes, this.pending, this.scheme);
  final List<NormBox> boxes;
  final (double, double)? pending;
  final ColorScheme scheme;

  @override
  void paint(Canvas canvas, Size size) {
    // 사진 위 그래픽 대비(1.4.11): 흰 테두리 + 진한 선 두 겹
    final outer = Paint()
      ..color = const Color(0xFFFFFFFF)
      ..style = PaintingStyle.stroke
      ..strokeWidth = 5;
    final inner = Paint()
      ..color = scheme.brightness == Brightness.dark ? const Color(0xFFFFD54F) : const Color(0xFFB00020)
      ..style = PaintingStyle.stroke
      ..strokeWidth = 2.5;
    for (final b in boxes) {
      final r = Rect.fromLTRB(b.x0 * size.width, b.y0 * size.height, b.x1 * size.width, b.y1 * size.height);
      canvas.drawRect(r, outer);
      canvas.drawRect(r, inner);
    }
    final p = pending;
    if (p != null) {
      final c = Offset(p.$1 * size.width, p.$2 * size.height);
      canvas.drawCircle(c, 9, outer);
      canvas.drawCircle(c, 9, inner);
    }
  }

  @override
  bool shouldRepaint(covariant _BoxPainter old) => true;
}
