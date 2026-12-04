import 'package:material_ui/material_ui.dart';

import '../api/http_client.dart';
import '../app/nav.dart';
import 'app_localizations.dart';

export 'app_locale.dart';
export 'app_localizations.dart';

/// 화면 다국어(2026-12-03 묶음 N) — ko 가 원본(app_ko.arb), en · vi 는 번역(x-review NEEDS_REVIEW).
/// 방법 · 남은 화면: docs/I18N.md. 서버 보고서 언어(RPT ko · en · vi · ru)와는 별개다.

/// 앱이 쓰는 delegate. 생성 코드의 [AppLocalizations.localizationsDelegates] 는 flutter_localizations 의
/// GlobalMaterialLocalizations(deprecated · flutter/material 판)를 넣는다. 이 앱은 material_ui 를 쓰므로 material_ui 판을 쓴다.
const List<LocalizationsDelegate<dynamic>> appLocalizationsDelegates = [
  AppLocalizations.delegate,
  ...GlobalMaterialLocalizations.delegates,
];

/// 앱이 고를 수 있는 언어(메뉴 순서). 기기 언어가 이 중에 없으면 ko.
const List<Locale> appSupportedLocales = [Locale('ko'), Locale('en'), Locale('vi')];

const Locale fallbackLocale = Locale('ko');

final AppLocalizations _ko = lookupAppLocalizations(fallbackLocale);

/// Localizations 가 없는 곳(시험에서 MaterialApp 없이 부품만 띄울 때 · context 없는 함수)은 ko 원본을 쓴다.
AppLocalizations get koStrings => _ko;

extension L10nContext on BuildContext {
  /// 현재 언어의 문자열. Localizations 가 없으면 ko.
  AppLocalizations get l10n => Localizations.of<AppLocalizations>(this, AppLocalizations) ?? _ko;
}

// ------------------------------------------------------------------ nav 라벨

/// nav 그룹 이름 — 키는 [NavGroup.id]. 표에 없는 그룹(다른 작업자가 새로 넣은 것)은 nav.dart 의 한국어 라벨 그대로.
String navGroupLabel(AppLocalizations t, NavGroup g) => switch (g.id) {
      'COMMON' => t.navGroupCommon,
      'G1' => t.navGroupG1,
      'G2' => t.navGroupG2,
      'G3' => t.navGroupG3,
      'G4' => t.navGroupG4,
      'G5' => t.navGroupG5,
      'G6' => t.navGroupG6,
      _ => g.label,
    };

/// nav 항목 이름 — 키는 [NavItem.path](경로가 없는 항목은 한국어 라벨). 표에 없는 항목은 nav.dart 의 한국어 라벨 그대로.
/// 새 메뉴를 넣으면 ARB 3개에 키를 더하고 여기에 한 줄을 더한다(docs/I18N.md).
String navItemLabel(AppLocalizations t, NavItem i) => navItemLabelOrNull(t, i) ?? i.label;

/// 번역 표에 있으면 번역, 없으면 null(시험에서 빠진 항목을 찾을 때 쓴다)
String? navItemLabelOrNull(AppLocalizations t, NavItem i) => switch (i.path ?? i.label) {
      '/' => t.navHome,
      '/inbox' => t.navInbox,
      '/projects' => t.navProjects,
      '/admin/sales-group' => t.navAdminSalesGroup,
      '/admin/qa-reviewers' => t.navAdminQaReviewers,
      '/admin/labor-rates' => t.navAdminLaborRates,
      '/fld' => t.navFld,
      '/fld/field' => t.navFldField,
      '/fld/setup' => t.navFldSetup,
      '/aip' => t.navAip,
      '/aip/crack-review' => t.navAipCrackReview,
      '/defect-trend' => t.navDefectTrend,
      '/aip/labeling' => t.navAipLabeling,
      '/aip/label-review' => t.navAipLabelReview,
      '/drone' => t.navDrone,
      '/fac/buildings' => t.navFacBuildings,
      '/fac/dues' => t.navFacDues,
      '/reports' => t.navReports,
      '/qar/ai-review' => t.navQarAiReview,
      '/rpt/glossary' => t.navRptGlossary,
      '/fcd/cases' => t.navFcdCases,
      '/fcd/imports' => t.navFcdImports,
      '/fcd/rulesets' => t.navFcdRulesets,
      '/fcd/cards' => t.navFcdCards,
      '/cst/periods' => t.navCstPeriods,
      '/cst/ledger' => t.navCstLedger,
      '/cst/fx-rates' => t.navCstFxRates,
      '/cst/receivables' => t.navCstReceivables,
      '/cst/dunning' => t.navCstDunning,
      '/cst/fx-account-mappings' => t.navCstFxAccountMappings,
      '/sal/pipeline' => t.navSalPipeline,
      '/sal/estimates' => t.navSalEstimates,
      '/sal/due-leads' => t.navSalDueLeads,
      '고객 포털(고객 전용 /portal)' => t.navPortal,
      '/hrq/timesheets' => t.navHrqTimesheets,
      '/hrq/people' => t.navHrqPeople,
      '/hrq/compliance' => t.navHrqCompliance,
      '/hrq/month-close' => t.navHrqMonthClose,
      '/hrq/standard-workplace' => t.navHrqStandardWorkplace,
      '/eqp/equipment' => t.navEqpEquipment,
      '/eqp/reservations' => t.navEqpReservations,
      '/dem' => t.navDem,
      '/dem/logs' => t.navDemLogs,
      _ => null,
    };

// ------------------------------------------------------------------ 공통 오류 메시지

/// 오류 상자 제목. 서버 연결 실패(status 0)는 번역 문구, 그 밖은 "HTTP 409 CODE"(언어와 무관한 코드 그대로).
String problemTitle(AppLocalizations t, Object e) {
  if (e is! ProblemError) return t.commonError;
  if (e.status == 0) return t.errNetworkTitle;
  return 'HTTP ${e.status} ${e.code ?? ''}'.trimRight();
}

/// 오류 본문. 서버가 보낸 detail 은 그대로(서버 언어 — 번역하지 않는다).
/// 서버 연결 실패(status 0)는 앱이 만든 문구라 ko 는 원문(백엔드 주소 포함), en · vi 는 번역 문구.
String problemDetail(AppLocalizations t, Object e) {
  if (e is! ProblemError) return '$e';
  if (e.status == 0 && t.localeName != 'ko') return t.errNetworkDetail;
  return e.detail;
}

/// HTTP 상태 → 한 줄 설명(현재 언어). 알 수 없는 상태는 null.
String? problemStatusHint(AppLocalizations t, int status) => switch (status) {
      400 => t.errStatus400,
      401 => t.errStatus401,
      403 => t.errStatus403,
      404 => t.errStatus404,
      409 => t.errStatus409,
      412 => t.errStatus412,
      422 => t.errStatus422,
      428 => t.errStatus428,
      429 => t.errStatus429,
      >= 500 && < 600 => t.errStatus5xx,
      _ => null,
    };

/// SnackBar 한 줄: "CODE — detail"(서버 문구) · 연결 실패는 번역 문구
String problemSnack(AppLocalizations t, Object e) {
  if (e is! ProblemError) return '$e';
  if (e.status == 0 && t.localeName != 'ko') return '${t.errNetworkTitle} — ${t.errNetworkDetail}';
  final head = e.code == null ? e.detail : '${e.code} — ${e.detail}';
  return [head, ...problemFieldErrors(e), if (problemTraceId(e) != null) 'traceId ${problemTraceId(e)}'].join('\n');
}

/// 칸별 오류(problem+json errors[]) 앞 5개를 "칸: 사유" 줄로(erp-web describeError 와 같은 규칙, 서버 문구 그대로)
List<String> problemFieldErrors(ProblemError e) => [
      for (final x in e.errors)
        if (x is Map)
          [x['field'] ?? x['pointer'] ?? x['name'], x['message'] ?? x['detail'] ?? x['reason']].whereType<Object>().map((v) => '$v').where((v) => v.isNotEmpty).join(': ')
        else
          '$x',
    ].where((l) => l.isNotEmpty).take(5).toList();

/// 서버 추적 ID(problem+json traceId) — 문의할 때 쓴다
String? problemTraceId(ProblemError e) {
  final v = e.problem['traceId'];
  return v == null || '$v'.isEmpty ? null : '$v';
}
