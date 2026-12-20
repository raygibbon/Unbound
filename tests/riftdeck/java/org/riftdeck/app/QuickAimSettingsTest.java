package org.riftdeck.app;

import java.util.Map;

public final class QuickAimSettingsTest {
    public static void main(String[] args) {
        String base = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa";
        String pack = "12345678-1234-1234-1234-123456789abc";
        String key = ProfileConfigStore.key(base, pack);
        Map<String, Object> mode = QuickAimSettings.changes(base, pack, 1, 5, true, false);
        if (mode.size() != 1 || !ProfileOptions.AIM_FREELOOK.equals(mode.get(key + ".aim_mode"))) throw new AssertionError("mode update");
        Map<String, Object> autoaim = QuickAimSettings.changes(base, pack, 0, 99, false, true);
        if (autoaim.size() != 1 || !Integer.valueOf(35).equals(autoaim.get(key + ".aim_autoaim"))) throw new AssertionError("autoaim override");
        if (!QuickAimSettings.changes(base, "", 0, 20, false, false).isEmpty()) throw new AssertionError("unchanged settings");
        try { QuickAimSettings.changes(base, "../bad", 0, 20, true, true); throw new AssertionError("invalid pack accepted"); }
        catch (IllegalArgumentException expected) { }
        try { QuickAimSettings.changes(base, pack, 0, Float.NaN, true, true); throw new AssertionError("invalid autoaim accepted"); }
        catch (IllegalArgumentException expected) { }
        System.out.println("PASS: in-game aiming updates preserve inherited settings");
    }
}
