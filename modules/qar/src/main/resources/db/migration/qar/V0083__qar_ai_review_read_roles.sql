-- =====================================================================
-- V0083 — QAR 보고서 AI 검토 결과 조회 권한 넓힘 (2026-12-04 묶음 W, 사용자 선택)
--   qar:suggestion:read 는 V0024 에서 QA(ALL)만 가졌다. Flutter 보고서 리비전 QAR 패널의 "AI 검토 결과" 버튼은
--   QA · SYSADMIN · PM · ENG 에게 보이는데 PM · ENG · SYSADMIN 은 서버가 403 을 주었다(docs/ERP_WEB_TO_FLUTTER.md 묶음 T).
--   - PM · ENG : PROJECT — 투입된 프로젝트의 검토만(서비스 QarAccess.requireProject, 컨트롤러 scopeCheckedInService)
--   - SYSADMIN : ALL     — AI 작업 운영(qar:ai-job:run 과 같은 역할)
--   조회만 넓힌다. 채택 · 기각 · 조치 메모(qar:suggestion:decide)는 그대로 QA 만, 그것도 현재 라운드 QA 담당자만(서비스 검사).
-- =====================================================================
INSERT INTO core.role_permission(role, permission, scope) VALUES
 ('PM', 'qar:suggestion:read', 'PROJECT'),
 ('ENG', 'qar:suggestion:read', 'PROJECT'),
 ('SYSADMIN', 'qar:suggestion:read', 'ALL');
