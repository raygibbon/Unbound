package org.riftdeck.app;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Read existing per-game pack records without altering or migrating them. */
final class GamePackLibrary {
    static final class Pack {
        final String base, id, name;
        final ArrayList<String> mods;
        final boolean supported;
        Pack(String base, String id, String name, ArrayList<String> mods, boolean supported) {
            this.base = base; this.id = id; this.name = name; this.mods = mods; this.supported = supported;
        }
    }
    private GamePackLibrary() { }
    static boolean validId(String id) {
        return id != null && id.matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
    }
    static ArrayList<Pack> forBase(String base, Map<String, ?> values) {
        ArrayList<Pack> packs = new ArrayList<>();
        Object encoded = values.get("pack.ids." + base);
        if (!(encoded instanceof String)) return packs;
        for (String id : ModSelection.decode((String)encoded)) {
            if (!validId(id)) continue;
            Object name = values.get("pack.name." + base + "." + id);
            Object mods = values.get("mods." + base + "." + id);
            packs.add(new Pack(base, id, name instanceof String && !((String)name).isEmpty() ? (String)name : "Unnamed pack",
                ModSelection.decode(mods instanceof String ? (String)mods : ""),
                (mods == null || mods instanceof String) && supportedVersion(values.get("pack.version." + base + "." + id))));
        }
        return packs;
    }
    static boolean supportedVersion(Object version) {
        return version == null || (version instanceof Integer && ((Integer)version == 0 || (Integer)version == 1));
    }
    static boolean validSelection(Object active, Object ids) {
        if (active == null) return true;
        if (!(active instanceof String)) return false;
        String id = (String)active;
        return id.isEmpty() || (validId(id) && ids instanceof String && ModSelection.decode((String)ids).contains(id));
    }
    static boolean validMods(Object mods) { return mods == null || mods instanceof String; }
    static boolean shown(int filter, boolean pack) {
        return filter == 0 || filter == 3 || filter == 4 || (filter == 1 && !pack) || (filter == 2 && pack);
    }
    static ArrayList<String> missingMods(Pack pack, Set<String> available) {
        ArrayList<String> missing = new ArrayList<>();
        for (String id : pack.mods) if (!available.contains(id)) missing.add(id);
        return missing;
    }
    static ArrayList<String> baseIds(Map<String, ?> values) {
        ArrayList<String> result = new ArrayList<>();
        for (String key : values.keySet()) if (key.startsWith("pack.ids.")) {
            String base = key.substring("pack.ids.".length());
            if (base.matches("[0-9a-f]{64}") && values.get(key) instanceof String) result.add(base);
        }
        java.util.Collections.sort(result);
        return result;
    }
    static int referenceCount(Map<String, ?> values, String identity, boolean baseGame) {
        int count = 0;
        for (String base : baseIds(values)) for (Pack pack : forBase(base, values)) {
            if (baseGame ? base.equals(identity) : referencesMod(pack, identity)) count++;
        }
        return count;
    }
    private static boolean referencesMod(Pack pack, String identity) {
        for (String mod : pack.mods) if (mod.startsWith(identity + "/")) return true;
        return false;
    }
    static String packSaveNamespace(String base, List<String> mods, String id) {
        return ModSelection.packProfileId(base, mods, id);
    }
}
