package com.atomeng.common.web.idempotency

import com.atomeng.common.core.actor.CurrentActor
import com.atomeng.common.core.error.CoreErrors
import com.atomeng.common.core.util.CanonicalJson
import com.atomeng.common.core.util.Hashing
import com.atomeng.common.web.problem.ProblemWriter
import com.fasterxml.jackson.databind.ObjectMapper
import jakarta.servlet.FilterChain
import jakarta.servlet.ServletException
import jakarta.servlet.ServletRequest
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import java.io.IOException
import java.nio.charset.StandardCharsets
import java.time.Clock
import java.time.Instant
import java.util.UUID
import org.springframework.http.MediaType
import org.springframework.util.InvalidMimeTypeException
import org.springframework.web.filter.OncePerRequestFilter
import org.springframework.web.util.ContentCachingResponseWrapper

/**
 * Idempotency-Key 처리 (설계 9.4, 00-IMPL Step 5, TC-CORE-002).
 *
 * | 조건 | 응답 |
 * |---|---|
 * | 헤더 없음 (일반 클라이언트) | 일반 처리 |
 * | 헤더 없음 (필수 클라이언트 field-app) | 428 CORE-428-001 |
 * | (actor, key) 없음 | 처리 후 요청 해시·응답 저장 (5xx 는 저장 안 함) |
 * | 같은 key·같은 hash·완료 | 저장 응답 재반환 + Idempotent-Replayed: true |
 * | 같은 key·같은 hash·처리 중 | 409 CORE-409-010 |
 * | 같은 key·다른 hash | 422 CORE-422-009 |
 * | 다른 actor 의 같은 key | 별개 네임스페이스 → 신규 처리 |
 *
 * request_hash = SHA-256(method ‖ path?query ‖ 정규화 JSON 본문).
 *
 * **보안 검토 CMN-09**
 * - 재반환 전 권한 재확인: 저장된 2xx/3xx 응답은 바로 돌려주지 않고 요청을 한 번 더 디스패치해 현재 주체로
 *   `@RequirePermission` 검사(역할 → 권한 → projectIdParam/scopeResolver 범위)를 다시 한다. 통과하면 업무 메서드는
 *   실행하지 않고([ReplayAuthorization] 구현이 막음) 저장 응답을 돌려주고, 거부되면 그 403/404 를 돌려준다.
 *   저장된 4xx(오류 본문)는 업무 자료가 없어 그대로 재반환한다. 재확인 구현(common-identity)이 없으면 예전처럼 바로 재반환
 * - 바이너리(비 JSON) 응답(예: PTL `:download` PDF)은 저장하지 않는다 — 키를 풀어 재시도 때 다시 처리(예전에는
 *   상태코드만 저장돼 재반환이 빈 200 이었다)
 */
open class IdempotencyFilter @JvmOverloads constructor(
    private val store: IdempotencyStore,
    private val currentActor: CurrentActor,
    private val problems: ProblemWriter,
    private val props: IdempotencyProperties,
    private val objectMapper: ObjectMapper,
    private val clock: Clock,
    private val reauthorizeReplay: Boolean = false,
) : OncePerRequestFilter() {

    /**
     * 재반환 권한 재확인 구현 표식(CMN-09). 구현체(common-identity)는 [REPLAY_PENDING_ATTR] 요청에서 권한 검사를
     * 통과하면 업무 메서드를 실행하지 않고 [markAuthorized] 를 호출해야 한다.
     */
    interface ReplayAuthorization

    override fun shouldNotFilter(request: HttpServletRequest): Boolean = !"POST".equals(request.method, ignoreCase = true)

    @Throws(ServletException::class, IOException::class)
    override fun doFilterInternal(req: HttpServletRequest, res: HttpServletResponse, chain: FilterChain) {
        val key: String? = req.getHeader(HEADER)
        val actor = currentActor.current()

        if (key == null || key.isBlank()) {
            val clientId: String? = if (actor.isPresent) actor.get().clientId else null
            if (clientId != null && props.requiredClients.contains(clientId)) {
                problems.write(req, res, CoreErrors.IDEMPOTENCY_KEY_REQUIRED, "이 클라이언트는 POST 요청에 Idempotency-Key 헤더가 필수입니다")
                return
            }
            chain.doFilter(req, res)
            return
        }
        if (key.length > MAX_KEY_LENGTH) {
            problems.write(req, res, CoreErrors.MALFORMED_REQUEST, "Idempotency-Key 는 80자 이하")
            return
        }
        if (actor.isEmpty) {
            problems.write(req, res, CoreErrors.UNAUTHENTICATED, "멱등 키는 인증된 사용자 단위로만 사용할 수 있습니다")
            return
        }
        val actorId: UUID = actor.get().actorId
        val cached: CachedBodyRequest
        try {
            cached = CachedBodyRequest(req, props.maxBodyBytes)
        } catch (e: CachedBodyRequest.TooLargeException) {
            problems.write(req, res, CoreErrors.PAYLOAD_TOO_LARGE, "멱등 키 요청 본문이 상한(%d바이트)을 넘습니다".format(props.maxBodyBytes))
            return
        }
        val query: String? = req.queryString
        val target = req.requestURI + (if (query == null) "" else "?$query")
        val requestHash = Hashing.sha256Hex(
            req.method.uppercase() + "\n" + target + "\n" + CanonicalJson.canonicalize(cached.body()),
        )

        val acq = acquire(req, res, actorId, key, requestHash)
        if (acq.replay != null) {
            replayAfterReauthorization(cached, res, chain, acq.replay)
            return
        }
        if (!acq.owner) {
            return // 409·422 응답을 이미 썼다
        }

        val wrapped = ContentCachingResponseWrapper(res)
        var stored = false
        try {
            chain.doFilter(cached, wrapped)
            val status = wrapped.status
            val content = wrapped.contentAsByteArray
            val json = jsonOrNull(content)
            // CMN-09: 바이너리(비 JSON) 응답은 저장 · 재반환하지 않는다(빈 200 재반환 방지) → 키 해제, 재시도 시 재처리
            val binary = content.isNotEmpty() && (json == null || !isJsonContentType(wrapped.contentType))
            if (status < 500 && !binary) {
                store.complete(actorId, key, status, json)
                stored = true
            }
        } finally {
            if (!stored) {
                store.release(actorId, key) // 5xx·예외: 저장하지 않음 → 재시도 시 재처리
            }
            wrapped.copyBodyToResponse()
        }
    }

    /** owner = 처리 소유권, replay = 재반환할 저장 응답(권한 재확인 대상), 둘 다 아니면 응답을 이미 씀 */
    private data class Acquired(val owner: Boolean, val replay: IdempotencyStore.Entry?) {
        companion object {
            val OWNER = Acquired(true, null)
            val HANDLED = Acquired(false, null)
        }
    }

    /**
     * CMN-09: 저장 응답을 돌려주기 전에 현재 주체의 권한을 다시 확인한다. 2xx/3xx 는 요청을 재반환 확인 모드로 디스패치 —
     * 권한 검사를 통과하면(업무 메서드 미실행) 저장 응답, 거부되면 그 오류 응답을 그대로 보낸다.
     */
    private fun replayAfterReauthorization(
        req: HttpServletRequest,
        res: HttpServletResponse,
        chain: FilterChain,
        e: IdempotencyStore.Entry,
    ) {
        if (!reauthorizeReplay || e.responseCode!! >= 400) {
            replay(res, e)
            return
        }
        val wrapped = ContentCachingResponseWrapper(res)
        req.setAttribute(REPLAY_PENDING_ATTR, java.lang.Boolean.TRUE)
        try {
            chain.doFilter(req, wrapped)
        } finally {
            req.removeAttribute(REPLAY_PENDING_ATTR)
        }
        if (java.lang.Boolean.TRUE == req.getAttribute(REPLAY_AUTHORIZED_ATTR)) {
            wrapped.reset()
            replay(wrapped, e)
        }
        wrapped.copyBodyToResponse()
    }

    private fun acquire(req: HttpServletRequest, res: HttpServletResponse, actorId: UUID, key: String, requestHash: String): Acquired {
        for (attempt in 0 until 3) {
            if (store.tryBegin(actorId, key, requestHash)) {
                return Acquired.OWNER
            }
            val existing = store.find(actorId, key)
            if (existing.isEmpty) {
                continue // 그 사이 해제됨 → 재시도
            }
            val e = existing.get()
            val now: Instant = clock.instant()
            val expired = e.createdAt.isBefore(now.minus(props.retention))
            val staleLock = e.inProgress() && e.createdAt.isBefore(now.minus(props.lockTimeout))
            if (expired || staleLock) {
                if (store.takeOver(e, requestHash)) {
                    return Acquired.OWNER
                }
                continue
            }
            if (e.requestHash != requestHash) {
                problems.write(req, res, CoreErrors.IDEMPOTENCY_KEY_REUSED, "같은 Idempotency-Key 로 다른 요청을 보냈습니다")
                return Acquired.HANDLED
            }
            if (e.inProgress()) {
                problems.write(req, res, CoreErrors.IDEMPOTENCY_IN_PROGRESS, "동일 요청을 처리 중입니다")
                return Acquired.HANDLED
            }
            return Acquired(false, e)
        }
        problems.write(req, res, CoreErrors.IDEMPOTENCY_IN_PROGRESS, "동일 요청을 처리 중입니다")
        return Acquired.HANDLED
    }

    private fun replay(res: HttpServletResponse, e: IdempotencyStore.Entry) {
        val code: Int = e.responseCode!! // 완료된 행만 재반환(inProgress 면 위에서 409)
        res.status = code
        res.setHeader(REPLAYED_HEADER, "true")
        val body = e.responseBody
        if (body != null) {
            res.characterEncoding = StandardCharsets.UTF_8.name()
            res.contentType = if (code >= 400) MediaType.APPLICATION_PROBLEM_JSON_VALUE else MediaType.APPLICATION_JSON_VALUE
            res.outputStream.write(body.toByteArray(StandardCharsets.UTF_8))
        }
    }

    private fun jsonOrNull(body: ByteArray?): String? {
        if (body == null || body.isEmpty()) {
            return null
        }
        return try {
            objectMapper.readTree(body).toString()
        } catch (notJson: IOException) {
            null // 비 JSON 본문은 저장하지 않는다(상태코드만 재반환)
        }
    }

    companion object {
        const val HEADER = "Idempotency-Key"
        const val REPLAYED_HEADER = "Idempotent-Replayed"
        private const val MAX_KEY_LENGTH = 80

        /** 재반환 권한 재확인 중인 요청 표식(요청 속성) — 값은 [java.lang.Boolean.TRUE] */
        @JvmField
        val REPLAY_PENDING_ATTR: String = IdempotencyFilter::class.java.name + ".REPLAY_PENDING"

        /** 현재 주체가 권한 재확인을 통과했다는 표식(요청 속성) */
        @JvmField
        val REPLAY_AUTHORIZED_ATTR: String = IdempotencyFilter::class.java.name + ".REPLAY_AUTHORIZED"

        /** 권한 재확인 통과 표식 */
        @JvmStatic
        fun markAuthorized(req: ServletRequest) {
            req.setAttribute(REPLAY_AUTHORIZED_ATTR, java.lang.Boolean.TRUE)
        }

        /** 이 요청이 재반환 권한 재확인 중인지 */
        @JvmStatic
        fun isReplayPending(req: ServletRequest): Boolean = java.lang.Boolean.TRUE == req.getAttribute(REPLAY_PENDING_ATTR)

        private fun isJsonContentType(contentType: String?): Boolean {
            if (contentType == null) {
                return true // 본문은 JSON 으로 파싱됨(형식 미지정)
            }
            return try {
                val mt = MediaType.parseMediaType(contentType)
                MediaType.APPLICATION_JSON.isCompatibleWith(mt) || mt.subtype.endsWith("+json")
            } catch (bad: InvalidMimeTypeException) {
                false
            }
        }
    }
}
