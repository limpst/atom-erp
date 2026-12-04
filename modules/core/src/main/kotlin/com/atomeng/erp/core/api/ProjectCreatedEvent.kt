package com.atomeng.erp.core.api

import com.atomeng.common.events.DomainEvent
import java.util.UUID

/** core.project.created — 프로젝트 생성 (FAC·CST 등 구독 예정). payload 는 레코드 컴포넌트. */
@JvmRecord
data class ProjectCreatedEvent(val projectId: UUID, val projectNo: String?, val serviceType: String?, val clientId: UUID?) :
    DomainEvent {

    override fun eventType(): String = TYPE

    override fun aggregateType(): String = "Project"

    override fun aggregateId(): UUID = projectId

    companion object {
        const val TYPE = "core.project.created"
    }
}
