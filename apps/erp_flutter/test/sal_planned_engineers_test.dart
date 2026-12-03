import 'dart:convert';

import 'package:erp_flutter/app/app.dart';
import 'package:erp_flutter/app/storage.dart';
import 'package:erp_flutter/auth/auth_state.dart';
import 'package:erp_flutter/auth/dev_users.dart';
import 'package:erp_flutter/features/sal/planned_engineers.dart';
import 'package:erp_flutter/widgets/common.dart' show Tone;
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:material_ui/material_ui.dart';

import 'helpers.dart';

/// 묶음 O — SAL 제안 기술자 · 충돌 미리보기 · 서명 409 위반 목록(가짜 서버, 합성 데이터만)
Future<FakeServer> pumpAs(WidgetTester t, String role, void Function(FakeServer s) setup) async {
  t.view.physicalSize = const Size(1600, 2600);
  t.view.devicePixelRatio = 1;
  addTearDown(t.view.reset);
  final s = FakeServer();
  setup(s);
  final st = MemoryStore();
  st.data[AuthState.devKey] = jsonEncode(Session.fromDev(devUsers.firstWhere((u) => u.roles.contains(role))).toJson());
  final deps = AppDeps.create(store: st, client: s.api(), mode: AuthMode.dev);
  await deps.init();
  await t.pumpWidget(ErpApp(deps: deps, initialRoute: '/sal/estimates?opp=o1'));
  await t.pumpAndSettle();
  return s;
}

const _opp = {
  'id': 'o1', 'oppNo': 'OPP-2041-0011', 'source': 'INQUIRY', 'stage': 'WON', 'version': 5, 'title': '(합성) 한빛타워 정밀안전진단',
  'serviceType': 'PRECISE_DIAG',
};

const _plan = {
  'opportunityId': 'o1', 'stage': 'WON', 'locked': false, 'version': 1,
  'engineers': [
    {'seq': 1, 'employeeId': 'e1', 'empNo': 'D-004', 'employeeName': '(합성) 최책임', 'role': 'RESPONSIBLE', 'grade': 'ADVANCED', 'ratio': 0.5, 'fromDate': null, 'toDate': null, 'note': null},
    {'seq': 2, 'employeeId': 'e2', 'empNo': 'D-005', 'employeeName': '(합성) 정참여', 'role': 'PARTICIPANT', 'grade': 'INTERMEDIATE', 'ratio': 1.0, 'fromDate': '2041-03-02', 'toDate': '2041-04-30', 'note': '합성'},
  ],
};

void baseServer(FakeServer s) {
  s.on('GET', '/api/v1/sal/opportunities', (_) => {'content': [_opp], 'page': 0, 'size': 100, 'totalElements': 1, 'totalPages': 1});
  s.json('GET', '/api/v1/sal/opportunities/o1/planned-engineers', _plan);
  s.json('GET', '/api/v1/sal/opportunities/o1/estimates', [
    {'id': 'est1', 'estimateNo': 'EST-2041-0011', 'versionNo': 1, 'status': 'ACCEPTED', 'offerAmount': 36713000},
  ]);
  s.json('GET', '/api/v1/sal/planned-engineers/candidates', [
    {'employeeId': 'e1', 'empNo': 'D-004', 'name': '(합성) 최책임', 'hrqGrade': 'SENIOR', 'grade': 'ADVANCED'},
    {'employeeId': 'e3', 'empNo': 'D-010', 'name': '(합성) 문책임', 'hrqGrade': 'MASTER', 'grade': 'SPECIAL'},
  ]);
}

http.Response problemWith(int status, String code, String detail, Map<String, dynamic> extra) => http.Response.bytes(
      utf8.encode(jsonEncode({'type': 'about:blank', 'title': 'Conflict', 'status': status, 'code': code, 'detail': detail, ...extra})),
      status,
      headers: {'content-type': 'application/problem+json'},
    );

void main() {
  test('규칙 코드 · 강도 · 차단 제목', () {
    expect(feasibilityCodeText('R-RESIGNED'), '퇴사(예정)');
    expect(feasibilityCodeText('R-CONC-03'), '동시 수행 한도(R-CONC-03)');
    expect(feasibilityCodeText('R-NEW'), 'R-NEW');
    expect(severityTone('HARD'), Tone.danger);
    expect(severityTone('SOFT'), Tone.warn);
    expect(signBlockTitle('SAL-409-020'), contains('여력 부족'));
    expect(signBlockTitle('SAL-409-003'), contains('HARD'));
  });

  testWidgets('제안 기술자 표 · 충돌 미리보기(HARD/SOFT 배지 · 막힘 안내)', (t) async {
    final s = await pumpAs(t, 'SALES', (s) {
      baseServer(s);
      s.json('GET', '/api/v1/sal/opportunities/o1/planned-engineers/feasibility', {
        'ok': false, 'blocking': true, 'blockCode': 'SAL-409-003', 'from': '2041-03-02', 'to': '2041-06-30', 'blockOnShortage': true,
        'conflicts': [
          {'code': 'R-RESIGNED', 'severity': 'HARD', 'employeeId': 'e2', 'grade': 'INTER', 'reason': '퇴사(예정)일 2041-04-15 이후 기간에 투입 불가'},
        ],
        'warnings': [
          {'code': 'R-LOAD-100', 'severity': 'SOFT', 'employeeId': 'e1', 'grade': 'SENIOR', 'reason': '일자별 투입률 합 최대 120% > 100%'},
        ],
      });
    });
    expect(find.text('제안 기술자 (BR-SAL-011)'), findsOneWidget);
    expect(find.text('D-004 (합성) 최책임'), findsOneWidget);
    expect(find.text('책임기술자'), findsOneWidget);
    expect(find.text('고급'), findsOneWidget);
    expect(find.text('50%'), findsOneWidget);
    expect(find.text('계약 기간'), findsOneWidget);
    expect(find.text('2041-03-02 ~ 2041-04-30'), findsOneWidget);

    await t.tap(find.byKey(const ValueKey('pe-check')));
    await t.pumpAndSettle();
    await t.enterText(find.byKey(const ValueKey('f-from')), '2041-03-02');
    await t.enterText(find.byKey(const ValueKey('f-to')), '2041-06-30');
    await t.tap(find.byKey(const ValueKey('form-submit')));
    await t.pumpAndSettle();
    final q = s.calls('GET', '/api/v1/sal/opportunities/o1/planned-engineers/feasibility').single.url.queryParameters;
    expect(q['from'], '2041-03-02');
    expect(q['to'], '2041-06-30');
    expect(find.textContaining('지금 서명하면 막힙니다 — SAL-409-003'), findsOneWidget);
    expect(find.text('HARD'), findsOneWidget);
    expect(find.text('SOFT'), findsOneWidget);
    expect(find.text('퇴사(예정)'), findsOneWidget);
    expect(find.text('D-005 (합성) 정참여'), findsWidgets); // 명단 표 + 위반 표(직원 이름)
  });

  testWidgets('기술자 추가: 이미 있는 기술자는 후보에서 빠지고, 기존 명단 + 새 줄을 If-Match 와 함께 PUT', (t) async {
    final s = await pumpAs(t, 'SALES', (s) {
      baseServer(s);
      s.on('PUT', '/api/v1/sal/opportunities/o1/planned-engineers', (r) => {..._plan, 'version': 2, 'engineers': (jsonDecode(r.body) as Map)['engineers']});
    });
    await t.tap(find.byKey(const ValueKey('pe-add')));
    await t.pumpAndSettle();
    expect(find.text('D-010 (합성) 문책임 · 특급(MASTER)'), findsOneWidget);
    expect(find.text('D-004 (합성) 최책임 · 고급(SENIOR)'), findsNothing, reason: '이미 명단에 있음');
    await t.tap(find.byKey(const ValueKey('form-submit')));
    await t.pumpAndSettle();
    final put = s.calls('PUT', '/api/v1/sal/opportunities/o1/planned-engineers').single;
    expect(put.headers['If-Match'], '"v1"');
    final rows = ((jsonDecode(put.body) as Map)['engineers'] as List).cast<Map>();
    expect(rows.map((r) => r['employeeId']), ['e1', 'e2', 'e3']);
    expect(rows[2]['role'], 'PARTICIPANT');
    expect(rows[2]['grade'], 'SPECIAL', reason: '제안 등급을 비우면 HRQ 등급(MASTER → 특급)');
    expect(rows[2]['ratio'], 1.0);
    expect(rows[1]['fromDate'], '2041-03-02', reason: '기존 줄의 기간 유지');
  });

  testWidgets('잠긴 명단(계약 완료)은 추가 · 삭제 버튼이 없다', (t) async {
    await pumpAs(t, 'SALES', (s) {
      baseServer(s);
      s.json('GET', '/api/v1/sal/opportunities/o1/planned-engineers', {..._plan, 'locked': true, 'stage': 'CONTRACTED'});
    });
    expect(find.byKey(const ValueKey('pe-add')), findsNothing);
    expect(find.text('삭제'), findsNothing);
    expect(find.textContaining('잠김'), findsOneWidget);
  });

  testWidgets('서명 기록 409 → 위반 목록 대화상자(차단 사유 · 경고)', (t) async {
    final s = await pumpAs(t, 'SALES', (s) {
      baseServer(s);
      s.json('GET', '/api/v1/sal/opportunities/o1/contracts', [
        {'id': 'c1', 'contractNo': 'CTR-2041-0011', 'status': 'PENDING', 'version': 1, 'amountKrw': 36713000, 'startDate': '2041-03-02', 'endDate': '2041-06-30'},
      ]);
      s.on('POST', '/api/v1/sal/contracts/c1:sign', (_) => problemWith(409, 'SAL-409-020', '계약 기간 등급별 투입 여력 부족(BR-SAL-011) — 1건', {
            'violations': [
              {'code': 'R-CAPACITY', 'severity': 'SOFT', 'employeeId': null, 'grade': 'MASTER', 'reason': 'MASTER 이상 필요 30인·일 — 여력 부족 0.5명분'},
            ],
            'warnings': [
              {'code': 'R-GRADE', 'severity': 'SOFT', 'employeeId': 'e2', 'grade': 'INTER', 'reason': '제안 등급 SENIOR > HRQ 등급 INTER'},
            ],
          }));
    });
    expect(find.text('CTR-2041-0011'), findsOneWidget);
    expect(find.text('고객 서명 대기'), findsOneWidget);
    await t.tap(find.byKey(const ValueKey('contract-sign-c1')));
    await t.pumpAndSettle();
    final post = s.calls('POST', '/api/v1/sal/contracts/c1:sign').single;
    expect(post.headers['If-Match'], '"v1"');
    expect(find.byKey(const ValueKey('sign-violations')), findsOneWidget);
    expect(find.text('서명 차단 — 등급별 투입 여력 부족'), findsOneWidget);
    expect(find.text('등급별 여력 부족'), findsOneWidget);
    expect(find.text('특급(MASTER)'), findsOneWidget);
    expect(find.text('경고(SOFT — 서명은 막지 않음)'), findsOneWidget);
    expect(find.text('HRQ 등급이 제안 등급보다 낮음'), findsOneWidget);
    await t.tap(find.text('닫기'));
    await t.pumpAndSettle();
    expect(find.byKey(const ValueKey('sign-violations')), findsNothing);
  });
}
