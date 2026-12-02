package com.atomeng.erp.rpt.application

import com.atomeng.common.core.UuidV7
import com.atomeng.common.core.error.DomainException
import com.atomeng.common.web.http.IfMatch
import com.atomeng.erp.rpt.adapter.out.persistence.RptJdbc
import com.atomeng.erp.rpt.domain.ReportStatus
import com.atomeng.erp.rpt.domain.RptCodes
import com.atomeng.erp.rpt.domain.RptJson
import com.atomeng.common.core.text.stripJava as jstrip
import java.util.UUID
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * 섹션 · 블록 (FR-RPT-011, BR-RPT-001). 블록 id 는 anchors.json · QAR 코멘트의 기준이라 편집해도 유지된다.
 * 스냅샷 파생 블록(표 · 그림 · 바인딩 문장)은 잠금 — 수정 · 삭제 시 422 RPT-422-002. 편집은 COMPOSING 에서만,
 * 섹션 단위 낙관적 잠금(If-Match "v{n}"). 모든 생성 · 수정 · 삭제는 rpt.block_edit(append-only)에 남는다.
 */
@Service
class SectionService(private val sup: RevisionSupport) {

    /** 새 블록(자동 생성용) */
    @JvmRecord
    data class NewBlock(val kind: String, val text: String?, val data: Map<String, Any?>?, val locked: Boolean) {

        companion object {
            @JvmStatic
            fun locked(kind: String, text: String?, data: Map<String, Any?>?): NewBlock = NewBlock(kind, text, data, true)

            @JvmStatic
            fun editable(kind: String, text: String?): NewBlock = NewBlock(kind, text, null, false)

            @JvmStatic
            fun table(columns: List<String?>, rows: List<List<String?>>): NewBlock {
                val sb = StringBuilder(columns.joinToString(" | "))
                rows.forEach { r -> sb.append('\n').append(r.joinToString(" | ")) }
                return NewBlock("TABLE", sb.toString(), java.util.Map.of("columns", columns, "rows", rows), true)
            }

            @JvmStatic
            fun image(caption: String?, objectKey: String?): NewBlock =
                NewBlock("IMAGE", caption, java.util.Map.of("objectKey", objectKey), true)
        }
    }

    /** 편집 요청 블록: blockId 가 있으면 기존 블록, 없으면 새 블록 */
    @JvmRecord
    data class EditBlock(val blockId: UUID?, val kind: String?, val text: String?)

    private val rpt: RptJdbc = sup.jdbc()

    /** compose: AUTO 섹션 재생성, 사람이 고친 섹션(source=HUMAN)은 유지 */
    internal fun regenerate(revId: UUID, order: List<Array<String>>, content: Map<String, List<NewBlock>>) {
        val by = sup.actorId()
        val existing = HashMap<String?, Map<String, Any?>>()
        rpt.jdbc().queryForList("SELECT id, section_key, source FROM rpt.section WHERE revision_id = ?", revId)
            .forEach { r -> existing[RptJdbc.str(r, "section_key")] = r }
        for (i in order.indices) {
            val key = order[i][0]
            val ex = existing[key]
            if (ex != null && "HUMAN" == RptJdbc.str(ex, "source")) {
                continue
            }
            val sid: UUID?
            if (ex == null) {
                sid = UuidV7.next()
                rpt.jdbc().update("""
                    INSERT INTO rpt.section(id, revision_id, section_key, order_no, title, source, created_by, updated_by)
                    VALUES (?, ?, ?, ?, ?, 'AUTO', ?, ?)
                    """.trimIndent(), sid, revId, key, i + 1, order[i][1], by, by)
            } else {
                sid = RptJdbc.uuid(ex, "id")
                for (b in rpt.jdbc().queryForList("SELECT id, text_hash FROM rpt.block WHERE section_id = ?", sid)) {
                    logEdit(revId, key, RptJdbc.uuid(b, "id"), "DELETE", "AUTO", RptJdbc.str(b, "text_hash"))
                }
                rpt.jdbc().update("DELETE FROM rpt.block WHERE section_id = ?", sid)
                // 다국어(2026-12-03): 리비전 언어가 바뀌면 AUTO 섹션 제목도 그 언어로(ko 는 예전과 같은 제목)
                rpt.jdbc().update("UPDATE rpt.section SET version = version + 1, updated_at = now(), updated_by = ?, "
                    + "title = ? WHERE id = ?", by, order[i][1], sid)
            }
            var n = 0
            for (b in content.getOrDefault(key, java.util.List.of())) {
                insertBlock(revId, sid, key, ++n, b.kind, b.text, b.data, b.locked, "AUTO")
            }
        }
    }

    private fun insertBlock(revId: UUID?, sid: UUID?, key: String?, orderNo: Int, kind: String?, text: String?,
                            data: Map<String, Any?>?, locked: Boolean, source: String): UUID {
        val id = UuidV7.next()
        val hash = RptJson.textHash(text)
        rpt.jdbc().update("""
            INSERT INTO rpt.block(id, revision_id, section_id, section_key, order_no, kind, text, data, locked, text_hash,
                                  source, created_by, updated_by)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?::jsonb, ?, ?, ?, ?, ?)
            """.trimIndent(), id, revId, sid, key, orderNo, kind,
            text ?: "", if (data == null) null else RptJdbc.json(data), locked, hash, source, sup.actorId(),
            sup.actorId())
        logEdit(revId, key, id, "CREATE", source, hash)
        return id
    }

    private fun logEdit(revId: UUID?, key: String?, blockId: UUID?, action: String, source: String, hash: String?) {
        rpt.jdbc().update("""
            INSERT INTO rpt.block_edit(revision_id, section_key, block_id, action, source, editor_id, text_hash)
            VALUES (?, ?, ?, ?, ?, ?, ?)
            """.trimIndent(), revId, key, blockId, action, source, sup.actorId(), hash)
    }

    @Transactional(readOnly = true)
    fun list(revId: UUID): List<Map<String, Any?>> {
        sup.read(revId, "rpt:report:read")
        return rpt.jdbc().queryForList("SELECT section_key FROM rpt.section WHERE revision_id = ? ORDER BY order_no", revId)
            .map { r -> view(revId, RptJdbc.str(r, "section_key")) }
    }

    internal fun view(revId: UUID?, key: String?): Map<String, Any?> {
        val s = section(revId, key)
        val v = LinkedHashMap<String, Any?>()
        v["sectionKey"] = key
        v["title"] = s["title"]
        v["orderNo"] = s["order_no"]
        v["source"] = s["source"]
        v["version"] = RptJdbc.version(s)
        val blocks = ArrayList<Map<String, Any?>>()
        for (b in rpt.jdbc().queryForList("""
            SELECT id, kind, text, data::text AS data, locked, text_hash, source FROM rpt.block
             WHERE section_id = ? ORDER BY order_no
            """.trimIndent(), s["id"])) {
            val x = LinkedHashMap<String, Any?>()
            x["blockId"] = b["id"]
            x["kind"] = b["kind"]
            x["text"] = b["text"]
            x["data"] = RptJdbc.tree(b["data"])
            x["locked"] = b["locked"]
            x["textHash"] = RptJdbc.str(b, "text_hash")
            x["source"] = b["source"]
            blocks.add(x)
        }
        v["blocks"] = blocks
        return v
    }

    private fun section(revId: UUID?, key: String?): Map<String, Any?> {
        val rows = rpt.jdbc().queryForList(
            "SELECT * FROM rpt.section WHERE revision_id = ? AND section_key = ?", revId, key)
        if (rows.isEmpty()) {
            throw DomainException(RptCodes.NOT_FOUND, "섹션 없음: $key")
        }
        return rows[0]
    }

    /**
     * 섹션 저장: 요청 = 섹션의 새 블록 목록 전체. 잠금 블록은 같은 id · 같은 텍스트로 모두 있어야 하고(BR-RPT-001),
     * 잠금 해제 블록은 수정 · 추가 · 삭제 가능(HEADING · PARAGRAPH 만).
     */
    @Transactional
    fun update(revId: UUID, key: String, expectedVersion: Long, blocks: List<EditBlock>): Map<String, Any?> {
        val c = sup.lock(revId, "rpt:report:update")
        sup.requireStatus(c, ReportStatus.COMPOSING)
        val s: Map<String, Any?> = rpt.jdbc().queryForList(
            "SELECT * FROM rpt.section WHERE revision_id = ? AND section_key = ? FOR UPDATE", revId, key)
            .firstOrNull() ?: throw DomainException(RptCodes.NOT_FOUND, "섹션 없음: $key")
        IfMatch.check(expectedVersion, RptJdbc.version(s))
        val sid = RptJdbc.uuid(s, "id")
        val current = LinkedHashMap<UUID?, Map<String, Any?>>()
        rpt.jdbc().queryForList("SELECT * FROM rpt.block WHERE section_id = ? ORDER BY order_no", sid)
            .forEach { b -> current[RptJdbc.uuid(b, "id")] = b }
        val kept = HashSet<UUID>()
        for (b in blocks) {
            if (b.blockId == null) {
                continue
            }
            val cur = current[b.blockId]
                ?: throw DomainException(RptCodes.INVALID, "이 섹션의 블록이 아님: " + b.blockId)
            if (!kept.add(b.blockId)) {
                throw DomainException(RptCodes.INVALID, "블록 중복: " + b.blockId)
            }
            if (true == cur["locked"] && RptJdbc.str(cur, "text")!! != (b.text?.jstrip() ?: "")) {
                throw DomainException(RptCodes.LOCKED_BLOCK,
                    "스냅샷 파생(잠금) 블록은 고칠 수 없습니다 — 수치는 원천(FLD) 수정 후 재동결: " + b.blockId)
            }
        }
        for (e in current.entries) {
            if (!kept.contains(e.key) && true == e.value["locked"]) {
                throw DomainException(RptCodes.LOCKED_BLOCK, "스냅샷 파생(잠금) 블록은 지울 수 없습니다: " + e.key)
            }
        }
        // 순서 재배치: 임시로 음수 순번 → 최종 순번 (UNIQUE(section_id, order_no) DEFERRABLE)
        var n = 0
        for (b in blocks) {
            n++
            if (b.blockId == null) {
                requireEditableKind(b.kind)
                insertBlock(revId, sid, key, n, b.kind, b.text?.jstrip() ?: "", null, false, "HUMAN")
                continue
            }
            val cur = current[b.blockId]!!
            val text = b.text?.jstrip() ?: ""
            val changed = RptJdbc.str(cur, "text")!! != text
            if (changed) {
                requireEditableKind(RptJdbc.str(cur, "kind"))
                val hash = RptJson.textHash(text)
                rpt.jdbc().update("""
                    UPDATE rpt.block SET text = ?, text_hash = ?, source = 'HUMAN', order_no = ?, updated_at = now(),
                           updated_by = ? WHERE id = ?
                    """.trimIndent(), text, hash, n, sup.actorId(), b.blockId)
                logEdit(revId, key, b.blockId, "UPDATE", "HUMAN", hash)
            } else if (RptJdbc.integer(cur, "order_no") != n) {
                rpt.jdbc().update("UPDATE rpt.block SET order_no = ? WHERE id = ?", n, b.blockId)
            }
        }
        for (e in current.entries) {
            if (!kept.contains(e.key)) {
                rpt.jdbc().update("DELETE FROM rpt.block WHERE id = ?", e.key)
                logEdit(revId, key, e.key, "DELETE", "HUMAN", RptJdbc.str(e.value, "text_hash"))
            }
        }
        rpt.jdbc().update("UPDATE rpt.section SET source = 'HUMAN', version = version + 1, updated_at = now(), "
            + "updated_by = ? WHERE id = ?", sup.actorId(), sid)
        sup.touch(revId)
        sup.storeContentHash(revId)
        return view(revId, key)
    }

    private companion object {
        fun requireEditableKind(kind: String?) {
            if ("PARAGRAPH" != kind && "HEADING" != kind) {
                throw DomainException(RptCodes.LOCKED_BLOCK, "직접 작성할 수 있는 블록은 HEADING · PARAGRAPH 뿐입니다: $kind")
            }
        }
    }
}
