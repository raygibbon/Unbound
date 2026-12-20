package org.riftdeck.app;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.security.MessageDigest;
import java.util.ArrayList;
import static org.junit.Assert.assertTrue;

/** Isolated SAF-versus-private-storage launch; does not use a game profile or user save directory. */
public final class StorageABBenchmarkTest {
    private static final String IWAD_NAME = "DOOM2.WAD";
    private static final String MOD_NAME = "brutal22test6.pk3";

    @Test public void runVariant() throws Exception {
        Bundle args = InstrumentationRegistry.getArguments();
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        String benchmark = required(args, "benchmark");
        assertTrue("Invalid benchmark name", benchmark.matches("[A-Za-z0-9._-]{1,48}"));
        String mode = required(args, "storage_mode");
        String iwadUriText = required(args, "iwad_uri");
        String modUriText = required(args, "mod_uri");
        String iwadHash = hashArgument(required(args, "iwad_sha256"));
        String modHash = hashArgument(required(args, "mod_sha256"));
        File root = new File(context.getCacheDir(), "storage-ab/" + benchmark);
        ensureDirectory(root);
        File iwadFile = materializedFile(root, iwadHash, IWAD_NAME);
        File modFile = materializedFile(root, modHash, MOD_NAME);

        if ("prepare".equals(mode)) {
            long start = android.os.SystemClock.elapsedRealtimeNanos();
            iwadFile = PrivateContent.materialize(context, root, Uri.parse(iwadUriText), IWAD_NAME, iwadHash, null);
            modFile = PrivateContent.materialize(context, root, Uri.parse(modUriText), MOD_NAME, modHash, null);
            long elapsed = android.os.SystemClock.elapsedRealtimeNanos() - start;
            Log.i("StorageAB", "benchmark=" + benchmark + " mode=prepare iwad_bytes=" + iwadFile.length() +
                " mod_bytes=" + modFile.length() + " iwad_sha256=" + sha256(iwadFile) +
                " mod_sha256=" + sha256(modFile) + " copy_ns=" + elapsed);
            return;
        }
        assertTrue("storage_mode must be prepare, provider, or private",
            "provider".equals(mode) || "private".equals(mode));
        assertTrue("Run the prepare phase before the A/B launches", iwadFile.isFile() && modFile.isFile());

        String run = required(args, "run");
        assertTrue("Invalid benchmark run name", run.matches("[A-Za-z0-9._-]{1,48}"));
        long duration = Long.parseLong(args.getString("duration_ms", "60000"));
        assertTrue("duration_ms must be at least 8 seconds", duration >= 8000);
        File configSeed = new File(root, "config-seed.ini");
        if (!configSeed.isFile()) {
            File source = new File(context.getFilesDir(), "uzdoom.ini");
            if (source.isFile()) copyFile(source, configSeed);
            else if (!configSeed.createNewFile()) throw new java.io.IOException("Cannot create isolated config seed");
        }
        File runDir = new File(root, "runs/" + run);
        ensureDirectory(runDir);
        File config = new File(runDir, "uzdoom.ini");
        copyFile(configSeed, config);
        File saves = new File(runDir, "saves");
        ensureDirectory(saves);

        Intent intent = new Intent(context, GameActivity.class)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra("session", "storage-ab-" + benchmark + "-" + run)
            .putExtra("storage_trace", true)
            .putExtra("benchmark_keep_screen_on", true)
            .putExtra("config", config.getAbsolutePath())
            .putExtra("saves", saves.getAbsolutePath());
        if ("provider".equals(mode)) {
            intent.putExtra("iwad", IWAD_NAME)
                .putExtra("iwad_uri", iwadUriText)
                .putExtra("iwad_name", IWAD_NAME)
                .putExtra("mods", new String[]{MOD_NAME})
                .putExtra("mod_uris", new String[]{modUriText})
                .putExtra("mod_names", new String[]{MOD_NAME});
        } else {
            intent.putExtra("iwad", iwadFile.getAbsolutePath())
                .putExtra("mods", new String[]{modFile.getAbsolutePath()});
        }
        String map = args.getString("map", "");
        String multithread = args.getString("gl_multithread", "");
        String precache = args.getString("gl_precache", "");
        assertTrue("gl_multithread must be 0 or 1", multithread.isEmpty() || "0".equals(multithread) || "1".equals(multithread));
        assertTrue("gl_precache must be 0 or 1", precache.isEmpty() || "0".equals(precache) || "1".equals(precache));
        ArrayList<String> profileOptions = new ArrayList<>();
        if (!multithread.isEmpty()) {
            profileOptions.add("+gl_multithread");
            profileOptions.add("1".equals(multithread) ? "true" : "false");
        }
        if (!precache.isEmpty()) {
            profileOptions.add("+gl_precache");
            profileOptions.add("1".equals(precache) ? "true" : "false");
        }
        if (!map.isEmpty()) {
            profileOptions.add("+map");
            profileOptions.add(map);
        }
        if (!profileOptions.isEmpty())
            intent.putExtra("profile_options", profileOptions.toArray(new String[0]));
        Log.i("StorageAB", "benchmark=" + benchmark + " mode=" + mode + " run=" + run +
            " config_sha256=" + sha256(config) + " iwad_sha256=" + iwadHash +
            " mod_sha256=" + modHash + " map=" + (map.isEmpty() ? "menu" : map));
        context.startActivity(intent);

        Thread.sleep(8000);
        Log.i("StorageAB", "benchmark=" + benchmark + " mode=" + mode + " run=" + run + " warmup_complete=true");
        Thread.sleep(duration - 8000);
        Log.i("StorageAB", "benchmark=" + benchmark + " mode=" + mode + " run=" + run + " capture_window_complete=true");
    }

    private static void copyFile(File source, File destination) throws Exception {
        try (InputStream input = new FileInputStream(source);
             FileOutputStream output = new FileOutputStream(destination)) {
            byte[] buffer = new byte[64 * 1024];
            int count;
            while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
            output.getFD().sync();
        }
    }

    private static String sha256(File file) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        try (InputStream input = new FileInputStream(file)) {
            byte[] buffer = new byte[1024 * 1024];
            int count;
            while ((count = input.read(buffer)) != -1) digest.update(buffer, 0, count);
        }
        return hex(digest.digest());
    }

    private static String hashArgument(String value) {
        assertTrue("Expected a SHA-256 content fingerprint", value.matches("[0-9a-f]{64}"));
        return value;
    }

    private static String required(Bundle args, String key) {
        String value = args.getString(key);
        assertTrue("Missing instrumentation argument: " + key, value != null && !value.isEmpty());
        return value;
    }

    private static String hex(byte[] bytes) {
        StringBuilder text = new StringBuilder(bytes.length * 2);
        for (byte value : bytes) text.append(String.format(java.util.Locale.ROOT, "%02x", value & 255));
        return text.toString();
    }

    private static void ensureDirectory(File directory) throws java.io.IOException {
        if (!directory.isDirectory() && !directory.mkdirs()) throw new java.io.IOException("Cannot create isolated benchmark directory");
    }

    private static File materializedFile(File root, String hash, String name) {
        return new File(new File(new File(root, "content"), hash), name);
    }
}
