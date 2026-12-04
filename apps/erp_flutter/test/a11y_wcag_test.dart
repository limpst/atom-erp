import 'dart:convert';
import 'dart:io';

import 'package:erp_flutter/api/erp_api.dart';
import 'package:erp_flutter/app/app.dart';
import 'package:erp_flutter/app/nav.dart';
import 'package:erp_flutter/app/storage.dart';
import 'package:erp_flutter/app/theme.dart';
import 'package:erp_flutter/auth/auth_state.dart';
import 'package:erp_flutter/auth/dev_users.dart';
import 'package:erp_flutter/features/fld/blob_store.dart';
import 'package:erp_flutter/features/fld/fld_field_page.dart';
import 'package:erp_flutter/features/fld/offline_queue.dart';
import 'package:erp_flutter/features/fld/photo_picker.dart';
import 'package:erp_flutter/features/fld/sheet_view.dart';
import 'package:erp_flutter/widgets/a11y.dart';
import 'package:erp_flutter/widgets/common.dart';
import 'package:erp_flutter/widgets/data_table_view.dart';
import 'package:erp_flutter/widgets/line_chart.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:provider/provider.dart';

import 'a11y_helpers.dart';
import 'helpers.dart';

/// WCAG 2.2 AA 점검 시험 — 기준 항목 표는 docs/ACCESSIBILITY_WCAG.md

const _allRoles = ['EXEC', 'SALES', 'PM', 'ENG', 'QA', 'ADMIN', 'LABELER', 'SYSADMIN', 'EMPLOYEE', 'FIN', 'AUDITOR'];

final _projects = [
  {'id': 'p1', 'projectNo': 'PRJ-2026-0002', 'name': '(합성) 나 프로젝트', 'serviceType': 'PRECISE_DIAG', 'clientId': 'c1', 'status': 'IN_PROGRESS', 'contractAmount': 50000000, 'version': 1},
  {'id': 'p2', 'projectNo': 'PRJ-2026-0001', 'name': '(합성) 가 프로젝트', 'serviceType': 'PRECISE_INSP', 'clientId': 'c1', 'status': 'PLANNED', 'contractAmount': 90000000, 'version': 1},
];

final _routes = [
  for (final g in nav)
    for (final i in g.items)
      if (i.path != null) i.path!,
  '/projects/p1', '/reports/r1', '/reports/r1/revisions/v1', '/fac/buildings/b1',
];

Future<FakeServer> _pumpRoute(WidgetTester t, String route, {Size size = const Size(1400, 1000), MemoryStore? store}) async {
  t.view.physicalSize = size;
  t.view.devicePixelRatio = 1;
  final st = store ?? MemoryStore();
  st.data[AuthState.devKey] = jsonEncode(const Session(actorId: '00000000-0000-7000-8000-000000000009', name: '전체 역할', roles: _allRoles).toJson());
  final s = FakeServer();
  s.json('GET', '/api/v1/core/projects', _projects);
  final deps = AppDeps.create(store: st, client: s.api(), mode: AuthMode.dev);
  await deps.init();
  await t.pumpWidget(ErpApp(key: ValueKey('$route-$size'), deps: deps, initialRoute: route));
  await t.pumpAndSettle();
  return s;
}

/// 지금 focus 가 [finder] 의 위젯(또는 그 안)에 있는가
bool _focusIn(WidgetTester t, Finder finder) {
  final ctx = FocusManager.instance.primaryFocus?.context;
  if (ctx == null) return false;
  final target = t.element(finder);
  var found = false;
  if (identical(ctx, target)) return true;
  ctx.visitAncestorElements((e) {
    if (identical(e, target)) {
      found = true;
      return false;
    }
    return true;
  });
  return found;
}

void main() {
  // ---------------------------------------------------------------- 1.4.3 · 1.4.11 대비 (색 값으로 계산)
  group('대비 — WCAG 상대 휘도 공식', () {
    test('계산식 자체: 검정/흰색 21:1, 같은 색 1:1, #767676/흰색 ≈ 4.54', () {
      expect(contrastRatio(const Color(0xFF000000), const Color(0xFFFFFFFF)), closeTo(21, 0.01));
      expect(contrastRatio(const Color(0xFF336699), const Color(0xFF336699)), closeTo(1, 0.001));
      expect(contrastRatio(const Color(0xFF767676), const Color(0xFFFFFFFF)), closeTo(4.54, 0.01));
    });

    for (final b in Brightness.values) {
      test('테마 ${b.name}: 글자 4.5:1 · 그래픽 3:1', () {
        final th = buildTheme(b);
        final s = th.colorScheme;
        final card = th.cardTheme.color ?? s.surfaceContainerLow;
        final backgrounds = {'surface': s.surface, 'scaffold': th.scaffoldBackgroundColor, 'card': card};
        // 본문 글자
        for (final e in backgrounds.entries) {
          expectTextContrast(s.onSurface, e.value, what: '${b.name} onSurface/${e.key}');
          expectTextContrast(s.onSurfaceVariant, e.value, what: '${b.name} onSurfaceVariant/${e.key}(보조 글자 · 메뉴 묶음 제목)');
          expectTextContrast(s.primary, e.value, what: '${b.name} primary 글자(TextButton)/${e.key}');
          expectTextContrast(s.error, e.value, what: '${b.name} error 글자/${e.key}');
          // 입력 칸 테두리 · 구분선(그래픽)
          expectGraphicContrast(s.outline, e.value, what: '${b.name} outline(입력 칸 테두리)/${e.key}');
        }
        expectTextContrast(s.onPrimary, s.primary, what: '${b.name} FilledButton');
        expectTextContrast(s.onSurfaceVariant, s.surfaceContainerHighest, what: '${b.name} 표 머리');
        expectTextContrast(s.onSurface, s.surfaceContainerHighest, what: '${b.name} 표 머리(굵은 글자)');
        expectTextContrast(s.onError, s.error, what: '${b.name} 오류 SnackBar');
        expectTextContrast(s.onErrorContainer, s.errorContainer, what: '${b.name} ProblemBox');
        expectTextContrast(s.onPrimaryContainer, s.primaryContainer, what: '${b.name} 진행 단계 Chip(현재)');
        expectTextContrast(s.onInverseSurface, s.inverseSurface, what: '${b.name} 기본 SnackBar');
        // 상태 배지: 같은 색 12 % 배경 위 같은 색 글자 · KPI 값
        for (final tone in Tone.values) {
          final c = toneColorOf(s, tone);
          for (final e in backgrounds.entries) {
            expectTextContrast(c, c.withValues(alpha: 0.12), under: e.value, what: '${b.name} 배지 ${tone.name}/${e.key}');
            expectTextContrast(c, c.withValues(alpha: 0.10), under: e.value, what: '${b.name} Banner2 ${tone.name}/${e.key}');
          }
        }
        // 차트 선: 화면 파일에 하드코딩된 색을 LineChart 가 보정한 결과
        for (final c in [Colors.blue, Colors.green, Colors.red, Colors.purple, Colors.orange, Colors.teal]) {
          expectGraphicContrast(ensureContrast(c, card), card, what: '${b.name} 차트 선 $c');
        }
        // focus 표시 색이 정해져 있는지(2.4.7)
        expect(th.focusColor, s.primary.withValues(alpha: 0.24));
      });
    }

    test('도면 핀: 상태 색(보정 후) · 흰 테두리 · 검정 테두리 그래픽 3:1', () {
      for (final c in [Colors.orange, Colors.green, Colors.blue, Colors.amber, Colors.amber.shade800, Colors.red]) {
        expectGraphicContrast(ensureContrast(c, Colors.white), Colors.white, what: '핀 $c / 흰 테두리');
      }
      expectGraphicContrast(Colors.black87, Colors.white, what: '검정 테두리 / 흰 테두리');
      // 현장 화면 사진 오류 SnackBar
      expectTextContrast(Colors.white, const Color(0xFFB71C1C), what: '사진 오류 SnackBar');
    });

    test('AI 제안 박스 라벨: 박스 색 위 글자(검정 · 흰색 중 큰 쪽) 4.5:1', () {
      for (final c in [Colors.green.shade600, Colors.red.shade400, Colors.grey, Colors.orange.shade700]) {
        expectTextContrast(onColor(c), c, what: '박스 라벨 $c');
      }
    });
  });

  // ---------------------------------------------------------------- 1.4.4 글자 크기 200 %
  for (final size in const [Size(1400, 1000), Size(420, 900), Size(320, 800)]) {
    testWidgets('1.4.4 · 1.4.10 글자 200 %: 모든 메뉴 화면 넘침 · 예외 없음 ${size.width.toInt()}px (${_routes.length}개)', (t) async {
      setTextScale(t, 2.0);
      final store = MemoryStore();
      for (final r in _routes) {
        await _pumpRoute(t, r, size: size, store: store);
        expect(t.takeException(), isNull, reason: '$r 200 %');
      }
      t.view.reset();
    });
  }

  testWidgets('1.4.4 글자 200 %: 공용 부품(표 · 배지 · KPI · 차트 · 섹션) 좁은 폭', (t) async {
    setTextScale(t, 2.0);
    t.view.physicalSize = const Size(360, 1600);
    t.view.devicePixelRatio = 1;
    addTearDown(t.view.reset);
    await t.pumpWidget(MaterialApp(
      theme: buildTheme(Brightness.light),
      home: Scaffold(
        body: PageScaffold(title: '아주 긴 화면 제목 — 글자 200 % 확인용', actions: [FilledButton(onPressed: () {}, child: const Text('긴 이름의 동작 버튼'))], children: [
          const Wrap(spacing: 8, runSpacing: 8, children: [Kpi('미달 인원', '3명', tone: Tone.danger), Kpi('충족률', '97.5 %', tone: Tone.ok)]),
          const Banner2('긴 안내 문장이 두 줄 이상으로 접혀도 넘치지 않아야 한다', tone: Tone.warn),
          Section(title: '표', actions: const [StatusBadge('검토 대기', tone: Tone.warn)], child: DataTableView<int>(rows: const [1, 2], columns: [Col('번호', (v) => v), Col('아주 긴 열 이름', (v) => '값 $v')])),
          LineChart(xLabels: const ['01', '02', '03'], yTitle: '인원 (명)', series: const [Series('필요 인원(명)', [3, 4, 5], Colors.blue)]),
          const KvList({'건물': '(합성) 가 빌딩', '주소': '(합성) 서울시 어딘가 아주 긴 주소 문자열 123'}),
        ]),
      ),
    ));
    await t.pumpAndSettle();
    expect(t.takeException(), isNull);
  });

  // ---------------------------------------------------------------- 2.5.8 · 4.1.2 · 1.4.3 Flutter guideline
  for (final r in ['/', '/inbox', '/projects', '/hrq/timesheets', '/fld', '/fld/field', '/aip', '/reports', '/fcd/cases', '/eqp/equipment']) {
    testWidgets('guideline(터치 48dp · 라벨 · 글자 대비) $r', (t) async {
      await _pumpRoute(t, r);
      await expectA11yGuidelines(t);
      t.view.reset();
    });
  }

  testWidgets('guideline 어두운 테마: 프로젝트 · 내 할 일', (t) async {
    for (final r in ['/projects', '/inbox']) {
      final store = MemoryStore()..data['atom-erp.theme'] = 'dark';
      await _pumpRoute(t, r, store: store);
      expect(Theme.of(t.element(find.byKey(const ValueKey('side-nav')))).brightness, Brightness.dark);
      await expectA11yGuidelines(t);
    }
    t.view.reset();
  });

  // ---------------------------------------------------------------- 2.4.1 · 2.1.1 · 2.4.7 키보드
  testWidgets('2.4.1 첫 Tab = 본문으로 건너뛰기(보일 때만 보임) → Enter 로 본문 첫 칸', (t) async {
    await _pumpRoute(t, '/projects');
    final link = find.byKey(const ValueKey('skip-to-content'));
    double opacity() => t.widget<Opacity>(find.ancestor(of: link, matching: find.byType(Opacity)).first).opacity;
    expect(opacity(), 0, reason: 'focus 전에는 보이지 않음');
    await tabTimes(t, 1);
    expect(_focusIn(t, link), isTrue, reason: '첫 Tab 은 건너뛰기 링크');
    await t.pumpAndSettle();
    expect(opacity(), 1);
    await t.sendKeyEvent(LogicalKeyboardKey.enter);
    await t.pumpAndSettle();
    expect(_focusIn(t, find.byKey(const ValueKey('side-nav'))), isFalse, reason: '메뉴가 아니라 본문');
    expect(_focusIn(t, find.byType(DataTableView<dynamic>).hitTestable().evaluate().isEmpty ? find.byType(ListView).last : find.byType(ListView).last), isTrue,
        reason: '본문(PageScaffold) 안');
    t.view.reset();
  });

  testWidgets('2.1.1 표 머리 정렬을 키보드로(Tab → Space ▲ → Enter ▼) · 화면 낭독기 값', (t) async {
    final h = t.ensureSemantics();
    await _pumpRoute(t, '/projects');
    final th = find.byKey(const ValueKey('th-번호'));
    var n = 0;
    while (!_focusIn(t, th) && n < 120) {
      await tabTimes(t, 1);
      n++;
    }
    expect(_focusIn(t, th), isTrue, reason: 'Tab 으로 표 머리에 닿는다($n 번)');
    await t.sendKeyEvent(LogicalKeyboardKey.space);
    await t.pumpAndSettle();
    expect(find.text(' ▲'), findsOneWidget);
    expect(find.bySemanticsLabel('번호 열'), findsOneWidget);
    expect(t.getSemantics(find.bySemanticsLabel('번호 열')).value, '오름차순 정렬됨');
    await t.sendKeyEvent(LogicalKeyboardKey.enter);
    await t.pumpAndSettle();
    expect(find.text(' ▼'), findsOneWidget);
    expect(t.getSemantics(find.bySemanticsLabel('번호 열')).value, '내림차순 정렬됨');
    h.dispose();
    t.view.reset();
  });

  testWidgets('2.1.1 사이드 메뉴를 키보드로: Tab 으로 "프로젝트" → Enter 로 이동', (t) async {
    await _pumpRoute(t, '/');
    final item = find.ancestor(of: find.text('프로젝트'), matching: find.byType(ListTile)).first;
    var n = 0;
    while (!_focusIn(t, item) && n < 40) {
      await tabTimes(t, 1);
      n++;
    }
    expect(_focusIn(t, item), isTrue);
    await t.sendKeyEvent(LogicalKeyboardKey.enter);
    await t.pumpAndSettle();
    expect(find.text('PRJ-2026-0002'), findsOneWidget);
    t.view.reset();
  });

  // ---------------------------------------------------------------- 1.1.1 · 1.4.1 · 2.5.7 비텍스트 · 색 · 끌기
  testWidgets('1.1.1 차트: 요약 문장 Semantics · 계열마다 다른 점 모양', (t) async {
    final h = t.ensureSemantics();
    await t.pumpWidget(MaterialApp(
      theme: buildTheme(Brightness.light),
      home: Scaffold(
        body: LineChart(xLabels: const ['2026-01', '2026-02', '2026-03'], yTitle: '인원 (명)', series: const [
          Series('필요 인원(명)', [3, 4, 5], Colors.blue),
          Series('미달 인원(명)', [0, 1, null], Colors.red),
        ]),
      ),
    ));
    final label = chartSummary('인원 (명)', const ['2026-01', '2026-02', '2026-03'], const [
      Series('필요 인원(명)', [3, 4, 5], Colors.blue),
      Series('미달 인원(명)', [0, 1, null], Colors.red),
    ]);
    expect(label, contains('가로 축 2026-01 ~ 2026-03 (3개)'));
    expect(label, contains('필요 인원(명): 3개, 처음 3, 마지막 5, 최소 3, 최대 5'));
    expect(label, contains('미달 인원(명): 2개'));
    expect(find.bySemanticsLabel(label), findsOneWidget);
    expect(markerOf(0), isNot(markerOf(1)));
    h.dispose();
  });

  testWidgets('1.1.1 · 1.4.1 · 2.5.7 · 2.1.1 도면: 핀 상태를 글자로 읽음 · 화살표 버튼 이동 · 좌표 입력으로 핀', (t) async {
    final h = t.ensureSemantics();
    t.view.physicalSize = const Size(1280, 2000);
    t.view.devicePixelRatio = 1;
    addTearDown(t.view.reset);
    final taps = <Offset>[];
    await t.pumpWidget(MaterialApp(
      theme: buildTheme(Brightness.light),
      home: Scaffold(
        body: SingleChildScrollView(
          child: SheetView(
            pins: const [SheetPin(Offset(0.25, 0.5), 'CRK-0001', Colors.orange, semanticLabel: 'CRK-0001 · 전송 대기')],
            onTap: taps.add,
          ),
        ),
      ),
    ));
    await t.pumpAndSettle();
    expect(semanticsLabelsUnder(t, find.byType(SheetView)), contains('결함 핀 CRK-0001 · 전송 대기, 위치 u 0.25, v 0.50'));
    // 확대 전 이동 버튼은 비활성, 확대 뒤 활성 — 끌지 않고 이동
    expect(t.widget<IconButton>(find.byKey(const ValueKey('sheet-pan-left'))).onPressed, isNull);
    await t.tap(find.byKey(const ValueKey('sheet-zoom-in')));
    await t.pumpAndSettle();
    final tc = t.widget<InteractiveViewer>(find.byType(InteractiveViewer)).transformationController!;
    final before = tc.value.getTranslation().x;
    await t.tap(find.byKey(const ValueKey('sheet-pan-right')));
    await t.pumpAndSettle();
    expect(tc.value.getTranslation().x, lessThan(before), reason: '오른쪽 부분을 보도록 이동');
    // 좌표 입력으로 핀(누르기 없이)
    await t.tap(find.byKey(const ValueKey('sheet-pin-coords')));
    await t.pumpAndSettle();
    await t.enterText(find.byKey(const ValueKey('f-u')), '0.3');
    await t.enterText(find.byKey(const ValueKey('f-v')), '0.7');
    await t.tap(find.byKey(const ValueKey('form-submit')));
    await t.pumpAndSettle();
    expect(taps.single.dx, closeTo(0.3, 1e-9));
    expect(taps.single.dy, closeTo(0.7, 1e-9));
    h.dispose();
  });

  testWidgets('1.4.1 현장 화면 핀: 상태(전송 대기)를 화면 낭독기 글자로', (t) async {
    final h = t.ensureSemantics();
    t.view.physicalSize = const Size(1280, 2600);
    t.view.devicePixelRatio = 1;
    addTearDown(t.view.reset);
    final store = MemoryStore();
    store.data[AuthState.devKey] = jsonEncode(Session.fromDev(devUsers[4]).toJson());
    store.data[FldOfflineQueue.kRounds] = jsonEncode({
      'r1': {
        'id': 'r1', 'roundNo': 1, 'surveyType': 'PRECISE_INSPECTION',
        'zones': [
          {'id': 'z1', 'zoneName': '1F-A', 'status': 'IN_PROGRESS'}
        ]
      }
    });
    final s = FakeServer();
    final deps = AppDeps.create(store: store, client: s.api(), mode: AuthMode.dev);
    deps.fldQueue.blobStore = MemoryBlobStore();
    await deps.init();
    Future<PickedPhoto?> picker({required bool camera}) async => PickedPhoto('x.jpg', Uint8List(0));
    await t.pumpWidget(MultiProvider(
      providers: [
        Provider<ErpApi>.value(value: deps.api),
        ChangeNotifierProvider<AuthState>.value(value: deps.auth),
        ChangeNotifierProvider<FldOfflineQueue>.value(value: deps.fldQueue),
      ],
      child: MaterialApp(theme: buildTheme(Brightness.light), home: Scaffold(body: FldFieldPage(photoPicker: picker))),
    ));
    await t.pumpAndSettle();
    await t.tap(find.byKey(const ValueKey('round-r1')));
    await t.pumpAndSettle();
    await t.tap(find.byKey(const ValueKey('zone-z1')));
    await t.pumpAndSettle();
    await t.tap(find.byKey(const ValueKey('sheet-pin-coords')));
    await t.pumpAndSettle();
    await t.tap(find.byKey(const ValueKey('form-submit'))); // u 0.5 · v 0.5
    await t.pumpAndSettle();
    await t.tap(find.byKey(const ValueKey('form-submit'))); // 결함 입력 대화상자
    await t.pumpAndSettle();
    expect(deps.fldQueue.entries.where((e) => e.op.eventType == 'DefectCreated'), hasLength(1));
    final state = deps.fldQueue.entries.firstWhere((e) => e.op.eventType == 'DefectCreated').op.status;
    expect(semanticsLabelsUnder(t, find.byType(SheetView)), contains(matches(RegExp('^결함 핀 .+ · ${RegExp.escape(state)}, 위치 u 0\\.50, v 0\\.50\$'))),
        reason: '핀 색(주황) 대신 상태 글자 "$state" 를 읽는다');
    h.dispose();
  });

  // ---------------------------------------------------------------- 4.1.2 이름 · 역할 — 원본 정적 검사
  test('4.1.2 아이콘만 있는 IconButton 은 모두 tooltip(= 화면 낭독기 이름)을 가진다 — lib 전체 원본 검사', () {
    final missing = <String>[];
    for (final f in Directory('lib').listSync(recursive: true).whereType<File>().where((f) => f.path.endsWith('.dart'))) {
      final src = f.readAsStringSync();
      for (final m in RegExp(r'IconButton(\.\w+)?\(').allMatches(src)) {
        var depth = 1, i = m.end;
        while (depth > 0 && i < src.length) {
          if (src[i] == '(') depth++;
          if (src[i] == ')') depth--;
          i++;
        }
        if (!src.substring(m.start, i).contains('tooltip')) missing.add('${f.path}:${'\n'.allMatches(src.substring(0, m.start)).length + 1}');
      }
    }
    expect(missing, isEmpty);
  });

  testWidgets('2.4.2 화면 제목 = 메뉴 이름 — 에이톰 ERP (상세는 목록 메뉴 이름, 가장 길게 맞는 경로)', (t) async {
    expect(pageTitleFor('/fld/field'), '현장조사 기록 (오프라인) — 에이톰 ERP');
    expect(pageTitleFor('/fld'), '현장조사 (관리) — 에이톰 ERP');
    expect(pageTitleFor('/'), '대시보드 — 에이톰 ERP');
    expect(pageTitleFor('/없는-경로'), '에이톰 ERP');
    await _pumpRoute(t, '/projects/p1');
    expect(find.byWidgetPredicate((w) => w is Title && w.title == '프로젝트 — 에이톰 ERP'), findsOneWidget);
    t.view.reset();
  });

  test('2.5.8 테마: 터치 대상 padded · 터치 기기는 standard 밀도(48dp)', () {
    final th = buildTheme(Brightness.light);
    expect(th.materialTapTargetSize, MaterialTapTargetSize.padded);
    // flutter test 기본 플랫폼 = Android → adaptivePlatformDensity = standard
    expect(th.visualDensity, VisualDensity.standard);
  });
}
