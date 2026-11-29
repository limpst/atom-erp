package com.atomeng.erp.eqp

import com.atomeng.erp.eqp.domain.EqpRules
import com.atomeng.erp.eqp.domain.EquipmentStatus
import com.atomeng.erp.eqp.domain.Geo
import com.atomeng.erp.eqp.domain.QrToken
import java.nio.charset.StandardCharsets
import java.time.LocalDate
import java.util.stream.Stream
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.Arguments
import org.junit.jupiter.params.provider.MethodSource

/** EQP 순수 도메인 단위 테스트 (04-IMPL Step 2 · 5 · 6 · 8 · 11) — 합성 값만 */
class EqpDomainTest {

    companion object {
        /** 설계 A6.1 상태도의 허용 전이(04-IMPL Step 2 표) — 이 외 조합은 모두 거부 */
        val DESIGN: Map<EquipmentStatus, Set<EquipmentStatus>> = mapOf(
            EquipmentStatus.REGISTERED to setOf(EquipmentStatus.AVAILABLE, EquipmentStatus.IN_CALIBRATION),
            EquipmentStatus.AVAILABLE to setOf(EquipmentStatus.RESERVED, EquipmentStatus.CHECKED_OUT,
                EquipmentStatus.CAL_DUE, EquipmentStatus.DISPOSED),
            EquipmentStatus.RESERVED to setOf(EquipmentStatus.AVAILABLE, EquipmentStatus.CHECKED_OUT, EquipmentStatus.CAL_DUE),
            EquipmentStatus.CHECKED_OUT to setOf(EquipmentStatus.AVAILABLE, EquipmentStatus.BROKEN, EquipmentStatus.LOST),
            // 편차: CAL_DUE → CHECKED_OUT 은 QA Override 유효 중 반출 경로(설계 A6.1 에 없음 — README 5장)
            EquipmentStatus.CAL_DUE to setOf(EquipmentStatus.IN_CALIBRATION, EquipmentStatus.CHECKED_OUT),
            EquipmentStatus.IN_CALIBRATION to setOf(EquipmentStatus.AVAILABLE, EquipmentStatus.BROKEN),
            EquipmentStatus.BROKEN to setOf(EquipmentStatus.IN_REPAIR),
            EquipmentStatus.IN_REPAIR to setOf(EquipmentStatus.CAL_DUE, EquipmentStatus.AVAILABLE, EquipmentStatus.DISPOSED),
            EquipmentStatus.LOST to setOf(EquipmentStatus.AVAILABLE, EquipmentStatus.DISPOSED),
            EquipmentStatus.DISPOSED to setOf(),
        )

        @JvmStatic
        fun allPairs(): Stream<Arguments> {
            val out = ArrayList<Arguments>()
            for (from in EquipmentStatus.entries) {
                for (to in EquipmentStatus.entries) {
                    out.add(Arguments.of(from, to, DESIGN.getValue(from).contains(to)))
                }
            }
            return out.stream()
        }
    }

    @ParameterizedTest(name = "{0} → {1} = {2}")
    @MethodSource("allPairs")
    @DisplayName("Step 2: 상태 전이표 100조합 = 설계 A6.1 (+Override 반출 1건), DISPOSED 는 종착")
    fun transitionMatrix(from: EquipmentStatus, to: EquipmentStatus, expected: Boolean) {
        assertThat(from.canTransitionTo(to)).isEqualTo(expected)
    }

    @Test
    @DisplayName("Step 5 (FR-EQP-002 · B7.4): QR 토큰 eqp1.{code}.{epoch}.{sig16} — 검증 성공, 서명 1글자 변조 · 다른 키(회전) · 다른 코드 거부")
    fun qrTokenHmac() {
        val key = "synthetic-qr-secret-32bytes-0001".toByteArray(StandardCharsets.UTF_8)
        val rotated = "synthetic-qr-secret-32bytes-0002".toByteArray(StandardCharsets.UTF_8)
        val t = QrToken.issue("EQ-NDT-RH-0007", 1_760_000_000L, key)
        assertThat(t).matches("^eqp1\\.EQ-NDT-RH-0007\\.1760000000\\.[A-Za-z0-9_-]{16}$")
        val p = QrToken.parse(t)
        assertThat(p.code).isEqualTo("EQ-NDT-RH-0007")
        assertThat(QrToken.verify(p, key)).isTrue()
        assertThat(QrToken.verify(p, rotated)).isFalse()
        val last = t[t.length - 1]
        val tampered = t.substring(0, t.length - 1) + (if (last == 'A') 'B' else 'A')
        assertThat(QrToken.verify(QrToken.parse(tampered), key)).isFalse()
        val otherCode = t.replace("EQ-NDT-RH-0007", "EQ-NDT-RH-0003")
        assertThat(QrToken.verify(QrToken.parse(otherCode), key)).isFalse()
        val otherEpoch = t.replace(".1760000000.", ".1760000001.")
        assertThat(QrToken.verify(QrToken.parse(otherEpoch), key)).isFalse()
        for (bad in listOf("", "eqp2.EQ-NDT-RH-0007.1.abcdefghijklmnop", "eqp1.EQ-NDT-RH-0007.1",
            "eqp1.foo.1.abcdefghijklmnop", "eqp1.EQ-NDT-RH-0007.x.abcdefghijklmnop",
            "eqp1.EQ-NDT-RH-0007.1.short")) {
            assertThatThrownBy { QrToken.parse(bad) }.isInstanceOf(IllegalArgumentException::class.java)
        }
    }

    @Test
    @DisplayName("TC-EQP-010(도메인): 승인 폴리곤 안 경로 → 이탈 없음, 한 점이라도 밖 → 이탈 / 경계 위 점은 안")
    fun pointInPolygon() {
        val ring = listOf(doubleArrayOf(127.000, 37.500), doubleArrayOf(127.010, 37.500),
            doubleArrayOf(127.010, 37.510), doubleArrayOf(127.000, 37.510))
        val inside = listOf(doubleArrayOf(127.005, 37.505, 30.0), doubleArrayOf(127.001, 37.509, 45.0))
        assertThat(Geo.anyOutside(inside, ring)).isFalse()
        assertThat(Geo.pointInPolygon(127.010, 37.505, ring)).isTrue()   // 경계
        val leaves = listOf(doubleArrayOf(127.005, 37.505, 30.0), doubleArrayOf(127.020, 37.505, 40.0))
        assertThat(Geo.anyOutside(leaves, ring)).isTrue()
        // 오목 다각형(L자) — 오목부 점은 밖
        val l = listOf(doubleArrayOf(0.0, 0.0), doubleArrayOf(2.0, 0.0), doubleArrayOf(2.0, 1.0), doubleArrayOf(1.0, 1.0),
            doubleArrayOf(1.0, 2.0), doubleArrayOf(0.0, 2.0))
        assertThat(Geo.pointInPolygon(1.5, 1.5, l)).isFalse()
        assertThat(Geo.pointInPolygon(0.5, 1.5, l)).isTrue()
    }

    @Test
    @DisplayName("규칙: 사용 일수(양 끝 포함) · 차기일 추정(+주기-1일) · 앤빌 80±2 (TC-EQP-007: 77 거부) · Override 7일(TC-EQP-008: 8일 거부)")
    fun rules() {
        assertThat(EqpRules.usageDays(LocalDate.of(2026, 10, 15), LocalDate.of(2026, 10, 15))).isEqualTo(1)
        assertThat(EqpRules.usageDays(LocalDate.of(2026, 10, 15), LocalDate.of(2026, 10, 17))).isEqualTo(3)
        assertThatThrownBy { EqpRules.usageDays(LocalDate.of(2026, 10, 15), LocalDate.of(2026, 10, 14)) }
            .isInstanceOf(IllegalArgumentException::class.java)
        assertThat(EqpRules.estimateNextDue(LocalDate.of(2026, 3, 10), 12)).isEqualTo(LocalDate.of(2027, 3, 9))
        assertThat(EqpRules.anvilWithin(80.4, 80.0, 2.0)).isTrue()
        assertThat(EqpRules.anvilWithin(78.0, 80.0, 2.0)).isTrue()
        assertThat(EqpRules.anvilWithin(77.0, 80.0, 2.0)).isFalse()
        assertThat(EqpRules.anvilWithin(82.01, 80.0, 2.0)).isFalse()
        assertThat(EqpRules.overridePeriodOk(LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 7))).isTrue()
        assertThat(EqpRules.overridePeriodOk(LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 8))).isFalse()
        assertThat(EqpRules.overridePeriodOk(LocalDate.of(2026, 10, 2), LocalDate.of(2026, 10, 1))).isFalse()
    }

    @Test
    @DisplayName("FR-EQP-004: D-60/30/7/0 기준 선택 — 남은 일수 이하인 가장 작은 기준(누락 없는 따라잡기)")
    fun thresholds() {
        val t = listOf(60, 30, 7, 0)
        assertThat(EqpRules.threshold(61, t)).isEmpty()
        assertThat(EqpRules.threshold(60, t)).contains(60)
        assertThat(EqpRules.threshold(45, t)).contains(60)
        assertThat(EqpRules.threshold(30, t)).contains(30)
        assertThat(EqpRules.threshold(8, t)).contains(30)
        assertThat(EqpRules.threshold(7, t)).contains(7)
        assertThat(EqpRules.threshold(1, t)).contains(7)
        assertThat(EqpRules.threshold(0, t)).contains(0)
        assertThat(EqpRules.threshold(-1, t)).isEmpty()
    }
}
