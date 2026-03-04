package com.Thread.superthreadpool.config;

import com.Thread.superthreadpool.DynamicThreadPool;
import com.Thread.superthreadpool.RejectHandler.AbortPolicy;
import com.Thread.superthreadpool.RejectHandler.CallerRunsPolicy;
import com.Thread.superthreadpool.RejectHandler.DiscardPolicy;
import com.Thread.superthreadpool.RejectHandler.RejectedExecutionHandler;
import com.ctrip.framework.apollo.Config;
import com.ctrip.framework.apollo.ConfigChangeListener;
import com.ctrip.framework.apollo.ConfigService;
import com.ctrip.framework.apollo.model.ConfigChange;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.concurrent.TimeUnit;

/**
 * 线程池配置管理器，集成 Apollo 配置中心
 */
@Slf4j
@Configuration
@EnableConfigurationProperties(ThreadPoolConfig.class)
public class ThreadPoolConfigManager {

    @Autowired
    private ThreadPoolConfig threadPoolConfig;

    private DynamicThreadPool dynamicThreadPool;

    @Bean
    public DynamicThreadPool dynamicThreadPool() {
        // 创建拒绝策略
        RejectedExecutionHandler handler = createRejectedHandler(threadPoolConfig.getRejectPolicy());

        // 创建线程池
        dynamicThreadPool = new DynamicThreadPool(
                threadPoolConfig.getPoolName(),
                threadPoolConfig.getCorePoolSize(),
                threadPoolConfig.getMaximumPoolSize(),
                threadPoolConfig.getKeepAliveTime(),
                TimeUnit.SECONDS,
                threadPoolConfig.getQueueCapacity(),
                handler
        );

        // 是否预热核心线程
        if (threadPoolConfig.isPrestartCoreThreads()) {
            dynamicThreadPool.prestartAllCoreThreads();
            log.info("Core threads prestarted for pool: {}", threadPoolConfig.getPoolName());
        }

        // 注册 Apollo 配置监听器
        registerApolloListener();

        return dynamicThreadPool;
    }

    /**
     * 注册 Apollo 配置变更监听器
     */
    private void registerApolloListener() {
        try {
            Config config = ConfigService.getAppConfig();

            config.addChangeListener((ConfigChangeListener) changeEvent -> {
                log.info("Apollo config changed, namespace: {}", changeEvent.getNamespace());

                for (String key : changeEvent.changedKeys()) {
                    ConfigChange change = changeEvent.getChange(key);
                    log.info("Config changed - key: {}, oldValue: {}, newValue: {}",
                            key, change.getOldValue(), change.getNewValue());

                    handleConfigChange(key, change.getNewValue());
                }
            });

            log.info("Apollo config listener registered successfully");
        } catch (Exception e) {
            log.warn("Failed to register Apollo listener, Apollo may not be configured: {}", e.getMessage());
        }
    }

    /**
     * 处理配置变更
     */
    private void handleConfigChange(String key, String newValue) {
        if (dynamicThreadPool == null) {
            return;
        }

        try {
            switch (key) {
                case "threadpool.corePoolSize":
                    int newCoreSize = Integer.parseInt(newValue);
                    dynamicThreadPool.setCorePoolSize(newCoreSize);
                    break;

                case "threadpool.maximumPoolSize":
                    int newMaxSize = Integer.parseInt(newValue);
                    dynamicThreadPool.setMaximumPoolSize(newMaxSize);
                    break;

                case "threadpool.keepAliveTime":
                    long newKeepAlive = Long.parseLong(newValue);
                    dynamicThreadPool.setKeepAliveTime(newKeepAlive);
                    break;

                case "threadpool.rejectPolicy":
                    RejectedExecutionHandler newHandler = createRejectedHandler(newValue);
                    dynamicThreadPool.setRejectedExecutionHandler(newHandler);
                    break;

                case "threadpool.prestartCoreThreads":
                    boolean prestart = Boolean.parseBoolean(newValue);
                    if (prestart) {
                        dynamicThreadPool.prestartAllCoreThreads();
                    }
                    break;

                default:
                    log.debug("Unhandled config key: {}", key);
            }
        } catch (Exception e) {
            log.error("Failed to handle config change for key: {}, value: {}", key, newValue, e);
        }
    }

    /**
     * 根据策略名称创建拒绝策略
     */
    private RejectedExecutionHandler createRejectedHandler(String policyName) {
        return switch (policyName.toLowerCase()) {
            case "caller-runs", "callerruns" -> new CallerRunsPolicy();
            case "discard" -> new DiscardPolicy();
            default -> new AbortPolicy();
        };
    }
}
