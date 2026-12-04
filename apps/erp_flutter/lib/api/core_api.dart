import 'http_client.dart';
import 'models.dart';

/// CORE 프로젝트 · 고객 · 직원 + CST 원가 · 수익성 · EVM · 회계기간 · 요율
class CoreApi {
  CoreApi(this.c);
  final ApiClient c;

  Future<List<Project>> projects({String? status}) async =>
      (await c.list('/core/projects', {'status': status})).map(Project.fromJson).toList();
  Future<Project> project(String id) async => Project.fromJson(await c.obj('/core/projects/$id'));
  Future<Project> createProject(CreateProjectRequest r) async => Project.fromJson(asJson(await c.post('/core/projects', r.toJson())));
  Future<List<Json>> members(String id) => c.list('/core/projects/$id/members');
  Future<Json> assignMember(String id, Json body) async => asJson(await c.post('/core/projects/$id/members', body));
  Future<List<Client>> clients() async => (await c.list('/core/clients')).map(Client.fromJson).toList();
  Future<Json> createClient(Json body) async => asJson(await c.post('/core/clients', body));

  /// dev 전용: 고객 사용자의 고객사 ID 를 이름으로 찾는다(경영지원 헤더로 고객 목록 1회 조회 — local-noauth 개발 서버에서만).
  Future<String?> resolveClientOrgId(String clientName, {required String adminActorId}) async {
    final r = await c.request('GET', '/core/clients', headersOverride: {'X-Actor-Id': adminActorId, 'X-Roles': 'ADMIN'});
    for (final x in asList(r.data)) {
      if (x['name'] == clientName) return x['id'] as String?;
    }
    return null;
  }
}

class CstApi {
  CstApi(this.c);
  final ApiClient c;
  Future<List<Json>> budgets(String projectId) => c.list('/cst/projects/$projectId/budget-revisions');
  Future<Json> submitBudget(String projectId, Json rev) async =>
      asJson(await c.post('/cst/projects/$projectId/budget-revisions/${rev['id']}:submit', null, null, vTag(rev['version'])));
  Future<Json> approveBudget(String projectId, Json rev) async =>
      asJson(await c.post('/cst/projects/$projectId/budget-revisions/${rev['id']}:approve', null, null, vTag(rev['version'])));
  Future<Json> profitability(String projectId) => c.obj('/cst/projects/$projectId/profitability');
  Future<Json> evm(String projectId, {String? asOf}) => c.obj('/cst/projects/$projectId/evm', {'asOf': asOf});
  Future<List<Json>> ledger(String projectId, {String? from, String? to}) =>
      c.list('/cst/projects/$projectId/ledger', {'from': from, 'to': to});
  Future<List<Json>> evmSnapshots(String projectId, {String? from, String? to}) =>
      c.list('/cst/projects/$projectId/evm/snapshots', {'from': from, 'to': to});
  Future<List<Json>> periods() => c.list('/cst/periods');
  Future<Json> period(String ym) => c.obj('/cst/periods/$ym');
  Future<List<Json>> reconciliations(String ym) => c.list('/cst/periods/$ym/reconciliations');
  Future<Json> closePeriod(String ym) async => asJson(await c.post('/cst/periods/$ym:close'));
  Future<Json> reopenPeriod(String ym, String reason) async => asJson(await c.post('/cst/periods/$ym:reopen', {'reason': reason}));
  Future<List<Json>> budgetInbox() => c.list('/cst/inbox/budget-approvals');

  // 표준 노임 단가 · 요율(관리)
  Future<List<Json>> rates({String? kind}) => c.list('/cst/rates', {'kind': kind});
  Future<Json> registerRate(Json body) async => asJson(await c.post('/cst/rates', body));
  Future<Json> editRate(Json r, Json body) async => asJson(await c.patch('/cst/rates/${r['id']}', body, ifMatch: vTag(r['version'])));
  Future<Json> approveRate(Json r) async => asJson(await c.post('/cst/rates/${r['id']}:approve', {}, null, vTag(r['version'])));
  Future<Json> rejectRate(Json r, String reason) async =>
      asJson(await c.post('/cst/rates/${r['id']}:reject', {'reason': reason}, null, vTag(r['version'])));
  Future<Json> retireRate(Json r, String validTo) async =>
      asJson(await c.post('/cst/rates/${r['id']}:retire', {'validTo': validTo}, null, vTag(r['version'])));
}
