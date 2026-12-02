package com.atomeng.erp.fac.domain.drawing

import java.io.ByteArrayInputStream
import java.io.IOException
import javax.imageio.ImageIO

/**
 * 도면 시트 그림 판별 (2026-12-03). 매직 바이트로 형식을 정하고, 그림 전체를 풀지 않고 머리(header)만 읽어 크기(px)를 얻는다
 * — 압축 폭탄(작은 파일 · 거대한 픽셀 수)을 디코딩 전에 막는다. 허용 형식은 PNG · JPEG 둘뿐(브라우저 · Android 가 바로 그린다).
 */
class SheetImage private constructor() {

    /** 판별 결과 */
    @JvmRecord
    data class Info(val mimeType: String, val widthPx: Int, val heightPx: Int)

    /** 판별 실패 사유(code = 업무 오류 코드에 붙일 짧은 이름) */
    class Rejected(val reason: String, message: String) : RuntimeException(message)

    companion object {
        /** 원본 상한 20 MB — A0 도면 300 dpi PNG 도 대개 이 안에 든다 */
        const val MAX_BYTES: Long = 20L * 1024 * 1024

        /** 한 변 상한(px) — 브라우저 · 모바일 GPU 텍스처 한도 */
        const val MAX_SIDE_PX: Int = 16_384

        /** 전체 픽셀 상한(1억) — 디코딩 메모리 약 400 MB(RGBA) 이하 */
        const val MAX_PIXELS: Long = 100_000_000L

        @JvmStatic
        fun sniff(head: ByteArray): String? = when {
            head.size >= 8 && head[0] == 0x89.toByte() && head[1] == 'P'.code.toByte() && head[2] == 'N'.code.toByte() &&
                head[3] == 'G'.code.toByte() && head[4] == 0x0D.toByte() && head[5] == 0x0A.toByte() &&
                head[6] == 0x1A.toByte() && head[7] == 0x0A.toByte() -> "image/png"
            head.size >= 3 && head[0] == 0xFF.toByte() && head[1] == 0xD8.toByte() && head[2] == 0xFF.toByte() -> "image/jpeg"
            else -> null
        }

        /**
         * @throws Rejected EMPTY · TOO_LARGE · FORMAT · DIMENSIONS
         */
        @JvmStatic
        fun inspect(bytes: ByteArray): Info {
            if (bytes.isEmpty()) {
                throw Rejected("EMPTY", "빈 파일")
            }
            if (bytes.size > MAX_BYTES) {
                throw Rejected("TOO_LARGE", "도면 그림 상한 $MAX_BYTES 바이트 초과")
            }
            val mime = sniff(bytes.copyOf(minOf(bytes.size, 16)))
                ?: throw Rejected("FORMAT", "PNG · JPEG 만 받습니다(파일 내용 기준)")
            val (w, h) = try {
                dimensions(bytes, if (mime == "image/png") "png" else "jpeg")
            } catch (e: IOException) {
                throw Rejected("FORMAT", "그림 머리를 읽을 수 없습니다: " + e.message)
            }
            if (w <= 0 || h <= 0 || w > MAX_SIDE_PX || h > MAX_SIDE_PX || w.toLong() * h > MAX_PIXELS) {
                throw Rejected("DIMENSIONS", "그림 크기 ${w}×$h px 은 허용 범위(한 변 ≤ $MAX_SIDE_PX, 전체 ≤ $MAX_PIXELS 픽셀) 밖")
            }
            return Info(mime, w, h)
        }

        private fun dimensions(bytes: ByteArray, format: String): Pair<Int, Int> {
            ImageIO.createImageInputStream(ByteArrayInputStream(bytes)).use { iis ->
                val readers = ImageIO.getImageReadersByFormatName(format)
                if (iis == null || !readers.hasNext()) {
                    throw IOException("$format 판독기 없음")
                }
                val reader = readers.next()
                try {
                    reader.setInput(iis, true, true)
                    return reader.getWidth(0) to reader.getHeight(0)
                } finally {
                    reader.dispose()
                }
            }
        }
    }
}
