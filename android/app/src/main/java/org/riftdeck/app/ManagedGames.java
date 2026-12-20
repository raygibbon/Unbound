package org.riftdeck.app;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Locale;

final class ManagedGames {
    interface Progress { void update(long bytes) throws IOException; }
    static final class Game {
        final File wad; final WadInfo info; final String hash; final String fingerprint; final String uri; final boolean available;
        Game(File wad, WadInfo info, String hash) { this(wad, info, hash, hash, null, true); }
        Game(File wad, WadInfo info, String hash, String uri, boolean available) {
            this(wad, info, hash, uri == null ? hash : null, uri, available);
        }
        Game(File wad, WadInfo info, String hash, String fingerprint, String uri, boolean available) {
            this.wad = wad; this.info = info; this.hash = hash; this.fingerprint = fingerprint;
            this.uri = uri; this.available = available;
        }
        @Override public String toString() { return info.name + " — " + wad.getName(); }
    }
    private static MessageDigest digest() {
        try { return MessageDigest.getInstance("SHA-256"); }
        catch (NoSuchAlgorithmException e) { throw new AssertionError(e); }
    }
    private static String hex(byte[] bytes) {
        StringBuilder out = new StringBuilder();
        for (byte b : bytes) out.append(String.format(Locale.ROOT, "%02x", b & 255));
        return out.toString();
    }
    static String hash(File file) throws IOException {
        try (InputStream in = new FileInputStream(file)) { return hash(in); }
    }
    static String hash(InputStream in) throws IOException {
        MessageDigest hash = digest(); byte[] buf = new byte[65536]; int n;
        while ((n = in.read(buf)) != -1) {
            if (Thread.currentThread().isInterrupted()) throw new java.io.InterruptedIOException("Content verification cancelled");
            hash.update(buf, 0, n);
        }
        if (Thread.currentThread().isInterrupted()) throw new java.io.InterruptedIOException("Content verification cancelled");
        return hex(hash.digest());
    }
    static boolean supportedName(String name) {
        if (name == null) return false;
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.endsWith(".wad") || lower.endsWith(".iwad") || lower.endsWith(".pk3") || lower.endsWith(".ipk3");
    }
    static boolean supportedModName(String name) {
        if (supportedName(name)) return true;
        if (name == null) return false;
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.endsWith(".deh") || lower.endsWith(".bex");
    }
    static String safeName(String name) throws IOException { return safeName(name, false); }
    private static String safeName(String name, boolean mod) throws IOException {
        if (name == null) throw new IOException("Selected file has no name");
        if (name.equals(".") || name.equals("..") || !(mod ? supportedModName(name) : supportedName(name)))
            throw new IOException(mod ? "Expected a WAD, PK3, DEH or BEX filename" : "Expected a WAD or PK3 game filename");
        if (name.indexOf('/') >= 0 || name.indexOf('\\') >= 0)
            throw new IOException("Filename contains a path separator");
        for (int i = 0; i < name.length(); i++)
            if (Character.isISOControl(name.charAt(i))) throw new IOException("Filename contains a control character");
        if (name.getBytes(StandardCharsets.UTF_8).length > 240) throw new IOException("Filename is too long");
        return name;
    }
    static Game importGame(File root, String original, InputStream in, long expected, Progress progress) throws IOException {
        return importFile(root, original, in, expected, progress, false);
    }
    static Game importMod(File root, String original, InputStream in, long expected, Progress progress) throws IOException {
        return importFile(root, original, in, expected, progress, true);
    }
    private static Game importFile(File root, String original, InputStream in, long expected, Progress progress, boolean mod) throws IOException {
        String name = safeName(original, mod);
        if (!root.isDirectory() && !root.mkdirs()) throw new IOException("Cannot create game library");
        File temp = File.createTempFile("import-", ".tmp", root);
        try {
            MessageDigest digest = digest(); long total = 0; int n; byte[] buf = new byte[65536];
            try (FileOutputStream out = new FileOutputStream(temp)) {
                progress.update(0);
                while ((n = in.read(buf)) != -1) {
                    total += n;
                    if (total > 0xffffffffL || root.getUsableSpace() < n + 16L * 1024 * 1024)
                        throw new IOException("File is too large or storage is full");
                    out.write(buf, 0, n); digest.update(buf, 0, n); progress.update(total);
                }
                out.getFD().sync();
            }
            progress.update(total);
            if (expected >= 0 && expected != total) throw new IOException("Imported size differs from provider size");
            WadInfo info = mod ? WadInfo.readMod(temp, name) : WadInfo.read(temp, name);
            String hash = hex(digest.digest());
            if (!hash.equals(hash(temp))) throw new IOException("Imported file checksum verification failed");
            progress.update(total);
            File dir = new File(root, hash);
            if (!dir.isDirectory() && !dir.mkdir()) throw new IOException("Cannot create game directory");
            File target = new File(dir, name);
            if (target.exists()) {
                if (target.length() != total || !hash.equals(hash(target))) throw new IOException("Existing game file differs; not overwritten");
            } else if (!temp.renameTo(target)) throw new IOException("Cannot save imported game");
            return new Game(target, info, hash);
        } finally { if (temp.exists()) temp.delete(); }
    }
    static final Comparator<Game> INVENTORY_ORDER = Comparator.comparing((Game game) -> game.info.needsBase)
        .thenComparing(Game::toString).thenComparing(game -> game.hash)
        .thenComparing(game -> game.wad.getName())
        .thenComparing(game -> game.uri == null ? "" : game.uri);
    static ArrayList<Game> list(File root) { return list(root, false); }
    static ArrayList<Game> listMods(File root) { return list(root, true); }
    private static ArrayList<Game> list(File root, boolean mod) {
        ArrayList<Game> games = new ArrayList<>();
        checkDiscoveryInterrupted();
        if (!root.exists()) return games;
        File[] dirs = root.listFiles();
        if (dirs == null) throw new IllegalStateException("Cannot enumerate managed content directory: " + root);
        Arrays.sort(dirs, Comparator.comparing(File::getName));
        for (File dir : dirs) {
            checkDiscoveryInterrupted();
            if (!dir.isDirectory() || !dir.getName().matches("[0-9a-f]{64}")) continue;
            File[] files = dir.listFiles();
            if (files == null) throw new IllegalStateException("Cannot enumerate managed content directory: " + dir);
            for (File file : files) {
                checkDiscoveryInterrupted();
                if (file.isFile() && (mod ? supportedModName(file.getName()) : supportedName(file.getName()))) {
                    try { games.add(new Game(file, mod ? WadInfo.readMod(file, file.getName()) : WadInfo.read(file), dir.getName())); } catch (IOException ignored) { }
                }
            }
        }
        checkDiscoveryInterrupted();
        games.sort(INVENTORY_ORDER);
        return games;
    }
    private static void checkDiscoveryInterrupted() {
        if (Thread.currentThread().isInterrupted()) throw new IllegalStateException("Managed content discovery cancelled");
    }
}
