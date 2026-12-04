# HRQ 인력 · 자격 — 프롬프트 세트
# HRQ Personnel & Qualifications — prompt set

작성 2026-11-29 · 근거 README §4-2 · §4-15 · §4-16 · §5-18 · §7, Notion 03-IMPL (Step 0~14), 코드 `modules/hrq/`

## 1. 배경 설명

- 안전진단 회사는 사람의 자격으로 일을 받는다. 책임기술자 자격이 없으면 정밀안전진단을 맡을 수 없다.
- 안전진단전문기관은 등록을 유지하려면 분야별 · 등급별 기술인력 수를 채워야 한다. 한 명이 퇴사해도 등록요건이 무너질 수 있다.
- HRQ 는 기술자 등급 · 자격증 · 교육 이수 · 투입 · 근무시간(타임시트)을 한곳에 둔다.
- 다른 모듈과 주고받는 것:
  - CST 에 확정 · 정정 타임시트와 근무일 기준 등급(`gradeOf`)을 준다. CST 는 이것으로 인건비를 적는다.
  - DEM 은 감리자 지정 때 자격을 묻고(`credentialsOf`), 자격 만료 · 퇴사 이벤트를 받는다.
  - QAR · RPT 는 서명 시점 자격 재검증을 기다린다(아직 연결 전). SAL 은 투입 가능 인력 조회를 기다린다(아직 없음).
  - FCD 는 퇴사 이벤트를 받아 카드에 "정지 검토" 표시를 한다.

## 2. 현황

| 구분 | 끝난 것 (README §4-2 · §4-15 · §4-16 근거) | 남은 것 (README §5-18 · §7 · 03-IMPL 근거) |
|---|---|---|
| 스키마 | `V0009` employee · employee_termination · grade_history(EXCLUDE) · credential · training_course · training_renewal_rule · training_record · registration/role_requirement/concurrency 규칙 · allocation · timesheet_entry(리비전) · month_close · notification_log | compliance_snapshot · what-if · 장애인 고용 표 · 민감정보 DB 롤(Step 1 나머지) |
| 규칙 시드 | `V0010` 등록요건 · 책임자격 · 동시수행 · 교육주기, 모두 ⚠️ 예시(approved_by NULL) | QA · 법무 시트 → 생성 스크립트(Step 6), 실제 법령 값 확인 |
| 등급 · 자격 | 등급 변경(이력 종료 + 신규) · 자격 등록(PENDING) · 승인/반려 · 이전 레코드 SUPERSEDED | 교육 이수 등록 API(표만 있고 Java 코드 없음 — 확인함) |
| 만료 알림 | 06:00 스캔, D-90/60/30/7(`atom.hrq.expiry.thresholds` 기본값), notification_log 멱등, `hrq.credential.expired` 1회 | 알림 채널 연결(지금은 기록 + 로그만) |
| 등록요건 | `ComplianceEngine`(높은 요건부터, 낮은 적격 등급부터 소모), `GET /compliance`, `GET /compliance:forecast`(실데이터 변화점) | 06:10 배치 · `hrq.compliance.at-risk` · what-if 저장(Step 8) |
| 퇴사 | 퇴사 예정 · 확정, `hrq.employee.terminated`(activeAllocationIds 포함) | 더존 동기화에서 퇴사 수신(Step 2) |
| 타임시트 | 주간 저장 · 제출 · RESP 승인(V0039) · 정정 리비전 · 월 마감 · 재오픈 · 수신함 API | `fld.site.checked-in` 자동 초안 |
| 공개 API | `HrqQueryApi.gradeOf` · `credentialsOf`(DEM 사용) | `checkEligibility` · `canSignReport` · `activeStaff`(Step 13), 투입 가능 조회 |
| 배정 · 제약 | allocation 표만 | ConstraintChecker(Step 9) · 배정 서비스 · override(Step 10) · 리소스 플래너(Step 11) |
| 시험 | TC-HRQ-005 · 006 · 007 · 011 · 012 · 013, ComplianceEngine golden 8건 | TC-HRQ-001 · 002 · 003 · 004 · 008 · 009 · 010 |
| 웹 | 인력 · 자격, 등록요건 예측, 월 마감, 타임시트 화면 | 리소스 플래너 · what-if 화면 |
| 표준사업장 지표 (2026-12-03) | `V0069` `hrq.disability_profile`(민감정보) · `hrq.wage_month` · `hrq.standard_workplace_rule`(시행일 · verified=false ⚠️) · API `GET /api/v1/hrq/standard-workplace/metrics` · `GET /api/v1/hrq/standard-workplace/rules` · `GET /api/v1/hrq/standard-workplace/roster`(이름 가림, 조회마다 VIEW_PII 감사) · 권한 `hrq:standard-workplace:read`(EXEC · ADMIN · AUDITOR) · `hrq:disability:read`(ADMIN · AUDITOR), 모두 ALL · 코드 `StandardWorkplaceController` | 법령 원문 확인(장애인고용법 · 시행령 · 최저임금 고시) · 더존 임금 연동 |
| 장애 인정 만료 임박 집계 (2026-12-04 묶음 AA) | `V0087` 권한 `hrq:disability:expiry-summary`(ADMIN, ALL) · API `GET /api/v1/hrq/disability-profiles/expiring-summary?days=` → `{asOf, days, until, count}` 건수만(직원 id · 사번 · 이름 · 장애 정도 없음, 장애 정도 암호문을 풀지 않음) · 감사 없음(집계, 표준사업장 `/metrics` 와 같은 규칙) · 기본 창 `atom.hrq.disability.expiring-days`(30), 요청 1~366일 · Flutter 내 할 일 배지 출처를 이 API 로 바꿈(배지마다 VIEW_PII 감사가 쌓이던 문제 해소) · 코드 `DisabilityExpiryController` · `DisabilityExpiryService` | 누가 만료되는지는 명단 화면(`GET /disability-profiles`, VIEW_PII 감사) |

## 3. 용어 정리

| 용어 | 쉬운 뜻 | 어떻게 읽나 |
|---|---|---|
| 기술인 등급 | 건설기술 진흥법 기준 초급 · 중급 · 고급 · 특급 구분 | 코드 JUNIOR · INTER · SENIOR · MASTER |
| 책임기술자 | 안전점검 · 정밀안전진단을 책임지고 서명하는 기술자 | role_requirement_rule 의 role = RESPONSIBLE |
| 등록요건 | 안전진단전문기관이 유지해야 하는 분야별 · 등급별 최소 인원 | registration_rule, 값은 ⚠️ 예시 |
| count_upward | 높은 등급 사람을 낮은 등급 자리 수에 넣어 셀 수 있는지 | 규칙 행마다 true/false |
| credential | 자격증 1건. 상태 PENDING → VALID → EXPIRING → EXPIRED | SUPERSEDED = 같은 종목 새 기록으로 대체 |
| training_record | 법정 교육 이수 1건 | training_renewal_rule 의 valid_months 로 다음 교육일을 구한다 |
| allocation | 직원을 프로젝트에 역할과 기간으로 투입한 기록 | 동시 수행 한도 검사의 입력 |
| 변화점 (change point) | 등록요건 결과가 바뀔 수 있는 날짜(입사 · 퇴사 · 만료 · 승급) | forecast 는 이 날짜들만 계산한다 |
| what-if | 가상 퇴사 · 채용을 넣어 미래 등록요건을 보는 계산 | 실제 기록은 바꾸지 않는다 |
| 리비전 (revision) | 확정 타임시트를 고칠 때 쌓는 새 판 | 옛 판은 SUPERSEDED, 지우지 않는다 |
| 더존 동기화 | 더존 인사 DB View 를 읽어 HRQ 직원을 맞추는 일 | 단방향 읽기. 더존에는 쓰지 않는다 |
| rule seed | 법령 값을 넣은 규칙 행. effective_from · legal_reference 필수 | 시행일이 다르면 새 행을 더한다 |

## 4. 법령 · 업무 기준

| 기준 | 내용 | 시스템에서 쓰는 곳 | 확인 상태 |
|---|---|---|---|
| 시설물의 안전 및 유지관리에 관한 특별법(시설물안전법) · 시행령 | 안전진단전문기관 등록요건(기술인력 분야 · 등급 · 인원) | registration_rule · ComplianceEngine | ⚠️ 원문 확인 필요 |
| 시설물안전법 시행령 · 시행규칙 | 안전점검 · 정밀안전진단 실시자와 책임기술자 자격요건(종류별) | role_requirement_rule · `canSignReport`(다음) | ⚠️ 원문 확인 필요 |
| 시설물안전법 시행규칙 | 안전점검 · 진단 교육(신규 · 정기)의 이수 시간과 주기 | training_course · training_renewal_rule | ⚠️ 원문 확인 필요 |
| 건설기술 진흥법 · 시행령 | 건설기술인 등급(초급 ~ 특급) 산정 방식과 경력 인정 | grade_history · `gradeOf` | ⚠️ 원문 확인 필요 |
| 건설기술 진흥법 · 시행규칙 | 건설기술인 교육 · 훈련(기본 · 전문) 이수 의무 | training_record | ⚠️ 원문 확인 필요 |
| 건축물관리법 · 시행령 | 건축물 정기점검 · 긴급점검 수행자 자격 | role_requirement_rule 의 inspection_type 추가 후보 | ⚠️ 원문 확인 필요 |
| 국가기술자격법 | 기술사 · 기사 등 국가기술자격 종류 | credential_type(category NATIONAL) | ⚠️ 원문 확인 필요 |
| 동시 수행 한도 | 책임기술자가 동시에 맡을 수 있는 현장 수 | concurrency_rule(시드 예시 3) | ⚠️ 원문 확인 필요 |
| 개인정보 보호법 | 주민번호 · 건강 · 장애 정보 처리 제한, 접근 기록 | 민감정보 롤 · 조회 감사(Step 14) | ⚠️ 원문 확인 필요 |
| 장애인고용촉진 및 직업재활법 | 의무고용률 월 지표 | disability_employment_monthly(Step 14) | ⚠️ 원문 확인 필요 |
| 업계 관행: 경력증명서 · 경력수첩 | 협회 발급 경력증명서로 등급 · 경력을 확인 | 자격 · 등급 승인 때 첨부 | 확인 필요(현장 인터뷰) |

규칙: 위 값을 코드 상수로 넣지 않는다. 규칙 표 행으로 넣고 `effective_from` · `legal_reference`(법령명 · 조문 · 확인일)를 채운다.
확인 전 시드는 `approved_by NULL` 로 두고 화면에 "⚠️ 예시" 를 보인다.

## 5. 결론

1. 법령 값(등급 인원 · 교육 주기 · 동시 수행 한도)은 시행일이 있는 규칙 행으로만 둔다. 법이 바뀌면 행을 더하고 옛 행은 남긴다.
2. 자격 판정은 "기준일" 을 받는다. 서명일 · 투입일 · 측정일 기준으로 다시 계산할 수 있어야 한다.
3. 만료 · 퇴사는 상태를 바꾸고 이벤트 1회만 낸다. 받는 쪽(DEM · QAR · FCD)이 무엇을 막을지 정한다. HRQ 는 남의 기록을 직접 바꾸지 않는다.
4. 배정 HARD 위반은 막고, SOFT 위반만 EXEC 가 사유를 적어 넘긴다. override 기록은 지우지 못한다.
5. 더존은 읽기만 한다. 더존 값과 HRQ 값이 다르면 덮어쓰지 않고 차이 목록을 사람에게 보인다.

## 6. 프롬프트 세트

### P1. 현행 업무(As-Is) 인터뷰 질문지

| # | 대상 역할 | 질문 | 왜 묻나 (설계 결정) |
|---|---|---|---|
| 1 | ADMIN(인사) | 기술자 등급은 무엇으로 확인하나? 경력증명서를 몇 년마다 다시 받나? | 등급 승인 첨부 · 재확인 주기 |
| 2 | ADMIN | 자격증 원본 · 사본은 어디에 두나? 누가 진위를 보나? | credential 승인자 · 첨부 필수 여부 |
| 3 | ADMIN | 법정 교육 이수증은 누가 모으나? 미이수자를 언제 알게 되나? | training_record 입력 주체 · 알림 시점 |
| 4 | ADMIN | 더존 인사에 무엇이 있고 무엇이 없나(등급 · 자격 · 교육)? | 동기화 필드 범위(Step 2) |
| 5 | ADMIN | 퇴사 예정을 언제 아나? 퇴사일 전에 등록요건을 보나? | forecast · what-if 자동 실행 |
| 6 | EXEC | 등록요건이 모자랄 뻔한 적이 있나? 그때 무엇을 했나? | at-risk 경보 기준 · 받는 사람 |
| 7 | EXEC | 책임기술자 동시 수행 한도를 넘겨야 했던 적이 있나? 누가 허락했나? | override 권한 · 사유 형식 |
| 8 | PM | 투입 인력을 고를 때 무엇을 보나(등급 · 자격 · 다른 현장 · 휴가)? | ConstraintChecker 규칙 7종 확정 |
| 9 | PM | 투입 변경은 누가 어디에 적나(엑셀 · 메신저)? | allocation 변경 이력 · 승인 |
| 10 | PM | 타임시트는 주 단위인가 일 단위인가? 현장 체류 시간을 어떻게 적나? | timesheet 단위 · 현장 체크인 연결 |
| 11 | ENG | 자격 만료 알림을 받은 적이 있나? 몇 일 전이 쓸모 있었나? | D-90/60/30/7 기준 확인 |
| 12 | ENG | 교육 일정을 스스로 찾나, 회사가 잡아 주나? | 교육 신청 화면 필요 여부 |
| 13 | QA | 보고서 서명 전에 서명자 자격을 누가 확인하나? | `canSignReport` 호출 위치 |
| 14 | QA | 자격이 만료된 사람이 쓴 보고서가 진행 중이면 어떻게 하나? | `hrq.credential.expired` 소비 규칙 |
| 15 | FIN | 등급별 단가는 언제 바뀌나? 승급일과 단가 적용일이 다르나? | `gradeOf` 기준일 · CST 단가 분할 |
| 16 | ADMIN | 장애 · 건강 정보는 누가 보나? 지금 어디에 있나? | 민감정보 롤 · 암호화 범위 |

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]

할 일: HRQ 현행 업무 문서를 만든다.
입력: docs/process/raw/<날짜>_HRQ.md (위 16개 질문의 인터뷰 메모), 현장 엑셀의 머리글 목록(값 없음).
규칙:
- PROMPT_BIBLE §5-1 형식(배경 · 현재 순서 · 쓰는 문서 · 문제 · 예외 흐름 · 확인 못 한 것 · mermaid) 그대로.
- 사람 이름 · 주민번호 · 연락처 · 연봉을 적지 않는다. 역할 이름만 쓴다.
- 법령 기준을 인터뷰에서 들었으면 "현장 진술" 로 적고, 원문 확인 목록에 따로 올린다.
만들 것: docs/process/ASIS_HRQ.md
  - 업무 묶음 4개: ① 등급 · 자격 · 교육 관리 ② 등록요건 유지 ③ 투입 배정 ④ 타임시트 · 월 마감
  - 예외 흐름: 자격 갱신 지연 · 퇴사 통보 늦음 · 겸직 · 휴직 · 교육 미이수 중 투입
끝 조건: 모든 단계에 "누가" 와 "어디에 적나" 가 있다. 마지막 줄에 "확인 필요 N건" 을 적는다.
```

### P2. 사용자 업무 매뉴얼

역할별 할 일 (실제 쓰는 역할만):

| 역할 | 할 일 |
|---|---|
| ADMIN | 직원 등록 · 등급 변경 · 자격 승인/반려 · 교육 이수 등록 · 퇴사 처리 · 월 마감 |
| ENG | 본인 자격 · 교육 등록(PENDING) · 본인 타임시트 작성 · 정정 요청 |
| PM | 투입 배정 · 배정 드라이런 확인 · 타임시트 승인(RESP 인 프로젝트) |
| EXEC | 등록요건 현황 · 예측 확인 · SOFT 위반 override 승인 · 대리 승인(사유) |
| QA | 서명자 자격 확인(다음) · 등록요건 조회 |
| SALES | 입찰 전 투입 가능 인력 · 등록요건 조회 |

체크리스트 씨앗 (각 줄 = E2E 1개):

1. ADMIN 이 직원 1명을 등록하고 등급 SENIOR 를 준다 → 등급 이력 1줄.
2. ENG 가 자격증을 올린다 → PENDING, ADMIN 승인 → VALID.
3. 같은 종목 자격을 다시 승인한다 → 옛 기록 SUPERSEDED.
4. 만료 89일 전 자격으로 스캔을 두 번 돌린다 → 알림 1회.
5. 만료일이 지난 자격 → EXPIRED, DEM 감리자 화면에서 그 자격으로 지정 불가.
6. 퇴사 예정일을 넣는다 → 등록요건 예측에 최초 미달일이 보인다.
7. ENG 가 교육 이수를 등록한다 → 다음 교육 기한이 보인다. (구현 예정)
8. PM 이 배정을 드라이런한다 → 위반 규칙 목록과 HARD/SOFT 표시. (구현 예정)
9. HARD 위반 배정 저장 → 422, SOFT 위반은 EXEC override 후 저장. (구현 예정)
10. ENG 주간 타임시트 제출 → RESP PM 승인 → CST 원장에 인건비 1줄.
11. 승인된 타임시트 8h → 6h 정정 → 리비전 2, CST 역분개 + 새 줄.
12. 월 마감 뒤 같은 달 수정 → 409, 재오픈 후 정정 가능.
13. 본인 타임시트를 본인이 승인 → 403.
14. SALES 가 입찰 전 조건(등급 · 자격 · 기간)으로 투입 가능 인력을 조회한다. (구현 예정)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]

할 일: docs/process/ASIS_HRQ.md 를 읽고 HRQ 사용자 매뉴얼을 먼저 쓴다. 코드는 쓰지 않는다.
입력: docs/process/ASIS_HRQ.md, README §4-2 · §4-15 · §4-17, apps/erp-web/src/features/hrq/*.tsx (지금 화면 이름 확인용).
규칙:
- PROMPT_BIBLE §5-2 형식. 역할은 위 표의 6개만.
- 지금 있는 화면(인력 · 자격, 등록요건, 월 마감, 타임시트)과 없는 화면을 구분해 "(구현 예정)" 을 붙인다.
- 위 체크리스트 씨앗 14줄을 시작점으로 쓴다. 인터뷰에서 새 줄이 나오면 더한다.
- 오류 번호는 코드에 있는 HRQ-<HTTP>-<번호> 를 HrqErrors.java 에서 찾아 적는다. 없으면 "새 규칙 필요".
만들 것: docs/manual/HRQ.md (역할별 할 일 순서표 · As-Is 대응표 · 되돌리기 · 20분 체크리스트 · 피드백 표)
끝 조건: 체크리스트 줄마다 BR-HRQ 번호 또는 "새 규칙 필요" 가 붙어 있다.
```

### P3. 설계 맞추기

- 핵심 표: employee · grade_history · credential · training_record · allocation · timesheet_entry · month_close · 규칙 3종.
- 불변 대상: grade_history(겹침 EXCLUDE), 확정 timesheet_entry(트리거), override 기록(다음), 조회 감사.
- 자격 상태 전이: PENDING → VALID | REJECTED, VALID → EXPIRING → EXPIRED, VALID/EXPIRING → SUPERSEDED | REVOKED.

BR 씨앗 (03-IMPL BR-HRQ-001~014 를 기준으로, 번호는 설계와 맞춘다):

| BR | 규칙 | 이유 | 위반 오류 |
|---|---|---|---|
| BR-HRQ-001 | 법령 값은 규칙 표에만, legal_reference 필수 | 법 개정 추적 | 시드 검증 실패(CI) |
| BR-HRQ-005 | PENDING 자격은 없는 것으로 본다 | 미승인 자격으로 투입 방지 | 배정 422 |
| BR-HRQ-006 | 등록요건을 매일 평가하고 미래 미달일을 낸다 | 등록 취소 위험 사전 대응 | — (경보) |
| BR-HRQ-007 | 퇴사 예정 입력 시 what-if 자동 실행 · EXEC 보고 | 늦은 대응 방지 | — |
| BR-HRQ-008 | override 는 EXEC 만, 사유 필수, 기록 불변 | 책임 소재 | 403 / 422 |
| BR-HRQ-009 | 마감 월 타임시트 수정 금지 | 원가 확정 보호 | 409 |
| BR-HRQ-010 | 장애 · 건강 정보 권한 분리 · 암호화 | 개인정보 보호 | 403 |
| BR-HRQ-012 | 보고서 서명 시점에 자격 재검증 | 만료자 서명 방지 | QAR 차단 |
| BR-HRQ-013 | CST 원가는 confirmed · corrected 이벤트로만 | 이중 집계 방지 | — |
| BR-HRQ-014 | 확정 타임시트 정정은 새 리비전 | 원본 보존 | 트리거 예외 |
| BR-HRQ-002~004 · 011 | 03 FSD 원문에서 문구 확인 후 채운다 | Notion 요약에 정의 문장 없음 | 확인 필요 |
| (새) 교육 미이수 | 법정 교육 기한이 지난 사람은 책임 역할 배정 불가 | 시설물안전법 교육 의무(⚠️) | 새 번호 |
| (새) 기준일 판정 | 자격 · 등급 판정은 항상 기준일 인자를 받는다 | 소급 재검증 | — |

이벤트:

| 이벤트 | 방향 | payload 핵심 | 멱등 키 |
|---|---|---|---|
| `hrq.credential.expired` | → DEM · QAR(다음) · RPT(다음) | employeeId · credentialId · credentialType · expiredOn | credentialId (만료 전이 1회) |
| `hrq.employee.terminated` | → DEM · FCD | employeeId · empNo · resignedOn · activeAllocationIds · source | employeeId + resignedOn |
| `hrq.grade.changed` | → CST(사후 재배부 다음) | employeeId · newGrade · previousGrade · effectiveDate | 등급 이력 행 |
| `hrq.timesheet.confirmed` | → CST | employeeId · date · postingPeriod · lines | 이벤트 id(core.processed_event) |
| `hrq.timesheet.corrected` | → CST | timesheetKey · previousEntryId · newEntryId · previousRevision · adjustment | idempotencyKey = timesheetKey:newRevision |
| `hrq.manday.closed` | → CST(대사 전용) | yearMonth · totalMandays · rows | aggregateId = hrq-month:yearMonth |
| 받는 것(다음) | `sal.contract.signed` · `core.project.closed` · `fld.site.checked-in` | 처리 방식은 03 FSD 확인 · 체크인 → 타임시트 자동 초안(03-IMPL Step 12, P2) | eventId(core.processed_event) |

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]

할 일: HRQ 설계를 매뉴얼에 맞춘다.
입력: docs/manual/HRQ.md, Notion "03. 인력·자격 관리 (HRQ)" https://app.notion.com/p/3fa6585be6ea81659958da74eb013a0f ,
      03-IMPL https://app.notion.com/p/3fa6585be6ea81938face9bfc9fbbc7a , README §4-2 · §5-18, 이 파일 P3 표.
규칙:
- BR 번호는 03 FSD 의 BR-HRQ-001~014 를 그대로 쓴다. "(새)" 줄은 015 부터 번호를 준다.
- 법령 값이 들어가는 BR 은 "규칙 표 이름 · 컬럼" 만 적고 값은 적지 않는다. 값은 법제처 원문 확인 뒤 시드로 넣는다.
- 권한표: 역할(EXEC · SALES · PM · ENG · QA · ADMIN · SYSADMIN · AUDITOR · LABELER) × 동작. 지금 시드는 V0010 · V0039 에서 읽는다.
- 매뉴얼에 없는 기능(예: 채용 관리 · 급여)은 넣지 않는다.
만들 것: docs/HRQ_DESIGN.md — BR 표 · 데이터 · 상태 전이표 · API · 이벤트 · 권한표 · 화면 대응 · TC-HRQ 목록 · 설계와 다른 점.
끝 조건: 매뉴얼 체크리스트 모든 줄이 TC-HRQ 번호 1개 이상과 연결된다. "확인 필요" BR 수를 마지막 줄에 적는다.
```

### P4. 구현 Step 프롬프트 (03-IMPL Step 번호)

Step 1 · 3 · 4(자격) · 5 · 7 · 12 는 끝남 — 다시 만들 때만 쓴다. 한 번에 한 Step 만 한다.

#### P4-1. Step 1 · 3 · 4 · 5 · 7 · 12 (끝남 — 다시 만들 때 쓰는 프롬프트)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]

할 일: HRQ 첫 단계를 처음부터 다시 만든다(README §4-2 와 같은 결과).
입력: README §4-2 · §5-18, 03-IMPL Step 1 · 3 · 4 · 5 · 7 · 12.
규칙:
- 마이그레이션 V0009(스키마) · V0010(⚠️ 예시 시드 · 권한) · V0039(타임시트 승인 방식) 는 기준선 파일이다. 새로 쓰지 않고 그대로 쓴다.
- grade_history · 규칙 3종은 기간 겹침 EXCLUDE(btree_gist). 확정 타임시트는 append-only 트리거.
- 만료 알림은 "정확히 D-30" 이 아니라 "남은 일수 ≤ 기준 이면서 미발송" 으로 찾는다(놓친 날 보충).
- ComplianceEngine 은 높은 요건부터, 가장 낮은 적격 등급부터 소모한다(반대면 미달 오판).
- 정정은 UPDATE 가 아니라 새 리비전. hrq.manday.closed 는 CST 대사 전용, 원장에 다시 적지 않는다.
만들 것: 스키마 · CredentialService · EmployeeService · ComplianceService · TimesheetService · ExpiryScanScheduler ·
  HrqController · HrqInboxController · HrqQueryApi(gradeOf · credentialsOf) · HrqEvents 6종.
끝 조건: ./gradlew :modules:hrq:test 와 ./gradlew :apps:erp-server:test --tests '*HrqIntegrationTest*' --tests '*HrqCoreCstPolicyRegressionTest*'
  (공통 머리말 13번 방식) 통과. TC-HRQ-005 · 006 · 007 · 011 · 012 · 013 통과.
```

#### P4-2. Step 4 나머지 — 교육 이수 등록 · 다음 교육 기한 (다음)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]

할 일: 교육 이수(training_record) 등록 · 승인 · 다음 기한 계산을 만든다. 표는 V0009 에 이미 있다.
입력: V0009 의 training_course · training_renewal_rule · training_record, CredentialService(같은 승인 흐름), 03-IMPL Step 4.
규칙:
- 먼저 시설물안전법 시행규칙 · 건설기술 진흥법 시행규칙의 교육 종류 · 시간 · 주기를 법제처 원문으로 확인한다.
  확인한 값은 새 마이그레이션으로 training_renewal_rule 에 새 행(effective_from = 시행일, legal_reference = 법령명 · 조문 · 확인일)을 더한다.
  확인 못 하면 시드를 더하지 않고 "⚠️ 원문 확인 필요" 를 README §5 에 적는다. 기억으로 값을 넣지 않는다.
- 다음 기한 = 이수일 + 이수일에 유효한 규칙의 valid_months. 규칙이 바뀌어도 옛 이수는 옛 규칙으로 계산한다.
- ENG 는 본인 것만 등록(SELF), ADMIN 이 승인. 만든 사람은 승인하지 못한다.
- 교육 기한 임박 알림은 자격 만료 스캔과 같은 notification_log 멱등 키 형식({trainingRecordId}:{threshold}).
만들 것: 마이그레이션 V<다음 번호>__hrq_training_*.sql(권한 시드 hrq:training:create · approve) · TrainingService ·
  POST /api/v1/hrq/employees/{id}/trainings · :approve · :reject · GET 목록 · 웹 인력 화면 탭 · TC-HRQ-004.
끝 조건: [공통 끝 조건] + 교육 기한 경계값(기한 당일 · 다음 날) 시험 통과.
```

#### P4-3. Step 2 — 더존 인사 동기화 (다음)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]

할 일: 더존 인사 DB View 를 읽어 HRQ 직원을 맞추는 어댑터를 만든다.
입력: 03-IMPL Step 0 · 2, README §5-18(지금은 수동 등록 API).
규칙:
- 더존 제품 · 버전 · View 이름은 사람이 확인해 준 값만 쓴다. 모르면 포트(DouzoneHrPort)와 가짜 구현만 만든다.
- 단방향 읽기. 더존 DB 에 쓰는 코드를 만들지 않는다. 접속 계정은 View 하나 SELECT 권한만 가정한다.
- 매일 01:00 UPSERT. 키는 사번. 이름 · 부서 · 입사일 · 퇴사일만 가져온다. 주민번호 · 연봉은 가져오지 않는다.
- 퇴사일이 생기면 기존 EmployeeService 의 퇴사 예정 경로를 부른다. 활성 배정은 자동 해제하지 않고 경보만 낸다.
- HRQ 값과 더존 값이 다르면 덮어쓰지 않는 필드(등급 · 자격)는 차이 목록에만 남긴다.
- 시험은 합성 View(embedded-postgres 안 별도 스키마)로 한다. 실제 더존 자료를 저장소에 넣지 않는다.
만들 것: DouzoneHrPort · JdbcDouzoneHrAdapter(기본 꺼짐 플래그) · DouzoneSyncJob · POST /internal/hrq/douzone-sync(SYSADMIN) ·
  sync_run 기록 표 · 차이 목록 API.
끝 조건: [공통 끝 조건] + 같은 동기화 2회 = 변경 0건, 퇴사 반영 → hrq.employee.terminated 1회 시험.
```

#### P4-4. Step 6 나머지 — 규칙 시트 → 시드 생성기 · golden (다음)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]

할 일: QA · 법무가 채운 규칙 시트를 시드 SQL 로 바꾸는 생성기와 golden 시험을 만든다.
입력: V0010(⚠️ 예시 시드), ComplianceEngineTest 의 golden 8건, 03-IMPL Step 6.
규칙:
- tools/hrq_rules_to_sql.py: 입력 xlsx/csv → 새 번호 마이그레이션 SQL. legal_reference · effective_from 이 빈 행은 실패.
- 생성기는 기존 행을 UPDATE 하지 않는다. 새 시행일 행을 더하고 옛 행의 effective_to 를 닫는다.
- tools/hrq_golden_gen.py: Python 으로 ComplianceEngine 과 같은 그리디를 따로 구현 → golden CSV 3종(등록요건 · 책임자격 · 동시수행).
- Java ComplianceEngine 이 같은 CSV 에서 같은 결과(충족 · 부족 인원)를 내는지 패리티 시험.
- 시트 원본은 저장소에 넣지 않는다. 합성 시트만 tools/fixtures 에 둔다.
만들 것: 생성기 2개 · golden CSV · HrqRuleGoldenParityTest · CI 게이트(legal_reference 비면 실패).
끝 조건: [공통 끝 조건] + python3 tools/hrq_golden_gen.py --check 와 Java 패리티 시험이 같은 줄 수 · 같은 값.
```

#### P4-5. Step 8 — what-if 시뮬레이터 (다음)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]

할 일: 가상 퇴사 · 채용 · 만료를 넣어 미래 등록요건을 계산한다.
입력: ComplianceService.forecast(실데이터 변화점), 03-IMPL Step 8, BR-HRQ-007.
규칙:
- 가상 이벤트는 whatif_scenario · whatif_event 표에만 둔다. 실제 employee · credential 을 바꾸지 않는다.
- 계산은 변화점 날짜만 평가한다(매일 계산 금지). 결과 = 최초 미달일 · 부족 등급 · 권장 채용 시점.
- 퇴사 예정 입력(ResignPlanned)이 오면 시나리오를 자동 생성하고 EXEC 수신함에 올린다. 같은 퇴사 예정은 1회만.
만들 것: 마이그레이션 · WhatIfService · POST /api/v1/hrq/whatif-scenarios · GET 결과 · 등록요건 화면 what-if 탭 · TC-HRQ-005 확장.
끝 조건: [공통 끝 조건] + 시나리오 계산 전후 실제 표 행 수가 같다는 시험.
```

#### P4-6. Step 9 · 10 — 배정 제약 검사 · 배정 서비스 · override (다음)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]

할 일: 투입 배정 전에 규칙을 검사하고, 통과한 배정만 저장한다.
입력: V0009 allocation · concurrency_rule · role_requirement_rule, 03-IMPL Step 9 · 10, BR-HRQ-005 · 008.
규칙:
- ConstraintChecker: RuleContext(직원 · 자격 · 교육 · 기존 배정 · 규칙)를 한 번에 읽고 규칙은 메모리 계산만 한다.
  규칙 7종 이름 · HARD/SOFT 는 03 FSD 원문에서 가져온다. 원문에 없는 규칙을 만들지 않는다.
- 판정 기준일 = 배정 기간 전체. 기간 중 자격 만료 · 교육 기한 경과도 위반이다.
- POST /allocations:check 는 드라이런(저장 없음). POST /allocations 는 employee 행 FOR UPDATE 후 다시 검사(SERIALIZABLE 쓰지 않음).
- HARD 위반 422 + 위반 목록 전부. SOFT 위반은 :override(EXEC, 사유 필수)로만 저장. override 행은 트리거로 수정 · 삭제 금지.
- 프로젝트당 책임기술자 1명: 부분 유니크 ux_alloc_responsible.
- 받는 이벤트: sal.contract.signed · core.project.closed(03-IMPL Step 10). 각 이벤트에서 무엇을 하는지는 03 FSD 원문대로 쓴다. core.processed_event 로 멱등.
만들 것: 마이그레이션 · ConstraintChecker(순수 domain) · AllocationService · API 3개 · 권한 시드 hrq:allocation:* · TC-HRQ-001 · 002 · 003 · 009.
끝 조건: [공통 끝 조건] + 같은 직원 동시 배정 20회 → 한도 안에서만 성공, 드라이런 p95 출력.
```

#### P4-7. Step 11 · 13 — 투입 가능 조회 · 공개 API (다음)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]

할 일: SAL · QAR · RPT · DEM 이 부를 HRQ 공개 API 를 채운다.
입력: HrqQueryApi(gradeOf · credentialsOf 있음), 03-IMPL Step 11 · 13, README §7(SAL Step 9 · QAR Step 8 · RPT Step 13 · DEM Step 3 의 HRQ 연결).
규칙:
- 추가할 메서드: checkEligibility(empId, inspectionType, role, 기간) · canSignReport(empId, inspectionType, 서명일) ·
  activeStaff(기준일) · availableEngineers(조건, 기간). 모두 기준일 인자를 받는다.
- 반환은 "가능/불가 + 이유 코드 목록" 이다. 불가 이유를 숨기지 않는다.
- 다른 모듈은 hrq::api 만 부른다. ModularityTests · ArchUnit 으로 경계를 확인한다.
- 리소스 플래너 GET /resource-plan 은 희소 행렬(직원 × 주)로 주고, 화면은 AG Grid 로 그린다.
- SAL 명단 일괄 검증 REST 는 SAL 설계와 맞춘 뒤에 만든다(지금 SAL 은 스텁).
만들 것: HrqQueryApi 메서드 · HrqQueryService 구현 · GET /api/v1/hrq/availability · /resource-plan · /projects/{id}/candidates(상위 5) ·
  QAR · RPT 에서 쓸 계약 시험.
끝 조건: [공통 끝 조건] + 만료 전날 · 당일 · 다음 날 canSignReport 경계 시험.
```

#### P4-8. Step 14 — 민감정보 · 장애인 고용 지표 (다음, 사용자 결정 필요)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]

할 일: 민감정보 저장 방식과 장애인 고용 월 지표를 만든다. 시작 전에 사용자에게 저장 여부를 확인한다.
입력: 03-IMPL Step 14, docs/SECURITY_REVIEW_2026-10-19.md, BR-HRQ-010.
규칙:
- 개인정보 보호법 · 장애인고용촉진법 원문을 먼저 확인하고, 의무고용률 값은 시행일이 있는 규칙 행으로만 둔다.
- 암호화 키는 SET LOCAL 세션 설정으로 넘기고 로그에 남기지 않는다. 조회마다 감사 로그(이름 가림).
- 시험은 합성 값만. 실제 직원 정보를 넣지 않는다.
만들 것: PiiCipher · 민감정보 DB 롤 · disability_employment_monthly 월 배치 · 조회 감사 · TC-HRQ-008.
끝 조건: [공통 끝 조건] + 일반 역할 조회 403, 감사 로그 1줄 시험.
```

### P5. golden · 시험 프롬프트

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]

할 일: HRQ 시험 목록을 채운다.
입력: 이 파일 P3 BR 표, docs/HRQ_DESIGN.md, 기존 시험(ComplianceEngineTest · HrqIntegrationTest · HrqCoreCstPolicyRegressionTest).
규칙:
- golden: tools/hrq_golden_gen.py(Python 독립 구현) → modules/hrq/src/test/resources/golden/*.csv → Java 패리티.
  대상 = 등록요건 충족 판정 · 최초 미달일 · 교육 다음 기한.
- 경계값: 만료일 당일(유효) · 다음 날(무효), D-90/60/30/7 각 기준 당일, 월 마감 첫날 · 마지막 날(KST).
- 불변 트리거: 확정 타임시트 UPDATE · DELETE, grade_history 겹침, override 수정 → 모두 DB 예외.
- 권한: ENG 가 남의 자격 등록 403, 본인 타임시트 본인 승인 403, PM 의 월 마감 재오픈 403.
- 멱등: 같은 Idempotency-Key 정정 2회 → 리비전 1, 같은 만료 스캔 2회 → 이벤트 1.
- 동시성: 같은 직원 배정 동시 20회, 같은 자격 승인 동시 2회.
- 소비자 쪽: hrq.credential.expired → DEM 지정 불가 · 감리자 공백, hrq.employee.terminated → FCD 정지 검토 표시.
만들 것: 시험 코드 · golden 파일 · 시험 목록표(TC 번호 · BR 번호 · 시험 이름).
끝 조건: ./gradlew :modules:hrq:test 와 :apps:erp-server:test --tests '*Hrq*' 통과(공통 머리말 13번 방식), 실패 출력 그대로 보고.
```

### P6. 현장 시험 · 피드백

20분 체크리스트:

1. 합성 직원 1명 등록 · 등급 부여.
2. 자격 등록 → 다른 계정으로 승인.
3. 만료 임박 자격 목록 확인.
4. 퇴사 예정 입력 → 등록요건 예측의 최초 미달일 확인.
5. 주간 타임시트 작성 · 제출.
6. RESP PM 계정으로 승인 → 원가 화면에서 인건비 줄 확인.
7. 승인된 시간 정정 → 리비전 2 확인.
8. 월 마감 → 같은 달 수정이 막히는지 확인.
9. 본인 것 승인 시도 → 막히는지 확인.

피드백 질문:

1. 등급 · 자격 화면에 지금 엑셀에서 보던 칸이 모두 있나? 빠진 칸은?
2. 만료 알림 기준(90 · 60 · 30 · 7일)이 실제 갱신 준비 기간과 맞나?
3. 등록요건 예측 결과를 누가 언제 봐야 하나?
4. 투입 배정 때 꼭 막아야 하는 것과 경고만 하면 되는 것은 무엇인가?
5. 타임시트 단위(주 · 일 · 현장 체류)가 실제 근무 기록 방식과 맞나?

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]

할 일: HRQ 시험 사용 안내를 만든다(PROMPT_BIBLE §5-6 형식, 20분).
입력: docs/manual/HRQ.md, 이 파일 P6 체크리스트 · 질문.
규칙: 체크리스트 9줄 이하. 합성 직원만 쓴다. 실제 직원 자료는 현장 PC 에서 tools/pii_sanitize.py 절차로 가린 뒤에만 보인다.
만들 것: docs/pilot/HRQ_<날짜>.md (준비 · 체크리스트 · 피드백 표 · 알려 둘 한계: 교육 등록 · 배정 검사 · 더존 동기화 없음).
끝 조건: 체크리스트 줄마다 매뉴얼 체크리스트 번호가 붙어 있다.
```

## 7. 근거

- README §1(모듈 구성) · §2-1(마이그레이션 규칙, V0009 · V0010 · V0011 · V0039) · §4-2 · §4-15 · §4-16 · §4-17 · §5-18 · §7.
- 코드: `modules/hrq/src/main/java/com/atomeng/erp/hrq/api/HrqQueryApi.java` · `HrqEvents.java` · `application/CredentialService.java` ·
  `domain/compliance/ComplianceEngine.java` · `db/migration/hrq/V0009__hrq_schema.sql` · `V0010__hrq_rule_seed.sql`.
- 시험: `apps/erp-server/src/test/java/com/atomeng/erp/HrqIntegrationTest.java` · `HrqCoreCstPolicyRegressionTest.java` · `modules/hrq/src/test/.../ComplianceEngineTest.java`.
- 웹: `apps/erp-web/src/features/hrq/`.
- Notion: 03 https://app.notion.com/p/3fa6585be6ea81659958da74eb013a0f · 03-IMPL https://app.notion.com/p/3fa6585be6ea81938face9bfc9fbbc7a (Step 0~14, BR-HRQ-001~014).
- 공통 머리말 · 6단계: `docs/PROMPT_BIBLE.md` §5-0 ~ §5-7.

한 줄 요약: HRQ 는 등급 · 자격 · 만료 알림 · 등록요건 예측 · 타임시트까지 끝났고, 이 프롬프트 세트는 교육 이수 · 더존 동기화 · 배정 검사 · 투입 가능 조회를 법령 원문 확인과 시행일 시드 규칙 아래에서 만들게 한다.
