package org.riftdeck.app;

/** Per-pack audio levels and frame cap translated to engine CVAR arguments. */
final class ProfileOptions {
    static final String AIM_INHERIT = "inherit";
    static final String AIM_CLASSIC = "classic";
    static final String AIM_FREELOOK = "freelook";

    private static int clamp(int value) { return Math.max(0, Math.min(100, value)); }
    static String normalizeAimMode(String mode) {
        if (AIM_CLASSIC.equals(mode) || AIM_FREELOOK.equals(mode) || AIM_INHERIT.equals(mode)) return mode;
        return AIM_INHERIT;
    }
    static String resolveAimMode(String globalMode, String profileMode) {
        String profile = normalizeAimMode(profileMode);
        if (AIM_CLASSIC.equals(profile) || AIM_FREELOOK.equals(profile)) return profile;
        return AIM_FREELOOK.equals(globalMode) ? AIM_FREELOOK : AIM_CLASSIC;
    }
    static boolean isClassicAim(String globalMode, String profileMode) { return AIM_CLASSIC.equals(resolveAimMode(globalMode, profileMode)); }

    static String[] aimArguments(String aimMode) { return aimArguments(aimMode, 35); }
    static String[] aimArguments(String aimMode, int autoaim) {
        boolean classic = !AIM_FREELOOK.equals(aimMode);
        // Classic: disable freelook/pitch and keep Doom-style vertical autoaim.
        // Freelook: enable mouselook; keep autoaim available (engine default).
        String value = Integer.toString(Math.max(0, Math.min(35, autoaim)));
        if (classic) return new String[]{"+unbound_aim_mode", "0", "+freelook", "0", "+autoaim", "35", "+unbound_freelook_autoaim", value};
        return new String[]{"+unbound_aim_mode", "1", "+freelook", "1", "+unbound_freelook_autoaim", value};
    }
    static String[] arguments(int master, int effects, int music, int frameCap) {
        return arguments(master, effects, music, frameCap, AIM_CLASSIC);
    }
    static String[] arguments(int master, int effects, int music, int frameCap, String aimMode) {
        return arguments(master, effects, music, frameCap, aimMode, 35);
    }
    static String[] arguments(int master, int effects, int music, int frameCap, String aimMode, int autoaim) {
        int fps = frameCap == 1 ? 60 : frameCap == 2 ? 30 : 500;
        String[] base = new String[]{"+snd_mastervolume", Float.toString(clamp(master) / 100f),
            "+snd_sfxvolume", Float.toString(clamp(effects) / 100f),
            "+snd_musicvolume", Float.toString(clamp(music) / 100f),
            "+vid_maxfps", Integer.toString(fps)};
        String[] aim = aimArguments(aimMode, autoaim);
        String[] out = new String[base.length + aim.length];
        System.arraycopy(base, 0, out, 0, base.length);
        System.arraycopy(aim, 0, out, base.length, aim.length);
        return out;
    }
}
