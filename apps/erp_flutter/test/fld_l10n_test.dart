import 'dart:convert';
import 'dart:io';

import 'package:erp_flutter/app/app.dart';
import 'package:erp_flutter/app/locale_state.dart';
import 'package:erp_flutter/app/storage.dart';
import 'package:erp_flutter/auth/auth_state.dart';
import 'package:erp_flutter/features/defect_trend/defect_trend_logic.dart';
import 'package:erp_flutter/features/fld/fld_admin_page.dart';
import 'package:erp_flutter/features/fld/offline_queue.dart';
import 'package:erp_flutter/l10n/l10n.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:material_ui/material_ui.dart';

import 'helpers.dart';

/// 묶음 X: 현장(fld) · 결함 진행 추적(defect_trend) 다국어 + 회차 매칭 화면(승계 상태 지정) + 구역 잠금 422(승계 미지정) 흐름.
/// 데이터는 전부 합성.
AppLocalizations _t(String lang) => lookupAppLocalizations(Locale(lang));

Map<String, dynamic> _arb(String lang) => (jsonDecode(File('lib/l10n/app_$lang.arb').readAsStringSync()) as Map).cast<String, dynamic>();

const _hangul = '[가-힣]';

Map<String, dynamic> _pt(String id, String code, String round, int no, String on, num? w, {String type = 'CRK'}) => {
      'defectId': id,
      'code': code,
      'typeCode': type,
      'roundId': round,
      'roundNo': no,
      'observedOn': on,
      'widthMm': w,
      'lengthM': 1.2,
      'memberCode': '2F-C-X2Y2',
    };

/// 회차 매칭 응답(합성) — 제안 짝 1 · 신규 후보 1 · 못 찾은 이전 결함 2(지정 대기 1 · 접근 불가 1)
Map<String, dynamic> _matches() => {
      'roundId': 'r2',
      'buildingId': 'b1',
      'prevRoundId': 'r1',
      'previousRoundId': 'r1',
      'method': 'HUNGARIAN',
      'proposals': [
        {
          'next': _pt('n1', 'CRK-0011', 'r2', 2, '2026-12-01', 0.30),
          'prev': _pt('a1', 'CRK-0001', 'r1', 1, '2025-12-01', 0.20),
          'score': 0.912,
          'level': 'STRONG',
          'suggestedSuccession': 'PROGRESSED',
        }
      ],
      'unmatchedNext': [_pt('n2', 'SPA-0012', 'r2', 2, '2026-12-01', null, type: 'SPA')],
      'unmatchedPrev': [
        {..._pt('b1d', 'CRK-0002', 'r1', 1, '2025-12-01', 0.10), 'carryStatus': null},
        {..._pt('c1d', 'CRK-0003', 'r1', 1, '2025-12-01', 0.10), 'carryStatus': 'INACCESSIBLE', 'carryReason': '(합성) 가설 비계로 접근 불가'},
      ],
      'carryPending': 1,
      'lockPending': 2,
      'lockPendingDefectIds': ['a1', 'b1d'],
      'alreadyLinked': [],
    };

final _timeline = {
  'anchorDefectId': 'd3',
  'buildingId': 'b1',
  'rootDefectId': 'd1',
  'points': [
    {..._pt('d1', 'CRK-0001', 'r1', 1, '2025-12-03', 0.15), 'anchor': false},
    {..._pt('d3', 'CRK-0003', 'r2', 2, '2026-12-03', 0.35), 'succession': 'PROGRESSED', 'anchor': true, 'sincePrevious': {'widthMmPerYear': 0.2}},
  ],
  'summary': {
    'points': 2,
    'firstObservedOn': '2025-12-03',
    'lastObservedOn': '2026-12-03',
    'rates': {'widthMmPerYear': 0.2, 'lengthMmPerYear': 0},
    'assessment': 'PROGRESSING',
  },
  'events': [
    {'seq': 1, 'eventType': 'LINKED', 'succession': 'PROGRESSED', 'at': '2026-12-03T00:00:00Z'}
  ],
  'carries': [
    {'roundId': 'r9', 'prevDefectId': 'd3', 'status': 'DISAPPEARED', 'setAt': '2026-12-03T01:00:00Z'}
  ],
};

FakeServer _server() {
  final s = FakeServer();
  s.json('GET', '/api/v1/core/projects', [
    {'id': 'p1', 'projectNo': 'PRJ-2026-0101', 'name': '(합성) 한빛타워 정밀점검', 'serviceType': 'PRECISE_DIAG', 'status': 'IN_PROGRESS', 'version': 0}
  ]);
  s.json('GET', '/api/v1/fld/rounds', [
    {
      'id': 'r2',
      'roundNo': 2,
      'surveyType': 'PRECISE_INSPECTION',
      'status': 'IN_PROGRESS',
      'buildingId': 'b1',
      'zones': [
        {'id': 'z1', 'zoneName': '1F', 'assigneeId': '00000000-0000-7000-8000-000000000005', 'status': 'IN_PROGRESS', 'defectCount': 2},
      ],
    }
  ]);
  s.json('GET', '/api/v1/fac/buildings', [
    {'id': 'b1', 'name': '(합성) 한빛타워', 'roadAddress': '(합성) 서울 합성구 합성로 1101'}
  ]);
  s.json('GET', '/api/v1/fld/buildings/b1/lineages', [
    {
      'rootDefectId': 'd1',
      'latest': _pt('d3', 'CRK-0003', 'r2', 2, '2026-12-03', 0.35),
      'points': 2,
      'firstObservedOn': '2025-12-03',
      'lastObservedOn': '2026-12-03',
      'rates': {'widthMmPerYear': 0.2, 'lengthMmPerYear': 0},
      'assessment': 'PROGRESSING',
    }
  ]);
  s.json('GET', '/api/v1/fld/defects/d3/lineage', _timeline);
  s.json('GET', '/api/v1/fld/defects/d1/lineage/candidates', {
    'defect': _pt('d1', 'CRK-0001', 'r1', 1, '2025-12-03', 0.15),
    'currentPrevDefectId': null,
    'thresholds': {'strong': 0.8, 'candidate': 0.55, 'note': 'note'},
    'candidates': [
      {..._pt('d0', 'CRK-0009', 'r0', 1, '2024-12-03', 0.1), 'score': 0.9, 'level': 'STRONG', 'suggestedSuccession': 'PROGRESSED', 'rates': {}, 'current': false},
    ],
  });
  s.on('GET', '/api/v1/fld/rounds/r2/lineage/matches',
      (r) => r.url.queryParameters['prevRoundId'] == null ? {..._matches(), 'prevRoundId': null} : _matches());
  return s;
}

Future<(AppDeps, FakeServer)> _pump(WidgetTester t, String route,
    {String? lang, Size size = const Size(1280, 2400), List<String> roles = const ['PM', 'ENG'], FakeServer? server, MemoryStore? store}) async {
  t.view.physicalSize = size;
  t.view.devicePixelRatio = 1;
  addTearDown(t.view.reset);
  final s = server ?? _server();
  final st = store ?? MemoryStore();
  if (lang != null) st.data[LocaleState.key] = lang;
  st.data[AuthState.devKey] = jsonEncode(Session(actorId: '00000000-0000-7000-8000-000000000005', name: '(합성) 현장', roles: roles).toJson());
  final deps = AppDeps.create(store: st, client: s.api(), mode: AuthMode.dev);
  await deps.init();
  await t.pumpWidget(ErpApp(key: UniqueKey(), deps: deps, initialRoute: route));
  await t.pumpAndSettle();
  return (deps, s);
}

Future<void> _tap(WidgetTester t, Finder f) async {
  await t.ensureVisible(f);
  await t.pumpAndSettle();
  await t.tap(f);
  await t.pumpAndSettle();
}

/// 회차 1개(구역 1 · 도면 없음)를 기기에 저장해 둔 store
MemoryStore _fieldStore() => MemoryStore()
  ..data[FldOfflineQueue.kRounds] = jsonEncode({
    'r2': {
      'id': 'r2',
      'roundNo': 2,
      'surveyType': 'PRECISE_INSPECTION',
      'zones': [
        {'id': 'z1', 'zoneName': '1F', 'status': 'IN_PROGRESS'}
      ]
    }
  });

void main() {
  tearDown(() => AppLocale.set(const Locale('ko'), rebuild: false));

  group('ARB: fld… · trend… 키', () {
    test('키 319개(묶음 X 310 + Z1 오래된 미해결 · 잠금 경고 9)가 ko · en · vi 에 모두 있고 en · vi 는 NEEDS_REVIEW · 한글 없음 · placeholder 같음', () {
      final ko = _arb('ko'), en = _arb('en'), vi = _arb('vi');
      final keys = ko.keys.where((k) => k.startsWith('fld') || k.startsWith('trend')).toList();
      expect(keys.length, 319);
      Set<String> ph(String v) => RegExp(r'\{(\w+)\}').allMatches(v).map((m) => m.group(1)!).toSet();
      for (final k in keys) {
        expect((ko['@$k'] as Map)['description'], isNotEmpty, reason: k);
        for (final (lang, arb) in [('en', en), ('vi', vi)]) {
          expect(arb[k], isA<String>(), reason: '$lang $k');
          expect((arb['@$k'] as Map)['x-review'], isIn(['NEEDS_REVIEW', 'REVIEWED']), reason: '$lang $k'); // 검수 도구(tool/l10n_review.dart)가 REVIEWED 로 바꾼다
          expect(RegExp(_hangul).hasMatch(arb[k] as String), isFalse, reason: '$lang $k 에 한글이 남음');
          expect(ph(arb[k] as String), ph(ko[k] as String), reason: '$lang $k placeholder');
        }
      }
    });

    test('기술 용어는 번역문에도 그대로(Hungarian · BR-FLD-005 · TC-FLD-011 · PM · ENG · INSTRUMENT · GAUGE · width_mm · IndexedDB · REPAIRED …)', () {
      final ko = _arb('ko'), en = _arb('en'), vi = _arb('vi');
      const terms = ['Hungarian', 'BR-FLD-005', 'TC-FLD-011', 'PM', 'ENG', 'INSTRUMENT', 'GAUGE', 'width_mm', 'length_m', 'area_m2',
          'IndexedDB', 'REPAIRED', 'DISAPPEARED', 'INACCESSIBLE', 'PNG', 'JPEG', 'op', 'offset', 'seq'];
      for (final k in ko.keys.where((k) => k.startsWith('fld') || k.startsWith('trend'))) {
        for (final term in terms) {
          if (!RegExp('\\b${RegExp.escape(term)}\\b').hasMatch(ko[k] as String)) continue;
          expect(en[k] as String, contains(term), reason: 'en $k');
          expect(vi[k] as String, contains(term), reason: 'vi $k');
        }
      }
    });

    test('lib/features/fld · defect_trend 에 한국어 문자열 리터럴이 남지 않았다(주석 제외)', () {
      final files = [
        ...Directory('lib/features/fld').listSync().whereType<File>(),
        ...Directory('lib/features/defect_trend').listSync().whereType<File>(),
      ].where((f) => f.path.endsWith('.dart'));
      final left = <String>[];
      for (final f in files) {
        for (final (i, l) in f.readAsLinesSync().indexed) {
          if (l.trimLeft().startsWith('//')) continue;
          if (RegExp(_hangul).hasMatch(l.split(' // ').first)) left.add('${f.path}:${i + 1}: $l');
        }
      }
      expect(left, isEmpty);
    });
  });

  group('DISAPPEARED 이름 통일(05 FSD A6.2 "미발견", 사용자 결정 2026-12-04)', () {
    test('회차 매칭 버튼 · 승계 상태 라벨 · 안내 문구가 같은 이름(ko 미발견 · en Not found · vi Không tìm thấy), ko 에 "소멸" 없음', () {
      for (final (lang, name) in [('ko', '미발견'), ('en', 'Not found'), ('vi', 'Không tìm thấy')]) {
        final t = _t(lang);
        expect(t.fldMatchBtnDisappeared, name, reason: lang);
        expect(t.trendSuccDisappeared, name, reason: lang);
        expect(t.fldMatchIntro.toLowerCase(), contains(name.toLowerCase()), reason: '$lang intro');
        expect(t.fldAdmCarryBlockedNote(2).toLowerCase(), contains(name.toLowerCase()), reason: '$lang note');
      }
      final ko = _arb('ko'), en = _arb('en'), vi = _arb('vi');
      for (final k in ko.keys.where((k) => (k.startsWith('fld') || k.startsWith('trend')) && !k.startsWith('@'))) {
        expect(ko[k] as String, isNot(contains('소멸')), reason: 'ko $k');
        // 코드 값 DISAPPEARED 는 그대로 둔다(기술 용어) — 화면 이름만 본다
        expect((en[k] as String).replaceAll('DISAPPEARED', '').toLowerCase(), isNot(contains('disappeared')), reason: 'en $k');
        expect((vi[k] as String).toLowerCase(), isNot(contains('biến mất')), reason: 'vi $k');
      }
    });
  });

  group('context 없는 문구(AppLocale)', () {
    test('ko 는 예전 그대로 · en · vi 는 번역(승계 상태 · 속도 단위 · 동기화 결과)', () {
      expect(successionText('DISAPPEARED'), '미발견');
      expect(rateText(0.075), '+0.075 mm/년');
      expect(SyncOutcome(sent: 3, accepted: 2, conflicts: 1, rejected: 0, pulled: 4).toString(), '전송 3건 · 반영 2 · 충돌 1 · 거부 0 · 받음 4');
      expect(SyncOutcome(offline: true, photosWaiting: 1).toString(), '오프라인 — 전송 대기 유지 · 사진 검증 0 · 대기 1');
      AppLocale.set(const Locale('en'), rebuild: false);
      expect(successionText('DISAPPEARED'), 'Not found');
      expect(carryStatusLabel['REPAIRED'], 'Repaired (no defect left)');
      expect(rateText(0.075), '+0.075 mm/yr');
      expect(SyncOutcome(sent: 3, accepted: 2, conflicts: 1, rejected: 0, pulled: 4).toString(), 'sent 3 · applied 2 · conflicts 1 · rejected 0 · pulled 4');
      AppLocale.set(const Locale('vi'), rebuild: false);
      expect(successionText('INACCESSIBLE'), 'Không tiếp cận được');
      expect(rateText(-0.01), '-0.010 mm/năm');
      expect(SyncOutcome(offline: true).toString(), 'Ngoại tuyến — giữ trong hàng đợi gửi');
    });
  });

  for (final lang in ['ko', 'en', 'vi']) {
    final tr = _t(lang);
    final routes = <String, String>{
      '/fld': tr.fldAdmTitle,
      '/fld/setup': tr.fldSetTitle,
      '/fld/field': tr.fldFieldTitle,
      '/defect-trend?building=b1': tr.trendTitle,
      '/defect-trend/defects/d3': tr.trendDetailTitle('CRK-0003'),
      '/fld/rounds/r2/matching': tr.fldMatchTitle,
    };
    group('$lang 현장 화면', () {
      for (final w in [320.0, 600.0, 1280.0]) {
        testWidgets('${w.toInt()}px: 관리 · 설정 · 현장 기록 · 진행 추적(목록 · 상세) · 회차 매칭 넘침 없음', (t) async {
          for (final e in routes.entries) {
            await _pump(t, e.key, lang: lang, size: Size(w, 2400), roles: const ['PM', 'ENG', 'QA'], store: e.key == '/fld/field' ? _fieldStore() : null);
            expect(t.takeException(), isNull, reason: '$lang ${e.key} ${w.toInt()}px');
            expect(find.text(e.value), findsWidgets, reason: '$lang ${e.key} 제목');
          }
          // 현장 기록: 저장된 회차 · 구역을 고르면 도면 · 결함 · 사진 · 큐 절
          await _pump(t, '/fld/field', lang: lang, size: Size(w, 2400), store: _fieldStore());
          await _tap(t, find.byKey(const ValueKey('round-r2')));
          await _tap(t, find.byKey(const ValueKey('zone-z1')));
          expect(t.takeException(), isNull, reason: '$lang 현장 구역 ${w.toInt()}px');
          expect(find.text(tr.fldFieldStep4(0)), findsOneWidget);
          expect(find.text(tr.fldFieldLegendPending), findsOneWidget);
        });
      }
    });
  }

  testWidgets('en: 현장 · 매칭 · 진행 추적 문구가 영어(기술 용어 유지)', (t) async {
    await _pump(t, '/fld/rounds/r2/matching', lang: 'en');
    for (final s in ['Proposed pairs (1)', 'Previous defects not found (2) — set succession state', 'Not set', 'Repaired', 'Not found', 'Inaccessible…',
        'Correct…', 'New candidates — no previous defect (1)', 'Round 1 · Dec 1, 2025']) {
      expect(find.text(s), findsWidgets, reason: s);
    }
    expect(find.textContaining('Hungarian'), findsOneWidget);
    await _pump(t, '/defect-trend/defects/d3', lang: 'en');
    expect(find.text('Progressing'), findsWidgets);
    expect(find.textContaining('Report evidence draft: '), findsOneWidget);
    expect(find.text('Round matching'), findsOneWidget);
    await _pump(t, '/fld/field', lang: 'vi', store: _fieldStore());
    expect(find.text('Đồng bộ ngay'), findsOneWidget);
  });

  group('회차 매칭 화면 (ko)', () {
    testWidgets('직전 회차로 다시 읽기 · KPI · 제안 짝 연결 · 보수/미발견 지정 · 접근 불가 사유 5자 · 정정 · 지우기', (t) async {
      final (_, s) = await _pump(t, '/fld/rounds/r2/matching');
      final gets = s.calls('GET', '/api/v1/fld/rounds/r2/lineage/matches');
      expect(gets.map((r) => r.url.queryParameters['prevRoundId']), [null, 'r1'], reason: '서버가 알려 준 직전 회차로 다시 읽음');
      expect(find.text('회차 매칭 — 이전 회차 결함 승계'), findsOneWidget);
      expect(find.text('1회차 · 2025-12-01'), findsOneWidget, reason: '직전 회차 KPI');
      expect(find.text('지정 대기'), findsOneWidget);
      expect(find.text('(합성) 가설 비계로 접근 불가'), findsOneWidget);

      // 제안 짝 연결 확인(추천 승계 PROGRESSED) → 기존 link API
      await _tap(t, find.byKey(const ValueKey('match-link-n1')));
      await _tap(t, find.byKey(const ValueKey('form-submit')));
      expect(jsonDecode(s.calls('POST', '/api/v1/fld/defects/n1/lineage').single.body), {'prevDefectId': 'a1', 'succession': 'PROGRESSED', 'matchScore': 0.912});

      // 미발견 → carry(사유 없음)
      await _tap(t, find.byKey(const ValueKey('match-carry-DISAPPEARED-b1d')));
      expect(jsonDecode(s.calls('POST', '/api/v1/fld/rounds/r2/lineage/carry').last.body), {'prevDefectId': 'b1d', 'status': 'DISAPPEARED'});
      await _tap(t, find.byKey(const ValueKey('match-carry-REPAIRED-b1d')));
      expect(jsonDecode(s.calls('POST', '/api/v1/fld/rounds/r2/lineage/carry').last.body), {'prevDefectId': 'b1d', 'status': 'REPAIRED'});

      // 접근 불가: 사유 4자 → 보내지 않음 · 알림, 5자 이상 → 사유와 함께
      final before = s.calls('POST', '/api/v1/fld/rounds/r2/lineage/carry').length;
      await _tap(t, find.byKey(const ValueKey('match-carry-INACCESSIBLE-b1d')));
      await t.enterText(find.byKey(const ValueKey('f-reason')), '비계있음');
      await _tap(t, find.byKey(const ValueKey('form-submit')));
      expect(s.calls('POST', '/api/v1/fld/rounds/r2/lineage/carry'), hasLength(before));
      expect(find.text('사유는 5자 이상이어야 합니다'), findsOneWidget);
      await t.pump(const Duration(seconds: 5));
      await t.pumpAndSettle();
      await _tap(t, find.byKey(const ValueKey('match-carry-INACCESSIBLE-b1d')));
      await t.enterText(find.byKey(const ValueKey('f-reason')), '(합성) 천장 마감재 미철거');
      await _tap(t, find.byKey(const ValueKey('form-submit')));
      expect(jsonDecode(s.calls('POST', '/api/v1/fld/rounds/r2/lineage/carry').last.body),
          {'prevDefectId': 'b1d', 'status': 'INACCESSIBLE', 'reason': '(합성) 천장 마감재 미철거'});

      // 이미 지정된 결함: 정정(미발견으로) · 지우기(사유)
      await _tap(t, find.byKey(const ValueKey('match-carry-edit-c1d')));
      await _tap(t, find.byKey(const ValueKey('f-status')));
      await _tap(t, find.text('미발견').last);
      await t.enterText(find.byKey(const ValueKey('f-reason')), '');
      await _tap(t, find.byKey(const ValueKey('form-submit')));
      expect(jsonDecode(s.calls('POST', '/api/v1/fld/rounds/r2/lineage/carry').last.body), {'prevDefectId': 'c1d', 'status': 'DISAPPEARED'});
      await _tap(t, find.byKey(const ValueKey('match-carry-clear-c1d')));
      await t.enterText(find.byKey(const ValueKey('f-reason')), '(합성) 재조사 예정');
      await _tap(t, find.byKey(const ValueKey('form-submit')));
      expect(jsonDecode(s.calls('POST', '/api/v1/fld/rounds/r2/lineage/carry:clear').single.body), {'prevDefectId': 'c1d', 'reason': '(합성) 재조사 예정'});
    });

    testWidgets('QA(fld:lineage:link 없음): 보기만 — 연결 · 상태 버튼 없음', (t) async {
      await _pump(t, '/fld/rounds/r2/matching?prev=r1', roles: const ['QA']);
      expect(find.textContaining('PM · ENG 만'), findsOneWidget);
      expect(find.byKey(const ValueKey('match-link-n1')), findsNothing);
      expect(find.byKey(const ValueKey('match-carry-REPAIRED-b1d')), findsNothing);
      expect(find.byKey(const ValueKey('match-carry-edit-c1d')), findsNothing);
    });

    testWidgets('직전 회차가 없으면 안내(잠금에 승계 지정 불필요)', (t) async {
      final s = _server()
        ..json('GET', '/api/v1/fld/rounds/r2/lineage/matches',
            {'roundId': 'r2', 'previousRoundId': null, 'proposals': [], 'unmatchedNext': [], 'unmatchedPrev': [], 'lockPending': 0, 'alreadyLinked': []});
      await _pump(t, '/fld/rounds/r2/matching', server: s);
      expect(s.calls('GET', '/api/v1/fld/rounds/r2/lineage/matches'), hasLength(1));
      expect(find.textContaining('먼저 점검한 같은 시설물의 회차가 없습니다'), findsOneWidget);
    });

    testWidgets('오래된 미해결 절(사용자 결정 2026-12-04): 직전보다 오래된 회차의 접근 불가 결함 · KPI · 다시 지정 버튼 · 지정된 것은 정정', (t) async {
      final s = _server()
        ..on('GET', '/api/v1/fld/rounds/r2/lineage/matches', (_) => {
              ..._matches(),
              'staleOpen': [
                {
                  ..._pt('s0', 'CRK-0090', 'r0', 1, '2024-12-01', 0.12),
                  'stale': true, 'lastCarryRoundId': 'r1', 'lastCarryRoundNo': 2, 'lastCarryStatus': 'INACCESSIBLE',
                  'lastCarryReason': '(합성) 가설 비계 미설치', 'carryStatus': null,
                },
                {
                  ..._pt('s9', 'CRK-0091', 'r0', 1, '2024-12-01', 0.08),
                  'stale': true, 'lastCarryRoundId': 'r1', 'lastCarryRoundNo': 2, 'lastCarryStatus': 'INACCESSIBLE',
                  'lastCarryReason': '(합성) 천장 마감재', 'carryStatus': 'REPAIRED',
                },
              ],
              'stalePending': 1,
              'lockPending': 3,
            });
      await _pump(t, '/fld/rounds/r2/matching?prev=r1', server: s);
      expect(find.byKey(const ValueKey('match-stale-section')), findsOneWidget);
      expect(find.text('오래된 미해결 (2) — 직전보다 오래된 회차에서 접근 불가로 남은 결함'), findsOneWidget);
      expect(find.textContaining('마지막 승계 상태가 접근 불가'), findsOneWidget);
      expect(find.text('(합성) 가설 비계 미설치'), findsOneWidget);
      expect(find.text('오래된 미해결'), findsOneWidget, reason: 'KPI');
      expect(find.byKey(const ValueKey('stale-carry-edit-s9')), findsOneWidget);
      expect(find.byKey(const ValueKey('stale-carry-REPAIRED-s9')), findsNothing);

      await _tap(t, find.byKey(const ValueKey('stale-carry-DISAPPEARED-s0')));
      expect(jsonDecode(s.calls('POST', '/api/v1/fld/rounds/r2/lineage/carry').last.body), {'prevDefectId': 's0', 'status': 'DISAPPEARED'});
      await _tap(t, find.byKey(const ValueKey('stale-carry-INACCESSIBLE-s0')));
      await t.enterText(find.byKey(const ValueKey('f-reason')), '(합성) 비계 여전히 미설치');
      await _tap(t, find.byKey(const ValueKey('form-submit')));
      expect(jsonDecode(s.calls('POST', '/api/v1/fld/rounds/r2/lineage/carry').last.body),
          {'prevDefectId': 's0', 'status': 'INACCESSIBLE', 'reason': '(합성) 비계 여전히 미설치'});
    });

    testWidgets('오래된 미해결이 없으면 절을 숨긴다', (t) async {
      await _pump(t, '/fld/rounds/r2/matching?prev=r1');
      expect(find.byKey(const ValueKey('match-stale-section')), findsNothing);
    });
  });

  group('구역 잠금 422 (TC-FLD-011)', () {
    http.Response lock422(String code, List<Map<String, Object?>> issues) => http.Response.bytes(
          utf8.encode(jsonEncode({
            'type': 'about:blank', 'title': 'Unprocessable', 'status': 422, 'code': code, 'detail': '(합성) 잠금 불가',
            'reason': code == 'FLD-422-005' ? 'FLD_LINEAGE_CARRY_PENDING' : 'FLD_ZONE_NOT_READY', 'issues': issues,
            'roundId': 'r2', 'previousRoundId': 'r1', 'carryPending': issues.where((i) => i['kind'] == 'LINEAGE_CARRY_PENDING').length,
          })),
          422,
          headers: {'content-type': 'application/problem+json'},
        );
    Map<String, Object?> carryIssue(String id, String code) => {
          'kind': 'LINEAGE_CARRY_PENDING', 'defectId': id, 'defectCode': code, 'message': '(합성) 직전 회차 결함의 승계 상태 미지정',
          'roundId': 'r2', 'previousRoundId': 'r1', 'observedOn': '2025-12-01',
        };

    testWidgets('FLD-422-005: 미지정 목록 대화상자 → 회차 매칭으로(직전 회차 전달)', (t) async {
      final s = _server()..on('POST', '/api/v1/fld/zones/z1/lock', (_) => lock422('FLD-422-005', [carryIssue('a1', 'CRK-0001'), carryIssue('b1d', 'CRK-0002')]));
      await _pump(t, '/fld', server: s);
      await _tap(t, find.byKey(const ValueKey('fld-lock-z1')));
      expect(find.text('회차를 닫기 전에 승계 상태를 정하세요'), findsOneWidget);
      expect(find.textContaining('직전 회차 결함 2건의 승계 상태가 없습니다'), findsOneWidget);
      expect(find.text('CRK-0002'), findsOneWidget);
      expect(find.text('승계 상태 미지정'), findsNWidgets(2));
      await _tap(t, find.byKey(const ValueKey('fld-go-matching')));
      expect(find.text('회차 매칭 — 이전 회차 결함 승계'), findsOneWidget);
      expect(s.calls('GET', '/api/v1/fld/rounds/r2/lineage/matches').map((r) => r.url.queryParameters['prevRoundId']), ['r1'],
          reason: '422 의 previousRoundId 로 바로 읽음');
    });

    testWidgets('FLD-422-002(다른 사유와 섞임): 같은 대화상자에 두 종류 · 매칭 버튼, 다른 사유만이면 매칭 버튼 없음', (t) async {
      final s = _server()
        ..on('POST', '/api/v1/fld/zones/z1/lock', (_) => lock422('FLD-422-002', [
              {'kind': 'REQUIRED_MISSING', 'defectId': 'x', 'defectCode': 'SPA-0001', 'message': '(합성) 필수 측정값 누락'},
              carryIssue('a1', 'CRK-0001'),
            ]));
      await _pump(t, '/fld', server: s);
      await _tap(t, find.byKey(const ValueKey('fld-lock-z1')));
      expect(find.text('필수 측정 누락'), findsOneWidget);
      expect(find.text('승계 상태 미지정'), findsOneWidget);
      expect(find.byKey(const ValueKey('fld-go-matching')), findsOneWidget);
      await _tap(t, find.text('닫기'));

      s.json('GET', '/api/v1/fld/zones/z1/lock-check', {
        'zoneId': 'z1',
        'ready': false,
        'issues': [
          {'kind': 'OPEN_CONFLICT', 'defectCode': 'CRK-0001', 'message': '(합성) 미해결 충돌'}
        ],
      });
      await _tap(t, find.byKey(const ValueKey('fld-lock-check-z1')));
      expect(find.text('잠금을 막는 사유'), findsOneWidget);
      expect(find.byKey(const ValueKey('fld-go-matching')), findsNothing);
    });

    testWidgets('FLD-422-005 에 오래된 미해결(stale) 항목: 종류 "오래된 미해결" · 두 설명(직전 1건 · 오래된 1건)', (t) async {
      final s = _server()
        ..on('POST', '/api/v1/fld/zones/z1/lock', (_) => lock422('FLD-422-005', [
              carryIssue('a1', 'CRK-0001'),
              {...carryIssue('s0', 'CRK-0090'), 'stale': true, 'lastCarryRoundId': 'r1', 'lastCarryStatus': 'INACCESSIBLE'},
            ]));
      await _pump(t, '/fld', server: s);
      await _tap(t, find.byKey(const ValueKey('fld-lock-z1')));
      expect(find.textContaining('직전 회차 결함 1건의 승계 상태가 없습니다'), findsOneWidget);
      expect(find.textContaining('접근 불가로 남은 결함 1건도'), findsOneWidget);
      expect(find.text('오래된 미해결'), findsOneWidget);
      expect(find.text('승계 상태 미지정'), findsOneWidget);
      expect(find.byKey(const ValueKey('fld-go-matching')), findsOneWidget);
    });

    testWidgets('설정 off(lock-requires-carry=false): 잠금 200 + warnings → 경고 알림(감사 로그 안내)', (t) async {
      final s = _server()
        ..json('POST', '/api/v1/fld/zones/z1/lock', {
          'id': 'z1', 'status': 'LOCKED',
          'warnings': [carryIssue('a1', 'CRK-0001'), carryIssue('b1d', 'CRK-0002')],
        });
      await _pump(t, '/fld', server: s);
      await _tap(t, find.byKey(const ValueKey('fld-lock-z1')));
      expect(find.textContaining('승계 미지정 2건은 설정(lock-requires-carry=false)으로 통과'), findsOneWidget);
    });

    test('잠금 사유 종류 표시: 승계 미지정은 ARB, 나머지는 코드 라벨', () {
      expect(lockIssueKindText(_t('ko'), 'LINEAGE_CARRY_PENDING'), '승계 상태 미지정');
      expect(lockIssueKindText(_t('en'), 'LINEAGE_CARRY_PENDING'), 'Succession state not set');
      expect(lockIssueKindText(_t('ko'), 'OPEN_CONFLICT'), '미해결 충돌');
      expect(lockIssueText(_t('ko'), {'kind': 'LINEAGE_CARRY_PENDING', 'stale': true}), '오래된 미해결');
      expect(lockIssueText(_t('en'), {'kind': 'LINEAGE_CARRY_PENDING', 'stale': true}), 'Older unresolved');
      expect(lockIssueText(_t('ko'), {'kind': 'LINEAGE_CARRY_PENDING', 'stale': false}), '승계 상태 미지정');
    });
  });

  testWidgets('결함 진행 상세 → 회차 매칭(기준 결함의 회차)', (t) async {
    final (_, s) = await _pump(t, '/defect-trend/defects/d3');
    await _tap(t, find.byKey(const ValueKey('trend-open-matching')));
    expect(find.text('회차 매칭 — 이전 회차 결함 승계'), findsOneWidget);
    expect(s.calls('GET', '/api/v1/fld/rounds/r2/lineage/matches'), isNotEmpty);
  });
}
