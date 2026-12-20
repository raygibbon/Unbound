package org.riftdeck.app;

import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.List;

/** Accesses the existing launcher preference schema without changing pack or save identities. */
final class GamePackStore {
    private final SharedPreferences prefs;
    GamePackStore(SharedPreferences prefs) { this.prefs = prefs; }
    java.util.Map<String, ?> snapshot() { return prefs.getAll(); }
    static final class LaunchSelection {
        final String packId;
        final ArrayList<String> mods;
        LaunchSelection(String packId, ArrayList<String> mods) { this.packId = packId; this.mods = mods; }
    }
    /** Reads and validates one consistent preference snapshot before launch. */
    LaunchSelection launchSelection(String base) {
        java.util.Map<String, ?> values = snapshot();
        Object active = values.get("pack.current." + base), ids = values.get("pack.ids." + base);
        if (!GamePackLibrary.validSelection(active, ids))
            throw new IllegalStateException("The selected Game Pack record is invalid or unavailable; its data has been retained and the game was not started.");
        String id = active == null ? "" : (String) active;
        Object mods = values.get(modKey(base, id));
        if (!GamePackLibrary.validMods(mods))
            throw new IllegalStateException("The saved mod selection is invalid; it has been retained and the game was not started.");
        if (!id.isEmpty() && !GamePackLibrary.supportedVersion(values.get("pack.version." + base + "." + id)))
            throw new IllegalStateException("This Game Pack uses an unsupported or invalid version; its data has been retained.");
        return new LaunchSelection(id, ModSelection.decode((String) mods));
    }
    String current(String base) {
        try {
            String id = prefs.getString("pack.current." + base, "");
            return GamePackLibrary.validId(id) && ModSelection.decode(prefs.getString("pack.ids." + base, "")).contains(id) ? id : "";
        } catch (ClassCastException e) { return ""; }
    }
    String name(String base, String id) {
        return id.isEmpty() ? "Default" : prefs.getString("pack.name." + base + "." + id, "Unnamed pack");
    }
    static String modKey(String base, String id) { return "mods." + base + (id.isEmpty() ? "" : "." + id); }
    ArrayList<String> mods(String base, String id) {
        try { return ModSelection.decode(prefs.getString(modKey(base, id), "")); }
        catch (ClassCastException e) { return new ArrayList<>(); }
    }
    void saveMods(String base, String id, List<String> mods, long now) {
        SharedPreferences.Editor edit = prefs.edit();
        if (mods.isEmpty()) edit.remove(modKey(base, id)); else edit.putString(modKey(base, id), ModSelection.encode(mods));
        if (!id.isEmpty()) edit.putInt("pack.version." + base + "." + id, 1).putLong("pack.modified." + base + "." + id, now);
        edit.apply();
    }
    void create(String base, String id, String name, long now) {
        create(base, id, name, java.util.Collections.emptyList(), now);
    }
    void create(String base, String id, String name, List<String> mods, long now) {
        if (!GamePackLibrary.validId(id)) throw new IllegalArgumentException("Invalid pack identity");
        ArrayList<String> ids = ModSelection.decode(prefs.getString("pack.ids." + base, ""));
        if (ids.contains(id)) throw new IllegalArgumentException("Pack already exists");
        ids.add(id);
        prefs.edit().putString("pack.ids." + base, ModSelection.encode(ids))
            .putString("pack.name." + base + "." + id, name).putInt("pack.version." + base + "." + id, 1)
            .putString(modKey(base, id), ModSelection.encode(mods))
            .putString("pack.current." + base, id).putString("selected_pack_tile", id)
            .putLong("pack.created." + base + "." + id, now).putLong("pack.modified." + base + "." + id, now).apply();
    }
    boolean select(String base, String id, boolean selectGame) {
        if (id == null || (!id.isEmpty() && (!GamePackLibrary.validId(id) ||
                !ModSelection.decode(prefs.getString("pack.ids." + base, "")).contains(id)))) return false;
        SharedPreferences.Editor edit = prefs.edit().putString("pack.current." + base, id)
            .putString("selected_pack_tile", id.isEmpty() ? null : id);
        if (selectGame) edit.putString("selected_game", base);
        edit.apply();
        return true;
    }
    String artwork(String id) { return prefs.getString("pack.artwork." + id, "custom"); }
    String description(String base, String id) { return prefs.getString("pack.description." + base + "." + id, ""); }
    String encodedMods(String base, String id) { return prefs.getString(modKey(base, id), ""); }
    void setControllerAssignment(String base, String id, String component, String scope, long now) {
        if (!java.util.Arrays.asList("gameplay", "menu", "physical").contains(component) ||
            !java.util.Arrays.asList("", "global", "game", "pack").contains(scope))
            throw new IllegalArgumentException("Invalid controller assignment");
        String key = "pack.controller." + component + "." + base + "." + id;
        SharedPreferences.Editor edit = prefs.edit();
        if (scope.isEmpty()) edit.remove(key); else edit.putString(key, scope);
        edit.putLong("pack.modified." + base + "." + id, now).apply();
    }
    boolean recordPlayed(String base, String id, long started) {
        if (!GamePackLibrary.validId(id)) return false;
        try {
            if (!ModSelection.decode(prefs.getString("pack.ids." + base, "")).contains(id)) return false;
        } catch (ClassCastException e) { return false; }
        prefs.edit().putLong("pack.last_played." + base + "." + id, started).apply();
        return true;
    }
    void saveDescription(String base, String id, String description, long now) {
        prefs.edit().putString("pack.description." + base + "." + id, description)
            .putLong("pack.modified." + base + "." + id, now).apply();
    }
    void setArtwork(String id, String value) { prefs.edit().putString("pack.artwork." + id, value).apply(); }
    void importPack(String base, String id, String name, List<String> mods) {
        if (!GamePackLibrary.validId(id)) throw new IllegalArgumentException("Invalid pack identity");
        ArrayList<String> ids = ModSelection.decode(prefs.getString("pack.ids." + base, ""));
        if (ids.contains(id)) throw new IllegalArgumentException("Pack already exists");
        ids.add(id);
        prefs.edit().putString("pack.ids." + base, ModSelection.encode(ids))
            .putString("pack.name." + base + "." + id, name).putInt("pack.version." + base + "." + id, 1)
            .putString("pack.current." + base, id).putString(modKey(base, id), ModSelection.encode(mods)).apply();
    }
    void update(String base, String id, String name, List<String> mods, long now) {
        if (!GamePackLibrary.validId(id) || !ModSelection.decode(prefs.getString("pack.ids." + base, "")).contains(id))
            throw new IllegalArgumentException("Pack is unavailable");
        prefs.edit().putString("pack.name." + base + "." + id, name)
            .putString(modKey(base, id), ModSelection.encode(mods))
            .putInt("pack.version." + base + "." + id, 1)
            .putLong("pack.modified." + base + "." + id, now).apply();
    }
    void renameOrDuplicate(String base, String original, String id, String name, boolean duplicate, String sourceMods, long now) {
        String sourceOptions = "options." + base + "." + original;
        SharedPreferences.Editor edit = prefs.edit().putString("pack.name." + base + "." + id, name)
            .putLong("pack.modified." + base + "." + id, now);
        if (duplicate) {
            ArrayList<String> ids = ModSelection.decode(prefs.getString("pack.ids." + base, "")); ids.add(id);
            String destination = "options." + base + "." + id;
            edit.putString("pack.ids." + base, ModSelection.encode(ids)).putString("pack.current." + base, id)
                .putInt("pack.version." + base + "." + id, 1)
                .putString("pack.description." + base + "." + id, original.isEmpty() ? "" : prefs.getString("pack.description." + base + "." + original, ""))
                .putLong("pack.created." + base + "." + id, now).putString(modKey(base, id), sourceMods)
                .putBoolean(destination + ".configured", prefs.getBoolean(sourceOptions + ".configured", false))
                .putInt(destination + ".master", prefs.getInt(sourceOptions + ".master", 50))
                .putInt(destination + ".effects", prefs.getInt(sourceOptions + ".effects", 100))
                .putInt(destination + ".music", prefs.getInt(sourceOptions + ".music", 100))
                .putInt(destination + ".fps", prefs.getInt(sourceOptions + ".fps", 0));
            edit.putString(destination + ".aim_mode", prefs.getString(sourceOptions + ".aim_mode", "inherit"));
            if (prefs.getAll().containsKey(sourceOptions + ".aim_autoaim"))
                edit.putInt(destination + ".aim_autoaim", prefs.getInt(sourceOptions + ".aim_autoaim", 35));
            if (!original.isEmpty()) {
                edit.putString("pack.artwork." + id, prefs.getString("pack.artwork." + original, "custom"));
                for (String component : new String[]{"gameplay", "menu", "physical"}) {
                    String assignment = prefs.getString("pack.controller." + component + "." + base + "." + original, "");
                    if (!assignment.isEmpty()) edit.putString("pack.controller." + component + "." + base + "." + id, assignment);
                }
            }
        }
        edit.putString("selected_pack_tile", id).apply();
    }
    void remove(String base, String id) {
        if (!GamePackLibrary.validId(id) || !id.equals(current(base))) throw new IllegalArgumentException("Pack is not selected");
        ArrayList<String> ids = ModSelection.decode(prefs.getString("pack.ids." + base, "")); ids.remove(id);
        String key = "options." + base + "." + id;
        prefs.edit().putString("pack.ids." + base, ModSelection.encode(ids))
            .remove("pack.name." + base + "." + id).remove(modKey(base, id))
            .remove("pack.version." + base + "." + id).remove("pack.created." + base + "." + id)
            .remove("pack.description." + base + "." + id)
            .remove("pack.controller.gameplay." + base + "." + id).remove("pack.controller.menu." + base + "." + id)
            .remove("pack.controller.physical." + base + "." + id).remove("pack.modified." + base + "." + id)
            .remove("pack.last_played." + base + "." + id).remove("pack.artwork." + id)
            .remove(key + ".configured").remove(key + ".master").remove(key + ".effects").remove(key + ".music")
            .remove(key + ".fps").remove(key + ".aim_mode").remove(key + ".aim_autoaim").remove("pack.current." + base).remove("selected_pack_tile").apply();
    }
}
