import 'dart:convert';
import 'dart:typed_data';

import 'http_client.dart';

/// FAC 도면 시트 그림 API (2026-12-03, 서버 DrawingController — 도면 타일은 FAC 담당).
/// 단일 이미지 모드: 시트 = PNG · JPEG 1장 + 크기(widthPx × heightPx). 핀 좌표는 이 그림 기준 0~1 정규화.
class FacDrawingApi {
  FacDrawingApi(this.c);
  final ApiClient c;

  Future<List<Json>> list(String buildingId) => c.list('/fac/buildings/$buildingId/drawings');
  Future<Json> get(String sheetId) => c.obj('/fac/drawings/$sheetId');

  /// 그림 바이트(현재 판, version 을 주면 그 판). 응답 머리 x-image-width · x-image-height · etag(= "sha256")
  Future<SheetImageBytes> image(String sheetId, {int? version}) async {
    final r = await c.request('GET', '/fac/drawings/$sheetId/image',
        query: {'version': version}, accept: 'image/png, image/jpeg, application/problem+json', asBytes: true);
    return SheetImageBytes(
      bytes: r.bytes ?? Uint8List(0),
      width: int.tryParse(r.headers['x-image-width'] ?? ''),
      height: int.tryParse(r.headers['x-image-height'] ?? ''),
      sha256: r.etag?.replaceAll('"', ''),
      versionNo: int.tryParse(r.headers['x-drawing-version'] ?? ''),
    );
  }

  /// 새 도면 시트(multipart: file · title · drawingKind · floorNodeId)
  Future<Json> upload(String buildingId, String filename, Uint8List bytes, {required String title, String kind = 'PLAN', String? floorNodeId}) =>
      _multipart('/fac/buildings/$buildingId/drawings', filename, bytes, {
        'title': title,
        'drawingKind': kind,
        if (floorNodeId != null && floorNodeId.isNotEmpty) 'floorNodeId': floorNodeId,
      });

  /// 새 판(같은 원본이면 서버가 200 + replayed)
  Future<Json> addVersion(String sheetId, String filename, Uint8List bytes) => _multipart('/fac/drawings/$sheetId/versions', filename, bytes, const {});

  Future<Json> _multipart(String path, String filename, Uint8List bytes, Map<String, String> fields) async {
    // 글자 칸(title 등)은 query 로 보낸다 — multipart 글자 칸의 문자셋 해석이 서버마다 달라 한글이 깨질 수 있다(query 는 UTF-8 고정)
    final boundary = '----atomerp${DateTime.now().microsecondsSinceEpoch}';
    final body = BytesBuilder()
      ..add(utf8.encode('--$boundary\r\nContent-Disposition: form-data; name="file"; filename="${filename.replaceAll('"', '')}"\r\n'
          'Content-Type: application/octet-stream\r\n\r\n'))
      ..add(bytes)
      ..add(utf8.encode('\r\n--$boundary--\r\n'));
    final r = await c.request('POST', path, query: fields, rawBody: body.toBytes(), contentType: 'multipart/form-data; boundary=$boundary');
    return asJson(r.data);
  }
}

class SheetImageBytes {
  SheetImageBytes({required this.bytes, this.width, this.height, this.sha256, this.versionNo});
  final Uint8List bytes;
  final int? width, height, versionNo;
  final String? sha256;
}
