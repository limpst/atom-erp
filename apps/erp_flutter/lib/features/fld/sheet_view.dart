import 'dart:typed_data';

import 'package:material_ui/material_ui.dart';

/// 도면 위 핀 1개 — uv = 도면 그림 기준 정규화 좌표(0~1, 왼쪽 위 = 0,0)
class SheetPin {
  const SheetPin(this.uv, this.label, this.color, {this.id});
  final Offset uv;
  final String label;
  final Color color;
  final String? id;
}

/// 도면 시트 보기 — 실제 도면 그림(없으면 격자) 위에 핀. 두 손가락 · 마우스 휠로 확대(최대 8배), 끌어서 이동.
/// 누른 곳은 그림 기준 정규화 좌표(u, v)로 [onTap] 에 넘긴다 — 확대 · 이동과 상관없이 같은 점이면 같은 값.
/// 핀은 확대해도 화면에서 같은 크기로 보이게 그린다.
class SheetView extends StatefulWidget {
  const SheetView({
    super.key,
    required this.pins,
    required this.onTap,
    this.image,
    this.aspectRatio = 1.414,
    this.maxHeight = 720,
    this.tapKey,
  });

  /// 도면 그림(PNG · JPEG 바이트). null 이면 격자
  final Uint8List? image;

  /// 가로 ÷ 세로(그림 크기 widthPx / heightPx). 핀 좌표가 그림과 맞으려면 그림 비율과 같아야 한다
  final double aspectRatio;
  final double maxHeight;
  final List<SheetPin> pins;
  final void Function(Offset uv) onTap;

  /// 누르는 영역의 key(시험용)
  final Key? tapKey;

  @override
  State<SheetView> createState() => _SheetViewState();
}

class _SheetViewState extends State<SheetView> {
  final _tc = TransformationController();
  double _scale = 1;
  double _w = 0, _h = 0;

  @override
  void initState() {
    super.initState();
    _tc.addListener(() {
      final s = _tc.value.getMaxScaleOnAxis();
      if ((s - _scale).abs() > 0.01) setState(() => _scale = s);
    });
  }

  @override
  void dispose() {
    _tc.dispose();
    super.dispose();
  }

  void _zoom(double f) {
    final next = (_scale * f).clamp(1.0, 8.0);
    // 보이는 도면 칸의 가운데를 기준으로 확대 · 축소
    final c = Offset(_w / 2, _h / 2);
    final m = Matrix4.identity()
      ..translateByDouble(c.dx, c.dy, 0, 1)
      ..scaleByDouble(next / _scale, next / _scale, 1, 1)
      ..translateByDouble(-c.dx, -c.dy, 0, 1);
    _tc.value = m * _tc.value;
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return LayoutBuilder(builder: (context, c) {
      var w = c.maxWidth;
      var h = w / widget.aspectRatio;
      if (h > widget.maxHeight) {
        h = widget.maxHeight;
        w = h * widget.aspectRatio;
      }
      _w = w;
      _h = h;
      return Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
        Row(children: [
          IconButton(key: const ValueKey('sheet-zoom-in'), tooltip: '확대', onPressed: () => _zoom(1.5), icon: const Icon(Icons.zoom_in)),
          IconButton(key: const ValueKey('sheet-zoom-out'), tooltip: '축소', onPressed: () => _zoom(1 / 1.5), icon: const Icon(Icons.zoom_out)),
          IconButton(
              key: const ValueKey('sheet-zoom-reset'),
              tooltip: '처음 크기',
              onPressed: () => _tc.value = Matrix4.identity(),
              icon: const Icon(Icons.fit_screen)),
          Text('${(_scale * 100).round()}%  ·  ${widget.image == null ? '격자(도면 그림 없음)' : '도면 그림'}  ·  두 손가락 · 휠로 확대, 끌어서 이동'),
        ]),
        Center(
          child: SizedBox(
            width: w,
            height: h,
            child: ClipRect(
              child: InteractiveViewer(
                transformationController: _tc,
                minScale: 1,
                maxScale: 8,
                child: GestureDetector(
                  key: widget.tapKey,
                  behavior: HitTestBehavior.opaque,
                  onTapUp: (d) => widget.onTap(Offset((d.localPosition.dx / w).clamp(0.0, 1.0), (d.localPosition.dy / h).clamp(0.0, 1.0))),
                  child: SizedBox(
                    width: w,
                    height: h,
                    child: Stack(fit: StackFit.expand, children: [
                      if (widget.image != null)
                        Image.memory(widget.image!, fit: BoxFit.fill, gaplessPlayback: true, filterQuality: FilterQuality.medium,
                            errorBuilder: (_, _, _) => CustomPaint(painter: GridPainter(scheme)))
                      else
                        CustomPaint(painter: GridPainter(scheme)),
                      CustomPaint(painter: PinPainter(widget.pins, scheme, 1 / _scale)),
                    ]),
                  ),
                ),
              ),
            ),
          ),
        ),
      ]);
    });
  }
}

/// 도면 그림이 없을 때 배경 격자(10 × 10) + 외곽선
class GridPainter extends CustomPainter {
  GridPainter(this.scheme);
  final ColorScheme scheme;

  @override
  void paint(Canvas canvas, Size size) {
    canvas.drawRect(Offset.zero & size, Paint()..color = scheme.surfaceContainerHighest);
    final grid = Paint()
      ..color = scheme.outlineVariant
      ..strokeWidth = 1;
    for (var i = 1; i < 10; i++) {
      canvas.drawLine(Offset(size.width * i / 10, 0), Offset(size.width * i / 10, size.height), grid);
      canvas.drawLine(Offset(0, size.height * i / 10), Offset(size.width, size.height * i / 10), grid);
    }
    canvas.drawRect(
        Rect.fromLTWH(size.width * .05, size.height * .07, size.width * .9, size.height * .86),
        Paint()
          ..color = scheme.outline
          ..strokeWidth = 3
          ..style = PaintingStyle.stroke);
  }

  @override
  bool shouldRepaint(covariant GridPainter old) => old.scheme != scheme;
}

/// 핀 — [k] = 1 / 확대 배율(확대해도 화면에서 같은 크기)
class PinPainter extends CustomPainter {
  PinPainter(this.pins, this.scheme, this.k);
  final List<SheetPin> pins;
  final ColorScheme scheme;
  final double k;

  @override
  void paint(Canvas canvas, Size size) {
    for (final p in pins) {
      final c = Offset(p.uv.dx * size.width, p.uv.dy * size.height);
      canvas.drawCircle(c, 10 * k, Paint()..color = Colors.white);
      canvas.drawCircle(c, 8 * k, Paint()..color = p.color);
      final tp = TextPainter(
        text: TextSpan(
            text: p.label,
            style: TextStyle(color: scheme.onSurface, backgroundColor: scheme.surface.withValues(alpha: .8), fontSize: 11 * k, fontWeight: FontWeight.bold)),
        textDirection: TextDirection.ltr,
      )..layout();
      tp.paint(canvas, c + Offset(11 * k, -7 * k));
    }
  }

  @override
  bool shouldRepaint(covariant PinPainter old) => old.pins != pins || old.scheme != scheme || old.k != k;
}
