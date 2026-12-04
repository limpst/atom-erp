import 'package:erp_flutter/api/erp_api.dart';
import 'package:erp_flutter/l10n/l10n.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart' show Locale;

import 'helpers.dart';

/// "내 할 일" 새 출처(2026-12-04 묶음 W) — 역할 · 서버 API 경로 · 거름 조건 · ARB 출처 이름
void main() {
  InboxSource src(String id) => inboxSources.firstWhere((s) => s.id == id);

  tearDown(() {
    AppLocale.set(const Locale('ko'), rebuild: false);
    inboxNow = DateTime.now;
  });

  test('역할별 새 출처: CST 배분(EXEC · ADMIN) · AIP 검수(QA · SYSADMIN) · 내 라벨(LABELER) · 비행계획(PM · ADMIN) · 자동 리드(SALES) · AI 결정(QA) · 장애 만료(ADMIN)', () {
    Set<String> ids(List<String> roles) => inboxSourcesFor(roles).map((s) => s.id).toSet();
    expect(ids(['EXEC']), containsAll(['cst-allocation']));
    expect(ids(['ADMIN']), containsAll(['cst-allocation', 'eqp-flight-plan', 'hrq-disability-expiry']));
    expect(ids(['QA']), containsAll(['aip-label-review', 'qar-ai-decision']));
    expect(ids(['SYSADMIN']), contains('aip-label-review'));
    expect(ids(['SYSADMIN']), isNot(contains('qar-ai-decision')));
    expect(ids(['LABELER']), {'aip-label-mine'});
    expect(ids(['PM']), contains('eqp-flight-plan'));
    expect(ids(['SALES']), contains('sal-due-lead'));
    expect(ids(['ENG']), isNot(anyOf(contains('eqp-flight-plan'), contains('qar-ai-decision'), contains('cst-allocation'))));
    expect(ids(['FIN']), isNot(contains('cst-allocation'))); // 배분 확정은 FIN(제안자) 아님
  });

  test('출처 이름은 ARB(지금 화면 언어) — ko · en · vi', () {
    expect(src('cst-allocation').label, '입금 배분 확정');
    expect(src('qar-ai-decision').label, 'AI 검토 결정');
    AppLocale.set(const Locale('en'), rebuild: false);
    expect(src('cst-allocation').label, 'Confirm receipt allocation');
    expect(src('hrq-disability-expiry').label, 'Disability recognition expiring soon');
    AppLocale.set(const Locale('vi'), rebuild: false);
    expect(src('eqp-flight-plan').label, 'Phê duyệt kế hoạch bay drone');
    // 예전 출처 9개도 묶음 AB 에서 ARB 로 옮겼다 — vi 화면이면 vi 이름(예전에는 한국어 그대로였다)
    expect(src('sal-discount').label, lookupAppLocalizations(const Locale('vi')).inboxSrcSalDiscount);
    expect(src('sal-discount').label, isNot('견적 할인 승인'));
  });

  test('CST 입금 배분 확정 대기: /cst/inbox/allocation-proposals → 청구 번호 · 원화 · 미수 화면', () async {
    final s = FakeServer();
    s.json('GET', '/api/v1/cst/inbox/allocation-proposals', [
      {'proposalId': 'pp1', 'invoiceNo': 'INV-2026-0001', 'clientName': '합성 발주처', 'valueDate': '2026-12-01', 'amountKrw': 1234567, 'requestedAt': '2026-12-02T01:00:00Z'}
    ]);
    final items = await src('cst-allocation').fetch(ErpApi(s.api()), 'me', ['EXEC']);
    expect(items.single.key, 'cst-alloc:pp1');
    expect(items.single.title, 'INV-2026-0001 ← 1,234,567원');
    expect(items.single.detail, '합성 발주처 · 2026-12-01');
    expect(items.single.link, '/cst/receivables');
    expect(items.single.kind, '입금 배분 확정');
  });

  test('AIP 라벨 검수: 제출이 다 모인 상태(SUBMITTED · AGREED · ADJUDICATION)만 · 내 라벨 과제: active 만', () async {
    final s = FakeServer();
    s.json('GET', '/api/v1/aip/label-queue', [
      {'id': '0192aaaa-1111', 'status': 'OPEN', 'submitted': 0, 'needed': 1},
      {'id': '0192bbbb-2222', 'status': 'SUBMITTED', 'submitted': 1, 'needed': 1, 'createdAt': '2026-12-01T00:00:00Z'},
      {'id': '0192cccc-3333', 'status': 'ADJUDICATION', 'submitted': 2, 'needed': 2},
      {'id': '0192dddd-4444', 'status': 'IN_PROGRESS', 'submitted': 1, 'needed': 2},
    ]);
    s.json('GET', '/api/v1/aip/label-tasks/mine', {
      'active': [
        {'id': '0192eeee-5555', 'status': 'IN_PROGRESS', 'dualLabel': true, 'assignedAt': '2026-12-03T00:00:00Z'}
      ],
      'today': {'submitted': 3},
    });
    final api = ErpApi(s.api());
    final review = await src('aip-label-review').fetch(api, 'me', ['QA']);
    expect(review.map((i) => i.key), ['aip-label:0192bbbb-2222', 'aip-label:0192cccc-3333']);
    expect(review.first.title, '0192bbbb · SUBMITTED · 1/1');
    expect(review.first.link, '/aip/label-review');
    final mine = await src('aip-label-mine').fetch(api, 'me', ['LABELER']);
    expect(mine.single.title, '0192eeee · IN_PROGRESS · ×2');
    expect(mine.single.link, '/aip/labeling');
  });

  test('EQP 비행계획 승인: SUBMITTED 만 요청 · PM 은 내 프로젝트만 · 조종자 본인 제외 · ADMIN 은 전부', () async {
    final s = FakeServer();
    s.json('GET', '/api/v1/eqp/flight-plans', [
      {'id': 'f1', 'projectId': 'p1', 'pilotId': 'other', 'equipmentCode': 'DRN-1', 'registrationNo': 'R-1', 'siteName': '합성 현장', 'plannedFrom': '2026-12-05T01:00:00Z'},
      {'id': 'f2', 'projectId': 'p2', 'pilotId': 'other'},
      {'id': 'f3', 'projectId': 'p1', 'pilotId': 'me'},
    ]);
    s.json('GET', '/api/v1/core/projects', [
      {'id': 'p1', 'projectNo': 'P-1', 'name': '합성', 'serviceType': 'PRECISE_DIAG', 'clientId': 'c1', 'status': 'ACTIVE'}
    ]);
    final api = ErpApi(s.api());
    final pm = await src('eqp-flight-plan').fetch(api, 'me', ['PM']);
    expect(pm.map((i) => i.key), ['eqp-fp:f1']);
    expect(pm.single.title, 'DRN-1 R-1 · 합성 현장');
    expect(pm.single.link, '/drone/plans/f1');
    expect(s.calls('GET', '/api/v1/eqp/flight-plans').first.url.queryParameters['status'], 'SUBMITTED');
    final admin = await src('eqp-flight-plan').fetch(api, 'me', ['ADMIN']);
    expect(admin.map((i) => i.key), ['eqp-fp:f1', 'eqp-fp:f2']);
  });

  test('SAL 점검 도래 자동 리드: autoLead · LEAD 요청 · 담당 미배정 또는 내 담당만', () async {
    final s = FakeServer();
    s.json('GET', '/api/v1/sal/opportunities', {
      'content': [
        {'id': 'o1', 'oppNo': 'OPP-1', 'title': '합성 정기점검 도래', 'ownerId': null, 'dueDate': '2027-01-15'},
        {'id': 'o2', 'oppNo': 'OPP-2', 'title': '남의 리드', 'ownerId': 'someone'},
        {'id': 'o3', 'oppNo': 'OPP-3', 'title': '내 리드', 'ownerId': 'me'},
      ]
    });
    final items = await src('sal-due-lead').fetch(ErpApi(s.api()), 'me', ['SALES']);
    expect(items.map((i) => i.key), ['sal-due:o1', 'sal-due:o3']);
    expect(items.first.title, 'OPP-1 합성 정기점검 도래');
    expect(items.first.detail, '2027-01-15');
    final q = s.calls('GET', '/api/v1/sal/opportunities').single.url.queryParameters;
    expect(q['autoLead'], 'true');
    expect(q['stage'], 'LEAD');
  });

  test('QAR AI 검토 결정: /qar/inbox/ai-decisions → 라운드 AI 검토 화면 링크', () async {
    final s = FakeServer();
    s.json('GET', '/api/v1/qar/inbox/ai-decisions', [
      {'roundId': 'r1', 'reviewId': 'v1', 'reportType': 'RT_PRC', 'roundNo': 1, 'revNo': 0, 'open': 2, 'since': '2026-12-03T00:00:00Z'}
    ]);
    final items = await src('qar-ai-decision').fetch(ErpApi(s.api()), 'me', ['QA']);
    expect(items.single.title, 'RT_PRC · R1 · Rev.0 · 2');
    expect(items.single.link, '/qar/rounds/r1/ai-review');
    expect(items.single.at, '2026-12-03T00:00:00Z');
  });

  test('HRQ 장애 인정 만료 임박(묶음 AA): 집계 API 건수만 — 명단 API(VIEW_PII)는 부르지 않음 · 0건이면 할 일 없음', () async {
    final s = FakeServer();
    s.json('GET', '/api/v1/hrq/disability-profiles/expiring-summary', {'asOf': '2026-12-04', 'days': 30, 'until': '2027-01-03', 'count': 2});
    final items = await src('hrq-disability-expiry').fetch(ErpApi(s.api()), 'me', ['ADMIN']);
    expect(items.single.key, 'hrq-dis-expiring:2026-12-04');
    expect(items.single.title, '2명 · 30일 안 인정 끝');
    expect(items.single.detail, '2026-12-04 ~ 2027-01-03');
    expect(items.single.link, '/hrq/disability');
    expect(items.single.kind, '장애 인정 기간 만료 임박');
    expect(s.calls('GET', '/api/v1/hrq/disability-profiles'), isEmpty);
    expect(s.calls('GET', '/api/v1/hrq/disability-profiles/expiring-summary').single.url.queryParameters, isEmpty,
        reason: '기준 일수는 서버 설정');

    final zero = FakeServer();
    zero.json('GET', '/api/v1/hrq/disability-profiles/expiring-summary', {'asOf': '2026-12-04', 'days': 30, 'until': '2027-01-03', 'count': 0});
    expect(await src('hrq-disability-expiry').fetch(ErpApi(zero.api()), 'me', ['ADMIN']), isEmpty);

    AppLocale.set(const Locale('en'), rebuild: false);
    expect(AppLocale.strings.inboxHrqDisabilityExpiringTitle(3, 14), '3 people · recognition ends within 14 days');
    expect(disabilityExpiryWarnDays, 30);
  });

  test('HRQ 장애 만료 집계 403(권한 없음)은 빈 목록', () async {
    final s = FakeServer();
    s.on('GET', '/api/v1/hrq/disability-profiles/expiring-summary', (_) => problem(403, 'CORE-403-001', 'forbidden'));
    expect(await safeInboxFetch(src('hrq-disability-expiry'), ErpApi(s.api()), 'me', ['ADMIN']), isEmpty);
  });

  test('새 출처도 403 · 404 는 빈 목록(safeInboxFetch)', () async {
    final s = FakeServer();
    s.on('GET', '/api/v1/qar/inbox/ai-decisions', (_) => problem(403, 'CORE-403-001', 'forbidden'));
    s.on('GET', '/api/v1/cst/inbox/allocation-proposals', (_) => problem(404, 'CORE-404-001', 'none'));
    final api = ErpApi(s.api());
    expect(await safeInboxFetch(src('qar-ai-decision'), api, 'me', ['QA']), isEmpty);
    expect(await safeInboxFetch(src('cst-allocation'), api, 'me', ['ADMIN']), isEmpty);
  });
}
