package com.atomeng.erp.aip.domain

import java.util.EnumSet

/**
 * 추론 Job 상태 (설계 A6.1). 허용 전이만 표로 둔다 — 서비스 · 스케줄러는 [canMove] 로 확인한다.
 * <pre>
 * QUEUED → RUNNING(스케줄러 할당) · CANCELLED(사용자 취소) · DEAD(마감 초과 — 구현 추가)
 * RUNNING → SUCCEEDED · FAILED(오류) · PREEMPTED(학습 창 · OOM) · CANCELLED(협조적 취소 — 구현 추가)
 * FAILED → QUEUED(재시도, 최대 max_attempts · 지수 백오프) · DEAD(재시도 소진)
 * PREEMPTED → QUEUED
 * </pre>
 */
enum class JobStatus {
    QUEUED, RUNNING, SUCCEEDED, FAILED, DEAD, PREEMPTED, CANCELLED;

    fun canMove(to: JobStatus): Boolean = NEXT.getValue(this).contains(to)

    fun terminal(): Boolean = NEXT.getValue(this).isEmpty()

    companion object {
        private val NEXT: Map<JobStatus, Set<JobStatus>> = mapOf(
            QUEUED to EnumSet.of(RUNNING, CANCELLED, DEAD),
            RUNNING to EnumSet.of(SUCCEEDED, FAILED, PREEMPTED, CANCELLED),
            FAILED to EnumSet.of(QUEUED, DEAD),
            PREEMPTED to EnumSet.of(QUEUED),
            SUCCEEDED to EnumSet.noneOf(JobStatus::class.java),
            DEAD to EnumSet.noneOf(JobStatus::class.java),
            CANCELLED to EnumSet.noneOf(JobStatus::class.java),
        )

        /** 재시도 백오프(초) = 2^attempts (리퍼 · 실패 처리 공통, 11-IMPL Step 2) */
        @JvmStatic
        fun backoffSeconds(attempts: Int): Long = 1L shl Math.min(Math.max(attempts, 0), 20)

        /** 실패 후 다음 상태: 시도 횟수가 남았으면 QUEUED(재시도), 아니면 DEAD */
        @JvmStatic
        fun afterFailure(attempts: Int, maxAttempts: Int): JobStatus = if (attempts >= maxAttempts) DEAD else QUEUED
    }
}
