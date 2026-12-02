import 'dart:typed_data';

import 'blob_store_io.dart' if (dart.library.js_interop) 'blob_store_web.dart' as impl;

/// 큰 바이트(사진 원본 · 도면 그림)를 기기에 두는 저장소. 키 → 바이트.
/// KeyValueStore(localStorage · SharedPreferences)는 문자열 몇 MB 가 한도라 사진을 넣지 않는다.
/// - Android: 앱 지원 폴더(`getApplicationSupportDirectory()/fld_blobs`) 파일 — 앱을 지우기 전까지 남는다
/// - web: IndexedDB(`atom-erp-fld` DB, `blobs` store) — 같은 origin 에서 탭을 닫아도 남는다
abstract class BlobStore {
  Future<void> put(String key, Uint8List bytes);
  Future<Uint8List?> get(String key);
  Future<void> delete(String key);

  /// 플랫폼 기본 저장소(처음 쓸 때 폴더 · DB 를 연다)
  factory BlobStore.platform() => impl.createPlatformBlobStore();
}

/// 시험 · 대체용 메모리 저장소
class MemoryBlobStore implements BlobStore {
  final Map<String, Uint8List> data = {};
  @override
  Future<void> put(String key, Uint8List bytes) async => data[key] = Uint8List.fromList(bytes);
  @override
  Future<Uint8List?> get(String key) async => data[key];
  @override
  Future<void> delete(String key) async => data.remove(key);
}
