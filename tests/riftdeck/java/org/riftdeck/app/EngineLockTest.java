package org.riftdeck.app;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
public final class EngineLockTest {
    public static void main(String[] args) throws Exception {
        File dir = Files.createTempDirectory("riftdeck-lock-test").toFile();
        try (EngineLock first = EngineLock.acquire(dir, 0)) {
            try { EngineLock.acquire(dir, 0); throw new AssertionError("second session acquired lock"); }
            catch (IOException expected) { }
        }
        try (EngineLock next = EngineLock.acquire(dir, 0)) { }
        System.out.println("PASS: engine session lock excludes concurrent preparation");
    }
}
