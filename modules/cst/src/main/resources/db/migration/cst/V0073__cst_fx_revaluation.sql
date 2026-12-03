-- =====================================================================
-- V0073 — CST 외화환산손익(FX revaluation gain/loss) 원장 기록 (묶음 L, 2026-12-03)
--   V0067 currency-view 가 화면에만 보이던 "계약 환율 vs 평가 환율" 환산 차이를 원가 원장 행으로 남긴다.
--   1) 원가요소 코드 FX_REVAL 추가 — 설계 docs 에 계정 · 원가요소 코드가 없어 새로 만든 코드(⚠️ 확인 필요: 더존 계정 매핑)
--      원장 부호는 원가 기준: 손실 = 양수(원가 증가), 이익 = 음수. AC · EVM · 수익성 마진 합계에는 넣지 않고 따로 보인다
--   2) cst.fx_revaluation — 평가 1회 기록(append-only, CST-409-040). 멱등 키 = (프로젝트 · 통화 · 평가일)
--      미실현(UNREALIZED)만 — 설계에 실현/미실현 구분이 없어 미실현만 둔다. 평가 대상 = 최신 Baseline 계약 원통화 전액
--      새 평가는 직전 평가의 원장 행을 역분개(REVERSAL)하고 누계 차이로 다시 기록한다(원장 불변 · 수정 대신 역분개 + 재기록)
--   3) 세부 권한: cst:fx-reval:run(FIN · ADMIN) · cst:fx-reval:read(EXEC · FIN · ADMIN · AUDITOR · SYSADMIN), 모두 ALL.
--      PM 은 프로젝트 화면에서 기존 cst:ledger:read(PROJECT) 로 읽기만 한다(결정 2026-12-03: 환율 입력 · 외화 원가 전기 FIN · ADMIN 만)
-- ALTER TYPE … ADD VALUE 는 같은 트랜잭션에서 새 값을 쓰지 못한다 — 이 파일은 FX_REVAL 문자열을 쓰지 않는다.
-- =====================================================================
ALTER TYPE cst.cost_element ADD VALUE IF NOT EXISTS 'FX_REVAL';

CREATE TABLE cst.fx_revaluation (
  id                    uuid PRIMARY KEY,
  project_id            uuid NOT NULL REFERENCES core.project(id),
  currency              char(3) NOT NULL CHECK (currency ~ '^[A-Z]{3}$' AND currency <> 'KRW'),
  valuation_date        date NOT NULL,
  kind                  varchar(12) NOT NULL DEFAULT 'UNREALIZED' CHECK (kind IN ('UNREALIZED')),
  trigger_type          varchar(12) NOT NULL CHECK (trigger_type IN ('MANUAL','PERIOD_CLOSE')),
  budget_revision_id    uuid NOT NULL REFERENCES cst.budget_revision(id),
  contract_amount_orig  numeric(18,2) NOT NULL,
  contract_amount_krw   numeric(18,0) NOT NULL,            -- 계약 때 고정한 KRW(계약 환율)
  contract_fx_rate      numeric(14,6) NOT NULL,
  valuation_fx_rate_id  uuid NOT NULL REFERENCES cst.fx_rate(id),
  valuation_fx_rate     numeric(14,6) NOT NULL,
  valuation_rate_date   date NOT NULL,
  revalued_krw          numeric(18,0) NOT NULL,            -- 계약 원통화 × 평가 환율(원 단위 HALF_UP 1회)
  difference_krw        numeric(18,0) NOT NULL,            -- 누계 환산 차이 = revalued − 고정 KRW. 이익(+) · 손실(−)
  previous_id           uuid REFERENCES cst.fx_revaluation(id),
  delta_krw             numeric(18,0) NOT NULL,            -- 직전 평가 대비 변화(이번 평가로 손익이 움직인 양)
  entry_id              uuid,                              -- 누계 차이를 기록한 원장 행(차이 0 이면 NULL)
  entry_period_ym       char(6),
  reversed_entry_id     uuid,                              -- 이번 평가가 역분개한 직전 원장 행
  note                  text,
  created_by            uuid NOT NULL,
  created_at            timestamptz NOT NULL DEFAULT clock_timestamp(),
  CONSTRAINT ux_fx_revaluation UNIQUE (project_id, currency, valuation_date),
  CONSTRAINT ck_fx_reval_entry CHECK ((entry_id IS NULL) = (entry_period_ym IS NULL))
);
CREATE INDEX ix_fx_revaluation_project ON cst.fx_revaluation (project_id, currency, valuation_date DESC);
CREATE TRIGGER trg_fx_revaluation_immutable BEFORE UPDATE OR DELETE ON cst.fx_revaluation
  FOR EACH ROW EXECUTE FUNCTION cst.billing_append_only('CST-409-040');

INSERT INTO core.role_permission(role, permission, scope) VALUES
 ('FIN', 'cst:fx-reval:run', 'ALL'), ('ADMIN', 'cst:fx-reval:run', 'ALL'),
 ('EXEC', 'cst:fx-reval:read', 'ALL'), ('FIN', 'cst:fx-reval:read', 'ALL'), ('ADMIN', 'cst:fx-reval:read', 'ALL'),
 ('AUDITOR', 'cst:fx-reval:read', 'ALL'), ('SYSADMIN', 'cst:fx-reval:read', 'ALL');
