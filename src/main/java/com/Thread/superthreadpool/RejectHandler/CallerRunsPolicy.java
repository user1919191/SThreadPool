package com.Thread.superthreadpool.RejectHandler;

import com.Thread.superthreadpool.CommonThreadPool;
import com.Thread.superthreadpool.DynamicThreadPool;
import com.Thread.superthreadpool.EnhancedThreadPool;

/**
 * 调用者运行策略：在调用者线程中执行
 */
public class CallerRunsPolicy implements RejectedExecutionHandler {
        @Override
        public void rejectedExecution(Runnable r, CommonThreadPool executor) {
            if (!executor.isShutdown()) {
                r.run();
            }
        }

        @Override
        public void rejectedExecution(Runnable r, EnhancedThreadPool executor) {
            if (!executor.isShutdown()) {
                r.run();
            }
        }

        @Override
        public void rejectedExecution(Runnable r, DynamicThreadPool executor) {
            if (!executor.isShutdown()) {
                r.run();
            }
        }
    }