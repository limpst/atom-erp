package com.atomeng.erp.rpt.domain.hwpx

import java.io.ByteArrayInputStream
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import javax.xml.XMLConstants
import javax.xml.transform.stream.StreamSource
import javax.xml.validation.Schema
import javax.xml.validation.SchemaFactory
import org.w3c.dom.Document
import org.w3c.dom.Element
import org.xml.sax.ErrorHandler
import org.xml.sax.SAXParseException

/**
 * HWPX 검증기 — 한컴 소프트웨어 없이 압축을 풀어 구조 · 스키마 · 참조 무결성을 본다 (06-IMPL Step 8 HwpxPackageTest).
 * 1. 첫 엔트리 mimetype · STORED · application/hwp+zip, 필수 엔트리 존재
 * 2. 모든 XML 정형성(DTD 금지 파서)
 * 3. container.xml rootfile → Contents/content.hpf, manifest item href 존재 · spine idref · BinData 등록 여부
 * 4. section*.xml 이 부분 XSD(owpml-section-subset.xsd)에 맞는지
 * 5. charPrIDRef · paraPrIDRef · styleIDRef · borderFillIDRef 가 header.xml 정의를 가리키는지, binaryItemIDRef ↔ manifest
 * 6. 표: rowCnt = tr 수, 행마다 tc = colCnt, cellAddr 행 · 열 번호 일치 / 문단 id 중복 금지 / 남은 {{placeholder}} 금지
 */
object HwpxValidator {

    @JvmField
    val REQUIRED: List<String> = java.util.List.of("mimetype", "version.xml", "META-INF/container.xml",
        HwpxPackage.CONTENT_HPF, HwpxPackage.HEADER, HwpxPackage.SECTION0)

    private val SECTION_NAME = Regex("Contents/section\\d+\\.xml")

    @Volatile
    private var sectionSchema: Schema? = null

    @JvmRecord
    data class Report(val errors: List<String>, val paragraphs: Int, val tables: Int, val pictures: Int, val binItems: Int) {
        fun valid(): Boolean = errors.isEmpty()
    }

    @JvmStatic
    fun validate(zip: ByteArray): Report {
        val errors = ArrayList<String>()
        val infos: List<HwpxPackage.EntryInfo>
        val pkg: HwpxPackage
        try {
            infos = HwpxPackage.entryInfos(zip)
            pkg = HwpxPackage.read(zip)
        } catch (e: RuntimeException) {
            return Report(java.util.List.of("ZIP_UNREADABLE: " + e.message), 0, 0, 0, 0)
        }
        if (infos.isEmpty() || infos[0].name != "mimetype") {
            errors.add("MIMETYPE_NOT_FIRST")
        } else if (infos[0].method != ZipEntry.STORED) {
            errors.add("MIMETYPE_COMPRESSED")
        }
        if (pkg.get("mimetype") != null
            && String(pkg.get("mimetype")!!, StandardCharsets.US_ASCII) != HwpxPackage.MIMETYPE) {
            errors.add("MIMETYPE_VALUE")
        }
        for (r in REQUIRED) {
            if (pkg.get(r) == null) {
                errors.add("MISSING_ENTRY: $r")
            }
        }
        if (errors.isNotEmpty()) {
            return Report(errors, 0, 0, 0, 0)
        }
        val xml = HashMap<String, Document>()
        for (e in pkg.entries().entries) {
            if (e.key.endsWith(".xml") || e.key.endsWith(".hpf")) {
                try {
                    xml[e.key] = Owpml.parse(e.value, e.key)
                } catch (ex: RuntimeException) {
                    errors.add("XML_MALFORMED: " + e.key)
                }
            }
        }
        if (errors.isNotEmpty()) {
            return Report(errors, 0, 0, 0, 0)
        }
        // container → content.hpf
        val rootfiles = Owpml.all(xml["META-INF/container.xml"]!!, Owpml.OCF, "rootfile")
        if (rootfiles.stream().noneMatch { r -> HwpxPackage.CONTENT_HPF == r.getAttribute("full-path") }) {
            errors.add("CONTAINER_ROOTFILE")
        }
        // manifest · spine · BinData
        val hpf = xml[HwpxPackage.CONTENT_HPF]!!
        val items = HashMap<String, String>()
        for (item in Owpml.all(hpf, Owpml.OPF, "item")) {
            val href = item.getAttribute("href")
            items[item.getAttribute("id")] = href
            if (pkg.get(href) == null) {
                errors.add("MANIFEST_HREF_MISSING: $href")
            }
        }
        for (ref in Owpml.all(hpf, Owpml.OPF, "itemref")) {
            if (!items.containsKey(ref.getAttribute("idref"))) {
                errors.add("SPINE_IDREF: " + ref.getAttribute("idref"))
            }
        }
        val hrefs: Set<String> = HashSet(items.values)
        var binItems = 0
        for (name in pkg.entries().keys) {
            if (name.startsWith("BinData/")) {
                binItems++
                if (!hrefs.contains(name)) {
                    errors.add("BINDATA_UNREGISTERED: $name")
                }
            }
            if (SECTION_NAME.matches(name) && !hrefs.contains(name)) {
                errors.add("SECTION_UNREGISTERED: $name")
            }
        }
        // header 정의 id
        val head = xml[HwpxPackage.HEADER]!!
        val charPr = ids(head, "charPr")
        val paraPr = ids(head, "paraPr")
        val style = ids(head, "style")
        val borderFill = ids(head, "borderFill")
        var paragraphs = 0
        var tables = 0
        var pictures = 0
        for (e in xml.entries) {
            if (!SECTION_NAME.matches(e.key)) {
                continue
            }
            val sec = e.value
            errors.addAll(schemaErrors(pkg.get(e.key)!!, e.key))
            val pids = HashSet<String>()
            for (p in Owpml.all(sec, Owpml.HP, "p")) {
                paragraphs++
                if (!pids.add(p.getAttribute("id"))) {
                    errors.add("DUPLICATE_PARAGRAPH_ID: " + p.getAttribute("id"))
                }
                ref(errors, paraPr, p, "paraPrIDRef")
                ref(errors, style, p, "styleIDRef")
            }
            for (run in Owpml.all(sec, Owpml.HP, "run")) {
                ref(errors, charPr, run, "charPrIDRef")
            }
            for (t in Owpml.all(sec, Owpml.HP, "t")) {
                if (RunNormalizer.PLACEHOLDER.matcher(t.textContent).find()) {
                    errors.add("UNRESOLVED_PLACEHOLDER: " + t.textContent)
                }
            }
            for (tbl in Owpml.all(sec, Owpml.HP, "tbl")) {
                tables++
                ref(errors, borderFill, tbl, "borderFillIDRef")
                val rows = Owpml.children(tbl, Owpml.HP, "tr")
                val colCnt = intAttr(tbl, "colCnt")
                if (intAttr(tbl, "rowCnt") != rows.size) {
                    errors.add("TABLE_ROWCNT: " + tbl.getAttribute("rowCnt") + " != " + rows.size)
                }
                for (r in rows.indices) {
                    val cells = Owpml.children(rows[r], Owpml.HP, "tc")
                    var span = 0
                    for (c in cells.indices) {
                        val tc = cells[c]
                        ref(errors, borderFill, tc, "borderFillIDRef")
                        val addr = Owpml.children(tc, Owpml.HP, "cellAddr")
                        val sp = Owpml.children(tc, Owpml.HP, "cellSpan")
                        span += if (sp.isEmpty()) 1 else intAttr(sp[0], "colSpan")
                        if (addr.isEmpty() || intAttr(addr[0], "rowAddr") != r || intAttr(addr[0], "colAddr") != c) {
                            errors.add("CELL_ADDR: row $r col $c")
                        }
                    }
                    if (span != colCnt) {
                        errors.add("TABLE_COLCNT: row $r spans $span != $colCnt")
                    }
                }
            }
            for (img in Owpml.all(sec, Owpml.HC, "img")) {
                pictures++
                val id = img.getAttribute("binaryItemIDRef")
                if (!items.containsKey(id) || !items[id]!!.startsWith("BinData/")) {
                    errors.add("BINARY_ITEM_REF: $id")
                }
            }
        }
        return Report(java.util.List.copyOf(errors), paragraphs, tables, pictures, binItems)
    }

    private fun ids(head: Document, local: String): Set<String> {
        val s = HashSet<String>()
        Owpml.all(head, Owpml.HH, local).forEach { e -> s.add(e.getAttribute("id")) }
        return s
    }

    private fun ref(errors: MutableList<String>, defined: Set<String>, e: Element, attr: String) {
        val v = e.getAttribute(attr)
        if (v.isNotEmpty() && !defined.contains(v)) {
            errors.add("DANGLING_$attr: $v")
        }
    }

    private fun intAttr(e: Element, attr: String): Int =
        try {
            e.getAttribute(attr).toInt()
        } catch (ex: NumberFormatException) {
            -1
        }

    @JvmStatic
    internal fun schemaErrors(xml: ByteArray, name: String): List<String> {
        val errors = ArrayList<String>()
        try {
            val v = schema().newValidator()
            v.setProperty(XMLConstants.ACCESS_EXTERNAL_DTD, "")
            v.setProperty(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "")
            v.errorHandler = object : ErrorHandler {
                override fun warning(e: SAXParseException) {
                    // 경고는 무시
                }

                override fun error(e: SAXParseException) {
                    errors.add("SCHEMA(" + name + ":" + e.lineNumber + "): " + e.message)
                }

                override fun fatalError(e: SAXParseException) {
                    errors.add("SCHEMA_FATAL(" + name + "): " + e.message)
                }
            }
            v.validate(StreamSource(ByteArrayInputStream(xml)))
        } catch (e: Exception) {
            if (errors.isEmpty()) {
                errors.add("SCHEMA(" + name + "): " + e.message)
            }
        }
        return errors
    }

    private fun schema(): Schema {
        var s = sectionSchema
        if (s == null) {
            synchronized(HwpxValidator::class.java) {
                if (sectionSchema == null) {
                    val url = HwpxValidator::class.java.classLoader.getResource("rpt/hwpx/xsd/owpml-section-subset.xsd")
                    val f = SchemaFactory.newInstance(XMLConstants.W3C_XML_SCHEMA_NS_URI)
                    f.setProperty(XMLConstants.ACCESS_EXTERNAL_DTD, "")
                    f.setProperty(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "file,jar")
                    sectionSchema = f.newSchema(url)
                }
                s = sectionSchema
            }
        }
        return s!!
    }
}
