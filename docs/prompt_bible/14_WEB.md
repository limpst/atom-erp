# WEB 화면 · 골든 패스 — 프롬프트 세트
# WEB Web screens and golden path — prompt set

## 1. 배경 설명

- `apps/erp-web` 은 직원과 고객이 ERP 를 쓰는 React 웹이다. 직원 화면은 도메인 그룹 G1~G6 + 공통 메뉴로 나뉜다. 고객 화면은 `/portal` 별도 레이아웃이다.
- 안전진단 회사의 사용자는 사무실 PC 와 현장 노트북 · 태블릿을 함께 쓴다. 그래서 좁은 화면, 끊기는 통신, 재전송을 처음부터 고려한다.
- 웹은 업무 규칙을 따로 계산하지 않는다. 금액 · 등급 · 판정은 서버 API 결과를 보여 준다. 웹이 하는 일은 입력 · 확인 · 오류 안내 · 승인 흐름이다.
- 받는 것: 각 모듈 `/api/v1/<모듈>/**` 응답 · problem+json 오류. 주는 것: Idempotency-Key · If-Match 를 붙인 쓰기 요청.
- 이 문서 끝(P4-G)에는 모듈을 하나 더할 때 `GoldenPathScenarioTest` 에 단계를 넣는 프롬프트가 있다.

## 2. 현황

| 구분 | 끝난 것 (README §4-13~§4-18 · apps/erp-web/README.md · 코드 근거) | 남은 것 (확인 근거) |
|---|---|---|
| 기술 | React 18.3.1 · TypeScript 5.9.3 · Vite 8.3.4 · AG Grid Community 36.2.0 · TanStack Query 5.104.4 · react-router-dom 7.18.4 · sonner 2.0.8 · uPlot (`package.json`) | OpenAPI 클라이언트 생성(00-IMPL Step 10, 지금 `src/api/*.ts` 는 손으로 씀) |
| 인증 | dev 모드(합성 사용자 전환 → `X-Actor-Id` · `X-Roles`) · oidc 모드(oidc-client-ts PKCE, `roles` · `eid` 클레임) | Keycloak 실제 연결 시험(CORE P4-4b) |
| API 규약 | `src/api/http.ts`: POST 에 Idempotency-Key 자동 · PUT/PATCH 에 마지막 ETag 를 If-Match 로 · problem+json → 토스트 `[코드] 제목` + traceId | 커서 페이징 대응(CORE P4-5) |
| 화면 | 1~4차 화면(README 화면 표): 프로젝트 · 견적 · 파이프라인 · 타임시트 · 법인카드 4종 · 보고서 · QAR · 관리 3종 · 시설물 · 도래 · 장비 · 예약 · 해체 · 감리일지 · 현장조사 2종 · 인력 · 등록요건 · 월 마감 · 원가 회계기간 · 원장 · EVM · AI · 리비전 상세 · 내 할 일 · 고객 포털 4쪽 · CST 미수 · 독촉(브랜치) | 모듈별 "(구현 예정)" 화면(각 모듈 문서 P2) |
| 표 | `src/components/DataGrid.tsx`(AG Grid 래퍼, 테마 · 빈 행 문구만) · FCD 목록 CSV(`toSafeCsv`, 수식 주입 무력화) | 공통 DataGrid 에 검색 · 열 숨기기 · CSV 내보내기가 없다(래퍼 코드 확인) |
| 토스트 | sonner `Toaster`(App.tsx) · 오류 토스트 | **되돌리기(undo) 토스트 없음**(`src` 에서 undo · 되돌리기 검색 결과 없음) |
| 접근성 | aria · role 속성 사용(코드 230곳 내외) | 자동 접근성 검사 없음(axe 등 없음) · 400px 폭 · 글자 12px · 대비 4.5 검사 없음 |
| 시험 | Vitest + MSW(테스트 파일 18개, PROMPT_BIBLE §2 기준 113개 통과) · Playwright 20개 파일(README 기준 37개) | 매뉴얼 체크리스트 ↔ E2E 연결표 · 화면 캡처 규칙 |
| 골든 패스 | `GoldenPathScenarioTest` 단계 0~10(HRQ → SAL → FAC → HRQ/CST → EQP → FLD → RPT → QAR → PTL → FCD → 수익성 · 체인 · PAN · DLQ · 경계) | DEM · AIP · CST 청구 · 수금 단계 없음(시험 코드 step 이름 확인) |

## 3. 용어 정리

| 용어 | 쉬운 뜻 | 어떻게 읽나 |
|---|---|---|
| AG Grid Community | 무료판 표 컴포넌트 | 정렬 · 필터 · 열 크기. 유료 기능은 쓰지 않는다 |
| TanStack Query | 서버 응답을 캐시하고 다시 읽는 라이브러리 | 쓰기 뒤 관련 query key 를 invalidate |
| sonner toast | 화면 구석에 잠깐 뜨는 알림 | 성공 · 오류 · 되돌리기 버튼 |
| undo window | 되돌리기를 누를 수 있는 시간 | PROMPT_BIBLE §5-2 기준 7초 |
| oidc-client-ts | 브라우저 OIDC 로그인 라이브러리 | PKCE, 공개 클라이언트 `erp-web` |
| MSW | 시험에서 HTTP 응답을 가짜로 주는 도구 | Vitest 계약 목 |
| Playwright | 실제 브라우저 E2E 시험 도구 | 백엔드 devServer + Vite 를 띄워 실제 API 로 돈다 |
| axe-core | 접근성 규칙 자동 검사 엔진 | 아직 저장소에 없다 |
| KWCAG 2.2 | 한국형 웹 콘텐츠 접근성 지침 | 00-IMPL Step 10 목표 |
| golden path | 영업 계약부터 원가까지 한 일을 끝까지 따라가는 통합 시험 | HTTP API 로만, Outbox Relay 실제 전달 |

## 4. 법령 · 업무 기준

| 기준 | 내용 | 시스템에서 쓰는 곳 | 확인 상태 |
|---|---|---|---|
| 한국형 웹 콘텐츠 접근성 지침 2.2 (KWCAG) | 대체 텍스트 · 키보드 · 명도 대비 · 오류 안내 | 모든 화면 · 접근성 E2E | ⚠️ 원문 확인 필요 (검사 항목 목록을 원문에서 옮김) |
| 장애인차별금지법 · 지능정보화 기본법의 웹 접근성 의무 | 접근성 보장 의무 대상 · 범위 | 고객 포털(외부 사용자) 우선 | ⚠️ 원문 확인 필요 (민간 기업 적용 범위) |
| 개인정보 보호법 | 화면 노출 최소화 · 가림 | 카드번호 · 주민번호 · 연락처 화면 가림, 목록 CSV | ⚠️ 원문 확인 필요 |
| 사내 규칙 (PROMPT_BIBLE §5-5-13) | 400px 폭 가로 넘침 없음 · 글자 12px 이상 · 대비 4.5 이상 · 이슈 행 노란 배경 빨간 글씨 | 공통 CSS · E2E 검사 | 사내 결정 (KWCAG 원문과 대비 기준 대조 필요) |

## 5. 결론

1. 웹은 **계산하지 않는다**. 금액 · 점수 · 등급은 서버 응답만 보여 준다. 미리보기도 서버 API 로 한다.
2. 쓰기 동작은 모두 **Idempotency-Key + 필요하면 If-Match** 를 붙인다. 재시도는 같은 키로 한다.
3. 되돌릴 수 있는 동작(확정 · 틀림 · 완료)은 **toast 되돌리기 7초**를 준다. 서버가 되돌리기를 지원하지 않는 동작(발행 · 병합 · 서명)은 확인 대화상자로 막고 되돌리기를 흉내 내지 않는다.
4. 승인 버튼은 **직무 분리를 화면에서도** 보여 준다. 본인 작성 건은 버튼 대신 이유 문장. 서버 403 도 그대로 둔다.
5. 화면 체크리스트 한 줄 = Playwright 시험 하나. 새 모듈이 생기면 **골든 패스 단계**도 같이 늘린다.

## 6. 프롬프트 세트

### P1. 현행 업무(As-Is) 인터뷰 질문지

| 역할 | 질문 | 왜 묻나 |
|---|---|---|
| 모든 직원 | 하루에 가장 많이 여는 화면 세 개는 무엇인가 | 대시보드 · 메뉴 순서 |
| 모든 직원 | 엑셀에서 꼭 쓰는 기능(필터 · 정렬 · 열 숨기기 · 복사)은 무엇인가 | DataGrid 공통 기능 |
| ENG | 현장에서 쓰는 기기와 화면 크기는 무엇인가 | 400px 폭 기준 · 터치 크기 |
| ENG | 통신이 끊긴 채 입력해야 하는 화면은 어느 것인가 | 초안 저장 · clientOpId 재전송 |
| PM | 승인할 일을 지금 어떻게 알게 되나(메일 · 메신저 · 구두) | 내 할 일 배지 · 알림 |
| PM | 실수로 누른 확정을 되돌린 적이 있나. 몇 초 안에 알아차리나 | undo window 7초 검증 |
| EXEC | 승인 화면에서 꼭 보아야 하는 숫자는 무엇인가 | 승인 패널 항목 |
| FIN | 화면 목록을 엑셀로 내보내 다시 쓰나. 어떤 열이 필요한가 | CSV 내보내기 열 · 가림 |
| AUDITOR | 화면에서 개인정보가 보이면 안 되는 곳은 어디인가 | 가림 규칙 |
| QA | 오류가 났을 때 무엇을 캡처해 보내나 | 오류 토스트 traceId 표시 |
| CUSTOMER | 포털에서 가장 먼저 보고 싶은 정보는 무엇인가 | 포털 첫 화면 |
| CUSTOMER | 화면 확대 · 화면 읽기 프로그램을 쓰는 사용자가 있나 | 접근성 우선순위 |
| 모든 직원 | 글자 크기 · 색 때문에 읽기 어려웠던 화면이 있나 | 대비 · 글자 크기 |

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: docs/process/raw/<날짜>_web.md (위 질문 13개 메모), 현장 화면 사진(사람 얼굴 · 이름 가린 것).
규칙: PROMPT_BIBLE §5-1 형식. 화면 의견은 "어느 화면 · 무엇을 하려다 · 무엇이 불편" 으로 적는다. 지어내지 않는다.
만들 것: docs/process/ASIS_WEB.md — 기기 · 화면 크기 표 · 자주 쓰는 화면 순위 · 엑셀 습관 목록 · 오프라인 입력 화면 · 확인 못 한 것.
끝 조건: 모든 의견 줄에 역할 · 화면 경로(있으면)가 있다. 마지막 줄에 확인 필요 항목 수.
```

### P2. 사용자 업무 매뉴얼

역할별 할 일: 모든 역할 — 로그인 · 메뉴 · 내 할 일 · 오류 안내 읽기. 고객(CUSTOMER) — 포털 4쪽. 모듈별 업무 순서는 각 모듈 문서 P2 에 있다. 이 문서는 공통 동작만 다룬다.

체크리스트 씨앗 (공통 동작):
1. dev 모드에서 사용자를 바꾸면 메뉴가 그 역할 권한에 맞게 바뀐다.
2. oidc 모드에서 로그인하면 토큰 `roles` 가 메뉴에 반영된다(구현 확인 필요: 실제 Keycloak).
3. 저장 버튼을 두 번 눌러도 한 건만 생긴다.
4. 남이 먼저 고친 행을 저장하면 412 안내와 "다시 읽기" 가 보인다.
5. 오류 토스트에 `[코드] 제목` 과 traceId 가 보이고 복사할 수 있다.
6. 확정 · 틀림 · 완료 뒤 7초 안에 되돌리기를 누르면 원래 상태로 돌아간다(구현 예정).
7. 표에서 검색 · 정렬 · 열 숨기기 · CSV 내보내기가 된다(공통 DataGrid, 구현 예정).
8. 내보낸 CSV 에 `=` 로 시작하는 칸이 있으면 앞에 `'` 가 붙는다.
9. 400px 폭에서 가로 스크롤 없이 주요 버튼이 보인다(검사 구현 예정).
10. 내 할 일 배지 숫자 = 목록 건수, 본인이 만든 건은 없다.
11. 본인 작성 건의 승인 버튼은 비활성이고 이유 문장이 보인다.
12. 고객 사용자는 직원 메뉴로 갈 수 없다.

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: docs/process/ASIS_WEB.md, apps/erp-web/README.md(인증 · API 규약 · 화면 표), 모듈별 docs/manual/<모듈>.md, 위 씨앗 12줄.
규칙: PROMPT_BIBLE §5-2 형식. 공통 동작만 쓴다. 모듈 업무 순서는 모듈 매뉴얼로 링크한다. 없는 기능은 "(구현 예정)".
만들 것: docs/manual/WEB.md — 화면 지도(메뉴 그룹 G1~G6 · 공통 · 포털, 경로 · 역할) · 공통 동작 · 오류 읽기 · 되돌리기 규칙 · 체크리스트 · 피드백 표.
끝 조건: 체크리스트 줄마다 E2E 파일 이름(있으면) 또는 "E2E 새로 필요".
```

### P3. 설계 맞추기

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: docs/manual/WEB.md, Notion 00-IMPL Step 10(웹 셸), apps/erp-web/src/(app · api · components · features), 모듈 설계 문서들.
규칙: 매뉴얼에 없는 화면을 넣지 않는다. 화면마다 부르는 API 를 실제 컨트롤러 경로로 적는다(없으면 "API 필요" 로 해당 모듈 문서로 보냄).
만들 것: docs/WEB_DESIGN.md
  1) 화면 목록: | 경로 | 메뉴 그룹 | 역할 | 부르는 API | 쓰기 동작 | Idempotency · If-Match | 되돌리기 | E2E |
  2) 공통 부품: DataGrid(검색 · 정렬 · 열 숨기기 · CSV · 이슈 행 강조) · UndoToast · ConfirmDialog(사유 입력) · ProblemBanner · RoleGate
  3) 상태 관리: query key 규칙(<모듈>.<자원>.<id>) · 쓰기 뒤 invalidate 목록
  4) 오프라인 화면: localStorage 초안 키 규칙(감리일지 `atom-erp.dem-log-draft.{wp}.{date}` 형식) · clientOpId 고정
  5) 접근성 검사 항목: KWCAG 원문에서 옮긴 항목 · 사내 규칙(400px · 12px · 4.5)
  6) 의존성 추가 계획: 새 npm 패키지는 이름 · 정확한 버전 · 라이선스 · 이유. 사람 승인 전 설치 금지
끝 조건: 매뉴얼 체크리스트 모든 줄이 화면 1개 · E2E 1개와 연결된다.
```

### P4. 구현 Step 프롬프트

Step 목록 (웹 차수는 README §4-14 · §4-15 · §4-17 과 apps/erp-web/README.md 제목 기준, 셸은 00-IMPL Step 10):

| Step | 이름 | 상태 |
|---|---|---|
| W1 | 1차 화면(프로젝트 · 견적 · 타임시트 · 법인카드 큐 · 보고서 · QAR · 관리 3종) | 끝남 |
| W2 | 2차 화면(시설물 · 도래 · 장비 · 예약 · 해체 · 현장조사 관리) | 끝남 |
| W3 | 3차 화면(인력 · 등록요건 · 월 마감 · 원가 기간 · 원장 · EVM · 카드 3종 · AI · 리비전 상세) | 끝남 |
| W4 | 4차 화면(파이프라인 · 감리일지 · 회차 설정 · 내 할 일) | 끝남 |
| W4b | CST 미수 · 독촉 화면(브랜치 feat/cst-billing-collection) | 끝남 (병합 전) |
| W5 | 공통 DataGrid 강화 | 다음 |
| W6 | 되돌리기 토스트 | 다음 |
| W7 | 접근성 · 좁은 화면 자동 검사 | 다음 |
| W8 | OIDC 실제 연결 · OpenAPI 클라이언트 생성 | 다음 |
| W9 | 모듈 화면 추가 (모듈 문서 P2 의 "(구현 예정)") | 다음 (모듈마다) |

#### P4-W1~W4. 기존 화면 (끝남 — 다시 만들 때 쓰는 프롬프트)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: apps/erp-web/README.md 화면 표 한 줄(예: "G2 › 시설물 /fac/buildings"), 그 모듈의 docs/manual/<모듈>.md, 컨트롤러 코드.
규칙: 표는 src/components/DataGrid.tsx 로. API 호출은 src/api/<모듈>.ts 에 모으고 src/api/http.ts 의 request 만 쓴다(fetch 직접 금지).
  서버 403 · 404 는 카드 안 안내, 409 · 412 · 422 · 428 은 화면 안 배너(412 는 다시 읽기 버튼). 승인 버튼은 본인 작성 건이면 비활성 + 이유.
  dev 사용자 · 시드 이름은 src/auth/devUsers.ts 와 백엔드 DevSeed 가 같아야 한다.
만들 것: src/features/<모듈>/<화면>Page.tsx · Vitest(MSW 계약 목: Idempotency-Key · If-Match · problem+json 확인) · e2e/<모듈>.spec.ts 1개 이상.
끝 조건: cd apps/erp-web && npm run typecheck && npm test 통과. E2E 는 npm run e2e (새 DB 전제) 통과.
```

#### P4-W5. 공통 DataGrid 강화 (다음)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: src/components/DataGrid.tsx, src/features/fcd/ 의 toSafeCsv, 각 화면의 DataGrid 사용처.
규칙: AG Grid Community 기능만(유료 Enterprise 금지). 기존 화면 props 를 깨지 않는다(새 기능은 선택 props).
  CSV 는 BOM + 수식 주입 무력화(=, +, -, @ 로 시작하면 ' 붙임). 가림 열(카드번호 · 개인정보)은 내보내기에서도 가린 값.
  이슈 행(한도 초과 · 90일 초과 · 마이너스 잔고)은 노란 배경 · 빨간 글씨, 색만으로 구분하지 않고 글자 표시도 붙인다.
만들 것: DataGrid props quickFilter · columnToggle · csvFileName · issueRow(row → 사유 문자열 | null) · 공용 toSafeCsv 를 src/components 로 옮김.
시험: Vitest — 검색 · 열 숨기기 · CSV 내용(수식 주입 칸 · BOM · 가림), 이슈 행 aria-label.
끝 조건: npm run typecheck && npm test 통과, 기존 테스트 실패 0.
```

#### P4-W6. 되돌리기 토스트 (다음)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: 모듈 매뉴얼의 "되돌리기" 절, 서버 API 목록(되돌리기 API 가 있는 동작만. 예: CST 배분 `:reverse`. 나머지는 컨트롤러 코드에서 찾아 표로 확인).
규칙: 서버에 되돌리기 API 가 없는 동작에는 undo 버튼을 붙이지 않는다. 화면에서 요청을 늦게 보내는 방식(지연 전송)은
  쓰지 않는다 — 통신이 끊기면 사용자가 저장된 줄 알기 때문이다. 되돌리기 요청도 새 Idempotency-Key 를 쓴다.
  undo window 는 7초(PROMPT_BIBLE §5-2). 7초가 지나면 버튼을 없애고, 되돌리기는 해당 화면의 정식 버튼으로만.
만들 것: src/components/UndoToast.tsx(sonner action) · useUndoableMutation 훅(실행 → 토스트 → 되돌리기 API → invalidate) ·
  적용 대상 표(화면 · 동작 · 되돌리기 API) — 대상이 아닌 동작은 이유와 함께 표에 적음.
시험: Vitest fake timers 로 6.9초 클릭 → 되돌리기 요청 1회, 7.1초 → 버튼 없음, 되돌리기 실패 → 오류 토스트.
끝 조건: npm run typecheck && npm test 통과. 적용 대상 화면마다 E2E 1줄 추가.
```

#### P4-W7. 접근성 · 좁은 화면 검사 (다음)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: docs/WEB_DESIGN.md §5 검사 항목, playwright.config.ts, e2e/helpers.ts.
규칙: KWCAG 항목은 원문에서 옮긴 목록만 쓴다. 기억으로 항목 번호를 쓰지 않는다.
  새 의존성(예: @axe-core/playwright)은 정확한 버전을 정하고 PR 설명에 적는다. 설치 · lockfile 변경은 사람 승인 뒤.
  승인 전에는 의존성 없이 할 수 있는 검사부터: 400px 폭에서 document.scrollWidth ≤ clientWidth, 계산된 font-size ≥ 12px,
  버튼 · 입력의 접근 가능한 이름 존재, 이미지 alt 존재.
만들 것: e2e/a11y.spec.ts(주요 경로 목록을 표로 순회) · 위반 목록 출력(경로 · 요소 · 규칙) · 대비 검사는 의존성 승인 뒤.
끝 조건: npm run e2e -- a11y.spec.ts 결과에 경로별 위반 수가 나온다. 첫 판은 위반 0 을 요구하지 않고 기준 목록을 커밋한다.
  다음 판부터는 위반 수가 늘면 실패.
```

#### P4-W8. OIDC 실제 연결 · OpenAPI 클라이언트 (다음)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: src/auth/auth.tsx · devUsers.ts · .env.example, deploy/keycloak/*.json, CORE P4-5 의 OpenAPI 스냅샷.
규칙: 비밀값 없음(공개 클라이언트 PKCE). 토큰은 메모리 또는 session 저장, localStorage 에 refresh token 금지(설계와 다르면 설계를 따른다).
  OpenAPI 생성 코드는 src/api/generated/ 에 두고, 손으로 쓴 src/api/<모듈>.ts 는 생성 타입을 쓰게 한 번에 한 모듈씩 바꾼다.
만들 것: oidc 모드 E2E(로컬 Keycloak 이 있을 때만 실행, 없으면 skip 사유 출력) · 생성 스크립트 · 모듈 1개 이전 예.
끝 조건: npm run typecheck && npm test 통과. Keycloak 이 없는 PC 에서 E2E 는 skip 으로 끝난다(실패 아님).
```

#### P4-W9. 모듈 화면 추가 (모듈마다 다음)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: docs/manual/<모듈>.md 의 "(구현 예정)" 줄, docs/<모듈>_DESIGN.md 화면 · API 대응표, docs/WEB_DESIGN.md 공통 부품.
규칙: 한 커밋 = 한 화면. 메뉴는 src/app/nav.ts 의 그룹에 넣고 roles 를 권한 시드와 맞춘다(시드에 없는 역할에 메뉴를 보이지 않는다).
  화면이 부를 API 가 없으면 화면을 만들지 않고 모듈 문서의 Step 으로 먼저 보낸다.
만들 것: 화면 · src/api 함수 · Vitest · E2E(매뉴얼 체크리스트 줄과 같은 이름).
끝 조건: npm run typecheck && npm test 통과, E2E 해당 파일 통과, PR 설명에 화면 캡처 1장.
```

#### P4-G. 골든 패스에 새 모듈 단계 넣기 (모듈을 하나 더할 때마다)

현재 단계(`GoldenPathScenarioTest` step 이름): 0 HRQ 직원 등록 · 1 SAL 기회 → 계약 → 프로젝트 · 예산 초안 · 2 FAC 주소 조회 등록 · 점검 주기 ·
3 HRQ 자격 · 투입 · 타임시트 ⇒ CST 인건비 · 정정 · 4 EQP ⇒ CST 장비 손료 · 5 FLD ⇒ fld.survey.completed · 6 RPT · 7 QAR ⇒ 발행 ⇒ FAC 등급 · PTL ·
8 PTL 열람 · 워터마크 · 교차 고객 404 · 9 FCD ⇒ CST 경비 · 전표 · 10 수익성 · EVM · 해시 체인 · PAN · DLQ · 경계.
아직 없는 모듈 흐름: DEM(해체 · 감리 → FAC 멸실) · CST 청구 · 수금(브랜치) · AIP(제안 → 기술자 결정).

공통 프롬프트:

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
할 일: apps/erp-server/src/test/java/com/atomeng/erp/GoldenPathScenarioTest.java 에 <새 모듈> 단계를 넣는다.
입력: README §6(시퀀스 · 마지막 확인 · 찾아 고친 연결 누락 표), docs/<모듈>_DESIGN.md 이벤트 표, 시험 파일의 step() · 기존 단계 코드.
규칙: 모든 단계는 HTTP API 로만. DB 직접 쓰기 0건(시작 때 outbox 비우기만 예외). 모듈 사이 소식은 실제 Outbox Relay 로.
  공공 API 는 WireMock 합성 응답. 사람 · 금액 · 주소 · 카드번호는 합성 값.
  금액 기대값은 API 로 읽은 단가 · 시간 · 공급가로 시험 안에서 따로 계산한 BigDecimal 과 원 단위 비교(HALF_UP).
  단계 번호는 끼워 넣지 말고 흐름 순서에 맞는 자리에 "<번호>b" 로 넣거나 마지막 확인 앞에 둔다. 기존 단계 기대값을 바꾸지 않는다.
  필요한 API 가 없으면 시험을 우회하지 말고 README §6 "찾아 고친 연결 누락" 표에 새 행을 더하고 그 API 를 먼저 만든다.
만들 것: step("<번호> <모듈> <무엇> ⇒ <받는 모듈 결과>") 블록 · 이 단계의 직무 분리 확인 1개(본인 승인 403 등) ·
  마지막 확인(10단계)에 새 모듈 항목 추가(이벤트를 낸 모듈 수 · DLQ 0 · 체인 · PAN 스캔 범위에 새 표 포함) · README §6 시퀀스 다이어그램 갱신.
끝 조건: ./gradlew :apps:erp-server:test --tests '*GoldenPathScenarioTest*' 통과(실행은 공통 머리말 13번 부하 제한 방식),
  시험 출력 "[골든 패스] 단계별 소요(ms)" 에 새 단계가 보인다.
```

모듈별 채울 내용:

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
위 공통 프롬프트의 <새 모듈> 을 아래 하나로 채워 함께 붙인다.

DEM (해체 · 구조감리) — 자리: 8 PTL 뒤 "8b":
  다른 고객의 해체 대상 건물을 FAC 에 등록 → DEM 프로젝트 · 업무 패키지 → 책임감리자 지정(HRQ 자격 확인, 자기 자신 지정 403) →
  착공 → 감리일지 1건(사진 필수 항목은 첨부 업로드 → SHA-256 확인) → 같은 clientOpId 재전송 → replayed →
  완료 신고 → dem.demolition.completed → FAC 건물 DEMOLISHED · 진행 중 도래 CANCELLED.
  확인: FAC GET 건물 상태 · GET /fac/dues 에서 빠짐 · 감리일지 내용 해시 존재.

CST 청구 · 수금 — 자리: 9 FCD 뒤 "9b" (feat/cst-billing-collection 병합 뒤):
  계약 금액 기준 청구 발행(FIN) → 합성 통장 명세 CSV 업로드(입금 줄 1, 금액 같음 · 입금자명 법인 표기 다름) →
  짝 후보(점수 90 이상) → FIN 제안 → 제안자 본인 확정 403 CST-403-010 → 다른 확정 권한자 확정 → cst.invoice.settled 1회 →
  aging(asOf) 미수 0.
  확인: 청구 합계 = 입금 배분 합계(원 단위) · 이벤트 payload 에 입금자 표기 · 계좌 별칭 없음 · PAN 스캔 범위에 bank_line 포함.

AIP (AI 제안) — 자리: 5 FLD 안 "5b":
  dev 워커 대역(테스트 소스셋의 AipWorkerPort 대역)만 켠다. 실제 vLLM 호출 금지.
  사진 1장으로 균열 탐지 Job → 제안 생성 → ENG 수락 → 감사 행 1 · 마커 없는 사진은 폭 숫자 없이 "현장 측정 필요".
  확인: Job 성공 상태(코드의 상태 이름 그대로) · 제안 결정 기록 · 추론 감사 행 수.
끝 조건: 단계 하나를 넣을 때마다 ./gradlew :apps:erp-server:test --tests '*GoldenPathScenarioTest*' 통과, 단계별 소요 시간 출력.
```

### P5. golden · 시험 프롬프트

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: apps/erp-web/src/**/*.test.tsx · src/test/(mocks · mockModules · setup) · e2e/*.spec.ts, 모듈 매뉴얼 체크리스트.
규칙: 웹에는 계산 golden 이 없다. 대신 "계약 golden" 을 쓴다: MSW 목 응답은 백엔드 통합 시험이 실제로 돌려준 JSON 모양과 같아야 한다.
  목 응답을 손으로 지어내지 않는다. 백엔드 시험에서 응답 예를 파일로 남기고(합성 값) 그 파일을 목이 읽게 한다.
만들 것 · 확인할 시험:
  계약: problem+json(code · title · detail · traceId · errors) · ETag 머리글 · Idempotent-Replayed 머리글 목이 실제와 같은지
  경계값: 400px · 1280px 폭, 빈 목록 · 1행 · 1,000행 표, 긴 한글 이름(40자) 줄바꿈
  권한: 역할별 메뉴 표(src/app/nav.ts roles) ↔ core.role_permission 읽기 권한 대조 시험(메뉴는 보이는데 403 인 곳 0)
  멱등 재전송: 네트워크 실패 뒤 재시도가 같은 Idempotency-Key 를 쓰는지(대화상자마다 키 1개)
  동시성: 412 뒤 다시 읽기 → 새 ETag 로 재저장 성공
  직무 분리: 본인 작성 건 승인 버튼 비활성 + 서버 403 둘 다
  E2E 연결: 매뉴얼 체크리스트 줄 ↔ E2E test 이름 대응표, 빠진 줄 목록
끝 조건: npm run typecheck && npm test 통과, npm run e2e 통과(새 DB), 대응표의 "E2E 없음" 줄 수를 출력.
```

### P6. 현장 시험 · 피드백

20분 시험 체크리스트:
1. 화면 머리줄의 판(커밋)을 적는다.
2. 자기 역할로 로그인해 자주 쓰는 화면 세 개를 연다.
3. 표에서 원하는 행을 찾는 데 걸린 시간을 적는다.
4. 노트북 창을 좁혀(또는 태블릿) 같은 화면을 본다.
5. 일부러 틀린 값을 넣어 오류 안내를 읽는다. 다음 행동을 알 수 있었는지 적는다.
6. 내 할 일에서 승인 1건을 처리한다.
7. 확정 뒤 되돌리기를 눌러 본다(구현된 화면만).
8. 글자 · 색 때문에 읽기 어려운 곳을 캡처한다(개인정보 가림).

피드백 질문:
- 엑셀 대신 이 표만으로 일할 수 있었나. 빠진 기능은 무엇인가.
- 오류 안내 문장만 보고 해결할 수 있었나.
- 되돌리기 7초가 짧거나 길었나.
- 좁은 화면에서 누르기 어려운 버튼이 있었나.

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: 위 체크리스트 8줄 · 질문 4개, atom_erp/docs/pilot.md 형식.
규칙: PROMPT_BIBLE §5-6 · §5-7. 캡처는 개인정보를 가린 뒤에만 받는다. 피드백 분류 E(보기 · 글자 · 색)는 웹만 고친다.
만들 것: docs/pilot/WEB_<날짜>.md — 준비(주소 · 계정은 관리자에게 받기) · 체크리스트 · 피드백 표 | # | 화면 경로 | 하려던 일 | 막힌 곳 | 바라는 것 | 판 | ·
  알려 둘 한계(되돌리기 · 공통 검색 · 접근성 검사 미구현).
끝 조건: 체크리스트 9줄 이하, 피드백 표 줄마다 화면 경로가 있다.
```

## 7. 근거

- `apps/erp-web/README.md`(실행 · 인증 · API 규약 · 화면 표 · 백엔드 조회 API) · `apps/erp-web/package.json` · `src/components/DataGrid.tsx` · `src/api/http.ts` ·
  `src/auth/auth.tsx` · `src/app/nav.ts` · `src/app/App.tsx` · `e2e/*.spec.ts`(20개 파일).
- `README.md` §4-13 · §4-14 · §4-15 · §4-16 · §4-17 · §4-18(웹 행) · §6(골든 패스 시퀀스 · 마지막 확인 · 연결 누락 표).
- `docs/PROMPT_BIBLE.md` §2 · §5-0 · §5-2(되돌리기 7초) · §5-5-13 · §5-5-14.
- `apps/erp-server/src/test/java/com/atomeng/erp/GoldenPathScenarioTest.java`(step 0~10).
- Notion 00-IMPL Step 10 https://app.notion.com/p/3fa6585be6ea81f5a8e0cbbbee406d96 .

한 줄 요약: WEB 프롬프트 세트는 1~4차 화면을 같은 규약(Idempotency · If-Match · problem+json · 직무 분리)으로 다시 만드는 방법, 남은 DataGrid · 되돌리기 · 접근성 · OIDC Step, 그리고 DEM · CST 청구 · AIP 를 골든 패스에 넣는 프롬프트를 고정한다.
