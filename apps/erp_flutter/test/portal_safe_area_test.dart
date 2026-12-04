import 'dart:convert';

import 'package:erp_flutter/app/app.dart';
import 'package:erp_flutter/app/locale_state.dart';
import 'package:erp_flutter/app/shell.dart';
import 'package:erp_flutter/app/storage.dart';
import 'package:erp_flutter/auth/auth_state.dart';
import 'package:erp_flutter/auth/dev_users.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

import 'helpers.dart';

/// Android 점검(2026-12-04): 넓은 화면(≥ 900dp) 고객 포털은 AppBar 가 없어 상태 표시줄 밑으로 그려졌다.
/// 상태 표시줄 높이(view padding top)만큼 내려와야 사용자 선택 · 언어 메뉴를 누를 수 있다.
void main() {
  testWidgets('고객 포털 넓은 화면: 상단 부품이 상태 표시줄(48px) 아래에 있다', (t) async {
    t.view.physicalSize = const Size(1280, 900);
    t.view.devicePixelRatio = 1;
    t.view.padding = const FakeViewPadding(top: 48);
    addTearDown(t.view.reset);
    final s = FakeServer()
      ..json('GET', '/api/v1/ptl/buildings', const [])
      ..json('GET', '/api/v1/ptl/inspection-schedule', const []);
    final st = MemoryStore();
    final cust = devUsers.firstWhere((u) => u.roles.contains('CUSTOMER'));
    st.data[AuthState.devKey] = jsonEncode(Session.fromDev(cust, clientOrgId: 'org-1').toJson());
    final deps = AppDeps.create(store: st, client: s.api(), mode: AuthMode.dev);
    await deps.init();
    await t.pumpWidget(ErpApp(key: UniqueKey(), deps: deps, initialRoute: '/portal'));
    await t.pumpAndSettle();

    expect(find.byType(NavigationRail), findsOneWidget);
    expect(find.byKey(const ValueKey('portal-wide-safe')), findsOneWidget);
    for (final f in [find.byType(UserPicker), find.byType(LocaleMenu), find.byType(ThemeToggle), find.byType(NavigationRail)]) {
      expect(t.getRect(f.first).top, greaterThanOrEqualTo(48), reason: '$f');
    }
  });
}
