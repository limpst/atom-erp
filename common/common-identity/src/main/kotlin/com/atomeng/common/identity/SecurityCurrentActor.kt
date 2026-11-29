package com.atomeng.common.identity

import com.atomeng.common.core.actor.CurrentActor
import java.util.Optional
import java.util.UUID
import org.springframework.data.domain.AuditorAware

/** SecurityContext 기반 CurrentActor 구현 + JPA 감사자(created_by/updated_by) 제공. */
open class SecurityCurrentActor : CurrentActor, AuditorAware<UUID> {

    override fun current(): Optional<CurrentActor.Actor> =
        AtomAuthentication.currentPrincipal().map { p -> CurrentActor.Actor(p.actorId(), p.clientId) }

    /** 배치·이벤트 리스너처럼 인증 주체가 없으면 SYSTEM (00-IMPL Step 3 SecurityAuditorAware). */
    override fun getCurrentAuditor(): Optional<UUID> = Optional.of(actorIdOrSystem())
}
