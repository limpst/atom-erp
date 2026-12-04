package com.atomeng.erp.rpt.domain.i18n

import com.atomeng.erp.rpt.domain.RptJson
import com.fasterxml.jackson.databind.JsonNode
import java.io.IOException
import java.io.UncheckedIOException

/**
 * 보고서 용어집 (Notion 설계 아이디어 H "해외 · 다국어 지원", 2026-12-03).
 *
 * 보고서 엔진의 "템플릿과 데이터 분리" 원칙을 언어로 넓힌다. 고정 문구는 언어별 HWPX 템플릿
 * (`rpt/templates/RT_COMMON/2026.1.0-{lang}`)에, compose 가 만드는 문구 · 표 머리 · 용어(결함 유형 · 부재 · 등급 A–E ·
 * 보고서 유형 · 섹션 제목)는 이 용어집(`rpt/i18n/glossary/{lang}.json`)에 둔다. 기계 번역 API 는 부르지 않는다.
 *
 * - 값이 빈 칸이면 `fallback` 언어 값을 쓴다(ru = 틀만 → en). 어떤 키가 대체됐는지는 [missingKeys].
 * - `review.status`: SOURCE(기준 언어 ko) · NEEDS_REVIEW(검수 필요) · REVIEWED · SKELETON(틀만).
 * - `localizeCodes=false`(ko): 표 칸의 부재 · 결함 코드는 예전 출력처럼 코드 그대로(바이트 동일 보장).
 *   다른 언어는 코드 대신 그 언어 용어를 쓴다.
 */
class ReportGlossary internal constructor(
    val language: String,
    private val own: JsonNode,
    private val fallback: ReportGlossary?,
) {

    val name: String get() = own.path("name").asText(language)

    val glossaryVersion: String get() = own.path("glossaryVersion").asText("")

    val reviewStatus: String get() = own.path("review").path("status").asText("NEEDS_REVIEW")

    val reviewLabel: String get() = own.path("review").path("label").asText("")

    val reviewNote: String get() = own.path("review").path("note").asText("")

    val fallbackLanguage: String? get() = fallback?.language

    val localizeCodes: Boolean get() = own.path("localizeCodes").asBoolean(true)

    /** 점(.)으로 나눈 경로의 문자열 값 — 이 언어에 없거나 빈 칸이면 fallback 언어 값 */
    fun lookup(path: String): String? {
        val n = node(own, path)
        if (n != null && n.isTextual && n.asText().isNotEmpty()) {
            return n.asText()
        }
        return fallback?.lookup(path)
    }

    private fun required(path: String): String =
        lookup(path) ?: throw IllegalStateException("용어집 키 없음: $language/$path")

    /** 문구(text.*) */
    fun text(key: String): String = required("text.$key")

    /** 문구 + String.format(기존 compose 코드와 같은 호출 — 기본 Locale) */
    fun format(key: String, vararg args: Any?): String = text(key).format(*args)

    fun section(key: String): String = required("sections.$key")

    /** 표 머리(quantities · condition). 이 언어 배열이 비어 있으면 fallback */
    fun columns(kind: String): List<String> {
        val n = node(own, "columns.$kind")
        if (n != null && n.isArray && n.size() > 0) {
            return n.map { it.asText() }
        }
        return fallback?.columns(kind) ?: throw IllegalStateException("용어집 표 머리 없음: $language/$kind")
    }

    fun reportType(code: String): String = required("reportTypes.$code")

    fun grade(code: String?): String = if (code == null) "" else lookup("grades.$code") ?: code

    fun defectType(code: String?): String? = term("defectTypes", code)

    fun memberType(code: String?): String? = term("memberTypes", code)

    /** 표 칸 표시: localizeCodes=false 면 코드 그대로, 아니면 용어(없으면 코드) */
    private fun term(group: String, code: String?): String? =
        if (code == null || !localizeCodes) code else lookup("$group.$code") ?: code

    /** 템플릿 바닥글 `{{i18n.notice}}` */
    fun notice(): String = format("notice", language, glossaryVersion, reviewLabel)

    /** 기준 언어(ko) 키 가운데 이 언어가 비워 둔(대체되는) 키 */
    fun missingKeys(reference: ReportGlossary): List<String> {
        val out = ArrayList<String>()
        for (p in reference.leafPaths()) {
            val n = node(own, p)
            val empty = n == null || (n.isTextual && n.asText().isEmpty()) || (n.isArray && n.size() == 0)
            if (empty) {
                out.add(p)
            }
        }
        return out
    }

    /** 용어 묶음(문자열 잎 · 배열)의 경로 — 메타(name · review …)는 뺀다 */
    fun leafPaths(): List<String> {
        val out = ArrayList<String>()
        for (group in GROUPS) {
            own.path(group).properties().forEach { e -> out.add(group + "." + e.key) }
        }
        return out
    }

    /** API · 미리보기용: fallback 을 채운 값 */
    fun resolved(): Map<String, Any?> {
        val v = LinkedHashMap<String, Any?>()
        v["language"] = language
        v["name"] = name
        v["glossaryVersion"] = glossaryVersion
        v["review"] = linkedMapOf("status" to reviewStatus, "label" to reviewLabel, "note" to reviewNote)
        v["fallback"] = fallbackLanguage
        v["localizeCodes"] = localizeCodes
        for (group in GROUPS) {
            val g = LinkedHashMap<String, Any?>()
            ReportGlossaries.reference().own.path(group).properties().forEach { e ->
                g[e.key] = if (group == "columns") columns(e.key) else lookup(group + "." + e.key)
            }
            v[group] = g
        }
        return v
    }

    companion object {
        @JvmField
        val GROUPS: List<String> = listOf("sections", "columns", "reportTypes", "defectTypes", "memberTypes", "grades",
            "text")

        private fun node(root: JsonNode, path: String): JsonNode? {
            var n: JsonNode = root
            for (p in path.split('.', limit = 2).let { if (it.size == 2) it else listOf(it[0]) }) {
                n = n.get(p) ?: return null
            }
            return n
        }
    }
}

/** 언어별 용어집(classpath) — 지원 언어 ko · en · vi · ru(틀만). 읽은 뒤 캐시 */
object ReportGlossaries {

    /** 지원 언어. ko = 기준 언어 */
    @JvmField
    val LANGUAGES: List<String> = listOf("ko", "en", "vi", "ru")

    const val BASE: String = "ko"

    private val cache = java.util.concurrent.ConcurrentHashMap<String, ReportGlossary>()

    @JvmStatic
    fun isSupported(language: String?): Boolean = language != null && LANGUAGES.contains(language)

    @JvmStatic
    fun of(language: String): ReportGlossary {
        require(isSupported(language)) { "지원하지 않는 보고서 언어: $language" }
        return load(language, HashSet())
    }

    @JvmStatic
    fun reference(): ReportGlossary = of(BASE)

    @JvmStatic
    fun all(): List<ReportGlossary> = LANGUAGES.map { of(it) }

    private fun load(language: String, seen: MutableSet<String>): ReportGlossary {
        cache[language]?.let { return it }
        check(seen.add(language)) { "용어집 fallback 순환: $seen" }
        val path = "rpt/i18n/glossary/$language.json"
        val json: JsonNode = try {
            val s = ReportGlossaries::class.java.classLoader.getResourceAsStream(path)
                ?: throw IllegalStateException("용어집 파일 없음: $path")
            s.use { RptJson.MAPPER.readTree(it) }
        } catch (e: IOException) {
            throw UncheckedIOException(e)
        }
        val fb = json.path("fallback").let { if (it.isTextual && it.asText().isNotEmpty()) it.asText() else null }
        val g = ReportGlossary(language, json, fb?.let { load(it, seen) })
        cache[language] = g
        return g
    }
}
