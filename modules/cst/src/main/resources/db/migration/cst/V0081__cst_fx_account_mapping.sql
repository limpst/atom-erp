-- =====================================================================
-- V0081 — CST 외화환산손익(FX_REVAL) → 더존 계정과목 매핑 (묶음 V, 2026-12-04)
--   V0073 이 원가요소 FX_REVAL 을 만들 때 "더존 계정 매핑 ⚠️ 확인 필요" 로 남긴 칸을 설정 표로 둔다.
--   1) cst.fx_account_mapping — 회사 · 시행일 · 이익/손실 · 계정 코드 · 계정명 · 승인자 · verified
--      값은 회계 담당이 채운다. 시드는 넣지 않는다(빈 표). 예시 코드를 넣으면 진짜 계정처럼 쓰일 위험이 있다.
--      실현/미실현: 지금은 미실현(UNREALIZED)만 — V0073 fx_revaluation.kind 와 같다.
--   2) 4-eyes: 등록자(FIN · ADMIN) ≠ 승인자(EXEC). 승인하면 verified = true. 전표는 승인된 행만 쓴다.
--      잘못 넣은 행은 고치지 않는다 — 반려(REJECTED) 뒤 새 행을 넣는다. 결정 뒤 행은 바꿀 수 없다(CST-409-081).
--   3) 같은 (회사, 이익/손실, 실현/미실현, 시행일) 에 반려되지 않은 행은 하나만.
--   4) 세부 권한: cst:fx-account:read(EXEC · FIN · ADMIN · AUDITOR) · cst:fx-account:write(FIN · ADMIN) ·
--      cst:fx-account:approve(EXEC), 모두 ALL(프로젝트 자료 아님).
-- 계정 코드 · 이름은 회사마다 다르다(더존 계정과목표). 이 파일은 코드 값을 정하지 않는다 — 최종 확인은 회계 담당이 한다.
-- =====================================================================
CREATE TABLE cst.fx_account_mapping (
  id              uuid PRIMARY KEY,
  company_code    varchar(20) NOT NULL CHECK (company_code ~ '^[A-Za-z0-9_-]{1,20}$'),   -- 더존 회사 코드
  effective_from  date NOT NULL,                                                         -- 시행일(이 날부터 적용)
  gain_loss       varchar(4) NOT NULL CHECK (gain_loss IN ('GAIN','LOSS')),             -- 외화환산이익 · 외화환산손실
  fx_kind         varchar(12) NOT NULL DEFAULT 'UNREALIZED' CHECK (fx_kind IN ('UNREALIZED')),
  account_code    varchar(20) NOT NULL CHECK (account_code ~ '^[0-9A-Za-z-]{1,20}$'),    -- 더존 계정과목 코드
  account_name    varchar(100) NOT NULL CHECK (length(btrim(account_name)) > 0),
  source          varchar(200),                                                          -- 근거(예: 더존 계정과목표 출력일 · 담당)
  note            text,
  status          varchar(10) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING','APPROVED','REJECTED')),
  verified        boolean NOT NULL DEFAULT false,
  registered_by   uuid NOT NULL,
  registered_at   timestamptz NOT NULL DEFAULT clock_timestamp(),
  approver_id     uuid,                                                                  -- 승인자(승인 · 반려를 결정한 사람)
  decided_at      timestamptz,
  reject_reason   text,
  CONSTRAINT ck_fx_account_verified CHECK (verified = (status = 'APPROVED')),
  CONSTRAINT ck_fx_account_decided CHECK ((status = 'PENDING') = (approver_id IS NULL)
                                          AND (approver_id IS NULL) = (decided_at IS NULL)),
  CONSTRAINT ck_fx_account_four_eyes CHECK (approver_id IS NULL OR approver_id <> registered_by),
  CONSTRAINT ck_fx_account_reject_reason CHECK (status <> 'REJECTED' OR length(btrim(coalesce(reject_reason, ''))) > 0)
);
CREATE UNIQUE INDEX ux_fx_account_mapping ON cst.fx_account_mapping (company_code, gain_loss, fx_kind, effective_from)
  WHERE status <> 'REJECTED';
CREATE INDEX ix_fx_account_mapping_lookup ON cst.fx_account_mapping (company_code, gain_loss, fx_kind, effective_from DESC)
  WHERE status = 'APPROVED';

-- 결정(PENDING → APPROVED · REJECTED)만 허용. 등록 내용 · 결정 뒤 행은 바꿀 수 없고, 지울 수 없다
CREATE FUNCTION cst.fx_account_mapping_guard() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  IF TG_OP = 'DELETE' THEN
    RAISE EXCEPTION 'CST-409-081 fx_account_mapping is append-only (op=DELETE)' USING ERRCODE = 'check_violation';
  END IF;
  IF OLD.status <> 'PENDING' OR NEW.status = 'PENDING'
     OR NEW.id IS DISTINCT FROM OLD.id OR NEW.company_code IS DISTINCT FROM OLD.company_code
     OR NEW.effective_from IS DISTINCT FROM OLD.effective_from OR NEW.gain_loss IS DISTINCT FROM OLD.gain_loss
     OR NEW.fx_kind IS DISTINCT FROM OLD.fx_kind OR NEW.account_code IS DISTINCT FROM OLD.account_code
     OR NEW.account_name IS DISTINCT FROM OLD.account_name OR NEW.source IS DISTINCT FROM OLD.source
     OR NEW.note IS DISTINCT FROM OLD.note OR NEW.registered_by IS DISTINCT FROM OLD.registered_by
     OR NEW.registered_at IS DISTINCT FROM OLD.registered_at THEN
    RAISE EXCEPTION 'CST-409-081 fx_account_mapping: only PENDING -> APPROVED/REJECTED decision is allowed'
      USING ERRCODE = 'check_violation';
  END IF;
  RETURN NEW;
END $$;
CREATE TRIGGER trg_fx_account_mapping_guard BEFORE UPDATE OR DELETE ON cst.fx_account_mapping
  FOR EACH ROW EXECUTE FUNCTION cst.fx_account_mapping_guard();

INSERT INTO core.role_permission(role, permission, scope) VALUES
 ('EXEC', 'cst:fx-account:read', 'ALL'), ('FIN', 'cst:fx-account:read', 'ALL'), ('ADMIN', 'cst:fx-account:read', 'ALL'),
 ('AUDITOR', 'cst:fx-account:read', 'ALL'),
 ('FIN', 'cst:fx-account:write', 'ALL'), ('ADMIN', 'cst:fx-account:write', 'ALL'),
 ('EXEC', 'cst:fx-account:approve', 'ALL');
