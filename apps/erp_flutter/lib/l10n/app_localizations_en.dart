// ignore_for_file: deprecated_member_use

// ignore: unused_import
import 'package:intl/intl.dart' as intl;

import 'app_localizations.dart';

// ignore_for_file: type=lint

/// The translations for English (`en`).
class AppLocalizationsEn extends AppLocalizations {
  AppLocalizationsEn([String locale = 'en']) : super(locale);

  @override
  String get appTitle => 'Atom ERP';

  @override
  String pageTitleWithMenu(String menu) {
    return '$menu — Atom ERP';
  }

  @override
  String get authChecking => 'Checking sign-in…';

  @override
  String get loginOidcRequired => 'Keycloak (OIDC) sign-in is required.';

  @override
  String get loginPickDevUser => 'Select a user (dev header authentication).';

  @override
  String get loginButton => 'Sign in';

  @override
  String get logoutButton => 'Sign out';

  @override
  String get portalCustomerOnly =>
      'The customer portal is for CUSTOMER accounts only';

  @override
  String get pageNotFound => 'Page not found';

  @override
  String get devAuthBadge => 'DEV header auth';

  @override
  String get devAuthTooltip =>
      'Development mode: authenticated by X-Actor-Id · X-Roles (· X-Client-Org-Id) headers (local-noauth)';

  @override
  String get userPickerHint => 'Select user';

  @override
  String clientOrgNotFound(String clientName) {
    return 'Client \"$clientName\" was not found (check the dev seed)';
  }

  @override
  String get themeToggle => 'Toggle theme';

  @override
  String get languageMenu => 'Language';

  @override
  String get languageKo => '한국어';

  @override
  String get languageEn => 'English';

  @override
  String get languageVi => 'Tiếng Việt';

  @override
  String get skipToContent => 'Skip to main content';

  @override
  String get commonError => 'Error';

  @override
  String get commonRetry => 'Retry';

  @override
  String get commonDone => 'Done';

  @override
  String get commonSave => 'Save';

  @override
  String get commonCancel => 'Cancel';

  @override
  String get commonOk => 'OK';

  @override
  String get commonClose => 'Close';

  @override
  String formRequired(String label) {
    return 'Enter $label';
  }

  @override
  String formNumber(String label) {
    return '$label must be a number';
  }

  @override
  String get tableEmpty => 'No data';

  @override
  String get tableSearchHint => 'Search (all columns)';

  @override
  String tableCount(int shown, int total) {
    return '$shown / $total rows';
  }

  @override
  String get tableSelectColumn => 'Select';

  @override
  String get tableActionsColumn => 'Actions';

  @override
  String tableColumnSemantics(String label) {
    return '$label column';
  }

  @override
  String get tableSortNone => 'Not sorted';

  @override
  String get tableSortAsc => 'Sorted ascending';

  @override
  String get tableSortDesc => 'Sorted descending';

  @override
  String get tableSortHint => 'Tap: ascending → descending → original order';

  @override
  String csvSaved(String filename, int rows) {
    return 'Saved $filename ($rows rows)';
  }

  @override
  String get fileSaveUnsupported =>
      'File saving is not supported on this device — download it on the web';

  @override
  String downloadSaved(String name, int bytes) {
    return 'Saved $name ($bytes bytes)';
  }

  @override
  String downloadNotSaved(String name, int bytes) {
    return '$name $bytes bytes (saving is not supported on this device — download it on the web)';
  }

  @override
  String get projectPickerLabel => 'Project';

  @override
  String get roleGateThisScreen => 'This screen';

  @override
  String roleGateDenied(String what, String roles) {
    return '$what is available only to the $roles roles';
  }

  @override
  String get chartLine => 'Line chart';

  @override
  String chartXAxis(String first, String last, int count) {
    return 'X axis $first to $last ($count points).';
  }

  @override
  String chartSeriesEmpty(String label) {
    return '$label: no values.';
  }

  @override
  String chartSeries(
    String label,
    int count,
    String first,
    String last,
    String min,
    String max,
  ) {
    return '$label: $count points, first $first, last $last, min $min, max $max.';
  }

  @override
  String get errNetworkTitle => 'Cannot reach the server';

  @override
  String get errNetworkDetail =>
      'Could not connect to the backend. Check that the server is running and the network is up.';

  @override
  String get errStatus400 => 'The request is not valid';

  @override
  String get errStatus401 => 'Sign-in required (session expired)';

  @override
  String get errStatus403 => 'You do not have permission for this action';

  @override
  String get errStatus404 => 'The item was not found';

  @override
  String get errStatus409 =>
      'The state does not match or someone changed it first. Reload and try again';

  @override
  String get errStatus412 => 'Version (ETag) mismatch. Reload and try again';

  @override
  String get errStatus422 => 'This breaks a business rule';

  @override
  String get errStatus428 => 'A version (If-Match) is required';

  @override
  String get errStatus429 => 'Too many requests. Try again shortly';

  @override
  String get errStatus5xx => 'Server error. Try again shortly';

  @override
  String get errServerTextNote => 'Details are the server\'s original message';

  @override
  String get navGroupCommon => 'Common';

  @override
  String get navGroupG1 => 'G1 Field · vision AI';

  @override
  String get navGroupG2 => 'G2 Diagnostic reports · standards';

  @override
  String get navGroupG3 => 'G3 Finance · accounting · audit';

  @override
  String get navGroupG4 => 'G4 Sales · estimates · customers';

  @override
  String get navGroupG5 => 'G5 People · resources';

  @override
  String get navGroupG6 => 'G6 Supervision · demolition';

  @override
  String get navHome => 'Dashboard';

  @override
  String get navInbox => 'My tasks';

  @override
  String get navProjects => 'Projects';

  @override
  String get navAdminSalesGroup => 'Admin › Sales lead group';

  @override
  String get navAdminQaReviewers => 'Admin › QA reviewers';

  @override
  String get navAdminLaborRates => 'Admin › Standard labor rates';

  @override
  String get navFld => 'Field survey (admin)';

  @override
  String get navFldField => 'Field survey log (offline)';

  @override
  String get navFldSetup => 'Survey rounds · zone setup';

  @override
  String get navAip => 'AI jobs · models · proposals';

  @override
  String get navAipCrackReview => 'AI crack review';

  @override
  String get navDefectTrend => 'Defect progression tracking';

  @override
  String get navAipLabeling => 'Crack labeling tasks';

  @override
  String get navAipLabelReview => 'Label review · assignment';

  @override
  String get navDrone => 'Drone inspection · flight plans';

  @override
  String get navFacBuildings => 'Facilities';

  @override
  String get navFacDues => 'Inspections due';

  @override
  String get navReports => 'Reports · QAR review';

  @override
  String get navQarAiReview => 'AI review results (QA)';

  @override
  String get navRptGlossary => 'Report glossary (multilingual)';

  @override
  String get navFcdCases => 'Corporate card review queue';

  @override
  String get navFcdImports => 'Corporate card import · duplicates';

  @override
  String get navFcdRulesets => 'Detection rulesets (4-eyes)';

  @override
  String get navFcdCards => 'Corporate cards';

  @override
  String get navCstPeriods => 'Cost accounting periods · reconciliation';

  @override
  String get navCstLedger => 'Cost ledger · EVM';

  @override
  String get navCstFxRates => 'Multi-currency cost · FX rates';

  @override
  String get navSalPipeline => 'Sales pipeline · tenders';

  @override
  String get navSalEstimates => 'Opportunities · estimates';

  @override
  String get navSalDueLeads => 'Auto leads from due inspections';

  @override
  String get navPortal => 'Customer portal (customers only, /portal)';

  @override
  String get navHrqTimesheets => 'Timesheets';

  @override
  String get navHrqPeople => 'Staff · qualifications';

  @override
  String get navHrqCompliance => 'Registration requirements · forecast';

  @override
  String get navHrqMonthClose => 'HRQ month-end close';

  @override
  String get navHrqStandardWorkplace => 'Standard workplace employment metrics';

  @override
  String get navEqpEquipment => 'Equipment · calibration';

  @override
  String get navEqpReservations => 'Equipment reservation · checkout';

  @override
  String get navDem => 'Demolition · supervision';

  @override
  String get navDemLogs => 'Supervision log · corrections';
}
