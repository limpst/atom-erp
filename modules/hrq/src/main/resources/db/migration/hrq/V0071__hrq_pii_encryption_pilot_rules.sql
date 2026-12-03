-- =====================================================================
-- V0071 — HRQ 운영 준비 (2026-12-03, 묶음 J)
--   1) 장애 정도(민감정보) 암호화 칸 — BR-HRQ-010, 설계 03 B3 "severity_enc — 중증/경증"
--      * severity_enc : PiiCipher 봉투(pii:v{n}:…, AES-256-GCM, AAD = hrq.disability_profile:{employee_id})
--      * pii_key_version : 봉투의 키 버전(회전 대상 조회용)
--      * 평문 severity 는 비운다. 기존 행 이전은 앱 기동 때 DisabilityPiiMigrationRunner 가 한다(키가 DB 에 오지 않게 — SQL 로는 못 함).
--        이전 전 행(severity 평문)과 이전 후 행(severity_enc) 둘 중 하나만 허용(ck_disability_pii_form).
--      * 인정 시작 · 끝 날짜는 설계대로 평문(집계 기간 판정).
--   2) 드론 조종자 증명 종별 규칙 — BR-EQP-007, PilotQualificationQuery(hrq::api). 법령 원문 대조 결과는 docs/STANDARD_WORKPLACE_RULES.md §드론
--      항공안전법 시행규칙 제306조제4항(1~4종 · 무게 구간) · 제1항제4호(250g 이하 증명 불필요, 2021-03-01 시행),
--      국토교통부고시 제2025-185호 제6조(상위 종은 하위 종 기체 조종 가능). 확인일 2026-12-03. 유효기간 조문은 없음(has_expiry=false).
-- =====================================================================

ALTER TABLE hrq.disability_profile
  ADD COLUMN severity_enc text,
  ADD COLUMN pii_key_version smallint CHECK (pii_key_version BETWEEN 1 AND 9),
  ALTER COLUMN severity DROP NOT NULL;

ALTER TABLE hrq.disability_profile ADD CONSTRAINT ck_disability_pii_form CHECK (
  (severity_enc IS NOT NULL AND pii_key_version IS NOT NULL AND severity IS NULL AND severity_enc LIKE 'pii:v%')
  OR (severity_enc IS NULL AND pii_key_version IS NULL AND severity IS NOT NULL));

COMMENT ON COLUMN hrq.disability_profile.severity IS 'V0071 이전 평문(이전 대기). 기동 때 severity_enc 로 옮기고 비운다';
COMMENT ON COLUMN hrq.disability_profile.severity_enc IS '장애 정도 암호문(PiiCipher, AES-256-GCM, 키 ATOM_PII_KEY_V{n})';

-- ---------------------------------------------------------------------
-- 드론 조종자 증명(무인동력비행장치) — 자격 종류 · MTOW 구간
-- ---------------------------------------------------------------------
INSERT INTO hrq.credential_type(code, name, category, has_expiry) VALUES
 ('DRONE_PILOT_1', '무인동력비행장치 1종 조종자 증명', 'LICENSE', false),
 ('DRONE_PILOT_2', '무인동력비행장치 2종 조종자 증명', 'LICENSE', false),
 ('DRONE_PILOT_3', '무인동력비행장치 3종 조종자 증명', 'LICENSE', false),
 ('DRONE_PILOT_4', '무인동력비행장치 4종 조종자 증명', 'LICENSE', false);

CREATE TABLE hrq.pilot_class_rule (
  credential_type varchar(30) NOT NULL REFERENCES hrq.credential_type(code),
  class_rank      smallint NOT NULL CHECK (class_rank BETWEEN 1 AND 9),   -- 1 = 가장 높은 종. 상위 종은 하위 종 기체도 조종
  mtow_over_kg    numeric(8, 3) NOT NULL CHECK (mtow_over_kg >= 0),       -- 최대이륙중량 "초과"
  mtow_max_kg     numeric(8, 3),                                           -- "이하"(NULL = 상한 없음)
  effective_from  date NOT NULL,
  effective_to    date,
  verified        boolean NOT NULL DEFAULT false,
  legal_reference varchar(300) NOT NULL,
  source_url      varchar(500),
  checked_on      date,
  PRIMARY KEY (credential_type, effective_from),
  CONSTRAINT ck_pilot_band CHECK (mtow_max_kg IS NULL OR mtow_max_kg > mtow_over_kg),
  CONSTRAINT ck_pilot_period CHECK (effective_to IS NULL OR effective_to > effective_from)
);

INSERT INTO hrq.pilot_class_rule(credential_type, class_rank, mtow_over_kg, mtow_max_kg, effective_from, verified,
                                 legal_reference, source_url, checked_on) VALUES
 ('DRONE_PILOT_1', 1, 25,   NULL, DATE '2021-03-01', true,
  '항공안전법 시행규칙 제306조제4항제1호: 최대이륙중량 25kg 초과(연료 제외 자체중량 150kg 이하 — 자체중량 상한은 EQP 기체 분류 몫) · 고시 제2025-185호 제6조',
  'https://www.law.go.kr/법령/항공안전법시행규칙/제306조', DATE '2026-12-03'),
 ('DRONE_PILOT_2', 2, 7,    25,   DATE '2021-03-01', true,
  '항공안전법 시행규칙 제306조제4항제2호: 최대이륙중량 7kg 초과 25kg 이하 · 고시 제2025-185호 제6조',
  'https://www.law.go.kr/법령/항공안전법시행규칙/제306조', DATE '2026-12-03'),
 ('DRONE_PILOT_3', 3, 2,    7,    DATE '2021-03-01', true,
  '항공안전법 시행규칙 제306조제4항제3호: 최대이륙중량 2kg 초과 7kg 이하 · 고시 제2025-185호 제6조',
  'https://www.law.go.kr/법령/항공안전법시행규칙/제306조', DATE '2026-12-03'),
 ('DRONE_PILOT_4', 4, 0.25, 2,    DATE '2021-03-01', true,
  '항공안전법 시행규칙 제306조제4항제4호: 최대이륙중량 250g 초과 2kg 이하, 제1항제4호가목: 250g 이하 증명 불필요(2021-03-01 시행)',
  'https://www.law.go.kr/법령/항공안전법시행규칙/제306조', DATE '2026-12-03');
