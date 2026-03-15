package com.Thread.superthreadpool.Entry;

import lombok.extern.slf4j.Slf4j;

import java.util.concurrent.*;

/**
 * 支持超时控制的任务包装类
 */
@Slf4j
public class TimeoutTask<V> implements Callable<V>, Runnable {

    private final Callable<V> callable;
    private final Runnable runnable;
    private final long timeout;
    private final TimeUnit timeUnit;
    private final CompletableFuture<V> future;
    private volatile boolean cancelled = false;
    private volatile Thread executingThread;

    public TimeoutTask(Callable<V> callable, long timeout, TimeUnit timeUnit) {
        this.callable = callable;
        this.runnable = null;
        this.timeout = timeout;
        this.timeUnit = timeUnit;
        this.future = new CompletableFuture<>();
    }

    public TimeoutTask(Runnable runnable, long timeout, TimeUnit timeUnit) {
        this.callable = null;
        this.runnable = runnable;
        this.timeout = timeout;
        this.timeUnit = timeUnit;
        this.future = new CompletableFuture<>();
    }

    @Override
    public V call() throws Exception {
        executingThread = Thread.currentThread();
        
        if (cancelled) {
            throw new CancellationException("Task was cancelled before execution");
        }

        ScheduledExecutorService timeoutExecutor = Executors.newSingleThreadScheduledExecutor();
        ScheduledFuture<?> timeoutFuture = timeoutExecutor.schedule(() -> {
            if (!future.isDone()) {
                log.warn("Task timeout after {} {}, cancelling...", timeout, timeUnit);
                cancel();
            }
        }, timeout, timeUnit);

        try {
            V result;
            if (callable != null) {
                result = callable.call();
            } else {
                runnable.run();
                result = null;
            }
            
            timeoutFuture.cancel(false);
            future.complete(result);
            return result;
        } catch (Exception e) {
            timeoutFuture.cancel(false);
            future.completeExceptionally(e);
            throw e;
        } finally {
            timeoutExecutor.shutdown();
            executingThread = null;
        }
    }

    @Override
    public void run() {
        try {
            call();
        } catch (Exception e) {
            log.error("Task execution failed", e);
        }
    }

    public boolean cancel() {
        cancelled = true;
        if (executingThread != null) {
            executingThread.interrupt();
        }
        return future.cancel(true);
    }

    public CompletableFuture<V> getFuture() {
        return future;
    }

    public boolean isCancelled() {
        return cancelled || future.isCancelled();
    }

    public boolean isDone() {
        return future.isDone();
    }
}
