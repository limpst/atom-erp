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
}
