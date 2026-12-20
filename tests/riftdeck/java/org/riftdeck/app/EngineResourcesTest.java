package org.riftdeck.app;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.LinkedHashMap;
import java.util.Map;

public final class EngineResourcesTest {
    public static void main(String[] args) throws Exception {
        Map<String, byte[]> data = new LinkedHashMap<>();
        for (String name : new String[]{"uzdoom.pk3", "game_support.pk3", "lights.pk3", "uzdoom.sf2"})
            data.put(name, name.getBytes(StandardCharsets.UTF_8));
        EngineResources.Source source = new EngineResources.Source() {
            public String[] list() { return data.keySet().toArray(new String[0]); }
            public InputStream open(String name) { return new ByteArrayInputStream(data.get(name)); }
        };
        File dir = Files.createTempDirectory("unbound-resources").toFile();
        try {
            EngineResources.stage(source, dir);
            File target = new File(dir, "uzdoom.pk3");
            Files.write(target.toPath(), new byte[]{1});
            EngineResources.stage(source, dir);
            if (!java.util.Arrays.equals(data.get("uzdoom.pk3"), Files.readAllBytes(target.toPath()))) throw new AssertionError("corrupt resource not repaired");
            data.remove("lights.pk3");
            try { EngineResources.stage(source, dir); throw new AssertionError("missing resource accepted"); }
            catch (IOException expected) { if (!expected.getMessage().contains("lights.pk3")) throw expected; }
        } finally { for (File f : dir.listFiles()) f.delete(); dir.delete(); }
        System.out.println("PASS: required engine resources and corrupt-copy repair");
    }
}
