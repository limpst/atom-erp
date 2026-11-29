package com.atomeng.erp.fld

import com.atomeng.erp.fld.domain.DefectState
import com.atomeng.erp.fld.domain.Hlc
import com.atomeng.erp.fld.domain.StoredEvent
import com.fasterxml.jackson.databind.ObjectMapper
import java.time.Instant
import java.util.Collections
import java.util.Random
import java.util.UUID
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

/**
 * 05-IMPL Step 3 리듀서 단위 시험 — LWW(HLC) · 잠정 측정 미반영 · remove-wins · AI 제안 집합 · 수렴성(무작위 순서 1,000가지).
 * 모든 데이터는 합성값.
 */
class DefectStateTest {

    @Test
    @DisplayName("HLC: 고정 폭 문자열 사전순 = 시간순, successor 는 항상 더 늦다, 형식 오류 거부")
    fun hlcOrdering() {
        assertThat(Hlc.compare(hlc(1000, 9, "z"), hlc(1001, 0, "a"))).isNegative()
        assertThat(Hlc.compare(hlc(1000, 1, "a"), hlc(1000, 2, "a"))).isNegative()
        val h = Hlc.parse("0001728950400123:0003:d7f3")
        assertThat(h.successor(0, "srv").compareTo(h)).isPositive()
        assertThat(h.successor(1728950400123L + 5, "srv").wallMs).isEqualTo(1728950400128L)
        assertThat(h.pack()).isEqualTo("0001728950400123:0003:d7f3")
        assertThat(Hlc.valid("1728950400123:3:d7f3")).isFalse()
        assertThatThrownBy { Hlc.parse("x") }.isInstanceOf(IllegalArgumentException::class.java)
    }

    @Test
    @DisplayName("측정 필수값(폭 · 길이) 완비 → RECORDED, 늦게 도착한 옛 HLC 값은 무시(LWW)")
    fun lwwAndCompleteness() {
        val s = DefectState(DEFECT)
        s.apply(created())
        assertThat(s.status()).isEqualTo("DRAFT")
        s.apply(ev("DefectMeasured", hlc(2000, 0, "a"), DEV_A, measured("width_mm", "0.30", false)))
        s.apply(ev("DefectMeasured", hlc(2000, 1, "a"), DEV_A, measured("length_m", "2.4", false)))
        assertThat(s.status()).isEqualTo("RECORDED")
        // 오프라인 기기 B 의 더 이른 HLC 값이 나중에 도착 → 무시
        s.apply(ev("DefectMeasured", hlc(1500, 0, "b"), DEV_B, measured("width_mm", "0.10", false)))
        assertThat(s.attrs().get("width_mm").decimalValue()).isEqualByComparingTo("0.30")
        assertThat(s.versionVector()).containsKeys(DEV_A.toString(), DEV_B.toString())
        assertThat(s.version()).isEqualTo(4L)
    }

    @Test
    @DisplayName("TC-FLD-014(리듀서): 서버 재검증 실패(잠정) 측정은 attrs 미반영 → 필수값 미완 DRAFT")
    fun provisionalMeasurementNotApplied() {
        val s = DefectState(DEFECT)
        s.apply(created())
        s.apply(ev("DefectMeasured", hlc(2000, 0, "a"), DEV_A, measured("width_mm", "0.30", true)))
        s.apply(ev("DefectMeasured", hlc(2000, 1, "a"), DEV_A, measured("length_m", "2.4", false)))
        assertThat(s.attrs().has("width_mm")).isFalse()
        assertThat(s.status()).isEqualTo("DRAFT")
    }

    @Test
    @DisplayName("BR-FLD-006 remove-wins · AI 제안(첨부 − 결정) · 사진 LWW · 검수 LWW")
    fun removeWinsAiPhotos() {
        val s = DefectState(DEFECT)
        s.apply(created())
        s.apply(ev("DefectMeasured", hlc(2000, 0, "a"), DEV_A, measured("width_mm", "0.30", false)))
        s.apply(ev("DefectMeasured", hlc(2000, 1, "a"), DEV_A, measured("length_m", "2.4", false)))
        val sug = UUID.randomUUID()
        s.apply(ev("AiSuggestionAttached", hlc(3000, 0, "srv"), DEV_A, "{\"suggestionId\":\"$sug\"}"))
        assertThat(s.status()).isEqualTo("AI_SUGGESTED")
        s.apply(ev("AiSuggestionDecided", hlc(3001, 0, "a"), DEV_A,
            "{\"suggestionId\":\"$sug\",\"decision\":\"REJECTED\"}"))
        assertThat(s.status()).isEqualTo("RECORDED")
        val photo = UUID.randomUUID()
        s.apply(ev("PhotoAttached", hlc(3100, 0, "a"), DEV_A, "{\"photoId\":\"$photo\"}"))
        s.apply(ev("PhotoDetached", hlc(3050, 0, "b"), DEV_B, "{\"photoId\":\"$photo\"}"))   // 옛 분리 → 무시
        assertThat(s.attachedPhotos()).containsExactly(photo.toString())
        s.apply(ev("DefectVerified", hlc(4000, 0, "srv"), DEV_A, "{\"zoneId\":\"$ZONE\"}"))
        assertThat(s.status()).isEqualTo("VERIFIED")
        s.apply(ev("DefectRemoved", hlc(4100, 0, "a"), DEV_A, "{\"reason\":\"중복 기록\"}"))
        s.apply(ev("DefectUnverified", hlc(4200, 0, "srv"), DEV_A, "{\"reason\":\"잠금 해제 재조사\"}"))
        s.apply(ev("DefectMeasured", hlc(5000, 0, "b"), DEV_B, measured("width_mm", "0.50", false)))
        assertThat(s.status()).isEqualTo("REMOVED")
        assertThat(s.removedReason()).isEqualTo("중복 기록")
    }

    @Test
    @DisplayName("05-IMPL Step 3 수렴성: 같은 이벤트 집합을 1,000가지 무작위 순서로 적용해도 최종 내용 동일(측정 필드 포함)")
    fun convergence() {
        val rnd = Random(20261019L)
        val create = created()
        val rest = ArrayList<StoredEvent>()
        val items = arrayOf("width_mm", "length_m", "depth_mm")
        val devices = arrayOf(DEV_A, DEV_B)
        val photos = listOf(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID())
        for (i in 0 until 60) {
            val dev = devices[rnd.nextInt(2)]
            val node = if (dev === DEV_A) "a" else "b"
            val h = hlc(2000L + rnd.nextInt(500), i, node)   // 기기별 HLC 는 유일(같은 wall 이면 counter 증가)
            when (rnd.nextInt(6)) {
                0 -> rest.add(ev("DefectMeasured", h, dev,
                    measured(items[rnd.nextInt(3)], "0." + (10 + rnd.nextInt(80)), rnd.nextInt(5) == 0)))
                1 -> rest.add(ev("DefectAttributesSet", h, dev,
                    "{\"fields\":{\"memo\":\"합성 메모 " + rnd.nextInt(100) + "\",\"direction\":\"V\"}}"))
                2 -> rest.add(ev("DefectGeometryChanged", h, dev, "{\"geomNorm\":{\"type\":\"LineString\"," +
                    "\"coords\":[[0." + rnd.nextInt(9) + ",0.2],[0.3,0.4]]}}"))
                3 -> rest.add(ev(if (rnd.nextBoolean()) "PhotoAttached" else "PhotoDetached", h, dev,
                    "{\"photoId\":\"" + photos[rnd.nextInt(3)] + "\"}"))
                4 -> rest.add(ev("DefectClassified", h, dev, "{\"typeCode\":\"CRK\",\"subtypeCode\":\"S" +
                    rnd.nextInt(4) + "\"}"))
                else -> rest.add(ev("VoiceMemoAttached", h, dev, "{\"voiceMemoId\":\"" + UUID.randomUUID() +
                    "\",\"transcript\":\"합성 음성\"}"))
            }
        }
        val expected = replay(create, rest).contentView()
        for (k in 0 until 1000) {
            val shuffled = ArrayList(rest)
            Collections.shuffle(shuffled, rnd)
            assertThat(replay(create, shuffled).contentView()).isEqualTo(expected)
        }
    }

    @Test
    @DisplayName("알 수 없는 이벤트 유형은 리듀서가 거부")
    fun unknownEvent() {
        val p = OM.createObjectNode()
        val e = StoredEvent(1, UUID.randomUUID(), DEFECT, ROUND, ZONE, "DefectExploded", p, hlc(1, 0, "a"),
            DEV_A, ACTOR, false, Instant.now())
        assertThatThrownBy { DefectState(DEFECT).apply(e) }.isInstanceOf(IllegalArgumentException::class.java)
    }

    companion object {
        @JvmField
        val OM = ObjectMapper()

        @JvmField
        val DEFECT: UUID = UUID.randomUUID()

        @JvmField
        val ROUND: UUID = UUID.randomUUID()

        @JvmField
        val ZONE: UUID = UUID.randomUUID()

        @JvmField
        val DEV_A: UUID = UUID.fromString("00000000-0000-7000-8000-00000000000a")

        @JvmField
        val DEV_B: UUID = UUID.fromString("00000000-0000-7000-8000-00000000000b")

        @JvmField
        val ACTOR: UUID = UUID.randomUUID()
        var seq: Long = 0

        @JvmStatic
        fun hlc(wall: Long, c: Int, node: String): String = Hlc(wall, c, node).pack()

        @JvmStatic
        fun ev(type: String, hlc: String, device: UUID, payloadJson: String): StoredEvent {
            seq++
            return StoredEvent(seq, UUID.randomUUID(), DEFECT, ROUND, ZONE, type, OM.readTree(payloadJson), hlc, device,
                ACTOR, false, Instant.ofEpochMilli(1_760_000_000_000L + seq))
        }

        @JvmStatic
        fun created(): StoredEvent = ev("DefectCreated", hlc(1000, 0, "a"), DEV_A,
            """
            {"zoneId":"%s","typeCode":"CRK","subtypeCode":"FLEXURE",
             "geomNorm":{"type":"LineString","coords":[[0.1,0.2],[0.3,0.4]]},"_server":{"code":"CRK-0001"}}
            """.trimIndent().format(ZONE))

        @JvmStatic
        fun measured(item: String, value: String, provisional: Boolean): String =
            """
            {"item":"%s","value":%s,"unit":"mm","method":"INSTRUMENT","equipmentId":"%s",
             "measuredAt":"2026-10-15T10:21:00+09:00","_server":{"measurementId":"%s","provisional":%s}}
            """.trimIndent().format(item, value, UUID.randomUUID(), UUID.randomUUID(), provisional)

        private fun replay(create: StoredEvent, rest: List<StoredEvent>): DefectState {
            val s = DefectState(DEFECT)
            s.apply(create)
            rest.forEach { s.apply(it) }
            return s
        }
    }
}
