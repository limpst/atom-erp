-- =====================================================================
-- V0079 — HRQ 장애 정보 · 월 임금 입력 이력 + CSV 일괄 업로드 + 입력 권한 (2026-12-03, 묶음 Q · BR-HRQ-010)
--   * disability_evidence     : 장애 인정 근거 문서(PDF · PNG · JPEG, 5 MB 이하). 파일 이름 · 내용 모두 PiiCipher 암호문
--                               (AAD = hrq.disability_evidence:{id}:name · :content). 원본 평문은 DB 에 없다.
--   * disability_profile      : 현재 상태(지표 계산이 읽는 표) — revision(낙관적 잠금 · 이벤트 번호) · evidence_id 추가
--   * disability_profile_event: 등록 · 수정 · 종료 이벤트(append-only). 장애 정도는 암호문(AAD = hrq.disability_profile_event:{id}).
--                               키 회전 때 severity_enc · pii_key_version 두 칸만 바꿀 수 있다(트리거).
--   * wage_month              : 현재 값 — revision · 적용 제외 인가 근거 · 근거 메모 · 수정자 추가
--   * wage_month_revision     : 등록 · 정정 이력(append-only). 기존 행은 revision 1 BASELINE 으로 채운다
--   * import_batch            : CSV 미리보기 → 확정. 미리보기 행은 암호문(payload_enc)으로만 두고 확정 · 폐기 때 지운다
--   권한: hrq:disability:write · hrq:wage:write = ADMIN(인사) ALL. hrq:wage:read = ADMIN · AUDITOR ALL
--         (V0069 의 개인별 명단 hrq:disability:read 와 같은 역할 — 조회 권한 범위는 바꾸지 않는다)
--   평문 장애 정도 칸(severity) 제거는 V0080(남은 평문 행이 있으면 실패).
-- =====================================================================

CREATE TABLE hrq.disability_evidence (
  id               uuid PRIMARY KEY,
  employee_id      uuid NOT NULL REFERENCES hrq.employee(id),
  file_name_enc    text NOT NULL CHECK (file_name_enc LIKE 'pii:v%'),
  content_enc      text NOT NULL CHECK (content_enc LIKE 'pii:v%'),
  pii_key_version  smallint NOT NULL CHECK (pii_key_version BETWEEN 1 AND 9),
  mime_type        varchar(40) NOT NULL CHECK (mime_type IN ('application/pdf', 'image/png', 'image/jpeg')),
  size_bytes       int NOT NULL CHECK (size_bytes > 0 AND size_bytes <= 5242880),
  sha256           char(64) NOT NULL CHECK (sha256 ~ '^[0-9a-f]{64}$'),
  created_at       timestamptz NOT NULL DEFAULT now(), created_by uuid NOT NULL
);
CREATE INDEX ix_disability_evidence_emp ON hrq.disability_evidence (employee_id);

ALTER TABLE hrq.disability_profile
  ADD COLUMN revision    int NOT NULL DEFAULT 1 CHECK (revision >= 1),
  ADD COLUMN evidence_id uuid REFERENCES hrq.disability_evidence(id);

CREATE TABLE hrq.disability_profile_event (
  id               uuid PRIMARY KEY,
  employee_id      uuid NOT NULL REFERENCES hrq.employee(id),
  revision         int NOT NULL CHECK (revision >= 1),
  event            varchar(10) NOT NULL CHECK (event IN ('BASELINE', 'REGISTER', 'UPDATE', 'END')),
  severity_enc     text NOT NULL CHECK (severity_enc LIKE 'pii:v%'),
  pii_key_version  smallint NOT NULL CHECK (pii_key_version BETWEEN 1 AND 9),
  recognized_on    date NOT NULL,
  valid_to         date,
  evidence_id      uuid REFERENCES hrq.disability_evidence(id),
  reason           varchar(500),
  source           varchar(10) NOT NULL DEFAULT 'MANUAL' CHECK (source IN ('MANUAL', 'CSV', 'SYSTEM')),
  import_batch_id  uuid,
  recorded_at      timestamptz NOT NULL DEFAULT now(), recorded_by uuid NOT NULL,
  CONSTRAINT ux_disability_event_rev UNIQUE (employee_id, revision),
  CONSTRAINT ck_disability_event_period CHECK (valid_to IS NULL OR valid_to >= recognized_on),
  CONSTRAINT ck_disability_event_reason CHECK (event IN ('BASELINE', 'REGISTER') OR reason IS NOT NULL)
);

ALTER TABLE hrq.wage_month
  ADD COLUMN revision     int NOT NULL DEFAULT 1 CHECK (revision >= 1),
  ADD COLUMN exempt_basis varchar(200),   -- 최저임금 적용 제외 인가 근거(인가 번호 · 일자 · 기관). 입력 API 는 인가=true 면 필수
  ADD COLUMN basis_note   varchar(500),   -- 지급액 · 시간 근거(급여대장 · 근로계약 등)
  ADD COLUMN updated_at   timestamptz,
  ADD COLUMN updated_by   uuid;

CREATE TABLE hrq.wage_month_revision (
  id               uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  employee_id      uuid NOT NULL REFERENCES hrq.employee(id),
  year_month       char(6) NOT NULL CHECK (year_month ~ '^\d{4}(0[1-9]|1[0-2])$'),
  revision         int NOT NULL CHECK (revision >= 1),
  paid_amount      numeric(14, 0) NOT NULL CHECK (paid_amount >= 0),
  paid_hours       numeric(6, 1) NOT NULL CHECK (paid_hours > 0),
  min_wage_exempt  boolean NOT NULL,
  exempt_basis     varchar(200),
  basis_note       varchar(500),
  reason           varchar(500),
  source           varchar(10) NOT NULL CHECK (source IN ('BASELINE', 'MANUAL', 'CSV')),
  import_batch_id  uuid,
  recorded_at      timestamptz NOT NULL DEFAULT now(), recorded_by uuid NOT NULL,
  CONSTRAINT ux_wage_revision UNIQUE (employee_id, year_month, revision),
  CONSTRAINT ck_wage_revision_reason CHECK (revision = 1 OR reason IS NOT NULL)
);

-- 기존 행(시드 · 수기) = revision 1 BASELINE
INSERT INTO hrq.wage_month_revision(employee_id, year_month, revision, paid_amount, paid_hours, min_wage_exempt, source,
                                    recorded_at, recorded_by)
SELECT employee_id, year_month, 1, paid_amount, paid_hours, min_wage_exempt, 'BASELINE', created_at, created_by
  FROM hrq.wage_month;

CREATE TABLE hrq.import_batch (
  id               uuid PRIMARY KEY,
  kind             varchar(12) NOT NULL CHECK (kind IN ('WAGE', 'DISABILITY')),
  status           varchar(10) NOT NULL CHECK (status IN ('PREVIEW', 'CONFIRMED', 'DISCARDED')),
  sha256           char(64) NOT NULL CHECK (sha256 ~ '^[0-9a-f]{64}$'),
  row_count        int NOT NULL CHECK (row_count >= 0),
  error_count      int NOT NULL CHECK (error_count >= 0),
  payload_enc      text,
  pii_key_version  smallint CHECK (pii_key_version BETWEEN 1 AND 9),
  expires_at       timestamptz NOT NULL,
  created_at       timestamptz NOT NULL DEFAULT now(), created_by uuid NOT NULL,
  decided_at       timestamptz, decided_by uuid,
  -- 미리보기 중에만 행 암호문이 있다(확정 · 폐기 뒤에는 지움 — 민감정보 사본을 남기지 않는다)
  CONSTRAINT ck_import_payload CHECK ((status = 'PREVIEW') = (payload_enc IS NOT NULL AND pii_key_version IS NOT NULL)),
  CONSTRAINT ck_import_decided CHECK ((status = 'PREVIEW') = (decided_at IS NULL))
);
CREATE INDEX ix_import_batch_preview ON hrq.import_batch (created_at) WHERE status = 'PREVIEW';

-- ---------------------------------------------------------------------
-- 이력 표 append-only 가드 — 지우기 · 값 바꾸기 금지. 장애 이벤트는 키 회전(severity_enc · pii_key_version)만 허용
-- ---------------------------------------------------------------------
CREATE FUNCTION hrq.fn_input_history_guard() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  IF TG_OP = 'DELETE' OR TG_OP = 'TRUNCATE' THEN
    RAISE EXCEPTION 'HRQ-409-002: % 는 이력 표라 지울 수 없습니다', TG_TABLE_NAME USING ERRCODE = 'restrict_violation';
  END IF;
  IF TG_TABLE_NAME = 'disability_profile_event' THEN
    IF (to_jsonb(NEW) - 'severity_enc' - 'pii_key_version') IS DISTINCT FROM (to_jsonb(OLD) - 'severity_enc' - 'pii_key_version') THEN
      RAISE EXCEPTION 'HRQ-409-002: 장애 정보 이벤트는 키 회전(암호문 · 키 버전)만 바꿀 수 있습니다' USING ERRCODE = 'restrict_violation';
    END IF;
    RETURN NEW;
  END IF;
  RAISE EXCEPTION 'HRQ-409-002: % 는 이력 표라 바꿀 수 없습니다(정정은 새 revision)', TG_TABLE_NAME USING ERRCODE = 'restrict_violation';
END $$;

CREATE TRIGGER trg_disability_event_guard BEFORE UPDATE OR DELETE ON hrq.disability_profile_event
  FOR EACH ROW EXECUTE FUNCTION hrq.fn_input_history_guard();
CREATE TRIGGER trg_disability_event_truncate BEFORE TRUNCATE ON hrq.disability_profile_event
  FOR EACH STATEMENT EXECUTE FUNCTION hrq.fn_input_history_guard();
CREATE TRIGGER trg_wage_revision_guard BEFORE UPDATE OR DELETE ON hrq.wage_month_revision
  FOR EACH ROW EXECUTE FUNCTION hrq.fn_input_history_guard();
CREATE TRIGGER trg_wage_revision_truncate BEFORE TRUNCATE ON hrq.wage_month_revision
  FOR EACH STATEMENT EXECUTE FUNCTION hrq.fn_input_history_guard();

COMMENT ON TABLE hrq.disability_profile_event IS '장애 정보 등록 · 수정 · 종료 이벤트(append-only, 장애 정도 암호문). 현재 값은 disability_profile';
COMMENT ON TABLE hrq.wage_month_revision IS '월 임금 등록 · 정정 이력(append-only). 현재 값은 wage_month';
COMMENT ON TABLE hrq.disability_evidence IS '장애 인정 근거 문서(파일 이름 · 내용 암호문). 국내 보관 설계: docs/PII_DOMESTIC_STORAGE.md';

INSERT INTO core.role_permission(role, permission, scope) VALUES
 ('ADMIN', 'hrq:disability:write', 'ALL'),
 ('ADMIN', 'hrq:wage:write', 'ALL'),
 ('ADMIN', 'hrq:wage:read', 'ALL'), ('AUDITOR', 'hrq:wage:read', 'ALL');
