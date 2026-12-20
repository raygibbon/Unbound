package org.riftdeck.app;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.Map;

/** Resolves and copies existing global, game and pack controller profiles. */
final class ControllerConfigStore {
    private final Context context;
    private final SharedPreferences global;
    private final String globalName;
    ControllerConfigStore(Context context, SharedPreferences global, String globalName) {
        this.context = context.getApplicationContext(); this.global = global; this.globalName = globalName;
    }
    SharedPreferences profile(String game, String pack) {
        return context.getSharedPreferences("controller." + game + (pack.isEmpty() ? "" : "." + pack), Context.MODE_PRIVATE);
    }
    String activeName(String game, String pack) {
        SharedPreferences gameProfile = profile(game, ""), packProfile = pack.isEmpty() ? null : profile(game, pack);
        int scope = ControllerProfiles.resolve(packProfile != null,
            packProfile != null && packProfile.getBoolean("profile.active", false), gameProfile.getBoolean("profile.active", false));
        return name(game, pack, scope);
    }
    String assignedName(String game, String pack, String component) {
        if (pack.isEmpty()) return activeName(game, pack);
        boolean gameActive = profile(game, "").getBoolean("profile.active", false);
        boolean packActive = profile(game, pack).getBoolean("profile.active", false);
        int inherited = ControllerProfiles.resolve(true, packActive, gameActive);
        String assignment;
        try { assignment = global.getString("pack.controller." + component + "." + game + "." + pack, ""); }
        catch (ClassCastException e) { throw new IllegalStateException("The assigned " + component + " controller profile is invalid."); }
        int scope = ControllerProfiles.resolveAssignment(assignment, inherited, gameActive, packActive);
        if (scope < 0) throw new IllegalStateException("The assigned " + component + " controller profile is unavailable. Choose an existing profile in pack actions.");
        return name(game, pack, scope);
    }
    private String name(String game, String pack, int scope) {
        return scope == ControllerProfiles.PACK ? "controller." + game + "." + pack :
            scope == ControllerProfiles.GAME ? "controller." + game : globalName;
    }
    static void copy(SharedPreferences from, SharedPreferences to) {
        SharedPreferences.Editor edit = to.edit().clear();
        for (Map.Entry<String, ?> entry : from.getAll().entrySet()) {
            String key = entry.getKey(); Object value = entry.getValue();
            if (!key.startsWith("touch.") && !key.startsWith("layout.") && !key.startsWith("menu_layout.") && !key.startsWith("physical.")) continue;
            if (value instanceof Integer) edit.putInt(key, (Integer)value);
            else if (value instanceof Boolean) edit.putBoolean(key, (Boolean)value);
            else if (value instanceof String) edit.putString(key, (String)value);
            else if (value instanceof Float) edit.putFloat(key, (Float)value);
            else if (value instanceof Long) edit.putLong(key, (Long)value);
        }
        edit.putBoolean("profile.active", true).apply();
    }
}
