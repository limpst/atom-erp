import 'dart:convert';
import 'dart:io';

import 'package:erp_flutter/app/app.dart';
import 'package:erp_flutter/app/locale_state.dart';
import 'package:erp_flutter/app/nav.dart';
import 'package:erp_flutter/app/storage.dart';
import 'package:erp_flutter/auth/auth_state.dart';
import 'package:erp_flutter/auth/dev_users.dart';
import 'package:erp_flutter/l10n/l10n.dart';
import 'package:erp_flutter/widgets/common.dart';
import 'package:erp_flutter/widgets/data_table_view.dart';
import 'package:erp_flutter/widgets/line_chart.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

import 'helpers.dart';

/// 화면 다국어 틀(묶음 N): ARB 키 일치 · 언어 고르기/유지 · 세 언어 앱 셸 · nav 렌더(넘침 없음) · 공용 부품 · 오류 매핑
const _allRoles = ['EXEC', 'SALES', 'PM', 'ENG', 'QA', 'ADMIN', 'LABELER', 'SYSADMIN', 'EMPLOYEE', 'FIN', 'AUDITOR'];

AppLocalizations _t(String lang) => lookupAppLocalizations(Locale(lang));

Map<String, dynamic> _arb(String lang) => (jsonDecode(File('lib/l10n/app_$lang.arb').readAsStringSync()) as Map).cast<String, dynamic>();

Iterable<String> _keys(Map<String, dynamic> arb) => arb.keys.where((k) => !k.startsWith('@'));

Set<String> _placeholders(String v) => RegExp(r'\{(\w+)\}').allMatches(v).map((m) => m.group(1)!).toSet();

/// 모든 메뉴가 보이는 직원(고객 제외 전 역할)으로 앱을 띄운다
Future<(AppDeps, MemoryStore)> _pumpApp(WidgetTester t, {Size size = const Size(1280, 900), MemoryStore? store, String route = '/', List<Locale>? device}) async {
  t.view.physicalSize = size;
  t.view.devicePixelRatio = 1;
  addTearDown(t.view.reset);
  final s = FakeServer();
  final st = store ?? MemoryStore();
  st.data[AuthState.devKey] ??= jsonEncode(Session(actorId: devUserId(9), name: '(합성) 전역할', roles: _allRoles).toJson());
  final deps = AppDeps.create(store: st, client: s.api(), mode: AuthMode.dev, deviceLocales: device);
  await deps.init();
  await t.pumpWidget(ErpApp(key: UniqueKey(), deps: deps, initialRoute: route));
  await t.pumpAndSettle();
  return (deps, st);
}

void main() {
  group('ARB 키 일치 (ko 원본 → en · vi)', () {
    final ko = _arb('ko'), en = _arb('en'), vi = _arb('vi');

    test('ko 에 있는 키가 en · vi 에 모두 있고, 그 밖의 키는 없다', () {
      final k = _keys(ko).toSet();
      expect(k.length, greaterThan(100));
      for (final (lang, arb) in [('en', en), ('vi', vi)]) {
        final o = _keys(arb).toSet();
        expect(k.difference(o), isEmpty, reason: '$lang 에 없는 키');
        expect(o.difference(k), isEmpty, reason: '$lang 에만 있는 키');
      }
    });

    test('en · vi 는 키마다 @key.x-review(NEEDS_REVIEW · REVIEWED) · 빈 값 없음 · placeholder 같음', () {
      for (final (lang, arb) in [('en', en), ('vi', vi)]) {
        expect(arb['@@locale'], lang);
        for (final key in _keys(ko)) {
          final meta = arb['@$key'];
          expect(meta, isA<Map>(), reason: '$lang @$key 없음');
          expect(['NEEDS_REVIEW', 'REVIEWED'], contains((meta as Map)['x-review']), reason: '$lang @$key.x-review');
          expect((arb[key] as String).trim(), isNotEmpty, reason: '$lang $key 빈 값');
          expect(_placeholders(arb[key] as String), _placeholders(ko[key] as String), reason: '$lang $key placeholder');
        }
      }
    });

    test('ko 원본: placeholder 가 있는 키는 @key.placeholders 에 선언', () {
      for (final key in _keys(ko)) {
        final ph = _placeholders(ko[key] as String);
        if (ph.isEmpty) continue;
        final declared = (((ko['@$key'] as Map?)?['placeholders'] as Map?) ?? const {}).keys.toSet();
        expect(declared, ph, reason: key);
      }
    });

    test('기술 용어는 번역하지 않는다(EVM · QA · QAR · HRQ · ETag · If-Match · 4-eyes · OIDC)', () {
      for (final term in ['EVM', 'QAR', 'HRQ', 'ETag', 'If-Match', '4-eyes', 'OIDC', 'CUSTOMER']) {
        for (final key in _keys(ko).where((k) => (ko[k] as String).contains(term))) {
          expect(en[key] as String, contains(term), reason: 'en $key');
          expect(vi[key] as String, contains(term), reason: 'vi $key');
        }
      }
    });
  });

  group('언어 정하기 · 저장', () {
    test('기기 언어: 지원 언어 중 첫 일치, 없으면 ko', () {
      expect(resolveDeviceLocale(const [Locale('vi', 'VN')]), const Locale('vi'));
      expect(resolveDeviceLocale(const [Locale('fr'), Locale('en', 'US')]), const Locale('en'));
      expect(resolveDeviceLocale(const [Locale('fr'), Locale('ja')]), const Locale('ko'));
      expect(resolveDeviceLocale(const []), const Locale('ko'));
      expect(supportedOrNull('VI'), const Locale('vi'));
      expect(supportedOrNull('ru'), isNull, reason: 'ru 는 서버 보고서 언어일 뿐 화면 언어가 아니다');
    });

    test('저장된 선택 → 기기 언어 → ko, 고르면 기기 로컬에 저장', () async {
      final st = MemoryStore();
      final a = LocaleState(st, deviceLocales: const [Locale('en', 'US')]);
      await a.load();
      expect(a.locale, const Locale('en'));
      expect(a.chosen, isFalse);
      await a.select(const Locale('vi'));
      expect(st.data[LocaleState.key], 'vi');
      final b = LocaleState(st, deviceLocales: const [Locale('en')]);
      await b.load();
      expect(b.locale, const Locale('vi'), reason: '저장된 선택이 기기 언어보다 먼저');
      expect(b.chosen, isTrue);
      st.data[LocaleState.key] = 'fr';
      final c = LocaleState(st);
      await c.load();
      expect(c.locale, const Locale('ko'), reason: '지원 안 하는 저장 값 → 기기 언어 없음 → ko');
    });

    testWidgets('시험 기본(기기 언어를 주지 않음)은 ko — 기존 시험의 한국어 문구 그대로', (t) async {
      final (deps, _) = await _pumpApp(t);
      expect(deps.locale.locale, const Locale('ko'));
      expect(find.text('G1 현장·비전 AI'), findsOneWidget);
    });

    testWidgets('기기 언어가 vi 면 처음부터 vi', (t) async {
      await _pumpApp(t, device: const [Locale('vi', 'VN')]);
      expect(find.text(_t('vi').navGroupG1), findsOneWidget);
      expect(find.byKey(const ValueKey('locale-current')), findsOneWidget);
      expect(find.text('VI'), findsOneWidget);
    });

    testWidgets('앱 바 메뉴로 EN 선택 → 바로 바뀌고, 다시 열어도 EN(기기 로컬 유지)', (t) async {
      final (_, st) = await _pumpApp(t);
      expect(find.text('프로젝트'), findsWidgets);
      await t.tap(find.byKey(const ValueKey('locale-menu')));
      await t.pumpAndSettle();
      expect(find.text('VI  Tiếng Việt'), findsOneWidget);
      await t.tap(find.byKey(const ValueKey('locale-en')));
      await t.pumpAndSettle();
      expect(find.text('Projects'), findsWidgets);
      expect(find.text('G1 Field · vision AI'), findsOneWidget);
      expect(st.data[LocaleState.key], 'en');

      // 앱을 다시 시작(같은 기기 저장소)
      await _pumpApp(t, store: st);
      expect(find.text('Projects'), findsWidgets);
      expect(find.text('EN'), findsOneWidget);
      expect(find.byWidgetPredicate((w) => w is Title && w.title == 'Dashboard — Atom ERP'), findsOneWidget);
    });
  });

  group('세 언어 앱 셸 · nav 렌더(넘침 없음)', () {
    for (final lang in ['ko', 'en', 'vi']) {
      final tr = _t(lang);

      testWidgets('$lang 넓은 화면: 사이드 nav 전체 · 상단 바', (t) async {
        final st = MemoryStore()..data[LocaleState.key] = lang;
        // 세로를 길게 — 메뉴 40여 항목이 한 번에 그려져 모두 넘침 검사를 받는다
        await _pumpApp(t, store: st, size: const Size(1280, 4000));
        expect(t.takeException(), isNull);
        expect(find.text(tr.appTitle), findsWidgets);
        for (final g in nav) {
          expect(find.text(navGroupLabel(tr, g)), findsWidgets, reason: '$lang ${g.id}');
          for (final i in g.items) {
            expect(find.text(navItemLabel(tr, i)), findsWidgets, reason: '$lang ${i.path ?? i.label}');
          }
        }
        expect(find.text(tr.devAuthBadge), findsOneWidget);
        expect(find.byKey(const ValueKey('locale-menu')), findsOneWidget);
      });

      for (final w in [320.0, 600.0]) {
        testWidgets('$lang 좁은 화면 ${w.toInt()}px: 앱 바 · drawer nav', (t) async {
          final st = MemoryStore()..data[LocaleState.key] = lang;
          await _pumpApp(t, store: st, size: Size(w, 3200));
          expect(t.takeException(), isNull);
          expect(find.text(tr.appTitle), findsWidgets);
          await t.tap(find.byType(DrawerButton));
          await t.pumpAndSettle();
          expect(t.takeException(), isNull);
          expect(find.byKey(const ValueKey('side-nav')), findsOneWidget);
          expect(find.text(tr.navHrqStandardWorkplace), findsOneWidget);
          expect(find.text(tr.navGroupG6), findsOneWidget);
        });
      }

      testWidgets('$lang 로그인 전 화면: 안내 · 사용자 선택 · 언어 메뉴', (t) async {
        final st = MemoryStore()..data[LocaleState.key] = lang;
        final (deps, _) = await _pumpApp(t, store: st, size: const Size(360, 800));
        await deps.auth.logout();
        await t.pumpAndSettle();
        expect(t.takeException(), isNull);
        expect(find.text(tr.loginPickDevUser), findsOneWidget);
        expect(find.text(tr.userPickerHint), findsOneWidget);
        expect(find.byKey(const ValueKey('locale-menu')), findsOneWidget);
      });
    }

    testWidgets('없는 경로 · 화면 제목도 현재 언어', (t) async {
      final st = MemoryStore()..data[LocaleState.key] = 'vi';
      await _pumpApp(t, store: st, route: '/khong-co');
      expect(find.text('Không tìm thấy trang'), findsOneWidget);
      expect(pageTitleFor('/projects', _t('en')), 'Projects — Atom ERP');
      expect(pageTitleFor('/projects'), '프로젝트 — 에이톰 ERP', reason: 't 없으면 ko');
    });
  });

  group('nav 라벨 표', () {
    test('ko 번역 = nav.dart 라벨(원본과 어긋나지 않음) · en · vi 는 번역됨', () {
      final ko = _t('ko'), en = _t('en'), vi = _t('vi');
      final missing = <String>[];
      for (final g in nav) {
        expect(navGroupLabel(ko, g), g.label, reason: g.id);
        expect(navGroupLabel(en, g), isNot(g.label), reason: g.id);
        for (final i in g.items) {
          final k = navItemLabelOrNull(ko, i);
          if (k == null) {
            missing.add(i.path ?? i.label);
            continue;
          }
          expect(k, i.label, reason: '${i.path}: app_ko.arb 와 nav.dart 라벨이 다르다');
          expect(navItemLabelOrNull(en, i), isNot(i.label), reason: '${i.path} en');
          expect(navItemLabelOrNull(vi, i), isNotNull);
        }
      }
      // 다른 작업자가 새 메뉴를 넣으면 번역 전까지 한국어 라벨로 보인다(docs/I18N.md) — 시험은 알리기만 한다
      if (missing.isNotEmpty) printOnFailure('번역 표에 없는 nav 항목(한국어로 보임): $missing');
      expect(missing.length, lessThan(nav.expand((g) => g.items).length ~/ 2));
    });

    test('표에 없는 항목은 nav.dart 한국어 라벨 그대로', () {
      const extra = NavItem('새 메뉴(번역 전)', 'X', path: '/new-menu');
      expect(navItemLabel(_t('en'), extra), '새 메뉴(번역 전)');
      expect(navGroupLabel(_t('vi'), const NavGroup('G9', 'G9 새 그룹', [])), 'G9 새 그룹');
    });
  });

  group('공용 부품 · 오류 매핑', () {
    Widget host(Widget child, String? lang) => MaterialApp(
          locale: lang == null ? null : Locale(lang),
          supportedLocales: appSupportedLocales,
          localizationsDelegates: lang == null ? null : appLocalizationsDelegates,
          home: Scaffold(body: child),
        );

    final rows = [
      {'n': 1},
      {'n': 2},
    ];

    testWidgets('표 도구줄: 검색 칸 · 건수 · 빈 상태 — Localizations 없으면 ko', (t) async {
      await t.pumpWidget(host(DataTableView<Map<String, int>>(rows: rows, columns: [Col('n', (r) => r['n'])]), null));
      expect(find.text('검색(모든 칸)'), findsOneWidget);
      expect(find.text('2 / 2건'), findsOneWidget);
      await t.pumpWidget(host(DataTableView<Map<String, int>>(rows: const [], columns: [Col('n', (r) => r['n'])]), null));
      expect(find.text('데이터가 없습니다'), findsOneWidget);
    });

    for (final lang in ['en', 'vi']) {
      testWidgets('$lang 표 도구줄 · 정렬 안내(화면 낭독기) · 빈 상태', (t) async {
        final tr = _t(lang);
        final sem = t.ensureSemantics();
        await t.pumpWidget(host(DataTableView<Map<String, int>>(rows: rows, columns: [Col('n', (r) => r['n'])]), lang));
        expect(find.text(tr.tableSearchHint), findsOneWidget);
        expect(find.text(tr.tableCount(2, 2)), findsOneWidget);
        await t.tap(find.byKey(const ValueKey('th-n')));
        await t.pump();
        expect(t.getSemantics(find.bySemanticsLabel(tr.tableColumnSemantics('n'))).value, tr.tableSortAsc);
        await t.pumpWidget(host(DataTableView<Map<String, int>>(rows: const [], columns: [Col('n', (r) => r['n'])]), lang));
        expect(find.text(tr.tableEmpty), findsOneWidget);
        sem.dispose();
      });
    }

    testWidgets('확인 대화상자 · 입력 대화상자 버튼 · 필수 칸 안내(vi)', (t) async {
      final tr = _t('vi');
      late BuildContext ctx;
      await t.pumpWidget(host(Builder(builder: (c) {
        ctx = c;
        return const SizedBox();
      }), 'vi'));
      final f = confirm(ctx, 'x?');
      await t.pumpAndSettle();
      expect(find.text(tr.commonOk), findsOneWidget);
      expect(find.text(tr.commonCancel), findsOneWidget);
      await t.tap(find.text(tr.commonOk));
      await t.pumpAndSettle();
      expect(await f, isTrue);

      final g = formDialog(ctx, 'T', const [FSpec('a', 'Tên', required: true)]);
      await t.pumpAndSettle();
      expect(find.text(tr.commonSave), findsOneWidget);
      await t.tap(find.byKey(const ValueKey('form-submit')));
      await t.pumpAndSettle();
      expect(find.text(tr.formRequired('Tên')), findsOneWidget);
      await t.tap(find.text(tr.commonCancel));
      await t.pumpAndSettle();
      expect(await g, isNull);
    });

    testWidgets('오류 상자: 제목 · 상태 설명은 현재 언어, 본문은 서버 문구 그대로', (t) async {
      final tr = _t('en');
      final e = ProblemError({'status': 403, 'code': 'FORBIDDEN', 'detail': '권한 없음(서버 문구)'});
      await t.pumpWidget(host(ProblemBox(e, onRetry: () {}), 'en'));
      expect(find.text('HTTP 403 FORBIDDEN'), findsOneWidget);
      expect(find.text(tr.errStatus403), findsOneWidget);
      expect(find.text('권한 없음(서버 문구)'), findsOneWidget);
      expect(find.text(tr.commonRetry), findsOneWidget);

      final net = ProblemError({'status': 0, 'code': 'NETWORK', 'title': '서버에 연결할 수 없습니다', 'detail': '백엔드(http://x)에 연결하지 못했습니다.'});
      await t.pumpWidget(host(ProblemBox(net), 'vi'));
      expect(find.text(_t('vi').errNetworkTitle), findsOneWidget);
      expect(find.text(_t('vi').errNetworkDetail), findsOneWidget);
      await t.pumpWidget(host(ProblemBox(net), 'ko'));
      expect(find.text('서버에 연결할 수 없습니다'), findsOneWidget);
      expect(find.text('백엔드(http://x)에 연결하지 못했습니다.'), findsOneWidget, reason: 'ko 는 앱 원문(주소 포함)');
    });

    test('HTTP 상태 → 설명 매핑', () {
      final tr = _t('ko');
      expect(problemStatusHint(tr, 409), tr.errStatus409);
      expect(problemStatusHint(tr, 412), tr.errStatus412);
      expect(problemStatusHint(tr, 503), tr.errStatus5xx);
      expect(problemStatusHint(tr, 418), isNull);
      expect(problemSnack(tr, ProblemError({'status': 409, 'code': 'X', 'detail': 'd'})), 'X — d');
      expect(problemTitle(tr, StateError('s')), '오류');
    });

    test('차트 요약 · 세로 축 눈금(언어별)', () {
      const s = [Series('A', [1, 2, null, 4], Color(0xFF000000))];
      expect(chartSummary('', const ['1', '2', '3', '4'], s), startsWith('꺾은선 차트. 가로 축 1 ~ 4 (4개).'));
      expect(chartSummary('', const ['1', '2', '3', '4'], s, _t('en')), 'Line chart. X axis 1 to 4 (4 points). A: 3 points, first 1, last 4, min 1, max 4.');
      expect(axisNumber(1.5e8, 'ko'), '1.5억');
      expect(axisNumber(1.5e8, 'en'), '150M');
      expect(axisNumber(3.5, 'vi'), '3.50');
    });
  });
}
