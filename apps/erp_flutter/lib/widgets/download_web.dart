import 'dart:async';
import 'dart:js_interop';
import 'dart:typed_data';

import 'package:web/web.dart' as web;

/// 브라우저 저장 — 돌려주는 값 = 파일 이름(브라우저가 저장 위치를 정한다)
Future<String?> saveBytes(Uint8List bytes, String name, String type) async {
  final blob = web.Blob([bytes.toJS].toJS, web.BlobPropertyBag(type: type));
  final url = web.URL.createObjectURL(blob);
  final a = web.HTMLAnchorElement()
    ..href = url
    ..download = name;
  web.document.body?.append(a);
  a.click();
  a.remove();
  web.URL.revokeObjectURL(url);
  return name;
}

/// 브라우저 파일 선택 → (이름, 바이트)
Future<(String, Uint8List)?> pickFile({String accept = ''}) {
  final c = Completer<(String, Uint8List)?>();
  final input = web.HTMLInputElement()
    ..type = 'file'
    ..accept = accept;
  input.onchange = (web.Event _) {
    final f = input.files?.item(0);
    if (f == null) {
      c.complete(null);
      return;
    }
    f.arrayBuffer().toDart.then((buf) => c.complete((f.name, buf.toDart.asUint8List())), onError: (_) => c.complete(null));
  }.toJS;
  input.click();
  return c.future;
}
