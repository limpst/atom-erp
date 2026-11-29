package com.atomeng.erp.rpt.domain.drawing

import com.atomeng.erp.rpt.domain.snapshot.SnapshotDocument.Defect
import java.awt.BasicStroke
import java.awt.Color
import java.awt.Font
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.UncheckedIOException
import java.util.Comparator
import javax.imageio.ImageIO

/**
 * 외관조사망도 미리보기 PNG (HWPX 삽입용, 06-IMPL Step 7 의 Batik 300dpi 대신 Java2D 단순 래스터).
 * DXF 와 같은 좌표(mm)를 이미지 픽셀로 축척한다. 결정적(같은 입력 = 같은 그림).
 */
object DefectMapPng {

    @JvmRecord
    @Suppress("ArrayInDataClass")   // Java record 와 같이 배열은 참조 비교
    data class Png(val bytes: ByteArray, val widthPx: Int, val heightPx: Int)

    /** 높이 상한 = 가로 × 4 (SEC-RPT-01) */
    internal const val MAX_ASPECT = 4

    @JvmStatic
    fun render(input: List<Defect>, widthPx: Int): Png {
        val defects: List<Defect> = input.stream().sorted(Comparator.comparing { d: Defect -> d.id!! }).toList()
        var minX = Double.MAX_VALUE
        var minY = Double.MAX_VALUE
        var maxX = -Double.MAX_VALUE
        var maxY = -Double.MAX_VALUE
        val shapes = ArrayList<List<DoubleArray>>()
        for (d in defects) {
            val pts = ArrayList<DoubleArray>()
            val polyline = d.polyline
            if (polyline != null) {
                for (p in polyline) {
                    if (p != null && p.size >= 2 && p[0] != null && p[1] != null
                        && p[0]!!.toDouble().isFinite() && p[1]!!.toDouble().isFinite()) {
                        pts.add(doubleArrayOf(p[0]!!.toDouble(), p[1]!!.toDouble()))
                    }
                }
            }
            shapes.add(pts)
            for (p in pts) {
                minX = Math.min(minX, p[0])
                minY = Math.min(minY, p[1])
                maxX = Math.max(maxX, p[0])
                maxY = Math.max(maxY, p[1])
            }
        }
        if (minX > maxX) {
            minX = 0.0
            minY = 0.0
            maxX = 10_000.0
            maxY = 10_000.0
        }
        val pad = 1500.0
        minX -= pad
        minY -= pad
        maxX += pad
        maxY += pad
        val x0 = minX
        val yTop = maxY
        // SEC-RPT-01: 세로로 긴 좌표(예: Y 범위 1e9 mm)는 가로 축척만 쓰면 높이가 수억 px 가 되어 OOM.
        // 높이를 가로의 MAX_ASPECT 배로 묶고, 두 축 중 더 작은 축척을 같이 쓴다(가로 · 세로 비율 유지).
        val scale = Math.min(widthPx / (maxX - minX), widthPx.toDouble() * MAX_ASPECT / (maxY - minY))
        val heightPx = Math.min(widthPx * MAX_ASPECT, Math.max(200, Math.ceil((maxY - minY) * scale).toInt()))
        val img = BufferedImage(widthPx, heightPx, BufferedImage.TYPE_INT_RGB)
        val g = img.createGraphics()
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF)
            g.color = Color.WHITE
            g.fillRect(0, 0, widthPx, heightPx)
            g.color = Color(200, 200, 200)
            g.drawRect(2, 2, widthPx - 5, heightPx - 5)
            g.font = Font(Font.SANS_SERIF, Font.PLAIN, 12)
            for (i in defects.indices) {
                val d = defects[i]
                val pts = shapes[i]
                if (pts.isEmpty()) {
                    continue
                }
                val xs = pts.stream().mapToInt { p -> Math.round((p[0] - x0) * scale).toInt() }.toArray()
                val ys = pts.stream().mapToInt { p -> Math.round((yTop - p[1]) * scale).toInt() }.toArray()
                val type = d.defectType ?: "CRACK"
                when (type) {
                    "CRACK" -> {
                        g.color = Color.RED
                        g.stroke = BasicStroke(2f)
                        if (xs.size >= 2) {
                            g.drawPolyline(xs, ys, xs.size)
                        } else {
                            g.drawLine(xs[0], ys[0], xs[0] + 8, ys[0])
                        }
                    }
                    "SPALL" -> {
                        g.color = Color(0, 140, 0)
                        val w = if (xs.size >= 2) Math.max(4, Math.abs(xs[1] - xs[0])) else 8
                        val h = if (xs.size >= 2) Math.max(4, Math.abs(ys[1] - ys[0])) else 8
                        g.fillRect(Math.min(xs[0], if (xs.size >= 2) xs[1] else xs[0]),
                            Math.min(ys[0], if (ys.size >= 2) ys[1] else ys[0]), w, h)
                    }
                    "REBAR_EXPOSURE" -> {
                        g.color = Color.MAGENTA
                        g.fillPolygon(intArrayOf(xs[0], xs[0] + 8, xs[0] + 4), intArrayOf(ys[0], ys[0], ys[0] - 8), 3)
                    }
                    else -> {
                        g.color = Color.BLUE
                        g.drawOval(xs[0] - 4, ys[0] - 4, 8, 8)
                    }
                }
                g.color = Color.DARK_GRAY
                g.drawString(d.id, xs[0] + 4, ys[0] - 4)
            }
        } finally {
            g.dispose()
        }
        val out = ByteArrayOutputStream()
        try {
            ImageIO.write(img, "png", out)
        } catch (e: IOException) {
            throw UncheckedIOException(e)
        }
        return Png(out.toByteArray(), widthPx, heightPx)
    }
}
