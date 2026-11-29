import 'dart:typed_data';

bool saveBytes(Uint8List bytes, String name, String type) => false;

/// 파일 고르기(업로드) — web 이 아닌 곳에서는 지원하지 않는다
Future<(String, Uint8List)?> pickFile({String accept = ''}) async => null;
