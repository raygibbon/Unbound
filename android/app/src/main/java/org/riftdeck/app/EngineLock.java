package org.riftdeck.app;

import java.io.Closeable;
import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;

/** Cross-process exclusion between resource preparation and an engine session. */
final class EngineLock implements Closeable {
    private final RandomAccessFile file;
    private final FileLock lock;
    private EngineLock(RandomAccessFile file, FileLock lock) { this.file = file; this.lock = lock; }
    static EngineLock acquire(File directory, long timeoutMs) throws IOException {
        RandomAccessFile file = new RandomAccessFile(new File(directory, "engine-session.lock"), "rw");
        long deadline = System.nanoTime() + timeoutMs * 1000000L;
        try {
            do {
                FileLock lock = null;
                try { lock = file.getChannel().tryLock(); } catch (OverlappingFileLockException ignored) { }
                if (lock != null) return new EngineLock(file, lock);
                if (System.nanoTime() >= deadline) break;
                try { Thread.sleep(100); } catch (InterruptedException e) {
                    Thread.currentThread().interrupt(); throw new IOException("Engine wait interrupted", e);
                }
            } while (true);
            throw new IOException("Previous game is still shutting down; try again");
        } catch (IOException | RuntimeException e) { file.close(); throw e; }
    }
    @Override public void close() throws IOException { try { lock.release(); } finally { file.close(); } }
}
