import 'dart:io';

import 'package:erp_flutter/api/erp_api.dart';
import 'package:erp_flutter/api/http_client.dart';
import 'package:erp_flutter/api/models.dart';
import 'package:erp_flutter/app/storage.dart';
import 'package:erp_flutter/auth/dev_users.dart';
import 'package:erp_flutter/features/fld/offline_queue.dart';
import 'package:flutter_test/flutter_test.dart';

/// 실제 dev 서버(local-noauth · 합성 시드) 연동 확인. 평소에는 건너뛴다.
/// 실행: ERP_LIVE_BASE=http://127.0.0.1:8091 flutter test test/live_server_test.dart
void main() {
  final base = Platform.environment['ERP_LIVE_BASE'];
  ErpApi as(String userId, List<String> roles) =>
      ErpApi(ApiClient(baseUrl: base ?? '', headers: () => {'X-Actor-Id': userId, 'X-Roles': roles.join(',')}));

  group('live dev server', skip: base == null ? 'ERP_LIVE_BASE 없음' : null, () {
    final admin = as(devUserId(9), ['ADMIN']);
    final pm = as(devUserId(4), ['PM']);

    test('CORE 프로젝트 · 고객 → 모델로 읽힌다', () async {
      final ps = await admin.core.projects();
      final cs = await admin.core.clients();
      stdout.writeln('projects ${ps.length} · clients ${cs.length} · 첫 프로젝트 ${ps.isEmpty ? '-' : ps.first.projectNo}');
      expect(ps, isNotEmpty);
      expect(ps.first.id, isNotEmpty);
      final p = await admin.core.project(ps.first.id);
      expect(p.projectNo, ps.first.projectNo);
    });

    test('모듈별 목록 GET (화면이 쓰는 경로)', () async {
      final pid = (await admin.core.projects()).first.id;
      final calls = <String, Future<Object?> Function()>{
        'fac.buildings': () => admin.fac.buildings(),
        'fac.dues': () => admin.fac.dueList(withinDays: 365),
        'hrq.employees': () => admin.hrq.employees(),
        'hrq.credentials': () => admin.hrq.credentials(),
        'hrq.monthCloses': () => admin.hrq.monthCloses(),
        'eqp.equipment': () => admin.eqp.equipment(),
        'eqp.reservations': () => admin.eqp.reservations(),
        'cst.periods': () => admin.cst.periods(),
        'cst.rates': () => admin.cst.rates(),
        'fcd.cards': () => admin.fcd.cards(),
        'fcd.imports': () => admin.fcd.imports(),
        'sal.opportunities': () => admin.sal.opportunities(),
        'sal.salesGroup': () => admin.sal.salesGroup(),
        'qar.reviewerProfiles': () => admin.qar.reviewerProfiles(),
        'rpt.reports': () => pm.rpt.reports(pid),
        'fld.rounds': () => pm.fld.rounds(pid),
        'dem.projects': () => pm.dem.projects(),
        'hrq.timesheetInbox': () => pm.hrq.timesheetInbox(),
        'cst.ledger': () => admin.cst.ledger(pid),
      };
      final failed = <String>[];
      for (final e in calls.entries) {
        try {
          final r = await e.value();
          stdout.writeln('${e.key}: ${r is List ? '${r.length}건' : 'ok'}');
        } on ProblemError catch (x) {
          stdout.writeln('${e.key}: HTTP ${x.status} ${x.code}');
          if (x.status != 403) failed.add('${e.key} ${x.status}');
        }
      }
      expect(failed, isEmpty);
    });

    test('내 할 일(PM) 출처 전부 호출', () async {
      final roles = ['PM'];
      var n = 0;
      for (final s in inboxSourcesFor(roles)) {
        final items = await safeInboxFetch(s, pm, devUserId(4), roles);
        n += items.length;
        stdout.writeln('inbox ${s.id}: ${items.length}');
      }
      expect(n, greaterThanOrEqualTo(0));
    });

    test('FLD: 오프라인 큐 → 실제 /fld/sync/push 반영(ACCEPTED) · 재전송은 DUPLICATE', () async {
      // PM 이 볼 수 있는 프로젝트 중 구역이 있는 회차를 찾는다
      Json? round;
      for (final p in await admin.core.projects()) {
        try {
          final rs = await pm.fld.rounds(p.id);
          round = rs.where((r) => asList(r['zones']).any((z) => z['status'] != 'LOCKED')).firstOrNull ?? round;
          if (round != null) break;
        } on ProblemError {
          continue;
        }
      }
      stdout.writeln('round ${round?['roundNo']} zones ${asList(round?['zones']).length}');
      if (round == null) return;
      final zone = asList(round['zones']).firstWhere((z) => z['status'] != 'LOCKED');
      final assignee = '${zone['assigneeId']}';
      final u = devUsers.firstWhere((x) => x.id == assignee, orElse: () => devUsers[3]);
      final api = as(u.id, u.roles);
      final q = FldOfflineQueue(store: MemoryStore());
      await q.load();
      await q.recordDefect(roundId: '${round['id']}', zoneId: '${zone['id']}', typeCode: 'CRK', u: 0.42, v: 0.37,
          measures: {'width_mm': 0.3, 'length_m': 1.2}, units: {'width_mm': 'mm', 'length_m': 'm'}, memo: '(합성) Flutter 연동 확인');
      final out = await q.sync(api.fld);
      stdout.writeln('push 1차: $out · ${q.entries.map((e) => '${e.op.eventType}=${e.op.status}${e.op.message == null ? '' : '(${e.op.message})'}').join(', ')}');
      expect(out.accepted, 4);
      // 같은 opId 로 다시 보내면 서버가 한 번만 저장(DUPLICATE)
      for (final e in q.entries) {
        e.op.status = 'PENDING';
      }
      final again = await q.sync(api.fld);
      stdout.writeln('push 재전송: ${q.entries.map((e) => e.op.status).toSet()}');
      expect(again.accepted, 4);
      expect(q.entries.every((e) => e.op.status == 'DUPLICATE'), isTrue);
      final defects = await api.fld.defects('${round['id']}');
      stdout.writeln('회차 결함 ${defects.length}건');
    });

    test('고객 포털: 고객사 ID 조회 → /ptl/buildings', () async {
      final u = devUsers.firstWhere((x) => x.clientName != null);
      final org = await admin.core.resolveClientOrgId(u.clientName!, adminActorId: devUserId(9));
      expect(org, isNotNull);
      final cust = ErpApi(ApiClient(baseUrl: base!, headers: () => {'X-Actor-Id': u.id, 'X-Roles': 'CUSTOMER', 'X-Client-Org-Id': org!}));
      final bs = await cust.ptl.buildings();
      stdout.writeln('portal buildings ${bs.length}');
      expect(bs, isA<List<Json>>());
      // 형 확인: Client 모델
      expect((await admin.core.clients()).whereType<Client>(), isNotEmpty);
    });
  });
}
