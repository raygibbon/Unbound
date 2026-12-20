package org.riftdeck.app;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;

/** Management of the launch-content cache only; never traverses profiles or the library. */
final class LocalResourceStorage {
    static final class Item {
        final String hash, names;
        final long bytes;
        Item(String hash, String names, long bytes) { this.hash = hash; this.names = names; this.bytes = bytes; }
    }
    private static File content(File root) { return new File(root, "content"); }
    static ArrayList<Item> list(File root) {
        ArrayList<Item> items = new ArrayList<>();
        File[] dirs = content(root).listFiles();
        if (dirs == null) return items;
        for (File dir : dirs) {
            if (!dir.getName().matches("[0-9a-f]{64}") || !dir.isDirectory()) continue;
            try { if (!dir.getCanonicalFile().equals(new File(content(root).getCanonicalFile(), dir.getName()))) continue; }
            catch (IOException e) { continue; }
            File[] files = dir.listFiles(); if (files == null) continue;
            long bytes = 0; ArrayList<String> names = new ArrayList<>();
            for (File file : files) {
                try {
                    if (!file.isFile() || !file.getCanonicalFile().getParentFile().equals(dir.getCanonicalFile())) continue;
                    bytes += file.length();
                    if (!(file.getName().startsWith("copy-") && file.getName().endsWith(".part"))) names.add(file.getName());
                } catch (IOException ignored) { }
            }
            Collections.sort(names);
            items.add(new Item(dir.getName(), names.isEmpty() ? "Incomplete copy" : android.text.TextUtils.join(", ", names), bytes));
        }
        Collections.sort(items, (a, b) -> a.names.compareToIgnoreCase(b.names));
        return items;
    }
    /** Caller must hold EngineLock for the duration of the operation. */
    static void remove(File root, String hash) throws IOException {
        if (hash == null || !hash.matches("[0-9a-f]{64}")) throw new IOException("Invalid content identity");
        File parent = content(root).getCanonicalFile();
        File dir = new File(parent, hash);
        if (!dir.exists()) return;
        if (!dir.getCanonicalFile().equals(dir) || !dir.isDirectory())
            throw new IOException("Invalid private content directory");
        File[] files = dir.listFiles();
        if (files == null) throw new IOException("Cannot list private content");
        for (File file : files) {
            if (!file.isFile() || !file.getCanonicalFile().getParentFile().equals(dir.getCanonicalFile()))
                throw new IOException("Unexpected file in private content directory");
        }
        for (File file : files) if (!file.delete()) throw new IOException("Cannot remove local copy: " + file.getName());
        if (!dir.delete()) throw new IOException("Cannot remove local content directory");
    }
}
