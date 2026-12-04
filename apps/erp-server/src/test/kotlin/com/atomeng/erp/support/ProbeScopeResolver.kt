package com.atomeng.erp.support

import com.atomeng.common.identity.authz.ScopeResolver
import com.atomeng.common.identity.authz.ScopeResolver.ScopeTarget
import java.util.Optional
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import org.springframework.stereotype.Component

/** CMN-05 시험용 해석기 — 시험이 자원 id → 판정 대상을 직접 등록한다(합성 값). */
@Component
class ProbeScopeResolver : ScopeResolver {

    override fun resolve(resourceKey: Any?): Optional<ScopeTarget> = Optional.ofNullable(TARGETS[resourceKey as UUID])

    companion object {
        @JvmField
        val TARGETS: MutableMap<UUID, ScopeTarget> = ConcurrentHashMap()
    }
}
