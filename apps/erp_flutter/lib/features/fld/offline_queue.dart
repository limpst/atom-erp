import 'dart:convert';

import 'package:crypto/crypto.dart';
import 'package:flutter/foundation.dart';
import 'package:uuid/uuid.dart';

import '../../api/fac_drawing_api.dart';
import '../../api/fld_api.dart';
import '../../api/http_client.dart';
import '../../app/storage.dart';
import '../../l10n/app_locale.dart';
import 'blob_store.dart';
import 'fld_projection.dart';
import 'photo_queue.dart';

class QueueEntry {
  QueueEntry(this.roundId, this.op);
  final String roundId;
  final FldOp op;
  Json toJson() => {'roundId': roundId, 'op': op.toJson()};
  factory QueueEntry.fromJson(Json j) => QueueEntry(j['roundId'] as String, FldOp.fromJson(asJson(j['op'])));
}

class SyncOutcome {
  SyncOutcome({
    this.sent = 0,
    this.accepted = 0,
    this.conflicts = 0,
    this.rejected = 0,
    this.offline = false,
    this.error,
    this.photosVerified = 0,
    this.photosWaiting = 0,
    this.photosRejected = 0,
    this.pulled,
  });
  final int sent, accepted, conflicts, rejected;
  final bool offline;
  final String? error;

  /// 사진: 이번에 검증 끝 · 아직 대기(오프라인 · 다음에 이어 올림) · 서버 거부
  final int photosVerified, photosWaiting, photosRejected;

  /// pull 로 받은 다른 기기 이벤트 수(pull 을 안 했으면 null)
  final int? pulled;

  SyncOutcome copyWith({int? pulled, bool? offline}) => SyncOutcome(
      sent: sent,
      accepted: accepted,
      conflicts: conflicts,
      rejected: rejected,
      offline: offline ?? this.offline,
      error: error,
      photosVerified: photosVerified,
      photosWaiting: photosWaiting,
      photosRejected: photosRejected,
      pulled: pulled ?? this.pulled);

  /// 한 줄 결과(현재 화면 언어 — AppLocale). 화면 띠 · SnackBar · lastResult 에 쓴다
  @override
  String toString() {
    final t = AppLocale.strings;
    final photo = photosVerified + photosWaiting + photosRejected == 0
        ? ''
        : ' · ${t.fldQPhotoPart(photosVerified, photosWaiting)}${photosRejected > 0 ? ' · ${t.fldQPhotoRejected(photosRejected)}' : ''}';
    final pull = pulled == null ? '' : ' · ${t.fldQPulled(pulled!)}';
    return offline
        ? '${t.fldQOffline}$photo'
        : error != null
            ? t.fldQSendFailed('$error')
            : '${t.fldQSummary(sent, accepted, conflicts, rejected)}$photo$pull';
  }
}

/// FLD 현장조사 오프라인 큐.
/// 결함 기록 → 로컬 저장(op 목록) → 온라인 때 POST /fld/sync/push 로 한꺼번에 전송.
/// opId 가 멱등 키라 같은 묶음을 여러 번 보내도 서버는 한 번만 저장한다(DUPLICATE 로 응답).
/// 사진(2026-12-03): 원본은 [blobs] 에, 결함 연결은 PhotoAttached op, 전송은 tus 이어 올리기([uploadPhoto]).
/// 받기(2026-12-03): GET /fld/sync/pull(change token) → [pulls] 회차별 서버 기준 결함 상태.
class FldOfflineQueue extends ChangeNotifier {
  FldOfflineQueue({
    required this.store,
    String? deviceId,
    HlcClock? clock,
    String Function()? idGen,
    this.blobStore,
    this.chunkBytes = kDefaultChunkBytes,
  })  : _deviceId = deviceId,
        _clock = clock,
        _idGen = idGen ?? (() => const Uuid().v4());

  static const kQueue = 'atom-erp.fld.queue.v1';
  static const kDevice = 'atom-erp.fld.device-id';
  static const kRounds = 'atom-erp.fld.rounds-cache.v1';
  static const kPhotos = 'atom-erp.fld.photos.v1';
  static const kPull = 'atom-erp.fld.pull.v1';

  /// "마지막 동기화" 시각(UTC ISO-8601). 앱을 다시 켜도 화면 띠에 남게 기기에 둔다(Android 점검 2026-12-04 결함 E)
  static const kLastSync = 'atom-erp.fld.last-sync.v1';

  final KeyValueStore store;
  final String Function() _idGen;
  final int chunkBytes;
  String? _deviceId;
  HlcClock? _clock;

  /// 사진 원본 · 도면 그림 저장소 지정(시험 = MemoryBlobStore). null 이면 [blobs] 가 플랫폼 저장소를 연다
  BlobStore? blobStore;
  final List<QueueEntry> entries = [];

  /// 사진 업로드 대기열(원본 바이트는 [blobs] 에)
  final List<PhotoEntry> photos = [];

  /// 회차별 pull 커서 · 서버 기준 결함 상태
  final Map<String, RoundPullState> pulls = {};

  /// 회차 캐시(roundId → 회차 JSON: zones 포함) — 오프라인에서도 구역을 고를 수 있게
  final Map<String, Json> rounds = {};
  bool loaded = false;
  bool syncing = false;

  /// 서버에 실제로 닿아 끝난 마지막 동기화 시각(기기 저장 [kLastSync]). 오프라인 시도는 바꾸지 않는다
  DateTime? lastSyncAt;
  String? lastResult;

  String get deviceId => _deviceId!;
  int get pendingCount => entries.where((e) => e.op.pending).length;
  int get photoWaitingCount => photos.where((p) => p.waiting).length;

  /// 사진 원본 · 도면 그림 저장소(기본 = 플랫폼 저장소, 처음 쓸 때 연다)
  BlobStore get blobs => blobStore ??= BlobStore.platform();

  RoundPullState pullState(String roundId) => pulls.putIfAbsent(roundId, () => RoundPullState(roundId));

  Future<void> load() async {
    final saved = await store.read(kDevice);
    _deviceId ??= saved ?? _idGen();
    // 기기 ID 는 한 번 정하면 계속 같은 값(서버가 기기별로 HLC · 충돌을 본다)
    if (saved != _deviceId) await store.write(kDevice, _deviceId!);
    _clock ??= HlcClock(_deviceId!);
    entries
      ..clear()
      ..addAll(_decodeList(await store.read(kQueue)).map(QueueEntry.fromJson));
    for (final e in entries) {
      _clock!.observe(e.op.hlc);
    }
    final rc = await store.read(kRounds);
    if (rc != null) {
      rounds
        ..clear()
        ..addAll(asJson(jsonDecode(rc)).map((k, v) => MapEntry(k, asJson(v))));
    }
    photos
      ..clear()
      ..addAll(_decodeList(await store.read(kPhotos)).map(PhotoEntry.fromJson));
    pulls.clear();
    for (final j in _decodeList(await store.read(kPull))) {
      final st = RoundPullState.fromJson(j);
      pulls[st.roundId] = st;
    }
    final ls = await store.read(kLastSync);
    lastSyncAt = ls == null ? null : DateTime.tryParse(ls)?.toLocal();
    loaded = true;
    notifyListeners();
  }

  /// 동기화가 서버에 닿아 끝났다 — 시각을 남기고 기기에 저장
  Future<void> _markSynced() async {
    lastSyncAt = DateTime.now();
    await store.write(kLastSync, lastSyncAt!.toUtc().toIso8601String());
  }

  static List<Json> _decodeList(String? s) {
    if (s == null || s.isEmpty) return [];
    try {
      return asList(jsonDecode(s));
    } catch (_) {
      return [];
    }
  }

  Future<void> _save() async {
    await store.write(kQueue, jsonEncode(entries.map((e) => e.toJson()).toList()));
    notifyListeners();
  }

  Future<void> _savePhotos() async {
    await store.write(kPhotos, jsonEncode(photos.map((e) => e.toJson()).toList()));
    notifyListeners();
  }

  Future<void> _savePulls() async {
    await store.write(kPull, jsonEncode(pulls.values.map((e) => e.toJson()).toList()));
    notifyListeners();
  }

  /// 회차를 기기에 저장. [drawings] 를 주면 구역 도면 시트 그림도 받아 둔다(오프라인에서도 도면 위에 핀).
  /// 그림을 못 받으면 회차 저장은 그대로 하고 그 구역은 격자로 그린다. 반환 = 기기에 있는 도면 수.
  Future<int> cacheRound(Json round, {FacDrawingApi? drawings}) async {
    rounds['${round['id']}'] = round;
    await store.write(kRounds, jsonEncode(rounds));
    notifyListeners();
    if (drawings == null) return 0;
    var n = 0;
    for (final z in asList(round['zones'])) {
      final sheet = asJson(z['sheet']);
      if (sheet['sheetId'] == null || sheet['imagePath'] == null) continue;
      final key = sheetBlobKey(sheet);
      if (await blobs.get(key) != null) {
        n++;
        continue;
      }
      try {
        final img = await drawings.image('${sheet['sheetId']}');
        if (img.bytes.isEmpty) continue;
        await blobs.put(key, img.bytes);
        n++;
      } on ProblemError {
        // 권한 · 네트워크 — 다음 저장 때 다시
      }
    }
    notifyListeners();
    return n;
  }

  /// 도면 시트 그림의 기기 저장 키(판이 바뀌면 sha256 이 달라 새로 받는다)
  static String sheetBlobKey(Json sheet) => 'sheet-${sheet['sheetId']}-${sheet['sha256'] ?? sheet['versionNo']}';

  /// 구역의 도면 그림(기기에 저장된 것). 없으면 null → 격자
  Future<Uint8List?> sheetImage(Json zone) async {
    final sheet = asJson(zone['sheet']);
    if (sheet['sheetId'] == null) return null;
    try {
      return await blobs.get(sheetBlobKey(sheet));
    } catch (_) {
      return null;
    }
  }

  /// 도면 위 핀(정규화 좌표 u,v ∈ [0,1]) 으로 결함 1건 기록: DefectCreated + 측정값마다 DefectMeasured (+ 메모)
  Future<String> recordDefect({
    required String roundId,
    required String zoneId,
    required String typeCode,
    required double u,
    required double v,
    Map<String, num> measures = const {},
    Map<String, String> units = const {},
    String method = 'VISUAL',
    String? equipmentId,
    String? memo,
    String? locationNodeId,
    String? sheetId,
    int? sheetVersion,
    DateTime? at,
  }) async {
    final defectId = _idGen();
    final when = (at ?? DateTime.now()).toUtc().toIso8601String();
    void add(String type, Json payload) =>
        entries.add(QueueEntry(roundId, FldOp(opId: _idGen(), defectId: defectId, eventType: type, hlc: _clock!.next(), payload: payload)));
    add('DefectCreated', {
      'zoneId': zoneId,
      'typeCode': typeCode,
      'geomNorm': {
        'type': 'Point',
        'coords': [_clamp(u), _clamp(v)]
      },
      'locationNodeId': ?locationNodeId,
      // 핀 좌표의 기준 도면(시트 · 판) — 판이 바뀌어도 어느 그림 기준 좌표인지 남는다
      'sheetId': ?sheetId,
      'sheetVersion': ?sheetVersion,
    });
    measures.forEach((item, value) {
      add('DefectMeasured', {
        'item': item,
        'value': value,
        'unit': units[item] ?? '',
        'method': method,
        'equipmentId': ?equipmentId,
        'measuredAt': when,
      });
    });
    if (memo != null && memo.trim().isNotEmpty) {
      add('DefectAttributesSet', {
        'fields': {'memo': memo.trim()}
      });
    }
    await _save();
    return defectId;
  }

  static double _clamp(double x) => x < 0 ? 0 : (x > 1 ? 1 : double.parse(x.toStringAsFixed(4)));

  /// 결함에 사진 1장: 원본을 기기에 저장 + PhotoAttached op(결함 연결) + 업로드 대기열.
  /// sha256 은 찍은 직후 기기에서 계산한다(서버가 마지막 청크 뒤 다시 계산해 비교, BR-FLD-002).
  Future<PhotoEntry> addPhoto({
    required String roundId,
    required String defectId,
    required Uint8List bytes,
    String? name,
    String kind = 'NEAR',
    DateTime? takenAt,
  }) async {
    final mime = sniffImageMime(bytes);
    final t = AppLocale.strings;
    if (mime == null) throw ArgumentError(t.fldQNotPhoto);
    if (bytes.length > kMaxPhotoBytes) throw ArgumentError(t.fldQPhotoTooBig('${bytes.length}', '$kMaxPhotoBytes'));
    final sha = sha256.convert(bytes).toString();
    final dup = photos.where((p) => p.sha256 == sha).firstOrNull;
    if (dup != null) throw ArgumentError(t.fldQPhotoDup(dup.photoId));
    final photoId = _idGen();
    final at = (takenAt ?? DateTime.now()).toUtc().toIso8601String();
    final e = PhotoEntry(
        photoId: photoId, roundId: roundId, defectId: defectId, sha256: sha, sizeBytes: bytes.length, mimeType: mime, takenAt: at, kind: kind, name: name);
    await blobs.put(e.blobKey, bytes);
    entries.add(QueueEntry(
        roundId,
        FldOp(opId: _idGen(), defectId: defectId, eventType: 'PhotoAttached', hlc: _clock!.next(), payload: {
          'photoId': photoId,
          'sha256': sha,
          'kind': kind,
          'sizeBytes': bytes.length,
          'takenAt': at,
        })));
    photos.add(e);
    await _save();
    await _savePhotos();
    return e;
  }

  /// 거부된 사진을 다시 올리기 대기로(원본이 기기에 있을 때)
  Future<void> retryPhoto(String photoId) async {
    for (final p in photos.where((p) => p.photoId == photoId)) {
      p
        ..status = 'QUEUED'
        ..uploadId = null
        ..offset = 0
        ..message = null;
    }
    await _savePhotos();
  }

  /// 검증 끝난 사진을 목록 · 기기 저장소에서 지운다
  Future<void> clearVerifiedPhotos() async {
    for (final p in photos.where((p) => p.done).toList()) {
      try {
        await blobs.delete(p.blobKey);
      } catch (_) {}
      photos.remove(p);
    }
    await _savePhotos();
  }

  /// 사진 업로드: PhotoAttached op 가 서버에 반영된(ACCEPTED · DUPLICATE) 사진만 보낸다 — 결함 · 사진 행이 서버에 먼저 있어야 한다.
  /// op 가 REJECTED 면 사진도 REJECTED. 오프라인이면 남은 사진은 그대로 대기(다음에 HEAD offset 부터).
  /// 반환 (검증 끝, 아직 대기, 거부, 오프라인)
  Future<(int, int, int, bool)> uploadPhotos(FldApi api) async {
    var ok = 0, rej = 0;
    var offline = false;
    for (final p in photos.where((p) => p.waiting).toList()) {
      final op = entries.where((e) => e.op.eventType == 'PhotoAttached' && e.op.payload['photoId'] == p.photoId).firstOrNull?.op;
      if (op != null && (op.pending || op.status == 'CONFLICT')) continue;
      if (op != null && op.status == 'REJECTED') {
        p
          ..status = 'REJECTED'
          ..message = AppLocale.strings.fldQPhotoOpRejected(op.message ?? '');
        rej++;
        continue;
      }
      if (offline) continue;
      final r = await uploadPhoto(api, blobs, p, deviceId: deviceId, chunkBytes: chunkBytes, onProgress: _savePhotos);
      switch (r) {
        case PhotoResult.verified:
          ok++;
        case PhotoResult.rejected || PhotoResult.missing:
          rej++;
        case PhotoResult.offline:
          offline = true;
        case PhotoResult.failed:
          break;
      }
    }
    await _savePhotos();
    return (ok, photos.where((p) => p.waiting).length, rej, offline);
  }

  /// 전송 대기 op 를 회차별로 묶어 보낸 뒤 사진을 이어 올린다. 네트워크 오류면 그대로 남긴다(다음에 같은 opId 로 다시).
  Future<SyncOutcome> sync(FldApi api) async {
    if (syncing) return SyncOutcome(error: AppLocale.strings.fldQAlreadySyncing);
    syncing = true;
    notifyListeners();
    var sent = 0, accepted = 0, conflicts = 0, rejected = 0;
    try {
      final byRound = <String, List<QueueEntry>>{};
      for (final e in entries.where((e) => e.op.pending)) {
        byRound.putIfAbsent(e.roundId, () => []).add(e);
      }
      for (final r in byRound.entries) {
        final ops = r.value.map((e) => e.op).toList();
        // 마지막으로 받은(pull) seq — 서버는 이 뒤의 다른 기기 변경과 겹칠 때만 충돌로 본다
        final res = await api.push(PushRequest(deviceId: deviceId, roundId: r.key, ops: ops, clientLastPulledSeq: pulls[r.key]?.lastSeq ?? 0));
        sent += ops.length;
        final byId = {for (final o in ops) o.opId: o};
        for (final x in asList(res['results'])) {
          final o = byId['${x['opId']}'];
          if (o == null) continue;
          o.status = '${x['status']}';
          o.seq = (x['seq'] as num?)?.toInt();
          o.message = (x['message'] ?? x['reason'])?.toString();
          if (o.status == 'ACCEPTED' || o.status == 'DUPLICATE') {
            accepted++;
            // 서버가 받아들인 내 op 도 서버 기준 결함 상태에 넣는다(pull 은 내 기기 이벤트를 돌려주지 않는다)
            pullState(r.key).apply({...o.toWire(), 'seq': o.seq, 'deviceId': deviceId}, mine: true);
          }
          if (o.status == 'CONFLICT') conflicts++;
          if (o.status == 'REJECTED') rejected++;
        }
      }
      if (byRound.isNotEmpty) await _savePulls();
      final (pv, pw, pr, pOffline) = photos.isEmpty ? (0, 0, 0, false) : await uploadPhotos(api);
      // 서버에 실제로 보낸 것이 있고 끊기지 않았을 때만 시각을 바꾼다(보낼 것이 없으면 syncAll 의 pull 이 정한다)
      if (!pOffline && (byRound.isNotEmpty || photos.isNotEmpty)) await _markSynced();
      final out = SyncOutcome(
          sent: sent,
          accepted: accepted,
          conflicts: conflicts,
          rejected: rejected,
          photosVerified: pv,
          photosWaiting: pw,
          photosRejected: pr,
          offline: pOffline);
      lastResult = out.toString();
      return out;
    } on ProblemError catch (e) {
      final out = e.status == 0 ? SyncOutcome(offline: true) : SyncOutcome(error: e.toString());
      lastResult = out.toString();
      return out;
    } finally {
      syncing = false;
      await _save();
    }
  }

  /// 다른 기기 변경 받아 오기(GET /fld/sync/pull, change token 커서). hasMore 면 이어서 받는다.
  /// 받은 이벤트는 서버 규칙(필드 LWW · 삭제 우선)으로 [pulls] 결함 상태에 반영한다. 반환 = 받은 이벤트 수.
  /// reuploadRequests(서버가 거부한 이 기기 사진)는 원본이 있으면 다시 올리기 대기로 돌린다.
  Future<int> pull(FldApi api, String roundId, {int maxPages = 20}) async {
    final st = pullState(roundId);
    var n = 0;
    for (var page = 0; page < maxPages; page++) {
      final res = await api.pull(roundId, deviceId: deviceId, sinceSeq: st.lastSeq, changeToken: st.changeToken);
      for (final e in asList(res['events'])) {
        st.apply(e);
        n++;
      }
      st
        ..changeToken = (res['changeToken'] as String?) ?? st.changeToken
        ..lastSeq = (res['lastSeq'] as num?)?.toInt() ?? st.lastSeq
        ..pendingVisibility = res['pendingVisibility'] == true
        ..openConflicts = asList(res['conflicts']).length
        ..pulledAt = DateTime.now();
      for (final r in asList(res['reuploadRequests'])) {
        final p = photos.where((p) => p.photoId == '${r['photoId']}').firstOrNull;
        if (p != null && !p.waiting) {
          p
            ..status = 'QUEUED'
            ..uploadId = null
            ..offset = 0
            ..message = AppLocale.strings.fldQReuploadRequested('${r['reason'] ?? ''}');
        }
      }
      if (res['hasMore'] != true) break;
    }
    await _savePulls();
    await _savePhotos();
    return n;
  }

  /// 지금 동기화: push → 사진 이어 올리기 → 기기에 저장된 회차 pull. 화면의 "지금 동기화" · 30초 자동이 부른다.
  Future<SyncOutcome> syncAll(FldApi api) async {
    final out = await sync(api);
    if (out.offline || out.error != null) return out;
    var pulled = 0;
    try {
      final targets = {...rounds.keys, ...entries.map((e) => e.roundId)};
      for (final r in targets) {
        pulled += await pull(api, r);
      }
      if (targets.isNotEmpty) await _markSynced();
    } on ProblemError catch (e) {
      if (e.status == 0) return out.copyWith(offline: true);
      lastResult = '$out · ${AppLocale.strings.fldQPullFailed('$e')}';
      notifyListeners();
      return out;
    }
    final full = out.copyWith(pulled: pulled);
    lastResult = full.toString();
    notifyListeners();
    return full;
  }

  /// 반영이 끝난 op(ACCEPTED · DUPLICATE) 를 목록에서 지운다
  Future<void> clearDone() async {
    entries.removeWhere((e) => e.op.status == 'ACCEPTED' || e.op.status == 'DUPLICATE');
    await _save();
  }

  /// 거부된 op 를 버린다(서버가 받지 않는 내용 — 고쳐서 새로 기록)
  Future<void> drop(String opId) async {
    entries.removeWhere((e) => e.op.opId == opId);
    await _save();
  }
}
