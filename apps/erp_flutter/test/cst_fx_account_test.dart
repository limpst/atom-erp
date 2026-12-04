import 'dart:convert';

import 'package:erp_flutter/api/http_client.dart';
import 'package:erp_flutter/app/app.dart';
import 'package:erp_flutter/app/storage.dart';
import 'package:erp_flutter/auth/auth_state.dart';
import 'package:erp_flutter/auth/dev_users.dart';
import 'package:erp_flutter/features/cst/cst_fx_account_api.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:material_ui/material_ui.dart';

import 'helpers.dart';

/// 묶음 V(2026-12-04): 월 마감 환율 관문(409 CST-409-041) 대화상자 · 환산손익 → 더존 계정 매핑 화면 — 합성 데이터만
DevUser _user(String name) => devUsers.firstWhere((u) => u.name == name);

const _gate = {
  'type': 'about:blank', 'title': 'Conflict', 'status': 409, 'code': 'CST-409-041',
  'detail': '203403 말일(2034-03-31) 유효 환율이 없는 외화 통화가 있어 마감할 수 없습니다',
  'periodYm': '203403', 'valuationDate': '2034-03-31', 'maxAgeDays': 7,
  'missingRates': [
    {
      'currency': 'CHF', 'valuationDate': '2034-03-31', 'latestRateDate': '2034-01-05', 'staleDays': 85, 'reason': 'STALE_RATE',
      'projects': [
        {'projectId': 'p1', 'projectNo': 'PRJ-2034-0001'},
        {'projectId': 'p2', 'projectNo': 'PRJ-2034-0002'},
      ],
    },
    {'currency': 'GBP', 'latestRateDate': null, 'staleDays': null, 'reason': 'NO_RATE', 'projects': [{'projectId': 'p3', 'projectNo': 'PRJ-2034-0003'}]},
  ],
};

http.Response _resp(Object data, int status) =>
    http.Response.bytes(utf8.encode(jsonEncode(data)), status, headers: {'content-type': 'application/problem+json; charset=utf-8'});

Future<FakeServer> _pump(WidgetTester t, DevUser u, String route, void Function(FakeServer s) setup) async {
  t.view.physicalSize = const Size(1400, 2400);
  t.view.devicePixelRatio = 1;
  addTearDown(t.view.reset);
  final s = FakeServer();
  s.json('GET', '/api/v1/core/projects', const []);
  setup(s);
  final st = MemoryStore()..data[AuthState.devKey] = jsonEncode(Session.fromDev(u).toJson());
  final deps = AppDeps.create(store: st, client: s.api(), mode: AuthMode.dev);
  await deps.init();
  await t.pumpWidget(ErpApp(deps: deps, initialRoute: route));
  await t.pumpAndSettle();
  return s;
}

const _pending = {
  'id': 'm1', 'companyCode': 'ATOM', 'effectiveFrom': '2035-01-01', 'gainLoss': 'GAIN', 'fxKind': 'UNREALIZED',
  'accountCode': 'T9901', 'accountName': '(합성) 외화환산이익', 'status': 'PENDING', 'verified': false, 'source': '합성',
};

void main() {
  group('월 마감 환율 관문', () {
    test('409 problem → 빠진 통화 · 프로젝트 줄, 다른 오류는 빈 목록', () {
      final e = ProblemError(Map<String, dynamic>.from(_gate));
      final rows = missingFxRates(e);
      expect(rows.map((r) => r['currency']), ['CHF', 'GBP']);
      expect(missingFxRateLine(rows[0]), 'CHF — 마지막 환율 2034-01-05(85일 전) · 프로젝트 PRJ-2034-0001, PRJ-2034-0002');
      expect(missingFxRateLine(rows[1]), 'GBP — 입력한 환율 없음 · 프로젝트 PRJ-2034-0003');
      expect(missingFxRates(ProblemError({'status': 409, 'code': 'CST-409-004'})), isEmpty);
      expect(missingFxRates(Exception('x')), isEmpty);
    });

    testWidgets('ADMIN: 회계 마감 → 409 대화상자(빠진 환율 목록) → "환율 입력" 으로 /cst/fx-rates 이동', (t) async {
      final s = await _pump(t, _user('서경영'), '/cst/periods', (s) {
        s.json('GET', '/api/v1/cst/periods', const []);
        s.on('POST', '/api/v1/cst/periods/203403:close', (_) => _resp(_gate, 409));
        s.json('GET', '/api/v1/cst/currencies', const []);
        s.json('GET', '/api/v1/cst/fx-rates', const []);
        s.json('GET', '/api/v1/cst/fx-revaluations', const []);
      });
      await t.tap(find.text('회계 마감'));
      await t.pumpAndSettle();
      await t.enterText(find.byKey(const ValueKey('f-ym')), '2034-03');
      await t.tap(find.text('마감'));
      await t.pumpAndSettle();
      expect(s.calls('POST', '/api/v1/cst/periods/203403:close'), hasLength(1));
      expect(find.byKey(const ValueKey('fx-close-gate')), findsOneWidget);
      expect(find.textContaining('CHF — 마지막 환율 2034-01-05(85일 전)'), findsOneWidget);
      expect(find.textContaining('GBP — 입력한 환율 없음'), findsOneWidget);
      await t.tap(find.byKey(const ValueKey('fx-close-gate-go')));
      await t.pumpAndSettle();
      expect(find.byKey(const ValueKey('fx-close-gate')), findsNothing);
      expect(find.text('다통화 원가 · 환율'), findsWidgets);
    });

    testWidgets('다른 마감 오류(409 CST-409-004)는 대화상자 없이 알림만', (t) async {
      await _pump(t, _user('서경영'), '/cst/periods', (s) {
        s.json('GET', '/api/v1/cst/periods', const []);
        s.on('POST', '/api/v1/cst/periods/203403:close', (_) => problem(409, 'CST-409-004', '이미 마감되었습니다'));
      });
      await t.tap(find.text('회계 마감'));
      await t.pumpAndSettle();
      await t.enterText(find.byKey(const ValueKey('f-ym')), '2034-03');
      await t.tap(find.text('마감'));
      await t.pumpAndSettle();
      expect(find.byKey(const ValueKey('fx-close-gate')), findsNothing);
    });
  });

  group('환산손익 계정 매핑', () {
    test('계정 역할 이름 — 새 칸 accountRole · 옛 칸 gainLoss · 상대 계정', () {
      expect(fxAccountRoleText({'accountRole': 'COUNTER_ASSET'}), '상대 계정(외화 계약자산 · 채권)');
      expect(fxAccountRoleText({'gainLoss': 'LOSS'}), '외화환산손실');
      expect(fxAccountRoleText({'accountRole': 'GAIN', 'gainLoss': 'GAIN'}), '외화환산이익');
      expect(fxAccountRoleText({'accountRole': 'X'}), 'X');
      expect(fxAccountRoleLabel.keys, ['GAIN', 'LOSS', 'COUNTER_ASSET']);
    });

    testWidgets('재무: 상대 계정 등록 → accountRole=COUNTER_ASSET, 적용 매핑 상대 계정 칸 · 표 계정 역할 칸', (t) async {
      const counter = {
        'id': 'm3', 'companyCode': 'ATOM', 'effectiveFrom': '2035-01-01', 'accountRole': 'COUNTER_ASSET', 'gainLoss': null,
        'fxKind': 'UNREALIZED', 'accountCode': 'T9903', 'accountName': '(합성) 외화 계약자산', 'status': 'APPROVED', 'verified': true,
      };
      final s = await _pump(t, _user('윤재무'), '/cst/fx-account-mappings', (s) {
        s.json('GET', '/api/v1/cst/fx-account-mappings/effective', {
          'companyCode': 'ATOM', 'gain': null, 'loss': null,
          'counterAsset': {'accountCode': 'T9903', 'accountName': '(합성) 외화 계약자산', 'effectiveFrom': '2035-01-01'},
        });
        s.json('GET', '/api/v1/cst/fx-account-mappings', [counter]);
        s.json('POST', '/api/v1/cst/fx-account-mappings', {...counter, 'status': 'PENDING', 'verified': false});
      });
      expect(find.textContaining('T9903 (합성) 외화 계약자산 (시행 2035-01-01)'), findsOneWidget);
      expect(find.textContaining('없음 — 전표를 만들 수 없습니다'), findsNWidgets(2));
      expect(find.text('계정 역할'), findsWidgets);
      expect(find.text('상대 계정(외화 계약자산 · 채권)'), findsWidgets);
      await t.tap(find.byKey(const ValueKey('fx-account-register')));
      await t.pumpAndSettle();
      await t.tap(find.byKey(const ValueKey('f-accountRole')));
      await t.pumpAndSettle();
      await t.tap(find.text('상대 계정(외화 계약자산 · 채권)').last);
      await t.pumpAndSettle();
      await t.enterText(find.byKey(const ValueKey('f-accountCode')), 'T9903');
      await t.enterText(find.byKey(const ValueKey('f-accountName')), '(합성) 외화 계약자산');
      await t.tap(find.text('등록'));
      await t.pumpAndSettle();
      final body = jsonDecode(s.calls('POST', '/api/v1/cst/fx-account-mappings').single.body) as Map<String, dynamic>;
      expect(body['accountRole'], 'COUNTER_ASSET');
      expect(body['accountCode'], 'T9903');
    });

    test('API 경로 · 본문', () async {
      final s = FakeServer();
      s.json('GET', '/api/v1/cst/fx-account-mappings', const []);
      s.json('POST', '/api/v1/cst/fx-account-mappings', _pending);
      s.json('POST', '/api/v1/cst/fx-account-mappings/m1:approve', _pending);
      s.json('POST', '/api/v1/cst/fx-account-mappings/m1:reject', _pending);
      s.json('POST', '/api/v1/cst/fx-revaluations/r1:voucher', {'status': 'SYNCED'});
      final api = CstFxAccountApi(s.api());
      await api.mappings(status: 'PENDING');
      expect(s.calls('GET', '/api/v1/cst/fx-account-mappings').single.url.queryParameters['status'], 'PENDING');
      await api.register({'gainLoss': 'GAIN', 'accountCode': 'T9901'});
      expect(jsonDecode(s.calls('POST', '/api/v1/cst/fx-account-mappings').single.body), {'gainLoss': 'GAIN', 'accountCode': 'T9901'});
      await api.approve('m1');
      await api.reject('m1', '합성 사유');
      expect(jsonDecode(s.calls('POST', '/api/v1/cst/fx-account-mappings/m1:reject').single.body), {'reason': '합성 사유'});
      await api.voucher('r1');
      expect(s.calls('POST', '/api/v1/cst/fx-revaluations/r1:voucher'), hasLength(1));
    });

    testWidgets('재무: 적용 매핑 없음 표시 · 등록 → POST(빈 칸 빼고), 승인 버튼 없음', (t) async {
      final s = await _pump(t, _user('윤재무'), '/cst/fx-account-mappings', (s) {
        s.json('GET', '/api/v1/cst/fx-account-mappings/effective', {'companyCode': 'ATOM', 'gain': null, 'loss': null});
        s.json('GET', '/api/v1/cst/fx-account-mappings', [_pending]);
        s.json('POST', '/api/v1/cst/fx-account-mappings', _pending);
      });
      expect(find.byKey(const ValueKey('fx-account-mappings')), findsOneWidget);
      // 이익 · 손실 · 상대 계정(묶음 AA) 세 칸 — 옛 서버 응답(counterAsset 칸 없음)도 "없음"
      expect(find.textContaining('없음 — 전표를 만들 수 없습니다'), findsNWidgets(3));
      expect(find.byKey(const ValueKey('fx-account-approve-m1')), findsNothing);
      await t.tap(find.byKey(const ValueKey('fx-account-register')));
      await t.pumpAndSettle();
      await t.enterText(find.byKey(const ValueKey('f-accountCode')), 'T9901');
      await t.enterText(find.byKey(const ValueKey('f-accountName')), '(합성) 외화환산이익');
      await t.tap(find.text('등록'));
      await t.pumpAndSettle();
      final body = jsonDecode(s.calls('POST', '/api/v1/cst/fx-account-mappings').single.body) as Map<String, dynamic>;
      expect(body['accountRole'], 'GAIN');
      expect(body.containsKey('gainLoss'), isFalse, reason: '묶음 AA 부터 accountRole 로 보낸다');
      expect(body['accountCode'], 'T9901');
      expect(body.containsKey('companyCode'), isFalse, reason: '비우면 서버 기본 회사 코드');
      expect(find.textContaining('승인 대기'), findsWidgets);
    });

    testWidgets('EXEC: 승인 대기 행 → 승인 확인 → POST :approve, 등록 버튼 없음', (t) async {
      final s = await _pump(t, _user('김임원'), '/cst/fx-account-mappings', (s) {
        s.json('GET', '/api/v1/cst/fx-account-mappings/effective', {
          'companyCode': 'ATOM',
          'gain': {'accountCode': 'T9901', 'accountName': '(합성) 외화환산이익', 'effectiveFrom': '2035-01-01'},
          'loss': null,
        });
        s.json('GET', '/api/v1/cst/fx-account-mappings', [_pending]);
        s.json('POST', '/api/v1/cst/fx-account-mappings/m1:approve', {..._pending, 'status': 'APPROVED', 'verified': true});
      });
      expect(find.byKey(const ValueKey('fx-account-register')), findsNothing);
      expect(find.textContaining('T9901 (합성) 외화환산이익 (시행 2035-01-01)'), findsOneWidget);
      await t.ensureVisible(find.byKey(const ValueKey('fx-account-approve-m1')));
      await t.tap(find.byKey(const ValueKey('fx-account-approve-m1')));
      await t.pumpAndSettle();
      await t.tap(find.widgetWithText(FilledButton, '승인'));
      await t.pumpAndSettle();
      expect(s.calls('POST', '/api/v1/cst/fx-account-mappings/m1:approve'), hasLength(1));
    });
  });
}
