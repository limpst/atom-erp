package com.atomeng.common.core.pii

import java.util.Base64
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

/** 민감정보 암호화(AES-256-GCM, 키 버전 · 회전) — 합성 키 · 합성 값만 */
class PiiCipherTest {

    private val k1 = ByteArray(32) { 1 }
    private val k2 = ByteArray(32) { 2 }
    private fun b64(k: ByteArray) = Base64.getEncoder().encodeToString(k)

    @Test
    @DisplayName("왕복: 같은 AAD 로 복호화, 매번 다른 IV(같은 평문도 다른 암호문), 봉투에 평문이 보이지 않는다")
    fun roundTrip() {
        val c = PiiCipher(mapOf(1 to k1), 1)
        val a = c.encrypt("SEVERE|1989-01-01|", "hrq.disability_profile:row-1")
        val b = c.encrypt("SEVERE|1989-01-01|", "hrq.disability_profile:row-1")
        assertThat(a).startsWith("pii:v1:").isNotEqualTo(b).doesNotContain("SEVERE")
        assertThat(c.decrypt(a, "hrq.disability_profile:row-1")).isEqualTo("SEVERE|1989-01-01|")
        assertThat(c.decrypt(b, "hrq.disability_profile:row-1")).isEqualTo("SEVERE|1989-01-01|")
    }

    @Test
    @DisplayName("다른 행 AAD · 위조 · 모르는 버전 · 형식 오류는 IllegalStateException, 메시지에 평문이 없다")
    fun tamperAndMisuse() {
        val c = PiiCipher(mapOf(1 to k1), 1)
        val e = c.encrypt("MILD|2020-02-02|", "t:row-1")
        assertThatThrownBy { c.decrypt(e, "t:row-2") }.isInstanceOf(IllegalStateException::class.java)
            .message().doesNotContain("MILD")
        val flipped = e.substring(0, e.length - 2) + (if (e.endsWith("A")) "BB" else "AA")
        assertThatThrownBy { c.decrypt(flipped, "t:row-1") }.isInstanceOf(IllegalStateException::class.java)
        assertThatThrownBy { c.decrypt(e.replace("pii:v1:", "pii:v7:"), "t:row-1") }.hasMessageContaining("v7")
        assertThatThrownBy { c.decrypt("plain-text", "t:row-1") }.isInstanceOf(IllegalStateException::class.java)
        assertThatThrownBy { c.decrypt("pii:v1:!!!", "t:row-1") }.isInstanceOf(IllegalStateException::class.java)
    }

    @Test
    @DisplayName("회전: v1 로 감싼 값을 v2 활성 cipher 가 읽고(needsRotation=true) rotate 로 v2 봉투가 된다, v1 만 아는 cipher 는 v2 를 못 읽는다")
    fun rotation() {
        val old = PiiCipher(mapOf(1 to k1), 1)
        val env1 = old.encrypt("SEVERE|2001-01-01|2030-12-31", "t:r")
        val both = PiiCipher(mapOf(1 to k1, 2 to k2), 2)
        assertThat(both.needsRotation(env1)).isTrue()
        val env2 = both.rotate(env1, "t:r")
        assertThat(env2).startsWith("pii:v2:")
        assertThat(both.needsRotation(env2)).isFalse()
        assertThat(both.decrypt(env2, "t:r")).isEqualTo("SEVERE|2001-01-01|2030-12-31")
        assertThatThrownBy { old.decrypt(env2, "t:r") }.hasMessageContaining("v2")
        assertThat(both.versions()).containsExactly(1, 2)
    }

    @Test
    @DisplayName("키 검사: 32바이트가 아니면 · 활성 버전 키가 없으면 거부")
    fun keyValidation() {
        assertThatThrownBy { PiiCipher(mapOf(1 to ByteArray(16)), 1) }.isInstanceOf(IllegalArgumentException::class.java)
        assertThatThrownBy { PiiCipher(mapOf(1 to k1), 2) }.isInstanceOf(IllegalArgumentException::class.java)
        assertThatThrownBy { PiiCipher(mapOf(), 1) }.isInstanceOf(IllegalArgumentException::class.java)
    }

    @Test
    @DisplayName("fromProperties: 개발 · 시험은 키가 없으면 고정 시험 키 v1, 운영은 키 없음 · 개발 키 · 짧은 키 · base64 아님을 거부")
    fun fromProperties() {
        val dev = PiiCipher.fromProperties({ null }, false)
        assertThat(dev.activeVersion).isEqualTo(1)
        val fixed = PiiCipher(mapOf(1 to Base64.getDecoder().decode(PiiCipher.DEV_TEST_KEY_B64)), 1)
        assertThat(fixed.decrypt(dev.encrypt("x", "a"), "a")).isEqualTo("x")

        assertThatThrownBy { PiiCipher.fromProperties({ null }, true) }.hasMessageContaining("ATOM_PII_KEY_V1")
        val devKeyInProd = mapOf("atom.pii.key.v1" to PiiCipher.DEV_TEST_KEY_B64)
        assertThatThrownBy { PiiCipher.fromProperties({ devKeyInProd[it] }, true) }.hasMessageContaining("개발")
        val short = mapOf("atom.pii.key.v1" to b64(ByteArray(31) { 9 }))
        assertThatThrownBy { PiiCipher.fromProperties({ short[it] }, true) }.hasMessageContaining("32")
        val notB64 = mapOf("atom.pii.key.v1" to "not base64 !!")
        assertThatThrownBy { PiiCipher.fromProperties({ notB64[it] }, true) }.hasMessageContaining("base64")
        // 활성 v2 인데 v2 키가 없음
        val noActive = mapOf("atom.pii.key.v1" to b64(k1), "atom.pii.active-version" to "2")
        assertThatThrownBy { PiiCipher.fromProperties({ noActive[it] }, true) }.hasMessageContaining("ATOM_PII_KEY_V2")

        val ok = mapOf("atom.pii.key.v1" to b64(k1), "atom.pii.key.v2" to b64(k2), "atom.pii.active-version" to "2")
        val prod = PiiCipher.fromProperties({ ok[it] }, true)
        assertThat(prod.activeVersion).isEqualTo(2)
        assertThat(prod.versions()).containsExactly(1, 2)
    }
}
