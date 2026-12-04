package com.atomeng.erp.qar.adapter.`in`.web

import com.atomeng.common.identity.authz.RequirePermission
import com.atomeng.erp.qar.application.AiReviewBoardService
import jakarta.validation.Valid
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size
import java.util.UUID
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

/**
 * 보고서 AI 검토 화면 API (Notion 설계 차별화 F, V0063) — /api/v1/qar.
 * 권한(V0024 기존 세부 권한, QA 는 ALL · 프로젝트 범위는 서비스가 검토 → 프로젝트로 확인):
 * 화면 = qar:suggestion:read(V0083: + PM · ENG PROJECT · SYSADMIN ALL), 조치 메모 = qar:suggestion:decide,
 * 다시 검토 요청 = qar:ai-job:run.
 * 채택 · 기각은 기존 POST /ai-findings/{id}/decision.
 */
@RestController
@RequestMapping("/api/v1/qar")
internal class AiReviewBoardController(private val board: AiReviewBoardService) {

    @JvmRecord
    data class NoteRequest(@field:NotBlank @field:Size(max = 4000) val body: String?)

    @JvmRecord
    data class RerunRequest(@field:NotBlank @field:Size(max = 500) val reason: String?)

    @GetMapping("/rounds/{roundId}/ai-review")
    @RequirePermission(value = "qar:suggestion:read", scopeCheckedInService = true)   // 라운드 → 검토 → 프로젝트(QarAccess)
    fun board(@PathVariable roundId: UUID): Map<String, Any?> = board.board(roundId)

    @PostMapping("/ai-findings/{id}/notes")
    @RequirePermission("qar:suggestion:decide")
    fun note(@PathVariable id: UUID, @Valid @RequestBody r: NoteRequest): ResponseEntity<Map<String, Any?>> =
        ResponseEntity.status(HttpStatus.CREATED).body(board.addNote(id, r.body))

    @PostMapping("/rounds/{roundId}/ai-rerun")
    @RequirePermission("qar:ai-job:run")
    fun rerun(@PathVariable roundId: UUID, @Valid @RequestBody r: RerunRequest): ResponseEntity<Map<String, Any?>> =
        ResponseEntity.status(HttpStatus.ACCEPTED).body(board.requestRerun(roundId, r.reason))
}
