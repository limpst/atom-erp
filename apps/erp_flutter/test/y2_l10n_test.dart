import 'dart:convert';
import 'dart:io';

import 'package:erp_flutter/app/app.dart';
import 'package:erp_flutter/app/locale_state.dart';
import 'package:erp_flutter/app/storage.dart';
import 'package:erp_flutter/auth/auth_state.dart';
import 'package:erp_flutter/auth/dev_users.dart';
import 'package:erp_flutter/features/hrq/hrq_input_api.dart';
import 'package:erp_flutter/features/hrq/hrq_l10n.dart';
import 'package:erp_flutter/features/hrq/hrq_pages.dart';
import 'package:erp_flutter/features/hrq/standard_workplace_page.dart';
import 'package:erp_flutter/l10n/l10n.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

import '../tool/count_ko_literals.dart';
import 'helpers.dart';

/// 묶음 Y2(2026-12-04): 업무 화면 다국어 1차 — sal · fac · eqp · dem · hrq · aip · drone · crack_review · labeling · projects · admin · home(대시보드).
/// ARB 키(접두사 = 모듈) · 남은 한국어 리터럴 상한 · 세 언어 × 360/1280 px 화면 넘침 없음 · en/vi 화면에 한글 문구가 남지 않음.
Map<String, dynamic> _arb(String lang) => (jsonDecode(File('lib/l10n/app_$lang.arb').readAsStringSync()) as Map).cast<String, dynamic>();

Iterable<String> _keys(Map<String, dynamic> arb) => arb.keys.where((k) => !k.startsWith('@'));

/// 접두사 → 키 수(이번 묶음에서 더한 키). 다른 접두사와 겹치지 않는다.
const _prefixKeys = <String, int>{
  'home': 14,
  'prj': 59,
  'adm': 66,
  'sal': 295,
  'fac': 71,
  'eqp': 51,
  'dem': 115,
  'hrq': 267,
  'aip': 42,
  'drone': 130,
  'crack': 90,
  'labeling': 120,
};

/// 폴더 → 남은 한국어 리터럴 상한(tool/count_ko_literals.dart). 남은 것은 서버 코드 값 · 서버 문구 비교 · 한국어 입력 파서 등(docs/I18N.md).
/// 늘면 실패한다 — 새 화면 문구는 ARB 로 넣는다.
const _literalCap = <String, int>{
  'lib/features/home': 0,
  'lib/features/projects': 0,
  'lib/features/admin': 0,
  'lib/features/sal': 0,
  'lib/features/fac': 2,
  'lib/features/eqp': 0,
  'lib/features/dem': 1,
  'lib/features/hrq': 32,
  'lib/features/aip': 0,
  'lib/features/drone': 1,
  'lib/features/crack_review': 1,
  'lib/features/labeling': 0,
};

/// 대상 화면(경로). 탭이 있는 화면은 탭마다.
const _routes = [
  '/', '/projects', '/projects/p1',
  '/admin/sales-group', '/admin/qa-reviewers', '/admin/labor-rates',
  '/sal/estimates', '/sal/pipeline', '/sal/pipeline?tab=notices', '/sal/pipeline?tab=sim', '/sal/pipeline?tab=due', '/sal/due-leads',
  '/fac/buildings', '/fac/buildings/b1', '/fac/dues',
  '/eqp/equipment', '/eqp/reservations',
  '/dem', '/dem/logs',
  '/hrq/timesheets', '/hrq/people', '/hrq/compliance', '/hrq/month-close', '/hrq/standard-workplace', '/hrq/disability', '/hrq/wages', '/hrq/imports',
  '/aip', '/aip?tab=models', '/aip?tab=suggestions', '/aip?tab=audit', '/aip/crack-review', '/aip/labeling', '/aip/label-review',
  '/drone', '/drone/plans/d1', '/drone/videos/v1', '/drone/frames/a1/review',
];

const _allRoles = ['EXEC', 'SALES', 'PM', 'ENG', 'QA', 'ADMIN', 'LABELER', 'SYSADMIN', 'EMPLOYEE', 'FIN', 'AUDITOR'];

/// 합성 자료(실제 회사 · 개인 정보 아님)
FakeServer _server() => FakeServer()
  ..json('GET', '/api/v1/core/projects', [
    {'id': 'p1', 'projectNo': 'PRJ-2026-0001', 'name': 'Synthetic project', 'serviceType': 'PRECISE_DIAG', 'clientId': 'c1', 'status': 'IN_PROGRESS', 'contractAmount': 50000000, 'version': 1},
  ])
  ..json('GET', '/api/v1/core/clients', [
    {'id': 'c1', 'clientNo': 'C-0001', 'name': 'Synthetic client', 'clientType': 'PRIVATE'}
  ]);

/// 행이 있는 화면(fac · eqp · dem) — 표 · 배지 · 탭이 실제 자료로 그려질 때 넘침이 없는지. 합성 자료(서버 값은 한국어 그대로 둔다).
FakeServer _richServer() {
  final s = _server();
  final data = <String, Object?>{
    '/api/v1/fac/buildings': [
      {'id': 'b1', 'name': '(합성) 한빛빌딩', 'dongName': 'A동', 'roadAddress': '(합성) 서울 중구 세종대로 1', 'mainPurposeNm': '업무시설', 'structureNm': 'RC', 'grossFloorArea': 1234.5, 'floorsAbove': 10, 'floorsBelow': 2, 'status': 'ACTIVE', 'dataSource': 'MANUAL'}
    ],
    '/api/v1/fac/buildings/b1': {'id': 'b1', 'name': '(합성) 한빛빌딩', 'dongName': 'A동', 'roadAddress': '(합성) 서울', 'status': 'ACTIVE', 'dataSource': 'MANUAL', 'useRestrictionFlag': false},
    '/api/v1/fac/buildings/b1/nodes': [
      {'code': 'B1', 'name': '(합성) 지하', 'nodeType': 'FLOOR', 'floorLevel': -1, 'path': 'b1.B1', 'children': []}
    ],
    '/api/v1/fac/dues': [
      {'buildingId': 'b1', 'daysLeft': 12, 'buildingName': '(합성) 한빛빌딩', 'dongName': 'A동', 'roadAddress': '(합성) 서울', 'inspectionType': 'REGULAR', 'dueDate': '2026-12-15', 'status': 'OPEN'}
    ],
    '/api/v1/eqp/equipment': [
      {'id': 'e1', 'code': 'EQ-001', 'typeCode': 'NDT-RH', 'typeName': '(합성) 반발경도계', 'manufacturer': 'X', 'model': 'Y', 'serialNo': 'S1', 'status': 'AVAILABLE', 'dailyRate': 50000}
    ],
    '/api/v1/eqp/calibration-status': [
      {'equipmentId': 'e1', 'code': 'EQ-001', 'typeCode': 'NDT-RH', 'typeName': '(합성) 반발경도계', 'calStatus': 'DUE_SOON', 'nextDueOn': '2026-12-20', 'daysLeft': 16, 'status': 'AVAILABLE'}
    ],
    '/api/v1/eqp/reservations': [
      {'id': 'r1', 'equipment_id': 'e1', 'project_id': 'p1', 'from_date': '2026-12-01', 'to_date': '2026-12-05', 'status': 'REQUESTED', 'conditional': true, 'requested_by': 'u1'}
    ],
    '/api/v1/dem/projects': [
      {'projectId': 'p1', 'status': 'ACTIVE', 'workPackages': [
        {'id': 'w1', 'packageType': 'DEMOLITION_SUPERVISION', 'supervisorGap': true}
      ]}
    ],
    '/api/v1/dem/work-packages/w1/supervisors': {
      'alerts': [{'kind': 'CREDENTIAL_EXPIRED', 'employeeId': 'u1', 'resolvedAt': null}],
      'assignments': [{'id': 'a1', 'employeeId': 'u1', 'role': 'CHIEF', 'validFrom': '2026-01-01', 'status': 'ACTIVE', 'hrqCheckSnapshot': {'qualified': true, 'credentials': [{'typeCode': 'C1', 'status': 'VALID'}]}}],
    },
    '/api/v1/dem/work-packages/w1/daily-logs': [
      {'id': 'l1', 'logDate': '2026-12-01', 'phaseCode': 'TEMPORARY', 'progressPct': 10, 'workersCount': 5, 'authorId': 'u1', 'status': 'LOCKED', 'lateSync': true, 'amendments': 1, 'pendingAmendments': 1}
    ],
    '/api/v1/dem/daily-logs/l1': {'id': 'l1', 'logDate': '2026-12-01', 'status': 'LOCKED', 'amendments': [
      {'id': 'm1', 'fieldPath': 'workersCount', 'newValue': 6, 'status': 'PENDING', 'amendedBy': 'u1'}
    ]},
    '/api/v1/dem/checklist-templates/TEMPORARY': {'phaseCode': 'TEMPORARY', 'versionNo': 1, 'effectiveFrom': '2026-01-01', 'example': true, 'items': [
      {'id': 'i1', 'seq': 1, 'title': '(합성) 가설 울타리', 'photoRequired': true}
    ]},
  };
  for (final MapEntry(key: path, value: v) in data.entries) {
    s.json('GET', path, v);
  }
  return s;
}

const _richRoutes = ['/projects/p1', '/fac/buildings', '/fac/buildings/b1', '/fac/dues', '/eqp/equipment', '/eqp/reservations', '/dem', '/dem/logs?wp=w1&log=l1'];

/// pumpAndSettle 대신 정해진 만큼만 그린다. /dem/logs 는 작업 패키지를 고르면 프레임을 계속 예약한다(묶음 Y2 전부터 그렇다 — ko 에서도 같음).
Future<void> _settle(WidgetTester t) async {
  for (var i = 0; i < 20; i++) {
    await t.pump(const Duration(milliseconds: 100));
  }
}

/// 화면에 그려진 글자 전부(RichText · EditableText)
List<String> _renderedTexts(WidgetTester t) => [
      for (final w in t.widgetList<RichText>(find.byType(RichText))) w.text.toPlainText(),
      for (final w in t.widgetList<EditableText>(find.byType(EditableText))) w.controller.text,
    ];

/// 데이터라 번역하지 않는 한글(합성 dev 사용자 이름 · 메모)
final _dataTexts = {for (final u in devUsers) ...[u.name, if (u.note != null) u.note!, if (u.clientName != null) u.clientName!]};

void main() {
  tearDown(() => AppLocale.set(const Locale('ko'), rebuild: false));

  group('Y2 ARB 키', () {
    final ko = _arb('ko'), en = _arb('en'), vi = _arb('vi');

    test('접두사별 키 수 · ko description · en/vi NEEDS_REVIEW · en/vi 에 한글 없음', () {
      for (final MapEntry(key: p, value: n) in _prefixKeys.entries) {
        final keys = _keys(ko).where((k) => k.startsWith(p) && k.length > p.length && k[p.length].toUpperCase() == k[p.length]).toList();
        expect(keys.length, n, reason: '$p… 키 수');
        for (final k in keys) {
          expect((ko['@$k'] as Map)['description'], isNotEmpty, reason: k);
          for (final (lang, arb) in [('en', en), ('vi', vi)]) {
            expect(arb[k], isA<String>(), reason: '$lang $k');
            expect((arb['@$k'] as Map)['x-review'], isIn(['NEEDS_REVIEW', 'REVIEWED']), reason: '$lang $k'); // 검수 도구(tool/l10n_review.dart)가 REVIEWED 로 바꾼다
            expect(RegExp('[가-힣]').hasMatch(arb[k] as String), isFalse, reason: '$lang $k 에 한글이 남음: ${arb[k]}');
          }
        }
      }
    });

    test('기술 용어는 en · vi 에도 그대로(EVM · QUBO · OIDC · CSV · tus · PM · QA · AI · SLA · PDF · DXF · HWPX · KPI)', () {
      final terms = ['EVM', 'QUBO', 'OIDC', 'CSV', 'tus', 'PM', 'QA', 'AI', 'SLA', 'PDF', 'DXF', 'HWPX', 'KPI'];
      for (final k in _keys(ko).where((k) => _prefixKeys.keys.any(k.startsWith))) {
        for (final term in terms) {
          final re = RegExp('(?<![A-Za-z])${RegExp.escape(term)}(?![A-Za-z])');
          if (!re.hasMatch(ko[k] as String)) continue;
          expect(re.hasMatch(en[k] as String), isTrue, reason: 'en $k 에 $term 없음: ${en[k]}');
          expect(re.hasMatch(vi[k] as String), isTrue, reason: 'vi $k 에 $term 없음: ${vi[k]}');
        }
      }
    });
  });

  group('hrq 코드 라벨 표(HrqLabelMap)', () {
    final maps = <String, HrqLabelMap>{
      'severityLabels': severityLabels,
      'disabilityEventLabels': disabilityEventLabels,
      'inputSourceLabels': inputSourceLabels,
      'importActionLabels': importActionLabels,
      'importKindLabels': importKindLabels,
      'empStatusLabel': empStatusLabel,
      'swCheckLabels': swCheckLabels,
      'swStatusLabels': swStatusLabels,
    };

    test('ARB ko = 표의 한국어 원본 · en · vi 값 있음(한글 없음)', () {
      for (final MapEntry(key: name, value: m) in maps.entries) {
        for (final code in m.keys) {
          expect(m.tr(koStrings, code), m.ko[code], reason: '$name.$code ko');
          for (final lang in ['en', 'vi']) {
            final v = m.tr(lookupAppLocalizations(Locale(lang)), code);
            expect(v, isNotNull, reason: '$lang $name.$code');
            expect(RegExp('[가-힣]').hasMatch(v!), isFalse, reason: '$lang $name.$code: $v');
          }
        }
      }
    });

    test('m[code] 는 현재 언어를 따른다 · ko 는 원본 그대로 · 읽기 전용', () {
      expect(swStatusLabels['PASS'], '충족');
      AppLocale.set(const Locale('en'), rebuild: false);
      expect(swStatusLabels['PASS'], swStatusLabels.tr(lookupAppLocalizations(const Locale('en')), 'PASS'));
      expect(swStatusLabels['PASS'], isNot('충족'));
      expect(swStatusLabels['NOPE'], isNull);
      expect(() => (swStatusLabels as Map<String, String>)['X'] = 'y', throwsUnsupportedError);
    });
  });

  group('남은 한국어 리터럴(tool/count_ko_literals.dart)', () {
    test('폴더별 상한을 넘지 않는다', () {
      for (final MapEntry(key: dir, value: cap) in _literalCap.entries) {
        expect(countKoLiterals(dir), lessThanOrEqualTo(cap), reason: '$dir — 새 화면 문구는 ARB 로(docs/I18N.md)');
      }
    });

    test('세는 도구: 주석 제외 · 보간 안 리터럴 · raw · 세 따옴표', () {
      const src = """
// '주석'
/// '문서 주석'
/* '블록 주석' */
final a = '하나';
final b = "둘 \${x ? '셋' : 'abc'} 넷";
final c = r'다섯\\d';
final d = '''여섯
일곱''';
final e = 'abc';
""";
      expect([for (final (_, s) in koLiterals(src)) s], ['하나', '셋', r'둘 ${…} 넷', r'다섯\d', '여섯\n일곱']);
    });
  });

  for (final lang in ['ko', 'en', 'vi']) {
    for (final w in [360.0, 1280.0]) {
      testWidgets('$lang ${w.toInt()}px: 대상 화면 ${_routes.length}개 — 예외 · 넘침 없음${lang == 'ko' ? '' : ' · 한글 문구 없음'}', (t) async {
        final store = MemoryStore();
        final hangul = RegExp('[가-힣]');
        final left = <String>{};
        for (final r in _routes) {
          store.data[LocaleState.key] = lang;
          store.data[AuthState.devKey] = jsonEncode(const Session(actorId: '00000000-0000-7000-8000-000000000009', name: 'All roles', roles: _allRoles).toJson());
          t.view.physicalSize = Size(w, 1000);
          t.view.devicePixelRatio = 1;
          final deps = AppDeps.create(store: store, client: _server().api(), mode: AuthMode.dev);
          await deps.init();
          await t.pumpWidget(ErpApp(key: ValueKey('$lang$r'), deps: deps, initialRoute: r));
          await t.pumpAndSettle();
          expect(t.takeException(), isNull, reason: '$lang $r ${w.toInt()}px');
          expect(AppLocale.languageCode, lang);
          if (lang != 'ko') {
            for (final s in _renderedTexts(t)) {
              if (hangul.hasMatch(s) && !_dataTexts.any(s.contains)) left.add('$r: $s');
            }
          }
        }
        t.view.reset();
        expect(left, isEmpty, reason: '$lang 화면에 남은 한글 문구');
      });

      testWidgets('$lang ${w.toInt()}px: 자료가 있는 화면 ${_richRoutes.length}개 · 탭 전부 — 예외 · 넘침 없음', (t) async {
        final store = MemoryStore();
        for (final r in _richRoutes) {
          store.data[LocaleState.key] = lang;
          store.data[AuthState.devKey] = jsonEncode(const Session(actorId: '00000000-0000-7000-8000-000000000009', name: 'All roles', roles: _allRoles).toJson());
          t.view.physicalSize = Size(w, 1000);
          t.view.devicePixelRatio = 1;
          final deps = AppDeps.create(store: store, client: _richServer().api(), mode: AuthMode.dev);
          await deps.init();
          await t.pumpWidget(ErpApp(key: ValueKey('rich$lang$r'), deps: deps, initialRoute: r));
          await _settle(t);
          expect(t.takeException(), isNull, reason: '$lang $r ${w.toInt()}px');
          final tabs = find.byType(Tab).evaluate().length;
          for (var i = 0; i < tabs; i++) {
            await t.tap(find.byType(Tab).at(i), warnIfMissed: false);
            await _settle(t);
            expect(t.takeException(), isNull, reason: '$lang $r 탭 $i ${w.toInt()}px');
          }
        }
        t.view.reset();
      });
    }
  }

  testWidgets('ko 문구는 예전 그대로 · en/vi 는 번역(대시보드 · 점검 도래)', (t) async {
    Future<void> open(String lang, String route) async {
      final store = MemoryStore()..data[LocaleState.key] = lang;
      store.data[AuthState.devKey] = jsonEncode(const Session(actorId: '00000000-0000-7000-8000-000000000009', name: 'All roles', roles: _allRoles).toJson());
      t.view.physicalSize = const Size(1280, 1000);
      t.view.devicePixelRatio = 1;
      final deps = AppDeps.create(store: store, client: _richServer().api(), mode: AuthMode.dev);
      await deps.init();
      await t.pumpWidget(ErpApp(key: ValueKey('$lang$route'), deps: deps, initialRoute: route));
      await t.pumpAndSettle();
    }

    addTearDown(t.view.reset);
    await open('ko', '/');
    expect(find.text('모든 데이터는 합성(가짜) 데이터입니다.'), findsOneWidget);
    await open('ko', '/fac/dues');
    expect(find.text('법정 점검 도래 목록'), findsOneWidget);
    expect(find.text('180일 이내'), findsOneWidget);
    await open('en', '/fac/dues');
    expect(find.text('Statutory inspection dues'), findsOneWidget);
    expect(find.text('Within 180 days'), findsOneWidget);
    final vi = lookupAppLocalizations(const Locale('vi'));
    await open('vi', '/');
    expect(find.text(vi.homeSyntheticNotice), findsOneWidget);
  });
}
