# 장애 정보 국내 보관 설계안 (묶음 Q, 2026-12-03)

KR: 운영안 A(Render · Singapore)에서 장애 정보 표만 국내에 두는 방법 비교
EN: Keeping only the disability tables in Korea under deployment plan A (Render · Singapore)

> 설계만 한다. 이번 묶음에서 코드는 바꾸지 않았다(아래 "안 (a) 를 고르면 바꿀 곳" 은 목록이다).
> **최종 판단은 법무가 한다.** 법령 문구는 2차 출처로 확인했다. 사람이 law.go.kr 원문과 대조해야 한다(⚠️ 확인 필요).

## 1. 배경 설명

- 운영안 A 가 결정됐다(2026-12-03, `docs/PROD_DEPLOYMENT_PLAN.md`). ERP 서버와 PostgreSQL 은 Render Singapore 에 있다.
- Render 에는 한국 region 이 없다(`render.yaml` `region: singapore`). 그래서 모든 개인정보가 국외에 저장된다.
- 장애 정보는 "건강에 관한 정보" 라서 민감정보다(개인정보 보호법 제23조). 일반 개인정보보다 규칙이 엄격하다.
- 사용자 결정(2026-12-03): 다른 정보는 Singapore 에 두되, **장애 정보 표만 국내 보관** 하는 설계를 만든다.
- 이 문서는 방법 3개를 비교하고 하나를 추천한다.

## 2. 현황

| 항목 | 상태 |
|---|---|
| 장애 정도 암호화 | 끝남. PiiCipher AES-256-GCM, 키는 환경변수 `ATOM_PII_KEY_V{n}`(V0071) |
| 평문 칸 제거 | V0080. 남은 평문 행이 있으면 마이그레이션이 실패한다 |
| 입력 API · 이력 | 끝남(V0079). 등록 · 수정 · 종료 이벤트, 근거 문서(암호문), CSV 미리보기(암호문) |
| 장애 정보가 있는 표 | `hrq.disability_profile` · `hrq.disability_profile_event` · `hrq.disability_evidence` · `hrq.import_batch`(kind=DISABILITY) |
| 국내 보관 | 아직 없음. 지금은 4개 표 모두 Singapore DB 안에 암호문으로 있다 |
| 남은 결정 | 안 (a) · (b) · (c) 중 선택 — 법무 의견 필요 |

## 3. 용어 정리

| 용어 | 쉬운 뜻 | 어떻게 읽나 |
|---|---|---|
| 민감정보 | 사상 · 건강 · 유전 정보 등 법이 따로 정한 개인정보(제23조) | 장애 정도는 건강 정보로 본다 |
| 국외 이전 | 개인정보를 외국에 있는 사람 · 서버로 옮기는 것(제28조의8) | 외국 서버에 저장 · 위탁해도 해당 |
| DataSource | 앱이 DB 에 붙는 연결 묶음 | 데이터소스 |
| KMS | Key Management Service. 암호 키를 만들고 보관하는 관리형 서비스 | 케이엠에스 |
| envelope encryption | 데이터 키로 암호화하고, 데이터 키를 다시 KMS 키로 감싸는 방식 | 엔벨롭 암호화 |
| AAD | 암호문에 붙이는 "어느 행의 값인가" 표식. 다른 행으로 옮기면 풀리지 않는다 | 에이에이디 |
| 1PC · best-effort | DB 두 곳을 차례로 커밋. 중간에 실패하면 한쪽만 남을 수 있다 | 원피씨 |
| fail-closed | 확인할 수 없으면 거부하는 쪽으로 동작 | 페일 클로즈드 |
| region | 클라우드 데이터센터가 있는 지역 | 리전 |

## 4. 결론 (먼저)

- **추천: 안 (a) — 국내 소형 PostgreSQL 에 장애 정보 4개 표만 분리.**
  - 이유 1: 저장 위치가 국내로 분명해진다. "암호문만 외국에 있으면 이전인가" 같은 해석 문제가 남지 않는다.
  - 이유 2: 구현이 서비스 2개(`DisabilityProfileService` · `DisabilityEvidenceService`)와 설정에 모인다. 지표 계산은 이미 메모리에서 합친다.
  - 이유 3: 비용이 월 수만 원 수준이다(⚠️ 견적 확인 필요).
- 남는 쟁점: 앱 서버는 여전히 Singapore 에 있다. 조회 · 입력 때 평문이 Singapore 메모리를 지난다. 이것도 국외 이전으로 보는지는 **법무 확인 필요**. 그렇다고 보면 장애 정보 API 만 국내에서 도는 작은 서비스로 옮겨야 한다(안 (a+), 아래 6-4).
- 안 (b)(키만 국내 KMS)는 가장 싸고 빠르다. 그러나 법적 효과가 불확실하다. 법무가 "암호문만 국외 = 이전 아님" 이라고 확인하면 고를 수 있다.
- 안 (c)(사내 서버)는 인프라 비용이 가장 낮다. 그러나 가용성 · 보안 운영을 우리가 다 맡는다. 1인 운영에서는 위험이 크다.
- **최종 판단은 법무가 한다.** 결정 전에는 실제 장애 정보를 운영 DB 에 넣지 않는다(PROD_DEPLOYMENT_PLAN A-3 과 같은 조건).

## 5. 근거 — 세 안 비교

### 5-1. 한눈에 보기

| 항목 | (a) 국내 소형 PostgreSQL 분리 | (b) 암호문은 Singapore · 키만 국내 KMS | (c) 사내 서버에만 |
|---|---|---|---|
| 장애 정보 저장 위치 | 국내(서울 region 관리형 DB) | Singapore(암호문) · 키는 서울 | 사내(대전 오피스 서버) |
| 앱 처리 위치 | Singapore(평문이 메모리를 지남) | Singapore(평문이 메모리를 지남) | Singapore(평문이 메모리를 지남) |
| 월 비용(추정) | 약 USD 15~40 (AWS RDS 서울 db.t4g.micro 또는 NCP Cloud DB 최소형 + 백업) ⚠️ 견적 확인 | 약 USD 1~3 (KMS 키 1개 USD 1 + 요청 1만 건당 USD 0.03) ⚠️ 견적 확인 | 하드웨어 기존 · 전기 · 회선. 고정 IP · VPN 비용 별도 |
| 구현량(추정) | 중간: 5~8 인일. DataSource 2개 · 트랜잭션 경계 · 마이그레이션 위치 분리 · 시험 | 작음: 2~3 인일. PiiCipher 에 KMS 키 공급자 추가(envelope) | 중간~큼: (a) 와 같은 코드 + 사내망 공개(VPN · 방화벽) · 백업 · 감시 |
| 가용성 | 관리형 DB 수준(자동 백업 · 장애 조치 선택) | Singapore DB 그대로 + KMS 장애 때 복호화 불가 | 사내 전원 · 회선 · PC 꺼짐에 묶임(1호기 crash 이력 있음) |
| 장애 시 동작 | 국내 DB 가 안 되면 장애 정보 API 503 · 지표의 장애 항목 "판단 불가" | KMS 가 안 되면 복호화 불가 → 같은 동작 | 사내 서버가 꺼지면 같은 동작(빈도가 더 높음) |
| 국외 이전 판단(제28조의8) | 저장은 국내. 앱 메모리 경유는 ⚠️ 법무 확인 | **⚠️ 법무 확인 필요** — 암호문 저장도 이전으로 볼 수 있다 | 저장은 국내. 앱 메모리 경유는 ⚠️ 법무 확인 |
| 민감정보 안전조치(제23조 제2항 · 제29조) | 암호화 유지 + 국내 DB 접근 통제 | 암호화 유지 + 키 접근 통제 강화 | 암호화 유지 + 사내 물리 · 망 보안을 우리가 책임 |
| 운영 부담 | 낮음(관리형) | 가장 낮음 | 높음(패치 · 백업 · 감시 · 접속기록 직접) |
| 되돌리기 | 쉬움(표를 다시 합치면 됨) | 쉬움(환경변수 키로 다시 감싸기) | 중간 |

### 5-2. 법령 근거

| 조문 | 요지(쉬운 뜻) | 이 설계와의 관계 | 원문 URL | 확인 |
|---|---|---|---|---|
| 개인정보 보호법 제23조(민감정보의 처리 제한) | 건강 정보 등 민감정보는 별도 동의나 법령 근거가 있을 때만 처리. 처리할 때 분실 · 도난 · 유출이 없도록 안전성 확보 조치 | 장애 정도 = 건강 정보. 처리 근거(장애인고용촉진 및 직업재활법의 표준사업장 인증 · 별도 동의)는 법무가 정한다 | https://www.law.go.kr/법령/개인정보보호법/제23조 | ⚠️ 확인 필요(원문 대조 전) |
| 개인정보 보호법 제28조의8(개인정보의 국외 이전) | 국외 이전은 다섯 경우에만: ① 별도 동의 ② 법률 · 조약의 특별 규정 ③ 계약 이행을 위한 처리위탁 · 보관 + 처리방침 공개 또는 고지 ④ 이전받는 자의 인증 ⑤ 보호 수준 동등 인정 | Singapore 저장 · 처리가 이전이면 ①~⑤ 중 하나가 필요. 안 (a) · (c) 는 저장 이전을 없앤다 | https://www.law.go.kr/법령/개인정보보호법/제28조의8 | 2차 출처(casenote.kr, 2023-09-15 시행판 법률 제19234호)로 각 호 확인 · 2026-12-03. law.go.kr 최신판(2026-09-11 시행 법률 제21445호)과 대조 필요 ⚠️ |
| 개인정보 보호법 제29조(안전조치의무) | 개인정보가 분실 · 유출되지 않도록 기술적 · 관리적 · 물리적 조치 | 암호화(V0071) · 접근 통제(ADMIN · AUDITOR) · 감사 로그(VIEW_PII)는 이미 있음 | https://www.law.go.kr/법령/개인정보보호법/제29조 | ⚠️ 확인 필요 |

- law.go.kr 조문 페이지는 JavaScript 로 본문을 그린다. 자동 확인에서는 표제 · 시행일(2026-09-11, 법률 제21445호)만 읽혔다. 조문 문구는 사람이 원문을 열어 대조한다.
- 안 (b) 의 핵심 질문: "외국에 있는 것이 암호문뿐이고 키는 국내에만 있으면 국외 이전인가." 이 문서는 답하지 않는다. **법무 확인 필요.**
- 세 안 모두 앱이 Singapore 에서 평문을 잠깐 다룬다. 이것을 이전으로 보는지도 **법무 확인 필요.**

### 5-3. 안 (a) — 국내 소형 PostgreSQL 에 장애 정보 표만

구성:
- 국내 DB(서울 region): `hrq_pii` 스키마에 `disability_profile` · `disability_profile_event` · `disability_evidence` · `import_batch`(장애 정보 미리보기만).
- Singapore DB: 나머지 전부(`hrq.employee` · `hrq.wage_month` · 감사 로그 등).
- 앱: DataSource 2개. 기본 = Singapore, `hrqPii` = 국내. 연결은 TLS(`sslmode=verify-full`) + 국내 DB 방화벽에 Render 고정 출구 IP 만 허용.

트랜잭션 경계:

| 동작 | 쓰는 DB | 경계 |
|---|---|---|
| 장애 정보 등록 · 수정 · 종료 | 국내만(직원 존재 확인은 Singapore 읽기) | 국내 트랜잭션 하나. 직원 FK 는 DB 사이라 못 건다 → 앱이 확인 + 매일 대사(고아 행 찾기) |
| 감사 로그(VIEW_PII · CREATE · UPDATE) | Singapore(`core.audit_log`) | 지금은 업무와 같은 트랜잭션(fail-closed). 분리 뒤에는 **감사 먼저 커밋 → 국내 쓰기**. 국내 쓰기가 실패하면 "시도" 감사만 남는다(과잉 기록은 허용, 누락은 금지) |
| 표준사업장 지표 | 국내 읽기 + Singapore 읽기 | 지금도 `DisabilityProfileService.all()` 을 메모리에서 합친다. 그대로 쓴다 |
| CSV 장애 정보 확정 | 국내만 | 국내 트랜잭션 하나 |
| 키 회전 | 국내만 | 지금과 같음(`FOR UPDATE SKIP LOCKED`) |

장애 시 동작:
- 국내 DB 연결 실패 → 장애 정보 API 는 503(fail-closed). 다른 기능은 그대로 쓴다.
- 지표 화면 → 장애 항목(인원 · 비율 · 중증)을 "판단 불가" 로 보이고 경고 띠를 띄운다. 임금 항목은 계산한다.
- 기동 → 국내 DB 가 없어도 앱은 뜬다(지연 연결). 운영 health 에 `hrqPii` 상태를 따로 낸다.

### 5-4. 안 (b) — 암호문은 Singapore 그대로, 키만 국내 KMS

- `PiiCipher` 키를 환경변수 대신 KMS(예: AWS KMS 서울 `ap-northeast-2`)에서 받는다. envelope encryption: 행마다 데이터 키, 데이터 키는 KMS 키로 감싼다.
- 장점: 표 · 코드 변경이 가장 적다. 키가 국외로 나가지 않는다(KMS 밖으로 나오지 않음).
- 단점: 복호화 때마다(또는 데이터 키 캐시마다) KMS 를 부른다. Singapore ↔ 서울 지연이 붙는다. KMS 장애 = 장애 정보 전체 사용 불가.
- **법적 효과는 불확실하다.** 암호문 저장을 국외 이전으로 보면 이 안만으로는 해결되지 않는다 → 법무 확인 필요.

### 5-5. 안 (c) — 장애 정보는 사내 서버에만

- 사내(대전 오피스) PostgreSQL 에 (a) 와 같은 4개 표. 앱은 VPN(WireGuard 등) 또는 역방향 터널로 붙는다.
- 장점: 클라우드 비용이 없다. 데이터가 물리적으로 회사 안에 있다.
- 단점: 사내 PC · 회선이 꺼지면 장애 정보를 못 쓴다. 1호기는 2026-11-06 OOM crash 이력이 있다. 백업 · 패치 · 접속기록 보관을 모두 우리가 한다. 사내망을 외부(Render)에 여는 보안 위험이 생긴다.

## 6. 안 (a) 를 고르면 바꿀 곳

| # | 파일 · 위치 | 바꿀 내용 |
|---|---|---|
| 1 | `modules/hrq/.../adapter/out/persistence/HrqPiiDataSourceConfig.kt`(새 파일) | `atom.hrq.pii.datasource.*` 로 두 번째 DataSource · `JdbcTemplate`(`@Qualifier("hrqPiiJdbc")`) · `DataSourceTransactionManager`(`hrqPiiTx`) · 지연 연결 |
| 2 | `modules/hrq/src/main/resources/db/migration-pii/`(새 위치) | 국내 DB 전용 Flyway(별도 `Flyway` 빈, 이력 표 따로). 4개 표 DDL(직원 FK 없음) |
| 3 | 새 Singapore 마이그레이션(번호는 그때 배정) | 국내로 옮긴 뒤 4개 표 삭제. 옮기기 전 삭제하지 않도록 V0080 과 같은 안전장치(남은 행 있으면 RAISE) |
| 4 | `DisabilityProfileService` · `DisabilityEvidenceService` | `hrqPiiJdbc` 주입 · `@Transactional("hrqPiiTx")`. 직원 확인은 기본 `JdbcTemplate`(읽기) |
| 5 | `HrqImportService` | kind=DISABILITY 미리보기 · 확정은 국내 DB. WAGE 는 그대로 |
| 6 | `HrqInputController` · `StandardWorkplaceController` | 국내 DB 실패 → 503 문제 코드(새 코드 `HRQ-503-001`), 지표는 장애 항목 UNKNOWN |
| 7 | `common-audit` `AuditAspect` 사용 방식 | 장애 정보 쓰기는 "감사 먼저 커밋" 순서(서비스에서 `AuditLog.append` 를 별도 트랜잭션으로) |
| 8 | 옮기기 도구 `tools/hrq_pii_move.kt`(또는 batch runner) | Singapore → 국내 복사(암호문 그대로, AAD 가 행 식별자라 다시 암호화 불필요) → 건수 · 해시 대조 → 삭제 마이그레이션 |
| 9 | `render.yaml` · `deploy/render/` | `ATOM_HRQ_PII_DB_URL` · 사용자 · 비밀번호 · CA 인증서. Render 고정 출구 IP 를 국내 DB 방화벽에 등록 |
| 10 | 시험: `IntegrationTestBase`(공유 — 줄 추가만) · hrq 시험 | 두 번째 EmbeddedPg DB · 국내 DB 끊김 시험(503 · 지표 UNKNOWN) · 고아 행 대사 시험 |
| 11 | `docs/PROD_DEPLOYMENT_PLAN.md` A-3 | 처리방침의 국외 이전 항목에서 "장애 정보" 를 빼거나 "앱 처리만" 으로 고침(법무 판단 뒤) |
| 12 | 운영 감시 | health 에 `hrqPii` 추가 · 매일 대사(국내 장애 정보 행 ↔ Singapore 직원) |

6-4. 안 (a+)(법무가 앱 메모리 경유도 이전으로 보면): 위 1~12 + 장애 정보 API(`/api/v1/hrq/employees/*/disability*` · `/hrq/disability*` · 지표의 장애 집계)를 국내에서 도는 작은 서비스로 옮긴다. Singapore 앱은 집계 숫자만 받는다. 구현량은 (a) 의 약 2배로 본다(⚠️ 추정).

## 7. 열린 항목 (사람 결정)

| # | 무엇 | 누가 |
|---|---|---|
| 1 | 장애 정보 처리 근거(제23조: 법령 근거 · 별도 동의) | 법무 |
| 2 | 암호문만 국외 저장 = 국외 이전인가(안 (b) 의 성립 여부) | 법무 |
| 3 | 앱 메모리 경유 = 국외 이전인가(안 (a+) 필요 여부) | 법무 |
| 4 | 국내 DB 공급자 · 견적(AWS 서울 · NCP · KT Cloud) | 경영지원 |
| 5 | 법령 원문 대조(제23조 · 제28조의8 · 제29조, 2026-09-11 시행판) | 사람(법무) |

1~3 번은 법무 질의서 초안으로 묶었다: `docs/LEGAL_QUERY_PII_OVERSEAS.md`(2026-12-04, 발송은 사람).

## 한 줄 요약

장애 정보 4개 표만 서울 region 소형 PostgreSQL 로 옮기는 안 (a) 를 추천한다. 앱이 Singapore 에서 평문을 다루는 문제와 안 (b) 의 성립 여부는 법무가 최종 판단한다.
