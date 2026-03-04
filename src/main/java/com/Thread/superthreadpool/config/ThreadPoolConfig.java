package com.Thread.superthreadpool.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 线程池配置类
 */
@Data
@Component
@ConfigurationProperties(prefix = "threadpool")
public class ThreadPoolConfig {

    // 核心线程数
    private int corePoolSize = 5;

    // 最大线程数
    private int maximumPoolSize = 10;

    // 线程存活时间（秒）
    private long keepAliveTime = 60;

    // 队列容量
    private int queueCapacity = 100;

    // 是否预热核心线程
    private boolean prestartCoreThreads = false;

    // 拒绝策略类型：abort, caller-runs, discard
    private String rejectPolicy = "abort";

    // 线程池名称
    private String poolName = "DynamicThreadPool";
}
