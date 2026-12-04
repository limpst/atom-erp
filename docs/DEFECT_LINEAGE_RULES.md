# 결함 계보 기준값 · 승계 상태 5종 — 설계 원문 대조표
# Defect Lineage Thresholds · Five Succession States — Design Source Check

작성 2026-12-03 · 마이그레이션 V0077 · 확인일 2026-12-03 · 사용자 결정 반영 2026-12-04(묶음 Z1, 마이그레이션 없음)

## 배경 설명

- FLD 는 같은 균열을 점검 회차마다 잇는다(결함 계보, V0061). 이어진 사슬로 균열폭 · 길이의 진행 속도를 본다.
- V0061 은 승계 상태를 4종(PROGRESSED · UNCHANGED · REPAIRED · RECURRED)으로 두었다. 설계 5종과 대조하지 않은 값이었다.
- 후보 점수 가중치 · 임계값(0.80 / 0.55) · 진행 판정 기준도 "⚠️ 예시" 로 표시되어 있었다.
- 이 문서는 그 값들을 설계 원문(Notion 05 FSD · 05-IMPL)과 맞춘 결과다.
- 설계에 없는 값은 국토안전관리원 「시설물의 안전 및 유지관리 실시 세부지침」에서 찾으려 했다. 원문을 확보하지 못했다.
- 최종 확인은 사람(PM · 책임기술자 · QA)이 한다. 이 표는 확인 자료다.

## 현황

| 항목 | 상태 |
|---|---|
| 승계 상태 5종 | 설계 원문 확인 → V0077 · 코드 · Flutter 반영 |
| 다음 결함이 없는 상태(미발견 · 접근 불가 · 보수되어 없음) 저장 | 새 표 `fld.defect_carry_event` · `fld.defect_carry` (V0077) |
| 옛 값 RECURRED | 설계 5종 밖. 기존 이벤트는 그대로 읽고, 새로 쓰기는 서비스 · DB 가 막는다 |
| 임계값 0.800 · 0.550 | 설계 원문과 같음 → 값 그대로, "⚠️ 예시" 표시 뗌 |
| 진전 추천 기준(폭 +0.05mm · 길이 +10 %) | 설계 원문과 같음 → 값 그대로 |
| 점수 가중치 | ⚠️ 설계와 다름. 설계 4항의 입력이 없어 지금 3항 유지 — 사람 결정 |
| 연 단위 진행성 기준(0.050mm/년 · 100mm/년) | ⚠️ 미확인. 설계 · 세부지침 원문에서 값을 찾지 못함 |
| golden(`tools/fld_golden_gen.py --check`) | 값이 바뀌지 않아 다시 만들지 않음. `--check` 통과 |
| DISAPPEARED 화면 이름 | **"미발견" 하나로 통일(2026-12-04)**. 회차 매칭 버튼의 "소멸" 을 바꿈. en "Not found" · vi "Không tìm thấy" |
| 오래된 미해결 결함 다시 묻기 | **끝남(2026-12-04, 사용자 결정)** — 아래 절 |
| 잠금 검사 끄는 설정 | **끝남(2026-12-04, 사용자 결정)** — `atom.fld.lineage.lock-requires-carry`(기본 true) |

## 용어 정리

| 용어 | 쉬운 뜻 | 어떻게 읽나 |
|---|---|---|
| 결함 계보 (defect lineage) | 회차마다 같은 균열을 이은 사슬 | 오래된 결함 → 최신 결함 |
| 승계 상태 (succession) | 이전 회차 결함이 이번 회차에 어떻게 되었나 | 5종 중 하나 (BR-FLD-005) |
| link | 이전 결함과 이번 결함을 잇는 기록 | PROGRESSED · UNCHANGED · REPAIRED |
| carry | 이번 회차에 이을 결함이 없을 때 이전 결함에 붙이는 상태 | REPAIRED · DISAPPEARED · INACCESSIBLE |
| PROGRESSED | 폭 또는 길이가 늘었다 | 진전 |
| UNCHANGED | 변화가 없다 | 동일 |
| REPAIRED | 보수를 확인했다 | 보수. 이어서 다시 관측되면 link, 결함이 없으면 carry |
| DISAPPEARED | 이번 회차에 찾지 못했다 | 미발견. 화면 · 서버 문구 · 문서 모두 이 이름(A6.2 원문) |
| INACCESSIBLE | 이번 회차에 접근할 수 없었다 | 접근 불가. 사유 5자 이상 필수 |
| RECURRED | V0061 의 옛 값(보수 후 재발) | 설계 5종 밖. 읽기만 한다 |
| append-only | 행을 고치거나 지우지 않고 새 행만 더한다 | 정정은 새 이벤트 |
| NOT VALID CHECK | 기존 행은 검사하지 않고 새 행만 검사하는 PostgreSQL 제약 | 옛 RECURRED 행은 남기고 새 행만 막는다 |
| Hungarian | 두 묶음 사이 1:1 짝의 점수 합을 가장 크게 고르는 계산법 | 회차 매칭 제안 |
| 오래된 미해결 (stale open) | 직전 회차보다 오래된 회차의 결함 중 마지막 carry 가 INACCESSIBLE 이고 그 뒤 연결 · 해소가 없는 것 | 이번 회차에서 다시 지정한다 |
| lock-requires-carry | 구역 잠금 승계 검사를 켜고 끄는 설정 | 기본 true(검사함) |

## 결론

1. 승계 상태는 **5종**이다: PROGRESSED · UNCHANGED · REPAIRED · DISAPPEARED · INACCESSIBLE. 설계 BR-FLD-005 원문 그대로다.
2. 5종은 저장 위치가 둘이다.
   - 이번 회차 결함과 이을 때(link): PROGRESSED · UNCHANGED · REPAIRED.
   - 이을 결함이 없을 때(carry, 회차 단위): REPAIRED · DISAPPEARED · INACCESSIBLE.
3. RECURRED 는 새로 쓰지 않는다. 기존 기록은 지우지 않는다(append-only). 화면은 "보수 후 재발(이전 값 · 설계 5종 밖)" 으로 보인다.
4. 임계값 0.800 · 0.550 과 진전 추천 기준은 설계 원문과 같다. 값을 바꾸지 않았다. 매칭 결과(golden)도 그대로다.
5. 점수 가중치는 설계와 다르다. 설계 4항을 계산할 입력이 설계 · 데이터에 없다. 값을 지어내지 않고 사람 결정으로 남긴다.
6. 연 단위 진행성 기준은 근거를 찾지 못했다. 응답 · 화면에 "⚠️ 미확인 기준" 으로 표시한다. 판단은 책임기술자가 한다.

잣대 변경: 승계 상태 집합이 바뀌었다. 판정 숫자(점수 · 임계값 · 진행 속도)는 바뀌지 않았다. 그래서 기존 매칭 · 진행성 판단 결과는 그대로다.

## 근거 — 설계 원문 대조

출처 문서:
- 「05. 현장조사 앱 (FLD)」 — Notion page id `3fa6585b-e6ea-8102-8f3f-c3405af599c3` (FSD · TSD, 2026-10-18 편집판)
- 「05-IMPL. 현장조사 앱 FLD 구현 보고서 (Step by Step)」 — Notion page id `3fa6585b-e6ea-81a9-b2f3-c940e2c9321a` (2026-10-19 편집판)

| 항목 | 설계 원문 값 | 코드 값(V0077 뒤) | 출처(문서 · 절) | 확인일 | 상태 |
|---|---|---|---|---|---|
| 승계 상태 집합 | {PROGRESSED, UNCHANGED, REPAIRED, DISAPPEARED, INACCESSIBLE} 중 하나를 "반드시" 가진다 | `DefectLineage.SUCCESSIONS` 같은 5종 | 05 FSD BR-FLD-005 | 2026-12-03 | 확인됨 |
| 상태 뜻 | PENDING_REVIEW → 폭/길이 증가 · 변화 없음 · 보수 확인 · 미발견 · 접근 불가(사유) | link 3종 · carry 3종 · INACCESSIBLE 사유 5자 | 05 FSD A6.2 상태도 | 2026-12-03 | 확인됨(사유 최소 길이 5자는 기존 해제 규칙을 따름) |
| 미지정 이전 결함 | 할당되지 않은 이전 결함 → carry_status 지정 대기 | 회차 매칭 응답 `unmatchedPrev[].carryStatus` · `carryPending` | 05 FSD B7.4 5) | 2026-12-03 | 확인됨 |
| 자동 제안(높음) | s ≥ 0.80 | `STRONG` 0.800 | 05 FSD B7.4 4) | 2026-12-03 | 확인됨 |
| 확인 필요 / 신규 계보 | 0.55–0.80 확인 필요, 미만 신규 계보 | `CANDIDATE` 0.550 | 05 FSD B7.4 4) · 05-IMPL Step 12 (`cost < 0.45`) | 2026-12-03 | 확인됨 |
| 목록 하한 | 없음 | `LIST_FLOOR` 0.300 | — | 2026-12-03 | 설계 밖(화면 목록용) |
| 진전 추천 | Δwidth ≥ 0.05mm 또는 Δlength ≥ 10 % → PROGRESSED 제안 | `PROGRESS_WIDTH_DELTA_MM` 0.05 · `PROGRESS_LENGTH_GROWTH` 0.10 | 05 FSD B7.4 6) · 05-IMPL Step 12 | 2026-12-03 | 확인됨 |
| 점수 식 | s = 0.40·S_dist + 0.25·S_member + 0.20·S_shape + 0.15·S_orient | 위치 0.5 + 도면 좌표 0.3 + 크기 0.2 | 05 FSD B7.4 2) · 05-IMPL "가중치와 σ 는 규칙 테이블 파라미터" | 2026-12-03 | ⚠️ 설계와 다름 |
| 거리 항 | S_dist = exp(−(dist/σ)²), σ = 시트 대각선 1.5 %, 후보 거리 ≤ 대각선 5 % | 1 − 거리/0.25 (정규화 좌표) | 05 FSD B7.4 1) · 2) | 2026-12-03 | ⚠️ 설계와 다름(시트 실제 대각선 입력 없음) |
| 부재 항 | 같은 부재 1 · 인접 부재 0.5 · 0 | 같은 부재 1.0 · 같은 층 + 같은 부재 유형 0.6 · 같은 층 0.3 | 05 FSD B7.4 2) | 2026-12-03 | ⚠️ 설계와 다름("인접" 정의 없음) |
| 형상 · 방향 항 | 이산 Fréchet 기반 유사도 / IoU · \|cos(θd − θp)\| | 없음(크기 항으로 대신) | 05 FSD B7.4 2) | 2026-12-03 | ⚠️ 설계와 다름(변환식 · 주방향 정의 없음) |
| 연 단위 진행성 | 없음 | 폭 0.050mm/년 · 길이 100mm/년 | — | 2026-12-03 | ⚠️ 미확인 |

### 세부지침 확인 시도

| 찾은 곳 | 결과 | 상태 |
|---|---|---|
| 05 FSD "균열폭 등급 경계값(예: 0.1 / 0.3 / 0.5 / 1.0mm)" 주석 | 설계도 "⚠️ 법령 최신본 확인 필요" 로 표시. 진행 속도 값 없음 | 참고만 |
| 웹 검색 2회(국토안전관리원 세부지침 · 균열 진행성) | 세부지침 원문 PDF 를 찾지 못함. 2차 출처(논문 · 하자 판정 기준)만 나옴 | 근거로 쓰지 않음 |

## V0077 내용

| 바뀐 것 | 내용 |
|---|---|
| `fld.defect_lineage_event` | `ck_lineage_succession_link3` CHECK (PROGRESSED · UNCHANGED · REPAIRED) NOT VALID — 새 행만 검사. 옛 RECURRED 행은 남는다 |
| `fld.defect_carry_event` (새 표) | SET · CLEARED 이벤트. 회차(round_id) · 이전 결함 · 상태 · 사유. UPDATE · DELETE · TRUNCATE 금지 트리거 |
| `fld.defect_carry` (새 표) | 프로젝션. (회차, 이전 결함) 하나에 상태 하나. 재구축 API 가 같이 다시 만든다 |
| 권한 | 새 권한 없음. 기존 `fld:lineage:link`(PM · ENG, PROJECT) 재사용 |

## 새 API

| 메서드 · 경로 | 권한 | 하는 일 |
|---|---|---|
| `POST /api/v1/fld/rounds/{roundId}/lineage/carry` `{prevDefectId, status, reason?}` | `fld:lineage:link` (회차 프로젝트 범위) | 이번 회차에서 이전 결함의 상태 지정 · 정정. 같은 값이면 `replayed=true` |
| `POST /api/v1/fld/rounds/{roundId}/lineage/carry:clear` `{prevDefectId, reason}` | `fld:lineage:link` | 지정 지우기(사유 5자 이상). 이벤트는 남는다 |

거부 규칙:
- 422: 연결에 DISAPPEARED · INACCESSIBLE · RECURRED, carry 에 PROGRESSED · UNCHANGED · RECURRED, 사유 없는 INACCESSIBLE, 같은 회차 결함, 그 회차 뒤에 관측된 결함, 다른 시설물 결함, 삭제된 결함.
- 409: 그 회차에 이미 다음 결함으로 이어진 이전 결함에 carry · carry 가 있는 이전 결함을 그 회차 결함에 link (먼저 지우기).
- 404: 지울 carry 가 없음.

## 사람 결정

| 결정할 것 | 지금 동작 | 선택지 |
|---|---|---|
| 점수 식을 설계 4항으로 바꿀지 | 3항(위치 0.5 · 도면 좌표 0.3 · 크기 0.2) | (가) 설계 4항 구현 — "인접 부재" 정의 · Fréchet → 유사도 변환식 · 주방향 정의 · 시트 실제 크기(mm) 입력을 먼저 정한다 (나) 3항 유지를 설계 변경으로 승인 |
| 연 단위 진행성 기준 | 폭 0.050mm/년 · 길이 100mm/년, "⚠️ 미확인" 표시 | 세부지침 원문 값 · 사내 기준 확정, 또는 자동 판단을 끄고 책임기술자 판단만 |
| RECURRED 옛 기록 처리 | 읽기만, 표시 "보수 후 재발(이전 값)" | (가) 그대로 (나) 사람이 다시 판정해 새 link 이벤트로 정정 |
| carry 지정 화면 | **Flutter 회차 매칭 화면 끝남(묶음 X, 2026-12-04)** — `/fld/rounds/{roundId}/matching`. 웹(erp-web)은 아직 없음 | 웹에도 같은 화면을 만들지 |
| 구역 잠금 검증(TC-FLD-011 "미지정 승계 0") | **결정됨(2026-12-04)** — (다) 오래된 미해결(접근 불가)도 다시 묻기 + 끄는 설정. 회차 마지막 구역 잠금 때만 검사(아래 두 절) | — |

## 구역 잠금 검증 TC-FLD-011 (묶음 X, 2026-12-04)

결론: 회차를 닫는 잠금(그 회차의 마지막 구역 잠금)은 직전 회차 결함마다 승계 상태가 있어야 된다. 없으면 422 다.

| 항목 | 내용 |
|---|---|
| 검사 대상 결함 | 직전 회차 결함(삭제 REMOVED 제외) 중 다음 결함으로 이어지지 않았고(link 없음) 이번 회차 carry 도 없는 것. 이번 회차 기준일 뒤에 관측된 결함은 carry 를 받을 수 없어 뺀다 |
| 직전 회차 | 같은 시설물의 다른 회차 중 기준일(시작일 → 없으면 생성일 KST)이 이번 회차보다 이른 것 가운데 가장 늦은 것. 같은 날이면 늦게 만든 회차. 다른 프로젝트 회차여도 된다(같은 시설물의 지난 점검) |
| 검사 시점 | 그 회차에서 이 구역 말고 잠기지 않은 구역이 없을 때(이 잠금으로 회차가 COMPLETED 가 될 때). `lock-check` 도 같은 규칙 |
| 오류 | 승계 미지정만 남음 → **422 `FLD-422-005`** (reason `FLD_LINEAGE_CARRY_PENDING`). 다른 잠금 사유와 섞임 → 기존 **422 `FLD-422-002`** 에 함께. 두 경우 모두 `issues[]` 에 `kind = LINEAGE_CARRY_PENDING` 항목(결함 id · 코드 · 관측일 · 부재 · 폭 · `previousRoundId`)과 본문 `roundId` · `previousRoundId` · `carryPending` |
| 매칭 응답 추가 필드 | `previousRoundId`(위 직전 회차) · `lockPending`(잠금이 보는 미지정 수) · `lockPendingDefectIds`. 기존 `carryPending` 은 제안 짝을 지정된 것으로 보므로 `lockPending` 보다 작을 수 있다(제안은 저장 전이라 잠금은 센다) |
| 동시 잠금 | 잠금은 회차 advisory lock 으로 직렬화된다. 마지막 두 구역을 동시에 잠가도 나중 잠금이 반드시 검사를 거친다 |
| 끄는 설정 | 묶음 X 때는 두지 않았다. **2026-12-04 사용자 결정으로 `atom.fld.lineage.lock-requires-carry` 를 더했다(기본 true)** — 아래 절 |

왜 마지막 구역에서만 보나:
- carry 는 회차 단위다. 이전 결함은 지난 회차 구역에 있다. 이번 회차의 어느 구역에 속하는지 정하는 규칙이 설계에 없다.
- "미발견(DISAPPEARED)" 은 회차 전체 결함이 다 기록된 뒤에야 판단할 수 있다. 구역마다 막으면 앞 구역을 끝내는 대로 잠글 수 없다.
- 회차 완료(`fld.survey.completed`)와 보고서 스냅샷은 마지막 잠금에서 생긴다. 그 앞에서 막으면 미지정 승계가 보고서로 가지 않는다.

왜 묶음 X 에서 끄는 설정을 두지 않았나(2026-12-04 사용자 결정으로 바뀜 — 아래 절):
- 05 FSD BR-FLD-005 는 이전 결함이 5종 중 하나를 "반드시" 가진다고 쓴다. TC-FLD-011 은 "미지정 승계 0" 을 잠금 조건으로 둔다.
- 끄면 승계 미지정 결함이 보고서 스냅샷으로 넘어간다. 진행성 판단 근거가 빈다.
- 운영 자료가 아직 없다(dev 합성 자료만). 옛 회차 때문에 막힐 운영 회차가 없다.
- 검사 대상이 직전 회차 하나라 지정할 수는 많지 않다. 회차 매칭 화면에서 한 번에 지정한다.

dev 시드: `DevSeedLineage` 의 1F X1Y1 지난 회차 결함은 일부러 지금 회차와 잇지 않는다. 그래서 지금 회차의 마지막 구역 잠금은 422 `FLD-422-005` 가 난다. 회차 매칭 화면 연습용이다.
`DevSeedRound2` 가 잠그는 계단실 구역은 마지막 구역이 아니고, 그때는 지난 회차도 아직 없다. 그래서 시드 자체는 바뀌지 않는다.

Flutter: 현장조사 (관리) 화면의 "잠금" 이 422 를 받으면 사유 목록 대화상자를 연다. 승계 미지정 항목이 있으면 "회차 매칭으로" 버튼이 직전 회차를 넘겨 매칭 화면을 연다.
회차 매칭 화면은 제안 짝 연결(기존 link API) · 못 찾은 이전 결함마다 보수 · 미발견 · 접근 불가(사유 5자 이상) · 정정 · 지우기를 한다. 버튼은 `fld:lineage:link` 역할(PM · ENG)에게만 보인다.

## 사용자 결정 2026-12-04 (묶음 Z1)

결론:
1. DISAPPEARED 의 화면 이름은 **"미발견"** 하나다. 설계 원문(05 FSD A6.2 상태도 "미발견")을 따른다.
2. 직전 회차보다 오래된 회차에서 **접근 불가로 남은 결함**도 이번 회차 잠금 전에 승계 상태를 다시 지정한다.
3. 잠금 검사는 설정 `atom.fld.lineage.lock-requires-carry`(기본 true)로 끌 수 있다. 끄면 잠금은 통과하고 경고와 감사 로그가 남는다.

### 1. 이름 통일 — DISAPPEARED = 미발견

| 자리 | 전 | 후 |
|---|---|---|
| 회차 매칭 버튼(`fldMatchBtnDisappeared`) | ko 소멸 · en Disappeared · vi Biến mất | ko 미발견 · en Not found · vi Không tìm thấy |
| 회차 매칭 안내(`fldMatchIntro`) · 잠금 422 설명(`fldAdmCarryBlockedNote`) | 보수 · 소멸 · 접근 불가 | 보수 · 미발견 · 접근 불가 |
| 승계 상태 라벨(`trendSuccDisappeared`) · 서버 잠금 사유 문구 · V0077 주석 | 미발견 | 그대로 |

- 코드 값 `DISAPPEARED` 는 바뀌지 않는다. 화면 이름만 바뀌었다.
- 설계 원문에는 "소멸" 이 없다. 그래서 원문 용어 "미발견" 으로 맞췄다.

### 2. 오래된 미해결 결함 다시 묻기

설계 근거: 05 FSD BR-FLD-005 는 "이전 회차 결함은 이번 회차에서 5종 중 하나를 반드시 가진다" 고 쓴다. "이전 회차" 가 직전 회차 하나인지는 쓰지 않았다.
접근 불가 결함을 다음 회차에 다시 묻는 규칙은 설계에 없다. 그래서 아래 규칙은 **사용자 결정 2026-12-04** 이다.

| 항목 | 규칙 |
|---|---|
| 대상 회차 | 같은 시설물에서 이번 회차 기준일보다 이른 회차 중 **직전 회차가 아닌 것**(직전 회차 결함은 기존 검사가 본다) |
| 대상 결함 | 그 회차의 결함(삭제 제외) 중 아래를 모두 만족하는 것 |
| ① 마지막 상태 | 이번 회차 **전** 회차들에서 받은 carry 중 가장 늦은 회차의 것(같은 회차면 늦은 이벤트)이 INACCESSIBLE |
| ② 연결 없음 | 다음 결함으로 이어진 link 가 없다 |
| ③ 해소 없음 | ① 뒤에 REPAIRED · DISAPPEARED carry 가 없다(①이 가장 늦은 것이므로 같은 뜻) |
| ④ 관측일 | 이번 회차 기준일 전에 관측됐다(carry 규칙과 같다) |
| 이번 회차 carry | 해소 판단에 쓰지 않는다. 있으면 "다시 지정함", 없으면 "지정 대기" 다. 대기만 잠금을 막는다 |
| 이후 회차 carry | 이번 회차보다 늦은 회차의 carry 는 보지 않는다 |
| 회차 순서 | 기준일(시작일 → 없으면 생성일 KST) · 생성 시각 · id. 직전 회차 고르기와 같다 |
| 다시 지정 방법 | 기존 API 그대로. `POST …/rounds/{이번 회차}/lineage/carry`(보수 · 미발견 · 접근 불가) 또는 이번 회차 결함에 link |

예: 1회차 결함 S 가 2회차에 접근 불가였다. 3회차가 직전 회차(2회차) 결함만 보면 S 는 다시 묻지 않는다. 이제는 3회차 잠금 전에 S 도 지정해야 한다.
3회차에서 다시 접근 불가로 지정하면 4회차에서 또 묻는다. 접근 불가가 이어지는 동안 회차마다 사유를 남긴다.

응답에 더한 것:

| 자리 | 필드 | 뜻 |
|---|---|---|
| 매칭 `GET /api/v1/fld/rounds/{roundId}/lineage/matches` | `staleOpen[]` | 오래된 미해결 결함(점 정보 + `stale` · `lastCarryRoundId` · `lastCarryRoundNo` · `lastCarryStatus` · `lastCarryReason` · `lastCarrySetAt` · 이번 회차 `carryStatus` · `carryReason` · `carrySetAt`). 이번 회차에서 다시 지정한 것도 상태와 함께 남는다 |
| 같은 응답 | `stalePending` | `staleOpen` 중 이번 회차 지정 대기 수 |
| 같은 응답 | `lockPending` · `lockPendingDefectIds` | 직전 회차 미지정 + 오래된 미해결 대기(전에는 직전 회차만) |
| 잠금 422 `FLD-422-005` · `FLD-422-002` | `issues[]` 의 `stale` | 오래된 미해결이면 true, 직전 회차 결함이면 false. kind 는 같은 `LINEAGE_CARRY_PENDING`. 오래된 항목은 `lastCarryRoundId` · `lastCarryStatus` 도 싣는다 |
| 같은 응답 | `staleOpen` | 오래된 미해결 항목 수(`carryPending` 에 포함) |

Flutter: 회차 매칭 화면에 "오래된 미해결" 절과 KPI 가 생긴다(없으면 숨김). 절의 버튼은 못 찾은 이전 결함 절과 같다(보수 · 미발견 · 접근 불가 · 정정 · 지우기).
관리 화면 잠금 422 대화상자는 종류 칸에 "오래된 미해결" 로 보이고 설명 줄이 하나 더 나온다.

### 3. 잠금 검사 끄는 설정 `atom.fld.lineage.lock-requires-carry`

| 값 | 잠금 | 응답 | 기록 |
|---|---|---|---|
| true (기본) | 승계 미지정(직전 회차 · 오래된 미해결 대기)이 있으면 422 `FLD-422-005` | lock · lock-check 의 `warnings` 는 빈 목록 | — |
| false | 통과(다른 잠금 사유는 그대로 막는다) | `POST /zones/{id}/lock` 응답 `warnings[]`(422 의 `issues` 와 같은 항목), `GET /zones/{id}/lock-check` 는 `ready` 에 넣지 않고 `warnings[]` 로 | `core.audit_log` 1행: module FLD · action UPDATE · target_type `ZoneLockLineageCarryBypass` · target_id 구역 · after = 회차 · 직전 회차 · 설정 · 미지정 수 · 오래된 수 · 결함 id 목록. 미지정이 없으면 남기지 않는다 |

BR-FLD-005 와의 관계:
- BR-FLD-005 는 승계 상태를 "반드시" 가진다고 쓴다. true 가 그 규칙을 잠금에서 강제한다.
- false 는 규칙을 바꾸는 것이 아니다. 잠금 시점의 강제만 끈다. 미지정 결함은 그대로 남고 회차 매칭에서 나중에 지정할 수 있다.
- false 로 닫힌 회차는 보고서 스냅샷에 승계 미지정 결함이 들어갈 수 있다. 그래서 감사 로그에 목록을 남긴다.
- 운영 프로필(prod · production)에서 false 면 기동 때 WARN 로그를 남긴다. 기동을 거부하지는 않는다(사용자 결정).
- 설정 위치: `apps/erp-server/src/main/resources/application.yml` `atom.fld.lineage.lock-requires-carry`. 코드 `FldLineageLockPolicy`.

시험: fld 단위 `DefectLineageTest.staleOpen` · `FldLineageLockPolicyTest`, erp-server 통합 `FldDefectLineageIntegrationTest.lockAsksStaleInaccessible`(켜짐 · 직전 · 오래된 회차) ·
`FldLineageLockCarryOffIntegrationTest`(꺼짐 · 경고 · 감사 로그), Flutter `test/fld_l10n_test.dart`(이름 통일 · 오래된 미해결 절 · 422 stale · 잠금 경고).

## 한 줄 요약

승계 상태를 설계 원문 5종으로 맞추고(link 3종 · carry 3종, DISAPPEARED 화면 이름 "미발견"), 오래된 접근 불가 결함도 잠금 전에 다시 묻게 했으며(끄는 설정 · 감사 로그), 점수 가중치와 연 단위 기준은 근거가 없어 사람 결정으로 남겼다.
