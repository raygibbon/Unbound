package org.riftdeck.app;

import android.content.Context;
import android.content.SharedPreferences;

/** Presentation preferences are isolated from launch and touch preferences. */
final class AppearanceOptions {
    private final SharedPreferences prefs;
    AppearanceOptions(Context context) { prefs = context.getSharedPreferences("unbound_appearance", Context.MODE_PRIVATE); }
    int get(String key, int fallback, int min, int max) { return Math.max(min, Math.min(max, prefs.getInt(key, fallback))); }
    boolean get(String key, boolean fallback) { return prefs.getBoolean(key, fallback); }
    void put(String key, int value) { prefs.edit().putInt(key, value).apply(); }
    void put(String key, boolean value) { prefs.edit().putBoolean(key, value).apply(); }
    void reset() { prefs.edit().clear().apply(); }
}
