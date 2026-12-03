package com.atomeng.common.testing

import com.sun.management.GarbageCollectionNotificationInfo
import java.lang.management.ManagementFactory
import java.lang.management.MemoryType
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.time.Duration
import java.time.Instant
import java.util.concurrent.atomic.AtomicLong
import javax.management.Notification
import javax.management.NotificationEmitter
import javax.management.NotificationListener
import javax.management.openmbean.CompositeData
import org.junit.platform.launcher.TestExecutionListener
import org.junit.platform.launcher.TestPlan

/**
 * 시험 JVM 의 최대 힙 사용량을 잰다(묶음 U, 2026-12-03). GC 로그 · heap dump 없이 JMX 값만 쓴다.
 *
 * JUnit Platform 이 ServiceLoader(`META-INF/services/org.junit.platform.launcher.TestExecutionListener`)로 부른다.
 * common-testing 을 시험 의존으로 쓰는 모든 모듈(erp-server · 업무 모듈 13개)에서 켜진다. 시험 동작은 바꾸지 않는다.
 *
 * 세 값을 남긴다.
 *  - `peakAfterGc`: GC 직후 힙 사용량의 최댓값. 살아 있던 객체(live set) 최댓값의 근사(young GC 뒤에는 old 영역의 쓰레기가
 *    남아 있을 수 있어 실제보다 조금 크다). 힙 상한을 정할 때 이 값을 본다.
 *  - `peakSampled`: 100 ms 마다 읽은 힙 사용량(쓰레기 포함)의 최댓값.
 *  - `peakPoolSum`: 힙 pool 별 peak 의 합. pool 마다 peak 시각이 달라 실제보다 크다(위 한계).
 *
 * 결과 파일: `<atom.test.heapReport.dir, 기본 build/test-heap>/heap-peak-<pid>.properties` (시험 작업 디렉터리 = 모듈 폴더).
 * `atom.test.heapReport=false` 이면 아무것도 하지 않는다.
 */
class HeapPeakListener : TestExecutionListener {

    private val peakSampled = AtomicLong()
    private val peakAfterGc = AtomicLong()
    private val gcCount = AtomicLong()
    private val subscriptions = mutableListOf<Pair<NotificationEmitter, NotificationListener>>()
    private var sampler: Thread? = null
    private var started: Instant = Instant.now()
    private var tests = 0L

    override fun testPlanExecutionStarted(testPlan: TestPlan) {
        if (!enabled()) return
        started = Instant.now()
        tests = testPlan.countTestIdentifiers { it.isTest }
        val memory = ManagementFactory.getMemoryMXBean()
        sampler = Thread({
            while (!Thread.currentThread().isInterrupted) {
                peakSampled.accumulateAndGet(memory.heapMemoryUsage.used, ::maxOf)
                try {
                    Thread.sleep(SAMPLE_MILLIS)
                } catch (e: InterruptedException) {
                    Thread.currentThread().interrupt()
                }
            }
        }, "heap-peak-sampler").apply {
            isDaemon = true
            start()
        }
        for (gc in ManagementFactory.getGarbageCollectorMXBeans()) {
            val emitter = gc as? NotificationEmitter ?: continue
            val listener = NotificationListener { n: Notification, _: Any? ->
                if (n.type == GarbageCollectionNotificationInfo.GARBAGE_COLLECTION_NOTIFICATION) {
                    val info = GarbageCollectionNotificationInfo.from(n.userData as CompositeData)
                    val heapPools = heapPoolNames()
                    val after = info.gcInfo.memoryUsageAfterGc.filterKeys { it in heapPools }.values.sumOf { it.used }
                    peakAfterGc.accumulateAndGet(after, ::maxOf)
                    gcCount.incrementAndGet()
                }
            }
            emitter.addNotificationListener(listener, null, null)
            subscriptions += emitter to listener
        }
    }

    override fun testPlanExecutionFinished(testPlan: TestPlan) {
        if (!enabled()) return
        sampler?.interrupt()
        subscriptions.forEach { (emitter, listener) -> runCatching { emitter.removeNotificationListener(listener) } }
        if (tests == 0L) return   // --tests 필터에 걸린 시험이 없는 JVM 은 남기지 않는다
        val memory = ManagementFactory.getMemoryMXBean()
        peakSampled.accumulateAndGet(memory.heapMemoryUsage.used, ::maxOf)
        val pools = ManagementFactory.getMemoryPoolMXBeans().filter { it.type == MemoryType.HEAP }
        val pid = ProcessHandle.current().pid()
        val text = buildString {
            append("# 시험 JVM 힙 peak (HeapPeakListener, common-testing)\n")
            append("tests=").append(tests).append('\n')
            append("durationSeconds=").append(Duration.between(started, Instant.now()).toSeconds()).append('\n')
            append("maxHeapMb=").append(mb(memory.heapMemoryUsage.max)).append('\n')
            append("peakAfterGcMb=").append(mb(peakAfterGc.get())).append('\n')
            append("peakSampledMb=").append(mb(peakSampled.get())).append('\n')
            append("peakPoolSumMb=").append(mb(pools.sumOf { it.peakUsage.used })).append('\n')
            append("peakCommittedMb=").append(mb(pools.sumOf { it.peakUsage.committed })).append('\n')
            append("gcCount=").append(gcCount.get()).append('\n')
            for (p in pools) {
                append("pool.").append(p.name.replace(' ', '_')).append(".peakMb=").append(mb(p.peakUsage.used)).append('\n')
            }
        }
        runCatching {
            val dir = Path.of(System.getProperty(DIR_PROPERTY) ?: "build/test-heap")
            Files.createDirectories(dir)
            Files.writeString(dir.resolve("heap-peak-$pid.properties"), text, StandardCharsets.UTF_8)
        }
    }

    private companion object {
        const val DIR_PROPERTY = "atom.test.heapReport.dir"
        const val SAMPLE_MILLIS = 100L

        fun enabled(): Boolean = System.getProperty("atom.test.heapReport") != "false"

        fun heapPoolNames(): Set<String> =
            ManagementFactory.getMemoryPoolMXBeans().filter { it.type == MemoryType.HEAP }.map { it.name }.toSet()

        fun mb(bytes: Long): Long = bytes / (1024 * 1024)
    }
}
