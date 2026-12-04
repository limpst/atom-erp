import 'dart:convert';

import 'package:erp_flutter/api/http_client.dart';
import 'package:erp_flutter/app/app.dart';
import 'package:erp_flutter/app/storage.dart';
import 'package:erp_flutter/auth/auth_state.dart';
import 'package:erp_flutter/auth/dev_users.dart';
import 'package:erp_flutter/features/fcd/fcd_pages.dart';
import 'package:erp_flutter/features/ptl/portal_pages.dart';
import 'package:erp_flutter/features/sal/sal_pipeline_page.dart';
import 'package:erp_flutter/l10n/l10n.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:material_ui/material_ui.dart';

import 'helpers.dart';

/// 묶음 AI(2026-12-04): erp-web 삭제 조건 — FCD · 고객 포털 · SAL 화면의 역할 · 4-eyes · SoD · 필터 · KPI 를 erp-web 과 맞춤. 합성 데이터만.
final _ko = lookupAppLocalizations(const Locale('ko'));

DevUser _u(int n) => devUsers.firstWhere((u) => u.id == devUserId(n));

Future<FakeServer> _pump(WidgetTester t, String route, DevUser u, void Function(FakeServer s) setup, {String? clientOrgId, Size size = const Size(1600, 1400)}) async {
  t.view.physicalSize = size;
  t.view.devicePixelRatio = 1;
  addTearDown(t.view.reset);
  final s = FakeServer();
  setup(s);
  final st = MemoryStore()..data[AuthState.devKey] = jsonEncode(Session.fromDev(u, clientOrgId: clientOrgId).toJson());
  final deps = AppDeps.create(store: st, client: s.api(), mode: AuthMode.dev);
  await deps.init();
  await t.pumpWidget(ErpApp(key: UniqueKey(), deps: deps, initialRoute: route)); // 다시 띄울 때 앞 세션 상태를 쓰지 않게
  await t.pumpAndSettle();
  return s;
}

Map<String, dynamic> _body(http.Request r) => (jsonDecode(r.body) as Map).cast<String, dynamic>();

void main() {
  // ------------------------------------------------------------------ FCD
  group('FCD', () {
    test('중복 후보 본인 카드 판정 · 검토 큐 재정의 확인', () {
      final txns = {
        't1': {'id': 't1', 'employee_id': 'me'},
        't2': {'id': 't2', 'employee_id': 'other'},
      };
      expect(dedupIsOwn({'txn_id': 't2', 'new_txn_id': 't1'}, txns, 'me'), isTrue);
      expect(dedupIsOwn({'txn_id': 't2', 'new_txn_id': 'tx'}, txns, 'me'), isFalse);
      expect(dedupIsOwn({'txn_id': 't1', 'new_txn_id': 't2'}, txns, ''), isFalse, reason: '로그인 전은 서버가 판정');
      expect(queueOverrideProblem(_ko, null, null, null), isNull);
      expect(queueOverrideProblem(_ko, 4, null, 'r'), _ko.fcdAiOverrideRange);
      expect(queueOverrideProblem(_ko, null, 61, 'r'), _ko.fcdAiOverrideRange);
      expect(queueOverrideProblem(_ko, 20, 30, ' '), _ko.fcdAiOverrideReasonRequired);
      expect(queueOverrideProblem(_ko, 20, 30, '(합성) 시범'), isNull);
    });

    testWidgets('중복 확인 큐: FIN 이 아니면 안내만, FIN 이면 본인 카드 거래 결정 버튼 비활성 · 대기 건수', (t) async {
      void setup(FakeServer s) => s
        ..json('GET', '/api/v1/fcd/dedup-candidates', [
          {'id': 'd1', 'txn_id': 't1', 'new_txn_id': 't2', 'score': 0.81, 'features': '{}', 'decision': null},
          {'id': 'd2', 'txn_id': 't3', 'new_txn_id': 't4', 'score': 0.78, 'features': '{}', 'decision': null},
        ])
        ..json('GET', '/api/v1/fcd/transactions', [
          {'id': 't1', 'employee_id': devUserId(8)},
          {'id': 't3', 'employee_id': devUserId(5)},
        ]);
      final s1 = await _pump(t, '/fcd/imports', _u(9), setup); // ADMIN
      await t.tap(find.text(_ko.fcdTabDedup).first);
      await t.pumpAndSettle();
      expect(find.byKey(const ValueKey('fcd-dedup-fin-only')), findsOneWidget);
      expect(s1.calls('GET', '/api/v1/fcd/dedup-candidates'), isEmpty);

      await _pump(t, '/fcd/imports', _u(8), setup); // FIN
      await t.tap(find.text(_ko.fcdTabDedup).first);
      await t.pumpAndSettle();
      expect(find.text(_ko.fcdAiDedupPending('2')), findsOneWidget);
      expect(find.byKey(const ValueKey('dedup-sod-d1')), findsOneWidget);
      expect(find.byKey(const ValueKey('dedup-sod-d2')), findsNothing);
      expect(t.widget<TextButton>(find.byKey(const ValueKey('dedup-merge-d1'))).onPressed, isNull);
      expect(t.widget<TextButton>(find.byKey(const ValueKey('dedup-merge-d2'))).onPressed, isNotNull);
    });

    testWidgets('케이스 판정: 본인 케이스는 판정 버튼 비활성 · 보완(FIN · AUDITOR) · 상향(AUDITOR · EXEC)', (t) async {
      void setup(FakeServer s) => s
        ..json('GET', '/api/v1/fcd/cases', [
          {'id': 'c1', 'case_no': 'FC-2041-0001', 'status': 'SUBMITTED', 'grade': 'HIGH', 'score': 80, 'subject_employee_id': devUserId(7)},
        ])
        ..json('GET', '/api/v1/fcd/cases/c1', {
          'id': 'c1', 'case_no': 'FC-2041-0001', 'status': 'SUBMITTED', 'grade': 'HIGH', 'subject_employee_id': devUserId(7), 'txnIds': [], 'history': [],
        });
      await _pump(t, '/fcd/cases', _u(7), setup); // AUDITOR = 대상자 본인
      await t.tap(find.text('FC-2041-0001'));
      await t.pumpAndSettle();
      expect(find.byKey(const ValueKey('fcd-self-case')), findsOneWidget);
      expect(t.widget<FilledButton>(find.byKey(const ValueKey('fcd-verdict'))).onPressed, isNull);
      expect(find.byKey(const ValueKey('fcd-supplement')), findsOneWidget);
      expect(find.byKey(const ValueKey('fcd-escalate')), findsOneWidget);

      await _pump(t, '/fcd/cases', _u(1), setup); // EXEC — 판정 · 상향 가능, 보완 불가
      await t.tap(find.text('FC-2041-0001'));
      await t.pumpAndSettle();
      expect(t.widget<FilledButton>(find.byKey(const ValueKey('fcd-verdict'))).onPressed, isNotNull);
      expect(find.byKey(const ValueKey('fcd-escalate')), findsOneWidget);
      expect(find.byKey(const ValueKey('fcd-supplement')), findsNothing);
    });

    testWidgets('검토 큐 화면: 업로드 · 확정은 FIN · ADMIN, VALIDATED 면 바로 :commit, 아니면 확정 안 함', (t) async {
      var status = 'VALIDATED';
      final s = await _pump(t, '/fcd/cases', _u(8), (s) => s
        ..on('POST', '/api/v1/fcd/imports', (_) => {'id': 'b1', 'status': status, 'warnings': ['(합성) 경고']})
        ..json('POST', '/api/v1/fcd/imports/b1:commit', {'id': 'b1', 'status': 'COMMITTED', 'profile_code': 'SYN-CARD', 'rows_total': 3}));
      expect(find.byKey(const ValueKey('fcd-upload-commit')), findsOneWidget);
      final ctx = t.element(find.byType(FcdCasesPage));
      final f = uploadAndCommit(ctx, 'statement.csv', utf8.encode('a,b\n1,2'), () {});
      await t.pumpAndSettle();
      await f;
      expect(s.calls('POST', '/api/v1/fcd/imports/b1:commit'), hasLength(1));
      expect(find.text(_ko.fcdAiUploadCommitted('SYN-CARD', '3')), findsOneWidget);

      status = 'FAILED';
      ScaffoldMessenger.of(ctx).removeCurrentSnackBar(); // SnackBar 는 줄을 서므로 앞 알림을 치운다
      await t.pumpAndSettle();
      final g = uploadAndCommit(ctx, 'statement.csv', utf8.encode('x'), () {});
      await t.pumpAndSettle();
      await g;
      expect(s.calls('POST', '/api/v1/fcd/imports/b1:commit'), hasLength(1), reason: 'VALIDATED 가 아니면 확정하지 않는다');
      expect(find.textContaining(_ko.fcdAiUploadNotValidated('FAILED', '(합성) 경고')), findsOneWidget);

      await _pump(t, '/fcd/cases', _u(7), (_) {}); // AUDITOR — 업로드 없음, 검토 큐 있음
      expect(find.byKey(const ValueKey('fcd-upload-commit')), findsNothing);
      expect(find.byKey(const ValueKey('fcd-run-queue')), findsOneWidget);
    });

    testWidgets('룰셋: YAML 파일 열기 버튼(FIN · AUDITOR) — 파일 고르기가 없는 기기는 안내', (t) async {
      await _pump(t, '/fcd/rulesets', _u(8), (_) {});
      await t.tap(find.byKey(const ValueKey('rs-yaml-file')));
      await t.pumpAndSettle();
      expect(find.text(_ko.fcdNoFilePicked), findsOneWidget);
      await _pump(t, '/fcd/rulesets', _u(4), (_) {}); // PM
      expect(find.byKey(const ValueKey('rs-yaml-file')), findsNothing);
    });
  });

  // ------------------------------------------------------------------ 고객 포털
  group('고객 포털', () {
    final cust = devUsers.firstWhere((u) => u.roles.contains('CUSTOMER'));

    void setup(FakeServer s) => s
      ..json('GET', '/api/v1/ptl/notifications', [
        {'id': 'n1', 'createdAt': '2041-01-02T08:00:00', 'category': 'REPORT', 'title': '(합성) 납품', 'body': '(합성)', 'readAt': null},
        {'id': 'n2', 'createdAt': '2041-01-01T08:00:00', 'category': 'REPORT', 'title': '(합성) 납품', 'body': '(합성)', 'readAt': '2041-01-01T09:00:00'},
      ])
      ..json('GET', '/api/v1/ptl/reports', [
        {'id': 'r1', 'title': '(합성) 정기점검', 'reportType': 'RT_REG', 'revNo': 1, 'status': 'PUBLISHED', 'downloadable': true},
        {'id': 'r2', 'title': '(합성) 대체된 보고서', 'reportType': 'RT_REG', 'revNo': 1, 'status': 'PUBLISHED', 'downloadable': true},
        {'id': 'r3', 'title': '(합성) 열람 전용', 'reportType': 'RT_REG', 'revNo': 1, 'status': 'SUPERSEDED', 'downloadable': false},
      ])
      ..on('POST', '/api/v1/ptl/reports/r1:download', (_) => http.Response.bytes([1, 2, 3], 200, headers: {
            'content-type': 'application/pdf',
            'content-disposition': 'attachment; filename="r1.pdf"',
            'x-download-id': 'dl-0123456789ab',
            'x-content-sha256': 'a' * 64,
          }))
      ..on('POST', '/api/v1/ptl/reports/r2:download', (_) => problem(409, 'PTL-409-001', 'superseded'));

    testWidgets('알림 탭에 안 읽은 수 · download-id 줄 · PTL-409-001 안내 · 열람만 가능', (t) async {
      final s = await _pump(t, '/portal/reports', cust, setup, clientOrgId: 'org-1');
      expect(find.text('${_ko.ptlNavNotifications} (1)'), findsOneWidget);
      expect(s.calls('GET', '/api/v1/ptl/notifications').any((r) => r.url.queryParameters['unread'] == 'true'), isTrue);
      expect(find.byKey(const ValueKey('portal-no-org')), findsNothing);

      await t.tap(find.byKey(const ValueKey('ptl-download-r1')));
      await t.pumpAndSettle();
      expect(find.byKey(const ValueKey('ptl-download-line-r1')), findsOneWidget);
      expect(find.textContaining('download-id dl-0123456789ab · SHA-256 aaaaaaaaaaaaaaaa…'), findsOneWidget);
      expect(find.textContaining('download-id dl-01234'), findsWidgets, reason: 'SnackBar 에 download-id 앞 8자');

      ScaffoldMessenger.of(t.element(find.byType(PortalReportsPage))).removeCurrentSnackBar();
      await t.pumpAndSettle();
      await t.tap(find.byKey(const ValueKey('ptl-download-r2')));
      await t.pumpAndSettle();
      expect(find.textContaining(_ko.portalAiSuperseded), findsOneWidget);
      expect(find.text(_ko.portalAiViewOnly), findsOneWidget);
    });

    testWidgets('고객사 번호(cid)가 없는 dev 세션: 안내 배너 · 알림 수 묻지 않음', (t) async {
      final s = await _pump(t, '/portal', cust, setup);
      expect(find.byKey(const ValueKey('portal-no-org')), findsOneWidget);
      expect(s.calls('GET', '/api/v1/ptl/notifications'), isEmpty);
      expect(portalMissingOrg(AuthMode.oidc, const Session(actorId: 'a', name: 'n', roles: ['CUSTOMER'])), isFalse, reason: 'oidc 는 토큰 cid');
    });

    test('탭 이름 + 안 읽은 수 · 내려받기 줄', () {
      expect(portalNavLabelWithCount(_ko, '/portal/notifications', 0), _ko.ptlNavNotifications);
      expect(portalNavLabelWithCount(_ko, '/portal/reports', 3), _ko.ptlNavReports);
      expect(portalDownloadLine('a.pdf', null, 'abc'), 'a.pdf · download-id — · SHA-256 abc');
    });
  });

  // ------------------------------------------------------------------ SAL
  group('SAL', () {
    final now = DateTime(2041, 3, 1, 9);
    final notices = [
      {'id': 'n1', 'bidNo': 'B1', 'bidSeq': '00', 'title': '(합성) 정밀점검 A', 'status': 'NEW', 'closeAt': DateTime(2041, 3, 3, 9).toIso8601String(), 'estPrice': 500000000},
      {'id': 'n2', 'bidNo': 'B2', 'bidSeq': '00', 'title': '(합성) 정밀점검 B', 'status': 'SUPERSEDED', 'closeAt': DateTime(2041, 3, 3, 9).toIso8601String(), 'estPrice': 500000000},
      {'id': 'n3', 'bidNo': 'B3', 'bidSeq': '00', 'title': '(합성) 정밀점검 C', 'status': 'CANCELLED', 'closeAt': null, 'estPrice': 900000000},
      {'id': 'n4', 'bidNo': 'B4', 'bidSeq': '01', 'title': '(합성) 정밀점검 D', 'status': 'WATCHING', 'closeAt': DateTime(2041, 3, 21, 9).toIso8601String(), 'estPrice': 100000000},
      {'id': 'n5', 'bidNo': 'B5', 'bidSeq': '00', 'title': '(합성) 마감 지남', 'status': 'NEW', 'closeAt': DateTime(2041, 2, 20).toIso8601String(), 'estPrice': 100000000},
    ];

    test('공고 필터 · 보드 KPI · 전이표 · 거절 문구', () {
      List<String> ids(List<Map<String, dynamic>> r) => [for (final x in r) '${x['id']}'];
      expect(ids(filterNotices(notices, hideClosed: true, now: now)), ['n1', 'n4', 'n5']);
      expect(ids(filterNotices(notices, closingWithin: 7, now: now)), ['n1', 'n2'], reason: '마감 없음 · 지남 · 7일 넘음 제외');
      expect(ids(filterNotices(notices, minPrice: 500000000, now: now)), ['n1', 'n2', 'n3']);
      expect(noticeDaysUntil('2041-03-02T09:00:01', now), 2, reason: '올림');

      final k = salBoardKpi([
        {'stage': 'LEAD', 'expectedAmount': 100000000, 'probability': 50},
        {'stage': 'BIDDING', 'expectedAmount': 200000000, 'probability': 10},
        {'stage': 'WON', 'expectedAmount': 900000000, 'probability': 100},
        {'stage': 'CONTRACTED'},
        {'stage': 'LOST', 'expectedAmount': 1, 'probability': 1},
      ]);
      expect((k.open, k.weighted, k.won), (2, 70000000, 2));
      expect(salCanMove('LEAD', 'QUALIFYING'), isTrue);
      expect(salCanMove('LEAD', 'WON'), isFalse);

      final (head, detail) = salRefusalText(_ko, ProblemError({'status': 412, 'code': 'CORE-412-001', 'title': 'Precondition Failed', 'detail': 'stale'}));
      expect(head, '[CORE-412-001] Precondition Failed');
      expect(detail, 'stale — ${_ko.salesAiRefused412}');
    });

    final opps = [
      {'id': 'o1', 'oppNo': 'OPP-1', 'title': '(합성) 기회 1', 'stage': 'LEAD', 'expectedAmount': 100000000, 'probability': 50, 'version': 1},
      {'id': 'o2', 'oppNo': 'OPP-2', 'title': '(합성) 기회 2', 'stage': 'WON', 'expectedAmount': 300000000, 'probability': 100, 'version': 1},
      {'id': 'o3', 'oppNo': 'OPP-3', 'title': '(합성) 기회 3', 'stage': 'BIDDING', 'expectedAmount': 200000000, 'probability': 10, 'version': 1},
    ];
    void board(FakeServer s) => s.on('GET', '/api/v1/sal/opportunities', (_) => {'content': opps, 'page': 0, 'size': 100, 'totalElements': 3, 'totalPages': 1});

    testWidgets('보드 KPI · 입찰 품의 승인은 EXEC 만 · 403 거절은 화면 안 배너', (t) async {
      final s = await _pump(t, '/sal/pipeline', _u(2), (s) {
        board(s);
        s.on('POST', '/api/v1/sal/opportunities/o1:move', (_) => problem(403, 'CORE-403-001', 'forbidden'));
      }, size: const Size(3000, 1400));
      expect(find.text(_ko.salesAiKpiOpen), findsOneWidget);
      expect(find.text(_ko.salesAiCount('2')), findsOneWidget, reason: '진행 중 2(LEAD · BIDDING)');
      expect(find.text(_ko.salesAiCount('1')), findsOneWidget, reason: '수주 · 계약 1(WON)');
      expect(find.byKey(const ValueKey('move-OPP-3-BID_APPROVED')), findsNothing, reason: 'SALES 는 입찰 품의 승인 없음');
      await t.tap(find.byKey(const ValueKey('move-OPP-1-QUALIFYING')));
      await t.pumpAndSettle();
      expect(s.calls('POST', '/api/v1/sal/opportunities/o1:move'), hasLength(1));
      expect(find.byKey(const ValueKey('board-refused')), findsOneWidget);
      expect(find.textContaining(_ko.salesAiRefused403), findsOneWidget);

      await _pump(t, '/sal/pipeline', _u(1), board, size: const Size(3000, 1400)); // EXEC
      expect(find.byKey(const ValueKey('move-OPP-3-BID_APPROVED')), findsOneWidget);
      expect(find.text(_ko.salesAiBidApprove), findsOneWidget);
    });

    testWidgets('끌어 놓기: 카드를 길게 눌러 다른 열에 놓으면 :move', (t) async {
      final s = await _pump(t, '/sal/pipeline', _u(2), (s) {
        board(s);
        s.on('POST', '/api/v1/sal/opportunities/o1:move', (r) => {...opps.first, 'stage': _body(r)['toStage']});
      }, size: const Size(3000, 1400));
      final g = await t.startGesture(t.getCenter(find.byKey(const ValueKey('opp-OPP-1'))));
      await t.pump(const Duration(milliseconds: 700));
      await g.moveTo(t.getCenter(find.byKey(const ValueKey('col-QUALIFYING'))));
      await t.pump();
      await g.up();
      await t.pumpAndSettle();
      final calls = s.calls('POST', '/api/v1/sal/opportunities/o1:move');
      expect(calls, hasLength(1));
      expect(_body(calls.single)['toStage'], 'QUALIFYING');
    });

    testWidgets('공고: 상태 · 마감 · 가격 · 정정/취소 숨기기 필터, 지금 수집 = ADMIN · SYSADMIN, 기회 만들기 = SALES', (t) async {
      void setup(FakeServer s) => s.json('GET', '/api/v1/sal/bid-notices', notices);
      await _pump(t, '/sal/pipeline?tab=notices', _u(2), setup); // SALES
      expect(find.byKey(const ValueKey('collect-now')), findsNothing);
      expect(find.text(_ko.salesAiNoticesShown('5', '5')), findsOneWidget);
      expect(find.text(_ko.salOppCreateButton), findsWidgets);
      await t.tap(find.byKey(const ValueKey('notice-hide-closed')));
      await t.pumpAndSettle();
      expect(find.text(_ko.salesAiNoticesShown('3', '5')), findsOneWidget);
      await t.enterText(find.byKey(const ValueKey('notice-min-price')), '200000000');
      await t.pumpAndSettle();
      expect(find.text(_ko.salesAiNoticesShown('1', '5')), findsOneWidget);

      final s2 = await _pump(t, '/sal/pipeline?tab=notices', _u(9), setup); // ADMIN
      expect(find.byKey(const ValueKey('collect-now')), findsOneWidget);
      expect(find.text(_ko.salOppCreateButton), findsNothing);
      await t.tap(find.byKey(const ValueKey('notice-status')));
      await t.pumpAndSettle();
      await t.tap(find.textContaining('${_ko.salStatus}: ').last);
      await t.pumpAndSettle();
      expect(s2.calls('GET', '/api/v1/sal/bid-notices').last.url.queryParameters['status'], isNotNull, reason: '상태는 서버 필터');
    });

    void est(FakeServer s, Map<String, dynamic> e) => s
      ..on('GET', '/api/v1/sal/opportunities', (_) => {
            'content': [
              {'id': 'o1', 'oppNo': 'OPP-1', 'title': '(합성) 협상', 'source': 'INQUIRY', 'serviceType': 'PRECISE_DIAG', 'stage': 'NEGOTIATING', 'version': 3},
            ],
            'page': 0, 'size': 100, 'totalElements': 1, 'totalPages': 1,
          })
      ..json('GET', '/api/v1/sal/opportunities/o1/planned-engineers', {'opportunityId': 'o1', 'stage': 'NEGOTIATING', 'locked': false, 'version': 1, 'engineers': []})
      ..json('GET', '/api/v1/sal/opportunities/o1/estimates', [
        {'id': 'est1', 'estimateNo': 'EST-2041-0001', 'versionNo': 1, 'status': e['status'], 'offerAmount': 1000},
      ])
      ..json('GET', '/api/v1/sal/estimates/est1', {'id': 'est1', 'estimateNo': 'EST-2041-0001', 'versionNo': 1, 'version': 2, 'subtotal': 1000, 'discountRate': 0.2, ...e});

    Future<void> openEstimate(WidgetTester t) async {
      await t.tap(find.text('EST-2041-0001'));
      await t.pumpAndSettle();
    }

    testWidgets('할인 승인 SAL-06: 본인 작성 견적은 승인 불가 · 다른 EXEC 는 승인 · 승인 뒤 다시 발행', (t) async {
      await _pump(t, '/sal/estimates?opp=o1', _u(14), (s) => est(s, {'status': 'PENDING_APPROVAL', 'createdBy': devUserId(14)})); // SALES+EXEC 본인
      await openEstimate(t);
      expect(find.byKey(const ValueKey('approve-discount-self')), findsOneWidget);
      expect(find.byKey(const ValueKey('approve-discount')), findsNothing);
      expect(find.byKey(const ValueKey('issue-estimate')), findsOneWidget);
      expect(find.byKey(const ValueKey('opp-move-PROPOSING')), findsOneWidget, reason: 'SALES 단계 버튼');
      expect(find.byKey(const ValueKey('opp-move-LOST')), findsNothing, reason: 'LOST 는 보드에서');

      await _pump(t, '/sal/estimates?opp=o1', _u(1), (s) => est(s, {'status': 'PENDING_APPROVAL', 'createdBy': devUserId(14)})); // 다른 EXEC
      await openEstimate(t);
      expect(find.byKey(const ValueKey('approve-discount')), findsOneWidget);
      expect(find.byKey(const ValueKey('opp-move-PROPOSING')), findsNothing, reason: 'EXEC 만이면 단계 버튼 없음');

      await _pump(t, '/sal/estimates?opp=o1', _u(4), (s) => est(s, {'status': 'PENDING_APPROVAL', 'createdBy': devUserId(2)})); // PM
      await openEstimate(t);
      expect(find.byKey(const ValueKey('approve-discount-wait')), findsOneWidget);

      await _pump(t, '/sal/estimates?opp=o1', _u(2), (s) => est(s, {'status': 'PENDING_APPROVAL', 'createdBy': devUserId(2), 'approvedBy': devUserId(1)}));
      await openEstimate(t);
      expect(find.byKey(const ValueKey('approve-discount-done')), findsOneWidget);
      expect(find.byKey(const ValueKey('issue-estimate')), findsOneWidget, reason: '승인 뒤 SALES 가 다시 발행');
    });
  });
}
