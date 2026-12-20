package org.riftdeck.app;

import java.util.LinkedHashMap;
import java.util.Map;

/** Converts explicit engine menu edits into changes to the selected profile. */
final class QuickTouchSettings {
    private QuickTouchSettings() { }

    static Map<String, Integer> changes(float opacity, float size, float sensitivity,
                                        int oldOpacity, int oldSize, int oldSensitivity) {
        if (!Float.isFinite(opacity) || !Float.isFinite(size) || !Float.isFinite(sensitivity))
            throw new IllegalArgumentException("Non-finite touch setting");
        int o = Math.max(5, Math.min(100, Math.round(opacity * 100)));
        int s = Math.max(50, Math.min(200, Math.round(size * 100)));
        int a = Math.max(5, Math.min(400, Math.round(sensitivity * 100)));
        Map<String, Integer> result = new LinkedHashMap<>();
        if (o != oldOpacity) result.put("touch.opacity", o);
        if (s != oldSize) result.put("touch.size", s);
        if (a != oldSensitivity) result.put("touch.sensitivity", a);
        return result;
    }
}
