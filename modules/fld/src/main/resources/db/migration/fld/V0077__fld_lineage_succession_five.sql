-- =====================================================================
-- V0077 — 결함 계보 승계 상태 5종 (05 FSD BR-FLD-005 · A6.2 원문 확인 2026-12-03, docs/DEFECT_LINEAGE_RULES.md)
--   원문: "이전 회차 결함은 이번 회차에서 상태 {PROGRESSED, UNCHANGED, REPAIRED, DISAPPEARED, INACCESSIBLE} 중 하나를
--         반드시 가져야 한다." (Notion 「05. 현장조사 앱 (FLD)」 3fa6585b-e6ea-8102-8f3f-c3405af599c3)
--   * 연결(이전 결함 → 다음 결함)에 쓰는 상태: PROGRESSED · UNCHANGED · REPAIRED — 기존 fld.defect_lineage_event.
--   * 다음 결함이 없는 상태(carry): REPAIRED(보수되어 없음) · DISAPPEARED(미발견) · INACCESSIBLE(접근 불가, 사유 필수)
--     → 새 append-only 표 fld.defect_carry_event(이번 회차 · 이전 결함 단위) → 프로젝션 fld.defect_carry.
--   * V0061 의 RECURRED 는 설계 5종 밖이다. 이벤트는 append-only 라 옛 행을 고칠 수 없다 → 새 행만 막는다
--     (CHECK ... NOT VALID = 기존 행은 검사하지 않고 새 INSERT 만 검사). 프로젝션 표는 옛 이벤트를 다시 읽으므로 RECURRED 를 계속 받는다.
--   권한은 기존 fld:lineage:link(PM · ENG, PROJECT) 를 그대로 쓴다. 데이터는 합성값만.
-- =====================================================================

ALTER TABLE fld.defect_lineage_event
  ADD CONSTRAINT ck_lineage_succession_link3
  CHECK (succession IS NULL OR succession IN ('PROGRESSED','UNCHANGED','REPAIRED')) NOT VALID;

COMMENT ON COLUMN fld.defect_lineage_event.succession IS
  '연결 승계 상태 PROGRESSED · UNCHANGED · REPAIRED (05 FSD BR-FLD-005). RECURRED 는 V0061 옛 값(설계 5종 밖, 새로 쓰지 않음 — V0077)';

CREATE TABLE fld.defect_carry_event (
  seq            bigserial PRIMARY KEY,
  event_id       uuid NOT NULL UNIQUE,
  event_type     varchar(10) NOT NULL CHECK (event_type IN ('SET','CLEARED')),
  building_id    uuid NOT NULL REFERENCES fac.building(id),
  round_id       uuid NOT NULL REFERENCES fld.survey_round(id),   -- 이번 회차(이전 결함을 다시 확인한 회차)
  prev_defect_id uuid NOT NULL,                                   -- 먼저 관측된 결함(이전 회차)
  status         varchar(12) CHECK (status IN ('REPAIRED','DISAPPEARED','INACCESSIBLE')),
  reason         text,
  actor_id       uuid NOT NULL,
  at             timestamptz NOT NULL,
  CONSTRAINT ck_carry_status CHECK ((event_type = 'SET') = (status IS NOT NULL)),
  -- 접근 불가(A6.2 "접근 불가(사유)") · 해제(CLEARED) 는 사유 5자 이상
  CONSTRAINT ck_carry_reason CHECK ((event_type = 'SET' AND status <> 'INACCESSIBLE')
                                    OR length(trim(coalesce(reason, ''))) >= 5)
);
CREATE INDEX ix_carry_event_building ON fld.defect_carry_event (building_id, seq);
CREATE INDEX ix_carry_event_round ON fld.defect_carry_event (round_id, seq);
CREATE TRIGGER trg_carry_event_append_only BEFORE UPDATE OR DELETE ON fld.defect_carry_event
  FOR EACH ROW EXECUTE FUNCTION fld.forbid_mutation();
CREATE TRIGGER trg_carry_event_no_truncate BEFORE TRUNCATE ON fld.defect_carry_event
  FOR EACH STATEMENT EXECUTE FUNCTION fld.forbid_mutation();

-- 프로젝션: (이번 회차, 이전 결함) 하나에 상태 하나. 이벤트를 seq 순으로 다시 읽어 만든다(재구축 API 와 같은 결과)
CREATE TABLE fld.defect_carry (
  round_id       uuid NOT NULL,
  prev_defect_id uuid NOT NULL,
  building_id    uuid NOT NULL REFERENCES fac.building(id),
  status         varchar(12) NOT NULL CHECK (status IN ('REPAIRED','DISAPPEARED','INACCESSIBLE')),
  reason         text,
  set_seq        bigint NOT NULL,
  set_by         uuid NOT NULL,
  set_at         timestamptz NOT NULL,
  PRIMARY KEY (round_id, prev_defect_id)
);
CREATE INDEX ix_carry_building ON fld.defect_carry (building_id);
CREATE INDEX ix_carry_prev ON fld.defect_carry (prev_defect_id);
