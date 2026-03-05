package com.Thread.superthreadpool;

import com.Thread.superthreadpool.config.ApolloConfigListener;
import com.Thread.superthreadpool.config.ThreadPoolConfig;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * 动态线程池管理器 - 负载监控和自动调整
 */
@Slf4j
@Component
public class DynamicThreadPoolManager {

    private final ThreadPoolConfig config;
    private final ApolloConfigListener apolloListener;
    private EnhancedThreadPool threadPool;
    private ScheduledExecutorService scheduler;

    public DynamicThreadPoolManager(ThreadPoolConfig config, ApolloConfigListener apolloListener) {
        this.config = config;
        this.apolloListener = apolloListener;
    }

    @PostConstruct
    public void init() {
        // 初始化线程池
        threadPool = new EnhancedThreadPool(
            config.getCorePoolSize(),
            config.getMaximumPoolSize(),
            config.getKeepAliveTime(),
            TimeUnit.valueOf(config.getTimeUnit()),
            config.getQueueCapacity()
        );

        // 预热核心线程
        if (config.isEnablePreheat()) {
            threadPool.prestartAllCoreThreads();
            log.info("Core threads preheated");
        }

        // 绑定Apollo监听器
        apolloListener.bindThreadPool(threadPool);

        // 启动动态调整任务
        if (config.isEnableDynamicAdjust()) {
            startDynamicAdjustment();
        }

        log.info("DynamicThreadPoolManager initialized");
    }

    /**
     * 启动动态调整任务
     */
    private void startDynamicAdjustment() {
        scheduler = Executors.newScheduledThreadPool(1);
        scheduler.scheduleAtFixedRate(() -> {
            try {
                adjustThreadPool();
            } catch (Exception e) {
                log.error("Failed to adjust thread pool", e);
            }
        }, config.getAdjustInterval(), config.getAdjustInterval(), TimeUnit.SECONDS);

        log.info("Dynamic adjustment started, interval: {}s", config.getAdjustInterval());
    }

    /**
     * 根据负载自动调整线程池
     */
    private void adjustThreadPool() {
        int queueUsage = threadPool.getQueueUsagePercent();
        int poolLoad = threadPool.getPoolLoadPercent();

        log.debug("ThreadPool metrics - queueUsage: {}%, poolLoad: {}%", queueUsage, poolLoad);

        // 队列使用率过高，增加核心线程数
        if (queueUsage > config.getAdjustThreshold()) {
            int currentCore = threadPool.getCorePoolSize();
            int currentMax = threadPool.getMaximumPoolSize();
            
            if (currentCore < currentMax) {
                int newCore = Math.min(currentCore + 2, currentMax);
                threadPool.setCorePoolSize(newCore);
                log.info("Auto-increased corePoolSize from {} to {} due to high queue usage", 
                    currentCore, newCore);
            }
        }

        // 队列使用率过低且线程数较多，减少核心线程数
        if (queueUsage < 20 && poolLoad < 30) {
            int currentCore = threadPool.getCorePoolSize();
            int minCore = config.getCorePoolSize();
            
            if (currentCore > minCore) {
                int newCore = Math.max(currentCore - 1, minCore);
                threadPool.setCorePoolSize(newCore);
                log.info("Auto-decreased corePoolSize from {} to {} due to low load", 
                    currentCore, newCore);
            }
        }
    }

    /**
     * 获取线程池实例
     */
    public EnhancedThreadPool getThreadPool() {
        return threadPool;
    }

    /**
     * 优雅关闭
     */
    @PreDestroy
    public void shutdown() {
        if (scheduler != null) {
            scheduler.shutdown();
            try {
                if (!scheduler.awaitTermination(5, TimeUnit.SECONDS)) {
                    scheduler.shutdownNow();
                }
            } catch (InterruptedException e) {
                scheduler.shutdownNow();
                Thread.currentThread().interrupt();
            }
        }

        if (threadPool != null) {
            threadPool.shutdown();
            try {
                if (!threadPool.awaitTermination(30, TimeUnit.SECONDS)) {
                    log.warn("ThreadPool did not terminate in time, forcing shutdown");
                    threadPool.shutdownNow();
                }
            } catch (InterruptedException e) {
                threadPool.shutdownNow();
                Thread.currentThread().interrupt();
            }
        }

        log.info("DynamicThreadPoolManager shutdown completed");
    }
}
