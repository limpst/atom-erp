import 'dart:convert';
import 'dart:typed_data';

import 'package:erp_flutter/api/erp_api.dart';
import 'package:erp_flutter/api/http_client.dart' show Json;
import 'package:erp_flutter/app/app.dart';
import 'package:erp_flutter/app/nav.dart';
import 'package:erp_flutter/app/router.dart';
import 'package:erp_flutter/app/storage.dart';
import 'package:erp_flutter/app/theme.dart';
import 'package:erp_flutter/auth/auth_state.dart';
import 'package:erp_flutter/features/cst/cst_billing_api.dart';
import 'package:erp_flutter/features/cst/cst_dunning_page.dart';
import 'package:erp_flutter/features/cst/cst_receivables_page.dart';
import 'package:erp_flutter/features/rpt/rpt_pages.dart';
import 'package:erp_flutter/l10n/l10n.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:provider/provider.dart';

import 'helpers.dart';

/// 묶음 T(2026-12-03) — CST 미수 현황 · 통장 대사 / 독촉 통지 화면(erp-web /cst/receivables · /cst/dunning 이식)
/// + 보고서 QAR 패널 "AI 검토 결과" 버튼. 합성 데이터만.
const _fin = Session(actorId: '00000000-0000-7000-8000-000000000010', name: '(합성) 재무', roles: ['FIN']);
const _exec = Session(actorId: '00000000-0000-7000-8000-000000000001', name: '(합성) 임원', roles: ['EXEC']);
const _auditor = Session(actorId: '00000000-0000-7000-8000-000000000012', name: '(합성) 감사', roles: ['AUDITOR']);
const _eng = Session(actorId: '00000000-0000-7000-8000-000000000004', name: '(합성) 기술자', roles: ['ENG']);
const _qa = Session(actorId: '00000000-0000-7000-8000-000000000005', name: '(합성) QA', roles: ['QA']);

const _asOf = '2026-11-30';
const _p = '/api/v1/cst';

final _ko = lookupAppLocalizations(const Locale('ko'));

Future<void> _mount(WidgetTester t, FakeServer s, Session who, Widget page, {Size size = const Size(1800, 3000), String lang = 'ko'}) async {
  t.view.physicalSize = size;
  t.view.devicePixelRatio = 1;
  addTearDown(t.view.reset);
  final store = MemoryStore();
  store.data[AuthState.devKey] = jsonEncode(who.toJson());
  final deps = AppDeps.create(store: store, client: s.api(), mode: AuthMode.dev);
  await deps.init();
  await t.pumpWidget(
    MultiProvider(
      providers: [
        Provider<ErpApi>.value(value: deps.api),
        ChangeNotifierProvider<AuthState>.value(value: deps.auth),
      ],
      child: MaterialApp(
        theme: buildTheme(Brightness.light),
        localizationsDelegates: appLocalizationsDelegates,
        supportedLocales: appSupportedLocales,
        locale: Locale(lang),
        home: Scaffold(body: page),
      ),
    ),
  );
  await t.pumpAndSettle();
}

Json _bodyOf(FakeServer s, String method, String path) => jsonDecode(s.calls(method, path).last.body) as Json;

/// 미수 화면 가짜 서버(합성 발주처 · 청구 · 입금)
FakeServer _rcvServer() {
  final s = FakeServer();
  s.json('GET', '$_p/receivables/aging', [
    {'bucket': 'A_0_30', 'invoiceCount': 2, 'openKrw': 300000000},
    {'bucket': 'D_91_180', 'invoiceCount': 1, 'openKrw': 150000000},
  ]);
  s.json('GET', '$_p/receivables/open-items', [
    {'invoiceId': 'inv-1', 'invoiceNo': 'INV-2026-0001', 'projectId': 'p1', 'clientId': 'c1', 'clientName': '(합성) 가나건설', 'issueDate': '2026-11-10',
      'supplyKrw': 100000000, 'totalKrw': 110000000, 'allocatedKrw': 0, 'openKrw': 110000000, 'ageDays': 20, 'bucket': 'A_0_30'},
    {'invoiceId': 'inv-2', 'invoiceNo': 'INV-2026-0002', 'projectId': 'p2', 'clientId': 'c2', 'clientName': '(합성) 다라개발', 'issueDate': '2026-07-01',
      'supplyKrw': 150000000, 'totalKrw': 165000000, 'allocatedKrw': 15000000, 'openKrw': 150000000, 'ageDays': 152, 'bucket': 'D_91_180'},
  ]);
  s.json('GET', '$_p/allocations/candidates', [
    {'invoiceId': 'inv-1', 'invoiceNo': 'INV-2026-0001', 'clientName': '(합성) 가나건설', 'issueDate': '2026-11-10', 'openKrw': 110000000, 'receiptId': 'rc-1',
      'valueDate': '2026-11-25', 'receiptKrw': 80000000, 'remainingKrw': 80000000, 'payerText': '가나건설(주)', 'amountScore': 30, 'nameScore': 30, 'dateScore': 15,
      'score': 75, 'autoCandidate': false},
  ]);
  s.json('POST', '$_p/allocations:propose', {'id': 'pr-1', 'matchScore': 75, 'status': 'PENDING'});
  s.json('GET', '$_p/inbox/allocation-proposals', [
    {'proposalId': 'pr-9', 'invoiceId': 'inv-2', 'invoiceNo': 'INV-2026-0002', 'projectId': 'p2', 'clientName': '(합성) 다라개발', 'receiptId': 'rc-9',
      'valueDate': '2026-11-20', 'receiptKrw': 50000000, 'amountKrw': 50000000, 'matchScore': 92, 'proposedBy': _fin.actorId, 'requestedAt': '2026-11-21T01:00:00Z'},
  ]);
  s.json('GET', '$_p/bank-lines', [
    {'id': 'bl-1', 'bankAccount': 'IBK-운영', 'valueDate': '2026-11-05', 'direction': 'OUT', 'amountKrw': 1200000, 'memoText': '(합성) 사무실 임대료', 'statementKey': 'k1',
      'receiptId': null, 'suggestedAcct': '임차료', 'ruleCode': 'R-RENT', 'confirmedAcct': null, 'confirmedBy': null},
    {'id': 'bl-2', 'bankAccount': 'IBK-운영', 'valueDate': '2026-11-06', 'direction': 'OUT', 'amountKrw': 50000, 'memoText': '(합성) 택배', 'statementKey': 'k2',
      'receiptId': null, 'suggestedAcct': null, 'ruleCode': null, 'confirmedAcct': '운반비', 'confirmedBy': _fin.actorId},
  ]);
  s.json('GET', '$_p/bank-lines/accounts', ['임차료', '운반비', '지급수수료']);
  return s;
}

FakeServer _dunServer() {
  final s = FakeServer();
  Json n(String id, String level, String status, String createdBy, {int age = 95}) => {
        'id': id, 'invoiceId': 'inv-$id', 'invoiceNo': 'INV-$id', 'projectId': 'p1', 'clientName': '(합성) 발주처 $id', 'level': level, 'asOf': _asOf,
        'ageDays': age, 'openKrw': 10000000, 'status': status, 'bodyText': '(합성) 독촉 본문 $id', 'createdBy': createdBy, 'createdAt': '2026-12-01T00:00:00Z',
        'approvedBy': null, 'sentAt': null,
      };
  s.json('GET', '$_p/dunning/notices', [
    n('d1', 'L2', 'DRAFT', _fin.actorId),
    n('d2', 'L0', 'DRAFT', _exec.actorId, age: 35),
    n('d3', 'L1', 'APPROVED', _fin.actorId, age: 70),
    n('d4', 'L2', 'SENT', _fin.actorId),
  ]);
  s.json('POST', '$_p/dunning:run', {'asOf': _asOf, 'created': 3, 'cancelled': 1, 'skippedOnHold': 2});
  return s;
}

void main() {
  group('순수 함수', () {
    test('aging 막대 · 합계 · 구간 이름 · 억 원', () {
      final bars = agingBars([
        {'bucket': 'A_0_30', 'invoiceCount': 2, 'openKrw': 300000000},
        {'bucket': 'D_91_180', 'invoiceCount': 1, 'openKrw': 150000000},
      ]);
      expect(bars.map((b) => b.bucket), agingBuckets, reason: '없는 구간도 0 으로 5줄');
      expect(bars.first.pct, 100);
      expect(bars[3].pct, 50);
      expect(bars[4].openKrw, 0);
      final (total, overdue, count) = agingTotals([
        {'bucket': 'A_0_30', 'invoiceCount': 2, 'openKrw': 300000000},
        {'bucket': 'E_181_PLUS', 'invoiceCount': 1, 'openKrw': 50000000},
      ]);
      expect((total, overdue, count), (350000000, 50000000, 3));
      expect(fmtEok(_ko, 450000000), '4.5억 원');
      expect(agingLabel(_ko, 'E_181_PLUS'), 'E 181일 이상');
      expect(isOverdueBucket('C_61_90'), isFalse);
    });

    test('기준일 기본값 · 그 달 1일 · 날짜 검사', () {
      expect(lastDayOfPrevMonth(DateTime(2026, 1, 15)), '2025-12-31');
      expect(lastDayOfPrevMonth(DateTime(2026, 3, 1)), '2026-02-28');
      expect(firstDayOfMonth('2026-11-30'), '2026-11-01');
      expect(isIsoDate('2026-11-30'), isTrue);
      expect(isIsoDate('2026-1-3'), isFalse);
    });

    test('독촉 상태별 건수 · 금액', () {
      final s = summarizeDunning([
        {'status': 'DRAFT', 'openKrw': 100},
        {'status': 'DRAFT', 'openKrw': 50},
        {'status': 'SENT', 'openKrw': 7},
      ]);
      expect(s['DRAFT'], (2, 150));
      expect(s['APPROVED'], (0, 0));
      expect(s['SENT'], (1, 7));
    });

    test('명세 미리보기: BOM · 따옴표 칸 · 10줄 제한 · XLSX · UTF-8 아님', () {
      final csv = '﻿거래일,적요,입금,출금\n2026-11-01,"(합성) 가나, 건설",1000,\n${List.generate(20, (i) => '2026-11-02,x$i,,5').join('\n')}';
      final p = previewStatement('statement.csv', Uint8List.fromList(utf8.encode(csv)));
      expect(p.kind, 'CSV');
      expect(p.utf8Ok, isTrue);
      expect(p.rows.length, 10);
      expect(p.rows[0], ['거래일', '적요', '입금', '출금']);
      expect(p.rows[1], ['2026-11-01', '(합성) 가나, 건설', '1000', '']);
      expect(splitCsvLine('a,"b ""c""",d'), ['a', 'b "c"', 'd']);
      expect(previewStatement('s.XLSX', Uint8List(4)).kind, 'XLSX');
      expect(previewStatement('s.csv', Uint8List.fromList([0xB0, 0xA1, 0x2C, 0xFF])).utf8Ok, isFalse, reason: 'EUC-KR 등은 서버가 판별');
      expect(fmtBytes(2048), '2.0 KB');
    });

    test('경로 · 메뉴: /cst/receivables · /cst/dunning 이 있고 역할은 erp-web nav.ts 와 같다', () {
      expect(resolveRoute('/cst/receivables').def, isNotNull);
      expect(resolveRoute('/cst/dunning?asOf=2026-10-31').def, isNotNull);
      final items = nav.expand((g) => g.items).where((i) => i.path == '/cst/receivables' || i.path == '/cst/dunning').toList();
      expect(items.length, 2);
      for (final i in items) {
        expect(i.roles, ['EXEC', 'ADMIN', 'FIN', 'AUDITOR']);
        expect(navItemLabel(_ko, i), i.label);
      }
    });
  });

  group('미수 현황 · 통장 대사 화면', () {
    testWidgets('FIN: aging · KPI · 청구서 미수 목록 · 짝 후보 제안(금액 = min(미수, 입금 잔액)) · 확정 대기는 안 보임', (t) async {
      final s = _rcvServer();
      await _mount(t, s, _fin, const CstReceivablesPage(initialAsOf: _asOf));
      expect(t.takeException(), isNull);
      expect(find.text('미수 현황 · 통장 대사 (CST)'), findsOneWidget);
      expect(find.byKey(const ValueKey('aging-table')), findsOneWidget);
      expect(find.text('A 0~30일'), findsWidgets);
      expect(find.text('E 181일 이상'), findsOneWidget);
      expect(find.descendant(of: find.byKey(const ValueKey('kpi-total')), matching: find.text('4.5억 원')), findsOneWidget);
      expect(find.descendant(of: find.byKey(const ValueKey('kpi-overdue')), matching: find.text('1.5억 원')), findsOneWidget);
      expect(find.text('INV-2026-0002'), findsOneWidget);
      expect(s.calls('GET', '$_p/receivables/aging').last.url.queryParameters['asOf'], _asOf);
      expect(find.byKey(const ValueKey('pending')), findsNothing, reason: '확정은 EXEC · ADMIN');
      expect(s.calls('GET', '$_p/inbox/allocation-proposals'), isEmpty);

      await t.tap(find.byKey(const ValueKey('propose-INV-2026-0001')));
      await t.pumpAndSettle();
      expect(_bodyOf(s, 'POST', '$_p/allocations:propose'), {'invoiceId': 'inv-1', 'receiptId': 'rc-1', 'amountKrw': 80000000});
      expect(find.textContaining('제안 등록 — 점수 75'), findsOneWidget);
    });

    testWidgets('기준일 바꾸기 → 같은 기준일로 다시 조회', (t) async {
      final s = _rcvServer();
      await _mount(t, s, _fin, const CstReceivablesPage(initialAsOf: _asOf));
      await t.enterText(find.byKey(const ValueKey('cst-asof')), '2026-10-31');
      await t.tap(find.byKey(const ValueKey('cst-asof-apply')));
      await t.pumpAndSettle();
      expect(s.calls('GET', '$_p/receivables/open-items').last.url.queryParameters['asOf'], '2026-10-31');
      expect(find.textContaining('기준일 2026-10-31 기준입니다'), findsOneWidget);
    });

    testWidgets('통장 명세: 고르기 → 미리보기(서버 전송 없음) → 계좌 별칭 없으면 확정 불가 → 확정 = multipart 1회', (t) async {
      final s = _rcvServer();
      s.json('POST', '$_p/receipts:upload', {
        'fileSha256': 'abc', 'kind': 'CSV', 'encoding': 'UTF-8', 'headerRow': 1, 'headers': ['거래일'], 'rowsTotal': 3, 'inflowLines': 1, 'outflowLines': 2,
        'registered': 1, 'replayed': 0, 'skipped': 0, 'balanceMismatchRows': [3], 'warnings': ['(합성) 경고'], 'linesStored': 3, 'autoClassified': 1,
        'suggested': 1, 'unclassified': 0,
      });
      const csv = '거래일,적요,입금,출금\n2026-11-01,(합성) 가나건설,80000000,\n2026-11-05,(합성) 임대료,,1200000\n';
      final file = ('statement_202611.csv', Uint8List.fromList(utf8.encode(csv)));
      await _mount(t, s, _fin, CstReceivablesPage(initialAsOf: _asOf, pickStatement: () async => file));

      await t.ensureVisible(find.byKey(const ValueKey('cst-up-pick')));
      await t.tap(find.byKey(const ValueKey('cst-up-pick')));
      await t.pumpAndSettle();
      expect(find.byKey(const ValueKey('cst-up-preview')), findsOneWidget);
      expect(find.text('(합성) 임대료'), findsWidgets);
      expect(find.textContaining('CSV 처음 3줄입니다'), findsOneWidget);
      expect(s.calls('POST', '$_p/receipts:upload'), isEmpty, reason: '미리보기는 기기에서만');
      expect(t.widget<FilledButton>(find.byKey(const ValueKey('cst-up-confirm'))).onPressed, isNull, reason: '계좌 별칭이 비면 확정 불가');

      await t.enterText(find.byKey(const ValueKey('cst-up-account')), 'IBK-운영');
      await t.pumpAndSettle();
      await t.tap(find.byKey(const ValueKey('cst-up-confirm')));
      await t.pumpAndSettle();
      final calls = s.calls('POST', '$_p/receipts:upload');
      expect(calls.length, 1);
      expect(calls.single.url.queryParameters['bankAccount'], 'IBK-운영');
      expect(calls.single.headers['Content-Type'], startsWith('multipart/form-data; boundary='));
      expect(calls.single.headers['Idempotency-Key'], isNotEmpty);
      final body = utf8.decode(calls.single.bodyBytes, allowMalformed: true);
      expect(body, contains('name="file"; filename="statement_202611.csv"'));
      expect(body, contains('(합성) 가나건설'));
      expect(find.byKey(const ValueKey('cst-up-preview')), findsNothing);
      expect(find.byKey(const ValueKey('cst-up-result')), findsOneWidget);
      expect(find.textContaining('잔액이 맞지 않는 줄 1개 (줄 번호 3)'), findsOneWidget);
      expect(find.text('(합성) 경고'), findsOneWidget);
    });

    testWidgets('통장 명세: 50 MB 초과 · 파일 고르기 미지원 기기는 안내만', (t) async {
      final s = _rcvServer();
      var big = true;
      await _mount(t, s, _fin, CstReceivablesPage(
        initialAsOf: _asOf,
        pickStatement: () async => big ? ('big.csv', Uint8List(statementMaxBytes + 1)) : null,
      ));
      await t.ensureVisible(find.byKey(const ValueKey('cst-up-pick')));
      await t.tap(find.byKey(const ValueKey('cst-up-pick')));
      await t.pumpAndSettle();
      expect(find.text('50 MB 를 넘는 파일은 올릴 수 없습니다'), findsOneWidget);
      expect(find.byKey(const ValueKey('cst-up-preview')), findsNothing);
      big = false;
      await t.tap(find.byKey(const ValueKey('cst-up-pick')));
      await t.pumpAndSettle();
      expect(find.textContaining('파일 고르기를 아직 지원하지 않습니다'), findsOneWidget);
    });

    testWidgets('출금 계정 확정: 제안 계정으로 확정 · 409(다른 사람이 먼저 확정) → 안내 + 다시 읽기 · 확정된 줄은 사유와 함께 바꾸기', (t) async {
      final s = _rcvServer();
      var conflict = true;
      s.on('POST', '$_p/bank-lines/bl-1:classify', (_) => conflict
          ? problem(409, 'CST-409-035', "이미 '임차료' 로 확정된 줄 — 바꾸려면 force 와 사유")
          : {'id': 'bl-1', 'confirmedAcct': '임차료'});
      s.json('POST', '$_p/bank-lines/bl-2:classify', {'id': 'bl-2', 'confirmedAcct': '지급수수료'});
      await _mount(t, s, _fin, const CstReceivablesPage(initialAsOf: _asOf));
      final before = s.calls('GET', '$_p/bank-lines').length;

      await t.ensureVisible(find.byKey(const ValueKey('bl-confirm-bl-1')));
      await t.tap(find.byKey(const ValueKey('bl-confirm-bl-1')));
      await t.pumpAndSettle();
      expect(_bodyOf(s, 'POST', '$_p/bank-lines/bl-1:classify'), {'acct': '임차료', 'force': false, 'reason': null});
      expect(find.byKey(const ValueKey('cst-409')), findsOneWidget);
      expect(find.textContaining('다른 사람이 먼저 처리했습니다'), findsOneWidget);
      expect(s.calls('GET', '$_p/bank-lines').length, greaterThan(before), reason: '409 뒤 목록 다시 읽기');

      conflict = false;
      await t.ensureVisible(find.byKey(const ValueKey('bl-change-bl-2')));
      await t.tap(find.byKey(const ValueKey('bl-change-bl-2')));
      await t.pumpAndSettle();
      await t.enterText(find.byKey(const ValueKey('f-reason')), '(합성) 계정 오분류 정정');
      await t.tap(find.byKey(const ValueKey('form-submit')));
      await t.pumpAndSettle();
      final b = _bodyOf(s, 'POST', '$_p/bank-lines/bl-2:classify');
      expect(b['force'], isTrue);
      expect(b['reason'], '(합성) 계정 오분류 정정');
      expect(b['acct'], '운반비');
    });

    testWidgets('EXEC: 확정 대기 제안 확정 → 409(이미 처리됨) → 다시 읽기, 반려는 사유 필수 · 짝 제안 · 업로드 · 계정 확정 버튼 없음', (t) async {
      final s = _rcvServer();
      s.on('POST', '$_p/allocation-proposals/pr-9:confirm', (_) => problem(409, 'CST-409-027', 'PENDING 제안만 확정할 수 있습니다'));
      s.json('POST', '$_p/allocation-proposals/pr-9:reject', {'id': 'pr-9', 'status': 'REJECTED'});
      await _mount(t, s, _exec, const CstReceivablesPage(initialAsOf: _asOf));
      expect(find.byKey(const ValueKey('pending')), findsOneWidget);
      expect(find.byKey(const ValueKey('cst-up-pick')), findsNothing);
      expect(find.byKey(const ValueKey('propose-INV-2026-0001')), findsNothing);
      expect(find.byKey(const ValueKey('bl-confirm-bl-1')), findsNothing);
      expect(s.calls('GET', '$_p/allocations/candidates'), isEmpty);
      final before = s.calls('GET', '$_p/inbox/allocation-proposals').length;

      await t.tap(find.byKey(const ValueKey('confirm-INV-2026-0002')));
      await t.pumpAndSettle();
      expect(find.byKey(const ValueKey('cst-409')), findsOneWidget);
      expect(s.calls('GET', '$_p/inbox/allocation-proposals').length, before + 1);

      await t.tap(find.byKey(const ValueKey('reject-INV-2026-0002')));
      await t.pumpAndSettle();
      await t.tap(find.byKey(const ValueKey('form-submit')));
      await t.pumpAndSettle();
      expect(s.calls('POST', '$_p/allocation-proposals/pr-9:reject'), isEmpty, reason: '사유 없으면 보내지 않음');
      await t.enterText(find.byKey(const ValueKey('f-reason')), '(합성) 금액 불일치');
      await t.tap(find.byKey(const ValueKey('form-submit')));
      await t.pumpAndSettle();
      expect(_bodyOf(s, 'POST', '$_p/allocation-proposals/pr-9:reject'), {'reason': '(합성) 금액 불일치'});
    });

    testWidgets('role gate: ENG 는 안내만(서버 호출 없음), AUDITOR 는 읽기만', (t) async {
      final s = _rcvServer();
      await _mount(t, s, _eng, const CstReceivablesPage(initialAsOf: _asOf));
      expect(find.byKey(const ValueKey('role-gate-denied')), findsOneWidget);
      expect(find.textContaining('미수 현황'), findsOneWidget);
      expect(s.requests.where((r) => r.url.path.startsWith('$_p/')), isEmpty);

      final s2 = _rcvServer();
      await _mount(t, s2, _auditor, const CstReceivablesPage(initialAsOf: _asOf));
      expect(find.byKey(const ValueKey('role-gate-denied')), findsNothing);
      expect(find.byKey(const ValueKey('open-items')), findsOneWidget);
      expect(find.byKey(const ValueKey('bank-lines')), findsOneWidget);
      expect(find.byKey(const ValueKey('pending')), findsNothing);
      expect(find.byKey(const ValueKey('cst-up-pick')), findsNothing);
      expect(find.byKey(const ValueKey('bl-confirm-bl-1')), findsNothing);
      expect(s2.calls('GET', '$_p/bank-lines/accounts'), isEmpty);
    });
  });

  group('독촉 통지 화면', () {
    testWidgets('EXEC: 3단계 칩 · KPI · 남의 초안은 결재, 본인 초안은 "본인 초안" · 결재 409 → 다시 읽기', (t) async {
      final s = _dunServer();
      s.on('POST', '$_p/dunning/notices/d1:approve', (_) => problem(409, 'CST-409-032', 'DRAFT 만 결재할 수 있습니다: APPROVED'));
      await _mount(t, s, _exec, const CstDunningPage(initialAsOf: _asOf));
      expect(t.takeException(), isNull);
      expect(find.text('독촉 통지 (CST · 4-eyes)'), findsOneWidget);
      expect(find.byKey(const ValueKey('dunning-kpis')), findsOneWidget);
      expect(find.text('2건 · 20,000,000원'), findsOneWidget, reason: '초안 2건');
      expect(find.byKey(const ValueKey('approve-d1')), findsOneWidget);
      expect(find.byKey(const ValueKey('approve-d2')), findsNothing, reason: '4-eyes: 본인 초안');
      expect(find.byKey(const ValueKey('own-d2')), findsOneWidget);
      expect(find.byKey(const ValueKey('dunning-run')), findsNothing, reason: '초안 만들기는 FIN');
      expect(find.byKey(const ValueKey('sent-d3')), findsNothing);

      await t.tap(find.byKey(const ValueKey('level-L2')));
      await t.pumpAndSettle();
      expect(find.text('INV-d1'), findsOneWidget);
      expect(find.text('INV-d2'), findsNothing);
      expect(find.text('INV-d4'), findsOneWidget);

      final before = s.calls('GET', '$_p/dunning/notices').length;
      await t.tap(find.byKey(const ValueKey('approve-d1')));
      await t.pumpAndSettle();
      expect(find.byKey(const ValueKey('cst-409')), findsOneWidget);
      expect(s.calls('GET', '$_p/dunning/notices').length, before + 1);

      await t.tap(find.byKey(const ValueKey('body-d1')));
      await t.pumpAndSettle();
      expect(find.text('(합성) 독촉 본문 d1'), findsOneWidget);
    });

    testWidgets('FIN: 초안 만들기(기준일) · 보냄 기록 · 보류(사유) · 결재 버튼 없음 · 상태 거르기는 서버 조회', (t) async {
      final s = _dunServer();
      s.json('POST', '$_p/dunning/notices/d3:sent', {'id': 'd3', 'status': 'SENT'});
      s.json('POST', '$_p/dunning/invoices/inv-d1:hold', {'invoiceId': 'inv-d1', 'status': 'ON_HOLD'});
      await _mount(t, s, _fin, const CstDunningPage(initialAsOf: _asOf));
      expect(find.byKey(const ValueKey('approve-d1')), findsNothing);

      await t.tap(find.byKey(const ValueKey('dunning-run')));
      await t.pumpAndSettle();
      expect(_bodyOf(s, 'POST', '$_p/dunning:run'), {'asOf': _asOf});
      expect(find.textContaining('초안 3건 생성 · 취소 1건 · 보류로 건너뜀 2건'), findsOneWidget);

      await t.tap(find.byKey(const ValueKey('sent-d3')));
      await t.pumpAndSettle();
      expect(_bodyOf(s, 'POST', '$_p/dunning/notices/d3:sent'), {'channel': 'EMAIL'});

      await t.tap(find.byKey(const ValueKey('hold-d1')));
      await t.pumpAndSettle();
      await t.enterText(find.byKey(const ValueKey('f-reason')), '(합성) 하자 협의 중');
      await t.tap(find.byKey(const ValueKey('form-submit')));
      await t.pumpAndSettle();
      expect(_bodyOf(s, 'POST', '$_p/dunning/invoices/inv-d1:hold'), {'reason': '(합성) 하자 협의 중'});
      expect(find.byKey(const ValueKey('hold-d4')), findsNothing, reason: 'SENT 는 보류 대상 아님');

      await t.tap(find.byKey(const ValueKey('dunning-status')));
      await t.pumpAndSettle();
      await t.tap(find.text('결재됨').last);
      await t.pumpAndSettle();
      expect(s.calls('GET', '$_p/dunning/notices').last.url.queryParameters['status'], 'APPROVED');
    });

    testWidgets('role gate: ENG 는 안내만', (t) async {
      final s = _dunServer();
      await _mount(t, s, _eng, const CstDunningPage());
      expect(find.byKey(const ValueKey('role-gate-denied')), findsOneWidget);
      expect(s.calls('GET', '$_p/dunning/notices'), isEmpty);
    });
  });

  group('좁은 화면 · 다른 언어', () {
    for (final lang in ['en', 'vi']) {
      testWidgets('$lang 360px: 미수 · 독촉 화면이 넘침 없이 그려진다', (t) async {
        final tr = lookupAppLocalizations(Locale(lang));
        await _mount(t, _rcvServer(), _fin, const CstReceivablesPage(initialAsOf: _asOf), size: const Size(360, 5000), lang: lang);
        expect(t.takeException(), isNull);
        expect(find.text(tr.cstRcvTitle), findsOneWidget);
        expect(find.text(tr.cstUpTitle), findsOneWidget);
        await _mount(t, _dunServer(), _exec, const CstDunningPage(initialAsOf: _asOf), size: const Size(360, 3000), lang: lang);
        expect(t.takeException(), isNull);
        expect(find.text(tr.cstDunTitle), findsOneWidget);
      });
    }
  });

  group('보고서 QAR 패널 → AI 검토 결과', () {
    FakeServer qarServer({bool withReview = true}) {
      final s = FakeServer();
      s.json('GET', '/api/v1/qar/reviews', withReview
          ? [
              {'id': 'rv-1', 'status': 'QA_REVIEWING', 'currentRound': 1, 'version': 3, 'round': {'id': 'rd-7', 'aiStatus': 'DONE', 'assignments': []}},
            ]
          : []);
      s.json('GET', '/api/v1/qar/rounds/rd-7/checklist', {'template': 'T1', 'items': [], 'missingSelf': [], 'missingQa': []});
      return s;
    }

    Widget panel() => QarPanel(reportId: 'r-1', revisionId: 'rev-1', revStatus: 'IN_REVIEW', onChanged: () {});

    for (final who in [_qa, _eng]) {
      testWidgets('${who.roles.first}: 라운드가 있으면 버튼이 보인다', (t) async {
        await _mount(t, qarServer(), who, SingleChildScrollView(child: panel()));
        expect(find.byKey(const ValueKey('qar-ai-review')), findsOneWidget);
        expect(find.text('AI 검토 결과'), findsOneWidget);
      });
    }

    testWidgets('버튼 → /qar/rounds/:roundId/ai-review 로 이동', (t) async {
      final s = qarServer();
      final pushed = <String>[];
      t.view.physicalSize = const Size(1400, 1600);
      t.view.devicePixelRatio = 1;
      addTearDown(t.view.reset);
      final store = MemoryStore()..data[AuthState.devKey] = jsonEncode(_qa.toJson());
      final deps = AppDeps.create(store: store, client: s.api(), mode: AuthMode.dev);
      await deps.init();
      await t.pumpWidget(MultiProvider(
        providers: [Provider<ErpApi>.value(value: deps.api), ChangeNotifierProvider<AuthState>.value(value: deps.auth)],
        child: MaterialApp(
          home: Scaffold(body: SingleChildScrollView(child: panel())),
          onGenerateRoute: (rs) {
            pushed.add(rs.name ?? '');
            return MaterialPageRoute(builder: (_) => const Text('ai-review'));
          },
        ),
      ));
      await t.pumpAndSettle();
      await t.tap(find.byKey(const ValueKey('qar-ai-review')));
      await t.pumpAndSettle();
      expect(pushed, ['/qar/rounds/rd-7/ai-review']);
    });

    testWidgets('EXEC(역할 밖)면 버튼 없음', (t) async {
      await _mount(t, qarServer(), _exec, SingleChildScrollView(child: panel()));
      expect(find.byKey(const ValueKey('qar-ai-review')), findsNothing);
    });

    testWidgets('검토(라운드)가 없으면 버튼 없음', (t) async {
      await _mount(t, qarServer(withReview: false), _qa, SingleChildScrollView(child: panel()));
      expect(find.text('QAR 검토 시작'), findsNothing, reason: 'QA 는 검토 시작 역할이 아님');
      expect(find.byKey(const ValueKey('qar-ai-review')), findsNothing);
    });
  });
}
