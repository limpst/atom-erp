package com.atomeng.erp.rpt.domain.hwpx

import com.atomeng.erp.rpt.domain.hwpx.RenderModel.Block
import com.atomeng.erp.rpt.domain.hwpx.RenderModel.Image
import com.atomeng.common.core.text.stripJava as jstrip
import java.nio.charset.StandardCharsets
import java.util.regex.Matcher
import java.util.regex.Pattern
import org.w3c.dom.Document
import org.w3c.dom.Element

/**
 * HWPX 템플릿 바인딩 (설계 06 B7.3, 06-IMPL Step 8). 템플릿 패키지 + [RenderModel] → 새 HWPX 패키지.
 * 1. run 분할 정규화([RunNormalizer])
 * 2. 반복 표 행: `{{#each name}} … {{this.f}} … {{/each}}` 가 든 hp:tr 을 행 템플릿으로 복제, rowAddr · rowCnt 재계산
 * 3. 단순 placeholder `{{path}}` 치환(본문 · content.hpf 제목 · 미리보기 텍스트)
 * 4. `{{blocks:sections}}` 문단 → 섹션 제목 · 블록(문단 · 표 · 그림) 문단들로 전개
 * 5. 그림: BinData/imageN.png 추가 + content.hpf manifest item 등록 + hp:pic(hc:img binaryItemIDRef)
 * 6. 문단 id 를 문서 순서로 다시 매김(중복 금지)
 *
 * 06-IMPL 의 StAX 스트리밍 대신 DOM(이번 단계 문서 규모 기준) — 대용량(사진 3,000장)은 Step 9 렌더 워커에서 스트리밍으로.
 */
class HwpxBinder private constructor() {

    private var images = 0
    private var ids = 5000

    private fun doBind(template: HwpxPackage, model: RenderModel): HwpxPackage {
        val sec = Owpml.parse(template.get(HwpxPackage.SECTION0), HwpxPackage.SECTION0)
        RunNormalizer.normalize(sec)
        expandRepeats(sec, model.repeats)
        val binItems = LinkedHashMap<String, Image>()
        expandBlocks(sec, model, binItems)
        replaceValues(sec, model.values)
        renumberParagraphs(sec)

        val hpf = Owpml.parse(template.get(HwpxPackage.CONTENT_HPF), HwpxPackage.CONTENT_HPF)
        for (meta in Owpml.all(hpf, Owpml.OPF, "title")) {
            meta.textContent = substitute(meta.textContent, model.values)
        }
        for (meta in Owpml.all(hpf, Owpml.OPF, "meta")) {
            meta.textContent = substitute(meta.textContent, model.values)
        }
        val manifest = Owpml.all(hpf, Owpml.OPF, "manifest")[0]
        for (e in binItems.entries) {
            val item = hpf.createElementNS(Owpml.OPF, "opf:item")
            item.setAttribute("id", e.key)
            item.setAttribute("href", "BinData/" + e.key + ".png")
            item.setAttribute("media-type", "image/png")
            item.setAttribute("isEmbeded", "1")
            manifest.appendChild(item)
        }

        val out = LinkedHashMap<String, ByteArray>()
        for (e in template.entries().entries) {
            var v = e.value
            when (e.key) {
                HwpxPackage.SECTION0 -> v = Owpml.serialize(sec)
                HwpxPackage.CONTENT_HPF -> v = Owpml.serialize(hpf)
                "Preview/PrvText.txt" -> v = substitute(String(v, StandardCharsets.UTF_8), model.values)
                    .toByteArray(StandardCharsets.UTF_8)
                else -> {}
            }
            out[e.key] = v
        }
        binItems.forEach { (id, img) -> out["BinData/$id.png"] = img.png }
        return HwpxPackage(out)
    }

    // ------------------------------------------------------------------------------------------- 반복 표 행
    private fun expandRepeats(sec: Document, repeats: Map<String, List<Map<String, String?>>>) {
        for (tr in Owpml.all(sec, Owpml.HP, "tr")) {
            val text = tr.textContent
            val m = EACH.matcher(text)
            if (!m.find()) {
                continue
            }
            val name = m.group(1)
            val items: List<Map<String, String?>> = repeats.getOrDefault(name, java.util.List.of())
            val tbl = tr.parentNode as Element
            for (item in items) {
                val clone = tr.cloneNode(true) as Element
                for (t in Owpml.all(clone, Owpml.HP, "t")) {
                    val s = t.textContent.replace("{{#each $name}}", "").replace("{{/each}}", "")
                    val tm = THIS.matcher(s)
                    val sb = StringBuilder()
                    while (tm.find()) {
                        tm.appendReplacement(sb, Matcher.quoteReplacement(item.getOrDefault(tm.group(1), "")))
                    }
                    tm.appendTail(sb)
                    t.textContent = sb.toString()
                }
                tbl.insertBefore(clone, tr)
            }
            tbl.removeChild(tr)
            fixTable(tbl)
        }
    }

    // ------------------------------------------------------------------------------------------- 블록 전개
    private fun expandBlocks(sec: Document, model: RenderModel, binItems: MutableMap<String, Image>) {
        for (p in Owpml.all(sec, Owpml.HP, "p")) {
            if (Owpml.paragraphText(p).jstrip() != BLOCKS_PLACEHOLDER) {
                continue
            }
            val parent = p.parentNode
            var first = true
            val pageBreak = p.getAttribute("pageBreak")
            for (s in model.sections) {
                val h = paragraph(sec, "0", "2", s.title)
                if (first) {
                    h.setAttribute("pageBreak", if (pageBreak.isEmpty()) "0" else pageBreak)
                    first = false
                }
                parent.insertBefore(h, p)
                for (b in s.blocks) {
                    for (e in blockParagraphs(sec, b, model.images, binItems)) {
                        parent.insertBefore(e, p)
                    }
                }
            }
            parent.removeChild(p)
        }
    }

    private fun blockParagraphs(doc: Document, b: Block, imgs: Map<String, Image>,
                                binItems: MutableMap<String, Image>): List<Element> {
        val out = ArrayList<Element>()
        when (b.kind!!) {
            "HEADING" -> out.add(paragraph(doc, "0", "2", b.text))
            "TABLE" -> {
                val p = paragraph(doc, "0", "0", null)
                val run = Owpml.children(p, Owpml.HP, "run")[0]
                run.appendChild(table(doc, b.columns, b.rows))
                out.add(p)
            }
            "IMAGE" -> {
                val img = imgs[b.imageKey]
                if (img != null) {
                    val id = "image" + (++images)
                    binItems[id] = img
                    val p = paragraph(doc, "1", "0", null)
                    val run = Owpml.children(p, Owpml.HP, "run")[0]
                    run.appendChild(picture(doc, id, img))
                    out.add(p)
                }
                out.add(paragraph(doc, "1", "0", b.text))
            }
            else -> out.add(paragraph(doc, "0", "0", b.text))
        }
        return out
    }

    private fun paragraph(doc: Document, paraPr: String, charPr: String, text: String?): Element {
        val p = doc.createElementNS(Owpml.HP, "hp:p")
        p.setAttribute("id", (++ids).toString())
        p.setAttribute("paraPrIDRef", paraPr)
        p.setAttribute("styleIDRef", "0")
        p.setAttribute("pageBreak", "0")
        p.setAttribute("columnBreak", "0")
        p.setAttribute("merged", "0")
        val run = doc.createElementNS(Owpml.HP, "hp:run")
        run.setAttribute("charPrIDRef", charPr)
        p.appendChild(run)
        if (text != null) {
            val t = doc.createElementNS(Owpml.HP, "hp:t")
            t.textContent = text
            run.appendChild(t)
        }
        return p
    }

    private fun table(doc: Document, columns: List<String?>, rows: List<List<String?>>): Element {
        val cols = Math.max(1, columns.size)
        val cellW = CONTENT_WIDTH / cols
        val tbl = el(doc, "tbl", "id", (++ids).toString(), "zOrder", "0", "numberingType", "TABLE",
            "textWrap", "TOP_AND_BOTTOM", "textFlow", "BOTH_SIDES", "lock", "0", "dropcapstyle", "None",
            "pageBreak", "CELL", "repeatHeader", "1", "rowCnt", (rows.size + 1).toString(),
            "colCnt", cols.toString(), "cellSpacing", "0", "borderFillIDRef", "2", "noAdjust", "0")
        tbl.appendChild(el(doc, "sz", "width", (cellW * cols).toString(), "widthRelTo", "ABSOLUTE",
            "height", ((rows.size + 1) * ROW_HEIGHT).toString(), "heightRelTo", "ABSOLUTE", "protect", "0"))
        tbl.appendChild(position(doc))
        tbl.appendChild(margin(doc, "outMargin", "0", "0"))
        tbl.appendChild(margin(doc, "inMargin", "510", "141"))
        val all = ArrayList<List<String?>>()
        all.add(columns)
        all.addAll(rows)
        for (r in all.indices) {
            val tr = el(doc, "tr")
            for (c in 0 until cols) {
                val v = if (c < all[r].size && all[r][c] != null) all[r][c]!! else ""
                val tc = el(doc, "tc", "name", "", "header", if (r == 0) "1" else "0", "hasMargin", "0", "protect", "0",
                    "editable", "0", "dirty", "0", "borderFillIDRef", "2")
                val sub = el(doc, "subList", "id", "", "textDirection", "HORIZONTAL", "lineWrap", "BREAK",
                    "vertAlign", "CENTER", "linkListIDRef", "0", "linkListNextIDRef", "0", "textWidth", "0",
                    "textHeight", "0", "hasTextRef", "0", "hasNumRef", "0")
                sub.appendChild(paragraph(doc, if (r == 0) "1" else "0", if (r == 0) "2" else "0", v))
                tc.appendChild(sub)
                tc.appendChild(el(doc, "cellAddr", "colAddr", c.toString(), "rowAddr", r.toString()))
                tc.appendChild(el(doc, "cellSpan", "colSpan", "1", "rowSpan", "1"))
                tc.appendChild(el(doc, "cellSz", "width", cellW.toString(), "height", ROW_HEIGHT.toString()))
                tc.appendChild(margin(doc, "cellMargin", "510", "141"))
                tr.appendChild(tc)
            }
            tbl.appendChild(tr)
        }
        return tbl
    }

    private fun picture(doc: Document, binId: String, img: Image): Element {
        val w = IMAGE_WIDTH
        val h = Math.round(w.toDouble() * img.heightPx / Math.max(1, img.widthPx)).toInt()
        val sw = w.toString()
        val sh = h.toString()
        val pic = el(doc, "pic", "id", (++ids).toString(), "zOrder", "0", "numberingType", "PICTURE",
            "textWrap", "TOP_AND_BOTTOM", "textFlow", "BOTH_SIDES", "lock", "0", "dropcapstyle", "None",
            "href", "", "groupLevel", "0", "instid", ids.toString(), "reverse", "0")
        pic.appendChild(el(doc, "offset", "x", "0", "y", "0"))
        pic.appendChild(el(doc, "orgSz", "width", sw, "height", sh))
        pic.appendChild(el(doc, "curSz", "width", sw, "height", sh))
        pic.appendChild(el(doc, "flip", "horizontal", "0", "vertical", "0"))
        pic.appendChild(el(doc, "rotationInfo", "angle", "0", "centerX", (w / 2).toString(),
            "centerY", (h / 2).toString(), "rotateimage", "1"))
        val ri = el(doc, "renderingInfo")
        ri.appendChild(hc(doc, "transMatrix", "e1", "1", "e2", "0", "e3", "0", "e4", "0", "e5", "1", "e6", "0"))
        ri.appendChild(hc(doc, "scaMatrix", "e1", "1", "e2", "0", "e3", "0", "e4", "0", "e5", "1", "e6", "0"))
        ri.appendChild(hc(doc, "rotMatrix", "e1", "1", "e2", "0", "e3", "0", "e4", "0", "e5", "1", "e6", "0"))
        pic.appendChild(ri)
        pic.appendChild(hc(doc, "img", "binaryItemIDRef", binId, "bright", "0", "contrast", "0", "effect", "REAL_PIC",
            "alpha", "0"))
        val rect = el(doc, "imgRect")
        rect.appendChild(hc(doc, "pt0", "x", "0", "y", "0"))
        rect.appendChild(hc(doc, "pt1", "x", sw, "y", "0"))
        rect.appendChild(hc(doc, "pt2", "x", sw, "y", sh))
        rect.appendChild(hc(doc, "pt3", "x", "0", "y", sh))
        pic.appendChild(rect)
        pic.appendChild(el(doc, "imgClip", "left", "0", "right", (img.widthPx * 75).toString(), "top", "0",
            "bottom", (img.heightPx * 75).toString()))
        pic.appendChild(margin(doc, "inMargin", "0", "0"))
        pic.appendChild(el(doc, "imgDim", "dimwidth", (img.widthPx * 75).toString(),
            "dimheight", (img.heightPx * 75).toString()))
        pic.appendChild(el(doc, "effects"))
        pic.appendChild(el(doc, "sz", "width", sw, "widthRelTo", "ABSOLUTE", "height", sh, "heightRelTo", "ABSOLUTE",
            "protect", "0"))
        pic.appendChild(position(doc))
        pic.appendChild(margin(doc, "outMargin", "0", "0"))
        return pic
    }

    companion object {
        @JvmField
        internal val VALUE: Pattern = Pattern.compile("\\{\\{([A-Za-z0-9_.\\-]+)}}")

        @JvmField
        internal val EACH: Pattern = Pattern.compile("\\{\\{#each ([A-Za-z0-9_\\-]+)}}")

        @JvmField
        internal val THIS: Pattern = Pattern.compile("\\{\\{this\\.([A-Za-z0-9_\\-]+)}}")

        const val BLOCKS_PLACEHOLDER = "{{blocks:sections}}"

        /** 본문 폭 170mm(A4 − 좌우 20mm) = 48189 HWPUNIT (1/7200 inch) */
        internal const val CONTENT_WIDTH = 48189
        internal const val ROW_HEIGHT = 1418

        @JvmField
        internal val IMAGE_WIDTH: Int = mm(160.0)

        @JvmStatic
        fun mm(mm: Double): Int = Math.round(mm * 7200 / 25.4).toInt()

        @JvmStatic
        fun bind(template: HwpxPackage, model: RenderModel): HwpxPackage = HwpxBinder().doBind(template, model)

        @JvmStatic
        internal fun fixTable(tbl: Element) {
            val rows = Owpml.children(tbl, Owpml.HP, "tr")
            for (r in rows.indices) {
                val cells = Owpml.children(rows[r], Owpml.HP, "tc")
                for (c in cells.indices) {
                    val addr = Owpml.children(cells[c], Owpml.HP, "cellAddr")[0]
                    addr.setAttribute("rowAddr", r.toString())
                    addr.setAttribute("colAddr", c.toString())
                }
            }
            tbl.setAttribute("rowCnt", Math.max(1, rows.size).toString())
            val sz = Owpml.children(tbl, Owpml.HP, "sz")
            if (sz.isNotEmpty()) {
                sz[0].setAttribute("height", (rows.size * ROW_HEIGHT).toString())
            }
        }

        // ------------------------------------------------------------------------------------- 값 치환
        private fun replaceValues(sec: Document, values: Map<String, String?>) {
            for (t in Owpml.all(sec, Owpml.HP, "t")) {
                val s = t.textContent
                if (s.contains("{{")) {
                    t.textContent = substitute(s, values)
                }
            }
        }

        @JvmStatic
        internal fun substitute(s: String, values: Map<String, String?>): String {
            val m = VALUE.matcher(s)
            val sb = StringBuilder()
            while (m.find()) {
                val v = values[m.group(1)]
                m.appendReplacement(sb, Matcher.quoteReplacement(v ?: m.group()))
            }
            m.appendTail(sb)
            return sb.toString()
        }

        private fun position(doc: Document): Element =
            el(doc, "pos", "treatAsChar", "1", "affectLSpacing", "0", "flowWithText", "1", "allowOverlap", "0",
                "holdAnchorAndSO", "0", "vertRelTo", "PARA", "horzRelTo", "PARA", "vertAlign", "TOP",
                "horzAlign", "LEFT", "vertOffset", "0", "horzOffset", "0")

        private fun margin(doc: Document, name: String, lr: String, tb: String): Element =
            el(doc, name, "left", lr, "right", lr, "top", tb, "bottom", tb)

        private fun el(doc: Document, local: String, vararg attrs: String): Element {
            val e = doc.createElementNS(Owpml.HP, "hp:$local")
            var i = 0
            while (i + 1 < attrs.size) {
                e.setAttribute(attrs[i], attrs[i + 1])
                i += 2
            }
            return e
        }

        private fun hc(doc: Document, local: String, vararg attrs: String): Element {
            val e = doc.createElementNS(Owpml.HC, "hc:$local")
            var i = 0
            while (i + 1 < attrs.size) {
                e.setAttribute(attrs[i], attrs[i + 1])
                i += 2
            }
            return e
        }

        private fun renumberParagraphs(sec: Document) {
            var i = 0
            for (p in Owpml.all(sec, Owpml.HP, "p")) {
                p.setAttribute("id", (++i).toString())
            }
        }
    }
}
