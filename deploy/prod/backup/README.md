# 운영 DB 덤프 5년 보관 · 복원 시험 (체크리스트 A-8 ②, 2026-12-03)

## 배경
- 운영안 A 는 Render Postgres 를 쓴다. Render 의 PITR(point-in-time recovery)은 7일까지만 되돌린다.
- 회계 · 감사 기록은 5년 넘게 보관해야 한다. 7일 PITR 만으로는 이 기간을 지킬 수 없다.
- 그래서 한 달에 한 번 DB 전체를 `pg_dump` 로 떠서, 지울 수 없는 저장소(S3 Object Lock COMPLIANCE)에 5년 둔다.
- 전제: 실제 DB · S3 · 키는 아직 없다. 스크립트는 대역(가짜 도구)으로만 시험했다. 실물 확인은 사람이 한다.

## 현황
- 끝난 것
  - `pg-dump-monthly.sh`: 덤프 → 암호화 → Object Lock 업로드 → 매니페스트. 대역 시험 통과.
  - `restore-test.sh`: 내려받기 → 해시 확인 → 복호화 → 임시 DB 복원 → 확인 → 보고서. 대역 시험 통과.
  - `backup.env.example`: 환경변수 양식(비밀값 빈칸).
  - Render cron job 정의 초안: `deploy/render/render.prod.yaml` 끝의 **주석** 블록. 적용하지 않았다.
- 남은 것(사람)
  - 보관 버킷을 Object Lock 을 켜고 새로 만든다(나중에는 켤 수 없다). 기본 보존 COMPLIANCE 5년.
  - 쓰기 전용 S3 키 · 읽기 전용 복원 키를 만든다.
  - age 키 쌍을 만들고 개인키를 오프라인에 둔다(아래 "키 보관").
  - 첫 실제 실행 → 첫 분기 복원 시험 → 결과를 체크리스트 A-8 에 적는다.

## 용어 정리
| 용어 | 쉬운 뜻 | 어떻게 읽나 |
|---|---|---|
| pg_dump (custom 형식, `-Fc`) | DB 전체를 파일 1개로 떠내는 PostgreSQL 도구. custom 형식은 압축되고 `pg_restore` 로 골라 복원할 수 있다 | 피지 덤프 |
| PITR | 지난 7일 안의 아무 시각으로 DB 를 되돌리는 Render 기능 | 피아이티알 |
| Object Lock COMPLIANCE | 보존 기간이 끝날 때까지 누구도(관리자 포함) 객체를 지우거나 덮어쓸 수 없는 S3 설정 | 오브젝트 락 컴플라이언스 |
| retain-until | 객체마다 정하는 보존 종료 시각 | 리테인 언틸 |
| age | 공개키로 파일을 암호화하는 도구. 공개키(`age1…`)로 잠그고 개인키(`AGE-SECRET-KEY-…`)로만 연다 | 에이지 |
| manifest | 덤프 1개의 설명 파일(JSON). sha256 · 크기 · 시각 · DB 버전 · Flyway 버전 | 매니페스트 |
| sha256 | 파일 내용으로 계산한 64자리 지문. 1바이트만 바뀌어도 값이 달라진다 | 에스에이치에이 이백오십육 |
| Flyway 버전 | DB 구조 변경(마이그레이션) 중 마지막으로 적용된 번호. 예: V0072 | 플라이웨이 |
| 해시 체인 `core.audit_verify_chain()` | 감사 로그 행마다 앞 행의 지문을 이어 둔 것. 결과가 NULL 이면 중간에 고친 행이 없다 | 해시 체인 |
| cron job | 정해진 시각마다 한 번 도는 Render 서비스 | 크론 잡 |

## 결론
1. 월 1회(매월 2일 03:00 KST) `pg-dump-monthly.sh` 를 돌린다. 실패하면 exit 1 이고 아무것도 올리지 않는다.
2. 덤프는 **암호화한 뒤에만** 올린다. 서버에는 공개키만 있다. 개인키는 오프라인 보관이다.
3. 오래된 덤프를 지우는 코드는 없다. Object Lock 이 5년 동안 지킨다. 5년 뒤 지울지는 사람이 정한다.
4. 분기마다 1번 `restore-test.sh` 로 실제 복원을 해 본다. 복원이 안 되는 백업은 백업이 아니다.

## 근거 — 흐름 · 확인 항목

### 월 덤프 `pg-dump-monthly.sh`
| 단계 | 하는 일 | 실패하면 |
|---|---|---|
| 1 환경 | 필수값, 보존 ≥ 1826일, 수신자가 공개키인지, https | 덤프 없이 exit 1 |
| 2 버킷 | `GET ?object-lock` 이 Enabled 인지(GOVERNANCE 기본값이면 WARN) | 업로드 없이 exit 1 |
| 3 DB 정보 | server_version · Flyway 최신 · audit_log 행 수 · 해시 체인 | 접속 실패면 exit 1. 체인이 끊겼으면 WARN 후 그대로 보관(매니페스트에 id 기록) |
| 4 pg_dump | `-Fc -Z 6` → `pg_restore -l` 로 읽히는지 → 평문 sha256 | exit 1 |
| 5 암호화 | age(기본) 또는 gpg → 평문 즉시 삭제 | exit 1 |
| 6 업로드 | 덤프 · 매니페스트에 `x-amz-object-lock-mode: COMPLIANCE` · retain-until · `Content-MD5` · `If-None-Match: *` → HEAD 로 COMPLIANCE 확인 | exit 1(412 = 같은 이름이 이미 있음) |

- 보관 위치: `s3://<버킷>/pg-dump/<DB>/<yyyy>/<mm>/<DB>-<yyyymmddThhmmssZ>.dump.age` + `.manifest.json`.
- 비밀값: DB 비밀번호는 `PGPASSWORD` 환경변수로만, S3 키는 curl 설정 stdin(`-K -`) 또는 aws 의 환경변수로만 넘긴다. 출력 · 명령줄 · 매니페스트에 없다.
- `--dry-run`: 환경 · 버킷 · DB 조회만 한다. 덤프 · 업로드는 하지 않는다. 처음 설정할 때 쓴다.
- 크기 한계: curl 업로드는 단일 PUT 이라 5 GB 까지다. 넘으면 `ATOM_BACKUP_UPLOADER=aws` 로 바꾼다(⚠️ `put-object` 도 단일 요청 — 5 GB 를 넘기면 multipart 스크립트가 따로 필요).
- 임시 디스크: 덤프 크기 × 2 만큼 `TMPDIR` 공간이 필요하다.

### 분기 복원 시험 `restore-test.sh`
1. 빈 임시 DB 를 만든다. 이름은 반드시 `restore_` 로 시작한다. 운영 DB 와 같은 서버 · 이름이면 스크립트가 거부한다(exit 64).
   - 복원 계정은 그 DB 에 확장(ltree · pg_trgm · btree_gist · postgis)을 만들 수 있어야 한다.
2. 개인키를 오프라인 보관소에서 꺼내 이 시험 동안만 둔다(`ATOM_RESTORE_AGE_IDENTITY`).
3. 실행: `restore-test.sh --key pg-dump/atom_erp/2026/12/atom_erp-20261201T180000Z.manifest.json`
   (USB 등 로컬 사본이면 `--local <경로>/atom_erp-20261201T180000Z`).
4. 스크립트가 확인하는 것:
   - 암호화본 크기 · sha256 = 매니페스트, 복호화한 평문 sha256 = 매니페스트.
   - `pg_restore --no-owner --no-privileges --exit-on-error` 성공.
   - Flyway 최신 버전 = 매니페스트, `core.audit_verify_chain()` = NULL, audit_log 행 수 ≥ 덤프 직전 행 수.
   - 표마다 정확한 행 수를 `restore-test-<시각>.txt` 에 적는다.
5. 사람이 할 일: 보고서를 운영 DB 의 같은 표 행 수와 비교한다(덤프 뒤 늘어난 만큼만 달라야 한다). 결과를 체크리스트 A-8 기록에 붙인다.
6. 끝나면 임시 DB 를 DROP 하고, 개인키 사본을 지운다. 스크립트는 DB 를 지우지 않는다.

### 키 보관
- `age-keygen -o backup-key.txt` 를 **오프라인 PC** 에서 만든다. 출력의 `# public key: age1…` 만 서버 환경변수에 넣는다.
- 개인키 파일은 2부를 만든다(금고 · 다른 장소). 보관자 2명을 정하고 접근 기록을 남긴다.
- 개인키를 잃으면 5년 치 덤프를 아무도 열 수 없다. 분기 복원 시험이 개인키가 살아 있는지도 확인한다.
- 키 교체: 새 공개키를 `ATOM_BACKUP_AGE_RECIPIENTS` 에 더한다(공백 구분). 옛 덤프는 옛 개인키로만 열린다 — 옛 키도 5년 보관한다.

### Render 에서 돌리기(운영안 A)
- `deploy/render/render.prod.yaml` 끝에 cron job 서비스 초안이 **주석**으로 있다. 적용하려면 사람이 주석을 풀고 Blueprint 를 다시 동기화한다.
- 일정 `0 18 1 * *` 은 UTC 기준 매월 1일 18:00 = KST 매월 2일 03:00 이다(Render cron 은 UTC). 사용이 적은 새벽이다.
- 이미지에는 `pg_dump` 16 · `pg_restore` · `psql` · `age` · `curl` 이 있어야 한다(⚠️ `deploy/render/Dockerfile.prod` 에는 아직 없다 — 백업 전용 이미지를 따로 만들지 사람이 정한다).

## 한 줄 요약
매월 DB 를 `pg_dump` 로 떠서 age 공개키로 잠그고 S3 Object Lock COMPLIANCE 에 5년 두는 스크립트와, 분기마다 임시 DB 에 실제로 복원해 해시 체인까지 확인하는 스크립트가 있다 — 버킷 · 키 · 첫 실행은 사람이 한다.
