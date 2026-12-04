package com.atomeng.common.audit

import com.atomeng.common.core.actor.CurrentActor
import com.atomeng.common.core.pii.PiiMasking
import com.fasterxml.jackson.databind.ObjectMapper
import java.util.Optional
import java.util.UUID
import org.slf4j.MDC
import org.springframework.jdbc.core.JdbcTemplate

/**
 * 감사 로그 기록·검증 (설계 7.2 audit_log, NFR-CORE-07, 00-IMPL Step 6).
 *
 * 해시 체인: 행 추가는 DB 함수 core.audit_append() 가 어드바이저리 락으로 직렬화하고
 * row_hash = sha256(prev_hash | 시각 | actor | … | after) 를 계산한다. UPDATE/DELETE 는 트리거로 차단.
 * [verifyChain] 은 전체 체인을 재계산해 변조된 첫 행을 찾는다.
 *
 * 호출자 트랜잭션에 참여한다(동기 기록). 승인·생성처럼 법적 의미가 큰 행위는 업무와 같은 트랜잭션에서
 * 기록해 "처리됐는데 감사 기록 없음"을 원천 차단한다(Step 6 함정·팁). 비동기·파일 폴백은 후속 Step.
 */
open class AuditLog(
    private val jdbc: JdbcTemplate,
    objectMapper: ObjectMapper,
    private val currentActor: CurrentActor,
) {
    enum class Action { CREATE, UPDATE, DELETE, VIEW_PII, EXPORT, APPROVE, LOGIN }

    /** @Pii 속성은 감사 로그에 원문 저장 금지 */
    private val objectMapper: ObjectMapper = PiiMasking.maskingMapper(objectMapper)

    /** @return audit_log.id */
    open fun append(module: String?, action: Action, targetType: String?, targetId: UUID?, before: Any?, after: Any?): Long {
        require(module != null && MODULE_CODE.matches(module)) { "module 은 대문자 3~4자 코드(예: CORE, SAL, FLD): $module" }
        val actor: UUID? = currentActor.current().map(CurrentActor.Actor::actorId).orElse(null)
        val id: Long? = jdbc.queryForObject(
            "SELECT core.audit_append(?::uuid, NULL::inet, ?::text, ?::text, ?::text, ?::uuid, ?::jsonb, ?::jsonb, ?::text)",
            Long::class.java, actor, module, action.name, targetType, targetId, json(before), json(after),
            MDC.get("traceId"),
        )
        return id ?: -1
    }

    /** @return 변조·단절이 발견된 첫 행 id. 정상이면 empty. */
    open fun verifyChain(): Optional<Long> =
        Optional.ofNullable(jdbc.queryForObject("SELECT core.audit_verify_chain()", Long::class.java))

    private fun json(o: Any?): String? = o?.let { objectMapper.valueToTree<com.fasterxml.jackson.databind.JsonNode>(it).toString() }

    private companion object {
        val MODULE_CODE = Regex("^[A-Z]{3,4}$")
    }
}
