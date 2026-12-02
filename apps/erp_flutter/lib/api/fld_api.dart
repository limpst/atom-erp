import 'dart:convert';
import 'dart:typed_data';

import 'package:crypto/crypto.dart';

import 'http_client.dart';

const String tusVersion = '1.0.0';

/// 서버 업로드 세션 상태(FldController.view)
class UploadSession {
  UploadSession({required this.uploadId, required this.offset, required this.length, this.status, this.photoState, this.maxChunk});
  final String uploadId;
  final int offset, length;

  /// OPEN · COMPLETED · REJECTED · EXPIRED
  final String? status;

  /// PENDING · UPLOADING · VERIFIED · REJECTED
  final String? photoState;

  /// 서버 청크 상한(바이트, 생성 응답에만)
  final int? maxChunk;

  factory UploadSession.fromJson(Json j, {int? maxChunk}) => UploadSession(
        uploadId: '${j['uploadId']}',
        offset: (j['offset'] as num?)?.toInt() ?? 0,
        length: (j['length'] as num?)?.toInt() ?? 0,
        status: j['status'] as String?,
        photoState: j['photoState'] as String?,
        maxChunk: maxChunk,
      );
}

/// 관리 화면(erp-web FldAdminPage) 이 쓰는 기기 ID — 충돌 해결 op 의 deviceId
const String kAdminDeviceId = '00000000-0000-7000-8000-00000000eeb0';

/// Hybrid Logical Clock — 서버 domain/Hlc 와 같은 문자열 'wallMs(16자리):counter(4자리):node'.
/// 0 채움 고정 폭이라 문자열 사전순 = 시간순.
class HlcClock {
  HlcClock(this.node, {int Function()? now}) : _now = now ?? (() => DateTime.now().millisecondsSinceEpoch);
  final String node;
  final int Function() _now;
  int _wall = 0;
  int _counter = 0;

  static final format = RegExp(r'^([0-9]{16}):([0-9]{4}):([A-Za-z0-9_-]{1,40})$');
  static String pack(int wallMs, int counter, String node) =>
      '${wallMs.toString().padLeft(16, '0')}:${counter.toString().padLeft(4, '0')}:$node';

  /// 이미 쓴 HLC(저장된 큐) 뒤로 시계를 맞춘다
  void observe(String hlc) {
    final m = format.firstMatch(hlc);
    if (m == null) return;
    final w = int.parse(m.group(1)!), c = int.parse(m.group(2)!);
    if (w > _wall || (w == _wall && c > _counter)) {
      _wall = w;
      _counter = c;
    }
  }

  String next() {
    final t = _now();
    if (t > _wall) {
      _wall = t;
      _counter = 0;
    } else {
      _counter++;
      if (_counter > 9999) {
        _wall++;
        _counter = 0;
      }
    }
    return pack(_wall, _counter, node);
  }
}

/// 동기화 op 1개(서버 FldController.OpIn)
class FldOp {
  FldOp({
    required this.opId,
    required this.defectId,
    required this.eventType,
    required this.hlc,
    required this.payload,
    this.baseSeq,
    this.lockOverrideReason,
    this.status = 'PENDING',
    this.message,
    this.seq,
  });
  final String opId, defectId, eventType, hlc;
  final Json payload;
  final int? baseSeq;
  final String? lockOverrideReason;

  /// 로컬 상태: PENDING(전송 대기) · ACCEPTED · DUPLICATE · CONFLICT · REJECTED
  String status;
  String? message;
  int? seq;

  bool get pending => status == 'PENDING';

  Json toWire() => {
        'opId': opId,
        'defectId': defectId,
        'eventType': eventType,
        'hlc': hlc,
        if (baseSeq != null) 'baseSeq': baseSeq,
        if (lockOverrideReason != null) 'lockOverrideReason': lockOverrideReason,
        'payload': payload,
      };

  Json toJson() => {...toWire(), 'status': status, 'message': message, 'seq': seq};

  factory FldOp.fromJson(Json j) => FldOp(
        opId: j['opId'] as String,
        defectId: j['defectId'] as String,
        eventType: j['eventType'] as String,
        hlc: j['hlc'] as String,
        payload: asJson(j['payload']),
        baseSeq: (j['baseSeq'] as num?)?.toInt(),
        lockOverrideReason: j['lockOverrideReason'] as String?,
        status: (j['status'] as String?) ?? 'PENDING',
        message: j['message'] as String?,
        seq: (j['seq'] as num?)?.toInt(),
      );
}

/// POST /fld/sync/push 본문(서버 PushIn)
class PushRequest {
  PushRequest({required this.deviceId, required this.roundId, required this.ops, this.clientLastPulledSeq = 0});
  final String deviceId, roundId;
  final int clientLastPulledSeq;
  final List<FldOp> ops;
  Json toJson() => {
        'deviceId': deviceId,
        'roundId': roundId,
        'clientLastPulledSeq': clientLastPulledSeq,
        'ops': ops.map((o) => o.toWire()).toList(),
      };
}

class FldApi {
  FldApi(this.c);
  final ApiClient c;
  Future<List<Json>> rounds(String projectId) => c.list('/fld/rounds', {'projectId': projectId});
  Future<Json> round(String id) => c.obj('/fld/rounds/$id');
  Future<Json> createRound(Json body, {String? idempotencyKey}) async => asJson(await c.post('/fld/rounds', body, idempotencyKey));
  Future<Json> addZone(String roundId, Json body, {String? idempotencyKey}) async =>
      asJson(await c.post('/fld/rounds/$roundId/zones', body, idempotencyKey));
  Future<List<Json>> defects(String roundId, {String? zoneId}) => c.list('/fld/rounds/$roundId/defects', {'zoneId': zoneId});
  Future<Json> lockCheck(String zoneId) => c.obj('/fld/zones/$zoneId/lock-check');
  Future<Json> lock(String zoneId) async => asJson(await c.post('/fld/zones/$zoneId/lock', {}));
  Future<List<Json>> conflicts(String roundId) => c.list('/fld/sync/conflicts', {'roundId': roundId});
  Future<List<Json>> photos(String roundId) => c.list('/fld/rounds/$roundId/photos');
  Future<Json> verify(String photoId) => c.obj('/fld/photos/$photoId/verify');
  Future<Json> resolve(String conflictId, String resolution, String opId, {Object? merged}) async => asJson(await c.post(
      '/fld/sync/conflicts/$conflictId/resolve',
      resolution == 'KEEP_SERVER'
          ? {'resolution': resolution}
          : {'resolution': resolution, 'opId': opId, 'deviceId': kAdminDeviceId, 'merged': merged}));

  /// 오프라인 큐 전송. 응답 results[] = {opId, status, seq?, reason?, message?, conflictId?}
  Future<Json> push(PushRequest r) async => asJson(await c.post('/fld/sync/push', r.toJson()));
  /// 다른 기기 변경 받아 오기. changeToken(불투명 커서)이 있으면 그것을, 없으면 sinceSeq 를 쓴다.
  /// 응답 {events[], lastSeq, changeToken, hasMore, pendingVisibility, reuploadRequests[], conflicts[]}
  Future<Json> pull(String roundId, {String? deviceId, int? sinceSeq, String? changeToken, int? limit}) => c.obj('/fld/sync/pull',
      {'roundId': roundId, 'deviceId': deviceId, 'sinceSeq': changeToken == null ? sinceSeq : null, 'changeToken': changeToken, 'limit': limit});

  // ------------------------------------------------------------------ 사진 이어 올리기 (서버 tus 1.0 core 의미)

  /// POST /fld/uploads — 같은 photoId 의 열린 세션이 있으면 그것(200), 없으면 새 세션(201).
  /// 응답 body {uploadId, photoId, offset, length, status, photoState} + 머리 Fld-Max-Chunk-Bytes(서버 청크 상한)
  Future<UploadSession> createUpload(Json body, {String? idempotencyKey}) async {
    final r = await c.request('POST', '/fld/uploads', body: body, idempotencyKey: idempotencyKey);
    return UploadSession.fromJson(asJson(r.data), maxChunk: int.tryParse(r.headers['fld-max-chunk-bytes'] ?? ''));
  }

  /// HEAD /fld/uploads/{id} — 서버가 받은 바이트 수(Upload-Offset). 끊긴 뒤 여기서부터 이어 보낸다.
  Future<int> uploadOffset(String uploadId) async {
    final r = await c.request('HEAD', '/fld/uploads/$uploadId', extraHeaders: const {'Tus-Resumable': tusVersion});
    final v = int.tryParse(r.headers['upload-offset'] ?? '');
    if (v == null) throw ProblemError({'status': 502, 'code': 'TUS', 'detail': 'Upload-Offset 머리가 없습니다'});
    return v;
  }

  /// PATCH /fld/uploads/{id} — offset 이 서버 값과 같을 때만 저장. 체크섬 = "sha256 base64(청크 SHA-256)"
  Future<UploadSession> uploadChunk(String uploadId, int offset, Uint8List chunk) async {
    final r = await c.request('PATCH', '/fld/uploads/$uploadId',
        rawBody: chunk,
        contentType: 'application/offset+octet-stream',
        extraHeaders: {
          'Tus-Resumable': tusVersion,
          'Upload-Offset': '$offset',
          'Upload-Checksum': 'sha256 ${base64.encode(sha256.convert(chunk).bytes)}',
        });
    return UploadSession.fromJson(asJson(r.data));
  }

  /// REMOVE_WINS(삭제 우선) 충돌은 서버 값 유지만 가능
  static List<String> allowedResolutions(Json c) =>
      c['strategy'] == 'REMOVE_WINS' ? const ['KEEP_SERVER'] : const ['KEEP_SERVER', 'KEEP_CLIENT', 'MERGE'];
}
