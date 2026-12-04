-- =====================================================================
-- V0061 — 결함 계보(defect lineage): 같은 균열을 점검 회차마다 잇는다 (설계 05 Step 12 일부 · 보고서 "진행성 판단" 근거)
--   * 소유 모듈 = FLD: 05_FLD P4-4 가 defect_lineage 를 FLD 마이그레이션으로 정했고, FAC 는 fld 를 참조할 수 없다
--     (ModularityTests: FAC · CST → fld 0건, fld → fac::api 만). 결함 · 측정 · 회차가 모두 fld 에 있다.
--   * 덮어쓰지 않는 이벤트 누적: 진실의 원천은 defect_lineage_event(append-only, UPDATE · DELETE · TRUNCATE 예외 트리거).
--     defect_lineage 는 이벤트를 seq 순으로 다시 읽어 만드는 프로젝션(재구축 API 로 언제든 같은 결과).
--   * 설계와 다른 점: 05_FLD 는 앱 op(DefectLineageLinked)를 defect_event 에 넣는 안이다. 이번에는 동기화 · 리듀서(다른 작업 범위)를
--     건드리지 않으려고 별도 이벤트 표로 두었다 — 오프라인 앱 연결은 후속.
--   * 승계 상태 4종(PROGRESSED · UNCHANGED · REPAIRED · RECURRED, 신규 NEW 는 연결 없음) ⚠️ 05 FSD 5종 원문 확인 필요.
-- =====================================================================

CREATE TABLE fld.defect_lineage_event (
  seq            bigserial PRIMARY KEY,
  event_id       uuid NOT NULL UNIQUE,
  event_type     varchar(10) NOT NULL CHECK (event_type IN ('LINKED','UNLINKED')),
  building_id    uuid NOT NULL REFERENCES fac.building(id),
  prev_defect_id uuid NOT NULL,                                   -- 먼저 관측된 결함(이전 회차)
  next_defect_id uuid NOT NULL,                                   -- 나중 관측된 결함(이번 회차)
  succession     varchar(12) CHECK (succession IN ('PROGRESSED','UNCHANGED','REPAIRED','RECURRED')),
  match_score    numeric(4,3) CHECK (match_score IS NULL OR match_score BETWEEN 0 AND 1),
  reason         text,
  actor_id       uuid NOT NULL,
  at             timestamptz NOT NULL,
  CONSTRAINT ck_lineage_distinct CHECK (prev_defect_id <> next_defect_id),
  CONSTRAINT ck_lineage_succession CHECK ((event_type = 'LINKED') = (succession IS NOT NULL)),
  CONSTRAINT ck_lineage_unlink_reason CHECK (event_type = 'LINKED' OR length(trim(coalesce(reason, ''))) >= 5)
);
CREATE INDEX ix_lineage_event_building ON fld.defect_lineage_event (building_id, seq);
CREATE INDEX ix_lineage_event_next ON fld.defect_lineage_event (next_defect_id, seq);
CREATE TRIGGER trg_lineage_event_append_only BEFORE UPDATE OR DELETE ON fld.defect_lineage_event
  FOR EACH ROW EXECUTE FUNCTION fld.forbid_mutation();
CREATE TRIGGER trg_lineage_event_no_truncate BEFORE TRUNCATE ON fld.defect_lineage_event
  FOR EACH STATEMENT EXECUTE FUNCTION fld.forbid_mutation();

-- 프로젝션: 이전 결함 → 다음 결함 1:1 (한 결함의 앞 · 뒤는 각각 하나)
CREATE TABLE fld.defect_lineage (
  next_defect_id uuid PRIMARY KEY,
  prev_defect_id uuid NOT NULL UNIQUE,
  building_id    uuid NOT NULL REFERENCES fac.building(id),
  succession     varchar(12) NOT NULL CHECK (succession IN ('PROGRESSED','UNCHANGED','REPAIRED','RECURRED')),
  match_score    numeric(4,3),
  linked_seq     bigint NOT NULL,
  linked_by      uuid NOT NULL,
  linked_at      timestamptz NOT NULL,
  CONSTRAINT ck_lineage_proj_distinct CHECK (prev_defect_id <> next_defect_id)
);
CREATE INDEX ix_lineage_building ON fld.defect_lineage (building_id);

-- 연결 · 해제 권한(조회는 fld:defect:read, 재구축은 fld:projection:rebuild 를 그대로 쓴다)
INSERT INTO core.role_permission(role, permission, scope) VALUES
 ('PM', 'fld:lineage:link', 'PROJECT'), ('ENG', 'fld:lineage:link', 'PROJECT');
