import 'dart:typed_data';

import '../../api/http_client.dart';
import '../../api/tus_client.dart';
import 'drone_logic.dart';

/// 이 크기(바이트) 이하 영상은 한 번 PUT, 넘으면 이어 올리기(tus) — 서버 PUT 은 작은 파일용으로 남아 있다
const int kVideoDirectPutMaxBytes = 4 * 1024 * 1024;

/// 영상 청크 기본 크기(4 MiB, 서버 상한 Upload-Max-Chunk-Bytes 기본 8 MiB 보다 작게 — 끊기면 다시 보낼 양이 작다)
const int kVideoChunkBytes = 4 * 1024 * 1024;

/// AIP 이어 올리기 오류 코드(서버 AipCodes)
const aipTusCodes = TusCodes(offsetMismatch: 'AIP-409-004', checksum: 'AIP-422-003');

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

  /// 비행 로그 파일(PDF · JPEG · PNG · CSV · DAT) → 서버 경유 core 첨부(소유자 EQP · FLIGHT_PLAN · 계획, 서버가 해시 재계산). 첨부 id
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

  /// 영상 등록(SHA-256 · 크기 신고) → 본문 전송(서버가 다시 해시 · 형식 확인 → WORM) → 결과 영상 뷰.
  /// [directPutMaxBytes] 이하면 한 번 PUT, 넘으면 이어 올리기(tus: 세션 → PATCH 청크, 끊기면 HEAD offset 부터 다시).
  Future<Json> uploadVideo({
    required String projectId,
    String? flightPlanId,
    required String fileName,
    required Uint8List bytes,
    String? recordedAt,
    int directPutMaxBytes = kVideoDirectPutMaxBytes,
    int chunkBytes = kVideoChunkBytes,
    void Function(int sent, int total)? onProgress,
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
    if (bytes.length > directPutMaxBytes) {
      return resumeVideo('${v['id']}', bytes, chunkBytes: chunkBytes, onProgress: onProgress);
    }
    final r = await c.request('PUT', '/aip/drone-videos/${v['id']}/content', rawBody: bytes, contentType: mime);
    return asJson(r.data);
  }

  /// 공용 이어 올리기 클라이언트(FLD 사진과 같은 것, 경로만 다름)
  TusClient get tus => TusClient(c, '/aip/uploads');

  /// 등록된 영상(UPLOADING)을 이어 올린다 — 열린 세션이 있으면 서버가 그것을 돌려주므로 앱을 다시 켜도 받은 곳부터.
  /// 끝나면 영상 뷰(STORED)를 다시 읽어 돌려준다.
  Future<Json> resumeVideo(String videoId, Uint8List bytes,
      {int chunkBytes = kVideoChunkBytes, void Function(int sent, int total)? onProgress}) async {
    final r = await c.request('POST', '/aip/drone-videos/$videoId/uploads');
    final session = asJson(r.data);
    final max = maxChunkOf(r.headers);
    final chunk = max != null && max > 0 && max < chunkBytes ? max : chunkBytes;
    final start = (session['offset'] as num?)?.toInt() ?? 0;
    onProgress?.call(start, bytes.length);
    await tusSendAll(tus, '${session['uploadId']}', bytes,
        startOffset: start, chunkBytes: chunk, codes: aipTusCodes, onProgress: onProgress);
    return video(videoId);
  }

  /// 프레임 원본(JPEG) — AI 균열 검토 화면과 같은 사진 원본 API
  Future<Uint8List> frameImage(String attachmentId) async {
    final r = await c.request('GET', '/aip/photos/$attachmentId/image', accept: 'image/*, application/problem+json', asBytes: true);
    return r.bytes ?? Uint8List(0);
  }

  Future<List<Json>> rounds(String projectId) => c.list('/fld/rounds', {'projectId': projectId});
}
