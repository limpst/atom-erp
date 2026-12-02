package com.atomeng.erp

import com.atomeng.common.evidence.Buckets
import com.atomeng.common.evidence.ObjectStorage
import com.atomeng.erp.support.IntegrationTestBase
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.node.MissingNode
import java.io.ByteArrayInputStream
import java.util.Base64
import java.util.UUID
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status

/**
 * 균열 라벨링 직무(장애인 표준사업장 × AI, V0068) — 할당 · 다음 과제 받기 · 사진(블러 완료만) · 제출 · 이중 라벨 합의 ·
 * 검수 판정(판정자 ≠ 라벨러, 두 제출자 모두) · 권한. 사진 · 과제는 합성.
 */
class AipLabelingIntegrationTest : IntegrationTestBase() {

    @Autowired
    lateinit var storage: ObjectStorage

    private fun call(b: MockHttpServletRequestBuilder, actor: UUID, role: String, expect: Int): JsonNode {
        val r = mvc.perform(`as`(b, actor, role)).andExpect(status().`is`(expect)).andReturn()
        val body = r.response.contentAsByteArray
        return if (body.isEmpty() || !r.response.contentType.orEmpty().contains("json")) MissingNode.getInstance()
        else objectMapper.readTree(body)
    }

    private fun body(b: MockHttpServletRequestBuilder, json: String): MockHttpServletRequestBuilder =
        b.contentType(MediaType.APPLICATION_JSON).content(json)

    /** 합성 PNG 첨부 + (선택) 블러 완료 표시 */
    private fun photo(blurred: Boolean): UUID {
        val id = UUID.randomUUID()
        val key = "aip-label/$id.png"
        storage.put(Buckets.FIELD_ORIGINAL, key, ByteArrayInputStream(Base64.getDecoder().decode(AipIntegrationTest.PNG_B64)), "image/png")
        jdbc.update(
            """
            INSERT INTO core.attachment(id, bucket, object_key, file_name, mime_type, size_bytes, sha256, chain_hash,
                   owner_module, owner_type, owner_id, chain_scope, created_by, captured_at)
            VALUES (?, ?, ?, 'synthetic.png', 'image/png', 68, ?, ?, 'FLD', 'PHOTO', ?, ?, ?, now())
            """.trimIndent(),
            id, Buckets.FIELD_ORIGINAL, key, AipIntegrationTest.PNG_SHA, "f".repeat(64), UUID.randomUUID(), UUID.randomUUID(),
            UUID.randomUUID(),
        )
        if (blurred) {
            jdbc.update("INSERT INTO aip.input_privacy(attachment_id, blur_done, faces_blurred, plates_blurred) VALUES (?, true, 0, 0)", id)
        }
        return id
    }

    private fun task(blurred: Boolean, priority: String, dual: Boolean = false): UUID {
        val att = photo(blurred)
        return jdbc.queryForObject(
            """
            INSERT INTO aip.label_task(source, image_attachment_id, image_sha256, priority_score, guideline_version, dual_label)
            VALUES ('NEW_COLLECTION', ?, ?, ?::numeric, 'g1.0', ?) RETURNING id
            """.trimIndent(), UUID::class.java, att, AipIntegrationTest.PNG_SHA, priority, dual,
        )!!
    }

    private fun submit(task: UUID, labeler: UUID, json: String, expect: Int = 200): JsonNode =
        call(body(post("/api/v1/aip/label-tasks/$task/submission"), json), labeler, "LABELER", expect)

    @Test
    @DisplayName("이중 라벨: QA 할당 2명(3번째 409) → 사진 · 제출 → 같은 유형 · 같은 박스 = AGREED → 제출자 판정 403 → 다른 QA 승인 DONE")
    fun dualLabelAgreedThenReviewed() {
        val qa = UUID.randomUUID()
        val l1 = UUID.randomUUID()
        val l2 = UUID.randomUUID()
        val t = task(blurred = true, priority = "5.000")

        val queue = call(get("/api/v1/aip/label-queue"), qa, "QA", 200)
        assertThat(queue.map { it.get("id").asText() }).contains(t.toString())
        call(body(post("/api/v1/aip/label-queue/$t/assignments"), """{"labelerId":"$l1","dual":true}"""), qa, "QA", 200)
        val assigned = call(body(post("/api/v1/aip/label-queue/$t/assignments"), """{"labelerId":"$l2"}"""), qa, "QA", 200)
        assertThat(assigned.get("status").asText()).isEqualTo("IN_PROGRESS")
        assertThat(assigned.get("dualLabel").asBoolean()).isTrue()
        assertThat(assigned.get("assignments")).hasSize(2)
        call(body(post("/api/v1/aip/label-queue/$t/assignments"), """{"labelerId":"${UUID.randomUUID()}"}"""), qa, "QA", 409)

        // 라벨러 화면: 내 과제 · 사진(블러 완료 원본) — 할당되지 않은 사람은 404
        val mine = call(get("/api/v1/aip/label-tasks/mine"), l1, "LABELER", 200)
        assertThat(mine.get("active").map { it.get("id").asText() }).containsExactly(t.toString())
        assertThat(mine.at("/today/submitted").asInt()).isZero()
        assertThat(mine.get("breakEveryMinutes").asInt()).isEqualTo(50)
        val img = mvc.perform(`as`(get("/api/v1/aip/label-tasks/$t/image"), l1, "LABELER")).andExpect(status().isOk).andReturn()
        assertThat(img.response.contentType).isEqualTo("image/png")
        assertThat(img.response.getHeader("Cache-Control")).contains("no-store")
        call(get("/api/v1/aip/label-tasks/$t"), UUID.randomUUID(), "LABELER", 404)

        val first = submit(t, l1, """{"crackType":"horizontal","confidence":"HIGH","boxes":[[0.1,0.1,0.5,0.3]],"durationSec":40}""")
        assertThat(first.get("status").asText()).isEqualTo("IN_PROGRESS")
        assertThat(first.at("/mySubmission/crackType").asText()).isEqualTo("HORIZONTAL")
        submit(t, l1, """{"crackType":"HORIZONTAL","confidence":"HIGH","boxes":[[0.1,0.1,0.5,0.3]]}""", 409)
        val second = submit(t, l2, """{"crackType":"HORIZONTAL","confidence":"MEDIUM","boxes":[[0.1,0.1,0.5,0.3]],"durationSec":55}""")
        assertThat(second.get("status").asText()).isEqualTo("AGREED")

        val c = call(get("/api/v1/aip/label-queue/$t"), qa, "QA", 200)
        assertThat(c.at("/agreement/agreed").asBoolean()).isTrue()
        assertThat(c.at("/agreement/iou").decimalValue()).isEqualByComparingTo("1.000")
        assertThat(c.get("submissions")).hasSize(2)
        assertThat(c.get("labeledBy").asText()).isEqualTo(l1.toString())

        // 판정자 ≠ 라벨러: 두 번째 제출자(labeled_by 가 아닌 사람)도 막힌다 — AIP-08
        val sod = call(body(post("/api/v1/aip/label-queue/$t/review"), """{"approved":true}"""), l2, "QA", 403)
        assertThat(sod.get("code").asText()).isEqualTo("AIP-403-002")
        val done = call(body(post("/api/v1/aip/label-queue/$t/review"), """{"approved":true,"feedbackCard":"합의 승인"}"""), qa, "QA", 200)
        assertThat(done.get("status").asText()).isEqualTo("DONE")
        assertThat(done.at("/adjudication/final_result/crackType").asText()).isEqualTo("HORIZONTAL")
        assertThat(done.at("/adjudication/agreement_iou").decimalValue()).isEqualByComparingTo("1.000")

        val today = call(get("/api/v1/aip/label-tasks/mine"), l2, "LABELER", 200)
        assertThat(today.at("/today/submitted").asInt()).isEqualTo(1)
        assertThat(today.at("/today/activeSeconds").asLong()).isEqualTo(55)
        assertThat(today.get("active")).isEmpty()
    }

    @Test
    @DisplayName("다음 과제 받기: 블러 안 된 과제는 건너뜀 · 진행 중이면 같은 과제 · 반납 후 OPEN → 단일 제출 SUBMITTED → 승인 DONE")
    fun claimReleaseSingle() {
        val l = UUID.randomUUID()
        val qa = UUID.randomUUID()
        val hidden = task(blurred = false, priority = "999.999")
        val t = task(blurred = true, priority = "999.998")

        val c1 = call(post("/api/v1/aip/label-tasks:claim-next"), l, "LABELER", 200)
        assertThat(c1.get("id").asText()).isEqualTo(t.toString())
        assertThat(c1.get("slot").asInt()).isEqualTo(1)
        assertThat(call(post("/api/v1/aip/label-tasks:claim-next"), l, "LABELER", 200).get("id").asText()).isEqualTo(t.toString())
        // 블러 안 된 과제는 할당도 못 한다
        call(body(post("/api/v1/aip/label-queue/$hidden/assignments"), """{"labelerId":"$l"}"""), qa, "QA", 409)

        call(post("/api/v1/aip/label-tasks/$t/release"), l, "LABELER", 200)
        assertThat(jdbc.queryForObject("SELECT status FROM aip.label_task WHERE id = ?", String::class.java, t)).isEqualTo("OPEN")
        call(get("/api/v1/aip/label-tasks/$t/image"), l, "LABELER", 404)

        assertThat(call(post("/api/v1/aip/label-tasks:claim-next"), l, "LABELER", 200).get("id").asText()).isEqualTo(t.toString())
        // 입력 검사: 균열 없음에 도형 · 0~1 밖 박스 · 유형 오류 → 422
        submit(t, l, """{"crackType":"NONE","confidence":"LOW","boxes":[[0.1,0.1,0.2,0.2]]}""", 422)
        submit(t, l, """{"crackType":"VERTICAL","confidence":"LOW","boxes":[[0.1,0.1,1.2,0.2]]}""", 422)
        submit(t, l, """{"crackType":"VERTICAL","confidence":"LOW"}""", 422)
        submit(t, l, """{"crackType":"WIDE","confidence":"LOW","boxes":[[0.1,0.1,0.2,0.2]]}""", 422)
        val s = submit(t, l, """{"crackType":"DIAGONAL","confidence":"LOW","polygons":[[[0.1,0.1],[0.4,0.1],[0.4,0.6]]]}""")
        assertThat(s.get("status").asText()).isEqualTo("SUBMITTED")
        call(post("/api/v1/aip/label-tasks/$t/release"), l, "LABELER", 409)
        assertThat(jdbc.queryForObject("SELECT labeled_by FROM aip.label_task WHERE id = ?", UUID::class.java, t)).isEqualTo(l)

        val done = call(body(post("/api/v1/aip/label-queue/$t/review"), """{"approved":true}"""), qa, "QA", 200)
        assertThat(done.get("status").asText()).isEqualTo("DONE")
        assertThat(done.at("/adjudication/final_result/crackType").asText()).isEqualTo("DIAGONAL")
        // 남은 과제 없음(이 라벨러가 받을 블러 완료 과제가 없을 때) → 204 는 다른 시험 데이터에 따라 달라 확인하지 않는다
        jdbc.update("UPDATE aip.label_task SET status = 'DISCARDED' WHERE id = ?", hidden)
    }

    @Test
    @DisplayName("이중 라벨 불일치(유형 다름) → ADJUDICATION, 최종 라벨 선택 없이 승인 422 · 선택 승인 DONE / 반려는 DISCARDED")
    fun dualDisagreement() {
        val qa = UUID.randomUUID()
        val a = UUID.randomUUID()
        val b = UUID.randomUUID()
        val t = task(blurred = true, priority = "4.000", dual = true)
        call(body(post("/api/v1/aip/label-queue/$t/assignments"), """{"labelerId":"$a"}"""), qa, "QA", 200)
        call(body(post("/api/v1/aip/label-queue/$t/assignments"), """{"labelerId":"$b"}"""), qa, "QA", 200)
        submit(t, a, """{"crackType":"VERTICAL","confidence":"MEDIUM","boxes":[[0.0,0.0,0.5,0.5]]}""")
        assertThat(submit(t, b, """{"crackType":"MAP","confidence":"LOW","boxes":[[0.25,0.0,0.75,0.5]]}""").get("status").asText())
            .isEqualTo("ADJUDICATION")
        val c = call(get("/api/v1/aip/label-queue/$t"), qa, "QA", 200)
        assertThat(c.at("/agreement/sameType").asBoolean()).isFalse()
        assertThat(c.at("/agreement/iou").decimalValue()).isEqualByComparingTo("0.333")
        call(body(post("/api/v1/aip/label-queue/$t/review"), """{"approved":true}"""), qa, "QA", 422)
        val pick = c.get("submissions").first { it.get("crackType").asText() == "VERTICAL" }.get("id").asText()
        val done = call(body(post("/api/v1/aip/label-queue/$t/review"), """{"approved":true,"submissionId":"$pick"}"""), qa, "QA", 200)
        assertThat(done.at("/adjudication/final_result/submissionId").asText()).isEqualTo(pick)

        // 반려
        val t2 = task(blurred = true, priority = "4.000")
        call(body(post("/api/v1/aip/label-queue/$t2/assignments"), """{"labelerId":"$a"}"""), qa, "QA", 200)
        submit(t2, a, """{"crackType":"NONE","confidence":"HIGH"}""")
        assertThat(call(body(post("/api/v1/aip/label-queue/$t2/review"), """{"approved":false}"""), qa, "QA", 200)
            .get("status").asText()).isEqualTo("DISCARDED")
    }

    @Test
    @DisplayName("권한 · DB 규칙: 큐는 QA · SYSADMIN 만(LABELER · ENG 403), 라벨러는 판정 403, 제출 수정 금지 · 제출자 판정 트리거")
    fun permissionsAndDbRules() {
        val l = UUID.randomUUID()
        call(get("/api/v1/aip/label-queue"), l, "LABELER", 403)
        call(get("/api/v1/aip/label-queue"), UUID.randomUUID(), "ENG", 403)
        call(get("/api/v1/aip/label-queue"), UUID.randomUUID(), "SYSADMIN", 200)
        call(get("/api/v1/aip/label-tasks/mine"), UUID.randomUUID(), "QA", 403)
        val t = task(blurred = true, priority = "3.000")
        call(body(post("/api/v1/aip/label-queue/$t/assignments"), """{"labelerId":"$l"}"""), UUID.randomUUID(), "SYSADMIN", 200)
        submit(t, l, """{"crackType":"OTHER","confidence":"MEDIUM","boxes":[[0.2,0.2,0.3,0.3]]}""")
        call(body(post("/api/v1/aip/label-queue/$t/review"), """{"approved":true}"""), l, "LABELER", 403)

        assertThatThrownBy { jdbc.update("UPDATE aip.label_submission SET confidence = 'HIGH' WHERE task_id = ?", t) }
            .hasMessageContaining("AIP_LABEL_SUBMISSION_APPEND_ONLY")
        // labeled_by 를 지운 뒤에도 제출자 기준 트리거(V0068)가 판정자 = 제출자를 막는다
        jdbc.update("UPDATE aip.label_task SET labeled_by = NULL WHERE id = ?", t)
        assertThatThrownBy {
            jdbc.update("INSERT INTO aip.adjudication(task_id, approved, final_result, adjudicator_id) VALUES (?, true, '{}'::jsonb, ?)", t, l)
        }.hasMessageContaining("AIP_ADJUDICATOR_IS_LABELER")
    }
}
