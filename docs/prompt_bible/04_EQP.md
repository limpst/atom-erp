# EQP 장비 관리 — 프롬프트 세트
# EQP Equipment Management — prompt set

작성 2026-11-29 · 근거 README §4-5 · §4-12(측정 추적) · §4-14 · §4-16 · §5-21 · §7, Notion 04 · 04-IMPL (Step 0~14), 코드 `modules/eqp/`

## 1. 배경 설명

- 안전진단 보고서의 숫자는 장비로 잰다. 슈미트해머 반발경도 · 초음파 속도 · 철근 피복 · 균열폭 · 기울기가 그렇다.
- 장비가 교정 유효기간 밖이면 그 장비로 잰 값은 근거가 약하다. 발주처 · 검토 단계에서 지적된다.
- EQP 는 장비 대장 · 검교정 성적서 · 예약 · 반출/반납 · 고장 · 드론 비행 기록을 맡는다.
- 다른 모듈과 주고받는 것:
  - FLD 는 측정값을 저장할 때 `CalibrationValidityPort` 로 판정하고 `MeasurementTracePort.recordTrace` 로 추적 행을 남긴다.
  - RPT · QAR 는 검교정이 끝난 장비로 잰 값을 찾는다(QAR AUTO-CHECK).
  - CST 는 `eqp.equipment.returned` 를 받아 장비 사용료를 원장에 1회 적는다.
  - HRQ 의 드론 조종자 자격은 아직 스텁 포트로 받는다.

## 2. 현황

| 구분 | 끝난 것 (README §4-5 · §4-12 · §4-14 · §4-16 근거) | 남은 것 (README §5-21 · §7 · 04-IMPL 근거) |
|---|---|---|
| 스키마 | `V0012` 14개 표(equipment_type · calibration_rule · equipment · calibration · calibration_override · reservation · checkout · fault · drone 3표 등) · `V0013` 유형 11종 · 규칙 ⚠️ 예시 · 권한 31건 | depreciation · fault_repair 상세 · 교정 일정 표 |
| 측정 추적 | `V0014` measurement_trace(INSERT ONLY 트리거 · (source_module, source_id) 멱등) · `MeasurementTracePort.recordTrace`(MANDATORY) — FLD 작업 때 추가 | GET /trace/measurements/{id} · RPT equipment-sheet(Step 9 나머지) |
| 판정 | `CalibrationValidityService` 단일 진입점(폐기 · 고장 · 키트 자식 · 교정 비대상 · FAIL · Override) | 교정 FAIL 소급 영향(Step 10) |
| 예약 | daterange + `no_double_booking` EXCLUDE · 장비 행 잠금 · 대체 장비 상위 3 · 승인 · 취소 | EXPIRED/OVERDUE 배치 · 지연 반납 알림 |
| 반출 · 반납 | QR 검증 · clientOpId 재전송 · 앤빌 80±2(⚠️ 예시) · sync_conflict 202 · 반납 일수(KST 양 끝 포함) · 이상 시 fault + BROKEN | 수리 흐름(IN_REPAIR → CLOSED) |
| QR | `eqp1.{code}.{epoch}.{HMAC 16자}` · 장비별 키 · 회전 시 옛 라벨 403 · ZPL | NFC UID · Redis 캐시 |
| 스캔 | 매일 00:10 KST due-soon(D-60 · 30 · 7 · 0) · expired 1회 · notification_log 멱등 | 알림 채널 연결 · ShedLock |
| 드론 | 기체 보험 · 비행승인 구역(jsonb) · 비행로그 구역 이탈 표시 · `PilotQualificationPort` 스텁(Fail-closed 플래그) | hrq::api 조종자 자격 실제 연결 · PostGIS ST_Within |
| Override | QA 예외 양 끝 포함 7일 · 요청자 ≠ 승인자(V0044) | — |
| CST | `eqp.equipment.returned` → CST EQUIP_USE 원장(EqpCstContractTest) | 감가상각 · 더존(Step 12) |
| 시험 | TC-EQP-001 · 002 · 003 · 004 · 006 · 007 · 008 · 010 · 011 · 012 | TC-EQP-005(FAIL 소급) · 009(감가상각) |
| 웹 | 장비 목록 · 예약 화면 · 교정 상태 읽기 API | 교정 캘린더 · 추적성 화면 · 가동률(Step 13) |
| 이관 | — | 엑셀 대장 일괄 이관(Step 4) |

## 3. 용어 정리

| 용어 | 쉬운 뜻 | 어떻게 읽나 |
|---|---|---|
| 검교정 (calibration) | 공인 교정기관이 장비 오차를 확인하고 성적서를 낸 일 | calibration 행 1개 = 성적서 1장 |
| 교정 성적서 | 교정기관 · 인정번호 · 교정일 · 불확도 · 결과가 적힌 문서 | cert_no · lab_accreditation_no · cert_sha256 |
| KOLAS | 국가 교정기관 인정 제도 | lab_accreditation_no 칸에 인정번호 |
| next_due_on | 이 날까지 유효한 마지막 날 | 다음 날부터 무효 |
| result | 교정 결과 PASS · LIMITED · FAIL | FAIL 이면 장비 BROKEN |
| CalibrationValidityPort | "이 장비로 이 날 잰 값이 유효한가" 를 답하는 공개 API | 모든 판정은 여기 한 곳 |
| Override | 만료 장비를 QA 가 사유를 적어 잠시 쓰게 하는 예외 | 양 끝 포함 최대 7일, 요청자 ≠ 승인자 |
| 키트 (kit) | 본체 + 교정 대상 부속 묶음 | 자식 하나라도 무효면 부모 반출 불가 |
| 앤빌 검증 | 슈미트해머를 기준 앤빌에 쳐서 사용 전 값 확인 | 기준값 · 허용폭은 calibration_rule 의 pre_use_check |
| measurement_trace | 측정값 1건과 그때 판정 근거를 묶은 불변 행 | basis = CALIBRATION · OVERRIDE · NOT_REQUIRED |
| EXCLUDE 제약 | 같은 장비의 겹치는 기간 예약을 DB 가 거부하는 제약 | 23P01 → 409 EQP-409-002 |
| 소급 영향 (retroactive impact) | 교정 FAIL 이 나왔을 때 직전 유효 교정 이후 측정값을 다시 보는 일 | Step 10, `eqp.calibration.failed` |

## 4. 법령 · 업무 기준

| 기준 | 내용 | 시스템에서 쓰는 곳 | 확인 상태 |
|---|---|---|---|
| 국가표준기본법 · 시행령 | 측정 소급성, 교정기관 인정, 교정 성적서 | calibration 의 lab · 인정번호 · 성적서 | ⚠️ 원문 확인 필요 |
| 교정대상 및 주기 관련 고시(국가기술표준원 계열) | 측정기 종류별 교정 주기 기준 | calibration_rule.interval_months(지금 예시 12 · 6개월) | ⚠️ 원문 확인 필요 |
| 시설물안전법 · 안전점검 및 정밀안전진단 세부지침(국토부 고시) | 점검 · 진단에 쓰는 장비 종류와 검교정 요구 | equipment_type · calibration_required | ⚠️ 원문 확인 필요 |
| 시설물안전법 시행령 | 안전진단전문기관 등록요건 중 장비 보유 기준 | 장비 보유 현황 조회(다음) | ⚠️ 원문 확인 필요 |
| KS 반발경도 시험 방법(슈미트해머) | 앤빌 검증 · 타격 방법 | pre_use_check(지금 예시 80±2) | ⚠️ 원문 확인 필요(표준 번호 포함) |
| KS 초음파 속도 시험 방법 | 측정 방법 · 장비 점검 | NDT-UPV 유형 규칙 | ⚠️ 원문 확인 필요(표준 번호 포함) |
| 항공안전법 · 시행규칙 | 무인비행장치 신고, 조종자 증명, 비행승인(관제권 · 비행금지구역 · 고도) | drone_profile · flight_approval · PilotQualificationPort | ⚠️ 원문 확인 필요 |
| 촬영 관련 규정(군사기지 · 보안시설 항공촬영 허가) | 비행승인과 별도인 촬영 허가 | flight_approval 칸 추가 후보 | ⚠️ 원문 확인 필요 |
| 드론 배상책임보험 | 사업용 기체 보험 가입 | drone_profile 보험 만료 422 | ⚠️ 원문 확인 필요 |
| 법인세법 시행규칙 내용연수 · 감가상각 방법 | 정액 · 정률 · 잔존가 | Step 12 DepreciationCalculator | ⚠️ 원문 확인 필요 |
| 업계 관행: 반출 대장 · 장비 사용일지 | 종이 · 엑셀 대장에 반출자 · 현장 · 반납일 기록 | checkout · 이관 도구 | 확인 필요(현장 인터뷰) |

규칙: 주기 · 허용폭 · 보험 기준을 코드 상수로 넣지 않는다. calibration_rule 처럼 `effective_from` · `legal_basis` 가 있는 행으로 넣는다.
지금 V0013 의 값은 모두 "⚠️ 예시 값" 이다. 확인 뒤 새 번호 마이그레이션으로 새 시행일 행을 더한다.

## 5. 결론

1. 유효성 판정은 `CalibrationValidityService` 한 곳에서만 한다. 예약 · 반출 · FLD 측정 · QAR 검사가 같은 답을 받는다.
2. 판정 기준은 측정일(KST LocalDate)이다. 동기화일 · 저장일이 아니다.
3. 측정 추적 · 교정 이력 · 상태 이력은 지우지 못한다. 장비는 삭제하지 않고 폐기(dispose) 상태로만 둔다.
4. 교정 FAIL 은 과거 측정값을 고치지 않는다. 영향받은 추적 행 목록을 만들고 REVIEW_REQUIRED 표시와 이벤트만 낸다. 판단은 사람이 한다.
5. 만료 예외(Override)는 QA 승인 · 사유 · 최대 7일 · 요청자 ≠ 승인자로 묶는다. 예외 범위를 넓히는 변경은 사용자 결정이다.

## 6. 프롬프트 세트

### P1. 현행 업무(As-Is) 인터뷰 질문지

| # | 대상 역할 | 질문 | 왜 묻나 (설계 결정) |
|---|---|---|---|
| 1 | ADMIN(장비 담당) | 장비 대장은 어디에 있나? 머리글은 무엇인가? | 이관 도구 열 대응(Step 4) |
| 2 | ADMIN | 장비 유형은 몇 종인가? 시드 11종 외에 쓰는 것이 있나? | equipment_type 확정 |
| 3 | ADMIN | 교정은 어느 기관에 맡기나? 성적서는 종이 · PDF 중 무엇인가? | 성적서 첨부 · OCR 필요 여부 |
| 4 | ADMIN | 교정 주기를 무엇으로 정하나(제조사 · 기관 권고 · 내부 규정)? | calibration_rule 출처 칸 |
| 5 | ADMIN | 교정을 보내는 동안 대체 장비를 어떻게 정하나? | 교정 일정 표 · 조건부 예약 |
| 6 | QA | 교정 FAIL 이 나온 적이 있나? 그 장비로 잰 보고서를 어떻게 했나? | 소급 영향 범위 · 알림 대상 |
| 7 | QA | 만료 장비를 예외로 쓴 적이 있나? 누가 허락했나? 며칠이었나? | Override 규칙 확인 |
| 8 | ENG | 반출 · 반납은 어떻게 적나? 반납이 늦으면 누가 아나? | OVERDUE 배치 · 알림 |
| 9 | ENG | 슈미트해머 앤빌 검증을 매번 하나? 값을 어디에 적나? | pre_use_check 입력 위치 |
| 10 | ENG | 현장에서 통신이 끊긴 채 반출한 적이 있나? | 오프라인 반출 · sync_conflict |
| 11 | ENG | 키트(본체 + 프로브 + 배터리) 중 일부만 가져가나? | 키트 자식 판정 |
| 12 | PM | 같은 장비를 두 현장이 원한 적이 있나? 어떻게 정했나? | 예약 승인 · 우선순위 |
| 13 | PM | 드론 비행승인은 누가 어디에 신청하나? 승인서는 어디 두나? | flight_approval 입력 주체 |
| 14 | ENG(조종자) | 조종자 자격증은 회사가 관리하나? | HRQ 자격 종류 추가 |
| 15 | FIN | 장비 사용료를 프로젝트 원가로 어떻게 나누나? | CST EQUIP_DAILY 단가 |
| 16 | FIN | 장비 감가상각은 더존에서 하나? EQP 가 무엇을 넘겨야 하나? | Step 12 범위 |

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]

할 일: EQP 현행 업무 문서를 만든다.
입력: docs/process/raw/<날짜>_EQP.md (위 16개 질문 인터뷰 메모), 장비 대장 · 반출 대장 엑셀의 머리글 목록(값 없음).
규칙:
- PROMPT_BIBLE §5-1 형식 그대로.
- 실제 장비 시리얼 · 교정기관 이름 · 성적서 번호를 적지 않는다. "장비 A" · "교정기관 1" 로 쓴다.
- 교정 주기 · 기준값을 인터뷰에서 들었으면 "현장 진술" 로 적고 원문 확인 목록에 올린다.
만들 것: docs/process/ASIS_EQP.md
  - 업무 묶음 5개: ① 대장 등록 ② 검교정 의뢰 · 성적서 접수 ③ 예약 · 반출 · 반납 ④ 고장 · 수리 ⑤ 드론 비행 준비
  - 예외 흐름: 교정 중 대체 · FAIL 판정 · 반납 지연 · 분실 · 키트 일부 반출
끝 조건: 모든 단계에 "누가" 와 "어디에 적나" 가 있다. 마지막 줄에 "확인 필요 N건".
```

### P2. 사용자 업무 매뉴얼

| 역할 | 할 일 |
|---|---|
| ADMIN | 장비 등록 · 검교정 등록(성적서 첨부) · 라벨 출력 · 폐기 · 대장 이관 |
| QA | Override 승인 · 교정 FAIL 영향 검토 |
| PM | 예약 승인 · 비행승인 등록 · 영향받은 측정 확인 |
| ENG | 예약 요청 · QR 반출 · 앤빌 값 입력 · 반납 · 고장 신고 · 비행로그 업로드 |
| FIN | 장비 사용료 원가 확인 · 감가상각 확인(다음) |

체크리스트 씨앗:

1. ADMIN 이 슈미트해머를 등록한다 → 코드 채번 · QR 라벨 출력.
2. 교정 PASS 성적서 등록 → 상태 AVAILABLE, 교정 상태 화면 VALID.
3. ENG 가 예약 요청 → PM 승인 → 같은 기간 두 번째 예약 409 + 대체 장비 3개.
4. 차기교정일이 예약 기간 안에 끝나는 예약 → 409.
5. QR 스캔 반출 · 앤빌 77 입력 → 422, 80 입력 → 반출 성공.
6. 교정 만료 장비 반출 → 409 EQP-409-001 + 대체 장비 + Override 가능 표시.
7. QA Override 8일 → 400, 7일 → 승인, 요청자 본인 승인 → 막힘.
8. 반납 → 사용 일수 · CST 원가 1줄, 같은 반납 재전송 → 원가 그대로.
9. 반납 때 이상 체크 → fault OPEN · 장비 BROKEN.
10. 라벨 재출력 → 옛 QR 스캔 403.
11. 비행로그 경로가 승인 구역 밖 → out_of_area 표시.
12. 교정 FAIL 등록 → 영향받은 측정 목록 · REVIEW_REQUIRED. (구현 예정)
13. 수리 완료 → 교정 대상이면 CAL_DUE, 아니면 AVAILABLE. (구현 예정)
14. 엑셀 대장 dry-run → 오류 줄 목록, commit → 한 트랜잭션 저장. (구현 예정)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]

할 일: docs/process/ASIS_EQP.md 를 읽고 EQP 사용자 매뉴얼을 먼저 쓴다. 코드는 쓰지 않는다.
입력: docs/process/ASIS_EQP.md, README §4-5 · §4-14, apps/erp-web/src/features/eqp/*.tsx.
규칙:
- PROMPT_BIBLE §5-2 형식. 역할은 위 표 5개만.
- 오류 번호는 EqpErrors.java 의 EQP-<HTTP>-<번호> 와 problem `reason`(EQP_CAL_EXPIRED 등)을 같이 적는다.
- 현장 태블릿 반출은 앱이 없으므로 "(앱 구현 예정, 지금은 웹)" 표시.
만들 것: docs/manual/EQP.md (역할별 할 일 · As-Is 대응 · 되돌리기 · 20분 체크리스트 · 피드백 표)
끝 조건: 체크리스트 줄마다 BR-EQP 번호 또는 "새 규칙 필요".
```

### P3. 설계 맞추기

- 핵심 표: equipment · calibration · calibration_override · reservation · checkout · fault · measurement_trace · drone 3표.
- 불변 대상: calibration(append-only) · measurement_trace(INSERT ONLY) · equipment_status_history · equipment(삭제 금지 트리거).
- 상태: `EquipmentStatus` 전이표(설계 A6.1 + CAL_DUE → CHECKED_OUT 1건, README §5-21). RESERVED 상태는 쓰지 않는다.

BR 씨앗 (04 FSD BR-EQP-001~010 기준):

| BR | 규칙 | 이유 | 위반 오류 |
|---|---|---|---|
| BR-EQP-001 | 측정일 기준 교정 유효성 판정 | 측정값 근거 | EQP-409-001 · FLD 잠정 |
| BR-EQP-002 | 예약 종료일이 차기교정일을 넘으면 거부 | 사용 중 만료 방지 | 409 |
| BR-EQP-003 | Override 는 QA · 사유 · 최대 7일 · 요청자 ≠ 승인자 | 예외 통제 | EQP-400-002 · 403 |
| BR-EQP-004 | 장비당 활성 반출 1건 | 이중 반출 방지 | 202 sync_conflict |
| BR-EQP-005 | 고장 신고 → BROKEN, 수리 완료 후 복귀 경로 | 고장 장비 사용 방지 | 409 |
| BR-EQP-006 | 사용 전 앤빌 값 범위 검증 | 슈미트해머 정확도 | 422 |
| BR-EQP-007 | 드론 조종자 자격 HRQ 검증(Fail-closed) | 항공안전법 준수(⚠️) | EQP-422-004 |
| BR-EQP-008 | 장비 삭제 금지, 폐기 처리 | 이력 보존 | 트리거 예외 |
| BR-EQP-009 | 교정 FAIL 이면 직전 유효 교정 이후 측정 소급 검토 | 보고서 신뢰 | — (이벤트) |
| BR-EQP-010 | 감가상각 잔존가 하한 | 회계 기준(⚠️) | 422 |
| (새) 성적서 필수 칸 | 교정기관 · 인정번호 · 성적서 해시가 없으면 PASS 등록 불가 여부 | 소급성 증빙 | 새 번호, 사용자 결정 |

이벤트:

| 이벤트 | 방향 | payload 핵심 | 멱등 키 |
|---|---|---|---|
| `eqp.calibration.recorded` | → 구독 없음(2026-11-29 코드 확인) | equipmentId · calibrationId · result · calibratedOn | calibrationId |
| `eqp.calibration.due-soon` / `.expired` | → 구독 없음, QAR Step 5 가 `.expired` 구독 예정(README §7) | equipmentId · nextDueOn · daysLeft / expiredOn | (equipmentId, 기준) / (equipmentId, expiredOn) |
| `eqp.equipment.returned` | → CST | rentalId(= checkoutId) · equipmentId · equipmentCode · projectId · days | rentalId |
| `eqp.fault.reported` | → 구독 없음 | faultId · equipmentId · checkoutId | faultId |
| `eqp.flight.logged` | → 구독 없음 | flightLogId · equipmentId · projectId · pilotId · outOfArea | flightLogId |
| `eqp.calibration.failed` (다음) | → FLD · RPT · QAR | equipmentId · calibrationId · 영향 구간 · 영향 건수 · 조회 URL | calibrationId |

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]

할 일: EQP 설계를 매뉴얼에 맞춘다.
입력: docs/manual/EQP.md, Notion 04 https://app.notion.com/p/3fa6585be6ea8100a11bdd23a9468215 ,
      04-IMPL https://app.notion.com/p/3fa6585be6ea81899536c8d34789ebb7 , README §4-5 · §5-21, 이 파일 P3 표.
규칙:
- BR 번호는 04 FSD 의 BR-EQP-001~010 을 그대로 쓰고 문구는 원문과 맞춘다(이 표의 005 · 009 요지는 Step 제목에서 온 것).
- 법령 값이 들어가는 BR 은 규칙 표 이름 · 컬럼만 적는다.
- `eqp.calibration.recorded` 등 이벤트의 실제 구독자를 코드에서 찾아 적는다. 없으면 "구독 없음".
- 매뉴얼에 없는 기능(장비 구매 · 재고)은 넣지 않는다.
만들 것: docs/EQP_DESIGN.md — BR · 데이터 · 전이표 · API · 이벤트 · 권한표 · 화면 대응 · TC-EQP 목록 · 설계와 다른 점.
끝 조건: 매뉴얼 체크리스트 모든 줄이 TC-EQP 번호 1개 이상과 연결된다.
```

### P4. 구현 Step 프롬프트 (04-IMPL Step 번호)

#### P4-1. Step 1 · 2 · 3 · 5 · 6 · 7 · 8 · 11 (끝남 — 다시 만들 때 쓰는 프롬프트)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]

할 일: EQP 첫 단계를 다시 만든다(README §4-5 와 같은 결과).
입력: README §4-5 · §5-21, 04-IMPL Step 1 · 2 · 3 · 5 · 6 · 7 · 8 · 11.
규칙:
- V0012 · V0013 · V0044 는 기준선 파일이다. 그대로 쓴다.
- EXCLUDE 에는 btree_gist 가 먼저 있어야 한다. daterange 상한은 배타: 화면의 10-15 ~ 10-17 은 [10-15, 10-18) 로 저장.
- 예약 삽입 전 장비 행 FOR NO KEY UPDATE 잠금(잠금 없으면 40P01 교착), 40P01 은 1회 재시도 후 409.
- 채번은 code_sequence 카운터(ON CONFLICT). max()+1 금지. qr_secret 은 응답 DTO 에서 뺀다.
- 판정은 Asia/Seoul LocalDate. 오프라인 반출도 동기화일이 아니라 반출일 기준.
- 반납 일수는 KST 양 끝 포함. `eqp.equipment.returned` 필드는 CST 스텁 계약과 같게(EqpCstContractTest).
- 조종자 자격은 PilotQualificationPort 스텁. `atom.eqp.drone.hrq-check=true` 면 Fail-closed.
만들 것: EquipmentService · CalibrationService · CalibrationValidityService · ReservationService · CheckoutService · DroneService ·
  CalibrationScanService · QrToken · EquipmentStatus · Geo · EqpController · CalibrationStatusController.
끝 조건: ./gradlew :modules:eqp:test 와 :apps:erp-server:test --tests '*Eqp*'(공통 머리말 13번 방식) 통과.
  TC-EQP-001 · 002 · 003 · 004 · 006 · 007 · 008 · 010 · 011 · 012 통과.
```

#### P4-2. Step 9 나머지 — 측정 추적 조회 · RPT equipment-sheet (다음)

`measurement_trace`(V0014) 와 `recordTrace`(MANDATORY)는 FLD 작업 때 이미 만들었다. 남은 것은 조회와 RPT 연결이다.

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]

할 일: 측정 추적성을 조회하고 보고서 장비 목록을 만든다.
입력: V0014__eqp_measurement_trace.sql, eqp::api MeasurementTracePort · MeasurementTraceService, FLD SyncService 의 recordTrace 호출부,
      04-IMPL Step 9, README §7 EQP 다음.
규칙:
- measurement_trace 는 INSERT ONLY 그대로 둔다. 조회 API 만 더한다. 기존 트리거 · 멱등 키를 바꾸지 않는다.
- recordTrace 는 MANDATORY 트랜잭션 그대로. FLD 밖에서 새 트랜잭션으로 부르는 경로를 만들지 않는다.
- GET /api/v1/eqp/trace/measurements/{sourceModule}/{sourceId} → 장비 · 판정 근거 · 성적서 번호 · 유효일.
- eqp::api 에 EquipmentSheetQuery.forProject(projectId) 추가 → 프로젝트에서 실제 측정에 쓴 장비 · 교정일 · 차기교정일 · 성적서 번호.
  RPT 는 이 api 로만 읽는다(RPT 는 지금 eqp::api 의존이 있다 — README §1).
- 권한: eqp:trace:read 새 시드. PM · QA · AUDITOR 는 PROJECT 범위, ENG 는 투입 프로젝트만. 범위 선언 필수.
만들 것: 마이그레이션 V<다음 번호>__eqp_trace_read_permission.sql · 조회 서비스 · API · EquipmentSheetQuery · RPT 계약 시험 · TC-EQP-012 확장.
끝 조건: [공통 끝 조건] + 비투입 ENG 403 · 같은 측정 재전송 시 추적 1행 시험.
```

#### P4-3. Step 10 — 고장 · 수리 · 교정 FAIL 소급 영향 (다음)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]

할 일: 고장 · 수리 흐름과 교정 FAIL 소급 영향 분석을 만든다.
입력: V0012 fault(OPEN · IN_REPAIR · CLOSED), CalibrationService(FAIL → BROKEN), measurement_trace, 04-IMPL Step 10, BR-EQP-005 · 009.
규칙:
- 고장: POST /faults → BROKEN + eqp.fault.reported. 수리 시작 IN_REPAIR, 수리 완료 CLOSED →
  교정 대상 유형이면 CAL_DUE, 아니면 AVAILABLE. 전이는 EquipmentStatus 표로만.
- 영향 구간 규칙(ImpactAnalyzer, 순수 domain): FAIL 교정일 이전의 마지막 PASS/LIMITED 교정일 다음 날 ~ FAIL 교정일.
  이 구간 규칙은 04 FSD 원문을 확인하고 쓴다. 원문과 다르면 원문을 따른다.
- measurement_trace 는 바꾸지 않는다. 별도 표 trace_review(trace_id · calibration_id · status REVIEW_REQUIRED/CONFIRMED/INVALIDATED · 결정자 · 사유)에 행을 더한다.
- eqp.calibration.failed 1회(멱등 키 calibrationId). 영향 건수가 많으면 이벤트에 목록 대신 조회 URL 만 싣는다(04-IMPL 함정).
- 소비자 연결은 이 Step 에서 계약만: FLD · RPT · QAR 가 받을 payload 를 이벤트 계약 시험으로 고정한다.
- 결정(CONFIRMED · INVALIDATED)은 QA 가 한다. 측정한 ENG 본인은 결정하지 못한다.
만들 것: 마이그레이션(trace_review · fault 수리 칸 · 권한) · FaultService · ImpactAnalyzer + 단위 시험 · GET /calibrations/{id}/impact ·
  POST /trace-reviews/{id}:decide · 이벤트 계약 시험 · TC-EQP-005.
끝 조건: [공통 끝 조건] + 경계 시험(구간 시작일 · FAIL 교정일 · 그 다음 날) · 같은 FAIL 재등록 시 이벤트 1회.
```

#### P4-4. Step 4 — 엑셀 대장 일괄 이관 (다음)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]

할 일: 현장 엑셀 장비 대장을 dry-run 으로 검사하고, 확인 뒤 한 번에 넣는다.
입력: docs/process/ASIS_EQP.md 의 대장 머리글, 04-IMPL Step 4, CST 명세 업로드의 인코딩 · 머리글 자동 인식 코드(재사용 후보).
규칙:
- POST /api/v1/eqp/imports 기본 dry-run(저장 없음) → 줄별 결과(OK · 중복 · 유형 모름 · 날짜 오류).
- ?commit=true 일 때만 단일 트랜잭션 저장. 한 줄이라도 오류면 전체 거부.
- 같은 유형 + 시리얼은 중복(기존 UNIQUE). 기존 장비를 덮어쓰지 않는다.
- 성적서 PDF 일괄 연결은 core 첨부(SHA-256)로. 파일 이름 규칙은 인터뷰 결과를 따른다.
- 시험 파일은 합성 엑셀만. 실제 대장을 저장소에 넣지 않는다.
만들 것: ImportService · API · 합성 xlsx 픽스처 · 웹 업로드 화면(AG Grid 결과 표).
끝 조건: [공통 끝 조건] + 같은 파일 commit 2회 → 두 번째 전부 중복 · 저장 0건.
```

#### P4-5. Step 11 나머지 · Step 7 · 8 나머지 — 조종자 자격 연결 · 예약 배치 (다음)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]

할 일: 드론 조종자 자격을 HRQ 로 실제 확인하고, 예약 EXPIRED · 반납 OVERDUE 배치를 만든다.
입력: PilotQualificationPort · StubPilotQualificationAdapter, hrq::api HrqQueryApi.credentialsOf, 04-IMPL Step 7 · 8 · 11.
규칙:
- 먼저 항공안전법 원문으로 조종자 증명 종류 · 기체 구분을 확인한다. 자격 종류 코드는 HRQ credential_type 에 새 행으로 더한다(시행일 · 근거).
- 어댑터는 hrq::api 만 부른다. allowedDependencies 에 hrq::api 를 더하고 ModularityTests 로 확인한다.
- 기본 Fail-closed: HRQ 응답이 없거나 자격이 없으면 비행로그 422 EQP-422-004.
- 예약 배치: 시작일이 지나도 반출이 없는 예약 → EXPIRED(슬롯 해제). 반납 예정일이 지난 반출 → OVERDUE 알림 1회(notification_log).
- 배치는 KST 기준, 수동 실행 API 를 함께 둔다. 여러 인스턴스 중복 실행은 ShedLock 전까지 advisory lock 으로 막는다.
만들 것: HrqPilotQualificationAdapter · 배치 2개 · 수동 실행 API · TC-EQP-011 실연동 시험.
끝 조건: [공통 끝 조건] + 배치 2회 실행 → 알림 1회 시험.
```

#### P4-6. Step 12 — 감가상각 · 더존 (다음, 사용자 결정 필요)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]

할 일: 장비 감가상각 계산과 더존 자산 내보내기를 만든다. 시작 전에 회계 담당과 방법(정액 · 정률)을 확인한다.
입력: 04-IMPL Step 12, BR-EQP-010, equipment.acquisition_cost.
규칙:
- 내용연수 · 상각 방법 · 잔존가는 법령 원문 확인 뒤 규칙 행(effective_from)으로. 기억으로 넣지 않는다.
- 계산은 BigDecimal 원 단위 HALF_UP. tools/eqp_golden_gen.py 로 Python 독립 구현 → golden → Java 패리티.
- EQP 는 계산만 한다. 분개는 더존이 한다. 더존에 직접 쓰지 않고 파일 내보내기(형식은 회계 담당 확인).
- 월 배치 결과는 불변. 정정은 다음 달 조정 행으로.
만들 것: DepreciationCalculator(순수) · 월 배치 · eqp.depreciation.closed · 내보내기 · TC-EQP-009 · golden.
끝 조건: [공통 끝 조건] + python3 tools/eqp_golden_gen.py --check 와 Java 패리티 일치.
```

#### P4-7. Step 13 · 14 — 웹 화면 · WARN/BLOCK 전환 (다음)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]

할 일: EQP 웹 화면을 채우고, 차단 규칙을 경고 모드로 먼저 운영할 수 있게 한다.
입력: apps/erp-web/src/features/eqp/(EquipmentPage · ReservationsPage), docs/manual/EQP.md, 04-IMPL Step 13 · 14.
규칙:
- 화면: 교정 캘린더(차기교정일) · 예약 간트 · 측정 추적 2클릭(측정 → 장비 → 성적서) · 영향 검토 수신함.
- PROMPT_BIBLE §5-5-13 화면 규칙(AG Grid · toast 되돌리기 7초 · 400px 폭 · 대비 4.5).
- eqp.enforcement.mode = WARN | BLOCK 플래그. 기본값은 지금처럼 BLOCK 으로 둔다. WARN 전환은 사용자 결정이다.
  WARN 이면 차단 대신 위반 기록만 남기고 응답에 경고를 싣는다. BLOCK 전환 조건은 04-IMPL Step 14 원문대로 문서에만 적는다.
만들 것: 화면 3개 · Vitest · Playwright 체크리스트 E2E · 플래그 · 위반 리포트 API.
끝 조건: npm run typecheck && npm test 통과 + [공통 끝 조건].
```

### P5. golden · 시험 프롬프트

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]

할 일: EQP 시험 목록을 채운다.
입력: 이 파일 P3 BR 표, docs/EQP_DESIGN.md, 기존 시험(EqpDomainTest · EqpMigrationTest · EqpIntegrationTest · EqpPolicyRegressionTest · EqpCstContractTest).
규칙:
- golden: 감가상각(tools/eqp_golden_gen.py) · 소급 영향 구간(같은 생성기, 합성 교정 이력 20건) → Java 패리티.
- 경계값: next_due_on 당일 유효 · 다음 날 무효, Override 7일 · 8일, 앤빌 78 · 82 · 77 · 83, 예약 [시작, 끝+1) 배타 상한.
- 불변 트리거: calibration · measurement_trace UPDATE/DELETE/TRUNCATE, equipment DELETE → DB 예외.
- 권한: ENG Override 승인 403, 요청자 = 승인자 403, 비투입 프로젝트 예약 · 반출 403(V0044 PROJECT 범위).
- 멱등: 같은 clientOpId 반출 3회 → 1건, 같은 반납 2회 → CST 원장 1줄, 스캔 2회 → 알림 1회.
- 동시성: 같은 장비 겹치는 예약 동시 20회 → 정확히 1건(교착 0), 같은 장비 오프라인 반출 2건 → 1건 + 202.
- 소비자: 교정 만료 장비 측정 → FLD 잠정 · 추적 0행(TC-FLD-014), 교정 FAIL → 영향 검토 행 생성(다음).
만들 것: 시험 코드 · golden 파일 · 시험 목록표(TC · BR · 시험 이름).
끝 조건: ./gradlew :modules:eqp:test 와 :apps:erp-server:test --tests '*Eqp*' 통과(공통 머리말 13번 방식).
```

### P6. 현장 시험 · 피드백

20분 체크리스트:

1. 합성 장비 1대 등록 · 라벨 출력.
2. 교정 성적서(합성 PDF) 등록 → 교정 상태 VALID.
3. 예약 요청 → 다른 계정으로 승인.
4. 같은 기간 두 번째 예약 → 거부와 대체 장비 확인.
5. 반출 · 앤빌 값 입력.
6. 반납 → 원가 화면 장비 사용료 확인.
7. 교정 만료 장비 반출 시도 → 거부 · Override 요청.
8. 다른 계정 QA 가 Override 승인 → 반출 가능.
9. 옛 QR 라벨 스캔 → 거부 확인.

피드백 질문:

1. 장비 대장 칸이 지금 엑셀과 맞나? 빠진 칸은?
2. 교정 만료 전 알림(60 · 30 · 7 · 0일)이 교정 의뢰 준비 기간과 맞나?
3. 만료 예외(최대 7일)가 실제로 필요한 상황은 어떤 때인가?
4. 교정 FAIL 이 나오면 누가 어떤 보고서를 다시 봐야 하나?
5. 드론 비행 준비에서 지금 화면에 없는 서류는 무엇인가?

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]

할 일: EQP 시험 사용 안내를 만든다(PROMPT_BIBLE §5-6 형식, 20분).
입력: docs/manual/EQP.md, 이 파일 P6 체크리스트 · 질문.
규칙: 9줄 이하. 합성 장비 · 합성 성적서만. 실제 성적서는 현장 PC 에서 가린 뒤에만 보인다.
만들 것: docs/pilot/EQP_<날짜>.md (준비 · 체크리스트 · 피드백 표 · 알려 둘 한계: 소급 영향 · 수리 · 이관 · 앱 반출 없음).
끝 조건: 체크리스트 줄마다 매뉴얼 체크리스트 번호가 붙어 있다.
```

## 7. 근거

- README §1(eqp 의존 · CST 계약) · §2-1(V0012 · V0013 · V0014 · V0044) · §4-5 · §4-12(측정값 · EQP 줄) · §4-14 · §4-16 · §5-21 · §7 EQP 다음.
- 코드: `modules/eqp/src/main/java/com/atomeng/erp/eqp/api/CalibrationValidityPort.java` · `MeasurementTracePort.java` · `EqpEvents.java` ·
  `application/CalibrationValidityService.java` · `MeasurementTraceService.java`(MANDATORY) · `domain/EquipmentStatus.java` · `QrToken.java` ·
  `db/migration/eqp/V0012__eqp_schema.sql` · `V0013__eqp_seed.sql` · `V0014__eqp_measurement_trace.sql` · `V0044__eqp_project_scope_and_override_4eyes.sql`.
- 시험: `apps/erp-server/src/test/java/com/atomeng/erp/EqpIntegrationTest.java` · `EqpCstContractTest.java` · `EqpPolicyRegressionTest.java`.
- 웹: `apps/erp-web/src/features/eqp/`.
- Notion: 04 https://app.notion.com/p/3fa6585be6ea8100a11bdd23a9468215 · 04-IMPL https://app.notion.com/p/3fa6585be6ea81899536c8d34789ebb7 (Step 0~14, BR-EQP-001~010).
- 공통 머리말 · 6단계: `docs/PROMPT_BIBLE.md` §5-0 ~ §5-7.

한 줄 요약: EQP 는 대장 · 검교정 판정 · 예약 EXCLUDE · QR · 반출/반납 · 측정 추적 저장까지 끝났고, 이 프롬프트 세트는 추적 조회 · 교정 FAIL 소급 영향 · 수리 · 이관 · 조종자 자격 연결을 법령 원문 확인과 시행일 규칙 행 아래에서 만들게 한다.
