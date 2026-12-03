# 운영 배포 구성안 (묶음 F, 2026-12-03 · 결정 안 A 2026-12-03)

## 배경
- 지금 Render 에 올린 판은 **데모**다. 내장 PostgreSQL · 합성 시드 · basic auth · `local-noauth`(헤더 인증)로 돈다.
- 운영 서버는 `deploy/prod/run-erp.sh` 로만 띄운다. 이 기동기는 Spring 프로필을 `prod` 로 고정한다.
- `prod` 프로필에서는 운영 가드가 켜진다. 조건을 못 맞추면 서버가 뜨지 않는다.
  - CMN-04: 헤더 인증 금지. 운영 배포 표식이 있으면 `prod` 프로필 필수.
  - CMN-06: Keycloak OIDC. 허용 audience 목록 필수.
  - CMN-07: 증거 · 발행본은 S3 호환 Object Lock(COMPLIANCE) 저장소만.
  - CMN-13: DB 비밀번호 필수. 개발 기본값 금지.
- 그래서 운영에는 서비스 4개가 더 필요하다: 외부 PostgreSQL · Keycloak · S3 Object Lock 저장소 · Gotenberg(PDF 변환).
- 이 문서는 그 4개를 어디에 둘지 고르는 선택지를 정리한다.
- 전제: 데이터에 개인정보(직원 정보 · 현장 사진)가 있다. 증거 · 보고서는 5년 이상 보관한다.

## 현황
| 항목 | 상태 |
|---|---|
| 운영 가드(CMN-04 · 06 · 07 · 13, FCD-01, AIP-06, EQP-03 · SAL-08) | Kotlin 판에 모두 있다. Java 판(b456945)과 파일 단위로 같다. 시험 `ProdProfileGuardsTest` 8개로 다시 확인 |
| 기동 전 점검 `deploy/prod/preflight.sh` | 새로 만듦. 가짜 psql · curl 로 시험 7개(`ProdPreflightScriptTest`) |
| Render 운영판 초안 `deploy/render/render.prod.yaml` · `Dockerfile.prod` · `start.prod.sh` | 새로 만듦. **적용 · 빌드 안 함**. 시험 3개(`RenderProdBlueprintTest`) |
| 환경 양식 `deploy/prod/erp.env.example` | `ATOM_FCD_TOKEN_HMAC_V1` 이 빠져 있었다. 추가함(아래 "빈 곳" 1) |
| **운영 기동 차단 요인** | ~~있다. HRQ 스텁 2개가 `prod` 에서 기동을 거부한다.~~ → 2026-12-03 해소: 실제 HRQ 어댑터 2개(아래 "빈 곳" 2). 대신 민감정보 키 `ATOM_PII_KEY_V1` 이 새 필수 값 |
| 어느 구성안으로 갈지 | **결정: 안 A (Render + 외부 S3)** — 사용자 선택 2026-12-03. 남은 일은 아래 "결정: A Render + 외부 S3" 체크리스트 |

## 용어 정리
| 용어 | 쉬운 뜻 | 어떻게 읽나 |
|---|---|---|
| prod 프로필 | Spring 의 운영 설정 묶음. 켜지면 운영 가드가 돈다 | 프로드 프로필 |
| ProductionGuards | 운영 설정이 틀리면 서버 기동을 멈추는 코드 | 프로덕션 가드 |
| Object Lock (COMPLIANCE) | 정해진 날까지 객체를 지우거나 덮어쓸 수 없게 하는 S3 기능. COMPLIANCE 는 관리자도 못 푼다 | 오브젝트 락 컴플라이언스 |
| retention | Object Lock 보존 기간. 이 앱 기본값은 3650일(10년) | 리텐션 |
| OIDC | 표준 로그인 프로토콜. 여기서는 Keycloak 이 토큰을 발급한다 | 오아이디씨 |
| issuer | 토큰을 발급한 곳의 주소. 서버는 이 주소가 맞는 토큰만 받는다 | 이슈어 |
| audience | 토큰을 쓸 수 있는 대상. 이 서버는 `atom-erp-api` 가 있어야 받는다 | 오디언스 |
| PostGIS · pg_trgm · btree_gist · ltree | PostgreSQL 확장. 좌표 · 유사 문자열 검색 · 기간 겹침 금지 · 트리 경로 | 포스트지스 · 피지트라이그램 · 비트리지스트 · 엘트리 |
| Flyway | DB 스키마 버전 관리 도구. 기동 때 새 마이그레이션을 적용한다 | 플라이웨이 |
| preflight | 운영 기동 전에 설정 · 외부 서비스를 미리 점검하는 스크립트 | 프리플라이트 |
| PITR | point-in-time recovery. 정해진 기간 안의 어느 시각으로든 DB 를 되돌림 | 피아이티알 |
| Render Blueprint | Render 서비스 구성을 적은 YAML 파일 | 렌더 블루프린트 |
| private service (pserv) | 인터넷에서 안 보이고 내부망에서만 부르는 Render 서비스 | 프라이빗 서비스 |
| 국외 이전 | 개인정보를 국외에 저장 · 처리하는 것. 개인정보 보호법 제28조의8 | 국외 이전 |
| CSAP | 한국 공공 클라우드 보안인증 | 씨에스에이피 |

## 결론
0. **결정(2026-12-03): 안 A(Render + 외부 S3).** 사용자가 골랐다. 아래 1 ~ 3 은 결정 전 비교 기록이다. 그대로 둔다.
   안 A 의 남은 일은 다음 절 체크리스트(A-1 ~ A-8)다. 체크리스트가 끝나기 전에는 실제 개인정보를 넣지 않는다.
1. **(결정 전) 추천: 안 B(국내 리전).** ERP 서버 · DB · Keycloak 은 국내 리전에 둔다. 증거 저장소는 **AWS S3 서울 Object Lock** 을 쓴다.
   - 이유 1: 개인정보가 국외로 나가지 않는다. 처리방침에 국외 이전을 적을 일이 없다.
   - 이유 2: NCP 한국 리전 Object Lock 은 보존 기간이 최대 365일이다. 5년 COMPLIANCE 요구를 못 맞춘다(2026-12-03 문서 기준).
   - 이유 3: AWS S3 서울은 COMPLIANCE 모드를 문서로 지원한다. 저장비는 $0.025/GB-월이다. 사진 500 GB 면 약 $12.5/월이다.
   - 서버 · DB 는 NCP 또는 AWS 서울 중 고른다. 둘 다 4개 확장을 지원한다(NCP PostGIS 는 Rocky Linux + PG 14 이상).
2. **안 A(Render + 외부 S3)** 는 가장 빨리 띄울 수 있다. 월 약 $150~$195 다. 단 Render 에 한국 리전이 없다. DB 가 싱가포르에 있다 → 국외 이전 공개가 필요하다.
3. **안 C(사내 서버)** 는 "사진이 밖으로 안 나간다" 는 설계 원칙에 가장 맞다. 단 장비 · 운영 인력 비용을 아직 모른다(확인 필요). Object Lock 저장소로 쓰던 MinIO 커뮤니티판은 2026-04-25 저장소가 보관(archived) 처리됐다. 다른 제품을 골라야 한다.
4. **어느 안이든 먼저 풀어야 할 것 3가지** (사람 결정 · 다른 묶음):
   - HRQ 실제 어댑터 2개(EQP 조종자 자격 · SAL 투입 가능성). 지금은 스텁뿐이라 `prod` 기동이 거부된다.
   - Gotenberg(HWP 변환 확장 H2Orestart 포함) 이미지. 없으면 보고서 PDF 가 스텁(합성 PDF)이다.
   - CST 더존 전표 어댑터. 지금은 스텁(`StubDouzoneVoucherAdapter`)만 있고 운영 가드가 없다.
5. 기동 순서: `preflight.sh` 통과 → `run-erp.sh`. preflight 가 하나라도 FAIL 이면 띄우지 않는다.

## 결정: A Render + 외부 S3 (사용자 선택 2026-12-03)

- 고른 안: **안 A** — ERP · Keycloak · Gotenberg 는 Render(Singapore), DB 는 Render Postgres(Singapore), 증거 저장소는 외부 S3 Object Lock.
- 고른 이유(결정 전 비교 근거): 가장 빨리 띄운다. Blueprint 초안 `deploy/render/render.prod.yaml` 이 이미 있다. 월 약 $148~$194.
- 그래서 생기는 일: 서버 · DB 가 국외(싱가포르)에 있다. 개인정보 국외 이전 공개 · 법무 확인이 먼저다.
- 바꾼 파일: `deploy/render/render.prod.yaml` 머리말 · `[A]` · `[A-확인]` · `[B·C 참고]` 주석(값은 그대로. B · C 메모도 지우지 않았다).

### A 남은 일 체크리스트

| 번호 | 할 일 | 확인할 것 | 누가 | 상태 |
|---|---|---|---|---|
| A-1 | 외부 S3 업체 선택 | AWS S3 서울(ap-northeast-2)이 1순위. ① Object Lock **COMPLIANCE** 모드 · 보존 1825일(5년) 이상 설정이 되는지 실제 버킷으로 확인(문서상 지원 — 출처 표 "AWS S3 Object Lock") ② versioning 필수 ③ 버킷 3개는 만들 때 Object Lock 을 켠다(나중에 못 켬) ④ preflight 5묶음 `?object-lock` 응답이 Enabled. 대안 Backblaze B2 는 미국 · EU 저장 → A-3 국외 이전 범위가 늘어난다 | 사람(계약 · 비용) + 운영 | ☐ |
| A-2 | 버킷 · 접근 키 | WORM 3 + 일반 3 버킷, 최소 권한 IAM 키(PutObject · GetObject · PutObjectRetention · GetObjectLockConfiguration), 키는 Render 화면에 `sync: false` 로만 | 운영 | ☐ |
| A-3 | 국외 이전 개인정보 처리방침 공개 | Render DB · 서버가 Singapore. 처리방침에 이전 국가 · 이전 항목(직원 정보 · 현장 사진 메타 · 접속기록 · 장애 정보 V0069) · 이전 시기 · 방법 · 받는 자(Render) · 목적 · 보유 기간 · 거부 방법을 적는다(개인정보 보호법 제28조의8 — 2차 출처, 원문 대조 필요) | 사람(법무 · 경영지원) | ☐ |
| A-4 | 법무 확인 필요 항목 | ① 제28조의8 에서 "처리방침 공개" 로 동의를 갈음할 수 있는 조건인지 ② 민감정보(장애 정보 `hrq.disability_profile`, V0069)를 국외 DB 에 두어도 되는지 — 안 되면 그 표만 국내에 둘 방안 필요 ③ 접속기록 보관 1년 · 조건부 2년(안전성 확보조치 기준 제8조①) ④ Render · AWS 를 처리 위탁 수탁자로 계약 문서화 ⑤ 공공 고객 계약이 CSAP · 국내 저장을 요구하는지 | 사람(법무) | ☐ |
| A-5 | `render.prod.yaml` plan 이름 새 ID 확인 | 지금 표기 `standard`(web · pserv) · `basic-1gb` · `basic-256mb`(Postgres). 가격표(2026-12-03)는 `1c-2g` 같은 새 ID 를 쓴다. Render Blueprint 문서로 맞는 ID 를 확인해 바꾸고 `RenderProdBlueprintTest` 를 다시 돌린다 | 운영 | ☐ |
| A-6 | Flutter web 빌드 인자 | Render 가 환경변수(`ERP_OIDC_AUTHORITY`)를 Docker build arg 로 넘기는지 확인. 안 넘기면 `Dockerfile.prod` 기본값 규칙을 정한다 | 운영 | ☐ |
| A-7 | Gotenberg 이미지 | H2Orestart(HWP) 확장이 든 이미지를 만들어 `atom-gotenberg` 의 `image.url` 을 바꾼다(세 안 공통) | 개발 | ☐ |
| A-8 | 기동 차단 · 보관 | ① HRQ 실제 어댑터 2개(없으면 `prod` 기동 거부 — 세 안 공통) ② Render PITR 은 7일 → 월 1회 `pg_dump` 를 Object Lock 버킷에 5년 보관 — **스크립트 있음(2026-12-03)**: `deploy/prod/backup/pg-dump-monthly.sh`(custom 덤프 → age 암호화 → COMPLIANCE 업로드 → 매니페스트) · `restore-test.sh`(분기 복원 시험: sha256 · Flyway · `core.audit_verify_chain()`) · 대역 시험 `ProdDbBackupScriptTest` · Render cron 초안은 `render.prod.yaml` 끝 주석. **실물 확인 대기**: 보관 버킷(Object Lock) · 쓰기 전용 키 · age 키 쌍(개인키 오프라인) · 백업 이미지 · 첫 실행 · 첫 분기 복원 시험(절차 `deploy/prod/backup/README.md`) ③ Workspace Pro($25/월, PITR 7일) 가입 ④ Keycloak 도메인(`KC_HOSTNAME` = `KEYCLOAK_URL`) | 개발 + 사람(비용) | ◐ ② 스크립트 있음 · 실물 확인 대기 |

- 순서: A-3 · A-4(법무) 와 A-1 · A-2(저장소)를 먼저 한다. A-5 · A-6 은 첫 배포 직전. A-8 ①이 없으면 어느 단계에서도 기동하지 않는다.
- 끝 조건: 체크리스트 8개 ☑ → Render Blueprints 에서 `deploy/render/render.prod.yaml` 적용 → `preflight.sh` 5묶음 PASS → `run-erp.sh`.

## 구성안 비교

### 안 A — Render web + Render PostgreSQL + 외부 S3 + Keycloak 별도 서비스
```
 사용자(브라우저 · Android)
   │ https
   ├──► [Render web] atom-erp (Docker, prod, 2 GB) ──► [Render Postgres 16] atom-erp-db (내부망만)
   │          │  └─► [Render pserv] atom-gotenberg (PDF 변환, 내부망)
   │          └──── https(SigV4) ───► [AWS S3 서울 또는 Backblaze B2] Object Lock 버킷 3 + 일반 버킷 3
   └──► [Render web] atom-keycloak (2 GB) ──► [Render Postgres] atom-keycloak-db
 리전: Render = Singapore (한국 리전 없음)
```
| 서비스 | 단가(출처 · 2026-12-03) | 월 비용 |
|---|---|---|
| ERP web 2 GB | $25/월 ([render.com/pricing](https://render.com/pricing)) | $25 |
| Keycloak web 2 GB(공식 sizing 1250 MB) | $25/월 | $25 |
| Gotenberg pserv 2 GB | $25/월(web 과 같은 가격) | $25 |
| ERP Postgres 1~4 GB | $19~$55/월 + storage $0.30/GB-월 × 20 GB | $25~$61 |
| Keycloak Postgres 1 GB | $19/월(더 작은 plan 은 확인 필요) | $19 |
| Workspace Pro(PITR 7일) | $25/월 ([render.com/docs/postgresql-backups](https://render.com/docs/postgresql-backups)) | $25 |
| 증거 저장소 500 GB(가정) | AWS S3 서울 $0.025/GB-월 · B2 $6.95/TB-월 | $3.5~$12.5 |
| **합계** | | **약 $148~$194/월** (트래픽 · 세금 제외) |

- 장점: Blueprint 하나로 띄운다. TLS · 배포 · DB 백업을 Render 가 맡는다. 초안 `deploy/render/render.prod.yaml` 이 이미 있다.
- 단점: 개인정보 국외 이전(싱가포르, B2 를 쓰면 미국 · EU 도). Render PITR 은 7일뿐이다. 5년 보관은 자체 덤프가 필요하다.

### 안 B — 국내 리전(NCP 또는 AWS 서울) + AWS S3 서울 Object Lock (추천)
```
 사용자 ──https──► [LB] ──► [VM 1] atom-erp (prod, run-erp.sh, systemd)
                              │  └─► [VM 2] Keycloak + Gotenberg(내부망)
                              ├──► [관리형 PostgreSQL 16] erp DB + keycloak DB (사설망)
                              └── https(SigV4) ──► [AWS S3 서울] Object Lock 버킷 3 + 일반 버킷 3
 리전: 모두 한국
```
| 서비스 | 단가(출처 · 2026-12-03) | 월 비용 |
|---|---|---|
| NCP Server 2 vCPU / 8 GB × 2 | 82,240원/월 ([ncloud 가격 JSON](https://www.ncloud.com/api/fees/price/KR/KRW), VAT 별도) | 164,480원 |
| NCP Cloud DB for PostgreSQL 2 vCPU / 8 GB | 250원/h ≈ 182,500원/월. HA(서버 2대)는 2배일 수 있음 — 확인 필요 | 182,500~365,000원 |
| (대안) AWS RDS db.t4g.medium 서울 | $0.102/h ≈ $74/월, Multi-AZ $0.203/h, gp3 $0.131/GB-월 ([AWS Price List](https://pricing.us-east-1.amazonaws.com/offers/v1.0/aws/AmazonRDS/current/ap-northeast-2/index.json)) | $74~$148 |
| AWS S3 서울 500 GB(가정) | $0.025/GB-월, PUT $0.0045/1,000건, 인터넷 전송 $0.126/GB ([AWS Price List](https://pricing.us-east-1.amazonaws.com/offers/v1.0/aws/AmazonS3/current/ap-northeast-2/index.json)) | 약 $12.5 |
| 디스크 · LB · 공인 IP · 백업 | 확인 필요 | 확인 필요 |
| **합계(NCP 서버 · DB + S3 서울)** | | **약 347,000~530,000원 + $12.5/월** (디스크 · LB 제외) |

- 장점: 개인정보가 국내에 남는다. NCP 는 CSAP(IaaS · SaaS) 인증을 받았다([gov-ncloud.com](https://www.gov-ncloud.com/intro/securityComplianceSupport/public), 등급 확인 필요). 공공 고객에도 맞는다.
- 단점: 서버 패치 · TLS · 배포를 우리가 한다. 클라우드 두 곳(NCP + AWS)을 쓴다. AWS 서울로 모두 옮기면 한 곳이 되지만 EC2 가격은 확인 필요.
- NCP Object Storage 를 쓰지 않는 이유: 한국 리전 Object Lock 은 보존 기간 0~365일이고, COMPLIANCE/GOVERNANCE 선택은 일본 리전만 된다([NCP 문서](https://guide.ncloud-docs.com/docs/objectstorage-use-bucket)). `x-amz-object-lock-mode` 헤더 지원도 문서에 없다(확인 필요).

### 안 C — 사내 서버(온프레미스)
```
 사내망 사용자 ─┐
 외부(VPN/역프록시) ─┴─► [역프록시 TLS] ──► [서버 1] atom-erp + Keycloak + Gotenberg
                                              ├──► [서버 1 또는 2] PostgreSQL 16 + PostGIS
                                              └──► [저장 서버] S3 호환 Object Lock 소프트웨어 + 별도 백업 매체
```
| 항목 | 비용 |
|---|---|
| 서버 · 디스크 · UPS · 전기 · 회선 | 확인 필요(견적 없음) |
| Object Lock 소프트웨어 | MinIO 커뮤니티판: 2026-04-25 archived, 소스 배포만([github.com/minio/minio](https://github.com/minio/minio)). MinIO AIStor 는 COMPLIANCE 지원([docs.min.io](https://docs.min.io/enterprise/aistor-object-store/administration/object-locking-and-immutability/)), 라이선스 비용 확인 필요. 다른 제품(Ceph RGW 등)도 확인 필요 |
| 운영 인력(패치 · 백업 · 장애 대응) | 확인 필요 |

- 장점: 현장 사진 · 개인정보가 회사 밖으로 나가지 않는다(Notion 설계 원칙).
- 단점: 첫 비용 · 운영 부담이 가장 크다. 외부(현장 Android)에서 접속하려면 VPN 또는 공개 역프록시가 필요하다. 재해 대비 원격 백업을 따로 둬야 한다.

## 보안 · 보관 (세 안 공통)
| 주제 | 요구 | 이 시스템에서 하는 것 | 남은 일 |
|---|---|---|---|
| 개인정보 위치 | 국외에 두면 처리방침 공개 등(개인정보 보호법 제28조의8, 2026-09-11 시행판) | 안 B · C 는 국내 | 안 A 면 처리방침에 국외 이전(싱가포르 등) 공개 — 법무 확인 |
| 접속기록 | 1년 이상, 5만 명 이상 · 민감정보 · 고유식별정보면 2년 이상(안전성 확보조치 기준 제8조①) | 감사 로그는 DB(common-audit) · AIP 감사 파티션 | DB 백업 보관을 2년 이상으로. 원문 대조 필요(조사는 2차 출처) |
| 증거 · 보고서 5년 | 지우거나 바꿀 수 없어야 함 | Object Lock COMPLIANCE, 기본 3650일. preflight 는 1825일 미만이면 FAIL | 버킷 3개는 Object Lock 을 켜고 새로 만든다(나중에 못 켬) |
| DB 백업 | 장애 복구 + 장기 보관 | 관리형 PITR(Render 7일 · RDS · NCP 설정값) | 월 1회 `pg_dump` 를 Object Lock 버킷에 5년 — 스크립트 있음 · 실물 확인 대기(`deploy/prod/backup/`, A-8 ②) |
| 비밀값 | 저장소 · 이미지에 없음 | `sync: false` · 환경 파일 600 · S3 키는 환경변수만(CMN-07) · preflight 는 값을 출력하지 않음 | 비밀 보관소(Vault 등) 도입 여부 — 사람 결정 |
| 전송 구간 | TLS | preflight 가 Keycloak · S3 주소 https 를 요구 | DB 연결 TLS(sslmode) 는 JDBC URL 에 아직 없음 — 내부망 전제 |

## 근거

### prod 점검 자동화 — `deploy/prod/preflight.sh`
- 사용: `ATOM_ENV_FILE=/etc/atom-erp/erp.env deploy/prod/preflight.sh` (전체) · `--offline` (환경변수 · 배포본만).
- 점검 5묶음. 하나라도 FAIL 이면 exit 1.

| 묶음 | 점검 | FAIL 조건 |
|---|---|---|
| 1 환경변수 | 필수 13개(`REQUIRED_VARS`) · 금지값 · 길이 | 빈 값, DB 개발 비밀번호, HMAC 키 개발 키 · 32바이트 미만, 워커 비밀 32바이트 미만, `ATOM_SECURITY_ENABLED=false`, `ATOM_EVIDENCE_STORE≠s3`, 로컬 저장소 재정의, Keycloak · S3 주소가 https 아님, 보존 기간 1825일 미만, Gotenberg 없음 |
| 2 DB 확장 | `pg_available_extensions` · trusted · CREATE 권한 · superuser | ltree · pg_trgm · btree_gist(+ postgis 프로필이면 postgis)를 쓸 수 없거나 만들 권한 없음, PG 13 미만 |
| 3 마이그레이션 | `core.flyway_schema_history` 와 배포본 jar 의 `db/migration*` | 실패 행, DB 가 배포본보다 새로움, postgis 설치 결정과 `SPRING_PROFILES_INCLUDE` 불일치 |
| 4 Keycloak | realm 2개 discovery | issuer ≠ `KEYCLOAK_URL/realms/<realm>`, jwks_uri 없음, HTTP 200 아님 |
| 5 S3 | 버킷 6개 HEAD, WORM 버킷 3개 `?object-lock` | 버킷 없음, `ObjectLockEnabled` 가 Enabled 아님 |

- 비밀값: DB 비밀번호는 `PGPASSWORD` 환경변수로만, S3 키는 curl 설정을 stdin(`-K -`)으로만 넘긴다. 시험이 출력 · 명령줄에 비밀값이 없는지 본다.
- 대역: `ATOM_PREFLIGHT_PSQL` · `ATOM_PREFLIGHT_CURL` 로 가짜 실행 파일을 준다. 실제 외부 서비스는 시험에서 부르지 않는다.
- 아직 실물로 돌려 보지 않은 것: 실제 S3 의 `?object-lock=` SigV4 서명(curl `--aws-sigv4`, 7.75+). 첫 운영 점검 때 확인한다.

### 운영 가드 점검 — Kotlin 전환 뒤 빠진 것
- Java 판(b456945)과 Kotlin 판에서 운영 가드가 있는 파일 14개가 같다(기동 거부 문구 · `ProductionGuards` 사용처 비교).
- 기존 시험 `ProductionGuardsAndAudienceTest` · `EvidenceProdGuardTest` · `CardServiceKeyGuardTest` · `DeployLauncherPolicyTest` 는 그대로 있다.
- 새 시험 `ProdProfileGuardsTest`(8개): 자동 구성 등록 · 가드 빈이 4가지를 모두 검사 · CMN-07 다섯 경우 · HRQ 스텁 · 키 길이 · 환경변수 이름 연결 · `prod` + `SPRING_PROFILES_INCLUDE=postgis` 프로필 해석.

**빈 곳 (찾은 것)**
1. `erp.env.example` 에 `ATOM_FCD_TOKEN_HMAC_V1` 이 없었다. 운영(OIDC) 모드는 이 키가 없으면 기동이 실패한다. 양식대로 채우면 서버가 뜨지 않았다. → 추가하고, preflight 필수 목록과 양식이 같은지 시험으로 묶었다.
2. HRQ 스텁 2개(`StubPilotQualificationAdapter` · `StubAssignmentFeasibilityAdapter`)는 `@Component` 이고 `prod` 에서 기동을 거부한다. 실제 어댑터가 없다. → **지금 코드로는 `prod` 기동이 불가능하다.** Java 판도 같았다. 업무 모듈 일이라 손대지 않았다.
   - 2026-12-03 해소(묶음 J): 판정은 HRQ 가 `hrq::api`(`PilotQualificationQuery` · `AssignmentFeasibilityQuery`)로 한다. EQP · SAL 은 얇은 어댑터(`HrqPilotQualificationAdapter` · `HrqAssignmentFeasibilityAdapter`)로 부른다.
   - 스텁은 `atom.hrq.ports=stub` 일 때만 만들어진다(기본 `hrq`). 스텁의 `prod` 기동 거부는 그대로다. 시험 `ProdProfileGuardsTest#hrqRealAdaptersAllowProd`.
   - 새 필수 환경변수 `ATOM_PII_KEY_V1`(장애 정도 암호화, base64 32바이트). 없으면 `prod` 기동 거부. preflight · `erp.env.example` 에 추가.
3. Gotenberg 가 없으면 스텁 PDF 변환기를 쓴다. 로그에 "운영 금지" 경고만 남고 기동은 된다. → 서버 가드는 없다(rpt 모듈 범위). preflight 에서 FAIL 로 막는다.
4. `StubDouzoneVoucherAdapter` 는 항상 등록된다. 운영 가드가 없다. → 보고만 한다(cst 모듈 범위).
5. `KEYCLOAK_URL` 이 없으면 issuer 가 `http://localhost:8180` 으로 정해진다. 서버는 기동하고 모든 토큰을 401 로 거절한다(안전한 쪽 실패). → preflight 가 https · 루프백 금지로 막는다.
6. PostGIS 는 `prod` 프로필만으로는 켜지지 않는다. `SPRING_PROFILES_INCLUDE=postgis` 로 켠다(`run-erp.sh` 는 명령줄 프로필 인자만 막는다). 시험으로 확인했다. 설치 뒤 바꾸면 Flyway validate 가 실패한다.

### 조사 출처 (모두 2026-12-03 읽음, 표시가 없으면 공식 페이지)
| 항목 | 값 | 출처 |
|---|---|---|
| Render 리전 | Oregon · Ohio · Virginia · Frankfurt · Singapore | [render.com/docs/regions](https://render.com/docs/regions) |
| Render 서비스 가격 | 512 MB $7 · 2 GB $25 · 4 GB $85 /월 | [render.com/pricing](https://render.com/pricing) |
| Render Postgres 가격 | 1 GB $19 · 2 GB $40 · 4 GB $55 · 8 GB $100 /월, storage $0.30/GB-월 | [render.com/pricing](https://render.com/pricing) |
| Render Postgres 확장 | postgis · pg_trgm · btree_gist · ltree 지원(PG 13+) | [render.com/docs/postgresql-extensions](https://render.com/docs/postgresql-extensions) |
| Render PITR | Hobby 3일 · Pro 이상 7일 | [render.com/docs/postgresql-backups](https://render.com/docs/postgresql-backups) |
| Backblaze B2 | $6.95/TB-월, Object Lock COMPLIANCE 지원 | [가격](https://www.backblaze.com/cloud-storage/pricing) · [문서](https://www.backblaze.com/docs/cloud-storage-object-lock) |
| AWS S3 Object Lock | COMPLIANCE 는 root 도 삭제 불가, versioning 필요 | [docs.aws.amazon.com](https://docs.aws.amazon.com/AmazonS3/latest/userguide/object-lock.html) |
| AWS RDS 확장 | PG16 · 17 에서 4개 모두 지원 | [RDS 확장 목록](https://docs.aws.amazon.com/AmazonRDS/latest/PostgreSQLReleaseNotes/postgresql-extensions.html) |
| NCP Object Storage | 28원/GB-월, 한국 리전 Object Lock 0~365일 | [가격 JSON](https://www.ncloud.com/api/fees/price/KR/KRW) · [문서](https://guide.ncloud-docs.com/docs/objectstorage-use-bucket) |
| NCP Cloud DB PostGIS | Rocky Linux + PG 14 이상 지원 | [NCP 문서](https://guide.ncloud-docs.com/docs/clouddbforpostgresql-postgresqlextension) |
| Keycloak sizing | pod 기본 1250 MB | [keycloak.org](https://www.keycloak.org/high-availability/multi-cluster/concepts-memory-and-cpu-sizing) |
| 관리형 Keycloak(Cloud-IAM) | Starter 225€/월부터 · 서울 리전 확인 필요 | [cloud-iam.com/pricing](https://www.cloud-iam.com/pricing) |
| 접속기록 보관 | 1년, 조건부 2년(제8조①) — 2차 출처, 원문 대조 필요 | [law.go.kr](https://www.law.go.kr) · [itwiki](https://itwiki.kr/w/개인정보의_안전성_확보조치_기준_제8조) |
| 국외 이전 | 제28조의8 — 2차 출처, 원문 대조 필요 | [law.go.kr](https://www.law.go.kr) · [itwiki](https://itwiki.kr/w/개인정보_보호법_제28조의8) |

- 월 환산은 시간 단가 × 730시간으로 계산했다. 환율은 적용하지 않았다(USD · KRW 따로 적음).
- 사진 500 GB 는 가정이다. 실제 양을 알면 저장비만 다시 곱한다.

## 남은 일 · 사람 결정
- ~~구성안 선택(A · B · C)~~ → **안 A 결정(2026-12-03)**. 국외 이전 공개 · 법무 확인은 체크리스트 A-3 · A-4.
- HRQ 실제 어댑터 2개 — 없으면 어느 안도 기동하지 않는다.
- PostGIS 사용 여부(첫 설치 때 한 번, 이후 변경 금지).
- Gotenberg + H2Orestart 이미지, 더존 전표 실제 어댑터.
- `render.prod.yaml` plan 이름(가격표가 새 ID 를 쓴다)과 Render 가 환경변수를 Docker build arg 로 넘기는지 확인 → 체크리스트 A-5 · A-6.
- 월 1회 DB 덤프 5년 보관 스크립트.

## 한 줄 요약
운영은 안 A(Render + 외부 S3 Object Lock)로 정했고(2026-12-03, 결정 전 추천은 안 B), 국외 이전 공개 · 법무 확인 · S3 업체 선택이 먼저이며, 어느 안이든 HRQ 실제 어댑터가 생겨야 `prod` 로 뜨며, 기동 전에는 `preflight.sh` 가 환경변수 · DB 확장 · 마이그레이션 · Keycloak · Object Lock 을 막아 선다.
