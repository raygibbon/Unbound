package org.riftdeck.app;

/** Coalesces concurrent loads and discards results invalidated while loading. */
final class SnapshotCache<T> {
    interface Loader<T> { T load(); }
    private final Loader<T> loader;
    private long generation;
    private long loadedGeneration = -1;
    private T value;
    private boolean loading;
    SnapshotCache(Loader<T> loader) { this.loader = loader; }
    synchronized T peek() { return value; }
    synchronized void invalidate() { generation++; notifyAll(); }
    T get() {
        for (;;) {
            long target;
            synchronized (this) {
                if (loadedGeneration == generation) return value;
                while (loading) {
                    try { wait(); }
                    catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new IllegalStateException("Library load cancelled", e); }
                    if (loadedGeneration == generation) return value;
                }
                loading = true;
                target = generation;
            }
            T loaded;
            try { loaded = loader.load(); }
            catch (RuntimeException | Error e) {
                synchronized (this) { loading = false; notifyAll(); }
                throw e;
            }
            synchronized (this) {
                loading = false;
                if (target == generation) { value = loaded; loadedGeneration = target; }
                notifyAll();
                if (target == generation) return value;
            }
        }
    }
}
