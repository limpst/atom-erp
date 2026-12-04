package com.atomeng.erp.rpt.api

import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.util.Optional
import java.util.UUID

/**
 * 리비전 공개 조회 (QAR 연동 전제). QAR 은 RPT 테이블을 읽지 않고 이 인터페이스만 호출한다.
 * - [anchors] — 마지막 렌더의 anchors.json: 블록 id · 섹션 키 · 페이지 · rect(mm) · 텍스트 해시
 *   (코멘트 위치 고정, 본문 변경 감지)
 * - [sectionEditors] — 섹션별 편집자(자동 생성 실행자 포함) — QAR 자기 검토 금지 판정
 * - [revision] · [currentRevision] — 리비전 상태 · 본문 해시 · 최신 렌더 PDF 해시
 *   (QAR 라운드 고정 · 편집 잠금 확인 · 정정본 존재 판정, 07 v0.3 B8 계약 추가)
 * - [content] — 읽기 전용 검토 컨텍스트: 섹션 · 블록 · 등급 · 부재평가 · 스냅샷 결함(측정일 기준 검교정 재판정 포함)
 *   · 망도 — QAR AUTO-CHECK · AI 검토 · CitationGuard 입력(07 B5 getRevisionContext)
 */
interface RptRevisionQuery {

    fun anchors(revisionId: UUID): Optional<AnchorSet>

    fun sectionEditors(revisionId: UUID): List<SectionEditors>

    fun revision(revisionId: UUID): Optional<RevisionInfo>

    /** 보고서의 현재(최신) 리비전 — 정정본(Rev.N) 생성 여부 판정 */
    fun currentRevision(reportId: UUID): Optional<RevisionInfo>

    fun content(revisionId: UUID): Optional<RevisionContent>

    /** 작성 · 등급 결정 이력자 — QAR 최종 승인자 3자 분리(보안 검토 2026-10-19 QAR-01) */
    fun authorship(revisionId: UUID): Optional<Authorship>

    /** reportCreatedBy = 보고서 생성자, revisionCreatedBy = 리비전 생성자(정정본 작성자), gradeDecidedBy = 등급 확정자(없으면 null) */
    @JvmRecord
    data class Authorship(val reportCreatedBy: UUID?, val revisionCreatedBy: UUID?, val gradeDecidedBy: UUID?)

    @JvmRecord
    data class Rect(val page: Int, val x: BigDecimal?, val y: BigDecimal?, val w: BigDecimal?, val h: BigDecimal?)

    @JvmRecord
    data class Anchor(val blockId: UUID?, val sectionKey: String?, val kind: String?, val page: Int, val rects: List<Rect>,
                      val textHash: String?)

    /** source = ESTIMATED(흐름 배치 추정) · PDF_TEXT(PDF 글자 좌표, 렌더 워커 단계) */
    @JvmRecord
    data class AnchorSet(val revisionId: UUID?, val source: String?, val unit: String?, val pageCount: Int,
                         val sha256: String?, val anchors: List<Anchor>)

    /** sources = AUTO(자동 생성 실행) · AI · HUMAN(직접 편집) */
    @JvmRecord
    data class Editor(val editorId: UUID?, val sources: List<String?>, val editCount: Int, val firstEditedAt: Instant?,
                      val lastEditedAt: Instant?)

    @JvmRecord
    data class SectionEditors(val sectionKey: String?, val editors: List<Editor>)

    /**
     * 리비전 요약. status = RPT A6 상태(IN_REVIEW = 검토 중 편집 잠금). renderedPdfSha256 = 최신 렌더(DONE) PDF 해시,
     * renderFresh = 그 렌더가 현재 본문 해시와 같은지.
     */
    @JvmRecord
    data class RevisionInfo(val revisionId: UUID?, val reportId: UUID?, val projectId: UUID?, val facilityId: UUID?,
                            val reportType: String?, val revNo: Int, val status: String?, val snapshotVer: Int?,
                            val contentHash: String?, val renderedPdfSha256: String?, val renderFresh: Boolean,
                            val inspectionDate: LocalDate?)

    /**
     * 블록: 표는 columns/rows, 바인딩 문장은 bound(스냅샷 경로).
     * rowCodes = 표 행마다 언어와 무관한 코드 [동, 층, 부재 코드, 결함 코드] — 칸을 번역 용어로 쓴 다국어 결함물량표(en · vi · ru)만
     * 싣는다. 비어 있으면 칸 값이 곧 코드다(ko · 사람이 고친 표). QAR 자동검사가 스냅샷 키와 맞출 때 쓴다(2026-12-04).
     * boundValues = 바인딩 문장 안 수치의 구조화 값(스냅샷 경로 · 값 · 본문 안 위치) — 번역 언어(en · vi · ru)의 잠금 바인딩
     * 문장만 싣는다(ko 는 싣지 않는다 — 본문 해시 · 골든 불변). QAR AC-NUM-001 이 문구 틀과 무관하게 비교한다(2026-12-04 묶음 AD).
     */
    @JvmRecord
    data class Block(val blockId: UUID?, val sectionKey: String?, val orderNo: Int, val kind: String?, val text: String?,
                     val locked: Boolean, val source: String?, val columns: List<String?>, val rows: List<List<String?>>,
                     val bound: List<String?>, val rowCodes: List<List<String?>> = listOf(),
                     val boundValues: List<BoundValue> = listOf())

    /**
     * 바인딩 문장 안 수치 1개: path = 스냅샷 경로(예 `defects.length`), value = 본문에 쓴 글자 그대로(예 "7"),
     * [start, end) = 블록 text 안 위치(UTF-16 index). 본문의 그 위치 글자가 value 와 다르면 본문이 바뀐 것이다.
     */
    @JvmRecord
    data class BoundValue(val path: String?, val value: String?, val start: Int, val end: Int)

    @JvmRecord
    data class Section(val sectionKey: String?, val title: String?, val orderNo: Int, val source: String?,
                       val blocks: List<Block>)

    @JvmRecord
    data class MemberRating(val buildingCode: String?, val floorCode: String?, val memberType: String?,
                            val memberCount: Int, val rating: String?, val evidenceCount: Int,
                            val evidenceDefectIds: List<String?>)

    @JvmRecord
    data class Grade(val computedGrade: String?, val finalGrade: String?, val overrideReason: String?,
                     val overrideEvidence: List<String?>, val weightedScore: BigDecimal?, val members: List<MemberRating>)

    @JvmRecord
    data class MemberGroup(val buildingCode: String?, val floorCode: String?, val memberType: String?,
                           val memberCount: Int)

    /** 스냅샷 결함 + 측정일 기준 검교정 재판정(eqp::api, 조회 시점 이력 반영) — 장비 없는 결함은 calibrationValid null */
    @JvmRecord
    data class Defect(val id: String?, val buildingCode: String?, val floorCode: String?, val memberType: String?,
                      val memberId: String?, val defectType: String?, val widthMm: BigDecimal?, val lengthM: BigDecimal?,
                      val areaM2: BigDecimal?, val equipmentId: UUID?, val measuredOn: LocalDate?,
                      val calibrationValid: Boolean?, val calibrationReason: String?)

    @JvmRecord
    data class DrawingSheet(val buildingCode: String?, val floorCode: String?, val entityCount: Int)

    /** language = 리비전 언어(ko · en · vi · ru, rpt.report_revision.language). null 이면 ko 로 본다(예전 호출) */
    @JvmRecord
    data class RevisionContent(val revision: RevisionInfo?, val facilityName: String?, val sections: List<Section>,
                               val grade: Grade?, val memberGroups: List<MemberGroup>, val defects: List<Defect>,
                               val drawings: List<DrawingSheet>, val language: String? = null)
}
