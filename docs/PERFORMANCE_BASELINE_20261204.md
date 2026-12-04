# 성능 · 부하 시험 기준선 (묶음 Y1, 2026-12-04)

## 배경
- 지금까지 서버 시험은 기능만 봤다. 사용자가 동시에 몰릴 때 얼마나 느려지는지 잰 적이 없다.
- 이번에 동시 사용자 50명 시나리오를 만들고 한 번 돌렸다. 이 숫자가 앞으로 비교할 기준선(baseline)이다.
- 전제: 합성 데이터만 쓴다. 실제 회사 자료는 없다. 외부 API 는 WireMock 대역이다.
- 운영 코드는 바꾸지 않았다. 시험 코드 · Gradle 설정 · 문서만 더했다.

## 현황
| 항목 | 상태 |
|---|---|
| 부하 시험 `com.atomeng.perf.LoadScenarioPerfTest` | 끝. 1회 실행 통과(2026-12-04 19:17~19:20 KST) |
| 기본 시험 묶음에서 제외 | 끝. `@Tag("perf")` + 루트 `build.gradle.kts`. `-PincludePerf` 일 때만 돈다 |
| 느린 SQL 상위 20 | 끝. pg_stat_statements(성능 전용 내장 PostgreSQL) |
| 회귀 판정 기준 | 제안만. 강제하지 않는다(아래 "회귀 판정 기준 제안") |
| 큰 데이터(운영 규모)로 다시 재기 | 남음. 지금은 시드 규모가 작다 |

## 용어 정리
| 용어 | 쉬운 뜻 | 어떻게 읽나 |
|---|---|---|
| p50 · p95 · p99 | 응답 시간을 작은 순으로 줄 세웠을 때 50 % · 95 % · 99 % 자리 값(nearest-rank) | 피오십 · 피구십오 · 피구십구 |
| throughput | 1초에 끝낸 요청 수(req/s) | 스루풋 |
| error rate | 전체 요청 중 HTTP 4xx · 5xx · 연결 실패 · 시간 초과의 비율 | 에러 레이트 |
| think time | 한 사용자가 화면 하나를 본 뒤 다음 화면까지 쉬는 시간 | 씽크 타임 |
| closed model | 사용자 수가 정해져 있고, 각자 응답을 받아야 다음 요청을 보내는 부하 방식 | 클로즈드 모델 |
| warmup | 측정 전 예열 구간. JIT 컴파일 · 커넥션 열기 시간을 결과에서 뺀다 | 웜업 |
| Hikari connection pool | 서버가 DB 연결을 미리 열어 두고 빌려 쓰는 묶음. 최대 30개(application.yml) | 히카리 커넥션 풀 |
| connection wait | 빌릴 연결이 없어 요청 스레드가 기다리는 것 | 커넥션 웨이트 |
| pg_stat_statements | PostgreSQL 확장. SQL 모양별 호출 수 · 실행 시간을 모은다 | 피지 스탯 스테이트먼츠 |
| loadavg | Linux 의 실행 대기 작업 수 평균(1 · 5 · 15분). 코어 수(16)보다 크면 CPU 를 서로 기다린다 | 로드 애버리지 |

## 결론
1. **50명 혼합 부하에서 오류 0건, 전체 p95 5.4 ms.** 요청 49,195건 중 실패 0건(0.00 %)이다. 모든 API 의 p95 가 13 ms 아래다.
2. **DB 연결을 기다린 적이 없다.** 풀 30개 중 동시에 쓴 것은 최대 7개다. 기다린 스레드는 100 ms 표본 1,504번 모두 0이다. 그래서 지금 규모에서 풀 크기는 병목이 아니다.
3. **가장 느린 곳은 FLD 동기화 pull 이다.** "처음부터" p95 12.6 ms · "이어서" p95 11.1 ms. SQL 총 시간 1 · 2위도 pull 의 `fld.defect_event` 조회다(합 5,291 ms = 상위 20 SQL 총 시간 합 11,115 ms 의 48 %).
4. **처리량 327 req/s 는 서버 한계가 아니다.** think time(평균 300 ms)이 정한 값이다. 사용자 50명 ÷ 약 0.3 s × 화면당 평균 약 2 요청 ≈ 330 req/s 와 같다. 서버 최대 처리량은 이번에 재지 않았다.
5. **눈에 띈 것(고치지 않음)**: `GET /cst/projects/{id}/evm` 은 조회할 때마다 `cst.evm_snapshot` 에 UPSERT 한다(측정 구간 3,611번). 읽기 요청이 쓰기를 한다. 같은 프로젝트를 여럿이 동시에 열면 같은 행을 잠근다. 사람 결정 항목으로 남긴다.
6. **조건**: 기계 부하가 높은 상태에서 쟀다. loadavg 1분 값이 측정 시작 10.42 · 최대 12.02 · 끝 12.02(코어 16). 숫자는 "다른 작업이 도는 개발 PC 기준" 이다.

## 근거
출처: `docs/perf/PERFORMANCE_BASELINE_20261204.json` (시험이 쓴 `apps/erp-server/build/perf/perf-20261204-192045.json` 사본). 아래 숫자는 모두 이 파일에서 뽑았다.

### 1. 실행 조건
| 항목 | 값 |
|---|---|
| 명령 | `~/atom-erp-kt/kgradle.sh :apps:erp-server:test -PincludePerf --tests 'com.atomeng.perf.*'` (Gradle 4분 29초, 시험 185.3 s) |
| 서버 | `@SpringBootTest(RANDOM_PORT)` · 프로필 local-noauth · outbox relay 등 스케줄러 켜짐(dev 서버와 같음) · 시험 JVM 힙 2 GB |
| DB | 성능 전용 내장 PostgreSQL 16.15(zonky) · `shared_preload_libraries=pg_stat_statements` · 같은 PC |
| 부하 도구 | 같은 JVM 의 JDK HttpClient(HTTP/1.1) · 사용자 50 스레드. 부하 도구와 서버가 CPU 를 나눠 쓴다 |
| 시간 | 시드 14.1 s → 예열 20 s(기록 안 함 · 10 s 동안 사용자 순차 투입) → 측정 150.4 s |
| think time | 100~500 ms 균등 |
| 기계 | 16 코어 · 메모리 62 GB(가용 18 GB). loadavg(1 · 5 · 15분) 시작 12.18 · 15.80 · 14.53 / 측정 시작 10.42 · 15.00 · 14.31 / 끝 12.02 · 12.75 · 13.49. 이 JVM CPU 평균 4.0 %(전체 코어 대비) |

### 2. 화면 구성(가중치)과 API
| 화면 | 가중치 | 부르는 API(역할) |
|---|---:|---|
| 대시보드 | 15 | `GET /core/projects/{id}` · `/cst/projects/{id}/evm` · `/profitability` (EXEC, 승인된 실행예산이 있는 프로젝트만) |
| 프로젝트 목록 | 15 | `GET /core/projects` (EXEC 전체 또는 PM 투입분, 반반) |
| 시설물 | 10 | `GET /fac/buildings` · `/{id}` · `/{id}/nodes` (PM) |
| FLD 동기화 push | 10 | `POST /fld/sync/push` — 새 결함 1건(DefectCreated + 폭 측정 2 op, ENG, 기기 50대) |
| FLD 동기화 pull | 10 | `GET /fld/sync/pull` limit 500 — 다섯 번에 한 번은 처음부터, 나머지는 이어서 (ENG) |
| 보고서 조회 | 10 | `GET /rpt/reports?projectId` · `/rpt/reports/{id}` (PM) |
| 미수 aging | 10 | `GET /cst/receivables/aging?asOf=오늘` (FIN) |
| 내 할 일 | 10 | 역할별 inbox — EXEC(예산 · 할인 · QAR) / PM(타임시트 · QAR) / QA(QAR) |
| 고객 포털 | 10 | `GET /ptl/me` · `/ptl/buildings` · `/ptl/reports` · `/ptl/notifications` (CUSTOMER, 합성 고객사) |

시작 전 스모크: 화면마다 1번 불러 모두 2xx 인지 assert 한다. 경로 · 권한이 틀리면 부하 전에 멈춘다.

### 3. 전체 결과
| 지표 | 값 | 뜻 |
|---|---:|---|
| 요청 수 | 49,195 | 측정 150.4 s 동안 |
| 오류 | 0 (0.00 %) | 상태 코드 전부 200. FLD push 결과 REJECTED(기능 오류)도 0 |
| throughput | 327.1 req/s | think time 이 정한 값(결론 4) |
| p50 · p95 · p99 · max | 1.0 · 5.4 · 9.9 · 136.2 ms | 평균 1.8 ms |

### 4. 느린 API 상위 10 (p95 큰 순)
| # | API | 요청 | p50 ms | p95 ms | p99 ms | max ms |
|---:|---|---:|---:|---:|---:|---:|
| 1 | GET /fld/sync/pull (처음부터) | 495 | 7.5 | 12.6 | 23.3 | 76.8 |
| 2 | GET /fld/sync/pull (이어서) | 2,037 | 5.9 | 11.1 | 20.3 | 93.8 |
| 3 | POST /fld/sync/push | 2,485 | 3.7 | 6.1 | 10.5 | 53.6 |
| 4 | GET /cst/projects/{id}/evm | 3,611 | 3.2 | 5.9 | 14.3 | 136.2 |
| 5 | GET /cst/projects/{id}/profitability | 3,611 | 2.1 | 4.8 | 13.5 | 98.9 |
| 6 | GET /core/projects (PM 투입분) | 1,823 | 1.2 | 2.1 | 4.4 | 15.2 |
| 7 | GET /core/projects (EXEC 전체) | 1,896 | 1.0 | 1.9 | 5.7 | 19.9 |
| 8 | GET /rpt/reports/{id} | 2,506 | 1.2 | 1.8 | 4.5 | 42.4 |
| 9 | GET /core/projects/{id} | 3,611 | 1.0 | 1.8 | 4.9 | 24.0 |
| 10 | GET /rpt/reports?projectId | 2,506 | 1.1 | 1.8 | 5.4 | 21.3 |

나머지 12개 API(시설물 · aging · inbox · 포털)는 p95 0.9~1.6 ms 다. 전체 22개 표는 JSON 의 `apis`.

### 5. 느린 SQL 상위 20 (측정 구간 총 실행 시간 순, pg_stat_statements)
측정 시작 때 `pg_stat_statements_reset()` 으로 시드 · 예열 통계를 지웠다. 시간 단위 ms.

| # | calls | total | mean | max | 무엇 |
|---:|---:|---:|---:|---:|---|
| 1 | 2,532 | 3,864.2 | 1.526 | 26.1 | FLD pull 본 조회 `fld.defect_event WHERE round_id · seq > · received_at <= ORDER BY seq LIMIT` (rows 922,031 = 호출당 평균 364행) |
| 2 | 2,532 | 1,427.2 | 0.564 | 12.2 | FLD pull 다음 페이지 확인 `EXISTS (… defect_event … received_at >)` |
| 3 | 3,611 | 582.1 | 0.161 | 2.9 | EVM: `cst.cost_ledger_entry` WBS 별 합계 |
| 4 | 4,970 | 580.5 | 0.117 | 1.0 | FLD push: `INSERT fld.defect_event … RETURNING seq` |
| 5 | 3,611 | 502.4 | 0.139 | 3.2 | 수익성: 원가 요소별 합계 |
| 6 | 3,611 | 472.9 | 0.131 | 2.2 | EVM: 실제원가 합계(기준일까지) |
| 7 | 2,547 | 405.4 | 0.159 | 15.7 | 미수 aging 함수 `cst.receivable_aging($1)` |
| 8 | 3,611 | 394.4 | 0.109 | 1.6 | 수익성: 원천별 합계 |
| 9 | 3,611 | 374.8 | 0.104 | 3.4 | EVM: 환산차(FX_REVAL) 합계(기준일까지) |
| 10 | 4,970 | 368.4 | 0.074 | 0.5 | FLD push: `INSERT fld.sync_op` |
| 11 | 3,611 | 344.7 | 0.095 | 5.5 | 수익성: 실제원가 · 투입 man-day |
| 12 | 3,611 | 294.6 | 0.082 | 4.6 | 수익성: 환산차 합계 |
| 13 | 3,611 | 285.3 | 0.079 | 7.6 | EVM 조회 때 `INSERT … cst.evm_snapshot … ON CONFLICT DO UPDATE` (결론 5) |
| 14 | 2,485 | 238.6 | 0.096 | 0.3 | FLD push: `INSERT fld.defect_current` |
| 15 | 2,485 | 218.3 | 0.088 | 17.6 | FLD push: `pg_advisory_xact_lock` (회차 단위 직렬화) |
| 16 | 2,485 | 210.7 | 0.085 | 2.0 | FLD push: `INSERT fld.measurement` |
| 17 | 2,435 | 156.7 | 0.064 | 0.3 | 고객 포털 시설물 목록(fac.building + 등급) |
| 18 | 21,666 | 139.7 | 0.006 | 0.4 | EVM: WBS 별 최근 진척률(요청당 6번) |
| 19 | 3,611 | 129.9 | 0.036 | 0.3 | EVM: 예산 줄 `cst.budget_line` |
| 20 | 2,485 | 124.8 | 0.050 | 1.9 | push 멱등 키 `INSERT core.idempotency_key ON CONFLICT DO NOTHING` |

전체 SQL 원문은 JSON 의 `pgStatStatements.top20ByTotalTime`.

### 6. DB 커넥션 대기
| 지표 | 값 | 뜻 |
|---|---:|---|
| 풀 최대 | 30 | application.yml `hikari.maximum-pool-size` |
| 사용 중 평균 · 최대 | 0.4 · 7 | 100 ms 표본 1,504번 |
| 기다린 스레드 평균 · 최대 | 0.0 · 0 | 기다린 표본 0 % |
| acquire 횟수 · 평균 | 55,447 · 0.001 ms | Micrometer `hikaricp.connections.acquire` 측정 구간 차이 |
| acquire max(최근 창) | 9.6 ms | Micrometer timer max 는 최근 몇 분 창 값이다 |
| acquire timeout | 0 | |

### 7. 데이터 양(측정 끝, `pg_stat_user_tables.n_live_tup` 상위)
`fld.defect_event` 5,549 · `fld.sync_op` 5,548 · `core.idempotency_key` 3,079 · `core.outbox_event` 2,968 · `fld.measurement` 2,780 · `fld.sync_batch` 2,775 · `fld.defect_current` 2,769 · `hrq.wage_month` 552 · `cst.budget_line` 63. 시드는 dev 서버 시드 전체 + 합성 청구 60건이다. FLD 표는 부하 중 push 로 커졌다. 프로젝트 · 보고서 · 시설물은 수 건~수십 건이다.

## 회귀 판정 기준 제안 (강제하지 않음)
같은 명령 · 같은 환경변수(기본값)로 다시 돌려 이 파일과 비교한다. 기계 loadavg 1분 값이 16(코어 수)을 넘으면 결과를 쓰지 않고 다시 돈다.
1. **오류**: 오류율 > 0.1 % 이거나 기능 오류(REJECTED) ≥ 1건 → 회귀.
2. **API 지연**: API 하나의 p95 가 `max(기준선 × 2, 기준선 + 20 ms)` 를 넘으면 회귀 후보. 두 번 다시 돌려 둘 다 넘으면 회귀. 이유: 같은 PC 의 다른 작업 때문에 p95 가 1~2배 흔들린다(이번은 1회 측정이라 흔들림 폭(CI)을 아직 모른다).
3. **전체 p99**: 기준선 9.9 ms → 50 ms 초과면 회귀 후보.
4. **커넥션 대기**: 기다린 표본 비율 > 1 % 또는 acquire timeout ≥ 1 → 회귀(풀 · 긴 트랜잭션 점검).
5. **처리량**: 같은 think time 에서 300 req/s 아래 → 회귀 후보(서버가 think time 보다 느려졌다는 뜻).
6. **SQL**: 상위 20 에 새 SQL 이 들어오거나, 같은 SQL 의 mean 이 3배 이상 → 확인(인덱스 · N+1).
CI 에 넣는다면 매 push 가 아니라 하루 1번 · 수동(`workflow_dispatch`)이 맞다. GitHub runner 는 성능 편차가 커서 2번 기준이 자주 흔들린다.

## 한계
- 시드 규모가 작다. FLD 이벤트 5천 건 · 프로젝트 수 건 · 청구 60건이다. 운영 규모(수십만 이벤트)에서는 pull · aging 이 더 느릴 수 있다.
- 부하 도구 · 서버 · DB 가 한 PC · 한 JVM 에 있다. 네트워크 지연이 없고, 부하 도구가 CPU 를 같이 쓴다.
- 1회 측정이다. p95 의 흔들림 폭(CI)을 모른다. 3회 이상 돌려야 폭을 적을 수 있다.
- 인증은 local-noauth(헤더)다. 운영의 JWT 검증 비용은 빠져 있다.
- think time 이 있는 closed model 이라 서버 포화점(최대 처리량)은 재지 않았다.

## 실행 방법
- `~/atom-erp-kt/kgradle.sh :apps:erp-server:test -PincludePerf --tests 'com.atomeng.perf.*'`
- 환경변수: `PERF_USERS`(50) · `PERF_WARMUP_SEC`(20) · `PERF_DURATION_SEC`(150) · `PERF_THINK_MIN_MS`(100) · `PERF_THINK_MAX_MS`(500) · `PERF_INVOICES`(60). 측정은 5분 이하로 둔다.
- 결과: `apps/erp-server/build/perf/perf-<시각>.json` · `.md`. 기준선을 바꿀 때는 이 문서와 `docs/perf/` JSON 을 같이 바꾼다.
- `-PincludePerf` 없이 `--tests 'com.atomeng.perf.*'` 를 주면 "No tests found" 로 실패한다. 기본 제외가 맞게 걸렸다는 뜻이다.

## 남은 일 · 사람 결정
- `GET …/evm` 이 조회마다 스냅샷을 UPSERT 하는 것을 둘지 — 사람 결정(CST 담당). 바꾸면 스케줄러만 쓰거나 하루 1번만 쓰게 할 수 있다.
- 큰 합성 데이터(FLD 이벤트 10만 · 청구 1만 · 프로젝트 500)로 다시 재기 — 시드 생성기 추가가 필요하다.
- 3회 반복 측정으로 흔들림 폭 적기.
- 회귀 기준을 CI(일 1회 · 수동)에 넣을지 — 사람 결정.

## 한 줄 요약
합성 시드 위에서 동시 사용자 50명이 9개 화면을 150초 동안 49,195번 불렀고 오류 0 · 전체 p95 5.4 ms · DB 연결 대기 0 이었으며, 가장 느린 곳은 FLD pull(p95 12.6 ms)이다.
