import 'dart:convert';

import 'package:erp_flutter/api/fld_api.dart';
import 'package:erp_flutter/app/app.dart';
import 'package:erp_flutter/app/storage.dart';
import 'package:erp_flutter/auth/auth_state.dart';
import 'package:erp_flutter/features/crack_review/crack_review_logic.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

import 'helpers.dart';

const _sha = 'abababababababababababababababababababababababababababababababab';

Map<String, dynamic> _suggestion({String status = 'SUGGESTED', String? linked}) => {
      'id': 's1',
      'job_id': 'j1',
      'project_id': 'p1',
      'photo_attachment_id': 'att1',
      'defect_type': 'CRACK',
      'crack_pattern': 'HORIZONTAL',
      'geometry': {
        'type': 'bbox',
        'px': [747, 1547, 754, 2447]
      },
      'width_max_mm': 0.3,
      'width_uncert_mm': 0.043,
      'length_m': 0.038,
      'mm_per_px': 0.0428,
      'scale_source': 'ARUCO',
      'confidence': 0.8,
      'flags': ['NEAR_GRADE_BOUNDARY_0_3MM'],
      'status': status,
      'confirmed_defect_id': linked,
    };

Map<String, dynamic> _review({String status = 'SUGGESTED', Map<String, dynamic>? feedback, String? linked}) => {
      'suggestion': _suggestion(status: status, linked: linked),
      'job': {'jobId': 'j1', 'serviceCode': 'CRACK_DETECT', 'status': 'SUCCEEDED', 'imageWidth': 2500, 'imageHeight': 1500, 'bboxOrder': 'r0,c0,r1,c1'},
      'feedback': feedback,
      'labelTask': null,
      'training': {'stage': feedback == null ? 'UNDECIDED' : 'NOT_QUEUED', 'consent': false, 'blurDone': false, 'blockers': ['NO_PROJECT_CONSENT', 'BLUR_NOT_DONE'], 'trainingEligible': false},
    };

Future<FakeServer> _pump(WidgetTester t, Map<String, dynamic> review, {Size size = const Size(1400, 1000)}) async {
  t.view.physicalSize = size;
  t.view.devicePixelRatio = 1;
  addTearDown(t.view.reset);
  final s = FakeServer();
  s.json('GET', '/api/v1/core/projects', [
    {'id': 'p1', 'projectNo': 'PRJ-2026-0001', 'name': '(합성) 균열 프로젝트', 'serviceType': 'PRECISE_DIAG', 'clientId': 'c1', 'status': 'IN_PROGRESS', 'contractAmount': 1, 'version': 1}
  ]);
  s.json('GET', '/api/v1/fld/rounds', [
    {'id': 'r1', 'roundNo': 1, 'surveyType': 'PRECISE_INSPECTION', 'status': 'IN_PROGRESS'}
  ]);
  s.json('GET', '/api/v1/fld/rounds/r1/photos', [
    {'photoId': 'ph1', 'attachmentId': 'att1', 'uploadState': 'VERIFIED', 'serverSha256': _sha, 'defectCode': 'CRK-0001', 'kind': 'NEAR'},
    {'photoId': 'ph2', 'attachmentId': null, 'uploadState': 'PENDING', 'defectCode': 'CRK-0002', 'kind': 'NEAR'},
  ]);
  s.json('GET', '/api/v1/fld/rounds/r1', {
    'id': 'r1',
    'zones': [
      {'id': 'z1', 'zoneName': '1F-전체', 'status': 'IN_PROGRESS'},
      {'id': 'z2', 'zoneName': '1F-계단실', 'status': 'LOCKED'},
    ]
  });
  s.json('GET', '/api/v1/aip/photos/att1/jobs', [
    {'id': 'j1', 'serviceCode': 'CRACK_DETECT', 'status': 'SUCCEEDED', 'attempts': 1, 'maxAttempts': 3}
  ]);
  s.json('GET', '/api/v1/aip/photos/att1/suggestions', [_suggestion()]);
  s.json('GET', '/api/v1/aip/suggestions/s1/review', review);
  s.on('GET', '/api/v1/aip/photos/att1/image', (_) => problem(404, 'AIP-404-001', '합성 — 원본 없음'));
  final store = MemoryStore();
  store.data[AuthState.devKey] = jsonEncode(const Session(actorId: '00000000-0000-7000-8000-000000000005', name: '정참여', roles: ['ENG']).toJson());
  final deps = AppDeps.create(store: store, client: s.api(), mode: AuthMode.dev);
  await deps.init();
  await t.pumpWidget(ErpApp(deps: deps, initialRoute: '/aip/crack-review?project=p1&round=r1'));
  await t.pumpAndSettle();
  await t.ensureVisible(find.byKey(const ValueKey('crack-pick-ph1')));
  await t.pumpAndSettle();
  await t.tap(find.byKey(const ValueKey('crack-pick-ph1')));
  await t.pumpAndSettle();
  return s;
}

void main() {
  group('균열 검토 계산', () {
    test('bbox(r0,c0,r1,c1) → 정규화 사각형 · 사진 단위 · 크기 없음은 null', () {
      final r = bboxToNorm({'type': 'bbox', 'px': [747, 1547, 754, 2447]}, 2500, 1500)!;
      expect(r.left, closeTo(1547 / 2500, 1e-9));
      expect(r.top, closeTo(747 / 1500, 1e-9));
      expect(r.right, closeTo(2447 / 2500, 1e-9));
      expect(r.bottom, closeTo(754 / 1500, 1e-9));
      expect(bboxToNorm({'type': 'image'}, 2500, 1500), isNull);
      expect(bboxToNorm({'type': 'bbox', 'px': [1, 2, 3, 4]}, null, 1500), isNull);
      expect(bboxToNorm({'type': 'bbox', 'px': [10, 10, 5, 5]}, 100, 100), isNull, reason: '뒤집힌 박스');
      // 이미지 밖 좌표는 0~1 로 자른다
      expect(bboxToNorm({'type': 'bbox', 'px': [-5, 90, 50, 150]}, 100, 100), const NormRect(0.9, 0, 1, 0.5));
    });

    test('수정 diff: 바뀐 항목만 서버 키로(폭 · 박스), 같은 값 · 빈 칸은 빠진다', () {
      final s = _suggestion();
      final m = modifiedFields(s, {'widthMaxMm': 0.25, 'lengthM': 0.038, 'defectType': 'CRACK', 'crackPattern': 'HORIZONTAL', 'bbox': '745,1540,756,2450', 'description': null});
      expect(m, {
        'widthMaxMm': 0.25,
        'geometry': {
          'type': 'bbox',
          'px': [745, 1540, 756, 2450]
        },
      });
      expect(modifiedFields(s, {'widthMaxMm': 0.3, 'bbox': bboxText(s['geometry'])}), isEmpty);
      expect(modifiedFields(s, {'bbox': '1,2,3'}), isEmpty, reason: '숫자 4개가 아니면 무시');
    });

    test('결함 초안 op: 수정 diff 의 "뒤" 값 · method AI · CRK 폭 · 길이 · 메모, HLC 단조', () {
      final clock = HlcClock('crackreview', now: () => 1767225600000);
      var i = 0;
      final ops = draftOps(
        defectId: 'd1',
        zoneId: 'z1',
        suggestion: _suggestion(status: 'MODIFIED'),
        feedback: {
          'diff': {
            'widthMaxMm': ['0.3', 0.25]
          }
        },
        clock: clock,
        now: DateTime.utc(2026, 12, 3, 1),
        idGen: () => 'op${i++}',
      );
      expect(ops.map((o) => o.eventType), ['DefectCreated', 'DefectMeasured', 'DefectMeasured', 'DefectAttributesSet']);
      expect(ops.first.payload['typeCode'], 'CRK');
      expect(ops.first.payload['zoneId'], 'z1');
      expect(ops[1].payload, {'item': 'width_mm', 'value': 0.25, 'unit': 'mm', 'method': 'AI', 'measuredAt': '2026-12-03T01:00:00.000Z'});
      expect(ops[2].payload['item'], 'length_m');
      expect((ops.last.payload['fields'] as Map)['memo'], contains('현장 앱에서 보정'));
      expect(ops.map((o) => o.opId).toSet().length, 4);
      final h = ops.map((o) => o.hlc).toList();
      expect([...h]..sort(), h, reason: 'HLC 문자열 사전순 = 시간순');
      // 균열이 아니면 폭 측정 없이 면적만(값이 있을 때)
      final leak = draftOps(defectId: 'd2', zoneId: 'z1', suggestion: {..._suggestion(), 'defect_type': 'LEAK', 'area_m2': 0.5}, clock: clock);
      expect(leak.first.payload['typeCode'], 'LEK');
      expect(leak.where((o) => o.eventType == 'DefectMeasured').map((o) => o.payload['item']), ['area_m2']);
    });

    test('Job 끝 판정: FAILED · PREEMPTED 는 재시도 대기라 끝이 아니다', () {
      expect(jobFinished('SUCCEEDED'), isTrue);
      expect(jobFinished('DEAD'), isTrue);
      expect(jobFinished('FAILED'), isFalse);
      expect(jobFinished('QUEUED'), isFalse);
    });
  });

  testWidgets('균열 검토: 사진 → 오버레이 박스 · 학습 경로 막힘 표시 → 수정 수락(바뀐 폭만 전송)', (t) async {
    final s = await _pump(t, _review());
    expect(find.byKey(const ValueKey('crack-overlay')), findsOneWidget);
    expect(find.byKey(const ValueKey('crack-box-s1')), findsOneWidget);
    expect(find.text('사진 원본을 불러오지 못했습니다(박스 위치만 표시)'), findsOneWidget);
    expect(find.textContaining('프로젝트 학습 동의 없음'), findsOneWidget);
    expect(find.text('검증된 현장 사진 (1)'), findsOneWidget, reason: 'VERIFIED 사진만');
    await t.ensureVisible(find.byKey(const ValueKey('crack-modify')));
    await t.pumpAndSettle();
    await t.tap(find.byKey(const ValueKey('crack-modify')));
    await t.pumpAndSettle();
    await t.enterText(find.byKey(const ValueKey('f-widthMaxMm')), '0.25');
    await t.tap(find.byKey(const ValueKey('form-submit')));
    await t.pumpAndSettle();
    final post = s.calls('POST', '/api/v1/aip/suggestions/s1/decision');
    expect(post, hasLength(1));
    final body = jsonDecode(post.single.body) as Map<String, dynamic>;
    expect(body['decision'], 'MODIFIED');
    expect(body['reasonCode'], 'WIDTH_OFF');
    expect(body['modified'], {'widthMaxMm': 0.25});
  });

  testWidgets('균열 검토: 수정 수락된 제안 → 결함 초안(열린 구역만) push → 같은 defectId 로 연결', (t) async {
    final s = await _pump(
        t,
        _review(status: 'MODIFIED', feedback: {
          'id': 'f1',
          'decision': 'MODIFIED',
          'reason_code': 'WIDTH_OFF',
          'diff': {
            'widthMaxMm': ['0.3', 0.25]
          },
          'decided_at': '2026-12-03T01:00:00Z',
        }));
    s.on('POST', '/api/v1/fld/sync/push', (r) {
      final ops = (jsonDecode(r.body)['ops'] as List).cast<Map>();
      return {
        'results': [for (final o in ops) {'opId': o['opId'], 'status': 'ACCEPTED', 'seq': 1}]
      };
    });
    expect(find.byKey(const ValueKey('diff-widthMaxMm')), findsOneWidget);
    await t.ensureVisible(find.byKey(const ValueKey('crack-draft')));
    await t.pumpAndSettle();
    await t.tap(find.byKey(const ValueKey('crack-draft')));
    await t.pumpAndSettle();
    expect(find.text('1F-계단실'), findsNothing, reason: '잠긴 구역은 고를 수 없다');
    await t.tap(find.byKey(const ValueKey('form-submit')));
    await t.pumpAndSettle();
    final push = jsonDecode(s.calls('POST', '/api/v1/fld/sync/push').single.body) as Map<String, dynamic>;
    final ops = (push['ops'] as List).cast<Map>();
    expect(push['roundId'], 'r1');
    expect(ops.first['eventType'], 'DefectCreated');
    expect(ops.first['payload']['zoneId'], 'z1');
    expect(ops[1]['payload']['value'], 0.25, reason: '수정 diff 의 바뀐 뒤 값');
    final link = jsonDecode(s.calls('POST', '/api/v1/aip/suggestions/s1/defect-link').single.body) as Map<String, dynamic>;
    expect(link['defectId'], ops.first['defectId']);
  });

  // Android 점검(2026-12-04) 결함 F: 수락 같은 동작 뒤 다시 읽는 동안 내용이 진행 표시 하나로 짧아져
  // 바깥 목록의 스크롤이 맨 위로 잘렸다(휴대폰에서 다시 내려야 결과가 보임). 이전 결과를 남긴 채 다시 읽는다.
  testWidgets('균열 검토(휴대폰 폭): 수락 뒤 다시 읽어도 스크롤 위치 · 제안 패널이 그대로', (t) async {
    final s = await _pump(t, _review(), size: const Size(411, 800));
    var decided = false;
    s.on('POST', '/api/v1/aip/suggestions/s1/decision', (_) {
      decided = true;
      return {'id': 's1', 'status': 'ACCEPTED'};
    });
    s.on('GET', '/api/v1/aip/suggestions/s1/review', (_) => decided
        ? _review(status: 'ACCEPTED', feedback: {'id': 'f1', 'decision': 'ACCEPTED', 'decided_at': '2026-12-04T01:00:00Z'})
        : _review());
    final page = find.byWidgetPredicate((w) => w is Scrollable && w.axisDirection == AxisDirection.down).first;
    final accept = find.byKey(const ValueKey('crack-accept'));
    await t.ensureVisible(accept);
    await t.pumpAndSettle();
    final before = t.state<ScrollableState>(page).position.pixels;
    expect(before, greaterThan(200), reason: '제안 패널은 사진 · 목록 아래(휴대폰 한 줄 쌓기)');

    await t.tap(accept);
    // 다시 읽는 동안: 이전 내용이 남고 4px 막대만 보인다
    await t.pump();
    expect(find.byKey(const ValueKey('crack-panel')), findsOneWidget);
    await t.pumpAndSettle();

    expect(s.calls('GET', '/api/v1/aip/suggestions/s1/review').length, greaterThanOrEqualTo(2), reason: '수락 뒤 다시 읽음');
    expect(find.byKey(const ValueKey('crack-accept')), findsNothing, reason: '수락된 제안은 결정 버튼이 없다');
    expect(find.byKey(const ValueKey('crack-reloading')), findsNothing);
    final after = t.state<ScrollableState>(page).position.pixels;
    expect(after, closeTo(before, 1), reason: '맨 위로 튀지 않는다');
    final panel = t.getRect(find.byKey(const ValueKey('crack-panel')));
    expect(panel.top, lessThan(800), reason: '제안 패널이 화면 안에 보인다');
    expect(panel.bottom, greaterThan(0));
  });
}
