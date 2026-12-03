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
}
