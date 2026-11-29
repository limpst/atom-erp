package com.atomeng.erp.fixture.allowed.fld

import com.atomeng.erp.fixture.allowed.rpt.api.ReportApi

/** 양성 픽스처: fld 는 rpt::api 만 사용 */
class SurveyService(private val reports: ReportApi) {

    fun title(no: String): String = reports.titleOf(no)
}
