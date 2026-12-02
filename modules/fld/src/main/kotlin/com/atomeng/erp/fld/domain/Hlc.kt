package com.atomeng.erp.fld.domain

import com.atomeng.common.core.text.isBlankJava
import java.util.regex.Pattern

/**
 * Hybrid Logical Clock (설계 B7.1) — 문자열 'wallMs(16자리):counter(4자리):node'. 0 채움 고정 폭이라 문자열 사전순 = 시간순이고,
 * 서버 · 앱 모두 단순 비교로 LWW 를 판정한다(05-IMPL Step 3 팁: received_at · seq 로 비교하지 않는다).
 */
@JvmRecord
data class Hlc(val wallMs: Long, val counter: Int, val node: String?) : Comparable<Hlc> {

    init {
        if (wallMs < 0 || counter < 0 || counter > 9999 || node == null || node.isBlankJava()) {
            throw IllegalArgumentException("HLC 범위 오류")
        }
    }

    fun pack(): String = "%016d:%04d:%s".format(wallMs, counter, node)

    /** 이 HLC 보다 확실히 늦은 HLC(서버가 충돌 해결 이벤트에 부여 — 해결 값이 LWW 에서 이기도록) */
    fun successor(nowMs: Long, newNode: String?): Hlc {
        var w = Math.max(wallMs, nowMs)
        var c = if (w == wallMs) counter + 1 else 0
        if (c > 9999) {
            w += 1
            c = 0
        }
        return Hlc(w, c, newNode)
    }

    fun distanceMillis(other: Hlc): Long = Math.abs(wallMs - other.wallMs)

    override fun compareTo(other: Hlc): Int = pack().compareTo(other.pack())

    override fun toString(): String = pack()

    companion object {
        @JvmField
        val FORMAT: Pattern = Pattern.compile("^([0-9]{16}):([0-9]{4}):([A-Za-z0-9_-]{1,40})$")

        @JvmStatic
        fun valid(s: String?): Boolean = s != null && FORMAT.matcher(s).matches()

        @JvmStatic
        fun parse(s: String?): Hlc {
            val m = FORMAT.matcher(s ?: "")
            if (!m.matches()) {
                throw IllegalArgumentException("HLC 형식 오류(wallMs16:counter4:node): $s")
            }
            return Hlc(m.group(1).toLong(), m.group(2).toInt(), m.group(3))
        }

        /** 문자열 비교(둘 다 형식이 맞다는 전제, null 은 가장 이른 값) */
        @JvmStatic
        fun compare(a: String?, b: String?): Int {
            if (a == null) {
                return if (b == null) 0 else -1
            }
            return if (b == null) 1 else a.compareTo(b)
        }
    }
}
