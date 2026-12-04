package com.atomeng.erp.fac.domain.location

import java.util.Locale
import java.util.UUID

/**
 * 부재 코드·ltree 경로 규칙 (FR-FAC-006, 설계 B7.3).
 * 코드: {층}-{유형1자}-{그리드} 예) 3F-C-X2Y3, 3F-G-X2Y3-X3Y3, B2-S-X1Y1-X2Y2. 지하는 B{n}, 0층 없음.
 * ltree 라벨은 영숫자·밑줄만 → b_{uuid hex}.f_3.z_1.m_3f_c_x2y3
 */
class MemberCode private constructor() {

    enum class MemberType(private val letter: Char) {
        COL('C'), GIR('G'), BEAM('B'), SLAB('S'), WALL('W'), FDN('F'), STAIR('T'), ETC('E');

        fun letter(): Char = letter
    }

    companion object {
        private val NON_LABEL = Regex("[^a-z0-9]")

        @JvmStatic
        fun floor(level: Int): String {
            if (level == 0) {
                throw IllegalArgumentException("0층은 없음 (지상 1F, 지하 B1)")
            }
            return if (level > 0) "${level}F" else "B${-level}"
        }

        @JvmStatic
        fun column(level: Int, x: String?, y: String?): String =
            floor(level) + "-" + MemberType.COL.letter() + "-" + x + y

        @JvmStatic
        fun girder(level: Int, x1: String?, y1: String?, x2: String?, y2: String?): String =
            floor(level) + "-" + MemberType.GIR.letter() + "-" + x1 + y1 + "-" + x2 + y2

        @JvmStatic
        fun slab(level: Int, x1: String?, y1: String?, x2: String?, y2: String?): String =
            floor(level) + "-" + MemberType.SLAB.letter() + "-" + x1 + y1 + "-" + x2 + y2

        @JvmStatic
        fun member(level: Int, type: MemberType, grid: String?): String =
            floor(level) + "-" + type.letter() + "-" + grid

        @JvmStatic
        fun buildingLabel(buildingId: UUID): String = "b_" + buildingId.toString().replace("-", "")

        /** 임의 코드 → ltree 라벨 (소문자, 영숫자 외 '_') */
        @JvmStatic
        fun label(prefix: String?, code: String): String =
            prefix + "_" + code.lowercase(Locale.ROOT).replace(NON_LABEL, "_")

        @JvmStatic
        fun floorLabel(level: Int): String = if (level > 0) "f_$level" else "f_b${-level}"
    }
}
