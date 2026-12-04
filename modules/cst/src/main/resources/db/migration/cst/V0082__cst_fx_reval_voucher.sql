-- =====================================================================
-- V0082 — CST 외화환산손익 더존 전표 기록 (묶음 V, 2026-12-04)
--   평가(cst.fx_revaluation)로 원장이 움직이면 더존 전표 어댑터(지금은 스텁)가 V0081 매핑으로 전표 행을 만든다.
--   cst.voucher_sync 는 FCD 경비 전용(expense_report_id NOT NULL)이라 따로 둔다.
--   - SYNCED: 전표번호 + 전표 행(jsonb: 차변/대변 · 계정 코드 · 계정명 · 금액 KRW · 적요)
--   - FAILED: 매핑 없음 등 — error_code(예: CST-422-081) · error. 평가 · 원장은 그대로 두고, 매핑을 넣은 뒤 다시 만든다
--   append-only(CST-409-040, V0067 · V0073 과 같은 함수). 평가 1건에 SYNCED 는 하나만.
-- =====================================================================
CREATE TABLE cst.fx_reval_voucher (
  id               uuid PRIMARY KEY,
  revaluation_id   uuid NOT NULL REFERENCES cst.fx_revaluation(id),
  period_ym        char(6) NOT NULL,
  company_code     varchar(20) NOT NULL,
  status           varchar(10) NOT NULL CHECK (status IN ('SYNCED','FAILED')),
  douzone_doc_no   varchar(40),
  lines            jsonb NOT NULL DEFAULT '[]'::jsonb,
  error_code       varchar(20),
  error            text,
  created_by       uuid NOT NULL,
  created_at       timestamptz NOT NULL DEFAULT clock_timestamp(),
  CONSTRAINT ck_fx_reval_voucher_status CHECK ((status = 'SYNCED') = (douzone_doc_no IS NOT NULL)
                                               AND (status = 'FAILED') = (error_code IS NOT NULL))
);
CREATE UNIQUE INDEX ux_fx_reval_voucher_synced ON cst.fx_reval_voucher (revaluation_id) WHERE status = 'SYNCED';
CREATE INDEX ix_fx_reval_voucher_reval ON cst.fx_reval_voucher (revaluation_id, created_at DESC);
CREATE TRIGGER trg_fx_reval_voucher_immutable BEFORE UPDATE OR DELETE ON cst.fx_reval_voucher
  FOR EACH ROW EXECUTE FUNCTION cst.billing_append_only('CST-409-040');
