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
