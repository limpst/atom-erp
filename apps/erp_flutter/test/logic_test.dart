import 'dart:convert';

import 'package:erp_flutter/api/erp_api.dart';
import 'package:erp_flutter/api/labels.dart';
import 'package:erp_flutter/api/module_apis.dart';
import 'package:erp_flutter/app/nav.dart';
import 'package:erp_flutter/app/router.dart';
import 'package:erp_flutter/app/storage.dart';
import 'package:erp_flutter/auth/auth_state.dart';
import 'package:erp_flutter/auth/dev_users.dart';
import 'package:erp_flutter/features/admin/admin_pages.dart';
import 'package:erp_flutter/features/hrq/timesheet_page.dart';
import 'package:erp_flutter/features/sal/sal_pipeline_page.dart';
import 'package:erp_flutter/widgets/data_table_view.dart';
import 'package:erp_flutter/widgets/download.dart';
import 'package:flutter_test/flutter_test.dart';

import 'helpers.dart';

String jwt(Map<String, dynamic> payload) => 'h.${base64Url.encode(utf8.encode(jsonEncode(payload))).replaceAll('=', '')}.s';

void main() {
  group('인증', () {
    test('dev: X-Actor-Id · X-Roles · X-Client-Org-Id 헤더', () async {
      final a = AuthState(mode: AuthMode.dev, store: MemoryStore());
      await a.init();
      expect(a.session!.actorId, devUserId(1));
      await a.switchDevUser(Session.fromDev(devUsers.firstWhere((u) => u.roles.contains('CUSTOMER')), clientOrgId: 'org-1'));
      expect(a.headers(), {'X-Actor-Id': devUserId(11), 'X-Roles': 'CUSTOMER', 'X-Client-Org-Id': 'org-1'});
    });

    test('dev 세션은 저장소에서 복원', () async {
      final store = MemoryStore();
      final a = AuthState(mode: AuthMode.dev, store: store);
      await a.init();
      await a.switchDevUser(Session.fromDev(devUsers[3]));
      final b = AuthState(mode: AuthMode.dev, store: store);
      await b.init();
      expect(b.session!.name, devUsers[3].name);
    });

    test('OIDC access token → 세션(eid · roles · name), 모르는 역할은 버림', () {
      final s = sessionFromAccessToken(jwt({'sub': 's1', 'eid': 'e1', 'name': '홍길동', 'roles': ['PM', 'offline_access']}))!;
      expect(s.actorId, 'e1');
      expect(s.roles, ['PM']);
      expect(s.name, '홍길동');
      final a = AuthState(mode: AuthMode.oidc, store: MemoryStore())..accessToken = 'tok';
      expect(a.headers(), {'Authorization': 'Bearer tok'});
    });

    test('dev 사용자 ID 는 erp-web 시드와 같은 형식', () {
      expect(devUserId(13), '00000000-0000-7000-8000-00000000000d');
    });
  });

  group('메뉴 · 경로', () {
    test('역할별 메뉴: ENG 에는 관리 메뉴 없음, 현장조사 기록 있음', () {
      final items = navFor((r) => r.contains('ENG')).expand((g) => g.items).map((i) => i.path).toList();
      expect(items, isNot(contains('/admin/sales-group')));
      expect(items, contains('/fld/field'));
      expect(items, contains('/fac/buildings'));
    });

    test('erp-web 의 모든 nav 경로가 화면으로 풀린다', () {
      for (final i in nav.expand((g) => g.items).where((i) => i.path != null)) {
        expect(resolveRoute(i.path).def, isNotNull, reason: i.path);
      }
      final r = resolveRoute('/reports/r1/revisions/v2?x=1');
      expect(r.args.params, {'id': 'r1', 'revId': 'v2'});
      expect(resolveRoute('/sal/estimates?opp=o1').args.query['opp'], 'o1');
      expect(resolveRoute('/없는/경로').def, isNull);
    });
  });

  group('내 할 일', () {
    test('역할에 맞는 출처만 · 403 은 빈 목록', () async {
      expect(inboxSourcesFor(['PM']).map((s) => s.id), containsAll(['hrq-timesheet', 'qar-assignment', 'dem']));
      expect(inboxSourcesFor(['ENG']).map((s) => s.id), isNot(contains('sal-discount')));
      final s = FakeServer();
      s.on('GET', '/api/v1/sal/inbox/discount-approvals', (_) => problem(403, 'CORE-403-001', 'forbidden'));
      final api = ErpApi(s.api());
      expect(await safeInboxFetch(inboxSources.first, api, 'me', ['EXEC']), isEmpty);
    });

    test('할인 승인 항목 문구', () async {
      final s = FakeServer();
      s.json('GET', '/api/v1/sal/inbox/discount-approvals', [
        {'estimateId': 'e1', 'estimateNo': 'EST-1', 'versionNo': 2, 'discountRate': 0.12, 'discountLimit': 0.1, 'opportunityTitle': '정밀점검', 'opportunityId': 'o1', 'requestedAt': '2026-11-29T01:00:00Z'}
      ]);
      final items = await inboxSources.first.fetch(ErpApi(s.api()), 'me', ['EXEC']);
      expect(items.single.title, 'EST-1 v2 — 할인 12.0% 승인');
      expect(items.single.link, '/sal/estimates?opp=o1');
    });

    test('예산 결재 항목: 금액 천 단위 구분', () async {
      final s = FakeServer();
      s.json('GET', '/api/v1/cst/inbox/budget-approvals', [
        {'revisionId': 'b1', 'revNo': 0, 'status': 'SUBMITTED', 'bacKrw': 15543260, 'expectedMarginPct': 59.03, 'projectId': 'p1', 'requestedAt': null}
      ]);
      final src = inboxSources.firstWhere((x) => x.id == 'cst-budget');
      final items = await src.fetch(ErpApi(s.api()), 'me', ['EXEC']);
      expect(items.single.detail, 'BAC 15,543,260원 · 예상 이익률 59.03%');
      expect(items.single.link, '/projects/p1');
    });

    test('AI 모델 승격: 필요한 승인 · 채움 여부', () {
      final needs = AipApi.promotionNeeds({'stage': 'EVALUATED', 'approved_by': null}, aipNextStages);
      expect(needs.single.to, 'SHADOW');
      expect(needs.single.approver, 'QA');
      expect(needs.single.approved, isFalse);
    });
  });

  group('화면 계산', () {
    test('표 정렬: 오름 → 내림 → 원래, 숫자 · 빈 값', () {
      expect(nextSort(SortDir.none), SortDir.asc);
      expect(nextSort(SortDir.asc), SortDir.desc);
      expect(nextSort(SortDir.desc), SortDir.none);
      expect(compareValues(2, 10), lessThan(0));
      expect(compareValues('2', '10'), lessThan(0));
      expect(compareValues(null, 1), greaterThan(0));
    });

    test('투찰률 파싱(% 와 비율)', () {
      expect(parseBidRates('87.7, 88 0.9'), [0.877, 0.88, 0.9]);
    });

    test('ISO 주', () {
      expect(isoWeekOf(DateTime(2026, 11, 29)), '2026-W48');
      expect(isoWeekOf(DateTime(2027, 1, 1)), '2026-W53');
      expect(weekDates('2026-W48').first, '2026-11-23');
      expect(shiftWeek('2026-W01', -1), '2025-W52');
    });

    test('QA 전문성 파싱', () {
      expect(parseExpertise('RT_PSD=3, RT_PRC:1'), {'RT_PSD': 3, 'RT_PRC': 1});
      expect(() => parseExpertise('PSD=3'), throwsFormatException);
    });

    test('QR 토큰 · 파일 이름', () {
      expect(EqpApi.parseQrToken('https://erp/q/eqp1.ab-c.1.0123456789abcdef'), 'eqp1.ab-c.1.0123456789abcdef');
      expect(EqpApi.parseQrToken(' tok '), 'tok');
      expect(filenameFrom("attachment; filename*=UTF-8''%EB%B3%B4%EA%B3%A0%EC%84%9C.hwpx", 'x'), '보고서.hwpx');
      expect(filenameFrom('attachment; filename="a.dxf"', 'x'), 'a.dxf');
    });

    test('표시 이름 표(labels)', () {
      expect(lbl(coreProjectStatusLabel, 'IN_PROGRESS'), '진행');
      expect(lbl(coreProjectStatusLabel, 'NEW_CODE'), 'NEW_CODE');
      expect(salStageNext['NEGOTIATING'], containsAll(['WON', 'LOST']));
    });
  });
}
