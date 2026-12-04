# Keycloak realm 설정 — 배포 전 확인표

## 쉬운 말 한 장 요약

- 로그인 서버(Keycloak)가 주는 **출입증(토큰)** 안에는 "이 사람은 어느 고객사 사람인가(`cid`)" 같은 정보가 들어 있습니다.
- 이 값을 **사용자 본인이 고칠 수 있으면**, 다른 회사 사람인 척할 수 있습니다. 그래서 **관리자만 고칠 수 있게** 설정해야 합니다.
- 출입증에는 "이 출입증은 ERP 용"이라는 표시(`aud = atom-erp-api`)가 붙습니다. ERP 서버는 이 표시가 없는 출입증을 받지 않습니다.
- 이 폴더의 파일에는 **진짜 비밀번호 · 비밀값이 없습니다.** `${…}` 자리표시자만 있고, 배포할 때 채웁니다.

## 1. 토큰 audience (보안 검토 CMN-06)

| 항목 | 값 |
|---|---|
| realm 매퍼 | 기본 client scope `atom-claims`(직원) · `atom-portal-claims`(포털)에 `erp-api-audience`(`oidc-audience-mapper`, `included.custom.audience = atom-erp-api`) |
| ERP 설정 | `atom.security.audiences` (환경변수 `ATOM_SECURITY_AUDIENCES`, 기본 `atom-erp-api`) |
| 동작 | JWT `aud` 에 허용 audience 가 하나도 없으면 401. OIDC 모드에서 목록이 비어 있으면 **기동 실패** |
| 시험 | `KeycloakRealmExportTest.audienceMapper` · `ProductionGuardsAndAudienceTest` |

audience 이름을 바꾸면 realm 매퍼와 `ATOM_SECURITY_AUDIENCES` 를 **함께** 바꿉니다.

## 2. 포털 `cid` 클레임 — 반드시 관리자 전용 속성 (보안 검토 CMN-06)

`atom-portal-claims` 의 `client_org_id` 매퍼는 사용자 속성 **`client_id`** 를 토큰 클레임 **`cid`**(고객사 `core.client.id`)로 넣습니다.
ERP 포털은 이 `cid` 하나로 고객사 데이터(RLS)를 나눕니다. 따라서:

1. **User Profile(선언형 사용자 프로필)** 에서 `client_id` 속성을 다음처럼 둡니다.
   - `permissions.view = ["admin"]`, `permissions.edit = ["admin"]` — 사용자 본인(`user`)은 보기 · 고치기 모두 불가
   - 계정 콘솔 · 등록 화면에 표시하지 않음(`annotations` 없음, `required` 없음)
2. `unmanagedAttributePolicy` 는 `ENABLED` 로 두지 않습니다(정의되지 않은 속성을 사용자가 만들 수 없게). `ADMIN_EDIT` 또는 미설정.
3. 자가 등록(`registrationAllowed`)은 `false` 유지 — 고객 계정은 관리자가 만들고 `client_id` 를 넣습니다.
4. 배포 후 확인: 고객 계정으로 계정 콘솔(`/realms/atom-portal/account`)에 들어가 `client_id` 가 **보이지도 바뀌지도 않는지** 봅니다.
   관리 REST(`PUT /admin/realms/atom-portal/users/{id}`)는 realm 관리자 토큰으로만 바뀌는지 확인합니다.

직원 realm 의 `eid`(`employee_id` 속성)도 같은 규칙(관리자 전용)을 적용합니다.

> realm export 에 User Profile 구성을 넣지 않은 이유: Keycloak 버전마다 형식(`components` → `UserProfileProvider` 의
> `kc.user.profile.config`)이 달라, 운영 버전에서 관리 콘솔로 설정 후 export 하는 것이 안전합니다. 설정 후 이 저장소의 export 를
> 갱신하면 `KeycloakRealmExportTest` 가 클레임 규약(roles · eid / roles · cid)을 계속 검사합니다.

## 3. 그 밖의 배포 확인

- 클라이언트 비밀값은 `${…}` 자리표시자 — import 할 때 실제 값으로 치환(저장소에 커밋 금지).
- `redirectUris` 의 `http://localhost:*` 는 개발용입니다. 운영 realm 에서는 지웁니다(보안 검토 CMN-06 후속).
- ERP 를 `prod`/`production` 프로필로 띄우면 `atom.security.enabled=false`(헤더 인증)와 임시 폴더 증거 저장소는 **기동 거부**됩니다(CMN-04 · CMN-07).

## 4. Android 앱 OIDC redirect (2026-12-03 추가)

- Flutter 앱(`apps/erp_flutter`) Android 판은 공개 PKCE 클라이언트 **`field-app`** 으로 로그인한다(scope `openid profile offline_access`).
- redirect URI **`com.atomeng.erp:/oauth2redirect`** 를 `field-app` 의 `redirectUris` 에 **추가만** 했다. 기존 `kr.atom.field:/oauth2redirect` 는 그대로 둔다.
- 앱 쪽 같은 값: `android/app/build.gradle.kts` 의 `appAuthRedirectScheme = com.atomeng.erp`, `lib/auth/oidc_native.dart` 의 `kOidcNativeRedirect`.
- 토큰은 기기의 `flutter_secure_storage`(Android Keystore 암호화)에 둔다. 만료 30초 전에 refresh token 으로 갱신한다. 로그아웃은 기기 토큰 삭제 + `/protocol/openid-connect/logout`(refresh token).
- `field-app` 은 `atom.idempotency.required-clients` 에 있어 POST 에 Idempotency-Key 가 필수다. Flutter `ApiClient` 는 모든 POST 에 키를 붙인다.
- **운영 Keycloak 반영은 사람 결정이다.** 이 저장소 export 만 바꿨다. 운영 realm 에 넣을 때 관리 콘솔 › Clients › field-app › Valid redirect URIs 에 같은 값을 더한다.

## 5. dev Keycloak 으로 Android OIDC 점검 — dev 전용 (2026-12-04)

운영 절차가 아니다. 로컬 PC 에서 Android 앱(`field-app`) 로그인 · API · refresh · 로그아웃을 실제로 돌려 보는 절차다.
결과는 `docs/ANDROID_E2E_CHECK_20261204.md` "OIDC 점검" 절.

### 5-1. 내려받기 · 검증

- 출처: Keycloak 공식 GitHub releases 만 쓴다. 다른 미러 · docker 이미지는 쓰지 않는다.
- 판: 26.x 최신 안정판 **26.8.2** (2026-11-05 게시) `keycloak-26.8.2.tar.gz` (173,550,645 B).
- 검증: releases 의 `keycloak-26.8.2.tar.gz.sha1` 과 GitHub asset digest(sha256) 두 값이 모두 맞아야 푼다.

| 값 | 기대값 |
|---|---|
| sha1 | `7918de2786c7db466152128bea350becbd40a58f` |
| sha256 | `dd124787283918bc597628887168333465ee2a811a389e0003569e52be7e487f` |

- 위치: `~/dev_sdk/keycloak/keycloak-26.8.2` (저장소 밖, 3TB 디스크). JDK 21 로 돈다. docker 불필요.

### 5-2. dev 전용 값 — 저장소에 넣지 않는다

- `~/dev_sdk/keycloak/DEV_USER.txt` (권한 600) 한 파일에만 둔다. 관리자 계정 · 합성 사용자 비밀번호 · realm export 의
  `${ERP_SERVER_SECRET}` · `${AI_SERVICE_SECRET}` 자리표시자 값. 모두 이 PC 에서 임의로 만든 **dev 전용** 값이다.
- 합성 사용자 1명: `dev-eng` = "합성 정참여", realm 역할 `ENG` · `EMPLOYEE`, 속성 `employee_id = 00000000-0000-7000-8000-000000000005`
  (dev 시드 직원 5번과 같은 ID — 프로젝트 범위 권한이 그대로 맞는다). 실존 인물 아님.
- `employee_id` 는 User Profile 에 **관리자만 보기 · 고치기** 속성으로 넣었다(§2 규칙과 같음).
- 보조 스크립트: `~/dev_sdk/keycloak/scripts/` (`kc_prepare.sh` 값 만들기 · `kc_start.sh` 기동 · `kc_setup_user.sh` 사용자 ·
  `kc_add_builtin_scopes.sh` 아래 보정 · `kc_events.sh` 이벤트 보기 · `stop_ae.sh` 포트로 끄기).

### 5-3. 띄우기

```bash
# Keycloak (realm import: data/import/atom-internal-realm.json)
cd ~/dev_sdk/keycloak/keycloak-26.8.2
set -a; . ../DEV_USER.txt; set +a
bin/kc.sh start-dev --http-port 8180 --http-host 127.0.0.1 --import-realm

# ERP dev 서버 — OIDC 리소스 서버 모드(local-noauth 아님). issuer = http://localhost:8180/realms/atom-internal
cd apps/erp-server   # devServerArgs 로 build/dev-server.args 를 먼저 만든다
ATOM_DEV_AUTH=oidc ATOM_DEV_PORT=8097 java @build/dev-server.args

# 에뮬레이터: Keycloak 만 adb reverse(앱 · 서버가 같은 issuer 주소를 보게)
adb -s emulator-5554 reverse tcp:8180 tcp:8180
flutter build apk --debug --dart-define=ERP_AUTH_MODE=oidc \
  --dart-define=ERP_API_BASE=http://10.0.2.2:8097 \
  --dart-define=ERP_OIDC_AUTHORITY=http://localhost:8180/realms/atom-internal
```

- **Keycloak 주소를 `10.0.2.2` 가 아니라 `localhost`(adb reverse)로 쓰는 이유**
  1. 토큰의 `iss` 는 앱이 연 주소로 정해진다. 앱이 `10.0.2.2:8180` 으로 열면 `iss = http://10.0.2.2:8180/...` 이다.
     ERP 서버(호스트)는 `iss` 주소에서 공개키를 받아 서명을 검사하는데, 호스트에서는 `10.0.2.2` 에 닿지 않는다. 그래서 401.
  2. Keycloak 로그인 쿠키는 `Secure` 다. Chrome 은 `http://localhost` 만 안전한 곳으로 보고, `http://10.0.2.2` 에서는
     쿠키를 버려 "cookie not found" 가 된다.
- ERP API 는 그대로 `http://10.0.2.2:8097` 이다(issuer 와 무관).
- `ATOM_DEV_AUTH=oidc` 일 때 dev 서버는 `atom.security.enabled=true` 로 뜬다. 토큰 없는 요청 · `X-Actor-Id` 헤더 요청은 401.
  합성 시드만 기동마다 새로 만든 임의 키(`X-Dev-Seed-Key`, 이 JVM 안에만 있음)로 헤더 인증을 쓴다(`DevSeedAuth`, 시험 소스셋).
  FCD 카드 토큰 HMAC 키도 기동마다 임의 값(OIDC 모드에서는 개발용 기본 키를 거부하기 때문).

### 5-4. 이 dev Keycloak 에만 한 보정 — 저장소 export 는 그대로

| 보정 | 이유 |
|---|---|
| client scope `profile` · `basic` 만들고 `field-app` 기본 scope 로 붙임 | export 의 `clientScopes` 에 `atom-claims` 만 있어 import 때 Keycloak 기본 scope 가 생기지 않는다. 앱이 요청하는 `openid profile offline_access` 가 **`invalid_scope`** 로 거절되고, access token 에 `sub` 가 없다(Keycloak 25+ 는 `basic` scope 가 `sub` 를 넣는다) |
| `field-app` access token 수명 120초 | refresh(만료 30초 전)를 몇 분 안에 보려고. 저장소 값(realm 600초)은 그대로 |
| 사용자 이벤트 켬(LOGIN · CODE_TO_TOKEN · REFRESH_TOKEN · LOGOUT) | 로그인 · refresh · 로그아웃을 서버 쪽에서 확인하려고 |

- `profile` · `basic` 누락은 **realm export 결함**이다. 운영 realm 은 기본 scope 가 있는 상태에서 import 했을 수 있으나,
  빈 Keycloak 에 이 export 만 올리면 Android 로그인이 바로 실패한다. export 에 넣을지는 사람 결정(§5-6).

### 5-5. 끄기

- Keycloak(8180) · dev 서버(8097)는 포트로 찾아 스크립트로 끈다: `~/dev_sdk/keycloak/scripts/stop_ae.sh 8097 8180`.
- `adb -s emulator-5554 reverse --remove tcp:8180`. 다른 세션 에뮬레이터는 끄지 않는다.

### 5-6. 사람 결정

1. realm export 에 Keycloak 기본 client scope(`profile` · `basic` · `email` · `roles` · `web-origins` · `acr`)를 넣을지.
2. Android `MainActivity` 의 `android:taskAffinity=""` 를 뺄지 — 있으면 로그인 성공 뒤 앱이 응답을 받지 못한다
   (AppAuth "No stored state"). 자세한 내용은 점검 문서 결함 K.
