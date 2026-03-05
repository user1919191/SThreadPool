package com.Thread.superthreadpool.config;

import lombok.Data;
import org.springframework.stereotype.Component;

/**
 * 线程池配置类 - 对接Apollo配置中心
 */
@Data
@Component
public class ThreadPoolConfig {

    private int corePoolSize = 5;
    private int maximumPoolSize = 10;
    private long keepAliveTime = 60;
    private String timeUnit = "SECONDS";
    private int queueCapacity = 100;
    private String rejectPolicy = "AbortPolicy";
    
    // 动态调整相关配置
    private boolean enableDynamicAdjust = true;
    private int adjustThreshold = 80;
    private int adjustInterval = 30;
    
    // 队列扩缩容配置
    private boolean enableQueueResize = true;
    private int queueExpandThreshold = 80;
    private int queueReduceThreshold = 20;
    private int queueExpandStep = 50;
    private int queueReduceStep = 50;
    private int maxQueueCapacity = 1000;
    private int minQueueCapacity = 50;
    
    // 预热配置
    private boolean enablePreheat = true;
}
