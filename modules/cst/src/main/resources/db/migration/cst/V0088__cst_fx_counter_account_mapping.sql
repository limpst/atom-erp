-- =====================================================================
-- V0088 — CST 환산손익 전표 상대 계정 매핑 (묶음 AA, 2026-12-04 사용자 결정)
--   V0081 매핑 표는 이익 · 손실 두 칸만 받았다. 전표 상대 계정(외화 계약자산 · 채권)은 코드가 비어 "⚠️ 확인 필요" 였다.
--   같은 표 · 같은 규칙(등록 FIN · ADMIN → 승인 EXEC 4-eyes, verified, 결정 뒤 불변 트리거, 반려 뒤 새 행)으로 상대 계정도 받는다.
--
--   1) 칸 이름 gain_loss → account_role (이 행이 맡는 전표 칸). 값:
--        GAIN          외화환산이익(손익, 대변)
--        LOSS          외화환산손실(손익, 차변)
--        COUNTER_ASSET 상대 계정 — 평가 대상 외화 자산(외화 계약자산 · 외화 매출채권). 이익이면 차변 · 손실이면 대변
--      최소 집합 이유: 지금 평가 대상은 매출 계약의 원통화 전액 하나뿐이다(V0073). 그 차이는 받을 돈(자산) 쪽에 붙는다.
--      외화 부채(COUNTER_LIABILITY — 외화 매입채무 등)는 평가 대상이 없어 넣지 않는다. 계약부채(선수금)는 K-IFRS 1021 상
--      비화폐성 항목이라 환산 대상이 아니다(⚠️ 원문 확인 필요). 미수 잔액 기준 평가로 바꾸면 계약자산 · 채권을 나눠 새 값을 더한다.
--      칸 이름을 side 로 하지 않은 이유: 전표 행(cst.fx_reval_voucher.lines)의 side 가 이미 DEBIT · CREDIT 이다.
--   2) 유일 키 · 조회 인덱스는 이름이 바뀐 칸을 그대로 따른다(회사 · 역할 · 미실현 · 시행일, 반려 제외 하나).
--   3) 불변 트리거 함수는 칸 이름을 본문에서 읽으므로 새 이름으로 다시 만든다(검사 내용은 V0081 과 같다).
--   4) 권한은 V0081 그대로(cst:fx-account:read · write · approve). 시드 값 없음 — 계정 코드는 회계 담당이 넣고 최종 확인한다.
-- =====================================================================
ALTER TABLE cst.fx_account_mapping RENAME COLUMN gain_loss TO account_role;
ALTER TABLE cst.fx_account_mapping DROP CONSTRAINT fx_account_mapping_gain_loss_check;
ALTER TABLE cst.fx_account_mapping ALTER COLUMN account_role TYPE varchar(20);
ALTER TABLE cst.fx_account_mapping ADD CONSTRAINT ck_fx_account_role
  CHECK (account_role IN ('GAIN','LOSS','COUNTER_ASSET'));

COMMENT ON COLUMN cst.fx_account_mapping.account_role IS
  '전표 칸: GAIN 외화환산이익 · LOSS 외화환산손실 · COUNTER_ASSET 상대 계정(외화 계약자산 · 채권). V0088 에서 gain_loss 를 이름 바꿈';

CREATE OR REPLACE FUNCTION cst.fx_account_mapping_guard() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  IF TG_OP = 'DELETE' THEN
    RAISE EXCEPTION 'CST-409-081 fx_account_mapping is append-only (op=DELETE)' USING ERRCODE = 'check_violation';
  END IF;
  IF OLD.status <> 'PENDING' OR NEW.status = 'PENDING'
     OR NEW.id IS DISTINCT FROM OLD.id OR NEW.company_code IS DISTINCT FROM OLD.company_code
     OR NEW.effective_from IS DISTINCT FROM OLD.effective_from OR NEW.account_role IS DISTINCT FROM OLD.account_role
     OR NEW.fx_kind IS DISTINCT FROM OLD.fx_kind OR NEW.account_code IS DISTINCT FROM OLD.account_code
     OR NEW.account_name IS DISTINCT FROM OLD.account_name OR NEW.source IS DISTINCT FROM OLD.source
     OR NEW.note IS DISTINCT FROM OLD.note OR NEW.registered_by IS DISTINCT FROM OLD.registered_by
     OR NEW.registered_at IS DISTINCT FROM OLD.registered_at THEN
    RAISE EXCEPTION 'CST-409-081 fx_account_mapping: only PENDING -> APPROVED/REJECTED decision is allowed'
      USING ERRCODE = 'check_violation';
  END IF;
  RETURN NEW;
END $$;
