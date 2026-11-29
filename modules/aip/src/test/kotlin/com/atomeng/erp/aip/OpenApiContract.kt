package com.atomeng.erp.aip

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.node.ObjectNode
import com.networknt.schema.JsonSchema
import com.networknt.schema.JsonSchemaFactory
import com.networknt.schema.SpecVersion
import com.networknt.schema.ValidationMessage
import java.nio.file.Files
import java.nio.file.Path

/**
 * 기록된 워커 계약(services/aip-worker/contract/openapi.json — FastAPI 가 생성, Python 시험이 앱과 일치를 보장)으로
 * 요청 · 응답 JSON 을 검증한다(JSON Schema 2020-12, OpenAPI 3.1 components 참조).
 */
internal class OpenApiContract private constructor(private val spec: JsonNode) {

    private val factory: JsonSchemaFactory = JsonSchemaFactory.getInstance(SpecVersion.VersionFlag.V202012)

    fun spec(): JsonNode = spec

    private fun schemaFor(refOrSchema: JsonNode): JsonSchema {
        val root = M.createObjectNode()
        root.put("\$schema", "https://json-schema.org/draft/2020-12/schema")
        root.set<JsonNode>("components", spec.path("components"))
        root.setAll<JsonNode>(refOrSchema.deepCopy<JsonNode>() as ObjectNode)
        return factory.getSchema(root)
    }

    fun validateRequest(path: String, body: JsonNode): Set<ValidationMessage> {
        val s = spec.path("paths").path(path).path("post").path("requestBody").path("content")
            .path("application/json").path("schema")
        if (s.isMissingNode) {
            throw IllegalArgumentException("계약에 요청 본문 없음: $path")
        }
        return schemaFor(s).validate(body)
    }

    fun validateResponse(path: String, method: String, status: String, body: JsonNode): Set<ValidationMessage> {
        val s = spec.path("paths").path(path).path(method).path("responses").path(status).path("content")
            .path("application/json").path("schema")
        if (s.isMissingNode) {
            throw IllegalArgumentException("계약에 응답 없음: $method $path $status")
        }
        return schemaFor(s).validate(body)
    }

    companion object {
        @JvmField
        val M = ObjectMapper()

        @JvmStatic
        fun specPath(): Path {
            val root = System.getProperty("atom.repo.root", Path.of("").toAbsolutePath().parent.parent.toString())
            return Path.of(root, "services", "aip-worker", "contract", "openapi.json")
        }

        @JvmStatic
        fun load(): OpenApiContract = OpenApiContract(M.readTree(Files.readString(specPath())))
    }
}
