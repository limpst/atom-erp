import 'dart:convert';

import 'package:erp_flutter/app/app.dart';
import 'package:erp_flutter/app/storage.dart';
import 'package:erp_flutter/auth/auth_state.dart';
import 'package:erp_flutter/features/defect_trend/defect_trend_logic.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

import 'helpers.dart';

Map<String, dynamic> _pt(String id, String code, String on, int round, num? w, num? l, {String? succession, bool anchor = false, num? rate}) => {
      'defectId': id,
      'code': code,
      'typeCode': 'CRK',
      'observedOn': on,
      'roundNo': round,
      'widthMm': w,
      'lengthM': l,
      'memberCode': '2F-C-X2Y2',
      'succession': succession,
      'anchor': anchor,
      'sincePrevious': rate == null ? null : {'widthMmPerYear': rate, 'lengthMmPerYear': null, 'days': 365},
    };

final _timeline = {
  'anchorDefectId': 'd3',
  'buildingId': 'b1',
  'rootDefectId': 'd1',
  'points': [
    _pt('d1', 'CRK-0001', '2024-12-03', 1, 0.15, 1.4),
    _pt('d2', 'CRK-0001', '2025-12-03', 1, 0.25, 1.8, succession: 'PROGRESSED', rate: 0.1),
    _pt('d3', 'CRK-0003', '2026-12-03', 1, 0.35, 2.1, succession: 'PROGRESSED', anchor: true, rate: 0.1),
  ],
  'summary': {
    'points': 3,
    'firstObservedOn': '2024-12-03',
    'lastObservedOn': '2026-12-03',
    'rates': {'widthMmPerYear': 0.1, 'lengthMmPerYear': 350.24, 'days': 730},
    'assessment': 'PROGRESSING',
  },
  'events': [
    {'seq': 1, 'eventType': 'LINKED', 'prevDefectId': 'd1', 'nextDefectId': 'd2', 'succession': 'PROGRESSED', 'at': '2026-12-03T00:00:00Z'},
    {'seq': 2, 'eventType': 'LINKED', 'prevDefectId': 'd2', 'nextDefectId': 'd3', 'succession': 'PROGRESSED', 'at': '2026-12-03T00:00:00Z'},
  ],
};

Future<FakeServer> _pump(WidgetTester t, String route, {List<String> roles = const ['ENG'], Size size = const Size(1400, 1000)}) async {
  t.view.physicalSize = size;
  t.view.devicePixelRatio = 1;
  addTearDown(t.view.reset);
  final s = FakeServer();
  s.json('GET', '/api/v1/core/projects', []);
  s.json('GET', '/api/v1/fac/buildings', [
    {'id': 'b1', 'name': '(합성) 한빛타워', 'roadAddress': '서울 합성구 합성로 1101'}
  ]);
  s.json('GET', '/api/v1/fld/buildings/b1/lineages', [
    {
      'rootDefectId': 'd1',
      'latest': _pt('d3', 'CRK-0003', '2026-12-03', 1, 0.35, 2.1),
      'points': 3,
      'firstObservedOn': '2024-12-03',
      'lastObservedOn': '2026-12-03',
      'rates': {'widthMmPerYear': 0.1, 'lengthMmPerYear': 350.24},
      'assessment': 'PROGRESSING',
    }
  ]);
  s.json('GET', '/api/v1/fld/defects/d3/lineage', _timeline);
  s.json('GET', '/api/v1/fld/defects/d1/lineage/candidates', {
    'defect': _pt('d1', 'CRK-0001', '2024-12-03', 1, 0.15, 1.4),
    'currentPrevDefectId': null,
    'thresholds': {'strong': 0.8, 'candidate': 0.55, 'listFloor': 0.3, 'note': '⚠️ 예시 기준'},
    'candidates': [
      {..._pt('d0', 'CRK-0009', '2023-12-03', 1, 0.1, 1.2), 'score': 0.912, 'level': 'STRONG', 'suggestedSuccession': 'PROGRESSED', 'rates': {'widthMmPerYear': 0.05}, 'current': false},
    ],
  });
  final store = MemoryStore();
  store.data[AuthState.devKey] = jsonEncode(Session(actorId: '00000000-0000-7000-8000-000000000005', name: '정참여', roles: roles).toJson());
  final deps = AppDeps.create(store: store, client: s.api(), mode: AuthMode.dev);
  await deps.init();
  await t.pumpWidget(ErpApp(deps: deps, initialRoute: route));
  await t.pumpAndSettle();
  return s;
}

void main() {
  group('결함 진행 계산', () {
    test('그래프 계열: 관측일 · 폭 · 길이(없는 값 null)', () {
      final s = seriesFrom([
        {'observedOn': '2024-12-03', 'widthMm': 0.15, 'lengthM': null},
        {'observedOn': '2025-12-03', 'widthMm': '0.25', 'lengthM': 1.8},
      ]);
      expect(s.labels, ['2024-12-03', '2025-12-03']);
      expect(s.widthMm, [0.15, 0.25]);
      expect(s.lengthM, [null, 1.8]);
      expect(s.hasLength, isTrue);
    });

    test('속도 문구 · 보고서 근거 초안', () {
      expect(rateText(0.075), '+0.075 mm/년');
      expect(rateText(-0.01), '-0.010 mm/년');
      expect(rateText(null), '—');
      final e = evidenceSentence(_timeline);
      expect(e, contains('2024-12-03 ~ 2026-12-03 (3회 관측)'));
      expect(e, contains('균열폭 0.15mm → 0.35mm (+0.100 mm/년)'));
      expect(e, contains('판단: 진행 중'));
      expect(evidenceSentence({'points': [_pt('d1', 'C', '2024-01-01', 1, 0.1, 1)]}), contains('근거가 부족'));
    });
  });

  testWidgets('진행 추적 상세: KPI · 폭/길이 그래프 · 회차 표 · 이전 회차 후보 연결 확인(추천 승계 상태)', (t) async {
    final s = await _pump(t, '/defect-trend/defects/d3', size: const Size(1400, 3200)); // 후보 절까지 한 화면에
    expect(find.text('결함 진행 — CRK-0003'), findsOneWidget);
    expect(find.text('+0.100 mm/년'), findsWidgets);
    expect(find.byKey(const ValueKey('trend-width')), findsOneWidget);
    expect(find.byKey(const ValueKey('trend-length')), findsOneWidget);
    expect(find.text('진행 중'), findsWidgets);
    expect(find.textContaining('보고서 근거 초안'), findsOneWidget);
    // 후보는 사슬의 가장 오래된 결함(d1) 기준
    expect(s.calls('GET', '/api/v1/fld/defects/d1/lineage/candidates'), hasLength(1));
    await t.tap(find.byKey(const ValueKey('trend-link-d0')));
    await t.pumpAndSettle();
    await t.tap(find.byKey(const ValueKey('form-submit')));
    await t.pumpAndSettle();
    final body = jsonDecode(s.calls('POST', '/api/v1/fld/defects/d1/lineage').single.body) as Map<String, dynamic>;
    expect(body, {'prevDefectId': 'd0', 'succession': 'PROGRESSED', 'matchScore': 0.912});
    // 연결 끊기(사유 필수) → lineage:unlink
    await t.tap(find.byKey(const ValueKey('trend-unlink-d3')));
    await t.pumpAndSettle();
    await t.enterText(find.byKey(const ValueKey('f-reason')), '(합성) 다른 균열로 재판정');
    await t.tap(find.byKey(const ValueKey('form-submit')));
    await t.pumpAndSettle();
    expect(jsonDecode(s.calls('POST', '/api/v1/fld/defects/d3/lineage:unlink').single.body), {'reason': '(합성) 다른 균열로 재판정'});
  });

  testWidgets('진행 추적 목록: 시설물 → 이어진 균열 · 판단, QA 는 연결 버튼 없음', (t) async {
    final s = await _pump(t, '/defect-trend?building=b1', roles: const ['QA']);
    expect(s.calls('GET', '/api/v1/fld/buildings/b1/lineages'), hasLength(1));
    expect(find.text('CRK-0003'), findsOneWidget);
    expect(find.text('+0.100 mm/년'), findsOneWidget);
    await t.tap(find.text('CRK-0003'));
    await t.pumpAndSettle();
    expect(find.text('결함 진행 — CRK-0003'), findsOneWidget);
    expect(find.byKey(const ValueKey('trend-link-d0')), findsNothing);
  });
}
