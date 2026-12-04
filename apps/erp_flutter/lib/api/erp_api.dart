import '../l10n/app_locale.dart';
import '../l10n/app_localizations.dart';
import '../l10n/formats.dart';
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
  const InboxSource(this.id, String label, this.module, this.roles, this.fetch)
      : _label = label,
        _l10n = null;

  /// 출처 이름을 ARB 키로(지금 화면 언어 [AppLocale.strings]) — 2026-12-04 묶음 W 부터 새 출처
  const InboxSource.l10n(this.id, String Function(AppLocalizations t) label, this.module, this.roles, this.fetch)
      : _label = null,
        _l10n = label;

  final String id, module;
  final String? _label;
  final String Function(AppLocalizations t)? _l10n;
  final List<String> roles;
  final Future<List<InboxItem>> Function(ErpApi api, String me, List<String> roles) fetch;

  /// 표시 이름(ARB 출처는 지금 화면 언어)
  String get label => _l10n?.call(AppLocale.strings) ?? _label!;
}

/// 장애 정보 인정 기간 "만료 임박" 기준(일) — 인정 끝(validTo)이 오늘부터 이 날 수 안이면 내 할 일에 올린다
const disabilityExpiryWarnDays = 30;

/// 내 할 일 "오늘"(시험에서 바꾼다)
DateTime Function() inboxNow = DateTime.now;

String _ymd(DateTime d) =>
    '${d.year.toString().padLeft(4, '0')}-${d.month.toString().padLeft(2, '0')}-${d.day.toString().padLeft(2, '0')}';

String _short(Object? id) {
  final s = '${id ?? ''}';
  return s.length > 8 ? s.substring(0, 8) : s;
}

String _won(Object? v) {
  final n = v is num ? v : num.tryParse('$v');
  if (n == null) return '$v';
  if (n != n.roundToDouble()) return '$n';
  return n.round().toString().replaceAllMapped(RegExp(r'(\d)(?=(\d{3})+$)'), (m) => '${m[1]},');
}

String _pct(num? r) => r == null ? '—' : '${(r * 1000).round() / 10}%';
/// QAR 배정 단계 이름(현재 화면 언어, 묶음 AB). 모르는 단계는 null
String? _stepLabel(Object? code) => switch (code) {
      'QA_REVIEW' => AppLocale.strings.inboxStepQaReview,
      'PEER_REVIEW' => AppLocale.strings.inboxStepPeerReview,
      'FINAL_APPROVAL' => AppLocale.strings.inboxStepFinalApproval,
      _ => null,
    };

// 2026-12-04 묶음 AB: 예전 출처 9개도 출처 이름 · 종류 · 내용을 ARB 로(지금 화면 언어). ko 문구는 예전과 같다.
final List<InboxSource> inboxSources = [
  InboxSource.l10n('sal-discount', (t) => t.inboxSrcSalDiscount, 'SAL', ['EXEC'], (api, me, roles) async => [
        for (final r in await api.sal.discountInbox())
          InboxItem(
            key: 'sal:${r['estimateId']}', module: 'SAL', kind: AppLocale.strings.inboxKindDiscount,
            title: AppLocale.strings.inboxDiscountTitle('${r['estimateNo']}', '${r['versionNo']}', _pct(r['discountRate'] as num?)),
            detail: AppLocale.strings.inboxDiscountDetail('${r['opportunityTitle']}', _pct(r['discountLimit'] as num?)),
            link: '/sal/estimates?opp=${r['opportunityId']}', at: r['requestedAt'] as String?,
          )
      ]),
  InboxSource.l10n('cst-budget', (t) => t.inboxSrcCstBudget, 'CST', ['EXEC', 'ADMIN', 'FIN'], (api, me, roles) async => [
        for (final r in await api.cst.budgetInbox())
          InboxItem(
            key: 'cst:${r['revisionId']}', module: 'CST', kind: AppLocale.strings.inboxKindBudget,
            title: AppLocale.strings.inboxBudgetTitle('${r['revNo']}', '${r['status']}'),
            detail: AppLocale.strings.inboxBudgetDetail(_won(r['bacKrw']), '${r['expectedMarginPct']}'),
            link: '/projects/${r['projectId']}', at: r['requestedAt'] as String?,
          )
      ]),
  InboxSource.l10n('cst-rate', (t) => t.inboxSrcCstRate, 'CST', ['EXEC'], (api, me, roles) async => [
        for (final r in await api.cst.rates())
          if (r['status'] == 'DRAFT' && r['createdBy'] != me)
            InboxItem(
              key: 'rate:${r['id']}', module: 'CST', kind: AppLocale.strings.inboxKindRate,
              title: AppLocale.strings.inboxRateTitle('${r['rateKind']}', '${r['keyCode']}', _won(r['value'])),
              detail: '${r['validFrom']} ~ ${r['validTo'] ?? ''}', link: '/admin/labor-rates', at: r['createdAt'] as String?,
            )
      ]),
  InboxSource.l10n('hrq-timesheet', (t) => t.inboxSrcHrqTimesheet, 'HRQ', ['PM'], (api, me, roles) async => [
        for (final r in await api.hrq.timesheetInbox())
          InboxItem(
            key: 'hrq:${r['employeeId']}:${r['projectId']}:${r['isoWeek']}', module: 'HRQ', kind: AppLocale.strings.inboxKindTimesheet,
            title: AppLocale.strings.inboxTimesheetTitle('${r['empNo']}', '${r['employeeName']}', '${r['isoWeek']}', '${r['entries']}', '${r['hours']}'),
            detail: AppLocale.strings.inboxTimesheetDetail('${r['projectId']}'.substring(0, 8)),
            link: '/hrq/timesheets?emp=${r['employeeId']}&week=${r['isoWeek']}', at: r['submittedAt'] as String?,
          )
      ]),
  InboxSource.l10n('qar-assignment', (t) => t.inboxSrcQarAssignment, 'QAR', ['QA', 'PM', 'EXEC', 'ENG'], (api, me, roles) async => [
        for (final r in await api.qar.assignmentInbox())
          InboxItem(
            key: 'qar:${r['assignmentId']}', module: 'QAR', kind: _stepLabel(r['stepCode']) ?? '${r['stepCode']}',
            title: AppLocale.strings.inboxQarTitle('${r['reportType']}', _stepLabel(r['stepCode']) ?? '${r['stepCode']}', '${r['roundNo']}', '${r['revNo']}'),
            detail: r['dueAt'] == null ? null : AppLocale.strings.inboxDue('${r['dueAt']}'.replaceFirst('T', ' ')),
            link: '/reports/${r['reportId']}', at: r['assignedAt'] as String?,
          )
      ]),
  InboxSource.l10n('fcd-ruleset', (t) => t.inboxSrcFcdRuleset, 'FCD', ['AUDITOR', 'EXEC'], (api, me, roles) async => [
        for (final r in await api.fcd.ruleSets())
          if ((r['status'] == 'DRAFT' || r['status'] == 'PENDING_APPROVAL') && r['authored_by'] != me)
            InboxItem(
              key: 'fcd-rs:${r['version']}', module: 'FCD', kind: AppLocale.strings.inboxKindRuleset, title: AppLocale.strings.inboxRulesetTitle('${r['version']}'),
              detail: AppLocale.strings.inboxRulesetDetail('${r['effective_from']}'), link: '/fcd/rulesets',
            )
      ]),
  InboxSource.l10n('fcd-case', (t) => t.inboxSrcFcdCase, 'FCD', ['AUDITOR', 'EMPLOYEE', 'ENG'], (api, me, roles) async => [
        for (final c in await api.fcd.cases())
          if ((roles.contains('AUDITOR') && (c['status'] == 'SUBMITTED' || c['status'] == 'ESCALATED')) ||
              (c['subject_employee_id'] == me && (c['status'] == 'EXPLANATION_REQUESTED' || c['status'] == 'SUPPLEMENT_REQUESTED')))
            InboxItem(
              key: 'fcd-case:${c['id']}', module: 'FCD', kind: c['subject_employee_id'] == me ? AppLocale.strings.inboxKindExplain : AppLocale.strings.inboxKindJudge,
              title: c['subject_employee_id'] == me ? AppLocale.strings.inboxCaseExplainTitle('${c['case_no']}') : AppLocale.strings.inboxCaseJudgeTitle('${c['case_no']}'),
              detail: AppLocale.strings.inboxDue('${c['due_on']}'), link: '/fcd/cases',
            )
      ]),
  InboxSource.l10n('aip-promotion', (t) => t.inboxSrcAipPromotion, 'AIP', ['QA', 'EXEC'], (api, me, roles) async => [
        for (final m in await api.aip.models())
          for (final n in AipApi.promotionNeeds(m, aipNextStages))
            if (n.approver != null && !n.approved && roles.contains(n.approver))
              InboxItem(
                key: 'aip:${m['id']}:${n.to}', module: 'AIP', kind: AppLocale.strings.inboxKindPromotion,
                title: AppLocale.strings.inboxPromotionTitle('${m['name']}', '${m['version']}', n.to, '${n.approver}'), link: '/aip?tab=models',
              )
      ]),
  InboxSource.l10n('dem', (t) => t.inboxSrcDem, 'DEM', ['PM'], (api, me, roles) async {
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
              key: 'dem-log:${l['id']}', module: 'DEM', kind: AppLocale.strings.inboxKindAmend, title: AppLocale.strings.inboxAmendTitle('${l['logDate']}', '${pending.length}'),
              detail: pending.first['reason'] as String?, link: '/dem/logs?wp=$wpId&log=${l['id']}', at: pending.first['amendedAt'] as String?,
            ));
          }
        }
        for (final doc in docs) {
          for (final r in asList(doc['revisions']).where((x) => x['status'] == 'INTERNAL_REVIEW')) {
            out.add(InboxItem(
              key: 'dem-rev:${r['id']}', module: 'DEM', kind: AppLocale.strings.inboxKindRevision, title: AppLocale.strings.inboxRevisionTitle('${doc['docNo']}', '${r['revCode']}'),
              detail: doc['title'] as String?, link: '/dem',
            ));
          }
        }
      }
    }
    return out;
  }),
  // ---------------------------------------------------------------- 2026-12-04 묶음 W: 새 기능의 대기 건(서버 API 가 있는 것만)
  // CST 입금 ↔ 청구 배분 제안 확정 대기 — GET /cst/inbox/allocation-proposals(cst:allocation:confirm = EXEC · ADMIN ALL, 제안자 본인 제외)
  InboxSource.l10n('cst-allocation', (t) => t.inboxSrcCstAllocation, 'CST', ['EXEC', 'ADMIN'], (api, me, roles) async => [
        for (final r in await api.client.list('/cst/inbox/allocation-proposals'))
          InboxItem(
            key: 'cst-alloc:${r['proposalId']}', module: 'CST', kind: AppLocale.strings.inboxSrcCstAllocation,
            title: '${r['invoiceNo']} ← ${formatKrw(r['amountKrw'])}',
            detail: '${r['clientName'] ?? ''} · ${formatDate(r['valueDate'])}',
            link: '/cst/receivables', at: r['requestedAt'] as String?,
          )
      ]),
  // AIP 라벨 검수 대기 — GET /aip/label-queue(aip:label-queue:read = QA · SYSADMIN ALL), 제출이 다 모인 과제(SUBMITTED · AGREED · ADJUDICATION)
  InboxSource.l10n('aip-label-review', (t) => t.inboxSrcAipLabelReview, 'AIP', ['QA', 'SYSADMIN'], (api, me, roles) async => [
        for (final r in await api.client.list('/aip/label-queue'))
          if (const {'SUBMITTED', 'AGREED', 'ADJUDICATION'}.contains(r['status']))
            InboxItem(
              key: 'aip-label:${r['id']}', module: 'AIP', kind: AppLocale.strings.inboxSrcAipLabelReview,
              title: '${_short(r['id'])} · ${r['status']} · ${r['submitted']}/${r['needed']}',
              link: '/aip/label-review', at: r['createdAt'] as String?,
            )
      ]),
  // AIP 내 라벨 과제 — GET /aip/label-tasks/mine(aip:label-task:read, 서비스가 본인 배정만) → active(아직 제출 안 한 배정)
  InboxSource.l10n('aip-label-mine', (t) => t.inboxSrcAipMyLabelTasks, 'AIP', ['LABELER'], (api, me, roles) async => [
        for (final r in asList((await api.client.obj('/aip/label-tasks/mine'))['active']))
          InboxItem(
            key: 'aip-label-mine:${r['id']}', module: 'AIP', kind: AppLocale.strings.inboxSrcAipMyLabelTasks,
            title: '${_short(r['id'])} · ${r['status']}${r['dualLabel'] == true ? ' · ×2' : ''}',
            link: '/aip/labeling', at: r['assignedAt'] as String?,
          )
      ]),
  // EQP 드론 비행계획 승인 대기 — GET /eqp/flight-plans?status=SUBMITTED(읽기 ALL). 승인은 PM = 투입 프로젝트(PROJECT) · ADMIN = ALL,
  // 조종자 본인은 승인 불가(서버 403 EQP-403-006) → PM 은 내가 볼 수 있는 프로젝트(GET /core/projects)만, 조종자가 나인 건 뺀다
  InboxSource.l10n('eqp-flight-plan', (t) => t.inboxSrcEqpFlightPlan, 'EQP', ['PM', 'ADMIN'], (api, me, roles) async {
    final plans = await api.client.list('/eqp/flight-plans', {'status': 'SUBMITTED'});
    final Set<String>? mine = roles.contains('ADMIN') ? null : {for (final p in await api.core.projects()) p.id};
    return [
      for (final r in plans)
        if (r['pilotId'] != me && (mine == null || mine.contains('${r['projectId']}')))
          InboxItem(
            key: 'eqp-fp:${r['id']}', module: 'EQP', kind: AppLocale.strings.inboxSrcEqpFlightPlan,
            title: '${r['equipmentCode'] ?? ''} ${r['registrationNo'] ?? ''} · ${r['siteName'] ?? ''}',
            detail: formatDateTime(r['plannedFrom']), link: '/drone/plans/${r['id']}', at: r['createdAt'] as String?,
          )
    ];
  }),
  // SAL 점검 도래 자동 등록 리드 — GET /sal/opportunities?autoLead=true&stage=LEAD(sal:opportunity:read), 담당 미배정 · 내 담당만
  InboxSource.l10n('sal-due-lead', (t) => t.inboxSrcSalDueLead, 'SAL', ['SALES'], (api, me, roles) async => [
        for (final o in await api.client.list('/sal/opportunities', {'autoLead': true, 'stage': 'LEAD', 'page': 0, 'size': 200}))
          if (o['ownerId'] == null || o['ownerId'] == me)
            InboxItem(
              key: 'sal-due:${o['id']}', module: 'SAL', kind: AppLocale.strings.inboxSrcSalDueLead,
              title: '${o['oppNo'] ?? ''} ${o['title'] ?? ''}'.trim(),
              detail: formatDate(o['dueDate']), link: '/sal/due-leads', at: o['createdAt'] as String?,
            )
      ]),
  // QAR AI 검토 결정 대기 — GET /qar/inbox/ai-decisions(qar:suggestion:decide = QA, 현재 라운드 QA 담당만 · 미결정 지적 수)
  InboxSource.l10n('qar-ai-decision', (t) => t.inboxSrcQarAiDecision, 'QAR', ['QA'], (api, me, roles) async => [
        for (final r in await api.client.list('/qar/inbox/ai-decisions'))
          InboxItem(
            key: 'qar-ai:${r['roundId']}', module: 'QAR', kind: AppLocale.strings.inboxSrcQarAiDecision,
            title: '${r['reportType']} · R${r['roundNo']} · Rev.${r['revNo']} · ${r['open']}',
            detail: r['dueAt'] == null ? null : formatDateTime(r['dueAt']),
            link: '/qar/rounds/${r['roundId']}/ai-review', at: r['since'] as String?,
          )
      ]),
  // HRQ 장애 정보 인정 기간 만료 임박 — GET /hrq/disability-profiles(hrq:disability:read = ADMIN · AUDITOR, 이름 가림)
  // 인정 끝이 오늘 ~ 오늘 + [disabilityExpiryWarnDays] 일. 서버가 조회마다 VIEW_PII 감사를 남긴다(목록 · 이름 가림).
  InboxSource.l10n('hrq-disability-expiry', (t) => t.inboxSrcHrqDisabilityExpiry, 'HRQ', ['ADMIN'], (api, me, roles) async {
    final now = inboxNow();
    final today = _ymd(now);
    final until = _ymd(DateTime(now.year, now.month, now.day + disabilityExpiryWarnDays));
    return [
      for (final r in await api.client.list('/hrq/disability-profiles'))
        if (r['validTo'] is String && (r['validTo'] as String).compareTo(today) >= 0 && (r['validTo'] as String).compareTo(until) <= 0)
          InboxItem(
            key: 'hrq-dis:${r['employeeId']}', module: 'HRQ', kind: AppLocale.strings.inboxSrcHrqDisabilityExpiry,
            title: '${r['empNo']} ${r['maskedName'] ?? ''}'.trim(),
            detail: '~ ${formatDate(r['validTo'])}', link: '/hrq/disability', at: r['updatedAt'] as String?,
          )
    ];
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
