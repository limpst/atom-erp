package com.atomeng.common.web.http

import org.springframework.data.domain.Page

/** 목록 공통 응답 (설계 9.1 페이징). */
@JvmRecord
data class PageResponse<T>(val content: List<T>, val page: Int, val size: Int, val totalElements: Long, val totalPages: Int) {

    companion object {
        @JvmStatic
        fun <T> of(p: Page<T>): PageResponse<T> =
            PageResponse(p.content, p.number, p.size, p.totalElements, p.totalPages)
    }
}
