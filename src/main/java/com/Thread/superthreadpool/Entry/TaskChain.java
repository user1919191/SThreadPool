package com.Thread.superthreadpool.Entry;

import com.Thread.superthreadpool.EnhancedThreadPool;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

/**
 * 任务链式执行支持
 */
@Slf4j
public class TaskChain<T> {

    private final EnhancedThreadPool threadPool;
    private CompletableFuture<T> currentFuture;

    public TaskChain(EnhancedThreadPool threadPool, CompletableFuture<T> initialFuture) {
        this.threadPool = threadPool;
        this.currentFuture = initialFuture;
    }

    /**
     * 链式执行下一个任务
     */
    public <U> TaskChain<U> thenApply(Function<T, U> function) {
        CompletableFuture<U> nextFuture = currentFuture.thenApplyAsync(function, 
            runnable -> threadPool.execute(runnable));
        return new TaskChain<>(threadPool, nextFuture);
    }

    /**
     * 链式执行下一个任务（无返回值）
     */
    public TaskChain<Void> thenAccept(java.util.function.Consumer<T> consumer) {
        CompletableFuture<Void> nextFuture = currentFuture.thenAcceptAsync(consumer,
            runnable -> threadPool.execute(runnable));
        return new TaskChain<>(threadPool, nextFuture);
    }

    /**
     * 链式执行下一个任务（忽略前一个结果）
     */
    public TaskChain<Void> thenRun(Runnable runnable) {
        CompletableFuture<Void> nextFuture = currentFuture.thenRunAsync(runnable,
            r -> threadPool.execute(r));
        return new TaskChain<>(threadPool, nextFuture);
    }

    /**
     * 组合两个任务
     */
    public <U, V> TaskChain<V> thenCombine(CompletableFuture<U> other, 
                                            java.util.function.BiFunction<T, U, V> combiner) {
        CompletableFuture<V> nextFuture = currentFuture.thenCombineAsync(other, combiner,
            runnable -> threadPool.execute(runnable));
        return new TaskChain<>(threadPool, nextFuture);
    }

    /**
     * 异常处理
     */
    public TaskChain<T> exceptionally(Function<Throwable, T> handler) {
        CompletableFuture<T> nextFuture = currentFuture.exceptionally(handler);
        return new TaskChain<>(threadPool, nextFuture);
    }

    /**
     * 获取结果
     */
    public T get() throws Exception {
        return currentFuture.get();
    }

    /**
     * 获取结果（带超时）
     */
    public T get(long timeout, TimeUnit unit) throws Exception {
        return currentFuture.get(timeout, unit);
    }

    /**
     * 获取CompletableFuture
     */
    public CompletableFuture<T> getFuture() {
        return currentFuture;
    }

    /**
     * 批量提交任务并收集结果
     */
    public static <T> CompletableFuture<List<T>> submitAll(
            EnhancedThreadPool threadPool, 
            List<java.util.concurrent.Callable<T>> tasks) {
        
        List<CompletableFuture<T>> futures = new ArrayList<>();
        
        for (java.util.concurrent.Callable<T> task : tasks) {
            CompletableFuture<T> future = CompletableFuture.supplyAsync(() -> {
                try {
                    return task.call();
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            }, runnable -> threadPool.execute(runnable));
            
            futures.add(future);
        }

        return CompletableFuture.allOf(futures.toArray(new CompletableFuture[0]))
            .thenApply(v -> {
                List<T> results = new ArrayList<>();
                for (CompletableFuture<T> future : futures) {
                    try {
                        results.add(future.get());
                    } catch (Exception e) {
                        log.error("Failed to get task result", e);
                        results.add(null);
                    }
                }
                return results;
            });
    }
}
