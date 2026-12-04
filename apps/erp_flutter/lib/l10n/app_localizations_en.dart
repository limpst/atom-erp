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
  String get homeCurrentUser => 'Current user';

  @override
  String get homeSyntheticNotice => 'All data is synthetic (fake) data.';

  @override
  String get homeCardProjects => 'Projects · details';

  @override
  String get homeCardProjectsDesc =>
      'Staffing · execution budget · EVM · profitability (CORE · CST)';

  @override
  String get homeCardEstimates => 'Estimates · issue · discount approval';

  @override
  String get homeCardEstimatesDesc =>
      'Fee calculation → estimate version → issue · executive discount approval (SAL)';

  @override
  String get homeCardTimesheets => 'Timesheets';

  @override
  String get homeCardTimesheetsDesc =>
      'Weekly entry · submit → PM approval → correction (revision) (HRQ)';

  @override
  String get homeCardFcdCases => 'Corporate card review queue';

  @override
  String get homeCardFcdCasesDesc =>
      'Case → explanation request · explanation → audit decision (FCD)';

  @override
  String get homeCardReports => 'Reports · QAR';

  @override
  String get homeCardReportsDesc =>
      'Revision → QAR review status → publish (RPT · QAR)';

  @override
  String get homeCardFldField => 'Field survey log (offline)';

  @override
  String get homeCardFldFieldDesc =>
      'Defect pins on drawing · crack width/length → local queue → sync when online (FLD)';

  @override
  String get prjServicePreciseDiag => 'PRECISE_DIAG Precise safety diagnosis';

  @override
  String get prjServicePreciseInsp => 'PRECISE_INSP Precise safety inspection';

  @override
  String get prjServiceSeismicEval =>
      'SEISMIC_EVAL Seismic performance evaluation';

  @override
  String get prjCreateTitle => 'New project (core:project:create)';

  @override
  String get prjName => 'Name';

  @override
  String get prjClient => 'Client';

  @override
  String get prjStartDate => 'Start date';

  @override
  String get prjEndDate => 'End date';

  @override
  String get prjContractAmountWon => 'Contract amount (KRW)';

  @override
  String get prjCreateSubmit => 'Create';

  @override
  String prjCreated(String projectNo) {
    return 'Project created $projectNo';
  }

  @override
  String get prjStatus => 'Status';

  @override
  String get prjAll => 'All';

  @override
  String get prjNew => 'New project';

  @override
  String get prjList => 'Project list';

  @override
  String get prjNo => 'No.';

  @override
  String get prjPeriod => 'Period';

  @override
  String get prjContractAmount => 'Contract amount';

  @override
  String get prjAssign => 'Assign staff';

  @override
  String get prjEmployee => 'Employee';

  @override
  String get prjRole => 'Role';

  @override
  String get prjAssignSubmit => 'Assign';

  @override
  String get prjAssignDone => 'Assigned';

  @override
  String prjDetailTitle(String projectNo) {
    return 'Project $projectNo';
  }

  @override
  String get prjTabMembers => 'Staff';

  @override
  String get prjTabBudget => 'Execution budget';

  @override
  String get prjTabProfit => 'Profitability';

  @override
  String get prjTabLedger => 'Cost ledger';

  @override
  String get prjEmpNo => 'Emp. no.';

  @override
  String get prjProfitTitle => 'Profitability';

  @override
  String get prjMargin => 'Margin';

  @override
  String get prjMarginPct => 'Margin %';

  @override
  String get prjMandays => 'Man-days';

  @override
  String get prjCostElement => 'Cost element';

  @override
  String get prjAmount => 'Amount';

  @override
  String get prjNoAlerts => 'No alerts';

  @override
  String get prjCode => 'Code';

  @override
  String get prjGrade => 'Level';

  @override
  String get prjMessage => 'Message';

  @override
  String get prjLedgerTitle => 'Cost ledger (append-only ledger)';

  @override
  String get prjPostingDate => 'Posting date';

  @override
  String get prjSource => 'Source';

  @override
  String get prjHours => 'Hours';

  @override
  String get prjStdAmount => 'Standard amount';

  @override
  String get prjActualAmount => 'Actual amount';

  @override
  String get prjMasked => '(masked)';

  @override
  String get prjReversal => 'Reversal';

  @override
  String get prjBudgetTitle => 'Execution budget (CST budget revisions)';

  @override
  String get prjBudgetEmpty =>
      'No budget revisions (a draft is created when the contract is signed)';

  @override
  String prjBudgetRevTitle(
    String revNo,
    String status,
    String bac,
    String marginPct,
  ) {
    return 'Rev.$revNo · $status · BAC $bac · expected margin $marginPct%';
  }

  @override
  String prjBudgetApproved(String by, String at) {
    return 'Approved $by $at';
  }

  @override
  String get prjSubmit => 'Submit';

  @override
  String prjSubmitted(String status) {
    return 'Submitted → $status';
  }

  @override
  String get prjSelfApprovalBlocked =>
      'The author or submitter cannot approve (CST-01)';

  @override
  String get prjApprove => 'Approve';

  @override
  String prjApproved(String status) {
    return 'Approved → $status';
  }

  @override
  String get prjWeight => 'Weight';

  @override
  String get prjMilestone => 'Milestone';

  @override
  String get prjBudget => 'Budget';

  @override
  String get admSalesGroupTitle => 'Sales lead group';

  @override
  String get admSgAdd => 'Add to group';

  @override
  String get admEmployee => 'Employee';

  @override
  String get admGroup => 'Group';

  @override
  String get admNote => 'Note';

  @override
  String get admRegistered => 'Registered';

  @override
  String get admSgBanner =>
      'Sales lead group members have a 10% estimate discount limit (regular sales 5%). Anything above needs executive approval.';

  @override
  String get admSgMembers => 'Members';

  @override
  String get admActive => 'Active';

  @override
  String get admInactive => 'Inactive';

  @override
  String get admDeactivate => 'Deactivate';

  @override
  String get admActivate => 'Activate';

  @override
  String get admChanged => 'Changed';

  @override
  String get admEditNote => 'Edit note';

  @override
  String get admSaved => 'Saved';

  @override
  String get admEdit => 'Edit';

  @override
  String get admEdited => 'Updated';

  @override
  String admExpertiseFormatError(String text) {
    return 'Invalid expertise format: \"$text\" — e.g. RT_PSD=3';
  }

  @override
  String get admReviewerAdd => 'Add reviewer';

  @override
  String admReviewerEdit(String name) {
    return 'Edit reviewer — $name';
  }

  @override
  String get admMaxOpen => 'Max open assignments';

  @override
  String get admExpertiseField => 'Expertise (report type=level)';

  @override
  String get admQualificationsField => 'Qualifications (comma-separated)';

  @override
  String get admQaReviewersTitle => 'QA reviewers';

  @override
  String get admReviewerList => 'Reviewers';

  @override
  String get admStep => 'Step';

  @override
  String get admOpenAssignments => 'Open assignments';

  @override
  String get admExpertise => 'Expertise';

  @override
  String get admQualifications => 'Qualifications';

  @override
  String get admRateStdLabor => 'Standard daily labor rate';

  @override
  String get admRateOverheadPct => 'Overhead rate';

  @override
  String get admRateTechfeePct => 'Technical fee rate';

  @override
  String get admRateEquipDaily => 'Equipment usage fee (daily)';

  @override
  String admRateRegisterTitle(String kind) {
    return 'Register draft (ADMIN) — $kind';
  }

  @override
  String get admGrade => 'Grade';

  @override
  String get admValuePct => 'Value (ratio, e.g. 1.1 = 110%)';

  @override
  String get admValueWon => 'Value (KRW)';

  @override
  String get admValidFrom => 'Effective from';

  @override
  String get admValidToOptional => 'End date (leave empty if none)';

  @override
  String get admSourceRef => 'Source';

  @override
  String get admSourceRefInitial => '⚠️ Example — ';

  @override
  String get admRegister => 'Register';

  @override
  String admRateRegistered(String keyCode) {
    return 'Draft registered $keyCode';
  }

  @override
  String get admLaborRatesTitle => 'Standard labor rates';

  @override
  String get admRateKind => 'Rate type';

  @override
  String get admRateRegisterButton => 'Register draft';

  @override
  String get admRateBanner =>
      'Draft (ADMIN) → approval (EXEC, not by the registrant — 4-eyes). Only approved rates are used in cost calculation.';

  @override
  String admRateList(String kind) {
    return '$kind list';
  }

  @override
  String get admValue => 'Value';

  @override
  String get admPeriod => 'Period';

  @override
  String get admStatus => 'Status';

  @override
  String get admInEffect => 'In effect';

  @override
  String get admRegisteredBy => 'Registered by';

  @override
  String get admApprovedBy => 'Approved by';

  @override
  String get admRejectReason => 'Rejection reason';

  @override
  String get admSelfApprovalBlocked => 'The registrant cannot approve (4-eyes)';

  @override
  String get admApprove => 'Approve';

  @override
  String get admApproved => 'Approved';

  @override
  String get admReject => 'Reject';

  @override
  String get admRejected => 'Rejected';

  @override
  String get admReason => 'Reason';

  @override
  String get admEditDraft => 'Edit draft';

  @override
  String get admRetireTitle => 'Retire';

  @override
  String get admValidTo => 'End date';

  @override
  String get admRetire => 'Retire';

  @override
  String get admRetireDone => 'End date set';

  @override
  String get salNote => 'Note';

  @override
  String get salAdd => 'Add';

  @override
  String get salDelete => 'Delete';

  @override
  String get salRegister => 'Register';

  @override
  String get salReject => 'Reject';

  @override
  String get salCalc => 'Calculate';

  @override
  String get salMove => 'Move';

  @override
  String get salComment => 'Comment';

  @override
  String get salTitle => 'Title';

  @override
  String get salNo => 'No.';

  @override
  String get salStatus => 'Status';

  @override
  String get salStage => 'Stage';

  @override
  String get salKind => 'Type';

  @override
  String get salAmount => 'Amount';

  @override
  String get salPeriod => 'Period';

  @override
  String get salRange => 'Range';

  @override
  String get salStartedAt => 'Started';

  @override
  String get salResult => 'Result';

  @override
  String get salResultOk => 'Success';

  @override
  String get salResultFail => 'Failed';

  @override
  String get salResultRunning => 'Running';

  @override
  String get salFetched => 'Fetched';

  @override
  String get salInserted => 'New';

  @override
  String get salError => 'Error';

  @override
  String get salOn => 'On';

  @override
  String get salOff => 'Off';

  @override
  String salMonths(String months) {
    return '$months mo';
  }

  @override
  String salDays(String days) {
    return '$days d';
  }

  @override
  String salCount(String count) {
    return '$count';
  }

  @override
  String get salAsOfDate => 'Base date';

  @override
  String get salColSeverity => 'Severity';

  @override
  String get salColRule => 'Rule';

  @override
  String get salColEmployee => 'Employee';

  @override
  String get salColGrade => 'Grade';

  @override
  String get salColReason => 'Reason';

  @override
  String get salRoleResponsible => 'Lead engineer';

  @override
  String get salRoleParticipant => 'Participating engineer';

  @override
  String get salGradeSpecial => 'Special';

  @override
  String get salGradeAdvanced => 'Advanced';

  @override
  String get salGradeIntermediate => 'Intermediate';

  @override
  String get salGradeBeginner => 'Beginner';

  @override
  String get salHrqGradeMaster => 'Special (MASTER)';

  @override
  String get salHrqGradeSenior => 'Advanced (SENIOR)';

  @override
  String get salHrqGradeInter => 'Intermediate (INTER)';

  @override
  String get salHrqGradeJunior => 'Beginner (JUNIOR)';

  @override
  String get salCtStatusDraft => 'Draft';

  @override
  String get salCtStatusPending => 'Awaiting client signature';

  @override
  String get salCtStatusApproved => 'Signed';

  @override
  String get salCtStatusActive => 'In progress';

  @override
  String get salCtStatusCompleted => 'Completed';

  @override
  String get salCtStatusTerminated => 'Terminated';

  @override
  String get salFeasResigned => 'Resigned (or leaving)';

  @override
  String get salFeasLoad150 => 'Allocation over 150%';

  @override
  String get salFeasLoad100 => 'Allocation over 100%';

  @override
  String get salFeasCapacity => 'Insufficient capacity by grade';

  @override
  String get salFeasGrade => 'HRQ grade lower than proposed grade';

  @override
  String get salFeasInput => 'Input error';

  @override
  String salFeasConc(String code) {
    return 'Concurrent project limit ($code)';
  }

  @override
  String get salSignBlockHard =>
      'Signing blocked — engineer cannot be assigned (HARD violation)';

  @override
  String get salSignBlockCapacity =>
      'Signing blocked — insufficient capacity by grade';

  @override
  String get salSignBlock => 'Signing blocked';

  @override
  String get salPeContractPeriod => 'Contract period';

  @override
  String get salViolNone => 'No violations';

  @override
  String get salViolBlockReasons => 'Blocking reasons';

  @override
  String get salViolSoftWarnings => 'Warnings (SOFT — do not block signing)';

  @override
  String get salViolHint =>
      'Fix the proposed engineers or period, or adjust the HRQ allocation plan, then sign again. No contract or project was created.';

  @override
  String get salPeNoCandidates =>
      'No candidates (employed HRQ engineers with a grade)';

  @override
  String get salPeAddTitle => 'Add proposed engineer';

  @override
  String get salPeEngineer => 'Engineer';

  @override
  String get salPeRole => 'Role';

  @override
  String get salPeProposedGrade => 'Proposed grade';

  @override
  String get salPeGradeSameAsHrq => '(same as HRQ grade)';

  @override
  String get salPeRatioPct => 'Allocation (%)';

  @override
  String get salPeRatioHint => 'Over 0, up to 150';

  @override
  String get salPeFromDate => 'Start (blank = contract period)';

  @override
  String get salPeToDate => 'End';

  @override
  String get salPeAddNote =>
      'At signing, HRQ checks resignation · concurrent project limit · allocation (100% warning · 150% block).';

  @override
  String salPeSaved(String count) {
    return '$count proposed engineers saved';
  }

  @override
  String salPeRemoved(String name) {
    return '$name removed';
  }

  @override
  String get salPeCheckTitle => 'Conflict preview — contract period';

  @override
  String get salPeCheckFrom => 'Start';

  @override
  String get salPeCheckTo => 'End';

  @override
  String get salPeCheckSubmit => 'Check';

  @override
  String get salPeCheckNote =>
      'Nothing is saved. Previews the HRQ decision from the estimate labor (man-days by grade) and proposed engineers.';

  @override
  String salPeWouldBlock(String code) {
    return 'Signing now would be blocked ($code)';
  }

  @override
  String get salPeSignable => 'Can be signed';

  @override
  String get salPeSectionTitle => 'Proposed engineers (BR-SAL-011)';

  @override
  String get salPeLocked => 'Locked (contracted · lost · dropped)';

  @override
  String get salPeCheckButton => 'Conflict preview';

  @override
  String get salPeAddButton => 'Add engineer';

  @override
  String get salPeEmpty =>
      'No proposed engineers — only capacity by grade is checked at signing';

  @override
  String get salPeRatio => 'Allocation';

  @override
  String salPePreviewBlocked(String code, String from, String to) {
    return 'Signing now would be blocked — $code ($from ~ $to)';
  }

  @override
  String salPePreviewOk(String warnings, String from, String to) {
    return 'Can be signed — 0 HARD, $warnings warnings ($from ~ $to)';
  }

  @override
  String salCtCreateTitle(String estimateNo, String versionNo) {
    return 'Register contract — estimate $estimateNo v$versionNo';
  }

  @override
  String get salCtTitle => 'Contract name';

  @override
  String get salCtMethod => 'Contract method';

  @override
  String get salCtMethodPrivate => 'Private-sector contract';

  @override
  String get salCtMethodCompetitive => 'Competitive bidding';

  @override
  String get salCtMethodNegotiated => 'Negotiated contract';

  @override
  String get salCtMethodOverseas => 'Overseas';

  @override
  String get salCtNegotiatedReason => 'Negotiated contract reason code';

  @override
  String get salCtAmountWon => 'Contract amount (KRW)';

  @override
  String get salCtSignDate => 'Contract date';

  @override
  String get salCtStartDate => 'Start date';

  @override
  String get salCtEndDate => 'End date';

  @override
  String salCtCreated(String contractNo) {
    return 'Contract $contractNo registered';
  }

  @override
  String salCtSigned(String projectNo) {
    return 'Signature recorded — project $projectNo';
  }

  @override
  String salCtSignedWarn(String projectNo, String count) {
    return 'Signature recorded — project $projectNo · $count HRQ warnings';
  }

  @override
  String get salCtSection => 'Contracts';

  @override
  String get salCtCreateButton => 'Register contract';

  @override
  String get salCtEmpty => 'No contracts';

  @override
  String get salCtEmptyNotWon => 'Register the contract after winning (WON)';

  @override
  String get salCtApproved => 'Internally approved — awaiting client signature';

  @override
  String get salCtApproveButton => 'Internal approval';

  @override
  String get salCtSignButton => 'Record signature';

  @override
  String get salCtNo => 'Contract no.';

  @override
  String get salCtAmountKrw => 'Amount (KRW)';

  @override
  String get salCtProject => 'Project';

  @override
  String get salLostReason => 'Loss reason';

  @override
  String salBoardAutoOnly(String count) {
    return 'Due-inspection auto leads only ($count)';
  }

  @override
  String salBoardCardAmount(String amount, String probability) {
    return 'KRW $amount · $probability%';
  }

  @override
  String get salBoardCriteriaChanged => 'Criteria changed';

  @override
  String get salNoticeSearch => 'Server search (title · agency)';

  @override
  String salCollectDone(
    String from,
    String to,
    String fetched,
    String inserted,
  ) {
    return 'Collected $from~$to: $fetched · new $inserted';
  }

  @override
  String salCollectFailed(String error) {
    return 'Collection failed: $error';
  }

  @override
  String get salCollectNow => 'Collect now';

  @override
  String get salNoticesTitle => 'Collected notices';

  @override
  String get salNoticeNo => 'Notice no.';

  @override
  String get salNoticeOrgs => 'Issuer · demand agency';

  @override
  String get salEstPrice => 'Estimated price';

  @override
  String get salNoticeCloseAt => 'Deadline';

  @override
  String get salNoticeFit => 'Fit';

  @override
  String salOppCreatedLead(String oppNo) {
    return 'Opportunity $oppNo created (lead)';
  }

  @override
  String get salOppCreateButton => 'Create opportunity';

  @override
  String get salCollectLogTitle => 'Collection history (KONEPS)';

  @override
  String get salOpp => 'Opportunity';

  @override
  String get salSimTitle => 'Qualification review simulation';

  @override
  String get salSimNoticeDate => 'Notice date';

  @override
  String get salSimEstPrice => 'Estimated price (KRW, blank = notice value)';

  @override
  String get salSimBidRates => 'Bid rates (%, comma-separated)';

  @override
  String get salSimEngQualified => 'Engineers on staff';

  @override
  String get salSimEngRequired => 'Engineers required';

  @override
  String get salSimCreditGrade => 'Credit rating';

  @override
  String get salSimDisabledWorkplace => 'Standard workplace for the disabled';

  @override
  String salSimDone(String rate) {
    return 'Calculated — recommended bid rate $rate';
  }

  @override
  String get salSimCriteria => 'Criteria';

  @override
  String get salSimPassScore => 'Pass score';

  @override
  String get salSimLowerLimit => 'Lower limit rate';

  @override
  String get salSimCapabilityTotal => 'Capability total';

  @override
  String get salSimRecommendedRate => 'Recommended bid rate';

  @override
  String get salSimCapabilityItems => 'Capability items';

  @override
  String get salSimItem => 'Item';

  @override
  String get salSimInput => 'Input';

  @override
  String get salSimRatio => 'Ratio';

  @override
  String get salSimScoreMax => 'Score / max';

  @override
  String get salSimScenarios => 'Bid rate scenarios';

  @override
  String get salSimBidRate => 'Bid rate';

  @override
  String get salSimPriceScore => 'Price score';

  @override
  String get salSimTotal => 'Total';

  @override
  String get salSimVerdict => 'Decision';

  @override
  String get salSimBelowLower => 'Below lower limit';

  @override
  String get salSimPass => 'Pass';

  @override
  String get salSimFail => 'Fail';

  @override
  String get salSimPerfRecords =>
      'Performance certificates (performance_record)';

  @override
  String get salSimCert => 'Certificate';

  @override
  String get salSimJointShare => 'Share';

  @override
  String get salSimCredited => 'Credited amount';

  @override
  String get salPipelineTitle => 'Sales pipeline · notices';

  @override
  String get salTabBoard => 'Pipeline board';

  @override
  String get salTabNotices => 'Notice collection';

  @override
  String get salFeeGrossArea => 'Gross floor area (m2)';

  @override
  String get salFeeStructure => 'Structure';

  @override
  String get salFeeFloors => 'Floors above ground';

  @override
  String get salFeeBasementFloors => 'Basement floors';

  @override
  String get salFeeCompletionYear => 'Completion year';

  @override
  String get salFeeInUse => 'In use';

  @override
  String get salFeeTravelQty => 'Site trips';

  @override
  String get salFeeDiscountPct => 'Discount rate (%)';

  @override
  String get salFeeOverheadRate => 'Overhead rate';

  @override
  String get salFeeTechFeeRate => 'Technical fee rate';

  @override
  String get salFeeWork => 'Work';

  @override
  String get salFeeManDays => 'Man-days';

  @override
  String get salFeeUnitPrice => 'Unit price';

  @override
  String get salFeeQuantity => 'Quantity';

  @override
  String get salOppCreateTitle => 'Register opportunity';

  @override
  String get salClient => 'Client';

  @override
  String get salUndecided => '(undecided)';

  @override
  String get salExpectedAmount => 'Expected amount';

  @override
  String salOppCreated(String oppNo) {
    return 'Opportunity $oppNo registered';
  }

  @override
  String get salEstCreateVersion => 'Create estimate version';

  @override
  String get salFeePreview => 'Fee calculation preview';

  @override
  String get salEstCreate => 'Create estimate';

  @override
  String salEstCreated(String estimateNo, String versionNo, String status) {
    return 'Estimate $estimateNo v$versionNo — $status';
  }

  @override
  String salFeeResult(String amount, String ruleVersion) {
    return 'Service fee KRW $amount ($ruleVersion)';
  }

  @override
  String get salEstPageTitle => 'Opportunities · estimates';

  @override
  String get salOppSection => 'Opportunities (SAL opportunities)';

  @override
  String get salSource => 'Source';

  @override
  String get salProbability => 'Probability';

  @override
  String get salDue => 'Due';

  @override
  String salFeeSectionTitle(String ruleVersion, String legalBasis) {
    return 'Fee calculation — $ruleVersion ($legalBasis)';
  }

  @override
  String get salFeeDirectLabor => 'Direct labor';

  @override
  String get salFeeDirectExpense => 'Direct expenses';

  @override
  String get salFeeOverhead => 'Overhead';

  @override
  String get salFeeTechFee => 'Technical fee';

  @override
  String get salFeeSubtotal => 'Service fee (before discount)';

  @override
  String get salEstVersions => 'Estimate versions';

  @override
  String get salVersion => 'Version';

  @override
  String get salDiscountRate => 'Discount rate';

  @override
  String get salOfferAmount => 'Offer amount';

  @override
  String salEstTitle(String estimateNo, String versionNo) {
    return 'Estimate $estimateNo v$versionNo';
  }

  @override
  String get salFee => 'Service fee';

  @override
  String get salAuthorDiscountLimit => 'Author discount limit';

  @override
  String get salValidUntil => 'Valid until';

  @override
  String get salEstIssue => 'Issue';

  @override
  String salEstIssued(String status) {
    return 'Issued → $status';
  }

  @override
  String get salEstApproveDiscount => 'Approve discount';

  @override
  String salEstDiscountApproved(String status) {
    return 'Discount approved → $status';
  }

  @override
  String get salEstRejectDiscount => 'Reject discount';

  @override
  String salEstRejected(String status) {
    return 'Rejected → $status';
  }

  @override
  String get salEstSend => 'Send to client';

  @override
  String get salEstAccept => 'Record acceptance';

  @override
  String get salEstDecline => 'Record decline';

  @override
  String get salDueDecCreate => 'Register';

  @override
  String get salDueDecEnrich => 'Evidence added';

  @override
  String get salDueDecSkipType => 'Not a target type';

  @override
  String get salDueDecSkipDuplicate => 'Already registered';

  @override
  String get salDueDecSkipContracted => 'Contract in progress';

  @override
  String get salDueDecSkipOpen => 'Open opportunity exists';

  @override
  String get salDueRelRepeat => 'Repeat (our past work)';

  @override
  String get salDueRelNew => 'New';

  @override
  String get salDueAutoLead => 'Due-inspection auto lead';

  @override
  String get salDueEvidenceLoaded => 'Evidence loaded';

  @override
  String get salDueEvidenceTitle => 'Due-inspection auto lead evidence';

  @override
  String get salDueInspectionType => 'Inspection type';

  @override
  String get salDueDate => 'Due date';

  @override
  String get salDueDaysLeftAtReg => 'Days left at registration';

  @override
  String get salDueLastInspectedOn => 'Last inspection date';

  @override
  String get salDueLastInspectionType => 'Last inspection type';

  @override
  String get salDueBaseDate => 'Cycle base date';

  @override
  String get salDueBasisFrom => 'Base date source';

  @override
  String get salDueBasisApproval => 'Use approval date (first inspection)';

  @override
  String get salDueSafetyGrade => 'Safety grade';

  @override
  String salDueGradeOn(String grade, String date) {
    return '$grade ($date)';
  }

  @override
  String get salDueGradeUndecided => 'Undecided';

  @override
  String get salDueCycle => 'Cycle';

  @override
  String get salDueLegalRef => 'Legal basis';

  @override
  String get salDueAtomPerformed => 'Our past work';

  @override
  String salDueAtomPerformedValue(String count, String date) {
    return '$count (last $date)';
  }

  @override
  String get salDuePastContracts => 'Past contracts';

  @override
  String get salDueLookahead => 'Lookahead period';

  @override
  String get salDueOrigin => 'Registration method';

  @override
  String get salDueOriginEnriched => 'Evidence added to existing D-180 lead';

  @override
  String get salDueOriginAuto => 'Auto registration';

  @override
  String get salDueIdempotencyKey => 'Idempotency key';

  @override
  String get salDueSettingsTitle => 'Due-inspection auto lead settings';

  @override
  String get salDueEnable => 'Enable auto registration';

  @override
  String get salDueLookaheadMonths => 'Lookahead (months)';

  @override
  String salDueTarget(String type) {
    return 'Target: $type';
  }

  @override
  String get salDueSettingsNote =>
      'Runs daily at 02:30 (KST). Registers facilities whose due date falls within the period from today as leads.';

  @override
  String salDueSettingsSaved(String state, String months) {
    return 'Settings saved — $state · $months mo';
  }

  @override
  String get salDueSettings => 'Settings';

  @override
  String get salDueSettingsEdit => 'Edit settings';

  @override
  String get salDueTargetInspections => 'Target inspections';

  @override
  String salDuePreviewDone(String candidates, String created) {
    return 'Preview — $candidates candidates · $created to register';
  }

  @override
  String get salDuePreview => 'Preview';

  @override
  String salDueRunDone(
    String created,
    String enriched,
    String open,
    String contracted,
    String duplicate,
  ) {
    return 'Run — registered $created · enriched $enriched · open $open · contracted $contracted · duplicate $duplicate';
  }

  @override
  String get salDueRunNow => 'Run now';

  @override
  String get salDueRunResult => 'Run result';

  @override
  String salDueItemsTitle(String kind, String from, String to, String months) {
    return '$kind — $from ~ $to ($months mo)';
  }

  @override
  String get salDueDisabledBanner =>
      'Auto registration is off. Only preview is available.';

  @override
  String get salDueCandidates => 'Candidates';

  @override
  String get salDueOpenOpps => 'Open opportunities';

  @override
  String get salDueAlready => 'Already registered';

  @override
  String get salDueFacility => 'Facility';

  @override
  String get salDueInspection => 'Inspection';

  @override
  String get salDueDaysLeft => 'Days left';

  @override
  String get salDueOpp => 'Opportunity';

  @override
  String get salDueReasonEvidence => 'Reason · evidence';

  @override
  String salDueLeadsTitle(String count) {
    return 'Auto-registered opportunities ($count)';
  }

  @override
  String get salDueAllStages => 'All stages';

  @override
  String get salDueLeadsEmpty => 'No auto-registered opportunities';

  @override
  String get salDueClientOrg => 'Client';

  @override
  String get salDueUnlinked => 'Not linked';

  @override
  String get salDueEvidence => 'Evidence';

  @override
  String get salDueRuns => 'Run history';

  @override
  String get salDueRunsEmpty => 'No run history';

  @override
  String get salDueTrigger => 'Trigger';

  @override
  String get salDueTriggerSchedule => 'Scheduled';

  @override
  String get salDueTriggerManual => 'Manual';

  @override
  String get salDueColEnriched => 'Enriched';

  @override
  String get salDueColOpen => 'Open';

  @override
  String get salDueColContracted => 'Contracted';

  @override
  String get salDueColDuplicate => 'Duplicate';

  @override
  String get salDueAutoSalesTitle => 'Due-inspection auto sales';

  @override
  String get facClass1 => 'Class 1';

  @override
  String get facClass2 => 'Class 2';

  @override
  String get facClass3 => 'Class 3';

  @override
  String get facClassNone => 'Not applicable';

  @override
  String get facRegister => 'Register facility';

  @override
  String get facRegisterLookupOption =>
      'Address lookup (auto-fill from building register)';

  @override
  String get facRegisterManualOption => 'Manual entry';

  @override
  String get facLookupTitle => 'Address lookup';

  @override
  String get facAddress => 'Address';

  @override
  String get facRoadAddress => 'Road address';

  @override
  String get facLookupSubmit => 'Look up';

  @override
  String get facLookupDone => 'Lookup complete';

  @override
  String facNoTitleSection(String reason) {
    return 'No register title section — $reason · continue with manual entry';
  }

  @override
  String get facPickTitleSection => 'Select title section';

  @override
  String get facDong => 'Building wing';

  @override
  String get facRegisterSubmit => 'Register';

  @override
  String facRegisteredLookup(String name, String dong) {
    return 'Registered $name $dong';
  }

  @override
  String get facRegisterManualTitle => 'Register facility (manual entry)';

  @override
  String get facBuildingName => 'Building name';

  @override
  String get facMainPurpose => 'Main use';

  @override
  String get facStructure => 'Structure';

  @override
  String get facGrossFloorAreaM2 => 'Gross floor area (m2)';

  @override
  String get facFloorsAbove => 'Floors above ground';

  @override
  String get facFloorsBelow => 'Floors below ground';

  @override
  String get facApprovalDate => 'Use approval date';

  @override
  String facRegisteredManual(String name, String status) {
    return 'Registered $name ($status)';
  }

  @override
  String get facBuildingsTitle => 'Facilities';

  @override
  String get facServerSearch => 'Server search (name · address)';

  @override
  String get facSearch => 'Search';

  @override
  String get facBuildingList => 'Facility list';

  @override
  String get facColName => 'Name';

  @override
  String get facGrossFloorArea => 'Floor area';

  @override
  String get facFloor => 'Floor';

  @override
  String get facStatus => 'Status';

  @override
  String get facSource => 'Source';

  @override
  String get facClassifyTitle => 'Confirm legal class (Facility Safety Act)';

  @override
  String get facClassKind => 'Class';

  @override
  String get facClassifyNote => 'Basis note';

  @override
  String get facClassifyHint => 'Confirming calculates inspection due dates';

  @override
  String get facClassifySubmit => 'Confirm';

  @override
  String facClassified(String status) {
    return 'Class confirmed → $status';
  }

  @override
  String get facMergeTitle =>
      'Merge duplicate facility — merge this facility into the target';

  @override
  String get facMergeTarget => 'Target (facility to keep)';

  @override
  String get facReason => 'Reason';

  @override
  String get facMergeSubmit => 'Merge';

  @override
  String facMerged(String nodes, String drawings, String grades, String dues) {
    return 'Merged — nodes $nodes · drawings $drawings · grades $grades · dues cancelled $dues';
  }

  @override
  String get facClassifyButton => 'Confirm legal class';

  @override
  String get facMergeButton => 'Merge duplicate…';

  @override
  String get facBasicInfo => 'Basic info';

  @override
  String get facFloors => 'Floors';

  @override
  String get facUseRestriction => 'Use restricted';

  @override
  String get facYes => 'Yes';

  @override
  String get facNo => 'No';

  @override
  String get facTabTree => 'Location tree';

  @override
  String get facColNode => 'Location node';

  @override
  String get facColKind => 'Type';

  @override
  String get facColLtreePath => 'ltree path';

  @override
  String get facTabGrades => 'Grade history';

  @override
  String get facColGrade => 'Grade';

  @override
  String get facColInspectionType => 'Inspection type';

  @override
  String get facColPerformedOn => 'Performed on';

  @override
  String get facColPerformer => 'Performed by';

  @override
  String get facColCorrection => 'Correction';

  @override
  String facCorrectionOf(String id) {
    return 'Corrects $id';
  }

  @override
  String get facDuesTitle => 'Inspection dues';

  @override
  String get facColBaseDate => 'Base date';

  @override
  String get facColDueDate => 'Due date';

  @override
  String get facColRule => 'Rule';

  @override
  String facWithinDays(String days) {
    return 'Within $days days';
  }

  @override
  String get facDueList => 'Statutory inspection dues';

  @override
  String get facColBuilding => 'Building';

  @override
  String eqpLabelIssued(String code) {
    return 'QR label issued $code';
  }

  @override
  String eqpLabelDialogTitle(String code) {
    return 'QR label — $code';
  }

  @override
  String get eqpSignedToken => 'Signed token (forged labels are rejected):';

  @override
  String get eqpCopy => 'Copy';

  @override
  String get eqpClose => 'Close';

  @override
  String get eqpEquipmentTitle => 'Equipment';

  @override
  String get eqpTabList => 'Equipment list';

  @override
  String get eqpColEquipment => 'Equipment';

  @override
  String get eqpColType => 'Type';

  @override
  String get eqpColModel => 'Model';

  @override
  String get eqpColEquipmentStatus => 'Equipment status';

  @override
  String get eqpColCalStatus => 'Calibration status';

  @override
  String get eqpColNextCal => 'Next calibration';

  @override
  String get eqpColDailyRate => 'Daily rate';

  @override
  String get eqpQrLabel => 'QR label';

  @override
  String get eqpTabCalDue => 'Calibration due soon';

  @override
  String eqpWithinDays(String days) {
    return 'Within $days days';
  }

  @override
  String get eqpColDaysLeft => 'Days left';

  @override
  String get eqpReserve => 'Reserve equipment';

  @override
  String get eqpColProject => 'Project';

  @override
  String get eqpFrom => 'Start date';

  @override
  String get eqpTo => 'End date';

  @override
  String get eqpReserveSubmit => 'Reserve';

  @override
  String eqpReserved(String status) {
    return 'Reservation $status';
  }

  @override
  String eqpReservedConditional(String status) {
    return 'Reservation $status (conditional)';
  }

  @override
  String get eqpNoAlternatives => 'No alternative equipment';

  @override
  String get eqpAlternatives => 'Alternative equipment:';

  @override
  String eqpAlternativeItem(String code, String validUntil, String score) {
    return '· $code (calibration valid until $validUntil, score $score)';
  }

  @override
  String get eqpReservationsTitle => 'Equipment reservations · checkout';

  @override
  String get eqpReservationList => 'Reservations';

  @override
  String get eqpColPeriod => 'Period';

  @override
  String get eqpColStatus => 'Status';

  @override
  String eqpStatusConditional(String status) {
    return '$status · conditional';
  }

  @override
  String get eqpColRequestedBy => 'Requested by';

  @override
  String get eqpConfirmed => 'Confirmed';

  @override
  String get eqpApprove => 'Approve';

  @override
  String get eqpCancel => 'Cancel';

  @override
  String get eqpQrSection => 'QR checkout · return';

  @override
  String get eqpQrInput => 'QR content (URL or token)';

  @override
  String get eqpScan => 'Scan';

  @override
  String get eqpAllowedActions => 'Allowed actions';

  @override
  String get eqpCheckedOut => 'Checked out';

  @override
  String get eqpCheckoutTitle => 'Checkout — pre-check';

  @override
  String get eqpAnvilValue => 'Anvil verification value';

  @override
  String get eqpCheckout => 'Check out';

  @override
  String eqpCheckedOutMsg(String result, String status) {
    return 'Checkout $result — $status';
  }

  @override
  String get eqpReturnTitle => 'Return — post-check';

  @override
  String get eqpAbnormal => 'Abnormal';

  @override
  String get eqpSymptom => 'Symptom';

  @override
  String get eqpReturn => 'Return';

  @override
  String eqpReturnedMsg(String days, String status) {
    return 'Returned — used $days days · $status';
  }

  @override
  String get demSupervisorGapSuffix => ' · no supervisor';

  @override
  String get demNoProjects => 'No demolition · supervision projects';

  @override
  String get demTitle => 'Demolition · supervision';

  @override
  String get demWorkPackage => 'Work package';

  @override
  String get demTabSupervisors => 'Supervisors';

  @override
  String get demDailyLog => 'Supervision log';

  @override
  String get demTabDocs => 'Documents · transmittals · review comments';

  @override
  String demSupervisorAlert(String kind, String name) {
    return '$kind — $name · log entry is blocked until a replacement supervisor is assigned';
  }

  @override
  String get demCredentialExpired => 'Credential expired';

  @override
  String get demResigned => 'Resigned';

  @override
  String get demSupervisor => 'Supervisor';

  @override
  String get demAssignTitle => 'Assign supervisor (HRQ credential check)';

  @override
  String get demRole => 'Role';

  @override
  String get demRoleAssistant => 'Assistant';

  @override
  String get demRoleChief => 'Chief';

  @override
  String get demValidFrom => 'Start date';

  @override
  String get demReason => 'Reason';

  @override
  String get demAssign => 'Assign';

  @override
  String demAssigned(String name, String role) {
    return '$name assigned as $role supervisor';
  }

  @override
  String get demPeriod => 'Period';

  @override
  String get demStatus => 'Status';

  @override
  String get demQualificationAtAssign => 'Credentials (checked at assignment)';

  @override
  String get demQualified => 'Qualified';

  @override
  String get demNotQualified => 'Not qualified';

  @override
  String get demRelease => 'Release';

  @override
  String get demGoToLogs => 'Write · correct logs →';

  @override
  String demLogDialogTitle(String date) {
    return 'Supervision log $date';
  }

  @override
  String get demColDate => 'Date';

  @override
  String get demColPhase => 'Phase';

  @override
  String get demColProgress => 'Progress';

  @override
  String get demColWorkers => 'Workers';

  @override
  String get demColAuthor => 'Author';

  @override
  String get demLateSyncSuffix => ' · late sync';

  @override
  String get demColLockedAt => 'Locked at';

  @override
  String get demColContentHash => 'Content hash';

  @override
  String get demColAmendments => 'Corrections';

  @override
  String demAmendmentCount(String total, String pending) {
    return '$total (pending $pending)';
  }

  @override
  String get demDocsRevisions => 'Documents · revisions';

  @override
  String get demIssueTransmittal => 'Issue transmittal';

  @override
  String get demColDoc => 'Document';

  @override
  String get demColDiscipline => 'Discipline';

  @override
  String get demColRevision => 'Revision';

  @override
  String demRevIssued(String rev, String issued) {
    return '$rev (issued $issued)';
  }

  @override
  String get demColOpenComments => 'Open comments';

  @override
  String get demColIssued => 'Issued';

  @override
  String get demReviewRequested => 'Internal review requested';

  @override
  String get demRequestReview => 'Request review';

  @override
  String get demApprove => 'Approve';

  @override
  String get demReject => 'Reject';

  @override
  String get demComments => 'Review comments';

  @override
  String get demTransmittalHistory => 'Transmittal history';

  @override
  String get demColTransmittalNo => 'Transmittal no.';

  @override
  String get demColPurpose => 'Purpose';

  @override
  String get demColRecipient => 'Recipient';

  @override
  String get demNoApprovedRevisions => 'No approved revisions';

  @override
  String demIssueRevOption(String docNo, String rev, String open) {
    return '$docNo Rev.$rev (open comments $open)';
  }

  @override
  String get demIssueNote =>
      'FOR_CONSTRUCTION is not issued while any review comment is open.';

  @override
  String get demIssue => 'Issue';

  @override
  String demIssued(String no) {
    return 'Issued $no';
  }

  @override
  String demCommentsTitle(String docNo, String rev) {
    return 'Review comments — $docNo Rev.$rev';
  }

  @override
  String get demNoComments => 'No comments';

  @override
  String get demColNo => 'No.';

  @override
  String get demColSourceSeverity => 'Source · severity';

  @override
  String get demColBody => 'Content';

  @override
  String get demColReplies => 'Replies';

  @override
  String demReplyTitle(String status) {
    return 'Reply → $status';
  }

  @override
  String get demReply => 'Reply';

  @override
  String get demAddComment => 'Add comment';

  @override
  String get demSeverity => 'Severity';

  @override
  String get demRegister => 'Add';

  @override
  String get demClose => 'Close';

  @override
  String get demSendReplayedSuffix => ' (resent — same response)';

  @override
  String demSendCorrectiveSuffix(String orders) {
    return ' · corrective orders $orders';
  }

  @override
  String get demSendAmendmentSuffix =>
      ' · locked log — saved as pending correction';

  @override
  String get demSendOffline => 'Offline — kept as pending send';

  @override
  String demSendPendingDone(String ok) {
    return 'Pending items processed — $ok succeeded';
  }

  @override
  String get demLogPageTitle => 'Supervision log entry · correction';

  @override
  String get demSendPendingNow => 'Send pending now';

  @override
  String get demSupervisionWorkPackage => 'Supervision work package';

  @override
  String get demWriteLog => 'Write log';

  @override
  String get demProgressPct => 'Progress (%)';

  @override
  String get demWorkers => 'Workers';

  @override
  String get demRemarks => 'Remarks';

  @override
  String demChecklistHeader(String phase, String version, String from) {
    return 'Checklist $phase v$version (effective $from)';
  }

  @override
  String get demChecklistExampleSuffix => ' — ⚠️ example items';

  @override
  String get demColItem => 'Item';

  @override
  String get demPhotoRequiredSuffix => ' (photo required)';

  @override
  String get demColResult => 'Result';

  @override
  String get demResultPass => 'Pass';

  @override
  String get demResultFail => 'Fail';

  @override
  String get demResultNa => 'N/A';

  @override
  String get demColSeverity => 'Failure severity';

  @override
  String demSavedLocally(String id) {
    return 'Saved on this device — operation ID $id';
  }

  @override
  String get demSaveLocally => 'Save on this device';

  @override
  String get demSubmitToServer => 'Submit (send to server)';

  @override
  String demDraftsTitle(String count) {
    return 'Drafts · pending on this device ($count)';
  }

  @override
  String get demNone => 'None';

  @override
  String get demPendingSend => 'Pending send';

  @override
  String get demDraftSaved => 'Draft saved';

  @override
  String get demColClientOpId => 'Operation ID (clientOpId)';

  @override
  String get demColAttempts => 'Attempts';

  @override
  String get demColLastError => 'Last error';

  @override
  String get demSend => 'Send';

  @override
  String get demDelete => 'Delete';

  @override
  String get demLogList => 'Logs';

  @override
  String demCorrectionTitle(String date, String status) {
    return 'Correction — $date ($status)';
  }

  @override
  String get demRequestCorrection => 'Request correction';

  @override
  String get demNewValue => 'New value';

  @override
  String get demCorrectionNote =>
      'A locked log keeps its original text; the change stays as a pending correction. The requester cannot approve it.';

  @override
  String get demCorrectionRequested => 'Correction requested';

  @override
  String get demNoCorrections => 'No corrections';

  @override
  String get demColRequester => 'Requested by';

  @override
  String get demColTime => 'Time';

  @override
  String get demCorrectionApproved => 'Correction approved';

  @override
  String get demCorrectionRejected => 'Correction rejected';

  @override
  String get hrqEmpNo => 'Emp. no.';

  @override
  String get hrqName => 'Name';

  @override
  String get hrqMaskedName => 'Name (masked)';

  @override
  String get hrqStatus => 'Status';

  @override
  String get hrqReason => 'Reason';

  @override
  String get hrqSource => 'Source';

  @override
  String get hrqRecordedAt => 'Recorded at';

  @override
  String get hrqApprove => 'Approve';

  @override
  String get hrqReject => 'Reject';

  @override
  String get hrqCorrect => 'Correct';

  @override
  String get hrqHistory => 'History';

  @override
  String get hrqRegister => 'Register';

  @override
  String get hrqEdit => 'Edit';

  @override
  String get hrqEnd => 'End';

  @override
  String get hrqOpen => 'Open';

  @override
  String get hrqNewRegister => 'New';

  @override
  String get hrqError => 'Error';

  @override
  String get hrqCsvUpload => 'CSV bulk upload';

  @override
  String get hrqGoStandardWorkplace => 'Standard workplace metrics';

  @override
  String get hrqDisabilityInfo => 'Disability info';

  @override
  String get hrqMonthlyWage => 'Monthly wage';

  @override
  String get hrqDisabilityInput => 'Disability input';

  @override
  String get hrqWageInput => 'Monthly wage input';

  @override
  String get hrqEvidenceDoc => 'Evidence document';

  @override
  String get hrqHas => 'Yes';

  @override
  String get hrqNone => 'None';

  @override
  String hrqPersons(String count) {
    return '$count people';
  }

  @override
  String hrqPersonsPct(String count, String pct) {
    return '$count people · $pct';
  }

  @override
  String get hrqSevere => 'Severe';

  @override
  String get hrqMild => 'Mild';

  @override
  String get hrqPass => 'Met';

  @override
  String get hrqFail => 'Not met';

  @override
  String get hrqYearMonth => 'Year-month';

  @override
  String get hrqRecognizedFrom => 'Recognized from';

  @override
  String get hrqPaidAmount => 'Paid (KRW)';

  @override
  String get hrqPaidHours => 'Hours worked';

  @override
  String get hrqHourlyWage => 'Hourly wage (KRW)';

  @override
  String get hrqEmployee => 'Employee';

  @override
  String hrqRegisteredRev(String rev) {
    return 'Registered (revision $rev)';
  }

  @override
  String hrqEditedRev(String rev) {
    return 'Edited (revision $rev)';
  }

  @override
  String hrqEndedRev(String rev) {
    return 'Ended (revision $rev)';
  }

  @override
  String hrqCorrectedRev(String rev) {
    return 'Corrected (revision $rev)';
  }

  @override
  String get hrqEvtBaseline => 'Baseline (history start)';

  @override
  String get hrqSrcManual => 'Screen input';

  @override
  String get hrqSrcCsv => 'CSV upload';

  @override
  String get hrqSrcSystem => 'System';

  @override
  String get hrqSrcBaseline => 'Baseline';

  @override
  String get hrqActNoChange => 'No change';

  @override
  String get hrqWageErrAmount => 'Paid amount must be an integer ≥ 0 (KRW)';

  @override
  String get hrqWageErrHours => 'Hours worked must be > 0 and ≤ 744';

  @override
  String get hrqWageErrHoursDecimal =>
      'Hours worked allow at most 1 decimal place';

  @override
  String get hrqWageErrExemptBasis =>
      'If the minimum wage exemption is approved, enter its basis (number · date)';

  @override
  String get hrqNoEndDate => 'no end date';

  @override
  String get hrqEmpActive => 'Employed';

  @override
  String get hrqEmpLeave => 'On leave';

  @override
  String get hrqEmpResignPlanned => 'Leaving';

  @override
  String get hrqEmpResigned => 'Resigned';

  @override
  String get hrqCredExpired => 'Expired';

  @override
  String get hrqCredPending => 'Pending approval';

  @override
  String hrqCredExpiresIn(String days) {
    return 'Expires D-$days';
  }

  @override
  String get hrqPeopleTitle => 'People · credentials';

  @override
  String get hrqTabRoster => 'Employee register';

  @override
  String get hrqCredential => 'Credentials';

  @override
  String get hrqField => 'Field';

  @override
  String get hrqEmployment => 'Employment';

  @override
  String get hrqRegisteredField => 'Registered field';

  @override
  String get hrqYes => 'Yes';

  @override
  String get hrqHiredOn => 'Hired';

  @override
  String get hrqResignedOn => 'Left (planned)';

  @override
  String get hrqAll => 'All';

  @override
  String get hrqCertNo => 'No.';

  @override
  String get hrqAcquired => 'Acquired';

  @override
  String get hrqExpiresOn => 'Expires';

  @override
  String get hrqRejectReason => 'Rejection reason';

  @override
  String get hrqCredRejectTitle => 'Reject credential';

  @override
  String get hrqComplianceTitle =>
      'Registration requirements (safety diagnosis agency)';

  @override
  String get hrqBaseDate => 'Base date';

  @override
  String get hrqComplianceBanner =>
      '⚠️ Sample criteria — minimum headcount by field · grade. Planned resignations · credential expiries are used to forecast one year ahead.';

  @override
  String hrqComplianceToday(String date) {
    return 'Status today (by field · grade) — $date';
  }

  @override
  String get hrqAllMet => 'All met';

  @override
  String hrqShortBy(String count) {
    return 'Short by $count';
  }

  @override
  String get hrqMinGrade => 'Min. grade';

  @override
  String get hrqRequired => 'Required';

  @override
  String get hrqAssignedEmpNos => 'Assigned emp. no.';

  @override
  String get hrqShortage => 'Shortage';

  @override
  String get hrqVerdict => 'Result';

  @override
  String get hrqBasis => 'Basis';

  @override
  String get hrqForecastTitle =>
      '1-year forecast (change points: planned resignation · credential expiry · grade change · rule effective date)';

  @override
  String get hrqNoShortfall => 'No shortfall in period';

  @override
  String hrqFirstShortfall(String date) {
    return 'First shortfall $date';
  }

  @override
  String get hrqUnitPersons => 'people';

  @override
  String get hrqSeriesRequired => 'Required (people)';

  @override
  String get hrqSeriesShort => 'Shortfall (people)';

  @override
  String get hrqChangePoint => 'Change point';

  @override
  String get hrqMonthCloseTitle => 'HRQ month close (timesheet man-days)';

  @override
  String get hrqMonthCloseRunTitle => 'Run month close (ADMIN)';

  @override
  String get hrqMonthYm => 'Month (yyyy-MM)';

  @override
  String get hrqCloseSubmit => 'Close';

  @override
  String hrqMonthClosedMsg(String ym, String mandays, String locked) {
    return '$ym closed — $mandays man-days · $locked locked';
  }

  @override
  String get hrqMonthCloseRun => 'Run month close';

  @override
  String get hrqMonthCloseBanner =>
      'Timesheets of a closed month are locked (LOCKED); corrections go into the next open month as adjustments. CST receives the close event and only reconciles man-days (no re-posting to the ledger).';

  @override
  String get hrqMonthCloseHistory => 'Month close history';

  @override
  String get hrqMonth => 'Month';

  @override
  String get hrqStOpen => 'Open';

  @override
  String get hrqStClosed => 'Closed';

  @override
  String get hrqStReopened => 'Reopened';

  @override
  String get hrqMandays => 'Man-days';

  @override
  String get hrqClosedAt => 'Closed at';

  @override
  String get hrqReopenedAt => 'Reopened at';

  @override
  String hrqReopenTitle(String ym) {
    return 'Reopen — $ym';
  }

  @override
  String get hrqReopen => 'Reopen';

  @override
  String get hrqTsAddRow => 'Add row';

  @override
  String get hrqProject => 'Project';

  @override
  String get hrqDate => 'Date';

  @override
  String get hrqWork => 'Work';

  @override
  String get hrqHours => 'Hours';

  @override
  String get hrqAdd => 'Add';

  @override
  String hrqTsTitle(String week) {
    return 'Timesheet $week';
  }

  @override
  String get hrqPrevWeek => 'Previous week';

  @override
  String get hrqThisWeek => 'This week';

  @override
  String get hrqNextWeek => 'Next week';

  @override
  String hrqTsWeekInput(String total) {
    return 'Weekly input (open items = draft · submit) — total $total h';
  }

  @override
  String hrqTsDraftSaved(String count) {
    return 'Draft saved: $count';
  }

  @override
  String get hrqTsDraft => 'Save draft';

  @override
  String hrqTsSubmitted(String count) {
    return 'Submitted $count → awaiting PM approval';
  }

  @override
  String get hrqTsSubmit => 'Submit';

  @override
  String get hrqTsNoRows => 'No rows entered';

  @override
  String get hrqTsDeleteRow => 'Delete row';

  @override
  String hrqTsApproveSection(String count) {
    return 'Approve · correct (PM · ADMIN) — selected $count';
  }

  @override
  String get hrqTsSelectAll => 'Select all submitted';

  @override
  String hrqTsApproved(String count) {
    return 'Approved $count';
  }

  @override
  String get hrqTsClosedSection => 'Approved · closed · corrected items';

  @override
  String hrqTsCorrectTitle(String date, String project) {
    return 'Correct — $date $project';
  }

  @override
  String get hrqTsNewHours => 'New hours';

  @override
  String get hrqTsAdjustment =>
      'Closed-month adjustment (applied to next open month)';

  @override
  String hrqTsCorrected(String rev, String status) {
    return 'Corrected Rev.$rev — $status';
  }

  @override
  String get hrqRevisionHistory => 'Revision history';

  @override
  String get hrqDisBanner =>
      'Disability info is sensitive data. Severity is stored encrypted and is not shown in the list. Every time you open the list · details · evidence, a view record (audit log) is kept.';

  @override
  String get hrqDisRegisteredPeople => 'Registered people';

  @override
  String get hrqDisOpenConfirm =>
      'This opens the disability info list. A view record is kept. Open?';

  @override
  String get hrqDisOpenList => 'Open list (view is logged)';

  @override
  String hrqDisRegisteredCount(String count) {
    return 'Registered people: $count';
  }

  @override
  String get hrqDisEmpty => 'No disability info registered';

  @override
  String get hrqDisEmptySentence => 'No disability info registered.';

  @override
  String get hrqRecognizedTo => 'Recognized to';

  @override
  String get hrqDisValid => 'Valid';

  @override
  String get hrqDisInactive => 'Ended · not started';

  @override
  String get hrqDetail => 'Details';

  @override
  String hrqDisDetailTitle(String empNo, String name) {
    return '$empNo $name disability info (view logged)';
  }

  @override
  String get hrqSeverity => 'Severity';

  @override
  String get hrqRecognizedPeriod => 'Recognized period';

  @override
  String get hrqDisHistoryTitle => 'History (appended, never overwritten)';

  @override
  String get hrqNoHistory => 'No history';

  @override
  String get hrqKind => 'Type';

  @override
  String get hrqDisNoEvidence => 'No evidence documents uploaded';

  @override
  String get hrqFile => 'File';

  @override
  String get hrqFormat => 'Format';

  @override
  String get hrqSizeBytes => 'Size (byte)';

  @override
  String get hrqUploadedAt => 'Uploaded at';

  @override
  String get hrqDownload => 'Download';

  @override
  String get hrqRecognizedOn => 'Recognized from (date)';

  @override
  String get hrqValidToField => 'Recognized to (blank if none)';

  @override
  String get hrqAttachEvidence =>
      'Also upload evidence file (PDF · PNG · JPEG, up to 5 MB)';

  @override
  String get hrqEditReason => 'Edit reason';

  @override
  String get hrqEvidenceSaved => 'Evidence saved (encrypted)';

  @override
  String get hrqDisRegisterTitle => 'Register disability info';

  @override
  String get hrqDisRegisterNote =>
      'Severity is stored encrypted. Changes after registration are kept in history.';

  @override
  String get hrqDisEditTitle => 'Edit disability info';

  @override
  String get hrqDisEditNote =>
      'The current value stays in history and a new revision is created.';

  @override
  String get hrqDisEndTitle => 'End disability recognition';

  @override
  String get hrqDisEndOn => 'End date (counted as disabled through this day)';

  @override
  String get hrqEndReason => 'End reason';

  @override
  String get hrqImpGoInput => 'Go to input screen';

  @override
  String get hrqImpStep1 => '1. Type · file';

  @override
  String hrqImpWageHelp(String columns) {
    return 'Columns: $columns. An existing month is a correction, so correction_reason is required. If exemption is approved (true), exempt_basis is required.';
  }

  @override
  String hrqImpDisHelp(String columns) {
    return 'Columns: $columns. severity = SEVERE (severe) · MILD (mild). An already registered person is an update, so reason is required. Evidence documents cannot be uploaded by CSV — upload them on the disability input screen.';
  }

  @override
  String get hrqImpTemplate => 'Download template';

  @override
  String get hrqImpPick => 'Choose file';

  @override
  String get hrqImpTextLabel => 'CSV content (choose a file or paste)';

  @override
  String hrqImpFormulaWarn(String lines) {
    return '⚠️ Lines with cells that look like formulas: $lines — the server will return these lines as errors';
  }

  @override
  String get hrqImpPreview => 'Preview';

  @override
  String hrqImpStep2(String kind, String rows, String ok, String errors) {
    return '2. Preview — $kind $rows rows · OK $ok · errors $errors';
  }

  @override
  String get hrqImpConfirm => 'Confirm';

  @override
  String get hrqImpDiscard => 'Discard';

  @override
  String hrqImpErrBanner(String count) {
    return '$count error rows — fix the file and preview again. You cannot confirm while there are errors.';
  }

  @override
  String hrqImpRows(String count) {
    return '$count rows';
  }

  @override
  String get hrqImpLine => 'Line';

  @override
  String get hrqImpAction => 'Action';

  @override
  String get hrqImpSummary => 'Summary';

  @override
  String hrqImpFileRead(String file) {
    return '$file loaded — press Preview';
  }

  @override
  String hrqImpPreviewMsg(String rows, String errors) {
    return 'Preview $rows rows · errors $errors';
  }

  @override
  String hrqImpPreviewDone(String errors) {
    return 'Preview done — $errors error rows';
  }

  @override
  String hrqImpConfirmAsk(String count) {
    return 'This saves $count rows. History is kept; to undo you must correct again. Confirm?';
  }

  @override
  String hrqImpConfirmed(String applied) {
    return 'Confirmed $applied';
  }

  @override
  String hrqImpConfirmedMsg(String applied) {
    return 'Confirmed — $applied';
  }

  @override
  String get hrqImpDiscarded => 'Preview discarded (server copy deleted too)';

  @override
  String hrqImpAppliedItem(String action, String count) {
    return '$action $count rows';
  }

  @override
  String get hrqPrevMonth => 'Previous month';

  @override
  String get hrqNextMonth => 'Next month';

  @override
  String hrqWageYmFor(String ym) {
    return 'For $ym';
  }

  @override
  String hrqWageSection(String ym, String count, String missing) {
    return '$ym employees $count · no wage $missing';
  }

  @override
  String get hrqWageExempt => 'Exemption approved';

  @override
  String get hrqExemptShort => 'Exempt';

  @override
  String get hrqUpdatedAt => 'Updated at';

  @override
  String get hrqPaidHoursField => 'Hours worked (scheduled + paid, h)';

  @override
  String get hrqMinWageExemptField =>
      'Minimum wage exemption approved (Minimum Wage Act Art. 7)';

  @override
  String get hrqExemptBasisField =>
      'Exemption basis (number · date — required if approved)';

  @override
  String get hrqBasisNoteField => 'Basis (payroll ledger, etc.)';

  @override
  String get hrqCorrectReason => 'Correction reason';

  @override
  String hrqWageRegisterTitle(String empNo, String ym) {
    return '$empNo $ym register wage';
  }

  @override
  String hrqWageCorrectTitle(String empNo, String ym) {
    return '$empNo $ym correct wage';
  }

  @override
  String hrqWageCorrectNote(String rev) {
    return 'The current value stays in history and revision $rev is created.';
  }

  @override
  String hrqWageHistoryTitle(String empNo, String ym) {
    return '$empNo $ym wage history';
  }

  @override
  String get hrqSwChkDisabledCount => 'Disabled workers';

  @override
  String get hrqSwChkDisabledRatio => 'Disabled ratio (of regular workers)';

  @override
  String get hrqSwChkSevereShare => 'Severe share (of disabled)';

  @override
  String get hrqSwChkSevereCountRatio =>
      'Severely disabled count (vs regular workers)';

  @override
  String get hrqSwChkMinWage => 'Paid below minimum wage';

  @override
  String get hrqSwUnknown => 'Undetermined';

  @override
  String get hrqSwExempt => 'Exempt';

  @override
  String hrqSwValRatioReq(String actual, String required, String threshold) {
    return '$actual · required $required (threshold $threshold, rounded down)';
  }

  @override
  String hrqSwValSevereCount(String actual, String required, String threshold) {
    return '$actual (required $required · regular workers × $threshold + band add-on)';
  }

  @override
  String hrqSwValRatio(String actual, String threshold) {
    return '$actual (threshold ≥ $threshold)';
  }

  @override
  String hrqSwValWage(String actual, String threshold) {
    return '$actual (hourly threshold KRW $threshold)';
  }

  @override
  String hrqSwValCount(String actual, String threshold) {
    return '$actual (threshold ≥ $threshold)';
  }

  @override
  String hrqSwBandMin(String min) {
    return '$min or more';
  }

  @override
  String hrqSwBandRange(String min, String max) {
    return '$min–$max';
  }

  @override
  String get hrqSwTitle => 'Standard workplace employment metrics';

  @override
  String get hrqSwNoMonths => 'No months to calculate.';

  @override
  String get hrqSwUnverifiedBanner =>
      '⚠️ Needs check — requirement values (headcount · ratio · minimum wage) have not yet been checked against the official law · notice text. Results are for reference only. Employees are counted at month end (may differ from the legal regular-worker count).';

  @override
  String hrqSwMonthStatus(String ym) {
    return '$ym status';
  }

  @override
  String hrqSwOverallBadge(String status) {
    return 'Overall $status';
  }

  @override
  String get hrqSwOverall => 'Overall';

  @override
  String get hrqSwHeadcount => 'Regular workers';

  @override
  String get hrqSwDisabledWorkers => 'Disabled workers';

  @override
  String get hrqSwBelowMin => 'Below minimum wage';

  @override
  String get hrqSwWageMissing => 'No wage data';

  @override
  String get hrqSwChecksTitle => 'Results by requirement';

  @override
  String hrqSwCheckSemantics(String label, String value, String status) {
    return '$label: $value, $status';
  }

  @override
  String hrqSwCheckSemanticsUnverified(
    String label,
    String value,
    String status,
  ) {
    return '$label: $value, $status, threshold needs check';
  }

  @override
  String get hrqSwNeedsCheck => '⚠️ Needs check';

  @override
  String get hrqSwTrend => 'Monthly trend';

  @override
  String get hrqSwRatioPct => 'Ratio (%)';

  @override
  String get hrqSwDisabledRatioPct => 'Disabled ratio (%)';

  @override
  String get hrqSwSevereSharePct => 'Severe share (%)';

  @override
  String get hrqSwMonthlyTable => 'Monthly table';

  @override
  String get hrqSwEmployed => 'Employed';

  @override
  String get hrqSwDisabled => 'Disabled';

  @override
  String get hrqSwDisabledRatio => 'Disabled ratio';

  @override
  String get hrqSwSevereShare => 'Severe share';

  @override
  String get hrqSwRoster => 'Roster';

  @override
  String get hrqSwRulesTitle => 'Requirement thresholds (by effective date)';

  @override
  String get hrqSwItem => 'Item';

  @override
  String get hrqSwEffectiveFrom => 'Effective from';

  @override
  String get hrqSwBand => 'Headcount band';

  @override
  String get hrqSwValue => 'Value';

  @override
  String get hrqSwPlus => 'Add-on';

  @override
  String hrqSwPlusPersons(String count) {
    return '+$count';
  }

  @override
  String get hrqSwUnit => 'Unit';

  @override
  String get hrqSwVerified => 'Checked';

  @override
  String hrqSwVerifiedOn(String date) {
    return 'Checked $date';
  }

  @override
  String get hrqSwArticle => 'Article';

  @override
  String get hrqSwSourceNote => 'Source note';

  @override
  String hrqSwRosterTitle(String ym) {
    return '$ym individual roster (names masked · view logged)';
  }

  @override
  String get hrqSwDisability => 'Disability';

  @override
  String get hrqSwMinWage => 'Minimum wage';

  @override
  String get hrqSwRosterConfirm =>
      'The individual roster contains disability info. Opening it leaves a view record (audit log). Open?';

  @override
  String get aipPageTitle => 'AI Job · Models';

  @override
  String get aipAll => 'All';

  @override
  String aipJobEvents(String id) {
    return 'Job $id events';
  }

  @override
  String get aipColService => 'Service';

  @override
  String get aipColStatus => 'Status';

  @override
  String get aipColAttempts => 'Attempts';

  @override
  String get aipColProgress => 'Progress';

  @override
  String get aipColQueuedAt => 'Queued at';

  @override
  String get aipColError => 'Error';

  @override
  String get aipCancelRequested => 'Cancel requested';

  @override
  String get aipCancel => 'Cancel';

  @override
  String get aipModelRegistry => 'Model registry';

  @override
  String get aipColModel => 'Model';

  @override
  String get aipColBase => 'Base';

  @override
  String get aipColStage => 'Stage';

  @override
  String get aipColQaApproval => 'QA approval';

  @override
  String get aipColExecApproval => 'EXEC approval';

  @override
  String get aipColAliases => 'Aliases (service · traffic)';

  @override
  String get aipColNext => 'Next';

  @override
  String aipApprovedMsg(String approver, String to) {
    return '$approver approved ($to)';
  }

  @override
  String aipApproveButton(String approver) {
    return '$approver approve';
  }

  @override
  String aipPromoteTitle(String model) {
    return 'Stage transition — $model';
  }

  @override
  String get aipNextStage => 'Next stage';

  @override
  String get aipCanaryTraffic => 'Canary traffic (%)';

  @override
  String get aipPromoteSubmit => 'Transition';

  @override
  String get aipPromoteButton => 'Stage transition…';

  @override
  String get aipSuggestions => 'AI suggestions';

  @override
  String aipPendingCount(String n) {
    return 'Pending ($n)';
  }

  @override
  String aipDecidedCount(String n) {
    return 'Decided ($n)';
  }

  @override
  String get aipSuggBanner =>
      'AI results are always \"suggestions\" — they apply only after an engineer accepts or rejects them. Photos without a marker show no width value: \"on-site measurement needed\".';

  @override
  String get aipColType => 'Type';

  @override
  String get aipColPattern => 'Pattern';

  @override
  String get aipColWidthMax => 'Max width (mm)';

  @override
  String get aipColLength => 'Length (m)';

  @override
  String get aipColConfidence => 'Confidence';

  @override
  String get aipColReason => 'Reason';

  @override
  String get aipAccept => 'Accept';

  @override
  String get aipRejectTitle => 'Reject AI suggestion';

  @override
  String get aipReject => 'Reject';

  @override
  String get aipAuditTitle => 'Inference audit (hashes · metadata only)';

  @override
  String get aipAuditTab => 'Inference audit';

  @override
  String get aipColTime => 'Time';

  @override
  String get droneStatusDraft => 'Draft';

  @override
  String get droneStatusSubmitted => 'Submitted (awaiting approval)';

  @override
  String get droneStatusApproved => 'Approved';

  @override
  String get droneStatusRejected => 'Rejected';

  @override
  String get droneStatusCompleted => 'Flight completed';

  @override
  String get droneStatusCancelled => 'Cancelled';

  @override
  String get droneStepSubmitted => 'Submitted';

  @override
  String get droneCheckPilot => 'Pilot qualification';

  @override
  String get droneCheckInsurance => 'Aircraft insurance';

  @override
  String get droneCheckCalibration => 'Aircraft calibration · condition';

  @override
  String get droneCheckAuthority => 'Authority flight approval';

  @override
  String get droneCheckAltitude => 'Altitude limit';

  @override
  String get droneCheckReservation => 'Equipment reservation';

  @override
  String get droneCheckCheckout => 'Equipment checkout';

  @override
  String get droneVideoUploading => 'Awaiting upload';

  @override
  String get droneVideoStored => 'Stored (WORM)';

  @override
  String get droneVideoRejected => 'Rejected';

  @override
  String get droneGeoTelemetry => 'Video telemetry';

  @override
  String get droneGeoInterpolated => 'Interpolated from flight record';

  @override
  String get droneGeoNone => 'No location';

  @override
  String droneCrackText(
    String status,
    String n,
    String pending,
    String linked,
  ) {
    return 'Crack detection $status · suggestions $n ($pending pending review) · linked defects $linked';
  }

  @override
  String get droneFlowNote =>
      'Flight plan → enter authority flight approval (approval no. · period; no external agency API is called) → pre-checks (pilot qualification · insurance · calibration · reservation) → submit → approval (by a PM who is not the author or pilot) → flight record (actual time · track · log file) → video upload → frame extraction → AI crack review → defect draft. 3D reconstruction is the next stage.';

  @override
  String get droneNoDrones =>
      'No drone (UAV) equipment — register it on the equipment · calibration screen';

  @override
  String get droneCreatePlan => 'Register flight plan';

  @override
  String get droneAircraft => 'Aircraft';

  @override
  String get droneSite => 'Site';

  @override
  String get droneFacility => 'Facility';

  @override
  String get dronePurpose => 'Purpose';

  @override
  String get droneFlightDate => 'Flight date (KST)';

  @override
  String get droneStartHhmm => 'Start (HH:mm)';

  @override
  String get droneEndHhmm => 'End (HH:mm)';

  @override
  String get droneMaxAltM => 'Max altitude (m)';

  @override
  String get droneArea => 'Flight area (lng,lat; … at least 3 points)';

  @override
  String get droneReservationLink => 'Link equipment reservation';

  @override
  String get droneNotLinked => 'Not linked';

  @override
  String get droneRegister => 'Register';

  @override
  String get droneCreateNote =>
      'The pilot is the person registering (you). Check results appear on the detail screen after registration.';

  @override
  String get droneCheckFormat => 'Check the date · time · area format';

  @override
  String get dronePlansTitle => 'Drone inspection · Flight plans';

  @override
  String dronePlansCount(String n) {
    return 'Flight plans ($n)';
  }

  @override
  String get droneRefresh => 'Refresh';

  @override
  String get droneNoPlans => 'No flight plans';

  @override
  String get droneColPlannedFrom => 'Planned start (KST)';

  @override
  String get droneColAltM => 'Altitude (m)';

  @override
  String get droneColAuthorityNo => 'Authority approval no.';

  @override
  String get droneColStatus => 'Status';

  @override
  String get droneAuthorityTitle => 'Enter authority flight approval';

  @override
  String get droneAuthorityName => 'Authority';

  @override
  String get droneApprovalNo => 'Approval no.';

  @override
  String get droneApprovalFrom => 'Approval start date (KST)';

  @override
  String get droneApprovalTo => 'Approval end date (KST, through end of day)';

  @override
  String get dronePhotoPermitNo => 'Aerial photography permit no.';

  @override
  String get droneEnter => 'Enter';

  @override
  String get droneAuthorityNote =>
      'No external agency system is called. Enter the number · period exactly as on the approval you received.';

  @override
  String get droneAuthorityEntered => 'Authority approval entered';

  @override
  String get droneRejectTitle => 'Reject flight plan';

  @override
  String get droneReason => 'Reason';

  @override
  String get droneReject => 'Reject';

  @override
  String get droneCancelConfirm => 'Cancel this flight plan?';

  @override
  String get droneCancelOk => 'Cancel plan';

  @override
  String get droneFlightRecord => 'Flight record';

  @override
  String get droneTakeoffHhmm => 'Takeoff (HH:mm)';

  @override
  String get droneLandingHhmm => 'Landing (HH:mm)';

  @override
  String get droneTrack => 'Flight track (lng,lat,alt; …)';

  @override
  String get droneMaxAltOptional => 'Max altitude (m, blank = track maximum)';

  @override
  String get droneAttachLog => 'Attach log file (PDF · image · CSV · DAT)';

  @override
  String get droneRecordSubmit => 'Record';

  @override
  String get droneRecordNote =>
      'Only the pilot can record. Flights outside the area · approval period are kept as warnings.';

  @override
  String get droneCheckTrackFormat => 'Check the time · track format';

  @override
  String droneRecordedWarn(String warnings) {
    return 'Flight record (warnings: $warnings)';
  }

  @override
  String droneVideoStoredMsg(String file) {
    return 'Video stored · frame extraction requested — $file';
  }

  @override
  String dronePlanTitle(String site) {
    return 'Flight plan — $site';
  }

  @override
  String get dronePlanKst => 'Plan (KST)';

  @override
  String get droneMaxAlt => 'Max altitude';

  @override
  String get dronePilot => 'Pilot';

  @override
  String get droneReservation => 'Reservation';

  @override
  String get droneAuthority => 'Authority approval';

  @override
  String get droneNotEntered => 'Not entered';

  @override
  String get droneRejectReason => 'Rejection reason';

  @override
  String get dronePreChecks => 'Pre-checks';

  @override
  String droneBlockingItems(String items) {
    return 'Items blocking submit · approval: $items';
  }

  @override
  String droneCheckWarnTitle(String check) {
    return '$check (advisory)';
  }

  @override
  String get droneAuthorityButton => 'Enter authority approval…';

  @override
  String get droneSubmit => 'Submit';

  @override
  String get droneApprove => 'Approve';

  @override
  String get droneRejectButton => 'Reject…';

  @override
  String get droneRecordButton => 'Flight record…';

  @override
  String get droneCancelPlan => 'Cancel plan';

  @override
  String get droneFourEyes =>
      'The author · pilot cannot approve (4-eyes) — another PM approves.';

  @override
  String get droneTakeoffLanding => 'Takeoff ~ landing (KST)';

  @override
  String get droneActualTime => 'Actual flight time';

  @override
  String droneMinutes(String n) {
    return '$n min';
  }

  @override
  String get droneOutOfArea => 'Left area';

  @override
  String get droneExists => 'Yes';

  @override
  String get droneNone => 'None';

  @override
  String get droneOutsidePeriod => 'Outside approval period';

  @override
  String get droneYes => 'Yes';

  @override
  String get droneNo => 'No';

  @override
  String get droneLogFile => 'Log file';

  @override
  String droneVideosCount(String n) {
    return 'Drone videos ($n)';
  }

  @override
  String get droneUploadVideo => 'Upload video · extract frames';

  @override
  String get droneNoVideos => 'No videos uploaded';

  @override
  String get droneVideosAfterRecord =>
      'Upload videos after recording the flight';

  @override
  String get droneColFile => 'File';

  @override
  String get droneColSizeB => 'Size (B)';

  @override
  String get droneColExtract => 'Extraction';

  @override
  String get droneFrame => 'Frame';

  @override
  String get droneHistory => 'History';

  @override
  String get droneColTimeKst => 'Time (KST)';

  @override
  String get droneColAction => 'Action';

  @override
  String get droneColActor => 'Actor';

  @override
  String droneVideoTitle(String file) {
    return 'Drone video — $file';
  }

  @override
  String get droneSize => 'Size';

  @override
  String get droneRecordedAt => 'Recording start (KST)';

  @override
  String get droneFlight => 'Flight';

  @override
  String get droneNoFlightLink =>
      'No flight record linked (location = telemetry only)';

  @override
  String get droneExtract => 'Frame extraction';

  @override
  String get droneNotRequested => 'Not requested';

  @override
  String droneExtractInfo(String job, String ms, String max) {
    return '$job (every $ms ms · up to $max frames)';
  }

  @override
  String get droneRejectedReason => 'Rejection reason';

  @override
  String get droneExtractRequested => 'Frame extraction requested';

  @override
  String get droneExtracting =>
      'Extracting frames — if the worker (ffmpeg) is off, it stays \"queued\". Refresh to check.';

  @override
  String droneFramesCount(String n) {
    return 'Frames ($n)';
  }

  @override
  String get droneNoFrames => 'No extracted frames';

  @override
  String get droneAiReview => 'AI review →';

  @override
  String droneFrameReviewTitle(String index) {
    return 'Drone frame AI review — #$index';
  }

  @override
  String droneMemoBanner(String memo) {
    return 'Location kept in the defect draft memo: $memo';
  }

  @override
  String get droneNoRounds =>
      'This project has no field survey rounds — first create a round for the defect draft (survey rounds · zone setup)';

  @override
  String get droneRoundLabel => 'Survey round for the defect draft';

  @override
  String droneRoundText(String no, String type, String status) {
    return 'Round $no · $type · $status';
  }

  @override
  String get crackStageUndecided => 'Undecided';

  @override
  String get crackStageNotQueued => 'Not in label queue';

  @override
  String get crackStageLabelQueue => 'Label queue (awaiting review)';

  @override
  String get crackStageAdjudicated => 'Review approved (awaiting commit)';

  @override
  String get crackStageDiscarded => 'Review rejected';

  @override
  String get crackStageCommitted => 'Dataset commit (trainable)';

  @override
  String get crackBlockerNoConsent => 'No project training consent';

  @override
  String get crackBlockerBlur => 'Face · license plate blurring not done';

  @override
  String get crackBlockerSample =>
      'Only a sample (20%) of accepts goes to the label queue';

  @override
  String get crackTitle => 'AI crack review';

  @override
  String get crackBanner =>
      'AI results are \"suggestions\". They go into defect drafts · reports only after an engineer accepts, modifies or rejects them. Photos without a marker show no width value: \"on-site measurement needed\".';

  @override
  String get crackRound => 'Survey round';

  @override
  String crackRoundText(String no, String type, String status) {
    return 'Round $no · $type · $status';
  }

  @override
  String crackVerifiedPhotos(String n) {
    return 'Verified field photos ($n)';
  }

  @override
  String get crackNoPhotos =>
      'No photos have passed hash verification (VERIFIED) — upload photos from the field app and check again';

  @override
  String get crackColDefect => 'Defect';

  @override
  String get crackColKind => 'Kind';

  @override
  String get crackColTaken => 'Taken';

  @override
  String get crackColSizeB => 'Size (B)';

  @override
  String get crackReviewing => 'Reviewing';

  @override
  String get crackReview => 'Review';

  @override
  String crackDetectRequested(String status) {
    return 'Crack detection requested — $status';
  }

  @override
  String crackDetectRequestedQueue(String status, String position) {
    return 'Crack detection requested — $status (queue position $position)';
  }

  @override
  String get crackJobs => 'Crack detection Jobs';

  @override
  String get crackRequest => 'Request crack detection';

  @override
  String get crackRefresh => 'Refresh';

  @override
  String crackPendingJobs(String n) {
    return '$n Job(s) in progress — if the AI worker is off they stay \"queued\" (other ERP functions are unaffected). Refresh to see the results.';
  }

  @override
  String get crackNoJobs => 'No detection requests yet';

  @override
  String get crackColService => 'Service';

  @override
  String get crackColStatus => 'Status';

  @override
  String get crackColAttempts => 'Attempts';

  @override
  String get crackColRequested => 'Requested';

  @override
  String get crackColError => 'Error';

  @override
  String crackSuggestionsCount(String n) {
    return 'AI suggestions ($n)';
  }

  @override
  String get crackNoSuggestions =>
      'No suggestions — when detection finishes, boxes · types · crack widths appear on the photo.';

  @override
  String get crackColType => 'Type';

  @override
  String get crackColWidthMax => 'Max width (mm)';

  @override
  String get crackColConfidence => 'Confidence';

  @override
  String get crackColDraft => 'Defect draft';

  @override
  String get crackLinked => '✓ Linked';

  @override
  String get crackMeasureOnSite => 'On-site measurement needed';

  @override
  String get crackImageFailed =>
      'Could not load the original photo (box positions only)';

  @override
  String get crackImageLoading => 'Loading photo…';

  @override
  String get crackImageSemantic =>
      'Original crack photo (under AI suggestion boxes)';

  @override
  String crackBoxSemantic(String label) {
    return 'AI suggestion box $label';
  }

  @override
  String get crackModifyTitle => 'Modify and accept AI suggestion';

  @override
  String get crackDefectType => 'Defect type';

  @override
  String get crackTypeCrack => 'Crack';

  @override
  String get crackTypeSpall => 'Spalling';

  @override
  String get crackTypeScaling => 'Scaling';

  @override
  String get crackTypeEfflorescence => 'Efflorescence';

  @override
  String get crackTypeRebar => 'Exposed rebar';

  @override
  String get crackTypeLeak => 'Leak';

  @override
  String get crackWidthMaxField => 'Max crack width (mm)';

  @override
  String get crackLengthM => 'Length (m)';

  @override
  String get crackPatternField => 'Crack pattern';

  @override
  String get crackBboxField => 'Box px (top row,left col,bottom row,right col)';

  @override
  String get crackDescription => 'Description';

  @override
  String get crackModifyReason => 'Modification reason';

  @override
  String get crackModifySubmit => 'Accept with changes';

  @override
  String get crackModifyNote =>
      'Only changed fields are sent to the server (before · after is kept as a feedback diff, and photos with consent · blurring done go to the label queue).';

  @override
  String get crackNoChange =>
      'Nothing changed — press \"Accept\" to keep it as is';

  @override
  String crackModifiedMsg(String fields) {
    return 'Accepted with changes ($fields)';
  }

  @override
  String get crackRejectTitle => 'Reject AI suggestion';

  @override
  String get crackReason => 'Reason';

  @override
  String get crackReject => 'Reject';

  @override
  String get crackNoZones => 'No open zone to put the defect in';

  @override
  String get crackDraftTitle => 'Create defect draft';

  @override
  String get crackZone => 'Zone';

  @override
  String get crackDraftSubmit => 'Create draft';

  @override
  String get crackDraftNote =>
      'Creates an FLD defect from the accepted values (measurement method AI) and links it to this suggestion. Correct the drawing position in the field app.';

  @override
  String get crackDraftOpRejected => 'Defect draft op rejected';

  @override
  String crackDraftLinked(String id) {
    return 'Defect draft linked — $id';
  }

  @override
  String crackSuggestionId(String id) {
    return 'Suggestion $id';
  }

  @override
  String get crackPattern => 'Pattern';

  @override
  String get crackWidthMax => 'Max width';

  @override
  String get crackLength => 'Length';

  @override
  String get crackScale => 'Scale';

  @override
  String get crackAccept => 'Accept';

  @override
  String get crackModifyButton => 'Modify…';

  @override
  String get crackRejectButton => 'Reject…';

  @override
  String crackDecision(String decision, String at) {
    return 'Decision: $decision · $at';
  }

  @override
  String crackDecisionReason(String decision, String reason, String at) {
    return 'Decision: $decision · $reason · $at';
  }

  @override
  String get crackDraftButton => 'Create defect draft…';

  @override
  String get crackDraftNone => 'Defect draft: none yet';

  @override
  String crackDraftLinkedInfo(String id) {
    return 'Defect draft: $id (FLD defect — correct position · photos on the field survey screen)';
  }

  @override
  String get crackTrainingPath => 'Training data path';

  @override
  String crackLabelTask(String id, String status, String score) {
    return 'Label task $id · $status · priority $score';
  }

  @override
  String get crackEligibleYes =>
      'Trainable (training_eligible): yes — committed to dataset';

  @override
  String get crackEligibleNo =>
      'Trainable (training_eligible): no — yes only after review approval and dataset commit';

  @override
  String get labelingCrackNone => 'No crack';

  @override
  String get labelingCrackHorizontal => 'Horizontal crack';

  @override
  String get labelingCrackVertical => 'Vertical crack';

  @override
  String get labelingCrackDiagonal => 'Diagonal crack';

  @override
  String get labelingCrackMap => 'Map (network) crack';

  @override
  String get labelingCrackOther => 'Other';

  @override
  String get labelingConfLow => 'Low';

  @override
  String get labelingConfMedium => 'Medium';

  @override
  String get labelingConfHigh => 'High';

  @override
  String get labelingStatusOpen => 'Waiting';

  @override
  String get labelingStatusInProgress => 'In progress';

  @override
  String get labelingStatusSubmitted => 'Submitted (awaiting review)';

  @override
  String get labelingStatusAgreed => 'Dual labels agree';

  @override
  String get labelingStatusAdjudication => 'Mismatch (review needed)';

  @override
  String get labelingStatusDone => 'Approved';

  @override
  String get labelingStatusDiscarded => 'Rejected';

  @override
  String get labelingStepLocate => '1. Mark crack location';

  @override
  String get labelingStepType => '2. Choose crack type';

  @override
  String get labelingStepConfidence => '3. Choose confidence';

  @override
  String get labelingStepConfirm => '4. Check · submit';

  @override
  String labelingBoxDescribe(
    String n,
    String x0,
    String x1,
    String y0,
    String y1,
  ) {
    return 'Box $n: horizontal $x0 ~ $x1, vertical $y0 ~ $y1';
  }

  @override
  String get labelingProblemType => 'Choose a crack type.';

  @override
  String get labelingProblemConfidence => 'Choose a confidence level.';

  @override
  String get labelingProblemNoneWithBox =>
      '\"No crack\" must not have boxes. Delete the boxes.';

  @override
  String get labelingProblemNoBox =>
      'Mark the crack location with at least 1 box.';

  @override
  String labelingWorkload(String n, String minutes) {
    return 'Today: $n submitted · $minutes min worked';
  }

  @override
  String get labelingAgreementNone =>
      'Not compared because there are not exactly 2 submissions.';

  @override
  String get labelingSameType => 'Same type';

  @override
  String get labelingDiffType => 'Different type';

  @override
  String labelingAgreement(
    String same,
    String iou,
    String minIou,
    String result,
  ) {
    return '$same · $iou (threshold $minIou) → $result';
  }

  @override
  String get labelingAgreed => 'agreed';

  @override
  String get labelingDisagreed => 'mismatch';

  @override
  String labelingOpened(String step) {
    return 'Task opened. $step.';
  }

  @override
  String get labelingNoTask => 'No task available now. Try again in a moment.';

  @override
  String get labelingSubmittedOk => 'Submitted';

  @override
  String get labelingSubmittedNext =>
      'Submitted. Press \"Get next task\" to get the next task.';

  @override
  String get labelingReleaseConfirm =>
      'Return this task? Someone else will continue it.';

  @override
  String get labelingRelease => 'Return';

  @override
  String get labelingReleasedOk => 'Returned';

  @override
  String get labelingReleasedSay => 'Returned.';

  @override
  String labelingSayType(String type) {
    return 'Crack type: $type.';
  }

  @override
  String labelingSayConfidence(String confidence) {
    return 'Confidence: $confidence.';
  }

  @override
  String labelingBoxRemoved(String n, String left) {
    return 'Box $n deleted. $left boxes left.';
  }

  @override
  String get labelingFirstCorner =>
      'First corner set. Tap the opposite corner.';

  @override
  String get labelingBoxTooSmallRetry =>
      'The box is too small and was not added. Tap two points again.';

  @override
  String labelingBoxAdded(String box) {
    return '$box added.';
  }

  @override
  String get labelingAddByNumbersTitle => 'Add box by coordinates (%)';

  @override
  String get labelingLeftX => 'Left horizontal position %';

  @override
  String get labelingTopY => 'Top vertical position %';

  @override
  String get labelingRightX => 'Right horizontal position %';

  @override
  String get labelingBottomY => 'Bottom vertical position %';

  @override
  String get labelingInsert => 'Add';

  @override
  String get labelingBoxTooSmall =>
      'The box is too small. Each side must be at least 1 %.';

  @override
  String get labelingTodayWorkload => 'Today\'s workload';

  @override
  String labelingBreakBanner(String every) {
    return 'You have worked over $every min. Take a 10 min break. Your task stays as it is while you rest.';
  }

  @override
  String get labelingRested => 'I took a break';

  @override
  String get labelingBreakRecorded => 'Break time recorded.';

  @override
  String labelingStatusSemantics(String status) {
    return 'Notice: $status';
  }

  @override
  String get labelingClaimSection => 'Get a task';

  @override
  String get labelingClaimInfo =>
      'You get one task at a time. Photos are shown only after faces and license plates are blurred.';

  @override
  String get labelingClaimNext => 'Get next task (N)';

  @override
  String labelingTaskTitle(String id, String mode) {
    return 'Task $id · $mode';
  }

  @override
  String get labelingDual => 'Dual label (2 people)';

  @override
  String get labelingSingle => 'Single label';

  @override
  String get labelingPrevKey => 'Back (Esc)';

  @override
  String get labelingSubmitKey => 'Submit (Ctrl+Enter)';

  @override
  String get labelingNextKey => 'Next (Ctrl+Enter)';

  @override
  String get labelingLocateInfo =>
      'Tap the photo twice so the box covers both ends of the crack (top left → bottom right, any order). If there is no crack, press \"No crack\".';

  @override
  String labelingImageSemantics(String n) {
    return 'Task photo. Tap twice to make a box. Boxes now: $n.';
  }

  @override
  String labelingImageSemanticsPending(String n) {
    return 'Task photo. Tap twice to make a box. Boxes now: $n. The first corner is set.';
  }

  @override
  String get labelingImageFailed =>
      'Could not load the photo. You can use coordinate input or \"No crack\".';

  @override
  String get labelingAddByNumbers => 'Add box by coordinates';

  @override
  String labelingRemoveBox(String n) {
    return 'Delete box $n';
  }

  @override
  String get labelingCrackType => 'Crack type';

  @override
  String get labelingConfidence => 'Confidence';

  @override
  String get labelingBoxes => 'Boxes';

  @override
  String get labelingNotChosen => 'Not chosen yet';

  @override
  String labelingBoxCount(String n) {
    return '$n';
  }

  @override
  String get labelingCanSubmit => 'Ready to submit.';

  @override
  String get labelingShortcuts => 'Keyboard shortcuts';

  @override
  String get labelingShortcutHelp =>
      'N next task · 1~6 crack type · Q low · W medium · E high · Delete remove last box · Ctrl+Enter next step · submit · Esc previous step. Use Tab to move between buttons and Enter · Space to press.';

  @override
  String get labelingLetterKeys => 'Use single-key shortcuts (N · 1~6 · Q W E)';

  @override
  String get labelingLetterKeysHint =>
      'Turn off if you use voice input or a switch device.';

  @override
  String get labelingAllBeforeDecision => 'All before decision';

  @override
  String get labelingQueue => 'Label queue';

  @override
  String get labelingTask => 'Task';

  @override
  String get labelingStatus => 'Status';

  @override
  String get labelingPriority => 'Priority';

  @override
  String get labelingLabeler => 'Labeler';

  @override
  String get labelingSubmitted => 'Submitted';

  @override
  String get labelingBlur => 'Blur';

  @override
  String get labelingBlurDone => 'Done';

  @override
  String get labelingBlurNotDone => 'Not done';

  @override
  String get labelingSource => 'Source';

  @override
  String get labelingOpen => 'Open';

  @override
  String labelingTaskId(String id) {
    return 'Task $id';
  }

  @override
  String get labelingDualLabel => 'Dual label';

  @override
  String get labelingYesTwo => 'Yes (2 people)';

  @override
  String get labelingNoOne => 'No (1 person)';

  @override
  String get labelingGuideline => 'Guideline';

  @override
  String get labelingFirstSubmitter => 'First submitter';

  @override
  String get labelingAssign => 'Assign labeler';

  @override
  String get labelingLabelerIdField => 'Labeler employee ID (UUID)';

  @override
  String get labelingMakeDual => 'Switch to dual label (2 people)';

  @override
  String get labelingAssignSubmit => 'Assign';

  @override
  String get labelingAssigned => 'Assigned';

  @override
  String labelingCompare(String text) {
    return 'Submission comparison: $text';
  }

  @override
  String get labelingSlot => 'Slot';

  @override
  String get labelingPolygons => 'Polygons';

  @override
  String get labelingDurationSec => 'Time taken (s)';

  @override
  String get labelingApprovedWith => 'Approved with this submission';

  @override
  String labelingApproveSlot(String slot) {
    return 'Approve this label (slot $slot)';
  }

  @override
  String get labelingApproved => 'Approved';

  @override
  String get labelingApprove => 'Approve';

  @override
  String get labelingReject => 'Reject';

  @override
  String get labelingRejectReason =>
      'Rejection reason (message to the labeler)';

  @override
  String get labelingRejected => 'Rejected';

  @override
  String labelingDecided(String result, String at) {
    return 'Decision made: $result · $at';
  }

  @override
  String get labelingDecisionApproved => 'approved';

  @override
  String get labelingDecisionRejected => 'rejected';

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

  @override
  String inboxHrqDisabilityExpiringTitle(int count, int days) {
    return '$count people · recognition ends within $days days';
  }

  @override
  String authOidcError(String error) {
    return 'OIDC error: $error';
  }

  @override
  String authSessionExpired(String error) {
    return 'Your login has expired. Please log in again ($error)';
  }

  @override
  String authLoginFailed(String error) {
    return 'OIDC login failed: $error';
  }

  @override
  String get authOidcUnsupported =>
      'OIDC login is not supported on this platform (use dev mode)';

  @override
  String get authStateMismatch => 'state mismatch';

  @override
  String authTokenExchangeFailed(String status) {
    return 'Token exchange failed HTTP $status';
  }

  @override
  String get authNoCode => 'The login response has no code';

  @override
  String authRefreshRejected(String status) {
    return 'refresh rejected HTTP $status';
  }

  @override
  String get authNoRefreshToken => 'no refresh token';

  @override
  String authRefreshFailed(String status) {
    return 'Token refresh failed HTTP $status';
  }

  @override
  String get cstPerCloseDialog => 'Close accounting period (ADMIN)';

  @override
  String get cstPerMonthField => 'Month (yyyy-MM)';

  @override
  String get cstPerClose => 'Close';

  @override
  String cstPerClosed(String ym) {
    return '$ym closed';
  }

  @override
  String cstPerCloseBlocked(String blockers) {
    return 'Cannot close — $blockers';
  }

  @override
  String cstPerReopenDialog(String ym) {
    return 'Reopen accounting period (SYSADMIN · reason required) — $ym';
  }

  @override
  String get cstPerReason => 'Reason';

  @override
  String get cstPerReopen => 'Reopen';

  @override
  String get cstPerTitle => 'Cost accounting periods (CST)';

  @override
  String get cstPerCloseBtn => 'Close period';

  @override
  String get cstPerBanner =>
      'Close conditions: HRQ month close received + HRQ↔CST man-day reconciliation MATCHED. Costs that arrive in a closed month move to the next open month.';

  @override
  String get cstPerListTitle => 'Periods · reconciliation results';

  @override
  String get cstPerColMonth => 'Month';

  @override
  String get cstPerColStatus => 'Status';

  @override
  String get cstPerColHrqClosed => 'HRQ close received';

  @override
  String get cstPerColRecon => 'Reconciliation';

  @override
  String get cstPerColHrqMandays => 'HRQ man-days';

  @override
  String get cstPerColCstMandays => 'CST man-days';

  @override
  String get cstPerColDiff => 'Difference';

  @override
  String get cstPerColCloseReopen => 'Closed / reopened';

  @override
  String cstPerReconDetail(String ym) {
    return '$ym reconciliation details';
  }

  @override
  String get cstPerTime => 'Time';

  @override
  String get cstPerNoDiff => 'No differences';

  @override
  String get cstPerColProject => 'Project';

  @override
  String get cstPerColEngineer => 'Engineer';

  @override
  String get cstPerColGrade => 'Grade';

  @override
  String get cstPerColWork => 'Work type';

  @override
  String get cstPerNoRecon => 'No reconciliation results';

  @override
  String get cstLedTitle => 'Cost ledger · EVM';

  @override
  String get cstLedQuery => 'Search';

  @override
  String cstLedEvmTrend(String n) {
    return 'EVM trend (daily snapshots $n)';
  }

  @override
  String get cstLedNoSnapshots => 'No snapshots';

  @override
  String get cstLedYWon => 'KRW';

  @override
  String get cstLedPv => 'PV planned value';

  @override
  String get cstLedEv => 'EV earned value';

  @override
  String get cstLedAc => 'AC actual cost';

  @override
  String get cstLedYIndex => 'Index';

  @override
  String get cstLedLedgerTitle =>
      'Cost ledger (append-only · corrections = reversal + new line)';

  @override
  String get cstFxeSubcontract => 'Subcontract (local)';

  @override
  String get cstFxeTravel => 'Travel';

  @override
  String get cstFxeLodging => 'Lodging';

  @override
  String get cstFxeVehicle => 'Vehicle';

  @override
  String get cstFxeEquipUse => 'Equipment use';

  @override
  String get cstFxeMaterialTest => 'Material testing';

  @override
  String get cstFxeDrone => 'Drone';

  @override
  String get cstFxePrinting => 'Printing';

  @override
  String get cstFxeOther => 'Other';

  @override
  String cstRateCurOption(String code, String name, String digits) {
    return '$code · $name ($digits decimals)';
  }

  @override
  String get cstRateDialog =>
      'Enter FX rate (manual · finance/management support)';

  @override
  String get cstRateCurrency => 'Currency';

  @override
  String get cstRateDate => 'Rate date';

  @override
  String get cstRateKrwPerUnit => 'KRW per unit (up to 6 decimals)';

  @override
  String get cstRateKrwHint => 'e.g. 1390.25 · VND 0.054712';

  @override
  String get cstRateSource => 'Source';

  @override
  String get cstRateSourceHint =>
      'e.g. manual · synthetic rate sheet 2026-12-01 base rate';

  @override
  String get cstRateMemo => 'Memo';

  @override
  String get cstRateSubmit => 'Enter';

  @override
  String get cstRateNote =>
      'A saved rate cannot be edited. If it is wrong, enter a new value with the same currency · date (correction).';

  @override
  String get cstRateTitle => 'Multi-currency cost · FX rates';

  @override
  String get cstRateBanner =>
      'See contracts · costs of overseas projects (Timor-Leste USD · Vietnam VND · Kyrgyzstan KGS, etc.) both converted to KRW and in the original currency. FX rates are entered manually; no external API is called.';

  @override
  String get cstRateSectionTitle =>
      'FX rates (KRW per unit of foreign currency)';

  @override
  String get cstRateAll => 'All';

  @override
  String get cstRateEnterBtn => 'Enter FX rate';

  @override
  String get cstRateEmpty => 'No FX rates entered';

  @override
  String get cstRateColDate => 'Date';

  @override
  String get cstRateColKrwPerUnit => 'KRW/unit';

  @override
  String get cstRateColCorrection => 'Correction';

  @override
  String get cstRateSuperseded => 'Corrected';

  @override
  String get cstRateCorrectionRow => 'Correction row';

  @override
  String get cstRateColEntered => 'Entered';

  @override
  String get cstCurPickProject => 'Select a project';

  @override
  String get cstRevalDialog =>
      'Run FX translation gain/loss valuation (finance/management support)';

  @override
  String get cstRevalDate => 'Valuation date';

  @override
  String get cstRevalCurrency => 'Currency (blank = all)';

  @override
  String get cstRevalOnlyProject => 'Selected project only';

  @override
  String get cstRevalSubmit => 'Valuate';

  @override
  String get cstRevalNote =>
      'Records in the ledger the (unrealized) difference between the contract amount re-converted to KRW at the last rate on or before the valuation date and the KRW fixed at contract time. Each valuation date is recorded only once, and dates earlier than the previous valuation date are skipped. At month close, valuation runs automatically for the last day of that month.';

  @override
  String get cstRevalTitle =>
      'FX translation gain/loss (unrealized) valuations';

  @override
  String get cstRevalRun => 'Run valuation';

  @override
  String get cstRevalPickProject => 'Select a project to see its valuations';

  @override
  String get cstRevalEmpty => 'No valuations';

  @override
  String get cstRevalColContractOrig => 'Contract (original currency)';

  @override
  String get cstRevalColContractKrw => 'Contract KRW (fixed)';

  @override
  String get cstRevalColRate => 'Valuation rate';

  @override
  String get cstRevalColDiff => 'Cumulative translation difference';

  @override
  String get cstRevalColDelta => 'This change';

  @override
  String get cstRevalColTrigger => 'Trigger';

  @override
  String get cstRevalPeriodClose => 'Month close';

  @override
  String get cstRevalManual => 'Manual';

  @override
  String cstCurContractDialog(String rev) {
    return 'Set contract currency — execution budget Rev.$rev (draft only)';
  }

  @override
  String get cstCurAmount => 'Contract amount (original currency)';

  @override
  String get cstCurAmountHint => 'Up to the ISO 4217 decimal places';

  @override
  String get cstCurFxDate => 'FX reference date (foreign currency)';

  @override
  String get cstCurSet => 'Set';

  @override
  String get cstCurContractNote =>
      'For a foreign currency, the KRW contract amount is recalculated with the last rate on or before the reference date (rounded HALF_UP to the won once).';

  @override
  String cstCurContractSet(String orig, String krw) {
    return 'Contract $orig → $krw';
  }

  @override
  String get cstCurCostDialog =>
      'Post foreign-currency cost (finance/management support)';

  @override
  String get cstCurCostElement => 'Cost element';

  @override
  String get cstCurPostingDate => 'Posting date';

  @override
  String get cstCurOrigAmount => 'Original currency amount';

  @override
  String get cstCurOrigAmountHint =>
      'VND · JPY are integers; USD · KGS · EUR up to 2 decimals';

  @override
  String get cstCurCostFxDate => 'FX reference date (blank = posting date)';

  @override
  String get cstCurWbs => 'WBS code (optional)';

  @override
  String get cstCurPost => 'Post';

  @override
  String get cstCurCostNote =>
      'The ledger cannot be edited. If it is wrong, post a reversal.';

  @override
  String cstCurPosted(String orig, String krw) {
    return 'Posted $orig → $krw';
  }

  @override
  String get cstCurAlreadyPosted => 'Source already posted (idempotent)';

  @override
  String get cstCurBudgetTitle => 'Execution budget contract currency';

  @override
  String get cstCurPostBtn => 'Post foreign-currency cost';

  @override
  String get cstCurNoBudget => 'No execution budget revisions';

  @override
  String get cstCurColContractCurrency => 'Contract currency';

  @override
  String get cstCurColOrigContract => 'Contract (original)';

  @override
  String get cstCurColKrwContract => 'Contract (KRW)';

  @override
  String get cstCurColRate => 'FX rate';

  @override
  String cstCurViewTitle(String cur) {
    return 'Profitability · EVM — KRW and original currency ($cur)';
  }

  @override
  String cstCurBasis(String basis) {
    return 'Basis $basis';
  }

  @override
  String cstCurValRate(String rate, String date, String days) {
    return 'Valuation rate $rate ($date, $days days ago)';
  }

  @override
  String get cstCurColProfit => 'Profitability';

  @override
  String get cstCurKrwAtContract => 'Contract KRW (contract rate)';

  @override
  String get cstCurKrwAtValuation => 'Contract KRW (valuation rate)';

  @override
  String get cstCurTranslationDiff => 'Translation difference';

  @override
  String get cstCurRecorded => 'Recorded translation gain/loss (cumulative)';

  @override
  String get cstCurActualByCurrency => 'Actual cost by original currency';

  @override
  String get cstCurNoCost => 'No costs';

  @override
  String get cstCurColRows => 'Rows';

  @override
  String get cstCurNoEvm => 'No EVM (approved execution budget required)';

  @override
  String get cstRevalStPosted => 'Recorded';

  @override
  String get cstRevalStUnchanged => 'Already valued (same day)';

  @override
  String get cstRevalStSkippedEarlier =>
      'Skipped (earlier than the previous valuation date)';

  @override
  String get cstRevalStSkippedNoRate => 'Skipped (no FX rate)';

  @override
  String get cstRevalStNotForeign => 'Not a foreign-currency contract';

  @override
  String cstRevalSummary(
    String date,
    String posted,
    String same,
    String skipped,
  ) {
    return 'Valuation date $date — recorded $posted · already valued $same · skipped $skipped';
  }

  @override
  String cstMillionKrw(String amount) {
    return 'KRW ${amount}M';
  }

  @override
  String get fcdNoFilePicked =>
      'No file selected (Android upload comes in a later step — upload from the web)';

  @override
  String fcdUploaded(String file, String status, String rows, String errors) {
    return '$file — $status · rows $rows · errors $errors';
  }

  @override
  String get fcdRunQueue => 'Run review queue';

  @override
  String get fcdPeriodField => 'Period (yyyy-MM)';

  @override
  String get fcdPolicy => 'Policy';

  @override
  String get fcdPolicyMonthly => 'MONTHLY_BUDGET (20 per 1,000)';

  @override
  String get fcdPolicyThreshold => 'THRESHOLD (score 60+)';

  @override
  String get fcdKPer1000 => 'Override: count per 1,000 (blank = default)';

  @override
  String get fcdMinScore => 'Override: minimum score';

  @override
  String get fcdOverrideReason =>
      'Override reason (required if an override value is given)';

  @override
  String get fcdRun => 'Run';

  @override
  String fcdQueueResult(
    String period,
    String txns,
    String selected,
    String cases,
  ) {
    return 'Review queue $period: $selected of $txns transactions selected, $cases cases opened';
  }

  @override
  String get fcdCasesTitle => 'Corporate card review queue';

  @override
  String get fcdUploadStatement => 'Upload statement';

  @override
  String get fcdCases => 'Cases';

  @override
  String get fcdColNo => 'No.';

  @override
  String get fcdColStatus => 'Status';

  @override
  String get fcdColGrade => 'Grade';

  @override
  String get fcdColScore => 'Score';

  @override
  String get fcdColSubject => 'Subject';

  @override
  String get fcdColDue => 'Due';

  @override
  String get fcdColSample => 'Sample';

  @override
  String get fcdAuditSample => 'Audit sample';

  @override
  String fcdCaseTitle(String no) {
    return 'Case $no';
  }

  @override
  String get fcdOpenedReason => 'Opened reason';

  @override
  String get fcdOpenedAt => 'Opened';

  @override
  String get fcdSuspension => 'Suspension review';

  @override
  String get fcdYes => 'Yes';

  @override
  String get fcdNo => 'No';

  @override
  String get fcdLabel => 'Decision';

  @override
  String get fcdResolution => 'Decision reason';

  @override
  String fcdExplanationRequested(String to, String due) {
    return 'Explanation requested → $to (due $due)';
  }

  @override
  String get fcdRequestExplanation => 'Request explanation';

  @override
  String get fcdSubmitExplanation => 'Submit explanation';

  @override
  String get fcdExplanationSubmitted => 'Explanation submitted';

  @override
  String get fcdPurpose => 'Purpose';

  @override
  String get fcdPurposeBusiness => 'Business (BUSINESS)';

  @override
  String get fcdPurposeMeal => 'Team dinner · meals (MEAL)';

  @override
  String get fcdPurposeSupplies => 'Supplies purchase (SUPPLIES)';

  @override
  String get fcdPurposeOther => 'Other (OTHER)';

  @override
  String get fcdExplanationText => 'Explanation';

  @override
  String get fcdSubmit => 'Submit';

  @override
  String get fcdRequestSupplement => 'Request supplement';

  @override
  String get fcdSupplementRequested => 'Supplement requested';

  @override
  String get fcdEscalate => 'Escalate';

  @override
  String get fcdEscalated => 'Escalated';

  @override
  String get fcdAuditDecisionDialog => 'Audit decision';

  @override
  String get fcdReason => 'Reason';

  @override
  String get fcdRecoveryAmount => 'Recovery amount (for misuse)';

  @override
  String fcdDecided(String label, String status) {
    return 'Decision: $label ($status)';
  }

  @override
  String get fcdTxns => 'Transactions';

  @override
  String fcdRiskRules(String merchant) {
    return 'Detection rules (hits) — $merchant';
  }

  @override
  String get fcdColApprovedAt => 'Approved at';

  @override
  String get fcdColMerchant => 'Merchant';

  @override
  String get fcdColAmount => 'Amount';

  @override
  String get fcdColCard => 'Card';

  @override
  String get fcdColRiskScore => 'Risk score';

  @override
  String get fcdHistory => 'History';

  @override
  String get fcdColTime => 'Time';

  @override
  String get fcdColEvent => 'Event';

  @override
  String get fcdColActor => 'Handled by';

  @override
  String get fcdColNote => 'Note';

  @override
  String get fcdImportsTitle => 'Corporate card imports · duplicate check';

  @override
  String get fcdTabBatches => 'Import batches';

  @override
  String get fcdListCsv => 'List CSV';

  @override
  String fcdBatchTitle(String file) {
    return 'Batch $file';
  }

  @override
  String get fcdColFile => 'File';

  @override
  String get fcdColChannel => 'Channel';

  @override
  String get fcdColFormat => 'Format';

  @override
  String get fcdColEncoding => 'Encoding';

  @override
  String get fcdColRows => 'Rows';

  @override
  String get fcdColErrors => 'Errors';

  @override
  String get fcdColProfile => 'Profile';

  @override
  String get fcdColUploaded => 'Uploaded';

  @override
  String get fcdErrorsCsv => 'Error CSV';

  @override
  String fcdCommitted(String status) {
    return 'Committed — $status';
  }

  @override
  String get fcdCommit => 'Commit';

  @override
  String get fcdDiscarded => 'Discarded';

  @override
  String get fcdDiscard => 'Discard';

  @override
  String get fcdTabDedup => 'Duplicate check queue';

  @override
  String get fcdNoDedup => 'No duplicate candidates to check';

  @override
  String get fcdColExistingTxn => 'Existing transaction';

  @override
  String get fcdColNewTxn => 'Incoming transaction';

  @override
  String get fcdColFeatures => 'Feature scores';

  @override
  String get fcdColDecision => 'Decision';

  @override
  String get fcdColCreated => 'Created';

  @override
  String get fcdMerged => 'Merged as the same transaction';

  @override
  String get fcdMerge => 'Merge';

  @override
  String get fcdKeptSeparate => 'Kept as a separate transaction';

  @override
  String get fcdSeparate => 'Separate';

  @override
  String get fcdRulesetsTitle => 'Misuse detection rulesets';

  @override
  String get fcdDraftDialog => 'Register a new version draft (YAML)';

  @override
  String get fcdDraftSubmit => 'Register draft';

  @override
  String fcdDraftRegistered(String version, String rules) {
    return 'Draft $version — $rules rules';
  }

  @override
  String get fcdFourEyesBanner =>
      '4-eyes: the author cannot approve their own version (audit · executives approve).';

  @override
  String get fcdVersions => 'Versions';

  @override
  String get fcdColVersion => 'Version';

  @override
  String get fcdColName => 'Name';

  @override
  String get fcdColEffective => 'Effective';

  @override
  String get fcdColAuthor => 'Author';

  @override
  String get fcdColApprover => 'Approver';

  @override
  String get fcdColSource => 'Source';

  @override
  String fcdRulesetApproved(String version, String status) {
    return 'Approved $version → $status';
  }

  @override
  String get fcdFourEyesApprove => '4-eyes approve';

  @override
  String get fcdCardsTitle => 'Corporate cards';

  @override
  String get fcdCardsSection =>
      'Cards (only masked numbers are stored · shown)';

  @override
  String get fcdColCardCompany => 'Issuer';

  @override
  String get fcdColAlias => 'Alias';

  @override
  String get fcdColType => 'Type';

  @override
  String get fcdColHolder => 'Holder';

  @override
  String get fcdColDept => 'Department';

  @override
  String get fcdColLimitTxn => 'Per-transaction limit';

  @override
  String get fcdColLimitDaily => 'Daily limit';

  @override
  String get fcdColLimitMonthly => 'Monthly limit';

  @override
  String fcdDeactivationYes(String reason) {
    return 'Yes — $reason';
  }

  @override
  String get inboxSrcSalDiscount => 'Approve quote discount';

  @override
  String get inboxSrcCstBudget => 'Approve execution budget';

  @override
  String get inboxSrcCstRate => 'Approve standard labor rate';

  @override
  String get inboxSrcHrqTimesheet => 'Approve timesheets';

  @override
  String get inboxSrcQarAssignment => 'QAR review assignments';

  @override
  String get inboxSrcFcdRuleset => 'Approve detection ruleset (4-eyes)';

  @override
  String get inboxSrcFcdCase => 'Corporate card cases';

  @override
  String get inboxSrcAipPromotion => 'Approve AI model promotion';

  @override
  String get inboxSrcDem => 'Supervision corrections · revisions';

  @override
  String get inboxStepQaReview => 'QA review';

  @override
  String get inboxStepPeerReview => 'Peer review';

  @override
  String get inboxStepFinalApproval => 'Final approval';

  @override
  String get inboxKindDiscount => 'Discount approval';

  @override
  String inboxDiscountTitle(String estimate, String version, String rate) {
    return '$estimate v$version — approve $rate discount';
  }

  @override
  String inboxDiscountDetail(String opportunity, String limit) {
    return '$opportunity · limit $limit';
  }

  @override
  String get inboxKindBudget => 'Budget approval';

  @override
  String inboxBudgetTitle(String rev, String status) {
    return 'Execution budget Rev.$rev approval ($status)';
  }

  @override
  String inboxBudgetDetail(String bac, String margin) {
    return 'BAC KRW $bac · expected margin $margin%';
  }

  @override
  String get inboxKindRate => 'Rate approval';

  @override
  String inboxRateTitle(String kind, String code, String value) {
    return 'Approve $kind $code $value';
  }

  @override
  String get inboxKindTimesheet => 'Timesheet approval';

  @override
  String inboxTimesheetTitle(
    String empNo,
    String name,
    String week,
    String entries,
    String hours,
  ) {
    return '$empNo $name — $week $entries entries · $hours h';
  }

  @override
  String inboxTimesheetDetail(String project) {
    return 'Project $project (I am the manager)';
  }

  @override
  String inboxQarTitle(String type, String step, String round, String rev) {
    return '$type report $step (round $round · Rev.$rev)';
  }

  @override
  String inboxDue(String due) {
    return 'Due $due';
  }

  @override
  String get inboxKindRuleset => 'Ruleset approval';

  @override
  String inboxRulesetTitle(String version) {
    return 'Approve ruleset $version';
  }

  @override
  String inboxRulesetDetail(String date) {
    return 'Effective $date';
  }

  @override
  String get inboxKindExplain => 'Submit explanation';

  @override
  String get inboxKindJudge => 'Decision';

  @override
  String inboxCaseExplainTitle(String no) {
    return '$no explanation requested';
  }

  @override
  String inboxCaseJudgeTitle(String no) {
    return '$no awaiting decision';
  }

  @override
  String get inboxKindPromotion => 'Promotion approval';

  @override
  String inboxPromotionTitle(
    String name,
    String version,
    String to,
    String approver,
  ) {
    return '$name $version → $to approval ($approver)';
  }

  @override
  String get inboxKindAmend => 'Correction request';

  @override
  String inboxAmendTitle(String date, String n) {
    return 'Supervision log $date: $n correction requests';
  }

  @override
  String get inboxKindRevision => 'Revision approval';

  @override
  String inboxRevisionTitle(String doc, String rev) {
    return '$doc Rev.$rev internal review approval';
  }

  @override
  String get inboxTitle => 'My tasks';

  @override
  String get inboxRefresh => 'Refresh';

  @override
  String get inboxSources => 'Sources';

  @override
  String get inboxList => 'Task list';

  @override
  String get inboxEmpty => 'No tasks';

  @override
  String get inboxColModule => 'Module';

  @override
  String get inboxColKind => 'Kind';

  @override
  String get inboxColContent => 'Details';

  @override
  String get inboxColRequestedAt => 'Requested at';

  @override
  String get qarCatNumMismatch => 'Numeric mismatch (quantity table · body)';

  @override
  String get qarCatMissingEvidence => 'Missing evidence (grade basis etc.)';

  @override
  String get qarCatLogicGap => 'Logic gap';

  @override
  String get qarCatRiskyPhrase => 'Risky phrase';

  @override
  String get qarCatMissingSection => 'Missing section';

  @override
  String get qarSevCritical => 'Critical';

  @override
  String get qarSevMajor => 'Major';

  @override
  String get qarSevMinor => 'Minor';

  @override
  String get qarSevInfo => 'Info';

  @override
  String get qarStOpen => 'Undecided';

  @override
  String get qarStAdopted => 'Adopted (comment created)';

  @override
  String get qarStDismissed => 'Dismissed';

  @override
  String get qarDisFalsePositive => 'False positive';

  @override
  String get qarDisNotImportant => 'Not important';

  @override
  String get qarDisAlreadyFixed => 'Already fixed';

  @override
  String get qarJobQueued => 'Queued';

  @override
  String get qarJobRunning => 'Running';

  @override
  String get qarJobDone => 'Done';

  @override
  String get qarJobTimeout => 'Timed out';

  @override
  String get qarJobFailed => 'Failed';

  @override
  String get qarGuardNoCitation => 'No citation';

  @override
  String get qarGuardNoReportCitation => 'No report citation';

  @override
  String get qarGuardUnknownBlock => 'Cites a missing block';

  @override
  String get qarGuardUnknownAnchor => 'Block without anchor';

  @override
  String get qarGuardQuoteNotFound => 'Quote not in the source text';

  @override
  String get qarGuardDataMismatch => 'Evidence data value mismatch';

  @override
  String get qarGuardInsufficientEvidence =>
      'Numeric finding without a data citation';

  @override
  String get qarGuardInvalidCategory => 'Unknown category';

  @override
  String get qarGuardUnknownCitationKind => 'Unknown citation kind';

  @override
  String get qarUnknownSection => 'Unknown section';

  @override
  String qarCiteWhere(String section, String block) {
    return '$section · block $block';
  }

  @override
  String qarReportCitation(String where) {
    return 'Report citation — $where';
  }

  @override
  String get qarQuoteNotFound =>
      'The same text was not found in the source (whitespace · line break differences). Check the whole block.';

  @override
  String qarEvidenceData(String ref) {
    return 'Evidence data $ref';
  }

  @override
  String qarClaimedActual(String claimed, String actual) {
    return 'AI cited value $claimed · actual $actual';
  }

  @override
  String get qarValueMatch => 'Values match';

  @override
  String get qarValueDiffer => 'Values differ';

  @override
  String get qarAdoptDialog => 'Adopt AI finding — creates a QA comment';

  @override
  String get qarSeverity => 'Severity';

  @override
  String get qarAdopt => 'Adopt';

  @override
  String qarAdopted(String comment) {
    return 'Adopted — comment $comment created';
  }

  @override
  String get qarDismissDialog => 'Dismiss AI finding';

  @override
  String get qarDismissReason => 'Dismissal reason';

  @override
  String get qarDismiss => 'Dismiss';

  @override
  String get qarDismissedToast => 'Dismissed';

  @override
  String get qarNote => 'Action note';

  @override
  String get qarNoteHint => 'What was fixed · why it stays as is';

  @override
  String get qarNoteSaved => 'Action note saved';

  @override
  String qarReasonLine(String reason) {
    return 'Reason: $reason';
  }

  @override
  String qarModel(String model) {
    return 'Model $model';
  }

  @override
  String qarNotesCount(String n) {
    return 'Action notes: $n';
  }

  @override
  String get qarRerunDialog => 'Request AI re-review';

  @override
  String get qarRerunReason => 'Reason (what was fixed · why review again)';

  @override
  String get qarRequest => 'Request';

  @override
  String get qarRerunNote =>
      'Adds one more AI job to the same round. The review status (QA reviewing) does not change.';

  @override
  String qarRerunQueued(String job) {
    return 'Re-review requested — job $job queued';
  }

  @override
  String get qarAllDecisions => 'All decisions';

  @override
  String get qarNoFindings =>
      'No visible AI findings. Only findings that pass the citation check are shown.';

  @override
  String get qarNoFilterMatch => 'No findings match the filter.';

  @override
  String get qarColRule => 'Rule';

  @override
  String get qarColMessage => 'Message';

  @override
  String get qarColExpected => 'Expected';

  @override
  String get qarColActual => 'Actual';

  @override
  String get qarColWaiver => 'Waiver';

  @override
  String get qarJobsTitle => 'AI job history';

  @override
  String get qarNoJobs => 'No AI jobs';

  @override
  String get qarColRequestedAt => 'Requested';

  @override
  String get qarColMode => 'Mode';

  @override
  String get qarModeAuto => 'Automatic after submission';

  @override
  String get qarModeManual => 'Manual';

  @override
  String get qarColStatus => 'Status';

  @override
  String get qarColFindingCount => 'Findings';

  @override
  String get qarColRerunReason => 'Re-review reason';

  @override
  String get qarColFinished => 'Finished';

  @override
  String get qarColError => 'Error';

  @override
  String qarBoardTitle(String round) {
    return 'AI review results — round $round';
  }

  @override
  String get qarBtnRerun => 'Request re-review';

  @override
  String qarJobsProcessed(String processed, String skipped) {
    return 'AI jobs processed $processed (skip $skipped)';
  }

  @override
  String get qarBtnRunJobs => 'Run AI jobs';

  @override
  String qarAiSkipped(String reason) {
    return 'AI review not performed — $reason';
  }

  @override
  String get qarJobActive =>
      'An AI job is queued · running. Findings are added when it finishes.';

  @override
  String get qarPastRound =>
      'This is a past round. Decisions · re-reviews happen only in the current round.';

  @override
  String get qarKpiVisible => 'Visible findings';

  @override
  String get qarKpiAdopted => 'Adopted';

  @override
  String get qarKpiHidden => 'Rejected by citation check (hidden)';

  @override
  String qarHiddenReasons(String reasons) {
    return 'Rejection reasons: $reasons';
  }

  @override
  String get qarTabFindings => 'AI findings';

  @override
  String get qarRoundFound => 'Round found';

  @override
  String get qarResultsTitle => 'AI review results';

  @override
  String get qarMyAssignments => 'My QA assignments';

  @override
  String get qarNoAssignments => 'No assigned reviews';

  @override
  String get qarColStep => 'Step';

  @override
  String get qarColReportType => 'Report type';

  @override
  String get qarColReviewStatus => 'Review status';

  @override
  String get qarColRound => 'Round';

  @override
  String get qarColAssigned => 'Assigned';

  @override
  String get qarColDue => 'Due';

  @override
  String get rptNewReportDialog => 'New report (rpt:report:create)';

  @override
  String get rptTitle => 'Title';

  @override
  String get rptReportType => 'Report type';

  @override
  String get rptInspectionDate => 'Inspection date';

  @override
  String get rptReportLanguage => 'Report language';

  @override
  String get rptCreate => 'Create';

  @override
  String rptCreated(String rev) {
    return 'Report created — Rev.$rev';
  }

  @override
  String get rptPageTitle => 'Reports · QAR review';

  @override
  String get rptNewReport => 'New report';

  @override
  String get rptListTitle => 'Reports';

  @override
  String get rptType => 'Type';

  @override
  String get rptStatus => 'Status';

  @override
  String get rptTemplate => 'Template';

  @override
  String get rptRefresh => 'Refresh';

  @override
  String rptRevisionTitle(String rev) {
    return 'Revision Rev.$rev';
  }

  @override
  String get rptComputedGrade => 'Computed grade';

  @override
  String get rptFinalGrade => 'Final grade';

  @override
  String get rptScore => 'Score';

  @override
  String get rptPageCount => 'Pages';

  @override
  String rptFrozen(String defects, String blocking) {
    return 'Snapshot frozen — defects $defects · BLOCKING $blocking';
  }

  @override
  String get rptBtnFreeze => '① Freeze snapshot (synthetic defects)';

  @override
  String rptComposed(String grade, String score) {
    return 'Composed — computed grade $grade (score $score)';
  }

  @override
  String get rptBtnCompose => '② Compose · compute grade';

  @override
  String get rptDecideGradeDialog => 'Confirm final grade (PUT If-Match)';

  @override
  String get rptGradeReason =>
      'Reason (100+ characters if different from the computed grade)';

  @override
  String get rptConfirm => 'Confirm';

  @override
  String rptGradeDecided(String grade) {
    return 'Final grade $grade confirmed';
  }

  @override
  String get rptBtnDecideGrade => '③ Confirm final grade';

  @override
  String rptRendered(String converter, String pages) {
    return 'Rendered ($converter, $pages pages) → review requested (IN_REVIEW)';
  }

  @override
  String get rptBtnRender => '④ Render · request review';

  @override
  String rptPublished(String rev) {
    return 'Published — Rev.$rev PUBLISHED';
  }

  @override
  String get rptBtnPublish => 'Publish';

  @override
  String get rptDelivered => 'Delivery recorded';

  @override
  String get rptBtnDeliver => 'Confirm delivery';

  @override
  String get rptRevisionDetailLink => 'Revision details · files →';

  @override
  String get rptPublishNeedsQar =>
      'Publishing is possible only after QAR final approval (qar.review.approved).';

  @override
  String get rptRevisionHistory => 'Revision history';

  @override
  String get rptColPublished => 'Published';

  @override
  String get rptColDelivered => 'Delivered';

  @override
  String get rptQarTitle => 'QAR review';

  @override
  String get rptQarNone => 'No review yet. ';

  @override
  String get rptQarCreated => 'QAR review created — self-check (SELF_CHECK)';

  @override
  String get rptQarStart => 'Start QAR review';

  @override
  String rptQarRoundTitle(String round) {
    return 'QAR review — round $round';
  }

  @override
  String get rptQaAssignee => 'QA assignee';

  @override
  String get rptRejectSummary => 'Rejection summary';

  @override
  String rptSelfChecklistPassed(String n) {
    return 'Self-check checklist: $n items PASS';
  }

  @override
  String get rptBtnSelfChecklist => 'Self-check checklist PASS';

  @override
  String rptSubmitted(String status) {
    return 'Submitted → $status';
  }

  @override
  String get rptBtnSubmit => 'Submit';

  @override
  String rptAiJobsDone(String processed, String skipped, String timedOut) {
    return 'AI jobs processed $processed (skip $skipped, timeout $timedOut)';
  }

  @override
  String get rptBtnRunAiJobs => 'Run AI jobs (ai-jobs:run)';

  @override
  String rptQaChecklistPassed(String n) {
    return 'QA checklist: $n items PASS';
  }

  @override
  String get rptBtnQaChecklist => 'QA checklist PASS';

  @override
  String rptQaPassed(String status) {
    return 'QA passed → $status';
  }

  @override
  String get rptBtnQaPass => 'QA pass';

  @override
  String get rptReject => 'Reject';

  @override
  String rptRejected(String status) {
    return 'Rejected → $status';
  }

  @override
  String rptApproved(String status) {
    return 'Final approval → $status (qar.review.approved → RPT)';
  }

  @override
  String get rptBtnApprove => 'Final approval';

  @override
  String rptChecklistTitle(String template, String self, String qa) {
    return 'Checklist $template — unanswered: self $self · QA $qa';
  }

  @override
  String get rptColCategory => 'Category';

  @override
  String get rptColQuestion => 'Question';

  @override
  String get rptColCriticality => 'Criticality';

  @override
  String get rptColSelf => 'Self';

  @override
  String get rptBackToReport => '← Report';

  @override
  String get rptRevInfo => 'Revision info';

  @override
  String get rptContentHash => 'Content hash';

  @override
  String get rptSupersededBy => 'Superseded by';

  @override
  String get rptChangeNote => 'Change note';

  @override
  String get rptFileDownload => 'File downloads';

  @override
  String get rptHwpxReport => 'HWPX report';

  @override
  String rptDxfFloor(String building, String floor) {
    return 'DXF crack map $building $floor';
  }

  @override
  String rptGradeTreeTitle(String computed, String finalGrade) {
    return 'Grade tree (building → floor → member · evidence) — computed $computed · final $finalGrade';
  }

  @override
  String get rptColBuilding => 'Building';

  @override
  String get rptColFloor => 'Floor';

  @override
  String get rptColMember => 'Member';

  @override
  String get rptColCount => 'Count';

  @override
  String get rptColGrade => 'Grade';

  @override
  String get rptColWeight => 'Weight';

  @override
  String get rptColEvidence => 'Evidence';

  @override
  String get rptBodyTitle => 'Body (read-only block view)';

  @override
  String rptTableRows(String n) {
    return 'Table, $n rows';
  }

  @override
  String get rptData => '(data)';

  @override
  String get rptLocked => '(locked)';

  @override
  String get rptLangKo => 'Korean';

  @override
  String get rptLangRu => 'Русский (skeleton only)';

  @override
  String get rptGlsSource => 'Source language';

  @override
  String get rptGlsReviewed => 'Reviewed';

  @override
  String get rptGlsNeedsReview => 'Needs review';

  @override
  String get rptGlsSkeleton => 'Skeleton only (falls back to English)';

  @override
  String get rptLangPanelTitle => 'Report language · preview';

  @override
  String rptLangCurrent(String lang) {
    return 'Current $lang';
  }

  @override
  String rptGlossaryBadge(String version, String status) {
    return 'Glossary $version · $status';
  }

  @override
  String get rptLanguage => 'Language';

  @override
  String rptGlossaryOption(String lang, String name, String missing) {
    return '$lang · $name (missing keys $missing)';
  }

  @override
  String get rptPreview => 'Preview';

  @override
  String get rptLangEditTip =>
      'Only PM · ENG · ADMIN, in draft · frozen · composing (COMPOSING) state';

  @override
  String rptLangSet(String lang) {
    return 'Language set to $lang — render again';
  }

  @override
  String rptLangSetRecomposed(String lang) {
    return 'Language set to $lang · composed again — render again';
  }

  @override
  String get rptSetLanguage => 'Use this language';

  @override
  String get rptPreviewNeedsSnapshot =>
      'Preview is available after the snapshot is frozen.';

  @override
  String rptPreviewFailed(String error) {
    return 'Preview failed: $error';
  }

  @override
  String rptPreviewLang(String lang, String revLang) {
    return '$lang (revision $revLang)';
  }

  @override
  String get rptSource => 'Source';

  @override
  String get rptSourceStored => 'Stored body';

  @override
  String get rptSourceComposed =>
      'Preview composed in that language (not saved)';

  @override
  String get rptGlossary => 'Glossary';

  @override
  String rptGlossaryFallback(String fallback) {
    return 'fallback $fallback';
  }

  @override
  String get rptHwpxCheck => 'HWPX check';

  @override
  String rptHwpxPass(String paragraphs, String tables) {
    return 'Passed (paragraphs $paragraphs · tables $tables)';
  }

  @override
  String rptHwpxFail(String errors) {
    return 'Failed $errors';
  }

  @override
  String get rptGlossaryPageTitle => 'Report glossary (multilingual)';

  @override
  String get rptGlossaryBanner =>
      'Technical term translations change only through this glossary file (no machine translation API). Languages that need review are raised to REVIEWED after the responsible engineer checks them.';

  @override
  String get rptColName => 'Name';

  @override
  String get rptColVersion => 'Version';

  @override
  String get rptColReview => 'Review';

  @override
  String get rptColFallback => 'Fallback language';

  @override
  String get rptColMissingKeys => 'Missing keys';

  @override
  String get rptGlossaryCompare =>
      'Term comparison (sections · report types · defects · members · grades)';

  @override
  String get rptNoGlossary => 'No glossary';

  @override
  String get rptColKey => 'Key';

  @override
  String get errTusNoOffset => 'The Upload-Offset header is missing';

  @override
  String get navCstFxAccountMappings =>
      'FX gain/loss account mapping (Douzone)';

  @override
  String get cstFxaTitle => 'FX gain/loss account mapping (Douzone)';

  @override
  String get cstFxaRegisterBtn => 'Register mapping';

  @override
  String get cstFxaBanner =>
      'Links FX translation gain · FX translation loss (unrealized) to Douzone account codes. Finance enters the values and EXEC approves them. Rows not yet approved and rejected rows are not used in vouchers. The counter account (foreign-currency contract assets · receivables) is entered the same way — if any of the three is missing, the voucher only leaves a FAILED record (valuation · closing go ahead as usual).';

  @override
  String get cstFxaRegisterDialog =>
      'Register FX gain/loss account mapping (Finance/Management support)';

  @override
  String get cstFxaAccountRole => 'Account role';

  @override
  String get cstFxaEffectiveFrom => 'Effective from';

  @override
  String get cstFxaAccountCode => 'Douzone account code';

  @override
  String get cstFxaAccountCodeHint =>
      'Letters · digits · -, up to 20 characters';

  @override
  String get cstFxaAccountName => 'Account name';

  @override
  String get cstFxaCompanyCode => 'Company code (blank = default)';

  @override
  String get cstFxaCompanyCodeHint => 'Douzone company code';

  @override
  String get cstFxaSource => 'Source';

  @override
  String get cstFxaSourceHint =>
      'e.g. Douzone chart-of-accounts print date · who checked it';

  @override
  String get cstFxaNote => 'Memo';

  @override
  String get cstFxaRegisterSubmit => 'Register';

  @override
  String get cstFxaRegisterNote =>
      'A registered row is pending approval. It is used in vouchers only after EXEC approves it. The person who registered it cannot approve it (4-eyes).';

  @override
  String cstFxaRegistered(String role, String code) {
    return '$role $code registered — pending approval';
  }

  @override
  String cstFxaApproveConfirm(
    String role,
    String code,
    String name,
    String from,
  ) {
    return 'Approve $role → $code $name (effective $from).';
  }

  @override
  String get cstFxaApproveBtn => 'Approve';

  @override
  String get cstFxaApproved => 'Approved — verified';

  @override
  String cstFxaRejectDialog(String code, String name) {
    return 'Reject — $code $name';
  }

  @override
  String get cstFxaReason => 'Reason';

  @override
  String get cstFxaRejectBtn => 'Reject';

  @override
  String get cstFxaRejected => 'Rejected';

  @override
  String cstFxaEffectiveTitle(String company) {
    return 'Mappings in effect today (company $company)';
  }

  @override
  String cstFxaEffectiveValue(String code, String name, String from) {
    return '$code $name (effective $from)';
  }

  @override
  String get cstFxaEffectiveNone => 'None — vouchers cannot be created';

  @override
  String get cstFxaHistory => 'Mapping history';

  @override
  String get cstFxaStatus => 'Status';

  @override
  String get cstFxaAll => 'All';

  @override
  String get cstFxaEmpty =>
      'No mappings registered — finance must enter them before FX gain/loss vouchers can be created';

  @override
  String get cstFxaColCompany => 'Company';

  @override
  String get cstFxaColAccountCode => 'Account code';

  @override
  String get cstFxaColDecided => 'Decision';

  @override
  String get cstFxaYes => 'Yes';

  @override
  String get cstFxaNoWarn => 'No ⚠️';

  @override
  String get cstFxaRoleGain => 'FX translation gain';

  @override
  String get cstFxaRoleLoss => 'FX translation loss';

  @override
  String get cstFxaRoleCounterAsset =>
      'Counter account (foreign-currency contract assets · receivables)';

  @override
  String get cstFxaStPending => 'Pending approval';

  @override
  String get cstFxaStApproved => 'Approved';

  @override
  String get cstFxaStRejected => 'Rejected';

  @override
  String get cstFxaGateTitle => 'Cannot close — no month-end rate';

  @override
  String cstFxaGateBody(String date, String days) {
    return 'These foreign currencies have no rate within $days days of $date. Enter the rates and close again.';
  }

  @override
  String get cstFxaGateGo => 'Enter rates';

  @override
  String get cstFxaNoRateEntered => 'No rate entered';

  @override
  String cstFxaLastRate(String date, String days) {
    return 'last rate $date ($days days ago)';
  }

  @override
  String cstFxaMissingRateLine(String currency, String last, String projects) {
    return '$currency — $last · projects $projects';
  }

  @override
  String downloadSavedAt(String name, String bytes, String path) {
    return 'Saved $name ($bytes bytes) — $path';
  }

  @override
  String csvSavedAt(String filename, String rows, String path) {
    return 'Saved $filename ($rows rows) — $path';
  }

  @override
  String aiFacDupTitle(String count) {
    return '$count possible duplicate facilities (FAC-409-001)';
  }

  @override
  String aiFacDupCandidate(String name, String matchedBy) {
    return '$name — matched by $matchedBy';
  }

  @override
  String aiFacDupSimilarity(String pct) {
    return ' · name similarity $pct%';
  }

  @override
  String aiFacDupPnuDong(String name) {
    return '$name — exact PNU · building match (force registration not allowed)';
  }

  @override
  String get aiFacDupBlocked =>
      'A facility with the same PNU and building already exists, so it cannot be registered. Use the existing facility.';

  @override
  String get aiFacForceReason =>
      'Reason for forced registration (5+ characters)';

  @override
  String get aiFacForceSubmit => 'Register with reason';

  @override
  String get aiFacUseRestrictionBanner =>
      'Safety grade D or lower — use restriction recommended';

  @override
  String get aiFacMergedBanner =>
      'This record was merged into another facility (read-only).';

  @override
  String get aiDemDecisionNote => 'Decision note (required to reject)';

  @override
  String get aiDemRejectNeedsNote => 'Enter the decision note before rejecting';

  @override
  String get aiDemOwnRequest => 'Your own request — another person decides';

  @override
  String get aiDemOwnLog => 'Your own log — another person decides';

  @override
  String aiDemAutoResent(String count) {
    return 'Connected — resent $count pending supervision logs with the same clientOpId';
  }

  @override
  String get aiDemGapBanner =>
      'Supervisor gap — the chief supervisor\'s qualification has lapsed. Writing supervision logs is blocked until a new chief supervisor is assigned (DEM-409-006).';

  @override
  String aiDemCredWarnBanner(String count) {
    return '$count supervisors with expired or expiring qualifications — when they expire this package has a supervisor gap.';
  }

  @override
  String get aiDemCredExpired => 'Qualification expired';

  @override
  String aiDemCredExpiring(String days) {
    return 'Qualification expiring (D-$days)';
  }

  @override
  String get aiDemCredValid => 'Valid';

  @override
  String get aiDemCandidateTitle => 'HRQ qualification check before assignment';

  @override
  String get aiDemCandidateNone => 'No registered qualification';

  @override
  String get aiDemCandidateContinue => 'Assign anyway';

  @override
  String get aiDemAssignRefused => 'Supervisor assignment refused';

  @override
  String aiDemRefusedReasons(String reasons) {
    return 'Reasons: $reasons';
  }

  @override
  String get aiDemReasonNoQual => 'No valid supervision qualification';

  @override
  String get aiDemReasonTerminated => 'Employee has left';

  @override
  String aiDemFcBlocked(String docs) {
    return 'Cannot issue FOR_CONSTRUCTION — unresolved review comments: $docs. Close the comments before issuing.';
  }

  @override
  String aiDemFcDocItem(String docNo, String count) {
    return '$docNo ($count)';
  }

  @override
  String aiDemOpenCommentsRefused(String count) {
    return '[DEM-409-002] $count unresolved review comments — cannot issue FOR_CONSTRUCTION';
  }

  @override
  String get aiDemSupersededNoComment =>
      'New review comments cannot be added to a SUPERSEDED revision';

  @override
  String get aiAipAutoRefresh => 'Auto refresh every 5 s';

  @override
  String get aiAipNoTabs =>
      'None of your roles can view the AIP screen (EXEC · PM · ENG · QA · SYSADMIN · AUDITOR).';

  @override
  String get aiAipOtherStepSelf => 'You approved the other step — 4-eyes';

  @override
  String get aiFldColLockCheck => 'Lock check';

  @override
  String get aiFldLockedNote => 'Locked — changes need a PM reason';

  @override
  String get aiFldNoPermission => 'No permission to check';

  @override
  String get aiFldSetupRoleWarn =>
      'Only PM (assigned project) · ADMIN can set up rounds and zones — the server will refuse.';

  @override
  String get fcdAiUploadCommit => 'Upload · commit';

  @override
  String fcdAiUploadCommitted(String profile, String rows) {
    return 'Statement committed — $profile · $rows rows (scored automatically on commit)';
  }

  @override
  String fcdAiUploadNotValidated(String status, String warnings) {
    return 'Statement status $status: $warnings';
  }

  @override
  String get fcdAiOverrideReasonRequired =>
      'Enter the override reason (FCD-13).';

  @override
  String get fcdAiOverrideRange =>
      'Override range: k per 1,000 = 5–100 · min score 20–60';

  @override
  String get fcdAiOverrideAuditorOnly =>
      'Only AUDITOR can override the defaults (20 per 1,000 · min score).';

  @override
  String get fcdAiDedupFinOnly =>
      'Only FIN decides the duplicate check queue (fcd:dedup:decide).';

  @override
  String get fcdAiDedupOwn =>
      'Your own card transaction — another person decides (SoD)';

  @override
  String fcdAiDedupPending(String count) {
    return 'Duplicate checks pending: $count';
  }

  @override
  String get fcdAiSelfCase =>
      'You cannot decide your own case (server also returns 403 FCD-403-001).';

  @override
  String get fcdAiYamlOpen => 'Open YAML file';

  @override
  String get fcdAiYamlHint =>
      'The server validates the YAML (legal basis · weights · expression whitelist; FCD-422-004 on failure).';

  @override
  String get portalAiNoClientOrg =>
      'This account has no client organization (cid). Please select the user again.';

  @override
  String get portalAiSuperseded =>
      'A report replaced by a corrected version cannot be downloaded (PTL-409-001).';

  @override
  String get portalAiViewOnly => 'View only';

  @override
  String get salesAiKpiOpen => 'Open opportunities';

  @override
  String get salesAiKpiWeighted => 'Expected amount (weighted)';

  @override
  String get salesAiKpiWon => 'Won · contracted';

  @override
  String salesAiCount(String count) {
    return '$count';
  }

  @override
  String get salesAiDragHint =>
      'Long-press a card and drop it on another column, or use the stage buttons. Green border = allowed column, red = outside the transition table (the server decides).';

  @override
  String get salesAiRefused403 =>
      'This role cannot change the opportunity stage (server permission check).';

  @override
  String get salesAiRefused412 =>
      'Another user changed it first — the board was reloaded. Try again.';

  @override
  String get salesAiRefused409 =>
      'This move is not in the stage transition table.';

  @override
  String get salesAiBidApprove => 'Approve bid (EXEC)';

  @override
  String get salesAiAll => 'All';

  @override
  String get salesAiClosingWithin => 'Closing within (days)';

  @override
  String get salesAiMinPrice => 'Estimated price at least (KRW)';

  @override
  String get salesAiHideClosed => 'Hide superseded · cancelled';

  @override
  String salesAiNoticesShown(String shown, String total) {
    return 'Showing $shown / $total';
  }

  @override
  String get salesAiSelfApproveBlocked =>
      'You cannot approve an estimate you wrote (SoD, SAL-06) — another EXEC must approve.';

  @override
  String get salesAiApprovedReissue =>
      'Approved by EXEC — it becomes ISSUED when SALES issues it again.';

  @override
  String get salesAiWaitingExec =>
      'Discount over the limit — waiting for EXEC approval.';

  @override
  String aiEqpOverlapWarn(String list) {
    return 'This period already has reservations: $list — the server rejects overlaps.';
  }

  @override
  String get aiEqpSendAnyway => 'Send anyway';

  @override
  String aiEqpSwapTo(String code) {
    return 'Switch to $code';
  }

  @override
  String aiEqpCalendarTitle(String today, String days) {
    return 'Reservation calendar ($days days from $today)';
  }

  @override
  String get aiEqpCellPick => 'Tap to pick the reservation start / end';

  @override
  String get aiEqpCalendarHint =>
      'Tap two cells to pick a period (same equipment)';

  @override
  String aiEqpSelected(String code, String from, String to) {
    return 'Selected: $code $from ~ $to — prefilled in the reservation request';
  }

  @override
  String get aiEqpSelfApprove =>
      'Your own reservation must be approved by another PM · ADMIN (EQP-403-003).';

  @override
  String get aiEqpQrEngOnly =>
      'QR check-out · return is done on site by engineers (ENG).';

  @override
  String get aiEqpKpiCount => 'Equipment';

  @override
  String get aiEqpKpiExpired => 'Calibration expired';

  @override
  String get aiEqpKpiDueSoon => 'Calibration due in 60 days';

  @override
  String get aiEqpKpiNone => 'No calibration record';

  @override
  String aiEqpUnits(String n) {
    return '$n';
  }

  @override
  String get cstAiAll => 'All';

  @override
  String get cstAiPairsOnly => 'Correction pairs only';

  @override
  String cstAiLedgerCount(String rows, String all, String pairs, String sum) {
    return '$rows of $all rows · $pairs correction pairs · standard cost total $sum';
  }

  @override
  String get cstAiMaskedBanner =>
      'The actual cost column is hidden without the actual-rate permission (cst:cost-real:read — EXEC · ADMIN). Only standard cost is shown.';

  @override
  String get cstAiColPair => 'Correction pair';

  @override
  String get cstAiColSourceRef => 'Business idempotency key';

  @override
  String get aiHrqKpiEmployees => 'Employees';

  @override
  String get aiHrqKpiPending => 'Credentials pending';

  @override
  String get aiHrqKpiExpiring => 'Expiring within 90 days';

  @override
  String get aiHrqKpiExpired => 'Expired';

  @override
  String aiHrqPersons(String n) {
    return '$n';
  }

  @override
  String aiHrqCount(String n) {
    return '$n';
  }
}
