package com.atomeng.erp.fcd.domain.features

import com.atomeng.common.core.text.isBlankJava
import com.fasterxml.jackson.databind.ObjectMapper
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.io.UncheckedIOException
import java.nio.charset.StandardCharsets
import java.util.Objects
import java.util.Optional
import java.util.regex.Pattern

/**
 * 내부 업종 사전 — 코드 → 표시명, 카드사 업종명 · MCC → 내부 업종(설계 fcd.category_mapping 시드).
 * 값은 프로토타입 합성 세계의 CATEGORY_INFO / CATEGORY_FROM_HINT 내보내기(⚠️ 합성 예시, 실제 카드사 코드표 확인 필요).
 */
class CategoryCatalog(names: Map<String, String>, hints: Map<String, String>) {

    private val names: Map<String, String> = java.util.Map.copyOf(names)
    private val hints: Map<String, String> = java.util.Map.copyOf(hints)

    /** Python CATEGORY_INFO.get(cat, (cat, ""))[0]. Map.copyOf 는 null 키 조회에 NPE — Java 원본과 같은 동작 */
    fun name(code: String?): String = names.getOrDefault(code!!, code)

    fun fromHint(hint: String?): Optional<String> = Optional.ofNullable(hints[hint!!])

    fun names(): Map<String, String> = names

    companion object {
        private val COMMA: Pattern = Pattern.compile(",")

        @JvmStatic
        fun fromClasspath(): CategoryCatalog {
            val names: MutableMap<String, String> = mutableMapOf()
            try {
                Objects.requireNonNull(CategoryCatalog::class.java.getResourceAsStream("/fcd/categories.csv")).use { input ->
                    BufferedReader(InputStreamReader(input, StandardCharsets.UTF_8)).use { r ->
                        Objects.requireNonNull(CategoryCatalog::class.java.getResourceAsStream("/fcd/category-hints.json"))
                            .use { h ->
                                r.lines().skip(1).filter { l -> !l.isBlankJava() }.forEach { l ->
                                    val c = COMMA.split(l, -1)
                                    names[c[0]] = c[1]
                                }
                                @Suppress("UNCHECKED_CAST") // Java 원본도 raw Map.class 로 읽어 unchecked 변환
                                val hints = ObjectMapper().readValue(h, Map::class.java) as Map<String, String>
                                return CategoryCatalog(names, hints)
                            }
                    }
                }
            } catch (e: IOException) {
                throw UncheckedIOException(e)
            }
        }
    }
}
