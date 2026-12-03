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
}
