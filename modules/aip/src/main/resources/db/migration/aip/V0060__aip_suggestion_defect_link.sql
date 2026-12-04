-- =====================================================================
-- V0060 — AI 균열 검토 화면(Flutter "AI 균열 검토", 설계 11 SCR-AIP-01 · A6.2) 의 결함 초안 연결
--   · aip.suggestion.confirmed_defect_id(V0031 부터 있던 열, 지금까지 채우는 경로 없음)를 "수락 · 수정된 제안 → FLD 결함 초안"
--     연결에 쓴다. 결함 초안 자체는 앱이 FLD 동기화(push DefectCreated · DefectMeasured method=AI)로 만들고,
--     ERP 는 그 결함 id 를 제안에 한 번만 기록한다(aip 는 fld 를 참조하지 않는다 — 모듈 의존 방향 유지).
--   · DB 규칙: 연결은 ACCEPTED · MODIFIED 제안에만, 한 번 기록한 결함 id 는 바꾸거나 지울 수 없다.
--   · 권한은 기존 aip:suggestion:read · update 를 쓴다(새 권한 없음).
-- =====================================================================

CREATE FUNCTION aip.fn_suggestion_defect_link_guard() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  IF OLD.confirmed_defect_id IS NOT NULL AND NEW.confirmed_defect_id IS DISTINCT FROM OLD.confirmed_defect_id THEN
    RAISE EXCEPTION 'AIP_DEFECT_LINK_IMMUTABLE: 제안에 연결한 결함은 바꿀 수 없음';
  END IF;
  IF OLD.confirmed_defect_id IS NULL AND NEW.confirmed_defect_id IS NOT NULL
     AND NEW.status NOT IN ('ACCEPTED', 'MODIFIED') THEN
    RAISE EXCEPTION 'AIP_DEFECT_LINK_UNDECIDED: 수락 · 수정된 제안만 결함 초안에 연결 (BR-AIP-001)';
  END IF;
  RETURN NEW;
END $$;

CREATE TRIGGER trg_suggestion_defect_link BEFORE UPDATE OF confirmed_defect_id ON aip.suggestion
  FOR EACH ROW EXECUTE FUNCTION aip.fn_suggestion_defect_link_guard();

CREATE INDEX ix_sugg_confirmed_defect ON aip.suggestion (confirmed_defect_id) WHERE confirmed_defect_id IS NOT NULL;
