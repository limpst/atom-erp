package com.atomeng.erp.aip.application.port

import com.fasterxml.jackson.databind.JsonNode
import java.time.Duration

/**
 * Python AIP 워커(services/aip-worker, FastAPI) 호출 포트 — 계약은 services/aip-worker/contract/openapi.json(기록본).
 * 실패는 [com.atomeng.erp.aip.api.AipJobApi] 의 예외(DISABLED · UNAVAILABLE · TIMEOUT)로 알린다.
 */
interface AipWorkerPort {

    fun enabled(): Boolean

    /** POST JSON → 응답 본문. status 2xx 가 아니면 예외(422 = 입력 · 출력 형식 오류도 UNAVAILABLE 로 본다) */
    fun post(path: String, body: JsonNode?, timeout: Duration): Response

    @JvmRecord
    data class Response(val status: Int, val body: JsonNode?, val latencyMs: Long)

    companion object {
        const val HEALTH = "/internal/v1/health"
        const val CRACK_SCORE = "/internal/v1/crack/score"
        const val FINDINGS = "/internal/v1/findings/generate"
        const val CRACK_MEASURE = "/internal/v1/crack/measure"
        const val KB_SEARCH = "/internal/v1/kb/search"
        const val REPORT_DRAFT = "/internal/v1/report/draft"
        const val REPORT_REVIEW = "/internal/v1/report/review"
        /** 드론 영상 프레임 추출(계약: docs/DRONE_INSPECTION_PIPELINE.md · aip 시험 자원 frame-extract.schema.json) */
        const val FRAME_EXTRACT = "/internal/v1/video/frames"
    }
}
