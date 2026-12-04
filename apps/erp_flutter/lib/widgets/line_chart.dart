import 'dart:math' as math;

import 'package:intl/intl.dart' as intl;
import 'package:material_ui/material_ui.dart';

import '../l10n/l10n.dart';
import 'a11y.dart';

class Series {
  const Series(this.label, this.values, this.color);
  final String label;
  final List<num?> values;
  final Color color;
}

/// 계열마다 다른 점 모양 — 색을 못 구분해도 계열을 구분한다(WCAG 1.4.1)
enum Marker { circle, square, triangle, diamond, cross }

Marker markerOf(int i) => Marker.values[i % Marker.values.length];

/// 화면 낭독기용 차트 요약(1.1.1): 제목 · 가로 축 범위 · 계열별 값 개수 · 처음 · 마지막 · 최소 · 최대. [t] 가 없으면 ko.
String chartSummary(String yTitle, List<String> xs, List<Series> series, [AppLocalizations? t]) {
  final tr = t ?? koStrings;
  String f(num v) => v == v.roundToDouble() ? v.toInt().toString() : v.toStringAsFixed(3).replaceAll(RegExp(r'0+$'), '');
  final b = StringBuffer('${tr.chartLine}${yTitle.isEmpty ? '' : ' — $yTitle'}.');
  if (xs.isNotEmpty) b.write(' ${tr.chartXAxis(xs.first, xs.last, xs.length)}');
  for (final s in series) {
    final v = s.values.whereType<num>().toList();
    if (v.isEmpty) {
      b.write(' ${tr.chartSeriesEmpty(s.label)}');
      continue;
    }
    b.write(' ${tr.chartSeries(s.label, v.length, f(v.first), f(v.last), f(v.reduce(math.min)), f(v.reduce(math.max)))}');
  }
  return b.toString();
}

/// 세로 축 눈금 글자. ko 는 억 · 만, 그 밖의 언어는 intl compact(1.2M · 35K · vi "1,2 Tr").
String axisNumber(double v, String languageCode) {
  if (languageCode == 'ko') {
    return v.abs() >= 1e8 ? '${(v / 1e8).toStringAsFixed(1)}억' : (v.abs() >= 1e4 ? '${(v / 1e4).toStringAsFixed(0)}만' : v.toStringAsFixed(v.abs() < 10 ? 2 : 0));
  }
  if (v.abs() >= 1e4) return intl.NumberFormat.compact(locale: languageCode).format(v);
  return v.toStringAsFixed(v.abs() < 10 ? 2 : 0);
}

/// 작은 꺾은선 차트(EVM 추이 · 등록요건 예측). x 축 = 라벨 순서, y 축 = 값.
/// 접근성: 선 색은 배경 대비 3:1 이상으로 자동 보정(1.4.11), 계열마다 점 모양이 다르고(1.4.1), 요약 문장을 Semantics 로 준다(1.1.1).
class LineChart extends StatelessWidget {
  const LineChart({super.key, required this.xLabels, required this.series, this.height = 220, this.yTitle = ''});
  final List<String> xLabels;
  final List<Series> series;
  final double height;
  final String yTitle;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final bg = theme.cardTheme.color ?? theme.colorScheme.surfaceContainerLow;
    final shown = [for (final s in series) Series(s.label, s.values, ensureContrast(s.color, bg))];
    return Semantics(
      container: true,
      label: chartSummary(yTitle, xLabels, series, context.l10n),
      child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
        ExcludeSemantics(
          child: Wrap(spacing: 12, children: [
            if (yTitle.isNotEmpty) Text(yTitle, style: theme.textTheme.labelMedium),
            for (var i = 0; i < shown.length; i++)
              Row(mainAxisSize: MainAxisSize.min, children: [
                SizedBox(width: 20, height: 12, child: CustomPaint(painter: _LegendPainter(shown[i].color, markerOf(i)))),
                const SizedBox(width: 4),
                // 긴 범례(vi 등)가 좁은 화면에서 넘치지 않게 — 줄바꿈 2줄 · 넘치면 말줄임(묶음 AB)
                Flexible(child: Text(shown[i].label, softWrap: true, maxLines: 2, overflow: TextOverflow.ellipsis)),
              ]),
          ]),
        ),
        SizedBox(
          height: height,
          width: double.infinity,
          child: CustomPaint(painter: _Painter(xLabels, shown, theme.colorScheme, theme.textTheme.bodySmall!, context.l10n.localeName)),
        ),
      ]),
    );
  }
}

void _drawMarker(Canvas canvas, Offset o, Marker m, Color color, [double r = 3.5]) {
  final p = Paint()..color = color;
  switch (m) {
    case Marker.circle:
      canvas.drawCircle(o, r, p);
    case Marker.square:
      canvas.drawRect(Rect.fromCenter(center: o, width: r * 2, height: r * 2), p);
    case Marker.triangle:
      canvas.drawPath(Path()
        ..moveTo(o.dx, o.dy - r * 1.2)
        ..lineTo(o.dx + r * 1.2, o.dy + r)
        ..lineTo(o.dx - r * 1.2, o.dy + r)
        ..close(), p);
    case Marker.diamond:
      canvas.drawPath(Path()
        ..moveTo(o.dx, o.dy - r * 1.3)
        ..lineTo(o.dx + r * 1.3, o.dy)
        ..lineTo(o.dx, o.dy + r * 1.3)
        ..lineTo(o.dx - r * 1.3, o.dy)
        ..close(), p);
    case Marker.cross:
      final s = Paint()
        ..color = color
        ..strokeWidth = 2;
      canvas.drawLine(o + Offset(-r, -r), o + Offset(r, r), s);
      canvas.drawLine(o + Offset(-r, r), o + Offset(r, -r), s);
  }
}

class _LegendPainter extends CustomPainter {
  _LegendPainter(this.color, this.marker);
  final Color color;
  final Marker marker;

  @override
  void paint(Canvas canvas, Size size) {
    final y = size.height / 2;
    canvas.drawLine(Offset(0, y), Offset(size.width, y), Paint()
      ..color = color
      ..strokeWidth = 2);
    _drawMarker(canvas, Offset(size.width / 2, y), marker, color, 4);
  }

  @override
  bool shouldRepaint(covariant _LegendPainter old) => old.color != color || old.marker != marker;
}

class _Painter extends CustomPainter {
  _Painter(this.xs, this.series, this.scheme, this.style, this.languageCode);
  final List<String> xs;
  final List<Series> series;
  final ColorScheme scheme;
  final TextStyle style;
  final String languageCode;

  @override
  void paint(Canvas canvas, Size size) {
    const left = 56.0, bottom = 22.0, top = 6.0;
    final w = size.width - left - 8, h = size.height - bottom - top;
    final vals = series.expand((s) => s.values).whereType<num>().map((e) => e.toDouble()).toList();
    if (vals.isEmpty || xs.isEmpty) return;
    var lo = vals.reduce(math.min), hi = vals.reduce(math.max);
    if (lo == hi) {
      lo -= 1;
      hi += 1;
    }
    final axis = Paint()..color = scheme.outlineVariant;
    for (var i = 0; i <= 4; i++) {
      final y = top + h * i / 4;
      canvas.drawLine(Offset(left, y), Offset(left + w, y), axis);
      final v = hi - (hi - lo) * i / 4;
      final tp = TextPainter(text: TextSpan(text: _fmt(v), style: style), textDirection: TextDirection.ltr)..layout();
      tp.paint(canvas, Offset(left - tp.width - 4, y - tp.height / 2));
    }
    double px(int i) => left + (xs.length == 1 ? w / 2 : w * i / (xs.length - 1));
    double py(double v) => top + h * (1 - (v - lo) / (hi - lo));
    final step = math.max(1, (xs.length / 6).ceil());
    for (var i = 0; i < xs.length; i += step) {
      final tp = TextPainter(text: TextSpan(text: xs[i], style: style), textDirection: TextDirection.ltr)..layout();
      tp.paint(canvas, Offset(px(i) - tp.width / 2, top + h + 4));
    }
    for (var si = 0; si < series.length; si++) {
      final s = series[si];
      final p = Paint()
        ..color = s.color
        ..strokeWidth = 2
        ..style = PaintingStyle.stroke;
      final path = Path();
      var started = false;
      for (var i = 0; i < s.values.length && i < xs.length; i++) {
        final v = s.values[i];
        if (v == null) continue;
        final o = Offset(px(i), py(v.toDouble()));
        started ? path.lineTo(o.dx, o.dy) : path.moveTo(o.dx, o.dy);
        started = true;
        _drawMarker(canvas, o, markerOf(si), s.color);
      }
      canvas.drawPath(path, p);
    }
  }

  String _fmt(double v) => axisNumber(v, languageCode);

  @override
  bool shouldRepaint(covariant _Painter old) => true;
}
