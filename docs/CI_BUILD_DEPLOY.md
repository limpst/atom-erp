# CI · 빌드 · 화면 서빙 (묶음 D, 2026-12-03)

## 배경
- 지금까지 시험은 개발 PC 에서만 돌렸다. push · PR 마다 같은 시험을 자동으로 돌릴 곳이 없었다.
- Render 데모 이미지(`deploy/render/Dockerfile`)는 이 PC 에 docker 가 없어 한 번도 빌드되지 않았다.
- 서버에 CORS 가 없다. 그래서 Flutter web 은 서버와 같은 주소(same origin)에서 나와야 한다.
- Android 앱은 dev 헤더 인증만 됐다. 운영 서버는 Keycloak 토큰만 받는다.

## 현황
| 항목 | 상태 |
|---|---|
| GitHub Actions `.github/workflows/ci.yml` | 작성 · YAML 검사 끝. GitHub 에 올리는 것은 조정자 push 때 |
| 서버의 Flutter web 서빙 | 끝. 시험 6개(MockMvc) 통과 |
| Dockerfile 수정 | 끝. 로컬 docker 없음 → CI 첫 실행에서 처음 빌드된다 |
| Android OIDC | 끝. unit test 13개 통과. 실제 Keycloak 로그인은 기기에서 아직 안 해 봄 |

## 용어 정리
| 용어 | 쉬운 뜻 | 어떻게 읽나 |
|---|---|---|
| CI | Continuous Integration. push 마다 자동으로 빌드 · 시험 | 씨아이 |
| job | CI 안에서 따로 도는 작업 묶음 | 잡 |
| same origin | 화면과 API 가 같은 주소(scheme · host · port) | 세임 오리진 |
| SPA fallback | 모르는 화면 경로에 index.html 을 돌려주는 것 | 에스피에이 폴백 |
| security filter chain | 요청마다 인증 · 권한을 검사하는 Spring Security 단계 묶음 | 시큐리티 필터 체인 |
| custom scheme redirect | `com.atomeng.erp:/…` 처럼 앱 이름으로 로그인 결과를 앱에 돌려받는 주소 | 커스텀 스킴 리다이렉트 |
| refresh token | access token 이 끝나기 전에 새 것을 받는 데 쓰는 토큰 | 리프레시 토큰 |
| BuildKit | docker 빌드 엔진. `Dockerfile.dockerignore` 를 읽는다 | 빌드킷 |

## 결론
1. **CI job 4개**(모두 비밀값 없음):
   - `gradle`: JDK 21 · `./gradlew test` 전체(현재 966 + 이번 추가). 내장 PostgreSQL(zonky)은 runner 사용자(non-root)로 돈다. 바이너리가 요구하는 `libxml2.so.2` · `libz.so.1` 을 먼저 확인한다.
   - `flutter`: Flutter 3.50.1 고정 · `flutter pub get --enforce-lockfile` · `flutter analyze --no-fatal-infos`(경고 · 오류는 실패) · `flutter test`.
   - `erp-web`: Node 24 · `npm ci` · `npm test`(vitest).
   - `docker`: 이미지 빌드(push 없음) → `caddy validate` → 컨테이너 기동 → `/healthz` 200 · basic auth 401/200 · 화면 · API 확인.
2. **서버가 Flutter web 을 직접 서빙한다**(선택):
   - 만들기: `flutter build web --release` → `./gradlew :apps:erp-server:jar -PflutterWeb=apps/erp_flutter/build/web`. Gradle 은 flutter 를 부르지 않는다.
   - jar 안에 `static/index.html` 이 있으면 켜진다. 일반 빌드 · 시험에는 없으므로 꺼져 있다. `atom.web.spa.enabled` 로 강제, `atom.web.spa.location` 으로 위치를 바꿀 수 있다.
   - GET · HEAD 이고 `/api` · `/actuator` · `/v3/api-docs` · `/error` 밖인 요청만 인증 없이 통과한다. API 는 그대로 401.
   - 운영 가드(CMN-04 · CMN-06 · CMN-13) 코드는 바꾸지 않았다.
3. **Dockerfile 에서 고친 것**(빌드 전에 깨질 곳):
   - `ghcr.io/cirruslabs/flutter:3.50.1` 태그가 없다(ghcr 최신 3.44.0, 2026-12-03 확인) → 공식 Flutter 3.50.1 tarball 을 sha256 고정으로 받는다.
   - 실행 이미지에 `libxml2` 가 없다 → zonky postgres 가 시작하지 못한다. 설치하고 베이스를 `-noble` 로 고정했다.
   - Caddyfile: named matcher `@api` 를 사이트 블록 위로 옮겼다. `basic_auth`(Caddy 2.8+) 문법은 맞다.
   - build context 제외 목록 `deploy/render/Dockerfile.dockerignore` 를 더했다.
   - demo-dist init script 는 Gradle 9.7.1 에서 돌려 봤다. 결과 classpath 로 DevServer 를 띄워 health 200 · 합성 시드 · `/api/v1/core/projects` 200 을 확인했다.
4. **Android OIDC**: Keycloak `field-app`(공개 PKCE) · redirect `com.atomeng.erp:/oauth2redirect` · 토큰 `flutter_secure_storage` · 만료 30초 전 refresh. 빌드: `flutter build apk --dart-define=ERP_AUTH_MODE=oidc --dart-define=ERP_OIDC_AUTHORITY=https://<keycloak>/realms/atom-internal --dart-define=ERP_API_BASE=https://<erp>`.

## 근거
- 시험: `:common:common-identity:test`(StaticWebPathsTest 4) · `:apps:erp-server:test --tests 'com.atomeng.erp.SpaWeb*'`(6) · `SecurityOidcModeTest` · `KeycloakRealmExportTest` · `ModularityTests` · `ArchitectureRulesTest` · `PermissionScopeDeclarationTest` · `PermissionFailClosedTest` 통과.
- Flutter: `flutter test` 77 통과 · 5 건너뜀, `flutter analyze` 경고 0.
- zonky 바이너리 의존: `readelf -d bin/postgres` NEEDED 에 `libxml2.so.2` · `libz.so.1` 이 있고 번들 `lib/` 에는 없다.

## 남은 일 · 사람 결정
- CI 첫 실행 결과 확인(docker job 은 처음 빌드). 실패하면 job 로그의 컨테이너 로그를 본다.
- 운영 Keycloak 에 `com.atomeng.erp:/oauth2redirect` 추가 — 사람 결정.
- Render 가 BuildKit 으로 빌드하는지(`Dockerfile.dockerignore` 적용) 첫 배포 로그로 확인.
- 실제 기기에서 Android OIDC 로그인 1회 확인(dev Keycloak `http://10.0.2.2:8180`).

## 한 줄 요약
push 마다 서버 · Flutter · erp-web 시험과 데모 이미지 빌드를 돌리고, 서버는 Flutter web 을 같은 주소로 서빙할 수 있으며, Android 도 Keycloak 으로 로그인한다.
