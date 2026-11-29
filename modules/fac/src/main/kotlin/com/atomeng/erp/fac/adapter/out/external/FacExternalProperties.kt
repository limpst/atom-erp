package com.atomeng.erp.fac.adapter.out.external

import java.time.Duration
import org.springframework.boot.context.properties.ConfigurationProperties

/**
 * 공공 API 설정 (설계 02 B8). 키는 환경변수로만 주입(커밋 금지, NFR-FAC-04). 키가 비면 ACL 은 NOT_CONFIGURED → 수기 모드.
 * ⚠️ 엔드포인트·파라미터는 공공데이터포털 명세서 최신본 확인 필요.
 *
 * Kotlin 전환(2026-11-29): Java record 의 compact constructor 기본값 보정(null → 기본값)은 Kotlin `@JvmRecord` 로
 * 같은 생성자 signature 를 지키며 옮길 수 없어(생성자 인자를 다시 대입 불가) 생성자 바인딩 클래스로 옮겼다.
 * 생성자 · 접근자(`juso()` · `baseUrl()` …) 이름과 형, equals · hashCode 의미는 record 와 같다.
 */
@ConfigurationProperties("atom.fac.external")
class FacExternalProperties(juso: Juso?, buildingRegister: BuildingRegister?) {

    private val juso: Juso = juso ?: Juso(null, null, null, null)
    private val buildingRegister: BuildingRegister = buildingRegister
        ?: BuildingRegister(null, null, null, null, null, null, null, null)

    fun juso(): Juso = juso
    fun buildingRegister(): BuildingRegister = buildingRegister

    override fun equals(other: Any?): Boolean =
        other is FacExternalProperties && juso == other.juso && buildingRegister == other.buildingRegister

    override fun hashCode(): Int = 31 * juso.hashCode() + buildingRegister.hashCode()

    override fun toString(): String = "FacExternalProperties[juso=$juso, buildingRegister=$buildingRegister]"

    /** 행정안전부 도로명주소 검색 API */
    class Juso(baseUrl: String?, confmKey: String?, connectTimeout: Duration?, readTimeout: Duration?) {
        private val baseUrl: String = baseUrl ?: "https://business.juso.go.kr/addrlink"
        private val confmKey: String? = confmKey
        private val connectTimeout: Duration = connectTimeout ?: Duration.ofSeconds(2)
        private val readTimeout: Duration = readTimeout ?: Duration.ofSeconds(3)

        fun baseUrl(): String = baseUrl
        fun confmKey(): String? = confmKey
        fun connectTimeout(): Duration = connectTimeout
        fun readTimeout(): Duration = readTimeout

        override fun equals(other: Any?): Boolean =
            other is Juso && baseUrl == other.baseUrl && confmKey == other.confmKey
                && connectTimeout == other.connectTimeout && readTimeout == other.readTimeout

        override fun hashCode(): Int {
            var h = baseUrl.hashCode()
            h = 31 * h + (confmKey?.hashCode() ?: 0)
            h = 31 * h + connectTimeout.hashCode()
            h = 31 * h + readTimeout.hashCode()
            return h
        }

        override fun toString(): String =
            "Juso[baseUrl=$baseUrl, confmKey=$confmKey, connectTimeout=$connectTimeout, readTimeout=$readTimeout]"
    }

    /** 공공데이터포털 건축HUB 건축물대장정보 서비스 */
    class BuildingRegister(
        baseUrl: String?,
        serviceKey: String?,
        connectTimeout: Duration?,
        readTimeout: Duration?,
        maxAttempts: Int?,
        initialBackoff: Duration?,
        dailyQuota: Int?,
        cacheTtl: Duration?,
    ) {
        private val baseUrl: String = baseUrl ?: "https://apis.data.go.kr/1613000/BldRgstHubService"
        private val serviceKey: String? = serviceKey
        private val connectTimeout: Duration = connectTimeout ?: Duration.ofSeconds(2)
        private val readTimeout: Duration = readTimeout ?: Duration.ofSeconds(5)
        private val maxAttempts: Int = maxAttempts ?: 3
        private val initialBackoff: Duration = initialBackoff ?: Duration.ofMillis(500)
        private val dailyQuota: Int = dailyQuota ?: 10_000
        private val cacheTtl: Duration = cacheTtl ?: Duration.ofHours(24)

        fun baseUrl(): String = baseUrl
        fun serviceKey(): String? = serviceKey
        fun connectTimeout(): Duration = connectTimeout
        fun readTimeout(): Duration = readTimeout

        /** record 원본과 같은 형(Integer) */
        fun maxAttempts(): Int? = maxAttempts
        fun initialBackoff(): Duration = initialBackoff

        /** record 원본과 같은 형(Integer) */
        fun dailyQuota(): Int? = dailyQuota
        fun cacheTtl(): Duration = cacheTtl

        override fun equals(other: Any?): Boolean =
            other is BuildingRegister && baseUrl == other.baseUrl && serviceKey == other.serviceKey
                && connectTimeout == other.connectTimeout && readTimeout == other.readTimeout
                && maxAttempts == other.maxAttempts && initialBackoff == other.initialBackoff
                && dailyQuota == other.dailyQuota && cacheTtl == other.cacheTtl

        override fun hashCode(): Int {
            var h = baseUrl.hashCode()
            h = 31 * h + (serviceKey?.hashCode() ?: 0)
            h = 31 * h + connectTimeout.hashCode()
            h = 31 * h + readTimeout.hashCode()
            h = 31 * h + maxAttempts
            h = 31 * h + initialBackoff.hashCode()
            h = 31 * h + dailyQuota
            h = 31 * h + cacheTtl.hashCode()
            return h
        }

        override fun toString(): String =
            "BuildingRegister[baseUrl=$baseUrl, serviceKey=$serviceKey, connectTimeout=$connectTimeout, " +
                "readTimeout=$readTimeout, maxAttempts=$maxAttempts, initialBackoff=$initialBackoff, " +
                "dailyQuota=$dailyQuota, cacheTtl=$cacheTtl]"
    }
}
