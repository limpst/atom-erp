package com.atomeng.erp.fld.application

import java.math.BigDecimal
import java.time.Duration
import java.util.Objects
import org.springframework.boot.context.properties.ConfigurationProperties

/**
 * atom.fld.* — sync.maxOps(push 배치 상한 500) · sync.visibilityWindow(가시성 지연 창, 05-IMPL Step 10) ·
 * sync.clockDriftWarn(5분, A8-5) · sync.geometryConflictWindow(5분, B7.2) · upload.maxChunkBytes(5MB) ·
 * upload.sessionTtl(7일) · ai.discrepancyRatio(2.0, A8-8).
 *
 * Java 판은 compact 생성자에서 null 을 기본값으로 바꾸는 record 였다. @JvmRecord 는 생성자에서 값을 바꿀 수 없어
 * 같은 생성자(null 허용) · 접근자(`sync()` …, 박싱 형 그대로) · equals/hashCode/toString(레코드 형식)을 가진 일반 클래스로 옮겼다.
 * Spring Boot 는 하나뿐인 생성자로 바인딩한다(Java 판과 같은 생성자 바인딩).
 */
@ConfigurationProperties(prefix = "atom.fld")
class FldProperties(sync: Sync?, upload: Upload?, ai: Ai?) {

    private val sync: Sync = sync ?: Sync(null, null, null, null, null)
    private val upload: Upload = upload ?: Upload(null, null, null, null)
    private val ai: Ai = ai ?: Ai(null)

    fun sync(): Sync = sync

    fun upload(): Upload = upload

    fun ai(): Ai = ai

    override fun equals(other: Any?): Boolean =
        this === other || (other is FldProperties && sync == other.sync && upload == other.upload && ai == other.ai)

    override fun hashCode(): Int = Objects.hash(sync, upload, ai)

    override fun toString(): String = "FldProperties[sync=$sync, upload=$upload, ai=$ai]"

    /**
     * @param maxFutureSkew 기기 HLC 가 서버 시각보다 이만큼 넘게 미래면 op 거부(HLC_IN_FUTURE, SEC-2026-10-19) — 미래 시각으로
     *                      LWW 를 항상 이기거나 16자리 wallMs 를 넘겨 정렬을 깨는 것을 막는다. 기본 24시간(오프라인 기기 여유).
     */
    class Sync(
        maxOps: Int?, visibilityWindow: Duration?, clockDriftWarn: Duration?, geometryConflictWindow: Duration?,
        maxFutureSkew: Duration?,
    ) {
        private val maxOps: Int = maxOps ?: 500
        private val visibilityWindow: Duration = visibilityWindow ?: Duration.ofSeconds(2)
        private val clockDriftWarn: Duration = clockDriftWarn ?: Duration.ofMinutes(5)
        private val geometryConflictWindow: Duration = geometryConflictWindow ?: Duration.ofMinutes(5)
        private val maxFutureSkew: Duration = maxFutureSkew ?: Duration.ofHours(24)

        fun maxOps(): Int? = maxOps

        fun visibilityWindow(): Duration = visibilityWindow

        fun clockDriftWarn(): Duration = clockDriftWarn

        fun geometryConflictWindow(): Duration = geometryConflictWindow

        fun maxFutureSkew(): Duration = maxFutureSkew

        override fun equals(other: Any?): Boolean =
            this === other || (other is Sync && maxOps == other.maxOps && visibilityWindow == other.visibilityWindow &&
                clockDriftWarn == other.clockDriftWarn && geometryConflictWindow == other.geometryConflictWindow &&
                maxFutureSkew == other.maxFutureSkew)

        override fun hashCode(): Int = Objects.hash(maxOps, visibilityWindow, clockDriftWarn, geometryConflictWindow, maxFutureSkew)

        override fun toString(): String = "Sync[maxOps=$maxOps, visibilityWindow=$visibilityWindow, clockDriftWarn=$clockDriftWarn, " +
            "geometryConflictWindow=$geometryConflictWindow, maxFutureSkew=$maxFutureSkew]"
    }

    /**
     * 업로드 한도 — <b>보안 검토 FLD-02b 확정값(2026-10-26, 권장안 승인)</b>. 운영 기본값이며 설정으로만 바꾼다
     * (`atom.fld.upload.*`, application.yml 에 같은 값을 명시). 근거: 현장 기기(태블릿 · 드론 카메라) 원본 사진은
     * 대개 5~30MB 라 50MB 면 여유가 있고, 동시에 열린 세션 20개 · 7일 만료면 오프라인 1주 현장 작업도 수용하면서
     * TEMP 디스크 고갈(세션 남발)을 막는다. 첨부 공통 상한 `atom.attachment.max-bytes` 도 같은 50MB(core AttachmentService).
     *
     * @param maxChunkBytes          PATCH 청크 상한(FR-FLD-017, 5MB)
     * @param sessionTtl             업로드 세션 만료(7일) — 지나면 PATCH 410 FLD-410-001 · FldUploadJanitor 가 EXPIRED
     * @param maxFileBytes           사진 원본 최대 크기(50MB) — 넘으면 413 FLD-413-002
     * @param maxOpenSessionsPerUser 사용자당 동시에 열린 업로드 세션 수(20) — 넘으면 429 FLD-429-001
     */
    class Upload(maxChunkBytes: Int?, sessionTtl: Duration?, maxFileBytes: Long?, maxOpenSessionsPerUser: Int?) {
        private val maxChunkBytes: Int = maxChunkBytes ?: DEFAULT_MAX_CHUNK_BYTES
        private val sessionTtl: Duration = sessionTtl ?: DEFAULT_SESSION_TTL
        private val maxFileBytes: Long = maxFileBytes ?: DEFAULT_MAX_FILE_BYTES
        private val maxOpenSessionsPerUser: Int = maxOpenSessionsPerUser ?: DEFAULT_MAX_OPEN_SESSIONS_PER_USER

        fun maxChunkBytes(): Int? = maxChunkBytes

        fun sessionTtl(): Duration = sessionTtl

        fun maxFileBytes(): Long? = maxFileBytes

        fun maxOpenSessionsPerUser(): Int? = maxOpenSessionsPerUser

        override fun equals(other: Any?): Boolean =
            this === other || (other is Upload && maxChunkBytes == other.maxChunkBytes && sessionTtl == other.sessionTtl &&
                maxFileBytes == other.maxFileBytes && maxOpenSessionsPerUser == other.maxOpenSessionsPerUser)

        override fun hashCode(): Int = Objects.hash(maxChunkBytes, sessionTtl, maxFileBytes, maxOpenSessionsPerUser)

        override fun toString(): String = "Upload[maxChunkBytes=$maxChunkBytes, sessionTtl=$sessionTtl, " +
            "maxFileBytes=$maxFileBytes, maxOpenSessionsPerUser=$maxOpenSessionsPerUser]"

        companion object {
            const val DEFAULT_MAX_CHUNK_BYTES: Int = 5 * 1024 * 1024

            @JvmField
            val DEFAULT_SESSION_TTL: Duration = Duration.ofDays(7)
            const val DEFAULT_MAX_FILE_BYTES: Long = 50L * 1024 * 1024
            const val DEFAULT_MAX_OPEN_SESSIONS_PER_USER: Int = 20
        }
    }

    class Ai(discrepancyRatio: BigDecimal?) {
        private val discrepancyRatio: BigDecimal = discrepancyRatio ?: BigDecimal("2.0")

        fun discrepancyRatio(): BigDecimal = discrepancyRatio

        override fun equals(other: Any?): Boolean = this === other || (other is Ai && discrepancyRatio == other.discrepancyRatio)

        override fun hashCode(): Int = Objects.hash(discrepancyRatio)

        override fun toString(): String = "Ai[discrepancyRatio=$discrepancyRatio]"
    }
}
