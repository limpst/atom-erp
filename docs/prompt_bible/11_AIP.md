# AIP AI 플랫폼 — 프롬프트 세트
# AIP AI platform — prompt set

작성 2026-11-29 · 기준 브랜치 `feat/cst-billing-collection` · 공통 규칙 `docs/PROMPT_BIBLE.md` §5-0

## 1. 배경 설명

- 안전진단 보고서에는 균열 폭 · 길이 · 소견 문장이 수백 개 들어간다. 기술자가 사진마다 손으로 재고 적는 시간이 길다.
- AIP 는 회사 GPU 서버의 AI(균열 판독 · 소견 초안 · 보고서 검토)를 ERP 가 **큐로 맡기고 결과를 감사 기록으로 남기는** 모듈이다.
- AI 결과는 언제나 **제안**이다. 기술자가 수락 · 수정 · 거절해야 보고서에 들어간다. 보고서 책임은 책임기술자에게 있다.
- 받는 쪽: RPT(소견 초안 REPORT_DRAFT) · QAR(보고서 검토 REPORT_REVIEW)는 `aip::api AipJobApi.runSync` 로 동기 호출한다. FLD 는 사진 분석을 요청한다.
- 실제 추론은 `services/aip-worker`(Python FastAPI)가 사내 vLLM(127.0.0.1:8080)으로 한다. 워커는 기본 꺼짐이고, 꺼져도 ERP 다른 기능은 그대로 돈다.
- 현장 사진에는 사람 얼굴 · 차량 번호판이 찍힌다. 학습에는 고객 동의와 가림 처리가 끝난 사진만 쓴다.

## 2. 현황

| 구분 | 끝난 것 (README §4-11 · §4-16 · 보안 검토 근거) | 남은 것 (README §7 근거) |
|---|---|---|
| 스키마 | `V0031__aip_schema.sql` 16개 표, `V0032__aip_seed.sql` 레지스트리 · 프롬프트 4종(⚠️ 예시, 가중치 해시 미측정), `V0050` canary 승인 · 직무 분리 · 모델 조회 | kb_document · kb_chunk(pgvector · pg_bigm 필요) |
| Job 큐 | 우선순위 1–4 · 에이징, SKIP LOCKED 디큐, 멱등 키 · 입력 정규화 해시, lease + 리퍼(15초), 실패 → 2^n초 백오프 → 3회 소진 DEAD, 마감 초과 DEAD, 협조적 취소, 조건부 완료(`status='RUNNING' AND worker_id=나`) | 워커 직접 디큐(공유 DB) · 하트비트 30초 · `/internal/v1/jobs` 등록형 |
| 입력 | 워커 이미지는 언제나 서버 저장 원본(`CoreAttachmentImageLoader` · 해시 재확인 · 15MB), 웹 요청의 `imageB64 · prompt · labels · model` 은 422(AIP-03 · 07) | S3/MinIO 직접 스트리밍 로더 · 서킷브레이커 |
| 워커 연결 | HMAC-SHA256 요청 서명(`WorkerRequestSigner` · 워커 `auth.py`, ±300초 · nonce), 비밀 32바이트 미만이면 기동 실패, 루프백 + allowed-hosts 만(AIP-06) | mTLS, SSE 진행률(`LISTEN aip_job_progress`) |
| 레지스트리 | TRAINED → EVALUATED → SHADOW → CANARY → PRODUCTION, SHADOW 진입 QA 승인 · PRODUCTION 진입 EXEC 승인, 같은 사람 두 승인 금지(DB CHECK), canary 25% 초과는 EXEC 선승인(403 AIP-403-001), murmur3_32 버킷 라우팅 | 평가 게이트 · 자동 롤백 워처 · MLflow, `aip.model.rolled-back` |
| 감사 | inference_audit 월 파티션(PK (job_id, created_at), append-only · TRUNCATE 금지), 현재월 + 3개월 선생성, 누락 탐지 5분 | 36개월 DETACH |
| 제안 · HITL | suggestion(스케일 NONE 이면 폭 금지 CHECK), 결정 diff, feedback training_eligible 2단계(데이터셋 커밋 때만 true, 트리거), 판정자 ≠ 라벨러 | Label Studio · 이중 라벨 합의, LakeFS 실제 커밋 · 데이터 카드 · 누수 검사 |
| 균열 측정 | ArUco 50mm 마커 mm/px · DLT 호모그래피 재투영 오차 2px 초과 무효 → MEASURE_REQUIRED, 중심선 길이 = (직교 1 + 대각 √2) 합 / 2, 10px 미만 가지 프루닝, EDT 폭, 소수 3자리 HALF_EVEN, golden 측정 11 + 스케일 3 완전 일치 | 레이저 · 게이지 스케일, 개인정보 블러(YuNet), 호모그래피 정면화 측정(TC-AIP-004), 분할 모델 ONNX · 타일 스티칭(TC-AIP-007) |
| 워커 | `/internal/v1/crack/score` · `/findings/generate` · `/crack/measure` · `/kb/search`(kiwipiepy 키워드) · `/report/draft` · `/report/review` · `/health`, OpenAPI 기록본 `contract/openapi.json` | 워커 `cv2.imdecode` 픽셀 상한(AIP-07 일부 수정) |
| 웹 | `apps/erp-web/src/features/aip/AipPage.tsx`(Job · 모델 · 제안 · 감사) | 제안 뷰어 SCR-AIP-01 |
| 시험 | TC-AIP-001 · 002 · 003 · 005 · 006 · 008 · 009 · 017 · 018 · 019 · 020 · 021, `AipIntegrationTest` · `MeasureGoldenTest` · `AipWorkerContractTest` · `AipWorkerLiveContractTest`, 워커 pytest | TC-AIP-004 · 007 · 010 · 011 · 012 · 013 · 014 · 015 · 016 |
| AI 균열 검토 · 결함 연결 (2026-12-03) | `V0060` `aip.suggestion.confirmed_defect_id` 1회 기록 트리거(ACCEPTED · MODIFIED 제안만, 바꾸기 금지) · API `GET /api/v1/aip/photos/{attachmentId}/image` · `GET /photos/{attachmentId}/jobs` · `GET /suggestions/{id}/review` · `POST /suggestions/{id}/defect-link` · 권한 기존 `aip:suggestion:read · update` · `aip:inference-job:read`(서비스가 범위 확인) · 코드 `CrackReviewController` · `CrackReviewService` | FLD `fld.photo.verified` 비동기 구독 |
| 균열 라벨링 직무 (2026-12-03) | `V0068` `aip.label_assignment`(단일 · 이중 slot, 같은 사람 두 slot 금지) · `aip.label_submission`(박스 · 다각형 · 정규화 0~1, append-only) · 판정자 ≠ 제출자 트리거(AIP-08 확장) · API 라벨러 `GET /api/v1/aip/label-tasks/mine` · `POST /label-tasks:claim-next` · `GET /label-tasks/{id}` · `GET /label-tasks/{id}/image` · `POST /label-tasks/{id}/submission` · `POST /label-tasks/{id}/release`, 검수 `GET /label-queue` · `GET /label-queue/{id}` · `POST /label-queue/{id}/assignments` · `POST /label-queue/{id}/review` · 권한 `aip:label-task:read · update`(LABELER SELF) · `aip:label-queue:read · assign`(QA · SYSADMIN, ALL) · `aip:adjudication:create` | 합의(IoU · kappa) 지표 · Label Studio 연동 |

## 3. 용어 정리

| 용어 | 쉬운 뜻 | 어떻게 읽나 |
|---|---|---|
| Job | AI 에게 맡긴 일 1건 | 상태 QUEUED · RUNNING · SUCCEEDED · FAILED · DEAD · PREEMPTED · CANCELLED |
| lease | 워커가 Job 을 잡고 있을 수 있는 시간 | 끝나면 리퍼가 QUEUED 로 되돌린다 |
| SKIP LOCKED | 다른 워커가 잠근 행을 건너뛰고 다음 행을 가져오는 SQL | 같은 Job 을 두 워커가 잡지 않는다 |
| DEAD | 재시도를 다 써서 포기한 Job | 사람이 원인을 본다 |
| shadow · canary · production | 모델 배포 단계. 비교만 · 일부 요청 · 전체 요청 | 단계마다 사람 승인 |
| ArUco 마커 | 한 변 길이를 아는 인쇄 표지 | 사진의 px 를 mm 로 바꾸는 기준(50mm) |
| 재투영 오차 | 마커 꼭짓점을 계산 평면에 되돌렸을 때 어긋난 px | 2px 초과면 마커가 들뜬 것으로 보고 폭을 만들지 않는다 |
| MEASURE_REQUIRED | "현장 측정 필요" 표시 | 폭 숫자 대신 붙는다 |
| 중심선 (skeleton) | 균열 영역을 1px 두께 선으로 줄인 것 | 길이 계산의 입력 |
| EDT | 각 점에서 가장 가까운 경계까지 거리 | 균열 폭 = 2·EDT − 1 |
| HITL | 사람이 AI 결과를 확인하는 단계 | 수락 · 수정 · 거절 |
| training_eligible | 이 결과를 학습에 써도 되는지 | 데이터셋 커밋 때만 true |
| HMAC 서명 | 공유 비밀로 요청 위조를 막는 서명 | 머리글 X-Atom-Timestamp · Nonce · Signature |

## 4. 법령 · 업무 기준

| 기준 | 내용 | 시스템에서 쓰는 곳 | 확인 상태 |
|---|---|---|---|
| 개인정보 보호법 — 사진 속 얼굴 · 차량 번호 | 식별 가능한 사람 · 차량이 찍힌 영상의 처리 · 가명처리 요건 | input_privacy(블러 완료), 라벨링 큐 진입 조건 | ⚠️ 원문 확인 필요 |
| 개인정보 보호법 — 이동형 영상정보처리기기(드론 · 휴대 촬영) | 촬영 사실 표시 · 촬영 제한 | Step 14 드론 파이프라인, FLD 촬영 안내 | ⚠️ 원문 확인 필요 |
| 고객 용역 계약 — 학습 활용 동의 | 고객 건물 사진을 모델 학습에 써도 되는지 | project_consent, BR-AIP-012 | ⚠️ 계약서 조항 확인 필요 |
| 인공지능 관련 법령(기본법 · 하위 규정) | 고영향 AI 해당 여부 · 고지 · 기록 의무 | 감사 기록 · AI 결과 표시 문구 | ⚠️ 해당 여부 · 시행 시점 원문 확인 필요 |
| 시설물안전법 · 세부지침 — 균열 폭 상태 평가 기준 | 등급 경계 폭 값 | NEAR_GRADE_BOUNDARY_* 플래그, RPT 등급 엔진 | ⚠️ 원문 확인 필요(RPT 시드와 같은 행을 쓴다) |
| 안전진단 보고서 책임 | 결과에 대한 책임기술자 확인 · 서명 | AI 결과는 제안, RPT 가드(BR-AIP-001) | ⚠️ 원문 확인 필요 |
| 사내 보안 기준 | 외부 송신 금지 · 사내 주소만 · 워커 서명 | BR-AIP-011, AIP-06 | 적용됨(보안 검토 AIP-03 · 06 · 07) |
| 모델 · 데이터 라이선스 | 기반 모델 · LoRA · 글꼴 · 데이터셋 이용 조건 | model_version 메타데이터 | ⚠️ 각 라이선스 원문 확인 필요 |

- 조문 · 시행일 · 경계 폭 값은 이 문서에서 단정하지 않는다. 프롬프트가 Claude 에게 원문(국가법령정보센터 · 개인정보보호위원회 안내서 · 국토교통부 세부지침)을 확인하게 시킨다.
- 확인한 값은 규칙 시드(값 · 근거 · effective_from)로 넣는다. 균열 폭 등급 경계는 RPT 규칙표 한 곳에만 두고 AIP 는 읽기만 한다.

## 5. 결론

1. **AI 는 제안만 한다.** 보고서 · 등급에 들어가는 값은 사람이 수락한 값뿐이다.
2. **스케일을 믿을 수 없으면 숫자를 만들지 않는다.** 마커 없음 · 재투영 오차 2px 초과 → "현장 측정 필요".
3. **계산은 두 언어로 같은 답을 낸다.** 길이 · 프루닝 · EDT · 반올림은 Python 워커와 Java 가 golden 으로 일치해야 한다.
4. **모델 승격은 두 사람 승인**이다. QA 와 EXEC 는 다른 사람이어야 하고, canary 비율 상한을 넘으면 EXEC 선승인이 필요하다.
5. **워커는 신뢰 경계 밖**으로 본다. 서명 · 루프백 · 서버 원본 입력 · 결과 조건부 저장으로 지킨다. 기본값은 꺼짐이다.

## 6. 프롬프트 세트

### P1. 현행 업무(As-Is) 인터뷰 질문지

| 역할 | 질문 | 왜 묻나 |
|---|---|---|
| ENG | 1. 균열 폭은 지금 무엇으로 재나(균열 게이지 · 확대경 · 사진)? 한 현장에 몇 개를 재나? | 스케일 방식 우선순위(ArUco · 레이저 · 게이지) |
| ENG | 2. 사진에 마커 · 자를 함께 찍나? 어떤 크기 표지를 쓰나? | 50mm 마커 운용 · 인쇄 규격 |
| ENG | 3. 폭 숫자를 사진만 보고 적는 경우가 있나? 나중에 현장에서 다시 잰 적은? | MEASURE_REQUIRED 처리 흐름 |
| ENG | 4. 소견 문장은 어디서 가져오나(이전 보고서 · 표준 문구)? | REPORT_DRAFT 근거 · 지식베이스 |
| ENG | 5. AI 결과를 고치면 무엇을 주로 고치나(위치 · 폭 · 유형)? | feedback diff · 라벨 우선순위 |
| QA | 6. 보고서 검토에서 가장 자주 나오는 지적 5개는? | REPORT_REVIEW 규칙 · CitationGuard |
| QA | 7. AI 가 낸 값이 사람 측정과 얼마나 다르면 문제로 보나? | FLD 2배 차이 알림 기준 |
| PM | 8. 고객이 사진을 학습에 쓰는 것에 동의한 적이 있나? 계약서에 조항이 있나? | project_consent · 동의 기록 |
| PM | 9. 사진에 사람 · 차량이 찍힌 경우 지금 어떻게 처리하나? | 블러 단계 위치 |
| 경영지원 | 10. 고객에게 AI 사용 사실을 알리나? 보고서에 적나? | 표시 문구 · 법령 확인 |
| 시스템 관리 | 11. GPU 서버는 몇 대이고 누가 켜고 끄나? 야간 학습 창은? | VRAM 예산 · 학습 창(Step 3 · 11) |
| 시스템 관리 | 12. 새 모델은 누가 만들고 어떤 시험셋으로 평가하나? | 평가 게이트 · 골든 누수 검사 |
| EXEC | 13. 새 모델을 전체에 쓰기 전에 누가 결정하나? | PRODUCTION 승인자 |
| 라벨러 | 14. 라벨 작업은 누가 하고, 의견이 다르면 누가 정하나? | 이중 라벨 합의 · 판정자 |

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: docs/process/raw/<날짜>_AIP.md (위 14개 질문 메모), 현장 사진 촬영 규칙 문서의 목차(사진 없음).
규칙: PROMPT_BIBLE §5-1 형식. 사진 파일 · 사람 얼굴이 있는 자료를 저장소에 넣지 않는다. 측정 값 예시는 합성 값.
만들 것: docs/process/ASIS_AIP.md — 촬영 → 측정 → 소견 작성 → 검토 → 보고서 반영 단계표, 문제와 가린 예, 예외(마커 없음 · 재측정 · 얼굴 노출), mermaid 1개.
끝 조건: 모든 단계에 "누가" · "어디에 적나". 마지막 줄에 확인 필요 항목 수.
```

### P2. 사용자 업무 매뉴얼

- 역할: ENG, QA, PM, EXEC, SYSADMIN, LABELER.
- 화면: Job 목록 · Job 상세(이벤트) · 사진별 제안 · 제안 결정 · 프로젝트 학습 동의 · 사진 가림 표시 · 라벨 판정 · 데이터셋 커밋 · 모델 목록 · 승인 · 승격 · 감사 조회.

체크리스트 씨앗:

1. 워커가 꺼져 있으면 Job 이 "대기" 로 남고 다른 화면은 정상이다(NFR-AIP-03).
2. 같은 Idempotency-Key 로 Job 을 두 번 만들면 1건만 생긴다(TC-AIP-001).
3. 마커가 있는 사진은 폭이 mm 와 불확도로 보인다(TC-AIP-006).
4. 마커가 없거나 들뜬 사진은 폭 대신 "현장 측정 필요" 가 보인다(BR-AIP-002, TC-AIP-005 · 021).
5. 제안을 수정하면 바뀐 필드 전후가 기록된다.
6. 동의 · 가림이 없는 프로젝트의 제안은 라벨 큐에 가지 않는다(BR-AIP-012, TC-AIP-020).
7. 데이터셋 커밋 전에는 "학습 가능" 이 false 다.
8. QA 승인 없이 SHADOW 로 올릴 수 없다.
9. 같은 사람이 QA · EXEC 승인을 둘 다 할 수 없다(AIP-403-002).
10. canary 비율 25% 초과는 EXEC 선승인 없이 막힌다(AIP-403-001).
11. 감사 조회에서 Job 마다 모델 · 프롬프트 버전 · 입력 해시가 보인다.
12. (구현 예정) 진행률이 화면에 실시간으로 보인다(SSE).
13. (구현 예정) 얼굴 · 번호판이 자동으로 가려진다(Step 4 블러).

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: docs/process/ASIS_AIP.md, README §4-11 · §4-15(AIP 목록 API), apps/erp-web/src/features/aip/*
규칙: PROMPT_BIBLE §5-2 형식. 화면 글에 "AI 판정" 대신 "AI 제안" 을 쓴다. 없는 화면은 "(구현 예정)".
만들 것: docs/manual/AIP.md — 역할별 순서표, As-Is ↔ 새 단계 대응표, 위 체크리스트 13줄 + 피드백 표.
끝 조건: 체크리스트 줄마다 BR-AIP 번호 또는 "새 규칙 필요".
```

### P3. 설계 맞추기

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: docs/manual/AIP.md, Notion 11 https://app.notion.com/p/3fa6585be6ea812aafb9df5451595d2c ·
      11-IMPL https://app.notion.com/p/3fa6585be6ea81e9bc34d31c50088b02, README §4-11 · §5 27번, docs/SECURITY_REVIEW_2026-10-19.md AIP-01~08, modules/aip/**, services/aip-worker/**
할 일: docs/AIP_DESIGN.md 를 만든다.
  1) 데이터: 16개 표 · 불변 대상(job_event · inference_audit · training_eligible 전환 · adjudication) · 파티션 정책.
  2) 상태 전이표: JobStatus(설계 A6.1 + 추가 QUEUED → DEAD · RUNNING → CANCELLED), ModelStage(A6.3), suggestion(A6.2).
  3) BR-AIP 씨앗을 Notion 번호 그대로: 001(RPT 가드) · 002(스케일 없으면 폭 금지) · 003(불확도) · 005 · 006(평가 게이트) · 008(자동 롤백) · 009 · 010 · 011(외부 송신 금지) · 012(학습 2단계).
     각 줄에 이유 · 위반 오류 코드 · 시험 이름.
  4) 권한표: ENG · QA · PM · EXEC · SYSADMIN · LABELER × (Job 생성 · 취소 · 제안 결정 · 동의 · 가림 표시 · 판정 · 커밋 · 승인 · 승격 · 감사 조회). README §5 27번의 세부 권한 결정을 옮긴다.
  5) 이벤트: aip.job.queued · aip.job.started · aip.job.failed · aip.inference.completed · aip.suggestion.decided · aip.dataset.committed · aip.model.promoted (멱등 키 = jobId 등).
  6) 워커 계약: contract/openapi.json 경로 7개 · 서명 머리글 · 오류 코드(AIP-401-001 · AIP-503-001).
  7) 법령 표: §4 각 줄을 원문으로 확인한다. 확인 못 하면 ⚠️ 를 남긴다. 기억으로 조문 · 날짜를 채우지 않는다.
끝 조건: 매뉴얼 체크리스트 모든 줄이 TC-AIP 번호와 연결된다.
```

### P4-1. Step 1 — aip 스키마 · ERP Job API (끝남 · SSE 다음)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
끝난 부분 규칙(다시 만들 때):
  - job: 우선순위 1–4 · idempotency_key UNIQUE · input_sha256(정렬된 첨부 sha256 + 정규 params, 이미지 본문 대신 해시) · deadline_at · lease_until · cancel_requested,
    pg_notify('aip_job_progress') 트리거. 웹 멱등 키 충돌은 409 AIP-409-003 이고 남의 jobId 를 돌려주지 않는다(AIP-04).
  - POST /api/v1/aip/jobs 202 + Location. 사진 작업은 projectId · 첨부 필수, 첨부 소속 프로젝트 = Job 프로젝트(AIP-03).
  - inference_audit 월 파티션 PK (job_id, created_at), aip.ensure_audit_partition() 현재월 + 3개월.
다음 할 일: SSE 진행률 — LISTEN aip_job_progress → SseEmitter, GET /api/v1/aip/jobs/{id}/events/stream.
  권한 검사는 구독 시작 때 Job 단건 조회와 같은 규칙(AipAccess), 연결당 하나의 Job 만. 연결 수 상한을 설정으로 둔다.
시험: TC-AIP-001 · 017 회귀, SSE 다른 프로젝트 Job 구독 403, 연결 끊김 뒤 재연결은 마지막 이벤트 id 부터.
끝 조건: ./gradlew :modules:aip:test --tests '*AipMigrationTest*' 와 :apps:erp-server:test --tests '*AipIntegrationTest*' 통과.
```

### P4-2. Step 2 — 워커 직접 디큐 · 하트비트 · mTLS (일부 끝남 · 다음)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
입력: Notion 11-IMPL Step 2, README §5 27번(큐 처리 주체), modules/aip/.../JobService.java · AsyncJobProcessor.java, services/aip-worker/src/atomeng_aip/{app,auth}.py
지금: ERP 가 디큐(SKIP LOCKED · 에이징) → 워커 HTTP 호출(트랜잭션 밖) → 조건부 완료. lease 120초, 리퍼 15초.
할 일:
 1. 워커가 직접 디큐하는 경로를 설정 플래그로 더한다(기본 = 지금 ERP 디큐). 두 경로가 같은 SQL(설계 B7.4)을 쓰게 SQL 을 한 파일로 둔다
 2. heartbeat: 워커가 30초마다 lease_until 연장 + 진행률. 연장 UPDATE 도 `worker_id = 나 AND status='RUNNING'` 조건
 3. /internal/v1/jobs 등록형 엔드포인트(설계 B4.4) — 기존 서비스별 동기 엔드포인트는 남긴다
 4. 협조적 취소: 단계마다 cancel_requested 확인
 5. mTLS: uvicorn CERT_REQUIRED + 클라이언트 인증서 CN 허용 목록. 지금 HMAC 서명은 지우지 않고 둘 다 쓴다
    인증서 · 키 파일은 저장소에 넣지 않는다. 시험은 시험 시작 때 만든 임시 CA
 6. DB 계정: 워커 전용 역할은 aip.job · job_event 의 필요한 열만 UPDATE. 다른 스키마 권한 없음
규칙: 결과는 한 번만 저장된다. lease 를 잃은 늦은 결과는 버리고 job_event 에 기록한다.
시험: TC-AIP-002 회귀(lease 만료 → QUEUED · attempts 2 · 결과 1회), 하트비트 중단 → 리퍼 회수, 두 워커 동시 디큐 → 중복 0, 늦은 결과 버림.
  Python: services/aip-worker 에서 uv run pytest (test_auth.py 포함).
끝 조건: ./gradlew :apps:erp-server:test --tests '*AipIntegrationTest*' --tests '*AipWorkerContractTest*' 통과 + 워커 pytest 통과.
```

### P4-3. Step 3 — vLLM 서빙 · VRAM 예산 (다음)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
할 일: VRAM 실측 절차와 멀티 LoRA 호환성 리포트를 만든다. 지금 비-vLLM VRAM 예산 4.5GB 는 설정값이다(실측 아님).
규칙: 실측 결과는 날짜 · GPU 모델 · 드라이버 · vLLM 버전과 함께 표로. 측정하지 않은 값은 "미측정". 외부 모델 다운로드는 사람이 한다.
끝 조건: docs/AIP_VRAM_<날짜>.md 표 + vram_budget_mb 기본값 갱신 PR 초안.
```

### P4-4. Step 4 — 전처리 · 스케일 보정 (ArUco 끝남 · 나머지 다음)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
끝난 부분: ArucoScale — mm/px = 마커 mm / 변 px 평균, 불확도 0.5√2/변 px, 정규화 DLT 호모그래피 → 재투영 오차, 2px 초과 무효.
  워커 /crack/measure — OpenCV ArUco 1 · 2마커 보드.
다음 할 일:
  - 레이저 · 게이지 스케일(각 방식의 불확도 식을 설계에 먼저 적는다)
  - 호모그래피 정면화 측정(TC-AIP-004)
  - 개인정보 블러: 얼굴(YuNet ONNX) + 번호판 → 가림본 생성, 원본은 접근 제한 저장소에 분리. input_privacy 는 가림본이 생겼을 때만 true
  - 워커 cv2.imdecode 픽셀 상한(AIP-07 남은 부분)
규칙: 블러 재현율 목표값은 사내 평가셋으로 정한다. 평가셋 사진은 저장소에 넣지 않는다. 가림 기준은 개인정보 보호법 원문 확인 뒤 BR 로.
  마커 한 변 50mm 는 인쇄 규격이다. 인쇄 오차 허용치를 설계에 적고, 마커 id 별 실제 크기를 레지스트리로 둔다.
시험: TC-AIP-003 · 005 · 021 회귀, TC-AIP-004, 픽셀 폭탄 이미지 거부.
끝 조건: ./gradlew :modules:aip:test --tests '*MeasureGoldenTest*' 통과 + 워커 uv run pytest tests/test_scale.py tests/test_measure.py 통과.
```

### P4-5. Step 5 — 타일 분할 추론 · 스티칭 (다음)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
할 일: 분할 모델 ONNX + 타일 스티칭(TC-AIP-007). 지금은 합성 이미지용 임계값 분할이다.
규칙: 타일 경계에서 한 균열이 둘로 끊기지 않게 겹침 영역을 둔다. 합친 마스크로 측정하고, 타일별 측정 합으로 대신하지 않는다.
끝 조건: TC-AIP-007 통과, 합성 큰 이미지에서 타일 유무 결과 차이 출력.
```

### P4-6. Step 6 — 균열 폭 · 길이 측정 + 불확도 (끝남 — 다시 만들 때 쓰는 프롬프트)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
규칙:
  - Java domain/measure 는 순수 Java. 세선화는 하지 않고 워커가 보낸 중심선을 받는다(skimage 와 비트 단위 같은 세선화를 Java 로 다시 만들지 않는다).
  - 길이 = (직교 이웃 1 + 대각 이웃 √2) 합 / 2. 끝점 · 갈림점은 교차수(0→1 전이 수)로 판정. 10px 미만 가지 프루닝.
  - EDT 는 정확 EDT(Felzenszwalb). 폭 = 2·EDT − 1 의 P99 · 평균 · P95, 불확도 전파.
  - 플래그: NEAR_GRADE_BOUNDARY_* · LOW_RESOLUTION_RETAKE · MEASURE_REQUIRED. 등급 경계 폭은 RPT 규칙표 값을 읽는다(⚠️ 예시).
  - 반올림 소수 3자리 HALF_EVEN(Python round 와 같음). 이 값은 금액이 아니므로 공통 규칙 3번(HALF_UP)의 예외로 문서에 적는다.
  - DB: 스케일 NONE 이면 폭 열 금지 CHECK(BR-AIP-002).
시험: TC-AIP-006 · 019 회귀, golden M01 · M06 · L01 · L02 · S01~S03.
끝 조건: ./gradlew :modules:aip:test --tests '*MeasureGoldenTest*' --tests '*AipDomainTest*' 통과.
```

### P4-7. Step 7 — VLM 분류 · 구조화 출력 · 결과 병합 (일부 끝남 · 다음)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
끝난 부분: /crack/score 서빙 LoRA crack 첫 토큰 로그우도 2지선다(기본 라벨 crack/normal), /findings/generate JSON 스키마 강제 · 서술 속 수치+단위 제거.
다음 할 일: 몽타주 크롭 VLM · 분할 결과와 VLM 결과 병합(IoU), 병합 규칙의 경계 시험.
규칙: VLM 출력의 수치는 측정 도메인 값으로만 채운다. 모델이 만든 숫자는 버린다.
끝 조건: 워커 uv run pytest 통과 + :apps:erp-server:test --tests '*AipWorkerContractTest*' 통과.
```

### P4-8. Step 8 — HITL 피드백 · 제안 뷰어 (서버 끝남 · 뷰어 · RPT 가드 다음)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
끝난 부분: CRACK_DETECT 성공 → 성분마다 suggestion, POST /suggestions/{id}/decision(diff 자동), feedback training_eligible=false,
  동의 ∧ 블러면 라벨 큐(수락은 20% 결정론 표본 · 거절 · 저신뢰 우선), aip.suggestion.decided, 30일 미확인 만료.
다음 할 일:
  - FLD fld.photo.verified 구독 → 분석 Job 자동 생성(멱등 키 = 사진 id + 모델 버전)
  - 제안 뷰어 SCR-AIP-01(사진 위 마스크 · 중심선 · 폭 표시, 수락 · 수정 · 거절, toast + 되돌리기 7초)
  - BR-AIP-001 RPT 가드: 결정되지 않은 AI 제안 값은 보고서 스냅샷에 들어가지 않는다(TC-AIP-010)
규칙: 결정은 제안의 프로젝트 투입자만. projectId 없는 제안은 요청자만(AIP-05).
끝 조건: :apps:erp-server:test --tests '*AipIntegrationTest*' 통과 + apps/erp-web npm run typecheck && npm test 통과.
```

### P4-9 ~ P4-12. Step 9 라벨링 · Step 10 데이터셋 · Step 11 재학습 · Step 12 평가 게이트 · 배포 (일부 끝남 · 다음)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
끝난 부분: 판정(adjudication) · POST /datasets/{name}/commits(승인 피드백만 · sha256(project · date) 그룹 분할 val 15% · 매니페스트 SHA-256 = 커밋 id · training_eligible=true 트리거),
  레지스트리 승격 · 승인 · canary 상한 · 직무 분리.
한 번에 Step 하나씩:
  Step 9  Label Studio 연동 · 이중 라벨 합의(IoU · kappa, TC-AIP-015) — 판정자 ≠ 라벨러(AIP-08)
  Step 10 LakeFS 실제 커밋 · 데이터 카드 · 골든 누수 검사(TC-AIP-011): 평가셋 사진 해시가 학습셋에 있으면 커밋 거부
  Step 11 QLoRA 야간 학습 창(TC-AIP-013) — 학습 실행은 사람이 켠다. Claude 는 스크립트 · 시험만
  Step 12 평가 게이트(BR-AIP-006) · 자동 롤백 워처(BR-AIP-008, TC-AIP-012) · MLflow 동기화 · aip.model.rolled-back
          (이벤트 이름 규칙이 back 을 막으므로 공통 규칙 문서에서 예외 또는 다른 이름을 먼저 정한다)
규칙: 평가 지표 임계값은 사전에 문서로 정하고 커밋한다. 결과를 본 뒤 바꾸지 않는다. 바꾸면 새 버전으로 기록한다.
끝 조건: 그 Step 의 TC 통과 + :apps:erp-server:test --tests '*AipIntegrationTest*' 통과.
```

### P4-13 ~ P4-15. Step 13 RAG · REPORT_DRAFT · Step 14 REPORT_REVIEW · STT · 드론 · Step 15 관측성 · 가드레일 (일부 끝남 · 다음)

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
끝난 부분: /kb/search kiwipiepy 명사 키워드 OR + bigram(KEYWORD_ONLY), /report/draft 근거 0건 INSUFFICIENT_EVIDENCE · 인용 · 수치 · 금지 표현 검증기 · 1회 재생성 후 FAILED,
  /report/review QAR CitationGuard 계약, RPT POST /api/v1/rpt/revisions/{id}/ai-draft(제안만, 워커 없음 503 RPT-503-002).
다음:
  Step 13 pgvector · pg_bigm 하이브리드 검색 + RRF · reranker(운영 DB 이미지에 확장 설치 — 내장 PG 시험은 KEYWORD_ONLY 유지)
  Step 14 REPORT_REVIEW 결정론 규칙 R-RULE-01~04 · STT · 드론(이동형 영상 촬영 법령 원문 확인 뒤)
  Step 15 egress 차단(TC-AIP-014) · 재현성(TC-AIP-016: 같은 입력 · 모델 · 프롬프트 → 같은 결과 해시) · OTel
규칙: 지식베이스 문서는 효력 종료일이 지난 문서를 검색에서 뺀다. 법령 문서는 원문과 시행일을 함께 저장한다.
끝 조건: 워커 uv run pytest tests/test_search_draft.py 통과 + 해당 TC 통과.
```

### P5. golden · 시험 프롬프트

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
golden:
  - tools/aip_golden_gen.py 가 Python 워커 코드로 합성 측정 · 스케일 사례를 만든다(지금 측정 11 + 스케일 3).
  - 새 사례를 더할 때: 계단형 대각선(가짜 갈림점), 10px 경계 가지(9 · 10 · 11px), 1px 폭, 마커 1개 · 2개, 재투영 1.9 · 2.0 · 2.1px, 등급 경계 근처 폭.
  - 허용 오차: 재투영 오차 ±0.05px, 무효 사례 상대 3%, 나머지 완전 일치. 허용 오차를 넓히려면 이유를 README §5 에 적는다.
  - 다시 만들기: python3 tools/aip_golden_gen.py → 파일 diff 가 없어야 한다(같은 seed).
시험 목록:
  - 큐: lease 만료 · 하트비트 · 늦은 결과 · DEAD · 마감 · 우선순위 · 에이징 · 취소(QUEUED · RUNNING)
  - 멱등: 같은 키 재생성, 웹 키 충돌 409 AIP-409-003, 동기 호출 재사용
  - 불변: inference_audit UPDATE · DELETE · TRUNCATE, training_eligible 되돌리기 트리거
  - 권한: 직무 분리(QA ≠ EXEC · 판정자 ≠ 라벨러), canary 상한, PROJECT 범위, projectId 없는 Job
  - 보안: 서명 없음 · 시각 ±300초 밖 · nonce 재사용 → 401, 루프백 밖 주소 기동 거부, 웹 imageB64 422
  - 계약: AipWorkerContractTest(요청 7종 · 기록 스키마) · AipWorkerLiveContractTest(.venv 있을 때 실제 uvicorn)
끝 조건: ./gradlew :modules:aip:test 와 :apps:erp-server:test --tests '*Aip*' 통과 + services/aip-worker 에서 uv run pytest 통과.
```

### P6. 현장 시험 · 피드백

20분 체크리스트:

1. 마커를 붙인 합성 시험 사진으로 분석 Job 을 만든다.
2. 폭 · 길이 · 불확도가 보이는지 확인한다.
3. 마커 없는 사진에서 "현장 측정 필요" 를 확인한다.
4. 제안 1건을 수정하고 전후 기록을 본다.
5. 제안 1건을 거절한다.
6. 워커를 끈 상태에서 Job 이 대기로 남는지 본다.
7. 모델 목록에서 승인자 두 명이 다른지 본다.
8. 감사 조회에서 방금 Job 의 모델 · 프롬프트 버전을 찾는다.
9. 막힌 곳 · 바라는 것을 피드백 표에 적는다.

피드백 질문:

- 폭 숫자와 실제 게이지 측정 차이가 현장에서 받아들일 수준인가?
- "현장 측정 필요" 가 너무 자주 나오나? 촬영 방법을 바꾸면 줄어드나?
- 50mm 마커를 현장에서 붙이기 쉬운가? 다른 크기가 필요한가?
- 소견 초안 문장을 그대로 쓸 수 있나, 매번 고치나?

```text
[공통 머리말 — docs/PROMPT_BIBLE.md §5-0]
할 일: PROMPT_BIBLE §5-6 형식으로 docs/pilot/AIP_<날짜>.md 를 만든다. 위 체크리스트 9줄 · 질문 4개.
규칙: 실제 현장 사진을 쓸 때는 현장 PC 에서 얼굴 · 번호판을 먼저 가린다. 저장소에는 올리지 않는다.
끝 조건: 체크리스트 줄마다 TC-AIP 번호.
```

## 7. 근거

- `README.md` §1(AIP · WORKER 그림) · §2-1 · §4-11 · §4-15(AIP 목록 API · DevAipWorker) · §4-16(AIP-02 · 01b · 08) · §5 27번 · §7 AIP 줄.
- `docs/SECURITY_REVIEW_2026-10-19.md` AIP-01 ~ 08(AIP-03 서버 원본 입력 · AIP-06 HMAC 서명 · AIP-07 일부 수정).
- 코드: `modules/aip/src/main/java/com/atomeng/erp/aip/**`(JobService · AsyncJobProcessor · ModelRegistryService · SuggestionService · domain/measure/* · WorkerRequestSigner · CoreAttachmentImageLoader · AipProperties),
  `modules/aip/src/main/resources/db/migration/aip/V0031` · `V0032` · `V0050`, `services/aip-worker/`(app.py · auth.py · contract/openapi.json · tests/), `tools/aip_golden_gen.py`.
- Notion 11 https://app.notion.com/p/3fa6585be6ea812aafb9df5451595d2c · 11-IMPL https://app.notion.com/p/3fa6585be6ea81e9bc34d31c50088b02 (Step 0~15 목록 · Step 2 체크리스트).

한 줄 요약: AIP 는 큐 · 레지스트리 · 감사 · 제안 · ArUco 균열 측정과 Python=Java golden 을 끝냈고, 다음은 워커 직접 디큐 · 하트비트 · mTLS · SSE · 원본 로더 확장과 개인정보 블러이며, AI 결과는 끝까지 사람이 결정하는 제안으로 둔다.
