import 'dart:convert';

import 'package:erp_flutter/app/storage.dart';
import 'package:erp_flutter/auth/auth_state.dart';
import 'package:erp_flutter/auth/oidc.dart';
import 'package:erp_flutter/auth/oidc_native.dart';
import 'package:erp_flutter/auth/token_store.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';

/// 합성 JWT(서명 없음) — payload 의 eid · roles · name 만 쓴다
String jwt(Map<String, dynamic> payload) =>
    '${base64Url.encode(utf8.encode('{"alg":"none"}')).replaceAll('=', '')}.'
    '${base64Url.encode(utf8.encode(jsonEncode(payload))).replaceAll('=', '')}.sig';

void main() {
  const authority = 'https://kc.example.test/realms/atom-internal';
  final t0 = DateTime.utc(2026, 12, 3, 9);

  group('NativeOidcClient (Android OIDC)', () {
    late MemoryTokenStore store;
    late List<http.Request> calls;
    late DateTime now;

    NativeOidcClient client(Future<http.Response> Function(http.Request r) handler) => NativeOidcClient(
          authority: authority,
          store: store,
          now: () => now,
          httpClient: MockClient((r) {
            calls.add(r);
            return handler(r);
          }),
          authorize: (authz, token, clientId, redirect, scopes) async {
            expect(authz.toString(), '$authority/protocol/openid-connect/auth');
            expect(token.toString(), '$authority/protocol/openid-connect/token');
            expect(clientId, 'field-app');
            expect(redirect, 'com.atomeng.erp:/oauth2redirect');
            expect(scopes, contains('offline_access'));
            return const AuthCode('code-1', 'verifier-1');
          },
        );

    setUp(() {
      store = MemoryTokenStore();
      calls = [];
      now = t0;
    });

    test('login: code + PKCE verifier 로 교환하고 안전 저장소에 저장', () async {
      final c = client((r) async => http.Response(
          jsonEncode({'access_token': 'at-1', 'refresh_token': 'rt-1', 'id_token': 'id-1', 'expires_in': 300}), 200));
      final t = await c.login();
      expect(t.accessToken, 'at-1');
      expect(t.expiresAt, t0.add(const Duration(seconds: 300)));
      final body = Uri.splitQueryString(calls.single.body);
      expect(body['grant_type'], 'authorization_code');
      expect(body['code'], 'code-1');
      expect(body['code_verifier'], 'verifier-1');
      expect(body['client_id'], 'field-app');
      expect(body.containsKey('client_secret'), isFalse, reason: '공개 클라이언트 — 비밀값 없음');
      final saved = jsonDecode(store.value!) as Map<String, dynamic>;
      expect(saved['refresh_token'], 'rt-1');
    });

    test('restore: 유효한 토큰은 그대로(네트워크 호출 없음)', () async {
      store.value = jsonEncode(OidcTokens(accessToken: 'at', refreshToken: 'rt', expiresAt: t0.add(const Duration(minutes: 5))).toJson());
      final t = await client((r) async => fail('호출하면 안 됨')).restore();
      expect(t!.accessToken, 'at');
      expect(calls, isEmpty);
    });

    test('restore: 만료 30초 안이면 refresh_token 으로 갱신, 새 refresh token 이 없으면 이전 값 유지', () async {
      store.value = jsonEncode(OidcTokens(accessToken: 'old', refreshToken: 'rt-old', expiresAt: t0.add(const Duration(seconds: 10))).toJson());
      final t = await client((r) async => http.Response(jsonEncode({'access_token': 'new', 'expires_in': 600}), 200)).restore();
      expect(t!.accessToken, 'new');
      expect(t.refreshToken, 'rt-old');
      expect(t.expiresAt, t0.add(const Duration(seconds: 600)));
      final body = Uri.splitQueryString(calls.single.body);
      expect(body['grant_type'], 'refresh_token');
      expect(body['refresh_token'], 'rt-old');
      expect((jsonDecode(store.value!) as Map)['access_token'], 'new');
    });

    test('refresh 거절(400 invalid_grant) → 저장 토큰 삭제 · 다시 로그인 필요', () async {
      store.value = jsonEncode(OidcTokens(accessToken: 'old', refreshToken: 'rt', expiresAt: t0.subtract(const Duration(minutes: 1))).toJson());
      final c = client((r) async => http.Response('{"error":"invalid_grant"}', 400));
      expect(await c.restore(), isNull);
      expect(store.value, isNull);
    });

    test('refresh 네트워크 오류 → null 이지만 토큰은 남긴다(현장 오프라인, 다음에 다시)', () async {
      store.value = jsonEncode(OidcTokens(accessToken: 'old', refreshToken: 'rt', expiresAt: t0.subtract(const Duration(minutes: 1))).toJson());
      final c = client((r) async => throw http.ClientException('offline'));
      expect(await c.restore(), isNull);
      expect(store.value, isNotNull);
    });

    test('refresh token 없이 만료 → 삭제', () async {
      store.value = jsonEncode(OidcTokens(accessToken: 'old', expiresAt: t0.subtract(const Duration(minutes: 1))).toJson());
      expect(await client((r) async => fail('호출하면 안 됨')).restore(), isNull);
      expect(store.value, isNull);
    });

    test('깨진 저장값은 지운다', () async {
      store.value = '{not json';
      expect(await client((r) async => fail('호출하면 안 됨')).restore(), isNull);
      expect(store.value, isNull);
    });

    test('logout: 기기 토큰을 지우고 Keycloak 세션 종료(refresh token) 요청', () async {
      store.value = jsonEncode(OidcTokens(accessToken: 'at', refreshToken: 'rt-9', expiresAt: t0).toJson());
      await client((r) async => http.Response('', 204)).logout();
      expect(store.value, isNull);
      expect(calls.single.url.path, endsWith('/protocol/openid-connect/logout'));
      expect(Uri.splitQueryString(calls.single.body)['refresh_token'], 'rt-9');
    });

    test('logout: 서버 호출이 실패해도 기기 토큰은 지운다', () async {
      store.value = jsonEncode(OidcTokens(accessToken: 'at', refreshToken: 'rt', expiresAt: t0).toJson());
      await client((r) async => throw http.ClientException('offline')).logout();
      expect(store.value, isNull);
    });
  });

  group('AuthState + Android OIDC', () {
    final access = jwt({'eid': '00000000-0000-4000-8000-000000000001', 'roles': ['PM', 'NOT_A_ROLE'], 'name': '합성 PM'});

    test('login → Bearer 헤더 · 세션(roles 는 알려진 역할만) · 갱신 예약, refreshNow 로 새 토큰', () async {
      final store = MemoryTokenStore();
      var n = 0;
      final nat = NativeOidcClient(
        authority: authority,
        store: store,
        authorize: (a, b, c, d, e) async => const AuthCode('code', 'verifier'),
        httpClient: MockClient((r) async {
          n++;
          return http.Response(
              jsonEncode({'access_token': n == 1 ? access : '$access-2', 'refresh_token': 'rt-$n', 'expires_in': 300}), 200);
        }),
      );
      final a = AuthState(mode: AuthMode.oidc, store: MemoryStore(), nativeOidc: nat, native: true);
      expect(a.usesNativeOidc, isTrue);
      await a.login();
      expect(a.error, isNull);
      expect(a.headers(), {'Authorization': 'Bearer $access'});
      expect(a.session!.actorId, '00000000-0000-4000-8000-000000000001');
      expect(a.session!.roles, ['PM']);
      expect(a.tokenExpiresAt, isNotNull);

      expect(await a.refreshNow(), isTrue);
      expect(a.headers()['Authorization'], 'Bearer $access-2');
      expect((jsonDecode(store.value!) as Map)['refresh_token'], 'rt-2');

      await a.logout();
      expect(a.session, isNull);
      expect(a.headers(), isEmpty);
      expect(store.value, isNull);
      a.dispose();
    });

    test('init: 저장된 토큰으로 복원, refresh 거절이면 로그아웃 상태 + 안내', () async {
      final store = MemoryTokenStore()
        ..value = jsonEncode(OidcTokens(accessToken: access, refreshToken: 'rt', expiresAt: DateTime.now().add(const Duration(hours: 1))).toJson());
      final nat = NativeOidcClient(
        authority: authority,
        store: store,
        httpClient: MockClient((r) async => http.Response('{"error":"invalid_grant"}', 400)),
      );
      final a = AuthState(mode: AuthMode.oidc, store: MemoryStore(), nativeOidc: nat, native: true);
      await a.init();
      expect(a.session!.roles, ['PM']);
      expect(await a.refreshNow(), isFalse);
      expect(a.session, isNull);
      expect(a.error, contains('다시 로그인'));
      expect(store.value, isNull);
      a.dispose();
    });

    test('로그인 실패(사용자가 브라우저를 닫음)는 오류 문구만 남긴다', () async {
      final nat = NativeOidcClient(
        authority: authority,
        store: MemoryTokenStore(),
        authorize: (a, b, c, d, e) async => throw StateError('사용자 취소'),
        httpClient: MockClient((r) async => fail('호출하면 안 됨')),
      );
      final a = AuthState(mode: AuthMode.oidc, store: MemoryStore(), nativeOidc: nat, native: true);
      await a.login();
      expect(a.session, isNull);
      expect(a.error, contains('사용자 취소'));
      a.dispose();
    });

    test('web(native=false) 은 기존 리다이렉트 흐름을 쓴다', () {
      final a = AuthState(mode: AuthMode.oidc, store: MemoryStore(), native: false);
      expect(a.usesNativeOidc, isFalse);
      final d = AuthState(mode: AuthMode.dev, store: MemoryStore(), native: true);
      expect(d.usesNativeOidc, isFalse);
    });
  });
}
