package org.riftdeck.app;

import android.content.SharedPreferences;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

public final class GamePackStoreHostTest {
    private static final class MemoryPreferences implements SharedPreferences {
        final Map<String, Object> values = new HashMap<>();
        public Map<String, ?> getAll() { return new HashMap<>(values); }
        public String getString(String key, String fallback) { return values.containsKey(key) ? (String) values.get(key) : fallback; }
        public int getInt(String key, int fallback) { return values.containsKey(key) ? (Integer) values.get(key) : fallback; }
        public boolean getBoolean(String key, boolean fallback) { return values.containsKey(key) ? (Boolean) values.get(key) : fallback; }
        public Editor edit() { return new Editor() {
            final Map<String, Object> changes = new HashMap<>();
            public Editor putString(String key, String value) { changes.put(key, value); return this; }
            public Editor putInt(String key, int value) { changes.put(key, value); return this; }
            public Editor putLong(String key, long value) { changes.put(key, value); return this; }
            public Editor putBoolean(String key, boolean value) { changes.put(key, value); return this; }
            public Editor remove(String key) { changes.put(key, null); return this; }
            public void apply() { for (Map.Entry<String, Object> e : changes.entrySet()) {
                if (e.getValue() == null) values.remove(e.getKey()); else values.put(e.getKey(), e.getValue());
            } }
        }; }
    }
    public static void main(String[] args) {
        MemoryPreferences prefs = new MemoryPreferences();
        GamePackStore store = new GamePackStore(prefs);
        ProfileConfigStore profiles = new ProfileConfigStore(prefs);
        String base = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa";
        String first = GamePackLibrary.newPackId();
        String copy = GamePackLibrary.newPackId();
        if (!GamePackLibrary.validId(first) || !GamePackLibrary.validId(copy)) throw new AssertionError("generated ids invalid");
        if (!"+unbound_aim_mode".equals(profiles.arguments(base, first)[0])) throw new AssertionError("unconfigured aiming defaults");
        store.create(base, first, "Original", 1);
        store.saveMods(base, first, Arrays.asList("b/second.pk3", "a/first.wad"), 2);
        store.saveDescription(base, first, "Description", 2);
        store.setArtwork(first, "default");
        store.setControllerAssignment(base, first, "gameplay", "pack", 2);
        if (!"Description".equals(store.description(base, first)) || !"default".equals(store.artwork(first)) ||
            !"pack".equals(prefs.getString("pack.controller.gameplay." + base + "." + first, ""))) throw new AssertionError("pack metadata");
        if (!store.recordPlayed(base, first, 7) || store.recordPlayed(base, copy, 7)) throw new AssertionError("pack play validation");
        Map<String, ?> snapshot = store.snapshot();
        if (!GamePackLibrary.forBase(base, snapshot).get(0).mods.equals(Arrays.asList("b/second.pk3", "a/first.wad")))
            throw new AssertionError("pack snapshot lost mod order");
        profiles.save(base, first, 30, 60, 90, 1);
        profiles.setGlobalAimMode(ProfileOptions.AIM_CLASSIC);
        profiles.save(base, first, 30, 60, 90, 1, ProfileOptions.AIM_FREELOOK);
        profiles.setAutoaimOverride(base, first, 12);
        store.renameOrDuplicate(base, first, copy, "Copy", true, prefs.getString(GamePackStore.modKey(base, first), ""), 3);
        if (!copy.equals(store.current(base))) throw new AssertionError("copy selection");
        if (!store.mods(base, copy).equals(Arrays.asList("b/second.pk3", "a/first.wad"))) throw new AssertionError("mod ordering");
        if (!"0.3".equals(profiles.arguments(base, copy)[1])) throw new AssertionError("profile copied");
        if (!ProfileOptions.AIM_FREELOOK.equals(profiles.resolvedAimMode(base, copy)) || profiles.autoaim(base, copy) != 12)
            throw new AssertionError("aim settings not copied");
        store.remove(base, copy);
        if (!store.mods(base, first).equals(Arrays.asList("b/second.pk3", "a/first.wad"))) throw new AssertionError("original modified");
        if (!store.select(base, first, true) || !base.equals(prefs.getString("selected_game", ""))) throw new AssertionError("selection");
        if (store.select(base, copy, true)) throw new AssertionError("missing pack selected");
        store.importPack(base, copy, "Imported", Arrays.asList("x/mod.pk3"));
        if (!copy.equals(store.current(base)) || !store.mods(base, copy).equals(Arrays.asList("x/mod.pk3"))) throw new AssertionError("import");
        if (!store.select(base, "", true)) throw new AssertionError("base selection failed");
        if (!store.launchSelection(base).packId.isEmpty() || !store.current(base).isEmpty() || prefs.getString("selected_pack_tile", null) != null)
            throw new AssertionError("base selection retained pack");
        if (!store.select(base, copy, true)) throw new AssertionError("imported pack selection failed");
        GamePackStore.LaunchSelection launch = store.launchSelection(base);
        if (!launch.packId.equals(copy) || !launch.mods.equals(Arrays.asList("x/mod.pk3"))) throw new AssertionError("launch snapshot");
        prefs.values.put("pack.version." + base + "." + copy, 99);
        try { store.launchSelection(base); throw new AssertionError("unsupported pack launched"); }
        catch (IllegalStateException expected) { }
        prefs.values.put("pack.version." + base + "." + copy, 1);
        prefs.values.put(GamePackStore.modKey(base, copy), 7);
        try { store.launchSelection(base); throw new AssertionError("corrupt mods launched"); }
        catch (IllegalStateException expected) { }
        prefs.values.put("pack.current." + base, "invalid");
        try { store.launchSelection(base); throw new AssertionError("invalid selection launched"); }
        catch (IllegalStateException expected) { }
        // Regression: builder-generated IDs must be accepted; prefixed IDs must be rejected.
        MemoryPreferences prefs2 = new MemoryPreferences();
        GamePackStore store2 = new GamePackStore(prefs2);
        String base2 = "bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb";
        String builderId = GamePackLibrary.newPackId();
        store2.create(base2, builderId, "Builder Pack", Arrays.asList("m1/mod.pk3", "m2/mod.pk3"), 10);
        store2.update(base2, builderId, "Updated Pack", Arrays.asList("m1/mod.pk3", "m2/mod.pk3"), 11);
        if (!"Updated Pack".equals(store2.name(base2, builderId))) throw new AssertionError("builder update");
        store2.select(base2, builderId, false);
        GamePackStore.LaunchSelection built = store2.launchSelection(base2);
        if (!built.packId.equals(builderId) || !built.mods.equals(Arrays.asList("m1/mod.pk3", "m2/mod.pk3")))
            throw new AssertionError("builder-style create/save/select/launch path failed");
        try { store2.create(base2, "pack-" + java.util.UUID.randomUUID(), "Bad", 12); throw new AssertionError("prefixed id accepted"); }
        catch (IllegalArgumentException expected) { }
        System.out.println("PASS: pack and profile persistence and ordered duplication");
    }
}
