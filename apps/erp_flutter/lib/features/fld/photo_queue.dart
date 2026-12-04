import 'dart:math' as math;
import 'dart:typed_data';

import '../../api/fld_api.dart';
import '../../api/http_client.dart';
import '../../l10n/app_locale.dart';
import 'blob_store.dart';

/// 서버 사진 상한(FldProperties.Upload 기본값, 보안 검토 FLD-02b 확정 2026-10-26) — 앱도 같은 값으로 미리 막는다
const int kMaxPhotoBytes = 50 * 1024 * 1024;

/// 앱 청크 크기(1 MiB). 서버 상한(Fld-Max-Chunk-Bytes, 기본 5 MiB)보다 작게 — 끊기면 다시 보낼 양이 작다
const int kDefaultChunkBytes = 1024 * 1024;

/// 서버가 받는 사진 형식(MediaSniffer 허용 목록 중 image/*) — 매직 바이트로 판별
String? sniffImageMime(Uint8List b) {
  bool at(int i, List<int> sig) => b.length >= i + sig.length && List.generate(sig.length, (k) => b[i + k]).join(',') == sig.join(',');
  if (at(0, [0xFF, 0xD8, 0xFF])) return 'image/jpeg';
  if (at(0, [0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A])) return 'image/png';
  if (at(0, [0x52, 0x49, 0x46, 0x46]) && at(8, [0x57, 0x45, 0x42, 0x50])) return 'image/webp';
  if (b.length >= 12 && at(4, [0x66, 0x74, 0x79, 0x70])) {
    final brand = String.fromCharCodes(b.sublist(8, 12));
    if (const {'heic', 'heix', 'hevc', 'heim', 'heis'}.contains(brand)) return 'image/heic';
    if (const {'mif1', 'msf1'}.contains(brand)) return 'image/heif';
  }
  return null;
}

/// 사진 1장의 업로드 상태(기기에 저장).
/// QUEUED(보낼 차례) → UPLOADING(세션 있음, offset 까지 보냄) → VERIFIED(서버 해시 = 기기 해시) | REJECTED(서버 거부, 이유 message)
class PhotoEntry {
  PhotoEntry({
    required this.photoId,
    required this.roundId,
    required this.defectId,
    required this.sha256,
    required this.sizeBytes,
    required this.mimeType,
    required this.takenAt,
    this.kind = 'NEAR',
    this.name,
    this.status = 'QUEUED',
    this.uploadId,
    this.offset = 0,
    this.message,
    this.attempts = 0,
  });
  final String photoId, roundId, defectId, sha256, mimeType, takenAt, kind;
  final int sizeBytes;
  final String? name;
  String status;
  String? uploadId;
  int offset;
  String? message;
  int attempts;

  String get blobKey => 'photo-$photoId';
  bool get done => status == 'VERIFIED';
  bool get waiting => status == 'QUEUED' || status == 'UPLOADING';
  double get progress => sizeBytes == 0 ? 0 : offset / sizeBytes;

  Json toJson() => {
        'photoId': photoId,
        'roundId': roundId,
        'defectId': defectId,
        'sha256': sha256,
        'sizeBytes': sizeBytes,
        'mimeType': mimeType,
        'takenAt': takenAt,
        'kind': kind,
        'name': name,
        'status': status,
        'uploadId': uploadId,
        'offset': offset,
        'message': message,
        'attempts': attempts,
      };

  factory PhotoEntry.fromJson(Json j) => PhotoEntry(
        photoId: '${j['photoId']}',
        roundId: '${j['roundId']}',
        defectId: '${j['defectId']}',
        sha256: '${j['sha256']}',
        sizeBytes: (j['sizeBytes'] as num).toInt(),
        mimeType: '${j['mimeType']}',
        takenAt: '${j['takenAt']}',
        kind: (j['kind'] as String?) ?? 'NEAR',
        name: j['name'] as String?,
        status: (j['status'] as String?) ?? 'QUEUED',
        uploadId: j['uploadId'] as String?,
        offset: (j['offset'] as num?)?.toInt() ?? 0,
        message: j['message'] as String?,
        attempts: (j['attempts'] as num?)?.toInt() ?? 0,
      );
}

/// 업로드 1회 결과
enum PhotoResult { verified, rejected, offline, failed, missing }

/// 사진 1장을 이어 올린다(서버 tus 1.0 core 의미, FldController /uploads).
/// 1) 세션이 없으면 POST /uploads(같은 photoId 의 열린 세션이 있으면 서버가 그것을 돌려줌 = 재시작 뒤 재개)
/// 2) 세션이 있으면 HEAD 로 서버가 받은 바이트(Upload-Offset)를 묻고 거기서부터
/// 3) PATCH 청크(Upload-Offset · Upload-Checksum) — 409 offset 불일치면 서버 offset 으로 맞춰 계속
/// 4) 마지막 청크에서 서버가 SHA-256 을 다시 계산 → VERIFIED, 다르면 409 FLD-409-004 → REJECTED(pull 의 reuploadRequests 로도 옴)
/// 네트워크 오류(status 0)면 그 자리에서 멈춘다 — offset 은 저장돼 있어 다음 동기화가 HEAD 로 이어 보낸다.
/// [onProgress] 는 청크마다 불린다(상태 저장 · 화면 갱신).
Future<PhotoResult> uploadPhoto(
  FldApi api,
  BlobStore blobs,
  PhotoEntry e, {
  required String deviceId,
  int chunkBytes = kDefaultChunkBytes,
  Future<void> Function()? onProgress,
}) async {
  final bytes = await blobs.get(e.blobKey);
  if (bytes == null) {
    e.status = 'REJECTED';
    e.message = AppLocale.strings.fldQOriginalMissing;
    return PhotoResult.missing;
  }
  e.attempts++;
  var chunk = chunkBytes;
  try {
    var restarted = false;
    while (true) {
      if (e.uploadId == null) {
        final s = await api.createUpload({
          'photoId': e.photoId,
          'roundId': e.roundId,
          'defectId': e.defectId,
          'deviceId': deviceId,
          'sha256': e.sha256,
          'sizeBytes': e.sizeBytes,
          'mimeType': e.mimeType,
          'kind': e.kind,
          'takenAt': e.takenAt,
        }); // 서버가 photoId 로 열린 세션을 찾으므로 다시 보내도 세션은 하나
        e.uploadId = s.uploadId;
        e.offset = s.offset;
        if (s.maxChunk != null && s.maxChunk! > 0) chunk = math.min(chunk, s.maxChunk!);
        if (s.photoState == 'VERIFIED') return _verified(e);
      } else {
        try {
          e.offset = await api.uploadOffset(e.uploadId!);
        } on ProblemError catch (p) {
          if (p.status == 404 && !restarted) {
            // 세션이 없어짐(서버 정리) — 새 세션
            e.uploadId = null;
            e.offset = 0;
            restarted = true;
            continue;
          }
          rethrow;
        }
      }
      e.status = 'UPLOADING';
      await onProgress?.call();
      while (e.offset < e.sizeBytes) {
        final end = math.min(e.offset + chunk, e.sizeBytes);
        try {
          final s = await api.uploadChunk(e.uploadId!, e.offset, Uint8List.sublistView(bytes, e.offset, end));
          e.offset = s.offset;
          await onProgress?.call();
          if (s.photoState == 'VERIFIED' || s.status == 'COMPLETED') return _verified(e);
        } on ProblemError catch (p) {
          final current = (p.problem['currentOffset'] as num?)?.toInt();
          if (p.code == 'FLD-409-002' && current != null) {
            e.offset = current; // 서버가 이미 받은 곳부터(이미 보낸 청크 재전송 없음)
            continue;
          }
          if (p.code == 'FLD-422-003') continue; // 청크 체크섬 불일치 — 같은 청크를 다시
          rethrow;
        }
      }
      // 모두 보냈는데 완료 응답을 못 받은 경우(마지막 응답 유실) — 세션 상태를 다시 본다
      if (!restarted) {
        restarted = true;
        e.offset = await api.uploadOffset(e.uploadId!);
        if (e.offset >= e.sizeBytes) return _verified(e);
        continue;
      }
      return PhotoResult.failed;
    }
  } on ProblemError catch (p) {
    if (p.status == 0) {
      e.message = AppLocale.strings.fldQPhotoOffline('${e.offset}', '${e.sizeBytes}');
      return PhotoResult.offline;
    }
    if (p.code == 'FLD-409-005' && p.problem['photoState'] == 'VERIFIED') return _verified(e);
    if (p.code == 'FLD-410-001' || p.code == 'FLD-409-003') {
      // 세션 만료 · 닫힘 — 다음 동기화에 새 세션으로
      e.uploadId = null;
      e.offset = 0;
      e.status = 'QUEUED';
      e.message = p.toString();
      return PhotoResult.failed;
    }
    if (p.problem['reupload'] == true || p.code == 'FLD-409-004' || p.code == 'FLD-422-004' || p.code == 'FLD-413-002' || p.code == 'FLD-409-005') {
      e.status = 'REJECTED';
      e.uploadId = null;
      e.offset = 0;
      e.message = p.toString();
      return PhotoResult.rejected;
    }
    e.message = p.toString();
    return PhotoResult.failed;
  }
}

PhotoResult _verified(PhotoEntry e) {
  e.status = 'VERIFIED';
  e.offset = e.sizeBytes;
  e.message = null;
  return PhotoResult.verified;
}
