package org.riftdeck.app;

import java.util.Map;

public final class QuickTouchSettingsTest {
    public static void main(String[] args) {
        if (!QuickTouchSettings.changes(.35f, 1f, 1f, 35, 100, 100).isEmpty())
            throw new AssertionError("unchanged settings should not be written");
        Map<String, Integer> changes = QuickTouchSettings.changes(.5f, 1f, 1f, 35, 100, 100);
        if (changes.size() != 1 || !Integer.valueOf(50).equals(changes.get("touch.opacity")))
            throw new AssertionError("only explicitly changed setting should be saved");
        changes = QuickTouchSettings.changes(-1f, 3f, 9f, 35, 100, 100);
        if (!Integer.valueOf(5).equals(changes.get("touch.opacity")) ||
            !Integer.valueOf(200).equals(changes.get("touch.size")) ||
            !Integer.valueOf(400).equals(changes.get("touch.sensitivity")))
            throw new AssertionError("touch settings must respect launcher bounds");
        try { QuickTouchSettings.changes(Float.NaN, 1f, 1f, 35, 100, 100); throw new AssertionError("NaN accepted"); }
        catch (IllegalArgumentException expected) { }
        System.out.println("PASS: explicit quick touch changes and bounds");
    }
}
