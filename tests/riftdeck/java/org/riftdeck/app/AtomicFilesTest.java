package org.riftdeck.app;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

public final class AtomicFilesTest {
    public static void main(String[] args) throws Exception {
        File dir = Files.createTempDirectory("riftdeck-atomic-test").toFile();
        File target = new File(dir, "resource");
        Files.write(target.toPath(), "old".getBytes(StandardCharsets.UTF_8));
        InputStream broken = new InputStream() {
            int count;
            @Override public int read() throws IOException { if (count++ > 3) throw new IOException("fixture failure"); return 'x'; }
        };
        try { AtomicFiles.copy(broken, target); throw new AssertionError("failure ignored"); } catch (IOException expected) { }
        if (!new String(Files.readAllBytes(target.toPath()), StandardCharsets.UTF_8).equals("old")) throw new AssertionError("original damaged");
        if (dir.list().length != 1) throw new AssertionError("partial file left behind");
        Thread.currentThread().interrupt();
        try { AtomicFiles.copy(new ByteArrayInputStream("cancelled".getBytes(StandardCharsets.UTF_8)), target); throw new AssertionError("interruption ignored"); }
        catch (InterruptedIOException expected) { }
        finally { Thread.interrupted(); }
        if (!new String(Files.readAllBytes(target.toPath()), StandardCharsets.UTF_8).equals("old") || dir.list().length != 1)
            throw new AssertionError("cancelled copy damaged destination or left a temporary file");
        AtomicFiles.copy(new ByteArrayInputStream("new".getBytes(StandardCharsets.UTF_8)), target);
        if (!new String(Files.readAllBytes(target.toPath()), StandardCharsets.UTF_8).equals("new")) throw new AssertionError("replacement failed");
        System.out.println("PASS: atomic resource replacement and failure cleanup");
    }
}
