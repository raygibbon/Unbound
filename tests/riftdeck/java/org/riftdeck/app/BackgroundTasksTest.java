package org.riftdeck.app;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

public final class BackgroundTasksTest {
    public static void main(String[] args) throws Exception {
        BackgroundTasks tasks = new BackgroundTasks();
        CountDownLatch started = new CountDownLatch(3), interrupted = new CountDownLatch(3);
        AtomicInteger queuedRan = new AtomicInteger();
        for (int i = 0; i < 3; i++) tasks.execute(() -> {
            started.countDown();
            try { new CountDownLatch(1).await(); }
            catch (InterruptedException e) { interrupted.countDown(); Thread.currentThread().interrupt(); }
        });
        if (!started.await(5, TimeUnit.SECONDS)) throw new AssertionError("workers did not start");
        tasks.execute(queuedRan::incrementAndGet);
        tasks.close();
        if (!interrupted.await(5, TimeUnit.SECONDS)) throw new AssertionError("active workers not interrupted");
        if (queuedRan.get() != 0) throw new AssertionError("queued work ran after close");
        System.out.println("PASS: bounded background work and lifecycle cancellation");
    }
}
