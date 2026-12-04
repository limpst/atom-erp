// 상태 · 코드 표시 이름 — apps/erp-web/src/api/*.ts 의 *_LABEL 표를 옮긴 것(서버 코드값 → 한국어 표시).
// 2026-12-03 묶음 R: 표 값은 화면 언어를 따른다(LabelMap — ko 는 아래 원본 그대로, en · vi 는 ARB `lbl…` 키). docs/I18N.md "코드 라벨".
// 새 코드를 더하면 ARB 3개(app_ko · en · vi)에 키를, lib/l10n/code_labels_table.dart 에 한 줄을 더한다. 빠지면 test/l10n_codes_test.dart 가 알린다.
// 번역하지 않는 표(역할 코드 · 색 · 단위): aipRequiredApprover · ptlSeverityTone · fldMeasureUnits.

import '../l10n/code_labels.dart';

export '../l10n/code_labels.dart' show LabelMap;

const adminSalesGroupLabel = LabelMap('adminSalesGroupLabel', {'SALES_LEAD': '영업팀장(할인 한도 10%)'});
const adminRateStatusLabel = LabelMap('adminRateStatusLabel', {'DRAFT': '승인 대기', 'APPROVED': '승인', 'REJECTED': '반려'});
const adminGradeLabel = LabelMap('adminGradeLabel', {'JUNIOR': '초급', 'INTER': '중급', 'SENIOR': '고급', 'MASTER': '특급'});
const aipJobStatus = LabelMap('aipJobStatus', {'QUEUED': '대기', 'RUNNING': '실행 중', 'SUCCEEDED': '성공', 'FAILED': '실패(재시도 예정)', 'DEAD': '중단(DEAD)', 'PREEMPTED': '선점됨', 'CANCELLED': '취소'});
const aipServiceLabel = LabelMap('aipServiceLabel', {'CRACK_DETECT': '균열 탐지', 'CRACK_MEASURE': '균열 측정', 'REPORT_DRAFT': '보고서 초안', 'REPORT_REVIEW': 'QAR 검토', 'KB_SEARCH': '지식 검색'});
const aipStageLabel = LabelMap('aipStageLabel', {'TRAINED': '학습 완료', 'EVALUATED': '평가 완료', 'REJECTED': '게이트 탈락', 'SHADOW': 'Shadow', 'CANARY': 'Canary', 'PRODUCTION': 'Production', 'ROLLED_BACK': '롤백', 'ARCHIVED': '보관'});
const aipRequiredApprover = <String, String>{'SHADOW': 'QA', 'PRODUCTION': 'EXEC'};
const aipSuggStatus = LabelMap('aipSuggStatus', {'SUGGESTED': '결정 대기', 'ACCEPTED': '수락', 'MODIFIED': '수정 수락', 'REJECTED': '거절', 'EXPIRED': '만료'});
const aipRejectReasons = LabelMap('aipRejectReasons', {'FALSE_POSITIVE': '오탐(균열 아님)', 'WRONG_TYPE': '결함 유형 다름', 'WIDTH_OFF': '폭 수치 틀림', 'GEOMETRY_OFF': '위치 · 형상 틀림'});
const coreProjectStatusLabel = LabelMap('coreProjectStatusLabel', {'PLANNED': '계획', 'IN_PROGRESS': '진행', 'FIELD_DONE': '현장 완료', 'REPORTING': '보고서 작성', 'IN_REVIEW': '검토', 'DELIVERED': '납품', 'CLOSED': '종료', 'CANCELLED': '취소'});
const coreRoleInProjectLabel = LabelMap('coreRoleInProjectLabel', {'RESP': '책임', 'PART': '참여', 'QA': '품질', 'SUPPORT': '지원'});
const corePeriodStatusLabel = LabelMap('corePeriodStatusLabel', {'OPEN': '열림', 'CLOSING': '마감 중', 'CLOSED': '마감', 'REOPENED': '재오픈'});
const coreCloseBlockerLabel = LabelMap('coreCloseBlockerLabel', {'HRQ_MONTH_NOT_CLOSED': 'HRQ 월 마감 전(타임시트 인·일 확정 필요)', 'MANDAY_NOT_RECONCILED': 'HRQ↔CST 인·일 대사 결과 없음', 'MANDAY_RECONCILIATION_MISMATCH': 'HRQ↔CST 인·일 대사 불일치(MISMATCH)'});
const coreCorrectionRoleLabel = LabelMap('coreCorrectionRoleLabel', {'ORIGINAL': '정정 전', 'REVERSAL': '역분개', 'REPLACEMENT': '정정 후'});
const demPackageTypeLabel = LabelMap('demPackageTypeLabel', {'DEM_PLAN': '해체계획', 'DEM_SAFETY': '해체 안전', 'DEM_TEMP': '가설', 'DEM_SUPERVISION': '해체 감리', 'STR_DESIGN': '구조 설계', 'STR_REVIEW': '구조 검토', 'STR_SUPERVISION': '구조 감리', 'VE': 'VE'});
const demProjectStatusLabel = LabelMap('demProjectStatusLabel', {'DRAFT': '초안', 'PLANNING': '계획', 'REVIEWING': '검토', 'PERMIT_PENDING': '허가 대기', 'IN_PROGRESS': '공사 중', 'SUSPENDED': '중지', 'COMPLETING': '완료 신고', 'CLOSED': '종료'});
const demPhaseLabel = LabelMap('demPhaseLabel', {'TEMPORARY': '가설', 'ASBESTOS_CHECK': '석면 확인', 'UPPER_DEMOLITION': '상부 해체', 'LOWER_DEMOLITION': '하부 해체', 'DEBRIS_OUT': '잔재 반출'});
const demRevisionStatusLabel = LabelMap('demRevisionStatusLabel', {'WIP': '작성 중', 'INTERNAL_REVIEW': '내부 검토', 'APPROVED': '승인', 'ISSUED': '발행', 'SUPERSEDED': '대체됨'});
const demPurposeLabel = LabelMap('demPurposeLabel', {'FOR_REVIEW': '검토용', 'FOR_APPROVAL': '승인용', 'FOR_CONSTRUCTION': '시공용'});
const demCommentStatusLabel = LabelMap('demCommentStatusLabel', {'OPEN': '미결', 'RESPONDED': '회신', 'ACCEPTED': '수용', 'REJECTED': '재검토 요청', 'CLOSED': '종결'});
const demAmendableFields = LabelMap('demAmendableFields', {'remarks': '특기 사항', 'progressPct': '공정률(%)', 'workersCount': '작업 인원', 'phaseCode': '공정', 'weather': '날씨', 'equipment': '장비', 'checklist': '점검표'});
const demAmendmentStatus = LabelMap('demAmendmentStatus', {'APPLIED': '적용됨', 'PENDING': '승인 대기', 'REJECTED': '반려', 'APPROVED': '승인 · 적용'});
const eqpEquipmentStatusLabel = LabelMap('eqpEquipmentStatusLabel', {'REGISTERED': '등록(교정 전)', 'AVAILABLE': '사용 가능', 'RESERVED': '예약됨', 'CHECKED_OUT': '반출 중', 'CAL_DUE': '교정 필요', 'IN_CALIBRATION': '교정 중', 'BROKEN': '고장', 'IN_REPAIR': '수리 중', 'LOST': '분실', 'DISPOSED': '폐기'});
const eqpCalStatus = LabelMap('eqpCalStatus', {'VALID': '교정 유효', 'DUE_SOON': '교정 임박', 'EXPIRED': '교정 만료', 'FAILED': '교정 불합격', 'NONE': '교정 이력 없음', 'NOT_REQUIRED': '교정 불필요'});
const eqpReservationStatusLabel = LabelMap('eqpReservationStatusLabel', {'REQUESTED': '승인 대기', 'CONFIRMED': '확정', 'REJECTED': '반려', 'IN_USE': '사용 중', 'CANCELLED': '취소', 'EXPIRED': '만료', 'RETURNED': '반납', 'OVERDUE': '반납 지연'});
const facBuildingStatusLabel = LabelMap('facBuildingStatusLabel', {'DRAFT': '초안(수기)', 'VERIFIED': '대장 확인', 'CLASSIFIED': '분류 확정', 'ACTIVE': '운영', 'RECLASSIFY_REQUIRED': '재분류 필요', 'MERGED': '병합됨', 'DEMOLISHED': '해체', 'INACTIVE': '비활성'});
const facDataSourceLabel = LabelMap('facDataSourceLabel', {'REGISTER': '건축물대장', 'MANUAL': '수기 입력', 'MIGRATION': '이관'});
const facLookupFailureLabel = LabelMap('facLookupFailureLabel', {'ADDRESS_NOT_FOUND': '주소를 찾지 못했습니다', 'NOT_CONFIGURED': '공공 API 미설정', 'API_ERROR': '공공 API 오류', 'TIMEOUT': '공공 API 시간 초과', 'HTTP_5XX': '공공 API 장애', 'QUOTA_EXCEEDED': '공공 API 호출 한도 초과'});
const facInspectionTypeLabel = LabelMap('facInspectionTypeLabel', {'REGULAR': '정기안전점검', 'DETAILED': '정밀안전점검', 'PRECISION_DIAG': '정밀안전진단', 'EMERGENCY': '긴급안전점검', 'BMA_CHECK': '건축물관리 점검'});
const facDueStatusLabel = LabelMap('facDueStatusLabel', {'SCHEDULED': '예정', 'APPROACHING_180': '180일 전', 'APPROACHING_90': '90일 전', 'APPROACHING_30': '30일 전', 'OVERDUE': '기한 경과', 'CONTRACTED': '계약됨'});
const fcdGradeLabel = LabelMap('fcdGradeLabel', {'HIGH': '고위험', 'EXPLAIN': '소명 필요', 'WATCH': '관찰', 'NORMAL': '정상'});
const fcdCaseStatusLabel = LabelMap('fcdCaseStatusLabel', {'OPEN': '열림', 'EXPLANATION_REQUESTED': '소명 요청', 'OVERDUE': '기한 경과', 'SUBMITTED': '소명 제출', 'SUPPLEMENT_REQUESTED': '보완 요청', 'ESCALATED': '상향', 'RESOLVED_LEGIT': '판정: 정당', 'RESOLVED_MISUSE': '판정: 부정', 'RECOVERY': '환수', 'CLOSED': '종결'});
const fcdLabelLabel = LabelMap('fcdLabelLabel', {'LEGIT': '정당 사용', 'FALSE_POSITIVE': '오탐', 'MINOR_VIOLATION': '경미 위반', 'MISUSE': '부정 사용'});
const fcdBatchStatusLabel = LabelMap('fcdBatchStatusLabel', {'UPLOADED': '업로드', 'PARSED': '파싱', 'NEEDS_MAPPING': '매핑 필요', 'VALIDATED': '검증 완료(확정 전)', 'COMMITTED': '확정', 'DISCARDED': '폐기', 'ROLLED_BACK': '롤백', 'PARTIALLY_ROLLED_BACK': '부분 롤백', 'FAILED': '실패'});
const fcdCardTypeLabel = LabelMap('fcdCardTypeLabel', {'PERSONAL_ASSIGNED': '개인 지정', 'SHARED': '공용(대여)'});
const fldSurveyTypeLabel = LabelMap('fldSurveyTypeLabel', {'REGULAR': '정기점검', 'PRECISE_INSPECTION': '정밀점검', 'PRECISE_DIAGNOSIS': '정밀진단', 'ADJACENT_PRE': '인접 사전조사', 'ADJACENT_POST': '인접 사후조사', 'DEMOLITION': '해체'});
const fldZoneStatusLabel = LabelMap('fldZoneStatusLabel', {'NOT_STARTED': '시작 전', 'IN_PROGRESS': '조사 중', 'LOCKED': '잠금'});
const fldLockIssueLabel = LabelMap('fldLockIssueLabel', {'REQUIRED_MISSING': '필수 측정 누락', 'OPEN_CONFLICT': '미해결 충돌', 'AI_SUGGESTION_PENDING': 'AI 제안 미결정', 'PHOTO_REJECTED': '사진 검증 실패'});
const fldResolutionLabel = LabelMap('fldResolutionLabel', {'KEEP_SERVER': '서버 값 유지', 'KEEP_CLIENT': '기기 값 채택', 'MERGE': '직접 값 입력(병합)'});
const fldUploadState = LabelMap('fldUploadState', {'PENDING': '업로드 대기', 'UPLOADING': '업로드 중', 'VERIFIED': '해시 검증 완료', 'REJECTED': '검증 실패(재업로드)'});
const hrqWorkTypeLabel = LabelMap('hrqWorkTypeLabel', {'FIELD': '현장', 'OFFICE': '내근', 'REPORT': '보고서', 'TRAVEL': '출장 이동', 'REVIEW': '검토', 'LABELING': '라벨링'});
const hrqTsStatusLabel = LabelMap('hrqTsStatusLabel', {'DRAFT': '임시저장', 'SUBMITTED': '제출', 'APPROVED': '승인', 'LOCKED': '마감', 'SUPERSEDED': '정정됨'});
const hrqCredStatusLabel = LabelMap('hrqCredStatusLabel', {'PENDING': '승인 대기', 'VALID': '유효', 'EXPIRING': '만료 임박', 'EXPIRED': '만료', 'REJECTED': '반려', 'SUPERSEDED': '대체됨', 'REVOKED': '취소'});
const hrqGradeLabel = LabelMap('hrqGradeLabel', {'JUNIOR': '초급', 'INTER': '중급', 'SENIOR': '고급', 'MASTER': '특급'});
const ptlKindLabel = LabelMap('ptlKindLabel', {'QUOTE': '견적 요청', 'EMERGENCY': '긴급 점검', 'REINSPECTION': '재점검', 'VERIFY_REPAIR': '보수 확인'});
const ptlReasonLabel = LabelMap('ptlReasonLabel', {'EARTHQUAKE': '지진', 'FIRE': '화재', 'CRACK_GROWTH': '균열 진행', 'LEAK': '누수', 'OTHER': '기타'});
const ptlSeverityTone = <String, String>{'OVERDUE': 'danger', 'RED': 'danger', 'YELLOW': 'warn', 'GREEN': 'ok'};
const rptReportTypeLabel = LabelMap('rptReportTypeLabel', {'RT_REG': '정기안전점검', 'RT_PRC': '정밀안전점검', 'RT_PSD': '정밀안전진단', 'RT_EMG': '긴급안전점검', 'RT_BLD': '건축물 점검', 'RT_SEI': '내진성능평가', 'RT_ADJ_PRE': '인접 사전조사', 'RT_ADJ_POST': '인접 사후조사', 'RT_DEM': '해체 감리'});
const rptIndicatorLabel = LabelMap('rptIndicatorLabel', {'crack_width_mm': '균열 최대폭', 'spall_m2_per_member': '박리 · 박락 면적(부재당)', 'rebar_exposure_ratio': '철근 노출 비율'});
const salStageLabel = LabelMap('salStageLabel', {'LEAD': '리드', 'QUALIFYING': '검토', 'PROPOSING': '제안', 'NEGOTIATING': '협상', 'BIDDING': '입찰 준비', 'BID_APPROVED': '입찰 승인', 'SUBMITTED': '제출', 'WON': '수주', 'LOST': '실주', 'DROPPED': '중단', 'CONTRACTED': '계약'});
const salEstimateStatusLabel = LabelMap('salEstimateStatusLabel', {'DRAFT': '작성 중', 'PENDING_APPROVAL': '할인 승인 대기', 'ISSUED': '발행', 'SENT': '송부', 'ACCEPTED': '수락', 'REJECTED': '거절', 'SUPERSEDED': '대체됨', 'EXPIRED': '만료'});
const salLostReasonLabel = LabelMap('salLostReasonLabel', {'PRICE': '가격', 'PERFORMANCE': '실적', 'STAFF': '인력', 'SCHEDULE': '일정', 'COMPETITOR': '경쟁사', 'OTHER': '기타'});
const salNoticeStatusLabel = LabelMap('salNoticeStatusLabel', {'NEW': '신규', 'WATCHING': '관심', 'IGNORED': '제외', 'CONVERTED': '기회 전환', 'SUPERSEDED': '정정됨(이전 차수)', 'CANCELLED': '취소'});
const salCapabilityLabel = LabelMap('salCapabilityLabel', {'SIMILAR_PERFORMANCE': '유사 용역 실적(5년)', 'ENGINEERS': '기술자 보유', 'CREDIT': '신용 등급', 'BONUS_DISABLED_STD': '가점 — 장애인 표준사업장'});
const authRoleLabels = LabelMap('authRoleLabels', {'EXEC': '임원', 'SALES': '영업', 'PM': '책임기술자', 'ENG': '참여기술자', 'QA': '품질검토자', 'ADMIN': '경영지원', 'LABELER': '라벨러', 'CUSTOMER': '고객', 'SYSADMIN': '시스템 관리자', 'EMPLOYEE': '직원', 'FIN': '재무', 'AUDITOR': '감사'});

/// 코드값을 표시 이름으로. 표에 없으면 코드 그대로.
String lbl(Map<String, String> m, Object? code) => code == null ? '—' : (m['$code'] ?? '$code');

/// SAL 영업기회 단계 전이표(서버 OpportunityStage.NEXT 와 같음)
const salStageNext = <String, List<String>>{
  'LEAD': ['QUALIFYING', 'DROPPED'],
  'QUALIFYING': ['PROPOSING', 'BIDDING', 'DROPPED'],
  'BIDDING': ['BID_APPROVED', 'DROPPED'],
  'BID_APPROVED': ['SUBMITTED'],
  'SUBMITTED': ['WON', 'LOST'],
  'PROPOSING': ['NEGOTIATING'],
  'NEGOTIATING': ['PROPOSING', 'WON', 'LOST'],
  'WON': ['CONTRACTED'],
  'LOST': [], 'DROPPED': [], 'CONTRACTED': [],
};
const salSystemOnlyStages = ['WON', 'CONTRACTED', 'BID_APPROVED'];
const salBoardStages = [
  'LEAD', 'QUALIFYING', 'PROPOSING', 'NEGOTIATING', 'BIDDING', 'BID_APPROVED', 'SUBMITTED', 'WON', 'CONTRACTED', 'LOST', 'DROPPED',
];

/// AIP 모델 단계 전이(서버 ModelStage.NEXT)
const aipNextStages = <String, List<String>>{
  'TRAINED': ['EVALUATED'], 'EVALUATED': ['REJECTED', 'SHADOW'], 'SHADOW': ['CANARY', 'ROLLED_BACK'],
  'CANARY': ['PRODUCTION', 'ROLLED_BACK'], 'PRODUCTION': ['ARCHIVED'], 'REJECTED': [], 'ROLLED_BACK': [], 'ARCHIVED': [],
};

/// DEM 검토의견 상태 전이
const demCommentNext = <String, List<String>>{
  'OPEN': ['RESPONDED', 'CLOSED'], 'RESPONDED': ['ACCEPTED', 'REJECTED'], 'REJECTED': ['RESPONDED'], 'ACCEPTED': ['CLOSED'],
  'CLOSED': [],
};

const rptRevSteps = LabelMap('rptRevSteps', {
  'DRAFT': '초안', 'SNAPSHOT_FROZEN': '스냅샷 동결', 'COMPOSING': '작성', 'IN_REVIEW': 'QAR 검토', 'APPROVED': '승인',
  'PUBLISHED': '발행', 'DELIVERED': '납품',
});
const qarReviewSteps = LabelMap('qarReviewSteps', {
  'SELF_CHECK': '자체검토', 'SUBMITTED': '제출', 'AI_REVIEWING': 'AI 검토', 'QA_REVIEWING': 'QA 검토',
  'PENDING_APPROVAL': '책임기술자 승인', 'APPROVED': '승인',
});

/// FLD 결함 유형 코드(서버 DefectTypes.REQUIRED — 괄호 안은 필수 측정 항목)
const fldDefectTypes = LabelMap('fldDefectTypes', {
  'CRK': '균열 (width_mm · length_m)', 'SPL': '박리 (area_m2)', 'SPA': '박락 (area_m2)', 'RBX': '철근 노출 (length_m)',
  'COR': '부식 (area_m2)', 'EFF': '백태 (area_m2)', 'LEK': '누수 (area_m2)', 'HCB': '재료분리 (area_m2)',
  'DEF': '처짐 (deflection_mm)', 'TLT': '기울기 (tilt_permil)', 'DMG': '파손 (area_m2 또는 count)', 'FIN': '마감재 (area_m2)',
});
const fldMeasureUnits = <String, String>{
  'width_mm': 'mm', 'length_m': 'm', 'area_m2': 'm2', 'depth_mm': 'mm', 'deflection_mm': 'mm', 'span_m': 'm',
  'tilt_permil': 'permil', 'count': 'ea', 'exposed_length_m': 'm',
};
const fldMeasureMethods = ['VISUAL', 'INSTRUMENT', 'GAUGE', 'AI', 'DRAWING_CALC'];
