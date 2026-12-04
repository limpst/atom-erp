import 'dart:convert';

import 'package:erp_flutter/app/app.dart';
import 'package:erp_flutter/app/storage.dart';
import 'package:erp_flutter/auth/auth_state.dart';
import 'package:erp_flutter/auth/dev_users.dart';
import 'package:erp_flutter/features/qar/ai_review_page.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

import 'helpers.dart';

/// 점검 도래 자동 영업(SAL V0062) · 보고서 AI 검토 결과(QAR V0063) 화면 — 가짜 서버, 합성 데이터만
Future<FakeServer> pumpWith(WidgetTester t, String route, String role, void Function(FakeServer s) setup,
    {Size size = const Size(1400, 1600)}) async {
  t.view.physicalSize = size;
  t.view.devicePixelRatio = 1;
  addTearDown(t.view.reset);
  final s = FakeServer();
  setup(s);
  final st = MemoryStore();
  st.data[AuthState.devKey] = jsonEncode(Session.fromDev(devUsers.firstWhere((u) => u.roles.contains(role))).toJson());
  final deps = AppDeps.create(store: st, client: s.api(), mode: AuthMode.dev);
  await deps.init();
  await t.pumpWidget(ErpApp(deps: deps, initialRoute: route));
  await t.pumpAndSettle();
  return s;
}

const _autoOpp = {
  'id': 'o1', 'oppNo': 'OPP-2041-0001', 'source': 'DUE_SOON', 'stage': 'LEAD', 'autoLead': true, 'version': 0,
  'title': '점검 도래 자동 등록: (합성) 한빛타워 본동 정밀안전점검 (2041-03-01)', 'dueInspectionType': 'DETAILED',
  'dueDate': '2041-03-01', 'clientId': 'c1',
};
const _manualOpp = {'id': 'o2', 'oppNo': 'OPP-2041-0002', 'source': 'INQUIRY', 'stage': 'LEAD', 'autoLead': false, 'version': 0, 'title': '(합성) 문의 기회'};
const _evidence = {
  'opportunityId': 'o1', 'origin': 'CREATED', 'inspectionType': 'DETAILED', 'dueDate': '2041-03-01', 'daysLeftAtRegistration': 60,
  'lastInspectedOn': '2038-03-01', 'lastInspectionType': 'DETAILED', 'grade': 'B', 'cycleMonths': 36, 'lawCode': 'SITBEOP',
  'facilityClass': 'CLASS2', 'ruleCode': 'SITBEOP-CLASS2-DET-B-v2018', 'atomPerformedCount': 1, 'pastContracts': 0,
  'relation': 'REPEAT', 'lookaheadMonths': 6, 'idempotencyKey': 'b1:DETAILED:2041-03-01',
  'reason': '정밀안전점검 도래 2041-03-01 (D-60) — 마지막 점검 2038-03-01(정밀안전점검) · 안전등급 B · 주기 36개월',
};

void dueLeadServer(FakeServer s) {
  s.json('GET', '/api/v1/sal/due-auto-lead/settings', {
    'enabled': true, 'lookaheadMonths': 6, 'inspectionTypes': ['DETAILED', 'PRECISION_DIAG'],
    'availableInspectionTypes': ['REGULAR', 'DETAILED', 'PRECISION_DIAG', 'BMA_CHECK'], 'version': 3,
  });
  s.on('GET', '/api/v1/sal/opportunities', (r) => {
        'content': r.url.queryParameters['autoLead'] == 'true' ? [_autoOpp] : [_autoOpp, _manualOpp],
        'page': 0, 'size': 200, 'totalElements': 2, 'totalPages': 1,
      });
  s.json('GET', '/api/v1/sal/opportunities/o1/due-evidence', _evidence);
  s.json('POST', '/api/v1/sal/due-auto-lead:preview', {
    'dryRun': true, 'enabled': true, 'windowFrom': '2041-01-01', 'windowTo': '2041-07-01', 'lookaheadMonths': 6,
    'candidates': 2, 'created': 1, 'enriched': 0, 'skippedOpen': 1, 'skippedContracted': 0, 'skippedDuplicate': 0,
    'items': [
      {'decision': 'CREATE', 'buildingName': '(합성) 새 청사 본동', 'inspectionType': 'DETAILED', 'dueDate': '2041-04-01', 'daysLeft': 90, 'grade': 'C', 'relation': 'NEW', 'reason': '정밀안전점검 도래 2041-04-01 (D-90)'},
      {'decision': 'SKIP_OPEN', 'buildingName': '(합성) 진행 청사', 'inspectionType': 'DETAILED', 'dueDate': '2041-05-01', 'daysLeft': 120, 'grade': 'B', 'relation': 'REPEAT', 'oppNo': 'OPP-2041-0009', 'reason': '진행 중'},
    ],
  });
}

const _board = {
  'reviewId': 'rv1', 'reviewStatus': 'QA_REVIEWING', 'reviewVersion': 4, 'roundId': 'rd1', 'roundNo': 1, 'currentRound': true,
  'aiStatus': 'DONE', 'aiEnabled': true, 'canDecide': true, 'canRerun': true, 'activeJob': false,
  'summary': {
    'total': 2, 'open': 1, 'adopted': 1, 'dismissed': 0,
    'bySeverity': {'CRITICAL': 0, 'MAJOR': 1, 'MINOR': 1, 'INFO': 0},
    'hiddenByGuard': {'QUOTE_NOT_FOUND': 1},
  },
  'jobs': [
    {'id': 'j1', 'status': 'DONE', 'requestedBy': 'AUTO', 'createdAt': '2041-01-01T00:00:00Z', 'findingCount': 3},
  ],
  'findings': [
    {
      'id': 'f1', 'category': 'NUM_MISMATCH', 'severitySuggested': 'MAJOR', 'status': 'OPEN', 'model': 'gemma-synthetic',
      'statement': '본문 결함 수와 물량표 1F 기둥 수가 다름',
      'citations': [
        {'kind': 'report', 'blockId': 'b1', 'quote': '결함 4건을 조사', 'sectionKey': 'ch7.opinion', 'sectionTitle': '종합 의견',
         'blockText': '이번 점검에서 결함 4건을 조사하였다. 상태평가 결과는 위 표와 같다.', 'matchStart': 8, 'matchEnd': 17},
        {'kind': 'data', 'ref': 'quantityTable[0].count', 'claimed': '2', 'actual': '2', 'matches': true},
      ],
      'notes': [],
    },
    {
      'id': 'f2', 'category': 'MISSING_EVIDENCE', 'severitySuggested': 'MINOR', 'status': 'ADOPTED', 'model': 'gemma-synthetic',
      'statement': '등급 근거 문장에 결함 번호가 없음', 'adoptedCommentId': 'cm1',
      'citations': [
        {'kind': 'report', 'blockId': 'b2', 'quote': '등급은 C', 'sectionKey': 'ch6.grade', 'blockText': null},
      ],
      'notes': [
        {'id': 'n1', 'body': '부록 결함 번호를 본문에 넣음', 'createdAt': '2041-01-02T00:00:00Z'},
      ],
    },
  ],
};

void main() {
  group('점검 도래 자동 영업', () {
    testWidgets('화면: 설정 · 미리보기 판정 표 · 자동 등록 기회 · 근거 대화상자', (t) async {
      final s = await pumpWith(t, '/sal/due-leads', 'SALES', dueLeadServer);
      expect(find.text('점검 도래 자동 영업'), findsWidgets);
      expect(find.text('켜짐'), findsOneWidget);
      expect(find.text('6개월'), findsOneWidget);
      expect(find.text('OPP-2041-0001'), findsOneWidget);
      expect(find.text('OPP-2041-0002'), findsNothing, reason: 'autoLead=true 로 조회');
      // 머리글 "내 할 일" 배지도 SALES 출처(점검 도래 자동 리드, stage=LEAD)로 같은 API 를 부른다(묶음 W) → 화면 호출만 본다
      expect(s.calls('GET', '/api/v1/sal/opportunities').where((r) => r.url.queryParameters['stage'] == null).single.url.queryParameters['autoLead'], 'true');
      // SALES 는 설정 변경 버튼 없음(EXEC · SYSADMIN 만)
      expect(find.byKey(const ValueKey('due-lead-settings')), findsNothing);

      await t.tap(find.byKey(const ValueKey('due-lead-preview')));
      await t.pumpAndSettle();
      expect(s.calls('POST', '/api/v1/sal/due-auto-lead:preview'), hasLength(1));
      expect(find.text('(합성) 새 청사 본동'), findsOneWidget);
      expect(find.text('등록'), findsWidgets);
      expect(find.text('진행 중 기회 있음'), findsWidgets);

      await t.tap(find.text('근거').first);
      await t.pumpAndSettle();
      expect(find.text('점검 도래 자동 등록 근거'), findsOneWidget);
      expect(find.textContaining('마지막 점검 2038-03-01'), findsOneWidget);
      expect(find.text('36개월 · SITBEOP CLASS2 SITBEOP-CLASS2-DET-B-v2018'), findsOneWidget);
      expect(find.text('재영업(자사 실적 있음)'), findsWidgets); // 근거 대화상자 + 미리보기 표
    });

    testWidgets('설정 변경(EXEC): If-Match 와 함께 PUT', (t) async {
      final s = await pumpWith(t, '/sal/due-leads', 'EXEC', (s) {
        dueLeadServer(s);
        s.on('PUT', '/api/v1/sal/due-auto-lead/settings', (r) => {...jsonDecode(r.body) as Map<String, dynamic>, 'version': 4});
      });
      await t.tap(find.byKey(const ValueKey('due-lead-settings')));
      await t.pumpAndSettle();
      await t.tap(find.byKey(const ValueKey('f-enabled')));
      await t.pumpAndSettle();
      await t.tap(find.byKey(const ValueKey('form-submit')));
      await t.pumpAndSettle();
      final put = s.calls('PUT', '/api/v1/sal/due-auto-lead/settings').single;
      expect(put.headers['If-Match'], '"v3"');
      final body = jsonDecode(put.body) as Map<String, dynamic>;
      expect(body['enabled'], false);
      expect(body['lookaheadMonths'], 6);
      expect(body['inspectionTypes'], ['DETAILED', 'PRECISION_DIAG']);
    });

    testWidgets('파이프라인 보드: 출처 표시 · "자동 등록만" 필터', (t) async {
      await pumpWith(t, '/sal/pipeline', 'SALES', dueLeadServer);
      expect(find.text('점검 도래 자동 등록'), findsWidgets); // 배지 + 탭 이름
      expect(find.text('OPP-2041-0002'), findsOneWidget);
      await t.tap(find.byKey(const ValueKey('board-auto-only')));
      await t.pumpAndSettle();
      expect(find.text('OPP-2041-0002'), findsNothing);
      expect(find.text('OPP-2041-0001'), findsOneWidget);
    });
  });

  group('AI 검토 결과', () {
    test('인용 강조 범위: 앞뒤 글자 · 말줄임 · 위치 없음', () {
      final w = citationWindow('가나다라마바사', 2, 4, around: 1)!;
      expect(w.before, '…나');
      expect(w.hit, '다라');
      expect(w.after, '마…');
      expect(citationWindow('abc', null, null), isNull);
      expect(citationWindow('abc', 2, 9), isNull);
    });

    testWidgets('화면: 요약 · 지적 카드 · 인용 강조 · 데이터 인용 · 조치 메모 · 기각 · 다시 검토', (t) async {
      final s = await pumpWith(t, '/qar/rounds/rd1/ai-review', 'QA', (s) {
        s.json('GET', '/api/v1/qar/rounds/rd1/ai-review', _board);
        s.json('POST', '/api/v1/qar/ai-findings/f1/decision', {'id': 'f1', 'decision': 'DISMISSED'});
        s.json('POST', '/api/v1/qar/ai-findings/f1/notes', {'id': 'n2', 'findingId': 'f1', 'body': 'x'});
        s.json('POST', '/api/v1/qar/rounds/rd1/ai-rerun', {'id': 'j2', 'status': 'QUEUED'});
      });
      expect(find.text('AI 검토 결과 — 라운드 1'), findsOneWidget);
      expect(find.text('본문 결함 수와 물량표 1F 기둥 수가 다름'), findsOneWidget);
      expect(find.text('수치 불일치(물량표 · 본문)'), findsOneWidget);
      expect(find.textContaining('인용문이 원문에 없음 1'), findsOneWidget);
      // 인용 강조: 일치 위치가 있는 블록은 원문 + 강조, 없는 블록은 인용문만 + 안내
      final hl = find.byKey(const ValueKey('cite-hl'));
      expect(hl, findsNWidgets(2));
      final rich = t.widget<Text>(hl.first).textSpan! as TextSpan;
      expect(rich.toPlainText(), '이번 점검에서 결함 4건을 조사하였다. 상태평가 결과는 위 표와 같다.');
      final hit = (rich.children![1] as TextSpan);
      expect(hit.text, '결함 4건을 조사');
      expect(hit.style?.fontWeight, FontWeight.bold);
      expect(find.textContaining('원문에서 같은 글자를 찾지 못했습니다'), findsOneWidget);
      expect(find.text('값 일치'), findsOneWidget);
      expect(find.textContaining('부록 결함 번호를 본문에 넣음'), findsOneWidget);
      // 결정 버튼은 미결정 지적에만
      expect(find.byKey(const ValueKey('adopt-f1')), findsOneWidget);
      expect(find.byKey(const ValueKey('adopt-f2')), findsNothing);

      // 심각도 필터: 경미만 → f1 숨김
      await t.tap(find.byKey(const ValueKey('sev-MINOR')));
      await t.pumpAndSettle();
      expect(find.text('본문 결함 수와 물량표 1F 기둥 수가 다름'), findsNothing);
      await t.tap(find.byKey(const ValueKey('sev-MINOR')));
      await t.pumpAndSettle();

      // 조치 메모
      await t.tap(find.byKey(const ValueKey('note-f1')));
      await t.pumpAndSettle();
      await t.enterText(find.byKey(const ValueKey('f-body')), '물량표 1F 기둥 수를 다시 셌음');
      await t.tap(find.byKey(const ValueKey('form-submit')));
      await t.pumpAndSettle();
      expect(jsonDecode(s.calls('POST', '/api/v1/qar/ai-findings/f1/notes').single.body), {'body': '물량표 1F 기둥 수를 다시 셌음'});

      // 기각(사유 기본 = 오탐)
      await t.tap(find.byKey(const ValueKey('dismiss-f1')));
      await t.pumpAndSettle();
      await t.tap(find.byKey(const ValueKey('form-submit')));
      await t.pumpAndSettle();
      expect(jsonDecode(s.calls('POST', '/api/v1/qar/ai-findings/f1/decision').single.body),
          {'decision': 'DISMISSED', 'reason': 'FALSE_POSITIVE'});

      // 다시 검토 요청
      await t.tap(find.byKey(const ValueKey('ai-rerun')));
      await t.pumpAndSettle();
      await t.enterText(find.byKey(const ValueKey('f-reason')), '종합 의견 수치 보완 후 재확인');
      await t.tap(find.byKey(const ValueKey('form-submit')));
      await t.pumpAndSettle();
      expect(jsonDecode(s.calls('POST', '/api/v1/qar/rounds/rd1/ai-rerun').single.body), {'reason': '종합 의견 수치 보완 후 재확인'});
      expect(t.takeException(), isNull);
    });

    testWidgets('좁은 화면(420px)에서도 넘침 없이 그려진다', (t) async {
      await pumpWith(t, '/qar/rounds/rd1/ai-review', 'QA', (s) => s.json('GET', '/api/v1/qar/rounds/rd1/ai-review', _board),
          size: const Size(420, 1600));
      expect(t.takeException(), isNull);
      expect(find.text('본문 결함 수와 물량표 1F 기둥 수가 다름'), findsOneWidget);
    });
  });
}
