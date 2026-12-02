-- =====================================================================
-- V0062 — SAL 점검 주기 기반 자동 영업 (Notion 설계 차별화 C, 2026-12-03)
--   FAC 점검주기 엔진이 계산한 도래(fac.inspection_due, fac::api FacDueOutlookApi)에서
--   "미리보기 기간(기본 6개월) 안에 점검이 도래하는 시설물"을 영업기회(LEAD, source = DUE_SOON)로 자동 등록한다.
--   멱등 키 = {buildingId}:{inspectionType}:{dueDate} — 기존 ux_opp_due(점검 도래 리드 중복 방지)와 같은 업무 키.
--   제외: 같은 시설물의 진행 중 영업기회 · 수주(WON) · 진행 중 계약 · FAC 도래 상태 CONTRACTED.
--   등록 근거(마지막 점검일 · 등급 · 주기 · 도래일 · 자사 실적)를 due_auto_lead 에 남긴다.
--   ⚠️ 주기 규칙(V0006)은 예시 값 — 법령 최신본 확인 필요. 데이터는 합성값만.
-- =====================================================================

-- 설정 1행(id = 1). on/off · 미리보기 기간(개월) · 대상 점검 종류
CREATE TABLE sal.due_auto_lead_setting (
  id                smallint PRIMARY KEY DEFAULT 1 CHECK (id = 1),
  enabled           boolean NOT NULL DEFAULT false,  -- 2026-12-03 사용자 결정: 기본 꺼짐(주기 규칙 시드가 예시 값 · 첫 실행에 리드가 몰리는 것 방지)
  lookahead_months  smallint NOT NULL DEFAULT 6 CHECK (lookahead_months BETWEEN 1 AND 24),
  inspection_types  varchar(20)[] NOT NULL DEFAULT '{REGULAR,DETAILED,PRECISION_DIAG,BMA_CHECK}',
  updated_at        timestamptz NOT NULL DEFAULT now(),
  updated_by        uuid,
  version           bigint NOT NULL DEFAULT 0,
  CONSTRAINT ck_due_auto_types CHECK (
    cardinality(inspection_types) > 0
    AND inspection_types <@ ARRAY['REGULAR','DETAILED','PRECISION_DIAG','BMA_CHECK']::varchar(20)[])
);
INSERT INTO sal.due_auto_lead_setting(id) VALUES (1);

-- 실행 기록(정기 · 수동). 판정 건수만 남긴다(미리보기는 기록하지 않음)
CREATE TABLE sal.due_auto_lead_run (
  id                 uuid PRIMARY KEY,
  trigger_type       varchar(10) NOT NULL CHECK (trigger_type IN ('SCHEDULE','MANUAL')),
  enabled            boolean NOT NULL,
  window_from        date NOT NULL,
  window_to          date NOT NULL,
  lookahead_months   smallint NOT NULL,
  candidates         int NOT NULL DEFAULT 0,
  created            int NOT NULL DEFAULT 0,
  enriched           int NOT NULL DEFAULT 0,
  skipped_open       int NOT NULL DEFAULT 0,
  skipped_contracted int NOT NULL DEFAULT 0,
  skipped_duplicate  int NOT NULL DEFAULT 0,
  skipped_type       int NOT NULL DEFAULT 0,
  started_at         timestamptz NOT NULL,
  finished_at        timestamptz,
  actor_id           uuid NOT NULL,
  CONSTRAINT ck_due_auto_window CHECK (window_to >= window_from)
);
CREATE INDEX ix_due_auto_run_started ON sal.due_auto_lead_run (started_at DESC);

-- 자동 등록 근거 — 영업기회 1건당 1행(append-only 성격, 행 삭제 없음)
CREATE TABLE sal.due_auto_lead (
  id                   uuid PRIMARY KEY,
  idempotency_key      varchar(120) NOT NULL UNIQUE,   -- {buildingId}:{inspectionType}:{dueDate}
  opportunity_id       uuid NOT NULL UNIQUE REFERENCES sal.opportunity(id),
  run_id               uuid REFERENCES sal.due_auto_lead_run(id),
  origin               varchar(10) NOT NULL CHECK (origin IN ('CREATED','ENRICHED')),  -- ENRICHED = 기존 D-180 리드에 근거 보강
  building_id          uuid NOT NULL,                  -- fac.building (논리 FK, 모듈 경계)
  client_id            uuid REFERENCES core.client(id),
  inspection_type      varchar(20) NOT NULL,
  due_date             date NOT NULL,
  days_left            int NOT NULL,
  lookahead_months     smallint NOT NULL,
  base_date            date,
  basis_from           varchar(20),
  due_basis            varchar(20),
  last_inspected_on    date,
  last_inspection_type varchar(20),
  grade                char(1),
  grade_performed_on   date,
  law_code             varchar(20),
  facility_class       varchar(10),
  rule_code            varchar(40),
  cycle_months         smallint,
  legal_reference      varchar(300),
  atom_performed_count int NOT NULL DEFAULT 0,
  last_atom_performed_on date,
  past_contracts       int NOT NULL DEFAULT 0,
  relation             varchar(10) NOT NULL CHECK (relation IN ('REPEAT','NEW')),
  reason               text NOT NULL,
  evidence             jsonb NOT NULL,
  created_at           timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX ix_due_auto_lead_building ON sal.due_auto_lead (building_id);
CREATE INDEX ix_due_auto_lead_due ON sal.due_auto_lead (due_date);

-- SAL 세부 권한(8.2 매트릭스 밖) — 모두 ALL 범위
--   read      = 설정 · 실행 기록 · 미리보기 조회
--   run       = 지금 실행(수동 등록)
--   configure = on/off · 미리보기 기간 · 대상 점검 종류 변경
INSERT INTO core.role_permission(role, permission, scope) VALUES
 ('SALES',    'sal:due-lead:read', 'ALL'), ('EXEC', 'sal:due-lead:read', 'ALL'),
 ('ADMIN',    'sal:due-lead:read', 'ALL'), ('AUDITOR', 'sal:due-lead:read', 'ALL'),
 ('SYSADMIN', 'sal:due-lead:read', 'ALL'),
 ('SALES',    'sal:due-lead:run', 'ALL'), ('EXEC', 'sal:due-lead:run', 'ALL'), ('SYSADMIN', 'sal:due-lead:run', 'ALL'),
 ('EXEC',     'sal:due-lead:configure', 'ALL'), ('SYSADMIN', 'sal:due-lead:configure', 'ALL');
