-- =====================================================================
-- V0087 — HRQ 장애 인정 만료 임박 집계 권한 (묶음 AA, 2026-12-04 사용자 결정)
--   새 API GET /api/v1/hrq/disability-profiles/expiring-summary 는 건수만 돌려준다.
--   직원 id · 사번 · 이름 · 장애 정도 · 날짜별 목록은 주지 않는다. 장애 정도 암호문을 풀지 않는다(인정 끝 날짜 평문만 센다).
--   그래서 개인별 명단 권한(hrq:disability:read, 조회마다 VIEW_PII 감사)과 나눈다.
--   - hrq:disability:expiry-summary = ADMIN(인사, 인정 갱신 담당) ALL.
--     AUDITOR · EXEC 는 넣지 않는다 — 할 일 알림이고, 필요하면 기존 명단(감사됨) · 표준사업장 지표를 본다.
--   - 감사: 일반 집계 조회라 VIEW_PII 를 남기지 않는다(표준사업장 지표 /metrics 와 같은 규칙).
--   인정 끝 날짜로 거르는 부분 인덱스 하나를 더한다(행이 적어도 값 비교가 단순해진다).
-- =====================================================================
INSERT INTO core.role_permission(role, permission, scope) VALUES
 ('ADMIN', 'hrq:disability:expiry-summary', 'ALL');

CREATE INDEX ix_disability_profile_valid_to ON hrq.disability_profile (valid_to) WHERE valid_to IS NOT NULL;
