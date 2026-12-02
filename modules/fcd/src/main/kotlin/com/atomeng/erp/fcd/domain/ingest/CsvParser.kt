package com.atomeng.erp.fcd.domain.ingest

/**
 * RFC 4180 계열 CSV 파서 — Python csv.reader(excel 방언, strict=False)와 같은 동작:
 * 따옴표 필드 · "" 이스케이프 · 따옴표 안 줄바꿈 · \r\n/\n/\r 행 끝 · 빈 줄은 빈 행.
 */
class CsvParser private constructor() {

    companion object {
        @JvmStatic
        fun parse(text: String, delim: Char): List<List<String>> {
            val rows: MutableList<List<String>> = mutableListOf()
            var row: MutableList<String> = mutableListOf()
            val f = StringBuilder()
            val n = text.length
            var i = 0
            var inQuotes = false
            var fieldStart = true
            var rowHasContent = false
            while (i < n) {
                val c = text[i]
                if (inQuotes) {
                    if (c == '"') {
                        if (i + 1 < n && text[i + 1] == '"') {
                            f.append('"')
                            i += 2
                            continue
                        }
                        inQuotes = false
                        i++
                        continue
                    }
                    f.append(c)
                    i++
                    continue
                }
                if (c == '"' && fieldStart) {
                    inQuotes = true
                    fieldStart = false
                    rowHasContent = true
                    i++
                    continue
                }
                if (c == delim) {
                    row.add(f.toString())
                    f.setLength(0)
                    fieldStart = true
                    rowHasContent = true
                    i++
                    continue
                }
                if (c == '\r' || c == '\n') {
                    if (rowHasContent || f.isNotEmpty()) {
                        row.add(f.toString())
                    }
                    rows.add(row)
                    row = mutableListOf()
                    f.setLength(0)
                    fieldStart = true
                    rowHasContent = false
                    if (c == '\r' && i + 1 < n && text[i + 1] == '\n') {
                        i++
                    }
                    i++
                    continue
                }
                f.append(c)
                fieldStart = false
                rowHasContent = true
                i++
            }
            if (rowHasContent || f.isNotEmpty()) {
                row.add(f.toString())
                rows.add(row)
            }
            return rows
        }
    }
}
