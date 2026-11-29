package com.atomeng.erp.fac.application

import com.atomeng.common.audit.AuditLog
import com.atomeng.common.core.error.DomainException
import com.atomeng.common.events.OutboxPublisher
import com.atomeng.common.web.http.IfMatch
import com.atomeng.erp.fac.adapter.out.persistence.BuildingRepository
import com.atomeng.erp.fac.adapter.out.persistence.FacJdbc
import com.atomeng.erp.fac.adapter.out.persistence.SiteRepository
import com.atomeng.erp.fac.api.FacEvents
import com.atomeng.erp.fac.application.port.RegisterPorts.AddressPort
import com.atomeng.erp.fac.application.port.RegisterPorts.BuildingRegisterPort
import com.atomeng.erp.fac.application.port.RegisterPorts.ExternalUnavailable
import com.atomeng.erp.fac.domain.jIsBlank
import com.atomeng.erp.fac.domain.jTrim
import com.atomeng.erp.fac.domain.model.Building
import com.atomeng.erp.fac.domain.model.FacTypes.DataSource
import com.atomeng.erp.fac.domain.model.FacTypes.SitbeopClass
import com.atomeng.erp.fac.domain.model.Site
import com.atomeng.erp.fac.domain.register.RegisterModels.BuildingCandidate
import com.atomeng.erp.fac.domain.register.RegisterModels.NormalizedAddress
import com.atomeng.erp.fac.domain.register.RegisterModels.RegisterLookupResult
import java.time.Clock
import java.util.LinkedHashMap
import java.util.UUID
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/** 시설물 등록·조회·수정·삭제·분류 확정 (02-IMPL Step 4, 6 일부) */
@Service
class BuildingService(
    private val buildings: BuildingRepository,
    private val sites: SiteRepository,
    private val jdbc: FacJdbc,
    private val outbox: OutboxPublisher,
    private val audit: AuditLog,
    private val cycle: CycleRecomputeService,
    private val clock: Clock,
    private val address: AddressPort,
    private val register: BuildingRegisterPort,
    private val nodes: LocationNodeService,
) {

    /**
     * @param lookupAddress 주소가 오면 도로명주소 → PNU → 건축물대장 자동 입력(Step 3). 장애 시 수기 모드(TC-FAC-002)
     * @param mgmBldrgstPk  표제부(동) 선택 키 — 다동이면 필수
     */
    @JvmRecord
    data class Register(
        val siteId: UUID?,
        val siteName: String?,
        val ownerClientId: UUID?,
        val spec: Building.Spec,
        val force: Boolean,
        val forceReason: String?,
        val lookupAddress: String?,
        val mgmBldrgstPk: String?,
    )

    /** 등록 마법사용 조회 결과 (GET /register-lookup) */
    @JvmRecord
    data class LookupView(val address: NormalizedAddress?, val register: RegisterLookupResult?, val failureReason: String?)

    @JvmRecord
    private data class Enriched(val spec: Building.Spec, val picked: BuildingCandidate?, val siteName: String?,
                                val failure: String?)

    @JvmRecord
    data class Candidate(val id: UUID?, val name: String?, val nameSimilarity: Double?, val matchedBy: String?)

    // 등록 — 중복 후보가 있으면 409 FAC-409-001 + candidates (TC-FAC-001). force=true 는 사유 필수·감사
    /** 주소 → 정규화·PNU → 건축물대장. 외부 장애는 예외 대신 failureReason (수기 모드로 계속) */
    fun lookup(rawAddress: String?): LookupView {
        try {
            val addr = address.normalize(rawAddress)
            if (addr.isEmpty) {
                return LookupView(null, null, "ADDRESS_NOT_FOUND")
            }
            val reg = register.lookup(addr.get().pnu!!)
            return LookupView(addr.get(), reg, if (reg.available) null else reg.failureReason)
        } catch (e: ExternalUnavailable) {
            return LookupView(null, null, e.reason())
        } catch (e: RuntimeException) { // 4xx 등 예기치 못한 외부 오류도 수기 모드
            return LookupView(null, null, "API_ERROR")
        }
    }

    private fun enrich(cmd: Register): Enriched {
        val s = cmd.spec
        if (cmd.lookupAddress == null || cmd.lookupAddress.jIsBlank()) {
            return Enriched(s, null, cmd.siteName, null)
        }
        val v = lookup(cmd.lookupAddress)
        if (v.address == null) {
            return Enriched(manual(s), null, cmd.siteName, v.failureReason)
        }
        val a = v.address
        val withAddr = Building.Spec(s.name, s.dongName, a.pnu!!.value,
            or(s.roadAddress, a.roadAddress), or(s.jibunAddress, a.jibunAddress), s.mainPurposeNm,
            s.structureNm, s.grossFloorArea, s.floorsAbove, s.floorsBelow, s.approvalDate,
            DataSource.MANUAL)
        if (!v.register!!.available) {
            return Enriched(withAddr, null, cmd.siteName, v.register.failureReason)
        }
        val picked = v.register.pick(cmd.mgmBldrgstPk, s.dongName)
        if (picked.isEmpty) {
            throw DomainException(INVALID, "표제부(동)를 선택하세요(mgmBldrgstPk)").with("registerCandidates",
                v.register.titles.stream().map { t ->
                    java.util.Map.of("mgmBldrgstPk", t.mgmBldrgstPk.toString(),
                        "dongName", t.dongName, "buildingName", t.buildingName)
                }.toList())
        }
        val t = picked.get()
        val filled = Building.Spec(or(s.name, or(blankToNull(t.buildingName), a.buildingName)),
            or(s.dongName, t.dongName), a.pnu.value, withAddr.roadAddress, withAddr.jibunAddress,
            or(s.mainPurposeNm, t.mainPurposeNm), or(s.structureNm, t.structureNm),
            or(s.grossFloorArea, t.grossFloorArea), or(s.floorsAbove, t.floorsAbove),
            or(s.floorsBelow, t.floorsBelow), or(s.approvalDate, t.approvalDate), DataSource.REGISTER)
        return Enriched(filled, t, or(cmd.siteName, v.register.siteName), null)
    }

    @Transactional
    fun register(original: Register): Building {
        val en = enrich(original)
        val s = en.spec
        if (s.name == null || s.name.jIsBlank()) {
            throw DomainException(INVALID, "건물명(name)이 필요합니다")
        }
        val cmd = Register(original.siteId, en.siteName, original.ownerClientId, s, original.force,
            original.forceReason, original.lookupAddress, original.mgmBldrgstPk)
        val dong = if (s.dongName == null) "" else s.dongName.jTrim()
        val dupes: List<Candidate> = buildings.findDuplicateCandidates(s.pnu, dong, s.name, s.roadAddress).stream()
            .map { c -> Candidate(c.id, c.name, c.nameSimilarity, c.matchedBy) }.toList()
        val pnuDong = dupes.stream().anyMatch { c -> "PNU_DONG" == c.matchedBy }
        if (!dupes.isEmpty() && (!cmd.force || pnuDong)) {
            // PNU+동 완전 일치는 유니크 인덱스(BR-FAC-002) 대상이라 force 로도 우회 불가
            throw DomainException(DUPLICATE, "중복 시설물 후보가 존재합니다").with("candidates", dupes)
        }
        if (!dupes.isEmpty() && (cmd.forceReason == null || cmd.forceReason.jIsBlank())) {
            throw DomainException(INVALID, "force 등록에는 사유(forceReason)가 필요합니다")
        }
        var siteId = cmd.siteId
        if (siteId == null) { // BR-FAC-001
            val site = sites.saveAndFlush(Site.autoFor(cmd.siteName ?: s.name, cmd.ownerClientId))
            siteId = site.getId()
        } else if (!sites.existsById(siteId)) {
            throw DomainException(INVALID, "존재하지 않는 site: $siteId")
        }
        val b = Building.register(siteId, Building.Spec(s.name, dong, s.pnu, s.roadAddress,
            s.jibunAddress, s.mainPurposeNm, s.structureNm, s.grossFloorArea, s.floorsAbove,
            s.floorsBelow, s.approvalDate, s.dataSource))
        if (en.picked != null) {
            b.attachRegisterSnapshot(en.picked.snapshotJson, clock.instant())
            b.verify() // 대장 조회 성공 = VERIFIED (A6.1). 수기·장애는 DRAFT 유지
        }
        buildings.saveAndFlush(b)
        nodes.createFloors(b.getId(), b.floorsBelow, b.floorsAbove) // 층수 → FLOOR 노드
        outbox.publish(FacEvents.BuildingRegistered(b.getId(), siteId, b.pnu, b.name, cmd.ownerClientId))
        val after = snapshot(b)
        after["dataSource"] = b.dataSource.name
        if (en.failure != null) {
            after["registerFailure"] = en.failure // TC-FAC-002: 수기 모드 전환 사유
        }
        if (!dupes.isEmpty()) {
            after["forceReason"] = cmd.forceReason
            after["candidates"] = dupes.stream().map { it.id }.toList()
        }
        audit.append("FAC", AuditLog.Action.CREATE, "Building", b.getId(), null, after)
        return b
    }

    @Transactional(readOnly = true)
    fun get(id: UUID): Building =
        buildings.findById(id).orElseThrow { DomainException(NOT_FOUND, "시설물 없음: $id") }

    @Transactional(readOnly = true)
    fun search(q: String?, pageable: Pageable): Page<Building> =
        buildings.search(if (q == null || q.jIsBlank()) null else q.jTrim(), pageable)

    @Transactional
    fun change(id: UUID, expectedVersion: Long, spec: Building.Spec): Building {
        val b = get(id)
        IfMatch.check(expectedVersion, b.version)
        val before = snapshot(b)
        b.change(spec)
        buildings.saveAndFlush(b)
        audit.append("FAC", AuditLog.Action.UPDATE, "Building", id, before, snapshot(b))
        if (spec.approvalDate != null) {
            cycle.recompute(id)
        }
        return b
    }

    /** 논리 삭제 (SYSADMIN). 등급 이력은 영구 보존(NFR-FAC-05) */
    @Transactional
    fun delete(id: UUID, expectedVersion: Long) {
        val b = get(id)
        IfMatch.check(expectedVersion, b.version)
        val before = snapshot(b)
        b.softDelete(clock)
        buildings.saveAndFlush(b)
        audit.append("FAC", AuditLog.Action.DELETE, "Building", id, before, null)
    }

    /** 법적 분류 확정 (BR-FAC-003: 근거 필수) → 상태 CLASSIFIED → 도래 재계산 */
    @Transactional
    fun confirmClassification(id: UUID, cls: SitbeopClass?, bmaTarget: Boolean, ruleIds: List<UUID>?,
                              evidence: Map<String, Any?>?, actor: UUID?): Building {
        if (evidence == null || evidence.isEmpty()) {
            throw DomainException(INVALID, "분류 확정에는 근거(evidence)가 필요합니다(BR-FAC-003)")
        }
        val b = get(id)
        b.classify()
        buildings.saveAndFlush(b)
        jdbc.confirmClassification(id, cls!!, bmaTarget, ruleIds, evidence, actor)
        val after = LinkedHashMap<String, Any?>()
        after["sitbeopClass"] = cls.name
        after["bmaTarget"] = bmaTarget
        after["evidence"] = evidence
        audit.append("FAC", AuditLog.Action.APPROVE, "BuildingClassification", id, null, after)
        cycle.recompute(id)
        return b
    }

    companion object {
        const val NOT_FOUND: String = "FAC-404-001"
        const val DUPLICATE: String = "FAC-409-001"
        const val INVALID: String = "FAC-422-001"

        private fun manual(s: Building.Spec): Building.Spec =
            Building.Spec(s.name, s.dongName, s.pnu, s.roadAddress, s.jibunAddress, s.mainPurposeNm,
                s.structureNm, s.grossFloorArea, s.floorsAbove, s.floorsBelow, s.approvalDate,
                DataSource.MANUAL)

        private fun <T> or(a: T?, b: T?): T? = a ?: b

        private fun blankToNull(s: String?): String? = if (s == null || s.jIsBlank()) null else s

        private fun snapshot(b: Building): MutableMap<String, Any?> {
            val m = LinkedHashMap<String, Any?>()
            m["name"] = b.name
            m["dongName"] = b.dongName
            m["pnu"] = b.pnu
            m["roadAddress"] = b.roadAddress
            m["status"] = b.status.name
            m["approvalDate"] = b.approvalDate?.toString()
            return m
        }
    }
}
