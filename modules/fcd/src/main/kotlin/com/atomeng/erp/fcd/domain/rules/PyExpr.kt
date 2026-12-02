package com.atomeng.erp.fcd.domain.rules

import com.atomeng.common.core.text.trimJava
import java.util.concurrent.ConcurrentHashMap
import java.util.regex.Pattern

/**
 * 화이트리스트 안전 표현식 평가기 — Python 프로토타입 `atomeng_common.rules.expr` 의 Java 이식(현재 Kotlin).
 * **eval·스크립트 엔진을 쓰지 않는다**: 직접 만든 토크나이저·재귀 하강 파서로 Python 식 부분집합만 받아
 * 클로저 트리로 컴파일한다(재무제표 AI v1.0 P2 "eval 금지, 화이트리스트 AST").
 *
 * 허용: and/or/not, 비교(체이닝·in·not in·is·is not), + - * / // % **, 단항 - +, 조건식(a if c else b),
 * 속성(ns.field), 첨자(x['k']), 리스트·튜플·집합 리터럴, 화이트리스트 함수
 * (min max abs round len clip log exp sqrt float int bool any all isnull coalesce).
 * 금지: 그 밖의 함수 호출, 람다, 컴프리헨션, 딕셔너리 리터럴, 슬라이스, 비트 연산, '_' 로 시작하는 이름·속성·키.
 */
object PyExpr {

    /** 컴파일된 식 */
    fun interface Node {
        fun eval(env: Map<String, Any?>): Any?
    }

    class ExprError(m: String) : IllegalArgumentException(m) {
        private companion object {
            private const val serialVersionUID: Long = 1L
        }
    }

    @JvmField
    val SAFE_FUNCS: Set<String> = java.util.Set.of("min", "max", "abs", "round", "len", "clip", "log", "exp",
        "sqrt", "float", "int", "bool", "any", "all", "isnull", "coalesce")

    private val CACHE: MutableMap<String, Node> = ConcurrentHashMap()

    /** SEC-FCD-003: 식 길이 · 중첩 깊이 상한 — 깊은 괄호로 StackOverflowError(500) 를 내는 입력 차단 */
    const val MAX_EXPR_LENGTH: Int = 4000
    const val MAX_NESTING_DEPTH: Int = 200 // 괄호 한 단 = test · notTest · factor 3 단 → 약 66 단 괄호

    private val WS: Pattern = Pattern.compile("\\s+")
    private val STRING_PREFIX: Pattern = Pattern.compile("(?i)[rbuf]{1,2}")

    @JvmStatic
    fun compile(src: String?): Node {
        if (src != null && src.length > MAX_EXPR_LENGTH) {
            throw ExprError("expression too long: " + src.length + " > " + MAX_EXPR_LENGTH)
        }
        // Java: String.join(" ", src.trim().split("\\s+")) — trim 은 ' ' 이하 문자, split 은 뒤쪽 빈 조각 버림
        val norm = WS.split(src!!.trimJava()).joinToString(" ")
        return CACHE.computeIfAbsent(norm) { s -> Parser(Lexer(s).tokens()).parseAll() }
    }

    @JvmStatic
    fun evaluate(src: String?, env: Map<String, Any?>): Any? = compile(src).eval(env)

    /** 속성 접근(_get): dict 면 키(없으면 None), 그 밖은 None */
    @JvmStatic
    fun getAttr(obj: Any?, name: String): Any? {
        if (name.startsWith("_")) {
            throw ExprError("private attribute access is not allowed: $name")
        }
        if (obj is Map<*, *>) {
            return obj[name]
        }
        return null
    }

    // ================================================================== 토크나이저

    internal enum class T { NUM, STR, NAME, OP, END }

    internal class Tok(val type: T, val text: String, val value: Any?)

    private val OPS = arrayOf("**", "//", "==", "!=", "<=", ">=", "<<", ">>", "->", ":=",
        "(", ")", "[", "]", "{", "}", ",", ".", ":", "+", "-", "*", "/", "%", "<", ">", "|",
        "&", "^", "~", "@", "=", ";")

    internal class Lexer(private val s: String) {
        private var i = 0

        fun tokens(): List<Tok> {
            val out = mutableListOf<Tok>()
            while (true) {
                while (i < s.length && Character.isWhitespace(s[i])) {
                    i++
                }
                if (i >= s.length) {
                    out.add(Tok(T.END, "", null))
                    break
                }
                val c = s[i]
                if (Character.isDigit(c) || (c == '.' && i + 1 < s.length && Character.isDigit(s[i + 1]))) {
                    out.add(number())
                } else if (c == '\'' || c == '"') {
                    out.add(string(c))
                } else if (Character.isLetter(c) || c == '_') {
                    val st = i
                    while (i < s.length && (Character.isLetterOrDigit(s[i]) || s[i] == '_')) {
                        i++
                    }
                    val w = s.substring(st, i)
                    if (i < s.length && (s[i] == '\'' || s[i] == '"') && STRING_PREFIX.matcher(w).matches()) {
                        throw ExprError("syntax not allowed: string prefix $w")
                    }
                    out.add(Tok(T.NAME, w, null))
                } else {
                    var hit: String? = null
                    for (op in OPS) {
                        if (s.startsWith(op, i)) {
                            hit = op
                            break
                        }
                    }
                    if (hit == null) {
                        throw ExprError("syntax error: unexpected character '$c'")
                    }
                    i += hit.length
                    out.add(Tok(T.OP, hit, null))
                }
            }
            return out
        }

        private fun number(): Tok {
            val st = i
            var isFloat = false
            while (i < s.length && (Character.isDigit(s[i]) || s[i] == '_')) {
                i++
            }
            if (i < s.length && s[i] == '.') {
                isFloat = true
                i++
                while (i < s.length && (Character.isDigit(s[i]) || s[i] == '_')) {
                    i++
                }
            }
            if (i < s.length && (s[i] == 'e' || s[i] == 'E')) {
                val save = i
                i++
                if (i < s.length && (s[i] == '+' || s[i] == '-')) {
                    i++
                }
                if (i < s.length && Character.isDigit(s[i])) {
                    isFloat = true
                    while (i < s.length && Character.isDigit(s[i])) {
                        i++
                    }
                } else {
                    i = save
                }
            }
            if (i < s.length && (Character.isLetter(s[i]) || s[i] == '_')) {
                throw ExprError("syntax error: invalid number literal")
            }
            val txt = s.substring(st, i).replace("_", "")
            val v: Any = if (isFloat) java.lang.Double.parseDouble(txt) else java.lang.Long.parseLong(txt)
            return Tok(T.NUM, txt, v)
        }

        private fun string(q: Char): Tok {
            i++
            val sb = StringBuilder()
            while (i < s.length && s[i] != q) {
                val c = s[i++]
                if (c == '\\' && i < s.length) {
                    val e = s[i++]
                    when (e) {
                        'n' -> sb.append('\n')
                        't' -> sb.append('\t')
                        'r' -> sb.append('\r')
                        '\\' -> sb.append('\\')
                        '\'' -> sb.append('\'')
                        '"' -> sb.append('"')
                        '0' -> sb.append('\u0000')
                        else -> sb.append('\\').append(e)
                    }
                } else {
                    sb.append(c)
                }
            }
            if (i >= s.length) {
                throw ExprError("syntax error: unterminated string literal")
            }
            i++
            return Tok(T.STR, sb.toString(), sb.toString())
        }
    }

    // ================================================================== 파서 → 노드

    private val KEYWORDS: Set<String> = java.util.Set.of("and", "or", "not", "in", "is", "if", "else", "lambda",
        "for", "None", "True", "False", "await", "yield", "import", "from", "def", "class", "return", "del",
        "global", "nonlocal", "assert", "async", "with", "while", "try", "except", "finally", "raise", "pass",
        "break", "continue", "as", "elif")

    /** 리터럴 판별용 표식 */
    private class Const(val value: Any?) : Node {
        override fun eval(env: Map<String, Any?>): Any? = value
    }

    internal class Parser(private val toks: List<Tok>) {
        private var p = 0
        private var depth = 0

        private fun enter() {
            if (++depth > MAX_NESTING_DEPTH) {
                throw ExprError("expression nested too deeply (max $MAX_NESTING_DEPTH)")
            }
        }

        private fun peek(): Tok = toks[p]

        private fun isOp(op: String): Boolean = peek().type == T.OP && peek().text == op

        private fun isKw(kw: String): Boolean = peek().type == T.NAME && peek().text == kw

        private fun next(): Tok = toks[p++]

        private fun expectOp(op: String) {
            if (!isOp(op)) {
                throw ExprError("syntax error: expected '" + op + "' near '" + peek().text + "'")
            }
            p++
        }

        fun parseAll(): Node {
            val n = testList()
            if (peek().type != T.END) {
                if (isOp("=") || isOp(":=")) {
                    throw ExprError("syntax not allowed: assignment")
                }
                throw ExprError("syntax error near '" + peek().text + "'")
            }
            return n
        }

        /** 최상위 a, b → 튜플 */
        private fun testList(): Node {
            val first = test()
            if (!isOp(",")) {
                return first
            }
            val items = mutableListOf<Node>()
            items.add(first)
            while (isOp(",")) {
                p++
                if (peek().type == T.END || isOp(")")) {
                    break
                }
                items.add(test())
            }
            return seq(items, "tuple")
        }

        private fun test(): Node {
            enter()
            try {
                return testInner()
            } finally {
                depth--
            }
        }

        private fun testInner(): Node {
            if (isKw("lambda")) {
                throw ExprError("syntax not allowed: Lambda")
            }
            val body = orTest()
            if (isKw("if")) {
                p++
                val cond = orTest()
                if (!isKw("else")) {
                    throw ExprError("syntax error: expected 'else'")
                }
                p++
                val other = test()
                return Node { env -> if (PyOps.truthy(cond.eval(env))) body.eval(env) else other.eval(env) }
            }
            return body
        }

        private fun orTest(): Node {
            val left = andTest()
            if (!isKw("or")) {
                return left
            }
            val parts = ArrayList<Node>(java.util.List.of(left))
            while (isKw("or")) {
                p++
                parts.add(andTest())
            }
            return Node { env ->
                var r: Any? = false
                for (n in parts) {
                    r = n.eval(env)
                    if (PyOps.truthy(r)) {
                        return@Node r
                    }
                }
                r
            }
        }

        private fun andTest(): Node {
            val left = notTest()
            if (!isKw("and")) {
                return left
            }
            val parts = ArrayList<Node>(java.util.List.of(left))
            while (isKw("and")) {
                p++
                parts.add(notTest())
            }
            return Node { env ->
                var r: Any? = true
                for (n in parts) {
                    r = n.eval(env)
                    if (!PyOps.truthy(r)) {
                        return@Node r
                    }
                }
                r
            }
        }

        private fun notTest(): Node {
            enter()
            try {
                return notTestInner()
            } finally {
                depth--
            }
        }

        private fun notTestInner(): Node {
            if (isKw("not")) {
                p++
                val x = notTest()
                return Node { env -> !PyOps.truthy(x.eval(env)) }
            }
            return comparison()
        }

        private fun compOp(): String? {
            val t = peek()
            if (t.type == T.OP) {
                return when (t.text) {
                    "<", ">", "==", ">=", "<=", "!=" -> {
                        p++
                        t.text
                    }
                    else -> null
                }
            }
            if (t.type == T.NAME) {
                if (t.text == "in") {
                    p++
                    return "in"
                }
                if (t.text == "not" && toks[p + 1].type == T.NAME && toks[p + 1].text == "in") {
                    p += 2
                    return "not in"
                }
                if (t.text == "is") {
                    p++
                    if (isKw("not")) {
                        p++
                        return "is not"
                    }
                    return "is"
                }
            }
            return null
        }

        private fun comparison(): Node {
            val left = bitOr()
            val ops = mutableListOf<String>()
            val comps = mutableListOf<Node>()
            while (true) {
                val op = compOp() ?: break
                ops.add(op)
                comps.add(bitOr())
            }
            if (ops.isEmpty()) {
                return left
            }
            return Node { env ->
                var a = left.eval(env)
                for (k in 0 until ops.size) {
                    val o = ops[k]
                    val b = comps[k].eval(env)
                    val eqLike = o == "is" || o == "is not" || o == "==" || o == "!="
                    if ((a == null || b == null) && !eqLike) {
                        return@Node false   // 결측과의 대소·포함 비교는 거짓(판정 보류)
                    }
                    val ok: Boolean = try {
                        when (o) {
                            "==" -> PyOps.pyEq(a, b)
                            "!=" -> !PyOps.pyEq(a, b)
                            "<" -> PyOps.lt(a, b)
                            ">" -> PyOps.gt(a, b)
                            "<=" -> PyOps.le(a, b)
                            ">=" -> PyOps.ge(a, b)
                            "in" -> PyOps.contains(b, a)
                            "not in" -> !PyOps.contains(b, a)
                            "is" -> PyOps.`is`(a, b)
                            "is not" -> !PyOps.`is`(a, b)
                            else -> throw IllegalStateException(o)
                        }
                    } catch (e: PyOps.PyTypeError) {
                        return@Node false
                    }
                    if (!ok) {
                        return@Node false
                    }
                    a = b
                }
                true
            }
        }

        private fun bitOr(): Node {
            val n = arith()
            if (isOp("|") || isOp("&") || isOp("^") || isOp("<<") || isOp(">>")) {
                throw ExprError("operator not allowed: " + peek().text)
            }
            return n
        }

        private fun arith(): Node {
            var left = term()
            while (isOp("+") || isOp("-")) {
                val op = next().text
                val l = left
                val r = term()
                left = binary(l, r, if (op == "+") ADD else SUB)
            }
            return left
        }

        private fun term(): Node {
            var left = factor()
            while (isOp("*") || isOp("/") || isOp("//") || isOp("%") || isOp("@")) {
                val op = next().text
                if (op == "@") {
                    throw ExprError("operator not allowed: MatMult")
                }
                val l = left
                val r = factor()
                left = binary(l, r, when (op) {
                    "*" -> MUL
                    "/" -> DIV
                    "//" -> FLOOR_DIV
                    else -> MOD
                })
            }
            return left
        }

        private fun factor(): Node {
            enter()
            try {
                return factorInner()
            } finally {
                depth--
            }
        }

        private fun factorInner(): Node {
            if (isOp("-")) {
                p++
                val x = factor()
                return Node { env -> PyOps.neg(x.eval(env)) }
            }
            if (isOp("+")) {
                p++
                val x = factor()
                return Node { env -> PyOps.pos(x.eval(env)) }
            }
            if (isOp("~")) {
                throw ExprError("unary operator not allowed")
            }
            return power()
        }

        private fun power(): Node {
            val base = primary()
            if (isOp("**")) {
                p++
                val exp = factor()
                return binary(base, exp, POW)
            }
            return base
        }

        private fun primary(): Node {
            var n = atom()
            val nameTok = toks[p - 1]
            var isBareName = n is NameNode
            while (true) {
                if (isOp(".")) {
                    p++
                    val t = next()
                    if (t.type != T.NAME) {
                        throw ExprError("syntax error: expected attribute name")
                    }
                    val attr = t.text
                    if (attr.startsWith("_")) {
                        throw ExprError("private attribute access is not allowed: $attr")
                    }
                    val base = n
                    n = Node { env -> getAttr(base.eval(env), attr) }
                    isBareName = false
                } else if (isOp("[")) {
                    p++
                    val key = subscript()
                    expectOp("]")
                    val base = n
                    n = Node { env -> subscriptGet(base.eval(env), key.eval(env)) }
                    isBareName = false
                } else if (isOp("(")) {
                    if (!isBareName || !SAFE_FUNCS.contains(nameTok.text)) {
                        throw ExprError("function call not allowed: " + (if (isBareName) nameTok.text else "expr"))
                    }
                    p++
                    val args = mutableListOf<Node>()
                    while (!isOp(")")) {
                        if (peek().type == T.NAME && toks[p + 1].type == T.OP && toks[p + 1].text == "=") {
                            throw ExprError("keyword arguments not allowed")
                        }
                        if (isOp("*") || isOp("**")) {
                            throw ExprError("syntax not allowed: Starred")
                        }
                        args.add(test())
                        if (isKw("for")) {
                            throw ExprError("syntax not allowed: GeneratorExp")
                        }
                        if (!isOp(")")) {
                            expectOp(",")
                        }
                    }
                    p++
                    n = call(nameTok.text, args)
                    isBareName = false
                } else {
                    break
                }
            }
            return n
        }

        private fun subscript(): Node {
            if (isOp(":")) {
                throw ExprError("syntax not allowed: Slice")
            }
            val k = test()
            if (isOp(":")) {
                throw ExprError("syntax not allowed: Slice")
            }
            if (isOp(",")) {
                val items = ArrayList<Node>(java.util.List.of(k))
                while (isOp(",")) {
                    p++
                    if (isOp("]")) {
                        break
                    }
                    items.add(test())
                }
                return seq(items, "tuple")
            }
            return k
        }

        private fun atom(): Node {
            val t = next()
            when (t.type) {
                T.NUM -> return Const(t.value)
                T.STR -> {
                    val sb = StringBuilder(t.text)
                    while (peek().type == T.STR) {
                        sb.append(next().text)
                    }
                    return Const(sb.toString())
                }
                T.NAME -> {
                    when (t.text) {
                        "None" -> return Const(null)
                        "True" -> return Const(true)
                        "False" -> return Const(false)
                        else -> {}
                    }
                    if (KEYWORDS.contains(t.text)) {
                        throw ExprError("syntax error near keyword '" + t.text + "'")
                    }
                    if (t.text.startsWith("_")) {
                        throw ExprError("name not allowed: " + t.text)
                    }
                    return NameNode(t.text)
                }
                T.OP -> {
                    when (t.text) {
                        "(" -> {
                            if (isOp(")")) {
                                p++
                                return Const(java.util.List.of<Any?>())
                            }
                            val first = test()
                            if (isKw("for")) {
                                throw ExprError("syntax not allowed: GeneratorExp")
                            }
                            if (isOp(")")) {
                                p++
                                return first
                            }
                            val items = ArrayList<Node>(java.util.List.of(first))
                            while (isOp(",")) {
                                p++
                                if (isOp(")")) {
                                    break
                                }
                                items.add(test())
                            }
                            expectOp(")")
                            return seq(items, "tuple")
                        }
                        "[" -> {
                            val items = mutableListOf<Node>()
                            while (!isOp("]")) {
                                items.add(test())
                                if (isKw("for")) {
                                    throw ExprError("syntax not allowed: ListComp")
                                }
                                if (!isOp("]")) {
                                    expectOp(",")
                                }
                            }
                            p++
                            return seq(items, "list")
                        }
                        "{" -> {
                            if (isOp("}")) {
                                throw ExprError("syntax not allowed: Dict")
                            }
                            val items = mutableListOf<Node>()
                            while (!isOp("}")) {
                                items.add(test())
                                if (isOp(":")) {
                                    throw ExprError("syntax not allowed: Dict")
                                }
                                if (isKw("for")) {
                                    throw ExprError("syntax not allowed: SetComp")
                                }
                                if (!isOp("}")) {
                                    expectOp(",")
                                }
                            }
                            p++
                            return seq(items, "set")
                        }
                        else -> throw ExprError("syntax error near '" + t.text + "'")
                    }
                }
                else -> throw ExprError("syntax error: unexpected end of expression")
            }
        }

        private companion object {
            val ADD: (Any?, Any?) -> Any? = { a, b -> PyOps.add(a, b) }
            val SUB: (Any?, Any?) -> Any? = { a, b -> PyOps.sub(a, b) }
            val MUL: (Any?, Any?) -> Any? = { a, b -> PyOps.mul(a, b) }
            val DIV: (Any?, Any?) -> Any? = { a, b -> PyOps.div(a, b) }
            val FLOOR_DIV: (Any?, Any?) -> Any? = { a, b -> PyOps.floorDiv(a, b) }
            val MOD: (Any?, Any?) -> Any? = { a, b -> PyOps.mod(a, b) }
            val POW: (Any?, Any?) -> Any? = { a, b -> PyOps.pow(a, b) }

            fun binary(l: Node, r: Node, f: (Any?, Any?) -> Any?): Node = Node { env ->
                val a = l.eval(env)
                val b = r.eval(env)
                if (a == null || b == null) {
                    return@Node null
                }
                f(a, b)
            }

            fun seq(items: List<Node>, kind: String): Node {
                val allConst = items.stream().allMatch { n -> n is Const }
                val ctor: (List<Any?>) -> Any = if (kind == "set") {
                    { l -> java.util.Collections.unmodifiableSet(java.util.LinkedHashSet(l)) }
                } else {
                    { l -> java.util.Collections.unmodifiableList(ArrayList(l)) }
                }
                if (allConst) {
                    val vals = mutableListOf<Any?>()
                    items.forEach { n -> vals.add((n as Const).value) }
                    return Const(ctor(vals))
                }
                return Node { env ->
                    val vals = ArrayList<Any?>(items.size)
                    for (n in items) {
                        vals.add(n.eval(env))
                    }
                    ctor(vals)
                }
            }
        }
    }

    private class NameNode(val name: String) : Node {
        override fun eval(env: Map<String, Any?>): Any? = env[name]
    }

    @JvmStatic
    internal fun subscriptGet(b: Any?, k: Any?): Any? {
        if (k is String && k.startsWith("_")) {
            throw ExprError("private key access is not allowed")
        }
        if (b is Map<*, *>) {
            return if (k is String) b[k] else null
        }
        if (b is List<*> && (k is Long || k is Boolean)) {
            var i = PyOps.asLong(k)
            if (i < 0) {
                i += b.size
            }
            return if (i >= 0 && i < b.size) b[i.toInt()] else null
        }
        if (b is String && (k is Long || k is Boolean)) {
            var i = PyOps.asLong(k)
            val n = b.codePointCount(0, b.length)
            if (i < 0) {
                i += n
            }
            if (i < 0 || i >= n) {
                return null
            }
            val off = b.offsetByCodePoints(0, i.toInt())
            return String(Character.toChars(b.codePointAt(off)))
        }
        return null   // KeyError · IndexError · TypeError → None
    }

    // ================================================================== 함수

    private fun call(fn: String, args: List<Node>): Node = Node { env ->
        val v = ArrayList<Any?>(args.size)
        for (a in args) {
            v.add(a.eval(env))
        }
        try {
            apply(fn, v)
        } catch (e: PyOps.PyTypeError) {
            null
        } catch (e: PyOps.PyValueError) {
            null
        }
    }

    @JvmStatic
    internal fun apply(fn: String, a: List<Any?>): Any? {
        when (fn) {
            "min" -> return PyOps.minMax(a, false)
            "max" -> return PyOps.minMax(a, true)
            "abs" -> {
                arity(a, 1)
                val x = a[0]
                if (x is Double) {
                    return Math.abs(x)
                }
                if (x is Long || x is Boolean) {
                    return Math.abs(PyOps.asLong(x))
                }
                throw PyOps.PyTypeError("bad operand type for abs()")
            }
            "round" -> {
                if (a.isEmpty() || a.size > 2) {
                    throw PyOps.PyTypeError("round() takes 1 or 2 arguments")
                }
                val x = a[0]
                val nd = if (a.size == 2) a[1] else null
                if (nd == null) {
                    if (x is Double) {
                        return PyOps.roundHalfEven(x)
                    }
                    if (x is Long || x is Boolean) {
                        return PyOps.asLong(x)
                    }
                    throw PyOps.PyTypeError("type doesn't define __round__")
                }
                if (!(nd is Long || nd is Boolean)) {
                    throw PyOps.PyTypeError("ndigits must be int")
                }
                val n = PyOps.asLong(nd)
                if (x is Double) {
                    return PyOps.round(x, n)
                }
                if (x is Long || x is Boolean) {
                    return PyOps.roundInt(PyOps.asLong(x), n)
                }
                throw PyOps.PyTypeError("type doesn't define __round__")
            }
            "len" -> {
                arity(a, 1)
                val x = a[0]
                if (x is String) {
                    return x.codePointCount(0, x.length).toLong()
                }
                if (x is Collection<*>) {
                    return x.size.toLong()
                }
                if (x is Map<*, *>) {
                    return x.size.toLong()
                }
                throw PyOps.PyTypeError("object has no len()")
            }
            "clip" -> {
                arity(a, 3)
                val inner = PyOps.minMax(java.util.Arrays.asList(a[2], a[0]), false)
                return PyOps.minMax(java.util.Arrays.asList(a[1], inner), true)
            }
            "log" -> {
                arity(a, 1)
                val x = a[0] ?: throw PyOps.PyTypeError("'>' not supported")
                if (PyOps.gt(x, 0L)) {
                    return Math.log(PyOps.toFloat(x))
                }
                if (!(x is Long || x is Double || x is Boolean)) {
                    throw PyOps.PyTypeError("'>' not supported")
                }
                return Double.NEGATIVE_INFINITY
            }
            "exp" -> {
                arity(a, 1)
                return Math.exp(PyOps.toFloat(numArg(a[0])))
            }
            "sqrt" -> {
                arity(a, 1)
                val x = PyOps.toFloat(numArg(a[0]))
                if (x < 0) {
                    throw PyOps.PyValueError("math domain error")
                }
                return Math.sqrt(x)
            }
            "float" -> return if (a.isEmpty()) 0.0 else PyOps.toFloat(a[0])
            "int" -> return if (a.isEmpty()) 0L else PyOps.toInt(a[0])
            "bool" -> return !a.isEmpty() && PyOps.truthy(a[0])
            "any" -> {
                arity(a, 1)
                for (x in PyOps.iter(a[0])) {
                    if (PyOps.truthy(x)) {
                        return true
                    }
                }
                return false
            }
            "all" -> {
                arity(a, 1)
                for (x in PyOps.iter(a[0])) {
                    if (!PyOps.truthy(x)) {
                        return false
                    }
                }
                return true
            }
            "isnull" -> {
                arity(a, 1)
                return a[0] == null || PyOps.isNaN(a[0])
            }
            "coalesce" -> {
                for (x in a) {
                    if (x != null && !PyOps.isNaN(x)) {
                        return x
                    }
                }
                return null
            }
            else -> throw ExprError("function call not allowed: $fn")
        }
    }

    private fun numArg(x: Any?): Any? {
        if (!(x is Long || x is Double || x is Boolean)) {
            throw PyOps.PyTypeError("must be real number, not " + PyOps.typeName(x))
        }
        return x
    }

    private fun arity(a: List<Any?>, n: Int) {
        if (a.size != n) {
            throw PyOps.PyTypeError("expected " + n + " arguments, got " + a.size)
        }
    }
}
