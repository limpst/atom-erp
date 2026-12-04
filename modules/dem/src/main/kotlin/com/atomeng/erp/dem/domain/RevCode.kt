package com.atomeng.erp.dem.domain

import java.util.Optional

/** 리비전 채번 (10-IMPL Step 11) — 내부 A → B … → Z → AA → AB, 발행 0 → 1 → 2 … */
class RevCode private constructor() {

    companion object {
        private val INTERNAL = Regex("[A-Z]+")

        /** 내부 리비전: null → A, Z → AA, AZ → BA, ZZ → AAA */
        @JvmStatic
        fun nextInternal(current: String?): String {
            if (current.isNullOrEmpty()) {
                return "A"
            }
            require(INTERNAL.matches(current)) { "내부 리비전은 대문자 알파벳: $current" }
            val c = current.toCharArray()
            var i = c.size - 1
            while (i >= 0 && c[i] == 'Z') {
                c[i] = 'A'
                i--
            }
            if (i < 0) {
                return "A" + String(c)
            }
            c[i]++
            return String(c)
        }

        /** 발행 리비전: 없음 → 0, n → n+1 */
        @JvmStatic
        fun nextIssued(lastIssued: Optional<String>): String =
            lastIssued.map { s -> (s.toInt() + 1).toString() }.orElse("0")

        /** 내부 리비전 정렬 키(길이 우선, 같은 길이는 사전순) — A < Z < AA */
        @JvmStatic
        fun compareInternal(a: String, b: String): Int =
            if (a.length != b.length) a.length.compareTo(b.length) else a.compareTo(b)
    }
}
