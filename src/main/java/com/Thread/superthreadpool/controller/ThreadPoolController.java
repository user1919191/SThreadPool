package com.Thread.superthreadpool.controller;

import com.Thread.superthreadpool.DynamicThreadPool;
import com.Thread.superthreadpool.Entry.MonitorData;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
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

    @Autowired
    private DynamicThreadPool dynamicThreadPool;

    /**
     * 获取线程池监控数据
     */
    @GetMapping("/monitor")
    public MonitorData getMonitorData() {
        return dynamicThreadPool.getMonitorData();
    }

    /**
     * 动态调整核心线程数
     */
    @PostMapping("/corePoolSize")
    public Map<String, Object> setCorePoolSize(@RequestParam int size) {
        Map<String, Object> result = new HashMap<>();
        try {
            int oldSize = dynamicThreadPool.getCorePoolSize();
            dynamicThreadPool.setCorePoolSize(size);
            result.put("success", true);
            result.put("message", "CorePoolSize changed from " + oldSize + " to " + size);
            result.put("oldValue", oldSize);
            result.put("newValue", size);
        } catch (Exception e) {
            result.put("success", false);
            result.put("message", e.getMessage());
        }
        return result;
    }

    /**
     * 动态调整最大线程数
     */
    @PostMapping("/maximumPoolSize")
    public Map<String, Object> setMaximumPoolSize(@RequestParam int size) {
        Map<String, Object> result = new HashMap<>();
        try {
            int oldSize = dynamicThreadPool.getMaximumPoolSize();
            dynamicThreadPool.setMaximumPoolSize(size);
            result.put("success", true);
            result.put("message", "MaximumPoolSize changed from " + oldSize + " to " + size);
            result.put("oldValue", oldSize);
            result.put("newValue", size);
        } catch (Exception e) {
            result.put("success", false);
            result.put("message", e.getMessage());
        }
        return result;
    }

    /**
     * 动态调整线程存活时间
     */
    @PostMapping("/keepAliveTime")
    public Map<String, Object> setKeepAliveTime(@RequestParam long time) {
        Map<String, Object> result = new HashMap<>();
        try {
            long oldTime = dynamicThreadPool.getKeepAliveTime();
            dynamicThreadPool.setKeepAliveTime(time);
            result.put("success", true);
            result.put("message", "KeepAliveTime changed from " + oldTime + " to " + time);
            result.put("oldValue", oldTime);
            result.put("newValue", time);
        } catch (Exception e) {
            result.put("success", false);
            result.put("message", e.getMessage());
        }
        return result;
    }

    /**
     * 预热核心线程
     */
    @PostMapping("/prestartCoreThreads")
    public Map<String, Object> prestartCoreThreads() {
        Map<String, Object> result = new HashMap<>();
        try {
            int count = dynamicThreadPool.prestartAllCoreThreads();
            result.put("success", true);
            result.put("message", "Prestarted " + count + " core threads");
            result.put("count", count);
        } catch (Exception e) {
            result.put("success", false);
            result.put("message", e.getMessage());
        }
        return result;
    }

    /**
     * 提交测试任务
     */
    @PostMapping("/submitTask")
    public Map<String, Object> submitTask(@RequestParam(defaultValue = "1") int count) {
        Map<String, Object> result = new HashMap<>();
        try {
            for (int i = 0; i < count; i++) {
                final int taskId = i;
                dynamicThreadPool.execute(() -> {
                    log.info("Executing test task: {}", taskId);
                    try {
                        Thread.sleep(2000);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                    log.info("Test task {} completed", taskId);
                });
            }
            result.put("success", true);
            result.put("message", "Submitted " + count + " tasks");
            result.put("count", count);
        } catch (Exception e) {
            result.put("success", false);
            result.put("message", e.getMessage());
        }
        return result;
    }
}
