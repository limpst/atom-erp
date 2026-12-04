# erp_flutter — 에이톰 ERP Flutter 클라이언트 (web + Android)

## 배경

- 지금 웹 화면은 React `apps/erp-web` 이다. 현장(태블릿 · Android)에서도 같은 화면을 쓰려면 앱이 하나 더 필요하다.
- 이 폴더는 **한 코드로 Flutter web(Render 에 배포할 주 화면)과 Android** 를 만든다.
- 서버 API 는 바꾸지 않는다. 서버(`apps/erp-server`, Java → Kotlin 전환 중)의 `/api/v1/**` 를 erp-web 과 똑같이 부른다.
- 모든 데이터는 합성(가짜) 데이터다.

## 현황 (2026-11-29)

| 항목 | 상태 |
|---|---|
| 화면 | erp-web 의 nav 항목 전부(32개 경로) + 상세 4개 + 고객 포털 4개 + Flutter 전용 "현장조사 기록 (오프라인)" |
| 인증 | dev 헤더 인증(UserPicker) · OIDC(web: 리다이렉트 · Android: custom scheme + 안전 저장 + refresh, 2026-12-03) |
| 오프라인 | FLD 결함 기록 큐 · 사진 이어 올리기(tus) · pull(다른 기기 변경) · 도면 그림 기기 저장 · DEM 감리일지 초안 |
| 시험 | `flutter test` 107개 통과 · skip 6(실제 서버 연동, `ERP_LIVE_BASE` 있을 때만) — 2026-12-03 A–D merge 뒤 |
| 빌드 | `flutter build web --release` · `flutter build apk --release`(debug 키 서명) 성공 |
| 화면 언어 | ko(원본) · en · vi 틀 — 앱 바 KO/EN/VI 메뉴, 기기 로컬 저장. 공용 부품 · 셸 · nav · 로그인만 옮김, 업무 화면은 다음 단계 — `docs/I18N.md`(2026-12-03 묶음 N) |
| 남은 것 | 파일 저장(Android) · 음성 메모 · 도면 타일(큰 도면) — 아래 "남은 문제" · erp-web 대조 `docs/ERP_WEB_TO_FLUTTER.md` |

## 용어 정리

| 용어 | 쉬운 뜻 | 어떻게 읽나 |
|---|---|---|
| Flutter web | Flutter 코드를 브라우저용 JavaScript 로 만든 것 | 플러터 웹 |
| same origin | 화면과 API 가 같은 주소(scheme · host · port) | 세임 오리진 |
| SPA fallback | 모르는 경로에 index.html 을 돌려주는 서버 설정 | 에스피에이 폴백 |
| provider | Flutter 상태관리 패키지(ChangeNotifier 를 화면에 내려줌) | 프로바이더 |
| Idempotency-Key | POST 마다 붙이는 고유 키. 같은 키로 다시 보내면 서버가 한 번만 처리 | 아이템포턴시 키 |
| ETag · If-Match | 문서 버전 번호. 수정 때 버전을 같이 보내 덮어쓰기를 막음 | 이태그 · 이프매치 |
| problem+json | 오류를 정해진 JSON 모양(code · detail)으로 알려 주는 표준(RFC 7807) | 프라블럼 제이슨 |
| HLC | Hybrid Logical Clock. 기기 시계 + 순번으로 만든 시각 문자열 | 에이치엘씨 |
| opId · clientOpId | 오프라인 작업 1건의 번호. 재전송해도 서버가 한 번만 저장 | 옵 아이디 |
| PKCE | 비밀값 없는 공개 클라이언트용 OIDC 로그인 보호 방식 | 픽시 |
| OIDC | 표준 로그인 프로토콜(여기서는 Keycloak) | 오아이디씨 |

## 결론

- 같은 코드로 web 과 Android 를 만들었다. 화면 범위는 erp-web 과 같다.
- 인증은 erp-web 과 같은 두 방식이다. 기본은 dev 헤더 인증이다.
- API base URL 기본값은 web = 페이지와 같은 origin, Android = `http://10.0.2.2:8081` 이다.
- 한 줄 요약: **erp-web 과 같은 API · 같은 인증으로 동작하는 Flutter 클라이언트이고, FLD 오프라인 큐가 최소 동작까지 된다.**

## 구조

```
lib/
  main.dart                 진입점(web: path URL 전략)
  app/                      app.dart(의존성 · 인증 관문) · router.dart(경로 표) · shell.dart(사이드 nav/drawer · 사용자 선택)
                            nav.dart(메뉴 = erp-web nav.ts) · theme.dart(light/dark) · storage.dart(로컬 저장소)
  api/                      http_client.dart(공통 HTTP 규약) · config.dart(base URL) · models.dart(형 고정 응답)
                            core_api.dart(CORE · CST) · module_apis.dart(SAL FAC HRQ EQP FCD RPT QAR DEM AIP PTL)
                            fld_api.dart(FLD + HLC · 동기화 op) · erp_api.dart(묶음 + "내 할 일" 출처) · labels.dart(코드 → 한국어)
  auth/                     auth_state.dart · dev_users.dart · oidc.dart(+ web/stub 플랫폼 부분)
  widgets/                  data_table_view.dart(정렬 · 검색 표) · loader.dart · common.dart(대화상자 · 배지 · 형식)
                            pickers.dart · line_chart.dart · download.dart(web 저장 · 파일 선택)
  features/<mod>/           화면(home inbox projects admin fld aip fac rpt fcd cst sal ptl hrq eqp dem)
test/                       api_client_test · fld_queue_test · logic_test · widget_test (+ helpers.dart 가짜 서버)
tool/serve_web.py           개발용 같은-origin 서버(build/web + /api 프록시 + SPA fallback)
```

- 상태관리: **provider 하나**. `ErpApi`(모든 모듈 client) · `AuthState` · `ThemeController` · `FldOfflineQueue` 를 앱 맨 위에서 내려준다.
- 대부분의 화면은 서버 JSON(Map)을 그대로 쓴다. 서버가 Kotlin 으로 바뀌어도 API 가 같으므로 화면을 고칠 일이 적다. 형이 꼭 필요한 것(Project · Client · PageResponse · FLD op)만 클래스로 둔다.

## 인증 — erp-web 과 같은 방식을 쓰는 이유

erp-web `src/auth/auth.tsx` 를 읽고 그대로 따랐다.

1. **dev 모드(기본, `ERP_AUTH_MODE=dev`)**: 서버 `local-noauth` 프로필은 `X-Actor-Id` · `X-Roles` · `X-Client-Org-Id` 헤더로 사용자를 정한다(`DevHeaderAuthenticationFilter`). 상단 사용자 선택에서 합성 사용자 15명(erp-web `devUsers.ts` 와 같은 ID)을 고른다. 고객(CUSTOMER)을 고르면 erp-web 처럼 경영지원 헤더로 고객 목록을 1회 읽어 고객사 ID 를 찾고 `/portal` 로 간다.
   - 이유: dev 서버 · E2E 가 이 방식만 받는다. 같은 합성 ID 라 erp-web 과 같은 시드로 같은 화면을 확인할 수 있다.
2. **OIDC 모드(`--dart-define=ERP_AUTH_MODE=oidc`)**: Keycloak `atom-internal` realm, 공개 PKCE 클라이언트 `erp-web`(비밀값 없음), redirect `<origin>/auth/callback`. 토큰은 sessionStorage(탭을 닫으면 지워짐). 역할 · 직원 ID 는 access token 의 `roles` · `eid` 클레임에서 읽는다 — erp-web 과 같다.
   - 이유: 운영 서버는 Bearer 토큰만 받는다. 같은 클라이언트 설정을 쓰면 Keycloak 을 더 고치지 않아도 된다.
   - Android(2026-12-03): 공개 PKCE 클라이언트 `field-app`, redirect `com.atomeng.erp:/oauth2redirect`(Keycloak export 에 추가 — 운영 반영은 사람 결정). 로그인 창은 AppAuth(Custom Tab), code 교환 · refresh 는 Dart(`lib/auth/oidc_native.dart`). 토큰은 `flutter_secure_storage`, 만료 30초 전 refresh. 시험 `test/oidc_native_test.dart`.
3. 고객 포털 사용자는 내부 화면 대신 `/portal` 로 보낸다. 서버도 내부 API 를 403 으로 막는다.

## API base URL

| 환경 | 기본값 | 바꾸는 법 |
|---|---|---|
| web | 페이지와 같은 origin(`Uri.base.origin`) | `--dart-define=ERP_API_BASE=https://…` |
| Android | `http://10.0.2.2:8081`(에뮬레이터에서 본 호스트 PC) | 같음 |

- 서버에 CORS 설정이 없다. 그래서 web 은 같은 origin 에서 서빙해야 한다(서버가 `build/web` 을 서빙하거나, Render 에서 `/api/*` rewrite).
- 서버 직접 서빙(2026-12-03): `./gradlew :apps:erp-server:jar -PflutterWeb=apps/erp_flutter/build/web` — 자세히는 `docs/CI_BUILD_DEPLOY.md`.
- 경로는 `/projects/…` 모양(path URL 전략)이다. 서빙하는 쪽은 모르는 경로에 `index.html` 을 돌려줘야 한다(SPA fallback).

## 공통 HTTP 규약 (erp-web `http.ts` 와 같음)

- POST: `Idempotency-Key` 자동(재시도할 동작은 같은 키를 넘김).
- PUT/PATCH: 같은 경로(또는 `etagFrom`)에서 받은 ETag 를 `If-Match` 로 자동. 상태 전이 POST(`:move` · `:approve-discount` 등)는 `"v<version>"` 을 명시.
- 오류: `application/problem+json` → `ProblemError(status · code · detail)`. 네트워크 오류는 `status 0 · NETWORK`(오프라인 판단에 씀).

## 화면 목록

| 메뉴 | 경로 | 모듈 | 주요 동작 |
|---|---|---|---|
| 대시보드 | `/` | HOME | 현재 사용자 · 바로가기 |
| 내 할 일 | `/inbox` | ALL | 16개 출처(할인 · 예산 · 요율 · 타임시트 · QAR · 룰셋 · 카드 · AI 승격 · 감리 정정 + 2026-12-04 묶음 W: 입금 배분 확정 · 라벨 검수 · 내 라벨 과제 · 드론 비행계획 승인 · 점검 도래 자동 리드 · AI 검토 결정 · 장애 인정 만료 임박 — 이름은 ARB `inboxSrc*`) 모음, 머리글 배지 |
| 프로젝트 | `/projects`, `/projects/:id` | CORE·CST | 목록 · 생성 · 투입 인원 · 실행예산 제출/승인 · 수익성 · EVM · 원장 |
| 관리 › 영업팀장 그룹 · QA 검토자 · 표준 노임 단가 | `/admin/*` | SAL · QAR · CST | 등록 · 수정 · 활성 · 승인/반려/종료(4-eyes) |
| 현장조사 (관리) | `/fld` | FLD | 회차 · 구역 잠금 점검/잠금 · 동기화 충돌 해결 · 사진 검증 |
| 현장조사 기록 (오프라인) | `/fld/field` | FLD | 회차 기기 저장 · 도면 위 결함 핀 · 균열폭/길이/면적 · 로컬 큐 · 동기화(30초 자동) |
| 조사 회차 · 구역 설정 | `/fld/setup` | FLD | 회차 만들기 · 구역 추가(층 · 담당) |
| AI Job · 모델 · 제안 | `/aip` | AIP | Job 상태 · 취소 · 이벤트, 모델 승인/단계 전이, 제안 수락/거절, 추론 감사(해시만) |
| 시설물 | `/fac/buildings`, `/fac/buildings/:id` | FAC | 검색 · 주소 조회 등록/수기 등록 · 분류 확정 · 병합 · 위치 트리 · 등급 · 도래 |
| 점검 도래 | `/fac/dues` | FAC | 30/90/180/365일 D-day |
| 보고서 · QAR 검토 | `/reports`, `/reports/:id`, `/reports/:id/revisions/:revId` | RPT·QAR | 생성 · 동결 · compose · 등급 확정 · 렌더/검토 요청 · 발행 · 납품, QAR 자체검토→QA→승인, HWPX · DXF 받기 |
| 법인카드 검토 큐 · 가져오기 · 룰셋 · 목록 | `/fcd/*` | FCD | 업로드(web) · 검토 큐 실행 · 소명/보완/상향/판정 · 배치 확정/폐기 · 중복 결정 · 룰셋 초안/승인 |
| 원가 회계기간 · 대사 / 원장 · EVM | `/cst/periods`, `/cst/ledger` | CST | 마감 · 재오픈 · 대사 상세, 원장 · EVM 추이 차트 |
| 영업 파이프라인 · 공고 | `/sal/pipeline` | SAL | 칸반 보드 단계 이동 · 공고 수집/기회 전환 · 적격심사 시뮬레이션 |
| 영업기회 · 견적 | `/sal/estimates` | SAL | 기회 등록 · 대가 산정 미리보기 · 견적 버전 · 발행 · 할인 승인 · 송부/수락/거절 |
| 타임시트 | `/hrq/timesheets` | HRQ | 주간 입력 · 임시저장 · 제출 · PM 승인 · 정정 · 리비전 이력 |
| 인력 · 자격 / 등록요건 / 월 마감 | `/hrq/*` | HRQ | 직원 대장 · 자격 승인/반려 · 충족 현황 · 1년 예측 차트 · 월 마감/재오픈 |
| 장비 · 교정 / 예약 · 반출 | `/eqp/*` | EQP | 목록 · 교정 임박 · QR 라벨, 예약(대체 장비 안내) · 승인/취소 · QR 스캔 반출/반납 |
| 해체 · 감리 / 감리일지 | `/dem`, `/dem/logs` | DEM | 감리원 지정/해제 · 일지 · 리비전 명령 · 검토의견 · 트랜스미털, 일지 작성(기기 초안 → 재전송) · 정정 요청/승인 |
| 고객 포털 | `/portal`, `/portal/reports`, `/portal/requests`, `/portal/notifications` | PTL | 내 시설물 · 점검 일정 · 납품 보고서 PDF · 서비스 요청 · 알림 |

- 모든 표: 머리 칸을 누르면 오름차순 ▲ → 내림차순 ▼ → 원래 순서. 위 검색 칸은 모든 칸에서 찾는다.
- 폭 900 px 이상이면 사이드 메뉴, 좁으면 drawer(고객 포털은 NavigationRail / 아래 탭).

## FLD 오프라인 큐 (최소 동작)

1. 온라인일 때 "회차를 기기에 저장" → 회차 · 구역이 로컬(web localStorage · Android SharedPreferences)에 남는다.
2. 도면 위를 누르면 정규화 좌표(u, v ∈ 0~1)로 결함 핀을 만든다. 유형(CRK 등) · 균열폭 `width_mm` · 길이 `length_m` · 면적 `area_m2` · 측정 방법 · 장비 ID · 메모를 넣는다.
3. 1건 = `DefectCreated` + 측정값마다 `DefectMeasured` + 메모 `DefectAttributesSet`. 각 op 에 opId(UUID) · HLC(`wallMs16:counter4:deviceId`) 가 붙는다.
4. "지금 동기화" 또는 30초마다 `POST /fld/sync/push {deviceId, roundId, ops}`. 결과 `ACCEPTED · DUPLICATE · CONFLICT · REJECTED` 로 표시한다. 네트워크 오류면 그대로 대기하고, 다음에 **같은 opId** 로 보낸다(서버가 한 번만 저장).
5. CONFLICT 는 "현장조사 (관리)" 화면에서 PM 이 해결한다.

## 실행 · 빌드

```bash
export PATH=$HOME/dev_sdk/flutter/bin:$PATH
export PUB_CACHE=$HOME/dev_sdk/pub-cache GRADLE_USER_HOME=$HOME/dev_sdk/gradle   # 루트 디스크 대신 ~/dev_sdk
export ANDROID_HOME=$HOME/dev_sdk/android ANDROID_SDK_ROOT=$HOME/dev_sdk/android
cd apps/erp_flutter
flutter pub get
flutter test                                   # 66개(live 5개는 건너뜀)
ERP_LIVE_BASE=http://127.0.0.1:8081 flutter test test/live_server_test.dart   # dev 서버 연동
nice -n 15 systemd-run --user --scope -q -p MemoryMax=5G flutter build web --release
nice -n 15 systemd-run --user --scope -q -p MemoryMax=5G flutter build apk --release   # debug 키 서명
```

dev 서버와 함께 보기(같은 origin):

```bash
# 저장소 루트
~/atom-erp-kt/kgradle.sh :apps:erp-server:devServerArgs
ATOM_DEV_PORT=8081 java @apps/erp-server/build/dev-server.args      # 127.0.0.1:8081, 합성 시드
python3 apps/erp_flutter/tool/serve_web.py --port 8790 --backend http://127.0.0.1:8081
# 브라우저: http://127.0.0.1:8790/projects
```

## 실제 서버 확인 (2026-11-29, dev 서버 127.0.0.1:8091 · 합성 시드)

- Flutter web(`build/web`)을 `tool/serve_web.py` 로 같은 origin 에 두고 headless Chrome 으로 `/projects` · `/inbox` 를 열었다. `GET /api/v1/core/projects` · `/core/clients` · 내 할 일 출처 6개가 모두 200 이었다. 프로젝트 5건, EXEC 의 할 일 6건이 화면에 나왔다.
- `test/live_server_test.dart`: 모듈 목록 GET 19개 중 16개 200, 3개는 403(점검 도래는 ADMIN 권한 밖 · 보고서 · 회차는 PM 이 투입되지 않은 프로젝트 — 서버 권한 · 범위 검사가 맞게 동작). 고객 포털은 고객사 ID 조회 뒤 시설물 3건.
- FLD 오프라인 큐 → `POST /fld/sync/push`: 결함 1건(op 4개) 모두 ACCEPTED, 같은 opId 로 다시 보내면 모두 DUPLICATE(서버가 한 번만 저장).

## 서버 API 에 부족한 것 (Flutter 쪽에서 본 것)

1. **CORS 없음** — web 을 다른 origin 에서 띄우면 호출이 막힌다. 서버가 `build/web` 을 같이 서빙(+ SPA fallback)하거나 배포 쪽 rewrite 가 필요하다.
2. ~~도면 시트 그림 API 없음~~ → 2026-12-03 FAC 에 추가(아래 "FLD 사진 · pull · 도면"). 도면 타일은 FAC 담당(2026-11-29 결정).
3. **dev 고객사 ID 조회** — 고객 사용자의 `X-Client-Org-Id` 를 이름으로 찾으려고 경영지원 헤더로 `/core/clients` 를 부른다(erp-web 과 같은 dev 전용 우회). dev 시드가 고정 ID 를 주면 없앨 수 있다.

## 남은 문제

- 음성 메모(VoiceMemoAttached)는 아직 없다. 사진(tus)과 pull 은 2026-12-03 에 붙였다.
- Android: 파일 저장(HWPX · DXF · PDF)은 아직 없다(받은 크기만 알림). OIDC 로그인은 실제 Keycloak 으로 기기 확인 전. 명세서 업로드도 web 에서만 된다.
- 도면은 단일 이미지 모드다(PNG · JPEG 20 MB · 한 변 16384 px 이하). 아주 큰 도면은 타일러(FAC P4-8 다음 단계)가 필요하다.
- Android 실제 기기에서 카메라 촬영은 아직 손으로 확인하지 않았다(에뮬레이터 · web 파일 선택 · 시험 대역으로만 확인).
- 표는 Material `DataTable` 이다. 수천 행이면 느려질 수 있다(지금 목록 크기 ≤ 500).
- ~~한글 글꼴을 인터넷에서 받음~~ → 2026-12-03 앱에 내장(아래 "한글 글꼴"). 글꼴에 없는 기호(이모지 등)만 web 이 대체 글꼴을 찾을 수 있다.

## FLD 사진 · pull · 도면 (2026-12-03)

### 배경
- 현장 앱은 결함 핀과 측정값만 보낼 수 있었다. 사진 · 다른 기기 변경 · 실제 도면이 없었다.
- 서버에는 tus 이어 올리기(`/fld/uploads`)와 pull(`/fld/sync/pull`, change token)이 이미 있었다. 도면 그림 API 는 없었다.

### 현황
| 항목 | 구현 |
|---|---|
| 사진 | 결함 표의 카메라 · 갤러리 버튼(`image_picker`, Android + web). 원본을 그대로 기기에 저장(`BlobStore`: Android 앱 지원 폴더 · web IndexedDB) → `PhotoAttached` op(결함 연결) + 업로드 대기열 |
| 업로드 | push 가 `PhotoAttached` 를 반영한 뒤 `POST /fld/uploads` → `PATCH` 청크(1 MiB, 서버 `Fld-Max-Chunk-Bytes` 보다 크지 않게, `Upload-Checksum: sha256 …`). 끊기면 offset 을 저장하고 다음 동기화가 `HEAD` 의 `Upload-Offset` 부터 이어 보낸다. 409 offset 불일치는 서버 `currentOffset` 으로 맞춘다 |
| 거부 | 서버 해시 불일치(FLD-409-004) · 형식 오류 → REJECTED. pull 의 `reuploadRequests` 가 오면 다시 대기로(원본이 기기에 있을 때) |
| pull | "지금 동기화" = push → 사진 → 기기에 저장된 회차마다 pull(`changeToken` 커서, `hasMore` 면 이어서). 다음 push 의 `clientLastPulledSeq` = 받은 seq |
| 결함 상태 | 서버 `DefectState` 와 같은 규칙: 필드마다 HLC 가 큰 값이 이김(LWW) · 삭제 우선 · 생성 정보 1회. 들어오는 이벤트는 서버가 이미 받아들인 것뿐이라 도착 순서와 상관없이 서버 정본과 같다 |
| 도면 | 회차 저장 때 구역 `sheet` 의 그림(`GET /api/v1/fac/drawings/{sheetId}/image`)을 기기에 저장 → 격자 대신 실제 도면. 두 손가락 · 휠 확대(최대 8배) · 끌어 이동 · 확대 버튼. 핀 좌표는 그림 기준 0~1, DefectCreated 에 `sheetId` · `sheetVersion` 을 같이 남긴다 |
| 핀 색 | 주황 = 전송 대기 · 초록 = 서버 반영(이 기기) · 파랑 = 다른 기기 · 노랑 = 충돌 · 빨강 = 거부 |
| 설정 화면 | `/fld/setup` 에 "회차 건물의 도면 시트" 표 · "도면 올리기"(PNG · JPEG) · 구역 추가 때 도면 시트 선택 |

### 용어 정리
| 용어 | 쉬운 뜻 | 어떻게 읽나 |
|---|---|---|
| tus | 끊겨도 이어 올리는 업로드 규약(offset 기준) | 터스 |
| offset | 서버가 지금까지 받은 바이트 수 | 오프셋 |
| change token | pull 이 다음에 어디서부터 받을지 알려 주는 불투명 커서 | 체인지 토큰 |
| LWW | Last Writer Wins. HLC 가 더 큰(늦은) 값이 이김 | 엘더블유더블유 |
| BlobStore | 사진 · 도면 같은 큰 바이트를 기기에 두는 저장소 | 블롭 스토어 |
| IndexedDB | 브라우저 안의 큰 데이터 저장소 | 인덱스드 디비 |

### 한글 글꼴
- `assets/fonts/NotoSansKR-Regular.otf`(400) · `NotoSansKR-Bold.otf`(700) — Noto Sans KR(SubsetOTF/KR, notofonts/noto-cjk).
- 2026-12-03 사용자 결정으로 subset 을 만들었다: 합계 9.4 MB → 1.05 MB(글리프 3,607개).
  - 남긴 글자: KS X 1001 완성형 한글 2,350자 · 앱/서버 메시지/시드에 쓰인 한글(모두 2,350자 안) · ASCII · Latin-1 · 문장부호 · 화살표 · 도형 · 원문자 · 한글 호환 자모 · 전각 기호.
  - 빠진 글자: 2,350자 밖 한글(예: '똠'). 사용자 데이터에 나오면 web 은 대체 글꼴을, Android 는 기기 글꼴을 쓴다.
  - 다시 만들기: `~/venvs/optiq/bin/python -I -m fontTools.subset <원본.otf> --text-file=<글자목록> --unicodes=<범위> --layout-features='*' --name-IDs='*'` (범위는 커밋 9d35b05 이후 메시지 참고).
  - 라이선스 OFL 1.1 그대로(`OFL.txt`). 글꼴 이름에 Reserved Font Name('Source')이 없어 수정판도 이름 "Noto Sans KR" 을 쓸 수 있다.
- 라이선스: **SIL Open Font License 1.1 — `apps/erp_flutter/assets/fonts/OFL.txt`**. 앱 라이선스 화면에도 등록(`lib/app/fonts.dart`).
- theme `fontFamily: 'NotoSansKR'`(`lib/app/theme.dart`). 그래서 web 은 한글을 그리려고 fonts.gstatic.com 을 부르지 않는다.

### 결론
- 사진 · pull · 도면을 붙여 현장 앱의 오프라인 흐름(기록 → 사진 → 전송 → 받기)이 한 바퀴 돈다.
- 한 줄 요약: **사진은 끊겨도 이어 올리고, 다른 기기 변경은 서버 규칙 그대로 받아 오며, 핀은 실제 도면 위에 찍는다.**
