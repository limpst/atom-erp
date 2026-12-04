# FAC 시설물 마스터 — 프롬프트 세트
# FAC Facility master — prompt set

## 1. 배경 설명

- 안전진단 회사의 모든 일은 "어느 건물의 어느 부재" 에 붙는다. FAC 는 그 건물(시설물)의 정본 대장이다.
- 건물은 시설물안전법 종별(1종 · 2종 · 3종)과 건축물관리법 대상 여부에 따라 점검 종류와 주기가 달라진다. FAC 는 분류를 기록하고, 규칙표로 다음 점검일을 계산한다.
- 점검 보고서가 발행되면 안전등급(A~E)을 이력에 쌓는다. 등급 이력은 고칠 수 없다. 정정은 새 행으로만 한다.
- 받는 것: RPT `rpt.report.published`(등급 · 수행일), FLD `fld.defect.recorded`(부재 결함 참조), DEM `dem.demolition.completed`(멸실).
- 주는 것: `fac.inspection.due-approaching` → SAL 리드, `fac.grade.recorded` · `fac.grade.critical-detected`, 위치 노드 · 시설물 조회(fac::api `FacQueryApi`) → FLD · RPT · PTL · DEM.

## 2. 현황

| 구분 | 끝난 것 (README §4-1 · §4-9 · §4-14 근거) | 남은 것 (Notion 02-IMPL 진척 · README §5-16 · 17 근거) |
|---|---|---|
| 스키마 | `V0005__fac_schema.sql` 14개 표 · `V0006` 주기 규칙 ⚠️ 예시(approved_by NULL) · `V0007` 노드 병합 · ext `V0008` PostGIS | RLS(BR-FAC-012) · 도면 타일 표 |
| 등록 · 중복 | `POST /api/v1/fac/buildings`(멱등) · 중복 = PNU + 동 일치 + 주소 · 명칭 유사도 0.85 · 409 후보 · 사유 남긴 강제 등록 | 반경 50m 중복(PostGIS 프로필 이후) |
| 대장 ACL | `JusoClient` · `BuildingRegisterClient`(총괄표제부 · 표제부 · 층별개요) · 재시도 3회 · PNU 캐시 24h · 일일 쿼터 · 장애 → 수기 모드 · `GET /register-lookup` | 공공 API 명세 확인 · CircuitBreaker · 좌표 지오코딩 |
| 분류 | `PUT /{id}/classification`(PM 확정, 근거 필수 BR-FAC-003) | 법적 분류 제안 엔진(Step 6) |
| 병합 | `POST /buildings/{id}/merge` · `fac.building.merged` · TC-FAC-011 | core.project_facility 재연결(표 없음, 보류) |
| 위치 계층 | ltree 노드 CRUD · 그리드 생성(`3F-C-X2Y3`) · 이동 · 결함 참조 노드 삭제는 대체 노드 필수(BR-FAC-010) · `fac.node_defect_ref` 읽기 모델 | 층당 구역 3×3 분할 · COPY 대량 생성 |
| 등급 | `GradeRecordingService` · `fac.forbid_grade_mutation()` 트리거 · D · E → critical 이벤트(BR-FAC-011) · 실제 RPT 발행 흐름으로 시험 | — |
| 주기 · 도래 | `InspectionCycleEngine`(기준일 유효 규칙 · 등급 일치 우선 · 상위 점검 갈음 · 최초 점검 · calc_trace) · `DueScanScheduler` 180 · 90 · 30 · 경과 1회 발행 · `GET /fac/dues` | 규칙 원문 확인 · 승인 · Python golden(없음) |
| 멸실 | `DemolitionCompletedListener` → `Building.recordDemolition()` · 진행 중 도래 CANCELLED · `fac.building.demolished` · 재배달 멱등 | 건축물대장 말소 확인 단계(새 규칙 후보) |
| 웹 | `/fac/buildings` · 등록 마법사 · 상세(위치 트리 · 등급 이력 · 도래 · 분류 · 병합) · `/fac/dues` | 도면 뷰어 · SCR-FAC 나머지(Step 12) |
| 미착수 | — | 도면 업로드 · 타일링(Step 8) · RLS · FLD 오프라인 패키지(Step 13) · 과거 실적 이관(Step 14) |
| 도면 시트 그림 (2026-12-03) | `V0058` `fac.drawing_version` + `mime_type` · `size_bytes` · 같은 원본 SHA-256 유일(멱등) · 단일 이미지 모드(tile_status DONE · tile_prefix NULL) · API `POST /api/v1/fac/buildings/{buildingId}/drawings`(multipart) · `GET /buildings/{buildingId}/drawings` · `GET /drawings/{id}` · `POST /drawings/{id}/versions` · `GET /drawings/{id}/image[?version=]`(ETag · 304 · `X-Image-Width/Height`) · 권한 `fac:drawing:read`(EXEC · SALES · PM · ENG · QA · ADMIN · SYSADMIN · AUDITOR) · `fac:drawing:write`(PM · ENG · SYSADMIN), 모두 ALL · 코드 `DrawingController` · `DrawingService` | 타일러(tile_prefix) · `fac.drawing.version-published` 이벤트 · FLD 패키지 청크(Step 4 · 13) |

## 3. 용어 정리

| 용어 | 쉬운 뜻 | 어떻게 읽나 |
|---|---|---|
| site · building | 대지(단지) · 동 하나 | building 은 반드시 한 site 에 속한다(BR-FAC-001) |
| PNU | 필지 고유 번호 | 중복 탐지 키의 한 부분. 동 명칭과 함께 유일 |
| 표제부 · 총괄표제부 | 건축물대장의 동 단위 · 단지 단위 요약 | 연면적 · 층수 · 구조 · 사용승인일을 가져온다 |
| 시특법 종별 | 시설물안전법의 1종 · 2종 · 3종 구분 | 코드 CLASS1 · CLASS2 · CLASS3 · NONE |
| 점검 종류 | 정기안전점검 · 정밀안전점검 · 정밀안전진단 · 긴급 · 건축물관리법 정기점검 | 코드 REGULAR · DETAILED · PRECISION_DIAG · EMERGENCY · BMA_CHECK |
| 안전등급 | 점검 · 진단 결과 상태 등급 | A~E. D · E 는 critical |
| 갈음 (substitution) | 상위 점검을 하면 하위 점검을 한 것으로 보는 규칙 | 규칙의 `substitutes` 열 |
| 도래 (due) | 다음 점검 기한 | 180 · 90 · 30일 전 · 경과에 한 번씩 알림 |
| calc_trace | 다음 점검일 계산 근거 기록 | 규칙 ID · 주기 · 기준일 · 법령 근거 문자열 |
| ltree | 트리 경로를 문자열로 저장하는 PostgreSQL 형식 | site.building.floor.zone.member |
| 멸실 | 건물이 해체되어 없어진 상태 | 상태 DEMOLISHED, 진행 중 도래 취소 |

## 4. 법령 · 업무 기준

| 기준 | 내용 | 시스템에서 쓰는 곳 | 확인 상태 |
|---|---|---|---|
| 시설물의 안전 및 유지관리에 관한 특별법 · 시행령 | 1 · 2 · 3종 범위, 정기 · 정밀안전점검 · 정밀안전진단 실시 시기 | `SitbeopClass` · `inspection_cycle_rule` · 분류 확정 | 주기: 시행령 제8조 · 제10조 · 별표 3 원문 대조 끝(V0075, 2026-12-03, `docs/INSPECTION_CYCLE_RULES.md`) — QA 승인 대기. 종 분류(별표 1 · 1의2)는 ⚠️ 원문 확인 필요 |
| 시설물안전법의 안전등급 기준 | A~E 등급의 뜻과 등급별 점검 주기 차이 | `Grade` · 등급별 규칙 행 | 등급별 주기는 별표 3 표로 확인(V0075). 등급 정의(별표 8)는 ⚠️ 원문 확인 필요 |
| 제3종 시설물 지정 | 지자체가 지정하는 3종 | 분류 근거 스냅샷(지정 문서) | ⚠️ 원문 확인 필요 (지정 · 해제 절차) |
| FMS 시설물통합정보관리시스템 | 시설물 정보 · 점검 결과 등록 | FMS 번호 칸 · 결과 등록 기한(아직 없음) | ⚠️ 원문 확인 필요 (누가 · 언제까지 등록하나) |
| 건축물관리법 · 시행령 | 정기점검 대상 · 최초 시기 · 주기, 긴급점검, 소규모 노후 건축물 점검 | `BMA_CHECK` 규칙 | 정기점검 주기: 법 제13조제3항 원문 대조 끝(V0075 — 최초 5년 · 3년마다 전날까지). 대상(시행령 제8조) · 긴급점검은 ⚠️ 원문 확인 필요 |
| 건축물관리법 해체 허가 · 신고 · 해체감리 · 멸실신고 | 해체 절차와 대장 말소 | DEM 완료 → FAC 멸실 | ⚠️ 원문 확인 필요 (멸실 시점을 신고일 · 대장 말소일 중 무엇으로 볼지) |
| 도로명주소 검색 API (행정안전부) | 주소 → 도로명 · 지번 · PNU 구성 요소 | `JusoClient` | ⚠️ 명세 확인 필요 |
| 건축HUB 건축물대장정보 서비스 (공공데이터포털) | 총괄표제부 · 표제부 · 층별개요 | `BuildingRegisterClient` · `RegisterTranslator` | ⚠️ 명세 확인 필요 (필드 · 쿼터) |
| PNU 구성 규칙 | 시군구 · 법정동 · 대지구분 · 본번 · 부번 | 중복 탐지 · 대장 조회 키 | ⚠️ 원문 확인 필요 |

규칙: 주기 · 최초 점검 시기 · 종별 범위는 `inspection_cycle_rule` 행으로만 넣는다. 행마다 `effective_from` · `legal_reference`(법령 이름 · 조문 · 별표, 원문 확인한 그대로) ·
`approved_by` · 승인일을 채운다. `approved_by` 가 NULL 인 행은 화면에 "⚠️ 예시 규칙" 을 표시한다. 코드에 개월 수를 쓰지 않는다(BR-FAC-006).

## 5. 결론

1. 건물은 **한 번만** 등록한다. 중복이면 409 와 후보를 보여 주고, 강제 등록은 사유를 남기게 하고, 나중에 병합으로 정리한다.
2. 안전등급은 **RPT 발행 이벤트로만** 기록하고, 이력은 DB 트리거로 얼린다. 정정은 correction_of 새 행.
3. 다음 점검일은 **기준일에 유효한 규칙**으로 계산하고 근거(calc_trace)를 남긴다. 규칙 값은 원문 확인 · 승인 전까지 예시다.
4. 공공 API 가 멈춰도 일은 계속된다. 재시도 3회 뒤 **수기 모드**로 넘어가고, 수기 값은 출처(MANUAL)를 남긴다.
5. 결함이 달린 부재와 멸실 건물은 **지우지 않는다**. 대체 노드 지정 · 상태 전환으로만 처리한다.

## 6. 프롬프트 세트

### P1. 현행 업무(As-Is) 인터뷰 질문지

| 역할 | 질문 | 왜 묻나 |
|---|---|---|
| SALES | 점검 대상 건물 목록은 지금 어디에 있나(엑셀 · FMS 화면 · 계약서) | 원천 · 이관(Step 14) |
| SALES | 다음 점검 시기를 어떻게 알아내나. 놓친 적이 있나 | 도래 알림 기준 |
| SALES | 같은 건물을 다른 이름으로 두 번 관리한 적이 있나 | 중복 탐지 · 병합 |
| PM | 시특법 종별과 건축물관리법 대상 여부는 누가 무엇을 보고 정하나 | 분류 근거 스냅샷(BR-FAC-003) |
| PM | 3종 지정 문서는 어디서 받나 | 분류 근거 첨부 |
| PM | 건축물대장 값과 현장이 다르면(증축 · 용도변경) 어떻게 기록하나 | RECLASSIFY_REQUIRED · 수기 보정 |
| PM | 한 단지에 동이 여러 개면 보고서와 등급은 동마다인가 단지 전체인가 | site · building 등급 단위 |
| ENG | 층 · 구역 · 부재 번호는 어떤 규칙으로 붙이나. 예를 보여 줄 수 있나 | MemberCode 형식 |
| ENG | 도면은 어떤 형식(PDF · DWG · 종이)으로 받나. 판이 바뀌면 어떻게 하나 | 도면 버전(Step 8 · BR-FAC-009) |
| ENG | 결함이 있던 기둥 번호가 다음 회차에 바뀐 적이 있나 | 노드 이동 · 대체(BR-FAC-010) |
| QA | 등급이 정정된 적이 있나. 그때 무엇을 남겼나 | correction_of 흐름 |
| QA | 점검 결과를 FMS 에 누가 언제까지 등록하나 | FMS 등록 기한 규칙 후보 |
| EXEC | D · E 등급이 나오면 지금 누구에게 어떻게 알리나 | critical 알림 대상 |
| PM | 해체 건물은 언제 목록에서 빼나(해체 완료 · 멸실신고 · 대장 말소) | 멸실 시점 |
| CUSTOMER | 관리주체로서 보고 싶은 건물 정보는 무엇인가 | PTL 공개 범위 · RLS |
| ADMIN | 과거 실적(건물 · 등급 · 수행일) 자료는 몇 년치 · 어떤 형식인가 | 이관 범위 |

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: docs/process/raw/<날짜>_fac.md (위 질문 16개 메모), 건물 관리 엑셀 · 실적 대장 머리글 목록(값 없음).
규칙: PROMPT_BIBLE §5-1 형식. 주소 · 건물명 · 관리주체명은 가린 값으로. 법령 해석은 인터뷰 답을 그대로 적고 "원문 확인 필요" 표시.
만들 것: docs/process/ASIS_FAC.md — 배경 · 순서표(등록 → 분류 → 점검 → 등급 → 다음 일정 → 해체) · 쓰는 문서(대장 출력본 · 지정 문서 · 도면 · FMS) ·
  문제(중복 · 놓친 도래 · 부재 번호 불일치) · 예외(증축 · 용도변경 · 단지 다동 · 해체) · 확인 못 한 것 · mermaid 1개.
끝 조건: 모든 단계에 "누가" 와 "어디에 적나". 부재 번호 예 3개가 MemberCode 형식과 맞는지 표로 비교되어 있다.
```

### P2. 사용자 업무 매뉴얼

역할별 할 일:
- SALES · PM: 주소 조회 → 건물 등록 · 수정, 점검 도래 확인.
- PM: 법적 분류 확정(근거 필수), 위치 노드 생성 · 이동, 병합.
- ENG: 건물 · 등급 · 위치 조회(쓰기 없음).
- EXEC · SALES · PM: 도래 목록(`/fac/dues`).
- SYSADMIN: 건물 논리 삭제.
- QA · AUDITOR: 등급 이력 조회.

체크리스트 씨앗:
1. "합성로 1000" 주소를 조회하면 표제부 값이 자동으로 채워지고 상태가 VERIFIED 다.
2. "합성로 2000" 주소는 동이 2개라 동 선택을 요구한다.
3. 공공 API 가 멈추면 수기 입력 화면으로 넘어가고 출처가 MANUAL 이다(TC-FAC-002).
4. 같은 PNU · 동을 다시 등록하면 409 와 후보 1건이 보인다(TC-FAC-001).
5. 사유를 적고 강제 등록한 뒤, 병합하면 등급 · 도래 · 노드가 존속 건물로 간다(TC-FAC-011).
6. 분류 확정 때 근거를 비우면 막힌다(BR-FAC-003).
7. 분류 확정 뒤 도래 목록에 다음 점검일과 계산 근거가 보인다(BR-FAC-006).
8. 그리드 생성으로 3층 기둥 노드 코드가 `3F-C-X2Y3` 형식으로 생긴다.
9. 결함이 달린 기둥을 지우려 하면 대체 노드를 고르라고 한다(TC-FAC-008).
10. 보고서 발행 뒤 등급 이력에 새 행이 생기고 고칠 버튼이 없다(TC-FAC-003 · 007).
11. D 등급이 기록되면 critical 알림이 한 번 나간다(BR-FAC-011).
12. 도래 D-90 스캔을 하루 두 번 돌려도 리드는 하나다(TC-FAC-006).
13. 해체 완료 신고 뒤 건물이 멸실로 바뀌고 도래가 취소된다.

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: docs/process/ASIS_FAC.md, README §4-1 · §4-14, apps/erp-web/README.md 화면 표(G2 시설물 · 점검 도래), 위 씨앗 13줄.
규칙: PROMPT_BIBLE §5-2 형식. 없는 화면(도면 뷰어 · 분류 제안 · 실적 이관 · FMS 번호)은 "(구현 예정)". 주소 예시는 dev WireMock 합성 주소만.
만들 것: docs/manual/FAC.md — 역할별 할 일 · 화면 목록 · 오류 번호 표(FAC-4xx 는 코드에서 실제 값을 찾아 적음) · As-Is 대응표 ·
  되돌리기(병합 · 멸실 · 등급은 되돌리기 없음 → 병합 전 확인 대화상자, 정정은 새 행) · 체크리스트 · 피드백 표.
끝 조건: 체크리스트 줄마다 BR-FAC · TC-FAC 번호 또는 "새 규칙 필요".
```

### P3. 설계 맞추기

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: Notion 02 설계 https://app.notion.com/p/3fa6585be6ea817e8546f22ab5c47707 (A5 BR-FAC-001~012 · A6.1 상태 전이 · B10 TC-FAC),
  02-IMPL https://app.notion.com/p/3fa6585be6ea8135a04cea1123d262be , docs/manual/FAC.md, README §4-1 · §5-16 · §5-17.
규칙: 매뉴얼에 없는 기능은 "매뉴얼 추가 필요". 법령 숫자를 설계 문서에 새로 쓰지 않는다. 규칙 시드 행 번호로만 가리킨다.
만들 것: docs/FAC_DESIGN.md
  1) 데이터: 14개 표 · 불변 대상(grade_history · 발행된 도면 버전) · 다음 마이그레이션 번호 계획
  2) 상태 전이표: BuildingStatus 8개(DRAFT · VERIFIED · CLASSIFIED · ACTIVE · RECLASSIFY_REQUIRED · MERGED · DEMOLISHED · INACTIVE),
     DueStatus 9개. 칸마다 원인 이벤트 · 허용 역할 · 오류 코드
  3) BR-FAC-001~012 현행 + 새 씨앗: BR-FAC-013 FMS 시설물 번호는 형식 검사 후 유일 · 014 점검 결과 FMS 등록 기한 도래 알림(기한은 원문 확인 뒤) ·
     015 멸실 확정은 대장 말소 확인 또는 PM 확인 중 하나(설계 결정 필요) · 016 대장 값과 수기 값이 다르면 둘 다 보관, 차이 표시 ·
     017 3종 지정 · 해제는 지정 문서 첨부 필수 · 018 규칙 행 승인자 ≠ 작성자
  4) 권한표: 역할 × 동작(등록 · 수정 · 삭제 · 분류 확정 · 병합 · 노드 편집 · 등급 조회 · 도래 조회) — V0006 시드와 대조
  5) 이벤트: 보내는 7종(building.registered · merged · demolished · grade.recorded · grade.critical-detected · inspection.due-approaching · inspection.overdue) ·
     받는 3종(rpt.report.published · fld.defect.recorded · dem.demolition.completed). 멱등 키(도래 = facility_id+inspection_type+due_date+threshold, BR-FAC-008)
  6) 외부 연동: 도로명주소 · 건축물대장 필드 대응표(RegisterTranslator 기준, 명세 미확정 칸 표시) · 쿼터 · 장애 모드
  7) 편차: README §5-16 · 17 을 표로
끝 조건: 매뉴얼 체크리스트 모든 줄이 TC-FAC 1개 이상과 연결된다.
```

### P4. 구현 Step 프롬프트 (02-IMPL Step 번호)

| Step | 이름 | 상태 |
|---|---|---|
| 0 | 사전 준비(건축HUB 활용신청 · 키) | 확인 필요 |
| 1 | Flyway 스키마 | 끝남 |
| 2 | 도메인 엔티티 · 상태 전이 | 일부 (Notion 진척 2026-10-19 기준, 남은 범위 확인 필요) |
| 3 | 외부 API ACL | 끝남 (명세 확인 남음) |
| 4 | 등록 API · 중복 탐지 | 끝남 |
| 5 | 중복 병합 | 끝남 |
| 6 | 법적 분류 규칙 엔진 | 일부 (확정 API 만, 제안 엔진 없음) |
| 7 | 위치 계층 · 템플릿 생성기 | 끝남 (3×3 분할 남음) |
| 8 | 도면 업로드 · 타일링 | 다음 |
| 9 | 안전등급 이력 · rpt.report.published 구독 | 끝남 |
| 10 | 점검주기 엔진 | 끝남 (Python golden 남음) |
| 11 | 도래 스캔 · SAL 리드 | 끝남 |
| 12 | React 화면 SCR-FAC-01~08 | 일부 (목록 · 마법사 · 상세 · 도래) |
| 13 | RLS · 보안 · FLD 오프라인 패키지 API | 다음 |
| 14 | 과거 실적 이관 | 다음 |
| — | 멸실 처리(DEM 연결) | 끝남 |

#### P4-1 · P4-2 · P4-4 · P4-5. 스키마 · 등록 · 중복 · 병합 (끝남 — 다시 만들 때 쓰는 프롬프트)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: Notion 02 B3 DDL · A6.1, README §4-1 스키마 · 병합 행, §5-16.
규칙: building 은 site 필수(단독 건물은 같은 이름 site 자동 생성, BR-FAC-001). 활성 레코드 안에서 PNU + 동 명칭 유일(BR-FAC-002).
  version 은 bigint. 컨슈머 멱등은 core.processed_event. 병합은 한 트랜잭션: 노드(코드 충돌 `-M1`, ltree 루트 교체) · 등급(복제 + correction_of) ·
  도래 취소 · 보수 · 도면 · 필지 이관, source=MERGED.
만들 것: V<다음>__fac_schema.sql(fac.forbid_grade_mutation 트리거 포함) · domain/model/Building · Site · FacTypes ·
  BuildingService · MergeService · BuildingController(POST 멱등 · GET ETag · PATCH If-Match · DELETE 논리).
시험: FacMigrationTest · BuildingStateMachineTest · FacIntegrationTest(TC-FAC-001) · FacAclMergeNodeIntegrationTest(TC-FAC-011).
끝 조건: ./gradlew :modules:fac:test 와 ./gradlew :apps:erp-server:test --tests '*Fac*' 통과.
```

#### P4-3. 외부 API ACL (끝남 · 명세 확인 다음)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: adapter/out/external(JusoClient · BuildingRegisterClient · RegisterTranslator · Retry) · RegisterAclWireMockTest,
  사람이 받은 도로명주소 · 건축HUB 최신 명세서.
규칙: 실제 공공 API 를 시험에서 부르지 않는다. WireMock 합성 응답만. 키가 없거나 장애면 수기 모드(TC-FAC-002).
  명세에 없는 필드를 지어내지 않는다. 명세와 지금 번역기가 다르면 차이표를 먼저 쓰고 고친다.
만들 것(다음): 명세 대조표 docs/FAC_DESIGN.md §외부 · CircuitBreaker(연속 실패 시 일정 시간 바로 수기 모드) · 쿼터 소진 알림 1회 ·
  대장 값 변경 감지(재조회 때 연면적 · 용도 변화 → RECLASSIFY_REQUIRED 제안).
시험: 타임아웃 3회 → MANUAL, 쿼터 초과, 다동 응답, 빈 응답, XML 오류 본문.
끝 조건: ./gradlew :modules:fac:test --tests '*RegisterAclWireMockTest*' 통과.
```

#### P4-6. 법적 분류 제안 엔진 (다음)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: Notion 02-IMPL Step 6(condition_expr JSON 규칙, FR-FAC-004), fac 분류 규칙 · 분류 표, 시설물안전법 · 건축물관리법 원문(사람이 확인한 판).
규칙: 엔진은 "제안" 만 한다. 확정은 PM 이 근거와 함께(BR-FAC-003). 규칙 조건은 화이트리스트 변수(연면적 · 층수 · 용도 · 사용승인일 · 지정 문서 유무)만.
  범위 숫자는 원문에서 옮기고 규칙 행에 legal_reference · effective_from 을 붙인다. 원문 확인 전 행은 approved_by NULL.
  3종은 대장 값으로 판정하지 않는다(지정 문서 기반).
만들 것: domain/classification/ClassificationEngine(순수) · 제안 API(GET /buildings/{id}/classification:suggest) · 화면 제안 패널(근거 표시) ·
  tools/fac_class_golden_gen.py(Python 독립 구현) + golden 사례(합성 건물 20건, 경계값 포함).
시험: golden 일치, 규칙 기간 경계, 변수 누락 → "판정 불가" 제안(오류 아님), 확정 근거 스냅샷 저장.
끝 조건: ./gradlew :modules:fac:test --tests '*Classification*' 통과 + golden 재생성 diff 없음.
```

#### P4-7. 위치 계층 · 템플릿 (끝남 · 3×3 분할 다음)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: LocationNodeService · NodeJdbc · domain/location/MemberCode, README §4-1 위치 계층 행, §5-17.
규칙: 결함이 참조하는 member 는 논리 삭제 + 대체 노드 필수(BR-FAC-010, `fac.node_defect_ref` 기준). 노드 이동은 하위 경로 함께.
  결함 참조는 FLD API 를 부르지 않고 `fld.defect.recorded` 읽기 모델로만(모듈 의존 방향 유지).
만들 것(다음): 층당 구역 3×3 베이 분할 옵션 · 대량 생성 성능(JDBC batch 유지, 1만 노드 시간 측정 출력) · 코드 규칙 설정화(회사 번호 규칙을 P1 답으로 반영).
시험: 코드 형식 · 충돌, 이동 뒤 경로, 대체 노드 없이 삭제 422, 1만 노드 생성 시간 출력.
끝 조건: ./gradlew :apps:erp-server:test --tests '*FacAclMergeNodeIntegrationTest*' 통과.
```

#### P4-8. 도면 업로드 · 타일링 (다음)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: Notion 02-IMPL Step 8(FR-FAC-007 · 008, BR-FAC-009), core 첨부 API(presign → :complete), fac.drawing · drawing_version 표.
규칙: 원본은 core 첨부(WORM · SHA-256)로만. 도면 버전은 삭제 불가, 결함이 참조하는 버전은 아카이브만(BR-FAC-009).
  타일 워커는 기본 꺼짐. 로컬 시험은 작은 합성 PDF 1장. libvips · Redis Stream 이 없으면 포트 + 동기 대역 구현.
만들 것: 도면 등록 API · 버전 발행 `fac.drawing.version-published` · 타일 작업 포트 · 웹 도면 목록(뷰어는 다음 판).
시험: 같은 파일 재업로드 멱등, 참조된 버전 삭제 409, 발행 이벤트 1회, 타일 실패 → 재시도 상태.
끝 조건: [공통 끝 조건] + 새 시험 통과.
```

#### P4-9 · P4-10 · P4-11. 등급 이력 · 주기 엔진 · 도래 스캔 (끝남 — 다시 만들 때 쓰는 프롬프트)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: GradeRecordingService · ReportPublishedListener · CycleRecomputeService · InspectionCycleEngine · DueScanService · DueScanScheduler,
  V0006 규칙 시드(⚠️ 예시), README §4-1 엔진 행.
규칙: 등급은 rpt.report.published 로만(BR-FAC-005). 같은 이벤트 2회 → 1행(TC-FAC-005). D · E → critical(BR-FAC-011).
  엔진은 순수 도메인: 기준일에 유효한 규칙 → 등급 일치 행 우선 → 없으면 등급 NULL 행 → 상위 점검 갈음(substitutes) → 최초 점검은 사용승인일 기준.
  결과마다 calc_trace(규칙 ID · 코드 · 주기 · 법령 근거 문자열). 도래 스캔은 남은 일수 이하 가장 작은 threshold 하나만 발행, 누락일 보충.
만들 것: 위 클래스 · `GET /{id}/grades` · `GET /{id}/dues` · `GET /fac/dues?withinDays=`.
시험: InspectionCycleEngineTest(BR-FAC-006 · 007), FacIntegrationTest(TC-FAC-003 · 004 · 005 · 006 · 007, 실제 RPT 발행 흐름), RptFacContractTest.
끝 조건: ./gradlew :modules:fac:test --tests '*InspectionCycleEngineTest*' 와 ./gradlew :apps:erp-server:test --tests '*FacIntegrationTest*' 통과.
```

#### P4-10b. 주기 규칙 원문 확인 · 승인 (다음 — 사람 확인 필요)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: V0006__fac_cycle_rule_seed.sql(⚠️ 예시 행 전부), 사람이 법제처에서 받은 시설물안전법 시행령 · 건축물관리법 시행령 현행 원문(시행일 포함).
규칙: 기준선 파일 V0006 은 고치지 않는다. 바뀐 값은 새 번호 마이그레이션에서 기존 행 effective_to 마감 + 새 행 INSERT.
  Claude 가 원문을 직접 확인하지 못하면 대조표의 "원문 값" 칸을 비워 두고 사람이 채우게 한다. 기억으로 채우지 않는다.
  approved_by · 승인일은 사람(QA)이 채운다. 마이그레이션에는 approved_by NULL 로 두고 승인 API(없으면 만든다)로 채운다.
만들 것: docs/FAC_RULE_REVIEW_<날짜>.md 대조표 | rule_code | 종별 | 등급 | 점검 | 시드 개월 | 원문 값 | 근거(법령 · 조문 · 별표) | 시행일 | 차이 |,
  차이가 있는 행만 새 마이그레이션 초안, 규칙 승인 API(작성자 ≠ 승인자).
끝 조건: 대조표 모든 행에 "원문 값" 또는 "원문 확인 대기" 가 있다. 마이그레이션은 차이 행만 다룬다.
```

#### P4-12. 화면 나머지 (일부 끝남 · 다음)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: apps/erp-web/src/features/fac/(BuildingsPage · BuildingDetailPage · RegisterWizard · DuesPage · fac.test.tsx) · e2e/fac.spec.ts, Notion SCR-FAC-01~08.
규칙: 14_WEB.md 의 화면 규칙을 따른다. 등급 이력은 읽기 전용. "⚠️ 예시 규칙" 배지를 도래 · 분류 화면에 표시.
만들 것: SCR-FAC 중 없는 화면 목록표 → 분류 제안 패널 · 도면 목록 · 규칙 승인 화면 순서로.
끝 조건: npm run typecheck && npm test 통과, e2e/fac.spec.ts 에 새 체크리스트 줄 추가.
```

#### P4-13. RLS · FLD 오프라인 패키지 API (다음)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: Notion 02-IMPL Step 13(BR-FAC-012 · NFR-FAC-04), PTL RLS 방식(README §4-10, SET LOCAL ROLE), FacQueryApi.
규칙: CUSTOMER 는 지금 `/api/v1/ptl/**` 만 쓴다(CORE-403-010). FAC RLS 는 두 번째 방어선이다. 다른 고객 시설물은 404(TC-FAC-009).
  오프라인 패키지는 FLD 가 부를 manifest(건물 · 노드 · 도면 버전 해시)만. 키 · 내부 메모 제외.
만들 것: fac 표 RLS 정책(FORCE) · 컨텍스트 설정 헬퍼 · GET /api/v1/fac/buildings/{id}/offline-manifest(PROJECT 범위) · 계약 시험.
시험: 고객 A 컨텍스트로 B 시설물 0행, 컨텍스트 없음 0행, manifest 해시 재현성.
끝 조건: [공통 끝 조건] + 새 시험 통과.
```

#### P4-14. 과거 실적 이관 (다음 — 사람 자료 필요)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: 현장 PC 에서 가린 실적 엑셀 머리글 · 합성 샘플 30행, docs/process/ASIS_FAC.md 이관 범위.
규칙: 실자료는 저장소에 넣지 않는다. 이관 등급은 source=MIGRATION 으로만(BR-FAC-005 의 migration 권한). 중복은 등록 규칙과 같게 판정.
  먼저 dry-run 리포트(건수 · 중복 후보 · 주소 조회 실패), 적용은 사람이 승인한 뒤.
만들 것: POST /api/v1/fac/migration:dry-run · :apply(SYSADMIN, 멱등 배치 키) · 리포트 CSV · 이관 뒤 도래 재계산.
시험: 합성 30행 dry-run 결과 고정, 재실행 멱등, 중복 후보 409 대신 리포트 행.
끝 조건: [공통 끝 조건] + 새 시험 통과. 실제 적용 명령은 PR 설명에만.
```

### P5. golden · 시험 프롬프트

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: InspectionCycleEngine · V0006 규칙 행, InspectionCycleEngineTest, FacIntegrationTest.
규칙: 주기 엔진 golden 은 아직 없다. tools/fac_cycle_golden_gen.py 를 Python 으로 독립 구현한다(Java 를 옮겨 적지 않음).
  입력: 규칙 행(JSON 내보내기) · 종별 · 등급 · 마지막 수행일(종류별) · 사용승인일 · 기준일. 출력: 종류별 다음 점검일 · 적용 규칙 ID.
  날짜 계산(월 더하기 · 말일 처리)은 Java 와 같은 규칙을 문서로 먼저 정한다(예: 1월 31일 + 1개월).
만들 것 · 확인할 시험:
  golden: 합성 사례 30건(종별 3 × 등급 5 + 최초 점검 · 갈음 · 규칙 시행일 경계 · 말일) → modules/fac/src/test/resources/golden/cycle/ · Java 패리티 시험
  경계값: 기준일 = 규칙 effective_from 전날 · 당일(TC-FAC-004) · 도래 180 · 90 · 30 · 0 · −1일 · 유사도 0.85 바로 위 · 아래
  불변 트리거: grade_history UPDATE · DELETE · TRUNCATE → restrict_violation(TC-FAC-007)
  권한: ENG 등록 403 · SALES 분류 확정 403 · SYSADMIN 만 삭제 · CUSTOMER 403-010
  멱등 재전송: 등록 POST 같은 키 3회 → 1건 · published 2회 → 이력 1(TC-FAC-005) · demolition.completed 2회 → 상태 1회 전환 · 스캔 2회 → 이벤트 1(TC-FAC-006)
  동시성: 같은 PNU · 동 동시 등록 2건 → 1건 + 409 · 병합과 노드 생성 동시 → 한쪽 412 또는 409
끝 조건: python3 tools/fac_cycle_golden_gen.py 재실행 뒤 diff 없음 + ./gradlew :modules:fac:test 통과 + FacIntegrationTest 통과.
```

### P6. 현장 시험 · 피드백

20분 시험 체크리스트:
1. 화면 머리줄의 판(커밋)을 적는다.
2. 합성 주소로 건물을 등록한다(자동 입력 1건 · 수기 1건).
3. 같은 건물을 다시 등록해 중복 안내를 본다.
4. 분류를 확정하고 다음 점검일과 계산 근거를 읽는다.
5. 그리드로 층 · 기둥 노드를 만들고 번호를 평소 규칙과 비교한다.
6. 등급 이력 화면에서 고칠 수 있는 곳이 없는지 본다.
7. 점검 도래 목록에서 30일 이내 건을 찾는다.
8. 병합 대화상자를 열어 옮겨지는 항목 설명을 읽는다(실행은 dev 데이터로만).

피드백 질문:
- 부재 번호 규칙이 회사에서 쓰는 방식과 맞나.
- 다음 점검일 계산 근거 문장을 보고 맞는지 판단할 수 있었나.
- 대장 자동 입력 값 중 현장과 자주 다른 칸은 무엇인가.
- 멸실은 언제 목록에서 빠져야 하나(해체 완료 · 신고 · 대장 말소).

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: 위 체크리스트 8줄 · 질문 4개, atom_erp/docs/pilot.md 형식.
규칙: PROMPT_BIBLE §5-6. 실제 주소 조회는 현장 PC 의 운영 키로만, 저장소 시험은 WireMock 합성 주소.
만들 것: docs/pilot/FAC_<날짜>.md — 준비 · 체크리스트 · 피드백 표 · 알려 둘 한계(⚠️ 예시 주기 규칙 · 도면 없음 · 분류 제안 없음 · 명세 미확정).
끝 조건: 체크리스트 9줄 이하, 줄마다 기대 결과 1문장.
```

## 7. 근거

- `README.md` §4-1(FAC) · §4-9 FAC 연결 행(멸실) · §4-10 시설물 · 일정 행(FacQueryApi) · §4-14(도래 목록 · dev WireMock 합성 주소) · §5-16 · §5-17 · §6(골든 패스 2단계).
- `docs/PROMPT_BIBLE.md` §5-0 · §5-5-2.
- Notion 02 설계 https://app.notion.com/p/3fa6585be6ea817e8546f22ab5c47707 · 02-IMPL https://app.notion.com/p/3fa6585be6ea8135a04cea1123d262be (Step 0~14, BR-FAC-001~012, TC-FAC-001~011, 진척 2026-10-19).
- 코드: `modules/fac/src/main/java/com/atomeng/erp/fac/`(domain/model/FacTypes · domain/cycle/InspectionCycleEngine · domain/location/MemberCode · application/* ·
  adapter/out/external/* · adapter/in/event/*) · `modules/fac/src/main/resources/db/migration/fac/V0005~V0007` ·
  `apps/erp-server/src/test/java/com/atomeng/erp/FacIntegrationTest.java` · `FacAclMergeNodeIntegrationTest.java` · `DemFacContractTest.java` · `RptFacContractTest.java` ·
  `apps/erp-web/src/features/fac/`.

한 줄 요약: FAC 프롬프트 세트는 건물 정본 · 중복 막기 · 대장 ACL · 위치 계층 · 불변 등급 이력 · 기준일 주기 엔진 · 멸실 처리를 다시 만드는 방법과, 규칙 원문 확인 · 분류 제안 · 도면 · RLS · 이관 Step 을 끝 조건과 함께 고정한다.
