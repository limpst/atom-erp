package com.atomeng.erp.aip.application

import com.atomeng.common.core.text.isBlankJava
import java.time.Duration
import java.util.Objects
import org.springframework.boot.context.properties.ConfigurationProperties

/**
 * atom.aip.* —
 * worker.baseUrl 이 비어 있으면 워커 비활성(기본): 동기 호출은 DISABLED, 비동기 Job 은 QUEUED 로 대기(NFR-AIP-03 — ERP 기능 영향 없음).
 * 워커는 사내 로컬 주소만(예 http://127.0.0.1:8090) — 외부 송신 금지(BR-AIP-011).
 * scheduler.enabled = 큐 처리 · 리퍼 · 감사 파티션 · 누락 탐지 스케줄러, lease = 워커 임대 시간(B7.4 120초),
 * suggestion.acceptSampleRate = 수락 약한 양성 표본 비율(BR-AIP-012 ①), expireDays = 미확인 제안 만료(A6.2 30일),
 * audit.gapGrace = 성공 후 감사 행이 이 시간 안에 없으면 누락으로 본다(TC-AIP-017).
 *
 * Java 판은 compact 생성자에서 null 을 기본값으로 바꾸는 record 였다. @JvmRecord 는 생성자에서 값을 바꿀 수 없어
 * 같은 생성자(null 허용) · 접근자(`worker()` …) · equals/hashCode/toString(레코드 형식)을 가진 일반 클래스로 옮겼다.
 * Spring Boot 는 하나뿐인 생성자로 바인딩한다(Java 판과 같은 생성자 바인딩).
 */
@ConfigurationProperties(prefix = "atom.aip")
class AipProperties(worker: Worker?, scheduler: Scheduler?, suggestion: Suggestion?, audit: Audit?) {

    private val worker: Worker = worker ?: Worker(null, null, null, null, null)
    private val scheduler: Scheduler = scheduler ?: Scheduler(null, null, null)
    private val suggestion: Suggestion = suggestion ?: Suggestion(null, null, null)
    private val audit: Audit = audit ?: Audit(null)

    fun worker(): Worker = worker

    fun scheduler(): Scheduler = scheduler

    fun suggestion(): Suggestion = suggestion

    fun audit(): Audit = audit

    override fun equals(other: Any?): Boolean =
        this === other || (other is AipProperties && worker == other.worker && scheduler == other.scheduler &&
            suggestion == other.suggestion && audit == other.audit)

    override fun hashCode(): Int = Objects.hash(worker, scheduler, suggestion, audit)

    override fun toString(): String = "AipProperties[worker=$worker, scheduler=$scheduler, suggestion=$suggestion, audit=$audit]"

    /**
     * @param sharedSecret 워커 요청 HMAC 공유 비밀(보안 검토 AIP-06, 32바이트 이상, 환경변수 ATOM_AIP_WORKER_SECRET) —
     *                     워커를 켜면(baseUrl) 필수, 없거나 짧으면 기동 실패
     * @param allowedHosts 루프백 밖에서 허용할 워커 호스트(정확히 일치). 기본 비어 있음 = 루프백만
     */
    class Worker(
        baseUrl: String?, connectTimeout: Duration?, defaultTimeout: Duration?, sharedSecret: String?,
        allowedHosts: List<String>?,
    ) {
        private val baseUrl: String? = baseUrl
        private val connectTimeout: Duration = connectTimeout ?: Duration.ofSeconds(3)
        private val defaultTimeout: Duration = defaultTimeout ?: Duration.ofMinutes(2)
        private val sharedSecret: String? = sharedSecret
        private val allowedHosts: List<String> =
            if (allowedHosts == null) listOf() else java.util.Collections.unmodifiableList(ArrayList(allowedHosts))

        fun baseUrl(): String? = baseUrl

        fun connectTimeout(): Duration = connectTimeout

        fun defaultTimeout(): Duration = defaultTimeout

        fun sharedSecret(): String? = sharedSecret

        fun allowedHosts(): List<String> = allowedHosts

        override fun toString(): String =   // 비밀은 출력하지 않는다
            "Worker[baseUrl=" + baseUrl + ", allowedHosts=" + allowedHosts + ", sharedSecret=" +
                (if (sharedSecret == null || sharedSecret.isEmpty()) "<unset>" else "<set>") + "]"

        fun enabled(): Boolean = baseUrl != null && !baseUrl.isBlankJava()

        override fun equals(other: Any?): Boolean =
            this === other || (other is Worker && baseUrl == other.baseUrl && connectTimeout == other.connectTimeout &&
                defaultTimeout == other.defaultTimeout && sharedSecret == other.sharedSecret &&
                allowedHosts == other.allowedHosts)

        override fun hashCode(): Int = Objects.hash(baseUrl, connectTimeout, defaultTimeout, sharedSecret, allowedHosts)
    }

    class Scheduler(enabled: Boolean?, pollInterval: Duration?, lease: Duration?) {
        private val enabled: Boolean = enabled == null || enabled
        private val pollInterval: Duration = pollInterval ?: Duration.ofSeconds(2)
        private val lease: Duration = lease ?: Duration.ofSeconds(120)

        fun enabled(): Boolean? = enabled

        fun pollInterval(): Duration = pollInterval

        fun lease(): Duration = lease

        override fun equals(other: Any?): Boolean =
            this === other || (other is Scheduler && enabled == other.enabled && pollInterval == other.pollInterval &&
                lease == other.lease)

        override fun hashCode(): Int = Objects.hash(enabled, pollInterval, lease)

        override fun toString(): String = "Scheduler[enabled=$enabled, pollInterval=$pollInterval, lease=$lease]"
    }

    class Suggestion(acceptSampleRate: Double?, expireDays: Int?, minConfidence: Double?) {
        private val acceptSampleRate: Double = acceptSampleRate ?: 0.2
        private val expireDays: Int = expireDays ?: 30
        private val minConfidence: Double = minConfidence ?: 0.35

        fun acceptSampleRate(): Double? = acceptSampleRate

        fun expireDays(): Int? = expireDays

        fun minConfidence(): Double? = minConfidence

        override fun equals(other: Any?): Boolean =
            this === other || (other is Suggestion && acceptSampleRate == other.acceptSampleRate &&
                expireDays == other.expireDays && minConfidence == other.minConfidence)

        override fun hashCode(): Int = Objects.hash(acceptSampleRate, expireDays, minConfidence)

        override fun toString(): String =
            "Suggestion[acceptSampleRate=$acceptSampleRate, expireDays=$expireDays, minConfidence=$minConfidence]"
    }

    class Audit(gapGrace: Duration?) {
        private val gapGrace: Duration = gapGrace ?: Duration.ofMinutes(10)

        fun gapGrace(): Duration = gapGrace

        override fun equals(other: Any?): Boolean = this === other || (other is Audit && gapGrace == other.gapGrace)

        override fun hashCode(): Int = Objects.hash(gapGrace)

        override fun toString(): String = "Audit[gapGrace=$gapGrace]"
    }
}
