import 'dart:convert';
import 'dart:typed_data';

import 'package:erp_flutter/api/erp_api.dart';
import 'package:erp_flutter/api/http_client.dart' show Json;
import 'package:erp_flutter/app/app.dart';
import 'package:erp_flutter/app/storage.dart';
import 'package:erp_flutter/app/theme.dart';
import 'package:erp_flutter/auth/auth_state.dart';
import 'package:erp_flutter/features/hrq/disability_input_page.dart';
import 'package:erp_flutter/features/hrq/hrq_import_page.dart';
import 'package:erp_flutter/features/hrq/hrq_input_api.dart';
import 'package:erp_flutter/features/hrq/standard_workplace_page.dart';
import 'package:erp_flutter/features/hrq/wage_input_page.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:provider/provider.dart';

import 'a11y_helpers.dart';
import 'helpers.dart';

/// 묶음 Q(2026-12-03) — 장애 정보 · 월 임금 입력 · CSV 일괄 업로드 화면. 합성 데이터만.
const _admin = Session(actorId: '00000000-0000-7000-8000-000000000009', name: '서경영', roles: ['ADMIN']);
const _auditor = Session(actorId: '00000000-0000-7000-8000-000000000012', name: '감사인', roles: ['AUDITOR']);
const _exec = Session(actorId: '00000000-0000-7000-8000-000000000001', name: '김임원', roles: ['EXEC']);

const _emp = '00000000-0000-7000-8000-000000005007';

Future<void> _mount(WidgetTester t, FakeServer s, Session who, Widget page, {Size size = const Size(1400, 1600), double textScale = 1}) async {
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
        home: MediaQuery(
          data: MediaQueryData(size: size, textScaler: TextScaler.linear(textScale)),
          child: Scaffold(body: page),
        ),
      ),
    ),
  );
  await t.pumpAndSettle();
}

Json _bodyOf(FakeServer s, String method, String path) => jsonDecode(s.calls(method, path).last.body) as Json;

FakeServer _disabilityServer() {
  final s = FakeServer();
  s.json('GET', '/api/v1/hrq/disability-profiles', [
    {
      'employeeId': _emp,
      'empNo': 'SW-007',
      'maskedName': '합****7',
      'recognizedOn': '2023-06-01',
      'validTo': null,
      'active': true,
      'revision': 2,
      'hasEvidence': true,
    },
  ]);
  s.json('GET', '/api/v1/hrq/employees/$_emp/disability', {
    'profile': {
      'employeeId': _emp,
      'empNo': 'SW-007',
      'maskedName': '합****7',
      'registered': true,
      'severity': 'MILD',
      'recognizedOn': '2023-06-01',
      'validTo': null,
      'revision': 2,
      'evidenceId': 'ev-1',
      'events': [
        {'id': 'e2', 'revision': 2, 'event': 'UPDATE', 'severity': 'MILD', 'recognizedOn': '2023-06-01', 'reason': '재판정', 'source': 'MANUAL', 'recordedAt': '2026-12-01T01:00:00Z'},
        {'id': 'e1', 'revision': 1, 'event': 'REGISTER', 'severity': 'SEVERE', 'recognizedOn': '2023-06-01', 'source': 'SYSTEM', 'recordedAt': '2026-11-01T01:00:00Z'},
      ],
    },
    'evidence': [
      {'id': 'ev-1', 'fileName': '합성_증명서.pdf', 'mimeType': 'application/pdf', 'sizeBytes': 1200, 'createdAt': '2026-11-01T01:00:00Z'},
    ],
  });
  s.json('PUT', '/api/v1/hrq/employees/$_emp/disability', {'employeeId': _emp, 'revision': 3, 'event': 'UPDATE'});
  s.json('POST', '/api/v1/hrq/employees/$_emp/disability:end', {'employeeId': _emp, 'revision': 3, 'event': 'END'});
  return s;
}

void main() {
  group('입력 화면 순수 함수', () {
    test('수식 칸 줄 찾기 · 월 이동 · 연월 표시 · 시간급 · 기간 문장 · CSV 경로', () {
      expect(formulaLines('emp_no,paid_amount\nA,=1+1\nB,100\nC,"@x"\nD,-5'), [2, 4, 5]);
      expect(looksLikeFormula('정상'), isFalse);
      expect(shiftYm('202601', -1), '202512');
      expect(shiftYm('202612', 1), '202701');
      expect(ymText('202611'), '2026-11');
      expect(hourlyOf(2090000, 209), 10000);
      expect(hourlyOf(1, 0), isNull);
      expect(periodText({'recognizedOn': '2023-06-01'}), '2023-06-01 ~ 종료일 없음');
      expect(HrqInputApi.importBase('DISABILITY'), '/hrq/disability/imports');
      expect(HrqInputApi.importBase('WAGE'), '/hrq/wages/imports');
    });

    test('월 임금 입력 검사: 정수 금액 · 시간 범위 · 소수 1자리 · 인가면 근거 필수', () {
      expect(wageFormProblem(amount: 2000000, hours: 209, exempt: false), isNull);
      expect(wageFormProblem(amount: -1, hours: 209, exempt: false), contains('지급액'));
      expect(wageFormProblem(amount: 10.5, hours: 209, exempt: false), contains('지급액'));
      expect(wageFormProblem(amount: 1, hours: 0, exempt: false), contains('근로시간'));
      expect(wageFormProblem(amount: 1, hours: 745, exempt: false), contains('근로시간'));
      expect(wageFormProblem(amount: 1, hours: 20.25, exempt: false), contains('소수 1자리'));
      expect(wageFormProblem(amount: 1, hours: 20.5, exempt: true, exemptBasis: ' '), contains('인가 근거'));
      expect(wageFormProblem(amount: 1, hours: 20.5, exempt: true, exemptBasis: '인가 제1호'), isNull);
    });
  });

  group('장애 정보 입력', () {
    testWidgets('목록은 확인 뒤에만 조회 · 목록에 장애 정도 없음 · 상세에 이력 · 수정 본문에 사유 · revision', (t) async {
      final s = _disabilityServer();
      await _mount(t, s, _admin, const DisabilityInputPage());
      expect(s.calls('GET', '/api/v1/hrq/disability-profiles'), isEmpty);
      await t.tap(find.byKey(const ValueKey('disability-open-list')));
      await t.pumpAndSettle();
      await t.tap(find.text('열기'));
      await t.pumpAndSettle();
      expect(s.calls('GET', '/api/v1/hrq/disability-profiles'), hasLength(1));
      expect(find.text('SW-007'), findsOneWidget);
      expect(find.text('경증'), findsNothing, reason: '목록에는 장애 정도가 없다');
      await t.tap(find.text('상세'));
      await t.pumpAndSettle();
      expect(find.text('경증'), findsWidgets);
      expect(find.text('수정'), findsWidgets);
      expect(find.text('합성_증명서.pdf'), findsOneWidget);

      await t.tap(find.byKey(const ValueKey('disability-edit')));
      await t.pumpAndSettle();
      await t.enterText(find.byKey(const ValueKey('f-reason')), '인정 끝 날짜 반영');
      await t.enterText(find.byKey(const ValueKey('f-validTo')), '2027-05-31');
      await t.tap(find.byKey(const ValueKey('form-submit')));
      await t.pumpAndSettle();
      final b = _bodyOf(s, 'PUT', '/api/v1/hrq/employees/$_emp/disability');
      expect(b['reason'], '인정 끝 날짜 반영');
      expect(b['revision'], 2);
      expect(b['severity'], 'MILD');
      expect(b['validTo'], '2027-05-31');
      expect(b['evidenceId'], isNull, reason: '새 파일을 고르지 않으면 기존 근거 문서 유지(서버)');
    });

    testWidgets('등록: 근거 문서 체크 → 파일 업로드(multipart) 뒤 evidenceId 를 넣어 등록', (t) async {
      final s = _disabilityServer();
      s.json('GET', '/api/v1/hrq/employees', [
        {'id': _emp, 'empNo': 'SW-031', 'name': '합성직원31'},
      ]);
      s.json('POST', '/api/v1/hrq/employees/$_emp/disability/evidence', {'id': 'ev-9', 'mimeType': 'application/pdf'});
      s.json('POST', '/api/v1/hrq/employees/$_emp/disability', {'employeeId': _emp, 'revision': 1, 'event': 'REGISTER'});
      await _mount(t, s, _admin, DisabilityInputPage(pickEvidence: () async => ('합성.pdf', Uint8List.fromList(utf8.encode('%PDF-1.4 synthetic')))));
      await t.tap(find.byKey(const ValueKey('disability-register')));
      await t.pumpAndSettle();
      await t.enterText(find.byKey(const ValueKey('f-recognizedOn')), '2026-11-02');
      await t.tap(find.byKey(const ValueKey('f-attach')));
      await t.tap(find.byKey(const ValueKey('form-submit')));
      await t.pumpAndSettle();
      final up = s.calls('POST', '/api/v1/hrq/employees/$_emp/disability/evidence').single;
      expect(up.headers['Content-Type'], startsWith('multipart/form-data'));
      final b = _bodyOf(s, 'POST', '/api/v1/hrq/employees/$_emp/disability');
      expect(b['evidenceId'], 'ev-9');
      expect(b['severity'], 'SEVERE');
      expect(b['recognizedOn'], '2026-11-02');
    });

    testWidgets('AUDITOR 는 조회만(등록 · 수정 버튼 없음), EXEC 는 화면 대신 안내', (t) async {
      final s = _disabilityServer();
      await _mount(t, s, _auditor, const DisabilityInputPage());
      expect(find.byKey(const ValueKey('disability-register')), findsNothing);
      await _mount(t, FakeServer(), _exec, const DisabilityInputPage());
      expect(find.byKey(const ValueKey('role-gate-denied')), findsOneWidget);
    });

    testWidgets('접근성: 터치 대상 · 라벨 · 글자 대비 · 글자 200 % 폭 400 넘침 없음', (t) async {
      await _mount(t, _disabilityServer(), _admin, const DisabilityInputPage());
      await expectA11yGuidelines(t);
      await _mount(t, _disabilityServer(), _admin, const DisabilityInputPage(), size: const Size(400, 1600), textScale: 2);
      expect(t.takeException(), isNull);
    });
  });

  group('월 임금 입력', () {
    FakeServer server() {
      final s = FakeServer();
      s.on('GET', '/api/v1/hrq/wages', (r) => [
            {
              'employeeId': 'e1',
              'empNo': 'SW-001',
              'maskedName': '합****1',
              'yearMonth': r.url.queryParameters['ym'],
              'paidAmount': 2300000,
              'paidHours': 209,
              'hourlyWage': 11004.78,
              'minWageExempt': false,
              'revision': 1,
            },
            {'employeeId': 'e2', 'empNo': 'SW-031', 'maskedName': '합****1', 'yearMonth': r.url.queryParameters['ym'], 'minWageExempt': false},
          ]);
      s.json('POST', '/api/v1/hrq/employees/e1/wages/202611:correct', {'revision': 2});
      s.json('POST', '/api/v1/hrq/employees/e2/wages', {'revision': 1});
      return s;
    }

    testWidgets('정정: 사유 · revision · 숫자 칸 → 본문, 등록: 인가인데 근거 없으면 보내지 않음', (t) async {
      final s = server();
      await _mount(t, s, _admin, const WageInputPage(initialYm: '202611'));
      expect(s.calls('GET', '/api/v1/hrq/wages').single.url.queryParameters['ym'], '202611');
      expect(find.text('2026-11 귀속'), findsOneWidget);
      await t.tap(find.byKey(const ValueKey('wage-correct-SW-001')));
      await t.pumpAndSettle();
      await t.enterText(find.byKey(const ValueKey('f-paidAmount')), '2350000');
      await t.enterText(find.byKey(const ValueKey('f-reason')), '수당 누락분');
      await t.tap(find.byKey(const ValueKey('form-submit')));
      await t.pumpAndSettle();
      final b = _bodyOf(s, 'POST', '/api/v1/hrq/employees/e1/wages/202611:correct');
      expect(b['paidAmount'], 2350000);
      expect(b['paidHours'], 209);
      expect(b['reason'], '수당 누락분');
      expect(b['revision'], 1);

      await t.tap(find.byKey(const ValueKey('wage-register-SW-031')));
      await t.pumpAndSettle();
      await t.enterText(find.byKey(const ValueKey('f-paidAmount')), '900000');
      await t.enterText(find.byKey(const ValueKey('f-paidHours')), '100');
      await t.tap(find.byKey(const ValueKey('f-minWageExempt')));
      await t.tap(find.byKey(const ValueKey('form-submit')));
      await t.pumpAndSettle();
      expect(s.calls('POST', '/api/v1/hrq/employees/e2/wages'), isEmpty);
      expect(find.textContaining('인가 근거'), findsWidgets);
    });

    testWidgets('앞 달 버튼 → 다시 조회, AUDITOR 는 등록 · 정정 버튼 없음', (t) async {
      final s = server();
      await _mount(t, s, _auditor, const WageInputPage(initialYm: '202611'));
      expect(find.byKey(const ValueKey('wage-correct-SW-001')), findsNothing);
      await t.tap(find.byTooltip('앞 달'));
      await t.pumpAndSettle();
      expect(s.calls('GET', '/api/v1/hrq/wages').last.url.queryParameters['ym'], '202610');
    });
  });

  group('CSV 일괄 업로드', () {
    testWidgets('수식 칸 경고 · 오류 있으면 확정 불가 · 고친 파일은 확정(확인 대화상자 뒤)', (t) async {
      final s = FakeServer();
      var call = 0;
      s.on('POST', '/api/v1/hrq/wages/imports:preview', (_) {
        call++;
        return {
          'batchId': 'b$call',
          'kind': 'WAGE',
          'status': 'PREVIEW',
          'rowCount': 1,
          'okCount': call == 1 ? 0 : 1,
          'errorCount': call == 1 ? 1 : 0,
          'actions': call == 1 ? {'ERROR': 1} : {'CREATE': 1},
          'rows': [
            {
              'lineNo': 2,
              'empNo': 'SW-001',
              'key': '202611',
              'action': call == 1 ? 'ERROR' : 'CREATE',
              'summary': '',
              'errors': call == 1 ? ['paid_amount: 수식으로 읽힐 수 있는 값'] : [],
            },
          ],
        };
      });
      s.json('POST', '/api/v1/hrq/wages/imports/b2:confirm', {'batchId': 'b2', 'kind': 'WAGE', 'applied': {'CREATE': 1}});
      await _mount(t, s, _admin, HrqImportPage(initialKind: 'WAGE', pickCsv: () async => null));
      await t.enterText(find.byKey(const ValueKey('import-text')), 'emp_no,year_month,paid_amount,paid_hours\nSW-001,202611,=1+1,209');
      await t.pump();
      expect(find.textContaining('수식처럼 보이는 칸이 있는 줄: 2'), findsOneWidget);
      await t.tap(find.byKey(const ValueKey('import-preview')));
      await t.pumpAndSettle();
      expect(_bodyOf(s, 'POST', '/api/v1/hrq/wages/imports:preview')['csv'], contains('=1+1'));
      expect(t.widget<FilledButton>(find.byKey(const ValueKey('import-confirm'))).onPressed, isNull);
      expect(find.textContaining('수식으로 읽힐 수 있는 값'), findsOneWidget);

      await t.enterText(find.byKey(const ValueKey('import-text')), 'emp_no,year_month,paid_amount,paid_hours\nSW-001,202611,2300000,209');
      await t.tap(find.byKey(const ValueKey('import-preview')));
      await t.pumpAndSettle();
      expect(t.widget<FilledButton>(find.byKey(const ValueKey('import-confirm'))).onPressed, isNotNull);
      await t.tap(find.byKey(const ValueKey('import-confirm')));
      await t.pumpAndSettle();
      expect(s.calls('POST', '/api/v1/hrq/wages/imports/b2:confirm'), isEmpty, reason: '확인 대화상자 전');
      await t.tap(find.text('확정').last);
      await t.pumpAndSettle();
      expect(s.calls('POST', '/api/v1/hrq/wages/imports/b2:confirm'), hasLength(1));
      expect(find.textContaining('확정 — 새로 등록 1행'), findsOneWidget);
    });

    testWidgets('장애 정보 종류: 파일 고르기 → 글 칸 채움 · 미리보기 경로 · AUDITOR 는 안내만', (t) async {
      final s = FakeServer();
      s.json('POST', '/api/v1/hrq/disability/imports:preview', {
        'batchId': 'd1',
        'kind': 'DISABILITY',
        'status': 'PREVIEW',
        'rowCount': 1,
        'okCount': 1,
        'errorCount': 0,
        'actions': {'REGISTER': 1},
        'rows': [
          {'lineNo': 2, 'empNo': 'SW-031', 'key': '2026-11-02', 'action': 'REGISTER', 'summary': '인정 2026-11-02 ~ 종료일 없음', 'errors': []},
        ],
      });
      await _mount(t, s, _admin, HrqImportPage(
        initialKind: 'DISABILITY',
        pickCsv: () async => ('d.csv', Uint8List.fromList([0xEF, 0xBB, 0xBF, ...utf8.encode('emp_no,severity,recognized_on\nSW-031,MILD,2026-11-02\n')])),
      ));
      await t.tap(find.byKey(const ValueKey('import-pick')));
      await t.pumpAndSettle();
      expect(t.widget<TextField>(find.byKey(const ValueKey('import-text'))).controller!.text, startsWith('emp_no,severity'));
      await t.tap(find.byKey(const ValueKey('import-preview')));
      await t.pumpAndSettle();
      expect(s.calls('POST', '/api/v1/hrq/disability/imports:preview'), hasLength(1));
      expect(find.text('인정 2026-11-02 ~ 종료일 없음'), findsOneWidget);
      await expectA11yGuidelines(t);
      await _mount(t, FakeServer(), _auditor, const HrqImportPage());
      expect(find.byKey(const ValueKey('role-gate-denied')), findsOneWidget);
    });
  });

  group('표준사업장 대시보드 → 입력 화면', () {
    FakeServer server() => FakeServer()
      ..json('GET', '/api/v1/hrq/standard-workplace/metrics', {
        'months': [
          {
            'yearMonth': '202612',
            'checks': [],
            'overall': 'PASS',
            'allRulesVerified': true,
            'headcount': 25,
            'disabledCount': 11,
            'severeCount': 6,
            'disabledRatio': 0.44,
            'severeShare': 0.24,
            'wageBelowMinimum': 0,
            'wageMissing': 0,
          },
        ],
        'rules': [],
      });

    testWidgets('ADMIN 은 장애 정보 · 월 임금 · CSV 버튼, AUDITOR 는 조회 화면 두 개, EXEC 는 없음', (t) async {
      await _mount(t, server(), _admin, const StandardWorkplacePage());
      expect(find.byKey(const ValueKey('sw-go-disability')), findsOneWidget);
      expect(find.byKey(const ValueKey('sw-go-wages')), findsOneWidget);
      expect(find.byKey(const ValueKey('sw-go-imports')), findsOneWidget);
      await _mount(t, server(), _auditor, const StandardWorkplacePage());
      expect(find.byKey(const ValueKey('sw-go-wages')), findsOneWidget);
      expect(find.byKey(const ValueKey('sw-go-imports')), findsNothing);
      await _mount(t, server(), _exec, const StandardWorkplacePage());
      expect(find.byKey(const ValueKey('sw-go-disability')), findsNothing);
    });
  });
}
