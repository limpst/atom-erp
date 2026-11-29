package com.atomeng.erp.qar.adapter.out.ai

import com.atomeng.erp.aip.api.AipJobApi
import com.atomeng.erp.aip.api.AipServiceCode
import com.atomeng.erp.qar.adapter.out.persistence.QarJdbc
import com.atomeng.erp.qar.application.port.AtomAiCorePort
import com.atomeng.erp.qar.application.port.AtomAiCorePort.AiTimeoutException
import com.atomeng.erp.qar.application.port.AtomAiCorePort.AiUnavailableException
import com.atomeng.erp.qar.application.port.AtomAiCorePort.Request
import com.atomeng.erp.qar.application.port.AtomAiCorePort.Response
import com.fasterxml.jackson.databind.JsonNode
import java.time.Duration

/**
 * Atom AI Core = AIP 모듈 동기 Job(aip::api [AipJobApi], 설계 11 v0.3 B6 — QAR AI 검토는 이벤트가 아니라 동기 호출).
 * REPORT_REVIEW Job 으로 요청하면 AIP 가 Job · 감사 · 레지스트리(모델 별칭)를 기록하고 Python 워커(/internal/v1/report/review)가
 * 로컬 vLLM 에 스키마 강제 생성을 요청한다. AIP 워커 미설정(기본)이면 DISABLED → AI 단계 스킵(QAR A8, 기존 동작과 같음).
 * 멱등 키 = 라운드 — 같은 라운드 재시도에서 이미 성공한 검토는 다시 추론하지 않는다.
 */
class AipAtomAiCoreAdapter(private val aip: AipJobApi, private val timeout: Duration) : AtomAiCorePort {

    override fun review(request: Request): Response {
        val body = QarJdbc.MAPPER.createObjectNode()
        body.put("roundId", request.roundId?.toString())
        body.put("reportType", request.reportType)
        body.put("locale", request.locale ?: "ko")
        val sections = body.putArray("sections")
        for (s in request.sections) {
            val so = sections.addObject()
            so.put("key", s.key)
            val blocks = so.putArray("blocks")
            for (b in s.blocks) {
                blocks.addObject().put("id", b.id!!.toString()).put("text", b.text)
            }
        }
        body.set<JsonNode>("facts", request.facts)
        val checks = body.putArray("checks")
        request.checks?.forEach { checks.add(it) }
        val r: AipJobApi.SyncResult = try {
            aip.runSync(AipJobApi.SyncRequest(AipServiceCode.REPORT_REVIEW, "QAR", null,
                if (request.roundId == null) null else "qar-review-" + request.roundId, body, timeout))
        } catch (e: AipJobApi.AipTimeoutException) {
            throw AiTimeoutException("AIP 검토 응답 시간 초과", e)
        } catch (e: AipJobApi.AipUnavailableException) {
            throw AiUnavailableException(e.message, e)   // DISABLED 접두어 유지 → 스킵 사유 DISABLED
        }
        // Java 판은 r.output() 을 바로 역참조(out.path) — null 이면 같은 NPE
        val out: JsonNode = r.output!!
        val model = out.path("model").asText(r.model ?: "aip")
        return Response("aip:" + model + (if (r.modelVersion == null) "" else "@" + r.modelVersion) + "#job=" + r.jobId,
            VllmAtomAiCoreClient.findings(out.path("findings")))
    }
}
