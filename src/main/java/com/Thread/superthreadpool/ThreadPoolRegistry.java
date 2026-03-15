package com.Thread.superthreadpool;

import com.Thread.superthreadpool.Entry.MonitorData;
import lombok.extern.slf4j.Slf4j;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 线程池注册中心 - 统一管理多个线程池
 */
@Slf4j
public class ThreadPoolRegistry {

    private static final ThreadPoolRegistry INSTANCE = new ThreadPoolRegistry();
    
    private final Map<String, EnhancedThreadPool> threadPools = new ConcurrentHashMap<>();
    private final Map<String, ThreadPoolGroup> groups = new ConcurrentHashMap<>();
    private final AtomicInteger poolCounter = new AtomicInteger(0);

    private ThreadPoolRegistry() {}

    public static ThreadPoolRegistry getInstance() {
        return INSTANCE;
    }

    /**
     * 注册线程池
     */
    public void register(String name, EnhancedThreadPool threadPool) {
        if (threadPools.containsKey(name)) {
            throw new IllegalArgumentException("ThreadPool with name '" + name + "' already exists");
        }
        threadPools.put(name, threadPool);
        log.info("Registered thread pool: {}", name);
    }

    /**
     * 创建并注册线程池
     */
    public EnhancedThreadPool createAndRegister(String name, int corePoolSize, 
                                                 int maximumPoolSize, long keepAliveTime, 
                                                 TimeUnit unit, int queueCapacity) {
        EnhancedThreadPool threadPool = new EnhancedThreadPool(
            corePoolSize, maximumPoolSize, keepAliveTime, unit, queueCapacity
        );
        register(name, threadPool);
        return threadPool;
    }

    /**
     * 获取线程池
     */
    public EnhancedThreadPool get(String name) {
        EnhancedThreadPool threadPool = threadPools.get(name);
        if (threadPool == null) {
            throw new IllegalArgumentException("ThreadPool not found: " + name);
        }
        return threadPool;
    }

    /**
     * 注销线程池
     */
    public void unregister(String name) {
        EnhancedThreadPool threadPool = threadPools.remove(name);
        if (threadPool != null) {
            threadPool.shutdown();
            log.info("Unregistered thread pool: {}", name);
        }
    }

    /**
     * 创建线程池组
     */
    public ThreadPoolGroup createGroup(String groupName) {
        ThreadPoolGroup group = new ThreadPoolGroup(groupName);
        groups.put(groupName, group);
        return group;
    }

    /**
     * 获取线程池组
     */
    public ThreadPoolGroup getGroup(String groupName) {
        return groups.get(groupName);
    }

    /**
     * 获取所有线程池名称
     */
    public java.util.Set<String> getAllPoolNames() {
        return threadPools.keySet();
    }

    /**
     * 获取所有线程池的监控数据
     */
    public Map<String, MonitorData> getAllMonitorData() {
        Map<String, MonitorData> monitorDataMap = new ConcurrentHashMap<>();
        threadPools.forEach((name, pool) -> {
            monitorDataMap.put(name, pool.getMonitorData());
        });
        return monitorDataMap;
    }

    /**
     * 关闭所有线程池
     */
    public void shutdownAll() {
        log.info("Shutting down all thread pools...");
        threadPools.forEach((name, pool) -> {
            try {
                pool.shutdown();
                pool.awaitTermination(30, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                log.warn("Interrupted while waiting for pool {} to terminate", name);
                pool.shutdownNow();
                Thread.currentThread().interrupt();
            }
        });
        threadPools.clear();
        log.info("All thread pools shut down");
    }

    /**
     * 线程池组 - 用于资源隔离和配额管理
     */
    public static class ThreadPoolGroup {
        private final String groupName;
        private final Map<String, EnhancedThreadPool> pools = new ConcurrentHashMap<>();
        private volatile int maxTotalThreads = Integer.MAX_VALUE;
        private volatile int maxTotalQueueSize = Integer.MAX_VALUE;

        public ThreadPoolGroup(String groupName) {
            this.groupName = groupName;
        }

        public void addPool(String name, EnhancedThreadPool pool) {
            pools.put(name, pool);
            log.info("Added pool {} to group {}", name, groupName);
        }

        public void removePool(String name) {
            pools.remove(name);
            log.info("Removed pool {} from group {}", name, groupName);
        }

        public EnhancedThreadPool getPool(String name) {
            return pools.get(name);
        }

        public void setMaxTotalThreads(int maxTotalThreads) {
            this.maxTotalThreads = maxTotalThreads;
        }

        public void setMaxTotalQueueSize(int maxTotalQueueSize) {
            this.maxTotalQueueSize = maxTotalQueueSize;
        }

        /**
         * 获取组内总线程数
         */
        public int getTotalThreadCount() {
            return pools.values().stream()
                .mapToInt(EnhancedThreadPool::getActiveCount)
                .sum();
        }

        /**
         * 获取组内总队列大小
         */
        public int getTotalQueueSize() {
            return pools.values().stream()
                .mapToInt(EnhancedThreadPool::getQueueSize)
                .sum();
        }

        /**
         * 检查是否超过配额
         */
        public boolean isOverQuota() {
            return getTotalThreadCount() > maxTotalThreads || 
                   getTotalQueueSize() > maxTotalQueueSize;
        }

        /**
         * 获取组内所有线程池的监控数据
         */
        public Map<String, MonitorData> getGroupMonitorData() {
            Map<String, MonitorData> monitorDataMap = new ConcurrentHashMap<>();
            pools.forEach((name, pool) -> {
                monitorDataMap.put(name, pool.getMonitorData());
            });
            return monitorDataMap;
        }

        public String getGroupName() {
            return groupName;
        }
    }
}
