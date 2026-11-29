package com.atomeng.erp.fac.domain.model

import com.atomeng.common.core.jpa.BaseEntity
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Table
import java.util.UUID
import org.hibernate.annotations.SQLRestriction

/** 단지·캠퍼스 (BR-FAC-001: 단독 건물은 같은 이름의 site 자동 생성) */
@Entity
@Table(schema = "fac", name = "site")
@SQLRestriction("deleted_at IS NULL")
class Site protected constructor() : BaseEntity() {

    @field:Column(nullable = false, length = 200)
    var name: String? = null
        protected set

    @field:Column(name = "owner_client_id", columnDefinition = "uuid")
    var ownerClientId: UUID? = null
        protected set

    companion object {
        @JvmStatic
        fun autoFor(name: String?, ownerClientId: UUID?): Site {
            val s = Site()
            s.name = name
            s.ownerClientId = ownerClientId
            return s
        }
    }
}
