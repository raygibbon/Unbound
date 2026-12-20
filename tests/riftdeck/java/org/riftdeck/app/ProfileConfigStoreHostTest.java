package org.riftdeck.app;

import android.content.SharedPreferences;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

public final class ProfileConfigStoreHostTest {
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
            public Editor clear() { values.clear(); return this; }
            public boolean commit() { apply(); return true; }
            public void apply() { for (Map.Entry<String, Object> e : changes.entrySet()) { if (e.getValue() == null) values.remove(e.getKey()); else values.put(e.getKey(), e.getValue()); } }
        }; }
        public boolean contains(String key) { return values.containsKey(key); }
        public long getLong(String key, long fallback) { return values.containsKey(key) ? (Long) values.get(key) : fallback; }
        public float getFloat(String key, float fallback) { return values.containsKey(key) ? (Float) values.get(key) : fallback; }
        public java.util.Set<String> getStringSet(String key, java.util.Set<String> fallback) { return fallback; }
        public void registerOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l) { }
        public void unregisterOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l) { }
    }

    public static void main(String[] args) {
        MemoryPreferences prefs = new MemoryPreferences();
        ProfileConfigStore store = new ProfileConfigStore(prefs);
        String base = "baseid"; String pack = "packid";

        // Defaults: global classic, inherit.
        if (!ProfileOptions.AIM_CLASSIC.equals(store.globalAimMode())) throw new AssertionError("default global");
        if (!ProfileOptions.AIM_INHERIT.equals(store.aimMode(base, pack))) throw new AssertionError("default inherit");
        if (!ProfileOptions.AIM_CLASSIC.equals(store.resolvedAimMode(base, pack))) throw new AssertionError("default resolved");
        if (!store.classicAim(base, pack)) throw new AssertionError("default classic");

        // Global freelook, inherit resolves to freelook.
        store.setGlobalAimMode(ProfileOptions.AIM_FREELOOK);
        if (!ProfileOptions.AIM_FREELOOK.equals(store.resolvedAimMode(base, pack))) throw new AssertionError("inherit freelook");
        if (store.classicAim(base, pack)) throw new AssertionError("should be freelook");

        store.setGlobalAutoaim(17);
        if (store.autoaim(base, pack) != 17 || store.hasAutoaimOverride(base, pack)) throw new AssertionError("autoaim inheritance");
        store.setAutoaimOverride(base, pack, 4);
        if (store.autoaim(base, pack) != 4 || !store.hasAutoaimOverride(base, pack)) throw new AssertionError("autoaim override");
        String[] autoaimArgs = store.arguments(base, pack);
        int autoaimIndex = Arrays.asList(autoaimArgs).indexOf("+unbound_freelook_autoaim");
        if (autoaimIndex < 0 || !"4".equals(autoaimArgs[autoaimIndex + 1])) throw new AssertionError("autoaim launch value");
        store.setAutoaimOverride(base, pack, null);
        if (store.autoaim(base, pack) != 17) throw new AssertionError("autoaim restore inheritance");

        // Per-pack override to classic.
        store.save(base, pack, 50, 100, 100, 0, ProfileOptions.AIM_CLASSIC);
        if (!ProfileOptions.AIM_CLASSIC.equals(store.aimMode(base, pack))) throw new AssertionError("pack classic saved");
        if (!ProfileOptions.AIM_CLASSIC.equals(store.resolvedAimMode(base, pack))) throw new AssertionError("pack overrides global");
        if (!store.classicAim(base, pack)) throw new AssertionError("pack classic");

        // Per-pack freelook override.
        store.save(base, pack, 60, 90, 80, 2, ProfileOptions.AIM_FREELOOK);
        String[] args2 = store.arguments(base, pack);
        if (!Arrays.asList(args2).contains("+freelook")) throw new AssertionError("missing freelook arg");
        int idx = Arrays.asList(args2).indexOf("+freelook");
        if (!"1".equals(args2[idx + 1])) throw new AssertionError("freelook not enabled: " + Arrays.toString(args2));
        if (Arrays.asList(args2).contains("+autoaim")) throw new AssertionError("freelook should not force autoaim");

        // Classic emits autoaim and disables freelook.
        store.save(base, pack, 60, 90, 80, 2, ProfileOptions.AIM_CLASSIC);
        String[] classic = store.arguments(base, pack);
        int fi = Arrays.asList(classic).indexOf("+freelook");
        if (!"0".equals(classic[fi + 1])) throw new AssertionError("classic freelook not disabled");
        int ai = Arrays.asList(classic).indexOf("+autoaim");
        if (!"35".equals(classic[ai + 1])) throw new AssertionError("classic autoaim");

        // Unconfigured profile still emits aim args (prevents engine config override).
        String[] unconfigured = store.arguments("other", "none");
        if (unconfigured.length == 0) throw new AssertionError("unconfigured must still emit aim args");
        if (!"+unbound_aim_mode".equals(unconfigured[0])) throw new AssertionError("unconfigured aim first");

        // Persistence across store instances.
        ProfileConfigStore store2 = new ProfileConfigStore(prefs);
        if (!ProfileOptions.AIM_FREELOOK.equals(store2.globalAimMode())) throw new AssertionError("global persisted");
        if (!ProfileOptions.AIM_CLASSIC.equals(store2.aimMode(base, pack))) throw new AssertionError("pack aim persisted");

        System.out.println("PASS: profile aiming mode persistence and launch args");
    }
}
