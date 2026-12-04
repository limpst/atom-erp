# 보안 점검 — 의존성 취약점 · 권한 우회 전수 시험 · 비밀값 스캔 (2026-12-04, 묶음 AD)

- 대상: `feat/kotlin-flutter` @ `bcff4e4` + 이 묶음 commit.
- 방법: 도구 출력과 시험 결과만 적는다. 추측은 "확인 필요" 로 표시한다.
- 앞선 검토: `docs/SECURITY_REVIEW_2026-10-19.md`(코드 정독 90건). 이번 점검은 그 뒤에 들어온 코드까지 기계로 다시 훑는다.

## 1. 배경
- ERP 는 고객 · 직원 · 카드 거래 같은 민감한 자료를 다룬다. 권한이 한 곳만 새도 다른 회사 자료가 보인다.
- 2026-10-19 검토 뒤 엔드포인트가 443개로 늘었다. 사람이 하나씩 읽는 방식으로는 새 엔드포인트를 놓친다.
- 그래서 세 가지를 자동으로 돌게 만든다.
  1. 의존성(라이브러리)의 알려진 취약점 목록.
  2. 모든 엔드포인트의 권한 우회 시험.
  3. 저장소 안 비밀값(키 · 토큰 · 비밀번호) 스캔.
- 전제: 합성 데이터만 쓴다. 새 스캐너를 로컬에 내려받아 실행하지 않는다. 외부 API 는 공개 취약점 DB 질의(OSV · npm 레지스트리)만 쓴다. 보내는 값은 패키지 이름 · 판뿐이다.

## 2. 현황
| 항목 | 상태 | 남은 일 |
|---|---|---|
| 의존성 취약점 목록 | 끝. 서버 Maven 111개 · Flutter pub 92개 · erp-web npm 22개(운영 의존)를 질의 | 판 올리기는 사람 결정(§5-1) |
| CI 의존성 검사 | 추가. `dependency-submission`(Gradle 그래프 제출) · `dependency-review`(PR, high 이상 실패) · erp-web `npm audit` 경고 | 저장소 설정에서 Dependabot 경보 켜기(사람) |
| 권한 우회 전수 시험 | 추가. `EndpointAuthorizationSweepTest` 통과. 우회 결함 0건 → 고친 컨트롤러 없음 | 합성 입력으로 확인 못 한 63개(§5-2 표 C 의 "입력 거절") |
| 비밀값 스캔 | 추가. `tools/secret_scan.py` + CI job. 위반 0건(허용 값 4개 · 10곳) | 없음 |
| 보안 업그레이드(묶음 AF) | 끝. 취약점 26 → 5건, HIGH 0 · Dependabot 설정 · Spring 6.2 CRITICAL 2건 위험 수용(§7) | Dependabot 경보 켜기(관리자) · 2027-01-04 재검토 |

## 3. 용어 정리
| 용어 | 쉬운 뜻 | 어떻게 읽나 |
|---|---|---|
| CVE · GHSA | 공개된 취약점 번호(CVE = 국제 번호, GHSA = GitHub 권고 번호) | 표의 "취약점" 칸. 같은 결함에 둘 다 붙기도 한다 |
| OSV | 오픈소스 취약점 DB(osv.dev). 패키지 · 판을 주면 알려진 취약점을 돌려준다 | `tools/dep_vuln_inventory.py` 가 질의한다 |
| 심각도(severity) | 권고가 매긴 위험 등급. CRITICAL > HIGH > MODERATE > LOW | 우리 코드가 그 기능을 쓰는지와 따로 본다(§5-1 "우리가 쓰는 경로") |
| dependency-review | PR 이 새로 들이는 의존성만 GitHub 권고 DB 와 대조하는 GitHub action | 이미 있던 취약점은 막지 않는다 |
| dependency graph · Dependabot 경보 | GitHub 가 저장소 의존성 목록을 알고, 새 권고가 나오면 알려 주는 기능 | Gradle 은 그래프를 CI 가 제출해야 한다 |
| 401 · 403 · 404 | 인증 없음 · 권한 없음 · 대상 없음(또는 숨김) | 권한 우회가 없으면 이 셋 중 하나가 나와야 한다 |
| scope(범위) ALL · PROJECT · CLIENT · SELF | 권한이 닿는 범위: 전체 · 투입 프로젝트 · 자기 고객사 · 본인 | `core.role_permission.scope` |
| scopeCheckedInService | aspect 는 역할만 보고, 행 범위는 서비스가 검사한다는 표식 | 이런 엔드포인트는 서비스 코드가 범위 검사를 한다 |
| 바인딩(binding) | 요청 본문 · 파라미터를 메서드 인자로 바꾸고 검증하는 단계 | aspect 보다 먼저 돈다. 그래서 400 · 422 가 403 보다 먼저 날 수 있다 |
| 지문(fingerprint) | sha256(규칙 + 값) 앞 16자 | 허용 목록에 값 대신 지문을 적는다 |

## 4. 결론
1. **권한 우회 결함은 0건이다.** 443개 엔드포인트 모두 토큰 없이 401 이다. 권한 없는 역할은 427개 모두 403 이다. 범위 밖 주체는 202개 중 139개가 403 · 404 또는 호출자 범위 목록(검토함)이다. 그래서 이번에 고친 컨트롤러는 없다.
2. **서버 의존성에 알려진 취약점이 24건 있다.** CRITICAL 7 · HIGH 7 · MODERATE 10 이다. 대부분은 우리가 쓰지 않는 기능이다(Tomcat DIGEST · FORM 인증, XsltView, SSE). 바로 손볼 것은 Jackson(JSON 입력 DoS)과 Tomcat 이다. Spring Boot 패치 판 올리기로 대부분 풀린다. 빌드 파일 변경이라 사람 결정이 필요하다.
3. **erp-web 에 HIGH 2건(react-router 7.18.4)이 있다.** 둘 다 SSR · 데이터 모드 기능이다. 우리는 `BrowserRouter` 선언형 라우팅만 써서 경로가 없다. 그래도 7.18.5 이상으로 올리기를 권한다.
4. **Flutter pub 92개는 알려진 취약점 0건이다.** `flutter pub outdated` 의 권고 표시(advisory)도 0건이다.
5. **비밀값은 0건이다.** 걸린 4개 값은 모두 공개 문서 예시 · 합성 시험 값 · 개발 기본값이다. 허용 목록에 이유와 함께 적었다.

## 5. 근거

### 5-1. 의존성 알려진 취약점 (2026-12-04 질의)
- 명령: `./gradlew :apps:erp-server:dependencies --configuration runtimeClasspath > rt.txt` →
  `python3 tools/dep_vuln_inventory.py --gradle rt.txt --pub apps/erp_flutter/pubspec.lock --npm apps/erp-web/package-lock.json`.
- 범위: 서버 운영 classpath(시험 · 빌드 도구 제외), Flutter pubspec.lock 전체(hosted), erp-web 운영 의존(dev 제외 — `npm audit --omit=dev` 와 같은 범위).
- 교차 확인: erp-web 결과는 `npm audit --omit=dev` 와 같다(high 2 · 나머지 0). Flutter 는 `flutter pub outdated` 의 권고 표시 0건과 같다.

| 생태계 | 패키지 · 쓰는 판 | 취약점 | 심각도 | 고친 판 | 우리가 쓰는 경로 |
|---|---|---|---|---|---|
| Maven | `org.apache.tomcat.embed:tomcat-embed-core` 10.1.55 | GHSA-9xv2-5v5q-p794 (CVE-2026-65905) DIGEST 인증 재전송 우회 | CRITICAL | 10.1.58 | 쓰지 않음 — 인증은 Spring Security Bearer(JWT) · stateless, Tomcat authenticator 없음 |
| Maven | 같은 패키지 | GHSA-h3x4-894j-xpx5 (CVE-2026-68525) FORM 인증 권한 오류 | CRITICAL | 10.1.58 | 쓰지 않음(FORM 로그인 없음) |
| Maven | 같은 패키지 | GHSA-f525-44xv-f2qj (CVE-2026-65637) HTTP/2 SNI 검증 우회 | CRITICAL | 10.1.59 | 낮음 — 설정에 `http2` 없음(기본 꺼짐). TLS 는 앞단(Caddy · 프록시)이 끝낸다 |
| Maven | 같은 패키지 | GHSA-gcx9-497g-6cp6 (CVE-2026-65182) 접근 제어 오류 | CRITICAL | 10.1.58 | 확인 필요 — 권고 요약만으로 경로를 판정 못 함. 패치 권장 |
| Maven | 같은 패키지 | GHSA-mqg3-r7h5-24x4 (CVE-2026-55276) 제어 흐름 오류 | CRITICAL | 10.1.56 | 확인 필요. 패치 권장 |
| Maven | 같은 패키지 | GHSA-h792-v28v-ppgr (CVE-2026-53404) rewrite valve | HIGH | 10.1.56 | 쓰지 않음(rewrite valve 없음) |
| Maven | 같은 패키지 | GHSA-5v3h-fjv2-54fg (CVE-2026-55956) 권한 오류 | MODERATE | 10.1.56 | 확인 필요. 패치 권장 |
| Maven | `org.springframework:spring-webmvc` 6.2.19 | GHSA-pc63-qcmh-9cmg (CVE-2026-47884) XsltView 경로 제한 | CRITICAL | 7.0.9(6.2 줄 공개 수정판 없음) | 쓰지 않음(XsltView 없음, JSON API 만) |
| Maven | 같은 패키지 | GHSA-j9f9-w8pj-32f8 (CVE-2026-47890) SSE fragment 렌더링 | CRITICAL | 7.0.9 | 쓰지 않음(`SseEmitter` 없음) |
| Maven | `org.springframework:spring-web` 6.2.19 | GHSA-549f-4rpc-3rw9 (CVE-2026-59281) EscapedErrors XSS | MODERATE | 7.0.9 | 쓰지 않음(서버 템플릿 화면 없음) |
| Maven | `com.fasterxml.jackson.core:jackson-core` 2.21.4 | GHSA-p6pp-m3f8-5c89 (CVE-2026-89407) 숫자 판정 ReDoS | HIGH | 2.21.7 | **씀** — 모든 JSON 요청 본문. 인증 뒤에만 닿지만 DoS 가능 |
| Maven | 같은 패키지 | GHSA-7hhh-6rmp-j9qf (CVE-2026-89425) 오류 토큰 길이 무제한 | HIGH | 2.21.7 | **씀**(UTF-8 입력 파서) |
| Maven | `com.fasterxml.jackson.core:jackson-databind` 2.21.4 | GHSA-cxp5-3px4-pw24 (CVE-2026-91777) forward-reference 2차 시간 | HIGH | 2.21.7 | 씀(일반 역직렬화) — 낮음, Object Id 기능은 안 씀 |
| Maven | 같은 패키지 | GHSA-q4xh-88c3-wmh7 (CVE-2026-68497) Duration 숫자 파싱 DoS | HIGH | 2.21.6 | 확인 필요 — `Duration` 을 요청 본문으로 받는 DTO 가 있는지 |
| Maven | 같은 패키지 | GHSA-wv8q-qhhj-9h54 (CVE-2026-91776) 모르는 type id 보관 | HIGH | 2.21.7 | 쓰지 않음(`@JsonTypeInfo` · default typing 없음) |
| Maven | 같은 패키지 | GHSA-5gvw-p9qm-jgwh · GHSA-mhm7-754m-9p8w `@JsonView` 우회 2건 | MODERATE | 2.21.5 | 쓰지 않음(`@JsonView` 없음) |
| Maven | 같은 패키지 | GHSA-5jmj-h7xm-6q6v (CVE-2026-54515) 대소문자 무시 역직렬화 | MODERATE | 2.21.5 | 확인 필요(`ACCEPT_CASE_INSENSITIVE_PROPERTIES` 설정 여부) |
| Maven | 같은 패키지 | GHSA-gx83-3vf8-gh7j (CVE-2026-83557) PTV 거부 목록 누락 | MODERATE | 2.21.6 | 쓰지 않음(polymorphic typing 없음) |
| Maven | 같은 패키지 | GHSA-vvgp-rfg2-7rr6 (CVE-2026-77310) InetAddress 역직렬화 DNS 조회 | MODERATE | 2.21.5 | 확인 필요(`InetAddress` 형 DTO 여부) |
| Maven | 같은 패키지 | GHSA-wjgm-6hv5-3cvf (CVE-2026-19032) Path 역직렬화 scheme | MODERATE | 2.21.6 | 확인 필요(`Path` 형 DTO 여부) |
| Maven | `org.postgresql:postgresql` 42.7.11 | GHSA-j92g-9f8w-j867 (CVE-2026-54291) channel binding 강등 | HIGH | 42.7.12 | 운영 DB 가 SCRAM channel binding 을 쓸 때만. 설정에 없음 — 운영 연결 문자열 확인 필요 |
| Maven | `org.apache.commons:commons-lang3` 3.17.0 | GHSA-j288-q9x7-2f5v (CVE-2025-48924) 긴 입력 재귀 | MODERATE | 3.18.0 | 간접(POI → commons-compress). 우리 코드는 직접 안 부름 |
| Maven | `org.apache.logging.log4j:log4j-api` 2.24.3 | GHSA-qv9r-c865-cp47 (CVE-2026-49844) MapMessage JSON | MODERATE | 2.25.5 | 쓰지 않음(로그는 logback, log4j-api 는 POI · 다리 모듈만) |
| npm | `react-router` 7.18.4 (`react-router-dom` 7.18.4 직접) | GHSA-2rq8-3rm6-2w8f (CVE-2026-139995) SSR 경로 확장 DoS | HIGH | 7.18.5 | 쓰지 않음(SSR 없음, `BrowserRouter` 선언형) |
| npm | 같은 패키지 | GHSA-qhgm-jj2j-75wj (CVE-2026-139996) turbo-stream prototype pollution | HIGH | 7.18.5 | 쓰지 않음(데이터 로더 · single fetch 없음) |
| Pub | 92개 | 없음 | — | — | — |

- 판정 근거: "쓰지 않음" 은 저장소 전체 grep 결과다(`SseEmitter` · `XsltView` · `EscapedErrors` · `JsonTypeInfo` · `JsonView` · `activateDefaultTyping` · `http2` 0건, erp-web `react-router` import 는 `BrowserRouter` · `Routes` · `Link` 류만).
- 판 올리기는 `gradle/libs.versions.toml`(spring-boot 3.5.16) · `apps/erp-web/package.json` 변경이다. 이 묶음 범위 밖이라 하지 않았다(§6).

### 5-2. 권한 우회 전수 시험 — `EndpointAuthorizationSweepTest`
- 위치: `apps/erp-server/src/test/kotlin/com/atomeng/erp/EndpointAuthorizationSweepTest.kt`.
- 모드: 운영 보안 체인(`atom.security.enabled=true`). 주체는 JWT 변환 결과와 같은 `AtomPrincipal` 을 넣는다. `SecurityOidcModeTest` 와 같은 설정이라 Spring 컨텍스트를 같이 쓴다.
- 엔드포인트: `RequestMappingHandlerMapping` 에서 자동 수집한다. 새 엔드포인트도 다음 실행부터 자동 포함이다. 시험 프로브(`support` 패키지) · Spring 기본 오류 처리기는 뺀다.
- 기존 시험과의 관계: `PermissionScopeDeclarationTest` 는 선언만 본다. `PermissionFailClosedTest` 는 프로브로 aspect 동작을 본다. 이번 시험은 **실제 엔드포인트를 HTTP 로 부르는 빈 곳**을 채운다.

| 단계 | 무엇을 | 결과(엔드포인트 수) |
|---|---|---|
| A 토큰 없음 | 모든 /api 엔드포인트 → 401 기대 | 443 / 443 = 401 |
| B 권한 없는 역할 | 그 권한이 없는 첫 역할(LABELER → EMPLOYEE → … 순, 포털 경로는 CUSTOMER) → 403 기대 | HTTP 403: 279 · 바인딩이 먼저 400 · 415 · 422 → controller proxy 직접 호출로 aspect 403(CORE-403-001) 확인: 148 · 표본 역할 없음(모든 역할이 가진 권한): 16 |
| C 범위 밖 | 그 권한을 PROJECT · CLIENT · SELF 로 가진 역할. 투입 안 된 직원 · 다른 실제 고객사. 프로젝트 id 자리 = 실제로 있는 남의 프로젝트, 그 밖 id = 없는 id → 403 · 404 기대 | 403 · 404: 112 · 직접 호출로 403(CORE-403-002): 7 · 2xx 이지만 호출자 범위로 거르는 목록(검토 목록 20개): 20 · 합성 입력이 거절되어 확인 못 함(서비스 검사 엔드포인트): 63 |
| D @RequirePermission 누락 | /api 엔드포인트 중 선언 없는 것 | 0 |

- C 의 2xx 20개는 시험 안 `OUTSIDER_2XX_REVIEWED` 에 이유와 같이 적었다. 예: 포털 목록은 RLS 로 자기 고객사 행만, `GET /api/v1/hrq/employees` 는 SELF 면 본인 행만(SEC-HRQ-002). 모두 빈 목록 또는 본인 정보였다.
- C 의 "확인 못 함" 63개는 `scopeCheckedInService` 엔드포인트다. 본문 검증(422) · 입력 형식(400 · 415)에서 먼저 멈춰 서비스의 범위 검사까지 닿지 않는다. 이 엔드포인트들의 범위 검사는 모듈별 통합 시험(예: `DemIntegrationTest` · `FcdPolicyRegressionTest` · `HrqCoreCstPolicyRegressionTest`)이 실제 데이터로 본다.
- 첫 실행에서 나온 위반 후보와 판정:
  - 422 `CORE-422-001` 139건(B) · 54건(C): 본문 검증이 aspect 보다 먼저 돈 것이다. 직접 호출로 aspect 가 막는 것을 확인했다. 결함 아님.
  - 포털 GET 409 7건: 없는 고객사 id 로 부르면 포털 접근 기록(`ptl.access_log` FK)이 실패해 409 가 난다. 실제 고객사로 다시 부르면 404 다. 권한 우회 아님(Info — 운영 토큰의 고객사 속성은 Keycloak 관리자만 넣는다, `deploy/keycloak/README.md`).
  - 2xx 20건: 위 검토 목록.
- 결론: 우회 결함 0건. 고친 컨트롤러 없음.

### 5-3. 비밀값 스캔 — `tools/secret_scan.py`
- gitleaks 가 로컬에 없다. 그래서 표준 라이브러리만 쓰는 정규식 스크립트로 만들었다. CI 에서도 내려받기 없이 돈다.
- 범위: 현재 트리(`git ls-files`, 1,471개) + 최근 200 commit 의 추가 줄(이 브랜치는 146개). 그림 · lock 파일 · 빌드 산출물은 뺀다.
- 규칙 14개: AWS 접근 키 · 비밀 키, GitHub 토큰 2종, Slack 토큰 · webhook, Google API 키, Anthropic · OpenAI 키, Stripe live 키, 개인 키 블록, JWT, URL 안 비밀번호, 설정 파일의 password · secret · token · api key 대입.
- 오탐 거르기: `${…}` 환경변수 참조 · 셸 기본값(`${X:-}`) · 자리표시(changeme · example) · 숫자 없는 식별자 · 정책 식(`length(12)`) · 파일 경로(`tools/x.py`).
- 자체 시험: `--self-test` 가 합성 견본 6종을 잡고 자리표시 · 파일 경로 5종을 안 잡는지 본다(실패 0).
- 결과: 발견 10곳(허용 목록 파일 자신의 2곳 포함) = 값 4개. 모두 허용 목록(`tools/secret_scan_allowlist.txt`)에 이유와 같이 있다.

| 값(앞 4글자) | 위치 | 판정 |
|---|---|---|
| AWS 문서 예시 접근 키 | `S3ObjectLockStorageTest`(현재 · 이력) | 공개 SigV4 예시 값(알려진 답 시험) |
| 합성 접근 키 `AKIA…SYNTHETIC` | commit 9ed7dc4 옛 Java 시험(이력만) | 합성 값. 실제 계정 아님 |
| `ci-s…` | `.github/workflows/ci.yml` docker job | CI 안에서만 쓰는 합성 데모 비밀번호 |
| `dev-…` | `deploy/prod/preflight.sh` | 개발 기본 키 이름. preflight 가 운영에서 이 값을 거부하려고 비교한다 |

- 진짜 키가 나오면 허용하지 않는다. 폐기 · 교체한다(허용 목록 머리말에 적음).

### 5-4. CI 추가 (`.github/workflows/ci.yml`)
| job | 하는 일 | 실패 조건 |
|---|---|---|
| `secret-scan` | `fetch-depth: 200` checkout → `--self-test` → `--history 200` | 허용 목록 밖 발견 1건 이상 |
| `dependency-submission` | `gradle/actions/dependency-submission@v4` 로 Gradle 의존성 그래프를 GitHub 에 제출(push · 같은 저장소 PR) | 제출 실패 |
| `dependency-review` | `actions/dependency-review-action@v4`, `fail-on-severity: high` | PR 이 high 이상 취약 의존성을 새로 들임 |
| `erp-web` 단계 추가 | `npm audit --omit=dev --audit-level=high` | 실패로 보지 않음(경고만) — 지금 high 2건이 있어서 |

- 도구 비교와 선택 이유:

| 후보 | 외부 다운로드 | CI 에서 | 판정 |
|---|---|---|---|
| OWASP dependency-check Gradle plugin | NVD DB 전체 내려받기. NVD API 키가 없으면 느리고 막힌다 | 비밀값(API 키) 필요 | 고르지 않음 |
| osv-scanner | Go 바이너리 내려받기 | 내려받기 단계 필요 | 고르지 않음 |
| GitHub dependency graph + dependency-review-action | 없음(GitHub API) | 공개 저장소는 추가 비용 없음 | **고름** |

- 한계: dependency-review 는 PR 이 새로 들이는 의존성만 본다. 이미 있는 24건은 막지 않는다. 그래서 Dependabot 경보(저장소 설정)와 이 문서 표로 따로 본다.

## 6. 사람 결정이 필요한 것
- 2026-12-04 갱신: 1 · 2 · 3 은 사용자가 승인해 §7 에서 처리했다. 4 는 관리자 몫으로 남는다. 5 는 Jackson 2.21.9 로 닫혔다(§7-2).

1. Spring Boot 3.5.16 → 최신 3.5.x 패치 판(Tomcat 10.1.59 이상 · Jackson 2.21.7 이상 · PostgreSQL JDBC 42.7.12 이상이 들어오는지 확인 뒤). `gradle/libs.versions.toml` 변경 · 전체 시험 필요.
2. Spring Framework 6.2 줄의 CRITICAL 2건(XsltView · SSE)은 공개 수정판이 7.0.9 뿐이다. 우리 경로에 없으므로 "위험 수용" 으로 기록할지 결정.
3. erp-web `react-router-dom` 7.18.4 → 7.18.7(npm audit 권장 판). Flutter 로 옮기는 중인 화면이라 올릴지 결정.
4. 저장소 Settings → Code security 에서 Dependabot alerts 켜기(관리자 권한).
5. "확인 필요" 로 남긴 Jackson 항목(Duration · InetAddress · Path 형 DTO, 대소문자 무시 설정) 코드 확인을 다음 묶음에 넣을지.

## 7. 묶음 AF — 보안 업그레이드 결과 (2026-12-04, 사용자 승인)
§6 의 사람 결정 1 · 2 · 3 을 사용자가 2026-12-04 승인했다. 이 절은 그 결과다. 4(Dependabot 경보 켜기)는 관리자 몫이라 안내만 한다.

### 7-0. 결론
1. **알려진 취약점이 26건에서 5건으로 줄었다.** 서버 24 → 5, erp-web 2 → 0, Flutter 0 → 0 이다.
2. **HIGH 는 0건이 됐다.** CRITICAL 은 7 → 2, MODERATE 는 10 → 3 이다.
3. **남은 CRITICAL 2건은 Spring Framework 6.2 의 XsltView · SSE 다.** 6.2 줄 수정판이 없다. 우리 코드에 그 경로가 없어 "위험 수용" 으로 기록했다(§7-4).
4. Spring Boot 는 그대로 3.5.16 이다. 3.5 줄의 최신 패치가 이미 3.5.16 이기 때문이다. 대신 Jackson · Tomcat · PostgreSQL JDBC 세 라이브러리만 같은 줄 최신 패치로 올렸다.
5. 전체 시험: `kgradle.sh test --continue` 1회 통과. 19개 모듈 시험 1,323개 · 실패 0 · 건너뜀 5(환경 조건부 — `AipWorkerLiveContractTest` 4 · `PostgisExtMigrationTest` 1, 이 묶음과 무관). erp-web vitest 18 파일 113개 통과.

### 7-1. 판 변경
- 최신 판 확인: Maven Central `maven-metadata.xml`(2026-12-04 21:17 KST 질의). `spring-boot-dependencies` 의 3.5 줄은 3.5.0 ~ 3.5.16 이다. 그 위는 4.x 뿐이다(3.6 없음).
- 그래서 Spring Boot BOM 이 관리하는 판(Tomcat 10.1.55 · Jackson 2.21.4 · PostgreSQL JDBC 42.7.11)은 BOM 으로는 못 올린다.
- 이 저장소는 Spring Boot BOM 을 Gradle `platform()` 으로 들인다. 그래서 BOM 속성(`tomcat.version` · `jackson-bom.version` · `postgresql.version`)은 먹지 않는다. 그 방식은 `io.spring.dependency-management` 플러그인 전용이다.
- 같은 효과를 Gradle 방식으로 냈다. 루트 `build.gradle.kts` 에 Jackson BOM `platform()` 하나와 Tomcat · PostgreSQL `constraints` 를 더했다. Gradle 은 여러 제약 중 높은 판을 고른다. 판 숫자는 `gradle/libs.versions.toml` 에 이유 주석과 함께 둔다.
- Spring Boot 가 같은 판 이상을 관리하게 되면(다음 3.5.x) 이 세 줄과 constraints 를 지운다(주석에 적음).

| 라이브러리 | 전 | 후 | 문서의 "고친 판" | 방법 |
|---|---|---|---|---|
| Spring Boot (`spring-boot-dependencies`) | 3.5.16 | 3.5.16 | — | 이미 3.5 줄 최신 패치 |
| Spring Modulith (`spring-modulith-bom`) | 1.4.13 | 1.4.14 | — | 1.4 줄(Boot 3.5 호환) 최신 패치 |
| Jackson (`com.fasterxml.jackson:jackson-bom`) | 2.21.4 | 2.21.9 | 2.21.7 | `platform(libs.jackson.bom)` |
| Tomcat (`tomcat-embed-core` · `-el` · `-websocket`) | 10.1.55 | 10.1.62 | 10.1.59 | `constraints` |
| PostgreSQL JDBC (`org.postgresql:postgresql`) | 42.7.11 | 42.7.15 | 42.7.12 | `constraints` |
| erp-web `react-router-dom` · `react-router` | 7.18.4 | 7.18.7 | 7.18.5 | `npm install react-router-dom@7.18.7 --save-exact` |

- 확인: `kgradle.sh :apps:erp-server:dependencies --configuration runtimeClasspath` 에서 Jackson 모듈 전부 2.21.9(`jackson-annotations` 는 2.21 — 2.20 부터 패치 번호 없음), Tomcat 3개 10.1.62, PostgreSQL 42.7.15 다. 옛 판이 남은 줄은 0 이다.
- 새로 들어온 운영 의존 1개: `org.checkerframework:checker-qual` 3.55.1(PostgreSQL JDBC 42.7.15 의 의존, 주석 annotation 만 있는 jar). 그래서 Maven 패키지 수가 111 → 112 다.
- erp-web lock: npm 10.9.9 가 lock 을 다시 쓰면서 개발용 native 바이너리 10개(`@rolldown/binding-linux-*` 6 · `lightningcss-linux-*` 4)의 `libc` 칸을 지웠다. npm 10 의 lock 형식이 그 칸을 쓰지 않아서다(판 · 의존 변경 아님). 이 칸은 원래대로 두었다. lock 변경은 `react-router` · `react-router-dom` · 그 하위 `set-cookie-parser`(2.7.2 → 2.7.3) · 루트 선언뿐이다. `npm ci` 통과 · `npm audit --omit=dev` 0건.

### 7-2. 취약점 수 전 · 후
- 명령: `python3 tools/dep_vuln_inventory.py --gradle rt.txt --pub apps/erp_flutter/pubspec.lock --npm apps/erp-web/package-lock.json`(OSV 질의, 2026-12-04 전 21:18 · 후 21:21 KST). 전 = 기준 commit 3c34b8a, 후 = 이 묶음.
- 전의 26건은 §5-1 표의 24건 + npm 2건이다(§4 의 "24건" 은 서버만 센 값).

| 생태계 | 질의 패키지 수(전 → 후) | CRITICAL | HIGH | MODERATE | 합계 |
|---|---|---|---|---|---|
| Maven(서버 운영 classpath) | 111 → 112 | 7 → 2 | 7 → 0 | 10 → 3 | 24 → 5 |
| npm(erp-web 운영 의존) | 22 → 22 | 0 → 0 | 2 → 0 | 0 → 0 | 2 → 0 |
| Pub(Flutter) | 92 → 92 | 0 → 0 | 0 → 0 | 0 → 0 | 0 → 0 |
| **합계** | | **7 → 2** | **9 → 0** | **10 → 3** | **26 → 5** |

- 남은 5건:

| 패키지 · 판 | 취약점 | 심각도 | 고친 판 | 처리 |
|---|---|---|---|---|
| `org.springframework:spring-webmvc` 6.2.19 | GHSA-pc63-qcmh-9cmg (CVE-2026-47884) XsltView | CRITICAL | 7.0.9 | 위험 수용(§7-4) |
| 같은 패키지 | GHSA-j9f9-w8pj-32f8 (CVE-2026-47890) SSE fragment | CRITICAL | 7.0.9 | 위험 수용(§7-4) |
| `org.springframework:spring-web` 6.2.19 | GHSA-549f-4rpc-3rw9 (CVE-2026-59281) EscapedErrors XSS | MODERATE | 7.0.9 | 쓰지 않음(서버 템플릿 화면 없음). 6.2 패치 공개 때 같이 본다 |
| `org.apache.commons:commons-lang3` 3.17.0 | GHSA-j288-q9x7-2f5v (CVE-2025-48924) | MODERATE | 3.18.0 | 이 묶음 범위 밖(세 라이브러리만 올림). 간접 의존, 다음 묶음 후보 |
| `org.apache.logging.log4j:log4j-api` 2.24.3 | GHSA-qv9r-c865-cp47 (CVE-2026-49844) | MODERATE | 2.25.5 | 이 묶음 범위 밖. 로그는 logback, 다음 묶음 후보 |

- §5-1 의 Jackson "확인 필요" 4건(Duration · InetAddress · Path 형 DTO, 대소문자 무시 설정)은 2.21.9 로 모두 고친 판 이상이 되어 코드 확인 없이 닫혔다.

### 7-3. Dependabot 설정 (`.github/dependabot.yml`)
| 생태계 | 디렉터리 | 주기 | 열린 PR 상한 | 묶음(group) |
|---|---|---|---|---|
| gradle | `/`(`gradle/libs.versions.toml` 포함) | 매주 월 09:00 KST | 5 | 보안 1개 · minor+patch 1개 |
| npm | `/apps/erp-web` | 매주 월 09:00 KST | 3 | 보안 1개 · minor+patch 1개 |
| pub | `/apps/erp_flutter` | 매주 월 09:00 KST | 3 | 보안 1개 · minor+patch 1개 |
| github-actions | `/` | 매주 월 09:00 KST | 3 | 보안 1개 · 전부 1개 |

- Spring Boot · Spring Modulith 는 minor · major 판 올리기 PR 을 만들지 않는다(`ignore`). 3.6 · 4.x 이전은 사람 결정이다. 3.5 줄 패치 PR 은 계속 온다.
- **관리자가 할 일(이 파일만으로는 켜지지 않음)**: 저장소 Settings → Code security → "Dependency graph" · "Dependabot alerts" · "Dependabot security updates" 켜기. 켜기 전에는 보안 업데이트 묶음(`applies-to: security-updates`)이 돌지 않는다.

### 7-4. 위험 수용 (사용자 결정 2026-12-04) — Spring Framework 6.2 CRITICAL 2건
| 항목 | 내용 |
|---|---|
| 대상 | GHSA-pc63-qcmh-9cmg (CVE-2026-47884) XsltView 경로 제한 · GHSA-j9f9-w8pj-32f8 (CVE-2026-47890) SSE fragment 렌더링. 둘 다 `spring-webmvc` 6.2.19 |
| 왜 고치지 않나 | 공개 수정판이 7.0.9(Spring Boot 4.x 줄)뿐이다. 6.2 줄 최신은 6.2.19 다(Maven Central 2026-12-04 확인). Boot 4.x 로 올리는 것은 이 묶음 범위 밖이다 |
| 근거 — 우리 경로에 없음 | 저장소 grep(`apps` · `modules` · `common` · `services` · `deploy`, 빌드 산출물 제외) 결과 0건: `XsltView` · `AbstractXsltView` · `SseEmitter` · `ServerSentEvent` · `text/event-stream` · `TEXT_EVENT_STREAM` · `ResponseBodyEmitter` · `FragmentsRendering` · `ModelAndView` · `EscapedErrors` |
| 근거 — 운영 classpath | 템플릿 엔진 · XSLT 처리기 · WebFlux 가 없다(`thymeleaf` · `freemarker` · `mustache` · `groovy-templates` · `webflux` · `xalan` · `saxon` 0건). API 는 JSON 만 낸다 |
| 다시 볼 조건 | (1) 위 클래스 · SSE · 서버 템플릿 화면 · XSLT 를 도입할 때(도입 PR 에서 이 절을 다시 연다). (2) Spring Framework 6.2 줄에 수정판이 공개되거나, Spring Boot 3.5.x 새 패치가 그 판을 관리할 때 → 바로 올린다. (3) 권고가 고쳐져 공격 경로가 넓어질 때(예: 일반 MVC 경로도 해당). (4) Spring Boot 4.x 이전 결정 때 |
| 다음 검토일 | 2027-01-04(1개월 뒤). Dependabot 경보 · `tools/dep_vuln_inventory.py` 다시 실행 |
| 결정 | 사용자 결정 2026-12-04. 기록은 이 문서 |

### 7-5. 시험
| 명령 | 결과 |
|---|---|
| `~/atom-erp-kt/kgradle.sh test --continue`(21:19 ~ 21:28 KST, load 8.8 → 20.8) | BUILD SUCCESSFUL. 시험 1,323 · 실패 0 · 오류 0 · 건너뜀 5. erp-server 547 · rpt 160 · eqp 115 · sal 74 · cst 71 · 나머지 모듈 356 |
| 부하성 실패 단독 재실행 | 없음(실패 0 이라 필요 없음) |
| `apps/erp-web`: `npm ci` · `npx tsc -b` · `npx vitest run` | 통과 · 형 오류 0 · 18 파일 113개 통과 |
| `npm audit --omit=dev` | 0건(전: high 2) |

- 판 변경 때문에 고친 코드 · 되돌린 라이브러리: 없음.
- 시험 수는 전 · 후 같다(1,323). 이 묶음은 시험을 더하거나 빼지 않았다.

## 한 줄 요약
권한 우회는 443개 엔드포인트에서 0건이고 비밀값도 0건이다. 서버 의존성에 알려진 취약점 24건(Jackson · Tomcat 중심)이 있어 Spring Boot 패치 판 올리기를 사람이 결정해야 한다.
(묶음 AF 뒤) 판 올리기로 알려진 취약점이 26건에서 5건으로 줄고 HIGH 는 0건이다. 남은 CRITICAL 2건(Spring 6.2 XsltView · SSE)은 우리 경로에 없어 위험 수용으로 기록했고, 2027-01-04 에 다시 본다.
