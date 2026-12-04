# React erp-web → Flutter 대조표 · 정리 계획 (2026-12-03, 2026-12-04 묶음 AI 재점검)

## 배경
- 화면은 두 벌이다. React `apps/erp-web` 과 Flutter `apps/erp_flutter`(web + Android) 이다.
- 두 앱은 같은 서버 API(`/api/v1/**`)를 부른다. 같은 기능을 두 번 고치는 비용이 든다.
- 목표: Flutter 가 erp-web 범위를 모두 갖추면 erp-web 을 지운다. 이 문서는 무엇이 남았는지 적는다.
- 전제: 합성 데이터만 쓴다. 서버 API 는 바꾸지 않는다.

## 현황
- **2026-12-04 묶음 AI 재점검**: erp-web `src/features/**` 14폴더와 Flutter `lib/features/**` 를 화면 · 버튼 · role gate · API 단위로 다시 대조했다(아래 "묶음 AI 재점검" 절).
  - 이전 표의 "Flutter 에 없음" 항목은 1건(내 할 일 "입금 배분 확정", 묶음 W)만 채워져 있었다. 나머지는 그대로였다.
  - 표에 없던 role gate · 4-eyes 차이를 새로 찾았다. Flutter router 는 역할을 보지 않고 nav 만 숨기므로, 화면 안 버튼이 역할을 보지 않으면 누구에게나 보였다.
  - S · M 항목을 이번에 채웠다. 남은 것: M 2건(RPT 앵커 오버레이 · 등록요건 예측 차트 계단/표식) · S 1건(RPT 등급 트리) · 시험/배포/사람 조건.
- 삭제 commit 은 브랜치 `chore/remove-erp-web` 에만 있다(push 안 함). PR 설명 초안: `docs/PR_REMOVE_ERP_WEB_DRAFT.md`.
- 경로: erp-web 화면 경로(`src/app/App.tsx`)는 모두 Flutter 에 있다. 마지막 2개 `/cst/receivables` · `/cst/dunning` 은 2026-12-03 묶음 T 에서 채웠다.
- 이번에 채운 것: 1차 6건 + 묶음 T 2건(아래 "이번에 채운 것" 표).
- 남은 것: 중간 4건, 작은 항목 약 30건. 그중 fld · aip · sal · qar 화면 항목은 다른 작업자가 고치고 있어 목록만 적었다.
- erp-web 은 지우지 않았다. 삭제 조건은 "결론" 절에 적었다.

## 용어 정리
| 용어 | 쉬운 뜻 | 어떻게 읽나 |
|---|---|---|
| parity | 두 앱의 기능이 같은 상태 | 패리티 |
| role gate | 역할이 없으면 버튼 · 화면을 숨기는 것 | 롤 게이트 |
| 4-eyes | 만든 사람과 승인하는 사람이 달라야 하는 규칙 | 포 아이즈 |
| SoD | Segregation of Duties. 직무 분리(본인 것 처리 금지) | 에스오디 |
| CST-01 | 실행예산을 작성 · 상신한 사람은 승인할 수 없다는 보안 검토 항목 | 씨에스티 공일 |
| formula injection | CSV 칸이 `=` 등으로 시작하면 스프레드시트가 수식으로 실행하는 문제 | 포뮬라 인젝션 |
| S · M · L | 작업 크기. S = 2시간 이하, M = 반나절~1.5일, L = 2일 이상 | 에스 · 엠 · 엘 |

## 결론
1. **erp-web 삭제는 아직 머지하면 안 된다.** 삭제 commit 은 만들어 두었다(`chore/remove-erp-web`, push 안 함). 아래 ☐ 조건 4개가 남았다.
2. **삭제 조건 (모두 만족해야 한다, 2026-12-04 묶음 AI 점검)**
   - ☑ 미수 현황 · 통장 대사(L) · 독촉 통지(M) 화면이 Flutter 에 있다 — 2026-12-03 묶음 T, `lib/features/cst/cst_receivables_page.dart` · `cst_dunning_page.dart`, 시험 `test/cst_receivables_dunning_test.dart` 22개.
   - ☐ 아래 "Flutter 에 없음" 표의 L · M 항목이 모두 Flutter 에 있다. — M 4건 중 원장 필터 · 장비 예약 달력 · Android 파일 저장은 묶음 AI 에서 채움. **남음: RPT 앵커 오버레이(M) · 등록요건 예측 차트 계단 · 최초 미달 표식(M) · RPT 등급 트리 펼침(S).**
   - ☑ S 항목 중 보안 관련(4-eyes · SoD · role gate) 항목이 모두 Flutter 에 있다 — 묶음 AI(아래 "묶음 AI 재점검" 표). 단 erp-web 과 Flutter 의 역할 목록이 다른 6곳은 어느 쪽이 맞는지 **사람 결정**(아래 "역할 차이").
   - ☑ 모듈별 widget test 1개 이상 — erp-web vitest 파일 18개의 모듈(http · admin · aip · cst · dem · eqp · fac · fcd · fld · hrq · inbox · ptl · rpt · sal) 모두 Flutter 시험이 있다. "같은 수준" 판정은 사람이 한다.
   - ☐ erp-web Playwright E2E 시나리오(`apps/erp-web/e2e/*.spec.ts` 9개)를 Flutter web 으로 한 번 돌려 통과한다(dev 서버 · 합성 시드). — 안 했다. Flutter web 은 canvas 라 셀렉터를 옮겨야 한다(L).
   - ☑ Render 데모(`deploy/render/Dockerfile`)와 운영 이미지(`Dockerfile.prod`)는 Flutter web 만 빌드해 서빙한다(erp-web 은 빌드에서 빠져 있음). 서버 jar 는 `-PflutterWeb` 로 Flutter web 을 담는다.
   - ☐ 사람이 결정한다: 삭제 PR 승인자 1명(제품 책임).
   - ☐ (새로) 역할 차이 6곳 결정 — 아래 표. 삭제 뒤에는 erp-web 쪽 근거가 저장소에서 사라지므로 삭제 전에 정한다.
3. **그 전까지 erp-web 은 고치지 않는다.** 버그 수정만 한다. 새 기능은 Flutter 에만 넣는다.
4. CI 는 erp-web vitest 도 계속 돌린다(`.github/workflows/ci.yml` erp-web job). 삭제할 때 그 job 도 지운다.

## 묶음 AI 재점검 (2026-12-04)

### 무엇을 대조했나
- erp-web `src/features/**`(14폴더, 화면 파일 50개) · `src/api/*.ts` · `src/app/errors.ts` · `queryClient.ts` 를 Flutter `lib/features/**` · `lib/widgets/**` · `lib/l10n/l10n.dart` 와 버튼 · role gate · 4-eyes · 필터 · KPI · 오류 표시 단위로 읽었다.
- 결과: 이전 "Flutter 에 없음" 표 18행 중 1행(내 할 일 "입금 배분 확정")만 이미 채워져 있었다. 표에 없던 role gate · 4-eyes 차이 약 25곳을 새로 찾았다.
- 원인: Flutter router 는 역할을 보지 않는다. nav 만 메뉴를 숨긴다. 그래서 화면 안 버튼이 역할을 보지 않으면 주소로 들어온 누구에게나 보였다. 서버가 403 으로 막으므로 데이터 위험은 없고, 화면 안내 차이다.

### 이번에 채운 것 (Flutter, 묶음 AI)
| 모듈 | 채운 것 | 파일 | 시험 |
|---|---|---|---|
| 공용 | Android 파일 저장(HWPX · DXF · PDF · CSV) — 앱 Downloads 폴더(없으면 문서 폴더), 같은 이름이면 "(1)", 경로 문자 제거, 저장 경로 알림 | `widgets/download_io.dart`(옛 `download_stub.dart`) · `download.dart` · `csv_export.dart` | `ai_parity_test` 저장 2 |
| 공용 | 오류에 traceId · 칸별 오류(앞 5개 "칸: 사유") · 조회 5xx 1회 재시도(500 ms 뒤). 연결 실패(status 0)는 다시 부르지 않는다 — 현장 오프라인 화면이 따로 다시 읽는다 | `l10n/l10n.dart` · `widgets/common.dart` · `widgets/loader.dart` | `ai_parity_test` 오류 3 |
| FAC | 등록 409 FAC-409-001 중복 후보 → 사유 5자 이상 → 강제 등록(force · 새 멱등 키), PNU · 동 완전 일치면 막음. 등록 = SALES · PM · SYSADMIN, 분류 = PM(상태 5종), 병합 = PM · SYSADMIN(MERGED 아님). 사용 제한 · 병합됨 배너 | `features/fac/fac_pages.dart` | `ai_parity_test` FAC 5 |
| EQP | 예약 달력 격자(오늘부터 21일 × 장비, 두 칸 눌러 기간 → 예약 요청에 미리 채움) · 겹침 미리 경고 · 409 대체 장비로 바꿔 다시 보내기 · 승인 = PM · ADMIN 이고 신청자 본인 불가(EQP-01) · 취소 = 신청자 또는 PM · 예약 요청 = PM · ENG · QR 반출 = ENG · 장비 KPI 4개 | `features/eqp/eqp_pages.dart` | `ai_parity_test` EQP 6 |
| CST | 원가 원장 필터(귀속월 · 원천 · 원가요소 · 기술자 · 정정 짝만) · 정정 짝 배지(정정 전 · 역분개 · 정정 후) · 행 수 · 짝 수 · 표준원가 합계 · 실원가 가림 안내 · 기술자 이름(직원 대장). 회계기간 화면 읽기 = EXEC · ADMIN · FIN · AUDITOR · SYSADMIN | `features/cst/cst_pages.dart` | `ai_parity_test` CST 3 |
| 관리 · 프로젝트 | 영업팀장 그룹 · QA 검토자 = ADMIN(RoleGate). 직원 고르기 = 직원 대장 `/hrq/employees`(퇴사 · 이미 등록된 직원 제외, 못 읽으면 dev 사용자). 프로젝트 투입 배정 = EXEC · ADMIN · PM | `features/admin/admin_pages.dart` · `features/projects/projects_page.dart` | `ai_parity_test` 6 |
| HRQ | 인력 KPI(직원 · 승인 대기 · 90일 내 만료 · 만료) | `features/hrq/hrq_pages.dart` | `ai_parity_test` 2 |
| DEM 감리일지 | 정정 결정 = PM · EXEC, 요청자 · 일지 작성자 본인 불가(4-eyes) · 반려 메모 필수 · 정정 요청 = LOCKED 일지 + PM · ENG · 전송 대기 초안 자동 재전송(앱 복귀 · 30초, 같은 clientOpId) | `features/dem/dem_log_page.dart` | `ai_parity_dem_fld_aip_test` |
| DEM | 자격 만료 · 임박 칩과 배너 · 감리자 공백 배너(DEM-409-006) · 지정 · 해제 = PM(지정 전 HRQ 자격 확인, 거절 사유 목록) · 검토 요청 = PM · ENG · 트랜스미털 = PM, FOR_CONSTRUCTION 미결 의견 차단 · DEM-409-002 안내 · 검토의견 = QA · PM · ENG, SUPERSEDED 불가 | `features/dem/dem_page.dart` | 같은 파일 |
| AIP | 역할별 탭 · Job 목록 5초 자동 새로고침 · 취소 = PM · ENG · 단계 전이 = SYSADMIN · 모델 승인 4-eyes(QA · EXEC 를 한 사람이 둘 다 못 함) · 제안 수용 · 거절 = PM · ENG | `features/aip/aip_page.dart` | 같은 파일 |
| FLD | 잠금 검사 미리 읽기 · 잠금 = PM, 준비 안 됨이면 비활성 · 충돌 해결 = PM · ENG · 사진 재검증 = PM · QA · AUDITOR · 설정 화면 PM · ADMIN 아니면 경고 | `features/fld/fld_admin_page.dart` · `fld_setup_page.dart` | 같은 파일 |
| FCD | 명세서 업로드 뒤 자동 확정(VALIDATED 일 때만) · 검토 큐 override = AUDITOR, 사유 필수 · 중복 큐 = FIN · 본인 카드 SoD(MERGE · SEPARATE 비활성) · 케이스 판정 = AUDITOR · EXEC, 본인 케이스 불가(FCD-403-001) · 보완 = FIN · AUDITOR · 상향 = AUDITOR · EXEC · 룰셋 YAML 파일 고르기 | `features/fcd/fcd_pages.dart` | `ai_parity_fcd_sal_ptl_test` |
| PTL | 알림 미읽음 수 · 고객사 ID 없음 안내(dev 세션) · download-id · SHA-256 줄 · PTL-409-001 안내 · 열람만 가능 버튼 | `features/ptl/portal_pages.dart` | 같은 파일 |
| SAL | 보드 KPI · 403/409/412/422/428 카드 안 배너(412 는 다시 읽음) · 끌어 놓기(LongPressDraggable) · BID_APPROVED = EXEC · 공고 필터(상태 · N일 내 마감 · 추정가격 이상 · 정정 전/취소 숨김) · 수집 = ADMIN · SYSADMIN · 기회 만들기 = SALES · 승인 뒤 다시 발행(DRAFT · PENDING_APPROVAL, SALES · EXEC) · 할인 본인 승인 불가(SAL-06) · 기회 상세 단계 버튼 = SALES | `features/sal/sal_pipeline_page.dart` · `estimates_page.dart` | 같은 파일 |

- 새 화면 문구는 ARB 끝에 더했다: `ai…`(aiFac 9 · aiEqp 14 · aiHrq 6 · aiDem 21 · aiAip 3 · aiFld 4) · `cstAi…` 6 · `fcdAi…` 12 · `portalAi…` 3 · `salesAi…` 17 · `downloadSavedAt` · `csvSavedAt` — 97개. en · vi 는 기계 번역 `NEEDS_REVIEW`. 기존 키 값은 바꾸지 않았다.
  - `fac…` · `eqp…` · `dem…` · `sal…` · `ptl…` 처럼 대문자로 바로 잇는 이름을 피한 이유: `test/y2_l10n_test.dart` · `fld_l10n_test.dart` · `ptl_l10n_test.dart` 가 접두사별 키 수를 정확히 센다.
- lib/ 에 새 한국어 리터럴 없음(`test/ag_l10n_test.dart` 상한 그대로).

### 남은 것 (큰 항목 · 이번에 안 한 것)
| 항목 | 모듈 | 크기 | 이유 · 할 일 |
|---|---|---|---|
| 앵커 오버레이(페이지 상자 · 블록 강조 · 표 · 본문 블록 선택 공유) | RPT | M | `GET /rpt/revisions/{r}/anchors`(mm 좌표, A4 210 × 297, SCALE 1.25 px/mm). Flutter 는 Stack + Positioned 로 그린다 |
| 등급 트리(동 → 층 → 부재) 펼침 · 근거 표 · 규칙 · SHA 줄 | RPT | S | 지금은 부재 평면 표. `scopeTree.floorScores · buildingScores` 로 ExpansionTile |
| 등록요건 예측 차트 계단 · "최초 미달" 세로 표식 · 필요선 점선 | HRQ | M | 공용 `widgets/line_chart.dart` 에 stepped · marker 를 더해야 한다 |
| EVM 추이 한 차트(오른쪽 축) | CST | S | Flutter 는 같은 자료를 두 차트(금액 · 지수)로 보인다. 기능은 같아 남은 조건에서 뺐다 |
| erp-web Playwright E2E 9개를 Flutter web 으로 | 공용 | L | Flutter web 은 canvas 라 셀렉터(Semantics) 로 다시 써야 한다 |
| 감리원 지정 폼 안 즉시 자격 미리 보기 | DEM | S | 지금은 제출 뒤 확인 대화상자로 대신 |
| FLD 관리 KPI 줄 · FCD 가져오기 KPI(배치 · 미확정 · 행 오류) | FLD · FCD | S | 보조 표시 |
| QA 검토자 배정 화면 | QAR | — | erp-web 에도 배정 화면이 없다(API `rptApi.assign` 미사용). 차이 아님 |

### 역할 차이 — 사람 결정 (erp-web 과 Flutter 의 역할 목록이 다르다)
삭제하면 erp-web 쪽 근거가 저장소에서 사라진다. 그래서 삭제 전에 어느 쪽이 맞는지 정한다. 서버 권한 시드가 최종 기준이다. 이번에 바꾸지 않았다.

| 버튼 | erp-web | Flutter(지금) | 파일 |
|---|---|---|---|
| 자격 승인 · 반려 | ADMIN | ADMIN · QA · SYSADMIN | `hrq/HrqPeoplePage.tsx` ↔ `hrq_pages.dart` |
| HRQ 월 재오픈 | SYSADMIN | SYSADMIN · EXEC | `HrqMonthClosePage.tsx` ↔ `hrq_pages.dart` |
| 타임시트 승인 | PM | PM · ADMIN · EXEC | `TimesheetPage.tsx` ↔ `timesheet_page.dart` |
| 타임시트 정정 | PM · ADMIN | 본인 또는 PM · ADMIN · EXEC | 같은 파일 |
| 타임시트 adjustment 표시 | ADMIN | 모두 | 같은 파일 |
| 장비 QR 라벨 발급 | ADMIN · SYSADMIN | ADMIN · QA · PM | `EquipmentPage.tsx` ↔ `eqp_pages.dart` |

- 이번에 erp-web 쪽으로 맞춘 역할 변경 1건: 공고 "지금 수집" 이 SALES · ADMIN → **ADMIN · SYSADMIN**(SALES 는 버튼이 없어짐). 서버 권한과 다르면 되돌린다.

### 확인 (묶음 AI)
- `flutter analyze`: 경고 · 오류 0, info 4(dem · eqp · fld 기존 코드).
- `flutter test`: 643 통과 · 6 건너뜀(live 서버 시험). 이번 추가 72개 = `ai_parity_test` 28 · `ai_parity_dem_fld_aip_test` 22 · `ai_parity_fcd_sal_ptl_test` 13 · `l10n_review_tool_test` 9. 기존 시험 삭제 · 건너뜀 없음.
  - 기존 시험 수정: `y2` · `ab` · `ag` · `fld` · `ptl` l10n 시험의 `x-review` 검사가 `NEEDS_REVIEW` 와 `REVIEWED` 를 둘 다 받게 넓혔다(번역 검수 도구가 REVIEWED 로 바꾸므로).

## 이번에 채운 것 (2026-12-03)
| 항목 | 모듈 | 파일 | 시험 |
|---|---|---|---|
| 원가 대사 상세 HRQ · CST 칸이 늘 비어 있던 버그. 서버 키는 `hrqMandays` · `cstMandays` 다 | CST | `lib/features/cst/cst_pages.dart` | `parity_test` 원가 대사 상세 |
| 표준 노임 단가 화면 role gate(ADMIN · EXEC · FIN · SYSADMIN) | CST(관리) | `lib/features/admin/admin_pages.dart` | `parity_test` ENG 안내 |
| 단가 승인 · 반려 = EXEC 만, 등록자 본인 승인 비활성(4-eyes), 수정 = ADMIN 만 · 종료일 칸 추가, 종료 = 종료일이 없거나 오늘 뒤 | CST(관리) | 같은 파일 | `parity_test` EXEC · ADMIN |
| 새 프로젝트 = SALES · PM 만. 예산 상신 = PM · ADMIN · FIN, 예산 승인 = EXEC · ADMIN · FIN 이고 작성 · 상신자 본인은 비활성(CST-01) | CORE · CST | `lib/features/projects/projects_page.dart` | `parity_test` 프로젝트 3개 |
| FCD 가져오기 배치 목록 CSV 내보내기(BOM · formula injection 방지) | FCD | `lib/features/fcd/fcd_pages.dart`, 공용 `lib/widgets/csv_export.dart` | `parity_test` CSV 3개 |
| 공용 부품 `RoleGate` · `selfApprovalBlock` | 공용 | `lib/widgets/role_gate.dart` | `parity_test` 4-eyes |
| 미수 현황 · 통장 대사 `/cst/receivables`(L): aging 표 · KPI · 청구서 미수 목록(CSV) · 짝 후보(점수 풀이) · 배분 제안(FIN) · 확정 대기 확정/반려(EXEC · ADMIN) · 통장 명세 업로드(기기 미리보기 → 확정, 50 MB · Idempotency-Key 1개) · 출금 계정 확정 + 확정된 줄 사유와 함께 바꾸기(force) · 409 = 안내 + 다시 읽기 | CST | `lib/features/cst/cst_receivables_page.dart` · `cst_billing_api.dart` | `cst_receivables_dunning_test` 화면 · 업로드 · role gate · 409 |
| 독촉 통지 `/cst/dunning`(M): L0 · L1 · L2 3단계 칩 · 상태별 KPI · 초안 만들기(FIN, 기준일) · 결재(EXEC · ADMIN, 본인 초안 불가 4-eyes) · 보냄 기록 · 보류(사유) · 본문 보기 · 409 다시 읽기 | CST | `lib/features/cst/cst_dunning_page.dart` | 같은 파일 |
| 보고서 리비전 QAR 패널 "AI 검토 결과" 버튼 → `/qar/rounds/:roundId/ai-review`(라운드가 있을 때, QA · SYSADMIN · PM · ENG) | RPT · QAR | `lib/features/rpt/rpt_pages.dart` | 같은 파일 |

## 근거 — 대조표

### 같음 (Flutter 에 있음)
- 홈 · 프로젝트 목록/상세(투입 인원 · 실행예산 · 수익성 · EVM · 원장) · 관리 3화면 · 타임시트 · 인력/자격 · 등록요건 · HRQ 월 마감.
- FCD 4화면(검토 큐 · 가져오기 · 룰셋 · 카드) · 원가 회계기간 · 원가 원장/EVM · 장비 · 교정 · 장비 반출(QR 토큰 입력).
- 시설물 목록/상세 · 점검 도래 · 보고서 · QAR 검토 · 리비전(HWPX · DXF 받기) · 해체 감리 · 감리일지 · 고객 포털 4화면 · 내 할 일.
- 공통 규약: Idempotency-Key · ETag/If-Match · problem+json · dev 사용자 선택 · 테마 전환.

### Flutter 에 없음 (채워야 erp-web 을 지울 수 있다)
| 항목 | 모듈 | API | 크기 | 비고 |
|---|---|---|---|---|
| ☑ ~~미수 현황 · 통장 대사 화면~~ — 2026-12-03 묶음 T 에서 채움 | CST | `/cst/receivables/*` · `/cst/allocations*` · `/cst/allocation-proposals/*` · `/cst/receipts:upload` · `/cst/bank-lines*` | L | `features/cst/cst_receivables_page.dart` |
| ☑ ~~독촉 통지(4-eyes) 화면~~ — 2026-12-03 묶음 T 에서 채움 | CST | `/cst/dunning:run` · `/cst/dunning/notices` · `:approve` · `:sent` · `/cst/dunning/invoices/{id}:hold` | M | `features/cst/cst_dunning_page.dart` |
| 내 할 일 출처 "입금 배분 확정" | CST | `/cst/inbox/allocation-proposals` | S | `api/erp_api.dart` inboxSources(공유 파일이라 묶음 T 범위 밖). 확정 · 반려는 미수 화면 "확정 대기 제안" 에서 이미 된다 |
| 원장 필터(기간 · 원천 · 요소 · 기술자 · 정정 쌍) · 정정 쌍 배지 | CST | 클라이언트 계산 | M | `cst_pages.dart` |
| EVM 추이 한 차트(PV · EV · AC + CPI/SPI 오른쪽 축) | CST | `/evm/snapshots` | S | 공용 `line_chart.dart` 에 오른쪽 축 |
| 장비 예약 달력 격자(날짜 × 장비, 두 칸 눌러 기간 선택) | EQP | `/eqp/reservations` | M | `eqp_pages.dart` |
| 장비 예약 겹침 미리 경고 · 409 대체 장비로 바꾸기 버튼 · 승인자 ≠ 신청자 | EQP | `/eqp/reservations` | S | `eqp_pages.dart` |
| 시설물 중복 후보(FAC-409-001) + 사유 넣고 강제 등록, 등록 · 분류 · 병합 role gate | FAC | `/fac/buildings` | S | `fac_pages.dart` |
| 등급 트리(건물 → 층 → 부재) 펼침 보기 | RPT | `/rpt/revisions/{r}/grade` | S | `rpt_pages.dart`(QAR 부분 제외) |
| 앵커 오버레이(페이지 상자 · 블록 강조) | RPT | `/rpt/revisions/{r}/anchors` | M | `rpt_pages.dart`, API 는 이미 있음 |
| 감리 정정 반려 메모 필수 · 승인 역할 PM/EXEC · 온라인 복귀 때 자동 재전송 | DEM | `/dem/daily-logs/*` | S | `dem_log_page.dart` |
| 감리원 자격 만료 경고 칩 · 트랜스미털 PM gate | DEM | `/dem/work-packages/*` | S | `dem_page.dart` |
| 인력 KPI(직원 · 대기 · 90일 내 만료 · 만료) · 등록요건 KPI · 예측 차트 계단/표식 | HRQ | `/hrq/*` | S | `hrq_pages.dart` |
| FCD 명세서 업로드 뒤 자동 확정 · 중복 큐 FIN gate · 본인 카드 SoD · 룰셋 YAML 파일 고르기 | FCD | `/fcd/*` | S | `fcd_pages.dart` |
| 포털 알림 미읽음 수 · 고객사 ID 없음 안내 · 다운로드 ID 표시 | PTL | `/ptl/*` | S | `portal_pages.dart` |
| 직원 고르기를 `/hrq/employees` 로(지금은 dev 사용자 고정 목록) | 관리 · 프로젝트 | `/hrq/employees` | S | `admin_pages.dart` · `projects_page.dart` |
| 오류 표시에 traceId · 칸별 오류 · 4xx 아닌 오류 1회 재시도 | 공용 | — | S | `widgets/common.dart` act() |
| Android 파일 저장(HWPX · DXF · PDF · CSV) | 공용 | — | M | `widgets/download_stub.dart` |

### 다른 작업자 범위 — 목록만 (fld · aip · sal · qar)
| 항목 | 모듈 | 크기 |
|---|---|---|
| 파이프라인 보드 끌어 놓기(drag and drop) | SAL | M |
| 보드 KPI(진행 수 · 가중 금액 · 수주/계약) · 403/412/409 거절 배너 | SAL | S |
| 공고 필터(상태 · N일 내 마감 · 최저가 · 대체/취소 숨김) · 수집 버튼 역할 ADMIN/SYSADMIN | SAL | S |
| 할인 승인: 본인 견적 차단(SAL-06) | SAL | S |
| AI Job 목록 5초 자동 새로고침 · 역할별 탭 | AIP | S |
| 구역 잠금 점검 미리 읽기 · PM gate | FLD | S |
| QA 검토자 직원 고르기 `/hrq/employees` | QAR | S |

### Flutter 에만 있음
- 현장조사 기록 오프라인 화면 `/fld/field`(도면 핀 · 로컬 큐 · HLC · 자동 동기화).
- 모든 표의 검색 칸 · 3단 정렬. 프로젝트 상태 필터. 등록요건 기준일 입력.
- 감리원 해제 버튼 · 리비전 반려 버튼. 900 px 미만 drawer 배치. Android 빌드.
- Android OIDC 로그인(custom scheme · 안전 저장 · refresh, 2026-12-03).

## 확인 방법
- 대조는 erp-web `src/app/App.tsx` · `nav.ts` · `features/*` · `api/*.ts` 와 Flutter `lib/app/router.dart` · `nav.dart` · `features/*` · `api/*.dart` 를 화면 · 버튼 · API 단위로 읽어 만들었다(2026-12-03).
- 이번 변경 시험: `flutter test` 77개 통과 · 5개 건너뜀(live 서버 시험) · `flutter analyze` 경고 0(info 6건은 dem · eqp · fld 기존 코드).
- 묶음 T(2026-12-03): `flutter test` 244개 통과 · 6개 건너뜀(전 222개 + 새 22개) · `flutter analyze` 경고 0(info 4건은 dem · eqp · fld 기존 코드).
- 묶음 T 의 서버 권한 차이(사람 결정): AI 검토 결과 API `GET /qar/rounds/{id}/ai-review` 는 `qar:suggestion:read` 이고 시드는 QA 만이다. 화면 버튼은 QA · SYSADMIN · PM · ENG 에게 보이지만 SYSADMIN · PM · ENG 는 지금 서버가 403 을 준다. 권한 시드 마이그레이션은 이번 범위가 아니다.
  - 2026-12-04 묶음 W: `V0083` 으로 해소 — PM · ENG(PROJECT, 투입 프로젝트만) · SYSADMIN(ALL)에 `qar:suggestion:read` 시드. 버튼 역할(QA · SYSADMIN · PM · ENG)과 서버 권한이 같다. 결정 · 조치 메모는 그대로 QA.

## 한 줄 요약
묶음 AI 로 보안 S 항목 · 원장 필터 · 예약 달력 · Android 저장까지 Flutter 에 채웠고 삭제 commit 은 `chore/remove-erp-web` 에 준비했다. RPT 앵커 · 등급 트리 · 예측 차트 · Flutter web E2E · 역할 차이 결정 · 승인자 1명이 남아 아직 머지하면 안 된다.
