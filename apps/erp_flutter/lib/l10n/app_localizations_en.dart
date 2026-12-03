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

  @override
  String get navCstReceivables => 'Receivables · bank reconciliation';

  @override
  String get navCstDunning => 'Dunning notices (4-eyes)';

  @override
  String get cstAgingA => 'A 0–30 days';

  @override
  String get cstAgingB => 'B 31–60 days';

  @override
  String get cstAgingC => 'C 61–90 days';

  @override
  String get cstAgingD => 'D 91–180 days';

  @override
  String get cstAgingE => 'E 181+ days';

  @override
  String cstEok(String amount) {
    return 'KRW $amount × 100M';
  }

  @override
  String get cstAsOf => 'As-of date';

  @override
  String get cstApply => 'Load';

  @override
  String get cstCsvExport => 'Download CSV';

  @override
  String cstConflictReloaded(String detail) {
    return 'Someone else handled this first — the list was reloaded. ($detail)';
  }

  @override
  String get cstRcvTitle => 'Receivables · bank reconciliation (CST)';

  @override
  String get cstRcvWhat => 'Receivables';

  @override
  String cstRcvBanner(String asOf) {
    return 'Figures are as of $asOf. Receipts after the as-of date are not counted. Buckets: A 0–30 · B 31–60 · C 61–90 · D 91–180 · E 181+ days (D · E are dunning targets).';
  }

  @override
  String get cstRcvAgingTitle => 'Receivables aging (days since issue)';

  @override
  String get cstRcvKpiTotal => 'Total open';

  @override
  String get cstRcvKpiOverdue => 'Over 90 days (D·E) — dunning targets';

  @override
  String get cstRcvKpiCount => 'Invoices';

  @override
  String get cstColBucket => 'Bucket';

  @override
  String get cstColCount => 'Count';

  @override
  String get cstColOpenKrw => 'Open (KRW)';

  @override
  String get cstColBar => 'Bar';

  @override
  String cstRcvOpenTitle(String count) {
    return 'Open invoices ($count)';
  }

  @override
  String get cstColClient => 'Client';

  @override
  String get cstColInvoiceNo => 'Invoice no.';

  @override
  String get cstColIssueDate => 'Issue date';

  @override
  String get cstColTotal => 'Total';

  @override
  String get cstColAllocated => 'Received';

  @override
  String get cstColOpen => 'Open';

  @override
  String get cstColAge => 'Age (days)';

  @override
  String get cstRcvCandTitle =>
      'Bank receipt ↔ invoice match candidates (score = amount 50 + name 30 + date 20)';

  @override
  String get cstRcvMinScore => 'Min score';

  @override
  String get cstRcvCandEmpty =>
      'No candidates — no unallocated receipts, or scores are below the threshold.';

  @override
  String get cstColScore => 'Score';

  @override
  String get cstColClientInvoice => 'Client · invoice';

  @override
  String get cstColPayer => 'Receipt (memo)';

  @override
  String get cstColValueDate => 'Value date';

  @override
  String get cstColRemaining => 'Receipt remaining';

  @override
  String cstRcvScoreTip(String amount, String name, String date) {
    return 'amount $amount + name $name + date $date';
  }

  @override
  String get cstRcvPropose => 'Propose';

  @override
  String cstRcvProposed(String score) {
    return 'Proposal registered — score $score. Another person (admin · executive) confirms it.';
  }

  @override
  String cstRcvPendingTitle(String count) {
    return 'Proposals awaiting confirmation ($count) — your own proposals are excluded';
  }

  @override
  String get cstRcvPendingEmpty => 'No proposals to confirm.';

  @override
  String get cstColAllocAmount => 'Allocation amount';

  @override
  String get cstRcvConfirm => 'Confirm';

  @override
  String get cstRcvReject => 'Reject';

  @override
  String get cstRcvRejectReason => 'Rejection reason';

  @override
  String get cstRcvConfirmed => 'Allocation confirmed — open amount reduced';

  @override
  String get cstRcvRejected => 'Rejected';

  @override
  String get cstUpTitle => 'Upload bank statement (CSV · XLSX)';

  @override
  String get cstUpNote =>
      'Enter only an account alias (the raw account number is not accepted). Uploading the same file again stores each line once. Inflow lines become match candidates; outflow lines go to \"Confirm outflow accounts\" below.';

  @override
  String get cstUpAccount => 'Account alias';

  @override
  String get cstUpAccountHint => 'e.g. IBK-ops';

  @override
  String get cstUpPick => 'Choose file';

  @override
  String get cstUpPickUnsupported =>
      'File picking is not supported on this device yet — upload from the web.';

  @override
  String get cstUpAccountRequired => 'Enter the account alias first';

  @override
  String get cstUpTooBig => 'Files over 50 MB cannot be uploaded';

  @override
  String cstUpPreviewTitle(String name, String size, String account) {
    return 'Preview — $name · $size · account $account';
  }

  @override
  String cstUpPreviewCsv(String rows) {
    return 'First $rows lines of the CSV. Nothing has been sent to the server yet; press Confirm to store it.';
  }

  @override
  String get cstUpPreviewXlsx =>
      'XLSX is read by the server — the preview shows only the file name and size. Press Confirm to store it.';

  @override
  String get cstUpPreviewNotUtf8 =>
      'Could not read as UTF-8 (may be EUC-KR). The server detects the encoding.';

  @override
  String get cstUpConfirm => 'Confirm — upload';

  @override
  String get cstUpDiscard => 'Choose again';

  @override
  String cstUpDone(String lines, String registered, String replayed) {
    return 'Stored $lines statement lines · registered $registered receipts ($replayed lines re-uploaded)';
  }

  @override
  String get cstUpRows => 'Lines read';

  @override
  String get cstUpInflow => 'Inflow lines · registered';

  @override
  String get cstUpOutflow => 'Outflow lines';

  @override
  String get cstUpAuto => 'Auto-confirmed (transfers)';

  @override
  String get cstUpNeedsReview => 'Needs human review';

  @override
  String cstUpMeta(
    String kind,
    String encoding,
    String header,
    String replayed,
    String skipped,
  ) {
    return 'Format $kind · encoding $encoding · header row $header · re-uploaded $replayed · skipped $skipped';
  }

  @override
  String cstUpMismatch(String count, String rows) {
    return '$count lines with balance mismatch (line numbers $rows). The statement may be in reverse order or missing lines. It was still stored.';
  }

  @override
  String get cstBlTitle => 'Confirm outflow accounts';

  @override
  String get cstBlNote =>
      'A person confirms the account suggested by the rules. Transfers between own accounts are auto-confirmed and not listed. Changing a confirmed line needs a reason.';

  @override
  String get cstBlFrom => 'From';

  @override
  String get cstBlOnlyOpen => 'Unconfirmed only';

  @override
  String cstBlSummary(String count, String amount) {
    return '$count lines · $amount';
  }

  @override
  String get cstBlEmpty => 'No outflow lines in this period.';

  @override
  String get cstColTxDate => 'Date';

  @override
  String get cstColAccount => 'Account';

  @override
  String get cstColMemo => 'Memo';

  @override
  String get cstColOutflow => 'Outflow (KRW)';

  @override
  String get cstColSuggested => 'Suggested account';

  @override
  String get cstColConfirmedAcct => 'Confirmed account';

  @override
  String get cstBlNoSuggestion => 'No suggestion';

  @override
  String get cstBlUnconfirmed => 'Unconfirmed';

  @override
  String get cstBlPickAcct => 'Account';

  @override
  String cstBlConfirmed(String acct) {
    return 'Confirmed as \'$acct\'';
  }

  @override
  String get cstBlChange => 'Change';

  @override
  String cstBlForceTitle(String memo) {
    return 'Change a confirmed line — $memo';
  }

  @override
  String cstBlForceNote(String acct) {
    return 'This line is already confirmed as \'$acct\'. To change it, enter a reason and confirm again (kept in the audit log).';
  }

  @override
  String get cstBlForceReason => 'Reason';

  @override
  String get cstBlForceSubmit => 'Re-confirm with reason';

  @override
  String get cstDunTitle => 'Dunning notices (CST · 4-eyes)';

  @override
  String get cstDunWhat => 'Dunning notices';

  @override
  String get cstDunBanner =>
      'Levels: L0 reminder at 31+ days · L1 contact notice at 61+ days · L2 formal letter at 91+ days (executive approval). Finance creates drafts; an executive or admin other than the drafter approves. Nothing is sent automatically. After sending, record it as \"Sent\".';

  @override
  String get cstDunL0 => 'L0 reminder (31+ days)';

  @override
  String get cstDunL1 => 'L1 contact notice (61+ days)';

  @override
  String get cstDunL2 => 'L2 formal letter (91+ days, executive approval)';

  @override
  String get cstDunDraft => 'Draft';

  @override
  String get cstDunApproved => 'Approved';

  @override
  String get cstDunSent => 'Sent';

  @override
  String get cstDunCancelled => 'Cancelled (paid)';

  @override
  String get cstDunKpiDraft => 'Drafts (awaiting approval)';

  @override
  String get cstDunKpiApproved => 'Approved (to send)';

  @override
  String cstDunKpiValue(String count, String amount) {
    return '$count · KRW $amount';
  }

  @override
  String get cstDunStatus => 'Status';

  @override
  String get cstDunLevel => 'Level';

  @override
  String get cstDunAll => 'All';

  @override
  String get cstDunRun => 'Create drafts (as of date)';

  @override
  String cstDunRunDone(
    String asOf,
    String created,
    String cancelled,
    String skipped,
  ) {
    return 'As of $asOf: $created drafts created · $cancelled cancelled · $skipped skipped (on hold)';
  }

  @override
  String get cstDunListTitle => 'Notices';

  @override
  String get cstDunEmpty =>
      'No notices. When finance presses \"Create drafts\", a draft is made for each receivable over 31 days at the as-of date.';

  @override
  String get cstDunColAge => 'Age (days)';

  @override
  String get cstDunColOpen => 'Open (KRW)';

  @override
  String get cstDunBody => 'Body';

  @override
  String get cstDunApprove => 'Approve';

  @override
  String get cstDunOwnDraft => 'Own draft';

  @override
  String get cstDunMarkSent => 'Record as sent';

  @override
  String get cstDunHold => 'Hold';

  @override
  String get cstDunApprovedMsg => 'Approved — ready to send';

  @override
  String get cstDunSentMsg => 'Recorded as sent';

  @override
  String cstDunHoldTitle(String client, String invoice) {
    return 'Hold dunning — $client · $invoice';
  }

  @override
  String get cstDunHoldNote =>
      'Enter the reason (dispute, defect negotiation, etc.). While on hold, no new drafts are made for this invoice. Release is also recorded.';

  @override
  String get cstDunHoldReason => 'Hold reason';

  @override
  String get cstDunHoldSubmit => 'Confirm hold';

  @override
  String get cstDunHeldMsg => 'Dunning on hold — no new drafts will be made';

  @override
  String cstDunBodyMeta(String created, String approved, String sent) {
    return 'Created $created · approval $approved · sent $sent';
  }

  @override
  String get cstDunYes => 'yes';

  @override
  String get cstDunNo => 'no';

  @override
  String get rptQarAiReviewButton => 'AI review results';
}
