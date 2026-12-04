# PTL 고객 포털 — 프롬프트 세트
# PTL Customer portal — prompt set

작성 2026-11-29 · 기준 브랜치 `feat/cst-billing-collection` · 공통 규칙 `docs/PROMPT_BIBLE.md` §5-0

## 1. 배경 설명

- 건물주 · 관리주체(고객사)는 점검 결과를 메일 첨부와 전화로 받아 왔다. 보고서가 어느 판인지, 다음 법정점검이 언제인지 고객이 스스로 확인할 곳이 없었다.
- PTL 은 고객사가 **자기 건물 · 안전등급 · 다음 점검일 · 납품 보고서**를 보고, 견적 · 긴급점검을 요청하는 창구다.
- 가장 중요한 약속은 하나다. **다른 고객사 자료는 어떤 경로로도 보이지 않는다.** 이 약속은 앱 코드가 아니라 PostgreSQL RLS 가 지킨다.
- 받는 것: FAC(건물 · 등급 · 도래), RPT(발행 · 납품 · 정정본), SAL(견적 · 서명 요청). 보내는 것: `ptl.service-request.submitted` → SAL 리드.
- 고객 담당자 이름 · 연락처는 개인정보다. 포털은 저장을 줄이고, 누가 언제 무엇을 봤는지는 남긴다.

## 2. 현황

| 구분 | 끝난 것 (README §4-10 · §4-16 근거) | 남은 것 (README §7 근거) |
|---|---|---|
| 스키마 · 격리 | `V0030__ptl_schema.sql` 6개 표, 모든 표 `customer_id NOT NULL`, RLS ENABLE + FORCE `customer_isolation`, DB 역할 `ptl_customer`, `PortalRls.asCustomer` = `set_config` + `SET LOCAL ROLE` → `RESET ROLE`, 컨텍스트 없으면 fail-closed | tenant · portal_user · invitation · 시설 할당 표, `facility_scope` RESTRICTIVE 정책(Step 1 · 4 설계분) |
| 호출자 | `PortalAccess.require()` = CUSTOMER + PORTAL realm + cid 클레임, `PortalRealmRestrictionFilter`(고객 주체는 `/api/v1/ptl/**` 만, 403 CORE-403-010) | CUST_OWNER / MANAGER / VIEWER 역할, 초대 매직링크(72시간 · 1회) |
| 조회 | `/me` · 건물 · 등급 · 점검 일정(OVERDUE/RED/YELLOW/GREEN) · 보고서 · 알림함 · 영업 문서, 다른 고객 자원 404 PTL-404-001 + access_log DENIED | Portal BFF(DMZ · 세션 쿠키 · CSRF · CSP), iCal, 결함 지도 |
| 다운로드 | PDFBox 3 워터마크(고객사 id · KST 시각 · download id, ASCII) · 메타데이터 · 권한, 원본 해시 재검증(409 PTL-409-003), SUPERSEDED 409 PTL-409-001, 고객사별 분당 10회(429 PTL-429-001) | 202 Job · 1회용 presigned URL · 한글 글꼴 워터마크 · 대량 다운로드 탐지 · ADMIN 공개 승인 · 회수 API |
| 서비스 요청 | QUOTE · EMERGENCY(사유 · SLA 접수 + 2시간) · REINSPECTION · VERIFY_REPAIR → outbox → SAL PORTAL 리드 | SLA 타이머 · 30/60분 에스컬레이션, 알림톡 · LMS · 메일 발송 |
| 구독 | `rpt.report.delivered` · `rpt.report.superseded` · `fac.grade.recorded` · `fac.inspection.due-approaching` · `fac.inspection.overdue` · `sal.estimate.issued` · `sal.contract.ready-to-sign` | `sal.contract.signed`(tenant 자동 생성), `qar.review.approved`, `cst.invoice.*` |
| 웹 | `apps/erp-web/src/features/ptl/PortalPages.tsx` · `PortalLayout.tsx` · `ptl.test.tsx` | 조직 관리 화면(사용자 초대 · 역할 · 시설 할당) |
| 시험 | TC-PTL-01 · 02 · 03 · 04 · 05(고객사 단위) · 08, `PtlIntegrationTest` · `PtlSalContractTest` · `PdfWatermarkerTest` · `PtlMigrationTest` | TC-PTL-05(사용자 단위) · 06 · 07 · 09 · 10 · 11 · 12 |

## 3. 용어 정리

| 용어 | 쉬운 뜻 | 어떻게 읽나 |
|---|---|---|
| tenant | 포털에서 자료를 나누는 단위. 지금은 고객사(`core.client`) 하나가 tenant 하나다 | 표의 `customer_id` 열 |
| RLS (Row-Level Security) | DB 가 행마다 "이 사용자가 볼 수 있나" 를 검사하는 기능 | 정책 `customer_isolation` |
| FORCE RLS | 표 소유자에게도 RLS 를 적용하는 설정 | 이것이 없으면 소유자 계정은 정책을 건너뛴다 |
| SET LOCAL ROLE | 이 트랜잭션 동안만 DB 역할을 바꾸는 명령 | 트랜잭션이 끝나면 원래 역할로 돌아간다 |
| RESTRICTIVE 정책 | 다른 정책과 AND 로 묶이는 RLS 정책 | tenant 안에서 시설 범위를 더 좁힐 때 쓴다 |
| cid 클레임 | 포털 로그인 토큰 안의 고객사 id | 없으면 403 PTL-403-001 |
| magic link | 메일로 보내는 1회용 가입 링크 | DB 에는 토큰의 SHA-256 만 둔다 |
| 워터마크 | 내려받은 PDF 각 쪽에 찍는 고객사 · 시각 · 다운로드 번호 | 유출 파일의 출처를 찾는 근거 |
| access_log | 열람 · 다운로드 · 거부 기록 표 | append-only, 지우지 못한다 |
| SUPERSEDED | 정정본이 나와 옛 판이 대체된 상태 | 열람만 되고 내려받기는 막힌다 |
| BFF (Backend for Frontend) | 브라우저와 내부 서버 사이에 두는 전용 서버 | 세션 쿠키 · CSRF 를 여기서 처리한다 |

## 4. 법령 · 업무 기준

| 기준 | 내용 | 시스템에서 쓰는 곳 | 확인 상태 |
|---|---|---|---|
| 개인정보 보호법 — 수집 · 이용 동의, 최소 수집 | 고객 담당자 이름 · 메일 · 휴대전화를 받을 때 목적 · 항목 · 보유기간 고지 | 초대 · portal_user 등록 화면, 동의 기록 | ⚠️ 원문 확인 필요 |
| 개인정보 보호법 — 안전성 확보조치(접속기록 보관 · 점검) | 개인정보 처리 시스템 접속기록의 보관 기간 · 점검 주기 | access_log 보관 · 월 파티션 · 해시 체인(Step 14) | ⚠️ 원문 확인 필요(고시 포함) |
| 정보통신망법 — 광고성 정보 전송 제한 | 야간 광고성 알림 제한 · 수신 동의 | 알림 발송 지연(TC-PTL-11, Step 8) | ⚠️ 원문 확인 필요 |
| 시설물안전법 · 건축물관리법 — 정기점검 · 안전등급 | 다음 점검일 · 등급은 법정 기준으로 FAC 가 계산 | PTL 은 FAC 값을 그대로 표시, 재계산 금지 | ⚠️ 원문 확인 필요 |
| 전자서명법 — 전자서명 효력 | 계약 서명 · 타임스탬프(TSA) | Step 11 전자서명 | ⚠️ 원문 확인 필요 |
| 용역 계약서 — 보고서 이용 범위 | 고객이 받은 보고서의 재배포 범위 | 워터마크 문구 · 다운로드 한도 | ⚠️ 계약서 원문 확인 필요 |
| 사내 보안 정책 | 고객 계정은 포털 경로만 · 다른 고객 자원은 404 로 은닉 | `PortalRealmRestrictionFilter` · `PTL_CROSS_TENANT_ATTEMPT` | 적용됨(`docs/SECURITY_REVIEW_2026-10-19.md` PTL-01 · 03) |

- 위 표의 조문 번호 · 기간 · 횟수는 이 문서에 적지 않았다. 프롬프트가 Claude 에게 원문(법제처 국가법령정보센터 · 개인정보보호위원회 고시)을 확인하게 시킨다.
- 확인한 값은 코드 상수로 두지 않는다. 규칙 시드 행에 **값 · 근거 문서 · 시행일(effective_from)** 을 함께 넣는다.

## 5. 결론

1. 고객 격리는 **DB RLS 가 1차 방어**다. 앱 코드의 `WHERE customer_id` 는 2차다. RLS 없이 통과하는 시험은 실패로 본다.
2. 다른 고객 자원은 **403 이 아니라 404** 로 답한다. 존재 자체를 알리지 않는다. 시도는 별도 트랜잭션으로 기록한다.
3. tenant 안의 시설 범위(MANAGER · VIEWER)는 **RESTRICTIVE 정책**으로 더한다. 앱에서 거르는 방식으로 대신하지 않는다.
4. 초대 토큰 원문은 **어디에도 저장 · 로그하지 않는다.** GET 은 화면만, 수락은 POST 로만 한다(메일 미리보기 봇이 1회 토큰을 쓰지 않게).
5. 공개 범위 · 회수는 사람 결정이다. 보고서 공개 승인 · 회수(REVOKED)는 내부 ADMIN 이 하고 고객은 결과만 본다.

## 6. 프롬프트 세트

### P1. 현행 업무(As-Is) 인터뷰 질문지

| 역할 | 질문 | 왜 묻나 |
|---|---|---|
| 영업 | 1. 고객에게 보고서를 지금 어떤 방법으로 보내나(메일 · USB · 우편)? | 납품 확인 이벤트와 공개 시점 결정 |
| 영업 | 2. 한 고객사에 담당자가 몇 명이고, 건물마다 담당이 다른가? | CUST_MANAGER 시설 할당 필요 여부 |
| 영업 | 3. 담당자가 바뀌면 누가 알려 주나? 옛 담당자 계정은 언제 막나? | 비활성화 · 초대 재발송 흐름 |
| 영업 | 4. 고객 쪽 견적 요청은 어떤 경로로 오나(전화 · 메일 · 나라장터)? | 서비스 요청 종류와 SAL 리드 연결 |
| PM | 5. 정정본을 낼 때 고객에게 옛 판 폐기를 어떻게 요청하나? | SUPERSEDED 안내 문구 · 다운로드 차단 |
| PM | 6. 긴급점검 요청이 오면 몇 시간 안에 누가 전화하나? 야간 · 휴일은? | SLA · 에스컬레이션 단계(Step 9) |
| PM | 7. 고객이 결함 사진 · 보수보강 진행을 보고 싶어 하나? | 결함 지도 · 보수보강 보드 범위(Step 10) |
| PM | 8. 보수 업체가 고객 대신 자료를 올리는 일이 있나? | 업체 위임 · vendor_scope 정책 |
| 경영지원 | 9. 고객이 청구서 · 세금계산서를 포털에서 보기를 원하나? | `cst.invoice.*` 구독 여부(Step 12) |
| 경영지원 | 10. 계약서 서명은 지금 종이인가, 전자서명 서비스인가? | 전자서명 · TSA(Step 11) |
| 고객(시험 사용자) | 11. 한 사람이 여러 고객사(관리회사)를 맡나? | tenant 전환 화면 필요 여부 |
| 고객 | 12. 보고서를 내려받아 누구에게 다시 보내나(입주자 대표 · 관청)? | 워터마크 문구 · 다운로드 한도 |
| 고객 | 13. 알림은 무엇으로 받기를 원하나(알림톡 · 문자 · 메일)? 야간 알림은? | 알림 채널 · 야간 지연 |
| 고객 | 14. 회사 보안 정책상 MFA(OTP)를 쓸 수 있나? | Keycloak Required Actions |
| 보안 담당 | 15. 고객 접속기록을 얼마나 오래, 누가 점검하나? | access_log 보관 · 파티션(⚠️ 법령 확인) |

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: docs/process/raw/<날짜>_PTL.md (위 15개 질문의 인터뷰 메모, 사람 이름 · 연락처는 역할로 바꾼 것)
규칙: PROMPT_BIBLE §5-1 형식. 메모에 없는 단계는 쓰지 않는다. 추측은 "확인 필요".
  고객사 이름 · 건물 주소 · 담당자 연락처는 "고객사 A · 건물 1" 처럼 가린다.
만들 것: docs/process/ASIS_PTL.md
  - 보고서 전달 · 정정본 교체 · 견적 요청 · 긴급점검 · 담당자 교체 다섯 흐름의 단계표
  - 각 흐름의 문제(누락 · 이중 기록 · 지연)와 가린 실제 예 1개
  - mermaid flowchart 1개(보고서 납품 → 고객 확인 → 정정본)
끝 조건: 모든 단계에 "누가" 와 "어디에 적나" 가 있다. 마지막 줄에 확인 필요 항목 수.
```

### P2. 사용자 업무 매뉴얼

- 역할: CUSTOMER(다음 단계에서 CUST_OWNER · CUST_MANAGER · CUST_VIEWER 로 나눔), SALES, PM, ADMIN.
- 화면: 포털 홈 · 내 건물 · 건물 상세(등급 이력) · 점검 일정 · 보고서 목록 · 보고서 상세 · 다운로드 이력 · 서비스 요청 · 알림함 · 영업 문서 · 조직 관리(구현 예정).

체크리스트 씨앗(각 줄 = 나중에 E2E 1개):

1. 고객 A 로 로그인하면 자기 건물만 보인다(BR-PTL-001).
2. 고객 A 가 고객 B 의 보고서 id 를 주소창에 넣으면 "없음" 이 나온다(404 PTL-404-001).
3. 점검 일정이 지난 건물은 OVERDUE 로 맨 위에 보인다.
4. 납품된 보고서를 내려받으면 각 쪽 하단에 다운로드 번호가 찍힌다(BR-PTL-003).
5. 정정본이 나오면 옛 판에 "대체됨" 이 붙고 내려받기 버튼이 사라진다(BR-PTL-012, 409 PTL-409-001).
6. 1분에 11번째 다운로드는 막히고 잠시 뒤 다시 하라는 안내가 나온다(429 PTL-429-001).
7. 긴급점검 요청은 사유 없이 보낼 수 없다.
8. 견적 요청을 보내면 영업 화면에 PORTAL 리드가 생긴다.
9. 알림을 읽음으로 바꾸면 머리글 숫자가 줄어든다.
10. 내부 직원 계정으로 포털 API 를 부르면 403 이 나온다(PTL-403-001).
11. (구현 예정) OWNER 가 MANAGER 를 초대하고 건물 2개만 할당하면 MANAGER 는 그 2개만 본다.
12. (구현 예정) 73시간 지난 초대 링크는 "만료" 안내가 나온다.

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: docs/process/ASIS_PTL.md, README §4-10, apps/erp-web/src/features/ptl/*
규칙: PROMPT_BIBLE §5-2 형식. 없는 화면은 "(구현 예정)". 한 문장 한 동작.
  고객 화면 글은 고객이 읽는다. 내부 용어(RLS · outbox)를 화면 문장에 쓰지 않는다.
만들 것: docs/manual/PTL.md — 역할별 할 일 순서표, As-Is ↔ 새 단계 대응표, 위 체크리스트 12줄 + 피드백 표.
끝 조건: 체크리스트 줄마다 BR-PTL 번호 또는 "새 규칙 필요" 가 붙어 있다.
```

### P3. 설계 맞추기

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: docs/manual/PTL.md, Notion 09. 고객 포털 (PTL) · 09-IMPL https://app.notion.com/p/3fa6585be6ea81dbbba8f22aeec2d420,
      README §4-10 · §5 26번(설계와 다른 점), modules/ptl/**
할 일: docs/PTL_DESIGN.md 를 만든다(없으면 새로, 있으면 갱신).
  1) 데이터: 지금 6개 표 + 다음 표(tenant · portal_user · invitation · tenant_facility · user_facility_scope).
     설계 B3 와 지금 구현(customer_id = tenant 키, app.customer_id 하나)의 차이를 표로. 어느 쪽으로 갈지 결정 칸.
  2) 상태 전이표: published_report(PUBLISHED · SUPERSEDED · REVOKED), service_request(A6.3), invitation(발송 · 사용 · 만료 · 취소).
  3) BR-PTL 씨앗 10~20개. 예:
     BR-PTL-001 고객은 자기 tenant 행만 본다(Notion 09 번호 그대로, 나머지 002~012 도 Notion 번호를 따른다) — 이유: 계약 비밀 — 위반: 404 PTL-404-001
     BR-PTL-012 SUPERSEDED 보고서는 열람만, 내려받지 못한다 — 위반: 409 PTL-409-001
     BR-PTL-0xx 원본 해시가 다르면 내려주지 않는다 — 위반: 409 PTL-409-003
     BR-PTL-0xx 초대 토큰은 72시간 · 1회 — 위반: 410 (설계 예시 PTL-410-001)
     BR-PTL-0xx MANAGER · VIEWER 는 할당 시설만 — 위반: 404
  4) 권한표: CUST_OWNER · CUST_MANAGER · CUST_VIEWER · SALES · PM · ADMIN × (조회 · 다운로드 · 요청 · 초대 · 시설 할당 · 공개 승인 · 회수).
  5) 이벤트: 받는 것 7개(§2 표) + 다음 `sal.contract.signed`(멱등 키 = eventId, tenant 키 = clientId).
     보내는 것 `ptl.service-request.submitted`(payload = sal::api SalSubscriptionContracts.PtlServiceRequestSubmitted 와 동일).
  6) 외부: Keycloak atom-portal realm(deploy/keycloak/atom-portal-realm.json), 알림 발송 채널(미정).
규칙: 매뉴얼에 없는 기능은 넣지 않는다. 필요하면 "매뉴얼 추가 필요" 로 따로 적는다.
  법령 기준(접속기록 보관 · 야간 광고 제한)은 원문을 확인하고 근거 문서 · 시행일과 함께 적는다. 확인 못 하면 ⚠️ 로 남긴다.
끝 조건: 매뉴얼 체크리스트 모든 줄이 TC-PTL 번호 1개 이상과 연결된다.
```

### P4-1. Step 1 — ptl 스키마 · RLS · 교차 tenant 시험 하네스 (끝남 — 다시 만들 때 쓰는 프롬프트)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: Notion 09-IMPL Step 1, README §4-10 "스키마" · "고객 격리" 줄.
규칙: 모든 ptl 표에 customer_id NOT NULL → core.client. RLS ENABLE + FORCE. 정책 USING · WITH CHECK 모두
  customer_id = nullif(current_setting('app.customer_id', true), '')::uuid.
  DB 역할 ptl_customer: NOLOGIN · NOBYPASSRLS · ptl 스키마 SELECT/INSERT/일부 UPDATE, DELETE 없음, 내부 스키마 권한 없음.
  report_download · access_log 는 append-only 트리거.
만들 것:
  - 마이그레이션(지금 V0030__ptl_schema.sql 에 해당. 다시 만들 때도 기준선 파일은 고치지 않는다)
  - PortalRls.asCustomer(cid, work): 트랜잭션 안에서 set_config(…, true) + SET LOCAL ROLE ptl_customer → work → RESET ROLE.
    트랜잭션이 없거나 cid 가 없으면 예외(fail-closed)
  - 시험 하네스: ptl 스키마 표를 information_schema 로 자동 열거해 SELECT · UPDATE · INSERT WITH CHECK 를 두 고객사로 교차 검사
시험: TC-PTL-01(DB) · TC-PTL-02(컨텍스트 없음 · 빈 값 0행 · INSERT 거부)
끝 조건: ./gradlew :modules:ptl:test --tests '*PtlMigrationTest*' 와
  ./gradlew :apps:erp-server:test --tests '*PtlIntegrationTest*' 통과. 새 표를 더해도 하네스가 자동으로 검사하는지 확인.
```

### P4-2. Step 2 — Keycloak atom-portal realm (다음 — realm JSON 은 있음)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: deploy/keycloak/atom-portal-realm.json · deploy/keycloak/README.md, Notion 09-IMPL Step 2, README §5 12번(조건부 OTP).
할 일: 포털 realm 을 실제 Keycloak 에 import 해 검증하는 절차와 시험을 만든다.
  - 토큰 클레임: cid(고객사 id) + 다음 단계용 portal_user_id · portal_role. 매퍼 설정을 JSON 에 둔다.
  - Required Actions: UPDATE_PASSWORD, OWNER 는 CONFIGURE_TOTP.
  - 내부 realm 과 클라이언트 · 역할 이름이 겹치지 않게 한다.
규칙: 실제 비밀번호 · 클라이언트 비밀을 JSON 에 넣지 않는다(환경변수 자리표시자).
만들 것: realm JSON 갱신, deploy/keycloak/README.md import 절차, 토큰 → PortalAccess 변환 단위 시험(합성 JWT).
끝 조건: ./gradlew :modules:ptl:test 통과 + import 절차는 사람이 실행할 명령 목록으로 PR 설명에.
```

### P4-3. Step 3 — Portal BFF · TenantContext · SET LOCAL (서버 측 끝남 · BFF 다음)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
끝난 부분: erp-server 가 /api/v1/ptl 을 직접 제공. PortalAccess.require() · PortalRealmRestrictionFilter(403 CORE-403-010).
다음 할 일: Portal BFF(DMZ)를 둔다.
  - 세션 쿠키(HttpOnly · Secure · SameSite) · CSRF 토큰 · CSP 머리글. 브라우저는 토큰을 직접 들지 않는다.
  - BFF → erp-server 호출에 고객 컨텍스트를 서명해 싣는다(설계의 mTLS 서명 컨텍스트 머리글).
  - 다운로드 한도를 노드 메모리(PortalDownloadRateLimiter) 대신 공유 저장소로 옮긴다(서버 여러 대 대비, 보안 검토 §11 한계).
  - 커넥션 풀 재사용 때 다른 고객 응답이 섞이지 않는지 동시성 시험(고객 2 × 스레드 50 × 반복 1,000).
규칙: SET LOCAL 은 트랜잭션 밖에서 부르지 않는다. 풀에 돌려준 커넥션에 role · 설정이 남지 않음을 시험으로 확인.
시험: TC-PTL-01 회귀 + NFR-PTL-08 동시성(새 TC 번호는 설계 문서에서 받는다).
끝 조건: ./gradlew :apps:erp-server:test --tests '*PtlIntegrationTest*' 통과, 교차 응답 0건 출력.
```

### P4-4. Step 4 — tenant 자동 생성 · 초대 매직링크 · 고객 역할 · 시설 범위 (다음)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: Notion 09-IMPL Step 4 · Step 1(facility_scope 정책 SQL), README §7 PTL 줄, README §5 26번.
할 일:
 1. 마이그레이션 V<다음 전역 번호>__ptl_tenant_invitation.sql
    - portal_user(customer_id · 역할 CUST_OWNER/CUST_MANAGER/CUST_VIEWER · 상태 · keycloak sub)
    - invitation(token_hash bytea UNIQUE · portal_user_id · expires_at · used_at) — 토큰 원문 열 없음
    - user_facility_scope(portal_user_id · building_id)
    - 모든 새 표 RLS ENABLE + FORCE + customer_isolation
    - RESTRICTIVE 정책 facility_scope: CUST_OWNER 이거나 building_id ∈ 그 사용자의 할당 시설.
      대상 = published_report 등 시설에 묶인 표. 세션 변수 app.portal_user_id · app.portal_role 추가
    - 비로그인 수락 경로는 SECURITY DEFINER 함수(ptl.lookup_invitation(token_hash)) 하나로만. BYPASSRLS 계정을 만들지 않는다
 2. sal.contract.signed 구독: 고객사 tenant 가 없으면 만들고 있으면 재사용(core.processed_event 멱등).
    계약 서명자 메일로 CUST_OWNER 초대 1건. 같은 이벤트 2회 → tenant 1 · 초대 1
 3. 초대: 32바이트 난수 Base64URL → DB 에는 SHA-256 만 → 만료 = 발송 + 72시간 → 1회 사용
    GET /invite/{token} 은 화면만. POST 수락에서만 사용 처리(메일 미리보기 봇 대비)
    만료 · 사용됨 → 410(설계 예시 PTL-410-001) + 재발송 안내
 4. 수락: 본인 확인(메일 OTP) → Keycloak Admin API 로 사용자 생성 · 속성 · Required Actions. 시험은 WireMock
 5. 조직 관리 API: OWNER 만 초대 · 역할 변경 · 시설 할당 · 비활성화. OWNER 는 마지막 1명을 지우지 못한다
 6. PortalRls.asCustomer 를 (cid, portalUserId, role) 로 넓힌다. 기존 호출은 role=OWNER 로 동작(회귀 0)
규칙: 토큰 원문은 로그 · DB · 응답 · 예외 메시지에 남기지 않는다. 시험에서 로그 전체를 grep 해 확인한다.
  역할 이름은 설계 그대로 CUST_OWNER · CUST_MANAGER · CUST_VIEWER. 권한 시드는 tools/gen_role_permission_seed.py 로.
시험: TC-PTL-09(73시간 뒤 410 · 두 번째 수락 410), TC-PTL-05(사용자 단위: MANAGER 할당 2개만, VIEWER 다운로드 가능 여부는 설계 결정),
  RESTRICTIVE 정책 DB 시험(할당 표 자체에도 tenant 정책이 걸려 있는지), 이벤트 재전송 멱등.
화면: 조직 관리(AG Grid 사용자 목록 · 초대 · 역할 · 시설 할당, toast + 되돌리기 7초).
끝 조건: ./gradlew :modules:ptl:test 와 :apps:erp-server:test --tests '*PtlIntegrationTest*' --tests '*PermissionScopeDeclarationTest*'
  통과, apps/erp-web 에서 npm run typecheck && npm test 통과.
```

### P4-5. Step 5 — 시설 포트폴리오 · 대시보드 · iCal (끝남 일부 — iCal 다음)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
끝난 부분: fac::api FacQueryApi(buildingsOwnedBy · building · gradeHistory · openDues) 실시간 조회, 점검 일정 심각도 OVERDUE/RED/YELLOW/GREEN.
규칙: 다음 점검일 · 등급은 FAC 값만 쓴다. PTL 에서 법정 주기를 다시 계산하지 않는다.
다음 할 일: iCal 구독 주소(고객사별 서명 URL, 회수 가능), 대시보드 요약(건물 수 · 경과 · 30일 안 도래).
  iCal 에는 건물 이름 · 점검 종류 · 날짜만. 주소 · 담당자 정보를 넣지 않는다.
시험: TC-PTL-05 회귀, 다른 고객사 iCal 토큰 404, 회수 뒤 404.
끝 조건: ./gradlew :apps:erp-server:test --tests '*PtlIntegrationTest*' 통과.
```

### P4-6. Step 6 — 보고서 공개 게이트 · 스냅샷 프로젝션 (일부 끝남)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
끝난 부분: rpt.report.delivered → RptPublishedDocumentQuery(발행 상태 리비전만) → 공개본 + 알림. rpt.report.superseded → SUPERSEDED.
  RPT 납품만으로 공개(RPT 가 QAR 승인 없이는 발행하지 않으므로).
다음 할 일:
  - ADMIN 공개 승인 단계(PENDING_APPROVAL)와 회수 API(REVOKED, 사유 필수, 감사). 공개 승인자 ≠ 보고서 작성자
  - qar.review.approved 집계(공개 게이트 3조건 표시)
  - published_defect 스냅샷(발행 시점 결함 요약, 위치 · 사진 id 만, 기술자 이름 없음)
규칙: 회수는 되돌리기 가능해야 한다(REVOKED → PUBLISHED 는 다른 ADMIN 승인). 고객에게는 "회수됨" 만 보인다.
시험: TC-PTL-03 회귀, 회수 뒤 다운로드 409 PTL-409-002, 공개 승인 직무 분리 403.
끝 조건: ./gradlew :apps:erp-server:test --tests '*PtlIntegrationTest*' 통과.
```

### P4-7. Step 7 — 워터마크 · 다운로드 Job · 뷰어 (동기 다운로드 끝남 · 비동기 다음)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
끝난 부분: 동기 200 PDF. RLS 로 행 확인 → WORM 원본 해시 재검증 → PDFBox 3 모든 쪽 대각선 + 하단 2줄 + Info · XMP + 권한(인쇄 O · 수정/복사 X)
  → report_download(원본 · 결과 SHA-256, IP 앞 2옥텟) + access_log DOWNLOAD + 감사 EXPORT. 머리글 X-Download-Id · X-Content-SHA256.
다음 할 일:
  - 202 Job + 1회용 presigned URL(만료 짧게, 같은 URL 재사용 거부)
  - 한글 글꼴 임베드(나눔고딕 등 라이선스 확인된 글꼴) 워터마크: 고객사명 · 사용자명 · KST 시각 · download id
  - 대량 다운로드 탐지(같은 사용자 · 짧은 시간 · 많은 건) → 보안 알림
규칙: 워터마크 문구에 개인정보는 사용자명까지만. 휴대전화 · 메일은 넣지 않는다. 글꼴 라이선스 파일을 저장소에 함께 둔다.
시험: TC-PTL-04 회귀(모든 쪽 문구 · 메타데이터 · 권한), presigned 재사용 거부, 한글 문구 추출 시험.
끝 조건: ./gradlew :modules:ptl:test --tests '*PdfWatermarkerTest*' 와 :apps:erp-server:test --tests '*PtlIntegrationTest*' 통과.
```

### P4-8. Step 8 — 알림 서비스 (알림함 행 끝남 · 발송 다음)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
끝난 부분: notification 행(UNIQUE (customer_id, dedupe_key)), 구독 7개, 읽음 처리.
다음 할 일: 알림톡 · LMS · 메일 발송 포트. 시험은 가짜 어댑터. 야간 광고성 알림 지연(TC-PTL-11).
규칙: 광고성 · 정보성 구분을 알림 종류마다 시드로 정한다. 야간 시간대 · 수신 동의 요건은 정보통신망법 원문을 확인하고
  규칙 시드에 근거 · 시행일을 붙인다. 원문 확인 전에는 ⚠️ 예시 값으로 둔다. 발송 실패는 재시도 후 알림함에만 남긴다.
끝 조건: ./gradlew :apps:erp-server:test --tests '*PtlIntegrationTest*' 통과 + TC-PTL-11 통과.
```

### P4-9. Step 9 — 서비스 요청 · 긴급점검 SLA (요청 끝남 · SLA 다음)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
끝난 부분: 종류 4개, EMERGENCY 사유 필수 · sla_due_at = 접수 + 2시간, 시설 소유 확인(아니면 404), 같은 트랜잭션 outbox → SAL PORTAL 리드.
다음 할 일: SLA 타이머 · 30분 · 60분 에스컬레이션(TC-PTL-07) · 당직 조회 · 고객 화면 진행 상태.
규칙: 시간 기준은 Asia/Seoul. 에스컬레이션 알림은 멱등 키 = 요청 id + 단계. ShedLock 이 없으므로 다중 인스턴스 중복을 DB 조건부 UPDATE 로 막는다.
  2시간 · 30분 · 60분은 내부 기준이다. 값은 rule 시드(효력일)로 두고 코드 상수로 두지 않는다.
끝 조건: ./gradlew :apps:erp-server:test --tests '*PtlIntegrationTest*' --tests '*PtlSalContractTest*' 통과.
```

### P4-10 ~ P4-14. Step 10 ~ 14 (다음)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
한 번에 Step 하나만 한다. 각 Step 은 Notion 09-IMPL 의 같은 번호 절을 입력으로 쓴다.
Step 10 결함 지도 · 보수보강 보드 · 증빙 검사(TC-PTL-06 · 12), 업체 위임은 vendor_scope RESTRICTIVE 정책
Step 11 전자계약 · 전자서명 · TSA(TC-PTL-10) — 전자서명법 원문 확인, 서명 원본 해시 · 타임스탬프 토큰 보관
Step 12 청구 열람(cst.invoice.* 구독 → RLS 프로젝션) · 다국어(ko/en/vi)
Step 13 리드 스코어 · AI 보고서 Q&A(aip::api 동기 호출, 답에는 보고서 인용 필수) · 업체 협업
Step 14 보안 하드닝 · access_log 해시 체인 · 월 파티션 · 전체 오픈 캠페인(기존 고객 일괄 초대 배치)
규칙: 새 표는 모두 customer_id + RLS FORCE. TC-PTL-01 하네스가 새 표를 자동으로 검사하는지 먼저 확인한다.
끝 조건: [공통 끝 조건] + 그 Step 의 TC 통과.
```

### P5. golden · 시험 프롬프트

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
PTL 은 금액 · 점수 계산이 없어 golden 파일은 없다. 대신 아래 시험 목록을 빠짐없이 둔다.
 1. 격리(DB): ptl 표 자동 열거 × (SELECT · UPDATE · INSERT WITH CHECK · DELETE) × 고객사 2개
 2. 격리(API): 단건 엔드포인트 전부 × 양방향 → 404 + access_log DENIED 1행(별도 트랜잭션이라 본 요청이 롤백돼도 남음)
 3. 컨텍스트: 트랜잭션 밖 호출 · cid 없음 · 빈 문자열 → 0행 또는 예외
 4. 역할: 내부 역할 4종 · cid 없는 토큰 403, 무인증 401, 고객 주체로 /api/v1/rpt 403 CORE-403-010
 5. 불변: report_download · access_log UPDATE · DELETE · TRUNCATE 거부
 6. 멱등: 같은 이벤트 재배달 → 알림 1건, 같은 Idempotency-Key 서비스 요청 → 1건 · Idempotent-Replayed
 7. 다운로드: 원본 1바이트 변경 → 409 PTL-409-003, SUPERSEDED 409, 분당 한도 429
 8. 동시성: 커넥션 풀 재사용 교차 응답 0건(Step 3)
 9. 초대(Step 4): 만료 경계(71:59 성공 · 72:01 410), 동시 수락 2건 → 1건만 성공, 토큰 원문 로그 grep 0건
끝 조건: 목록 각 줄에 시험 메서드 이름이 붙어 있고 모두 통과.
```

### P6. 현장 시험 · 피드백

20분 체크리스트:

1. 고객 A 계정으로 로그인해 건물 목록 수를 확인한다.
2. 경과 건물이 맨 위에 빨간 표시로 보이는지 본다.
3. 납품 보고서 1건을 내려받아 하단 번호를 확인한다.
4. 정정 전 판에서 "대체됨" 안내를 확인한다.
5. 고객 B 의 보고서 주소를 넣어 "없음" 을 확인한다.
6. 견적 요청 1건을 보낸다. 영업 담당이 리드를 확인한다.
7. 긴급점검을 사유 없이 보내 본다.
8. 알림 1건을 읽음으로 바꾼다.
9. 막힌 곳 · 바라는 것을 피드백 표에 적는다.

피드백 질문:

- 건물 이름 · 점검 종류 표기가 고객 쪽에서 쓰는 이름과 같은가?
- 다운로드 워터마크가 보고서를 읽는 데 방해가 되나?
- 정정본 안내 문구만 보고 어느 판을 써야 하는지 알 수 있나?
- 한 담당자가 여러 고객사를 맡는 경우가 실제로 있나?
- 긴급점검 요청 뒤 고객이 기대하는 첫 연락 시간은?

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
할 일: PROMPT_BIBLE §5-6 형식으로 docs/pilot/PTL_<날짜>.md 를 만든다. 위 9줄 체크리스트와 5개 질문을 쓴다.
규칙: 시험 계정 · 주소는 관리자에게 받는다고만 적는다. 실제 고객사 이름 · 보고서는 저장소에 올리지 않는다.
끝 조건: 체크리스트 9줄 이하, 줄마다 TC-PTL 번호.
```

## 7. 근거

- `README.md` §1(모듈 그림 PTL) · §2-1(마이그레이션 규칙) · §4-10 · §4-14 · §4-16(PTL-01 · 03) · §5 26번 · §6(골든 패스 PTL 단계) · §7 PTL 줄.
- `docs/SECURITY_REVIEW_2026-10-19.md` PTL-01 · PTL-02 · PTL-03 · §11 한계(속도 제한은 노드 메모리).
- 코드: `modules/ptl/src/main/java/com/atomeng/erp/ptl/**`(PortalRls · PortalAccess · PdfWatermarker · PortalDownloadRateLimiter · PtlErrors),
  `modules/ptl/src/main/resources/db/migration/ptl/V0030__ptl_schema.sql`, `deploy/keycloak/atom-portal-realm.json`,
  `apps/erp-server/src/test/.../PtlIntegrationTest.java` · `PtlSalContractTest.java`, `apps/erp-web/src/features/ptl/`.
- Notion 09-IMPL https://app.notion.com/p/3fa6585be6ea81dbbba8f22aeec2d420 (Step 0~14 목록, Step 4 초대 · Step 1 facility_scope SQL).
- 공통 규칙: `docs/PROMPT_BIBLE.md` §5-0 · §5-1 · §5-2 · §5-6.

한 줄 요약: PTL 은 DB RLS 로 고객사 격리를 끝냈고, 다음은 sal.contract.signed 로 tenant 를 만들고 72시간 1회 초대 · 고객 역할 3종 · 시설 범위 RESTRICTIVE 정책을 더하는 일이며, 이 문서의 프롬프트가 그 순서와 시험을 고정한다.
