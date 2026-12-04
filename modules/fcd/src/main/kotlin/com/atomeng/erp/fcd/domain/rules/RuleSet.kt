package com.atomeng.erp.fcd.domain.rules

import com.atomeng.common.core.text.isBlankJava
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.NoSuchAlgorithmException
import java.time.LocalDate
import java.util.HexFormat
import java.util.regex.Matcher
import java.util.regex.Pattern
import org.yaml.snakeyaml.LoaderOptions
import org.yaml.snakeyaml.Yaml
import org.yaml.snakeyaml.constructor.SafeConstructor

/**
 * 시행일 기준(effective-dated) 룰셋 — Python `atomeng_common.rules.ruleset` 이식, **같은 YAML 포맷**
 * (재무제표 AI v1.0 §6.8: rule_id · title · severity · legal_basis · condition_expr · effect · message · review_required
 * + 탐지 확장: layer · weight · strength_expr · floor_score · evidence · effective_from/to · enabled · unverified · source).
 * legal_basis 가 빈 규칙·4-eyes 위반·승인 없는 ACTIVE 는 로드 단계에서 거부한다.
 */
class RuleSet private constructor(
    private val name: String,
    private val version: String,
    private val effectiveFrom: LocalDate?,
    private val effectiveTo: LocalDate?,
    private var status: String,
    private val authoredBy: String,
    private var approvedBy: String?,
    private val params: Map<String, Any?>,
    private val rules: List<Rule>,
    private val unverifiedNotes: List<Any?>,
    private val sha256: String,
) {

    class RuleSetError(m: String) : IllegalArgumentException(m) {
        private companion object {
            private const val serialVersionUID: Long = 1L
        }
    }

    /** 규칙 적중 (Python RuleHit) */
    @JvmRecord
    data class RuleHit(
        val ruleId: String,
        val layer: String,
        val kind: String,
        val strength: Double,
        val weight: Double,
        val floorScore: Int?,
        val severity: String,
        val title: String,
        val message: String,
        val legalBasis: List<String>,
        val evidence: Map<String, Any?>,
        val reviewRequired: Boolean,
    ) {
        fun ws(): Double = weight * strength
    }

    /** 규칙 정의 (Python Rule) */
    class Rule internal constructor(
        ruleId: String, title: String, severity: String, legalBasis: List<String?>, conditionExpr: String,
        layer: String, weight: Double, strengthExpr: String?, floorScore: Int?, effect: Map<String, Any?>,
        message: String, evidence: List<String>, reviewRequired: Boolean, effectiveFrom: LocalDate?,
        effectiveTo: LocalDate?, enabled: Boolean, unverified: Boolean, source: String?,
    ) {
        private val ruleId: String
        private val title: String
        private val severity: String
        private val legalBasis: List<String>
        private val conditionExpr: String
        private val layer: String
        private val weight: Double
        private val strengthExpr: String?
        private val floorScore: Int?
        private val effect: Map<String, Any?>
        private val message: String
        private val evidence: List<String>
        private val reviewRequired: Boolean
        private val effectiveFrom: LocalDate?
        private val effectiveTo: LocalDate?
        private val enabled: Boolean
        private val unverified: Boolean
        private val source: String?
        private val cond: PyExpr.Node
        private val strength: PyExpr.Node?

        init {
            if (!SEVERITIES.contains(severity)) {
                throw RuleSetError("$ruleId: severity must be hard|soft|flag")
            }
            // Java isBlank() = 모든 문자가 Character.isWhitespace
            if (legalBasis.isEmpty() || legalBasis.stream().anyMatch { x -> x == null || x.isBlankJava() }) {
                throw RuleSetError("$ruleId: legal_basis must not be empty")
            }
            if (!(weight >= 0.0 && weight <= 1.0)) {
                throw RuleSetError("$ruleId: weight must be within [0,1]")
            }
            this.ruleId = ruleId
            this.title = title
            this.severity = severity
            this.legalBasis = java.util.List.copyOf(legalBasis.map { it!! })
            this.conditionExpr = conditionExpr
            this.layer = layer
            this.weight = weight
            this.strengthExpr = strengthExpr
            this.floorScore = floorScore
            this.effect = effect
            this.message = message
            this.evidence = java.util.List.copyOf(evidence)
            this.reviewRequired = reviewRequired
            this.effectiveFrom = effectiveFrom
            this.effectiveTo = effectiveTo
            this.enabled = enabled
            this.unverified = unverified
            this.source = source
            this.cond = PyExpr.compile(conditionExpr)
            this.strength = if (strengthExpr != null) PyExpr.compile(strengthExpr) else null
        }

        fun ruleId(): String = ruleId

        fun layer(): String = layer

        fun weight(): Double = weight

        fun floorScore(): Int? = floorScore

        fun effect(): Map<String, Any?> = effect

        fun enabled(): Boolean = enabled

        fun unverified(): Boolean = unverified

        fun source(): String? = source

        fun severity(): String = severity

        fun title(): String = title

        fun conditionExpr(): String = conditionExpr

        fun kind(): String {
            val k = effect["kind"]
            return if (k == null) "risk" else PyFormat.str(k)
        }

        fun activeOn(d: LocalDate): Boolean {
            if (!enabled) {
                return false
            }
            if (effectiveFrom != null && d.isBefore(effectiveFrom)) {
                return false
            }
            return effectiveTo == null || d.isBefore(effectiveTo)
        }

        /** Python Rule.evaluate — 조건 거짓이면 null */
        fun evaluate(env: Map<String, Any?>, weightOverride: Double?): RuleHit? {
            if (!PyOps.truthy(cond.eval(env))) {
                return null
            }
            var s = 1.0
            if (strength != null) {
                val v = strength.eval(env) ?: return null
                s = PyOps.toFloat(v)
            }
            if (kind() == "mitigation" && strength == null) {
                val f = effect["factor"]
                s = if (f != null) PyOps.toFloat(f) else s
            }
            val t = if (s < 1.0) s else 1.0   // Python max(0.0, min(1.0, s)) — NaN 처리까지 같게
            s = if (t > 0.0) t else 0.0
            if (s <= 0 && kind() != "flag") {
                return null
            }
            val ev = mutableMapOf<String, Any?>()
            for (path in evidence) {
                ev[path] = resolve(env, path)
            }
            return RuleHit(ruleId, layer, kind(), s, weightOverride ?: weight, floorScore,
                severity, title, formatMessage(message, env), legalBasis, ev, reviewRequired)
        }
    }

    // ------------------------------------------------------------------ 평가

    fun covers(d: LocalDate): Boolean = !d.isBefore(effectiveFrom) && (effectiveTo == null || d.isBefore(effectiveTo))

    fun rule(id: String): Rule = rules.firstOrNull { r -> r.ruleId() == id } ?: throw IllegalArgumentException(id)

    /** Python RuleSet.evaluate — 층 필터 · 규칙별 시행일 · 가중치 대체 */
    fun evaluate(env: Map<String, Any?>, on: LocalDate, layers: Set<String>?,
                 weightOverrides: Map<String, Double>?): List<RuleHit> {
        val out = mutableListOf<RuleHit>()
        for (r in rules) {
            if (layers != null && !layers.contains(r.layer())) {
                continue
            }
            if (!r.activeOn(on)) {
                continue
            }
            val h = r.evaluate(env, if (weightOverrides == null) null else weightOverrides[r.ruleId()])
            if (h != null) {
                out.add(h)
            }
        }
        return out
    }

    fun usesUnverified(hits: Collection<RuleHit>): Boolean {
        val ids = hashSetOf<String>()
        rules.stream().filter(Rule::unverified).forEach { r -> ids.add(r.ruleId()) }
        return hits.stream().anyMatch { h -> ids.contains(h.ruleId) }
    }

    /** 4-eyes 승인(BR-FCD-009) — 작성자 본인 승인 금지 */
    fun approve(approver: String) {
        if (approver == authoredBy) {
            throw SecurityException("4-eyes: 작성자 본인은 승인할 수 없습니다")
        }
        this.approvedBy = approver
        this.status = "ACTIVE"
    }

    /** DB 거버넌스 값(상태 · 작성자 · 승인자)으로 덮어쓴 사본 — YAML 의 값보다 DB 가 우선 */
    fun governed(status: String, authoredBy: String, approvedBy: String?): RuleSet {
        if (approvedBy != null && approvedBy == authoredBy) {
            throw RuleSetError("4-eyes violation: approved_by must differ from authored_by")
        }
        return RuleSet(name, version, effectiveFrom, effectiveTo, status, authoredBy, approvedBy, params, rules,
            unverifiedNotes, sha256)
    }

    fun markDraft() {
        this.status = "DRAFT"
    }

    fun name(): String = name

    fun version(): String = version

    fun effectiveFrom(): LocalDate? = effectiveFrom

    fun effectiveTo(): LocalDate? = effectiveTo

    fun status(): String = status

    fun authoredBy(): String = authoredBy

    fun approvedBy(): String? = approvedBy

    fun params(): Map<String, Any?> = params

    fun rules(): List<Rule> = rules

    fun unverifiedNotes(): List<Any?> = unverifiedNotes

    fun sha256(): String = sha256

    companion object {

        private val SEVERITIES: Set<String> = java.util.Set.of("hard", "soft", "flag")

        // ------------------------------------------------------------------ 로드

        @JvmStatic
        fun parse(yaml: String, defaultSource: String?): RuleSet {
            val y = Yaml(SafeConstructor(LoaderOptions()))
            val doc: Any? = y.load<Any?>(yaml)
            if (doc !is Map<*, *>) {
                throw RuleSetError("ruleset YAML must be a mapping")
            }
            @Suppress("UNCHECKED_CAST") // normalize(Map) 는 항상 LinkedHashMap<String, Any?> 를 돌려준다
            val d = PyOps.normalize(doc) as Map<String, Any?>
            return fromMap(d, defaultSource, sha256(yaml))
        }

        @JvmStatic
        @Suppress("UNCHECKED_CAST") // YAML 정규화 결과(Map<String, Any?>) 를 Java 원본과 같이 무검사 cast
        internal fun fromMap(d: Map<String, Any?>, defaultSource: String?, sha: String): RuleSet {
            val rsSource: String? = if (d.containsKey("source")) PyFormat.str(d["source"]) else defaultSource
            val rules = mutableListOf<Rule>()
            for (o in listOfAny(d["rules"])) {
                val rd = o as Map<String, Any?>
                if (!rd.containsKey("rule_id") || !rd.containsKey("condition_expr")) {
                    throw RuleSetError("rule_id/condition_expr required")
                }
                val id = PyFormat.str(rd["rule_id"])
                val sx = rd["strength_expr"]
                val floor = rd["floor_score"]
                val effectRaw = rd["effect"]
                rules.add(Rule(id, PyFormat.str(rd.getOrDefault("title", id)),
                    PyFormat.str(rd.getOrDefault("severity", "soft")),
                    listOfAny(rd["legal_basis"]).map { x -> if (x == null) null else PyFormat.str(x) },
                    PyFormat.str(rd["condition_expr"]), PyFormat.str(rd.getOrDefault("layer", "L1")),
                    PyOps.toFloat(rd.getOrDefault("weight", 0.5)), if (sx == null) null else PyFormat.str(sx),
                    if (floor == null) null else PyOps.toInt(floor).toInt(),
                    if (effectRaw is Map<*, *>) effectRaw as Map<String, Any?> else java.util.Map.of(),
                    PyFormat.str(rd.getOrDefault("message", "")),
                    listOfAny(rd["evidence"]).map { x -> PyFormat.str(x) },
                    PyOps.truthy(rd.getOrDefault("review_required", false)),
                    date(rd["effective_from"]), date(rd["effective_to"]),
                    PyOps.truthy(rd.getOrDefault("enabled", true)), PyOps.truthy(rd.getOrDefault("unverified", false)),
                    if (rd.containsKey("source")) PyFormat.str(rd["source"]) else rsSource))
            }
            if (rules.map { it.ruleId() }.distinct().size != rules.size) {
                throw RuleSetError("duplicate rule_id in ruleset")
            }
            val status = PyFormat.str(d.getOrDefault("status", "DRAFT"))
            val authored = PyFormat.str(d.getOrDefault("authored_by", "unknown"))
            val approvedRaw = d["approved_by"]
            val approved: String? = if (approvedRaw == null) null else PyFormat.str(approvedRaw)
            if (approved != null && approved == authored) {
                throw RuleSetError("4-eyes violation: approved_by must differ from authored_by")
            }
            if (status == "ACTIVE" && (approved == null || approved.isEmpty())) {
                throw RuleSetError("ACTIVE ruleset requires approved_by")
            }
            if (!d.containsKey("version") || !d.containsKey("effective_from")) {
                throw RuleSetError("version/effective_from required")
            }
            val paramsRaw = d["params"]
            return RuleSet(PyFormat.str(d.getOrDefault("ruleset", "rules")), PyFormat.str(d["version"]),
                date(d["effective_from"]), date(d["effective_to"]), status, authored, approved,
                if (paramsRaw is Map<*, *>) paramsRaw as Map<String, Any?> else java.util.Map.of(),
                java.util.List.copyOf(rules), listOfAny(d["unverified"]), sha)
        }

        private fun listOfAny(o: Any?): List<Any?> {
            if (o == null) {
                return java.util.List.of()
            }
            if (o is Collection<*>) {
                return ArrayList<Any?>(o)
            }
            throw RuleSetError("list expected: $o")
        }

        private fun date(v: Any?): LocalDate? {
            if (v == null) {
                return null
            }
            val s = PyFormat.str(v)
            if (s.isEmpty() || s == "null") {
                return null
            }
            return LocalDate.parse(s)
        }

        @JvmStatic
        fun sha256(text: String): String {
            try {
                return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(text.toByteArray(StandardCharsets.UTF_8)))
            } catch (e: NoSuchAlgorithmException) {
                throw IllegalStateException(e)
            }
        }

        // ------------------------------------------------------------------ 메시지

        private val PLACEHOLDER: Pattern = Pattern.compile("\\{([A-Za-z_][A-Za-z0-9_.]*)(?::([^}]*))?\\}")
        private val DOT: Pattern = Pattern.compile("\\.")

        @JvmStatic
        internal fun resolve(env: Map<String, Any?>, dotted: String): Any? {
            val parts = DOT.split(dotted)
            var cur = env[parts[0]]
            for (i in 1 until parts.size) {
                if (cur == null) {
                    return null
                }
                cur = PyExpr.getAttr(cur, parts[i])
            }
            return cur
        }

        /** '{tx.amount:,.0f}원' 같은 점 경로 플레이스홀더 치환 (Python format_message) */
        @JvmStatic
        fun formatMessage(template: String?, env: Map<String, Any?>): String {
            if (template == null) {
                return ""
            }
            val m = PLACEHOLDER.matcher(template)
            val sb = StringBuilder()
            while (m.find()) {
                val v = resolve(env, m.group(1))
                val spec: String? = m.group(2)
                val rep: String = if (v == null) {
                    "-"
                } else if (spec == null || spec.isEmpty()) {
                    PyFormat.str(v)
                } else {
                    try {
                        PyFormat.format(v, spec)
                    } catch (e: PyOps.PyValueError) {
                        PyFormat.str(v)
                    } catch (e: PyOps.PyTypeError) {
                        PyFormat.str(v)
                    }
                }
                m.appendReplacement(sb, Matcher.quoteReplacement(rep))
            }
            m.appendTail(sb)
            return sb.toString()
        }
    }
}
