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
