package com.atomeng.erp.sal.application.port

import com.fasterxml.jackson.databind.JsonNode
import java.math.BigDecimal
import java.time.OffsetDateTime

/**
 * 나라장터(조달청 입찰공고정보서비스) 공고 수집 포트 (FR-SAL-001, 01-IMPL Step 10).
 * ⚠️ 오퍼레이션명 · 파라미터 · 응답 필드는 공공데이터포털 활용신청 후 명세서로 확정 — 어댑터가 원문(raw)을 함께 넘겨 재파싱 가능하게 한다.
 */
interface BidNoticeSourcePort {

    /** 정규화된 공고 1건 + 원문 */
    @JvmRecord
    data class NoticeItem(val bidNo: String?, val bidSeq: String?, val title: String?, val orgName: String?,
                          val demandOrgName: String?, val contractMethod: String?, val awardMethod: String?,
                          val noticeKind: String?, val estPrice: BigDecimal?, val basePrice: BigDecimal?,
                          val regionLimit: String?, val noticeAt: OffsetDateTime?, val openAt: OffsetDateTime?,
                          val closeAt: OffsetDateTime?, val noticeUrl: String?, val raw: JsonNode?) {

        fun isCancellation(): Boolean = noticeKind != null && noticeKind.contains("취소")
    }

    @JvmRecord
    data class Page(val items: List<NoticeItem>, val pageNo: Int, val numOfRows: Int, val totalCount: Int) {
        fun hasNext(): Boolean = pageNo.toLong() * numOfRows < totalCount && !items.isEmpty()
    }

    /** 외부 장애 · 미설정 — 수집 실패로 기록(collect_log.success=false)하고 다음 실행이 같은 구간을 다시 포함한다 */
    class SourceUnavailable(private val reason: String?, cause: Throwable?) : RuntimeException(reason, cause) {

        fun reason(): String? = reason

        private companion object {
            private const val serialVersionUID = 1L
        }
    }

    /** @param from · to 조회 구간(어댑터가 KST yyyyMMddHHmm 로 변환) */
    fun fetchNotices(from: OffsetDateTime?, to: OffsetDateTime?, pageNo: Int): Page
}
