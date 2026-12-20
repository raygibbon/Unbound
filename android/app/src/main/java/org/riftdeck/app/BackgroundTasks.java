package org.riftdeck.app;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Lifecycle-owned worker pool for launcher operations. */
final class BackgroundTasks implements AutoCloseable {
    private final ExecutorService workers = Executors.newFixedThreadPool(3);
    void execute(Runnable task) { workers.execute(task); }
    @Override public void close() { workers.shutdownNow(); }
}
