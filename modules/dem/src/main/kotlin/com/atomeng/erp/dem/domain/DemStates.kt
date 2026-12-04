@file:Suppress("PLATFORM_CLASS_MAPPED_TO_KOTLIN") // java.util.Map.of/Set.of — Java 와 같은 표 의미 유지

package com.atomeng.erp.dem.domain

import com.atomeng.common.core.error.DomainException
import java.util.EnumSet

/** DEM 상태 전이 표 (설계 10 A6.1 · A6.2 · A6.3) — 순수 도메인. 표에 없는 이동은 409 DEM-409-004(DEM_INVALID_TRANSITION). */
class DemStates private constructor() {

    /** A6.1 DEM 프로젝트(해체) */
    enum class ProjectStatus {
        DRAFT, PLANNING, REVIEWING, PERMIT_PENDING, IN_PROGRESS, SUSPENDED, COMPLETING, CLOSED;

        fun canMoveTo(next: ProjectStatus): Boolean = ALLOWED.getOrDefault(this, java.util.Set.of()).contains(next)

        fun assertCanMoveTo(next: ProjectStatus) {
            if (!canMoveTo(next)) {
                throw invalid("DEM 프로젝트", this, next)
            }
        }

        private companion object {
            val ALLOWED: Map<ProjectStatus, Set<ProjectStatus>> by lazy {
                java.util.Map.of(
                    DRAFT, EnumSet.of(PLANNING),
                    PLANNING, EnumSet.of(REVIEWING),
                    REVIEWING, EnumSet.of(PLANNING, PERMIT_PENDING),
                    PERMIT_PENDING, EnumSet.of(PLANNING, IN_PROGRESS),
                    IN_PROGRESS, EnumSet.of(SUSPENDED, COMPLETING),
                    SUSPENDED, EnumSet.of(IN_PROGRESS),
                    COMPLETING, EnumSet.of(CLOSED))
            }
        }
    }

    /** A6.2 도서 리비전 */
    enum class RevisionStatus {
        WIP, INTERNAL_REVIEW, APPROVED, ISSUED, SUPERSEDED;

        fun canMoveTo(next: RevisionStatus): Boolean = ALLOWED.getOrDefault(this, java.util.Set.of()).contains(next)

        fun assertCanMoveTo(next: RevisionStatus) {
            if (!canMoveTo(next)) {
                throw invalid("도서 리비전", this, next)
            }
        }

        /** BR-DEM-008 발행(ISSUED) 이후는 불변 */
        fun published(): Boolean = this == ISSUED || this == SUPERSEDED

        private companion object {
            val ALLOWED: Map<RevisionStatus, Set<RevisionStatus>> by lazy {
                java.util.Map.of(
                    WIP, EnumSet.of(INTERNAL_REVIEW),
                    INTERNAL_REVIEW, EnumSet.of(WIP, APPROVED),
                    APPROVED, EnumSet.of(ISSUED),
                    ISSUED, EnumSet.of(SUPERSEDED))
            }
        }
    }

    /** A6.3 검토의견 */
    enum class CommentStatus {
        OPEN, RESPONDED, ACCEPTED, REJECTED, CLOSED;

        fun unresolved(): Boolean = UNRESOLVED.contains(this)

        fun canMoveTo(next: CommentStatus): Boolean = ALLOWED.getOrDefault(this, java.util.Set.of()).contains(next)

        fun assertCanMoveTo(next: CommentStatus) {
            if (!canMoveTo(next)) {
                throw invalid("검토의견", this, next)
            }
        }

        companion object {
            private val ALLOWED: Map<CommentStatus, Set<CommentStatus>> by lazy {
                java.util.Map.of(
                    OPEN, EnumSet.of(RESPONDED, CLOSED),        // 설계자 회신 · 철회(사유 필수)
                    RESPONDED, EnumSet.of(ACCEPTED, REJECTED),  // 검토자 수용 · 재지적
                    REJECTED, EnumSet.of(RESPONDED),            // 재회신
                    ACCEPTED, EnumSet.of(CLOSED))
            }

            /** BR-DEM-009(v0.2): OPEN · RESPONDED · REJECTED 는 미결 — REJECTED 는 설계자 재회신 대기 */
            @JvmField
            val UNRESOLVED: Set<CommentStatus> = EnumSet.of(OPEN, RESPONDED, REJECTED)
        }
    }

    companion object {
        const val INVALID_TRANSITION = "DEM-409-004"

        private fun invalid(what: String, from: Enum<*>, to: Enum<*>): DomainException =
            DomainException(INVALID_TRANSITION, "%s 상태 전이 불가: %s → %s".format(what, from, to))
                .with("reason", "DEM_INVALID_TRANSITION").with("from", from.name).with("to", to.name)
    }
}
