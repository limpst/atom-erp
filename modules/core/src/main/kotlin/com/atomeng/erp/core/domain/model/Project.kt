package com.atomeng.erp.core.domain.model

import com.atomeng.common.core.error.CoreErrors
import com.atomeng.common.core.error.DomainException
import com.atomeng.common.core.jpa.BaseEntity
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.Table
import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID
import org.hibernate.annotations.JdbcTypeCode
import org.hibernate.annotations.SQLRestriction
import org.hibernate.type.SqlTypes

/** 프로젝트 — core.project (설계 7.1, 00-IMPL Step 3 예시 엔티티) */
@Entity
@Table(schema = "core", name = "project")
@SQLRestriction("deleted_at IS NULL")
class Project protected constructor() : BaseEntity() {

    @field:Column(name = "project_no", nullable = false, unique = true, length = 20)
    var projectNo: String? = null
        protected set

    @field:Column(nullable = false, length = 300)
    var name: String? = null
        protected set

    @field:Column(name = "service_type", nullable = false, length = 30)
    var serviceType: String? = null
        protected set

    @field:Column(name = "client_id", nullable = false, columnDefinition = "uuid")
    var clientId: UUID? = null
        protected set

    @field:Column(name = "contract_id", columnDefinition = "uuid")
    private var contractId: UUID? = null

    @field:Column(name = "pm_id", columnDefinition = "uuid")
    var pmId: UUID? = null
        protected set

    @field:Enumerated(EnumType.STRING)
    @field:Column(nullable = false, length = 20)
    var status: ProjectStatus = ProjectStatus.PLANNED
        protected set

    @field:Column(name = "start_date")
    var startDate: LocalDate? = null
        protected set

    @field:Column(name = "end_date")
    var endDate: LocalDate? = null
        protected set

    @field:Column(name = "contract_amount", precision = 15, scale = 0)
    var contractAmount: BigDecimal? = null
        protected set

    @field:JdbcTypeCode(SqlTypes.CHAR)
    @field:Column(nullable = false, length = 3)
    var currency: String = "KRW"
        protected set

    /** SAL 계약에서 생성된 프로젝트의 계약 연결(논리 FK sal.contract.id) — 01-IMPL Step 9 */
    fun linkContract(contractId: UUID?, currency: String?) {
        this.contractId = contractId
        if (currency != null) {
            this.currency = currency
        }
    }

    /** 책임기술자(RESP) 투입 → 프로젝트 PM 기록 */
    fun assignPm(employeeId: UUID?) {
        this.pmId = employeeId
    }

    fun transitionTo(next: ProjectStatus?) {
        if (!status.canTransitionTo(next)) {
            throw DomainException(CoreErrors.INVALID_STATE_TRANSITION, "프로젝트 상태 전이 불가: %s → %s".format(status, next))
        }
        this.status = next!!
    }

    companion object {
        @JvmStatic
        fun create(
            projectNo: String?,
            name: String?,
            serviceType: String?,
            clientId: UUID?,
            startDate: LocalDate?,
            endDate: LocalDate?,
            contractAmount: BigDecimal?,
        ): Project {
            if (startDate != null && endDate != null && endDate.isBefore(startDate)) {
                throw DomainException(CoreErrors.VALIDATION_FAILED, "종료일은 시작일 이후여야 합니다")
            }
            val p = Project()
            p.projectNo = projectNo
            p.name = name
            p.serviceType = serviceType
            p.clientId = clientId
            p.startDate = startDate
            p.endDate = endDate
            p.contractAmount = contractAmount
            return p
        }
    }
}
