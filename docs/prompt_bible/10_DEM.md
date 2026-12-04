# DEM 해체공사 · 구조감리 — 프롬프트 세트
# DEM Demolition & structural supervision — prompt set

작성 2026-11-29 · 기준 브랜치 `feat/cst-billing-collection` · 공통 규칙 `docs/PROMPT_BIBLE.md` §5-0

## 1. 배경 설명

- 회사는 안전진단 외에 **건축물 해체공사 감리**와 해체 · 보강의 **구조안전성 검토**를 맡는다.
- 해체공사 감리는 법정 업무다. 감리자가 정해지지 않았거나, 감리일지가 비었거나, 미결 의견이 남은 도면으로 시공하면 사고와 행정 책임이 함께 생긴다.
- DEM 은 해체 프로젝트를 상태로 관리한다. 책임감리자 지정 · 감리일지 · 시정지시 · 도면 리비전 · 검토의견 · 인접 건물 전후 조사를 한곳에 남긴다.
- 받는 것: HRQ 자격 · 퇴사(`hrq.credential.expired` · `hrq.employee.terminated`), FAC 건물 · 위치, core 첨부.
  보내는 것: `dem.demolition.completed` → FAC 멸실, 일지 잠금 · 시정지시 · 리비전 발행 이벤트.
- 기록은 나중에 분쟁 · 감사의 증거가 된다. 그래서 잠긴 일지 · 발행 도면 · 비교 결과는 DB 가 고치지 못하게 막는다.

## 2. 현황

| 구분 | 끝난 것 (README §4-9 · §4-16 근거) | 남은 것 (README §7 근거) |
|---|---|---|
| 스키마 | `V0028__dem_schema.sql` 28개 표, `V0029__dem_seed.sql` 규칙 8종 · 점검표 5공정 17항목(⚠️ 예시, approved_by NULL), `V0047` 권한 PROJECT 범위, `V0048` 직무 분리 열 | — |
| 상태 | A6.1 DRAFT → PLANNING → REVIEWING → PERMIT_PENDING → IN_PROGRESS ⇄ SUSPENDED → COMPLETING → CLOSED, IN_PROGRESS 는 감리 패키지마다 오늘 유효 책임감리자 + 공백 없음(BR-DEM-001, 409 DEM-409-005) | 작업중지 → SUSPENDED 자동 전이, 해체계획서 · 구조안전성 검토 발행 가드(BR-DEM-004) |
| 프로젝트 생성 | 수동 생성 `POST /api/v1/dem/projects` | `sal.contract.signed` 품목 코드 계약 · 자동 패키지 생성(Step 2) |
| 감리자 | HRQ `HrqQueryApi.credentialsOf` ∩ rule SUPERVISOR_QUALIFICATION_CODES(⚠️ 예시), 만료 이벤트로 받은 자격 무효(422 DEM-422-002), 동시 감리 한도(⚠️ 예시 3, 422 DEM-422-003), 기간 겹침 EXCLUDE(409 DEM-409-003), 퇴사 → 자동 해제 · 공백 경고 | AssignmentChecker(교육 유효 · 투입 현황), EXEC 승인 · 인수인계 |
| 감리일지 | clientOpId 멱등, 지정 감리자만(403 DEM-403-001), 사진 필수(422 DEM-422-004), FAIL → 시정지시 CO-연도-번호, 다음 날 00:00 KST 잠금 + 정규화 JSON SHA-256, 잠금 뒤 도착 = 202 + 정정 대기, 본인 정정은 다른 사람 승인 | TZ 별 잠금 · ShedLock · 정정 PM 확인 API, 시정지시 조치 · 에스컬레이션 · 30분 알림(TC-DEM-006) |
| 증거 사진 | core 첨부 → 서버 해시 재계산 = 기기 해시(아니면 409 DEM-409-007 + 보안 감사), 검증 API MATCH/MISMATCH, 첨부는 owner_module=DEM · 업로더 본인(DEM-04) | MinIO Object Lock · 워터마크 · 증거 ZIP(manifest · 타임라인 PDF) |
| 도서 · 발행 | 리비전 A → B …, 발행 issued_rev 0, 1 …, 발행본 UPDATE/DELETE 금지(SUPERSEDED 상태 변경만, DEM_IMMUTABLE 23001), 미결 OPEN · RESPONDED · REJECTED 있으면 시공용 발행 금지(BR-DEM-009, 409 DEM-409-002), 해석모델 freeze, 트랜스미털 TR-연도-번호 | 입력문서 영향 분석(TC-DEM-010) · tus · RPT 표지 PDF/A · Excel 왕복 |
| 인접 비교 | `AdjacentMatcher` 헝가리안 1:1, 같은 유형 · 거리 ≤ 0.5m · 폭 +0.1mm 또는 길이 +20% → PROGRESSED(내부 기준 rule_param) | FLD 인접조사 모드 구독, V.E · 다국어 · 다통화(TC-DEM-012) · AI 위험요소 |
| FAC 연결 | `dem.demolition.completed`(buildingId 포함) → FAC 멸실 · 점검 일정 취소 · `fac.building.demolished`(실제 Relay 시험) | 감리 · 완료보고서 생성(RPT, Step 13) |
| 웹 | `apps/erp-web/src/features/dem/DemPage.tsx` · `DemLogWritePage.tsx`(오프라인 초안 · 같은 작업 번호 재전송) | Flutter 감리 모드(Step 9) |
| 시험 | TC-DEM-001 · 002 · 003 · 004 · 005 · 007 · 008 · 009 · 011 · 013 · 014, `DemIntegrationTest` · `DemFacContractTest` · `DemDomainTest` · `DemMigrationTest` | TC-DEM-006 · 010 · 012 |

## 3. 용어 정리

| 용어 | 쉬운 뜻 | 어떻게 읽나 |
|---|---|---|
| 해체 허가 · 신고 | 건물을 헐기 전에 지자체(허가권자)에 받는 허가 또는 하는 신고 | 대상 구분은 법령 기준, 이 문서는 값을 적지 않는다 |
| 해체공사 감리 | 해체계획서대로 공사하는지 현장에서 확인 · 기록하는 법정 업무 | 책임감리자 1명 + 보조 감리원 |
| work package | 한 프로젝트 안의 업무 묶음(감리 · 구조검토 등) | `UNIQUE (project_id, package_type)` |
| 감리일지 (daily log) | 감리원이 하루 단위로 쓰는 공정 점검 기록 | 다음 날 00:00 KST 에 잠긴다 |
| clientOpId | 태블릿이 만든 작업 번호 | 같은 번호 재전송은 한 번만 처리 |
| 시정지시 (corrective order) | 부적합 항목에 대해 시공사에 고치라고 내는 지시 | 번호 CO-연도-번호, 기한은 rule CO_DUE_HOURS |
| Amendment | 잠긴 일지를 고치지 않고 덧붙이는 정정 기록 | 원문 해시는 그대로 |
| 리비전 (revision) | 도면 · 계산서의 판. 내부 A, B … / 발행 0, 1 … | 발행본은 DB 가 고치지 못하게 막는다 |
| transmittal | 어떤 리비전을 누구에게 보냈는지 적는 송부 기록 | TR-연도-번호 |
| 검토의견 (review comment) | 도서에 대한 지적과 회신 | OPEN · RESPONDED · REJECTED 는 미결 |
| Hungarian 매칭 | 두 목록을 1:1 로 짝지어 전체 비용을 최소로 만드는 계산 | 해체 전 · 후 결함 비교 |
| EXCLUDE 제약 | 기간이 겹치는 행을 DB 가 받지 않는 제약 | 같은 현장 책임감리자 기간 겹침 금지 |
| 멸실 | 건물이 없어져 대장에서 정리되는 상태 | FAC `Building.recordDemolition()` |

## 4. 법령 · 업무 기준

| 기준 | 내용 | 시스템에서 쓰는 곳 | 확인 상태 |
|---|---|---|---|
| 건축물관리법 — 해체 허가 · 신고 대상 구분 | 어떤 건물이 허가 대상이고 어떤 건물이 신고 대상인가 | 프로젝트 생성 시 `permit_type` 시드 규칙(효력일) | ⚠️ 원문 확인 필요 |
| 건축물관리법 — 해체계획서 · 구조안전성 검토 | 해체계획서 작성 항목, 구조 전문가 검토가 필요한 경우 | Step 10 마법사 · BR-DEM-004 | ⚠️ 원문 확인 필요 |
| 건축물관리법 — 해체공사감리자 지정 · 자격 · 업무 | 누가 감리자를 지정하나, 감리자 자격, 감리일지 · 감리보고서 의무 | SUPERVISOR_QUALIFICATION_CODES · 감리일지 · Step 13 보고서 | ⚠️ 원문 확인 필요(시드 값은 예시) |
| 건축물관리법 시행규칙 · 관련 고시 — 감리자 동시 수행 현장 수 | 한 감리자가 동시에 맡을 수 있는 현장 수 | rule MAX_CONCURRENT_SUPERVISION(지금 `{"chief": 3}` ⚠️ 예시) | ⚠️ 원문 확인 필요 |
| 국토교통부 고시 — 해체계획서 작성 및 감리업무 기준 | 공정별 점검 항목 · 사진 기록 · 감리보고서 서식 | checklist_template 5공정 17항목(⚠️ 예시) | ⚠️ 고시명 · 원문 확인 필요 |
| 건축물관리법 — 해체공사 완료 신고 · 멸실 | 완료 신고와 건축물대장 멸실 처리의 관계 · 기한 | `dem.demolition.completed` → FAC 멸실 | ⚠️ 원문 확인 필요 |
| 산업안전보건법 · 감리자 권한 — 작업 중지 | 위험 시 공사 중지 요청 권한과 절차 | CRITICAL 시정지시 → stop_work_requested → SUSPENDED | ⚠️ 원문 확인 필요 |
| 개인정보 보호법 — 현장 사진 속 근로자 얼굴 | 증거 사진에 찍힌 사람 · 차량 번호 | 증거 원본은 보존, 외부 공유본은 가림(AIP 블러 포트) | ⚠️ 원문 확인 필요 |
| 사내 기준 | 일지 잠금 시각 · 30분 알림 · 인접 비교 임계값 | rule LOG_LOCK_TIME · CRITICAL_ALERT_SLA_MIN · ADJ_* | 내부 규정(시드 주석) |

- 조문 번호 · 현장 수 · 기한은 이 문서에서 단정하지 않는다. 지금 시드 값은 모두 예시다.
- 프롬프트는 Claude 에게 법제처 국가법령정보센터 · 국토교통부 고시 원문을 확인하게 시킨다. 확인한 값은 `dem.rule_param` 새 행(값 · 근거 · effective_from)으로 넣는다. 옛 행은 고치지 않는다.

## 5. 결론

1. **착공은 DB 와 서비스 두 곳에서 막는다.** 책임감리자 없음 · 공백 · 자격 만료면 IN_PROGRESS 로 가지 못한다.
2. **잠긴 일지 · 발행 리비전 · 동결된 해석모델 · 비교 결과는 불변**이다. 정정은 Amendment · 새 리비전으로만 한다.
3. **미결 검토의견이 하나라도 있으면 시공용 발행이 없다.** 예외 승인 경로도 만들지 않는다.
4. **직무 분리**: 자기 자신을 감리자로 지정 · 본인 일지 정정 승인 · 자기 리비전 승인 · 자기 리비전 코멘트 종결을 모두 막는다.
5. **법정 값은 시드 행과 효력일**로 둔다. 원문 확인 전 값은 "⚠️ 예시" 표시를 지우지 않는다.

## 6. 프롬프트 세트

### P1. 현행 업무(As-Is) 인터뷰 질문지

| 역할 | 질문 | 왜 묻나 |
|---|---|---|
| PM | 1. 해체 프로젝트는 계약서 어느 항목으로 감리 · 구조검토를 구분하나? | Step 2 SAL 품목 코드 계약 |
| PM | 2. 허가 · 신고 서류는 누가 준비하고 지자체 접수 결과를 어디에 적나? | PERMIT_PENDING 상태와 제출 기록(Step 13) |
| PM | 3. 감리자 지정 통보는 어떤 문서로 받나? 지정 전에 회사 안에서 누가 승인하나? | EXEC 승인 단계 · 인수인계 |
| PM | 4. 감리자가 바뀔 때 인수인계로 무엇을 넘기나? | 인수인계 체크리스트 |
| ENG(감리원) | 5. 하루에 몇 현장을 돌고, 일지는 현장에서 쓰나 사무실에서 쓰나? | 오프라인 입력 · 잠금 시각 |
| ENG | 6. 공정별로 꼭 보는 항목과 꼭 찍는 사진은 무엇인가? | 점검표 템플릿 · 사진 필수 항목 |
| ENG | 7. 지하 · 통신 불가 현장에서는 어떻게 기록하나? | clientOpId · late_sync |
| ENG | 8. 부적합을 발견하면 시공사에 어떤 문서로 알리고 조치 확인은 언제 하나? | 시정지시 기한 · 조치 확인(Step 8) |
| ENG | 9. 작업을 멈추게 한 적이 있나? 누구에게 먼저 연락하나? | CRITICAL · 작업중지 · 30분 알림 |
| ENG(구조) | 10. 구조안전성 검토는 어떤 프로그램으로 하고 결과를 무엇으로 넘기나? | 해석모델 버전 · freeze |
| ENG(구조) | 11. 도면 리비전 번호는 지금 어떤 규칙인가? 발행 뒤 고친 일이 있나? | 내부 rev_code · 발행 issued_rev |
| QA | 12. 검토의견은 엑셀 · 메일 중 어디서 주고받나? 종결은 누가 하나? | A6.3 전이 · 종결 권한 |
| PM | 13. 인접 건물 사전 · 사후 조사는 누가 하고 사진 · 균열 위치를 어떻게 적나? | 인접 비교 입력 형식 · FLD 연동 |
| PM | 14. 인접 건물 민원이 오면 어떤 자료로 답하나? | 비교 결과 보고서 · 증거 ZIP |
| 경영지원 | 15. 감리 · 완료보고서는 누가 지자체에 내고 접수증은 어디에 두나? | submission 차수 · 첨부 |
| 경영지원 | 16. 해체 완료 뒤 건물 관련 점검 일정은 누가 지우나? | `dem.demolition.completed` → FAC |

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: docs/process/raw/<날짜>_DEM.md (위 16개 질문의 인터뷰 메모), 현장 일지 양식 · 점검표의 머리글 목록(값 없음).
규칙: PROMPT_BIBLE §5-1 형식. 현장 이름 · 주소 · 감리원 이름은 "현장 1 · 감리원 A" 로 바꾼다. 법령 내용을 메모에서 추측해 적지 않는다.
만들 것: docs/process/ASIS_DEM.md — 수주 → 허가 · 신고 → 감리자 지정 → 착공 → 일일 감리 → 시정지시 → 도서 검토 → 완료 신고 → 보고서 제출 단계표,
  문제(누락 · 이중 기록 · 지연)와 가린 예, 예외 흐름(감리자 교체 · 작업중지 · 잠금 뒤 정정), mermaid flowchart 1개.
끝 조건: 모든 단계에 "누가" · "어디에 적나". 마지막 줄에 확인 필요 항목 수.
```

### P2. 사용자 업무 매뉴얼

- 역할: PM, ENG(감리원 · 구조 검토자), QA, EXEC, ADMIN. CUSTOMER 는 DEM 화면을 쓰지 않는다(PTL-02 · DEM-01 수정 뒤).
- 화면: 프로젝트 목록 · 상태 전이 · 감리자 지정 · 감리일지 작성(오프라인 초안) · 일지 상세(원문 · 정정 이력) · 시정지시 목록 · 도서 · 리비전 · 검토의견 · 트랜스미털 · 인접 비교 · 증거 사진 검증.

체크리스트 씨앗:

1. 책임감리자 없이 착공을 누르면 막히고 이유가 보인다(BR-DEM-001, 409 DEM-409-005).
2. 자격 만료 직원을 감리자로 고르면 막힌다(BR-DEM-002, 422 DEM-422-002).
3. 동시 감리 한도를 넘는 지정은 막힌다(BR-DEM-003, 422 DEM-422-003).
4. 사진 필수 항목을 사진 없이 "적합" 으로 저장하면 막힌다(BR-DEM-005, 422 DEM-422-004).
5. "부적합" 을 저장하면 시정지시 번호가 생긴다.
6. 통신이 끊긴 채 쓴 일지를 다시 보내도 한 건만 생긴다(clientOpId).
7. 다음 날 0시가 지나면 일지가 잠기고 해시가 보인다(BR-DEM-006).
8. 잠긴 일지 고치기는 정정 요청으로만 되고 다른 사람이 승인한다(DEM-03).
9. 발행된 리비전 파일을 바꾸려 하면 막힌다(BR-DEM-008, 409 DEM-409-001).
10. 미결 의견이 있으면 시공용 발행 버튼이 막히고 미결 수가 보인다(BR-DEM-009, 409 DEM-409-002).
11. 인접 건물 비교를 실행하면 진전 · 신규 · 동일 · 보수/미확인 수가 보인다.
12. 해체 완료를 신고하면 시설물 화면에서 건물이 "멸실" 로 바뀐다.
13. (구현 예정) CRITICAL 시정지시는 30분 안에 PM 알림이 간다(BR-DEM-007).
14. (구현 예정) 구조안전성 검토에 NG 가 있으면 해체계획서를 발행하지 못한다(BR-DEM-004).

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: docs/process/ASIS_DEM.md, README §4-9 · §4-17(감리일지 화면), apps/erp-web/src/features/dem/*
규칙: PROMPT_BIBLE §5-2 형식. 없는 화면은 "(구현 예정)". 법정 문서 이름은 원문 확인 전에는 "(서식명 확인 필요)".
만들 것: docs/manual/DEM.md — 역할별 할 일 순서표, As-Is ↔ 새 단계 대응표, 위 체크리스트 14줄 + 피드백 표.
끝 조건: 체크리스트 줄마다 BR-DEM 번호 또는 "새 규칙 필요".
```

### P3. 설계 맞추기

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: docs/manual/DEM.md, Notion 10 https://app.notion.com/p/3fa6585be6ea818db0b3dec1e5767a2a (v0.4 역반영 포함),
      10-IMPL https://app.notion.com/p/3fa6585be6ea811b85dddda7735216fe, README §4-9 · §5 25번, modules/dem/**
할 일: docs/DEM_DESIGN.md 를 만든다.
  1) 데이터: 28개 표 목록 + 불변 대상(document_revision ISSUED · daily_log LOCKED · analysis_model_version frozen · adjacent_comparison · log_amendment · review_reply).
     다음 Step 표(plan · safety_review · equipment_spec · corrective_action) 계획과 마이그레이션 번호(다음 전역 번호부터).
  2) 상태 전이표 3개: 프로젝트(A6.1 — DemStates.ProjectStatus), 리비전(WIP → INTERNAL_REVIEW → APPROVED → ISSUED → SUPERSEDED), 검토의견(A6.3).
  3) BR-DEM-001 ~ 011 을 Notion 번호 그대로 옮기고 각 줄에 이유 · 위반 오류 코드 · 시험 이름. 새 규칙은 012 부터.
  4) 권한표: PM · ENG · QA · EXEC · ADMIN × (생성 · 전이 · 감리자 지정 · 일지 작성 · 정정 요청 · 정정 승인 · 리비전 작성 · 승인 · 발행 · 코멘트 종결 · 완료 신고).
     범위는 V0047 기준 PROJECT(PM/ENG), ALL(EXEC/QA/ADMIN).
  5) 이벤트: 보내는 것(dem.demolition.completed · dem.project.closed · dem.daily-log.locked · dem.corrective-order.issued · dem.revision.issued ·
     dem.comment.closed · dem.evidence-photo.registered · dem.supervisor-gap.detected · dem.supervisor.released) — payload 핵심 필드 · 멱등 키.
     받는 것(hrq.credential.expired · hrq.employee.terminated, 다음 sal.contract.signed).
  6) 법령 표: 이 문서 §4 의 각 줄을 원문으로 확인한다. 확인한 값은 근거(법령명 · 조항 · 고시 번호) · 시행일과 함께 적고 rule_param 새 행 계획을 쓴다.
     확인 못 한 줄은 ⚠️ 를 남긴다. 기억으로 채우지 않는다.
끝 조건: 매뉴얼 체크리스트 모든 줄이 TC-DEM 번호와 연결되고, rule_param 행마다 근거 칸이 채워지거나 ⚠️ 표시가 있다.
```

### P4-1. Step 1 — 모듈 골격 · Flyway 스키마 · 불변 트리거 (끝남 — 다시 만들 때 쓰는 프롬프트)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: Notion 10 B3 DDL, 10-IMPL Step 1, README §4-9 "스키마" · "불변" 줄, README §5 25번.
규칙: dem.forbid_update_when_immutable() 은 테이블별로 분기한다. 한 IF 에 OLD.status · OLD.frozen 을 OR 로 묶지 않는다
  (PL/pgSQL 이 없는 필드를 해석해 "record old has no field frozen" 오류가 난다).
  document_revision 은 ISSUED → SUPERSEDED 상태 변경만 허용: to_jsonb(NEW) - 'status' = to_jsonb(OLD) - 'status'.
  DELETE · TRUNCATE 금지. 오류는 DEM_IMMUTABLE(SQLSTATE 23001).
  하드 FK 는 dem → fac.building · core.* 만. allowedDependencies = core::api, fac::api, hrq::api.
시험: TC-DEM-013 · 014(DB 직접 UPDATE · DELETE 거부), WIP 리비전 UPDATE 는 성공.
끝 조건: ./gradlew :modules:dem:test --tests '*DemMigrationTest*' 와 :apps:erp-server:test --tests '*ModularityTests*' 통과.
```

### P4-2. Step 2 — 업무 패키지 · SAL 이벤트 구독 (수동 경로 끝남 · 자동 생성 다음)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
끝난 부분: POST /api/v1/dem/projects(업무 패키지 · 대상 건물) 수동 생성.
다음 할 일: sal.contract.signed 에 품목 코드가 없어 자동 생성이 막혀 있다.
 1. sal::api 계약 레코드에 품목 코드(감리 · 구조검토 구분)를 더하는 설계안을 먼저 쓴다. SAL 쪽 변경은 SAL 프롬프트와 함께 한다
 2. dem 의존에 sal::api 를 더할지, SAL 이 core 이벤트로 품목을 실어 보낼지 비교표를 쓰고 사람 결정을 받는다(모듈 경계 변경이므로)
 3. 결정 뒤: 구독 → DEM 프로젝트 + 패키지 자동 생성, core.processed_event 멱등, 같은 계약 2회 → 1건
시험: 이벤트 재배달 멱등, 품목 코드 없는 계약은 생성하지 않고 경고만.
끝 조건: ./gradlew :apps:erp-server:test --tests '*DemIntegrationTest*' --tests '*ModularityTests*' 통과.
```

### P4-3. Step 3 — 규칙 표 · 감리자 지정 (끝남 일부 — 다시 만들 때 + 다음)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
끝난 부분: rule_param(효력일), POST /work-packages/{id}/supervisors, 자격 = rule SUPERVISOR_QUALIFICATION_CODES ∩ HrqQueryApi.credentialsOf 유효 자격,
  hrq.credential.expired 로 받은 자격은 HRQ 상태와 무관하게 무효(reasons CREDENTIAL_EXPIRED · NO_VALID_QUALIFICATION · EMPLOYEE_TERMINATED),
  동시 감리 한도는 직원별 advisory lock 안에서 센다, EXCLUDE 23P01 → 409 DEM-409-003, 자기 자신 지정 금지(DEM-03).
  구독: 만료 → 차단 + 다른 유효 자격 없으면 공백 · 경고 · dem.supervisor-gap.detected / 퇴사 → valid_to = 퇴사일 · dem.supervisor.released.
다음 할 일:
  - HRQ AssignmentChecker: 교육 유효 · 투입 현황 확인(hrq::api 에 조회 추가는 HRQ 프롬프트와 함께)
  - EXEC 승인 단계(PENDING_APPROVAL) · 인수인계 체크리스트. 승인자 ≠ 요청자
  - 법령 확인: 감리자 자격 · 동시 현장 수 원문 확인 → rule_param 새 행(근거 · effective_from), 예시 행은 효력 종료일만 넣는다
규칙: 한도 판정은 "기준일에 유효한 rule 행" 으로 한다. 날짜가 바뀌면 다른 값이 적용될 수 있어야 한다.
시험: TC-DEM-001 · 002 · 003 회귀, 효력일 경계(전날 · 당일), 동시 지정 2건 경합 → 1건만 성공.
끝 조건: ./gradlew :apps:erp-server:test --tests '*DemIntegrationTest*' 통과.
```

### P4-4 · P4-5. Step 4 점검표 템플릿 · Step 5 감리일지 API (끝남 — 다시 만들 때 쓰는 프롬프트)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
규칙:
  - checklist_template · item 은 append-only. GET /checklist-templates/{phase}?date= 는 기준일 최신 버전.
  - PUT /daily-logs/{wpId}/{date}: clientOpId 필수, 같은 값 재전송 = 저장된 같은 응답 + Idempotent-Replayed(재처리 0).
    지정 감리자만(403 DEM-403-001), 공백 409 DEM-409-006, If-Match 412(ETag "v{n}").
  - BR-DEM-005: photoRequired 항목은 사진 없이 PASS 불가 → 422 DEM-422-004 + invalidItems. 사진 id 는 같은 패키지 증거 사진만.
  - FAIL → 시정지시 CO-연도-번호, 기한 = rule CO_DUE_HOURS(심각도별, ⚠️ 예시), CRITICAL → stop_work_requested, dem.corrective-order.issued.
  - 다음 날 00:00 KST 이후 수신은 late_sync 표시.
시험: TC-DEM-004, 오프라인 재전송 3회 → 1건, 사진 필수 위반 422.
화면: DemLogWritePage — 브라우저 초안 저장 → 재연결 시 같은 clientOpId 재전송.
끝 조건: ./gradlew :apps:erp-server:test --tests '*DemIntegrationTest*' 통과, apps/erp-web npm test(demlog.test.tsx) 통과.
```

### P4-6. Step 6 — 증거 사진 파이프라인 (끝남 일부 · Object Lock · ZIP 다음)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
끝난 부분: core 첨부(presign → PUT → :complete) 뒤 POST /evidence/photos. 기기 해시 = attachment.sha256 = 저장소 원본 재계산이어야 함,
  아니면 409 DEM-409-007 + 별도 트랜잭션 보안 감사. 첨부는 owner_module='DEM' · 업로더 본인, 다른 패키지 중복 409 DEM-409-008. 검증 API MATCH/MISMATCH.
다음 할 일:
  - S3 호환 Object Lock(COMPLIANCE) 저장소 사용 확인(운영 prod 는 atom.evidence.store=s3 필수)
  - 증거 ZIP: manifest.json(사진별 sha256 · 촬영 시각 · 위치 · 일지 id) + 타임라인 PDF, ZIP 자체 해시 기록
  - 외부 공유본 워터마크 · 얼굴/번호판 가림(AIP 블러 포트가 생기면 연결, 원본은 보존)
규칙: MISMATCH 사진은 ZIP 에서 빼고 manifest 에 제외 사유를 적는다. 개인정보 가림 기준은 개인정보 보호법 원문 확인 뒤 정한다.
시험: TC-DEM-009 회귀, ZIP 재생성 시 같은 해시, 제외 사진 표시.
끝 조건: ./gradlew :apps:erp-server:test --tests '*DemIntegrationTest*' 통과.
```

### P4-7. Step 7 — 감리일지 자동 잠금 · Amendment (끝남 일부 · TZ · ShedLock 다음)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
끝난 부분: LogLockScheduler 00:00 KST · POST /daily-logs:lock-due. 정규화 JSON(키 정렬 · seq 정렬 · 사진은 sha256 정렬) SHA-256 + dem.daily-log.locked.
  잠긴 뒤 도착 → 202 + Amendment 초안(PENDING), 원문 해시 불변(TC-DEM-005). 본인 정정은 다른 사람 :approve/:reject.
다음 할 일: 현장 시간대별 잠금(rule LOG_LOCK_TIME 의 tz), ShedLock(공통 Step 15 와 함께), 잠금 뒤 도착 Amendment 의 PM 확인 API.
규칙: 해시 계산 규칙을 바꾸면 옛 일지 검증이 깨진다. 규칙에 버전 번호를 붙이고 옛 버전 계산기를 지우지 않는다.
시험: TC-DEM-005 회귀, 잠금 경계(23:59:59 · 00:00:00), 다중 인스턴스 잠금 1회.
끝 조건: ./gradlew :apps:erp-server:test --tests '*DemIntegrationTest*' 통과.
```

### P4-8. Step 8 — 시정지시 · 작업중지 · 에스컬레이션 (발행 끝남 · 조치 다음)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
다음 할 일:
  - 시정지시 조치 등록(시공사 회신 · 사진) → 감리원 확인 → 종결. 확인자 ≠ 조치 등록자
  - 기한 초과 에스컬레이션 배치(멱등 키 = 시정지시 id + 단계)
  - CRITICAL → 30분 안 PM · EXEC 알림(rule CRITICAL_ALERT_SLA_MIN, TC-DEM-006)
  - stop_work_requested → 프로젝트 SUSPENDED 전이(사람 확인 1회), 재개는 조치 확인 뒤
규칙: 작업중지 권한 · 절차는 산업안전보건법 · 건축물관리법 원문 확인 뒤 BR 로 적는다. 확인 전에는 "PM 확인 후 전이" 로 둔다.
시험: TC-DEM-006, 기한 경계, 같은 단계 알림 1회.
끝 조건: ./gradlew :apps:erp-server:test --tests '*DemIntegrationTest*' 통과.
```

### P4-9 · P4-10. Step 9 Flutter 감리 모드 · Step 10 해체계획서 마법사 · 구조안전성 검토 (다음)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
Step 9: Flutter SDK 가 이 PC 에 없다. 서버 계약(clientOpId · late_sync · 사진 이어 올리기)만 시험으로 고정하고 앱은 FLD 앱과 같은 저장소 계획을 따른다.
Step 10:
  - POST /api/v1/dem/work-packages/{id}/plans · PUT …/plans/{id}: sequence · equipment · debris JSON Schema 검증
  - POST /plans/{id}/safety-reviews + 항목: overall = 항목 중 NG 하나면 NG, 아니면 CONDITIONAL 하나면 CONDITIONAL, 그 외 OK
  - BR-DEM-004: NG 검토가 있으면 계획서 발행 409(설계 예시 DEM_NG_REVIEW_EXISTS → 공통 규약 코드 DEM-409-0xx 로 정한다)
  - 장비 자중 · 접지압 · 작업반경 라이브러리(dem.equipment_spec), EQP 연동은 P2
  - 검토자 ≠ 계획서 작성자. 검토 결과는 서명 뒤 불변
규칙: 해체계획서 항목 · 구조 검토가 필요한 조건은 법령 · 고시 원문을 확인하고 시드에 근거 · 시행일을 붙인다. 구조 계산 자체는 하지 않는다(외부 해석 결과의 기록 · 판정만).
끝 조건: ./gradlew :modules:dem:test 와 :apps:erp-server:test --tests '*DemIntegrationTest*' 통과.
```

### P4-11 · P4-12. Step 11 도서 · 리비전 · 해석모델 · Step 12 Transmittal · 검토의견서 (끝남 — 다시 만들 때 + 남은 것)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
규칙(끝난 부분):
  - 리비전 내부 rev_code A → B … Z → AA(RevCode), 발행 issued_rev 0, 1 …(덮어쓰기 없이 분리), 현재 발행본 1개 부분 유니크.
  - :replace-file 은 발행본에서 409 DEM-409-001(TC-DEM-008). 작성 · 검토요청 · 파일 교체자 ≠ 승인자(DEM-03).
  - POST /transmittals: APPROVED 만, 도서당 1개. FOR_CONSTRUCTION 은 그 도서 전체 리비전의 미결 OPEN · RESPONDED · REJECTED 0건이어야 함
    (BR-DEM-009, 409 DEM-409-002 + byStatus), FOR_REVIEW 는 허용. 이전 ISSUED → SUPERSEDED → 참조 해석모델 freeze → TR-연도-번호 · dem.revision.issued.
  - 검토의견 A6.3: 표 밖 전이 409 DEM-409-004, 회신 append-only, 리비전 작성자는 ACCEPT · CLOSE 불가.
남은 것: 입력문서 영향 분석(TC-DEM-010 — 해석모델이 바뀌면 그 모델을 참조한 리비전 목록), tus 대용량 업로드, 모델 메타 diff,
  RPT 표지 PDF/A · QAR 승인 이력 · Excel 왕복.
시험: TC-DEM-007(상태 3종 각각 + FOR_REVIEW 허용) · 008 회귀, TC-DEM-010.
끝 조건: ./gradlew :apps:erp-server:test --tests '*DemIntegrationTest*' 통과.
```

### P4-13. Step 13 — 지자체 제출 기록 · 감리보고서 · 완료보고서 (제출 기록 · 완료 이벤트 끝남 · 보고서 다음)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
끝난 부분: /submissions(유형별 차수 자동), :complete-demolition → COMPLETING + dem.demolition.completed(projectId · workPackageId · buildingId · completedOn · submissionId),
  FAC DemolitionCompletedListener(consumer fac.demolition-recorder) → 멸실 · 진행 중 도래 CANCELLED · fac.building.demolished, :close → dem.project.closed.
다음 할 일: 감리보고서 · 완료보고서를 RPT 포트로 생성(일지 · 시정지시 · 사진 · 비교 결과 스냅샷). 서식은 고시 원문 확인 후.
규칙: 완료 신고 뒤 멸실 처리 시점(신고 즉시인지 대장 정리 뒤인지)은 원문 확인 전까지 지금 동작을 유지하고 설계 문서에 ⚠️ 로 남긴다.
시험: DemFacContractTest(계약 JSON 왕복) · 재배달 멱등 · 병합된 건물은 정본으로 따라감.
끝 조건: ./gradlew :apps:erp-server:test --tests '*DemFacContractTest*' --tests '*DemIntegrationTest*' --tests '*GoldenPathScenarioTest*' 통과.
```

### P4-14. Step 14 — 인접 비교 · V.E · 다국어/다통화 · AI 위험요소 (인접 비교 끝남 · 나머지 다음)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
끝난 부분: POST /projects/{id}/adjacent-surveys(PRE/POST · 핀 좌표 · 폭 · 길이) · /adjacent-comparisons. AdjacentMatcher(순수):
  (건물, 층, 부재) 그룹 → 같은 유형 + 거리 ≤ ADJ_MATCH_DISTANCE_M 후보 → 헝가리안 O(n³) 1:1 최소 비용 →
  폭 + ADJ_CRACK_WIDTH_GROWTH_MM 또는 길이 + ADJ_CRACK_LENGTH_GROWTH_PCT → PROGRESSED, 미매칭 사후 NEW · 사전 REPAIRED_OR_UNCONFIRMED.
  도면 버전 불일치 422. 임계 · 결과 · SHA-256 저장(append-only).
다음 할 일: FLD 인접조사 모드 구독(fld::api), V.E, 다국어 · 다통화(TC-DEM-012), AI 위험요소(aip::api — DEM 의존 추가는 모듈 경계 결정 필요).
규칙: 임계값은 내부 기준이다. 결과 행에 그때 쓴 임계값을 함께 저장해 나중에 값이 바뀌어도 재현한다.
끝 조건: ./gradlew :modules:dem:test --tests '*DemDomainTest*' 통과(TC-DEM-011 포함).
```

### P5. golden · 시험 프롬프트

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
할 일 1 — 인접 비교 golden:
  tools/dem_golden_gen.py 를 새로 만든다. scipy.optimize.linear_sum_assignment 로 같은 입력의 1:1 매칭 · 분류를 독립 계산한다.
  합성 사례 12건 이상: 동점 거리, 0.5m 경계(0.499 · 0.500 · 0.501), 유형 다름, 그룹 다름, 사전만 · 사후만, 폭 +0.1 경계, 길이 +20% 경계.
  golden 파일 → Java AdjacentMatcher 패리티 시험(매칭 쌍 · 분류 · 총비용 일치). 동점 처리 순서를 두 구현에서 같게 정의하고 문서에 적는다.
할 일 2 — 일지 해시 golden: 정규화 JSON 규칙을 Python 으로 따로 구현해 같은 일지의 SHA-256 이 같은지 확인한다(키 순서 · 유니코드 · 숫자 표기).
시험 목록:
  - 불변: 발행 리비전 UPDATE(상태 외) · DELETE · TRUNCATE, 잠긴 일지 UPDATE, frozen 모델 UPDATE → 23001
  - 권한: PROJECT 범위 PM 이 다른 프로젝트 전이 403, 고객 주체 DEM 경로 403
  - 직무 분리 4종(DEM-03)
  - 멱등: clientOpId 재전송, HRQ 이벤트 재배달, 완료 이벤트 재배달
  - 동시성: 같은 감리자 두 현장 동시 지정 → 한도 1자리면 1건만
  - 경계: 잠금 시각, 효력일 전날 · 당일, 시정지시 기한
끝 조건: ./gradlew :modules:dem:test --tests '*Golden*' 통과, python3 tools/dem_golden_gen.py --check 가 저장된 golden 과 같다고 출력.
```

### P6. 현장 시험 · 피드백

20분 체크리스트:

1. 시험 프로젝트에서 책임감리자 없이 착공을 눌러 막힘을 확인한다.
2. 유효 자격 감리원을 지정하고 착공한다.
3. 오늘 일지를 쓰고, 사진 필수 항목을 사진 없이 저장해 본다.
4. 부적합 1건을 넣어 시정지시 번호를 확인한다.
5. 통신을 끊고 일지를 고친 뒤 다시 연결해 1건만 생기는지 본다.
6. 어제 잠긴 일지에 정정 요청을 넣고 다른 사람이 승인한다.
7. 미결 의견이 있는 도서로 시공용 발행을 눌러 막힘을 본다.
8. 인접 비교 결과 수를 현장 기록과 맞춰 본다.
9. 막힌 곳 · 바라는 것을 피드백 표에 적는다.

피드백 질문:

- 공정별 점검 항목이 실제 현장 순서와 같은가? 빠진 항목은?
- 0시 잠금이 실제 일지 작성 시간과 맞는가?
- 시정지시 기한(심각도별)이 현장 관행과 맞는가?
- 인접 비교의 0.5m · 0.1mm · 20% 기준이 민원 대응에 쓸 만한가?

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
할 일: PROMPT_BIBLE §5-6 형식으로 docs/pilot/DEM_<날짜>.md 를 만든다. 위 체크리스트 9줄 · 질문 4개.
규칙: 실제 현장 사진 · 주소는 저장소에 올리지 않는다. 피드백에서 법령 해석이 나오면 "법령 확인 필요" 로 분류한다.
끝 조건: 체크리스트 줄마다 TC-DEM 번호.
```

## 7. 근거

- `README.md` §1(DEM 모듈 그림) · §2-1 · §4-9 · §4-14(DEM 목록 API · dev 시드) · §4-16(DEM-02 · 03) · §4-17(감리일지 화면) · §5 25번 · §7 DEM 줄.
- `docs/SECURITY_REVIEW_2026-10-19.md` DEM-01 ~ 04, PTL-02.
- 코드: `modules/dem/src/main/java/com/atomeng/erp/dem/**`(DemStates · AdjacentMatcher · RevCode · DailyLogService · SupervisorService · StructuralService · EvidenceService · LogLockScheduler · HrqEventListener),
  `modules/dem/src/main/resources/db/migration/dem/V0028` · `V0029`(rule_param 8종 시드 주석) · `V0047` · `V0048`, `apps/erp-web/src/features/dem/`.
- Notion 10 https://app.notion.com/p/3fa6585be6ea818db0b3dec1e5767a2a · 10-IMPL https://app.notion.com/p/3fa6585be6ea811b85dddda7735216fe (Step 0~14 목록 · Step 10 체크리스트).

한 줄 요약: DEM 은 착공 가드 · 감리일지 잠금 · 발행 불변 · 미결 의견 차단 · 인접 비교 · FAC 멸실 연결을 끝냈고, 다음은 SAL 자동 생성 · 시정지시 조치 · 해체계획서와 구조안전성 검토이며, 법정 값은 원문 확인 뒤 효력일이 붙은 rule_param 으로만 넣는다.
