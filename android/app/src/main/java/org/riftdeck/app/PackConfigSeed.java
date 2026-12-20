package org.riftdeck.app;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;

/** Seed a new pack's engine settings without moving or copying any saves. */
final class PackConfigSeed {
    private PackConfigSeed() { }
    static boolean copy(File root, String sourceId, String destinationId) throws IOException {
        if (!sourceId.matches("[0-9a-fp-]+") || !destinationId.matches("[0-9a-fp-]+"))
            throw new IOException("Invalid profile identity");
        File dir = new File(root, destinationId);
        if (dir.exists()) throw new IOException("New pack profile already exists");
        File source = new File(new File(root, sourceId), "uzdoom.ini");
        if (!source.isFile()) return false;
        if (source.length() > 4 * 1024 * 1024) throw new IOException("Source engine configuration exceeds 4 MB");
        if (!dir.mkdirs()) throw new IOException("Cannot create the new pack profile");
        try (FileInputStream in = new FileInputStream(source)) { AtomicFiles.copy(in, new File(dir, "uzdoom.ini")); }
        return true;
    }
}
