package com.Thread.superthreadpool;

import com.Thread.superthreadpool.Entry.MonitorData;
import lombok.extern.slf4j.Slf4j;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.LongAdder;

/**
 * 工作窃取线程池实现
 * 每个工作线程有自己的双端队列，空闲线程可以从其他线程的队列尾部窃取任务
 */
@Slf4j
public class WorkStealingThreadPool {

    private final int parallelism;
    private final List<WorkStealingWorker> workers;
    private final List<WorkStealingQueue> queues;
    private volatile boolean isShutdown = false;

    // 统计信息
    private final LongAdder taskCount = new LongAdder();
    private final LongAdder completedTaskCount = new LongAdder();
    private final LongAdder stolenTaskCount = new LongAdder();

    private final String poolId;

    public WorkStealingThreadPool(int parallelism) {
        if (parallelism <= 0) {
            throw new IllegalArgumentException("Parallelism must be positive");
        }

        this.parallelism = parallelism;
        this.poolId = UUID.randomUUID().toString();
        this.workers = new ArrayList<>(parallelism);
        this.queues = new ArrayList<>(parallelism);

        // 为每个工作线程创建队列
        for (int i = 0; i < parallelism; i++) {
            WorkStealingQueue queue = new WorkStealingQueue();
            queues.add(queue);

            WorkStealingWorker worker = new WorkStealingWorker(i, queue);
            workers.add(worker);
            worker.start();
        }

        log.info("WorkStealingThreadPool created: {}, parallelism: {}", poolId, parallelism);
    }

    /**
     * 提交任务
     */
    public void submit(Runnable task) {
        if (task == null) {
            throw new NullPointerException("Task cannot be null");
        }
        if (isShutdown) {
            throw new IllegalStateException("ThreadPool is shutdown");
        }

        taskCount.increment();

        // 使用简单的轮询策略，这样更容易产生不均衡，触发工作窃取
        int index = (int) (taskCount.sum() % parallelism);
        queues.get(index).push(task);
    }

    /**
     * 工作窃取队列 - 使用双端队列实现
     */
    private static class WorkStealingQueue {
        private final Deque<Runnable> deque = new ConcurrentLinkedDeque<>();

        public void push(Runnable task) {
            deque.addFirst(task);
        }

        public Runnable pop() {
            return deque.pollFirst();
        }

        public Runnable steal() {
            return deque.pollLast();
        }

        public int size() {
            return deque.size();
        }

        public boolean isEmpty() {
            return deque.isEmpty();
        }
    }

    /**
     * 工作窃取工作线程
     */
    private class WorkStealingWorker extends Thread {
        private final int workerId;
        private final WorkStealingQueue myQueue;
        private volatile boolean running = true;
        private final Random random = new Random();

        public WorkStealingWorker(int workerId, WorkStealingQueue queue) {
            super("WorkStealingWorker-" + poolId.substring(0, 8) + "-" + workerId);
            this.workerId = workerId;
            this.myQueue = queue;
        }

        @Override
        public void run() {
            while (running) {
                try {
                    Runnable task = getTask();
                    
                    if (task != null) {
                        executeTask(task);
                    } else {
                        Thread.sleep(10);
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                } catch (Exception e) {
                    log.error("Worker {} encountered error", workerId, e);
                }
            }
            
            log.info("Worker {} stopped", workerId);
        }

        private Runnable getTask() {
            Runnable task = myQueue.pop();
            if (task != null) {
                return task;
            }
            return stealTask();
        }

        private Runnable stealTask() {
            // 确保起始索引在有效范围内
            int start = random.nextInt(parallelism);

            for (int i = 0; i < parallelism; i++) {
                int victimIndex = (start + i) % parallelism;

                if (victimIndex == workerId) {
                    continue;
                }

                // 添加边界检查
                if (victimIndex >= 0 && victimIndex < queues.size()) {
                    WorkStealingQueue victimQueue = queues.get(victimIndex);
                    Runnable task = victimQueue.steal();

                    if (task != null) {
                        stolenTaskCount.increment();
                        log.debug("Worker {} stole task from worker {}", workerId, victimIndex);
                        return task;
                    }
                }
            }

            return null;
        }

        private void executeTask(Runnable task) {
            try {
                task.run();
                completedTaskCount.increment();
            } catch (Exception e) {
                log.error("Task execution failed in worker {}", workerId, e);
            }
        }

        public void shutdown() {
            running = false;
            interrupt();
        }
    }

    public void shutdown() {
        isShutdown = true;
        
        for (WorkStealingWorker worker : workers) {
            worker.shutdown();
        }
        
        log.info("WorkStealingThreadPool shutdown: {}", poolId);
    }

    public boolean awaitTermination(long timeout, TimeUnit unit) throws InterruptedException {
        long deadline = System.currentTimeMillis() + unit.toMillis(timeout);
        
        for (WorkStealingWorker worker : workers) {
            long remaining = deadline - System.currentTimeMillis();
            if (remaining <= 0) {
                return false;
            }
            worker.join(remaining);
            if (worker.isAlive()) {
                return false;
            }
        }
        
        return true;
    }

    public MonitorData getMonitorData() {
        MonitorData data = new MonitorData();
        data.setThreadPoolName(poolId);
        data.setStatus(isShutdown ? "SHUTDOWN" : "RUNNING");
        data.setCorePoolSize(parallelism);
        data.setMaximumPoolSize(parallelism);
        data.setActiveThreadCount(parallelism);
        
        int totalQueueSize = queues.stream().mapToInt(WorkStealingQueue::size).sum();
        data.setQueueTaskCount(totalQueueSize);
        data.setCompleteTaskCount((int) completedTaskCount.sum());
        data.setTotalTaskCount((int) taskCount.sum());
        
        return data;
    }

    public long getStolenTaskCount() {
        return stolenTaskCount.sum();
    }

    public long getCompletedTaskCount() {
        return completedTaskCount.sum();
    }

    public long getTaskCount() {
        return taskCount.sum();
    }

    public double getStealRate() {
        long completed = completedTaskCount.sum();
        if (completed == 0) {
            return 0.0;
        }
        return (double) stolenTaskCount.sum() / completed * 100;
    }

    public boolean isShutdown() {
        return isShutdown;
    }

    public int getParallelism() {
        return parallelism;
    }
}
