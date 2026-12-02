package com.atomeng.erp.rpt.application

import com.atomeng.common.core.text.isBlankJava as jblank
import java.time.Duration
import org.springframework.boot.context.properties.ConfigurationProperties

/**
 * atom.rpt.* — facilityClass = 기본 시설물 분류(rule table 선택), pdf.gotenbergUrl 이 비어 있으면 스텁 PDF 변환기.
 *
 * Kotlin 전환: Java record 의 compact constructor 정규화(빈 값 → BLD_RC, pdf 없음 → 기본값)를 생성자 바인딩 클래스로 옮겼다.
 * 접근자 이름은 record 와 같다(`facilityClass()` · `pdf()`).
 */
@ConfigurationProperties(prefix = "atom.rpt")
class RptProperties(facilityClass: String?, pdf: Pdf?) {

    @get:JvmName("facilityClass")
    val facilityClass: String = if (facilityClass == null || facilityClass.jblank()) "BLD_RC" else facilityClass

    @get:JvmName("pdf")
    val pdf: Pdf = pdf ?: Pdf(null, null)

    override fun equals(other: Any?): Boolean =
        other is RptProperties && facilityClass == other.facilityClass && pdf == other.pdf

    override fun hashCode(): Int = 31 * facilityClass.hashCode() + pdf.hashCode()

    override fun toString(): String = "RptProperties[facilityClass=$facilityClass, pdf=$pdf]"

    class Pdf(gotenbergUrl: String?, timeout: Duration?) {

        @get:JvmName("gotenbergUrl")
        val gotenbergUrl: String? = gotenbergUrl

        @get:JvmName("timeout")
        val timeout: Duration = timeout ?: Duration.ofMinutes(10)

        fun gotenbergEnabled(): Boolean = gotenbergUrl != null && !gotenbergUrl.jblank()

        override fun equals(other: Any?): Boolean =
            other is Pdf && gotenbergUrl == other.gotenbergUrl && timeout == other.timeout

        override fun hashCode(): Int = 31 * (gotenbergUrl?.hashCode() ?: 0) + timeout.hashCode()

        override fun toString(): String = "Pdf[gotenbergUrl=$gotenbergUrl, timeout=$timeout]"
    }
}
