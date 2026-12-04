import 'dart:convert';

import 'package:erp_flutter/app/app.dart';
import 'package:erp_flutter/app/locale_state.dart';
import 'package:erp_flutter/app/shell.dart';
import 'package:erp_flutter/app/storage.dart';
import 'package:erp_flutter/auth/auth_state.dart';
import 'package:erp_flutter/auth/dev_users.dart';
import 'package:erp_flutter/features/inbox/inbox_page.dart';
import 'package:erp_flutter/features/ptl/portal_pages.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

import 'helpers.dart';

/// Android 점검(2026-12-04) 사용자 결정
///  · 결함 C: 직원 화면 넓은 틀(AppBar 없음)이 태블릿 상태 표시줄 밑으로 그려져 상단 버튼이 시계 · 배터리와 겹치고 잘 안 눌렸다 → SafeArea
///  · 결함 D: 두 칸 기준 900dp → 840dp(Material expanded). Galaxy Z Fold7 안쪽 화면 가로 896dp 에서 두 칸
Future<(AppDeps, FakeServer)> _pump(WidgetTester t, {required Size physical, double dpr = 1, double statusBar = 0, int devUser = 0, String route = '/'}) async {
  t.view.physicalSize = physical;
  t.view.devicePixelRatio = dpr;
  t.view.padding = FakeViewPadding(top: statusBar * dpr);
  t.view.viewPadding = FakeViewPadding(top: statusBar * dpr);
  addTearDown(t.view.reset);
  final s = FakeServer()
    ..json('GET', '/api/v1/ptl/buildings', const [])
    ..json('GET', '/api/v1/ptl/inspection-schedule', const []);
  final st = MemoryStore();
  final u = devUsers[devUser];
  st.data[AuthState.devKey] = jsonEncode(Session.fromDev(u, clientOrgId: u.roles.contains('CUSTOMER') ? 'org-1' : null).toJson());
  final deps = AppDeps.create(store: st, client: s.api(), mode: AuthMode.dev);
  await deps.init();
  await t.pumpWidget(ErpApp(key: UniqueKey(), deps: deps, initialRoute: route));
  await t.pumpAndSettle();
  return (deps, s);
}

void main() {
  test('폭 기준은 한 곳(840dp = Material expanded)', () {
    expect(kWideBreakpoint, 840);
    expect(isWideWidth(839.9), isFalse);
    expect(isWideWidth(840), isTrue);
  });

  group('직원 화면 넓은 틀 SafeArea(결함 C)', () {
    testWidgets('상태 표시줄(48dp) 아래에 메뉴 · 상단 막대가 있고, 상단 버튼이 눌린다', (t) async {
      final (deps, _) = await _pump(t, physical: const Size(1280, 900), statusBar: 48);
      expect(find.byKey(const ValueKey('side-nav')), findsOneWidget);
      for (final f in [find.byType(TopBar), find.byType(UserPicker), find.byType(LocaleMenu), find.byType(ThemeToggle), find.byType(InboxBadge), find.byKey(const ValueKey('side-nav'))]) {
        expect(t.getRect(f.first).top, greaterThanOrEqualTo(48), reason: '$f');
      }

      // hit-test: 실제 기기에서는 상태 표시줄(위 48dp)이 그 자리 터치를 가져간다.
      // 상태 표시줄 안쪽 점(y = 24)은 테마 버튼에 닿지 않고, 버튼 가운데(상태 표시줄 아래)는 버튼이 받는다
      final toggle = find.byType(ThemeToggle);
      final toggleBox = t.renderObject(find.descendant(of: toggle, matching: find.byType(IconButton)));
      bool hitsToggle(Offset p) => t.hitTestOnBinding(p).path.map((e) => e.target).contains(toggleBox);
      final center = t.getCenter(toggle);
      expect(center.dy, greaterThan(48));
      expect(hitsToggle(Offset(center.dx, 24)), isFalse, reason: '상태 표시줄 영역에는 버튼이 없다');
      expect(hitsToggle(center), isTrue, reason: '테마 버튼이 hit-test 경로에 있어야 한다');
      expect(deps.theme.mode, ThemeMode.light);
      await t.tapAt(center);
      await t.pumpAndSettle();
      expect(deps.theme.mode, ThemeMode.dark);
      expect(find.byKey(const ValueKey('shell-wide-safe')), findsOneWidget);
    });

    testWidgets('좁은 분기 · 고객 포털과 같은 방식: 좁은 화면은 AppBar 가 상태 표시줄을 비킨다', (t) async {
      await _pump(t, physical: const Size(600, 900), statusBar: 48);
      expect(find.byKey(const ValueKey('shell-wide-safe')), findsNothing);
      expect(t.getRect(find.byType(ThemeToggle)).top, greaterThanOrEqualTo(48));
    });
  });

  group('두 칸 기준 840dp(결함 D)', () {
    testWidgets('경계: 840dp 는 사이드 메뉴, 839dp 는 drawer', (t) async {
      await _pump(t, physical: const Size(840, 900));
      expect(find.byKey(const ValueKey('side-nav')), findsOneWidget);
      expect(find.byType(DrawerButton), findsNothing);
      await _pump(t, physical: const Size(839, 900));
      expect(find.byKey(const ValueKey('side-nav')), findsNothing);
      expect(find.byType(DrawerButton), findsOneWidget);
    });

    // Galaxy Z Fold7 안쪽 화면: 1968 × 2184 px · 390dpi(dpr 2.4375) = 807 × 896dp
    const fold7Dpr = 390 / 160;
    testWidgets('Fold7 가로(896dp): 직원 화면 두 칸(사이드 메뉴)', (t) async {
      await _pump(t, physical: const Size(2184, 1968), dpr: fold7Dpr, statusBar: 24);
      expect(t.view.physicalSize.width / fold7Dpr, closeTo(896, 0.5));
      expect(find.byKey(const ValueKey('side-nav')), findsOneWidget);
      expect(find.byType(DrawerButton), findsNothing);
      expect(t.takeException(), isNull);
    });

    testWidgets('Fold7 세로(807dp): 한 칸(drawer) 그대로', (t) async {
      await _pump(t, physical: const Size(1968, 2184), dpr: fold7Dpr, statusBar: 24);
      expect(find.byKey(const ValueKey('side-nav')), findsNothing);
      expect(find.byType(DrawerButton), findsOneWidget);
    });

    testWidgets('Fold7 가로(896dp): 고객 포털도 두 칸(NavigationRail) · 상태 표시줄 아래', (t) async {
      final cust = devUsers.indexWhere((u) => u.roles.contains('CUSTOMER'));
      await _pump(t, physical: const Size(2184, 1968), dpr: fold7Dpr, statusBar: 24, devUser: cust, route: '/portal');
      expect(find.byType(PortalShell), findsOneWidget);
      expect(find.byType(NavigationRail), findsOneWidget);
      expect(t.getRect(find.byType(NavigationRail)).top, greaterThanOrEqualTo(24));
      expect(t.takeException(), isNull);
    });
  });
}
