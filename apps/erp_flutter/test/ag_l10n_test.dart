import 'dart:convert';
import 'dart:io';

import 'package:erp_flutter/api/http_client.dart';
import 'package:erp_flutter/app/app.dart';
import 'package:erp_flutter/app/locale_state.dart';
import 'package:erp_flutter/app/nav.dart';
import 'package:erp_flutter/app/router.dart';
import 'package:erp_flutter/app/storage.dart';
import 'package:erp_flutter/auth/auth_state.dart';
import 'package:erp_flutter/auth/dev_users.dart';
import 'package:erp_flutter/features/cst/cst_fx_account_api.dart';
import 'package:erp_flutter/features/cst/cst_fx_account_page.dart';
import 'package:erp_flutter/l10n/l10n.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

import '../tool/count_ko_literals.dart';
import 'helpers.dart';

/// 묶음 AG(2026-12-04): 남은 화면 다국어 마무리 — /cst/fx-account-mappings 화면(`cstFxa…` 키) · nav 키,
/// 앱 전체 남은 한국어 리터럴 = 의도적 목록뿐, router 의 모든 경로를 세 언어로 열어 en · vi 화면에 한글이 없는지.
Map<String, dynamic> _arb(String lang) => (jsonDecode(File('lib/l10n/app_$lang.arb').readAsStringSync()) as Map).cast<String, dynamic>();

Iterable<String> _keys(Map<String, dynamic> arb) => arb.keys.where((k) => !k.startsWith('@'));

/// 앱 전체(lib/, 생성 파일 app_localizations*.dart 제외)에서 한국어 리터럴이 남아도 되는 파일 → 상한(docs/I18N.md "남은 화면 목록").
/// 여기에 없는 파일은 0 이어야 한다. lib/app/nav.dart 는 nav 그룹 · 항목 ko 라벨 수(아래 시험에서 nav 표로 계산)와 같아야 한다.
const _intentionalCap = <String, int>{
  'lib/api/labels.dart': 316, // 코드 라벨 56개 표의 ko 원본(묶음 R)
  'lib/api/http_client.dart': 2, // 서버 연결 실패 ko 원문(en · vi 는 errNetworkDetail)
  'lib/api/module_apis.dart': 2, // 합성 스냅샷 예시 자료
  'lib/auth/dev_users.dart': 34, // dev 사용자 이름 · 메모(합성 자료)
  'lib/features/hrq/hrq_input_api.dart': 19, // HrqLabelMap ko 원본 18 · CSV 양식 합성 예시 1
  'lib/features/hrq/hrq_pages.dart': 4, // HrqLabelMap ko 원본
  'lib/features/hrq/standard_workplace_page.dart': 9, // HrqLabelMap ko 원본
  'lib/features/fac/fac_pages.dart': 2, // 서버 저장 입력 기본값
  'lib/features/rpt/rpt_pages.dart': 2, // 서버 저장 합성 기본값
  'lib/features/dem/dem_page.dart': 1, // 합성 받는 사람
  'lib/features/drone/drone_pages.dart': 1, // 서버 저장 관할 기관 기본값
  'lib/features/crack_review/crack_review_logic.dart': 1, // FLD 결함에 저장되는 초안 메모
  'lib/l10n/code_labels.dart': 3, // LabelMap 읽기 전용 개발자 오류
  'lib/l10n/formats.dart': 1, // ko 원화 형식 "원"
  'lib/l10n/l10n.dart': 1, // 경로 없는 nav 항목의 대체 키(ko 라벨)
  'lib/widgets/line_chart.dart': 2, // ko 전용 세로 축 눈금 억 · 만
};

const _allRoles = ['EXEC', 'SALES', 'PM', 'ENG', 'QA', 'ADMIN', 'LABELER', 'SYSADMIN', 'EMPLOYEE', 'FIN', 'AUDITOR'];
const _me = '00000000-0000-7000-8000-000000000009';

/// 경로 변수 → 합성 ID
const _ids = {'id': 'x1', 'revId': 'rv1', 'roundId': 'rd1', 'attachmentId': 'a1'};

String _concrete(String pattern) => pattern.replaceAllMapped(RegExp(r':(\w+)'), (m) => _ids[m[1]] ?? 'x1');

const _mappings = [
  {
    'id': 'm1', 'companyCode': 'ATOM', 'effectiveFrom': '2035-01-01', 'accountRole': 'GAIN', 'gainLoss': 'GAIN', 'fxKind': 'UNREALIZED',
    'accountCode': 'T9901', 'accountName': 'Synthetic FX gain', 'status': 'PENDING', 'verified': false, 'source': 'synthetic',
  },
  {
    'id': 'm2', 'companyCode': 'ATOM', 'effectiveFrom': '2035-01-01', 'accountRole': 'COUNTER_ASSET', 'fxKind': 'UNREALIZED',
    'accountCode': 'T9903', 'accountName': 'Synthetic contract asset', 'status': 'APPROVED', 'verified': true, 'source': 'synthetic',
    'decidedAt': '2035-01-02T01:00:00Z',
  },
  {
    'id': 'm3', 'companyCode': 'ATOM', 'effectiveFrom': '2035-01-01', 'gainLoss': 'LOSS', 'fxKind': 'UNREALIZED',
    'accountCode': 'T9902', 'accountName': 'Synthetic FX loss', 'status': 'REJECTED', 'verified': false, 'source': 'synthetic',
    'decidedAt': '2035-01-02T01:00:00Z', 'rejectReason': 'synthetic reason',
  },
];

/// 합성 자료(실제 회사 · 개인 정보 아님). en · vi 화면 한글 검사를 위해 영어로 둔다. 그 밖의 GET 은 FakeServer 기본값(빈 목록).
FakeServer _server() => FakeServer()
  ..json('GET', '/api/v1/core/projects', [
    {'id': 'p1', 'projectNo': 'PRJ-2026-0001', 'name': 'Synthetic project', 'serviceType': 'PRECISE_DIAG', 'clientId': 'c1', 'status': 'IN_PROGRESS', 'contractAmount': 50000000, 'version': 1},
  ])
  ..json('GET', '/api/v1/cst/fx-account-mappings/effective', {
    'companyCode': 'ATOM',
    'gain': {'accountCode': 'T9901', 'accountName': 'Synthetic FX gain', 'effectiveFrom': '2035-01-01'},
    'loss': null,
    'counterAsset': {'accountCode': 'T9903', 'accountName': 'Synthetic contract asset', 'effectiveFrom': '2035-01-01'},
  })
  ..json('GET', '/api/v1/cst/fx-account-mappings', _mappings);

const _gate = {
  'type': 'about:blank', 'title': 'Conflict', 'status': 409, 'code': 'CST-409-041', 'detail': 'synthetic',
  'periodYm': '203403', 'valuationDate': '2034-03-31', 'maxAgeDays': 7,
  'missingRates': [
    {'currency': 'CHF', 'latestRateDate': '2034-01-05', 'staleDays': 85, 'projects': [{'projectId': 'p1', 'projectNo': 'PRJ-2034-0001'}, {'projectId': 'p2', 'projectNo': 'PRJ-2034-0002'}]},
    {'currency': 'GBP', 'latestRateDate': null, 'staleDays': null, 'projects': [{'projectId': 'p3', 'projectNo': 'PRJ-2034-0003'}]},
  ],
};

Future<void> _settle(WidgetTester t) async {
  for (var i = 0; i < 20; i++) {
    await t.pump(const Duration(milliseconds: 100));
  }
}

/// 화면에 그려진 글자 전부(RichText · EditableText)
List<String> _renderedTexts(WidgetTester t) => [
      for (final w in t.widgetList<RichText>(find.byType(RichText))) w.text.toPlainText(),
      for (final w in t.widgetList<EditableText>(find.byType(EditableText))) w.controller.text,
    ];

/// 데이터라 번역하지 않는 한글 — 합성 dev 사용자 이름 · 메모 · 고객사 이름뿐(nav 항목 예외는 없다: 모든 nav 항목에 키가 있다)
final _dataTexts = {for (final u in devUsers) ...[u.name, if (u.note != null) u.note!, if (u.clientName != null) u.clientName!]};

Future<void> _open(WidgetTester t, String lang, String route, {double w = 1280, double h = 2400, bool customer = false}) async {
  final store = MemoryStore()..data[LocaleState.key] = lang;
  final session = customer
      ? Session.fromDev(devUsers.firstWhere((u) => u.roles.contains('CUSTOMER')), clientOrgId: 'org-1')
      : const Session(actorId: _me, name: 'All roles', roles: _allRoles);
  store.data[AuthState.devKey] = jsonEncode(session.toJson());
  t.view.physicalSize = Size(w, h);
  t.view.devicePixelRatio = 1;
  final deps = AppDeps.create(store: store, client: _server().api(), mode: AuthMode.dev);
  await deps.init();
  await t.pumpWidget(ErpApp(key: ValueKey('$lang$route$w$customer'), deps: deps, initialRoute: route));
  await _settle(t);
}

void main() {
  tearDown(() => AppLocale.set(const Locale('ko'), rebuild: false));

  group('AG ARB 키(cstFxa… · nav)', () {
    final ko = _arb('ko'), en = _arb('en'), vi = _arb('vi');
    final fxa = _keys(ko).where((k) => k.startsWith('cstFxa')).toList();

    test('cstFxa… 48개 + navCstFxAccountMappings · ko description · en/vi NEEDS_REVIEW · en/vi 에 한글 없음 · placeholder 같음', () {
      expect(fxa.length, greaterThanOrEqualTo(48));
      for (final k in [...fxa, 'navCstFxAccountMappings']) {
        expect((ko['@$k'] as Map)['description'], isNotEmpty, reason: k);
        final ph = RegExp(r'\{(\w+)\}').allMatches(ko[k] as String).map((m) => m[1]).toSet();
        for (final (lang, arb) in [('en', en), ('vi', vi)]) {
          expect(arb[k], isA<String>(), reason: '$lang $k');
          expect((arb['@$k'] as Map)['x-review'], isIn(['NEEDS_REVIEW', 'REVIEWED']), reason: '$lang $k'); // 검수 도구(tool/l10n_review.dart)가 REVIEWED 로 바꾼다
          expect(RegExp('[가-힣]').hasMatch(arb[k] as String), isFalse, reason: '$lang $k 에 한글이 남음: ${arb[k]}');
          expect(RegExp(r'\{(\w+)\}').allMatches(arb[k] as String).map((m) => m[1]).toSet(), ph, reason: '$lang $k placeholder');
        }
      }
    });

    test('기술 용어 · 코드는 en · vi 에도 그대로(EXEC · FAILED · 4-eyes · verified)', () {
      const terms = ['EXEC', 'FAILED', '4-eyes', 'verified'];
      for (final k in fxa) {
        for (final term in terms) {
          if (!(ko[k] as String).contains(term)) continue;
          expect(en[k] as String, contains(term), reason: 'en $k');
          expect(vi[k] as String, contains(term), reason: 'vi $k');
        }
      }
    });

    test('모든 nav 항목에 번역 키가 있다(ko 키 값 = nav.dart 라벨)', () {
      for (final g in nav) {
        expect(navGroupLabel(koStrings, g), g.label, reason: g.id);
        for (final i in g.items) {
          expect(navItemLabelOrNull(koStrings, i), i.label, reason: '${i.path ?? i.label} — ARB 3개 + navItemLabelOrNull 한 줄(docs/I18N.md)');
          for (final lang in ['en', 'vi']) {
            final v = navItemLabelOrNull(lookupAppLocalizations(Locale(lang)), i);
            expect(v, isNotNull, reason: '$lang ${i.path}');
            expect(RegExp('[가-힣]').hasMatch(v!), isFalse, reason: '$lang ${i.path}: $v');
          }
        }
      }
      expect(navItemLabel(lookupAppLocalizations(const Locale('en')), nav.expand((g) => g.items).firstWhere((i) => i.path == '/cst/fx-account-mappings')),
          'FX gain/loss account mapping (Douzone)');
    });
  });

  group('남은 한국어 리터럴 — 앱 전체(tool/count_ko_literals.dart)', () {
    test('/cst/fx-account-mappings 화면 · cst 폴더 0', () {
      expect(countKoLiterals('lib/features/cst/cst_fx_account_page.dart'), 0);
      expect(countKoLiterals('lib/features/cst/cst_fx_account_api.dart'), 0);
      expect(countKoLiterals('lib/features/cst'), 0);
    });

    test('의도적 목록 밖의 파일은 0 · 목록 안은 상한 이하 · nav.dart 는 라벨 수만', () {
      final navLabels = nav.length + nav.fold<int>(0, (s, g) => s + g.items.length);
      final caps = {..._intentionalCap, 'lib/app/nav.dart': navLabels};
      final over = <String>[];
      var total = 0;
      for (final f in dartFiles('lib')) {
        final path = f.path.replaceAll(r'\', '/');
        if (RegExp(r'lib/l10n/app_localizations(_\w+)?\.dart$').hasMatch(path)) continue; // 생성 파일
        final n = koLiterals(f.readAsStringSync()).length;
        total += n;
        if (n > (caps[path] ?? 0)) over.add('$path $n (상한 ${caps[path] ?? 0})');
      }
      expect(over, isEmpty, reason: '새 화면 문구는 ARB 로(docs/I18N.md "옮기는 방법")');
      expect(total, lessThanOrEqualTo(caps.values.fold<int>(0, (s, v) => s + v)));
    });
  });

  group('/cst/fx-account-mappings — ko 결과는 예전 그대로 · en/vi 는 번역(context 없는 표 · 함수)', () {
    final rows = missingFxRates(ProblemError(Map<String, dynamic>.from(_gate)));

    test('ko: 표 · 줄 문장 = 예전 const 표 · 문자열', () {
      expect(fxGainLossLabel, {'GAIN': '외화환산이익', 'LOSS': '외화환산손실'});
      expect(fxAccountRoleLabel, {'GAIN': '외화환산이익', 'LOSS': '외화환산손실', 'COUNTER_ASSET': '상대 계정(외화 계약자산 · 채권)'});
      expect(fxAccountRoleLabel.keys, ['GAIN', 'LOSS', 'COUNTER_ASSET']);
      expect(fxMappingStatusLabel, {'PENDING': '승인 대기', 'APPROVED': '승인', 'REJECTED': '반려'});
      expect(fxMappingStatusLabel.keys, ['PENDING', 'APPROVED', 'REJECTED']);
      expect(missingFxRateLine(rows[0]), 'CHF — 마지막 환율 2034-01-05(85일 전) · 프로젝트 PRJ-2034-0001, PRJ-2034-0002');
      expect(missingFxRateLine(rows[1]), 'GBP — 입력한 환율 없음 · 프로젝트 PRJ-2034-0003');
    });

    test('en · vi: 번역(한글 없음) · 키 순서 같음', () {
      AppLocale.set(const Locale('en'), rebuild: false);
      expect(fxAccountRoleText({'accountRole': 'COUNTER_ASSET'}), 'Counter account (foreign-currency contract assets · receivables)');
      expect(fxAccountRoleText({'gainLoss': 'LOSS'}), 'FX translation loss');
      expect(fxAccountRoleText({'accountRole': 'X'}), 'X');
      expect(missingFxRateLine(rows[0]), 'CHF — last rate 2034-01-05 (85 days ago) · projects PRJ-2034-0001, PRJ-2034-0002');
      expect(missingFxRateLine(rows[1]), 'GBP — No rate entered · projects PRJ-2034-0003');
      for (final lang in ['en', 'vi']) {
        AppLocale.set(Locale(lang), rebuild: false);
        expect(fxAccountRoleLabel.keys, ['GAIN', 'LOSS', 'COUNTER_ASSET']);
        expect(fxMappingStatusLabel.keys, ['PENDING', 'APPROVED', 'REJECTED']);
        for (final v in [...fxAccountRoleLabel.values, ...fxMappingStatusLabel.values, ...rows.map(missingFxRateLine)]) {
          expect(RegExp('[가-힣]').hasMatch(v), isFalse, reason: '$lang: $v');
        }
      }
    });
  });

  group('/cst/fx-account-mappings 화면 — 세 언어 렌더', () {
    for (final lang in ['ko', 'en', 'vi']) {
      for (final w in [360.0, 1280.0]) {
        testWidgets('$lang ${w.toInt()}px: 예외 · 넘침 없음 · 제목 · 상태 · 적용 매핑${lang == 'ko' ? '' : ' · 한글 없음'}', (t) async {
          final tr = lookupAppLocalizations(Locale(lang));
          await _open(t, lang, '/cst/fx-account-mappings', w: w, h: 3000);
          expect(t.takeException(), isNull);
          expect(find.text(tr.cstFxaTitle), findsWidgets);
          expect(find.text(tr.cstFxaStPending), findsWidgets);
          expect(find.text(tr.cstFxaStRejected), findsWidgets);
          expect(find.textContaining(tr.cstFxaEffectiveValue('T9901', 'Synthetic FX gain', '2035-01-01')), findsOneWidget);
          expect(find.text(tr.cstFxaEffectiveNone), findsOneWidget, reason: '손실 칸 없음');
          if (lang == 'ko') {
            expect(find.text('환산손익 계정 매핑 (더존)'), findsWidgets);
            expect(find.text('오늘 적용 매핑 (회사 ATOM)'), findsOneWidget);
          } else {
            final left = [for (final s in _renderedTexts(t)) if (RegExp('[가-힣]').hasMatch(s) && !_dataTexts.any(s.contains)) s];
            expect(left, isEmpty, reason: '$lang 화면에 남은 한글');
          }
          t.view.reset();
        });
      }
    }

    for (final lang in ['en', 'vi']) {
      testWidgets('$lang 360px: 등록 · 반려 대화상자 · 승인 확인 · 월 마감 409 대화상자 — 넘침 없음 · 화면 폭 안 · 한글 없음', (t) async {
        final tr = lookupAppLocalizations(Locale(lang));
        await _open(t, lang, '/cst/fx-account-mappings', w: 360, h: 3000);

        Future<void> check(String what, {String? close}) async {
          expect(find.byType(AlertDialog), findsOneWidget, reason: what);
          expect(t.takeException(), isNull, reason: '$lang $what');
          final rect = t.getRect(find.byType(AlertDialog));
          expect(rect.left, greaterThanOrEqualTo(0), reason: what);
          expect(rect.right, lessThanOrEqualTo(360), reason: what);
          final left = [for (final s in _renderedTexts(t)) if (RegExp('[가-힣]').hasMatch(s) && !_dataTexts.any(s.contains)) s];
          expect(left, isEmpty, reason: '$lang $what');
          await t.tap(find.text(close ?? tr.commonCancel).last);
          await t.pumpAndSettle();
          expect(find.byType(AlertDialog), findsNothing, reason: what);
        }

        await t.ensureVisible(find.byKey(const ValueKey('fx-account-register')));
        await t.tap(find.byKey(const ValueKey('fx-account-register')));
        await t.pumpAndSettle();
        expect(find.text(tr.cstFxaRegisterDialog), findsOneWidget);
        expect(find.text(tr.cstFxaRegisterNote), findsOneWidget);
        await check('register');

        await t.ensureVisible(find.text(tr.cstFxaRejectBtn).first);
        await t.tap(find.text(tr.cstFxaRejectBtn).first);
        await t.pumpAndSettle();
        expect(find.text(tr.cstFxaRejectDialog('T9901', 'Synthetic FX gain')), findsOneWidget);
        await check('reject');

        await t.ensureVisible(find.byKey(const ValueKey('fx-account-approve-m1')));
        await t.tap(find.byKey(const ValueKey('fx-account-approve-m1')));
        await t.pumpAndSettle();
        expect(find.text(tr.cstFxaApproveConfirm(tr.cstFxaRoleGain, 'T9901', 'Synthetic FX gain', '2035-01-01')), findsOneWidget);
        await check('approve confirm');

        showFxCloseRateMissingDialog(t.element(find.byType(CstFxAccountPage)), ProblemError(Map<String, dynamic>.from(_gate)));
        await t.pumpAndSettle();
        expect(find.text(tr.cstFxaGateTitle), findsOneWidget);
        expect(find.text(tr.cstFxaGateBody('2034-03-31', '7')), findsOneWidget);
        expect(find.text(tr.cstFxaGateGo), findsOneWidget);
        await check('close gate', close: tr.commonClose);
        t.view.reset();
      });
    }
  });

  /// router 의 모든 RouteDef — 넓이 1280 · 세 언어. 경로 변수는 합성 ID. 탭이 있는 화면은 탭마다. 고객 포털 경로는 고객 사용자로.
  group('앱 전체 경로 × 세 언어(1280 px) — en · vi 화면에 한글이 보이지 않는다', () {
    test('경로 표에 빠진 것 없음(시험이 router 표를 그대로 씀)', () {
      expect(routes.length, greaterThanOrEqualTo(60)); // 2026-12-04 기준 60개(고객 포털 4 포함)
      for (final r in routes) {
        expect(resolveRoute(_concrete(r.pattern)).def, same(r), reason: r.pattern);
      }
    });

    for (final lang in ['ko', 'en', 'vi']) {
      for (final r in routes) {
        final route = _concrete(r.pattern);
        testWidgets('$lang $route — 예외 · 넘침 없음${lang == 'ko' ? '' : ' · 한글 문구 없음'}', (t) async {
          final hangul = RegExp('[가-힣]');
          final left = <String>{};
          void check(String where) {
            expect(t.takeException(), isNull, reason: '$lang $where');
            if (lang == 'ko') return;
            for (final s in _renderedTexts(t)) {
              if (hangul.hasMatch(s) && !_dataTexts.any(s.contains)) left.add('$where: $s');
            }
          }

          await _open(t, lang, route, customer: r.portal);
          expect(AppLocale.languageCode, lang);
          // 화면이 실제로 그려졌는지: 직원 화면은 넓은 화면 옆 nav(이번에 키를 단 항목 포함), 포털은 포털 탭
          final tr = lookupAppLocalizations(Locale(lang));
          if (r.portal) {
            expect(find.text(tr.ptlNavNotifications), findsWidgets, reason: '$lang $route 포털 셸');
          } else {
            final fxa = nav.expand((g) => g.items).firstWhere((i) => i.path == '/cst/fx-account-mappings');
            expect(find.text(navItemLabel(tr, fxa)), findsWidgets, reason: '$lang $route 옆 nav');
          }
          expect(_renderedTexts(t).length, greaterThan(10), reason: '$lang $route 그려진 글자');
          check(route);
          final tabs = find.byType(Tab).evaluate().length;
          for (var i = 0; i < tabs; i++) {
            await t.tap(find.byType(Tab).at(i), warnIfMissed: false);
            await _settle(t);
            check('$route 탭 $i');
          }
          t.view.reset();
          expect(left, isEmpty, reason: '$lang 화면에 남은 한글 문구');
        });
      }
    }
  });
}
