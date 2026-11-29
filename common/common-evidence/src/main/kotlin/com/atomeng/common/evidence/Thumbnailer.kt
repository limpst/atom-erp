package com.atomeng.common.evidence

import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.UncheckedIOException
import java.util.Optional
import javax.imageio.ImageIO

/**
 * 썸네일 생성 (설계 11.2-8: 320px). 운영은 libvips 워커(webp)로 교체 예정 — 여기서는 JDK ImageIO(PNG).
 *
 * 보안 검토 CORE-01(c): 압축 폭탄(작은 파일 · 거대한 해상도) 방어 — 헤더의 가로 × 세로를 먼저 읽어
 * [MAX_PIXELS] 를 넘으면 디코드하지 않고 empty. 디코드는 서브샘플링으로 메모리를 줄인다.
 */
open class Thumbnailer(private val maxPixels: Long) {

    constructor() : this(MAX_PIXELS)

    /** 이미지가 아니거나 화소 상한을 넘으면 empty */
    open fun thumbnail(image: InputStream, maxEdge: Int): Optional<ByteArray> {
        try {
            val iis = ImageIO.createImageInputStream(image) ?: return Optional.empty()
            iis.use {
                val readers = ImageIO.getImageReaders(iis)
                if (!readers.hasNext()) {
                    return Optional.empty()
                }
                val reader = readers.next()
                val src: BufferedImage
                try {
                    reader.setInput(iis, true, true)
                    val w0 = reader.getWidth(0).toLong()
                    val h0 = reader.getHeight(0).toLong()
                    if (w0 <= 0 || h0 <= 0 || w0 * h0 > maxPixels) {
                        return Optional.empty()
                    }
                    val param = reader.defaultReadParam
                    val sub = maxOf(1L, maxOf(w0, h0) / (maxEdge * 2L)).toInt()
                    param.setSourceSubsampling(sub, sub, 0, 0)
                    src = reader.read(0, param)
                } finally {
                    reader.dispose()
                }
                val scale = minOf(1.0, maxEdge.toDouble() / maxOf(src.width, src.height))
                val w = maxOf(1, Math.round(src.width * scale).toInt())
                val h = maxOf(1, Math.round(src.height * scale).toInt())
                val dst = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
                val g = dst.createGraphics()
                try {
                    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
                    g.drawImage(src, 0, 0, w, h, null)
                } finally {
                    g.dispose()
                }
                val out = ByteArrayOutputStream()
                ImageIO.write(dst, "png", out)
                return Optional.of(out.toByteArray())
            }
        } catch (e: IOException) {
            throw UncheckedIOException(e)
        }
    }

    companion object {
        const val THUMB_EDGE = 320

        /** 디코드 허용 최대 화소 수(1억 화소 ≈ 12000 × 8000, 현장 카메라 최대치 이상) */
        const val MAX_PIXELS = 100_000_000L
    }
}
