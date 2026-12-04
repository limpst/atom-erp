package com.atomeng.common.core.jpa

import com.atomeng.common.core.UuidV7
import jakarta.persistence.Column
import jakarta.persistence.EntityListeners
import jakarta.persistence.Id
import jakarta.persistence.MappedSuperclass
import jakarta.persistence.PostLoad
import jakarta.persistence.PostPersist
import jakarta.persistence.Transient
import jakarta.persistence.Version
import java.time.Clock
import java.time.Instant
import java.util.UUID
import org.springframework.data.annotation.CreatedBy
import org.springframework.data.annotation.CreatedDate
import org.springframework.data.annotation.LastModifiedBy
import org.springframework.data.annotation.LastModifiedDate
import org.springframework.data.domain.Persistable
import org.springframework.data.jpa.domain.support.AuditingEntityListener

/**
 * 모든 업무 테이블의 공통 6컬럼(설계 7.2 공통 컬럼 규약) + UUID v7 PK.
 * created_at, created_by, updated_at, updated_by, version, deleted_at
 *
 * Kotlin 전환: 공통 컬럼은 `val`-처럼 읽히는 property(setter 는 protected) — Java 쪽에는 getCreatedAt() 등 같은 getter 가 보인다.
 */
@MappedSuperclass
@EntityListeners(AuditingEntityListener::class)
abstract class BaseEntity : Persistable<UUID> {

    @field:Id
    @field:Column(columnDefinition = "uuid", updatable = false, nullable = false)
    private var id: UUID = UuidV7.next()

    @field:CreatedDate
    @field:Column(name = "created_at", nullable = false, updatable = false)
    var createdAt: Instant? = null
        protected set

    @field:CreatedBy
    @field:Column(name = "created_by", nullable = false, updatable = false, columnDefinition = "uuid")
    var createdBy: UUID? = null
        protected set

    @field:LastModifiedDate
    @field:Column(name = "updated_at", nullable = false)
    var updatedAt: Instant? = null
        protected set

    @field:LastModifiedBy
    @field:Column(name = "updated_by", nullable = false, columnDefinition = "uuid")
    var updatedBy: UUID? = null
        protected set

    @field:Version
    @field:Column(nullable = false)
    var version: Long = 0
        protected set

    @field:Column(name = "deleted_at")
    var deletedAt: Instant? = null
        protected set

    @field:Transient
    private var isNew: Boolean = true // persist() 유도 → merge 전 SELECT 생략

    override fun getId(): UUID = id

    override fun isNew(): Boolean = isNew

    @PostLoad
    @PostPersist
    protected fun markNotNew() {
        this.isNew = false
    }

    /** 오프라인 기기에서 생성한 ID를 그대로 쓰는 경우(FLD 동기화, 설계 12장-1). */
    protected fun assignClientId(clientGeneratedId: UUID?) {
        if (clientGeneratedId == null || !UuidV7.isV7(clientGeneratedId)) {
            throw IllegalArgumentException("UUID v7 required")
        }
        this.id = clientGeneratedId
    }

    fun softDelete(clock: Clock) {
        this.deletedAt = Instant.now(clock)
    }

    val isDeleted: Boolean
        get() = deletedAt != null
}
