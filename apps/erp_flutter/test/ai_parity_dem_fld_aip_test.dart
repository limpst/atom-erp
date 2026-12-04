import 'dart:convert';

import 'package:erp_flutter/app/app.dart';
import 'package:erp_flutter/app/locale_state.dart';
import 'package:erp_flutter/app/storage.dart';
import 'package:erp_flutter/auth/auth_state.dart';
import 'package:erp_flutter/features/aip/aip_page.dart';
import 'package:erp_flutter/features/dem/dem_log_page.dart';
import 'package:erp_flutter/features/dem/dem_page.dart';
import 'package:erp_flutter/features/fld/fld_admin_page.dart';
import 'package:erp_flutter/l10n/l10n.dart';
import 'package:erp_flutter/widgets/common.dart' show Tone;
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:shared_preferences/shared_preferences.dart';

import 'helpers.dart';

/// 묶음 AI(2026-12-04): erp-web 삭제 조건 — DEM · AIP · FLD 의 role gate · 4-eyes · 미리 검사(docs/ERP_WEB_TO_FLUTTER.md). 합성 데이터만.
const _me = '00000000-0000-7000-8000-0000000000a1';
const _other = '00000000-0000-7000-8000-0000000000b2';

Future<FakeServer> _pump(WidgetTester t, String route, List<String> roles, void Function(FakeServer s) setup) async {
  t.view.physicalSize = const Size(1600, 2600);
  t.view.devicePixelRatio = 1;
  addTearDown(t.view.reset);
  SharedPreferences.setMockInitialValues({});
  final s = FakeServer();
  setup(s);
  final st = MemoryStore()..data[AuthState.devKey] = jsonEncode(Session(actorId: _me, name: 'Synthetic user', roles: roles).toJson());
  final deps = AppDeps.create(store: st, client: s.api(), mode: AuthMode.dev);
  await deps.init();
  await t.pumpWidget(ErpApp(key: UniqueKey(), deps: deps, initialRoute: route)); // 같은 시험에서 다시 그려도 새 세션
  await t.pumpAndSettle();
  return s;
}

final _ko = lookupAppLocalizations(const Locale('ko'));

// ------------------------------------------------------------------ DEM

const _supProjects = [
  {
    'projectId': 'p1', 'status': 'IN_PROGRESS',
    'workPackages': [
      {'id': 'w1', 'packageType': 'DEMOLITION_SUPERVISION', 'supervisorGap': true},
    ],
  },
];

Map<String, Object?> _log({String author = _other, String amendedBy = _other, String status = 'LOCKED'}) => {
      'id': 'l1', 'logDate': '2035-01-02', 'status': status, 'authorId': author,
      'amendments': [
        {'id': 'am1', 'fieldPath': 'remarks', 'newValue': 'synthetic', 'reason': 'synthetic', 'status': 'PENDING', 'amendedBy': amendedBy, 'amendedAt': '2035-01-03T01:00:00Z'},
      ],
    };

void _demLogServer(FakeServer s, Map<String, Object?> log) => s
  ..json('GET', '/api/v1/dem/projects', _supProjects)
  ..json('GET', '/api/v1/dem/work-packages/w1/daily-logs', [log])
  ..json('GET', '/api/v1/dem/daily-logs/l1', log);

void main() {
  group('DEM 감리일지 정정(4-eyes)', () {
    test('canDecideCorrection: PM · EXEC, 요청자 · 작성자 아님, 대기 중', () {
      final a = {'status': 'PENDING', 'amendedBy': _other};
      expect(canDecideCorrection(a, {'authorId': _other}, _me, true), isTrue);
      expect(canDecideCorrection(a, {'authorId': _me}, _me, true), isFalse, reason: '일지 작성자');
      expect(canDecideCorrection({...a, 'amendedBy': _me}, {'authorId': _other}, _me, true), isFalse, reason: '요청자');
      expect(canDecideCorrection(a, {'authorId': _other}, _me, false), isFalse, reason: 'PM · EXEC 아님');
      expect(canDecideCorrection({...a, 'status': 'APPROVED'}, {'authorId': _other}, _me, true), isFalse);
    });

    testWidgets('EXEC: 승인 보임 · 반려는 결정 메모를 적어야 눌린다 → 메모와 함께 POST', (t) async {
      final s = await _pump(t, '/dem/logs?wp=w1&log=l1', ['EXEC'], (s) => _demLogServer(s, _log()));
      expect(find.byKey(const ValueKey('amend-approve-am1')), findsOneWidget);
      expect(t.widget<TextButton>(find.byKey(const ValueKey('amend-reject-am1'))).onPressed, isNull);
      expect(find.byKey(const ValueKey('correction-request')), findsNothing, reason: '정정 요청은 PM · ENG');
      await t.enterText(find.byKey(const ValueKey('amend-note')), '(synthetic) wrong value');
      await t.pump();
      await t.tap(find.byKey(const ValueKey('amend-reject-am1')));
      await t.pumpAndSettle();
      final calls = s.calls('POST', '/api/v1/dem/daily-logs/l1/amendments/am1:reject');
      expect(calls, hasLength(1));
      expect(jsonDecode(calls.single.body), {'note': '(synthetic) wrong value'});
    });

    testWidgets('PM 이 요청자면 결정 버튼 대신 "본인 요청" · 일지 작성자여도 결정 못 함 · ENG 는 LOCKED 일지에 정정 요청', (t) async {
      await _pump(t, '/dem/logs?wp=w1&log=l1', ['PM'], (s) => _demLogServer(s, _log(amendedBy: _me)));
      expect(find.byKey(const ValueKey('amend-approve-am1')), findsNothing);
      expect(find.byKey(const ValueKey('amend-own-am1')), findsOneWidget);
      expect(find.text(_ko.aiDemOwnRequest), findsOneWidget);
      expect(find.byKey(const ValueKey('correction-request')), findsOneWidget);
    });

    testWidgets('PM 이 일지 작성자면 결정 버튼 없음', (t) async {
      await _pump(t, '/dem/logs?wp=w1&log=l1', ['PM'], (s) => _demLogServer(s, _log(author: _me)));
      expect(find.byKey(const ValueKey('amend-approve-am1')), findsNothing);
      expect(find.text(_ko.aiDemOwnLog), findsOneWidget);
    });

    testWidgets('잠기지 않은 일지는 정정 요청 버튼 없음(ENG)', (t) async {
      await _pump(t, '/dem/logs?wp=w1&log=l1', ['ENG'], (s) => _demLogServer(s, _log(status: 'SUBMITTED')));
      expect(find.byKey(const ValueKey('correction-request')), findsNothing);
      expect(find.byKey(const ValueKey('amend-approve-am1')), findsNothing, reason: 'ENG 는 결정하지 않는다');
    });

    test('resendPendingDrafts: 전송 대기만 같은 clientOpId 로 보낸다 · 성공하면 지운다', () async {
      final store = DemDraftStore(MemoryStore());
      final s = FakeServer()..json('PUT', '/api/v1/dem/daily-logs/w1/2035-01-02', {'status': 'SUBMITTED'});
      final pending = await store.save('w1', '2035-01-02', {'remarks': 'synthetic'}, 'PENDING_SEND');
      await store.save('w1', '2035-01-03', {'remarks': 'draft'}, 'DRAFT');
      final api = AppDeps.create(store: MemoryStore(), client: s.api(), mode: AuthMode.dev).api.dem;
      expect(await resendPendingDrafts(store, api), 1);
      final puts = s.requests.where((r) => r.method == 'PUT').toList();
      expect(puts, hasLength(1));
      expect(jsonDecode(puts.single.body)['clientOpId'], pending.clientOpId);
      expect((await store.all()).keys, ['w1.2035-01-03']);
    });
  });

  group('DEM 감리자 · 도서', () {
    test('credentialWarning: 만료 · 30일 이내 · 유효', () {
      expect(credentialWarning({'status': 'EXPIRED'}, '2035-01-01', _ko), (_ko.aiDemCredExpired, Tone.danger));
      expect(credentialWarning({'status': 'VALID', 'expiredEventReceived': true}, '2035-01-01', _ko)?.$2, Tone.danger);
      expect(credentialWarning({'status': 'VALID', 'expiresOn': '2034-12-31'}, '2035-01-01', _ko)?.$2, Tone.danger);
      expect(credentialWarning({'status': 'VALID', 'expiresOn': '2035-01-21'}, '2035-01-01', _ko), (_ko.aiDemCredExpiring('20'), Tone.warn));
      expect(credentialWarning({'status': 'VALID', 'expiresOn': '2035-03-01'}, '2035-01-01', _ko), isNull);
      expect(credentialWarning({'status': 'VALID', 'expiresOn': null}, '2035-01-01', _ko), isNull);
    });

    test('constructionBlockers: 고른 리비전의 도서 중 미결 의견 > 0', () {
      final docs = [
        {'docNo': 'D-1', 'unresolvedComments': 2, 'revisions': [{'id': 'r1'}]},
        {'docNo': 'D-2', 'unresolvedComments': 0, 'revisions': [{'id': 'r2'}]},
        {'docNo': 'D-3', 'unresolvedComments': 5, 'revisions': [{'id': 'r3'}]},
      ];
      expect(constructionBlockers(docs, ['r1', 'r2']).map((d) => d['docNo']), ['D-1']);
      expect(constructionBlockers(docs, ['r2']), isEmpty);
    });

    void demServer(FakeServer s) => s
      ..json('GET', '/api/v1/dem/projects', _supProjects)
      ..json('GET', '/api/v1/dem/work-packages/w1/supervisors', {
        'assignments': [
          {
            'id': 'a1', 'employeeId': _other, 'role': 'CHIEF', 'validFrom': '2035-01-01', 'status': 'ACTIVE',
            'hrqCheckSnapshot': {'qualified': true, 'credentials': [{'credentialId': 'c1', 'typeCode': 'SYN-CERT', 'status': 'EXPIRED', 'expiresOn': '2000-01-01'}]},
          },
        ],
        'alerts': [],
      });

    testWidgets('감리자 공백 배너 · 자격 경고 배너 · 칩, ENG 는 지정 · 해제 버튼 없음', (t) async {
      await _pump(t, '/dem', ['ENG'], demServer);
      expect(find.text(_ko.aiDemGapBanner), findsOneWidget);
      expect(find.byKey(const ValueKey('dem-cred-warning')), findsOneWidget);
      expect(find.text(_ko.aiDemCredExpired), findsOneWidget);
      expect(find.byKey(const ValueKey('dem-assign')), findsNothing);
      expect(find.text(_ko.demRelease), findsNothing);
    });

    testWidgets('PM 은 지정 버튼 보임', (t) async {
      await _pump(t, '/dem', ['PM'], demServer);
      expect(find.byKey(const ValueKey('dem-assign')), findsOneWidget);
      expect(find.text(_ko.demRelease), findsOneWidget);
    });

    testWidgets('시공용 발행: 미결 의견이 있는 도서를 고르면 화면에서 막는다(POST 없음) · ENG 는 발행 버튼 없음', (t) async {
      void docs(FakeServer s) => s
        ..json('GET', '/api/v1/dem/projects', _supProjects)
        ..json('GET', '/api/v1/dem/work-packages/w1/documents', [
          {
            'id': 'd1', 'docNo': 'SYN-D-01', 'title': 'Synthetic plan', 'discipline': 'ST', 'unresolvedComments': 2,
            'revisions': [{'id': 'rv1', 'docNo': 'SYN-D-01', 'revCode': 'B', 'status': 'APPROVED'}],
          },
        ]);
      final s = await _pump(t, '/dem', ['PM'], docs);
      await t.tap(find.text(_ko.demTabDocs));
      await t.pumpAndSettle();
      await t.tap(find.byKey(const ValueKey('dem-issue')));
      await t.pumpAndSettle();
      await t.tap(find.byKey(const ValueKey('form-submit')));
      await t.pumpAndSettle();
      expect(find.byKey(const ValueKey('dem-fc-gate')), findsOneWidget);
      expect(find.textContaining('SYN-D-01'), findsWidgets);
      expect(s.calls('POST', '/api/v1/dem/transmittals'), isEmpty);

      await _pump(t, '/dem', ['ENG'], docs);
      await t.tap(find.text(_ko.demTabDocs));
      await t.pumpAndSettle();
      expect(find.byKey(const ValueKey('dem-issue')), findsNothing);
    });
  });

  // ------------------------------------------------------------------ AIP

  group('AIP 역할별 탭 · 4-eyes · 자동 새로고침', () {
    test('aipCanApprove: QA · EXEC 를 한 사람이 둘 다 못 한다', () {
      expect(aipCanApprove({'approved_by': null, 'exec_approved_by': _me}, 'QA', _me), isFalse);
      expect(aipCanApprove({'approved_by': null, 'exec_approved_by': _other}, 'QA', _me), isTrue);
      expect(aipCanApprove({'approved_by': _me, 'exec_approved_by': null}, 'EXEC', _me), isFalse);
      expect(aipCanApprove({'approved_by': _other, 'exec_approved_by': null}, 'EXEC', _me), isTrue);
    });

    testWidgets('AUDITOR 는 감사 탭만', (t) async {
      await _pump(t, '/aip', ['AUDITOR'], (_) {});
      expect(find.widgetWithText(Tab, _ko.aipAuditTab), findsOneWidget);
      expect(find.widgetWithText(Tab, 'Job'), findsNothing);
      expect(find.widgetWithText(Tab, _ko.aipModelRegistry), findsNothing);
    });

    testWidgets('역할이 없으면 안내만', (t) async {
      await _pump(t, '/aip', ['LABELER'], (_) {});
      expect(find.byKey(const ValueKey('aip-no-tabs')), findsOneWidget);
    });

    testWidgets('Job 5초마다 다시 읽기 · 취소는 PM · ENG 만', (t) async {
      final job = {'id': 'job-0001-synthetic', 'serviceCode': 'CRACK', 'mode': 'ASYNC', 'priority': 5, 'status': 'RUNNING', 'attempts': 1, 'maxAttempts': 3};
      final s = await _pump(t, '/aip', ['ENG'], (s) => s.json('GET', '/api/v1/aip/jobs', [job]));
      expect(s.calls('GET', '/api/v1/aip/jobs'), hasLength(1));
      expect(find.byKey(const ValueKey('aip-cancel-job-0001-synthetic')), findsOneWidget);
      await t.pump(const Duration(seconds: 5));
      await t.pump();
      expect(s.calls('GET', '/api/v1/aip/jobs'), hasLength(2));
      expect(find.byKey(const ValueKey('aip-auto-refresh')), findsOneWidget);

      await _pump(t, '/aip', ['QA'], (s) => s.json('GET', '/api/v1/aip/jobs', [job]));
      expect(find.byKey(const ValueKey('aip-cancel-job-0001-synthetic')), findsNothing);
    });

    testWidgets('EXEC 가 QA 승인도 했으면 EXEC 승인 버튼 대신 4-eyes 안내 · 단계 전이는 SYSADMIN', (t) async {
      await _pump(t, '/aip?tab=models', ['EXEC'], (s) => s.json('GET', '/api/v1/aip/models', [
            {'id': 'm1', 'name': 'syn-crack', 'version': '1.0', 'stage': 'CANARY', 'approved_by': _me, 'exec_approved_by': null, 'deployments': []},
          ]));
      expect(find.byKey(const ValueKey('aip-approve-EXEC-m1')), findsNothing);
      expect(find.byKey(const ValueKey('aip-approve-self-EXEC-m1')), findsOneWidget);
      expect(find.text(_ko.aipPromoteButton), findsNothing);
    });
  });

  // ------------------------------------------------------------------ FLD

  group('FLD 구역 잠금 미리 검사 · PM gate', () {
    test('preloadLockChecks: 잠기지 않은 구역만 · 실패는 null · lockAllowed', () async {
      final r = await preloadLockChecks((id) async {
        if (id == 'z2') throw Exception('403');
        return {'ready': id == 'z1'};
      }, [
        {'id': 'z1', 'status': 'IN_PROGRESS'},
        {'id': 'z2', 'status': 'IN_PROGRESS'},
        {'id': 'z3', 'status': 'LOCKED'},
      ]);
      expect(r, {'z1': {'ready': true}, 'z2': null});
      expect(lockAllowed(r['z1']), isTrue);
      expect(lockAllowed(null), isTrue, reason: '모르면 서버가 판정');
      expect(lockAllowed({'ready': false}), isFalse);
    });

    void fld(FakeServer s, {bool ready = false}) => s
      ..json('GET', '/api/v1/core/projects', [
        {'id': 'p1', 'projectNo': 'PRJ-2035-0001', 'name': 'Synthetic project', 'serviceType': 'PRECISE_DIAG', 'status': 'IN_PROGRESS', 'version': 0},
      ])
      ..json('GET', '/api/v1/fld/rounds', [
        {
          'id': 'r1', 'roundNo': 1, 'surveyType': 'PRECISE_INSPECTION', 'status': 'IN_PROGRESS',
          'zones': [{'id': 'z1', 'zoneName': 'Z-1', 'status': 'IN_PROGRESS', 'defectCount': 1}],
        },
      ])
      ..json('GET', '/api/v1/fld/zones/z1/lock-check', {
        'zoneId': 'z1', 'ready': ready,
        'issues': ready ? [] : [{'kind': 'OPEN_CONFLICT', 'defectCode': 'SYN-0001', 'message': 'synthetic conflict'}],
      })
      ..json('GET', '/api/v1/fld/sync/conflicts', [
        {'id': 'c1', 'defectId': 'd1', 'field': 'widthMm', 'strategy': 'LWW', 'serverValue': 1, 'localValue': 2},
      ]);

    testWidgets('준비 안 됨이면 잠금 버튼 비활성 · 사유를 미리 보여 준다(PM)', (t) async {
      await _pump(t, '/fld', ['PM'], fld);
      expect(find.byKey(const ValueKey('fld-lock-pre-z1')), findsOneWidget);
      expect(find.textContaining('SYN-0001'), findsWidgets);
      expect(t.widget<TextButton>(find.byKey(const ValueKey('fld-lock-z1'))).onPressed, isNull);
      expect(find.byKey(const ValueKey('resolve-c1')), findsOneWidget);
    });

    testWidgets('준비되면 잠금 버튼 활성(PM) · QA 는 잠금 · 충돌 해결 버튼 없음', (t) async {
      await _pump(t, '/fld', ['PM'], (s) => fld(s, ready: true));
      expect(t.widget<TextButton>(find.byKey(const ValueKey('fld-lock-z1'))).onPressed, isNotNull);
      expect(find.text(_ko.fldAdmLockReady), findsOneWidget);

      await _pump(t, '/fld', ['QA'], (s) => fld(s, ready: true));
      expect(find.byKey(const ValueKey('fld-lock-z1')), findsNothing);
      expect(find.byKey(const ValueKey('resolve-c1')), findsNothing);
    });

    testWidgets('현장 설정 화면: PM · ADMIN 이 아니면 경고 배너', (t) async {
      await _pump(t, '/fld/setup', ['QA'], fld);
      expect(find.byKey(const ValueKey('fld-setup-role-warn')), findsOneWidget);
      await _pump(t, '/fld/setup', ['ADMIN'], fld);
      expect(find.byKey(const ValueKey('fld-setup-role-warn')), findsNothing);
    });
  });

  // ------------------------------------------------------------------ 좁은 화면 · 다국어

  for (final lang in ['en', 'vi']) {
    testWidgets('$lang 360px: 새 안내 · 배너 · 칸이 넘치지 않고 한글이 없다(DEM · AIP · FLD)', (t) async {
      final hangul = RegExp('[가-힣]');
      const routes = ['/dem', '/dem/logs?wp=w1&log=l1', '/aip', '/aip?tab=models', '/fld', '/fld/setup'];
      for (final r in routes) {
        t.view.physicalSize = const Size(360, 1200);
        t.view.devicePixelRatio = 1;
        addTearDown(t.view.reset);
        SharedPreferences.setMockInitialValues({});
        final s = FakeServer();
        _demLogServer(s, _log(amendedBy: _me));
        s
          ..json('GET', '/api/v1/dem/work-packages/w1/supervisors', {
            'assignments': [
              {
                'id': 'a1', 'employeeId': _other, 'role': 'CHIEF', 'validFrom': '2035-01-01', 'status': 'ACTIVE',
                'hrqCheckSnapshot': {'qualified': true, 'credentials': [{'credentialId': 'c1', 'typeCode': 'SYN-CERT', 'status': 'VALID', 'expiresOn': '2000-01-01'}]},
              },
            ],
            'alerts': [],
          })
          ..json('GET', '/api/v1/aip/models', [
            {'id': 'm1', 'name': 'syn-crack', 'version': '1.0', 'stage': 'CANARY', 'approved_by': _me, 'exec_approved_by': null, 'deployments': []},
          ])
          ..json('GET', '/api/v1/core/projects', [
            {'id': 'p1', 'projectNo': 'PRJ-2035-0001', 'name': 'Synthetic project', 'serviceType': 'PRECISE_DIAG', 'status': 'IN_PROGRESS', 'version': 0},
          ])
          ..json('GET', '/api/v1/fld/rounds', [
            {'id': 'r1', 'roundNo': 1, 'surveyType': 'PRECISE_INSPECTION', 'status': 'IN_PROGRESS', 'zones': [{'id': 'z1', 'zoneName': 'Z-1', 'status': 'LOCKED', 'defectCount': 1}, {'id': 'z2', 'zoneName': 'Z-2', 'status': 'IN_PROGRESS', 'defectCount': 0}]},
          ])
          ..json('GET', '/api/v1/fld/zones/z2/lock-check', {'zoneId': 'z2', 'ready': false, 'issues': [{'kind': 'OPEN_CONFLICT', 'defectCode': 'SYN-0002', 'message': 'synthetic'}]});
        final st = MemoryStore()
          ..data[LocaleState.key] = lang
          ..data[AuthState.devKey] = jsonEncode(const Session(actorId: _me, name: 'Synthetic user', roles: ['EXEC', 'QA', 'AUDITOR']).toJson());
        final deps = AppDeps.create(store: st, client: s.api(), mode: AuthMode.dev);
        await deps.init();
        await t.pumpWidget(ErpApp(key: ValueKey('$lang$r'), deps: deps, initialRoute: r));
        await t.pumpAndSettle();
        expect(t.takeException(), isNull, reason: '$lang $r');
        final texts = [for (final w in t.widgetList<RichText>(find.byType(RichText))) w.text.toPlainText()];
        expect(texts.where(hangul.hasMatch), isEmpty, reason: '$lang $r');
      }
      AppLocale.set(const Locale('ko'), rebuild: false);
    });
  }
}
