package org.riftdeck.app;

import android.os.Bundle;
import org.libsdl.app.SDLActivity;

/**
 * SDL engine activity.
 *
 * Touchscreen controls are provided natively by the RiftDeck touch overlay
 * (src/riftdeck/rift_touch.cpp) rendered on UZDoom's own 2D renderer, not by
 * Android Views. Removing Java on-screen buttons lets SDL deliver full
 * multitouch (SDL_FINGERDOWN/MOTION/UP) to the native event pump. SDL2
 * synthetic touch->mouse events are disabled/filtered natively.
 */
public final class GameActivity extends SDLActivity {
    // Keep the cross-process lock alive until this dedicated engine process
    // exits; a fresh native process is required for every engine session.
    private EngineLock engineLock;
    private String session;
    private DocumentSession documents;
    private boolean traceStorage;
    private long packStartMs;
    private String documentIwad;
    private String[] documentMods;
    private String startupError;
    private String[] launchArguments;
    private volatile String savedTouchProfile;
    /** Called from the native SDL thread before it exits after a fatal error. */
    public void reportNativeFatal(String detail) {
        android.util.Log.e("RiftDeck", "session=" + session + " phase=FAILED: " + detail);
        setResult(RESULT_CANCELED, new android.content.Intent().putExtra("engine_error", detail));
    }
    private android.content.Intent successfulResult(String touchProfile) {
        android.content.Intent result = new android.content.Intent();
        String pack = getIntent().getStringExtra("launched_pack_id"), base = getIntent().getStringExtra("launched_pack_base");
        if (pack != null && base != null) result.putExtra("launched_pack_id", pack).putExtra("launched_pack_base", base).putExtra("pack_start_ms", packStartMs);
        String profile = touchProfile != null ? touchProfile : savedTouchProfile;
        if (profile != null) result.putExtra("touch_profile_name", profile);
        return result;
    }
    /** Persist the explicit in-game choice to the game or pack used by this session. */
    public void saveQuickAimSettings(int mode, float autoaim, boolean modeChanged, boolean autoaimChanged, boolean notify) {
        String base = getIntent().getStringExtra("launched_pack_base");
        String pack = getIntent().getStringExtra("launched_pack_id");
        java.util.Map<String, Object> changes;
        try { changes = QuickAimSettings.changes(base, pack, mode, autoaim, modeChanged, autoaimChanged); }
        catch (IllegalArgumentException e) {
            if (notify) runOnUiThread(() -> android.widget.Toast.makeText(this, "Aiming profile unavailable", android.widget.Toast.LENGTH_SHORT).show());
            return;
        }
        if (changes.isEmpty()) return;
        android.content.SharedPreferences.Editor edit = getSharedPreferences("LauncherActivity", MODE_MULTI_PROCESS).edit();
        for (java.util.Map.Entry<String, Object> entry : changes.entrySet()) {
            if (entry.getValue() instanceof String) edit.putString(entry.getKey(), (String) entry.getValue());
            else edit.putInt(entry.getKey(), (Integer) entry.getValue());
        }
        boolean saved = edit.commit();
        if (saved) setResult(RESULT_OK, successfulResult(null));
        if (notify || !saved) runOnUiThread(() -> android.widget.Toast.makeText(this, saved ? "Aiming settings saved" : "Could not save aiming settings", android.widget.Toast.LENGTH_SHORT).show());
    }
    /** Save only after an explicit in-game action, to the profile used at launch. */
    public void saveQuickTouchSettings(float opacity, float size, float sensitivity) {
        String name = getIntent().getStringExtra("touch_profile_name");
        if (name == null || !(name.equals("LauncherActivity") || name.matches("controller\\.[0-9a-f]+(?:\\.[0-9a-f-]+)?"))) {
            runOnUiThread(() -> android.widget.Toast.makeText(this, "Touch profile unavailable", android.widget.Toast.LENGTH_SHORT).show());
            return;
        }
        android.content.SharedPreferences prefs = getSharedPreferences(name, MODE_PRIVATE);
        java.util.Map<String, Integer> changes;
        try { changes = QuickTouchSettings.changes(opacity, size, sensitivity,
            prefs.getInt("touch.opacity", 35), prefs.getInt("touch.size", 100), prefs.getInt("touch.sensitivity", 100)); }
        catch (IllegalArgumentException e) { return; }
        if (changes.isEmpty()) {
            runOnUiThread(() -> android.widget.Toast.makeText(this, "Touch settings unchanged", android.widget.Toast.LENGTH_SHORT).show());
            return;
        }
        android.content.SharedPreferences.Editor edit = prefs.edit();
        for (java.util.Map.Entry<String, Integer> entry : changes.entrySet()) edit.putInt(entry.getKey(), entry.getValue());
        boolean saved = edit.commit();
        if (saved) { savedTouchProfile = name; setResult(RESULT_OK, successfulResult(name)); }
        runOnUiThread(() -> android.widget.Toast.makeText(this, saved ? "Touch settings saved" : "Could not save touch settings", android.widget.Toast.LENGTH_SHORT).show());
    }
    @Override protected void onCreate(Bundle state) {
        packStartMs = System.currentTimeMillis();
        setResult(RESULT_OK, successfulResult(null));
        try { engineLock = EngineLock.acquire(getFilesDir(), 1000); }
        catch (java.io.IOException e) { startupError = "Cannot start engine: " + e.getMessage(); }
        session = getIntent().getStringExtra("session");
        traceStorage = getIntent().getBooleanExtra("storage_trace", false);
        if (getIntent().getBooleanExtra("benchmark_keep_screen_on", false))
            getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        android.util.Log.i("RiftDeck", "session=" + session + " phase=INITIALIZING pid=" + android.os.Process.myPid());
        try {
            System.loadLibrary("sndfile");
            android.util.Log.i("RiftDeck", "session=" + session + " audio decoder libsndfile loaded");
        } catch (UnsatisfiedLinkError error) {
            android.util.Log.e("RiftDeck", "session=" + session + " audio decoder libsndfile unavailable: " + error.getMessage());
        }
        String documentError = null;
        try {
            if (startupError != null) throw new java.io.IOException(startupError);
            String iwadUri = getIntent().getStringExtra("iwad_uri");
            String[] modUris = getIntent().getStringArrayExtra("mod_uris");
            if (iwadUri != null || modUris != null) {
                String[] paths = getIntent().getStringArrayExtra("mods");
                String[] names = getIntent().getStringArrayExtra("mod_names");
                if (modUris != null && (paths == null || names == null || paths.length != modUris.length || names.length != modUris.length))
                    throw new java.io.IOException("Invalid document launch specification");
                documents = new DocumentSession(getContentResolver(), getCacheDir(), traceStorage, session);
                if (iwadUri != null)
                    documentIwad = documents.open(android.net.Uri.parse(iwadUri), getIntent().getStringExtra("iwad_name"));
                if (modUris != null) {
                    documentMods = paths.clone();
                    for (int i = 0; i < modUris.length; i++)
                        if (modUris[i] != null && !modUris[i].isEmpty())
                            documentMods[i] = documents.open(android.net.Uri.parse(modUris[i]), names[i]);
                }
            }
        } catch (Exception e) {
            documentError = e.getMessage() == null ? e.toString() : e.getMessage();
            if (startupError == null) startupError = "Cannot open content: " + documentError;
        }
        if (startupError == null) {
            try {
                String iwad = documentIwad != null ? documentIwad : getIntent().getStringExtra("iwad");
                String[] mods = documentMods != null ? documentMods : getIntent().getStringArrayExtra("mods");
                launchArguments = EngineArguments.build(iwad, mods, getIntent().getStringExtra("config"),
                    getIntent().getStringExtra("saves"), getIntent().getStringArrayExtra("touch_options"),
                    getIntent().getStringArrayExtra("profile_options"));
            } catch (RuntimeException | LinkageError e) {
                startupError = "Invalid engine launch: " + (e.getMessage() == null ? e.toString() : e.getMessage());
            }
        }
        super.onCreate(state);
        if (startupError != null || SDLActivity.mBrokenLibraries) {
            reportNativeFatal(startupError != null ? startupError : "Unable to initialize engine libraries; check the installation and try again.");
            finish();
        }
    }
    @Override public void loadLibraries() {
        if (startupError != null) throw new IllegalStateException(startupError);
        try { super.loadLibraries(); }
        catch (UnsatisfiedLinkError | RuntimeException e) {
            startupError = "Unable to load engine libraries: " + (e.getMessage() == null ? e.toString() : e.getMessage());
            throw e;
        }
    }
    @Override protected void onDestroy() {
        android.util.Log.i("RiftDeck", "session=" + session + " phase=STOPPING pid=" + android.os.Process.myPid());
        super.onDestroy();
        if (documents != null) documents.close();
        android.util.Log.i("RiftDeck", "session=" + session + " phase=EXITED pid=" + android.os.Process.myPid());
        android.os.Process.killProcess(android.os.Process.myPid());
    }
    /** Called by the native filesystem for independent provider-backed opens. */
    public int openDocumentFile(byte[] path) {
        return documents == null ? -2 : documents.openDescriptor(new String(path, java.nio.charset.StandardCharsets.UTF_8));
    }
    @Override public void setOrientationBis(int w, int h, boolean resizable, String hint) {
        super.setOrientationBis(w, h, resizable, "LandscapeLeft LandscapeRight");
    }
    @Override protected String[] getLibraries() { return new String[]{"SDL2", "openal", "main"}; }
    @Override protected String[] getArguments() {
        android.util.Log.i("RiftDeck", "session=" + session + " effective launch arguments=" + java.util.Arrays.toString(launchArguments));
        return launchArguments;
    }
    @Override protected void onPause() {
        // release all held touch/controller input before backgrounding
        super.onPause();
    }
}
