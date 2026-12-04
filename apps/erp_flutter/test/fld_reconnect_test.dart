import 'dart:convert';

import 'package:erp_flutter/api/erp_api.dart';
import 'package:erp_flutter/api/fld_api.dart';
import 'package:erp_flutter/app/app.dart';
import 'package:erp_flutter/app/storage.dart';
import 'package:erp_flutter/app/theme.dart';
import 'package:erp_flutter/auth/auth_state.dart';
import 'package:erp_flutter/auth/dev_users.dart';
import 'package:erp_flutter/features/fld/fld_field_page.dart';
import 'package:erp_flutter/features/fld/offline_queue.dart';
import 'package:erp_flutter/widgets/common.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:material_ui/material_ui.dart';
import 'package:provider/provider.dart';

import 'helpers.dart';

/// Android 점검(2026-12-04) 결함 E — 현장조사 기록 화면
///  1) 연결이 돌아와 동기화가 성공해도 "1. 회차를 기기에 저장" 칸에 "서버에 연결할 수 없음" 상자가 남았다
///  2) 앱을 다시 켜면 "마지막 동기화" 시각이 "—" 로 돌아갔다(기기에 저장하지 않음)

const _round = {
  'id': 'r1',
  'roundNo': 1,
  'surveyType': 'PRECISE_INSPECTION',
  'zones': [
    {'id': 'z1', 'zoneName': '1F', 'status': 'IN_PROGRESS'}
  ]
};

/// 회차 목록만 끊겼다 붙었다 하는 가짜 서버
(FakeServer, void Function(bool)) _server() {
  var roundsOffline = true;
  final s = FakeServer()
    ..json('GET', '/api/v1/core/projects', [
      {'id': 'p1', 'projectNo': 'PRJ-2026-0001', 'name': '(합성) 현장 프로젝트', 'serviceType': 'PRECISE_INSP', 'clientId': 'c1', 'status': 'IN_PROGRESS', 'contractAmount': 1, 'version': 1}
    ])
    ..on('GET', '/api/v1/fld/rounds', (_) {
      if (roundsOffline) throw http.ClientException('offline');
      return [_round];
    })
    ..json('GET', '/api/v1/fld/sync/pull', {'events': [], 'lastSeq': 0, 'changeToken': 't0', 'hasMore': false});
  return (s, (v) => roundsOffline = v);
}

Future<AppDeps> _mount(WidgetTester t, FakeServer s, MemoryStore store, {Duration autoSync = const Duration(hours: 1)}) async {
  t.view.physicalSize = const Size(1280, 2000);
  t.view.devicePixelRatio = 1;
  addTearDown(t.view.reset);
  store.data[AuthState.devKey] = jsonEncode(Session.fromDev(devUsers[4]).toJson());
  final deps = AppDeps.create(store: store, client: s.api(), mode: AuthMode.dev);
  await deps.init();
  await t.pumpWidget(MultiProvider(
    providers: [
      Provider<ErpApi>.value(value: deps.api),
      ChangeNotifierProvider<AuthState>.value(value: deps.auth),
      ChangeNotifierProvider<FldOfflineQueue>.value(value: deps.fldQueue),
    ],
    child: MaterialApp(theme: buildTheme(Brightness.light), home: Scaffold(body: FldFieldPage(autoSyncEvery: autoSync))),
  ));
  await t.pumpAndSettle();
  return deps;
}

void main() {
  testWidgets('회차 목록을 못 읽은 채 "지금 동기화" 가 성공하면 목록을 다시 읽어 오류 상자가 사라진다', (t) async {
    final (s, setRoundsOffline) = _server();
    final store = MemoryStore()..data[FldOfflineQueue.kRounds] = jsonEncode({'r1': _round});
    await _mount(t, s, store);
    expect(find.byType(ProblemBox), findsOneWidget, reason: '처음에는 회차 목록이 끊김');
    expect(find.byKey(const ValueKey('round-save-r1')), findsNothing);

    // 연결 복귀 → 지금 동기화(pull 성공) → 회차 목록 다시 읽기("다시 시도" 를 누르지 않아도)
    setRoundsOffline(false);
    await t.tap(find.byKey(const ValueKey('fld-sync')));
    await t.pumpAndSettle();
    expect(find.byType(ProblemBox), findsNothing);
    expect(find.byKey(const ValueKey('round-save-r1')), findsOneWidget);
    expect(s.calls('GET', '/api/v1/fld/rounds').length, 2);

    await t.pumpWidget(const SizedBox()); // 30초 자동 동기화 타이머 정리
  });

  testWidgets('동기화가 오프라인으로 끝나면 회차 목록을 다시 부르지 않는다', (t) async {
    final (s, _) = _server();
    final store = MemoryStore()..data[FldOfflineQueue.kRounds] = jsonEncode({'r1': _round});
    await _mount(t, s, store);
    s.offline = true;
    await t.tap(find.byKey(const ValueKey('fld-sync')));
    await t.pumpAndSettle();
    expect(find.byType(ProblemBox), findsOneWidget);
    expect(s.calls('GET', '/api/v1/fld/rounds').length, 1, reason: '처음 읽기 1번뿐 — 오프라인 결과로는 다시 읽지 않는다');
    await t.pumpWidget(const SizedBox());
  });

  testWidgets('보낼 것이 없어도 자동 주기마다 실패한 회차 목록을 다시 읽어 본다', (t) async {
    final (s, setRoundsOffline) = _server();
    await _mount(t, s, MemoryStore(), autoSync: const Duration(seconds: 30));
    expect(find.byType(ProblemBox), findsOneWidget);
    setRoundsOffline(false);
    await t.pump(const Duration(seconds: 30));
    await t.pumpAndSettle();
    expect(find.byType(ProblemBox), findsNothing);
    expect(find.byKey(const ValueKey('round-save-r1')), findsOneWidget);
    // 읽기에 성공한 뒤에는 자동 주기가 목록을 다시 부르지 않는다(깜빡임 없음)
    final n = s.calls('GET', '/api/v1/fld/rounds').length;
    await t.pump(const Duration(seconds: 30));
    await t.pumpAndSettle();
    expect(s.calls('GET', '/api/v1/fld/rounds').length, n);
    await t.pumpWidget(const SizedBox());
  });

  group('마지막 동기화 시각', () {
    test('성공한 동기화 시각을 기기에 저장 → 앱을 다시 켜도 남는다 · 오프라인 시도는 바꾸지 않는다', () async {
      final store = MemoryStore()..data[FldOfflineQueue.kRounds] = jsonEncode({'r1': _round});
      final (s, _) = _server();
      final q = FldOfflineQueue(store: store, deviceId: 'dev-1');
      await q.load();
      expect(q.lastSyncAt, isNull);

      // 오프라인: 보낼 것이 없어도 시각을 만들지 않는다(예전에는 push 단계에서 지금 시각을 넣었다)
      s.offline = true;
      final off = await q.syncAll(FldApi(s.api()));
      expect(off.offline, isTrue);
      expect(q.lastSyncAt, isNull);
      expect(store.data[FldOfflineQueue.kLastSync], isNull);

      s.offline = false;
      final ok = await q.syncAll(FldApi(s.api()));
      expect(ok.offline, isFalse);
      final at = q.lastSyncAt!;
      expect(DateTime.parse(store.data[FldOfflineQueue.kLastSync]!).isUtc, isTrue);

      // 앱 재시작 = 새 큐가 같은 저장소를 읽는다
      final q2 = FldOfflineQueue(store: store, deviceId: 'dev-1');
      await q2.load();
      expect(q2.lastSyncAt, isNotNull);
      expect(q2.lastSyncAt!.difference(at).inMilliseconds.abs(), lessThan(1000));

      // 다시 끊긴 시도는 저장된 시각을 그대로 둔다
      final before = q2.lastSyncAt;
      s.offline = true;
      await q2.syncAll(FldApi(s.api()));
      expect(q2.lastSyncAt, before);
      expect(DateTime.parse(store.data[FldOfflineQueue.kLastSync]!).toLocal().difference(at).inMilliseconds.abs(), lessThan(1000));
    });

    testWidgets('재시작 뒤 화면 띠에 저장된 시각이 보인다("—" 아님)', (t) async {
      final (s, _) = _server();
      final saved = DateTime.utc(2026, 12, 4, 1, 2, 3);
      final store = MemoryStore()..data[FldOfflineQueue.kLastSync] = saved.toIso8601String();
      await _mount(t, s, store);
      expect(find.textContaining(fmtDateTime(saved.toLocal().toIso8601String())), findsOneWidget);
      await t.pumpWidget(const SizedBox());
    });
  });
}
