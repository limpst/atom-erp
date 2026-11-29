package com.atomeng.erp.aip.domain.measure

/** 이진 격자(마스크 · 중심선). 행 우선, 범위 밖은 0 으로 본다. 불변처럼 다루되 내부 복사본으로만 수정한다. */
class BinaryGrid private constructor(private val height: Int, private val width: Int, private val cells: BooleanArray) {

    constructor(height: Int, width: Int) : this(requirePositive(height, width), width, BooleanArray(height * width))

    fun height(): Int = height

    fun width(): Int = width

    fun get(r: Int, c: Int): Boolean = r >= 0 && r < height && c >= 0 && c < width && cells[r * width + c]

    fun set(r: Int, c: Int, v: Boolean) {
        cells[r * width + c] = v
    }

    fun count(): Int {
        var n = 0
        for (b in cells) {
            if (b) {
                n++
            }
        }
        return n
    }

    fun copy(): BinaryGrid = BinaryGrid(height, width, cells.copyOf(cells.size))

    /** 두 격자의 교집합(크기 같아야 함) */
    fun and(o: BinaryGrid): BinaryGrid {
        if (o.height != height || o.width != width) {
            throw IllegalArgumentException("격자 크기 불일치")
        }
        val out = BooleanArray(cells.size)
        for (i in out.indices) {
            out[i] = cells[i] && o.cells[i]
        }
        return BinaryGrid(height, width, out)
    }

    /** 켜진 칸 좌표(행 우선) */
    fun points(): List<IntArray> {
        val out = ArrayList<IntArray>()
        for (r in 0 until height) {
            for (c in 0 until width) {
                if (cells[r * width + c]) {
                    out.add(intArrayOf(r, c))
                }
            }
        }
        return out
    }

    companion object {
        private fun requirePositive(height: Int, width: Int): Int {
            if (height <= 0 || width <= 0) {
                throw IllegalArgumentException("격자 크기는 양수여야 합니다")
            }
            return height
        }

        /** 행별 구간 [row, colStart, colEndExclusive] 목록으로 만든다(골든 픽스처 형식) */
        @JvmStatic
        fun fromRuns(height: Int, width: Int, runs: List<IntArray>): BinaryGrid {
            val g = BinaryGrid(height, width)
            for (r in runs) {
                for (c in r[1] until r[2]) {
                    g.set(r[0], c, true)
                }
            }
            return g
        }

        @JvmStatic
        fun fromPoints(height: Int, width: Int, points: List<IntArray>): BinaryGrid {
            val g = BinaryGrid(height, width)
            for (p in points) {
                g.set(p[0], p[1], true)
            }
            return g
        }
    }
}
