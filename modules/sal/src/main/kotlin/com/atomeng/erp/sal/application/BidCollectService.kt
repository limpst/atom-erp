package com.atomeng.erp.sal.application

import com.atomeng.common.core.UuidV7
import com.atomeng.common.core.actor.CurrentActor
import com.atomeng.common.core.error.DomainException
import com.atomeng.common.events.OutboxPublisher
import com.atomeng.erp.sal.adapter.out.persistence.SalJdbc
import com.atomeng.erp.sal.api.SalEvents
import com.atomeng.erp.sal.application.port.BidNoticeSourcePort
import com.atomeng.erp.sal.application.port.BidNoticeSourcePort.NoticeItem
import com.atomeng.erp.sal.domain.OpportunityStage
import com.atomeng.erp.sal.domain.SalCodes
import java.sql.Timestamp
import java.time.Clock
import java.time.Duration
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.transaction.support.TransactionTemplate

/**
 * 나라장터 공고 수집 (FR-SAL-001, BR-SAL-001·013, 01-IMPL Step 10).
 * - 구간: 직전 **성공** NOTICE 실행의 range_to − 10분 ~ 현재(첫 실행은 최근 2일). 실패 실행은 기준이 되지 않으므로
 *   실패 구간은 다음 실행이 자동으로 다시 포함한다(백필, TC-SAL-004)
 * - collect_log 는 시작 · 종료를 각각 짧은 트랜잭션으로 기록 — 외부 API 호출은 DB 트랜잭션 밖, 반영은 한 트랜잭션(실패 시 전부 롤백)
 * - Upsert: (source, bid_no, bid_seq) ON CONFLICT DO UPDATE … WHERE raw_json 이 다를 때만(같은 응답 2회 = updated_at 불변, TC-SAL-001)
 * - 정정공고(새 차수): 이전 차수 SUPERSEDED · superseded_by, 연결 기회 criteria_changed(TC-SAL-002) / 취소공고: 연결 기회 DROPPED(A8-3)
 *
 * 다중 노드 중복 실행 방지는 프로세스 내 플래그만(설계의 Redis 락 · ShedLock 은 후속).
 */
@Service
class BidCollectService(
    private val sal: SalJdbc,
    private val source: BidNoticeSourcePort,
    private val opportunities: OpportunityService,
    private val outbox: OutboxPublisher,
    private val props: SalProperties,
    private val tx: TransactionTemplate,
    private val clock: Clock,
) {

    @JvmRecord
    data class CollectResult(val logId: Long, val jobType: String?, val from: OffsetDateTime?, val to: OffsetDateTime?,
                             val success: Boolean, val fetched: Int, val upserted: Int, val inserted: Int,
                             val error: String?)

    private val running = AtomicBoolean()

    /** BR-SAL-013: 다음 정기 수집 구간의 시작 */
    fun nextRangeFrom(now: OffsetDateTime): OffsetDateTime {
        val last: List<Timestamp> = sal.jdbc().queryForList("""
                SELECT range_to FROM sal.collect_log WHERE job_type = 'NOTICE' AND success
                 ORDER BY id DESC LIMIT 1""".trimIndent(), Timestamp::class.java)   // "직전" 성공 실행(가장 최근 실행)
        if (last.isEmpty()) {
            return now.minus(props.initialLookback)
        }
        return last[0].toInstant().atOffset(ZoneOffset.UTC).minus(props.collectOverlap)
    }

    /** 정기 실행(30분) — 구간은 collect_log 로 결정 */
    fun runScheduled(): CollectResult {
        val now = clock.instant().atOffset(ZoneOffset.UTC)
        var from = nextRangeFrom(now)
        if (from.isAfter(now.minus(props.collectOverlap))) {   // 시계 역행 · 짧은 간격 재실행 방어: 최소 겹침 구간은 조회
            from = now.minus(props.collectOverlap)
        }
        return collect("NOTICE", from, now)
    }

    /** 수동 백필(POST /bid-notices:collect) — BACKFILL 은 정기 구간 계산의 기준이 되지 않는다 */
    fun backfill(from: OffsetDateTime?, to: OffsetDateTime?): CollectResult {
        if (from == null || to == null || to.isBefore(from) || Duration.between(from, to).toDays() > 31) {
            throw DomainException(SalCodes.INVALID, "백필 구간 오류(from ≤ to, 최대 31일)")
        }
        return collect("BACKFILL", from, to)
    }

    internal fun collect(jobType: String, from: OffsetDateTime, to: OffsetDateTime): CollectResult {
        if (!running.compareAndSet(false, true)) {
            throw DomainException(SalCodes.COLLECT_RUNNING, "공고 수집이 이미 실행 중입니다")
        }
        try {
            val logId: Long? = tx.execute {
                sal.jdbc().queryForObject("""
                    INSERT INTO sal.collect_log(job_type, range_from, range_to, started_at) VALUES (?, ?, ?, ?) RETURNING id""".trimIndent(),
                    Long::class.javaObjectType, jobType, SalJdbc.ts(from), SalJdbc.ts(to), Timestamp.from(clock.instant()))
            }
            val id: Long = logId ?: -1
            val items = mutableListOf<NoticeItem>()
            try {
                var pageNo = 1
                var page: BidNoticeSourcePort.Page
                do {
                    page = source.fetchNotices(from, to, pageNo++)
                    items.addAll(page.items)
                } while (page.hasNext() && pageNo <= MAX_PAGES)
                val counts: IntArray? = tx.execute { apply(items) }
                val upserted = counts?.get(0) ?: 0
                val inserted = counts?.get(1) ?: 0
                finish(id, true, items.size, upserted, inserted, null)
                return CollectResult(id, jobType, from, to, true, items.size, upserted, inserted, null)
            } catch (e: RuntimeException) {
                val err = if (e is BidNoticeSourcePort.SourceUnavailable) e.reason() else e.toString()
                log.warn("sal 공고 수집 실패 {} {}~{}: {}", jobType, from, to, err)
                finish(id, false, items.size, 0, 0, err)
                return CollectResult(id, jobType, from, to, false, items.size, 0, 0, err)
            }
        } finally {
            running.set(false)
        }
    }

    private fun finish(id: Long, ok: Boolean, fetched: Int, upserted: Int, inserted: Int, error: String?) {
        tx.executeWithoutResult {
            sal.jdbc().update("""
                UPDATE sal.collect_log SET finished_at = ?, success = ?, fetched_count = ?, upserted_count = ?,
                       new_count = ?, error = ? WHERE id = ?""".trimIndent(), Timestamp.from(clock.instant()), ok, fetched,
                upserted, inserted, if (error == null) null else if (error.length > 2000) error.substring(0, 2000) else error,
                id)
        }
    }

    /** @return [upserted(신규+변경), inserted(신규)] */
    private fun apply(items: List<NoticeItem>): IntArray {
        var upserted = 0
        var inserted = 0
        for (it in items) {
            val r: List<Map<String, Any?>> = sal.jdbc().queryForList("""
                    INSERT INTO sal.bid_notice(id, source, bid_no, bid_seq, title, org_name, demand_org_name, contract_method,
                                               award_method, notice_kind, est_price, base_price, region_limit, notice_at,
                                               open_at, close_at, notice_url, raw_json, created_by, updated_by)
                    VALUES (?, 'G2B', ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?::jsonb, ?, ?)
                    ON CONFLICT (source, bid_no, bid_seq) DO UPDATE SET
                      title = EXCLUDED.title, org_name = EXCLUDED.org_name, demand_org_name = EXCLUDED.demand_org_name,
                      contract_method = EXCLUDED.contract_method, award_method = EXCLUDED.award_method,
                      notice_kind = EXCLUDED.notice_kind, est_price = EXCLUDED.est_price, base_price = EXCLUDED.base_price,
                      region_limit = EXCLUDED.region_limit, notice_at = EXCLUDED.notice_at, open_at = EXCLUDED.open_at,
                      close_at = EXCLUDED.close_at, notice_url = EXCLUDED.notice_url, raw_json = EXCLUDED.raw_json,
                      updated_at = now(), updated_by = EXCLUDED.updated_by, version = sal.bid_notice.version + 1
                    WHERE sal.bid_notice.raw_json IS DISTINCT FROM EXCLUDED.raw_json
                    RETURNING id, (xmax = 0) AS inserted""".trimIndent(),
                UuidV7.next(), it.bidNo, it.bidSeq, it.title, it.orgName, it.demandOrgName,
                it.contractMethod, it.awardMethod, it.noticeKind, it.estPrice, it.basePrice,
                it.regionLimit, SalJdbc.ts(it.noticeAt), SalJdbc.ts(it.openAt), SalJdbc.ts(it.closeAt),
                it.noticeUrl, it.raw!!.toString(), CurrentActor.SYSTEM, CurrentActor.SYSTEM)
            if (r.isEmpty()) {
                continue   // 원문 동일 — 변경 없음
            }
            upserted++
            val id = SalJdbc.uuid(r[0], "id")
            val isNew = true == r[0]["inserted"]
            if (isNew) {
                inserted++
                // BR-SAL-001 정정공고: 같은 공고번호의 이전 차수 → SUPERSEDED, 연결 기회 "기준 변경" 플래그(A8-2)
                val prev: List<UUID> = sal.jdbc().queryForList("""
                        UPDATE sal.bid_notice SET status = 'SUPERSEDED', superseded_by = ?, updated_at = now(),
                               version = version + 1
                         WHERE source = 'G2B' AND bid_no = ? AND bid_seq < ? AND status <> 'SUPERSEDED' RETURNING id""".trimIndent(),
                    UUID::class.java, id, it.bidNo, it.bidSeq)
                for (p in prev) {
                    sal.jdbc().update("""
                            UPDATE sal.opportunity SET criteria_changed = true, bid_notice_id = ?, version = version + 1,
                                   updated_at = now() WHERE bid_notice_id = ?""".trimIndent(), id, p)
                }
                outbox.publish(SalEvents.BidNoticeCollected(id, it.bidNo, it.bidSeq, null, true))
            }
            if (it.isCancellation()) {
                cancel(id, it.bidNo)
            }
        }
        return intArrayOf(upserted, inserted)
    }

    /** A8-3 취소공고 → 공고 CANCELLED, 연결 기회(진행 중) DROPPED(사유 공고취소) */
    private fun cancel(noticeId: UUID?, bidNo: String?) {
        sal.jdbc().update("UPDATE sal.bid_notice SET status = 'CANCELLED', updated_at = now() WHERE id = ?", noticeId)
        val opps: List<UUID> = sal.jdbc().queryForList("""
                SELECT o.id FROM sal.opportunity o JOIN sal.bid_notice n ON n.id = o.bid_notice_id
                 WHERE n.source = 'G2B' AND n.bid_no = ? AND o.stage NOT IN ('WON','LOST','DROPPED','CONTRACTED')""".trimIndent(),
            UUID::class.java, bidNo)
        for (o in opps) {
            opportunities.moveIfAllowed(o, OpportunityStage.DROPPED, "공고취소")
        }
    }

    fun notices(status: String?, q: String?, page: Int, size: Int): List<Map<String, Any?>> =
        sal.jdbc().queryForList("""
                SELECT id, bid_no AS "bidNo", bid_seq AS "bidSeq", title, org_name AS "orgName",
                       demand_org_name AS "demandOrgName", est_price AS "estPrice", close_at AS "closeAt",
                       open_at AS "openAt", notice_kind AS "noticeKind", status, fit_score AS "fitScore",
                       superseded_by AS "supersededBy", updated_at AS "updatedAt"
                  FROM sal.bid_notice
                 WHERE deleted_at IS NULL AND (?::text IS NULL OR status = ?::text)
                   AND (?::text IS NULL OR title_tsv @@ plainto_tsquery('simple', ?::text) OR title ILIKE '%' || ?::text || '%')
                 ORDER BY close_at DESC NULLS LAST, bid_no, bid_seq LIMIT ? OFFSET ?""".trimIndent(),
            status, status, q, q, q, size, page.toLong() * size)

    fun collectLogs(limit: Int): List<Map<String, Any?>> =
        sal.jdbc().queryForList("""
                SELECT id, job_type AS "jobType", range_from AS "rangeFrom", range_to AS "rangeTo", started_at AS "startedAt",
                       finished_at AS "finishedAt", success, fetched_count AS "fetched", upserted_count AS "upserted",
                       new_count AS "inserted", error FROM sal.collect_log ORDER BY id DESC LIMIT ?""".trimIndent(), limit)

    companion object {
        private val log = LoggerFactory.getLogger(BidCollectService::class.java)
        private const val MAX_PAGES = 200

        @JvmStatic
        fun view(r: CollectResult): Map<String, Any?> {
            val m = mutableMapOf<String, Any?>()
            m["logId"] = r.logId
            m["jobType"] = r.jobType
            m["from"] = r.from
            m["to"] = r.to
            m["success"] = r.success
            m["fetched"] = r.fetched
            m["upserted"] = r.upserted
            m["inserted"] = r.inserted
            m["error"] = r.error
            return m
        }
    }
}
