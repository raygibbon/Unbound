package org.riftdeck.app;

import android.content.SharedPreferences;

/** Existing per-pack audio and frame-cap preferences, without changing their schema. */
final class ProfileConfigStore {
    private final SharedPreferences prefs;
    ProfileConfigStore(SharedPreferences prefs) { this.prefs = prefs; }
    static String key(String base, String pack) { return "options." + base + "." + pack; }
    String[] arguments(String base, String pack) {
        String key = key(base, pack);
        if (!prefs.getBoolean(key + ".configured", false)) return new String[0];
        return ProfileOptions.arguments(prefs.getInt(key + ".master", 50), prefs.getInt(key + ".effects", 100),
            prefs.getInt(key + ".music", 100), prefs.getInt(key + ".fps", 0));
    }
    void save(String base, String pack, int master, int effects, int music, int fps) {
        String key = key(base, pack);
        prefs.edit().putBoolean(key + ".configured", true).putInt(key + ".master", master)
            .putInt(key + ".effects", effects).putInt(key + ".music", music).putInt(key + ".fps", fps).apply();
    }
}
