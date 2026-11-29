package com.atomeng.erp.sal.adapter.out.g2b

import java.time.Duration
import java.util.Objects
import org.springframework.boot.context.properties.ConfigurationProperties

/**
 * 조달청 나라장터 입찰공고정보서비스(공공데이터포털) 설정 (설계 B8, 01-IMPL Step 10).
 * 키는 환경변수 · Vault 로만 주입(커밋 금지). 키가 비면 수집은 NOT_CONFIGURED 실패로 기록된다.
 * ⚠️ 오퍼레이션명 · 파라미터 · 응답 필드 · 호출 한도는 활용신청 후 명세서로 확정 — 지금 값은 가정(확인 필요).
 *
 * Java record 의 컴팩트 생성자(기본값 채우기)는 `@JvmRecord` 로 옮길 수 없어 일반 클래스로 둔다(생성자 바인딩 · accessor 이름 같음).
 */
@ConfigurationProperties("atom.sal.g2b")
class G2bProperties(baseUrl: String?, serviceKey: String?, noticeOperation: String?, pageSize: Int?,
                    connectTimeout: Duration?, readTimeout: Duration?, maxAttempts: Int?, initialBackoff: Duration?) {

    @get:JvmName("baseUrl")
    val baseUrl: String = baseUrl ?: "https://apis.data.go.kr/1230000/ad/BidPublicInfoService"

    @get:JvmName("serviceKey")
    val serviceKey: String? = serviceKey

    @get:JvmName("noticeOperation")
    val noticeOperation: String = noticeOperation ?: "getBidPblancListInfoServc"

    @get:JvmName("pageSize")
    val pageSize: Int? = pageSize ?: 100

    @get:JvmName("connectTimeout")
    val connectTimeout: Duration = connectTimeout ?: Duration.ofSeconds(3)

    @get:JvmName("readTimeout")
    val readTimeout: Duration = readTimeout ?: Duration.ofSeconds(10)

    @get:JvmName("maxAttempts")
    val maxAttempts: Int? = maxAttempts ?: 3

    @get:JvmName("initialBackoff")
    val initialBackoff: Duration = initialBackoff ?: Duration.ofSeconds(2)

    override fun equals(other: Any?): Boolean = this === other || (other is G2bProperties
            && baseUrl == other.baseUrl && serviceKey == other.serviceKey && noticeOperation == other.noticeOperation
            && pageSize == other.pageSize && connectTimeout == other.connectTimeout && readTimeout == other.readTimeout
            && maxAttempts == other.maxAttempts && initialBackoff == other.initialBackoff)

    override fun hashCode(): Int = Objects.hash(baseUrl, serviceKey, noticeOperation, pageSize, connectTimeout,
        readTimeout, maxAttempts, initialBackoff)

    override fun toString(): String = "G2bProperties[baseUrl=$baseUrl, serviceKey=$serviceKey, " +
            "noticeOperation=$noticeOperation, pageSize=$pageSize, connectTimeout=$connectTimeout, " +
            "readTimeout=$readTimeout, maxAttempts=$maxAttempts, initialBackoff=$initialBackoff]"
}
