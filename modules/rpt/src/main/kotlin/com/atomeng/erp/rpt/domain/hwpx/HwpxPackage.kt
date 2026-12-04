package com.atomeng.erp.rpt.domain.hwpx

import com.atomeng.common.core.error.DomainException
import com.atomeng.erp.rpt.domain.RptCodes
import com.atomeng.common.core.text.stripJava as jstrip
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.UncheckedIOException
import java.nio.charset.StandardCharsets
import java.util.Collections
import java.util.regex.Pattern
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * HWPX 패키지 = OWPML(KS X 6101) XML 들을 담은 ZIP (설계 06 B7.3). 엔트리 순서를 보존하고,
 * 저장 시 `mimetype`(application/hwp+zip)을 **무압축(STORED) 첫 엔트리**로 쓴다(OCF 규칙).
 */
class HwpxPackage(entries: Map<String, ByteArray>) {

    private val entries: LinkedHashMap<String, ByteArray> = LinkedHashMap(entries)

    fun entries(): Map<String, ByteArray> = Collections.unmodifiableMap(entries)

    fun get(name: String): ByteArray? = entries[name]

    fun text(name: String): String? {
        val b = entries[name]
        return if (b == null) null else String(b, StandardCharsets.UTF_8)
    }

    fun with(name: String, content: ByteArray): HwpxPackage {
        val m = LinkedHashMap(entries)
        m[name] = content
        return HwpxPackage(m)
    }

    /** ZIP 엔트리 메타(이름 · 압축 방식) — 검증기용 */
    @JvmRecord
    data class EntryInfo(val name: String, val method: Int)

    fun toZip(): ByteArray {
        val bos = ByteArrayOutputStream()
        try {
            ZipOutputStream(bos, StandardCharsets.UTF_8).use { zos ->
                val mime = MIMETYPE.toByteArray(StandardCharsets.US_ASCII)
                val me = ZipEntry("mimetype")
                me.method = ZipEntry.STORED
                me.size = mime.size.toLong()
                me.compressedSize = mime.size.toLong()
                val crc = CRC32()
                crc.update(mime)
                me.crc = crc.value
                me.time = 0L
                zos.putNextEntry(me)
                zos.write(mime)
                zos.closeEntry()
                for (e in entries.entries) {
                    if (e.key == "mimetype") {
                        continue
                    }
                    val ze = ZipEntry(e.key)
                    ze.time = 0L   // 결정적 산출물(같은 입력 = 같은 바이트)
                    zos.putNextEntry(ze)
                    zos.write(e.value)
                    zos.closeEntry()
                }
            }
        } catch (e: IOException) {
            throw UncheckedIOException(e)
        }
        return bos.toByteArray()
    }

    companion object {
        const val MIMETYPE = "application/hwp+zip"
        const val SECTION0 = "Contents/section0.xml"
        const val CONTENT_HPF = "Contents/content.hpf"
        const val HEADER = "Contents/header.xml"

        private val LINE_BREAK: Pattern = Pattern.compile("\\R")

        /** classpath 템플릿 디렉터리(entries.txt 에 엔트리 순서) → 패키지 */
        @JvmStatic
        fun fromClasspath(base: String): HwpxPackage {
            val root = if (base.startsWith("classpath:")) base.substring("classpath:".length) else base
            val listing = String(resource("$root/entries.txt"), StandardCharsets.UTF_8)
            val m = LinkedHashMap<String, ByteArray>()
            for (line in LINE_BREAK.split(listing)) {
                val name = line.jstrip()
                if (name.isNotEmpty()) {
                    m[name] = resource("$root/$name")
                }
            }
            return HwpxPackage(m)
        }

        private fun resource(path: String): ByteArray {
            try {
                (HwpxPackage::class.java.classLoader.getResourceAsStream(path)
                    ?: throw DomainException(RptCodes.TEMPLATE_NOT_FOUND, "템플릿 자원 없음: $path")).use { input ->
                    return input.readAllBytes()
                }
            } catch (e: IOException) {
                throw UncheckedIOException(e)
            }
        }

        @JvmStatic
        fun read(zip: ByteArray): HwpxPackage {
            val m = LinkedHashMap<String, ByteArray>()
            try {
                ZipInputStream(ByteArrayInputStream(zip), StandardCharsets.UTF_8).use { zin ->
                    var e: ZipEntry? = zin.nextEntry
                    while (e != null) {
                        if (!e.isDirectory) {
                            m[e.name] = zin.readAllBytes()
                        }
                        e = zin.nextEntry
                    }
                }
            } catch (e: IOException) {
                throw DomainException(RptCodes.HWPX_INVALID, "ZIP 읽기 실패: " + e.message)
            }
            return HwpxPackage(m)
        }

        @JvmStatic
        fun entryInfos(zip: ByteArray): List<EntryInfo> {
            val out = ArrayList<EntryInfo>()
            try {
                ZipInputStream(ByteArrayInputStream(zip), StandardCharsets.UTF_8).use { zin ->
                    var e: ZipEntry? = zin.nextEntry
                    while (e != null) {
                        out.add(EntryInfo(e.name, e.method))
                        e = zin.nextEntry
                    }
                }
            } catch (e: IOException) {
                throw DomainException(RptCodes.HWPX_INVALID, "ZIP 읽기 실패: " + e.message)
            }
            return out
        }
    }
}
