package com.atomeng.erp.core.domain.model

import com.atomeng.common.core.jpa.BaseEntity
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.Table
import org.hibernate.annotations.SQLRestriction

/** 고객(발주처) — core.client (설계 7.1). 공간 컬럼 geom 은 postgis 프로필 마이그레이션에서 추가. */
@Entity
@Table(schema = "core", name = "client")
@SQLRestriction("deleted_at IS NULL")
class Client protected constructor() : BaseEntity() {

    @field:Column(name = "client_no", nullable = false, unique = true, length = 20)
    var clientNo: String? = null
        protected set

    @field:Column(nullable = false, length = 200)
    var name: String? = null
        protected set

    @field:Column(name = "biz_reg_no", length = 12)
    var bizRegNo: String? = null
        protected set

    @field:Enumerated(EnumType.STRING)
    @field:Column(name = "client_type", nullable = false, length = 20)
    var clientType: ClientType? = null
        protected set

    @field:Column(length = 300)
    var address: String? = null
        protected set

    @field:Column(columnDefinition = "text")
    var note: String? = null
        protected set

    /** 부분 수정(PATCH) — null 은 변경 없음 */
    fun change(name: String?, type: ClientType?, bizRegNo: String?, address: String?, note: String?) {
        if (name != null) {
            this.name = requireText(name, "name")
        }
        if (type != null) {
            this.clientType = type
        }
        if (bizRegNo != null) {
            this.bizRegNo = bizRegNo
        }
        if (address != null) {
            this.address = address
        }
        if (note != null) {
            this.note = note
        }
    }

    companion object {
        @JvmStatic
        fun create(clientNo: String?, name: String?, type: ClientType?, bizRegNo: String?, address: String?): Client {
            val c = Client()
            c.clientNo = clientNo
            c.name = requireText(name, "name")
            c.clientType = type
            c.bizRegNo = bizRegNo
            c.address = address
            return c
        }

        private fun requireText(v: String?, field: String): String {
            if (v == null || v.isBlank()) {
                throw IllegalArgumentException("$field required")
            }
            return v.trim()
        }
    }
}
