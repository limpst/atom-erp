import 'dart:typed_data';

import '../../api/http_client.dart';
import 'drone_logic.dart';

/// 드론 점검 파이프라인 화면이 부르는 서버 API (EQP 비행계획 V0064 · AIP 드론 영상 V0065 · core 첨부)
class DroneApi {
  DroneApi(this.c);
  final ApiClient c;

  // ---------------------------------------------------------------- EQP 비행계획

  Future<List<Json>> drones() async =>
      (await c.list('/eqp/equipment', {'type': 'UAV', 'size': 500})).where((e) => e['typeCode'] == 'UAV').toList();
  Future<List<Json>> reservations(String equipmentId) => c.list('/eqp/reservations', {'equipmentId': equipmentId});
  Future<List<Json>> plans(String? projectId) => c.list('/eqp/flight-plans', {'projectId': projectId});
  Future<Json> plan(String id) => c.obj('/eqp/flight-plans/$id');
  Future<Json> createPlan(Json body) async => asJson(await c.post('/eqp/flight-plans', body));
  Future<Json> authority(String id, Json body) async => asJson(await c.post('/eqp/flight-plans/$id/authority-approval', body));
  Future<Json> submit(String id) async => asJson(await c.post('/eqp/flight-plans/$id:submit'));
  Future<Json> approve(String id) async => asJson(await c.post('/eqp/flight-plans/$id:approve'));
  Future<Json> reject(String id, String reason) async => asJson(await c.post('/eqp/flight-plans/$id:reject', {'reason': reason}));
  Future<Json> cancel(String id, String? reason) async => asJson(await c.post('/eqp/flight-plans/$id:cancel', {'reason': reason}));
  Future<Json> record(String id, Json body) async => asJson(await c.post('/eqp/flight-plans/$id/flight-record', body));

  /// 비행 로그 파일(PDF · JPEG · PNG) → 서버 경유 core 첨부(소유자 EQP · FLIGHT_PLAN · 계획, 서버가 해시 재계산). 첨부 id
  Future<String> uploadFlightLog(String planId, String fileName, Uint8List bytes) async {
    final r = await c.request('PUT', '/eqp/flight-plans/$planId/log-file',
        query: {'fileName': fileName},
        rawBody: bytes,
        contentType: logMimeOf(fileName),
        extraHeaders: {'X-Content-Sha256': sha256Hex(bytes)});
    return '${asJson(r.data)['attachmentId']}';
  }

  // ---------------------------------------------------------------- AIP 드론 영상 · 프레임

  Future<List<Json>> videos({String? projectId, String? flightPlanId}) =>
      c.list('/aip/drone-videos', {'projectId': projectId, 'flightPlanId': flightPlanId});
  Future<Json> video(String id) => c.obj('/aip/drone-videos/$id');
  Future<List<Json>> frames(String videoId) => c.list('/aip/drone-videos/$videoId/frames');
  Future<Json> frame(String attachmentId) => c.obj('/aip/drone-frames/$attachmentId');
  Future<Json> extract(String videoId, {int? everyMs, int? maxFrames}) async =>
      asJson(await c.post('/aip/drone-videos/$videoId:extract', {'everyMs': everyMs, 'maxFrames': maxFrames}));

  /// 영상 등록(SHA-256 · 크기 신고) → 본문 PUT(서버가 다시 해시 · 형식 확인 → WORM) → 결과 영상 뷰
  Future<Json> uploadVideo({
    required String projectId,
    String? flightPlanId,
    required String fileName,
    required Uint8List bytes,
    String? recordedAt,
  }) async {
    final mime = videoMimeOf(fileName);
    final v = asJson(await c.post('/aip/drone-videos', {
      'projectId': projectId,
      'flightPlanId': flightPlanId,
      'fileName': fileName,
      'mimeType': mime,
      'sizeBytes': bytes.length,
      'sha256': sha256Hex(bytes),
      'recordedAt': recordedAt,
    }));
    final r = await c.request('PUT', '/aip/drone-videos/${v['id']}/content', rawBody: bytes, contentType: mime);
    return asJson(r.data);
  }

  /// 프레임 원본(JPEG) — AI 균열 검토 화면과 같은 사진 원본 API
  Future<Uint8List> frameImage(String attachmentId) async {
    final r = await c.request('GET', '/aip/photos/$attachmentId/image', accept: 'image/*, application/problem+json', asBytes: true);
    return r.bytes ?? Uint8List(0);
  }

  Future<List<Json>> rounds(String projectId) => c.list('/fld/rounds', {'projectId': projectId});
}
