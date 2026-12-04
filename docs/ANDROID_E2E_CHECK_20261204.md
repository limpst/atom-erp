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

## 용어 정리

| 용어 | 쉬운 뜻 | 어떻게 읽나 |
|---|---|---|
| emulator | PC 안에서 도는 가상 Android 기기 | 에뮬레이터 |
| APK | Android 설치 파일 | 에이피케이 |
| dev 헤더 인증 | 로그인 없이 `X-Actor-Id` · `X-Roles` 헤더로 사용자를 정하는 개발용 방식 | 데브 헤더 인증 |
| 오프라인 큐 | 통신이 끊긴 동안 기기에 쌓아 두는 작업 목록. 연결되면 서버로 보낸다 | 오프라인 큐 |
| airplane mode | 기기의 모든 무선 통신을 끄는 설정 | 에어플레인 모드 |
| dp | 화면 밀도와 무관한 길이 단위. 픽셀 ÷ (dpi ÷ 160) | 디피 |
| breakpoint | 화면 모양이 바뀌는 폭 기준. 이 앱은 900dp | 브레이크포인트 |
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
| C | 직원 화면 넓은 틀 `lib/app/shell.dart` `AppShell`(wide 분기) | B 와 같은 결함. 태블릿(edge-to-edge)에서 항상 생김 | **보고만**(공유 파일 · 기존 줄 수정 필요). 제안: wide 분기 `body: SkipLinkFrame(...)` 를 `body: SafeArea(child: SkipLinkFrame(...))` 로 |
| D | 넓은 화면 기준 900dp `lib/app/shell.dart` `kWideBreakpoint` | Fold7 안쪽 화면(807 · 896dp)은 두 칸 모양이 영영 안 나옴. Material window size class 의 expanded 는 840dp | 보고만 — 840dp 로 낮출지 사람 결정 |
| E | 현장조사 기록 `lib/features/fld/fld_field_page.dart` | 연결이 돌아와 동기화가 성공해도 "1. 회차를 기기에 저장" 칸은 "Cannot reach the server" 상자가 남는다(Retry 를 눌러야 다시 읽음). 재시작하면 "마지막 동기화" 시각이 "—" 로 돌아간다(저장 안 함) | 보고만(fld 는 다른 작업자) |
| F | AI 균열 검토 `lib/features/crack_review/crack_review_page.dart` | 요청 · 수락 같은 동작 뒤 화면이 맨 위로 튄다(다시 읽는 동안 내용이 짧아짐). 휴대폰에서 아래로 다시 내려야 결과가 보임 | 보고만(넘침 · 권한 · 크래시 아님) |
| G | 미수 `lib/features/cst/cst_receivables_page.dart` | EN 금액 표기 "KRW 0.0 × 100M"(억 원 직역) — 읽기 어렵다. 기준일 기본값 2026-11-30(오늘 아님). dev 시드에 청구가 없어 aging 이 모두 0 | 보고만(cst 는 다른 작업자) |
| H | 고객 포털 점검 일정(시드) | "(합성) 합성로 1101 빌딩" 정밀안전점검 기한 2005-05-20 → D+7868. 합성 시드의 옛 날짜로 보임 | 보고만(시드 자료) |
| I | 업무 화면 언어 | 기기 언어가 en-US 면 셸 · 메뉴는 영어, 업무 화면 본문은 한국어 그대로(I18N 2단계 범위) | 알려진 범위 — 결함 아님 |

- 크래시 · Flutter 예외(`E/flutter`) · RenderFlex overflow 로그: 휴대폰 · Fold7 모두 **0건**(logcat `-s flutter:V` 와 전체 grep).
- 권한: 카메라는 시스템 카메라 앱(ACTION_IMAGE_CAPTURE), 갤러리는 Android Photo Picker 라 런타임 권한 요청 없이 동작했다.

## OIDC (Android AppAuth) — 미점검

- 이 PC 에 docker · podman · Keycloak 배포판이 없다(`which`, `~` 4단계 find 확인).
- `deploy/keycloak/` 에는 realm export 2개와 README(배포 확인표)뿐이다. dev 실행 방법이 없다.
- 그래서 사용자 결정(dev Keycloak 으로 먼저 검증)을 이번에 실행하지 못했다.
- 다음에 할 일: Keycloak 배포판(Java, docker 불필요)을 받아 `kc.sh start-dev --http-port 8180 --import-realm` 으로 `atom-internal-realm.json` 을 올리고, `--dart-define=ERP_AUTH_MODE=oidc --dart-define=ERP_OIDC_AUTHORITY=http://10.0.2.2:8180/realms/atom-internal` 로 APK 를 만들어 `field-app` 로그인 1회를 본다. 외부 내려받기라 사람 승인이 필요하다.

## 근거 · 확인한 명령

- `flutter analyze`: warning · error 0 (info 4건은 기존 `lib/features/fld/*` 의 lint, 이번 변경과 무관).
- `flutter test`: 기준 275 통과 · 6 skip → 변경 뒤 277 통과 · 6 skip(새 시험 2).
- 새 시험이 결함을 잡는지: 간격 0 이면 안내문-라벨 간격 8px(시험 글꼴) → 시험 기준 12px 미만으로 실패, 고친 뒤 24px.
- 고친 APK 를 다시 깔아 p39(대화상자) · f07(포털 넓은 화면) 으로 기기에서 확인했다.
- 끈 것: dev 서버(포트 8097, 스크립트로 pid 찾아 종료) · 새로 띄운 Galaxy_Tab_S11(emulator-5558). 5554 · 5556 은 그대로 둠. Fold7 의 density · 회전은 원래대로 되돌림.

## 사람 결정이 필요한 것

1. 결함 C(직원 화면 넓은 틀 SafeArea) 를 `lib/app/shell.dart` 에 넣을지 — 공유 파일 기존 줄 수정이라 조정자 merge 때 결정.
2. 넓은 화면 기준 900dp → 840dp 로 낮출지(Fold7 안쪽 화면 두 칸 모양).
3. dev Keycloak 내려받기 승인(OIDC 실기 점검).
4. Galaxy Tab 실제 프로필 점검은 USB 디스크가 한가할 때 다시.

## 한 줄 요약

휴대폰 흐름(오프라인 큐 · 사진 · 동기화 · AI 균열 검토 · 포털 · 3개 언어)은 크래시 없이 통과했고, 넓은 화면의 상태 표시줄 겹침은 포털만 고쳤으며 직원 화면 틀(shell.dart)과 OIDC 는 사람 결정이 남았다.
