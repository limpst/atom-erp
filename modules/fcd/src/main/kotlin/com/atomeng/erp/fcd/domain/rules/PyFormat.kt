package com.atomeng.erp.fcd.domain.rules

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.util.regex.Pattern

/**
 * Python `str()`/`repr()`/`format(v, spec)` 이식 — 룰 메시지('{tx.amount:,.0f}원')가
 * 프로토타입과 글자 단위로 같게 나오도록 한다. 지원 스펙: [[fill]align][sign][0][width][,|_][.precision][f|F|%|g|G|e|E|d|s]
 */
object PyFormat {

    private val SPEC: Pattern = Pattern.compile(
        "^(?:(.)?([<>=^]))?([+\\- ])?(#)?(0)?(\\d+)?([,_])?(?:\\.(\\d+))?([bcdeEfFgGnosxX%])?$")

    /** Java `replaceAll("0+$", "")` 와 같은 뒤쪽 0 제거 */
    private val TRAILING_ZEROS: Pattern = Pattern.compile("0+$")

    // ------------------------------------------------------------------ str · repr

    @JvmStatic
    fun str(v: Any?): String {
        if (v is String) {
            return v
        }
        return repr(v)
    }

    @JvmStatic
    fun repr(v: Any?): String {
        if (v == null) {
            return "None"
        }
        if (v is Boolean) {
            return if (v) "True" else "False"
        }
        if (v is Long) {
            return v.toString()
        }
        if (v is Double) {
            return floatRepr(v)
        }
        if (v is String) {
            return strRepr(v)
        }
        if (v is List<*>) {
            val sb = StringBuilder("[")
            for (i in v.indices) {
                if (i > 0) {
                    sb.append(", ")
                }
                sb.append(repr(v[i]))
            }
            return sb.append(']').toString()
        }
        if (v is Set<*>) {
            if (v.isEmpty()) {
                return "frozenset()"
            }
            val sb = StringBuilder("frozenset({")
            var i = 0
            for (x in v) {
                if (i++ > 0) {
                    sb.append(", ")
                }
                sb.append(repr(x))
            }
            return sb.append("})").toString()
        }
        if (v is Map<*, *>) {
            val sb = StringBuilder("{")
            var i = 0
            for (e in v.entries) {
                if (i++ > 0) {
                    sb.append(", ")
                }
                sb.append(repr(e.key)).append(": ").append(repr(e.value))
            }
            return sb.append('}').toString()
        }
        if (v is Collection<*>) {
            return repr(java.util.List.copyOf(v))
        }
        return v.toString()
    }

    private fun strRepr(s: String): String {
        val q = if (s.contains("'") && !s.contains("\"")) '"' else '\''
        val sb = StringBuilder().append(q)
        for (i in 0 until s.length) {
            val c = s[i]
            when (c) {
                '\\' -> sb.append("\\\\")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> {
                    if (c == q) {
                        sb.append('\\').append(c)
                    } else {
                        sb.append(c)
                    }
                }
            }
        }
        return sb.append(q).toString()
    }

    /** Python float repr: 최단 왕복 자릿수, 1e-4 ≤ |x| < 1e16 고정소수, 그 밖은 지수 표기 */
    @JvmStatic
    fun floatRepr(d: Double): String {
        if (java.lang.Double.isNaN(d)) {
            return "nan"
        }
        if (java.lang.Double.isInfinite(d)) {
            return if (d > 0) "inf" else "-inf"
        }
        if (d == 0.0) {
            return if (1 / d < 0) "-0.0" else "0.0"
        }
        // JDK 19+ Double.toString 은 최단 왕복 자릿수(Ryu 계열) — Python repr 과 같은 자릿수
        val bd = BigDecimal(java.lang.Double.toString(Math.abs(d))).stripTrailingZeros()
        val digits = bd.unscaledValue().toString()
        val exp = bd.precision() - bd.scale() - 1
        val sign = if (d < 0) "-" else ""
        if (exp >= -5 + 1 && exp < 16) {
            return sign + fixed(digits, exp, true)
        }
        val mant = if (digits.length == 1) digits else digits[0] + "." + digits.substring(1)
        return sign + mant + "e" + (if (exp < 0) "-" else "+") + String.format("%02d", Math.abs(exp))
    }

    /** 유효숫자 digits 와 십진 지수 exp 로 고정소수 문자열 */
    private fun fixed(digits: String, exp: Int, forceFraction: Boolean): String {
        val sb = StringBuilder()
        if (exp < 0) {
            sb.append("0.")
            sb.append("0".repeat(-exp - 1))
            sb.append(digits)
        } else if (digits.length <= exp + 1) {
            sb.append(digits).append("0".repeat(exp + 1 - digits.length))
            if (forceFraction) {
                sb.append(".0")
            }
        } else {
            sb.append(digits, 0, exp + 1).append('.').append(digits.substring(exp + 1))
        }
        return sb.toString()
    }

    // ------------------------------------------------------------------ format(v, spec)

    /** 폭 · 정밀도 상한 (SEC-FCD-006: `{x:>999999999}` 로 1GB 문자열을 만드는 DoS 차단) */
    const val MAX_SPEC_NUMBER: Int = 1000

    private fun boundedSpecInt(digits: String, spec: String): Int {
        if (digits.length > 4 || Integer.parseInt(digits) > MAX_SPEC_NUMBER) {
            throw PyOps.PyValueError("Too many decimal digits in format string '" + spec + "' (max " +
                MAX_SPEC_NUMBER + ")")
        }
        return Integer.parseInt(digits)
    }

    /**
     * @throws PyOps.PyValueError 스펙이 값 타입과 맞지 않을 때(호출 측은 str(v) 로 대체 — format_message 동작)
     */
    @JvmStatic
    fun format(v: Any?, spec: String?): String {
        if (spec == null || spec.isEmpty()) {
            return str(v)
        }
        val m = SPEC.matcher(spec)
        if (!m.matches()) {
            throw PyOps.PyValueError("Invalid format specifier '$spec'")
        }
        val g1: String? = m.group(1)
        val g5: String? = m.group(5)
        val g6: String? = m.group(6)
        val g8: String? = m.group(8)
        val fill: String = g1 ?: (if (g5 != null) "0" else " ")
        var align: String? = m.group(2)
        val sign: String = m.group(3) ?: "-"
        val width = if (g6 != null) boundedSpecInt(g6, spec) else 0
        val grp: String? = m.group(7)
        val prec: Int? = if (g8 != null) boundedSpecInt(g8, spec) else null
        val type: String? = m.group(9)
        if (g5 != null && align == null) {
            align = "="
        }
        if (v is String) {
            if (type != null && type != "s") {
                throw PyOps.PyValueError("Unknown format code '$type' for object of type 'str'")
            }
            if (grp != null) {
                throw PyOps.PyValueError("Cannot specify ',' with 's'.")
            }
            val body = if (prec != null && v.length > prec) v.substring(0, prec) else v
            return pad(body, width, fill, align ?: "<", "")
        }
        if (v is Boolean && type == null && prec == null && grp == null) {
            return pad(if (v) "True" else "False", width, fill, align ?: "<", "")
        }
        if (!(v is Long || v is Double || v is Boolean)) {
            if (type == null && prec == null && grp == null) {
                return pad(str(v), width, fill, align ?: "<", "")
            }
            throw PyOps.PyValueError("unsupported format string passed to " + PyOps.typeName(v) + ".__format__")
        }
        val isInt = v is Long || v is Boolean
        val d: Double = PyOps.asDouble(v)
        val t: String = type ?: (if (isInt) "d" else (if (prec == null) "r" else "g~"))
        val negative: Boolean
        var body: String
        when (t) {
            "d", "n" -> {
                if (!isInt) {
                    throw PyOps.PyValueError("Unknown format code 'd' for object of type 'float'")
                }
                val l = PyOps.asLong(v)
                negative = l < 0
                body = group(java.lang.Long.toString(Math.abs(l)), grp)
            }
            "f", "F" -> {
                negative = d < 0 || (d == 0.0 && 1 / d < 0)
                body = special(d, t == "F")
                    ?: groupFixed(BigDecimal(Math.abs(d)).setScale(prec ?: 6, RoundingMode.HALF_EVEN)
                        .toPlainString(), grp)
            }
            "%" -> {
                val x = d * 100
                negative = x < 0 || (x == 0.0 && 1 / x < 0)
                body = special(x, false)
                    ?: groupFixed(BigDecimal(Math.abs(x)).setScale(prec ?: 6, RoundingMode.HALF_EVEN)
                        .toPlainString(), grp)
                body = "$body%"
            }
            "e", "E" -> {
                negative = d < 0 || (d == 0.0 && 1 / d < 0)
                val sp = special(d, t == "E")
                if (sp != null) {
                    body = sp
                } else {
                    body = sci(Math.abs(d), prec ?: 6, false)
                    if (t == "E") {
                        body = body.uppercase()
                    }
                }
            }
            "g", "G", "g~" -> {
                negative = d < 0 || (d == 0.0 && 1 / d < 0)
                val sp = special(d, t == "G")
                if (sp != null) {
                    body = sp
                } else {
                    val p = if (prec == null) 6 else (if (prec == 0) 1 else prec)
                    body = general(Math.abs(d), p, t == "g~")
                    if (t == "G") {
                        body = body.uppercase()
                    }
                    body = groupFixed(body, grp)
                }
            }
            "r" -> {   // 타입 없는 float(정밀도 없음) = repr
                negative = d < 0 || (d == 0.0 && 1 / d < 0)
                val r = floatRepr(Math.abs(d))
                body = groupFixed(r, grp)
            }
            else -> throw PyOps.PyValueError("Unknown format code '$t'")
        }
        val signStr: String = if (negative) {
            "-"
        } else if (sign == "+") {
            "+"
        } else if (sign == " ") {
            " "
        } else {
            ""
        }
        return pad(body, width, fill, align ?: ">", signStr)
    }

    private fun special(d: Double, upper: Boolean): String? {
        var s: String? = null
        if (java.lang.Double.isNaN(d)) {
            s = "nan"
        } else if (java.lang.Double.isInfinite(d)) {
            s = "inf"
        }
        return if (s == null) null else (if (upper) s.uppercase() else s)
    }

    private fun sci(x: Double, p: Int, strip: Boolean): String {
        if (x == 0.0) {
            val m = if (p > 0 && !strip) "0." + "0".repeat(p) else "0"
            return m + "e+00"
        }
        val bd = BigDecimal(x).round(MathContext(p + 1, RoundingMode.HALF_EVEN))
        val exp = bd.precision() - bd.scale() - 1
        var digits = bd.unscaledValue().toString()
        if (digits.length < p + 1) {
            digits = digits + "0".repeat(p + 1 - digits.length)
        }
        digits = digits.substring(0, p + 1)
        var frac = digits.substring(1)
        if (strip) {
            frac = TRAILING_ZEROS.matcher(frac).replaceAll("")
        }
        val mant = if (frac.isEmpty()) digits.substring(0, 1) else digits[0] + "." + frac
        return mant + "e" + (if (exp < 0) "-" else "+") + String.format("%02d", Math.abs(exp))
    }

    /** 'g' — 유효숫자 p 자리, -4 ≤ exp < p 이면 고정소수, 뒤 0 제거. noType=true 는 스펙 타입 생략(소수점 1자리 이상 유지) */
    private fun general(x: Double, p: Int, noType: Boolean): String {
        if (x == 0.0) {
            return if (noType) "0.0" else "0"
        }
        val bd = BigDecimal(x).round(MathContext(p, RoundingMode.HALF_EVEN))
        val exp = bd.precision() - bd.scale() - 1
        if (exp >= -4 && exp < p) {
            var s = bd.setScale(Math.max(0, p - 1 - exp), RoundingMode.HALF_EVEN).toPlainString()
            if (s.contains(".")) {
                s = TRAILING_ZEROS.matcher(s).replaceAll("")
                if (s.endsWith(".")) {
                    s = if (noType) s + "0" else s.substring(0, s.length - 1)
                }
            } else if (noType) {
                s = "$s.0"
            }
            return s
        }
        return sci(x, p - 1, true)
    }

    private fun group(intDigits: String, sep: String?): String {
        if (sep == null) {
            return intDigits
        }
        val sb = StringBuilder()
        val n = intDigits.length
        for (i in 0 until n) {
            if (i > 0 && (n - i) % 3 == 0) {
                sb.append(sep)
            }
            sb.append(intDigits[i])
        }
        return sb.toString()
    }

    private fun groupFixed(plain: String, sep: String?): String {
        if (sep == null) {
            return plain
        }
        var end = 0
        while (end < plain.length && Character.isDigit(plain[end])) {
            end++
        }
        return group(plain.substring(0, end), sep) + plain.substring(end)
    }

    private fun pad(body: String, width: Int, fill: String, align: String, sign: String): String {
        val len = sign.length + body.codePointCount(0, body.length)
        if (len >= width) {
            return sign + body
        }
        val f = fill.repeat(width - len)
        return when (align) {
            "<" -> sign + body + f
            "^" -> {
                val left = (width - len) / 2
                fill.repeat(left) + sign + body + fill.repeat(width - len - left)
            }
            "=" -> sign + f + body
            else -> f + sign + body
        }
    }
}
