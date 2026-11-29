import 'dart:math' as math;

import 'package:material_ui/material_ui.dart';

class Series {
  const Series(this.label, this.values, this.color);
  final String label;
  final List<num?> values;
  final Color color;
}

/// 작은 꺾은선 차트(EVM 추이 · 등록요건 예측). x 축 = 라벨 순서, y 축 = 값.
class LineChart extends StatelessWidget {
  const LineChart({super.key, required this.xLabels, required this.series, this.height = 220, this.yTitle = ''});
  final List<String> xLabels;
  final List<Series> series;
  final double height;
  final String yTitle;

  @override
  Widget build(BuildContext context) => Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
        Wrap(spacing: 12, children: [
          if (yTitle.isNotEmpty) Text(yTitle, style: Theme.of(context).textTheme.labelMedium),
          for (final s in series)
            Row(mainAxisSize: MainAxisSize.min, children: [Container(width: 12, height: 3, color: s.color), const SizedBox(width: 4), Text(s.label)]),
        ]),
        SizedBox(
          height: height,
          width: double.infinity,
          child: CustomPaint(painter: _Painter(xLabels, series, Theme.of(context).colorScheme, Theme.of(context).textTheme.bodySmall!)),
        ),
      ]);
}

class _Painter extends CustomPainter {
  _Painter(this.xs, this.series, this.scheme, this.style);
  final List<String> xs;
  final List<Series> series;
  final ColorScheme scheme;
  final TextStyle style;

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
    for (final s in series) {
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
        canvas.drawCircle(o, 2.5, Paint()..color = s.color);
      }
      canvas.drawPath(path, p);
    }
  }

  static String _fmt(double v) => v.abs() >= 1e8 ? '${(v / 1e8).toStringAsFixed(1)}억' : (v.abs() >= 1e4 ? '${(v / 1e4).toStringAsFixed(0)}만' : v.toStringAsFixed(v.abs() < 10 ? 2 : 0));

  @override
  bool shouldRepaint(covariant _Painter old) => true;
}
