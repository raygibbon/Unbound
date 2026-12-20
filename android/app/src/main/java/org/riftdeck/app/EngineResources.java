package org.riftdeck.app;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;

/** Verifies and stages packaged engine resources in private storage. */
final class EngineResources {
    interface Source {
        String[] list() throws IOException;
        InputStream open(String name) throws IOException;
    }
    private EngineResources() { }
    static void stage(Source source, File directory) throws IOException {
        String[] resources = source.list();
        if (resources == null) throw new IOException("Engine resources are missing from the APK");
        for (String required : new String[]{"uzdoom.pk3", "game_support.pk3", "lights.pk3", "uzdoom.sf2"})
            if (!Arrays.asList(resources).contains(required)) throw new IOException("Missing engine resource: " + required);
        for (String name : resources) {
            if (!name.matches("[A-Za-z0-9_.-]+") || name.equals(".") || name.equals("..")) throw new IOException("Invalid engine resource name");
            File target = new File(directory, name);
            String expected;
            try (InputStream in = source.open(name)) { expected = ManagedGames.hash(in); }
            if (!target.isFile() || !expected.equals(ManagedGames.hash(target))) {
                try (InputStream in = source.open(name)) { AtomicFiles.copy(in, target); }
                if (!expected.equals(ManagedGames.hash(target))) throw new IOException("Engine resource checksum mismatch: " + name);
            }
        }
    }
}
