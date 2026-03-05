package com.Thread.superthreadpool.Entry;

import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * 优先级任务包装类
 */
@Data
@AllArgsConstructor
public class PriorityTask implements Runnable, Comparable<PriorityTask> {

    private final Runnable task;
    private final int priority;
    private final long createTime;
    private final long timeout;

    public PriorityTask(Runnable task, int priority) {
        this(task, priority, System.currentTimeMillis(), 0);
    }

    public PriorityTask(Runnable task, int priority, long timeout) {
        this(task, priority, System.currentTimeMillis(), timeout);
    }

    @Override
    public void run() {
        if (timeout > 0 && System.currentTimeMillis() - createTime > timeout) {
            throw new RuntimeException("Task timeout: " + (System.currentTimeMillis() - createTime) + "ms");
        }
        task.run();
    }

    @Override
    public int compareTo(PriorityTask other) {
        int priorityCompare = Integer.compare(other.priority, this.priority);
        if (priorityCompare != 0) {
            return priorityCompare;
        }
        return Long.compare(this.createTime, other.createTime);
    }

    public boolean isTimeout() {
        return timeout > 0 && System.currentTimeMillis() - createTime > timeout;
    }
}
