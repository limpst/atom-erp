# FLD 현장조사 — 프롬프트 세트
# FLD Field Survey — prompt set

작성 2026-11-29 · 갱신 2026-12-03(V0061 결함 계보 · Hungarian 회차 매칭 · 설계 변경 승인) · 근거 README §1 · §4-12 · §4-14 · §5-28 · §7, Notion 05-IMPL (Step 0~15), 코드 `modules/fld/`

## 1. 배경 설명

- 안전점검 · 정밀안전진단의 원자료는 현장 외관조사다. 기술자가 도면 위에 균열 · 박리 · 철근노출 위치와 크기를 적는다.
- 지금은 종이 야장 · 사진 · 엑셀을 사무실에서 다시 입력한다. 이때 위치 · 수치가 빠지거나 바뀐다.
- 지하 · 기계실은 통신이 안 된다. 그래서 앱은 오프라인으로 기록하고, 나중에 서버와 동기화한다.
- FLD 서버는 결함 변경을 이벤트로 쌓고, 동기화 · 충돌 · 사진 이어 올리기 · 구역 잠금을 맡는다. 앱(Flutter)은 아직 없다.
- 다른 모듈과 주고받는 것:
  - FAC 에서 위치 노드(동 · 층 · 구역 · 부재)를 읽고, `fld.defect.recorded` 를 FAC 읽기 모델로 보낸다.
  - EQP 에 측정일 기준 장비 유효성을 묻고 추적 행을 남긴다. AIP 에 균열 사진 분석을 맡긴다.
  - RPT 는 `FldSurveyQuery.export` 로 결함을 읽어 스냅샷을 만든다. QAR 는 FLD 사진으로 사진 규칙을 검사한다.
  - `fld.survey.completed` 는 RPT · CST 가 받는다.

## 2. 현황

| 구분 | 끝난 것 (README §4-12 근거, 서버만) | 남은 것 (README §5-28 · §7 · 05-IMPL 근거) |
|---|---|---|
| 스키마 | `V0017` 18개 표(survey_round · zone_assignment · zone_lock_audit · defect_event · defect_current · measurement · photo · upload_session/chunk · voice_memo · ai_suggestion · sync_batch · sync_op · sync_conflict · device_cursor 등) · `V0018` 권한 | ~~defect_lineage~~ → `V0061` 끝남(아래 이전 회차 줄) · material_test · formula_registry · 패키지 표 · PostGIS geom_sheet |
| 이벤트 소싱 | defect_event(UPDATE · DELETE · TRUNCATE 예외 트리거) → defect_current, 순수 리듀서 `DefectState`, 재구축 API, `history?asOf=` | — |
| push | 회차 advisory lock · op 별 ACCEPTED/DUPLICATE/CONFLICT/REJECTED · 500건 상한 · 시계 드리프트 5분 경고 | 증거 모드 차단 |
| 충돌 | 측정값 MANUAL · 기하 GEOM_5MIN · REMOVE_WINS · 그 외 LWW · 해결 API(KEEP_SERVER · KEEP_CLIENT · MERGE) | 앱 충돌 화면 · FCM 알림 |
| pull | 자기 기기 제외 · 가시성 지연 창 2초 · change token · reuploadRequests | — |
| 측정값 · EQP | 장비 방법은 equipmentId 필수 · `CalibrationValidityPort` 재검증 · 무효면 잠정 · 유효면 `recordTrace` | 재료시험 공식 DSL(Step 13) |
| 사진 | tus 1.0 core 의미(POST · HEAD · PATCH) · 5MB 청크 · 스트리밍 SHA-256 · 불일치 REJECTED · core 첨부 · 회차 해시 체인 · 검증 API | tusd · MinIO Object Lock 운영 배치 |
| 구역 잠금 | 사유 한 번에(DRAFT · 충돌 · 미결 AI · 거부 사진) 422 · 모든 구역 잠금 → `fld.survey.completed` 1회 · 해제 사유 | "미확인 이전 결함" 검사(Step 12) |
| AI · 음성 | `ai:analyze` → AipJobApi · 내부 콜백 · 2배 차이 `discrepancy` 1회 · 결정 op · 음성 메모 | AIP 비동기 큐 구독 · 온디바이스 프리뷰 · STT(Step 14) |
| 이전 회차 | `V0061` `fld.defect_lineage_event`(append-only, UPDATE · DELETE · TRUNCATE 예외) → `fld.defect_lineage` 프로젝션(1:1) · 후보 점수(위치 0.5 + 도면 좌표 0.3 + 크기 0.2) · 승계 상태 4종 연결 · 해제(사유 5자) · 재구축 · 진행 속도(mm/년) · **회차 사이 1:1 최적 매칭(Hungarian, 2026-12-03)** · TC-FLD-010 golden | 중복 병합(DefectMerged) · 잠금 검증 "미확인 이전 결함" · 앱 op(DefectLineageLinked) · 승계 상태 05 FSD 5종 원문 확인 |
| 패키지 · 도면 | — | 패키지 manifest · 청크 · FAC 도면 타일 읽기(Step 4, 타일은 FAC 가 만든다) |
| 증거 모드 | core 체인 재사용 · 사진 · 회차 검증 API | 입회자 서명 · TSA 일일 앵커 · 독립 검증기(Step 15) |
| 앱 | 없음 (`mobile/` 없음 — 이 PC 에 Flutter SDK 없음) | Drift · SQLCipher · HLC · SyncEngine · 충돌 UI · tus 업로더(Step 5~11 앱 쪽) |
| 시험 | TC-FLD-002 · 003 · 004 · 005 · 006 · 010(계보 매칭 golden `DefectLineageMatchGoldenTest`) · 011 · 013 · 014 · 015 + `FldContractTest` · `FldDefectLineageIntegrationTest` | TC-FLD-001 · 007 · 008 · 009 · 012 · 010 통합 시험(회차 매칭 API) |
| 웹 | 회차 만들기 · 구역 설정 · 관리 화면 | — |

## 3. 용어 정리

| 용어 | 쉬운 뜻 | 어떻게 읽나 |
|---|---|---|
| 회차 (survey round) | 한 건물을 한 번 조사하는 묶음 | 구역이 모두 잠기면 COMPLETED |
| 구역 (zone) | 회차 안에서 기술자에게 나눠 준 조사 범위 | PM 이 잠그면 수정에 사유가 필요 |
| event sourcing | 변경을 지우지 않고 이벤트로 쌓고, 현재 모습은 다시 계산하는 방식 | defect_event → defect_current |
| projection | 이벤트를 다시 읽어 만든 현재 결함 표 | 지우고 다시 만들어도 같은 해시 |
| HLC (Hybrid Logical Clock) | 기기 시계와 순서 번호를 합친 시각 | LWW 비교 기준. received_at · seq 가 아니다 |
| LWW (last-writer-wins) | 같은 칸은 더 늦은 HLC 가 이긴다 | 메모 · 방향 같은 일반 속성 |
| clientOpId | 앱이 op 마다 붙이는 고유 번호 | 같은 번호 재전송 = DUPLICATE |
| 충돌 (sync conflict) | 다른 기기가 같은 측정값을 다르게 확정한 경우 | 자동 병합 금지, 사람이 고른다 |
| change token | pull 이 어디까지 읽었는지 담은 불투명 문자열 | 다른 회차 토큰은 422 |
| tus | 끊긴 업로드를 이어 올리는 HTTP 규약 | HEAD 로 offset 확인 후 PATCH |
| 잠정 (provisional) 측정 | 장비 유효성 재검증에 실패한 측정값 | 저장은 하지만 보고서에 안 들어간다 |
| 승계 상태 | 이전 회차 결함이 이번에 어떻게 되었나 | 진전 · 동일 · 보수 · 신규 등(05 FSD 5종 확인) |
| 결함 계보 (defect lineage) | 회차마다 같은 균열을 이은 사슬 | 오래된 결함 → 최신 결함. 사슬로 진행 속도(mm/년)를 본다 |
| Hungarian (Kuhn–Munkres) | 두 묶음 사이 1:1 짝의 점수 합을 가장 크게 고르는 계산법 | 이번 회차 결함 × 이전 결함. 점수 0.550 미만 짝은 연결 없음 |
| golden | Python 독립 구현이 만든 기대값 파일 | `tools/fld_golden_gen.py` → `match_golden.json`. Kotlin 결과와 같아야 한다 |
| package manifest | 앱이 오프라인 전에 받을 도면 · 위치 · 장비 목록 | 청크 · ETag 로 바뀐 것만 받는다 |

## 4. 법령 · 업무 기준

| 기준 | 내용 | 시스템에서 쓰는 곳 | 확인 상태 |
|---|---|---|---|
| 시설물안전법 · 안전점검 및 정밀안전진단 세부지침(국토부 고시) | 외관조사 결함 종류 · 표기 기호 · 외관조사망도 작성 방법 | `DefectTypes`(지금 ⚠️ 초기안 12종) · defect_types.json | ⚠️ 원문 확인 필요 |
| 같은 세부지침 | 부재별 상태평가 기준(균열폭 · 박리 면적 · 철근노출 비율) | RPT 등급 엔진 입력, FLD 필수 측정값 | ⚠️ 원문 확인 필요 |
| 시설물안전법 · 시행규칙 | 점검 · 진단 결과의 기록 · 보존 · 제출(시설물통합정보관리시스템) | 회차 기록 보존 기간 · 증거 모드 | ⚠️ 원문 확인 필요 |
| 건축물관리법 · 시행령 | 건축물 정기점검 · 긴급점검 항목 · 결과 보고 | 회차 유형 · 체크 항목 | ⚠️ 원문 확인 필요 |
| KS 반발경도 시험 · 압축강도 추정식 | 슈미트해머 값 → 강도 추정(보정 계수) | Step 13 공식 DSL(RB) | ⚠️ 원문 확인 필요(표준 번호 · 식) |
| KS 탄산화 깊이 · 염화물 시험 방법 | 페놀프탈레인 · 염화물량 측정 | Step 13 공식 DSL(CB · CL) | ⚠️ 원문 확인 필요 |
| 개인정보 보호법 | 사진 속 얼굴 · 차량번호, 음성 메모 속 개인정보 | AIP 블러 · 학습 동의 | ⚠️ 원문 확인 필요 |
| 전자문서 및 전자거래 기본법 · 전자서명법 | 전자 기록 · 서명의 증거력 | 입회자 서명 · 증거 모드(Step 15) | ⚠️ 원문 확인 필요 |
| RFC 3161 (TSA) · RFC 8785 (JCS) | 시점 확인 토큰 · JSON 정규화 | 일일 앵커 · 체인 해시 입력 | 기술 표준, 판 확인 필요 |
| 업계 관행: 결함 위치 표기 | 동 · 층 · 통로(그리드) · 부재 기호 · 부재 번호 · 결함 번호(예: CRK-0001) | FAC location_node(ltree) · code_counter | 확인 필요(현장 인터뷰) |
| 업계 관행: 균열 기록 | 폭(mm) · 길이(m) · 방향(수평 · 수직 · 경사 · 망상) · 관통 · 진행 여부 | `DefectTypes.REQUIRED` · ATTRIBUTES | 확인 필요(현장 인터뷰) |

규칙: 결함 종류 · 필수 측정값 · 상태평가 기준 · 시험 공식은 코드 상수로 두지 않는다. 시행일 · 근거가 있는 코드표(JSON · 규칙 행)로 두고,
지금 `DefectTypes.java` 의 "⚠️ 초기안" 은 현업 확정 서명 전 값이다.

## 5. 결론

1. defect_event 는 지우지도 고치지도 못한다. 현재 모습은 언제든 이벤트로 다시 만든다. 서버 판정(번호 · 잠정)도 이벤트 payload 에 넣는다.
2. 측정값 충돌은 자동으로 합치지 않는다. 일반 속성만 HLC LWW 로 합친다.
3. 측정값은 측정일 기준 장비 유효성을 서버에서 다시 본다. 무효면 잠정으로만 남고 보고서에 못 간다.
4. 사진 원본 바이트는 촬영 뒤 바꾸지 않는다. 기기 해시와 서버 해시가 다르면 거부하고 다시 올리게 한다.
5. 앱의 로컬 DB 는 암호화하고, 동기화 규약은 서버가 정답이다. 앱은 서버와 같은 시험 벡터로 같은 결과를 내야 한다.
6. 이전 회차 결함 매칭은 회차 사이 1:1 최적 매칭(Hungarian)이다. 결과는 제안이다. 연결은 사람이 승계 상태를 골라 확정한다.

## 6. 프롬프트 세트

### P1. 현행 업무(As-Is) 인터뷰 질문지

| # | 대상 역할 | 질문 | 왜 묻나 (설계 결정) |
|---|---|---|---|
| 1 | ENG | 현장에 무엇을 들고 가나(도면 출력 · 야장 · 태블릿)? | 패키지 manifest 내용(Step 4) |
| 2 | ENG | 결함 위치를 어떻게 적나(그리드 · 부재 번호 · 사진 번호)? | 위치 표기 규칙 · FAC 노드 |
| 3 | ENG | 균열 폭은 무엇으로 재나(게이지 · 현미경 · 측정기)? | 측정 방법 · 장비 연결 필수 |
| 4 | ENG | 한 결함에 사진을 몇 장 찍나(원경 · 근경 · 스케일)? | 사진 kind · 필수 장수 |
| 5 | ENG | 통신이 안 되는 곳에서 몇 시간 일하나? 태블릿 배터리는? | 오프라인 기간 · 동기화 주기 |
| 6 | ENG | 두 사람이 같은 구역을 조사한 적이 있나? 값이 다르면? | 충돌 규칙 · 구역 배정 |
| 7 | ENG | 이전 회차 결함을 어떻게 찾아 비교하나? | 이전 회차 매칭 · 승계 상태 |
| 8 | ENG | 음성 메모를 쓰나? 사무실에서 누가 옮겨 적나? | STT 필요 여부 |
| 9 | PM | 구역은 무엇으로 나누나(층 · 동 · 사람)? | zone 단위 |
| 10 | PM | 현장조사가 "끝났다" 고 누가 언제 정하나? | 구역 잠금 · survey.completed |
| 11 | PM | 잠근 뒤 고칠 일이 생기면 어떻게 하나? | 잠금 해제 사유 · after_lock |
| 12 | QA | 보고서에서 사진과 수치가 안 맞은 적이 있나? | QAR 사진 규칙 · 해시 검증 |
| 13 | QA | 입회자 서명이나 촬영 시각 증명이 필요한 현장이 있나? | 증거 모드 범위(Step 15) |
| 14 | 작성자(ENG) | 반발경도 · 탄산화 · 염화물 값을 어떤 엑셀 식으로 계산하나? | 공식 DSL 오라클(Step 13) |
| 15 | ADMIN | 도면 원본 형식은 무엇인가(PDF · DWG · 이미지)? | 도면 타일러 입력 |
| 16 | ENG | 태블릿은 회사 지급인가 개인 기기인가? 분실 시 어떻게 하나? | SQLCipher · 원격 초기화 · 오프라인 인증 유예 |

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]

할 일: FLD 현행 업무 문서를 만든다.
입력: docs/process/raw/<날짜>_FLD.md (위 16개 질문 인터뷰 메모), 야장 양식 · 결함 집계 엑셀의 머리글 목록(값 없음).
규칙:
- PROMPT_BIBLE §5-1 형식 그대로.
- 실제 건물 이름 · 주소 · 현장 사진을 저장소에 넣지 않는다. "건물 A · 3층 · 구역 2" 처럼 합성 이름을 쓴다.
- 결함 분류 · 기호를 인터뷰에서 들었으면 "현장 진술" 로 적고 세부지침 원문 확인 목록에 올린다.
만들 것: docs/process/ASIS_FLD.md
  - 업무 묶음 5개: ① 출발 전 준비(도면 · 이전 결함) ② 현장 기록(결함 · 측정 · 사진) ③ 사무실 재입력 ④ 검수 · 완료 ⑤ 재료시험 계산
  - 예외 흐름: 통신 끊김 · 두 사람 중복 기록 · 사진 누락 · 장비 교정 만료 발견 · 잠금 뒤 수정
끝 조건: 모든 단계에 "누가" 와 "어디에 적나" 가 있다. 마지막 줄에 "확인 필요 N건".
```

### P2. 사용자 업무 매뉴얼

| 역할 | 할 일 |
|---|---|
| PM | 회차 만들기 · 구역 나누기 · 기술자 배정 · 충돌 확인 · 잠금 검증 · 구역 잠금 · 해제(사유) |
| ENG | 패키지 받기(앱) · 결함 기록 · 측정 · 사진 · 동기화 · 본인 충돌 해결 · AI 제안 수락/수정/거절 |
| QA | 사진 검증 상태 · 증거 체인 검증 · AI 차이 알림 확인 |
| SYSADMIN | 프로젝션 재구축 · 업로드 정리 상태 확인 |

체크리스트 씨앗:

1. PM 이 회차를 만들고 구역 3개를 나눠 ENG 2명에게 배정한다.
2. ENG 가 오프라인으로 균열 1건(폭 · 길이 · 장비)을 기록하고 동기화 → ACCEPTED, 결함 번호 CRK-0001.
3. 같은 push 를 3번 보낸다 → 두 번째부터 DUPLICATE, 결함 1건.
4. 두 기기가 같은 균열 폭을 0.25 / 0.30 으로 → 충돌 1건, PM 이 MERGE 로 해결.
5. 한 기기는 메모, 다른 기기는 방향 수정 → 충돌 없이 합쳐진다.
6. 교정 만료 장비로 측정 → 잠정 표시 · 결함 DRAFT 유지 · 이유 표시.
7. 사진 업로드 60% 에서 끊김 → 다시 연결 후 이어서 완료 · VERIFIED.
8. 변조된 사진 → REJECTED · 다시 올리기 요청.
9. 필수값 빠진 결함이 있는 구역 잠금 → 422 + 목록.
10. 모든 구역 잠금 → 회차 COMPLETED, 보고서 스냅샷에서 결함이 보인다.
11. 잠긴 구역 수정 → 사유 없으면 거부, PM 사유 입력 후 after_lock 기록.
12. 앱에서 도면을 받아 오프라인으로 확대 · 이동한다. (구현 예정)
13. 이전 회차 결함이 자동으로 짝지어지고 ENG 가 승계 상태를 고른다. (구현 예정)
14. 반발경도 값을 넣으면 공식 버전과 함께 강도 추정값이 나온다. (구현 예정)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]

할 일: docs/process/ASIS_FLD.md 를 읽고 FLD 사용자 매뉴얼을 먼저 쓴다. 코드는 쓰지 않는다.
입력: docs/process/ASIS_FLD.md, README §4-12 · §4-14 · §4-17, apps/erp-web/src/features/fld/*.tsx.
규칙:
- PROMPT_BIBLE §5-2 형식. 역할은 위 표 4개만.
- 앱 화면(SCR-FLD-01 ~ 10)은 모두 "(앱 구현 예정)". 지금 되는 일은 웹 회차 · 구역 화면과 API 뿐이라고 쓴다.
- 오류 번호는 FldErrors.java 의 FLD-<HTTP>-<번호> 와 push 거부 사유(ZONE_LOCKED · EQUIPMENT_REQUIRED 등)를 같이 적는다.
만들 것: docs/manual/FLD.md (역할별 할 일 · As-Is 대응 · 되돌리기 · 20분 체크리스트 · 피드백 표)
끝 조건: 체크리스트 줄마다 BR-FLD 번호 또는 "새 규칙 필요".
```

### P3. 설계 맞추기

- 핵심 표: defect_event · defect_current · measurement · photo · sync_op · sync_conflict · zone_assignment · zone_lock_audit.
- 불변 대상: defect_event(예외 트리거) · measurement(append-only) · 검증된 photo · zone_lock_audit.
- 결함 상태(A6.1): REMOVED > VERIFIED > 필수값 있음 ? (미결 AI ? AI_SUGGESTED : RECORDED) : DRAFT.

BR 씨앗 (05 FSD BR-FLD-001~011 기준):

| BR | 규칙 | 이유 | 위반 오류 |
|---|---|---|---|
| BR-FLD-001 | 결함 변경은 도메인 명령 → op 로만 | 이벤트 재현성 | push REJECTED |
| BR-FLD-002 | 원본 해시 고정 · 서버 재검증 | 사진 위조 방지 | 409 FLD-409-004 |
| BR-FLD-003 | 측정 방법 선택 필수 | 측정 근거 | REJECTED |
| BR-FLD-004 | AI 제안은 ai.* 에만, 사람이 수락해야 반영 | AI 값 오염 방지 | — |
| BR-FLD-005 | 이전 결함 승계 상태 지정 | 결함 진전 추적 | 회차 마지막 구역 잠금 422 `FLD-422-005`(묶음 X) · 오래된 접근 불가도 다시 묻기 · 설정 `atom.fld.lineage.lock-requires-carry`(Z1, docs/DEFECT_LINEAGE_RULES.md) |
| BR-FLD-006 | 결함 삭제는 사유 필수(ENG 본인 24h) | 기록 보존 | REMOVE_NOT_ALLOWED |
| BR-FLD-007 · 008 | 재료시험 공식 버전 고정 · 장비 유효성 | 계산 재현 · 소급성 | 잠정 · REJECTED |
| BR-FLD-009 | 잠금 뒤 수정은 PM 사유 · after_lock | 완료 기록 보호 | ZONE_LOCKED · LOCK_REASON_REQUIRED |
| BR-FLD-010 | 증거 모드 사진 삭제 금지 · 체인 | 증거력 | 트리거 예외 |
| BR-FLD-011 | 측정값 충돌 자동 병합 금지 | 수치 정확성 | CONFLICT |

이벤트:

| 이벤트 | 방향 | payload 핵심 | 멱등 키 |
|---|---|---|---|
| `fld.defect.recorded` | → FAC(node_defect_ref) | defectId · roundId · projectId · buildingId · locationNodeId · code · typeCode | RECORDED 최초 · 위치 변경 때만 |
| `fld.defect.changed` | → 구독 없음 | roundId · projectId · defectIds · fromSeq · toSeq · eventCount | push 배치 1건 |
| `fld.photo.verified` | → 구독 없음, AIP 구독 예정(Step 14) | photoId · roundId · projectId · defectId · attachmentId · sha256 · chainHash | photoId(검증 1회) |
| `fld.zone.locked` | → 구독 없음 | zoneId · roundId · projectId · zoneName · defectCount | 잠금 1회 |
| `fld.survey.completed` | → RPT · CST | roundId · projectId · buildingId · roundNo · surveyType · zoneCount · defectCount · lastSeq · completedOn | completed_at NULL 일 때 1회 |
| `fld.ai-suggestion.discrepancy` | → QAR | suggestionId · defectId · roundId · projectId · defectCode · humanWidthMm · aiWidthMm … | 제안당 1회 |
| `fld.ai-suggestion.decided` | → 구독 없음 | suggestionId · defectId · decision · aiWidthMm · decidedWidthMm | 결정 op 의 op_id |
| 받는 것(다음) | `fac.drawing.version-published`(FAC 계획) · `eqp.calibration.failed` | 패키지 도면 청크 갱신 · 측정 재검토 표시 | eventId(core.processed_event) |

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]

할 일: FLD 설계를 매뉴얼에 맞춘다.
입력: docs/manual/FLD.md, Notion 05 FLD 페이지 · 05-IMPL https://app.notion.com/p/3fa6585be6ea81a9b2f3c940e2c9321a ,
      README §4-12 · §5-28, FldEvents.java, 이 파일 P3 표.
규칙:
- BR 번호는 05 FSD 의 BR-FLD-001~011 그대로. 001 · 007 · 008 문구는 원문에서 확인한다(이 표는 Step 제목에서 온 요지).
- 이벤트 payload 는 FldEvents.java 레코드 필드 이름 그대로 적는다. 위 표는 2026-11-29 코드 기준이다. 다르면 코드가 맞다.
- 결함 종류 · 필수 측정값은 세부지침 원문 확인 뒤 defect_types.json(시행일 · 근거)으로 옮기는 계획을 적는다.
- 매뉴얼에 없는 기능(예: 3D 모델 · 점군)은 넣지 않는다.
만들 것: docs/FLD_DESIGN.md — BR · 데이터 · 상태 전이 · 동기화 규약(push/pull/충돌 표) · API · 이벤트 · 권한표 · 화면 대응 · TC-FLD 목록 · 설계와 다른 점.
끝 조건: 매뉴얼 체크리스트 모든 줄이 TC-FLD 번호 1개 이상과 연결된다.
```

### P4. 구현 Step 프롬프트 (05-IMPL Step 번호)

#### P4-1. Step 2 · 3 · 9 · 10 · 11 서버 · 12 · 13 · 14 일부 (끝남 — 다시 만들 때 쓰는 프롬프트)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]

할 일: FLD 서버 첫 단계를 다시 만든다(README §4-12 와 같은 결과).
입력: README §4-12 · §5-28, 05-IMPL Step 2 · 3 · 9 · 10 · 11 · 12 · 13 · 14.
규칙:
- V0017 · V0018 은 기준선 파일이다. 그대로 쓴다.
- defect_event 불변은 RULE DO INSTEAD NOTHING(조용히 0건) 이 아니라 예외 트리거.
- 리듀서 DefectState 는 I/O 없는 순수 함수. LWW 비교는 HLC 문자열. received_at · seq 로 비교하지 않는다.
- seq 연속성을 가정하지 않는다. pull 은 가시성 지연 창(2초)을 둔다.
- push 는 회차 advisory lock 한 트랜잭션. op 단위 거부는 이벤트 없이 배치를 계속한다. 서버 판정은 payload `_server` 에 넣는다.
- 측정 재검증은 별도 읽기 트랜잭션으로 CalibrationValidityPort 호출, 유효면 같은 트랜잭션에서 recordTrace(MANDATORY).
- 사진은 tus 1.0 core 의미를 ERP 엔드포인트로. 불일치 → REJECTED · 청크 삭제 · 409 FLD-409-004. 일치 → core AttachmentIngestApi.
- 모듈 경계: allowedDependencies = core::api · fac::api · eqp::api · aip::api. fld::api 소비자는 RPT · QAR 만.
만들 것: SyncService · SurveyService · PhotoUploadService · AiSuggestionService · FldQueryService · FldSurveyQuery · FldController · FldUploadJanitor.
끝 조건: ./gradlew :modules:fld:test 와 :apps:erp-server:test --tests '*Fld*'(공통 머리말 13번 방식) 통과.
  TC-FLD-002 · 003 · 004 · 005 · 006 · 011 · 013 · 014 · 015 통과.
```

#### P4-2. Step 4 — 패키지 manifest · 청크 · FAC 도면 타일 읽기 (다음)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]

할 일: 앱이 오프라인 전에 받을 회차 패키지와 도면 타일을 만든다.
입력: 05-IMPL Step 1 · 4, FAC location_node · 시트 정보, EQP calibration-status 읽기 API, TC-FLD-009.
규칙:
- GET /api/v1/fld/rounds/{id}/package/manifest → 청크 목록(도면 · 위치 · 결함 유형 · 이전 결함 · 장비 스냅샷 등)과 내용 해시 ETag.
  청크 종류는 05-IMPL Step 4 원문대로 쓴다.
- GET .../package/chunks/{name} 은 Range · If-None-Match(304) 지원. ?sheets= 로 일부 도면만.
- 이전 결함 청크에는 직전 회차 VERIFIED 결함만 넣는다(05-IMPL 함정).
- 장비 스냅샷은 유효기간(24h)을 manifest 에 적는다. 앱은 만료된 스냅샷으로 판정하지 않고 서버 재검증을 기다린다.
- 도면 타일은 FAC 가 만든다(2026-11-29 사용자 결정). 도면 원본 · 버전 · 타일 작업은 02_FAC.md P4-8 · P4-13 이 맡는다.
  FLD 는 `fac.drawing.version-published` 를 구독하고 fac::api 로 manifest · 타일을 읽어 회차 패키지에 담기만 한다.
  05-IMPL 의 FLD 타일러(drawing.sheet.published 구독) 안은 쓰지 않는다. docs/FLD_DESIGN.md 에 이 결정과 날짜를 적는다.
- 타일 도구(GDAL 등)는 기술 스파이크(05-IMPL Step 1) 결과가 있을 때만 쓴다. 없으면 포트와 가짜 타일러만.
- FLD 가 fac::api 를 새로 부르면 allowedDependencies 는 그대로(fac::api 이미 있음), ModularityTests 로 확인한다.
만들 것: PackageBuilder · 마이그레이션(package 기록) · API 2개 · 도면 읽기 포트 · TC-FLD-009.
끝 조건: [공통 끝 조건] + 바뀐 것 없을 때 304, 도면 1장 바뀌면 그 청크만 ETag 변경 시험.
```

#### P4-3. Step 5 ~ 8 · 10 · 11 앱 — Flutter 오프라인 앱 (다음, Flutter SDK 설치 후)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]

할 일: mobile/ 에 Flutter 현장조사 앱을 만든다. 서버 규약은 바꾸지 않는다.
입력: README §4-12(push · pull · 충돌 · 업로드 규약), FldController 경로, 05-IMPL Step 5 ~ 8 · 10 · 11, docs/FLD_DESIGN.md.
규칙:
- 시작 전에 `flutter --version` 으로 SDK 를 확인한다. 없으면 멈추고 사용자에게 설치를 요청한다(설치는 사용자 결정).
- 로컬 DB: Drift + SQLCipher. sqlcipher_flutter_libs 와 sqlite3_flutter_libs 를 함께 넣지 않는다.
  앱 시작 때 `PRAGMA cipher_version` 이 비어 있으면 실행을 멈춘다. 키는 기기 보안 저장소에만.
- HLC: 서버 `Hlc.java` 와 같은 형식 · 비교. 같은 시험 벡터 파일(공유 JSON)로 Dart · Java 결과가 같아야 한다.
- 결함 명령 → op 변환과 리듀서는 서버 DefectState 와 같은 시험 벡터로 같은 상태를 낸다.
- SyncEngine: op 큐(clientOpId · baseSeq) → push → 응답 판정 반영 → pull(change token) → rebase. 실패 시 지수 대기 재시도.
- 업로드: tus 5MB 청크 · HEAD 재개 · 백그라운드(workmanager). 원본 바이트는 촬영 직후 SHA-256 고정, 회전은 EXIF 로만.
- 충돌 화면: 서버 값 · 내 값 · 합친 값 중 선택 → 해결 API. 측정값은 자동 병합하지 않는다.
- 오프라인 인증 유예 시간은 05 FSD 원문 값을 쓰고, 코드 상수가 아니라 설정으로 둔다.
- 숫자: Dart double 을 쓰지 않고 Decimal 문자열로 서버에 보낸다(서버 BigDecimal HALF_UP).
- 실제 현장 사진 · 도면을 저장소에 넣지 않는다. 합성 도면 · 합성 사진만.
만들 것: mobile/ 앱 골격 · Drift 스키마 · HlcClock · DefectCommandService · SyncEngine · TusUploader · 충돌 화면 · 공유 시험 벡터 ·
  CI 에 flutter test 추가 · TC-FLD-001.
끝 조건: flutter test 통과 + 서버 [공통 끝 조건] + 공유 벡터 Dart/Java 결과 동일 + 비행기 모드 E2E(기록 → 재연결 → ACCEPTED) 1건.
```

#### P4-4. Step 12 나머지 — 이전 회차 결함 매칭 · 승계 상태 · 중복 병합 (매칭 · 승계 끝남 2026-12-03 · 중복 병합 다음)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]

할 일: 이번 회차 결함을 직전 회차 결함과 짝짓고, 승계 상태를 기록한다.
입력: 05-IMPL Step 12, BR-FLD-005, DEM `AdjacentMatcher`(Hungarian 재사용 후보 — 복사하지 말고 공용 위치를 먼저 검토), TC-FLD-010.
규칙:
- 점수 = 위치(같은 노드 · 정규화 좌표 거리) · 유형 · 크기. 자동 확정 · 후보 임계값은 05-IMPL 값(0.80 / 0.55)을 05 FSD 원문과 대조해 쓴다.
- 점수 계산은 순수 domain. tools/fld_golden_gen.py 로 Python 독립 구현(scipy linear_sum_assignment 허용) → golden → Java 패리티.
- 골든셋은 PM 이 판단한 합성 쌍만 쓴다. 실제 과거 보고서 자료를 저장소에 넣지 않는다.
- 매칭 결과는 제안이다. ENG 가 승계 상태(05 FSD 5종)를 고르는 op(DefectLineageLinked 등)로 이벤트에 남긴다.
- defect_lineage 표는 이벤트 프로젝션으로만 채운다. 직접 UPDATE 하지 않는다.
- 구역 잠금 검증에 "미확인 이전 결함" 항목을 더한다(README §5-28 에서 뺀 항목).
- 중복 결함 병합(DefectMerged)은 remove-wins 와 충돌하지 않게 리듀서 규칙을 먼저 설계 문서에 적는다.
만들 것: 마이그레이션(defect_lineage) · MatchingService · 리듀서 확장 · GET /lineages/{id}/timeline · 잠금 검증 항목 · TC-FLD-010 · golden.
끝 조건: [공통 끝 조건] + python3 tools/fld_golden_gen.py --check 와 Java 패리티 일치, 리듀서 무작위 순서 수렴 시험 유지.
```

##### P4-4 진행 (2026-12-03) — 결함 계보 · 회차 매칭

**설계 변경 승인 2026-12-03** (사용자 결정):

| 항목 | 설계 원안 (05_FLD · 05-IMPL) | 승인된 변경 | 이유 |
|---|---|---|---|
| 계보 저장 | 앱 op(`DefectLineageLinked`)를 `defect_event` 에 넣는다 | 별도 append-only 표 `fld.defect_lineage_event`(V0061) → 프로젝션 `fld.defect_lineage` 를 **유지한다** | 동기화 · 리듀서를 바꾸지 않는다. 앱 op 연결은 후속 |
| 지난 점검 조회 | 프로젝트 범위 안 결함만 | 같은 시설물의 지난 점검 결함은 **다른 프로젝트여도 조회 허용**(계보 사슬 · 후보 · 회차 매칭) | 진행성 판단에는 이전 회차 수치가 꼭 필요하다. 기준(다음) 결함 회차의 프로젝트 범위는 그대로 확인한다 |

끝난 것:

| 구분 | 내용 |
|---|---|
| 마이그레이션 | `V0061__fld_defect_lineage.sql` — `fld.defect_lineage_event`(LINKED · UNLINKED, 해제 사유 5자 이상, 예외 트리거) · `fld.defect_lineage`(next PK · prev UNIQUE = 1:1) · 권한 `fld:lineage:link` PM · ENG(PROJECT) |
| 점수 | 위치(같은 부재 노드 1.0 · 같은 층 + 부재 유형 0.6 · 같은 층 0.3) × 0.5 + 도면 좌표(1 − 거리/0.25) × 0.3 + 크기(폭, 없으면 길이) × 0.2. 값이 없으면 0.5. 등급 STRONG ≥ 0.800 · CANDIDATE ≥ 0.550 · 목록 하한 0.300. ⚠️ 05-IMPL 초기안 예시 값 |
| 매칭 | `DefectLineage.matchRounds` — 자격(다른 회차 · 먼저 관측 · 같은 유형 · 점수 ≥ 0.550) 있는 짝의 점수 합이 가장 큰 1:1 짝(Hungarian, 정수 천분율 가중 `LineageAssignment`). 예전 방식(점수 높은 짝부터)은 1순위 짝을 뺏긴 결함이 짝을 잃는다 — golden G-01: 탐욕 0.970 → 최적 1.378, G-05: 2.808 → 2.856 |
| API | `GET /api/v1/fld/defects/{id}/lineage` · `GET …/lineage/candidates`(응답에 `proposedPrevDefectId` · 후보별 `proposed` 추가) · `POST …/lineage` · `POST …/lineage:unlink` · `GET /buildings/{id}/lineages` · `POST /buildings/{id}/lineages:rebuild` · **`GET /rounds/{roundId}/lineage/matches[?prevRoundId=]`**(제안 · 신규 후보 · 못 찾은 이전 결함 · 이미 연결된 짝) |
| 권한 | 조회 · 매칭 제안 `fld:defect:read`(서비스가 회차 → 프로젝트 범위 확인) · 연결 · 해제 `fld:lineage:link` · 재구축 `fld:projection:rebuild` |
| golden | `tools/fld_golden_gen.py`(Python 독립 구현: 완전 탐색 + scipy `linear_sum_assignment` 교차 확인, 최적이 하나뿐인 합성 사례 7건) → `modules/fld/src/test/resources/golden/lineage/match_golden.json` → `DefectLineageMatchGoldenTest`(TC-FLD-010). `python3 tools/fld_golden_gen.py --check` |

남은 것: 중복 병합(DefectMerged) 리듀서 규칙 · 잠금 검증 "미확인 이전 결함" · 앱 op 연결 · 승계 상태 05 FSD 5종 원문 대조 · 회차 매칭 API 통합 시험 ·
Hungarian 공용화(DEM `AdjacentMatcher` 와 같은 알고리즘 — 공용 위치로 옮기는 일은 dem · common 범위라 후속).

#### P4-5. Step 13 나머지 — 재료시험 공식 DSL (다음)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]

할 일: 반발경도 · 탄산화 · 염화물 등 재료시험 계산을 버전 있는 공식 DSL 로 만든다.
입력: 05-IMPL Step 13, BR-FLD-007 · 008, TC-FLD-007 · 008, QAR AC-SEC-002(README §7 FLD 다음).
규칙:
- 공식과 보정 계수는 KS · 세부지침 원문을 확인한 뒤에만 넣는다. 기억으로 식을 쓰지 않는다. 확인 못 한 공식은 등록하지 않는다.
- formula_registry: 공식 id · 버전 · 시행일 · 근거 · JSON 본문. 등록 뒤 불변. 바꾸면 새 버전.
- 계산 결과에 공식 버전을 함께 저장한다. 나중에 공식이 바뀌어도 옛 결과는 옛 버전으로 재현된다.
- 입력 장비는 측정일 기준 CalibrationValidityPort 로 재검증. 무효면 잠정(TC-FLD-014 와 같은 규칙).
- Java FormulaEngine 과 Python 독립 구현(tools/fld_formula_golden_gen.py)이 같은 답(소수 자리 · HALF_UP 규칙은 설계 문서에 고정).
- `fld.material-test.recorded` 이벤트를 QAR AC-SEC-002 가 받게 계약 시험을 쓴다.
만들 것: 마이그레이션(formula_registry · material_test) · FormulaEngine · POST /material-tests:calculate · 이벤트 · TC-FLD-007 · 008 · golden.
끝 조건: [공통 끝 조건] + golden 패리티 + 공식 버전 2개 공존 시험.
```

#### P4-6. Step 14 나머지 · Step 15 — AIP 비동기 연결 · 증거 모드 (다음)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]

할 일: 검증된 사진을 AIP 큐로 비동기로 넘기고, 증거 모드(입회자 서명 · TSA 일일 앵커)를 만든다.
입력: 05-IMPL Step 14 · 15, AipJobApi, core 첨부 해시 체인(chain_scope = 회차), BR-FLD-004 · 010, TC-FLD-012.
규칙:
- `fld.photo.verified` → AIP 가 구독해 CRACK_MEASURE Job 을 만든다. FLD 가 AIP 내부를 부르지 않는다. 워커 꺼짐이면 Job 은 대기.
- 증거 모드 회차: 사진 삭제 불가(무효 표시만) · 시계 드리프트 경고 대신 차단 · 입회자 서명(전자서명 방식은 사용자 결정).
- 체인 입력 JSON 은 RFC 8785 JCS 라이브러리로 정규화. 직접 구현하지 않는다.
- EvidenceAnchorJob: 매일 회차 체인 머리 해시를 TSA(RFC 3161)에 보낸다. TSA 업체 · 비용은 사용자 결정. 결정 전에는 가짜 TSA 어댑터.
- 독립 검증기: Python CLI 가 체인 · 앵커를 저장소 코드 없이 검증한다(TC-FLD-012).
만들 것: AIP 구독 계약 시험 · 증거 모드 플래그 · 서명 포트 · EvidenceAnchorJob · `fld.evidence.anchored` · tools/fld_evidence_verify.py.
끝 조건: [공통 끝 조건] + 사진 1바이트 변조 · 체인 중간 삭제 → 검증기 실패 출력.
```

### P5. golden · 시험 프롬프트

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]

할 일: FLD 시험 목록을 채운다.
입력: 이 파일 P3 BR 표, docs/FLD_DESIGN.md, 기존 시험(DefectStateTest · FldMigrationTest · FldIntegrationTest · FldContractTest · FldUploadLimitsPolicyTest).
규칙:
- golden: 이전 회차 매칭(tools/fld_golden_gen.py — 2026-12-03 있음, `--check`) · 재료시험 공식(tools/fld_formula_golden_gen.py) → Kotlin 패리티.
- 공유 시험 벡터: HLC 비교 · 리듀서 입력/출력 JSON 을 서버 · 앱이 같이 쓴다(modules/fld/src/test/resources/vectors).
- 경계값: 시계 드리프트 5분 정확히 · 5분 1초, push 500건 · 501건, 청크 5MB · 5MB+1, 잠금 해제 사유 5자 미만.
- 불변 트리거: defect_event UPDATE/DELETE/TRUNCATE, 검증 photo UPDATE, zone_lock_audit DELETE → DB 예외.
- 권한: 비투입 ENG 403, 미배정 구역 NOT_ASSIGNED, 남의 충돌 해결 403, 내부 콜백은 ADMIN · SYSADMIN 만.
- 멱등: 같은 배치 3회 · 같은 해결 opId 2회 · 같은 업로드 세션 재생성 → 결과 1개.
- 동시성: 같은 회차 push 동시 10개 → seq 단조 · 중복 0, 마지막 구역 동시 잠금 2개 → survey.completed 1회.
- 재구축: 프로젝션 삭제 → 재구축 해시 동일, 리듀서 무작위 순서 1,000가지 수렴(TC-FLD-013) 유지.
만들 것: 시험 코드 · golden · 공유 벡터 · 시험 목록표(TC · BR · 시험 이름).
끝 조건: ./gradlew :modules:fld:test 와 :apps:erp-server:test --tests '*Fld*' 통과(공통 머리말 13번 방식). 앱이 있으면 flutter test 도.
```

### P6. 현장 시험 · 피드백

20분 체크리스트 (앱 전에는 웹 · API 시험 도구로, 앱 뒤에는 태블릿으로):

1. 회차 만들기 · 구역 3개 · 기술자 배정.
2. 균열 1건 기록 · 동기화 · 결함 번호 확인.
3. 같은 기록 재전송 → 1건 그대로.
4. 두 사람이 같은 폭을 다르게 입력 → 충돌 해결.
5. 교정 만료 장비로 측정 → 잠정 표시 확인.
6. 사진 업로드 중 끊고 다시 연결 → 이어서 완료.
7. 필수값 빠진 결함으로 구역 잠금 → 거부 목록 확인.
8. 모든 구역 잠금 → 보고서 스냅샷에서 결함 확인.
9. 잠긴 구역 수정 → 사유 요구 확인.

피드백 질문:

1. 결함 종류 · 필수 측정값이 지금 야장과 맞나? 빠진 종류는?
2. 위치 표기(동 · 층 · 그리드 · 부재 번호)가 보고서 표기와 같은가?
3. 오프라인으로 일하는 최대 시간은? 그동안 꼭 보여야 하는 정보는?
4. 충돌이 났을 때 누가 고르는 것이 맞나(작성자 · PM)?
5. 구역 잠금 전에 막아야 할 것이 지금 목록 말고 또 있나?

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]

할 일: FLD 시험 사용 안내를 만든다(PROMPT_BIBLE §5-6 형식, 20분).
입력: docs/manual/FLD.md, 이 파일 P6 체크리스트 · 질문.
규칙: 9줄 이하. 합성 건물 · 합성 사진만. 실제 현장 사진은 현장 PC 에서 얼굴 · 차량번호를 가린 뒤에만 보인다.
만들 것: docs/pilot/FLD_<날짜>.md (준비 · 체크리스트 · 피드백 표 · 알려 둘 한계: 앱 없음 · 도면 타일 없음 · 이전 회차 매칭 없음).
끝 조건: 체크리스트 줄마다 매뉴얼 체크리스트 번호가 붙어 있다.
```

## 7. 근거

- README §1(fld 의존 · 이벤트 화살표) · §2-1(V0017 · V0018, EQP V0014) · §4-12 · §4-14 · §5-28 · §7 FLD 다음.
- 코드: `modules/fld/src/main/java/com/atomeng/erp/fld/domain/DefectState.java` · `DefectTypes.java`(⚠️ 초기안) · `Hlc.java` ·
  `application/SyncService.java` · `PhotoUploadService.java` · `SurveyService.java` · `api/FldEvents.java` · `api/FldSurveyQuery.java` ·
  `adapter/in/web/FldController.java` · `db/migration/fld/V0017__fld_schema.sql` · `V0018__fld_seed.sql`.
- 재사용 후보: `modules/dem/src/main/java/com/atomeng/erp/dem/domain/AdjacentMatcher.java`(Hungarian).
- 계보 · 회차 매칭(2026-12-03): `modules/fld/src/main/kotlin/com/atomeng/erp/fld/domain/lineage/DefectLineage.kt` · `LineageAssignment.kt` ·
  `application/lineage/DefectLineageService.kt` · `adapter/in/web/DefectLineageController.kt` · `db/migration/fld/V0061__fld_defect_lineage.sql` ·
  `tools/fld_golden_gen.py` · `src/test/resources/golden/lineage/match_golden.json` · 시험 `DefectLineageTest` · `DefectLineageMatchGoldenTest` · `FldDefectLineageIntegrationTest`.
- 시험: `apps/erp-server/src/test/java/com/atomeng/erp/FldIntegrationTest.java` · `FldContractTest.java` · `policy/.../FldUploadLimitsPolicyTest.java` · `modules/fld/src/test/.../DefectStateTest.java`.
- 웹: `apps/erp-web/src/features/fld/`.
- Notion: 05-IMPL https://app.notion.com/p/3fa6585be6ea81a9b2f3c940e2c9321a (Step 0~15, BR-FLD-001~011, 파일럿 3주는 Step 13 · 14 사이).
- 공통 머리말 · 6단계: `docs/PROMPT_BIBLE.md` §5-0 ~ §5-7.

한 줄 요약: FLD 서버는 이벤트 소싱 · 동기화 · 충돌 · 이어 올리기 · 구역 잠금까지 끝났고, 이 프롬프트 세트는 Flutter 오프라인 앱 · 패키지와 도면 타일 · 이전 회차 매칭 · 재료시험 공식 · 증거 모드를 서버 규약을 바꾸지 않고 원문 확인 규칙 아래에서 만들게 한다.
