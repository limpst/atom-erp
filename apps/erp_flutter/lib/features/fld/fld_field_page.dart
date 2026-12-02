import 'dart:async';
import 'dart:typed_data';

import 'package:material_ui/material_ui.dart';
import 'package:provider/provider.dart';

import '../../api/fac_drawing_api.dart';
import '../../api/labels.dart';
import '../../widgets/common.dart';
import '../../widgets/data_table_view.dart';
import '../../widgets/loader.dart';
import '../../widgets/pickers.dart';
import 'offline_queue.dart';
import 'photo_picker.dart';
import 'photo_queue.dart';
import 'sheet_view.dart';

/// 현장조사 기록 (오프라인 우선) — 태블릿 · Android 현장 화면.
/// 1) 온라인일 때 회차를 기기에 저장(구역 도면 그림도) → 2) 도면 위를 눌러 결함 핀 · 균열폭/길이 → 로컬 큐
/// 3) 결함마다 사진(카메라 · 갤러리) → 원본은 기기에, 연결은 PhotoAttached op
/// 4) 연결되면 "지금 동기화"(또는 30초마다 자동) — push(opId 멱등) → 사진 이어 올리기(tus) → pull(다른 기기 변경)
class FldFieldPage extends StatefulWidget {
  const FldFieldPage({super.key, this.autoSyncEvery = const Duration(seconds: 30), this.photoPicker = pickPhotoWithImagePicker});
  final Duration autoSyncEvery;
  final PhotoPicker photoPicker;
  @override
  State<FldFieldPage> createState() => _FldFieldPageState();
}

/// 이 구역의 결함 1건(화면용) — 서버 기준(pull · 내 ACCEPTED) 또는 아직 서버에 없는 로컬 기록
class _DefectRow {
  _DefectRow({required this.defectId, required this.label, required this.state, required this.uv, required this.color, required this.photos, this.measures = ''});
  final String defectId, label, state, measures;
  final Offset? uv;
  final Color color;
  final int photos;
}

class _FldFieldPageState extends State<FldFieldPage> {
  String? _pid, _rid, _zid;
  Timer? _timer;
  Uint8List? _sheet;
  String? _sheetKey;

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
    if (!mounted) return;
    final q = context.read<FldOfflineQueue>();
    if (q.syncing || (q.pendingCount == 0 && q.photoWaitingCount == 0 && q.rounds.isEmpty)) return;
    await q.syncAll(context.api.fld);
  }

  Future<void> _sync() async {
    final q = context.read<FldOfflineQueue>();
    final m = ScaffoldMessenger.of(context);
    final r = await q.syncAll(context.api.fld);
    m.showSnackBar(SnackBar(content: Text(r.toString())));
  }

  Json? _zone(FldOfflineQueue q) =>
      _rid == null || _zid == null ? null : asList(q.rounds[_rid]?['zones']).where((z) => '${z['id']}' == _zid).firstOrNull;

  Future<void> _selectZone(FldOfflineQueue q, String zoneId) async {
    setState(() => _zid = zoneId);
    final z = _zone(q);
    final sheet = asJson(z?['sheet']);
    final key = sheet['sheetId'] == null ? null : FldOfflineQueue.sheetBlobKey(sheet);
    if (key == _sheetKey) return;
    final bytes = z == null ? null : await q.sheetImage(z);
    if (!mounted || _zid != zoneId) return;
    setState(() {
      _sheet = bytes;
      _sheetKey = key;
    });
  }

  Future<void> _pin(Offset uv) async {
    final q = context.read<FldOfflineQueue>();
    final sheet = asJson(_zone(q)?['sheet']);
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
      sheetId: sheet['sheetId'] as String?,
      sheetVersion: (sheet['versionNo'] as num?)?.toInt(),
    );
    if (mounted) ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text('기기에 저장 — 전송 대기 ${q.pendingCount}건')));
  }

  Future<void> _photo(String defectId, {required bool camera}) async {
    final q = context.read<FldOfflineQueue>();
    final m = ScaffoldMessenger.of(context);
    final picked = await widget.photoPicker(camera: camera);
    if (picked == null || !mounted) return;
    try {
      final p = await q.addPhoto(roundId: _rid!, defectId: defectId, bytes: picked.bytes, name: picked.name);
      m.showSnackBar(SnackBar(content: Text('사진 기기에 저장 — ${p.mimeType} ${fmtBytes(p.sizeBytes)} · 업로드 대기 ${q.photoWaitingCount}장')));
    } on ArgumentError catch (e) {
      m.showSnackBar(SnackBar(backgroundColor: const Color(0xFFB71C1C), content: Text('${e.message}', style: const TextStyle(color: Colors.white)))); // 대비 4.5:1
    }
  }

  List<_DefectRow> _rows(FldOfflineQueue q) {
    if (_rid == null || _zid == null) return const [];
    final pull = q.pulls[_rid];
    final out = <_DefectRow>[];
    final seen = <String>{};
    int photosOf(String id) => q.photos.where((p) => p.defectId == id).length;
    for (final d in pull?.visible(_zid) ?? const <Never>[]) {
      seen.add(d.defectId);
      final uv = d.uv!;
      out.add(_DefectRow(
        defectId: d.defectId,
        label: d.code ?? d.typeCode ?? '?',
        state: d.mine ? '서버 반영(이 기기)' : '서버 반영(다른 기기 ${short(d.deviceId, 6)})',
        uv: Offset(uv.$1, uv.$2),
        color: d.mine ? Colors.green : Colors.blue,
        photos: photosOf(d.defectId) + d.photos.where((p) => !q.photos.any((x) => x.photoId == p)).length,
        measures: [for (final k in ['width_mm', 'length_m', 'area_m2']) if (d.attrs[k] != null) '$k ${d.attrs[k]}'].join(' · '),
      ));
    }
    for (final e in q.entries.where((e) => e.op.eventType == 'DefectCreated' && e.roundId == _rid && e.op.payload['zoneId'] == _zid)) {
      if (seen.contains(e.op.defectId)) continue;
      final c = (e.op.payload['geomNorm'] as Map)['coords'] as List;
      out.add(_DefectRow(
        defectId: e.op.defectId,
        label: '${e.op.payload['typeCode']}',
        state: e.op.status,
        uv: Offset((c[0] as num).toDouble(), (c[1] as num).toDouble()),
        color: switch (e.op.status) {
          'REJECTED' => Colors.red,
          'CONFLICT' => Colors.amber.shade800,
          'ACCEPTED' || 'DUPLICATE' => Colors.green,
          _ => Colors.orange,
        },
        photos: photosOf(e.op.defectId),
        measures: q.entries
            .where((x) => x.op.defectId == e.op.defectId && x.op.eventType == 'DefectMeasured')
            .map((x) => '${x.op.payload['item']} ${x.op.payload['value']}')
            .join(' · '),
      ));
    }
    return out;
  }

  @override
  Widget build(BuildContext context) {
    final q = context.watch<FldOfflineQueue>();
    final round = _rid == null ? null : q.rounds[_rid];
    final zones = asList(round?['zones']);
    final zone = _zone(q);
    final sheet = asJson(zone?['sheet']);
    final w = (sheet['widthPx'] as num?)?.toDouble(), h = (sheet['heightPx'] as num?)?.toDouble();
    final aspect = _sheet != null && w != null && h != null && w > 0 && h > 0 ? w / h : 1.414;
    final rows = _rows(q);
    final pull = _rid == null ? null : q.pulls[_rid];
    final roundPhotos = q.photos.where((p) => p.roundId == _rid).toList().reversed.toList();
    return PageScaffold(title: '현장조사 기록 (오프라인)', actions: [
      StatusBadge('전송 대기 ${q.pendingCount}', tone: q.pendingCount > 0 ? Tone.warn : Tone.ok),
      StatusBadge('사진 대기 ${q.photoWaitingCount}', tone: q.photoWaitingCount > 0 ? Tone.warn : Tone.ok),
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
        title: '1. 회차를 기기에 저장 (온라인일 때 · 구역 도면 그림 포함)',
        child: Wrap(spacing: 12, runSpacing: 8, crossAxisAlignment: WrapCrossAlignment.center, children: [
          ProjectPicker(value: _pid, onChanged: (v) => setState(() => _pid = v)),
          if (_pid != null)
            Loader<List<Json>>(
              deps: [_pid],
              load: () => context.api.fld.rounds(_pid!),
              builder: (context, rounds, _) => Wrap(spacing: 8, children: [
                for (final r in rounds)
                  ActionChip(
                    key: ValueKey('round-save-${r['id']}'),
                    label: Text('${r['roundNo']}회차 ${lbl(fldSurveyTypeLabel, r['surveyType'])} 저장'),
                    avatar: const Icon(Icons.download, size: 16),
                    onPressed: () async {
                      final m = ScaffoldMessenger.of(context);
                      final n = await q.cacheRound(r, drawings: FacDrawingApi(context.api.client));
                      setState(() {
                        _rid = '${r['id']}';
                        _zid = null;
                        _sheetKey = null;
                        _sheet = null;
                      });
                      m.showSnackBar(SnackBar(content: Text('${r['roundNo']}회차 기기에 저장 · 도면 그림 $n장')));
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
                  _sheetKey = null;
                  _sheet = null;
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
                avatar: z['sheet'] == null ? null : const Icon(Icons.map_outlined, size: 16),
                label: Text('${z['zoneName']} · ${lbl(fldZoneStatusLabel, z['status'])}'),
                onSelected: (_) => _selectZone(q, '${z['id']}'),
              ),
          ]),
          if (pull != null)
            Padding(
              padding: const EdgeInsets.only(top: 8),
              child: Text(
                  '받기(pull): 서버 seq ${pull.lastSeq}까지 · ${pull.pulledAt == null ? '아직 안 받음' : fmtDateTime(pull.pulledAt!.toIso8601String())}'
                  ' · 열린 충돌 ${pull.openConflicts}${pull.pendingVisibility ? ' · 방금 들어온 변경은 잠시 뒤 다시 받기' : ''}'),
            ),
        ]),
      ),
      if (_rid != null && _zid != null)
        Section(
          title: '3. 도면 위를 눌러 결함 핀 기록 (도면 기준 정규화 좌표 u, v)'
              '${sheet['title'] == null ? '' : ' — ${sheet['title']} v${sheet['versionNo'] ?? '?'}'}',
          child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
            if (sheet['sheetId'] != null && _sheet == null)
              const Padding(
                  padding: EdgeInsets.only(bottom: 8),
                  child: Text('이 구역의 도면 그림이 기기에 없습니다 — 온라인일 때 1번에서 회차를 다시 저장하세요(지금은 격자).')),
            SheetView(
              key: ValueKey('sheet-$_zid-$_sheetKey'),
              tapKey: const ValueKey('fld-sheet'),
              image: _sheet,
              aspectRatio: aspect,
              pins: [for (final r in rows) if (r.uv != null) SheetPin(r.uv!, r.label, r.color, id: r.defectId, semanticLabel: '${r.label} · ${r.state}')],
              onTap: _pin,
            ),
            const SizedBox(height: 6),
            const Wrap(spacing: 12, children: [
              _Legend(Colors.orange, '전송 대기'),
              _Legend(Colors.green, '서버 반영(이 기기)'),
              _Legend(Colors.blue, '다른 기기'),
              _Legend(Colors.amber, '충돌'),
              _Legend(Colors.red, '거부'),
            ]),
          ]),
        ),
      if (_rid != null && _zid != null)
        Section(
          title: '4. 이 구역 결함 (${rows.length}) — 사진 찍기 · 고르기',
          child: DataTableView<_DefectRow>(
            rows: rows,
            empty: '결함 없음 — 도면을 눌러 기록하세요',
            columns: [
              Col('결함', (r) => r.label),
              Col('상태', (r) => r.state),
              Col('위치 u,v', (r) => r.uv == null ? '—' : '${r.uv!.dx.toStringAsFixed(3)}, ${r.uv!.dy.toStringAsFixed(3)}'),
              Col('측정', (r) => r.measures),
              Col('사진', (r) => r.photos, numeric: true),
            ],
            actions: (r) => [
              IconButton(
                  key: ValueKey('photo-camera-${r.defectId}'),
                  tooltip: '카메라로 찍기',
                  onPressed: () => _photo(r.defectId, camera: true),
                  icon: const Icon(Icons.photo_camera)),
              IconButton(
                  key: ValueKey('photo-gallery-${r.defectId}'),
                  tooltip: '갤러리 · 파일에서 고르기',
                  onPressed: () => _photo(r.defectId, camera: false),
                  icon: const Icon(Icons.photo_library)),
            ],
          ),
        ),
      if (_rid != null)
        Section(
          title: '사진 업로드 (${roundPhotos.length}) — 끊기면 다음 동기화가 서버 offset 부터 이어 올림',
          actions: [OutlinedButton(onPressed: q.clearVerifiedPhotos, child: const Text('검증 끝난 사진 지우기'))],
          child: DataTableView<PhotoEntry>(rows: roundPhotos, empty: '사진 없음', columns: [
            Col('사진', (p) => p.name ?? short(p.photoId)),
            Col('결함', (p) => short(p.defectId)),
            Col('형식 · 크기', (p) => '${p.mimeType} ${fmtBytes(p.sizeBytes)}'),
            Col('진행', (p) => p.progress, text: (p) => '${(p.progress * 100).round()}% (${fmtBytes(p.offset)})', numeric: true),
            Col('상태', (p) => p.status, cell: (p) => StatusBadge(p.status, tone: switch (p.status) {
                  'VERIFIED' => Tone.ok,
                  'REJECTED' => Tone.danger,
                  'UPLOADING' => Tone.info,
                  _ => Tone.warn,
                })),
            Col('SHA-256', (p) => short(p.sha256, 12)),
            Col('메시지', (p) => p.message ?? ''),
          ], actions: (p) => [
            if (p.status == 'REJECTED') TextButton(onPressed: () => q.retryPhoto(p.photoId), child: const Text('다시 올리기')),
          ]),
        ),
      Section(
        title: '전송 큐 (${q.entries.length})',
        child: DataTableView<QueueEntry>(rows: q.entries.reversed.toList(), empty: '기록 없음', columns: [
          Col('이벤트', (e) => e.op.eventType),
          Col('결함', (e) => short(e.op.defectId)),
          Col('내용', (e) => switch (e.op.eventType) {
                'DefectMeasured' => '${e.op.payload['item']} = ${e.op.payload['value']} ${e.op.payload['unit']}',
                'DefectCreated' => '${e.op.payload['typeCode']} @ ${(e.op.payload['geomNorm'] as Map)['coords']}',
                'PhotoAttached' => '사진 ${short(e.op.payload['photoId'])} ${fmtBytes((e.op.payload['sizeBytes'] as num?)?.toInt() ?? 0)}',
                _ => '${e.op.payload['fields'] ?? ''}',
              }),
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

/// 바이트 → "1.2 MB"
String fmtBytes(int n) => n >= 1024 * 1024
    ? '${(n / 1024 / 1024).toStringAsFixed(1)} MB'
    : n >= 1024
        ? '${(n / 1024).toStringAsFixed(0)} KB'
        : '$n B';

class _Legend extends StatelessWidget {
  const _Legend(this.color, this.text);
  final Color color;
  final String text;
  @override
  Widget build(BuildContext context) => Row(mainAxisSize: MainAxisSize.min, children: [
        Container(width: 12, height: 12, decoration: BoxDecoration(color: color, shape: BoxShape.circle)),
        const SizedBox(width: 4),
        Text(text),
      ]);
}
