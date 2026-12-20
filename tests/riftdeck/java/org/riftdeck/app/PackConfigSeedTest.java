package org.riftdeck.app;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

public final class PackConfigSeedTest {
    public static void main(String[] args) throws Exception {
        File root = Files.createTempDirectory("pack-seed-test").toFile();
        File source = new File(root, "aaa"); if (!source.mkdir()) throw new AssertionError();
        Files.write(new File(source, "uzdoom.ini").toPath(), "[settings]\nvalue=42\n".getBytes(StandardCharsets.UTF_8));
        File saves = new File(source, "saves"); if (!saves.mkdir()) throw new AssertionError();
        Files.write(new File(saves, "keep.zds").toPath(), new byte[]{1, 2, 3});
        if (!PackConfigSeed.copy(root, "aaa", "bbb")) throw new AssertionError("configuration not copied");
        if (!java.util.Arrays.equals(Files.readAllBytes(new File(source, "uzdoom.ini").toPath()),
            Files.readAllBytes(new File(root, "bbb/uzdoom.ini").toPath()))) throw new AssertionError("configuration changed");
        if (new File(root, "bbb/saves").exists() || !new File(saves, "keep.zds").isFile()) throw new AssertionError("save copied or removed");
        try { PackConfigSeed.copy(root, "aaa", "bbb"); throw new AssertionError("existing destination overwritten"); }
        catch (java.io.IOException expected) { }
        try { PackConfigSeed.copy(root, "../bad", "ccc"); throw new AssertionError("unsafe path accepted"); }
        catch (java.io.IOException expected) { }
        if (PackConfigSeed.copy(root, "ddd", "eee") || new File(root, "eee").exists()) throw new AssertionError("missing source created profile");
        System.out.println("PASS: new pack config seed preserves source and excludes saves");
    }
}
