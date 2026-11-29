package com.atomeng.erp.fcd.domain.rules

import java.math.BigDecimal
import java.math.RoundingMode
import java.util.regex.Pattern

/**
 * Python 값 의미론 이식 — 룰셋 표현식이 Python 프로토타입(atomeng_common.rules.expr)과 **같은 결과**를 내도록 한다.
 *
 * 값 모델: `null`=None, [Boolean]=bool, [Long]=int, [Double]=float, [String]=str,
 * [List]=list/tuple, [Set]=frozenset, [Map]=dict. 외부(JSON·YAML)에서 들어온 값은
 * [normalize] 로 이 모델로 바꾼다.
 */
object PyOps {

    /** Python TypeError — 비교·함수 호출 경로에서는 잡혀서 False/None 이 되고, 산술 경로에서는 전파된다 */
    class PyTypeError(m: String) : RuntimeException(m) {
        private companion object {
            private const val serialVersionUID: Long = 1L
        }
    }

    /** Python ValueError — 함수 호출 경로에서 잡혀 None */
    class PyValueError(m: String) : RuntimeException(m) {
        private companion object {
            private const val serialVersionUID: Long = 1L
        }
    }

    /** ZeroDivisionError — Python 평가기는 잡지 않으므로 그대로 전파 */
    class PyZeroDivision : ArithmeticException("division by zero") {
        private companion object {
            private const val serialVersionUID: Long = 1L
        }
    }

    private val FLOAT_LITERAL: Pattern = Pattern.compile("[+-]?(\\d+\\.?\\d*|\\.\\d+)(e[+-]?\\d+)?")

    // ------------------------------------------------------------------ 정규화

    @JvmStatic
    fun normalize(v: Any?): Any? {
        if (v == null || v is String || v is Boolean || v is Long || v is Double) {
            return v
        }
        if (v is Int) {
            return v.toLong()
        }
        if (v is Short) {
            return v.toLong()
        }
        if (v is Byte) {
            return v.toLong()
        }
        if (v is java.math.BigInteger) {
            return v.toLong()
        }
        if (v is Float) {
            return v.toDouble()
        }
        if (v is BigDecimal) {
            return if (v.scale() <= 0 && v.stripTrailingZeros().scale() <= 0) v.longValueExact() else v.toDouble()
        }
        if (v is Number) {
            return v.toDouble()
        }
        if (v is java.util.Date) {
            return v.toInstant().atZone(java.time.ZoneOffset.UTC).toLocalDate().toString()
        }
        if (v is java.time.temporal.TemporalAccessor) {
            return v.toString()
        }
        if (v is Map<*, *>) {
            val out = LinkedHashMap<String, Any?>()
            v.forEach { (k, x) -> out[k.toString()] = normalize(x) }
            return out
        }
        if (v is Set<*>) {
            val out = java.util.LinkedHashSet<Any?>()
            v.forEach { x -> out.add(normalize(x)) }
            return out
        }
        if (v is Collection<*>) {
            val out = ArrayList<Any?>(v.size)
            v.forEach { x -> out.add(normalize(x)) }
            return out
        }
        if (v.javaClass.isArray && v is Array<*>) {
            val out = ArrayList<Any?>(v.size)
            for (x in v) {
                out.add(normalize(x))
            }
            return out
        }
        return v.toString()
    }

    // ------------------------------------------------------------------ 진리값 · 동등 · 대소

    @JvmStatic
    fun truthy(v: Any?): Boolean {
        if (v == null) {
            return false
        }
        if (v is Boolean) {
            return v
        }
        if (v is Long) {
            val l: Long = v
            return l != 0L
        }
        if (v is Double) {
            val d: Double = v
            return d != 0.0   // NaN 은 참
        }
        if (v is String) {
            return v.isNotEmpty()
        }
        if (v is Collection<*>) {
            return !v.isEmpty()
        }
        if (v is Map<*, *>) {
            return !v.isEmpty()
        }
        return true
    }

    @JvmStatic
    internal fun isNum(v: Any?): Boolean = v is Long || v is Double || v is Boolean

    @JvmStatic
    internal fun isIntLike(v: Any?): Boolean = v is Long || v is Boolean

    @JvmStatic
    internal fun asLong(v: Any?): Long {
        if (v is Boolean) {
            return if (v) 1L else 0L
        }
        return v as Long
    }

    @JvmStatic
    internal fun asDouble(v: Any?): Double {
        if (v is Double) {
            return v
        }
        return asLong(v).toDouble()
    }

    @JvmStatic
    fun pyEq(a: Any?, b: Any?): Boolean {
        if (a == null || b == null) {
            return a == null && b == null
        }
        if (isNum(a) && isNum(b)) {
            if (isIntLike(a) && isIntLike(b)) {
                return asLong(a) == asLong(b)
            }
            val x: Double = asDouble(a)
            val y: Double = asDouble(b)
            return x == y
        }
        if (a is String && b is String) {
            return a == b
        }
        if (a is List<*> && b is List<*>) {
            if (a.size != b.size) {
                return false
            }
            for (i in a.indices) {
                if (!pyEq(a[i], b[i])) {
                    return false
                }
            }
            return true
        }
        if (a is Set<*> && b is Set<*>) {
            return a.size == b.size && a.stream().allMatch { e -> contains(b, e) }
        }
        if (a is Map<*, *> && b is Map<*, *>) {
            if (a.keys != b.keys) {
                return false
            }
            for (e in a.entries) {
                if (!pyEq(e.value, b[e.key])) {
                    return false
                }
            }
            return true
        }
        return false
    }

    /** Python 대소 비교. 타입이 맞지 않으면 TypeError */
    @JvmStatic
    fun pyCompare(a: Any?, b: Any?): Int {
        if (a != null && b != null) {
            if (isNum(a) && isNum(b)) {
                if (isIntLike(a) && isIntLike(b)) {
                    return java.lang.Long.compare(asLong(a), asLong(b))
                }
                val x: Double = asDouble(a)
                val y: Double = asDouble(b)
                if (java.lang.Double.isNaN(x) || java.lang.Double.isNaN(y)) {
                    return Int.MIN_VALUE   // NaN: 모든 대소 비교 거짓
                }
                return if (x < y) -1 else (if (x > y) 1 else 0)
            }
            if (a is String && b is String) {
                return Integer.signum(compareCodePoints(a, b))
            }
            if (a is List<*> && b is List<*>) {
                for (i in 0 until Math.min(a.size, b.size)) {
                    if (!pyEq(a[i], b[i])) {
                        return pyCompare(a[i], b[i])
                    }
                }
                return Integer.compare(a.size, b.size)
            }
        }
        throw PyTypeError("'<' not supported between " + typeName(a) + " and " + typeName(b))
    }

    private fun compareCodePoints(x: String, y: String): Int {
        var i = 0
        var j = 0
        while (i < x.length && j < y.length) {
            val a = x.codePointAt(i)
            val b = y.codePointAt(j)
            if (a != b) {
                return Integer.compare(a, b)
            }
            i += Character.charCount(a)
            j += Character.charCount(b)
        }
        if (i < x.length) {
            return 1
        }
        return if (j < y.length) -1 else 0
    }

    @JvmStatic
    fun lt(a: Any?, b: Any?): Boolean {
        val c = pyCompare(a, b)
        return c != Int.MIN_VALUE && c < 0
    }

    @JvmStatic
    fun gt(a: Any?, b: Any?): Boolean {
        val c = pyCompare(a, b)
        return c != Int.MIN_VALUE && c > 0
    }

    @JvmStatic
    fun le(a: Any?, b: Any?): Boolean {
        val c = pyCompare(a, b)
        return c != Int.MIN_VALUE && c <= 0
    }

    @JvmStatic
    fun ge(a: Any?, b: Any?): Boolean {
        val c = pyCompare(a, b)
        return c != Int.MIN_VALUE && c >= 0
    }

    /** Python `is` — Java 원본과 같은 참조 동일성(===), bool 만 값 비교 */
    @JvmStatic
    fun `is`(a: Any?, b: Any?): Boolean {
        if (a == null || b == null) {
            return a === b
        }
        if (a is Boolean && b is Boolean) {
            return a == b
        }
        return a === b
    }

    /** `a in b` */
    @JvmStatic
    fun contains(b: Any?, a: Any?): Boolean {
        if (b is Map<*, *>) {
            return a is String && b.containsKey(a)
        }
        if (b is Collection<*>) {
            for (x in b) {
                if (pyEq(a, x)) {
                    return true
                }
            }
            return false
        }
        if (b is String) {
            if (a is String) {
                return b.contains(a)
            }
            throw PyTypeError("'in <string>' requires string as left operand")
        }
        throw PyTypeError("argument of type '" + typeName(b) + "' is not iterable")
    }

    @JvmStatic
    fun typeName(v: Any?): String {
        if (v == null) {
            return "NoneType"
        }
        if (v is Boolean) {
            return "bool"
        }
        if (v is Long) {
            return "int"
        }
        if (v is Double) {
            return "float"
        }
        if (v is String) {
            return "str"
        }
        if (v is List<*>) {
            return "list"
        }
        if (v is Set<*>) {
            return "frozenset"
        }
        if (v is Map<*, *>) {
            return "dict"
        }
        return v.javaClass.simpleName
    }

    // ------------------------------------------------------------------ 산술

    @JvmStatic
    fun add(a: Any?, b: Any?): Any {
        if (isNum(a) && isNum(b)) {
            if (isIntLike(a) && isIntLike(b)) {
                return asLong(a) + asLong(b)
            }
            return asDouble(a) + asDouble(b)
        }
        if (a is String && b is String) {
            return a + b
        }
        if (a is List<*> && b is List<*>) {
            val out = ArrayList<Any?>(a)
            out.addAll(b)
            return out
        }
        throw PyTypeError("unsupported operand type(s) for +: " + typeName(a) + " and " + typeName(b))
    }

    @JvmStatic
    fun sub(a: Any?, b: Any?): Any {
        requireNums(a, b, "-")
        if (isIntLike(a) && isIntLike(b)) {
            return asLong(a) - asLong(b)
        }
        return asDouble(a) - asDouble(b)
    }

    @JvmStatic
    fun mul(a: Any?, b: Any?): Any {
        requireNums(a, b, "*")
        if (isIntLike(a) && isIntLike(b)) {
            return asLong(a) * asLong(b)
        }
        return asDouble(a) * asDouble(b)
    }

    @JvmStatic
    fun div(a: Any?, b: Any?): Any {
        requireNums(a, b, "/")
        val y = asDouble(b)
        if (y == 0.0) {
            throw PyZeroDivision()
        }
        if (isIntLike(a) && isIntLike(b)) {
            // int / int: 정확한 나눗셈의 가장 가까운 double (Python true division)
            return BigDecimal(asLong(a)).divide(BigDecimal(asLong(b)), java.math.MathContext.DECIMAL128)
                .toDouble()
        }
        return asDouble(a) / y
    }

    @JvmStatic
    fun floorDiv(a: Any?, b: Any?): Any {
        requireNums(a, b, "//")
        if (isIntLike(a) && isIntLike(b)) {
            if (asLong(b) == 0L) {
                throw PyZeroDivision()
            }
            return Math.floorDiv(asLong(a), asLong(b))
        }
        val x = asDouble(a)
        val y = asDouble(b)
        if (y == 0.0) {
            throw PyZeroDivision()
        }
        val mod = pyFmod(x, y)
        return Math.floor((x - mod) / y + 0.0)
    }

    @JvmStatic
    fun mod(a: Any?, b: Any?): Any {
        if (a is String) {
            throw PyTypeError("printf-style formatting not allowed")
        }
        requireNums(a, b, "%")
        if (isIntLike(a) && isIntLike(b)) {
            if (asLong(b) == 0L) {
                throw PyZeroDivision()
            }
            return Math.floorMod(asLong(a), asLong(b))
        }
        val y = asDouble(b)
        if (y == 0.0) {
            throw PyZeroDivision()
        }
        return pyFmod(asDouble(a), y)
    }

    /** CPython float_rem: fmod 후 부호를 제수 쪽으로 맞춤 */
    @JvmStatic
    internal fun pyFmod(x: Double, y: Double): Double {
        var mod = x % y
        if (mod != 0.0) {
            if ((y < 0) != (mod < 0)) {
                mod += y
            }
        } else {
            mod = Math.copySign(0.0, y)
        }
        return mod
    }

    @JvmStatic
    fun pow(a: Any?, b: Any?): Any {
        requireNums(a, b, "**")
        if (isIntLike(a) && isIntLike(b) && asLong(b) >= 0) {
            val base = asLong(a)
            val e = asLong(b)
            // SEC-FCD-005: |base| ≤ 1 은 넘침 없이 e 번 반복하므로(1 ** 2^63-1 → 9e18 회) 결과를 바로 계산.
            // |base| ≥ 2 는 63 회 안에 multiplyExact 가 넘침을 던지므로 반복 횟수가 자연히 제한된다.
            if (base == 0L) {
                return if (e == 0L) 1L else 0L
            }
            if (base == 1L) {
                return 1L
            }
            if (base == -1L) {
                return if ((e and 1L) == 0L) 1L else -1L
            }
            var r = 1L
            var i = 0L
            while (i < e) {
                r = Math.multiplyExact(r, base)
                i++
            }
            return r
        }
        val x = asDouble(a)
        val y = asDouble(b)
        if (x == 0.0 && y < 0) {
            throw PyZeroDivision()
        }
        return Math.pow(x, y)
    }

    @JvmStatic
    fun neg(a: Any?): Any {
        if (a is Double) {
            val d: Double = a
            return -d
        }
        if (isIntLike(a)) {
            return -asLong(a)
        }
        throw PyTypeError("bad operand type for unary -: '" + typeName(a) + "'")
    }

    @JvmStatic
    fun pos(a: Any?): Any {
        if (a is Double) {
            return a
        }
        if (isIntLike(a)) {
            return asLong(a)
        }
        throw PyTypeError("bad operand type for unary +: '" + typeName(a) + "'")
    }

    private fun requireNums(a: Any?, b: Any?, op: String) {
        if (!isNum(a) || !isNum(b)) {
            throw PyTypeError("unsupported operand type(s) for " + op + ": " + typeName(a) + " and " + typeName(b))
        }
    }

    // ------------------------------------------------------------------ 반올림 · 변환

    /** Python round(x) — 짝수 반올림, 정수 반환 */
    @JvmStatic
    fun roundHalfEven(x: Double): Long {
        if (java.lang.Double.isNaN(x)) {
            throw PyValueError("cannot convert float NaN to integer")
        }
        if (java.lang.Double.isInfinite(x)) {
            throw ArithmeticException("cannot convert float infinity to integer")
        }
        return Math.rint(x).toLong()
    }

    /** CPython floatobject.c: (DBL_MANT_DIG - DBL_MIN_EXP) * 0.30103 = 323, -(DBL_MAX_EXP + 1) * 0.30103 = -308 */
    internal const val ROUND_NDIGITS_MAX: Long = 323
    internal const val ROUND_NDIGITS_MIN: Long = -308

    /** Python round(int, n) — n ≥ 0 은 그대로, 음수는 10^-n 단위 짝수 반올림. |long| < 10^19 이므로 n ≤ -20 은 0. */
    @JvmStatic
    fun roundInt(l: Long, n: Long): Long {
        if (n >= 0) {
            return l
        }
        if (n < -19) {
            return 0L
        }
        return BigDecimal(l).setScale(n.toInt(), RoundingMode.HALF_EVEN).toLong()
    }

    /** Python round(x, n) — 이진값 그대로 십진 짝수 반올림(CPython 의 correctly-rounded 방식과 같음) */
    @JvmStatic
    fun round(x: Double, n: Long): Double {
        if (java.lang.Double.isNaN(x) || java.lang.Double.isInfinite(x)) {
            return x
        }
        // CPython float.__round__ 과 같은 경계(NDIGITS_MAX/MIN): 이 밖은 계산 없이 x 또는 ±0.0.
        // SEC-FCD-006: round(0.5, 999999999) 가 10^999999999 자리 BigDecimal 을 만들던 DoS 차단.
        if (n > ROUND_NDIGITS_MAX) {
            return x
        }
        if (n < ROUND_NDIGITS_MIN) {
            return 0.0 * x
        }
        return BigDecimal(x).setScale(n.toInt(), RoundingMode.HALF_EVEN).toDouble()
    }

    @JvmStatic
    fun toFloat(v: Any?): Double {
        if (v == null) {
            throw PyTypeError("float() argument must be a string or a real number, not 'NoneType'")
        }
        if (isNum(v)) {
            return asDouble(v)
        }
        if (v is String) {
            // Java strip() = Character.isWhitespace, toLowerCase(Locale.ROOT) = lowercase()
            val t = v.trim { Character.isWhitespace(it) }.replace("_", "").lowercase()
            when (t) {
                "nan", "+nan", "-nan" -> return Double.NaN
                "inf", "+inf", "infinity", "+infinity" -> return Double.POSITIVE_INFINITY
                "-inf", "-infinity" -> return Double.NEGATIVE_INFINITY
                else -> {
                    try {
                        if (!FLOAT_LITERAL.matcher(t).matches()) {
                            throw NumberFormatException(t)
                        }
                        return java.lang.Double.parseDouble(t)
                    } catch (e: NumberFormatException) {
                        throw PyValueError("could not convert string to float: '$v'")
                    }
                }
            }
        }
        throw PyTypeError("float() argument must be a string or a real number, not '" + typeName(v) + "'")
    }

    @JvmStatic
    fun toInt(v: Any?): Long {
        if (v == null) {
            throw PyTypeError("int() argument must be a string or a real number, not 'NoneType'")
        }
        if (v is Double) {
            val d: Double = v
            if (java.lang.Double.isNaN(d)) {
                throw PyValueError("cannot convert float NaN to integer")
            }
            return (if (d < 0) Math.ceil(d) else Math.floor(d)).toLong()
        }
        if (isIntLike(v)) {
            return asLong(v)
        }
        if (v is String) {
            try {
                return java.lang.Long.parseLong(v.trim { Character.isWhitespace(it) }.replace("_", ""))
            } catch (e: NumberFormatException) {
                throw PyValueError("invalid literal for int() with base 10: '$v'")
            }
        }
        throw PyTypeError("int() argument must be a string or a real number, not '" + typeName(v) + "'")
    }

    @JvmStatic
    fun iter(v: Any?): Iterable<*> {
        if (v is Collection<*>) {
            return v
        }
        if (v is Map<*, *>) {
            return v.keys
        }
        if (v is String) {
            val out = ArrayList<Any?>()
            v.codePoints().forEach { cp -> out.add(String(Character.toChars(cp))) }
            return out
        }
        throw PyTypeError("'" + typeName(v) + "' object is not iterable")
    }

    /** min/max — 첫 번째 극값을 그대로 반환(Python 과 같음) */
    @JvmStatic
    fun minMax(args: List<Any?>, max: Boolean): Any? {
        val it: Iterator<*> = if (args.size == 1) {
            iter(args[0]).iterator()
        } else if (args.isEmpty()) {
            throw PyTypeError("expected at least 1 argument, got 0")
        } else {
            args.iterator()
        }
        if (!it.hasNext()) {
            throw PyValueError("arg is an empty sequence")
        }
        var best = it.next()
        while (it.hasNext()) {
            val v = it.next()
            if (if (max) gtStrict(v, best) else gtStrict(best, v)) {
                best = v
            }
        }
        return best
    }

    private fun gtStrict(a: Any?, b: Any?): Boolean {
        val c = pyCompare(a, b)
        return c != Int.MIN_VALUE && c > 0
    }

    @JvmStatic
    fun isNaN(v: Any?): Boolean = v is Double && v.isNaN()
}
