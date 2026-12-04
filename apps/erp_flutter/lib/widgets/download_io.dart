import 'dart:io';
import 'dart:typed_data';

import 'package:path_provider/path_provider.dart';

/// Android(그리고 데스크톱 · 시험 VM) 파일 저장 — 묶음 AI(2026-12-04, erp-web 삭제 조건 "Android 파일 저장").
/// 저장 폴더: 앱 Downloads 폴더(Android = Android/data/<패키지>/files/Download), 없으면 앱 문서 폴더.
/// 시험에서 [saveDirectory] 를 바꾼다. plugin 이 없으면(widget test) null → 저장 못 함 알림.
Future<Directory?> Function() saveDirectory = _defaultSaveDirectory;

Future<Directory?> _defaultSaveDirectory() async {
  try {
    return await getDownloadsDirectory() ?? await getApplicationDocumentsDirectory();
  } catch (_) {
    return null;
  }
}

/// 파일 이름에서 경로 · 제어 문자를 뺀다(서버 Content-Disposition 이름이 폴더 밖을 가리키지 않게)
String safeFileName(String name) {
  final base = name.split(RegExp(r'[/\\]')).last.replaceAll(RegExp(r'[\x00-\x1f<>:"|?*]'), '_').trim();
  return base.isEmpty || base == '.' || base == '..' ? 'download' : base;
}

/// 같은 이름이 있으면 "이름 (1).확장자" 처럼 번호를 붙인다
File uniqueFile(Directory dir, String name) {
  final dot = name.lastIndexOf('.');
  final stem = dot > 0 ? name.substring(0, dot) : name;
  final ext = dot > 0 ? name.substring(dot) : '';
  var f = File('${dir.path}/$name');
  for (var i = 1; f.existsSync(); i++) {
    f = File('${dir.path}/$stem ($i)$ext');
  }
  return f;
}

/// 바이트를 파일로 저장하고 경로를 돌려준다. 못 하면 null.
Future<String?> saveBytes(Uint8List bytes, String name, String type) async {
  try {
    final dir = await saveDirectory();
    if (dir == null) return null;
    await dir.create(recursive: true);
    final f = uniqueFile(dir, safeFileName(name));
    await f.writeAsBytes(bytes, flush: true);
    return f.path;
  } catch (_) {
    return null;
  }
}

/// 파일 고르기(업로드) — web 이 아닌 곳에서는 지원하지 않는다
Future<(String, Uint8List)?> pickFile({String accept = ''}) async => null;
