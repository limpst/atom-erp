package com.atomeng.common.events

import java.util.UUID

/**
 * 도메인 이벤트 (설계 10.1). 이벤트 객체 자체(레코드 컴포넌트)가 payload 로 직렬화된다.
 * 이름 규칙: {mod}.{aggregate}.{과거형 동사} — 예 core.project.created, fld.defect.recorded
 */
interface DomainEvent {

    fun eventType(): String

    fun eventVersion(): Int = 1

    fun aggregateType(): String

    /** Java 판과 같이 null 을 허용한다(null 이면 outbox INSERT 의 NOT NULL 제약이 막는다). 구현은 non-null `UUID` 로 좁혀도 된다. */
    fun aggregateId(): UUID?
}
