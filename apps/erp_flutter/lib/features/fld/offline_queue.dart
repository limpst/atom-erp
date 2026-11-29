import 'dart:convert';

import 'package:flutter/foundation.dart';
import 'package:uuid/uuid.dart';

import '../../api/fld_api.dart';
import '../../api/http_client.dart';
import '../../app/storage.dart';

class QueueEntry {
  QueueEntry(this.roundId, this.op);
  final String roundId;
  final FldOp op;
  Json toJson() => {'roundId': roundId, 'op': op.toJson()};
  factory QueueEntry.fromJson(Json j) => QueueEntry(j['roundId'] as String, FldOp.fromJson(asJson(j['op'])));
}

class SyncOutcome {
  SyncOutcome({this.sent = 0, this.accepted = 0, this.conflicts = 0, this.rejected = 0, this.offline = false, this.error});
  final int sent, accepted, conflicts, rejected;
  final bool offline;
  final String? error;
  @override
  String toString() => offline
      ? '오프라인 — 전송 대기 유지'
      : error != null
          ? '전송 실패: $error'
          : '전송 $sent건 · 반영 $accepted · 충돌 $conflicts · 거부 $rejected';
}

/// FLD 현장조사 오프라인 큐(최소 동작).
/// 결함 기록 → 로컬 저장(op 목록) → 온라인 때 POST /fld/sync/push 로 한꺼번에 전송.
/// opId 가 멱등 키라 같은 묶음을 여러 번 보내도 서버는 한 번만 저장한다(DUPLICATE 로 응답).
class FldOfflineQueue extends ChangeNotifier {
  FldOfflineQueue({required this.store, String? deviceId, HlcClock? clock, String Function()? idGen})
      : _deviceId = deviceId,
        _clock = clock,
        _idGen = idGen ?? (() => const Uuid().v4());

  static const kQueue = 'atom-erp.fld.queue.v1';
  static const kDevice = 'atom-erp.fld.device-id';
  static const kRounds = 'atom-erp.fld.rounds-cache.v1';

  final KeyValueStore store;
  final String Function() _idGen;
  String? _deviceId;
  HlcClock? _clock;
  final List<QueueEntry> entries = [];

  /// 회차 캐시(roundId → 회차 JSON: zones 포함) — 오프라인에서도 구역을 고를 수 있게
  final Map<String, Json> rounds = {};
  bool loaded = false;
  bool syncing = false;
  DateTime? lastSyncAt;
  String? lastResult;

  String get deviceId => _deviceId!;
  int get pendingCount => entries.where((e) => e.op.pending).length;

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
    loaded = true;
    notifyListeners();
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

  Future<void> cacheRound(Json round) async {
    rounds['${round['id']}'] = round;
    await store.write(kRounds, jsonEncode(rounds));
    notifyListeners();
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
      if (locationNodeId != null) 'locationNodeId': locationNodeId,
    });
    measures.forEach((item, value) {
      add('DefectMeasured', {
        'item': item,
        'value': value,
        'unit': units[item] ?? '',
        'method': method,
        if (equipmentId != null) 'equipmentId': equipmentId,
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

  /// 전송 대기 op 를 회차별로 묶어 보낸다. 네트워크 오류면 그대로 남긴다(다음에 같은 opId 로 다시).
  Future<SyncOutcome> sync(FldApi api) async {
    if (syncing) return SyncOutcome(error: '이미 전송 중');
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
        final res = await api.push(PushRequest(deviceId: deviceId, roundId: r.key, ops: ops));
        sent += ops.length;
        final byId = {for (final o in ops) o.opId: o};
        for (final x in asList(res['results'])) {
          final o = byId['${x['opId']}'];
          if (o == null) continue;
          o.status = '${x['status']}';
          o.seq = (x['seq'] as num?)?.toInt();
          o.message = (x['message'] ?? x['reason'])?.toString();
          if (o.status == 'ACCEPTED' || o.status == 'DUPLICATE') accepted++;
          if (o.status == 'CONFLICT') conflicts++;
          if (o.status == 'REJECTED') rejected++;
        }
      }
      lastSyncAt = DateTime.now();
      final out = SyncOutcome(sent: sent, accepted: accepted, conflicts: conflicts, rejected: rejected);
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
