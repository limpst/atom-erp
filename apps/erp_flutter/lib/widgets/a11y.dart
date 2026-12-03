import 'dart:math' as math;

import 'package:material_ui/material_ui.dart';

import '../l10n/l10n.dart';

/// 접근성(WCAG 2.2 AA) 공용 부품 — 대비 계산 · 대비 보정 · 본문 건너뛰기 링크.
/// 점검 결과와 기준 항목 표: docs/ACCESSIBILITY_WCAG.md

// ------------------------------------------------------------------ 대비 (1.4.3 · 1.4.11)

/// WCAG 상대 휘도(sRGB → 선형, 0.2126 R + 0.7152 G + 0.0722 B). 알파는 무시한다 — 먼저 [blendOver] 로 합성한다.
double relativeLuminance(Color c) {
  double ch(double v) => v <= 0.04045 ? v / 12.92 : math.pow((v + 0.055) / 1.055, 2.4).toDouble();
  return 0.2126 * ch(c.r) + 0.7152 * ch(c.g) + 0.0722 * ch(c.b);
}

/// 대비 비율 (L1 + 0.05) / (L2 + 0.05). 1 ~ 21. 글자 4.5 이상(1.4.3) · 그래픽 3 이상(1.4.11)
double contrastRatio(Color a, Color b) {
  final la = relativeLuminance(a), lb = relativeLuminance(b);
  final hi = math.max(la, lb), lo = math.min(la, lb);
  return (hi + 0.05) / (lo + 0.05);
}

/// 반투명 [fg] 를 불투명 [bg] 위에 합성한 색
Color blendOver(Color fg, Color bg) => Color.alphaBlend(fg, bg.withValues(alpha: 1));

/// [c] 가 [bg] 위에서 [min] 대비가 안 되면 검정 또는 흰색 쪽으로 조금씩 옮겨 맞춘 색(색상 느낌은 최대한 유지).
/// 차트 선 · 핀 · 배지처럼 색 값이 화면 파일에 하드코딩된 곳을 공용 부품에서 한 번에 보정할 때 쓴다.
Color ensureContrast(Color c, Color bg, {double min = 3.0}) {
  final base = blendOver(c, bg);
  if (contrastRatio(base, bg) >= min) return base;
  final toward = relativeLuminance(bg) > 0.5 ? const Color(0xFF000000) : const Color(0xFFFFFFFF);
  for (var i = 1; i <= 20; i++) {
    final x = Color.lerp(base, toward, i / 20)!;
    if (contrastRatio(x, bg) >= min) return x;
  }
  return toward;
}

/// 색 [bg] 위에 쓸 글자 색 — 검정 · 흰색 중 대비가 큰 쪽(배지 · 박스 라벨)
Color onColor(Color bg) {
  final b = bg.withValues(alpha: 1);
  return contrastRatio(const Color(0xFF000000), b) >= contrastRatio(const Color(0xFFFFFFFF), b) ? const Color(0xFF000000) : const Color(0xFFFFFFFF);
}

// ------------------------------------------------------------------ 본문 건너뛰기 (2.4.1 Bypass Blocks)

/// 키보드 사용자가 사이드 메뉴(30여 항목)를 Tab 으로 다 지나지 않고 본문으로 가게 하는 틀.
/// 첫 Tab 에 "본문으로 건너뛰기" 버튼이 보이고(focus 를 받을 때만 보임), Enter · Space 로 본문 첫 칸에 focus 를 옮긴다.
/// 본문은 [builder] 가 받은 함수로 감싼다: `builder: (content) => Row(children: [nav, Expanded(child: content(page))])`.
class SkipLinkFrame extends StatefulWidget {
  const SkipLinkFrame({super.key, required this.builder, this.label});
  final Widget Function(Widget Function(Widget page) content) builder;

  /// 버튼 글자. 없으면 "본문으로 건너뛰기"(현재 언어).
  final String? label;

  @override
  State<SkipLinkFrame> createState() => _SkipLinkFrameState();
}

class _SkipLinkFrameState extends State<SkipLinkFrame> {
  final _target = FocusNode(debugLabel: 'skip-target', canRequestFocus: false, skipTraversal: true);
  final _link = FocusNode(debugLabel: 'skip-link');
  bool _shown = false;

  @override
  void initState() {
    super.initState();
    _link.addListener(() {
      if (_link.hasFocus != _shown) setState(() => _shown = _link.hasFocus);
    });
  }

  @override
  void dispose() {
    _target.dispose();
    _link.dispose();
    super.dispose();
  }

  void _skip() {
    final first = _target.traversalDescendants.where((n) => n.canRequestFocus && !n.skipTraversal).firstOrNull;
    first?.requestFocus();
  }

  Widget _content(Widget page) => Focus(focusNode: _target, child: page);

  @override
  Widget build(BuildContext context) => FocusTraversalGroup(
        policy: OrderedTraversalPolicy(),
        child: Stack(children: [
          FocusTraversalOrder(
            order: const NumericFocusOrder(1),
            child: FocusTraversalGroup(child: widget.builder(_content)),
          ),
          Positioned(
            left: 8,
            top: 8,
            child: FocusTraversalOrder(
              order: const NumericFocusOrder(0),
              child: IgnorePointer(
                ignoring: !_shown,
                child: Opacity(
                  opacity: _shown ? 1 : 0,
                  child: FilledButton(key: const ValueKey('skip-to-content'), focusNode: _link, onPressed: _skip, child: Text(widget.label ?? context.l10n.skipToContent)),
                ),
              ),
            ),
          ),
        ]),
      );
}
