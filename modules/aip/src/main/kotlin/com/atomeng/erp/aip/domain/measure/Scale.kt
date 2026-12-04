package com.atomeng.erp.aip.domain.measure

import com.atomeng.common.core.text.isBlankJava
import java.util.Objects

/**
 * 사진 스케일(mm/px)과 그 불확도. source = ARUCO · LASER · GAUGE · MANUAL · NONE.
 * NONE(또는 mm/px 없음)이면 폭 수치를 만들지 않는다(BR-AIP-002).
 *
 * Java 판은 compact 생성자가 source 를 정규화(null · 공백 → NONE)하는 record 였다. @JvmRecord 는 생성자에서 값을 바꿀 수 없어
 * 같은 생성자 · 접근자(`source()` …) · equals/hashCode/toString(레코드 형식)을 가진 일반 클래스로 옮겼다.
 */
class Scale(source: String?, mmPerPx: Double?, mmPerPxUncert: Double?, reprojErrPx: Double?) {

    private val source: String = if (source == null || source.isBlankJava()) "NONE" else source
    private val mmPerPx: Double? = mmPerPx
    private val mmPerPxUncert: Double? = mmPerPxUncert
    private val reprojErrPx: Double? = reprojErrPx

    init {
        if (mmPerPx != null) {
            val v: Double = mmPerPx
            if (!(v > 0.0)) {
                throw IllegalArgumentException("mm/px 는 양수여야 합니다")
            }
        }
    }

    fun source(): String = source

    fun mmPerPx(): Double? = mmPerPx

    fun mmPerPxUncert(): Double? = mmPerPxUncert

    fun reprojErrPx(): Double? = reprojErrPx

    fun valid(): Boolean = "NONE" != source && mmPerPx != null

    override fun equals(other: Any?): Boolean =
        this === other || (other is Scale && source == other.source && mmPerPx == other.mmPerPx &&
            mmPerPxUncert == other.mmPerPxUncert && reprojErrPx == other.reprojErrPx)

    override fun hashCode(): Int = Objects.hash(source, mmPerPx, mmPerPxUncert, reprojErrPx)

    override fun toString(): String =
        "Scale[source=$source, mmPerPx=$mmPerPx, mmPerPxUncert=$mmPerPxUncert, reprojErrPx=$reprojErrPx]"

    companion object {
        @JvmField
        val NONE: Scale = Scale("NONE", null, null, null)

        @JvmStatic
        fun manual(mmPerPx: Double, uncert: Double): Scale = Scale("MANUAL", mmPerPx, uncert, null)

        @JvmStatic
        fun invalid(reprojErrPx: Double?): Scale = Scale("NONE", null, null, reprojErrPx)
    }
}
