# FCD 법인카드 · 부정사용 탐지 — 프롬프트 세트
# FCD Corporate card & fraud detection — prompt set

작성 2026-11-29 · 기준 브랜치 `feat/cst-billing-collection` · 공통 규칙 `docs/PROMPT_BIBLE.md` §5-0

## 1. 배경 설명

- 현장이 많은 안전진단 회사는 법인카드를 많이 쓴다. 출장 숙박 · 식대 · 유류 · 장비 소모품이 매일 생긴다.
- 지금은 카드사 명세서를 엑셀로 받아 사람이 훑는다. 쪼개기 결제 · 심야 사용 · 금지 업종을 빠뜨리기 쉽고, 같은 결제가 여러 파일에 두 번 들어오기도 한다.
- FCD 는 명세서를 표준 거래로 바꾸고, 규칙 점수(0–100)로 확인이 필요한 사용만 골라 소명 · 판정을 받는다. 정산이 끝나면 원가(CST)로 보낸다.
- 받는 것: HRQ 퇴사(`hrq.employee.terminated`), CST 전표 회신(`cst.voucher.synced`). 보내는 것: `fcd.expense.posted`(CST 원장), 점수 · 케이스 · 가져오기 이벤트.
- 카드번호는 금융 정보다. 원문은 어디에도 저장하지 않는다. 임직원 사용 내역도 개인정보다. 본인에게는 요약만, 판정은 감사 담당만 본다.
- 규칙 책(룰셋 YAML)은 Python 시제품 `atom-fcd` 와 같은 파일이다. 같은 입력이면 두 구현의 점수가 같아야 한다.

## 2. 현황

| 구분 | 끝난 것 (README §4-4 · §4-15 · §4-16 · 보안 검토 근거) | 남은 것 (README §7 근거) |
|---|---|---|
| 스키마 | `V0033__fcd_schema.sql`(card 는 HMAC 토큰 · 앞6 · 뒤4 · 마스킹 생성 열, PAN 열 없음, risk_score · case_event append-only), `V0034` 세부 권한 54개 · 매핑 프로파일 4종(합성 양식), `V0045` 롤백 4-eyes · 정책 | 월 청구 대사 · 마감 월 조정(BR-FCD-020, TC-FCD-028) |
| 토큰 키 | 운영 모드에서 개발 키 · 미설정 · 32바이트 미만이면 기동 실패(FCD-01) | 키 회전 절차(v1 → v2) 문서 |
| 수집 | 매직넘버 형식 판별 → 인코딩(BOM → UTF-8 엄격 → CP949) → 구분자 → RFC4180, XLSX SAX 스트리밍 · XLS · HTML-as-XLS, 헤더 30행 자동 탐지(2단 헤더), 프로파일 Jaccard ≥ 0.8, 원문은 PAN 마스킹 뒤 저장, 20만 행 · 512열 상한, 수식 주입 접두 | 카드사 API 어댑터 · 웹훅(Step 10), `fcd.transaction.ingested`(거래별) |
| 중복 제거 | 원문 해시 → 승인번호(±1일 · 금액/환율 2%) → 퍼지 점수 ≥ 0.92 자동 · 0.75–0.92 확인 큐, 취소 · 고아 취소, 결정자 ≠ 카드 소지자(FCD-11) | — |
| 롤백 | 영향 미리보기 → 사유 필수 → FIN 요청 · AUDITOR 승인, 조사 중 케이스 거래 보존(KEEP_OPEN_CASE) | — |
| 룰셋 · L1 | 프로토타입과 같은 YAML(`fcd/rulesets`, sha256 동일), `PyExpr` 전용 파서(eval 없음, 깊이 · 길이 상한), 시행일 기준 ACTIVE, 4-eyes(API 403 + DB CHECK), 특징 48종 | what-if 시뮬레이션 · 대시보드 · 보정(Step 11) |
| L2 · L3 | `FraudServicePort`(800ms 타임아웃 → 잠정 점수), 기본 스텁 | L2 를 HRQ · FLD 조회 API 로 연결(Step 6), Python `/v1/fraud/context · score` 구현 · 계약 시험(Step 9) |
| L4 · 검토 큐 | noisy-OR · 완화 · 하한 · 짝수 반올림 · 등급 4단계 · 사유 상위 3, 월 예산 1,000건당 k(기본 20) 또는 임계 60, minScore 기본 30, 파라미터 범위 k 5~100 · minScore 20~60(FCD-13) | 무작위 감사 표본(F11) |
| 케이스 | 상태 머신(OPEN → EXPLANATION_REQUESTED → SUBMITTED → RESOLVED_* → CLOSED, OVERDUE · SUPPLEMENT · ESCALATED · RECOVERY), 기한 영업일 5일, 소명은 본인만, 판정은 AUDITOR/EXEC 이면서 본인 · 결재자 아님(BR-FCD-018), 본인에게는 적중 요약만(FCD-18) | 영수증 OCR · 증빙 업로드(core 첨부) |
| 정산 · CST | 라인(공급가 + 부가세 = 순액) → 상신(미소명 차단 BR-FCD-011) → 결재(본인 금지) → 전표(미판정 차단 BR-FCD-016) → 라인별 `fcd.expense.posted` → CST 원장 EXPENSE · 더존 스텁 → `cst.voucher.synced` → POSTED, 프로젝트는 사용일 투입 프로젝트만(FCD-10) | 결재선 엔진(BR-FCD-015), 프로젝트 없는 라인 전기 |
| 퇴사 | `hrq.employee.terminated` → 카드 `deactivation_flag` + `fcd.card.deactivation-flagged`, 결제 차단 없음 | — |
| 웹 | `apps/erp-web/src/features/fcd/` FcdImportsPage · FcdCardsPage · FcdRulesetsPage · FcdCasesPage | 연동 상태 화면(SCR-FCD-014) |
| 시험 | TC-FCD-001~007 · 009~018 · 023~027 · 030, `GoldenParityTest`(env 843건 · 카드 20장 · 4개월 1,338건) · `IngestTest`(3종 3,152행) · `FcdIntegrationTest` · `FcdPolicyRegressionTest` · `FcdCstContractTest` | TC-FCD-008 · 019~022 · 028 · 029 등 남은 번호 확인 필요 |

## 3. 용어 정리

| 용어 | 쉬운 뜻 | 어떻게 읽나 |
|---|---|---|
| PAN | 카드번호 원문 | 저장 금지. 앞6 · 뒤4 와 토큰만 남긴다 |
| 토큰 (HMAC) | 비밀 키로 카드번호를 바꾼 고정 길이 값 | 같은 카드는 같은 토큰, 키 없이는 되돌릴 수 없다 |
| 승인 · 매입 · 청구 | 결제 순간 기록 · 카드사 확정 기록 · 월 청구 기록 | 같은 결제가 세 채널로 올 수 있다 |
| 자연키 | 승인번호 · 시각(분) · 금액으로 만든 거래 식별 값 | 시각은 KST 현지시각 |
| 퍼지 중복 점수 | 시간 · 금액 · 가맹점 · 승인번호 유사도의 가중 평균 | 0.92 이상 자동 병합 |
| 룰셋 YAML | 탐지 규칙 묶음 파일 | 버전 · 시행일 · 4-eyes 승인 |
| L1 · L2 · L3 · L4 | 규칙 · ERP 맥락 · ML 점수 · 결합 단계 | 최종 점수는 L4 |
| noisy-OR | 여러 규칙 확률을 "하나라도 맞을 확률" 로 합치는 식 | 점수 0–100 |
| 검토 예산 | 한 달에 사람이 볼 케이스 수 상한 | 1,000건당 k 건(기본 20) |
| 소명 | 카드 사용자가 사용 이유를 적어 내는 것 | 본인만 쓴다 |
| 판정 (adjudication) | 감사 담당이 정상 · 경미 위반 · 부당을 정하는 것 | 본인 · 결재자는 판정 못 함 |
| golden parity | Python 시제품과 Java 결과가 같은지 보는 시험 | 점수 · 메시지 · 근거 글자까지 |
| 웹훅 | 카드사가 승인 소식을 우리 서버로 바로 보내는 호출 | 서명 · 시각 · 멱등 확인 |

## 4. 법령 · 업무 기준

| 기준 | 내용 | 시스템에서 쓰는 곳 | 확인 상태 |
|---|---|---|---|
| 사내 법인카드 사용 규정 | 금지 업종 · 한도 · 시간대 · 접대 기준 · 위임전결 | 룰셋 YAML 값 · 결재선 | ⚠️ 현행본 확인 필요(12-IMPL Step 0) |
| 부가가치세법 — 신용카드 매입세액 공제 · 불공제 | 공제 요건(수취 증빙 · 가맹점 과세유형), 불공제 항목(접대 관련 · 비영업용 승용차 등) | 정산 라인 부가세 공제 판정 표(가맹점 과세유형 × 계정) | ⚠️ 원문 · 세무 확인 필요 |
| 법인세법 — 기업업무추진비(옛 접대비) 증빙 · 한도 | 법인카드 사용 의무 금액 · 손금 한도 | 접대 업종 규칙 · 정산 계정 | ⚠️ 원문 · 금액 확인 필요 |
| 국세기본법 · 법인세법 — 증빙 보관 기간 | 카드 명세 · 영수증 보관 기간 | 가져오기 원문 · 증빙 보관 정책 | ⚠️ 원문 확인 필요 |
| 여신전문금융업법 · 카드 업계 보안 기준(PCI DSS 등) | 카드 정보 저장 · 전송 · 마스킹 | PAN 저장 금지 · 토큰 · 마스킹 · Luhn 검사 | ⚠️ 원문 · 적용 범위 확인 필요 |
| 개인정보 보호법 — 임직원 정보 처리 고지 | 사용 내역 · 위치 · 일정 교차검증(L2) 고지 · 동의 | L2 맥락 포트 활성 조건 · 본인 요약 화면 | ⚠️ 원문 · 노무 · 법무 확인 필요 |
| 전자금융거래법 · 카드사 API 계약 | 연동 인증 · 전송 구간 암호화 · 접근 기록 | Step 10 어댑터 · 웹훅 | ⚠️ 원문 · 계약 명세 확인 필요 |
| 웹훅 보안 관행 | 서명 검증 · 시각 허용 창(설계 ±5분) · 요청 id 멱등 · 재전송 무시 | Step 10 웹훅 컨트롤러 | 설계 값(카드사 명세로 다시 확인) |
| 공휴일 | 영업일 기한 계산 | `kr-holidays.csv`(holidays.KR 내보내기) | ⚠️ core 공휴일 캘린더로 교체 필요(README §5 20번) |

- 금액 기준 · 보관 기간 · 조문 번호는 이 문서에서 단정하지 않는다. 프롬프트가 Claude 에게 국가법령정보센터 · 국세청 안내 원문을 확인하게 시킨다.
- 확인한 값은 룰셋 새 버전(시행일 · 근거 주석) 또는 규칙 시드 행으로만 넣는다. 승인된 룰셋 파일은 고치지 않는다.

## 5. 결론

1. **카드번호 원문은 0건**이다. 원문 · 오류 리포트 · 감사 · outbox · CST 원장 어디에서도 Luhn 통과 번호가 나오면 실패다.
2. **룰셋은 Python 시제품과 같은 파일 · 같은 결과**다. Java 만 고치는 규칙 변경은 하지 않는다.
3. **사람이 볼 양을 먼저 정한다.** 월 검토 예산(1,000건당 k)과 minScore 범위를 넘는 실행은 AUDITOR 사유가 있어야 한다.
4. **판정과 정산은 다른 사람**이다. 소명은 본인, 판정은 감사 담당(본인 · 결재자 아님), 정산 승인은 판정자가 아닌 사람.
5. **퇴사는 표시만** 한다. 결제 차단 · 카드 정지는 사람이 카드사에서 한다.

## 6. 프롬프트 세트

### P1. 현행 업무(As-Is) 인터뷰 질문지

| 역할 | 질문 | 왜 묻나 |
|---|---|---|
| FIN | 1. 카드사 몇 곳을 쓰고, 명세서는 어떤 파일(CSV · 엑셀 · HTML)로 받나? | 매핑 프로파일 · 인코딩 |
| FIN | 2. 승인 내역 · 매입 내역 · 청구서를 따로 받나? 언제 받나? | 채널별 중복 제거 |
| FIN | 3. 같은 결제가 두 파일에 들어온 적이 있나? 어떻게 알아챘나? | 확인 큐 임계값 |
| FIN | 4. 공용카드(부서 · 현장)는 누가 쓰는지 어떻게 기록하나? | card_assignment · 소급 배정 |
| FIN | 5. 정산 때 프로젝트 · 계정은 누가 정하나? 프로젝트 없는 경비는? | 정산 라인 · CST 전기 범위 |
| FIN | 6. 부가세 공제 여부는 누가 어떤 기준으로 판단하나? | 공제 판정 표 |
| FIN | 7. 더존에는 어떤 단위(건 · 월 묶음)로 전표를 넣나? | 전표 동기화 · 회신 |
| AUDITOR | 8. 지금 한 달에 몇 건을 직접 보나? 더 볼 수 있나? | 검토 예산 k |
| AUDITOR | 9. 부당 사용으로 판정한 대표 사례 5가지는? | 규칙 · 시나리오 보강 |
| AUDITOR | 10. 소명이 늦으면 어떻게 하나? 기한은? | 영업일 기한 · OVERDUE |
| AUDITOR | 11. 환수는 어떤 절차로 하나? | RECOVERY 상태 |
| 직원(카드 사용자) | 12. 소명을 쓸 때 어떤 증빙을 붙이나(영수증 · 참석자)? | 증빙 업로드 · OCR |
| 직원 | 13. 현장 출장 중 심야 · 주말 사용이 정상인 경우는? | 완화 규칙 · L2 맥락 |
| 경영지원 | 14. 퇴사자 카드는 누가 언제 카드사에 정지 요청하나? | 정지 검토 표시 흐름 |
| 경영지원 | 15. 카드사 API · 실시간 승인 알림을 쓰고 있나? 계약은? | Step 10 범위 |
| EXEC | 16. 규칙 값(한도 · 금지 업종)을 바꾸는 결정은 누가 하나? | 룰셋 4-eyes 승인자 |

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: docs/process/raw/<날짜>_FCD.md (위 16개 질문 메모), 카드사 명세서의 머리글 목록만(값 없음).
규칙: PROMPT_BIBLE §5-1 형식. 카드번호 · 승인번호 · 가맹점 실명 · 직원 이름은 넣지 않는다. 금액 예시는 합성 값.
만들 것: docs/process/ASIS_FCD.md — 명세 수령 → 정리 → 검토 → 소명 → 판정 → 정산 → 전표 → 환수 단계표, 문제와 가린 예,
  예외(취소 · 부분 취소 · 해외 결제 · 공용카드 · 퇴사), mermaid 1개.
끝 조건: 모든 단계에 "누가" · "어디에 적나". 마지막 줄에 확인 필요 항목 수.
```

### P2. 사용자 업무 매뉴얼

- 역할: FIN, AUDITOR, EXEC, EMPLOYEE(카드 사용자), PM(정산 프로젝트 확인).
- 화면: 카드 · 배정 · 가져오기(미리보기 · 오류 · 확정 · 롤백) · 중복 확인 큐 · 룰셋(초안 · 승인) · 거래 · 위험 점수 · 검토 큐 · 케이스 · 소명 · 정산서 · 정산 게이트.

체크리스트 씨앗:

1. CP949 명세서를 올리면 글자가 깨지지 않고 미리보기가 나온다(TC-FCD-002 계열).
2. 같은 파일을 두 번 올리면 두 번째는 막힌다(BR-FCD-004).
3. 승인 파일과 매입 파일의 같은 결제가 한 거래로 합쳐진다.
4. 애매한 중복은 확인 큐로 가고, 카드 소지자 본인은 결정하지 못한다(FCD-11).
5. 어느 화면 · 다운로드에도 카드번호 가운데 자리가 보이지 않는다.
6. 룰셋 초안을 만든 사람은 그 룰셋을 승인하지 못한다.
7. 월 검토를 실행하면 예산 수 안에서 케이스가 열린다.
8. 쪼개기 결제는 묶음 1케이스로 열린다.
9. 소명은 카드 사용자 본인만 쓸 수 있다.
10. 판정자는 그 거래 정산서를 승인하지 못한다(FCD-17).
11. 미소명 거래가 있으면 정산서를 상신하지 못한다(BR-FCD-011).
12. 전표가 끝나면 원가 화면에 경비 줄이 생기고 정산서가 "전표 완료" 가 된다.
13. 퇴사 처리된 직원 카드에 "정지 검토" 표시가 붙는다.
14. (구현 예정) 카드사 웹훅으로 온 승인이 파일로 온 같은 결제와 합쳐진다(TC-FCD-010).

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: docs/process/ASIS_FCD.md, README §4-4 · §4-15(FCD 목록 API · dev 시드), apps/erp-web/src/features/fcd/*
규칙: PROMPT_BIBLE §5-2 형식. 직원 화면 문장에 "부정" 을 쓰지 않는다("확인이 필요한 사용"). 없는 화면은 "(구현 예정)".
만들 것: docs/manual/FCD.md — 역할별 순서표, As-Is ↔ 새 단계 대응표, 위 체크리스트 14줄 + 피드백 표.
끝 조건: 체크리스트 줄마다 BR-FCD 번호 또는 "새 규칙 필요".
```

### P3. 설계 맞추기

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: docs/manual/FCD.md, Notion 12 FSD · TSD 와 12-IMPL https://app.notion.com/p/3fd6585be6ea81c2ba7bcaf43a5f8f86 (§20 프로토타입 결과 · 라운드 2~5),
      README §4-4 · §5 20번, docs/SECURITY_REVIEW_2026-10-19.md FCD-01~18, modules/fcd/**
할 일: docs/FCD_DESIGN.md 를 만든다.
  1) 데이터: 표 목록 · 불변 대상(risk_score · case_event · import 원천 해시) · removed_at 소프트 삭제 이유.
  2) 상태 전이표: import_batch, txn(승인 · 매입 · 청구), fcd_case(CaseMachine.TRANSITIONS 그대로), expense_report.
  3) BR-FCD 를 Notion 번호 그대로(004 · 005 · 007 · 011 · 015 · 016 · 018 · 020 …) 이유 · 오류 코드 · 시험 이름과 함께.
  4) 권한표: FIN · AUDITOR · EXEC · EMPLOYEE · PM × (가져오기 · 확정 · 롤백 요청 · 롤백 승인 · 중복 결정 · 룰셋 작성 · 승인 · 검토 실행 · 소명 · 판정 · 상신 · 결재 · 전표).
  5) 이벤트: 보내는 것 fcd.import.committed · fcd.import.rollback-completed · fcd.risk.scored · fcd.expense.posted · fcd.expense.reversed · fcd.card.deactivation-flagged
     (다음 fcd.transaction.ingested), 받는 것 hrq.employee.terminated · cst.voucher.synced — payload · 멱등 키.
  6) 부가세 공제 판정 표 설계(가맹점 과세유형 × 계정 → 공제 · 불공제 · 확인 필요). 값은 세법 원문 확인 뒤 시행일과 함께. 확인 전에는 전부 "확인 필요".
  7) 법령 표: §4 각 줄을 원문으로 확인한다. 기억으로 금액 · 기간을 채우지 않는다.
끝 조건: 매뉴얼 체크리스트 모든 줄이 TC-FCD 번호와 연결되고, 공제 판정 표 모든 칸에 근거 또는 "확인 필요" 가 있다.
```

### P4-0. Step 0 — 사전 준비 (사람 일 · Claude 는 목록만)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
할 일: 12-IMPL Step 0 목록으로 사람이 할 일 체크리스트를 만든다. 실행하지 않는다.
  - 사내 법인카드 규정 현행본 → 룰셋 값 확정(FIN · AUDITOR)
  - 임직원 개인정보 처리 고지 · 동의 문안(노무 · 법무)
  - 카드사별 명세서 양식의 머리글 · 형식만 확보(값은 합성으로 교체)
  - 더존 계정코드 매핑표(CST 와 공동)
  - 토큰 키 주입 경로(ATOM_FCD_TOKEN_HMAC_V1 등 환경변수) — 키 값은 문서에 쓰지 않는다
끝 조건: docs/FCD_STEP0_CHECKLIST.md 에 항목 · 담당 역할 · 상태 칸.
```

### P4-1 · P4-2. Step 1 스키마 · 카드 · 토큰화 · Step 2 파일 수집 (끝남 — 다시 만들 때 쓰는 프롬프트)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
규칙:
  - card: HMAC 토큰 · 앞6 · 뒤4 · 마스킹 생성 열. PAN 열을 만들지 않는다. 키 미설정 · 개발 키 · 32바이트 미만이면 운영 기동 실패(CardServiceKeyGuardTest).
  - card_assignment 기간 중복 금지 트리거. 공용카드 SELF 배정은 오늘 이후 · ACTIVE 카드만(FCD-14).
  - 수집: 매직넘버 → 인코딩(BOM → UTF-8 엄격 → CP949, 64KB 경계 보정) → 구분자 → RFC4180(따옴표 안 줄바꿈),
    XLSX 는 POI SAX 스트리밍(승인번호 선행 0 복원), XLS(HSSF), HTML-as-XLS.
  - 헤더 30행 안 자동 탐지(2단 병합 헤더 결합), 프로파일 Jaccard ≥ 0.8 이면 자동 선택, 아니면 NEEDS_MAPPING.
  - 원문 저장 전 PAN 마스킹(가맹점 자유 텍스트 포함, FCD-16). 오류 리포트는 BOM CSV + 수식 시작 문자 앞에 ' (FCD-09).
  - 상한: 엔트리 200MB · 20만 행 · 512열(FCD-07).
  - 온보딩 프로파일 YAML(fcd-mapping-profile/v1)은 SafeConstructor 로 읽는다.
시험: IngestTest(카드사 양식 3종 3,152행), MappingProfileYamlTest, FcdSecurityRegressionTest.
끝 조건: ./gradlew :modules:fcd:test --tests '*IngestTest*' --tests '*MappingProfileYamlTest*' --tests '*CardServiceKeyGuardTest*' 통과.
```

### P4-3. Step 3 — 중복 제거 · 커밋 · 배치 감사 · 롤백 (끝남 — 다시 만들 때 쓰는 프롬프트)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
규칙:
  - DedupEngine(순수): 원문 해시 → 승인번호(±1일 · 금액/환율 2%, 같은 분이면 NATURAL_KEY) →
    퍼지 S = Σw·s/Σw(시간 .35 · 금액 .35 · 가맹점 Jaro-Winkler .20 · 승인번호 .10) ≥ 0.92 자동, 0.75–0.92 확인 큐.
  - 같은 채널 · 종류 원천은 거래당 1개. 취소 · 중복 취소 · 고아 취소(재매칭).
  - 미리보기(드라이런)와 커밋은 같은 코드. 커밋 때 다시 판정하고 advisory lock.
  - 롤백(BR-FCD-005): 영향 미리보기(DELETE_TXN · DETACH_SOURCE · KEEP_POSTED · KEEP_RESOLVED_CASE · KEEP_OPEN_CASE · DROP_ORPHAN) →
    FIN 요청 → AUDITOR 승인 → 실행. 전표 반영 건 유지 → PARTIALLY_ROLLED_BACK. 감사 로그 해시 체인.
  - 미결 케이스 · 정산 라인 거래는 병합 금지(409 FCD-409-007).
시험: DedupEngineTest, FcdPolicyRegressionTest#fcd11 · #fcd12.
끝 조건: ./gradlew :modules:fcd:test --tests '*DedupEngineTest*' 와 :apps:erp-server:test --tests '*FcdPolicyRegressionTest*' 통과.
```

### P4-4. Step 4 — 가맹점 정규화 · 업종 매핑 · 지오코딩 (확인 필요 — 클래스패스 자원만 있음)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
지금: 업종 매핑 · 힌트 · 공휴일은 클래스패스 자원(categories.csv · category-hints.json · kr-holidays.csv, 프로토타입 합성 세계). README 는 이 Step 을 끝남으로 적지 않았다.
할 일: 실제 카드사 업종 코드표 · core 공휴일 캘린더로 바꾸는 설계를 먼저 쓴다. 지오코딩은 내장 PG 에 PostGIS 가 없어 위경도 숫자.
규칙: 업종 코드표가 바뀌어도 과거 점수는 다시 계산하지 않는다. 표 버전을 risk_score 특징 스냅샷에 함께 남긴다.
  바꾼 뒤 GoldenParityTest 가 깨지면 Python 시제품도 같은 표를 읽게 한 뒤 다시 맞춘다.
끝 조건: 설계 문서 + 표 교체 PR 초안, ./gradlew :modules:fcd:test --tests '*GoldenParityTest*' 통과.
```

### P4-5. Step 5 — L1 규칙 엔진 · 룰셋 버전 · 시뮬레이션 (엔진 끝남 · 시뮬레이션 다음)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
끝난 부분: PyExpr(Python 식 부분집합 전용 토크나이저 · 재귀 하강, eval · 스크립트 엔진 없음, 화이트리스트 함수, 깊이 200 · 4000자),
  PyOps(None · and/or · 비교 · 나눗셈 · % · round 짝수, 거듭제곱 빠른 경로), PyFormat(폭 · 정밀도 ≤ 1000),
  시행일 기준 ACTIVE(같은 시행일이면 상위 버전), 승인은 대상 행 id 로 1행만(FCD-04), 4-eyes.
다음 할 일: what-if 시뮬레이션 — 초안 룰셋으로 지난 N개월 거래를 다시 채점해 케이스 수 · 등급 분포 차이를 보여 준다. 저장 없음(읽기 전용).
규칙: 시뮬레이션은 risk_score 에 쓰지 않는다. 결과 표에 쓴 룰셋 sha256 · 기간 · 거래 수를 적는다.
시험: RulesEngineTest 회귀, 시뮬레이션 전후 risk_score 행 수 불변.
끝 조건: ./gradlew :modules:fcd:test --tests '*RulesEngineTest*' --tests '*GoldenParityTest*' 통과.
```

### P4-6. Step 6 — L2 ERP 맥락 포트 (포트 · 스텁 끝남 · 연결 다음)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
할 일: L2 맥락(출장 · 현장 투입 · 근무 일정)을 HRQ · FLD 조회 API 로 채운다.
 1. 필요한 조회를 hrq::api · fld::api 에 추가하는 설계(다른 모듈 표 직접 조인 금지 — Modulith)
 2. allowedDependencies 에 fld::api 를 더할지 결정(모듈 경계 변경 = 사람 결정)
 3. 위치 · 일정 교차검증은 임직원 고지 · 동의가 확인된 뒤에만 켠다. 설정 플래그 기본 꺼짐
규칙: L2 결과로 점수를 올리는 것과 완화하는 것을 구분해 기록한다. 맥락 조회 실패는 "맥락 없음 = 판정 보류" 로 둔다.
시험: 맥락 있음 · 없음 · 타임아웃, 동의 플래그 꺼짐이면 조회 0회.
끝 조건: ./gradlew :apps:erp-server:test --tests '*FcdIntegrationTest*' --tests '*ModularityTests*' 통과.
```

### P4-7 · P4-8. Step 7 L4 결합 · 케이스 · Step 8 정산 · 결재 · 전표 · CST (끝남 — 다시 만들 때 + 남은 것)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
규칙(끝난 부분):
  - RiskCombiner: noisy-OR · 완화(effect.mitigates 범위만, 하한 규칙 제외) · 하한 · L3 게이팅 · 전액취소 거래는 applies_to_cancelled 규칙만 · 짝수 반올림 · 등급 · 사유 상위 3.
    risk_score append + fcd.risk.scored(등급 변동 시).
  - ReviewBudgetPolicy: 월 top-k(1,000건당 k, 기본 20) 또는 임계 60, minScore(기본 30) 미만 제외, 쪼개기는 묶음 1케이스.
    기본값과 다른 실행은 AUDITOR + 사유(FCD-13).
  - 케이스: CaseMachine, 기한 영업일 5일, 소명 본인만, 판정 BR-FCD-018, 재채점 하락은 score_dropped 표시만, 부당 판정 + 전기 라인 → fcd.expense.reversed.
  - 정산: 공급가 + 부가세 = 순액(BigDecimal · 원 단위 HALF_UP), 상신 BR-FCD-011, 결재 본인 금지, 전표 BR-FCD-016,
    라인별 fcd.expense.posted → CST 원장 EXPENSE → cst.voucher.synced → SYNCED · POSTED. 계약은 FcdCstContractTest JSON 왕복.
남은 것: 결재선 엔진(BR-FCD-015 — 지금 FIN · EXEC 단일 승인), 프로젝트 없는 라인 전기(CST 원장 project 필수와 충돌 — CST 설계와 함께),
  부가세 공제 판정 표 적용, 영수증 OCR · 증빙(core 첨부), 무작위 감사 표본(F11).
시험: FcdIntegrationTest · FcdPolicyRegressionTest · FcdCstContractTest · GoldenPathScenarioTest(카드 경비 원 단위).
끝 조건: ./gradlew :apps:erp-server:test --tests '*Fcd*' --tests '*GoldenPathScenarioTest*' 통과.
```

### P4-9. Step 9 — L3 ML 서비스 · 섀도 운영 (다음)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
할 일: Python 서비스 /v1/fraud/context · /v1/fraud/score 엔드포인트를 구현하고 Java FraudServicePort 와 계약 시험을 둔다(FcdFraudServiceAdapterTest 확장).
규칙: 800ms 타임아웃 → TIMEOUT/ERROR 면 L1 + L2 잠정 점수. 첫 운영은 섀도(점수 기록만, 케이스 선정에 쓰지 않음).
  학습 데이터는 합성 또는 가린 자료. 서비스 주소는 사내 루프백 · 허용 목록만(AIP-06 과 같은 서명 방식 검토).
끝 조건: 계약 시험 통과, 섀도 기간 L3 유무 케이스 차이 표 출력.
```

### P4-10. Step 10 — 카드사 API 어댑터 · 웹훅 (다음)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: 12-IMPL Step 10, 카드사(또는 중계사) API 명세(사람이 받은 것, 값은 합성으로 바꾼 fixture), README §7 FCD 줄.
할 일:
 1. CardProviderPort: 공급자 응답 → ProviderRecord → 기존 표준 레코드(CanonicalRow). 파일 채널과 같은 DedupEngine 을 지난다
 2. 웹훅 POST /api/v1/fcd/provider-webhooks/{provider}
    - 서명 검증(공급자 명세 방식, 상수 시간 비교) 실패 401
    - 시각 머리글이 서버 시각 ±5분 밖이면 401(설계 값. 공급자 명세에 다른 값이 있으면 명세를 따르고 기록)
    - 요청 id 멱등: 처음 본 id 만 처리, 재전송은 202 만 돌려주고 처리 0. Redis 가 없으므로 DB 유일 인덱스 표로 구현(보관 기간 설정)
    - 본문은 outbox 적재 후 즉시 202. 무거운 처리는 비동기
 3. 폴링 스케줄러: 커서 · 백오프, 연동 상태 화면(SCR-FCD-014)
 4. fcd.transaction.ingested(거래별) 발행 시작
 5. 고아 취소(취소가 승인보다 먼저 옴) → 보관 · 재매칭(BR-FCD-007)
규칙: 공급자 시각이 KST 인지 UTC 인지 명세로 확인하고 시험으로 고정한다(자연키 분 비교가 9시간 어긋나면 중복이 대량 생긴다).
  API 키 · 서명 비밀은 환경변수 · 비밀 저장소만. 저장소 · 로그 · 예외 메시지에 넣지 않는다. 웹훅 본문에 PAN 이 있으면 즉시 토큰화하고 원문은 버린다.
  전자금융 · 카드사 계약의 보안 요건은 원문 확인 뒤 BR 로 적는다.
시험: TC-FCD-009 · 010(API ↔ 파일 병합), 서명 위조 · 시각 경계(±4:59 · ±5:01) · 같은 요청 id 3회 · 순서 뒤바뀜 · 공급자 장애 중 파일 업로드 → 복구 뒤 중복 0.
끝 조건: ./gradlew :modules:fcd:test 와 :apps:erp-server:test --tests '*FcdIntegrationTest*' --tests '*PermissionScopeDeclarationTest*' 통과.
```

### P4-11. Step 11 — 감사 대시보드 · 피드백 · 보정 (다음)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
할 일: 판정 라벨(LEGIT · FALSE_POSITIVE · MINOR_VIOLATION · MISUSE)로 규칙별 적중 · 정밀도 표, noisy-OR 가중치 보정안(Python calibrate) → 새 룰셋 초안.
규칙: 보정 결과는 초안(DRAFT)으로만 만든다. 승인 · 시행은 4-eyes. 보정에 쓴 기간 · 라벨 수 · sha256 을 초안 주석에 남긴다.
끝 조건: 보정 초안 YAML 과 비교 표, GoldenParityTest 는 기존 ACTIVE 룰셋으로 계속 통과.
```

### P5. golden · 시험 프롬프트

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
golden 패리티:
  - tools/fcd_parity_export.py 가 Python 시제품 atom-fcd 를 읽기 전용으로 실행해 픽스처를 만든다(바이트코드 · 캐시 · 내보내기는 atom-erp · 임시 폴더로).
  - GoldenParityTest: A) env 843건 L1/L2/L3 적중 · 강도 · 메시지 · 근거 · L4 점수 · 사유 완전 일치, B) 카드 20장 · 4개월 1,338건 특징 48종 · 적중 · 점수 일치.
  - 확인 필요: 도구 안 시제품 경로가 Windows 경로로 고정돼 있다. 이 PC 에서 돌리려면 경로를 인자로 받게 바꾸는 작은 수정이 먼저다.
  - 새 룰셋 버전을 더하면: 시제품 → 내보내기 → 픽스처 갱신 → Java 시험. 픽스처를 손으로 고치지 않는다.
시험 목록:
  - 카드번호: 모든 표 · outbox · 감사 · CST 원장 · 오류 CSV 를 Luhn 검사로 훑어 0건(골든 패스와 같은 검사)
  - 수집 경계: BOM 있음 · 없음 · CP949 · 64KB 경계 멀티바이트 · 2단 헤더 · 선행 0 · 합계 행 · 20만 1행
  - 중복: 0.75 · 0.92 경계, ±1일, 2% 경계, 고아 취소 재매칭
  - 불변: risk_score · case_event UPDATE · DELETE 거부
  - 권한 · 직무 분리: FCD-10 · 11 · 12 · 13 · 14 · 17 · 18 회귀(FcdPolicyRegressionTest)
  - 멱등: 같은 파일 재업로드, 같은 이벤트 재배달(cst.voucher.synced 2회 → 상태 1회 변경), 웹훅 요청 id 재전송
  - 금액: 공급가 + 부가세 = 순액 원 단위, 부분 취소 후 순액
끝 조건: ./gradlew :modules:fcd:test 와 :apps:erp-server:test --tests '*Fcd*' 통과.
```

### P6. 현장 시험 · 피드백

20분 체크리스트:

1. 합성 명세서(CP949) 1개를 올리고 미리보기를 확인한다.
2. 같은 파일을 다시 올려 막힘을 확인한다.
3. 매입 파일을 올려 중복 확인 큐 1건을 결정한다.
4. 월 검토를 실행해 열린 케이스 수를 본다.
5. 직원 계정으로 소명 1건을 쓴다.
6. 감사 계정으로 판정한다.
7. 정산서를 상신 · 결재 · 전표 처리한다.
8. 원가 화면에서 경비 줄을 확인한다.
9. 막힌 곳 · 바라는 것을 피드백 표에 적는다.

피드백 질문:

- 한 달 검토 수(1,000건당 20건)가 감사 담당이 볼 수 있는 양과 맞는가?
- 케이스 사유 상위 3개만 보고 소명 요청 이유를 이해할 수 있나?
- 공제 · 불공제 판정이 지금 경리 방식과 다른 곳이 있나?
- 출장 중 정상 사용이 케이스로 너무 자주 열리나?

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
할 일: PROMPT_BIBLE §5-6 형식으로 docs/pilot/FCD_<날짜>.md 를 만든다. 위 체크리스트 9줄 · 질문 4개.
규칙: 실제 카드 명세는 현장 PC 에서 시제품 `~/atom_erp/tools/pii_sanitize.py` 절차로 가린 뒤에만 쓴다. 저장소에는 올리지 않는다. 시제품의 실데이터 전환 체크리스트(atom-fcd README §12)를 함께 본다.
끝 조건: 체크리스트 줄마다 TC-FCD 번호.
```

## 7. 근거

- `README.md` §1(FCD 그림) · §2-1 · §4-4 · §4-15(FCD 목록 API · dev 시드) · §4-16(FCD-10~18) · §5 20번 · §6(골든 패스 카드 단계 · Luhn 0건 검사) · §7 FCD 줄.
- `docs/SECURITY_REVIEW_2026-10-19.md` FCD-01 ~ 18.
- 코드: `modules/fcd/src/main/java/com/atomeng/erp/fcd/**`(domain/ingest · dedup · rules · scoring · review · casework, CardService · ExpenseService · ImportService · FraudServicePort),
  `modules/fcd/src/main/resources/fcd/rulesets/*.yaml` · `categories.csv` · `kr-holidays.csv`, `V0033` · `V0034` · `V0045`, `tools/fcd_parity_export.py`, `apps/erp-web/src/features/fcd/`.
- Notion 12-IMPL https://app.notion.com/p/3fd6585be6ea81c2ba7bcaf43a5f8f86 (Step 0~11 흐름 · Step 0 · Step 10 체크리스트 · §20 프로토타입 결과).

한 줄 요약: FCD 는 명세 수집 · 중복 제거 · 카드번호 토큰화 · Python 과 같은 룰셋 점수 · 검토 예산 · 소명 판정 · CST 정산을 끝냈고, 다음은 카드사 API · 서명 ±5분 멱등 웹훅과 L2 맥락 연결이며, 세법 · 금융 기준 값은 원문 확인 뒤 시행일이 붙은 룰셋으로만 넣는다.
