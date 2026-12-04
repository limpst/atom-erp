package com.atomeng.erp.aip.application

import com.atomeng.common.core.text.isBlankJava
import com.atomeng.common.core.actor.CurrentActor
import com.atomeng.common.core.error.CoreErrors
import com.atomeng.common.core.error.DomainException
import com.atomeng.common.events.OutboxPublisher
import com.atomeng.common.identity.AtomAuthentication
import com.atomeng.common.identity.Role
import com.atomeng.erp.aip.adapter.out.persistence.AipJdbc
import com.atomeng.erp.aip.api.AipEvents
import com.atomeng.erp.aip.domain.AipCodes
import com.atomeng.erp.aip.domain.AipRules
import com.atomeng.erp.aip.domain.ModelStage
import java.util.Locale
import java.util.UUID
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * 모델 · 프롬프트 레지스트리 (설계 B3 ① · A6.3 · B7.11). 서비스별 활성 배포(production · canary · shadow 별칭)를 해석하고,
 * 모델 단계 전이(승격)를 표 + 승인 요건(QA → SHADOW, EXEC → PRODUCTION)으로 통제한다. MLflow 동기화는 후속.
 */
@Service
class ModelRegistryService(
    private val db: AipJdbc,
    private val outbox: OutboxPublisher,
    private val actor: CurrentActor,
) {

    /** 라우팅 결과: alias = production · canary, shadowModel = 결과 미노출 비교용(있으면) */
    @JvmRecord
    data class Route(
        val serviceCode: String?, val alias: String?, val modelVersionId: UUID?, val modelName: String?,
        val modelVersion: String?, val promptVersionId: UUID?, val promptKey: String?, val promptVersion: String?,
        val shadowModel: String?,
    )

    private fun active(serviceCode: String, alias: String): Map<String, Any?>? {
        val rows: List<Map<String, Any?>> = db.jdbc().queryForList(
            """
            SELECT d.*, m.name AS model_name, m.version AS model_version, p.prompt_key, p.version AS prompt_version
              FROM aip.deployment d JOIN aip.model_version m ON m.id = d.model_version_id
              LEFT JOIN aip.prompt_version p ON p.id = d.prompt_version_id
             WHERE d.service_code = ? AND d.alias = ? AND d.active_from <= now()
               AND (d.active_to IS NULL OR d.active_to > now())
            """.trimIndent(), serviceCode, alias,
        )
        return if (rows.isEmpty()) null else rows[0]
    }

    /** 같은 subject(사진 · 라운드)는 항상 같은 경로 — 해시 버킷 < canary 비율이면 canary */
    fun resolve(serviceCode: String, subjectId: UUID?): Route {
        val prod = active(serviceCode, "production")
        val canary = active(serviceCode, "canary")
        val shadow = active(serviceCode, "shadow")
        var pick = prod
        var alias = "production"
        if (canary != null && subjectId != null &&
            "canary" == AipRules.route(subjectId, AipJdbc.integer(canary, "traffic_pct"))
        ) {
            pick = canary
            alias = "canary"
        }
        if (pick == null) {
            return Route(serviceCode, null, null, null, null, null, null, null, null)
        }
        return Route(serviceCode, alias, AipJdbc.uuid(pick, "model_version_id"), AipJdbc.str(pick, "model_name"),
            AipJdbc.str(pick, "model_version"), AipJdbc.uuid(pick, "prompt_version_id"),
            AipJdbc.str(pick, "prompt_key"), AipJdbc.str(pick, "prompt_version"),
            if (shadow == null) null else AipJdbc.str(shadow, "model_name"))
    }

    fun models(): List<Map<String, Any?>> = db.jdbc().queryForList(
        """
        SELECT m.id, m.name, m.version, m.base_model, m.stage, m.artifact_uri, m.approved_by, m.exec_approved_by,
               (SELECT json_agg(json_build_object('serviceCode', d.service_code, 'alias', d.alias,
                       'trafficPct', d.traffic_pct)) FROM aip.deployment d
                 WHERE d.model_version_id = m.id AND d.active_to IS NULL) AS deployments
          FROM aip.model_version m ORDER BY m.name, m.created_at
        """.trimIndent(),
    )

    /** 승인 기록 — QA(품질) 또는 EXEC(최종) */
    @Transactional
    fun approve(modelId: UUID, approverRole: String): Map<String, Any?> {
        val m = db.lock("model_version", modelId)
        val col = when (approverRole) {
            "QA" -> "approved_by"
            "EXEC" -> "exec_approved_by"
            else -> throw DomainException(AipCodes.PROMOTION_DENIED, "승인 역할은 QA · EXEC 만: $approverRole")
        }
        // SEC-2026-10-19: 본문의 role 은 호출자가 실제로 가진 역할이어야 한다(QA 가 EXEC 승인을 대신 기록 금지).
        // 인증 주체가 없는 시스템 호출은 웹 경계 밖이므로 그대로 둔다.
        val holds: Boolean = AtomAuthentication.currentPrincipal()
            .map { p -> p.roles.contains(Role.valueOf(approverRole)) }.orElse(true)
        if (!holds) {
            throw DomainException(CoreErrors.PERMISSION_DENIED, "호출자에게 없는 승인 역할: $approverRole")
        }
        // 이미 기록된 승인은 덮어쓰지 않는다(승인자 바꿔치기 방지)
        if (m[col] != null) {
            throw DomainException(AipCodes.PROMOTION_DENIED, "$approverRole 승인이 이미 기록되어 있습니다")
        }
        // 보안 검토 AIP-01b: 4-eyes — QA 품질 승인자와 EXEC 최종 승인자는 다른 사람이어야 한다(QA+EXEC 겸직자 포함).
        // DB CHECK ck_model_version_four_eyes(V0050)가 같은 규칙을 한 번 더 막는다.
        val me: UUID = actor.actorIdOrSystem()
        val other = if ("approved_by" == col) "exec_approved_by" else "approved_by"
        if (me == AipJdbc.uuid(m, other)) {
            throw DomainException(AipCodes.SEGREGATION_OF_DUTIES,
                "같은 사람이 QA 승인과 EXEC 승인을 모두 할 수 없습니다(AIP-01b)")
        }
        db.jdbc().update("UPDATE aip.model_version SET $col = ? WHERE id = ?", me, modelId)
        return db.get("model_version", modelId)
    }

    /**
     * 단계 전이(A6.3). SHADOW · CANARY · PRODUCTION 진입이면 해당 서비스 별칭의 기존 배포를 닫고 새 배포를 연다.
     * PRODUCTION 진입 시 기존 production 모델은 ARCHIVED.
     */
    @Transactional
    fun promote(modelId: UUID, target: String?, serviceCode: String?, trafficPct: Int?): Map<String, Any?> {
        val m = db.lock("model_version", modelId)
        val from = ModelStage.valueOf(AipJdbc.str(m, "stage")!!)
        val to: ModelStage = try {
            ModelStage.valueOf(target!!)
        } catch (e: IllegalArgumentException) {
            throw DomainException(AipCodes.INVALID, "알 수 없는 단계: $target")
        }
        if (!from.canMove(to)) {
            throw DomainException(AipCodes.PROMOTION_DENIED, "허용되지 않는 단계 전이: $from → $to")
                .with("from", from.name).with("to", to.name)
        }
        if ("QA" == to.requiredApprover() && m["approved_by"] == null) {
            throw DomainException(AipCodes.PROMOTION_DENIED, "SHADOW 진입은 QA 품질 승인이 필요합니다")
        }
        if ("EXEC" == to.requiredApprover() && m["exec_approved_by"] == null) {
            throw DomainException(AipCodes.PROMOTION_DENIED, "PRODUCTION 진입은 EXEC 최종 승인이 필요합니다")
        }
        // 보안 검토 AIP-02: canary 비율은 서버가 통제 — 1~100, 25% 초과(전체 트래픽 100% 포함)는 EXEC 최종 승인이
        // 먼저 기록된 모델만. 그 밖에는 403 AIP-403-001(승인 없이 canary 로 사실상 production 전환 금지)
        var canaryPct: Int? = null
        if (to == ModelStage.CANARY) {
            val cp: Int = trafficPct ?: DEFAULT_CANARY_PCT
            canaryPct = cp
            if (cp < 1 || cp > 100) {
                throw DomainException(AipCodes.INVALID, "canary trafficPct 는 1~100 이어야 합니다: $cp")
            }
            if (cp > MAX_CANARY_PCT_WITHOUT_EXEC && m["exec_approved_by"] == null) {
                throw DomainException(AipCodes.CANARY_TRAFFIC_EXEC_REQUIRED, "canary 트래픽 " +
                    MAX_CANARY_PCT_WITHOUT_EXEC + "% 초과는 EXEC 최종 승인이 먼저 필요합니다: " + cp + "%")
                    .with("maxWithoutExec", MAX_CANARY_PCT_WITHOUT_EXEC).with("requested", cp)
            }
        }
        db.jdbc().update("UPDATE aip.model_version SET stage = ?, stage_changed_at = now() WHERE id = ?", to.name,
            modelId)
        val alias = to.alias()
        var pct = 0
        if (alias != null) {
            if (serviceCode == null || serviceCode.isBlankJava()) {
                throw DomainException(AipCodes.INVALID, "배포 별칭 전환에는 serviceCode 가 필요합니다")
            }
            pct = when (alias) {
                "production" -> 100
                "canary" -> canaryPct ?: DEFAULT_CANARY_PCT
                else -> 0
            }
            if ("production" == alias) {
                db.jdbc().update(
                    """
                    UPDATE aip.model_version SET stage = 'ARCHIVED', stage_changed_at = now()
                     WHERE id IN (SELECT model_version_id FROM aip.deployment
                                   WHERE service_code = ? AND alias = 'production' AND active_to IS NULL)
                       AND id <> ? AND stage = 'PRODUCTION'
                    """.trimIndent(), serviceCode, modelId,
                )
                db.jdbc().update("UPDATE aip.deployment SET active_to = now() WHERE service_code = ? AND alias = 'canary' " +
                    "AND active_to IS NULL AND model_version_id = ?", serviceCode, modelId)
            }
            db.jdbc().update("UPDATE aip.deployment SET active_to = now() WHERE service_code = ? AND alias = ? " +
                "AND active_to IS NULL", serviceCode, alias)
            db.jdbc().update(
                """
                INSERT INTO aip.deployment(service_code, alias, model_version_id, prompt_version_id, traffic_pct,
                                           active_from, auto_rollback_rule)
                VALUES (?, ?, ?, (SELECT prompt_version_id FROM aip.deployment WHERE service_code = ?
                                   AND alias = 'production' ORDER BY active_from DESC LIMIT 1), ?, now(),
                        '{"rejectRateDeltaPct":5,"minSamples":200}'::jsonb)
                """.trimIndent(),
                serviceCode, alias, modelId, serviceCode, pct,
            )
        }
        outbox.publish(AipEvents.ModelPromoted(modelId, AipJdbc.str(m, "name") + "@" + AipJdbc.str(m, "version"),
            alias ?: to.name.lowercase(Locale.ROOT), pct))
        val out = LinkedHashMap<String, Any?>(db.get("model_version", modelId))
        out["alias"] = alias
        out["trafficPct"] = pct
        return out
    }

    companion object {
        /** canary 기본 비율(요청에 trafficPct 가 없을 때) */
        const val DEFAULT_CANARY_PCT = 10

        /** 보안 검토 AIP-02: EXEC 최종 승인 없이 허용되는 canary 최대 비율 */
        const val MAX_CANARY_PCT_WITHOUT_EXEC = 25
    }
}
