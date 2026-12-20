package org.riftdeck.app;

import android.content.SharedPreferences;

/** Existing per-pack audio and frame-cap preferences, without changing their schema. */
final class ProfileConfigStore {
    private final SharedPreferences prefs;
    ProfileConfigStore(SharedPreferences prefs) { this.prefs = prefs; }
    static String key(String base, String pack) { return "options." + base + "." + pack; }
    String globalAimMode() { return ProfileOptions.AIM_FREELOOK.equals(prefs.getString("aim.mode", ProfileOptions.AIM_CLASSIC)) ? ProfileOptions.AIM_FREELOOK : ProfileOptions.AIM_CLASSIC; }
    void setGlobalAimMode(String mode) { prefs.edit().putString("aim.mode", ProfileOptions.AIM_FREELOOK.equals(mode) ? ProfileOptions.AIM_FREELOOK : ProfileOptions.AIM_CLASSIC).apply(); }
    String aimMode(String base, String pack) { return ProfileOptions.normalizeAimMode(prefs.getString(key(base, pack) + ".aim_mode", ProfileOptions.AIM_INHERIT)); }
    String resolvedAimMode(String base, String pack) { return ProfileOptions.resolveAimMode(globalAimMode(), aimMode(base, pack)); }
    boolean classicAim(String base, String pack) { return ProfileOptions.AIM_CLASSIC.equals(resolvedAimMode(base, pack)); }
    int globalAutoaim() { return Math.max(0, Math.min(35, prefs.getInt("aim.autoaim", 35))); }
    void setGlobalAutoaim(int value) { prefs.edit().putInt("aim.autoaim", Math.max(0, Math.min(35, value))).apply(); }
    int autoaim(String base, String pack) { return Math.max(0, Math.min(35, prefs.getInt(key(base, pack) + ".aim_autoaim", globalAutoaim()))); }
    boolean hasAutoaimOverride(String base, String pack) { return prefs.getAll().containsKey(key(base, pack) + ".aim_autoaim"); }
    void setAutoaimOverride(String base, String pack, Integer value) {
        SharedPreferences.Editor edit = prefs.edit(); String setting = key(base, pack) + ".aim_autoaim";
        if (value == null) edit.remove(setting); else edit.putInt(setting, Math.max(0, Math.min(35, value)));
        edit.apply();
    }
    String[] arguments(String base, String pack) {
        String key = key(base, pack);
        String aim = resolvedAimMode(base, pack);
        if (!prefs.getBoolean(key + ".configured", false)) return ProfileOptions.aimArguments(aim, autoaim(base, pack));
        return ProfileOptions.arguments(prefs.getInt(key + ".master", 50), prefs.getInt(key + ".effects", 100),
            prefs.getInt(key + ".music", 100), prefs.getInt(key + ".fps", 0), aim, autoaim(base, pack));
    }
    void save(String base, String pack, int master, int effects, int music, int fps) {
        save(base, pack, master, effects, music, fps, aimMode(base, pack));
    }
    void save(String base, String pack, int master, int effects, int music, int fps, String aimMode) {
        String key = key(base, pack);
        prefs.edit().putBoolean(key + ".configured", true).putInt(key + ".master", master)
            .putInt(key + ".effects", effects).putInt(key + ".music", music).putInt(key + ".fps", fps)
            .putString(key + ".aim_mode", ProfileOptions.normalizeAimMode(aimMode)).apply();
    }
}
