-- =====================================================================
-- V0076 — 드론 비행계획 사전 검사의 법령 기준값 표 (묶음 M, 2026-12-03)
--   V0064 의 고도 상한 "150 m ⚠️ 예시 규칙"(설정값 atom.eqp.drone.altitude-limit-m)을 시행일별 규칙 행으로 옮긴다.
--   원문: 항공안전법(현행 2026-11-13 시행판) 제127조 · 제129조, 항공안전법 시행규칙(현행 2026-11-20 시행판 · 2020-02-28 판 대조)
--         제308조 · 제310조 · 제312조의2. law.go.kr 에서 받은 판 본문을 읽고 대조했다. 확인일 2026-12-03.
--   조종자 자격(초경량비행장치 조종자 증명 1~4종)은 HRQ V0071(시행규칙 제306조 · 고시 제2025-185호)이 맡는다 — 여기 넣지 않는다.
--   최종 확인은 사람(QA · 법무 · 드론 운영 담당)이 한다. 문서 docs/DRONE_FLIGHT_RULES.md.
--   ⚠️ 잣대 변경: 고도 판정이 "≤ 150 m 통과" 에서 "< 150 m 통과" 로 바뀐다 — 법 제127조제3항제1호는 그 고도 "이상" 비행을
--     비행승인 대상으로 둔다. 150.0 m 계획은 이제 막힌다. 판정 변화는 성과가 아니라 규칙 정정이다.
-- =====================================================================

CREATE TABLE eqp.flight_rule (
  id                  uuid PRIMARY KEY,
  rule_code           varchar(40) NOT NULL,
  value_num           numeric(10,2),                       -- 숫자 기준이 없으면 NULL(판정 없이 안내만)
  unit                varchar(10),
  check_code          varchar(40),                         -- 이 값을 쓰는 사전 검사(FlightPlanRules.Check.code). NULL = 안내
  description         varchar(500) NOT NULL,
  source_text         varchar(500),                        -- 원문 표현
  source_url          varchar(500),
  source_article      varchar(300),
  source_effective_on date,                                -- 대조한 원문 판의 시행일
  effective_from      date NOT NULL,
  effective_to        date,
  verified            boolean NOT NULL DEFAULT false,
  verified_on         date,
  CONSTRAINT ck_flight_rule_period CHECK (effective_to IS NULL OR effective_to > effective_from),
  CONSTRAINT ck_flight_rule_verified CHECK (NOT verified OR (source_url IS NOT NULL AND source_article IS NOT NULL
                                             AND source_effective_on IS NOT NULL AND verified_on IS NOT NULL)),
  CONSTRAINT ck_flight_rule_unit CHECK (value_num IS NULL OR unit IS NOT NULL),
  CONSTRAINT flight_rule_excl EXCLUDE USING gist (
    rule_code WITH =, daterange(effective_from, coalesce(effective_to, 'infinity'::date), '[)') WITH &&)
);

INSERT INTO eqp.flight_rule(id, rule_code, value_num, unit, check_code, description, source_text, source_url, source_article,
                            source_effective_on, effective_from, verified, verified_on)
VALUES
 (core.uuid_generate_v7(), 'ALTITUDE_APPROVAL_M', 150, 'm', 'ALTITUDE_LIMIT',
  '이 고도 이상 비행은 국토교통부장관 비행승인 대상. 기준면: 사람 · 건축물 밀집 지역은 기체 중심 수평 150 m 안 가장 높은 장애물 상단, '
  || '그 밖은 지표면 · 수면 · 물건 상단. 계획 최대 고도는 이 기준면에서 잰 값으로 적는다',
  '사람 또는 건축물이 밀집된 지역: 해당 초경량비행장치를 중심으로 수평거리 150미터(500피트) 범위 안에 있는 가장 높은 장애물의 상단에서 150미터 / '
  || '제1호 외의 지역: 지표면ㆍ수면 또는 물건의 상단에서 150미터',
  'https://www.law.go.kr/LSW/lsInfoP.do?lsiSeq=292005', '항공안전법 제127조제3항제1호 · 시행규칙 제308조제5항',
  DATE '2020-02-28', DATE '2020-02-28', true, DATE '2026-12-03'),
 (core.uuid_generate_v7(), 'CONTROLLED_OR_PROHIBITED_AREA', NULL, NULL, NULL,
  '관제권 · 비행금지구역 안 비행은 고도 · 무게와 상관없이 비행승인 대상(관할 기관 승인번호 입력 = 사전 검사 AUTHORITY_APPROVAL)',
  '법 제127조제3항제2호에서 "국토교통부령으로 정하는 구역"이란 별표 23 제2호에 따른 관제공역 중 관제권과 통제공역 중 비행금지구역을 말한다',
  'https://www.law.go.kr/LSW/lsInfoP.do?lsiSeq=292005', '항공안전법 제127조제3항제2호 · 시행규칙 제308조제6항',
  DATE '2020-02-28', DATE '2020-02-28', true, DATE '2026-12-03'),
 (core.uuid_generate_v7(), 'RESTRICTED_AREA_EXEMPT_MTOW_KG', 25, 'kg', NULL,
  '최대이륙중량 25 kg 이하 무인동력비행장치는 초경량비행장치 비행제한공역 비행승인(법 제127조제2항) 대상에서 빠진다. '
  || '150 m 이상 · 관제권 · 비행금지구역 비행승인(제127조제3항)은 그대로 받는다',
  '다음 각 목의 어느 하나에 해당하는 무인비행장치 가. 최대이륙중량이 25킬로그램 이하인 무인동력비행장치',
  'https://www.law.go.kr/LSW/lsInfoP.do?lsiSeq=292005', '항공안전법 제127조제2항 · 시행규칙 제308조제1항제4호가목',
  DATE '2020-02-28', DATE '2020-02-28', true, DATE '2026-12-03'),
 (core.uuid_generate_v7(), 'NIGHT_FLIGHT_PROHIBITED', NULL, NULL, NULL,
  '일몰 후부터 일출 전까지 야간 비행 금지. 무인비행장치는 특별비행승인(법 제129조제5항 · 시행규칙 제312조의2)을 받으면 그 범위에서 비행',
  '일몰 후부터 일출 전까지의 야간에 비행하는 행위',
  'https://www.law.go.kr/LSW/lsInfoP.do?lsiSeq=292005', '시행규칙 제310조제1항제6호 · 법 제129조제5항 · 시행규칙 제312조의2',
  DATE '2020-02-28', DATE '2020-02-28', true, DATE '2026-12-03'),
 (core.uuid_generate_v7(), 'VISUAL_LINE_OF_SIGHT', NULL, NULL, NULL,
  '무인비행장치는 육안으로 확인할 수 있는 범위에서 조종. 육안 밖 비행은 특별비행승인(법 제129조제5항 · 시행규칙 제312조의2) 대상',
  '무인비행장치 조종자는 해당 무인비행장치를 육안으로 확인할 수 있는 범위에서 조종하여야 한다',
  'https://www.law.go.kr/LSW/lsInfoP.do?lsiSeq=292005', '시행규칙 제310조제4항 · 제312조의2제1항',
  DATE '2020-02-28', DATE '2020-02-28', true, DATE '2026-12-03');
