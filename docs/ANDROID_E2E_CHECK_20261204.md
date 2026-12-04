# Android 에뮬레이터 화면 점검 — erp_flutter (2026-12-04, 묶음 Y3)

## 배경

- Flutter 앱 `apps/erp_flutter` 는 web 과 Android 를 한 코드로 만든다.
- 지금까지 Android 는 `flutter test`(widget test)와 빌드만 확인했다. 실제 기기 화면에서 끝까지 눌러 본 적은 없다.
- 이번 점검은 debug APK 를 에뮬레이터에 깔고, dev 서버(합성 시드)에 붙여 주요 흐름을 손으로 눌러 본다.
- 전제: 모든 자료는 합성(가짜) 자료다. 외부 API 는 WireMock 대역이다. 인증은 dev 헤더 인증이다.

## 현황

- 끝난 것: 휴대폰(Pixel 8) 흐름 11단계 · Fold7 안쪽 화면(세로 · 가로) · 넓은 화면(≥ 900dp) 모양.
- 고친 것 2건: 입력 대화상자 안내문 겹침(공용 부품) · 고객 포털 넓은 화면 상태 표시줄 겹침.
- 남은 것: 직원 화면 넓은 틀의 상태 표시줄 겹침(공유 파일이라 보고만) · OIDC 로그인(dev Keycloak 없음) · Galaxy Tab S11 실제 프로필(부팅 멈춤).
- **묶음 AE(같은 날 사용자 결정 반영)**: 결함 C · E · F · H 고침, 두 칸 기준 900 → 840dp(결함 D), dev Keycloak 26.8.2 로 OIDC 실기 점검 끝.
  OIDC 점검에서 결함 2건(J realm export scope 누락 · K `taskAffinity`)을 새로 찾았다 — 아래 "묶음 AE" · "OIDC 점검" 절.
- 아직 남은 것: 결함 G · J · K(다른 작업자 범위 · 사람 결정) · Galaxy Tab S11 실제 프로필.

## 용어 정리

| 용어 | 쉬운 뜻 | 어떻게 읽나 |
|---|---|---|
| emulator | PC 안에서 도는 가상 Android 기기 | 에뮬레이터 |
| APK | Android 설치 파일 | 에이피케이 |
| dev 헤더 인증 | 로그인 없이 `X-Actor-Id` · `X-Roles` 헤더로 사용자를 정하는 개발용 방식 | 데브 헤더 인증 |
| 오프라인 큐 | 통신이 끊긴 동안 기기에 쌓아 두는 작업 목록. 연결되면 서버로 보낸다 | 오프라인 큐 |
| airplane mode | 기기의 모든 무선 통신을 끄는 설정 | 에어플레인 모드 |
| dp | 화면 밀도와 무관한 길이 단위. 픽셀 ÷ (dpi ÷ 160) | 디피 |
| breakpoint | 화면 모양이 바뀌는 폭 기준. 이 앱은 900dp(묶음 AE 부터 840dp) | 브레이크포인트 |
| window size class | Material 3 의 폭 구간. compact < 600 · medium 600–839 · expanded ≥ 840dp | 윈도 사이즈 클래스 |
| issuer | 토큰을 발급한 Keycloak realm 주소. 토큰 `iss` 클레임과 서버 설정이 같아야 받는다 | 이슈어 |
| client scope | Keycloak 이 토큰에 넣을 클레임 묶음(`profile` = 이름, `basic` = `sub` 등) | 클라이언트 스코프 |
| refresh token | access token 이 끝나기 전에 새 토큰을 받는 데 쓰는 토큰 | 리프레시 토큰 |
| adb reverse | 에뮬레이터의 포트를 호스트 PC 의 같은 포트로 잇는 adb 기능 | 에이디비 리버스 |
| taskAffinity | Android 화면(activity)이 어느 작업 묶음(task)에 들어갈지 정하는 manifest 값 | 태스크 어피니티 |
| SafeArea | 상태 표시줄 · 노치 밑으로 그리지 않게 안쪽 여백을 주는 Flutter 부품 | 세이프 에어리어 |
| logcat | Android 기기 로그 | 로그캣 |
| OIDC | 표준 로그인 프로토콜(여기서는 Keycloak) | 오아이디씨 |
| AppAuth | Android 에서 OIDC 로그인 창(Custom Tab)을 여는 라이브러리 | 앱오스 |

## 결론

- 휴대폰 흐름은 끝까지 된다. 사용자 선택 → 프로젝트 → 현장조사 오프라인 기록 → 사진 → 동기화 → AI 균열 검토 → 미수 → 언어 → 고객 포털 모두 통과다.
- 오프라인 큐가 앱 강제 종료 뒤에도 남는다. 연결 뒤 한 번에 5건 반영 · 사진 2장 검증까지 됐다.
- **가장 큰 결함**: 넓은 화면(≥ 900dp, 태블릿)에서 직원 화면 틀이 상태 표시줄 밑으로 그려진다. 앱 이름 · 언어 · 테마 버튼이 시계 · 배터리 아이콘과 겹치고, 그 자리 버튼이 잘 눌리지 않는다. `lib/app/shell.dart` 는 공유 파일이라 고치지 않고 보고한다(아래 "사람 결정").
- Fold7 안쪽 화면은 세로 807dp · 가로 896dp 다. 둘 다 900dp 보다 작아 두 칸 모양이 나오지 않는다.
- OIDC(AppAuth) 로그인은 **미점검**이다. 이 PC 에 docker · Keycloak 이 없고, `deploy/keycloak` 에 dev 실행 방법이 없다.
- **묶음 AE 뒤(같은 날)**: 위 직원 화면 겹침(C) · 900dp 기준(D) · E · F · H 는 고쳤다. OIDC 는 dev Keycloak 으로 실기 점검했다 —
  로그인 · API · refresh · 로그아웃은 되지만, 저장소 그대로는 realm export scope 누락(J)과 manifest `taskAffinity=""`(K) 때문에 로그인이 끝나지 않는다.

## 점검 환경

| 항목 | 값 |
|---|---|
| 기준 commit | d6735a3 (feat/kotlin-flutter, 고도화 T merge 뒤) |
| dev 서버 | `ATOM_DEV_PORT=8097 ATOM_DEV_AIP_ONLINE=true java @apps/erp-server/build/dev-server.args` (내장 PostgreSQL · 합성 시드) |
| APK | `flutter build apk --debug --dart-define=ERP_API_BASE=http://10.0.2.2:8097` (빌드 388 s, 173 MB) |
| 휴대폰 | emulator-5554 · Pixel_8_API36 · 1080×2400 · 420dpi = 411dp 폭 · 기기 언어 en-US |
| 폴더블 | emulator-5556 · Galaxy_Z_Fold7 프로필 · 안쪽 1968×2184 · 390dpi = 807dp(세로) / 896dp(가로) |
| 넓은 화면 모양 | Fold7 에서 `wm density 300` + 가로 = 1165dp 로 잠시 바꿔 확인 → 끝나고 `wm density reset` · 회전 원래대로 |
| 태블릿 | Galaxy_Tab_S11 을 새로 띄웠으나 cold boot 가 13분 동안 멈춤(CPU 1.9 %) → 끄고 미점검. 같은 증상이 11-29 에도 있었다(3TB USB 디스크 I/O) |
| 합성 사진 | `synthetic_crack_20261204.jpg` (PIL 로 만든 회색 벽 + 선, 43 KB) 를 `/sdcard/Pictures` 에 push |

- 5554 · 5556 은 다른 세션이 띄운 에뮬레이터다. 끄지 않았다. 그 안의 `com.atomeng.erp_flutter`(12-03 설치본)는 이번 debug APK 로 덮고 앱 자료를 지웠다(`pm clear`, 합성 자료뿐).

## 단계별 결과 (휴대폰 Pixel 8)

| # | 단계 | 결과 | 캡처 | logcat |
|---|---|---|---|---|
| 1 | 앱 시작 · 사용자 선택(dev 헤더 인증) | 통과. 시작하면 저장된 사용자(처음은 김임원)로 바로 대시보드. 드롭다운에서 합성 사용자 16명 선택 | p01 · p02 · p03 | 오류 없음 |
| 2 | 대시보드 | 통과. 내 할 일 배지(EXEC 6 · PM 4) 표시 | p03 | 없음 |
| 3 | 프로젝트 목록 · 상세 | 통과. 목록 7칸 중 2칸만 보이고 나머지는 가로 밀기로 봄. 상세 탭 5개 | p04 · p05 | 없음 |
| 4 | 현장조사 기록 — 회차 기기 저장 | 통과. PRJ-2026-0001 1회차 저장 · 구역 4 · 도면 그림 | p07 · p08 | 없음 |
| 5 | 오프라인 전환(`svc wifi disable` · `svc data disable` · `cmd connectivity airplane-mode enable`) | 통과. ping 10.0.2.2 = unreachable | p09 · **p10** | 없음 |
| 6 | 도면 핀(오프라인) | 통과. 위치 (0.404, 0.485) · 균열폭 0.3 mm · 길이 1.2 m → 상태 PENDING. **결함 A**(안내문과 첫 칸 라벨 겹침) → 고침 | p11 · **p12** · **p39**(고친 뒤) | 없음 |
| 7 | 사진(오프라인) — 갤러리 · 카메라 | 통과. Photo Picker 로 합성 사진 43 KB, 에뮬레이터 카메라로 71 KB. 사진 대기 2 | p16 · p17 · p18 · p19 | MediaScanner 가 앱 cache 의 임시 사진을 못 찾음(무해) |
| 8 | 오프라인 동기화 시도 · 앱 강제 종료 · 재시작 | 통과. "오프라인 — 전송 대기 유지". 재시작 뒤 전송 대기 5 · 사진 대기 2 그대로 | p20 · p21 · **p22** | 없음 |
| 9 | 온라인 복귀 · 동기화 | 통과. 전송 5 · 반영 5 · 충돌 0 · 거부 0 · 사진 검증 2 | **p23** | 없음 |
| 10 | AI 균열 검토 | 통과. 검증 사진 3장 → 검출 요청(대기 순번 1) → Job Succeeded → 제안 CRACK 0.300 mm ± 0.043 · 신뢰도 0.80 → 수락 → 결함 초안 ed9be37d 연결 | p24~p30 · **p27** | 없음 |
| 11 | 미수 화면(서경영 ADMIN) | 화면 통과 · 자료 0건. 시드에 청구가 없어 aging 이 모두 0 | **p31** | 없음 |
| 12 | 언어 KO / EN / VI | 통과. 메뉴 · 공용 부품 · 미수 화면이 바뀐다. 기기에 저장돼 재시작 뒤 유지 | p32 · p33 | 없음 |
| 13 | 고객 포털(고객A) | 통과. 내 시설물 3 · 점검 일정 1 · 납품 보고서 2(1건 SUPERSEDED) · 서비스 요청 1 · 알림. 아래 탭 4개 | p34~p37 · **p38**(VI) | 없음 |
| 14 | OIDC(AppAuth) 로그인 | **미점검** — dev Keycloak 없음 | — | — |

캡처 경로: 굵게 쓴 10장은 `docs/android_e2e_20261204/` 에 커밋. 46장 전체는 `~/atom-erp-kt/android_e2e_20261204_all/` (로컬).

## 폴더블 · 넓은 화면

| # | 단계 | 결과 | 캡처 |
|---|---|---|---|
| F1 | Fold7 세로(807dp) 대시보드 | 통과. drawer 모양(900dp 미만) | f01 |
| F2 | Fold7 가로(896dp) 대시보드 · 고객 포털 | 통과. 여전히 drawer · 아래 탭. 두 칸 모양 안 나옴 | f02 · f03 |
| F3 | 고객 포털 첫 선택 직후 "Cannot reach the server" | **1회 발생 · 재현 안 됨.** 서버는 그 시각 같은 헤더로 200. 앱 재시작 뒤 · 같은 순서 재시도 때는 정상. 원인 미확인 | (f03 이전 상태, 캡처 없음) |
| F4 | 넓은 화면(1165dp) 고객 포털 | **결함 B** — NavigationRail 틀이 상태 표시줄 밑으로 그려져 제목이 시계와 겹치고, 사용자 선택을 눌러도 메뉴가 안 열림 → 고침(SafeArea). 고친 뒤 상단 부품 y = 151px, 메뉴 16개 열림 | f05 · **f07**(고친 뒤) |
| F5 | 넓은 화면(1165dp) 직원 화면 | **결함 C(미수정)** — 사이드 메뉴 · 상단 막대가 상태 표시줄 밑. "Atom ERP" 와 시계, 언어 · 테마 버튼과 배터리 아이콘이 겹침 | **f06** |

## 결함 목록

| ID | 화면 · 파일 | 내용 | 처리 |
|---|---|---|---|
| A | 입력 대화상자(공용) `lib/widgets/common.dart` `_FormDialog` | 안내문(note) 바로 아래 outlined 칸의 떠 있는 라벨이 안내문 글자와 겹침(현장조사 결함 기록 등 note 를 쓰는 모든 대화상자) | **고침**: note 아래 16px 간격. 시험 `test/form_dialog_note_test.dart` |
| B | 고객 포털 넓은 화면 `lib/features/ptl/portal_pages.dart` | AppBar 없는 넓은 틀이 상태 표시줄 밑으로 그려짐. 상단 버튼이 눌리지 않음 | **고침**: body 를 SafeArea 로 감쌈. 시험 `test/portal_safe_area_test.dart` |
| C | 직원 화면 넓은 틀 `lib/app/shell.dart` `AppShell`(wide 분기) | B 와 같은 결함. 태블릿(edge-to-edge)에서 항상 생김 | **고침(묶음 AE)**: wide 분기 `body: SafeArea(child: SkipLinkFrame(...))`. 시험 `test/shell_breakpoint_safe_area_test.dart` |
| D | 넓은 화면 기준 900dp `lib/app/shell.dart` `kWideBreakpoint` | Fold7 안쪽 화면(807 · 896dp)은 두 칸 모양이 영영 안 나옴. Material window size class 의 expanded 는 840dp | **고침(묶음 AE, 사용자 결정 840dp)**: 기준 한 곳 `lib/app/breakpoints.dart`. Fold7 가로 896dp = 두 칸 |
| E | 현장조사 기록 `lib/features/fld/fld_field_page.dart` | 연결이 돌아와 동기화가 성공해도 "1. 회차를 기기에 저장" 칸은 "Cannot reach the server" 상자가 남는다(Retry 를 눌러야 다시 읽음). 재시작하면 "마지막 동기화" 시각이 "—" 로 돌아간다(저장 안 함) | **고침(묶음 AE)**: 동기화 성공 · 자동 주기 때 실패한 목록을 다시 읽음, 시각을 기기에 저장. 시험 `test/fld_reconnect_test.dart` |
| F | AI 균열 검토 `lib/features/crack_review/crack_review_page.dart` | 요청 · 수락 같은 동작 뒤 화면이 맨 위로 튄다(다시 읽는 동안 내용이 짧아짐). 휴대폰에서 아래로 다시 내려야 결과가 보임 | **고침(묶음 AE)**: 이전 결과를 남긴 채 다시 읽음. 시험 `test/crack_review_test.dart` 마지막 시험 |
| G | 미수 `lib/features/cst/cst_receivables_page.dart` | EN 금액 표기 "KRW 0.0 × 100M"(억 원 직역) — 읽기 어렵다. 기준일 기본값 2026-11-30(오늘 아님). dev 시드에 청구가 없어 aging 이 모두 0 | 보고만(cst 는 다른 작업자) |
| H | 고객 포털 점검 일정(시드) | "(합성) 합성로 1101 빌딩" 정밀안전점검 기한 2005-05-20 → D+7868. 합성 시드의 옛 날짜로 보임 | **고침(묶음 AE)**: 공공 API 대역 사용승인일을 오늘 기준 상대 날짜로 → 도래 = 오늘 + 45일(D-45). 시험 `DevPublicApiStubTest` |
| I | 업무 화면 언어 | 기기 언어가 en-US 면 셸 · 메뉴는 영어, 업무 화면 본문은 한국어 그대로(I18N 2단계 범위) | 알려진 범위 — 결함 아님 |
| J | Keycloak realm export `deploy/keycloak/atom-internal-realm.json` | `clientScopes` 에 `atom-claims` 만 있다. 빈 Keycloak 에 import 하면 기본 scope(`profile` · `basic` …)가 없어 앱 로그인 요청(`openid profile offline_access`)이 **`invalid_scope`**, access token 에 `sub` 없음 | 보고만(범위 밖) — dev Keycloak 에만 보정하고 점검. 사람 결정 |
| K | Android manifest `android/app/src/main/AndroidManifest.xml` `MainActivity` `android:taskAffinity=""` | Keycloak 로그인은 성공(LOGIN 이벤트)하지만 앱이 응답을 받지 못함 — AppAuth 로그 `No stored state - unable to handle response`. 3회 재현. `taskAffinity=""` 를 뺀 임시 APK 에서는 로그인 · refresh · 로그아웃 모두 통과 | 보고만(auth · 공유 파일) — 저장소 manifest 는 그대로. 사람 결정 |
| L | 직원 화면 상단 막대 `TopBar`(묶음 AE 중 발견) | 기준을 840dp 로 낮추자 840~865dp 에서 상단 막대가 25px 넘침(사용자 선택 280dp 고정 폭) | **고침(묶음 AE)**: 사용자 선택을 `Flexible` 로, 오른쪽 정렬은 `MainAxisAlignment.end`. 840dp 경계 시험이 잡음 |
| M | OIDC 로그인 화면(관찰) | 로그인 실패 · 취소 때 AppAuth 예외 문자열 전체가 빨간 글씨로 화면에 나옴(로컬 캡처 o04b) | 보고만(auth 화면은 다른 작업자) |

- 크래시 · Flutter 예외(`E/flutter`) · RenderFlex overflow 로그: 휴대폰 · Fold7 모두 **0건**(logcat `-s flutter:V` 와 전체 grep).
- 권한: 카메라는 시스템 카메라 앱(ACTION_IMAGE_CAPTURE), 갤러리는 Android Photo Picker 라 런타임 권한 요청 없이 동작했다.

## OIDC (Android AppAuth) — Y3 때 미점검

- 이 PC 에 docker · podman · Keycloak 배포판이 없었다. 그래서 Y3 에서는 점검하지 못했다.
- 묶음 AE 에서 사용자 승인(내려받기)을 받아 점검했다 → 아래 "OIDC 점검" 절.

## 묶음 AE — 사용자 결정 반영 (2026-12-04)

| 결함 | 바꾼 것 | 시험 |
|---|---|---|
| C | `AppShell` 넓은 분기 body 를 `SafeArea` 로 감쌈(좁은 분기 = AppBar, 고객 포털 = 같은 SafeArea 와 같은 방식) | 상태 표시줄 48dp 를 준 1280dp 화면: 상단 막대 · 사용자 선택 · 언어 · 테마 · 수신함 · 사이드 메뉴가 모두 y ≥ 48. 상태 표시줄 안쪽 점(y = 24)은 테마 버튼에 닿지 않고, 버튼 가운데는 hit-test 경로에 있음 · 눌러서 테마 바뀜. SafeArea 를 빼면 y = 0 으로 실패 |
| D | 두 칸 기준 900 → **840dp**. 상수는 `lib/app/breakpoints.dart` 한 곳(`kWideBreakpoint` · `isWideWidth`). `shell.dart` 가 다시 내보내 고객 포털은 그대로 따라옴. AI 균열 검토의 따로 쓰던 `900` 도 이 상수로 | 840dp = 사이드 메뉴 · 839dp = drawer. Fold7 안쪽 1968 × 2184 px · 390dpi: 가로 896dp = 직원 화면 사이드 메뉴 · 고객 포털 NavigationRail, 세로 807dp = drawer. 기존 시험 이름 · 경계(`widget_test` "≥840" · `ptl_l10n_test` `isWideWidth`) 갱신 |
| L | 840~865dp 에서 상단 막대 25px 넘침 → 사용자 선택 `Flexible` | 위 840dp 경계 시험이 넘침을 잡았다 |
| E | ① 회차 목록 읽기가 실패한 채 "지금 동기화" 가 서버에 닿아 끝나면(오프라인 · 오류 아님) 목록을 다시 읽는다. 보낼 것이 없을 때도 30초 자동 주기마다 실패한 목록만 다시 읽는다(성공한 목록은 다시 부르지 않음). ② "마지막 동기화" 시각을 기기에 저장(`atom-erp.fld.last-sync.v1`, UTC). 서버에 실제로 닿아 끝난 때만 바꾼다 — 예전에는 보낼 것이 없으면 오프라인이어도 지금 시각을 넣었다 | `fld_reconnect_test.dart` 5개: 동기화 성공 → 오류 상자 사라짐 · 오프라인 결과로는 다시 읽지 않음 · 자동 주기 회복 · 재시작 뒤 시각 유지 · 화면 띠에 저장된 시각. 고치기 전 코드로 돌리면 4개 실패 |
| F | `PhotoCrackReview` 가 `Loader`(다시 읽는 동안 진행 표시 하나로 바뀜) 대신 이전 결과를 남긴 채 다시 읽음. 다시 읽는 중 표시는 높이가 늘 4px 인 막대 | 411dp 휴대폰 폭: 제안 패널까지 내린 뒤 수락 → 다시 읽기 → 스크롤 위치 ±1px 그대로 · 패널이 화면 안. 고치기 전 코드로 돌리면 실패 |
| H | dev 공공 API 대역(`DevPublicApiStub`)의 사용승인일 = 기동한 날 + 45일 − 48개월. 최초 정밀안전점검 도래(사용승인일 + 4년, 시행령 별표 3 비고 5)가 늘 오늘 + 45일 | `DevPublicApiStubTest` 5개(윤년 2월 29일 포함). OIDC 점검 때 dev 서버에서 "합성로 1101 빌딩" 사용승인일 2023-01-18 → 도래 2027-01-18(D-45) 확인 |

- 실제 기기 캡처는 OIDC 점검만 새로 했다. C · D · L 은 위 widget 시험(실제 Fold7 dp · dpr 값)으로 확인했다. 태블릿 실기 확인은 Galaxy Tab 프로필이 부팅될 때 다시.

## OIDC 점검 (묶음 AE, 2026-12-04)

**결론**: 로그인 → API 호출 → 토큰 refresh(2회) → 앱 재시작 복원 → 로그아웃이 실제 에뮬레이터에서 모두 된다.
단, 저장소 그대로는 두 군데에서 막힌다 — realm export 의 scope 누락(결함 J)과 manifest `taskAffinity=""`(결함 K).
J 는 dev Keycloak 에만 보정했고, K 는 `taskAffinity=""` 를 뺀 **임시 APK** 로 확인했다(저장소 manifest 는 그대로).

### 환경

| 항목 | 값 |
|---|---|
| Keycloak | 26.8.2 공식 GitHub releases `keycloak-26.8.2.tar.gz`, sha1 · sha256 확인. `~/dev_sdk/keycloak`(3TB 디스크). `kc.sh start-dev --http-port 8180 --http-host 127.0.0.1 --import-realm` + `atom-internal-realm.json` |
| 합성 사용자 | `dev-eng` = "합성 정참여", ENG · EMPLOYEE, `employee_id` = dev 시드 직원 5번. 비밀번호는 dev 전용, `~/dev_sdk/keycloak/DEV_USER.txt`(저장소 밖) |
| dev 서버 | `ATOM_DEV_AUTH=oidc ATOM_DEV_PORT=8097 java @build/dev-server.args` — `atom.security.enabled=true`, issuer `http://localhost:8180/realms/atom-internal`. 합성 시드는 기동마다 새 키(`DevSeedAuth`)로만 헤더 인증 → 시드 전부 성공 |
| 서버 인증 확인(호스트) | 토큰 없음 401 · `X-Actor-Id` 헤더만 401 · 틀린 시드 키 401 · Bearer(dev-eng) 200(프로젝트 5건) · ENG 에 없는 `fac:due:read` 는 403 |
| APK | `--dart-define=ERP_AUTH_MODE=oidc --dart-define=ERP_API_BASE=http://10.0.2.2:8097 --dart-define=ERP_OIDC_AUTHORITY=http://localhost:8180/realms/atom-internal` |
| 에뮬레이터 | emulator-5554 Pixel_8_API36. `adb reverse tcp:8180 tcp:8180`(끝나고 지움). 우리 앱만 설치 |

- Keycloak 을 `10.0.2.2:8180` 으로 쓰지 않은 이유: 토큰 `iss` 가 앱이 연 주소가 되는데, ERP 서버(호스트)는 그 주소에서 공개키를 받아야 하고 호스트에서는 `10.0.2.2` 에 닿지 않는다(401). 또 Keycloak 로그인 쿠키(`Secure`)는 Chrome 이 `http://localhost` 에서만 받는다. ERP API 는 `10.0.2.2:8097` 그대로.
- dev Keycloak 에만 한 보정: `profile` · `basic` client scope(결함 J) · `field-app` access token 120초(refresh 를 빨리 보려고) · 사용자 이벤트 켬. 절차는 `deploy/keycloak/README.md` §5.

### 단계별 결과

| # | 단계 | 결과 | Keycloak 이벤트(시각) | 캡처 |
|---|---|---|---|---|
| O1 | 저장소 realm 그대로 PKCE 로그인(호스트 흉내) | **실패** `invalid_scope: openid profile offline_access`. scope 를 줄이면 토큰은 나오나 `sub` · `name` 없음 → 결함 J | — | — |
| O2 | 첫 로그인 버튼 | Chrome 첫 실행 화면(계정 없이 사용)을 지나는 사이 AppAuth 가 "User cancelled flow" | — | (로컬 o04b) |
| O3 | 다시 로그인(저장소 APK) — 사용자 · 비밀번호 입력 | Keycloak 로그인은 **성공**, 앱은 응답을 못 받음 → Sign In 버튼이 회색인 채 멈춤. 앱 재실행 · SSO 재시도 2회도 같음. logcat `AppAuth: No stored state - unable to handle response` → 결함 K | LOGIN 21:26:00 · 21:31:07 · 21:34:45, CODE_TO_TOKEN 없음 | o05 · **o06** |
| O4 | `taskAffinity=""` 뺀 임시 APK 로 로그인 | **통과**. 대시보드에 "합성 정참여 · Employee · Participating engineer · OIDC", 수신함 배지 1(API 응답) | LOGIN 21:42:55 · CODE_TO_TOKEN 21:42:56 | **o09** |
| O5 | API 호출(프로젝트 목록) | 통과. 5건 — 호스트 Bearer 조회와 같은 목록(ENG 범위) | — | o10 |
| O6 | 토큰 refresh | 통과. 만료(120초) 30초 전 = 발급 90초 뒤 자동 갱신. 첫 토큰 만료(21:44:56) 뒤 21:45:03 프로젝트 목록 다시 200 | REFRESH_TOKEN 21:44:26 | **o12** |
| O7 | 앱 강제 종료 → 다시 켬 | 통과. 로그인 없이 대시보드(기기 안전 저장소 토큰). 복원한 토큰으로 refresh 다시 예약 | REFRESH_TOKEN 21:45:56 | (로컬 o13) |
| O8 | 로그아웃 | 통과. 로그인 화면으로. 앱을 다시 켜도 로그인 화면. 이 앱의 Keycloak offline 세션이 지워짐(남은 4개는 O1 호스트 흉내 세션) | LOGOUT 21:46:08 | **o14** |

- 굵게 쓴 캡처 5장은 `docs/android_e2e_20261204/`(o05 · o06 · o09 · o12 · o14)에 커밋. 전체는 `~/atom-erp-kt/android_e2e_20261204_all/oidc/`.
- 끈 것: Keycloak(8180) · dev 서버(8097) — 포트로 찾아 스크립트로 종료. `adb reverse` 지움. 5554 · 5556 에뮬레이터는 그대로.
- 남긴 것: 5554 의 `com.atomeng.erp_flutter` 는 OIDC 모드 임시 APK(K 확인용)다. Keycloak 없이는 로그인 화면에서 멈춘다. dev 헤더 모드 APK 로 다시 깔면 된다.
- 다른 세션이 5554 에서 다른 앱(`com.leehome.opsdash`)을 앞으로 띄운 일이 1번 있었다. 우리 앱을 다시 앞으로 올려 계속했다.

## 근거 · 확인한 명령

- `flutter analyze`: warning · error 0 (info 4건은 기존 `lib/features/fld/*` 의 lint, 이번 변경과 무관).
- `flutter test`: 기준 275 통과 · 6 skip → 변경 뒤 277 통과 · 6 skip(새 시험 2).
- 새 시험이 결함을 잡는지: 간격 0 이면 안내문-라벨 간격 8px(시험 글꼴) → 시험 기준 12px 미만으로 실패, 고친 뒤 24px.
- 고친 APK 를 다시 깔아 p39(대화상자) · f07(포털 넓은 화면) 으로 기기에서 확인했다.
- 끈 것: dev 서버(포트 8097, 스크립트로 pid 찾아 종료) · 새로 띄운 Galaxy_Tab_S11(emulator-5558). 5554 · 5556 은 그대로 둠. Fold7 의 density · 회전은 원래대로 되돌림.

묶음 AE (기준 commit 4fade6f):

- `flutter analyze`: warning · error 0 (info 4건은 기존 `dem` · `eqp` · `fld/offline_queue.dart` 생성자 lint, 이번 변경과 무관).
- `flutter test`: 기준 337 통과 · 6 skip → 변경 뒤 **350 통과 · 6 skip**(새 시험 13: shell 7 · fld 5 · 균열 검토 1).
- 새 시험이 결함을 잡는지: 고치기 전 코드로 돌려 C(y = 0) · E(4개) · F(스크롤 위치) 실패를 확인한 뒤 되돌렸다.
- 서버: `:apps:erp-server:test` 중 `DevPublicApiStubTest`(5) · `KeycloakRealmExportTest`(6) · `RenderProdBlueprintTest`(3) · `ArchitectureRulesTest`(6) · `ModularityTests`(12) 통과. dev 서버 코드는 경고 = 오류로 컴파일.
- OIDC 점검은 위 "OIDC 점검" 절. Keycloak 이벤트 · logcat 으로 확인했다.

## 사람 결정이 필요한 것

1. ~~결함 C~~ · ~~900 → 840dp~~ · ~~dev Keycloak 내려받기~~ — 2026-12-04 사용자 결정, 묶음 AE 에서 반영.
2. Galaxy Tab 실제 프로필 점검은 USB 디스크가 한가할 때 다시.
3. 결함 J: realm export 에 Keycloak 기본 client scope(`profile` · `basic` · `email` · `roles` · `web-origins` · `acr`)를 넣을지. 넣지 않으면 빈 Keycloak 에 import 한 환경에서 Android 로그인이 `invalid_scope` 로 실패한다.
4. 결함 K: `AndroidManifest.xml` `MainActivity` 의 `android:taskAffinity=""` 를 뺄지(auth · 공유 파일 — 다른 작업자 · 조정자). 빼면 로그인이 끝까지 된다(임시 APK 로 확인).
5. 결함 G(미수 EN 금액 표기 · 기준일) · M(로그인 실패 문구가 예외 문자열 그대로)은 담당 작업자에게.

## 한 줄 요약

묶음 AE 로 태블릿 상태 표시줄 겹침 · 840dp 두 칸 · 현장조사 재연결 · 균열 검토 스크롤 · 시드 날짜를 고쳤고, dev Keycloak 실기 점검에서 로그인 · API · refresh · 로그아웃이 되는 것과 저장소 그대로는 막히는 결함 2건(J realm scope · K taskAffinity)을 확인했다.
