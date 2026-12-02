-- =====================================================================
-- V0068 — AIP 균열 라벨링 직무(장애인 표준사업장 × AI, 2026-12-03)
--   라벨 과제(aip.label_task)는 있었으나 할당 · 제출 경로가 없어 labeled_by 가 비어 있었다.
--   * label_assignment : 과제 1건에 라벨러 1명(단일) 또는 2명(이중 라벨, slot 1 · 2). 같은 사람 두 slot 금지
--   * label_submission : 라벨 제출(박스 · 마스크 다각형 · 균열 유형 · 확신도). 정규화 좌표 0~1, append-only
--   * 판정자 ≠ 라벨러(AIP-08) — 이중 라벨이면 두 제출자 모두. 기존 트리거(V0050)에 더해 제출 기준 트리거
--   * 권한: 라벨러(LABELER)는 기존 aip:label-task:* SELF(V0002 §8.2) 그대로,
--           큐 조회 · 할당은 세부 권한 aip:label-queue:read · assign(QA · SYSADMIN, ALL — 8.2 매트릭스 밖 리소스)
--           검수 판정은 기존 aip:adjudication:create(QA · SYSADMIN)
-- =====================================================================

CREATE TABLE aip.label_assignment (
  task_id      uuid NOT NULL REFERENCES aip.label_task(id),
  slot         smallint NOT NULL CHECK (slot IN (1, 2)),
  labeler_id   uuid NOT NULL,
  assigned_by  uuid NOT NULL,
  assigned_at  timestamptz NOT NULL DEFAULT now(),
  released_at  timestamptz,                       -- 라벨러가 반납(휴식 · 어려움) → slot 이 다시 빈다
  PRIMARY KEY (task_id, slot, assigned_at)
);
-- 활성 할당(반납 전)은 slot 당 1명, 과제당 같은 사람 1번
CREATE UNIQUE INDEX ux_label_assignment_active_slot ON aip.label_assignment(task_id, slot) WHERE released_at IS NULL;
CREATE UNIQUE INDEX ux_label_assignment_active_person ON aip.label_assignment(task_id, labeler_id) WHERE released_at IS NULL;
CREATE INDEX ix_label_assignment_labeler ON aip.label_assignment(labeler_id) WHERE released_at IS NULL;

CREATE TABLE aip.label_submission (
  id            uuid PRIMARY KEY DEFAULT core.uuid_generate_v7(),
  task_id       uuid NOT NULL REFERENCES aip.label_task(id),
  slot          smallint NOT NULL CHECK (slot IN (1, 2)),
  labeler_id    uuid NOT NULL,
  crack_type    varchar(12) NOT NULL
                CHECK (crack_type IN ('NONE','HORIZONTAL','VERTICAL','DIAGONAL','MAP','OTHER')),
  confidence    varchar(6) NOT NULL CHECK (confidence IN ('LOW','MEDIUM','HIGH')),
  boxes         jsonb NOT NULL DEFAULT '[]'::jsonb CHECK (jsonb_typeof(boxes) = 'array'),
  polygons      jsonb NOT NULL DEFAULT '[]'::jsonb CHECK (jsonb_typeof(polygons) = 'array'),
  duration_sec  integer CHECK (duration_sec IS NULL OR duration_sec BETWEEN 0 AND 86400),
  submitted_at  timestamptz NOT NULL DEFAULT now(),
  UNIQUE (task_id, slot),
  UNIQUE (task_id, labeler_id),
  -- 균열 없음(NONE)이면 도형이 없어야 하고, 균열이면 박스나 다각형이 1개 이상
  CONSTRAINT ck_label_submission_geometry CHECK (
    (crack_type = 'NONE' AND jsonb_array_length(boxes) = 0 AND jsonb_array_length(polygons) = 0) OR
    (crack_type <> 'NONE' AND jsonb_array_length(boxes) + jsonb_array_length(polygons) > 0))
);
CREATE INDEX ix_label_submission_labeler_time ON aip.label_submission(labeler_id, submitted_at);

-- 제출은 고치지 않는다(다시 라벨하려면 검수 반려 → 새 과제)
CREATE FUNCTION aip.fn_label_submission_append_only() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  RAISE EXCEPTION 'AIP_LABEL_SUBMISSION_APPEND_ONLY: 라벨 제출은 수정 · 삭제할 수 없습니다';
END $$;
CREATE TRIGGER trg_label_submission_append_only BEFORE UPDATE OR DELETE ON aip.label_submission
  FOR EACH ROW EXECUTE FUNCTION aip.fn_label_submission_append_only();

-- AIP-08 확장: 이중 라벨이면 두 제출자 모두 판정할 수 없다
CREATE FUNCTION aip.fn_adjudication_submitter_guard() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  IF EXISTS (SELECT 1 FROM aip.label_submission s WHERE s.task_id = NEW.task_id AND s.labeler_id = NEW.adjudicator_id) THEN
    RAISE EXCEPTION 'AIP_ADJUDICATOR_IS_LABELER: 라벨 판정자는 라벨러와 달라야 합니다 (AIP-08)';
  END IF;
  RETURN NEW;
END $$;
CREATE TRIGGER trg_adjudication_submitter_sod BEFORE INSERT OR UPDATE ON aip.adjudication
  FOR EACH ROW EXECUTE FUNCTION aip.fn_adjudication_submitter_guard();

INSERT INTO core.role_permission(role, permission, scope) VALUES
 ('QA', 'aip:label-queue:read', 'ALL'), ('SYSADMIN', 'aip:label-queue:read', 'ALL'),
 ('QA', 'aip:label-queue:assign', 'ALL'), ('SYSADMIN', 'aip:label-queue:assign', 'ALL');
