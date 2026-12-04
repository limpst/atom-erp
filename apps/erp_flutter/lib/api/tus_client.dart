import 'dart:convert';
import 'dart:math' as math;
import 'dart:typed_data';

import 'package:crypto/crypto.dart';

import '../l10n/app_locale.dart';
import 'http_client.dart';

/// tus 1.0 core 버전 머리 값(서버 common-evidence TusProtocol.VERSION 과 같다)
const String kTusVersion = '1.0.0';

/// 이어 올리기 공용 클라이언트(2026-12-03 일반화) — FLD 사진(`/fld/uploads`)과 AIP 드론 영상(`/aip/uploads`)이 같은 규칙을 쓴다.
/// HEAD = 서버가 받은 바이트(Upload-Offset), PATCH = 그 offset 에서 청크(Upload-Checksum "sha256 base64").
class TusClient {
  TusClient(this.c, this.basePath);
  final ApiClient c;

  /// 세션 경로 앞부분(예: '/fld/uploads' · '/aip/uploads') — 세션 경로 = '$basePath/{uploadId}'
  final String basePath;

  /// HEAD — 서버가 받은 바이트 수. 끊긴 뒤 여기서부터 이어 보낸다.
  Future<int> offset(String uploadId) async {
    final r = await c.request('HEAD', '$basePath/$uploadId', extraHeaders: const {'Tus-Resumable': kTusVersion});
    final v = int.tryParse(r.headers['upload-offset'] ?? '');
    if (v == null) throw ProblemError({'status': 502, 'code': 'TUS', 'detail': AppLocale.strings.errTusNoOffset});
    return v;
  }

  /// PATCH — offset 이 서버 값과 같을 때만 저장된다. 응답 body(서버 세션 뷰)
  Future<Json> patch(String uploadId, int offset, Uint8List chunk) async {
    final r = await c.request('PATCH', '$basePath/$uploadId',
        rawBody: chunk,
        contentType: 'application/offset+octet-stream',
        extraHeaders: {
          'Tus-Resumable': kTusVersion,
          'Upload-Offset': '$offset',
          'Upload-Checksum': 'sha256 ${base64.encode(sha256.convert(chunk).bytes)}',
        });
    return asJson(r.data);
  }
}

/// 서버 청크 상한 머리(생성 응답) — 공용 Upload-Max-Chunk-Bytes, FLD 는 예전 Fld-Max-Chunk-Bytes 도 보낸다
int? maxChunkOf(Map<String, String> headers) =>
    int.tryParse(headers['upload-max-chunk-bytes'] ?? headers['fld-max-chunk-bytes'] ?? '');

/// [tusSendAll] 의 모듈별 오류 코드(서버 offset 불일치 · 청크 체크섬)
class TusCodes {
  const TusCodes({required this.offsetMismatch, required this.checksum});
  final String offsetMismatch;
  final String checksum;
}

/// [startOffset] 부터 끝까지 청크를 보낸다. 409 offset 불일치면 서버 currentOffset 으로 맞추고, 체크섬 불일치면 같은 청크를 다시.
/// 네트워크 오류(status 0)면 HEAD 로 서버 offset 을 다시 묻고 [retries] 번까지 이어 보낸다(이미 받은 바이트는 다시 보내지 않음).
/// [done] 이 마지막 응답에서 true 를 돌려주면 끝. 반환 = 마지막 PATCH 응답.
Future<Json> tusSendAll(
  TusClient t,
  String uploadId,
  Uint8List bytes, {
  int startOffset = 0,
  int chunkBytes = 1024 * 1024,
  required TusCodes codes,
  int retries = 3,
  void Function(int sent, int total)? onProgress,
}) async {
  var offset = startOffset;
  var left = retries;
  Json last = {};
  while (offset < bytes.length) {
    final end = math.min(offset + chunkBytes, bytes.length);
    try {
      last = await t.patch(uploadId, offset, Uint8List.sublistView(bytes, offset, end));
      offset = (last['offset'] as num?)?.toInt() ?? end;
      onProgress?.call(offset, bytes.length);
    } on ProblemError catch (p) {
      final current = (p.problem['currentOffset'] as num?)?.toInt();
      if (p.code == codes.offsetMismatch && current != null) {
        offset = current; // 서버가 이미 받은 곳부터(이미 보낸 청크 재전송 없음)
        continue;
      }
      if (p.code == codes.checksum && left > 0) {
        left--;
        continue; // 같은 청크를 다시
      }
      if (p.status == 0 && left > 0) {
        left--;
        offset = await t.offset(uploadId); // 끊김 — 서버가 받은 곳부터
        continue;
      }
      rethrow;
    }
  }
  return last;
}
