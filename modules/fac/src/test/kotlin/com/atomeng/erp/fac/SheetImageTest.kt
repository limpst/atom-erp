package com.atomeng.erp.fac

import com.atomeng.erp.fac.domain.drawing.SheetImage
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

/** 도면 시트 그림 판별 (2026-12-03) — 형식은 매직 바이트, 크기는 머리만 읽는다. 합성 그림만 쓴다. */
internal class SheetImageTest {

    private fun encode(w: Int, h: Int, format: String): ByteArray {
        val img = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
        val g = img.createGraphics()
        g.drawLine(0, 0, w - 1, h - 1)
        g.dispose()
        val out = ByteArrayOutputStream()
        ImageIO.write(img, format, out)
        return out.toByteArray()
    }

    @Test
    @DisplayName("PNG · JPEG 는 형식과 크기(px)를 돌려준다")
    fun pngAndJpeg() {
        assertThat(SheetImage.inspect(encode(320, 200, "png"))).isEqualTo(SheetImage.Info("image/png", 320, 200))
        assertThat(SheetImage.inspect(encode(64, 48, "jpg"))).isEqualTo(SheetImage.Info("image/jpeg", 64, 48))
    }

    @Test
    @DisplayName("빈 파일 · 다른 형식(GIF · PDF) · 머리가 깨진 PNG 는 거부")
    fun rejectsOtherFormats() {
        assertThatThrownBy { SheetImage.inspect(ByteArray(0)) }
            .isInstanceOfSatisfying(SheetImage.Rejected::class.java) { assertThat(it.reason).isEqualTo("EMPTY") }
        assertThatThrownBy { SheetImage.inspect(encode(10, 10, "gif")) }
            .isInstanceOfSatisfying(SheetImage.Rejected::class.java) { assertThat(it.reason).isEqualTo("FORMAT") }
        assertThatThrownBy { SheetImage.inspect("%PDF-1.7 합성".toByteArray()) }
            .isInstanceOfSatisfying(SheetImage.Rejected::class.java) { assertThat(it.reason).isEqualTo("FORMAT") }
        val broken = encode(10, 10, "png").copyOf(12)   // 서명만 있고 IHDR 이 잘림
        assertThatThrownBy { SheetImage.inspect(broken) }
            .isInstanceOfSatisfying(SheetImage.Rejected::class.java) { assertThat(it.reason).isEqualTo("FORMAT") }
    }

    @Test
    @DisplayName("한 변 16384 px 초과는 디코딩 전에 거부(머리의 크기만 보고)")
    fun rejectsHugeDimensions() {
        // IHDR 의 width 를 20000 으로 바꾼 합성 PNG(CRC 는 판독기가 머리 읽기에서 검사하지 않음)
        val png = encode(10, 10, "png")
        png[16] = 0; png[17] = 0; png[18] = 0x4E; png[19] = 0x20
        assertThatThrownBy { SheetImage.inspect(png) }
            .isInstanceOfSatisfying(SheetImage.Rejected::class.java) { assertThat(it.reason).isEqualTo("DIMENSIONS") }
    }
}
