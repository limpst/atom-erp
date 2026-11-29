package com.atomeng.erp.qar.domain

import java.util.Optional

/** 설계 A6 코멘트 상태와 답변 동작(ReplyAction)별 전이 */
enum class CommentStatus {
    OPEN, ANSWERED, RESOLUTION_REQUESTED, RESOLVED, WITHDRAWN;

    enum class ReplyAction { ANSWER, REQUEST_RESOLUTION, REOPEN, CONFIRM, WITHDRAW }

    fun next(a: ReplyAction): Optional<CommentStatus> = Optional.ofNullable(NEXT[name + ":" + a.name])

    fun closed(): Boolean = this == RESOLVED || this == WITHDRAWN

    companion object {
        private val NEXT: Map<String, CommentStatus> = mapOf(
            "OPEN:ANSWER" to ANSWERED,
            "ANSWERED:ANSWER" to ANSWERED,
            "ANSWERED:REQUEST_RESOLUTION" to RESOLUTION_REQUESTED,
            "RESOLUTION_REQUESTED:CONFIRM" to RESOLVED,
            "RESOLUTION_REQUESTED:REOPEN" to OPEN,
            "OPEN:WITHDRAW" to WITHDRAWN,
        )

        /** BR-QAR-004: 해결 확인 · 재오픈 · 철회는 코멘트 작성자(QA)만, 답변 · 해결 요청은 보고서 작성 측만 */
        @JvmStatic
        fun commentAuthorOnly(a: ReplyAction): Boolean =
            a == ReplyAction.CONFIRM || a == ReplyAction.REOPEN || a == ReplyAction.WITHDRAW
    }
}
