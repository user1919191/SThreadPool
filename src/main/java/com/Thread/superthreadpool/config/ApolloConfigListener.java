package com.Thread.superthreadpool.config;

import com.Thread.superthreadpool.EnhancedThreadPool;
import com.ctrip.framework.apollo.Config;
import com.ctrip.framework.apollo.ConfigService;
import com.ctrip.framework.apollo.model.ConfigChange;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;
import java.util.concurrent.TimeUnit;

/**
 * Apollo配置监听器 - 实现线程池参数动态调整
 */
@Slf4j
@Component
public class ApolloConfigListener {

    private EnhancedThreadPool threadPool;
    private Config config;

    @PostConstruct
    public void init() {
        config = ConfigService.getAppConfig();
        
        // 监听配置变化
        config.addChangeListener(changeEvent -> {
            for (String key : changeEvent.changedKeys()) {
                ConfigChange change = changeEvent.getChange(key);
                log.info("Apollo config changed: key={}, oldValue={}, newValue={}", 
                    key, change.getOldValue(), change.getNewValue());
                
                handleConfigChange(key, change.getNewValue());
            }
        });
        
        log.info("Apollo config listener initialized");
    }

    /**
     * 绑定线程池实例
     */
    public void bindThreadPool(EnhancedThreadPool threadPool) {
        this.threadPool = threadPool;
        log.info("ThreadPool bound to Apollo config listener");
    }

    /**
     * 处理配置变更
     */
    private void handleConfigChange(String key, String newValue) {
        if (threadPool == null) {
            log.warn("ThreadPool not bound, ignoring config change");
            return;
        }

        try {
            switch (key) {
                case "threadpool.corePoolSize":
                    int newCoreSize = Integer.parseInt(newValue);
                    threadPool.setCorePoolSize(newCoreSize);
                    log.info("Updated corePoolSize to {}", newCoreSize);
                    break;

                case "threadpool.maximumPoolSize":
                    int newMaxSize = Integer.parseInt(newValue);
                    threadPool.setMaximumPoolSize(newMaxSize);
                    log.info("Updated maximumPoolSize to {}", newMaxSize);
                    break;

                case "threadpool.keepAliveTime":
                    long newKeepAlive = Long.parseLong(newValue);
                    threadPool.setKeepAliveTime(newKeepAlive);
                    log.info("Updated keepAliveTime to {}", newKeepAlive);
                    break;

                default:
                    log.debug("Unhandled config key: {}", key);
            }
        } catch (Exception e) {
            log.error("Failed to handle config change for key: {}", key, e);
        }
    }

    /**
     * 从Apollo获取配置值
     */
    public int getIntProperty(String key, int defaultValue) {
        return config.getIntProperty(key, defaultValue);
    }

    public long getLongProperty(String key, long defaultValue) {
        return config.getLongProperty(key, defaultValue);
    }

    public String getStringProperty(String key, String defaultValue) {
        return config.getProperty(key, defaultValue);
    }

    public boolean getBooleanProperty(String key, boolean defaultValue) {
        return config.getBooleanProperty(key, defaultValue);
    }
}
