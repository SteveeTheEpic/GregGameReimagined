package de.stevee.API.Scheduler;

import java.util.concurrent.*;

public class Scheduler {
    public static final Scheduler scheduler = new Scheduler();
    private final ScheduledExecutorService executor = Executors.newScheduledThreadPool(2);

    public void execute(Runnable task) { executor.execute(task); }
    public void executeAfter(Runnable task, long delay, TimeUnit unit) { executor.schedule(task, delay, unit); }
    public Future<?> executeAtFixedRate(Runnable task, long initialDelay, long period, TimeUnit unit) {
        return executor.scheduleAtFixedRate(task, initialDelay, period, unit);
    }
    public ScheduledFuture<?> executeWithFixedDelay(Runnable task, long initialDelay, long delay, TimeUnit unit) {
        return executor.scheduleWithFixedDelay(task, initialDelay, delay, unit);
    }
    public void shutdown() {
        executor.shutdown();
        try {
            if (!executor.awaitTermination(5, TimeUnit.SECONDS)) executor.shutdownNow();
        } catch (InterruptedException exception) {
            executor.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }
    public boolean isTerminated() { return executor.isTerminated(); }
}
