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
