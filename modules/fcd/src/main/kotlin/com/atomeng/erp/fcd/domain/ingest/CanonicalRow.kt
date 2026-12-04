package com.atomeng.erp.fcd.domain.ingest

import java.time.LocalDateTime
import java.util.UUID

/**
 * 표준 레코드 — 세 채널(API · CSV · EXCEL) 모두 이 형태로 바뀐 뒤에야 중복 제거 · 탐지로 넘어간다.
 * 카드는 토큰으로 식별된 card_id 만 갖고 PAN 은 없다. raw 는 PAN 마스킹된 원문.
 */
@JvmRecord
data class CanonicalRow(
    val channel: String, val kind: String, val cardId: UUID?, val approvalNo: String?, val approvedAt: LocalDateTime,
    val precision: String, val amountKrw: Long, val merchantName: String?, val bizRegNo: String?,
    val categoryHint: String?, val currency: String, val amountForeign: Double?, val fxRate: Double?,
    val cancelAmount: Long?, val partial: Boolean?, val cancelAt: LocalDateTime?, val isOnline: Boolean?,
    val country: String?, val rowNo: Int?, val raw: Map<String, Any?>, val rawHash: String,
) {

    fun merchantNorm(): String = MerchantText.normalize(merchantName, true)

    fun isOverseas(): Boolean = "KRW" != currency

    fun withRawHash(h: String): CanonicalRow =
        CanonicalRow(channel, kind, cardId, approvalNo, approvedAt, precision, amountKrw, merchantName, bizRegNo,
            categoryHint, currency, amountForeign, fxRate, cancelAmount, partial, cancelAt, isOnline, country, rowNo,
            raw, h)
}
