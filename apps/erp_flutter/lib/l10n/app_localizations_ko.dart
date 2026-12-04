// ignore_for_file: deprecated_member_use

// ignore: unused_import
import 'package:intl/intl.dart' as intl;

import 'app_localizations.dart';

// ignore_for_file: type=lint

/// The translations for Korean (`ko`).
class AppLocalizationsKo extends AppLocalizations {
  AppLocalizationsKo([String locale = 'ko']) : super(locale);

  @override
  String get appTitle => '에이톰 ERP';

  @override
  String pageTitleWithMenu(String menu) {
    return '$menu — 에이톰 ERP';
  }

  @override
  String get authChecking => '인증 확인 중…';

  @override
  String get loginOidcRequired => 'Keycloak(OIDC) 로그인이 필요합니다.';

  @override
  String get loginPickDevUser => '사용자를 선택하세요(dev 헤더 인증).';

  @override
  String get loginButton => '로그인';

  @override
  String get logoutButton => '로그아웃';

  @override
  String get portalCustomerOnly => '고객 포털은 고객(CUSTOMER) 계정 전용입니다';

  @override
  String get pageNotFound => '페이지를 찾을 수 없습니다';

  @override
  String get devAuthBadge => 'DEV 헤더 인증';

  @override
  String get devAuthTooltip =>
      '개발 모드: X-Actor-Id · X-Roles(· X-Client-Org-Id) 헤더로 인증(local-noauth)';

  @override
  String get userPickerHint => '사용자 선택';

  @override
  String clientOrgNotFound(String clientName) {
    return '고객사 \"$clientName\" 를 찾지 못했습니다(dev 시드 확인)';
  }

  @override
  String get themeToggle => '테마 전환';

  @override
  String get languageMenu => '언어 선택';

  @override
  String get languageKo => '한국어';

  @override
  String get languageEn => 'English';

  @override
  String get languageVi => 'Tiếng Việt';

  @override
  String get skipToContent => '본문으로 건너뛰기';

  @override
  String get commonError => '오류';

  @override
  String get commonRetry => '다시 시도';

  @override
  String get commonDone => '완료';

  @override
  String get commonSave => '저장';

  @override
  String get commonCancel => '취소';

  @override
  String get commonOk => '확인';

  @override
  String get commonClose => '닫기';

  @override
  String formRequired(String label) {
    return '$label 을(를) 입력하세요';
  }

  @override
  String formNumber(String label) {
    return '$label 은(는) 숫자';
  }

  @override
  String get tableEmpty => '데이터가 없습니다';

  @override
  String get tableSearchHint => '검색(모든 칸)';

  @override
  String tableCount(int shown, int total) {
    return '$shown / $total건';
  }

  @override
  String get tableSelectColumn => '선택';

  @override
  String get tableActionsColumn => '동작';

  @override
  String tableColumnSemantics(String label) {
    return '$label 열';
  }

  @override
  String get tableSortNone => '정렬 안 됨';

  @override
  String get tableSortAsc => '오름차순 정렬됨';

  @override
  String get tableSortDesc => '내림차순 정렬됨';

  @override
  String get tableSortHint => '누르면 오름차순 → 내림차순 → 원래 순서';

  @override
  String csvSaved(String filename, int rows) {
    return '$filename $rows행 저장';
  }

  @override
  String get fileSaveUnsupported => '이 기기에서는 파일 저장 미지원 — web 에서 받으세요';

  @override
  String downloadSaved(String name, int bytes) {
    return '$name $bytes bytes 저장';
  }

  @override
  String downloadNotSaved(String name, int bytes) {
    return '$name $bytes bytes (이 기기에서는 저장 미지원 — web 에서 받으세요)';
  }

  @override
  String get projectPickerLabel => '프로젝트';

  @override
  String get roleGateThisScreen => '이 화면';

  @override
  String roleGateDenied(String what, String roles) {
    return '$what은(는) $roles 역할만 볼 수 있습니다';
  }

  @override
  String get chartLine => '꺾은선 차트';

  @override
  String chartXAxis(String first, String last, int count) {
    return '가로 축 $first ~ $last ($count개).';
  }

  @override
  String chartSeriesEmpty(String label) {
    return '$label: 값 없음.';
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
    return '$label: $count개, 처음 $first, 마지막 $last, 최소 $min, 최대 $max.';
  }

  @override
  String get errNetworkTitle => '서버에 연결할 수 없습니다';

  @override
  String get errNetworkDetail =>
      '백엔드에 연결하지 못했습니다. 서버가 실행 중인지, 네트워크가 되는지 확인하세요.';

  @override
  String get errStatus400 => '요청 값이 올바르지 않습니다';

  @override
  String get errStatus401 => '로그인이 필요합니다(인증 만료)';

  @override
  String get errStatus403 => '이 작업을 할 권한이 없습니다';

  @override
  String get errStatus404 => '대상을 찾을 수 없습니다';

  @override
  String get errStatus409 => '상태가 맞지 않거나 다른 사용자가 먼저 바꿨습니다. 새로 불러온 뒤 다시 하세요';

  @override
  String get errStatus412 => '버전(ETag)이 맞지 않습니다. 새로 불러온 뒤 다시 하세요';

  @override
  String get errStatus422 => '업무 규칙에 맞지 않습니다';

  @override
  String get errStatus428 => '버전(If-Match)이 필요합니다';

  @override
  String get errStatus429 => '요청이 너무 많습니다. 잠시 뒤 다시 하세요';

  @override
  String get errStatus5xx => '서버 오류입니다. 잠시 뒤 다시 하세요';

  @override
  String get errServerTextNote => '자세한 내용은 서버가 보낸 문구입니다';

  @override
  String get navGroupCommon => '공통';

  @override
  String get navGroupG1 => 'G1 현장·비전 AI';

  @override
  String get navGroupG2 => 'G2 진단 보고·표준';

  @override
  String get navGroupG3 => 'G3 재무·회계·감사';

  @override
  String get navGroupG4 => 'G4 영업·견적·고객';

  @override
  String get navGroupG5 => 'G5 인력·자원';

  @override
  String get navGroupG6 => 'G6 감리·해체';

  @override
  String get navHome => '대시보드';

  @override
  String get navInbox => '내 할 일';

  @override
  String get navProjects => '프로젝트';

  @override
  String get navAdminSalesGroup => '관리 › 영업팀장 그룹';

  @override
  String get navAdminQaReviewers => '관리 › QA 검토자';

  @override
  String get navAdminLaborRates => '관리 › 표준 노임 단가';

  @override
  String get navFld => '현장조사 (관리)';

  @override
  String get navFldField => '현장조사 기록 (오프라인)';

  @override
  String get navFldSetup => '조사 회차 · 구역 설정';

  @override
  String get navAip => 'AI Job · 모델 · 제안';

  @override
  String get navAipCrackReview => 'AI 균열 검토';

  @override
  String get navDefectTrend => '결함 진행 추적';

  @override
  String get navAipLabeling => '균열 라벨링 작업';

  @override
  String get navAipLabelReview => '라벨 검수 · 할당';

  @override
  String get navDrone => '드론 점검 · 비행계획';

  @override
  String get navFacBuildings => '시설물';

  @override
  String get navFacDues => '점검 도래';

  @override
  String get navReports => '보고서 · QAR 검토';

  @override
  String get navQarAiReview => 'AI 검토 결과 (QA)';

  @override
  String get navRptGlossary => '보고서 용어집 (다국어)';

  @override
  String get navFcdCases => '법인카드 검토 큐';

  @override
  String get navFcdImports => '법인카드 가져오기 · 중복';

  @override
  String get navFcdRulesets => '탐지 룰셋 (4-eyes)';

  @override
  String get navFcdCards => '법인카드 목록';

  @override
  String get navCstPeriods => '원가 회계기간 · 대사';

  @override
  String get navCstLedger => '원가 원장 · EVM';

  @override
  String get navCstFxRates => '다통화 원가 · 환율';

  @override
  String get navSalPipeline => '영업 파이프라인 · 공고';

  @override
  String get navSalEstimates => '영업기회 · 견적';

  @override
  String get navSalDueLeads => '점검 도래 자동 영업';

  @override
  String get navPortal => '고객 포털(고객 전용 /portal)';

  @override
  String get navHrqTimesheets => '타임시트';

  @override
  String get navHrqPeople => '인력 · 자격';

  @override
  String get navHrqCompliance => '등록요건 · 예측';

  @override
  String get navHrqMonthClose => 'HRQ 월 마감';

  @override
  String get navHrqStandardWorkplace => '표준사업장 고용 지표';

  @override
  String get navEqpEquipment => '장비 · 교정';

  @override
  String get navEqpReservations => '장비 예약 · 반출';

  @override
  String get navDem => '해체 · 감리';

  @override
  String get navDemLogs => '감리일지 작성 · 정정';

  @override
  String get ptlTitle => '고객 포털';

  @override
  String ptlTitleWithName(String name) {
    return '고객 포털 · $name';
  }

  @override
  String get ptlNavBuildings => '내 시설물';

  @override
  String get ptlNavReports => '납품 보고서';

  @override
  String get ptlNavRequests => '서비스 요청';

  @override
  String get ptlNavNotifications => '알림';

  @override
  String get ptlSectionBuildings => '시설물';

  @override
  String get ptlColBuilding => '건물';

  @override
  String get ptlColAddress => '주소';

  @override
  String get ptlColSafetyGrade => '안전등급';

  @override
  String get ptlColNextInspection => '다음 점검';

  @override
  String get ptlColStatus => '상태';

  @override
  String get ptlSectionSchedule => '점검 일정';

  @override
  String get ptlColInspectionType => '점검 종류';

  @override
  String get ptlColDueDate => '도래일';

  @override
  String get ptlReportsWatermark =>
      '내려받을 때마다 PDF 에 고객사 번호 · 시각 · 다운로드 번호가 찍힙니다(워터마크).';

  @override
  String get ptlSectionReports => '보고서';

  @override
  String get ptlColTitle => '제목';

  @override
  String get ptlColType => '종류';

  @override
  String get ptlColInspectionDate => '점검일';

  @override
  String get ptlColDelivered => '납품';

  @override
  String get ptlDownloadPdf => 'PDF 받기';

  @override
  String get ptlNewRequest => '새 요청';

  @override
  String get ptlFieldKind => '종류';

  @override
  String get ptlFieldFacility => '시설물';

  @override
  String get ptlFacilityNone => '(선택 안 함)';

  @override
  String get ptlFieldReason => '사유(긴급 점검)';

  @override
  String get ptlFieldDescription => '내용';

  @override
  String get ptlFieldContact => '담당자';

  @override
  String get ptlSubmitRequest => '요청';

  @override
  String ptlRequestAccepted(String kind, String status) {
    return '$kind 접수 — $status';
  }

  @override
  String get ptlSectionRequestHistory => '요청 내역';

  @override
  String get ptlColReceived => '접수';

  @override
  String get ptlColTime => '시각';

  @override
  String get ptlColCategory => '분류';

  @override
  String get ptlColRead => '읽음';

  @override
  String get ptlUnread => '안 읽음';

  @override
  String get ptlMarkRead => '읽음';

  @override
  String get ptlMarkedRead => '읽음';

  @override
  String get lblAdminSalesGroupSalesLead => '영업팀장(할인 한도 10%)';

  @override
  String get lblAdminRateStatusDraft => '승인 대기';

  @override
  String get lblAdminRateStatusApproved => '승인';

  @override
  String get lblAdminRateStatusRejected => '반려';

  @override
  String get lblAdminGradeJunior => '초급';

  @override
  String get lblAdminGradeInter => '중급';

  @override
  String get lblAdminGradeSenior => '고급';

  @override
  String get lblAdminGradeMaster => '특급';

  @override
  String get lblAipJobStatusQueued => '대기';

  @override
  String get lblAipJobStatusRunning => '실행 중';

  @override
  String get lblAipJobStatusSucceeded => '성공';

  @override
  String get lblAipJobStatusFailed => '실패(재시도 예정)';

  @override
  String get lblAipJobStatusDead => '중단(DEAD)';

  @override
  String get lblAipJobStatusPreempted => '선점됨';

  @override
  String get lblAipJobStatusCancelled => '취소';

  @override
  String get lblAipServiceCrackDetect => '균열 탐지';

  @override
  String get lblAipServiceCrackMeasure => '균열 측정';

  @override
  String get lblAipServiceReportDraft => '보고서 초안';

  @override
  String get lblAipServiceReportReview => 'QAR 검토';

  @override
  String get lblAipServiceKbSearch => '지식 검색';

  @override
  String get lblAipStageTrained => '학습 완료';

  @override
  String get lblAipStageEvaluated => '평가 완료';

  @override
  String get lblAipStageRejected => '게이트 탈락';

  @override
  String get lblAipStageShadow => 'Shadow';

  @override
  String get lblAipStageCanary => 'Canary';

  @override
  String get lblAipStageProduction => 'Production';

  @override
  String get lblAipStageRolledBack => '롤백';

  @override
  String get lblAipStageArchived => '보관';

  @override
  String get lblAipSuggStatusSuggested => '결정 대기';

  @override
  String get lblAipSuggStatusAccepted => '수락';

  @override
  String get lblAipSuggStatusModified => '수정 수락';

  @override
  String get lblAipSuggStatusRejected => '거절';

  @override
  String get lblAipSuggStatusExpired => '만료';

  @override
  String get lblAipRejectReasonsFalsePositive => '오탐(균열 아님)';

  @override
  String get lblAipRejectReasonsWrongType => '결함 유형 다름';

  @override
  String get lblAipRejectReasonsWidthOff => '폭 수치 틀림';

  @override
  String get lblAipRejectReasonsGeometryOff => '위치 · 형상 틀림';

  @override
  String get lblCoreProjectStatusPlanned => '계획';

  @override
  String get lblCoreProjectStatusInProgress => '진행';

  @override
  String get lblCoreProjectStatusFieldDone => '현장 완료';

  @override
  String get lblCoreProjectStatusReporting => '보고서 작성';

  @override
  String get lblCoreProjectStatusInReview => '검토';

  @override
  String get lblCoreProjectStatusDelivered => '납품';

  @override
  String get lblCoreProjectStatusClosed => '종료';

  @override
  String get lblCoreProjectStatusCancelled => '취소';

  @override
  String get lblCoreRoleInProjectResp => '책임';

  @override
  String get lblCoreRoleInProjectPart => '참여';

  @override
  String get lblCoreRoleInProjectQa => '품질';

  @override
  String get lblCoreRoleInProjectSupport => '지원';

  @override
  String get lblCorePeriodStatusOpen => '열림';

  @override
  String get lblCorePeriodStatusClosing => '마감 중';

  @override
  String get lblCorePeriodStatusClosed => '마감';

  @override
  String get lblCorePeriodStatusReopened => '재오픈';

  @override
  String get lblCoreCloseBlockerHrqMonthNotClosed =>
      'HRQ 월 마감 전(타임시트 인·일 확정 필요)';

  @override
  String get lblCoreCloseBlockerMandayNotReconciled => 'HRQ↔CST 인·일 대사 결과 없음';

  @override
  String get lblCoreCloseBlockerMandayReconciliationMismatch =>
      'HRQ↔CST 인·일 대사 불일치(MISMATCH)';

  @override
  String get lblCoreCorrectionRoleOriginal => '정정 전';

  @override
  String get lblCoreCorrectionRoleReversal => '역분개';

  @override
  String get lblCoreCorrectionRoleReplacement => '정정 후';

  @override
  String get lblDemPackageTypeDemPlan => '해체계획';

  @override
  String get lblDemPackageTypeDemSafety => '해체 안전';

  @override
  String get lblDemPackageTypeDemTemp => '가설';

  @override
  String get lblDemPackageTypeDemSupervision => '해체 감리';

  @override
  String get lblDemPackageTypeStrDesign => '구조 설계';

  @override
  String get lblDemPackageTypeStrReview => '구조 검토';

  @override
  String get lblDemPackageTypeStrSupervision => '구조 감리';

  @override
  String get lblDemPackageTypeVe => 'VE';

  @override
  String get lblDemProjectStatusDraft => '초안';

  @override
  String get lblDemProjectStatusPlanning => '계획';

  @override
  String get lblDemProjectStatusReviewing => '검토';

  @override
  String get lblDemProjectStatusPermitPending => '허가 대기';

  @override
  String get lblDemProjectStatusInProgress => '공사 중';

  @override
  String get lblDemProjectStatusSuspended => '중지';

  @override
  String get lblDemProjectStatusCompleting => '완료 신고';

  @override
  String get lblDemProjectStatusClosed => '종료';

  @override
  String get lblDemPhaseTemporary => '가설';

  @override
  String get lblDemPhaseAsbestosCheck => '석면 확인';

  @override
  String get lblDemPhaseUpperDemolition => '상부 해체';

  @override
  String get lblDemPhaseLowerDemolition => '하부 해체';

  @override
  String get lblDemPhaseDebrisOut => '잔재 반출';

  @override
  String get lblDemRevisionStatusWip => '작성 중';

  @override
  String get lblDemRevisionStatusInternalReview => '내부 검토';

  @override
  String get lblDemRevisionStatusApproved => '승인';

  @override
  String get lblDemRevisionStatusIssued => '발행';

  @override
  String get lblDemRevisionStatusSuperseded => '대체됨';

  @override
  String get lblDemPurposeForReview => '검토용';

  @override
  String get lblDemPurposeForApproval => '승인용';

  @override
  String get lblDemPurposeForConstruction => '시공용';

  @override
  String get lblDemCommentStatusOpen => '미결';

  @override
  String get lblDemCommentStatusResponded => '회신';

  @override
  String get lblDemCommentStatusAccepted => '수용';

  @override
  String get lblDemCommentStatusRejected => '재검토 요청';

  @override
  String get lblDemCommentStatusClosed => '종결';

  @override
  String get lblDemAmendableFieldsRemarks => '특기 사항';

  @override
  String get lblDemAmendableFieldsProgressPct => '공정률(%)';

  @override
  String get lblDemAmendableFieldsWorkersCount => '작업 인원';

  @override
  String get lblDemAmendableFieldsPhaseCode => '공정';

  @override
  String get lblDemAmendableFieldsWeather => '날씨';

  @override
  String get lblDemAmendableFieldsEquipment => '장비';

  @override
  String get lblDemAmendableFieldsChecklist => '점검표';

  @override
  String get lblDemAmendmentStatusApplied => '적용됨';

  @override
  String get lblDemAmendmentStatusPending => '승인 대기';

  @override
  String get lblDemAmendmentStatusRejected => '반려';

  @override
  String get lblDemAmendmentStatusApproved => '승인 · 적용';

  @override
  String get lblEqpEquipmentStatusRegistered => '등록(교정 전)';

  @override
  String get lblEqpEquipmentStatusAvailable => '사용 가능';

  @override
  String get lblEqpEquipmentStatusReserved => '예약됨';

  @override
  String get lblEqpEquipmentStatusCheckedOut => '반출 중';

  @override
  String get lblEqpEquipmentStatusCalDue => '교정 필요';

  @override
  String get lblEqpEquipmentStatusInCalibration => '교정 중';

  @override
  String get lblEqpEquipmentStatusBroken => '고장';

  @override
  String get lblEqpEquipmentStatusInRepair => '수리 중';

  @override
  String get lblEqpEquipmentStatusLost => '분실';

  @override
  String get lblEqpEquipmentStatusDisposed => '폐기';

  @override
  String get lblEqpCalStatusValid => '교정 유효';

  @override
  String get lblEqpCalStatusDueSoon => '교정 임박';

  @override
  String get lblEqpCalStatusExpired => '교정 만료';

  @override
  String get lblEqpCalStatusFailed => '교정 불합격';

  @override
  String get lblEqpCalStatusNone => '교정 이력 없음';

  @override
  String get lblEqpCalStatusNotRequired => '교정 불필요';

  @override
  String get lblEqpReservationStatusRequested => '승인 대기';

  @override
  String get lblEqpReservationStatusConfirmed => '확정';

  @override
  String get lblEqpReservationStatusRejected => '반려';

  @override
  String get lblEqpReservationStatusInUse => '사용 중';

  @override
  String get lblEqpReservationStatusCancelled => '취소';

  @override
  String get lblEqpReservationStatusExpired => '만료';

  @override
  String get lblEqpReservationStatusReturned => '반납';

  @override
  String get lblEqpReservationStatusOverdue => '반납 지연';

  @override
  String get lblFacBuildingStatusDraft => '초안(수기)';

  @override
  String get lblFacBuildingStatusVerified => '대장 확인';

  @override
  String get lblFacBuildingStatusClassified => '분류 확정';

  @override
  String get lblFacBuildingStatusActive => '운영';

  @override
  String get lblFacBuildingStatusReclassifyRequired => '재분류 필요';

  @override
  String get lblFacBuildingStatusMerged => '병합됨';

  @override
  String get lblFacBuildingStatusDemolished => '해체';

  @override
  String get lblFacBuildingStatusInactive => '비활성';

  @override
  String get lblFacDataSourceRegister => '건축물대장';

  @override
  String get lblFacDataSourceManual => '수기 입력';

  @override
  String get lblFacDataSourceMigration => '이관';

  @override
  String get lblFacLookupFailureAddressNotFound => '주소를 찾지 못했습니다';

  @override
  String get lblFacLookupFailureNotConfigured => '공공 API 미설정';

  @override
  String get lblFacLookupFailureApiError => '공공 API 오류';

  @override
  String get lblFacLookupFailureTimeout => '공공 API 시간 초과';

  @override
  String get lblFacLookupFailureHttp5xx => '공공 API 장애';

  @override
  String get lblFacLookupFailureQuotaExceeded => '공공 API 호출 한도 초과';

  @override
  String get lblFacInspectionTypeRegular => '정기안전점검';

  @override
  String get lblFacInspectionTypeDetailed => '정밀안전점검';

  @override
  String get lblFacInspectionTypePrecisionDiag => '정밀안전진단';

  @override
  String get lblFacInspectionTypeEmergency => '긴급안전점검';

  @override
  String get lblFacInspectionTypeBmaCheck => '건축물관리 점검';

  @override
  String get lblFacDueStatusScheduled => '예정';

  @override
  String get lblFacDueStatusApproaching180 => '180일 전';

  @override
  String get lblFacDueStatusApproaching90 => '90일 전';

  @override
  String get lblFacDueStatusApproaching30 => '30일 전';

  @override
  String get lblFacDueStatusOverdue => '기한 경과';

  @override
  String get lblFacDueStatusContracted => '계약됨';

  @override
  String get lblFcdGradeHigh => '고위험';

  @override
  String get lblFcdGradeExplain => '소명 필요';

  @override
  String get lblFcdGradeWatch => '관찰';

  @override
  String get lblFcdGradeNormal => '정상';

  @override
  String get lblFcdCaseStatusOpen => '열림';

  @override
  String get lblFcdCaseStatusExplanationRequested => '소명 요청';

  @override
  String get lblFcdCaseStatusOverdue => '기한 경과';

  @override
  String get lblFcdCaseStatusSubmitted => '소명 제출';

  @override
  String get lblFcdCaseStatusSupplementRequested => '보완 요청';

  @override
  String get lblFcdCaseStatusEscalated => '상향';

  @override
  String get lblFcdCaseStatusResolvedLegit => '판정: 정당';

  @override
  String get lblFcdCaseStatusResolvedMisuse => '판정: 부정';

  @override
  String get lblFcdCaseStatusRecovery => '환수';

  @override
  String get lblFcdCaseStatusClosed => '종결';

  @override
  String get lblFcdLabelLegit => '정당 사용';

  @override
  String get lblFcdLabelFalsePositive => '오탐';

  @override
  String get lblFcdLabelMinorViolation => '경미 위반';

  @override
  String get lblFcdLabelMisuse => '부정 사용';

  @override
  String get lblFcdBatchStatusUploaded => '업로드';

  @override
  String get lblFcdBatchStatusParsed => '파싱';

  @override
  String get lblFcdBatchStatusNeedsMapping => '매핑 필요';

  @override
  String get lblFcdBatchStatusValidated => '검증 완료(확정 전)';

  @override
  String get lblFcdBatchStatusCommitted => '확정';

  @override
  String get lblFcdBatchStatusDiscarded => '폐기';

  @override
  String get lblFcdBatchStatusRolledBack => '롤백';

  @override
  String get lblFcdBatchStatusPartiallyRolledBack => '부분 롤백';

  @override
  String get lblFcdBatchStatusFailed => '실패';

  @override
  String get lblFcdCardTypePersonalAssigned => '개인 지정';

  @override
  String get lblFcdCardTypeShared => '공용(대여)';

  @override
  String get lblFldSurveyTypeRegular => '정기점검';

  @override
  String get lblFldSurveyTypePreciseInspection => '정밀점검';

  @override
  String get lblFldSurveyTypePreciseDiagnosis => '정밀진단';

  @override
  String get lblFldSurveyTypeAdjacentPre => '인접 사전조사';

  @override
  String get lblFldSurveyTypeAdjacentPost => '인접 사후조사';

  @override
  String get lblFldSurveyTypeDemolition => '해체';

  @override
  String get lblFldZoneStatusNotStarted => '시작 전';

  @override
  String get lblFldZoneStatusInProgress => '조사 중';

  @override
  String get lblFldZoneStatusLocked => '잠금';

  @override
  String get lblFldLockIssueRequiredMissing => '필수 측정 누락';

  @override
  String get lblFldLockIssueOpenConflict => '미해결 충돌';

  @override
  String get lblFldLockIssueAiSuggestionPending => 'AI 제안 미결정';

  @override
  String get lblFldLockIssuePhotoRejected => '사진 검증 실패';

  @override
  String get lblFldResolutionKeepServer => '서버 값 유지';

  @override
  String get lblFldResolutionKeepClient => '기기 값 채택';

  @override
  String get lblFldResolutionMerge => '직접 값 입력(병합)';

  @override
  String get lblFldUploadStatePending => '업로드 대기';

  @override
  String get lblFldUploadStateUploading => '업로드 중';

  @override
  String get lblFldUploadStateVerified => '해시 검증 완료';

  @override
  String get lblFldUploadStateRejected => '검증 실패(재업로드)';

  @override
  String get lblHrqWorkTypeField => '현장';

  @override
  String get lblHrqWorkTypeOffice => '내근';

  @override
  String get lblHrqWorkTypeReport => '보고서';

  @override
  String get lblHrqWorkTypeTravel => '출장 이동';

  @override
  String get lblHrqWorkTypeReview => '검토';

  @override
  String get lblHrqWorkTypeLabeling => '라벨링';

  @override
  String get lblHrqTsStatusDraft => '임시저장';

  @override
  String get lblHrqTsStatusSubmitted => '제출';

  @override
  String get lblHrqTsStatusApproved => '승인';

  @override
  String get lblHrqTsStatusLocked => '마감';

  @override
  String get lblHrqTsStatusSuperseded => '정정됨';

  @override
  String get lblHrqCredStatusPending => '승인 대기';

  @override
  String get lblHrqCredStatusValid => '유효';

  @override
  String get lblHrqCredStatusExpiring => '만료 임박';

  @override
  String get lblHrqCredStatusExpired => '만료';

  @override
  String get lblHrqCredStatusRejected => '반려';

  @override
  String get lblHrqCredStatusSuperseded => '대체됨';

  @override
  String get lblHrqCredStatusRevoked => '취소';

  @override
  String get lblHrqGradeJunior => '초급';

  @override
  String get lblHrqGradeInter => '중급';

  @override
  String get lblHrqGradeSenior => '고급';

  @override
  String get lblHrqGradeMaster => '특급';

  @override
  String get lblPtlKindQuote => '견적 요청';

  @override
  String get lblPtlKindEmergency => '긴급 점검';

  @override
  String get lblPtlKindReinspection => '재점검';

  @override
  String get lblPtlKindVerifyRepair => '보수 확인';

  @override
  String get lblPtlReasonEarthquake => '지진';

  @override
  String get lblPtlReasonFire => '화재';

  @override
  String get lblPtlReasonCrackGrowth => '균열 진행';

  @override
  String get lblPtlReasonLeak => '누수';

  @override
  String get lblPtlReasonOther => '기타';

  @override
  String get lblRptReportTypeRtReg => '정기안전점검';

  @override
  String get lblRptReportTypeRtPrc => '정밀안전점검';

  @override
  String get lblRptReportTypeRtPsd => '정밀안전진단';

  @override
  String get lblRptReportTypeRtEmg => '긴급안전점검';

  @override
  String get lblRptReportTypeRtBld => '건축물 점검';

  @override
  String get lblRptReportTypeRtSei => '내진성능평가';

  @override
  String get lblRptReportTypeRtAdjPre => '인접 사전조사';

  @override
  String get lblRptReportTypeRtAdjPost => '인접 사후조사';

  @override
  String get lblRptReportTypeRtDem => '해체 감리';

  @override
  String get lblRptIndicatorCrackWidthMm => '균열 최대폭';

  @override
  String get lblRptIndicatorSpallM2PerMember => '박리 · 박락 면적(부재당)';

  @override
  String get lblRptIndicatorRebarExposureRatio => '철근 노출 비율';

  @override
  String get lblSalStageLead => '리드';

  @override
  String get lblSalStageQualifying => '검토';

  @override
  String get lblSalStageProposing => '제안';

  @override
  String get lblSalStageNegotiating => '협상';

  @override
  String get lblSalStageBidding => '입찰 준비';

  @override
  String get lblSalStageBidApproved => '입찰 승인';

  @override
  String get lblSalStageSubmitted => '제출';

  @override
  String get lblSalStageWon => '수주';

  @override
  String get lblSalStageLost => '실주';

  @override
  String get lblSalStageDropped => '중단';

  @override
  String get lblSalStageContracted => '계약';

  @override
  String get lblSalEstimateStatusDraft => '작성 중';

  @override
  String get lblSalEstimateStatusPendingApproval => '할인 승인 대기';

  @override
  String get lblSalEstimateStatusIssued => '발행';

  @override
  String get lblSalEstimateStatusSent => '송부';

  @override
  String get lblSalEstimateStatusAccepted => '수락';

  @override
  String get lblSalEstimateStatusRejected => '거절';

  @override
  String get lblSalEstimateStatusSuperseded => '대체됨';

  @override
  String get lblSalEstimateStatusExpired => '만료';

  @override
  String get lblSalLostReasonPrice => '가격';

  @override
  String get lblSalLostReasonPerformance => '실적';

  @override
  String get lblSalLostReasonStaff => '인력';

  @override
  String get lblSalLostReasonSchedule => '일정';

  @override
  String get lblSalLostReasonCompetitor => '경쟁사';

  @override
  String get lblSalLostReasonOther => '기타';

  @override
  String get lblSalNoticeStatusNew => '신규';

  @override
  String get lblSalNoticeStatusWatching => '관심';

  @override
  String get lblSalNoticeStatusIgnored => '제외';

  @override
  String get lblSalNoticeStatusConverted => '기회 전환';

  @override
  String get lblSalNoticeStatusSuperseded => '정정됨(이전 차수)';

  @override
  String get lblSalNoticeStatusCancelled => '취소';

  @override
  String get lblSalCapabilitySimilarPerformance => '유사 용역 실적(5년)';

  @override
  String get lblSalCapabilityEngineers => '기술자 보유';

  @override
  String get lblSalCapabilityCredit => '신용 등급';

  @override
  String get lblSalCapabilityBonusDisabledStd => '가점 — 장애인 표준사업장';

  @override
  String get lblAuthRoleExec => '임원';

  @override
  String get lblAuthRoleSales => '영업';

  @override
  String get lblAuthRolePm => '책임기술자';

  @override
  String get lblAuthRoleEng => '참여기술자';

  @override
  String get lblAuthRoleQa => '품질검토자';

  @override
  String get lblAuthRoleAdmin => '경영지원';

  @override
  String get lblAuthRoleLabeler => '라벨러';

  @override
  String get lblAuthRoleCustomer => '고객';

  @override
  String get lblAuthRoleSysadmin => '시스템 관리자';

  @override
  String get lblAuthRoleEmployee => '직원';

  @override
  String get lblAuthRoleFin => '재무';

  @override
  String get lblAuthRoleAuditor => '감사';

  @override
  String get lblRptRevStepsDraft => '초안';

  @override
  String get lblRptRevStepsSnapshotFrozen => '스냅샷 동결';

  @override
  String get lblRptRevStepsComposing => '작성';

  @override
  String get lblRptRevStepsInReview => 'QAR 검토';

  @override
  String get lblRptRevStepsApproved => '승인';

  @override
  String get lblRptRevStepsPublished => '발행';

  @override
  String get lblRptRevStepsDelivered => '납품';

  @override
  String get lblQarReviewStepsSelfCheck => '자체검토';

  @override
  String get lblQarReviewStepsSubmitted => '제출';

  @override
  String get lblQarReviewStepsAiReviewing => 'AI 검토';

  @override
  String get lblQarReviewStepsQaReviewing => 'QA 검토';

  @override
  String get lblQarReviewStepsPendingApproval => '책임기술자 승인';

  @override
  String get lblQarReviewStepsApproved => '승인';

  @override
  String get lblFldDefectTypesCrk => '균열 (width_mm · length_m)';

  @override
  String get lblFldDefectTypesSpl => '박리 (area_m2)';

  @override
  String get lblFldDefectTypesSpa => '박락 (area_m2)';

  @override
  String get lblFldDefectTypesRbx => '철근 노출 (length_m)';

  @override
  String get lblFldDefectTypesCor => '부식 (area_m2)';

  @override
  String get lblFldDefectTypesEff => '백태 (area_m2)';

  @override
  String get lblFldDefectTypesLek => '누수 (area_m2)';

  @override
  String get lblFldDefectTypesHcb => '재료분리 (area_m2)';

  @override
  String get lblFldDefectTypesDef => '처짐 (deflection_mm)';

  @override
  String get lblFldDefectTypesTlt => '기울기 (tilt_permil)';

  @override
  String get lblFldDefectTypesDmg => '파손 (area_m2 또는 count)';

  @override
  String get lblFldDefectTypesFin => '마감재 (area_m2)';

  @override
  String get navCstReceivables => '미수 현황 · 통장 대사';

  @override
  String get navCstDunning => '독촉 통지 (4-eyes)';

  @override
  String get cstAgingA => 'A 0~30일';

  @override
  String get cstAgingB => 'B 31~60일';

  @override
  String get cstAgingC => 'C 61~90일';

  @override
  String get cstAgingD => 'D 91~180일';

  @override
  String get cstAgingE => 'E 181일 이상';

  @override
  String cstEok(String amount) {
    return '$amount억 원';
  }

  @override
  String get cstAsOf => '기준일';

  @override
  String get cstApply => '조회';

  @override
  String get cstCsvExport => 'CSV 받기';

  @override
  String cstConflictReloaded(String detail) {
    return '다른 사람이 먼저 처리했습니다 — 목록을 다시 읽었습니다. ($detail)';
  }

  @override
  String get cstRcvTitle => '미수 현황 · 통장 대사 (CST)';

  @override
  String get cstRcvWhat => '미수 현황';

  @override
  String cstRcvBanner(String asOf) {
    return '기준일 $asOf 기준입니다. 기준일 뒤에 들어온 입금은 세지 않습니다. 구간: A 0~30 · B 31~60 · C 61~90 · D 91~180 · E 181일 이상(D · E 는 독촉 대상).';
  }

  @override
  String get cstRcvAgingTitle => '미수 aging (발행 뒤 지난 날수)';

  @override
  String get cstRcvKpiTotal => '미수 합계';

  @override
  String get cstRcvKpiOverdue => '90일 초과(D·E) — 독촉 대상';

  @override
  String get cstRcvKpiCount => '청구 건수';

  @override
  String get cstColBucket => '구간';

  @override
  String get cstColCount => '건수';

  @override
  String get cstColOpenKrw => '미수 (원)';

  @override
  String get cstColBar => '막대';

  @override
  String cstRcvOpenTitle(String count) {
    return '청구서 미수 목록 ($count건)';
  }

  @override
  String get cstColClient => '발주처';

  @override
  String get cstColInvoiceNo => '청구 번호';

  @override
  String get cstColIssueDate => '발행일';

  @override
  String get cstColTotal => '합계';

  @override
  String get cstColAllocated => '받은 돈';

  @override
  String get cstColOpen => '미수';

  @override
  String get cstColAge => '경과일';

  @override
  String get cstRcvCandTitle => '통장 입금 ↔ 청구 짝 후보 (점수 = 금액 50 + 이름 30 + 날짜 20)';

  @override
  String get cstRcvMinScore => '최소 점수';

  @override
  String get cstRcvCandEmpty => '후보가 없습니다 — 남은 입금이 없거나 점수가 기준보다 낮습니다.';

  @override
  String get cstColScore => '점수';

  @override
  String get cstColClientInvoice => '발주처 · 청구';

  @override
  String get cstColPayer => '입금(거래내용)';

  @override
  String get cstColValueDate => '입금일';

  @override
  String get cstColRemaining => '입금 잔액';

  @override
  String cstRcvScoreTip(String amount, String name, String date) {
    return '금액 $amount + 이름 $name + 날짜 $date';
  }

  @override
  String get cstRcvPropose => '제안';

  @override
  String cstRcvProposed(String score) {
    return '제안 등록 — 점수 $score. 다른 사람(경영지원 · 임원)이 확정합니다.';
  }

  @override
  String cstRcvPendingTitle(String count) {
    return '확정 대기 제안 ($count건) — 제안한 사람은 목록에서 빠집니다';
  }

  @override
  String get cstRcvPendingEmpty => '확정할 제안이 없습니다.';

  @override
  String get cstColAllocAmount => '배분 금액';

  @override
  String get cstRcvConfirm => '확정';

  @override
  String get cstRcvReject => '반려';

  @override
  String get cstRcvRejectReason => '반려 사유';

  @override
  String get cstRcvConfirmed => '배분 확정 — 미수가 줄었습니다';

  @override
  String get cstRcvRejected => '반려했습니다';

  @override
  String get cstUpTitle => '통장 명세 올리기 (CSV · XLSX)';

  @override
  String get cstUpNote =>
      '계좌 별칭만 적습니다(계좌번호 원문은 받지 않습니다). 같은 파일을 다시 올려도 줄은 한 번만 저장됩니다. 입금 줄은 미수와 짝을 맞추는 후보가 되고, 출금 줄은 아래 \"통장 출금 계정 확정\" 에 들어갑니다.';

  @override
  String get cstUpAccount => '계좌 별칭';

  @override
  String get cstUpAccountHint => '예: IBK-운영';

  @override
  String get cstUpPick => '파일 고르기';

  @override
  String get cstUpPickUnsupported =>
      '이 기기에서는 파일 고르기를 아직 지원하지 않습니다 — web 에서 올리세요.';

  @override
  String get cstUpAccountRequired => '계좌 별칭을 먼저 적으세요';

  @override
  String get cstUpTooBig => '50 MB 를 넘는 파일은 올릴 수 없습니다';

  @override
  String cstUpPreviewTitle(String name, String size, String account) {
    return '미리보기 — $name · $size · 계좌 $account';
  }

  @override
  String cstUpPreviewCsv(String rows) {
    return 'CSV 처음 $rows줄입니다. 아직 서버에 보내지 않았습니다. 확정을 눌러야 저장됩니다.';
  }

  @override
  String get cstUpPreviewXlsx =>
      'XLSX 는 서버가 읽습니다 — 미리보기는 파일 이름과 크기만 보입니다. 확정을 눌러야 저장됩니다.';

  @override
  String get cstUpPreviewNotUtf8 =>
      'UTF-8 로 읽지 못했습니다(EUC-KR 일 수 있음). 서버가 인코딩을 판별합니다.';

  @override
  String get cstUpConfirm => '확정 — 올리기';

  @override
  String get cstUpDiscard => '다시 고르기';

  @override
  String cstUpDone(String lines, String registered, String replayed) {
    return '명세 $lines줄 저장 · 입금 $registered건 등록 (다시 올린 줄 $replayed건)';
  }

  @override
  String get cstUpRows => '읽은 줄';

  @override
  String get cstUpInflow => '입금 줄 · 등록';

  @override
  String get cstUpOutflow => '출금 줄';

  @override
  String get cstUpAuto => '자동 확정(대체)';

  @override
  String get cstUpNeedsReview => '사람 확인 필요';

  @override
  String cstUpMeta(
    String kind,
    String encoding,
    String header,
    String replayed,
    String skipped,
  ) {
    return '형식 $kind · 인코딩 $encoding · 머리글 $header행 · 다시 올린 줄 $replayed건 · 건너뛴 줄 $skipped건';
  }

  @override
  String cstUpMismatch(String count, String rows) {
    return '잔액이 맞지 않는 줄 $count개 (줄 번호 $rows). 명세서가 역순이거나 중간 줄이 빠졌을 수 있습니다. 저장은 되었습니다.';
  }

  @override
  String get cstBlTitle => '통장 출금 계정 확정';

  @override
  String get cstBlNote =>
      '규칙이 제안한 계정을 사람이 확정합니다. \'대체\'(자기 계좌 간 이동)는 이미 자동 확정되어 여기 없습니다. 확정한 줄을 바꾸려면 사유가 필요합니다.';

  @override
  String get cstBlFrom => '시작일';

  @override
  String get cstBlOnlyOpen => '미확정만';

  @override
  String cstBlSummary(String count, String amount) {
    return '$count줄 · $amount';
  }

  @override
  String get cstBlEmpty => '해당 기간에 보여줄 출금 줄이 없습니다.';

  @override
  String get cstColTxDate => '거래일';

  @override
  String get cstColAccount => '계좌';

  @override
  String get cstColMemo => '거래내용';

  @override
  String get cstColOutflow => '출금(원)';

  @override
  String get cstColSuggested => '제안 계정';

  @override
  String get cstColConfirmedAcct => '확정 계정';

  @override
  String get cstBlNoSuggestion => '제안 없음';

  @override
  String get cstBlUnconfirmed => '미확정';

  @override
  String get cstBlPickAcct => '계정';

  @override
  String cstBlConfirmed(String acct) {
    return '\'$acct\' 로 확정';
  }

  @override
  String get cstBlChange => '바꾸기';

  @override
  String cstBlForceTitle(String memo) {
    return '이미 확정된 줄 바꾸기 — $memo';
  }

  @override
  String cstBlForceNote(String acct) {
    return '이미 \'$acct\' 로 확정된 줄입니다. 바꾸려면 사유를 적고 다시 확정합니다(감사 기록에 남습니다).';
  }

  @override
  String get cstBlForceReason => '사유';

  @override
  String get cstBlForceSubmit => '사유와 함께 재확정';

  @override
  String get cstDunTitle => '독촉 통지 (CST · 4-eyes)';

  @override
  String get cstDunWhat => '독촉 통지';

  @override
  String get cstDunBanner =>
      '단계: L0 31일 이상 알림 · L1 61일 이상 담당자 안내 · L2 91일 이상 공문(임원 결재). 초안은 재무가 만들고, 결재는 초안을 만든 사람과 다른 임원 · 경영지원이 합니다. 자동 발송은 없습니다. 보낸 뒤 \"보냄\" 으로 기록합니다.';

  @override
  String get cstDunL0 => 'L0 알림(31일+)';

  @override
  String get cstDunL1 => 'L1 담당자 안내(61일+)';

  @override
  String get cstDunL2 => 'L2 공문(91일+, 임원 결재)';

  @override
  String get cstDunDraft => '초안';

  @override
  String get cstDunApproved => '결재됨';

  @override
  String get cstDunSent => '보냄';

  @override
  String get cstDunCancelled => '취소(입금 완료)';

  @override
  String get cstDunKpiDraft => '초안(결재 대기)';

  @override
  String get cstDunKpiApproved => '결재됨(보낼 것)';

  @override
  String cstDunKpiValue(String count, String amount) {
    return '$count건 · $amount원';
  }

  @override
  String get cstDunStatus => '상태';

  @override
  String get cstDunLevel => '단계';

  @override
  String get cstDunAll => '전체';

  @override
  String get cstDunRun => '초안 만들기(기준일 기준)';

  @override
  String cstDunRunDone(
    String asOf,
    String created,
    String cancelled,
    String skipped,
  ) {
    return '기준일 $asOf: 초안 $created건 생성 · 취소 $cancelled건 · 보류로 건너뜀 $skipped건';
  }

  @override
  String get cstDunListTitle => '통지 목록';

  @override
  String get cstDunEmpty =>
      '통지가 없습니다. 재무가 \"초안 만들기\" 를 누르면 기준일에 31일 넘은 미수마다 초안이 생깁니다.';

  @override
  String get cstDunColAge => '경과(일)';

  @override
  String get cstDunColOpen => '미수(원)';

  @override
  String get cstDunBody => '본문';

  @override
  String get cstDunApprove => '결재';

  @override
  String get cstDunOwnDraft => '본인 초안';

  @override
  String get cstDunMarkSent => '보냄 기록';

  @override
  String get cstDunHold => '보류';

  @override
  String get cstDunApprovedMsg => '결재 완료 — 보낼 수 있습니다';

  @override
  String get cstDunSentMsg => '보냄으로 기록';

  @override
  String cstDunHoldTitle(String client, String invoice) {
    return '독촉 보류 — $client · $invoice';
  }

  @override
  String get cstDunHoldNote =>
      '분쟁 · 하자 협의 등 사유를 적습니다. 보류 중에는 이 청구에 새 초안을 만들지 않습니다. 해제도 기록됩니다.';

  @override
  String get cstDunHoldReason => '보류 사유';

  @override
  String get cstDunHoldSubmit => '보류 확정';

  @override
  String get cstDunHeldMsg => '독촉 보류 — 새 초안을 만들지 않습니다';

  @override
  String cstDunBodyMeta(String created, String approved, String sent) {
    return '만든 때 $created · 결재 $approved · 보낸 때 $sent';
  }

  @override
  String get cstDunYes => '있음';

  @override
  String get cstDunNo => '없음';

  @override
  String get rptQarAiReviewButton => 'AI 검토 결과';

  @override
  String get trendSuccProgressed => '진전';

  @override
  String get trendSuccUnchanged => '동일';

  @override
  String get trendSuccRepaired => '보수';

  @override
  String get trendSuccDisappeared => '미발견';

  @override
  String get trendSuccInaccessible => '접근 불가';

  @override
  String get trendSuccRecurred => '보수 후 재발(이전 값 · 설계 5종 밖)';

  @override
  String get trendCarryRepaired => '보수되어 없음';

  @override
  String get trendAssessProgressing => '진행 중';

  @override
  String get trendAssessStable => '변화 작음';

  @override
  String get trendAssessRepaired => '보수됨';

  @override
  String get trendAssessInsufficient => '관측 부족';

  @override
  String get trendLevelStrong => '강';

  @override
  String get trendLevelCandidate => '후보';

  @override
  String get trendLevelWeak => '약';

  @override
  String get trendUnitMmPerYear => 'mm/년';

  @override
  String get trendEvidenceInsufficient =>
      '이전 회차와 연결된 관측이 없어 진행성을 판단할 근거가 부족합니다.';

  @override
  String get trendNotMeasured => '미측정';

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
    return '$from ~ $to ($count회 관측) 균열폭 $widthFrom → $widthTo ($widthRate), 길이 $lengthFrom → $lengthTo ($lengthRate) — 판단: $assessment.';
  }

  @override
  String get trendTitle => '결함 진행 추적';

  @override
  String get trendIntro =>
      '같은 균열을 점검 회차마다 이어(계보) 균열폭 · 길이 변화와 진행 속도(mm/년)를 봅니다. 연결은 기술자가 확인한 것만 저장됩니다(자동 매칭은 후보 제안). 승계 상태 5종 · 매칭 임계값은 설계(05 FSD) 원문 값, 점수 가중치 · 연 단위 진행 기준은 ⚠️ 확인 전 값입니다.';

  @override
  String get trendBuilding => '시설물';

  @override
  String trendLinkedCracks(int count) {
    return '이어진 균열 ($count)';
  }

  @override
  String get trendListEmpty =>
      '회차를 이어 둔 결함이 없습니다 — 결함 상세에서 이전 회차 후보를 확인해 연결하세요';

  @override
  String get trendColLatest => '최신 결함';

  @override
  String get trendColMember => '부재';

  @override
  String get trendColPoints => '관측 수';

  @override
  String get trendColFirst => '처음';

  @override
  String get trendColLast => '마지막';

  @override
  String get trendColLatestWidth => '최신 폭(mm)';

  @override
  String get trendColWidthRate => '폭 속도';

  @override
  String get trendColLengthRate => '길이 속도';

  @override
  String get trendColAssessment => '판단';

  @override
  String get trendLinkTitle => '이전 회차 결함과 연결';

  @override
  String get trendSuccession => '승계 상태';

  @override
  String get trendLinkSubmit => '연결 확인';

  @override
  String trendLinkNote(
    String code,
    String observedOn,
    String roundNo,
    String width,
    String score,
    String level,
  ) {
    return '$code ($observedOn · $roundNo회차 · 폭 ${width}mm) → 이 결함. 점수 $score($level). 연결은 이벤트로 쌓이고 덮어쓰지 않습니다.';
  }

  @override
  String get trendLinkReplayed => '이미 같은 연결';

  @override
  String get trendLinkSaved => '연결 저장';

  @override
  String trendUnlinkTitle(String code) {
    return '이전 회차 연결 끊기 — $code';
  }

  @override
  String get trendReason5 => '사유(5자 이상)';

  @override
  String get trendUnlinkSubmit => '연결 끊기';

  @override
  String get trendUnlinkNote => '끊어도 옛 연결 기록은 남습니다(해제 이벤트가 더해짐).';

  @override
  String get trendUnlinked => '연결 끊음';

  @override
  String trendCarryClearTitle(String status) {
    return '확인 상태 지우기 — $status';
  }

  @override
  String get trendClear => '지우기';

  @override
  String get trendCarryClearNote => '지워도 옛 지정 기록은 남습니다(해제 이벤트가 더해짐).';

  @override
  String get trendCarryCleared => '확인 상태 지움';

  @override
  String trendDetailTitle(String code) {
    return '결함 진행 — $code';
  }

  @override
  String get trendOpenMatching => '회차 매칭';

  @override
  String get trendBackToList => '시설물 목록';

  @override
  String trendTimes(int count) {
    return '$count회';
  }

  @override
  String get trendPeriod => '기간';

  @override
  String get trendWidthProgress => '균열폭 진행';

  @override
  String get trendLengthProgress => '길이 진행';

  @override
  String get trendAssessment => '진행성 판단';

  @override
  String trendEvidenceDraft(String text) {
    return '보고서 근거 초안: $text';
  }

  @override
  String get trendChartTitle => '회차별 진행 그래프';

  @override
  String get trendChartOne => '관측이 1회뿐입니다 — 아래 후보에서 이전 회차 결함을 연결하면 그래프가 그려집니다.';

  @override
  String get trendYWidth => '균열폭 (mm)';

  @override
  String get trendSeriesWidth => '균열폭';

  @override
  String get trendYLength => '길이 (m)';

  @override
  String get trendSeriesLength => '길이';

  @override
  String get trendObsTitle => '회차별 관측';

  @override
  String get trendColObserved => '관측일';

  @override
  String get trendColRound => '회차';

  @override
  String get trendColDefect => '결함';

  @override
  String get trendColWidthMm => '폭(mm)';

  @override
  String get trendColLengthM => '길이(m)';

  @override
  String get trendColSuccession => '승계';

  @override
  String get trendColSincePrevRate => '직전 대비 폭 속도';

  @override
  String get trendView => '보기';

  @override
  String get trendUnlinkAction => '연결 끊기…';

  @override
  String get trendCarryTitle => '다음 회차 확인 상태 (다음 결함 없음)';

  @override
  String get trendColPrevDefect => '이전 결함';

  @override
  String get trendColStatus => '상태';

  @override
  String get trendColReason => '사유';

  @override
  String get trendColSetAt => '지정 시각';

  @override
  String get trendClearAction => '지우기…';

  @override
  String get trendEventsTitle => '연결 이력 (이벤트 — 지우지 않음)';

  @override
  String get trendColKind => '종류';

  @override
  String get trendColScore => '점수';

  @override
  String get trendColAt => '시각';

  @override
  String trendCandTitle(String code, String date) {
    return '이전 회차 연결 후보 — $code ($date) 기준';
  }

  @override
  String trendCandFormula(String strong, String candidate, String note) {
    return '점수 = 위치(같은 부재 · 층) 0.5 + 도면 좌표 0.3 + 크기 0.2(⚠️ 설계 4항과 다름). 강 ≥ $strong, 후보 ≥ $candidate — $note';
  }

  @override
  String get trendCandEmpty => '이전 회차에 같은 유형 후보가 없습니다';

  @override
  String get trendColLevel => '등급';

  @override
  String get trendColSuggested => '추천 승계';

  @override
  String get trendLinkedMark => '연결됨';

  @override
  String get trendLinkAction => '연결 확인…';

  @override
  String get fldMatchTitle => '회차 매칭 — 이전 회차 결함 승계';

  @override
  String get fldMatchIntro =>
      '이번 회차 결함과 직전 회차 결함을 1:1 로 짝지은 제안(Hungarian)입니다. 제안은 저장되지 않습니다 — 짝마다 \"연결 확인\" 으로 승계 상태를 골라 확정하세요. 짝이 없는 이전 결함은 보수 · 미발견 · 접근 불가 중 하나를 지정해야 회차 마지막 구역을 잠글 수 있습니다(BR-FLD-005 · TC-FLD-011).';

  @override
  String get fldMatchNoPrevious =>
      '이 회차보다 먼저 점검한 같은 시설물의 회차가 없습니다 — 승계 지정 없이 잠글 수 있습니다.';

  @override
  String get fldMatchReadOnly =>
      '연결 · 상태 지정은 PM · ENG 만 할 수 있습니다. 지금은 보기만 됩니다.';

  @override
  String get fldMatchKpiPrevRound => '직전 회차';

  @override
  String get fldMatchKpiProposals => '제안 짝';

  @override
  String get fldMatchKpiNew => '신규 후보';

  @override
  String get fldMatchKpiUnfound => '못 찾은 이전 결함';

  @override
  String get fldMatchKpiLockPending => '잠금 전 지정 남음';

  @override
  String fldMatchRoundLabel(String roundNo, String date) {
    return '$roundNo회차 · $date';
  }

  @override
  String fldMatchProposalsTitle(int count) {
    return '제안 짝 ($count)';
  }

  @override
  String get fldMatchProposalsEmpty => '제안 짝이 없습니다';

  @override
  String get fldMatchColNext => '이번 결함';

  @override
  String get fldMatchColPrev => '이전 결함';

  @override
  String get fldMatchColWidthChange => '폭 이전 → 이번(mm)';

  @override
  String fldMatchLinkNote(
    String prev,
    String next,
    String score,
    String level,
  ) {
    return '$prev → $next. 점수 $score($level). 연결은 이벤트로 쌓이고 덮어쓰지 않습니다.';
  }

  @override
  String fldMatchUnfoundTitle(int count) {
    return '못 찾은 이전 결함 ($count) — 승계 상태 지정';
  }

  @override
  String get fldMatchUnfoundEmpty => '못 찾은 이전 결함이 없습니다';

  @override
  String get fldMatchPending => '지정 대기';

  @override
  String get fldMatchBtnRepaired => '보수';

  @override
  String get fldMatchBtnDisappeared => '미발견';

  @override
  String get fldMatchBtnInaccessible => '접근 불가…';

  @override
  String get fldMatchBtnInaccessibleSubmit => '접근 불가 지정';

  @override
  String get fldMatchBtnEdit => '정정…';

  @override
  String get fldMatchTipRepaired => '보수되어 결함이 없음(REPAIRED)';

  @override
  String get fldMatchTipDisappeared => '이번 회차에서 찾지 못함(DISAPPEARED)';

  @override
  String get fldMatchTipInaccessible =>
      '이번 회차에 접근할 수 없었음(INACCESSIBLE, 사유 5자 이상)';

  @override
  String fldMatchInaccessibleTitle(String code) {
    return '접근 불가 지정 — $code';
  }

  @override
  String get fldMatchInaccessibleNote =>
      '왜 접근할 수 없었는지 적습니다(예: 가설 비계 · 마감재 미철거). 사유는 5자 이상입니다.';

  @override
  String get fldMatchReasonShort => '사유는 5자 이상이어야 합니다';

  @override
  String get fldMatchReasonOptional => '사유(접근 불가면 5자 이상)';

  @override
  String fldMatchCarrySaved(String code, String status) {
    return '$code — $status 지정';
  }

  @override
  String get fldMatchCarryReplayed => '이미 같은 상태';

  @override
  String fldMatchEditTitle(String code) {
    return '승계 상태 정정 — $code';
  }

  @override
  String get fldMatchEditSubmit => '정정';

  @override
  String get fldMatchEditNote => '정정하면 새 이벤트가 쌓이고 옛 지정 기록은 남습니다.';

  @override
  String fldMatchClearTitle(String code) {
    return '승계 상태 지우기 — $code';
  }

  @override
  String fldMatchNewTitle(int count) {
    return '신규 후보 — 이전 결함 없음 ($count)';
  }

  @override
  String get fldMatchNewEmpty => '신규 후보가 없습니다';

  @override
  String fldMatchLinkedTitle(int count) {
    return '이미 연결됨 ($count)';
  }

  @override
  String get fldMatchBack => '현장조사 (관리)';

  @override
  String get fldAdmTitle => '현장조사 (관리)';

  @override
  String fldAdmResolveTitle(String field) {
    return '동기화 충돌 해결 — $field';
  }

  @override
  String get fldAdmResolution => '해결 방식';

  @override
  String get fldAdmMerged => '병합 값(MERGE 일 때)';

  @override
  String fldAdmResolveNote(String server, String local, String strategy) {
    return '서버 값: $server · 기기 값: $local ($strategy)';
  }

  @override
  String get fldAdmResolve => '해결';

  @override
  String fldAdmResolved(String resolution) {
    return '해결 — $resolution';
  }

  @override
  String get fldAdmNoRounds => '회차가 없습니다 — 조사 회차 · 구역 설정에서 만드세요';

  @override
  String get fldAdmRounds => '회차';

  @override
  String fldAdmRoundChip(String roundNo, String surveyType, String status) {
    return '$roundNo회차 · $surveyType · $status';
  }

  @override
  String get fldAdmOpenMatching => '회차 매칭';

  @override
  String get fldAdmZonesTitle => '구역 잠금 상태';

  @override
  String get fldAdmColZone => '구역';

  @override
  String get fldAdmColAssignee => '담당';

  @override
  String get fldAdmColStatus => '상태';

  @override
  String get fldAdmColDefects => '결함';

  @override
  String get fldAdmColDefect => '결함';

  @override
  String get fldAdmLockReady => '잠금 가능';

  @override
  String fldAdmLockIssues(int count) {
    return '잠금을 막는 사유 $count건';
  }

  @override
  String get fldAdmIssuesTitle => '잠금을 막는 사유';

  @override
  String get fldAdmColKind => '종류';

  @override
  String get fldAdmColReason => '사유';

  @override
  String get fldAdmClose => '닫기';

  @override
  String get fldAdmLockCheck => '잠금 점검';

  @override
  String get fldAdmLock => '잠금';

  @override
  String get fldAdmLocked => '구역 잠금';

  @override
  String get fldAdmIssueCarryPending => '승계 상태 미지정';

  @override
  String get fldAdmCarryBlockedTitle => '회차를 닫기 전에 승계 상태를 정하세요';

  @override
  String fldAdmCarryBlockedNote(int count) {
    return '직전 회차 결함 $count건의 승계 상태가 없습니다. 회차 매칭에서 연결하거나 보수 · 미발견 · 접근 불가를 지정한 뒤 다시 잠그세요.';
  }

  @override
  String get fldAdmGoMatching => '회차 매칭으로';

  @override
  String fldAdmConflictsTitle(int count) {
    return '동기화 충돌(미해결) $count건';
  }

  @override
  String get fldAdmNoConflicts => '미해결 충돌 없음';

  @override
  String get fldAdmColField => '항목';

  @override
  String get fldAdmColStrategy => '방식';

  @override
  String get fldAdmColServer => '서버(먼저 반영)';

  @override
  String get fldAdmColLocal => '기기 값';

  @override
  String get fldAdmColDeviceActor => '기기 · 작성자';

  @override
  String get fldAdmPhotosTitle => '사진 검증 상태';

  @override
  String get fldAdmNoPhotos => '사진 없음';

  @override
  String get fldAdmColDeviceHash => '기기 해시';

  @override
  String get fldAdmColServerHash => '서버 해시';

  @override
  String get fldAdmVerify => '검증';

  @override
  String fldAdmVerified(String result) {
    return '검증: $result';
  }

  @override
  String get fldSetTitle => '조사 회차 · 구역 설정';

  @override
  String get fldSetNewRound => '새 조사 회차';

  @override
  String get fldSetBuilding => '시설물';

  @override
  String get fldSetSurveyType => '조사 종류';

  @override
  String get fldSetEvidence => '증거 모드(사진 해시 체인 필수)';

  @override
  String get fldSetStartedOn => '시작일';

  @override
  String get fldSetCreateRound => '회차 만들기';

  @override
  String fldSetRoundCreated(String roundNo, String surveyType) {
    return '$roundNo회차 $surveyType 생성';
  }

  @override
  String get fldSetNoFloor => '(층 지정 안 함)';

  @override
  String fldSetAddZoneTitle(String roundNo) {
    return '$roundNo회차 구역 추가';
  }

  @override
  String get fldSetZoneName => '구역 이름';

  @override
  String get fldSetZoneNameHint => '예: 1F-A';

  @override
  String get fldSetFloor => '층';

  @override
  String get fldSetAssignee => '담당 조사자';

  @override
  String get fldSetSheet => '도면 시트(현장 앱이 이 그림 위에 핀)';

  @override
  String get fldSetNoSheet => '(도면 없음 — 격자)';

  @override
  String get fldSetAddZone => '구역 추가';

  @override
  String fldSetZoneAdded(String zone, String assignee) {
    return '구역 $zone 추가 — 담당 $assignee';
  }

  @override
  String fldSetUploadTitle(String file) {
    return '도면 시트 올리기 — $file';
  }

  @override
  String get fldSetSheetName => '도면 이름';

  @override
  String get fldSetKind => '종류';

  @override
  String get fldSetUpload => '올리기';

  @override
  String get fldSetUploadNote =>
      'PNG · JPEG 20 MB 이하, 한 변 16384 px 이하. 핀 좌표는 이 그림 기준(0~1)입니다.';

  @override
  String fldSetSheetUploaded(
    String title,
    String version,
    String width,
    String height,
  ) {
    return '도면 $title v$version ($width×$height px) 등록';
  }

  @override
  String get fldSetProject => '프로젝트';

  @override
  String fldSetRoundsTitle(int count) {
    return '조사 회차 ($count)';
  }

  @override
  String fldSetRoundChip(String roundNo, String surveyType, int count) {
    return '$roundNo회차 · $surveyType · 구역 $count';
  }

  @override
  String fldSetZonesTitle(String roundNo, String surveyType) {
    return '$roundNo회차 구역 설정 — $surveyType';
  }

  @override
  String get fldSetNoZones => '구역 없음';

  @override
  String get fldSetColSheet => '도면';

  @override
  String get fldSetSheetsTitle => '회차 건물의 도면 시트';

  @override
  String get fldSetUploadSheet => '도면 올리기';

  @override
  String fldSetSheetsLoadFailed(String error) {
    return '도면 목록을 읽지 못함: $error';
  }

  @override
  String get fldSetNoSheets => '도면 없음 — 올리면 구역에 연결할 수 있습니다';

  @override
  String get fldSetColVersion => '판';

  @override
  String get fldSetColSize => '크기 px';

  @override
  String get fldSetColMode => '방식';

  @override
  String get fldSetModeSingle => '단일 이미지';

  @override
  String get fldSheetKindPlan => '평면도';

  @override
  String get fldSheetKindElevation => '입면도';

  @override
  String get fldSheetKindSection => '단면도';

  @override
  String get fldSheetKindStruct => '구조도';

  @override
  String get fldSheetKindEtc => '기타';

  @override
  String get fldSheetCoordsTitle => '좌표로 핀 찍기';

  @override
  String get fldSheetU => 'u (가로, 왼쪽 0 ~ 오른쪽 1)';

  @override
  String get fldSheetV => 'v (세로, 위 0 ~ 아래 1)';

  @override
  String get fldSheetCoordsSubmit => '이 위치에 찍기';

  @override
  String get fldSheetCoordsNote => '도면 그림 기준 정규화 좌표입니다. 화면 확대와 상관없습니다.';

  @override
  String get fldSheetZoomIn => '확대';

  @override
  String get fldSheetZoomOut => '축소';

  @override
  String get fldSheetZoomReset => '처음 크기';

  @override
  String get fldSheetPanLeft => '왼쪽으로 이동';

  @override
  String get fldSheetPanUp => '위로 이동';

  @override
  String get fldSheetPanDown => '아래로 이동';

  @override
  String get fldSheetPanRight => '오른쪽으로 이동';

  @override
  String get fldSheetPinCoords => '좌표로 핀 찍기(키보드)';

  @override
  String fldSheetStatus(int percent, String mode) {
    return '$percent%  ·  $mode  ·  두 손가락 · 휠 · 버튼으로 확대, 끌기 · 화살표 버튼으로 이동';
  }

  @override
  String get fldSheetGrid => '격자(도면 그림 없음)';

  @override
  String get fldSheetImage => '도면 그림';

  @override
  String fldSheetPinSemantics(String label, String u, String v) {
    return '결함 핀 $label, 위치 u $u, v $v';
  }

  @override
  String get fldFieldTitle => '현장조사 기록 (오프라인)';

  @override
  String fldFieldPinTitle(String u, String v) {
    return '결함 기록 — 위치 ($u, $v)';
  }

  @override
  String get fldFieldType => '결함 유형';

  @override
  String get fldFieldWidth => '균열폭 width_mm (mm)';

  @override
  String get fldFieldWidthHint => '예 0.3';

  @override
  String get fldFieldLength => '길이 length_m (m)';

  @override
  String get fldFieldLengthHint => '예 1.2';

  @override
  String get fldFieldArea => '면적 area_m2 (m2)';

  @override
  String get fldFieldMethod => '측정 방법';

  @override
  String get fldFieldEquipment => '장비 ID (INSTRUMENT · GAUGE 일 때 필수)';

  @override
  String get fldFieldMemo => '메모';

  @override
  String get fldFieldSaveDevice => '기기에 저장';

  @override
  String get fldFieldSaveNote => '통신이 없어도 저장됩니다. 연결되면 서버로 보냅니다.';

  @override
  String fldFieldSaved(int count) {
    return '기기에 저장 — 전송 대기 $count건';
  }

  @override
  String fldFieldPhotoSaved(String mime, String size, int count) {
    return '사진 기기에 저장 — $mime $size · 업로드 대기 $count장';
  }

  @override
  String get fldFieldStateMine => '서버 반영(이 기기)';

  @override
  String fldFieldStateOther(String device) {
    return '서버 반영(다른 기기 $device)';
  }

  @override
  String fldFieldPendingBadge(int count) {
    return '전송 대기 $count';
  }

  @override
  String fldFieldPhotoBadge(int count) {
    return '사진 대기 $count';
  }

  @override
  String get fldFieldSyncing => '전송 중…';

  @override
  String get fldFieldSyncNow => '지금 동기화';

  @override
  String get fldFieldClearDone => '반영된 항목 지우기';

  @override
  String fldFieldDeviceLine(String device, String at) {
    return '기기 ID $device · 마지막 동기화 $at';
  }

  @override
  String get fldFieldStep1 => '1. 회차를 기기에 저장 (온라인일 때 · 구역 도면 그림 포함)';

  @override
  String fldFieldSaveRound(String roundNo, String surveyType) {
    return '$roundNo회차 $surveyType 저장';
  }

  @override
  String fldFieldRoundSaved(String roundNo, int count) {
    return '$roundNo회차 기기에 저장 · 도면 그림 $count장';
  }

  @override
  String get fldFieldNoRounds => '회차 없음';

  @override
  String get fldFieldStep2 => '2. 기기에 저장된 회차 · 구역 (오프라인에서도 선택 가능)';

  @override
  String fldFieldRoundChip(String roundNo, String surveyType) {
    return '$roundNo회차 · $surveyType';
  }

  @override
  String get fldFieldNoSavedRounds => '저장된 회차가 없습니다';

  @override
  String fldFieldPullLine(String seq, String at, int conflicts) {
    return '받기(pull): 서버 seq $seq까지 · $at · 열린 충돌 $conflicts';
  }

  @override
  String get fldFieldNotPulled => '아직 안 받음';

  @override
  String get fldFieldPullLater => '방금 들어온 변경은 잠시 뒤 다시 받기';

  @override
  String get fldFieldStep3 => '3. 도면 위를 눌러 결함 핀 기록 (도면 기준 정규화 좌표 u, v)';

  @override
  String get fldFieldNoSheetImage =>
      '이 구역의 도면 그림이 기기에 없습니다 — 온라인일 때 1번에서 회차를 다시 저장하세요(지금은 격자).';

  @override
  String get fldFieldLegendPending => '전송 대기';

  @override
  String get fldFieldLegendOther => '다른 기기';

  @override
  String get fldFieldLegendConflict => '충돌';

  @override
  String get fldFieldLegendRejected => '거부';

  @override
  String fldFieldStep4(int count) {
    return '4. 이 구역 결함 ($count) — 사진 찍기 · 고르기';
  }

  @override
  String get fldFieldNoDefects => '결함 없음 — 도면을 눌러 기록하세요';

  @override
  String get fldFieldColUv => '위치 u,v';

  @override
  String get fldFieldColMeasures => '측정';

  @override
  String get fldFieldColPhotos => '사진';

  @override
  String get fldFieldCamera => '카메라로 찍기';

  @override
  String get fldFieldGallery => '갤러리 · 파일에서 고르기';

  @override
  String fldFieldPhotosTitle(int count) {
    return '사진 업로드 ($count) — 끊기면 다음 동기화가 서버 offset 부터 이어 올림';
  }

  @override
  String get fldFieldClearVerified => '검증 끝난 사진 지우기';

  @override
  String get fldFieldColPhoto => '사진';

  @override
  String get fldFieldColFormat => '형식 · 크기';

  @override
  String get fldFieldColProgress => '진행';

  @override
  String get fldFieldColMessage => '메시지';

  @override
  String get fldFieldRetry => '다시 올리기';

  @override
  String fldFieldQueueTitle(int count) {
    return '전송 큐 ($count)';
  }

  @override
  String get fldFieldNoEntries => '기록 없음';

  @override
  String get fldFieldColEvent => '이벤트';

  @override
  String get fldFieldColContent => '내용';

  @override
  String fldFieldPhotoContent(String photo, String size) {
    return '사진 $photo $size';
  }

  @override
  String get fldFieldColServerMessage => '서버 메시지';

  @override
  String get fldFieldDrop => '버리기';

  @override
  String fldQPhotoPart(int verified, int waiting) {
    return '사진 검증 $verified · 대기 $waiting';
  }

  @override
  String fldQPhotoRejected(int count) {
    return '거부 $count';
  }

  @override
  String fldQPulled(int count) {
    return '받음 $count';
  }

  @override
  String get fldQOffline => '오프라인 — 전송 대기 유지';

  @override
  String fldQSendFailed(String error) {
    return '전송 실패: $error';
  }

  @override
  String fldQSummary(int sent, int accepted, int conflicts, int rejected) {
    return '전송 $sent건 · 반영 $accepted · 충돌 $conflicts · 거부 $rejected';
  }

  @override
  String get fldQNotPhoto => '사진 형식이 아닙니다(JPEG · PNG · WebP · HEIC 만)';

  @override
  String fldQPhotoTooBig(String size, String max) {
    return '사진 크기 $size 바이트 — $max 바이트 이하만';
  }

  @override
  String fldQPhotoDup(String photoId) {
    return '같은 사진이 이미 대기열에 있습니다($photoId)';
  }

  @override
  String fldQPhotoOpRejected(String message) {
    return '사진 연결 op 거부: $message';
  }

  @override
  String get fldQAlreadySyncing => '이미 전송 중';

  @override
  String fldQReuploadRequested(String reason) {
    return '서버 재업로드 요청($reason)';
  }

  @override
  String fldQPullFailed(String error) {
    return '받기 실패: $error';
  }

  @override
  String get fldQOriginalMissing => '기기에 원본이 없습니다(앱 저장소가 지워짐) — 다시 찍으세요';

  @override
  String fldQPhotoOffline(String offset, String size) {
    return '오프라인 — $offset/$size 바이트에서 대기';
  }

  @override
  String fldQIdbOpenFailed(String error) {
    return 'IndexedDB 열기 실패: $error';
  }

  @override
  String fldQIdbFailed(String mode, String error) {
    return 'IndexedDB $mode 실패: $error';
  }

  @override
  String get inboxSrcCstAllocation => '입금 배분 확정';

  @override
  String get inboxSrcAipLabelReview => '라벨 검수';

  @override
  String get inboxSrcAipMyLabelTasks => '내 라벨 과제';

  @override
  String get inboxSrcEqpFlightPlan => '드론 비행계획 승인';

  @override
  String get inboxSrcSalDueLead => '점검 도래 자동 리드';

  @override
  String get inboxSrcQarAiDecision => 'AI 검토 결정';

  @override
  String get inboxSrcHrqDisabilityExpiry => '장애 인정 기간 만료 임박';

  @override
  String get homeCurrentUser => '현재 사용자';

  @override
  String get homeSyntheticNotice => '모든 데이터는 합성(가짜) 데이터입니다.';

  @override
  String get homeCardProjects => '프로젝트 목록 · 상세';

  @override
  String get homeCardProjectsDesc => '투입 인원 · 실행예산 · EVM · 수익성 (CORE · CST)';

  @override
  String get homeCardEstimates => '견적 작성 · 발행 · 할인 승인';

  @override
  String get homeCardEstimatesDesc => '대가 산정 → 견적 버전 → 발행 · 임원 할인 승인 (SAL)';

  @override
  String get homeCardTimesheets => '타임시트';

  @override
  String get homeCardTimesheetsDesc => '주간 입력 · 제출 → PM 승인 → 정정(리비전) (HRQ)';

  @override
  String get homeCardFcdCases => '법인카드 검토 큐';

  @override
  String get homeCardFcdCasesDesc => '케이스 → 소명 요청 · 소명 → 감사 판정 (FCD)';

  @override
  String get homeCardReports => '보고서 · QAR';

  @override
  String get homeCardReportsDesc => '리비전 → QAR 검토 상태 → 발행 (RPT · QAR)';

  @override
  String get homeCardFldField => '현장조사 기록 (오프라인)';

  @override
  String get homeCardFldFieldDesc =>
      '도면 위 결함 핀 · 균열폭/길이 → 로컬 큐 → 온라인 때 동기화 (FLD)';

  @override
  String get prjServicePreciseDiag => 'PRECISE_DIAG 정밀안전진단';

  @override
  String get prjServicePreciseInsp => 'PRECISE_INSP 정밀안전점검';

  @override
  String get prjServiceSeismicEval => 'SEISMIC_EVAL 내진성능평가';

  @override
  String get prjCreateTitle => '새 프로젝트 (core:project:create)';

  @override
  String get prjName => '이름';

  @override
  String get prjClient => '고객';

  @override
  String get prjStartDate => '시작일';

  @override
  String get prjEndDate => '종료일';

  @override
  String get prjContractAmountWon => '계약 금액(원)';

  @override
  String get prjCreateSubmit => '생성';

  @override
  String prjCreated(String projectNo) {
    return '프로젝트 생성 $projectNo';
  }

  @override
  String get prjStatus => '상태';

  @override
  String get prjAll => '전체';

  @override
  String get prjNew => '새 프로젝트';

  @override
  String get prjList => '프로젝트 목록';

  @override
  String get prjNo => '번호';

  @override
  String get prjPeriod => '기간';

  @override
  String get prjContractAmount => '계약 금액';

  @override
  String get prjAssign => '인원 투입';

  @override
  String get prjEmployee => '직원';

  @override
  String get prjRole => '역할';

  @override
  String get prjAssignSubmit => '투입';

  @override
  String get prjAssignDone => '투입 완료';

  @override
  String prjDetailTitle(String projectNo) {
    return '프로젝트 $projectNo';
  }

  @override
  String get prjTabMembers => '투입 인원';

  @override
  String get prjTabBudget => '실행예산';

  @override
  String get prjTabProfit => '수익성';

  @override
  String get prjTabLedger => '원가 원장';

  @override
  String get prjEmpNo => '사번';

  @override
  String get prjProfitTitle => '수익성 (profitability)';

  @override
  String get prjMargin => '이익';

  @override
  String get prjMarginPct => '이익률';

  @override
  String get prjMandays => '인·일';

  @override
  String get prjCostElement => '원가 요소';

  @override
  String get prjAmount => '금액';

  @override
  String get prjNoAlerts => '경보 없음';

  @override
  String get prjCode => '코드';

  @override
  String get prjGrade => '등급';

  @override
  String get prjMessage => '내용';

  @override
  String get prjLedgerTitle => '원가 원장 (append-only ledger)';

  @override
  String get prjPostingDate => '전기일';

  @override
  String get prjSource => '출처';

  @override
  String get prjHours => '시간';

  @override
  String get prjStdAmount => '표준 금액';

  @override
  String get prjActualAmount => '실 금액';

  @override
  String get prjMasked => '(가림)';

  @override
  String get prjReversal => '역분개';

  @override
  String get prjBudgetTitle => '실행예산 (CST budget revisions)';

  @override
  String get prjBudgetEmpty => '예산 리비전 없음(계약 서명 시 초안이 생깁니다)';

  @override
  String prjBudgetRevTitle(
    String revNo,
    String status,
    String bac,
    String marginPct,
  ) {
    return 'Rev.$revNo · $status · BAC $bac · 예상 이익률 $marginPct%';
  }

  @override
  String prjBudgetApproved(String by, String at) {
    return '승인 $by $at';
  }

  @override
  String get prjSubmit => '제출';

  @override
  String prjSubmitted(String status) {
    return '제출 → $status';
  }

  @override
  String get prjSelfApprovalBlocked => '작성 · 상신자는 결재할 수 없습니다(CST-01)';

  @override
  String get prjApprove => '승인';

  @override
  String prjApproved(String status) {
    return '승인 → $status';
  }

  @override
  String get prjWeight => '비중';

  @override
  String get prjMilestone => '마일스톤';

  @override
  String get prjBudget => '예산';

  @override
  String get admSalesGroupTitle => '영업팀장 그룹';

  @override
  String get admSgAdd => '그룹 등록';

  @override
  String get admEmployee => '직원';

  @override
  String get admGroup => '그룹';

  @override
  String get admNote => '메모';

  @override
  String get admRegistered => '등록';

  @override
  String get admSgBanner =>
      '영업팀장 그룹 소속은 견적 할인 한도 10% 를 씁니다(일반 영업 5%). 그 이상은 임원 승인.';

  @override
  String get admSgMembers => '소속 목록';

  @override
  String get admActive => '활성';

  @override
  String get admInactive => '비활성';

  @override
  String get admDeactivate => '비활성화';

  @override
  String get admActivate => '활성화';

  @override
  String get admChanged => '변경';

  @override
  String get admEditNote => '메모 수정';

  @override
  String get admSaved => '저장';

  @override
  String get admEdit => '수정';

  @override
  String get admEdited => '수정';

  @override
  String admExpertiseFormatError(String text) {
    return '전문성 형식 오류: \"$text\" — 예: RT_PSD=3';
  }

  @override
  String get admReviewerAdd => '검토자 등록';

  @override
  String admReviewerEdit(String name) {
    return '검토자 수정 — $name';
  }

  @override
  String get admMaxOpen => '동시 배정 한도';

  @override
  String get admExpertiseField => '전문성(보고서 유형=등급)';

  @override
  String get admQualificationsField => '자격(쉼표)';

  @override
  String get admQaReviewersTitle => 'QA 검토자';

  @override
  String get admReviewerList => '검토자 목록';

  @override
  String get admStep => '단계';

  @override
  String get admOpenAssignments => '진행 중 배정';

  @override
  String get admExpertise => '전문성';

  @override
  String get admQualifications => '자격';

  @override
  String get admRateStdLabor => '표준 노임 일 단가';

  @override
  String get admRateOverheadPct => '제경비율';

  @override
  String get admRateTechfeePct => '기술료율';

  @override
  String get admRateEquipDaily => '장비 손료(일)';

  @override
  String admRateRegisterTitle(String kind) {
    return '초안 등록 (ADMIN) — $kind';
  }

  @override
  String get admGrade => '등급';

  @override
  String get admValuePct => '값(비율, 예 1.1 = 110%)';

  @override
  String get admValueWon => '값(원)';

  @override
  String get admValidFrom => '시행일';

  @override
  String get admValidToOptional => '종료일(없으면 비움)';

  @override
  String get admSourceRef => '근거';

  @override
  String get admSourceRefInitial => '⚠️ 예시 — ';

  @override
  String get admRegister => '등록';

  @override
  String admRateRegistered(String keyCode) {
    return '초안 등록 $keyCode';
  }

  @override
  String get admLaborRatesTitle => '표준 노임 단가';

  @override
  String get admRateKind => '요율 종류';

  @override
  String get admRateRegisterButton => '초안 등록';

  @override
  String get admRateBanner =>
      '초안(ADMIN) → 승인(EXEC, 등록자 본인 불가 — 4-eyes). 승인된 단가만 원가 계산에 쓰입니다.';

  @override
  String admRateList(String kind) {
    return '$kind 목록';
  }

  @override
  String get admValue => '값';

  @override
  String get admPeriod => '기간';

  @override
  String get admStatus => '상태';

  @override
  String get admInEffect => '시행 중';

  @override
  String get admRegisteredBy => '등록';

  @override
  String get admApprovedBy => '승인';

  @override
  String get admRejectReason => '반려 사유';

  @override
  String get admSelfApprovalBlocked => '등록자는 승인할 수 없습니다(4-eyes)';

  @override
  String get admApprove => '승인';

  @override
  String get admApproved => '승인';

  @override
  String get admReject => '반려';

  @override
  String get admRejected => '반려';

  @override
  String get admReason => '사유';

  @override
  String get admEditDraft => '초안 수정';

  @override
  String get admRetireTitle => '종료(retire)';

  @override
  String get admValidTo => '종료일';

  @override
  String get admRetire => '종료';

  @override
  String get admRetireDone => '종료일 설정';

  @override
  String get salNote => '메모';

  @override
  String get salAdd => '추가';

  @override
  String get salDelete => '삭제';

  @override
  String get salRegister => '등록';

  @override
  String get salReject => '반려';

  @override
  String get salCalc => '계산';

  @override
  String get salMove => '이동';

  @override
  String get salComment => '의견';

  @override
  String get salTitle => '제목';

  @override
  String get salNo => '번호';

  @override
  String get salStatus => '상태';

  @override
  String get salStage => '단계';

  @override
  String get salKind => '구분';

  @override
  String get salAmount => '금액';

  @override
  String get salPeriod => '기간';

  @override
  String get salRange => '구간';

  @override
  String get salStartedAt => '시작';

  @override
  String get salResult => '결과';

  @override
  String get salResultOk => '성공';

  @override
  String get salResultFail => '실패';

  @override
  String get salResultRunning => '진행';

  @override
  String get salFetched => '받음';

  @override
  String get salInserted => '신규';

  @override
  String get salError => '오류';

  @override
  String get salOn => '켜짐';

  @override
  String get salOff => '꺼짐';

  @override
  String salMonths(String months) {
    return '$months개월';
  }

  @override
  String salDays(String days) {
    return '$days일';
  }

  @override
  String salCount(String count) {
    return '$count건';
  }

  @override
  String get salAsOfDate => '기준일';

  @override
  String get salColSeverity => '강도';

  @override
  String get salColRule => '규칙';

  @override
  String get salColEmployee => '직원';

  @override
  String get salColGrade => '등급';

  @override
  String get salColReason => '사유';

  @override
  String get salRoleResponsible => '책임기술자';

  @override
  String get salRoleParticipant => '참여기술자';

  @override
  String get salGradeSpecial => '특급';

  @override
  String get salGradeAdvanced => '고급';

  @override
  String get salGradeIntermediate => '중급';

  @override
  String get salGradeBeginner => '초급';

  @override
  String get salHrqGradeMaster => '특급(MASTER)';

  @override
  String get salHrqGradeSenior => '고급(SENIOR)';

  @override
  String get salHrqGradeInter => '중급(INTER)';

  @override
  String get salHrqGradeJunior => '초급(JUNIOR)';

  @override
  String get salCtStatusDraft => '작성';

  @override
  String get salCtStatusPending => '고객 서명 대기';

  @override
  String get salCtStatusApproved => '서명 완료';

  @override
  String get salCtStatusActive => '수행 중';

  @override
  String get salCtStatusCompleted => '완료';

  @override
  String get salCtStatusTerminated => '해지';

  @override
  String get salFeasResigned => '퇴사(예정)';

  @override
  String get salFeasLoad150 => '투입률 150% 초과';

  @override
  String get salFeasLoad100 => '투입률 100% 초과';

  @override
  String get salFeasCapacity => '등급별 여력 부족';

  @override
  String get salFeasGrade => 'HRQ 등급이 제안 등급보다 낮음';

  @override
  String get salFeasInput => '입력 오류';

  @override
  String salFeasConc(String code) {
    return '동시 수행 한도($code)';
  }

  @override
  String get salSignBlockHard => '서명 차단 — 기술자 투입 불가(HARD 위반)';

  @override
  String get salSignBlockCapacity => '서명 차단 — 등급별 투입 여력 부족';

  @override
  String get salSignBlock => '서명 차단';

  @override
  String get salPeContractPeriod => '계약 기간';

  @override
  String get salViolNone => '위반 없음';

  @override
  String get salViolBlockReasons => '차단 사유';

  @override
  String get salViolSoftWarnings => '경고(SOFT — 서명은 막지 않음)';

  @override
  String get salViolHint =>
      '제안 기술자 · 기간을 고치거나 HRQ 투입 계획을 조정한 뒤 다시 서명하세요. 계약 · 프로젝트는 만들어지지 않았습니다.';

  @override
  String get salPeNoCandidates => '지명 후보가 없습니다(HRQ 재직 · 등급 있는 기술자)';

  @override
  String get salPeAddTitle => '제안 기술자 추가';

  @override
  String get salPeEngineer => '기술자';

  @override
  String get salPeRole => '역할';

  @override
  String get salPeProposedGrade => '제안 등급';

  @override
  String get salPeGradeSameAsHrq => '(HRQ 등급과 같게)';

  @override
  String get salPeRatioPct => '투입률(%)';

  @override
  String get salPeRatioHint => '0 초과 150 이하';

  @override
  String get salPeFromDate => '투입 시작(비우면 계약 기간)';

  @override
  String get salPeToDate => '투입 끝';

  @override
  String get salPeAddNote =>
      '서명 때 HRQ 가 퇴사 · 동시 수행 한도 · 투입률(100% 경고 · 150% 차단)을 검사합니다.';

  @override
  String salPeSaved(String count) {
    return '제안 기술자 $count명 저장';
  }

  @override
  String salPeRemoved(String name) {
    return '$name 제외';
  }

  @override
  String get salPeCheckTitle => '충돌 미리보기 — 계약 기간';

  @override
  String get salPeCheckFrom => '시작';

  @override
  String get salPeCheckTo => '끝';

  @override
  String get salPeCheckSubmit => '검사';

  @override
  String get salPeCheckNote =>
      '저장하지 않습니다. 견적 인건비(등급별 인·일)와 제안 기술자로 HRQ 판정을 미리 봅니다.';

  @override
  String salPeWouldBlock(String code) {
    return '지금 서명하면 막힙니다($code)';
  }

  @override
  String get salPeSignable => '서명 가능';

  @override
  String get salPeSectionTitle => '제안 기술자 (BR-SAL-011)';

  @override
  String get salPeLocked => '잠김(계약 완료 · 실주 · 중단)';

  @override
  String get salPeCheckButton => '충돌 미리보기';

  @override
  String get salPeAddButton => '기술자 추가';

  @override
  String get salPeEmpty => '제안 기술자 없음 — 서명 때 등급별 여력만 검사합니다';

  @override
  String get salPeRatio => '투입률';

  @override
  String salPePreviewBlocked(String code, String from, String to) {
    return '지금 서명하면 막힙니다 — $code ($from ~ $to)';
  }

  @override
  String salPePreviewOk(String warnings, String from, String to) {
    return '서명 가능 — HARD 0건, 경고 $warnings건 ($from ~ $to)';
  }

  @override
  String salCtCreateTitle(String estimateNo, String versionNo) {
    return '계약 등록 — 견적 $estimateNo v$versionNo';
  }

  @override
  String get salCtTitle => '계약명';

  @override
  String get salCtMethod => '계약 방법';

  @override
  String get salCtMethodPrivate => '민간 계약';

  @override
  String get salCtMethodCompetitive => '경쟁 입찰';

  @override
  String get salCtMethodNegotiated => '수의계약';

  @override
  String get salCtMethodOverseas => '해외';

  @override
  String get salCtNegotiatedReason => '수의계약 사유 코드';

  @override
  String get salCtAmountWon => '계약 금액(원)';

  @override
  String get salCtSignDate => '계약일';

  @override
  String get salCtStartDate => '시작일';

  @override
  String get salCtEndDate => '종료일';

  @override
  String salCtCreated(String contractNo) {
    return '계약 $contractNo 등록';
  }

  @override
  String salCtSigned(String projectNo) {
    return '서명 기록 — 프로젝트 $projectNo';
  }

  @override
  String salCtSignedWarn(String projectNo, String count) {
    return '서명 기록 — 프로젝트 $projectNo · HRQ 경고 $count건';
  }

  @override
  String get salCtSection => '계약';

  @override
  String get salCtCreateButton => '계약 등록';

  @override
  String get salCtEmpty => '계약 없음';

  @override
  String get salCtEmptyNotWon => '수주(WON) 뒤 계약을 등록합니다';

  @override
  String get salCtApproved => '사내 결재 — 고객 서명 대기';

  @override
  String get salCtApproveButton => '사내 결재';

  @override
  String get salCtSignButton => '서명 기록';

  @override
  String get salCtNo => '계약번호';

  @override
  String get salCtAmountKrw => '금액(KRW)';

  @override
  String get salCtProject => '프로젝트';

  @override
  String get salLostReason => '실주 사유';

  @override
  String salBoardAutoOnly(String count) {
    return '점검 도래 자동 등록만 ($count)';
  }

  @override
  String salBoardCardAmount(String amount, String probability) {
    return '$amount원 · $probability%';
  }

  @override
  String get salBoardCriteriaChanged => '기준 변경';

  @override
  String get salNoticeSearch => '서버 검색(제목 · 기관)';

  @override
  String salCollectDone(
    String from,
    String to,
    String fetched,
    String inserted,
  ) {
    return '수집 $from~$to: $fetched건 · 신규 $inserted';
  }

  @override
  String salCollectFailed(String error) {
    return '수집 실패: $error';
  }

  @override
  String get salCollectNow => '지금 수집';

  @override
  String get salNoticesTitle => '수집된 공고';

  @override
  String get salNoticeNo => '공고번호';

  @override
  String get salNoticeOrgs => '공고 · 수요기관';

  @override
  String get salEstPrice => '추정가격';

  @override
  String get salNoticeCloseAt => '마감';

  @override
  String get salNoticeFit => '적합';

  @override
  String salOppCreatedLead(String oppNo) {
    return '영업기회 $oppNo 생성(리드)';
  }

  @override
  String get salOppCreateButton => '기회 만들기';

  @override
  String get salCollectLogTitle => '수집 이력(나라장터)';

  @override
  String get salOpp => '영업기회';

  @override
  String get salSimTitle => '적격심사 시뮬레이션';

  @override
  String get salSimNoticeDate => '공고일';

  @override
  String get salSimEstPrice => '추정가격(원, 비우면 공고값)';

  @override
  String get salSimBidRates => '투찰률 목록(%, 쉼표)';

  @override
  String get salSimEngQualified => '보유 기술자(명)';

  @override
  String get salSimEngRequired => '요구 기술자(명)';

  @override
  String get salSimCreditGrade => '신용 등급';

  @override
  String get salSimDisabledWorkplace => '장애인 표준사업장';

  @override
  String salSimDone(String rate) {
    return '계산 — 추천 투찰률 $rate';
  }

  @override
  String get salSimCriteria => '기준';

  @override
  String get salSimPassScore => '통과 점수';

  @override
  String get salSimLowerLimit => '하한율';

  @override
  String get salSimCapabilityTotal => '수행능력 합계';

  @override
  String get salSimRecommendedRate => '추천 투찰률';

  @override
  String get salSimCapabilityItems => '수행능력 항목';

  @override
  String get salSimItem => '항목';

  @override
  String get salSimInput => '입력값';

  @override
  String get salSimRatio => '비율';

  @override
  String get salSimScoreMax => '점수 / 배점';

  @override
  String get salSimScenarios => '투찰률 시나리오';

  @override
  String get salSimBidRate => '투찰률';

  @override
  String get salSimPriceScore => '가격 점수';

  @override
  String get salSimTotal => '총점';

  @override
  String get salSimVerdict => '판정';

  @override
  String get salSimBelowLower => '하한 미달';

  @override
  String get salSimPass => '통과';

  @override
  String get salSimFail => '미달';

  @override
  String get salSimPerfRecords => '실적증명서(performance_record)';

  @override
  String get salSimCert => '증명서';

  @override
  String get salSimJointShare => '지분';

  @override
  String get salSimCredited => '인정 금액';

  @override
  String get salPipelineTitle => '영업 파이프라인 · 공고';

  @override
  String get salTabBoard => '파이프라인 보드';

  @override
  String get salTabNotices => '공고 수집';

  @override
  String get salFeeGrossArea => '연면적(m2)';

  @override
  String get salFeeStructure => '구조';

  @override
  String get salFeeFloors => '지상 층수';

  @override
  String get salFeeBasementFloors => '지하 층수';

  @override
  String get salFeeCompletionYear => '준공 연도';

  @override
  String get salFeeInUse => '사용 중';

  @override
  String get salFeeTravelQty => '출장(회)';

  @override
  String get salFeeDiscountPct => '할인율(%)';

  @override
  String get salFeeOverheadRate => '제경비율';

  @override
  String get salFeeTechFeeRate => '기술료율';

  @override
  String get salFeeWork => '작업';

  @override
  String get salFeeManDays => '인·일';

  @override
  String get salFeeUnitPrice => '단가';

  @override
  String get salFeeQuantity => '수량';

  @override
  String get salOppCreateTitle => '영업기회 등록';

  @override
  String get salClient => '고객';

  @override
  String get salUndecided => '(미정)';

  @override
  String get salExpectedAmount => '예상 금액';

  @override
  String salOppCreated(String oppNo) {
    return '영업기회 $oppNo 등록';
  }

  @override
  String get salEstCreateVersion => '견적 버전 만들기';

  @override
  String get salFeePreview => '대가 산정 미리보기';

  @override
  String get salEstCreate => '견적 만들기';

  @override
  String salEstCreated(String estimateNo, String versionNo, String status) {
    return '견적 $estimateNo v$versionNo — $status';
  }

  @override
  String salFeeResult(String amount, String ruleVersion) {
    return '용역비 $amount원 ($ruleVersion)';
  }

  @override
  String get salEstPageTitle => '영업기회 · 견적';

  @override
  String get salOppSection => '영업기회 (SAL opportunities)';

  @override
  String get salSource => '출처';

  @override
  String get salProbability => '확률';

  @override
  String get salDue => '도래';

  @override
  String salFeeSectionTitle(String ruleVersion, String legalBasis) {
    return '대가 산정 — $ruleVersion ($legalBasis)';
  }

  @override
  String get salFeeDirectLabor => '직접인건비';

  @override
  String get salFeeDirectExpense => '직접경비';

  @override
  String get salFeeOverhead => '제경비';

  @override
  String get salFeeTechFee => '기술료';

  @override
  String get salFeeSubtotal => '용역비(할인 전)';

  @override
  String get salEstVersions => '견적 버전';

  @override
  String get salVersion => '버전';

  @override
  String get salDiscountRate => '할인율';

  @override
  String get salOfferAmount => '제시 금액';

  @override
  String salEstTitle(String estimateNo, String versionNo) {
    return '견적 $estimateNo v$versionNo';
  }

  @override
  String get salFee => '용역비';

  @override
  String get salAuthorDiscountLimit => '작성자 할인 한도';

  @override
  String get salValidUntil => '유효기한';

  @override
  String get salEstIssue => '발행';

  @override
  String salEstIssued(String status) {
    return '발행 → $status';
  }

  @override
  String get salEstApproveDiscount => '할인 승인';

  @override
  String salEstDiscountApproved(String status) {
    return '할인 승인 → $status';
  }

  @override
  String get salEstRejectDiscount => '할인 반려';

  @override
  String salEstRejected(String status) {
    return '반려 → $status';
  }

  @override
  String get salEstSend => '고객 송부';

  @override
  String get salEstAccept => '수락 기록';

  @override
  String get salEstDecline => '거절 기록';

  @override
  String get salDueDecCreate => '등록';

  @override
  String get salDueDecEnrich => '근거 보강';

  @override
  String get salDueDecSkipType => '대상 종류 아님';

  @override
  String get salDueDecSkipDuplicate => '이미 등록됨';

  @override
  String get salDueDecSkipContracted => '수주 진행 중';

  @override
  String get salDueDecSkipOpen => '진행 중 기회 있음';

  @override
  String get salDueRelRepeat => '재영업(자사 실적 있음)';

  @override
  String get salDueRelNew => '신규';

  @override
  String get salDueAutoLead => '점검 도래 자동 등록';

  @override
  String get salDueEvidenceLoaded => '근거를 불러왔습니다';

  @override
  String get salDueEvidenceTitle => '점검 도래 자동 등록 근거';

  @override
  String get salDueInspectionType => '점검 종류';

  @override
  String get salDueDate => '도래일';

  @override
  String get salDueDaysLeftAtReg => '등록 때 남은 날';

  @override
  String get salDueLastInspectedOn => '마지막 점검일';

  @override
  String get salDueLastInspectionType => '마지막 점검 종류';

  @override
  String get salDueBaseDate => '주기 기준일';

  @override
  String get salDueBasisFrom => '기준일 출처';

  @override
  String get salDueBasisApproval => '사용승인일(최초 점검)';

  @override
  String get salDueSafetyGrade => '안전등급';

  @override
  String salDueGradeOn(String grade, String date) {
    return '$grade ($date)';
  }

  @override
  String get salDueGradeUndecided => '미정';

  @override
  String get salDueCycle => '주기';

  @override
  String get salDueLegalRef => '법령 근거';

  @override
  String get salDueAtomPerformed => '자사 수행 실적';

  @override
  String salDueAtomPerformedValue(String count, String date) {
    return '$count건 (마지막 $date)';
  }

  @override
  String get salDuePastContracts => '과거 계약';

  @override
  String get salDueLookahead => '미리보기 기간';

  @override
  String get salDueOrigin => '등록 방식';

  @override
  String get salDueOriginEnriched => '기존 D-180 리드에 근거 보강';

  @override
  String get salDueOriginAuto => '자동 등록';

  @override
  String get salDueIdempotencyKey => '멱등 키';

  @override
  String get salDueSettingsTitle => '점검 도래 자동 등록 설정';

  @override
  String get salDueEnable => '자동 등록 켜기';

  @override
  String get salDueLookaheadMonths => '미리보기 기간(개월)';

  @override
  String salDueTarget(String type) {
    return '대상: $type';
  }

  @override
  String get salDueSettingsNote =>
      '매일 02:30 (KST) 실행. 도래일이 오늘부터 기간 안인 시설물을 리드로 등록합니다.';

  @override
  String salDueSettingsSaved(String state, String months) {
    return '설정 저장 — $state · $months개월';
  }

  @override
  String get salDueSettings => '설정';

  @override
  String get salDueSettingsEdit => '설정 변경';

  @override
  String get salDueTargetInspections => '대상 점검';

  @override
  String salDuePreviewDone(String candidates, String created) {
    return '미리보기 — 후보 $candidates건 · 등록 예정 $created건';
  }

  @override
  String get salDuePreview => '미리보기';

  @override
  String salDueRunDone(
    String created,
    String enriched,
    String open,
    String contracted,
    String duplicate,
  ) {
    return '실행 — 등록 $created · 보강 $enriched · 진행 중 $open · 수주 $contracted · 중복 $duplicate';
  }

  @override
  String get salDueRunNow => '지금 실행';

  @override
  String get salDueRunResult => '실행 결과';

  @override
  String salDueItemsTitle(String kind, String from, String to, String months) {
    return '$kind — $from ~ $to ($months개월)';
  }

  @override
  String get salDueDisabledBanner => '자동 등록이 꺼져 있습니다. 미리보기만 할 수 있습니다.';

  @override
  String get salDueCandidates => '후보';

  @override
  String get salDueOpenOpps => '진행 중 기회';

  @override
  String get salDueAlready => '이미 등록';

  @override
  String get salDueFacility => '시설물';

  @override
  String get salDueInspection => '점검';

  @override
  String get salDueDaysLeft => '남은 날';

  @override
  String get salDueOpp => '기회';

  @override
  String get salDueReasonEvidence => '사유 · 근거';

  @override
  String salDueLeadsTitle(String count) {
    return '자동 등록된 영업기회 ($count)';
  }

  @override
  String get salDueAllStages => '단계 전체';

  @override
  String get salDueLeadsEmpty => '자동 등록된 영업기회가 없습니다';

  @override
  String get salDueClientOrg => '고객사';

  @override
  String get salDueUnlinked => '미연결';

  @override
  String get salDueEvidence => '근거';

  @override
  String get salDueRuns => '실행 기록';

  @override
  String get salDueRunsEmpty => '실행 기록이 없습니다';

  @override
  String get salDueTrigger => '방식';

  @override
  String get salDueTriggerSchedule => '정기';

  @override
  String get salDueTriggerManual => '수동';

  @override
  String get salDueColEnriched => '보강';

  @override
  String get salDueColOpen => '진행 중';

  @override
  String get salDueColContracted => '수주';

  @override
  String get salDueColDuplicate => '중복';

  @override
  String get salDueAutoSalesTitle => '점검 도래 자동 영업';

  @override
  String get facClass1 => '1종';

  @override
  String get facClass2 => '2종';

  @override
  String get facClass3 => '3종';

  @override
  String get facClassNone => '해당 없음';

  @override
  String get facRegister => '시설물 등록';

  @override
  String get facRegisterLookupOption => '주소 조회(건축물대장 자동 입력)';

  @override
  String get facRegisterManualOption => '수기 입력';

  @override
  String get facLookupTitle => '주소 조회';

  @override
  String get facAddress => '주소';

  @override
  String get facRoadAddress => '도로명 주소';

  @override
  String get facLookupSubmit => '조회';

  @override
  String get facLookupDone => '조회 완료';

  @override
  String facNoTitleSection(String reason) {
    return '대장 표제부 없음 — $reason · 수기 입력으로 계속하세요';
  }

  @override
  String get facPickTitleSection => '표제부 선택';

  @override
  String get facDong => '동';

  @override
  String get facRegisterSubmit => '등록';

  @override
  String facRegisteredLookup(String name, String dong) {
    return '등록 $name $dong';
  }

  @override
  String get facRegisterManualTitle => '시설물 등록 (수기 입력)';

  @override
  String get facBuildingName => '건물 이름';

  @override
  String get facMainPurpose => '주용도';

  @override
  String get facStructure => '구조';

  @override
  String get facGrossFloorAreaM2 => '연면적(m2)';

  @override
  String get facFloorsAbove => '지상 층수';

  @override
  String get facFloorsBelow => '지하 층수';

  @override
  String get facApprovalDate => '사용승인일';

  @override
  String facRegisteredManual(String name, String status) {
    return '등록 $name ($status)';
  }

  @override
  String get facBuildingsTitle => '시설물';

  @override
  String get facServerSearch => '서버 검색(이름 · 주소)';

  @override
  String get facSearch => '검색';

  @override
  String get facBuildingList => '시설물 목록';

  @override
  String get facColName => '이름';

  @override
  String get facGrossFloorArea => '연면적';

  @override
  String get facFloor => '층';

  @override
  String get facStatus => '상태';

  @override
  String get facSource => '출처';

  @override
  String get facClassifyTitle => '법적 분류(시특법) 확정';

  @override
  String get facClassKind => '종별';

  @override
  String get facClassifyNote => '근거 메모';

  @override
  String get facClassifyHint => '확정하면 점검 도래일을 계산합니다';

  @override
  String get facClassifySubmit => '확정';

  @override
  String facClassified(String status) {
    return '분류 확정 → $status';
  }

  @override
  String get facMergeTitle => '중복 시설물 병합 — 이 시설물을 대상에 합칩니다';

  @override
  String get facMergeTarget => '대상(남길 시설물)';

  @override
  String get facReason => '사유';

  @override
  String get facMergeSubmit => '병합';

  @override
  String facMerged(String nodes, String drawings, String grades, String dues) {
    return '병합 — 노드 $nodes · 도면 $drawings · 등급 $grades · 도래 취소 $dues';
  }

  @override
  String get facClassifyButton => '법적 분류 확정';

  @override
  String get facMergeButton => '중복 병합…';

  @override
  String get facBasicInfo => '기본 정보';

  @override
  String get facFloors => '층수';

  @override
  String get facUseRestriction => '사용 제한';

  @override
  String get facYes => '예';

  @override
  String get facNo => '아니오';

  @override
  String get facTabTree => '위치 트리';

  @override
  String get facColNode => '위치 노드';

  @override
  String get facColKind => '종류';

  @override
  String get facColLtreePath => 'ltree 경로';

  @override
  String get facTabGrades => '등급 이력';

  @override
  String get facColGrade => '등급';

  @override
  String get facColInspectionType => '점검 종류';

  @override
  String get facColPerformedOn => '수행일';

  @override
  String get facColPerformer => '수행자';

  @override
  String get facColCorrection => '정정';

  @override
  String facCorrectionOf(String id) {
    return '정정 $id';
  }

  @override
  String get facDuesTitle => '점검 도래';

  @override
  String get facColBaseDate => '기준일';

  @override
  String get facColDueDate => '도래일';

  @override
  String get facColRule => '근거 규칙';

  @override
  String facWithinDays(String days) {
    return '$days일 이내';
  }

  @override
  String get facDueList => '법정 점검 도래 목록';

  @override
  String get facColBuilding => '건물';

  @override
  String eqpLabelIssued(String code) {
    return 'QR 라벨 발급 $code';
  }

  @override
  String eqpLabelDialogTitle(String code) {
    return 'QR 라벨 — $code';
  }

  @override
  String get eqpSignedToken => '서명된 토큰(위조 라벨은 거부):';

  @override
  String get eqpCopy => '복사';

  @override
  String get eqpClose => '닫기';

  @override
  String get eqpEquipmentTitle => '장비';

  @override
  String get eqpTabList => '장비 목록';

  @override
  String get eqpColEquipment => '장비';

  @override
  String get eqpColType => '종류';

  @override
  String get eqpColModel => '모델';

  @override
  String get eqpColEquipmentStatus => '장비 상태';

  @override
  String get eqpColCalStatus => '교정 상태';

  @override
  String get eqpColNextCal => '차기 교정일';

  @override
  String get eqpColDailyRate => '일 손료';

  @override
  String get eqpQrLabel => 'QR 라벨';

  @override
  String get eqpTabCalDue => '교정 만료 임박';

  @override
  String eqpWithinDays(String days) {
    return '$days일 이내';
  }

  @override
  String get eqpColDaysLeft => '남은 일';

  @override
  String get eqpReserve => '장비 예약';

  @override
  String get eqpColProject => '프로젝트';

  @override
  String get eqpFrom => '시작일';

  @override
  String get eqpTo => '종료일';

  @override
  String get eqpReserveSubmit => '예약';

  @override
  String eqpReserved(String status) {
    return '예약 $status';
  }

  @override
  String eqpReservedConditional(String status) {
    return '예약 $status (조건부)';
  }

  @override
  String get eqpNoAlternatives => '대체 장비 없음';

  @override
  String get eqpAlternatives => '대체 장비:';

  @override
  String eqpAlternativeItem(String code, String validUntil, String score) {
    return '· $code (교정 유효 $validUntil, 점수 $score)';
  }

  @override
  String get eqpReservationsTitle => '장비 예약 · 반출';

  @override
  String get eqpReservationList => '예약 목록';

  @override
  String get eqpColPeriod => '기간';

  @override
  String get eqpColStatus => '상태';

  @override
  String eqpStatusConditional(String status) {
    return '$status · 조건부';
  }

  @override
  String get eqpColRequestedBy => '요청';

  @override
  String get eqpConfirmed => '확정';

  @override
  String get eqpApprove => '승인';

  @override
  String get eqpCancel => '취소';

  @override
  String get eqpQrSection => 'QR 반출 · 반납';

  @override
  String get eqpQrInput => 'QR 내용(URL 또는 토큰)';

  @override
  String get eqpScan => '스캔';

  @override
  String get eqpAllowedActions => '가능 동작';

  @override
  String get eqpCheckedOut => '반출 중';

  @override
  String get eqpCheckoutTitle => '반출 — 사전 점검';

  @override
  String get eqpAnvilValue => '앤빌 검정값';

  @override
  String get eqpCheckout => '반출';

  @override
  String eqpCheckedOutMsg(String result, String status) {
    return '반출 $result — $status';
  }

  @override
  String get eqpReturnTitle => '반납 — 사후 점검';

  @override
  String get eqpAbnormal => '이상 있음';

  @override
  String get eqpSymptom => '증상';

  @override
  String get eqpReturn => '반납';

  @override
  String eqpReturnedMsg(String days, String status) {
    return '반납 — 사용 $days일 · $status';
  }

  @override
  String get demSupervisorGapSuffix => ' · 감리자 공백';

  @override
  String get demNoProjects => '해체 · 감리 프로젝트가 없습니다';

  @override
  String get demTitle => '해체 · 감리';

  @override
  String get demWorkPackage => '작업 패키지';

  @override
  String get demTabSupervisors => '감리자';

  @override
  String get demDailyLog => '감리일지';

  @override
  String get demTabDocs => '도서 · 트랜스미털 · 검토의견';

  @override
  String demSupervisorAlert(String kind, String name) {
    return '$kind — $name · 대체 감리자를 정할 때까지 일지 작성이 막힙니다';
  }

  @override
  String get demCredentialExpired => '자격 만료';

  @override
  String get demResigned => '퇴사';

  @override
  String get demSupervisor => '감리원';

  @override
  String get demAssignTitle => '감리원 지정 (HRQ 자격 확인)';

  @override
  String get demRole => '구분';

  @override
  String get demRoleAssistant => '보조';

  @override
  String get demRoleChief => '책임';

  @override
  String get demValidFrom => '시작일';

  @override
  String get demReason => '사유';

  @override
  String get demAssign => '지정';

  @override
  String demAssigned(String name, String role) {
    return '$name $role 감리원 지정';
  }

  @override
  String get demPeriod => '기간';

  @override
  String get demStatus => '상태';

  @override
  String get demQualificationAtAssign => '자격(배정 시 확인)';

  @override
  String get demQualified => '적격';

  @override
  String get demNotQualified => '부적격';

  @override
  String get demRelease => '해제';

  @override
  String get demGoToLogs => '일지 작성 · 정정 →';

  @override
  String demLogDialogTitle(String date) {
    return '감리일지 $date';
  }

  @override
  String get demColDate => '일자';

  @override
  String get demColPhase => '공정';

  @override
  String get demColProgress => '진척';

  @override
  String get demColWorkers => '인원';

  @override
  String get demColAuthor => '작성자';

  @override
  String get demLateSyncSuffix => ' · 늦은 동기화';

  @override
  String get demColLockedAt => '잠금 시각';

  @override
  String get demColContentHash => '내용 해시';

  @override
  String get demColAmendments => '정정';

  @override
  String demAmendmentCount(String total, String pending) {
    return '$total (대기 $pending)';
  }

  @override
  String get demDocsRevisions => '도서 · 리비전';

  @override
  String get demIssueTransmittal => '트랜스미털 발행';

  @override
  String get demColDoc => '도서';

  @override
  String get demColDiscipline => '분야';

  @override
  String get demColRevision => '리비전';

  @override
  String demRevIssued(String rev, String issued) {
    return '$rev (발행 $issued)';
  }

  @override
  String get demColOpenComments => '미결 의견';

  @override
  String get demColIssued => '발행';

  @override
  String get demReviewRequested => '내부 검토 요청';

  @override
  String get demRequestReview => '검토 요청';

  @override
  String get demApprove => '승인';

  @override
  String get demReject => '반려';

  @override
  String get demComments => '검토의견';

  @override
  String get demTransmittalHistory => '트랜스미털 이력';

  @override
  String get demColTransmittalNo => '발행 번호';

  @override
  String get demColPurpose => '목적';

  @override
  String get demColRecipient => '수신';

  @override
  String get demNoApprovedRevisions => '승인된 리비전이 없습니다';

  @override
  String demIssueRevOption(String docNo, String rev, String open) {
    return '$docNo Rev.$rev (미결 의견 $open)';
  }

  @override
  String get demIssueNote =>
      '시공용(FOR_CONSTRUCTION)은 미결 검토의견이 하나라도 있으면 발행되지 않습니다.';

  @override
  String get demIssue => '발행';

  @override
  String demIssued(String no) {
    return '발행 $no';
  }

  @override
  String demCommentsTitle(String docNo, String rev) {
    return '검토의견 — $docNo Rev.$rev';
  }

  @override
  String get demNoComments => '의견 없음';

  @override
  String get demColNo => '번호';

  @override
  String get demColSourceSeverity => '출처 · 중요도';

  @override
  String get demColBody => '내용';

  @override
  String get demColReplies => '회신';

  @override
  String demReplyTitle(String status) {
    return '회신 → $status';
  }

  @override
  String get demReply => '회신';

  @override
  String get demAddComment => '의견 등록';

  @override
  String get demSeverity => '중요도';

  @override
  String get demRegister => '등록';

  @override
  String get demClose => '닫기';

  @override
  String get demSendReplayedSuffix => ' (재전송 — 같은 응답)';

  @override
  String demSendCorrectiveSuffix(String orders) {
    return ' · 시정지시 $orders';
  }

  @override
  String get demSendAmendmentSuffix => ' · 잠긴 일지 — 정정 대기로 저장';

  @override
  String get demSendOffline => '오프라인 — 전송 대기로 남김';

  @override
  String demSendPendingDone(String ok) {
    return '전송 대기분 처리 — 성공 $ok건';
  }

  @override
  String get demLogPageTitle => '감리일지 작성 · 정정';

  @override
  String get demSendPendingNow => '전송 대기분 지금 보내기';

  @override
  String get demSupervisionWorkPackage => '감리 작업 패키지';

  @override
  String get demWriteLog => '일지 작성';

  @override
  String get demProgressPct => '공정률(%)';

  @override
  String get demWorkers => '작업 인원';

  @override
  String get demRemarks => '특기 사항';

  @override
  String demChecklistHeader(String phase, String version, String from) {
    return '점검표 $phase v$version ($from 시행)';
  }

  @override
  String get demChecklistExampleSuffix => ' — ⚠️ 예시 항목';

  @override
  String get demColItem => '항목';

  @override
  String get demPhotoRequiredSuffix => ' (사진 필수)';

  @override
  String get demColResult => '결과';

  @override
  String get demResultPass => '적합';

  @override
  String get demResultFail => '부적합';

  @override
  String get demResultNa => '해당 없음';

  @override
  String get demColSeverity => '부적합 심각도';

  @override
  String demSavedLocally(String id) {
    return '이 기기에 임시 저장 — 작업 ID $id';
  }

  @override
  String get demSaveLocally => '이 기기에 임시 저장';

  @override
  String get demSubmitToServer => '제출(서버 전송)';

  @override
  String demDraftsTitle(String count) {
    return '이 기기의 초안 · 전송 대기 ($count)';
  }

  @override
  String get demNone => '없음';

  @override
  String get demPendingSend => '전송 대기';

  @override
  String get demDraftSaved => '임시 저장됨';

  @override
  String get demColClientOpId => '작업 ID(clientOpId)';

  @override
  String get demColAttempts => '시도';

  @override
  String get demColLastError => '마지막 오류';

  @override
  String get demSend => '보내기';

  @override
  String get demDelete => '지우기';

  @override
  String get demLogList => '일지 목록';

  @override
  String demCorrectionTitle(String date, String status) {
    return '정정 — $date ($status)';
  }

  @override
  String get demRequestCorrection => '정정 요청';

  @override
  String get demNewValue => '새 값';

  @override
  String get demCorrectionNote =>
      '잠긴 일지는 원문을 바꾸지 않고 정정 대기로 남습니다. 요청자 본인은 승인할 수 없습니다.';

  @override
  String get demCorrectionRequested => '정정 요청 등록';

  @override
  String get demNoCorrections => '정정 없음';

  @override
  String get demColRequester => '요청자';

  @override
  String get demColTime => '시각';

  @override
  String get demCorrectionApproved => '정정 승인';

  @override
  String get demCorrectionRejected => '정정 반려';

  @override
  String get hrqEmpNo => '사번';

  @override
  String get hrqName => '이름';

  @override
  String get hrqMaskedName => '이름(가림)';

  @override
  String get hrqStatus => '상태';

  @override
  String get hrqReason => '사유';

  @override
  String get hrqSource => '출처';

  @override
  String get hrqRecordedAt => '기록 시각';

  @override
  String get hrqApprove => '승인';

  @override
  String get hrqReject => '반려';

  @override
  String get hrqCorrect => '정정';

  @override
  String get hrqHistory => '이력';

  @override
  String get hrqRegister => '등록';

  @override
  String get hrqEdit => '수정';

  @override
  String get hrqEnd => '종료';

  @override
  String get hrqOpen => '열기';

  @override
  String get hrqNewRegister => '새로 등록';

  @override
  String get hrqError => '오류';

  @override
  String get hrqCsvUpload => 'CSV 일괄 업로드';

  @override
  String get hrqGoStandardWorkplace => '표준사업장 지표로';

  @override
  String get hrqDisabilityInfo => '장애 정보';

  @override
  String get hrqMonthlyWage => '월 임금';

  @override
  String get hrqDisabilityInput => '장애 정보 입력';

  @override
  String get hrqWageInput => '월 임금 입력';

  @override
  String get hrqEvidenceDoc => '근거 문서';

  @override
  String get hrqHas => '있음';

  @override
  String get hrqNone => '없음';

  @override
  String hrqPersons(String count) {
    return '$count명';
  }

  @override
  String hrqPersonsPct(String count, String pct) {
    return '$count명 · $pct';
  }

  @override
  String get hrqSevere => '중증';

  @override
  String get hrqMild => '경증';

  @override
  String get hrqPass => '충족';

  @override
  String get hrqFail => '미달';

  @override
  String get hrqYearMonth => '연월';

  @override
  String get hrqRecognizedFrom => '인정 시작';

  @override
  String get hrqPaidAmount => '지급액(원)';

  @override
  String get hrqPaidHours => '근로시간';

  @override
  String get hrqHourlyWage => '시간급(원)';

  @override
  String get hrqEmployee => '직원';

  @override
  String hrqRegisteredRev(String rev) {
    return '등록(revision $rev)';
  }

  @override
  String hrqEditedRev(String rev) {
    return '수정(revision $rev)';
  }

  @override
  String hrqEndedRev(String rev) {
    return '종료(revision $rev)';
  }

  @override
  String hrqCorrectedRev(String rev) {
    return '정정(revision $rev)';
  }

  @override
  String get hrqEvtBaseline => '기존 값(이력 시작)';

  @override
  String get hrqSrcManual => '화면 입력';

  @override
  String get hrqSrcCsv => 'CSV 업로드';

  @override
  String get hrqSrcSystem => '시스템';

  @override
  String get hrqSrcBaseline => '기존 값';

  @override
  String get hrqActNoChange => '변경 없음';

  @override
  String get hrqWageErrAmount => '지급액은 0 이상 정수(원)입니다';

  @override
  String get hrqWageErrHours => '근로시간은 0 초과 744 이하입니다';

  @override
  String get hrqWageErrHoursDecimal => '근로시간은 소수 1자리까지입니다';

  @override
  String get hrqWageErrExemptBasis => '최저임금 적용 제외 인가면 인가 근거(번호 · 일자)를 적어 주세요';

  @override
  String get hrqNoEndDate => '종료일 없음';

  @override
  String get hrqEmpActive => '재직';

  @override
  String get hrqEmpLeave => '휴직';

  @override
  String get hrqEmpResignPlanned => '퇴사 예정';

  @override
  String get hrqEmpResigned => '퇴사';

  @override
  String get hrqCredExpired => '만료';

  @override
  String get hrqCredPending => '승인 대기';

  @override
  String hrqCredExpiresIn(String days) {
    return '만료 D-$days';
  }

  @override
  String get hrqPeopleTitle => '인력 · 자격';

  @override
  String get hrqTabRoster => '직원 대장';

  @override
  String get hrqCredential => '자격';

  @override
  String get hrqField => '분야';

  @override
  String get hrqEmployment => '고용';

  @override
  String get hrqRegisteredField => '등록 분야';

  @override
  String get hrqYes => '예';

  @override
  String get hrqHiredOn => '입사';

  @override
  String get hrqResignedOn => '퇴사(예정)';

  @override
  String get hrqAll => '전체';

  @override
  String get hrqCertNo => '번호';

  @override
  String get hrqAcquired => '취득';

  @override
  String get hrqExpiresOn => '만료';

  @override
  String get hrqRejectReason => '반려 사유';

  @override
  String get hrqCredRejectTitle => '자격 반려';

  @override
  String get hrqComplianceTitle => '등록요건 (안전진단전문기관)';

  @override
  String get hrqBaseDate => '기준일';

  @override
  String get hrqComplianceBanner =>
      '⚠️ 예시 기준 — 분야 · 등급별 최소 인원. 퇴사 예정 · 자격 만료를 반영해 1년 앞을 예측합니다.';

  @override
  String hrqComplianceToday(String date) {
    return '오늘 충족 현황 (분야 · 등급별) — $date';
  }

  @override
  String get hrqAllMet => '모두 충족';

  @override
  String hrqShortBy(String count) {
    return '미달 $count명';
  }

  @override
  String get hrqMinGrade => '최소 등급';

  @override
  String get hrqRequired => '필요';

  @override
  String get hrqAssignedEmpNos => '배정 사번';

  @override
  String get hrqShortage => '부족';

  @override
  String get hrqVerdict => '판정';

  @override
  String get hrqBasis => '근거';

  @override
  String get hrqForecastTitle => '1년 예측 (변화점: 퇴사 예정일 · 자격 만료 · 등급 변경 · 규칙 시행일)';

  @override
  String get hrqNoShortfall => '기간 내 미달 없음';

  @override
  String hrqFirstShortfall(String date) {
    return '첫 미달 $date';
  }

  @override
  String get hrqUnitPersons => '명';

  @override
  String get hrqSeriesRequired => '필요 인원(명)';

  @override
  String get hrqSeriesShort => '미달 인원(명)';

  @override
  String get hrqChangePoint => '변화점';

  @override
  String get hrqMonthCloseTitle => 'HRQ 월 마감 (타임시트 인·일)';

  @override
  String get hrqMonthCloseRunTitle => '월 마감 실행 (ADMIN)';

  @override
  String get hrqMonthYm => '월(yyyy-MM)';

  @override
  String get hrqCloseSubmit => '마감';

  @override
  String hrqMonthClosedMsg(String ym, String mandays, String locked) {
    return '$ym 마감 — $mandays 인·일 · 잠금 $locked건';
  }

  @override
  String get hrqMonthCloseRun => '월 마감 실행';

  @override
  String get hrqMonthCloseBanner =>
      '마감한 달의 타임시트는 잠기고(LOCKED), 고치면 다음 열린 달에 조정으로 들어갑니다. 마감 소식은 CST 가 받아 인·일 대사만 합니다(원장에 다시 적지 않음).';

  @override
  String get hrqMonthCloseHistory => '월 마감 이력';

  @override
  String get hrqMonth => '월';

  @override
  String get hrqStOpen => '열림';

  @override
  String get hrqStClosed => '마감';

  @override
  String get hrqStReopened => '재오픈';

  @override
  String get hrqMandays => '인·일';

  @override
  String get hrqClosedAt => '마감';

  @override
  String get hrqReopenedAt => '재오픈';

  @override
  String hrqReopenTitle(String ym) {
    return '재오픈 — $ym';
  }

  @override
  String get hrqReopen => '재오픈';

  @override
  String get hrqTsAddRow => '행 추가';

  @override
  String get hrqProject => '프로젝트';

  @override
  String get hrqDate => '일자';

  @override
  String get hrqWork => '작업';

  @override
  String get hrqHours => '시간';

  @override
  String get hrqAdd => '추가';

  @override
  String hrqTsTitle(String week) {
    return '타임시트 $week';
  }

  @override
  String get hrqPrevWeek => '이전 주';

  @override
  String get hrqThisWeek => '이번 주';

  @override
  String get hrqNextWeek => '다음 주';

  @override
  String hrqTsWeekInput(String total) {
    return '주간 입력 (열린 항목 = 임시저장 · 제출) — 합계 $total시간';
  }

  @override
  String hrqTsDraftSaved(String count) {
    return '임시저장 $count건';
  }

  @override
  String get hrqTsDraft => '임시저장';

  @override
  String hrqTsSubmitted(String count) {
    return '제출 $count건 → PM 승인 대기';
  }

  @override
  String get hrqTsSubmit => '제출';

  @override
  String get hrqTsNoRows => '입력한 행이 없습니다';

  @override
  String get hrqTsDeleteRow => '행 삭제';

  @override
  String hrqTsApproveSection(String count) {
    return '승인 · 정정 (PM · ADMIN) — 선택 $count';
  }

  @override
  String get hrqTsSelectAll => '제출분 전체 선택';

  @override
  String hrqTsApproved(String count) {
    return '승인 $count건';
  }

  @override
  String get hrqTsClosedSection => '승인 · 마감 · 정정된 항목';

  @override
  String hrqTsCorrectTitle(String date, String project) {
    return '정정 — $date $project';
  }

  @override
  String get hrqTsNewHours => '새 시간';

  @override
  String get hrqTsAdjustment => '마감 월 조정(다음 열린 달에 반영)';

  @override
  String hrqTsCorrected(String rev, String status) {
    return '정정 Rev.$rev — $status';
  }

  @override
  String get hrqRevisionHistory => '리비전 이력';

  @override
  String get hrqDisBanner =>
      '장애 정보는 민감정보입니다. 장애 정도는 암호화해 저장하고, 목록에는 보이지 않습니다. 목록 · 상세 · 근거 문서를 열 때마다 조회 기록(감사 로그)이 남습니다.';

  @override
  String get hrqDisRegisteredPeople => '등록된 사람';

  @override
  String get hrqDisOpenConfirm => '장애 정보 목록을 엽니다. 조회 기록이 남습니다. 열까요?';

  @override
  String get hrqDisOpenList => '목록 열기(조회 기록 남음)';

  @override
  String hrqDisRegisteredCount(String count) {
    return '등록된 사람 $count명';
  }

  @override
  String get hrqDisEmpty => '등록된 장애 정보가 없습니다';

  @override
  String get hrqDisEmptySentence => '등록된 장애 정보가 없습니다.';

  @override
  String get hrqRecognizedTo => '인정 끝';

  @override
  String get hrqDisValid => '유효';

  @override
  String get hrqDisInactive => '종료 · 시작 전';

  @override
  String get hrqDetail => '상세';

  @override
  String hrqDisDetailTitle(String empNo, String name) {
    return '$empNo $name 장애 정보(조회 기록됨)';
  }

  @override
  String get hrqSeverity => '장애 정도';

  @override
  String get hrqRecognizedPeriod => '인정 기간';

  @override
  String get hrqDisHistoryTitle => '이력(덮어쓰지 않고 쌓임)';

  @override
  String get hrqNoHistory => '이력 없음';

  @override
  String get hrqKind => '구분';

  @override
  String get hrqDisNoEvidence => '올린 근거 문서가 없습니다';

  @override
  String get hrqFile => '파일';

  @override
  String get hrqFormat => '형식';

  @override
  String get hrqSizeBytes => '크기(byte)';

  @override
  String get hrqUploadedAt => '올린 시각';

  @override
  String get hrqDownload => '받기';

  @override
  String get hrqRecognizedOn => '인정 시작일';

  @override
  String get hrqValidToField => '인정 끝(없으면 빈칸)';

  @override
  String get hrqAttachEvidence => '근거 문서 파일도 올리기(PDF · PNG · JPEG, 5 MB 이하)';

  @override
  String get hrqEditReason => '수정 사유';

  @override
  String get hrqEvidenceSaved => '근거 문서 저장(암호화)';

  @override
  String get hrqDisRegisterTitle => '장애 정보 등록';

  @override
  String get hrqDisRegisterNote => '장애 정도는 암호화해 저장합니다. 등록 뒤 고치면 이력이 남습니다.';

  @override
  String get hrqDisEditTitle => '장애 정보 수정';

  @override
  String get hrqDisEditNote => '지금 값은 이력에 남고 새 revision 이 생깁니다.';

  @override
  String get hrqDisEndTitle => '장애 인정 종료';

  @override
  String get hrqDisEndOn => '종료일(이날까지 장애인으로 셈)';

  @override
  String get hrqEndReason => '종료 사유';

  @override
  String get hrqImpGoInput => '입력 화면으로';

  @override
  String get hrqImpStep1 => '1. 종류 · 파일';

  @override
  String hrqImpWageHelp(String columns) {
    return '칸: $columns. 이미 있는 달은 정정이라 correction_reason 필수. 적용 제외 인가(true)면 exempt_basis 필수.';
  }

  @override
  String hrqImpDisHelp(String columns) {
    return '칸: $columns. severity = SEVERE(중증) · MILD(경증). 이미 등록된 사람은 수정이라 reason 필수. 근거 문서는 CSV 로 못 올립니다 — 장애 정보 입력 화면에서 올리세요.';
  }

  @override
  String get hrqImpTemplate => '양식 받기';

  @override
  String get hrqImpPick => '파일 고르기';

  @override
  String get hrqImpTextLabel => 'CSV 내용(파일을 고르거나 붙여 넣기)';

  @override
  String hrqImpFormulaWarn(String lines) {
    return '⚠️ 수식처럼 보이는 칸이 있는 줄: $lines — 서버가 이 줄을 오류로 돌려줍니다';
  }

  @override
  String get hrqImpPreview => '미리보기';

  @override
  String hrqImpStep2(String kind, String rows, String ok, String errors) {
    return '2. 미리보기 — $kind $rows행 · 정상 $ok · 오류 $errors';
  }

  @override
  String get hrqImpConfirm => '확정';

  @override
  String get hrqImpDiscard => '폐기';

  @override
  String hrqImpErrBanner(String count) {
    return '오류 행 $count개 — 파일을 고친 뒤 다시 미리보기 하세요. 오류가 있으면 확정할 수 없습니다.';
  }

  @override
  String hrqImpRows(String count) {
    return '$count행';
  }

  @override
  String get hrqImpLine => '줄';

  @override
  String get hrqImpAction => '동작';

  @override
  String get hrqImpSummary => '요약';

  @override
  String hrqImpFileRead(String file) {
    return '$file 읽음 — 미리보기를 누르세요';
  }

  @override
  String hrqImpPreviewMsg(String rows, String errors) {
    return '미리보기 $rows행 · 오류 $errors';
  }

  @override
  String hrqImpPreviewDone(String errors) {
    return '미리보기 완료 — 오류 $errors행';
  }

  @override
  String hrqImpConfirmAsk(String count) {
    return '$count행을 저장합니다. 이력이 남고 되돌리려면 다시 정정해야 합니다. 확정할까요?';
  }

  @override
  String hrqImpConfirmed(String applied) {
    return '확정 $applied';
  }

  @override
  String hrqImpConfirmedMsg(String applied) {
    return '확정 — $applied';
  }

  @override
  String get hrqImpDiscarded => '미리보기를 폐기했습니다(서버에 남은 사본도 지움)';

  @override
  String hrqImpAppliedItem(String action, String count) {
    return '$action $count행';
  }

  @override
  String get hrqPrevMonth => '앞 달';

  @override
  String get hrqNextMonth => '다음 달';

  @override
  String hrqWageYmFor(String ym) {
    return '$ym 귀속';
  }

  @override
  String hrqWageSection(String ym, String count, String missing) {
    return '$ym 재직자 $count명 · 임금 없음 $missing명';
  }

  @override
  String get hrqWageExempt => '적용 제외 인가';

  @override
  String get hrqExemptShort => '인가';

  @override
  String get hrqUpdatedAt => '변경 시각';

  @override
  String get hrqPaidHoursField => '근로시간(소정 + 유급, 시간)';

  @override
  String get hrqMinWageExemptField => '최저임금 적용 제외 인가(최저임금법 제7조)';

  @override
  String get hrqExemptBasisField => '인가 근거(인가 번호 · 일자 — 인가면 필수)';

  @override
  String get hrqBasisNoteField => '근거(급여대장 등)';

  @override
  String get hrqCorrectReason => '정정 사유';

  @override
  String hrqWageRegisterTitle(String empNo, String ym) {
    return '$empNo $ym 임금 등록';
  }

  @override
  String hrqWageCorrectTitle(String empNo, String ym) {
    return '$empNo $ym 임금 정정';
  }

  @override
  String hrqWageCorrectNote(String rev) {
    return '지금 값은 이력에 남고 revision $rev 이 생깁니다.';
  }

  @override
  String hrqWageHistoryTitle(String empNo, String ym) {
    return '$empNo $ym 임금 이력';
  }

  @override
  String get hrqSwChkDisabledCount => '장애인 근로자 수';

  @override
  String get hrqSwChkDisabledRatio => '장애인 비율(상시근로자 중)';

  @override
  String get hrqSwChkSevereShare => '중증 비율(장애인 중)';

  @override
  String get hrqSwChkSevereCountRatio => '중증장애인 수(상시근로자 대비)';

  @override
  String get hrqSwChkMinWage => '최저임금 미만 지급 인원';

  @override
  String get hrqSwUnknown => '판단 불가';

  @override
  String get hrqSwExempt => '적용 제외';

  @override
  String hrqSwValRatioReq(String actual, String required, String threshold) {
    return '$actual · 필요 $required명 (기준 $threshold, 소수점 버림)';
  }

  @override
  String hrqSwValSevereCount(String actual, String required, String threshold) {
    return '$actual명 (필요 $required명 · 상시근로자 × $threshold + 구간 가산)';
  }

  @override
  String hrqSwValRatio(String actual, String threshold) {
    return '$actual (기준 $threshold 이상)';
  }

  @override
  String hrqSwValWage(String actual, String threshold) {
    return '$actual명 (시간급 기준 $threshold원)';
  }

  @override
  String hrqSwValCount(String actual, String threshold) {
    return '$actual명 (기준 $threshold명 이상)';
  }

  @override
  String hrqSwBandMin(String min) {
    return '$min명 이상';
  }

  @override
  String hrqSwBandRange(String min, String max) {
    return '$min~$max명';
  }

  @override
  String get hrqSwTitle => '표준사업장 고용 지표';

  @override
  String get hrqSwNoMonths => '계산할 달이 없습니다.';

  @override
  String get hrqSwUnverifiedBanner =>
      '⚠️ 확인 필요 — 요건 수치(인원 · 비율 · 최저임금)는 법령 · 고시 원문과 대조하기 전 값입니다. 판정은 참고용입니다. 재직자는 월말 재직 인원으로 셉니다(법령의 상시근로자 산정과 다를 수 있음).';

  @override
  String hrqSwMonthStatus(String ym) {
    return '$ym 현황';
  }

  @override
  String hrqSwOverallBadge(String status) {
    return '종합 $status';
  }

  @override
  String get hrqSwOverall => '종합';

  @override
  String get hrqSwHeadcount => '상시근로자';

  @override
  String get hrqSwDisabledWorkers => '장애인 근로자';

  @override
  String get hrqSwBelowMin => '최저임금 미만';

  @override
  String get hrqSwWageMissing => '임금 자료 없음';

  @override
  String get hrqSwChecksTitle => '요건별 판정';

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
    return '$label: $value, $status, 기준값 확인 필요';
  }

  @override
  String get hrqSwNeedsCheck => '⚠️ 확인 필요';

  @override
  String get hrqSwTrend => '월별 추이';

  @override
  String get hrqSwRatioPct => '비율(%)';

  @override
  String get hrqSwDisabledRatioPct => '장애인 비율(%)';

  @override
  String get hrqSwSevereSharePct => '중증 비율(%)';

  @override
  String get hrqSwMonthlyTable => '월별 표';

  @override
  String get hrqSwEmployed => '재직';

  @override
  String get hrqSwDisabled => '장애인';

  @override
  String get hrqSwDisabledRatio => '장애인 비율';

  @override
  String get hrqSwSevereShare => '중증 비율';

  @override
  String get hrqSwRoster => '명단';

  @override
  String get hrqSwRulesTitle => '요건 기준값(시행일별)';

  @override
  String get hrqSwItem => '항목';

  @override
  String get hrqSwEffectiveFrom => '시행일';

  @override
  String get hrqSwBand => '상시 구간';

  @override
  String get hrqSwValue => '값';

  @override
  String get hrqSwPlus => '가산';

  @override
  String hrqSwPlusPersons(String count) {
    return '+$count명';
  }

  @override
  String get hrqSwUnit => '단위';

  @override
  String get hrqSwVerified => '확인';

  @override
  String hrqSwVerifiedOn(String date) {
    return '확인됨 $date';
  }

  @override
  String get hrqSwArticle => '조문';

  @override
  String get hrqSwSourceNote => '근거 메모';

  @override
  String hrqSwRosterTitle(String ym) {
    return '$ym 개인별 명단(이름 가림 · 조회 기록됨)';
  }

  @override
  String get hrqSwDisability => '장애';

  @override
  String get hrqSwMinWage => '최저임금';

  @override
  String get hrqSwRosterConfirm =>
      '개인별 명단에는 장애 정보가 있습니다. 열면 조회 기록(감사 로그)이 남습니다. 열까요?';

  @override
  String get aipPageTitle => 'AI Job · 모델';

  @override
  String get aipAll => '전체';

  @override
  String aipJobEvents(String id) {
    return 'Job $id 이벤트';
  }

  @override
  String get aipColService => '서비스';

  @override
  String get aipColStatus => '상태';

  @override
  String get aipColAttempts => '시도';

  @override
  String get aipColProgress => '진행';

  @override
  String get aipColQueuedAt => '대기 시각';

  @override
  String get aipColError => '오류';

  @override
  String get aipCancelRequested => '취소 요청';

  @override
  String get aipCancel => '취소';

  @override
  String get aipModelRegistry => '모델 레지스트리';

  @override
  String get aipColModel => '모델';

  @override
  String get aipColBase => '기반';

  @override
  String get aipColStage => '단계';

  @override
  String get aipColQaApproval => 'QA 승인';

  @override
  String get aipColExecApproval => 'EXEC 승인';

  @override
  String get aipColAliases => '별칭(서비스 · 트래픽)';

  @override
  String get aipColNext => '다음';

  @override
  String aipApprovedMsg(String approver, String to) {
    return '$approver 승인 ($to)';
  }

  @override
  String aipApproveButton(String approver) {
    return '$approver 승인';
  }

  @override
  String aipPromoteTitle(String model) {
    return '단계 전이 — $model';
  }

  @override
  String get aipNextStage => '다음 단계';

  @override
  String get aipCanaryTraffic => 'canary 트래픽(%)';

  @override
  String get aipPromoteSubmit => '전이';

  @override
  String get aipPromoteButton => '단계 전이…';

  @override
  String get aipSuggestions => 'AI 제안';

  @override
  String aipPendingCount(String n) {
    return '결정 대기 ($n)';
  }

  @override
  String aipDecidedCount(String n) {
    return '결정됨 ($n)';
  }

  @override
  String get aipSuggBanner =>
      'AI 결과는 언제나 \"제안\" — 기술자가 수락 · 거절해야 반영됩니다. 마커 없는 사진은 폭 숫자 없이 \"현장 측정 필요\".';

  @override
  String get aipColType => '유형';

  @override
  String get aipColPattern => '패턴';

  @override
  String get aipColWidthMax => '최대폭(mm)';

  @override
  String get aipColLength => '길이(m)';

  @override
  String get aipColConfidence => '신뢰도';

  @override
  String get aipColReason => '사유';

  @override
  String get aipAccept => '수락';

  @override
  String get aipRejectTitle => 'AI 제안 거절';

  @override
  String get aipReject => '거절';

  @override
  String get aipAuditTitle => '추론 감사 (해시 · 메타만 표시)';

  @override
  String get aipAuditTab => '추론 감사';

  @override
  String get aipColTime => '시각';

  @override
  String get droneStatusDraft => '작성';

  @override
  String get droneStatusSubmitted => '제출(승인 대기)';

  @override
  String get droneStatusApproved => '승인';

  @override
  String get droneStatusRejected => '반려';

  @override
  String get droneStatusCompleted => '비행 완료';

  @override
  String get droneStatusCancelled => '취소';

  @override
  String get droneStepSubmitted => '제출';

  @override
  String get droneCheckPilot => '조종자 자격';

  @override
  String get droneCheckInsurance => '기체 보험';

  @override
  String get droneCheckCalibration => '기체 검교정 · 상태';

  @override
  String get droneCheckAuthority => '관할 기관 비행승인';

  @override
  String get droneCheckAltitude => '고도 상한';

  @override
  String get droneCheckReservation => '장비 예약';

  @override
  String get droneCheckCheckout => '장비 반출';

  @override
  String get droneVideoUploading => '업로드 대기';

  @override
  String get droneVideoStored => '보관(WORM)';

  @override
  String get droneVideoRejected => '거부';

  @override
  String get droneGeoTelemetry => '영상 텔레메트리';

  @override
  String get droneGeoInterpolated => '비행 기록 보간';

  @override
  String get droneGeoNone => '위치 없음';

  @override
  String droneCrackText(
    String status,
    String n,
    String pending,
    String linked,
  ) {
    return '균열 검출 $status · 제안 $n(검토 대기 $pending) · 결함 연결 $linked';
  }

  @override
  String get droneFlowNote =>
      '비행계획 → 관할 기관 비행승인 입력(승인번호 · 기간, 외부 기관 API 는 부르지 않음) → 사전 검사(조종자 자격 · 보험 · 검교정 · 예약) → 제출 → 승인(작성자 · 조종자가 아닌 PM) → 비행 기록(실제 시간 · 경로 · 로그 파일) → 영상 업로드 → 프레임 추출 → AI 균열 검토 → 결함 초안. 3D 재구성은 다음 단계입니다.';

  @override
  String get droneNoDrones => '드론(UAV) 장비가 없습니다 — 장비 · 교정 화면에서 등록하세요';

  @override
  String get droneCreatePlan => '비행계획 등록';

  @override
  String get droneAircraft => '기체';

  @override
  String get droneSite => '현장';

  @override
  String get droneFacility => '시설물';

  @override
  String get dronePurpose => '목적';

  @override
  String get droneFlightDate => '비행일(KST)';

  @override
  String get droneStartHhmm => '시작 (HH:mm)';

  @override
  String get droneEndHhmm => '종료 (HH:mm)';

  @override
  String get droneMaxAltM => '최대 고도(m)';

  @override
  String get droneArea => '비행 구역 (경도,위도; … 3점 이상)';

  @override
  String get droneReservationLink => '장비 예약 연결';

  @override
  String get droneNotLinked => '연결 안 함';

  @override
  String get droneRegister => '등록';

  @override
  String get droneCreateNote => '조종자는 등록하는 사람(본인)입니다. 검사 결과는 등록 뒤 상세 화면에서 봅니다.';

  @override
  String get droneCheckFormat => '날짜 · 시각 · 구역 형식을 확인하세요';

  @override
  String get dronePlansTitle => '드론 점검 · 비행계획';

  @override
  String dronePlansCount(String n) {
    return '비행계획 ($n)';
  }

  @override
  String get droneRefresh => '새로고침';

  @override
  String get droneNoPlans => '비행계획이 없습니다';

  @override
  String get droneColPlannedFrom => '계획 시작(KST)';

  @override
  String get droneColAltM => '고도(m)';

  @override
  String get droneColAuthorityNo => '관할 승인번호';

  @override
  String get droneColStatus => '상태';

  @override
  String get droneAuthorityTitle => '관할 기관 비행승인 입력';

  @override
  String get droneAuthorityName => '관할 기관';

  @override
  String get droneApprovalNo => '승인번호';

  @override
  String get droneApprovalFrom => '승인 시작일(KST)';

  @override
  String get droneApprovalTo => '승인 종료일(KST, 그날 끝까지)';

  @override
  String get dronePhotoPermitNo => '항공촬영 허가번호';

  @override
  String get droneEnter => '입력';

  @override
  String get droneAuthorityNote =>
      '외부 기관 시스템은 부르지 않습니다. 받은 승인서의 번호 · 기간을 그대로 적습니다.';

  @override
  String get droneAuthorityEntered => '관할 기관 승인 입력';

  @override
  String get droneRejectTitle => '비행계획 반려';

  @override
  String get droneReason => '사유';

  @override
  String get droneReject => '반려';

  @override
  String get droneCancelConfirm => '이 비행계획을 취소할까요?';

  @override
  String get droneCancelOk => '취소하기';

  @override
  String get droneFlightRecord => '비행 기록';

  @override
  String get droneTakeoffHhmm => '이륙 (HH:mm)';

  @override
  String get droneLandingHhmm => '착륙 (HH:mm)';

  @override
  String get droneTrack => '비행 경로 (경도,위도,고도; …)';

  @override
  String get droneMaxAltOptional => '최대 고도(m, 비우면 경로 최댓값)';

  @override
  String get droneAttachLog => '로그 파일(PDF · 이미지 · CSV · DAT) 첨부';

  @override
  String get droneRecordSubmit => '기록';

  @override
  String get droneRecordNote =>
      '조종자 본인만 기록할 수 있습니다. 구역 밖 · 승인 기간 밖 비행은 경고로 남습니다.';

  @override
  String get droneCheckTrackFormat => '시각 · 경로 형식을 확인하세요';

  @override
  String droneRecordedWarn(String warnings) {
    return '비행 기록 (경고: $warnings)';
  }

  @override
  String droneVideoStoredMsg(String file) {
    return '영상 보관 · 프레임 추출 요청 — $file';
  }

  @override
  String dronePlanTitle(String site) {
    return '비행계획 — $site';
  }

  @override
  String get dronePlanKst => '계획(KST)';

  @override
  String get droneMaxAlt => '최대 고도';

  @override
  String get dronePilot => '조종자';

  @override
  String get droneReservation => '예약';

  @override
  String get droneAuthority => '관할 승인';

  @override
  String get droneNotEntered => '미입력';

  @override
  String get droneRejectReason => '반려 사유';

  @override
  String get dronePreChecks => '사전 검사';

  @override
  String droneBlockingItems(String items) {
    return '제출 · 승인을 막는 항목: $items';
  }

  @override
  String droneCheckWarnTitle(String check) {
    return '$check (참고)';
  }

  @override
  String get droneAuthorityButton => '관할 기관 승인 입력…';

  @override
  String get droneSubmit => '제출';

  @override
  String get droneApprove => '승인';

  @override
  String get droneRejectButton => '반려…';

  @override
  String get droneRecordButton => '비행 기록…';

  @override
  String get droneCancelPlan => '계획 취소';

  @override
  String get droneFourEyes => '작성자 · 조종자는 승인할 수 없습니다(4-eyes) — 다른 PM 이 승인합니다.';

  @override
  String get droneTakeoffLanding => '이륙 ~ 착륙(KST)';

  @override
  String get droneActualTime => '실제 비행 시간';

  @override
  String droneMinutes(String n) {
    return '$n 분';
  }

  @override
  String get droneOutOfArea => '구역 이탈';

  @override
  String get droneExists => '있음';

  @override
  String get droneNone => '없음';

  @override
  String get droneOutsidePeriod => '승인 기간 밖';

  @override
  String get droneYes => '예';

  @override
  String get droneNo => '아니오';

  @override
  String get droneLogFile => '로그 파일';

  @override
  String droneVideosCount(String n) {
    return '드론 영상 ($n)';
  }

  @override
  String get droneUploadVideo => '영상 업로드 · 프레임 추출';

  @override
  String get droneNoVideos => '올린 영상이 없습니다';

  @override
  String get droneVideosAfterRecord => '비행 기록을 남긴 뒤 영상을 올립니다';

  @override
  String get droneColFile => '파일';

  @override
  String get droneColSizeB => '크기(B)';

  @override
  String get droneColExtract => '추출';

  @override
  String get droneFrame => '프레임';

  @override
  String get droneHistory => '이력';

  @override
  String get droneColTimeKst => '시각(KST)';

  @override
  String get droneColAction => '동작';

  @override
  String get droneColActor => '처리자';

  @override
  String droneVideoTitle(String file) {
    return '드론 영상 — $file';
  }

  @override
  String get droneSize => '크기';

  @override
  String get droneRecordedAt => '촬영 시작(KST)';

  @override
  String get droneFlight => '비행';

  @override
  String get droneNoFlightLink => '비행 기록 연결 없음(위치 = 텔레메트리만)';

  @override
  String get droneExtract => '프레임 추출';

  @override
  String get droneNotRequested => '요청 전';

  @override
  String droneExtractInfo(String job, String ms, String max) {
    return '$job (간격 $ms ms · 최대 $max장)';
  }

  @override
  String get droneRejectedReason => '거부 사유';

  @override
  String get droneExtractRequested => '프레임 추출 요청';

  @override
  String get droneExtracting =>
      '프레임 추출 중 — 워커(ffmpeg)가 꺼져 있으면 \"대기\" 로 남습니다. 새로고침으로 확인하세요.';

  @override
  String droneFramesCount(String n) {
    return '프레임 ($n)';
  }

  @override
  String get droneNoFrames => '추출된 프레임이 없습니다';

  @override
  String get droneAiReview => 'AI 검토 →';

  @override
  String droneFrameReviewTitle(String index) {
    return '드론 프레임 AI 검토 — #$index';
  }

  @override
  String droneMemoBanner(String memo) {
    return '결함 초안 메모에 남길 위치: $memo';
  }

  @override
  String get droneNoRounds =>
      '이 프로젝트에 현장조사 회차가 없습니다 — 결함 초안을 넣을 회차를 먼저 만드세요(조사 회차 · 구역 설정)';

  @override
  String get droneRoundLabel => '결함 초안을 넣을 조사 회차';

  @override
  String droneRoundText(String no, String type, String status) {
    return '$no회차 · $type · $status';
  }

  @override
  String get crackStageUndecided => '결정 전';

  @override
  String get crackStageNotQueued => '라벨 큐 미등록';

  @override
  String get crackStageLabelQueue => '라벨 큐(검수 대기)';

  @override
  String get crackStageAdjudicated => '검수 승인(커밋 대기)';

  @override
  String get crackStageDiscarded => '검수 반려';

  @override
  String get crackStageCommitted => '데이터셋 커밋(학습 가능)';

  @override
  String get crackBlockerNoConsent => '프로젝트 학습 동의 없음';

  @override
  String get crackBlockerBlur => '얼굴 · 번호판 가림 미완료';

  @override
  String get crackBlockerSample => '수락은 표본(20%)만 라벨 큐';

  @override
  String get crackTitle => 'AI 균열 검토';

  @override
  String get crackBanner =>
      'AI 결과는 \"제안\" 입니다. 기술자가 수락 · 수정 · 거절해야 결함 초안 · 보고서에 들어갑니다. 마커 없는 사진은 폭 숫자 없이 \"현장 측정 필요\" 로 표시됩니다.';

  @override
  String get crackRound => '조사 회차';

  @override
  String crackRoundText(String no, String type, String status) {
    return '$no회차 · $type · $status';
  }

  @override
  String crackVerifiedPhotos(String n) {
    return '검증된 현장 사진 ($n)';
  }

  @override
  String get crackNoPhotos =>
      '해시 검증(VERIFIED)이 끝난 사진이 없습니다 — 현장 앱에서 사진을 올린 뒤 다시 보세요';

  @override
  String get crackColDefect => '결함';

  @override
  String get crackColKind => '종류';

  @override
  String get crackColTaken => '촬영';

  @override
  String get crackColSizeB => '크기(B)';

  @override
  String get crackReviewing => '검토 중';

  @override
  String get crackReview => '검토';

  @override
  String crackDetectRequested(String status) {
    return '균열 검출 요청 — $status';
  }

  @override
  String crackDetectRequestedQueue(String status, String position) {
    return '균열 검출 요청 — $status (대기 순번 $position)';
  }

  @override
  String get crackJobs => '균열 검출 Job';

  @override
  String get crackRequest => '균열 검출 요청';

  @override
  String get crackRefresh => '새로고침';

  @override
  String crackPendingJobs(String n) {
    return '처리 중인 Job $n건 — AI 워커가 꺼져 있으면 \"대기\" 로 남습니다(ERP 다른 기능은 그대로). 새로고침으로 결과를 확인하세요.';
  }

  @override
  String get crackNoJobs => '아직 검출 요청이 없습니다';

  @override
  String get crackColService => '서비스';

  @override
  String get crackColStatus => '상태';

  @override
  String get crackColAttempts => '시도';

  @override
  String get crackColRequested => '요청';

  @override
  String get crackColError => '오류';

  @override
  String crackSuggestionsCount(String n) {
    return 'AI 제안 ($n)';
  }

  @override
  String get crackNoSuggestions =>
      '제안이 없습니다 — 검출이 끝나면 박스 · 유형 · 균열폭이 사진 위에 표시됩니다.';

  @override
  String get crackColType => '유형';

  @override
  String get crackColWidthMax => '최대폭(mm)';

  @override
  String get crackColConfidence => '신뢰도';

  @override
  String get crackColDraft => '결함 초안';

  @override
  String get crackLinked => '✓ 연결';

  @override
  String get crackMeasureOnSite => '현장 측정 필요';

  @override
  String get crackImageFailed => '사진 원본을 불러오지 못했습니다(박스 위치만 표시)';

  @override
  String get crackImageLoading => '사진 불러오는 중…';

  @override
  String get crackImageSemantic => '균열 사진 원본(AI 제안 박스 아래)';

  @override
  String crackBoxSemantic(String label) {
    return 'AI 제안 박스 $label';
  }

  @override
  String get crackModifyTitle => 'AI 제안 수정 후 수락';

  @override
  String get crackDefectType => '결함 유형';

  @override
  String get crackTypeCrack => '균열';

  @override
  String get crackTypeSpall => '박락';

  @override
  String get crackTypeScaling => '박리';

  @override
  String get crackTypeEfflorescence => '백태';

  @override
  String get crackTypeRebar => '철근 노출';

  @override
  String get crackTypeLeak => '누수';

  @override
  String get crackWidthMaxField => '최대 균열폭(mm)';

  @override
  String get crackLengthM => '길이(m)';

  @override
  String get crackPatternField => '균열 패턴';

  @override
  String get crackBboxField => '박스 px (위 행,왼쪽 열,아래 행,오른쪽 열)';

  @override
  String get crackDescription => '설명';

  @override
  String get crackModifyReason => '수정 사유';

  @override
  String get crackModifySubmit => '수정 수락';

  @override
  String get crackModifyNote =>
      '바뀐 항목만 서버에 보냅니다(전 · 후가 피드백 diff 로 남고, 동의 · 가림이 끝난 사진은 라벨 큐로 갑니다).';

  @override
  String get crackNoChange => '바뀐 값이 없습니다 — 그대로면 \"수락\" 을 누르세요';

  @override
  String crackModifiedMsg(String fields) {
    return '수정 수락 ($fields)';
  }

  @override
  String get crackRejectTitle => 'AI 제안 거절';

  @override
  String get crackReason => '사유';

  @override
  String get crackReject => '거절';

  @override
  String get crackNoZones => '결함을 넣을 열린 구역이 없습니다';

  @override
  String get crackDraftTitle => '결함 초안 만들기';

  @override
  String get crackZone => '구역';

  @override
  String get crackDraftSubmit => '초안 만들기';

  @override
  String get crackDraftNote =>
      '수락한 값(측정 방법 AI)으로 FLD 결함을 만들고 이 제안에 연결합니다. 도면 위치는 현장 앱에서 보정하세요.';

  @override
  String get crackDraftOpRejected => '결함 초안 op 거부';

  @override
  String crackDraftLinked(String id) {
    return '결함 초안 연결 — $id';
  }

  @override
  String crackSuggestionId(String id) {
    return '제안 $id';
  }

  @override
  String get crackPattern => '패턴';

  @override
  String get crackWidthMax => '최대폭';

  @override
  String get crackLength => '길이';

  @override
  String get crackScale => '스케일';

  @override
  String get crackAccept => '수락';

  @override
  String get crackModifyButton => '수정…';

  @override
  String get crackRejectButton => '거절…';

  @override
  String crackDecision(String decision, String at) {
    return '결정: $decision · $at';
  }

  @override
  String crackDecisionReason(String decision, String reason, String at) {
    return '결정: $decision · $reason · $at';
  }

  @override
  String get crackDraftButton => '결함 초안 만들기…';

  @override
  String get crackDraftNone => '결함 초안: 아직 없음';

  @override
  String crackDraftLinkedInfo(String id) {
    return '결함 초안: $id (FLD 결함 — 현장조사 화면에서 위치 · 사진 보정)';
  }

  @override
  String get crackTrainingPath => '학습 데이터 경로';

  @override
  String crackLabelTask(String id, String status, String score) {
    return '라벨 과제 $id · $status · 우선순위 $score';
  }

  @override
  String get crackEligibleYes => '학습 가능(training_eligible): 예 — 데이터셋 커밋됨';

  @override
  String get crackEligibleNo =>
      '학습 가능(training_eligible): 아니오 — 검수 승인 뒤 데이터셋 커밋 때만 예';

  @override
  String get labelingCrackNone => '균열 없음';

  @override
  String get labelingCrackHorizontal => '가로 균열';

  @override
  String get labelingCrackVertical => '세로 균열';

  @override
  String get labelingCrackDiagonal => '대각선 균열';

  @override
  String get labelingCrackMap => '망상(그물) 균열';

  @override
  String get labelingCrackOther => '기타';

  @override
  String get labelingConfLow => '낮음';

  @override
  String get labelingConfMedium => '보통';

  @override
  String get labelingConfHigh => '높음';

  @override
  String get labelingStatusOpen => '대기';

  @override
  String get labelingStatusInProgress => '작업 중';

  @override
  String get labelingStatusSubmitted => '제출(검수 대기)';

  @override
  String get labelingStatusAgreed => '이중 라벨 합의';

  @override
  String get labelingStatusAdjudication => '불일치(검수 필요)';

  @override
  String get labelingStatusDone => '승인';

  @override
  String get labelingStatusDiscarded => '반려';

  @override
  String get labelingStepLocate => '1. 균열 위치 표시';

  @override
  String get labelingStepType => '2. 균열 유형 고르기';

  @override
  String get labelingStepConfidence => '3. 확신도 고르기';

  @override
  String get labelingStepConfirm => '4. 확인 · 제출';

  @override
  String labelingBoxDescribe(
    String n,
    String x0,
    String x1,
    String y0,
    String y1,
  ) {
    return '박스 $n: 가로 $x0 ~ $x1, 세로 $y0 ~ $y1';
  }

  @override
  String get labelingProblemType => '균열 유형을 고르세요.';

  @override
  String get labelingProblemConfidence => '확신도를 고르세요.';

  @override
  String get labelingProblemNoneWithBox => '균열 없음에는 박스를 넣지 않습니다. 박스를 지우세요.';

  @override
  String get labelingProblemNoBox => '균열 위치를 박스로 1개 이상 표시하세요.';

  @override
  String labelingWorkload(String n, String minutes) {
    return '오늘 제출 $n건 · 작업 $minutes분';
  }

  @override
  String get labelingAgreementNone => '제출이 2건이 아니라 비교하지 않습니다.';

  @override
  String get labelingSameType => '유형 같음';

  @override
  String get labelingDiffType => '유형 다름';

  @override
  String labelingAgreement(
    String same,
    String iou,
    String minIou,
    String result,
  ) {
    return '$same · $iou (기준 $minIou) → $result';
  }

  @override
  String get labelingAgreed => '합의';

  @override
  String get labelingDisagreed => '불일치';

  @override
  String labelingOpened(String step) {
    return '과제를 열었습니다. $step.';
  }

  @override
  String get labelingNoTask => '지금 받을 과제가 없습니다. 잠시 뒤 다시 누르세요.';

  @override
  String get labelingSubmittedOk => '제출했습니다';

  @override
  String get labelingSubmittedNext =>
      '제출했습니다. 다음 과제를 받으려면 \"다음 과제 받기\" 를 누르세요.';

  @override
  String get labelingReleaseConfirm => '이 과제를 반납할까요? 다른 사람이 이어서 합니다.';

  @override
  String get labelingRelease => '반납';

  @override
  String get labelingReleasedOk => '반납했습니다';

  @override
  String get labelingReleasedSay => '반납했습니다.';

  @override
  String labelingSayType(String type) {
    return '균열 유형: $type.';
  }

  @override
  String labelingSayConfidence(String confidence) {
    return '확신도: $confidence.';
  }

  @override
  String labelingBoxRemoved(String n, String left) {
    return '박스 $n 을 지웠습니다. 남은 박스 $left개.';
  }

  @override
  String get labelingFirstCorner => '첫 꼭짓점을 찍었습니다. 맞은편 꼭짓점을 누르세요.';

  @override
  String get labelingBoxTooSmallRetry => '박스가 너무 작아 넣지 않았습니다. 다시 두 점을 누르세요.';

  @override
  String labelingBoxAdded(String box) {
    return '$box 을 넣었습니다.';
  }

  @override
  String get labelingAddByNumbersTitle => '좌표로 박스 넣기(%)';

  @override
  String get labelingLeftX => '왼쪽 가로 위치 %';

  @override
  String get labelingTopY => '위쪽 세로 위치 %';

  @override
  String get labelingRightX => '오른쪽 가로 위치 %';

  @override
  String get labelingBottomY => '아래쪽 세로 위치 %';

  @override
  String get labelingInsert => '넣기';

  @override
  String get labelingBoxTooSmall => '박스가 너무 작습니다. 한 변이 1 % 이상이어야 합니다.';

  @override
  String get labelingTodayWorkload => '오늘 작업량';

  @override
  String labelingBreakBanner(String every) {
    return '$every분 넘게 일했습니다. 10분 쉬고 오세요. 쉬는 동안 과제는 그대로 남습니다.';
  }

  @override
  String get labelingRested => '쉬었습니다';

  @override
  String get labelingBreakRecorded => '휴식 시간을 기록했습니다.';

  @override
  String labelingStatusSemantics(String status) {
    return '안내: $status';
  }

  @override
  String get labelingClaimSection => '과제 받기';

  @override
  String get labelingClaimInfo =>
      '과제는 한 번에 1건씩 받습니다. 사진은 얼굴 · 번호판을 가린 뒤에만 보입니다.';

  @override
  String get labelingClaimNext => '다음 과제 받기 (N)';

  @override
  String labelingTaskTitle(String id, String mode) {
    return '과제 $id · $mode';
  }

  @override
  String get labelingDual => '이중 라벨(2명)';

  @override
  String get labelingSingle => '단일 라벨';

  @override
  String get labelingPrevKey => '이전 (Esc)';

  @override
  String get labelingSubmitKey => '제출 (Ctrl+Enter)';

  @override
  String get labelingNextKey => '다음 (Ctrl+Enter)';

  @override
  String get labelingLocateInfo =>
      '균열 양 끝을 감싸도록 사진 위를 두 번 누르세요(왼쪽 위 → 오른쪽 아래, 순서는 상관없음). 균열이 없으면 \"균열 없음\" 을 누릅니다.';

  @override
  String labelingImageSemantics(String n) {
    return '과제 사진. 두 번 눌러 박스를 만듭니다. 지금 박스 $n개.';
  }

  @override
  String labelingImageSemanticsPending(String n) {
    return '과제 사진. 두 번 눌러 박스를 만듭니다. 지금 박스 $n개. 첫 꼭짓점이 찍혀 있습니다.';
  }

  @override
  String get labelingImageFailed =>
      '사진을 불러오지 못했습니다. 좌표 입력이나 \"균열 없음\" 을 쓸 수 있습니다.';

  @override
  String get labelingAddByNumbers => '좌표로 박스 넣기';

  @override
  String labelingRemoveBox(String n) {
    return '박스 $n 지우기';
  }

  @override
  String get labelingCrackType => '균열 유형';

  @override
  String get labelingConfidence => '확신도';

  @override
  String get labelingBoxes => '박스';

  @override
  String get labelingNotChosen => '아직 고르지 않음';

  @override
  String labelingBoxCount(String n) {
    return '$n개';
  }

  @override
  String get labelingCanSubmit => '제출할 수 있습니다.';

  @override
  String get labelingShortcuts => '키보드 단축키';

  @override
  String get labelingShortcutHelp =>
      'N 다음 과제 · 1~6 균열 유형 · Q 낮음 · W 보통 · E 높음 · Delete 마지막 박스 지우기 · Ctrl+Enter 다음 단계 · 제출 · Esc 이전 단계. Tab 으로 버튼을 옮겨 다니고 Enter · Space 로 누릅니다.';

  @override
  String get labelingLetterKeys => '한 글자 단축키 쓰기(N · 1~6 · Q W E)';

  @override
  String get labelingLetterKeysHint => '음성 입력 · 스위치 기기를 쓰면 끄세요.';

  @override
  String get labelingAllBeforeDecision => '판정 전 전부';

  @override
  String get labelingQueue => '라벨 큐';

  @override
  String get labelingTask => '과제';

  @override
  String get labelingStatus => '상태';

  @override
  String get labelingPriority => '우선순위';

  @override
  String get labelingLabeler => '라벨러';

  @override
  String get labelingSubmitted => '제출';

  @override
  String get labelingBlur => '블러';

  @override
  String get labelingBlurDone => '완료';

  @override
  String get labelingBlurNotDone => '미완료';

  @override
  String get labelingSource => '출처';

  @override
  String get labelingOpen => '열기';

  @override
  String labelingTaskId(String id) {
    return '과제 $id';
  }

  @override
  String get labelingDualLabel => '이중 라벨';

  @override
  String get labelingYesTwo => '예(2명)';

  @override
  String get labelingNoOne => '아니오(1명)';

  @override
  String get labelingGuideline => '지침';

  @override
  String get labelingFirstSubmitter => '첫 제출자';

  @override
  String get labelingAssign => '라벨러 할당';

  @override
  String get labelingLabelerIdField => '라벨러 직원 ID(UUID)';

  @override
  String get labelingMakeDual => '이중 라벨(2명)로 바꾸기';

  @override
  String get labelingAssignSubmit => '할당';

  @override
  String get labelingAssigned => '할당했습니다';

  @override
  String labelingCompare(String text) {
    return '제출 비교: $text';
  }

  @override
  String get labelingSlot => '자리';

  @override
  String get labelingPolygons => '다각형';

  @override
  String get labelingDurationSec => '걸린 시간(초)';

  @override
  String get labelingApprovedWith => '이 제출로 승인했습니다';

  @override
  String labelingApproveSlot(String slot) {
    return '이 라벨로 승인(자리 $slot)';
  }

  @override
  String get labelingApproved => '승인했습니다';

  @override
  String get labelingApprove => '승인';

  @override
  String get labelingReject => '반려';

  @override
  String get labelingRejectReason => '반려 사유(라벨러에게 전할 말)';

  @override
  String get labelingRejected => '반려했습니다';

  @override
  String labelingDecided(String result, String at) {
    return '판정 완료: $result · $at';
  }

  @override
  String get labelingDecisionApproved => '승인';

  @override
  String get labelingDecisionRejected => '반려';

  @override
  String get fldMatchKpiStale => '오래된 미해결';

  @override
  String fldMatchStaleTitle(int count) {
    return '오래된 미해결 ($count) — 직전보다 오래된 회차에서 접근 불가로 남은 결함';
  }

  @override
  String get fldMatchStaleIntro =>
      '직전 회차보다 오래된 회차의 결함 가운데 마지막 승계 상태가 접근 불가이고 그 뒤 연결도 보수 · 미발견 지정도 없는 결함입니다. 이번 회차에서 다시 지정해야 회차 마지막 구역을 잠글 수 있습니다(BR-FLD-005). 같은 균열을 이번 회차에서 찾았으면 그 결함의 진행 추적에서 연결하세요.';

  @override
  String get fldMatchStaleEmpty => '오래된 미해결 결함이 없습니다';

  @override
  String get fldMatchColLastCarryRound => '접근 불가 지정 회차';

  @override
  String get fldMatchColLastCarryReason => '그때 사유';

  @override
  String get fldAdmIssueStaleOpen => '오래된 미해결';

  @override
  String fldAdmCarryStaleNote(int count) {
    return '직전보다 오래된 회차에서 접근 불가로 남은 결함 $count건도 이번 회차에서 승계 상태를 다시 정해야 합니다.';
  }

  @override
  String fldAdmLockedWithWarnings(int count) {
    return '구역 잠금 — 승계 미지정 $count건은 설정(lock-requires-carry=false)으로 통과했고 감사 로그에 남았습니다';
  }

  @override
  String inboxHrqDisabilityExpiringTitle(int count, int days) {
    return '$count명 · $days일 안 인정 끝';
  }

  @override
  String authOidcError(String error) {
    return 'OIDC 오류: $error';
  }

  @override
  String authSessionExpired(String error) {
    return '로그인이 만료되었습니다. 다시 로그인하세요($error)';
  }

  @override
  String authLoginFailed(String error) {
    return 'OIDC 로그인 실패: $error';
  }

  @override
  String get authOidcUnsupported => '이 플랫폼에서는 OIDC 로그인을 지원하지 않습니다(dev 모드 사용)';

  @override
  String get authStateMismatch => 'state 불일치';

  @override
  String authTokenExchangeFailed(String status) {
    return '토큰 교환 실패 HTTP $status';
  }

  @override
  String get authNoCode => '로그인 응답에 code 가 없습니다';

  @override
  String authRefreshRejected(String status) {
    return 'refresh 거절 HTTP $status';
  }

  @override
  String get authNoRefreshToken => 'refresh token 없음';

  @override
  String authRefreshFailed(String status) {
    return '토큰 갱신 실패 HTTP $status';
  }

  @override
  String get cstPerCloseDialog => '회계 마감 (ADMIN)';

  @override
  String get cstPerMonthField => '월(yyyy-MM)';

  @override
  String get cstPerClose => '마감';

  @override
  String cstPerClosed(String ym) {
    return '$ym 마감';
  }

  @override
  String cstPerCloseBlocked(String blockers) {
    return '마감 불가 — $blockers';
  }

  @override
  String cstPerReopenDialog(String ym) {
    return '회계 재오픈 (SYSADMIN · 사유 필수) — $ym';
  }

  @override
  String get cstPerReason => '사유';

  @override
  String get cstPerReopen => '재오픈';

  @override
  String get cstPerTitle => '원가 회계기간 (CST)';

  @override
  String get cstPerCloseBtn => '회계 마감';

  @override
  String get cstPerBanner =>
      '마감 조건: HRQ 월 마감 수신 + HRQ↔CST 인·일 대사 MATCHED. 마감한 달에 들어오는 원가는 다음 열린 달로 넘어갑니다.';

  @override
  String get cstPerListTitle => '회계기간 · 대사 결과';

  @override
  String get cstPerColMonth => '월';

  @override
  String get cstPerColStatus => '상태';

  @override
  String get cstPerColHrqClosed => 'HRQ 마감 수신';

  @override
  String get cstPerColRecon => '대사';

  @override
  String get cstPerColHrqMandays => 'HRQ 인·일';

  @override
  String get cstPerColCstMandays => 'CST 인·일';

  @override
  String get cstPerColDiff => '차이';

  @override
  String get cstPerColCloseReopen => '마감 / 재오픈';

  @override
  String cstPerReconDetail(String ym) {
    return '$ym 대사 상세';
  }

  @override
  String get cstPerTime => '시각';

  @override
  String get cstPerNoDiff => '차이 없음';

  @override
  String get cstPerColProject => '프로젝트';

  @override
  String get cstPerColEngineer => '기술자';

  @override
  String get cstPerColGrade => '등급';

  @override
  String get cstPerColWork => '업무';

  @override
  String get cstPerNoRecon => '대사 결과 없음';

  @override
  String get cstLedTitle => '원가 원장 · EVM';

  @override
  String get cstLedQuery => '조회';

  @override
  String cstLedEvmTrend(String n) {
    return 'EVM 추이 (일별 스냅샷 $n)';
  }

  @override
  String get cstLedNoSnapshots => '스냅샷 없음';

  @override
  String get cstLedYWon => '원';

  @override
  String get cstLedPv => 'PV 계획가치';

  @override
  String get cstLedEv => 'EV 획득가치';

  @override
  String get cstLedAc => 'AC 실제원가';

  @override
  String get cstLedYIndex => '지수';

  @override
  String get cstLedLedgerTitle => '원가 원장 (append-only · 정정은 역분개 + 새 줄)';

  @override
  String get cstFxeSubcontract => '외주(현지)';

  @override
  String get cstFxeTravel => '여비';

  @override
  String get cstFxeLodging => '숙박';

  @override
  String get cstFxeVehicle => '차량';

  @override
  String get cstFxeEquipUse => '장비 사용';

  @override
  String get cstFxeMaterialTest => '재료 시험';

  @override
  String get cstFxeDrone => '드론';

  @override
  String get cstFxePrinting => '인쇄';

  @override
  String get cstFxeOther => '기타';

  @override
  String cstRateCurOption(String code, String name, String digits) {
    return '$code · $name (소수 $digits자리)';
  }

  @override
  String get cstRateDialog => '환율 입력 (수동 · 재무/경영지원)';

  @override
  String get cstRateCurrency => '통화';

  @override
  String get cstRateDate => '환율 일자';

  @override
  String get cstRateKrwPerUnit => '1 단위당 KRW (소수 6자리까지)';

  @override
  String get cstRateKrwHint => '예: 1390.25 · VND 0.054712';

  @override
  String get cstRateSource => '출처';

  @override
  String get cstRateSourceHint => '예: 수동 · 합성 고시표 2026-12-01 매매기준율';

  @override
  String get cstRateMemo => '메모';

  @override
  String get cstRateSubmit => '입력';

  @override
  String get cstRateNote => '저장한 환율은 고칠 수 없습니다. 틀리면 같은 통화 · 일자로 새 값을 넣습니다(정정).';

  @override
  String get cstRateTitle => '다통화 원가 · 환율';

  @override
  String get cstRateBanner =>
      '해외 실적(동티모르 USD · 베트남 VND · 키르기스스탄 KGS 등)의 계약 · 원가를 KRW 환산과 원통화 두 벌로 봅니다. 환율은 수동 입력이며 외부 API 를 부르지 않습니다.';

  @override
  String get cstRateSectionTitle => '환율 (외화 1 단위당 KRW)';

  @override
  String get cstRateAll => '전체';

  @override
  String get cstRateEnterBtn => '환율 입력';

  @override
  String get cstRateEmpty => '입력한 환율이 없습니다';

  @override
  String get cstRateColDate => '일자';

  @override
  String get cstRateColKrwPerUnit => 'KRW/1단위';

  @override
  String get cstRateColCorrection => '정정';

  @override
  String get cstRateSuperseded => '정정됨';

  @override
  String get cstRateCorrectionRow => '정정 행';

  @override
  String get cstRateColEntered => '입력';

  @override
  String get cstCurPickProject => '프로젝트를 고르세요';

  @override
  String get cstRevalDialog => '외화환산손익 평가 실행 (재무/경영지원)';

  @override
  String get cstRevalDate => '평가일';

  @override
  String get cstRevalCurrency => '통화(비우면 전체)';

  @override
  String get cstRevalOnlyProject => '고른 프로젝트만';

  @override
  String get cstRevalSubmit => '평가';

  @override
  String get cstRevalNote =>
      '계약 원통화를 평가일 이전 마지막 환율로 다시 환산한 KRW 와 계약 때 고정한 KRW 의 차이(미실현)를 원장에 남깁니다. 같은 평가일은 한 번만 기록되고, 이전 평가일보다 이른 날은 건너뜁니다. 월 마감 때는 그 달 말일로 자동 평가합니다.';

  @override
  String get cstRevalTitle => '외화환산손익 (미실현) 평가 기록';

  @override
  String get cstRevalRun => '평가 실행';

  @override
  String get cstRevalPickProject => '프로젝트를 고르면 그 프로젝트의 평가 기록을 봅니다';

  @override
  String get cstRevalEmpty => '평가 기록이 없습니다';

  @override
  String get cstRevalColContractOrig => '계약(원통화)';

  @override
  String get cstRevalColContractKrw => '계약 KRW(고정)';

  @override
  String get cstRevalColRate => '평가 환율';

  @override
  String get cstRevalColDiff => '환산 차이 누계';

  @override
  String get cstRevalColDelta => '이번 변화';

  @override
  String get cstRevalColTrigger => '실행';

  @override
  String get cstRevalPeriodClose => '월 마감';

  @override
  String get cstRevalManual => '수동';

  @override
  String cstCurContractDialog(String rev) {
    return '계약 통화 지정 — 실행예산 Rev.$rev (초안만)';
  }

  @override
  String get cstCurAmount => '계약 금액(원통화)';

  @override
  String get cstCurAmountHint => 'ISO 4217 소수 자릿수까지';

  @override
  String get cstCurFxDate => '환율 기준일(외화)';

  @override
  String get cstCurSet => '지정';

  @override
  String get cstCurContractNote =>
      '외화면 기준일 이전 마지막 환율로 KRW 계약금액을 다시 계산합니다(원 단위 HALF_UP 1회).';

  @override
  String cstCurContractSet(String orig, String krw) {
    return '계약 $orig → $krw';
  }

  @override
  String get cstCurCostDialog => '외화 원가 전기 (재무/경영지원)';

  @override
  String get cstCurCostElement => '원가요소';

  @override
  String get cstCurPostingDate => '전기일';

  @override
  String get cstCurOrigAmount => '원통화 금액';

  @override
  String get cstCurOrigAmountHint =>
      'VND · JPY 는 정수, USD · KGS · EUR 는 소수 2자리까지';

  @override
  String get cstCurCostFxDate => '환율 기준일(비우면 전기일)';

  @override
  String get cstCurWbs => 'WBS 코드(선택)';

  @override
  String get cstCurPost => '전기';

  @override
  String get cstCurCostNote => '원장은 고칠 수 없습니다. 틀리면 역분개합니다.';

  @override
  String cstCurPosted(String orig, String krw) {
    return '전기 $orig → $krw';
  }

  @override
  String get cstCurAlreadyPosted => '이미 전기된 원천(멱등)';

  @override
  String get cstCurBudgetTitle => '실행예산 계약 통화';

  @override
  String get cstCurPostBtn => '외화 원가 전기';

  @override
  String get cstCurNoBudget => '실행예산 판이 없습니다';

  @override
  String get cstCurColContractCurrency => '계약 통화';

  @override
  String get cstCurColOrigContract => '원통화 계약';

  @override
  String get cstCurColKrwContract => 'KRW 계약';

  @override
  String get cstCurColRate => '환율';

  @override
  String cstCurViewTitle(String cur) {
    return '수익성 · EVM — KRW 와 원통화($cur)';
  }

  @override
  String cstCurBasis(String basis) {
    return '기준 $basis';
  }

  @override
  String cstCurValRate(String rate, String date, String days) {
    return '평가 환율 $rate ($date, $days일 전)';
  }

  @override
  String get cstCurColProfit => '수익성';

  @override
  String get cstCurKrwAtContract => '계약 KRW(계약 환율)';

  @override
  String get cstCurKrwAtValuation => '계약 KRW(평가 환율)';

  @override
  String get cstCurTranslationDiff => '환산 차이';

  @override
  String get cstCurRecorded => '원장 기록 환산손익(누계)';

  @override
  String get cstCurActualByCurrency => '원통화별 실적원가';

  @override
  String get cstCurNoCost => '원가 없음';

  @override
  String get cstCurColRows => '행';

  @override
  String get cstCurNoEvm => 'EVM 없음(승인된 실행예산 필요)';

  @override
  String get cstRevalStPosted => '기록';

  @override
  String get cstRevalStUnchanged => '이미 평가(같은 날)';

  @override
  String get cstRevalStSkippedEarlier => '건너뜀(이전 평가일보다 이름)';

  @override
  String get cstRevalStSkippedNoRate => '건너뜀(환율 없음)';

  @override
  String get cstRevalStNotForeign => '외화 계약 아님';

  @override
  String cstRevalSummary(
    String date,
    String posted,
    String same,
    String skipped,
  ) {
    return '평가일 $date — 기록 $posted · 이미 평가 $same · 건너뜀 $skipped';
  }

  @override
  String cstMillionKrw(String amount) {
    return '$amount백만 원';
  }

  @override
  String get fcdNoFilePicked =>
      '파일을 고르지 않았습니다(Android 업로드는 다음 단계 — web 에서 올리세요)';

  @override
  String fcdUploaded(String file, String status, String rows, String errors) {
    return '$file — $status · 행 $rows · 오류 $errors';
  }

  @override
  String get fcdRunQueue => '검토 큐 실행';

  @override
  String get fcdPeriodField => '기간(yyyy-MM)';

  @override
  String get fcdPolicy => '정책';

  @override
  String get fcdPolicyMonthly => 'MONTHLY_BUDGET (1,000건당 20건)';

  @override
  String get fcdPolicyThreshold => 'THRESHOLD (점수 60↑)';

  @override
  String get fcdKPer1000 => '예외: 1,000건당 건수(비우면 기본)';

  @override
  String get fcdMinScore => '예외: 최소 점수';

  @override
  String get fcdOverrideReason => '예외 사유(예외 값을 넣으면 필수)';

  @override
  String get fcdRun => '실행';

  @override
  String fcdQueueResult(
    String period,
    String txns,
    String selected,
    String cases,
  ) {
    return '검토 큐 $period: 거래 $txns건 중 $selected건 선정, 케이스 $cases건 열림';
  }

  @override
  String get fcdCasesTitle => '법인카드 검토 큐';

  @override
  String get fcdUploadStatement => '명세서 업로드';

  @override
  String get fcdCases => '케이스';

  @override
  String get fcdColNo => '번호';

  @override
  String get fcdColStatus => '상태';

  @override
  String get fcdColGrade => '등급';

  @override
  String get fcdColScore => '점수';

  @override
  String get fcdColSubject => '대상';

  @override
  String get fcdColDue => '기한';

  @override
  String get fcdColSample => '표본';

  @override
  String get fcdAuditSample => '감사 표본';

  @override
  String fcdCaseTitle(String no) {
    return '케이스 $no';
  }

  @override
  String get fcdOpenedReason => '열린 사유';

  @override
  String get fcdOpenedAt => '열림';

  @override
  String get fcdSuspension => '정지 검토';

  @override
  String get fcdYes => '예';

  @override
  String get fcdNo => '아니오';

  @override
  String get fcdLabel => '판정';

  @override
  String get fcdResolution => '판정 사유';

  @override
  String fcdExplanationRequested(String to, String due) {
    return '소명 요청 → $to (기한 $due)';
  }

  @override
  String get fcdRequestExplanation => '소명 요청';

  @override
  String get fcdSubmitExplanation => '소명 제출';

  @override
  String get fcdExplanationSubmitted => '소명 제출';

  @override
  String get fcdPurpose => '용도';

  @override
  String get fcdPurposeBusiness => '업무 (BUSINESS)';

  @override
  String get fcdPurposeMeal => '회식 · 식대 (MEAL)';

  @override
  String get fcdPurposeSupplies => '물품 구매 (SUPPLIES)';

  @override
  String get fcdPurposeOther => '기타 (OTHER)';

  @override
  String get fcdExplanationText => '소명 내용';

  @override
  String get fcdSubmit => '제출';

  @override
  String get fcdRequestSupplement => '보완 요청';

  @override
  String get fcdSupplementRequested => '보완 요청';

  @override
  String get fcdEscalate => '상향';

  @override
  String get fcdEscalated => '상향';

  @override
  String get fcdAuditDecisionDialog => '감사 판정';

  @override
  String get fcdReason => '사유';

  @override
  String get fcdRecoveryAmount => '환수 금액(부정 사용일 때)';

  @override
  String fcdDecided(String label, String status) {
    return '판정: $label ($status)';
  }

  @override
  String get fcdTxns => '거래';

  @override
  String fcdRiskRules(String merchant) {
    return '탐지 규칙 (hits) — $merchant';
  }

  @override
  String get fcdColApprovedAt => '승인 일시';

  @override
  String get fcdColMerchant => '가맹점';

  @override
  String get fcdColAmount => '금액';

  @override
  String get fcdColCard => '카드';

  @override
  String get fcdColRiskScore => '위험 점수';

  @override
  String get fcdHistory => '이력';

  @override
  String get fcdColTime => '시각';

  @override
  String get fcdColEvent => '이벤트';

  @override
  String get fcdColActor => '처리자';

  @override
  String get fcdColNote => '메모';

  @override
  String get fcdImportsTitle => '법인카드 가져오기 · 중복 확인';

  @override
  String get fcdTabBatches => '가져오기 배치';

  @override
  String get fcdListCsv => '목록 CSV';

  @override
  String fcdBatchTitle(String file) {
    return '배치 $file';
  }

  @override
  String get fcdColFile => '파일';

  @override
  String get fcdColChannel => '채널';

  @override
  String get fcdColFormat => '형식';

  @override
  String get fcdColEncoding => '인코딩';

  @override
  String get fcdColRows => '행';

  @override
  String get fcdColErrors => '오류';

  @override
  String get fcdColProfile => '프로파일';

  @override
  String get fcdColUploaded => '업로드';

  @override
  String get fcdErrorsCsv => '오류 CSV';

  @override
  String fcdCommitted(String status) {
    return '확정 — $status';
  }

  @override
  String get fcdCommit => '확정';

  @override
  String get fcdDiscarded => '폐기';

  @override
  String get fcdDiscard => '폐기';

  @override
  String get fcdTabDedup => '중복 확인 큐';

  @override
  String get fcdNoDedup => '확인할 중복 후보 없음';

  @override
  String get fcdColExistingTxn => '기존 거래';

  @override
  String get fcdColNewTxn => '새로 들어온 거래';

  @override
  String get fcdColFeatures => '특징 점수';

  @override
  String get fcdColDecision => '결정';

  @override
  String get fcdColCreated => '생성';

  @override
  String get fcdMerged => '같은 거래로 합침';

  @override
  String get fcdMerge => '합치기';

  @override
  String get fcdKeptSeparate => '다른 거래로 유지';

  @override
  String get fcdSeparate => '따로';

  @override
  String get fcdRulesetsTitle => '부정사용 탐지 룰셋';

  @override
  String get fcdDraftDialog => '새 버전 초안 등록 (YAML)';

  @override
  String get fcdDraftSubmit => '초안 등록';

  @override
  String fcdDraftRegistered(String version, String rules) {
    return '초안 $version — 규칙 $rules개';
  }

  @override
  String get fcdFourEyesBanner => '4-eyes: 작성자 본인은 승인할 수 없습니다(감사 · 임원이 승인).';

  @override
  String get fcdVersions => '버전';

  @override
  String get fcdColVersion => '버전';

  @override
  String get fcdColName => '이름';

  @override
  String get fcdColEffective => '시행';

  @override
  String get fcdColAuthor => '작성';

  @override
  String get fcdColApprover => '승인';

  @override
  String get fcdColSource => '원천';

  @override
  String fcdRulesetApproved(String version, String status) {
    return '승인 $version → $status';
  }

  @override
  String get fcdFourEyesApprove => '4-eyes 승인';

  @override
  String get fcdCardsTitle => '법인카드 목록';

  @override
  String get fcdCardsSection => '카드 (번호는 가린 값만 저장 · 표시)';

  @override
  String get fcdColCardCompany => '카드사';

  @override
  String get fcdColAlias => '별칭';

  @override
  String get fcdColType => '종류';

  @override
  String get fcdColHolder => '소지자';

  @override
  String get fcdColDept => '부서';

  @override
  String get fcdColLimitTxn => '건당 한도';

  @override
  String get fcdColLimitDaily => '일 한도';

  @override
  String get fcdColLimitMonthly => '월 한도';

  @override
  String fcdDeactivationYes(String reason) {
    return '예 — $reason';
  }

  @override
  String get inboxSrcSalDiscount => '견적 할인 승인';

  @override
  String get inboxSrcCstBudget => '실행예산 결재';

  @override
  String get inboxSrcCstRate => '표준 노임 단가 승인';

  @override
  String get inboxSrcHrqTimesheet => '타임시트 승인';

  @override
  String get inboxSrcQarAssignment => 'QAR 검토 배정';

  @override
  String get inboxSrcFcdRuleset => '탐지 룰셋 승인(4-eyes)';

  @override
  String get inboxSrcFcdCase => '법인카드 건';

  @override
  String get inboxSrcAipPromotion => 'AI 모델 승격 승인';

  @override
  String get inboxSrcDem => '감리 정정 · 리비전';

  @override
  String get inboxStepQaReview => 'QA 검토';

  @override
  String get inboxStepPeerReview => '동료 검토';

  @override
  String get inboxStepFinalApproval => '최종 승인';

  @override
  String get inboxKindDiscount => '할인 승인';

  @override
  String inboxDiscountTitle(String estimate, String version, String rate) {
    return '$estimate v$version — 할인 $rate 승인';
  }

  @override
  String inboxDiscountDetail(String opportunity, String limit) {
    return '$opportunity · 한도 $limit';
  }

  @override
  String get inboxKindBudget => '예산 결재';

  @override
  String inboxBudgetTitle(String rev, String status) {
    return '실행예산 Rev.$rev 결재 ($status)';
  }

  @override
  String inboxBudgetDetail(String bac, String margin) {
    return 'BAC $bac원 · 예상 이익률 $margin%';
  }

  @override
  String get inboxKindRate => '요율 승인';

  @override
  String inboxRateTitle(String kind, String code, String value) {
    return '$kind $code $value 승인';
  }

  @override
  String get inboxKindTimesheet => '타임시트 승인';

  @override
  String inboxTimesheetTitle(
    String empNo,
    String name,
    String week,
    String entries,
    String hours,
  ) {
    return '$empNo $name — $week $entries건 · $hours시간';
  }

  @override
  String inboxTimesheetDetail(String project) {
    return '프로젝트 $project (내가 책임자)';
  }

  @override
  String inboxQarTitle(String type, String step, String round, String rev) {
    return '$type 보고서 $step (라운드 $round · Rev.$rev)';
  }

  @override
  String inboxDue(String due) {
    return '기한 $due';
  }

  @override
  String get inboxKindRuleset => '룰셋 승인';

  @override
  String inboxRulesetTitle(String version) {
    return '룰셋 $version 승인';
  }

  @override
  String inboxRulesetDetail(String date) {
    return '$date 시행';
  }

  @override
  String get inboxKindExplain => '소명 제출';

  @override
  String get inboxKindJudge => '판정';

  @override
  String inboxCaseExplainTitle(String no) {
    return '$no 소명 요청';
  }

  @override
  String inboxCaseJudgeTitle(String no) {
    return '$no 판정 대기';
  }

  @override
  String get inboxKindPromotion => '승격 승인';

  @override
  String inboxPromotionTitle(
    String name,
    String version,
    String to,
    String approver,
  ) {
    return '$name $version → $to 승인($approver)';
  }

  @override
  String get inboxKindAmend => '정정 요청';

  @override
  String inboxAmendTitle(String date, String n) {
    return '감리일지 $date 정정 요청 $n건';
  }

  @override
  String get inboxKindRevision => '리비전 승인';

  @override
  String inboxRevisionTitle(String doc, String rev) {
    return '$doc Rev.$rev 내부 검토 승인';
  }

  @override
  String get inboxTitle => '내 할 일';

  @override
  String get inboxRefresh => '새로 고침';

  @override
  String get inboxSources => '출처';

  @override
  String get inboxList => '할 일 목록';

  @override
  String get inboxEmpty => '할 일이 없습니다';

  @override
  String get inboxColModule => '모듈';

  @override
  String get inboxColKind => '종류';

  @override
  String get inboxColContent => '내용';

  @override
  String get inboxColRequestedAt => '요청 시각';

  @override
  String get qarCatNumMismatch => '수치 불일치(물량표 · 본문)';

  @override
  String get qarCatMissingEvidence => '근거 누락(등급 근거 등)';

  @override
  String get qarCatLogicGap => '논리 비약';

  @override
  String get qarCatRiskyPhrase => '위험 표현';

  @override
  String get qarCatMissingSection => '누락 항목';

  @override
  String get qarSevCritical => '치명';

  @override
  String get qarSevMajor => '중대';

  @override
  String get qarSevMinor => '경미';

  @override
  String get qarSevInfo => '참고';

  @override
  String get qarStOpen => '미결정';

  @override
  String get qarStAdopted => '수락(코멘트 생성)';

  @override
  String get qarStDismissed => '기각';

  @override
  String get qarDisFalsePositive => '오탐';

  @override
  String get qarDisNotImportant => '중요하지 않음';

  @override
  String get qarDisAlreadyFixed => '이미 고침';

  @override
  String get qarJobQueued => '대기';

  @override
  String get qarJobRunning => '실행 중';

  @override
  String get qarJobDone => '완료';

  @override
  String get qarJobTimeout => '시간 초과';

  @override
  String get qarJobFailed => '실패';

  @override
  String get qarGuardNoCitation => '인용 없음';

  @override
  String get qarGuardNoReportCitation => '보고서 인용 없음';

  @override
  String get qarGuardUnknownBlock => '없는 블록 인용';

  @override
  String get qarGuardUnknownAnchor => '앵커 없는 블록';

  @override
  String get qarGuardQuoteNotFound => '인용문이 원문에 없음';

  @override
  String get qarGuardDataMismatch => '근거 데이터 값 불일치';

  @override
  String get qarGuardInsufficientEvidence => '수치 지적에 데이터 인용 없음';

  @override
  String get qarGuardInvalidCategory => '알 수 없는 분류';

  @override
  String get qarGuardUnknownCitationKind => '알 수 없는 인용 종류';

  @override
  String get qarUnknownSection => '섹션 미상';

  @override
  String qarCiteWhere(String section, String block) {
    return '$section · 블록 $block';
  }

  @override
  String qarReportCitation(String where) {
    return '보고서 인용 — $where';
  }

  @override
  String get qarQuoteNotFound =>
      '원문에서 같은 글자를 찾지 못했습니다(공백 · 줄바꿈 차이). 블록 전체를 확인하세요.';

  @override
  String qarEvidenceData(String ref) {
    return '근거 데이터 $ref';
  }

  @override
  String qarClaimedActual(String claimed, String actual) {
    return 'AI 인용값 $claimed · 실제값 $actual';
  }

  @override
  String get qarValueMatch => '값 일치';

  @override
  String get qarValueDiffer => '값 다름';

  @override
  String get qarAdoptDialog => 'AI 지적 수락 — QA 코멘트로 만듭니다';

  @override
  String get qarSeverity => '심각도';

  @override
  String get qarAdopt => '수락';

  @override
  String qarAdopted(String comment) {
    return '수락 — 코멘트 $comment 생성';
  }

  @override
  String get qarDismissDialog => 'AI 지적 기각';

  @override
  String get qarDismissReason => '기각 사유';

  @override
  String get qarDismiss => '기각';

  @override
  String get qarDismissedToast => '기각했습니다';

  @override
  String get qarNote => '조치 메모';

  @override
  String get qarNoteHint => '무엇을 고쳤나 · 왜 그대로 두나';

  @override
  String get qarNoteSaved => '조치 메모를 남겼습니다';

  @override
  String qarReasonLine(String reason) {
    return '사유: $reason';
  }

  @override
  String qarModel(String model) {
    return '모델 $model';
  }

  @override
  String qarNotesCount(String n) {
    return '조치 메모 $n건';
  }

  @override
  String get qarRerunDialog => 'AI 다시 검토 요청';

  @override
  String get qarRerunReason => '요청 사유(무엇을 고쳤나 · 왜 다시 보나)';

  @override
  String get qarRequest => '요청';

  @override
  String get qarRerunNote =>
      '같은 라운드에 AI 작업을 하나 더 겁니다. 검토 상태(QA 검토 중)는 바뀌지 않습니다.';

  @override
  String qarRerunQueued(String job) {
    return '다시 검토 요청 — 작업 $job 대기';
  }

  @override
  String get qarAllDecisions => '결정 전체';

  @override
  String get qarNoFindings => '보이는 AI 지적이 없습니다. 인용 검증을 통과한 지적만 보입니다.';

  @override
  String get qarNoFilterMatch => '필터에 맞는 지적이 없습니다.';

  @override
  String get qarColRule => '규칙';

  @override
  String get qarColMessage => '내용';

  @override
  String get qarColExpected => '기대값';

  @override
  String get qarColActual => '실제값';

  @override
  String get qarColWaiver => '예외 승인';

  @override
  String get qarJobsTitle => 'AI 작업 이력';

  @override
  String get qarNoJobs => 'AI 작업이 없습니다';

  @override
  String get qarColRequestedAt => '요청';

  @override
  String get qarColMode => '방식';

  @override
  String get qarModeAuto => '제출 직후 자동';

  @override
  String get qarModeManual => '수동';

  @override
  String get qarColStatus => '상태';

  @override
  String get qarColFindingCount => '지적 수';

  @override
  String get qarColRerunReason => '다시 검토 사유';

  @override
  String get qarColFinished => '끝';

  @override
  String get qarColError => '오류';

  @override
  String qarBoardTitle(String round) {
    return 'AI 검토 결과 — 라운드 $round';
  }

  @override
  String get qarBtnRerun => '다시 검토 요청';

  @override
  String qarJobsProcessed(String processed, String skipped) {
    return 'AI 작업 처리 $processed (skip $skipped)';
  }

  @override
  String get qarBtnRunJobs => 'AI 작업 실행';

  @override
  String qarAiSkipped(String reason) {
    return 'AI 검토 미수행 — $reason';
  }

  @override
  String get qarJobActive => 'AI 작업이 대기 · 실행 중입니다. 끝나면 지적이 더해집니다.';

  @override
  String get qarPastRound => '지난 라운드입니다. 결정 · 다시 검토는 현재 라운드에서만 합니다.';

  @override
  String get qarKpiVisible => '보이는 지적';

  @override
  String get qarKpiAdopted => '수락';

  @override
  String get qarKpiHidden => '인용 검증 거부(비노출)';

  @override
  String qarHiddenReasons(String reasons) {
    return '거부 사유: $reasons';
  }

  @override
  String get qarTabFindings => 'AI 지적';

  @override
  String get qarRoundFound => '라운드를 찾았습니다';

  @override
  String get qarResultsTitle => 'AI 검토 결과';

  @override
  String get qarMyAssignments => '내 QA 배정';

  @override
  String get qarNoAssignments => '배정된 검토가 없습니다';

  @override
  String get qarColStep => '단계';

  @override
  String get qarColReportType => '보고서 종류';

  @override
  String get qarColReviewStatus => '검토 상태';

  @override
  String get qarColRound => '라운드';

  @override
  String get qarColAssigned => '배정';

  @override
  String get qarColDue => '기한';

  @override
  String get rptNewReportDialog => '새 보고서 (rpt:report:create)';

  @override
  String get rptTitle => '제목';

  @override
  String get rptReportType => '보고서 유형';

  @override
  String get rptInspectionDate => '점검일';

  @override
  String get rptReportLanguage => '보고서 언어';

  @override
  String get rptCreate => '생성';

  @override
  String rptCreated(String rev) {
    return '보고서 생성 — Rev.$rev';
  }

  @override
  String get rptPageTitle => '보고서 · QAR 검토';

  @override
  String get rptNewReport => '새 보고서';

  @override
  String get rptListTitle => '보고서 목록';

  @override
  String get rptType => '유형';

  @override
  String get rptStatus => '상태';

  @override
  String get rptTemplate => '템플릿';

  @override
  String get rptRefresh => '새로 고침';

  @override
  String rptRevisionTitle(String rev) {
    return '리비전 Rev.$rev';
  }

  @override
  String get rptComputedGrade => '산정 등급';

  @override
  String get rptFinalGrade => '최종 등급';

  @override
  String get rptScore => '점수';

  @override
  String get rptPageCount => '쪽수';

  @override
  String rptFrozen(String defects, String blocking) {
    return '스냅샷 동결 — 결함 $defects · BLOCKING $blocking';
  }

  @override
  String get rptBtnFreeze => '① 스냅샷 동결(합성 결함)';

  @override
  String rptComposed(String grade, String score) {
    return '작성(compose) — 산정 등급 $grade (점수 $score)';
  }

  @override
  String get rptBtnCompose => '② 작성(compose) · 등급 산정';

  @override
  String get rptDecideGradeDialog => '최종 등급 확정 (PUT If-Match)';

  @override
  String get rptGradeReason => '사유(산정 등급과 다르면 100자 이상)';

  @override
  String get rptConfirm => '확정';

  @override
  String rptGradeDecided(String grade) {
    return '최종 등급 $grade 확정';
  }

  @override
  String get rptBtnDecideGrade => '③ 최종 등급 확정';

  @override
  String rptRendered(String converter, String pages) {
    return '렌더($converter, $pages쪽) → 검토 요청(IN_REVIEW)';
  }

  @override
  String get rptBtnRender => '④ 렌더 · 검토 요청';

  @override
  String rptPublished(String rev) {
    return '발행 완료 — Rev.$rev PUBLISHED';
  }

  @override
  String get rptBtnPublish => '발행 (publish)';

  @override
  String get rptDelivered => '납품 확인 기록';

  @override
  String get rptBtnDeliver => '납품 확인';

  @override
  String get rptRevisionDetailLink => '리비전 상세 · 파일 →';

  @override
  String get rptPublishNeedsQar =>
      '발행은 QAR 최종 승인(qar.review.approved) 이후에만 가능합니다.';

  @override
  String get rptRevisionHistory => '리비전 이력';

  @override
  String get rptColPublished => '발행';

  @override
  String get rptColDelivered => '납품';

  @override
  String get rptQarTitle => 'QAR 검토';

  @override
  String get rptQarNone => '아직 검토가 없습니다. ';

  @override
  String get rptQarCreated => 'QAR 검토 생성 — 자체검토(SELF_CHECK)';

  @override
  String get rptQarStart => 'QAR 검토 시작';

  @override
  String rptQarRoundTitle(String round) {
    return 'QAR 검토 — 라운드 $round';
  }

  @override
  String get rptQaAssignee => 'QA 담당';

  @override
  String get rptRejectSummary => '반려 요약';

  @override
  String rptSelfChecklistPassed(String n) {
    return '자체검토 체크리스트 $n개 PASS';
  }

  @override
  String get rptBtnSelfChecklist => '자체검토 체크리스트 PASS';

  @override
  String rptSubmitted(String status) {
    return '제출 → $status';
  }

  @override
  String get rptBtnSubmit => '제출';

  @override
  String rptAiJobsDone(String processed, String skipped, String timedOut) {
    return 'AI 작업 처리 $processed (skip $skipped, timeout $timedOut)';
  }

  @override
  String get rptBtnRunAiJobs => 'AI 작업 실행 (ai-jobs:run)';

  @override
  String rptQaChecklistPassed(String n) {
    return 'QA 체크리스트 $n개 PASS';
  }

  @override
  String get rptBtnQaChecklist => 'QA 체크리스트 PASS';

  @override
  String rptQaPassed(String status) {
    return 'QA 통과 → $status';
  }

  @override
  String get rptBtnQaPass => 'QA 통과';

  @override
  String get rptReject => '반려';

  @override
  String rptRejected(String status) {
    return '반려 → $status';
  }

  @override
  String rptApproved(String status) {
    return '최종 승인 → $status (qar.review.approved → RPT)';
  }

  @override
  String get rptBtnApprove => '최종 승인';

  @override
  String rptChecklistTitle(String template, String self, String qa) {
    return '체크리스트 $template — 자체 미답 $self · QA 미답 $qa';
  }

  @override
  String get rptColCategory => '분류';

  @override
  String get rptColQuestion => '질문';

  @override
  String get rptColCriticality => '중요도';

  @override
  String get rptColSelf => '자체';

  @override
  String get rptBackToReport => '← 보고서';

  @override
  String get rptRevInfo => '리비전 정보';

  @override
  String get rptContentHash => '내용 해시';

  @override
  String get rptSupersededBy => '대체';

  @override
  String get rptChangeNote => '변경 메모';

  @override
  String get rptFileDownload => '파일 다운로드';

  @override
  String get rptHwpxReport => 'HWPX 보고서';

  @override
  String rptDxfFloor(String building, String floor) {
    return 'DXF 망도 $building $floor';
  }

  @override
  String rptGradeTreeTitle(String computed, String finalGrade) {
    return '등급 트리 (동 → 층 → 부재 · 근거) — 산정 $computed · 최종 $finalGrade';
  }

  @override
  String get rptColBuilding => '동';

  @override
  String get rptColFloor => '층';

  @override
  String get rptColMember => '부재';

  @override
  String get rptColCount => '개수';

  @override
  String get rptColGrade => '등급';

  @override
  String get rptColWeight => '가중치';

  @override
  String get rptColEvidence => '근거';

  @override
  String get rptBodyTitle => '본문 (블록 읽기 보기)';

  @override
  String rptTableRows(String n) {
    return '표 $n행';
  }

  @override
  String get rptData => '(데이터)';

  @override
  String get rptLocked => '(잠김)';

  @override
  String get rptLangKo => '한국어';

  @override
  String get rptLangRu => 'Русский (틀만)';

  @override
  String get rptGlsSource => '기준 언어';

  @override
  String get rptGlsReviewed => '검수 완료';

  @override
  String get rptGlsNeedsReview => '검수 필요';

  @override
  String get rptGlsSkeleton => '틀만(영어로 대체)';

  @override
  String get rptLangPanelTitle => '보고서 언어 · 미리보기';

  @override
  String rptLangCurrent(String lang) {
    return '현재 $lang';
  }

  @override
  String rptGlossaryBadge(String version, String status) {
    return '용어집 $version · $status';
  }

  @override
  String get rptLanguage => '언어';

  @override
  String rptGlossaryOption(String lang, String name, String missing) {
    return '$lang · $name (빈 키 $missing)';
  }

  @override
  String get rptPreview => '미리보기';

  @override
  String get rptLangEditTip =>
      '초안 · 동결 · 작성 중(COMPOSING) 상태에서 PM · ENG · ADMIN 만';

  @override
  String rptLangSet(String lang) {
    return '언어 $lang 지정 — 다시 렌더하세요';
  }

  @override
  String rptLangSetRecomposed(String lang) {
    return '언어 $lang 지정 · 다시 compose — 다시 렌더하세요';
  }

  @override
  String get rptSetLanguage => '이 언어로 지정';

  @override
  String get rptPreviewNeedsSnapshot => '스냅샷을 동결한 뒤에 미리보기를 볼 수 있습니다.';

  @override
  String rptPreviewFailed(String error) {
    return '미리보기 실패: $error';
  }

  @override
  String rptPreviewLang(String lang, String revLang) {
    return '$lang (리비전 $revLang)';
  }

  @override
  String get rptSource => '출처';

  @override
  String get rptSourceStored => '저장된 본문';

  @override
  String get rptSourceComposed => '그 언어로 compose 한 미리보기(저장 안 함)';

  @override
  String get rptGlossary => '용어집';

  @override
  String rptGlossaryFallback(String fallback) {
    return '대체 $fallback';
  }

  @override
  String get rptHwpxCheck => 'HWPX 검증';

  @override
  String rptHwpxPass(String paragraphs, String tables) {
    return '통과 (문단 $paragraphs · 표 $tables)';
  }

  @override
  String rptHwpxFail(String errors) {
    return '실패 $errors';
  }

  @override
  String get rptGlossaryPageTitle => '보고서 용어집 (다국어)';

  @override
  String get rptGlossaryBanner =>
      '기술 용어 번역은 이 용어집 파일로만 바꾼다(기계 번역 API 없음). 검수 필요 언어는 책임기술자 확인 뒤 REVIEWED 로 올린다.';

  @override
  String get rptColName => '이름';

  @override
  String get rptColVersion => '판';

  @override
  String get rptColReview => '검수';

  @override
  String get rptColFallback => '대체 언어';

  @override
  String get rptColMissingKeys => '빈 키';

  @override
  String get rptGlossaryCompare => '용어 비교 (섹션 · 보고서 유형 · 결함 · 부재 · 등급)';

  @override
  String get rptNoGlossary => '용어집 없음';

  @override
  String get rptColKey => '키';

  @override
  String get errTusNoOffset => 'Upload-Offset 머리가 없습니다';

  @override
  String get navCstFxAccountMappings => '환산손익 계정 매핑 (더존)';

  @override
  String get cstFxaTitle => '환산손익 계정 매핑 (더존)';

  @override
  String get cstFxaRegisterBtn => '매핑 등록';

  @override
  String get cstFxaBanner =>
      '외화환산이익 · 외화환산손실(미실현)을 더존 계정과목 코드에 연결합니다. 값은 회계 담당이 넣고 EXEC 가 승인합니다. 승인 전 행과 반려한 행은 전표에 쓰지 않습니다. 상대 계정(외화 계약자산 · 채권)도 같은 방법으로 넣습니다 — 세 칸 중 하나라도 없으면 전표는 FAILED 기록만 남습니다(평가 · 마감은 그대로).';

  @override
  String get cstFxaRegisterDialog => '환산손익 계정 매핑 등록 (재무/경영지원)';

  @override
  String get cstFxaAccountRole => '계정 역할';

  @override
  String get cstFxaEffectiveFrom => '시행일';

  @override
  String get cstFxaAccountCode => '더존 계정과목 코드';

  @override
  String get cstFxaAccountCodeHint => '영문 · 숫자 · - 20자 이내';

  @override
  String get cstFxaAccountName => '계정명';

  @override
  String get cstFxaCompanyCode => '회사 코드(비우면 기본)';

  @override
  String get cstFxaCompanyCodeHint => '더존 회사 코드';

  @override
  String get cstFxaSource => '근거';

  @override
  String get cstFxaSourceHint => '예: 더존 계정과목표 출력일 · 확인한 사람';

  @override
  String get cstFxaNote => '메모';

  @override
  String get cstFxaRegisterSubmit => '등록';

  @override
  String get cstFxaRegisterNote =>
      '등록한 행은 승인 대기입니다. EXEC 가 승인해야 전표에 쓰입니다. 등록한 사람은 승인할 수 없습니다(4-eyes).';

  @override
  String cstFxaRegistered(String role, String code) {
    return '$role $code 등록 — 승인 대기';
  }

  @override
  String cstFxaApproveConfirm(
    String role,
    String code,
    String name,
    String from,
  ) {
    return '$role → $code $name (시행 $from) 를 승인합니다.';
  }

  @override
  String get cstFxaApproveBtn => '승인';

  @override
  String get cstFxaApproved => '승인 — verified';

  @override
  String cstFxaRejectDialog(String code, String name) {
    return '반려 — $code $name';
  }

  @override
  String get cstFxaReason => '사유';

  @override
  String get cstFxaRejectBtn => '반려';

  @override
  String get cstFxaRejected => '반려';

  @override
  String cstFxaEffectiveTitle(String company) {
    return '오늘 적용 매핑 (회사 $company)';
  }

  @override
  String cstFxaEffectiveValue(String code, String name, String from) {
    return '$code $name (시행 $from)';
  }

  @override
  String get cstFxaEffectiveNone => '없음 — 전표를 만들 수 없습니다';

  @override
  String get cstFxaHistory => '매핑 기록';

  @override
  String get cstFxaStatus => '상태';

  @override
  String get cstFxaAll => '전체';

  @override
  String get cstFxaEmpty => '등록한 매핑이 없습니다 — 회계 담당이 넣어야 환산손익 전표를 만들 수 있습니다';

  @override
  String get cstFxaColCompany => '회사';

  @override
  String get cstFxaColAccountCode => '계정 코드';

  @override
  String get cstFxaColDecided => '결정';

  @override
  String get cstFxaYes => '예';

  @override
  String get cstFxaNoWarn => '아니오 ⚠️';

  @override
  String get cstFxaRoleGain => '외화환산이익';

  @override
  String get cstFxaRoleLoss => '외화환산손실';

  @override
  String get cstFxaRoleCounterAsset => '상대 계정(외화 계약자산 · 채권)';

  @override
  String get cstFxaStPending => '승인 대기';

  @override
  String get cstFxaStApproved => '승인';

  @override
  String get cstFxaStRejected => '반려';

  @override
  String get cstFxaGateTitle => '마감 불가 — 말일 환율 없음';

  @override
  String cstFxaGateBody(String date, String days) {
    return '$date 기준 $days일 안의 환율이 없는 외화 통화입니다. 환율을 넣은 뒤 다시 마감하세요.';
  }

  @override
  String get cstFxaGateGo => '환율 입력';

  @override
  String get cstFxaNoRateEntered => '입력한 환율 없음';

  @override
  String cstFxaLastRate(String date, String days) {
    return '마지막 환율 $date($days일 전)';
  }

  @override
  String cstFxaMissingRateLine(String currency, String last, String projects) {
    return '$currency — $last · 프로젝트 $projects';
  }

  @override
  String downloadSavedAt(String name, String bytes, String path) {
    return '$name $bytes bytes 저장 — $path';
  }

  @override
  String csvSavedAt(String filename, String rows, String path) {
    return '$filename $rows행 저장 — $path';
  }

  @override
  String aiFacDupTitle(String count) {
    return '중복 시설물 후보 $count건 (FAC-409-001)';
  }

  @override
  String aiFacDupCandidate(String name, String matchedBy) {
    return '$name — 일치 근거 $matchedBy';
  }

  @override
  String aiFacDupSimilarity(String pct) {
    return ' · 이름 유사도 $pct%';
  }

  @override
  String aiFacDupPnuDong(String name) {
    return '$name — PNU · 동 완전 일치(강제 등록 불가)';
  }

  @override
  String get aiFacDupBlocked =>
      'PNU · 동이 완전히 같은 시설물이 있어 등록할 수 없습니다. 기존 시설물을 쓰세요.';

  @override
  String get aiFacForceReason => '강제 등록 사유(5자 이상)';

  @override
  String get aiFacForceSubmit => '사유 남기고 등록';

  @override
  String get aiFacUseRestrictionBanner => '안전등급 D 이하 — 사용 제한 권고 대상';

  @override
  String get aiFacMergedBanner => '다른 시설물로 병합된 기록입니다(읽기 전용).';

  @override
  String get aiDemDecisionNote => '결정 메모(반려 시 필수)';

  @override
  String get aiDemRejectNeedsNote => '반려 사유(결정 메모)를 먼저 적으세요';

  @override
  String get aiDemOwnRequest => '본인 요청 — 다른 사람이 승인';

  @override
  String get aiDemOwnLog => '본인이 쓴 일지 — 다른 사람이 결정';

  @override
  String aiDemAutoResent(String count) {
    return '연결됨 — 전송 대기 감리일지 $count건을 같은 작업 ID(clientOpId)로 다시 보냈습니다';
  }

  @override
  String get aiDemGapBanner =>
      '감리자 공백 — 책임 감리원 자격이 끊겼습니다. 새 책임 감리원을 지정할 때까지 감리일지 작성이 막힙니다(DEM-409-006).';

  @override
  String aiDemCredWarnBanner(String count) {
    return '자격 만료 · 만료 임박 감리원 $count명 — 만료되면 이 패키지는 감리자 공백이 됩니다.';
  }

  @override
  String get aiDemCredExpired => '자격 만료';

  @override
  String aiDemCredExpiring(String days) {
    return '자격 만료 임박(D-$days)';
  }

  @override
  String get aiDemCredValid => '유효';

  @override
  String get aiDemCandidateTitle => '배정 전 HRQ 자격 확인';

  @override
  String get aiDemCandidateNone => '등록된 자격 없음';

  @override
  String get aiDemCandidateContinue => '그래도 지정';

  @override
  String get aiDemAssignRefused => '감리원 지정 거절';

  @override
  String aiDemRefusedReasons(String reasons) {
    return '사유: $reasons';
  }

  @override
  String get aiDemReasonNoQual => '유효한 감리 자격 없음';

  @override
  String get aiDemReasonTerminated => '퇴사자';

  @override
  String aiDemFcBlocked(String docs) {
    return '시공용(FOR_CONSTRUCTION) 발행 불가 — 미결 검토의견: $docs. 의견을 종결한 뒤 발행하세요.';
  }

  @override
  String aiDemFcDocItem(String docNo, String count) {
    return '$docNo $count건';
  }

  @override
  String aiDemOpenCommentsRefused(String count) {
    return '[DEM-409-002] 미결 검토의견 $count건 — 시공용 발행 불가';
  }

  @override
  String get aiDemSupersededNoComment =>
      '대체된(SUPERSEDED) 리비전에는 새 검토의견을 달 수 없습니다';

  @override
  String get aiAipAutoRefresh => '5초마다 자동 새로고침';

  @override
  String get aiAipNoTabs =>
      'AIP 화면을 볼 수 있는 역할이 없습니다(EXEC · PM · ENG · QA · SYSADMIN · AUDITOR).';

  @override
  String get aiAipOtherStepSelf => '다른 단계를 본인이 승인함 — 4-eyes';

  @override
  String get aiFldColLockCheck => '잠금 검사';

  @override
  String get aiFldLockedNote => '잠김 — 수정은 PM 사유 필요';

  @override
  String get aiFldNoPermission => '확인 권한 없음';

  @override
  String get aiFldSetupRoleWarn =>
      '회차 · 구역 설정은 PM(투입 프로젝트) · ADMIN 만 할 수 있습니다 — 서버가 거부합니다.';

  @override
  String get fcdAiUploadCommit => '업로드 · 확정';

  @override
  String fcdAiUploadCommitted(String profile, String rows) {
    return '명세서 확정 — $profile · $rows행 (확정 시 자동 점수)';
  }

  @override
  String fcdAiUploadNotValidated(String status, String warnings) {
    return '명세서 상태 $status: $warnings';
  }

  @override
  String get fcdAiOverrideReasonRequired => '재정의 사유를 적어 주세요(FCD-13).';

  @override
  String get fcdAiOverrideRange => '재정의 범위: 1,000건당 k 5~100 · 최소 점수 20~60';

  @override
  String get fcdAiOverrideAuditorOnly =>
      '기본값(1,000건당 20건 · 최소 점수) 재정의는 감사(AUDITOR)만 합니다.';

  @override
  String get fcdAiDedupFinOnly => '중복 확인 큐는 재무(FIN)만 결정합니다(fcd:dedup:decide).';

  @override
  String get fcdAiDedupOwn => '본인 카드 거래 — 다른 담당자가 결정(직무 분리)';

  @override
  String fcdAiDedupPending(String count) {
    return '중복 확인 대기 $count건';
  }

  @override
  String get fcdAiSelfCase => '본인 케이스는 판정할 수 없습니다(서버도 403 FCD-403-001).';

  @override
  String get fcdAiYamlOpen => 'YAML 파일 열기';

  @override
  String get fcdAiYamlHint =>
      '서버가 YAML 을 검증합니다(근거 법령 · 가중치 · 표현식 화이트리스트, 실패 시 FCD-422-004).';

  @override
  String get portalAiNoClientOrg => '고객사 정보(cid)가 없는 계정입니다. 사용자 선택을 다시 해 주세요.';

  @override
  String get portalAiSuperseded => '정정본으로 대체된 보고서는 내려받을 수 없습니다(PTL-409-001).';

  @override
  String get portalAiViewOnly => '열람만 가능';

  @override
  String get salesAiKpiOpen => '진행 중 기회';

  @override
  String get salesAiKpiWeighted => '예상 금액(가중)';

  @override
  String get salesAiKpiWon => '수주 · 계약';

  @override
  String salesAiCount(String count) {
    return '$count건';
  }

  @override
  String get salesAiDragHint =>
      '카드를 길게 눌러 다른 열로 끌어 놓거나 단계 버튼을 누르면 단계가 바뀝니다. 초록 테두리 = 갈 수 있는 열, 빨강 = 전이표 밖(서버가 판정).';

  @override
  String get salesAiRefused403 => '이 역할로는 영업기회 단계를 바꿀 수 없습니다(서버 권한 검사).';

  @override
  String get salesAiRefused412 => '다른 사용자가 먼저 바꿨습니다 — 보드를 새로 읽었습니다. 다시 시도하세요.';

  @override
  String get salesAiRefused409 => '단계 전이표에 없는 이동입니다.';

  @override
  String get salesAiBidApprove => '입찰 품의 승인';

  @override
  String get salesAiAll => '전체';

  @override
  String get salesAiClosingWithin => '마감까지(일 이내)';

  @override
  String get salesAiMinPrice => '추정가격 이상(원)';

  @override
  String get salesAiHideClosed => '정정 전 차수 · 취소 숨기기';

  @override
  String salesAiNoticesShown(String shown, String total) {
    return '$shown / $total건 표시';
  }

  @override
  String get salesAiSelfApproveBlocked =>
      '본인이 작성한 견적은 승인할 수 없습니다(직무 분리, SAL-06) — 다른 임원의 승인이 필요합니다.';

  @override
  String get salesAiApprovedReissue => '임원 승인 완료 — 영업이 다시 발행하면 ISSUED 가 됩니다.';

  @override
  String get salesAiWaitingExec => '할인 한도 초과 — 임원(EXEC) 승인 대기 중입니다.';

  @override
  String aiEqpOverlapWarn(String list) {
    return '이 기간에 이미 예약이 있습니다: $list — 서버가 겹침을 거절합니다.';
  }

  @override
  String get aiEqpSendAnyway => '그래도 보내기';

  @override
  String aiEqpSwapTo(String code) {
    return '$code로 바꾸기';
  }

  @override
  String aiEqpCalendarTitle(String today, String days) {
    return '예약 달력 ($today 부터 $days일)';
  }

  @override
  String get aiEqpCellPick => '눌러서 예약 시작 · 종료 고르기';

  @override
  String get aiEqpCalendarHint => '칸을 두 번 눌러 기간 선택(같은 장비)';

  @override
  String aiEqpSelected(String code, String from, String to) {
    return '고른 기간: $code $from ~ $to — 예약 요청에 미리 채워짐';
  }

  @override
  String get aiEqpSelfApprove =>
      '본인이 신청한 예약은 다른 PM · ADMIN 이 승인합니다(EQP-403-003).';

  @override
  String get aiEqpQrEngOnly => 'QR 반출 · 반납은 참여기술자(ENG)가 현장에서 합니다.';

  @override
  String get aiEqpKpiCount => '장비';

  @override
  String get aiEqpKpiExpired => '교정 만료';

  @override
  String get aiEqpKpiDueSoon => '60일 이내 교정';

  @override
  String get aiEqpKpiNone => '교정 이력 없음';

  @override
  String aiEqpUnits(String n) {
    return '$n대';
  }

  @override
  String get cstAiAll => '전체';

  @override
  String get cstAiPairsOnly => '정정 짝만 보기';

  @override
  String cstAiLedgerCount(String rows, String all, String pairs, String sum) {
    return '$rows행 / 전체 $all행 · 정정 짝 $pairs쌍 · 표준원가 합계 $sum';
  }

  @override
  String get cstAiMaskedBanner =>
      '실원가 열은 실단가 열람 권한(cst:cost-real:read — EXEC · ADMIN)이 없어 가려집니다. 표준원가만 봅니다.';

  @override
  String get cstAiColPair => '정정 짝';

  @override
  String get cstAiColSourceRef => '업무 멱등키';

  @override
  String get aiHrqKpiEmployees => '직원';

  @override
  String get aiHrqKpiPending => '승인 대기 자격';

  @override
  String get aiHrqKpiExpiring => '90일 내 만료';

  @override
  String get aiHrqKpiExpired => '만료';

  @override
  String aiHrqPersons(String n) {
    return '$n명';
  }

  @override
  String aiHrqCount(String n) {
    return '$n건';
  }
}
