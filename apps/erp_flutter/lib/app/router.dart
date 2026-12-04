import 'package:material_ui/material_ui.dart';

import '../features/admin/admin_pages.dart';
import '../features/aip/aip_page.dart';
import '../features/crack_review/crack_review_page.dart';
import '../features/cst/cst_pages.dart';
import '../features/cst/cst_fx_pages.dart';
import '../features/cst/cst_receivables_page.dart';
import '../features/cst/cst_dunning_page.dart';
import '../features/cst/cst_fx_account_page.dart';
import '../features/defect_trend/defect_trend_page.dart';
import '../features/dem/dem_log_page.dart';
import '../features/dem/dem_page.dart';
import '../features/drone/drone_pages.dart';
import '../features/eqp/eqp_pages.dart';
import '../features/fac/fac_pages.dart';
import '../features/fcd/fcd_pages.dart';
import '../features/fld/fld_admin_page.dart';
import '../features/fld/fld_field_page.dart';
import '../features/fld/fld_setup_page.dart';
import '../features/fld/round_match_page.dart';
import '../features/home/home_page.dart';
import '../features/hrq/hrq_pages.dart';
import '../features/hrq/timesheet_page.dart';
import '../features/inbox/inbox_page.dart';
import '../features/projects/projects_page.dart';
import '../features/ptl/portal_pages.dart';
import '../features/rpt/rpt_pages.dart';
import '../features/rpt/rpt_i18n_panel.dart';
import '../features/sal/estimates_page.dart';
import '../features/sal/sal_pipeline_page.dart';
import '../features/sal/due_auto_lead_page.dart';
import '../features/qar/ai_review_page.dart';
import '../features/labeling/labeling_page.dart';
import '../features/labeling/label_review_page.dart';
import '../features/hrq/standard_workplace_page.dart';
import '../features/hrq/disability_input_page.dart';
import '../features/hrq/hrq_import_page.dart';
import '../features/hrq/wage_input_page.dart';

class RouteArgs {
  RouteArgs(this.params, this.query);
  final Map<String, String> params;
  final Map<String, String> query;
  String operator [](String k) => params[k] ?? '';
}

class RouteDef {
  const RouteDef(this.pattern, this.builder, {this.portal = false});
  final String pattern;
  final Widget Function(RouteArgs a) builder;
  final bool portal;

  /// '/projects/:id' 형식 매칭 → 경로 변수
  Map<String, String>? match(String path) {
    final ps = pattern.split('/').where((s) => s.isNotEmpty).toList();
    final xs = path.split('/').where((s) => s.isNotEmpty).toList();
    if (ps.length != xs.length) return null;
    final out = <String, String>{};
    for (var i = 0; i < ps.length; i++) {
      if (ps[i].startsWith(':')) {
        out[ps[i].substring(1)] = Uri.decodeComponent(xs[i]);
      } else if (ps[i] != xs[i]) {
        return null;
      }
    }
    return out;
  }
}

/// erp-web App.tsx 의 Route 표와 같은 경로(+ /fld/field)
final List<RouteDef> routes = [
  RouteDef('/', (a) => const HomePage()),
  RouteDef('/auth/callback', (a) => const HomePage()),
  RouteDef('/inbox', (a) => const InboxPage()),
  RouteDef('/projects', (a) => const ProjectsPage()),
  RouteDef('/projects/:id', (a) => ProjectDetailPage(id: a['id'])),
  RouteDef('/sal/estimates', (a) => EstimatesPage(initialOpp: a.query['opp'])),
  RouteDef('/sal/pipeline', (a) => SalPipelinePage(initialTab: a.query['tab'])),
  RouteDef('/hrq/timesheets', (a) => TimesheetPage(initialEmp: a.query['emp'], initialWeek: a.query['week'])),
  RouteDef('/hrq/people', (a) => const HrqPeoplePage()),
  RouteDef('/hrq/compliance', (a) => const HrqCompliancePage()),
  RouteDef('/hrq/month-close', (a) => const HrqMonthClosePage()),
  RouteDef('/fcd/cases', (a) => const FcdCasesPage()),
  RouteDef('/fcd/imports', (a) => const FcdImportsPage()),
  RouteDef('/fcd/rulesets', (a) => const FcdRulesetsPage()),
  RouteDef('/fcd/cards', (a) => const FcdCardsPage()),
  RouteDef('/reports', (a) => const ReportsPage()),
  RouteDef('/reports/:id', (a) => ReportDetailPage(id: a['id'])),
  RouteDef('/reports/:id/revisions/:revId', (a) => RevisionDetailPage(reportId: a['id'], revId: a['revId'])),
  RouteDef('/admin/sales-group', (a) => const SalesGroupPage()),
  RouteDef('/admin/qa-reviewers', (a) => const ReviewerProfilesPage()),
  RouteDef('/admin/labor-rates', (a) => const LaborRatesPage()),
  RouteDef('/fac/buildings', (a) => const BuildingsPage()),
  RouteDef('/fac/buildings/:id', (a) => BuildingDetailPage(id: a['id'])),
  RouteDef('/fac/dues', (a) => const DuesPage()),
  RouteDef('/eqp/equipment', (a) => const EquipmentPage()),
  RouteDef('/eqp/reservations', (a) => const ReservationsPage()),
  RouteDef('/dem', (a) => const DemPage()),
  RouteDef('/dem/logs', (a) => DemLogWritePage(initialWp: a.query['wp'], initialLog: a.query['log'])),
  RouteDef('/fld', (a) => const FldAdminPage()),
  RouteDef('/fld/setup', (a) => const FldSetupPage()),
  RouteDef('/fld/field', (a) => const FldFieldPage()),
  RouteDef('/fld/rounds/:roundId/matching', (a) => RoundMatchPage(roundId: a['roundId'], prevRoundId: a.query['prev'])),
  RouteDef('/cst/periods', (a) => const CstPeriodsPage()),
  RouteDef('/cst/ledger', (a) => const CostLedgerPage()),
  RouteDef('/cst/fx-rates', (a) => const CstFxPage()),
  RouteDef('/cst/receivables', (a) => CstReceivablesPage(initialAsOf: a.query['asOf'])),
  RouteDef('/cst/dunning', (a) => CstDunningPage(initialAsOf: a.query['asOf'])),
  RouteDef('/cst/fx-account-mappings', (a) => const CstFxAccountPage()),
  RouteDef('/rpt/glossary', (a) => const ReportGlossaryPage()),
  RouteDef('/aip', (a) => AipPage(initialTab: a.query['tab'])),
  RouteDef('/aip/crack-review', (a) => CrackReviewPage(initialProject: a.query['project'], initialRound: a.query['round'])),
  RouteDef('/defect-trend', (a) => DefectTrendPage(initialBuilding: a.query['building'])),
  RouteDef('/defect-trend/defects/:id', (a) => DefectTrendDetailPage(id: a['id'])),
  RouteDef('/sal/due-leads', (a) => const DueAutoLeadPage()),
  RouteDef('/qar/ai-review', (a) => const AiReviewInboxPage()),
  RouteDef('/qar/rounds/:roundId/ai-review', (a) => AiReviewPage(roundId: a['roundId'])),
  RouteDef('/aip/labeling', (a) => const LabelingPage()),
  RouteDef('/aip/label-review', (a) => const LabelReviewPage()),
  RouteDef('/hrq/standard-workplace', (a) => const StandardWorkplacePage()),
  RouteDef('/hrq/disability', (a) => const DisabilityInputPage()),
  RouteDef('/hrq/wages', (a) => WageInputPage(initialYm: a.query['ym'])),
  RouteDef('/hrq/imports', (a) => HrqImportPage(initialKind: a.query['kind'])),
  RouteDef('/drone', (a) => DronePlansPage(initialProject: a.query['project'])),
  RouteDef('/drone/plans/:id', (a) => DronePlanDetailPage(id: a['id'])),
  RouteDef('/drone/videos/:id', (a) => DroneVideoPage(id: a['id'])),
  RouteDef('/drone/frames/:attachmentId/review', (a) => DroneFrameReviewPage(attachmentId: a['attachmentId'], initialProject: a.query['project'])),
  RouteDef('/portal', (a) => const PortalHomePage(), portal: true),
  RouteDef('/portal/reports', (a) => const PortalReportsPage(), portal: true),
  RouteDef('/portal/requests', (a) => const PortalRequestsPage(), portal: true),
  RouteDef('/portal/notifications', (a) => const PortalNotificationsPage(), portal: true),
];

class Resolved {
  Resolved(this.path, this.def, this.args);
  final String path;
  final RouteDef? def;
  final RouteArgs args;
}

Resolved resolveRoute(String? name) {
  final uri = Uri.tryParse(name ?? '/') ?? Uri(path: '/');
  final path = uri.path.isEmpty ? '/' : (uri.path.length > 1 ? uri.path.replaceAll(RegExp(r'/+$'), '') : uri.path);
  for (final r in routes) {
    final m = r.match(path);
    if (m != null) return Resolved(path, r, RouteArgs(m, uri.queryParameters));
  }
  return Resolved(path, null, RouteArgs(const {}, uri.queryParameters));
}
