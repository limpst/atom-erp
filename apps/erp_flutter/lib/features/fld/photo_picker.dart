import 'dart:typed_data';

import 'package:image_picker/image_picker.dart';

/// 고른(찍은) 사진 1장
class PickedPhoto {
  const PickedPhoto(this.name, this.bytes);
  final String name;
  final Uint8List bytes;
}

/// 사진 고르기 함수 — camera = true 면 카메라, false 면 갤러리(web 은 파일 선택, 모바일 브라우저는 카메라 앱).
/// 화면 시험은 가짜 함수를 넘긴다.
typedef PhotoPicker = Future<PickedPhoto?> Function({required bool camera});

/// image_picker(Android · web). 원본을 그대로 받는다(크기 줄이기 · 재압축 없음 — 서버가 원본 SHA-256 을 증거로 남긴다).
Future<PickedPhoto?> pickPhotoWithImagePicker({required bool camera}) async {
  final x = await ImagePicker().pickImage(source: camera ? ImageSource.camera : ImageSource.gallery, requestFullMetadata: false);
  if (x == null) return null;
  return PickedPhoto(x.name, await x.readAsBytes());
}
