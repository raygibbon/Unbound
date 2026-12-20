package org.riftdeck.app;

import android.content.Context;
import android.content.SharedPreferences;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import java.util.Arrays;
import java.util.UUID;
import static org.junit.Assert.*;

public final class GamePackStoreTest {
    @Test public void preservesExistingSchemaAndModOrder() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        String name = "pack-store-test-" + UUID.randomUUID();
        SharedPreferences prefs = context.getSharedPreferences(name, Context.MODE_PRIVATE);
        String base = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa";
        String id = UUID.randomUUID().toString();
        try {
            GamePackStore store = new GamePackStore(prefs);
            ProfileConfigStore profiles = new ProfileConfigStore(prefs);
            assertEquals(0, profiles.arguments(base, id).length);
            profiles.save(base, id, 30, 60, 90, 1);
            assertEquals("0.3", profiles.arguments(base, id)[1]);
            assertEquals("60", profiles.arguments(base, id)[7]);
            store.create(base, id, "Test", 123);
            store.saveMods(base, id, Arrays.asList("first/a.pk3", "second/b.wad"), 456);
            assertEquals(id, store.current(base));
            assertEquals("first/a.pk3\nsecond/b.wad", prefs.getString("mods." + base + "." + id, null));
            assertEquals(Arrays.asList("first/a.pk3", "second/b.wad"), store.mods(base, id));
            assertEquals("Test", store.name(base, id));
            String copy = UUID.randomUUID().toString();
            store.renameOrDuplicate(base, id, copy, "Copy", true, prefs.getString("mods." + base + "." + id, ""), 789);
            assertEquals(copy, store.current(base));
            assertEquals(Arrays.asList("first/a.pk3", "second/b.wad"), store.mods(base, copy));
            store.remove(base, copy);
            prefs.edit().putString("pack.current." + base, id).commit();
            store.remove(base, id);
            assertEquals("", store.current(base));
            assertFalse(prefs.contains("mods." + base + "." + id));
            String imported = UUID.randomUUID().toString();
            store.importPack(base, imported, "Imported", Arrays.asList("z/mod.pk3", "a/mod.wad"));
            assertEquals(imported, store.current(base));
            assertEquals(Arrays.asList("z/mod.pk3", "a/mod.wad"), store.mods(base, imported));
        } finally { prefs.edit().clear().commit(); }
    }
}
