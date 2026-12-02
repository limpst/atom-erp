-- =====================================================================
-- V0058 — FAC 도면 시트 그림 (2026-12-03, 02_FAC P4-8 첫 단계 · 05_FLD Step 4 "타일은 FAC 가 만든다" 2026-11-29 결정)
--   * 시트 = fac.drawing 1건(sheetId = drawing.id), 판 = fac.drawing_version.
--   * 이번 단계는 타일러 없이 "단일 이미지" 모드: PNG · JPEG 1장을 drawings(WORM) 버킷에 두고 크기(px)를 기록한다.
--     tile_status = 'DONE', tile_prefix = NULL 이면 단일 이미지 모드다(타일러가 생기면 tile_prefix 를 채운다).
--   * 같은 도면에 같은 원본(SHA-256)을 다시 올리면 새 판을 만들지 않는다(멱등).
--   * 권한: 읽기 = fac:node:read 와 같은 역할(현장 기기 ENG 포함), 쓰기 = PM · ENG · SYSADMIN. 모두 ALL 범위.
-- =====================================================================
ALTER TABLE fac.drawing_version
  ADD COLUMN mime_type  varchar(30) CHECK (mime_type IN ('image/png','image/jpeg')),
  ADD COLUMN size_bytes bigint CHECK (size_bytes > 0);

CREATE UNIQUE INDEX ux_drawing_version_sha ON fac.drawing_version (drawing_id, sha256);
CREATE INDEX ix_drawing_building ON fac.drawing (building_id) WHERE deleted_at IS NULL;

INSERT INTO core.role_permission(role, permission, scope) VALUES
 ('EXEC',     'fac:drawing:read',  'ALL'), ('SALES', 'fac:drawing:read', 'ALL'), ('PM', 'fac:drawing:read', 'ALL'),
 ('ENG',      'fac:drawing:read',  'ALL'), ('QA', 'fac:drawing:read', 'ALL'), ('ADMIN', 'fac:drawing:read', 'ALL'),
 ('SYSADMIN', 'fac:drawing:read',  'ALL'), ('AUDITOR', 'fac:drawing:read', 'ALL'),
 ('PM',       'fac:drawing:write', 'ALL'), ('ENG', 'fac:drawing:write', 'ALL'), ('SYSADMIN', 'fac:drawing:write', 'ALL');
