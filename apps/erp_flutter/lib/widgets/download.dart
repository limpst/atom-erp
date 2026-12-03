import 'dart:typed_data';

import 'package:material_ui/material_ui.dart';

import '../api/http_client.dart';
import '../l10n/l10n.dart';
import 'common.dart';
import 'download_stub.dart' if (dart.library.js_interop) 'download_web.dart' as impl;

/// Content-Disposition 에서 파일 이름(filename* 우선)
String filenameFrom(String? disposition, String fallback) {
  if (disposition == null) return fallback;
  final star = RegExp(r"filename\*\s*=\s*UTF-8''([^;]+)", caseSensitive: false).firstMatch(disposition);
  if (star != null) return Uri.decodeComponent(star.group(1)!.trim());
  final plain = RegExp(r'filename\s*=\s*"?([^";]+)"?', caseSensitive: false).firstMatch(disposition);
  return plain?.group(1)?.trim() ?? fallback;
}

/// 서버 파일 받기(HWPX · DXF · PDF 바이트 그대로). web 은 브라우저 저장, Android 는 앱 문서 폴더 대신 크기 · 해시만 알림(다음 단계).
Future<void> downloadFrom(BuildContext context, ApiClient c, String path, String fallback, {String method = 'GET', String accept = '*/*'}) async {
  final t = context.l10n;
  await act(context, () async {
    final r = await c.request(method, path, accept: '$accept, application/problem+json', asBytes: true);
    final name = filenameFrom(r.headers['content-disposition'], fallback);
    final saved = impl.saveBytes(r.bytes ?? Uint8List(0), name, r.headers['content-type'] ?? 'application/octet-stream');
    final size = r.bytes?.length ?? 0;
    final sha = r.headers['x-content-sha256'] == null ? '' : ' · sha256 ${short(r.headers['x-content-sha256'], 12)}';
    return '${saved ? t.downloadSaved(name, size) : t.downloadNotSaved(name, size)}$sha';
  }, ok: (m) => m);
}

bool saveBytes(Uint8List bytes, String name, String type) => impl.saveBytes(bytes, name, type);

/// 파일 고르기(업로드용) — web 만 지원, 그 밖은 null
Future<(String, Uint8List)?> pickFile({String accept = ''}) => impl.pickFile(accept: accept);
