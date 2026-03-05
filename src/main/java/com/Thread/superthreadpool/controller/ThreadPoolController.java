package com.Thread.superthreadpool.controller;

import com.Thread.superthreadpool.DynamicThreadPoolManager;
import com.Thread.superthreadpool.EnhancedThreadPool;
import com.Thread.superthreadpool.Entry.MonitorData;
import com.Thread.superthreadpool.Entry.PriorityTask;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;

/**
 * 线程池管理控制器
 */
@Slf4j
@RestController
@RequestMapping("/threadpool")
public class ThreadPoolController {

    private final DynamicThreadPoolManager poolManager;

    public ThreadPoolController(DynamicThreadPoolManager poolManager) {
        this.poolManager = poolManager;
    }

    /**
     * 获取线程池监控数据
     */
    @GetMapping("/monitor")
    public MonitorData getMonitorData() {
        EnhancedThreadPool threadPool = poolManager.getThreadPool();
        return threadPool.getMonitorData();
    }

    /**
     * 动态调整核心线程数
     */
    @PostMapping("/adjust/corePoolSize")
    public Map<String, Object> adjustCorePoolSize(@RequestParam int size) {
        EnhancedThreadPool threadPool = poolManager.getThreadPool();
        int oldSize = threadPool.getCorePoolSize();
        threadPool.setCorePoolSize(size);
        
        Map<String, Object> result = new HashMap<>();
        result.put("success", true);
        result.put("oldSize", oldSize);
        result.put("newSize", size);
        return result;
    }

    /**
     * 动态调整最大线程数
     */
    @PostMapping("/adjust/maximumPoolSize")
    public Map<String, Object> adjustMaximumPoolSize(@RequestParam int size) {
        EnhancedThreadPool threadPool = poolManager.getThreadPool();
        int oldSize = threadPool.getMaximumPoolSize();
        threadPool.setMaximumPoolSize(size);
        
        Map<String, Object> result = new HashMap<>();
        result.put("success", true);
        result.put("oldSize", oldSize);
        result.put("newSize", size);
        return result;
    }

    /**
     * 动态调整keepAliveTime
     */
    @PostMapping("/adjust/keepAliveTime")
    public Map<String, Object> adjustKeepAliveTime(@RequestParam long time) {
        EnhancedThreadPool threadPool = poolManager.getThreadPool();
        long oldTime = threadPool.getKeepAliveTime();
        threadPool.setKeepAliveTime(time);
        
        Map<String, Object> result = new HashMap<>();
        result.put("success", true);
        result.put("oldTime", oldTime);
        result.put("newTime", time);
        return result;
    }

    /**
     * 提交普通任务
     */
    @PostMapping("/submit/task")
    public Map<String, Object> submitTask(@RequestParam(defaultValue = "1000") long sleepTime) {
        EnhancedThreadPool threadPool = poolManager.getThreadPool();
        
        threadPool.execute(() -> {
            try {
                log.info("Task started, will sleep for {}ms", sleepTime);
                Thread.sleep(sleepTime);
                log.info("Task completed");
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                log.error("Task interrupted", e);
            }
        });
        
        Map<String, Object> result = new HashMap<>();
        result.put("success", true);
        result.put("message", "Task submitted");
        return result;
    }

    /**
     * 提交优先级任务
     */
    @PostMapping("/submit/priorityTask")
    public Map<String, Object> submitPriorityTask(
            @RequestParam(defaultValue = "5") int priority,
            @RequestParam(defaultValue = "1000") long sleepTime,
            @RequestParam(defaultValue = "0") long timeout) {
        
        EnhancedThreadPool threadPool = poolManager.getThreadPool();
        
        Runnable task = () -> {
            try {
                log.info("Priority task started (priority={}), will sleep for {}ms", priority, sleepTime);
                Thread.sleep(sleepTime);
                log.info("Priority task completed");
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                log.error("Priority task interrupted", e);
            }
        };
        
        PriorityTask priorityTask = new PriorityTask(task, priority, timeout);
        threadPool.execute(priorityTask);
        
        Map<String, Object> result = new HashMap<>();
        result.put("success", true);
        result.put("message", "Priority task submitted");
        result.put("priority", priority);
        return result;
    }

    /**
     * 预热核心线程
     */
    @PostMapping("/preheat")
    public Map<String, Object> preheatCoreThreads() {
        EnhancedThreadPool threadPool = poolManager.getThreadPool();
        int started = threadPool.prestartAllCoreThreads();
        
        Map<String, Object> result = new HashMap<>();
        result.put("success", true);
        result.put("preheatedThreads", started);
        return result;
    }

    /**
     * 获取线程池状态
     */
    @GetMapping("/status")
    public Map<String, Object> getStatus() {
        EnhancedThreadPool threadPool = poolManager.getThreadPool();
        
        Map<String, Object> status = new HashMap<>();
        status.put("corePoolSize", threadPool.getCorePoolSize());
        status.put("maximumPoolSize", threadPool.getMaximumPoolSize());
        status.put("activeCount", threadPool.getActiveCount());
        status.put("queueSize", threadPool.getQueueSize());
        status.put("taskCount", threadPool.getTaskCount());
        status.put("completedTaskCount", threadPool.getCompletedTaskCount());
        status.put("rejectedTaskCount", threadPool.getRejectedTaskCount());
        status.put("queueUsagePercent", threadPool.getQueueUsagePercent());
        status.put("poolLoadPercent", threadPool.getPoolLoadPercent());
        status.put("isShutdown", threadPool.isShutdown());
        
        return status;
    }
}
