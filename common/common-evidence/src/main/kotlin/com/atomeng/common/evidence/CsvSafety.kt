package com.atomeng.common.evidence

/**
 * CSV 수식 주입(CSV/formula injection) 방지 (묶음 L, 2026-12-03 — 드론 비행 로그 CSV 저장).
 * 칸의 첫 글자가 `=` `+` `-` `@` 탭 · CR 이면 스프레드시트가 수식으로 읽을 수 있다 → 그 칸 앞에 작은따옴표(`'`)를 넣어 글자로 만든다.
 * 숫자 칸(예: 위도 `-33.8`, `+1.5e3`)은 수식이 아니라 그대로 둔다. 따옴표로 묶인 칸은 여는 따옴표 바로 뒤에 넣는다.
 * 그 밖의 글자 · 줄바꿈 · 구분자는 바꾸지 않는다(구분자 = 쉼표 · 세미콜론 · 탭).
 */
object CsvSafety {

    /** 결과 — text = 무력화한 본문, cells = 바꾼 칸 수 */
    @JvmRecord
    data class Neutralized(val text: String, val cells: Int)

    private val NUMBER = Regex("^[+-]?(\\d+([.,]\\d*)?|[.,]\\d+)([eE][+-]?\\d+)?$")
    private const val TRIGGERS = "=+-@\t\r"

    @JvmStatic
    fun neutralize(text: String): Neutralized {
        val out = StringBuilder(text.length + 16)
        var cells = 0
        var i = 0
        val n = text.length
        while (i <= n) {
            // 칸 시작
            val quoted = i < n && text[i] == '"'
            if (quoted) {
                out.append('"')
                i++
                if (i < n && TRIGGERS.indexOf(text[i]) >= 0 && !numeric(quotedValue(text, i))) {
                    out.append('\'')
                    cells++
                }
                // 닫는 따옴표까지("" 는 이스케이프)
                while (i < n) {
                    val ch = text[i]
                    out.append(ch)
                    i++
                    if (ch == '"') {
                        if (i < n && text[i] == '"') {
                            out.append('"')
                            i++
                        } else {
                            break
                        }
                    }
                }
            }
            // 따옴표 밖 나머지(따옴표 없는 칸 전체 또는 닫는 따옴표 뒤 꼬리)
            val start = i
            while (i < n && !separator(text[i]) && text[i] != '\n' && !(text[i] == '\r' && i > start)) {
                i++
            }
            val raw = text.substring(start, i)
            if (!quoted && raw.isNotEmpty() && TRIGGERS.indexOf(raw[0]) >= 0 && !numeric(raw) && raw != "\r") {
                out.append('\'')
                cells++
            }
            out.append(raw)
            if (i >= n) {
                break
            }
            // 구분자 · 줄바꿈 한 글자를 그대로 옮기고 다음 칸으로
            out.append(text[i])
            i++
            if (i == n) {
                break
            }
        }
        return Neutralized(out.toString(), cells)
    }

    private fun separator(c: Char): Boolean = c == ',' || c == ';' || c == '\t'

    private fun numeric(v: String): Boolean = NUMBER.matches(v.trim())

    /** 따옴표 안 값(닫는 따옴표 앞까지, "" 는 하나로) — 숫자 판별용 */
    private fun quotedValue(text: String, from: Int): String {
        val b = StringBuilder()
        var i = from
        while (i < text.length) {
            val ch = text[i]
            if (ch == '"') {
                if (i + 1 < text.length && text[i + 1] == '"') {
                    b.append('"')
                    i += 2
                    continue
                }
                break
            }
            b.append(ch)
            i++
        }
        return b.toString()
    }
}
