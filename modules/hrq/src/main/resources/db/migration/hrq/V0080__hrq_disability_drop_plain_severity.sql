-- =====================================================================
-- V0080 — 평문 장애 정도 칸(hrq.disability_profile.severity) 제거 (2026-12-03, 묶음 Q · BR-HRQ-010)
--   조건: V0071 전 평문 행이 모두 암호문(severity_enc)으로 옮겨졌을 것. 이전은 앱 기동 때 DisabilityPiiMigrationRunner 가 한다
--   (키가 DB 에 오지 않게 — SQL 로는 암호화할 수 없다).
--   안전장치: 평문 행 · 암호문 없는 행이 하나라도 남아 있으면 RAISE → 이 마이그레이션 전체가 되돌려지고 앱이 기동하지 않는다.
--   그때 순서(운영 · 이전 미완료 DB):
--     1) SPRING_FLYWAY_TARGET=0079 로 한 번 기동 → 기동 이전 작업이 평문 행을 암호화(로그 "암호화 이전 N건")
--     2) SPRING_FLYWAY_TARGET 을 지우고 다시 기동 → V0080 통과
--   앱 코드(DisabilityProfileService)는 severity 칸이 있는 DB(V0079 까지) · 없는 DB(V0080) 둘 다에서 동작한다.
-- =====================================================================

DO $$
DECLARE
  remaining bigint;
BEGIN
  SELECT count(*) INTO remaining FROM hrq.disability_profile WHERE severity IS NOT NULL OR severity_enc IS NULL;
  IF remaining > 0 THEN
    RAISE EXCEPTION 'HRQ-V0080: 평문 장애 정도 행 %건이 아직 암호문으로 이전되지 않았습니다. SPRING_FLYWAY_TARGET=0079 로 한 번 기동해 이전한 뒤 다시 기동하세요', remaining
      USING ERRCODE = 'check_violation';
  END IF;
END $$;

ALTER TABLE hrq.disability_profile DROP CONSTRAINT ck_disability_pii_form;
ALTER TABLE hrq.disability_profile DROP COLUMN severity;
ALTER TABLE hrq.disability_profile
  ALTER COLUMN severity_enc SET NOT NULL,
  ALTER COLUMN pii_key_version SET NOT NULL;
ALTER TABLE hrq.disability_profile ADD CONSTRAINT ck_disability_pii_enc CHECK (severity_enc LIKE 'pii:v%');

COMMENT ON COLUMN hrq.disability_profile.severity_enc IS '장애 정도 암호문만(PiiCipher, AES-256-GCM, 키 ATOM_PII_KEY_V{n}). 평문 칸은 V0080 에서 제거';
