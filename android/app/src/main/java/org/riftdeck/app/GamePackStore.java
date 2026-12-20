package org.riftdeck.app;

import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.List;

/** Accesses the existing launcher preference schema without changing pack or save identities. */
final class GamePackStore {
    private final SharedPreferences prefs;
    GamePackStore(SharedPreferences prefs) { this.prefs = prefs; }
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
        if (!GamePackLibrary.validId(id)) throw new IllegalArgumentException("Invalid pack identity");
        ArrayList<String> ids = ModSelection.decode(prefs.getString("pack.ids." + base, ""));
        if (ids.contains(id)) throw new IllegalArgumentException("Pack already exists");
        ids.add(id);
        prefs.edit().putString("pack.ids." + base, ModSelection.encode(ids))
            .putString("pack.name." + base + "." + id, name).putInt("pack.version." + base + "." + id, 1)
            .putString("pack.current." + base, id).putString("selected_pack_tile", id)
            .putLong("pack.created." + base + "." + id, now).putLong("pack.modified." + base + "." + id, now).apply();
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
            .remove(key + ".fps").remove("pack.current." + base).remove("selected_pack_tile").apply();
    }
}
