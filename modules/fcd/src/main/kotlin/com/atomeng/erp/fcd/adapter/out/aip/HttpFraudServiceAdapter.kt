package com.atomeng.erp.fcd.adapter.out.aip

import com.atomeng.erp.fcd.application.port.FraudServicePort
import com.atomeng.erp.fcd.application.port.FraudServicePort.L3Result
import com.atomeng.erp.fcd.application.port.FraudServicePort.TxnRef
import java.time.Duration
import java.util.Locale
import java.util.UUID
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import org.springframework.http.client.SimpleClientHttpRequestFactory
import org.springframework.web.client.RestClient
import org.springframework.web.client.RestClientException

/**
 * Python 서비스 HTTP 어댑터 — POST {base}/v1/fraud/context · /v1/fraud/score (설계 B7.5.5).
 * 타임아웃(기본 800ms) · 오류 시 맥락 없음 / l3_status=TIMEOUT|ERROR 로 L1 점수만 쓴다(설계 A8 "L3 장애 시 L1+L2 잠정 점수").
 * 요청에는 임직원 실명 · PAN 을 넣지 않는다(UUID · 가맹점명 · 금액 · 시각).
 */
open class HttpFraudServiceAdapter(baseUrl: String, timeout: Duration) : FraudServicePort {

    private val client: RestClient

    init {
        val f = SimpleClientHttpRequestFactory()
        f.setConnectTimeout(timeout.toMillis().toInt())
        f.setReadTimeout(timeout.toMillis().toInt())
        this.client = RestClient.builder().baseUrl(baseUrl).requestFactory(f).build()
    }

    @Suppress("UNCHECKED_CAST") // Python 서비스 JSON 응답(Map) — 원래 Java 코드와 같은 무검사 cast
    override fun context(txns: List<TxnRef>): Map<UUID, Map<String, Any?>> {
        val out = hashMapOf<UUID, Map<String, Any?>>()
        try {
            val res = client.post().uri("/v1/fraud/context").body(java.util.Map.of("txns", body(txns, null)))
                .retrieve().body(Map::class.java) as Map<String, Any?>?
            val m = res?.get("context")
            if (m is Map<*, *>) {
                m.forEach { (k, v) -> out[UUID.fromString(k.toString())] = v as Map<String, Any?> }
            }
        } catch (e: RestClientException) {
            log.warn("FCD L2 맥락 조회 실패 — 맥락 없이(판정 보류) 채점: {}", e.message)
        }
        return out
    }

    @Suppress("UNCHECKED_CAST") // Python 서비스 JSON 응답(Map) — 원래 Java 코드와 같은 무검사 cast
    override fun anomaly(txns: List<TxnRef>, txFeatures: Map<UUID, Map<String, Any?>>?): Map<UUID, L3Result> {
        val out = hashMapOf<UUID, L3Result>()
        var status: String
        try {
            val res = client.post().uri("/v1/fraud/score").body(java.util.Map.of("txns", body(txns, txFeatures)))
                .retrieve().body(Map::class.java) as Map<String, Any?>?
            val model = if (res == null) null else res["model_version"] as String?
            val m = res?.get("results")
            if (m is Map<*, *>) {
                m.forEach { (k, v) -> out[UUID.fromString(k.toString())] = L3Result(v as Map<String, Any?>?, "OK", model) }
            }
            status = "OK"
        } catch (e: RestClientException) {
            status = if (isTimeout(e)) "TIMEOUT" else "ERROR"
            log.warn("FCD L3 채점 실패({}) — L1+L2 잠정 점수: {}", status, e.message)
        }
        for (t in txns) {
            out.putIfAbsent(t.txnId!!, L3Result(java.util.Map.of(), if (status == "OK") "DISABLED" else status, null))
        }
        return out
    }

    companion object {
        private val log: Logger = LoggerFactory.getLogger(HttpFraudServiceAdapter::class.java)

        private fun body(txns: List<TxnRef>, tx: Map<UUID, Map<String, Any?>>?): List<Map<String, Any?>> =
            txns.map { t ->
                val m = mutableMapOf<String, Any?>()
                m["txn_id"] = t.txnId
                m["emp_id"] = t.employeeId
                m["card_id"] = t.cardId
                m["approved_at"] = t.approvedAt!!.toString()
                m["merchant_id"] = t.merchantId
                m["merchant_name"] = t.merchantName
                m["amount"] = t.amount
                if (tx != null) {
                    m["tx"] = tx[t.txnId]
                }
                m
            }

        private fun isTimeout(e: Throwable?): Boolean {
            var t: Throwable? = e
            while (t != null) {
                val msg = t.message
                if (t is java.net.SocketTimeoutException || t is java.net.http.HttpTimeoutException ||
                    (msg != null && msg.lowercase(Locale.ROOT).contains("timed out"))
                ) {
                    return true
                }
                t = t.cause
            }
            return false
        }
    }
}
