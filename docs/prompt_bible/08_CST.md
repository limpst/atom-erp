# CST 원가 · 수익성 · 청구 · 수금 — 프롬프트 세트
# CST Cost, profitability, billing and collection — prompt set

작성 2026-11-29 · 근거 README §1 · §4-3 · §4-18 · §5-19 · §7, docs/CST_BILLING_COLLECTION_DESIGN.md, Notion 08-IMPL (Step 0~14), 코드 `modules/cst/`

## 1. 배경 설명
- 안전진단 회사의 원가는 대부분 사람의 시간이다. 기술자가 현장 · 사무실에서 쓴 시간이 단가와 곱해져 프로젝트 원가가 된다.
- 돈은 계약 → 기성(진행 단계별 청구) → 세금계산서 → 입금 순서로 들어온다. 이 중 "들어올 돈" 을 적는 곳이 시제품 전에는 없었다.
- CST 는 나간 돈(원가 원장 · EVM · 실행예산)과 들어올 돈(청구 · 입금 · 배분 · 미수 aging · 독촉)을 같은 프로젝트 키로 묶는다.
- 받는 것: `hrq.timesheet.confirmed/corrected` · `hrq.manday.closed` · `sal.contract.signed` · `fcd.expense.posted/reversed` · `eqp.equipment.returned` · `fld.survey.completed`.
  주는 것: `cst.voucher.synced` · `cst.period.closed` · `cst.ledger.corrected` · `cst.invoice.*` 5종 · `cst.receipt.allocated`.
- 왜 하나(PROMPT_BIBLE §6, 시제품 집계 2026-11-01 — 시험 자료로 쓰지 않는다): 잔여기성 108.9억 원 · 2026 세금계산서 미입금 5.5억 원 · 계정이 빈 출금 15.3억 원(전부 자기 계좌 사이 대체).

## 2. 현황

| 구분 | 끝난 것 (README §4-3 · §4-18 근거) | 남은 것 (README §7 · §4-18 근거) |
|---|---|---|
| 원장 | `V0026` cost_ledger_entry 월 파티션 · append-only(`CST-409-001`) · 마감 월 INSERT 차단(`CST-409-002`) · 정정 = REVERSAL + 새 행 · `CostLedgerService` 단일 쓰기(ArchUnit) | 02:00 누락 보정 배치 · `hrq.grade.changed` 사후 재배부 |
| 인건비 | `LaborCost`: 단가 × 시간 ÷ 8, 원 단위 HALF_UP 1회, 실단가 없으면 표준(`REAL_RATE_FALLBACK`) | 실단가 pgcrypto(Step 14) |
| 요율 | `/rates` 초안 → EXEC 승인(등록 · 수정자 ≠ 승인자 `CST-403-001`) · 요율 값은 마이그레이션에 없음 | Redis 요율 캐시 |
| 실행예산 | Rev.0 DRAFT 자동 생성(`sal.contract.signed`, TC-CST-01) · `:submit` · `:approve`(결재자 ≠ 작성 · 수정 · 상신자 `CST-403-002`) · 내 할 일 | 라인 편성 API · `:reject` · 새 Rev · Rev diff · 이익률 사유(BR-CST-002) · 낙찰률 조정안 · WBS 템플릿(TC-CST-02 · 03) |
| EVM · 마감 | `EvmCalculator` · 스냅샷 · 회계기간 `:close`(체크리스트) · `:reopen`(SYSADMIN + 사유) · 인·일 대사 | EVM 일 배치 · 72h 경보 억제 |
| 청구 | `cst.invoice`(발행 뒤 불변 `CST-409-020`, VOID 조건 `CST-409-021`) · 번호 시퀀스 · `cst.invoice.*` 이벤트 | 기성 일정 · D-7 초안 · 준공 증빙(08-IMPL Step 8) · 선금(설계에 없음, 확인 필요) |
| 수금 | `bank_receipt` INSERT 만 · `receipt_allocation` 4-eyes · 역분개 1회 · aging(as_of) A~E · `MatchScorer` 50/30/20 · 제안 → 확정 | 분할 입금 후보(SubsetSum, 08-IMPL Step 10) |
| 독촉 | `V0056` L0 31일 · L1 61일 · L2 91일 초안 멱등 · 결재 뒤 발송 기록 · 자동 발송 없음 | — |
| 통장 | `BankStatementParser`(CSV UTF-8/BOM/CP949 · XLSX · 머리글 자동 · 잔액 검증) · `V0057` bank_line · `BankLineClassifier` 25규칙(대체만 자동 확정) | **거래처 묶음 · 병합(bank_line → BP)** |
| 다통화 · 환산손익 | `V0067` 환율 수동 입력 · 계약 통화 · 외화 원가 전기 · KRW/원통화 두 벌 보기 · `V0073` 외화환산손익(미실현) 원장 행(`FX_REVAL`, 직전 평가 역분개 + 재기록) · 수동 실행 · 월 마감 말일 자동 평가 · 수익성/EVM `fxRevaluationKrw` 칸 | 실현 손익 · 미수 잔액 기준 평가 · 실제 더존 계정 코드 값(회계 담당 입력 · EXEC 승인) |
| 환산손익 전표 · 계정 매핑 | `V0081` 이익 · 손실 계정 매핑(등록 FIN · ADMIN → 승인 EXEC 4-eyes, 결정 뒤 불변 `CST-409-081`, 시드 없음) · `V0082` 전표 기록(SYNCED · FAILED, append-only) · `V0088`(2026-12-04 묶음 AA) 같은 표의 칸 `gain_loss` → `account_role` 로 바꾸고 상대 계정 `COUNTER_ASSET`(외화 계약자산 · 채권)도 같은 규칙으로 매핑 · 스텁 전표가 상대 계정 코드까지 채움, 셋 중 하나라도 없으면 `CST-422-081` FAILED 기록(평가 · 마감은 막지 않음) · Flutter `/cst/fx-account-mappings` 상대 계정 칸 | 실제 더존 Adapter(08-IMPL Step 9) · 외화 부채 상대 계정(평가 대상 생기면 새 값) |
| 병합 | 브랜치 `feat/cst-billing-collection` · Gradle 966 · Vitest 113 실패 0(PROMPT_BIBLE §2) | master 병합(사용자) |

결정 2026-12-03: 환율 입력(`cst:fx:write`) · 외화 원가 전기(`cst:ledger:post-foreign`) · 외화환산손익 평가 실행(`cst:fx-reval:run`)은 FIN · ADMIN 만 한다. PM 은 읽기만(`cst:fx:read` · 프로젝트 `cst:ledger:read`).

사용자 결정 2026-12-04: 월 마감 유효 환율 = **말일 전 7일 안에 확정한 환율**. 평가일(그 달 말일) 이전 마지막 환율이 7일보다 오래되면 월 마감은 409 `CST-409-041` 로 멈춘다. 코드는 이미 이 값이다(`atom.cst.fx.close-rate-max-age-days` 기본 7, `FxRevaluationService`). application.yml 에 같은 값과 결정 주석을 적었다. 화면의 "오래된 환율" 경고 기준도 7일이다.

사용자 결정 2026-12-04(묶음 AA): 환산손익 전표의 상대 계정도 매핑 표로 관리한다. 최소 집합은 `COUNTER_ASSET` 하나다 — 평가 대상이 매출 계약 원통화 전액(받을 돈)뿐이라 상대 계정은 외화 자산 쪽이다. 외화 부채(`COUNTER_LIABILITY`)는 평가 대상이 없어 두지 않았다. 계약부채(선수금)는 K-IFRS 1021 에서 비화폐성 항목이라 환산하지 않는다(⚠️ 원문 확인 필요). 칸 이름을 `side` 로 하지 않은 것은 전표 행의 `side`(DEBIT · CREDIT)와 헷갈리기 때문이다. API 요청은 `accountRole`, 옛 `gainLoss` 도 받는다.

번호: Notion 08-IMPL 번호를 쓴다(2026-11-29 사용자 결정). 청구는 Step 8, 수금은 Step 10, Step 12 는 월 마감 · Step 13 은 수익성 MV 다. README §4-18 제목도 같은 날 Step 8 · 10 으로 고쳤다.

## 3. 용어 정리

| 용어 | 쉬운 뜻 | 어떻게 읽나 |
|---|---|---|
| append-only 원장 | 고치지 않고 더하기만 하는 원가 장부 | 틀리면 REVERSAL(음수) 한 줄 + 새 줄 |
| 인·일 (manday) | 기술자 1명이 8시간 일한 양 | 시간 ÷ 8 |
| 실행예산 (budget revision) | 프로젝트에서 쓸 원가 계획 한 판 | Rev.0, Rev.1 … APPROVED 는 하나(Baseline) |
| EVM | 계획(PV) · 한 일의 가치(EV) · 실제 원가(AC) 비교 | CPI = EV ÷ AC. 1 보다 작으면 원가 초과 |
| 기성 | 계약을 단계별로 나눠 청구하는 것 | 착수 · 중도 · 준공 회차 |
| 선금 | 일을 시작하기 전에 받는 돈 | 뒤 기성에서 정산한다. 지금 설계에 없다 |
| 청구 (invoice) | 세금계산서 1건 | 공급가액 + 부가세 = 합계 |
| 배분 (allocation) | 입금 한 줄을 어느 청구 돈인지 짝짓는 것 | 제안자 ≠ 확정자 |
| aging | 미수를 발행 뒤 지난 날수로 묶은 것 | A 0~30 · B 31~60 · C 61~90 · D 91~180 · E 181+ |
| as_of | 계산 기준일 | 같은 기준일이면 언제나 같은 숫자 |
| BP (business partner) · 거래처 묶음 | 같은 회사의 여러 표기를 한 거래처로 묶은 것 | 묶음 1개 = core.client 1개 이상 + 별칭 여러 개 |
| 낙찰률 | 계약금액 ÷ 견적(또는 예정가격) 비율 | 실행예산 라인을 이 비율로 줄이는 조정안 |
| FX revaluation (외화환산손익) | 외화 계약을 평가일 환율로 다시 환산한 KRW − 계약 때 고정한 KRW | + 면 이익, − 면 손실. 원장에는 원가 부호(손실 = 양수)로 `FX_REVAL` 행 |
| account_role (계정 역할) | 환산손익 전표에서 매핑 행이 맡는 칸 | GAIN 이익(대변) · LOSS 손실(차변) · COUNTER_ASSET 상대 계정(이익이면 차변 · 손실이면 대변) |
| 상대 계정 (counter account) | 손익 행의 반대편에 서는 자산 계정 | 외화 계약자산 · 외화 매출채권. 차변 합 = 대변 합이 되게 한다 |
| 미실현 (unrealized) | 아직 돈이 오가지 않은 평가상 차이 | 평가할 때마다 직전 행을 역분개하고 누계로 다시 쓴다 |

## 4. 법령 · 업무 기준

| 기준 | 내용 | 시스템에서 쓰는 곳 | 확인 상태 |
|---|---|---|---|
| 「부가가치세법」 · 시행령 | 세율 · 전자세금계산서 발급 기한 · 국세청 전송 기한 · 수정세금계산서 사유 | `vat_krw` 검증 · 발행일 경고 · VOID/수정 흐름 | ⚠️ 원문 확인 필요 |
| 영세율 규정 | 해외 용역 등 영세율 적용 조건 | `vat_type=ZERO`(08-IMPL Step 8 계획) | ⚠️ 원문 확인 필요 |
| 「엔지니어링산업 진흥법」 · 엔지니어링사업대가의 기준 | 대가 산정 방식 · 제경비 · 기술료 | SAL 대가 엔진 · 실행예산 라인 구성 | ⚠️ 원문 확인 필요 |
| 엔지니어링 노임단가 · 건설기술인 노임단가 공표(협회) | 등급별 일 단가, 매년 공표 | `rate_table` STD_LABOR(일 단가, ADMIN 입력 · EXEC 승인) | ⚠️ 원문 확인 필요 (어느 공표를 쓰는지 회사 확인) |
| 「국가를 당사자로 하는 계약에 관한 법률」 · 「지방자치단체를 당사자로 하는 계약에 관한 법률」 | 선금 · 기성 대가 지급 · 지급 기한 · 낙찰하한율 | 기성 일정 · 선금 정산 · 낙찰률 조정안 | ⚠️ 원문 확인 필요 |
| 「하도급거래 공정화에 관한 법률」 | 하도급 대금 지급 기한 | 외주 원가 · 지급 예정(후속) | ⚠️ 원문 확인 필요 |
| 「민법」 · 「상법」 소멸시효 | 미수 채권 시효 | aging E 구간 경고 · 독촉 L2 | ⚠️ 원문 확인 필요 |
| 「국세기본법」 · 「법인세법」 장부 보존 | 장부 · 증빙 보존 기간 | 원장 · 청구 · 통장 줄 보존(삭제 금지) | ⚠️ 원문 확인 필요 |
| K-IFRS 1021 외화환산 · 일반기업회계기준 23장 | 화폐성 외화항목 기말 환산 · 환산손익 인식 | `V0073` 외화환산손익(미실현) · 월 마감 말일 평가 · 계정 `FX_REVAL`(새 코드) · `V0081` · `V0088` 더존 계정 매핑(이익 · 손실 · 상대 계정 `COUNTER_ASSET`) | ⚠️ 원문 확인 필요 (평가 대상 = 계약 원통화 전액으로 둠, 미수 잔액 기준인지 회사 확인. 계약자산이 화폐성인지 · 계약부채 제외가 맞는지 회계 담당 확인. 계정 코드 값은 회계 담당이 넣고 EXEC 가 승인 — 최종 확인은 사람) |
| 「개인정보 보호법」 | 개인 명의 입금자명 · 계좌번호 | 계좌 별칭만 · 거래내용 200자 · 개인 이름 별칭 저장 금지 | ⚠️ 원문 확인 필요 |
| 은행 통장 거래내역 내려받기 형식 | CSV(CP949 · UTF-8) · XLSX, 머리글 · 안내 줄 · 합계 줄, 거래내용 글자 수 제한 | `BankStatementParser` · 별칭 잘림 규칙 | 은행별 실제 파일 머리글 확인 필요 |

규칙: 세율 · 기한 · 단가는 Claude 가 기억으로 쓰지 않는다. 원문 · 공표 자료를 확인한 사람이 값을 주면 `rate_table` · 규칙 시드에 `effective_from` 과 근거(법령명 · 공표 기관 · 공표일)를 붙인다. 확인 전 값은 "⚠️ 예시" 로 두고 dev 시드에만 넣는다.

## 5. 결론
1. 원장 · 통장 줄 · 입금 · 배분은 지우지 않는다. 틀리면 역분개 한 줄을 더한다. 발행한 청구의 금액 · 거래처 · 발행일은 DB 가 막는다.
2. 돈이 움직이는 확정(배분 · 예산 결재 · 요율 승인 · 독촉 결재 · 거래처 병합)은 두 사람이 나눠 한다. 제안자는 확정하지 못한다.
3. 미수 · aging 은 기준일 인자로만 계산한다. 화면 위에 기준일을 늘 보인다.
4. 거래처 묶음은 청구의 `client_id` 를 바꾸지 않는다(불변). 묶음은 별도 표의 매핑이고, 병합 · 분리는 이벤트로 쌓아 되돌릴 수 있게 한다.
5. 짝 점수 · 정규화 · 인건비 · 낙찰률 조정은 Python 독립 구현 golden 과 원 단위 · 점수 단위로 같아야 한다.

## 6. 프롬프트 세트

### P1. 현행 업무(As-Is) 인터뷰 질문지

| 역할 | 질문 | 왜 묻나 |
|---|---|---|
| FIN | 세금계산서는 어디서 발행하나요(홈택스 · 더존 · 다른 곳). 발행 뒤 ERP 에 무엇을 옮겨 적나요 | 청구 등록 원천 · `tax_invoice_ref` |
| FIN | 기성 청구 일정은 누가 언제 정하나요. 착수 · 중도 · 준공 비율은 계약마다 다른가요 | 기성 일정 파서(FIXED_PCT · PROGRESS · MILESTONE) |
| FIN | 선금을 받는 계약이 있나요. 선금은 뒤 기성에서 어떻게 빼나요 | 선금 설계 여부 |
| FIN | 준공 기성은 무엇이 있어야 청구하나요(납품 확인 · 검수확인서) | 준공 증빙 가드 |
| FIN | 통장 내역은 어느 은행에서 어떤 파일로 내려받나요. 머리글 줄을 그대로 적어 주세요(값은 빼고) | 파서 머리글 사전 |
| FIN | 한 입금이 여러 청구 합인 경우 · 여러 번 나눠 들어온 경우가 얼마나 되나요 | 분할 후보 · 배분 화면 |
| FIN | 같은 발주처가 통장에 다르게 찍히는 예를 가린 값으로 다섯 개 보여 주세요(㈜ 위치 · 지점명 · 잘림 · 영문) | PartyName 정규화 규칙 |
| FIN | 발주처 대신 다른 이름(관리사무소 · 대표자 개인 · 시공사)으로 입금되는 경우가 있나요 | 별칭 · 개인 이름 처리 |
| FIN | 지금 엑셀에서 거래처를 하나로 묶는 표(별칭표)가 있나요. 누가 고치나요 | 묶음 초기 이관 · 권한 |
| FIN | 미수 독촉은 며칠째에 누가 무엇으로(전화 · 메일 · 공문) 하나요 | 독촉 단계 확인 |
| ADMIN | 배분 · 독촉 결재를 지금 누가 하나요. 두 사람이 나눠 하나요 | 4-eyes 역할 |
| ADMIN | 월 마감은 매달 며칠에 하나요. 마감 뒤 고칠 일이 생기면 어떻게 하나요 | 마감 · 재오픈 |
| PM | 실행예산은 언제 · 누가 짜나요. 계약금액이 견적보다 낮으면 어떻게 줄이나요 | 낙찰률 조정안 · 편성 화면 |
| PM | 예산을 바꾸면 누가 승인하나요. 바꾼 이유는 어디에 적나요 | Rev · 결재 · 사유 |
| PM | 하도급(외주 시험 · 드론 촬영) 비용은 어떻게 원가에 넣나요 | 외주 원가 원천 |
| EXEC | 목표 이익률보다 낮은 예산을 승인할 때 무엇을 보나요 | BR-CST-002 사유 · 전략 코드 |
| EXEC | 수익성 화면에서 꼭 봐야 하는 숫자 세 개는 | 수익성 화면 |
| HR · ADMIN | 기술자 단가표는 어느 공표 자료를 쓰나요. 언제 바꾸나요 | `rate_table` 근거 · 시행일 |

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: docs/process/raw/<날짜>_cst.md (위 질문표 인터뷰 메모), 은행 · 세금계산서 · 기성 엑셀의 머리글 목록(값 없음)
규칙: PROMPT_BIBLE §5-1 형식. 금액 · 거래처 · 입금자 표기 예는 가린 값(합성건설㈜ 처럼). 실제 회사명 · 사람 이름 · 계좌번호 금지.
  세율 · 기한은 "현장 말씀 — 원문 확인 필요". 인터뷰에 없는 단계는 "확인 필요".
만들 것: docs/process/ASIS_CST_BILLING.md (계약 → 기성 일정 → 세금계산서 → 입금 확인 → 배분 → 독촉) ·
  docs/process/ASIS_CST_BUDGET.md (견적 → 실행예산 → 승인 → 원가 집계 → 월 마감). 각 문서에 거래처 표기 변형 표(가린 값) 1개.
끝 조건: 모든 단계에 "누가" · "어디에 적나". 마지막 줄에 확인 필요 항목 수.
```

### P2. 사용자 업무 매뉴얼

| 역할 | 할 일 |
|---|---|
| FIN | 청구 등록 · VOID · 통장 명세 올리기 · 배분 제안 · 출금 계정 확정 · 독촉 초안 · 발송 기록 · 거래처 묶음 제안(구현 예정) |
| ADMIN · EXEC | 배분 확정/반려 · 독촉 결재 · 거래처 병합 확정(구현 예정) · 요율 · 예산 결재(EXEC) |
| PM | 자기 프로젝트 청구 · 미수 보기 · 실행예산 편성 · 상신(편성은 구현 예정) |
| AUDITOR | 원장 · 청구 · 배분 · 병합 이력 조회 |

체크리스트 씨앗:
1. FIN 이 CP949 통장 CSV 를 올리면 읽은 줄 · 입금 줄 · 출금 줄 · 자동 확정 · 사람 확인 수가 보인다.
2. 같은 파일을 다시 올리면 새 줄 0 이다.
3. 미수 화면 기준일을 바꾸면 aging 막대가 다시 계산된다.
4. 짝 후보에 금액 · 이름 · 날짜 점수 내역이 보인다.
5. 자기가 제안한 배분은 확정 버튼이 꺼져 있다(`CST-403-010`).
6. 청구 합계를 넘게 배분하면 `CST-409-025` 가 보인다.
7. 배분을 되돌리면 역분개 한 줄이 생기고 미수가 다시 늘어난다.
8. 발행 청구의 금액을 고치려 하면 `CST-409-020` 이 보인다.
9. 독촉 초안은 본인 결재가 안 된다(`CST-403-011`).
10. 출금 '대체' 줄은 자동 확정, 나머지는 제안만 된다.
11. 같은 회사의 두 표기를 묶음 후보로 보고 근거 · 점수를 확인한다(구현 예정).
12. 병합을 확정한 사람이 7초 안에 되돌리면 원래대로 돌아간다(구현 예정).
13. 병합 뒤 짝 후보 이름 점수가 30 으로 오른다(구현 예정).
14. 이익률이 목표보다 낮은 예산을 상신하면 사유를 요구한다(구현 예정).

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: docs/process/ASIS_CST_*.md, README §4-3 · §4-18, docs/CST_BILLING_COLLECTION_DESIGN.md §10, apps/erp-web/src/features/cst/*.tsx
규칙: PROMPT_BIBLE §5-2 형식. 지금 화면(/cst/receivables · /cst/dunning · 원가 원장 · 회계기간)은 실제 버튼 이름을 쓴다.
  없는 화면은 "(구현 예정)". 확정 · 병합 · 분리는 toast 되돌리기 7초. 발행 청구 · 통장 줄은 되돌리기가 아니라 VOID · 역분개로 적는다.
만들 것: docs/manual/CST_BILLING.md · docs/manual/CST_BUDGET.md
끝 조건: 체크리스트 줄마다 BR-CST-BIL · BR-CST-PTY · BR-CST 번호 또는 "새 규칙 필요". 오류 번호는 grep 'CST-4' modules/cst/src/main 에 있는 것만.
```

### P3. 설계 맞추기

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: docs/manual/CST_*.md, Notion 08(https://app.notion.com/p/3fa6585be6ea8171997fc25cdefe235f) · 08-IMPL(https://app.notion.com/p/3fa6585be6ea81d3b2b8ce7560f491f8),
  docs/CST_BILLING_COLLECTION_DESIGN.md, README §4-3 · §4-18 · §5-19
규칙: 구현과 Notion 이 다른 곳은 구현을 사실로 적고 차이를 표로 남긴다. 예: 짝 점수 Notion 0.55/0.30/0.15 Jaro-Winkler ↔ 구현 50/30/20 bigram Dice,
  aging Notion 30/60/90/120+ ↔ 구현 A~E(0~30 · 31~60 · 61~90 · 91~180 · 181+), 예산 상태 Notion REVIEWED 포함 ↔ 구현 DRAFT · SUBMITTED · APPROVED · SUPERSEDED.
만들 것:
  - docs/CST_BILLING_COLLECTION_DESIGN.md 에 §13 거래처 묶음 · 병합(BR-CST-PTY-001~, 아래 P4-9 기준) 추가
  - docs/CST_BUDGET_DESIGN.md 새로: 편성 · Rev · 결재 · 낙찰률 조정 · 02:00 보정 배치(BR-CST-001 · 002 · 003)
  - 권한표 · 이벤트(cst.budget.drafted · submitted · approved · rejected, cst.party.merged · split) · 멱등 키 · 오류 코드 대역(CST-4xx-04x 묶음, 05x 예산)
끝 조건: 매뉴얼 체크리스트 줄마다 TC-CST 번호. 마이그레이션 번호 계획은 저장소 다음 번호부터(이 브랜치 최대 V0057).
```

### P4-1. Step 1 · 6 원장 · 인건비 전기 · 정정 (끝남 — 다시 만들 때 쓰는 프롬프트)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: README §4-3, V0026 · V0027, LaborCost.java, CostLedgerService
규칙: 원장 쓰기는 CostLedgerService 하나(ArchUnit). hrq.timesheet.confirmed 가 인건비의 유일한 원천.
  인건비 = 일 단가 × 시간 ÷ 8, 나눗셈은 마지막, 원 단위 HALF_UP 1회. 정정 = 직전 리비전 REVERSAL + 새 TIMESHEET 한 트랜잭션,
  멱등 키 timesheetKey:newRevision, 귀속월 CLOSED 면 다음 OPEN 월, 원 행 미도착 CST-409-003 → outbox 재시도.
끝 조건: ./gradlew :modules:cst:test --tests '*CstDomainTest*' --tests '*CstMigrationTest*' --tests '*CstHrqContractTest*' 와
  :apps:erp-server:test --tests '*CstIntegrationTest*' 통과(TC-CST-04 · 05 · 13 · 14, TC-HRQ-010).
```

### P4-2. Step 3 · 11 · 12 요율 승인 · EVM · 월 마감 (끝남 — 다시 만들 때 쓰는 프롬프트)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: README §4-3 · §4-13 · §4-16, V0038 · V0040, EvmCalculator
규칙: 요율은 ADMIN 초안 → EXEC 승인(등록 · 수정자 ≠ 승인자 CST-403-001), APPROVED 행만 계산에 쓴다, 소급 CST-409-008. 요율 값은 시드하지 않는다.
  EVM 경보 기본값은 README §5-19 의 값, EAC 는 반올림 전 CPI. 마감은 체크리스트(인·일 대사 MATCHED 포함), 재오픈은 SYSADMIN + 사유.
끝 조건: ./gradlew :modules:cst:test --tests '*EvmCalculatorTest*' 와 :apps:erp-server:test --tests '*CstIntegrationTest*' 통과(TC-CST-10 · 11 일부).
```

### P4-3. Step 2 · 5 실행예산 편성 · Rev · 결재 API (다음)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: BudgetApproval.java · CstController(budget-revisions GET · :submit · :approve) · BudgetDraftService · V0026 budget_revision/budget_line ·
  08-IMPL Step 2 · 5, docs/CST_BUDGET_DESIGN.md
규칙:
  - 상태: DRAFT → SUBMITTED → APPROVED → SUPERSEDED. 반려는 SUBMITTED → DRAFT(사유 필수). REVIEWED 단계는 P1 답이 있을 때만 더한다.
  - BR-CST-001: DRAFT 만 라인을 고친다. 그 밖은 409(기존 CST-409-005 재사용 여부를 먼저 확인, 새 코드면 CST-409-05x).
  - BR-CST-002: 이익률 = (계약금액 − 예산 BAC) ÷ 계약금액. 목표 이익률(설정 cst.target-margin-pct)보다 낮으면 상신 때 사유 필수(422).
    음수면 사유에 전략 코드 "[STRATEGIC:<코드>]" 필수. 목표 값은 Claude 가 정하지 않는다 — 설정 기본값 없음, 없으면 기동 경고.
  - 새 Rev: APPROVED 판을 복사해 Rev.N+1 DRAFT. 프로젝트당 DRAFT · SUBMITTED 는 하나. 승인 때 이전 APPROVED 는 SUPERSEDED
    (부분 유니크 인덱스 순서 주의 — 이전 판을 먼저 SUPERSEDED 로 flush).
  - Rev diff 라인 키 = wbsCode + costElement + gradeCode. 금액 · 인·일 · 단가 차이와 합계 차이.
  - 결재자 ≠ 작성 · 수정 · 상신자(기존 CST-403-002). 모든 쓰기 If-Match · Idempotency-Key.
만들 것:
  1. V<다음 번호>__cst_budget_edit.sql: budget_revision 에 reject_reason · rejected_by · margin_reason, 권한 cst:budget:update 범위 재확인
  2. domain BudgetRevision(라인 합 · BAC · 이익률 · 전이 판정) · BudgetDiff — 순수 Java, BigDecimal
  3. API PUT /projects/{p}/budget-revisions/{r}/lines · POST …:reject · POST /projects/{p}/budget-revisions(새 Rev) · GET …/{r}/diff?base=
  4. 이벤트 cst.budget.submitted · approved · rejected (projectId · revisionId · revNo · bacKrw · marginPct)
  5. 웹 features/cst BudgetEditorPage: WBS × 라인 AG Grid · 합계는 서버 값 · diff 탭 · 내 할 일 결재
시험: TC-CST-02(목표 미만 사유 없이 상신 422) · TC-CST-03(APPROVED 라인 수정 409) · 상태 전이 전수 · 두 창 동시 저장 → 두 번째 If-Match 실패 ·
  본인 결재 403 · 새 Rev 승인 뒤 APPROVED 1개 · EVM 이 새 Baseline 을 쓰는지.
  ./gradlew :modules:cst:test --tests '*Budget*' 와 :apps:erp-server:test --tests '*CstIntegrationTest*' --tests '*GoldenPathScenarioTest*'
끝 조건: [공통 끝 조건] + 골든 패스의 예산 결재 단계가 SQL 없이 API 로만 지나간다. README §5-19 "실행예산 결재 API 는 아직" 문장 정정.
```

### P4-4. Step 4 낙찰률 조정안 (다음)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: BudgetDraftService(Rev.0 = 견적 인·일 × 단가, 제경비 · 기술료는 라인에 넣지 않음), SalCstContractTest, 08-IMPL Step 4
규칙:
  - 조정안은 자동 적용하지 않는다. Rev.0 초안에 "원안 유지안" 과 "낙찰률 조정안" 두 가지를 보여 주고 PM 이 고른다.
  - ratio = 계약금액(자사 지분 KRW) ÷ 견적 원가 합, scale 10 HALF_UP. 라인 금액 × ratio → 원 단위 HALF_UP.
    반올림 잔차(목표 합 − 라인 합)는 금액이 가장 큰 라인이 흡수한다. 같은 금액이 여럿이면 wbsCode 사전순 첫 라인.
  - 인·일은 바꾸지 않고 금액만 조정할지, 인·일도 줄일지는 P1 답 전까지 설정으로 둔다(기본 = 금액만, README §5 에 적는다).
  - OVERHEAD 는 내부 간접비 배부율로만, TECH_FEE 는 넣지 않는 것이 기본(현업 확인 필수 — 08-IMPL 함정).
  - 낙찰하한율 · 예정가격 규정은 계산에 쓰지 않는다(법령 표 ⚠️). 계약금액은 sal.contract.signed payload 값만 쓴다.
만들 것: domain BidRatioAdjuster(순수) · tools/cst_budget_golden_gen.py(Python Decimal 독립 구현) · golden/budget/bid_ratio_golden.json ·
  GET /projects/{p}/budget-revisions/{r}/bid-ratio-proposal · POST …:apply-bid-ratio(DRAFT 만)
시험: 합성 픽스처 10종(낙찰률 · 라인 수 · 동률 최대 라인 · 1원 잔차 · 지분 공동도급) 잔차 0원 · Java = Python ·
  DRAFT 아닌 판 적용 409. ./gradlew :modules:cst:test --tests '*BidRatio*'
끝 조건: [공통 끝 조건] + python tools/cst_budget_golden_gen.py 재생성 diff 0.
```

### P4-5. Step 6 02:00 누락 보정 배치 (다음)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: README §5-19("일 02:00 보정 배치 미구현"), TimesheetListener · CostLedgerService · core.processed_event, 08-IMPL Step 6
규칙:
  - 목적: 실시간 리스너가 놓친 확정 타임시트(outbox DLQ · 장애 중 확정)를 다시 전기한다. 새 계산 규칙을 만들지 않는다 — 리스너와 같은 서비스 · 같은 멱등 키.
  - 원천: hrq::api 에 "기간 안 확정 · 정정 리비전 목록" 읽기 조회가 없으면 hrq 모듈에 더한다(HRQ 소유). DB 직접 조회 금지(모듈 경계).
  - 범위: 기본 지난 7일(설정). 이미 원장에 같은 키가 있으면 건너뛴다. CLOSED 월 귀속분은 기존 규칙대로 다음 OPEN 월.
  - 실행: Asia/Seoul 02:00 cron(설정). 여러 인스턴스는 ShedLock 전이라 pg_try_advisory_lock 으로 하나만. 실행 기록 표에 시작 · 끝 · 대상 · 전기 · 건너뜀 · 오류 수.
  - 수동 실행 API 는 SYSADMIN 만, 기간 상한 31일.
만들 것: V<다음 번호>__cst_backfill_run.sql(cst.backfill_run, append-only) · LedgerBackfillJob · POST /api/v1/cst/ledger:backfill?from&to · 내 할 일 "보정 오류"
시험: 리스너 꺼진 상태 확정 3건 → 배치 1회 3행 · 2회 연속 실행 행 수 동일(멱등) · 정정 리비전 REVERSAL + 새 행 · 마감 월 → 다음 OPEN 월 ·
  두 인스턴스 동시 실행 하나만. ./gradlew :apps:erp-server:test --tests '*CstBackfill*'
끝 조건: [공통 끝 조건] + 실행 기록 1행에 건수 합 = 대상 수.
```

### P4-6. Step 8 기성 일정 · 청구 (청구 등록 끝남 — 다음은 기성 일정 · 준공 증빙)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: cst.invoice · BillingService(발행 · VOID), sal.contract.signed payload, rpt.report.delivered, 08-IMPL Step 8, P1 의 기성 · 선금 답
규칙:
  - 끝난 것: 청구 발행(INV-연도-일련) · 발행 뒤 불변 · VOID 조건 · tax_invoice_ref(전자세금계산서 승인번호, 선택). 국세청 직접 연동은 하지 않는다.
  - 기성 일정: FIXED_PCT(비율은 계약 값, 예시 비율을 코드에 넣지 않는다) · PROGRESS(EV 진척) · MILESTONE(이벤트). 비율 → 금액은 마지막 회차가 잔차 흡수.
  - 기성 누계 > 계약금액이면 거부(CST-422-008 계획 — 코드에 없는지 grep 후 사용). 준공 회차는 rpt.report.delivered 또는 검수확인서 첨부 필수(CST-422-009 계획).
  - 부가세: 공급가액 × 세율, 원 미만 절사(08-IMPL). 세율 값은 rate 규칙 시드(effective_from · 근거)로 두고 코드 상수로 쓰지 않는다. 영세율은 vat_type=ZERO.
  - 발행 기한 경고(공급 시기 기준)는 원문 확인 전까지 "경고만, 막지 않음".
  - 선금: P1 에서 "있음" 이 확인되면 별도 프롬프트로 나눈다(선금 청구 · 기성마다 정산 차감 · 미정산 잔액). 확인 전에는 만들지 않는다.
  - 청구 초안은 D-7(설정) 07:00 배치로 만들고, 발행은 FIN 이 한다(자동 발행 없음).
만들 것: V<다음 번호>__cst_billing_schedule.sql(billing_schedule · installment, 불변 규칙) · BillingScheduleParser · 초안 배치 · API · 웹 프로젝트 청구 탭
시험: TC-CST-06(누계 초과 거부) · TC-CST-07(준공 증빙 없이 거부) · 잔차 마지막 회차 · 영세율 · 배치 2회 멱등.
  ./gradlew :modules:cst:test --tests '*BillingSchedule*' 와 :apps:erp-server:test --tests '*CstBillingIntegrationTest*'
끝 조건: [공통 끝 조건] + 합성 계약 10건 일정 = Python 독립 계산(tools/cst_billing_golden_gen.py 에 schedule 절 추가).
```

### P4-7. Step 10 수금 · 배분 · aging · 독촉 · 명세 업로드 · 통장 줄 원장 (끝남 — 다시 만들 때 쓰는 프롬프트)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: docs/CST_BILLING_COLLECTION_DESIGN.md §2 · §3 · §9 · §12, V0052 ~ V0057, MatchScorer · AgingBucket · PartyName · BankStatementParser · BankLineClassifier
규칙: BR-CST-BIL-001~008 그대로. 점수 = 금액 50(합계) 또는 35(공급가액) + 이름 bigram Dice × 30(포함이면 30) + 날짜 20/10/5, 90 이상 자동 후보.
  파서: CSV UTF-8 · BOM · CP949, 구분자 자동, XLSX 첫 시트, 행 20만 · 열 64 상한, 머리글 = 앞 20줄 중 일치 많은 줄, 줄 키 = sha256(파일)[:16]:줄번호,
  잔액 검증은 보고만. 계좌번호 원문 · 직원 이름 매칭 금지. 분류는 시제품 25규칙 순서 그대로, '대체'만 자동 확정.
끝 조건: bash build-logs/run_stage2_tests.sh(공통 머리말 13번 방식) → build-logs/stage2_result.txt done 줄 · 실패 0.
```

### P4-8. 분할 입금 후보 (다음 — 08-IMPL Step 10 남은 부분)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: /allocations/candidates · 08-IMPL Step 10(SubsetSum, TC-CST-08)
규칙: 입금 1건 = 같은 거래처 묶음 미수 청구 N건 합(N ≤ 5, 설정)인 조합만 후보. 조합 수 상한(설정)을 넘으면 계산을 멈추고 "후보 너무 많음".
  자동 확정 없음. 제안은 한 번에 N 개 배분 줄, 확정도 묶음 단위(일부만 확정 금지).
만들 것: domain SubsetSumCandidates(순수, BigDecimal 아닌 long 원 단위) · candidates 응답에 splitCandidates[] · 제안 묶음 id
시험: TC-CST-08(입금 1 = 청구 2 합 → 후보 → 확정 → 두 건 settled) · 같은 합 조합 2개면 둘 다 보이고 점수 순 · 상한 초과.
끝 조건: [공통 끝 조건] + Python 독립 구현 사례 8건과 같은 후보 목록.
```

### P4-9. 거래처 묶음 · 병합 (다음 — 이 모듈의 첫 번째 남은 일)

P4-9 는 여섯 단계(a~f)로 나눈다. 한 단계 = 한 커밋.

#### P4-9a. PartyName 정규화 규칙 BR-CST-PTY 설계 + 도메인

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: PartyName.java(지금: 법인 표기 10종 제거 + 숫자 · 영문 · 한글 외 제거 + 소문자), docs/process/ASIS_CST_BILLING.md 의 표기 변형 표(가린 값),
  tools/cst_billing_golden_gen.py normalize()
규칙: 규칙은 순서가 있는 표다. 각 규칙에 번호 · 설명 · 예(합성) · 시행일을 둔다. 규칙을 더해도 지금 golden 16건 점수가 바뀌면 바뀐 사례를 목록으로 내고 멈춘다(사람 확인).
  BR-CST-PTY-001 Unicode NFKC 로 전각 · 호환 문자를 펼친다(㈜ → (주), 전각 괄호 · 숫자 · 영문).
  BR-CST-PTY-002 법인 표기 제거: 지금 10종 + 현장에서 확인된 것만 추가(후보: 합자회사 · 합명회사 · 협동조합 · 각종 법인 접두, 깨진 형태 "주)" "(주" — 각각 P1 근거 필요).
  BR-CST-PTY-003 영문 법인 표기 제거(Co. · Ltd. · Inc. · Corp. — 단어 경계에서만), 영문 소문자.
  BR-CST-PTY-004 공백 · 기호 제거(지금 규칙).
  BR-CST-PTY-005 지점 · 사업장 꼬리(지점 · 지사 · 본점 · 본사 · 영업소 · 현장 · 관리사무소)는 지우지 않고 branch 속성으로 떼어 둔다.
                 본체 이름이 같아도 branch 가 다르면 "같은 묶음 후보" 일 뿐, 자동으로 같다고 하지 않는다.
  BR-CST-PTY-006 통장 거래내용의 앞뒤 구분어(입금 경로 · 은행 약칭 · 날짜 숫자)는 은행별 규칙표로만 지운다. 규칙표는 실제 명세 머리글 · 가린 예로 확인한 것만 넣는다.
  BR-CST-PTY-007 잘림 의심: 통장 표기(정규화)가 거래처 이름의 앞부분과 같고 길이가 은행 글자 수 제한(설정, 은행별 확인 필요)과 같으면 "잘림 의심" 근거를 단다.
  BR-CST-PTY-008 개인 이름으로 보이는 표기(사람 확인 표시)는 묶음 · 별칭에 저장하지 않는다. 건별 배분만.
  BR-CST-PTY-009 사업자등록번호(core.client.biz_reg_no)가 같은 두 거래처는 가장 강한 근거다. 그래도 자동 병합은 하지 않는다.
  BR-CST-PTY-010 정규화 결과가 2자 미만이면 이름 점수 0(지금 MatchScorer 와 같게).
만들 것: PartyName.normalize 는 호환 유지, 새 PartyName.parse(raw) → {core, branch, flags[TRUNCATED_SUSPECT, PERSON_LIKE, LEGAL_REMOVED…]} ·
  PartyRules(규칙 순서 · 시행일) · 설계서 §13 표. Python normalize/parse 를 tools/cst_billing_golden_gen.py 에 따로 구현(Java 를 옮기지 않는다).
시험: 규칙마다 합성 사례 3개 이상 · NFKC · 단어 경계(“Cobalt” 의 Co 는 안 지운다) · 기존 16건 점수 불변.
  ./gradlew :modules:cst:test --tests '*PartyName*' --tests '*BillingMatchGoldenTest*'
끝 조건: [공통 끝 조건] + Java parse = Python parse(합성 사례 전부).
```

#### P4-9b. 묶음 · 별칭 · 병합 이벤트 스키마

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: P4-9a 결과, V0052(cst.invoice.client_id 불변 CST-409-020), V0057 bank_line, core.client
규칙:
  - 청구 · 입금 · 통장 줄의 원래 값은 바꾸지 않는다. 묶음은 매핑이다. core.client 행 자체의 병합은 SAL Step 3 CRM 일이라 여기서 하지 않는다.
  - cst.party_group(id, display_name, created_*) — 묶음 1개.
  - cst.party_group_member(group_id, client_id) — 현재 상태 표. client 하나는 묶음 하나에만(UNIQUE client_id).
  - cst.party_alias(group_id, alias_core, alias_branch, source BANK_TEXT|MANUAL, first_seen_line_id) — 정규화 값 기준 UNIQUE(alias_core, alias_branch).
  - cst.party_event(id, op MERGE|SPLIT|ALIAS_ADD|ALIAS_REMOVE|UNDO, payload jsonb, reason, proposed_by, confirmed_by, undo_of, created_at) — INSERT 만(트리거, DELETE · UPDATE 거부).
    현재 상태 표는 이벤트를 적용한 결과이고, 이벤트를 처음부터 다시 적용하면 같은 상태가 나와야 한다(재구축 함수).
  - 4-eyes: proposed_by ≠ confirmed_by(CHECK). UNDO 는 원 이벤트 1개에 1회(UNIQUE undo_of).
  - 오류 코드: CST-409-04x(불변 · 중복 UNDO) · CST-403-04x(본인 확정) · CST-422-04x(개인 이름 별칭 · 빈 사유). 쓰기 전에 기존 코드와 겹치지 않는지 grep.
만들 것: V<다음 번호>__cst_party_group.sql (+ 권한 cst:party:read(FIN · ADMIN · EXEC · AUDITOR) · cst:party:propose(FIN) · cst:party:confirm(ADMIN · EXEC)) ·
  재구축 함수 cst.party_rebuild() · tools/gen_role_permission_seed.py 갱신
시험: BillingMigrationTest 옆에 PartyMigrationTest — 이벤트 UPDATE/DELETE/TRUNCATE 거부 · 본인 확정 거부 · UNDO 2회 거부 · 재구축 = 현재 상태 · 권한 시드 행 수.
끝 조건: [공통 끝 조건] + MigrationBaselineTest(새 번호 > 기준선 최대).
```

#### P4-9c. 후보 생성 · 사람 확정 병합/분리 · 되돌리기 · 감사

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: P4-9a · 9b, BillingService(쓰기 진입점 하나 규칙), core 감사 로그(해시 체인)
규칙:
  - 후보: 같은 core 이름 · bigram Dice ≥ θ(설정, 첫 값은 P4-9e 측정 뒤 정한다) · 사업자번호 같음 · 통장 표기가 이미 별칭. 후보마다 점수와 근거
    (어느 규칙 · 어느 글자 · 사업자번호 일치 · 잘림 의심 · branch 차이)를 함께 돌려준다.
  - 자동 병합 금지. 후보 → FIN 제안(사유) → ADMIN · EXEC 확정. 확정 직후 7초 toast 되돌리기 = 확정자가 UNDO 이벤트를 즉시 기록.
    그 뒤 되돌리기는 SPLIT 제안 → 확정(4-eyes).
  - 이미 확정된 배분 · 독촉은 바꾸지 않는다. 병합 · 분리는 "다음 후보 계산" 부터 영향이 있다. 응답에 영향 범위(미배분 입금 수 · 미수 청구 수)를 보인다.
  - 감사 로그: 전 · 후 묶음 구성 · 사유 · 제안자 · 확정자. payload 에 거래내용 원문을 넣지 않는다(별칭 정규화 값만).
  - 이벤트: cst.party.merged · cst.party.split(groupId · clientIds · aliasCount) — 소비자는 아직 없다(계약만).
만들 것: PartyGroupService(쓰기 진입점 하나, ArchUnit 규칙 추가) · API
  GET /api/v1/cst/party-groups?q= · GET /party-groups/candidates?minScore= · POST /party-groups:propose-merge · :propose-split · :propose-alias ·
  POST /party-proposals/{id}:confirm|reject · POST /party-events/{id}:undo · GET /party-groups/{id}/history — 모두 Idempotency-Key, 확정은 If-Match ·
  내 할 일 수신함 "거래처 묶음 확정"
시험: 제안 → 다른 사람 확정 → 묶음 1개 · 본인 확정 403 · UNDO 뒤 상태 = 병합 전 · UNDO 두 번 409 · 같은 제안 재전송 replayed ·
  분리 뒤 별칭이 원래 거래처로 · 감사 행 2개(제안 · 확정) · 이벤트 payload 에 원문 없음.
  ./gradlew :apps:erp-server:test --tests '*CstPartyIntegrationTest*' --tests '*ArchitectureRulesTest*' --tests '*PermissionScopeDeclarationTest*'
끝 조건: [공통 끝 조건].
```

#### P4-9d. 매칭 점수 이름 30점이 묶음을 쓰게 + golden 갱신

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: MatchScorer.nameScore(clientName, payerText), tools/cst_billing_golden_gen.py, golden/billing/match_golden.json
규칙:
  - 새 이름 점수 = max( 지금 방식(청구 거래처 이름 ↔ 통장 표기), 같은 묶음의 다른 거래처 이름 ↔ 통장 표기, 확정 별칭 일치면 30 ).
  - 금액 50/35 · 날짜 20/10/5 · 자동 후보 90 은 바꾸지 않는다.
  - MatchScorer 는 순수 도메인으로 남긴다. 묶음 조회는 서비스가 해서 이름 목록 · 별칭 목록을 인자로 넘긴다(새 오버로드, 기존 메서드 유지).
  - 후보 응답에 이름 점수 근거(어느 이름 · 별칭이 이겼나)를 더한다.
  - golden: 기존 16건은 묶음 없음 = 지금과 같은 점수여야 한다. 새 사례(별칭 일치 · 묶음 다른 이름 · branch 차이 · 잘림 의심 · 개인 이름) 8건 이상을 Python 에 따로 구현해 더한다.
만들 것: MatchScorer.score(…, PartyContext) · BillingService 후보 계산 수정 · golden 갱신 · 설계서 BR-CST-BIL-008 문장 갱신
시험: ./gradlew :modules:cst:test --tests '*BillingMatchGoldenTest*' (16 + 새 사례 전부 일치) 와 :apps:erp-server:test --tests '*CstBillingIntegrationTest*'
끝 조건: [공통 끝 조건] + python tools/cst_billing_golden_gen.py 재생성 후 git diff 가 새 사례만.
```

#### P4-9e. 합성 거래처 표기 200건 정밀도 · 재현율 시험

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: P4-9a 규칙표, 후보 생성 로직(P4-9c)
규칙:
  - 합성만. 실제 거래처 이름 · 실제 통장 표기를 쓰지 않는다. 회사 이름은 "합성", "가상", "예시" 류 음절 조합으로 만든다.
  - tools/cst_party_synth_gen.py(seed 고정): 합성 회사 40개 내외 × 변형(법인 표기 위치 · 괄호 · 전각 · 공백 · 지점 · 잘림 · 영문 표기 · 한 글자 오타)으로 표기 200건,
    헷갈리게 하는 다른 회사(이름 일부만 같음 · 업종 꼬리만 다름) 포함. 정답 = 표기별 회사 id. 출력 modules/cst/src/test/resources/golden/billing/party_synth_200.json.
  - 측정: 쌍 단위(같은 회사 쌍을 후보로 냈나). θ 를 여러 값으로 돌려 표 | θ | 정밀도 | 재현율 | 거짓 후보 수 | 놓친 쌍 수 | 를 출력한다.
  - 목표 수치는 Claude 가 정하지 않는다. 첫 측정을 기준선으로 build-logs 에 남기고, 시험은 "기준선보다 나빠지면 실패" 로만 건다. θ 기본값은 FIN 과 정한다.
  - 규칙별 기여(규칙 하나를 끈 결과)도 출력한다 — 어떤 규칙이 무엇을 잡는지 보이게.
만들 것: 생성기 · PartySynthPrecisionTest(Java) · 같은 측정을 Python 으로도 출력해 두 값이 같은지 비교
시험: ./gradlew :modules:cst:test --tests '*PartySynthPrecisionTest*' — 표를 표준 출력과 build/reports 에 남긴다.
끝 조건: [공통 끝 조건] + 표가 README §4-18 에 붙어 있고 "합성 200건 · seed · 날짜" 가 함께 적혀 있다.
```

#### P4-9f. 거래처 묶음 화면

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: P4-9c API, apps/erp-web/src/features/cst/CstReceivablesPage.tsx(패널 방식), 내 할 일 수신함
규칙: 새 화면 /cst/parties. 왼쪽 묶음 목록(검색), 가운데 후보(점수 · 근거 칩), 오른쪽 이력(이벤트 · 되돌리기). FIN 은 제안만, ADMIN · EXEC 는 확정.
  본인 제안 건은 확정 버튼 대신 "본인 제안". 확정 뒤 sonner toast 되돌리기 7초. 통신이 끊기면 제안 · 확정 버튼을 끈다. 400px 폭 가로 넘침 없음.
만들 것: CstPartiesPage · parties.test.tsx(후보 → 제안 · 본인 제안 버튼 꺼짐 · 되돌리기 호출 · 근거 칩 표시) · 메뉴 CST › 거래처 묶음
끝 조건: apps/erp-web 에서 npm run typecheck && npm test 통과. 화면 캡처 1장(합성 자료).
```

### P4-10. master 병합 준비 (사람이 병합 — Claude 는 준비만)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: git log --oneline master..feat/cst-billing-collection, db/migration-baseline.txt, README §2-1 규칙 4(번호 충돌 시 나중에 합치는 쪽이 다음 번호)
규칙: 병합 · push · 기준선 갱신 실행은 하지 않는다. 명령과 확인 목록만 만든다.
만들 것: build-logs/MERGE_PREP_CST_<날짜>.md
  1) master 에 이 브랜치 번호(V0052~ 이후)와 겹치는 마이그레이션이 있는지: git diff --name-only master...HEAD -- '*db/migration*' 와 master 쪽 목록 비교
  2) 겹치면 이 브랜치 파일을 다음 번호로 바꾸는 계획(파일 이름 · 시험 · 문서 안 번호 모두)
  3) 사람이 돌릴 명령: git fetch · git merge origin/master(브랜치에서) · 전체 시험(공통 머리말 13번 방식, 스크립트 --tests 를 전체로) · npm run typecheck && npm test ·
     ./gradlew :apps:erp-server:test --tests '*MigrationBaselineTest*' -PupdateMigrationBaseline(릴리스 직전에만)
  4) PR 설명 초안: 바뀐 BR(BIL · PTY · 예산) · TC · 마이그레이션 번호 · 남은 것 · 시험 수
끝 조건: 사람이 붙여 넣기만 하면 되는 명령 목록과 PR 설명 초안. 실행한 명령은 읽기 명령(git log · diff · ls)뿐.
```

### P5. golden · 시험 프롬프트

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: tools/cst_billing_golden_gen.py · (새) tools/cst_budget_golden_gen.py · tools/cst_party_synth_gen.py, modules/cst/src/test/resources/golden/
규칙: Python 은 Decimal · 정수 원 단위로 독립 구현. Java 코드를 보고 옮기지 않는다(설계서 규칙 문장만 보고 짠다). 합성 자료만.
만들 것(사례를 더할 때):
  - 경계값: aging 30 · 31 · 60 · 61 · 90 · 91 · 180 · 181일, 발행 전 입금(날짜 0점), 공급가액만 입금(35), 이름 2자 미만(0), 인건비 1시간 · 0.5시간 · 단가 0
  - 금액: 부가세 절사 · 기성 잔차 마지막 회차 · 낙찰률 잔차 최대 라인 · 역분개 뒤 미수
  - 불변 트리거: 원장 · invoice · bank_receipt · receipt_allocation · bank_line · dunning_notice · party_event UPDATE/DELETE/TRUNCATE
  - 권한 · 4-eyes: 배분 · 예산 · 요율 · 독촉 · 병합 본인 확정 403, PM 다른 프로젝트 청구 403
  - 멱등: 같은 명세 재업로드 0줄 · 같은 Idempotency-Key 제안 replayed · 이벤트 두 번 수신 1회 처리 · 보정 배치 2회
  - 동시성: 같은 청구 두 배분 동시 확정 → 합계 초과 하나 거부(청구 행 잠금) · 같은 묶음 병합/분리 동시 확정 → 하나만
끝 조건: 각 생성기 재실행 diff 0 · bash build-logs/run_stage2_tests.sh(--tests 를 이 목록으로) done 줄 · 실패 0.
```

### P6. 현장 시험 · 피드백

20분 체크리스트:
1. 합성 통장 CSV(CP949)를 올리고 줄 수 · 잔액 불일치 경고를 본다.
2. 미수 화면 기준일을 지난달 말일로 두고 aging 막대를 본다.
3. 짝 후보 하나를 골라 배분을 제안한다.
4. 다른 계정으로 확정한다. 본인 계정으로는 확정 버튼이 꺼진 것을 본다.
5. 배분 하나를 되돌리고 미수가 다시 늘어난 것을 본다.
6. 출금 줄 하나의 계정을 확정한다.
7. 독촉 초안을 만들고 다른 계정으로 결재한다.
8. (구현 뒤) 같은 회사 두 표기를 묶음으로 제안 · 확정하고 7초 안에 되돌린다.
9. (구현 뒤) 묶음 뒤 짝 후보 이름 점수가 바뀐 것을 본다.

피드백 질문:
- 통장 파일이 한 번에 읽혔나요. 안 읽힌 은행 · 형식이 있나요.
- 짝 후보 점수 근거만 보고 맞는 짝을 고를 수 있었나요.
- 거래처 묶음 후보 중 틀린 것(다른 회사인데 묶자고 한 것)이 있었나요. 어떤 표기였나요(가린 값).
- 독촉 단계 날짜(31 · 61 · 91일)가 실제 일과 맞나요.
- 실행예산 화면에서 낙찰률 조정안과 원안 중 무엇을 고르겠나요. 왜 그런가요.

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: docs/manual/CST_*.md 체크리스트, 위 9줄 · 질문 5개
규칙: PROMPT_BIBLE §5-6 형식. 실제 통장 · 세금계산서 파일은 현장 PC 에서만 열고 시제품 저장소 ~/atom_erp/tools/pii_sanitize.py 절차로 가린 뒤에도 저장소에 올리지 않는다.
만들 것: docs/pilot/CST_<날짜>.md (준비 · 체크리스트 · 피드백 표 · 한계: 자동 발송 없음 · 국세청 연동 없음 · 묶음 구현 전 · 선금 없음)
끝 조건: 체크리스트 9줄 이하, 줄마다 TC-CST 번호.
```

## 7. 근거
- README.md §1 · §2-1(다음 번호 규칙, 이 브랜치 최대 V0057) · §4-3 · §4-13 · §4-15 · §4-16 · §4-17 · §4-18 · §5 19번 · §6 골든 패스(이음새 3 · 4 · 5) · §7 "CST 다음"
- docs/CST_BILLING_COLLECTION_DESIGN.md (BR-CST-BIL-001~008, §9 독촉 · 분류, §12 명세 업로드)
- docs/PROMPT_BIBLE.md §5-0 · §5-5-8 · §6(시제품 집계 — 배경으로만)
- Notion 08 https://app.notion.com/p/3fa6585be6ea8171997fc25cdefe235f · 08-IMPL https://app.notion.com/p/3fa6585be6ea81d3b2b8ce7560f491f8 (Step 0~14, Step 2 · 4 · 5 · 6 · 8 · 10 문구, 2026-10-18 판)
- 코드: modules/cst/src/main/resources/db/migration/cst/V0026 · V0027 · V0038 · V0040 · V0052~V0057 · domain(billing · budget · dunning · evm · ledger · reconcile · shared) ·
  CstController · BillingController · DunningController · CstInboxController · tools/cst_billing_golden_gen.py · build-logs/run_stage2_tests.sh ·
  git log: b153ea7 · b20a29c · 3dd7f20 · 282e165 · 376e8c1 · 5ab3fb8

한 줄 요약: CST 는 나간 돈과 들어올 돈을 지우지 않는 장부와 두 사람 확정으로 관리하고, 다음 일은 청구를 건드리지 않는 매핑 표로 거래처 표기를 사람이 묶게 한 뒤 그 묶음을 짝 점수에 쓰는 것이다.
