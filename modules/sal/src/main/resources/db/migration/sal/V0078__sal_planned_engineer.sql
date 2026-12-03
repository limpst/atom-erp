-- =====================================================================
-- V0078 — SAL 제안 기술자(plannedEngineers, 설계 01 B5.2 · BR-SAL-011, 묶음 O 2026-12-03)
--   제안서에 적은 기술자(직원 · 역할(책임/참여) · 제안 등급 · 투입률 · 기간)를 영업기회 단위로 저장한다.
--   계약 서명(:sign) 때 이 명단을 HRQ 투입 가능성 검사(hrq::api AssignmentFeasibilityQuery)에 넘겨
--   지명 기술자 검사(퇴사 · 동시 수행 한도 · 투입률 100/150 %)가 실제로 돈다.
--   - 견적이 아니라 영업기회에 둔다: 견적은 발행 뒤 불변(트리거)이고 버전이 바뀌지만 제안 인력은 같은 영업 건의 것이다.
--   - 명단은 통째로 바꾼다(PUT, If-Match = staffing_plan.version). 계약 완료 · 실주 · 중단 기회는 바꿀 수 없다(SAL-409-021, 서비스).
--   - 책임기술자는 기회당 1명(HRQ ux_alloc_responsible 과 같은 규칙).
--   합성 데이터만. 등급 코드는 견적 산출내역과 같은 SAL 대가 등급(HRQ 등급 대응은 어댑터, ⚠️ 코드표 확정 전 가정).
-- =====================================================================

-- 기회당 1행 — 명단 전체의 버전(If-Match) · 마지막 수정자
CREATE TABLE sal.staffing_plan (
  opportunity_id uuid PRIMARY KEY REFERENCES sal.opportunity(id),
  updated_at     timestamptz NOT NULL DEFAULT now(),
  updated_by     uuid NOT NULL,
  version        bigint NOT NULL DEFAULT 0
);

CREATE TABLE sal.planned_engineer (
  id             uuid PRIMARY KEY,
  opportunity_id uuid NOT NULL REFERENCES sal.staffing_plan(opportunity_id) ON DELETE CASCADE,
  seq            int NOT NULL CHECK (seq > 0),
  employee_id    uuid NOT NULL REFERENCES core.employee(id),
  role           varchar(12) NOT NULL CHECK (role IN ('RESPONSIBLE','PARTICIPANT')),
  grade          varchar(15) NOT NULL CHECK (grade IN ('SPECIAL','ADVANCED','INTERMEDIATE','BEGINNER')),
  ratio          numeric(4,2) NOT NULL DEFAULT 1.00 CHECK (ratio > 0 AND ratio <= 1.50),   -- HRQ LoadRule 상한 150 %
  from_date      date,
  to_date        date,
  note           varchar(300),
  CONSTRAINT ux_planned_engineer_seq UNIQUE (opportunity_id, seq),
  CONSTRAINT ux_planned_engineer_emp UNIQUE (opportunity_id, employee_id),
  -- 기간은 둘 다 비우거나(= 계약 기간) 둘 다 넣는다
  CONSTRAINT ck_planned_engineer_period CHECK ((from_date IS NULL) = (to_date IS NULL) AND (to_date IS NULL OR to_date >= from_date))
);
CREATE UNIQUE INDEX ux_planned_engineer_resp ON sal.planned_engineer (opportunity_id) WHERE role = 'RESPONSIBLE';
CREATE INDEX ix_planned_engineer_emp ON sal.planned_engineer (employee_id);

-- SAL 세부 권한(8.2 매트릭스 밖) — 모두 ALL 범위(영업기회 단위 · 프로젝트 생성 전이라 PROJECT 범위를 쓸 수 없음)
--   read  = 명단 · 지명 후보 · 충돌 미리보기
--   write = 명단 바꾸기(SALES · PM, 2026-12-03 사용자 지정)
INSERT INTO core.role_permission(role, permission, scope) VALUES
 ('SALES',   'sal:planned-engineer:read', 'ALL'), ('PM',    'sal:planned-engineer:read', 'ALL'),
 ('EXEC',    'sal:planned-engineer:read', 'ALL'), ('ADMIN', 'sal:planned-engineer:read', 'ALL'),
 ('AUDITOR', 'sal:planned-engineer:read', 'ALL'),
 ('SALES',   'sal:planned-engineer:write', 'ALL'), ('PM',   'sal:planned-engineer:write', 'ALL');
