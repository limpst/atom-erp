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

---

# 묶음 U — 전체 시험 안정화 · 시험 힙 측정 · CI 시간 · 교차 모듈 시험 (2026-12-03)

## 배경
- fac `RegisterAclWireMockTest`(Step3 "배열 2건")가 기계 부하가 높을 때(load 100+) 가끔 실패했다. 다시 돌리면 통과했다.
- erp-server 시험 JVM 은 ArchUnit 클래스 그래프를 여러 시험이 따로 읽었다. 힙 2g 에서 OOM 위험이 있었다.
- CI 의 Gradle job 이 가장 오래 걸린다.
- 모듈마다 통합 시험은 있다. 새 기능(제안 기술자 · 도면 핀 · AI 제안 · 계보 · 언어 · AI 검토 · 외화 · 드론)을 한 흐름으로 잇는 시험은 없었다.
- 범위: 시험 · 빌드 · CI 만. 운영 코드 동작은 바꾸지 않았다. 마이그레이션 없음.

## 현황
| 항목 | 상태 |
|---|---|
| fac 부하 실패 | 원인 확인 · 시험 쪽 수정 끝. 부하 반복 400회 실패 0 |
| ArchUnit 그래프 공유 | 끝. 3개 시험 묶음 힙 peak(GC 직후) 973 → 803 MB |
| 시험 힙 측정 도구 | 끝. `HeapPeakListener`(common-testing), 모든 모듈 시험 JVM 에서 자동 |
| CI 시간 | `--parallel` 적용(4코어 · 16GB runner 에서만). 나머지는 근거와 함께 미적용 |
| 교차 모듈 시험 | `CrossModuleScenarioTest` 1개 추가 · 통과(약 21 s) |
| 전체 시험 | 1,275개 · 실패 1(기준점부터 있던 계약 문서 차이, 아래) · 건너뜀 5 |

## 용어 정리
| 용어 | 쉬운 뜻 | 어떻게 읽나 |
|---|---|---|
| read timeout | 응답을 기다리는 최대 시간. 넘으면 연결을 끊는다 | 리드 타임아웃 |
| WireMock | 외부 HTTP API 대신 정해 둔 응답을 주는 시험용 서버 | 와이어목 |
| ArchUnit class graph | 컴파일된 클래스와 의존 관계를 메모리에 읽어 둔 것. 구조 규칙 검사에 쓴다 | 아크유닛 클래스 그래프 |
| SoftReference | 힙이 모자라면 GC 가 지울 수 있는 참조 | 소프트 레퍼런스 |
| peak after GC | GC 직후 힙 사용량의 최댓값. 살아 있는 객체 크기의 근사(상한) | 피크 애프터 지씨 |
| `--parallel` | Gradle 이 서로 다른 모듈의 task 를 동시에 돌리는 옵션 | 패러렐 |
| `maxParallelForks` | 한 모듈의 시험을 여러 JVM 으로 나누는 Gradle 설정 | 맥스 패러렐 포크스 |
| configuration cache | Gradle 설정 단계 결과를 저장해 다음 실행에서 다시 쓰는 기능 | 컨피규레이션 캐시 |
| matrix | GitHub Actions 에서 같은 job 을 값만 바꿔 여러 개로 나눠 돌리는 것 | 매트릭스 |
| outbox · Relay | 모듈 이벤트를 DB 표에 먼저 쓰고, Relay 가 구독 모듈에 전달하는 방식 | 아웃박스 · 릴레이 |

## 결론
1. **fac 부하 실패의 원인은 시험의 read timeout 250 ms 다.**
   - Spring 6.2 `JdkClientHttpRequestFactory` 의 read timeout 은 "요청 전송부터 본문을 다 읽을 때까지" 하나의 타이머다.
   - 부하로 응답이 250 ms 를 넘기면 두 가지가 생긴다. 헤더 전이면 `TIMEOUT`(unavailable). 본문을 읽는 중이면 타이머가 본문 stream 을 닫아 `IOException: closed` → `RestClientException`.
   - 운영 `Retry` 는 `ResourceAccessException` · 5xx 만 다시 한다. 그래서 두 번째 경우가 시험 밖으로 나왔다.
   - 고친 것: 타임아웃을 보는 시험 1개만 250 ms. 나머지는 10 s. 운영 설정 · 클라이언트는 그대로.
2. **ArchUnit 그래프를 시험 JVM 안에서 한 번만 읽는다.** `architecture/ProductionClasses`(erp + common, SoftReference). ArchitectureRulesTest · ModularityTests · ApiNullabilityContractTest 가 같이 쓴다. 시험 수는 그대로(6 · 12 · 3).
3. **erp-server 시험 JVM 힙 peak = GC 직후 915 MB, 100 ms 표본 1,369 MB / 상한 2,048 MB.** 2g 에 GC 직후 기준 약 1.1 GB 여유가 있다. 지금 2g 를 유지한다.
4. **CI 는 `--parallel` 만 켠다.** 4코어 · 16GB 이상 runner 에서만 켜고 Gradle 힙을 4g 로 올린다. 작은 runner 는 예전 그대로다.
5. **`CrossModuleScenarioTest` 가 12개 모듈을 한 흐름으로 잇는다.** 단계마다 다음 모듈에 도착한 결과와 권한(403 · 404 · 409)을 단언한다.
6. **발견 1건(사람 결정 필요)**: en 리비전을 QAR 에 올리면 자동검사 `AC-NUM-002` 가 BLOCKING 2건을 낸다(아래 근거 4). → 2026-12-04 묶음 W 에서 고침(RPT `rowCodes` + QAR 코드 비교, 시험은 en 리비전 그대로 QAR 통과를 단언).

## 근거
### 1. fac 부하 재현 (시험 전용 임시 코드, commit 안 함)
- 방법: WireMock 1대 · 32 스레드 × 400회 조회 · 코어 수만큼 CPU 부하 스레드. `stress-ng` 없이 같은 JVM 에서.

| read timeout | 성공 | `TIMEOUT`(unavailable) | `RestClientException: IOException closed` |
|---|---|---|---|
| 250 ms (예전 시험 값) | 360 | 32 | 8 |
| 10 s (고친 값) | 400 | 0 | 0 |

- 고친 시험 메서드(배열 2건 · 단건 · 도로명주소)를 같은 조건으로 400회 반복: 400 성공 · 실패 0.
- 그래서 무엇을 하나: 운영 `Retry` 가 본문 읽기 중 끊김(`RestClientException`)을 다시 하지 않는 것은 운영 동작이다. 바꿀지는 사람이 정한다(남은 일).

### 2. ArchUnit 3개 시험 힙 · 시간 (같은 PC, 21개 시험, `--tests` 3개 클래스)
| | 예전(시험마다 import) | 지금(공유 1회) |
|---|---|---|
| peak after GC | 973 MB | 803 MB |
| peak 100 ms 표본 | 1,377 MB | 941 MB |
| GC 횟수 | 122 | 57 |
| ModularityTests 시간 | 23.9 s | 7.7 s |
| 시험 JVM 시간 | 32 s | 15 s |

- 출처: `apps/erp-server/build/test-heap/heap-peak-<pid>.properties`, `build/test-results/test/*.xml`. 부하 상태가 같은 실행 두 번 비교라 1회 값이다(잡음 폭 미측정).

### 3. 시험 JVM 힙 측정 방법
- `common/common-testing` 의 `HeapPeakListener` 를 JUnit Platform 이 ServiceLoader 로 자동 등록한다. GC 로그 · heap dump 를 쓰지 않는다.
- 남기는 값: `peakAfterGcMb`(GC 알림의 GC 직후 힙 합의 최댓값) · `peakSampledMb`(100 ms 마다 `MemoryMXBean` 사용량 최댓값) · `peakPoolSumMb`(pool 별 peak 합, 실제보다 큼) · pool 별 peak · `gcCount`.
- 파일: 각 모듈 `build/test-heap/heap-peak-<pid>.properties`. 끄기: `-Datom.test.heapReport=false`(시험 JVM 속성).
- `tests` 값은 시험 계획 시점 수다. 동적 · parameterized 시험은 빠져 XML 수보다 작다(erp-server 385 vs 536).
- CI 의 "시험 수 · 모듈별 시간 · 시험 JVM 힙 peak 요약" 단계가 모듈마다 한 줄로 찍는다. 실패 때 올리는 artifact 에도 들어간다.

전체 시험 1회(2026-12-04 00:16~00:20 KST, load 7~10, kgradle 상한 5G · workers 2) 측정값:

| 모듈 | 시험 수(XML) | 시험 시간 합 | 힙 상한 | peak after GC | peak 표본 |
|---|---|---|---|---|---|
| apps/erp-server | 536 | 80.6 s | 2,048 MB | 915 MB | 1,369 MB |
| modules/fcd | 37 | 3.6 s | 512 MB | 115 MB | 151 MB |
| modules/rpt | 151 | 5.6 s | 512 MB | 61 MB | 72 MB |
| modules/cst | 62 | 7.0 s | 512 MB | 35 MB | 57 MB |
| 나머지 업무 모듈 9개 | — | 각 1.7~5.4 s | 512 MB | 13~35 MB | 31~61 MB |

- 그래서 무엇을 하나: 모듈 시험은 기본 512 MB 로 충분하다. erp-server 2g 는 유지한다.

### 4. CI 시간 — 검토한 것과 정한 것
| 후보 | 결정 | 이유 |
|---|---|---|
| `gradle/actions/setup-gradle` 캐시 | 이미 있음 · 그대로 | 배포판 · 의존성(zonky 바이너리 포함) 캐시. 기본 브랜치만 저장 |
| `--parallel` | **적용** (4코어 · 16GB 이상) | 모듈 13개 · common 6개 컴파일과 모듈 시험이 서로 독립. 저장소가 공개라 표준 runner = 4 vCPU · 16 GB. Kotlin in-process 컴파일이 겹쳐 Gradle 힙 3g → 4g |
| configuration cache | 미적용 | CI 사이에 저장하려면 setup-gradle 암호화 키(비밀값)가 필요하다. 비밀값은 쓰지 않는다. 한 번 실행 안에서는 이득 없음 |
| erp-server `maxParallelForks=2` | 미적용 | 시험 시간 합 80.6 s. 나누면 Spring context · 내장 PostgreSQL 을 한 벌 더 띄우고 힙 2g 가 더 든다. 줄일 몫(최대 약 40 s)이 작다. 2 JVM 동작 자체는 확인했다(4개 클래스 · 11개 시험 통과) |
| erp-server 시험 matrix 분할 | 미적용 | job 마다 전체 컴파일을 다시 한다. 시간 대부분이 컴파일이라 오히려 늘 수 있다 |

- `--parallel` 확인(이 PC, workers 2 · 상한 5G, 컴파일은 끝난 상태에서 `cleanTest test --continue`, 2026-12-04 00:20~00:26 KST, load 5~8):
  순차 178 s → `--parallel` 104 s. 두 실행 모두 1,275개 · 실패 1(같은 계약 문서 차이). 1회씩이라 잡음 폭은 재지 않았다. CI 는 4 workers 라 몫이 더 클 수 있다.
- 로컬 기본값은 그대로다(`kgradle.sh` 상한 5G · workers 2). 병렬은 CI 의 runner 크기 검사가 켤 때만 쓴다.
- CI 실제 단축 폭은 첫 CI 실행에서 확인한다(남은 일).

### 5. `CrossModuleScenarioTest` 단계별 단언
| 단계 | 모듈 사이 결과(이벤트 · 읽기) | 권한 · 규칙 단언 |
|---|---|---|
| SAL 기회 · 제안 기술자 · 견적 · 계약 | 서명 때 HRQ 투입 가능 판정 port 에 제안 기술자 2명 · 견적 전달, `sal.contract.ready-to-sign` · `sal.contract.signed` 1건, CST 예산 초안(계약금액 = 견적 제시액) | ENG 명단 쓰기 403, 계약 뒤 명단 잠금 |
| 인력 배정 · 타임시트 | HRQ 승인 → CST 원장 인건비 1행(표준 단가 × 8h ÷ 8) | 비투입 PM 배정 403 · 승인 403 |
| FAC 도면 | `fac.drawing.version-published` 1건, FLD 구역에 시트 크기 · 그림 경로 | — |
| FLD 핀 · tus | 도면 핀 결함(Point 좌표) · 사진 청크 3개 → `fld.photo.verified` 1건 | — |
| AI 균열 제안 | FLD → AIP 동기 Job 1건(워커 대역 0.3 mm) → 수락 op → `fld.ai-suggestion.decided` 1건 | 범위 밖 ENG 분석 요청 403 |
| 결함 계보 | 지난 회차(365일 전) 균열이 후보 1위 · PROGRESSED 연결 · 0.100 mm/년, 구역 잠금 → `fld.survey.completed` 1건 | 범위 밖 ENG 연결 403 |
| RPT 언어 | 스냅샷 결함 1건(fld::api), en 미리보기 · 리비전 en ↔ ko 다시 compose, HWPX 유효 | HRQ 자격 없으면 등급 결정 403(RPT-403-002) → 자격 승인 뒤 200, QAR 전 발행 409 |
| QAR AI 검토 · 승인 | 대역 AI 지적 1건(인용 검사 통과) → 기각 → `qar.ai-finding.decided` 1건 → 승인 → RPT 발행 → FAC 등급 1건 · `fac.grade.recorded` | 작성자 PM AI 검토 화면 403, 작성자 승인 409(QAR_SOD_VIOLATION) |
| CST 외화 · 청구 | 계약 SGD 100,000.00 × 1,000.50 = 100,050,000원, 외화 원가 SGD 2,000.00 = 2,001,000원, 환산손익 +1,000,000원(AC 밖), 청구 → 입금 → 배분 확정 → `cst.invoice.issued` · `cst.invoice.settled` 1건 | PM 외화 원가 · 평가 403, ENG 청구 403, 재무 배분 확정 403 |
| PTL | 고객 보고서 1건 · 등급 · 알림(견적 · 납품 · 등급) | 다른 고객 404(PTL-404-001) |
| 드론 | 비행계획 승인 → 비행 기록 → `eqp.flight-plan.completed` 1건 → 영상 STORED → 프레임 3장(경로 보간) → 균열 Job 3건 → 제안 수락 → `aip.suggestion.decided` 1건 | 작성자 승인 403(EQP-403-006), 범위 밖 ENG 영상 403 |
| 최종 | 미전달 outbox 0 · DLQ 0 · 이벤트 낸 모듈 sal · fac · fld · rpt · qar · cst · eqp · aip, 감사 해시 체인 정상 | — |

- 데이터는 모두 합성값이다. 외화는 다른 시험과 겹치지 않게 SGD · 2033년 날짜만 쓴다(환율 표는 시험 JVM 안에서 공유).
- **발견(사람 결정 필요)**: en 리비전으로 QAR 자동검사를 돌리면 `AC-NUM-002` BLOCKING 2건이 나온다. 보고서 물량표 행은 현지화 라벨(`B01/1F/Column/Crack`), 스냅샷 키는 코드(`B01/1F/COLUMN/CRACK`)라 서로 다르다고 본다. 그래서 en 보고서는 지금 QAR 자동검사를 통과하지 못한다. 시험은 리비전을 ko 로 되돌린 뒤 QAR 로 간다. QAR(또는 RPT 물량표 키)을 고치면 이 되돌림을 빼고 `opf:language en` 을 확인한다.
  - 2026-12-04 묶음 W: 고쳤다. RPT 가 번역 물량표(en · vi · ru) 행마다 코드 `[동, 층, 부재 코드, 결함 코드]` 를 `data.rowCodes`(rpt::api `Block.rowCodes`)로 같이 싣고, QAR `ReviewContext.quantityRows` 가 그 코드로 키를 만든다. ko 는 싣지 않는다(칸이 이미 코드 — 본문 · 해시 · 골든 불변). 시험은 되돌림을 빼고 en 리비전으로 자동검사 BLOCKING 0 · HWPX `opf:language en` · 발행 언어 en 을 단언한다.

### 6. 전체 시험 결과
- 명령: `~/atom-erp-kt/kgradle.sh test --continue`. 1,275개 · 실패 1 · 오류 0 · 건너뜀 5. 이번 묶음 전 1,274개(+ CrossModuleScenarioTest 1).
- 실패 1 = `ApiNullabilityContractTest`(기준점 a6cf3f1 에서도 같은 실패). `FacDueOutlookApi.DueOutlook` 에 `ruleVerified` · `ruleSourceUrl` 이 생겼는데 `docs/NULLABILITY_CONTRACT.md` 를 다시 만들지 않았다. 이 묶음 범위 밖 파일이라 고치지 않았다. 고치는 명령: `GRADLE=~/atom-erp-kt/kgradle.sh tools/gen_nullability_contract.sh`.

## 남은 일 · 사람 결정
- ~~en 보고서 QAR 자동검사(`AC-NUM-002`) 수정~~ — 2026-12-04 묶음 W 에서 고침.
- `docs/NULLABILITY_CONTRACT.md` 재생성 — fac api 를 바꾼 묶음 담당.
- ~~운영 `Retry`(fac 건축HUB)가 본문 읽기 중 끊김(`RestClientException`)도 다시 할지~~ — 2026-12-04 묶음 W: 읽기 전용 GET(`Retry.read`)만 같은 횟수 · backoff 로 다시 한다. 쓰기용 `Retry.call` 은 그대로. 끝내 실패하면 사유 `TIMEOUT`.
- CI 첫 실행에서 `--parallel` 적용 뒤 Gradle job 시간을 이전 실행과 비교한다.

## 한 줄 요약
fac 부하 실패는 시험의 250 ms 타이머가 원인이라 시험만 고쳤고, ArchUnit 그래프는 한 번만 읽어 힙을 줄였으며, CI 는 큰 runner 에서 모듈 병렬만 켜고, 12개 모듈을 잇는 교차 시나리오 시험을 더했다.

---

# 묶음 Y1 — Docker 빌드 Gradle 의존성 층 · Maven Central 429 재시도 (2026-12-04)

## 배경
- CI run 47304813676 1차 시도에서 docker job 이 실패했다. 코드 문제가 아니다.
- 실패 줄: Docker 안 Gradle 이 `kotlin-gradle-plugins-bom:2.4.21` POM 을 받다가 Maven Central 이 `429 Too Many Requests` 를 돌려줬다(빌드 시작 19.6 s).
- 원인: Dockerfile 이 `COPY . ./` 바로 뒤에 Gradle 을 돌렸다. 소스가 한 줄만 바뀌어도 그 층이 다시 돌고 의존성 전부를 다시 받았다. gha 층 캐시는 있었지만 이 층에는 소용이 없었다.

## 현황
| 항목 | 상태 |
|---|---|
| Dockerfile · Dockerfile.prod 층 나누기 | 끝. 로컬 docker 없음 → 다음 CI 실행에서 처음 빌드된다 |
| Gradle 재시도 속성(Dockerfile · CI gradle job) | 끝. Gradle 9.7.1 바이트코드로 동작 확인 |
| CI docker job 재시도 step | 끝. YAML · bash 문법 검사 통과 |
| `Dockerfile.backup` | 없음(render.prod.yaml 주석에만 있음) → 고칠 것 없음 |

## 용어 정리
| 용어 | 쉬운 뜻 | 어떻게 읽나 |
|---|---|---|
| 429 Too Many Requests | 서버가 "요청이 너무 많다" 며 잠시 거절하는 HTTP 상태 | 사이구 |
| layer cache | Dockerfile 한 줄의 결과를 저장해 두고, 입력이 같으면 다시 쓰는 것 | 레이어 캐시 |
| cache mount | `RUN --mount=type=cache` — 빌드 사이에 남기는 폴더. 이미지 층에는 안 들어간다 | 캐시 마운트 |
| gha cache | GitHub Actions 캐시 저장소. `cache-to: type=gha,mode=max` 로 모든 단계 층을 저장 | 지에이치에이 캐시 |
| tentatives | Gradle 내부 속성 이름. 한 파일을 받는 최대 시도 횟수 | 텐터티브 |

## 결론
1. **층을 셋으로 나눴다**(데모 · 운영 Dockerfile 같은 방식):
   - 2a `gradle-files`: build context 를 bind mount 로 읽어 `*.gradle.kts` · `gradle.properties` · `gradle/` · `gradlew` 만 복사(29개 파일).
   - 2b `gradle-deps`: 빌드 파일만 있는 트리에서 `deploy/render/resolve-deps.init.gradle.kts` 의 `resolveDependencies` 로 외부 의존성을 받는다. 빌드 파일이 같으면 이 층은 gha · Render 층 캐시에서 나오고 Maven Central 을 부르지 않는다.
   - 2c `server`: 소스를 복사하고 기존 명령(demoDist · installDist)을 그대로 돌린다.
2. **재시도 세 겹**:
   - Gradle: `-Dorg.gradle.internal.repository.max.tentatives=6 -Dorg.gradle.internal.repository.initial.backoff=5000` (기본 3번 · 1 s → 6번 · 5 s, 대기 5+10+20+40+80 = 최대 155 s/파일).
   - Dockerfile 2b 의 RUN 안 루프: 실패하면 60 s · 120 s 뒤 다시(최대 3번). 받기만 하므로 다시 돌려도 안전하다.
   - CI docker job: 1차 빌드 step 이 `continue-on-error` 로 실패하면 120 s 뒤 같은 빌드를 한 번 더. 외부 재시도 액션은 쓰지 않았다.
3. **cache mount**: 2b 에서 `/gradle-cache` 를 받는 동안의 GRADLE_USER_HOME 으로 쓴다. 층에는 `caches/modules-2` · `wrapper/dists` 만 복사한다. mount 가 비어 있어도 그대로 동작한다(전부 새로 받음).
4. CI gradle job 에도 같은 재시도 속성을 넣었다(setup-gradle 캐시가 비는 첫 실행 대비).

## 근거
- **Gradle 9.7.1 이 429 를 다시 받는지**: 배포판 jar 를 `javap -c` 로 읽었다.
  - `NetworkingIssueVerifier.isLikelyTransientNetworkingIssue`: `SocketException` · `SocketTimeoutException` · `NoHttpResponseException` · `ConnectionClosedException` · HTTP 5xx · **408 · 429** 를 일시 오류로 본다(`isTransientClientError`).
  - `ErrorHandlingModuleComponentRepository$ErrorHandlingModuleComponentRepositoryAccess`: `Integer.getInteger("org.gradle.internal.repository.max.tentatives", 3)` · `("…initial.backoff", 1000)`, 대기는 매번 2배. 다 실패하면 그 저장소를 빌드 끝까지 끈다(`tryDisableRepository`).
  - 지시서의 `max.retries` 는 9.7.1 에 없다. 실제 이름은 `max.tentatives`. 내부 속성이라 Gradle 판이 바뀌면 다시 확인한다.
- **명령줄 `-D` 가 빌드 JVM 에 닿는지**: `--no-daemon` + `-Dorg.gradle.jvmargs` 로 single-use daemon 이 뜨는 같은 조건에서 init script 로 `System.getProperty` 를 찍었다 → `max.tentatives=6 initial.backoff=5000`.
- **의존성 층이 모자라지 않는지**: 빈 GRADLE_USER_HOME(wrapper 만)에서 빌드 파일 29개만으로 `resolveDependencies` → 2분 31초 · modules-2 파일 679개 · wrapper 포함 577 MB. 그 홈을 층과 같게 줄인 것(modules-2 · wrapper, `*.lock` 삭제)으로 `--offline` 에서 `:apps:erp-server:compileTestKotlin` · `demoDist` 성공, 원래 홈으로 `--offline` `demoDist` · `installDist` 성공.
- **Render**: Render 문서(render.com/docs/docker, docker-secrets, 2026-12-04 확인)는 "BuildKit 으로 빌드", "모든 중간 층을 캐시", `RUN --mount=type=secret` 예시(syntax 줄 불필요)를 적고 있다. cache mount 를 빌드 사이에 남기는지는 문서에 없다 → mount 가 없어도 깨지지 않게 했다.
- **gha 캐시**: cache mount 는 저장하지 않는다(BuildKit 이 mount 내용을 내보내지 않음). CI 에서 효과는 2b 층 캐시에서 나온다.
- 문법 검사: `python3 yaml.safe_load` · workflow `run:` 14개 `bash -n` · Dockerfile `RUN` 22개 `dash -n` 통과. 재시도 루프는 가짜 gradlew 로 dash 에서 돌려 2번째 성공 → 계속, 3번 실패 → exit 1 을 확인했다. 빌드 파일 추리기 명령은 worktree 에서 같은 29개 파일을 냈다.

## 남은 일 · 사람 결정
- 다음 CI 실행에서 docker job 의 2b 층이 두 번째 실행부터 `CACHED` 로 나오는지 확인한다.
- 429 가 계속되면 Google Maven Central 미러(`maven-central.storage-download.googleapis.com/maven2`)를 Docker 안 init script 로만 앞에 두는 방안 — 공급망 정책이라 사람 결정.
- `docker/*` · `actions/*` 액션이 Node 20 경고를 낸다(run 47304813676 annotation). 판 올리기는 별도 묶음.

## 한 줄 요약
Docker 안 Gradle 이 소스가 바뀔 때마다 의존성 577 MB 를 다시 받다가 Maven Central 429 에 걸렸으므로, 빌드 파일만으로 받는 의존성 층을 따로 캐시하고 Gradle · RUN · CI step 세 겹으로 다시 받게 했다.
