import 'package:erp_flutter/widgets/a11y.dart';
import 'package:flutter/semantics.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

export 'package:erp_flutter/widgets/a11y.dart' show contrastRatio, blendOver, relativeLuminance, ensureContrast;

/// 접근성 시험 공용 도우미 — 새 화면 시험도 이 함수들을 쓴다(docs/ACCESSIBILITY_WCAG.md).

/// 글자 대비 4.5:1(1.4.3). [bg] 가 반투명이면 [under] 위에 합성해서 본다.
void expectTextContrast(Color fg, Color bg, {Color? under, double min = 4.5, String what = ''}) {
  final b = under == null ? bg : blendOver(bg, under);
  final f = blendOver(fg, b);
  final r = contrastRatio(f, b);
  expect(r, greaterThanOrEqualTo(min), reason: '$what 대비 ${r.toStringAsFixed(2)} < $min (글자 $fg / 배경 $b)');
}

/// 그래픽 대비 3:1(1.4.11)
void expectGraphicContrast(Color fg, Color bg, {String what = ''}) => expectTextContrast(fg, bg, min: 3.0, what: what);

/// 글자 크기 200 %(1.4.4). 이 시험 안에서만 기기 글자 배율을 [scale] 로 둔다.
void setTextScale(WidgetTester t, double scale) {
  t.platformDispatcher.textScaleFactorTestValue = scale;
  addTearDown(t.platformDispatcher.clearTextScaleFactorTestValue);
}

/// Flutter 접근성 guideline 3종을 한 번에 — 터치 대상 48dp(Android) · 라벨 있는 터치 대상 · 글자 대비
Future<void> expectA11yGuidelines(WidgetTester t, {bool tapTarget = true, bool contrast = true}) async {
  final h = t.ensureSemantics();
  try {
    if (tapTarget) await expectLater(t, meetsGuideline(androidTapTargetGuideline));
    await expectLater(t, meetsGuideline(labeledTapTargetGuideline));
    if (contrast) await expectLater(t, meetsGuideline(textContrastGuideline));
  } finally {
    h.dispose();
  }
}

/// [finder] 위젯의 Semantics 노드와 그 아래 모든 노드의 label(CustomPainter 가 만든 노드 포함 — find.bySemanticsLabel 은 못 찾는다)
List<String> semanticsLabelsUnder(WidgetTester t, Finder finder) {
  final out = <String>[];
  void walk(SemanticsNode n) {
    if (n.label.isNotEmpty) out.add(n.label);
    n.visitChildren((c) {
      walk(c);
      return true;
    });
  }

  walk(t.getSemantics(finder));
  return out;
}

/// Tab 을 [n] 번 누른 뒤 지금 focus 를 가진 노드
Future<FocusNode?> tabTimes(WidgetTester t, int n) async {
  for (var i = 0; i < n; i++) {
    await t.sendKeyEvent(LogicalKeyboardKey.tab);
    await t.pump();
  }
  return FocusManager.instance.primaryFocus;
}
