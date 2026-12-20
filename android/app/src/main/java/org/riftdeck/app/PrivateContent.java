package org.riftdeck.app;

import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.StatFs;
import android.provider.OpenableColumns;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/** Verified, content-addressed local copies of selected documents; never indexes them as library items. */
final class PrivateContent {
    static final long MIN_FREE_BYTES = 64L * 1024 * 1024;
    interface Progress { void update(String name, long done, long total, boolean verifying); }
    interface Source { Uri resolve() throws IOException; }

    static File forLaunch(Context context, File root, String name, String expectedHash,
                          Source source, Progress progress) throws IOException {
        File local = verifiedCopy(root, name, expectedHash, progress);
        if (local != null) return local;
        return materialize(context, root, source.resolve(), name, expectedHash, progress);
    }

    static File materialize(Context context, File root, Uri uri, String name, String expectedHash,
                            Progress progress) throws IOException {
        if (uri == null || !"content".equals(uri.getScheme())) throw new IOException("Expected a content document URI");
        File target = target(root, name, expectedHash);
        File dir = target.getParentFile();
        File verified = verifiedCopy(root, name, expectedHash, progress);
        if (verified != null) return verified;
        long size = documentSize(context, uri);
        if (!dir.isDirectory() && !dir.mkdirs() && !dir.isDirectory()) throw new IOException("Cannot create private content directory");
        checkSpace(root, size);
        File temporary = File.createTempFile("copy-", ".part", dir);
        try {
            MessageDigest digest = digest();
            long bytes = 0;
            try (InputStream input = context.getContentResolver().openInputStream(uri);
                 FileOutputStream output = new FileOutputStream(temporary)) {
                if (input == null) throw new IOException("Provider returned no document stream for " + name);
                byte[] buffer = new byte[1024 * 1024];
                int count;
                while ((count = input.read(buffer)) != -1) {
                    if (Thread.currentThread().isInterrupted()) throw new java.io.InterruptedIOException("Content copy cancelled");
                    if (count == 0) continue;
                    checkSpace(root, count);
                    output.write(buffer, 0, count);
                    digest.update(buffer, 0, count);
                    bytes += count;
                    if (progress != null) progress.update(name, bytes, size, false);
                }
                output.getFD().sync();
            }
            if (Thread.currentThread().isInterrupted()) throw new java.io.InterruptedIOException("Content copy cancelled");
            if (bytes != size) throw new IOException("Source size changed for " + name);
            if (!expectedHash.equals(hex(digest.digest()))) throw new IOException("Source content fingerprint changed for " + name);
            if (!temporary.renameTo(target)) throw new IOException("Cannot finalize private copy of " + name);
            return target;
        } finally { if (temporary.exists()) temporary.delete(); }
    }

    private static File target(File root, String name, String expectedHash) throws IOException {
        if (name == null || name.isEmpty() || name.equals(".") || name.equals("..") ||
                name.indexOf('/') >= 0 || name.indexOf('\\') >= 0 || name.indexOf('\0') >= 0)
            throw new IOException("Invalid content name");
        if (expectedHash == null || !expectedHash.matches("[0-9a-f]{64}"))
            throw new IOException("Content has no verified SHA-256 fingerprint");
        return new File(new File(new File(root, "content"), expectedHash), name);
    }

    /** A positive UI hint only; callers must verify the bytes before launch. */
    static boolean hasLocalCopy(File root, String name, String expectedHash) {
        try {
            File requested = target(root, name, expectedHash);
            if (requested.isFile()) return true;
            File[] files = requested.getParentFile().listFiles();
            if (files != null) for (File file : files) if (isContent(file)) return true;
            return false;
        }
        catch (IOException e) { return false; }
    }

    static File verifiedCopy(File root, String name, String expectedHash, Progress progress) throws IOException {
        File requested = target(root, name, expectedHash);
        File[] files = requested.getParentFile().listFiles();
        if (files == null) return null;
        File verified = null;
        if (requested.isFile() && expectedHash.equals(hash(requested, name, progress))) verified = requested;
        if (verified == null) {
            for (File file : files) {
                if (!isContent(file) || file.equals(requested)) continue;
                if (expectedHash.equals(hash(file, file.getName(), progress))) { verified = file; break; }
            }
        }
        if (verified == null) return null;
        // The launcher holds EngineLock during this migration. Delete only
        // duplicate local cache files whose contents have both been verified.
        for (File file : files) {
            if (!isContent(file) || file.equals(verified)) continue;
            if (expectedHash.equals(hash(file, file.getName(), progress)) && !file.delete())
                throw new IOException("Cannot remove duplicate private copy of " + file.getName());
        }
        return verified;
    }

    private static boolean isContent(File file) {
        String name = file.getName();
        return file.isFile() && !(name.startsWith("copy-") && name.endsWith(".part")) &&
            !(name.startsWith("link-") && name.endsWith(".part"));
    }

    static long documentSize(Context context, Uri uri) throws IOException {
        try (Cursor cursor = context.getContentResolver().query(uri, new String[]{OpenableColumns.SIZE}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int column = cursor.getColumnIndex(OpenableColumns.SIZE);
                if (column >= 0 && !cursor.isNull(column) && cursor.getLong(column) >= 0) return cursor.getLong(column);
            }
        }
        throw new IOException("Storage provider did not report a document size");
    }

    private static void checkSpace(File root, long required) throws IOException {
        long available = new StatFs(root.getAbsolutePath()).getAvailableBytes();
        if (required < 0 || available < required || available - required < MIN_FREE_BYTES)
            throw new IOException("Insufficient private storage for content and 64 MiB reserve");
    }
    private static String hash(File file, String name, Progress progress) throws IOException {
        MessageDigest digest = digest(); long bytes = 0;
        try (InputStream input = new FileInputStream(file)) {
            byte[] buffer = new byte[1024 * 1024]; int count;
            while ((count = input.read(buffer)) != -1) {
                if (Thread.currentThread().isInterrupted()) throw new java.io.InterruptedIOException("Content verification cancelled");
                digest.update(buffer, 0, count); bytes += count;
                if (progress != null) progress.update(name, bytes, file.length(), true);
            }
        }
        if (Thread.currentThread().isInterrupted()) throw new java.io.InterruptedIOException("Content verification cancelled");
        return hex(digest.digest());
    }
    private static MessageDigest digest() throws IOException {
        try { return MessageDigest.getInstance("SHA-256"); }
        catch (NoSuchAlgorithmException e) { throw new IOException("SHA-256 is unavailable", e); }
    }
    private static String hex(byte[] bytes) {
        StringBuilder result = new StringBuilder(bytes.length * 2);
        for (byte value : bytes) result.append(String.format(java.util.Locale.ROOT, "%02x", value & 255));
        return result.toString();
    }
}
