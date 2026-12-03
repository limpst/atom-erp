-- =====================================================================
-- V0074 — AIP 드론 영상 이어 올리기(tus 1.0 core 의미, 묶음 L 2026-12-03)
--   FLD 사진 전용 tus(fld.upload_session · fld.upload_chunk)를 공용 규칙(common-evidence ResumableChunks)으로 일반화하고,
--   드론 영상(aip.drone_video, V0065)도 같은 규칙으로 이어 올린다. 기존 PUT …/content(한 번에)는 작은 파일용으로 그대로 둔다.
--   1) aip.drone_video_upload — 영상당 열린 세션 1개(부분 유일 인덱스). 받은 바이트 · 만료 · 상태(OPEN · COMPLETED · REJECTED · EXPIRED)
--   2) aip.drone_video_upload_chunk — 받은 청크(offset 순). 완료 · 거부 · 만료 때 임시 객체와 함께 지운다
-- 권한은 기존 aip:drone-video:write(PM · ENG PROJECT, 서비스가 범위 확인)를 그대로 쓴다 — 새 권한 없음.
-- =====================================================================
CREATE TABLE aip.drone_video_upload (
  id              uuid PRIMARY KEY,
  video_id        uuid NOT NULL REFERENCES aip.drone_video(id),
  total_bytes     bigint NOT NULL CHECK (total_bytes > 0),
  received_bytes  bigint NOT NULL DEFAULT 0 CHECK (received_bytes >= 0 AND received_bytes <= total_bytes),
  status          varchar(10) NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN','COMPLETED','REJECTED','EXPIRED')),
  reject_reason   varchar(200),
  expires_at      timestamptz NOT NULL,
  created_by      uuid NOT NULL,
  created_at      timestamptz NOT NULL DEFAULT now(),
  updated_at      timestamptz NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX ux_drone_video_upload_open ON aip.drone_video_upload (video_id) WHERE status = 'OPEN';
CREATE INDEX ix_drone_video_upload_user ON aip.drone_video_upload (created_by, status, expires_at);

CREATE TABLE aip.drone_video_upload_chunk (
  upload_id     uuid NOT NULL REFERENCES aip.drone_video_upload(id),
  offset_bytes  bigint NOT NULL CHECK (offset_bytes >= 0),
  length        int NOT NULL CHECK (length > 0),
  object_key    varchar(300) NOT NULL,
  sha256        char(64) NOT NULL,
  received_at   timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY (upload_id, offset_bytes)
);
