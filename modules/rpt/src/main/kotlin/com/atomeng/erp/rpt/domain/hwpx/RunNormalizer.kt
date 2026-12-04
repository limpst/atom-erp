package com.atomeng.erp.rpt.domain.hwpx

import java.util.regex.Pattern
import org.w3c.dom.Document
import org.w3c.dom.Element
import org.w3c.dom.Node

/**
 * run 분할 정규화 (설계 06 B7.3, 06-IMPL Step 8 · TC-RPT-005).
 * 한글은 `{{facility.name}}` 같은 placeholder 를 서식 경계마다 여러 hp:run/hp:t 로 쪼개 저장할 수 있다.
 * 같은 문단(hp:p) 안에서 placeholder 범위에 걸친 hp:t 들을 첫 hp:t 하나로 모으고(첫 run 의 charPrIDRef 유지),
 * 비게 된 run(다른 자식이 없는 경우)은 지운다. 표 셀 안 문단(subList)도 대상이다.
 */
object RunNormalizer {

    @JvmField
    val PLACEHOLDER: Pattern = Pattern.compile("\\{\\{[#/]?[A-Za-z0-9_.:\\-\\s]+}}")

    /** @return 병합한 placeholder 수 */
    @JvmStatic
    fun normalize(doc: Document): Int {
        var merged = 0
        for (p in Owpml.all(doc, Owpml.HP, "p")) {
            merged += normalizeParagraph(p)
        }
        return merged
    }

    @JvmStatic
    internal fun normalizeParagraph(p: Element): Int {
        var merged = 0
        while (true) {
            val ts = ArrayList<Element>()
            for (run in Owpml.children(p, Owpml.HP, "run")) {
                ts.addAll(Owpml.children(run, Owpml.HP, "t"))
            }
            val all = StringBuilder()
            val spans = ArrayList<IntArray>()
            for (t in ts) {
                val s = all.length
                all.append(t.textContent)
                spans.add(intArrayOf(s, all.length))
            }
            val m = PLACEHOLDER.matcher(all)
            var changed = false
            while (m.find()) {
                val first = indexAt(spans, m.start())
                val last = indexAt(spans, m.end() - 1)
                if (first == last) {
                    continue
                }
                // first: 앞부분 + placeholder 전체 / 중간: 비움 / last: placeholder 뒤 나머지
                val firstText = ts[first].textContent
                val cut = m.start() - spans[first][0]
                ts[first].textContent = firstText.substring(0, cut) + m.group()
                for (i in first + 1 until last) {
                    ts[i].textContent = ""
                }
                val lastText = ts[last].textContent
                ts[last].textContent = lastText.substring(m.end() - spans[last][0])
                removeEmptyRuns(p)
                merged++
                changed = true
                break   // 인덱스가 바뀌었으니 처음부터 다시
            }
            if (!changed) {
                return merged
            }
        }
    }

    private fun indexAt(spans: List<IntArray>, pos: Int): Int {
        for (i in spans.indices) {
            if (pos >= spans[i][0] && pos < spans[i][1]) {
                return i
            }
        }
        return spans.size - 1
    }

    private fun removeEmptyRuns(p: Element) {
        for (run in Owpml.children(p, Owpml.HP, "run")) {
            var onlyEmptyText = true
            var c: Node? = run.firstChild
            while (c != null) {
                if (c is Element) {
                    val emptyT = Owpml.HP == c.namespaceURI && "t" == c.localName && c.textContent.isEmpty()
                    if (!emptyT) {
                        onlyEmptyText = false
                        break
                    }
                }
                c = c.nextSibling
            }
            if (onlyEmptyText) {
                p.removeChild(run)
            } else {
                for (t in Owpml.children(run, Owpml.HP, "t")) {
                    if (t.textContent.isEmpty() && Owpml.children(run, Owpml.HP, "t").size > 1) {
                        run.removeChild(t)
                    }
                }
            }
        }
    }
}
