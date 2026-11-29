package com.atomeng.erp.core.application

import com.atomeng.common.audit.AuditLog
import com.atomeng.common.core.error.CoreErrors
import com.atomeng.common.core.error.DomainException
import com.atomeng.common.core.pii.Pii
import com.atomeng.common.core.pii.PiiMasking
import com.atomeng.common.web.http.IfMatch
import com.atomeng.erp.core.adapter.out.persistence.ClientRepository
import com.atomeng.erp.core.adapter.out.persistence.DocNumberGenerator
import com.atomeng.erp.core.domain.model.Client
import com.atomeng.erp.core.domain.model.ClientType
import java.util.LinkedHashMap
import java.util.UUID
import org.springframework.data.domain.Sort
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/** 고객 유스케이스 — 생성·조회·수정(낙관적 락), 감사 로그 동기 기록 */
@Service
class ClientService(
    private val clients: ClientRepository,
    private val numbers: DocNumberGenerator,
    private val audit: AuditLog,
) {

    @JvmRecord
    data class CreateClient(val name: String?, val clientType: ClientType?, val bizRegNo: String?, val address: String?)

    @JvmRecord
    data class ChangeClient(
        val name: String?,
        val clientType: ClientType?,
        val bizRegNo: String?,
        val address: String?,
        val note: String?,
    )

    @Transactional
    fun create(cmd: CreateClient): Client {
        val client = Client.create(numbers.nextClientNo(), cmd.name, cmd.clientType, cmd.bizRegNo, cmd.address)
        clients.saveAndFlush(client)
        audit.append("CORE", AuditLog.Action.CREATE, "Client", client.id, null, snapshot(client))
        return client
    }

    @Transactional(readOnly = true)
    fun list(): List<Client> = clients.findAll(Sort.by("clientNo"))

    @Transactional(readOnly = true)
    fun get(id: UUID): Client =
        clients.findById(id)
            .orElseThrow { DomainException(CoreErrors.NOT_FOUND, "고객을 찾을 수 없습니다: $id") }

    /** If-Match 기대 version 이 현재와 다르면 412. 동시 커밋 경합은 JPA @Version 이 412로 변환된다. */
    @Transactional
    fun change(id: UUID, expectedVersion: Long, cmd: ChangeClient): Client {
        val client = get(id)
        IfMatch.check(expectedVersion, client.version)
        val before = snapshot(client)
        client.change(cmd.name, cmd.clientType, cmd.bizRegNo, cmd.address, cmd.note)
        clients.saveAndFlush(client)
        audit.append("CORE", AuditLog.Action.UPDATE, "Client", client.id, before, snapshot(client))
        return client
    }

    private companion object {
        fun snapshot(c: Client): Map<String, Any?> {
            val m = LinkedHashMap<String, Any?>()
            m["clientNo"] = c.clientNo
            // SEC-CORE-001: 개인 고객(INDIVIDUAL)은 이름 · 등록번호 · 주소가 개인정보 → 감사 로그에는 가린 값만 (설계 14-1)
            val individual = c.clientType == ClientType.INDIVIDUAL
            m["name"] = if (individual) PiiMasking.mask(Pii.Kind.NAME, c.name) else c.name
            m["clientType"] = c.clientType!!.name
            m["bizRegNo"] = if (individual) PiiMasking.mask(Pii.Kind.RRN, c.bizRegNo) else c.bizRegNo
            m["address"] = if (individual) PiiMasking.mask(Pii.Kind.GENERIC, c.address) else c.address
            return m
        }
    }
}
