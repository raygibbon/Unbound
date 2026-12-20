package org.riftdeck.app;

import java.util.HashMap;
import java.util.Map;

/** Validates and scopes only the in-game aiming values the player changed. */
final class QuickAimSettings {
    private QuickAimSettings() { }
    static Map<String, Object> changes(String base, String pack, int mode, float autoaim,
                                       boolean modeChanged, boolean autoaimChanged) {
        if (base == null || !base.matches("[0-9a-f]{64}") || pack == null ||
            (!pack.isEmpty() && !GamePackLibrary.validId(pack)) || (mode != 0 && mode != 1) || !Float.isFinite(autoaim))
            throw new IllegalArgumentException("Aiming profile unavailable");
        String key = ProfileConfigStore.key(base, pack);
        Map<String, Object> result = new HashMap<>();
        if (modeChanged) result.put(key + ".aim_mode", mode == 0 ? ProfileOptions.AIM_CLASSIC : ProfileOptions.AIM_FREELOOK);
        if (autoaimChanged) result.put(key + ".aim_autoaim", Math.max(0, Math.min(35, Math.round(autoaim))));
        return result;
    }
}
