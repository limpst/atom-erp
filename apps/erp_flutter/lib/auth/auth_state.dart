import 'dart:async';
import 'dart:convert';

import 'package:flutter/foundation.dart';

import '../api/config.dart';
import '../app/storage.dart';
import '../l10n/app_locale.dart';
import 'dev_users.dart';
import 'oidc.dart';
import 'oidc_native.dart';
import 'token_store.dart';

const allRoles = ['EXEC', 'SALES', 'PM', 'ENG', 'QA', 'ADMIN', 'LABELER', 'CUSTOMER', 'SYSADMIN', 'EMPLOYEE', 'FIN', 'AUDITOR'];

enum AuthMode { dev, oidc }

AuthMode authModeFrom(String s) => s.toLowerCase() == 'oidc' ? AuthMode.oidc : AuthMode.dev;

class Session {
  const Session({required this.actorId, required this.name, required this.roles, this.clientOrgId});

  /// 직원 ID(X-Actor-Id / 토큰 eid)
  final String actorId;
  final String name;
  final List<String> roles;
  final String? clientOrgId;

  bool get isCustomer => roles.contains('CUSTOMER');

  Map<String, dynamic> toJson() => {'actorId': actorId, 'name': name, 'roles': roles, if (clientOrgId != null) 'clientOrgId': clientOrgId};
  factory Session.fromJson(Map<String, dynamic> j) => Session(
        actorId: j['actorId'] as String,
        name: (j['name'] ?? '') as String,
        roles: ((j['roles'] as List?) ?? const []).map((e) => '$e').toList(),
        clientOrgId: j['clientOrgId'] as String?,
      );
  factory Session.fromDev(DevUser u, {String? clientOrgId}) => Session(actorId: u.id, name: u.name, roles: u.roles, clientOrgId: clientOrgId);
}

/// 인증 상태 — erp-web src/auth/auth.tsx 와 같은 두 방식.
/// - dev: local-noauth 서버. 선택한 합성 사용자를 X-Actor-Id · X-Roles(· X-Client-Org-Id) 헤더로 보낸다.
/// - oidc: Keycloak(atom-internal realm) 공개 PKCE 클라이언트. `Authorization: Bearer <access token>`.
///   web = 리다이렉트 흐름(sessionStorage), Android = [NativeOidcClient](custom scheme · 안전 저장 · refresh 예약).
class AuthState extends ChangeNotifier {
  AuthState({required this.mode, required this.store, OidcClient? oidc, NativeOidcClient? nativeOidc, bool? native})
      : _oidc = oidc ?? OidcClient(),
        _nativeClient = nativeOidc,
        _native = native ?? !kIsWeb;

  static const devKey = 'atom-erp.dev-session';

  final AuthMode mode;
  final KeyValueStore store;
  final OidcClient _oidc;
  final bool _native;
  NativeOidcClient? _nativeClient;
  Timer? _refreshTimer;
  OidcTokens? _tokens;

  /// Android OIDC 를 쓰는가(oidc 모드 + web 아님)
  bool get usesNativeOidc => mode == AuthMode.oidc && _native;
  NativeOidcClient get _nat => _nativeClient ??= NativeOidcClient(store: SecureTokenStore());

  /// 현재 토큰의 만료 시각(Android refresh 예약 확인용)
  DateTime? get tokenExpiresAt => _tokens?.expiresAt;
  Session? session;
  String? accessToken;
  bool ready = false;
  String? error;

  Future<void> init() async {
    if (mode == AuthMode.dev) {
      session = await _loadDev();
    } else {
      try {
        final t = usesNativeOidc ? await _nat.restore() : await _oidc.restoreOrHandleCallback();
        _applyToken(t);
      } catch (e) {
        error = AppLocale.strings.authOidcError('$e');
      }
    }
    ready = true;
    notifyListeners();
  }

  Future<Session> _loadDev() async {
    try {
      final raw = await store.read(devKey);
      if (raw != null) return Session.fromJson((jsonDecode(raw) as Map).cast<String, dynamic>());
    } catch (_) {}
    return Session.fromDev(devUsers.first);
  }

  void _applyToken(OidcTokens? t) {
    _tokens = t;
    accessToken = t?.accessToken;
    session = t == null ? null : sessionFromAccessToken(t.accessToken, fallbackName: t.name);
    _scheduleRefresh();
  }

  /// Android: access token 만료 30초 전에 refresh_token 으로 갱신을 예약한다
  void _scheduleRefresh() {
    _refreshTimer?.cancel();
    _refreshTimer = null;
    final t = _tokens;
    if (!usesNativeOidc || t == null || t.refreshToken == null || t.expiresAt == null) return;
    var wait = t.expiresAt!.difference(DateTime.now()) - NativeOidcClient.refreshSkew;
    if (wait.isNegative) wait = Duration.zero;
    _refreshTimer = Timer(wait, () => refreshNow());
  }

  /// Android: 지금 갱신. 거절(만료 · 폐기)이면 로그아웃 상태로, 네트워크 오류면 그대로 두고 1분 뒤 다시.
  Future<bool> refreshNow() async {
    final t = _tokens;
    if (!usesNativeOidc || t == null) return false;
    try {
      _applyToken(await _nat.refresh(t));
      error = null;
      notifyListeners();
      return true;
    } on OidcRefreshRejected catch (e) {
      _applyToken(null);
      error = AppLocale.strings.authSessionExpired('$e');
      notifyListeners();
      return false;
    } catch (_) {
      _refreshTimer?.cancel();
      _refreshTimer = Timer(const Duration(minutes: 1), () => refreshNow());
      return false;
    }
  }

  /// 요청 헤더(ApiClient.headerProvider)
  Map<String, String> headers() {
    if (mode == AuthMode.oidc) return accessToken == null ? const {} : {'Authorization': 'Bearer $accessToken'};
    final s = session;
    if (s == null) return const {};
    return {
      'X-Actor-Id': s.actorId,
      'X-Roles': s.roles.join(','),
      if (s.clientOrgId != null) 'X-Client-Org-Id': s.clientOrgId!,
    };
  }

  @override
  void dispose() {
    _refreshTimer?.cancel();
    super.dispose();
  }

  bool hasRole(List<String> roles) => session != null && roles.any(session!.roles.contains);

  Future<void> switchDevUser(Session s) async {
    session = s;
    try {
      await store.write(devKey, jsonEncode(s.toJson()));
    } catch (_) {}
    notifyListeners();
  }

  Future<void> login() async {
    if (usesNativeOidc) {
      try {
        _applyToken(await _nat.login());
        error = null;
      } catch (e) {
        error = AppLocale.strings.authLoginFailed('$e');
      }
      notifyListeners();
      return;
    }
    if (mode == AuthMode.oidc) await _oidc.login();
  }

  Future<void> logout() async {
    if (usesNativeOidc) {
      await _nat.logout();
      _applyToken(null);
      notifyListeners();
    } else if (mode == AuthMode.oidc) {
      await _oidc.logout();
    } else {
      session = null;
      notifyListeners();
    }
  }
}

/// access token(JWT) payload 의 eid · roles · name 으로 세션을 만든다(erp-web sessionFromOidc 와 같음)
Session? sessionFromAccessToken(String token, {String? fallbackName}) {
  try {
    final parts = token.split('.');
    if (parts.length < 2) return null;
    final p = jsonDecode(utf8.decode(base64Url.decode(base64Url.normalize(parts[1])))) as Map<String, dynamic>;
    final roles = ((p['roles'] as List?) ?? const []).map((e) => '$e').where(allRoles.contains).toList();
    return Session(
      actorId: (p['eid'] ?? p['sub'] ?? '') as String,
      name: (p['name'] ?? p['preferred_username'] ?? fallbackName ?? p['sub'] ?? '') as String,
      roles: roles,
    );
  } catch (_) {
    return null;
  }
}

AuthMode get configuredAuthMode => authModeFrom(kAuthModeDefine);
