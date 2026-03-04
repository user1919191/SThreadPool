package com.Thread.superthreadpool;

import com.Thread.superthreadpool.Entry.MonitorData;
import com.Thread.superthreadpool.RejectHandler.RejectedExecutionHandler;
import lombok.extern.slf4j.Slf4j;

import java.util.*;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.LongAdder;
import java.util.concurrent.locks.ReentrantLock;

/**
 * 支持动态调整的线程池
 */
@Slf4j
public class DynamicThreadPool {

    private final String threadPoolId;
    private volatile String threadPoolStatus = "RUNNING";

    // 动态配置参数
    private volatile int corePoolSize;
    private volatile int maximumPoolSize;
    private volatile long keepAliveTime;
    private final TimeUnit unit;
    private final BlockingQueue<Runnable> workQueue;
    private final List<Worker> workers;
    private volatile boolean isShutdown = false;
    private final AtomicInteger threadNumber = new AtomicInteger(1);
    private volatile RejectedExecutionHandler rejectedExecutionHandler;

    // 统计信息
    private final LongAdder taskCount = new LongAdder();
    private final LongAdder completedTaskCount = new LongAdder();
    private final LongAdder rejectCount = new LongAdder();

    // 锁
    private final ReentrantLock mainLock = new ReentrantLock();

    // 工作线程
    class Worker implements Runnable {
        private final Thread thread;
        private Runnable firstTask;
        private volatile boolean running = true;
        private final LongAdder completedTasks = new LongAdder();

        public Worker(Runnable firstTask) {
            this.firstTask = firstTask;
            this.thread = new Thread(this, threadPoolId + "-Worker-" + threadNumber.getAndIncrement());
        }

        public void start() {
            thread.start();
        }

        public void interrupt() {
            running = false;
            thread.interrupt();
        }

        @Override
        public void run() {
            runWorker(this);
        }
    }

    public DynamicThreadPool(String poolName, int corePoolSize, int maximumPoolSize,
                            long keepAliveTime, TimeUnit unit, int queueCapacity,
                            RejectedExecutionHandler handler) {
        if (corePoolSize < 0 || maximumPoolSize <= 0 || maximumPoolSize < corePoolSize) {
            throw new IllegalArgumentException("Invalid pool size parameters");
        }

        this.threadPoolId = poolName + "-" + UUID.randomUUID().toString().substring(0, 8);
        this.corePoolSize = corePoolSize;
        this.maximumPoolSize = maximumPoolSize;
        this.keepAliveTime = keepAliveTime;
        this.unit = unit;
        this.workQueue = new LinkedBlockingQueue<>(queueCapacity);
        this.workers = Collections.synchronizedList(new ArrayList<>());
        this.rejectedExecutionHandler = handler;

        log.info("DynamicThreadPool created: {}, corePoolSize: {}, maximumPoolSize: {}",
                threadPoolId, corePoolSize, maximumPoolSize);
    }

    /**
     * 预热所有核心线程
     */
    public int prestartAllCoreThreads() {
        int n = 0;
        mainLock.lock();
        try {
            while (workers.size() < corePoolSize) {
                if (addWorker(null)) {
                    n++;
                } else {
                    break;
                }
            }
        } finally {
            mainLock.unlock();
        }
        log.info("Prestarted {} core threads for pool: {}", n, threadPoolId);
        return n;
    }

    /**
     * 动态调整核心线程数
     */
    public void setCorePoolSize(int corePoolSize) {
        if (corePoolSize < 0 || corePoolSize > maximumPoolSize) {
            throw new IllegalArgumentException("Invalid corePoolSize: " + corePoolSize);
        }

        mainLock.lock();
        try {
            int oldSize = this.corePoolSize;
            this.corePoolSize = corePoolSize;

            // 如果新的核心线程数更大，可能需要启动新线程
            if (corePoolSize > oldSize) {
                int delta = corePoolSize - workers.size();
                for (int i = 0; i < delta && workers.size() < corePoolSize; i++) {
                    addWorker(null);
                }
            }
            // 如果新的核心线程数更小，多余的线程会在空闲超时后自动退出

            log.info("CorePoolSize changed from {} to {} for pool: {}", oldSize, corePoolSize, threadPoolId);
        } finally {
            mainLock.unlock();
        }
    }

    /**
     * 动态调整最大线程数
     */
    public void setMaximumPoolSize(int maximumPoolSize) {
        if (maximumPoolSize <= 0 || maximumPoolSize < corePoolSize) {
            throw new IllegalArgumentException("Invalid maximumPoolSize: " + maximumPoolSize);
        }

        mainLock.lock();
        try {
            int oldSize = this.maximumPoolSize;
            this.maximumPoolSize = maximumPoolSize;

            // 如果新的最大线程数小于当前线程数，中断多余的空闲线程
            if (maximumPoolSize < workers.size()) {
                interruptIdleWorkers(workers.size() - maximumPoolSize);
            }

            log.info("MaximumPoolSize changed from {} to {} for pool: {}", oldSize, maximumPoolSize, threadPoolId);
        } finally {
            mainLock.unlock();
        }
    }

    /**
     * 动态调整线程存活时间
     */
    public void setKeepAliveTime(long keepAliveTime) {
        if (keepAliveTime < 0) {
            throw new IllegalArgumentException("Invalid keepAliveTime: " + keepAliveTime);
        }
        this.keepAliveTime = keepAliveTime;
        log.info("KeepAliveTime changed to {} for pool: {}", keepAliveTime, threadPoolId);
    }

    /**
     * 动态调整拒绝策略
     */
    public void setRejectedExecutionHandler(RejectedExecutionHandler handler) {
        if (handler == null) {
            throw new NullPointerException("RejectedExecutionHandler cannot be null");
        }
        this.rejectedExecutionHandler = handler;
        log.info("RejectedExecutionHandler changed to {} for pool: {}",
                handler.getClass().getSimpleName(), threadPoolId);
    }

    /**
     * 中断指定数量的空闲线程
     */
    private void interruptIdleWorkers(int count) {
        int interrupted = 0;
        for (Worker worker : workers) {
            if (interrupted >= count) {
                break;
            }
            worker.interrupt();
            interrupted++;
        }
    }

    /**
     * 执行任务
     */
    public void execute(Runnable task) {
        if (task == null) {
            throw new NullPointerException("Task cannot be null");
        }
        if (isShutdown) {
            throw new IllegalStateException("ThreadPool is shutdown");
        }

        taskCount.increment();

        // 1. 如果运行的线程数小于核心线程数，尝试创建新线程
        if (workers.size() < corePoolSize) {
            if (addWorker(task)) {
                return;
            }
        }

        // 2. 尝试将任务加入队列
        if (workQueue.offer(task)) {
            return;
        }

        // 3. 尝试创建非核心线程
        if (workers.size() < maximumPoolSize) {
            if (addWorker(task)) {
                return;
            }
        }

        // 4. 执行拒绝策略
        rejectCount.increment();
        rejectedExecutionHandler.rejectedExecution(task, this);
    }

    /**
     * 添加工作线程
     */
    private boolean addWorker(Runnable firstTask) {
        mainLock.lock();
        try {
            if (workers.size() >= maximumPoolSize || isShutdown) {
                return false;
            }

            Worker worker = new Worker(firstTask);
            workers.add(worker);
            worker.start();
            return true;
        } finally {
            mainLock.unlock();
        }
    }

    /**
     * 工作线程执行逻辑
     */
    private void runWorker(Worker worker) {
        Runnable task = worker.firstTask;
        worker.firstTask = null;

        while (worker.running && !isShutdown) {
            try {
                if (task == null) {
                    task = workQueue.poll(keepAliveTime, unit);
                    if (task == null) {
                        // 超时后如果线程数超过核心线程数，则退出
                        if (workers.size() > corePoolSize) {
                            break;
                        }
                        continue;
                    }
                }

                // 执行任务
                task.run();
                worker.completedTasks.increment();
                completedTaskCount.increment();
                task = null;

            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            } catch (Exception e) {
                log.error("Task execution failed in pool: {}", threadPoolId, e);
                task = null;
            }
        }

        // 从工作线程集合中移除
        mainLock.lock();
        try {
            workers.remove(worker);
        } finally {
            mainLock.unlock();
        }
    }

    /**
     * 关闭线程池
     */
    public void shutdown() {
        mainLock.lock();
        try {
            if (isShutdown) {
                return;
            }
            isShutdown = true;
            threadPoolStatus = "SHUTDOWN";

            for (Worker worker : workers) {
                worker.interrupt();
            }

            log.info("ThreadPool shutdown: {}", threadPoolId);
        } finally {
            mainLock.unlock();
        }
    }

    /**
     * 立即关闭线程池
     */
    public List<Runnable> shutdownNow() {
        mainLock.lock();
        try {
            if (isShutdown) {
                return Collections.emptyList();
            }
            isShutdown = true;
            threadPoolStatus = "SHUTDOWN";
            List<Runnable> remainingTasks = new ArrayList<>();

            workQueue.drainTo(remainingTasks);

            for (Worker worker : workers) {
                worker.interrupt();
            }

            workers.clear();
            log.info("ThreadPool shutdownNow: {}", threadPoolId);

            return remainingTasks;
        } finally {
            mainLock.unlock();
        }
    }

    public boolean isShutdown() {
        return isShutdown;
    }

    public int getCorePoolSize() {
        return corePoolSize;
    }

    public int getMaximumPoolSize() {
        return maximumPoolSize;
    }

    public long getKeepAliveTime() {
        return keepAliveTime;
    }

    /**
     * 获取监控数据
     */
    public MonitorData getMonitorData() {
        MonitorData monitorData = new MonitorData();
        monitorData.setThreadPoolName(threadPoolId);
        monitorData.setStatus(threadPoolStatus);
        monitorData.setCorePoolSize(corePoolSize);
        monitorData.setMaximumPoolSize(maximumPoolSize);
        monitorData.setActiveThreadCount(workers.size());
        monitorData.setQueueTaskCount(workQueue.size());
        monitorData.setKeepAliveTime(keepAliveTime);
        monitorData.setRejectPolicy(rejectedExecutionHandler.getClass().getSimpleName());
        monitorData.setUnit(unit);
        monitorData.setCompleteTaskCount(completedTaskCount.intValue());
        monitorData.setRejectTaskCount(rejectCount.intValue());
        monitorData.setTotalTaskCount(taskCount.intValue());
        return monitorData;
    }
}
