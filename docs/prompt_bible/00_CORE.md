# CORE 공통 플랫폼 — 프롬프트 세트
# CORE Common platform — prompt set

## 1. 배경 설명

- CORE 는 모든 업무 모듈이 함께 쓰는 바닥 기능이다. 고객 · 프로젝트 · 직원 · 투입 표와 공통 규칙을 맡는다.
- 안전진단 회사의 기록은 나중에 증거가 된다. 점검 사진 · 승인 기록 · 등급 이력은 바뀌면 안 된다. 그래서 CORE 가 지문(SHA-256) · 해시 체인 · append-only 트리거를 준다.
- 현장 태블릿은 통신이 자주 끊긴다. 같은 요청이 여러 번 온다. CORE 의 Idempotency-Key 가 한 번만 처리하게 한다.
- 모듈 사이 소식은 CORE 의 Outbox · Relay 가 나른다. 예: SAL 계약 서명 → `sal.contract.signed` → CST 실행예산 초안.
- 주는 것: 권한 판정(역할 12개 × 모듈 11개), problem+json 오류, 감사 로그, 첨부 저장. 받는 것: 각 모듈의 권한 시드 · 이벤트 발행 요청.

## 2. 현황

| 구분 | 끝난 것 (README §3 · §4 · §4-16 근거) | 남은 것 (README §7 근거) |
|---|---|---|
| 스키마 | `V0001__core_schema.sql`: client · employee · project · project_member · code · attachment · hash_anchor · audit_log(월 파티션) · doc_sequence. UUID v7(`UuidV7`, `core.uuid_generate_v7()`) | 5년 지난 파티션 아카이브(Step 6) |
| Outbox · Relay | `OutboxPublisher`(MANDATORY) · `OutboxRelay`(`FOR UPDATE SKIP LOCKED`, 백오프 5·2ⁿ초, 5회째 `outbox_dead`) · `V0051` 구독자별 전달 `core.outbox_delivery` · `ProcessedEvents` 멱등 소비 | 이벤트 JSON Schema(`contracts/events` 없음) · `outbox_pending` 게이지 · ShedLock 리더 선출 |
| 멱등 · 동시성 | `IdempotencyFilter` · `IdempotencyStore`(PK actor_id+key, 24시간, 5xx 미저장, CORE-428-001 · 409-010 · 422-009) · CMN-09 재반환 전 권한 재확인 · ETag/If-Match(412 CORE-412-001) | Redis 멱등 잠금(지금은 DB 행 잠금, §5-1) · 커서 페이징 · OpenAPI 스냅샷 diff |
| 권한 | `Role` 12개 · `@RequirePermission` · `core.role_permission` 시드(`tools/gen_role_permission_seed.py` → `V0002`) · `PermissionMatrixTest` 152건(132칸 + 커버리지 1 + HTTP 19) · `PermissionScopeDeclarationTest` · CMN-05 실패하는 쪽으로 닫힘 | ProjectScope Redis 캐시 · Keycloak 실제 import 검증(Step 4) |
| 오류 | `GlobalProblemHandler` · `ProblemFactory`(code · traceId · ko/en title) | — |
| 감사 · PII | `AuditLog` 해시 체인(prev_hash · row_hash) · `core.audit_verify_chain()` · `@Audited` · `@Pii` · `PiiMasking`(홍*동) · VIEW_PII 동기 기록 | 비동기 기록 · 파일 폴백 · `@Audited` 강제 ArchUnit 규칙 |
| 첨부 | presign → PUT → `:complete`, 해시 재계산(CORE-422-010) · `LocalFsObjectStorage`(WORM 모사) · prod S3 Object Lock(COMPLIANCE) 어댑터(CMN-07) · 50MB · MIME 허용 목록 | MinIO 로컬 스택 · 일일 해시 앵커 · RFC 3161 · 고아 객체 정리 · libvips 워커 |
| 보안 정책 | `docs/SECURITY_REVIEW_2026-10-19.md` §2 정책 결정 32건 적용(2026-10-26, README §4-16) · prod 기동 가드(`deploy/prod/run-erp.*`) | §11 남은 한계(CMN-09 행 검사 재실행 없음 · PTL-03 노드 메모리 속도 제한 · S3 256MB 상한) |
| 기반 | Gradle 멀티모듈 · Spring Modulith `ModularityTests` · `ArchitectureRulesTest` · `MigrationBaselineTest` · `MigrationUpgradePathTest` | docker compose 로컬 스택(Step 2) · 관측성(Step 13) · CI(Step 14, 저장소에 CI 파일 없음) · K3s 배포(Step 15) |

## 3. 용어 정리

| 용어 | 쉬운 뜻 | 어떻게 읽나 |
|---|---|---|
| Outbox | 업무 저장과 같은 트랜잭션에 이벤트 행을 적는 표 | 저장이 롤백되면 이벤트도 같이 사라진다 |
| Relay | Outbox 행을 꺼내 구독자에게 전달하는 배치 | `SKIP LOCKED` 로 여러 대가 같은 행을 집지 않는다 |
| DLQ (`outbox_dead`) | 5회 실패한 전달을 모아 두는 표 | `requeueDead()` 로 다시 보낸다 |
| Idempotency-Key | 쓰기 요청마다 붙이는 고유 키 머리글 | 같은 키 두 번째 요청은 `Idempotent-Replayed: true` |
| problem+json | RFC 7807 오류 응답 형식 | `code` 예: `CORE-409-010` = 모듈-HTTP-번호 |
| scope | 권한이 미치는 범위 | ALL · PROJECT · CLIENT · SELF. ALL 이 아니면 범위 선언 필수 |
| maker-checker | 만든 사람과 승인한 사람을 나누는 규칙 | 4-eyes 라고도 쓴다 |
| hash chain | 행마다 앞 행의 해시를 넣어 잇는 방식 | `prev_hash` → `row_hash`. 중간 변경이 검증에서 드러난다 |
| WORM | 한 번 쓰면 지우거나 바꿀 수 없는 저장 | prod 는 S3 Object Lock COMPLIANCE |
| PII masking | 개인정보를 일부 가린 값으로 기록 | 이름 `홍*동`. 원문은 감사 로그에 남기지 않는다 |
| baseline | 고정한 마이그레이션 목록과 sha256 | `db/migration-baseline.txt`, 고치지 않는다 |

## 4. 법령 · 업무 기준

| 기준 | 내용 | 시스템에서 쓰는 곳 | 확인 상태 |
|---|---|---|---|
| 개인정보 보호법 · 시행령 | 개인정보 처리 · 안전조치 의무 | `@Pii` · `PiiMasking` · VIEW_PII 감사 | ⚠️ 원문 확인 필요 |
| 개인정보의 안전성 확보조치 기준 (개인정보보호위원회 고시) | 접속기록 보관 · 점검 기간 | audit_log 보관 기간 · 파티션 아카이브 | ⚠️ 원문 확인 필요 (보관 기간 숫자를 기억으로 쓰지 않는다) |
| 설계 NFR-CORE-07 | 감사 로그 5년 보관 | audit_log 월 파티션 | 설계 값. 법정 기간과 같은지 ⚠️ 확인 필요 |
| 시설물안전법 · 건축물관리법의 기록 보존 규정 | 점검 · 진단 결과와 근거 자료 보존 | 첨부 WORM 보관 기간 · Object Lock retention | ⚠️ 원문 확인 필요 |
| 국세기본법 · 부가가치세법 장부 · 세금계산서 보존 | 거래 증빙 보존 | CST 청구 · 전표 첨부 보관 기간 | ⚠️ 원문 확인 필요 |
| 전자문서 및 전자거래 기본법 | 전자문서 보관의 효력 | 발행본 SHA-256 · WORM | ⚠️ 원문 확인 필요 |
| KWCAG 2.2 (한국형 웹 콘텐츠 접근성 지침) | 웹 접근성 | apps/erp-web (14_WEB) | ⚠️ 원문 확인 필요 |
| 사내 정책 32건 | 승인자 · 범위 · 4-eyes 결정 | `docs/SECURITY_REVIEW_2026-10-19.md` §2 | 2026-10-26 사용자 승인으로 적용 |

규칙: 보관 기간 · 접속기록 항목 같은 숫자는 프롬프트가 원문을 확인하게 한다. 확인한 값은 설정 키 또는 규칙 시드에 `effective_from` · 근거 조문 문자열 · 확인자 · 확인일과 함께 넣는다.

## 5. 결론

1. 지울 수 없는 기록(audit_log · attachment.sha256 · 발행본)은 서비스 코드가 아니라 **DB 트리거**로 막는다. 시험은 직접 UPDATE 가 실패하는지 본다.
2. 권한은 **시드 한 곳**(`core.role_permission`)에서만 준다. 132칸 전수 시험과 범위 선언 시험이 통과해야 끝이다.
3. 판정할 수 없는 범위는 **거부**한다(CMN-05). 새 엔드포인트도 이 원칙을 따른다.
4. 모듈 사이 소식은 **Outbox 하나**로만 보낸다. 소비자는 `core.processed_event` 로 멱등이다. 구독자마다 따로 재시도한다(CMN-14).
5. 운영은 `deploy/prod/run-erp.*` 로만 켠다. 기본 비밀번호 · 스텁 어댑터 · 임시 폴더 증거 저장소면 기동을 거부한다.

## 6. 프롬프트 세트

### P1. 현행 업무(As-Is) 인터뷰 질문지

| 역할 | 질문 | 왜 묻나 |
|---|---|---|
| EXEC | 승인은 지금 누가 어떤 순서로 하나 (할인 · 계약 · 예산 · 보고서) | 4-eyes 대상 목록 · 승인 역할 |
| EXEC | 한 사람이 두 역할(예: 영업 + 임원)을 겸하는 경우가 있나 | 다중 역할 직무 분리(SAL-06) |
| ADMIN | 직원 입사 · 퇴사 · 부서 이동은 어디에 먼저 적나 | employee 원천 · HRQ 동기화 |
| ADMIN | 고객사 정보는 누가 등록하고 누가 고치나 | client 쓰기 권한 |
| ADMIN | 고객사 하나가 여러 건물 · 여러 관리주체를 가지나 | client · site 관계 |
| PM | 프로젝트 투입은 누가 정하나. 기간이 바뀌면 누가 고치나 | project_member 권한(CORE-02) |
| PM | 현장에서 통신이 끊긴 채 일하는 시간은 하루 몇 시간인가 | 멱등 키 보관 시간 · 오프라인 허용 오차 |
| ENG | 현장 사진은 어떤 기기로 찍고, 언제 어디로 옮기나 | 첨부 업로드 경로 · 크기 상한 |
| ENG | 사진 원본을 사람이 편집하는 경우가 있나 | 원본 · 편집본 분리, SHA-256 기준 |
| QA | 보고서 근거 자료를 몇 년 뒤에 다시 찾은 적이 있나 | WORM 보관 기간 |
| AUDITOR | 감사 때 "누가 언제 무엇을 봤나" 를 요구받은 적이 있나 | VIEW_PII 감사 범위 |
| AUDITOR | 개인정보 조회 기록을 몇 년 보관하라고 들었나 | 보관 기간 (원문 확인 필요) |
| SYSADMIN | 지금 백업은 무엇을 어디에 하나. 복구 시험을 한 적이 있나 | Step 15 RPO · RTO |
| SYSADMIN | 외부에서 접속하는 사용자(고객 · 협력사)는 몇 명인가 | 포털 realm · 계정 관리 |
| FIN | 오류 화면을 캡처해 보낼 때 무엇이 보이면 원인을 찾기 쉬운가 | problem+json code · traceId 표시 |

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: docs/process/raw/<날짜>_core.md (위 질문 15개에 대한 인터뷰 메모). 사람 이름 · 연락처는 역할 이름으로 바꾼 상태.
규칙: PROMPT_BIBLE §5-1 형식. 인터뷰에 없는 단계를 지어내지 않는다. 추측은 "확인 필요".
  승인 · 투입 · 보관 기간에 대한 답은 "누가 · 무엇을 보고 · 어디에 적나" 칸을 반드시 채운다.
만들 것: docs/process/ASIS_CORE.md — 배경 · 현재 순서표 · 쓰는 문서 · 문제 · 예외(겸직 · 대리 승인 · 퇴사자 기록) ·
  확인 못 한 것 · mermaid flowchart 1개. 끝에 "설계 결정 후보" 표 | 질문 | 답 요지 | 바꿀 곳(role_permission · 설정 키 · 트리거) |.
끝 조건: 모든 단계에 "누가" 와 "어디에 적나" 가 있다. 마지막 줄에 확인 필요 항목 수.
```

### P2. 사용자 업무 매뉴얼

역할별 할 일 (CORE 화면을 쓰는 역할만):
- EXEC · ADMIN: 프로젝트 투입 지정(RESP · PART · QA · SUPPORT), 고객사 조회.
- PM: 자기 프로젝트에 PART · QA · SUPPORT 투입(본인 · RESP 지정 불가, CORE-403-011).
- AUDITOR: 감사 로그 조회 · 해시 체인 검증 결과 확인.
- SYSADMIN: DLQ 확인 · 재전송, 운영 기동 점검.
- 모든 역할: 오류 토스트의 code · traceId 를 문의에 붙인다.

체크리스트 씨앗 (한 줄 = E2E 1개):
1. EXEC 가 프로젝트에 RESP 를 지정하면 투입 목록에 보이고 `pmId` 가 채워진다.
2. PM 이 자기 자신을 RESP 로 지정하면 403 CORE-403-011 이 보인다.
3. ENG 가 투입되지 않은 프로젝트를 열면 403 CORE-403-002 안내가 화면 안에 보인다.
4. 같은 저장 버튼을 두 번 눌러도 한 건만 생긴다(두 번째 응답 `Idempotent-Replayed`).
5. 두 사람이 같은 행을 고치면 늦은 쪽에 412 CORE-412-001 과 "다시 읽기" 가 보인다.
6. 해시가 다른 사진 업로드는 422 CORE-422-010 으로 거부된다.
7. 50MB 를 넘는 첨부는 업로드 전에 거부된다.
8. 개인정보 화면을 열면 감사 로그에 VIEW_PII 1건이 남고 이름은 가려져 있다.
9. CUSTOMER 계정이 `/api/v1/ptl/**` 밖을 부르면 403 CORE-403-010.
10. SYSADMIN 이 DLQ 1건을 재전송하면 구독자 한 곳에만 다시 간다.
11. 감사 로그 체인 검증이 "끊김 0" 으로 나온다.

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: docs/process/ASIS_CORE.md, README.md §3 · §4 · §4-16, 위 체크리스트 씨앗 11줄.
규칙: PROMPT_BIBLE §5-2 형식. 아직 화면이 없는 동작(DLQ 재전송 화면 · 감사 로그 조회 화면 · 체인 검증 화면)은 "(구현 예정)".
  역할 코드는 common-identity Role enum 의 12개만 쓴다(EXEC · SALES · PM · ENG · QA · ADMIN · LABELER · CUSTOMER ·
  SYSADMIN · EMPLOYEE · FIN · AUDITOR). 없는 역할(HR 등)을 만들지 않는다.
만들 것: docs/manual/CORE.md — 역할별 할 일표 · 화면 목록 · 오류 번호 표 · As-Is 대응표 · 되돌리기 규칙 · 20분 체크리스트 · 피드백 표.
끝 조건: 체크리스트 줄마다 TC-CORE 번호 또는 정책 ID(예: CORE-02 · CMN-09) 또는 "새 규칙 필요" 가 붙어 있다.
```

### P3. 설계 맞추기

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: Notion 00 공통 https://app.notion.com/p/3fa6585be6ea81e2aab2d805dd793360 ,
  00-IMPL https://app.notion.com/p/3fa6585be6ea81f5a8e0cbbbee406d96 , docs/manual/CORE.md,
  docs/SECURITY_REVIEW_2026-10-19.md §2 · §11, README §3 · §5(편차 1~14).
규칙: 매뉴얼에 없는 기능은 넣지 않고 "매뉴얼 추가 필요" 로 적는다. 정책 32건은 §2 표에서 ID 를 직접 세어 옮긴다.
  (README §4-16 의 모듈별 건수 합과 §2 표 행 수가 다르면 차이를 표로 적고 멈춘다. 숫자를 맞추려고 지어내지 않는다.)
만들 것: docs/CORE_DESIGN.md
  1) 데이터: core 표 목록 · 불변 대상(audit_log · attachment.sha256 · hash_anchor) · 트리거 이름
  2) 상태 전이: 첨부(PENDING → COMPLETED → LINKED), outbox_delivery(PENDING → DELIVERED / DEAD)
  3) 업무 규칙 BR-CORE-001~ (12~16개): 규칙 · 이유 · 위반 오류 코드. 씨앗:
     멱등 키 24시간 · 5xx 미저장 · 같은 키 다른 본문 422-009 · 처리 중 409-010 · 키 없음 428-001 /
     If-Match 불일치 412-001 / ALL 아닌 권한은 범위 선언 / 판정 불가 범위 403-002 / 포털 주체는 ptl 경로만 403-010 /
     PM 의 RESP · 본인 투입 금지 403-011 / 첨부 해시 불일치 422-010 / audit_log append-only / VIEW_PII 동기 기록(fail-closed) /
     구독자별 재시도 · 5회 DLQ / 재반환 전 권한 재확인(CMN-09)
  4) 권한표: 12역할 × 11모듈 = 132칸(permission-matrix-8.2.csv) + 정책 덮어쓰기 csv(permission-policy/*.csv) 설명
  5) 정책 결정 표: | ID | 결정 | 시행 위치(코드 · 마이그레이션) | 회귀 시험 이름 |
  6) 이벤트: core 가 내는 것(core::api 에 실제로 있는 것만, 예: ProjectCreatedEvent) · 이벤트 JSON Schema 계획(contracts/events)
  7) 외부: Keycloak realm 2개(atom-internal · atom-portal) · S3 Object Lock
끝 조건: 매뉴얼 체크리스트 모든 줄이 TC-CORE 또는 정책 회귀 시험 1개 이상과 연결된다.
```

### P4. 구현 Step 프롬프트 (00-IMPL Step 번호)

Step 목록과 상태 (Notion 00-IMPL 진척 2026-10-19 + README §3 · §7 · §4-16):

| Step | 이름 | 상태 |
|---|---|---|
| 0 | 사전 준비(도구 버전 · 공공 API 키 신청) | 확인 필요 |
| 1 | Gradle 멀티모듈 · Spring Modulith | 끝남 |
| 2 | docker compose 로컬 스택 | 다음 |
| 3 | core 스키마 · BaseEntity · UUID v7 | 끝남 |
| 4 | Keycloak · RBAC · 행 수준 권한 | 대부분 끝남 (Redis 캐시 · import 검증 남음) |
| 5 | problem+json · 멱등 · ETag · 페이징 | 대부분 끝남 (커서 페이징 · OpenAPI 남음) |
| 6 | 감사 로그 | 대부분 끝남 (비동기 · 아카이브 남음) |
| 7 | Outbox · Relay · 멱등 소비 | 대부분 끝남 (JSON Schema · ShedLock 남음) |
| 8 | 첨부 · SHA-256 · 해시 체인 · 일일 앵커 | 일부 (MinIO · 앵커 남음) |
| 9 | 규칙 테이블 엔진 core.rule_set | 일부 (PostGIS 프로필에만 있음, 모듈은 자체 유효기간 표) |
| 10 | React 앱 셸 | 14_WEB 에서 다룸 |
| 11 | Flutter 앱 셸 | 다음 (FLD 문서 범위) |
| 12 | FastAPI AI 스켈레톤 | AIP 문서 범위(`services/aip-worker`) |
| 13 | 관측성 | 다음 |
| 14 | CI 파이프라인 | 다음 (저장소에 CI 파일 없음) |
| 15 | 배포 · 백업 · DR | 다음 (`deploy/prod/run-erp.*` 기동 가드만 있음) |

#### P4-1 · P4-3. 멀티모듈 · core 스키마 (끝남 — 다시 만들 때 쓰는 프롬프트)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: Notion 00 §7.2 DDL, README §1 · §2-1 · §3.
규칙: 공통 라이브러리(common-*)는 com.atomeng.erp.. 를 import 하지 않는다(ArchUnit R1). 마이그레이션 하나 V0001__core_schema.sql.
만들 것: common-core(UuidV7 · BaseEntity 공통 6컬럼 · 오류 코드 · CurrentActor) · modules/core 스키마 ·
  `core.uuid_generate_v7()` · append-only 트리거(audit_log · attachment.sha256) · doc_sequence.
시험: CoreMigrationTest(TC-CORE-007 sha256 직접 UPDATE 실패), ModularityTests, ArchitectureRulesTest 위반 픽스처 음성 시험.
끝 조건: ./gradlew :modules:core:test 와 ./gradlew :apps:erp-server:test --tests '*ModularityTests*' 통과.
```

#### P4-4. 인증 · 인가 · 권한표 132칸 (대부분 끝남 — 다시 만들 때 쓰는 프롬프트)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: permission-matrix-8.2.csv(12역할 × SAL · FAC · HRQ · EQP · FLD · RPT · QAR · CST · PTL · DEM · AIP),
  README §5-11(◐ 셀 해석 규칙), apps/erp-server/src/test/resources/permission-policy/*.csv.
규칙: 권한 문자열 <모듈>:<자원>:<동작>. 시드는 tools/gen_role_permission_seed.py 로만 만든다(손으로 SQL 쓰지 않음).
  ◐ 셀 = 범위 있는 권한(CUSTOMER → CLIENT, 본인 시간 · 경비 · 라벨 → SELF, 그 외 PROJECT).
  ALL 이 아닌 권한의 엔드포인트는 projectIdParam · scopeResolver · scopeCheckedInService 중 하나를 선언한다.
만들 것: Role enum · JwtAuthConverter(roles · eid · cid) · @RequirePermission · RequirePermissionAspect(실패하는 쪽으로 닫힘) ·
  ScopeResolver SPI(없는 자원 404) · PortalRealmRestrictionFilter · Keycloak realm JSON(사용자 · 비밀값 없음).
시험: PermissionMatrixTest(132칸 + 커버리지 + HTTP 프로브), PermissionScopeDeclarationTest, PermissionFailClosedTest,
  AuthorizationIntegrationTest(TC-CORE-001), KeycloakRealmExportTest.
끝 조건: ./gradlew :apps:erp-server:test --tests '*Permission*' --tests '*AuthorizationIntegrationTest*' 통과, 칸 수 132 출력.
```

#### P4-4b. ProjectScope 캐시 · Keycloak import 검증 (다음)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: README §7 Step 4 마무리, §5-12(조건부 OTP), deploy/keycloak/README.md.
규칙: 캐시가 없거나 Redis 가 꺼져도 판정은 DB 로 한다(실패하는 쪽으로 닫힘). 투입 변경 이벤트로 캐시를 지운다.
  Redis 는 Step 2 로컬 스택이 생긴 뒤에만. 그 전에는 포트와 메모리 구현만 만든다.
만들 것: ProjectScopeCache 포트 · core 투입 변경 이벤트(core.<대상>.<과거형> 규칙으로 이름 정함) · 무효화 리스너 ·
  Keycloak 실제 import 스크립트(로컬 전용) · mfa-required 복합 역할 검증 절차 문서.
시험: 투입 해제 직후 같은 요청 403, 캐시 장애 시 DB 판정, 이벤트 재배달 멱등.
끝 조건: [공통 끝 조건] + 새 시험 통과. Keycloak import 는 사람이 로컬에서 돌릴 명령만 적는다.
```

#### P4-5. API 표준 (대부분 끝남 · 커서 페이징 · OpenAPI 다음)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: Notion 00 §9, common-web(IdempotencyFilter · IfMatch · GlobalProblemHandler), README §5-1.
규칙: 쓰기 API 는 Idempotency-Key 필수. 재반환 전에 권한을 다시 본다(CMN-09). 바이너리 응답은 저장하지 않는다.
  본문 상한 초과 413 CORE-413-001. BigDecimal 은 |scale| ≤ 50 · 유효숫자 ≤ 64(CMN-01).
만들 것(다음): 커서 페이징(정렬 키 + UUID v7 tie-break, 잘못된 커서 400) · springdoc OpenAPI 스냅샷 파일과 diff 시험.
시험: IdempotencyIntegrationTest(TC-CORE-002 · cmn09), OptimisticLockIntegrationTest(TC-CORE-003), ProblemJsonIntegrationTest,
  새 커서 시험(경계: 빈 페이지 · 같은 시각 행 · 삭제된 커서 행), OpenAPI diff 시험(엔드포인트가 늘면 스냅샷 갱신 요구).
끝 조건: ./gradlew :apps:erp-server:test --tests '*Idempotency*' --tests '*ProblemJson*' --tests '*OpenApi*' 통과.
```

#### P4-6. 감사 로그 · PII 가림 (대부분 끝남 · 비동기 · 아카이브 다음)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: common-audit(AuditLog · AuditAspect · Audited · PiiMasking), README §3 Step 6 행, §4 TC-CORE-010.
규칙: VIEW_PII 는 업무 트랜잭션 안에서 동기 기록, 실패하면 조회도 실패. 감사 JSON 에 원문 PII 금지(이름 홍*동).
  보관 기간은 기억으로 정하지 않는다. 개인정보 안전성 확보조치 기준 원문을 확인하고 설정 키
  atom.audit.retention 에 값 · 근거 문자열 · 확인일을 적는다. 확인 전에는 설계 값(5년)을 "⚠️ 예시" 로 둔다.
만들 것(다음): 비동기 기록(일반 쓰기 감사만, VIEW_PII 는 동기 유지) · 파일 폴백 · `@Audited` 누락을 잡는 ArchUnit 규칙 ·
  보관 기간 지난 파티션 아카이브(삭제 전 해시 앵커 기록, 실제 삭제는 사람 승인 뒤).
시험: AuditPiiIntegrationTest(TC-CORE-010), 체인 검증 core.audit_verify_chain() 끊김 0, 폴백 파일 재적재 뒤 체인 연속.
끝 조건: ./gradlew :apps:erp-server:test --tests '*Audit*' 통과.
```

#### P4-7. Outbox · Relay · 이벤트 계약 (대부분 끝남 · JSON Schema · ShedLock 다음)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: common-events(OutboxPublisher · OutboxRelay · ProcessedEvents), V0051 outbox_delivery, README §4-16 CMN-14.
규칙: 이벤트 이름 <모듈>.<대상>.<과거형>. 이벤트 1건 = 트랜잭션 1개. 소비자는 core.processed_event 로 멱등.
  payload 에 PII · 카드번호 · 계좌 원문 금지.
만들 것(다음): contracts/events/<이벤트 이름>.schema.json(모든 *Events 레코드에서 생성 또는 손으로 작성) ·
  발행 시 schema 검증 시험 · outbox_pending 게이지 · ShedLock 리더 선출(여러 대 실행 시 폴링 한 대).
시험: OutboxIntegrationTest(TC-CORE-004 롤백 · 005 재기동 · cmn14 구독자별 DLQ), 모든 이벤트 레코드 ↔ schema 1:1 시험.
끝 조건: ./gradlew :apps:erp-server:test --tests '*Outbox*' --tests '*EventSchema*' 통과, schema 파일 수 = 이벤트 레코드 수.
```

#### P4-8. 첨부 · 해시 체인 · 일일 앵커 (일부 끝남 · 다음)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: common-evidence(ObjectStorage · LocalFsObjectStorage · HashChain · ThumbnailGenerator), AttachmentService, README §5-13 · 14.
규칙: 서버가 SHA-256 을 다시 계산한다. 다르면 422 CORE-422-010, 임시 객체 삭제. 원본은 WORM 에만.
  prod 는 atom.evidence.store=s3 + Object Lock COMPLIANCE. retention 기간은 §4 표 원문 확인 뒤 설정 키로.
만들 것(다음): MinIO 어댑터(로컬 스택) · 일일 해시 앵커 배치(hash_anchor, 전날 체인 끝 해시) · RFC 3161 타임스탬프 포트(스텁 먼저) ·
  고아 객체 정리 배치(DB 행 없는 WORM 객체 목록만 만들고 삭제하지 않음) · S3 256MB 상한 해소(멀티파트).
시험: AttachmentIntegrationTest(TC-CORE-006 · 009), 앵커 재계산 일치, 고아 목록 시험.
끝 조건: ./gradlew :apps:erp-server:test --tests '*Attachment*' --tests '*HashAnchor*' 통과.
```

#### P4-9. 규칙 테이블 엔진 (일부 · 다음)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: Notion 00-IMPL Step 9, README §5-2 · §5-22(SAL 은 fee_rule_set 자체 표) · RPT rule_set 트리거 편차.
규칙: 법령 값은 코드에 쓰지 않는다. effective_from · effective_to · status(DRAFT · ACTIVE) · legal_reference · verified_by · verified_on.
  ACTIVE 기간 겹침 금지(btree_gist 없으면 트리거). 조회는 asOf 로만. verified_by NULL 이면 화면에 "⚠️ 예시" 표시.
만들 것: core::api RuleSetQuery(asOf) 포트 + 기본 프로필용 트리거 구현. 모듈 자체 표(SAL fee_rule_set · FAC inspection_cycle_rule)를
  바로 옮기지 않는다. 옮길지는 docs/CORE_DESIGN.md 에 장단점 표로 적고 사람이 정한다.
시험: 기간 겹침 거부(TC-CORE-008 의 기본 프로필판), asOf 경계일 전 · 후.
끝 조건: [공통 끝 조건] + 새 시험 통과.
```

#### P4-2 · P4-13 · P4-14 · P4-15. 로컬 스택 · 관측성 · CI · 배포 (다음)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: Notion 00-IMPL Step 2 · 13 · 14 · 15, deploy/prod/*, README §7.
규칙: 비밀값은 파일에 쓰지 않는다(.env.example 만). Docker 가 없는 PC 에서도 기존 시험(embedded-postgres)은 그대로 돈다.
  CI 는 GitHub 저장소 기준으로 쓴다(Notion 의 GitLab 표기와 다르면 docs/CORE_DESIGN.md §편차에 적는다).
만들 것: deploy/local/docker-compose.yml(PostgreSQL+PostGIS · Keycloak · Redis · MinIO · Gotenberg) · PostGIS 프로필 시험 상시화 ·
  OpenTelemetry traceId 를 problem+json traceId 와 같게 · CI 워크플로 초안(빌드 · Modularity · 시험 · npm typecheck/test) ·
  백업 · 복구 절차 문서(RPO · RTO 는 Notion 설계 값을 "목표" 로만 적음).
끝 조건: docker 없이 ./gradlew build 가 전과 같이 통과. compose 와 CI 는 사람이 돌릴 명령 목록만 PR 설명에.
```

### P5. golden · 시험 프롬프트

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: apps/erp-server/src/test/java/com/atomeng/erp/ 의 CORE 시험, permission-matrix-8.2.csv.
규칙: CORE 에는 금액 계산이 없다. golden 대신 "독립 해석기" 를 쓴다: 권한표 CSV 를 Java 시험 안 별도 해석기로 읽어 시드 결과와 칸마다 비교.
만들 것: 아래 시험 목록이 모두 있는지 표로 확인하고, 없는 것만 추가한다.
  경계값: 멱등 키 23:59 · 24:01 경과 / 본문 51MB 경계 / 첨부 50MB 경계 / BigDecimal scale 50 · 51
  불변 트리거: audit_log UPDATE · DELETE · TRUNCATE / attachment.sha256 UPDATE / 발행본 표(각 모듈) — 모두 restrict_violation
  권한: 132칸 전수 + 정책 덮어쓰기 + CUSTOMER 경로 제한 + 범위 미선언 엔드포인트 0건
  멱등 재전송: 같은 키 같은 본문 3회 → 1건 / 같은 키 다른 본문 → 422-009 / 처리 중 → 409-010 / 권한 회수 뒤 재전송 → 403
  동시성: If-Match 동시 2요청 → 200 · 412 / Relay 2대 동시 → 중복 전달 0
  체인: 중간 행 변조 → audit_verify_chain 이 그 행 번호를 보고
끝 조건: ./gradlew :apps:erp-server:test --tests '*Permission*' --tests '*Idempotency*' --tests '*Outbox*' --tests '*Attachment*' --tests '*Audit*'
  통과. 표의 "없음" 칸 0개.
```

### P6. 현장 시험 · 피드백

20분 시험 체크리스트:
1. 화면 머리줄의 판(커밋)을 적는다.
2. 다른 역할 사용자로 바꿔 같은 프로젝트를 연다. 보이는 것 · 막히는 것을 적는다.
3. 저장 버튼을 빠르게 두 번 누른다. 한 건만 생기는지 본다.
4. 두 창에서 같은 행을 고친다. 늦은 창의 안내 문장을 적는다.
5. 오류 토스트의 code · traceId 를 복사해 피드백 표에 붙인다.
6. 사진 1장을 올리고 지문(SHA-256) 표시를 확인한다.
7. 개인정보 화면을 열고, 감사 담당에게 기록이 보이는지 확인한다.
8. 내 할 일에서 내가 만든 건이 빠져 있는지 본다.

피드백 질문:
- 오류 안내 문장만 보고 다음 행동을 알 수 있었나.
- 겸직(두 역할) 사용자가 막혀서 일을 못 한 곳이 있었나.
- 대리 승인 사유를 적는 칸이 업무에 맞나.
- 사진 업로드 크기 상한(50MB)에 걸린 적이 있나.

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: 위 체크리스트 8줄 · 질문 4개, atom_erp/docs/pilot.md 형식.
규칙: PROMPT_BIBLE §5-6. 실제 자료는 현장 PC 에서 tools/pii_sanitize.py 절차로 가린 뒤에만. 저장소에는 올리지 않는다.
만들 것: docs/pilot/CORE_<날짜>.md — 준비 · 체크리스트 · 피드백 표 | # | 하려던 일 | 막힌 곳 | 바라는 것 | 판 | · 알려 둘 한계(§2 남은 것).
끝 조건: 체크리스트 9줄 이하, 줄마다 기대 결과 1문장.
```

## 7. 근거

- `README.md` §1(모듈 구성) · §2-1(마이그레이션 규칙, 다음 번호는 저장소에서 직접 확인 — 2026-11-29 브랜치에 V0052~V0057 있음) · §3 · §4(TC-CORE) · §4-16 · §5(편차 1~14) · §7.
- `docs/PROMPT_BIBLE.md` §5-0 · §5-5-0. `docs/SECURITY_REVIEW_2026-10-19.md` §0 · §1 · §2 · §11.
- Notion 00 공통 https://app.notion.com/p/3fa6585be6ea81e2aab2d805dd793360 · 00-IMPL https://app.notion.com/p/3fa6585be6ea81f5a8e0cbbbee406d96 (Step 0~15, 진척 2026-10-19).
- 코드: `common/common-identity/.../Role.java` · `common/common-events/` · `common/common-audit/` · `common/common-evidence/` ·
  `modules/core/src/main/resources/db/migration/core/` · `tools/gen_role_permission_seed.py` · `apps/erp-server/src/test/java/com/atomeng/erp/` ·
  `deploy/keycloak/` · `deploy/prod/`.

한 줄 요약: CORE 프롬프트 세트는 멱등 · Outbox · 132칸 권한 · 감사 체인 · WORM 첨부를 다시 만드는 방법과 남은 Step 2 · 4 · 5 · 6 · 7 · 8 · 9 · 13~15 를 끝 조건과 함께 고정한다.
