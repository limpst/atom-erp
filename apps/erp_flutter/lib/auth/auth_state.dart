import 'dart:convert';

import 'package:flutter/foundation.dart';

import '../api/config.dart';
import '../app/storage.dart';
import 'dev_users.dart';
import 'oidc.dart';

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
/// - oidc: Keycloak(atom-internal realm) 공개 PKCE 클라이언트. Authorization: Bearer <access token>.
class AuthState extends ChangeNotifier {
  AuthState({required this.mode, required this.store, OidcClient? oidc}) : _oidc = oidc ?? OidcClient();

  static const devKey = 'atom-erp.dev-session';

  final AuthMode mode;
  final KeyValueStore store;
  final OidcClient _oidc;
  Session? session;
  String? accessToken;
  bool ready = false;
  String? error;

  Future<void> init() async {
    if (mode == AuthMode.dev) {
      session = await _loadDev();
    } else {
      try {
        final t = await _oidc.restoreOrHandleCallback();
        _applyToken(t);
      } catch (e) {
        error = 'OIDC 오류: $e';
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
    accessToken = t?.accessToken;
    session = t == null ? null : sessionFromAccessToken(t.accessToken, fallbackName: t.name);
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

  bool hasRole(List<String> roles) => session != null && roles.any(session!.roles.contains);

  Future<void> switchDevUser(Session s) async {
    session = s;
    try {
      await store.write(devKey, jsonEncode(s.toJson()));
    } catch (_) {}
    notifyListeners();
  }

  Future<void> login() async {
    if (mode == AuthMode.oidc) await _oidc.login();
  }

  Future<void> logout() async {
    if (mode == AuthMode.oidc) {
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
