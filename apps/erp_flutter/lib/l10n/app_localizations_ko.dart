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
}
