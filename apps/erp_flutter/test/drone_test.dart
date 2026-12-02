import 'dart:convert';
import 'dart:typed_data';

import 'package:erp_flutter/app/app.dart';
import 'package:erp_flutter/app/storage.dart';
import 'package:erp_flutter/auth/auth_state.dart';
import 'package:erp_flutter/features/crack_review/crack_review_logic.dart';
import 'package:erp_flutter/features/drone/drone_api.dart';
import 'package:erp_flutter/features/drone/drone_logic.dart';
import 'package:erp_flutter/api/fld_api.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

import 'helpers.dart';

/// 드론 점검 파이프라인(EQP 비행계획 V0064 · AIP 드론 영상 V0065) 화면 — 가짜 서버, 합성 데이터만
const _pm2 = '00000000-0000-7000-8000-00000000000a'; // 문책임2(PM) — 승인자
const _eng = '00000000-0000-7000-8000-000000000005'; // 정참여(ENG) — 작성자 · 조종자

Map<String, dynamic> _plan({String status = 'SUBMITTED', bool authority = true, Map<String, dynamic>? log}) => {
      'id': 'fp1', 'equipmentId': 'd1', 'projectId': 'p1', 'siteName': '(합성) 한빛 교량', 'facilityName': '(합성) 한빛교',
      'plannedFrom': '2041-03-01T01:00:00Z', 'plannedTo': '2041-03-01T01:40:00Z', 'maxAltM': 60, 'pilotId': _eng, 'createdBy': _eng,
      'status': status, 'version': 2, 'reservationId': 'r1',
      'authorityName': authority ? '(합성) 지방항공청' : null, 'authorityApprovalNo': authority ? 'SYN-DOS-0001' : null,
      'authorityValidFrom': '2041-02-28T15:00:00Z', 'authorityValidTo': '2041-03-03T15:00:00Z',
      'allowedActions': switch (status) {
        'DRAFT' => ['SUBMIT', 'CANCEL', 'ENTER_AUTHORITY'],
        'SUBMITTED' => ['APPROVE', 'REJECT', 'CANCEL'],
        'APPROVED' => ['RECORD_FLIGHT', 'CANCEL'],
        _ => <String>[],
      },
      'checks': [
        {'code': 'PILOT_QUALIFICATION', 'level': 'BLOCK', 'ok': true, 'detail': '조종자 자격 유효'},
        {'code': 'AUTHORITY_APPROVAL', 'level': 'BLOCK', 'ok': authority, 'detail': authority ? '승인번호 SYN-DOS-0001' : '관할 기관 비행승인 번호 · 기간 미입력'},
        {'code': 'CHECKOUT', 'level': 'WARN', 'ok': false, 'detail': '아직 반출 전'},
      ],
      'events': [
        {'action': 'CREATE', 'fromStatus': null, 'toStatus': 'DRAFT', 'actorId': _eng, 'at': '2041-02-27T00:00:00Z'},
      ],
      'flightLog': log,
    };

const _frames = [
  {
    'id': 'fr0', 'videoId': 'v1', 'frameIndex': 0, 'tMs': 0, 'clock': '00:00.0', 'attachmentId': 'att0', 'sha256': 'aa',
    'lat': 37.502, 'lng': 127.002, 'altM': 30.0, 'geoSource': 'TRACK_INTERPOLATED', 'crackStatus': 'SUCCEEDED',
    'suggestions': 1, 'pendingSuggestions': 1, 'linkedDefects': 0,
    'memo': '드론 프레임 #0 · 영상 00:00.0 · GPS 37.502000, 127.002000 · 고도 30.0 m(비행 기록 보간)',
  },
  {
    'id': 'fr1', 'videoId': 'v1', 'frameIndex': 1, 'tMs': 4000, 'clock': '00:04.0', 'attachmentId': 'att1', 'sha256': 'bb',
    'lat': null, 'lng': null, 'altM': null, 'geoSource': 'NONE', 'crackStatus': 'QUEUED',
    'suggestions': 0, 'pendingSuggestions': 0, 'linkedDefects': 0, 'memo': '드론 프레임 #1 · 영상 00:04.0 · 위치 없음(텔레메트리 · 비행 기록 없음)',
  },
];

Future<FakeServer> _pump(WidgetTester t, String route, String actorId, List<String> roles, void Function(FakeServer s) setup) async {
  t.view.physicalSize = const Size(1400, 1800);
  t.view.devicePixelRatio = 1;
  addTearDown(t.view.reset);
  final s = FakeServer();
  s.json('GET', '/api/v1/core/projects', [
    {'id': 'p1', 'projectNo': 'PRJ-2041-0001', 'name': '(합성) 드론 프로젝트', 'serviceType': 'PRECISE_DIAG', 'clientId': 'c1', 'status': 'IN_PROGRESS', 'contractAmount': 1, 'version': 1}
  ]);
  setup(s);
  final st = MemoryStore();
  st.data[AuthState.devKey] = jsonEncode(Session(actorId: actorId, name: '합성', roles: roles).toJson());
  final deps = AppDeps.create(store: st, client: s.api(), mode: AuthMode.dev);
  await deps.init();
  await t.pumpWidget(ErpApp(deps: deps, initialRoute: route));
  await t.pumpAndSettle();
  return s;
}

void main() {
  group('드론 계산', () {
    test('KST 날짜 · 시각 → UTC ISO, 형식 오류 null, 표시는 다시 KST', () {
      expect(kstToUtcIso('2041-03-01', '10:00'), '2041-03-01T01:00:00.000Z');
      expect(kstToUtcIso('2041-03-01', '08:30'), '2041-02-28T23:30:00.000Z', reason: '날짜가 하루 앞으로');
      expect(kstToUtcIso('2041-3-1', '10:00'), isNull);
      expect(kstToUtcIso('2041-03-01', '25:00'), isNull);
      expect(fmtKst('2041-02-28T23:30:00Z'), '2041-03-01 08:30');
      expect(fmtKst(null), '—');
    });

    test('구역 · 경로 입력: "경도,위도[,고도]; …", 점 수 · 범위 · 숫자 검사', () {
      expect(parsePoints('127.0,37.5; 127.01,37.5; 127.01,37.51', min: 3), [
        [127.0, 37.5],
        [127.01, 37.5],
        [127.01, 37.51],
      ]);
      expect(parsePoints('127.0,37.5,30\n127.005,37.505,60'), [
        [127.0, 37.5, 30.0],
        [127.005, 37.505, 60.0],
      ]);
      expect(parsePoints('127.0,37.5; 127.01,37.5', min: 3), isNull, reason: '구역은 3점 이상');
      expect(parsePoints('127.0,abc'), isNull);
      expect(parsePoints('200,37.5'), isNull, reason: '경도 범위 밖');
      expect(parsePoints(''), isNull);
    });

    test('MIME · SHA-256 · 막는 검사 · 프레임 문장', () {
      expect(videoMimeOf('DJI_0001.MP4'), 'video/mp4');
      expect(videoMimeOf('clip.mov'), 'video/quicktime');
      expect(logMimeOf('log.pdf'), 'application/pdf');
      expect(logMimeOf('screen.PNG'), 'image/png');
      expect(sha256Hex(Uint8List.fromList(utf8.encode('abc'))), 'ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad');
      expect(blockingChecks([
        {'code': 'AUTHORITY_APPROVAL', 'level': 'BLOCK', 'ok': false},
        {'code': 'CHECKOUT', 'level': 'WARN', 'ok': false},
        {'code': 'PILOT_QUALIFICATION', 'level': 'BLOCK', 'ok': true},
      ]), ['관할 기관 비행승인']);
      expect(geoText(_frames[0]), '37.502, 127.002 · 30.0 m (비행 기록 보간)');
      expect(geoText(_frames[1]), '위치 없음');
      expect(crackText(_frames[0]), '균열 검출 SUCCEEDED · 제안 1(검토 대기 1) · 결함 연결 0');
    });

    test('결함 초안 메모: 진입 파라미터(드론 프레임 위치)가 메모 끝에 붙는다 · 없으면 그대로', () {
      final s = {'id': 's1-abc', 'defect_type': 'CRACK', 'width_max_mm': 0.3, 'length_m': 0.04, 'status': 'ACCEPTED'};
      final ops = draftOps(defectId: 'd1', zoneId: 'z1', suggestion: s, clock: HlcClock('t'), memoExtra: _frames[0]['memo'] as String);
      final memo = (ops.last.payload['fields'] as Map)['memo'] as String;
      expect(memo, contains('현장 앱에서 보정'));
      expect(memo, endsWith(' · 드론 프레임 #0 · 영상 00:00.0 · GPS 37.502000, 127.002000 · 고도 30.0 m(비행 기록 보간)'));
      final plain = draftOps(defectId: 'd1', zoneId: 'z1', suggestion: s, clock: HlcClock('t'));
      expect((plain.last.payload['fields'] as Map)['memo'], isNot(contains('드론')));
    });

    test('영상 업로드 API: 등록(크기 · SHA-256 · 비행계획) → 본문 PUT(바이트 그대로 · video/mp4), 로그 파일은 X-Content-Sha256', () async {
      final s = FakeServer();
      s.json('POST', '/api/v1/aip/drone-videos', {'id': 'v9', 'status': 'UPLOADING'});
      s.json('PUT', '/api/v1/aip/drone-videos/v9/content', {'id': 'v9', 'status': 'STORED'});
      s.json('PUT', '/api/v1/eqp/flight-plans/fp1/log-file', {'attachmentId': 'att-log'});
      final api = DroneApi(s.api());
      final bytes = Uint8List.fromList([0, 0, 0, 0x18, ...utf8.encode('ftypisom'), 1, 2, 3]);
      final v = await api.uploadVideo(projectId: 'p1', flightPlanId: 'fp1', fileName: 'DJI_0001.MP4', bytes: bytes, recordedAt: '2041-03-01T01:02:00Z');
      expect(v['status'], 'STORED');
      final reg = jsonDecode(s.calls('POST', '/api/v1/aip/drone-videos').single.body) as Map<String, dynamic>;
      expect(reg['sizeBytes'], bytes.length);
      expect(reg['sha256'], sha256Hex(bytes));
      expect(reg['flightPlanId'], 'fp1');
      expect(reg['mimeType'], 'video/mp4');
      final put = s.calls('PUT', '/api/v1/aip/drone-videos/v9/content').single;
      expect(put.bodyBytes, bytes);
      expect(put.headers['Content-Type'], startsWith('video/mp4'));
      expect(await api.uploadFlightLog('fp1', 'log.pdf', bytes), 'att-log');
      final logPut = s.calls('PUT', '/api/v1/eqp/flight-plans/fp1/log-file').single;
      expect(logPut.url.queryParameters['fileName'], 'log.pdf');
      expect(logPut.headers['X-Content-Sha256'], sha256Hex(bytes));
    });
  });

  testWidgets('비행계획 상세: 제출된 계획 — 검사 표시 · 다른 PM 승인(POST :approve) · 반려 버튼', (t) async {
    final s = await _pump(t, '/drone/plans/fp1', _pm2, ['PM'], (s) {
      s.json('GET', '/api/v1/eqp/flight-plans/fp1', _plan());
      s.json('POST', '/api/v1/eqp/flight-plans/fp1:approve', _plan(status: 'APPROVED'));
    });
    expect(find.byKey(const ValueKey('check-AUTHORITY_APPROVAL')), findsOneWidget);
    expect(find.text('장비 반출 (참고)'), findsOneWidget);
    expect(find.byKey(const ValueKey('drone-reject')), findsOneWidget);
    expect(find.byKey(const ValueKey('drone-submit')), findsNothing);
    await t.tap(find.byKey(const ValueKey('drone-approve')));
    await t.pumpAndSettle();
    expect(s.calls('POST', '/api/v1/eqp/flight-plans/fp1:approve'), hasLength(1));
  });

  testWidgets('비행계획 상세: 작성자 · 조종자 본인은 승인 버튼이 꺼져 있다(4-eyes), 관할 승인 없는 초안은 막는 항목 표시', (t) async {
    await _pump(t, '/drone/plans/fp1', _eng, ['PM', 'ENG'], (s) {
      s.json('GET', '/api/v1/eqp/flight-plans/fp1', _plan());
    });
    expect(t.widget<FilledButton>(find.byKey(const ValueKey('drone-approve'))).onPressed, isNull);
    expect(find.textContaining('4-eyes'), findsOneWidget);
  });

  testWidgets('비행계획 상세: 초안 — 막는 항목(관할 승인) 배너 · 관할 승인 입력 → POST authority-approval(KST 하루 전체)', (t) async {
    final s = await _pump(t, '/drone/plans/fp1', _eng, ['ENG'], (s) {
      s.json('GET', '/api/v1/eqp/flight-plans/fp1', _plan(status: 'DRAFT', authority: false));
      s.json('POST', '/api/v1/eqp/flight-plans/fp1/authority-approval', _plan(status: 'DRAFT'));
    });
    expect(find.textContaining('제출 · 승인을 막는 항목: 관할 기관 비행승인'), findsOneWidget);
    await t.tap(find.byKey(const ValueKey('drone-authority')));
    await t.pumpAndSettle();
    await t.enterText(find.byKey(const ValueKey('f-approvalNo')), 'SYN-DOS-0042');
    await t.tap(find.byKey(const ValueKey('form-submit')));
    await t.pumpAndSettle();
    final body = jsonDecode(s.calls('POST', '/api/v1/eqp/flight-plans/fp1/authority-approval').single.body) as Map<String, dynamic>;
    expect(body['approvalNo'], 'SYN-DOS-0042');
    expect(body['validFrom'], '2041-02-28T15:00:00.000Z', reason: 'KST 03-01 00:00');
    expect(body['validTo'], '2041-03-01T14:59:00.000Z', reason: 'KST 03-01 23:59');
  });

  testWidgets('영상 → 프레임 갤러리(위치 · 균열 상태) → AI 검토 이동 → 회차 고르면 균열 검토 부품 + 위치 메모', (t) async {
    await _pump(t, '/drone/videos/v1', _eng, ['ENG'], (s) {
      s.json('GET', '/api/v1/aip/drone-videos/v1', {
        'id': 'v1', 'projectId': 'p1', 'flightPlanId': 'fp1', 'fileName': 'DJI_0001.MP4', 'status': 'STORED', 'sizeBytes': 4096,
        'sha256': 'cd' * 32, 'extractStatus': 'SUCCEEDED', 'frameEveryMs': 4000, 'maxFrames': 3, 'frameCount': 2,
        'flight': {'siteName': '(합성) 한빛 교량', 'startedAt': '2041-03-01T01:02:00Z', 'endedAt': '2041-03-01T01:27:00Z'},
      });
      s.json('GET', '/api/v1/aip/drone-videos/v1/frames', _frames);
      s.on('GET', '/api/v1/aip/photos/att0/image', (_) => problem(404, 'AIP-404-001', '합성'));
      s.on('GET', '/api/v1/aip/photos/att1/image', (_) => problem(404, 'AIP-404-001', '합성'));
      s.json('GET', '/api/v1/aip/drone-frames/att0', _frames[0]);
      s.json('GET', '/api/v1/fld/rounds', [
        {'id': 'r1', 'roundNo': 1, 'surveyType': 'PRECISE_INSPECTION', 'status': 'IN_PROGRESS'}
      ]);
      s.json('GET', '/api/v1/aip/photos/att0/jobs', [
        {'id': 'j1', 'serviceCode': 'CRACK_DETECT', 'status': 'SUCCEEDED', 'attempts': 1, 'maxAttempts': 3}
      ]);
    });
    expect(find.text('프레임 (2)'), findsOneWidget);
    expect(find.text('#1 · 00:04.0'), findsOneWidget);
    expect(find.textContaining('37.502, 127.002 · 30.0 m (비행 기록 보간)'), findsOneWidget);
    expect(find.text('위치 없음'), findsOneWidget);
    expect(find.byKey(const ValueKey('drone-extract')), findsNothing, reason: '추출이 이미 끝남');
    await t.tap(find.byKey(const ValueKey('frame-review-0')));
    await t.pumpAndSettle();
    expect(find.textContaining('결함 초안 메모에 남길 위치: 드론 프레임 #0'), findsOneWidget);
    expect(find.byKey(const ValueKey('crack-request')), findsNothing, reason: '회차를 고르기 전에는 검토 부품 없음');
    await t.tap(find.byKey(const ValueKey('drone-round')));
    await t.pumpAndSettle();
    await t.tap(find.text('1회차 · PRECISE_INSPECTION · IN_PROGRESS').last);
    await t.pumpAndSettle();
    expect(find.byKey(const ValueKey('crack-request')), findsOneWidget);
    expect(find.text('균열 검출 Job'), findsOneWidget);
  });

  testWidgets('비행계획 목록: 프로젝트 계획 표 · 등록 버튼(ENG)', (t) async {
    final s = await _pump(t, '/drone?project=p1', _eng, ['ENG'], (s) {
      s.json('GET', '/api/v1/eqp/flight-plans', [
        {..._plan(), 'equipmentCode': 'EQ-UAV-0001', 'registrationNo': 'SYN-UAV-1'}
      ]);
    });
    expect(s.calls('GET', '/api/v1/eqp/flight-plans').single.url.queryParameters['projectId'], 'p1');
    expect(find.text('(합성) 한빛 교량'), findsOneWidget);
    expect(find.text('EQ-UAV-0001 (SYN-UAV-1)'), findsOneWidget);
    expect(find.byKey(const ValueKey('drone-plan-new')), findsOneWidget);
  });
}
