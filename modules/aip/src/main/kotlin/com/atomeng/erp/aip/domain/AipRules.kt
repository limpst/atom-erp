package com.atomeng.erp.aip.domain

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.MapperFeature
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.SerializationFeature
import com.fasterxml.jackson.databind.json.JsonMapper
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.NoSuchAlgorithmException
import java.util.Collections
import java.util.HexFormat
import java.util.UUID

/** AIP 순수 규칙 모음 — 입력 해시 · 학습 적격 2단계(BR-AIP-012) · 라우팅 버킷(B7.11) · 라벨 우선순위(Step 8). */
class AipRules private constructor() {

    companion object {
        /** 키 정렬 · 공백 없는 정규 JSON(입력 해시 · 출력 해시용) */
        @JvmField
        val CANONICAL: ObjectMapper = JsonMapper.builder()
            .configure(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS, true)
            .configure(MapperFeature.SORT_PROPERTIES_ALPHABETICALLY, true).build()

        @JvmStatic
        fun sha256Hex(b: ByteArray): String {
            try {
                return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(b))
            } catch (e: NoSuchAlgorithmException) {
                throw IllegalStateException(e)
            }
        }

        @JvmStatic
        fun sha256Hex(s: String): String = sha256Hex(s.toByteArray(StandardCharsets.UTF_8))

        /** 정규 JSON(객체 키 재귀 정렬) 문자열 */
        @JvmStatic
        fun canonical(node: JsonNode?): String {
            try {
                val tree: Any? = CANONICAL.treeToValue(node ?: CANONICAL.nullNode(), Any::class.java)
                return CANONICAL.writeValueAsString(tree)
            } catch (e: Exception) {
                throw IllegalArgumentException("정규 JSON 변환 실패", e)
            }
        }

        /**
         * 입력 정규화 해시 (11-IMPL Step 1): sha256(정렬된 첨부 sha256 목록 줄바꿈 연결 + "|" + 정규 params).
         * 같은 사진 묶음 · 같은 파라미터면 순서가 달라도 같은 값.
         */
        @JvmStatic
        fun inputHash(attachmentSha256s: List<String>?, params: JsonNode?): String {
            val s = ArrayList<String>(attachmentSha256s ?: listOf())
            Collections.sort(s)
            return sha256Hex(s.joinToString("\n") + "|" + canonical(params))
        }

        /**
         * BR-AIP-012 ① 결정 시점: training_eligible 은 항상 false. (b) 고객 동의 ∧ (c) 블러 완료면 라벨링 큐 후보로만 등록.
         * 수락(ACCEPTED)은 "약한 양성" 표본 — acceptSampled 가 참일 때만 후보.
         */
        @JvmStatic
        fun labelQueueCandidate(decision: String?, consent: Boolean, blurDone: Boolean, acceptSampled: Boolean): Boolean {
            val base = "ACCEPTED" != decision || acceptSampled
            return base && consent && blurDone
        }

        /** BR-AIP-012 ② 데이터셋 커밋 시점: (a) 검수 승인 ∧ (b) 동의 ∧ (c) 블러 — 모두 참인 피드백만 true 로 바꾼다 */
        @JvmStatic
        fun trainingEligibleAtCommit(adjudicationApproved: Boolean, consent: Boolean, blurDone: Boolean): Boolean =
            adjudicationApproved && consent && blurDone

        /** 라벨링 우선순위: 거절 · 저신뢰 우선 (11-IMPL Step 8) */
        @JvmStatic
        fun labelPriority(confidence: Double, decision: String): Double {
            val base = 1.0 - confidence
            return base + when (decision) {
                "REJECTED" -> 1.0
                "MODIFIED" -> 0.5
                else -> 0.0
            }
        }

        /** 수락 약한 양성 결정론적 표본(제안 id 해시 기준 rate 비율) */
        @JvmStatic
        fun acceptSampled(suggestionId: UUID, rate: Double): Boolean = bucket(suggestionId) < Math.round(rate * 100)

        /**
         * 라우팅 버킷 0–99 (설계 B7.11: 같은 사진은 항상 같은 경로) — murmur3_32(seed 0) of UUID 16바이트(big-endian).
         */
        @JvmStatic
        fun bucket(subjectId: UUID): Int {
            val b = ByteBuffer.allocate(16)
            b.putLong(subjectId.mostSignificantBits).putLong(subjectId.leastSignificantBits)
            return Math.floorMod(murmur3x86_32(b.array(), 0), 100)
        }

        /** MurmurHash3 x86 32bit, seed 0 (Guava murmur3_32_fixed 와 같은 값) */
        @JvmStatic
        fun murmur3(data: ByteArray): Int = murmur3x86_32(data, 0)

        @JvmStatic
        internal fun murmur3x86_32(data: ByteArray, seed: Int): Int {
            val c1 = 0xcc9e2d51.toInt()
            val c2 = 0x1b873593
            var h1 = seed
            val len = data.size
            val nblocks = len / 4
            for (i in 0 until nblocks) {
                var k1 = (data[i * 4].toInt() and 0xff) or ((data[i * 4 + 1].toInt() and 0xff) shl 8) or
                    ((data[i * 4 + 2].toInt() and 0xff) shl 16) or ((data[i * 4 + 3].toInt() and 0xff) shl 24)
                k1 *= c1
                k1 = k1.rotateLeft(15)
                k1 *= c2
                h1 = h1 xor k1
                h1 = h1.rotateLeft(13)
                h1 = h1 * 5 + 0xe6546b64.toInt()
            }
            var k1 = 0
            val tail = nblocks * 4
            // Java 판 switch fall-through(3 → 2 → 1) 를 풀어 쓴 것
            val rem = len and 3
            if (rem >= 3) {
                k1 = k1 xor ((data[tail + 2].toInt() and 0xff) shl 16)
            }
            if (rem >= 2) {
                k1 = k1 xor ((data[tail + 1].toInt() and 0xff) shl 8)
            }
            if (rem >= 1) {
                k1 = k1 xor (data[tail].toInt() and 0xff)
                k1 *= c1
                k1 = k1.rotateLeft(15)
                k1 *= c2
                h1 = h1 xor k1
            }
            h1 = h1 xor len
            h1 = h1 xor (h1 ushr 16)
            h1 *= 0x85ebca6b.toInt()
            h1 = h1 xor (h1 ushr 13)
            h1 *= 0xc2b2ae35.toInt()
            h1 = h1 xor (h1 ushr 16)
            return h1
        }

        /** canary 비율 안이면 canary, 아니면 production (설계 B7.11) */
        @JvmStatic
        fun route(subjectId: UUID, canaryPct: Int?): String =
            if (canaryPct != null && bucket(subjectId) < canaryPct) "canary" else "production"
    }
}
