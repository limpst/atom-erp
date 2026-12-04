import 'dart:convert';
import 'dart:io';

import 'package:erp_flutter/app/app.dart';
import 'package:erp_flutter/app/breakpoints.dart';
import 'package:erp_flutter/app/locale_state.dart';
import 'package:erp_flutter/app/storage.dart';
import 'package:erp_flutter/auth/auth_state.dart';
import 'package:erp_flutter/auth/dev_users.dart';
import 'package:erp_flutter/features/ptl/portal_pages.dart';
import 'package:erp_flutter/l10n/l10n.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

import 'helpers.dart';

/// 묶음 R: 고객 포털(lib/features/ptl) 세 언어 — 문구 · 언어 메뉴 · 코드 라벨 · 날짜 형식 · 넘침 없음(320 · 600 · 1280 px)
AppLocalizations _t(String lang) => lookupAppLocalizations(Locale(lang));

Map<String, dynamic> _arb(String lang) => (jsonDecode(File('lib/l10n/app_$lang.arb').readAsStringSync()) as Map).cast<String, dynamic>();

const _routes = ['/portal', '/portal/reports', '/portal/requests', '/portal/notifications'];

/// 합성 고객 자료(실제 회사 · 개인 정보 아님)
FakeServer _server() => FakeServer()
  ..json('GET', '/api/v1/ptl/buildings', [
    {
      'id': 'b1', 'name': '(합성) 한빛빌딩', 'dongName': 'A동', 'roadAddress': '(합성) 서울 중구 세종대로 1', 'currentGrade': 'B',
      'gradePerformedOn': '2026-03-15', 'status': 'ACTIVE',
      'nextInspection': {'dDay': 12, 'severity': 'YELLOW', 'inspectionType': 'REGULAR', 'dueDate': '2026-12-15'},
    }
  ])
  ..json('GET', '/api/v1/ptl/inspection-schedule', [
    {'dDay': -3, 'severity': 'OVERDUE', 'buildingName': '(합성) 한빛빌딩 A동', 'inspectionType': 'DETAILED', 'dueDate': '2026-11-30'}
  ])
  ..json('GET', '/api/v1/ptl/reports', [
    {
      'id': 'r1', 'title': '(합성) 2026 정기점검 보고서', 'reportType': 'RT_REG', 'revNo': 2, 'inspectionDate': '2026-10-01',
      'safetyGrade': 'B', 'deliveredAt': '2026-12-03T14:05:00', 'status': 'PUBLISHED', 'downloadable': true,
    }
  ])
  ..json('GET', '/api/v1/ptl/service-requests', [
    {'createdAt': '2026-12-01T09:30:00', 'kind': 'EMERGENCY', 'description': '(합성) 외벽 균열', 'status': 'RECEIVED', 'slaDueAt': '2026-12-02T09:30:00'}
  ])
  ..json('GET', '/api/v1/ptl/notifications', [
    {'id': 'n1', 'createdAt': '2026-12-03T08:00:00', 'category': 'REPORT', 'title': '(합성) 보고서 납품', 'body': '(합성) 납품 완료', 'readAt': null}
  ]);

Future<(AppDeps, FakeServer)> _pumpPortal(WidgetTester t, {required String route, String? lang, Size size = const Size(1280, 1600), MemoryStore? store}) async {
  t.view.physicalSize = size;
  t.view.devicePixelRatio = 1;
  addTearDown(t.view.reset);
  final s = _server();
  final st = store ?? MemoryStore();
  if (lang != null) st.data[LocaleState.key] = lang;
  final cust = devUsers.firstWhere((u) => u.roles.contains('CUSTOMER'));
  st.data[AuthState.devKey] = jsonEncode(Session.fromDev(cust, clientOrgId: 'org-1').toJson());
  final deps = AppDeps.create(store: st, client: s.api(), mode: AuthMode.dev);
  await deps.init();
  await t.pumpWidget(ErpApp(key: UniqueKey(), deps: deps, initialRoute: route));
  await t.pumpAndSettle();
  return (deps, s);
}

void main() {
  tearDown(() => AppLocale.set(const Locale('ko'), rebuild: false));

  group('ARB: 고객 포털 키', () {
    test('ptl… 키 39개가 ko · en · vi 에 모두 있고, en · vi 는 NEEDS_REVIEW', () {
      final ko = _arb('ko'), en = _arb('en'), vi = _arb('vi');
      final keys = ko.keys.where((k) => k.startsWith('ptl')).toList();
      expect(keys.length, 39);
      for (final k in keys) {
        expect((ko['@$k'] as Map)['description'], isNotEmpty, reason: k);
        for (final (lang, arb) in [('en', en), ('vi', vi)]) {
          expect(arb[k], isA<String>(), reason: '$lang $k');
          expect((arb['@$k'] as Map)['x-review'], isIn(['NEEDS_REVIEW', 'REVIEWED']), reason: '$lang $k'); // 검수 도구(tool/l10n_review.dart)가 REVIEWED 로 바꾼다
          expect(RegExp('[가-힣]').hasMatch(arb[k] as String), isFalse, reason: '$lang $k 에 한글이 남음');
        }
      }
    });

    test('portal_pages.dart 에 한국어 문자열 리터럴이 남지 않았다(주석 제외)', () {
      final lines = File('lib/features/ptl/portal_pages.dart').readAsLinesSync();
      final left = [
        for (final (i, l) in lines.indexed)
          if (!l.trimLeft().startsWith('//') && RegExp('[가-힣]').hasMatch(l.split(' // ').first)) '${i + 1}: $l',
      ];
      expect(left, isEmpty);
    });
  });

  for (final lang in ['ko', 'en', 'vi']) {
    final tr = _t(lang);
    group('$lang 고객 포털', () {
      for (final w in [320.0, 600.0, 1280.0]) {
        testWidgets('${w.toInt()}px: 탭 4개 화면 · 언어 메뉴 · 넘침 없음', (t) async {
          for (final r in _routes) {
            await _pumpPortal(t, route: r, lang: lang, size: Size(w, 1600));
            expect(t.takeException(), isNull, reason: '$lang $r ${w.toInt()}px');
            expect(find.byKey(const ValueKey('locale-menu')), findsOneWidget, reason: r);
            expect(find.text(lang.toUpperCase()), findsOneWidget, reason: '현재 언어 표시');
            expect(find.byType(PortalShell), findsOneWidget);
            expect(find.text(portalNavLabel(tr, r)), findsWidgets, reason: '$lang $r 화면 제목 · 탭 이름');
            expect(find.text(isWideWidth(w) ? tr.ptlTitleWithName('(고객A) 한빛 담당') : tr.ptlTitle), findsOneWidget);
          }
        });
      }
    });
  }

  testWidgets('en: 화면 문구 · 상태 이름(코드 라벨) · 날짜 형식이 영어', (t) async {
    await _pumpPortal(t, route: '/portal', lang: 'en');
    for (final s in ['My facilities', 'Facilities', 'Inspection schedule', 'Safety grade', 'Next inspection', 'Detailed safety inspection', 'Nov 30, 2026']) {
      expect(find.text(s), findsWidgets, reason: s);
    }
    expect(find.text('Regular safety inspection Dec 15, 2026'), findsOneWidget);
    expect(find.text('B (Mar 15, 2026)'), findsOneWidget);

    await _pumpPortal(t, route: '/portal/reports', lang: 'en');
    for (final s in ['Delivered reports', 'Regular safety inspection', 'Oct 1, 2026', 'Dec 3, 2026 14:05', 'Download PDF']) {
      expect(find.text(s), findsWidgets, reason: s);
    }
    expect(find.textContaining('watermark'), findsOneWidget);

    await _pumpPortal(t, route: '/portal/requests', lang: 'en');
    expect(find.text('Emergency inspection'), findsOneWidget);
    expect(find.text('Dec 1, 2026 09:30'), findsOneWidget);
    await t.tap(find.byKey(const ValueKey('ptl-submit')));
    await t.pumpAndSettle();
    expect(t.takeException(), isNull);
    for (final s in ['Request type', 'Facility', 'Reason (emergency inspection)', 'Details', 'Contact person', 'Submit request']) {
      expect(find.text(s), findsWidgets, reason: s);
    }

    await _pumpPortal(t, route: '/portal/notifications', lang: 'en');
    expect(find.text('Unread'), findsOneWidget);
    expect(find.text('Mark as read'), findsOneWidget);
  });

  testWidgets('vi: 날짜 dd/MM/yyyy · 상태 이름 · 베트남어 글자', (t) async {
    await _pumpPortal(t, route: '/portal', lang: 'vi');
    expect(find.text('Công trình của tôi'), findsWidgets);
    expect(find.text('Kiểm tra an toàn định kỳ 15/12/2026'), findsOneWidget);
    expect(find.text('30/11/2026'), findsOneWidget);
    await _pumpPortal(t, route: '/portal/reports', lang: 'vi');
    expect(find.text('03/12/2026 14:05'), findsOneWidget);
    expect(find.text('Tải PDF'), findsOneWidget);
  });

  testWidgets('ko: 예전 문구 그대로', (t) async {
    await _pumpPortal(t, route: '/portal');
    expect(find.text('내 시설물'), findsWidgets);
    expect(find.text('정기안전점검 2026-12-15'), findsOneWidget);
    expect(find.text('B (2026-03-15)'), findsOneWidget);
    await _pumpPortal(t, route: '/portal/reports');
    expect(find.text('2026-12-03 14:05'), findsOneWidget);
    expect(find.text('PDF 받기'), findsOneWidget);
  });

  testWidgets('포털 언어 메뉴: ko → en → vi 바로 바뀌고(화면 이동 없이) 기기에 저장', (t) async {
    final (deps, _) = await _pumpPortal(t, route: '/portal/reports');
    expect(find.text('정기안전점검'), findsOneWidget);
    await t.tap(find.byKey(const ValueKey('locale-menu')));
    await t.pumpAndSettle();
    await t.tap(find.byKey(const ValueKey('locale-en')));
    await t.pumpAndSettle();
    expect(find.text('Delivered reports'), findsWidgets);
    expect(find.text('Regular safety inspection'), findsOneWidget);
    expect(find.text('Dec 3, 2026 14:05'), findsOneWidget);
    expect(deps.locale.locale, const Locale('en'));

    await t.tap(find.byKey(const ValueKey('locale-menu')));
    await t.pumpAndSettle();
    await t.tap(find.byKey(const ValueKey('locale-vi')));
    await t.pumpAndSettle();
    expect(t.takeException(), isNull);
    expect(find.text('Báo cáo đã bàn giao'), findsWidgets);
    expect(find.text('Kiểm tra an toàn định kỳ'), findsOneWidget);
    expect(find.text('03/12/2026 14:05'), findsOneWidget);
  });
}
