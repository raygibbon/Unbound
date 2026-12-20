package org.riftdeck.app;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

public final class SnapshotCacheTest {
    public static void main(String[] args) throws Exception {
        AtomicInteger loads = new AtomicInteger();
        CountDownLatch entered = new CountDownLatch(1), release = new CountDownLatch(1);
        SnapshotCache<Integer> cache = new SnapshotCache<>(() -> {
            int n = loads.incrementAndGet();
            if (n == 1) {
                entered.countDown();
                try { if (!release.await(5, TimeUnit.SECONDS)) throw new AssertionError("timeout"); }
                catch (InterruptedException e) { throw new AssertionError(e); }
            }
            return n;
        });
        AtomicReference<Integer> first = new AtomicReference<>(), second = new AtomicReference<>();
        Thread a = new Thread(() -> first.set(cache.get()));
        Thread b = new Thread(() -> second.set(cache.get()));
        a.start(); if (!entered.await(5, TimeUnit.SECONDS)) throw new AssertionError("load not started");
        b.start(); cache.invalidate(); release.countDown(); a.join(5000); b.join(5000);
        if (a.isAlive() || b.isAlive() || loads.get() != 2 || !Integer.valueOf(2).equals(first.get()) || !Integer.valueOf(2).equals(second.get()))
            throw new AssertionError("stale or duplicate load: " + loads + ", " + first + ", " + second);
        if (cache.get() != 2 || loads.get() != 2) throw new AssertionError("cache miss");
        cache.invalidate(); if (cache.get() != 3 || loads.get() != 3) throw new AssertionError("invalidation");
        AtomicInteger tries = new AtomicInteger();
        SnapshotCache<Integer> retry = new SnapshotCache<>(() -> { if (tries.getAndIncrement() == 0) throw new IllegalStateException("failure"); return 7; });
        try { retry.get(); throw new AssertionError("failure ignored"); } catch (IllegalStateException expected) { }
        if (retry.get() != 7) throw new AssertionError("failure prevented retry");
        System.out.println("PASS: snapshot coalescing, invalidation and retry");
    }
}
