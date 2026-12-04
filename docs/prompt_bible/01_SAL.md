# SAL 수주 · 영업 — 프롬프트 세트
# SAL Sales and orders — prompt set

## 1. 배경 설명

- 안전진단 회사의 일은 수주에서 시작한다. 경로는 두 가지다. 공공 발주는 나라장터 공고 → 입찰 · 적격심사, 민간 발주는 점검 도래 · 고객 요청 → 견적 → 수의계약이다.
- 용역비(대가)는 고시된 대가 산정 기준으로 계산한다. 인 · 일(기술인 등급별) × 노임단가에 제경비 · 기술료를 더하는 구조다. 기준과 단가는 해마다 바뀐다.
- SAL 은 영업 기회 · 대가 산정 · 견적 · 할인 승인 · 계약 · 공고 수집 · 적격심사 모의계산을 맡는다.
- 받는 것: FAC `fac.inspection.due-approaching`(점검 도래 리드), PTL `ptl.service-request.submitted`(포털 요청 리드).
- 주는 것: `sal.contract.signed` → core 프로젝트 생성(같은 트랜잭션) · CST 실행예산 Rev.0 초안. `sal.estimate.issued` · `sal.contract.ready-to-sign` · `sal.opportunity.stage-changed` · `sal.bid-notice.collected`.

## 2. 현황

| 구분 | 끝난 것 (README §4-6 · §4-13 · §4-16 · §4-17 근거) | 남은 것 (README §7 · §5-22 근거) |
|---|---|---|
| 스키마 | `V0015__sal_schema.sql` 18개 표 · `V0016` 예시 규칙(2025.1 · 2026.1 · 적격심사 1종, verified_by NULL) · `V0036` 영업팀장 그룹 · `V0043` 작성자 할인 한도 | 고객 CRM 표 · 변경계약 · 기성 조건 상세 |
| 기회 | 상태 11개(`OpportunityStage`), 전이표 시험(121/64 조합), LOST 사유 필수(BR-SAL-010), BID_APPROVED 는 EXEC `:approve-bid`, WON · CONTRACTED 수동 이동 금지(SAL-409-012) | 칸반 보드 API · 가중 매출(Step 8), 개찰결과 자동 Won/Lost(Step 13) |
| 대가 엔진 | `FeeEngine`(BigDecimal, 구간 밖 SAL-422-005, 요율 범위 밖 SAL-422-002, 기준일 ACTIVE 규칙만 SAL-422-004) · `tools/sal_golden_gen.py` 합성 22건 · `FeeEngineGoldenTest` | 실제 수기 견적 golden 20건 교체(Step 0) · 규칙 JSON Schema · 관리 화면 · 검증자 서명 활성화(Step 4) |
| 견적 | 버전 · SUPERSEDED · 스냅샷 · 불변 트리거 `sal.estimate_immutable_guard()`(SAL-409-010) · 할인 한도 SALES 5% · SALES_LEAD 10% · EXEC 49%(설정 `atom.sal.discount-limits`) · 작성자 본인 승인 금지(SAL-403-002) | 견적서 HWPX/PDF 렌더(RPT 포트) · 포털 공유 · 메일 · 만료 배치(Step 6) |
| 계약 | EXEC `:approve` → `:sign` → `ProjectCommandApi.createFromContract` → `sal.contract.signed` · 수의계약 사유 CHECK(SAL-422-011) · 견적 대비 1% 차이 사유(SAL-422-012) · 외화 환산 · CST Rev.0 초안(TC-CST-01) | 변경계약 `sal.contract.changed` · 기성 조건 · 환율 API · HRQ 투입 가능성 실제 연결(지금 스텁, Step 9) |
| 공고 수집 | `G2bApiClient` · `BidCollectService`(직전 성공 range_to − 10분, BR-SAL-013) · 정정 → SUPERSEDED · 취소 → DROPPED · 스케줄러 30분(기본 꺼짐) | Resilience4j CircuitBreaker · ShedLock · 일일 대사(Step 10) · 적합도 점수 · 알림(Step 11) · 나라장터 명세 확정 |
| 적격심사 | `QualificationScorer`(LOCAL_GOV_A ⚠️ 예시 산식) · 실적은 `performance_record` 만(BR-SAL-014) · 실적 이관 API | 발주기관 유형 5종 · 검증 사례 10건(TC-SAL-040 실사례) · 품의 문서(Step 12) |
| 웹 | `/sal/estimates` · `/sal/pipeline?tab=board|notices|sim` · 내 할 일 할인 승인 | 대가 산정 워크시트 화면(Step 7) · 영업 대시보드(Step 14) |
| 점검 도래 자동 영업 (2026-12-03) | `V0062` `sal.due_auto_lead_setting`(1행, 기본 OFF) · `sal.due_auto_lead_run` · `sal.due_auto_lead`(근거 1행/기회) · 멱등 키 `{buildingId}:{inspectionType}:{dueDate}` · API `GET · PUT /api/v1/sal/due-auto-lead/settings`(If-Match) · `POST /due-auto-lead:preview` · `POST /due-auto-lead:run` · `GET /due-auto-lead/runs` · `GET /opportunities/{id}/due-evidence` · 권한 `sal:due-lead:read`(SALES · EXEC · ADMIN · AUDITOR · SYSADMIN) · `run`(SALES · EXEC · SYSADMIN) · `configure`(EXEC · SYSADMIN), 모두 ALL · 코드 `DueAutoLeadController` | 주기 규칙(V0006) 원문 확인 · 자사 실적 연결 |
| 제안 기술자 · 서명 차단 (2026-12-03, 묶음 O) | `V0078` `sal.staffing_plan`(기회당 1행, version) · `sal.planned_engineer`(직원 · 역할 RESPONSIBLE/PARTICIPANT · 제안 등급 · 투입률 0–150% · 기간, 책임 1명) · API `GET · PUT /api/v1/sal/opportunities/{id}/planned-engineers`(If-Match, 명단 통째) · `GET …/planned-engineers/feasibility?from&to[&estimateId]`(저장 없는 HRQ 판정) · `GET /planned-engineers/candidates?on=` · `GET /opportunities/{id}/contracts` · 권한 `sal:planned-engineer:read`(SALES · PM · EXEC · ADMIN · AUDITOR) · `write`(SALES · PM), 모두 ALL · 계약 `:sign` 은 견적 인건비 등급 수요 + 제안 기술자를 hrq::api 로 넘겨 HARD → 409 `SAL-409-003`, 등급 여력 부족(R-CAPACITY) → 409 `SAL-409-020`(설정 `atom.sal.feasibility.block-on-shortage`, 기본 true · false 면 경고), problem+json `violations` · `warnings`, 그 밖 SOFT(R-LOAD-100 · R-GRADE)는 응답 `feasibilityWarnings` · 계약 완료 · 실주 · 중단 기회 명단 잠금 `SAL-409-021` · 코드 `PlannedEngineerService` · `FeasibilityGate` | HRQ 배정(allocation) 자동 생성은 HRQ 배정 서비스(03 P4-6) 몫 · `sal.contract.signed` 에 명단 싣기는 구독자 생길 때 |

## 3. 용어 정리

| 용어 | 쉬운 뜻 | 어떻게 읽나 |
|---|---|---|
| 영업 기회 (opportunity) | 수주 가능성이 있는 일 한 건 | LEAD 에서 시작해 WON · LOST · DROPPED 로 끝난다 |
| 대가 산정 | 용역비를 기준에 따라 계산하는 일 | 인 · 일 × 노임단가 + 경비 + 제경비 + 기술료 |
| 인 · 일 | 기술인 한 사람이 하루 일한 양 | 등급별로 따로 센다 |
| 노임단가 | 기술인 등급별 하루 임금 기준 | 연도마다 바뀐다. 기준일로 고른다 |
| 제경비 · 기술료 | 간접비 비율 · 기술 대가 비율 | 규칙의 min–max 안에서만 |
| 견적 버전 | 같은 견적번호의 v1, v2 … | 새 버전이 나오면 이전 열린 버전은 SUPERSEDED |
| PENDING_APPROVAL | 할인이 작성자 한도를 넘어 승인을 기다리는 상태 | EXEC 만 승인 · 반려 |
| 적격심사 | 입찰 뒤 이행 능력 점수로 낙찰자를 정하는 심사 | 실적 · 신용 · 가격 점수의 합 |
| 낙찰하한율 | 이 비율 아래로 쓰면 탈락하는 투찰률 | 발주기관 기준마다 다르다 |
| 공동도급 지분 | 공동 수급 때 우리 회사 몫 비율 | 실적은 금액 × 지분/100 |
| 수의계약 | 경쟁 없이 한 업체와 맺는 계약 | 사유 코드가 필수 |
| golden | Python 독립 구현이 낸 정답 파일 | `golden/estimates/G-01~22.json` |

## 4. 법령 · 업무 기준

| 기준 | 내용 | 시스템에서 쓰는 곳 | 확인 상태 |
|---|---|---|---|
| 안전점검 및 정밀안전진단 대가 산정 기준 (국토교통부 고시) | 점검 · 진단 용역 대가의 산식 · 인 · 일 · 보정계수 | `fee_rule_set` 규칙 본문 · `FeeEngine` | ⚠️ 원문 확인 필요 (고시 번호 · 시행일 · 별표) |
| 엔지니어링사업 대가의 기준 | 실비정액가산식 · 제경비율 · 기술료율 범위 | 제경비 · 기술료 min–max | ⚠️ 원문 확인 필요. 위 고시와 어느 쪽이 우선인지 확인 |
| 엔지니어링 노임단가 (연도별 공표) | 기술인 등급별 하루 단가 | 규칙의 등급 단가 · CST 요율 연결 | ⚠️ 원문 확인 필요 (공표 기관 · 적용 시작일) |
| 건설기술 진흥법 기술인 등급 | 특급 · 고급 · 중급 · 초급 등 등급 체계 | 인 · 일 등급 코드 · HRQ 등급 코드 대응 | ⚠️ 원문 확인 필요 (등급 이름 · 산정 기준) |
| 시설물안전법 수행 자격 | 정밀안전진단 · 정밀안전점검 수행 기관 · 책임기술자 자격 | 견적 · 계약 전 수행 가능 확인(아직 없음) | ⚠️ 원문 확인 필요 |
| 국가를 당사자로 하는 계약에 관한 법률 · 지방계약법 | 수의계약 사유 · 계약 절차 | `contract` 수의계약 사유 CHECK | ⚠️ 원문 확인 필요 (사유 목록) |
| 조달청 용역 적격심사 세부기준 · 지방자치단체 낙찰자 결정기준(예규) | 평가 항목 · 배점 · 가격점수 산식 · 낙찰하한율 | `qual_criteria` · `QualificationScorer` | ⚠️ 원문 확인 필요 (발주기관 유형별) |
| 사업수행능력평가 (PQ) | 일정 규모 이상 기술용역 평가 | 적용 대상인지 확인 | ⚠️ 확인 필요 (안전진단 용역 적용 범위) |
| 공동계약 운영요령 | 공동도급 지분 · 실적 인정 | `performance_record.joint_share` | ⚠️ 원문 확인 필요 |
| 조달청 나라장터 Open API (공공데이터포털) | 입찰공고 · 개찰결과 조회 | `G2bApiClient` | ⚠️ 명세 확인 필요 (README §4-6) |
| 부가가치세법 | 용역 VAT · 세금계산서 | 견적 VAT 줄 · 계약 기성 → CST 전자세금계산서 | ⚠️ 원문 확인 필요 (세율도 규칙 시드에 둔다) |
| 외국환 매매기준율 | 외화 계약 KRW 환산 | `contract` 외화 환산(BR-SAL-012) | ⚠️ 원천 확인 필요 |

규칙: 위 값은 모두 규칙 시드(`fee_rule_set` · `qual_criteria`)에 `effective_from` · `legal_reference` · `verified_by` · `verified_on` 을 붙여 넣는다.
`verified_by` 가 NULL 인 규칙은 화면과 견적서에 "⚠️ 예시 규칙" 을 표시한다.

## 5. 결론

1. 대가는 **기준일에 유효한 규칙**으로만 계산하고, 발행한 견적은 규칙 · 금액 · 스냅샷을 **DB 트리거로 얼린다**. 규칙이 바뀌어도 옛 견적은 다시 계산하지 않는다.
2. 할인은 **작성자 한도** 기준이다. 한도를 넘으면 EXEC 승인이 있어야 하고, 작성 · 수정한 사람은 승인하지 못한다.
3. 계약 서명과 프로젝트 생성은 **한 트랜잭션**이다. HRQ 투입 충돌이 있으면 전부 롤백한다.
4. 적격심사 실적은 **실적증명서 표만** 근거로 쓴다. 공동도급은 지분만큼만 센다.
5. 법령 · 고시 숫자는 Claude 가 단정하지 않는다. 원문 확인 · 검증자 서명 전 규칙은 "⚠️ 예시" 로 남긴다.

## 6. 프롬프트 세트

### P1. 현행 업무(As-Is) 인터뷰 질문지

| 역할 | 질문 | 왜 묻나 |
|---|---|---|
| SALES | 공고는 어디서 · 하루 몇 번 보나. 어떤 검색 조건을 쓰나 | 수집 주기 · `bid_filter` |
| SALES | 정정 · 취소 공고를 놓친 적이 있나 | 정정 차수 처리 · 알림 |
| SALES | 민간 견적 요청은 어떤 경로로 오나(전화 · 메일 · 기존 고객 점검 도래) | 리드 원천 코드 |
| SALES | 견적서는 어떤 양식(엑셀 · 한글)으로 만드나. 머리글을 보여 줄 수 있나 | 견적 라인 구조 · 렌더 템플릿 |
| SALES | 대가 계산에서 손으로 고치는 칸은 무엇인가 | 보정계수 · override 범위 |
| SALES | 같은 고객에게 견적을 몇 번까지 다시 내나 | 버전 정책 |
| SALES | 할인은 누구에게 몇 % 까지 물어보고 주나 | 할인 한도 · 승인자 |
| EXEC | 계약 결재 때 무엇을 보고 승인하나 | `:approve` 화면 항목 |
| EXEC | 수의계약 사유는 어떤 것이 자주 나오나 | 사유 코드 목록 |
| EXEC | 입찰 참가 여부(품의)는 누가 어떤 근거로 정하나 | BID_APPROVED 기준 (BR-SAL-009) |
| SALES | 적격심사 점수는 어떤 엑셀로 계산하나. 발주기관 유형은 몇 가지인가 | 발주기관 유형 5종 · 산식 |
| SALES | 실적증명서는 어디에 보관하나. 공동도급 지분은 어떻게 적나 | `performance_record` 이관 |
| ADMIN | 계약 뒤 프로젝트 번호는 누가 어떻게 매기나 | PRJ-연도-번호 규칙 |
| FIN | 기성 · 선급 조건은 계약서 어디에 적나 | `payment_term` · CST 청구 연결 |
| PM | 계약 전 투입 인력을 미리 정하나. 겹치면 어떻게 하나 | HRQ 투입 검사 |
| SALES | 실주(LOST) 사유를 기록하나. 경쟁사 투찰 정보를 모으나 | LOST 사유 · 개찰결과 분석 |

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: docs/process/raw/<날짜>_sal.md (위 질문 16개 메모), 견적서 · 적격심사 엑셀의 머리글 목록(값 없음).
규칙: PROMPT_BIBLE §5-1 형식. 인터뷰에 없는 단계를 지어내지 않는다. 금액 · 고객명은 가린 값으로.
  공공(나라장터) 흐름과 민간(견적 · 수의계약) 흐름을 따로 순서표로 쓴다.
만들 것: docs/process/ASIS_SAL.md — 배경 · 두 흐름의 순서표 · 쓰는 문서(견적서 · 대가 계산 엑셀 · 적격심사 엑셀 · 실적증명서) ·
  문제(두 번 적기 · 놓친 공고 · 할인 승인 누락) · 예외(정정 공고 · 견적 재발행 · 공동도급 · 외화) · 확인 못 한 것 · mermaid 2개.
끝 조건: 모든 단계에 "누가" 와 "어디에 적나". 대가 엑셀의 각 칸이 FeeEngine 입력 이름과 대응표로 연결된다(없으면 "새 입력 필요").
```

### P2. 사용자 업무 매뉴얼

역할별 할 일:
- SALES: 공고 확인 · 기회 등록 · 단계 이동 · 대가 산정 · 견적 작성 · 발행 · 송부 · 수락 기록 · 계약 등록 · 서명 기록.
- EXEC: 입찰 품의 승인(`:approve-bid`) · 할인 승인/반려 · 계약 결재.
- ADMIN: 영업팀장 그룹 관리(`/admin/sales-group`).
- PM: 기회 조회(쓰기 없음, SAL-05).
- FIN: 계약 기성 조건 확인(구현 예정).

체크리스트 씨앗:
1. SALES 가 공고 목록에서 공고를 골라 기회를 만든다. 같은 공고 두 번은 막힌다.
2. 정정 공고가 오면 연결 기회에 "조건 변경" 표시가 보인다(TC-SAL-002).
3. 기회를 LEAD → QUALIFYING → PROPOSING 으로 옮긴다. 건너뛰기는 409.
4. LOST 로 옮길 때 사유 없이 저장하면 막힌다(BR-SAL-010).
5. 대가 산정에서 연면적이 규칙 구간 밖이면 422 SAL-422-005 가 보인다.
6. 할인 3% 견적을 발행하면 바로 ISSUED 가 된다.
7. 할인 7% 견적을 SALES 가 발행하면 PENDING_APPROVAL 이 되고 EXEC 내 할 일에 뜬다(TC-SAL-013).
8. 작성자 본인 EXEC 는 승인 버튼 대신 안내를 본다(SAL-403-002).
9. 발행된 견적의 금액을 고치려 하면 막힌다(SAL-409-010).
10. 계약 결재 → 서명 기록 뒤 프로젝트 번호 PRJ-연도-번호가 보인다.
11. 수의계약 사유 없이 계약을 저장하면 422 SAL-422-011.
12. 적격심사 모의계산에서 투찰률을 바꾸면 점수와 낙찰하한율 통과 여부가 바뀐다.
13. 실적 이관 파일에 같은 증명서 번호가 두 번 있으면 거부 리포트가 나온다.

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: docs/process/ASIS_SAL.md, README §4-6 · §4-16 SAL 행 · §4-17, apps/erp-web/README.md 화면 표, 위 씨앗 13줄.
규칙: PROMPT_BIBLE §5-2 형식. 없는 화면(대가 산정 워크시트 · 고객 360 · 영업 대시보드 · 견적서 출력)은 "(구현 예정)".
  "⚠️ 예시 규칙" 표시를 매뉴얼 그림 설명에 그대로 둔다.
만들 것: docs/manual/SAL.md — 역할별 할 일 · 화면 목록(`/sal/pipeline` · `/sal/estimates` · `/inbox` · `/admin/sales-group`) ·
  오류 번호 표(SAL-4xx) · As-Is 대응표 · 되돌리기(단계 이동 · 견적 반려는 되돌리기 가능, 발행 · 서명은 새 버전 · 변경계약으로만) · 체크리스트 · 피드백 표.
끝 조건: 체크리스트 줄마다 BR-SAL · TC-SAL 번호 또는 "새 규칙 필요".
```

### P3. 설계 맞추기

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: Notion 01 설계 https://app.notion.com/p/3fa6585be6ea8192b79ec748d3fd79d5 (A5 BR-SAL-001~014 · B10 TC-SAL),
  01-IMPL https://app.notion.com/p/3fa6585be6ea8121b457ff7f77c314f7 , docs/manual/SAL.md, README §4-6 · §5-22.
규칙: 매뉴얼에 없는 기능은 "매뉴얼 추가 필요". 권한명은 README §5-22 의 실제 이름(sal:quote:* · sal:discount:approve ·
  sal:agreement:*)을 쓴다. 설계의 sal:estimate:* 로 되돌리지 않는다.
만들 것: docs/SAL_DESIGN.md
  1) 데이터: 18개 표 · 불변 대상(ISSUED 이후 estimate · estimate_line, 승인 이후 금액) · 다음 마이그레이션 번호 계획(저장소 다음 번호부터)
  2) 상태 전이표: OpportunityStage 11개 · EstimateStatus 8개 · ContractStatus 6개. 칸마다 허용 역할 · 오류 코드
  3) BR-SAL-001~014 현행 + 새 씨앗: BR-SAL-015 견적 유효기간 만료(EXPIRED) · 016 변경계약 금액 차이 사유 ·
     017 기성 조건 합계 = 계약 금액 · 018 고객 중복 병합은 사람 확정 · 019 규칙 ACTIVE 는 검증자 서명 뒤만 ·
     020 수행 자격(기관 등록 분야) 없는 용역은 견적 발행 전 경고 — 각 줄에 이유 · 오류 코드 후보
  4) 권한표: 역할 × 동작(기회 이동 · 품의 승인 · 견적 발행 · 할인 승인 · 계약 결재 · 서명 기록 · 실적 이관 · 그룹 관리)
  5) 보내는 이벤트 5종 · 받는 이벤트 2종: 이름 · payload 핵심 필드 · 멱등 키(예: 도래 리드 = facilityId+inspectionType+dueDate)
  6) 외부 연동: 나라장터 공고 · 개찰결과 API(필드 대응표, 명세 미확정 칸 표시) · 환율 원천
  7) 편차: README §5-22 항목을 표로
끝 조건: 매뉴얼 체크리스트 모든 줄이 TC-SAL 1개 이상과 연결된다.
```

### P4. 구현 Step 프롬프트 (01-IMPL Step 번호)

| Step | 이름 | 상태 |
|---|---|---|
| 0 | 원천자료(수기 견적 20건 · 적격심사 사례 10건 · 검증자 · 할인 한도) | 다음 (실자료 대기, 지금은 합성) |
| 1 | sal 스키마 | 끝남 |
| 2 | 도메인 · 상태 머신 | 끝남 |
| 3 | 고객 CRM · 360 · 중복 병합 | 다음 |
| 4 | FEE_STANDARD 규칙 스키마 · 관리 화면 | 일부 (유효기간 표만) |
| 5 | FeeEngine · golden | 끝남 (합성 22건) |
| 6 | 견적 API · 버전 · 할인 승인 · 발행 · 발송 | 대부분 끝남 (렌더 · 공유 · 메일 · 만료 남음) |
| 7 | 대가 산정 워크시트 화면 | 다음 |
| 8 | 파이프라인 · 활동 · 칸반 · 도래 리드 | 대부분 끝남 (보드 API · 가중 매출 남음) |
| 9 | 계약 · 변경계약 · 기성 · 프로젝트 생성 | 일부 (변경계약 · 기성 · HRQ 실연결 남음) |
| 10 | 나라장터 공고 수집 | 대부분 끝남 (CircuitBreaker · ShedLock · 대사 남음) |
| 11 | 공고 적합도 점수 · 알림 | 다음 |
| 12 | 참가 자격 · 적격심사 · 입찰 품의 | 일부 (시뮬레이터 · `:approve-bid` 있음) |
| 13 | 개찰결과 · 자동 Won/Lost | 다음 |
| 14 | 영업 대시보드 · 성능 · UAT | 다음 |

#### P4-1 · P4-2 · P4-5. 스키마 · 상태 머신 · FeeEngine (끝남 — 다시 만들 때 쓰는 프롬프트)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: Notion 01 B3 DDL · A6 상태도 · B7 산식, README §4-6 스키마 · 대가 엔진 행.
규칙: 금액은 BigDecimal. 등급 인 · 일 HALF_UP 2자리, 라인 절사 모드(FLOOR_1 · FLOOR_10 · HALF_UP_1), 합계 절사(FLOOR_1000 등)는 규칙 값.
  면적 구간 [from, to) 밖은 보간하지 않고 SAL-422-005. 보정계수는 화이트리스트 변수 한 단 조건(SpEL 금지).
  라인 순서는 jsonb 키 순서가 아니라 공종 · 등급 표준 순서.
만들 것: V<다음>__sal_schema.sql(불변 트리거 sal.estimate_immutable_guard 포함) · domain/OpportunityStage · EstimateStatus ·
  ContractStatus · domain/fee/FeeEngine · FeeRuleSet(의미 검증: gradeMix 합 1 · 구간 연속).
시험: SalMigrationTest(TC-SAL-014 트리거), SalDomainTest(전이표 전수 · BR-SAL-006 · 009 · 010), FeeEngineGoldenTest.
끝 조건: ./gradlew :modules:sal:test --tests '*SalDomainTest*' --tests '*FeeEngineGoldenTest*' --tests '*SalMigrationTest*' 통과.
```

#### P4-0. 실자료 golden 교체 (다음 — 사람 자료 필요)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: 현장 PC 에서 가린 수기 견적 20건(고객명 · 주소 · 담당자 제거, 금액 · 면적 · 등급 인 · 일만), 적격심사 사례 10건.
규칙: 실자료 원본은 저장소에 넣지 않는다. 가린 결과도 사람이 확인한 뒤에만 넣는다.
  먼저 각 사례가 쓴 고시 판 · 노임단가 연도를 적는다. 그 판이 fee_rule_set 에 없으면 원문을 확인해 새 규칙 시드를 만든다
  (effective_from · legal_reference · verified_by 는 사람이 채울 칸으로 비워 둠).
만들 것: golden/estimates/R-01~20.json(실사례) · tools/sal_golden_gen.py 실사례 모드 · 불일치 보고표 | 사례 | 수기 | 엔진 | 차이 | 원인 |.
끝 조건: 불일치 0 이거나, 불일치마다 원인(수기 오류 · 규칙 누락 · 엔진 버그)이 적혀 있다. 엔진 버그면 재현 시험을 먼저 쓴다.
```

#### P4-3. 고객 CRM · 360 · 중복 병합 (다음)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: Notion 01-IMPL Step 3(FR-SAL-017, SCR-SAL-07), core.client 구조, CST 의 PartyName 정규화(cst.domain.billing.PartyName).
규칙: 병합 후보는 사업자등록번호 같음 또는 명칭 유사도 기준(값은 설계 문서에서 확인, 기억으로 정하지 않음). 자동 병합 금지.
  사람이 확정하고, 병합 · 분리 모두 감사 로그 + 되돌리기. pg_trgm 이 없는 기본 프로필에서는 Java 유사도로 대체.
  고객 표는 core 소유다. SAL 은 core::api 로만 쓴다. core 에 병합 API 가 없으면 CORE 쪽 Step 으로 먼저 만든다.
만들 것: 고객 360 조회 API(기회 · 견적 · 계약 · 시설물 요약, fac::api FacQueryApi 사용) · 병합 후보 API · 병합 확정 API · 웹 화면.
시험: 후보 정밀도 · 재현율 출력(합성 200건), 병합 뒤 기회 · 계약 참조 이동, 되돌리기, 권한(SALES 제안 · ADMIN 확정).
끝 조건: [공통 끝 조건] + ./gradlew :apps:erp-server:test --tests '*SalIntegrationTest*' 통과.
```

#### P4-4. 규칙 JSON Schema · 관리 화면 · 검증자 서명 (다음)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: golden/rules/fee-rule-*.json · qual-local-gov-v2025.json, README §5-22(sal 전용 유효기간 표), 00_CORE P4-9.
규칙: 규칙은 DRAFT 로 들어가고, 작성자 ≠ 검증자가 원문 근거(고시 이름 · 시행일 · 별표)를 적고 서명해야 ACTIVE.
  ACTIVE 기간 겹침 금지(EXCLUDE). 이미 발행된 견적의 스냅샷은 바꾸지 않는다.
  Claude 는 고시 원문을 확인할 수 없으면 숫자를 채우지 않고 "원문 확인 필요" 칸으로 남긴다.
만들 것: contracts/rules/fee_rule_set.schema.json · 저장 시 검증(422 + 위치 경로) · 검증자 서명 API · 관리 화면(차이 보기: 이전 ACTIVE 대비) ·
  "⚠️ 예시 규칙" 배지(verified_by NULL).
시험: schema 위반 422, 본인 서명 403, 겹침 409, 서명 뒤 기준일 계산이 새 규칙을 씀(TC-SAL-010 경계일).
끝 조건: [공통 끝 조건] + 새 시험 통과.
```

#### P4-6. 견적서 렌더 · 공유 · 만료 (다음)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: RPT 의 HWPX · PDF 포트(rpt::api 에 공개된 것만), README §4-6 견적 행(document_id NULL).
규칙: 렌더 결과는 첨부(WORM)에 넣고 SHA-256 을 견적에 기록. 발행 뒤 다시 렌더해도 같은 해시여야 한다(입력 스냅샷만 사용).
  메일 발송은 만들지 않는다(외부 발송은 사람). 포털 공유는 PTL 이벤트로만.
만들 것: 견적서 템플릿 1종(합성 회사명) · `:render` · 만료 배치(유효기간 지난 SENT → EXPIRED, 멱등) · PTL 공유 이벤트 계약.
시험: 렌더 재현성(해시 같음), 만료 경계일, 만료 견적 수락 409.
끝 조건: [공통 끝 조건] + 새 시험 통과.
```

#### P4-8 · P4-7 · P4-14. 칸반 보드 API · 워크시트 · 대시보드 (다음)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: apps/erp-web/src/features/sal/SalPipelinePage.tsx · EstimatesPage.tsx, Notion SCR-SAL-05 · FR-SAL-021.
규칙: 가중 매출 = 기회 예상 금액 × 단계 확률. 단계 확률 표는 설정 값(⚠️ 예시)으로 두고 사람이 정한다.
  워크시트는 서버 FeeEngine 을 미리보기 API 로 부른다. 화면에서 따로 계산하지 않는다.
만들 것: GET /api/v1/sal/pipeline/board(단계별 건수 · 금액 · 가중 금액) · POST /api/v1/sal/fees:preview · 워크시트 화면(인 · 일 그리드 AG Grid) ·
  대시보드 API(수주액 · 승률 · 전환율, 기간 필터).
시험: 보드 합계 = 목록 합계, 미리보기 = 발행 금액, Vitest 화면 시험.
끝 조건: [공통 끝 조건] + apps/erp-web npm run typecheck && npm test.
```

#### P4-9. 변경계약 · 기성 조건 · HRQ 실연결 (다음)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: sal.contract_change · payment_term 표, CST 청구(docs/CST_BILLING_COLLECTION_DESIGN.md), hrq::api 투입 가능성 조회.
규칙: 변경계약은 원계약을 고치지 않고 새 행 + `sal.contract.changed`. 금액 차이 사유 필수. EXEC 결재 + 작성자 ≠ 결재자.
  기성 조건 합계 = 계약 금액(원 단위). 청구 · 세금계산서는 CST 가 만든다. SAL 은 조건만 보낸다.
  StubAssignmentFeasibilityAdapter 는 운영 프로필에서 기동 거부를 유지한다.
만들 것: 변경계약 API · 기성 조건 API · `sal.contract.changed` 이벤트 · CST 구독 계약 시험(SalCstContractTest 확장) · hrq::api 어댑터.
시험: TC-SAL-030 실연동(투입 겹침 409 SAL-409-003, 전부 롤백), 기성 합계 불일치 422, 변경계약 재전송 멱등.
끝 조건: [공통 끝 조건] + ./gradlew :apps:erp-server:test --tests '*SalIntegrationTest*' --tests '*SalCstContractTest*' 통과.
```

#### P4-10 · P4-11 · P4-13. 공고 수집 보강 · 적합도 · 개찰결과 (다음)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: G2bApiClient · BidCollectService · G2bApiClientWireMockTest, 나라장터 Open API 명세(사람이 받은 최신판).
규칙: 실제 API 호출 시험 금지. WireMock 합성 응답만. 명세에 없는 필드를 지어내지 않는다.
  수집 구간 규칙(BR-SAL-013)은 바꾸지 않는다. 실패 3회 → CircuitBreaker open → 다음 실행 백필(TC-SAL-003).
만들 것: CircuitBreaker(Resilience4j 또는 자체) · ShedLock · 일일 대사(수집 건수 ↔ API 총건수) · 적합도 점수(설계 B7.3 공식, 기여도 표시) ·
  개찰결과 수집 → 자사 결과로 WON/LOST 제안(자동 확정은 설계 확인 뒤), 경쟁사 투찰률 분포 저장.
시험: TC-SAL-001 · 002 · 003 · 004, 개찰 정정, 대사 불일치 알림 1회.
끝 조건: ./gradlew :modules:sal:test --tests '*G2b*' 와 ./gradlew :apps:erp-server:test --tests '*SalIntegrationTest*' 통과.
```

#### P4-12. 적격심사 발주기관 유형 · 품의 (일부 끝남 · 다음)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: QualificationScorer · qual_criteria, 사람이 준 발주기관별 세부기준 원문(유형 5종), 적격심사 사례 10건(가린 값).
규칙: 산식 · 배점 · 낙찰하한율은 원문에서만 옮긴다. 원문 없는 유형은 만들지 않는다. 추천 투찰률은 "참고용" 표시.
  품의(BR-SAL-009): BID_APPROVED 전에는 투찰 금액 입력 422. 품의 승인은 EXEC, 작성자 ≠ 승인자.
만들 것: qual_criteria 시드 유형별(DRAFT, verified_by 빈칸) · Scorer 유형 코드 확장 · tools/sal_qual_golden_gen.py(Python 독립 구현) · 품의 문서 필드.
시험: TC-SAL-040(사례 10건 총점 일치), TC-SAL-041, 하한율 경계(같음 · 바로 아래), 유형 코드 누락 422.
끝 조건: ./gradlew :modules:sal:test --tests '*Qual*' 통과, 사례별 점수 차이표 0.
```

### P5. golden · 시험 프롬프트

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: tools/sal_golden_gen.py, modules/sal/src/test/resources/golden/{estimates,rules}, FeeEngineGoldenTest.
규칙: Python 은 Decimal 로 Java 와 독립 구현한다(Java 코드를 옮겨 적지 않는다). 생성기는 결정적이어야 한다(같은 실행 = 같은 파일).
  golden 을 고칠 때는 이유를 커밋 본문에 적고, 고친 사례 번호를 나열한다.
만들 것 · 확인할 시험:
  golden: 규칙 4종 × 사례 22건 원 단위 · 라인 단위 일치. 새 규칙 판이 생기면 사례를 추가한다(기존 사례 값은 바꾸지 않음).
  경계값: 면적 구간 from 과 to 바로 아래 · to 같음(SAL-422-005) / 기준일 시행일 전날 · 당일(TC-SAL-010) /
    할인 5% · 5.01% · 10% · 49% · 50%(DB CHECK) / 견적 대비 계약 차이 0.99% · 1%
  불변 트리거: ISSUED 견적 금액 · 라인 UPDATE · DELETE · TRUNCATE → SAL-409-010 / 승인 이후 할인 변경
  권한: SALES_LEAD 12% 승인 403(TC-SAL-015) · 작성자 EXEC 본인 승인 403 · PM 쓰기 403 · CUSTOMER 403-010
  멱등 재전송: 도래 이벤트 2회 → 기회 1건(TC-SAL-020) · 계약 :sign 재전송 → 프로젝트 1개 · 공고 같은 원문 재수집 → 갱신 없음
  동시성: 같은 견적 :issue 와 새 버전 생성 동시 → 한쪽 412 · 같은 기회 계약 서명 동시 → 프로젝트 1개
끝 조건: python3 tools/sal_golden_gen.py 재실행 뒤 git diff 없음 + ./gradlew :modules:sal:test 통과 + SalIntegrationTest 통과.
```

### P6. 현장 시험 · 피드백

20분 시험 체크리스트:
1. 화면 머리줄의 판(커밋)을 적는다.
2. 공고 목록에서 공고 1건으로 기회를 만든다.
3. 기회를 PROPOSING 까지 옮긴다. LOST 사유 대화상자도 열어 본다.
4. 합성 시설물로 대가를 계산하고, 평소 엑셀 결과와 차이를 적는다.
5. 할인 3% 견적을 발행한다. 할인 8% 견적을 만들어 EXEC 내 할 일에 뜨는지 본다.
6. 발행된 견적을 고치려 해 본다. 안내 문장을 적는다.
7. 계약 결재 → 서명 기록 뒤 프로젝트 번호를 확인한다.
8. 적격심사 모의계산에서 투찰률을 바꿔 본다.

피드백 질문:
- 대가 계산 결과가 평소 엑셀과 몇 원 달랐나. 어느 줄에서 달랐나.
- 할인 한도 5% · 10% 가 실제 회사 기준과 맞나.
- 견적서 양식에 꼭 있어야 하는데 화면에 없는 칸이 있었나.
- 적격심사 유형이 우리가 자주 들어가는 발주기관과 맞나.

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: 위 체크리스트 8줄 · 질문 4개, atom_erp/docs/pilot.md 형식.
규칙: PROMPT_BIBLE §5-6. 실제 견적 비교는 현장 PC 에서만, 결과는 차이 금액 · 줄 이름만 적는다(고객명 금지).
만들 것: docs/pilot/SAL_<날짜>.md — 준비 · 체크리스트 · 피드백 표 · 알려 둘 한계(⚠️ 예시 규칙 · 견적서 출력 없음 · 나라장터 명세 미확정).
끝 조건: 체크리스트 9줄 이하, 대가 차이 줄은 P4-0 의 불일치 보고표 형식과 같다.
```

## 7. 근거

- `README.md` §4-6(SAL) · §4-13(영업팀장 그룹) · §4-16(SAL-03 · 05 · 06 · 08) · §4-17(할인 수신함) · §5-22(SAL 편차) · §6(골든 패스 1단계) · §7(SAL 다음).
- `docs/PROMPT_BIBLE.md` §5-0 · §5-5-1. `docs/SECURITY_REVIEW_2026-10-19.md` §2 SAL 행.
- Notion 01 설계 https://app.notion.com/p/3fa6585be6ea8192b79ec748d3fd79d5 · 01-IMPL https://app.notion.com/p/3fa6585be6ea8121b457ff7f77c314f7 (Step 0~14, BR-SAL-001~014, TC-SAL, 진척 2026-10-19).
- 코드: `modules/sal/src/main/java/com/atomeng/erp/sal/`(domain/fee/FeeEngine · domain/qual/QualificationScorer · application/* · adapter/out/g2b/G2bApiClient) ·
  `modules/sal/src/main/resources/db/migration/sal/` · `tools/sal_golden_gen.py` · `modules/sal/src/test/resources/golden/` ·
  `apps/erp-server/src/test/java/com/atomeng/erp/SalIntegrationTest.java` · `SalCstContractTest.java` · `apps/erp-web/src/features/sal/`.

한 줄 요약: SAL 프롬프트 세트는 기준일 규칙 대가 엔진 · 견적 불변 · 작성자 기준 할인 승인 · 계약 = 프로젝트 한 트랜잭션을 다시 만드는 방법과, 실자료 golden · 규칙 서명 · CRM · 변경계약 · 개찰결과 Step 을 끝 조건과 함께 고정한다.
