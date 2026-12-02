package com.atomeng.erp.fcd.domain.features

import com.atomeng.common.core.text.isBlankJava
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.io.UncheckedIOException
import java.nio.charset.StandardCharsets
import java.time.LocalDate
import java.util.Objects
import java.util.regex.Pattern

/**
 * 공휴일 캘린더 (대체공휴일 · 임시공휴일 포함). 설계는 core 캘린더 조회지만 core 에 아직 없어
 * `fcd/kr-holidays.csv`(프로토타입의 holidays.KR 2024–2028 내보내기)를 쓴다 — core 캘린더 생기면 교체.
 */
class HolidayCalendar(days: Set<LocalDate>) {

    private val days: Set<LocalDate> = java.util.Set.copyOf(days)

    fun isHoliday(d: LocalDate): Boolean = days.contains(d)

    fun isOffday(d: LocalDate): Boolean = d.dayOfWeek.value >= 6 || isHoliday(d)

    /** 영업일 n일 후 (소명 기한 BR-FCD-011) */
    fun addBusinessDays(d: LocalDate, n0: Int): LocalDate {
        var n = n0
        var cur = d
        while (n > 0) {
            cur = cur.plusDays(1)
            if (!isOffday(cur)) {
                n--
            }
        }
        return cur
    }

    companion object {
        private val COMMA: Pattern = Pattern.compile(",")

        @JvmStatic
        fun fromClasspath(): HolidayCalendar {
            try {
                Objects.requireNonNull(HolidayCalendar::class.java.getResourceAsStream("/fcd/kr-holidays.csv")).use { input ->
                    BufferedReader(InputStreamReader(input, StandardCharsets.UTF_8)).use { r ->
                        val s: MutableSet<LocalDate> = hashSetOf()
                        r.lines().skip(1).filter { l -> !l.isBlankJava() }
                            .forEach { l -> s.add(LocalDate.parse(COMMA.split(l)[0])) }
                        return HolidayCalendar(s)
                    }
                }
            } catch (e: IOException) {
                throw UncheckedIOException(e)
            }
        }
    }
}
