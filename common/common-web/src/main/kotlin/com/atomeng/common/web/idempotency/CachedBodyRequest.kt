package com.atomeng.common.web.idempotency

import jakarta.servlet.ReadListener
import jakarta.servlet.ServletInputStream
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletRequestWrapper
import java.io.BufferedReader
import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets

/** 요청 본문을 미리 읽어(해시 계산) 컨트롤러가 다시 읽을 수 있게 하는 래퍼. */
internal class CachedBodyRequest @Throws(IOException::class) constructor(request: HttpServletRequest, maxBytes: Long) :
    HttpServletRequestWrapper(request) {

    private val body: ByteArray

    /** 본문이 상한을 넘을 때 */
    class TooLargeException(limit: Long) : IOException("request body exceeds $limit bytes")

    init {
        val declared = request.contentLengthLong
        if (declared > maxBytes) {
            throw TooLargeException(maxBytes)
        }
        val read = request.inputStream.readNBytes(minOf((Int.MAX_VALUE - 8).toLong(), maxBytes + 1).toInt())
        if (read.size > maxBytes) {
            throw TooLargeException(maxBytes) // Content-Length 없이(chunked) 보낸 큰 본문
        }
        this.body = read
    }

    fun body(): ByteArray = body

    override fun getInputStream(): ServletInputStream {
        val input = ByteArrayInputStream(body)
        return object : ServletInputStream() {
            override fun isFinished(): Boolean = input.available() == 0

            override fun isReady(): Boolean = true

            override fun setReadListener(listener: ReadListener) {
                throw UnsupportedOperationException()
            }

            override fun read(): Int = input.read()

            override fun read(b: ByteArray, off: Int, len: Int): Int = input.read(b, off, len)
        }
    }

    override fun getReader(): BufferedReader = BufferedReader(InputStreamReader(getInputStream(), StandardCharsets.UTF_8))
}
