package com.atomeng.devserver

import com.atomeng.devserver.DevSeed.Companion.ENG
import com.atomeng.devserver.DevSeed.Companion.PM
import com.atomeng.devserver.DevSeed.Companion.log
import com.atomeng.devserver.DevSeed.Companion.map
import java.awt.BasicStroke
import java.awt.Color
import java.awt.Font
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.UUID
import javax.imageio.ImageIO

/**
 * dev 시드 — 합성 도면 시트 1장(2026-12-03). FAC 도면 그림 API 로 1층 평면도(합성 PNG, 1600×1131 px ≈ A 계열 비율)를 올리고,
 * 한빛타워 1회차에 그 시트를 쓰는 구역 "1F-도면"(담당 ENG)을 더한다. Flutter 현장 화면이 격자 대신 이 그림 위에 핀을 찍는다.
 * 실제 건물 도면이 아니다(선 · 글자 모두 코드로 그림). API 로만 만든다(직접 SQL 없음).
 */
class DevSeedDrawing(private val s: DevSeed) {

    fun run(project: UUID) {
        val rounds = s.call("GET", "/api/v1/fld/rounds?projectId=$project", null, PM, "PM", null)
        val round = rounds.minByOrNull { it.path("roundNo").asInt(Int.MAX_VALUE) }
        if (round == null) {
            log("도면 시드 건너뜀 — FLD 회차 없음")
            return
        }
        val building = round.get("buildingId").asText()
        val title = URLEncoder.encode("(합성) 1층 평면도", StandardCharsets.UTF_8)
        val sheet = s.multipart("/api/v1/fac/buildings/$building/drawings?title=$title&drawingKind=PLAN",
            "synthetic-1F-plan.png", plan(), PM, "PM")
        val sheetId = sheet.get("sheetId").asText()
        s.call("POST", "/api/v1/fld/rounds/" + round.get("id").asText() + "/zones", map("zoneName", "1F-도면",
            "sheetId", sheetId, "assigneeId", ENG), PM, "PM", null)
        log("도면 시트 1장(" + sheet.get("widthPx").asInt() + "×" + sheet.get("heightPx").asInt() + " px) · 구역 1F-도면")
    }

    companion object {
        /** 합성 평면도: 외벽 · 기둥 격자(X1~X5 · Y1~Y4) · 실 이름 · 계단 · 축척 막대 */
        @JvmStatic
        fun plan(): ByteArray {
            val w = 1600
            val h = 1131
            val img = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
            val g = img.createGraphics()
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            g.color = Color.WHITE
            g.fillRect(0, 0, w, h)
            val left = 160
            val top = 140
            val right = w - 160
            val bottom = h - 170
            val xs = (0 until 5).map { left + (right - left) * it / 4 }
            val ys = (0 until 4).map { top + (bottom - top) * it / 3 }
            // 격자선(1점 쇄선 대신 옅은 선)
            g.color = Color(170, 190, 220)
            g.stroke = BasicStroke(1.5f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10f, floatArrayOf(18f, 6f, 4f, 6f), 0f)
            xs.forEach { g.drawLine(it, top - 70, it, bottom + 70) }
            ys.forEach { g.drawLine(left - 70, it, right + 70, it) }
            // 격자 기호
            g.stroke = BasicStroke(2f)
            g.font = Font(Font.SANS_SERIF, Font.BOLD, 22)
            xs.forEachIndexed { i, x ->
                g.drawOval(x - 22, top - 118, 44, 44)
                g.drawString("X" + (i + 1), x - 14, top - 88)
            }
            ys.forEachIndexed { i, y ->
                g.drawOval(left - 118, y - 22, 44, 44)
                g.drawString("Y" + (i + 1), left - 110, y + 8)
            }
            // 외벽
            g.color = Color(40, 40, 40)
            g.stroke = BasicStroke(10f)
            g.drawRect(left, top, right - left, bottom - top)
            // 내벽(2번 · 3번 줄 일부)
            g.stroke = BasicStroke(5f)
            g.drawLine(xs[2], top, xs[2], ys[2])
            g.drawLine(left, ys[1], xs[1], ys[1])
            g.drawLine(xs[3], ys[2], right, ys[2])
            // 기둥(교차점)
            for (x in xs) {
                for (y in ys) {
                    g.fillRect(x - 12, y - 12, 24, 24)
                }
            }
            // 계단(X4~X5, Y1~Y2)
            g.stroke = BasicStroke(2f)
            val sx = xs[3] + 40
            val sw = xs[4] - xs[3] - 80
            for (i in 0 until 10) {
                val y = ys[0] + 40 + i * (ys[1] - ys[0] - 80) / 10
                g.drawLine(sx, y, sx + sw, y)
            }
            g.font = Font(Font.SANS_SERIF, Font.PLAIN, 26)
            g.drawString("STAIR", sx + sw / 2 - 40, ys[1] - 20)
            g.drawString("OFFICE A", xs[0] + 60, ys[0] + 90)
            g.drawString("OFFICE B", xs[2] + 60, ys[0] + 90)
            g.drawString("HALL", xs[1] + 40, ys[2] + 90)
            g.drawString("STORAGE", xs[3] + 40, ys[2] + 90)
            // 표제 · 축척 막대(합성)
            g.font = Font(Font.SANS_SERIF, Font.BOLD, 30)
            g.drawString("SYNTHETIC 1F PLAN  (dev seed, not a real building)", left, h - 70)
            g.stroke = BasicStroke(4f)
            g.drawLine(right - 300, h - 80, right, h - 80)
            g.font = Font(Font.SANS_SERIF, Font.PLAIN, 22)
            g.drawString("0        5        10 m", right - 300, h - 50)
            g.dispose()
            val out = ByteArrayOutputStream()
            ImageIO.write(img, "png", out)
            return out.toByteArray()
        }
    }
}
