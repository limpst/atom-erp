import 'dart:convert';

import 'package:erp_flutter/app/app.dart';
import 'package:erp_flutter/app/storage.dart';
import 'package:erp_flutter/auth/auth_state.dart';
import 'package:erp_flutter/auth/dev_users.dart';
import 'package:erp_flutter/features/admin/admin_pages.dart';
import 'package:erp_flutter/features/fcd/fcd_pages.dart';
import 'package:erp_flutter/widgets/csv_export.dart';
import 'package:erp_flutter/widgets/role_gate.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

import 'helpers.dart';

/// erp-web 대조표(docs/ERP_WEB_TO_FLUTTER.md)에서 채운 작은 항목들 — 합성 데이터만
DevUser user(String name) => devUsers.firstWhere((u) => u.name == name);

Future<FakeServer> pump(WidgetTester t, String route, DevUser u, void Function(FakeServer s) setup) async {
  t.view.physicalSize = const Size(1400, 1000);
  t.view.devicePixelRatio = 1;
  addTearDown(t.view.reset);
  final s = FakeServer();
  setup(s);
  final st = MemoryStore()..data[AuthState.devKey] = jsonEncode(Session.fromDev(u).toJson());
  final deps = AppDeps.create(store: st, client: s.api(), mode: AuthMode.dev);
  await deps.init();
  await t.pumpWidget(ErpApp(deps: deps, initialRoute: route));
  await t.pumpAndSettle();
  return s;
}

TextButton textButton(WidgetTester t, String key) => t.widget<TextButton>(find.byKey(ValueKey(key)));

void main() {
  group('CSV 내보내기(공용)', () {
    test('따옴표 · 쉼표 · 줄바꿈 감싸기, formula injection 방지, CRLF', () {
      final csv = toCsv(['a', 'b'], [
        ['x,y', 'he said "hi"'],
        ['=SUM(A1)', '+1'],
        ['-2', '@cmd'],
        [null, 3],
      ]);
      expect(csv.split('\r\n'), [
        'a,b',
        '"x,y","he said ""hi"""',
        "'=SUM(A1),'+1",
        "'-2,'@cmd",
        ',3',
        '',
      ]);
    });

    test('UTF-8 BOM 을 붙인다(Excel 한글)', () {
      final b = csvBytes('가');
      expect(b.sublist(0, 3), [0xEF, 0xBB, 0xBF]);
      expect(utf8.decode(b.sublist(3)), '가');
    });

    test('FCD 가져오기 목록 행', () {
      final row = fcdImportCsvRow({'id': 'b1', 'filename': '(합성) 2026-11.xlsx', 'status': 'COMMITTED', 'rows_total': 10, 'rows_error': 0});
      expect(row.length, fcdImportCsvHeader.length);
      expect(row[1], '(합성) 2026-11.xlsx');
    });
  });

  group('4-eyes · 역할 판정', () {
    test('selfApprovalBlock: 작성자 · 상신자 중 하나가 나면 사유', () {
      expect(selfApprovalBlock('me', ['other', 'me'], 'CST-01'), 'CST-01');
      expect(selfApprovalBlock('me', ['other', null], 'CST-01'), isNull);
      expect(selfApprovalBlock('', [''], 'x'), isNull, reason: '로그인 전(빈 ID)은 막지 않는다 — 서버가 판정');
    });

    test('요율 종료(retire): 승인됨 + 종료일 없음 또는 오늘 뒤', () {
      expect(rateCanRetire({'status': 'APPROVED', 'validTo': null}, '2026-12-03'), isTrue);
      expect(rateCanRetire({'status': 'APPROVED', 'validTo': '2027-01-01'}, '2026-12-03'), isTrue);
      expect(rateCanRetire({'status': 'APPROVED', 'validTo': '2026-12-03'}, '2026-12-03'), isFalse);
      expect(rateCanRetire({'status': 'DRAFT', 'validTo': null}, '2026-12-03'), isFalse);
    });
  });

  group('표준 노임 단가(관리)', () {
    final admin = user('서경영'), exec = user('김임원'), eng = user('정참여');
    void rates(FakeServer s) => s.json('GET', '/api/v1/cst/rates', [
          {'id': 'r1', 'rateKind': 'STD_LABOR', 'keyCode': 'INTER', 'value': 250000, 'validFrom': '2026-01-01', 'validTo': null,
            'status': 'DRAFT', 'sourceRef': '⚠️ 예시', 'createdBy': exec.id, 'version': 0},
          {'id': 'r2', 'rateKind': 'STD_LABOR', 'keyCode': 'HIGH', 'value': 300000, 'validFrom': '2026-01-01', 'validTo': null,
            'status': 'DRAFT', 'sourceRef': '⚠️ 예시', 'createdBy': admin.id, 'version': 0},
        ]);

    testWidgets('EXEC: 본인이 등록한 초안은 승인 비활성(4-eyes), 남의 초안은 승인 가능 · 수정 버튼 없음', (t) async {
      await pump(t, '/admin/labor-rates', exec, rates);
      expect(textButton(t, 'rate-approve-r1').onPressed, isNull);
      expect(textButton(t, 'rate-approve-r2').onPressed, isNotNull);
      expect(find.byKey(const ValueKey('rate-edit-r2')), findsNothing);
    });

    testWidgets('ADMIN: 승인 버튼 없음(EXEC 만), 초안 수정 가능', (t) async {
      await pump(t, '/admin/labor-rates', admin, rates);
      expect(find.byKey(const ValueKey('rate-approve-r1')), findsNothing);
      expect(find.byKey(const ValueKey('rate-edit-r1')), findsOneWidget);
    });

    testWidgets('ENG: 화면 대신 역할 안내(서버 호출 없음)', (t) async {
      final s = await pump(t, '/admin/labor-rates', eng, rates);
      expect(find.byKey(const ValueKey('role-gate-denied')), findsOneWidget);
      expect(s.calls('GET', '/api/v1/cst/rates'), isEmpty);
    });
  });

  group('프로젝트', () {
    void projects(FakeServer s) {
      s.json('GET', '/api/v1/core/projects', [
        {'id': 'p1', 'projectNo': 'PRJ-2026-0001', 'name': '(합성) 가 프로젝트', 'serviceType': 'PRECISE_INSP', 'clientId': 'c1', 'status': 'IN_PROGRESS', 'version': 1},
      ]);
      s.json('GET', '/api/v1/core/projects/p1',
          {'id': 'p1', 'projectNo': 'PRJ-2026-0001', 'name': '(합성) 가 프로젝트', 'serviceType': 'PRECISE_INSP', 'clientId': 'c1', 'status': 'IN_PROGRESS', 'version': 1});
    }

    testWidgets('새 프로젝트 버튼: PM 은 보이고 ENG 는 없음(erp-web 과 같음)', (t) async {
      await pump(t, '/projects', user('최책임'), projects);
      expect(find.text('새 프로젝트'), findsOneWidget);
    });

    testWidgets('새 프로젝트 버튼: ENG 는 없음', (t) async {
      await pump(t, '/projects', user('정참여'), projects);
      expect(find.text('새 프로젝트'), findsNothing);
    });

    testWidgets('실행예산 승인: 상신자 본인은 비활성(CST-01), 다른 결재자는 가능', (t) async {
      final both = user('겸직책임'); // PM · ENG · EXEC 겸직
      void budget(FakeServer s) {
        projects(s);
        s.json('GET', '/api/v1/cst/projects/p1/budget-revisions', [
          {'id': 'b1', 'revNo': 1, 'status': 'SUBMITTED', 'bacKrw': 1000000, 'createdBy': user('최책임').id, 'submittedBy': both.id, 'version': 2, 'wbs': []},
          {'id': 'b2', 'revNo': 2, 'status': 'SUBMITTED', 'bacKrw': 2000000, 'createdBy': user('최책임').id, 'submittedBy': user('최책임').id, 'version': 1, 'wbs': []},
        ]);
      }

      await pump(t, '/projects/p1', both, budget);
      await t.tap(find.text('실행예산'));
      await t.pumpAndSettle();
      expect(t.widget<FilledButton>(find.byKey(const ValueKey('budget-approve-b1'))).onPressed, isNull);
      expect(t.widget<FilledButton>(find.byKey(const ValueKey('budget-approve-b2'))).onPressed, isNotNull);
    });
  });

  testWidgets('원가 대사 상세: 서버 키 hrqMandays · cstMandays 를 표에 보인다(이전에는 빈 칸)', (t) async {
    await pump(t, '/cst/periods', user('서경영'), (s) {
      s.json('GET', '/api/v1/cst/periods', [
        {'period_ym': '202611', 'status': 'OPEN', 'recon_status': 'MISMATCH', 'hrq_total_mandays': 12.5, 'cst_total_mandays': 11, 'diff_mandays': 1.5},
      ]);
      s.json('GET', '/api/v1/cst/periods/202611/reconciliations', [
        {
          'status': 'MISMATCH', 'hrq_total_mandays': 12.5, 'cst_total_mandays': 11, 'diff_mandays': 1.5,
          'detail': {
            'diffs': [
              {'projectId': 'p1', 'employeeId': 'e1', 'grade': 'INTER', 'workType': 'FIELD', 'hrqMandays': 7.25, 'cstMandays': 5.75, 'diff': 1.5}
            ]
          },
        },
      ]);
    });
    await t.tap(find.text('2026-11').first);
    await t.pumpAndSettle();
    expect(find.text('7.25'), findsOneWidget);
    expect(find.text('5.75'), findsOneWidget);
  });
}
