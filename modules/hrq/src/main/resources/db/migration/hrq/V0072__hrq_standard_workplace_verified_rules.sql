-- =====================================================================
-- V0072 — 장애인 표준사업장 요건 · 최저임금 법령 원문 대조 결과 (2026-12-03, 묶음 J). 결과 표: docs/STANDARD_WORKPLACE_RULES.md
--   확인한 값만 verified=true. 최종 확인은 사람이 한다(문서 §사람 확인).
--   근거: 장애인고용촉진 및 직업재활법 제2조제8호(고용노동부령 위임) → 시행규칙 제3조 · [별표 2](개정 2019-07-01).
--   * 장애인 근로자 10명 이상(제3조제1호)
--   * 장애인 = 상시 근로자수의 100분의 30 이상, 소수점 이하 버림(별표 2)
--   * 중증장애인 = 상시 근로자수 구간별: 100명 미만 15% / 100~300명 미만 10% + 5명 / 300명 이상 5% + 20명, 소수점 이하 버림(별표 2)
--     → V0069 의 MIN_SEVERE_SHARE("장애인 중 중증 비율 50%" 추정값)는 법령 구조(상시근로자 대비)와 달라 지운다. 계산은 MIN_SEVERE_COUNT_RATIO.
--   * 최저임금: 2025 10,030원(고용노동부 보도자료 2024-08-05, 고시 번호 미확인) · 2026 10,320원(고용노동부고시 제2025-47호)
-- =====================================================================

ALTER TABLE hrq.standard_workplace_rule
  ADD COLUMN headcount_min  int NOT NULL DEFAULT 0 CHECK (headcount_min >= 0),   -- 상시근로자 구간 시작(포함)
  ADD COLUMN headcount_max  int,                                                 -- 구간 끝(미포함, NULL = 상한 없음)
  ADD COLUMN plus_persons   int NOT NULL DEFAULT 0 CHECK (plus_persons >= 0),    -- 비율 인원에 더하는 명수
  ADD COLUMN source_url     varchar(500),
  ADD COLUMN article        varchar(300),                                        -- 조문(법령명 · 조 · 항 · 호)
  ADD COLUMN checked_on     date;                                                -- 원문 확인일

ALTER TABLE hrq.standard_workplace_rule DROP CONSTRAINT standard_workplace_rule_pkey;
ALTER TABLE hrq.standard_workplace_rule ADD PRIMARY KEY (code, effective_from, headcount_min);
ALTER TABLE hrq.standard_workplace_rule DROP CONSTRAINT standard_workplace_rule_code_check;
ALTER TABLE hrq.standard_workplace_rule ADD CONSTRAINT standard_workplace_rule_code_check
  CHECK (code IN ('MIN_DISABLED_COUNT', 'MIN_DISABLED_RATIO', 'MIN_SEVERE_SHARE', 'MIN_SEVERE_COUNT_RATIO', 'MIN_WAGE_HOURLY'));
ALTER TABLE hrq.standard_workplace_rule ADD CONSTRAINT ck_sw_headcount_band
  CHECK (headcount_max IS NULL OR headcount_max > headcount_min);
ALTER TABLE hrq.standard_workplace_rule ADD CONSTRAINT ck_sw_verified_source
  CHECK (NOT verified OR (source_url IS NOT NULL AND article IS NOT NULL AND checked_on IS NOT NULL));

-- 추정 시행일(2020-01-01) 행을 원문 값 · 시행일(별표 2 개정 2019-07-01)로 바꾼다 — 값은 원문과 같았다(10명 · 0.30)
UPDATE hrq.standard_workplace_rule
   SET effective_from = DATE '2019-07-01', verified = true, checked_on = DATE '2026-12-03',
       article = '장애인고용촉진 및 직업재활법 시행규칙 제3조제1호',
       source_url = 'https://www.law.go.kr/법령/장애인고용촉진및직업재활법시행규칙/제3조',
       source_note = '장애인 근로자 수가 10명 이상일 것(시행규칙 제3조제1호, 법 제2조제8호 위임)'
 WHERE code = 'MIN_DISABLED_COUNT' AND effective_from = DATE '2020-01-01';

UPDATE hrq.standard_workplace_rule
   SET effective_from = DATE '2019-07-01', verified = true, checked_on = DATE '2026-12-03',
       article = '장애인고용촉진 및 직업재활법 시행규칙 제3조제2호 · [별표 2](개정 2019-07-01)',
       source_url = 'https://www.law.go.kr/법령/장애인고용촉진및직업재활법시행규칙/제3조',
       source_note = '장애인 = 상시 근로자수의 100분의 30 이상, 소수점 이하 버림(별표 2 비고)'
 WHERE code = 'MIN_DISABLED_RATIO' AND effective_from = DATE '2020-01-01';

-- 법령 구조와 다른 추정 규칙(장애인 중 중증 50%) 삭제 — 시험이 1990 년 행으로 따로 넣는 것은 그대로 허용(코드 CHECK 유지)
DELETE FROM hrq.standard_workplace_rule WHERE code = 'MIN_SEVERE_SHARE' AND effective_from = DATE '2020-01-01';

INSERT INTO hrq.standard_workplace_rule(code, effective_from, headcount_min, headcount_max, value, plus_persons, unit, verified,
                                        source_note, article, source_url, checked_on) VALUES
 ('MIN_SEVERE_COUNT_RATIO', DATE '2019-07-01', 0, 100, 0.1500, 0, 'RATIO', true,
  '상시 근로자 100명 미만: 중증장애인 = 상시 근로자수의 100분의 15, 소수점 이하 버림',
  '장애인고용촉진 및 직업재활법 시행규칙 제3조제2호 · [별표 2](개정 2019-07-01)',
  'https://www.law.go.kr/법령/장애인고용촉진및직업재활법시행규칙/제3조', DATE '2026-12-03'),
 ('MIN_SEVERE_COUNT_RATIO', DATE '2019-07-01', 100, 300, 0.1000, 5, 'RATIO', true,
  '상시 근로자 100명 이상 300명 미만: 중증장애인 = 상시 근로자수의 100분의 10 + 5명, 소수점 이하 버림',
  '장애인고용촉진 및 직업재활법 시행규칙 제3조제2호 · [별표 2](개정 2019-07-01)',
  'https://www.law.go.kr/법령/장애인고용촉진및직업재활법시행규칙/제3조', DATE '2026-12-03'),
 ('MIN_SEVERE_COUNT_RATIO', DATE '2019-07-01', 300, NULL, 0.0500, 20, 'RATIO', true,
  '상시 근로자 300명 이상: 중증장애인 = 상시 근로자수의 100분의 5 + 20명, 소수점 이하 버림',
  '장애인고용촉진 및 직업재활법 시행규칙 제3조제2호 · [별표 2](개정 2019-07-01)',
  'https://www.law.go.kr/법령/장애인고용촉진및직업재활법시행규칙/제3조', DATE '2026-12-03');

UPDATE hrq.standard_workplace_rule
   SET verified = true, checked_on = DATE '2026-12-03',
       article = '최저임금법 제10조 고시 — 2025년 적용 최저임금(2024-08-05 고시, 고시 번호 미확인) · 표준사업장 요건 시행규칙 제3조제4호',
       source_url = 'https://www.moel.go.kr/news/enews/report/enewsView.do?news_seq=16902',
       source_note = '2025년 최저임금 시간급 10,030원(월 환산 209시간 2,096,270원) — 고용노동부 보도자료 원문 대조'
 WHERE code = 'MIN_WAGE_HOURLY' AND effective_from = DATE '2025-01-01' AND value = 10030;

UPDATE hrq.standard_workplace_rule
   SET verified = true, checked_on = DATE '2026-12-03',
       article = '고용노동부고시 제2025-47호(2025-08-05) 2026년 적용 최저임금 · 표준사업장 요건 시행규칙 제3조제4호',
       source_url = 'https://www.law.go.kr/행정규칙/2026년적용최저임금고시',
       source_note = '2026년 최저임금 시간급 10,320원(모든 산업, 월 환산 209시간 2,156,880원), 적용 2026-01-01~2026-12-31'
 WHERE code = 'MIN_WAGE_HOURLY' AND effective_from = DATE '2026-01-01' AND value = 10320;
