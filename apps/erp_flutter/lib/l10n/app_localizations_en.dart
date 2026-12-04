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
  String get ptlTitle => 'Customer portal';

  @override
  String ptlTitleWithName(String name) {
    return 'Customer portal · $name';
  }

  @override
  String get ptlNavBuildings => 'My facilities';

  @override
  String get ptlNavReports => 'Delivered reports';

  @override
  String get ptlNavRequests => 'Service requests';

  @override
  String get ptlNavNotifications => 'Notifications';

  @override
  String get ptlSectionBuildings => 'Facilities';

  @override
  String get ptlColBuilding => 'Building';

  @override
  String get ptlColAddress => 'Address';

  @override
  String get ptlColSafetyGrade => 'Safety grade';

  @override
  String get ptlColNextInspection => 'Next inspection';

  @override
  String get ptlColStatus => 'Status';

  @override
  String get ptlSectionSchedule => 'Inspection schedule';

  @override
  String get ptlColInspectionType => 'Inspection type';

  @override
  String get ptlColDueDate => 'Due date';

  @override
  String get ptlReportsWatermark =>
      'Each download stamps the PDF with your client number, the time and a download number (watermark).';

  @override
  String get ptlSectionReports => 'Reports';

  @override
  String get ptlColTitle => 'Title';

  @override
  String get ptlColType => 'Type';

  @override
  String get ptlColInspectionDate => 'Inspection date';

  @override
  String get ptlColDelivered => 'Delivered';

  @override
  String get ptlDownloadPdf => 'Download PDF';

  @override
  String get ptlNewRequest => 'New request';

  @override
  String get ptlFieldKind => 'Request type';

  @override
  String get ptlFieldFacility => 'Facility';

  @override
  String get ptlFacilityNone => '(None)';

  @override
  String get ptlFieldReason => 'Reason (emergency inspection)';

  @override
  String get ptlFieldDescription => 'Details';

  @override
  String get ptlFieldContact => 'Contact person';

  @override
  String get ptlSubmitRequest => 'Submit request';

  @override
  String ptlRequestAccepted(String kind, String status) {
    return '$kind received — $status';
  }

  @override
  String get ptlSectionRequestHistory => 'Request history';

  @override
  String get ptlColReceived => 'Received';

  @override
  String get ptlColTime => 'Time';

  @override
  String get ptlColCategory => 'Category';

  @override
  String get ptlColRead => 'Read';

  @override
  String get ptlUnread => 'Unread';

  @override
  String get ptlMarkRead => 'Mark as read';

  @override
  String get ptlMarkedRead => 'Marked as read';

  @override
  String get lblAdminSalesGroupSalesLead => 'Sales lead (discount limit 10%)';

  @override
  String get lblAdminRateStatusDraft => 'Pending approval';

  @override
  String get lblAdminRateStatusApproved => 'Approved';

  @override
  String get lblAdminRateStatusRejected => 'Rejected';

  @override
  String get lblAdminGradeJunior => 'Junior';

  @override
  String get lblAdminGradeInter => 'Intermediate';

  @override
  String get lblAdminGradeSenior => 'Senior';

  @override
  String get lblAdminGradeMaster => 'Master';

  @override
  String get lblAipJobStatusQueued => 'Queued';

  @override
  String get lblAipJobStatusRunning => 'Running';

  @override
  String get lblAipJobStatusSucceeded => 'Succeeded';

  @override
  String get lblAipJobStatusFailed => 'Failed (retry scheduled)';

  @override
  String get lblAipJobStatusDead => 'Stopped (DEAD)';

  @override
  String get lblAipJobStatusPreempted => 'Preempted';

  @override
  String get lblAipJobStatusCancelled => 'Cancelled';

  @override
  String get lblAipServiceCrackDetect => 'Crack detection';

  @override
  String get lblAipServiceCrackMeasure => 'Crack measurement';

  @override
  String get lblAipServiceReportDraft => 'Report draft';

  @override
  String get lblAipServiceReportReview => 'QAR review';

  @override
  String get lblAipServiceKbSearch => 'Knowledge search';

  @override
  String get lblAipStageTrained => 'Trained';

  @override
  String get lblAipStageEvaluated => 'Evaluated';

  @override
  String get lblAipStageRejected => 'Failed gate';

  @override
  String get lblAipStageShadow => 'Shadow';

  @override
  String get lblAipStageCanary => 'Canary';

  @override
  String get lblAipStageProduction => 'Production';

  @override
  String get lblAipStageRolledBack => 'Rolled back';

  @override
  String get lblAipStageArchived => 'Archived';

  @override
  String get lblAipSuggStatusSuggested => 'Awaiting decision';

  @override
  String get lblAipSuggStatusAccepted => 'Accepted';

  @override
  String get lblAipSuggStatusModified => 'Accepted with changes';

  @override
  String get lblAipSuggStatusRejected => 'Rejected';

  @override
  String get lblAipSuggStatusExpired => 'Expired';

  @override
  String get lblAipRejectReasonsFalsePositive => 'False positive (not a crack)';

  @override
  String get lblAipRejectReasonsWrongType => 'Wrong defect type';

  @override
  String get lblAipRejectReasonsWidthOff => 'Wrong width value';

  @override
  String get lblAipRejectReasonsGeometryOff => 'Wrong position · shape';

  @override
  String get lblCoreProjectStatusPlanned => 'Planned';

  @override
  String get lblCoreProjectStatusInProgress => 'In progress';

  @override
  String get lblCoreProjectStatusFieldDone => 'Field work done';

  @override
  String get lblCoreProjectStatusReporting => 'Reporting';

  @override
  String get lblCoreProjectStatusInReview => 'In review';

  @override
  String get lblCoreProjectStatusDelivered => 'Delivered';

  @override
  String get lblCoreProjectStatusClosed => 'Closed';

  @override
  String get lblCoreProjectStatusCancelled => 'Cancelled';

  @override
  String get lblCoreRoleInProjectResp => 'Responsible';

  @override
  String get lblCoreRoleInProjectPart => 'Participant';

  @override
  String get lblCoreRoleInProjectQa => 'Quality';

  @override
  String get lblCoreRoleInProjectSupport => 'Support';

  @override
  String get lblCorePeriodStatusOpen => 'Open';

  @override
  String get lblCorePeriodStatusClosing => 'Closing';

  @override
  String get lblCorePeriodStatusClosed => 'Closed';

  @override
  String get lblCorePeriodStatusReopened => 'Reopened';

  @override
  String get lblCoreCloseBlockerHrqMonthNotClosed =>
      'HRQ month not closed (timesheet man-days must be confirmed)';

  @override
  String get lblCoreCloseBlockerMandayNotReconciled =>
      'No HRQ↔CST man-day reconciliation result';

  @override
  String get lblCoreCloseBlockerMandayReconciliationMismatch =>
      'HRQ↔CST man-day reconciliation mismatch (MISMATCH)';

  @override
  String get lblCoreCorrectionRoleOriginal => 'Before correction';

  @override
  String get lblCoreCorrectionRoleReversal => 'Reversal';

  @override
  String get lblCoreCorrectionRoleReplacement => 'After correction';

  @override
  String get lblDemPackageTypeDemPlan => 'Demolition plan';

  @override
  String get lblDemPackageTypeDemSafety => 'Demolition safety';

  @override
  String get lblDemPackageTypeDemTemp => 'Temporary works';

  @override
  String get lblDemPackageTypeDemSupervision => 'Demolition supervision';

  @override
  String get lblDemPackageTypeStrDesign => 'Structural design';

  @override
  String get lblDemPackageTypeStrReview => 'Structural review';

  @override
  String get lblDemPackageTypeStrSupervision => 'Structural supervision';

  @override
  String get lblDemPackageTypeVe => 'VE';

  @override
  String get lblDemProjectStatusDraft => 'Draft';

  @override
  String get lblDemProjectStatusPlanning => 'Planning';

  @override
  String get lblDemProjectStatusReviewing => 'Reviewing';

  @override
  String get lblDemProjectStatusPermitPending => 'Permit pending';

  @override
  String get lblDemProjectStatusInProgress => 'Under construction';

  @override
  String get lblDemProjectStatusSuspended => 'Suspended';

  @override
  String get lblDemProjectStatusCompleting => 'Completion report';

  @override
  String get lblDemProjectStatusClosed => 'Closed';

  @override
  String get lblDemPhaseTemporary => 'Temporary works';

  @override
  String get lblDemPhaseAsbestosCheck => 'Asbestos check';

  @override
  String get lblDemPhaseUpperDemolition => 'Upper demolition';

  @override
  String get lblDemPhaseLowerDemolition => 'Lower demolition';

  @override
  String get lblDemPhaseDebrisOut => 'Debris removal';

  @override
  String get lblDemRevisionStatusWip => 'In progress';

  @override
  String get lblDemRevisionStatusInternalReview => 'Internal review';

  @override
  String get lblDemRevisionStatusApproved => 'Approved';

  @override
  String get lblDemRevisionStatusIssued => 'Issued';

  @override
  String get lblDemRevisionStatusSuperseded => 'Superseded';

  @override
  String get lblDemPurposeForReview => 'For review';

  @override
  String get lblDemPurposeForApproval => 'For approval';

  @override
  String get lblDemPurposeForConstruction => 'For construction';

  @override
  String get lblDemCommentStatusOpen => 'Open';

  @override
  String get lblDemCommentStatusResponded => 'Responded';

  @override
  String get lblDemCommentStatusAccepted => 'Accepted';

  @override
  String get lblDemCommentStatusRejected => 'Re-review requested';

  @override
  String get lblDemCommentStatusClosed => 'Closed';

  @override
  String get lblDemAmendableFieldsRemarks => 'Remarks';

  @override
  String get lblDemAmendableFieldsProgressPct => 'Progress (%)';

  @override
  String get lblDemAmendableFieldsWorkersCount => 'Workers';

  @override
  String get lblDemAmendableFieldsPhaseCode => 'Phase';

  @override
  String get lblDemAmendableFieldsWeather => 'Weather';

  @override
  String get lblDemAmendableFieldsEquipment => 'Equipment';

  @override
  String get lblDemAmendableFieldsChecklist => 'Checklist';

  @override
  String get lblDemAmendmentStatusApplied => 'Applied';

  @override
  String get lblDemAmendmentStatusPending => 'Pending approval';

  @override
  String get lblDemAmendmentStatusRejected => 'Rejected';

  @override
  String get lblDemAmendmentStatusApproved => 'Approved · applied';

  @override
  String get lblEqpEquipmentStatusRegistered => 'Registered (not calibrated)';

  @override
  String get lblEqpEquipmentStatusAvailable => 'Available';

  @override
  String get lblEqpEquipmentStatusReserved => 'Reserved';

  @override
  String get lblEqpEquipmentStatusCheckedOut => 'Checked out';

  @override
  String get lblEqpEquipmentStatusCalDue => 'Calibration due';

  @override
  String get lblEqpEquipmentStatusInCalibration => 'In calibration';

  @override
  String get lblEqpEquipmentStatusBroken => 'Broken';

  @override
  String get lblEqpEquipmentStatusInRepair => 'In repair';

  @override
  String get lblEqpEquipmentStatusLost => 'Lost';

  @override
  String get lblEqpEquipmentStatusDisposed => 'Disposed';

  @override
  String get lblEqpCalStatusValid => 'Calibration valid';

  @override
  String get lblEqpCalStatusDueSoon => 'Calibration due soon';

  @override
  String get lblEqpCalStatusExpired => 'Calibration expired';

  @override
  String get lblEqpCalStatusFailed => 'Calibration failed';

  @override
  String get lblEqpCalStatusNone => 'No calibration history';

  @override
  String get lblEqpCalStatusNotRequired => 'Calibration not required';

  @override
  String get lblEqpReservationStatusRequested => 'Pending approval';

  @override
  String get lblEqpReservationStatusConfirmed => 'Confirmed';

  @override
  String get lblEqpReservationStatusRejected => 'Rejected';

  @override
  String get lblEqpReservationStatusInUse => 'In use';

  @override
  String get lblEqpReservationStatusCancelled => 'Cancelled';

  @override
  String get lblEqpReservationStatusExpired => 'Expired';

  @override
  String get lblEqpReservationStatusReturned => 'Returned';

  @override
  String get lblEqpReservationStatusOverdue => 'Return overdue';

  @override
  String get lblFacBuildingStatusDraft => 'Draft (manual)';

  @override
  String get lblFacBuildingStatusVerified => 'Register verified';

  @override
  String get lblFacBuildingStatusClassified => 'Classified';

  @override
  String get lblFacBuildingStatusActive => 'Active';

  @override
  String get lblFacBuildingStatusReclassifyRequired =>
      'Reclassification required';

  @override
  String get lblFacBuildingStatusMerged => 'Merged';

  @override
  String get lblFacBuildingStatusDemolished => 'Demolished';

  @override
  String get lblFacBuildingStatusInactive => 'Inactive';

  @override
  String get lblFacDataSourceRegister => 'Building register';

  @override
  String get lblFacDataSourceManual => 'Manual entry';

  @override
  String get lblFacDataSourceMigration => 'Migration';

  @override
  String get lblFacLookupFailureAddressNotFound => 'Address not found';

  @override
  String get lblFacLookupFailureNotConfigured => 'Public API not configured';

  @override
  String get lblFacLookupFailureApiError => 'Public API error';

  @override
  String get lblFacLookupFailureTimeout => 'Public API timeout';

  @override
  String get lblFacLookupFailureHttp5xx => 'Public API outage';

  @override
  String get lblFacLookupFailureQuotaExceeded => 'Public API quota exceeded';

  @override
  String get lblFacInspectionTypeRegular => 'Regular safety inspection';

  @override
  String get lblFacInspectionTypeDetailed => 'Detailed safety inspection';

  @override
  String get lblFacInspectionTypePrecisionDiag => 'Precision safety diagnosis';

  @override
  String get lblFacInspectionTypeEmergency => 'Emergency safety inspection';

  @override
  String get lblFacInspectionTypeBmaCheck => 'Building management inspection';

  @override
  String get lblFacDueStatusScheduled => 'Scheduled';

  @override
  String get lblFacDueStatusApproaching180 => '180 days before';

  @override
  String get lblFacDueStatusApproaching90 => '90 days before';

  @override
  String get lblFacDueStatusApproaching30 => '30 days before';

  @override
  String get lblFacDueStatusOverdue => 'Overdue';

  @override
  String get lblFacDueStatusContracted => 'Contracted';

  @override
  String get lblFcdGradeHigh => 'High risk';

  @override
  String get lblFcdGradeExplain => 'Explanation needed';

  @override
  String get lblFcdGradeWatch => 'Watch';

  @override
  String get lblFcdGradeNormal => 'Normal';

  @override
  String get lblFcdCaseStatusOpen => 'Open';

  @override
  String get lblFcdCaseStatusExplanationRequested => 'Explanation requested';

  @override
  String get lblFcdCaseStatusOverdue => 'Overdue';

  @override
  String get lblFcdCaseStatusSubmitted => 'Explanation submitted';

  @override
  String get lblFcdCaseStatusSupplementRequested => 'Supplement requested';

  @override
  String get lblFcdCaseStatusEscalated => 'Escalated';

  @override
  String get lblFcdCaseStatusResolvedLegit => 'Ruling: legitimate';

  @override
  String get lblFcdCaseStatusResolvedMisuse => 'Ruling: misuse';

  @override
  String get lblFcdCaseStatusRecovery => 'Recovery';

  @override
  String get lblFcdCaseStatusClosed => 'Closed';

  @override
  String get lblFcdLabelLegit => 'Legitimate use';

  @override
  String get lblFcdLabelFalsePositive => 'False positive';

  @override
  String get lblFcdLabelMinorViolation => 'Minor violation';

  @override
  String get lblFcdLabelMisuse => 'Misuse';

  @override
  String get lblFcdBatchStatusUploaded => 'Uploaded';

  @override
  String get lblFcdBatchStatusParsed => 'Parsed';

  @override
  String get lblFcdBatchStatusNeedsMapping => 'Mapping needed';

  @override
  String get lblFcdBatchStatusValidated => 'Validated (not committed)';

  @override
  String get lblFcdBatchStatusCommitted => 'Committed';

  @override
  String get lblFcdBatchStatusDiscarded => 'Discarded';

  @override
  String get lblFcdBatchStatusRolledBack => 'Rolled back';

  @override
  String get lblFcdBatchStatusPartiallyRolledBack => 'Partially rolled back';

  @override
  String get lblFcdBatchStatusFailed => 'Failed';

  @override
  String get lblFcdCardTypePersonalAssigned => 'Personally assigned';

  @override
  String get lblFcdCardTypeShared => 'Shared (loan)';

  @override
  String get lblFldSurveyTypeRegular => 'Regular inspection';

  @override
  String get lblFldSurveyTypePreciseInspection => 'Detailed inspection';

  @override
  String get lblFldSurveyTypePreciseDiagnosis => 'Precision diagnosis';

  @override
  String get lblFldSurveyTypeAdjacentPre => 'Adjacent pre-survey';

  @override
  String get lblFldSurveyTypeAdjacentPost => 'Adjacent post-survey';

  @override
  String get lblFldSurveyTypeDemolition => 'Demolition';

  @override
  String get lblFldZoneStatusNotStarted => 'Not started';

  @override
  String get lblFldZoneStatusInProgress => 'Surveying';

  @override
  String get lblFldZoneStatusLocked => 'Locked';

  @override
  String get lblFldLockIssueRequiredMissing => 'Required measurement missing';

  @override
  String get lblFldLockIssueOpenConflict => 'Unresolved conflict';

  @override
  String get lblFldLockIssueAiSuggestionPending => 'AI suggestion undecided';

  @override
  String get lblFldLockIssuePhotoRejected => 'Photo verification failed';

  @override
  String get lblFldResolutionKeepServer => 'Keep server value';

  @override
  String get lblFldResolutionKeepClient => 'Use device value';

  @override
  String get lblFldResolutionMerge => 'Enter value manually (merge)';

  @override
  String get lblFldUploadStatePending => 'Waiting to upload';

  @override
  String get lblFldUploadStateUploading => 'Uploading';

  @override
  String get lblFldUploadStateVerified => 'Hash verified';

  @override
  String get lblFldUploadStateRejected => 'Verification failed (re-upload)';

  @override
  String get lblHrqWorkTypeField => 'Field';

  @override
  String get lblHrqWorkTypeOffice => 'Office';

  @override
  String get lblHrqWorkTypeReport => 'Report';

  @override
  String get lblHrqWorkTypeTravel => 'Business travel';

  @override
  String get lblHrqWorkTypeReview => 'Review';

  @override
  String get lblHrqWorkTypeLabeling => 'Labeling';

  @override
  String get lblHrqTsStatusDraft => 'Draft';

  @override
  String get lblHrqTsStatusSubmitted => 'Submitted';

  @override
  String get lblHrqTsStatusApproved => 'Approved';

  @override
  String get lblHrqTsStatusLocked => 'Locked';

  @override
  String get lblHrqTsStatusSuperseded => 'Corrected';

  @override
  String get lblHrqCredStatusPending => 'Pending approval';

  @override
  String get lblHrqCredStatusValid => 'Valid';

  @override
  String get lblHrqCredStatusExpiring => 'Expiring soon';

  @override
  String get lblHrqCredStatusExpired => 'Expired';

  @override
  String get lblHrqCredStatusRejected => 'Rejected';

  @override
  String get lblHrqCredStatusSuperseded => 'Superseded';

  @override
  String get lblHrqCredStatusRevoked => 'Revoked';

  @override
  String get lblHrqGradeJunior => 'Junior';

  @override
  String get lblHrqGradeInter => 'Intermediate';

  @override
  String get lblHrqGradeSenior => 'Senior';

  @override
  String get lblHrqGradeMaster => 'Master';

  @override
  String get lblPtlKindQuote => 'Quote request';

  @override
  String get lblPtlKindEmergency => 'Emergency inspection';

  @override
  String get lblPtlKindReinspection => 'Re-inspection';

  @override
  String get lblPtlKindVerifyRepair => 'Repair verification';

  @override
  String get lblPtlReasonEarthquake => 'Earthquake';

  @override
  String get lblPtlReasonFire => 'Fire';

  @override
  String get lblPtlReasonCrackGrowth => 'Crack growth';

  @override
  String get lblPtlReasonLeak => 'Water leak';

  @override
  String get lblPtlReasonOther => 'Other';

  @override
  String get lblRptReportTypeRtReg => 'Regular safety inspection';

  @override
  String get lblRptReportTypeRtPrc => 'Detailed safety inspection';

  @override
  String get lblRptReportTypeRtPsd => 'Precision safety diagnosis';

  @override
  String get lblRptReportTypeRtEmg => 'Emergency safety inspection';

  @override
  String get lblRptReportTypeRtBld => 'Building inspection';

  @override
  String get lblRptReportTypeRtSei => 'Seismic performance evaluation';

  @override
  String get lblRptReportTypeRtAdjPre => 'Adjacent pre-survey';

  @override
  String get lblRptReportTypeRtAdjPost => 'Adjacent post-survey';

  @override
  String get lblRptReportTypeRtDem => 'Demolition supervision';

  @override
  String get lblRptIndicatorCrackWidthMm => 'Max crack width';

  @override
  String get lblRptIndicatorSpallM2PerMember =>
      'Delamination · spalling area (per member)';

  @override
  String get lblRptIndicatorRebarExposureRatio => 'Rebar exposure ratio';

  @override
  String get lblSalStageLead => 'Lead';

  @override
  String get lblSalStageQualifying => 'Qualifying';

  @override
  String get lblSalStageProposing => 'Proposing';

  @override
  String get lblSalStageNegotiating => 'Negotiating';

  @override
  String get lblSalStageBidding => 'Bid preparation';

  @override
  String get lblSalStageBidApproved => 'Bid approved';

  @override
  String get lblSalStageSubmitted => 'Submitted';

  @override
  String get lblSalStageWon => 'Won';

  @override
  String get lblSalStageLost => 'Lost';

  @override
  String get lblSalStageDropped => 'Dropped';

  @override
  String get lblSalStageContracted => 'Contracted';

  @override
  String get lblSalEstimateStatusDraft => 'Draft';

  @override
  String get lblSalEstimateStatusPendingApproval => 'Discount approval pending';

  @override
  String get lblSalEstimateStatusIssued => 'Issued';

  @override
  String get lblSalEstimateStatusSent => 'Sent';

  @override
  String get lblSalEstimateStatusAccepted => 'Accepted';

  @override
  String get lblSalEstimateStatusRejected => 'Rejected';

  @override
  String get lblSalEstimateStatusSuperseded => 'Superseded';

  @override
  String get lblSalEstimateStatusExpired => 'Expired';

  @override
  String get lblSalLostReasonPrice => 'Price';

  @override
  String get lblSalLostReasonPerformance => 'Track record';

  @override
  String get lblSalLostReasonStaff => 'Staffing';

  @override
  String get lblSalLostReasonSchedule => 'Schedule';

  @override
  String get lblSalLostReasonCompetitor => 'Competitor';

  @override
  String get lblSalLostReasonOther => 'Other';

  @override
  String get lblSalNoticeStatusNew => 'New';

  @override
  String get lblSalNoticeStatusWatching => 'Watching';

  @override
  String get lblSalNoticeStatusIgnored => 'Excluded';

  @override
  String get lblSalNoticeStatusConverted => 'Converted to opportunity';

  @override
  String get lblSalNoticeStatusSuperseded => 'Corrected (previous round)';

  @override
  String get lblSalNoticeStatusCancelled => 'Cancelled';

  @override
  String get lblSalCapabilitySimilarPerformance =>
      'Similar project record (5 years)';

  @override
  String get lblSalCapabilityEngineers => 'Engineers on staff';

  @override
  String get lblSalCapabilityCredit => 'Credit rating';

  @override
  String get lblSalCapabilityBonusDisabledStd =>
      'Bonus — standard workplace for persons with disabilities';

  @override
  String get lblAuthRoleExec => 'Executive';

  @override
  String get lblAuthRoleSales => 'Sales';

  @override
  String get lblAuthRolePm => 'Responsible engineer';

  @override
  String get lblAuthRoleEng => 'Participating engineer';

  @override
  String get lblAuthRoleQa => 'Quality reviewer';

  @override
  String get lblAuthRoleAdmin => 'Management support';

  @override
  String get lblAuthRoleLabeler => 'Labeler';

  @override
  String get lblAuthRoleCustomer => 'Customer';

  @override
  String get lblAuthRoleSysadmin => 'System administrator';

  @override
  String get lblAuthRoleEmployee => 'Employee';

  @override
  String get lblAuthRoleFin => 'Finance';

  @override
  String get lblAuthRoleAuditor => 'Auditor';

  @override
  String get lblRptRevStepsDraft => 'Draft';

  @override
  String get lblRptRevStepsSnapshotFrozen => 'Snapshot frozen';

  @override
  String get lblRptRevStepsComposing => 'Composing';

  @override
  String get lblRptRevStepsInReview => 'QAR review';

  @override
  String get lblRptRevStepsApproved => 'Approved';

  @override
  String get lblRptRevStepsPublished => 'Published';

  @override
  String get lblRptRevStepsDelivered => 'Delivered';

  @override
  String get lblQarReviewStepsSelfCheck => 'Self-check';

  @override
  String get lblQarReviewStepsSubmitted => 'Submitted';

  @override
  String get lblQarReviewStepsAiReviewing => 'AI review';

  @override
  String get lblQarReviewStepsQaReviewing => 'QA review';

  @override
  String get lblQarReviewStepsPendingApproval =>
      'Responsible engineer approval';

  @override
  String get lblQarReviewStepsApproved => 'Approved';

  @override
  String get lblFldDefectTypesCrk => 'Crack (width_mm · length_m)';

  @override
  String get lblFldDefectTypesSpl => 'Delamination (area_m2)';

  @override
  String get lblFldDefectTypesSpa => 'Spalling (area_m2)';

  @override
  String get lblFldDefectTypesRbx => 'Exposed rebar (length_m)';

  @override
  String get lblFldDefectTypesCor => 'Corrosion (area_m2)';

  @override
  String get lblFldDefectTypesEff => 'Efflorescence (area_m2)';

  @override
  String get lblFldDefectTypesLek => 'Water leak (area_m2)';

  @override
  String get lblFldDefectTypesHcb => 'Honeycombing (area_m2)';

  @override
  String get lblFldDefectTypesDef => 'Deflection (deflection_mm)';

  @override
  String get lblFldDefectTypesTlt => 'Tilt (tilt_permil)';

  @override
  String get lblFldDefectTypesDmg => 'Damage (area_m2 or count)';

  @override
  String get lblFldDefectTypesFin => 'Finish material (area_m2)';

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

  @override
  String get trendSuccProgressed => 'Progressed';

  @override
  String get trendSuccUnchanged => 'Unchanged';

  @override
  String get trendSuccRepaired => 'Repaired';

  @override
  String get trendSuccDisappeared => 'Not found';

  @override
  String get trendSuccInaccessible => 'Inaccessible';

  @override
  String get trendSuccRecurred =>
      'Recurred after repair (legacy value · outside the 5 design states)';

  @override
  String get trendCarryRepaired => 'Repaired (no defect left)';

  @override
  String get trendAssessProgressing => 'Progressing';

  @override
  String get trendAssessStable => 'Little change';

  @override
  String get trendAssessRepaired => 'Repaired';

  @override
  String get trendAssessInsufficient => 'Insufficient observations';

  @override
  String get trendLevelStrong => 'Strong';

  @override
  String get trendLevelCandidate => 'Candidate';

  @override
  String get trendLevelWeak => 'Weak';

  @override
  String get trendUnitMmPerYear => 'mm/yr';

  @override
  String get trendEvidenceInsufficient =>
      'No observation is linked to a previous round, so there is not enough evidence to judge progression.';

  @override
  String get trendNotMeasured => 'not measured';

  @override
  String trendEvidenceSentence(
    String from,
    String to,
    int count,
    String widthFrom,
    String widthTo,
    String widthRate,
    String lengthFrom,
    String lengthTo,
    String lengthRate,
    String assessment,
  ) {
    return '$from ~ $to ($count observations) crack width $widthFrom → $widthTo ($widthRate), length $lengthFrom → $lengthTo ($lengthRate) — assessment: $assessment.';
  }

  @override
  String get trendTitle => 'Defect progression tracking';

  @override
  String get trendIntro =>
      'Links the same crack across inspection rounds (lineage) to show crack width · length change and progression rate (mm/yr). Only links confirmed by an engineer are saved (auto matching only proposes candidates). The 5 succession states · matching thresholds are the design (05 FSD) source values; score weights · yearly progression criteria are ⚠️ unconfirmed values.';

  @override
  String get trendBuilding => 'Facility';

  @override
  String trendLinkedCracks(int count) {
    return 'Linked cracks ($count)';
  }

  @override
  String get trendListEmpty =>
      'No defects are linked across rounds — check previous-round candidates in the defect detail and link them';

  @override
  String get trendColLatest => 'Latest defect';

  @override
  String get trendColMember => 'Member';

  @override
  String get trendColPoints => 'Observations';

  @override
  String get trendColFirst => 'First';

  @override
  String get trendColLast => 'Last';

  @override
  String get trendColLatestWidth => 'Latest width (mm)';

  @override
  String get trendColWidthRate => 'Width rate';

  @override
  String get trendColLengthRate => 'Length rate';

  @override
  String get trendColAssessment => 'Assessment';

  @override
  String get trendLinkTitle => 'Link to previous-round defect';

  @override
  String get trendSuccession => 'Succession state';

  @override
  String get trendLinkSubmit => 'Confirm link';

  @override
  String trendLinkNote(
    String code,
    String observedOn,
    String roundNo,
    String width,
    String score,
    String level,
  ) {
    return '$code ($observedOn · round $roundNo · width ${width}mm) → this defect. Score $score ($level). Links are stored as events and never overwritten.';
  }

  @override
  String get trendLinkReplayed => 'Same link already exists';

  @override
  String get trendLinkSaved => 'Link saved';

  @override
  String trendUnlinkTitle(String code) {
    return 'Unlink previous round — $code';
  }

  @override
  String get trendReason5 => 'Reason (5+ characters)';

  @override
  String get trendUnlinkSubmit => 'Unlink';

  @override
  String get trendUnlinkNote =>
      'The old link record stays (an unlink event is added).';

  @override
  String get trendUnlinked => 'Unlinked';

  @override
  String trendCarryClearTitle(String status) {
    return 'Clear check state — $status';
  }

  @override
  String get trendClear => 'Clear';

  @override
  String get trendCarryClearNote =>
      'The old record stays (a clear event is added).';

  @override
  String get trendCarryCleared => 'Check state cleared';

  @override
  String trendDetailTitle(String code) {
    return 'Defect progression — $code';
  }

  @override
  String get trendOpenMatching => 'Round matching';

  @override
  String get trendBackToList => 'Facility list';

  @override
  String trendTimes(int count) {
    return '$count';
  }

  @override
  String get trendPeriod => 'Period';

  @override
  String get trendWidthProgress => 'Crack width progression';

  @override
  String get trendLengthProgress => 'Length progression';

  @override
  String get trendAssessment => 'Progression assessment';

  @override
  String trendEvidenceDraft(String text) {
    return 'Report evidence draft: $text';
  }

  @override
  String get trendChartTitle => 'Progression by round';

  @override
  String get trendChartOne =>
      'Only one observation — link a previous-round defect from the candidates below to draw the chart.';

  @override
  String get trendYWidth => 'Crack width (mm)';

  @override
  String get trendSeriesWidth => 'Crack width';

  @override
  String get trendYLength => 'Length (m)';

  @override
  String get trendSeriesLength => 'Length';

  @override
  String get trendObsTitle => 'Observations by round';

  @override
  String get trendColObserved => 'Observed on';

  @override
  String get trendColRound => 'Round';

  @override
  String get trendColDefect => 'Defect';

  @override
  String get trendColWidthMm => 'Width (mm)';

  @override
  String get trendColLengthM => 'Length (m)';

  @override
  String get trendColSuccession => 'Succession';

  @override
  String get trendColSincePrevRate => 'Width rate vs previous';

  @override
  String get trendView => 'View';

  @override
  String get trendUnlinkAction => 'Unlink…';

  @override
  String get trendCarryTitle => 'Next-round check state (no next defect)';

  @override
  String get trendColPrevDefect => 'Previous defect';

  @override
  String get trendColStatus => 'Status';

  @override
  String get trendColReason => 'Reason';

  @override
  String get trendColSetAt => 'Set at';

  @override
  String get trendClearAction => 'Clear…';

  @override
  String get trendEventsTitle => 'Link history (events — never deleted)';

  @override
  String get trendColKind => 'Type';

  @override
  String get trendColScore => 'Score';

  @override
  String get trendColAt => 'Time';

  @override
  String trendCandTitle(String code, String date) {
    return 'Previous-round link candidates — based on $code ($date)';
  }

  @override
  String trendCandFormula(String strong, String candidate, String note) {
    return 'Score = location (same member · floor) 0.5 + drawing coordinates 0.3 + size 0.2 (⚠️ differs from the 4-term design formula). Strong ≥ $strong, candidate ≥ $candidate — $note';
  }

  @override
  String get trendCandEmpty =>
      'No candidates of the same type in previous rounds';

  @override
  String get trendColLevel => 'Level';

  @override
  String get trendColSuggested => 'Suggested succession';

  @override
  String get trendLinkedMark => 'Linked';

  @override
  String get trendLinkAction => 'Confirm link…';

  @override
  String get fldMatchTitle =>
      'Round matching — previous-round defect succession';

  @override
  String get fldMatchIntro =>
      'This is a 1:1 pairing proposal (Hungarian) between this round\'s defects and the previous round\'s defects. Proposals are not saved — confirm each pair with \"Confirm link\" and a succession state. Every previous defect without a pair needs one of repaired · not found · inaccessible before the last zone of the round can be locked (BR-FLD-005 · TC-FLD-011).';

  @override
  String get fldMatchNoPrevious =>
      'There is no earlier round for this facility — zones can be locked without succession states.';

  @override
  String get fldMatchReadOnly =>
      'Only PM · ENG can link or set states. This view is read-only.';

  @override
  String get fldMatchKpiPrevRound => 'Previous round';

  @override
  String get fldMatchKpiProposals => 'Proposed pairs';

  @override
  String get fldMatchKpiNew => 'New candidates';

  @override
  String get fldMatchKpiUnfound => 'Previous defects not found';

  @override
  String get fldMatchKpiLockPending => 'Left to set before lock';

  @override
  String fldMatchRoundLabel(String roundNo, String date) {
    return 'Round $roundNo · $date';
  }

  @override
  String fldMatchProposalsTitle(int count) {
    return 'Proposed pairs ($count)';
  }

  @override
  String get fldMatchProposalsEmpty => 'No proposed pairs';

  @override
  String get fldMatchColNext => 'This round\'s defect';

  @override
  String get fldMatchColPrev => 'Previous defect';

  @override
  String get fldMatchColWidthChange => 'Width previous → now (mm)';

  @override
  String fldMatchLinkNote(
    String prev,
    String next,
    String score,
    String level,
  ) {
    return '$prev → $next. Score $score ($level). Links are stored as events and never overwritten.';
  }

  @override
  String fldMatchUnfoundTitle(int count) {
    return 'Previous defects not found ($count) — set succession state';
  }

  @override
  String get fldMatchUnfoundEmpty => 'No unmatched previous defects';

  @override
  String get fldMatchPending => 'Not set';

  @override
  String get fldMatchBtnRepaired => 'Repaired';

  @override
  String get fldMatchBtnDisappeared => 'Not found';

  @override
  String get fldMatchBtnInaccessible => 'Inaccessible…';

  @override
  String get fldMatchBtnInaccessibleSubmit => 'Set inaccessible';

  @override
  String get fldMatchBtnEdit => 'Correct…';

  @override
  String get fldMatchTipRepaired => 'Repaired, no defect left (REPAIRED)';

  @override
  String get fldMatchTipDisappeared => 'Not found in this round (DISAPPEARED)';

  @override
  String get fldMatchTipInaccessible =>
      'Could not be reached in this round (INACCESSIBLE, reason 5+ characters)';

  @override
  String fldMatchInaccessibleTitle(String code) {
    return 'Set inaccessible — $code';
  }

  @override
  String get fldMatchInaccessibleNote =>
      'Write why the location could not be reached (e.g. temporary scaffolding · finishes not removed). The reason needs 5+ characters.';

  @override
  String get fldMatchReasonShort => 'The reason needs 5+ characters';

  @override
  String get fldMatchReasonOptional => 'Reason (5+ characters if inaccessible)';

  @override
  String fldMatchCarrySaved(String code, String status) {
    return '$code — set to $status';
  }

  @override
  String get fldMatchCarryReplayed => 'Same state already set';

  @override
  String fldMatchEditTitle(String code) {
    return 'Correct succession state — $code';
  }

  @override
  String get fldMatchEditSubmit => 'Correct';

  @override
  String get fldMatchEditNote =>
      'A correction adds a new event; the old record stays.';

  @override
  String fldMatchClearTitle(String code) {
    return 'Clear succession state — $code';
  }

  @override
  String fldMatchNewTitle(int count) {
    return 'New candidates — no previous defect ($count)';
  }

  @override
  String get fldMatchNewEmpty => 'No new candidates';

  @override
  String fldMatchLinkedTitle(int count) {
    return 'Already linked ($count)';
  }

  @override
  String get fldMatchBack => 'Field survey (admin)';

  @override
  String get fldAdmTitle => 'Field survey (admin)';

  @override
  String fldAdmResolveTitle(String field) {
    return 'Resolve sync conflict — $field';
  }

  @override
  String get fldAdmResolution => 'Resolution';

  @override
  String get fldAdmMerged => 'Merged value (for MERGE)';

  @override
  String fldAdmResolveNote(String server, String local, String strategy) {
    return 'Server value: $server · device value: $local ($strategy)';
  }

  @override
  String get fldAdmResolve => 'Resolve';

  @override
  String fldAdmResolved(String resolution) {
    return 'Resolved — $resolution';
  }

  @override
  String get fldAdmNoRounds =>
      'No rounds — create one in survey round · zone setup';

  @override
  String get fldAdmRounds => 'Rounds';

  @override
  String fldAdmRoundChip(String roundNo, String surveyType, String status) {
    return 'Round $roundNo · $surveyType · $status';
  }

  @override
  String get fldAdmOpenMatching => 'Round matching';

  @override
  String get fldAdmZonesTitle => 'Zone lock status';

  @override
  String get fldAdmColZone => 'Zone';

  @override
  String get fldAdmColAssignee => 'Assignee';

  @override
  String get fldAdmColStatus => 'Status';

  @override
  String get fldAdmColDefects => 'Defects';

  @override
  String get fldAdmColDefect => 'Defect';

  @override
  String get fldAdmLockReady => 'Ready to lock';

  @override
  String fldAdmLockIssues(int count) {
    return '$count issues block the lock';
  }

  @override
  String get fldAdmIssuesTitle => 'Issues blocking the lock';

  @override
  String get fldAdmColKind => 'Type';

  @override
  String get fldAdmColReason => 'Reason';

  @override
  String get fldAdmClose => 'Close';

  @override
  String get fldAdmLockCheck => 'Check lock';

  @override
  String get fldAdmLock => 'Lock';

  @override
  String get fldAdmLocked => 'Zone locked';

  @override
  String get fldAdmIssueCarryPending => 'Succession state not set';

  @override
  String get fldAdmCarryBlockedTitle =>
      'Set succession states before closing the round';

  @override
  String fldAdmCarryBlockedNote(int count) {
    return '$count defects from the previous round have no succession state. Link them or set repaired · not found · inaccessible in round matching, then lock again.';
  }

  @override
  String get fldAdmGoMatching => 'Go to round matching';

  @override
  String fldAdmConflictsTitle(int count) {
    return 'Sync conflicts (open): $count';
  }

  @override
  String get fldAdmNoConflicts => 'No open conflicts';

  @override
  String get fldAdmColField => 'Field';

  @override
  String get fldAdmColStrategy => 'Strategy';

  @override
  String get fldAdmColServer => 'Server (applied first)';

  @override
  String get fldAdmColLocal => 'Device value';

  @override
  String get fldAdmColDeviceActor => 'Device · author';

  @override
  String get fldAdmPhotosTitle => 'Photo verification status';

  @override
  String get fldAdmNoPhotos => 'No photos';

  @override
  String get fldAdmColDeviceHash => 'Device hash';

  @override
  String get fldAdmColServerHash => 'Server hash';

  @override
  String get fldAdmVerify => 'Verify';

  @override
  String fldAdmVerified(String result) {
    return 'Verification: $result';
  }

  @override
  String get fldSetTitle => 'Survey round · zone setup';

  @override
  String get fldSetNewRound => 'New survey round';

  @override
  String get fldSetBuilding => 'Facility';

  @override
  String get fldSetSurveyType => 'Survey type';

  @override
  String get fldSetEvidence => 'Evidence mode (photo hash chain required)';

  @override
  String get fldSetStartedOn => 'Start date';

  @override
  String get fldSetCreateRound => 'Create round';

  @override
  String fldSetRoundCreated(String roundNo, String surveyType) {
    return 'Round $roundNo $surveyType created';
  }

  @override
  String get fldSetNoFloor => '(no floor)';

  @override
  String fldSetAddZoneTitle(String roundNo) {
    return 'Add zone to round $roundNo';
  }

  @override
  String get fldSetZoneName => 'Zone name';

  @override
  String get fldSetZoneNameHint => 'e.g. 1F-A';

  @override
  String get fldSetFloor => 'Floor';

  @override
  String get fldSetAssignee => 'Assigned surveyor';

  @override
  String get fldSetSheet => 'Drawing sheet (the field app pins on this image)';

  @override
  String get fldSetNoSheet => '(no drawing — grid)';

  @override
  String get fldSetAddZone => 'Add zone';

  @override
  String fldSetZoneAdded(String zone, String assignee) {
    return 'Zone $zone added — assignee $assignee';
  }

  @override
  String fldSetUploadTitle(String file) {
    return 'Upload drawing sheet — $file';
  }

  @override
  String get fldSetSheetName => 'Drawing name';

  @override
  String get fldSetKind => 'Type';

  @override
  String get fldSetUpload => 'Upload';

  @override
  String get fldSetUploadNote =>
      'PNG · JPEG up to 20 MB, each side up to 16384 px. Pin coordinates are relative to this image (0~1).';

  @override
  String fldSetSheetUploaded(
    String title,
    String version,
    String width,
    String height,
  ) {
    return 'Drawing $title v$version ($width×$height px) registered';
  }

  @override
  String get fldSetProject => 'Project';

  @override
  String fldSetRoundsTitle(int count) {
    return 'Survey rounds ($count)';
  }

  @override
  String fldSetRoundChip(String roundNo, String surveyType, int count) {
    return 'Round $roundNo · $surveyType · $count zones';
  }

  @override
  String fldSetZonesTitle(String roundNo, String surveyType) {
    return 'Round $roundNo zone setup — $surveyType';
  }

  @override
  String get fldSetNoZones => 'No zones';

  @override
  String get fldSetColSheet => 'Drawing';

  @override
  String get fldSetSheetsTitle => 'Drawing sheets of the round\'s building';

  @override
  String get fldSetUploadSheet => 'Upload drawing';

  @override
  String fldSetSheetsLoadFailed(String error) {
    return 'Could not read the drawing list: $error';
  }

  @override
  String get fldSetNoSheets =>
      'No drawings — upload one to attach it to a zone';

  @override
  String get fldSetColVersion => 'Version';

  @override
  String get fldSetColSize => 'Size px';

  @override
  String get fldSetColMode => 'Mode';

  @override
  String get fldSetModeSingle => 'Single image';

  @override
  String get fldSheetKindPlan => 'Floor plan';

  @override
  String get fldSheetKindElevation => 'Elevation';

  @override
  String get fldSheetKindSection => 'Section';

  @override
  String get fldSheetKindStruct => 'Structural drawing';

  @override
  String get fldSheetKindEtc => 'Other';

  @override
  String get fldSheetCoordsTitle => 'Place pin by coordinates';

  @override
  String get fldSheetU => 'u (horizontal, left 0 ~ right 1)';

  @override
  String get fldSheetV => 'v (vertical, top 0 ~ bottom 1)';

  @override
  String get fldSheetCoordsSubmit => 'Pin here';

  @override
  String get fldSheetCoordsNote =>
      'Normalized coordinates relative to the drawing image. Screen zoom does not change them.';

  @override
  String get fldSheetZoomIn => 'Zoom in';

  @override
  String get fldSheetZoomOut => 'Zoom out';

  @override
  String get fldSheetZoomReset => 'Original size';

  @override
  String get fldSheetPanLeft => 'Move left';

  @override
  String get fldSheetPanUp => 'Move up';

  @override
  String get fldSheetPanDown => 'Move down';

  @override
  String get fldSheetPanRight => 'Move right';

  @override
  String get fldSheetPinCoords => 'Place pin by coordinates (keyboard)';

  @override
  String fldSheetStatus(int percent, String mode) {
    return '$percent%  ·  $mode  ·  zoom with two fingers · wheel · buttons, move by dragging · arrow buttons';
  }

  @override
  String get fldSheetGrid => 'Grid (no drawing image)';

  @override
  String get fldSheetImage => 'Drawing image';

  @override
  String fldSheetPinSemantics(String label, String u, String v) {
    return 'Defect pin $label, position u $u, v $v';
  }

  @override
  String get fldFieldTitle => 'Field survey recording (offline)';

  @override
  String fldFieldPinTitle(String u, String v) {
    return 'Record defect — position ($u, $v)';
  }

  @override
  String get fldFieldType => 'Defect type';

  @override
  String get fldFieldWidth => 'Crack width width_mm (mm)';

  @override
  String get fldFieldWidthHint => 'e.g. 0.3';

  @override
  String get fldFieldLength => 'Length length_m (m)';

  @override
  String get fldFieldLengthHint => 'e.g. 1.2';

  @override
  String get fldFieldArea => 'Area area_m2 (m2)';

  @override
  String get fldFieldMethod => 'Measurement method';

  @override
  String get fldFieldEquipment =>
      'Equipment ID (required for INSTRUMENT · GAUGE)';

  @override
  String get fldFieldMemo => 'Memo';

  @override
  String get fldFieldSaveDevice => 'Save on device';

  @override
  String get fldFieldSaveNote =>
      'Saved even without a connection. Sent to the server when online.';

  @override
  String fldFieldSaved(int count) {
    return 'Saved on device — $count waiting to send';
  }

  @override
  String fldFieldPhotoSaved(String mime, String size, int count) {
    return 'Photo saved on device — $mime $size · $count waiting to upload';
  }

  @override
  String get fldFieldStateMine => 'On server (this device)';

  @override
  String fldFieldStateOther(String device) {
    return 'On server (other device $device)';
  }

  @override
  String fldFieldPendingBadge(int count) {
    return 'Waiting to send $count';
  }

  @override
  String fldFieldPhotoBadge(int count) {
    return 'Photos waiting $count';
  }

  @override
  String get fldFieldSyncing => 'Sending…';

  @override
  String get fldFieldSyncNow => 'Sync now';

  @override
  String get fldFieldClearDone => 'Clear applied items';

  @override
  String fldFieldDeviceLine(String device, String at) {
    return 'Device ID $device · last sync $at';
  }

  @override
  String get fldFieldStep1 =>
      '1. Save a round on the device (while online · includes zone drawing images)';

  @override
  String fldFieldSaveRound(String roundNo, String surveyType) {
    return 'Save round $roundNo $surveyType';
  }

  @override
  String fldFieldRoundSaved(String roundNo, int count) {
    return 'Round $roundNo saved on device · $count drawing images';
  }

  @override
  String get fldFieldNoRounds => 'No rounds';

  @override
  String get fldFieldStep2 =>
      '2. Rounds · zones saved on the device (selectable offline)';

  @override
  String fldFieldRoundChip(String roundNo, String surveyType) {
    return 'Round $roundNo · $surveyType';
  }

  @override
  String get fldFieldNoSavedRounds => 'No saved rounds';

  @override
  String fldFieldPullLine(String seq, String at, int conflicts) {
    return 'Pull: up to server seq $seq · $at · open conflicts $conflicts';
  }

  @override
  String get fldFieldNotPulled => 'not pulled yet';

  @override
  String get fldFieldPullLater => 'pull again shortly for just-arrived changes';

  @override
  String get fldFieldStep3 =>
      '3. Tap the drawing to pin a defect (normalized drawing coordinates u, v)';

  @override
  String get fldFieldNoSheetImage =>
      'This zone\'s drawing image is not on the device — save the round again in step 1 while online (grid for now).';

  @override
  String get fldFieldLegendPending => 'Waiting to send';

  @override
  String get fldFieldLegendOther => 'Other device';

  @override
  String get fldFieldLegendConflict => 'Conflict';

  @override
  String get fldFieldLegendRejected => 'Rejected';

  @override
  String fldFieldStep4(int count) {
    return '4. Defects in this zone ($count) — take · pick photos';
  }

  @override
  String get fldFieldNoDefects => 'No defects — tap the drawing to record';

  @override
  String get fldFieldColUv => 'Position u,v';

  @override
  String get fldFieldColMeasures => 'Measurements';

  @override
  String get fldFieldColPhotos => 'Photos';

  @override
  String get fldFieldCamera => 'Take with camera';

  @override
  String get fldFieldGallery => 'Pick from gallery · files';

  @override
  String fldFieldPhotosTitle(int count) {
    return 'Photo upload ($count) — if interrupted, the next sync resumes from the server offset';
  }

  @override
  String get fldFieldClearVerified => 'Clear verified photos';

  @override
  String get fldFieldColPhoto => 'Photo';

  @override
  String get fldFieldColFormat => 'Format · size';

  @override
  String get fldFieldColProgress => 'Progress';

  @override
  String get fldFieldColMessage => 'Message';

  @override
  String get fldFieldRetry => 'Upload again';

  @override
  String fldFieldQueueTitle(int count) {
    return 'Send queue ($count)';
  }

  @override
  String get fldFieldNoEntries => 'No records';

  @override
  String get fldFieldColEvent => 'Event';

  @override
  String get fldFieldColContent => 'Content';

  @override
  String fldFieldPhotoContent(String photo, String size) {
    return 'Photo $photo $size';
  }

  @override
  String get fldFieldColServerMessage => 'Server message';

  @override
  String get fldFieldDrop => 'Discard';

  @override
  String fldQPhotoPart(int verified, int waiting) {
    return 'photos verified $verified · waiting $waiting';
  }

  @override
  String fldQPhotoRejected(int count) {
    return 'rejected $count';
  }

  @override
  String fldQPulled(int count) {
    return 'pulled $count';
  }

  @override
  String get fldQOffline => 'Offline — kept in the send queue';

  @override
  String fldQSendFailed(String error) {
    return 'Send failed: $error';
  }

  @override
  String fldQSummary(int sent, int accepted, int conflicts, int rejected) {
    return 'sent $sent · applied $accepted · conflicts $conflicts · rejected $rejected';
  }

  @override
  String get fldQNotPhoto =>
      'Not a photo format (JPEG · PNG · WebP · HEIC only)';

  @override
  String fldQPhotoTooBig(String size, String max) {
    return 'Photo size $size bytes — $max bytes or less only';
  }

  @override
  String fldQPhotoDup(String photoId) {
    return 'The same photo is already in the queue ($photoId)';
  }

  @override
  String fldQPhotoOpRejected(String message) {
    return 'Photo link op rejected: $message';
  }

  @override
  String get fldQAlreadySyncing => 'Already sending';

  @override
  String fldQReuploadRequested(String reason) {
    return 'Server requested re-upload ($reason)';
  }

  @override
  String fldQPullFailed(String error) {
    return 'Pull failed: $error';
  }

  @override
  String get fldQOriginalMissing =>
      'The original is not on the device (app storage was cleared) — take the photo again';

  @override
  String fldQPhotoOffline(String offset, String size) {
    return 'Offline — waiting at $offset/$size bytes';
  }

  @override
  String fldQIdbOpenFailed(String error) {
    return 'IndexedDB open failed: $error';
  }

  @override
  String fldQIdbFailed(String mode, String error) {
    return 'IndexedDB $mode failed: $error';
  }

  @override
  String get inboxSrcCstAllocation => 'Confirm receipt allocation';

  @override
  String get inboxSrcAipLabelReview => 'Label review';

  @override
  String get inboxSrcAipMyLabelTasks => 'My labeling tasks';

  @override
  String get inboxSrcEqpFlightPlan => 'Drone flight plan approval';

  @override
  String get inboxSrcSalDueLead => 'Inspection-due auto leads';

  @override
  String get inboxSrcQarAiDecision => 'AI review decisions';

  @override
  String get inboxSrcHrqDisabilityExpiry =>
      'Disability recognition expiring soon';

  @override
  String get fldMatchKpiStale => 'Older unresolved';

  @override
  String fldMatchStaleTitle(int count) {
    return 'Older unresolved ($count) — defects left inaccessible in rounds before the previous one';
  }

  @override
  String get fldMatchStaleIntro =>
      'Defects from rounds older than the previous round whose last succession state is inaccessible, with no later link and no repaired · not found state. Set the state again in this round before the last zone of the round can be locked (BR-FLD-005). If the same crack was found in this round, link it from that defect\'s trend view.';

  @override
  String get fldMatchStaleEmpty => 'No older unresolved defects';

  @override
  String get fldMatchColLastCarryRound => 'Round set inaccessible';

  @override
  String get fldMatchColLastCarryReason => 'Reason then';

  @override
  String get fldAdmIssueStaleOpen => 'Older unresolved';

  @override
  String fldAdmCarryStaleNote(int count) {
    return '$count defects left inaccessible in rounds before the previous one also need their succession state set again in this round.';
  }

  @override
  String fldAdmLockedWithWarnings(int count) {
    return 'Zone locked — $count defects without a succession state passed because of the setting (lock-requires-carry=false) and were written to the audit log';
  }
}
