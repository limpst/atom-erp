import 'dart:convert';

import 'package:erp_flutter/api/i18n_fx_api.dart';
import 'package:erp_flutter/app/app.dart';
import 'package:erp_flutter/app/storage.dart';
import 'package:erp_flutter/auth/auth_state.dart';
import 'package:erp_flutter/auth/dev_users.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

import 'helpers.dart';

/// 해외 · 다국어 지원(2026-12-03): 보고서 언어 · 미리보기 · 용어집, 다통화 원가 · 환율 화면 — 합성 데이터만
DevUser user(String name) => devUsers.firstWhere((u) => u.name == name);

const _projects = [
  {'id': 'p1', 'projectNo': 'PRJ-2026-9001', 'name': '(합성) 딜리 교량 진단', 'status': 'ACTIVE', 'serviceType': 'PRECISE_DIAG', 'version': 0},
];

Future<FakeServer> pump(WidgetTester t, String route, DevUser u, void Function(FakeServer s) setup) async {
  t.view.physicalSize = const Size(1400, 1100);
  t.view.devicePixelRatio = 1;
  addTearDown(t.view.reset);
  final s = FakeServer();
  s.json('GET', '/api/v1/core/projects', _projects);
  setup(s);
  final st = MemoryStore()..data[AuthState.devKey] = jsonEncode(Session.fromDev(u).toJson());
  final deps = AppDeps.create(store: st, client: s.api(), mode: AuthMode.dev);
  await deps.init();
  await t.pumpWidget(ErpApp(deps: deps, initialRoute: route));
  await t.pumpAndSettle();
  return s;
}

const _glossaries = [
  {'language': 'ko', 'name': '한국어', 'glossaryVersion': '2026.1', 'reviewStatus': 'SOURCE', 'fallback': null, 'entries': 45, 'missingKeys': 0},
  {'language': 'en', 'name': 'English', 'glossaryVersion': '2026.1', 'reviewStatus': 'NEEDS_REVIEW', 'fallback': 'ko', 'entries': 45, 'missingKeys': 0},
  {'language': 'vi', 'name': 'Tiếng Việt', 'glossaryVersion': '2026.1', 'reviewStatus': 'NEEDS_REVIEW', 'fallback': 'en', 'entries': 45, 'missingKeys': 0},
  {'language': 'ru', 'name': 'Русский', 'glossaryVersion': '2026.1', 'reviewStatus': 'SKELETON', 'fallback': 'en', 'entries': 45, 'missingKeys': 45},
];

void main() {
  group('통화 표시', () {
    test('ISO 4217 자릿수 · 천 단위 쉼표 · 음수', () {
      expect(fmtCurrency(17163568, 'KRW'), '17,163,568 KRW');
      expect(fmtCurrency('12345.6', 'USD'), '12,345.60 USD');
      expect(fmtCurrency(1000000, 'VND'), '1,000,000 VND');
      expect(fmtCurrency(-250000.5, 'KGS'), '-250,000.50 KGS');
      expect(fmtCurrency(null, 'USD'), '—');
      expect(minorDigits('JPY'), 0);
      expect(minorDigits('EUR'), 2);
    });
  });

  testWidgets('리비전: 언어 선택 → 미리보기(그 언어 템플릿 글자 · 검수 경고) → 이 언어로 지정(PUT)', (t) async {
    final s = await pump(t, '/reports/r1/revisions/v1', user('최책임'), (s) {
      s.json('GET', '/api/v1/rpt/revisions/v1', {'id': 'v1', 'revNo': 1, 'status': 'COMPOSING', 'language': 'ko', 'snapshotId': 's1', 'version': 4});
      s.json('GET', '/api/v1/rpt/revisions/v1/grade', {'members': [], 'computedGrade': 'B'});
      s.json('GET', '/api/v1/rpt/glossaries', _glossaries);
      s.on('GET', '/api/v1/rpt/revisions/v1/preview', (r) => {
            'revisionId': 'v1', 'language': r.url.queryParameters['language'], 'revisionLanguage': 'ko', 'source': 'PREVIEW_COMPOSE',
            'glossary': {'name': 'English', 'glossaryVersion': '2026.1', 'reviewStatus': 'NEEDS_REVIEW', 'fallback': 'ko', 'missingKeys': []},
            'template': {'packageRef': 'classpath:rpt/templates/RT_COMMON/2026.1.0-en', 'semver': '2026.1.0'},
            'hwpx': {'valid': true, 'paragraphs': 30, 'tables': 3, 'errors': []},
            'lines': ['(Synthetic) Dili bridge report', 'Facility: Synthetic Bridge', '1. Overview'],
            'warnings': ['용어집 en 2026.1 검수 상태 NEEDS_REVIEW'],
          });
      s.json('PUT', '/api/v1/rpt/revisions/v1/language', {'id': 'v1', 'language': 'en', 'recomposed': true, 'version': 6});
    });
    expect(find.text('보고서 언어 · 미리보기'), findsOneWidget);
    expect(find.text('현재 KO'), findsOneWidget);
    await t.tap(find.byKey(const ValueKey('rpt-language')));
    await t.pumpAndSettle();
    await t.tap(find.text('en · English (빈 키 0)').last);
    await t.pumpAndSettle();
    await t.tap(find.byKey(const ValueKey('rpt-preview')));
    await t.pumpAndSettle();
    expect(s.calls('GET', '/api/v1/rpt/revisions/v1/preview').single.url.queryParameters['language'], 'en');
    expect(find.text('Facility: Synthetic Bridge'), findsOneWidget);
    expect(find.textContaining('NEEDS_REVIEW'), findsWidgets);
    await t.tap(find.byKey(const ValueKey('rpt-set-language')));
    await t.pumpAndSettle();
    final put = s.calls('PUT', '/api/v1/rpt/revisions/v1/language').single;
    expect(jsonDecode(put.body), {'language': 'en'});
  });

  testWidgets('리비전: 발행본(PUBLISHED)은 언어 지정 버튼이 꺼진다', (t) async {
    await pump(t, '/reports/r1/revisions/v1', user('최책임'), (s) {
      s.json('GET', '/api/v1/rpt/revisions/v1', {'id': 'v1', 'revNo': 1, 'status': 'PUBLISHED', 'language': 'vi', 'snapshotId': 's1', 'version': 9});
      s.json('GET', '/api/v1/rpt/glossaries', _glossaries);
    });
    expect(find.text('현재 VI'), findsOneWidget);
    expect(t.widget<FilledButton>(find.byKey(const ValueKey('rpt-set-language'))).onPressed, isNull);
  });

  testWidgets('용어집 화면: 언어별 검수 상태 · 키 × 언어 비교', (t) async {
    await pump(t, '/rpt/glossary', user('한품질'), (s) {
      s.json('GET', '/api/v1/rpt/glossaries', _glossaries.take(2).toList());
      for (final g in [
        {'language': 'ko', 'name': '한국어', 'review': {'status': 'SOURCE'}, 'grades': {'A': '우수'}, 'sections': {'ch1.overview': '1. 개요'}},
        {'language': 'en', 'name': 'English', 'review': {'status': 'NEEDS_REVIEW'}, 'grades': {'A': 'Excellent'}, 'sections': {'ch1.overview': '1. Overview'}},
      ]) {
        s.json('GET', '/api/v1/rpt/glossaries/${g['language']}', {...g, 'glossaryVersion': '2026.1', 'missingKeys': []});
      }
    });
    expect(find.text('검수 필요'), findsOneWidget);
    expect(find.text('Excellent'), findsOneWidget);
    expect(find.text('1. 개요'), findsOneWidget);
  });

  testWidgets('다통화: 환율 목록 · 수익성/EVM KRW 와 원통화(USD) 두 칸 · 재무는 환율 입력', (t) async {
    final s = await pump(t, '/cst/fx-rates', user('윤재무'), (s) {
      s.json('GET', '/api/v1/cst/currencies', [
        {'code': 'KRW', 'minorDigits': 0, 'name': 'South Korean Won', 'base': true},
        {'code': 'USD', 'minorDigits': 2, 'name': 'US Dollar', 'base': false},
        {'code': 'VND', 'minorDigits': 0, 'name': 'Vietnamese Dong', 'base': false},
      ]);
      s.json('GET', '/api/v1/cst/fx-rates', [
        {'id': 'f1', 'currency': 'USD', 'rateDate': '2026-12-01', 'krwPerUnit': 1390.25, 'source': '합성 · 수동', 'superseded': false},
      ]);
      s.json('GET', '/api/v1/cst/projects/p1/currency-view', {
        'contractCurrency': 'USD', 'basis': 'REAL',
        'valuationRate': {'krwPerUnit': 1390.25, 'rateDate': '2026-12-01', 'staleDays': 2},
        'profitabilityKrw': {'contract': 100000000, 'bac': 80000000, 'ac': 17163568, 'margin': 82836432, 'marginPct': 82.84},
        'profitabilityOrig': {'contract': 71929.47, 'bac': 57543.61, 'ac': 12345.67, 'margin': 59583.80, 'marginPct': 82.84},
        'actualByCurrency': [
          {'currency': 'VND', 'origAmount': 1000000, 'amountKrw': 54712, 'rows': 1},
        ],
        'evm': {'acBasis': 'REAL', 'budgetRevNo': 0, 'level': 'GREEN', 'krw': {'bac': 80000000}, 'orig': {'bac': 57543.61}, 'indices': {'cpi': 1.2, 'spi': 0.9}},
        'warnings': [],
      });
      s.json('POST', '/api/v1/cst/fx-rates', {'currency': 'VND', 'rateDate': '2026-12-03', 'krwPerUnit': 0.054712});
    });
    expect(find.text('다통화 원가 · 환율'), findsWidgets);
    expect(find.text('합성 · 수동'), findsOneWidget);
    expect(find.text('71,929.47 USD'), findsOneWidget);
    expect(find.text('100,000,000 KRW'), findsOneWidget);
    expect(find.text('1,000,000 VND'), findsOneWidget);
    expect(find.text('57,543.61 USD'), findsWidgets);
    expect(find.byKey(const ValueKey('fx-register')), findsOneWidget);
    expect(find.byKey(const ValueKey('fx-foreign-cost')), findsOneWidget);
    expect(s.calls('GET', '/api/v1/cst/projects/p1/currency-view'), isNotEmpty);
  });

  testWidgets('다통화: PM 은 환율 입력 · 외화 원가 버튼이 없다', (t) async {
    await pump(t, '/cst/fx-rates', user('최책임'), (s) {});
    expect(find.byKey(const ValueKey('fx-register')), findsNothing);
    expect(find.byKey(const ValueKey('fx-foreign-cost')), findsNothing);
  });
}
