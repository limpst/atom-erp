package com.atomeng.erp.fcd.domain.ingest

import com.atomeng.common.core.text.stripJava
import java.util.Locale
import java.util.Optional
import java.util.TreeSet
import java.util.regex.Pattern

/**
 * 헤더 행 자동 탐지 · 매핑 프로파일 자동 선택 (설계 B7.1 Step 5–6, Python `atomeng_common.ingest.header` 이식).
 * 상위 30행을 동의어 사전으로 점수화, 2단 병합 헤더는 위 칸 상속 후 '상위_하위' 결합, 프로파일은 헤더 시그니처
 * Jaccard ≥ 0.8 이면 자동 선택(아니면 매핑 화면).
 */
class HeaderDetector(profiles: Collection<MappingProfile?>) {

    class HeaderNotFound(m: String?) : RuntimeException(m) {
        private companion object {
            private const val serialVersionUID: Long = 1L
        }
    }

    @JvmRecord
    data class HeaderMatch(val headerRow: Int, val nRows: Int, val headers: List<String>, val fieldToCol: Map<String, Int>,
                           val hits: Int) {
        fun dataStart(): Int = headerRow + nRows

        fun signature(): Set<String> {
            val s: MutableSet<String> = TreeSet()
            headers.forEach { h ->
                val n = normHeader(h)
                if (n.isNotEmpty()) {
                    s.add(n)
                }
            }
            return s
        }
    }

    /** 카드사 × 파일형식 × 양식버전 매핑 프로파일 (fcd.import_profile) */
    @JvmRecord
    data class MappingProfile(val profileCode: String, val cardCompany: String, val fileType: String, val kind: String,
                              val name: String, val headerSignature: List<String>, val columnMap: Map<String, String?>,
                              val dateFormat: String?, val cancelMode: String, val cancelValues: List<String>,
                              val partialCancelValues: List<String>, val footerStopPattern: String?, val active: Boolean) {
        fun columnIndex(hm: HeaderMatch): Map<String, Int> {
            val idx: MutableMap<String, Int> = hashMapOf()
            for (i in hm.headers.indices) {
                idx.putIfAbsent(normHeader(hm.headers[i]), i)
            }
            // Python dict comprehension: 같은 정규화 헤더가 여러 번이면 마지막 열
            for (i in hm.headers.indices) {
                idx[normHeader(hm.headers[i])] = i
            }
            val out: MutableMap<String, Int> = mutableMapOf()
            columnMap.forEach { (f, h) ->
                val i = idx[normHeader(h)]
                if (i != null) {
                    out[f] = i
                }
            }
            return out
        }
    }

    @JvmRecord
    data class ProfilePick(val profile: Optional<MappingProfile>, val score: Double)

    private val synonyms: MutableMap<String, MutableSet<String>> = mutableMapOf()

    constructor() : this(java.util.List.of())

    /**
     * 프로파일의 헤더 이름(column_map 값)을 동의어에 더한다 — 온보딩 도구로 만든 YAML 프로파일의 '처음 보는' 헤더
     * (예: "매출일자")도 헤더 행 탐지에 쓰이게 한다(Python `profiles.make_detector(profiles)` 와 동일).
     */
    init {
        SYNONYMS.forEach { (f, xs) ->
            val s: MutableSet<String> = hashSetOf()
            xs.forEach { x -> s.add(normHeader(x)) }
            synonyms[f] = s
        }
        for (p in profiles) {
            if (p == null) {
                continue
            }
            p.columnMap.forEach { (f, h) -> synonyms.computeIfAbsent(f) { hashSetOf() }.add(normHeader(h)) }
        }
    }

    private fun score(row: List<String>): Map<String, Int> {
        val found: MutableMap<String, Int> = mutableMapOf()
        for (c in row.indices) {
            val n = normHeader(row[c])
            if (n.isEmpty()) {
                continue
            }
            for ((key, value) in synonyms) {
                if (value.contains(n) && !found.containsKey(key)) {
                    found[key] = c
                }
            }
        }
        return found
    }

    fun detect(topRows: List<List<Any?>>): HeaderMatch {
        var best: HeaderMatch? = null
        val rows = topRows.subList(0, Math.min(30, topRows.size))
        for (i in rows.indices) {
            val cands: MutableList<List<String>> = mutableListOf()
            val nrows: MutableList<Int> = mutableListOf()
            cands.add(cellStrings(rows[i]))
            nrows.add(1)
            if (i + 1 < rows.size) {
                cands.add(combine(rows[i], rows[i + 1]))
                nrows.add(2)
            }
            for (k in cands.indices) {
                val found = score(cands[k])
                if (!REQUIRED.all { found.containsKey(it) }) {
                    continue
                }
                val hm = HeaderMatch(i, nrows[k], cands[k], found, found.size)
                // 2단 결합은 단일 행보다 적중이 엄격히 많을 때만 채택
                if (best == null || hm.hits > best.hits
                    || (hm.hits == best.hits && hm.nRows < best.nRows && i == best.headerRow)) {
                    best = hm
                }
            }
        }
        if (best == null) {
            throw HeaderNotFound("필수 헤더(날짜·금액·가맹점)를 상위 30행에서 찾지 못함 → 매핑 화면")
        }
        return best
    }

    companion object {
        /** 헤더 동의어 사전(프로토타입 profiles.py) — 카드사 양식에서 추출한 헤더만 */
        @JvmField
        val SYNONYMS: MutableMap<String, List<String>> = mutableMapOf()

        @JvmField
        val REQUIRED: List<String> = java.util.List.of("approved_date", "amount", "merchant_name")

        init {
            SYNONYMS["card_ref"] = java.util.List.of("카드번호", "이용카드", "카드no", "카드 번호")
            SYNONYMS["card_alias"] = java.util.List.of("카드별칭", "별칭")
            SYNONYMS["approved_date"] =
                java.util.List.of("승인일자", "이용일자", "거래일자", "이용일", "승인일", "거래일시", "이용일시", "승인일시")
            SYNONYMS["approved_time"] = java.util.List.of("승인시간", "이용시간", "이용시각", "승인시각")
            SYNONYMS["approval_no"] = java.util.List.of("승인번호", "승인no")
            SYNONYMS["amount"] = java.util.List.of("이용금액", "승인금액", "매출금액", "청구금액", "이용금액_원화", "금액")
            SYNONYMS["merchant_name"] = java.util.List.of("가맹점명", "이용가맹점", "가맹점")
            SYNONYMS["biz_reg_no"] = java.util.List.of("사업자번호", "가맹점사업자번호", "사업자등록번호")
            SYNONYMS["category"] = java.util.List.of("업종", "업종명", "mcc")
            SYNONYMS["status"] = java.util.List.of("승인구분", "구분", "상태", "취소여부")
            SYNONYMS["currency"] = java.util.List.of("통화", "결제통화")
            SYNONYMS["amount_foreign"] = java.util.List.of("현지금액", "이용금액_현지", "외화금액")
            SYNONYMS["amount_krw_fx"] = java.util.List.of("원화환산금액")
            SYNONYMS["fx_rate"] = java.util.List.of("적용환율", "환율")
            SYNONYMS["purchased_on"] = java.util.List.of("매입일", "매입일자")
            SYNONYMS["note"] = java.util.List.of("비고", "메모")
        }

        private val PAREN: Pattern = Pattern.compile("\\(.*?\\)|\\[.*?\\]")
        private val SEP: Pattern = Pattern.compile("[\\s._/\\-:·]")

        /** "이용 금액(원)" → "이용금액" */
        @JvmStatic
        fun normHeader(s: Any?): String {
            if (s == null) {
                return ""
            }
            var x = PAREN.matcher(s.toString()).replaceAll("")
            x = SEP.matcher(x).replaceAll("")
            return x.lowercase(Locale.ROOT)
        }

        @JvmStatic
        fun jaccard(a: Set<String>, b: Set<String>): Double {
            val u: MutableSet<String> = HashSet(a)
            u.addAll(b)
            if (u.isEmpty()) {
                return 0.0
            }
            val i: MutableSet<String> = HashSet(a)
            i.retainAll(b)
            return i.size.toDouble() / u.size
        }

        @JvmStatic
        internal fun cellStrings(row: List<Any?>): List<String> {
            val out: MutableList<String> = ArrayList(row.size)
            for (c in row) {
                out.add(c?.toString() ?: "")
            }
            return out
        }

        /** 병합 셀: 위 칸이 비어 있고 아래 칸이 있으면 왼쪽 위 값을 상속 */
        @JvmStatic
        internal fun combine(upper: List<Any?>, lower: List<Any?>): List<String> {
            val n = Math.max(upper.size, lower.size)
            val up: MutableList<String> = mutableListOf()
            val lo: MutableList<String> = mutableListOf()
            for (i in 0 until n) {
                up.add(if (i >= upper.size || upper[i] == null) "" else upper[i].toString().stripJava())
                lo.add(if (i >= lower.size || lower[i] == null) "" else lower[i].toString().stripJava())
            }
            val filled: MutableList<String> = mutableListOf()
            var last = ""
            for (i in 0 until n) {
                if (up[i].isNotEmpty()) {
                    last = up[i]
                    filled.add(up[i])
                } else if (lo[i].isNotEmpty() && last.isNotEmpty()) {
                    filled.add(last)
                } else {
                    filled.add("")
                }
            }
            val out: MutableList<String> = mutableListOf()
            for (i in 0 until n) {
                val u = filled[i]
                val l = lo[i]
                out.add(if (u.isNotEmpty() && l.isNotEmpty()) u + "_" + l else (if (u.isNotEmpty()) u else l))
            }
            return out
        }

        @JvmStatic
        fun pickProfile(hm: HeaderMatch, profiles: List<MappingProfile>, threshold: Double): ProfilePick {
            val sig = hm.signature()
            var best: MappingProfile? = null
            var bestS = 0.0
            for (p in profiles) {
                if (!p.active) {
                    continue
                }
                val ps: MutableSet<String> = hashSetOf()
                p.headerSignature.forEach { x -> ps.add(normHeader(x)) }
                val s = jaccard(sig, ps)
                if (s > bestS) {
                    best = p
                    bestS = s
                }
            }
            return ProfilePick(if (bestS >= threshold) Optional.ofNullable(best) else Optional.empty(), bestS)
        }
    }
}
