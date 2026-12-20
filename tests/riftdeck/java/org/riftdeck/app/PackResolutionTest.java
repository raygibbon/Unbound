package org.riftdeck.app;

import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import java.util.Collections;

public final class PackResolutionTest {
    public static void main(String[] args) throws Exception {
        String baseHash = repeat('a'), firstHash = repeat('b'), secondHash = repeat('c');
        PackManifest manifest = new PackManifest("Portable", baseHash, Arrays.asList(secondHash, firstHash));
        ManagedGames.Game base = item("provider-base", baseHash, "game.wad", true);
        ManagedGames.Game unavailable = item("unavailable", secondHash, "missing.pk3", false);
        ManagedGames.Game first = item("first-id", firstHash, "first.pk3", true);
        ManagedGames.Game second = item("second-id", secondHash, "second.pk3", true);
        ManagedGames.Game duplicate = item("duplicate-id", secondHash, "duplicate.pk3", true);
        PackResolution resolved = PackResolution.resolve(manifest, Collections.singletonList(base), Arrays.asList(unavailable, first, second, duplicate));
        if (!resolved.base.equals("provider-base") || !resolved.mods.equals(Arrays.asList("second-id/second.pk3", "first-id/first.pk3")))
            throw new AssertionError("identities or load order changed");
        PackManifest exported = PackResolution.manifest("Portable", base, resolved.mods, Arrays.asList(first, second));
        if (!exported.base.equals(baseHash) || !exported.mods.equals(Arrays.asList(secondHash, firstHash)))
            throw new AssertionError("portable export changed content or order");
        try { PackResolution.manifest("Portable", base, resolved.mods, Collections.singletonList(first)); throw new AssertionError("missing export mod accepted"); }
        catch (IOException expected) { }
        try { PackResolution.resolve(manifest, Collections.emptyList(), Arrays.asList(first, second)); throw new AssertionError("missing base accepted"); }
        catch (IOException expected) { }
        try { PackResolution.resolve(manifest, Collections.singletonList(base), Collections.singletonList(first)); throw new AssertionError("missing mod accepted"); }
        catch (IOException expected) { }
        System.out.println("PASS: portable pack resolution preserves catalogue IDs and ordered mods");
    }
    private static String repeat(char c) { char[] chars = new char[64]; Arrays.fill(chars, c); return new String(chars); }
    private static ManagedGames.Game item(String id, String fingerprint, String name, boolean available) {
        return new ManagedGames.Game(new File(name), WadInfo.reference(1), id, fingerprint, "content://provider/" + id, available);
    }
}
