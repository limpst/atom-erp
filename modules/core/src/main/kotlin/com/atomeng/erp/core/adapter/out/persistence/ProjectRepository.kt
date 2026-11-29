package com.atomeng.erp.core.adapter.out.persistence

import com.atomeng.erp.core.domain.model.Project
import java.util.UUID
import org.springframework.data.jpa.repository.JpaRepository

interface ProjectRepository : JpaRepository<Project, UUID> {

    /** 목록(웹 프로젝트 화면) — 최신 생성 순 */
    fun findAllByOrderByCreatedAtDesc(): List<Project>

    fun findAllByIdInOrderByCreatedAtDesc(ids: Collection<UUID>): List<Project>

    fun findAllByClientIdOrderByCreatedAtDesc(clientId: UUID): List<Project>
}
