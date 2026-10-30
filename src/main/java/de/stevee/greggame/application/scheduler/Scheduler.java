package de.stevee.greggame.application.scheduler;

import java.util.concurrent.*;

public class Scheduler {
    public static final Scheduler scheduler = new Scheduler();
    private final ScheduledExecutorService executor = Executors.newScheduledThreadPool(2);

    public void executeWithFixedDelay(Runnable task, long initialDelay, long delay, TimeUnit unit) {
        executor.scheduleWithFixedDelay(task, initialDelay, delay, unit);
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
}
