package com.atomeng.erp.fcd.adapter.out.aip

import com.atomeng.erp.fcd.application.port.FraudServicePort
import com.atomeng.erp.fcd.application.port.FraudServicePort.L3Result
import com.atomeng.erp.fcd.application.port.FraudServicePort.TxnRef
import java.util.UUID

/** 기본(스텁) 어댑터 — 맥락 없음 · L3 DISABLED. Python 서비스 미연결 환경 · 테스트용 */
open class StubFraudServiceAdapter : FraudServicePort {

    override fun context(txns: List<TxnRef>): Map<UUID, Map<String, Any?>> = hashMapOf()

    override fun anomaly(txns: List<TxnRef>, txFeatures: Map<UUID, Map<String, Any?>>?): Map<UUID, L3Result> {
        val out = hashMapOf<UUID, L3Result>()
        txns.forEach { t -> out[t.txnId!!] = L3Result.DISABLED }
        return out
    }
}
