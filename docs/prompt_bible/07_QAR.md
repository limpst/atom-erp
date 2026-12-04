# QAR 품질 · 검토 — 프롬프트 세트
# QAR Quality review — prompt set

작성 2026-11-29 · 근거 README §1 · §4-8 · §5-24 · §7, Notion 07-IMPL (Step 0~12), 코드 `modules/qar/`

## 1. 배경 설명
- 안전진단 보고서는 발행 전에 사내 검토를 거친다. 작성자가 먼저 스스로 보고, 품질 담당(QA)이 보고, 책임기술자가 최종 승인한다.
- 사람 검토는 숫자 불일치 · 근거 없는 등급 · 검교정 끝난 장비 같은 실수를 놓치기 쉽다. QAR 은 이것을 규칙(AUTO-CHECK)으로 먼저 걸러 낸다.
- QAR 은 검토 흐름을 상태 전이표로 고정하고, 만든 사람이 자기 보고서를 승인하지 못하게 한다(직무 분리).
- 받는 것: rpt::api `RptRevisionQuery`(리비전 · 본문 · 앵커 · 섹션 편집자). 주는 것: `qar.review.approved/rejected` → RPT 발행 게이트, `qar.review.escalated` · `qar.ai-finding.decided`.
- AI 검토는 로컬 vLLM 으로 돌고, 실제 문장 인용이 없는 AI 지적은 버린다(CitationGuard).

## 2. 현황

| 구분 | 끝난 것 (README §4-8 근거) | 남은 것 (README §7 근거) |
|---|---|---|
| 스키마 | `V0023` 18개 표 · `qar.fn_waiver_only_warning` · `qar.fn_append_only` · `V0024` 워크플로우 2종 · 규칙 세트 2025.1/2026.1 × 15종 · 체크리스트 10문항(⚠️ 예시) · `V0025` · `V0037` | 외부 평가 · 개선 과제 · 품질 지표 표(Step 11 · 12) |
| 워크플로우 | `TransitionTable` 7 상태 × 9 명령 중 허용 10건 · 가드 13종 · If-Match(`QAR-409-004`) · 4라운드 `qar.review.escalated` | Step 6 SLA 영업일 캘린더 · 임박/초과 알림(reason=SLA) |
| AUTO-CHECK | `AutoCheckEngine` 규칙별 10초 · 15종 · 제출 때 `rule_versions` 고정 · 결과 append-only · Waiver 2인 | `hrq.credential.expired` · `eqp.calibration.expired` 구독 재실행, `QarEvidencePort` 실제 연결, 규칙별 오탐률, 체크리스트 엑셀 업로드/승인/배포 |
| SoD · 배정 | `AssignmentService` 제외 규칙 · 점수(0.45 · 0.35 · 0.10 · 0.10) · 위반 403 `QAR-403-001` + 별도 트랜잭션 감사 | HRQ 휴가 반영 배정 |
| 코멘트 | TEXT_RANGE quote 검증(`QAR-422-003`) · SECTION 폴백 · BR-QAR-004 · `AnchorResolver`(OK · REMAPPED · LOST) | Step 10 simhash 재매핑 · 라운드 diff |
| AI 검토 | `ai_review_job` deadline 10분 · TIMEOUT → "AI 검토 미수행" · CitationGuard 7개 사유 | Step 9 섹션 분할 호출 · 토큰 상한 · Resilience4j · DUPLICATE_OF_AUTOCHECK · 정밀도 지표 |
| 승인 게이트 | QAR 승인 전 RPT 발행 409 → 승인 뒤 200(통합 시험) · REOPEN_FOR_CORRECTION | Step 8 step-up 인증(acr loa2 · auth_time 5분) · HRQ `QualificationQuery.asOf` 실제 연결 |
| 화면 | 없음(`apps/erp-web/src/features` 에 qar 폴더 없음) | SCR-QAR-01~08 |
| AI 검토 화면 (2026-12-03) | `V0063` `qar.ai_finding_note`(조치 메모, append-only 트리거) · `qar.ai_review_job` + `rerun_reason` · `rerun_requested_by` · API `GET /api/v1/qar/rounds/{roundId}/ai-review` · `POST /ai-findings/{id}/notes` · `POST /rounds/{roundId}/ai-rerun`(QA_REVIEWING 중 같은 라운드 다시 검토, 상태 안 바꿈) · 권한 기존 `qar:suggestion:read · decide` · `qar:ai-job:run` · 코드 `AiReviewBoardController` · `AiReviewBoardService` | 다시 검토 횟수 상한 · 정밀도 지표 |
| 묶음 W (2026-12-04) | `V0083` `qar:suggestion:read` + PM · ENG(PROJECT) · SYSADMIN(ALL) — AI 검토 결과 조회만(`/rounds/{id}/ai-review` · `/ai-findings` 는 `scopeCheckedInService`) · 새 API `GET /api/v1/qar/inbox/ai-decisions`(`qar:suggestion:decide`, 현재 라운드 QA 담당의 미결정 AI 지적 수) · 자동검사 물량표 비교를 언어 무관 코드로(rpt::api `Block.rowCodes`, en 리비전 AC-NUM-002 오탐 해소) | — |

## 3. 용어 정리

| 용어 | 쉬운 뜻 | 어떻게 읽나 |
|---|---|---|
| review · round | 보고서 한 건의 검토 · 그 검토의 한 회차 | 반려 뒤 재제출하면 새 round |
| 전이표 (transition table) | (지금 상태, 명령) → 다음 상태 · 가드 · 효과 표 | 표에 없는 조합은 409 `QAR-409-001` |
| guard | 전이 전에 반드시 맞아야 하는 조건 | 하나라도 틀리면 409 `QAR-409-002` + violations |
| AUTO-CHECK | 보고서를 규칙으로 자동 검사하는 것 | AC-NUM-001 같은 규칙 번호 |
| BLOCKING · WARNING | 제출을 막는 지적 · 막지 않는 지적 | BLOCKING 은 waiver 불가 |
| waiver | WARNING 을 알고도 넘어간다는 2인 기록 | PM · QA 두 사람, PENDING → GRANTED |
| anchor | 코멘트가 붙은 본문 위치 | blockId + 원문 [start, end) |
| CitationGuard | AI 지적에 실제 원문 인용이 있는지 보는 검사 | 인용이 없으면 저장만 하고 보이지 않는다 |
| SoD (segregation of duties) | 만든 사람이 자기 것을 검토 · 승인하지 못하게 하는 규칙 | 작성자 · 편집자 · 다른 단계 담당자 제외 |
| SLA | 단계마다 끝내야 하는 시간 | 영업일 · 업무시간 기준(구현 예정) |
| step-up 인증 | 중요한 동작 직전에 한 번 더 로그인 확인 | `acr=urn:atom:loa:2`, `auth_time` 5분 |

## 4. 법령 · 업무 기준

| 기준 | 내용 | 시스템에서 쓰는 곳 | 확인 상태 |
|---|---|---|---|
| 「시설물의 안전 및 유지관리에 관한 특별법」 · 시행령 | 안전진단 결과보고서 작성 책임 · 부실 점검 제재 · 결과 평가 | 승인자 자격 가드 · 검토 이력 보존 | ⚠️ 원문 확인 필요 |
| 「시설물의 안전 및 유지관리 실시 세부지침」(국토부 고시) | 보고서 목차 · 필수 기재 사항 · 상태평가 기준 | AC-SEC-001/002 목차 규칙 · 체크리스트 문항 | ⚠️ 원문 확인 필요 (지금 시드 예시) |
| 결과보고서 평가 제도(국토안전관리원 등) | 제출된 보고서의 부실 여부 평가 항목 | 외부 평가 · MISSED 개선 과제(Step 12) · 체크리스트 | ⚠️ 원문 확인 필요 |
| 「건설기술 진흥법」 · 안전진단전문기관 등록 기준 | 책임기술자 · 참여기술자 자격 · 등급 | AC-HRQ-001 · QUALIFICATION_VALID 가드 | ⚠️ 원문 확인 필요 |
| 「관공서의 공휴일에 관한 규정」 · 대체공휴일 | 영업일 계산 | SLA 캘린더(Step 6) | ⚠️ 원문 확인 필요 (연도별 지정일 포함) |
| 「전자서명법」 · 회사 인증 정책 | 승인 동작의 본인 확인 수준 | step-up 인증(Step 8) | ⚠️ 원문 확인 필요 |
| 금지 표현 사전(업계 관행) | "안전함 보장" 같은 단정 표현 금지 | AC-TXT-002 phrase_dictionary | 회사 QA 확인 필요 |

규칙: 조문 번호 · 기한 · 공휴일 날짜는 Claude 가 기억으로 쓰지 않는다. 원문을 확인한 값만 시드에 넣고 `effective_from` · 근거(법령 · 고시명 · 시행일)를 붙인다. 확인 전 값은 "⚠️ 예시" 로 둔다.

## 5. 결론
1. 검토 흐름은 전이표 하나로만 바뀐다. 화면 · 서비스에 상태를 직접 바꾸는 코드를 두지 않는다.
2. 작성자 · 섹션 편집자는 같은 보고서의 QA · 승인자가 될 수 없다. QA 담당자 ≠ 승인자. 위반 시도는 롤백돼도 감사 로그에 남는다.
3. BLOCKING 은 누구도 waiver 하지 못한다. WARNING waiver 는 두 사람 기록이 있어야 한다. DB 트리거가 지킨다.
4. AI 는 보조다. 인용 없는 지적은 버리고, 10분 안에 답이 없으면 "AI 검토 미수행" 으로 사람 검토가 이어진다.
5. 제출 때 규칙 버전 · 본문 해시를 고정한다. 제출 뒤 본문이 바뀌면 승인하지 못한다.

## 6. 프롬프트 세트

### P1. 현행 업무(As-Is) 인터뷰 질문지

| 역할 | 질문 | 왜 묻나 |
|---|---|---|
| ENG(작성자) | 검토에 넘기기 전에 스스로 보는 항목은 무엇인가요 | 자체검토 체크리스트 |
| ENG | 반려를 받으면 무엇을 고치고 어떻게 다시 내나요 | RESUBMIT_PREP · 코멘트 이월 |
| QA | 검토 한 건에 보통 몇 시간이 걸리나요. 마감은 누가 정하나요 | SLA 시간 · 영업일 |
| QA | 가장 자주 나오는 지적 다섯 가지는 | AUTO-CHECK 규칙 우선순위 |
| QA | 지적은 어디에 적나요(PDF 메모 · 한글 메모 · 엑셀) | 앵커 코멘트 형식 |
| QA | "알고 넘어가는" 지적이 있나요. 그때 누가 동의하나요 | waiver 2인 규칙 |
| QA | 검토자가 휴가면 누가 대신 보나요 | 배정 · 휴가 반영 |
| PM(책임기술자) | 최종 승인 전에 꼭 보는 것은 | 승인 가드 목록 |
| PM | 본인이 쓴 보고서를 본인이 승인한 적이 있나요. 왜 그랬나요 | SoD 예외 요구 확인 |
| PM | 승인 뒤 고칠 일이 생기면 다시 검토를 받나요 | REOPEN_FOR_CORRECTION |
| QA 팀장 | 검토가 늦어지면 누구에게 알리나요. 몇 시간 늦으면 알리나요 | 에스컬레이션 규칙 |
| QA 팀장 | 외부 평가에서 받은 지적을 사내에서 어떻게 관리하나요 | Step 12 개선 과제 |
| EXEC | 검토 품질을 무엇으로 보나요(반려율 · 재제출 횟수 · 외부 지적 수) | Step 11 지표 |
| QA | 금지 표현 목록이 있나요. 누가 고치나요 | AC-TXT-002 사전 관리 |
| ADMIN | 공휴일 · 회사 휴무일은 어디에서 관리하나요 | 영업일 캘린더 원천 |

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: docs/process/raw/<날짜>_qar.md (위 질문표 인터뷰 메모), 현장 검토 체크리스트 서식의 항목 이름 목록(내용 없음)
규칙: PROMPT_BIBLE §5-1 형식. 사람 이름 금지(역할만). 인터뷰에 없는 단계는 "확인 필요". 마감 시간 · 법령 기한은 "현장 말씀 — 원문 확인 필요".
만들 것: docs/process/ASIS_QAR.md — 검토 순서표(자체검토 → QA → 책임기술자 → 발행), 지적 기록 방식, 반려 · 재제출 흐름,
  늦어질 때 알리는 방식, 문제(놓친 지적 사례는 가린 값), 예외(휴가 · 긴급 납품 · 정정본), mermaid 1개.
끝 조건: 모든 단계에 "누가" · "어디에 적나". 마지막 줄에 확인 필요 항목 수.
```

### P2. 사용자 업무 매뉴얼

| 역할 | 할 일 |
|---|---|
| ENG · PM(작성자) | 검토 만들기 · 자동검사 실행 · 자체 체크리스트 · 제출 · 코멘트 답변 · 재제출 |
| QA | 배정 확인 · AI 지적 채택/기각 · QA 체크리스트 · 코멘트 · PASS/REJECT · waiver 동의 |
| PM(승인자) | 승인 · 반려 · 정정본 재검토 열기 |
| QA 팀장 · ADMIN | 수동 배정 · 검토자 프로필 · (구현 예정) SLA 초과 처리 |
| AUDITOR | 검토 이력 조회 |

체크리스트 씨앗:
1. 작성자가 자동검사를 돌리면 BLOCKING · WARNING · INFO 수가 보인다.
2. BLOCKING 이 남아 있으면 제출 버튼이 막히고 위반 목록이 보인다.
3. WARNING 에 waiver 를 걸면 두 번째 사람 동의 전까지 PENDING 이다.
4. BLOCKING 에 waiver 를 걸면 거부된다.
5. 제출하면 AI 검토가 시작되고, 10분 지나면 "AI 검토 미수행" 배지가 보인다.
6. AI 지적에 인용 원문이 보이고, 채택하면 같은 위치에 코멘트가 생긴다.
7. 작성자를 QA 로 수동 배정하면 `QAR-403-001` 이 보인다.
8. 코멘트 범위를 원문과 다르게 주면 `QAR-422-003` 이 보인다.
9. 코멘트 해결 확인은 코멘트 작성자만 할 수 있다(`QAR-403-002`).
10. 다른 사람이 먼저 고친 검토를 저장하면 `QAR-409-004` 가 보인다.
11. 승인 전 RPT 발행은 409, 승인 뒤 발행은 성공한다.
12. 반려 3회 뒤 재제출하면 에스컬레이션 표시가 생긴다.
13. SLA 마감이 24시간 남으면 담당자 할 일에 임박 표시가 생긴다(구현 예정).
14. step-up 없이 승인하면 다시 로그인하라는 안내가 뜬다(구현 예정).

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: docs/process/ASIS_QAR.md, README §4-8, 위 체크리스트 씨앗 14줄
규칙: PROMPT_BIBLE §5-2 형식. 화면은 아직 없으므로 모든 화면 줄에 "(구현 예정)" 과 쓸 API 경로를 적는다.
  승인 · 반려 · PASS 는 되돌리기 toast 대상이 아니다(전이표에 되돌리는 명령이 없다) — 확인 대화상자 문구를 적는다.
만들 것: docs/manual/QAR.md — 역할별 순서표 · As-Is 대응표 · 되돌리기 정책 · 20분 체크리스트 · 피드백 표
끝 조건: 체크리스트 줄마다 BR-QAR 번호 또는 "새 규칙 필요". 오류 번호는 grep 'QAR-4' modules/qar/src/main 결과에 있는 것만.
```

### P3. 설계 맞추기

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: docs/manual/QAR.md, Notion 07(https://app.notion.com/p/3fa6585be6ea810b9636f236fc93b46b) · 07-IMPL(https://app.notion.com/p/3fa6585be6ea816bad70c870af38d9dc),
  README §4-8 · §5-24, TransitionTable.java, V0023 · V0024
규칙: 전이표의 허용 10건을 그대로 적는다 — SELF_CHECK→SUBMIT→SUBMITTED, SUBMITTED→AI_START→AI_REVIEWING,
  AI_REVIEWING→AI_DONE/AI_TIMEOUT→QA_REVIEWING, QA_REVIEWING→PASS→PENDING_APPROVAL, QA_REVIEWING→REJECT→REJECTED,
  PENDING_APPROVAL→APPROVE→APPROVED, PENDING_APPROVAL→REJECT→REJECTED, REJECTED→RESUBMIT_PREP→SELF_CHECK,
  APPROVED→REOPEN_FOR_CORRECTION→SELF_CHECK. 새 전이는 매뉴얼 근거가 있을 때만 "추가 제안" 으로 따로 적는다.
만들 것: docs/QAR_DESIGN.md
  - 데이터: 불변 대상(autocheck_run · autocheck_result · comment_reply · 제출 때 고정한 round 열)과 트리거
  - 전이표(63 조합 중 허용 10) · 가드 13종 · 효과 · 권한
  - BR-QAR-NNN 씨앗 10~20개: BLOCKING waiver 금지 · waiver 2인 · 제출 때 rule_versions 고정(BR-QAR-007) · SoD · 코멘트 해결은 작성자만(BR-QAR-004) ·
    AI 인용 필수 · AI 10분 · 4라운드 에스컬레이션 · 정정본 재검토(BR-QAR-010) · SLA 영업일 · step-up
  - 권한표: ENG · PM · QA · QA 팀장 · ADMIN · AUDITOR × 동작 22개 세부 권한
  - 이벤트: 보냄 qar.review.submitted · assigned · rejected · approved · escalated(reason ROUND_LIMIT | SLA) · qar.ai-finding.decided,
    받음(후속) hrq.credential.expired · eqp.calibration.expired
  - 외부 연동: 로컬 vLLM(`atom.qar.ai.base-url`, 미설정이면 비활성)
끝 조건: 매뉴얼 체크리스트 줄마다 TC-QAR 번호. README §5-24 편차와 다르면 표로 적는다.
```

### P4-1. Step 1 스키마 · 가드 트리거 (끝남 — 다시 만들 때 쓰는 프롬프트)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: README §4-8 스키마 줄, §5-24
규칙: 기준선 V0023 · V0024 · V0025 · V0037 은 고치지 않는다. 규칙 15종(AC-HRQ-002 는 FLD 출입 로그가 없어 제외).
만들 것: 18개 표 · review_round 제출 CHECK · review_assignment 단계별 활성 1 부분 유니크 · autocheck_rule_set DEPLOYED 기간 EXCLUDE ·
  qar.fn_waiver_only_warning(QAR_WAIVER_NOT_ALLOWED) · qar.fn_append_only(QAR_APPEND_ONLY)
끝 조건: ./gradlew :modules:qar:test --tests '*QarMigrationTest*' 통과 · TC-QAR-013(DB 직접 UPDATE/DELETE/TRUNCATE 거부).
```

### P4-2. Step 2 워크플로우 엔진 (끝남 — 다시 만들 때 쓰는 프롬프트)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: TransitionTable.java · WorkflowEngine, 07-IMPL Step 2
규칙: 순서 고정 — 검토 행 FOR UPDATE → If-Match(불일치 QAR-409-004) → 표 조회(없으면 QAR-409-001) → 가드 전부 평가(하나라도 틀리면
  QAR-409-002 + violations[code · message · refs], 첫 실패에서 멈추지 않는다) → 효과 → audit_log + outbox 한 트랜잭션.
  제출 효과로 AI_START 연쇄, 재제출 때 새 라운드 + 미해결 코멘트 이월 + 4라운드 진입 qar.review.escalated(ROUND_LIMIT).
만들 것: 순수 표 · 엔진 · 가드 13종 · 효과 enum
끝 조건: ./gradlew :modules:qar:test --tests '*DomainTest*' (63 조합) · TC-QAR-012 통과.
```

### P4-3. Step 3 · 4 · 5 체크리스트 · AUTO-CHECK 15종 · Waiver (끝남 — 다음은 구독 재실행 · 원천 포트)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: AutoCheckEngine · AutoCheckRules · NumberExtractor · QarEvidencePort, V0024 시드, README §7 "QAR 다음 Step 5"
규칙:
  - 끝난 것은 동작을 바꾸지 않는다: 규칙별 10초 · 예외/미구현 → INFO RULE_ERROR · 기준일 유효 세트 · 결과 append-only ·
    체크리스트 자동 미리 채움 문구 "자동 PASS(사람 확인 권장)".
  - 규칙 15종: AC-NUM-001 · NUM-002 · GRD-001 · GRD-002 · GRD-003 · PHO-001 · PHO-002 · EQP-001 · HRQ-001 · SEC-001 · SEC-002 ·
    TXT-001 · TXT-002 · DRW-001 · DATE-001. EQP-001 은 RPT 가 측정일 기준으로 재판정한 값을 읽는다(qar 는 eqp::api 를 쓰지 않는다).
  - 다음 작업(하나씩): (a) hrq.credential.expired · eqp.calibration.expired 구독 → 진행 중 라운드 자동검사 재실행(멱등, 제출 전 라운드만)
    (b) QarEvidencePort 를 HRQ 자격 · FLD 사진/재료시험 · FAC 등급 이력 ::api 로 연결 — 의존 추가는 ModularityTests 로 확인
    (c) 규칙별 오탐률(shadow): 규칙 결과와 사람 판정(waiver · 코멘트 기각) 비교 집계
    (d) 체크리스트 엑셀 업로드 → DRAFT → QA 승인 → SYSADMIN 배포(업로더 ≠ 승인자)
만들 것: 고른 작업의 마이그레이션(필요하면 V<다음 번호>__qar_<설명>.sql) · 서비스 · API · 시험
시험: TC-QAR-001 · 003 · 004 회귀 + 새 TC. ./gradlew :modules:qar:test --tests '*AutoCheckRulesTest*' 와
  :apps:erp-server:test --tests '*QarIntegrationTest*'
끝 조건: [공통 끝 조건] + 재실행 뒤에도 제출된 라운드의 rule_versions · 결과 행은 그대로.
```

### P4-4. Step 6 SLA 영업일 캘린더 · 임박/초과 에스컬레이션 (다음)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: qar.workflow_step_def.sla_hours(V0023 에 열만 있음), 07-IMPL Step 6, fcd.domain.features.HolidayCalendar(클래스패스 kr-holidays.csv, ⚠️ 교체 필요 표시 있음)
규칙:
  - 영업일 캘린더는 QAR 전용으로 만들지 않는다. core 에 공통 캘린더(core.business_calendar: 날짜 · 휴일 여부 · 사유 · 출처 · 등록자)를 두고
    core::api BusinessCalendarApi(plusWorkingHours · isWorkingDay)로 연다. FCD 는 이번 Step 에서 옮기지 않는다(별도 프롬프트).
  - 공휴일 · 대체공휴일 · 회사 휴무일 값은 Claude 가 만들지 않는다. ADMIN 이 원문(관보 · 정부 발표)을 확인해 등록한다. 시험은 합성 휴일만.
    캘린더에 없는 연도로 계산하면 실패하는 쪽으로 닫는다(예외 + 알림), 주말만 빼고 계산하지 않는다.
  - 업무시간(예: 09~18시)은 설정값이고 기본값은 "확인 필요" 로 README 에 적는다. 시간대 Asia/Seoul.
  - 배정 시각 + sla_hours(업무시간) = 마감. 배정이 없으면 SLA 일시정지(QA 팀장 할 일).
  - SlaScheduler 5분 주기: 임박(마감 24 업무시간 전) 1회 알림 · 초과 시 qar.review.escalated(reason=SLA) 1회. 멱등 키 = roundId:step:kind.
    여러 인스턴스는 ShedLock 전이라 SKIP LOCKED 행 잠금으로 한 번만.
  - HRQ 휴가 반영 배정은 hrq::api 휴가 조회가 있을 때만. 없으면 포트 + 스텁(항상 출근)으로 두고 README §5 에 적는다.
만들 것:
  1. V<다음 번호>__core_business_calendar.sql (+ 권한 core:calendar:write = ADMIN) · V<다음 번호>__qar_sla.sql(review_assignment 에 due_at · paused · notified_at)
  2. domain WorkingHours.plus(instant, hours, calendar) — 순수 Java, 휴일 · 주말 · 업무시간 경계
  3. SlaScheduler · 내 할 일 수신함 "검토 SLA 임박"
  4. API GET /api/v1/qar/reviews?slaState=DUE_SOON|OVERDUE
시험: 금요일 17시 배정 + 3 업무시간 → 다음 영업일 11시 · 연휴 · 대체공휴일(합성) · 캘린더 없는 연도 예외 ·
  임박 · 초과 알림 각 1회(스케줄러 3회 돌려도) · 일시정지 중 알림 없음. ./gradlew :modules:core:test --tests '*WorkingHours*' 와
  :apps:erp-server:test --tests '*QarIntegrationTest*'
끝 조건: [공통 끝 조건] + TC-QAR-008 이 ROUND_LIMIT 와 SLA 두 사유를 모두 확인.
```

### P4-5. Step 7 · 10 앵커 코멘트 · 재매핑 · 라운드 diff (서버 끝남 — 다음은 라운드 diff · 화면)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: GET /rounds/{roundId}/anchors(ETag "revisionId:pdfSha256") · AnchorResolver · README §4-8 앵커 줄
규칙: 끝난 것 — TEXT_RANGE 원문 검증 · anchors.json 없으면 SECTION 폴백 · 재매핑 OK/REMAPPED(퍼지 ≤ 15%)/LOST.
  다음 — 라운드 diff API(두 라운드의 블록 해시 비교: 추가 · 삭제 · 변경 블록), LOST 코멘트는 작성자 할 일로, simhash 는 정밀도 비교 뒤 결정.
만들 것: GET /api/v1/qar/reviews/{id}/rounds/{a}/diff?base={b} · 웹 features/qar ReviewWorkspacePage(PDF + 앵커 레이어 + 코멘트 스레드)
시험: TC-QAR-007 회귀 · 블록 1개 문장 변경 → 변경 1 · LOST 코멘트 수 · Vitest(앵커 클릭 → 블록 강조)
끝 조건: [공통 끝 조건] + npm run typecheck && npm test.
```

### P4-6. Step 8 최종 승인 게이트 · step-up 인증 (끝남 일부 — 다음은 step-up · 자격 실연동)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: 승인 가드(NO_BLOCKING · NO_OPEN_SEVERE · SOD_APPROVER · QUALIFICATION_VALID · REVISION_UNCHANGED), 07-IMPL Step 8
규칙:
  - StepUpAuthGuard: JWT acr = urn:atom:loa:2 그리고 auth_time 5분 이내. 아니면 401 + WWW-Authenticate(acr_values=urn:atom:loa:2).
    대상 동작은 설계 표대로(QAR 승인 · 반려, RPT 발행). 공통 위치(common-identity)에 두고 RPT 와 같이 쓴다.
  - 시험은 합성 JWT 만. Keycloak OTP 등록은 운영 작업(사람)이라 체크리스트로만 남긴다.
  - QUALIFICATION_VALID 는 hrq::api QualificationQuery.asOf(승인 시각) 로. qar 의존 추가가 순환을 만들면 포트 + 이벤트 읽기 모델로 바꾼다.
만들 것: StepUpAuthGuard · @RequireStepUp 주석 · 웹 oidc-client-ts 재인증 흐름(acr_values, prompt=login)
시험: step-up 없는 토큰 승인 401 · 6분 전 auth_time 401 · loa2 성공 · 자격 만료 승인자 409 · TC-QAR-011 실연동.
  ./gradlew :apps:erp-server:test --tests '*QarIntegrationTest*' --tests '*PermissionScopeDeclarationTest*'
끝 조건: [공통 끝 조건] + E2E-QAR-01(발행 게이트 · 정정본 재검토) 통과.
```

### P4-7. Step 9 AI 검토 · CitationGuard (끝남 일부 — 다음은 분할 호출 · 정밀도)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: VllmAtomAiCoreClient · ai_review_job · CitationGuard(NO_CITATION · NO_REPORT_CITATION · UNKNOWN_BLOCK · UNKNOWN_ANCHOR · QUOTE_NOT_FOUND ·
  DATA_MISMATCH · INSUFFICIENT_EVIDENCE)
규칙: 시험은 대역만(WireMock · FakeAtomAiCore). 실제 vLLM 호출 · 실제 보고서 본문은 시험에 쓰지 않는다. 호출은 트랜잭션 밖.
  deadline = 요청 + 10분, 지나면 TIMEOUT → AI_TIMEOUT 전이(사람 검토는 계속). 거부된 지적은 guard_passed=false 로 저장 · 비노출.
  다음: 섹션 분할 호출 · 토큰 상한 · AUTO-CHECK 와 같은 지적 걸러내기(DUPLICATE_OF_AUTOCHECK) · 채택률 · 기각 사유 집계(정밀도).
만들 것: 고른 작업의 서비스 · 시험
시험: TC-QAR-005 · 006 · 015 회귀 · 분할 응답 일부 실패 시 성공분만 저장 · 중복 지적 1건으로.
  ./gradlew :modules:qar:test --tests '*VllmAtomAiCoreClientTest*' 와 :apps:erp-server:test --tests '*QarIntegrationTest*'
끝 조건: [공통 끝 조건] + 인용 없는 지적 0건 노출.
```

### P4-8. Step 11 · 12 품질 지표 · 외부 평가 · 개선 과제 (다음 — 후순위)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: 07-IMPL Step 11 · 12, P1 의 외부 평가 답
규칙: 지표는 이벤트로 만든 읽기 모델(qar.quality_fact)이고 재구축 배치로 다시 만들 수 있어야 한다. 사람 평가 점수는 만들지 않는다(반려율 · 라운드 수 · 외부 지적 수 · 규칙 오탐률만).
  외부 평가 지적과 사내 지적 매칭(FindingMatcher)은 사람이 확정한다. MISSED → improvement_task.
만들 것: quality_fact · external_eval · external_finding · improvement_task 표 · API · qar.external-eval.recorded
시험: 재구축 전후 값 동일 · TC-QAR-010
끝 조건: [공통 끝 조건].
```

### P5. golden · 시험 프롬프트

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: modules/qar/src/test(DomainTest · AutoCheckRulesTest · Fixtures), apps/erp-server QarIntegrationTest
규칙: 계산 규칙(배정 점수 0.45 · 0.35 · 0.10 · 0.10, 지터 시드 = roundId, 영업일 계산)은 Python 독립 구현 tools/qar_golden_gen.py(아직 없음 — 새로 만든다)로 정답을 만들고 Java 와 비교한다.
  AUTO-CHECK 문장 사례는 합성 문장만. 금지 표현 사전 시험도 합성 단어.
만들 것:
  - 전이표 63 조합 허용/거부 전수
  - 경계값: 규칙 10초 timeout · AI deadline 정확히 10분 · SLA 마감 = 업무시간 끝 정각 · 퍼지 15% 경계
  - 불변: autocheck_result · comment_reply UPDATE/DELETE, BLOCKING waiver INSERT
  - 권한 · SoD: 작성자 · 섹션 편집자 · compose 실행자 · 다른 단계 담당자 배정 403 + 감사 행 존재(롤백 뒤에도)
  - 멱등: 같은 명령 재전송 Idempotent-Replayed · qar.review.approved 를 RPT 가 두 번 받아도 APPROVED 1회
  - 동시성: 두 QA 가 같은 라운드 PASS → 하나만 성공(QAR-409-004)
끝 조건: python tools/qar_golden_gen.py 재생성 diff 0 · ./gradlew :modules:qar:test 통과.
```

### P6. 현장 시험 · 피드백

20분 체크리스트:
1. 합성 보고서로 검토를 만들고 자동검사를 돌린다.
2. BLOCKING 1건을 고친 뒤 다시 돌려 0건을 확인한다.
3. WARNING 1건에 waiver 를 걸고 다른 사람이 동의한다.
4. 자체 체크리스트를 채우고 제출한다.
5. (QA) AI 지적 1건 채택 · 1건 기각(사유) 한다.
6. (QA) 본문 문장에 코멘트를 달고 REJECT 한다.
7. (작성자) 고쳐서 재제출하고 코멘트가 이월됐는지 본다.
8. (QA) PASS → (PM) 승인한다.
9. RPT 에서 발행이 되는지 본다.

피드백 질문:
- 자동검사 지적 중 틀린 것(오탐)은 몇 건이었나요. 어느 규칙인가요.
- 지금 종이 · PDF 검토보다 빨랐나요, 느렸나요. 어디서 시간이 걸렸나요.
- waiver 두 사람 규칙이 실제 일 순서와 맞나요.
- 검토 마감 시간(SLA)은 단계마다 몇 업무시간이 맞나요.
- AI 지적의 인용 문장이 판단에 도움이 됐나요.

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: docs/manual/QAR.md 체크리스트, 위 9줄 · 질문 5개
규칙: PROMPT_BIBLE §5-6 형식. 합성 자료만. 화면이 아직 없으면 시험은 API 클라이언트 절차로 쓰고 "화면 구현 예정" 을 한계에 적는다.
만들 것: docs/pilot/QAR_<날짜>.md (준비 · 체크리스트 · 피드백 표 · 한계: SLA 없음 · step-up 없음 · 원천 포트 미연동 INFO · AI 기본 꺼짐)
끝 조건: 체크리스트 9줄 이하, 줄마다 TC-QAR 번호.
```

## 7. 근거
- README.md §1 · §2-1 · §4-8 · §5 24번 · §6 골든 패스(검토 생성 → 자동검사 → 제출 → AI · 배정 · PASS → 승인) · §7 "QAR 다음"
- docs/PROMPT_BIBLE.md §5-0 · §5-1~§5-7 · §5-5-7
- Notion 07 https://app.notion.com/p/3fa6585be6ea810b9636f236fc93b46b · 07-IMPL https://app.notion.com/p/3fa6585be6ea816bad70c870af38d9dc (Step 0~12, Step 6 SLA · Step 8 step-up 문구, 2026-10-18 판)
- 코드: modules/qar/src/main/resources/db/migration/qar/V0023 · V0024 · V0025 · V0037 · TransitionTable.java · AutoCheckRules(AC 15종) ·
  modules/qar/src/test · apps/erp-server/src/test(QarIntegrationTest · QarRptContractTest) · modules/fcd/.../HolidayCalendar.java(영업일 원천 후보)

한 줄 요약: QAR 은 전이표 하나와 DB 트리거로 검토 순서 · 직무 분리 · waiver 2인을 강제하고, 인용 없는 AI 지적을 버리며, 다음 일은 영업일 SLA · 에스컬레이션 · step-up 인증이다.
