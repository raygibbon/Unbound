package org.riftdeck.app;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

public final class PackManifestTest {
    static PackManifest parse(String text) throws Exception { return PackManifest.read(new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8))); }
    static void rejects(String text) throws Exception { try { parse(text); throw new AssertionError("invalid manifest accepted"); } catch (IOException expected) { } }
    public static void main(String[] args) throws Exception {
        String a = "a".repeat(64), b = "b".repeat(64);
        PackManifest original = new PackManifest("雪 \"Pack\"", a, Arrays.asList(b, a));
        PackManifest restored = parse(original.encode());
        if (!restored.name.equals(original.name) || !restored.base.equals(a) || !restored.mods.equals(original.mods)) throw new AssertionError("roundtrip");
        rejects(original.encode() + "version = 1\n");
        rejects(original.encode().replace(a, "../escape"));
        rejects(original.encode().replace("version = 1", "version = 2"));
        rejects(original.encode() + "unexpected = 1\n");
        rejects(original.encode().replace("\"" + b + "\", \"" + a + "\"", "\"" + b + "\", \"" + b + "\""));
        try { PackManifest.read(new ByteArrayInputStream(new byte[]{(byte)0xff})); throw new AssertionError("invalid UTF-8 accepted"); } catch (IOException expected) { }
        try { PackManifest.read(new ByteArrayInputStream(new byte[65537])); throw new AssertionError("large manifest accepted"); } catch (IOException expected) { }
        System.out.println("PASS: portable manifest roundtrip and invalid input rejection");
    }
}
