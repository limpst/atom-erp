import 'dart:convert';
import 'dart:math';

import 'package:crypto/crypto.dart';
import 'package:http/http.dart' as http;

import '../api/config.dart';
import '../l10n/app_locale.dart';
import 'oidc_platform_stub.dart' if (dart.library.js_interop) 'oidc_platform_web.dart' as platform;

class OidcTokens {
  OidcTokens({required this.accessToken, this.idToken, this.refreshToken, this.expiresAt, this.name});
  final String accessToken;
  final String? idToken, refreshToken, name;
  final DateTime? expiresAt;
  bool get expired => expiresAt != null && DateTime.now().isAfter(expiresAt!);
  Map<String, dynamic> toJson() =>
      {'access_token': accessToken, 'id_token': idToken, 'refresh_token': refreshToken, 'expires_at': expiresAt?.toIso8601String()};
  factory OidcTokens.fromJson(Map<String, dynamic> j) => OidcTokens(
        accessToken: j['access_token'] as String,
        idToken: j['id_token'] as String?,
        refreshToken: j['refresh_token'] as String?,
        expiresAt: j['expires_at'] == null ? null : DateTime.tryParse('${j['expires_at']}'),
      );

  /// 토큰 끝점 응답(access_token · expires_in …) → 만료 시각을 [now] 기준으로 계산. refresh 응답에 refresh_token 이 없으면 이전 값.
  factory OidcTokens.fromTokenResponse(Map<String, dynamic> j, DateTime now, {String? previousRefreshToken}) => OidcTokens(
        accessToken: j['access_token'] as String,
        idToken: j['id_token'] as String?,
        refreshToken: (j['refresh_token'] as String?) ?? previousRefreshToken,
        expiresAt: now.add(Duration(seconds: (j['expires_in'] as num?)?.toInt() ?? 300)),
      );
}

/// Keycloak OIDC Authorization Code + PKCE(공개 클라이언트, 비밀값 없음) — erp-web oidc-client-ts 설정과 같은 값.
/// web: 리다이렉트 흐름(redirect_uri = `<origin>/auth/callback`), 토큰은 sessionStorage.
/// Android 는 [NativeOidcClient](oidc_native.dart — custom scheme redirect · 안전 저장 · refresh)를 쓴다.
class OidcClient {
  OidcClient({this.authority = kOidcAuthority, this.clientId = kOidcClientId, http.Client? httpClient})
      : _http = httpClient ?? http.Client();
  final String authority, clientId;
  final http.Client _http;
  static const _kTokens = 'atom-erp.oidc.tokens';
  static const _kVerifier = 'atom-erp.oidc.verifier';
  static const _kState = 'atom-erp.oidc.state';

  String get _origin => platform.currentUri().origin;
  String get redirectUri => '$_origin/auth/callback';

  static String _random(int n) {
    const cs = 'ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-._~';
    final r = Random.secure();
    return List.generate(n, (_) => cs[r.nextInt(cs.length)]).join();
  }

  static String challengeOf(String verifier) => base64Url.encode(sha256.convert(ascii.encode(verifier)).bytes).replaceAll('=', '');

  Future<void> login() async {
    if (!platform.supported) throw UnsupportedError(AppLocale.strings.authOidcUnsupported);
    final verifier = _random(64), state = _random(24);
    platform.sessionSet(_kVerifier, verifier);
    platform.sessionSet(_kState, state);
    final url = Uri.parse('$authority/protocol/openid-connect/auth').replace(queryParameters: {
      'client_id': clientId,
      'redirect_uri': redirectUri,
      'response_type': 'code',
      'scope': 'openid profile email',
      'code_challenge': challengeOf(verifier),
      'code_challenge_method': 'S256',
      'state': state,
    });
    platform.redirect(url.toString());
  }

  /// 콜백(/auth/callback?code=…)이면 토큰 교환, 아니면 저장된 토큰 복원
  Future<OidcTokens?> restoreOrHandleCallback() async {
    if (!platform.supported) return null;
    final u = platform.currentUri();
    if (u.path == '/auth/callback' && u.queryParameters['code'] != null) {
      final state = platform.sessionGet(_kState);
      if (state != null && u.queryParameters['state'] != state) throw StateError(AppLocale.strings.authStateMismatch);
      final res = await _http.post(Uri.parse('$authority/protocol/openid-connect/token'), body: {
        'grant_type': 'authorization_code',
        'code': u.queryParameters['code']!,
        'redirect_uri': redirectUri,
        'client_id': clientId,
        'code_verifier': platform.sessionGet(_kVerifier) ?? '',
      });
      platform.replaceUrl('/');
      if (res.statusCode != 200) throw StateError(AppLocale.strings.authTokenExchangeFailed('${res.statusCode}'));
      final j = jsonDecode(res.body) as Map<String, dynamic>;
      final t = OidcTokens(
        accessToken: j['access_token'] as String,
        idToken: j['id_token'] as String?,
        refreshToken: j['refresh_token'] as String?,
        expiresAt: DateTime.now().add(Duration(seconds: (j['expires_in'] as num?)?.toInt() ?? 300)),
      );
      platform.sessionSet(_kTokens, jsonEncode(t.toJson()));
      return t;
    }
    final raw = platform.sessionGet(_kTokens);
    if (raw == null) return null;
    final t = OidcTokens.fromJson(jsonDecode(raw) as Map<String, dynamic>);
    return t.expired ? null : t;
  }

  Future<void> logout() async {
    final idToken = platform.sessionGet(_kTokens) == null
        ? null
        : OidcTokens.fromJson(jsonDecode(platform.sessionGet(_kTokens)!) as Map<String, dynamic>).idToken;
    platform.sessionRemove(_kTokens);
    platform.redirect(Uri.parse('$authority/protocol/openid-connect/logout').replace(queryParameters: {
      'client_id': clientId,
      'post_logout_redirect_uri': '$_origin/',
      'id_token_hint': ?idToken,
    }).toString());
  }
}
