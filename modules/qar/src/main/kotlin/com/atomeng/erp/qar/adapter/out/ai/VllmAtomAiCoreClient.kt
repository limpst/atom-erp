package com.atomeng.erp.qar.adapter.out.ai

import com.atomeng.erp.qar.adapter.out.persistence.QarJdbc
import com.atomeng.erp.qar.application.port.AtomAiCorePort
import com.atomeng.erp.qar.application.port.AtomAiCorePort.AiTimeoutException
import com.atomeng.erp.qar.application.port.AtomAiCorePort.AiUnavailableException
import com.atomeng.erp.qar.application.port.AtomAiCorePort.Request
import com.atomeng.erp.qar.application.port.AtomAiCorePort.Response
import com.atomeng.erp.qar.domain.ai.CitationGuard
import com.fasterxml.jackson.databind.JsonNode
import java.net.SocketTimeoutException
import java.time.Duration
import java.util.UUID
import org.springframework.http.MediaType
import org.springframework.http.client.SimpleClientHttpRequestFactory
import org.springframework.web.client.ResourceAccessException
import org.springframework.web.client.RestClient
import org.springframework.web.client.RestClientException

/**
 * Atom AI Core 실제 어댑터 — 로컬 vLLM(OpenAI 호환 `POST /v1/chat/completions`)에 검토 요청을 보내고
 * guided JSON(response_format json_schema)으로 지적 목록을 받는다(설계 B7.4: temperature 0.1, 스키마 강제).
 * 테스트에서는 호출하지 않는다(대역 사용, 요청/응답 매핑만 WireMock 으로 검증).
 */
class VllmAtomAiCoreClient(baseUrl: String, private val model: String?, timeout: Duration) : AtomAiCorePort {

    private val client: RestClient

    init {
        val f = SimpleClientHttpRequestFactory()
        f.setConnectTimeout(Duration.ofSeconds(5).toMillis().toInt())
        f.setReadTimeout(Math.min(Int.MAX_VALUE.toLong(), timeout.toMillis()).toInt())
        client = RestClient.builder().baseUrl(baseUrl).requestFactory(f).build()
    }

    override fun review(request: Request): Response {
        val body = QarJdbc.MAPPER.createObjectNode()
        body.put("model", model)
        body.put("temperature", 0.1)
        val messages = body.putArray("messages")
        messages.addObject().put("role", "system").put("content", SYSTEM_PROMPT)
        messages.addObject().put("role", "user").put("content", QarJdbc.json(request))
        val rf = body.putObject("response_format")
        rf.put("type", "json_schema")
        val js = rf.putObject("json_schema")
        js.put("name", "qar_review")
        js.set<JsonNode>("schema", schema())
        val resp: JsonNode?
        try {
            resp = client.post().uri("/v1/chat/completions").contentType(MediaType.APPLICATION_JSON)
                .body(QarJdbc.json(body)!!).retrieve().body(JsonNode::class.java)
        } catch (e: RestClientException) {
            var c: Throwable? = e
            while (c != null) {
                if (c is SocketTimeoutException) {
                    throw AiTimeoutException("vLLM 응답 시간 초과", e)
                }
                c = c.cause
            }
            throw AiUnavailableException((if (e is ResourceAccessException) "vLLM 연결 실패: " else "vLLM 오류: ") +
                e.message, e)
        }
        if (resp == null) {
            throw AiUnavailableException("vLLM 빈 응답", null)
        }
        val content = resp.path("choices").path(0).path("message").path("content").asText("")
        val parsed: JsonNode = try {
            QarJdbc.MAPPER.readTree(content)
        } catch (e: Exception) {
            throw AiUnavailableException("vLLM 응답이 JSON 이 아님", e)
        }
        val findings = findings(parsed.path("findings"))
        return Response(resp.path("model").asText(model), findings)
    }

    companion object {
        // Java text block 과 같은 값(마지막 줄 뒤 줄바꿈 1개 포함)
        internal val SYSTEM_PROMPT: String = """
            너는 건축물 안전진단 보고서 품질 검토자다. 주어진 섹션 블록과 근거 데이터(facts)를 대조해
            수치 불일치(NUM_MISMATCH) · 근거 누락(MISSING_EVIDENCE) · 논리 비약(LOGIC_GAP) · 위험 표현(RISKY_PHRASE) ·
            누락 섹션(MISSING_SECTION)만 지적한다. 모든 지적은 반드시 보고서 블록 id 와 그 블록 원문 그대로의 인용(quote)을
            report 인용으로 포함하고, 수치 지적은 facts 경로(ref)와 값(value)을 data 인용으로 함께 단다. 확실하지 않으면 지적하지 않는다.
            """.trimIndent() + "\n"

        /** 지적 JSON 배열 → CitationGuard 초안(잘못된 블록 id 는 null → CitationGuard 가 UNKNOWN_BLOCK 으로 거부). AIP 경로와 공용 */
        @JvmStatic
        fun findings(array: JsonNode): List<CitationGuard.Draft> {
            val findings = mutableListOf<CitationGuard.Draft>()
            for (f in array) {
                val cites = mutableListOf<CitationGuard.Citation>()
                for (c in f.path("citations")) {
                    var blockId: UUID? = null
                    try {
                        blockId = if (c.hasNonNull("blockId")) UUID.fromString(c.path("blockId").asText()) else null
                    } catch (ignored: IllegalArgumentException) {
                        // 잘못된 블록 id → CitationGuard 가 UNKNOWN_BLOCK 으로 거부
                    }
                    val v = c.path("value")
                    cites.add(CitationGuard.Citation(c.path("kind").asText(null), blockId, c.path("quote").asText(null),
                        c.path("ref").asText(null), if (v.isMissingNode || v.isNull) null
                        else if (v.isNumber) v.decimalValue() else v.asText()))
                }
                findings.add(CitationGuard.Draft(f.path("category").asText(null), f.path("severity").asText("MINOR"),
                    f.path("statement").asText(""), cites))
            }
            return findings
        }

        internal fun schema(): JsonNode = try {
            QarJdbc.MAPPER.readTree("""
                    {"type":"object","required":["findings"],"properties":{"findings":{"type":"array","items":{
                      "type":"object","required":["category","severity","statement","citations"],"properties":{
                        "category":{"enum":["NUM_MISMATCH","MISSING_EVIDENCE","LOGIC_GAP","RISKY_PHRASE","MISSING_SECTION"]},
                        "severity":{"enum":["CRITICAL","MAJOR","MINOR","INFO"]},
                        "statement":{"type":"string"},
                        "citations":{"type":"array","minItems":1,"items":{"type":"object","required":["kind"],"properties":{
                          "kind":{"enum":["report","data"]},"blockId":{"type":"string"},"quote":{"type":"string"},
                          "ref":{"type":"string"},"value":{}}}}}}}}}""".trimIndent())
        } catch (e: Exception) {
            throw IllegalStateException(e)
        }
    }
}
