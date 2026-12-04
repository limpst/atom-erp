import 'dart:convert';
import 'dart:io';
import 'dart:typed_data';

import 'package:erp_flutter/api/http_client.dart';
import 'package:erp_flutter/auth/dev_users.dart';
import 'package:erp_flutter/features/admin/admin_pages.dart';
import 'package:erp_flutter/features/cst/cst_pages.dart';
import 'package:erp_flutter/features/eqp/eqp_pages.dart';
import 'package:erp_flutter/features/hrq/hrq_pages.dart';
import 'package:erp_flutter/l10n/l10n.dart';
import 'package:erp_flutter/widgets/download.dart' show savedMessage;
import 'package:erp_flutter/widgets/download_io.dart' as dio;
import 'package:erp_flutter/widgets/loader.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:material_ui/material_ui.dart';

import 'helpers.dart';
import 'parity_test.dart' show pump, user;

/// 묶음 AI(2026-12-04): erp-web 삭제 전 Flutter 보완 — FAC 중복 후보 · EQP 달력/4-eyes · CST 원장 필터 · 관리 role gate ·
/// 직원 대장 고르기 · 오류 traceId/칸별 오류/1회 재시도 · Android 파일 저장 · 인력 KPI. 합성 데이터만.
http.Response problemJson(int status, Map<String, Object?> body) =>
    http.Response.bytes(utf8.encode(jsonEncode({'type': 'about:blank', 'title': 'Conflict', 'status': status, ...body})), status, headers: {'content-type': 'application/problem+json'});

Map<String, dynamic> bodyOf(http.Request r) => (jsonDecode(r.body) as Map).cast<String, dynamic>();

String iso(DateTime d) => '${d.year}-${d.month.toString().padLeft(2, '0')}-${d.day.toString().padLeft(2, '0')}';

void main() {
  group('Android 파일 저장(download_io)', () {
    late Directory dir;
    setUp(() {
      dir = Directory.systemTemp.createTempSync('ai_dl_');
      dio.saveDirectory = () async => dir;
    });
    tearDown(() => dir.deleteSync(recursive: true));

    test('저장 · 같은 이름이면 번호 · 경로 문자 제거', () async {
      final p1 = await dio.saveBytes(Uint8List.fromList([1, 2, 3]), 'report.hwpx', 'application/octet-stream');
      final p2 = await dio.saveBytes(Uint8List.fromList([4]), 'report.hwpx', 'application/octet-stream');
      expect(p1, '${dir.path}/report.hwpx');
      expect(p2, '${dir.path}/report (1).hwpx');
      expect(File(p1!).readAsBytesSync(), [1, 2, 3]);
      expect(dio.safeFileName('../../etc/passwd'), 'passwd');
      expect(dio.safeFileName(r'a\b:c?.csv'), 'b_c_.csv');
      expect(dio.safeFileName('..'), 'download');
    });

    test('폴더를 못 얻으면 null(저장 못 함) · 문구', () async {
      dio.saveDirectory = () async => null;
      expect(await dio.saveBytes(Uint8List(1), 'x.csv', 'text/csv'), isNull);
      final t = koStrings;
      expect(savedMessage(t, null, 'x.pdf', 10), t.downloadNotSaved('x.pdf', 10));
      expect(savedMessage(t, 'x.pdf', 'x.pdf', 10), t.downloadSaved('x.pdf', 10), reason: 'web = 이름 그대로');
      expect(savedMessage(t, '/data/x.pdf', 'x.pdf', 10), contains('/data/x.pdf'), reason: 'Android = 경로');
    });
  });

  group('공통 오류 표시 · 1회 재시도', () {
    final e = ProblemError({
      'status': 422, 'code': 'CORE-422-001', 'title': 'Unprocessable', 'detail': 'invalid', 'traceId': 'tr-123',
      'errors': [
        {'field': 'name', 'message': 'required'},
        {'pointer': '/amount', 'detail': 'must be > 0'},
        for (var i = 0; i < 6; i++) {'name': 'f$i', 'reason': 'r$i'},
      ],
    });

    test('칸별 오류 5개까지 · traceId · SnackBar 문구', () {
      expect(problemFieldErrors(e), ['name: required', '/amount: must be > 0', 'f0: r0', 'f1: r1', 'f2: r2']);
      expect(problemTraceId(e), 'tr-123');
      expect(problemSnack(koStrings, e).split('\n'), ['CORE-422-001 — invalid', ...problemFieldErrors(e), 'traceId tr-123']);
      expect(problemSnack(koStrings, ProblemError({'status': 409, 'code': 'X-1', 'detail': 'd'})), 'X-1 — d', reason: '칸별 오류 · traceId 가 없으면 예전과 같음');
    });

    test('5xx 만 1회 다시 부른다(4xx · 연결 실패는 아니다)', () async {
      expect(shouldRetryLoad(ProblemError({'status': 404})), isFalse);
      expect(shouldRetryLoad(ProblemError({'status': 500})), isTrue);
      expect(shouldRetryLoad(ProblemError({'status': 0})), isFalse, reason: '오프라인 화면이 따로 다시 읽는다');
      var n = 0;
      expect(await loadWithRetry(() async => ++n == 1 ? throw ProblemError({'status': 503}) : 'ok', delay: Duration.zero), 'ok');
      expect(n, 2);
      n = 0;
      await expectLater(loadWithRetry(() async { n++; throw ProblemError({'status': 403}); }, delay: Duration.zero), throwsA(isA<ProblemError>()));
      expect(n, 1);
    });

    testWidgets('ProblemBox: traceId · 칸별 오류 줄', (t) async {
      await pump(t, '/fac/buildings/b1', user('최책임'), (s) => s.on('GET', '/api/v1/fac/buildings/b1', (_) => problemJson(404, {'code': 'FAC-404-001', 'detail': 'none', 'traceId': 'tr-9', 'errors': [{'field': 'id', 'message': 'unknown'}]})));
      expect(find.byKey(const ValueKey('problem-trace-id')), findsOneWidget);
      expect(find.text('id: unknown'), findsOneWidget);
    });
  });

  group('FAC 중복 후보 · role gate', () {
    testWidgets('수기 등록 409 FAC-409-001 → 후보 · 사유 5자 이상 → force 등록(새 멱등 키)', (t) async {
      final s = await pump(t, '/fac/buildings', user('박영업'), (s) {
        s.on('POST', '/api/v1/fac/buildings', (r) => bodyOf(r)['force'] == true
            ? {'id': 'b9', 'name': 'x', 'status': 'DRAFT'}
            : problemJson(409, {'code': 'FAC-409-001', 'detail': 'dup', 'candidates': [{'id': 'b2', 'name': '(synthetic) annex', 'nameSimilarity': 0.82, 'matchedBy': 'NAME_ADDRESS'}]}));
      });
      await t.tap(find.byKey(const ValueKey('fac-register')));
      await t.pumpAndSettle();
      await t.tap(find.text(koStrings.facRegisterManualOption));
      await t.pumpAndSettle();
      await t.enterText(find.descendant(of: find.byType(Dialog), matching: find.byType(TextField)).first, '(synthetic) tower annex');
      await t.tap(find.text(koStrings.facRegisterSubmit));
      await t.pumpAndSettle();
      expect(find.byKey(const ValueKey('fac-duplicates')), findsOneWidget);
      expect(find.textContaining('82%'), findsOneWidget);
      final submit = find.byKey(const ValueKey('fac-force-submit'));
      expect(t.widget<FilledButton>(submit).onPressed, isNull, reason: '사유 없으면 비활성');
      await t.enterText(find.byKey(const ValueKey('fac-force-reason')), 'abc');
      await t.pump();
      expect(t.widget<FilledButton>(submit).onPressed, isNull, reason: '5자 미만');
      await t.enterText(find.byKey(const ValueKey('fac-force-reason')), '(synthetic) separate wing');
      await t.pump();
      await t.tap(submit);
      await t.pumpAndSettle();
      final posts = s.calls('POST', '/api/v1/fac/buildings');
      expect(posts.length, 2);
      expect(bodyOf(posts[1]), containsPair('forceReason', '(synthetic) separate wing'));
      expect(bodyOf(posts[1])['dataSource'], 'MANUAL');
      expect(posts[1].headers['Idempotency-Key'] ?? posts[1].headers['idempotency-key'], isNot(posts[0].headers['Idempotency-Key'] ?? posts[0].headers['idempotency-key']));
    });

    testWidgets('PNU · 동 완전 일치 후보면 강제 등록 칸이 없다', (t) async {
      await pump(t, '/fac/buildings', user('박영업'), (s) {
        s.on('POST', '/api/v1/fac/buildings', (_) => problemJson(409, {'code': 'FAC-409-001', 'detail': 'dup', 'candidates': [{'id': 'b2', 'name': 'same', 'nameSimilarity': null, 'matchedBy': 'PNU_DONG'}]}));
      });
      await t.tap(find.byKey(const ValueKey('fac-register')));
      await t.pumpAndSettle();
      await t.tap(find.text(koStrings.facRegisterManualOption));
      await t.pumpAndSettle();
      await t.enterText(find.descendant(of: find.byType(Dialog), matching: find.byType(TextField)).first, 'same');
      await t.tap(find.text(koStrings.facRegisterSubmit));
      await t.pumpAndSettle();
      expect(find.text(koStrings.aiFacDupBlocked), findsOneWidget);
      expect(find.byKey(const ValueKey('fac-force-submit')), findsNothing);
    });

    void detail(FakeServer s, String status) => s.json('GET', '/api/v1/fac/buildings/b1', {'id': 'b1', 'name': 'B', 'dongName': 'D', 'status': status, 'useRestrictionFlag': true});

    testWidgets('등록 버튼 = SALES · PM · SYSADMIN', (t) async {
      await pump(t, '/fac/buildings', user('정참여'), (_) {});
      expect(find.byKey(const ValueKey('fac-register')), findsNothing);
    });

    testWidgets('SYSADMIN: 병합 보임 · 분류 없음(PM 만) · 사용 제한 배너', (t) async {
      await pump(t, '/fac/buildings/b1', user('시스템관리'), (s) => detail(s, 'ACTIVE'));
      expect(find.byKey(const ValueKey('fac-merge-open')), findsOneWidget);
      expect(find.byKey(const ValueKey('fac-classify')), findsNothing);
      expect(find.text(koStrings.aiFacUseRestrictionBanner), findsOneWidget);
    });

    testWidgets('MERGED: 병합 · 분류 없음 · 배너', (t) async {
      await pump(t, '/fac/buildings/b1', user('최책임'), (s) => detail(s, 'MERGED'));
      expect(find.byKey(const ValueKey('fac-merge-open')), findsNothing);
      expect(find.byKey(const ValueKey('fac-classify')), findsNothing);
      expect(find.text(koStrings.aiFacMergedBanner), findsOneWidget);
    });
  });

  group('EQP 예약', () {
    test('겹침 · 달력 칸 · 기간 고르기 · 승인/취소 규칙', () {
      expect(eqpOverlaps('2026-12-01', '2026-12-03', '2026-12-03', '2026-12-05'), isTrue);
      expect(eqpOverlaps('2026-12-01', '2026-12-02', '2026-12-03', '2026-12-05'), isFalse);
      final rs = [
        {'id': 'r1', 'equipment_id': 'e1', 'status': 'CONFIRMED', 'from_date': '2026-12-02', 'to_date': '2026-12-04', 'requested_by': 'u1'},
        {'id': 'r2', 'equipment_id': 'e1', 'status': 'CANCELLED', 'from_date': '2026-12-05', 'to_date': '2026-12-06', 'requested_by': 'u1'},
      ];
      expect(eqpLocalOverlaps(rs, 'e1', '2026-12-04', '2026-12-05').map((r) => r['id']), ['r1']);
      expect(eqpLocalOverlaps(rs, 'e1', '2026-12-05', '2026-12-06'), isEmpty, reason: '취소된 예약은 겹침 아님');
      expect(eqpCellOf(rs, 'e1', '2026-12-03')?['id'], 'r1');
      expect(eqpCellOf(rs, 'e2', '2026-12-03'), isNull);
      var p = (equipmentId: '', from: '2026-12-01', to: '2026-12-01');
      p = eqpPick(p, 'e1', '2026-12-02');
      expect(p, (equipmentId: 'e1', from: '2026-12-02', to: '2026-12-02'));
      p = eqpPick(p, 'e1', '2026-12-05');
      expect(p, (equipmentId: 'e1', from: '2026-12-02', to: '2026-12-05'));
      p = eqpPick(p, 'e1', '2026-12-07');
      expect(p, (equipmentId: 'e1', from: '2026-12-07', to: '2026-12-07'), reason: '기간이 정해진 뒤 누르면 새로 시작');
      final req = {'status': 'REQUESTED', 'requested_by': 'me'};
      expect(eqpCanApprove(req, 'me', true), isFalse, reason: 'EQP-01 본인 신청 승인 불가');
      expect(eqpCanApprove(req, 'other', true), isTrue);
      expect(eqpCanApprove(req, 'other', false), isFalse);
      expect(eqpCanCancel(req, 'me', false), isTrue);
      expect(eqpCanCancel(req, 'other', false), isFalse);
      expect(eqpCanCancel(req, 'other', true), isTrue);
    });

    final today = iso(DateTime.now());
    void base(FakeServer s, String requester) {
      s.json('GET', '/api/v1/eqp/equipment', [
        {'id': 'e1', 'code': 'EQ-RH-01', 'typeName': 'rebound hammer', 'status': 'AVAILABLE'},
        {'id': 'e2', 'code': 'EQ-RH-02', 'typeName': 'rebound hammer', 'status': 'AVAILABLE'},
      ]);
      s.json('GET', '/api/v1/eqp/reservations', [
        {'id': 'r1', 'equipment_id': 'e1', 'project_id': 'p1', 'status': 'REQUESTED', 'from_date': today, 'to_date': today, 'requested_by': requester},
      ]);
      s.json('GET', '/api/v1/core/projects', [
        {'id': 'p1', 'projectNo': 'PRJ-1', 'name': 'Synthetic', 'serviceType': 'PRECISE_DIAG', 'status': 'IN_PROGRESS', 'version': 1},
      ]);
    }

    testWidgets('PM 본인 신청: 승인 비활성 · 취소 보임 · 달력 · QR 은 ENG 만', (t) async {
      final pm = user('최책임');
      await pump(t, '/eqp/reservations', pm, (s) => base(s, pm.id));
      expect(find.byKey(const ValueKey('eqp-calendar')), findsOneWidget);
      expect(find.byKey(const ValueKey('eqp-approve-r1')), findsNothing);
      expect(find.byKey(const ValueKey('eqp-approve-self-r1')), findsOneWidget);
      expect(find.byKey(const ValueKey('eqp-cancel-r1')), findsOneWidget);
      expect(find.byKey(const ValueKey('eqp-qr-eng-only')), findsOneWidget);
      expect(find.byKey(const ValueKey('eqp-reserve')), findsOneWidget);
    });

    testWidgets('다른 PM: 승인 보임', (t) async {
      await pump(t, '/eqp/reservations', user('문책임2'), (s) => base(s, user('정참여').id));
      expect(find.byKey(const ValueKey('eqp-approve-r1')), findsOneWidget);
    });

    testWidgets('ADMIN: 예약 요청 버튼 없음 · 승인 보임 · 남의 예약 취소 없음', (t) async {
      await pump(t, '/eqp/reservations', user('서경영'), (s) => base(s, user('정참여').id));
      expect(find.byKey(const ValueKey('eqp-reserve')), findsNothing);
      expect(find.byKey(const ValueKey('eqp-approve-r1')), findsOneWidget);
      expect(find.byKey(const ValueKey('eqp-cancel-r1')), findsNothing);
    });

    testWidgets('달력 두 칸 → 예약 대화상자 미리 채움 · 겹침 경고 · 409 대체 장비로 바꿔 다시 보냄', (t) async {
      final eng = user('정참여');
      final s = await pump(t, '/eqp/reservations', eng, (s) {
        base(s, user('최책임').id);
        s.on('POST', '/api/v1/eqp/reservations', (r) => bodyOf(r)['equipmentId'] == 'e1'
            ? problemJson(409, {'code': 'EQP-409-002', 'detail': 'overlap', 'alternatives': [{'equipmentId': 'e2', 'code': 'EQ-RH-02', 'validUntil': '2027-01-01', 'score': 1}]})
            : {'id': 'r9', 'status': 'REQUESTED'});
      });
      final tomorrow = iso(DateTime.now().add(const Duration(days: 1)));
      await t.ensureVisible(find.byKey(ValueKey('eqp-cell-e1-$today')));
      await t.tap(find.byKey(ValueKey('eqp-cell-e1-$today')));
      await t.pump();
      await t.tap(find.byKey(ValueKey('eqp-cell-e1-$tomorrow')));
      await t.pump();
      expect(find.textContaining('$today ~ $tomorrow'), findsOneWidget);
      await t.tap(find.byKey(const ValueKey('eqp-reserve')));
      await t.pumpAndSettle();
      await t.tap(find.text(koStrings.eqpReserveSubmit));
      await t.pumpAndSettle();
      expect(find.byKey(const ValueKey('eqp-overlap-warning')), findsOneWidget, reason: 'r1(오늘, REQUESTED)과 겹침');
      await t.tap(find.text(koStrings.aiEqpSendAnyway));
      await t.pumpAndSettle();
      expect(find.byKey(const ValueKey('eqp-blocked')), findsOneWidget);
      await t.tap(find.byKey(const ValueKey('eqp-swap-e2')));
      await t.pumpAndSettle();
      final posts = s.calls('POST', '/api/v1/eqp/reservations');
      expect(posts.map((r) => bodyOf(r)['equipmentId']), ['e1', 'e2']);
      expect(bodyOf(posts[1]), allOf(containsPair('from', today), containsPair('to', tomorrow), containsPair('projectId', 'p1')));
    });

    testWidgets('장비 KPI', (t) async {
      await pump(t, '/eqp/equipment', user('서경영'), (s) => s.json('GET', '/api/v1/eqp/calibration-status', [
            {'equipmentId': 'e1', 'calStatus': 'EXPIRED'},
            {'equipmentId': 'e2', 'calStatus': 'FAILED'},
            {'equipmentId': 'e3', 'calStatus': 'DUE_SOON'},
            {'equipmentId': 'e4', 'calStatus': 'NONE'},
          ]));
      final k = find.byKey(const ValueKey('eqp-kpis'));
      expect(find.descendant(of: k, matching: find.text('4대')), findsOneWidget);
      expect(find.descendant(of: k, matching: find.text('2대')), findsOneWidget);
      expect(find.descendant(of: k, matching: find.text('1대')), findsNWidgets(2));
    });
  });

  group('CST 원장 필터 · 정정 짝 · 회계기간 role gate', () {
    final rows = [
      {'id': 'a', 'periodYm': '202611', 'sourceType': 'TIMESHEET', 'costElement': 'LABOR', 'employeeId': 'u5', 'amountStdKrw': 100, 'sourceRef': 'ts1:1'},
      {'id': 'b', 'periodYm': '202611', 'sourceType': 'REVERSAL', 'costElement': 'LABOR', 'employeeId': 'u5', 'amountStdKrw': -100, 'reversalOf': 'a', 'sourceRef': 'ts1:2'},
      {'id': 'c', 'periodYm': '202612', 'sourceType': 'TIMESHEET', 'costElement': 'LABOR', 'employeeId': 'u5', 'amountStdKrw': 120, 'sourceRef': 'ts1:2'},
      {'id': 'd', 'periodYm': '202612', 'sourceType': 'EXPENSE', 'costElement': 'TRAVEL', 'employeeId': 'u6', 'amountStdKrw': 50},
    ];

    test('정정 묶음(정정 전 · 역분개 · 정정 후) · 필터', () {
      final g = ledgerCorrectionGroups(rows);
      expect(g, {'a': (1, 'ORIGINAL'), 'b': (1, 'REVERSAL'), 'c': (1, 'REPLACEMENT')});
      expect(filterLedger(rows, g, pairsOnly: true).map((r) => r['id']), ['a', 'b', 'c']);
      expect(filterLedger(rows, g, periodYm: '202612').map((r) => r['id']), ['c', 'd']);
      expect(filterLedger(rows, g, sourceType: 'EXPENSE', employeeId: 'u6').map((r) => r['id']), ['d']);
      expect(filterLedger(rows, g, costElement: 'LABOR', employeeId: 'u6'), isEmpty);
    });

    testWidgets('원장 화면: 행 수 · 정정 짝 배지 · 정정 짝만 보기', (t) async {
      await pump(t, '/cst/ledger', user('윤재무'), (s) {
        s.json('GET', '/api/v1/core/projects', [{'id': 'p1', 'projectNo': 'PRJ-1', 'name': 'Synthetic', 'serviceType': 'PRECISE_DIAG', 'status': 'IN_PROGRESS', 'version': 1}]);
        s.json('GET', '/api/v1/cst/projects/p1/ledger', rows);
        s.json('GET', '/api/v1/hrq/employees', [{'id': 'u5', 'empNo': 'E005', 'name': 'Synthetic Eng', 'status': 'ACTIVE'}]);
      });
      expect(t.widget<Text>(find.byKey(const ValueKey('ledger-count'))).data, startsWith('4행 / 전체 4행 · 정정 짝 1쌍 · 표준원가 합계 170'));
      expect(find.text('#1 정정 전'), findsOneWidget);
      expect(find.text('#1 역분개'), findsOneWidget);
      expect(find.textContaining('E005 Synthetic Eng'), findsWidgets);
      await t.tap(find.byKey(const ValueKey('led-f-pairs')));
      await t.pumpAndSettle();
      expect(find.byKey(const ValueKey('ledger-count')), findsOneWidget);
      expect(t.widget<Text>(find.byKey(const ValueKey('ledger-count'))).data, startsWith('3행 / 전체 4행'));
    });

    testWidgets('회계기간: ENG 는 role gate 안내', (t) async {
      await pump(t, '/cst/periods', user('정참여'), (_) {});
      expect(find.byKey(const ValueKey('role-gate-denied')), findsOneWidget);
    });
  });

  group('관리 · 프로젝트 role gate · 직원 대장 고르기', () {
    test('employeeOptions: 퇴사 · 이미 등록된 직원 제외, "사번 이름"', () {
      final emps = [
        {'id': 'x1', 'empNo': 'E1', 'name': 'A', 'status': 'ACTIVE'},
        {'id': 'x2', 'empNo': 'E2', 'name': 'B', 'status': 'RESIGNED'},
        {'id': 'x3', 'empNo': 'E3', 'name': 'C', 'status': 'ACTIVE'},
      ];
      expect(employeeOptions(emps, exclude: {'x3'}), {'x1': 'E1 A'});
    });

    testWidgets('영업팀장 그룹 = ADMIN 만', (t) async {
      await pump(t, '/admin/sales-group', user('최책임'), (_) {});
      expect(find.byKey(const ValueKey('role-gate-denied')), findsOneWidget);
    });

    testWidgets('QA 검토자 = ADMIN 만', (t) async {
      await pump(t, '/admin/qa-reviewers', user('한품질'), (_) {});
      expect(find.byKey(const ValueKey('role-gate-denied')), findsOneWidget);
    });

    testWidgets('QA 검토자 추가: 직원 대장(/hrq/employees)에서, 이미 프로필 있는 직원 제외', (t) async {
      await pump(t, '/admin/qa-reviewers', user('서경영'), (s) {
        s.json('GET', '/api/v1/qar/reviewer-profiles', [{'id': 'rp1', 'employeeId': 'x1', 'maxOpen': 5, 'active': true}]);
        s.json('GET', '/api/v1/hrq/employees', [
          {'id': 'x1', 'empNo': 'E1', 'name': 'Has profile', 'status': 'ACTIVE'},
          {'id': 'x2', 'empNo': 'E2', 'name': 'Candidate', 'status': 'ACTIVE'},
          {'id': 'x3', 'empNo': 'E3', 'name': 'Gone', 'status': 'RESIGNED'},
        ]);
      });
      await t.tap(find.byKey(const ValueKey('qr-add')));
      await t.pumpAndSettle();
      await t.tap(find.byType(DropdownButtonFormField<String>).first);
      await t.pumpAndSettle();
      expect(find.text('E2 Candidate'), findsWidgets);
      expect(find.text('E1 Has profile'), findsNothing);
      expect(find.text('E3 Gone'), findsNothing);
    });

    testWidgets('프로젝트 투입 배정 버튼: ENG 없음', (t) async {
      void setup(FakeServer s) => s.json('GET', '/api/v1/core/projects/p1', {'id': 'p1', 'projectNo': 'PRJ-1', 'name': 'Synthetic', 'serviceType': 'PRECISE_DIAG', 'status': 'IN_PROGRESS', 'version': 1});
      await pump(t, '/projects/p1', user('정참여'), setup);
      expect(find.byKey(const ValueKey('prj-assign')), findsNothing);
    });

    testWidgets('프로젝트 투입 배정 버튼: PM 보임', (t) async {
      void setup(FakeServer s) => s.json('GET', '/api/v1/core/projects/p1', {'id': 'p1', 'projectNo': 'PRJ-1', 'name': 'Synthetic', 'serviceType': 'PRECISE_DIAG', 'status': 'IN_PROGRESS', 'version': 1});
      await pump(t, '/projects/p1', user('최책임'), setup);
      expect(find.byKey(const ValueKey('prj-assign')), findsOneWidget);
    });
  });

  group('HRQ 인력 KPI', () {
    test('승인 대기 · 90일 내 만료 · 만료 수', () {
      const today = '2026-12-04';
      final k = hrqPeopleKpi([{}, {}, {}], [
        {'status': 'PENDING', 'expires_on': '2026-12-10'},
        {'status': 'VALID', 'expires_on': '2027-01-10'},
        {'status': 'VALID', 'expires_on': '2026-11-30'},
        {'status': 'EXPIRED'},
        {'status': 'VALID', 'expires_on': '2028-01-01'},
        {'status': 'REVOKED', 'expires_on': '2026-11-01'},
      ], today);
      expect(k, (employees: 3, pending: 1, expiring: 1, expired: 2));
    });

    testWidgets('인력 화면 KPI 줄', (t) async {
      await pump(t, '/hrq/people', user('서경영'), (s) {
        s.json('GET', '/api/v1/hrq/employees', [{'id': 'x1', 'empNo': 'E1', 'name': 'A', 'status': 'ACTIVE'}]);
        s.json('GET', '/api/v1/hrq/credentials', [{'status': 'PENDING'}]);
      });
      expect(find.descendant(of: find.byKey(const ValueKey('hrq-kpis')), matching: find.text('1명')), findsOneWidget);
    });
  });

  test('dev 사용자 이름 확인(시험 전제)', () => expect(devUsers.map((u) => u.name), containsAll(['최책임', '문책임2', '정참여', '서경영', '시스템관리', '박영업', '윤재무', '한품질'])));
}
