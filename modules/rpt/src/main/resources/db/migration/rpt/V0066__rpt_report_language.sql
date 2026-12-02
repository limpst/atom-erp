-- =====================================================================
-- V0066 — RPT 다국어 보고서(Notion 설계 아이디어 H "해외 · 다국어 지원", 2026-12-03)
--   1) 리비전 언어(language) + 언어별 템플릿 고정(template_version_id). 기존 행은 'ko' · NULL(= 보고서 템플릿) → 출력 변화 없음
--   2) 발행(PUBLISHED · DELIVERED · SUPERSEDED) 리비전의 언어 · 템플릿 변경 거부(RPT-409-010) — 기존 revision_guard 는 그대로 두고
--      새 트리거로 두 컬럼만 지킨다
--   3) RT_COMMON 공통 템플릿 en · vi · ru(틀만) — 합성 서식, 승인자 NULL(⚠️ 번역 검수 전 예시)
--   4) 용어집 조회 권한 rpt:glossary:read (ALL)
-- =====================================================================
ALTER TABLE rpt.report_revision
  ADD COLUMN language varchar(5) NOT NULL DEFAULT 'ko',
  ADD COLUMN template_version_id uuid REFERENCES rpt.template_version(id),
  ADD CONSTRAINT ck_rev_language CHECK (language IN ('ko','en','vi','ru'));

COMMENT ON COLUMN rpt.report_revision.language IS
  '보고서 언어(ko 기준 · en · vi · ru 틀만). compose 문구 · 표 머리 · 용어(용어집 rpt/i18n/glossary) 와 렌더 템플릿을 정한다';
COMMENT ON COLUMN rpt.report_revision.template_version_id IS
  '리비전 언어가 보고서 locale 과 다를 때 고정한 언어 템플릿 버전. NULL 이면 rpt.report.template_version_id(BR-RPT-010)';

CREATE FUNCTION rpt.revision_language_guard() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  IF OLD.status IN ('PUBLISHED','DELIVERED','SUPERSEDED')
     AND (NEW.language IS DISTINCT FROM OLD.language
          OR NEW.template_version_id IS DISTINCT FROM OLD.template_version_id) THEN
    RAISE EXCEPTION 'RPT-409-010: published revision % (rev %) language is immutable', OLD.id, OLD.rev_no
      USING ERRCODE = 'restrict_violation';
  END IF;
  RETURN NEW;
END $$;
CREATE TRIGGER trg_revision_language_guard BEFORE UPDATE ON rpt.report_revision
  FOR EACH ROW EXECUTE FUNCTION rpt.revision_language_guard();

-- 언어별 공통 템플릿 — 패키지는 classpath(rpt/templates/RT_COMMON/2026.1.0-{lang}), 레이아웃 · 스타일은 ko 판과 같고 고정 문구만 다르다
INSERT INTO rpt.template (id, report_type, locale, name, created_by) VALUES
 ('0192e000-0000-7000-8000-000000000011', 'RT_COMMON', 'en', 'Safety inspection & diagnosis common report (synthetic form)',
  '00000000-0000-0000-0000-000000000000'),
 ('0192e000-0000-7000-8000-000000000012', 'RT_COMMON', 'vi', 'Báo cáo chung kiểm tra và chẩn đoán an toàn (mẫu tổng hợp)',
  '00000000-0000-0000-0000-000000000000'),
 ('0192e000-0000-7000-8000-000000000013', 'RT_COMMON', 'ru', 'Общий отчёт об обследовании (синтетическая форма, только каркас)',
  '00000000-0000-0000-0000-000000000000');

INSERT INTO rpt.template_version (id, template_id, semver, package_ref, manifest, effective_from, status, created_by)
SELECT v.id::uuid, v.tid::uuid, '2026.1.0', v.ref,
       '{"placeholders":{"report.title":{"required":true},"report.typeName":{"required":true},
         "facility.name":{"required":true},"inspection.date":{"required":true},"grade.computed":{"required":true},
         "grade.computedName":{"required":true},"grade.final":{"required":false},"grade.weightedScore":{"required":true},
         "report.revNo":{"required":true},"i18n.notice":{"required":true}},
         "repeats":{"ruleRows":{"kind":"TABLE_ROW","fields":["kind","version","effectiveFrom"]}},
         "blocks":"sections"}'::jsonb,
       DATE '2025-01-01', 'DEPLOYED', '00000000-0000-0000-0000-000000000000'::uuid
  FROM (VALUES
    ('0192e000-0000-7000-8000-000000012026', '0192e000-0000-7000-8000-000000000011',
     'classpath:rpt/templates/RT_COMMON/2026.1.0-en'),
    ('0192e000-0000-7000-8000-000000022026', '0192e000-0000-7000-8000-000000000012',
     'classpath:rpt/templates/RT_COMMON/2026.1.0-vi'),
    ('0192e000-0000-7000-8000-000000032026', '0192e000-0000-7000-8000-000000000013',
     'classpath:rpt/templates/RT_COMMON/2026.1.0-ru')) AS v(id, tid, ref);

-- 용어집(결함 유형 · 부재 · 등급 · 섹션 제목 · 문구) 조회 — 언어 선택 · 미리보기 화면용. 프로젝트 자료가 아니라 ALL
INSERT INTO core.role_permission(role, permission, scope) VALUES
 ('EXEC', 'rpt:glossary:read', 'ALL'), ('PM', 'rpt:glossary:read', 'ALL'), ('ENG', 'rpt:glossary:read', 'ALL'),
 ('QA', 'rpt:glossary:read', 'ALL'), ('ADMIN', 'rpt:glossary:read', 'ALL'), ('SYSADMIN', 'rpt:glossary:read', 'ALL'),
 ('AUDITOR', 'rpt:glossary:read', 'ALL');
