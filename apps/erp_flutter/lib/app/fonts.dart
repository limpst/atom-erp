import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';

/// 앱 내장 한글 글꼴 이름(pubspec.yaml flutter.fonts) — Noto Sans KR Regular(400) · Bold(700), SIL OFL 1.1.
/// web 이 처음 그릴 때 Google Fonts(fonts.gstatic.com)에서 글꼴을 받지 않도록 앱 묶음에 넣었다(내부망 배포 대비).
const String kAppFontFamily = 'NotoSansKR';

/// 글꼴 라이선스 파일(앱 묶음 안)
const String kFontLicenseAsset = 'assets/fonts/OFL.txt';

/// Flutter 라이선스 화면(showLicensePage)에 Noto Sans KR 의 OFL 전문을 등록한다
void registerFontLicenses() {
  LicenseRegistry.addLicense(() async* {
    final text = await rootBundle.loadString(kFontLicenseAsset);
    yield LicenseEntryWithLineBreaks(const ['Noto Sans KR'], text);
  });
}
