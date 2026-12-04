import 'dart:convert';
import 'dart:typed_data';

import 'http_client.dart';

/// 업무 모듈별 API client. 경로 · 본문은 erp-web src/api/*.ts 와 같다.

class SalApi {
  SalApi(this.c);
  final ApiClient c;
  Future<List<Json>> opportunities({String? stage}) => c.list('/sal/opportunities', {'page': 0, 'size': 100, 'stage': stage});
  Future<Json> opportunity(String id) => c.obj('/sal/opportunities/$id');
  Future<Json> createOpportunity(Json body) async => asJson(await c.post('/sal/opportunities', body));
  Future<Json> move(Json o, Json body) async => asJson(await c.post('/sal/opportunities/${o['id']}:move', body, null, vTag(o['version'])));
  Future<Json> approveBid(Json o, {String? note}) async =>
      asJson(await c.post('/sal/opportunities/${o['id']}:approve-bid', {'note': note}, null, vTag(o['version'])));
  Future<Json> calculateFee(Json body) async => asJson(await c.post('/sal/fee-calculations', body));
  Future<List<Json>> estimates(String oppId) => c.list('/sal/opportunities/$oppId/estimates');
  Future<Json> createEstimate(String oppId, Json body) async => asJson(await c.post('/sal/opportunities/$oppId/estimates', body));
  Future<Json> estimate(String id) => c.obj('/sal/estimates/$id');
  Future<Json> issue(String id) async => asJson(await c.post('/sal/estimates/$id:issue', {}));
  Future<Json> approveDiscount(Json e, String decision, {String? comment}) async => asJson(await c.post(
      '/sal/estimates/${e['id']}:approve-discount', {'decision': decision, 'comment': comment}, null, vTag(e['version'])));
  Future<Json> send(String id) async => asJson(await c.post('/sal/estimates/$id:send', {}));
  Future<Json> accept(String id, {String? note}) async => asJson(await c.post('/sal/estimates/$id:accept', {'note': note}));
  Future<Json> reject(String id, {String? note}) async => asJson(await c.post('/sal/estimates/$id:reject', {'note': note}));
  Future<List<Json>> notices({String? status, String? q}) => c.list('/sal/bid-notices', {'size': 200, 'status': status, 'q': q});
  Future<List<Json>> collectLogs({int limit = 10}) => c.list('/sal/collect-logs', {'limit': limit});
  Future<Json> collectNow() async => asJson(await c.post('/sal/bid-notices:collect-now', {}));
  Future<Json> simulate(String oppId, Json body) async => asJson(await c.post('/sal/opportunities/$oppId/simulations', body));
  Future<List<Json>> discountInbox() => c.list('/sal/inbox/discount-approvals');
  // 영업팀장 그룹(관리)
  Future<List<Json>> salesGroup() => c.list('/sal/sales-group-members');
  Future<Json> addSalesGroup(Json body) async => asJson(await c.post('/sal/sales-group-members', body));
  Future<Json> updateSalesGroup(Json m, Json body) async =>
      asJson(await c.patch('/sal/sales-group-members/${m['employeeId']}/${m['groupCode']}', body, ifMatch: vTag(m['version'])));
}

class FacApi {
  FacApi(this.c);
  final ApiClient c;
  Future<List<Json>> buildings({String? q}) => c.list('/fac/buildings', {'q': q, 'size': 200});
  Future<Json> building(String id) => c.obj('/fac/buildings/$id');
  Future<Json> lookup(String address) => c.obj('/fac/register-lookup', {'address': address});
  Future<Json> register(Json body, {String? idempotencyKey}) async => asJson(await c.post('/fac/buildings', body, idempotencyKey));
  Future<List<Json>> tree(String id) => c.list('/fac/buildings/$id/nodes');
  Future<List<Json>> grades(String id) => c.list('/fac/buildings/$id/grades');
  Future<List<Json>> dues(String id) => c.list('/fac/buildings/$id/dues');
  Future<List<Json>> dueList({int? withinDays}) => c.list('/fac/dues', {'withinDays': withinDays});
  Future<Json> classify(String id, String sitbeopClass, String note) async => asJson(await c.put(
      '/fac/buildings/$id/classification', {'sitbeopClass': sitbeopClass, 'bmaTarget': false, 'evidence': {'note': note}}));
  Future<Json> merge(String sourceId, String targetId, String reason) async =>
      asJson(await c.post('/fac/buildings/$sourceId/merge', {'targetId': targetId, 'reason': reason}));
}

class HrqApi {
  HrqApi(this.c);
  final ApiClient c;
  Future<List<Json>> employees() => c.list('/hrq/employees');
  Future<List<Json>> week(String empId, String isoWeek) => c.list('/hrq/timesheets/$empId/weeks/$isoWeek');
  Future<List<Json>> putWeek(String empId, String isoWeek, Json body) async =>
      asList(await c.put('/hrq/timesheets/$empId/weeks/$isoWeek', body));
  Future<Json> approve(List<String> entryIds) async => asJson(await c.post('/hrq/timesheets/approvals', {'entryIds': entryIds}));
  Future<Json> correct(String id, Json body, {String? idempotencyKey}) async =>
      asJson(await c.post('/hrq/timesheets/$id:correct', body, idempotencyKey));
  Future<List<Json>> revisions(String key) => c.list('/hrq/timesheets/keys/$key/revisions');
  Future<Json> closeMonth(String ym) async => asJson(await c.post('/hrq/month-close/$ym', {}));
  Future<Json> reopenMonth(String ym, String reason) async => asJson(await c.post('/hrq/month-close/$ym:reopen', {'reason': reason}));
  Future<List<Json>> monthCloses() => c.list('/hrq/month-close');
  Future<List<Json>> credentials({String? status}) => c.list('/hrq/credentials', {'status': status});
  Future<dynamic> approveCredential(String id) => c.post('/hrq/credentials/$id:approve');
  Future<dynamic> rejectCredential(String id, String reason) => c.post('/hrq/credentials/$id:reject', {'reason': reason});
  Future<Json> compliance({String? date}) => c.obj('/hrq/compliance', {'date': date});
  Future<Json> forecast({String? from, String? to}) => c.obj('/hrq/compliance:forecast', {'from': from, 'to': to});
  Future<List<Json>> timesheetInbox() => c.list('/hrq/inbox/timesheet-approvals');
}

class EqpApi {
  EqpApi(this.c);
  final ApiClient c;
  Future<List<Json>> equipment() => c.list('/eqp/equipment', {'size': 500});
  Future<List<Json>> calibrationStatus({int? withinDays}) => c.list('/eqp/calibration-status', {'withinDays': withinDays});
  Future<List<Json>> reservations({String? equipmentId}) => c.list('/eqp/reservations', {'equipmentId': equipmentId});
  Future<Json> reserve(Json body) async => asJson(await c.post('/eqp/reservations', body));
  Future<Json> approve(String id) async => asJson(await c.post('/eqp/reservations/$id:approve', {}));
  Future<Json> cancel(String id) async => asJson(await c.post('/eqp/reservations/$id:cancel', {}));
  Future<Json> issueLabel(String id) async => asJson(await c.post('/eqp/equipment/$id/labels', {'rotate': false}));
  Future<Json> scan(String token) => c.obj('/eqp/scan/${Uri.encodeComponent(token)}');
  Future<Json> checkout(Json body) async => asJson(await c.post('/eqp/checkouts', body));
  Future<Json> giveBack(String checkoutId, Json postCheck) async =>
      asJson(await c.post('/eqp/checkouts/$checkoutId/return', {'postCheck': postCheck}));

  /// QR 라벨 URL 또는 토큰 문자열에서 토큰만 꺼낸다(erp-web parseQrToken 과 같음)
  static String parseQrToken(String input) {
    final s = input.trim();
    final m = RegExp(r'/q/([^/?#\s]+)').firstMatch(s);
    return m != null ? Uri.decodeComponent(m.group(1)!) : s;
  }
}

class FcdApi {
  FcdApi(this.c);
  final ApiClient c;
  Future<List<Json>> cases() => c.list('/fcd/cases');
  Future<Json> caseDetail(String id) => c.obj('/fcd/cases/$id');
  Future<List<Json>> transactions({String? from, String? to}) => c.list('/fcd/transactions', {'from': from, 'to': to});
  Future<List<Json>> risk(String txnId) => c.list('/fcd/transactions/$txnId/risk');
  Future<Json> requestExplanation(String id) async => asJson(await c.post('/fcd/cases/$id:request-explanation'));
  Future<Json> explain(String id, Json body) async => asJson(await c.post('/fcd/cases/$id/explanations', body));
  Future<dynamic> requestSupplement(String id, {String? note}) => c.post('/fcd/cases/$id:request-supplement', {'note': note});
  Future<dynamic> escalate(String id) => c.post('/fcd/cases/$id:escalate');
  Future<Json> resolve(String id, Json body) async => asJson(await c.post('/fcd/cases/$id:resolve', body));
  Future<Json> runReviewQueue(String ym, String policy, [Json? override]) async =>
      asJson(await c.post('/fcd/review-queue/$ym:run', {'policy': policy, ...?override}));

  /// 명세서 업로드(multipart/form-data, 필드 file)
  Future<Json> uploadStatement(String filename, Uint8List bytes) async {
    final boundary = '----atomerp${DateTime.now().microsecondsSinceEpoch}';
    final head = '--$boundary\r\nContent-Disposition: form-data; name="file"; filename="$filename"\r\n'
        'Content-Type: application/octet-stream\r\n\r\n';
    final body = BytesBuilder()
      ..add(utf8.encode(head))
      ..add(bytes)
      ..add('\r\n--$boundary--\r\n'.codeUnits);
    final r = await c.request('POST', '/fcd/imports', rawBody: body.toBytes(), contentType: 'multipart/form-data; boundary=$boundary');
    return asJson(r.data);
  }

  Future<Json> commitImport(String id) async => asJson(await c.post('/fcd/imports/$id:commit'));
  Future<Json> discardImport(String id) async => asJson(await c.post('/fcd/imports/$id:discard'));
  Future<List<Json>> imports() => c.list('/fcd/imports');
  Future<Json> importBatch(String id) => c.obj('/fcd/imports/$id');
  Future<List<Json>> dedupCandidates() => c.list('/fcd/dedup-candidates');
  Future<Json> decideDedup(String id, String decision) async => asJson(await c.post('/fcd/dedup-candidates/$id:decide', {'decision': decision}));
  Future<List<Json>> ruleSets() => c.list('/fcd/rule-sets');
  Future<Json> draftRuleSet(String yaml) async => asJson((await c.request('POST', '/fcd/rule-sets',
          rawBody: Uint8List.fromList(utf8.encode(yaml)), contentType: 'application/yaml'))
      .data);
  Future<Json> approveRuleSet(String version, {String? name}) async =>
      asJson((await c.request('POST', '/fcd/rule-sets/${Uri.encodeComponent(version)}:approve',
          query: {'name': name}, body: const <String, dynamic>{}))
          .data);
  Future<List<Json>> cards() => c.list('/fcd/cards');
}

class RptApi {
  RptApi(this.c);
  final ApiClient c;
  Future<List<Json>> reports(String projectId) => c.list('/rpt/reports', {'projectId': projectId});
  Future<Json> report(String id) => c.obj('/rpt/reports/$id');
  Future<Json> create(Json body) async => asJson(await c.post('/rpt/reports', body));
  Future<Json> freeze(String id, Json body) async => asJson(await c.post('/rpt/reports/$id/snapshots', body));
  Future<Json> revision(String revId) => c.obj('/rpt/revisions/$revId');
  Future<Json> compose(String revId) async => asJson(await c.post('/rpt/revisions/$revId/compose'));
  Future<Json> grade(String revId) => c.obj('/rpt/revisions/$revId/grade');
  Future<List<Json>> sections(String revId) => c.list('/rpt/revisions/$revId/sections');
  Future<Json> anchors(String revId) => c.obj('/rpt/revisions/$revId/anchors');
  String hwpxPath(String revId) => '/rpt/revisions/$revId/files/report.hwpx';
  String dxfPath(String revId, String building, String floor) =>
      '/rpt/revisions/$revId/drawings/${Uri.encodeComponent(building)}/${Uri.encodeComponent(floor)}.dxf';
  Future<Json> decideGrade(String revId, Json body) async =>
      asJson(await c.put('/rpt/revisions/$revId/grade/decision', body, etagFrom: '/rpt/revisions/$revId'));
  Future<Json> render(String revId) async => asJson(await c.post('/rpt/revisions/$revId/render'));
  Future<Json> reviewRequest(String revId) async => asJson(await c.post('/rpt/revisions/$revId/review-request'));
  Future<Json> publish(String revId) async => asJson(await c.post('/rpt/revisions/$revId/publish'));
  Future<Json> deliver(String revId, String recipientName) async =>
      asJson(await c.post('/rpt/revisions/$revId/delivery-confirmation', {'recipientName': recipientName}));

  /// 합성 스냅샷(가짜 결함) — erp-web syntheticFreeze 와 같은 모양
  static Json syntheticFreeze() => {
        'facilityName': '(합성) 한빛타워',
        'buildings': [
          {'code': 'B01', 'name': '본관', 'grossAreaM2': 5200.5}
        ],
        'memberGroups': [
          {'buildingCode': 'B01', 'floorCode': '1F', 'memberType': 'COLUMN', 'memberCount': 10},
          {'buildingCode': 'B01', 'floorCode': '2F', 'memberType': 'COLUMN', 'memberCount': 10},
        ],
        'defects': [
          {
            'id': 'D-0001', 'buildingCode': 'B01', 'floorCode': '1F', 'memberType': 'COLUMN', 'memberId': '1F-COL-01',
            'defectType': 'CRACK', 'widthMm': 0.25, 'lengthM': 1.2, 'polyline': [[1000, 2000], [1400, 2600]],
          },
          {
            'id': 'D-0002', 'buildingCode': 'B01', 'floorCode': '2F', 'memberType': 'COLUMN', 'memberId': '2F-COL-03',
            'defectType': 'CRACK', 'widthMm': 0.15, 'lengthM': 0.8, 'polyline': [[500, 900], [800, 1300]],
          },
        ],
      };
}

class QarApi {
  QarApi(this.c);
  final ApiClient c;
  Future<Json> create(String revisionId) async => asJson(await c.post('/qar/reviews', {'revisionId': revisionId}));
  Future<Json> review(String id) => c.obj('/qar/reviews/$id');
  Future<List<Json>> byReport(String reportId) => c.list('/qar/reviews', {'reportId': reportId});
  Future<Json> autocheck(String id) async => asJson(await c.post('/qar/reviews/$id/autocheck-runs'));
  Future<Json> checklist(String roundId) => c.obj('/qar/rounds/$roundId/checklist');
  Future<Json> answer(String roundId, String itemId, String stage, String answer) async =>
      asJson(await c.put('/qar/rounds/$roundId/checklist/$itemId', {'stage': stage, 'answer': answer}));
  Future<Json> submit(Json r) async => asJson(await c.post('/qar/reviews/${r['id']}/submit', {}, null, vTag(r['version'])));
  Future<Json> runAiJobs() async => asJson(await c.post('/qar/ai-jobs:run'));
  Future<Json> assign(String roundId, String assigneeId) async =>
      asJson(await c.post('/qar/rounds/$roundId/assignments', {'stepCode': 'QA_REVIEW', 'assigneeId': assigneeId}));
  Future<Json> decide(Json r, String roundId, String decision, {String? rejectSummary}) async => asJson(await c.post(
      '/qar/rounds/$roundId/decision', {'decision': decision, 'rejectSummary': rejectSummary}, null, vTag(r['version'])));
  Future<Json> approve(Json r) async => asJson(await c.post('/qar/reviews/${r['id']}/approve', {}, null, vTag(r['version'])));
  Future<List<Json>> assignmentInbox() => c.list('/qar/inbox/assignments');
  // QA 검토자 프로필(관리)
  Future<List<Json>> reviewerProfiles() => c.list('/qar/reviewer-profiles');
  Future<Json> createReviewer(Json body) async => asJson(await c.post('/qar/reviewer-profiles', body));
  Future<Json> updateReviewer(Json p, Json body) async =>
      asJson(await c.patch('/qar/reviewer-profiles/${p['employeeId']}', body, ifMatch: vTag(p['version'])));
}

class DemApi {
  DemApi(this.c);
  final ApiClient c;
  Future<List<Json>> projects() => c.list('/dem/projects');
  Future<Json> supervisors(String wp) => c.obj('/dem/work-packages/$wp/supervisors');
  Future<Json> assign(String wp, Json body) async => asJson(await c.post('/dem/work-packages/$wp/supervisors', body));
  Future<Json> release(String id, String releasedOn) async => asJson(await c.post('/dem/supervisors/$id:release', {'releasedOn': releasedOn}));
  Future<List<Json>> dailyLogs(String wp) => c.list('/dem/work-packages/$wp/daily-logs');
  Future<Json> dailyLog(String id) => c.obj('/dem/daily-logs/$id');
  Future<List<Json>> documents(String wp) => c.list('/dem/work-packages/$wp/documents');
  Future<List<Json>> transmittals(String wp) => c.list('/dem/work-packages/$wp/transmittals');
  Future<Json> issue(Json body) async => asJson(await c.post('/dem/transmittals', body));
  Future<List<Json>> comments(String revisionId) => c.list('/dem/revisions/$revisionId/comments');
  Future<Json> addComment(String revisionId, Json body) async => asJson(await c.post('/dem/revisions/$revisionId/comments', body));
  Future<Json> reply(String commentId, Json body) async => asJson(await c.post('/dem/comments/$commentId/replies', body));
  Future<Json> revisionCommand(String id, String cmd) async => asJson(await c.post('/dem/revisions/$id:$cmd', {}));
  Future<Json> template(String phaseCode, String date) => c.obj('/dem/checklist-templates/$phaseCode', {'date': date});
  /// 감리원 지정 전 HRQ 자격 미리 보기(credentials[] · status · expiresOn) — 묶음 AI
  Future<Json> employee(String employeeId) => c.obj('/hrq/employees/$employeeId');

  /// 감리일지 저장 · 제출(PUT, clientOpId 로 멱등). httpStatus · replayed 를 붙여 돌려준다.
  Future<Json> upsertLog(String wpId, String date, Json body) async {
    final r = await c.request('PUT', '/dem/daily-logs/$wpId/$date', body: body);
    final d = asJson(r.data);
    return {...d, 'httpStatus': r.status, 'replayed': (d['replayed'] == true) || r.replayed};
  }

  Future<Json> requestCorrection(String logId, Json body, {String? idempotencyKey}) async =>
      asJson(await c.post('/dem/daily-logs/$logId/amendments', body, idempotencyKey));
  Future<Json> decideCorrection(String logId, String amendmentId, String decision, {String? note}) async => asJson(
      await c.post('/dem/daily-logs/$logId/amendments/$amendmentId:$decision', note == null || note.isEmpty ? {} : {'note': note}));
}

class AipApi {
  AipApi(this.c);
  final ApiClient c;
  Future<List<Json>> jobs({String? status, String? serviceCode}) => c.list('/aip/jobs', {'status': status, 'serviceCode': serviceCode});
  Future<Json> job(String id) => c.obj('/aip/jobs/$id');
  Future<List<Json>> events(String id) => c.list('/aip/jobs/$id/events');
  Future<Json> cancel(String id) async => asJson(await c.delete('/aip/jobs/$id'));
  Future<List<Json>> models() => c.list('/aip/models');
  Future<Json> approve(String id, String role) async => asJson(await c.post('/aip/models/$id/approval', {'role': role}));
  Future<Json> promote(String id, String targetStage, {String? serviceCode, num? trafficPct}) async => asJson(await c.post(
      '/aip/models/$id/promote', {'targetStage': targetStage, 'serviceCode': serviceCode, 'trafficPct': trafficPct}));
  Future<List<Json>> suggestions({String? status}) => c.list('/aip/suggestions', {'status': status});
  Future<Json> decide(String id, String decision, {String? reasonCode}) async =>
      asJson(await c.post('/aip/suggestions/$id/decision', {'decision': decision, 'reasonCode': reasonCode}));

  /// 추론 감사 — 원문(prompt · 결과)은 버리고 해시 · 메타만 남긴다(erp-web auditHashesOnly 와 같음)
  Future<List<Json>> audit({String? from, String? to}) async =>
      (await c.list('/aip/audit', {'from': from, 'to': to})).map(auditHashesOnly).toList();

  static const auditKeys = [
    'job_id', 'created_at', 'service_code', 'model_name', 'model_version', 'adapter', 'prompt_key', 'prompt_version',
    'input_sha256', 'output_sha256', 'latency_ms', 'partition_name', 'project_id',
  ];
  static Json auditHashesOnly(Json row) => {for (final k in auditKeys) k: row[k]};

  /// 다음 단계로 가려면 필요한 승인(SHADOW 진입 = QA, PRODUCTION 진입 = EXEC)
  static List<({String to, String? approver, bool approved})> promotionNeeds(Json m, Map<String, List<String>> next) {
    const req = {'SHADOW': 'QA', 'PRODUCTION': 'EXEC'};
    return (next['${m['stage']}'] ?? const <String>[])
        .where((t) => t != 'REJECTED' && t != 'ROLLED_BACK' && t != 'ARCHIVED')
        .map((to) {
      final a = req[to];
      final ok = a == null || (a == 'QA' ? m['approved_by'] != null : m['exec_approved_by'] != null);
      return (to: to, approver: a, approved: ok);
    }).toList();
  }
}

class PtlApi {
  PtlApi(this.c);
  final ApiClient c;
  Future<Json> me() => c.obj('/ptl/me');
  Future<List<Json>> buildings() => c.list('/ptl/buildings');
  Future<List<Json>> schedule() => c.list('/ptl/inspection-schedule');
  Future<List<Json>> reports() => c.list('/ptl/reports');
  Future<ApiResponse> download(String id) =>
      c.request('POST', '/ptl/reports/$id:download', accept: 'application/pdf, application/problem+json', asBytes: true);
  Future<List<Json>> serviceRequests() => c.list('/ptl/service-requests');
  Future<Json> submitRequest(Json body, {String? idempotencyKey}) async =>
      asJson(await c.post('/ptl/service-requests', body, idempotencyKey));
  Future<List<Json>> notifications({bool? unread}) => c.list('/ptl/notifications', {'unread': unread});
  Future<dynamic> markRead(String id) => c.post('/ptl/notifications/$id:read', {});
}
