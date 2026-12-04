-- =====================================================================
-- V0065 — AIP 드론 영상 → 프레임 추출 → AI 결함 검출 (Notion 설계 아이디어 G "드론 점검 파이프라인", 2026-12-03)
--   · 영상: 증거 저장소 WORM 버킷(field-original)에 서버가 스트리밍으로 받아 SHA-256 재계산 후 보관(core 첨부는 이미지 · PDF 만 받음).
--   · 프레임 추출: aip Job(service_code FRAME_EXTRACT) — 서버 JVM 은 디코딩하지 않고 워커(ffmpeg)가 한다.
--     워커가 돌려준 프레임(JPEG)은 core 첨부(소유자 AIP · VIDEO_FRAME, 해시 체인 = 영상 id)로 저장.
--   · 프레임마다 기존 CRACK_DETECT Job(체인 CRACK_MEASURE) → 제안 → 기술자 검토(AI 균열 검토 화면) → FLD 결함 초안.
--   · 프레임 위치(시각 · GPS · 고도): 워커 텔레메트리(예: 자막 트랙)가 있으면 그 값, 없으면 EQP 비행 기록 경로를 시간 보간.
--     EQP 비행 경로는 `eqp.flight-plan.completed` 구독으로 만든 읽기 모델(drone_flight) — aip 는 eqp 를 참조하지 않는다.
--   · 3D 재구성(SfM · 포인트 클라우드)은 다음 단계. 데이터는 합성값만.
-- =====================================================================

-- EQP 비행 기록 읽기 모델(이벤트 구독, 계획 1건 = 1행)
CREATE TABLE aip.drone_flight (
  flight_plan_id  uuid PRIMARY KEY,                 -- eqp.flight_plan (논리 참조)
  flight_log_id   uuid NOT NULL,                    -- eqp.flight_log (논리 참조)
  project_id      uuid NOT NULL REFERENCES core.project(id),
  equipment_id    uuid,
  pilot_id        uuid,
  site_name       varchar(200),
  facility_name   varchar(200),
  started_at      timestamptz NOT NULL,
  ended_at        timestamptz NOT NULL,
  max_alt_m       numeric(6,1),
  track           jsonb NOT NULL,                   -- [[lng, lat, alt_m], …] 시간 균등 표본
  received_at     timestamptz NOT NULL DEFAULT now(),
  CONSTRAINT ck_drone_flight_period CHECK (ended_at > started_at)
);

-- 드론 영상(업로드 세션 + 보관 기록). STORED 뒤 해시 · 객체 키 변경 금지(WORM 포인터)
CREATE TABLE aip.drone_video (
  id               uuid PRIMARY KEY,
  project_id       uuid NOT NULL REFERENCES core.project(id),
  flight_plan_id   uuid,                            -- eqp.flight_plan (논리 참조, 없으면 위치 = 텔레메트리만)
  file_name        varchar(200) NOT NULL,
  mime_type        varchar(30) NOT NULL CHECK (mime_type IN ('video/mp4','video/quicktime')),
  declared_size    bigint NOT NULL CHECK (declared_size > 0),
  declared_sha256  char(64) NOT NULL CHECK (declared_sha256 ~ '^[0-9a-f]{64}$'),
  recorded_at      timestamptz,                     -- 촬영 시작 시각(없으면 비행 시작 시각으로 본다)
  status           varchar(10) NOT NULL DEFAULT 'UPLOADING' CHECK (status IN ('UPLOADING','STORED','REJECTED')),
  reject_reason    varchar(200),
  size_bytes       bigint,
  sha256           char(64),
  bucket           varchar(40),
  object_key       varchar(300),
  extract_job_id   uuid REFERENCES aip.job(id),
  frame_every_ms   int CHECK (frame_every_ms IS NULL OR frame_every_ms BETWEEN 200 AND 600000),
  max_frames       int CHECK (max_frames IS NULL OR max_frames BETWEEN 1 AND 300),
  video_meta       jsonb,                           -- 워커가 읽은 길이 · fps · 해상도 · 코덱
  uploaded_by      uuid NOT NULL,
  created_at       timestamptz NOT NULL DEFAULT now(),
  stored_at        timestamptz,
  CONSTRAINT ck_video_stored CHECK (status <> 'STORED' OR
    (sha256 IS NOT NULL AND sha256 = declared_sha256 AND object_key IS NOT NULL AND bucket IS NOT NULL AND size_bytes > 0)),
  CONSTRAINT ck_video_rejected CHECK (status <> 'REJECTED' OR reject_reason IS NOT NULL)
);
CREATE INDEX ix_drone_video_project ON aip.drone_video (project_id, created_at DESC);
CREATE INDEX ix_drone_video_plan ON aip.drone_video (flight_plan_id) WHERE flight_plan_id IS NOT NULL;

CREATE FUNCTION aip.fn_drone_video_guard() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  IF TG_OP = 'DELETE' THEN
    RAISE EXCEPTION 'AIP_APPEND_ONLY: drone_video 는 삭제할 수 없음';
  END IF;
  IF OLD.status = 'STORED' AND (NEW.status <> 'STORED' OR NEW.sha256 IS DISTINCT FROM OLD.sha256
      OR NEW.object_key IS DISTINCT FROM OLD.object_key OR NEW.bucket IS DISTINCT FROM OLD.bucket
      OR NEW.size_bytes IS DISTINCT FROM OLD.size_bytes OR NEW.project_id IS DISTINCT FROM OLD.project_id) THEN
    RAISE EXCEPTION 'AIP_VIDEO_IMMUTABLE: 보관된 영상의 해시 · 위치 · 프로젝트는 바꿀 수 없음';
  END IF;
  IF OLD.status = 'REJECTED' AND NEW.status <> 'REJECTED' THEN
    RAISE EXCEPTION 'AIP_VIDEO_IMMUTABLE: 거부된 업로드는 다시 쓸 수 없음(새 영상으로 올림)';
  END IF;
  RETURN NEW;
END $$;
CREATE TRIGGER trg_drone_video_guard BEFORE UPDATE OR DELETE ON aip.drone_video
  FOR EACH ROW EXECUTE FUNCTION aip.fn_drone_video_guard();

-- 추출 프레임(영상당 프레임 번호 1개 — 재시도해도 같은 프레임은 1번만 첨부)
CREATE TABLE aip.drone_frame (
  id             uuid PRIMARY KEY,
  video_id       uuid NOT NULL REFERENCES aip.drone_video(id),
  frame_index    int NOT NULL CHECK (frame_index >= 0),
  t_ms           bigint NOT NULL CHECK (t_ms >= 0),     -- 영상 시작부터
  attachment_id  uuid NOT NULL UNIQUE REFERENCES core.attachment(id),
  sha256         char(64) NOT NULL,
  width          int,
  height         int,
  captured_at    timestamptz,                           -- recorded_at + t_ms
  lat            numeric(9,6),
  lng            numeric(9,6),
  alt_m          numeric(6,1),
  geo_source     varchar(20) NOT NULL DEFAULT 'NONE' CHECK (geo_source IN ('TELEMETRY','TRACK_INTERPOLATED','NONE')),
  extract_job_id uuid NOT NULL REFERENCES aip.job(id),
  crack_job_id   uuid REFERENCES aip.job(id),
  created_at     timestamptz NOT NULL DEFAULT now(),
  CONSTRAINT ux_drone_frame_index UNIQUE (video_id, frame_index),
  CONSTRAINT ck_drone_frame_geo CHECK (geo_source = 'NONE' OR (lat IS NOT NULL AND lng IS NOT NULL))
);

-- AIP 세부 권한(8.2 매트릭스 밖)
--   read  = 영상 · 프레임 · 위치 조회(PM · ENG 는 투입 프로젝트만 — 서비스 AipAccess)
--   write = 영상 등록 · 업로드 · 프레임 추출 요청
INSERT INTO core.role_permission(role, permission, scope) VALUES
 ('PM',  'aip:drone-video:read', 'PROJECT'), ('ENG', 'aip:drone-video:read', 'PROJECT'),
 ('EXEC', 'aip:drone-video:read', 'ALL'), ('QA', 'aip:drone-video:read', 'ALL'), ('ADMIN', 'aip:drone-video:read', 'ALL'),
 ('SYSADMIN', 'aip:drone-video:read', 'ALL'),
 ('PM',  'aip:drone-video:write', 'PROJECT'), ('ENG', 'aip:drone-video:write', 'PROJECT'),
 ('ADMIN', 'aip:drone-video:write', 'ALL');
