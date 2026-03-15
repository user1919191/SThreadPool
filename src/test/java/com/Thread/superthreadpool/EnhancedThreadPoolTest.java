package com.Thread.superthreadpool;

import com.Thread.superthreadpool.Entry.MonitorData;
import com.Thread.superthreadpool.Entry.PriorityTask;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

@Slf4j
public class EnhancedThreadPoolTest {

    @Test
    public void testBasicExecution() throws InterruptedException {
        EnhancedThreadPool threadPool = new EnhancedThreadPool(
            2, 4, 60, TimeUnit.SECONDS, 10
        );

        CountDownLatch latch = new CountDownLatch(5);

        for (int i = 0; i < 5; i++) {
            final int taskId = i;
            threadPool.execute(() -> {
                try {
                    log.info("Task {} started", taskId);
                    Thread.sleep(1000);
                    log.info("Task {} completed", taskId);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    latch.countDown();
                }
            });
        }

        latch.await();
        
        MonitorData data = threadPool.getMonitorData();
        log.info("Monitor data: {}", data);

        threadPool.shutdown();
        threadPool.awaitTermination(5, TimeUnit.SECONDS);
    }

    @Test
    public void testPriorityTasks() throws InterruptedException {
        EnhancedThreadPool threadPool = new EnhancedThreadPool(
            1, 1, 60, TimeUnit.SECONDS, 10
        );

        // 提交不同优先级的任务
        for (int i = 1; i <= 5; i++) {
            final int priority = i;
            PriorityTask task = new PriorityTask(() -> {
                log.info("Executing task with priority: {}", priority);
                try {
                    Thread.sleep(500);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }, priority);
            
            threadPool.execute(task);
        }

        Thread.sleep(5000);

        threadPool.shutdown();
        threadPool.awaitTermination(5, TimeUnit.SECONDS);
    }

    @Test
    public void testDynamicAdjustment() throws InterruptedException {
        EnhancedThreadPool threadPool = new EnhancedThreadPool(
            2, 10, 60, TimeUnit.SECONDS, 50  // 增加队列容量
        );

        log.info("Initial corePoolSize: {}", threadPool.getCorePoolSize());

        // 提交任务
        for (int i = 0; i < 20; i++) {
            final int taskId = i;
            threadPool.execute(() -> {
                try {
                    log.info("Task {} executing", taskId);
                    Thread.sleep(500);  // 减少执行时间
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            });
        }

        Thread.sleep(500);

        // 动态调整核心线程数
        log.info("Queue usage: {}%", threadPool.getQueueUsagePercent());
        log.info("Pool load: {}%", threadPool.getPoolLoadPercent());
        
        threadPool.setCorePoolSize(5);
        log.info("Adjusted corePoolSize to: {}", threadPool.getCorePoolSize());

        Thread.sleep(5000);

        threadPool.shutdown();
        threadPool.awaitTermination(10, TimeUnit.SECONDS);
    }

    @Test
    public void testPreheatCoreThreads() {
        EnhancedThreadPool threadPool = new EnhancedThreadPool(
            5, 10, 60, TimeUnit.SECONDS, 10
        );

        int preheated = threadPool.prestartAllCoreThreads();
        log.info("Preheated {} core threads", preheated);
        log.info("Active threads: {}", threadPool.getActiveCount());

        threadPool.shutdown();
    }

    @Test
    public void testGracefulShutdown() throws InterruptedException {
        EnhancedThreadPool threadPool = new EnhancedThreadPool(
            2, 4, 60, TimeUnit.SECONDS, 10
        );

        // 提交一些长时间运行的任务
        for (int i = 0; i < 5; i++) {
            final int taskId = i;
            threadPool.execute(() -> {
                try {
                    log.info("Long task {} started", taskId);
                    Thread.sleep(3000);
                    log.info("Long task {} completed", taskId);
                } catch (InterruptedException e) {
                    log.warn("Long task {} interrupted", taskId);
                    Thread.currentThread().interrupt();
                }
            });
        }

        Thread.sleep(1000);

        log.info("Shutting down thread pool...");
        threadPool.shutdown();

        boolean terminated = threadPool.awaitTermination(10, TimeUnit.SECONDS);
        if (terminated) {
            log.info("Thread pool terminated gracefully");
        } else {
            log.warn("Thread pool did not terminate in time");
            threadPool.shutdownNow();
        }
    }

    @Test
    public void testTaskTimeout() throws InterruptedException {
        EnhancedThreadPool threadPool = new EnhancedThreadPool(
            1, 1, 60, TimeUnit.SECONDS, 10
        );

        // 提交一个会超时的任务
        PriorityTask timeoutTask = new PriorityTask(() -> {
            try {
                log.info("Task with timeout started");
                Thread.sleep(3000);
                log.info("Task with timeout completed");
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }, 5, 1000); // 1秒超时

        threadPool.execute(timeoutTask);

        Thread.sleep(2000);

        threadPool.shutdown();
        threadPool.awaitTermination(5, TimeUnit.SECONDS);
    }
}
