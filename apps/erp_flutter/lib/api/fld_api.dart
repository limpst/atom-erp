import 'http_client.dart';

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
  Future<Json> pull(String roundId, {String? deviceId, int? sinceSeq}) =>
      c.obj('/fld/sync/pull', {'roundId': roundId, 'deviceId': deviceId, 'sinceSeq': sinceSeq});

  /// REMOVE_WINS(삭제 우선) 충돌은 서버 값 유지만 가능
  static List<String> allowedResolutions(Json c) =>
      c['strategy'] == 'REMOVE_WINS' ? const ['KEEP_SERVER'] : const ['KEEP_SERVER', 'KEEP_CLIENT', 'MERGE'];
}
