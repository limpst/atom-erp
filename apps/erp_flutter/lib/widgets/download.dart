import 'dart:typed_data';

import 'package:material_ui/material_ui.dart';

import '../api/http_client.dart';
import '../l10n/l10n.dart';
import 'common.dart';
import 'download_io.dart' if (dart.library.js_interop) 'download_web.dart' as impl;

/// Content-Disposition 에서 파일 이름(filename* 우선)
String filenameFrom(String? disposition, String fallback) {
  if (disposition == null) return fallback;
  final star = RegExp(r"filename\*\s*=\s*UTF-8''([^;]+)", caseSensitive: false).firstMatch(disposition);
  if (star != null) return Uri.decodeComponent(star.group(1)!.trim());
  final plain = RegExp(r'filename\s*=\s*"?([^";]+)"?', caseSensitive: false).firstMatch(disposition);
  return plain?.group(1)?.trim() ?? fallback;
}

/// 서버 파일 받기(HWPX · DXF · PDF 바이트 그대로). web 은 브라우저 저장, Android 는 앱 Downloads 폴더에 저장하고 경로를 알린다(묶음 AI).
Future<void> downloadFrom(BuildContext context, ApiClient c, String path, String fallback, {String method = 'GET', String accept = '*/*'}) async {
  final t = context.l10n;
  await act(context, () async {
    final r = await c.request(method, path, accept: '$accept, application/problem+json', asBytes: true);
    final name = filenameFrom(r.headers['content-disposition'], fallback);
    final saved = await impl.saveBytes(r.bytes ?? Uint8List(0), name, r.headers['content-type'] ?? 'application/octet-stream');
    final size = r.bytes?.length ?? 0;
    final sha = r.headers['x-content-sha256'] == null ? '' : ' · sha256 ${short(r.headers['x-content-sha256'], 12)}';
    return '${savedMessage(t, saved, name, size)}$sha';
  }, ok: (m) => m);
}

/// 저장 결과 문구: null = 저장 못 함, 이름과 같으면 브라우저 저장(web), 그 밖은 기기 경로(Android)
String savedMessage(AppLocalizations t, String? saved, String name, int size) => saved == null
    ? t.downloadNotSaved(name, size)
    : (saved == name ? t.downloadSaved(name, size) : t.downloadSavedAt(name, '$size', saved));

/// 바이트 저장 — web = 브라우저 저장(이름), Android = 파일 경로, 못 하면 null
Future<String?> saveBytes(Uint8List bytes, String name, String type) => impl.saveBytes(bytes, name, type);

/// 파일 고르기(업로드용) — web 만 지원, 그 밖은 null
Future<(String, Uint8List)?> pickFile({String accept = ''}) => impl.pickFile(accept: accept);
