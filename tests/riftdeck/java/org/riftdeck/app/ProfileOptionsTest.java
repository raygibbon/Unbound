package org.riftdeck.app;
import java.util.Arrays;
public final class ProfileOptionsTest {
    public static void main(String[] args) {
        // Classic/default aim: includes freelook off + autoaim.
        String[] actual = ProfileOptions.arguments(-5, 200, 75, 1);
        String[] expected = {"+snd_mastervolume", "0.0", "+snd_sfxvolume", "1.0", "+snd_musicvolume", "0.75", "+vid_maxfps", "60",
            "+unbound_aim_mode", "0", "+freelook", "0", "+autoaim", "35", "+unbound_freelook_autoaim", "35"};
        if (!Arrays.equals(actual, expected)) throw new AssertionError("classic: " + Arrays.toString(actual));
        if (!ProfileOptions.arguments(50, 100, 100, 9)[7].equals("500")) throw new AssertionError("default frame cap");

        // Freelook mode: freelook on, no forced autoaim override.
        String[] free = ProfileOptions.arguments(50, 100, 100, 0, ProfileOptions.AIM_FREELOOK);
        String[] freeExpected = {"+snd_mastervolume", "0.5", "+snd_sfxvolume", "1.0", "+snd_musicvolume", "1.0", "+vid_maxfps", "500",
            "+unbound_aim_mode", "1", "+freelook", "1", "+unbound_freelook_autoaim", "35"};
        if (!Arrays.equals(free, freeExpected)) throw new AssertionError("freelook: " + Arrays.toString(free));

        // Aim-only arguments (used when profile not configured).
        if (!Arrays.equals(ProfileOptions.aimArguments(ProfileOptions.AIM_CLASSIC), new String[]{"+unbound_aim_mode", "0", "+freelook", "0", "+autoaim", "35", "+unbound_freelook_autoaim", "35"}))
            throw new AssertionError("classic aim args");
        if (!Arrays.equals(ProfileOptions.aimArguments(ProfileOptions.AIM_FREELOOK), new String[]{"+unbound_aim_mode", "1", "+freelook", "1", "+unbound_freelook_autoaim", "35"}))
            throw new AssertionError("freelook aim args");

        // Resolution / inheritance.
        if (!ProfileOptions.resolveAimMode(ProfileOptions.AIM_CLASSIC, ProfileOptions.AIM_INHERIT).equals(ProfileOptions.AIM_CLASSIC))
            throw new AssertionError("inherit classic");
        if (!ProfileOptions.resolveAimMode(ProfileOptions.AIM_FREELOOK, ProfileOptions.AIM_INHERIT).equals(ProfileOptions.AIM_FREELOOK))
            throw new AssertionError("inherit freelook");
        if (!ProfileOptions.resolveAimMode(ProfileOptions.AIM_FREELOOK, ProfileOptions.AIM_CLASSIC).equals(ProfileOptions.AIM_CLASSIC))
            throw new AssertionError("per-pack classic override");
        if (!ProfileOptions.resolveAimMode(ProfileOptions.AIM_CLASSIC, ProfileOptions.AIM_FREELOOK).equals(ProfileOptions.AIM_FREELOOK))
            throw new AssertionError("per-pack freelook override");
        if (!ProfileOptions.AIM_CLASSIC.equals(ProfileOptions.resolveAimMode(null, null))) throw new AssertionError("default classic");
        if (!ProfileOptions.isClassicAim(ProfileOptions.AIM_CLASSIC, ProfileOptions.AIM_INHERIT)) throw new AssertionError("classic helper");
        if (ProfileOptions.isClassicAim(ProfileOptions.AIM_CLASSIC, ProfileOptions.AIM_FREELOOK)) throw new AssertionError("freelook helper");

        System.out.println("PASS: bounded profile audio/frame-cap and aiming mode arguments");
    }
}
