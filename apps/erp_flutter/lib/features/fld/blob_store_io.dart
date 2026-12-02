import 'dart:io';
import 'dart:typed_data';

import 'package:path_provider/path_provider.dart';

import 'blob_store.dart';

BlobStore createPlatformBlobStore() => FileBlobStore();

/// Android(그리고 데스크톱) — 앱 지원 폴더의 파일. 폴더는 처음 쓸 때 찾는다(시험에서 만들기만 해도 plugin 을 부르지 않게).
class FileBlobStore implements BlobStore {
  FileBlobStore({Future<Directory> Function()? root}) : _root = root ?? getApplicationSupportDirectory;
  final Future<Directory> Function() _root;
  Directory? _dir;

  Future<File> _file(String key) async {
    _dir ??= await Directory('${(await _root()).path}/fld_blobs').create(recursive: true);
    return File('${_dir!.path}/${key.replaceAll(RegExp(r'[^A-Za-z0-9._-]'), '_')}');
  }

  @override
  Future<void> put(String key, Uint8List bytes) async {
    final f = await _file(key);
    // 끊겨도 반쪽 파일이 남지 않게 임시 파일에 쓰고 이름을 바꾼다
    final tmp = File('${f.path}.part');
    await tmp.writeAsBytes(bytes, flush: true);
    await tmp.rename(f.path);
  }

  @override
  Future<Uint8List?> get(String key) async {
    final f = await _file(key);
    return await f.exists() ? await f.readAsBytes() : null;
  }

  @override
  Future<void> delete(String key) async {
    final f = await _file(key);
    if (await f.exists()) await f.delete();
  }
}
