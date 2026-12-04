import 'package:flutter/foundation.dart' show kIsWeb;

/// 빌드 때 바꾸는 값(--dart-define). 비밀값은 넣지 않는다.
const String kApiBaseDefine = String.fromEnvironment('ERP_API_BASE');
const String kAuthModeDefine = String.fromEnvironment('ERP_AUTH_MODE', defaultValue: 'dev');
const String kOidcAuthority =
    String.fromEnvironment('ERP_OIDC_AUTHORITY', defaultValue: 'http://localhost:8180/realms/atom-internal');
const String kOidcClientId = String.fromEnvironment('ERP_OIDC_CLIENT_ID', defaultValue: 'erp-web');

/// Android 에뮬레이터에서 호스트 PC 의 127.0.0.1 = 10.0.2.2
const String kAndroidDefaultBase = 'http://10.0.2.2:8081';

/// API base URL 결정.
/// 1) --dart-define=ERP_API_BASE=... 가 있으면 그 값
/// 2) web 이면 페이지와 같은 origin(서버가 Flutter web 을 같이 서빙)
/// 3) 그 밖(Android)은 http://10.0.2.2:8081
String resolveApiBase({String define = kApiBaseDefine, bool? isWeb, Uri? pageUri}) {
  final d = define.trim();
  if (d.isNotEmpty) return d.endsWith('/') ? d.substring(0, d.length - 1) : d;
  if (isWeb ?? kIsWeb) {
    final u = pageUri ?? Uri.base;
    return u.hasAuthority ? u.origin : '';
  }
  return kAndroidDefaultBase;
}
