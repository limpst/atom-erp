import 'core_api.dart';
import 'fld_api.dart';
import 'http_client.dart';
import 'labels.dart';
import 'models.dart';
import 'module_apis.dart';

/// 모든 모듈 client 묶음. Provider 로 화면에 내려준다.
class ErpApi {
  ErpApi(this.client)
      : core = CoreApi(client),
        cst = CstApi(client),
        sal = SalApi(client),
        fac = FacApi(client),
        hrq = HrqApi(client),
        eqp = EqpApi(client),
        fcd = FcdApi(client),
        rpt = RptApi(client),
        qar = QarApi(client),
        dem = DemApi(client),
        aip = AipApi(client),
        ptl = PtlApi(client),
        fld = FldApi(client);

  final ApiClient client;
  final CoreApi core;
  final CstApi cst;
  final SalApi sal;
  final FacApi fac;
  final HrqApi hrq;
  final EqpApi eqp;
  final FcdApi fcd;
  final RptApi rpt;
  final QarApi qar;
  final DemApi dem;
  final AipApi aip;
  final PtlApi ptl;
  final FldApi fld;
}

/// "내 할 일" 출처 — erp-web src/api/inbox.ts INBOX_SOURCES 와 같은 범위 · 역할
class InboxSource {
  const InboxSource(this.id, this.label, this.module, this.roles, this.fetch);
  final String id, label, module;
  final List<String> roles;
  final Future<List<InboxItem>> Function(ErpApi api, String me, List<String> roles) fetch;
}

String _won(Object? v) {
  final n = v is num ? v : num.tryParse('$v');
  if (n == null) return '$v';
  if (n != n.roundToDouble()) return '$n';
  return n.round().toString().replaceAllMapped(RegExp(r'(\d)(?=(\d{3})+$)'), (m) => '${m[1]},');
}

String _pct(num? r) => r == null ? '—' : '${(r * 1000).round() / 10}%';
const _stepLabel = {'QA_REVIEW': 'QA 검토', 'PEER_REVIEW': '동료 검토', 'FINAL_APPROVAL': '최종 승인'};

final List<InboxSource> inboxSources = [
  InboxSource('sal-discount', '견적 할인 승인', 'SAL', ['EXEC'], (api, me, roles) async => [
        for (final r in await api.sal.discountInbox())
          InboxItem(
            key: 'sal:${r['estimateId']}', module: 'SAL', kind: '할인 승인',
            title: '${r['estimateNo']} v${r['versionNo']} — 할인 ${_pct(r['discountRate'] as num?)} 승인',
            detail: '${r['opportunityTitle']} · 한도 ${_pct(r['discountLimit'] as num?)}',
            link: '/sal/estimates?opp=${r['opportunityId']}', at: r['requestedAt'] as String?,
          )
      ]),
  InboxSource('cst-budget', '실행예산 결재', 'CST', ['EXEC', 'ADMIN', 'FIN'], (api, me, roles) async => [
        for (final r in await api.cst.budgetInbox())
          InboxItem(
            key: 'cst:${r['revisionId']}', module: 'CST', kind: '예산 결재',
            title: '실행예산 Rev.${r['revNo']} 결재 (${r['status']})',
            detail: 'BAC ${_won(r['bacKrw'])}원 · 예상 이익률 ${r['expectedMarginPct']}%',
            link: '/projects/${r['projectId']}', at: r['requestedAt'] as String?,
          )
      ]),
  InboxSource('cst-rate', '표준 노임 단가 승인', 'CST', ['EXEC'], (api, me, roles) async => [
        for (final r in await api.cst.rates())
          if (r['status'] == 'DRAFT' && r['createdBy'] != me)
            InboxItem(
              key: 'rate:${r['id']}', module: 'CST', kind: '요율 승인',
              title: '${r['rateKind']} ${r['keyCode']} ${_won(r['value'])} 승인',
              detail: '${r['validFrom']} ~ ${r['validTo'] ?? ''}', link: '/admin/labor-rates', at: r['createdAt'] as String?,
            )
      ]),
  InboxSource('hrq-timesheet', '타임시트 승인', 'HRQ', ['PM'], (api, me, roles) async => [
        for (final r in await api.hrq.timesheetInbox())
          InboxItem(
            key: 'hrq:${r['employeeId']}:${r['projectId']}:${r['isoWeek']}', module: 'HRQ', kind: '타임시트 승인',
            title: '${r['empNo']} ${r['employeeName']} — ${r['isoWeek']} ${r['entries']}건 · ${r['hours']}시간',
            detail: '프로젝트 ${'${r['projectId']}'.substring(0, 8)} (내가 책임자)',
            link: '/hrq/timesheets?emp=${r['employeeId']}&week=${r['isoWeek']}', at: r['submittedAt'] as String?,
          )
      ]),
  InboxSource('qar-assignment', 'QAR 검토 배정', 'QAR', ['QA', 'PM', 'EXEC', 'ENG'], (api, me, roles) async => [
        for (final r in await api.qar.assignmentInbox())
          InboxItem(
            key: 'qar:${r['assignmentId']}', module: 'QAR', kind: _stepLabel[r['stepCode']] ?? '${r['stepCode']}',
            title: '${r['reportType']} 보고서 ${_stepLabel[r['stepCode']] ?? r['stepCode']} (라운드 ${r['roundNo']} · Rev.${r['revNo']})',
            detail: r['dueAt'] == null ? null : '기한 ${'${r['dueAt']}'.replaceFirst('T', ' ')}',
            link: '/reports/${r['reportId']}', at: r['assignedAt'] as String?,
          )
      ]),
  InboxSource('fcd-ruleset', '탐지 룰셋 승인(4-eyes)', 'FCD', ['AUDITOR', 'EXEC'], (api, me, roles) async => [
        for (final r in await api.fcd.ruleSets())
          if ((r['status'] == 'DRAFT' || r['status'] == 'PENDING_APPROVAL') && r['authored_by'] != me)
            InboxItem(
              key: 'fcd-rs:${r['version']}', module: 'FCD', kind: '룰셋 승인', title: '룰셋 ${r['version']} 승인',
              detail: '${r['effective_from']} 시행', link: '/fcd/rulesets',
            )
      ]),
  InboxSource('fcd-case', '법인카드 건', 'FCD', ['AUDITOR', 'EMPLOYEE', 'ENG'], (api, me, roles) async => [
        for (final c in await api.fcd.cases())
          if ((roles.contains('AUDITOR') && (c['status'] == 'SUBMITTED' || c['status'] == 'ESCALATED')) ||
              (c['subject_employee_id'] == me && (c['status'] == 'EXPLANATION_REQUESTED' || c['status'] == 'SUPPLEMENT_REQUESTED')))
            InboxItem(
              key: 'fcd-case:${c['id']}', module: 'FCD', kind: c['subject_employee_id'] == me ? '소명 제출' : '판정',
              title: '${c['case_no']} ${c['subject_employee_id'] == me ? '소명 요청' : '판정 대기'}',
              detail: '기한 ${c['due_on']}', link: '/fcd/cases',
            )
      ]),
  InboxSource('aip-promotion', 'AI 모델 승격 승인', 'AIP', ['QA', 'EXEC'], (api, me, roles) async => [
        for (final m in await api.aip.models())
          for (final n in AipApi.promotionNeeds(m, aipNextStages))
            if (n.approver != null && !n.approved && roles.contains(n.approver))
              InboxItem(
                key: 'aip:${m['id']}:${n.to}', module: 'AIP', kind: '승격 승인',
                title: '${m['name']} ${m['version']} → ${n.to} 승인(${n.approver})', link: '/aip?tab=models',
              )
      ]),
  InboxSource('dem', '감리 정정 · 리비전', 'DEM', ['PM'], (api, me, roles) async {
    final out = <InboxItem>[];
    for (final p in await api.dem.projects()) {
      for (final wp in asList(p['workPackages'])) {
        final wpId = '${wp['id']}';
        final logs = '${wp['packageType']}'.endsWith('SUPERVISION')
            ? await api.dem.dailyLogs(wpId).catchError((_) => <Json>[])
            : <Json>[];
        final docs = await api.dem.documents(wpId).catchError((_) => <Json>[]);
        for (final l in logs.where((x) => ((x['pendingAmendments'] as num?) ?? 0) > 0)) {
          Json? d;
          try {
            d = await api.dem.dailyLog('${l['id']}');
          } catch (_) {}
          final pending = asList(d?['amendments']).where((a) => a['status'] == 'PENDING' && a['amendedBy'] != me).toList();
          if (pending.isNotEmpty) {
            out.add(InboxItem(
              key: 'dem-log:${l['id']}', module: 'DEM', kind: '정정 요청', title: '감리일지 ${l['logDate']} 정정 요청 ${pending.length}건',
              detail: pending.first['reason'] as String?, link: '/dem/logs?wp=$wpId&log=${l['id']}', at: pending.first['amendedAt'] as String?,
            ));
          }
        }
        for (final doc in docs) {
          for (final r in asList(doc['revisions']).where((x) => x['status'] == 'INTERNAL_REVIEW')) {
            out.add(InboxItem(
              key: 'dem-rev:${r['id']}', module: 'DEM', kind: '리비전 승인', title: '${doc['docNo']} Rev.${r['revCode']} 내부 검토 승인',
              detail: doc['title'] as String?, link: '/dem',
            ));
          }
        }
      }
    }
    return out;
  }),
];

List<InboxSource> inboxSourcesFor(List<String> roles) => inboxSources.where((s) => s.roles.any(roles.contains)).toList();

/// 403 · 404(권한 없음 · 아직 없는 API)는 빈 목록, 그 밖의 오류는 그대로 던진다
Future<List<InboxItem>> safeInboxFetch(InboxSource s, ErpApi api, String me, List<String> roles) async {
  try {
    return await s.fetch(api, me, roles);
  } on ProblemError catch (e) {
    if (e.status == 403 || e.status == 404) return [];
    rethrow;
  }
}
