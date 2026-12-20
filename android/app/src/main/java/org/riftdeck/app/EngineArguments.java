package org.riftdeck.app;

import java.util.Arrays;

/** Combines the native content launch specification with frontend-owned options. */
final class EngineArguments {
    private EngineArguments() { }

    static String[] build(String iwad, String[] mods, String config, String saves,
                          String[] touchOptions, String[] profileOptions) {
        return appendOptions(NativeLaunch.buildArgs(iwad, mods, config, saves), touchOptions, profileOptions);
    }

    static String[] appendOptions(String[] content, String[] touchOptions, String[] profileOptions) {
        if (touchOptions == null) touchOptions = new String[0];
        if (profileOptions == null) profileOptions = new String[0];
        String[] result = Arrays.copyOf(content, content.length + 2 + touchOptions.length + profileOptions.length);
        // OpenGL ES backend; preserve existing option precedence and load order.
        result[content.length] = "+vid_preferbackend";
        result[content.length + 1] = "2";
        System.arraycopy(touchOptions, 0, result, content.length + 2, touchOptions.length);
        System.arraycopy(profileOptions, 0, result, content.length + 2 + touchOptions.length, profileOptions.length);
        return result;
    }
}
