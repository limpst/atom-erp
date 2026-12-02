package com.atomeng.erp.fcd.domain.ingest

import com.atomeng.common.core.text.stripJava
import java.text.Normalizer
import java.util.Locale
import java.util.regex.Pattern

/**
 * 가맹점 정규화 · 사업자번호 체크섬 · Jaro-Winkler · PG 레지스트리 (Python `atomeng_common.ingest.merchant` 이식).
 */
class MerchantText private constructor() {

    companion object {
        private val CORP: Pattern =
            Pattern.compile("\\(주\\)|㈜|주식회사|유한책임회사|유한회사|\\(유\\)|\\(재\\)|\\(사\\)|\\(예시\\)")
        private val BRANCH: Pattern = Pattern.compile("(본점|지점|영업소|센터|\\d+호점)$")
        private val PUNCT: Pattern = Pattern.compile("[()\\[\\]{}\\-_.,·/&'\"]")
        private val SPACE: Pattern = Pattern.compile("\\s+")
        private val SPACE1: Pattern = Pattern.compile(" ")

        /** NFKC → 소문자 → 법인격 제거 → (선택) 지점 제거 → 기호 · 공백 제거 */
        @JvmStatic
        fun normalize(name: String?, dropBranch: Boolean): String {
            if (name == null || name.isEmpty()) {
                return ""
            }
            var s = Normalizer.normalize(name, Normalizer.Form.NFKC).lowercase(Locale.ROOT)
            s = CORP.matcher(s).replaceAll("")
            s = PUNCT.matcher(s).replaceAll(" ")
            s = SPACE.matcher(s).replaceAll(" ").stripJava()
            if (dropBranch) {
                val toks: MutableList<String> = ArrayList(java.util.List.of(*SPACE1.split(s, -1)))
                if (toks.size > 1 && toks[toks.size - 1].endsWith("점")) {
                    toks.removeAt(toks.size - 1)
                }
                s = java.lang.String.join(" ", toks)
                s = BRANCH.matcher(s).replaceAll("")
            }
            return SPACE.matcher(s).replaceAll("")
        }

        /** 사업자등록번호 10자리 체크섬 (v3.1 F2.1) */
        @JvmStatic
        fun validBizNo(s: String?): Boolean {
            if (s == null) {
                return false
            }
            val d = s.chars().filter { Character.isDigit(it) }.map { c -> c - '0'.code }.toArray()
            if (d.size != 10) {
                return false
            }
            val w = intArrayOf(1, 3, 7, 1, 3, 7, 1, 3, 5)
            var total = 0
            for (i in 0 until 9) {
                total += d[i] * w[i]
            }
            total += (d[8] * 5) / 10
            return d[9] == (10 - total % 10) % 10
        }

        /** Jaro-Winkler (p=0.1, 접두 4) — Python 구현과 같은 정의(코드포인트 단위) */
        @JvmStatic
        fun jaroWinkler(a0: String, b0: String): Double {
            val a = a0.codePoints().toArray()
            val b = b0.codePoints().toArray()
            if (a.contentEquals(b)) {
                return if (a.isNotEmpty()) 1.0 else 0.0
            }
            val la = a.size
            val lb = b.size
            if (la == 0 || lb == 0) {
                return 0.0
            }
            val rng = Math.max(la, lb) / 2 - 1
            val ma = BooleanArray(la)
            val mb = BooleanArray(lb)
            var m = 0
            for (i in 0 until la) {
                val lo = Math.max(0, i - rng)
                val hi = Math.min(lb, i + rng + 1)
                for (j in lo until hi) {
                    if (!mb[j] && b[j] == a[i]) {
                        ma[i] = true
                        mb[j] = true
                        m++
                        break
                    }
                }
            }
            if (m == 0) {
                return 0.0
            }
            var t = 0
            var k = 0
            for (i in 0 until la) {
                if (ma[i]) {
                    while (!mb[k]) {
                        k++
                    }
                    if (a[i] != b[k]) {
                        t++
                    }
                    k++
                }
            }
            val jaro = (m.toDouble() / la + m.toDouble() / lb + (m - t / 2.0) / m) / 3
            var pre = 0
            for (i in 0 until Math.min(4, Math.min(la, lb))) {
                if (a[i] != b[i]) {
                    break
                }
                pre++
            }
            return jaro + pre * 0.1 * (1 - jaro)
        }

        /** PG(결제대행) 레지스트리 — 부록 A 결함 1(R-137). 사업자번호는 가상(합성) 번호 */
        @JvmField
        val DEFAULT_PG_BIZNOS: Set<String> = java.util.Set.of("999-86-00011")
        private val PG_PATTERNS: List<String> = java.util.List.of("결제대행", "pg", "페이먼츠", "kcp", "이니시스", "다날")

        @JvmStatic
        fun isPg(bizNo: String?, name: String?): Boolean {
            if (bizNo != null && DEFAULT_PG_BIZNOS.contains(bizNo)) {
                return true
            }
            val n = normalize(name, false)
            return PG_PATTERNS.stream().anyMatch { n.contains(it) }
        }
    }
}
