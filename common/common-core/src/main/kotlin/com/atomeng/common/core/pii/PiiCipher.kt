package com.atomeng.common.core.pii

import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * 민감정보 칸 암호화 (설계 03 Step 14 · BR-HRQ-010, 2026-12-03). AES-256-GCM, 키 버전 · 회전을 지원한다.
 *
 * 봉투 형식: `pii:v{버전}:{base64url(IV 12바이트 ‖ 암호문 ‖ 태그 16바이트)}`.
 * 암호화는 늘 활성 버전([activeVersion]) 키로 하고, 복호화는 봉투에 적힌 버전의 키로 한다 → 새 키를 더해 활성 버전을 올린 뒤
 * [needsRotation] 인 행만 [rotate] 로 다시 감싸면 회전이 끝난다(옛 키는 모든 행을 다시 감쌀 때까지 남겨 둔다).
 *
 * AAD(추가 인증 데이터)에 "표 · 행 식별자"(예: `hrq.disability_profile:{employeeId}`)를 넣는다 → 암호문을 다른 행으로 옮기면 복호화가 실패한다.
 * 키 · 평문은 예외 메시지 · 로그에 넣지 않는다. 키는 환경변수(`ATOM_PII_KEY_V{n}` → 속성 `atom.pii.key.v{n}`)로만 받는다.
 * 이 클래스는 Spring 에 기대지 않는다(common-core). 빈 등록 · 운영 가드는 쓰는 모듈이 [fromProperties] 로 한다.
 */
class PiiCipher(keys: Map<Int, ByteArray>, val activeVersion: Int) {

    private val keys: Map<Int, SecretKeySpec>
    private val random = SecureRandom()

    init {
        require(keys.isNotEmpty()) { "PII 키가 하나도 없습니다" }
        require(keys.containsKey(activeVersion)) { "활성 PII 키 버전 v$activeVersion 이 없습니다" }
        for ((v, k) in keys) {
            require(v in 1..MAX_VERSION) { "PII 키 버전은 1..$MAX_VERSION: v$v" }
            require(k.size == KEY_BYTES) { "PII 키 v$v 는 ${KEY_BYTES}바이트(AES-256)여야 합니다: ${k.size}바이트" }
        }
        this.keys = keys.mapValues { (_, k) -> SecretKeySpec(k.copyOf(), "AES") }
    }

    /** 알고 있는 키 버전(오름차순) */
    fun versions(): List<Int> = keys.keys.sorted()

    /** 평문을 활성 키로 암호화한다. aad 는 같은 값으로 복호화해야 한다 */
    fun encrypt(plain: String, aad: String): String {
        val iv = ByteArray(IV_BYTES)
        random.nextBytes(iv)
        val c = cipher(Cipher.ENCRYPT_MODE, activeVersion, iv, aad)
        val ct = c.doFinal(plain.toByteArray(StandardCharsets.UTF_8))
        val body = ByteBuffer.allocate(iv.size + ct.size).put(iv).put(ct).array()
        return PREFIX + "v" + activeVersion + ":" + B64E.encodeToString(body)
    }

    /** @throws IllegalStateException 형식 오류 · 모르는 키 버전 · 위조/다른 행 암호문(태그 불일치). 메시지에 평문 · 키 없음 */
    fun decrypt(envelope: String, aad: String): String {
        val v = versionOf(envelope)
        val body = try {
            B64D.decode(envelope.substring(envelope.indexOf(':', PREFIX.length) + 1))
        } catch (e: IllegalArgumentException) {
            throw IllegalStateException("PII 봉투 형식 오류(base64)")
        }
        if (body.size < IV_BYTES + TAG_BITS / 8) {
            throw IllegalStateException("PII 봉투 형식 오류(길이)")
        }
        val iv = body.copyOfRange(0, IV_BYTES)
        return try {
            val c = cipher(Cipher.DECRYPT_MODE, v, iv, aad)
            String(c.doFinal(body, IV_BYTES, body.size - IV_BYTES), StandardCharsets.UTF_8)
        } catch (e: GeneralSecurityException) {
            throw IllegalStateException("PII 복호화 실패(키 v$v · 위조 또는 다른 행의 암호문)")
        }
    }

    /** 봉투의 키 버전 */
    fun versionOf(envelope: String): Int {
        if (!envelope.startsWith(PREFIX + "v")) {
            throw IllegalStateException("PII 봉투 형식 오류(접두어)")
        }
        val end = envelope.indexOf(':', PREFIX.length)
        val v = if (end < 0) null else envelope.substring(PREFIX.length + 1, end).toIntOrNull()
        if (v == null) {
            throw IllegalStateException("PII 봉투 형식 오류(버전)")
        }
        if (!keys.containsKey(v)) {
            throw IllegalStateException("PII 키 v$v 가 설정에 없습니다(회전 중 옛 키를 지웠는지 확인)")
        }
        return v
    }

    /** 활성 버전이 아닌 키로 감싼 봉투인가(회전 대상) */
    fun needsRotation(envelope: String): Boolean = versionOf(envelope) != activeVersion

    /** 활성 키로 다시 감싼다(평문은 메모리에서만) */
    fun rotate(envelope: String, aad: String): String = encrypt(decrypt(envelope, aad), aad)

    private fun cipher(mode: Int, version: Int, iv: ByteArray, aad: String): Cipher {
        val c = Cipher.getInstance(TRANSFORMATION)
        c.init(mode, keys.getValue(version), GCMParameterSpec(TAG_BITS, iv))
        c.updateAAD(aad.toByteArray(StandardCharsets.UTF_8))
        return c
    }

    companion object {
        const val PREFIX = "pii:"
        const val KEY_BYTES = 32
        const val MAX_VERSION = 9
        private const val IV_BYTES = 12
        private const val TAG_BITS = 128
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private val B64E: Base64.Encoder = Base64.getUrlEncoder().withoutPadding()
        private val B64D: Base64.Decoder = Base64.getUrlDecoder()

        /** 속성 이름: 키 `atom.pii.key.v{n}`(환경변수 `ATOM_PII_KEY_V{n}`, base64 32바이트), 활성 버전 `atom.pii.active-version` */
        const val KEY_PROPERTY_PREFIX = "atom.pii.key.v"
        const val ACTIVE_VERSION_PROPERTY = "atom.pii.active-version"

        /**
         * 개발 · 시험 전용 고정 키(base64, 32바이트 = "atom-dev-test-only-pii-key-0001!"). 공개된 값이라 운영에서 금지한다.
         * 키 속성이 하나도 없는 개발 · 시험 기동은 이 키를 v1 로 쓴다.
         */
        const val DEV_TEST_KEY_B64 = "YXRvbS1kZXYtdGVzdC1vbmx5LXBpaS1rZXktMDAwMSE="

        /**
         * 속성에서 키를 읽어 만든다. [prod] 면 운영 가드: 활성 키가 없거나 · 개발 키이거나 · base64 32바이트가 아니면 기동 거부.
         * 개발 · 시험(prod=false)에서 키가 하나도 없으면 [DEV_TEST_KEY_B64] 를 v1 로 쓴다.
         * @param property 속성 조회 함수(Spring Environment::getProperty 등)
         */
        @JvmStatic
        fun fromProperties(property: (String) -> String?, prod: Boolean): PiiCipher {
            val raw = LinkedHashMap<Int, String>()
            for (v in 1..MAX_VERSION) {
                val s = property(KEY_PROPERTY_PREFIX + v)?.trim()
                if (!s.isNullOrEmpty()) {
                    raw[v] = s
                }
            }
            val activeText = property(ACTIVE_VERSION_PROPERTY)?.trim()
            val active = if (activeText.isNullOrEmpty()) 1 else activeText.toIntOrNull()
                ?: throw IllegalStateException("$ACTIVE_VERSION_PROPERTY 는 정수여야 합니다")
            if (prod) {
                requireUsableKeys(raw, active)
            } else if (raw.isEmpty()) {
                raw[1] = DEV_TEST_KEY_B64
            }
            return PiiCipher(raw.mapValues { (v, s) -> decodeKey(v, s) }, active)
        }

        /** 운영 가드(BR-HRQ-010): 활성 키 필수 · 개발 키 금지 · 모든 키 base64 32바이트 */
        @JvmStatic
        fun requireUsableKeys(keys: Map<Int, String?>, activeVersion: Int) {
            val activeKey = keys[activeVersion]
            if (activeKey.isNullOrBlank()) {
                throw IllegalStateException(
                    "운영 프로필에서는 민감정보 암호화 키 ATOM_PII_KEY_V$activeVersion(속성 $KEY_PROPERTY_PREFIX$activeVersion)가 필요합니다(BR-HRQ-010)",
                )
            }
            for ((v, s) in keys) {
                if (s == null || s.trim() == DEV_TEST_KEY_B64) {
                    throw IllegalStateException("운영 프로필에서 개발 · 시험용 PII 키(v$v)는 쓸 수 없습니다(BR-HRQ-010)")
                }
                decodeKey(v, s)
            }
        }

        private fun decodeKey(v: Int, s: String): ByteArray {
            val k = try {
                Base64.getDecoder().decode(s.trim())
            } catch (e: IllegalArgumentException) {
                throw IllegalStateException("PII 키 v$v 는 base64 여야 합니다(ATOM_PII_KEY_V$v)")
            }
            if (k.size != KEY_BYTES) {
                throw IllegalStateException("PII 키 v$v 는 base64 로 ${KEY_BYTES}바이트여야 합니다(ATOM_PII_KEY_V$v, 지금 ${k.size}바이트)")
            }
            return k
        }
    }
}
