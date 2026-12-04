// ignore_for_file: deprecated_member_use
import 'dart:async';

import 'package:flutter/foundation.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_localizations/flutter_localizations.dart';
import 'package:intl/intl.dart' as intl;

import 'app_localizations_en.dart';
import 'app_localizations_ko.dart';
import 'app_localizations_vi.dart';

// ignore_for_file: type=lint

/// Callers can lookup localized strings with an instance of AppLocalizations
/// returned by `AppLocalizations.of(context)`.
///
/// Applications need to include `AppLocalizations.delegate()` in their app's
/// `localizationDelegates` list, and the locales they support in the app's
/// `supportedLocales` list. For example:
///
/// ```dart
/// import 'l10n/app_localizations.dart';
///
/// return MaterialApp(
///   localizationsDelegates: AppLocalizations.localizationsDelegates,
///   supportedLocales: AppLocalizations.supportedLocales,
///   home: MyApplicationHome(),
/// );
/// ```
///
/// ## Update pubspec.yaml
///
/// Please make sure to update your pubspec.yaml to include the following
/// packages:
///
/// ```yaml
/// dependencies:
///   # Internationalization support.
///   flutter_localizations:
///     sdk: flutter
///   intl: any # Use the pinned version from flutter_localizations
///
///   # Rest of dependencies
/// ```
///
/// ## iOS Applications
///
/// iOS applications define key application metadata, including supported
/// locales, in an Info.plist file that is built into the application bundle.
/// To configure the locales supported by your app, you’ll need to edit this
/// file.
///
/// First, open your project’s ios/Runner.xcworkspace Xcode workspace file.
/// Then, in the Project Navigator, open the Info.plist file under the Runner
/// project’s Runner folder.
///
/// Next, select the Information Property List item, select Add Item from the
/// Editor menu, then select Localizations from the pop-up menu.
///
/// Select and expand the newly-created Localizations item then, for each
/// locale your application supports, add a new item and select the locale
/// you wish to add from the pop-up menu in the Value field. This list should
/// be consistent with the languages listed in the AppLocalizations.supportedLocales
/// property.
abstract class AppLocalizations {
  AppLocalizations(String locale)
    : localeName = intl.Intl.canonicalizedLocale(locale.toString());

  final String localeName;

  static AppLocalizations of(BuildContext context) {
    return Localizations.of<AppLocalizations>(context, AppLocalizations)!;
  }

  static const LocalizationsDelegate<AppLocalizations> delegate =
      _AppLocalizationsDelegate();

  /// A list of this localizations delegate along with the default localizations
  /// delegates.
  ///
  /// Returns a list of localizations delegates containing this delegate along with
  /// GlobalMaterialLocalizations.delegate, GlobalCupertinoLocalizations.delegate,
  /// and GlobalWidgetsLocalizations.delegate.
  ///
  /// Additional delegates can be added by appending to this list in
  /// MaterialApp. This list does not have to be used at all if a custom list
  /// of delegates is preferred or required.
  static const List<LocalizationsDelegate<dynamic>> localizationsDelegates =
      <LocalizationsDelegate<dynamic>>[
        delegate,
        GlobalMaterialLocalizations.delegate,
        GlobalCupertinoLocalizations.delegate,
        GlobalWidgetsLocalizations.delegate,
      ];

  /// A list of this localizations delegate's supported locales.
  static const List<Locale> supportedLocales = <Locale>[
    Locale('ko'),
    Locale('en'),
    Locale('vi'),
  ];

  /// 앱 이름(창 제목 · 메뉴 머리)
  ///
  /// In ko, this message translates to:
  /// **'에이톰 ERP'**
  String get appTitle;

  /// 브라우저 탭 제목 = 메뉴 이름 — 앱 이름(WCAG 2.4.2)
  ///
  /// In ko, this message translates to:
  /// **'{menu} — 에이톰 ERP'**
  String pageTitleWithMenu(String menu);

  /// 시작 때 인증 상태 확인
  ///
  /// In ko, this message translates to:
  /// **'인증 확인 중…'**
  String get authChecking;

  /// OIDC 모드 로그인 안내
  ///
  /// In ko, this message translates to:
  /// **'Keycloak(OIDC) 로그인이 필요합니다.'**
  String get loginOidcRequired;

  /// dev 헤더 인증 모드 안내
  ///
  /// In ko, this message translates to:
  /// **'사용자를 선택하세요(dev 헤더 인증).'**
  String get loginPickDevUser;

  /// 로그인 버튼
  ///
  /// In ko, this message translates to:
  /// **'로그인'**
  String get loginButton;

  /// 로그아웃 버튼
  ///
  /// In ko, this message translates to:
  /// **'로그아웃'**
  String get logoutButton;

  /// 직원이 /portal 에 들어왔을 때
  ///
  /// In ko, this message translates to:
  /// **'고객 포털은 고객(CUSTOMER) 계정 전용입니다'**
  String get portalCustomerOnly;

  /// 없는 경로
  ///
  /// In ko, this message translates to:
  /// **'페이지를 찾을 수 없습니다'**
  String get pageNotFound;

  /// 상단 dev 인증 배지
  ///
  /// In ko, this message translates to:
  /// **'DEV 헤더 인증'**
  String get devAuthBadge;

  /// dev 인증 배지 설명
  ///
  /// In ko, this message translates to:
  /// **'개발 모드: X-Actor-Id · X-Roles(· X-Client-Org-Id) 헤더로 인증(local-noauth)'**
  String get devAuthTooltip;

  /// dev 사용자 선택 칸
  ///
  /// In ko, this message translates to:
  /// **'사용자 선택'**
  String get userPickerHint;

  /// 고객 사용자 선택 때 고객사를 못 찾음
  ///
  /// In ko, this message translates to:
  /// **'고객사 \"{clientName}\" 를 찾지 못했습니다(dev 시드 확인)'**
  String clientOrgNotFound(String clientName);

  /// 밝은/어두운 테마 버튼
  ///
  /// In ko, this message translates to:
  /// **'테마 전환'**
  String get themeToggle;

  /// 언어 선택 메뉴 버튼
  ///
  /// In ko, this message translates to:
  /// **'언어 선택'**
  String get languageMenu;

  /// 언어 이름(자기 언어로 — 세 파일 같은 값)
  ///
  /// In ko, this message translates to:
  /// **'한국어'**
  String get languageKo;

  /// 언어 이름(자기 언어로 — 세 파일 같은 값)
  ///
  /// In ko, this message translates to:
  /// **'English'**
  String get languageEn;

  /// 언어 이름(자기 언어로 — 세 파일 같은 값)
  ///
  /// In ko, this message translates to:
  /// **'Tiếng Việt'**
  String get languageVi;

  /// 키보드 첫 Tab 본문 건너뛰기(WCAG 2.4.1)
  ///
  /// In ko, this message translates to:
  /// **'본문으로 건너뛰기'**
  String get skipToContent;

  /// 오류 상자 제목(서버 오류 아님)
  ///
  /// In ko, this message translates to:
  /// **'오류'**
  String get commonError;

  /// 다시 시도 버튼
  ///
  /// In ko, this message translates to:
  /// **'다시 시도'**
  String get commonRetry;

  /// 동작 성공 알림 기본 문구
  ///
  /// In ko, this message translates to:
  /// **'완료'**
  String get commonDone;

  /// 입력 대화상자 기본 저장 버튼
  ///
  /// In ko, this message translates to:
  /// **'저장'**
  String get commonSave;

  /// 취소 버튼
  ///
  /// In ko, this message translates to:
  /// **'취소'**
  String get commonCancel;

  /// 확인 버튼
  ///
  /// In ko, this message translates to:
  /// **'확인'**
  String get commonOk;

  /// 닫기 버튼
  ///
  /// In ko, this message translates to:
  /// **'닫기'**
  String get commonClose;

  /// 필수 입력 칸이 비었을 때
  ///
  /// In ko, this message translates to:
  /// **'{label} 을(를) 입력하세요'**
  String formRequired(String label);

  /// 숫자 칸에 숫자가 아닌 값
  ///
  /// In ko, this message translates to:
  /// **'{label} 은(는) 숫자'**
  String formNumber(String label);

  /// 표에 행이 없을 때 기본 문구
  ///
  /// In ko, this message translates to:
  /// **'데이터가 없습니다'**
  String get tableEmpty;

  /// 표 검색 칸
  ///
  /// In ko, this message translates to:
  /// **'검색(모든 칸)'**
  String get tableSearchHint;

  /// 검색 결과 수 / 전체 행 수
  ///
  /// In ko, this message translates to:
  /// **'{shown} / {total}건'**
  String tableCount(int shown, int total);

  /// 선택 체크 열 머리
  ///
  /// In ko, this message translates to:
  /// **'선택'**
  String get tableSelectColumn;

  /// 행 동작 열(화면 낭독기 이름)
  ///
  /// In ko, this message translates to:
  /// **'동작'**
  String get tableActionsColumn;

  /// 정렬 머리 칸 화면 낭독기 이름
  ///
  /// In ko, this message translates to:
  /// **'{label} 열'**
  String tableColumnSemantics(String label);

  /// 정렬 상태
  ///
  /// In ko, this message translates to:
  /// **'정렬 안 됨'**
  String get tableSortNone;

  /// 정렬 상태
  ///
  /// In ko, this message translates to:
  /// **'오름차순 정렬됨'**
  String get tableSortAsc;

  /// 정렬 상태
  ///
  /// In ko, this message translates to:
  /// **'내림차순 정렬됨'**
  String get tableSortDesc;

  /// 정렬 머리 칸 사용법(화면 낭독기)
  ///
  /// In ko, this message translates to:
  /// **'누르면 오름차순 → 내림차순 → 원래 순서'**
  String get tableSortHint;

  /// CSV 저장 알림
  ///
  /// In ko, this message translates to:
  /// **'{filename} {rows}행 저장'**
  String csvSaved(String filename, int rows);

  /// 파일 저장을 못 하는 기기
  ///
  /// In ko, this message translates to:
  /// **'이 기기에서는 파일 저장 미지원 — web 에서 받으세요'**
  String get fileSaveUnsupported;

  /// 서버 파일 받기 성공
  ///
  /// In ko, this message translates to:
  /// **'{name} {bytes} bytes 저장'**
  String downloadSaved(String name, int bytes);

  /// 서버 파일을 받았지만 기기에 저장 못 함
  ///
  /// In ko, this message translates to:
  /// **'{name} {bytes} bytes (이 기기에서는 저장 미지원 — web 에서 받으세요)'**
  String downloadNotSaved(String name, int bytes);

  /// 프로젝트 선택 칸
  ///
  /// In ko, this message translates to:
  /// **'프로젝트'**
  String get projectPickerLabel;

  /// 역할 안내의 기본 대상
  ///
  /// In ko, this message translates to:
  /// **'이 화면'**
  String get roleGateThisScreen;

  /// 역할이 없을 때(서버도 같은 역할로 막음)
  ///
  /// In ko, this message translates to:
  /// **'{what}은(는) {roles} 역할만 볼 수 있습니다'**
  String roleGateDenied(String what, String roles);

  /// 꺾은선 차트 요약 첫머리(화면 낭독기)
  ///
  /// In ko, this message translates to:
  /// **'꺾은선 차트'**
  String get chartLine;

  /// 차트 요약 — 가로 축
  ///
  /// In ko, this message translates to:
  /// **'가로 축 {first} ~ {last} ({count}개).'**
  String chartXAxis(String first, String last, int count);

  /// 차트 요약 — 값 없는 계열
  ///
  /// In ko, this message translates to:
  /// **'{label}: 값 없음.'**
  String chartSeriesEmpty(String label);

  /// 차트 요약 — 계열 값
  ///
  /// In ko, this message translates to:
  /// **'{label}: {count}개, 처음 {first}, 마지막 {last}, 최소 {min}, 최대 {max}.'**
  String chartSeries(
    String label,
    int count,
    String first,
    String last,
    String min,
    String max,
  );

  /// 서버 연결 실패(status 0 · NETWORK)
  ///
  /// In ko, this message translates to:
  /// **'서버에 연결할 수 없습니다'**
  String get errNetworkTitle;

  /// 서버 연결 실패 설명
  ///
  /// In ko, this message translates to:
  /// **'백엔드에 연결하지 못했습니다. 서버가 실행 중인지, 네트워크가 되는지 확인하세요.'**
  String get errNetworkDetail;

  /// HTTP 400
  ///
  /// In ko, this message translates to:
  /// **'요청 값이 올바르지 않습니다'**
  String get errStatus400;

  /// HTTP 401
  ///
  /// In ko, this message translates to:
  /// **'로그인이 필요합니다(인증 만료)'**
  String get errStatus401;

  /// HTTP 403
  ///
  /// In ko, this message translates to:
  /// **'이 작업을 할 권한이 없습니다'**
  String get errStatus403;

  /// HTTP 404
  ///
  /// In ko, this message translates to:
  /// **'대상을 찾을 수 없습니다'**
  String get errStatus404;

  /// HTTP 409
  ///
  /// In ko, this message translates to:
  /// **'상태가 맞지 않거나 다른 사용자가 먼저 바꿨습니다. 새로 불러온 뒤 다시 하세요'**
  String get errStatus409;

  /// HTTP 412 — ETag 불일치
  ///
  /// In ko, this message translates to:
  /// **'버전(ETag)이 맞지 않습니다. 새로 불러온 뒤 다시 하세요'**
  String get errStatus412;

  /// HTTP 422
  ///
  /// In ko, this message translates to:
  /// **'업무 규칙에 맞지 않습니다'**
  String get errStatus422;

  /// HTTP 428 — If-Match 없음
  ///
  /// In ko, this message translates to:
  /// **'버전(If-Match)이 필요합니다'**
  String get errStatus428;

  /// HTTP 429
  ///
  /// In ko, this message translates to:
  /// **'요청이 너무 많습니다. 잠시 뒤 다시 하세요'**
  String get errStatus429;

  /// HTTP 5xx
  ///
  /// In ko, this message translates to:
  /// **'서버 오류입니다. 잠시 뒤 다시 하세요'**
  String get errStatus5xx;

  /// 오류 본문은 서버 언어 그대로라는 안내
  ///
  /// In ko, this message translates to:
  /// **'자세한 내용은 서버가 보낸 문구입니다'**
  String get errServerTextNote;

  /// nav 그룹 COMMON
  ///
  /// In ko, this message translates to:
  /// **'공통'**
  String get navGroupCommon;

  /// nav 그룹 G1
  ///
  /// In ko, this message translates to:
  /// **'G1 현장·비전 AI'**
  String get navGroupG1;

  /// nav 그룹 G2
  ///
  /// In ko, this message translates to:
  /// **'G2 진단 보고·표준'**
  String get navGroupG2;

  /// nav 그룹 G3
  ///
  /// In ko, this message translates to:
  /// **'G3 재무·회계·감사'**
  String get navGroupG3;

  /// nav 그룹 G4
  ///
  /// In ko, this message translates to:
  /// **'G4 영업·견적·고객'**
  String get navGroupG4;

  /// nav 그룹 G5
  ///
  /// In ko, this message translates to:
  /// **'G5 인력·자원'**
  String get navGroupG5;

  /// nav 그룹 G6
  ///
  /// In ko, this message translates to:
  /// **'G6 감리·해체'**
  String get navGroupG6;

  /// /
  ///
  /// In ko, this message translates to:
  /// **'대시보드'**
  String get navHome;

  /// /inbox
  ///
  /// In ko, this message translates to:
  /// **'내 할 일'**
  String get navInbox;

  /// /projects
  ///
  /// In ko, this message translates to:
  /// **'프로젝트'**
  String get navProjects;

  /// /admin/sales-group
  ///
  /// In ko, this message translates to:
  /// **'관리 › 영업팀장 그룹'**
  String get navAdminSalesGroup;

  /// /admin/qa-reviewers
  ///
  /// In ko, this message translates to:
  /// **'관리 › QA 검토자'**
  String get navAdminQaReviewers;

  /// /admin/labor-rates
  ///
  /// In ko, this message translates to:
  /// **'관리 › 표준 노임 단가'**
  String get navAdminLaborRates;

  /// /fld
  ///
  /// In ko, this message translates to:
  /// **'현장조사 (관리)'**
  String get navFld;

  /// /fld/field
  ///
  /// In ko, this message translates to:
  /// **'현장조사 기록 (오프라인)'**
  String get navFldField;

  /// /fld/setup
  ///
  /// In ko, this message translates to:
  /// **'조사 회차 · 구역 설정'**
  String get navFldSetup;

  /// /aip
  ///
  /// In ko, this message translates to:
  /// **'AI Job · 모델 · 제안'**
  String get navAip;

  /// /aip/crack-review
  ///
  /// In ko, this message translates to:
  /// **'AI 균열 검토'**
  String get navAipCrackReview;

  /// /defect-trend
  ///
  /// In ko, this message translates to:
  /// **'결함 진행 추적'**
  String get navDefectTrend;

  /// /aip/labeling
  ///
  /// In ko, this message translates to:
  /// **'균열 라벨링 작업'**
  String get navAipLabeling;

  /// /aip/label-review
  ///
  /// In ko, this message translates to:
  /// **'라벨 검수 · 할당'**
  String get navAipLabelReview;

  /// /drone
  ///
  /// In ko, this message translates to:
  /// **'드론 점검 · 비행계획'**
  String get navDrone;

  /// /fac/buildings
  ///
  /// In ko, this message translates to:
  /// **'시설물'**
  String get navFacBuildings;

  /// /fac/dues
  ///
  /// In ko, this message translates to:
  /// **'점검 도래'**
  String get navFacDues;

  /// /reports
  ///
  /// In ko, this message translates to:
  /// **'보고서 · QAR 검토'**
  String get navReports;

  /// /qar/ai-review
  ///
  /// In ko, this message translates to:
  /// **'AI 검토 결과 (QA)'**
  String get navQarAiReview;

  /// /rpt/glossary
  ///
  /// In ko, this message translates to:
  /// **'보고서 용어집 (다국어)'**
  String get navRptGlossary;

  /// /fcd/cases
  ///
  /// In ko, this message translates to:
  /// **'법인카드 검토 큐'**
  String get navFcdCases;

  /// /fcd/imports
  ///
  /// In ko, this message translates to:
  /// **'법인카드 가져오기 · 중복'**
  String get navFcdImports;

  /// /fcd/rulesets
  ///
  /// In ko, this message translates to:
  /// **'탐지 룰셋 (4-eyes)'**
  String get navFcdRulesets;

  /// /fcd/cards
  ///
  /// In ko, this message translates to:
  /// **'법인카드 목록'**
  String get navFcdCards;

  /// /cst/periods
  ///
  /// In ko, this message translates to:
  /// **'원가 회계기간 · 대사'**
  String get navCstPeriods;

  /// /cst/ledger
  ///
  /// In ko, this message translates to:
  /// **'원가 원장 · EVM'**
  String get navCstLedger;

  /// /cst/fx-rates
  ///
  /// In ko, this message translates to:
  /// **'다통화 원가 · 환율'**
  String get navCstFxRates;

  /// /sal/pipeline
  ///
  /// In ko, this message translates to:
  /// **'영업 파이프라인 · 공고'**
  String get navSalPipeline;

  /// /sal/estimates
  ///
  /// In ko, this message translates to:
  /// **'영업기회 · 견적'**
  String get navSalEstimates;

  /// /sal/due-leads
  ///
  /// In ko, this message translates to:
  /// **'점검 도래 자동 영업'**
  String get navSalDueLeads;

  /// 경로 없음(고객 전용 메뉴 안내)
  ///
  /// In ko, this message translates to:
  /// **'고객 포털(고객 전용 /portal)'**
  String get navPortal;

  /// /hrq/timesheets
  ///
  /// In ko, this message translates to:
  /// **'타임시트'**
  String get navHrqTimesheets;

  /// /hrq/people
  ///
  /// In ko, this message translates to:
  /// **'인력 · 자격'**
  String get navHrqPeople;

  /// /hrq/compliance
  ///
  /// In ko, this message translates to:
  /// **'등록요건 · 예측'**
  String get navHrqCompliance;

  /// /hrq/month-close
  ///
  /// In ko, this message translates to:
  /// **'HRQ 월 마감'**
  String get navHrqMonthClose;

  /// /hrq/standard-workplace
  ///
  /// In ko, this message translates to:
  /// **'표준사업장 고용 지표'**
  String get navHrqStandardWorkplace;

  /// /eqp/equipment
  ///
  /// In ko, this message translates to:
  /// **'장비 · 교정'**
  String get navEqpEquipment;

  /// /eqp/reservations
  ///
  /// In ko, this message translates to:
  /// **'장비 예약 · 반출'**
  String get navEqpReservations;

  /// /dem
  ///
  /// In ko, this message translates to:
  /// **'해체 · 감리'**
  String get navDem;

  /// /dem/logs
  ///
  /// In ko, this message translates to:
  /// **'감리일지 작성 · 정정'**
  String get navDemLogs;

  /// 고객 포털(lib/features/ptl) — 고객 포털 좁은 화면 앱 바 제목
  ///
  /// In ko, this message translates to:
  /// **'고객 포털'**
  String get ptlTitle;

  /// 고객 포털(lib/features/ptl) — 고객 포털 넓은 화면 상단 — 로그인한 고객 이름
  ///
  /// In ko, this message translates to:
  /// **'고객 포털 · {name}'**
  String ptlTitleWithName(String name);

  /// 고객 포털(lib/features/ptl) — 포털 탭 · 화면 제목 — 고객사 건물 목록(/portal)
  ///
  /// In ko, this message translates to:
  /// **'내 시설물'**
  String get ptlNavBuildings;

  /// 고객 포털(lib/features/ptl) — 포털 탭 · 화면 제목 — 납품된 보고서(/portal/reports)
  ///
  /// In ko, this message translates to:
  /// **'납품 보고서'**
  String get ptlNavReports;

  /// 고객 포털(lib/features/ptl) — 포털 탭 · 화면 제목 — 견적 · 긴급 점검 요청(/portal/requests)
  ///
  /// In ko, this message translates to:
  /// **'서비스 요청'**
  String get ptlNavRequests;

  /// 고객 포털(lib/features/ptl) — 포털 탭 · 화면 제목 — 알림(/portal/notifications)
  ///
  /// In ko, this message translates to:
  /// **'알림'**
  String get ptlNavNotifications;

  /// 고객 포털(lib/features/ptl) — 내 시설물 화면 — 건물 표 머리
  ///
  /// In ko, this message translates to:
  /// **'시설물'**
  String get ptlSectionBuildings;

  /// 고객 포털(lib/features/ptl) — 표 칸 — 건물 이름 · 동
  ///
  /// In ko, this message translates to:
  /// **'건물'**
  String get ptlColBuilding;

  /// 고객 포털(lib/features/ptl) — 표 칸 — 도로명 주소
  ///
  /// In ko, this message translates to:
  /// **'주소'**
  String get ptlColAddress;

  /// 고객 포털(lib/features/ptl) — 표 칸 — 시설물 안전등급(A~E)
  ///
  /// In ko, this message translates to:
  /// **'안전등급'**
  String get ptlColSafetyGrade;

  /// 고객 포털(lib/features/ptl) — 표 칸 — 다음 법정 점검(D-day · 종류 · 날짜)
  ///
  /// In ko, this message translates to:
  /// **'다음 점검'**
  String get ptlColNextInspection;

  /// 고객 포털(lib/features/ptl) — 표 칸 — 상태
  ///
  /// In ko, this message translates to:
  /// **'상태'**
  String get ptlColStatus;

  /// 고객 포털(lib/features/ptl) — 내 시설물 화면 — 점검 일정 표 머리
  ///
  /// In ko, this message translates to:
  /// **'점검 일정'**
  String get ptlSectionSchedule;

  /// 고객 포털(lib/features/ptl) — 표 칸 — 법정 점검 종류
  ///
  /// In ko, this message translates to:
  /// **'점검 종류'**
  String get ptlColInspectionType;

  /// 고객 포털(lib/features/ptl) — 표 칸 — 점검 기한 날짜
  ///
  /// In ko, this message translates to:
  /// **'도래일'**
  String get ptlColDueDate;

  /// 고객 포털(lib/features/ptl) — 납품 보고서 화면 안내 띠
  ///
  /// In ko, this message translates to:
  /// **'내려받을 때마다 PDF 에 고객사 번호 · 시각 · 다운로드 번호가 찍힙니다(워터마크).'**
  String get ptlReportsWatermark;

  /// 고객 포털(lib/features/ptl) — 납품 보고서 화면 — 표 머리
  ///
  /// In ko, this message translates to:
  /// **'보고서'**
  String get ptlSectionReports;

  /// 고객 포털(lib/features/ptl) — 표 칸 — 제목
  ///
  /// In ko, this message translates to:
  /// **'제목'**
  String get ptlColTitle;

  /// 고객 포털(lib/features/ptl) — 표 칸 — 보고서 종류 · 요청 종류
  ///
  /// In ko, this message translates to:
  /// **'종류'**
  String get ptlColType;

  /// 고객 포털(lib/features/ptl) — 표 칸 — 점검한 날짜
  ///
  /// In ko, this message translates to:
  /// **'점검일'**
  String get ptlColInspectionDate;

  /// 고객 포털(lib/features/ptl) — 표 칸 — 납품 시각
  ///
  /// In ko, this message translates to:
  /// **'납품'**
  String get ptlColDelivered;

  /// 고객 포털(lib/features/ptl) — 보고서 행 버튼 — 워터마크 PDF 내려받기
  ///
  /// In ko, this message translates to:
  /// **'PDF 받기'**
  String get ptlDownloadPdf;

  /// 고객 포털(lib/features/ptl) — 서비스 요청 화면 버튼 · 입력 대화상자 제목
  ///
  /// In ko, this message translates to:
  /// **'새 요청'**
  String get ptlNewRequest;

  /// 고객 포털(lib/features/ptl) — 새 요청 입력 칸 — 요청 종류(견적 · 긴급 점검 …)
  ///
  /// In ko, this message translates to:
  /// **'종류'**
  String get ptlFieldKind;

  /// 고객 포털(lib/features/ptl) — 새 요청 입력 칸 — 대상 시설물(선택)
  ///
  /// In ko, this message translates to:
  /// **'시설물'**
  String get ptlFieldFacility;

  /// 고객 포털(lib/features/ptl) — 새 요청 시설물 목록 — 고르지 않음
  ///
  /// In ko, this message translates to:
  /// **'(선택 안 함)'**
  String get ptlFacilityNone;

  /// 고객 포털(lib/features/ptl) — 새 요청 입력 칸 — 긴급 점검 사유
  ///
  /// In ko, this message translates to:
  /// **'사유(긴급 점검)'**
  String get ptlFieldReason;

  /// 고객 포털(lib/features/ptl) — 새 요청 입력 칸 · 표 칸 — 요청 · 알림 내용
  ///
  /// In ko, this message translates to:
  /// **'내용'**
  String get ptlFieldDescription;

  /// 고객 포털(lib/features/ptl) — 새 요청 입력 칸 — 고객 쪽 담당자 이름
  ///
  /// In ko, this message translates to:
  /// **'담당자'**
  String get ptlFieldContact;

  /// 고객 포털(lib/features/ptl) — 새 요청 대화상자 제출 버튼
  ///
  /// In ko, this message translates to:
  /// **'요청'**
  String get ptlSubmitRequest;

  /// 고객 포털(lib/features/ptl) — 요청 제출 성공 알림. kind = 요청 종류 이름, status = 서버 상태 코드
  ///
  /// In ko, this message translates to:
  /// **'{kind} 접수 — {status}'**
  String ptlRequestAccepted(String kind, String status);

  /// 고객 포털(lib/features/ptl) — 서비스 요청 화면 — 표 머리
  ///
  /// In ko, this message translates to:
  /// **'요청 내역'**
  String get ptlSectionRequestHistory;

  /// 고객 포털(lib/features/ptl) — 표 칸 — 요청 접수 시각
  ///
  /// In ko, this message translates to:
  /// **'접수'**
  String get ptlColReceived;

  /// 고객 포털(lib/features/ptl) — 표 칸 — 알림 시각
  ///
  /// In ko, this message translates to:
  /// **'시각'**
  String get ptlColTime;

  /// 고객 포털(lib/features/ptl) — 표 칸 — 알림 분류
  ///
  /// In ko, this message translates to:
  /// **'분류'**
  String get ptlColCategory;

  /// 고객 포털(lib/features/ptl) — 표 칸 — 읽은 시각
  ///
  /// In ko, this message translates to:
  /// **'읽음'**
  String get ptlColRead;

  /// 고객 포털(lib/features/ptl) — 읽음 칸 — 아직 안 읽은 알림
  ///
  /// In ko, this message translates to:
  /// **'안 읽음'**
  String get ptlUnread;

  /// 고객 포털(lib/features/ptl) — 알림 행 버튼 — 읽음 처리
  ///
  /// In ko, this message translates to:
  /// **'읽음'**
  String get ptlMarkRead;

  /// 고객 포털(lib/features/ptl) — 읽음 처리 성공 알림
  ///
  /// In ko, this message translates to:
  /// **'읽음'**
  String get ptlMarkedRead;

  /// 코드 라벨 adminSalesGroupLabel.SALES_LEAD (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'영업팀장(할인 한도 10%)'**
  String get lblAdminSalesGroupSalesLead;

  /// 코드 라벨 adminRateStatusLabel.DRAFT (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'승인 대기'**
  String get lblAdminRateStatusDraft;

  /// 코드 라벨 adminRateStatusLabel.APPROVED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'승인'**
  String get lblAdminRateStatusApproved;

  /// 코드 라벨 adminRateStatusLabel.REJECTED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'반려'**
  String get lblAdminRateStatusRejected;

  /// 코드 라벨 adminGradeLabel.JUNIOR (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'초급'**
  String get lblAdminGradeJunior;

  /// 코드 라벨 adminGradeLabel.INTER (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'중급'**
  String get lblAdminGradeInter;

  /// 코드 라벨 adminGradeLabel.SENIOR (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'고급'**
  String get lblAdminGradeSenior;

  /// 코드 라벨 adminGradeLabel.MASTER (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'특급'**
  String get lblAdminGradeMaster;

  /// 코드 라벨 aipJobStatus.QUEUED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'대기'**
  String get lblAipJobStatusQueued;

  /// 코드 라벨 aipJobStatus.RUNNING (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'실행 중'**
  String get lblAipJobStatusRunning;

  /// 코드 라벨 aipJobStatus.SUCCEEDED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'성공'**
  String get lblAipJobStatusSucceeded;

  /// 코드 라벨 aipJobStatus.FAILED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'실패(재시도 예정)'**
  String get lblAipJobStatusFailed;

  /// 코드 라벨 aipJobStatus.DEAD (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'중단(DEAD)'**
  String get lblAipJobStatusDead;

  /// 코드 라벨 aipJobStatus.PREEMPTED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'선점됨'**
  String get lblAipJobStatusPreempted;

  /// 코드 라벨 aipJobStatus.CANCELLED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'취소'**
  String get lblAipJobStatusCancelled;

  /// 코드 라벨 aipServiceLabel.CRACK_DETECT (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'균열 탐지'**
  String get lblAipServiceCrackDetect;

  /// 코드 라벨 aipServiceLabel.CRACK_MEASURE (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'균열 측정'**
  String get lblAipServiceCrackMeasure;

  /// 코드 라벨 aipServiceLabel.REPORT_DRAFT (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'보고서 초안'**
  String get lblAipServiceReportDraft;

  /// 코드 라벨 aipServiceLabel.REPORT_REVIEW (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'QAR 검토'**
  String get lblAipServiceReportReview;

  /// 코드 라벨 aipServiceLabel.KB_SEARCH (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'지식 검색'**
  String get lblAipServiceKbSearch;

  /// 코드 라벨 aipStageLabel.TRAINED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'학습 완료'**
  String get lblAipStageTrained;

  /// 코드 라벨 aipStageLabel.EVALUATED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'평가 완료'**
  String get lblAipStageEvaluated;

  /// 코드 라벨 aipStageLabel.REJECTED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'게이트 탈락'**
  String get lblAipStageRejected;

  /// 코드 라벨 aipStageLabel.SHADOW (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'Shadow'**
  String get lblAipStageShadow;

  /// 코드 라벨 aipStageLabel.CANARY (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'Canary'**
  String get lblAipStageCanary;

  /// 코드 라벨 aipStageLabel.PRODUCTION (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'Production'**
  String get lblAipStageProduction;

  /// 코드 라벨 aipStageLabel.ROLLED_BACK (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'롤백'**
  String get lblAipStageRolledBack;

  /// 코드 라벨 aipStageLabel.ARCHIVED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'보관'**
  String get lblAipStageArchived;

  /// 코드 라벨 aipSuggStatus.SUGGESTED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'결정 대기'**
  String get lblAipSuggStatusSuggested;

  /// 코드 라벨 aipSuggStatus.ACCEPTED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'수락'**
  String get lblAipSuggStatusAccepted;

  /// 코드 라벨 aipSuggStatus.MODIFIED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'수정 수락'**
  String get lblAipSuggStatusModified;

  /// 코드 라벨 aipSuggStatus.REJECTED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'거절'**
  String get lblAipSuggStatusRejected;

  /// 코드 라벨 aipSuggStatus.EXPIRED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'만료'**
  String get lblAipSuggStatusExpired;

  /// 코드 라벨 aipRejectReasons.FALSE_POSITIVE (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'오탐(균열 아님)'**
  String get lblAipRejectReasonsFalsePositive;

  /// 코드 라벨 aipRejectReasons.WRONG_TYPE (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'결함 유형 다름'**
  String get lblAipRejectReasonsWrongType;

  /// 코드 라벨 aipRejectReasons.WIDTH_OFF (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'폭 수치 틀림'**
  String get lblAipRejectReasonsWidthOff;

  /// 코드 라벨 aipRejectReasons.GEOMETRY_OFF (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'위치 · 형상 틀림'**
  String get lblAipRejectReasonsGeometryOff;

  /// 코드 라벨 coreProjectStatusLabel.PLANNED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'계획'**
  String get lblCoreProjectStatusPlanned;

  /// 코드 라벨 coreProjectStatusLabel.IN_PROGRESS (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'진행'**
  String get lblCoreProjectStatusInProgress;

  /// 코드 라벨 coreProjectStatusLabel.FIELD_DONE (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'현장 완료'**
  String get lblCoreProjectStatusFieldDone;

  /// 코드 라벨 coreProjectStatusLabel.REPORTING (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'보고서 작성'**
  String get lblCoreProjectStatusReporting;

  /// 코드 라벨 coreProjectStatusLabel.IN_REVIEW (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'검토'**
  String get lblCoreProjectStatusInReview;

  /// 코드 라벨 coreProjectStatusLabel.DELIVERED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'납품'**
  String get lblCoreProjectStatusDelivered;

  /// 코드 라벨 coreProjectStatusLabel.CLOSED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'종료'**
  String get lblCoreProjectStatusClosed;

  /// 코드 라벨 coreProjectStatusLabel.CANCELLED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'취소'**
  String get lblCoreProjectStatusCancelled;

  /// 코드 라벨 coreRoleInProjectLabel.RESP (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'책임'**
  String get lblCoreRoleInProjectResp;

  /// 코드 라벨 coreRoleInProjectLabel.PART (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'참여'**
  String get lblCoreRoleInProjectPart;

  /// 코드 라벨 coreRoleInProjectLabel.QA (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'품질'**
  String get lblCoreRoleInProjectQa;

  /// 코드 라벨 coreRoleInProjectLabel.SUPPORT (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'지원'**
  String get lblCoreRoleInProjectSupport;

  /// 코드 라벨 corePeriodStatusLabel.OPEN (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'열림'**
  String get lblCorePeriodStatusOpen;

  /// 코드 라벨 corePeriodStatusLabel.CLOSING (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'마감 중'**
  String get lblCorePeriodStatusClosing;

  /// 코드 라벨 corePeriodStatusLabel.CLOSED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'마감'**
  String get lblCorePeriodStatusClosed;

  /// 코드 라벨 corePeriodStatusLabel.REOPENED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'재오픈'**
  String get lblCorePeriodStatusReopened;

  /// 코드 라벨 coreCloseBlockerLabel.HRQ_MONTH_NOT_CLOSED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'HRQ 월 마감 전(타임시트 인·일 확정 필요)'**
  String get lblCoreCloseBlockerHrqMonthNotClosed;

  /// 코드 라벨 coreCloseBlockerLabel.MANDAY_NOT_RECONCILED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'HRQ↔CST 인·일 대사 결과 없음'**
  String get lblCoreCloseBlockerMandayNotReconciled;

  /// 코드 라벨 coreCloseBlockerLabel.MANDAY_RECONCILIATION_MISMATCH (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'HRQ↔CST 인·일 대사 불일치(MISMATCH)'**
  String get lblCoreCloseBlockerMandayReconciliationMismatch;

  /// 코드 라벨 coreCorrectionRoleLabel.ORIGINAL (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'정정 전'**
  String get lblCoreCorrectionRoleOriginal;

  /// 코드 라벨 coreCorrectionRoleLabel.REVERSAL (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'역분개'**
  String get lblCoreCorrectionRoleReversal;

  /// 코드 라벨 coreCorrectionRoleLabel.REPLACEMENT (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'정정 후'**
  String get lblCoreCorrectionRoleReplacement;

  /// 코드 라벨 demPackageTypeLabel.DEM_PLAN (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'해체계획'**
  String get lblDemPackageTypeDemPlan;

  /// 코드 라벨 demPackageTypeLabel.DEM_SAFETY (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'해체 안전'**
  String get lblDemPackageTypeDemSafety;

  /// 코드 라벨 demPackageTypeLabel.DEM_TEMP (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'가설'**
  String get lblDemPackageTypeDemTemp;

  /// 코드 라벨 demPackageTypeLabel.DEM_SUPERVISION (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'해체 감리'**
  String get lblDemPackageTypeDemSupervision;

  /// 코드 라벨 demPackageTypeLabel.STR_DESIGN (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'구조 설계'**
  String get lblDemPackageTypeStrDesign;

  /// 코드 라벨 demPackageTypeLabel.STR_REVIEW (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'구조 검토'**
  String get lblDemPackageTypeStrReview;

  /// 코드 라벨 demPackageTypeLabel.STR_SUPERVISION (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'구조 감리'**
  String get lblDemPackageTypeStrSupervision;

  /// 코드 라벨 demPackageTypeLabel.VE (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'VE'**
  String get lblDemPackageTypeVe;

  /// 코드 라벨 demProjectStatusLabel.DRAFT (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'초안'**
  String get lblDemProjectStatusDraft;

  /// 코드 라벨 demProjectStatusLabel.PLANNING (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'계획'**
  String get lblDemProjectStatusPlanning;

  /// 코드 라벨 demProjectStatusLabel.REVIEWING (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'검토'**
  String get lblDemProjectStatusReviewing;

  /// 코드 라벨 demProjectStatusLabel.PERMIT_PENDING (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'허가 대기'**
  String get lblDemProjectStatusPermitPending;

  /// 코드 라벨 demProjectStatusLabel.IN_PROGRESS (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'공사 중'**
  String get lblDemProjectStatusInProgress;

  /// 코드 라벨 demProjectStatusLabel.SUSPENDED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'중지'**
  String get lblDemProjectStatusSuspended;

  /// 코드 라벨 demProjectStatusLabel.COMPLETING (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'완료 신고'**
  String get lblDemProjectStatusCompleting;

  /// 코드 라벨 demProjectStatusLabel.CLOSED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'종료'**
  String get lblDemProjectStatusClosed;

  /// 코드 라벨 demPhaseLabel.TEMPORARY (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'가설'**
  String get lblDemPhaseTemporary;

  /// 코드 라벨 demPhaseLabel.ASBESTOS_CHECK (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'석면 확인'**
  String get lblDemPhaseAsbestosCheck;

  /// 코드 라벨 demPhaseLabel.UPPER_DEMOLITION (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'상부 해체'**
  String get lblDemPhaseUpperDemolition;

  /// 코드 라벨 demPhaseLabel.LOWER_DEMOLITION (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'하부 해체'**
  String get lblDemPhaseLowerDemolition;

  /// 코드 라벨 demPhaseLabel.DEBRIS_OUT (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'잔재 반출'**
  String get lblDemPhaseDebrisOut;

  /// 코드 라벨 demRevisionStatusLabel.WIP (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'작성 중'**
  String get lblDemRevisionStatusWip;

  /// 코드 라벨 demRevisionStatusLabel.INTERNAL_REVIEW (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'내부 검토'**
  String get lblDemRevisionStatusInternalReview;

  /// 코드 라벨 demRevisionStatusLabel.APPROVED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'승인'**
  String get lblDemRevisionStatusApproved;

  /// 코드 라벨 demRevisionStatusLabel.ISSUED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'발행'**
  String get lblDemRevisionStatusIssued;

  /// 코드 라벨 demRevisionStatusLabel.SUPERSEDED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'대체됨'**
  String get lblDemRevisionStatusSuperseded;

  /// 코드 라벨 demPurposeLabel.FOR_REVIEW (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'검토용'**
  String get lblDemPurposeForReview;

  /// 코드 라벨 demPurposeLabel.FOR_APPROVAL (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'승인용'**
  String get lblDemPurposeForApproval;

  /// 코드 라벨 demPurposeLabel.FOR_CONSTRUCTION (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'시공용'**
  String get lblDemPurposeForConstruction;

  /// 코드 라벨 demCommentStatusLabel.OPEN (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'미결'**
  String get lblDemCommentStatusOpen;

  /// 코드 라벨 demCommentStatusLabel.RESPONDED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'회신'**
  String get lblDemCommentStatusResponded;

  /// 코드 라벨 demCommentStatusLabel.ACCEPTED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'수용'**
  String get lblDemCommentStatusAccepted;

  /// 코드 라벨 demCommentStatusLabel.REJECTED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'재검토 요청'**
  String get lblDemCommentStatusRejected;

  /// 코드 라벨 demCommentStatusLabel.CLOSED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'종결'**
  String get lblDemCommentStatusClosed;

  /// 코드 라벨 demAmendableFields.remarks (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'특기 사항'**
  String get lblDemAmendableFieldsRemarks;

  /// 코드 라벨 demAmendableFields.progressPct (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'공정률(%)'**
  String get lblDemAmendableFieldsProgressPct;

  /// 코드 라벨 demAmendableFields.workersCount (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'작업 인원'**
  String get lblDemAmendableFieldsWorkersCount;

  /// 코드 라벨 demAmendableFields.phaseCode (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'공정'**
  String get lblDemAmendableFieldsPhaseCode;

  /// 코드 라벨 demAmendableFields.weather (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'날씨'**
  String get lblDemAmendableFieldsWeather;

  /// 코드 라벨 demAmendableFields.equipment (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'장비'**
  String get lblDemAmendableFieldsEquipment;

  /// 코드 라벨 demAmendableFields.checklist (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'점검표'**
  String get lblDemAmendableFieldsChecklist;

  /// 코드 라벨 demAmendmentStatus.APPLIED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'적용됨'**
  String get lblDemAmendmentStatusApplied;

  /// 코드 라벨 demAmendmentStatus.PENDING (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'승인 대기'**
  String get lblDemAmendmentStatusPending;

  /// 코드 라벨 demAmendmentStatus.REJECTED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'반려'**
  String get lblDemAmendmentStatusRejected;

  /// 코드 라벨 demAmendmentStatus.APPROVED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'승인 · 적용'**
  String get lblDemAmendmentStatusApproved;

  /// 코드 라벨 eqpEquipmentStatusLabel.REGISTERED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'등록(교정 전)'**
  String get lblEqpEquipmentStatusRegistered;

  /// 코드 라벨 eqpEquipmentStatusLabel.AVAILABLE (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'사용 가능'**
  String get lblEqpEquipmentStatusAvailable;

  /// 코드 라벨 eqpEquipmentStatusLabel.RESERVED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'예약됨'**
  String get lblEqpEquipmentStatusReserved;

  /// 코드 라벨 eqpEquipmentStatusLabel.CHECKED_OUT (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'반출 중'**
  String get lblEqpEquipmentStatusCheckedOut;

  /// 코드 라벨 eqpEquipmentStatusLabel.CAL_DUE (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'교정 필요'**
  String get lblEqpEquipmentStatusCalDue;

  /// 코드 라벨 eqpEquipmentStatusLabel.IN_CALIBRATION (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'교정 중'**
  String get lblEqpEquipmentStatusInCalibration;

  /// 코드 라벨 eqpEquipmentStatusLabel.BROKEN (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'고장'**
  String get lblEqpEquipmentStatusBroken;

  /// 코드 라벨 eqpEquipmentStatusLabel.IN_REPAIR (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'수리 중'**
  String get lblEqpEquipmentStatusInRepair;

  /// 코드 라벨 eqpEquipmentStatusLabel.LOST (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'분실'**
  String get lblEqpEquipmentStatusLost;

  /// 코드 라벨 eqpEquipmentStatusLabel.DISPOSED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'폐기'**
  String get lblEqpEquipmentStatusDisposed;

  /// 코드 라벨 eqpCalStatus.VALID (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'교정 유효'**
  String get lblEqpCalStatusValid;

  /// 코드 라벨 eqpCalStatus.DUE_SOON (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'교정 임박'**
  String get lblEqpCalStatusDueSoon;

  /// 코드 라벨 eqpCalStatus.EXPIRED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'교정 만료'**
  String get lblEqpCalStatusExpired;

  /// 코드 라벨 eqpCalStatus.FAILED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'교정 불합격'**
  String get lblEqpCalStatusFailed;

  /// 코드 라벨 eqpCalStatus.NONE (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'교정 이력 없음'**
  String get lblEqpCalStatusNone;

  /// 코드 라벨 eqpCalStatus.NOT_REQUIRED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'교정 불필요'**
  String get lblEqpCalStatusNotRequired;

  /// 코드 라벨 eqpReservationStatusLabel.REQUESTED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'승인 대기'**
  String get lblEqpReservationStatusRequested;

  /// 코드 라벨 eqpReservationStatusLabel.CONFIRMED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'확정'**
  String get lblEqpReservationStatusConfirmed;

  /// 코드 라벨 eqpReservationStatusLabel.REJECTED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'반려'**
  String get lblEqpReservationStatusRejected;

  /// 코드 라벨 eqpReservationStatusLabel.IN_USE (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'사용 중'**
  String get lblEqpReservationStatusInUse;

  /// 코드 라벨 eqpReservationStatusLabel.CANCELLED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'취소'**
  String get lblEqpReservationStatusCancelled;

  /// 코드 라벨 eqpReservationStatusLabel.EXPIRED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'만료'**
  String get lblEqpReservationStatusExpired;

  /// 코드 라벨 eqpReservationStatusLabel.RETURNED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'반납'**
  String get lblEqpReservationStatusReturned;

  /// 코드 라벨 eqpReservationStatusLabel.OVERDUE (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'반납 지연'**
  String get lblEqpReservationStatusOverdue;

  /// 코드 라벨 facBuildingStatusLabel.DRAFT (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'초안(수기)'**
  String get lblFacBuildingStatusDraft;

  /// 코드 라벨 facBuildingStatusLabel.VERIFIED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'대장 확인'**
  String get lblFacBuildingStatusVerified;

  /// 코드 라벨 facBuildingStatusLabel.CLASSIFIED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'분류 확정'**
  String get lblFacBuildingStatusClassified;

  /// 코드 라벨 facBuildingStatusLabel.ACTIVE (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'운영'**
  String get lblFacBuildingStatusActive;

  /// 코드 라벨 facBuildingStatusLabel.RECLASSIFY_REQUIRED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'재분류 필요'**
  String get lblFacBuildingStatusReclassifyRequired;

  /// 코드 라벨 facBuildingStatusLabel.MERGED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'병합됨'**
  String get lblFacBuildingStatusMerged;

  /// 코드 라벨 facBuildingStatusLabel.DEMOLISHED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'해체'**
  String get lblFacBuildingStatusDemolished;

  /// 코드 라벨 facBuildingStatusLabel.INACTIVE (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'비활성'**
  String get lblFacBuildingStatusInactive;

  /// 코드 라벨 facDataSourceLabel.REGISTER (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'건축물대장'**
  String get lblFacDataSourceRegister;

  /// 코드 라벨 facDataSourceLabel.MANUAL (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'수기 입력'**
  String get lblFacDataSourceManual;

  /// 코드 라벨 facDataSourceLabel.MIGRATION (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'이관'**
  String get lblFacDataSourceMigration;

  /// 코드 라벨 facLookupFailureLabel.ADDRESS_NOT_FOUND (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'주소를 찾지 못했습니다'**
  String get lblFacLookupFailureAddressNotFound;

  /// 코드 라벨 facLookupFailureLabel.NOT_CONFIGURED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'공공 API 미설정'**
  String get lblFacLookupFailureNotConfigured;

  /// 코드 라벨 facLookupFailureLabel.API_ERROR (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'공공 API 오류'**
  String get lblFacLookupFailureApiError;

  /// 코드 라벨 facLookupFailureLabel.TIMEOUT (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'공공 API 시간 초과'**
  String get lblFacLookupFailureTimeout;

  /// 코드 라벨 facLookupFailureLabel.HTTP_5XX (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'공공 API 장애'**
  String get lblFacLookupFailureHttp5xx;

  /// 코드 라벨 facLookupFailureLabel.QUOTA_EXCEEDED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'공공 API 호출 한도 초과'**
  String get lblFacLookupFailureQuotaExceeded;

  /// 코드 라벨 facInspectionTypeLabel.REGULAR (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'정기안전점검'**
  String get lblFacInspectionTypeRegular;

  /// 코드 라벨 facInspectionTypeLabel.DETAILED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'정밀안전점검'**
  String get lblFacInspectionTypeDetailed;

  /// 코드 라벨 facInspectionTypeLabel.PRECISION_DIAG (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'정밀안전진단'**
  String get lblFacInspectionTypePrecisionDiag;

  /// 코드 라벨 facInspectionTypeLabel.EMERGENCY (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'긴급안전점검'**
  String get lblFacInspectionTypeEmergency;

  /// 코드 라벨 facInspectionTypeLabel.BMA_CHECK (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'건축물관리 점검'**
  String get lblFacInspectionTypeBmaCheck;

  /// 코드 라벨 facDueStatusLabel.SCHEDULED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'예정'**
  String get lblFacDueStatusScheduled;

  /// 코드 라벨 facDueStatusLabel.APPROACHING_180 (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'180일 전'**
  String get lblFacDueStatusApproaching180;

  /// 코드 라벨 facDueStatusLabel.APPROACHING_90 (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'90일 전'**
  String get lblFacDueStatusApproaching90;

  /// 코드 라벨 facDueStatusLabel.APPROACHING_30 (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'30일 전'**
  String get lblFacDueStatusApproaching30;

  /// 코드 라벨 facDueStatusLabel.OVERDUE (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'기한 경과'**
  String get lblFacDueStatusOverdue;

  /// 코드 라벨 facDueStatusLabel.CONTRACTED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'계약됨'**
  String get lblFacDueStatusContracted;

  /// 코드 라벨 fcdGradeLabel.HIGH (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'고위험'**
  String get lblFcdGradeHigh;

  /// 코드 라벨 fcdGradeLabel.EXPLAIN (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'소명 필요'**
  String get lblFcdGradeExplain;

  /// 코드 라벨 fcdGradeLabel.WATCH (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'관찰'**
  String get lblFcdGradeWatch;

  /// 코드 라벨 fcdGradeLabel.NORMAL (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'정상'**
  String get lblFcdGradeNormal;

  /// 코드 라벨 fcdCaseStatusLabel.OPEN (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'열림'**
  String get lblFcdCaseStatusOpen;

  /// 코드 라벨 fcdCaseStatusLabel.EXPLANATION_REQUESTED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'소명 요청'**
  String get lblFcdCaseStatusExplanationRequested;

  /// 코드 라벨 fcdCaseStatusLabel.OVERDUE (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'기한 경과'**
  String get lblFcdCaseStatusOverdue;

  /// 코드 라벨 fcdCaseStatusLabel.SUBMITTED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'소명 제출'**
  String get lblFcdCaseStatusSubmitted;

  /// 코드 라벨 fcdCaseStatusLabel.SUPPLEMENT_REQUESTED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'보완 요청'**
  String get lblFcdCaseStatusSupplementRequested;

  /// 코드 라벨 fcdCaseStatusLabel.ESCALATED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'상향'**
  String get lblFcdCaseStatusEscalated;

  /// 코드 라벨 fcdCaseStatusLabel.RESOLVED_LEGIT (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'판정: 정당'**
  String get lblFcdCaseStatusResolvedLegit;

  /// 코드 라벨 fcdCaseStatusLabel.RESOLVED_MISUSE (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'판정: 부정'**
  String get lblFcdCaseStatusResolvedMisuse;

  /// 코드 라벨 fcdCaseStatusLabel.RECOVERY (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'환수'**
  String get lblFcdCaseStatusRecovery;

  /// 코드 라벨 fcdCaseStatusLabel.CLOSED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'종결'**
  String get lblFcdCaseStatusClosed;

  /// 코드 라벨 fcdLabelLabel.LEGIT (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'정당 사용'**
  String get lblFcdLabelLegit;

  /// 코드 라벨 fcdLabelLabel.FALSE_POSITIVE (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'오탐'**
  String get lblFcdLabelFalsePositive;

  /// 코드 라벨 fcdLabelLabel.MINOR_VIOLATION (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'경미 위반'**
  String get lblFcdLabelMinorViolation;

  /// 코드 라벨 fcdLabelLabel.MISUSE (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'부정 사용'**
  String get lblFcdLabelMisuse;

  /// 코드 라벨 fcdBatchStatusLabel.UPLOADED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'업로드'**
  String get lblFcdBatchStatusUploaded;

  /// 코드 라벨 fcdBatchStatusLabel.PARSED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'파싱'**
  String get lblFcdBatchStatusParsed;

  /// 코드 라벨 fcdBatchStatusLabel.NEEDS_MAPPING (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'매핑 필요'**
  String get lblFcdBatchStatusNeedsMapping;

  /// 코드 라벨 fcdBatchStatusLabel.VALIDATED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'검증 완료(확정 전)'**
  String get lblFcdBatchStatusValidated;

  /// 코드 라벨 fcdBatchStatusLabel.COMMITTED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'확정'**
  String get lblFcdBatchStatusCommitted;

  /// 코드 라벨 fcdBatchStatusLabel.DISCARDED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'폐기'**
  String get lblFcdBatchStatusDiscarded;

  /// 코드 라벨 fcdBatchStatusLabel.ROLLED_BACK (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'롤백'**
  String get lblFcdBatchStatusRolledBack;

  /// 코드 라벨 fcdBatchStatusLabel.PARTIALLY_ROLLED_BACK (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'부분 롤백'**
  String get lblFcdBatchStatusPartiallyRolledBack;

  /// 코드 라벨 fcdBatchStatusLabel.FAILED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'실패'**
  String get lblFcdBatchStatusFailed;

  /// 코드 라벨 fcdCardTypeLabel.PERSONAL_ASSIGNED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'개인 지정'**
  String get lblFcdCardTypePersonalAssigned;

  /// 코드 라벨 fcdCardTypeLabel.SHARED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'공용(대여)'**
  String get lblFcdCardTypeShared;

  /// 코드 라벨 fldSurveyTypeLabel.REGULAR (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'정기점검'**
  String get lblFldSurveyTypeRegular;

  /// 코드 라벨 fldSurveyTypeLabel.PRECISE_INSPECTION (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'정밀점검'**
  String get lblFldSurveyTypePreciseInspection;

  /// 코드 라벨 fldSurveyTypeLabel.PRECISE_DIAGNOSIS (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'정밀진단'**
  String get lblFldSurveyTypePreciseDiagnosis;

  /// 코드 라벨 fldSurveyTypeLabel.ADJACENT_PRE (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'인접 사전조사'**
  String get lblFldSurveyTypeAdjacentPre;

  /// 코드 라벨 fldSurveyTypeLabel.ADJACENT_POST (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'인접 사후조사'**
  String get lblFldSurveyTypeAdjacentPost;

  /// 코드 라벨 fldSurveyTypeLabel.DEMOLITION (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'해체'**
  String get lblFldSurveyTypeDemolition;

  /// 코드 라벨 fldZoneStatusLabel.NOT_STARTED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'시작 전'**
  String get lblFldZoneStatusNotStarted;

  /// 코드 라벨 fldZoneStatusLabel.IN_PROGRESS (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'조사 중'**
  String get lblFldZoneStatusInProgress;

  /// 코드 라벨 fldZoneStatusLabel.LOCKED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'잠금'**
  String get lblFldZoneStatusLocked;

  /// 코드 라벨 fldLockIssueLabel.REQUIRED_MISSING (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'필수 측정 누락'**
  String get lblFldLockIssueRequiredMissing;

  /// 코드 라벨 fldLockIssueLabel.OPEN_CONFLICT (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'미해결 충돌'**
  String get lblFldLockIssueOpenConflict;

  /// 코드 라벨 fldLockIssueLabel.AI_SUGGESTION_PENDING (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'AI 제안 미결정'**
  String get lblFldLockIssueAiSuggestionPending;

  /// 코드 라벨 fldLockIssueLabel.PHOTO_REJECTED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'사진 검증 실패'**
  String get lblFldLockIssuePhotoRejected;

  /// 코드 라벨 fldResolutionLabel.KEEP_SERVER (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'서버 값 유지'**
  String get lblFldResolutionKeepServer;

  /// 코드 라벨 fldResolutionLabel.KEEP_CLIENT (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'기기 값 채택'**
  String get lblFldResolutionKeepClient;

  /// 코드 라벨 fldResolutionLabel.MERGE (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'직접 값 입력(병합)'**
  String get lblFldResolutionMerge;

  /// 코드 라벨 fldUploadState.PENDING (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'업로드 대기'**
  String get lblFldUploadStatePending;

  /// 코드 라벨 fldUploadState.UPLOADING (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'업로드 중'**
  String get lblFldUploadStateUploading;

  /// 코드 라벨 fldUploadState.VERIFIED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'해시 검증 완료'**
  String get lblFldUploadStateVerified;

  /// 코드 라벨 fldUploadState.REJECTED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'검증 실패(재업로드)'**
  String get lblFldUploadStateRejected;

  /// 코드 라벨 hrqWorkTypeLabel.FIELD (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'현장'**
  String get lblHrqWorkTypeField;

  /// 코드 라벨 hrqWorkTypeLabel.OFFICE (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'내근'**
  String get lblHrqWorkTypeOffice;

  /// 코드 라벨 hrqWorkTypeLabel.REPORT (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'보고서'**
  String get lblHrqWorkTypeReport;

  /// 코드 라벨 hrqWorkTypeLabel.TRAVEL (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'출장 이동'**
  String get lblHrqWorkTypeTravel;

  /// 코드 라벨 hrqWorkTypeLabel.REVIEW (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'검토'**
  String get lblHrqWorkTypeReview;

  /// 코드 라벨 hrqWorkTypeLabel.LABELING (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'라벨링'**
  String get lblHrqWorkTypeLabeling;

  /// 코드 라벨 hrqTsStatusLabel.DRAFT (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'임시저장'**
  String get lblHrqTsStatusDraft;

  /// 코드 라벨 hrqTsStatusLabel.SUBMITTED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'제출'**
  String get lblHrqTsStatusSubmitted;

  /// 코드 라벨 hrqTsStatusLabel.APPROVED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'승인'**
  String get lblHrqTsStatusApproved;

  /// 코드 라벨 hrqTsStatusLabel.LOCKED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'마감'**
  String get lblHrqTsStatusLocked;

  /// 코드 라벨 hrqTsStatusLabel.SUPERSEDED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'정정됨'**
  String get lblHrqTsStatusSuperseded;

  /// 코드 라벨 hrqCredStatusLabel.PENDING (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'승인 대기'**
  String get lblHrqCredStatusPending;

  /// 코드 라벨 hrqCredStatusLabel.VALID (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'유효'**
  String get lblHrqCredStatusValid;

  /// 코드 라벨 hrqCredStatusLabel.EXPIRING (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'만료 임박'**
  String get lblHrqCredStatusExpiring;

  /// 코드 라벨 hrqCredStatusLabel.EXPIRED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'만료'**
  String get lblHrqCredStatusExpired;

  /// 코드 라벨 hrqCredStatusLabel.REJECTED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'반려'**
  String get lblHrqCredStatusRejected;

  /// 코드 라벨 hrqCredStatusLabel.SUPERSEDED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'대체됨'**
  String get lblHrqCredStatusSuperseded;

  /// 코드 라벨 hrqCredStatusLabel.REVOKED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'취소'**
  String get lblHrqCredStatusRevoked;

  /// 코드 라벨 hrqGradeLabel.JUNIOR (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'초급'**
  String get lblHrqGradeJunior;

  /// 코드 라벨 hrqGradeLabel.INTER (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'중급'**
  String get lblHrqGradeInter;

  /// 코드 라벨 hrqGradeLabel.SENIOR (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'고급'**
  String get lblHrqGradeSenior;

  /// 코드 라벨 hrqGradeLabel.MASTER (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'특급'**
  String get lblHrqGradeMaster;

  /// 코드 라벨 ptlKindLabel.QUOTE (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'견적 요청'**
  String get lblPtlKindQuote;

  /// 코드 라벨 ptlKindLabel.EMERGENCY (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'긴급 점검'**
  String get lblPtlKindEmergency;

  /// 코드 라벨 ptlKindLabel.REINSPECTION (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'재점검'**
  String get lblPtlKindReinspection;

  /// 코드 라벨 ptlKindLabel.VERIFY_REPAIR (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'보수 확인'**
  String get lblPtlKindVerifyRepair;

  /// 코드 라벨 ptlReasonLabel.EARTHQUAKE (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'지진'**
  String get lblPtlReasonEarthquake;

  /// 코드 라벨 ptlReasonLabel.FIRE (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'화재'**
  String get lblPtlReasonFire;

  /// 코드 라벨 ptlReasonLabel.CRACK_GROWTH (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'균열 진행'**
  String get lblPtlReasonCrackGrowth;

  /// 코드 라벨 ptlReasonLabel.LEAK (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'누수'**
  String get lblPtlReasonLeak;

  /// 코드 라벨 ptlReasonLabel.OTHER (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'기타'**
  String get lblPtlReasonOther;

  /// 코드 라벨 rptReportTypeLabel.RT_REG (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'정기안전점검'**
  String get lblRptReportTypeRtReg;

  /// 코드 라벨 rptReportTypeLabel.RT_PRC (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'정밀안전점검'**
  String get lblRptReportTypeRtPrc;

  /// 코드 라벨 rptReportTypeLabel.RT_PSD (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'정밀안전진단'**
  String get lblRptReportTypeRtPsd;

  /// 코드 라벨 rptReportTypeLabel.RT_EMG (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'긴급안전점검'**
  String get lblRptReportTypeRtEmg;

  /// 코드 라벨 rptReportTypeLabel.RT_BLD (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'건축물 점검'**
  String get lblRptReportTypeRtBld;

  /// 코드 라벨 rptReportTypeLabel.RT_SEI (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'내진성능평가'**
  String get lblRptReportTypeRtSei;

  /// 코드 라벨 rptReportTypeLabel.RT_ADJ_PRE (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'인접 사전조사'**
  String get lblRptReportTypeRtAdjPre;

  /// 코드 라벨 rptReportTypeLabel.RT_ADJ_POST (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'인접 사후조사'**
  String get lblRptReportTypeRtAdjPost;

  /// 코드 라벨 rptReportTypeLabel.RT_DEM (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'해체 감리'**
  String get lblRptReportTypeRtDem;

  /// 코드 라벨 rptIndicatorLabel.crack_width_mm (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'균열 최대폭'**
  String get lblRptIndicatorCrackWidthMm;

  /// 코드 라벨 rptIndicatorLabel.spall_m2_per_member (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'박리 · 박락 면적(부재당)'**
  String get lblRptIndicatorSpallM2PerMember;

  /// 코드 라벨 rptIndicatorLabel.rebar_exposure_ratio (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'철근 노출 비율'**
  String get lblRptIndicatorRebarExposureRatio;

  /// 코드 라벨 salStageLabel.LEAD (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'리드'**
  String get lblSalStageLead;

  /// 코드 라벨 salStageLabel.QUALIFYING (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'검토'**
  String get lblSalStageQualifying;

  /// 코드 라벨 salStageLabel.PROPOSING (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'제안'**
  String get lblSalStageProposing;

  /// 코드 라벨 salStageLabel.NEGOTIATING (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'협상'**
  String get lblSalStageNegotiating;

  /// 코드 라벨 salStageLabel.BIDDING (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'입찰 준비'**
  String get lblSalStageBidding;

  /// 코드 라벨 salStageLabel.BID_APPROVED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'입찰 승인'**
  String get lblSalStageBidApproved;

  /// 코드 라벨 salStageLabel.SUBMITTED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'제출'**
  String get lblSalStageSubmitted;

  /// 코드 라벨 salStageLabel.WON (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'수주'**
  String get lblSalStageWon;

  /// 코드 라벨 salStageLabel.LOST (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'실주'**
  String get lblSalStageLost;

  /// 코드 라벨 salStageLabel.DROPPED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'중단'**
  String get lblSalStageDropped;

  /// 코드 라벨 salStageLabel.CONTRACTED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'계약'**
  String get lblSalStageContracted;

  /// 코드 라벨 salEstimateStatusLabel.DRAFT (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'작성 중'**
  String get lblSalEstimateStatusDraft;

  /// 코드 라벨 salEstimateStatusLabel.PENDING_APPROVAL (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'할인 승인 대기'**
  String get lblSalEstimateStatusPendingApproval;

  /// 코드 라벨 salEstimateStatusLabel.ISSUED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'발행'**
  String get lblSalEstimateStatusIssued;

  /// 코드 라벨 salEstimateStatusLabel.SENT (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'송부'**
  String get lblSalEstimateStatusSent;

  /// 코드 라벨 salEstimateStatusLabel.ACCEPTED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'수락'**
  String get lblSalEstimateStatusAccepted;

  /// 코드 라벨 salEstimateStatusLabel.REJECTED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'거절'**
  String get lblSalEstimateStatusRejected;

  /// 코드 라벨 salEstimateStatusLabel.SUPERSEDED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'대체됨'**
  String get lblSalEstimateStatusSuperseded;

  /// 코드 라벨 salEstimateStatusLabel.EXPIRED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'만료'**
  String get lblSalEstimateStatusExpired;

  /// 코드 라벨 salLostReasonLabel.PRICE (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'가격'**
  String get lblSalLostReasonPrice;

  /// 코드 라벨 salLostReasonLabel.PERFORMANCE (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'실적'**
  String get lblSalLostReasonPerformance;

  /// 코드 라벨 salLostReasonLabel.STAFF (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'인력'**
  String get lblSalLostReasonStaff;

  /// 코드 라벨 salLostReasonLabel.SCHEDULE (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'일정'**
  String get lblSalLostReasonSchedule;

  /// 코드 라벨 salLostReasonLabel.COMPETITOR (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'경쟁사'**
  String get lblSalLostReasonCompetitor;

  /// 코드 라벨 salLostReasonLabel.OTHER (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'기타'**
  String get lblSalLostReasonOther;

  /// 코드 라벨 salNoticeStatusLabel.NEW (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'신규'**
  String get lblSalNoticeStatusNew;

  /// 코드 라벨 salNoticeStatusLabel.WATCHING (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'관심'**
  String get lblSalNoticeStatusWatching;

  /// 코드 라벨 salNoticeStatusLabel.IGNORED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'제외'**
  String get lblSalNoticeStatusIgnored;

  /// 코드 라벨 salNoticeStatusLabel.CONVERTED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'기회 전환'**
  String get lblSalNoticeStatusConverted;

  /// 코드 라벨 salNoticeStatusLabel.SUPERSEDED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'정정됨(이전 차수)'**
  String get lblSalNoticeStatusSuperseded;

  /// 코드 라벨 salNoticeStatusLabel.CANCELLED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'취소'**
  String get lblSalNoticeStatusCancelled;

  /// 코드 라벨 salCapabilityLabel.SIMILAR_PERFORMANCE (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'유사 용역 실적(5년)'**
  String get lblSalCapabilitySimilarPerformance;

  /// 코드 라벨 salCapabilityLabel.ENGINEERS (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'기술자 보유'**
  String get lblSalCapabilityEngineers;

  /// 코드 라벨 salCapabilityLabel.CREDIT (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'신용 등급'**
  String get lblSalCapabilityCredit;

  /// 코드 라벨 salCapabilityLabel.BONUS_DISABLED_STD (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'가점 — 장애인 표준사업장'**
  String get lblSalCapabilityBonusDisabledStd;

  /// 코드 라벨 authRoleLabels.EXEC (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'임원'**
  String get lblAuthRoleExec;

  /// 코드 라벨 authRoleLabels.SALES (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'영업'**
  String get lblAuthRoleSales;

  /// 코드 라벨 authRoleLabels.PM (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'책임기술자'**
  String get lblAuthRolePm;

  /// 코드 라벨 authRoleLabels.ENG (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'참여기술자'**
  String get lblAuthRoleEng;

  /// 코드 라벨 authRoleLabels.QA (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'품질검토자'**
  String get lblAuthRoleQa;

  /// 코드 라벨 authRoleLabels.ADMIN (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'경영지원'**
  String get lblAuthRoleAdmin;

  /// 코드 라벨 authRoleLabels.LABELER (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'라벨러'**
  String get lblAuthRoleLabeler;

  /// 코드 라벨 authRoleLabels.CUSTOMER (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'고객'**
  String get lblAuthRoleCustomer;

  /// 코드 라벨 authRoleLabels.SYSADMIN (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'시스템 관리자'**
  String get lblAuthRoleSysadmin;

  /// 코드 라벨 authRoleLabels.EMPLOYEE (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'직원'**
  String get lblAuthRoleEmployee;

  /// 코드 라벨 authRoleLabels.FIN (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'재무'**
  String get lblAuthRoleFin;

  /// 코드 라벨 authRoleLabels.AUDITOR (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'감사'**
  String get lblAuthRoleAuditor;

  /// 코드 라벨 rptRevSteps.DRAFT (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'초안'**
  String get lblRptRevStepsDraft;

  /// 코드 라벨 rptRevSteps.SNAPSHOT_FROZEN (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'스냅샷 동결'**
  String get lblRptRevStepsSnapshotFrozen;

  /// 코드 라벨 rptRevSteps.COMPOSING (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'작성'**
  String get lblRptRevStepsComposing;

  /// 코드 라벨 rptRevSteps.IN_REVIEW (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'QAR 검토'**
  String get lblRptRevStepsInReview;

  /// 코드 라벨 rptRevSteps.APPROVED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'승인'**
  String get lblRptRevStepsApproved;

  /// 코드 라벨 rptRevSteps.PUBLISHED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'발행'**
  String get lblRptRevStepsPublished;

  /// 코드 라벨 rptRevSteps.DELIVERED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'납품'**
  String get lblRptRevStepsDelivered;

  /// 코드 라벨 qarReviewSteps.SELF_CHECK (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'자체검토'**
  String get lblQarReviewStepsSelfCheck;

  /// 코드 라벨 qarReviewSteps.SUBMITTED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'제출'**
  String get lblQarReviewStepsSubmitted;

  /// 코드 라벨 qarReviewSteps.AI_REVIEWING (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'AI 검토'**
  String get lblQarReviewStepsAiReviewing;

  /// 코드 라벨 qarReviewSteps.QA_REVIEWING (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'QA 검토'**
  String get lblQarReviewStepsQaReviewing;

  /// 코드 라벨 qarReviewSteps.PENDING_APPROVAL (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'책임기술자 승인'**
  String get lblQarReviewStepsPendingApproval;

  /// 코드 라벨 qarReviewSteps.APPROVED (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'승인'**
  String get lblQarReviewStepsApproved;

  /// 코드 라벨 fldDefectTypes.CRK (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'균열 (width_mm · length_m)'**
  String get lblFldDefectTypesCrk;

  /// 코드 라벨 fldDefectTypes.SPL (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'박리 (area_m2)'**
  String get lblFldDefectTypesSpl;

  /// 코드 라벨 fldDefectTypes.SPA (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'박락 (area_m2)'**
  String get lblFldDefectTypesSpa;

  /// 코드 라벨 fldDefectTypes.RBX (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'철근 노출 (length_m)'**
  String get lblFldDefectTypesRbx;

  /// 코드 라벨 fldDefectTypes.COR (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'부식 (area_m2)'**
  String get lblFldDefectTypesCor;

  /// 코드 라벨 fldDefectTypes.EFF (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'백태 (area_m2)'**
  String get lblFldDefectTypesEff;

  /// 코드 라벨 fldDefectTypes.LEK (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'누수 (area_m2)'**
  String get lblFldDefectTypesLek;

  /// 코드 라벨 fldDefectTypes.HCB (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'재료분리 (area_m2)'**
  String get lblFldDefectTypesHcb;

  /// 코드 라벨 fldDefectTypes.DEF (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'처짐 (deflection_mm)'**
  String get lblFldDefectTypesDef;

  /// 코드 라벨 fldDefectTypes.TLT (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'기울기 (tilt_permil)'**
  String get lblFldDefectTypesTlt;

  /// 코드 라벨 fldDefectTypes.DMG (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'파손 (area_m2 또는 count)'**
  String get lblFldDefectTypesDmg;

  /// 코드 라벨 fldDefectTypes.FIN (lib/api/labels.dart)
  ///
  /// In ko, this message translates to:
  /// **'마감재 (area_m2)'**
  String get lblFldDefectTypesFin;

  /// /cst/receivables
  ///
  /// In ko, this message translates to:
  /// **'미수 현황 · 통장 대사'**
  String get navCstReceivables;

  /// /cst/dunning
  ///
  /// In ko, this message translates to:
  /// **'독촉 통지 (4-eyes)'**
  String get navCstDunning;

  /// aging 구간 A
  ///
  /// In ko, this message translates to:
  /// **'A 0~30일'**
  String get cstAgingA;

  /// aging 구간 B
  ///
  /// In ko, this message translates to:
  /// **'B 31~60일'**
  String get cstAgingB;

  /// aging 구간 C
  ///
  /// In ko, this message translates to:
  /// **'C 61~90일'**
  String get cstAgingC;

  /// aging 구간 D
  ///
  /// In ko, this message translates to:
  /// **'D 91~180일'**
  String get cstAgingD;

  /// aging 구간 E
  ///
  /// In ko, this message translates to:
  /// **'E 181일 이상'**
  String get cstAgingE;

  /// 억 원 표시(소수 1자리)
  ///
  /// In ko, this message translates to:
  /// **'{amount}억 원'**
  String cstEok(String amount);

  /// 기준일 칸
  ///
  /// In ko, this message translates to:
  /// **'기준일'**
  String get cstAsOf;

  /// 기준일 적용 버튼
  ///
  /// In ko, this message translates to:
  /// **'조회'**
  String get cstApply;

  /// 표 CSV 받기 버튼
  ///
  /// In ko, this message translates to:
  /// **'CSV 받기'**
  String get cstCsvExport;

  /// 409 — 다른 사람이 먼저 처리
  ///
  /// In ko, this message translates to:
  /// **'다른 사람이 먼저 처리했습니다 — 목록을 다시 읽었습니다. ({detail})'**
  String cstConflictReloaded(String detail);

  /// 미수 화면 제목
  ///
  /// In ko, this message translates to:
  /// **'미수 현황 · 통장 대사 (CST)'**
  String get cstRcvTitle;

  /// RoleGate 대상
  ///
  /// In ko, this message translates to:
  /// **'미수 현황'**
  String get cstRcvWhat;

  /// 미수 화면 안내
  ///
  /// In ko, this message translates to:
  /// **'기준일 {asOf} 기준입니다. 기준일 뒤에 들어온 입금은 세지 않습니다. 구간: A 0~30 · B 31~60 · C 61~90 · D 91~180 · E 181일 이상(D · E 는 독촉 대상).'**
  String cstRcvBanner(String asOf);

  /// aging 절 제목
  ///
  /// In ko, this message translates to:
  /// **'미수 aging (발행 뒤 지난 날수)'**
  String get cstRcvAgingTitle;

  /// KPI
  ///
  /// In ko, this message translates to:
  /// **'미수 합계'**
  String get cstRcvKpiTotal;

  /// KPI
  ///
  /// In ko, this message translates to:
  /// **'90일 초과(D·E) — 독촉 대상'**
  String get cstRcvKpiOverdue;

  /// KPI
  ///
  /// In ko, this message translates to:
  /// **'청구 건수'**
  String get cstRcvKpiCount;

  /// 열
  ///
  /// In ko, this message translates to:
  /// **'구간'**
  String get cstColBucket;

  /// 열
  ///
  /// In ko, this message translates to:
  /// **'건수'**
  String get cstColCount;

  /// 열
  ///
  /// In ko, this message translates to:
  /// **'미수 (원)'**
  String get cstColOpenKrw;

  /// 열
  ///
  /// In ko, this message translates to:
  /// **'막대'**
  String get cstColBar;

  /// 청구서 미수 목록 절
  ///
  /// In ko, this message translates to:
  /// **'청구서 미수 목록 ({count}건)'**
  String cstRcvOpenTitle(String count);

  /// 열
  ///
  /// In ko, this message translates to:
  /// **'발주처'**
  String get cstColClient;

  /// 열
  ///
  /// In ko, this message translates to:
  /// **'청구 번호'**
  String get cstColInvoiceNo;

  /// 열
  ///
  /// In ko, this message translates to:
  /// **'발행일'**
  String get cstColIssueDate;

  /// 열
  ///
  /// In ko, this message translates to:
  /// **'합계'**
  String get cstColTotal;

  /// 열
  ///
  /// In ko, this message translates to:
  /// **'받은 돈'**
  String get cstColAllocated;

  /// 열
  ///
  /// In ko, this message translates to:
  /// **'미수'**
  String get cstColOpen;

  /// 열
  ///
  /// In ko, this message translates to:
  /// **'경과일'**
  String get cstColAge;

  /// 짝 후보 절
  ///
  /// In ko, this message translates to:
  /// **'통장 입금 ↔ 청구 짝 후보 (점수 = 금액 50 + 이름 30 + 날짜 20)'**
  String get cstRcvCandTitle;

  /// 칸
  ///
  /// In ko, this message translates to:
  /// **'최소 점수'**
  String get cstRcvMinScore;

  /// 빈 목록
  ///
  /// In ko, this message translates to:
  /// **'후보가 없습니다 — 남은 입금이 없거나 점수가 기준보다 낮습니다.'**
  String get cstRcvCandEmpty;

  /// 열
  ///
  /// In ko, this message translates to:
  /// **'점수'**
  String get cstColScore;

  /// 열
  ///
  /// In ko, this message translates to:
  /// **'발주처 · 청구'**
  String get cstColClientInvoice;

  /// 열
  ///
  /// In ko, this message translates to:
  /// **'입금(거래내용)'**
  String get cstColPayer;

  /// 열
  ///
  /// In ko, this message translates to:
  /// **'입금일'**
  String get cstColValueDate;

  /// 열
  ///
  /// In ko, this message translates to:
  /// **'입금 잔액'**
  String get cstColRemaining;

  /// 점수 풀이
  ///
  /// In ko, this message translates to:
  /// **'금액 {amount} + 이름 {name} + 날짜 {date}'**
  String cstRcvScoreTip(String amount, String name, String date);

  /// 버튼
  ///
  /// In ko, this message translates to:
  /// **'제안'**
  String get cstRcvPropose;

  /// 알림
  ///
  /// In ko, this message translates to:
  /// **'제안 등록 — 점수 {score}. 다른 사람(경영지원 · 임원)이 확정합니다.'**
  String cstRcvProposed(String score);

  /// 확정 대기 절
  ///
  /// In ko, this message translates to:
  /// **'확정 대기 제안 ({count}건) — 제안한 사람은 목록에서 빠집니다'**
  String cstRcvPendingTitle(String count);

  /// 빈 목록
  ///
  /// In ko, this message translates to:
  /// **'확정할 제안이 없습니다.'**
  String get cstRcvPendingEmpty;

  /// 열
  ///
  /// In ko, this message translates to:
  /// **'배분 금액'**
  String get cstColAllocAmount;

  /// 버튼
  ///
  /// In ko, this message translates to:
  /// **'확정'**
  String get cstRcvConfirm;

  /// 버튼
  ///
  /// In ko, this message translates to:
  /// **'반려'**
  String get cstRcvReject;

  /// 칸
  ///
  /// In ko, this message translates to:
  /// **'반려 사유'**
  String get cstRcvRejectReason;

  /// 알림
  ///
  /// In ko, this message translates to:
  /// **'배분 확정 — 미수가 줄었습니다'**
  String get cstRcvConfirmed;

  /// 알림
  ///
  /// In ko, this message translates to:
  /// **'반려했습니다'**
  String get cstRcvRejected;

  /// 업로드 절
  ///
  /// In ko, this message translates to:
  /// **'통장 명세 올리기 (CSV · XLSX)'**
  String get cstUpTitle;

  /// 업로드 안내
  ///
  /// In ko, this message translates to:
  /// **'계좌 별칭만 적습니다(계좌번호 원문은 받지 않습니다). 같은 파일을 다시 올려도 줄은 한 번만 저장됩니다. 입금 줄은 미수와 짝을 맞추는 후보가 되고, 출금 줄은 아래 \"통장 출금 계정 확정\" 에 들어갑니다.'**
  String get cstUpNote;

  /// 칸
  ///
  /// In ko, this message translates to:
  /// **'계좌 별칭'**
  String get cstUpAccount;

  /// 칸 예시
  ///
  /// In ko, this message translates to:
  /// **'예: IBK-운영'**
  String get cstUpAccountHint;

  /// 버튼
  ///
  /// In ko, this message translates to:
  /// **'파일 고르기'**
  String get cstUpPick;

  /// 알림
  ///
  /// In ko, this message translates to:
  /// **'이 기기에서는 파일 고르기를 아직 지원하지 않습니다 — web 에서 올리세요.'**
  String get cstUpPickUnsupported;

  /// 알림
  ///
  /// In ko, this message translates to:
  /// **'계좌 별칭을 먼저 적으세요'**
  String get cstUpAccountRequired;

  /// 알림
  ///
  /// In ko, this message translates to:
  /// **'50 MB 를 넘는 파일은 올릴 수 없습니다'**
  String get cstUpTooBig;

  /// 미리보기 절
  ///
  /// In ko, this message translates to:
  /// **'미리보기 — {name} · {size} · 계좌 {account}'**
  String cstUpPreviewTitle(String name, String size, String account);

  /// 미리보기 설명
  ///
  /// In ko, this message translates to:
  /// **'CSV 처음 {rows}줄입니다. 아직 서버에 보내지 않았습니다. 확정을 눌러야 저장됩니다.'**
  String cstUpPreviewCsv(String rows);

  /// 미리보기 설명
  ///
  /// In ko, this message translates to:
  /// **'XLSX 는 서버가 읽습니다 — 미리보기는 파일 이름과 크기만 보입니다. 확정을 눌러야 저장됩니다.'**
  String get cstUpPreviewXlsx;

  /// 미리보기 설명
  ///
  /// In ko, this message translates to:
  /// **'UTF-8 로 읽지 못했습니다(EUC-KR 일 수 있음). 서버가 인코딩을 판별합니다.'**
  String get cstUpPreviewNotUtf8;

  /// 버튼
  ///
  /// In ko, this message translates to:
  /// **'확정 — 올리기'**
  String get cstUpConfirm;

  /// 버튼
  ///
  /// In ko, this message translates to:
  /// **'다시 고르기'**
  String get cstUpDiscard;

  /// 알림
  ///
  /// In ko, this message translates to:
  /// **'명세 {lines}줄 저장 · 입금 {registered}건 등록 (다시 올린 줄 {replayed}건)'**
  String cstUpDone(String lines, String registered, String replayed);

  /// KPI
  ///
  /// In ko, this message translates to:
  /// **'읽은 줄'**
  String get cstUpRows;

  /// KPI
  ///
  /// In ko, this message translates to:
  /// **'입금 줄 · 등록'**
  String get cstUpInflow;

  /// KPI
  ///
  /// In ko, this message translates to:
  /// **'출금 줄'**
  String get cstUpOutflow;

  /// KPI
  ///
  /// In ko, this message translates to:
  /// **'자동 확정(대체)'**
  String get cstUpAuto;

  /// KPI
  ///
  /// In ko, this message translates to:
  /// **'사람 확인 필요'**
  String get cstUpNeedsReview;

  /// 결과 설명
  ///
  /// In ko, this message translates to:
  /// **'형식 {kind} · 인코딩 {encoding} · 머리글 {header}행 · 다시 올린 줄 {replayed}건 · 건너뛴 줄 {skipped}건'**
  String cstUpMeta(
    String kind,
    String encoding,
    String header,
    String replayed,
    String skipped,
  );

  /// 경고
  ///
  /// In ko, this message translates to:
  /// **'잔액이 맞지 않는 줄 {count}개 (줄 번호 {rows}). 명세서가 역순이거나 중간 줄이 빠졌을 수 있습니다. 저장은 되었습니다.'**
  String cstUpMismatch(String count, String rows);

  /// 출금 확정 절
  ///
  /// In ko, this message translates to:
  /// **'통장 출금 계정 확정'**
  String get cstBlTitle;

  /// 안내
  ///
  /// In ko, this message translates to:
  /// **'규칙이 제안한 계정을 사람이 확정합니다. \'대체\'(자기 계좌 간 이동)는 이미 자동 확정되어 여기 없습니다. 확정한 줄을 바꾸려면 사유가 필요합니다.'**
  String get cstBlNote;

  /// 칸
  ///
  /// In ko, this message translates to:
  /// **'시작일'**
  String get cstBlFrom;

  /// 체크
  ///
  /// In ko, this message translates to:
  /// **'미확정만'**
  String get cstBlOnlyOpen;

  /// 배지
  ///
  /// In ko, this message translates to:
  /// **'{count}줄 · {amount}'**
  String cstBlSummary(String count, String amount);

  /// 빈 목록
  ///
  /// In ko, this message translates to:
  /// **'해당 기간에 보여줄 출금 줄이 없습니다.'**
  String get cstBlEmpty;

  /// 열
  ///
  /// In ko, this message translates to:
  /// **'거래일'**
  String get cstColTxDate;

  /// 열
  ///
  /// In ko, this message translates to:
  /// **'계좌'**
  String get cstColAccount;

  /// 열
  ///
  /// In ko, this message translates to:
  /// **'거래내용'**
  String get cstColMemo;

  /// 열
  ///
  /// In ko, this message translates to:
  /// **'출금(원)'**
  String get cstColOutflow;

  /// 열
  ///
  /// In ko, this message translates to:
  /// **'제안 계정'**
  String get cstColSuggested;

  /// 열
  ///
  /// In ko, this message translates to:
  /// **'확정 계정'**
  String get cstColConfirmedAcct;

  /// 칸 값
  ///
  /// In ko, this message translates to:
  /// **'제안 없음'**
  String get cstBlNoSuggestion;

  /// 칸 값
  ///
  /// In ko, this message translates to:
  /// **'미확정'**
  String get cstBlUnconfirmed;

  /// 칸
  ///
  /// In ko, this message translates to:
  /// **'계정'**
  String get cstBlPickAcct;

  /// 알림
  ///
  /// In ko, this message translates to:
  /// **'\'{acct}\' 로 확정'**
  String cstBlConfirmed(String acct);

  /// 버튼
  ///
  /// In ko, this message translates to:
  /// **'바꾸기'**
  String get cstBlChange;

  /// 대화상자
  ///
  /// In ko, this message translates to:
  /// **'이미 확정된 줄 바꾸기 — {memo}'**
  String cstBlForceTitle(String memo);

  /// 대화상자 설명
  ///
  /// In ko, this message translates to:
  /// **'이미 \'{acct}\' 로 확정된 줄입니다. 바꾸려면 사유를 적고 다시 확정합니다(감사 기록에 남습니다).'**
  String cstBlForceNote(String acct);

  /// 칸
  ///
  /// In ko, this message translates to:
  /// **'사유'**
  String get cstBlForceReason;

  /// 버튼
  ///
  /// In ko, this message translates to:
  /// **'사유와 함께 재확정'**
  String get cstBlForceSubmit;

  /// 독촉 화면 제목
  ///
  /// In ko, this message translates to:
  /// **'독촉 통지 (CST · 4-eyes)'**
  String get cstDunTitle;

  /// RoleGate 대상
  ///
  /// In ko, this message translates to:
  /// **'독촉 통지'**
  String get cstDunWhat;

  /// 안내
  ///
  /// In ko, this message translates to:
  /// **'단계: L0 31일 이상 알림 · L1 61일 이상 담당자 안내 · L2 91일 이상 공문(임원 결재). 초안은 재무가 만들고, 결재는 초안을 만든 사람과 다른 임원 · 경영지원이 합니다. 자동 발송은 없습니다. 보낸 뒤 \"보냄\" 으로 기록합니다.'**
  String get cstDunBanner;

  /// 단계
  ///
  /// In ko, this message translates to:
  /// **'L0 알림(31일+)'**
  String get cstDunL0;

  /// 단계
  ///
  /// In ko, this message translates to:
  /// **'L1 담당자 안내(61일+)'**
  String get cstDunL1;

  /// 단계
  ///
  /// In ko, this message translates to:
  /// **'L2 공문(91일+, 임원 결재)'**
  String get cstDunL2;

  /// 상태
  ///
  /// In ko, this message translates to:
  /// **'초안'**
  String get cstDunDraft;

  /// 상태
  ///
  /// In ko, this message translates to:
  /// **'결재됨'**
  String get cstDunApproved;

  /// 상태
  ///
  /// In ko, this message translates to:
  /// **'보냄'**
  String get cstDunSent;

  /// 상태
  ///
  /// In ko, this message translates to:
  /// **'취소(입금 완료)'**
  String get cstDunCancelled;

  /// KPI
  ///
  /// In ko, this message translates to:
  /// **'초안(결재 대기)'**
  String get cstDunKpiDraft;

  /// KPI
  ///
  /// In ko, this message translates to:
  /// **'결재됨(보낼 것)'**
  String get cstDunKpiApproved;

  /// KPI 값
  ///
  /// In ko, this message translates to:
  /// **'{count}건 · {amount}원'**
  String cstDunKpiValue(String count, String amount);

  /// 칸
  ///
  /// In ko, this message translates to:
  /// **'상태'**
  String get cstDunStatus;

  /// 칸
  ///
  /// In ko, this message translates to:
  /// **'단계'**
  String get cstDunLevel;

  /// 선택
  ///
  /// In ko, this message translates to:
  /// **'전체'**
  String get cstDunAll;

  /// 버튼
  ///
  /// In ko, this message translates to:
  /// **'초안 만들기(기준일 기준)'**
  String get cstDunRun;

  /// 알림
  ///
  /// In ko, this message translates to:
  /// **'기준일 {asOf}: 초안 {created}건 생성 · 취소 {cancelled}건 · 보류로 건너뜀 {skipped}건'**
  String cstDunRunDone(
    String asOf,
    String created,
    String cancelled,
    String skipped,
  );

  /// 절
  ///
  /// In ko, this message translates to:
  /// **'통지 목록'**
  String get cstDunListTitle;

  /// 빈 목록
  ///
  /// In ko, this message translates to:
  /// **'통지가 없습니다. 재무가 \"초안 만들기\" 를 누르면 기준일에 31일 넘은 미수마다 초안이 생깁니다.'**
  String get cstDunEmpty;

  /// 열
  ///
  /// In ko, this message translates to:
  /// **'경과(일)'**
  String get cstDunColAge;

  /// 열
  ///
  /// In ko, this message translates to:
  /// **'미수(원)'**
  String get cstDunColOpen;

  /// 버튼
  ///
  /// In ko, this message translates to:
  /// **'본문'**
  String get cstDunBody;

  /// 버튼
  ///
  /// In ko, this message translates to:
  /// **'결재'**
  String get cstDunApprove;

  /// 표시
  ///
  /// In ko, this message translates to:
  /// **'본인 초안'**
  String get cstDunOwnDraft;

  /// 버튼
  ///
  /// In ko, this message translates to:
  /// **'보냄 기록'**
  String get cstDunMarkSent;

  /// 버튼
  ///
  /// In ko, this message translates to:
  /// **'보류'**
  String get cstDunHold;

  /// 알림
  ///
  /// In ko, this message translates to:
  /// **'결재 완료 — 보낼 수 있습니다'**
  String get cstDunApprovedMsg;

  /// 알림
  ///
  /// In ko, this message translates to:
  /// **'보냄으로 기록'**
  String get cstDunSentMsg;

  /// 대화상자
  ///
  /// In ko, this message translates to:
  /// **'독촉 보류 — {client} · {invoice}'**
  String cstDunHoldTitle(String client, String invoice);

  /// 대화상자 설명
  ///
  /// In ko, this message translates to:
  /// **'분쟁 · 하자 협의 등 사유를 적습니다. 보류 중에는 이 청구에 새 초안을 만들지 않습니다. 해제도 기록됩니다.'**
  String get cstDunHoldNote;

  /// 칸
  ///
  /// In ko, this message translates to:
  /// **'보류 사유'**
  String get cstDunHoldReason;

  /// 버튼
  ///
  /// In ko, this message translates to:
  /// **'보류 확정'**
  String get cstDunHoldSubmit;

  /// 알림
  ///
  /// In ko, this message translates to:
  /// **'독촉 보류 — 새 초안을 만들지 않습니다'**
  String get cstDunHeldMsg;

  /// 본문 대화상자
  ///
  /// In ko, this message translates to:
  /// **'만든 때 {created} · 결재 {approved} · 보낸 때 {sent}'**
  String cstDunBodyMeta(String created, String approved, String sent);

  /// 있음
  ///
  /// In ko, this message translates to:
  /// **'있음'**
  String get cstDunYes;

  /// 없음
  ///
  /// In ko, this message translates to:
  /// **'없음'**
  String get cstDunNo;

  /// 보고서 리비전 QAR 패널 → /qar/rounds/:roundId/ai-review
  ///
  /// In ko, this message translates to:
  /// **'AI 검토 결과'**
  String get rptQarAiReviewButton;

  /// 결함 진행 추적: 승계 상태 PROGRESSED
  ///
  /// In ko, this message translates to:
  /// **'진전'**
  String get trendSuccProgressed;

  /// 승계 상태 UNCHANGED
  ///
  /// In ko, this message translates to:
  /// **'동일'**
  String get trendSuccUnchanged;

  /// 승계 상태 REPAIRED(연결)
  ///
  /// In ko, this message translates to:
  /// **'보수'**
  String get trendSuccRepaired;

  /// 승계 상태 DISAPPEARED
  ///
  /// In ko, this message translates to:
  /// **'미발견'**
  String get trendSuccDisappeared;

  /// 승계 상태 INACCESSIBLE
  ///
  /// In ko, this message translates to:
  /// **'접근 불가'**
  String get trendSuccInaccessible;

  /// 옛 값 RECURRED 표시
  ///
  /// In ko, this message translates to:
  /// **'보수 후 재발(이전 값 · 설계 5종 밖)'**
  String get trendSuccRecurred;

  /// carry 상태 REPAIRED
  ///
  /// In ko, this message translates to:
  /// **'보수되어 없음'**
  String get trendCarryRepaired;

  /// 진행성 판단 PROGRESSING
  ///
  /// In ko, this message translates to:
  /// **'진행 중'**
  String get trendAssessProgressing;

  /// 진행성 판단 STABLE
  ///
  /// In ko, this message translates to:
  /// **'변화 작음'**
  String get trendAssessStable;

  /// 진행성 판단 REPAIRED
  ///
  /// In ko, this message translates to:
  /// **'보수됨'**
  String get trendAssessRepaired;

  /// 진행성 판단 INSUFFICIENT
  ///
  /// In ko, this message translates to:
  /// **'관측 부족'**
  String get trendAssessInsufficient;

  /// 후보 등급 STRONG
  ///
  /// In ko, this message translates to:
  /// **'강'**
  String get trendLevelStrong;

  /// 후보 등급 CANDIDATE
  ///
  /// In ko, this message translates to:
  /// **'후보'**
  String get trendLevelCandidate;

  /// 후보 등급 WEAK
  ///
  /// In ko, this message translates to:
  /// **'약'**
  String get trendLevelWeak;

  /// 속도 단위
  ///
  /// In ko, this message translates to:
  /// **'mm/년'**
  String get trendUnitMmPerYear;

  /// 보고서 근거 초안: 관측 1회
  ///
  /// In ko, this message translates to:
  /// **'이전 회차와 연결된 관측이 없어 진행성을 판단할 근거가 부족합니다.'**
  String get trendEvidenceInsufficient;

  /// 보고서 근거 초안: 값 없음
  ///
  /// In ko, this message translates to:
  /// **'미측정'**
  String get trendNotMeasured;

  /// 보고서 근거 초안 한 줄
  ///
  /// In ko, this message translates to:
  /// **'{from} ~ {to} ({count}회 관측) 균열폭 {widthFrom} → {widthTo} ({widthRate}), 길이 {lengthFrom} → {lengthTo} ({lengthRate}) — 판단: {assessment}.'**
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
  );

  /// 결함 진행 추적 화면 제목
  ///
  /// In ko, this message translates to:
  /// **'결함 진행 추적'**
  String get trendTitle;

  /// 결함 진행 추적 안내 띠
  ///
  /// In ko, this message translates to:
  /// **'같은 균열을 점검 회차마다 이어(계보) 균열폭 · 길이 변화와 진행 속도(mm/년)를 봅니다. 연결은 기술자가 확인한 것만 저장됩니다(자동 매칭은 후보 제안). 승계 상태 5종 · 매칭 임계값은 설계(05 FSD) 원문 값, 점수 가중치 · 연 단위 진행 기준은 ⚠️ 확인 전 값입니다.'**
  String get trendIntro;

  /// 시설물 고르기
  ///
  /// In ko, this message translates to:
  /// **'시설물'**
  String get trendBuilding;

  /// 목록 절 제목
  ///
  /// In ko, this message translates to:
  /// **'이어진 균열 ({count})'**
  String trendLinkedCracks(int count);

  /// 목록 빈 값
  ///
  /// In ko, this message translates to:
  /// **'회차를 이어 둔 결함이 없습니다 — 결함 상세에서 이전 회차 후보를 확인해 연결하세요'**
  String get trendListEmpty;

  /// 표 칸
  ///
  /// In ko, this message translates to:
  /// **'최신 결함'**
  String get trendColLatest;

  /// 표 칸: 부재(member)
  ///
  /// In ko, this message translates to:
  /// **'부재'**
  String get trendColMember;

  /// 표 칸 · KPI
  ///
  /// In ko, this message translates to:
  /// **'관측 수'**
  String get trendColPoints;

  /// 표 칸: 처음 관측일
  ///
  /// In ko, this message translates to:
  /// **'처음'**
  String get trendColFirst;

  /// 표 칸: 마지막 관측일
  ///
  /// In ko, this message translates to:
  /// **'마지막'**
  String get trendColLast;

  /// 표 칸
  ///
  /// In ko, this message translates to:
  /// **'최신 폭(mm)'**
  String get trendColLatestWidth;

  /// 표 칸
  ///
  /// In ko, this message translates to:
  /// **'폭 속도'**
  String get trendColWidthRate;

  /// 표 칸
  ///
  /// In ko, this message translates to:
  /// **'길이 속도'**
  String get trendColLengthRate;

  /// 표 칸
  ///
  /// In ko, this message translates to:
  /// **'판단'**
  String get trendColAssessment;

  /// 연결 대화상자 제목
  ///
  /// In ko, this message translates to:
  /// **'이전 회차 결함과 연결'**
  String get trendLinkTitle;

  /// 입력 칸
  ///
  /// In ko, this message translates to:
  /// **'승계 상태'**
  String get trendSuccession;

  /// 연결 대화상자 버튼
  ///
  /// In ko, this message translates to:
  /// **'연결 확인'**
  String get trendLinkSubmit;

  /// 연결 대화상자 설명
  ///
  /// In ko, this message translates to:
  /// **'{code} ({observedOn} · {roundNo}회차 · 폭 {width}mm) → 이 결함. 점수 {score}({level}). 연결은 이벤트로 쌓이고 덮어쓰지 않습니다.'**
  String trendLinkNote(
    String code,
    String observedOn,
    String roundNo,
    String width,
    String score,
    String level,
  );

  /// 알림
  ///
  /// In ko, this message translates to:
  /// **'이미 같은 연결'**
  String get trendLinkReplayed;

  /// 알림
  ///
  /// In ko, this message translates to:
  /// **'연결 저장'**
  String get trendLinkSaved;

  /// 연결 끊기 대화상자
  ///
  /// In ko, this message translates to:
  /// **'이전 회차 연결 끊기 — {code}'**
  String trendUnlinkTitle(String code);

  /// 사유 입력 칸
  ///
  /// In ko, this message translates to:
  /// **'사유(5자 이상)'**
  String get trendReason5;

  /// 버튼
  ///
  /// In ko, this message translates to:
  /// **'연결 끊기'**
  String get trendUnlinkSubmit;

  /// 연결 끊기 설명
  ///
  /// In ko, this message translates to:
  /// **'끊어도 옛 연결 기록은 남습니다(해제 이벤트가 더해짐).'**
  String get trendUnlinkNote;

  /// 알림
  ///
  /// In ko, this message translates to:
  /// **'연결 끊음'**
  String get trendUnlinked;

  /// carry 지우기 대화상자
  ///
  /// In ko, this message translates to:
  /// **'확인 상태 지우기 — {status}'**
  String trendCarryClearTitle(String status);

  /// 버튼
  ///
  /// In ko, this message translates to:
  /// **'지우기'**
  String get trendClear;

  /// carry 지우기 설명
  ///
  /// In ko, this message translates to:
  /// **'지워도 옛 지정 기록은 남습니다(해제 이벤트가 더해짐).'**
  String get trendCarryClearNote;

  /// 알림
  ///
  /// In ko, this message translates to:
  /// **'확인 상태 지움'**
  String get trendCarryCleared;

  /// 상세 화면 제목
  ///
  /// In ko, this message translates to:
  /// **'결함 진행 — {code}'**
  String trendDetailTitle(String code);

  /// 상세 → 회차 매칭 화면 버튼
  ///
  /// In ko, this message translates to:
  /// **'회차 매칭'**
  String get trendOpenMatching;

  /// 상세 → 목록 버튼
  ///
  /// In ko, this message translates to:
  /// **'시설물 목록'**
  String get trendBackToList;

  /// KPI 관측 수
  ///
  /// In ko, this message translates to:
  /// **'{count}회'**
  String trendTimes(int count);

  /// KPI
  ///
  /// In ko, this message translates to:
  /// **'기간'**
  String get trendPeriod;

  /// KPI
  ///
  /// In ko, this message translates to:
  /// **'균열폭 진행'**
  String get trendWidthProgress;

  /// KPI
  ///
  /// In ko, this message translates to:
  /// **'길이 진행'**
  String get trendLengthProgress;

  /// KPI
  ///
  /// In ko, this message translates to:
  /// **'진행성 판단'**
  String get trendAssessment;

  /// 근거 초안 띠
  ///
  /// In ko, this message translates to:
  /// **'보고서 근거 초안: {text}'**
  String trendEvidenceDraft(String text);

  /// 절 제목
  ///
  /// In ko, this message translates to:
  /// **'회차별 진행 그래프'**
  String get trendChartTitle;

  /// 관측 1회 안내
  ///
  /// In ko, this message translates to:
  /// **'관측이 1회뿐입니다 — 아래 후보에서 이전 회차 결함을 연결하면 그래프가 그려집니다.'**
  String get trendChartOne;

  /// 그래프 세로 축
  ///
  /// In ko, this message translates to:
  /// **'균열폭 (mm)'**
  String get trendYWidth;

  /// 그래프 계열
  ///
  /// In ko, this message translates to:
  /// **'균열폭'**
  String get trendSeriesWidth;

  /// 그래프 세로 축
  ///
  /// In ko, this message translates to:
  /// **'길이 (m)'**
  String get trendYLength;

  /// 그래프 계열
  ///
  /// In ko, this message translates to:
  /// **'길이'**
  String get trendSeriesLength;

  /// 절 제목
  ///
  /// In ko, this message translates to:
  /// **'회차별 관측'**
  String get trendObsTitle;

  /// 표 칸
  ///
  /// In ko, this message translates to:
  /// **'관측일'**
  String get trendColObserved;

  /// 표 칸
  ///
  /// In ko, this message translates to:
  /// **'회차'**
  String get trendColRound;

  /// 표 칸
  ///
  /// In ko, this message translates to:
  /// **'결함'**
  String get trendColDefect;

  /// 표 칸
  ///
  /// In ko, this message translates to:
  /// **'폭(mm)'**
  String get trendColWidthMm;

  /// 표 칸
  ///
  /// In ko, this message translates to:
  /// **'길이(m)'**
  String get trendColLengthM;

  /// 표 칸
  ///
  /// In ko, this message translates to:
  /// **'승계'**
  String get trendColSuccession;

  /// 표 칸
  ///
  /// In ko, this message translates to:
  /// **'직전 대비 폭 속도'**
  String get trendColSincePrevRate;

  /// 버튼
  ///
  /// In ko, this message translates to:
  /// **'보기'**
  String get trendView;

  /// 표 버튼
  ///
  /// In ko, this message translates to:
  /// **'연결 끊기…'**
  String get trendUnlinkAction;

  /// 절 제목
  ///
  /// In ko, this message translates to:
  /// **'다음 회차 확인 상태 (다음 결함 없음)'**
  String get trendCarryTitle;

  /// 표 칸
  ///
  /// In ko, this message translates to:
  /// **'이전 결함'**
  String get trendColPrevDefect;

  /// 표 칸
  ///
  /// In ko, this message translates to:
  /// **'상태'**
  String get trendColStatus;

  /// 표 칸
  ///
  /// In ko, this message translates to:
  /// **'사유'**
  String get trendColReason;

  /// 표 칸
  ///
  /// In ko, this message translates to:
  /// **'지정 시각'**
  String get trendColSetAt;

  /// 표 버튼
  ///
  /// In ko, this message translates to:
  /// **'지우기…'**
  String get trendClearAction;

  /// 절 제목
  ///
  /// In ko, this message translates to:
  /// **'연결 이력 (이벤트 — 지우지 않음)'**
  String get trendEventsTitle;

  /// 표 칸
  ///
  /// In ko, this message translates to:
  /// **'종류'**
  String get trendColKind;

  /// 표 칸
  ///
  /// In ko, this message translates to:
  /// **'점수'**
  String get trendColScore;

  /// 표 칸
  ///
  /// In ko, this message translates to:
  /// **'시각'**
  String get trendColAt;

  /// 후보 절 제목
  ///
  /// In ko, this message translates to:
  /// **'이전 회차 연결 후보 — {code} ({date}) 기준'**
  String trendCandTitle(String code, String date);

  /// 후보 점수 설명(note 는 서버 문구)
  ///
  /// In ko, this message translates to:
  /// **'점수 = 위치(같은 부재 · 층) 0.5 + 도면 좌표 0.3 + 크기 0.2(⚠️ 설계 4항과 다름). 강 ≥ {strong}, 후보 ≥ {candidate} — {note}'**
  String trendCandFormula(String strong, String candidate, String note);

  /// 후보 빈 값
  ///
  /// In ko, this message translates to:
  /// **'이전 회차에 같은 유형 후보가 없습니다'**
  String get trendCandEmpty;

  /// 표 칸
  ///
  /// In ko, this message translates to:
  /// **'등급'**
  String get trendColLevel;

  /// 표 칸
  ///
  /// In ko, this message translates to:
  /// **'추천 승계'**
  String get trendColSuggested;

  /// 표 표시
  ///
  /// In ko, this message translates to:
  /// **'연결됨'**
  String get trendLinkedMark;

  /// 표 버튼
  ///
  /// In ko, this message translates to:
  /// **'연결 확인…'**
  String get trendLinkAction;

  /// 회차 매칭 화면 제목
  ///
  /// In ko, this message translates to:
  /// **'회차 매칭 — 이전 회차 결함 승계'**
  String get fldMatchTitle;

  /// 회차 매칭 안내 띠
  ///
  /// In ko, this message translates to:
  /// **'이번 회차 결함과 직전 회차 결함을 1:1 로 짝지은 제안(Hungarian)입니다. 제안은 저장되지 않습니다 — 짝마다 \"연결 확인\" 으로 승계 상태를 골라 확정하세요. 짝이 없는 이전 결함은 보수 · 미발견 · 접근 불가 중 하나를 지정해야 회차 마지막 구역을 잠글 수 있습니다(BR-FLD-005 · TC-FLD-011).'**
  String get fldMatchIntro;

  /// 직전 회차 없음
  ///
  /// In ko, this message translates to:
  /// **'이 회차보다 먼저 점검한 같은 시설물의 회차가 없습니다 — 승계 지정 없이 잠글 수 있습니다.'**
  String get fldMatchNoPrevious;

  /// 권한 없음 안내(fld:lineage:link)
  ///
  /// In ko, this message translates to:
  /// **'연결 · 상태 지정은 PM · ENG 만 할 수 있습니다. 지금은 보기만 됩니다.'**
  String get fldMatchReadOnly;

  /// KPI
  ///
  /// In ko, this message translates to:
  /// **'직전 회차'**
  String get fldMatchKpiPrevRound;

  /// KPI
  ///
  /// In ko, this message translates to:
  /// **'제안 짝'**
  String get fldMatchKpiProposals;

  /// KPI
  ///
  /// In ko, this message translates to:
  /// **'신규 후보'**
  String get fldMatchKpiNew;

  /// KPI
  ///
  /// In ko, this message translates to:
  /// **'못 찾은 이전 결함'**
  String get fldMatchKpiUnfound;

  /// KPI(lockPending)
  ///
  /// In ko, this message translates to:
  /// **'잠금 전 지정 남음'**
  String get fldMatchKpiLockPending;

  /// 직전 회차 표시
  ///
  /// In ko, this message translates to:
  /// **'{roundNo}회차 · {date}'**
  String fldMatchRoundLabel(String roundNo, String date);

  /// 절 제목
  ///
  /// In ko, this message translates to:
  /// **'제안 짝 ({count})'**
  String fldMatchProposalsTitle(int count);

  /// 빈 값
  ///
  /// In ko, this message translates to:
  /// **'제안 짝이 없습니다'**
  String get fldMatchProposalsEmpty;

  /// 표 칸
  ///
  /// In ko, this message translates to:
  /// **'이번 결함'**
  String get fldMatchColNext;

  /// 표 칸
  ///
  /// In ko, this message translates to:
  /// **'이전 결함'**
  String get fldMatchColPrev;

  /// 표 칸
  ///
  /// In ko, this message translates to:
  /// **'폭 이전 → 이번(mm)'**
  String get fldMatchColWidthChange;

  /// 연결 대화상자 설명
  ///
  /// In ko, this message translates to:
  /// **'{prev} → {next}. 점수 {score}({level}). 연결은 이벤트로 쌓이고 덮어쓰지 않습니다.'**
  String fldMatchLinkNote(String prev, String next, String score, String level);

  /// 절 제목
  ///
  /// In ko, this message translates to:
  /// **'못 찾은 이전 결함 ({count}) — 승계 상태 지정'**
  String fldMatchUnfoundTitle(int count);

  /// 빈 값
  ///
  /// In ko, this message translates to:
  /// **'못 찾은 이전 결함이 없습니다'**
  String get fldMatchUnfoundEmpty;

  /// 상태 배지(carryStatus 없음)
  ///
  /// In ko, this message translates to:
  /// **'지정 대기'**
  String get fldMatchPending;

  /// 상태 버튼 REPAIRED
  ///
  /// In ko, this message translates to:
  /// **'보수'**
  String get fldMatchBtnRepaired;

  /// 상태 버튼 DISAPPEARED
  ///
  /// In ko, this message translates to:
  /// **'미발견'**
  String get fldMatchBtnDisappeared;

  /// 상태 버튼 INACCESSIBLE(사유 대화상자)
  ///
  /// In ko, this message translates to:
  /// **'접근 불가…'**
  String get fldMatchBtnInaccessible;

  /// 대화상자 버튼
  ///
  /// In ko, this message translates to:
  /// **'접근 불가 지정'**
  String get fldMatchBtnInaccessibleSubmit;

  /// 상태 정정 버튼
  ///
  /// In ko, this message translates to:
  /// **'정정…'**
  String get fldMatchBtnEdit;

  /// 버튼 설명
  ///
  /// In ko, this message translates to:
  /// **'보수되어 결함이 없음(REPAIRED)'**
  String get fldMatchTipRepaired;

  /// 버튼 설명
  ///
  /// In ko, this message translates to:
  /// **'이번 회차에서 찾지 못함(DISAPPEARED)'**
  String get fldMatchTipDisappeared;

  /// 버튼 설명
  ///
  /// In ko, this message translates to:
  /// **'이번 회차에 접근할 수 없었음(INACCESSIBLE, 사유 5자 이상)'**
  String get fldMatchTipInaccessible;

  /// 대화상자 제목
  ///
  /// In ko, this message translates to:
  /// **'접근 불가 지정 — {code}'**
  String fldMatchInaccessibleTitle(String code);

  /// 대화상자 설명
  ///
  /// In ko, this message translates to:
  /// **'왜 접근할 수 없었는지 적습니다(예: 가설 비계 · 마감재 미철거). 사유는 5자 이상입니다.'**
  String get fldMatchInaccessibleNote;

  /// 오류 알림
  ///
  /// In ko, this message translates to:
  /// **'사유는 5자 이상이어야 합니다'**
  String get fldMatchReasonShort;

  /// 입력 칸
  ///
  /// In ko, this message translates to:
  /// **'사유(접근 불가면 5자 이상)'**
  String get fldMatchReasonOptional;

  /// 알림
  ///
  /// In ko, this message translates to:
  /// **'{code} — {status} 지정'**
  String fldMatchCarrySaved(String code, String status);

  /// 알림
  ///
  /// In ko, this message translates to:
  /// **'이미 같은 상태'**
  String get fldMatchCarryReplayed;

  /// 대화상자 제목
  ///
  /// In ko, this message translates to:
  /// **'승계 상태 정정 — {code}'**
  String fldMatchEditTitle(String code);

  /// 대화상자 버튼
  ///
  /// In ko, this message translates to:
  /// **'정정'**
  String get fldMatchEditSubmit;

  /// 대화상자 설명
  ///
  /// In ko, this message translates to:
  /// **'정정하면 새 이벤트가 쌓이고 옛 지정 기록은 남습니다.'**
  String get fldMatchEditNote;

  /// 대화상자 제목
  ///
  /// In ko, this message translates to:
  /// **'승계 상태 지우기 — {code}'**
  String fldMatchClearTitle(String code);

  /// 절 제목
  ///
  /// In ko, this message translates to:
  /// **'신규 후보 — 이전 결함 없음 ({count})'**
  String fldMatchNewTitle(int count);

  /// 빈 값
  ///
  /// In ko, this message translates to:
  /// **'신규 후보가 없습니다'**
  String get fldMatchNewEmpty;

  /// 절 제목
  ///
  /// In ko, this message translates to:
  /// **'이미 연결됨 ({count})'**
  String fldMatchLinkedTitle(int count);

  /// 뒤로 버튼
  ///
  /// In ko, this message translates to:
  /// **'현장조사 (관리)'**
  String get fldMatchBack;

  /// 현장조사 관리 화면 제목
  ///
  /// In ko, this message translates to:
  /// **'현장조사 (관리)'**
  String get fldAdmTitle;

  /// 충돌 해결 대화상자
  ///
  /// In ko, this message translates to:
  /// **'동기화 충돌 해결 — {field}'**
  String fldAdmResolveTitle(String field);

  /// 입력 칸
  ///
  /// In ko, this message translates to:
  /// **'해결 방식'**
  String get fldAdmResolution;

  /// 입력 칸
  ///
  /// In ko, this message translates to:
  /// **'병합 값(MERGE 일 때)'**
  String get fldAdmMerged;

  /// 충돌 값 설명
  ///
  /// In ko, this message translates to:
  /// **'서버 값: {server} · 기기 값: {local} ({strategy})'**
  String fldAdmResolveNote(String server, String local, String strategy);

  /// 버튼
  ///
  /// In ko, this message translates to:
  /// **'해결'**
  String get fldAdmResolve;

  /// 알림
  ///
  /// In ko, this message translates to:
  /// **'해결 — {resolution}'**
  String fldAdmResolved(String resolution);

  /// 빈 값
  ///
  /// In ko, this message translates to:
  /// **'회차가 없습니다 — 조사 회차 · 구역 설정에서 만드세요'**
  String get fldAdmNoRounds;

  /// 절 제목
  ///
  /// In ko, this message translates to:
  /// **'회차'**
  String get fldAdmRounds;

  /// 회차 칩
  ///
  /// In ko, this message translates to:
  /// **'{roundNo}회차 · {surveyType} · {status}'**
  String fldAdmRoundChip(String roundNo, String surveyType, String status);

  /// 회차 매칭 화면 버튼
  ///
  /// In ko, this message translates to:
  /// **'회차 매칭'**
  String get fldAdmOpenMatching;

  /// 절 제목
  ///
  /// In ko, this message translates to:
  /// **'구역 잠금 상태'**
  String get fldAdmZonesTitle;

  /// 표 칸
  ///
  /// In ko, this message translates to:
  /// **'구역'**
  String get fldAdmColZone;

  /// 표 칸
  ///
  /// In ko, this message translates to:
  /// **'담당'**
  String get fldAdmColAssignee;

  /// 표 칸
  ///
  /// In ko, this message translates to:
  /// **'상태'**
  String get fldAdmColStatus;

  /// 표 칸: 결함 수
  ///
  /// In ko, this message translates to:
  /// **'결함'**
  String get fldAdmColDefects;

  /// 표 칸: 결함
  ///
  /// In ko, this message translates to:
  /// **'결함'**
  String get fldAdmColDefect;

  /// 알림
  ///
  /// In ko, this message translates to:
  /// **'잠금 가능'**
  String get fldAdmLockReady;

  /// 알림
  ///
  /// In ko, this message translates to:
  /// **'잠금을 막는 사유 {count}건'**
  String fldAdmLockIssues(int count);

  /// 대화상자 제목
  ///
  /// In ko, this message translates to:
  /// **'잠금을 막는 사유'**
  String get fldAdmIssuesTitle;

  /// 표 칸
  ///
  /// In ko, this message translates to:
  /// **'종류'**
  String get fldAdmColKind;

  /// 표 칸
  ///
  /// In ko, this message translates to:
  /// **'사유'**
  String get fldAdmColReason;

  /// 버튼
  ///
  /// In ko, this message translates to:
  /// **'닫기'**
  String get fldAdmClose;

  /// 버튼
  ///
  /// In ko, this message translates to:
  /// **'잠금 점검'**
  String get fldAdmLockCheck;

  /// 버튼
  ///
  /// In ko, this message translates to:
  /// **'잠금'**
  String get fldAdmLock;

  /// 알림
  ///
  /// In ko, this message translates to:
  /// **'구역 잠금'**
  String get fldAdmLocked;

  /// 잠금 사유 종류 LINEAGE_CARRY_PENDING
  ///
  /// In ko, this message translates to:
  /// **'승계 상태 미지정'**
  String get fldAdmIssueCarryPending;

  /// 422 승계 미지정 대화상자 제목
  ///
  /// In ko, this message translates to:
  /// **'회차를 닫기 전에 승계 상태를 정하세요'**
  String get fldAdmCarryBlockedTitle;

  /// 422 승계 미지정 설명
  ///
  /// In ko, this message translates to:
  /// **'직전 회차 결함 {count}건의 승계 상태가 없습니다. 회차 매칭에서 연결하거나 보수 · 미발견 · 접근 불가를 지정한 뒤 다시 잠그세요.'**
  String fldAdmCarryBlockedNote(int count);

  /// 버튼
  ///
  /// In ko, this message translates to:
  /// **'회차 매칭으로'**
  String get fldAdmGoMatching;

  /// 절 제목
  ///
  /// In ko, this message translates to:
  /// **'동기화 충돌(미해결) {count}건'**
  String fldAdmConflictsTitle(int count);

  /// 빈 값
  ///
  /// In ko, this message translates to:
  /// **'미해결 충돌 없음'**
  String get fldAdmNoConflicts;

  /// 표 칸
  ///
  /// In ko, this message translates to:
  /// **'항목'**
  String get fldAdmColField;

  /// 표 칸
  ///
  /// In ko, this message translates to:
  /// **'방식'**
  String get fldAdmColStrategy;

  /// 표 칸
  ///
  /// In ko, this message translates to:
  /// **'서버(먼저 반영)'**
  String get fldAdmColServer;

  /// 표 칸
  ///
  /// In ko, this message translates to:
  /// **'기기 값'**
  String get fldAdmColLocal;

  /// 표 칸
  ///
  /// In ko, this message translates to:
  /// **'기기 · 작성자'**
  String get fldAdmColDeviceActor;

  /// 절 제목
  ///
  /// In ko, this message translates to:
  /// **'사진 검증 상태'**
  String get fldAdmPhotosTitle;

  /// 빈 값
  ///
  /// In ko, this message translates to:
  /// **'사진 없음'**
  String get fldAdmNoPhotos;

  /// 표 칸
  ///
  /// In ko, this message translates to:
  /// **'기기 해시'**
  String get fldAdmColDeviceHash;

  /// 표 칸
  ///
  /// In ko, this message translates to:
  /// **'서버 해시'**
  String get fldAdmColServerHash;

  /// 버튼
  ///
  /// In ko, this message translates to:
  /// **'검증'**
  String get fldAdmVerify;

  /// 알림
  ///
  /// In ko, this message translates to:
  /// **'검증: {result}'**
  String fldAdmVerified(String result);

  /// 회차 · 구역 설정 화면 제목
  ///
  /// In ko, this message translates to:
  /// **'조사 회차 · 구역 설정'**
  String get fldSetTitle;

  /// 대화상자 제목
  ///
  /// In ko, this message translates to:
  /// **'새 조사 회차'**
  String get fldSetNewRound;

  /// 입력 칸
  ///
  /// In ko, this message translates to:
  /// **'시설물'**
  String get fldSetBuilding;

  /// 입력 칸
  ///
  /// In ko, this message translates to:
  /// **'조사 종류'**
  String get fldSetSurveyType;

  /// 입력 칸
  ///
  /// In ko, this message translates to:
  /// **'증거 모드(사진 해시 체인 필수)'**
  String get fldSetEvidence;

  /// 입력 칸
  ///
  /// In ko, this message translates to:
  /// **'시작일'**
  String get fldSetStartedOn;

  /// 버튼
  ///
  /// In ko, this message translates to:
  /// **'회차 만들기'**
  String get fldSetCreateRound;

  /// 알림
  ///
  /// In ko, this message translates to:
  /// **'{roundNo}회차 {surveyType} 생성'**
  String fldSetRoundCreated(String roundNo, String surveyType);

  /// 층 선택지
  ///
  /// In ko, this message translates to:
  /// **'(층 지정 안 함)'**
  String get fldSetNoFloor;

  /// 대화상자 제목
  ///
  /// In ko, this message translates to:
  /// **'{roundNo}회차 구역 추가'**
  String fldSetAddZoneTitle(String roundNo);

  /// 입력 칸
  ///
  /// In ko, this message translates to:
  /// **'구역 이름'**
  String get fldSetZoneName;

  /// 입력 힌트
  ///
  /// In ko, this message translates to:
  /// **'예: 1F-A'**
  String get fldSetZoneNameHint;

  /// 입력 칸 · 표 칸
  ///
  /// In ko, this message translates to:
  /// **'층'**
  String get fldSetFloor;

  /// 입력 칸
  ///
  /// In ko, this message translates to:
  /// **'담당 조사자'**
  String get fldSetAssignee;

  /// 입력 칸
  ///
  /// In ko, this message translates to:
  /// **'도면 시트(현장 앱이 이 그림 위에 핀)'**
  String get fldSetSheet;

  /// 도면 선택지
  ///
  /// In ko, this message translates to:
  /// **'(도면 없음 — 격자)'**
  String get fldSetNoSheet;

  /// 버튼
  ///
  /// In ko, this message translates to:
  /// **'구역 추가'**
  String get fldSetAddZone;

  /// 알림
  ///
  /// In ko, this message translates to:
  /// **'구역 {zone} 추가 — 담당 {assignee}'**
  String fldSetZoneAdded(String zone, String assignee);

  /// 대화상자 제목
  ///
  /// In ko, this message translates to:
  /// **'도면 시트 올리기 — {file}'**
  String fldSetUploadTitle(String file);

  /// 입력 칸
  ///
  /// In ko, this message translates to:
  /// **'도면 이름'**
  String get fldSetSheetName;

  /// 입력 칸 · 표 칸
  ///
  /// In ko, this message translates to:
  /// **'종류'**
  String get fldSetKind;

  /// 버튼
  ///
  /// In ko, this message translates to:
  /// **'올리기'**
  String get fldSetUpload;

  /// 업로드 설명
  ///
  /// In ko, this message translates to:
  /// **'PNG · JPEG 20 MB 이하, 한 변 16384 px 이하. 핀 좌표는 이 그림 기준(0~1)입니다.'**
  String get fldSetUploadNote;

  /// 알림
  ///
  /// In ko, this message translates to:
  /// **'도면 {title} v{version} ({width}×{height} px) 등록'**
  String fldSetSheetUploaded(
    String title,
    String version,
    String width,
    String height,
  );

  /// 절 제목
  ///
  /// In ko, this message translates to:
  /// **'프로젝트'**
  String get fldSetProject;

  /// 절 제목
  ///
  /// In ko, this message translates to:
  /// **'조사 회차 ({count})'**
  String fldSetRoundsTitle(int count);

  /// 회차 칩
  ///
  /// In ko, this message translates to:
  /// **'{roundNo}회차 · {surveyType} · 구역 {count}'**
  String fldSetRoundChip(String roundNo, String surveyType, int count);

  /// 절 제목
  ///
  /// In ko, this message translates to:
  /// **'{roundNo}회차 구역 설정 — {surveyType}'**
  String fldSetZonesTitle(String roundNo, String surveyType);

  /// 빈 값
  ///
  /// In ko, this message translates to:
  /// **'구역 없음'**
  String get fldSetNoZones;

  /// 표 칸
  ///
  /// In ko, this message translates to:
  /// **'도면'**
  String get fldSetColSheet;

  /// 절 제목
  ///
  /// In ko, this message translates to:
  /// **'회차 건물의 도면 시트'**
  String get fldSetSheetsTitle;

  /// 버튼
  ///
  /// In ko, this message translates to:
  /// **'도면 올리기'**
  String get fldSetUploadSheet;

  /// 오류 행
  ///
  /// In ko, this message translates to:
  /// **'도면 목록을 읽지 못함: {error}'**
  String fldSetSheetsLoadFailed(String error);

  /// 빈 값
  ///
  /// In ko, this message translates to:
  /// **'도면 없음 — 올리면 구역에 연결할 수 있습니다'**
  String get fldSetNoSheets;

  /// 표 칸
  ///
  /// In ko, this message translates to:
  /// **'판'**
  String get fldSetColVersion;

  /// 표 칸
  ///
  /// In ko, this message translates to:
  /// **'크기 px'**
  String get fldSetColSize;

  /// 표 칸
  ///
  /// In ko, this message translates to:
  /// **'방식'**
  String get fldSetColMode;

  /// 도면 방식 SINGLE_IMAGE
  ///
  /// In ko, this message translates to:
  /// **'단일 이미지'**
  String get fldSetModeSingle;

  /// 도면 종류 PLAN
  ///
  /// In ko, this message translates to:
  /// **'평면도'**
  String get fldSheetKindPlan;

  /// 도면 종류 ELEVATION
  ///
  /// In ko, this message translates to:
  /// **'입면도'**
  String get fldSheetKindElevation;

  /// 도면 종류 SECTION
  ///
  /// In ko, this message translates to:
  /// **'단면도'**
  String get fldSheetKindSection;

  /// 도면 종류 STRUCT
  ///
  /// In ko, this message translates to:
  /// **'구조도'**
  String get fldSheetKindStruct;

  /// 도면 종류 ETC
  ///
  /// In ko, this message translates to:
  /// **'기타'**
  String get fldSheetKindEtc;

  /// 도면 보기: 대화상자 제목
  ///
  /// In ko, this message translates to:
  /// **'좌표로 핀 찍기'**
  String get fldSheetCoordsTitle;

  /// 입력 칸
  ///
  /// In ko, this message translates to:
  /// **'u (가로, 왼쪽 0 ~ 오른쪽 1)'**
  String get fldSheetU;

  /// 입력 칸
  ///
  /// In ko, this message translates to:
  /// **'v (세로, 위 0 ~ 아래 1)'**
  String get fldSheetV;

  /// 버튼
  ///
  /// In ko, this message translates to:
  /// **'이 위치에 찍기'**
  String get fldSheetCoordsSubmit;

  /// 대화상자 설명
  ///
  /// In ko, this message translates to:
  /// **'도면 그림 기준 정규화 좌표입니다. 화면 확대와 상관없습니다.'**
  String get fldSheetCoordsNote;

  /// 버튼 설명
  ///
  /// In ko, this message translates to:
  /// **'확대'**
  String get fldSheetZoomIn;

  /// 버튼 설명
  ///
  /// In ko, this message translates to:
  /// **'축소'**
  String get fldSheetZoomOut;

  /// 버튼 설명
  ///
  /// In ko, this message translates to:
  /// **'처음 크기'**
  String get fldSheetZoomReset;

  /// 버튼 설명
  ///
  /// In ko, this message translates to:
  /// **'왼쪽으로 이동'**
  String get fldSheetPanLeft;

  /// 버튼 설명
  ///
  /// In ko, this message translates to:
  /// **'위로 이동'**
  String get fldSheetPanUp;

  /// 버튼 설명
  ///
  /// In ko, this message translates to:
  /// **'아래로 이동'**
  String get fldSheetPanDown;

  /// 버튼 설명
  ///
  /// In ko, this message translates to:
  /// **'오른쪽으로 이동'**
  String get fldSheetPanRight;

  /// 버튼 설명
  ///
  /// In ko, this message translates to:
  /// **'좌표로 핀 찍기(키보드)'**
  String get fldSheetPinCoords;

  /// 도면 보기 상태 줄
  ///
  /// In ko, this message translates to:
  /// **'{percent}%  ·  {mode}  ·  두 손가락 · 휠 · 버튼으로 확대, 끌기 · 화살표 버튼으로 이동'**
  String fldSheetStatus(int percent, String mode);

  /// 도면 보기 방식
  ///
  /// In ko, this message translates to:
  /// **'격자(도면 그림 없음)'**
  String get fldSheetGrid;

  /// 도면 보기 방식 · 그림 설명
  ///
  /// In ko, this message translates to:
  /// **'도면 그림'**
  String get fldSheetImage;

  /// 화면 낭독기 핀 설명
  ///
  /// In ko, this message translates to:
  /// **'결함 핀 {label}, 위치 u {u}, v {v}'**
  String fldSheetPinSemantics(String label, String u, String v);

  /// 현장 태블릿 화면 제목
  ///
  /// In ko, this message translates to:
  /// **'현장조사 기록 (오프라인)'**
  String get fldFieldTitle;

  /// 결함 기록 대화상자
  ///
  /// In ko, this message translates to:
  /// **'결함 기록 — 위치 ({u}, {v})'**
  String fldFieldPinTitle(String u, String v);

  /// 입력 칸
  ///
  /// In ko, this message translates to:
  /// **'결함 유형'**
  String get fldFieldType;

  /// 입력 칸(측정 항목 이름 유지)
  ///
  /// In ko, this message translates to:
  /// **'균열폭 width_mm (mm)'**
  String get fldFieldWidth;

  /// 입력 힌트
  ///
  /// In ko, this message translates to:
  /// **'예 0.3'**
  String get fldFieldWidthHint;

  /// 입력 칸
  ///
  /// In ko, this message translates to:
  /// **'길이 length_m (m)'**
  String get fldFieldLength;

  /// 입력 힌트
  ///
  /// In ko, this message translates to:
  /// **'예 1.2'**
  String get fldFieldLengthHint;

  /// 입력 칸
  ///
  /// In ko, this message translates to:
  /// **'면적 area_m2 (m2)'**
  String get fldFieldArea;

  /// 입력 칸
  ///
  /// In ko, this message translates to:
  /// **'측정 방법'**
  String get fldFieldMethod;

  /// 입력 칸
  ///
  /// In ko, this message translates to:
  /// **'장비 ID (INSTRUMENT · GAUGE 일 때 필수)'**
  String get fldFieldEquipment;

  /// 입력 칸
  ///
  /// In ko, this message translates to:
  /// **'메모'**
  String get fldFieldMemo;

  /// 버튼
  ///
  /// In ko, this message translates to:
  /// **'기기에 저장'**
  String get fldFieldSaveDevice;

  /// 오프라인 저장 설명
  ///
  /// In ko, this message translates to:
  /// **'통신이 없어도 저장됩니다. 연결되면 서버로 보냅니다.'**
  String get fldFieldSaveNote;

  /// 알림
  ///
  /// In ko, this message translates to:
  /// **'기기에 저장 — 전송 대기 {count}건'**
  String fldFieldSaved(int count);

  /// 알림
  ///
  /// In ko, this message translates to:
  /// **'사진 기기에 저장 — {mime} {size} · 업로드 대기 {count}장'**
  String fldFieldPhotoSaved(String mime, String size, int count);

  /// 결함 상태 · 범례
  ///
  /// In ko, this message translates to:
  /// **'서버 반영(이 기기)'**
  String get fldFieldStateMine;

  /// 결함 상태
  ///
  /// In ko, this message translates to:
  /// **'서버 반영(다른 기기 {device})'**
  String fldFieldStateOther(String device);

  /// 배지
  ///
  /// In ko, this message translates to:
  /// **'전송 대기 {count}'**
  String fldFieldPendingBadge(int count);

  /// 배지
  ///
  /// In ko, this message translates to:
  /// **'사진 대기 {count}'**
  String fldFieldPhotoBadge(int count);

  /// 버튼
  ///
  /// In ko, this message translates to:
  /// **'전송 중…'**
  String get fldFieldSyncing;

  /// 버튼
  ///
  /// In ko, this message translates to:
  /// **'지금 동기화'**
  String get fldFieldSyncNow;

  /// 버튼
  ///
  /// In ko, this message translates to:
  /// **'반영된 항목 지우기'**
  String get fldFieldClearDone;

  /// 기기 상태 줄
  ///
  /// In ko, this message translates to:
  /// **'기기 ID {device} · 마지막 동기화 {at}'**
  String fldFieldDeviceLine(String device, String at);

  /// 절 제목
  ///
  /// In ko, this message translates to:
  /// **'1. 회차를 기기에 저장 (온라인일 때 · 구역 도면 그림 포함)'**
  String get fldFieldStep1;

  /// 칩
  ///
  /// In ko, this message translates to:
  /// **'{roundNo}회차 {surveyType} 저장'**
  String fldFieldSaveRound(String roundNo, String surveyType);

  /// 알림
  ///
  /// In ko, this message translates to:
  /// **'{roundNo}회차 기기에 저장 · 도면 그림 {count}장'**
  String fldFieldRoundSaved(String roundNo, int count);

  /// 빈 값
  ///
  /// In ko, this message translates to:
  /// **'회차 없음'**
  String get fldFieldNoRounds;

  /// 절 제목
  ///
  /// In ko, this message translates to:
  /// **'2. 기기에 저장된 회차 · 구역 (오프라인에서도 선택 가능)'**
  String get fldFieldStep2;

  /// 칩
  ///
  /// In ko, this message translates to:
  /// **'{roundNo}회차 · {surveyType}'**
  String fldFieldRoundChip(String roundNo, String surveyType);

  /// 빈 값
  ///
  /// In ko, this message translates to:
  /// **'저장된 회차가 없습니다'**
  String get fldFieldNoSavedRounds;

  /// pull 상태 줄
  ///
  /// In ko, this message translates to:
  /// **'받기(pull): 서버 seq {seq}까지 · {at} · 열린 충돌 {conflicts}'**
  String fldFieldPullLine(String seq, String at, int conflicts);

  /// pull 상태
  ///
  /// In ko, this message translates to:
  /// **'아직 안 받음'**
  String get fldFieldNotPulled;

  /// pull 가시성 지연 안내
  ///
  /// In ko, this message translates to:
  /// **'방금 들어온 변경은 잠시 뒤 다시 받기'**
  String get fldFieldPullLater;

  /// 절 제목
  ///
  /// In ko, this message translates to:
  /// **'3. 도면 위를 눌러 결함 핀 기록 (도면 기준 정규화 좌표 u, v)'**
  String get fldFieldStep3;

  /// 도면 그림 없음 안내
  ///
  /// In ko, this message translates to:
  /// **'이 구역의 도면 그림이 기기에 없습니다 — 온라인일 때 1번에서 회차를 다시 저장하세요(지금은 격자).'**
  String get fldFieldNoSheetImage;

  /// 범례
  ///
  /// In ko, this message translates to:
  /// **'전송 대기'**
  String get fldFieldLegendPending;

  /// 범례
  ///
  /// In ko, this message translates to:
  /// **'다른 기기'**
  String get fldFieldLegendOther;

  /// 범례
  ///
  /// In ko, this message translates to:
  /// **'충돌'**
  String get fldFieldLegendConflict;

  /// 범례
  ///
  /// In ko, this message translates to:
  /// **'거부'**
  String get fldFieldLegendRejected;

  /// 절 제목
  ///
  /// In ko, this message translates to:
  /// **'4. 이 구역 결함 ({count}) — 사진 찍기 · 고르기'**
  String fldFieldStep4(int count);

  /// 빈 값
  ///
  /// In ko, this message translates to:
  /// **'결함 없음 — 도면을 눌러 기록하세요'**
  String get fldFieldNoDefects;

  /// 표 칸
  ///
  /// In ko, this message translates to:
  /// **'위치 u,v'**
  String get fldFieldColUv;

  /// 표 칸
  ///
  /// In ko, this message translates to:
  /// **'측정'**
  String get fldFieldColMeasures;

  /// 표 칸: 사진 수
  ///
  /// In ko, this message translates to:
  /// **'사진'**
  String get fldFieldColPhotos;

  /// 버튼 설명
  ///
  /// In ko, this message translates to:
  /// **'카메라로 찍기'**
  String get fldFieldCamera;

  /// 버튼 설명
  ///
  /// In ko, this message translates to:
  /// **'갤러리 · 파일에서 고르기'**
  String get fldFieldGallery;

  /// 절 제목
  ///
  /// In ko, this message translates to:
  /// **'사진 업로드 ({count}) — 끊기면 다음 동기화가 서버 offset 부터 이어 올림'**
  String fldFieldPhotosTitle(int count);

  /// 버튼
  ///
  /// In ko, this message translates to:
  /// **'검증 끝난 사진 지우기'**
  String get fldFieldClearVerified;

  /// 표 칸
  ///
  /// In ko, this message translates to:
  /// **'사진'**
  String get fldFieldColPhoto;

  /// 표 칸
  ///
  /// In ko, this message translates to:
  /// **'형식 · 크기'**
  String get fldFieldColFormat;

  /// 표 칸
  ///
  /// In ko, this message translates to:
  /// **'진행'**
  String get fldFieldColProgress;

  /// 표 칸
  ///
  /// In ko, this message translates to:
  /// **'메시지'**
  String get fldFieldColMessage;

  /// 버튼
  ///
  /// In ko, this message translates to:
  /// **'다시 올리기'**
  String get fldFieldRetry;

  /// 절 제목
  ///
  /// In ko, this message translates to:
  /// **'전송 큐 ({count})'**
  String fldFieldQueueTitle(int count);

  /// 빈 값
  ///
  /// In ko, this message translates to:
  /// **'기록 없음'**
  String get fldFieldNoEntries;

  /// 표 칸
  ///
  /// In ko, this message translates to:
  /// **'이벤트'**
  String get fldFieldColEvent;

  /// 표 칸
  ///
  /// In ko, this message translates to:
  /// **'내용'**
  String get fldFieldColContent;

  /// 큐 내용: PhotoAttached
  ///
  /// In ko, this message translates to:
  /// **'사진 {photo} {size}'**
  String fldFieldPhotoContent(String photo, String size);

  /// 표 칸
  ///
  /// In ko, this message translates to:
  /// **'서버 메시지'**
  String get fldFieldColServerMessage;

  /// 버튼
  ///
  /// In ko, this message translates to:
  /// **'버리기'**
  String get fldFieldDrop;

  /// 오프라인 큐 동기화 결과: 사진
  ///
  /// In ko, this message translates to:
  /// **'사진 검증 {verified} · 대기 {waiting}'**
  String fldQPhotoPart(int verified, int waiting);

  /// 동기화 결과: 사진 거부
  ///
  /// In ko, this message translates to:
  /// **'거부 {count}'**
  String fldQPhotoRejected(int count);

  /// 동기화 결과: pull 이벤트 수
  ///
  /// In ko, this message translates to:
  /// **'받음 {count}'**
  String fldQPulled(int count);

  /// 동기화 결과: 오프라인
  ///
  /// In ko, this message translates to:
  /// **'오프라인 — 전송 대기 유지'**
  String get fldQOffline;

  /// 동기화 결과: 오류(서버 문구 그대로)
  ///
  /// In ko, this message translates to:
  /// **'전송 실패: {error}'**
  String fldQSendFailed(String error);

  /// 동기화 결과 요약
  ///
  /// In ko, this message translates to:
  /// **'전송 {sent}건 · 반영 {accepted} · 충돌 {conflicts} · 거부 {rejected}'**
  String fldQSummary(int sent, int accepted, int conflicts, int rejected);

  /// 사진 추가 오류
  ///
  /// In ko, this message translates to:
  /// **'사진 형식이 아닙니다(JPEG · PNG · WebP · HEIC 만)'**
  String get fldQNotPhoto;

  /// 사진 추가 오류
  ///
  /// In ko, this message translates to:
  /// **'사진 크기 {size} 바이트 — {max} 바이트 이하만'**
  String fldQPhotoTooBig(String size, String max);

  /// 사진 추가 오류
  ///
  /// In ko, this message translates to:
  /// **'같은 사진이 이미 대기열에 있습니다({photoId})'**
  String fldQPhotoDup(String photoId);

  /// 사진 상태 메시지(서버 문구 그대로)
  ///
  /// In ko, this message translates to:
  /// **'사진 연결 op 거부: {message}'**
  String fldQPhotoOpRejected(String message);

  /// 동기화 오류
  ///
  /// In ko, this message translates to:
  /// **'이미 전송 중'**
  String get fldQAlreadySyncing;

  /// 사진 상태 메시지
  ///
  /// In ko, this message translates to:
  /// **'서버 재업로드 요청({reason})'**
  String fldQReuploadRequested(String reason);

  /// 동기화 결과: pull 오류
  ///
  /// In ko, this message translates to:
  /// **'받기 실패: {error}'**
  String fldQPullFailed(String error);

  /// 사진 상태 메시지
  ///
  /// In ko, this message translates to:
  /// **'기기에 원본이 없습니다(앱 저장소가 지워짐) — 다시 찍으세요'**
  String get fldQOriginalMissing;

  /// 사진 상태 메시지(이어 올리기 위치)
  ///
  /// In ko, this message translates to:
  /// **'오프라인 — {offset}/{size} 바이트에서 대기'**
  String fldQPhotoOffline(String offset, String size);

  /// web 사진 저장소 오류
  ///
  /// In ko, this message translates to:
  /// **'IndexedDB 열기 실패: {error}'**
  String fldQIdbOpenFailed(String error);

  /// web 사진 저장소 오류
  ///
  /// In ko, this message translates to:
  /// **'IndexedDB {mode} 실패: {error}'**
  String fldQIdbFailed(String mode, String error);

  /// 내 할 일 출처 — CST 입금 ↔ 청구 배분 제안 확정 대기(EXEC · ADMIN)
  ///
  /// In ko, this message translates to:
  /// **'입금 배분 확정'**
  String get inboxSrcCstAllocation;

  /// 내 할 일 출처 — AIP 제출이 다 모인 라벨 과제 검수(QA · SYSADMIN)
  ///
  /// In ko, this message translates to:
  /// **'라벨 검수'**
  String get inboxSrcAipLabelReview;

  /// 내 할 일 출처 — AIP 나에게 배정된 아직 제출 안 한 라벨 과제(LABELER)
  ///
  /// In ko, this message translates to:
  /// **'내 라벨 과제'**
  String get inboxSrcAipMyLabelTasks;

  /// 내 할 일 출처 — EQP 제출된 드론 비행계획 승인 대기(PM 투입 프로젝트 · ADMIN)
  ///
  /// In ko, this message translates to:
  /// **'드론 비행계획 승인'**
  String get inboxSrcEqpFlightPlan;

  /// 내 할 일 출처 — SAL 점검 도래 자동 등록 리드(LEAD, 담당 미배정 · 내 담당, SALES)
  ///
  /// In ko, this message translates to:
  /// **'점검 도래 자동 리드'**
  String get inboxSrcSalDueLead;

  /// 내 할 일 출처 — QAR 현재 라운드 QA 담당이 결정할 AI 지적(QA)
  ///
  /// In ko, this message translates to:
  /// **'AI 검토 결정'**
  String get inboxSrcQarAiDecision;

  /// 내 할 일 출처 — HRQ 장애 정보 인정 끝이 30일 안(ADMIN)
  ///
  /// In ko, this message translates to:
  /// **'장애 인정 기간 만료 임박'**
  String get inboxSrcHrqDisabilityExpiry;

  /// 대시보드 — 현재 사용자 구역 제목
  ///
  /// In ko, this message translates to:
  /// **'현재 사용자'**
  String get homeCurrentUser;

  /// 대시보드 아래 안내
  ///
  /// In ko, this message translates to:
  /// **'모든 데이터는 합성(가짜) 데이터입니다.'**
  String get homeSyntheticNotice;

  /// 대시보드 카드 제목 — /projects
  ///
  /// In ko, this message translates to:
  /// **'프로젝트 목록 · 상세'**
  String get homeCardProjects;

  /// 대시보드 카드 설명 — /projects
  ///
  /// In ko, this message translates to:
  /// **'투입 인원 · 실행예산 · EVM · 수익성 (CORE · CST)'**
  String get homeCardProjectsDesc;

  /// 대시보드 카드 제목 — /sal/estimates
  ///
  /// In ko, this message translates to:
  /// **'견적 작성 · 발행 · 할인 승인'**
  String get homeCardEstimates;

  /// 대시보드 카드 설명 — /sal/estimates
  ///
  /// In ko, this message translates to:
  /// **'대가 산정 → 견적 버전 → 발행 · 임원 할인 승인 (SAL)'**
  String get homeCardEstimatesDesc;

  /// 대시보드 카드 제목 — /hrq/timesheets
  ///
  /// In ko, this message translates to:
  /// **'타임시트'**
  String get homeCardTimesheets;

  /// 대시보드 카드 설명 — /hrq/timesheets
  ///
  /// In ko, this message translates to:
  /// **'주간 입력 · 제출 → PM 승인 → 정정(리비전) (HRQ)'**
  String get homeCardTimesheetsDesc;

  /// 대시보드 카드 제목 — /fcd/cases
  ///
  /// In ko, this message translates to:
  /// **'법인카드 검토 큐'**
  String get homeCardFcdCases;

  /// 대시보드 카드 설명 — /fcd/cases
  ///
  /// In ko, this message translates to:
  /// **'케이스 → 소명 요청 · 소명 → 감사 판정 (FCD)'**
  String get homeCardFcdCasesDesc;

  /// 대시보드 카드 제목 — /reports
  ///
  /// In ko, this message translates to:
  /// **'보고서 · QAR'**
  String get homeCardReports;

  /// 대시보드 카드 설명 — /reports
  ///
  /// In ko, this message translates to:
  /// **'리비전 → QAR 검토 상태 → 발행 (RPT · QAR)'**
  String get homeCardReportsDesc;

  /// 대시보드 카드 제목 — /fld/field
  ///
  /// In ko, this message translates to:
  /// **'현장조사 기록 (오프라인)'**
  String get homeCardFldField;

  /// 대시보드 카드 설명 — /fld/field
  ///
  /// In ko, this message translates to:
  /// **'도면 위 결함 핀 · 균열폭/길이 → 로컬 큐 → 온라인 때 동기화 (FLD)'**
  String get homeCardFldFieldDesc;

  /// 서비스 유형 선택지(projects_page serviceTypeOptions)
  ///
  /// In ko, this message translates to:
  /// **'PRECISE_DIAG 정밀안전진단'**
  String get prjServicePreciseDiag;

  /// 서비스 유형 선택지
  ///
  /// In ko, this message translates to:
  /// **'PRECISE_INSP 정밀안전점검'**
  String get prjServicePreciseInsp;

  /// 서비스 유형 선택지
  ///
  /// In ko, this message translates to:
  /// **'SEISMIC_EVAL 내진성능평가'**
  String get prjServiceSeismicEval;

  /// 프로젝트 생성 대화상자 제목
  ///
  /// In ko, this message translates to:
  /// **'새 프로젝트 (core:project:create)'**
  String get prjCreateTitle;

  /// 입력 칸 · 표 칸 — 이름
  ///
  /// In ko, this message translates to:
  /// **'이름'**
  String get prjName;

  /// 입력 칸 · 표 칸 — 고객
  ///
  /// In ko, this message translates to:
  /// **'고객'**
  String get prjClient;

  /// 입력 칸 — 시작일
  ///
  /// In ko, this message translates to:
  /// **'시작일'**
  String get prjStartDate;

  /// 입력 칸 — 종료일
  ///
  /// In ko, this message translates to:
  /// **'종료일'**
  String get prjEndDate;

  /// 프로젝트 생성 입력 칸
  ///
  /// In ko, this message translates to:
  /// **'계약 금액(원)'**
  String get prjContractAmountWon;

  /// 프로젝트 생성 대화상자 버튼
  ///
  /// In ko, this message translates to:
  /// **'생성'**
  String get prjCreateSubmit;

  /// 프로젝트 생성 성공 알림
  ///
  /// In ko, this message translates to:
  /// **'프로젝트 생성 {projectNo}'**
  String prjCreated(String projectNo);

  /// 상태 필터 · 표 칸
  ///
  /// In ko, this message translates to:
  /// **'상태'**
  String get prjStatus;

  /// 상태 필터 — 전체
  ///
  /// In ko, this message translates to:
  /// **'전체'**
  String get prjAll;

  /// 프로젝트 목록 버튼
  ///
  /// In ko, this message translates to:
  /// **'새 프로젝트'**
  String get prjNew;

  /// 프로젝트 목록 구역 제목
  ///
  /// In ko, this message translates to:
  /// **'프로젝트 목록'**
  String get prjList;

  /// 프로젝트 목록 표 칸 — 번호
  ///
  /// In ko, this message translates to:
  /// **'번호'**
  String get prjNo;

  /// 표 칸 · 항목 — 기간
  ///
  /// In ko, this message translates to:
  /// **'기간'**
  String get prjPeriod;

  /// 표 칸 · KPI — 계약 금액
  ///
  /// In ko, this message translates to:
  /// **'계약 금액'**
  String get prjContractAmount;

  /// 인원 투입 대화상자 제목 · 버튼
  ///
  /// In ko, this message translates to:
  /// **'인원 투입'**
  String get prjAssign;

  /// 입력 칸 · 표 칸 — 직원
  ///
  /// In ko, this message translates to:
  /// **'직원'**
  String get prjEmployee;

  /// 입력 칸 · 표 칸 — 역할
  ///
  /// In ko, this message translates to:
  /// **'역할'**
  String get prjRole;

  /// 인원 투입 대화상자 버튼
  ///
  /// In ko, this message translates to:
  /// **'투입'**
  String get prjAssignSubmit;

  /// 인원 투입 성공 알림
  ///
  /// In ko, this message translates to:
  /// **'투입 완료'**
  String get prjAssignDone;

  /// 프로젝트 상세 화면 제목
  ///
  /// In ko, this message translates to:
  /// **'프로젝트 {projectNo}'**
  String prjDetailTitle(String projectNo);

  /// 프로젝트 상세 탭 · 구역 제목
  ///
  /// In ko, this message translates to:
  /// **'투입 인원'**
  String get prjTabMembers;

  /// 프로젝트 상세 탭
  ///
  /// In ko, this message translates to:
  /// **'실행예산'**
  String get prjTabBudget;

  /// 프로젝트 상세 탭
  ///
  /// In ko, this message translates to:
  /// **'수익성'**
  String get prjTabProfit;

  /// 프로젝트 상세 탭
  ///
  /// In ko, this message translates to:
  /// **'원가 원장'**
  String get prjTabLedger;

  /// 투입 인원 표 칸 — 사번
  ///
  /// In ko, this message translates to:
  /// **'사번'**
  String get prjEmpNo;

  /// 수익성 구역 제목
  ///
  /// In ko, this message translates to:
  /// **'수익성 (profitability)'**
  String get prjProfitTitle;

  /// 수익성 KPI — 이익
  ///
  /// In ko, this message translates to:
  /// **'이익'**
  String get prjMargin;

  /// 수익성 KPI — 이익률
  ///
  /// In ko, this message translates to:
  /// **'이익률'**
  String get prjMarginPct;

  /// 수익성 KPI — 인·일
  ///
  /// In ko, this message translates to:
  /// **'인·일'**
  String get prjMandays;

  /// 표 칸 — 원가 요소
  ///
  /// In ko, this message translates to:
  /// **'원가 요소'**
  String get prjCostElement;

  /// 표 칸 — 금액
  ///
  /// In ko, this message translates to:
  /// **'금액'**
  String get prjAmount;

  /// EVM 경보 표 빈 상태
  ///
  /// In ko, this message translates to:
  /// **'경보 없음'**
  String get prjNoAlerts;

  /// EVM 경보 표 칸 — 코드
  ///
  /// In ko, this message translates to:
  /// **'코드'**
  String get prjCode;

  /// 표 칸 — 등급(경보 등급 · 직급 등급)
  ///
  /// In ko, this message translates to:
  /// **'등급'**
  String get prjGrade;

  /// EVM 경보 표 칸 — 내용
  ///
  /// In ko, this message translates to:
  /// **'내용'**
  String get prjMessage;

  /// 원가 원장 구역 제목
  ///
  /// In ko, this message translates to:
  /// **'원가 원장 (append-only ledger)'**
  String get prjLedgerTitle;

  /// 원가 원장 표 칸
  ///
  /// In ko, this message translates to:
  /// **'전기일'**
  String get prjPostingDate;

  /// 원가 원장 표 칸
  ///
  /// In ko, this message translates to:
  /// **'출처'**
  String get prjSource;

  /// 원가 원장 표 칸
  ///
  /// In ko, this message translates to:
  /// **'시간'**
  String get prjHours;

  /// 원가 원장 표 칸
  ///
  /// In ko, this message translates to:
  /// **'표준 금액'**
  String get prjStdAmount;

  /// 원가 원장 표 칸
  ///
  /// In ko, this message translates to:
  /// **'실 금액'**
  String get prjActualAmount;

  /// 원가 원장 — 권한 없어 가린 금액
  ///
  /// In ko, this message translates to:
  /// **'(가림)'**
  String get prjMasked;

  /// 원가 원장 표 칸
  ///
  /// In ko, this message translates to:
  /// **'역분개'**
  String get prjReversal;

  /// 실행예산 구역 제목
  ///
  /// In ko, this message translates to:
  /// **'실행예산 (CST budget revisions)'**
  String get prjBudgetTitle;

  /// 실행예산 빈 상태
  ///
  /// In ko, this message translates to:
  /// **'예산 리비전 없음(계약 서명 시 초안이 생깁니다)'**
  String get prjBudgetEmpty;

  /// 실행예산 리비전 줄 제목
  ///
  /// In ko, this message translates to:
  /// **'Rev.{revNo} · {status} · BAC {bac} · 예상 이익률 {marginPct}%'**
  String prjBudgetRevTitle(
    String revNo,
    String status,
    String bac,
    String marginPct,
  );

  /// 실행예산 리비전 줄 — 승인자 · 시각
  ///
  /// In ko, this message translates to:
  /// **'승인 {by} {at}'**
  String prjBudgetApproved(String by, String at);

  /// 실행예산 제출 버튼
  ///
  /// In ko, this message translates to:
  /// **'제출'**
  String get prjSubmit;

  /// 실행예산 제출 알림
  ///
  /// In ko, this message translates to:
  /// **'제출 → {status}'**
  String prjSubmitted(String status);

  /// 실행예산 자기 결재 금지 안내
  ///
  /// In ko, this message translates to:
  /// **'작성 · 상신자는 결재할 수 없습니다(CST-01)'**
  String get prjSelfApprovalBlocked;

  /// 실행예산 승인 버튼
  ///
  /// In ko, this message translates to:
  /// **'승인'**
  String get prjApprove;

  /// 실행예산 승인 알림
  ///
  /// In ko, this message translates to:
  /// **'승인 → {status}'**
  String prjApproved(String status);

  /// WBS 표 칸
  ///
  /// In ko, this message translates to:
  /// **'비중'**
  String get prjWeight;

  /// WBS 표 칸
  ///
  /// In ko, this message translates to:
  /// **'마일스톤'**
  String get prjMilestone;

  /// WBS 표 칸
  ///
  /// In ko, this message translates to:
  /// **'예산'**
  String get prjBudget;

  /// 영업팀장 그룹 화면 제목
  ///
  /// In ko, this message translates to:
  /// **'영업팀장 그룹'**
  String get admSalesGroupTitle;

  /// 영업팀장 그룹 등록 버튼 · 대화상자 제목
  ///
  /// In ko, this message translates to:
  /// **'그룹 등록'**
  String get admSgAdd;

  /// 입력 칸 · 표 칸 — 직원
  ///
  /// In ko, this message translates to:
  /// **'직원'**
  String get admEmployee;

  /// 입력 칸 · 표 칸 — 그룹
  ///
  /// In ko, this message translates to:
  /// **'그룹'**
  String get admGroup;

  /// 입력 칸 · 표 칸 — 메모
  ///
  /// In ko, this message translates to:
  /// **'메모'**
  String get admNote;

  /// 등록 성공 알림 · 표 칸(등록 시각)
  ///
  /// In ko, this message translates to:
  /// **'등록'**
  String get admRegistered;

  /// 영업팀장 그룹 안내 띠
  ///
  /// In ko, this message translates to:
  /// **'영업팀장 그룹 소속은 견적 할인 한도 10% 를 씁니다(일반 영업 5%). 그 이상은 임원 승인.'**
  String get admSgBanner;

  /// 영업팀장 그룹 표 제목
  ///
  /// In ko, this message translates to:
  /// **'소속 목록'**
  String get admSgMembers;

  /// 표 칸 · 상태 · 입력 칸 — 활성
  ///
  /// In ko, this message translates to:
  /// **'활성'**
  String get admActive;

  /// 상태 — 비활성
  ///
  /// In ko, this message translates to:
  /// **'비활성'**
  String get admInactive;

  /// 버튼 — 비활성화
  ///
  /// In ko, this message translates to:
  /// **'비활성화'**
  String get admDeactivate;

  /// 버튼 — 활성화
  ///
  /// In ko, this message translates to:
  /// **'활성화'**
  String get admActivate;

  /// 활성 전환 성공 알림
  ///
  /// In ko, this message translates to:
  /// **'변경'**
  String get admChanged;

  /// 메모 수정 대화상자 제목
  ///
  /// In ko, this message translates to:
  /// **'메모 수정'**
  String get admEditNote;

  /// 저장 성공 알림
  ///
  /// In ko, this message translates to:
  /// **'저장'**
  String get admSaved;

  /// 수정 버튼
  ///
  /// In ko, this message translates to:
  /// **'수정'**
  String get admEdit;

  /// 수정 성공 알림
  ///
  /// In ko, this message translates to:
  /// **'수정'**
  String get admEdited;

  /// QA 검토자 전문성 입력 형식 오류
  ///
  /// In ko, this message translates to:
  /// **'전문성 형식 오류: \"{text}\" — 예: RT_PSD=3'**
  String admExpertiseFormatError(String text);

  /// QA 검토자 등록 버튼 · 대화상자 제목
  ///
  /// In ko, this message translates to:
  /// **'검토자 등록'**
  String get admReviewerAdd;

  /// QA 검토자 수정 대화상자 제목
  ///
  /// In ko, this message translates to:
  /// **'검토자 수정 — {name}'**
  String admReviewerEdit(String name);

  /// QA 검토자 입력 칸 · 표 칸
  ///
  /// In ko, this message translates to:
  /// **'동시 배정 한도'**
  String get admMaxOpen;

  /// QA 검토자 입력 칸
  ///
  /// In ko, this message translates to:
  /// **'전문성(보고서 유형=등급)'**
  String get admExpertiseField;

  /// QA 검토자 입력 칸
  ///
  /// In ko, this message translates to:
  /// **'자격(쉼표)'**
  String get admQualificationsField;

  /// QA 검토자 화면 제목
  ///
  /// In ko, this message translates to:
  /// **'QA 검토자'**
  String get admQaReviewersTitle;

  /// QA 검토자 표 제목
  ///
  /// In ko, this message translates to:
  /// **'검토자 목록'**
  String get admReviewerList;

  /// QA 검토자 표 칸
  ///
  /// In ko, this message translates to:
  /// **'단계'**
  String get admStep;

  /// QA 검토자 표 칸
  ///
  /// In ko, this message translates to:
  /// **'진행 중 배정'**
  String get admOpenAssignments;

  /// QA 검토자 표 칸
  ///
  /// In ko, this message translates to:
  /// **'전문성'**
  String get admExpertise;

  /// QA 검토자 표 칸
  ///
  /// In ko, this message translates to:
  /// **'자격'**
  String get admQualifications;

  /// 요율 종류 STD_LABOR
  ///
  /// In ko, this message translates to:
  /// **'표준 노임 일 단가'**
  String get admRateStdLabor;

  /// 요율 종류 OVERHEAD_PCT
  ///
  /// In ko, this message translates to:
  /// **'제경비율'**
  String get admRateOverheadPct;

  /// 요율 종류 TECHFEE_PCT
  ///
  /// In ko, this message translates to:
  /// **'기술료율'**
  String get admRateTechfeePct;

  /// 요율 종류 EQUIP_DAILY
  ///
  /// In ko, this message translates to:
  /// **'장비 손료(일)'**
  String get admRateEquipDaily;

  /// 요율 초안 등록 대화상자 제목
  ///
  /// In ko, this message translates to:
  /// **'초안 등록 (ADMIN) — {kind}'**
  String admRateRegisterTitle(String kind);

  /// 요율 입력 칸 — 기술자 등급
  ///
  /// In ko, this message translates to:
  /// **'등급'**
  String get admGrade;

  /// 요율 입력 칸 — 비율 값
  ///
  /// In ko, this message translates to:
  /// **'값(비율, 예 1.1 = 110%)'**
  String get admValuePct;

  /// 요율 입력 칸 — 원화 값
  ///
  /// In ko, this message translates to:
  /// **'값(원)'**
  String get admValueWon;

  /// 요율 입력 칸 — 시행일
  ///
  /// In ko, this message translates to:
  /// **'시행일'**
  String get admValidFrom;

  /// 요율 입력 칸 — 종료일
  ///
  /// In ko, this message translates to:
  /// **'종료일(없으면 비움)'**
  String get admValidToOptional;

  /// 요율 입력 칸 · 표 칸 — 근거
  ///
  /// In ko, this message translates to:
  /// **'근거'**
  String get admSourceRef;

  /// 요율 근거 입력 칸 처음 값
  ///
  /// In ko, this message translates to:
  /// **'⚠️ 예시 — '**
  String get admSourceRefInitial;

  /// 요율 초안 등록 대화상자 버튼
  ///
  /// In ko, this message translates to:
  /// **'등록'**
  String get admRegister;

  /// 요율 초안 등록 성공 알림
  ///
  /// In ko, this message translates to:
  /// **'초안 등록 {keyCode}'**
  String admRateRegistered(String keyCode);

  /// 표준 노임 단가 화면 제목 · 권한 안내 대상
  ///
  /// In ko, this message translates to:
  /// **'표준 노임 단가'**
  String get admLaborRatesTitle;

  /// 요율 종류 선택
  ///
  /// In ko, this message translates to:
  /// **'요율 종류'**
  String get admRateKind;

  /// 요율 초안 등록 버튼
  ///
  /// In ko, this message translates to:
  /// **'초안 등록'**
  String get admRateRegisterButton;

  /// 표준 노임 단가 안내 띠
  ///
  /// In ko, this message translates to:
  /// **'초안(ADMIN) → 승인(EXEC, 등록자 본인 불가 — 4-eyes). 승인된 단가만 원가 계산에 쓰입니다.'**
  String get admRateBanner;

  /// 요율 표 제목
  ///
  /// In ko, this message translates to:
  /// **'{kind} 목록'**
  String admRateList(String kind);

  /// 요율 표 칸 · 입력 칸 — 값
  ///
  /// In ko, this message translates to:
  /// **'값'**
  String get admValue;

  /// 요율 표 칸 — 기간
  ///
  /// In ko, this message translates to:
  /// **'기간'**
  String get admPeriod;

  /// 요율 표 칸 — 상태
  ///
  /// In ko, this message translates to:
  /// **'상태'**
  String get admStatus;

  /// 요율 상태 표시 — 시행 중
  ///
  /// In ko, this message translates to:
  /// **'시행 중'**
  String get admInEffect;

  /// 요율 표 칸 — 등록자
  ///
  /// In ko, this message translates to:
  /// **'등록'**
  String get admRegisteredBy;

  /// 요율 표 칸 — 승인자
  ///
  /// In ko, this message translates to:
  /// **'승인'**
  String get admApprovedBy;

  /// 요율 표 칸
  ///
  /// In ko, this message translates to:
  /// **'반려 사유'**
  String get admRejectReason;

  /// 요율 자기 승인 금지 안내
  ///
  /// In ko, this message translates to:
  /// **'등록자는 승인할 수 없습니다(4-eyes)'**
  String get admSelfApprovalBlocked;

  /// 요율 승인 버튼
  ///
  /// In ko, this message translates to:
  /// **'승인'**
  String get admApprove;

  /// 요율 승인 성공 알림
  ///
  /// In ko, this message translates to:
  /// **'승인'**
  String get admApproved;

  /// 요율 반려 버튼 · 대화상자 제목 · 대화상자 버튼
  ///
  /// In ko, this message translates to:
  /// **'반려'**
  String get admReject;

  /// 요율 반려 성공 알림
  ///
  /// In ko, this message translates to:
  /// **'반려'**
  String get admRejected;

  /// 반려 사유 입력 칸
  ///
  /// In ko, this message translates to:
  /// **'사유'**
  String get admReason;

  /// 요율 초안 수정 대화상자 제목
  ///
  /// In ko, this message translates to:
  /// **'초안 수정'**
  String get admEditDraft;

  /// 요율 종료 대화상자 제목
  ///
  /// In ko, this message translates to:
  /// **'종료(retire)'**
  String get admRetireTitle;

  /// 요율 종료 입력 칸
  ///
  /// In ko, this message translates to:
  /// **'종료일'**
  String get admValidTo;

  /// 요율 종료 버튼 · 대화상자 버튼
  ///
  /// In ko, this message translates to:
  /// **'종료'**
  String get admRetire;

  /// 요율 종료 성공 알림
  ///
  /// In ko, this message translates to:
  /// **'종료일 설정'**
  String get admRetireDone;

  /// sal 입력 칸 · 표 칸 — 메모
  ///
  /// In ko, this message translates to:
  /// **'메모'**
  String get salNote;

  /// sal 대화상자 버튼 — 추가
  ///
  /// In ko, this message translates to:
  /// **'추가'**
  String get salAdd;

  /// sal 표 동작 — 삭제
  ///
  /// In ko, this message translates to:
  /// **'삭제'**
  String get salDelete;

  /// sal 대화상자 버튼 — 등록
  ///
  /// In ko, this message translates to:
  /// **'등록'**
  String get salRegister;

  /// sal 견적 할인 반려 버튼
  ///
  /// In ko, this message translates to:
  /// **'반려'**
  String get salReject;

  /// sal 계산 버튼
  ///
  /// In ko, this message translates to:
  /// **'계산'**
  String get salCalc;

  /// sal 단계 이동 대화상자 버튼
  ///
  /// In ko, this message translates to:
  /// **'이동'**
  String get salMove;

  /// sal 할인 반려 의견 칸
  ///
  /// In ko, this message translates to:
  /// **'의견'**
  String get salComment;

  /// sal 표 칸 · 입력 칸 — 제목
  ///
  /// In ko, this message translates to:
  /// **'제목'**
  String get salTitle;

  /// sal 표 칸 — 번호
  ///
  /// In ko, this message translates to:
  /// **'번호'**
  String get salNo;

  /// sal 표 칸 — 상태
  ///
  /// In ko, this message translates to:
  /// **'상태'**
  String get salStatus;

  /// sal 표 칸 — 영업 단계
  ///
  /// In ko, this message translates to:
  /// **'단계'**
  String get salStage;

  /// sal 표 칸 — 구분
  ///
  /// In ko, this message translates to:
  /// **'구분'**
  String get salKind;

  /// sal 표 칸 — 금액
  ///
  /// In ko, this message translates to:
  /// **'금액'**
  String get salAmount;

  /// sal 표 칸 — 기간
  ///
  /// In ko, this message translates to:
  /// **'기간'**
  String get salPeriod;

  /// sal 수집 · 실행 기록 표 칸 — 구간
  ///
  /// In ko, this message translates to:
  /// **'구간'**
  String get salRange;

  /// sal 수집 · 실행 기록 표 칸 — 시작 시각
  ///
  /// In ko, this message translates to:
  /// **'시작'**
  String get salStartedAt;

  /// sal 수집 이력 표 칸 — 결과
  ///
  /// In ko, this message translates to:
  /// **'결과'**
  String get salResult;

  /// sal 수집 이력 결과 — 성공
  ///
  /// In ko, this message translates to:
  /// **'성공'**
  String get salResultOk;

  /// sal 수집 이력 결과 — 실패
  ///
  /// In ko, this message translates to:
  /// **'실패'**
  String get salResultFail;

  /// sal 수집 이력 결과 — 진행 중
  ///
  /// In ko, this message translates to:
  /// **'진행'**
  String get salResultRunning;

  /// sal 수집 이력 표 칸 — 받은 건수
  ///
  /// In ko, this message translates to:
  /// **'받음'**
  String get salFetched;

  /// sal 수집 이력 표 칸 — 신규 건수
  ///
  /// In ko, this message translates to:
  /// **'신규'**
  String get salInserted;

  /// sal 수집 이력 표 칸 — 오류
  ///
  /// In ko, this message translates to:
  /// **'오류'**
  String get salError;

  /// sal 자동 등록 상태 — 켜짐
  ///
  /// In ko, this message translates to:
  /// **'켜짐'**
  String get salOn;

  /// sal 자동 등록 상태 — 꺼짐
  ///
  /// In ko, this message translates to:
  /// **'꺼짐'**
  String get salOff;

  /// sal 개월 수 표시
  ///
  /// In ko, this message translates to:
  /// **'{months}개월'**
  String salMonths(String months);

  /// sal 일 수 표시
  ///
  /// In ko, this message translates to:
  /// **'{days}일'**
  String salDays(String days);

  /// sal 건수 표시
  ///
  /// In ko, this message translates to:
  /// **'{count}건'**
  String salCount(String count);

  /// sal 대가 산정 · 견적 버전 — 기준일
  ///
  /// In ko, this message translates to:
  /// **'기준일'**
  String get salAsOfDate;

  /// sal 위반 표 칸 — HARD/SOFT 강도
  ///
  /// In ko, this message translates to:
  /// **'강도'**
  String get salColSeverity;

  /// sal 위반 표 칸 — 규칙
  ///
  /// In ko, this message translates to:
  /// **'규칙'**
  String get salColRule;

  /// sal 위반 표 칸 — 직원
  ///
  /// In ko, this message translates to:
  /// **'직원'**
  String get salColEmployee;

  /// sal 표 칸 — 등급
  ///
  /// In ko, this message translates to:
  /// **'등급'**
  String get salColGrade;

  /// sal 위반 표 칸 — 사유
  ///
  /// In ko, this message translates to:
  /// **'사유'**
  String get salColReason;

  /// 제안 기술자 역할 RESPONSIBLE
  ///
  /// In ko, this message translates to:
  /// **'책임기술자'**
  String get salRoleResponsible;

  /// 제안 기술자 역할 PARTICIPANT
  ///
  /// In ko, this message translates to:
  /// **'참여기술자'**
  String get salRoleParticipant;

  /// SAL 대가 등급 SPECIAL
  ///
  /// In ko, this message translates to:
  /// **'특급'**
  String get salGradeSpecial;

  /// SAL 대가 등급 ADVANCED
  ///
  /// In ko, this message translates to:
  /// **'고급'**
  String get salGradeAdvanced;

  /// SAL 대가 등급 INTERMEDIATE
  ///
  /// In ko, this message translates to:
  /// **'중급'**
  String get salGradeIntermediate;

  /// SAL 대가 등급 BEGINNER
  ///
  /// In ko, this message translates to:
  /// **'초급'**
  String get salGradeBeginner;

  /// HRQ 기술자 등급 MASTER(planned_engineers 표)
  ///
  /// In ko, this message translates to:
  /// **'특급(MASTER)'**
  String get salHrqGradeMaster;

  /// HRQ 기술자 등급 SENIOR
  ///
  /// In ko, this message translates to:
  /// **'고급(SENIOR)'**
  String get salHrqGradeSenior;

  /// HRQ 기술자 등급 INTER
  ///
  /// In ko, this message translates to:
  /// **'중급(INTER)'**
  String get salHrqGradeInter;

  /// HRQ 기술자 등급 JUNIOR
  ///
  /// In ko, this message translates to:
  /// **'초급(JUNIOR)'**
  String get salHrqGradeJunior;

  /// 계약 상태 DRAFT
  ///
  /// In ko, this message translates to:
  /// **'작성'**
  String get salCtStatusDraft;

  /// 계약 상태 PENDING
  ///
  /// In ko, this message translates to:
  /// **'고객 서명 대기'**
  String get salCtStatusPending;

  /// 계약 상태 APPROVED
  ///
  /// In ko, this message translates to:
  /// **'서명 완료'**
  String get salCtStatusApproved;

  /// 계약 상태 ACTIVE
  ///
  /// In ko, this message translates to:
  /// **'수행 중'**
  String get salCtStatusActive;

  /// 계약 상태 COMPLETED
  ///
  /// In ko, this message translates to:
  /// **'완료'**
  String get salCtStatusCompleted;

  /// 계약 상태 TERMINATED
  ///
  /// In ko, this message translates to:
  /// **'해지'**
  String get salCtStatusTerminated;

  /// HRQ 투입 규칙 R-RESIGNED
  ///
  /// In ko, this message translates to:
  /// **'퇴사(예정)'**
  String get salFeasResigned;

  /// HRQ 투입 규칙 R-LOAD-150
  ///
  /// In ko, this message translates to:
  /// **'투입률 150% 초과'**
  String get salFeasLoad150;

  /// HRQ 투입 규칙 R-LOAD-100
  ///
  /// In ko, this message translates to:
  /// **'투입률 100% 초과'**
  String get salFeasLoad100;

  /// HRQ 투입 규칙 R-CAPACITY
  ///
  /// In ko, this message translates to:
  /// **'등급별 여력 부족'**
  String get salFeasCapacity;

  /// HRQ 투입 규칙 R-GRADE
  ///
  /// In ko, this message translates to:
  /// **'HRQ 등급이 제안 등급보다 낮음'**
  String get salFeasGrade;

  /// HRQ 투입 규칙 R-INPUT
  ///
  /// In ko, this message translates to:
  /// **'입력 오류'**
  String get salFeasInput;

  /// HRQ 투입 규칙 R-CONC… (code = 규칙 코드)
  ///
  /// In ko, this message translates to:
  /// **'동시 수행 한도({code})'**
  String salFeasConc(String code);

  /// 서명 409 SAL-409-003 대화상자 제목
  ///
  /// In ko, this message translates to:
  /// **'서명 차단 — 기술자 투입 불가(HARD 위반)'**
  String get salSignBlockHard;

  /// 서명 409 SAL-409-020 대화상자 제목
  ///
  /// In ko, this message translates to:
  /// **'서명 차단 — 등급별 투입 여력 부족'**
  String get salSignBlockCapacity;

  /// 서명 409 그 밖 코드 대화상자 제목
  ///
  /// In ko, this message translates to:
  /// **'서명 차단'**
  String get salSignBlock;

  /// 제안 기술자 기간 칸 — 날짜가 없을 때
  ///
  /// In ko, this message translates to:
  /// **'계약 기간'**
  String get salPeContractPeriod;

  /// 위반 표 빈 상태
  ///
  /// In ko, this message translates to:
  /// **'위반 없음'**
  String get salViolNone;

  /// 서명 409 대화상자 — 차단 사유 소제목
  ///
  /// In ko, this message translates to:
  /// **'차단 사유'**
  String get salViolBlockReasons;

  /// 서명 409 대화상자 — 경고 소제목
  ///
  /// In ko, this message translates to:
  /// **'경고(SOFT — 서명은 막지 않음)'**
  String get salViolSoftWarnings;

  /// 서명 409 대화상자 — 안내
  ///
  /// In ko, this message translates to:
  /// **'제안 기술자 · 기간을 고치거나 HRQ 투입 계획을 조정한 뒤 다시 서명하세요. 계약 · 프로젝트는 만들어지지 않았습니다.'**
  String get salViolHint;

  /// 제안 기술자 추가 — 후보 없음 알림
  ///
  /// In ko, this message translates to:
  /// **'지명 후보가 없습니다(HRQ 재직 · 등급 있는 기술자)'**
  String get salPeNoCandidates;

  /// 제안 기술자 추가 대화상자 제목
  ///
  /// In ko, this message translates to:
  /// **'제안 기술자 추가'**
  String get salPeAddTitle;

  /// 제안 기술자 — 기술자 칸
  ///
  /// In ko, this message translates to:
  /// **'기술자'**
  String get salPeEngineer;

  /// 제안 기술자 — 역할 칸
  ///
  /// In ko, this message translates to:
  /// **'역할'**
  String get salPeRole;

  /// 제안 기술자 — 제안 등급 칸
  ///
  /// In ko, this message translates to:
  /// **'제안 등급'**
  String get salPeProposedGrade;

  /// 제안 등급 선택 — HRQ 등급 그대로
  ///
  /// In ko, this message translates to:
  /// **'(HRQ 등급과 같게)'**
  String get salPeGradeSameAsHrq;

  /// 제안 기술자 — 투입률 입력 칸
  ///
  /// In ko, this message translates to:
  /// **'투입률(%)'**
  String get salPeRatioPct;

  /// 투입률 입력 안내
  ///
  /// In ko, this message translates to:
  /// **'0 초과 150 이하'**
  String get salPeRatioHint;

  /// 제안 기술자 — 투입 시작 칸
  ///
  /// In ko, this message translates to:
  /// **'투입 시작(비우면 계약 기간)'**
  String get salPeFromDate;

  /// 제안 기술자 — 투입 끝 칸
  ///
  /// In ko, this message translates to:
  /// **'투입 끝'**
  String get salPeToDate;

  /// 제안 기술자 추가 대화상자 안내
  ///
  /// In ko, this message translates to:
  /// **'서명 때 HRQ 가 퇴사 · 동시 수행 한도 · 투입률(100% 경고 · 150% 차단)을 검사합니다.'**
  String get salPeAddNote;

  /// 제안 기술자 저장 알림
  ///
  /// In ko, this message translates to:
  /// **'제안 기술자 {count}명 저장'**
  String salPeSaved(String count);

  /// 제안 기술자 삭제 알림
  ///
  /// In ko, this message translates to:
  /// **'{name} 제외'**
  String salPeRemoved(String name);

  /// 충돌 미리보기 대화상자 제목
  ///
  /// In ko, this message translates to:
  /// **'충돌 미리보기 — 계약 기간'**
  String get salPeCheckTitle;

  /// 충돌 미리보기 — 시작일 칸
  ///
  /// In ko, this message translates to:
  /// **'시작'**
  String get salPeCheckFrom;

  /// 충돌 미리보기 — 끝 날짜 칸
  ///
  /// In ko, this message translates to:
  /// **'끝'**
  String get salPeCheckTo;

  /// 충돌 미리보기 대화상자 버튼
  ///
  /// In ko, this message translates to:
  /// **'검사'**
  String get salPeCheckSubmit;

  /// 충돌 미리보기 대화상자 안내
  ///
  /// In ko, this message translates to:
  /// **'저장하지 않습니다. 견적 인건비(등급별 인·일)와 제안 기술자로 HRQ 판정을 미리 봅니다.'**
  String get salPeCheckNote;

  /// 충돌 미리보기 결과 알림 — 차단
  ///
  /// In ko, this message translates to:
  /// **'지금 서명하면 막힙니다({code})'**
  String salPeWouldBlock(String code);

  /// 충돌 미리보기 결과 알림 — 가능
  ///
  /// In ko, this message translates to:
  /// **'서명 가능'**
  String get salPeSignable;

  /// 제안 기술자 칸 제목
  ///
  /// In ko, this message translates to:
  /// **'제안 기술자 (BR-SAL-011)'**
  String get salPeSectionTitle;

  /// 제안 기술자 잠김 배지
  ///
  /// In ko, this message translates to:
  /// **'잠김(계약 완료 · 실주 · 중단)'**
  String get salPeLocked;

  /// 충돌 미리보기 버튼
  ///
  /// In ko, this message translates to:
  /// **'충돌 미리보기'**
  String get salPeCheckButton;

  /// 기술자 추가 버튼
  ///
  /// In ko, this message translates to:
  /// **'기술자 추가'**
  String get salPeAddButton;

  /// 제안 기술자 표 빈 상태
  ///
  /// In ko, this message translates to:
  /// **'제안 기술자 없음 — 서명 때 등급별 여력만 검사합니다'**
  String get salPeEmpty;

  /// 제안 기술자 표 칸 — 투입률
  ///
  /// In ko, this message translates to:
  /// **'투입률'**
  String get salPeRatio;

  /// 충돌 미리보기 결과 띠 — 차단
  ///
  /// In ko, this message translates to:
  /// **'지금 서명하면 막힙니다 — {code} ({from} ~ {to})'**
  String salPePreviewBlocked(String code, String from, String to);

  /// 충돌 미리보기 결과 띠 — 가능
  ///
  /// In ko, this message translates to:
  /// **'서명 가능 — HARD 0건, 경고 {warnings}건 ({from} ~ {to})'**
  String salPePreviewOk(String warnings, String from, String to);

  /// 계약 등록 대화상자 제목
  ///
  /// In ko, this message translates to:
  /// **'계약 등록 — 견적 {estimateNo} v{versionNo}'**
  String salCtCreateTitle(String estimateNo, String versionNo);

  /// 계약 등록 — 계약명 칸
  ///
  /// In ko, this message translates to:
  /// **'계약명'**
  String get salCtTitle;

  /// 계약 등록 — 계약 방법 칸
  ///
  /// In ko, this message translates to:
  /// **'계약 방법'**
  String get salCtMethod;

  /// 계약 방법 PRIVATE_SECTOR
  ///
  /// In ko, this message translates to:
  /// **'민간 계약'**
  String get salCtMethodPrivate;

  /// 계약 방법 COMPETITIVE
  ///
  /// In ko, this message translates to:
  /// **'경쟁 입찰'**
  String get salCtMethodCompetitive;

  /// 계약 방법 PRIVATE_NEGOTIATED
  ///
  /// In ko, this message translates to:
  /// **'수의계약'**
  String get salCtMethodNegotiated;

  /// 계약 방법 OVERSEAS
  ///
  /// In ko, this message translates to:
  /// **'해외'**
  String get salCtMethodOverseas;

  /// 계약 등록 — 수의계약 사유 코드 칸
  ///
  /// In ko, this message translates to:
  /// **'수의계약 사유 코드'**
  String get salCtNegotiatedReason;

  /// 계약 등록 — 계약 금액 칸
  ///
  /// In ko, this message translates to:
  /// **'계약 금액(원)'**
  String get salCtAmountWon;

  /// 계약 등록 — 계약일 칸
  ///
  /// In ko, this message translates to:
  /// **'계약일'**
  String get salCtSignDate;

  /// 계약 등록 — 시작일 칸
  ///
  /// In ko, this message translates to:
  /// **'시작일'**
  String get salCtStartDate;

  /// 계약 등록 · 실적증명서 표 — 종료일
  ///
  /// In ko, this message translates to:
  /// **'종료일'**
  String get salCtEndDate;

  /// 계약 등록 알림
  ///
  /// In ko, this message translates to:
  /// **'계약 {contractNo} 등록'**
  String salCtCreated(String contractNo);

  /// 계약 서명 알림
  ///
  /// In ko, this message translates to:
  /// **'서명 기록 — 프로젝트 {projectNo}'**
  String salCtSigned(String projectNo);

  /// 계약 서명 알림 — HRQ 경고 있음
  ///
  /// In ko, this message translates to:
  /// **'서명 기록 — 프로젝트 {projectNo} · HRQ 경고 {count}건'**
  String salCtSignedWarn(String projectNo, String count);

  /// 계약 칸 제목
  ///
  /// In ko, this message translates to:
  /// **'계약'**
  String get salCtSection;

  /// 계약 등록 버튼
  ///
  /// In ko, this message translates to:
  /// **'계약 등록'**
  String get salCtCreateButton;

  /// 계약 표 빈 상태(WON)
  ///
  /// In ko, this message translates to:
  /// **'계약 없음'**
  String get salCtEmpty;

  /// 계약 표 빈 상태(WON 전)
  ///
  /// In ko, this message translates to:
  /// **'수주(WON) 뒤 계약을 등록합니다'**
  String get salCtEmptyNotWon;

  /// 사내 결재 알림
  ///
  /// In ko, this message translates to:
  /// **'사내 결재 — 고객 서명 대기'**
  String get salCtApproved;

  /// 사내 결재 버튼
  ///
  /// In ko, this message translates to:
  /// **'사내 결재'**
  String get salCtApproveButton;

  /// 서명 기록 버튼
  ///
  /// In ko, this message translates to:
  /// **'서명 기록'**
  String get salCtSignButton;

  /// 계약 표 칸 — 계약번호
  ///
  /// In ko, this message translates to:
  /// **'계약번호'**
  String get salCtNo;

  /// 계약 표 칸 — 금액
  ///
  /// In ko, this message translates to:
  /// **'금액(KRW)'**
  String get salCtAmountKrw;

  /// 계약 표 칸 — 프로젝트
  ///
  /// In ko, this message translates to:
  /// **'프로젝트'**
  String get salCtProject;

  /// 단계 이동 — 실주 사유 칸
  ///
  /// In ko, this message translates to:
  /// **'실주 사유'**
  String get salLostReason;

  /// 파이프라인 보드 필터 칩
  ///
  /// In ko, this message translates to:
  /// **'점검 도래 자동 등록만 ({count})'**
  String salBoardAutoOnly(String count);

  /// 파이프라인 보드 카드 — 예상 금액 · 확률
  ///
  /// In ko, this message translates to:
  /// **'{amount}원 · {probability}%'**
  String salBoardCardAmount(String amount, String probability);

  /// 파이프라인 보드 카드 배지
  ///
  /// In ko, this message translates to:
  /// **'기준 변경'**
  String get salBoardCriteriaChanged;

  /// 공고 수집 — 검색 칸
  ///
  /// In ko, this message translates to:
  /// **'서버 검색(제목 · 기관)'**
  String get salNoticeSearch;

  /// 지금 수집 결과 알림 — 성공
  ///
  /// In ko, this message translates to:
  /// **'수집 {from}~{to}: {fetched}건 · 신규 {inserted}'**
  String salCollectDone(
    String from,
    String to,
    String fetched,
    String inserted,
  );

  /// 지금 수집 결과 알림 — 실패
  ///
  /// In ko, this message translates to:
  /// **'수집 실패: {error}'**
  String salCollectFailed(String error);

  /// 지금 수집 버튼
  ///
  /// In ko, this message translates to:
  /// **'지금 수집'**
  String get salCollectNow;

  /// 공고 표 제목
  ///
  /// In ko, this message translates to:
  /// **'수집된 공고'**
  String get salNoticesTitle;

  /// 공고 표 칸 — 공고번호
  ///
  /// In ko, this message translates to:
  /// **'공고번호'**
  String get salNoticeNo;

  /// 공고 표 칸 — 공고 · 수요기관
  ///
  /// In ko, this message translates to:
  /// **'공고 · 수요기관'**
  String get salNoticeOrgs;

  /// 공고 표 칸 — 추정가격
  ///
  /// In ko, this message translates to:
  /// **'추정가격'**
  String get salEstPrice;

  /// 공고 표 칸 — 마감
  ///
  /// In ko, this message translates to:
  /// **'마감'**
  String get salNoticeCloseAt;

  /// 공고 표 칸 — 적합 점수
  ///
  /// In ko, this message translates to:
  /// **'적합'**
  String get salNoticeFit;

  /// 공고 → 기회 만들기 알림
  ///
  /// In ko, this message translates to:
  /// **'영업기회 {oppNo} 생성(리드)'**
  String salOppCreatedLead(String oppNo);

  /// 공고 표 동작 — 기회 만들기
  ///
  /// In ko, this message translates to:
  /// **'기회 만들기'**
  String get salOppCreateButton;

  /// 수집 이력 표 제목
  ///
  /// In ko, this message translates to:
  /// **'수집 이력(나라장터)'**
  String get salCollectLogTitle;

  /// 시뮬레이션 — 영업기회 선택
  ///
  /// In ko, this message translates to:
  /// **'영업기회'**
  String get salOpp;

  /// 적격심사 시뮬레이션 탭 · 대화상자 제목
  ///
  /// In ko, this message translates to:
  /// **'적격심사 시뮬레이션'**
  String get salSimTitle;

  /// 시뮬레이션 — 공고일 칸
  ///
  /// In ko, this message translates to:
  /// **'공고일'**
  String get salSimNoticeDate;

  /// 시뮬레이션 — 추정가격 칸
  ///
  /// In ko, this message translates to:
  /// **'추정가격(원, 비우면 공고값)'**
  String get salSimEstPrice;

  /// 시뮬레이션 — 투찰률 목록 칸
  ///
  /// In ko, this message translates to:
  /// **'투찰률 목록(%, 쉼표)'**
  String get salSimBidRates;

  /// 시뮬레이션 — 보유 기술자 칸
  ///
  /// In ko, this message translates to:
  /// **'보유 기술자(명)'**
  String get salSimEngQualified;

  /// 시뮬레이션 — 요구 기술자 칸
  ///
  /// In ko, this message translates to:
  /// **'요구 기술자(명)'**
  String get salSimEngRequired;

  /// 시뮬레이션 — 신용 등급 칸
  ///
  /// In ko, this message translates to:
  /// **'신용 등급'**
  String get salSimCreditGrade;

  /// 시뮬레이션 — 장애인 표준사업장 칸
  ///
  /// In ko, this message translates to:
  /// **'장애인 표준사업장'**
  String get salSimDisabledWorkplace;

  /// 시뮬레이션 계산 알림
  ///
  /// In ko, this message translates to:
  /// **'계산 — 추천 투찰률 {rate}'**
  String salSimDone(String rate);

  /// 시뮬레이션 KPI — 기준
  ///
  /// In ko, this message translates to:
  /// **'기준'**
  String get salSimCriteria;

  /// 시뮬레이션 KPI — 통과 점수
  ///
  /// In ko, this message translates to:
  /// **'통과 점수'**
  String get salSimPassScore;

  /// 시뮬레이션 KPI — 하한율
  ///
  /// In ko, this message translates to:
  /// **'하한율'**
  String get salSimLowerLimit;

  /// 시뮬레이션 KPI — 수행능력 합계
  ///
  /// In ko, this message translates to:
  /// **'수행능력 합계'**
  String get salSimCapabilityTotal;

  /// 시뮬레이션 KPI — 추천 투찰률
  ///
  /// In ko, this message translates to:
  /// **'추천 투찰률'**
  String get salSimRecommendedRate;

  /// 시뮬레이션 표 제목 — 수행능력 항목
  ///
  /// In ko, this message translates to:
  /// **'수행능력 항목'**
  String get salSimCapabilityItems;

  /// 수행능력 표 칸 — 항목
  ///
  /// In ko, this message translates to:
  /// **'항목'**
  String get salSimItem;

  /// 수행능력 표 칸 — 입력값
  ///
  /// In ko, this message translates to:
  /// **'입력값'**
  String get salSimInput;

  /// 수행능력 표 칸 — 비율
  ///
  /// In ko, this message translates to:
  /// **'비율'**
  String get salSimRatio;

  /// 수행능력 표 칸 — 점수 / 배점
  ///
  /// In ko, this message translates to:
  /// **'점수 / 배점'**
  String get salSimScoreMax;

  /// 시뮬레이션 표 제목 — 투찰률 시나리오
  ///
  /// In ko, this message translates to:
  /// **'투찰률 시나리오'**
  String get salSimScenarios;

  /// 시나리오 표 칸 — 투찰률
  ///
  /// In ko, this message translates to:
  /// **'투찰률'**
  String get salSimBidRate;

  /// 시나리오 표 칸 — 가격 점수
  ///
  /// In ko, this message translates to:
  /// **'가격 점수'**
  String get salSimPriceScore;

  /// 시나리오 표 칸 — 총점
  ///
  /// In ko, this message translates to:
  /// **'총점'**
  String get salSimTotal;

  /// 시나리오 · 자동 등록 표 칸 — 판정
  ///
  /// In ko, this message translates to:
  /// **'판정'**
  String get salSimVerdict;

  /// 시나리오 판정 — 하한 미달
  ///
  /// In ko, this message translates to:
  /// **'하한 미달'**
  String get salSimBelowLower;

  /// 시나리오 판정 — 통과
  ///
  /// In ko, this message translates to:
  /// **'통과'**
  String get salSimPass;

  /// 시나리오 판정 — 미달
  ///
  /// In ko, this message translates to:
  /// **'미달'**
  String get salSimFail;

  /// 시뮬레이션 표 제목 — 실적증명서
  ///
  /// In ko, this message translates to:
  /// **'실적증명서(performance_record)'**
  String get salSimPerfRecords;

  /// 실적증명서 표 칸 — 증명서
  ///
  /// In ko, this message translates to:
  /// **'증명서'**
  String get salSimCert;

  /// 실적증명서 표 칸 — 지분
  ///
  /// In ko, this message translates to:
  /// **'지분'**
  String get salSimJointShare;

  /// 실적증명서 표 칸 — 인정 금액
  ///
  /// In ko, this message translates to:
  /// **'인정 금액'**
  String get salSimCredited;

  /// 영업 파이프라인 화면 제목
  ///
  /// In ko, this message translates to:
  /// **'영업 파이프라인 · 공고'**
  String get salPipelineTitle;

  /// 영업 파이프라인 탭 — 보드
  ///
  /// In ko, this message translates to:
  /// **'파이프라인 보드'**
  String get salTabBoard;

  /// 영업 파이프라인 탭 — 공고 수집
  ///
  /// In ko, this message translates to:
  /// **'공고 수집'**
  String get salTabNotices;

  /// 대가 산정 — 연면적 칸
  ///
  /// In ko, this message translates to:
  /// **'연면적(m2)'**
  String get salFeeGrossArea;

  /// 대가 산정 — 구조 칸
  ///
  /// In ko, this message translates to:
  /// **'구조'**
  String get salFeeStructure;

  /// 대가 산정 — 지상 층수 칸
  ///
  /// In ko, this message translates to:
  /// **'지상 층수'**
  String get salFeeFloors;

  /// 대가 산정 — 지하 층수 칸
  ///
  /// In ko, this message translates to:
  /// **'지하 층수'**
  String get salFeeBasementFloors;

  /// 대가 산정 — 준공 연도 칸
  ///
  /// In ko, this message translates to:
  /// **'준공 연도'**
  String get salFeeCompletionYear;

  /// 대가 산정 — 사용 중 칸
  ///
  /// In ko, this message translates to:
  /// **'사용 중'**
  String get salFeeInUse;

  /// 대가 산정 — 출장 횟수 칸
  ///
  /// In ko, this message translates to:
  /// **'출장(회)'**
  String get salFeeTravelQty;

  /// 대가 산정 — 할인율 칸
  ///
  /// In ko, this message translates to:
  /// **'할인율(%)'**
  String get salFeeDiscountPct;

  /// 대가 산정 — 제경비율 칸
  ///
  /// In ko, this message translates to:
  /// **'제경비율'**
  String get salFeeOverheadRate;

  /// 대가 산정 — 기술료율 칸
  ///
  /// In ko, this message translates to:
  /// **'기술료율'**
  String get salFeeTechFeeRate;

  /// 산출내역 표 칸 — 작업
  ///
  /// In ko, this message translates to:
  /// **'작업'**
  String get salFeeWork;

  /// 산출내역 표 칸 — 인·일
  ///
  /// In ko, this message translates to:
  /// **'인·일'**
  String get salFeeManDays;

  /// 산출내역 표 칸 — 단가
  ///
  /// In ko, this message translates to:
  /// **'단가'**
  String get salFeeUnitPrice;

  /// 산출내역 표 칸 — 수량
  ///
  /// In ko, this message translates to:
  /// **'수량'**
  String get salFeeQuantity;

  /// 영업기회 등록 대화상자 제목 · 버튼
  ///
  /// In ko, this message translates to:
  /// **'영업기회 등록'**
  String get salOppCreateTitle;

  /// 영업기회 등록 — 고객 칸
  ///
  /// In ko, this message translates to:
  /// **'고객'**
  String get salClient;

  /// 영업기회 등록 — 고객 미정
  ///
  /// In ko, this message translates to:
  /// **'(미정)'**
  String get salUndecided;

  /// 영업기회 — 예상 금액
  ///
  /// In ko, this message translates to:
  /// **'예상 금액'**
  String get salExpectedAmount;

  /// 영업기회 등록 알림
  ///
  /// In ko, this message translates to:
  /// **'영업기회 {oppNo} 등록'**
  String salOppCreated(String oppNo);

  /// 견적 버전 만들기 대화상자 제목 · 버튼
  ///
  /// In ko, this message translates to:
  /// **'견적 버전 만들기'**
  String get salEstCreateVersion;

  /// 대가 산정 미리보기 대화상자 제목 · 버튼
  ///
  /// In ko, this message translates to:
  /// **'대가 산정 미리보기'**
  String get salFeePreview;

  /// 견적 버전 만들기 대화상자 버튼
  ///
  /// In ko, this message translates to:
  /// **'견적 만들기'**
  String get salEstCreate;

  /// 견적 버전 생성 알림
  ///
  /// In ko, this message translates to:
  /// **'견적 {estimateNo} v{versionNo} — {status}'**
  String salEstCreated(String estimateNo, String versionNo, String status);

  /// 대가 산정 미리보기 알림
  ///
  /// In ko, this message translates to:
  /// **'용역비 {amount}원 ({ruleVersion})'**
  String salFeeResult(String amount, String ruleVersion);

  /// 영업기회 · 견적 화면 제목
  ///
  /// In ko, this message translates to:
  /// **'영업기회 · 견적'**
  String get salEstPageTitle;

  /// 영업기회 표 제목
  ///
  /// In ko, this message translates to:
  /// **'영업기회 (SAL opportunities)'**
  String get salOppSection;

  /// 영업기회 표 칸 — 출처
  ///
  /// In ko, this message translates to:
  /// **'출처'**
  String get salSource;

  /// 영업기회 표 칸 — 확률
  ///
  /// In ko, this message translates to:
  /// **'확률'**
  String get salProbability;

  /// 영업기회 표 칸 — 도래일
  ///
  /// In ko, this message translates to:
  /// **'도래'**
  String get salDue;

  /// 대가 산정 결과 칸 제목
  ///
  /// In ko, this message translates to:
  /// **'대가 산정 — {ruleVersion} ({legalBasis})'**
  String salFeeSectionTitle(String ruleVersion, String legalBasis);

  /// 대가 산정 KPI — 직접인건비
  ///
  /// In ko, this message translates to:
  /// **'직접인건비'**
  String get salFeeDirectLabor;

  /// 대가 산정 KPI — 직접경비
  ///
  /// In ko, this message translates to:
  /// **'직접경비'**
  String get salFeeDirectExpense;

  /// 대가 산정 KPI — 제경비
  ///
  /// In ko, this message translates to:
  /// **'제경비'**
  String get salFeeOverhead;

  /// 대가 산정 KPI — 기술료
  ///
  /// In ko, this message translates to:
  /// **'기술료'**
  String get salFeeTechFee;

  /// 대가 산정 KPI · 견적 표 — 할인 전 용역비
  ///
  /// In ko, this message translates to:
  /// **'용역비(할인 전)'**
  String get salFeeSubtotal;

  /// 견적 버전 표 제목
  ///
  /// In ko, this message translates to:
  /// **'견적 버전'**
  String get salEstVersions;

  /// 견적 버전 표 칸 — 버전
  ///
  /// In ko, this message translates to:
  /// **'버전'**
  String get salVersion;

  /// 견적 — 할인율
  ///
  /// In ko, this message translates to:
  /// **'할인율'**
  String get salDiscountRate;

  /// 견적 — 제시 금액
  ///
  /// In ko, this message translates to:
  /// **'제시 금액'**
  String get salOfferAmount;

  /// 견적 상세 칸 제목
  ///
  /// In ko, this message translates to:
  /// **'견적 {estimateNo} v{versionNo}'**
  String salEstTitle(String estimateNo, String versionNo);

  /// 견적 상세 KPI — 용역비
  ///
  /// In ko, this message translates to:
  /// **'용역비'**
  String get salFee;

  /// 견적 상세 KPI — 작성자 할인 한도
  ///
  /// In ko, this message translates to:
  /// **'작성자 할인 한도'**
  String get salAuthorDiscountLimit;

  /// 견적 상세 KPI — 유효기한
  ///
  /// In ko, this message translates to:
  /// **'유효기한'**
  String get salValidUntil;

  /// 견적 발행 버튼
  ///
  /// In ko, this message translates to:
  /// **'발행'**
  String get salEstIssue;

  /// 견적 발행 알림
  ///
  /// In ko, this message translates to:
  /// **'발행 → {status}'**
  String salEstIssued(String status);

  /// 할인 승인 버튼
  ///
  /// In ko, this message translates to:
  /// **'할인 승인'**
  String get salEstApproveDiscount;

  /// 할인 승인 알림
  ///
  /// In ko, this message translates to:
  /// **'할인 승인 → {status}'**
  String salEstDiscountApproved(String status);

  /// 할인 반려 대화상자 제목
  ///
  /// In ko, this message translates to:
  /// **'할인 반려'**
  String get salEstRejectDiscount;

  /// 할인 반려 알림
  ///
  /// In ko, this message translates to:
  /// **'반려 → {status}'**
  String salEstRejected(String status);

  /// 고객 송부 버튼 · 알림
  ///
  /// In ko, this message translates to:
  /// **'고객 송부'**
  String get salEstSend;

  /// 수락 기록 버튼 · 알림
  ///
  /// In ko, this message translates to:
  /// **'수락 기록'**
  String get salEstAccept;

  /// 거절 기록 버튼 · 알림
  ///
  /// In ko, this message translates to:
  /// **'거절 기록'**
  String get salEstDecline;

  /// 자동 등록 판정 CREATE · KPI · 표 칸
  ///
  /// In ko, this message translates to:
  /// **'등록'**
  String get salDueDecCreate;

  /// 자동 등록 판정 ENRICH · KPI
  ///
  /// In ko, this message translates to:
  /// **'근거 보강'**
  String get salDueDecEnrich;

  /// 자동 등록 판정 SKIP_TYPE
  ///
  /// In ko, this message translates to:
  /// **'대상 종류 아님'**
  String get salDueDecSkipType;

  /// 자동 등록 판정 SKIP_DUPLICATE
  ///
  /// In ko, this message translates to:
  /// **'이미 등록됨'**
  String get salDueDecSkipDuplicate;

  /// 자동 등록 판정 SKIP_CONTRACTED · KPI
  ///
  /// In ko, this message translates to:
  /// **'수주 진행 중'**
  String get salDueDecSkipContracted;

  /// 자동 등록 판정 SKIP_OPEN
  ///
  /// In ko, this message translates to:
  /// **'진행 중 기회 있음'**
  String get salDueDecSkipOpen;

  /// 자동 등록 구분 REPEAT
  ///
  /// In ko, this message translates to:
  /// **'재영업(자사 실적 있음)'**
  String get salDueRelRepeat;

  /// 자동 등록 구분 NEW
  ///
  /// In ko, this message translates to:
  /// **'신규'**
  String get salDueRelNew;

  /// 출처 배지 · 영업 파이프라인 탭
  ///
  /// In ko, this message translates to:
  /// **'점검 도래 자동 등록'**
  String get salDueAutoLead;

  /// 근거 보기 알림
  ///
  /// In ko, this message translates to:
  /// **'근거를 불러왔습니다'**
  String get salDueEvidenceLoaded;

  /// 근거 대화상자 제목
  ///
  /// In ko, this message translates to:
  /// **'점검 도래 자동 등록 근거'**
  String get salDueEvidenceTitle;

  /// 근거 — 점검 종류
  ///
  /// In ko, this message translates to:
  /// **'점검 종류'**
  String get salDueInspectionType;

  /// 근거 · 표 칸 — 도래일
  ///
  /// In ko, this message translates to:
  /// **'도래일'**
  String get salDueDate;

  /// 근거 — 등록 때 남은 날
  ///
  /// In ko, this message translates to:
  /// **'등록 때 남은 날'**
  String get salDueDaysLeftAtReg;

  /// 근거 — 마지막 점검일
  ///
  /// In ko, this message translates to:
  /// **'마지막 점검일'**
  String get salDueLastInspectedOn;

  /// 근거 — 마지막 점검 종류
  ///
  /// In ko, this message translates to:
  /// **'마지막 점검 종류'**
  String get salDueLastInspectionType;

  /// 근거 — 주기 기준일
  ///
  /// In ko, this message translates to:
  /// **'주기 기준일'**
  String get salDueBaseDate;

  /// 근거 — 기준일 출처
  ///
  /// In ko, this message translates to:
  /// **'기준일 출처'**
  String get salDueBasisFrom;

  /// 근거 — 기준일 출처 APPROVAL_DATE
  ///
  /// In ko, this message translates to:
  /// **'사용승인일(최초 점검)'**
  String get salDueBasisApproval;

  /// 근거 — 안전등급
  ///
  /// In ko, this message translates to:
  /// **'안전등급'**
  String get salDueSafetyGrade;

  /// 근거 — 안전등급 값(등급 · 판정일)
  ///
  /// In ko, this message translates to:
  /// **'{grade} ({date})'**
  String salDueGradeOn(String grade, String date);

  /// 근거 — 안전등급 없음
  ///
  /// In ko, this message translates to:
  /// **'미정'**
  String get salDueGradeUndecided;

  /// 근거 — 주기
  ///
  /// In ko, this message translates to:
  /// **'주기'**
  String get salDueCycle;

  /// 근거 — 법령 근거
  ///
  /// In ko, this message translates to:
  /// **'법령 근거'**
  String get salDueLegalRef;

  /// 근거 — 자사 수행 실적
  ///
  /// In ko, this message translates to:
  /// **'자사 수행 실적'**
  String get salDueAtomPerformed;

  /// 근거 — 자사 수행 실적 값
  ///
  /// In ko, this message translates to:
  /// **'{count}건 (마지막 {date})'**
  String salDueAtomPerformedValue(String count, String date);

  /// 근거 — 과거 계약
  ///
  /// In ko, this message translates to:
  /// **'과거 계약'**
  String get salDuePastContracts;

  /// 근거 · 설정 KPI — 미리보기 기간
  ///
  /// In ko, this message translates to:
  /// **'미리보기 기간'**
  String get salDueLookahead;

  /// 근거 — 등록 방식
  ///
  /// In ko, this message translates to:
  /// **'등록 방식'**
  String get salDueOrigin;

  /// 근거 — 등록 방식 ENRICHED
  ///
  /// In ko, this message translates to:
  /// **'기존 D-180 리드에 근거 보강'**
  String get salDueOriginEnriched;

  /// 근거 — 등록 방식 · 설정 KPI
  ///
  /// In ko, this message translates to:
  /// **'자동 등록'**
  String get salDueOriginAuto;

  /// 근거 — 멱등 키
  ///
  /// In ko, this message translates to:
  /// **'멱등 키'**
  String get salDueIdempotencyKey;

  /// 설정 대화상자 제목
  ///
  /// In ko, this message translates to:
  /// **'점검 도래 자동 등록 설정'**
  String get salDueSettingsTitle;

  /// 설정 — 켜기 칸
  ///
  /// In ko, this message translates to:
  /// **'자동 등록 켜기'**
  String get salDueEnable;

  /// 설정 — 미리보기 기간 칸
  ///
  /// In ko, this message translates to:
  /// **'미리보기 기간(개월)'**
  String get salDueLookaheadMonths;

  /// 설정 — 대상 점검 종류 체크
  ///
  /// In ko, this message translates to:
  /// **'대상: {type}'**
  String salDueTarget(String type);

  /// 설정 대화상자 안내
  ///
  /// In ko, this message translates to:
  /// **'매일 02:30 (KST) 실행. 도래일이 오늘부터 기간 안인 시설물을 리드로 등록합니다.'**
  String get salDueSettingsNote;

  /// 설정 저장 알림
  ///
  /// In ko, this message translates to:
  /// **'설정 저장 — {state} · {months}개월'**
  String salDueSettingsSaved(String state, String months);

  /// 설정 칸 제목
  ///
  /// In ko, this message translates to:
  /// **'설정'**
  String get salDueSettings;

  /// 설정 변경 버튼
  ///
  /// In ko, this message translates to:
  /// **'설정 변경'**
  String get salDueSettingsEdit;

  /// 설정 KPI — 대상 점검
  ///
  /// In ko, this message translates to:
  /// **'대상 점검'**
  String get salDueTargetInspections;

  /// 미리보기 알림
  ///
  /// In ko, this message translates to:
  /// **'미리보기 — 후보 {candidates}건 · 등록 예정 {created}건'**
  String salDuePreviewDone(String candidates, String created);

  /// 미리보기 버튼 · 결과 제목
  ///
  /// In ko, this message translates to:
  /// **'미리보기'**
  String get salDuePreview;

  /// 지금 실행 알림
  ///
  /// In ko, this message translates to:
  /// **'실행 — 등록 {created} · 보강 {enriched} · 진행 중 {open} · 수주 {contracted} · 중복 {duplicate}'**
  String salDueRunDone(
    String created,
    String enriched,
    String open,
    String contracted,
    String duplicate,
  );

  /// 지금 실행 버튼
  ///
  /// In ko, this message translates to:
  /// **'지금 실행'**
  String get salDueRunNow;

  /// 결과 칸 제목 — 실행
  ///
  /// In ko, this message translates to:
  /// **'실행 결과'**
  String get salDueRunResult;

  /// 미리보기 · 실행 결과 칸 제목
  ///
  /// In ko, this message translates to:
  /// **'{kind} — {from} ~ {to} ({months}개월)'**
  String salDueItemsTitle(String kind, String from, String to, String months);

  /// 결과 칸 — 꺼짐 안내
  ///
  /// In ko, this message translates to:
  /// **'자동 등록이 꺼져 있습니다. 미리보기만 할 수 있습니다.'**
  String get salDueDisabledBanner;

  /// 결과 KPI · 실행 기록 표 칸 — 후보
  ///
  /// In ko, this message translates to:
  /// **'후보'**
  String get salDueCandidates;

  /// 결과 KPI — 진행 중 기회
  ///
  /// In ko, this message translates to:
  /// **'진행 중 기회'**
  String get salDueOpenOpps;

  /// 결과 KPI — 이미 등록
  ///
  /// In ko, this message translates to:
  /// **'이미 등록'**
  String get salDueAlready;

  /// 결과 표 칸 — 시설물
  ///
  /// In ko, this message translates to:
  /// **'시설물'**
  String get salDueFacility;

  /// 결과 · 자동 등록 표 칸 — 점검
  ///
  /// In ko, this message translates to:
  /// **'점검'**
  String get salDueInspection;

  /// 결과 표 칸 — 남은 날
  ///
  /// In ko, this message translates to:
  /// **'남은 날'**
  String get salDueDaysLeft;

  /// 결과 표 칸 — 기회
  ///
  /// In ko, this message translates to:
  /// **'기회'**
  String get salDueOpp;

  /// 결과 표 칸 — 사유 · 근거
  ///
  /// In ko, this message translates to:
  /// **'사유 · 근거'**
  String get salDueReasonEvidence;

  /// 자동 등록 기회 표 제목
  ///
  /// In ko, this message translates to:
  /// **'자동 등록된 영업기회 ({count})'**
  String salDueLeadsTitle(String count);

  /// 자동 등록 기회 — 단계 필터 전체
  ///
  /// In ko, this message translates to:
  /// **'단계 전체'**
  String get salDueAllStages;

  /// 자동 등록 기회 표 빈 상태
  ///
  /// In ko, this message translates to:
  /// **'자동 등록된 영업기회가 없습니다'**
  String get salDueLeadsEmpty;

  /// 자동 등록 기회 표 칸 — 고객사
  ///
  /// In ko, this message translates to:
  /// **'고객사'**
  String get salDueClientOrg;

  /// 자동 등록 기회 — 고객사 없음
  ///
  /// In ko, this message translates to:
  /// **'미연결'**
  String get salDueUnlinked;

  /// 자동 등록 기회 표 동작 — 근거 보기
  ///
  /// In ko, this message translates to:
  /// **'근거'**
  String get salDueEvidence;

  /// 실행 기록 표 제목
  ///
  /// In ko, this message translates to:
  /// **'실행 기록'**
  String get salDueRuns;

  /// 실행 기록 표 빈 상태
  ///
  /// In ko, this message translates to:
  /// **'실행 기록이 없습니다'**
  String get salDueRunsEmpty;

  /// 실행 기록 표 칸 — 방식
  ///
  /// In ko, this message translates to:
  /// **'방식'**
  String get salDueTrigger;

  /// 실행 기록 방식 SCHEDULE
  ///
  /// In ko, this message translates to:
  /// **'정기'**
  String get salDueTriggerSchedule;

  /// 실행 기록 방식 수동
  ///
  /// In ko, this message translates to:
  /// **'수동'**
  String get salDueTriggerManual;

  /// 실행 기록 표 칸 — 보강
  ///
  /// In ko, this message translates to:
  /// **'보강'**
  String get salDueColEnriched;

  /// 실행 기록 표 칸 — 진행 중
  ///
  /// In ko, this message translates to:
  /// **'진행 중'**
  String get salDueColOpen;

  /// 실행 기록 표 칸 — 수주
  ///
  /// In ko, this message translates to:
  /// **'수주'**
  String get salDueColContracted;

  /// 실행 기록 표 칸 — 중복
  ///
  /// In ko, this message translates to:
  /// **'중복'**
  String get salDueColDuplicate;

  /// /sal/due-leads 화면 제목
  ///
  /// In ko, this message translates to:
  /// **'점검 도래 자동 영업'**
  String get salDueAutoSalesTitle;

  /// fac 시특법 종별 CLASS1
  ///
  /// In ko, this message translates to:
  /// **'1종'**
  String get facClass1;

  /// fac 시특법 종별 CLASS2
  ///
  /// In ko, this message translates to:
  /// **'2종'**
  String get facClass2;

  /// fac 시특법 종별 CLASS3
  ///
  /// In ko, this message translates to:
  /// **'3종'**
  String get facClass3;

  /// fac 시특법 종별 NONE
  ///
  /// In ko, this message translates to:
  /// **'해당 없음'**
  String get facClassNone;

  /// fac 시설물 목록 등록 버튼 · 대화상자 제목
  ///
  /// In ko, this message translates to:
  /// **'시설물 등록'**
  String get facRegister;

  /// fac 등록 방식 선택 — 주소 조회
  ///
  /// In ko, this message translates to:
  /// **'주소 조회(건축물대장 자동 입력)'**
  String get facRegisterLookupOption;

  /// fac 등록 방식 선택 — 수기 입력
  ///
  /// In ko, this message translates to:
  /// **'수기 입력'**
  String get facRegisterManualOption;

  /// fac 주소 조회 대화상자 제목
  ///
  /// In ko, this message translates to:
  /// **'주소 조회'**
  String get facLookupTitle;

  /// fac 주소 입력 칸 · 점검 도래 표 칸
  ///
  /// In ko, this message translates to:
  /// **'주소'**
  String get facAddress;

  /// fac 도로명 주소 칸 이름 · 힌트
  ///
  /// In ko, this message translates to:
  /// **'도로명 주소'**
  String get facRoadAddress;

  /// fac 주소 조회 버튼
  ///
  /// In ko, this message translates to:
  /// **'조회'**
  String get facLookupSubmit;

  /// fac 주소 조회 성공 알림
  ///
  /// In ko, this message translates to:
  /// **'조회 완료'**
  String get facLookupDone;

  /// fac 건축물대장 표제부가 없을 때 알림. reason = 실패 사유 라벨
  ///
  /// In ko, this message translates to:
  /// **'대장 표제부 없음 — {reason} · 수기 입력으로 계속하세요'**
  String facNoTitleSection(String reason);

  /// fac 표제부 선택 대화상자 제목
  ///
  /// In ko, this message translates to:
  /// **'표제부 선택'**
  String get facPickTitleSection;

  /// fac 동(건물 동) 칸 이름
  ///
  /// In ko, this message translates to:
  /// **'동'**
  String get facDong;

  /// fac 등록 버튼
  ///
  /// In ko, this message translates to:
  /// **'등록'**
  String get facRegisterSubmit;

  /// fac 주소 조회 등록 완료 알림
  ///
  /// In ko, this message translates to:
  /// **'등록 {name} {dong}'**
  String facRegisteredLookup(String name, String dong);

  /// fac 수기 등록 대화상자 제목
  ///
  /// In ko, this message translates to:
  /// **'시설물 등록 (수기 입력)'**
  String get facRegisterManualTitle;

  /// fac 수기 등록 칸
  ///
  /// In ko, this message translates to:
  /// **'건물 이름'**
  String get facBuildingName;

  /// fac 주용도 칸
  ///
  /// In ko, this message translates to:
  /// **'주용도'**
  String get facMainPurpose;

  /// fac 구조 칸
  ///
  /// In ko, this message translates to:
  /// **'구조'**
  String get facStructure;

  /// fac 연면적 입력 칸 · 기본 정보
  ///
  /// In ko, this message translates to:
  /// **'연면적(m2)'**
  String get facGrossFloorAreaM2;

  /// fac 수기 등록 칸
  ///
  /// In ko, this message translates to:
  /// **'지상 층수'**
  String get facFloorsAbove;

  /// fac 수기 등록 칸
  ///
  /// In ko, this message translates to:
  /// **'지하 층수'**
  String get facFloorsBelow;

  /// fac 사용승인일 칸
  ///
  /// In ko, this message translates to:
  /// **'사용승인일'**
  String get facApprovalDate;

  /// fac 수기 등록 완료 알림
  ///
  /// In ko, this message translates to:
  /// **'등록 {name} ({status})'**
  String facRegisteredManual(String name, String status);

  /// fac 시설물 목록 화면 제목
  ///
  /// In ko, this message translates to:
  /// **'시설물'**
  String get facBuildingsTitle;

  /// fac 검색 칸
  ///
  /// In ko, this message translates to:
  /// **'서버 검색(이름 · 주소)'**
  String get facServerSearch;

  /// fac 검색 버튼
  ///
  /// In ko, this message translates to:
  /// **'검색'**
  String get facSearch;

  /// fac 목록 절 제목
  ///
  /// In ko, this message translates to:
  /// **'시설물 목록'**
  String get facBuildingList;

  /// fac 표 칸
  ///
  /// In ko, this message translates to:
  /// **'이름'**
  String get facColName;

  /// fac 표 칸
  ///
  /// In ko, this message translates to:
  /// **'연면적'**
  String get facGrossFloorArea;

  /// fac 표 칸(층)
  ///
  /// In ko, this message translates to:
  /// **'층'**
  String get facFloor;

  /// fac 표 칸
  ///
  /// In ko, this message translates to:
  /// **'상태'**
  String get facStatus;

  /// fac 표 칸 · 기본 정보
  ///
  /// In ko, this message translates to:
  /// **'출처'**
  String get facSource;

  /// fac 법적 분류 대화상자 제목
  ///
  /// In ko, this message translates to:
  /// **'법적 분류(시특법) 확정'**
  String get facClassifyTitle;

  /// fac 종별 칸
  ///
  /// In ko, this message translates to:
  /// **'종별'**
  String get facClassKind;

  /// fac 분류 근거 메모 칸
  ///
  /// In ko, this message translates to:
  /// **'근거 메모'**
  String get facClassifyNote;

  /// fac 분류 대화상자 안내
  ///
  /// In ko, this message translates to:
  /// **'확정하면 점검 도래일을 계산합니다'**
  String get facClassifyHint;

  /// fac 분류 확정 버튼
  ///
  /// In ko, this message translates to:
  /// **'확정'**
  String get facClassifySubmit;

  /// fac 분류 확정 알림
  ///
  /// In ko, this message translates to:
  /// **'분류 확정 → {status}'**
  String facClassified(String status);

  /// fac 병합 대화상자 제목
  ///
  /// In ko, this message translates to:
  /// **'중복 시설물 병합 — 이 시설물을 대상에 합칩니다'**
  String get facMergeTitle;

  /// fac 병합 대상 칸
  ///
  /// In ko, this message translates to:
  /// **'대상(남길 시설물)'**
  String get facMergeTarget;

  /// fac 사유 칸
  ///
  /// In ko, this message translates to:
  /// **'사유'**
  String get facReason;

  /// fac 병합 버튼
  ///
  /// In ko, this message translates to:
  /// **'병합'**
  String get facMergeSubmit;

  /// fac 병합 완료 알림
  ///
  /// In ko, this message translates to:
  /// **'병합 — 노드 {nodes} · 도면 {drawings} · 등급 {grades} · 도래 취소 {dues}'**
  String facMerged(String nodes, String drawings, String grades, String dues);

  /// fac 상세 버튼
  ///
  /// In ko, this message translates to:
  /// **'법적 분류 확정'**
  String get facClassifyButton;

  /// fac 상세 버튼
  ///
  /// In ko, this message translates to:
  /// **'중복 병합…'**
  String get facMergeButton;

  /// fac 상세 절 제목
  ///
  /// In ko, this message translates to:
  /// **'기본 정보'**
  String get facBasicInfo;

  /// fac 기본 정보 칸
  ///
  /// In ko, this message translates to:
  /// **'층수'**
  String get facFloors;

  /// fac 기본 정보 칸
  ///
  /// In ko, this message translates to:
  /// **'사용 제한'**
  String get facUseRestriction;

  /// fac 예
  ///
  /// In ko, this message translates to:
  /// **'예'**
  String get facYes;

  /// fac 아니오
  ///
  /// In ko, this message translates to:
  /// **'아니오'**
  String get facNo;

  /// fac 상세 탭
  ///
  /// In ko, this message translates to:
  /// **'위치 트리'**
  String get facTabTree;

  /// fac 위치 트리 표 칸
  ///
  /// In ko, this message translates to:
  /// **'위치 노드'**
  String get facColNode;

  /// fac 위치 트리 표 칸
  ///
  /// In ko, this message translates to:
  /// **'종류'**
  String get facColKind;

  /// fac 위치 트리 표 칸
  ///
  /// In ko, this message translates to:
  /// **'ltree 경로'**
  String get facColLtreePath;

  /// fac 상세 탭
  ///
  /// In ko, this message translates to:
  /// **'등급 이력'**
  String get facTabGrades;

  /// fac 등급 표 칸
  ///
  /// In ko, this message translates to:
  /// **'등급'**
  String get facColGrade;

  /// fac 표 칸
  ///
  /// In ko, this message translates to:
  /// **'점검 종류'**
  String get facColInspectionType;

  /// fac 등급 표 칸
  ///
  /// In ko, this message translates to:
  /// **'수행일'**
  String get facColPerformedOn;

  /// fac 등급 표 칸
  ///
  /// In ko, this message translates to:
  /// **'수행자'**
  String get facColPerformer;

  /// fac 등급 표 칸
  ///
  /// In ko, this message translates to:
  /// **'정정'**
  String get facColCorrection;

  /// fac 정정 대상 id
  ///
  /// In ko, this message translates to:
  /// **'정정 {id}'**
  String facCorrectionOf(String id);

  /// fac 점검 도래 화면 제목 · 상세 탭
  ///
  /// In ko, this message translates to:
  /// **'점검 도래'**
  String get facDuesTitle;

  /// fac 도래 표 칸
  ///
  /// In ko, this message translates to:
  /// **'기준일'**
  String get facColBaseDate;

  /// fac 도래 표 칸
  ///
  /// In ko, this message translates to:
  /// **'도래일'**
  String get facColDueDate;

  /// fac 도래 표 칸
  ///
  /// In ko, this message translates to:
  /// **'근거 규칙'**
  String get facColRule;

  /// fac 도래 기간 칩
  ///
  /// In ko, this message translates to:
  /// **'{days}일 이내'**
  String facWithinDays(String days);

  /// fac 도래 목록 절 제목
  ///
  /// In ko, this message translates to:
  /// **'법정 점검 도래 목록'**
  String get facDueList;

  /// fac 도래 표 칸
  ///
  /// In ko, this message translates to:
  /// **'건물'**
  String get facColBuilding;

  /// eqp QR 라벨 발급 알림
  ///
  /// In ko, this message translates to:
  /// **'QR 라벨 발급 {code}'**
  String eqpLabelIssued(String code);

  /// eqp QR 라벨 대화상자 제목
  ///
  /// In ko, this message translates to:
  /// **'QR 라벨 — {code}'**
  String eqpLabelDialogTitle(String code);

  /// eqp QR 라벨 대화상자 안내
  ///
  /// In ko, this message translates to:
  /// **'서명된 토큰(위조 라벨은 거부):'**
  String get eqpSignedToken;

  /// eqp 복사 버튼
  ///
  /// In ko, this message translates to:
  /// **'복사'**
  String get eqpCopy;

  /// eqp 닫기 버튼
  ///
  /// In ko, this message translates to:
  /// **'닫기'**
  String get eqpClose;

  /// eqp 장비 화면 제목
  ///
  /// In ko, this message translates to:
  /// **'장비'**
  String get eqpEquipmentTitle;

  /// eqp 장비 탭
  ///
  /// In ko, this message translates to:
  /// **'장비 목록'**
  String get eqpTabList;

  /// eqp 표 칸 · 입력 칸 · 스캔 결과
  ///
  /// In ko, this message translates to:
  /// **'장비'**
  String get eqpColEquipment;

  /// eqp 표 칸
  ///
  /// In ko, this message translates to:
  /// **'종류'**
  String get eqpColType;

  /// eqp 표 칸
  ///
  /// In ko, this message translates to:
  /// **'모델'**
  String get eqpColModel;

  /// eqp 표 칸
  ///
  /// In ko, this message translates to:
  /// **'장비 상태'**
  String get eqpColEquipmentStatus;

  /// eqp 표 칸
  ///
  /// In ko, this message translates to:
  /// **'교정 상태'**
  String get eqpColCalStatus;

  /// eqp 표 칸
  ///
  /// In ko, this message translates to:
  /// **'차기 교정일'**
  String get eqpColNextCal;

  /// eqp 표 칸
  ///
  /// In ko, this message translates to:
  /// **'일 손료'**
  String get eqpColDailyRate;

  /// eqp 행 동작 버튼
  ///
  /// In ko, this message translates to:
  /// **'QR 라벨'**
  String get eqpQrLabel;

  /// eqp 장비 탭
  ///
  /// In ko, this message translates to:
  /// **'교정 만료 임박'**
  String get eqpTabCalDue;

  /// eqp 기간 칩
  ///
  /// In ko, this message translates to:
  /// **'{days}일 이내'**
  String eqpWithinDays(String days);

  /// eqp 표 칸
  ///
  /// In ko, this message translates to:
  /// **'남은 일'**
  String get eqpColDaysLeft;

  /// eqp 예약 버튼 · 대화상자 제목
  ///
  /// In ko, this message translates to:
  /// **'장비 예약'**
  String get eqpReserve;

  /// eqp 표 칸 · 입력 칸
  ///
  /// In ko, this message translates to:
  /// **'프로젝트'**
  String get eqpColProject;

  /// eqp 예약 입력 칸
  ///
  /// In ko, this message translates to:
  /// **'시작일'**
  String get eqpFrom;

  /// eqp 예약 입력 칸
  ///
  /// In ko, this message translates to:
  /// **'종료일'**
  String get eqpTo;

  /// eqp 예약 제출 버튼
  ///
  /// In ko, this message translates to:
  /// **'예약'**
  String get eqpReserveSubmit;

  /// eqp 예약 결과 알림
  ///
  /// In ko, this message translates to:
  /// **'예약 {status}'**
  String eqpReserved(String status);

  /// eqp 예약 결과 알림 — 조건부
  ///
  /// In ko, this message translates to:
  /// **'예약 {status} (조건부)'**
  String eqpReservedConditional(String status);

  /// eqp 예약 충돌 대화상자
  ///
  /// In ko, this message translates to:
  /// **'대체 장비 없음'**
  String get eqpNoAlternatives;

  /// eqp 예약 충돌 대화상자
  ///
  /// In ko, this message translates to:
  /// **'대체 장비:'**
  String get eqpAlternatives;

  /// eqp 대체 장비 한 줄
  ///
  /// In ko, this message translates to:
  /// **'· {code} (교정 유효 {validUntil}, 점수 {score})'**
  String eqpAlternativeItem(String code, String validUntil, String score);

  /// eqp 예약 화면 제목
  ///
  /// In ko, this message translates to:
  /// **'장비 예약 · 반출'**
  String get eqpReservationsTitle;

  /// eqp 예약 절 제목
  ///
  /// In ko, this message translates to:
  /// **'예약 목록'**
  String get eqpReservationList;

  /// eqp 표 칸
  ///
  /// In ko, this message translates to:
  /// **'기간'**
  String get eqpColPeriod;

  /// eqp 표 칸 · 스캔 결과
  ///
  /// In ko, this message translates to:
  /// **'상태'**
  String get eqpColStatus;

  /// eqp 예약 상태 — 조건부
  ///
  /// In ko, this message translates to:
  /// **'{status} · 조건부'**
  String eqpStatusConditional(String status);

  /// eqp 표 칸
  ///
  /// In ko, this message translates to:
  /// **'요청'**
  String get eqpColRequestedBy;

  /// eqp 승인 완료 알림
  ///
  /// In ko, this message translates to:
  /// **'확정'**
  String get eqpConfirmed;

  /// eqp 승인 버튼
  ///
  /// In ko, this message translates to:
  /// **'승인'**
  String get eqpApprove;

  /// eqp 취소 버튼 · 완료 알림
  ///
  /// In ko, this message translates to:
  /// **'취소'**
  String get eqpCancel;

  /// eqp QR 절 제목
  ///
  /// In ko, this message translates to:
  /// **'QR 반출 · 반납'**
  String get eqpQrSection;

  /// eqp QR 입력 칸
  ///
  /// In ko, this message translates to:
  /// **'QR 내용(URL 또는 토큰)'**
  String get eqpQrInput;

  /// eqp 스캔 버튼
  ///
  /// In ko, this message translates to:
  /// **'스캔'**
  String get eqpScan;

  /// eqp 스캔 결과 칸
  ///
  /// In ko, this message translates to:
  /// **'가능 동작'**
  String get eqpAllowedActions;

  /// eqp 스캔 결과 칸
  ///
  /// In ko, this message translates to:
  /// **'반출 중'**
  String get eqpCheckedOut;

  /// eqp 반출 대화상자 제목
  ///
  /// In ko, this message translates to:
  /// **'반출 — 사전 점검'**
  String get eqpCheckoutTitle;

  /// eqp 반출 입력 칸(NDT-RH)
  ///
  /// In ko, this message translates to:
  /// **'앤빌 검정값'**
  String get eqpAnvilValue;

  /// eqp 반출 버튼
  ///
  /// In ko, this message translates to:
  /// **'반출'**
  String get eqpCheckout;

  /// eqp 반출 결과 알림
  ///
  /// In ko, this message translates to:
  /// **'반출 {result} — {status}'**
  String eqpCheckedOutMsg(String result, String status);

  /// eqp 반납 대화상자 제목
  ///
  /// In ko, this message translates to:
  /// **'반납 — 사후 점검'**
  String get eqpReturnTitle;

  /// eqp 반납 입력 칸
  ///
  /// In ko, this message translates to:
  /// **'이상 있음'**
  String get eqpAbnormal;

  /// eqp 반납 입력 칸
  ///
  /// In ko, this message translates to:
  /// **'증상'**
  String get eqpSymptom;

  /// eqp 반납 버튼
  ///
  /// In ko, this message translates to:
  /// **'반납'**
  String get eqpReturn;

  /// eqp 반납 결과 알림
  ///
  /// In ko, this message translates to:
  /// **'반납 — 사용 {days}일 · {status}'**
  String eqpReturnedMsg(String days, String status);

  /// dem 작업 패키지 칩 뒤 — 감리자 공백
  ///
  /// In ko, this message translates to:
  /// **' · 감리자 공백'**
  String get demSupervisorGapSuffix;

  /// dem 작업 패키지 없음
  ///
  /// In ko, this message translates to:
  /// **'해체 · 감리 프로젝트가 없습니다'**
  String get demNoProjects;

  /// dem 화면 제목
  ///
  /// In ko, this message translates to:
  /// **'해체 · 감리'**
  String get demTitle;

  /// dem 절 제목
  ///
  /// In ko, this message translates to:
  /// **'작업 패키지'**
  String get demWorkPackage;

  /// dem 탭
  ///
  /// In ko, this message translates to:
  /// **'감리자'**
  String get demTabSupervisors;

  /// dem 탭 · 절 제목
  ///
  /// In ko, this message translates to:
  /// **'감리일지'**
  String get demDailyLog;

  /// dem 탭
  ///
  /// In ko, this message translates to:
  /// **'도서 · 트랜스미털 · 검토의견'**
  String get demTabDocs;

  /// dem 감리자 경보 띠. kind = 자격 만료 · 퇴사
  ///
  /// In ko, this message translates to:
  /// **'{kind} — {name} · 대체 감리자를 정할 때까지 일지 작성이 막힙니다'**
  String demSupervisorAlert(String kind, String name);

  /// dem 경보 종류
  ///
  /// In ko, this message translates to:
  /// **'자격 만료'**
  String get demCredentialExpired;

  /// dem 경보 종류
  ///
  /// In ko, this message translates to:
  /// **'퇴사'**
  String get demResigned;

  /// dem 절 제목 · 표 칸 · 입력 칸
  ///
  /// In ko, this message translates to:
  /// **'감리원'**
  String get demSupervisor;

  /// dem 지정 대화상자 제목
  ///
  /// In ko, this message translates to:
  /// **'감리원 지정 (HRQ 자격 확인)'**
  String get demAssignTitle;

  /// dem 감리원 구분
  ///
  /// In ko, this message translates to:
  /// **'구분'**
  String get demRole;

  /// dem 감리원 구분 ASSISTANT
  ///
  /// In ko, this message translates to:
  /// **'보조'**
  String get demRoleAssistant;

  /// dem 감리원 구분 CHIEF
  ///
  /// In ko, this message translates to:
  /// **'책임'**
  String get demRoleChief;

  /// dem 지정 입력 칸
  ///
  /// In ko, this message translates to:
  /// **'시작일'**
  String get demValidFrom;

  /// dem 사유 칸
  ///
  /// In ko, this message translates to:
  /// **'사유'**
  String get demReason;

  /// dem 지정 버튼
  ///
  /// In ko, this message translates to:
  /// **'지정'**
  String get demAssign;

  /// dem 지정 완료 알림
  ///
  /// In ko, this message translates to:
  /// **'{name} {role} 감리원 지정'**
  String demAssigned(String name, String role);

  /// dem 표 칸
  ///
  /// In ko, this message translates to:
  /// **'기간'**
  String get demPeriod;

  /// dem 표 칸
  ///
  /// In ko, this message translates to:
  /// **'상태'**
  String get demStatus;

  /// dem 표 칸
  ///
  /// In ko, this message translates to:
  /// **'자격(배정 시 확인)'**
  String get demQualificationAtAssign;

  /// dem 자격 적격
  ///
  /// In ko, this message translates to:
  /// **'적격'**
  String get demQualified;

  /// dem 자격 부적격
  ///
  /// In ko, this message translates to:
  /// **'부적격'**
  String get demNotQualified;

  /// dem 해제 버튼 · 알림
  ///
  /// In ko, this message translates to:
  /// **'해제'**
  String get demRelease;

  /// dem 감리일지 화면 이동
  ///
  /// In ko, this message translates to:
  /// **'일지 작성 · 정정 →'**
  String get demGoToLogs;

  /// dem 일지 JSON 대화상자 제목
  ///
  /// In ko, this message translates to:
  /// **'감리일지 {date}'**
  String demLogDialogTitle(String date);

  /// dem 표 칸 · 입력 칸
  ///
  /// In ko, this message translates to:
  /// **'일자'**
  String get demColDate;

  /// dem 표 칸 · 입력 칸
  ///
  /// In ko, this message translates to:
  /// **'공정'**
  String get demColPhase;

  /// dem 표 칸
  ///
  /// In ko, this message translates to:
  /// **'진척'**
  String get demColProgress;

  /// dem 표 칸
  ///
  /// In ko, this message translates to:
  /// **'인원'**
  String get demColWorkers;

  /// dem 표 칸
  ///
  /// In ko, this message translates to:
  /// **'작성자'**
  String get demColAuthor;

  /// dem 상태 뒤 — 늦은 동기화
  ///
  /// In ko, this message translates to:
  /// **' · 늦은 동기화'**
  String get demLateSyncSuffix;

  /// dem 표 칸
  ///
  /// In ko, this message translates to:
  /// **'잠금 시각'**
  String get demColLockedAt;

  /// dem 표 칸
  ///
  /// In ko, this message translates to:
  /// **'내용 해시'**
  String get demColContentHash;

  /// dem 표 칸
  ///
  /// In ko, this message translates to:
  /// **'정정'**
  String get demColAmendments;

  /// dem 정정 수 (대기 수)
  ///
  /// In ko, this message translates to:
  /// **'{total} (대기 {pending})'**
  String demAmendmentCount(String total, String pending);

  /// dem 절 제목
  ///
  /// In ko, this message translates to:
  /// **'도서 · 리비전'**
  String get demDocsRevisions;

  /// dem 버튼 · 대화상자 제목
  ///
  /// In ko, this message translates to:
  /// **'트랜스미털 발행'**
  String get demIssueTransmittal;

  /// dem 표 칸
  ///
  /// In ko, this message translates to:
  /// **'도서'**
  String get demColDoc;

  /// dem 표 칸
  ///
  /// In ko, this message translates to:
  /// **'분야'**
  String get demColDiscipline;

  /// dem 표 칸
  ///
  /// In ko, this message translates to:
  /// **'리비전'**
  String get demColRevision;

  /// dem 리비전 칸 — 발행 리비전
  ///
  /// In ko, this message translates to:
  /// **'{rev} (발행 {issued})'**
  String demRevIssued(String rev, String issued);

  /// dem 표 칸
  ///
  /// In ko, this message translates to:
  /// **'미결 의견'**
  String get demColOpenComments;

  /// dem 표 칸
  ///
  /// In ko, this message translates to:
  /// **'발행'**
  String get demColIssued;

  /// dem 검토 요청 알림
  ///
  /// In ko, this message translates to:
  /// **'내부 검토 요청'**
  String get demReviewRequested;

  /// dem 행 버튼
  ///
  /// In ko, this message translates to:
  /// **'검토 요청'**
  String get demRequestReview;

  /// dem 승인 버튼 · 알림
  ///
  /// In ko, this message translates to:
  /// **'승인'**
  String get demApprove;

  /// dem 반려 버튼 · 알림
  ///
  /// In ko, this message translates to:
  /// **'반려'**
  String get demReject;

  /// dem 행 버튼
  ///
  /// In ko, this message translates to:
  /// **'검토의견'**
  String get demComments;

  /// dem 절 제목
  ///
  /// In ko, this message translates to:
  /// **'트랜스미털 이력'**
  String get demTransmittalHistory;

  /// dem 표 칸
  ///
  /// In ko, this message translates to:
  /// **'발행 번호'**
  String get demColTransmittalNo;

  /// dem 표 칸 · 입력 칸
  ///
  /// In ko, this message translates to:
  /// **'목적'**
  String get demColPurpose;

  /// dem 표 칸
  ///
  /// In ko, this message translates to:
  /// **'수신'**
  String get demColRecipient;

  /// dem 발행 불가 알림
  ///
  /// In ko, this message translates to:
  /// **'승인된 리비전이 없습니다'**
  String get demNoApprovedRevisions;

  /// dem 발행 대상 리비전 체크 칸
  ///
  /// In ko, this message translates to:
  /// **'{docNo} Rev.{rev} (미결 의견 {open})'**
  String demIssueRevOption(String docNo, String rev, String open);

  /// dem 발행 대화상자 안내
  ///
  /// In ko, this message translates to:
  /// **'시공용(FOR_CONSTRUCTION)은 미결 검토의견이 하나라도 있으면 발행되지 않습니다.'**
  String get demIssueNote;

  /// dem 발행 버튼
  ///
  /// In ko, this message translates to:
  /// **'발행'**
  String get demIssue;

  /// dem 발행 완료 알림
  ///
  /// In ko, this message translates to:
  /// **'발행 {no}'**
  String demIssued(String no);

  /// dem 검토의견 대화상자 제목
  ///
  /// In ko, this message translates to:
  /// **'검토의견 — {docNo} Rev.{rev}'**
  String demCommentsTitle(String docNo, String rev);

  /// dem 빈 표
  ///
  /// In ko, this message translates to:
  /// **'의견 없음'**
  String get demNoComments;

  /// dem 표 칸
  ///
  /// In ko, this message translates to:
  /// **'번호'**
  String get demColNo;

  /// dem 표 칸
  ///
  /// In ko, this message translates to:
  /// **'출처 · 중요도'**
  String get demColSourceSeverity;

  /// dem 표 칸 · 입력 칸
  ///
  /// In ko, this message translates to:
  /// **'내용'**
  String get demColBody;

  /// dem 표 칸
  ///
  /// In ko, this message translates to:
  /// **'회신'**
  String get demColReplies;

  /// dem 회신 대화상자 제목
  ///
  /// In ko, this message translates to:
  /// **'회신 → {status}'**
  String demReplyTitle(String status);

  /// dem 회신 버튼 · 알림
  ///
  /// In ko, this message translates to:
  /// **'회신'**
  String get demReply;

  /// dem 의견 등록 버튼 · 제목 · 알림
  ///
  /// In ko, this message translates to:
  /// **'의견 등록'**
  String get demAddComment;

  /// dem 의견 입력 칸
  ///
  /// In ko, this message translates to:
  /// **'중요도'**
  String get demSeverity;

  /// dem 의견 등록 제출 버튼
  ///
  /// In ko, this message translates to:
  /// **'등록'**
  String get demRegister;

  /// dem 닫기 버튼
  ///
  /// In ko, this message translates to:
  /// **'닫기'**
  String get demClose;

  /// dem 일지 전송 결과 뒤 — 재전송
  ///
  /// In ko, this message translates to:
  /// **' (재전송 — 같은 응답)'**
  String get demSendReplayedSuffix;

  /// dem 일지 전송 결과 뒤 — 시정지시 번호
  ///
  /// In ko, this message translates to:
  /// **' · 시정지시 {orders}'**
  String demSendCorrectiveSuffix(String orders);

  /// dem 일지 전송 결과 뒤 — 정정 대기
  ///
  /// In ko, this message translates to:
  /// **' · 잠긴 일지 — 정정 대기로 저장'**
  String get demSendAmendmentSuffix;

  /// dem 일지 전송 실패(오프라인)
  ///
  /// In ko, this message translates to:
  /// **'오프라인 — 전송 대기로 남김'**
  String get demSendOffline;

  /// dem 전송 대기분 처리 결과
  ///
  /// In ko, this message translates to:
  /// **'전송 대기분 처리 — 성공 {ok}건'**
  String demSendPendingDone(String ok);

  /// dem 일지 화면 제목
  ///
  /// In ko, this message translates to:
  /// **'감리일지 작성 · 정정'**
  String get demLogPageTitle;

  /// dem 버튼
  ///
  /// In ko, this message translates to:
  /// **'전송 대기분 지금 보내기'**
  String get demSendPendingNow;

  /// dem 절 제목
  ///
  /// In ko, this message translates to:
  /// **'감리 작업 패키지'**
  String get demSupervisionWorkPackage;

  /// dem 절 제목
  ///
  /// In ko, this message translates to:
  /// **'일지 작성'**
  String get demWriteLog;

  /// dem 입력 칸
  ///
  /// In ko, this message translates to:
  /// **'공정률(%)'**
  String get demProgressPct;

  /// dem 입력 칸
  ///
  /// In ko, this message translates to:
  /// **'작업 인원'**
  String get demWorkers;

  /// dem 입력 칸
  ///
  /// In ko, this message translates to:
  /// **'특기 사항'**
  String get demRemarks;

  /// dem 점검표 머리줄
  ///
  /// In ko, this message translates to:
  /// **'점검표 {phase} v{version} ({from} 시행)'**
  String demChecklistHeader(String phase, String version, String from);

  /// dem 점검표 머리줄 뒤 — 예시
  ///
  /// In ko, this message translates to:
  /// **' — ⚠️ 예시 항목'**
  String get demChecklistExampleSuffix;

  /// dem 표 칸 · 입력 칸
  ///
  /// In ko, this message translates to:
  /// **'항목'**
  String get demColItem;

  /// dem 점검 항목 뒤 — 사진 필수
  ///
  /// In ko, this message translates to:
  /// **' (사진 필수)'**
  String get demPhotoRequiredSuffix;

  /// dem 표 칸
  ///
  /// In ko, this message translates to:
  /// **'결과'**
  String get demColResult;

  /// dem 점검 결과 PASS
  ///
  /// In ko, this message translates to:
  /// **'적합'**
  String get demResultPass;

  /// dem 점검 결과 FAIL
  ///
  /// In ko, this message translates to:
  /// **'부적합'**
  String get demResultFail;

  /// dem 점검 결과 NA
  ///
  /// In ko, this message translates to:
  /// **'해당 없음'**
  String get demResultNa;

  /// dem 표 칸
  ///
  /// In ko, this message translates to:
  /// **'부적합 심각도'**
  String get demColSeverity;

  /// dem 임시 저장 알림
  ///
  /// In ko, this message translates to:
  /// **'이 기기에 임시 저장 — 작업 ID {id}'**
  String demSavedLocally(String id);

  /// dem 버튼
  ///
  /// In ko, this message translates to:
  /// **'이 기기에 임시 저장'**
  String get demSaveLocally;

  /// dem 버튼
  ///
  /// In ko, this message translates to:
  /// **'제출(서버 전송)'**
  String get demSubmitToServer;

  /// dem 절 제목
  ///
  /// In ko, this message translates to:
  /// **'이 기기의 초안 · 전송 대기 ({count})'**
  String demDraftsTitle(String count);

  /// dem 빈 표
  ///
  /// In ko, this message translates to:
  /// **'없음'**
  String get demNone;

  /// dem 초안 상태
  ///
  /// In ko, this message translates to:
  /// **'전송 대기'**
  String get demPendingSend;

  /// dem 초안 상태
  ///
  /// In ko, this message translates to:
  /// **'임시 저장됨'**
  String get demDraftSaved;

  /// dem 표 칸
  ///
  /// In ko, this message translates to:
  /// **'작업 ID(clientOpId)'**
  String get demColClientOpId;

  /// dem 표 칸
  ///
  /// In ko, this message translates to:
  /// **'시도'**
  String get demColAttempts;

  /// dem 표 칸
  ///
  /// In ko, this message translates to:
  /// **'마지막 오류'**
  String get demColLastError;

  /// dem 행 버튼
  ///
  /// In ko, this message translates to:
  /// **'보내기'**
  String get demSend;

  /// dem 행 버튼
  ///
  /// In ko, this message translates to:
  /// **'지우기'**
  String get demDelete;

  /// dem 절 제목
  ///
  /// In ko, this message translates to:
  /// **'일지 목록'**
  String get demLogList;

  /// dem 정정 절 제목
  ///
  /// In ko, this message translates to:
  /// **'정정 — {date} ({status})'**
  String demCorrectionTitle(String date, String status);

  /// dem 버튼 · 대화상자 제목
  ///
  /// In ko, this message translates to:
  /// **'정정 요청'**
  String get demRequestCorrection;

  /// dem 입력 칸 · 표 칸
  ///
  /// In ko, this message translates to:
  /// **'새 값'**
  String get demNewValue;

  /// dem 정정 대화상자 안내
  ///
  /// In ko, this message translates to:
  /// **'잠긴 일지는 원문을 바꾸지 않고 정정 대기로 남습니다. 요청자 본인은 승인할 수 없습니다.'**
  String get demCorrectionNote;

  /// dem 정정 요청 알림
  ///
  /// In ko, this message translates to:
  /// **'정정 요청 등록'**
  String get demCorrectionRequested;

  /// dem 빈 표
  ///
  /// In ko, this message translates to:
  /// **'정정 없음'**
  String get demNoCorrections;

  /// dem 표 칸
  ///
  /// In ko, this message translates to:
  /// **'요청자'**
  String get demColRequester;

  /// dem 표 칸
  ///
  /// In ko, this message translates to:
  /// **'시각'**
  String get demColTime;

  /// dem 알림
  ///
  /// In ko, this message translates to:
  /// **'정정 승인'**
  String get demCorrectionApproved;

  /// dem 알림
  ///
  /// In ko, this message translates to:
  /// **'정정 반려'**
  String get demCorrectionRejected;

  /// hrq 표 칸 — 사번
  ///
  /// In ko, this message translates to:
  /// **'사번'**
  String get hrqEmpNo;

  /// hrq 표 칸 — 이름
  ///
  /// In ko, this message translates to:
  /// **'이름'**
  String get hrqName;

  /// hrq 표 칸 — 가린 이름
  ///
  /// In ko, this message translates to:
  /// **'이름(가림)'**
  String get hrqMaskedName;

  /// hrq 표 칸 — 상태
  ///
  /// In ko, this message translates to:
  /// **'상태'**
  String get hrqStatus;

  /// hrq 표 칸 · 입력 칸 — 사유
  ///
  /// In ko, this message translates to:
  /// **'사유'**
  String get hrqReason;

  /// hrq 표 칸 — 입력 출처
  ///
  /// In ko, this message translates to:
  /// **'출처'**
  String get hrqSource;

  /// hrq 표 칸 — 이력 기록 시각
  ///
  /// In ko, this message translates to:
  /// **'기록 시각'**
  String get hrqRecordedAt;

  /// hrq 버튼 · 알림 — 승인
  ///
  /// In ko, this message translates to:
  /// **'승인'**
  String get hrqApprove;

  /// hrq 버튼 · 알림 — 반려
  ///
  /// In ko, this message translates to:
  /// **'반려'**
  String get hrqReject;

  /// hrq 버튼 · 동작 이름 — 정정
  ///
  /// In ko, this message translates to:
  /// **'정정'**
  String get hrqCorrect;

  /// hrq 버튼 — 이력 보기
  ///
  /// In ko, this message translates to:
  /// **'이력'**
  String get hrqHistory;

  /// hrq 버튼 · 동작 이름 — 등록
  ///
  /// In ko, this message translates to:
  /// **'등록'**
  String get hrqRegister;

  /// hrq 버튼 · 동작 이름 — 수정
  ///
  /// In ko, this message translates to:
  /// **'수정'**
  String get hrqEdit;

  /// hrq 버튼 · 동작 이름 — 종료
  ///
  /// In ko, this message translates to:
  /// **'종료'**
  String get hrqEnd;

  /// hrq 확인 대화상자 버튼 — 열기(감사 기록 남는 화면)
  ///
  /// In ko, this message translates to:
  /// **'열기'**
  String get hrqOpen;

  /// hrq 버튼 · CSV 동작 이름 — 새로 등록
  ///
  /// In ko, this message translates to:
  /// **'새로 등록'**
  String get hrqNewRegister;

  /// hrq CSV 동작 이름 · 표 칸 — 오류
  ///
  /// In ko, this message translates to:
  /// **'오류'**
  String get hrqError;

  /// hrq 화면 제목 · 버튼 — CSV 일괄 업로드
  ///
  /// In ko, this message translates to:
  /// **'CSV 일괄 업로드'**
  String get hrqCsvUpload;

  /// hrq 입력 화면 버튼 — 표준사업장 지표 화면으로
  ///
  /// In ko, this message translates to:
  /// **'표준사업장 지표로'**
  String get hrqGoStandardWorkplace;

  /// hrq 권한 안내 · CSV 종류 — 장애 정보
  ///
  /// In ko, this message translates to:
  /// **'장애 정보'**
  String get hrqDisabilityInfo;

  /// hrq 권한 안내 · CSV 종류 — 월 임금
  ///
  /// In ko, this message translates to:
  /// **'월 임금'**
  String get hrqMonthlyWage;

  /// hrq 화면 제목 · 버튼 — 장애 정보 입력
  ///
  /// In ko, this message translates to:
  /// **'장애 정보 입력'**
  String get hrqDisabilityInput;

  /// hrq 화면 제목 · 버튼 — 월 임금 입력
  ///
  /// In ko, this message translates to:
  /// **'월 임금 입력'**
  String get hrqWageInput;

  /// hrq 장애 정보 — 근거 문서(칸 · 제목)
  ///
  /// In ko, this message translates to:
  /// **'근거 문서'**
  String get hrqEvidenceDoc;

  /// hrq 표 값 — 있음
  ///
  /// In ko, this message translates to:
  /// **'있음'**
  String get hrqHas;

  /// hrq 표 값 — 없음
  ///
  /// In ko, this message translates to:
  /// **'없음'**
  String get hrqNone;

  /// hrq 인원 수 표시
  ///
  /// In ko, this message translates to:
  /// **'{count}명'**
  String hrqPersons(String count);

  /// hrq KPI — 인원 · 비율
  ///
  /// In ko, this message translates to:
  /// **'{count}명 · {pct}'**
  String hrqPersonsPct(String count, String pct);

  /// 장애 정도 SEVERE · 표 칸 중증
  ///
  /// In ko, this message translates to:
  /// **'중증'**
  String get hrqSevere;

  /// 장애 정도 MILD
  ///
  /// In ko, this message translates to:
  /// **'경증'**
  String get hrqMild;

  /// 판정 — 충족(PASS)
  ///
  /// In ko, this message translates to:
  /// **'충족'**
  String get hrqPass;

  /// 판정 — 미달(FAIL)
  ///
  /// In ko, this message translates to:
  /// **'미달'**
  String get hrqFail;

  /// hrq 표 칸 — 연월
  ///
  /// In ko, this message translates to:
  /// **'연월'**
  String get hrqYearMonth;

  /// hrq 표 칸 — 장애 인정 시작
  ///
  /// In ko, this message translates to:
  /// **'인정 시작'**
  String get hrqRecognizedFrom;

  /// hrq 월 임금 — 지급액 칸
  ///
  /// In ko, this message translates to:
  /// **'지급액(원)'**
  String get hrqPaidAmount;

  /// hrq 월 임금 — 근로시간 칸
  ///
  /// In ko, this message translates to:
  /// **'근로시간'**
  String get hrqPaidHours;

  /// hrq 시간급 칸
  ///
  /// In ko, this message translates to:
  /// **'시간급(원)'**
  String get hrqHourlyWage;

  /// hrq 입력 칸 · 표 칸 — 직원
  ///
  /// In ko, this message translates to:
  /// **'직원'**
  String get hrqEmployee;

  /// hrq 알림 — 등록 완료
  ///
  /// In ko, this message translates to:
  /// **'등록(revision {rev})'**
  String hrqRegisteredRev(String rev);

  /// hrq 알림 — 수정 완료
  ///
  /// In ko, this message translates to:
  /// **'수정(revision {rev})'**
  String hrqEditedRev(String rev);

  /// hrq 알림 — 종료 완료
  ///
  /// In ko, this message translates to:
  /// **'종료(revision {rev})'**
  String hrqEndedRev(String rev);

  /// hrq 알림 — 정정 완료
  ///
  /// In ko, this message translates to:
  /// **'정정(revision {rev})'**
  String hrqCorrectedRev(String rev);

  /// 장애 정보 이력 구분 BASELINE
  ///
  /// In ko, this message translates to:
  /// **'기존 값(이력 시작)'**
  String get hrqEvtBaseline;

  /// 입력 출처 MANUAL
  ///
  /// In ko, this message translates to:
  /// **'화면 입력'**
  String get hrqSrcManual;

  /// 입력 출처 CSV
  ///
  /// In ko, this message translates to:
  /// **'CSV 업로드'**
  String get hrqSrcCsv;

  /// 입력 출처 SYSTEM
  ///
  /// In ko, this message translates to:
  /// **'시스템'**
  String get hrqSrcSystem;

  /// 입력 출처 BASELINE
  ///
  /// In ko, this message translates to:
  /// **'기존 값'**
  String get hrqSrcBaseline;

  /// CSV 동작 NOCHANGE
  ///
  /// In ko, this message translates to:
  /// **'변경 없음'**
  String get hrqActNoChange;

  /// 월 임금 입력 검사 — 지급액
  ///
  /// In ko, this message translates to:
  /// **'지급액은 0 이상 정수(원)입니다'**
  String get hrqWageErrAmount;

  /// 월 임금 입력 검사 — 근로시간 범위
  ///
  /// In ko, this message translates to:
  /// **'근로시간은 0 초과 744 이하입니다'**
  String get hrqWageErrHours;

  /// 월 임금 입력 검사 — 근로시간 소수
  ///
  /// In ko, this message translates to:
  /// **'근로시간은 소수 1자리까지입니다'**
  String get hrqWageErrHoursDecimal;

  /// 월 임금 입력 검사 — 인가 근거
  ///
  /// In ko, this message translates to:
  /// **'최저임금 적용 제외 인가면 인가 근거(번호 · 일자)를 적어 주세요'**
  String get hrqWageErrExemptBasis;

  /// 장애 인정 기간 — 끝 날짜 없음
  ///
  /// In ko, this message translates to:
  /// **'종료일 없음'**
  String get hrqNoEndDate;

  /// 직원 상태 ACTIVE
  ///
  /// In ko, this message translates to:
  /// **'재직'**
  String get hrqEmpActive;

  /// 직원 상태 LEAVE
  ///
  /// In ko, this message translates to:
  /// **'휴직'**
  String get hrqEmpLeave;

  /// 직원 상태 RESIGN_PLANNED
  ///
  /// In ko, this message translates to:
  /// **'퇴사 예정'**
  String get hrqEmpResignPlanned;

  /// 직원 상태 RESIGNED
  ///
  /// In ko, this message translates to:
  /// **'퇴사'**
  String get hrqEmpResigned;

  /// 자격 상태 표시 — 만료됨
  ///
  /// In ko, this message translates to:
  /// **'만료'**
  String get hrqCredExpired;

  /// 자격 상태 표시 — 승인 대기
  ///
  /// In ko, this message translates to:
  /// **'승인 대기'**
  String get hrqCredPending;

  /// 자격 상태 표시 — 90일 안 만료
  ///
  /// In ko, this message translates to:
  /// **'만료 D-{days}'**
  String hrqCredExpiresIn(String days);

  /// 인력 · 자격 화면 제목
  ///
  /// In ko, this message translates to:
  /// **'인력 · 자격'**
  String get hrqPeopleTitle;

  /// 인력 화면 탭 — 직원 대장
  ///
  /// In ko, this message translates to:
  /// **'직원 대장'**
  String get hrqTabRoster;

  /// 인력 화면 탭 · 표 칸 — 자격
  ///
  /// In ko, this message translates to:
  /// **'자격'**
  String get hrqCredential;

  /// hrq 표 칸 — 분야
  ///
  /// In ko, this message translates to:
  /// **'분야'**
  String get hrqField;

  /// 직원 대장 칸 — 고용 형태
  ///
  /// In ko, this message translates to:
  /// **'고용'**
  String get hrqEmployment;

  /// 직원 대장 칸 — 등록 분야
  ///
  /// In ko, this message translates to:
  /// **'등록 분야'**
  String get hrqRegisteredField;

  /// 직원 대장 값 — 예
  ///
  /// In ko, this message translates to:
  /// **'예'**
  String get hrqYes;

  /// 직원 대장 칸 — 입사일
  ///
  /// In ko, this message translates to:
  /// **'입사'**
  String get hrqHiredOn;

  /// 직원 대장 칸 — 퇴사(예정)일
  ///
  /// In ko, this message translates to:
  /// **'퇴사(예정)'**
  String get hrqResignedOn;

  /// 자격 상태 거르개 — 전체
  ///
  /// In ko, this message translates to:
  /// **'전체'**
  String get hrqAll;

  /// 자격 표 칸 — 자격 번호
  ///
  /// In ko, this message translates to:
  /// **'번호'**
  String get hrqCertNo;

  /// 자격 표 칸 — 취득일
  ///
  /// In ko, this message translates to:
  /// **'취득'**
  String get hrqAcquired;

  /// 자격 표 칸 — 만료일
  ///
  /// In ko, this message translates to:
  /// **'만료'**
  String get hrqExpiresOn;

  /// 자격 표 칸 — 반려 사유
  ///
  /// In ko, this message translates to:
  /// **'반려 사유'**
  String get hrqRejectReason;

  /// 자격 반려 대화상자 제목
  ///
  /// In ko, this message translates to:
  /// **'자격 반려'**
  String get hrqCredRejectTitle;

  /// 등록요건 화면 제목
  ///
  /// In ko, this message translates to:
  /// **'등록요건 (안전진단전문기관)'**
  String get hrqComplianceTitle;

  /// 등록요건 화면 — 기준일 입력
  ///
  /// In ko, this message translates to:
  /// **'기준일'**
  String get hrqBaseDate;

  /// 등록요건 화면 안내 띠
  ///
  /// In ko, this message translates to:
  /// **'⚠️ 예시 기준 — 분야 · 등급별 최소 인원. 퇴사 예정 · 자격 만료를 반영해 1년 앞을 예측합니다.'**
  String get hrqComplianceBanner;

  /// 등록요건 화면 절 제목
  ///
  /// In ko, this message translates to:
  /// **'오늘 충족 현황 (분야 · 등급별) — {date}'**
  String hrqComplianceToday(String date);

  /// 등록요건 — 모두 충족
  ///
  /// In ko, this message translates to:
  /// **'모두 충족'**
  String get hrqAllMet;

  /// 등록요건 — 미달 인원
  ///
  /// In ko, this message translates to:
  /// **'미달 {count}명'**
  String hrqShortBy(String count);

  /// 등록요건 표 칸 — 최소 등급
  ///
  /// In ko, this message translates to:
  /// **'최소 등급'**
  String get hrqMinGrade;

  /// 등록요건 표 칸 — 필요 인원
  ///
  /// In ko, this message translates to:
  /// **'필요'**
  String get hrqRequired;

  /// 등록요건 표 칸 — 배정 사번
  ///
  /// In ko, this message translates to:
  /// **'배정 사번'**
  String get hrqAssignedEmpNos;

  /// 등록요건 표 칸 — 부족 인원
  ///
  /// In ko, this message translates to:
  /// **'부족'**
  String get hrqShortage;

  /// 등록요건 표 칸 — 판정
  ///
  /// In ko, this message translates to:
  /// **'판정'**
  String get hrqVerdict;

  /// 등록요건 표 칸 — 법령 근거
  ///
  /// In ko, this message translates to:
  /// **'근거'**
  String get hrqBasis;

  /// 등록요건 화면 — 1년 예측 절 제목
  ///
  /// In ko, this message translates to:
  /// **'1년 예측 (변화점: 퇴사 예정일 · 자격 만료 · 등급 변경 · 규칙 시행일)'**
  String get hrqForecastTitle;

  /// 등록요건 — 예측 기간 안 미달 없음
  ///
  /// In ko, this message translates to:
  /// **'기간 내 미달 없음'**
  String get hrqNoShortfall;

  /// 등록요건 — 첫 미달 날짜
  ///
  /// In ko, this message translates to:
  /// **'첫 미달 {date}'**
  String hrqFirstShortfall(String date);

  /// 차트 세로 축 단위 — 명
  ///
  /// In ko, this message translates to:
  /// **'명'**
  String get hrqUnitPersons;

  /// 예측 차트 계열 — 필요 인원
  ///
  /// In ko, this message translates to:
  /// **'필요 인원(명)'**
  String get hrqSeriesRequired;

  /// 예측 차트 계열 — 미달 인원
  ///
  /// In ko, this message translates to:
  /// **'미달 인원(명)'**
  String get hrqSeriesShort;

  /// 예측 표 칸 — 변화점 날짜
  ///
  /// In ko, this message translates to:
  /// **'변화점'**
  String get hrqChangePoint;

  /// 월 마감 화면 제목
  ///
  /// In ko, this message translates to:
  /// **'HRQ 월 마감 (타임시트 인·일)'**
  String get hrqMonthCloseTitle;

  /// 월 마감 대화상자 제목
  ///
  /// In ko, this message translates to:
  /// **'월 마감 실행 (ADMIN)'**
  String get hrqMonthCloseRunTitle;

  /// 월 마감 대화상자 — 월 입력 칸
  ///
  /// In ko, this message translates to:
  /// **'월(yyyy-MM)'**
  String get hrqMonthYm;

  /// 월 마감 대화상자 버튼 — 마감
  ///
  /// In ko, this message translates to:
  /// **'마감'**
  String get hrqCloseSubmit;

  /// 월 마감 완료 알림
  ///
  /// In ko, this message translates to:
  /// **'{ym} 마감 — {mandays} 인·일 · 잠금 {locked}건'**
  String hrqMonthClosedMsg(String ym, String mandays, String locked);

  /// 월 마감 버튼
  ///
  /// In ko, this message translates to:
  /// **'월 마감 실행'**
  String get hrqMonthCloseRun;

  /// 월 마감 화면 안내 띠
  ///
  /// In ko, this message translates to:
  /// **'마감한 달의 타임시트는 잠기고(LOCKED), 고치면 다음 열린 달에 조정으로 들어갑니다. 마감 소식은 CST 가 받아 인·일 대사만 합니다(원장에 다시 적지 않음).'**
  String get hrqMonthCloseBanner;

  /// 월 마감 화면 절 제목
  ///
  /// In ko, this message translates to:
  /// **'월 마감 이력'**
  String get hrqMonthCloseHistory;

  /// 월 마감 표 칸 — 월
  ///
  /// In ko, this message translates to:
  /// **'월'**
  String get hrqMonth;

  /// 월 마감 상태 OPEN
  ///
  /// In ko, this message translates to:
  /// **'열림'**
  String get hrqStOpen;

  /// 월 마감 상태 CLOSED
  ///
  /// In ko, this message translates to:
  /// **'마감'**
  String get hrqStClosed;

  /// 월 마감 상태 REOPENED
  ///
  /// In ko, this message translates to:
  /// **'재오픈'**
  String get hrqStReopened;

  /// 월 마감 표 칸 — 인·일
  ///
  /// In ko, this message translates to:
  /// **'인·일'**
  String get hrqMandays;

  /// 월 마감 표 칸 — 마감 시각
  ///
  /// In ko, this message translates to:
  /// **'마감'**
  String get hrqClosedAt;

  /// 월 마감 표 칸 — 재오픈 시각
  ///
  /// In ko, this message translates to:
  /// **'재오픈'**
  String get hrqReopenedAt;

  /// 월 재오픈 대화상자 제목
  ///
  /// In ko, this message translates to:
  /// **'재오픈 — {ym}'**
  String hrqReopenTitle(String ym);

  /// 월 재오픈 버튼 · 알림
  ///
  /// In ko, this message translates to:
  /// **'재오픈'**
  String get hrqReopen;

  /// 타임시트 — 행 추가 버튼 · 대화상자 제목
  ///
  /// In ko, this message translates to:
  /// **'행 추가'**
  String get hrqTsAddRow;

  /// 타임시트 칸 — 프로젝트
  ///
  /// In ko, this message translates to:
  /// **'프로젝트'**
  String get hrqProject;

  /// 타임시트 칸 — 일자
  ///
  /// In ko, this message translates to:
  /// **'일자'**
  String get hrqDate;

  /// 타임시트 칸 — 작업 종류
  ///
  /// In ko, this message translates to:
  /// **'작업'**
  String get hrqWork;

  /// 타임시트 칸 — 시간
  ///
  /// In ko, this message translates to:
  /// **'시간'**
  String get hrqHours;

  /// 타임시트 행 추가 대화상자 버튼
  ///
  /// In ko, this message translates to:
  /// **'추가'**
  String get hrqAdd;

  /// 타임시트 화면 제목(ISO 주)
  ///
  /// In ko, this message translates to:
  /// **'타임시트 {week}'**
  String hrqTsTitle(String week);

  /// 타임시트 — 이전 주
  ///
  /// In ko, this message translates to:
  /// **'이전 주'**
  String get hrqPrevWeek;

  /// 타임시트 — 이번 주
  ///
  /// In ko, this message translates to:
  /// **'이번 주'**
  String get hrqThisWeek;

  /// 타임시트 — 다음 주
  ///
  /// In ko, this message translates to:
  /// **'다음 주'**
  String get hrqNextWeek;

  /// 타임시트 — 주간 입력 절 제목
  ///
  /// In ko, this message translates to:
  /// **'주간 입력 (열린 항목 = 임시저장 · 제출) — 합계 {total}시간'**
  String hrqTsWeekInput(String total);

  /// 타임시트 — 임시저장 알림
  ///
  /// In ko, this message translates to:
  /// **'임시저장 {count}건'**
  String hrqTsDraftSaved(String count);

  /// 타임시트 — 임시저장 버튼
  ///
  /// In ko, this message translates to:
  /// **'임시저장'**
  String get hrqTsDraft;

  /// 타임시트 — 제출 알림
  ///
  /// In ko, this message translates to:
  /// **'제출 {count}건 → PM 승인 대기'**
  String hrqTsSubmitted(String count);

  /// 타임시트 — 제출 버튼
  ///
  /// In ko, this message translates to:
  /// **'제출'**
  String get hrqTsSubmit;

  /// 타임시트 — 빈 표
  ///
  /// In ko, this message translates to:
  /// **'입력한 행이 없습니다'**
  String get hrqTsNoRows;

  /// 타임시트 — 행 삭제 도움말
  ///
  /// In ko, this message translates to:
  /// **'행 삭제'**
  String get hrqTsDeleteRow;

  /// 타임시트 — 승인 절 제목
  ///
  /// In ko, this message translates to:
  /// **'승인 · 정정 (PM · ADMIN) — 선택 {count}'**
  String hrqTsApproveSection(String count);

  /// 타임시트 — 제출분 전체 선택
  ///
  /// In ko, this message translates to:
  /// **'제출분 전체 선택'**
  String get hrqTsSelectAll;

  /// 타임시트 — 승인 알림
  ///
  /// In ko, this message translates to:
  /// **'승인 {count}건'**
  String hrqTsApproved(String count);

  /// 타임시트 — 닫힌 항목 절 제목
  ///
  /// In ko, this message translates to:
  /// **'승인 · 마감 · 정정된 항목'**
  String get hrqTsClosedSection;

  /// 타임시트 정정 대화상자 제목
  ///
  /// In ko, this message translates to:
  /// **'정정 — {date} {project}'**
  String hrqTsCorrectTitle(String date, String project);

  /// 타임시트 정정 — 새 시간
  ///
  /// In ko, this message translates to:
  /// **'새 시간'**
  String get hrqTsNewHours;

  /// 타임시트 정정 — 마감 월 조정
  ///
  /// In ko, this message translates to:
  /// **'마감 월 조정(다음 열린 달에 반영)'**
  String get hrqTsAdjustment;

  /// 타임시트 정정 알림
  ///
  /// In ko, this message translates to:
  /// **'정정 Rev.{rev} — {status}'**
  String hrqTsCorrected(String rev, String status);

  /// 타임시트 — 리비전 이력 대화상자
  ///
  /// In ko, this message translates to:
  /// **'리비전 이력'**
  String get hrqRevisionHistory;

  /// 장애 정보 화면 안내 띠
  ///
  /// In ko, this message translates to:
  /// **'장애 정보는 민감정보입니다. 장애 정도는 암호화해 저장하고, 목록에는 보이지 않습니다. 목록 · 상세 · 근거 문서를 열 때마다 조회 기록(감사 로그)이 남습니다.'**
  String get hrqDisBanner;

  /// 장애 정보 — 목록 절 제목(열기 전)
  ///
  /// In ko, this message translates to:
  /// **'등록된 사람'**
  String get hrqDisRegisteredPeople;

  /// 장애 정보 — 목록 열기 확인
  ///
  /// In ko, this message translates to:
  /// **'장애 정보 목록을 엽니다. 조회 기록이 남습니다. 열까요?'**
  String get hrqDisOpenConfirm;

  /// 장애 정보 — 목록 열기 버튼
  ///
  /// In ko, this message translates to:
  /// **'목록 열기(조회 기록 남음)'**
  String get hrqDisOpenList;

  /// 장애 정보 — 목록 절 제목
  ///
  /// In ko, this message translates to:
  /// **'등록된 사람 {count}명'**
  String hrqDisRegisteredCount(String count);

  /// 장애 정보 — 빈 목록
  ///
  /// In ko, this message translates to:
  /// **'등록된 장애 정보가 없습니다'**
  String get hrqDisEmpty;

  /// 장애 정보 상세 — 등록 안 됨
  ///
  /// In ko, this message translates to:
  /// **'등록된 장애 정보가 없습니다.'**
  String get hrqDisEmptySentence;

  /// 장애 정보 표 칸 — 인정 끝
  ///
  /// In ko, this message translates to:
  /// **'인정 끝'**
  String get hrqRecognizedTo;

  /// 장애 정보 상태 — 유효
  ///
  /// In ko, this message translates to:
  /// **'유효'**
  String get hrqDisValid;

  /// 장애 정보 상태 — 종료 · 시작 전
  ///
  /// In ko, this message translates to:
  /// **'종료 · 시작 전'**
  String get hrqDisInactive;

  /// 장애 정보 — 상세 버튼
  ///
  /// In ko, this message translates to:
  /// **'상세'**
  String get hrqDetail;

  /// 장애 정보 상세 절 제목
  ///
  /// In ko, this message translates to:
  /// **'{empNo} {name} 장애 정보(조회 기록됨)'**
  String hrqDisDetailTitle(String empNo, String name);

  /// 장애 정보 — 장애 정도
  ///
  /// In ko, this message translates to:
  /// **'장애 정도'**
  String get hrqSeverity;

  /// 장애 정보 — 인정 기간
  ///
  /// In ko, this message translates to:
  /// **'인정 기간'**
  String get hrqRecognizedPeriod;

  /// 장애 정보 상세 — 이력 제목
  ///
  /// In ko, this message translates to:
  /// **'이력(덮어쓰지 않고 쌓임)'**
  String get hrqDisHistoryTitle;

  /// 장애 정보 상세 — 빈 이력
  ///
  /// In ko, this message translates to:
  /// **'이력 없음'**
  String get hrqNoHistory;

  /// 장애 정보 이력 칸 — 구분
  ///
  /// In ko, this message translates to:
  /// **'구분'**
  String get hrqKind;

  /// 장애 정보 상세 — 빈 근거 문서
  ///
  /// In ko, this message translates to:
  /// **'올린 근거 문서가 없습니다'**
  String get hrqDisNoEvidence;

  /// 근거 문서 칸 — 파일
  ///
  /// In ko, this message translates to:
  /// **'파일'**
  String get hrqFile;

  /// 근거 문서 칸 — 형식
  ///
  /// In ko, this message translates to:
  /// **'형식'**
  String get hrqFormat;

  /// 근거 문서 칸 — 크기
  ///
  /// In ko, this message translates to:
  /// **'크기(byte)'**
  String get hrqSizeBytes;

  /// 근거 문서 칸 — 올린 시각
  ///
  /// In ko, this message translates to:
  /// **'올린 시각'**
  String get hrqUploadedAt;

  /// 근거 문서 — 받기 버튼
  ///
  /// In ko, this message translates to:
  /// **'받기'**
  String get hrqDownload;

  /// 장애 정보 입력 칸 — 인정 시작일
  ///
  /// In ko, this message translates to:
  /// **'인정 시작일'**
  String get hrqRecognizedOn;

  /// 장애 정보 입력 칸 — 인정 끝
  ///
  /// In ko, this message translates to:
  /// **'인정 끝(없으면 빈칸)'**
  String get hrqValidToField;

  /// 장애 정보 입력 칸 — 근거 문서 올리기
  ///
  /// In ko, this message translates to:
  /// **'근거 문서 파일도 올리기(PDF · PNG · JPEG, 5 MB 이하)'**
  String get hrqAttachEvidence;

  /// 장애 정보 수정 — 사유 칸
  ///
  /// In ko, this message translates to:
  /// **'수정 사유'**
  String get hrqEditReason;

  /// 근거 문서 올림 알림
  ///
  /// In ko, this message translates to:
  /// **'근거 문서 저장(암호화)'**
  String get hrqEvidenceSaved;

  /// 장애 정보 등록 대화상자 제목
  ///
  /// In ko, this message translates to:
  /// **'장애 정보 등록'**
  String get hrqDisRegisterTitle;

  /// 장애 정보 등록 대화상자 안내
  ///
  /// In ko, this message translates to:
  /// **'장애 정도는 암호화해 저장합니다. 등록 뒤 고치면 이력이 남습니다.'**
  String get hrqDisRegisterNote;

  /// 장애 정보 수정 대화상자 제목
  ///
  /// In ko, this message translates to:
  /// **'장애 정보 수정'**
  String get hrqDisEditTitle;

  /// 장애 정보 수정 대화상자 안내
  ///
  /// In ko, this message translates to:
  /// **'지금 값은 이력에 남고 새 revision 이 생깁니다.'**
  String get hrqDisEditNote;

  /// 장애 인정 종료 대화상자 제목
  ///
  /// In ko, this message translates to:
  /// **'장애 인정 종료'**
  String get hrqDisEndTitle;

  /// 장애 인정 종료 — 종료일 칸
  ///
  /// In ko, this message translates to:
  /// **'종료일(이날까지 장애인으로 셈)'**
  String get hrqDisEndOn;

  /// 장애 인정 종료 — 사유 칸
  ///
  /// In ko, this message translates to:
  /// **'종료 사유'**
  String get hrqEndReason;

  /// CSV 업로드 — 입력 화면으로
  ///
  /// In ko, this message translates to:
  /// **'입력 화면으로'**
  String get hrqImpGoInput;

  /// CSV 업로드 — 1단계 절 제목
  ///
  /// In ko, this message translates to:
  /// **'1. 종류 · 파일'**
  String get hrqImpStep1;

  /// CSV 업로드 — 월 임금 칸 안내
  ///
  /// In ko, this message translates to:
  /// **'칸: {columns}. 이미 있는 달은 정정이라 correction_reason 필수. 적용 제외 인가(true)면 exempt_basis 필수.'**
  String hrqImpWageHelp(String columns);

  /// CSV 업로드 — 장애 정보 칸 안내
  ///
  /// In ko, this message translates to:
  /// **'칸: {columns}. severity = SEVERE(중증) · MILD(경증). 이미 등록된 사람은 수정이라 reason 필수. 근거 문서는 CSV 로 못 올립니다 — 장애 정보 입력 화면에서 올리세요.'**
  String hrqImpDisHelp(String columns);

  /// CSV 업로드 — 양식 받기
  ///
  /// In ko, this message translates to:
  /// **'양식 받기'**
  String get hrqImpTemplate;

  /// CSV 업로드 — 파일 고르기
  ///
  /// In ko, this message translates to:
  /// **'파일 고르기'**
  String get hrqImpPick;

  /// CSV 업로드 — 내용 입력 칸
  ///
  /// In ko, this message translates to:
  /// **'CSV 내용(파일을 고르거나 붙여 넣기)'**
  String get hrqImpTextLabel;

  /// CSV 업로드 — 수식 경고
  ///
  /// In ko, this message translates to:
  /// **'⚠️ 수식처럼 보이는 칸이 있는 줄: {lines} — 서버가 이 줄을 오류로 돌려줍니다'**
  String hrqImpFormulaWarn(String lines);

  /// CSV 업로드 — 미리보기 버튼
  ///
  /// In ko, this message translates to:
  /// **'미리보기'**
  String get hrqImpPreview;

  /// CSV 업로드 — 2단계 절 제목
  ///
  /// In ko, this message translates to:
  /// **'2. 미리보기 — {kind} {rows}행 · 정상 {ok} · 오류 {errors}'**
  String hrqImpStep2(String kind, String rows, String ok, String errors);

  /// CSV 업로드 — 확정 버튼
  ///
  /// In ko, this message translates to:
  /// **'확정'**
  String get hrqImpConfirm;

  /// CSV 업로드 — 폐기 버튼 · 알림
  ///
  /// In ko, this message translates to:
  /// **'폐기'**
  String get hrqImpDiscard;

  /// CSV 업로드 — 오류 안내 띠
  ///
  /// In ko, this message translates to:
  /// **'오류 행 {count}개 — 파일을 고친 뒤 다시 미리보기 하세요. 오류가 있으면 확정할 수 없습니다.'**
  String hrqImpErrBanner(String count);

  /// CSV 업로드 — 행 수
  ///
  /// In ko, this message translates to:
  /// **'{count}행'**
  String hrqImpRows(String count);

  /// CSV 미리보기 칸 — 줄 번호
  ///
  /// In ko, this message translates to:
  /// **'줄'**
  String get hrqImpLine;

  /// CSV 미리보기 칸 — 동작
  ///
  /// In ko, this message translates to:
  /// **'동작'**
  String get hrqImpAction;

  /// CSV 미리보기 칸 — 요약
  ///
  /// In ko, this message translates to:
  /// **'요약'**
  String get hrqImpSummary;

  /// CSV 업로드 — 파일 읽음 알림
  ///
  /// In ko, this message translates to:
  /// **'{file} 읽음 — 미리보기를 누르세요'**
  String hrqImpFileRead(String file);

  /// CSV 업로드 — 미리보기 알림
  ///
  /// In ko, this message translates to:
  /// **'미리보기 {rows}행 · 오류 {errors}'**
  String hrqImpPreviewMsg(String rows, String errors);

  /// CSV 업로드 — 미리보기 완료 메시지
  ///
  /// In ko, this message translates to:
  /// **'미리보기 완료 — 오류 {errors}행'**
  String hrqImpPreviewDone(String errors);

  /// CSV 업로드 — 확정 확인
  ///
  /// In ko, this message translates to:
  /// **'{count}행을 저장합니다. 이력이 남고 되돌리려면 다시 정정해야 합니다. 확정할까요?'**
  String hrqImpConfirmAsk(String count);

  /// CSV 업로드 — 확정 알림
  ///
  /// In ko, this message translates to:
  /// **'확정 {applied}'**
  String hrqImpConfirmed(String applied);

  /// CSV 업로드 — 확정 메시지
  ///
  /// In ko, this message translates to:
  /// **'확정 — {applied}'**
  String hrqImpConfirmedMsg(String applied);

  /// CSV 업로드 — 폐기 메시지
  ///
  /// In ko, this message translates to:
  /// **'미리보기를 폐기했습니다(서버에 남은 사본도 지움)'**
  String get hrqImpDiscarded;

  /// CSV 업로드 — 적용 결과 한 항목
  ///
  /// In ko, this message translates to:
  /// **'{action} {count}행'**
  String hrqImpAppliedItem(String action, String count);

  /// 월 임금 — 앞 달
  ///
  /// In ko, this message translates to:
  /// **'앞 달'**
  String get hrqPrevMonth;

  /// 월 임금 — 다음 달
  ///
  /// In ko, this message translates to:
  /// **'다음 달'**
  String get hrqNextMonth;

  /// 월 임금 — 귀속 연월 표시
  ///
  /// In ko, this message translates to:
  /// **'{ym} 귀속'**
  String hrqWageYmFor(String ym);

  /// 월 임금 — 절 제목
  ///
  /// In ko, this message translates to:
  /// **'{ym} 재직자 {count}명 · 임금 없음 {missing}명'**
  String hrqWageSection(String ym, String count, String missing);

  /// 월 임금 칸 — 최저임금 적용 제외 인가
  ///
  /// In ko, this message translates to:
  /// **'적용 제외 인가'**
  String get hrqWageExempt;

  /// 월 임금 값 · 칸 — 인가
  ///
  /// In ko, this message translates to:
  /// **'인가'**
  String get hrqExemptShort;

  /// 월 임금 칸 — 변경 시각
  ///
  /// In ko, this message translates to:
  /// **'변경 시각'**
  String get hrqUpdatedAt;

  /// 월 임금 입력 칸 — 근로시간
  ///
  /// In ko, this message translates to:
  /// **'근로시간(소정 + 유급, 시간)'**
  String get hrqPaidHoursField;

  /// 월 임금 입력 칸 — 적용 제외 인가
  ///
  /// In ko, this message translates to:
  /// **'최저임금 적용 제외 인가(최저임금법 제7조)'**
  String get hrqMinWageExemptField;

  /// 월 임금 입력 칸 — 인가 근거
  ///
  /// In ko, this message translates to:
  /// **'인가 근거(인가 번호 · 일자 — 인가면 필수)'**
  String get hrqExemptBasisField;

  /// 월 임금 입력 칸 — 근거 메모
  ///
  /// In ko, this message translates to:
  /// **'근거(급여대장 등)'**
  String get hrqBasisNoteField;

  /// 월 임금 정정 — 사유 칸
  ///
  /// In ko, this message translates to:
  /// **'정정 사유'**
  String get hrqCorrectReason;

  /// 월 임금 등록 대화상자 제목
  ///
  /// In ko, this message translates to:
  /// **'{empNo} {ym} 임금 등록'**
  String hrqWageRegisterTitle(String empNo, String ym);

  /// 월 임금 정정 대화상자 제목
  ///
  /// In ko, this message translates to:
  /// **'{empNo} {ym} 임금 정정'**
  String hrqWageCorrectTitle(String empNo, String ym);

  /// 월 임금 정정 대화상자 안내
  ///
  /// In ko, this message translates to:
  /// **'지금 값은 이력에 남고 revision {rev} 이 생깁니다.'**
  String hrqWageCorrectNote(String rev);

  /// 월 임금 이력 대화상자 제목
  ///
  /// In ko, this message translates to:
  /// **'{empNo} {ym} 임금 이력'**
  String hrqWageHistoryTitle(String empNo, String ym);

  /// 표준사업장 요건 MIN_DISABLED_COUNT
  ///
  /// In ko, this message translates to:
  /// **'장애인 근로자 수'**
  String get hrqSwChkDisabledCount;

  /// 표준사업장 요건 MIN_DISABLED_RATIO
  ///
  /// In ko, this message translates to:
  /// **'장애인 비율(상시근로자 중)'**
  String get hrqSwChkDisabledRatio;

  /// 표준사업장 요건 MIN_SEVERE_SHARE
  ///
  /// In ko, this message translates to:
  /// **'중증 비율(장애인 중)'**
  String get hrqSwChkSevereShare;

  /// 표준사업장 요건 MIN_SEVERE_COUNT_RATIO
  ///
  /// In ko, this message translates to:
  /// **'중증장애인 수(상시근로자 대비)'**
  String get hrqSwChkSevereCountRatio;

  /// 표준사업장 요건 MIN_WAGE_HOURLY
  ///
  /// In ko, this message translates to:
  /// **'최저임금 미만 지급 인원'**
  String get hrqSwChkMinWage;

  /// 표준사업장 판정 UNKNOWN
  ///
  /// In ko, this message translates to:
  /// **'판단 불가'**
  String get hrqSwUnknown;

  /// 표준사업장 판정 EXEMPT
  ///
  /// In ko, this message translates to:
  /// **'적용 제외'**
  String get hrqSwExempt;

  /// 표준사업장 요건 값 — 장애인 비율(필요 인원 있음)
  ///
  /// In ko, this message translates to:
  /// **'{actual} · 필요 {required}명 (기준 {threshold}, 소수점 버림)'**
  String hrqSwValRatioReq(String actual, String required, String threshold);

  /// 표준사업장 요건 값 — 중증장애인 수
  ///
  /// In ko, this message translates to:
  /// **'{actual}명 (필요 {required}명 · 상시근로자 × {threshold} + 구간 가산)'**
  String hrqSwValSevereCount(String actual, String required, String threshold);

  /// 표준사업장 요건 값 — 비율
  ///
  /// In ko, this message translates to:
  /// **'{actual} (기준 {threshold} 이상)'**
  String hrqSwValRatio(String actual, String threshold);

  /// 표준사업장 요건 값 — 최저임금 미만 인원
  ///
  /// In ko, this message translates to:
  /// **'{actual}명 (시간급 기준 {threshold}원)'**
  String hrqSwValWage(String actual, String threshold);

  /// 표준사업장 요건 값 — 인원
  ///
  /// In ko, this message translates to:
  /// **'{actual}명 (기준 {threshold}명 이상)'**
  String hrqSwValCount(String actual, String threshold);

  /// 표준사업장 상시근로자 구간 — 이상
  ///
  /// In ko, this message translates to:
  /// **'{min}명 이상'**
  String hrqSwBandMin(String min);

  /// 표준사업장 상시근로자 구간 — 범위
  ///
  /// In ko, this message translates to:
  /// **'{min}~{max}명'**
  String hrqSwBandRange(String min, String max);

  /// 표준사업장 화면 제목
  ///
  /// In ko, this message translates to:
  /// **'표준사업장 고용 지표'**
  String get hrqSwTitle;

  /// 표준사업장 — 자료 없음
  ///
  /// In ko, this message translates to:
  /// **'계산할 달이 없습니다.'**
  String get hrqSwNoMonths;

  /// 표준사업장 — 기준값 미확인 안내 띠
  ///
  /// In ko, this message translates to:
  /// **'⚠️ 확인 필요 — 요건 수치(인원 · 비율 · 최저임금)는 법령 · 고시 원문과 대조하기 전 값입니다. 판정은 참고용입니다. 재직자는 월말 재직 인원으로 셉니다(법령의 상시근로자 산정과 다를 수 있음).'**
  String get hrqSwUnverifiedBanner;

  /// 표준사업장 — 최근 달 절 제목
  ///
  /// In ko, this message translates to:
  /// **'{ym} 현황'**
  String hrqSwMonthStatus(String ym);

  /// 표준사업장 — 종합 판정 배지
  ///
  /// In ko, this message translates to:
  /// **'종합 {status}'**
  String hrqSwOverallBadge(String status);

  /// 표준사업장 월별 표 칸 — 종합
  ///
  /// In ko, this message translates to:
  /// **'종합'**
  String get hrqSwOverall;

  /// 표준사업장 KPI — 상시근로자
  ///
  /// In ko, this message translates to:
  /// **'상시근로자'**
  String get hrqSwHeadcount;

  /// 표준사업장 KPI — 장애인 근로자
  ///
  /// In ko, this message translates to:
  /// **'장애인 근로자'**
  String get hrqSwDisabledWorkers;

  /// 표준사업장 KPI · 칸 — 최저임금 미만
  ///
  /// In ko, this message translates to:
  /// **'최저임금 미만'**
  String get hrqSwBelowMin;

  /// 표준사업장 KPI — 임금 자료 없음
  ///
  /// In ko, this message translates to:
  /// **'임금 자료 없음'**
  String get hrqSwWageMissing;

  /// 표준사업장 — 요건별 판정 절 제목
  ///
  /// In ko, this message translates to:
  /// **'요건별 판정'**
  String get hrqSwChecksTitle;

  /// 표준사업장 요건 한 줄 — 화면 낭독기 문장
  ///
  /// In ko, this message translates to:
  /// **'{label}: {value}, {status}'**
  String hrqSwCheckSemantics(String label, String value, String status);

  /// 표준사업장 요건 한 줄 — 화면 낭독기 문장(기준값 미확인)
  ///
  /// In ko, this message translates to:
  /// **'{label}: {value}, {status}, 기준값 확인 필요'**
  String hrqSwCheckSemanticsUnverified(
    String label,
    String value,
    String status,
  );

  /// 표준사업장 — 기준값 확인 필요 배지
  ///
  /// In ko, this message translates to:
  /// **'⚠️ 확인 필요'**
  String get hrqSwNeedsCheck;

  /// 표준사업장 — 추이 절 제목
  ///
  /// In ko, this message translates to:
  /// **'월별 추이'**
  String get hrqSwTrend;

  /// 표준사업장 차트 세로 축
  ///
  /// In ko, this message translates to:
  /// **'비율(%)'**
  String get hrqSwRatioPct;

  /// 표준사업장 차트 계열 — 장애인 비율
  ///
  /// In ko, this message translates to:
  /// **'장애인 비율(%)'**
  String get hrqSwDisabledRatioPct;

  /// 표준사업장 차트 계열 — 중증 비율
  ///
  /// In ko, this message translates to:
  /// **'중증 비율(%)'**
  String get hrqSwSevereSharePct;

  /// 표준사업장 — 월별 표 절 제목
  ///
  /// In ko, this message translates to:
  /// **'월별 표'**
  String get hrqSwMonthlyTable;

  /// 표준사업장 월별 표 칸 — 재직
  ///
  /// In ko, this message translates to:
  /// **'재직'**
  String get hrqSwEmployed;

  /// 표준사업장 월별 표 칸 — 장애인
  ///
  /// In ko, this message translates to:
  /// **'장애인'**
  String get hrqSwDisabled;

  /// 표준사업장 월별 표 칸 — 장애인 비율
  ///
  /// In ko, this message translates to:
  /// **'장애인 비율'**
  String get hrqSwDisabledRatio;

  /// 표준사업장 월별 표 칸 — 중증 비율
  ///
  /// In ko, this message translates to:
  /// **'중증 비율'**
  String get hrqSwSevereShare;

  /// 표준사업장 — 개인별 명단 버튼
  ///
  /// In ko, this message translates to:
  /// **'명단'**
  String get hrqSwRoster;

  /// 표준사업장 — 기준값 절 제목
  ///
  /// In ko, this message translates to:
  /// **'요건 기준값(시행일별)'**
  String get hrqSwRulesTitle;

  /// 표준사업장 기준값 칸 — 항목
  ///
  /// In ko, this message translates to:
  /// **'항목'**
  String get hrqSwItem;

  /// 표준사업장 기준값 칸 — 시행일
  ///
  /// In ko, this message translates to:
  /// **'시행일'**
  String get hrqSwEffectiveFrom;

  /// 표준사업장 기준값 칸 — 상시근로자 구간
  ///
  /// In ko, this message translates to:
  /// **'상시 구간'**
  String get hrqSwBand;

  /// 표준사업장 기준값 칸 — 값
  ///
  /// In ko, this message translates to:
  /// **'값'**
  String get hrqSwValue;

  /// 표준사업장 기준값 칸 — 가산 인원
  ///
  /// In ko, this message translates to:
  /// **'가산'**
  String get hrqSwPlus;

  /// 표준사업장 기준값 — 가산 인원 값
  ///
  /// In ko, this message translates to:
  /// **'+{count}명'**
  String hrqSwPlusPersons(String count);

  /// 표준사업장 기준값 칸 — 단위
  ///
  /// In ko, this message translates to:
  /// **'단위'**
  String get hrqSwUnit;

  /// 표준사업장 기준값 칸 — 확인
  ///
  /// In ko, this message translates to:
  /// **'확인'**
  String get hrqSwVerified;

  /// 표준사업장 기준값 — 확인한 날
  ///
  /// In ko, this message translates to:
  /// **'확인됨 {date}'**
  String hrqSwVerifiedOn(String date);

  /// 표준사업장 기준값 칸 — 조문
  ///
  /// In ko, this message translates to:
  /// **'조문'**
  String get hrqSwArticle;

  /// 표준사업장 기준값 칸 — 근거 메모
  ///
  /// In ko, this message translates to:
  /// **'근거 메모'**
  String get hrqSwSourceNote;

  /// 표준사업장 — 개인별 명단 절 제목
  ///
  /// In ko, this message translates to:
  /// **'{ym} 개인별 명단(이름 가림 · 조회 기록됨)'**
  String hrqSwRosterTitle(String ym);

  /// 표준사업장 명단 칸 — 장애
  ///
  /// In ko, this message translates to:
  /// **'장애'**
  String get hrqSwDisability;

  /// 표준사업장 명단 칸 — 최저임금
  ///
  /// In ko, this message translates to:
  /// **'최저임금'**
  String get hrqSwMinWage;

  /// 표준사업장 — 명단 열기 확인
  ///
  /// In ko, this message translates to:
  /// **'개인별 명단에는 장애 정보가 있습니다. 열면 조회 기록(감사 로그)이 남습니다. 열까요?'**
  String get hrqSwRosterConfirm;

  /// aip_page 화면 제목
  ///
  /// In ko, this message translates to:
  /// **'AI Job · 모델'**
  String get aipPageTitle;

  /// aip_page Job 상태 거르기 칩(전체)
  ///
  /// In ko, this message translates to:
  /// **'전체'**
  String get aipAll;

  /// aip_page Job 이벤트 JSON 대화상자 제목
  ///
  /// In ko, this message translates to:
  /// **'Job {id} 이벤트'**
  String aipJobEvents(String id);

  /// aip_page 표 칸(서비스)
  ///
  /// In ko, this message translates to:
  /// **'서비스'**
  String get aipColService;

  /// aip_page 표 칸(상태)
  ///
  /// In ko, this message translates to:
  /// **'상태'**
  String get aipColStatus;

  /// aip_page Job 표 칸(시도 횟수)
  ///
  /// In ko, this message translates to:
  /// **'시도'**
  String get aipColAttempts;

  /// aip_page Job 표 칸(진행률)
  ///
  /// In ko, this message translates to:
  /// **'진행'**
  String get aipColProgress;

  /// aip_page Job 표 칸(대기 시각)
  ///
  /// In ko, this message translates to:
  /// **'대기 시각'**
  String get aipColQueuedAt;

  /// aip_page Job 표 칸(오류 코드)
  ///
  /// In ko, this message translates to:
  /// **'오류'**
  String get aipColError;

  /// aip_page Job 취소 완료 알림
  ///
  /// In ko, this message translates to:
  /// **'취소 요청'**
  String get aipCancelRequested;

  /// aip_page Job 취소 버튼
  ///
  /// In ko, this message translates to:
  /// **'취소'**
  String get aipCancel;

  /// aip_page 모델 레지스트리 탭 · 절 제목
  ///
  /// In ko, this message translates to:
  /// **'모델 레지스트리'**
  String get aipModelRegistry;

  /// aip_page 표 칸(모델)
  ///
  /// In ko, this message translates to:
  /// **'모델'**
  String get aipColModel;

  /// aip_page 모델 표 칸(기반 모델)
  ///
  /// In ko, this message translates to:
  /// **'기반'**
  String get aipColBase;

  /// aip_page 모델 표 칸(단계)
  ///
  /// In ko, this message translates to:
  /// **'단계'**
  String get aipColStage;

  /// aip_page 모델 표 칸(QA 승인)
  ///
  /// In ko, this message translates to:
  /// **'QA 승인'**
  String get aipColQaApproval;

  /// aip_page 모델 표 칸(EXEC 승인)
  ///
  /// In ko, this message translates to:
  /// **'EXEC 승인'**
  String get aipColExecApproval;

  /// aip_page 모델 표 칸(배포 별칭)
  ///
  /// In ko, this message translates to:
  /// **'별칭(서비스 · 트래픽)'**
  String get aipColAliases;

  /// aip_page 모델 표 칸(다음 단계 목록)
  ///
  /// In ko, this message translates to:
  /// **'다음'**
  String get aipColNext;

  /// aip_page 모델 승인 완료 알림. approver = 역할 코드, to = 단계 코드
  ///
  /// In ko, this message translates to:
  /// **'{approver} 승인 ({to})'**
  String aipApprovedMsg(String approver, String to);

  /// aip_page 모델 승인 버튼. approver = 역할 코드(QA · EXEC)
  ///
  /// In ko, this message translates to:
  /// **'{approver} 승인'**
  String aipApproveButton(String approver);

  /// aip_page 단계 전이 대화상자 제목. model = 모델 이름 버전
  ///
  /// In ko, this message translates to:
  /// **'단계 전이 — {model}'**
  String aipPromoteTitle(String model);

  /// aip_page 단계 전이 입력 칸
  ///
  /// In ko, this message translates to:
  /// **'다음 단계'**
  String get aipNextStage;

  /// aip_page 단계 전이 입력 칸(canary 비율)
  ///
  /// In ko, this message translates to:
  /// **'canary 트래픽(%)'**
  String get aipCanaryTraffic;

  /// aip_page 단계 전이 대화상자 버튼
  ///
  /// In ko, this message translates to:
  /// **'전이'**
  String get aipPromoteSubmit;

  /// aip_page 모델 행 단계 전이 버튼
  ///
  /// In ko, this message translates to:
  /// **'단계 전이…'**
  String get aipPromoteButton;

  /// aip_page AI 제안 탭 · 절 제목
  ///
  /// In ko, this message translates to:
  /// **'AI 제안'**
  String get aipSuggestions;

  /// aip_page AI 제안 칩(결정 대기 건수)
  ///
  /// In ko, this message translates to:
  /// **'결정 대기 ({n})'**
  String aipPendingCount(String n);

  /// aip_page AI 제안 칩(결정된 건수)
  ///
  /// In ko, this message translates to:
  /// **'결정됨 ({n})'**
  String aipDecidedCount(String n);

  /// aip_page AI 제안 안내 띠
  ///
  /// In ko, this message translates to:
  /// **'AI 결과는 언제나 \"제안\" — 기술자가 수락 · 거절해야 반영됩니다. 마커 없는 사진은 폭 숫자 없이 \"현장 측정 필요\".'**
  String get aipSuggBanner;

  /// aip_page 제안 표 칸(결함 유형)
  ///
  /// In ko, this message translates to:
  /// **'유형'**
  String get aipColType;

  /// aip_page 제안 표 칸(균열 패턴)
  ///
  /// In ko, this message translates to:
  /// **'패턴'**
  String get aipColPattern;

  /// aip_page 제안 표 칸(최대 균열폭)
  ///
  /// In ko, this message translates to:
  /// **'최대폭(mm)'**
  String get aipColWidthMax;

  /// aip_page 제안 표 칸(길이)
  ///
  /// In ko, this message translates to:
  /// **'길이(m)'**
  String get aipColLength;

  /// aip_page 제안 표 칸(신뢰도)
  ///
  /// In ko, this message translates to:
  /// **'신뢰도'**
  String get aipColConfidence;

  /// aip_page 제안 표 칸 · 거절 입력 칸(사유)
  ///
  /// In ko, this message translates to:
  /// **'사유'**
  String get aipColReason;

  /// aip_page 제안 수락 버튼 · 알림
  ///
  /// In ko, this message translates to:
  /// **'수락'**
  String get aipAccept;

  /// aip_page 제안 거절 대화상자 제목
  ///
  /// In ko, this message translates to:
  /// **'AI 제안 거절'**
  String get aipRejectTitle;

  /// aip_page 제안 거절 버튼 · 알림
  ///
  /// In ko, this message translates to:
  /// **'거절'**
  String get aipReject;

  /// aip_page 추론 감사 절 제목
  ///
  /// In ko, this message translates to:
  /// **'추론 감사 (해시 · 메타만 표시)'**
  String get aipAuditTitle;

  /// aip_page 추론 감사 탭 이름
  ///
  /// In ko, this message translates to:
  /// **'추론 감사'**
  String get aipAuditTab;

  /// aip_page 추론 감사 표 칸(시각)
  ///
  /// In ko, this message translates to:
  /// **'시각'**
  String get aipColTime;

  /// drone 비행계획 상태 DRAFT · 진행 단계(작성)
  ///
  /// In ko, this message translates to:
  /// **'작성'**
  String get droneStatusDraft;

  /// drone 비행계획 상태 SUBMITTED
  ///
  /// In ko, this message translates to:
  /// **'제출(승인 대기)'**
  String get droneStatusSubmitted;

  /// drone 비행계획 상태 APPROVED · 진행 단계(승인)
  ///
  /// In ko, this message translates to:
  /// **'승인'**
  String get droneStatusApproved;

  /// drone 비행계획 상태 REJECTED
  ///
  /// In ko, this message translates to:
  /// **'반려'**
  String get droneStatusRejected;

  /// drone 비행계획 상태 COMPLETED
  ///
  /// In ko, this message translates to:
  /// **'비행 완료'**
  String get droneStatusCompleted;

  /// drone 비행계획 상태 CANCELLED · 취소 완료 알림
  ///
  /// In ko, this message translates to:
  /// **'취소'**
  String get droneStatusCancelled;

  /// drone 비행계획 진행 단계(제출)
  ///
  /// In ko, this message translates to:
  /// **'제출'**
  String get droneStepSubmitted;

  /// drone 사전 검사 PILOT_QUALIFICATION
  ///
  /// In ko, this message translates to:
  /// **'조종자 자격'**
  String get droneCheckPilot;

  /// drone 사전 검사 DRONE_INSURANCE
  ///
  /// In ko, this message translates to:
  /// **'기체 보험'**
  String get droneCheckInsurance;

  /// drone 사전 검사 DRONE_CALIBRATION
  ///
  /// In ko, this message translates to:
  /// **'기체 검교정 · 상태'**
  String get droneCheckCalibration;

  /// drone 사전 검사 AUTHORITY_APPROVAL
  ///
  /// In ko, this message translates to:
  /// **'관할 기관 비행승인'**
  String get droneCheckAuthority;

  /// drone 사전 검사 ALTITUDE_LIMIT
  ///
  /// In ko, this message translates to:
  /// **'고도 상한'**
  String get droneCheckAltitude;

  /// drone 사전 검사 RESERVATION
  ///
  /// In ko, this message translates to:
  /// **'장비 예약'**
  String get droneCheckReservation;

  /// drone 사전 검사 CHECKOUT
  ///
  /// In ko, this message translates to:
  /// **'장비 반출'**
  String get droneCheckCheckout;

  /// drone 영상 상태 UPLOADING
  ///
  /// In ko, this message translates to:
  /// **'업로드 대기'**
  String get droneVideoUploading;

  /// drone 영상 상태 STORED
  ///
  /// In ko, this message translates to:
  /// **'보관(WORM)'**
  String get droneVideoStored;

  /// drone 영상 상태 REJECTED
  ///
  /// In ko, this message translates to:
  /// **'거부'**
  String get droneVideoRejected;

  /// drone 프레임 위치 출처 TELEMETRY
  ///
  /// In ko, this message translates to:
  /// **'영상 텔레메트리'**
  String get droneGeoTelemetry;

  /// drone 프레임 위치 출처 TRACK_INTERPOLATED
  ///
  /// In ko, this message translates to:
  /// **'비행 기록 보간'**
  String get droneGeoInterpolated;

  /// drone 프레임 위치 출처 NONE · 위치 없는 프레임
  ///
  /// In ko, this message translates to:
  /// **'위치 없음'**
  String get droneGeoNone;

  /// drone 프레임 카드 균열 Job · 제안 한 줄. status = Job 상태 코드
  ///
  /// In ko, this message translates to:
  /// **'균열 검출 {status} · 제안 {n}(검토 대기 {pending}) · 결함 연결 {linked}'**
  String droneCrackText(String status, String n, String pending, String linked);

  /// drone 비행계획 목록 위 흐름 안내 띠
  ///
  /// In ko, this message translates to:
  /// **'비행계획 → 관할 기관 비행승인 입력(승인번호 · 기간, 외부 기관 API 는 부르지 않음) → 사전 검사(조종자 자격 · 보험 · 검교정 · 예약) → 제출 → 승인(작성자 · 조종자가 아닌 PM) → 비행 기록(실제 시간 · 경로 · 로그 파일) → 영상 업로드 → 프레임 추출 → AI 균열 검토 → 결함 초안. 3D 재구성은 다음 단계입니다.'**
  String get droneFlowNote;

  /// drone 비행계획 등록 때 드론 장비 없음 알림
  ///
  /// In ko, this message translates to:
  /// **'드론(UAV) 장비가 없습니다 — 장비 · 교정 화면에서 등록하세요'**
  String get droneNoDrones;

  /// drone 비행계획 등록 버튼 · 대화상자 제목 · 완료 알림
  ///
  /// In ko, this message translates to:
  /// **'비행계획 등록'**
  String get droneCreatePlan;

  /// drone 입력 칸 · 표 칸(기체)
  ///
  /// In ko, this message translates to:
  /// **'기체'**
  String get droneAircraft;

  /// drone 입력 칸 · 표 칸 · 상세(현장)
  ///
  /// In ko, this message translates to:
  /// **'현장'**
  String get droneSite;

  /// drone 입력 칸 · 표 칸 · 상세(시설물)
  ///
  /// In ko, this message translates to:
  /// **'시설물'**
  String get droneFacility;

  /// drone 입력 칸 · 상세(목적)
  ///
  /// In ko, this message translates to:
  /// **'목적'**
  String get dronePurpose;

  /// drone 입력 칸(비행일)
  ///
  /// In ko, this message translates to:
  /// **'비행일(KST)'**
  String get droneFlightDate;

  /// drone 비행계획 등록 입력 칸(시작 시각)
  ///
  /// In ko, this message translates to:
  /// **'시작 (HH:mm)'**
  String get droneStartHhmm;

  /// drone 비행계획 등록 입력 칸(종료 시각)
  ///
  /// In ko, this message translates to:
  /// **'종료 (HH:mm)'**
  String get droneEndHhmm;

  /// drone 비행계획 등록 입력 칸(최대 고도)
  ///
  /// In ko, this message translates to:
  /// **'최대 고도(m)'**
  String get droneMaxAltM;

  /// drone 비행계획 등록 입력 칸(비행 구역 좌표)
  ///
  /// In ko, this message translates to:
  /// **'비행 구역 (경도,위도; … 3점 이상)'**
  String get droneArea;

  /// drone 비행계획 등록 입력 칸(예약 연결)
  ///
  /// In ko, this message translates to:
  /// **'장비 예약 연결'**
  String get droneReservationLink;

  /// drone 예약 연결 없음(선택지 · 상세)
  ///
  /// In ko, this message translates to:
  /// **'연결 안 함'**
  String get droneNotLinked;

  /// drone 비행계획 등록 대화상자 버튼
  ///
  /// In ko, this message translates to:
  /// **'등록'**
  String get droneRegister;

  /// drone 비행계획 등록 대화상자 안내
  ///
  /// In ko, this message translates to:
  /// **'조종자는 등록하는 사람(본인)입니다. 검사 결과는 등록 뒤 상세 화면에서 봅니다.'**
  String get droneCreateNote;

  /// drone 비행계획 등록 형식 오류 알림
  ///
  /// In ko, this message translates to:
  /// **'날짜 · 시각 · 구역 형식을 확인하세요'**
  String get droneCheckFormat;

  /// drone 비행계획 목록 화면 제목
  ///
  /// In ko, this message translates to:
  /// **'드론 점검 · 비행계획'**
  String get dronePlansTitle;

  /// drone 비행계획 목록 절 제목(건수)
  ///
  /// In ko, this message translates to:
  /// **'비행계획 ({n})'**
  String dronePlansCount(String n);

  /// drone 새로고침 버튼 · tooltip
  ///
  /// In ko, this message translates to:
  /// **'새로고침'**
  String get droneRefresh;

  /// drone 비행계획 표 빈 상태
  ///
  /// In ko, this message translates to:
  /// **'비행계획이 없습니다'**
  String get droneNoPlans;

  /// drone 비행계획 표 칸(계획 시작)
  ///
  /// In ko, this message translates to:
  /// **'계획 시작(KST)'**
  String get droneColPlannedFrom;

  /// drone 비행계획 표 칸(고도)
  ///
  /// In ko, this message translates to:
  /// **'고도(m)'**
  String get droneColAltM;

  /// drone 비행계획 표 칸(관할 승인번호)
  ///
  /// In ko, this message translates to:
  /// **'관할 승인번호'**
  String get droneColAuthorityNo;

  /// drone 표 칸 · 상세(상태)
  ///
  /// In ko, this message translates to:
  /// **'상태'**
  String get droneColStatus;

  /// drone 관할 기관 승인 대화상자 제목
  ///
  /// In ko, this message translates to:
  /// **'관할 기관 비행승인 입력'**
  String get droneAuthorityTitle;

  /// drone 관할 기관 승인 입력 칸(기관 이름)
  ///
  /// In ko, this message translates to:
  /// **'관할 기관'**
  String get droneAuthorityName;

  /// drone 관할 기관 승인 입력 칸(승인번호)
  ///
  /// In ko, this message translates to:
  /// **'승인번호'**
  String get droneApprovalNo;

  /// drone 관할 기관 승인 입력 칸(시작일)
  ///
  /// In ko, this message translates to:
  /// **'승인 시작일(KST)'**
  String get droneApprovalFrom;

  /// drone 관할 기관 승인 입력 칸(종료일)
  ///
  /// In ko, this message translates to:
  /// **'승인 종료일(KST, 그날 끝까지)'**
  String get droneApprovalTo;

  /// drone 관할 기관 승인 입력 칸(항공촬영 허가번호)
  ///
  /// In ko, this message translates to:
  /// **'항공촬영 허가번호'**
  String get dronePhotoPermitNo;

  /// drone 관할 기관 승인 대화상자 버튼
  ///
  /// In ko, this message translates to:
  /// **'입력'**
  String get droneEnter;

  /// drone 관할 기관 승인 대화상자 안내
  ///
  /// In ko, this message translates to:
  /// **'외부 기관 시스템은 부르지 않습니다. 받은 승인서의 번호 · 기간을 그대로 적습니다.'**
  String get droneAuthorityNote;

  /// drone 관할 기관 승인 입력 완료 알림
  ///
  /// In ko, this message translates to:
  /// **'관할 기관 승인 입력'**
  String get droneAuthorityEntered;

  /// drone 반려 대화상자 제목
  ///
  /// In ko, this message translates to:
  /// **'비행계획 반려'**
  String get droneRejectTitle;

  /// drone 반려 입력 칸(사유)
  ///
  /// In ko, this message translates to:
  /// **'사유'**
  String get droneReason;

  /// drone 반려 대화상자 버튼 · 완료 알림
  ///
  /// In ko, this message translates to:
  /// **'반려'**
  String get droneReject;

  /// drone 계획 취소 확인 문구
  ///
  /// In ko, this message translates to:
  /// **'이 비행계획을 취소할까요?'**
  String get droneCancelConfirm;

  /// drone 계획 취소 확인 버튼
  ///
  /// In ko, this message translates to:
  /// **'취소하기'**
  String get droneCancelOk;

  /// drone 비행 기록 대화상자 제목 · 완료 알림 · 절 제목 · 진행 단계
  ///
  /// In ko, this message translates to:
  /// **'비행 기록'**
  String get droneFlightRecord;

  /// drone 비행 기록 입력 칸(이륙 시각)
  ///
  /// In ko, this message translates to:
  /// **'이륙 (HH:mm)'**
  String get droneTakeoffHhmm;

  /// drone 비행 기록 입력 칸(착륙 시각)
  ///
  /// In ko, this message translates to:
  /// **'착륙 (HH:mm)'**
  String get droneLandingHhmm;

  /// drone 비행 기록 입력 칸(경로 좌표)
  ///
  /// In ko, this message translates to:
  /// **'비행 경로 (경도,위도,고도; …)'**
  String get droneTrack;

  /// drone 비행 기록 입력 칸(최대 고도)
  ///
  /// In ko, this message translates to:
  /// **'최대 고도(m, 비우면 경로 최댓값)'**
  String get droneMaxAltOptional;

  /// drone 비행 기록 입력 칸(로그 파일 첨부 여부)
  ///
  /// In ko, this message translates to:
  /// **'로그 파일(PDF · 이미지 · CSV · DAT) 첨부'**
  String get droneAttachLog;

  /// drone 비행 기록 대화상자 버튼
  ///
  /// In ko, this message translates to:
  /// **'기록'**
  String get droneRecordSubmit;

  /// drone 비행 기록 대화상자 안내
  ///
  /// In ko, this message translates to:
  /// **'조종자 본인만 기록할 수 있습니다. 구역 밖 · 승인 기간 밖 비행은 경고로 남습니다.'**
  String get droneRecordNote;

  /// drone 비행 기록 형식 오류 알림
  ///
  /// In ko, this message translates to:
  /// **'시각 · 경로 형식을 확인하세요'**
  String get droneCheckTrackFormat;

  /// drone 비행 기록 완료 알림(경고 코드 목록)
  ///
  /// In ko, this message translates to:
  /// **'비행 기록 (경고: {warnings})'**
  String droneRecordedWarn(String warnings);

  /// drone 영상 업로드 완료 알림
  ///
  /// In ko, this message translates to:
  /// **'영상 보관 · 프레임 추출 요청 — {file}'**
  String droneVideoStoredMsg(String file);

  /// drone 비행계획 상세 화면 제목
  ///
  /// In ko, this message translates to:
  /// **'비행계획 — {site}'**
  String dronePlanTitle(String site);

  /// drone 상세 항목(계획 기간)
  ///
  /// In ko, this message translates to:
  /// **'계획(KST)'**
  String get dronePlanKst;

  /// drone 상세 항목(최대 고도)
  ///
  /// In ko, this message translates to:
  /// **'최대 고도'**
  String get droneMaxAlt;

  /// drone 상세 항목(조종자)
  ///
  /// In ko, this message translates to:
  /// **'조종자'**
  String get dronePilot;

  /// drone 상세 항목(장비 예약)
  ///
  /// In ko, this message translates to:
  /// **'예약'**
  String get droneReservation;

  /// drone 상세 항목(관할 승인)
  ///
  /// In ko, this message translates to:
  /// **'관할 승인'**
  String get droneAuthority;

  /// drone 상세 관할 승인 없음
  ///
  /// In ko, this message translates to:
  /// **'미입력'**
  String get droneNotEntered;

  /// drone 상세 항목(반려 사유)
  ///
  /// In ko, this message translates to:
  /// **'반려 사유'**
  String get droneRejectReason;

  /// drone 상세 사전 검사 절 제목
  ///
  /// In ko, this message translates to:
  /// **'사전 검사'**
  String get dronePreChecks;

  /// drone 사전 검사 막는 항목 띠
  ///
  /// In ko, this message translates to:
  /// **'제출 · 승인을 막는 항목: {items}'**
  String droneBlockingItems(String items);

  /// drone 사전 검사 WARN 항목 제목
  ///
  /// In ko, this message translates to:
  /// **'{check} (참고)'**
  String droneCheckWarnTitle(String check);

  /// drone 상세 관할 기관 승인 버튼
  ///
  /// In ko, this message translates to:
  /// **'관할 기관 승인 입력…'**
  String get droneAuthorityButton;

  /// drone 상세 제출 버튼 · 완료 알림
  ///
  /// In ko, this message translates to:
  /// **'제출'**
  String get droneSubmit;

  /// drone 상세 승인 버튼 · 완료 알림
  ///
  /// In ko, this message translates to:
  /// **'승인'**
  String get droneApprove;

  /// drone 상세 반려 버튼
  ///
  /// In ko, this message translates to:
  /// **'반려…'**
  String get droneRejectButton;

  /// drone 상세 비행 기록 버튼
  ///
  /// In ko, this message translates to:
  /// **'비행 기록…'**
  String get droneRecordButton;

  /// drone 상세 계획 취소 버튼
  ///
  /// In ko, this message translates to:
  /// **'계획 취소'**
  String get droneCancelPlan;

  /// drone 상세 4-eyes 안내
  ///
  /// In ko, this message translates to:
  /// **'작성자 · 조종자는 승인할 수 없습니다(4-eyes) — 다른 PM 이 승인합니다.'**
  String get droneFourEyes;

  /// drone 비행 기록 항목(이륙 ~ 착륙)
  ///
  /// In ko, this message translates to:
  /// **'이륙 ~ 착륙(KST)'**
  String get droneTakeoffLanding;

  /// drone 비행 기록 항목(실제 비행 시간)
  ///
  /// In ko, this message translates to:
  /// **'실제 비행 시간'**
  String get droneActualTime;

  /// drone 비행 기록 실제 시간(분)
  ///
  /// In ko, this message translates to:
  /// **'{n} 분'**
  String droneMinutes(String n);

  /// drone 비행 기록 항목(구역 이탈)
  ///
  /// In ko, this message translates to:
  /// **'구역 이탈'**
  String get droneOutOfArea;

  /// drone 비행 기록 구역 이탈 있음
  ///
  /// In ko, this message translates to:
  /// **'있음'**
  String get droneExists;

  /// drone 비행 기록 구역 이탈 없음 · 로그 파일 없음
  ///
  /// In ko, this message translates to:
  /// **'없음'**
  String get droneNone;

  /// drone 비행 기록 항목(승인 기간 밖)
  ///
  /// In ko, this message translates to:
  /// **'승인 기간 밖'**
  String get droneOutsidePeriod;

  /// drone 비행 기록 승인 기간 밖 예
  ///
  /// In ko, this message translates to:
  /// **'예'**
  String get droneYes;

  /// drone 비행 기록 승인 기간 밖 아니오
  ///
  /// In ko, this message translates to:
  /// **'아니오'**
  String get droneNo;

  /// drone 비행 기록 항목(로그 파일)
  ///
  /// In ko, this message translates to:
  /// **'로그 파일'**
  String get droneLogFile;

  /// drone 상세 영상 절 제목(건수)
  ///
  /// In ko, this message translates to:
  /// **'드론 영상 ({n})'**
  String droneVideosCount(String n);

  /// drone 영상 업로드 버튼
  ///
  /// In ko, this message translates to:
  /// **'영상 업로드 · 프레임 추출'**
  String get droneUploadVideo;

  /// drone 영상 표 빈 상태(비행 완료)
  ///
  /// In ko, this message translates to:
  /// **'올린 영상이 없습니다'**
  String get droneNoVideos;

  /// drone 영상 표 빈 상태(승인 · 비행 전)
  ///
  /// In ko, this message translates to:
  /// **'비행 기록을 남긴 뒤 영상을 올립니다'**
  String get droneVideosAfterRecord;

  /// drone 영상 표 칸(파일)
  ///
  /// In ko, this message translates to:
  /// **'파일'**
  String get droneColFile;

  /// drone 영상 표 칸(크기)
  ///
  /// In ko, this message translates to:
  /// **'크기(B)'**
  String get droneColSizeB;

  /// drone 영상 표 칸(프레임 추출 상태)
  ///
  /// In ko, this message translates to:
  /// **'추출'**
  String get droneColExtract;

  /// drone 영상 표 칸(프레임 수) · 썸네일 자리 글자
  ///
  /// In ko, this message translates to:
  /// **'프레임'**
  String get droneFrame;

  /// drone 상세 이력 절 제목
  ///
  /// In ko, this message translates to:
  /// **'이력'**
  String get droneHistory;

  /// drone 이력 표 칸(시각)
  ///
  /// In ko, this message translates to:
  /// **'시각(KST)'**
  String get droneColTimeKst;

  /// drone 이력 표 칸(동작)
  ///
  /// In ko, this message translates to:
  /// **'동작'**
  String get droneColAction;

  /// drone 이력 표 칸(처리자)
  ///
  /// In ko, this message translates to:
  /// **'처리자'**
  String get droneColActor;

  /// drone 영상 화면 제목
  ///
  /// In ko, this message translates to:
  /// **'드론 영상 — {file}'**
  String droneVideoTitle(String file);

  /// drone 영상 항목(크기)
  ///
  /// In ko, this message translates to:
  /// **'크기'**
  String get droneSize;

  /// drone 영상 항목(촬영 시작)
  ///
  /// In ko, this message translates to:
  /// **'촬영 시작(KST)'**
  String get droneRecordedAt;

  /// drone 영상 항목(연결된 비행)
  ///
  /// In ko, this message translates to:
  /// **'비행'**
  String get droneFlight;

  /// drone 영상 비행 기록 연결 없음
  ///
  /// In ko, this message translates to:
  /// **'비행 기록 연결 없음(위치 = 텔레메트리만)'**
  String get droneNoFlightLink;

  /// drone 영상 항목 · 버튼(프레임 추출)
  ///
  /// In ko, this message translates to:
  /// **'프레임 추출'**
  String get droneExtract;

  /// drone 영상 프레임 추출 요청 전
  ///
  /// In ko, this message translates to:
  /// **'요청 전'**
  String get droneNotRequested;

  /// drone 영상 프레임 추출 상태 · 간격 · 최대 장수. job = 상태 코드
  ///
  /// In ko, this message translates to:
  /// **'{job} (간격 {ms} ms · 최대 {max}장)'**
  String droneExtractInfo(String job, String ms, String max);

  /// drone 영상 항목(거부 사유)
  ///
  /// In ko, this message translates to:
  /// **'거부 사유'**
  String get droneRejectedReason;

  /// drone 프레임 추출 요청 완료 알림
  ///
  /// In ko, this message translates to:
  /// **'프레임 추출 요청'**
  String get droneExtractRequested;

  /// drone 영상 프레임 추출 중 안내 띠
  ///
  /// In ko, this message translates to:
  /// **'프레임 추출 중 — 워커(ffmpeg)가 꺼져 있으면 \"대기\" 로 남습니다. 새로고침으로 확인하세요.'**
  String get droneExtracting;

  /// drone 영상 프레임 절 제목(건수)
  ///
  /// In ko, this message translates to:
  /// **'프레임 ({n})'**
  String droneFramesCount(String n);

  /// drone 프레임 빈 상태
  ///
  /// In ko, this message translates to:
  /// **'추출된 프레임이 없습니다'**
  String get droneNoFrames;

  /// drone 프레임 카드 AI 검토 이동 버튼
  ///
  /// In ko, this message translates to:
  /// **'AI 검토 →'**
  String get droneAiReview;

  /// drone 프레임 AI 검토 화면 제목
  ///
  /// In ko, this message translates to:
  /// **'드론 프레임 AI 검토 — #{index}'**
  String droneFrameReviewTitle(String index);

  /// drone 프레임 AI 검토 메모 띠. memo = 서버가 준 위치 문장
  ///
  /// In ko, this message translates to:
  /// **'결함 초안 메모에 남길 위치: {memo}'**
  String droneMemoBanner(String memo);

  /// drone 프레임 AI 검토 회차 없음 안내
  ///
  /// In ko, this message translates to:
  /// **'이 프로젝트에 현장조사 회차가 없습니다 — 결함 초안을 넣을 회차를 먼저 만드세요(조사 회차 · 구역 설정)'**
  String get droneNoRounds;

  /// drone 프레임 AI 검토 회차 고르기 칸
  ///
  /// In ko, this message translates to:
  /// **'결함 초안을 넣을 조사 회차'**
  String get droneRoundLabel;

  /// drone 회차 고르기 항목. type · status = 서버 코드
  ///
  /// In ko, this message translates to:
  /// **'{no}회차 · {type} · {status}'**
  String droneRoundText(String no, String type, String status);

  /// crack_review 학습 데이터 경로 단계 UNDECIDED
  ///
  /// In ko, this message translates to:
  /// **'결정 전'**
  String get crackStageUndecided;

  /// crack_review 학습 데이터 경로 단계 NOT_QUEUED
  ///
  /// In ko, this message translates to:
  /// **'라벨 큐 미등록'**
  String get crackStageNotQueued;

  /// crack_review 학습 데이터 경로 단계 LABEL_QUEUE
  ///
  /// In ko, this message translates to:
  /// **'라벨 큐(검수 대기)'**
  String get crackStageLabelQueue;

  /// crack_review 학습 데이터 경로 단계 ADJUDICATED
  ///
  /// In ko, this message translates to:
  /// **'검수 승인(커밋 대기)'**
  String get crackStageAdjudicated;

  /// crack_review 학습 데이터 경로 단계 DISCARDED
  ///
  /// In ko, this message translates to:
  /// **'검수 반려'**
  String get crackStageDiscarded;

  /// crack_review 학습 데이터 경로 단계 COMMITTED
  ///
  /// In ko, this message translates to:
  /// **'데이터셋 커밋(학습 가능)'**
  String get crackStageCommitted;

  /// crack_review 학습 막힘 NO_PROJECT_CONSENT
  ///
  /// In ko, this message translates to:
  /// **'프로젝트 학습 동의 없음'**
  String get crackBlockerNoConsent;

  /// crack_review 학습 막힘 BLUR_NOT_DONE
  ///
  /// In ko, this message translates to:
  /// **'얼굴 · 번호판 가림 미완료'**
  String get crackBlockerBlur;

  /// crack_review 학습 막힘 ACCEPT_NOT_SAMPLED
  ///
  /// In ko, this message translates to:
  /// **'수락은 표본(20%)만 라벨 큐'**
  String get crackBlockerSample;

  /// crack_review 화면 제목
  ///
  /// In ko, this message translates to:
  /// **'AI 균열 검토'**
  String get crackTitle;

  /// crack_review 화면 위 안내 띠
  ///
  /// In ko, this message translates to:
  /// **'AI 결과는 \"제안\" 입니다. 기술자가 수락 · 수정 · 거절해야 결함 초안 · 보고서에 들어갑니다. 마커 없는 사진은 폭 숫자 없이 \"현장 측정 필요\" 로 표시됩니다.'**
  String get crackBanner;

  /// crack_review 조사 회차 고르기 칸
  ///
  /// In ko, this message translates to:
  /// **'조사 회차'**
  String get crackRound;

  /// crack_review 회차 고르기 항목. type = 조사 유형 이름, status = 서버 코드
  ///
  /// In ko, this message translates to:
  /// **'{no}회차 · {type} · {status}'**
  String crackRoundText(String no, String type, String status);

  /// crack_review 사진 절 제목(건수)
  ///
  /// In ko, this message translates to:
  /// **'검증된 현장 사진 ({n})'**
  String crackVerifiedPhotos(String n);

  /// crack_review 사진 표 빈 상태
  ///
  /// In ko, this message translates to:
  /// **'해시 검증(VERIFIED)이 끝난 사진이 없습니다 — 현장 앱에서 사진을 올린 뒤 다시 보세요'**
  String get crackNoPhotos;

  /// crack_review 사진 표 칸(결함 코드)
  ///
  /// In ko, this message translates to:
  /// **'결함'**
  String get crackColDefect;

  /// crack_review 사진 표 칸(사진 종류)
  ///
  /// In ko, this message translates to:
  /// **'종류'**
  String get crackColKind;

  /// crack_review 사진 표 칸(촬영 시각)
  ///
  /// In ko, this message translates to:
  /// **'촬영'**
  String get crackColTaken;

  /// crack_review 사진 표 칸(크기)
  ///
  /// In ko, this message translates to:
  /// **'크기(B)'**
  String get crackColSizeB;

  /// crack_review 사진 행 버튼(지금 검토 중)
  ///
  /// In ko, this message translates to:
  /// **'검토 중'**
  String get crackReviewing;

  /// crack_review 사진 행 버튼(검토 시작)
  ///
  /// In ko, this message translates to:
  /// **'검토'**
  String get crackReview;

  /// crack_review 검출 요청 완료 알림. status = Job 상태 이름
  ///
  /// In ko, this message translates to:
  /// **'균열 검출 요청 — {status}'**
  String crackDetectRequested(String status);

  /// crack_review 검출 요청 완료 알림(대기 순번 있음)
  ///
  /// In ko, this message translates to:
  /// **'균열 검출 요청 — {status} (대기 순번 {position})'**
  String crackDetectRequestedQueue(String status, String position);

  /// crack_review Job 절 제목
  ///
  /// In ko, this message translates to:
  /// **'균열 검출 Job'**
  String get crackJobs;

  /// crack_review 검출 요청 버튼
  ///
  /// In ko, this message translates to:
  /// **'균열 검출 요청'**
  String get crackRequest;

  /// crack_review 새로고침 버튼
  ///
  /// In ko, this message translates to:
  /// **'새로고침'**
  String get crackRefresh;

  /// crack_review 처리 중 Job 안내 띠
  ///
  /// In ko, this message translates to:
  /// **'처리 중인 Job {n}건 — AI 워커가 꺼져 있으면 \"대기\" 로 남습니다(ERP 다른 기능은 그대로). 새로고침으로 결과를 확인하세요.'**
  String crackPendingJobs(String n);

  /// crack_review Job 표 빈 상태
  ///
  /// In ko, this message translates to:
  /// **'아직 검출 요청이 없습니다'**
  String get crackNoJobs;

  /// crack_review Job 표 칸(서비스)
  ///
  /// In ko, this message translates to:
  /// **'서비스'**
  String get crackColService;

  /// crack_review 표 칸(상태)
  ///
  /// In ko, this message translates to:
  /// **'상태'**
  String get crackColStatus;

  /// crack_review Job 표 칸(시도 횟수)
  ///
  /// In ko, this message translates to:
  /// **'시도'**
  String get crackColAttempts;

  /// crack_review Job 표 칸(요청 시각)
  ///
  /// In ko, this message translates to:
  /// **'요청'**
  String get crackColRequested;

  /// crack_review Job 표 칸(오류 코드)
  ///
  /// In ko, this message translates to:
  /// **'오류'**
  String get crackColError;

  /// crack_review 제안 절 제목(건수)
  ///
  /// In ko, this message translates to:
  /// **'AI 제안 ({n})'**
  String crackSuggestionsCount(String n);

  /// crack_review 제안 없음 안내
  ///
  /// In ko, this message translates to:
  /// **'제안이 없습니다 — 검출이 끝나면 박스 · 유형 · 균열폭이 사진 위에 표시됩니다.'**
  String get crackNoSuggestions;

  /// crack_review 제안 표 칸 · 항목(결함 유형)
  ///
  /// In ko, this message translates to:
  /// **'유형'**
  String get crackColType;

  /// crack_review 제안 표 칸(최대폭)
  ///
  /// In ko, this message translates to:
  /// **'최대폭(mm)'**
  String get crackColWidthMax;

  /// crack_review 제안 표 칸 · 항목(신뢰도)
  ///
  /// In ko, this message translates to:
  /// **'신뢰도'**
  String get crackColConfidence;

  /// crack_review 제안 표 칸(결함 초안 연결)
  ///
  /// In ko, this message translates to:
  /// **'결함 초안'**
  String get crackColDraft;

  /// crack_review 제안 표 결함 초안 연결됨
  ///
  /// In ko, this message translates to:
  /// **'✓ 연결'**
  String get crackLinked;

  /// crack_review 폭 값 없음(마커 없는 사진)
  ///
  /// In ko, this message translates to:
  /// **'현장 측정 필요'**
  String get crackMeasureOnSite;

  /// crack_review 사진 불러오기 실패 자리 글자
  ///
  /// In ko, this message translates to:
  /// **'사진 원본을 불러오지 못했습니다(박스 위치만 표시)'**
  String get crackImageFailed;

  /// crack_review 사진 불러오는 중 자리 글자
  ///
  /// In ko, this message translates to:
  /// **'사진 불러오는 중…'**
  String get crackImageLoading;

  /// crack_review 사진 화면 낭독기 이름
  ///
  /// In ko, this message translates to:
  /// **'균열 사진 원본(AI 제안 박스 아래)'**
  String get crackImageSemantic;

  /// crack_review 제안 박스 화면 낭독기 이름. label = 유형 · 폭
  ///
  /// In ko, this message translates to:
  /// **'AI 제안 박스 {label}'**
  String crackBoxSemantic(String label);

  /// crack_review 수정 대화상자 제목
  ///
  /// In ko, this message translates to:
  /// **'AI 제안 수정 후 수락'**
  String get crackModifyTitle;

  /// crack_review 수정 입력 칸(결함 유형)
  ///
  /// In ko, this message translates to:
  /// **'결함 유형'**
  String get crackDefectType;

  /// crack_review 결함 유형 CRACK
  ///
  /// In ko, this message translates to:
  /// **'균열'**
  String get crackTypeCrack;

  /// crack_review 결함 유형 SPALL
  ///
  /// In ko, this message translates to:
  /// **'박락'**
  String get crackTypeSpall;

  /// crack_review 결함 유형 SCALING
  ///
  /// In ko, this message translates to:
  /// **'박리'**
  String get crackTypeScaling;

  /// crack_review 결함 유형 EFFLORESCENCE
  ///
  /// In ko, this message translates to:
  /// **'백태'**
  String get crackTypeEfflorescence;

  /// crack_review 결함 유형 REBAR
  ///
  /// In ko, this message translates to:
  /// **'철근 노출'**
  String get crackTypeRebar;

  /// crack_review 결함 유형 LEAK
  ///
  /// In ko, this message translates to:
  /// **'누수'**
  String get crackTypeLeak;

  /// crack_review 수정 입력 칸(최대 균열폭)
  ///
  /// In ko, this message translates to:
  /// **'최대 균열폭(mm)'**
  String get crackWidthMaxField;

  /// crack_review 수정 입력 칸(길이)
  ///
  /// In ko, this message translates to:
  /// **'길이(m)'**
  String get crackLengthM;

  /// crack_review 수정 입력 칸(균열 패턴)
  ///
  /// In ko, this message translates to:
  /// **'균열 패턴'**
  String get crackPatternField;

  /// crack_review 수정 입력 칸(박스 좌표)
  ///
  /// In ko, this message translates to:
  /// **'박스 px (위 행,왼쪽 열,아래 행,오른쪽 열)'**
  String get crackBboxField;

  /// crack_review 수정 입력 칸 · 항목(설명)
  ///
  /// In ko, this message translates to:
  /// **'설명'**
  String get crackDescription;

  /// crack_review 수정 입력 칸(수정 사유)
  ///
  /// In ko, this message translates to:
  /// **'수정 사유'**
  String get crackModifyReason;

  /// crack_review 수정 대화상자 버튼
  ///
  /// In ko, this message translates to:
  /// **'수정 수락'**
  String get crackModifySubmit;

  /// crack_review 수정 대화상자 안내
  ///
  /// In ko, this message translates to:
  /// **'바뀐 항목만 서버에 보냅니다(전 · 후가 피드백 diff 로 남고, 동의 · 가림이 끝난 사진은 라벨 큐로 갑니다).'**
  String get crackModifyNote;

  /// crack_review 수정 값 없음 알림
  ///
  /// In ko, this message translates to:
  /// **'바뀐 값이 없습니다 — 그대로면 \"수락\" 을 누르세요'**
  String get crackNoChange;

  /// crack_review 수정 수락 완료 알림. fields = 바뀐 칸 이름(서버 키)
  ///
  /// In ko, this message translates to:
  /// **'수정 수락 ({fields})'**
  String crackModifiedMsg(String fields);

  /// crack_review 거절 대화상자 제목
  ///
  /// In ko, this message translates to:
  /// **'AI 제안 거절'**
  String get crackRejectTitle;

  /// crack_review 거절 입력 칸(사유)
  ///
  /// In ko, this message translates to:
  /// **'사유'**
  String get crackReason;

  /// crack_review 거절 대화상자 버튼 · 완료 알림
  ///
  /// In ko, this message translates to:
  /// **'거절'**
  String get crackReject;

  /// crack_review 결함 초안 구역 없음 알림
  ///
  /// In ko, this message translates to:
  /// **'결함을 넣을 열린 구역이 없습니다'**
  String get crackNoZones;

  /// crack_review 결함 초안 대화상자 제목
  ///
  /// In ko, this message translates to:
  /// **'결함 초안 만들기'**
  String get crackDraftTitle;

  /// crack_review 결함 초안 입력 칸(구역)
  ///
  /// In ko, this message translates to:
  /// **'구역'**
  String get crackZone;

  /// crack_review 결함 초안 대화상자 버튼
  ///
  /// In ko, this message translates to:
  /// **'초안 만들기'**
  String get crackDraftSubmit;

  /// crack_review 결함 초안 대화상자 안내
  ///
  /// In ko, this message translates to:
  /// **'수락한 값(측정 방법 AI)으로 FLD 결함을 만들고 이 제안에 연결합니다. 도면 위치는 현장 앱에서 보정하세요.'**
  String get crackDraftNote;

  /// crack_review 결함 초안 push 거부(서버 메시지가 없을 때)
  ///
  /// In ko, this message translates to:
  /// **'결함 초안 op 거부'**
  String get crackDraftOpRejected;

  /// crack_review 결함 초안 연결 완료 알림
  ///
  /// In ko, this message translates to:
  /// **'결함 초안 연결 — {id}'**
  String crackDraftLinked(String id);

  /// crack_review 제안 패널 제목
  ///
  /// In ko, this message translates to:
  /// **'제안 {id}'**
  String crackSuggestionId(String id);

  /// crack_review 제안 항목(균열 패턴)
  ///
  /// In ko, this message translates to:
  /// **'패턴'**
  String get crackPattern;

  /// crack_review 제안 항목(최대폭)
  ///
  /// In ko, this message translates to:
  /// **'최대폭'**
  String get crackWidthMax;

  /// crack_review 제안 항목(길이)
  ///
  /// In ko, this message translates to:
  /// **'길이'**
  String get crackLength;

  /// crack_review 제안 항목(스케일)
  ///
  /// In ko, this message translates to:
  /// **'스케일'**
  String get crackScale;

  /// crack_review 수락 버튼 · 완료 알림
  ///
  /// In ko, this message translates to:
  /// **'수락'**
  String get crackAccept;

  /// crack_review 수정 버튼
  ///
  /// In ko, this message translates to:
  /// **'수정…'**
  String get crackModifyButton;

  /// crack_review 거절 버튼
  ///
  /// In ko, this message translates to:
  /// **'거절…'**
  String get crackRejectButton;

  /// crack_review 결정 한 줄(사유 없음). at = 결정 시각
  ///
  /// In ko, this message translates to:
  /// **'결정: {decision} · {at}'**
  String crackDecision(String decision, String at);

  /// crack_review 결정 한 줄(사유 있음)
  ///
  /// In ko, this message translates to:
  /// **'결정: {decision} · {reason} · {at}'**
  String crackDecisionReason(String decision, String reason, String at);

  /// crack_review 결함 초안 버튼
  ///
  /// In ko, this message translates to:
  /// **'결함 초안 만들기…'**
  String get crackDraftButton;

  /// crack_review 결함 초안 없음
  ///
  /// In ko, this message translates to:
  /// **'결함 초안: 아직 없음'**
  String get crackDraftNone;

  /// crack_review 결함 초안 연결됨
  ///
  /// In ko, this message translates to:
  /// **'결함 초안: {id} (FLD 결함 — 현장조사 화면에서 위치 · 사진 보정)'**
  String crackDraftLinkedInfo(String id);

  /// crack_review 학습 데이터 경로 제목
  ///
  /// In ko, this message translates to:
  /// **'학습 데이터 경로'**
  String get crackTrainingPath;

  /// crack_review 라벨 과제 한 줄. status = 서버 코드
  ///
  /// In ko, this message translates to:
  /// **'라벨 과제 {id} · {status} · 우선순위 {score}'**
  String crackLabelTask(String id, String status, String score);

  /// crack_review 학습 가능 예
  ///
  /// In ko, this message translates to:
  /// **'학습 가능(training_eligible): 예 — 데이터셋 커밋됨'**
  String get crackEligibleYes;

  /// crack_review 학습 가능 아니오
  ///
  /// In ko, this message translates to:
  /// **'학습 가능(training_eligible): 아니오 — 검수 승인 뒤 데이터셋 커밋 때만 예'**
  String get crackEligibleNo;

  /// 균열 유형 NONE · 균열 없음 버튼
  ///
  /// In ko, this message translates to:
  /// **'균열 없음'**
  String get labelingCrackNone;

  /// 균열 유형 HORIZONTAL
  ///
  /// In ko, this message translates to:
  /// **'가로 균열'**
  String get labelingCrackHorizontal;

  /// 균열 유형 VERTICAL
  ///
  /// In ko, this message translates to:
  /// **'세로 균열'**
  String get labelingCrackVertical;

  /// 균열 유형 DIAGONAL
  ///
  /// In ko, this message translates to:
  /// **'대각선 균열'**
  String get labelingCrackDiagonal;

  /// 균열 유형 MAP
  ///
  /// In ko, this message translates to:
  /// **'망상(그물) 균열'**
  String get labelingCrackMap;

  /// 균열 유형 OTHER
  ///
  /// In ko, this message translates to:
  /// **'기타'**
  String get labelingCrackOther;

  /// 확신도 LOW
  ///
  /// In ko, this message translates to:
  /// **'낮음'**
  String get labelingConfLow;

  /// 확신도 MEDIUM
  ///
  /// In ko, this message translates to:
  /// **'보통'**
  String get labelingConfMedium;

  /// 확신도 HIGH
  ///
  /// In ko, this message translates to:
  /// **'높음'**
  String get labelingConfHigh;

  /// 라벨 과제 상태 OPEN
  ///
  /// In ko, this message translates to:
  /// **'대기'**
  String get labelingStatusOpen;

  /// 라벨 과제 상태 IN_PROGRESS
  ///
  /// In ko, this message translates to:
  /// **'작업 중'**
  String get labelingStatusInProgress;

  /// 라벨 과제 상태 SUBMITTED
  ///
  /// In ko, this message translates to:
  /// **'제출(검수 대기)'**
  String get labelingStatusSubmitted;

  /// 라벨 과제 상태 AGREED
  ///
  /// In ko, this message translates to:
  /// **'이중 라벨 합의'**
  String get labelingStatusAgreed;

  /// 라벨 과제 상태 ADJUDICATION
  ///
  /// In ko, this message translates to:
  /// **'불일치(검수 필요)'**
  String get labelingStatusAdjudication;

  /// 라벨 과제 상태 DONE
  ///
  /// In ko, this message translates to:
  /// **'승인'**
  String get labelingStatusDone;

  /// 라벨 과제 상태 DISCARDED
  ///
  /// In ko, this message translates to:
  /// **'반려'**
  String get labelingStatusDiscarded;

  /// 라벨링 단계 1
  ///
  /// In ko, this message translates to:
  /// **'1. 균열 위치 표시'**
  String get labelingStepLocate;

  /// 라벨링 단계 2
  ///
  /// In ko, this message translates to:
  /// **'2. 균열 유형 고르기'**
  String get labelingStepType;

  /// 라벨링 단계 3
  ///
  /// In ko, this message translates to:
  /// **'3. 확신도 고르기'**
  String get labelingStepConfidence;

  /// 라벨링 단계 4
  ///
  /// In ko, this message translates to:
  /// **'4. 확인 · 제출'**
  String get labelingStepConfirm;

  /// 박스 설명(스크린리더 · 목록)
  ///
  /// In ko, this message translates to:
  /// **'박스 {n}: 가로 {x0} ~ {x1}, 세로 {y0} ~ {y1}'**
  String labelingBoxDescribe(
    String n,
    String x0,
    String x1,
    String y0,
    String y1,
  );

  /// 제출 전 확인 — 유형 없음
  ///
  /// In ko, this message translates to:
  /// **'균열 유형을 고르세요.'**
  String get labelingProblemType;

  /// 제출 전 확인 — 확신도 없음
  ///
  /// In ko, this message translates to:
  /// **'확신도를 고르세요.'**
  String get labelingProblemConfidence;

  /// 제출 전 확인 — 균열 없음인데 박스 있음
  ///
  /// In ko, this message translates to:
  /// **'균열 없음에는 박스를 넣지 않습니다. 박스를 지우세요.'**
  String get labelingProblemNoneWithBox;

  /// 제출 전 확인 — 균열인데 박스 없음
  ///
  /// In ko, this message translates to:
  /// **'균열 위치를 박스로 1개 이상 표시하세요.'**
  String get labelingProblemNoBox;

  /// 오늘 작업량 한 줄
  ///
  /// In ko, this message translates to:
  /// **'오늘 제출 {n}건 · 작업 {minutes}분'**
  String labelingWorkload(String n, String minutes);

  /// 검수 — 합의 비교 없음
  ///
  /// In ko, this message translates to:
  /// **'제출이 2건이 아니라 비교하지 않습니다.'**
  String get labelingAgreementNone;

  /// 검수 — 합의 요약
  ///
  /// In ko, this message translates to:
  /// **'유형 같음'**
  String get labelingSameType;

  /// 검수 — 합의 요약
  ///
  /// In ko, this message translates to:
  /// **'유형 다름'**
  String get labelingDiffType;

  /// 검수 — 합의 요약 줄(유형 비교 · IoU · 결과)
  ///
  /// In ko, this message translates to:
  /// **'{same} · {iou} (기준 {minIou}) → {result}'**
  String labelingAgreement(
    String same,
    String iou,
    String minIou,
    String result,
  );

  /// 검수 — 합의 결과
  ///
  /// In ko, this message translates to:
  /// **'합의'**
  String get labelingAgreed;

  /// 검수 — 합의 결과
  ///
  /// In ko, this message translates to:
  /// **'불일치'**
  String get labelingDisagreed;

  /// 라벨링 안내 — 과제 열림
  ///
  /// In ko, this message translates to:
  /// **'과제를 열었습니다. {step}.'**
  String labelingOpened(String step);

  /// 라벨링 안내 — 과제 없음
  ///
  /// In ko, this message translates to:
  /// **'지금 받을 과제가 없습니다. 잠시 뒤 다시 누르세요.'**
  String get labelingNoTask;

  /// 제출 성공 알림
  ///
  /// In ko, this message translates to:
  /// **'제출했습니다'**
  String get labelingSubmittedOk;

  /// 라벨링 안내 — 제출 뒤
  ///
  /// In ko, this message translates to:
  /// **'제출했습니다. 다음 과제를 받으려면 \"다음 과제 받기\" 를 누르세요.'**
  String get labelingSubmittedNext;

  /// 과제 반납 확인
  ///
  /// In ko, this message translates to:
  /// **'이 과제를 반납할까요? 다른 사람이 이어서 합니다.'**
  String get labelingReleaseConfirm;

  /// 과제 반납 버튼
  ///
  /// In ko, this message translates to:
  /// **'반납'**
  String get labelingRelease;

  /// 반납 성공 알림
  ///
  /// In ko, this message translates to:
  /// **'반납했습니다'**
  String get labelingReleasedOk;

  /// 라벨링 안내 — 반납 뒤
  ///
  /// In ko, this message translates to:
  /// **'반납했습니다.'**
  String get labelingReleasedSay;

  /// 라벨링 안내 — 유형 고름
  ///
  /// In ko, this message translates to:
  /// **'균열 유형: {type}.'**
  String labelingSayType(String type);

  /// 라벨링 안내 — 확신도 고름
  ///
  /// In ko, this message translates to:
  /// **'확신도: {confidence}.'**
  String labelingSayConfidence(String confidence);

  /// 라벨링 안내 — 박스 지움
  ///
  /// In ko, this message translates to:
  /// **'박스 {n} 을 지웠습니다. 남은 박스 {left}개.'**
  String labelingBoxRemoved(String n, String left);

  /// 라벨링 안내 — 첫 꼭짓점
  ///
  /// In ko, this message translates to:
  /// **'첫 꼭짓점을 찍었습니다. 맞은편 꼭짓점을 누르세요.'**
  String get labelingFirstCorner;

  /// 라벨링 안내 — 박스 너무 작음(누르기)
  ///
  /// In ko, this message translates to:
  /// **'박스가 너무 작아 넣지 않았습니다. 다시 두 점을 누르세요.'**
  String get labelingBoxTooSmallRetry;

  /// 라벨링 안내 — 박스 넣음
  ///
  /// In ko, this message translates to:
  /// **'{box} 을 넣었습니다.'**
  String labelingBoxAdded(String box);

  /// 좌표 입력 대화상자 제목
  ///
  /// In ko, this message translates to:
  /// **'좌표로 박스 넣기(%)'**
  String get labelingAddByNumbersTitle;

  /// 좌표 입력 칸
  ///
  /// In ko, this message translates to:
  /// **'왼쪽 가로 위치 %'**
  String get labelingLeftX;

  /// 좌표 입력 칸
  ///
  /// In ko, this message translates to:
  /// **'위쪽 세로 위치 %'**
  String get labelingTopY;

  /// 좌표 입력 칸
  ///
  /// In ko, this message translates to:
  /// **'오른쪽 가로 위치 %'**
  String get labelingRightX;

  /// 좌표 입력 칸
  ///
  /// In ko, this message translates to:
  /// **'아래쪽 세로 위치 %'**
  String get labelingBottomY;

  /// 좌표 입력 대화상자 버튼
  ///
  /// In ko, this message translates to:
  /// **'넣기'**
  String get labelingInsert;

  /// 라벨링 안내 — 박스 너무 작음(좌표)
  ///
  /// In ko, this message translates to:
  /// **'박스가 너무 작습니다. 한 변이 1 % 이상이어야 합니다.'**
  String get labelingBoxTooSmall;

  /// 라벨링 구역 제목
  ///
  /// In ko, this message translates to:
  /// **'오늘 작업량'**
  String get labelingTodayWorkload;

  /// 휴식 알림 띠
  ///
  /// In ko, this message translates to:
  /// **'{every}분 넘게 일했습니다. 10분 쉬고 오세요. 쉬는 동안 과제는 그대로 남습니다.'**
  String labelingBreakBanner(String every);

  /// 휴식 기록 버튼
  ///
  /// In ko, this message translates to:
  /// **'쉬었습니다'**
  String get labelingRested;

  /// 라벨링 안내 — 휴식 기록
  ///
  /// In ko, this message translates to:
  /// **'휴식 시간을 기록했습니다.'**
  String get labelingBreakRecorded;

  /// 안내 줄 스크린리더 라벨
  ///
  /// In ko, this message translates to:
  /// **'안내: {status}'**
  String labelingStatusSemantics(String status);

  /// 과제 받기 구역 제목
  ///
  /// In ko, this message translates to:
  /// **'과제 받기'**
  String get labelingClaimSection;

  /// 과제 받기 안내
  ///
  /// In ko, this message translates to:
  /// **'과제는 한 번에 1건씩 받습니다. 사진은 얼굴 · 번호판을 가린 뒤에만 보입니다.'**
  String get labelingClaimInfo;

  /// 다음 과제 받기 버튼
  ///
  /// In ko, this message translates to:
  /// **'다음 과제 받기 (N)'**
  String get labelingClaimNext;

  /// 작업 중 과제 구역 제목
  ///
  /// In ko, this message translates to:
  /// **'과제 {id} · {mode}'**
  String labelingTaskTitle(String id, String mode);

  /// 과제 방식 — 이중 라벨
  ///
  /// In ko, this message translates to:
  /// **'이중 라벨(2명)'**
  String get labelingDual;

  /// 과제 방식 — 단일 라벨
  ///
  /// In ko, this message translates to:
  /// **'단일 라벨'**
  String get labelingSingle;

  /// 이전 단계 버튼
  ///
  /// In ko, this message translates to:
  /// **'이전 (Esc)'**
  String get labelingPrevKey;

  /// 제출 버튼
  ///
  /// In ko, this message translates to:
  /// **'제출 (Ctrl+Enter)'**
  String get labelingSubmitKey;

  /// 다음 단계 버튼
  ///
  /// In ko, this message translates to:
  /// **'다음 (Ctrl+Enter)'**
  String get labelingNextKey;

  /// 위치 표시 단계 안내
  ///
  /// In ko, this message translates to:
  /// **'균열 양 끝을 감싸도록 사진 위를 두 번 누르세요(왼쪽 위 → 오른쪽 아래, 순서는 상관없음). 균열이 없으면 \"균열 없음\" 을 누릅니다.'**
  String get labelingLocateInfo;

  /// 사진 스크린리더 라벨
  ///
  /// In ko, this message translates to:
  /// **'과제 사진. 두 번 눌러 박스를 만듭니다. 지금 박스 {n}개.'**
  String labelingImageSemantics(String n);

  /// 사진 스크린리더 라벨(첫 꼭짓점 찍힘)
  ///
  /// In ko, this message translates to:
  /// **'과제 사진. 두 번 눌러 박스를 만듭니다. 지금 박스 {n}개. 첫 꼭짓점이 찍혀 있습니다.'**
  String labelingImageSemanticsPending(String n);

  /// 사진 못 불러옴 안내
  ///
  /// In ko, this message translates to:
  /// **'사진을 불러오지 못했습니다. 좌표 입력이나 \"균열 없음\" 을 쓸 수 있습니다.'**
  String get labelingImageFailed;

  /// 좌표 입력 버튼
  ///
  /// In ko, this message translates to:
  /// **'좌표로 박스 넣기'**
  String get labelingAddByNumbers;

  /// 박스 지우기 버튼 tooltip
  ///
  /// In ko, this message translates to:
  /// **'박스 {n} 지우기'**
  String labelingRemoveBox(String n);

  /// 확인 단계 · 검수 표 칸
  ///
  /// In ko, this message translates to:
  /// **'균열 유형'**
  String get labelingCrackType;

  /// 확인 단계 · 검수 표 칸
  ///
  /// In ko, this message translates to:
  /// **'확신도'**
  String get labelingConfidence;

  /// 확인 단계 · 검수 표 칸
  ///
  /// In ko, this message translates to:
  /// **'박스'**
  String get labelingBoxes;

  /// 확인 단계 — 아직 고르지 않음
  ///
  /// In ko, this message translates to:
  /// **'아직 고르지 않음'**
  String get labelingNotChosen;

  /// 확인 단계 — 박스 수
  ///
  /// In ko, this message translates to:
  /// **'{n}개'**
  String labelingBoxCount(String n);

  /// 확인 단계 — 제출 가능
  ///
  /// In ko, this message translates to:
  /// **'제출할 수 있습니다.'**
  String get labelingCanSubmit;

  /// 단축키 구역 제목
  ///
  /// In ko, this message translates to:
  /// **'키보드 단축키'**
  String get labelingShortcuts;

  /// 단축키 설명
  ///
  /// In ko, this message translates to:
  /// **'N 다음 과제 · 1~6 균열 유형 · Q 낮음 · W 보통 · E 높음 · Delete 마지막 박스 지우기 · Ctrl+Enter 다음 단계 · 제출 · Esc 이전 단계. Tab 으로 버튼을 옮겨 다니고 Enter · Space 로 누릅니다.'**
  String get labelingShortcutHelp;

  /// 한 글자 단축키 스위치
  ///
  /// In ko, this message translates to:
  /// **'한 글자 단축키 쓰기(N · 1~6 · Q W E)'**
  String get labelingLetterKeys;

  /// 한 글자 단축키 스위치 설명
  ///
  /// In ko, this message translates to:
  /// **'음성 입력 · 스위치 기기를 쓰면 끄세요.'**
  String get labelingLetterKeysHint;

  /// 검수 큐 상태 필터 — 전체
  ///
  /// In ko, this message translates to:
  /// **'판정 전 전부'**
  String get labelingAllBeforeDecision;

  /// 검수 큐 구역 제목
  ///
  /// In ko, this message translates to:
  /// **'라벨 큐'**
  String get labelingQueue;

  /// 검수 큐 표 칸
  ///
  /// In ko, this message translates to:
  /// **'과제'**
  String get labelingTask;

  /// 검수 큐 표 칸
  ///
  /// In ko, this message translates to:
  /// **'상태'**
  String get labelingStatus;

  /// 검수 큐 표 칸
  ///
  /// In ko, this message translates to:
  /// **'우선순위'**
  String get labelingPriority;

  /// 검수 표 칸
  ///
  /// In ko, this message translates to:
  /// **'라벨러'**
  String get labelingLabeler;

  /// 검수 큐 표 칸 — 제출 수
  ///
  /// In ko, this message translates to:
  /// **'제출'**
  String get labelingSubmitted;

  /// 검수 큐 표 칸 — 블러 처리
  ///
  /// In ko, this message translates to:
  /// **'블러'**
  String get labelingBlur;

  /// 블러 완료
  ///
  /// In ko, this message translates to:
  /// **'완료'**
  String get labelingBlurDone;

  /// 블러 미완료
  ///
  /// In ko, this message translates to:
  /// **'미완료'**
  String get labelingBlurNotDone;

  /// 검수 큐 표 칸
  ///
  /// In ko, this message translates to:
  /// **'출처'**
  String get labelingSource;

  /// 검수 큐 행 버튼
  ///
  /// In ko, this message translates to:
  /// **'열기'**
  String get labelingOpen;

  /// 검수 상세 구역 제목
  ///
  /// In ko, this message translates to:
  /// **'과제 {id}'**
  String labelingTaskId(String id);

  /// 검수 상세 항목
  ///
  /// In ko, this message translates to:
  /// **'이중 라벨'**
  String get labelingDualLabel;

  /// 검수 상세 — 이중 라벨 예
  ///
  /// In ko, this message translates to:
  /// **'예(2명)'**
  String get labelingYesTwo;

  /// 검수 상세 — 이중 라벨 아니오
  ///
  /// In ko, this message translates to:
  /// **'아니오(1명)'**
  String get labelingNoOne;

  /// 검수 상세 항목 — 지침 판
  ///
  /// In ko, this message translates to:
  /// **'지침'**
  String get labelingGuideline;

  /// 검수 상세 항목
  ///
  /// In ko, this message translates to:
  /// **'첫 제출자'**
  String get labelingFirstSubmitter;

  /// 라벨러 할당 버튼 · 대화상자 제목
  ///
  /// In ko, this message translates to:
  /// **'라벨러 할당'**
  String get labelingAssign;

  /// 라벨러 할당 입력 칸
  ///
  /// In ko, this message translates to:
  /// **'라벨러 직원 ID(UUID)'**
  String get labelingLabelerIdField;

  /// 라벨러 할당 입력 칸
  ///
  /// In ko, this message translates to:
  /// **'이중 라벨(2명)로 바꾸기'**
  String get labelingMakeDual;

  /// 라벨러 할당 대화상자 버튼
  ///
  /// In ko, this message translates to:
  /// **'할당'**
  String get labelingAssignSubmit;

  /// 라벨러 할당 성공 알림
  ///
  /// In ko, this message translates to:
  /// **'할당했습니다'**
  String get labelingAssigned;

  /// 검수 상세 — 제출 비교 줄
  ///
  /// In ko, this message translates to:
  /// **'제출 비교: {text}'**
  String labelingCompare(String text);

  /// 검수 제출 표 칸
  ///
  /// In ko, this message translates to:
  /// **'자리'**
  String get labelingSlot;

  /// 검수 제출 표 칸
  ///
  /// In ko, this message translates to:
  /// **'다각형'**
  String get labelingPolygons;

  /// 검수 제출 표 칸
  ///
  /// In ko, this message translates to:
  /// **'걸린 시간(초)'**
  String get labelingDurationSec;

  /// 제출 선택 승인 알림
  ///
  /// In ko, this message translates to:
  /// **'이 제출로 승인했습니다'**
  String get labelingApprovedWith;

  /// 제출 선택 승인 버튼
  ///
  /// In ko, this message translates to:
  /// **'이 라벨로 승인(자리 {slot})'**
  String labelingApproveSlot(String slot);

  /// 승인 성공 알림
  ///
  /// In ko, this message translates to:
  /// **'승인했습니다'**
  String get labelingApproved;

  /// 검수 승인 버튼
  ///
  /// In ko, this message translates to:
  /// **'승인'**
  String get labelingApprove;

  /// 검수 반려 버튼 · 대화상자 제목 · 대화상자 버튼
  ///
  /// In ko, this message translates to:
  /// **'반려'**
  String get labelingReject;

  /// 반려 입력 칸
  ///
  /// In ko, this message translates to:
  /// **'반려 사유(라벨러에게 전할 말)'**
  String get labelingRejectReason;

  /// 반려 성공 알림
  ///
  /// In ko, this message translates to:
  /// **'반려했습니다'**
  String get labelingRejected;

  /// 검수 판정 완료 띠
  ///
  /// In ko, this message translates to:
  /// **'판정 완료: {result} · {at}'**
  String labelingDecided(String result, String at);

  /// 판정 완료 결과 — 승인
  ///
  /// In ko, this message translates to:
  /// **'승인'**
  String get labelingDecisionApproved;

  /// 판정 완료 결과 — 반려
  ///
  /// In ko, this message translates to:
  /// **'반려'**
  String get labelingDecisionRejected;

  /// KPI(stalePending) — 오래된 미해결 중 이번 회차 지정 대기
  ///
  /// In ko, this message translates to:
  /// **'오래된 미해결'**
  String get fldMatchKpiStale;

  /// 절 제목 — 직전보다 오래된 회차에서 접근 불가로 남은 결함(staleOpen)
  ///
  /// In ko, this message translates to:
  /// **'오래된 미해결 ({count}) — 직전보다 오래된 회차에서 접근 불가로 남은 결함'**
  String fldMatchStaleTitle(int count);

  /// 절 설명 — 오래된 미해결 규칙
  ///
  /// In ko, this message translates to:
  /// **'직전 회차보다 오래된 회차의 결함 가운데 마지막 승계 상태가 접근 불가이고 그 뒤 연결도 보수 · 미발견 지정도 없는 결함입니다. 이번 회차에서 다시 지정해야 회차 마지막 구역을 잠글 수 있습니다(BR-FLD-005). 같은 균열을 이번 회차에서 찾았으면 그 결함의 진행 추적에서 연결하세요.'**
  String get fldMatchStaleIntro;

  /// 빈 값
  ///
  /// In ko, this message translates to:
  /// **'오래된 미해결 결함이 없습니다'**
  String get fldMatchStaleEmpty;

  /// 열 — 마지막으로 접근 불가를 지정한 회차(lastCarryRoundNo)
  ///
  /// In ko, this message translates to:
  /// **'접근 불가 지정 회차'**
  String get fldMatchColLastCarryRound;

  /// 열 — 그 회차의 접근 불가 사유(lastCarryReason)
  ///
  /// In ko, this message translates to:
  /// **'그때 사유'**
  String get fldMatchColLastCarryReason;

  /// 잠금 사유 종류 LINEAGE_CARRY_PENDING 중 stale=true(오래된 미해결)
  ///
  /// In ko, this message translates to:
  /// **'오래된 미해결'**
  String get fldAdmIssueStaleOpen;

  /// 422 승계 미지정 설명 — 오래된 미해결 항목 수
  ///
  /// In ko, this message translates to:
  /// **'직전보다 오래된 회차에서 접근 불가로 남은 결함 {count}건도 이번 회차에서 승계 상태를 다시 정해야 합니다.'**
  String fldAdmCarryStaleNote(int count);

  /// 알림 — 승계 검사를 끈 설정에서 미지정이 있는 채로 잠금(warnings)
  ///
  /// In ko, this message translates to:
  /// **'구역 잠금 — 승계 미지정 {count}건은 설정(lock-requires-carry=false)으로 통과했고 감사 로그에 남았습니다'**
  String fldAdmLockedWithWarnings(int count);

  /// 내 할 일 — HRQ 장애 인정 만료 임박 건수(집계 API, 개인 식별 없음). count = 사람 수, days = 기준 일수(서버 설정)
  ///
  /// In ko, this message translates to:
  /// **'{count}명 · {days}일 안 인정 끝'**
  String inboxHrqDisabilityExpiringTitle(int count, int days);

  /// 로그인 화면 오류 — OIDC 시작 · 복원 실패
  ///
  /// In ko, this message translates to:
  /// **'OIDC 오류: {error}'**
  String authOidcError(String error);

  /// 로그인 화면 오류 — refresh token 거절
  ///
  /// In ko, this message translates to:
  /// **'로그인이 만료되었습니다. 다시 로그인하세요({error})'**
  String authSessionExpired(String error);

  /// 로그인 화면 오류 — Android 로그인 실패
  ///
  /// In ko, this message translates to:
  /// **'OIDC 로그인 실패: {error}'**
  String authLoginFailed(String error);

  /// OIDC 오류 — 지원하지 않는 플랫폼
  ///
  /// In ko, this message translates to:
  /// **'이 플랫폼에서는 OIDC 로그인을 지원하지 않습니다(dev 모드 사용)'**
  String get authOidcUnsupported;

  /// OIDC 오류 — 콜백 state 가 다름
  ///
  /// In ko, this message translates to:
  /// **'state 불일치'**
  String get authStateMismatch;

  /// OIDC 오류 — code → token 교환 실패
  ///
  /// In ko, this message translates to:
  /// **'토큰 교환 실패 HTTP {status}'**
  String authTokenExchangeFailed(String status);

  /// OIDC 오류 — 로그인 응답에 code 없음
  ///
  /// In ko, this message translates to:
  /// **'로그인 응답에 code 가 없습니다'**
  String get authNoCode;

  /// OIDC 오류 — refresh token 거절
  ///
  /// In ko, this message translates to:
  /// **'refresh 거절 HTTP {status}'**
  String authRefreshRejected(String status);

  /// OIDC 오류 본문 — refresh token 없음
  ///
  /// In ko, this message translates to:
  /// **'refresh token 없음'**
  String get authNoRefreshToken;

  /// OIDC 오류 — 토큰 갱신 실패(네트워크 · 서버)
  ///
  /// In ko, this message translates to:
  /// **'토큰 갱신 실패 HTTP {status}'**
  String authRefreshFailed(String status);

  /// 원가 회계기간 — 마감 대화상자 제목
  ///
  /// In ko, this message translates to:
  /// **'회계 마감 (ADMIN)'**
  String get cstPerCloseDialog;

  /// 마감 대화상자 입력 칸 — 월
  ///
  /// In ko, this message translates to:
  /// **'월(yyyy-MM)'**
  String get cstPerMonthField;

  /// 마감 대화상자 제출 버튼
  ///
  /// In ko, this message translates to:
  /// **'마감'**
  String get cstPerClose;

  /// 알림 — 마감 완료(년-월)
  ///
  /// In ko, this message translates to:
  /// **'{ym} 마감'**
  String cstPerClosed(String ym);

  /// 알림 — 마감 불가 사유 목록
  ///
  /// In ko, this message translates to:
  /// **'마감 불가 — {blockers}'**
  String cstPerCloseBlocked(String blockers);

  /// 재오픈 대화상자 제목
  ///
  /// In ko, this message translates to:
  /// **'회계 재오픈 (SYSADMIN · 사유 필수) — {ym}'**
  String cstPerReopenDialog(String ym);

  /// 재오픈 대화상자 입력 칸 — 사유
  ///
  /// In ko, this message translates to:
  /// **'사유'**
  String get cstPerReason;

  /// 재오픈 제출 · 표 행 버튼
  ///
  /// In ko, this message translates to:
  /// **'재오픈'**
  String get cstPerReopen;

  /// /cst/periods 화면 제목
  ///
  /// In ko, this message translates to:
  /// **'원가 회계기간 (CST)'**
  String get cstPerTitle;

  /// 버튼 — 회계 마감
  ///
  /// In ko, this message translates to:
  /// **'회계 마감'**
  String get cstPerCloseBtn;

  /// 원가 회계기간 안내 띠
  ///
  /// In ko, this message translates to:
  /// **'마감 조건: HRQ 월 마감 수신 + HRQ↔CST 인·일 대사 MATCHED. 마감한 달에 들어오는 원가는 다음 열린 달로 넘어갑니다.'**
  String get cstPerBanner;

  /// 절 제목 — 회계기간 목록
  ///
  /// In ko, this message translates to:
  /// **'회계기간 · 대사 결과'**
  String get cstPerListTitle;

  /// 표 칸 — 월
  ///
  /// In ko, this message translates to:
  /// **'월'**
  String get cstPerColMonth;

  /// 표 칸 · 대사 상세 — 상태
  ///
  /// In ko, this message translates to:
  /// **'상태'**
  String get cstPerColStatus;

  /// 표 칸 — HRQ 마감 수신 시각
  ///
  /// In ko, this message translates to:
  /// **'HRQ 마감 수신'**
  String get cstPerColHrqClosed;

  /// 표 칸 — 대사 결과
  ///
  /// In ko, this message translates to:
  /// **'대사'**
  String get cstPerColRecon;

  /// 표 칸 — HRQ 인·일
  ///
  /// In ko, this message translates to:
  /// **'HRQ 인·일'**
  String get cstPerColHrqMandays;

  /// 표 칸 — CST 인·일
  ///
  /// In ko, this message translates to:
  /// **'CST 인·일'**
  String get cstPerColCstMandays;

  /// 표 칸 · 대사 상세 — 차이
  ///
  /// In ko, this message translates to:
  /// **'차이'**
  String get cstPerColDiff;

  /// 표 칸 — 마감 · 재오픈 시각
  ///
  /// In ko, this message translates to:
  /// **'마감 / 재오픈'**
  String get cstPerColCloseReopen;

  /// 절 제목 — 고른 달의 대사 상세
  ///
  /// In ko, this message translates to:
  /// **'{ym} 대사 상세'**
  String cstPerReconDetail(String ym);

  /// 대사 상세 — 시각
  ///
  /// In ko, this message translates to:
  /// **'시각'**
  String get cstPerTime;

  /// 대사 차이 표 — 빈 표
  ///
  /// In ko, this message translates to:
  /// **'차이 없음'**
  String get cstPerNoDiff;

  /// 표 칸 · 절 제목 — 프로젝트
  ///
  /// In ko, this message translates to:
  /// **'프로젝트'**
  String get cstPerColProject;

  /// 대사 차이 표 칸 — 기술자
  ///
  /// In ko, this message translates to:
  /// **'기술자'**
  String get cstPerColEngineer;

  /// 대사 차이 표 칸 — 등급
  ///
  /// In ko, this message translates to:
  /// **'등급'**
  String get cstPerColGrade;

  /// 대사 차이 표 칸 — 업무
  ///
  /// In ko, this message translates to:
  /// **'업무'**
  String get cstPerColWork;

  /// 대사 상세 — 결과 없음
  ///
  /// In ko, this message translates to:
  /// **'대사 결과 없음'**
  String get cstPerNoRecon;

  /// /cst/ledger 화면 제목
  ///
  /// In ko, this message translates to:
  /// **'원가 원장 · EVM'**
  String get cstLedTitle;

  /// 원가 원장 — 조회 버튼
  ///
  /// In ko, this message translates to:
  /// **'조회'**
  String get cstLedQuery;

  /// 절 제목 — EVM 추이(스냅샷 수)
  ///
  /// In ko, this message translates to:
  /// **'EVM 추이 (일별 스냅샷 {n})'**
  String cstLedEvmTrend(String n);

  /// EVM 추이 — 스냅샷 없음
  ///
  /// In ko, this message translates to:
  /// **'스냅샷 없음'**
  String get cstLedNoSnapshots;

  /// EVM 차트 세로 축 — 원
  ///
  /// In ko, this message translates to:
  /// **'원'**
  String get cstLedYWon;

  /// EVM 차트 계열 — PV
  ///
  /// In ko, this message translates to:
  /// **'PV 계획가치'**
  String get cstLedPv;

  /// EVM 차트 계열 — EV
  ///
  /// In ko, this message translates to:
  /// **'EV 획득가치'**
  String get cstLedEv;

  /// EVM 차트 계열 — AC
  ///
  /// In ko, this message translates to:
  /// **'AC 실제원가'**
  String get cstLedAc;

  /// SPI · CPI 차트 세로 축
  ///
  /// In ko, this message translates to:
  /// **'지수'**
  String get cstLedYIndex;

  /// 절 제목 — 원가 원장
  ///
  /// In ko, this message translates to:
  /// **'원가 원장 (append-only · 정정은 역분개 + 새 줄)'**
  String get cstLedLedgerTitle;

  /// 외화 원가요소 SUBCONTRACT
  ///
  /// In ko, this message translates to:
  /// **'외주(현지)'**
  String get cstFxeSubcontract;

  /// 외화 원가요소 TRAVEL
  ///
  /// In ko, this message translates to:
  /// **'여비'**
  String get cstFxeTravel;

  /// 외화 원가요소 LODGING
  ///
  /// In ko, this message translates to:
  /// **'숙박'**
  String get cstFxeLodging;

  /// 외화 원가요소 VEHICLE
  ///
  /// In ko, this message translates to:
  /// **'차량'**
  String get cstFxeVehicle;

  /// 외화 원가요소 EQUIP_USE
  ///
  /// In ko, this message translates to:
  /// **'장비 사용'**
  String get cstFxeEquipUse;

  /// 외화 원가요소 MATERIAL_TEST
  ///
  /// In ko, this message translates to:
  /// **'재료 시험'**
  String get cstFxeMaterialTest;

  /// 외화 원가요소 DRONE
  ///
  /// In ko, this message translates to:
  /// **'드론'**
  String get cstFxeDrone;

  /// 외화 원가요소 PRINTING
  ///
  /// In ko, this message translates to:
  /// **'인쇄'**
  String get cstFxePrinting;

  /// 외화 원가요소 OTHER
  ///
  /// In ko, this message translates to:
  /// **'기타'**
  String get cstFxeOther;

  /// 환율 입력 — 통화 선택 항목(ISO 4217 자릿수)
  ///
  /// In ko, this message translates to:
  /// **'{code} · {name} (소수 {digits}자리)'**
  String cstRateCurOption(String code, String name, String digits);

  /// 환율 입력 대화상자 제목
  ///
  /// In ko, this message translates to:
  /// **'환율 입력 (수동 · 재무/경영지원)'**
  String get cstRateDialog;

  /// 입력 칸 · 필터 · 표 칸 — 통화
  ///
  /// In ko, this message translates to:
  /// **'통화'**
  String get cstRateCurrency;

  /// 환율 입력 칸 — 일자
  ///
  /// In ko, this message translates to:
  /// **'환율 일자'**
  String get cstRateDate;

  /// 환율 입력 칸 — 1 단위당 KRW
  ///
  /// In ko, this message translates to:
  /// **'1 단위당 KRW (소수 6자리까지)'**
  String get cstRateKrwPerUnit;

  /// 환율 입력 칸 도움말 — 값 예시
  ///
  /// In ko, this message translates to:
  /// **'예: 1390.25 · VND 0.054712'**
  String get cstRateKrwHint;

  /// 환율 입력 칸 · 표 칸 — 출처
  ///
  /// In ko, this message translates to:
  /// **'출처'**
  String get cstRateSource;

  /// 환율 입력 칸 도움말 — 출처 예시
  ///
  /// In ko, this message translates to:
  /// **'예: 수동 · 합성 고시표 2026-12-01 매매기준율'**
  String get cstRateSourceHint;

  /// 입력 칸 — 메모
  ///
  /// In ko, this message translates to:
  /// **'메모'**
  String get cstRateMemo;

  /// 환율 입력 대화상자 제출 버튼
  ///
  /// In ko, this message translates to:
  /// **'입력'**
  String get cstRateSubmit;

  /// 환율 입력 대화상자 안내문
  ///
  /// In ko, this message translates to:
  /// **'저장한 환율은 고칠 수 없습니다. 틀리면 같은 통화 · 일자로 새 값을 넣습니다(정정).'**
  String get cstRateNote;

  /// /cst/fx-rates 화면 제목
  ///
  /// In ko, this message translates to:
  /// **'다통화 원가 · 환율'**
  String get cstRateTitle;

  /// 다통화 원가 화면 안내 띠
  ///
  /// In ko, this message translates to:
  /// **'해외 실적(동티모르 USD · 베트남 VND · 키르기스스탄 KGS 등)의 계약 · 원가를 KRW 환산과 원통화 두 벌로 봅니다. 환율은 수동 입력이며 외부 API 를 부르지 않습니다.'**
  String get cstRateBanner;

  /// 절 제목 — 환율 목록
  ///
  /// In ko, this message translates to:
  /// **'환율 (외화 1 단위당 KRW)'**
  String get cstRateSectionTitle;

  /// 통화 필터 · 선택 — 전체
  ///
  /// In ko, this message translates to:
  /// **'전체'**
  String get cstRateAll;

  /// 버튼 — 환율 입력
  ///
  /// In ko, this message translates to:
  /// **'환율 입력'**
  String get cstRateEnterBtn;

  /// 환율 표 — 빈 표
  ///
  /// In ko, this message translates to:
  /// **'입력한 환율이 없습니다'**
  String get cstRateEmpty;

  /// 환율 표 칸 — 일자
  ///
  /// In ko, this message translates to:
  /// **'일자'**
  String get cstRateColDate;

  /// 환율 표 칸 — 1 단위당 KRW
  ///
  /// In ko, this message translates to:
  /// **'KRW/1단위'**
  String get cstRateColKrwPerUnit;

  /// 환율 표 칸 — 정정
  ///
  /// In ko, this message translates to:
  /// **'정정'**
  String get cstRateColCorrection;

  /// 환율 표 — 뒤 값으로 정정된 행
  ///
  /// In ko, this message translates to:
  /// **'정정됨'**
  String get cstRateSuperseded;

  /// 환율 표 — 앞 값을 정정한 행
  ///
  /// In ko, this message translates to:
  /// **'정정 행'**
  String get cstRateCorrectionRow;

  /// 환율 표 칸 — 입력 시각
  ///
  /// In ko, this message translates to:
  /// **'입력'**
  String get cstRateColEntered;

  /// 다통화 원가 — 프로젝트 고르기 안내
  ///
  /// In ko, this message translates to:
  /// **'프로젝트를 고르세요'**
  String get cstCurPickProject;

  /// 평가 실행 대화상자 제목
  ///
  /// In ko, this message translates to:
  /// **'외화환산손익 평가 실행 (재무/경영지원)'**
  String get cstRevalDialog;

  /// 평가 입력 칸 · 표 칸 — 평가일
  ///
  /// In ko, this message translates to:
  /// **'평가일'**
  String get cstRevalDate;

  /// 평가 입력 칸 — 통화
  ///
  /// In ko, this message translates to:
  /// **'통화(비우면 전체)'**
  String get cstRevalCurrency;

  /// 평가 입력 칸 — 고른 프로젝트만
  ///
  /// In ko, this message translates to:
  /// **'고른 프로젝트만'**
  String get cstRevalOnlyProject;

  /// 평가 대화상자 제출 버튼
  ///
  /// In ko, this message translates to:
  /// **'평가'**
  String get cstRevalSubmit;

  /// 평가 대화상자 안내문
  ///
  /// In ko, this message translates to:
  /// **'계약 원통화를 평가일 이전 마지막 환율로 다시 환산한 KRW 와 계약 때 고정한 KRW 의 차이(미실현)를 원장에 남깁니다. 같은 평가일은 한 번만 기록되고, 이전 평가일보다 이른 날은 건너뜁니다. 월 마감 때는 그 달 말일로 자동 평가합니다.'**
  String get cstRevalNote;

  /// 절 제목 — 평가 기록
  ///
  /// In ko, this message translates to:
  /// **'외화환산손익 (미실현) 평가 기록'**
  String get cstRevalTitle;

  /// 버튼 — 평가 실행
  ///
  /// In ko, this message translates to:
  /// **'평가 실행'**
  String get cstRevalRun;

  /// 평가 기록 — 프로젝트 고르기 안내
  ///
  /// In ko, this message translates to:
  /// **'프로젝트를 고르면 그 프로젝트의 평가 기록을 봅니다'**
  String get cstRevalPickProject;

  /// 평가 기록 표 — 빈 표
  ///
  /// In ko, this message translates to:
  /// **'평가 기록이 없습니다'**
  String get cstRevalEmpty;

  /// 평가 표 칸 — 원통화 계약 금액
  ///
  /// In ko, this message translates to:
  /// **'계약(원통화)'**
  String get cstRevalColContractOrig;

  /// 평가 표 칸 — 고정 KRW 계약 금액
  ///
  /// In ko, this message translates to:
  /// **'계약 KRW(고정)'**
  String get cstRevalColContractKrw;

  /// 평가 표 칸 — 평가 환율
  ///
  /// In ko, this message translates to:
  /// **'평가 환율'**
  String get cstRevalColRate;

  /// 평가 표 칸 — 환산 차이 누계
  ///
  /// In ko, this message translates to:
  /// **'환산 차이 누계'**
  String get cstRevalColDiff;

  /// 평가 표 칸 — 이번 변화
  ///
  /// In ko, this message translates to:
  /// **'이번 변화'**
  String get cstRevalColDelta;

  /// 평가 표 칸 — 실행 방식
  ///
  /// In ko, this message translates to:
  /// **'실행'**
  String get cstRevalColTrigger;

  /// 평가 실행 방식 PERIOD_CLOSE
  ///
  /// In ko, this message translates to:
  /// **'월 마감'**
  String get cstRevalPeriodClose;

  /// 평가 실행 방식 — 수동
  ///
  /// In ko, this message translates to:
  /// **'수동'**
  String get cstRevalManual;

  /// 계약 통화 대화상자 제목
  ///
  /// In ko, this message translates to:
  /// **'계약 통화 지정 — 실행예산 Rev.{rev} (초안만)'**
  String cstCurContractDialog(String rev);

  /// 계약 통화 입력 칸 — 금액
  ///
  /// In ko, this message translates to:
  /// **'계약 금액(원통화)'**
  String get cstCurAmount;

  /// 계약 금액 칸 도움말
  ///
  /// In ko, this message translates to:
  /// **'ISO 4217 소수 자릿수까지'**
  String get cstCurAmountHint;

  /// 계약 통화 입력 칸 — 환율 기준일
  ///
  /// In ko, this message translates to:
  /// **'환율 기준일(외화)'**
  String get cstCurFxDate;

  /// 계약 통화 대화상자 제출 버튼
  ///
  /// In ko, this message translates to:
  /// **'지정'**
  String get cstCurSet;

  /// 계약 통화 대화상자 안내문
  ///
  /// In ko, this message translates to:
  /// **'외화면 기준일 이전 마지막 환율로 KRW 계약금액을 다시 계산합니다(원 단위 HALF_UP 1회).'**
  String get cstCurContractNote;

  /// 알림 — 계약 통화 지정 결과
  ///
  /// In ko, this message translates to:
  /// **'계약 {orig} → {krw}'**
  String cstCurContractSet(String orig, String krw);

  /// 외화 원가 대화상자 제목
  ///
  /// In ko, this message translates to:
  /// **'외화 원가 전기 (재무/경영지원)'**
  String get cstCurCostDialog;

  /// 외화 원가 입력 칸 — 원가요소
  ///
  /// In ko, this message translates to:
  /// **'원가요소'**
  String get cstCurCostElement;

  /// 외화 원가 입력 칸 — 전기일
  ///
  /// In ko, this message translates to:
  /// **'전기일'**
  String get cstCurPostingDate;

  /// 외화 원가 입력 칸 · 표 칸 — 원통화 금액
  ///
  /// In ko, this message translates to:
  /// **'원통화 금액'**
  String get cstCurOrigAmount;

  /// 원통화 금액 칸 도움말
  ///
  /// In ko, this message translates to:
  /// **'VND · JPY 는 정수, USD · KGS · EUR 는 소수 2자리까지'**
  String get cstCurOrigAmountHint;

  /// 외화 원가 입력 칸 — 환율 기준일
  ///
  /// In ko, this message translates to:
  /// **'환율 기준일(비우면 전기일)'**
  String get cstCurCostFxDate;

  /// 외화 원가 입력 칸 — WBS 코드
  ///
  /// In ko, this message translates to:
  /// **'WBS 코드(선택)'**
  String get cstCurWbs;

  /// 외화 원가 대화상자 제출 버튼
  ///
  /// In ko, this message translates to:
  /// **'전기'**
  String get cstCurPost;

  /// 외화 원가 대화상자 안내문
  ///
  /// In ko, this message translates to:
  /// **'원장은 고칠 수 없습니다. 틀리면 역분개합니다.'**
  String get cstCurCostNote;

  /// 알림 — 외화 원가 전기 결과
  ///
  /// In ko, this message translates to:
  /// **'전기 {orig} → {krw}'**
  String cstCurPosted(String orig, String krw);

  /// 알림 — 같은 원천을 다시 보냄
  ///
  /// In ko, this message translates to:
  /// **'이미 전기된 원천(멱등)'**
  String get cstCurAlreadyPosted;

  /// 절 제목 — 실행예산 계약 통화
  ///
  /// In ko, this message translates to:
  /// **'실행예산 계약 통화'**
  String get cstCurBudgetTitle;

  /// 버튼 — 외화 원가 전기
  ///
  /// In ko, this message translates to:
  /// **'외화 원가 전기'**
  String get cstCurPostBtn;

  /// 실행예산 표 — 빈 표
  ///
  /// In ko, this message translates to:
  /// **'실행예산 판이 없습니다'**
  String get cstCurNoBudget;

  /// 실행예산 표 칸 · 행 버튼 — 계약 통화
  ///
  /// In ko, this message translates to:
  /// **'계약 통화'**
  String get cstCurColContractCurrency;

  /// 실행예산 표 칸 — 원통화 계약 금액
  ///
  /// In ko, this message translates to:
  /// **'원통화 계약'**
  String get cstCurColOrigContract;

  /// 실행예산 표 칸 — KRW 계약 금액
  ///
  /// In ko, this message translates to:
  /// **'KRW 계약'**
  String get cstCurColKrwContract;

  /// 실행예산 표 칸 — 계약 환율
  ///
  /// In ko, this message translates to:
  /// **'환율'**
  String get cstCurColRate;

  /// 절 제목 — 통화 보기
  ///
  /// In ko, this message translates to:
  /// **'수익성 · EVM — KRW 와 원통화({cur})'**
  String cstCurViewTitle(String cur);

  /// 배지 — 통화 보기 기준
  ///
  /// In ko, this message translates to:
  /// **'기준 {basis}'**
  String cstCurBasis(String basis);

  /// 배지 — 평가 환율 · 날짜 · 지난 날 수
  ///
  /// In ko, this message translates to:
  /// **'평가 환율 {rate} ({date}, {days}일 전)'**
  String cstCurValRate(String rate, String date, String days);

  /// 수익성 표 칸 — 항목
  ///
  /// In ko, this message translates to:
  /// **'수익성'**
  String get cstCurColProfit;

  /// 환산 정보 — 계약 환율 KRW
  ///
  /// In ko, this message translates to:
  /// **'계약 KRW(계약 환율)'**
  String get cstCurKrwAtContract;

  /// 환산 정보 — 평가 환율 KRW
  ///
  /// In ko, this message translates to:
  /// **'계약 KRW(평가 환율)'**
  String get cstCurKrwAtValuation;

  /// 환산 정보 — 환산 차이
  ///
  /// In ko, this message translates to:
  /// **'환산 차이'**
  String get cstCurTranslationDiff;

  /// 환산 정보 — 원장 기록 누계
  ///
  /// In ko, this message translates to:
  /// **'원장 기록 환산손익(누계)'**
  String get cstCurRecorded;

  /// 소제목 — 원통화별 실적원가
  ///
  /// In ko, this message translates to:
  /// **'원통화별 실적원가'**
  String get cstCurActualByCurrency;

  /// 원통화별 원가 표 — 빈 표
  ///
  /// In ko, this message translates to:
  /// **'원가 없음'**
  String get cstCurNoCost;

  /// 원통화별 원가 표 칸 — 행 수
  ///
  /// In ko, this message translates to:
  /// **'행'**
  String get cstCurColRows;

  /// EVM 표 — 빈 표
  ///
  /// In ko, this message translates to:
  /// **'EVM 없음(승인된 실행예산 필요)'**
  String get cstCurNoEvm;

  /// 평가 결과 상태 POSTED
  ///
  /// In ko, this message translates to:
  /// **'기록'**
  String get cstRevalStPosted;

  /// 평가 결과 상태 UNCHANGED
  ///
  /// In ko, this message translates to:
  /// **'이미 평가(같은 날)'**
  String get cstRevalStUnchanged;

  /// 평가 결과 상태 SKIPPED_EARLIER
  ///
  /// In ko, this message translates to:
  /// **'건너뜀(이전 평가일보다 이름)'**
  String get cstRevalStSkippedEarlier;

  /// 평가 결과 상태 SKIPPED_NO_RATE
  ///
  /// In ko, this message translates to:
  /// **'건너뜀(환율 없음)'**
  String get cstRevalStSkippedNoRate;

  /// 평가 결과 상태 NOT_FOREIGN
  ///
  /// In ko, this message translates to:
  /// **'외화 계약 아님'**
  String get cstRevalStNotForeign;

  /// 알림 — 평가 실행 결과 요약
  ///
  /// In ko, this message translates to:
  /// **'평가일 {date} — 기록 {posted} · 이미 평가 {same} · 건너뜀 {skipped}'**
  String cstRevalSummary(
    String date,
    String posted,
    String same,
    String skipped,
  );

  /// 백만 원 표시(en · vi 미수 · 독촉 금액 — ko 화면은 cstEok 억 원을 쓴다)
  ///
  /// In ko, this message translates to:
  /// **'{amount}백만 원'**
  String cstMillionKrw(String amount);

  /// 알림 — 명세서 파일을 고르지 않음
  ///
  /// In ko, this message translates to:
  /// **'파일을 고르지 않았습니다(Android 업로드는 다음 단계 — web 에서 올리세요)'**
  String get fcdNoFilePicked;

  /// 알림 — 명세서 업로드 결과
  ///
  /// In ko, this message translates to:
  /// **'{file} — {status} · 행 {rows} · 오류 {errors}'**
  String fcdUploaded(String file, String status, String rows, String errors);

  /// 대화상자 제목 · 버튼 — 검토 큐 실행
  ///
  /// In ko, this message translates to:
  /// **'검토 큐 실행'**
  String get fcdRunQueue;

  /// 검토 큐 입력 칸 — 기간
  ///
  /// In ko, this message translates to:
  /// **'기간(yyyy-MM)'**
  String get fcdPeriodField;

  /// 검토 큐 입력 칸 — 정책
  ///
  /// In ko, this message translates to:
  /// **'정책'**
  String get fcdPolicy;

  /// 검토 큐 정책 MONTHLY_BUDGET
  ///
  /// In ko, this message translates to:
  /// **'MONTHLY_BUDGET (1,000건당 20건)'**
  String get fcdPolicyMonthly;

  /// 검토 큐 정책 THRESHOLD
  ///
  /// In ko, this message translates to:
  /// **'THRESHOLD (점수 60↑)'**
  String get fcdPolicyThreshold;

  /// 검토 큐 입력 칸 — 예외 건수
  ///
  /// In ko, this message translates to:
  /// **'예외: 1,000건당 건수(비우면 기본)'**
  String get fcdKPer1000;

  /// 검토 큐 입력 칸 — 예외 최소 점수
  ///
  /// In ko, this message translates to:
  /// **'예외: 최소 점수'**
  String get fcdMinScore;

  /// 검토 큐 입력 칸 — 예외 사유
  ///
  /// In ko, this message translates to:
  /// **'예외 사유(예외 값을 넣으면 필수)'**
  String get fcdOverrideReason;

  /// 검토 큐 대화상자 제출 버튼
  ///
  /// In ko, this message translates to:
  /// **'실행'**
  String get fcdRun;

  /// 알림 — 검토 큐 실행 결과
  ///
  /// In ko, this message translates to:
  /// **'검토 큐 {period}: 거래 {txns}건 중 {selected}건 선정, 케이스 {cases}건 열림'**
  String fcdQueueResult(
    String period,
    String txns,
    String selected,
    String cases,
  );

  /// /fcd/cases 화면 제목
  ///
  /// In ko, this message translates to:
  /// **'법인카드 검토 큐'**
  String get fcdCasesTitle;

  /// 버튼 — 명세서 업로드
  ///
  /// In ko, this message translates to:
  /// **'명세서 업로드'**
  String get fcdUploadStatement;

  /// 절 제목 — 케이스 목록
  ///
  /// In ko, this message translates to:
  /// **'케이스'**
  String get fcdCases;

  /// 표 칸 — 케이스 · 카드 번호
  ///
  /// In ko, this message translates to:
  /// **'번호'**
  String get fcdColNo;

  /// 표 칸 — 상태
  ///
  /// In ko, this message translates to:
  /// **'상태'**
  String get fcdColStatus;

  /// 표 칸 — 등급
  ///
  /// In ko, this message translates to:
  /// **'등급'**
  String get fcdColGrade;

  /// 표 칸 — 점수
  ///
  /// In ko, this message translates to:
  /// **'점수'**
  String get fcdColScore;

  /// 케이스 표 칸 — 대상 직원
  ///
  /// In ko, this message translates to:
  /// **'대상'**
  String get fcdColSubject;

  /// 케이스 표 칸 — 기한
  ///
  /// In ko, this message translates to:
  /// **'기한'**
  String get fcdColDue;

  /// 케이스 표 칸 — 감사 표본
  ///
  /// In ko, this message translates to:
  /// **'표본'**
  String get fcdColSample;

  /// 케이스 표 — 감사 표본 표시
  ///
  /// In ko, this message translates to:
  /// **'감사 표본'**
  String get fcdAuditSample;

  /// 절 제목 — 케이스 상세
  ///
  /// In ko, this message translates to:
  /// **'케이스 {no}'**
  String fcdCaseTitle(String no);

  /// 케이스 정보 — 열린 사유
  ///
  /// In ko, this message translates to:
  /// **'열린 사유'**
  String get fcdOpenedReason;

  /// 케이스 정보 — 열린 시각
  ///
  /// In ko, this message translates to:
  /// **'열림'**
  String get fcdOpenedAt;

  /// 케이스 정보 · 카드 표 칸 — 정지 검토
  ///
  /// In ko, this message translates to:
  /// **'정지 검토'**
  String get fcdSuspension;

  /// 예
  ///
  /// In ko, this message translates to:
  /// **'예'**
  String get fcdYes;

  /// 아니오
  ///
  /// In ko, this message translates to:
  /// **'아니오'**
  String get fcdNo;

  /// 케이스 정보 · 입력 칸 · 버튼 — 판정
  ///
  /// In ko, this message translates to:
  /// **'판정'**
  String get fcdLabel;

  /// 케이스 정보 — 판정 사유
  ///
  /// In ko, this message translates to:
  /// **'판정 사유'**
  String get fcdResolution;

  /// 알림 — 소명 요청
  ///
  /// In ko, this message translates to:
  /// **'소명 요청 → {to} (기한 {due})'**
  String fcdExplanationRequested(String to, String due);

  /// 버튼 — 소명 요청
  ///
  /// In ko, this message translates to:
  /// **'소명 요청'**
  String get fcdRequestExplanation;

  /// 대화상자 제목 · 버튼 — 소명 제출
  ///
  /// In ko, this message translates to:
  /// **'소명 제출'**
  String get fcdSubmitExplanation;

  /// 알림 — 소명 제출 완료
  ///
  /// In ko, this message translates to:
  /// **'소명 제출'**
  String get fcdExplanationSubmitted;

  /// 소명 입력 칸 — 용도
  ///
  /// In ko, this message translates to:
  /// **'용도'**
  String get fcdPurpose;

  /// 소명 용도 BUSINESS
  ///
  /// In ko, this message translates to:
  /// **'업무 (BUSINESS)'**
  String get fcdPurposeBusiness;

  /// 소명 용도 MEAL
  ///
  /// In ko, this message translates to:
  /// **'회식 · 식대 (MEAL)'**
  String get fcdPurposeMeal;

  /// 소명 용도 SUPPLIES
  ///
  /// In ko, this message translates to:
  /// **'물품 구매 (SUPPLIES)'**
  String get fcdPurposeSupplies;

  /// 소명 용도 OTHER
  ///
  /// In ko, this message translates to:
  /// **'기타 (OTHER)'**
  String get fcdPurposeOther;

  /// 소명 입력 칸 — 내용
  ///
  /// In ko, this message translates to:
  /// **'소명 내용'**
  String get fcdExplanationText;

  /// 소명 대화상자 제출 버튼
  ///
  /// In ko, this message translates to:
  /// **'제출'**
  String get fcdSubmit;

  /// 버튼 — 보완 요청
  ///
  /// In ko, this message translates to:
  /// **'보완 요청'**
  String get fcdRequestSupplement;

  /// 알림 — 보완 요청 완료
  ///
  /// In ko, this message translates to:
  /// **'보완 요청'**
  String get fcdSupplementRequested;

  /// 버튼 — 상향
  ///
  /// In ko, this message translates to:
  /// **'상향'**
  String get fcdEscalate;

  /// 알림 — 상향 완료
  ///
  /// In ko, this message translates to:
  /// **'상향'**
  String get fcdEscalated;

  /// 대화상자 제목 — 감사 판정
  ///
  /// In ko, this message translates to:
  /// **'감사 판정'**
  String get fcdAuditDecisionDialog;

  /// 판정 입력 칸 — 사유
  ///
  /// In ko, this message translates to:
  /// **'사유'**
  String get fcdReason;

  /// 판정 입력 칸 — 환수 금액
  ///
  /// In ko, this message translates to:
  /// **'환수 금액(부정 사용일 때)'**
  String get fcdRecoveryAmount;

  /// 알림 — 판정 결과
  ///
  /// In ko, this message translates to:
  /// **'판정: {label} ({status})'**
  String fcdDecided(String label, String status);

  /// 소제목 — 케이스 거래
  ///
  /// In ko, this message translates to:
  /// **'거래'**
  String get fcdTxns;

  /// JSON 대화상자 제목 — 거래의 탐지 규칙
  ///
  /// In ko, this message translates to:
  /// **'탐지 규칙 (hits) — {merchant}'**
  String fcdRiskRules(String merchant);

  /// 거래 표 칸 — 승인 일시
  ///
  /// In ko, this message translates to:
  /// **'승인 일시'**
  String get fcdColApprovedAt;

  /// 거래 표 칸 — 가맹점
  ///
  /// In ko, this message translates to:
  /// **'가맹점'**
  String get fcdColMerchant;

  /// 거래 표 칸 — 금액
  ///
  /// In ko, this message translates to:
  /// **'금액'**
  String get fcdColAmount;

  /// 거래 표 칸 — 카드 번호(가림)
  ///
  /// In ko, this message translates to:
  /// **'카드'**
  String get fcdColCard;

  /// 거래 표 칸 — 위험 점수
  ///
  /// In ko, this message translates to:
  /// **'위험 점수'**
  String get fcdColRiskScore;

  /// 소제목 — 케이스 이력
  ///
  /// In ko, this message translates to:
  /// **'이력'**
  String get fcdHistory;

  /// 이력 표 칸 — 시각
  ///
  /// In ko, this message translates to:
  /// **'시각'**
  String get fcdColTime;

  /// 이력 표 칸 — 이벤트
  ///
  /// In ko, this message translates to:
  /// **'이벤트'**
  String get fcdColEvent;

  /// 이력 표 칸 — 처리자
  ///
  /// In ko, this message translates to:
  /// **'처리자'**
  String get fcdColActor;

  /// 이력 표 칸 — 메모
  ///
  /// In ko, this message translates to:
  /// **'메모'**
  String get fcdColNote;

  /// /fcd/imports 화면 제목
  ///
  /// In ko, this message translates to:
  /// **'법인카드 가져오기 · 중복 확인'**
  String get fcdImportsTitle;

  /// 탭 — 가져오기 배치
  ///
  /// In ko, this message translates to:
  /// **'가져오기 배치'**
  String get fcdTabBatches;

  /// 버튼 — 배치 목록 CSV 내보내기
  ///
  /// In ko, this message translates to:
  /// **'목록 CSV'**
  String get fcdListCsv;

  /// JSON 대화상자 제목 — 배치 상세
  ///
  /// In ko, this message translates to:
  /// **'배치 {file}'**
  String fcdBatchTitle(String file);

  /// 배치 표 · CSV 칸 — 파일
  ///
  /// In ko, this message translates to:
  /// **'파일'**
  String get fcdColFile;

  /// 배치 표 · CSV 칸 — 채널
  ///
  /// In ko, this message translates to:
  /// **'채널'**
  String get fcdColChannel;

  /// 배치 표 · CSV 칸 — 형식
  ///
  /// In ko, this message translates to:
  /// **'형식'**
  String get fcdColFormat;

  /// 배치 표 · CSV 칸 — 인코딩
  ///
  /// In ko, this message translates to:
  /// **'인코딩'**
  String get fcdColEncoding;

  /// 배치 표 · CSV 칸 — 행 수
  ///
  /// In ko, this message translates to:
  /// **'행'**
  String get fcdColRows;

  /// 배치 표 · CSV 칸 — 오류 수
  ///
  /// In ko, this message translates to:
  /// **'오류'**
  String get fcdColErrors;

  /// 배치 표 · CSV 칸 — 매핑 프로파일
  ///
  /// In ko, this message translates to:
  /// **'프로파일'**
  String get fcdColProfile;

  /// 배치 표 · CSV 칸 — 업로드 시각
  ///
  /// In ko, this message translates to:
  /// **'업로드'**
  String get fcdColUploaded;

  /// 버튼 — 오류 행 CSV 내려받기
  ///
  /// In ko, this message translates to:
  /// **'오류 CSV'**
  String get fcdErrorsCsv;

  /// 알림 — 배치 확정
  ///
  /// In ko, this message translates to:
  /// **'확정 — {status}'**
  String fcdCommitted(String status);

  /// 버튼 — 배치 확정
  ///
  /// In ko, this message translates to:
  /// **'확정'**
  String get fcdCommit;

  /// 알림 — 배치 폐기
  ///
  /// In ko, this message translates to:
  /// **'폐기'**
  String get fcdDiscarded;

  /// 버튼 — 배치 폐기
  ///
  /// In ko, this message translates to:
  /// **'폐기'**
  String get fcdDiscard;

  /// 탭 — 중복 확인 큐
  ///
  /// In ko, this message translates to:
  /// **'중복 확인 큐'**
  String get fcdTabDedup;

  /// 중복 표 — 빈 표
  ///
  /// In ko, this message translates to:
  /// **'확인할 중복 후보 없음'**
  String get fcdNoDedup;

  /// 중복 표 칸 — 기존 거래
  ///
  /// In ko, this message translates to:
  /// **'기존 거래'**
  String get fcdColExistingTxn;

  /// 중복 표 칸 — 새 거래
  ///
  /// In ko, this message translates to:
  /// **'새로 들어온 거래'**
  String get fcdColNewTxn;

  /// 중복 표 칸 — 특징 점수
  ///
  /// In ko, this message translates to:
  /// **'특징 점수'**
  String get fcdColFeatures;

  /// 중복 표 칸 — 결정
  ///
  /// In ko, this message translates to:
  /// **'결정'**
  String get fcdColDecision;

  /// 중복 표 칸 — 생성 시각
  ///
  /// In ko, this message translates to:
  /// **'생성'**
  String get fcdColCreated;

  /// 알림 — 중복 합침
  ///
  /// In ko, this message translates to:
  /// **'같은 거래로 합침'**
  String get fcdMerged;

  /// 버튼 — 중복 합치기
  ///
  /// In ko, this message translates to:
  /// **'합치기'**
  String get fcdMerge;

  /// 알림 — 따로 유지
  ///
  /// In ko, this message translates to:
  /// **'다른 거래로 유지'**
  String get fcdKeptSeparate;

  /// 버튼 — 따로 유지
  ///
  /// In ko, this message translates to:
  /// **'따로'**
  String get fcdSeparate;

  /// /fcd/rulesets 화면 제목
  ///
  /// In ko, this message translates to:
  /// **'부정사용 탐지 룰셋'**
  String get fcdRulesetsTitle;

  /// 대화상자 제목 — 룰셋 초안 등록
  ///
  /// In ko, this message translates to:
  /// **'새 버전 초안 등록 (YAML)'**
  String get fcdDraftDialog;

  /// 버튼 · 제출 — 초안 등록
  ///
  /// In ko, this message translates to:
  /// **'초안 등록'**
  String get fcdDraftSubmit;

  /// 알림 — 초안 등록 결과
  ///
  /// In ko, this message translates to:
  /// **'초안 {version} — 규칙 {rules}개'**
  String fcdDraftRegistered(String version, String rules);

  /// 룰셋 화면 안내 띠
  ///
  /// In ko, this message translates to:
  /// **'4-eyes: 작성자 본인은 승인할 수 없습니다(감사 · 임원이 승인).'**
  String get fcdFourEyesBanner;

  /// 절 제목 — 룰셋 버전
  ///
  /// In ko, this message translates to:
  /// **'버전'**
  String get fcdVersions;

  /// 룰셋 표 칸 — 버전
  ///
  /// In ko, this message translates to:
  /// **'버전'**
  String get fcdColVersion;

  /// 룰셋 표 칸 — 이름
  ///
  /// In ko, this message translates to:
  /// **'이름'**
  String get fcdColName;

  /// 룰셋 표 칸 — 시행 기간
  ///
  /// In ko, this message translates to:
  /// **'시행'**
  String get fcdColEffective;

  /// 룰셋 표 칸 — 작성자
  ///
  /// In ko, this message translates to:
  /// **'작성'**
  String get fcdColAuthor;

  /// 룰셋 표 칸 — 승인자
  ///
  /// In ko, this message translates to:
  /// **'승인'**
  String get fcdColApprover;

  /// 룰셋 표 칸 — 원천
  ///
  /// In ko, this message translates to:
  /// **'원천'**
  String get fcdColSource;

  /// 알림 — 룰셋 승인
  ///
  /// In ko, this message translates to:
  /// **'승인 {version} → {status}'**
  String fcdRulesetApproved(String version, String status);

  /// 버튼 — 룰셋 4-eyes 승인
  ///
  /// In ko, this message translates to:
  /// **'4-eyes 승인'**
  String get fcdFourEyesApprove;

  /// /fcd/cards 화면 제목
  ///
  /// In ko, this message translates to:
  /// **'법인카드 목록'**
  String get fcdCardsTitle;

  /// 절 제목 — 카드 목록
  ///
  /// In ko, this message translates to:
  /// **'카드 (번호는 가린 값만 저장 · 표시)'**
  String get fcdCardsSection;

  /// 카드 표 칸 — 카드사
  ///
  /// In ko, this message translates to:
  /// **'카드사'**
  String get fcdColCardCompany;

  /// 카드 표 칸 — 별칭
  ///
  /// In ko, this message translates to:
  /// **'별칭'**
  String get fcdColAlias;

  /// 카드 표 칸 — 종류
  ///
  /// In ko, this message translates to:
  /// **'종류'**
  String get fcdColType;

  /// 카드 표 칸 — 소지자
  ///
  /// In ko, this message translates to:
  /// **'소지자'**
  String get fcdColHolder;

  /// 카드 표 칸 — 부서
  ///
  /// In ko, this message translates to:
  /// **'부서'**
  String get fcdColDept;

  /// 카드 표 칸 — 건당 한도
  ///
  /// In ko, this message translates to:
  /// **'건당 한도'**
  String get fcdColLimitTxn;

  /// 카드 표 칸 — 일 한도
  ///
  /// In ko, this message translates to:
  /// **'일 한도'**
  String get fcdColLimitDaily;

  /// 카드 표 칸 — 월 한도
  ///
  /// In ko, this message translates to:
  /// **'월 한도'**
  String get fcdColLimitMonthly;

  /// 카드 표 — 정지 검토 대상(사유)
  ///
  /// In ko, this message translates to:
  /// **'예 — {reason}'**
  String fcdDeactivationYes(String reason);

  /// 내 할 일 출처 sal-discount
  ///
  /// In ko, this message translates to:
  /// **'견적 할인 승인'**
  String get inboxSrcSalDiscount;

  /// 내 할 일 출처 cst-budget
  ///
  /// In ko, this message translates to:
  /// **'실행예산 결재'**
  String get inboxSrcCstBudget;

  /// 내 할 일 출처 cst-rate
  ///
  /// In ko, this message translates to:
  /// **'표준 노임 단가 승인'**
  String get inboxSrcCstRate;

  /// 내 할 일 출처 hrq-timesheet
  ///
  /// In ko, this message translates to:
  /// **'타임시트 승인'**
  String get inboxSrcHrqTimesheet;

  /// 내 할 일 출처 qar-assignment
  ///
  /// In ko, this message translates to:
  /// **'QAR 검토 배정'**
  String get inboxSrcQarAssignment;

  /// 내 할 일 출처 fcd-ruleset
  ///
  /// In ko, this message translates to:
  /// **'탐지 룰셋 승인(4-eyes)'**
  String get inboxSrcFcdRuleset;

  /// 내 할 일 출처 fcd-case
  ///
  /// In ko, this message translates to:
  /// **'법인카드 건'**
  String get inboxSrcFcdCase;

  /// 내 할 일 출처 aip-promotion
  ///
  /// In ko, this message translates to:
  /// **'AI 모델 승격 승인'**
  String get inboxSrcAipPromotion;

  /// 내 할 일 출처 dem
  ///
  /// In ko, this message translates to:
  /// **'감리 정정 · 리비전'**
  String get inboxSrcDem;

  /// QAR 배정 단계 QA_REVIEW
  ///
  /// In ko, this message translates to:
  /// **'QA 검토'**
  String get inboxStepQaReview;

  /// QAR 배정 단계 PEER_REVIEW
  ///
  /// In ko, this message translates to:
  /// **'동료 검토'**
  String get inboxStepPeerReview;

  /// QAR 배정 단계 FINAL_APPROVAL
  ///
  /// In ko, this message translates to:
  /// **'최종 승인'**
  String get inboxStepFinalApproval;

  /// 할 일 종류 — 할인 승인
  ///
  /// In ko, this message translates to:
  /// **'할인 승인'**
  String get inboxKindDiscount;

  /// 할 일 내용 — 견적 할인 승인(견적 번호 · 판 · 할인율)
  ///
  /// In ko, this message translates to:
  /// **'{estimate} v{version} — 할인 {rate} 승인'**
  String inboxDiscountTitle(String estimate, String version, String rate);

  /// 할 일 내용 — 영업 기회 · 할인 한도
  ///
  /// In ko, this message translates to:
  /// **'{opportunity} · 한도 {limit}'**
  String inboxDiscountDetail(String opportunity, String limit);

  /// 할 일 종류 — 예산 결재
  ///
  /// In ko, this message translates to:
  /// **'예산 결재'**
  String get inboxKindBudget;

  /// 할 일 내용 — 실행예산 결재
  ///
  /// In ko, this message translates to:
  /// **'실행예산 Rev.{rev} 결재 ({status})'**
  String inboxBudgetTitle(String rev, String status);

  /// 할 일 내용 — BAC(원) · 예상 이익률
  ///
  /// In ko, this message translates to:
  /// **'BAC {bac}원 · 예상 이익률 {margin}%'**
  String inboxBudgetDetail(String bac, String margin);

  /// 할 일 종류 — 요율 승인
  ///
  /// In ko, this message translates to:
  /// **'요율 승인'**
  String get inboxKindRate;

  /// 할 일 내용 — 요율 승인(종류 · 코드 · 값)
  ///
  /// In ko, this message translates to:
  /// **'{kind} {code} {value} 승인'**
  String inboxRateTitle(String kind, String code, String value);

  /// 할 일 종류 — 타임시트 승인
  ///
  /// In ko, this message translates to:
  /// **'타임시트 승인'**
  String get inboxKindTimesheet;

  /// 할 일 내용 — 타임시트(사번 · 이름 · 주 · 건수 · 시간)
  ///
  /// In ko, this message translates to:
  /// **'{empNo} {name} — {week} {entries}건 · {hours}시간'**
  String inboxTimesheetTitle(
    String empNo,
    String name,
    String week,
    String entries,
    String hours,
  );

  /// 할 일 내용 — 타임시트 프로젝트
  ///
  /// In ko, this message translates to:
  /// **'프로젝트 {project} (내가 책임자)'**
  String inboxTimesheetDetail(String project);

  /// 할 일 내용 — QAR 배정(보고서 유형 · 단계 · 라운드 · 리비전)
  ///
  /// In ko, this message translates to:
  /// **'{type} 보고서 {step} (라운드 {round} · Rev.{rev})'**
  String inboxQarTitle(String type, String step, String round, String rev);

  /// 할 일 내용 — 기한
  ///
  /// In ko, this message translates to:
  /// **'기한 {due}'**
  String inboxDue(String due);

  /// 할 일 종류 — 룰셋 승인
  ///
  /// In ko, this message translates to:
  /// **'룰셋 승인'**
  String get inboxKindRuleset;

  /// 할 일 내용 — 룰셋 승인
  ///
  /// In ko, this message translates to:
  /// **'룰셋 {version} 승인'**
  String inboxRulesetTitle(String version);

  /// 할 일 내용 — 룰셋 시행일
  ///
  /// In ko, this message translates to:
  /// **'{date} 시행'**
  String inboxRulesetDetail(String date);

  /// 할 일 종류 — 법인카드 소명 제출(본인)
  ///
  /// In ko, this message translates to:
  /// **'소명 제출'**
  String get inboxKindExplain;

  /// 할 일 종류 — 법인카드 판정(감사)
  ///
  /// In ko, this message translates to:
  /// **'판정'**
  String get inboxKindJudge;

  /// 할 일 내용 — 소명 요청 받은 케이스
  ///
  /// In ko, this message translates to:
  /// **'{no} 소명 요청'**
  String inboxCaseExplainTitle(String no);

  /// 할 일 내용 — 판정 대기 케이스
  ///
  /// In ko, this message translates to:
  /// **'{no} 판정 대기'**
  String inboxCaseJudgeTitle(String no);

  /// 할 일 종류 — AI 모델 승격 승인
  ///
  /// In ko, this message translates to:
  /// **'승격 승인'**
  String get inboxKindPromotion;

  /// 할 일 내용 — AI 모델 승격(이름 · 판 · 단계 · 승인 역할)
  ///
  /// In ko, this message translates to:
  /// **'{name} {version} → {to} 승인({approver})'**
  String inboxPromotionTitle(
    String name,
    String version,
    String to,
    String approver,
  );

  /// 할 일 종류 — 감리일지 정정 요청
  ///
  /// In ko, this message translates to:
  /// **'정정 요청'**
  String get inboxKindAmend;

  /// 할 일 내용 — 감리일지 정정 요청 수
  ///
  /// In ko, this message translates to:
  /// **'감리일지 {date} 정정 요청 {n}건'**
  String inboxAmendTitle(String date, String n);

  /// 할 일 종류 — 문서 리비전 승인
  ///
  /// In ko, this message translates to:
  /// **'리비전 승인'**
  String get inboxKindRevision;

  /// 할 일 내용 — 문서 리비전 내부 검토 승인
  ///
  /// In ko, this message translates to:
  /// **'{doc} Rev.{rev} 내부 검토 승인'**
  String inboxRevisionTitle(String doc, String rev);

  /// /inbox 화면 제목 · 머리글 배지 도움말
  ///
  /// In ko, this message translates to:
  /// **'내 할 일'**
  String get inboxTitle;

  /// 내 할 일 — 새로 고침 버튼
  ///
  /// In ko, this message translates to:
  /// **'새로 고침'**
  String get inboxRefresh;

  /// 절 제목 — 내 할 일 출처
  ///
  /// In ko, this message translates to:
  /// **'출처'**
  String get inboxSources;

  /// 절 제목 — 할 일 목록
  ///
  /// In ko, this message translates to:
  /// **'할 일 목록'**
  String get inboxList;

  /// 할 일 표 — 빈 표
  ///
  /// In ko, this message translates to:
  /// **'할 일이 없습니다'**
  String get inboxEmpty;

  /// 할 일 표 칸 — 모듈
  ///
  /// In ko, this message translates to:
  /// **'모듈'**
  String get inboxColModule;

  /// 할 일 표 칸 — 종류
  ///
  /// In ko, this message translates to:
  /// **'종류'**
  String get inboxColKind;

  /// 할 일 표 칸 — 내용
  ///
  /// In ko, this message translates to:
  /// **'내용'**
  String get inboxColContent;

  /// 할 일 표 칸 — 요청 시각
  ///
  /// In ko, this message translates to:
  /// **'요청 시각'**
  String get inboxColRequestedAt;

  /// AI 지적 분류 NUM_MISMATCH
  ///
  /// In ko, this message translates to:
  /// **'수치 불일치(물량표 · 본문)'**
  String get qarCatNumMismatch;

  /// AI 지적 분류 MISSING_EVIDENCE
  ///
  /// In ko, this message translates to:
  /// **'근거 누락(등급 근거 등)'**
  String get qarCatMissingEvidence;

  /// AI 지적 분류 LOGIC_GAP
  ///
  /// In ko, this message translates to:
  /// **'논리 비약'**
  String get qarCatLogicGap;

  /// AI 지적 분류 RISKY_PHRASE
  ///
  /// In ko, this message translates to:
  /// **'위험 표현'**
  String get qarCatRiskyPhrase;

  /// AI 지적 분류 MISSING_SECTION
  ///
  /// In ko, this message translates to:
  /// **'누락 항목'**
  String get qarCatMissingSection;

  /// AI 지적 심각도 CRITICAL
  ///
  /// In ko, this message translates to:
  /// **'치명'**
  String get qarSevCritical;

  /// AI 지적 심각도 MAJOR
  ///
  /// In ko, this message translates to:
  /// **'중대'**
  String get qarSevMajor;

  /// AI 지적 심각도 MINOR
  ///
  /// In ko, this message translates to:
  /// **'경미'**
  String get qarSevMinor;

  /// AI 지적 심각도 INFO
  ///
  /// In ko, this message translates to:
  /// **'참고'**
  String get qarSevInfo;

  /// AI 지적 결정 상태 OPEN · KPI
  ///
  /// In ko, this message translates to:
  /// **'미결정'**
  String get qarStOpen;

  /// AI 지적 결정 상태 ADOPTED
  ///
  /// In ko, this message translates to:
  /// **'수락(코멘트 생성)'**
  String get qarStAdopted;

  /// AI 지적 결정 상태 DISMISSED · KPI
  ///
  /// In ko, this message translates to:
  /// **'기각'**
  String get qarStDismissed;

  /// 기각 사유 FALSE_POSITIVE
  ///
  /// In ko, this message translates to:
  /// **'오탐'**
  String get qarDisFalsePositive;

  /// 기각 사유 NOT_IMPORTANT
  ///
  /// In ko, this message translates to:
  /// **'중요하지 않음'**
  String get qarDisNotImportant;

  /// 기각 사유 ALREADY_FIXED
  ///
  /// In ko, this message translates to:
  /// **'이미 고침'**
  String get qarDisAlreadyFixed;

  /// AI 작업 상태 QUEUED
  ///
  /// In ko, this message translates to:
  /// **'대기'**
  String get qarJobQueued;

  /// AI 작업 상태 RUNNING
  ///
  /// In ko, this message translates to:
  /// **'실행 중'**
  String get qarJobRunning;

  /// AI 작업 상태 DONE
  ///
  /// In ko, this message translates to:
  /// **'완료'**
  String get qarJobDone;

  /// AI 작업 상태 TIMEOUT
  ///
  /// In ko, this message translates to:
  /// **'시간 초과'**
  String get qarJobTimeout;

  /// AI 작업 상태 FAILED
  ///
  /// In ko, this message translates to:
  /// **'실패'**
  String get qarJobFailed;

  /// 인용 검증 거부 사유 NO_CITATION
  ///
  /// In ko, this message translates to:
  /// **'인용 없음'**
  String get qarGuardNoCitation;

  /// 인용 검증 거부 사유 NO_REPORT_CITATION
  ///
  /// In ko, this message translates to:
  /// **'보고서 인용 없음'**
  String get qarGuardNoReportCitation;

  /// 인용 검증 거부 사유 UNKNOWN_BLOCK
  ///
  /// In ko, this message translates to:
  /// **'없는 블록 인용'**
  String get qarGuardUnknownBlock;

  /// 인용 검증 거부 사유 UNKNOWN_ANCHOR
  ///
  /// In ko, this message translates to:
  /// **'앵커 없는 블록'**
  String get qarGuardUnknownAnchor;

  /// 인용 검증 거부 사유 QUOTE_NOT_FOUND
  ///
  /// In ko, this message translates to:
  /// **'인용문이 원문에 없음'**
  String get qarGuardQuoteNotFound;

  /// 인용 검증 거부 사유 DATA_MISMATCH
  ///
  /// In ko, this message translates to:
  /// **'근거 데이터 값 불일치'**
  String get qarGuardDataMismatch;

  /// 인용 검증 거부 사유 INSUFFICIENT_EVIDENCE
  ///
  /// In ko, this message translates to:
  /// **'수치 지적에 데이터 인용 없음'**
  String get qarGuardInsufficientEvidence;

  /// 인용 검증 거부 사유 INVALID_CATEGORY
  ///
  /// In ko, this message translates to:
  /// **'알 수 없는 분류'**
  String get qarGuardInvalidCategory;

  /// 인용 검증 거부 사유 UNKNOWN_CITATION_KIND
  ///
  /// In ko, this message translates to:
  /// **'알 수 없는 인용 종류'**
  String get qarGuardUnknownCitationKind;

  /// 보고서 인용 — 섹션 이름이 없을 때
  ///
  /// In ko, this message translates to:
  /// **'섹션 미상'**
  String get qarUnknownSection;

  /// 보고서 인용 위치 — 섹션 · 블록 id
  ///
  /// In ko, this message translates to:
  /// **'{section} · 블록 {block}'**
  String qarCiteWhere(String section, String block);

  /// 보고서 인용 머리줄
  ///
  /// In ko, this message translates to:
  /// **'보고서 인용 — {where}'**
  String qarReportCitation(String where);

  /// 보고서 인용 — 일치 위치 없음 안내
  ///
  /// In ko, this message translates to:
  /// **'원문에서 같은 글자를 찾지 못했습니다(공백 · 줄바꿈 차이). 블록 전체를 확인하세요.'**
  String get qarQuoteNotFound;

  /// 데이터 인용 — 근거 데이터 경로
  ///
  /// In ko, this message translates to:
  /// **'근거 데이터 {ref}'**
  String qarEvidenceData(String ref);

  /// 데이터 인용 — AI 주장값 · 실제값
  ///
  /// In ko, this message translates to:
  /// **'AI 인용값 {claimed} · 실제값 {actual}'**
  String qarClaimedActual(String claimed, String actual);

  /// 데이터 인용 배지 — 일치
  ///
  /// In ko, this message translates to:
  /// **'값 일치'**
  String get qarValueMatch;

  /// 데이터 인용 배지 — 다름
  ///
  /// In ko, this message translates to:
  /// **'값 다름'**
  String get qarValueDiffer;

  /// 대화상자 제목 — 지적 수락
  ///
  /// In ko, this message translates to:
  /// **'AI 지적 수락 — QA 코멘트로 만듭니다'**
  String get qarAdoptDialog;

  /// 입력 칸 · 표 칸 — 심각도
  ///
  /// In ko, this message translates to:
  /// **'심각도'**
  String get qarSeverity;

  /// 버튼 · 제출 — 지적 수락
  ///
  /// In ko, this message translates to:
  /// **'수락'**
  String get qarAdopt;

  /// 알림 — 지적 수락(코멘트 id)
  ///
  /// In ko, this message translates to:
  /// **'수락 — 코멘트 {comment} 생성'**
  String qarAdopted(String comment);

  /// 대화상자 제목 — 지적 기각
  ///
  /// In ko, this message translates to:
  /// **'AI 지적 기각'**
  String get qarDismissDialog;

  /// 입력 칸 — 기각 사유
  ///
  /// In ko, this message translates to:
  /// **'기각 사유'**
  String get qarDismissReason;

  /// 버튼 · 제출 — 지적 기각
  ///
  /// In ko, this message translates to:
  /// **'기각'**
  String get qarDismiss;

  /// 알림 — 지적 기각
  ///
  /// In ko, this message translates to:
  /// **'기각했습니다'**
  String get qarDismissedToast;

  /// 대화상자 제목 · 버튼 — 조치 메모
  ///
  /// In ko, this message translates to:
  /// **'조치 메모'**
  String get qarNote;

  /// 입력 칸 — 조치 메모 내용
  ///
  /// In ko, this message translates to:
  /// **'무엇을 고쳤나 · 왜 그대로 두나'**
  String get qarNoteHint;

  /// 알림 — 조치 메모 저장
  ///
  /// In ko, this message translates to:
  /// **'조치 메모를 남겼습니다'**
  String get qarNoteSaved;

  /// 지적 카드 — 기각 사유
  ///
  /// In ko, this message translates to:
  /// **'사유: {reason}'**
  String qarReasonLine(String reason);

  /// 지적 카드 — AI 모델
  ///
  /// In ko, this message translates to:
  /// **'모델 {model}'**
  String qarModel(String model);

  /// 지적 카드 — 조치 메모 수
  ///
  /// In ko, this message translates to:
  /// **'조치 메모 {n}건'**
  String qarNotesCount(String n);

  /// 대화상자 제목 — 다시 검토 요청
  ///
  /// In ko, this message translates to:
  /// **'AI 다시 검토 요청'**
  String get qarRerunDialog;

  /// 입력 칸 — 다시 검토 사유
  ///
  /// In ko, this message translates to:
  /// **'요청 사유(무엇을 고쳤나 · 왜 다시 보나)'**
  String get qarRerunReason;

  /// 대화상자 제출 — 다시 검토 요청
  ///
  /// In ko, this message translates to:
  /// **'요청'**
  String get qarRequest;

  /// 다시 검토 대화상자 안내문
  ///
  /// In ko, this message translates to:
  /// **'같은 라운드에 AI 작업을 하나 더 겁니다. 검토 상태(QA 검토 중)는 바뀌지 않습니다.'**
  String get qarRerunNote;

  /// 알림 — 다시 검토 요청
  ///
  /// In ko, this message translates to:
  /// **'다시 검토 요청 — 작업 {job} 대기'**
  String qarRerunQueued(String job);

  /// 결정 상태 필터 — 전체
  ///
  /// In ko, this message translates to:
  /// **'결정 전체'**
  String get qarAllDecisions;

  /// 안내 띠 — 지적 없음
  ///
  /// In ko, this message translates to:
  /// **'보이는 AI 지적이 없습니다. 인용 검증을 통과한 지적만 보입니다.'**
  String get qarNoFindings;

  /// 안내 띠 — 필터 결과 없음
  ///
  /// In ko, this message translates to:
  /// **'필터에 맞는 지적이 없습니다.'**
  String get qarNoFilterMatch;

  /// AUTO-CHECK 표 칸 — 규칙
  ///
  /// In ko, this message translates to:
  /// **'규칙'**
  String get qarColRule;

  /// AUTO-CHECK 표 칸 — 내용
  ///
  /// In ko, this message translates to:
  /// **'내용'**
  String get qarColMessage;

  /// AUTO-CHECK 표 칸 — 기대값
  ///
  /// In ko, this message translates to:
  /// **'기대값'**
  String get qarColExpected;

  /// AUTO-CHECK 표 칸 — 실제값
  ///
  /// In ko, this message translates to:
  /// **'실제값'**
  String get qarColActual;

  /// AUTO-CHECK 표 칸 — 예외 승인
  ///
  /// In ko, this message translates to:
  /// **'예외 승인'**
  String get qarColWaiver;

  /// 탭 · 절 제목 — AI 작업 이력
  ///
  /// In ko, this message translates to:
  /// **'AI 작업 이력'**
  String get qarJobsTitle;

  /// AI 작업 표 — 빈 표
  ///
  /// In ko, this message translates to:
  /// **'AI 작업이 없습니다'**
  String get qarNoJobs;

  /// AI 작업 표 칸 — 요청 시각
  ///
  /// In ko, this message translates to:
  /// **'요청'**
  String get qarColRequestedAt;

  /// AI 작업 표 칸 — 요청 방식
  ///
  /// In ko, this message translates to:
  /// **'방식'**
  String get qarColMode;

  /// AI 작업 방식 AUTO
  ///
  /// In ko, this message translates to:
  /// **'제출 직후 자동'**
  String get qarModeAuto;

  /// AI 작업 방식 — 수동
  ///
  /// In ko, this message translates to:
  /// **'수동'**
  String get qarModeManual;

  /// AI 작업 표 칸 — 상태
  ///
  /// In ko, this message translates to:
  /// **'상태'**
  String get qarColStatus;

  /// AI 작업 표 칸 — 지적 수
  ///
  /// In ko, this message translates to:
  /// **'지적 수'**
  String get qarColFindingCount;

  /// AI 작업 표 칸 — 다시 검토 사유
  ///
  /// In ko, this message translates to:
  /// **'다시 검토 사유'**
  String get qarColRerunReason;

  /// AI 작업 표 칸 — 끝난 시각
  ///
  /// In ko, this message translates to:
  /// **'끝'**
  String get qarColFinished;

  /// AI 작업 표 칸 — 오류
  ///
  /// In ko, this message translates to:
  /// **'오류'**
  String get qarColError;

  /// /qar/rounds/:id/ai-review 화면 제목
  ///
  /// In ko, this message translates to:
  /// **'AI 검토 결과 — 라운드 {round}'**
  String qarBoardTitle(String round);

  /// 버튼 — 다시 검토 요청
  ///
  /// In ko, this message translates to:
  /// **'다시 검토 요청'**
  String get qarBtnRerun;

  /// 알림 — AI 작업 실행 결과
  ///
  /// In ko, this message translates to:
  /// **'AI 작업 처리 {processed} (skip {skipped})'**
  String qarJobsProcessed(String processed, String skipped);

  /// 버튼 — AI 작업 실행
  ///
  /// In ko, this message translates to:
  /// **'AI 작업 실행'**
  String get qarBtnRunJobs;

  /// 안내 띠 — AI 검토 건너뜀(서버 사유)
  ///
  /// In ko, this message translates to:
  /// **'AI 검토 미수행 — {reason}'**
  String qarAiSkipped(String reason);

  /// 안내 띠 — AI 작업 진행 중
  ///
  /// In ko, this message translates to:
  /// **'AI 작업이 대기 · 실행 중입니다. 끝나면 지적이 더해집니다.'**
  String get qarJobActive;

  /// 안내 띠 — 지난 라운드
  ///
  /// In ko, this message translates to:
  /// **'지난 라운드입니다. 결정 · 다시 검토는 현재 라운드에서만 합니다.'**
  String get qarPastRound;

  /// KPI — 보이는 지적 수
  ///
  /// In ko, this message translates to:
  /// **'보이는 지적'**
  String get qarKpiVisible;

  /// KPI — 수락 수
  ///
  /// In ko, this message translates to:
  /// **'수락'**
  String get qarKpiAdopted;

  /// KPI — 인용 검증에서 거부된 지적 수
  ///
  /// In ko, this message translates to:
  /// **'인용 검증 거부(비노출)'**
  String get qarKpiHidden;

  /// 인용 검증 거부 사유 목록
  ///
  /// In ko, this message translates to:
  /// **'거부 사유: {reasons}'**
  String qarHiddenReasons(String reasons);

  /// 탭 — AI 지적
  ///
  /// In ko, this message translates to:
  /// **'AI 지적'**
  String get qarTabFindings;

  /// 알림 — 배정에서 라운드 찾음
  ///
  /// In ko, this message translates to:
  /// **'라운드를 찾았습니다'**
  String get qarRoundFound;

  /// /qar/ai-review 화면 제목 · 배정 행 버튼
  ///
  /// In ko, this message translates to:
  /// **'AI 검토 결과'**
  String get qarResultsTitle;

  /// 절 제목 — 내 QA 배정
  ///
  /// In ko, this message translates to:
  /// **'내 QA 배정'**
  String get qarMyAssignments;

  /// 배정 표 — 빈 표
  ///
  /// In ko, this message translates to:
  /// **'배정된 검토가 없습니다'**
  String get qarNoAssignments;

  /// 배정 표 칸 — 단계
  ///
  /// In ko, this message translates to:
  /// **'단계'**
  String get qarColStep;

  /// 배정 표 칸 — 보고서 종류
  ///
  /// In ko, this message translates to:
  /// **'보고서 종류'**
  String get qarColReportType;

  /// 배정 표 칸 — 검토 상태
  ///
  /// In ko, this message translates to:
  /// **'검토 상태'**
  String get qarColReviewStatus;

  /// 배정 표 칸 — 라운드
  ///
  /// In ko, this message translates to:
  /// **'라운드'**
  String get qarColRound;

  /// 배정 표 칸 — 배정 시각
  ///
  /// In ko, this message translates to:
  /// **'배정'**
  String get qarColAssigned;

  /// 배정 표 칸 — 기한
  ///
  /// In ko, this message translates to:
  /// **'기한'**
  String get qarColDue;

  /// 보고서 목록 — 새 보고서 입력 대화상자 제목
  ///
  /// In ko, this message translates to:
  /// **'새 보고서 (rpt:report:create)'**
  String get rptNewReportDialog;

  /// 보고서 제목(입력 칸 · 표 칸)
  ///
  /// In ko, this message translates to:
  /// **'제목'**
  String get rptTitle;

  /// 새 보고서 입력 칸 — 보고서 유형
  ///
  /// In ko, this message translates to:
  /// **'보고서 유형'**
  String get rptReportType;

  /// 점검일(입력 칸 · 표 칸 · KPI)
  ///
  /// In ko, this message translates to:
  /// **'점검일'**
  String get rptInspectionDate;

  /// 새 보고서 입력 칸 — 서버 보고서 언어(RPT language)
  ///
  /// In ko, this message translates to:
  /// **'보고서 언어'**
  String get rptReportLanguage;

  /// 새 보고서 대화상자 제출 버튼
  ///
  /// In ko, this message translates to:
  /// **'생성'**
  String get rptCreate;

  /// 알림 — 보고서 생성(현재 리비전 번호)
  ///
  /// In ko, this message translates to:
  /// **'보고서 생성 — Rev.{rev}'**
  String rptCreated(String rev);

  /// /reports 화면 제목
  ///
  /// In ko, this message translates to:
  /// **'보고서 · QAR 검토'**
  String get rptPageTitle;

  /// 보고서 목록 — 새 보고서 버튼
  ///
  /// In ko, this message translates to:
  /// **'새 보고서'**
  String get rptNewReport;

  /// 보고서 목록 절 제목
  ///
  /// In ko, this message translates to:
  /// **'보고서 목록'**
  String get rptListTitle;

  /// 표 칸 · KPI — 보고서 유형
  ///
  /// In ko, this message translates to:
  /// **'유형'**
  String get rptType;

  /// 표 칸 — 상태
  ///
  /// In ko, this message translates to:
  /// **'상태'**
  String get rptStatus;

  /// 표 칸 · 미리보기 — 템플릿
  ///
  /// In ko, this message translates to:
  /// **'템플릿'**
  String get rptTemplate;

  /// 보고서 상세 — 새로 고침 버튼
  ///
  /// In ko, this message translates to:
  /// **'새로 고침'**
  String get rptRefresh;

  /// 보고서 상세 절 제목 · 리비전 상세 화면 제목
  ///
  /// In ko, this message translates to:
  /// **'리비전 Rev.{rev}'**
  String rptRevisionTitle(String rev);

  /// KPI — 산정 등급
  ///
  /// In ko, this message translates to:
  /// **'산정 등급'**
  String get rptComputedGrade;

  /// KPI · 입력 칸 — 최종 등급
  ///
  /// In ko, this message translates to:
  /// **'최종 등급'**
  String get rptFinalGrade;

  /// KPI · 표 칸 — 점수
  ///
  /// In ko, this message translates to:
  /// **'점수'**
  String get rptScore;

  /// KPI · 리비전 정보 — 쪽수
  ///
  /// In ko, this message translates to:
  /// **'쪽수'**
  String get rptPageCount;

  /// 알림 — 스냅샷 동결 결과
  ///
  /// In ko, this message translates to:
  /// **'스냅샷 동결 — 결함 {defects} · BLOCKING {blocking}'**
  String rptFrozen(String defects, String blocking);

  /// 버튼 — 스냅샷 동결
  ///
  /// In ko, this message translates to:
  /// **'① 스냅샷 동결(합성 결함)'**
  String get rptBtnFreeze;

  /// 알림 — compose 결과
  ///
  /// In ko, this message translates to:
  /// **'작성(compose) — 산정 등급 {grade} (점수 {score})'**
  String rptComposed(String grade, String score);

  /// 버튼 — compose · 등급 산정
  ///
  /// In ko, this message translates to:
  /// **'② 작성(compose) · 등급 산정'**
  String get rptBtnCompose;

  /// 대화상자 제목 — 최종 등급 확정
  ///
  /// In ko, this message translates to:
  /// **'최종 등급 확정 (PUT If-Match)'**
  String get rptDecideGradeDialog;

  /// 입력 칸 — 최종 등급 사유
  ///
  /// In ko, this message translates to:
  /// **'사유(산정 등급과 다르면 100자 이상)'**
  String get rptGradeReason;

  /// 최종 등급 대화상자 제출 버튼
  ///
  /// In ko, this message translates to:
  /// **'확정'**
  String get rptConfirm;

  /// 알림 — 최종 등급 확정
  ///
  /// In ko, this message translates to:
  /// **'최종 등급 {grade} 확정'**
  String rptGradeDecided(String grade);

  /// 버튼 — 최종 등급 확정
  ///
  /// In ko, this message translates to:
  /// **'③ 최종 등급 확정'**
  String get rptBtnDecideGrade;

  /// 알림 — 렌더 · 검토 요청
  ///
  /// In ko, this message translates to:
  /// **'렌더({converter}, {pages}쪽) → 검토 요청(IN_REVIEW)'**
  String rptRendered(String converter, String pages);

  /// 버튼 — 렌더 · 검토 요청
  ///
  /// In ko, this message translates to:
  /// **'④ 렌더 · 검토 요청'**
  String get rptBtnRender;

  /// 알림 — 발행 완료
  ///
  /// In ko, this message translates to:
  /// **'발행 완료 — Rev.{rev} PUBLISHED'**
  String rptPublished(String rev);

  /// 버튼 — 발행
  ///
  /// In ko, this message translates to:
  /// **'발행 (publish)'**
  String get rptBtnPublish;

  /// 알림 — 납품 확인
  ///
  /// In ko, this message translates to:
  /// **'납품 확인 기록'**
  String get rptDelivered;

  /// 버튼 — 납품 확인
  ///
  /// In ko, this message translates to:
  /// **'납품 확인'**
  String get rptBtnDeliver;

  /// 링크 버튼 — 리비전 상세
  ///
  /// In ko, this message translates to:
  /// **'리비전 상세 · 파일 →'**
  String get rptRevisionDetailLink;

  /// 안내 띠 — IN_REVIEW 상태
  ///
  /// In ko, this message translates to:
  /// **'발행은 QAR 최종 승인(qar.review.approved) 이후에만 가능합니다.'**
  String get rptPublishNeedsQar;

  /// 절 제목 — 리비전 이력
  ///
  /// In ko, this message translates to:
  /// **'리비전 이력'**
  String get rptRevisionHistory;

  /// 표 칸 · 리비전 정보 — 발행 시각
  ///
  /// In ko, this message translates to:
  /// **'발행'**
  String get rptColPublished;

  /// 표 칸 · 리비전 정보 — 납품 시각
  ///
  /// In ko, this message translates to:
  /// **'납품'**
  String get rptColDelivered;

  /// QAR 절 제목(검토 없음)
  ///
  /// In ko, this message translates to:
  /// **'QAR 검토'**
  String get rptQarTitle;

  /// QAR 절 — 검토 없음(뒤에 버튼이 이어짐, 끝 공백 유지)
  ///
  /// In ko, this message translates to:
  /// **'아직 검토가 없습니다. '**
  String get rptQarNone;

  /// 알림 — QAR 검토 생성
  ///
  /// In ko, this message translates to:
  /// **'QAR 검토 생성 — 자체검토(SELF_CHECK)'**
  String get rptQarCreated;

  /// 버튼 — QAR 검토 시작
  ///
  /// In ko, this message translates to:
  /// **'QAR 검토 시작'**
  String get rptQarStart;

  /// QAR 절 제목(라운드 번호)
  ///
  /// In ko, this message translates to:
  /// **'QAR 검토 — 라운드 {round}'**
  String rptQarRoundTitle(String round);

  /// QAR 정보 — QA 담당자
  ///
  /// In ko, this message translates to:
  /// **'QA 담당'**
  String get rptQaAssignee;

  /// QAR 정보 · 입력 칸 — 반려 요약
  ///
  /// In ko, this message translates to:
  /// **'반려 요약'**
  String get rptRejectSummary;

  /// 알림 — 자체검토 체크리스트 PASS 수
  ///
  /// In ko, this message translates to:
  /// **'자체검토 체크리스트 {n}개 PASS'**
  String rptSelfChecklistPassed(String n);

  /// 버튼 — 자체검토 체크리스트 PASS
  ///
  /// In ko, this message translates to:
  /// **'자체검토 체크리스트 PASS'**
  String get rptBtnSelfChecklist;

  /// 알림 — 제출 뒤 상태
  ///
  /// In ko, this message translates to:
  /// **'제출 → {status}'**
  String rptSubmitted(String status);

  /// 버튼 — 제출
  ///
  /// In ko, this message translates to:
  /// **'제출'**
  String get rptBtnSubmit;

  /// 알림 — AI 작업 실행 결과
  ///
  /// In ko, this message translates to:
  /// **'AI 작업 처리 {processed} (skip {skipped}, timeout {timedOut})'**
  String rptAiJobsDone(String processed, String skipped, String timedOut);

  /// 버튼 — AI 작업 실행
  ///
  /// In ko, this message translates to:
  /// **'AI 작업 실행 (ai-jobs:run)'**
  String get rptBtnRunAiJobs;

  /// 알림 — QA 체크리스트 PASS 수
  ///
  /// In ko, this message translates to:
  /// **'QA 체크리스트 {n}개 PASS'**
  String rptQaChecklistPassed(String n);

  /// 버튼 — QA 체크리스트 PASS
  ///
  /// In ko, this message translates to:
  /// **'QA 체크리스트 PASS'**
  String get rptBtnQaChecklist;

  /// 알림 — QA 통과 뒤 상태
  ///
  /// In ko, this message translates to:
  /// **'QA 통과 → {status}'**
  String rptQaPassed(String status);

  /// 버튼 — QA 통과
  ///
  /// In ko, this message translates to:
  /// **'QA 통과'**
  String get rptBtnQaPass;

  /// 반려 대화상자 제목 · 제출 · 버튼
  ///
  /// In ko, this message translates to:
  /// **'반려'**
  String get rptReject;

  /// 알림 — 반려 뒤 상태
  ///
  /// In ko, this message translates to:
  /// **'반려 → {status}'**
  String rptRejected(String status);

  /// 알림 — 최종 승인
  ///
  /// In ko, this message translates to:
  /// **'최종 승인 → {status} (qar.review.approved → RPT)'**
  String rptApproved(String status);

  /// 버튼 — 최종 승인
  ///
  /// In ko, this message translates to:
  /// **'최종 승인'**
  String get rptBtnApprove;

  /// 체크리스트 펼침 제목(미답 수)
  ///
  /// In ko, this message translates to:
  /// **'체크리스트 {template} — 자체 미답 {self} · QA 미답 {qa}'**
  String rptChecklistTitle(String template, String self, String qa);

  /// 체크리스트 표 칸 — 분류
  ///
  /// In ko, this message translates to:
  /// **'분류'**
  String get rptColCategory;

  /// 체크리스트 표 칸 — 질문
  ///
  /// In ko, this message translates to:
  /// **'질문'**
  String get rptColQuestion;

  /// 체크리스트 표 칸 — 중요도
  ///
  /// In ko, this message translates to:
  /// **'중요도'**
  String get rptColCriticality;

  /// 체크리스트 표 칸 — 자체검토 답
  ///
  /// In ko, this message translates to:
  /// **'자체'**
  String get rptColSelf;

  /// 리비전 상세 — 보고서로 돌아가기
  ///
  /// In ko, this message translates to:
  /// **'← 보고서'**
  String get rptBackToReport;

  /// 절 제목 — 리비전 정보
  ///
  /// In ko, this message translates to:
  /// **'리비전 정보'**
  String get rptRevInfo;

  /// 리비전 정보 — 내용 해시
  ///
  /// In ko, this message translates to:
  /// **'내용 해시'**
  String get rptContentHash;

  /// 리비전 정보 — 대체한 리비전
  ///
  /// In ko, this message translates to:
  /// **'대체'**
  String get rptSupersededBy;

  /// 리비전 정보 — 변경 메모
  ///
  /// In ko, this message translates to:
  /// **'변경 메모'**
  String get rptChangeNote;

  /// 절 제목 — 파일 다운로드
  ///
  /// In ko, this message translates to:
  /// **'파일 다운로드'**
  String get rptFileDownload;

  /// 버튼 — HWPX 내려받기
  ///
  /// In ko, this message translates to:
  /// **'HWPX 보고서'**
  String get rptHwpxReport;

  /// 버튼 — 층별 DXF 망도 내려받기
  ///
  /// In ko, this message translates to:
  /// **'DXF 망도 {building} {floor}'**
  String rptDxfFloor(String building, String floor);

  /// 절 제목 — 등급 트리
  ///
  /// In ko, this message translates to:
  /// **'등급 트리 (동 → 층 → 부재 · 근거) — 산정 {computed} · 최종 {finalGrade}'**
  String rptGradeTreeTitle(String computed, String finalGrade);

  /// 등급 트리 표 칸 — 동
  ///
  /// In ko, this message translates to:
  /// **'동'**
  String get rptColBuilding;

  /// 등급 트리 표 칸 — 층
  ///
  /// In ko, this message translates to:
  /// **'층'**
  String get rptColFloor;

  /// 등급 트리 표 칸 — 부재
  ///
  /// In ko, this message translates to:
  /// **'부재'**
  String get rptColMember;

  /// 등급 트리 표 칸 — 개수
  ///
  /// In ko, this message translates to:
  /// **'개수'**
  String get rptColCount;

  /// 등급 트리 표 칸 — 등급
  ///
  /// In ko, this message translates to:
  /// **'등급'**
  String get rptColGrade;

  /// 등급 트리 표 칸 — 가중치
  ///
  /// In ko, this message translates to:
  /// **'가중치'**
  String get rptColWeight;

  /// 등급 트리 표 칸 — 근거
  ///
  /// In ko, this message translates to:
  /// **'근거'**
  String get rptColEvidence;

  /// 절 제목 — 본문
  ///
  /// In ko, this message translates to:
  /// **'본문 (블록 읽기 보기)'**
  String get rptBodyTitle;

  /// 본문 블록 — 표(행 수)
  ///
  /// In ko, this message translates to:
  /// **'표 {n}행'**
  String rptTableRows(String n);

  /// 본문 블록 — 글자가 없는 데이터 블록
  ///
  /// In ko, this message translates to:
  /// **'(데이터)'**
  String get rptData;

  /// 본문 블록 — 잠긴 블록 표시
  ///
  /// In ko, this message translates to:
  /// **'(잠김)'**
  String get rptLocked;

  /// 보고서 언어 이름 — ko
  ///
  /// In ko, this message translates to:
  /// **'한국어'**
  String get rptLangKo;

  /// 보고서 언어 이름 — ru(용어집 틀만)
  ///
  /// In ko, this message translates to:
  /// **'Русский (틀만)'**
  String get rptLangRu;

  /// 용어집 검수 상태 SOURCE
  ///
  /// In ko, this message translates to:
  /// **'기준 언어'**
  String get rptGlsSource;

  /// 용어집 검수 상태 REVIEWED
  ///
  /// In ko, this message translates to:
  /// **'검수 완료'**
  String get rptGlsReviewed;

  /// 용어집 검수 상태 NEEDS_REVIEW
  ///
  /// In ko, this message translates to:
  /// **'검수 필요'**
  String get rptGlsNeedsReview;

  /// 용어집 검수 상태 SKELETON
  ///
  /// In ko, this message translates to:
  /// **'틀만(영어로 대체)'**
  String get rptGlsSkeleton;

  /// 리비전 화면 절 제목 — 보고서 언어
  ///
  /// In ko, this message translates to:
  /// **'보고서 언어 · 미리보기'**
  String get rptLangPanelTitle;

  /// 배지 — 리비전의 현재 보고서 언어
  ///
  /// In ko, this message translates to:
  /// **'현재 {lang}'**
  String rptLangCurrent(String lang);

  /// 배지 — 고른 언어 용어집 판 · 검수 상태
  ///
  /// In ko, this message translates to:
  /// **'용어집 {version} · {status}'**
  String rptGlossaryBadge(String version, String status);

  /// 보고서 언어 선택 칸 · 미리보기 · 용어집 표 칸
  ///
  /// In ko, this message translates to:
  /// **'언어'**
  String get rptLanguage;

  /// 언어 선택 항목 — 언어 · 이름 · 빈 키
  ///
  /// In ko, this message translates to:
  /// **'{lang} · {name} (빈 키 {missing})'**
  String rptGlossaryOption(String lang, String name, String missing);

  /// 버튼 — 미리보기
  ///
  /// In ko, this message translates to:
  /// **'미리보기'**
  String get rptPreview;

  /// 언어 지정 버튼 도움말(권한 없을 때)
  ///
  /// In ko, this message translates to:
  /// **'초안 · 동결 · 작성 중(COMPOSING) 상태에서 PM · ENG · ADMIN 만'**
  String get rptLangEditTip;

  /// 알림 — 보고서 언어 지정
  ///
  /// In ko, this message translates to:
  /// **'언어 {lang} 지정 — 다시 렌더하세요'**
  String rptLangSet(String lang);

  /// 알림 — 보고서 언어 지정(다시 compose 됨)
  ///
  /// In ko, this message translates to:
  /// **'언어 {lang} 지정 · 다시 compose — 다시 렌더하세요'**
  String rptLangSetRecomposed(String lang);

  /// 버튼 — 보고서 언어 지정
  ///
  /// In ko, this message translates to:
  /// **'이 언어로 지정'**
  String get rptSetLanguage;

  /// 안내 띠 — 스냅샷 없음
  ///
  /// In ko, this message translates to:
  /// **'스냅샷을 동결한 뒤에 미리보기를 볼 수 있습니다.'**
  String get rptPreviewNeedsSnapshot;

  /// 안내 띠 — 미리보기 오류
  ///
  /// In ko, this message translates to:
  /// **'미리보기 실패: {error}'**
  String rptPreviewFailed(String error);

  /// 미리보기 — 언어 값(리비전 언어)
  ///
  /// In ko, this message translates to:
  /// **'{lang} (리비전 {revLang})'**
  String rptPreviewLang(String lang, String revLang);

  /// 미리보기 — 출처
  ///
  /// In ko, this message translates to:
  /// **'출처'**
  String get rptSource;

  /// 미리보기 출처 STORED
  ///
  /// In ko, this message translates to:
  /// **'저장된 본문'**
  String get rptSourceStored;

  /// 미리보기 출처 — 그 언어로 compose
  ///
  /// In ko, this message translates to:
  /// **'그 언어로 compose 한 미리보기(저장 안 함)'**
  String get rptSourceComposed;

  /// 미리보기 — 용어집
  ///
  /// In ko, this message translates to:
  /// **'용어집'**
  String get rptGlossary;

  /// 미리보기 용어집 — 대체 언어
  ///
  /// In ko, this message translates to:
  /// **'대체 {fallback}'**
  String rptGlossaryFallback(String fallback);

  /// 미리보기 — HWPX 검증
  ///
  /// In ko, this message translates to:
  /// **'HWPX 검증'**
  String get rptHwpxCheck;

  /// 미리보기 HWPX 검증 — 통과
  ///
  /// In ko, this message translates to:
  /// **'통과 (문단 {paragraphs} · 표 {tables})'**
  String rptHwpxPass(String paragraphs, String tables);

  /// 미리보기 HWPX 검증 — 실패
  ///
  /// In ko, this message translates to:
  /// **'실패 {errors}'**
  String rptHwpxFail(String errors);

  /// /rpt/glossary 화면 제목
  ///
  /// In ko, this message translates to:
  /// **'보고서 용어집 (다국어)'**
  String get rptGlossaryPageTitle;

  /// 용어집 화면 안내 띠
  ///
  /// In ko, this message translates to:
  /// **'기술 용어 번역은 이 용어집 파일로만 바꾼다(기계 번역 API 없음). 검수 필요 언어는 책임기술자 확인 뒤 REVIEWED 로 올린다.'**
  String get rptGlossaryBanner;

  /// 용어집 표 칸 — 이름
  ///
  /// In ko, this message translates to:
  /// **'이름'**
  String get rptColName;

  /// 용어집 표 칸 — 용어집 판
  ///
  /// In ko, this message translates to:
  /// **'판'**
  String get rptColVersion;

  /// 용어집 표 칸 — 검수 상태
  ///
  /// In ko, this message translates to:
  /// **'검수'**
  String get rptColReview;

  /// 용어집 표 칸 — 대체 언어
  ///
  /// In ko, this message translates to:
  /// **'대체 언어'**
  String get rptColFallback;

  /// 용어집 표 칸 — 빈 키 수
  ///
  /// In ko, this message translates to:
  /// **'빈 키'**
  String get rptColMissingKeys;

  /// 절 제목 — 용어 비교 표
  ///
  /// In ko, this message translates to:
  /// **'용어 비교 (섹션 · 보고서 유형 · 결함 · 부재 · 등급)'**
  String get rptGlossaryCompare;

  /// 용어 비교 표 — ko 용어집 없음
  ///
  /// In ko, this message translates to:
  /// **'용어집 없음'**
  String get rptNoGlossary;

  /// 용어 비교 표 칸 — 키
  ///
  /// In ko, this message translates to:
  /// **'키'**
  String get rptColKey;

  /// 이어 올리기(tus) HEAD 응답에 Upload-Offset 머리가 없음 — 앱이 만든 오류 문구
  ///
  /// In ko, this message translates to:
  /// **'Upload-Offset 머리가 없습니다'**
  String get errTusNoOffset;

  /// /cst/fx-account-mappings
  ///
  /// In ko, this message translates to:
  /// **'환산손익 계정 매핑 (더존)'**
  String get navCstFxAccountMappings;

  /// /cst/fx-account-mappings 화면 제목
  ///
  /// In ko, this message translates to:
  /// **'환산손익 계정 매핑 (더존)'**
  String get cstFxaTitle;

  /// 환산손익 계정 매핑 — 등록 버튼(FIN · ADMIN)
  ///
  /// In ko, this message translates to:
  /// **'매핑 등록'**
  String get cstFxaRegisterBtn;

  /// 환산손익 계정 매핑 — 안내 띠
  ///
  /// In ko, this message translates to:
  /// **'외화환산이익 · 외화환산손실(미실현)을 더존 계정과목 코드에 연결합니다. 값은 회계 담당이 넣고 EXEC 가 승인합니다. 승인 전 행과 반려한 행은 전표에 쓰지 않습니다. 상대 계정(외화 계약자산 · 채권)도 같은 방법으로 넣습니다 — 세 칸 중 하나라도 없으면 전표는 FAILED 기록만 남습니다(평가 · 마감은 그대로).'**
  String get cstFxaBanner;

  /// 등록 대화상자 제목
  ///
  /// In ko, this message translates to:
  /// **'환산손익 계정 매핑 등록 (재무/경영지원)'**
  String get cstFxaRegisterDialog;

  /// 입력 칸 · 표 칸 — 계정 역할(이익 · 손실 · 상대 계정)
  ///
  /// In ko, this message translates to:
  /// **'계정 역할'**
  String get cstFxaAccountRole;

  /// 입력 칸 · 표 칸 — 시행일
  ///
  /// In ko, this message translates to:
  /// **'시행일'**
  String get cstFxaEffectiveFrom;

  /// 입력 칸 — 더존 계정과목 코드
  ///
  /// In ko, this message translates to:
  /// **'더존 계정과목 코드'**
  String get cstFxaAccountCode;

  /// 입력 칸 도움말 — 계정 코드 형식
  ///
  /// In ko, this message translates to:
  /// **'영문 · 숫자 · - 20자 이내'**
  String get cstFxaAccountCodeHint;

  /// 입력 칸 · 표 칸 — 계정명
  ///
  /// In ko, this message translates to:
  /// **'계정명'**
  String get cstFxaAccountName;

  /// 입력 칸 — 회사 코드
  ///
  /// In ko, this message translates to:
  /// **'회사 코드(비우면 기본)'**
  String get cstFxaCompanyCode;

  /// 입력 칸 도움말 — 회사 코드
  ///
  /// In ko, this message translates to:
  /// **'더존 회사 코드'**
  String get cstFxaCompanyCodeHint;

  /// 입력 칸 · 표 칸 — 근거
  ///
  /// In ko, this message translates to:
  /// **'근거'**
  String get cstFxaSource;

  /// 입력 칸 도움말 — 근거
  ///
  /// In ko, this message translates to:
  /// **'예: 더존 계정과목표 출력일 · 확인한 사람'**
  String get cstFxaSourceHint;

  /// 입력 칸 — 메모
  ///
  /// In ko, this message translates to:
  /// **'메모'**
  String get cstFxaNote;

  /// 등록 대화상자 — 보내기 버튼
  ///
  /// In ko, this message translates to:
  /// **'등록'**
  String get cstFxaRegisterSubmit;

  /// 등록 대화상자 — 안내
  ///
  /// In ko, this message translates to:
  /// **'등록한 행은 승인 대기입니다. EXEC 가 승인해야 전표에 쓰입니다. 등록한 사람은 승인할 수 없습니다(4-eyes).'**
  String get cstFxaRegisterNote;

  /// 알림 — 등록 끝
  ///
  /// In ko, this message translates to:
  /// **'{role} {code} 등록 — 승인 대기'**
  String cstFxaRegistered(String role, String code);

  /// 승인 확인 문구
  ///
  /// In ko, this message translates to:
  /// **'{role} → {code} {name} (시행 {from}) 를 승인합니다.'**
  String cstFxaApproveConfirm(
    String role,
    String code,
    String name,
    String from,
  );

  /// 버튼 — 승인(EXEC)
  ///
  /// In ko, this message translates to:
  /// **'승인'**
  String get cstFxaApproveBtn;

  /// 알림 — 승인 끝
  ///
  /// In ko, this message translates to:
  /// **'승인 — verified'**
  String get cstFxaApproved;

  /// 반려 대화상자 제목
  ///
  /// In ko, this message translates to:
  /// **'반려 — {code} {name}'**
  String cstFxaRejectDialog(String code, String name);

  /// 반려 대화상자 — 사유 칸
  ///
  /// In ko, this message translates to:
  /// **'사유'**
  String get cstFxaReason;

  /// 버튼 — 반려(EXEC)
  ///
  /// In ko, this message translates to:
  /// **'반려'**
  String get cstFxaRejectBtn;

  /// 알림 — 반려 끝
  ///
  /// In ko, this message translates to:
  /// **'반려'**
  String get cstFxaRejected;

  /// 절 제목 — 오늘 유효한 매핑
  ///
  /// In ko, this message translates to:
  /// **'오늘 적용 매핑 (회사 {company})'**
  String cstFxaEffectiveTitle(String company);

  /// 오늘 적용 매핑 — 값
  ///
  /// In ko, this message translates to:
  /// **'{code} {name} (시행 {from})'**
  String cstFxaEffectiveValue(String code, String name, String from);

  /// 오늘 적용 매핑 — 값 없음
  ///
  /// In ko, this message translates to:
  /// **'없음 — 전표를 만들 수 없습니다'**
  String get cstFxaEffectiveNone;

  /// 절 제목 — 매핑 기록 표
  ///
  /// In ko, this message translates to:
  /// **'매핑 기록'**
  String get cstFxaHistory;

  /// 상태 거르기 · 표 칸
  ///
  /// In ko, this message translates to:
  /// **'상태'**
  String get cstFxaStatus;

  /// 상태 거르기 — 전체
  ///
  /// In ko, this message translates to:
  /// **'전체'**
  String get cstFxaAll;

  /// 표 — 빈 목록
  ///
  /// In ko, this message translates to:
  /// **'등록한 매핑이 없습니다 — 회계 담당이 넣어야 환산손익 전표를 만들 수 있습니다'**
  String get cstFxaEmpty;

  /// 표 칸 — 회사
  ///
  /// In ko, this message translates to:
  /// **'회사'**
  String get cstFxaColCompany;

  /// 표 칸 — 계정 코드
  ///
  /// In ko, this message translates to:
  /// **'계정 코드'**
  String get cstFxaColAccountCode;

  /// 표 칸 — 결정 시각 · 반려 사유
  ///
  /// In ko, this message translates to:
  /// **'결정'**
  String get cstFxaColDecided;

  /// verified 칸 — 예
  ///
  /// In ko, this message translates to:
  /// **'예'**
  String get cstFxaYes;

  /// verified 칸 — 아니오(확인 필요)
  ///
  /// In ko, this message translates to:
  /// **'아니오 ⚠️'**
  String get cstFxaNoWarn;

  /// 계정 역할 GAIN
  ///
  /// In ko, this message translates to:
  /// **'외화환산이익'**
  String get cstFxaRoleGain;

  /// 계정 역할 LOSS
  ///
  /// In ko, this message translates to:
  /// **'외화환산손실'**
  String get cstFxaRoleLoss;

  /// 계정 역할 COUNTER_ASSET
  ///
  /// In ko, this message translates to:
  /// **'상대 계정(외화 계약자산 · 채권)'**
  String get cstFxaRoleCounterAsset;

  /// 매핑 상태 PENDING
  ///
  /// In ko, this message translates to:
  /// **'승인 대기'**
  String get cstFxaStPending;

  /// 매핑 상태 APPROVED
  ///
  /// In ko, this message translates to:
  /// **'승인'**
  String get cstFxaStApproved;

  /// 매핑 상태 REJECTED
  ///
  /// In ko, this message translates to:
  /// **'반려'**
  String get cstFxaStRejected;

  /// 월 마감 409(CST-409-041) 대화상자 제목
  ///
  /// In ko, this message translates to:
  /// **'마감 불가 — 말일 환율 없음'**
  String get cstFxaGateTitle;

  /// 월 마감 409 대화상자 — 안내
  ///
  /// In ko, this message translates to:
  /// **'{date} 기준 {days}일 안의 환율이 없는 외화 통화입니다. 환율을 넣은 뒤 다시 마감하세요.'**
  String cstFxaGateBody(String date, String days);

  /// 월 마감 409 대화상자 — 환율 입력 화면으로
  ///
  /// In ko, this message translates to:
  /// **'환율 입력'**
  String get cstFxaGateGo;

  /// 빠진 환율 줄 — 환율이 하나도 없음
  ///
  /// In ko, this message translates to:
  /// **'입력한 환율 없음'**
  String get cstFxaNoRateEntered;

  /// 빠진 환율 줄 — 마지막 환율 날짜
  ///
  /// In ko, this message translates to:
  /// **'마지막 환율 {date}({days}일 전)'**
  String cstFxaLastRate(String date, String days);

  /// 빠진 환율 줄(통화 · 마지막 환율 · 프로젝트 목록)
  ///
  /// In ko, this message translates to:
  /// **'{currency} — {last} · 프로젝트 {projects}'**
  String cstFxaMissingRateLine(String currency, String last, String projects);

  /// Android 파일 저장 성공(저장 경로)
  ///
  /// In ko, this message translates to:
  /// **'{name} {bytes} bytes 저장 — {path}'**
  String downloadSavedAt(String name, String bytes, String path);

  /// Android CSV 저장 성공(저장 경로)
  ///
  /// In ko, this message translates to:
  /// **'{filename} {rows}행 저장 — {path}'**
  String csvSavedAt(String filename, String rows, String path);

  /// 등록 409 중복 후보 대화상자 제목
  ///
  /// In ko, this message translates to:
  /// **'중복 시설물 후보 {count}건 (FAC-409-001)'**
  String aiFacDupTitle(String count);

  /// 중복 후보 한 줄(일치 근거 코드)
  ///
  /// In ko, this message translates to:
  /// **'{name} — 일치 근거 {matchedBy}'**
  String aiFacDupCandidate(String name, String matchedBy);

  /// 중복 후보 이름 유사도 덧붙임(앞에 공백)
  ///
  /// In ko, this message translates to:
  /// **' · 이름 유사도 {pct}%'**
  String aiFacDupSimilarity(String pct);

  /// PNU_DONG 후보 한 줄
  ///
  /// In ko, this message translates to:
  /// **'{name} — PNU · 동 완전 일치(강제 등록 불가)'**
  String aiFacDupPnuDong(String name);

  /// PNU_DONG 후보가 있어 강제 등록 불가 안내
  ///
  /// In ko, this message translates to:
  /// **'PNU · 동이 완전히 같은 시설물이 있어 등록할 수 없습니다. 기존 시설물을 쓰세요.'**
  String get aiFacDupBlocked;

  /// 강제 등록 사유 입력 칸
  ///
  /// In ko, this message translates to:
  /// **'강제 등록 사유(5자 이상)'**
  String get aiFacForceReason;

  /// 강제 등록 버튼
  ///
  /// In ko, this message translates to:
  /// **'사유 남기고 등록'**
  String get aiFacForceSubmit;

  /// 시설물 상세 사용 제한 배너
  ///
  /// In ko, this message translates to:
  /// **'안전등급 D 이하 — 사용 제한 권고 대상'**
  String get aiFacUseRestrictionBanner;

  /// 병합된 시설물 배너
  ///
  /// In ko, this message translates to:
  /// **'다른 시설물로 병합된 기록입니다(읽기 전용).'**
  String get aiFacMergedBanner;

  /// 감리일지 정정 결정 메모 칸
  ///
  /// In ko, this message translates to:
  /// **'결정 메모(반려 시 필수)'**
  String get aiDemDecisionNote;

  /// 정정 반려 버튼 안내 — 메모가 비었을 때
  ///
  /// In ko, this message translates to:
  /// **'반려 사유(결정 메모)를 먼저 적으세요'**
  String get aiDemRejectNeedsNote;

  /// 정정 요청자 본인에게 보이는 안내(4-eyes)
  ///
  /// In ko, this message translates to:
  /// **'본인 요청 — 다른 사람이 승인'**
  String get aiDemOwnRequest;

  /// 일지 작성자 본인에게 보이는 안내(4-eyes)
  ///
  /// In ko, this message translates to:
  /// **'본인이 쓴 일지 — 다른 사람이 결정'**
  String get aiDemOwnLog;

  /// 앱이 다시 연결 · 재개될 때 자동 재전송 결과
  ///
  /// In ko, this message translates to:
  /// **'연결됨 — 전송 대기 감리일지 {count}건을 같은 작업 ID(clientOpId)로 다시 보냈습니다'**
  String aiDemAutoResent(String count);

  /// 작업 패키지 감리자 공백 배너
  ///
  /// In ko, this message translates to:
  /// **'감리자 공백 — 책임 감리원 자격이 끊겼습니다. 새 책임 감리원을 지정할 때까지 감리일지 작성이 막힙니다(DEM-409-006).'**
  String get aiDemGapBanner;

  /// 활동 감리원 자격 경고 배너
  ///
  /// In ko, this message translates to:
  /// **'자격 만료 · 만료 임박 감리원 {count}명 — 만료되면 이 패키지는 감리자 공백이 됩니다.'**
  String aiDemCredWarnBanner(String count);

  /// 자격 경고 칩 — 만료
  ///
  /// In ko, this message translates to:
  /// **'자격 만료'**
  String get aiDemCredExpired;

  /// 자격 경고 칩 — 30일 이내 만료
  ///
  /// In ko, this message translates to:
  /// **'자격 만료 임박(D-{days})'**
  String aiDemCredExpiring(String days);

  /// 자격 칩 — 유효
  ///
  /// In ko, this message translates to:
  /// **'유효'**
  String get aiDemCredValid;

  /// 감리원 지정 전 자격 미리 보기 대화상자 제목
  ///
  /// In ko, this message translates to:
  /// **'배정 전 HRQ 자격 확인'**
  String get aiDemCandidateTitle;

  /// 지정 후보에게 HRQ 자격이 없음
  ///
  /// In ko, this message translates to:
  /// **'등록된 자격 없음'**
  String get aiDemCandidateNone;

  /// 자격 경고가 있어도 지정(서버가 최종 판정)
  ///
  /// In ko, this message translates to:
  /// **'그래도 지정'**
  String get aiDemCandidateContinue;

  /// 지정 거절 대화상자 제목
  ///
  /// In ko, this message translates to:
  /// **'감리원 지정 거절'**
  String get aiDemAssignRefused;

  /// 지정 거절 사유 목록
  ///
  /// In ko, this message translates to:
  /// **'사유: {reasons}'**
  String aiDemRefusedReasons(String reasons);

  /// 지정 거절 사유 NO_VALID_QUALIFICATION
  ///
  /// In ko, this message translates to:
  /// **'유효한 감리 자격 없음'**
  String get aiDemReasonNoQual;

  /// 지정 거절 사유 EMPLOYEE_TERMINATED
  ///
  /// In ko, this message translates to:
  /// **'퇴사자'**
  String get aiDemReasonTerminated;

  /// 시공용 발행 전 화면 검사(BR-DEM-009)
  ///
  /// In ko, this message translates to:
  /// **'시공용(FOR_CONSTRUCTION) 발행 불가 — 미결 검토의견: {docs}. 의견을 종결한 뒤 발행하세요.'**
  String aiDemFcBlocked(String docs);

  /// 미결 의견이 있는 도서 1개
  ///
  /// In ko, this message translates to:
  /// **'{docNo} {count}건'**
  String aiDemFcDocItem(String docNo, String count);

  /// 서버 409 DEM-409-002 안내
  ///
  /// In ko, this message translates to:
  /// **'[DEM-409-002] 미결 검토의견 {count}건 — 시공용 발행 불가'**
  String aiDemOpenCommentsRefused(String count);

  /// 검토의견 대화상자 안내
  ///
  /// In ko, this message translates to:
  /// **'대체된(SUPERSEDED) 리비전에는 새 검토의견을 달 수 없습니다'**
  String get aiDemSupersededNoComment;

  /// Job 목록 자동 새로고침 안내
  ///
  /// In ko, this message translates to:
  /// **'5초마다 자동 새로고침'**
  String get aiAipAutoRefresh;

  /// 역할별 탭이 하나도 없을 때
  ///
  /// In ko, this message translates to:
  /// **'AIP 화면을 볼 수 있는 역할이 없습니다(EXEC · PM · ENG · QA · SYSADMIN · AUDITOR).'**
  String get aiAipNoTabs;

  /// QA · EXEC 승인을 한 사람이 둘 다 할 수 없음(AIP-01b)
  ///
  /// In ko, this message translates to:
  /// **'다른 단계를 본인이 승인함 — 4-eyes'**
  String get aiAipOtherStepSelf;

  /// 구역 표 — 잠금 미리 검사 칸
  ///
  /// In ko, this message translates to:
  /// **'잠금 검사'**
  String get aiFldColLockCheck;

  /// 잠긴 구역 안내
  ///
  /// In ko, this message translates to:
  /// **'잠김 — 수정은 PM 사유 필요'**
  String get aiFldLockedNote;

  /// 잠금 미리 검사 실패(권한 · 오류)
  ///
  /// In ko, this message translates to:
  /// **'확인 권한 없음'**
  String get aiFldNoPermission;

  /// 현장 설정 화면 역할 경고
  ///
  /// In ko, this message translates to:
  /// **'회차 · 구역 설정은 PM(투입 프로젝트) · ADMIN 만 할 수 있습니다 — 서버가 거부합니다.'**
  String get aiFldSetupRoleWarn;

  /// 카드 명세서 업로드 뒤 바로 확정하는 버튼(검토 큐 화면)
  ///
  /// In ko, this message translates to:
  /// **'업로드 · 확정'**
  String get fcdAiUploadCommit;

  /// 명세서 업로드 · 확정 성공 알림
  ///
  /// In ko, this message translates to:
  /// **'명세서 확정 — {profile} · {rows}행 (확정 시 자동 점수)'**
  String fcdAiUploadCommitted(String profile, String rows);

  /// 업로드한 명세서가 VALIDATED 가 아니라 확정하지 않음
  ///
  /// In ko, this message translates to:
  /// **'명세서 상태 {status}: {warnings}'**
  String fcdAiUploadNotValidated(String status, String warnings);

  /// 검토 큐 기본값 재정의 때 사유 필수
  ///
  /// In ko, this message translates to:
  /// **'재정의 사유를 적어 주세요(FCD-13).'**
  String get fcdAiOverrideReasonRequired;

  /// 검토 큐 재정의 값 범위 안내 · 범위 밖 거절
  ///
  /// In ko, this message translates to:
  /// **'재정의 범위: 1,000건당 k 5~100 · 최소 점수 20~60'**
  String get fcdAiOverrideRange;

  /// 검토 큐 대화상자 안내(감사가 아닐 때)
  ///
  /// In ko, this message translates to:
  /// **'기본값(1,000건당 20건 · 최소 점수) 재정의는 감사(AUDITOR)만 합니다.'**
  String get fcdAiOverrideAuditorOnly;

  /// 중복 확인 탭 — FIN 이 아닐 때
  ///
  /// In ko, this message translates to:
  /// **'중복 확인 큐는 재무(FIN)만 결정합니다(fcd:dedup:decide).'**
  String get fcdAiDedupFinOnly;

  /// 중복 후보가 본인 카드 거래일 때(FCD-403-004)
  ///
  /// In ko, this message translates to:
  /// **'본인 카드 거래 — 다른 담당자가 결정(직무 분리)'**
  String get fcdAiDedupOwn;

  /// 중복 확인 대기 건수
  ///
  /// In ko, this message translates to:
  /// **'중복 확인 대기 {count}건'**
  String fcdAiDedupPending(String count);

  /// 케이스 판정 — 대상자 본인
  ///
  /// In ko, this message translates to:
  /// **'본인 케이스는 판정할 수 없습니다(서버도 403 FCD-403-001).'**
  String get fcdAiSelfCase;

  /// 룰셋 YAML 파일 고르기 버튼
  ///
  /// In ko, this message translates to:
  /// **'YAML 파일 열기'**
  String get fcdAiYamlOpen;

  /// 룰셋 초안 대화상자 안내
  ///
  /// In ko, this message translates to:
  /// **'서버가 YAML 을 검증합니다(근거 법령 · 가중치 · 표현식 화이트리스트, 실패 시 FCD-422-004).'**
  String get fcdAiYamlHint;

  /// 고객 포털 — 고객사 번호가 없는 세션
  ///
  /// In ko, this message translates to:
  /// **'고객사 정보(cid)가 없는 계정입니다. 사용자 선택을 다시 해 주세요.'**
  String get portalAiNoClientOrg;

  /// 고객 포털 보고서 내려받기 409
  ///
  /// In ko, this message translates to:
  /// **'정정본으로 대체된 보고서는 내려받을 수 없습니다(PTL-409-001).'**
  String get portalAiSuperseded;

  /// 내려받을 수 없는 보고서 행의 비활성 버튼
  ///
  /// In ko, this message translates to:
  /// **'열람만 가능'**
  String get portalAiViewOnly;

  /// 파이프라인 보드 KPI — 진행 중 기회 수
  ///
  /// In ko, this message translates to:
  /// **'진행 중 기회'**
  String get salesAiKpiOpen;

  /// 보드 KPI — 예상 금액 × 확률 합
  ///
  /// In ko, this message translates to:
  /// **'예상 금액(가중)'**
  String get salesAiKpiWeighted;

  /// 보드 KPI — WON + CONTRACTED 수
  ///
  /// In ko, this message translates to:
  /// **'수주 · 계약'**
  String get salesAiKpiWon;

  /// 건수 값
  ///
  /// In ko, this message translates to:
  /// **'{count}건'**
  String salesAiCount(String count);

  /// 파이프라인 보드 끌어 놓기 안내
  ///
  /// In ko, this message translates to:
  /// **'카드를 길게 눌러 다른 열로 끌어 놓거나 단계 버튼을 누르면 단계가 바뀝니다. 초록 테두리 = 갈 수 있는 열, 빨강 = 전이표 밖(서버가 판정).'**
  String get salesAiDragHint;

  /// 보드 이동 거절 403 설명
  ///
  /// In ko, this message translates to:
  /// **'이 역할로는 영업기회 단계를 바꿀 수 없습니다(서버 권한 검사).'**
  String get salesAiRefused403;

  /// 보드 이동 거절 412 설명
  ///
  /// In ko, this message translates to:
  /// **'다른 사용자가 먼저 바꿨습니다 — 보드를 새로 읽었습니다. 다시 시도하세요.'**
  String get salesAiRefused412;

  /// 보드 이동 거절 409 설명
  ///
  /// In ko, this message translates to:
  /// **'단계 전이표에 없는 이동입니다.'**
  String get salesAiRefused409;

  /// BID_APPROVED 이동 버튼(EXEC)
  ///
  /// In ko, this message translates to:
  /// **'입찰 품의 승인'**
  String get salesAiBidApprove;

  /// 공고 상태 필터 — 전체
  ///
  /// In ko, this message translates to:
  /// **'전체'**
  String get salesAiAll;

  /// 공고 필터 — 마감까지 N일 이내
  ///
  /// In ko, this message translates to:
  /// **'마감까지(일 이내)'**
  String get salesAiClosingWithin;

  /// 공고 필터 — 최소 추정가격
  ///
  /// In ko, this message translates to:
  /// **'추정가격 이상(원)'**
  String get salesAiMinPrice;

  /// 공고 필터 — SUPERSEDED · CANCELLED 숨기기
  ///
  /// In ko, this message translates to:
  /// **'정정 전 차수 · 취소 숨기기'**
  String get salesAiHideClosed;

  /// 공고 필터 결과 건수
  ///
  /// In ko, this message translates to:
  /// **'{shown} / {total}건 표시'**
  String salesAiNoticesShown(String shown, String total);

  /// 할인 승인 — 작성자 본인 EXEC
  ///
  /// In ko, this message translates to:
  /// **'본인이 작성한 견적은 승인할 수 없습니다(직무 분리, SAL-06) — 다른 임원의 승인이 필요합니다.'**
  String get salesAiSelfApproveBlocked;

  /// 할인 승인 뒤 다시 발행 안내
  ///
  /// In ko, this message translates to:
  /// **'임원 승인 완료 — 영업이 다시 발행하면 ISSUED 가 됩니다.'**
  String get salesAiApprovedReissue;

  /// 할인 승인 대기 안내(EXEC 가 아닐 때)
  ///
  /// In ko, this message translates to:
  /// **'할인 한도 초과 — 임원(EXEC) 승인 대기 중입니다.'**
  String get salesAiWaitingExec;

  /// 예약 겹침 미리 경고(같은 장비 · 살아 있는 예약 목록)
  ///
  /// In ko, this message translates to:
  /// **'이 기간에 이미 예약이 있습니다: {list} — 서버가 겹침을 거절합니다.'**
  String aiEqpOverlapWarn(String list);

  /// 겹침 경고 뒤 보내기 버튼
  ///
  /// In ko, this message translates to:
  /// **'그래도 보내기'**
  String get aiEqpSendAnyway;

  /// 409 안내의 대체 장비로 바꿔 다시 보내기 버튼
  ///
  /// In ko, this message translates to:
  /// **'{code}로 바꾸기'**
  String aiEqpSwapTo(String code);

  /// 장비 예약 달력 제목
  ///
  /// In ko, this message translates to:
  /// **'예약 달력 ({today} 부터 {days}일)'**
  String aiEqpCalendarTitle(String today, String days);

  /// 빈 달력 칸 도움말
  ///
  /// In ko, this message translates to:
  /// **'눌러서 예약 시작 · 종료 고르기'**
  String get aiEqpCellPick;

  /// 달력 범례 안내
  ///
  /// In ko, this message translates to:
  /// **'칸을 두 번 눌러 기간 선택(같은 장비)'**
  String get aiEqpCalendarHint;

  /// 달력에서 고른 장비 · 기간
  ///
  /// In ko, this message translates to:
  /// **'고른 기간: {code} {from} ~ {to} — 예약 요청에 미리 채워짐'**
  String aiEqpSelected(String code, String from, String to);

  /// 본인 신청 예약 승인 비활성 도움말(4-eyes)
  ///
  /// In ko, this message translates to:
  /// **'본인이 신청한 예약은 다른 PM · ADMIN 이 승인합니다(EQP-403-003).'**
  String get aiEqpSelfApprove;

  /// ENG 가 아닌 역할의 QR 반출 안내
  ///
  /// In ko, this message translates to:
  /// **'QR 반출 · 반납은 참여기술자(ENG)가 현장에서 합니다.'**
  String get aiEqpQrEngOnly;

  /// 장비 KPI — 대수
  ///
  /// In ko, this message translates to:
  /// **'장비'**
  String get aiEqpKpiCount;

  /// 장비 KPI — 교정 만료(EXPIRED + FAILED)
  ///
  /// In ko, this message translates to:
  /// **'교정 만료'**
  String get aiEqpKpiExpired;

  /// 장비 KPI — DUE_SOON
  ///
  /// In ko, this message translates to:
  /// **'60일 이내 교정'**
  String get aiEqpKpiDueSoon;

  /// 장비 KPI — NONE
  ///
  /// In ko, this message translates to:
  /// **'교정 이력 없음'**
  String get aiEqpKpiNone;

  /// 장비 대수 단위
  ///
  /// In ko, this message translates to:
  /// **'{n}대'**
  String aiEqpUnits(String n);

  /// 원장 필터 — 전체(거르지 않음)
  ///
  /// In ko, this message translates to:
  /// **'전체'**
  String get cstAiAll;

  /// 원장 필터 — 정정 짝만
  ///
  /// In ko, this message translates to:
  /// **'정정 짝만 보기'**
  String get cstAiPairsOnly;

  /// 원장 행 수 · 정정 짝 수 · 표준원가 합계
  ///
  /// In ko, this message translates to:
  /// **'{rows}행 / 전체 {all}행 · 정정 짝 {pairs}쌍 · 표준원가 합계 {sum}'**
  String cstAiLedgerCount(String rows, String all, String pairs, String sum);

  /// 실원가 가림 안내
  ///
  /// In ko, this message translates to:
  /// **'실원가 열은 실단가 열람 권한(cst:cost-real:read — EXEC · ADMIN)이 없어 가려집니다. 표준원가만 봅니다.'**
  String get cstAiMaskedBanner;

  /// 원장 칸 — 정정 짝 배지
  ///
  /// In ko, this message translates to:
  /// **'정정 짝'**
  String get cstAiColPair;

  /// 원장 칸 — sourceRef
  ///
  /// In ko, this message translates to:
  /// **'업무 멱등키'**
  String get cstAiColSourceRef;

  /// 인력 KPI — 직원 수
  ///
  /// In ko, this message translates to:
  /// **'직원'**
  String get aiHrqKpiEmployees;

  /// 인력 KPI — PENDING 자격 수
  ///
  /// In ko, this message translates to:
  /// **'승인 대기 자격'**
  String get aiHrqKpiPending;

  /// 인력 KPI — 90일 안에 만료되는 자격 수
  ///
  /// In ko, this message translates to:
  /// **'90일 내 만료'**
  String get aiHrqKpiExpiring;

  /// 인력 KPI — 만료 자격 수
  ///
  /// In ko, this message translates to:
  /// **'만료'**
  String get aiHrqKpiExpired;

  /// 사람 수 단위
  ///
  /// In ko, this message translates to:
  /// **'{n}명'**
  String aiHrqPersons(String n);

  /// 건수 단위
  ///
  /// In ko, this message translates to:
  /// **'{n}건'**
  String aiHrqCount(String n);
}

class _AppLocalizationsDelegate
    extends LocalizationsDelegate<AppLocalizations> {
  const _AppLocalizationsDelegate();

  @override
  Future<AppLocalizations> load(Locale locale) {
    return SynchronousFuture<AppLocalizations>(lookupAppLocalizations(locale));
  }

  @override
  bool isSupported(Locale locale) =>
      <String>['en', 'ko', 'vi'].contains(locale.languageCode);

  @override
  bool shouldReload(_AppLocalizationsDelegate old) => false;
}

AppLocalizations lookupAppLocalizations(Locale locale) {
  // Lookup logic when only language code is specified.
  switch (locale.languageCode) {
    case 'en':
      return AppLocalizationsEn();
    case 'ko':
      return AppLocalizationsKo();
    case 'vi':
      return AppLocalizationsVi();
  }

  throw FlutterError(
    'AppLocalizations.delegate failed to load unsupported locale "$locale". This is likely '
    'an issue with the localizations generation tool. Please file an issue '
    'on GitHub with a reproducible sample app and the gen-l10n configuration '
    'that was used.',
  );
}
