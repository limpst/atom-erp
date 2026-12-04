# 에이톰 ERP 프롬프트 바이블 — Claude 프롬프트만으로 전체 기능 만들기
# ATOM ERP Prompt Bible — building every feature with Claude prompts only

작성 2026-11-29 · 대상 저장소 `limpst/atom-erp` (로컬 `~/atom-erp-platform`) · 시제품 `limpst/atom_erp` (로컬 `~/atom_erp`)

## 1. 배경 설명

- 에이톰엔지니어링은 건축물 안전진단 회사다. 일반 ERP(재고 · 생산 중심)는 이 회사 업무와 맞지 않는다.
- 2026-10-18 부터 Notion 설계(모듈별 FSD · TSD)를 바탕으로 Java ERP 를 만들었다. 지금 13개 모듈이 있다.
- 지금까지는 세션마다 그때그때 지시를 했다. 그래서 같은 규칙을 매번 다시 설명했고, 세션이 바뀌면 규칙이 빠지기도 했다.
- 이 문서는 그 지시를 **다시 쓸 수 있는 프롬프트 묶음**으로 고정한다. 새 세션은 이 문서의 프롬프트를 순서대로 붙여 넣으면 된다.
- 진행 순서는 사용자 제안(2026-11-29)을 따른다: **현행 업무(As-Is) 문서 → 사용자 업무 매뉴얼 → 설계 → 웹 구현 → 현장 피드백 → 처음으로**.

## 2. 현황

| 구분 | 끝난 것 | 남은 것 |
|---|---|---|
| 공통 (core) | 스키마 · Outbox · 멱등 키 · 역할 12개 × 모듈 권한표 · problem+json · 개인정보 가림 · 사진 지문 | Redis 잠금 · MinIO · 이벤트 JSON Schema · ShedLock |
| 업무 모듈 12개 | FAC · HRQ · CST · FCD · EQP · SAL · RPT · QAR · DEM · PTL · AIP · FLD 첫 단계 | README §7 의 모듈별 다음 Step |
| 청구 · 수금 (CST) | 청구 · 수금 · 통장 대사 · 독촉 · 명세 업로드 (브랜치 `feat/cst-billing-collection`, 시험 Gradle 966 · Vitest 113 실패 0) | 거래처 묶음 · 병합, master 병합(사용자) |
| 웹 (erp-web) | React · AG Grid 4차 화면, 내 할 일 수신함 | 현장 피드백 반영 |
| 현행 업무 문서 · 사용자 매뉴얼 | 시제품 시험 사용 안내(`atom_erp/docs/pilot.md`)만 있음 | **모듈별 As-Is 문서 · 사용자 매뉴얼 없음** ← 이 문서의 1 · 2단계 |

## 3. 용어 정리

| 용어 | 쉬운 뜻 | 어떻게 읽나 |
|---|---|---|
| As-Is | 지금 회사가 실제로 일하는 순서 | 시스템이 아니라 사람의 일 순서를 적는다 |
| 사용자 업무 매뉴얼 | 화면에서 누가 무엇을 어떤 순서로 누르는지 적은 글 | 만들기 전에 먼저 쓴다. 완성 기준이 된다 |
| FSD · TSD | 기능 설계서 · 기술 설계서 | Notion "ERP 고도화 설계 문서" 아래 모듈별 페이지 |
| BR (business rule) | 업무 규칙 번호 | 예: BR-CST-BIL-001. 시험 이름에 같은 번호를 쓴다 |
| Spring Modulith | 한 프로그램 안에서 모듈 경계를 지키게 하는 Spring 도구 | 다른 모듈은 `::api` 패키지로만 부른다 |
| Outbox | 업무 저장과 같은 트랜잭션에 이벤트를 적어 두고 나중에 보내는 방식 | 저장은 됐는데 소식이 안 가는 일을 막는다 |
| Idempotency-Key | 같은 요청이 여러 번 와도 한 번만 처리하게 하는 머리글 | 두 번째부터는 `Idempotent-Replayed: true` |
| problem+json | 오류를 정해진 JSON 모양으로 돌려주는 규칙 | 오류 번호 예: `CORE-409-010` |
| Flyway | DB 표 변경 파일을 번호 순서로 적용하는 도구 | 번호는 저장소 전체에서 하나씩 커진다 |
| 기준선 (baseline) | 이미 배포 기준으로 고정한 마이그레이션 목록 | `db/migration-baseline.txt`, 고치지 않는다 |
| golden test | 같은 입력에 대해 Python 독립 구현과 Java 결과가 같은지 보는 시험 | 금액 · 점수는 원 단위까지 같아야 한다 |
| 골든 패스 | 영업 계약부터 원가 장부까지 한 번에 지나가는 시험 | `GoldenPathScenarioTest` |
| feedback 루프 | 현장 의견 → 문서 고침 → 설계 · 코드 고침 → 다시 현장 | 이 문서 5 · 6단계 |

## 4. 결론

1. 프롬프트는 **6단계 × 모듈**로 나눈다. 0단계 공통 머리말은 모든 세션 맨 앞에 붙인다.
2. 구현보다 **As-Is 문서와 사용자 매뉴얼을 먼저** 만든다. 매뉴얼의 체크리스트가 곧 완료 기준이 된다.
3. 프롬프트마다 **입력 파일 · 지킬 규칙 · 만들 것 · 끝났다는 조건(명령어)** 네 칸을 고정한다. 끝 조건이 없는 프롬프트는 쓰지 않는다.
4. 실제 회사 자료(통장 · 세금계산서 · 직원 정보)는 저장소에 넣지 않는다. 시험은 합성 자료만 쓴다.
5. master 병합 · 배포 · 외부 발송은 사람이 한다. 프롬프트는 브랜치 커밋까지만 시킨다.

---

## 5. 프롬프트

### 5-0. 공통 머리말 (모든 세션 맨 앞에 그대로)

```text
너는 (주)에이톰엔지니어링 건축물 안전진단 ERP 의 개발자다.
저장소: ~/atom-erp-platform (GitHub limpst/atom-erp, private). 시제품: ~/atom_erp (limpst/atom_erp).
설계 원본: Notion "ERP 고도화 설계 문서 (모듈별 FSD · TSD)" https://app.notion.com/p/3fa6585be6ea8129aca2f7f00be53d47
          공통 표준 "00. 공통 아키텍처 · 설계 표준" https://app.notion.com/p/3fa6585be6ea81e2aab2d805dd793360

기술: Java (toolchain 17, CI 21 가능) · Spring Boot 3.5.16 (BOM 만, Gradle 플러그인 미사용) · Spring Modulith 1.4.13 ·
      PostgreSQL 16 (시험은 zonky embedded-postgres) · Flyway · Keycloak(OIDC) ·
      웹 apps/erp-web = React + TypeScript + Vite + AG Grid + TanStack Query + oidc-client-ts, 시험 Vitest · Playwright ·
      AI 워커 services/aip-worker = Python FastAPI.

반드시 지킬 규칙:
1. 모듈 경계: 다른 모듈은 그 모듈의 `api` 패키지(::api)로만 부른다. ModularityTests 가 실패하면 끝난 것이 아니다.
2. 마이그레이션: 파일 이름 V<4자리 전역 번호>__<모듈>_<설명>.sql. 번호는 저장소 전체 다음 번호.
   db/migration-baseline.txt 에 있는 파일은 지우거나 바꾸지 않는다. 고칠 것은 새 번호 파일로.
3. 금액은 numeric / BigDecimal. 반올림은 원 단위 HALF_UP. double 금지.
4. 쓰기 API 는 Idempotency-Key 를 받는다. 오류는 problem+json + <모듈>-<HTTP>-<번호> 코드.
5. 권한: core.role_permission 시드로 준다(tools/gen_role_permission_seed.py). ALL 이 아닌 권한의 엔드포인트는
   projectIdParam 등 범위를 선언한다(PermissionScopeDeclarationTest).
6. 모듈 간 소식은 Outbox 이벤트. 이벤트 이름은 <모듈>.<대상>.<과거형> (예: cst.voucher.synced). 소비자는 core.processed_event 로 멱등.
7. 지울 수 없는 기록(원장 · 감사 로그 · 발행본)은 DB 트리거로도 막는다.
8. 만든 사람은 자기 것을 승인하지 못한다(직무 분리). 두 사람 승인 규칙은 설계 그대로.
9. 계산 규칙(요율 · 점수 · 매칭)은 Python 독립 구현(tools/*_golden_gen.py)과 golden test 로 같은 답을 확인한다.
10. 실제 회사 자료 · 개인정보(주민번호 · 주소 · 연락처 · 연봉)는 저장소에 넣지 않는다. 시험은 합성 자료만.
11. 글(README · docs · 화면 글 · 커밋 메시지 본문)은 짧은 한국어 문장, 기술 용어는 영어 그대로, 비유 금지.
12. master 에 직접 push 하지 않는다. 작업 브랜치에 커밋하고 끝에 PR 설명 초안을 쓴다. 병합 · 배포는 사람이 한다.
13. 무거운 Gradle 시험은 부하를 제한해 돌린다:
    setsid nohup systemd-run --user --scope -q -p MemoryMax=8G -p CPUWeight=20 bash build-logs/run_stage2_tests.sh
    결과는 build-logs/stage2_result.txt 의 done 줄. 시험이 도는 동안 저장소 파일을 바꾸지 않는다.

끝났다는 조건(모든 프롬프트 공통):
- 관련 Gradle 시험 + ModularityTests + PermissionScopeDeclarationTest + MigrationBaselineTest 통과
- 웹을 건드렸으면 apps/erp-web 에서 npm run typecheck && npm test 통과
- README 해당 절과 "설계와 다른 점(§5)" 갱신, 실패가 있으면 숨기지 말고 출력 그대로 보고
```

### 5-1. 1단계 — 현행 업무(As-Is) 문서

현장에서 들은 내용(메모 · 사진 · 엑셀 머리글)을 업무 순서 문서로 바꾼다. 모듈마다 한 번.

```text
[공통 머리말]

할 일: <업무 영역, 예: 세금계산서 발행 → 입금 확인 → 독촉> 의 현행 업무 문서를 만든다.
입력: docs/process/raw/<날짜>_<영역>.md (현장 인터뷰 메모), 현장에서 받은 파일의 머리글 목록(값은 없음).
만들 것: docs/process/ASIS_<영역>.md
  1) 배경: 왜 이 업무가 있나, 누가 하나(역할 이름만, 사람 이름 금지)
  2) 현재 순서: 번호 단계표 | 단계 | 누가 | 무엇을 보고 | 무엇을 만들고 | 어디에 적나(엑셀 · 종이 · 은행 사이트) | 걸리는 시간 |
  3) 쓰는 문서 · 파일: 이름 · 형식 · 머리글 · 누가 고치나
  4) 문제: 빠지는 일 · 두 번 적는 일 · 늦어지는 곳. 각 문제에 실제 예 1개(금액 · 날짜는 가린 값)
  5) 예외 흐름: 분할 입금 · 다른 이름으로 입금 · 취소 · 재발행
  6) 확인 못 한 것: 다음 현장 방문 때 물어볼 질문 목록
  7) mermaid flowchart 1개
규칙: 인터뷰에 없는 단계를 지어내지 않는다. 추측은 "확인 필요" 로 표시한다.
끝 조건: 문서의 모든 단계에 "누가" 와 "어디에 적나" 가 채워져 있다. 확인 필요 항목 수를 마지막 줄에 적는다.
```

### 5-2. 2단계 — 사용자 업무 매뉴얼 (만들기 전에)

```text
[공통 머리말]

할 일: docs/process/ASIS_<영역>.md 를 읽고, 새 ERP 에서 같은 일을 하는 사용자 매뉴얼을 먼저 쓴다. 코드는 쓰지 않는다.
만들 것: docs/manual/<모듈>_<영역>.md
  1) 이 화면을 쓰는 사람(역할 코드 EXEC · SALES · PM · ENG · QA · FIN · AUDITOR · CUSTOMER 중)
  2) 할 일 순서표 | # | 할 일 | 어느 화면 · 버튼 | 잘 되면 보이는 것 | 틀리면 보이는 오류 번호 |
  3) As-Is 단계와 새 단계 대응표(없어지는 일 · 새로 생기는 일 표시)
  4) 되돌리기: 확정 · 틀림 · 완료는 toast 의 되돌리기(7초)로 취소. 되돌릴 수 없는 동작은 만들지 않는다
  5) 시험 사용 체크리스트(20분, atom_erp/docs/pilot.md 형식): 각 줄이 나중에 E2E 시험 1개가 된다
  6) 피드백 표: | # | 하려던 일 | 막힌 곳 | 바라는 것 | 판(커밋) |
규칙: 아직 없는 화면은 "(구현 예정)" 표시. 매뉴얼 문장은 짧게, 한 문장 한 동작.
끝 조건: 체크리스트 줄마다 BR 번호 또는 "새 규칙 필요" 가 붙어 있다.
```

### 5-3. 3단계 — 설계 맞추기 (FSD · TSD 갱신)

```text
[공통 머리말]

할 일: docs/manual/<모듈>_<영역>.md 와 Notion <모듈 번호>. <모듈 이름> 페이지를 비교해 설계를 맞춘다.
만들 것: docs/<모듈>_<영역>_DESIGN.md (예: docs/CST_BILLING_COLLECTION_DESIGN.md 형식)
  - 업무 규칙 BR-<모듈>-<영역>-001~ (규칙 · 이유 · 위반 시 오류 코드)
  - 데이터: 새 표 · 열 · 제약 · 불변 트리거 · 마이그레이션 번호 계획(다음 전역 번호부터)
  - API: 경로 · 메서드 · 권한 · 범위 선언 · Idempotency · 응답 예
  - 이벤트: 이름 · 보내는 모듈 · 받는 모듈 · payload 필드 · 멱등 키
  - 권한표: 역할 × 동작
  - 화면: 매뉴얼 체크리스트 줄 ↔ 화면 · API 대응
  - 시험 목록 TC-<모듈>-NN: 단위 · golden · 통합 · E2E
  - 설계와 다르게 하는 점과 이유
규칙: 매뉴얼에 없는 기능을 설계에 넣지 않는다. 넣어야 하면 "매뉴얼 추가 필요" 로 따로 적는다.
끝 조건: 매뉴얼 체크리스트의 모든 줄이 TC 번호 1개 이상과 연결된다.
```

### 5-4. 4단계 — 구현 (모듈 하나, 단계 하나씩)

공통 구현 틀. 아래 5-5 의 모듈별 프롬프트가 이 틀의 `<…>` 를 채운다.

```text
[공통 머리말]

할 일: docs/<설계 문서> 의 <Step 번호> 를 구현한다.
순서:
 1. 마이그레이션 V<다음 번호>__<모듈>_<설명>.sql (불변 트리거 · 권한 시드 포함)
 2. domain (순수 Java, Spring 없음) + 단위 시험. 계산 규칙은 tools/<모듈>_golden_gen.py 로 golden 파일을 만들고 Java 가 같은 답을 내는지 시험
 3. application service (트랜잭션 · Outbox 이벤트 · 감사 로그)
 4. web controller (problem+json · Idempotency-Key · 권한 · 범위 선언)
 5. 통합 시험 (embedded-postgres, 실제 HTTP 왕복)
 6. 웹 화면 (apps/erp-web): 표는 AG Grid, 쓰기 동작은 toast + 되돌리기, Vitest
 7. README §4-<n> · §5 · 변경 이력 갱신
규칙: 한 커밋 = 한 Step. 커밋 메시지 "feat(<모듈>): <무엇을> — <BR · TC 번호>".
끝 조건: [공통 끝 조건] + 이 Step 의 TC 전부 통과. 통과 못 한 TC 는 이유와 함께 "남은 것" 에 적는다.
```

### 5-5. 모듈별 프롬프트

모듈 의존 순서(마이그레이션 첫 번호 순): core → fac → hrq → eqp → sal → fld → rpt → qar → cst → dem → ptl → aip → fcd. 처음부터 다시 만들 때는 이 순서로 돈다.

아래는 모듈마다 한 장짜리 요약이다. 모듈별 상세 프롬프트 세트(P1 As-Is 질문지 · P2 매뉴얼 · P3 설계 · P4 구현 Step · P5 golden · 시험 · P6 현장 시험)는 `docs/prompt_bible/` 에 있다. 파일 틀은 `docs/prompt_bible/_TEMPLATE.md`.

| 번호 | 모듈 | 상세 파일 |
|---|---|---|
| 00 | CORE 공통 플랫폼 | `docs/prompt_bible/00_CORE.md` |
| 01 | SAL 수주 · 영업 | `docs/prompt_bible/01_SAL.md` |
| 02 | FAC 시설물 마스터 | `docs/prompt_bible/02_FAC.md` |
| 03 | HRQ 인력 · 자격 | `docs/prompt_bible/03_HRQ.md` |
| 04 | EQP 장비 관리 | `docs/prompt_bible/04_EQP.md` |
| 05 | FLD 현장조사 서버 | `docs/prompt_bible/05_FLD.md` |
| 06 | RPT 보고서 엔진 | `docs/prompt_bible/06_RPT.md` |
| 07 | QAR 품질 · 검토 | `docs/prompt_bible/07_QAR.md` |
| 08 | CST 원가 · 청구 · 수금 | `docs/prompt_bible/08_CST.md` |
| 09 | PTL 고객 포털 | `docs/prompt_bible/09_PTL.md` |
| 10 | DEM 해체공사 · 구조감리 | `docs/prompt_bible/10_DEM.md` |
| 11 | AIP AI 플랫폼 | `docs/prompt_bible/11_AIP.md` |
| 12 | FCD 법인카드 · 부정사용 탐지 | `docs/prompt_bible/12_FCD.md` |
| 14 | WEB 화면 · 골든 패스 | `docs/prompt_bible/14_WEB.md` |

#### 5-5-0. CORE 공통 플랫폼 (00)

```text
[공통 머리말]
설계: Notion 00 · 00-IMPL https://app.notion.com/p/3fa6585be6ea81f5a8e0cbbbee406d96
만들 것: common-core(UUID v7 · BaseEntity · 오류 코드 · CurrentActor) · common-web(problem+json · Idempotency-Key 필터 · If-Match) ·
  core 스키마(고객 · 프로젝트 · 직원 · 투입) · Outbox + Relay(SKIP LOCKED) · 역할 12개 × 모듈 11개 권한표 132칸 전수 시험 ·
  개인정보 조회 감사 로그(이름 홍*동 가림) · 첨부(SHA-256 재계산, 로컬 WORM 어댑터) · audit_log 해시 체인(prev_hash · row_hash).
끝 조건: TC-CORE 전부 + 권한표 132칸 시험 통과.
다음 Step(README §7): Redis 멱등 잠금 · ProjectScope 캐시 · 커서 페이징 · OpenAPI 스냅샷 · 이벤트 JSON Schema(contracts/events) · ShedLock · MinIO(Object Lock).
```

#### 5-5-1. SAL 수주 · 영업 (01)

```text
[공통 머리말]
만들 것: 영업 기회 상태(리드 → 검토 → 제안 → 협상 → 수주/실주) · 대가 산정 엔진(golden 22건) · 견적 불변(발행 뒤 수정 금지) ·
  할인 두 사람 승인 · 계약 → 프로젝트 생성(sal.contract.signed) · 나라장터 공고 수집 · 적격심사 모의계산 · 칸반 화면.
다음 Step: 고객 CRM 360 · 중복 병합(pg_trgm) · 규칙 JSON Schema 관리 화면 · 견적서 HWPX/PDF 렌더(RPT 포트).
```

#### 5-5-2. FAC 시설물 마스터 (02)

```text
[공통 머리말]
설계: https://app.notion.com/p/3fa6585be6ea817e8546f22ab5c47707
만들 것: 건물 등록(중복 막기) · 도로명주소 · 건축물대장 공공 API 자동 입력(시험은 WireMock 합성) · 위치 계층(동 · 층 · 구역) ·
  점검 주기 엔진 · 도래 스캔 · dem.demolition.completed 받으면 멸실 처리 · 점검 일정 취소.
```

#### 5-5-3. HRQ 인력 · 자격 (03)

```text
[공통 머리말]
만들 것: 기술자 등급 · 자격 · 교육 기록 · 만료 임박 알림(멱등) · 자격 만료 · 퇴사 이벤트(DEM · QAR 이 구독) · 투입 가능 조회 API.
다음 Step: 더존 인사 동기화 · 알림 채널 연결 · what-if 가상 이벤트.
```

#### 5-5-4. EQP 장비 관리 (04)

```text
[공통 머리말]
설계: https://app.notion.com/p/3fa6585be6ea8100a11bdd23a9468215
만들 것: 장비 대장(슈미트해머 · 초음파 · 드론) · 검교정 유효 판정(CalibrationValidityPort) · 예약 겹침 막기(EXCLUDE) ·
  QR HMAC · 반출/반납 · CST 반납 원가 계약.
다음 Step: 측정 추적성 measurement_trace(INSERT ONLY, FLD recordTrace MANDATORY) · 고장 · 수리 · 검교정 FAIL 소급 영향(eqp.calibration.failed).
```

#### 5-5-5. FLD 현장조사 서버 (05)

```text
[공통 머리말]
만들 것: 결함 이벤트 소싱(defect_event → defect_current) · 동기화 push/pull/충돌 · 이어 올리기(SHA-256) · 구역 잠금 ·
  오프라인 작업 번호 clientOpId 멱등.
다음 Step: Flutter 앱(Drift · SQLCipher · HLC · SyncEngine · 충돌 화면 · tus 업로더) · 패키지 manifest · 도면 타일러 · 이전 회차 결함 매칭.
```

#### 5-5-6. RPT 보고서 엔진 (06)

```text
[공통 머리말]
만들 것: 현장 자료 스냅샷 동결 · 안전등급 엔진(golden 12) · HWPX · DXF R12 · PDF 포트 · 발행본 불변 · 정정본(Rev) · 납품 확인 ·
  qar.review.approved 받은 뒤에만 발행.
다음 Step: FLD · FAC · HRQ 스냅샷 공개 API 연결 · 스냅샷 diff · 규칙 엑셀 업로드 + QA 승인 배포.
```

#### 5-5-7. QAR 품질 · 검토 (07)

```text
[공통 머리말]
만들 것: 작성자 자체검토 → 제출 → AI 검토 → QA 검토 → 책임기술자 승인 전이표 · AUTO-CHECK 규칙 15종(숫자 불일치 · 근거 없는 등급 ·
  검교정 끝난 장비 · 빠진 목차 · 위험 표현) · BLOCKING/WARNING · 앵커 코멘트 · CitationGuard(실제 문장 인용 없는 AI 지적 버림) ·
  AI 10분 무응답이면 "AI 검토 미수행" · 직무 분리.
다음 Step: SLA 영업일 캘린더 · 임박/초과 알림(qar.review.escalated) · step-up 인증.
```

#### 5-5-8. CST 원가 · 수익성 · 청구 · 수금 (08)

```text
[공통 머리말]
설계: Notion 08 https://app.notion.com/p/3fa6585be6ea8171997fc25cdefe235f · docs/CST_BILLING_COLLECTION_DESIGN.md
만들 것(끝남): 원장 append-only · 인건비 = 단가 × 시간 ÷ 8(HALF_UP) · EVM · 예산 결재 · 수익성 ·
  청구(invoice) · 입금(bank_receipt) · 배분(receipt_allocation) · 미결 · aging(as_of) · 매칭 점수(금액 50 + 이름 30 + 날짜 20) ·
  3단계 독촉 · 통장 명세 업로드(CSV UTF-8/BOM/CP949 · XLSX, 머리글 자동, 잔액 검증) · 통장 줄 원장 · 계정 분류.
다음 할 일 — 거래처 묶음 · 병합:
  1) 같은 회사의 다른 표기(㈜ · 주식회사 · 띄어쓰기 · 지점명)를 묶는 PartyName 정규화 규칙을 BR-CST-PTY-001~ 로 설계
  2) 묶음 후보는 점수와 근거를 보여 주고 사람이 확정(자동 병합 금지), 병합 · 분리 모두 되돌리기 가능, 감사 로그
  3) 매칭 점수의 이름 30점이 묶음 결과를 쓰게 바꾸고 golden 갱신
  4) 시험: 합성 거래처 표기 200건으로 정밀도 · 재현율을 출력
다음 Step(README §7): 실행예산 편성 · Rev · 결재 API · 낙찰률 조정안 · 02:00 누락 보정 배치.
```

#### 5-5-9. PTL 고객 포털 (09)

```text
[공통 머리말]
만들 것: 고객사 RLS(SET LOCAL ROLE) · 자기 건물 목록 · 안전등급 · 납품 보고서 워터마크 다운로드 · 서비스 요청 · 알림함 ·
  고객 계정은 /api/v1/ptl/** 만.
다음 Step: sal.contract.signed 로 tenant 자동 생성 · 초대 매직링크(72시간 · 1회) · CUST_OWNER/MANAGER/VIEWER · 시설 범위 RESTRICTIVE 정책.
```

#### 5-5-10. DEM 해체공사 · 구조감리 (10)

```text
[공통 머리말]
설계: https://app.notion.com/p/3fa6585be6ea818db0b3dec1e5767a2a
만들 것: 상태(준비 → 검토 → 허가 대기 → 착공 → 완료 신고 → 종료) · 책임감리자 없으면 착공 금지 · HRQ 자격 · 동시 현장 한도 ·
  감리일지(공정 점검표 · 사진 필수 · 부적합 → 시정지시서 CO-연도-번호) · 다음 날 0시 잠금(SHA-256) · 도면 리비전 발행 불변 ·
  미결 검토의견 있으면 시공용 발행 금지 · 인접 건물 전후 결함 매칭(헝가리안) · dem.demolition.completed → FAC 멸실.
```

#### 5-5-11. AIP AI 플랫폼 (11)

```text
[공통 머리말]
설계: https://app.notion.com/p/3fa6585be6ea812aafb9df5451595d2c
만들 것: Job 큐(우선순위 · 마감 · 재시도 3회 · lease) · 모델 레지스트리(shadow → canary 10% → production, QA · 임원 승인) ·
  감사 월 파티션 · 제안/피드백(기술자 수락 · 수정 · 거절) · 균열 폭: ArUco 50 mm 마커로 px→mm, 마커 없거나 오차 2px 초과면 폭 숫자 대신 "현장 측정 필요" ·
  중심선 길이 golden(Python 워커 = Java) · services/aip-worker 기본 꺼짐, 로컬 vLLM :8080.
다음 Step: 워커 직접 디큐 · 하트비트 · mTLS · SSE 진행률 · MinIO 입력 로더.
```

#### 5-5-12. FCD 법인카드 · 부정사용 탐지 (12)

```text
[공통 머리말]
만들 것: 카드사 명세서(CSV · 엑셀) 인코딩 · 머리글 자동 · 여러 파일 중복 결제 한 건으로 · 카드번호 원문 저장 금지(토큰만) ·
  룰셋 YAML(Python 시제품과 같은 파일) → 점수 0–100, golden 패리티 · 월 검토 예산(1,000건당 20건) · 소명 → 감사 담당 판정 ·
  정산 → fcd.expense.posted → CST 원장 · cst.voucher.synced 회신 · 퇴사 시 정지 검토 표시만.
다음 Step: 카드사 API 어댑터 · 웹훅(서명 · ±5분 · 멱등) · L2 포트를 HRQ · FLD 조회 API 로 연결.
```

#### 5-5-13. 웹 화면 (apps/erp-web)

```text
[공통 머리말]
할 일: docs/manual/<모듈>_<영역>.md 의 체크리스트 줄마다 화면을 만든다.
규칙: 표는 AG Grid(정렬 · 검색 · 열 숨기기 · CSV) · 쓰기 동작은 sonner toast + 되돌리기 7초 · 이슈(한도 초과 · 90일 초과 · 마이너스 잔고)는
  노란 배경 · 빨간 글씨 · 400px 폭에서 가로 넘침 없음 · 글자 12px 이상 · 대비 4.5 이상 · OIDC 로그인(oidc-client-ts).
끝 조건: npm run typecheck · npm test · Playwright 체크리스트 E2E 통과, 화면 캡처 1장씩 PR 설명에.
```

#### 5-5-14. 골든 패스 (모듈을 하나 더할 때마다)

```text
[공통 머리말]
할 일: GoldenPathScenarioTest 에 <새 모듈> 단계를 넣는다.
규칙: 모든 단계는 HTTP API 로만 · 모듈 간 소식은 실제 Outbox Relay · DB 직접 쓰기 0건 · 공공 API 는 WireMock 합성 ·
  금액 기대값은 API 로 읽은 단가 · 시간 · 공급가로 따로 계산한 BigDecimal 과 원 단위 비교.
끝 조건: ./gradlew :apps:erp-server:test --tests '*GoldenPathScenarioTest*' 통과, 단계별 소요 시간 출력.
```

### 5-6. 5단계 — 현장 시험 · 피드백 받기

```text
[공통 머리말]
할 일: <모듈> 시험 사용 안내를 만든다(atom_erp/docs/pilot.md 형식, 20분).
만들 것: docs/pilot/<모듈>_<날짜>.md — 준비(주소 · 계정은 관리자에게 받기 · 화면 머리줄의 판 적기) · 체크리스트 9줄 이하 ·
  피드백 표 · 알려 둘 한계.
규칙: 실제 자료를 올릴 때는 현장 PC 에서 개인정보를 먼저 가린다(tools/pii_sanitize.py 절차). 저장소에는 올리지 않는다.
```

### 5-7. 6단계 — 피드백 분류 → 처음 단계로 되돌리기

```text
[공통 머리말]
입력: docs/pilot_feedback.md (현장 피드백 표)
할 일: 피드백 줄마다 다음 중 하나로 분류하고, 해당 문서를 고칠 diff 초안을 만든다.
  A. 업무 순서가 다르다 → docs/process/ASIS_*.md 고침 (1단계로)
  B. 매뉴얼과 화면이 다르다 → docs/manual/*.md 고침 (2단계로)
  C. 규칙이 빠졌다 · 틀렸다 → 설계 BR 추가 · 수정 (3단계로)
  D. 버그 → 재현 시험 먼저 쓰고 고침 (4단계로)
  E. 보기 · 글자 · 색 → 웹 화면만 고침
만들 것: docs/feedback/TRIAGE_<날짜>.md 표 | # | 피드백 요지 | 분류 | 고칠 문서 · 파일 | TC | 판 |
규칙: "이건 내 업무 순서와 다르다" 는 A 로 먼저 본다. 같은 지적이 두 번이면 "재발" 표시.
끝 조건: 모든 줄이 분류되고, A · B · C 줄은 해당 문서 diff 초안이 있다.
```

### 5-8. 배포 전 (사람이 실행, Claude 는 준비만)

```text
[공통 머리말]
할 일: 릴리스 준비 목록을 만든다. 실행은 하지 않는다.
  - 새 마이그레이션을 기준선에 올리는 명령: ./gradlew :apps:erp-server:test --tests '*MigrationBaselineTest*' -PupdateMigrationBaseline
  - 운영 서버는 deploy/prod/run-erp.* 로만 기동(기본 비밀번호 · 가짜 어댑터 · 임시 증거 저장소면 기동 거부되는지 확인)
  - PR 설명: 바뀐 BR · TC · 마이그레이션 번호 · 남은 것
끝 조건: 사람이 붙여 넣기만 하면 되는 명령 목록과 PR 설명 초안.
```

### 5-9. 모듈 파일을 쓰며 찾은 열린 결정 (2026-11-29)

| # | 내용 | 관련 파일 | 누가 정하나 |
|---|---|---|---|
| 1 | 도면 타일을 FAC 가 만들지 FLD 가 만들지 겹쳤다 → **FAC 가 만든다** (11-29 결정, 05_FLD P4-2 고침) | 02_FAC · 05_FLD | 결정됨 |
| 2 | CST 청구 · 수금 Step 번호가 README 와 Notion 에서 달랐다 → **Notion 번호(청구 Step 8 · 수금 Step 10)로 통일** (11-29 결정, README §4-18 고침) | 08_CST | 결정됨 |
| 3 | 짝 점수 · aging 구간이 Notion 과 구현에서 달랐다 → **구현(50/30/20 bigram Dice · A~E) 유지, Notion 08 B7.3 · FR-CST-014 고침(옛 값 나란히 남김)** (11-29 결정). 현장 자료로 정밀도를 잴 때 다시 본다 | 08_CST P3 | 결정됨 |
| 4 | 보안 정책 결정 수가 32 · 36 · 39 로 문서마다 다르다. CORE P3 는 SECURITY_REVIEW §2 표에서 직접 세고 다르면 멈춘다 | 00_CORE | Claude 가 세고 사용자 확인 |
| 5 | FAC 점검 주기 근거가 "시행령 별표 3" 과 "별표 1" 로 엇갈린다 | 02_FAC §4 | 사람이 법제처 원문 확인 |
| 6 | 선금(advance payment)은 Notion 08 설계에 없다. 현장 확인 전에는 만들지 않는다 | 08_CST P1 | 현장 확인 |
| 7 | `tools/fcd_parity_export.py` 의 시제품 경로가 Windows 경로로 고정돼 있다 | 12_FCD P5 | Claude 가 고침 (다음 FCD 작업 때) |
| 8 | 웹에 되돌리기 토스트 · 자동 접근성 검사 · 공통 DataGrid 검색 · 열 숨기기가 아직 없다 | 14_WEB P4 W5~W7 | Claude (다음 웹 작업) |
| 9 | 골든 패스에 DEM · AIP · CST 청구 · 수금 단계가 없다 | 14_WEB P4-G | Claude (병합 뒤) |

법령 · 고시 값(점검 주기 · 대가 요율 · 자격 요건 · 보관 기간)은 14개 파일 모두 "⚠️ 원문 확인 필요" 로 두었다. 값을 넣는 프롬프트는 원문을 확인하고 시행일 · 근거를 붙인 규칙 시드 행으로만 넣게 한다.

---

## 6. 근거

- 모듈 목록 · 구현 상태 · 다음 Step: `README.md` §1 · §4-1 ~ §4-18 · §7 (2026-11-21 기준).
- 마이그레이션 규칙: `README.md` §2-1 (2026-10-19 전역 단조 번호 재매김).
- 저장소 규칙(BigDecimal · 권한 시드 · 범위 선언 · Modularity · golden 패리티 · 시험 실행법): 메모리 `atom-erp-cst-billing` (11-06 ~ 11-21).
- 청구 · 수금 설계: `docs/CST_BILLING_COLLECTION_DESIGN.md`. 보안 정책 32건: `docs/SECURITY_REVIEW_2026-10-19.md` §2.
- 시험 사용 안내 형식 · 화면 규칙: 시제품 `~/atom_erp/docs/pilot.md` · `~/atom_erp/CLAUDE.md`.
- 기술 버전: `gradle/libs.versions.toml` (Spring Boot 3.5.16 · Spring Modulith 1.4.13 · embedded-postgres 16.15.0), `apps/erp-web/package.json`.
- 이 ERP 를 만든 이유: 시제품 집계(2026-11-01) 잔여기성 108.9억 · 2026 세금계산서 미입금 5.5억 · 미분류 출금 15.3억. 실제 ERP 에 "들어올 돈" 을 적는 곳이 없었다.

한 줄 요약: 공통 머리말 하나와 6단계(As-Is → 매뉴얼 → 설계 → 구현 → 현장 시험 → 피드백 분류) 프롬프트, 13개 모듈 · 웹 · 골든 패스 프롬프트를 고정해, 새 Claude 세션이 이 문서만 붙여 넣어도 같은 규칙으로 ERP 전체 기능을 만들고 고치게 한다.
