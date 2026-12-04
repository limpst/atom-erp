import 'dart:async';
import 'dart:typed_data';

import 'package:material_ui/material_ui.dart';
import 'package:provider/provider.dart';

import '../../api/fac_drawing_api.dart';
import '../../api/labels.dart';
import '../../l10n/l10n.dart';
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
    if (q.syncing) return;
    if (q.pendingCount == 0 && q.photoWaitingCount == 0 && q.rounds.isEmpty) {
      // 보낼 것은 없지만 "1. 회차를 기기에 저장" 목록을 못 읽었다면 다시 읽어 본다(연결이 돌아왔을 수 있다)
      _retryRounds();
      return;
    }
    _afterSync(await q.syncAll(context.api.fld));
  }

  Future<void> _sync() async {
    final q = context.read<FldOfflineQueue>();
    final m = ScaffoldMessenger.of(context);
    final r = await q.syncAll(context.api.fld);
    m.showSnackBar(SnackBar(content: Text(r.toString())));
    _afterSync(r);
  }

  /// 서버 회차 목록(1단계)을 읽다 실패했는지 — 실패한 채 연결이 돌아오면 다시 읽는다(Android 점검 2026-12-04 결함 E:
  /// 동기화가 성공해도 "Cannot reach the server" 상자가 남아 "다시 시도" 를 눌러야 했다)
  bool _roundsFailed = false;
  int _roundsEpoch = 0;

  void _afterSync(SyncOutcome r) {
    if (r.offline || r.error != null) return;
    _retryRounds();
  }

  void _retryRounds() {
    if (!mounted || !_roundsFailed || _pid == null) return;
    setState(() => _roundsEpoch++);
  }

  Future<List<Json>> _loadRounds(String projectId) async {
    try {
      final r = await context.api.fld.rounds(projectId);
      _roundsFailed = false;
      return r;
    } catch (_) {
      _roundsFailed = true;
      rethrow;
    }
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
    final t = context.l10n;
    final f = await formDialog(context, t.fldFieldPinTitle(uv.dx.toStringAsFixed(3), uv.dy.toStringAsFixed(3)), [
      FSpec('typeCode', t.fldFieldType, kind: FKind.select, options: fldDefectTypes, initial: 'CRK'),
      FSpec('width_mm', t.fldFieldWidth, kind: FKind.number, hint: t.fldFieldWidthHint),
      FSpec('length_m', t.fldFieldLength, kind: FKind.number, hint: t.fldFieldLengthHint),
      FSpec('area_m2', t.fldFieldArea, kind: FKind.number),
      FSpec('method', t.fldFieldMethod, kind: FKind.select, options: {for (final m in fldMeasureMethods) m: m}, initial: 'VISUAL'),
      FSpec('equipmentId', t.fldFieldEquipment),
      FSpec('memo', t.fldFieldMemo),
    ], submit: t.fldFieldSaveDevice, note: t.fldFieldSaveNote);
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
    if (mounted) ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(t.fldFieldSaved(q.pendingCount))));
  }

  Future<void> _photo(String defectId, {required bool camera}) async {
    final q = context.read<FldOfflineQueue>();
    final m = ScaffoldMessenger.of(context);
    final t = context.l10n;
    final picked = await widget.photoPicker(camera: camera);
    if (picked == null || !mounted) return;
    try {
      final p = await q.addPhoto(roundId: _rid!, defectId: defectId, bytes: picked.bytes, name: picked.name);
      m.showSnackBar(SnackBar(content: Text(t.fldFieldPhotoSaved(p.mimeType, fmtBytes(p.sizeBytes), q.photoWaitingCount))));
    } on ArgumentError catch (e) {
      m.showSnackBar(SnackBar(backgroundColor: const Color(0xFFB71C1C), content: Text('${e.message}', style: const TextStyle(color: Colors.white)))); // 대비 4.5:1
    }
  }

  List<_DefectRow> _rows(FldOfflineQueue q, AppLocalizations t) {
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
        state: d.mine ? t.fldFieldStateMine : t.fldFieldStateOther(short(d.deviceId, 6)),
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
    final t = context.l10n;
    final round = _rid == null ? null : q.rounds[_rid];
    final zones = asList(round?['zones']);
    final zone = _zone(q);
    final sheet = asJson(zone?['sheet']);
    final w = (sheet['widthPx'] as num?)?.toDouble(), h = (sheet['heightPx'] as num?)?.toDouble();
    final aspect = _sheet != null && w != null && h != null && w > 0 && h > 0 ? w / h : 1.414;
    final rows = _rows(q, t);
    final pull = _rid == null ? null : q.pulls[_rid];
    final roundPhotos = q.photos.where((p) => p.roundId == _rid).toList().reversed.toList();
    return PageScaffold(title: t.fldFieldTitle, actions: [
      StatusBadge(t.fldFieldPendingBadge(q.pendingCount), tone: q.pendingCount > 0 ? Tone.warn : Tone.ok),
      StatusBadge(t.fldFieldPhotoBadge(q.photoWaitingCount), tone: q.photoWaitingCount > 0 ? Tone.warn : Tone.ok),
      FilledButton.icon(
        key: const ValueKey('fld-sync'),
        onPressed: q.syncing ? null : _sync,
        icon: const Icon(Icons.sync),
        label: Text(q.syncing ? t.fldFieldSyncing : t.fldFieldSyncNow),
      ),
      OutlinedButton(onPressed: q.clearDone, child: Text(t.fldFieldClearDone)),
    ], children: [
      Banner2(t.fldFieldDeviceLine(short(q.loaded ? q.deviceId : null, 13), q.lastSyncAt == null ? '—' : fmtDateTime(q.lastSyncAt!.toIso8601String())) +
          (q.lastResult == null ? '' : ' · ${q.lastResult}')),
      Section(
        title: t.fldFieldStep1,
        child: Wrap(spacing: 12, runSpacing: 8, crossAxisAlignment: WrapCrossAlignment.center, children: [
          ProjectPicker(value: _pid, onChanged: (v) => setState(() => _pid = v)),
          if (_pid != null)
            Loader<List<Json>>(
              deps: [_pid, _roundsEpoch],
              load: () => _loadRounds(_pid!),
              builder: (context, rounds, _) => Wrap(spacing: 8, children: [
                for (final r in rounds)
                  ActionChip(
                    key: ValueKey('round-save-${r['id']}'),
                    label: Text(t.fldFieldSaveRound('${r['roundNo']}', lbl(fldSurveyTypeLabel, r['surveyType']))),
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
                      m.showSnackBar(SnackBar(content: Text(t.fldFieldRoundSaved('${r['roundNo']}', n))));
                    },
                  ),
                if (rounds.isEmpty) Text(t.fldFieldNoRounds),
              ]),
            ),
        ]),
      ),
      Section(
        title: t.fldFieldStep2,
        child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
          Wrap(spacing: 8, children: [
            for (final r in q.rounds.values)
              ChoiceChip(
                key: ValueKey('round-${r['id']}'),
                selected: '${r['id']}' == _rid,
                label: Text(t.fldFieldRoundChip('${r['roundNo']}', lbl(fldSurveyTypeLabel, r['surveyType']))),
                onSelected: (_) => setState(() {
                  _rid = '${r['id']}';
                  _zid = null;
                  _sheetKey = null;
                  _sheet = null;
                }),
              ),
            if (q.rounds.isEmpty) Text(t.fldFieldNoSavedRounds),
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
              child: Text(t.fldFieldPullLine('${pull.lastSeq}', pull.pulledAt == null ? t.fldFieldNotPulled : fmtDateTime(pull.pulledAt!.toIso8601String()),
                      pull.openConflicts) +
                  (pull.pendingVisibility ? ' · ${t.fldFieldPullLater}' : '')),
            ),
        ]),
      ),
      if (_rid != null && _zid != null)
        Section(
          title: t.fldFieldStep3 + (sheet['title'] == null ? '' : ' — ${sheet['title']} v${sheet['versionNo'] ?? '?'}'),
          child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
            if (sheet['sheetId'] != null && _sheet == null)
              Padding(padding: const EdgeInsets.only(bottom: 8), child: Text(t.fldFieldNoSheetImage)),
            SheetView(
              key: ValueKey('sheet-$_zid-$_sheetKey'),
              tapKey: const ValueKey('fld-sheet'),
              image: _sheet,
              aspectRatio: aspect,
              pins: [for (final r in rows) if (r.uv != null) SheetPin(r.uv!, r.label, r.color, id: r.defectId, semanticLabel: '${r.label} · ${r.state}')],
              onTap: _pin,
            ),
            const SizedBox(height: 6),
            Wrap(spacing: 12, children: [
              _Legend(Colors.orange, t.fldFieldLegendPending),
              _Legend(Colors.green, t.fldFieldStateMine),
              _Legend(Colors.blue, t.fldFieldLegendOther),
              _Legend(Colors.amber, t.fldFieldLegendConflict),
              _Legend(Colors.red, t.fldFieldLegendRejected),
            ]),
          ]),
        ),
      if (_rid != null && _zid != null)
        Section(
          title: t.fldFieldStep4(rows.length),
          child: DataTableView<_DefectRow>(
            rows: rows,
            empty: t.fldFieldNoDefects,
            columns: [
              Col(t.fldAdmColDefect, (r) => r.label),
              Col(t.fldAdmColStatus, (r) => r.state),
              Col(t.fldFieldColUv, (r) => r.uv == null ? '—' : '${r.uv!.dx.toStringAsFixed(3)}, ${r.uv!.dy.toStringAsFixed(3)}'),
              Col(t.fldFieldColMeasures, (r) => r.measures),
              Col(t.fldFieldColPhotos, (r) => r.photos, numeric: true),
            ],
            actions: (r) => [
              IconButton(
                  key: ValueKey('photo-camera-${r.defectId}'),
                  tooltip: t.fldFieldCamera,
                  onPressed: () => _photo(r.defectId, camera: true),
                  icon: const Icon(Icons.photo_camera)),
              IconButton(
                  key: ValueKey('photo-gallery-${r.defectId}'),
                  tooltip: t.fldFieldGallery,
                  onPressed: () => _photo(r.defectId, camera: false),
                  icon: const Icon(Icons.photo_library)),
            ],
          ),
        ),
      if (_rid != null)
        Section(
          title: t.fldFieldPhotosTitle(roundPhotos.length),
          actions: [OutlinedButton(onPressed: q.clearVerifiedPhotos, child: Text(t.fldFieldClearVerified))],
          child: DataTableView<PhotoEntry>(rows: roundPhotos, empty: t.fldAdmNoPhotos, columns: [
            Col(t.fldFieldColPhoto, (p) => p.name ?? short(p.photoId)),
            Col(t.fldAdmColDefect, (p) => short(p.defectId)),
            Col(t.fldFieldColFormat, (p) => '${p.mimeType} ${fmtBytes(p.sizeBytes)}'),
            Col(t.fldFieldColProgress, (p) => p.progress, text: (p) => '${(p.progress * 100).round()}% (${fmtBytes(p.offset)})', numeric: true),
            Col(t.fldAdmColStatus, (p) => p.status, cell: (p) => StatusBadge(p.status, tone: switch (p.status) {
                  'VERIFIED' => Tone.ok,
                  'REJECTED' => Tone.danger,
                  'UPLOADING' => Tone.info,
                  _ => Tone.warn,
                })),
            Col('SHA-256', (p) => short(p.sha256, 12)),
            Col(t.fldFieldColMessage, (p) => p.message ?? ''),
          ], actions: (p) => [
            if (p.status == 'REJECTED') TextButton(onPressed: () => q.retryPhoto(p.photoId), child: Text(t.fldFieldRetry)),
          ]),
        ),
      Section(
        title: t.fldFieldQueueTitle(q.entries.length),
        child: DataTableView<QueueEntry>(rows: q.entries.reversed.toList(), empty: t.fldFieldNoEntries, columns: [
          Col(t.fldFieldColEvent, (e) => e.op.eventType),
          Col(t.fldAdmColDefect, (e) => short(e.op.defectId)),
          Col(t.fldFieldColContent, (e) => switch (e.op.eventType) {
                'DefectMeasured' => '${e.op.payload['item']} = ${e.op.payload['value']} ${e.op.payload['unit']}',
                'DefectCreated' => '${e.op.payload['typeCode']} @ ${(e.op.payload['geomNorm'] as Map)['coords']}',
                'PhotoAttached' => t.fldFieldPhotoContent(short(e.op.payload['photoId']), fmtBytes((e.op.payload['sizeBytes'] as num?)?.toInt() ?? 0)),
                _ => '${e.op.payload['fields'] ?? ''}',
              }),
          Col('HLC', (e) => e.op.hlc),
          Col(t.fldAdmColStatus, (e) => e.op.status, cell: (e) => StatusBadge(e.op.status, tone: switch (e.op.status) {
                'ACCEPTED' || 'DUPLICATE' => Tone.ok,
                'CONFLICT' => Tone.warn,
                'REJECTED' => Tone.danger,
                _ => Tone.info,
              })),
          Col(t.fldFieldColServerMessage, (e) => e.op.message ?? ''),
        ], actions: (e) => [
          if (e.op.status == 'REJECTED') TextButton(onPressed: () => q.drop(e.op.opId), child: Text(t.fldFieldDrop)),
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
        Flexible(child: Text(text)), // 좁은 화면(320 px) · 긴 번역문에서 줄바꿈
      ]);
}
