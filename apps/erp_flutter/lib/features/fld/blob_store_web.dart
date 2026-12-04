import 'dart:async';
import 'dart:js_interop';
import 'dart:typed_data';

import 'package:web/web.dart' as web;

import '../../l10n/app_locale.dart';
import 'blob_store.dart';

BlobStore createPlatformBlobStore() => IndexedDbBlobStore();

/// web — IndexedDB `atom-erp-fld` / store `blobs`. 값은 Uint8Array 그대로(문자열 변환 없음).
/// localStorage(5 MB 안팎)와 달리 브라우저 디스크 한도까지 쓸 수 있어 사진 원본을 오프라인으로 보관한다.
class IndexedDbBlobStore implements BlobStore {
  static const _db = 'atom-erp-fld';
  static const _store = 'blobs';
  Future<web.IDBDatabase>? _open;

  Future<web.IDBDatabase> _database() => _open ??= () {
        final c = Completer<web.IDBDatabase>();
        final req = web.window.indexedDB.open(_db, 1);
        req.onupgradeneeded = ((web.Event _) {
          final db = req.result as web.IDBDatabase;
          if (!db.objectStoreNames.contains(_store)) db.createObjectStore(_store);
        }).toJS;
        req.onsuccess = ((web.Event _) => c.complete(req.result as web.IDBDatabase)).toJS;
        req.onerror = ((web.Event _) => c.completeError(StateError(AppLocale.strings.fldQIdbOpenFailed('${req.error?.message}')))).toJS;
        return c.future;
      }();

  Future<JSAny?> _run(String mode, web.IDBRequest Function(web.IDBObjectStore s) op) async {
    final db = await _database();
    final tx = db.transaction(_store.toJS, mode);
    final req = op(tx.objectStore(_store));
    final c = Completer<JSAny?>();
    req.onsuccess = ((web.Event _) => c.complete(req.result)).toJS;
    req.onerror = ((web.Event _) => c.completeError(StateError(AppLocale.strings.fldQIdbFailed(mode, '${req.error?.message}')))).toJS;
    return c.future;
  }

  @override
  Future<void> put(String key, Uint8List bytes) => _run('readwrite', (s) => s.put(bytes.toJS, key.toJS));

  @override
  Future<Uint8List?> get(String key) async {
    final v = await _run('readonly', (s) => s.get(key.toJS));
    if (v == null) return null;
    return (v as JSUint8Array).toDart;
  }

  @override
  Future<void> delete(String key) => _run('readwrite', (s) => s.delete(key.toJS));
}
