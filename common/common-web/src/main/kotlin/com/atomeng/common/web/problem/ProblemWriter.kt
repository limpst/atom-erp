package com.atomeng.common.web.problem

import com.fasterxml.jackson.databind.ObjectMapper
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import java.io.IOException
import java.nio.charset.StandardCharsets
import org.springframework.http.MediaType

/** 서블릿 필터·보안 진입점처럼 MVC 밖에서 problem+json 을 쓰는 도우미. */
open class ProblemWriter(private val factory: ProblemFactory, private val objectMapper: ObjectMapper) {

    @Throws(IOException::class)
    open fun write(req: HttpServletRequest, res: HttpServletResponse, code: String, detail: String?) {
        val pd = factory.create(code, detail, req.requestURI, req.locale)
        res.status = pd.status
        res.characterEncoding = StandardCharsets.UTF_8.name()
        res.contentType = MediaType.APPLICATION_PROBLEM_JSON_VALUE
        objectMapper.writeValue(res.outputStream, pd)
    }
}
