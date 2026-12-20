package org.riftdeck.app;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

/** Resolves portable fingerprints to existing catalogue identities without reordering mods. */
final class PackResolution {
    final String base;
    final ArrayList<String> mods;
    private PackResolution(String base, ArrayList<String> mods) { this.base = base; this.mods = mods; }
    static PackResolution resolve(PackManifest manifest, List<ManagedGames.Game> bases, List<ManagedGames.Game> candidates) throws IOException {
        String base = null;
        for (ManagedGames.Game game : bases) {
            if (game.available && !game.info.needsBase && manifest.base.equals(game.fingerprint)) { base = game.hash; break; }
        }
        if (base == null) throw new IOException("The required base game is unavailable (SHA-256 " + manifest.base + ")");
        HashMap<String, String> byFingerprint = new HashMap<>();
        for (ManagedGames.Game mod : candidates) if (mod.available && mod.fingerprint != null)
            byFingerprint.putIfAbsent(mod.fingerprint, mod.hash + "/" + mod.wad.getName());
        ArrayList<String> mods = new ArrayList<>();
        for (String fingerprint : manifest.mods) {
            String identity = byFingerprint.get(fingerprint);
            if (identity == null) throw new IOException("A required mod is unavailable (SHA-256 " + fingerprint + ")");
            mods.add(identity);
        }
        return new PackResolution(base, mods);
    }
}
