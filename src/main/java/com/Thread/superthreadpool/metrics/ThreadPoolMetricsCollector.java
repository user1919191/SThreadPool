package com.Thread.superthreadpool.metrics;

import com.Thread.superthreadpool.DynamicThreadPoolManager;
import com.Thread.superthreadpool.EnhancedThreadPool;
import com.Thread.superthreadpool.ThreadPoolRegistry;
import com.Thread.superthreadpool.WorkStealingThreadPool;
import io.micrometer.core.instrument.FunctionCounter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Tags;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.ToDoubleFunction;

/**
 * 线程池 Prometheus 指标采集器
 *
 * 职责：
 *  - 将 EnhancedThreadPool / WorkStealingThreadPool 的运行数据注册到 Micrometer
 *  - 定时扫描 ThreadPoolRegistry，对新增线程池自动注册指标
 *  - 提供手动注册 WorkStealingThreadPool 的入口
 *
 * 访问指标：GET /actuator/prometheus
 */
@Slf4j
@Component
public class ThreadPoolMetricsCollector {

    // ── 指标名常量 ──────────────────────────────────────────────────────────────
    private static final String P               = "thread_pool";
    private static final String M_CORE_SIZE     = P + "_core_size";
    private static final String M_MAX_SIZE      = P + "_max_size";
    private static final String M_ACTIVE_COUNT  = P + "_active_count";
    private static final String M_QUEUE_SIZE    = P + "_queue_size";
    private static final String M_QUEUE_PCT     = P + "_queue_usage_percent";
    private static final String M_LOAD_PCT      = P + "_pool_load_percent";
    private static final String M_IS_SHUTDOWN   = P + "_is_shutdown";
    private static final String M_QUEUE_EXPAND  = P + "_queue_expand_count";
    private static final String M_QUEUE_REDUCE  = P + "_queue_reduce_count";
    private static final String M_REACH_MAX     = P + "_reach_max_core_count";
    private static final String M_REACH_THRESH  = P + "_reach_queue_threshold_count";
    private static final String M_TASKS         = P + "_tasks_total";
    private static final String M_COMPLETED     = P + "_completed_tasks_total";
    private static final String M_REJECTED      = P + "_rejected_tasks_total";

    private static final String WS              = "work_stealing_pool";
    private static final String WS_PARALLELISM  = WS + "_parallelism";
    private static final String WS_STEAL_RATE   = WS + "_steal_rate_percent";
    private static final String WS_IS_SHUTDOWN  = WS + "_is_shutdown";
    private static final String WS_TASKS        = WS + "_tasks_total";
    private static final String WS_COMPLETED    = WS + "_completed_tasks_total";
    private static final String WS_STOLEN       = WS + "_stolen_tasks_total";

    // ── 标签名常量 ──────────────────────────────────────────────────────────────
    private static final String TAG_POOL_NAME = "pool_name";
    private static final String TAG_POOL_TYPE = "pool_type";
    private static final String TAG_APP       = "app";
    private static final String APP_VALUE     = "super-thread-pool";

    // ── 依赖 ────────────────────────────────────────────────────────────────────
    private final MeterRegistry meterRegistry;
    private final DynamicThreadPoolManager poolManager;

    // ── 已注册集合，防止重复注册 ─────────────────────────────────────────────────
    private final Set<String> registeredEnhancedPools      = ConcurrentHashMap.newKeySet();
    private final Set<String> registeredWorkStealingPools  = ConcurrentHashMap.newKeySet();

    public ThreadPoolMetricsCollector(MeterRegistry meterRegistry,
                                      DynamicThreadPoolManager poolManager) {
        this.meterRegistry = meterRegistry;
        this.poolManager   = poolManager;
    }

    // ────────────────────────────────────────────────────────────────────────────
    // 初始化：注册启动时已知的线程池
    // ────────────────────────────────────────────────────────────────────────────
    @PostConstruct
    public void init() {
        registerEnhancedPool("dynamic-main", poolManager.getThreadPool());
        scanAndRegisterRegistryPools();
        log.info("ThreadPoolMetricsCollector initialized. Registered pools: {}", registeredEnhancedPools);
    }

    // ────────────────────────────────────────────────────────────────────────────
    // 定时扫描 ThreadPoolRegistry，感知动态新增的线程池
    // ────────────────────────────────────────────────────────────────────────────
    @Scheduled(fixedDelayString = "${metrics.pool.scan-interval-ms:15000}")
    public void scanAndRegisterRegistryPools() {
        ThreadPoolRegistry registry = ThreadPoolRegistry.getInstance();
        for (String name : registry.getAllPoolNames()) {
            if (!registeredEnhancedPools.contains(name)) {
                try {
                    registerEnhancedPool(name, registry.get(name));
                    log.info("Auto-registered new pool metrics from registry: {}", name);
                } catch (Exception e) {
                    log.warn("Failed to register metrics for pool '{}': {}", name, e.getMessage());
                }
            }
        }
    }

    // ────────────────────────────────────────────────────────────────────────────
    // 注册单个 EnhancedThreadPool 的全部指标
    // ────────────────────────────────────────────────────────────────────────────
    public void registerEnhancedPool(String poolName, EnhancedThreadPool pool) {
        if (!registeredEnhancedPools.add(poolName)) {
            return;
        }

        Tags tags = Tags.of(TAG_POOL_NAME, poolName, TAG_POOL_TYPE, "enhanced", TAG_APP, APP_VALUE);

        // Gauge — 瞬时值，每次 scrape 重新调用 supplier
        gauge(M_CORE_SIZE,    "Core thread pool size",                   tags, pool, p -> p.getCorePoolSize());
        gauge(M_MAX_SIZE,     "Maximum thread pool size",                tags, pool, p -> p.getMaximumPoolSize());
        gauge(M_ACTIVE_COUNT, "Active worker thread count",              tags, pool, p -> p.getActiveCount());
        gauge(M_QUEUE_SIZE,   "Current queue task count",                tags, pool, p -> p.getQueueSize());
        gauge(M_QUEUE_PCT,    "Queue usage percent (0-100)",             tags, pool, p -> p.getQueueUsagePercent());
        gauge(M_LOAD_PCT,     "Pool load percent (0-100)",               tags, pool, p -> p.getPoolLoadPercent());
        gauge(M_IS_SHUTDOWN,  "1 if pool is shutdown, 0 if running",     tags, pool, p -> p.isShutdown() ? 1.0 : 0.0);
        gauge(M_QUEUE_EXPAND, "Queue expand event count",                tags, pool, p -> p.getMonitorData().getQueueExpandCount());
        gauge(M_QUEUE_REDUCE, "Queue reduce event count",                tags, pool, p -> p.getMonitorData().getQueueReduceCount());
        gauge(M_REACH_MAX,    "Times reached max core pool size",        tags, pool, p -> p.getMonitorData().getReachMaxCorePoolSizeCount());
        gauge(M_REACH_THRESH, "Times queue reached threshold",           tags, pool, p -> p.getMonitorData().getReachQueueThresholdCount());

        // FunctionCounter — 单调递增，支持 Prometheus rate() / increase()
        FunctionCounter.builder(M_TASKS, pool, p -> (double) p.getTaskCount())
                .description("Total submitted tasks").tags(tags).register(meterRegistry);
        FunctionCounter.builder(M_COMPLETED, pool, p -> (double) p.getCompletedTaskCount())
                .description("Total completed tasks").tags(tags).register(meterRegistry);
        FunctionCounter.builder(M_REJECTED, pool, p -> (double) p.getRejectedTaskCount())
                .description("Total rejected tasks").tags(tags).register(meterRegistry);

        log.debug("Registered EnhancedThreadPool metrics: pool_name={}", poolName);
    }

    // ────────────────────────────────────────────────────────────────────────────
    // 手动注册 WorkStealingThreadPool
    // 在业务代码创建实例后调用：metricsCollector.registerWorkStealingPool("my-pool", pool)
    // ────────────────────────────────────────────────────────────────────────────
    public void registerWorkStealingPool(String poolName, WorkStealingThreadPool pool) {
        if (!registeredWorkStealingPools.add(poolName)) {
            return;
        }

        Tags tags = Tags.of(TAG_POOL_NAME, poolName, TAG_POOL_TYPE, "work_stealing", TAG_APP, APP_VALUE);

        gauge(WS_PARALLELISM, "Parallelism level",         tags, pool, p -> p.getParallelism());
        gauge(WS_STEAL_RATE,  "Task steal rate percent",   tags, pool, p -> p.getStealRate());
        gauge(WS_IS_SHUTDOWN, "1 if shutdown, 0 if running", tags, pool, p -> p.isShutdown() ? 1.0 : 0.0);

        FunctionCounter.builder(WS_TASKS, pool, p -> (double) p.getTaskCount())
                .description("Total submitted tasks").tags(tags).register(meterRegistry);
        FunctionCounter.builder(WS_COMPLETED, pool, p -> (double) p.getCompletedTaskCount())
                .description("Total completed tasks").tags(tags).register(meterRegistry);
        FunctionCounter.builder(WS_STOLEN, pool, p -> (double) p.getStolenTaskCount())
                .description("Total stolen tasks").tags(tags).register(meterRegistry);

        log.info("Registered WorkStealingThreadPool metrics: pool_name={}", poolName);
    }

    // ────────────────────────────────────────────────────────────────────────────
    // 注销指标（线程池关闭时可调用，清理 Prometheus 中的失效数据）
    // ────────────────────────────────────────────────────────────────────────────
    public void unregisterPool(String poolName) {
        meterRegistry.getMeters().stream()
                .filter(m -> poolName.equals(m.getId().getTag(TAG_POOL_NAME)))
                .forEach(meterRegistry::remove);
        registeredEnhancedPools.remove(poolName);
        registeredWorkStealingPools.remove(poolName);
        log.info("Unregistered metrics for pool: {}", poolName);
    }

    // ────────────────────────────────────────────────────────────────────────────
    // 查询当前已注册的线程池名称（调试/管理用）
    // ────────────────────────────────────────────────────────────────────────────
    public Set<String> getRegisteredEnhancedPools() {
        return Set.copyOf(registeredEnhancedPools);
    }

    public Set<String> getRegisteredWorkStealingPools() {
        return Set.copyOf(registeredWorkStealingPools);
    }

    // ────────────────────────────────────────────────────────────────────────────
    // 工具方法：封装 Gauge.builder 调用
    // ────────────────────────────────────────────────────────────────────────────
    private <T> void gauge(String name, String description, Tags tags,
                           T obj, ToDoubleFunction<T> valueFunction) {
        Gauge.builder(name, obj, valueFunction)
                .description(description)
                .tags(tags)
                .register(meterRegistry);
    }
}
