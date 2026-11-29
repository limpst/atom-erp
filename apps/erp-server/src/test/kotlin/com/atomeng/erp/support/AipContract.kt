package com.atomeng.erp.support

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.node.ObjectNode
import com.networknt.schema.JsonSchemaFactory
import com.networknt.schema.SpecVersion
import com.networknt.schema.ValidationMessage
import java.nio.file.Files
import java.nio.file.Path

/** 기록된 AIP 워커 계약(services/aip-worker/contract/openapi.json)으로 요청 · 응답 검증(모듈 시험 OpenApiContract 와 같은 방식) */
class AipContract private constructor(private val spec: JsonNode) {

    private val factory: JsonSchemaFactory = JsonSchemaFactory.getInstance(SpecVersion.VersionFlag.V202012)

    private fun validate(schema: JsonNode, body: JsonNode): Set<ValidationMessage> {
        val root: ObjectNode = M.createObjectNode()
        root.put("\$schema", "https://json-schema.org/draft/2020-12/schema")
        root.set<JsonNode>("components", spec.path("components"))
        root.setAll<JsonNode>(schema.deepCopy<JsonNode>() as ObjectNode)
        return factory.getSchema(root).validate(body)
    }

    fun request(path: String, body: JsonNode): Set<ValidationMessage> {
        return validate(spec.path("paths").path(path).path("post").path("requestBody").path("content")
            .path("application/json").path("schema"), body)
    }

    fun response(path: String, body: JsonNode): Set<ValidationMessage> {
        return validate(spec.path("paths").path(path).path("post").path("responses").path("200").path("content")
            .path("application/json").path("schema"), body)
    }

    companion object {

        @JvmField
        val M = ObjectMapper()

        @JvmStatic
        @Throws(Exception::class)
        fun load(): AipContract {
            val root = System.getProperty("atom.repo.root")
            return AipContract(M.readTree(Files.readString(Path.of(root, "services", "aip-worker", "contract", "openapi.json"))))
        }
    }
}
