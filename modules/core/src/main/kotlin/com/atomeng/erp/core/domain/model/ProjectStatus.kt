package com.atomeng.erp.core.domain.model

import java.util.EnumSet

/** 프로젝트 상태 (core.project.status CHECK 와 동일) */
enum class ProjectStatus {
    PLANNED, IN_PROGRESS, FIELD_DONE, REPORTING, IN_REVIEW, DELIVERED, CLOSED, CANCELLED;

    fun next(): Set<ProjectStatus> = when (this) {
        PLANNED -> EnumSet.of(IN_PROGRESS, CANCELLED)
        IN_PROGRESS -> EnumSet.of(FIELD_DONE, CANCELLED)
        FIELD_DONE -> EnumSet.of(REPORTING)
        REPORTING -> EnumSet.of(IN_REVIEW)
        IN_REVIEW -> EnumSet.of(REPORTING, DELIVERED)
        DELIVERED -> EnumSet.of(CLOSED)
        CLOSED, CANCELLED -> EnumSet.noneOf(ProjectStatus::class.java)
    }

    fun canTransitionTo(target: ProjectStatus?): Boolean = next().contains(target)
}
