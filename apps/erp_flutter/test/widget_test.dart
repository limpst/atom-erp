import 'dart:convert';

import 'package:erp_flutter/app/app.dart';
import 'package:erp_flutter/app/nav.dart';
import 'package:erp_flutter/app/storage.dart';
import 'package:erp_flutter/auth/auth_state.dart';
import 'package:erp_flutter/auth/dev_users.dart';
import 'package:erp_flutter/widgets/data_table_view.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

import 'helpers.dart';

final _projects = [
  {'id': 'p1', 'projectNo': 'PRJ-2026-0002', 'name': '(합성) 나 프로젝트', 'serviceType': 'PRECISE_DIAG', 'clientId': 'c1', 'status': 'IN_PROGRESS', 'contractAmount': 50000000, 'version': 1},
  {'id': 'p2', 'projectNo': 'PRJ-2026-0001', 'name': '(합성) 가 프로젝트', 'serviceType': 'PRECISE_INSP', 'clientId': 'c1', 'status': 'PLANNED', 'contractAmount': 90000000, 'version': 1},
];

const allRolesExceptCustomer = ['EXEC', 'SALES', 'PM', 'ENG', 'QA', 'ADMIN', 'LABELER', 'SYSADMIN', 'EMPLOYEE', 'FIN', 'AUDITOR'];

Future<(AppDeps, FakeServer)> pumpApp(WidgetTester t, {String route = '/', Size size = const Size(1280, 900), int devUser = 0, MemoryStore? store}) async {
  t.view.physicalSize = size;
  t.view.devicePixelRatio = 1;
  addTearDown(t.view.reset);
  final s = FakeServer();
  s.json('GET', '/api/v1/core/projects', _projects);
  s.json('GET', '/api/v1/core/clients', [
    {'id': 'c1', 'clientNo': 'C-0001', 'name': '(합성) 한빛자산관리', 'clientType': 'PRIVATE'}
  ]);
  final st = store ?? MemoryStore();
  st.data[AuthState.devKey] = jsonEncode(Session.fromDev(devUsers[devUser]).toJson());
  final deps = AppDeps.create(store: st, client: s.api(), mode: AuthMode.dev);
  await deps.init();
  await t.pumpWidget(ErpApp(deps: deps, initialRoute: route));
  await t.pumpAndSettle();
  return (deps, s);
}

void main() {
  testWidgets('넓은 화면(≥900): 사이드 메뉴 · 대시보드', (t) async {
    await pumpApp(t);
    expect(find.text('대시보드'), findsWidgets);
    expect(find.byKey(const ValueKey('side-nav')), findsOneWidget);
    expect(find.text('G1 현장·비전 AI'), findsOneWidget);
    expect(find.byKey(const ValueKey('dev-user-picker')), findsOneWidget);
  });

  testWidgets('좁은 화면(<900): drawer 로 메뉴', (t) async {
    await pumpApp(t, size: const Size(600, 1000));
    expect(find.byKey(const ValueKey('side-nav')), findsNothing);
    // 메뉴 버튼 tooltip 은 화면 언어를 따른다(ko "탐색 메뉴 열기") — 언어와 무관하게 DrawerButton 으로 찾는다(묶음 N)
    await t.tap(find.byType(DrawerButton));
    await t.pumpAndSettle();
    expect(find.byKey(const ValueKey('side-nav')), findsOneWidget);
  });

  testWidgets('프로젝트 목록: 서버 호출 · 정렬 · 검색', (t) async {
    final (_, s) = await pumpApp(t, route: '/projects');
    expect(s.calls('GET', '/api/v1/core/projects'), isNotEmpty);
    expect(s.requests.first.headers['X-Actor-Id'], devUsers[0].id);
    expect(find.text('PRJ-2026-0002'), findsOneWidget);
    expect(find.text('50,000,000'), findsOneWidget);
    // 번호 머리 칸 → 오름차순 ▲ → 첫 행이 0001
    await t.tap(find.byKey(const ValueKey('th-번호')));
    await t.pumpAndSettle();
    expect(find.text(' ▲'), findsOneWidget);
    final y1 = t.getTopLeft(find.text('PRJ-2026-0001')).dy, y2 = t.getTopLeft(find.text('PRJ-2026-0002')).dy;
    expect(y1, lessThan(y2));
    await t.tap(find.byKey(const ValueKey('th-번호')));
    await t.pumpAndSettle();
    expect(find.text(' ▼'), findsOneWidget);
    // 검색
    await t.enterText(find.byKey(const ValueKey('table-search')), '가 프로젝트');
    await t.pumpAndSettle();
    expect(find.text('PRJ-2026-0002'), findsNothing);
    expect(find.text('1 / 2건'), findsOneWidget);
  });

  testWidgets('표 부품: 세 번째 누르면 원래 순서', (t) async {
    await t.pumpWidget(MaterialApp(
      home: Scaffold(
        body: DataTableView<int>(rows: const [3, 1, 2], columns: [Col('값', (v) => v)]),
      ),
    ));
    List<String> order() => ['1', '2', '3']..sort((a, b) => t.getTopLeft(find.text(a)).dy.compareTo(t.getTopLeft(find.text(b)).dy));
    expect(order(), ['3', '1', '2']);
    await t.tap(find.byKey(const ValueKey('th-값')));
    await t.pump();
    expect(order(), ['1', '2', '3']);
    await t.tap(find.byKey(const ValueKey('th-값')));
    await t.pump();
    expect(order(), ['3', '2', '1']);
    await t.tap(find.byKey(const ValueKey('th-값')));
    await t.pump();
    expect(order(), ['3', '1', '2']);
  });

  testWidgets('고객(CUSTOMER) 은 내부 화면 대신 고객 포털', (t) async {
    final cust = devUsers.indexWhere((u) => u.roles.contains('CUSTOMER'));
    final (_, s) = await pumpApp(t, route: '/projects', devUser: cust);
    expect(find.text('내 시설물'), findsWidgets);
    expect(s.calls('GET', '/api/v1/ptl/buildings'), isNotEmpty);
    expect(s.calls('GET', '/api/v1/core/projects'), isEmpty);
  });

  testWidgets('내 할 일: 역할 출처 호출 · 항목 표시', (t) async {
    final (_, s) = await pumpApp(t, route: '/inbox', devUser: 3); // 최책임(PM)
    expect(s.calls('GET', '/api/v1/hrq/inbox/timesheet-approvals'), isNotEmpty);
    expect(s.calls('GET', '/api/v1/sal/inbox/discount-approvals'), isEmpty, reason: 'PM 은 할인 승인 출처가 아님');
    expect(find.text('할 일이 없습니다'), findsOneWidget);
  });

  // 모든 메뉴 화면이 빈 서버 응답에서도 예외 · 넘침 없이 그려지는지(넓은 화면 · 좁은 화면)
  final allRoutes = [
    for (final g in nav)
      for (final i in g.items)
        if (i.path != null) i.path!,
    '/projects/p1', '/reports/r1', '/reports/r1/revisions/v1', '/fac/buildings/b1',
  ];
  for (final size in const [Size(1400, 1000), Size(420, 900)]) {
    testWidgets('모든 화면 렌더 ${size.width.toInt()}px (${allRoutes.length}개)', (t) async {
      final store = MemoryStore();
      for (final r in allRoutes) {
        store.data[AuthState.devKey] = jsonEncode(const Session(actorId: '00000000-0000-7000-8000-000000000009', name: '전체 역할', roles: allRolesExceptCustomer).toJson());
        t.view.physicalSize = size;
        t.view.devicePixelRatio = 1;
        final s = FakeServer();
        s.json('GET', '/api/v1/core/projects', _projects);
        final deps = AppDeps.create(store: store, client: s.api(), mode: AuthMode.dev);
        await deps.init();
        await t.pumpWidget(ErpApp(key: ValueKey(r), deps: deps, initialRoute: r));
        await t.pumpAndSettle();
        expect(t.takeException(), isNull, reason: r);
        expect(find.text('페이지를 찾을 수 없습니다'), findsNothing, reason: r);
      }
      t.view.reset();
    });
  }

  testWidgets('현장조사 기록: 도면 핀 → 로컬 큐 → 동기화', (t) async {
    final store = MemoryStore();
    store.data['atom-erp.fld.rounds-cache.v1'] = jsonEncode({
      'r1': {
        'id': 'r1', 'roundNo': 1, 'surveyType': 'PRECISE_INSPECTION',
        'zones': [
          {'id': 'z1', 'zoneName': '1F-A', 'status': 'IN_PROGRESS'}
        ]
      }
    });
    final (deps, s) = await pumpApp(t, route: '/fld/field', devUser: 4, store: store, size: const Size(1280, 2000));
    s.on('POST', '/api/v1/fld/sync/push', (req) => {
          'results': [for (final o in (jsonDecode(req.body)['ops'] as List)) {'opId': o['opId'], 'status': 'ACCEPTED', 'seq': 1}]
        });
    await t.tap(find.byKey(const ValueKey('round-r1')));
    await t.pumpAndSettle();
    await t.tap(find.byKey(const ValueKey('zone-z1')));
    await t.pumpAndSettle();
    final sheet = find.byKey(const ValueKey('fld-sheet'));
    await t.ensureVisible(sheet);
    await t.tapAt(t.getCenter(sheet));
    await t.pumpAndSettle();
    await t.enterText(find.byKey(const ValueKey('f-width_mm')), '0.3');
    await t.enterText(find.byKey(const ValueKey('f-length_m')), '1.2');
    await t.tap(find.byKey(const ValueKey('form-submit')));
    await t.pumpAndSettle();
    expect(deps.fldQueue.pendingCount, 3);
    expect(store.data['atom-erp.fld.queue.v1'], contains('DefectCreated'));
    final coords = (deps.fldQueue.entries.first.op.payload['geomNorm'] as Map)['coords'] as List;
    expect((coords[0] as num).toDouble(), closeTo(0.5, 0.01));
    await t.tap(find.byKey(const ValueKey('fld-sync')));
    await t.pumpAndSettle();
    expect(s.calls('POST', '/api/v1/fld/sync/push'), hasLength(1));
    expect(deps.fldQueue.pendingCount, 0);
    expect(find.text('ACCEPTED'), findsNWidgets(3));
  });
}
