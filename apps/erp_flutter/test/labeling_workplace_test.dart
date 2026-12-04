import 'dart:convert';

import 'package:erp_flutter/api/erp_api.dart';
import 'package:erp_flutter/app/app.dart';
import 'package:erp_flutter/app/storage.dart';
import 'package:erp_flutter/app/theme.dart';
import 'package:erp_flutter/auth/auth_state.dart';
import 'package:erp_flutter/features/hrq/standard_workplace_page.dart';
import 'package:erp_flutter/features/labeling/label_review_page.dart';
import 'package:erp_flutter/features/labeling/labeling_logic.dart';
import 'package:erp_flutter/features/labeling/labeling_page.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:provider/provider.dart';

import 'helpers.dart';

const _labeler = Session(actorId: '00000000-0000-7000-8000-000000000016', name: '강라벨', roles: ['LABELER']);
const _admin = Session(actorId: '00000000-0000-7000-8000-000000000009', name: '서경영', roles: ['ADMIN']);
const _qa = Session(actorId: '00000000-0000-7000-8000-000000000006', name: '한품질', roles: ['QA']);

Map<String, dynamic> _mine({List<dynamic> active = const []}) => {
  'active': active,
  'today': {'submitted': 2, 'activeSeconds': 600, 'recent': []},
  'breakEveryMinutes': 50,
};

const _task = {'id': 't1-0000-aaaa', 'status': 'IN_PROGRESS', 'dualLabel': false, 'slot': 1, 'guidelineVersion': 'g1.0'};

FakeServer _labelServer() {
  final s = FakeServer();
  s.json('GET', '/api/v1/aip/label-tasks/mine', _mine());
  s.json('POST', '/api/v1/aip/label-tasks:claim-next', _task);
  s.on('GET', '/api/v1/aip/label-tasks/t1-0000-aaaa/image', (_) => problem(404, 'AIP-404-001', '합성 — 원본 없음'));
  s.json('POST', '/api/v1/aip/label-tasks/t1-0000-aaaa/submission', {..._task, 'status': 'SUBMITTED'});
  return s;
}

/// 화면 하나만 providers 와 함께 띄운다(공용 shell 밖 — 이 화면의 접근성만 본다)
Future<void> _mount(
  WidgetTester t,
  FakeServer s,
  Session who,
  Widget page, {
  double textScale = 1,
  Size size = const Size(1200, 1000),
  Brightness brightness = Brightness.light,
}) async {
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
        theme: buildTheme(brightness),
        home: MediaQuery(
          data: MediaQueryData(size: size, textScaler: TextScaler.linear(textScale)),
          child: Scaffold(body: page),
        ),
      ),
    ),
  );
  await t.pumpAndSettle();
}

void main() {
  group('라벨링 로직', () {
    test('두 점으로 박스(순서 무관 · 0~1 자르기) · 너무 작은 박스는 버림 · 설명 문장', () {
      final d = LabelDraft();
      expect(d.tap(0.5, 0.4), isNull);
      expect(d.pendingCorner, isNotNull);
      final b = d.tap(0.1, 1.3)!;
      expect(b.toJson(), [0.1, 0.4, 0.5, 1.0]);
      expect(b.describe(0), '박스 1: 가로 10 % ~ 50 %, 세로 40 % ~ 100 %');
      d.tap(0.2, 0.2);
      expect(d.tap(0.205, 0.5), isNull, reason: '가로 0.5 % — 너무 작음');
      expect(d.boxes, hasLength(1));
    });

    test('제출 전 확인: 유형 · 확신도 · 균열 없음에 박스 · 균열인데 박스 없음', () {
      final d = LabelDraft();
      expect(d.problems(), hasLength(2));
      d
        ..crackType = 'NONE'
        ..confidence = 'HIGH';
      expect(d.problems(), isEmpty);
      d.boxes.add(const NormBox(0.1, 0.1, 0.3, 0.3));
      expect(d.problems().single, contains('균열 없음'));
      d.crackType = 'VERTICAL';
      expect(d.problems(), isEmpty);
      d.boxes.clear();
      expect(d.problems().single, contains('1개 이상'));
      expect(d.toJson(12)['durationSec'], 12);
    });

    test('휴식 알림 · 작업량 · 합의 문장', () {
      final t0 = DateTime(2026, 12, 3, 9);
      expect(breakDue(t0, t0.add(const Duration(minutes: 49)), 50), isFalse);
      expect(breakDue(t0, t0.add(const Duration(minutes: 50)), 50), isTrue);
      expect(breakDue(t0, t0.add(const Duration(hours: 3)), 0), isFalse, reason: '0 = 알림 끔');
      expect(workloadText({'submitted': 3, 'activeSeconds': 125}), '오늘 제출 3건 · 작업 2분');
      expect(workloadText(null), '오늘 제출 0건 · 작업 0분');
      expect(agreementText({'sameType': false, 'iou': 0.333, 'minIou': 0.5, 'agreed': false}), '유형 다름 · IoU 0.333 (기준 0.5) → 불일치');
      expect(agreementText(null), contains('비교하지 않습니다'));
    });
  });

  group('라벨링 화면', () {
    testWidgets('키보드만으로: N 과제 받기 → 사진 두 번 누름(박스) → Ctrl+Enter → 2(가로) → E(높음) → Ctrl+Enter 제출', (t) async {
      final s = _labelServer();
      var clock = DateTime(2026, 12, 3, 9);
      await _mount(t, s, _labeler, LabelingPage(now: () => clock));
      expect(find.text('오늘 제출 2건 · 작업 10분'), findsOneWidget);

      await t.sendKeyEvent(LogicalKeyboardKey.keyN);
      await t.pumpAndSettle();
      expect(s.calls('POST', '/api/v1/aip/label-tasks:claim-next'), hasLength(1));
      expect(find.text('1. 균열 위치 표시'), findsWidgets);

      final area = t.getRect(find.byKey(const ValueKey('label-image')));
      await t.tapAt(area.topLeft + Offset(area.width * 0.1, area.height * 0.2));
      await t.pump(const Duration(milliseconds: 400));
      await t.tapAt(area.topLeft + Offset(area.width * 0.5, area.height * 0.4));
      await t.pumpAndSettle();
      expect(find.textContaining('박스 1: 가로 10 % ~ 50 %'), findsWidgets);
      expect(find.byTooltip('박스 1 지우기'), findsOneWidget);

      await t.sendKeyDownEvent(LogicalKeyboardKey.controlLeft);
      await t.sendKeyEvent(LogicalKeyboardKey.enter);
      await t.sendKeyUpEvent(LogicalKeyboardKey.controlLeft);
      await t.pumpAndSettle();
      expect(find.text('가로 균열 (2)'), findsOneWidget);
      await t.sendKeyEvent(LogicalKeyboardKey.digit2);
      await t.pumpAndSettle();
      expect(find.text('높음 (E)'), findsOneWidget);
      await t.sendKeyEvent(LogicalKeyboardKey.keyE);
      await t.pumpAndSettle();
      expect(find.text('제출할 수 있습니다.'), findsOneWidget);

      clock = clock.add(const Duration(seconds: 95));
      await t.sendKeyDownEvent(LogicalKeyboardKey.controlLeft);
      await t.sendKeyEvent(LogicalKeyboardKey.enter);
      await t.sendKeyUpEvent(LogicalKeyboardKey.controlLeft);
      await t.pumpAndSettle();
      final req = s.calls('POST', '/api/v1/aip/label-tasks/t1-0000-aaaa/submission').single;
      final body = jsonDecode(req.body) as Map<String, dynamic>;
      expect(body['crackType'], 'HORIZONTAL');
      expect(body['confidence'], 'HIGH');
      expect(body['durationSec'], 95);
      final box = (body['boxes'] as List).single as List;
      expect(box[0], closeTo(0.1, 0.01));
      expect(box[1], closeTo(0.2, 0.01));
      expect(box[2], closeTo(0.5, 0.01));
      expect(box[3], closeTo(0.4, 0.01));
      expect(find.text('다음 과제 받기 (N)'), findsOneWidget, reason: '제출 뒤 처음 화면');
    });

    testWidgets('균열 없음 버튼 · 확신도 → 제출 본문에 박스 없음, 휴식 알림은 50분 뒤 보이고 "쉬었습니다" 로 사라진다', (t) async {
      final s = _labelServer();
      var clock = DateTime(2026, 12, 3, 9);
      await _mount(t, s, _labeler, LabelingPage(now: () => clock));
      expect(find.textContaining('10분 쉬고 오세요'), findsNothing);
      await t.tap(find.text('다음 과제 받기 (N)'));
      await t.pumpAndSettle();
      await t.tap(find.text('균열 없음'));
      await t.pumpAndSettle();
      await t.tap(find.text('보통 (W)'));
      await t.pumpAndSettle();
      clock = clock.add(const Duration(minutes: 51));
      await t.tap(find.text('제출 (Ctrl+Enter)'));
      await t.pumpAndSettle();
      final body = jsonDecode(s.calls('POST', '/api/v1/aip/label-tasks/t1-0000-aaaa/submission').single.body) as Map;
      expect(body['crackType'], 'NONE');
      expect(body['boxes'], isEmpty);
      expect(find.textContaining('10분 쉬고 오세요'), findsOneWidget);
      await t.tap(find.text('쉬었습니다'));
      await t.pumpAndSettle();
      expect(find.textContaining('10분 쉬고 오세요'), findsNothing);
    });

    testWidgets('한 글자 단축키 끄기(2.1.4): 끄면 N 이 아무 일도 하지 않는다', (t) async {
      final s = _labelServer();
      await _mount(t, s, _labeler, const LabelingPage());
      await t.tap(find.byType(Switch));
      await t.pumpAndSettle();
      await t.sendKeyEvent(LogicalKeyboardKey.keyN);
      await t.pumpAndSettle();
      expect(s.calls('POST', '/api/v1/aip/label-tasks:claim-next'), isEmpty);
    });

    for (final b in Brightness.values) {
      testWidgets('접근성(${b.name}): 글자 200 % · 폭 400 에서 넘침 없음 · 터치 대상 48dp · 버튼 이름 · 글자 대비', (t) async {
        final s = _labelServer();
        await _mount(t, s, _labeler, const LabelingPage(), textScale: 2, size: const Size(400, 900), brightness: b);
        expect(t.takeException(), isNull);
        await t.tap(find.text('다음 과제 받기 (N)'));
        await t.pumpAndSettle();
        expect(t.takeException(), isNull);
        await expectLater(t, meetsGuideline(androidTapTargetGuideline));
        await expectLater(t, meetsGuideline(labeledTapTargetGuideline));
        await expectLater(t, meetsGuideline(textContrastGuideline));
      });
    }
  });

  group('라벨 검수 화면', () {
    testWidgets('큐 → 열기 → 불일치 합의 문장 · 제출 선택 승인(submissionId)', (t) async {
      final s = FakeServer();
      s.json('GET', '/api/v1/aip/label-queue', [
        {
          'id': 'q1',
          'status': 'ADJUDICATION',
          'priorityScore': 4,
          'dualLabel': true,
          'assigned': 2,
          'submitted': 2,
          'needed': 2,
          'blurDone': true,
          'source': 'FEEDBACK',
        },
      ]);
      s.json('GET', '/api/v1/aip/label-queue/q1', {
        'id': 'q1',
        'status': 'ADJUDICATION',
        'dualLabel': true,
        'guidelineVersion': 'g1.0',
        'labeledBy': 'l1',
        'submissions': [
          {
            'id': 'sub-1',
            'slot': 1,
            'labelerId': 'l1',
            'crackType': 'VERTICAL',
            'confidence': 'MEDIUM',
            'boxes': [
              [0, 0, 0.5, 0.5],
            ],
            'polygons': [],
            'durationSec': 40,
          },
          {
            'id': 'sub-2',
            'slot': 2,
            'labelerId': 'l2',
            'crackType': 'MAP',
            'confidence': 'LOW',
            'boxes': [
              [0.25, 0, 0.75, 0.5],
            ],
            'polygons': [],
            'durationSec': 50,
          },
        ],
        'agreement': {'sameType': false, 'iou': 0.333, 'minIou': 0.5, 'agreed': false},
        'adjudication': null,
      });
      await _mount(t, s, _qa, const LabelReviewPage(), size: const Size(1400, 1200));
      await t.tap(find.text('열기'));
      await t.pumpAndSettle();
      expect(find.textContaining('유형 다름 · IoU 0.333'), findsOneWidget);
      expect(find.widgetWithText(FilledButton, '승인'), findsNothing, reason: '불일치는 제출을 골라야 한다');
      await t.tap(find.text('이 라벨로 승인(자리 1)'));
      await t.pumpAndSettle();
      final body = jsonDecode(s.calls('POST', '/api/v1/aip/label-queue/q1/review').single.body) as Map;
      expect(body['approved'], true);
      expect(body['submissionId'], 'sub-1');
    });
  });

  group('표준사업장 고용 지표', () {
    Map<String, dynamic> month(String ym, String overall) => {
      'yearMonth': ym,
      'headcount': 25,
      'disabledCount': 11,
      'severeCount': 6,
      'disabledRatio': 0.44,
      'severeShare': 0.5455,
      'wageChecked': 23,
      'wageMissing': 0,
      'wageBelowMinimum': overall == 'FAIL' ? 1 : 0,
      'wageExempt': 1,
      'checks': [
        {'code': 'MIN_DISABLED_COUNT', 'actual': 11, 'threshold': '10', 'status': 'PASS', 'verified': false},
        {'code': 'MIN_DISABLED_RATIO', 'actual': 0.44, 'threshold': '0.3', 'status': 'PASS', 'verified': false},
        {'code': 'MIN_SEVERE_SHARE', 'actual': 0.5455, 'threshold': '0.5', 'status': 'PASS', 'verified': false},
        {'code': 'MIN_WAGE_HOURLY', 'actual': overall == 'FAIL' ? 1 : 0, 'threshold': '10320', 'status': overall, 'verified': false},
      ],
      'overall': overall,
      'allRulesVerified': false,
    };

    FakeServer server() {
      final s = FakeServer();
      s.json('GET', '/api/v1/hrq/standard-workplace/metrics', {
        'from': '202611',
        'to': '202612',
        'months': [month('202611', 'PASS'), month('202612', 'FAIL')],
        'rules': [
          {
            'code': 'MIN_WAGE_HOURLY',
            'effectiveFrom': '2026-01-01',
            'value': '10320',
            'unit': 'KRW_HOUR',
            'verified': false,
            'sourceNote': '⚠️ 확인 필요 — 시험',
          },
        ],
      });
      s.json('GET', '/api/v1/hrq/standard-workplace/roster', {
        'yearMonth': '202612',
        'minWageHourly': 10320,
        'rows': [
          {
            'employeeId': 'e1',
            'empNo': 'E-001',
            'maskedName': '홍*동',
            'disabled': true,
            'severity': 'SEVERE',
            'hourlyWage': 10000,
            'minWageExempt': false,
            'minWageStatus': 'FAIL',
          },
        ],
      });
      return s;
    }

    testWidgets('최근 달 KPI · 판정 · ⚠️ 확인 필요 표시, 명단은 확인 대화상자 뒤에만 조회(이름 가림)', (t) async {
      final s = server();
      await _mount(t, s, _admin, const StandardWorkplacePage(), size: const Size(1400, 2400));
      expect(find.textContaining('⚠️ 확인 필요 — 요건 수치'), findsOneWidget);
      expect(find.text('2026-12 현황'), findsOneWidget);
      expect(find.text('종합 미달'), findsOneWidget);
      expect(find.text('11명 · 44.0 %'), findsOneWidget);
      expect(find.textContaining('최저임금 미만 지급 인원: 1명'), findsOneWidget);
      expect(s.calls('GET', '/api/v1/hrq/standard-workplace/roster'), isEmpty);
      await t.tap(find.text('명단').last);
      await t.pumpAndSettle();
      expect(find.textContaining('조회 기록(감사 로그)이 남습니다'), findsOneWidget);
      await t.tap(find.text('열기'));
      await t.pumpAndSettle();
      expect(s.calls('GET', '/api/v1/hrq/standard-workplace/roster').single.url.queryParameters['ym'], '202612');
      expect(find.text('홍*동'), findsOneWidget);
    });

    testWidgets('EXEC 는 명단 버튼 없음 · 글자 200 % 에서 넘침 없음', (t) async {
      final s = server();
      await _mount(
        t,
        s,
        const Session(actorId: '00000000-0000-7000-8000-000000000001', name: '김임원', roles: ['EXEC']),
        const StandardWorkplacePage(),
        textScale: 2,
        size: const Size(600, 3000),
      );
      expect(t.takeException(), isNull);
      expect(find.text('명단'), findsNothing);
    });
  });
}
