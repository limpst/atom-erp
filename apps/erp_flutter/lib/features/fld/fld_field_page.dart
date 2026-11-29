import 'dart:async';

import 'package:material_ui/material_ui.dart';
import 'package:provider/provider.dart';

import '../../api/labels.dart';
import '../../widgets/common.dart';
import '../../widgets/data_table_view.dart';
import '../../widgets/loader.dart';
import '../../widgets/pickers.dart';
import 'offline_queue.dart';

/// 현장조사 기록 (오프라인 우선) — 태블릿 · Android 현장 화면.
/// 1) 온라인일 때 회차를 기기에 저장 → 2) 도면 위를 눌러 결함 핀 · 균열폭/길이 입력 → 로컬 큐
/// 3) 연결되면 "지금 동기화"(또는 30초마다 자동) — POST /fld/sync/push, opId 로 멱등.
class FldFieldPage extends StatefulWidget {
  const FldFieldPage({super.key, this.autoSyncEvery = const Duration(seconds: 30)});
  final Duration autoSyncEvery;
  @override
  State<FldFieldPage> createState() => _FldFieldPageState();
}

class _FldFieldPageState extends State<FldFieldPage> {
  String? _pid, _rid, _zid;
  Timer? _timer;

  @override
  void initState() {
    super.initState();
    _timer = Timer.periodic(widget.autoSyncEvery, (_) => _autoSync());
  }

  @override
  void dispose() {
    _timer?.cancel();
    super.dispose();
  }

  Future<void> _autoSync() async {
    final q = context.read<FldOfflineQueue>();
    if (!mounted || q.pendingCount == 0 || q.syncing) return;
    await q.sync(context.api.fld);
  }

  Future<void> _sync() async {
    final q = context.read<FldOfflineQueue>();
    final m = ScaffoldMessenger.of(context);
    final r = await q.sync(context.api.fld);
    m.showSnackBar(SnackBar(content: Text(r.toString())));
  }

  Future<void> _pin(Offset uv) async {
    final q = context.read<FldOfflineQueue>();
    final f = await formDialog(context, '결함 기록 — 위치 (${uv.dx.toStringAsFixed(3)}, ${uv.dy.toStringAsFixed(3)})', [
      FSpec('typeCode', '결함 유형', kind: FKind.select, options: fldDefectTypes, initial: 'CRK'),
      const FSpec('width_mm', '균열폭 width_mm (mm)', kind: FKind.number, hint: '예 0.3'),
      const FSpec('length_m', '길이 length_m (m)', kind: FKind.number, hint: '예 1.2'),
      const FSpec('area_m2', '면적 area_m2 (m2)', kind: FKind.number),
      FSpec('method', '측정 방법', kind: FKind.select, options: {for (final m in fldMeasureMethods) m: m}, initial: 'VISUAL'),
      const FSpec('equipmentId', '장비 ID (INSTRUMENT · GAUGE 일 때 필수)'),
      const FSpec('memo', '메모'),
    ], submit: '기기에 저장', note: '통신이 없어도 저장됩니다. 연결되면 서버로 보냅니다.');
    if (f == null || !mounted) return;
    final measures = <String, num>{
      for (final k in ['width_mm', 'length_m', 'area_m2'])
        if (f[k] != null) k: f[k] as num,
    };
    await q.recordDefect(
      roundId: _rid!,
      zoneId: _zid!,
      typeCode: f['typeCode'],
      u: uv.dx,
      v: uv.dy,
      measures: measures,
      units: fldMeasureUnits,
      method: f['method'],
      equipmentId: f['equipmentId'],
      memo: f['memo'],
    );
    if (mounted) ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text('기기에 저장 — 전송 대기 ${q.pendingCount}건')));
  }

  @override
  Widget build(BuildContext context) {
    final q = context.watch<FldOfflineQueue>();
    final round = _rid == null ? null : q.rounds[_rid];
    final zones = asList(round?['zones']);
    final pins = q.entries.where((e) => e.op.eventType == 'DefectCreated' && e.roundId == _rid && e.op.payload['zoneId'] == _zid).toList();
    return PageScaffold(title: '현장조사 기록 (오프라인)', actions: [
      StatusBadge('전송 대기 ${q.pendingCount}', tone: q.pendingCount > 0 ? Tone.warn : Tone.ok),
      FilledButton.icon(
        key: const ValueKey('fld-sync'),
        onPressed: q.syncing ? null : _sync,
        icon: const Icon(Icons.sync),
        label: Text(q.syncing ? '전송 중…' : '지금 동기화'),
      ),
      OutlinedButton(onPressed: q.clearDone, child: const Text('반영된 항목 지우기')),
    ], children: [
      Banner2('기기 ID ${short(q.loaded ? q.deviceId : null, 13)} · 마지막 동기화 ${q.lastSyncAt == null ? '—' : fmtDateTime(q.lastSyncAt!.toIso8601String())}'
          '${q.lastResult == null ? '' : ' · ${q.lastResult}'}'),
      Section(
        title: '1. 회차를 기기에 저장 (온라인일 때)',
        child: Wrap(spacing: 12, runSpacing: 8, crossAxisAlignment: WrapCrossAlignment.center, children: [
          ProjectPicker(value: _pid, onChanged: (v) => setState(() => _pid = v)),
          if (_pid != null)
            Loader<List<Json>>(
              deps: [_pid],
              load: () => context.api.fld.rounds(_pid!),
              builder: (context, rounds, _) => Wrap(spacing: 8, children: [
                for (final r in rounds)
                  ActionChip(
                    label: Text('${r['roundNo']}회차 ${lbl(fldSurveyTypeLabel, r['surveyType'])} 저장'),
                    avatar: const Icon(Icons.download, size: 16),
                    onPressed: () async {
                      await q.cacheRound(r);
                      setState(() => _rid = '${r['id']}');
                    },
                  ),
                if (rounds.isEmpty) const Text('회차 없음'),
              ]),
            ),
        ]),
      ),
      Section(
        title: '2. 기기에 저장된 회차 · 구역 (오프라인에서도 선택 가능)',
        child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
          Wrap(spacing: 8, children: [
            for (final r in q.rounds.values)
              ChoiceChip(
                key: ValueKey('round-${r['id']}'),
                selected: '${r['id']}' == _rid,
                label: Text('${r['roundNo']}회차 · ${lbl(fldSurveyTypeLabel, r['surveyType'])}'),
                onSelected: (_) => setState(() {
                  _rid = '${r['id']}';
                  _zid = null;
                }),
              ),
            if (q.rounds.isEmpty) const Text('저장된 회차가 없습니다'),
          ]),
          const SizedBox(height: 8),
          Wrap(spacing: 8, children: [
            for (final z in zones)
              ChoiceChip(
                key: ValueKey('zone-${z['id']}'),
                selected: '${z['id']}' == _zid,
                label: Text('${z['zoneName']} · ${lbl(fldZoneStatusLabel, z['status'])}'),
                onSelected: (_) => setState(() => _zid = '${z['id']}'),
              ),
          ]),
        ]),
      ),
      if (_rid != null && _zid != null)
        Section(
          title: '3. 도면 위를 눌러 결함 핀 기록 (정규화 좌표 u, v)',
          child: AspectRatio(
            aspectRatio: 1.414,
            child: LayoutBuilder(
              builder: (context, c) => GestureDetector(
                key: const ValueKey('fld-sheet'),
                onTapUp: (d) => _pin(Offset(d.localPosition.dx / c.maxWidth, d.localPosition.dy / c.maxHeight)),
                child: CustomPaint(
                  size: Size(c.maxWidth, c.maxHeight),
                  painter: _SheetPainter(
                    pins: [
                      for (final e in pins) (_uv(e), '${e.op.payload['typeCode']}', e.op.status),
                    ],
                    scheme: Theme.of(context).colorScheme,
                  ),
                ),
              ),
            ),
          ),
        ),
      Section(
        title: '전송 큐 (${q.entries.length})',
        child: DataTableView<QueueEntry>(rows: q.entries.reversed.toList(), empty: '기록 없음', columns: [
          Col('이벤트', (e) => e.op.eventType),
          Col('결함', (e) => short(e.op.defectId)),
          Col('내용', (e) => e.op.eventType == 'DefectMeasured'
              ? '${e.op.payload['item']} = ${e.op.payload['value']} ${e.op.payload['unit']}'
              : e.op.eventType == 'DefectCreated'
                  ? '${e.op.payload['typeCode']} @ ${(e.op.payload['geomNorm'] as Map)['coords']}'
                  : '${e.op.payload['fields'] ?? ''}'),
          Col('HLC', (e) => e.op.hlc),
          Col('상태', (e) => e.op.status, cell: (e) => StatusBadge(e.op.status, tone: switch (e.op.status) {
                'ACCEPTED' || 'DUPLICATE' => Tone.ok,
                'CONFLICT' => Tone.warn,
                'REJECTED' => Tone.danger,
                _ => Tone.info,
              })),
          Col('서버 메시지', (e) => e.op.message ?? ''),
        ], actions: (e) => [
          if (e.op.status == 'REJECTED') TextButton(onPressed: () => q.drop(e.op.opId), child: const Text('버리기')),
        ]),
      ),
    ]);
  }
}

Offset _uv(QueueEntry e) {
  final coords = (e.op.payload['geomNorm'] as Map)['coords'] as List;
  return Offset((coords[0] as num).toDouble(), (coords[1] as num).toDouble());
}

class _SheetPainter extends CustomPainter {
  _SheetPainter({required this.pins, required this.scheme});
  final List<(Offset, String, String)> pins;
  final ColorScheme scheme;

  @override
  void paint(Canvas canvas, Size size) {
    final bg = Paint()..color = scheme.surfaceContainerHighest;
    canvas.drawRect(Offset.zero & size, bg);
    final grid = Paint()
      ..color = scheme.outlineVariant
      ..strokeWidth = 1;
    for (var i = 1; i < 10; i++) {
      canvas.drawLine(Offset(size.width * i / 10, 0), Offset(size.width * i / 10, size.height), grid);
      canvas.drawLine(Offset(0, size.height * i / 10), Offset(size.width, size.height * i / 10), grid);
    }
    final wall = Paint()
      ..color = scheme.outline
      ..strokeWidth = 3
      ..style = PaintingStyle.stroke;
    canvas.drawRect(Rect.fromLTWH(size.width * .05, size.height * .07, size.width * .9, size.height * .86), wall);
    for (final (uv, code, status) in pins) {
      final p = Offset(uv.dx * size.width, uv.dy * size.height);
      final color = status == 'PENDING' ? Colors.orange : (status == 'REJECTED' ? scheme.error : Colors.green);
      canvas.drawCircle(p, 9, Paint()..color = color);
      final tp = TextPainter(text: TextSpan(text: code, style: TextStyle(color: scheme.onSurface, fontSize: 11, fontWeight: FontWeight.bold)), textDirection: TextDirection.ltr)
        ..layout();
      tp.paint(canvas, p + const Offset(11, -7));
    }
  }

  @override
  bool shouldRepaint(covariant _SheetPainter old) => old.pins != pins || old.scheme != scheme;
}
