package com.atomeng.erp.qar.domain.anchor

import com.atomeng.common.core.text.stripJava
import java.text.Normalizer
import java.util.regex.Pattern

/** 앵커 · 인용 비교용 정규화(07-IMPL Step 7 팁): NFC, 하이픈 줄바꿈 제거, 공백 압축 */
class TextNorm private constructor() {

    companion object {
        private val HYPHEN_BREAK: Pattern = Pattern.compile("-\\s*\\n\\s*")
        private val SPACES: Pattern = Pattern.compile("\\s+")

        @JvmStatic
        fun normalize(s: String?): String {
            if (s == null) {
                return ""
            }
            val n = HYPHEN_BREAK.matcher(Normalizer.normalize(s, Normalizer.Form.NFC)).replaceAll("")
            return SPACES.matcher(n).replaceAll(" ").stripJava()
        }

        /** 레벤슈타인 거리 */
        @JvmStatic
        fun levenshtein(a: String, b: String): Int {
            var prev = IntArray(b.length + 1)
            var cur = IntArray(b.length + 1)
            for (j in 0..b.length) {
                prev[j] = j
            }
            for (i in 1..a.length) {
                cur[0] = i
                for (j in 1..b.length) {
                    val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                    cur[j] = Math.min(Math.min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost)
                }
                val t = prev
                prev = cur
                cur = t
            }
            return prev[b.length]
        }
    }
}
