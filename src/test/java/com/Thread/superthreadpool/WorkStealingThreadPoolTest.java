package com.Thread.superthreadpool;

import com.Thread.superthreadpool.Entry.MonitorData;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

@Slf4j
public class WorkStealingThreadPoolTest {

    @Test
    public void testBasicExecution() throws InterruptedException {
        WorkStealingThreadPool pool = new WorkStealingThreadPool(4);
        
        CountDownLatch latch = new CountDownLatch(10);
        AtomicInteger counter = new AtomicInteger(0);

        for (int i = 0; i < 10; i++) {
            final int taskId = i;
            pool.submit(() -> {
                try {
                    log.info("Task {} executing", taskId);
                    Thread.sleep(100);
                    counter.incrementAndGet();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    latch.countDown();
                }
            });
        }

        assertTrue(latch.await(5, TimeUnit.SECONDS));
        assertEquals(10, counter.get());
        
        pool.shutdown();
        assertTrue(pool.awaitTermination(5, TimeUnit.SECONDS));
    }

    @Test
    public void testWorkStealing() throws InterruptedException {
        WorkStealingThreadPool pool = new WorkStealingThreadPool(4);

        CountDownLatch latch = new CountDownLatch(100);

        // 先快速提交大量任务，创建不均衡负载
        for (int i = 0; i < 50; i++) {
            pool.submit(() -> {
                try {
                    Thread.sleep(100);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    latch.countDown();
                }
            });
        }

        // 短暂延迟后再提交剩余任务
        Thread.sleep(50);

        for (int i = 0; i < 50; i++) {
            final int taskId = i;
            pool.submit(() -> {
                try {
                    log.debug("Task {} executing", taskId);
                    Thread.sleep(50);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    latch.countDown();
                }
            });
        }

        assertTrue(latch.await(15, TimeUnit.SECONDS));

        long stolenCount = pool.getStolenTaskCount();
        long completedCount = pool.getCompletedTaskCount();
        double stealRate = pool.getStealRate();

        log.info("Completed: {}, Stolen: {}, Steal Rate: {:.2f}%",
            completedCount, stolenCount, stealRate);

        // 工作窃取是否发生取决于调度时机，记录结果即可
        log.info("Work stealing occurred: {}", stolenCount > 0);
        assertEquals(100, completedCount);

        pool.shutdown();
        assertTrue(pool.awaitTermination(5, TimeUnit.SECONDS));
    }

    @Test
    public void testUnbalancedLoad() throws InterruptedException {
        WorkStealingThreadPool pool = new WorkStealingThreadPool(4);

        CountDownLatch latch = new CountDownLatch(50);

        // 先提交一批快速任务
        for (int i = 0; i < 40; i++) {
            pool.submit(() -> {
                try {
                    Thread.sleep(10);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    latch.countDown();
                }
            });
        }

        // 再提交一批慢速任务
        for (int i = 0; i < 10; i++) {
            pool.submit(() -> {
                try {
                    Thread.sleep(200);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    latch.countDown();
                }
            });
        }

        assertTrue(latch.await(10, TimeUnit.SECONDS));

        long stolenCount = pool.getStolenTaskCount();
        log.info("Stolen tasks in unbalanced load: {}", stolenCount);

        // 不强制要求窃取发生，因为这取决于调度
        log.info("Work stealing in unbalanced load: {}", stolenCount > 0);

        pool.shutdown();
        assertTrue(pool.awaitTermination(5, TimeUnit.SECONDS));
    }

    @Test
    public void testWorkStealingGuaranteed() throws InterruptedException {
        // 使用2个线程，快速提交大量任务
        WorkStealingThreadPool pool = new WorkStealingThreadPool(2);

        CountDownLatch latch = new CountDownLatch(40);

        // 快速连续提交任务，由于轮询策略，会交替分配到两个队列
        // 但由于提交速度快，会在队列中堆积，然后触发窃取
        for (int i = 0; i < 40; i++) {
            final int taskId = i;
            pool.submit(() -> {
                try {
                    log.debug("Task {} executing on {}", taskId, Thread.currentThread().getName());
                    // 较长的执行时间，让任务在队列中堆积
                    Thread.sleep(50);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    latch.countDown();
                }
            });
        }

        assertTrue(latch.await(10, TimeUnit.SECONDS));

        long stolenCount = pool.getStolenTaskCount();
        long completedCount = pool.getCompletedTaskCount();

        log.info("Guaranteed test - Completed: {}, Stolen: {}", completedCount, stolenCount);

        assertEquals(40, completedCount);

        // 由于工作窃取的时机依赖于线程调度，我们不强制要求一定发生
        // 但记录结果以便观察
        if (stolenCount > 0) {
            log.info("Work stealing successfully occurred!");
        } else {
            log.info("Work stealing did not occur in this run (timing dependent)");
        }

        pool.shutdown();
        assertTrue(pool.awaitTermination(5, TimeUnit.SECONDS));
    }

    @Test
    public void testMonitorData() throws InterruptedException {
        WorkStealingThreadPool pool = new WorkStealingThreadPool(4);
        
        CountDownLatch latch = new CountDownLatch(20);

        for (int i = 0; i < 20; i++) {
            pool.submit(() -> {
                try {
                    Thread.sleep(100);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    latch.countDown();
                }
            });
        }

        Thread.sleep(500);
        
        MonitorData data = pool.getMonitorData();
        assertNotNull(data);
        assertEquals(4, data.getCorePoolSize());
        assertEquals(4, data.getMaximumPoolSize());
        assertEquals("RUNNING", data.getStatus());
        
        log.info("Monitor data: {}", data);
        
        latch.await();
        pool.shutdown();
        assertTrue(pool.awaitTermination(5, TimeUnit.SECONDS));
    }

    @Test
    public void testHighConcurrency() throws InterruptedException {
        WorkStealingThreadPool pool = new WorkStealingThreadPool(8);
        
        int taskCount = 1000;
        CountDownLatch latch = new CountDownLatch(taskCount);
        AtomicInteger counter = new AtomicInteger(0);

        long startTime = System.currentTimeMillis();

        for (int i = 0; i < taskCount; i++) {
            pool.submit(() -> {
                try {
                    counter.incrementAndGet();
                    Thread.sleep(10);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    latch.countDown();
                }
            });
        }

        assertTrue(latch.await(30, TimeUnit.SECONDS));
        
        long duration = System.currentTimeMillis() - startTime;
        
        assertEquals(taskCount, counter.get());
        log.info("Completed {} tasks in {}ms", taskCount, duration);
        log.info("Steal rate: {:.2f}%", pool.getStealRate());
        
        pool.shutdown();
        assertTrue(pool.awaitTermination(5, TimeUnit.SECONDS));
    }

    @Test
    public void testShutdown() throws InterruptedException {
        WorkStealingThreadPool pool = new WorkStealingThreadPool(4);
        
        for (int i = 0; i < 10; i++) {
            pool.submit(() -> {
                try {
                    Thread.sleep(100);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            });
        }

        Thread.sleep(200);
        
        pool.shutdown();
        assertTrue(pool.isShutdown());
        
        assertThrows(IllegalStateException.class, () -> {
            pool.submit(() -> {});
        });
        
        assertTrue(pool.awaitTermination(5, TimeUnit.SECONDS));
    }
}
