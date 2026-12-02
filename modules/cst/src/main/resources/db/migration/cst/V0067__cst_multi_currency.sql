-- =====================================================================
-- V0067 — CST 다통화 원가 (Notion 설계 아이디어 H "해외 · 다국어 지원", 2026-12-03)
--   해외 실적(동티모르 · 베트남 · 키르기스스탄 등)의 계약 · 원가를 원통화(USD · VND · KGS …)와 KRW 환산 두 벌로 본다.
--   1) cst.fx_rate — 환율(통화 · 일자 · KRW/1단위 · 출처 · 수동 입력). append-only(CST-409-040), 정정은 새 행(supersedes)
--      외부 환율 API 는 부르지 않는다. 소수 6자리 = 원장 fx_rate(numeric(14,6))와 같은 정밀도 → 환산을 다시 해도 같은 값
--   2) cst.budget_revision 계약 통화 · 원통화 금액 · 적용 환율(행 id · 값 · 일자). 기존 행 = KRW · NULL → 계산 변화 없음
--   3) cst.ledger_fx — 외화 원장 행의 환율 근거(환율 행 · 일자 · 출처). 원장 행 자체는 기존 컬럼
--      (orig_currency · orig_amount · fx_rate)을 쓰고 원장 표 구조 · 불변 트리거는 그대로 둔다. append-only
--   4) 세부 권한: cst:fx:read · cst:fx:write · cst:ledger:post-foreign
-- 금액 규칙: 원통화 금액은 ISO 4217 소수 자릿수(KRW · VND · JPY 0, USD · EUR · KGS 2)를 넘으면 거부(반올림하지 않음),
--   KRW 환산 = 원통화 금액 × 환율 을 원 단위 HALF_UP 1회 반올림.
-- =====================================================================
CREATE TABLE cst.fx_rate (
  id            uuid PRIMARY KEY,
  currency      char(3) NOT NULL CHECK (currency ~ '^[A-Z]{3}$' AND currency <> 'KRW'),
  rate_date     date NOT NULL,
  krw_per_unit  numeric(14,6) NOT NULL CHECK (krw_per_unit > 0),   -- 외화 1 단위당 KRW
  source        varchar(200) NOT NULL CHECK (length(btrim(source)) > 0),   -- 예: "수동 · 합성 고시표 2026-12-01 매매기준율"
  entry_method  varchar(10) NOT NULL DEFAULT 'MANUAL' CHECK (entry_method IN ('MANUAL')),
  supersedes    uuid REFERENCES cst.fx_rate(id),                     -- 같은 통화 · 일자의 정정 대상
  note          text,
  entered_by    uuid NOT NULL,
  entered_at    timestamptz NOT NULL DEFAULT clock_timestamp()
);
CREATE INDEX ix_fx_rate_lookup ON cst.fx_rate (currency, rate_date DESC, entered_at DESC);
CREATE TRIGGER trg_fx_rate_immutable BEFORE UPDATE OR DELETE ON cst.fx_rate
  FOR EACH ROW EXECUTE FUNCTION cst.billing_append_only('CST-409-040');

ALTER TABLE cst.budget_revision
  ADD COLUMN contract_currency    char(3) NOT NULL DEFAULT 'KRW' CHECK (contract_currency ~ '^[A-Z]{3}$'),
  ADD COLUMN contract_amount_orig numeric(18,2),
  ADD COLUMN contract_fx_rate_id  uuid REFERENCES cst.fx_rate(id),
  ADD COLUMN contract_fx_rate     numeric(14,6),
  ADD COLUMN contract_fx_date     date,
  ADD CONSTRAINT ck_budget_contract_fx CHECK (contract_currency = 'KRW'
      OR (contract_amount_orig IS NOT NULL AND contract_fx_rate IS NOT NULL AND contract_fx_date IS NOT NULL));

CREATE TABLE cst.ledger_fx (
  entry_id      uuid NOT NULL,
  period_ym     char(6) NOT NULL,
  currency      char(3) NOT NULL,
  fx_rate_id    uuid NOT NULL REFERENCES cst.fx_rate(id),
  rate_date     date NOT NULL,
  krw_per_unit  numeric(14,6) NOT NULL,
  source        varchar(200) NOT NULL,
  created_at    timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY (entry_id, period_ym),
  FOREIGN KEY (entry_id, period_ym) REFERENCES cst.cost_ledger_entry (id, period_ym)
);
CREATE TRIGGER trg_ledger_fx_immutable BEFORE UPDATE OR DELETE ON cst.ledger_fx
  FOR EACH ROW EXECUTE FUNCTION cst.billing_append_only('CST-409-040');

-- 세부 권한 — 환율 조회는 원가 · 수익성을 보는 역할 모두(ALL, 프로젝트 자료 아님), 입력은 재무 · 경영지원,
-- 외화 원가 전기는 재무 · 경영지원(ALL). 계약 통화 지정은 기존 cst:budget:update(PM 은 PROJECT 범위) 를 쓴다
INSERT INTO core.role_permission(role, permission, scope) VALUES
 ('EXEC', 'cst:fx:read', 'ALL'), ('PM', 'cst:fx:read', 'ALL'), ('ADMIN', 'cst:fx:read', 'ALL'),
 ('FIN', 'cst:fx:read', 'ALL'), ('AUDITOR', 'cst:fx:read', 'ALL'), ('SYSADMIN', 'cst:fx:read', 'ALL'),
 ('FIN', 'cst:fx:write', 'ALL'), ('ADMIN', 'cst:fx:write', 'ALL'),
 ('FIN', 'cst:ledger:post-foreign', 'ALL'), ('ADMIN', 'cst:ledger:post-foreign', 'ALL');
