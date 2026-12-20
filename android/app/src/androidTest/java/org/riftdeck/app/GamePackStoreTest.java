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
            store.create(base, id, "Test", 123);
            store.saveMods(base, id, Arrays.asList("first/a.pk3", "second/b.wad"), 456);
            assertEquals(id, store.current(base));
            assertEquals("first/a.pk3\nsecond/b.wad", prefs.getString("mods." + base + "." + id, null));
            assertEquals(Arrays.asList("first/a.pk3", "second/b.wad"), store.mods(base, id));
            assertEquals("Test", store.name(base, id));
            store.remove(base, id);
            assertEquals("", store.current(base));
            assertFalse(prefs.contains("mods." + base + "." + id));
        } finally { prefs.edit().clear().commit(); }
    }
}
