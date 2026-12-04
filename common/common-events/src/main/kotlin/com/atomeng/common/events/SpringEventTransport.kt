package com.atomeng.common.events

import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Method
import org.springframework.aop.framework.autoproxy.AutoProxyUtils
import org.springframework.aop.scope.ScopedProxyUtils
import org.springframework.aop.support.AopUtils
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory
import org.springframework.context.ApplicationEventPublisher
import org.springframework.context.PayloadApplicationEvent
import org.springframework.context.event.EventListener
import org.springframework.context.expression.MethodBasedEvaluationContext
import org.springframework.core.DefaultParameterNameDiscoverer
import org.springframework.core.MethodIntrospector
import org.springframework.core.annotation.AnnotatedElementUtils
import org.springframework.core.annotation.AnnotationAwareOrderComparator
import org.springframework.core.annotation.Order
import org.springframework.expression.Expression
import org.springframework.expression.spel.standard.SpelExpressionParser
import org.springframework.util.ReflectionUtils
import org.springframework.util.StringUtils

/**
 * 1단계 전송: 같은 JVM 의 `@EventListener` 에 동기 전달.
 *
 * 보안 검토 CMN-14: 빈 팩토리를 받으면 [SubscriberTransport] — `EventEnvelope` 하나를 받는
 * `@EventListener` 메서드를 구독자로 찾아(조건 `condition` SpEL 은 Spring 과 같은 규칙으로 평가)
 * Relay 가 구독자마다 따로(별도 트랜잭션으로) 부르게 한다. 구독자 id = `@IdempotentListener.consumer`
 * (없으면 `빈이름#메서드`). 빈 팩토리 없이 만들면 예전처럼 [send] 로 전체 구독자에 한 번에 전달.
 */
open class SpringEventTransport(
    private val publisher: ApplicationEventPublisher,
    private val beans: ConfigurableListableBeanFactory?,
) : SubscriberTransport {

    @Volatile
    private var subscribers: List<MethodSubscriber>? = null

    constructor(publisher: ApplicationEventPublisher) : this(publisher, null)

    /** 구독자 단위 전달 가능 여부(빈 팩토리가 있을 때) */
    open fun perSubscriber(): Boolean = beans != null

    override fun send(envelope: EventEnvelope) {
        publisher.publishEvent(envelope)
    }

    override fun subscribersFor(envelope: EventEnvelope): List<SubscriberTransport.Subscriber> {
        val out = ArrayList<SubscriberTransport.Subscriber>()
        val event = PayloadApplicationEvent(this, envelope)
        for (s in discover()) {
            val match: Boolean
            try {
                match = s.matches(event, envelope)
            } catch (conditionError: RuntimeException) {
                // 조건 평가 오류는 그 구독자 실패로 기록(재시도 · DLQ) — outbox 전체를 멈추지 않는다
                out.add(object : SubscriberTransport.Subscriber {
                    override fun id(): String = s.id()

                    override fun deliver(envelope: EventEnvelope) {
                        throw conditionError
                    }
                })
                continue
            }
            if (match) {
                out.add(s)
            }
        }
        return out
    }

    private fun discover(): List<MethodSubscriber> {
        var s = subscribers
        if (s == null) {
            synchronized(this) {
                s = subscribers
                if (s == null) {
                    s = scan()
                    subscribers = s
                }
            }
        }
        return s!!
    }

    private fun scan(): List<MethodSubscriber> {
        val beans = this.beans!!
        val found = ArrayList<MethodSubscriber>()
        for (name in beans.getBeanNamesForType(Any::class.java, false, false)) {
            if (ScopedProxyUtils.isScopedTarget(name)) {
                continue
            }
            val type: Class<*>? = try {
                AutoProxyUtils.determineTargetClass(beans, name)
            } catch (e: RuntimeException) {
                continue
            }
            if (type == null || !AnnotationUtilsHolder.isCandidate(type)) {
                continue
            }
            val methods: Map<Method, EventListener> = try {
                MethodIntrospector.selectMethods(
                    type,
                    MethodIntrospector.MetadataLookup<EventListener> { m ->
                        AnnotatedElementUtils.findMergedAnnotation(m, EventListener::class.java)
                    },
                )
            } catch (unresolvable: Throwable) {
                continue
            }
            methods.forEach { (m, ann) ->
                if (m.parameterCount == 1 && m.parameterTypes[0] == EventEnvelope::class.java) {
                    val il = AnnotatedElementUtils.findMergedAnnotation(m, IdempotentListener::class.java)
                    val id = il?.consumer ?: (name + "#" + m.name)
                    found.add(MethodSubscriber(id, name, m, ann.condition))
                }
            }
        }
        found.sortWith { a, b -> AnnotationAwareOrderComparator.INSTANCE.compare(a.order(), b.order()) }
        return java.util.List.copyOf(found)
    }

    /** 이름 공간 정리용 — 스프링 내부 · JDK 타입은 건너뛴다 */
    private object AnnotationUtilsHolder {
        fun isCandidate(type: Class<*>): Boolean {
            val n = type.name
            return !n.startsWith("java.") && !n.startsWith("org.springframework.")
        }
    }

    private inner class MethodSubscriber(
        private val id: String,
        private val beanName: String,
        private val method: Method,
        condition: String?,
    ) : SubscriberTransport.Subscriber {
        private val condition: Expression? = if (StringUtils.hasText(condition)) SPEL.parseExpression(condition!!) else null

        @Volatile
        private var invocable: Method? = null

        fun order(): Int {
            val o = AnnotatedElementUtils.findMergedAnnotation(method, Order::class.java)
            return o?.value ?: Int.MAX_VALUE
        }

        override fun id(): String = id

        fun matches(event: PayloadApplicationEvent<EventEnvelope>, env: EventEnvelope): Boolean {
            val condition = this.condition ?: return true
            // Spring EventExpressionRootObject 와 같은 모양(#root.event · #root.args · #파라미터이름)
            val ctx = MethodBasedEvaluationContext(Root(event, arrayOf(env)), method, arrayOf<Any?>(env), NAMES)
            val v: Any? = condition.getValue(ctx)
            return v == true || "true".equals(v.toString(), ignoreCase = true)
        }

        override fun deliver(envelope: EventEnvelope) {
            val bean = beans!!.getBean(beanName)
            var m = invocable
            if (m == null) {
                m = AopUtils.selectInvocableMethod(method, bean.javaClass)
                ReflectionUtils.makeAccessible(m)
                invocable = m
            }
            try {
                m.invoke(bean, envelope)
            } catch (e: InvocationTargetException) {
                val t = e.targetException
                if (t is Exception) {
                    throw t
                }
                throw t as Error
            }
        }

        override fun toString(): String = id
    }

    /** SpEL 루트 — Spring 의 EventExpressionRootObject(event, args) 와 같은 속성 */
    @JvmRecord
    data class Root(val event: Any?, val args: Array<Any?>)

    private companion object {
        val SPEL = SpelExpressionParser()
        val NAMES = DefaultParameterNameDiscoverer()
    }
}
