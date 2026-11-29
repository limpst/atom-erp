# RPT 보고서 엔진 — 프롬프트 세트
# RPT Report engine — prompt set

작성 2026-11-29 · 근거 README §1 · §4-7 · §5-23 · §7, Notion 06-IMPL (Step 0~14), 코드 `modules/rpt/`

## 1. 배경 설명
- 안전진단 회사가 고객에게 넘기는 결과물은 보고서 한 권이다. 이 보고서가 돈을 받는 근거이고, 법정 제출 서류다.
- RPT 는 현장조사 자료를 한 시점에 고정(snapshot)하고, 그 자료로 상태평가 · 안전등급 · 결함물량표 · 외관조사망도 · 본문을 만든다.
- 보고서는 QAR 검토 승인(`qar.review.approved`)을 받은 뒤에만 발행한다. 발행본은 누구도 고치지 못한다. 틀리면 정정본(Rev)을 새로 낸다.
- 받는 것: FLD 결함(`fld::api FldSurveyQuery`) · EQP 검교정(`CalibrationValidityPort`) · QAR 결정 이벤트. 주는 것: `rpt.report.published` → FAC 등급 이력, 발행 PDF → PTL 고객 다운로드, 납품 확인 `rpt.report.delivered` → CST 준공 청구 근거(08-IMPL Step 8 계획).

## 2. 현황

| 구분 | 끝난 것 (README §4-7 근거) | 남은 것 (README §7 근거) |
|---|---|---|
| 스키마 · 불변 | `V0019` 17개 표 · `rpt.revision_guard()` · `rpt.revision_child_guard()`(`RPT-409-010`) · `V0020` 합성 HWPX 템플릿 · `V0021` rule 시드(⚠️ 예시) · `V0022` | MinIO Object Lock(지금은 common-evidence WORM 모사) |
| rule table | `RuleTables` 검증 · `RuleTableService` 점검일 기준 DEPLOYED 버전 고정(`BLD_RC@2026.1`) · `GET /rule-sets?asOf=` | Step 2 엑셀 업로드 · QA 승인 · 배포 · 캐시 · VALIDATION 오버라이드 |
| 스냅샷 | `POST /reports/{id}/snapshots`(합성 FLD export 본문) · 정규 JSON · SHA-256 · `rpt.snapshot.frozen` · 사전검증 BLOCKING/WARNING | Step 3 FLD · FAC · HRQ 공개 API 연결 · 스냅샷 diff |
| 등급 엔진 | `GradeEngine`(지표 3종 → 부재 → 층 → 동 → 시설물 → 하한 규칙) · golden 12건(`tools/rpt_golden_gen.py`) | 처짐 · 백태 지표, 실제 보고서 golden 10건 교체(TC-RPT-001) |
| 렌더 | `DxfR12Writer` · `DefectMapPng` · `HwpxBinder` · `HwpxValidator`(부분 XSD) · `PdfConverterPort`(Gotenberg / 스텁) · anchors.json(ESTIMATED) | Step 7 SVG · DXF R2018 · 라벨 배치, Step 8 템플릿 업로드 API, Step 9 렌더 큐 · PDF/A-2b · PDF 글자 좌표 anchors |
| 발행 · 납품 | 검토 요청 → QAR 승인 → `…/publish`(SIGNING 은 서명 계획 0건으로 통과) · 납품 확인(`RPT-409-005`) · 정정본 · SUPERSEDED | Step 13 전자서명 PAdES · 서명 순서 · step-up, Step 14 납품 패키지 · FMS export · 사전/사후 비교 |
| 화면 | `features/rpt` ReportsPage · ReportDetailPage · RevisionDetailPage | Step 11 작업공간 UI · 섹션 lease, Step 10 사진대지 · 보수보강, Step 12 LLM 소견 |
| 안전성평가 | 없음(지금 엔진은 상태평가만) | 확인 필요 — 06-IMPL 에 별도 Step 이 없다. P1 · P3 에서 범위를 정한다 |

## 3. 용어 정리

| 용어 | 쉬운 뜻 | 어떻게 읽나 |
|---|---|---|
| snapshot | 보고서에 쓸 현장 자료를 한 시점에 고정한 JSON | 정규 JSON + SHA-256. 같은 입력이면 해시가 같다 |
| 상태평가 | 부재별 결함(균열 · 박리 · 철근노출)을 등급 a~e 로 매기는 일 | rule_kind `COND_RATING` |
| 안전성평가 | 구조 계산 · 내하력으로 안전 여유를 보는 일 | 정밀안전진단에서 쓴다. 지금 엔진에는 없다 |
| 안전등급 | 시설물 전체 등급 A~E | rule_kind `GRADE_BAND`, 하한 규칙(주요부재 e → 최소 D) |
| rule table | 등급 구간 · 가중치를 코드 밖 표로 둔 것 | 유효기간이 있고, 스냅샷에 버전이 고정된다 |
| golden test | Python 독립 구현과 Java 결과가 같은지 보는 시험 | GOLD-01~12, 부재 등급 · 근거 · 점수 완전 일치 |
| HWPX | 한글 문서의 XML 묶음 형식 | `mimetype` 이 STORED 첫 엔트리여야 한다 |
| DXF R12 | 캐드 도면 교환 형식(AC1009) | 외관조사망도. POLYLINE · CIRCLE · TEXT 만 쓴다 |
| anchors.json | 본문 블록이 PDF 어느 쪽 어디에 있는지 적은 파일 | QAR 코멘트 위치 기준. 지금은 ESTIMATED |
| WORM | 한 번 쓰고 못 고치는 저장소 | 발행본 · 스냅샷 보관 |
| 정정본 (Rev) | 발행 뒤 고칠 일이 생겨 새로 낸 판 | 새 판 발행 때 이전 판은 SUPERSEDED |
| FMS | 시설물 정보를 국가 시스템에 등록하는 체계 | 1단계는 파일 export + 사람 업로드 |

## 4. 법령 · 업무 기준

| 기준 | 내용 | 시스템에서 쓰는 곳 | 확인 상태 |
|---|---|---|---|
| 「시설물의 안전 및 유지관리에 관한 특별법」 | 안전점검 · 정밀안전진단 실시, 결과보고서 작성 · 제출, 결과 통보 | 보고서 유형(`reportType`) · 발행 · FMS export | ⚠️ 원문 확인 필요 |
| 같은 법 시행령 · 시행규칙 | 보고서 제출 기한 · 제출처 · 서식, 책임기술자 자격 | 발행 마감일 계산 · 서명자 자격 가드 | ⚠️ 원문 확인 필요 |
| 「시설물의 안전 및 유지관리 실시 세부지침」(국토부 고시) | 상태평가 기준표 · 안전성평가 방법 · 안전등급 산정 · 보고서 목차 | `COND_RATING` · `GRADE_WEIGHT` · `GRADE_BAND` 시드, 목차 체크(QAR AC-SEC) | ⚠️ 원문 확인 필요 (지금 시드는 예시값) |
| 「건축물관리법」 | 시설물안전법 대상이 아닌 건축물의 정기점검 · 결과 보고 | 보고서 유형 분기 | ⚠️ 원문 확인 필요 |
| FMS(시설물통합정보관리체계) 입력 서식 | 등록 항목 · 코드표 · 등록 기한 | rule_kind `FMS_MAP`(06-IMPL Step 14) | ⚠️ 원문 확인 필요 (ISS-RPT-02) |
| 책임기술자 서명 · 날인 관행 | 보고서 표지 · 결론에 책임기술자가 서명 · 날인 | SIGNING 단계 · 서명 계획(Step 13) | ⚠️ 원문 확인 필요 |
| 「전자서명법」 | 전자서명 효력 · 인증 | PAdES 서명(Step 13) | ⚠️ 원문 확인 필요 |
| 보고서 · 기록 보존 기간 | 발행본 보존 연수 | WORM 보존 기간(06-IMPL 은 10년 계획) | ⚠️ 원문 확인 필요 |
| 「개인정보 보호법」 | 사진 속 얼굴 · 차량번호 | 사진대지(Step 10) 블러 | ⚠️ 원문 확인 필요 |

규칙: 위 표의 조문 번호 · 기한 · 등급 구간은 Claude 가 기억으로 쓰지 않는다. 법제처 · 국토부 고시 원문을 확인한 사람이 값을 주면 rule_set 시드에 `legal_basis`(법령명 · 고시 번호 · 시행일)와 `effective_from` 을 붙인다.

## 5. 결론
1. 발행본 · 스냅샷 · 편집 이력은 DB 트리거로 막는다. 고칠 일은 정정본(Rev)으로만 한다.
2. 등급은 스냅샷에 고정된 rule 버전으로만 계산한다. rule 을 바꿔도 이미 낸 보고서 등급은 바뀌지 않는다.
3. rule 변경은 코드 배포 없이 바뀌는 로직이다. 그래서 엑셀 업로드 → 검증 → QA 승인 → golden 재실행 → 배포를 사람 둘이 나눠 한다.
4. 발행은 QAR 승인 이벤트를 받은 판만 한다. RPT 안에 "QAR 건너뛰기" 경로를 만들지 않는다.
5. 안전성평가 · 종합 등급 결합 규칙은 세부지침 원문을 확인하기 전까지 만들지 않는다. 지금은 상태평가 등급만 낸다고 화면에 적는다.

## 6. 프롬프트 세트

### P1. 현행 업무(As-Is) 인터뷰 질문지

| 역할 | 질문 | 왜 묻나 |
|---|---|---|
| PM(책임기술자) | 보고서 한 권을 쓰는 순서를 처음부터 말해 주세요 | 상태 전이표 · 화면 순서 |
| PM | 현장 자료가 바뀌면 이미 쓴 본문은 어떻게 고치나요 | 스냅샷 재동결 · diff 필요성 |
| PM | 상태평가 등급과 산정 결과가 다를 때 누가 무엇을 근거로 바꾸나요 | `grade/decision` 사유 · 근거 결함 규칙 |
| PM | 안전성평가(구조 계산)는 어떤 도구로 하고 결과를 어떻게 보고서에 넣나요 | 안전성평가 범위 결정 |
| PM | 종합 안전등급은 상태평가와 안전성평가를 어떻게 합치나요 | 결합 규칙 시드 |
| ENG | 외관조사망도는 무엇으로 그리나요(캐드 버전 · 레이어 이름) | DXF 버전 · 레이어 표 |
| ENG | 결함물량표 단위(m · m² · 개소)와 반올림 자리를 알려 주세요 | 집계 엔진 · NUM-002 |
| ENG | 사진대지 한 쪽에 사진 몇 장, 캡션에 무엇을 적나요 | Step 10 사진대지 |
| QA | 검토 전에 보고서에서 꼭 보는 것 다섯 가지는 | 사전검증 BLOCKING 목록 |
| QA | 등급 구간표(rule)는 누가 언제 바꾸나요. 바꾼 기록은 어디에 남나요 | rule 승인 · 배포 권한 |
| ADMIN | 발행본 PDF · 한글 파일은 어디에 몇 년 보관하나요 | WORM 보존 기간 |
| ADMIN | 고객에게 납품했다는 것을 무엇으로 증명하나요(수령증 · 메일 · 공문) | 납품 확인 증빙 · CST 준공 청구 |
| ADMIN | FMS 등록은 누가 언제 하나요. 등록 기한을 놓친 적이 있나요 | FMS export · 마감 알림 |
| PM | 발행 뒤 고친 적이 있나요. 그때 고객에게 무엇을 다시 보냈나요 | 정정본 흐름 · SUPERSEDED 표시 |
| PM | 책임기술자 서명 · 날인은 종이 · 이미지 · 전자서명 중 무엇인가요 | Step 13 서명 방식 |
| EXEC | 보고서 표지 · 목차 서식이 고객(공공 · 민간)마다 다른가요 | 템플릿 종류 수 |

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: docs/process/raw/<날짜>_rpt.md (위 질문표에 대한 인터뷰 메모), 현장에서 받은 보고서 목차 · 서식 이름 목록(내용 없음)
규칙: PROMPT_BIBLE §5-1 형식을 따른다. 사람 이름 · 고객명 · 건물 주소는 쓰지 않는다. 인터뷰에 없는 단계는 "확인 필요".
  법령 기한 · 등급 구간은 메모에 있어도 "현장 말씀 — 원문 확인 필요" 로 적는다.
만들 것: docs/process/ASIS_RPT.md — 보고서 작성 순서표(현장 자료 정리 → 상태평가 → 안전성평가 → 종합 등급 → 본문 →
  망도 · 사진대지 → 내부 검토 → 서명 · 날인 → 납품 → FMS 등록), 쓰는 파일 목록(한글 · 캐드 · 엑셀), 문제, 예외(정정 · 재발행), mermaid 1개.
끝 조건: 모든 단계에 "누가" · "어디에 적나" 가 있다. 마지막 줄에 확인 필요 항목 수.
```

### P2. 사용자 업무 매뉴얼

| 역할 | 할 일 |
|---|---|
| PM | 보고서 만들기 · 스냅샷 동결 · compose · 등급 확정 · 검토 요청 · 발행 · 납품 확인 · 정정본 |
| ENG | 섹션 본문 편집(잠금 블록 제외) · 망도 확인 |
| QA | rule 초안 검증 · 승인(구현 예정) |
| ADMIN | 납품 확인 · 템플릿 관리(구현 예정) |
| CUSTOMER | PTL 에서 발행본 다운로드(PTL 매뉴얼) |

체크리스트 씨앗:
1. PM 이 보고서를 만들고 스냅샷을 동결하면 해시가 보인다.
2. 검교정이 끝난 장비로 잰 결함이 있으면 동결이 BLOCKING 으로 멈춘다.
3. compose 뒤 등급 결과에 부재 · 지표 · 값 · 구간 근거가 보인다.
4. 산정과 다른 등급으로 확정하면 사유 100자 · 근거 결함을 요구한다.
5. 수치 블록을 고치려 하면 `RPT-422-002` 가 보인다.
6. 같은 스냅샷을 두 번 동결해도 해시가 같다.
7. QAR 승인 전 발행 버튼은 409 를 낸다.
8. 발행 뒤 PDF · HWPX · DXF 를 내려받고 해시가 화면 값과 같다.
9. 납품 확인을 두 번 누르면 `RPT-409-005` 가 보인다.
10. 정정본을 발행하면 이전 판에 "SUPERSEDED" 가 보인다.
11. rule 엑셀을 올리면 검증 오류 줄 번호가 보인다(구현 예정).
12. 스냅샷 두 판의 diff 가 결함 추가 · 삭제 · 변경 수로 보인다(구현 예정).

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: docs/process/ASIS_RPT.md, README §4-7, apps/erp-web/src/features/rpt/*.tsx (지금 화면)
규칙: PROMPT_BIBLE §5-2 형식. 위 체크리스트 씨앗 12줄을 시작점으로 쓰고 As-Is 에서 나온 줄을 더한다.
  없는 화면 · API 는 "(구현 예정)" 표시. 발행 · 납품 확인은 되돌리기 toast 대상이 아니다(불변) — 확인 대화상자 문구를 적는다.
만들 것: docs/manual/RPT.md — 역할별 할 일 순서표 · As-Is 대응표 · 되돌리기 정책 · 20분 체크리스트 · 피드백 표
끝 조건: 체크리스트 줄마다 BR-RPT 번호 또는 "새 규칙 필요". 오류 번호는 코드에 있는 것만(grep 'RPT-4' modules/rpt/src/main).
```

### P3. 설계 맞추기

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: docs/manual/RPT.md, Notion 06 · 06-IMPL(https://app.notion.com/p/3fa6585be6ea816ca4cddc1ce0224b21), README §4-7 · §5-23,
  modules/rpt/src/main/resources/db/migration/rpt/V0019~V0022, ReportStatus.java
규칙: 지금 상태 DRAFT → SNAPSHOT_FROZEN → COMPOSING → IN_REVIEW → APPROVED → SIGNING → PUBLISHED → DELIVERED → SUPERSEDED 를 바꾸지 않는다.
  매뉴얼에 없는 기능은 넣지 않고 "매뉴얼 추가 필요" 로 적는다. 법령 값은 §4 표 방식(⚠️ 원문 확인 필요).
만들 것: docs/RPT_DESIGN.md
  - 데이터: 불변 대상(report_revision · snapshot · block_edit · delivery_confirmation · 발행 파일) 과 지키는 트리거
  - 상태 전이표(허용 · 거부 조합 81개 기준) · 전이별 권한 · 이벤트
  - BR-RPT-NNN 씨앗 10~20개(규칙 · 이유 · 오류 코드). 예: 스냅샷 rule 고정(BR-RPT-002) · 등급 override 사유 ·
    QAR 승인 전 발행 금지 · 발행본 불변 · 정정본만 허용 · 납품 확인 1회 · rule 배포는 QA 승인 뒤 · 안전성평가 미구현 표시
  - 권한표: PM · ENG · QA · ADMIN · EXEC × 동결 · compose · 편집 · 등급 확정 · 검토 요청 · 발행 · 납품 확인 · rule 승인
  - 이벤트: 보냄 rpt.snapshot.frozen · rpt.report.drafted · published · delivered · superseded (payload = fac::api ReportPublishedContract),
    받음 qar.review.approved/rejected (멱등 = core.processed_event)
  - 외부 연동: Gotenberg · FMS 파일 · (후속) 전자서명
끝 조건: 매뉴얼 체크리스트 줄마다 TC-RPT 번호 1개 이상. 설계와 다른 점은 README §5-23 과 맞춘다.
```

### P4-1. Step 1 스키마 · 불변 트리거 (끝남 — 다시 만들 때 쓰는 프롬프트)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: docs/RPT_DESIGN.md, README §4-7 스키마 · 불변 줄
규칙: 기준선 파일 V0019~V0022 는 고치지 않는다. 다시 만들 때도 같은 이름 · 같은 내용이어야 MigrationBaselineTest 가 통과한다.
만들 것: rpt 17개 표, rpt.revision_guard()(PUBLISHED · DELIVERED · SUPERSEDED 의 해시 · 파일 키 · 스냅샷 · 발행 정보 변경 · DELETE · TRUNCATE 거부 RPT-409-010),
  rpt.revision_child_guard()(발행 판의 섹션 · 블록 · 등급 · 앵커 행 변경 거부), rule_set DEPLOYED 겹침 트리거(RPT-409-011)
끝 조건: ./gradlew :modules:rpt:test --tests '*RptMigrationTest*' 통과 · DB 직접 UPDATE/DELETE/TRUNCATE 시험이 전부 예외.
```

### P4-2. Step 2 Rule Table 엔진 — 엑셀 업로드 · QA 승인 · 배포 (다음)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: RuleTables.java · RuleTableService.java · V0021 시드 · tools/rpt_golden_gen.py · 06-IMPL Step 2
규칙:
  - rule 은 코드 배포 없이 바뀌는 로직이다. 업로드한 사람 ≠ 승인한 사람(직무 분리). 승인 전에는 계산에 쓰지 않는다.
  - 상태: DRAFT → VALIDATED → APPROVED(QA) → DEPLOYED. DEPLOYED 는 유효기간이 겹치면 안 된다(기존 트리거 재사용).
  - 배포 조건: golden 재실행 결과(기존 GOLD-01~12 의 등급이 바뀌었는지 목록)를 승인 화면에 보인다. 바뀐 사례가 있으면 사유 필수.
  - 모든 rule_set 에 legal_basis(법령 · 고시명 · 시행일)와 effective_from 을 받는다. 값이 원문 확인 전이면 "⚠️ 예시" 표시를 유지.
  - 엑셀은 첫 시트만, 행 1만 · 열 32 상한. 수식 셀은 거부(값만).
만들 것:
  1. 마이그레이션 V<다음 번호>__rpt_rule_admin.sql: rule_set 에 status VALIDATED/APPROVED · uploaded_by · approved_by · approved_at ·
     golden_diff jsonb, CHECK(uploaded_by <> approved_by), 권한 rpt:rule:upload(QA · ADMIN) · rpt:rule:approve(QA 책임) 시드
  2. domain RuleWorkbookParser(순수 Java): 열 = rule_kind · facility_class · item_key · 구간 상한 · 등급 · 단위 · 가중치. 오류는 줄 번호 목록
  3. service RuleAdminService: upload → validate(RuleTables 단조성 · 단위 · else 마지막) → approve(golden 재계산) → deploy
  4. API POST /api/v1/rpt/rule-sets:upload (multipart) · POST /rule-sets/{id}:validate · :approve · :deploy (If-Match, Idempotency-Key)
  5. 이벤트 rpt.rule-set.deployed (ruleSetId · ruleKind · version · effectiveFrom)
  6. 웹 features/rpt RuleSetsPage: 업로드 · 오류 줄 · golden 차이 표 · 승인 버튼(본인 업로드 건은 꺼짐)
시험: TC-RPT-011(가칭) 엑셀 오류 줄 · 단조성 위반 422 · 본인 승인 403 · 겹침 409 RPT-409-011 · 배포 뒤 기존 스냅샷 등급 불변 ·
  재업로드 멱등. ./gradlew :modules:rpt:test --tests '*RuleWorkbook*' 와 :apps:erp-server:test --tests '*RptRuleAdmin*'
끝 조건: [공통 끝 조건] + 엑셀 업로드 → 검증 → 승인 → 배포 1회를 통합 시험으로 재현. README §4-7 · §5-23 갱신.
```

### P4-3. Step 3 스냅샷 — 공개 API 연결 · diff (다음)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: README §5-23("FLD · FAC · HRQ 스냅샷 API 가 없어 요청 본문으로 받음"), fld::api FldSurveyQuery, fac::api, hrq::api, 06-IMPL Step 3
규칙:
  - RPT 는 다른 모듈을 ::api 로만 읽는다. 필요한 공개 조회가 없으면 그 모듈 api 패키지에 읽기 인터페이스만 더하고 구현은 그 모듈 안에 둔다.
    allowedDependencies 변경은 ModularityTests 로 확인한다(rpt 는 지금 core · fac · eqp. fld · hrq 추가가 필요하면 순환이 없는지 먼저 본다).
  - 요청 본문 방식은 시험 · 이관용으로 남기되 source=REQUEST_BODY 로 표시한다. 운영 기본은 source=MODULE_API.
  - 스냅샷에 source_watermarks(모듈별 마지막 이벤트 id)를 넣는다. 동결 뒤 원천이 바뀌면 "원천 변경 N건" 만 보이고 자동 재동결은 하지 않는다.
  - diff 는 JSON Patch(RFC 6902) + 요약(결함 추가 · 삭제 · 변경 수). 배열 정렬 키는 기존 정규화 규칙 그대로.
만들 것:
  1. fac::api 에 동 · 층 · 부재 그룹(부재 수) · 연면적 조회, hrq::api 에 참여 기술자 자격 조회(이미 있으면 재사용)
  2. SnapshotAssembler(모듈 API → SnapshotDocument v1), 기존 정규 JSON · SHA-256 재사용
  3. GET /api/v1/rpt/reports/{id}/snapshots/{ver}/diff?base= · 응답 patch[] · summary
  4. fld.defect.changed 구독 → 원천 변경 카운터(멱등 core.processed_event)
  5. 웹 RevisionDetailPage 에 "원천 변경" 배지 · diff 표
시험: 같은 원천 100회 동결 해시 동일(TC-RPT-002 재사용) · 결함 1건 폭 변경 → replace 1건 · 원천 변경 뒤 기존 판 불변 ·
  ModularityTests. ./gradlew :apps:erp-server:test --tests '*RptIntegrationTest*' --tests '*ModularityTests*'
끝 조건: [공통 끝 조건] + 골든 패스(GoldenPathScenarioTest)가 요청 본문 없이 모듈 API 로 동결해 통과.
```

### P4-4. Step 4 · 5 사전검증 · 집계 · 결함물량표 (끝남 — 다시 만들 때 쓰는 프롬프트)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: README §4-7 "스냅샷 · 사전검증" · "compose" 줄
규칙: BLOCKING 이면 SNAPSHOT_FROZEN → DRAFT, compose 는 RPT-409-002. 검교정 판정은 eqp::api CalibrationValidityPort 측정일 기준.
만들 것: BLOCKING VAL-MEMBER-UNCLASSIFIED · GROUP-MISSING · BUILDING-UNKNOWN · CRACK-WIDTH-NULL · DEFECT-TYPE/ID · CALIBRATION-EXPIRED,
  WARNING DRAWING-POLYLINE-MISSING, 결함물량표 · 섹션 5개(개요 · 물량표 · 망도 · 상태평가 · 종합 의견) · 수치 블록 잠금 · rpt.report.drafted 1회
끝 조건: TC-RPT-003 · ./gradlew :apps:erp-server:test --tests '*RptIntegrationTest*' 통과.
```

### P4-5. Step 6 상태평가 · 안전등급 엔진 + golden (끝남 — 다시 만들 때 쓰는 프롬프트)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: GradeEngine.java · tools/rpt_golden_gen.py · golden/cases/GOLD-01~12.json
규칙: BigDecimal 만. 층 가중 재정규화 6자리, 시설물 3자리, 반올림 HALF_UP. 근거(evidence)는 지표 · 값 · 단위 · 등급 · 구간 상한 · 결함번호.
  하한 규칙(주요부재 e → 최소 D). 시드 값은 ⚠️ 예시 — 세부지침 원문 확인 뒤 P4-2 경로로 교체한다. 코드에 구간 숫자를 넣지 않는다.
만들 것: 지표 → 부재 → 층 → 동(AVG / AVG_WORST_BLEND) → 시설물(연면적 가중) → GRADE_BAND, 결과 정규 JSON SHA-256
끝 조건: python tools/rpt_golden_gen.py 재생성 diff 0 · ./gradlew :modules:rpt:test --tests '*GradeEngineGoldenTest*' 12/12.
```

### P4-6. Step 7 · 8 · 9 망도 · HWPX · PDF (끝남 일부 — 다음은 템플릿 업로드 · PDF/A)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: DxfR12Writer · DefectMapPng · HwpxBinder · HwpxValidator · PdfConverterPort, README §5-23(R12 · DOM · 부분 XSD · 동기 렌더)
규칙: 끝난 부분(R12 엔티티 · 레이어 9개 · HWPX mimetype STORED · RunNormalizer · 부분 XSD 검증 · Gotenberg/스텁)은 동작을 바꾸지 않는다.
  다음 작업은 하나씩: (a) 템플릿 업로드 API(매니페스트 검증, FR-RPT-013) (b) 한글 실제 저장본 대비 golden — 합성 서식만, 회사 서식 원본은 넣지 않는다
  (c) PDF/A-2b 변환 · veraPDF 검사 (d) PDF 글자 좌표 anchors(source=PDF_TEXT). 렌더 큐(Redis)는 공통 Step 2 뒤.
만들 것: 선택한 하나의 domain · API · 시험. 템플릿 업로드는 POST /api/v1/rpt/templates/{id}/versions(ADMIN, If-Match) + HwpxTemplateChecker.
시험: HWPX 음성 6종 유지 · 새 음성 사례 · DXF 구조 · ./gradlew :modules:rpt:test --tests '*HwpxTest*' --tests '*DrawingAndPdfTest*'
끝 조건: [공통 끝 조건] + anchors.json 형식이 바뀌면 QAR 앵커 시험(QarIntegrationTest)도 통과.
```

### P4-7. Step 13 QAR 연동 · 발행 · 납품 · 정정 (끝남 일부 — 다음은 전자서명 · step-up)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: README §4-7 "발행 · 납품 · 정정" 줄, RptSubscriptionContracts, QarRptContractTest, 06-IMPL Step 13
규칙:
  - 끝난 것: review-request → qar.review.approved → APPROVED → publish(SIGNING 은 서명 계획 0건) → PUBLISHED · WORM · 납품 확인 · 정정본.
  - 다음: 서명 계획(책임기술자 · 참여기술자 순서), 서명자 자격은 hrq::api 기준일 조회, 승인 동작은 step-up(acr=urn:atom:loa:2, auth_time 5분).
    서명 방식(PAdES · 이미지 날인)은 P1 답을 받기 전에 정하지 않는다 — 포트(SignaturePort) + 스텁까지만.
  - 자격 만료(hrq.credential.expired)된 서명자는 SIGNING 을 막는다.
  - 서명 뒤 PDF 해시가 바뀌므로 발행 해시 = 서명 뒤 PDF. 서명 전 해시도 함께 남긴다.
만들 것: rpt.signature_plan · signature 표(새 번호, append-only) · SignaturePort · StepUpAuthGuard(공통 위치는 common-identity 검토) · 시험 대역
시험: TC-RPT-006(서명 순서 위반 409) · step-up 없는 토큰 401 · 자격 만료 서명자 409 · 발행본 해시 재계산 일치 · QAR 반려 → COMPOSING.
  ./gradlew :apps:erp-server:test --tests '*RptIntegrationTest*' --tests '*QarRptContractTest*' --tests '*RptSecurityRegressionTest*'
끝 조건: [공통 끝 조건] + "QAR 승인 전 발행 409 → 승인 후 200" 시험이 그대로 통과.
```

### P4-8. Step 14 납품 패키지 · FMS export · 사전/사후 비교 (다음 — 후순위)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: 06-IMPL Step 14, §4 법령 표의 FMS 줄, P1 의 FMS 답
규칙: FMS 는 1단계 파일 export + 사람 업로드. 자동 제출 없음. FMS_MAP rule 은 P4-2 경로(업로드 · QA 승인)로만 넣는다.
  FMS 입력 서식 · 등록 기한은 원문 확인 전이면 시드를 "⚠️ 예시" 로 두고 export 결과 첫 줄에 같은 경고를 쓴다.
  필수값 누락이면 export 를 막고 누락 항목 목록을 돌려준다. 제출 기록 API 는 제출일 · 외부 접수번호만 받는다.
만들 것: PackageBuilder(MANIFEST.sha256) · FmsExporter · POST /revisions/{id}/fms-exports · POST /fms-exports/{id}:submitted · rpt.fms.exported
시험: 누락 항목 422 · 같은 판 재export 동일 해시 · 제출 기록 1회 · TC-RPT-009(사전/사후)는 별도 프롬프트로 나눈다.
끝 조건: [공통 끝 조건] + export 파일을 합성 판으로 만들어 해시가 MANIFEST 와 같다.
```

### P5. golden · 시험 프롬프트

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: tools/rpt_golden_gen.py, modules/rpt/src/test/resources/golden/, GradeEngineGoldenTest
규칙: Python 은 Decimal 독립 구현. Java 코드를 보고 옮기지 않는다(설계 문서 · rule JSON 만 보고 짠다). 합성 사례만. 실제 보고서 수치는 넣지 않는다.
만들 것(새 사례를 더할 때):
  - 경계값: 구간 상한과 정확히 같은 값 · 0 · 지표 결측(BLOCKING) · 부재 1개 층 · 결함 없는 동
  - rule 버전: 시행일 전날 · 당일 점검일 → 다른 버전 고정
  - 하한 규칙 · 분포 보정 · AVG_WORST_BLEND
  - 불변: 발행 판 UPDATE · DELETE · TRUNCATE, 자식 표 INSERT 거부
  - 권한: ENG 등급 확정 403 · 다른 프로젝트 PM 403(RptAccess)
  - 멱등: 같은 Idempotency-Key 동결 재전송 → Idempotent-Replayed · qar.review.approved 두 번 → 한 번만 APPROVED
  - 동시성: 같은 판 두 사람 섹션 저장 → 두 번째 If-Match 실패
끝 조건: python tools/rpt_golden_gen.py 후 git diff 가 새 사례 파일만 · ./gradlew :modules:rpt:test 통과 · 사례 수를 README §4-7 TC 줄에 반영.
```

### P6. 현장 시험 · 피드백

20분 체크리스트:
1. 합성 보고서를 만들고 스냅샷을 동결한다. 해시를 적는다.
2. 같은 자료로 다시 동결해 해시가 같은지 본다.
3. compose 뒤 등급 근거 표에서 결함 하나를 골라 값이 맞는지 본다.
4. 등급을 바꿔 확정해 본다(사유 · 근거 요구 확인).
5. 잠금 수치 블록을 고쳐 본다(거부 확인).
6. 검토 요청 → (QA 역할로) 승인 → 발행한다.
7. PDF · HWPX · DXF 를 내려받아 한글 · 캐드에서 열어 본다.
8. 납품 확인을 누르고, 정정본을 만들어 발행한다.
9. 이전 판에 SUPERSEDED 가 보이는지 본다.

피드백 질문:
- 상태평가 근거 표만 보고 등급을 설명할 수 있었나요. 빠진 칸은 무엇인가요.
- 내려받은 한글 파일을 회사 서식으로 바로 쓸 수 있나요. 고쳐야 한 곳은 어디인가요.
- 망도 DXF 의 레이어 · 기호가 지금 쓰는 캐드 도면과 맞나요.
- 정정본을 낼 때 고객에게 보낼 안내문에 무엇이 들어가야 하나요.
- 안전성평가 결과는 어디에 넣어야 하나요(별권 · 본문 표 · 첨부).

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: docs/manual/RPT.md 체크리스트, 위 9줄 · 질문 5개
규칙: PROMPT_BIBLE §5-6 형식. 합성 자료만. 현장 PC 에서 실제 보고서를 열 때는 저장소에 올리지 않는다.
만들 것: docs/pilot/RPT_<날짜>.md (준비 · 체크리스트 · 피드백 표 · 알려 둘 한계: 상태평가만 · 서명 없음 · anchors 추정 · 합성 템플릿)
끝 조건: 체크리스트 9줄 이하, 줄마다 TC-RPT 번호.
```

## 7. 근거
- README.md §1(모듈 그림) · §2-1(마이그레이션 규칙, 브랜치 최대 V0057) · §4-7 · §5 23번 · §6 골든 패스 · §7 "RPT 다음"
- docs/PROMPT_BIBLE.md §5-0 · §5-1~§5-7 · §5-5-6
- Notion 06-IMPL https://app.notion.com/p/3fa6585be6ea816ca4cddc1ce0224b21 (Step 0~14 목록 · Step 2 · 3 · 13 · 14 문구, 2026-10-18 판)
- 코드: modules/rpt/src/main/resources/db/migration/rpt/V0019~V0022 · ReportStatus.java · GradeEngine · RuleTables · tools/rpt_golden_gen.py ·
  modules/rpt/src/test(GradeEngineGoldenTest · HwpxTest · DrawingAndPdfTest · RptMigrationTest) · apps/erp-server/src/test(RptIntegrationTest · QarRptContractTest · RptFacContractTest · RptSecurityRegressionTest)

한 줄 요약: RPT 는 고정한 현장 자료와 고정한 rule 버전으로만 등급과 보고서를 만들고, QAR 승인 뒤 발행한 판은 DB 가 막아 정정본으로만 고치게 하며, 다음 일은 rule 업로드 승인 · 스냅샷 공개 API · diff 다.
