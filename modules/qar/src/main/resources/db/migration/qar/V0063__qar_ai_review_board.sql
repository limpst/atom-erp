-- =====================================================================
-- V0063 — QAR 보고서 AI 검토 화면 보강 (Notion 설계 차별화 F, 2026-12-03)
--   1) AI 지적 조치 메모(qar.ai_finding_note) — 수락 · 기각과 별개로 "무엇을 고쳤나 · 왜 그대로 두나"를 남긴다. append-only.
--   2) 다시 검토 요청 — QA 검토 중(QA_REVIEWING) 같은 라운드에 AI 작업을 한 번 더 건다. 워크플로우 상태는 바꾸지 않는다
--      (AiReviewService.advance 는 검토가 AI_REVIEWING 일 때만 AI_DONE 명령). 요청 사유 · 요청자를 작업 행에 남긴다.
--   권한은 기존 세부 권한을 쓴다: 메모 = qar:suggestion:decide(QA), 다시 검토 = qar:ai-job:run(QA · SYSADMIN).
-- =====================================================================
ALTER TABLE qar.ai_review_job
  ADD COLUMN rerun_reason       varchar(500),
  ADD COLUMN rerun_requested_by uuid,
  ADD CONSTRAINT ck_ai_job_rerun CHECK (rerun_reason IS NULL OR rerun_requested_by IS NOT NULL);

CREATE TABLE qar.ai_finding_note (
  id          uuid PRIMARY KEY,
  finding_id  uuid NOT NULL REFERENCES qar.ai_finding(id),
  round_id    uuid NOT NULL REFERENCES qar.review_round(id),
  body        text NOT NULL CHECK (length(body) BETWEEN 1 AND 4000),
  created_by  uuid NOT NULL,
  created_at  timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX ix_ai_finding_note_finding ON qar.ai_finding_note (finding_id, created_at);

CREATE TRIGGER trg_ai_note_append_only BEFORE UPDATE OR DELETE ON qar.ai_finding_note
  FOR EACH ROW EXECUTE FUNCTION qar.fn_append_only();
CREATE TRIGGER trg_ai_note_truncate BEFORE TRUNCATE ON qar.ai_finding_note
  FOR EACH STATEMENT EXECUTE FUNCTION qar.fn_append_only();
