package org.riftdeck.app;

import android.content.Context;
import android.graphics.Bitmap;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import java.io.File;
import java.io.FileOutputStream;
import java.util.UUID;
import static org.junit.Assert.*;

public final class ArtworkOverridesTest {
    @Test public void loadsPrivatePackArtworkWithoutZeroSampleSize() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        String id = UUID.randomUUID().toString();
        File dir = new File(context.getFilesDir(), "appearance/artwork");
        assertTrue(dir.isDirectory() || dir.mkdirs());
        File file = new File(dir, "pack-" + id + ".png");
        assertFalse(file.exists());
        Bitmap bitmap = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888);
        try (FileOutputStream output = new FileOutputStream(file)) {
            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output));
        } finally { bitmap.recycle(); }
        ArtworkOverrides overrides = new ArtworkOverrides(context);
        try { assertNotNull("stored artwork should decode", overrides.get("pack", id)); }
        finally { overrides.remove("pack", id); }
    }
}
