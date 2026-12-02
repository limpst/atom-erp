-- =====================================================================
-- V0069 — HRQ 장애인 표준사업장 고용 인증 유지 지표 (2026-12-03, 설계 03 Step 14 일부 · BR-HRQ-010)
--   * disability_profile : 장애 정보(민감정보) — 중증/경증 · 인정 기간. 조회는 최소 권한 + VIEW_PII 감사(서비스)
--   * wage_month         : 월 지급 임금 · 지급 시간(최저임금 이상 지급 확인용, 더존 연동 전 수기 · 합성)
--   * standard_workplace_rule : 요건 수치 — 시행일이 있는 규칙 행. 법령 원문 확인 전이라 verified=false(⚠️ 확인 필요)
--   권한: 지표(집계, 개인 식별 없음) hrq:standard-workplace:read = EXEC · ADMIN · AUDITOR (ALL)
--         개인별 명단(이름 가림 · 장애 정도) hrq:disability:read = ADMIN · AUDITOR (ALL) — 조회마다 VIEW_PII
-- =====================================================================

CREATE TABLE hrq.disability_profile (
  employee_id    uuid PRIMARY KEY REFERENCES hrq.employee(id),
  severity       varchar(6) NOT NULL CHECK (severity IN ('SEVERE', 'MILD')),   -- 중증 · 경증
  recognized_on  date NOT NULL,
  valid_to       date,
  created_at     timestamptz NOT NULL DEFAULT now(), created_by uuid NOT NULL,
  updated_at     timestamptz NOT NULL DEFAULT now(), updated_by uuid NOT NULL,
  CONSTRAINT ck_disability_period CHECK (valid_to IS NULL OR valid_to >= recognized_on)
);

CREATE TABLE hrq.wage_month (
  employee_id      uuid NOT NULL REFERENCES hrq.employee(id),
  year_month       char(6) NOT NULL CHECK (year_month ~ '^\d{4}(0[1-9]|1[0-2])$'),
  paid_amount      numeric(14, 0) NOT NULL CHECK (paid_amount >= 0),   -- 원
  paid_hours       numeric(6, 1) NOT NULL CHECK (paid_hours > 0),      -- 소정 근로 + 유급 시간
  min_wage_exempt  boolean NOT NULL DEFAULT false,                     -- 최저임금 적용 제외 인가(⚠️ 별도 확인)
  created_at       timestamptz NOT NULL DEFAULT now(), created_by uuid NOT NULL,
  PRIMARY KEY (employee_id, year_month)
);

CREATE TABLE hrq.standard_workplace_rule (
  code            varchar(40) NOT NULL CHECK (code IN ('MIN_DISABLED_COUNT', 'MIN_DISABLED_RATIO',
                                                       'MIN_SEVERE_SHARE', 'MIN_WAGE_HOURLY')),
  effective_from  date NOT NULL,
  value           numeric(14, 4) NOT NULL CHECK (value >= 0),
  unit            varchar(10) NOT NULL CHECK (unit IN ('PERSON', 'RATIO', 'KRW_HOUR')),
  verified        boolean NOT NULL DEFAULT false,
  source_note     text NOT NULL,
  PRIMARY KEY (code, effective_from)
);

-- ⚠️ 확인 필요: 장애인고용촉진 및 직업재활법 · 시행령(표준사업장 기준) · 최저임금 고시 원문 대조 전 값. verified=false 로 둔다.
INSERT INTO hrq.standard_workplace_rule(code, effective_from, value, unit, verified, source_note) VALUES
 ('MIN_DISABLED_COUNT', DATE '2020-01-01', 10,      'PERSON',   false, '⚠️ 확인 필요 — 장애인 근로자 최소 인원(시행령 표준사업장 기준 추정값)'),
 ('MIN_DISABLED_RATIO', DATE '2020-01-01', 0.3000,  'RATIO',    false, '⚠️ 확인 필요 — 상시근로자 중 장애인 비율(추정값)'),
 ('MIN_SEVERE_SHARE',   DATE '2020-01-01', 0.5000,  'RATIO',    false, '⚠️ 확인 필요 — 장애인 근로자 중 중증 비율(추정값)'),
 ('MIN_WAGE_HOURLY',    DATE '2025-01-01', 10030,   'KRW_HOUR', false, '⚠️ 확인 필요 — 2025 최저임금 시간급(고시 대조 전)'),
 ('MIN_WAGE_HOURLY',    DATE '2026-01-01', 10320,   'KRW_HOUR', false, '⚠️ 확인 필요 — 2026 최저임금 시간급(고시 대조 전)');

INSERT INTO core.role_permission(role, permission, scope) VALUES
 ('EXEC', 'hrq:standard-workplace:read', 'ALL'), ('ADMIN', 'hrq:standard-workplace:read', 'ALL'),
 ('AUDITOR', 'hrq:standard-workplace:read', 'ALL'),
 ('ADMIN', 'hrq:disability:read', 'ALL'), ('AUDITOR', 'hrq:disability:read', 'ALL');
