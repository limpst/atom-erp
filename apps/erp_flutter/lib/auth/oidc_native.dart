import 'dart:async';
import 'dart:convert';

import 'package:flutter_appauth/flutter_appauth.dart';
import 'package:http/http.dart' as http;

import '../api/config.dart';
import '../l10n/app_locale.dart';
import 'oidc.dart';
import 'token_store.dart';

/// Android OIDC 클라이언트 ID. Keycloak atom-internal 의 공개 PKCE 클라이언트 `field-app`(현장 앱, offline_access 허용).
const String kOidcNativeClientId = String.fromEnvironment('ERP_OIDC_NATIVE_CLIENT_ID', defaultValue: 'field-app');

/// Android custom scheme redirect. Keycloak client 의 redirectUris 와
/// android/app/build.gradle.kts 의 appAuthRedirectScheme(= ':' 앞부분)과 같아야 한다.
const String kOidcNativeRedirect = String.fromEnvironment('ERP_OIDC_REDIRECT', defaultValue: 'com.atomeng.erp:/oauth2redirect');

/// 브라우저(Custom Tab) 로그인 결과: authorization code + 그 요청에 쓴 PKCE code_verifier
class AuthCode {
  const AuthCode(this.code, this.codeVerifier);
  final String code;
  final String codeVerifier;
}

/// 브라우저 로그인 단계(시험에서는 가짜로 바꾼다)
typedef AuthorizeFn = Future<AuthCode> Function(Uri authorizationEndpoint, Uri tokenEndpoint, String clientId,
    String redirectUri, List<String> scopes);

/// 실제 Android 구현: AppAuth 가 Custom Tab 을 열고 PKCE(S256) code_verifier · state · nonce 를 만든다.
/// 토큰 교환은 [NativeOidcClient] 가 Dart 로 한다(교환 · refresh 를 한 곳에서 시험하려고).
Future<AuthCode> appAuthAuthorize(
    Uri authorizationEndpoint, Uri tokenEndpoint, String clientId, String redirectUri, List<String> scopes) async {
  final r = await const FlutterAppAuth().authorize(AuthorizationRequest(
    clientId,
    redirectUri,
    serviceConfiguration: AuthorizationServiceConfiguration(
      authorizationEndpoint: authorizationEndpoint.toString(),
      tokenEndpoint: tokenEndpoint.toString(),
    ),
    scopes: scopes,
    // dev Keycloak(http://10.0.2.2:8180)만 허용. 운영 authority 는 https
    allowInsecureConnections: authorizationEndpoint.scheme == 'http',
  ));
  final code = r.authorizationCode, verifier = r.codeVerifier;
  if (code == null || verifier == null) throw StateError(AppLocale.strings.authNoCode);
  return AuthCode(code, verifier);
}

/// refresh token 이 거절됨(만료 · 폐기) — 다시 로그인해야 한다
class OidcRefreshRejected implements Exception {
  OidcRefreshRejected(this.status, this.body);
  final int status;
  final String body;
  @override
  String toString() => AppLocale.strings.authRefreshRejected('$status');
}

/// Android OIDC: Authorization Code + PKCE(공개 클라이언트, 비밀값 없음) · custom scheme redirect ·
/// 토큰은 [TokenStore](flutter_secure_storage) · access token 만료 전 refresh_token 으로 갱신.
class NativeOidcClient {
  NativeOidcClient({
    this.authority = kOidcAuthority,
    this.clientId = kOidcNativeClientId,
    this.redirectUri = kOidcNativeRedirect,
    TokenStore? store,
    http.Client? httpClient,
    AuthorizeFn? authorize,
    DateTime Function()? now,
  })  : store = store ?? SecureTokenStore(),
        _http = httpClient ?? http.Client(),
        _authorize = authorize ?? appAuthAuthorize,
        _now = now ?? DateTime.now;

  final String authority, clientId, redirectUri;
  final TokenStore store;
  final http.Client _http;
  final AuthorizeFn _authorize;
  final DateTime Function() _now;

  /// offline_access: 현장에서 오래 쓰는 refresh token(field-app 의 offline 세션 유휴 30일)
  static const scopes = ['openid', 'profile', 'offline_access'];

  /// 만료 이만큼 전에 갱신한다
  static const refreshSkew = Duration(seconds: 30);

  Uri get authorizationEndpoint => Uri.parse('$authority/protocol/openid-connect/auth');
  Uri get tokenEndpoint => Uri.parse('$authority/protocol/openid-connect/token');
  Uri get logoutEndpoint => Uri.parse('$authority/protocol/openid-connect/logout');

  bool needsRefresh(OidcTokens t) => t.expiresAt != null && _now().add(refreshSkew).isAfter(t.expiresAt!);

  /// 브라우저 로그인 → code 교환 → 안전 저장
  Future<OidcTokens> login() async {
    final c = await _authorize(authorizationEndpoint, tokenEndpoint, clientId, redirectUri, scopes);
    final res = await _http.post(tokenEndpoint, body: {
      'grant_type': 'authorization_code',
      'code': c.code,
      'redirect_uri': redirectUri,
      'client_id': clientId,
      'code_verifier': c.codeVerifier,
    });
    if (res.statusCode != 200) throw StateError(AppLocale.strings.authTokenExchangeFailed('${res.statusCode}'));
    final t = OidcTokens.fromTokenResponse(jsonDecode(res.body) as Map<String, dynamic>, _now());
    await _save(t);
    return t;
  }

  /// 앱 시작: 저장된 토큰 → 아직 유효하면 그대로, 곧 만료면 refresh. 거절되면 지우고 null(다시 로그인).
  /// 네트워크 오류면 지우지 않고 null — 다음 시작 때 다시 시도한다(현장 오프라인).
  Future<OidcTokens?> restore() async {
    final t = await read();
    if (t == null) return null;
    if (!needsRefresh(t)) return t;
    if (t.refreshToken == null) {
      await store.delete();
      return null;
    }
    try {
      return await refresh(t);
    } catch (_) {
      // OidcRefreshRejected 면 refresh() 가 이미 지웠다. 그 밖(네트워크)은 남겨 둔다.
      return null;
    }
  }

  Future<OidcTokens?> read() async {
    final raw = await store.read();
    if (raw == null) return null;
    try {
      return OidcTokens.fromJson(jsonDecode(raw) as Map<String, dynamic>);
    } catch (_) {
      await store.delete();
      return null;
    }
  }

  /// refresh_token grant. 응답에 새 refresh token 이 없으면 이전 것을 그대로 쓴다.
  /// 400 · 401(invalid_grant 등)이면 저장 토큰을 지우고 [OidcRefreshRejected].
  Future<OidcTokens> refresh(OidcTokens current) async {
    final rt = current.refreshToken;
    if (rt == null) throw OidcRefreshRejected(0, AppLocale.strings.authNoRefreshToken);
    final res = await _http.post(tokenEndpoint, body: {
      'grant_type': 'refresh_token',
      'refresh_token': rt,
      'client_id': clientId,
    });
    if (res.statusCode == 400 || res.statusCode == 401) {
      await store.delete();
      throw OidcRefreshRejected(res.statusCode, res.body);
    }
    if (res.statusCode != 200) throw StateError(AppLocale.strings.authRefreshFailed('${res.statusCode}'));
    final t = OidcTokens.fromTokenResponse(jsonDecode(res.body) as Map<String, dynamic>, _now(), previousRefreshToken: rt);
    await _save(t);
    return t;
  }

  /// 로그아웃: 기기 토큰을 먼저 지우고, Keycloak 세션 종료는 refresh token 으로 시도(실패해도 기기에는 남지 않음)
  Future<void> logout() async {
    final t = await read();
    await store.delete();
    final rt = t?.refreshToken;
    if (rt == null) return;
    try {
      await _http.post(logoutEndpoint, body: {'client_id': clientId, 'refresh_token': rt});
    } catch (_) {}
  }

  Future<void> _save(OidcTokens t) => store.write(jsonEncode(t.toJson()));
}
