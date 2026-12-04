package com.atomeng.erp.aip.application

import com.atomeng.common.core.error.DomainException
import com.atomeng.erp.aip.adapter.out.persistence.AipJdbc
import com.atomeng.erp.aip.api.AipServiceCode
import com.atomeng.erp.aip.application.port.AipWorkerPort
import com.atomeng.erp.aip.application.port.JobImageLoader
import com.atomeng.erp.aip.domain.AipCodes
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.node.ArrayNode
import com.fasterxml.jackson.databind.node.ObjectNode
import java.time.Duration
import java.util.Base64
import java.util.UUID
import org.springframework.stereotype.Component

/**
 * 서비스 코드 → 워커 엔드포인트 호출 (트랜잭션 밖에서만 부른다). CRACK_DETECT 는 체인: 균열 점수(crack LoRA 로그우도) →
 * P(crack) ≥ minConfidence 이면 소견(JSON 스키마 강제) → chain 에 CRACK_MEASURE 가 있으면 측정(설계 A3.2 · B4.2).
 */
@Component
class JobExecutor(
    private val worker: AipWorkerPort,
    private val props: AipProperties,
    private val images: JobImageLoader,
    /** 드론 영상 프레임 추출 단계(V0065). 기존 시험의 3인자 생성은 그대로 — 없으면 FRAME_EXTRACT 미지원 */
    private val frames: DroneFrameStep? = null,
) {

    /** output = 워커 응답(체인은 합친 객체), provenance = 모델 출처(있으면), adapter = 서빙 LoRA */
    @JvmRecord
    data class Execution(
        val output: JsonNode?, val provenance: JsonNode?, val adapter: String?, val retrievedChunkIds: List<String>?,
        val latencyMs: Long,
    )

    fun enabled(): Boolean = worker.enabled()

    /**
     * @param imageAttachmentId 이미지 서비스(CRACK_DETECT · CRACK_MEASURE)의 입력 첨부. 보안 검토 AIP-03: 워커에 보내는 이미지는
     *                          언제나 서버가 이 첨부의 저장 원본에서 읽는다(params.imageB64 는 무시 · 제거).
     */
    fun execute(code: AipServiceCode, jobId: UUID, payload: JsonNode?, route: ModelRegistryService.Route?,
                timeout: Duration, imageAttachmentId: UUID?): Execution {
        if (!code.supported()) {
            throw DomainException(AipCodes.UNSUPPORTED_SERVICE, "이번 단계 미지원 서비스: $code")
        }
        return when (code) {
            AipServiceCode.CRACK_DETECT -> crackDetect(jobId, payload, route, timeout, serverImage(code, imageAttachmentId))
            AipServiceCode.CRACK_MEASURE -> single(AipWorkerPort.CRACK_MEASURE,
                measureBody(payload, jobId, serverImage(code, imageAttachmentId)), timeout, null)
            AipServiceCode.REPORT_DRAFT -> single(AipWorkerPort.REPORT_DRAFT, withJob(payload, jobId, route), timeout,
                "retrievedChunkIds")
            AipServiceCode.REPORT_REVIEW -> single(AipWorkerPort.REPORT_REVIEW, withJob(payload, jobId, route), timeout, null)
            AipServiceCode.KB_SEARCH -> single(AipWorkerPort.KB_SEARCH, payload, timeout, null)
            AipServiceCode.FRAME_EXTRACT -> (frames ?: throw DomainException(AipCodes.UNSUPPORTED_SERVICE,
                "프레임 추출 단계 미구성: $code")).extract(jobId, payload, timeout)
            else -> throw DomainException(AipCodes.UNSUPPORTED_SERVICE, "이번 단계 미지원 서비스: $code")
        }
    }

    private fun serverImage(code: AipServiceCode, attachmentId: UUID?): String {
        if (attachmentId == null) {
            throw DomainException(AipCodes.INVALID, "$code 는 입력 첨부(inputs[0].attachmentId)가 필요합니다")
        }
        return Base64.getEncoder().encodeToString(images.load(attachmentId))
    }

    private fun single(path: String, body: JsonNode?, timeout: Duration, chunkField: String?): Execution {
        val r = worker.post(path, body, timeout)
        val rb: JsonNode = r.body!!
        val chunks = ArrayList<String>()
        if (chunkField != null) {
            rb.path(chunkField).forEach { n -> chunks.add(n.asText()) }
        }
        val prov = rb.path("provenance")
        return Execution(rb, if (prov.isMissingNode) null else prov, prov.path("lora").asText(null),
            if (chunks.isEmpty()) null else chunks, r.latencyMs)
    }

    private fun crackDetect(jobId: UUID, params: JsonNode?, route: ModelRegistryService.Route?, timeout: Duration,
                            imageB64: String): Execution {
        val p: JsonNode = params ?: AipJdbc.MAPPER.createObjectNode()
        val t0 = System.nanoTime()
        val score = AipJdbc.MAPPER.createObjectNode()
        score.put("jobId", jobId.toString())
        score.put("imageB64", imageB64)
        score.put("model", if (route != null && route.modelName != null) route.modelName else "crack")
        val s = worker.post(AipWorkerPort.CRACK_SCORE, score, timeout)
        val sb: JsonNode = s.body!!
        val pCrack = sb.path("pCrack").asDouble(0.0)
        val min = p.path("minConfidence").asDouble(props.suggestion().minConfidence()!!)
        val out = AipJdbc.MAPPER.createObjectNode()
        out.set<JsonNode>("score", sb)
        out.put("detected", pCrack >= min)
        out.putNull("finding")
        out.putNull("measure")
        if (pCrack >= min) {
            if (p.path("finding").asBoolean(true)) {
                val f = AipJdbc.MAPPER.createObjectNode()
                f.put("jobId", jobId.toString())
                f.put("imageB64", imageB64)
                f.put("model", "gemma-4-12b-it")
                if (p.has("context")) {
                    f.set<JsonNode>("context", p.get("context"))
                }
                out.set<JsonNode>("finding", worker.post(AipWorkerPort.FINDINGS, f, timeout).body)
            }
            if (chainHas(p.path("chain"), "CRACK_MEASURE")) {
                out.set<JsonNode>("measure", worker.post(AipWorkerPort.CRACK_MEASURE, measureBody(p, jobId, imageB64), timeout).body)
            }
        }
        val prov = sb.path("provenance")
        return Execution(out, if (prov.isMissingNode) null else prov, prov.path("lora").asText(null), null,
            (System.nanoTime() - t0) / 1_000_000)
    }

    companion object {
        /** 측정 요청 — 워커 계약(MeasureRequest, extra=forbid)의 허용 필드만 옮기고 이미지는 서버 원본 */
        internal val MEASURE_KEYS: List<String> = listOf("maskB64", "scale", "boundariesMm", "darkThreshold",
            "minComponentPx", "pruneSpurPx")

        /** 이미지 서비스는 입력 첨부가 필수 — 원본 바이트를 서버가 읽어 base64 로 만든다 */
        @JvmStatic
        fun imageService(code: AipServiceCode?): Boolean =
            code == AipServiceCode.CRACK_DETECT || code == AipServiceCode.CRACK_MEASURE

        private fun measureBody(p: JsonNode?, jobId: UUID, imageB64: String): ObjectNode {
            val m = AipJdbc.MAPPER.createObjectNode()
            m.put("jobId", jobId.toString())
            m.put("imageB64", imageB64)
            for (k in MEASURE_KEYS) {
                if (p != null && p.has(k)) {
                    m.set<JsonNode>(k, p.get(k))
                }
            }
            return m
        }

        private fun withJob(payload: JsonNode?, jobId: UUID, route: ModelRegistryService.Route?): ObjectNode {
            val o: ObjectNode = if (payload != null && payload.isObject) (payload as ObjectNode).deepCopy()
            else AipJdbc.MAPPER.createObjectNode()
            o.put("jobId", jobId.toString())
            if (route != null && route.modelName != null && !o.hasNonNull("model")) {
                o.put("model", route.modelName)
            }
            return o
        }

        private fun chainHas(chain: JsonNode, code: String): Boolean {
            if (chain is ArrayNode) {
                for (n in chain) {
                    if (code == n.asText()) {
                        return true
                    }
                }
            }
            return false
        }
    }
}
