package com.atomeng.erp.aip.domain

import java.math.BigDecimal
import java.math.RoundingMode
import java.nio.charset.StandardCharsets
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * 드론 영상 · 프레임 순수 규칙 (Notion 설계 아이디어 G, V0065) — I/O 없음.
 * <ul>
 *   <li>[videoMime]: 영상 앞 바이트(ISO BMFF `ftyp` 상자)로 실제 형식 판별 — 신고 MIME 을 믿지 않는다(CORE-01(c) 와 같은 원칙)</li>
 *   <li>[locate]: 비행 기록 경로(시간 균등 표본)에서 프레임 시각의 위치를 선형 보간(비행 시간 밖이면 위치 없음)</li>
 *   <li>[memo]: 결함 초안 메모에 남길 프레임 위치 문장(시간 · GPS · 고도 · 출처)</li>
 * </ul>
 */
class DroneFrameRules private constructor() {

    /** 위치 — alt 는 이륙 지점 기준 고도(m, 비행 기록 값) */
    @JvmRecord
    data class Position(val lat: BigDecimal, val lng: BigDecimal, val altM: BigDecimal?)

    companion object {
        private val SEOUL: ZoneId = ZoneId.of("Asia/Seoul")
        private val KST: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

        /** 받는 영상 형식(신고 MIME) */
        @JvmField
        val VIDEO_MIME: Set<String> = setOf("video/mp4", "video/quicktime")

        /**
         * 앞 12바이트 이상으로 판별: `....ftyp{brand}` → brand `qt  ` 이면 video/quicktime, 그 밖 ISO BMFF 는 video/mp4.
         * 이미지 계열 브랜드(heic · avif 등)는 영상이 아니므로 null.
         */
        @JvmStatic
        fun videoMime(head: ByteArray?): String? {
            if (head == null || head.size < 12 || "ftyp" != String(head, 4, 4, StandardCharsets.US_ASCII)) {
                return null
            }
            val brand = String(head, 8, 4, StandardCharsets.US_ASCII)
            if (brand in IMAGE_BRANDS) {
                return null
            }
            return if (brand == "qt  ") "video/quicktime" else "video/mp4"
        }

        private val IMAGE_BRANDS: Set<String> = setOf("heic", "heix", "hevc", "heim", "heis", "mif1", "msf1", "avif", "avis")

        /**
         * 프레임 시각의 위치 — track = [[lng, lat, alt?], …] 을 started~ended 에 균등하게 놓고 선형 보간.
         * 점이 하나면 그 점, 비행 시간 밖이거나 경로가 비면 null. 좌표는 소수 6자리 · 고도 1자리(HALF_UP).
         */
        @JvmStatic
        fun locate(track: List<DoubleArray>?, startedAt: Instant?, endedAt: Instant?, at: Instant?): Position? {
            if (track.isNullOrEmpty() || startedAt == null || endedAt == null || at == null || !endedAt.isAfter(startedAt) ||
                at.isBefore(startedAt) || at.isAfter(endedAt) || track.any { it.size < 2 }
            ) {
                return null
            }
            if (track.size == 1) {
                return position(track[0][1], track[0][0], track[0].getOrNull(2))
            }
            val total = Duration.between(startedAt, endedAt).toMillis().toDouble()
            val x = Duration.between(startedAt, at).toMillis().toDouble() / total * (track.size - 1)
            val i = Math.min(Math.floor(x).toInt(), track.size - 2)
            val f = x - i
            val a = track[i]
            val b = track[i + 1]
            val alt = if (a.size >= 3 && b.size >= 3) a[2] + (b[2] - a[2]) * f else null
            return position(a[1] + (b[1] - a[1]) * f, a[0] + (b[0] - a[0]) * f, alt)
        }

        private fun position(lat: Double, lng: Double, alt: Double?): Position =
            Position(BigDecimal.valueOf(lat).setScale(6, RoundingMode.HALF_UP),
                BigDecimal.valueOf(lng).setScale(6, RoundingMode.HALF_UP),
                alt?.let { BigDecimal.valueOf(it).setScale(1, RoundingMode.HALF_UP) })

        /** 영상 안 시각 표기 mm:ss.s (1시간 이상은 h:mm:ss.s) */
        @JvmStatic
        fun clock(tMs: Long): String {
            val tenths = (tMs + 50) / 100
            val s = tenths / 10
            val frac = tenths % 10
            val h = s / 3600
            val m = (s % 3600) / 60
            val sec = s % 60
            return if (h > 0) "%d:%02d:%02d.%d".format(h, m, sec, frac) else "%02d:%02d.%d".format(m, sec, frac)
        }

        /**
         * 결함 초안 메모(위치 메타). 예:
         * "드론 프레임 #3 · 영상 00:24.0 · 촬영 2026-12-10 10:15:24 KST · GPS 37.505000, 127.005000 · 고도 45.0 m(비행 기록 보간) · 현장 합성 현장"
         */
        @JvmStatic
        fun memo(frameIndex: Int, tMs: Long, capturedAt: Instant?, lat: BigDecimal?, lng: BigDecimal?, altM: BigDecimal?,
                 geoSource: String, siteName: String?, facilityName: String?): String {
            val sb = StringBuilder("드론 프레임 #").append(frameIndex).append(" · 영상 ").append(clock(tMs))
            if (capturedAt != null) {
                sb.append(" · 촬영 ").append(KST.format(capturedAt.atZone(SEOUL))).append(" KST")
            }
            if (lat != null && lng != null) {
                sb.append(" · GPS ").append(lat.toPlainString()).append(", ").append(lng.toPlainString())
                if (altM != null) {
                    sb.append(" · 고도 ").append(altM.toPlainString()).append(" m")
                }
                sb.append(if (geoSource == "TELEMETRY") "(영상 텔레메트리)" else "(비행 기록 보간)")
            } else {
                sb.append(" · 위치 없음(텔레메트리 · 비행 기록 없음)")
            }
            if (!siteName.isNullOrBlank()) {
                sb.append(" · 현장 ").append(siteName)
            }
            if (!facilityName.isNullOrBlank()) {
                sb.append(" · 시설물 ").append(facilityName)
            }
            return sb.toString()
        }
    }
}
