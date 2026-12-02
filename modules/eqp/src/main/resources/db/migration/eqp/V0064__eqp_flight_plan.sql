-- =====================================================================
-- V0064 — EQP 드론 비행계획 · 승인 상태 기계 (Notion 설계 아이디어 G "드론 점검 파이프라인", 2026-12-03)
--   비행계획(현장 · 시설물 · 일시 · 고도 · 비행 구역 · 조종자 · 기체) 등록 → 사전 검사
--   (조종자 자격 PilotQualificationPort · 기체 검교정 CalibrationValidityPort · 보험 · 관할 기관 비행승인 · 예약 · 반출)
--   → 상태 기계 DRAFT → SUBMITTED → APPROVED / REJECTED → COMPLETED(비행 기록) · CANCELLED.
--   관할 기관 비행승인은 사람이 승인번호 · 기간을 입력한다(외부 API 호출 없음) — 입력하면 기존 eqp.flight_approval 행을 만든다.
--   비행 기록은 기존 eqp.flight_log(append-only)를 쓰고, 계획은 그 행을 가리킨다.
--   ⚠️ 고도 상한(기본 150 m)은 예시 규칙 — 항공안전법 · 관할 기관 조건 확인 필요. 데이터는 합성값만.
-- =====================================================================

CREATE TABLE eqp.flight_plan (
  id                     uuid PRIMARY KEY,
  equipment_id           uuid NOT NULL REFERENCES eqp.drone_profile(equipment_id),
  project_id             uuid NOT NULL REFERENCES core.project(id),
  site_name              varchar(200) NOT NULL CHECK (length(btrim(site_name)) > 0),   -- 현장
  facility_id            uuid,                                   -- fac.building 논리 참조(모듈 경계 — FK 없음)
  facility_name          varchar(200),                           -- 시설물 표시명
  purpose                varchar(500),
  planned_from           timestamptz NOT NULL,
  planned_to             timestamptz NOT NULL,
  max_alt_m              numeric(6,1) NOT NULL CHECK (max_alt_m > 0),
  area                   jsonb NOT NULL,                         -- [[lng,lat], …] 외곽 링(WGS84)
  pilot_id               uuid NOT NULL,
  reservation_id         uuid REFERENCES eqp.reservation(id),
  status                 varchar(12) NOT NULL DEFAULT 'DRAFT',
  -- 관할 기관 비행승인(사람이 입력)
  authority_name         varchar(100),
  authority_approval_no  varchar(50),
  authority_valid_from   timestamptz,
  authority_valid_to     timestamptz,
  photo_permit_no        varchar(50),
  flight_approval_id     uuid REFERENCES eqp.flight_approval(id),
  flight_log_id          uuid UNIQUE REFERENCES eqp.flight_log(id),
  last_check             jsonb,                                  -- 마지막 제출 · 승인 때 검사 결과
  submitted_by           uuid,
  submitted_at           timestamptz,
  decided_by             uuid,
  decided_at             timestamptz,
  decision_reason        text,
  version                bigint NOT NULL DEFAULT 0,
  created_by             uuid NOT NULL,
  created_at             timestamptz NOT NULL DEFAULT now(),
  updated_at             timestamptz NOT NULL DEFAULT now(),
  CONSTRAINT ck_fp_status CHECK (status IN ('DRAFT','SUBMITTED','APPROVED','REJECTED','COMPLETED','CANCELLED')),
  CONSTRAINT ck_fp_period CHECK (planned_to > planned_from),
  CONSTRAINT ck_fp_area CHECK (jsonb_typeof(area) = 'array' AND jsonb_array_length(area) >= 3),
  CONSTRAINT ck_fp_authority_period CHECK (authority_valid_to IS NULL OR authority_valid_from IS NULL
                                           OR authority_valid_to > authority_valid_from),
  -- 승인 · 비행 완료는 관할 기관 승인 기록이 있어야 한다
  CONSTRAINT ck_fp_authority_required CHECK (status NOT IN ('SUBMITTED','APPROVED','COMPLETED') OR flight_approval_id IS NOT NULL),
  CONSTRAINT ck_fp_completed_log CHECK (status <> 'COMPLETED' OR flight_log_id IS NOT NULL),
  -- 4-eyes: 승인자 ≠ 작성자 · 조종자 (서비스 검사 403 EQP-403-006 와 같은 규칙)
  CONSTRAINT ck_fp_4eyes CHECK (status NOT IN ('APPROVED','COMPLETED') OR
                                (decided_by IS NOT NULL AND decided_by <> created_by AND decided_by <> pilot_id)),
  CONSTRAINT ck_fp_reject_reason CHECK (status <> 'REJECTED' OR length(btrim(coalesce(decision_reason, ''))) >= 2)
);
CREATE INDEX ix_flight_plan_project ON eqp.flight_plan (project_id, planned_from DESC);
CREATE INDEX ix_flight_plan_equipment ON eqp.flight_plan (equipment_id, planned_from DESC);

-- 상태 이력(append-only)
CREATE TABLE eqp.flight_plan_event (
  id           bigserial PRIMARY KEY,
  plan_id      uuid NOT NULL REFERENCES eqp.flight_plan(id),
  action       varchar(20) NOT NULL,
  from_status  varchar(12),
  to_status    varchar(12) NOT NULL,
  actor_id     uuid NOT NULL,
  detail       jsonb,
  at           timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX ix_flight_plan_event_plan ON eqp.flight_plan_event (plan_id, id);
CREATE TRIGGER trg_flight_plan_event_append_only BEFORE UPDATE OR DELETE ON eqp.flight_plan_event
  FOR EACH ROW EXECUTE FUNCTION eqp.forbid_mutation();
CREATE TRIGGER trg_flight_plan_event_no_truncate BEFORE TRUNCATE ON eqp.flight_plan_event
  FOR EACH STATEMENT EXECUTE FUNCTION eqp.forbid_mutation();

-- EQP 세부 권한(8.2 매트릭스 밖)
--   read    = 비행계획 · 검사 결과 · 이력 조회 (ALL — 기존 eqp:flight:read 와 같은 역할)
--   write   = 등록 · 관할 기관 승인 입력 · 제출 · 취소 · 비행 기록(PM · ENG 는 투입 프로젝트만 — 서비스 EqpAccess)
--   approve = 내부 승인 · 반려(PM 은 투입 프로젝트만, 승인자 ≠ 작성자 · 조종자)
INSERT INTO core.role_permission(role, permission, scope) VALUES
 ('EXEC',  'eqp:flight-plan:read', 'ALL'), ('PM', 'eqp:flight-plan:read', 'ALL'), ('ENG', 'eqp:flight-plan:read', 'ALL'),
 ('QA',    'eqp:flight-plan:read', 'ALL'), ('ADMIN', 'eqp:flight-plan:read', 'ALL'),
 ('PM',    'eqp:flight-plan:write', 'PROJECT'), ('ENG', 'eqp:flight-plan:write', 'PROJECT'),
 ('ADMIN', 'eqp:flight-plan:write', 'ALL'),
 ('PM',    'eqp:flight-plan:approve', 'PROJECT'), ('ADMIN', 'eqp:flight-plan:approve', 'ALL');
