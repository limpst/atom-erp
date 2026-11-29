package com.atomeng.erp.rpt.domain.hwpx

import com.atomeng.common.core.error.DomainException
import com.atomeng.erp.rpt.domain.RptCodes
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory
import javax.xml.transform.OutputKeys
import javax.xml.transform.TransformerFactory
import javax.xml.transform.dom.DOMSource
import javax.xml.transform.stream.StreamResult
import org.w3c.dom.Document
import org.w3c.dom.Element
import org.w3c.dom.Node

/** OWPML 네임스페이스 상수 + 안전한 DOM 파서(DTD · 외부 엔터티 금지) · 직렬화 · 탐색 도우미 */
object Owpml {

    const val HP = "http://www.hancom.co.kr/hwpml/2011/paragraph"
    const val HS = "http://www.hancom.co.kr/hwpml/2011/section"
    const val HH = "http://www.hancom.co.kr/hwpml/2011/head"
    const val HC = "http://www.hancom.co.kr/hwpml/2011/core"
    const val OPF = "http://www.idpf.org/2007/opf/"
    const val OCF = "urn:oasis:names:tc:opendocument:xmlns:container"

    @JvmStatic
    fun parse(xml: ByteArray?, name: String?): Document {
        try {
            val f = DocumentBuilderFactory.newInstance()
            f.isNamespaceAware = true
            f.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true)
            f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
            f.isXIncludeAware = false
            f.isExpandEntityReferences = false
            val b = f.newDocumentBuilder()
            b.setErrorHandler(null)
            return b.parse(ByteArrayInputStream(xml))
        } catch (e: Exception) {
            throw DomainException(RptCodes.HWPX_INVALID, "XML 형식 오류(" + name + "): " + e.message)
        }
    }

    @JvmStatic
    fun serialize(doc: Document): ByteArray {
        try {
            val tf = TransformerFactory.newInstance()
            tf.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "")
            tf.setAttribute(XMLConstants.ACCESS_EXTERNAL_STYLESHEET, "")
            val t = tf.newTransformer()
            t.setOutputProperty(OutputKeys.ENCODING, "UTF-8")
            t.setOutputProperty(OutputKeys.INDENT, "no")
            doc.xmlStandalone = true
            val out = ByteArrayOutputStream()
            t.transform(DOMSource(doc), StreamResult(out))
            return out.toByteArray()
        } catch (e: Exception) {
            throw IllegalStateException("XML 직렬화 실패", e)
        }
    }

    /** 문서 순서대로 ns:local 요소 전부 */
    @JvmStatic
    fun all(root: Node, ns: String, local: String): List<Element> {
        val nl = if (root is Document) root.getElementsByTagNameNS(ns, local)
        else (root as Element).getElementsByTagNameNS(ns, local)
        val out = ArrayList<Element>(nl.length)
        for (i in 0 until nl.length) {
            out.add(nl.item(i) as Element)
        }
        return out
    }

    /** 직계 자식 ns:local 요소 */
    @JvmStatic
    fun children(parent: Element, ns: String, local: String): List<Element> {
        val out = ArrayList<Element>()
        var c: Node? = parent.firstChild
        while (c != null) {
            if (c is Element && ns == c.namespaceURI && local == c.localName) {
                out.add(c)
            }
            c = c.nextSibling
        }
        return out
    }

    /** 문단(hp:p) 직계 run 의 hp:t 텍스트를 이어 붙인 값 */
    @JvmStatic
    fun paragraphText(p: Element): String {
        val sb = StringBuilder()
        for (run in children(p, HP, "run")) {
            for (t in children(run, HP, "t")) {
                sb.append(t.textContent)
            }
        }
        return sb.toString()
    }
}
