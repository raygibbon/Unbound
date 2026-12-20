package org.riftdeck.app;
import java.util.Arrays;

public final class NativeLaunchTest {
    public static void main(String[] args) {
        float[] circles = NativeLaunch.touchCircles(new float[]{0.25f, 0.5f, 0.1f, 1, 0.75f, 0.5f, 0.1f, 1}, 800, 400, 1);
        if (circles == null || circles.length != 6 || Math.abs(circles[0] - 200) > .01f || Math.abs(circles[2] - 40) > .01f || Math.abs(circles[3] - 600) > .01f) throw new AssertionError("shared touch geometry");
        if (NativeLaunch.touchCircles(new float[]{1, 2, 3}, 800, 400, 1) != null) throw new AssertionError("invalid geometry accepted");
        String[] expected = {"-iwad", "/games/雪 game.wad", "-config", "/cfg/one.ini",
            "-savedir", "/saves", "-file", "/mods/first file.pk3", "/mods/😀.wad"};
        String[] actual = NativeLaunch.buildArgs(expected[1], new String[]{expected[7], expected[8]}, expected[3], expected[5]);
        if (!Arrays.equals(expected, actual)) throw new AssertionError(Arrays.toString(actual));
        String[] patches = NativeLaunch.buildArgs("/game.wad", new String[]{"/mods/one.pk3", "/mods/two.BEX"}, "/cfg", "/saves");
        if (!Arrays.equals(patches, new String[]{"-iwad", "/game.wad", "-config", "/cfg", "-savedir", "/saves", "-file", "/mods/one.pk3", "-deh", "/mods/two.BEX"})) throw new AssertionError(Arrays.toString(patches));
        try { NativeLaunch.buildArgs("", new String[0], "/cfg", "/saves"); throw new AssertionError("empty IWAD accepted"); }
        catch (IllegalArgumentException expectedError) { }
        String[] complete = EngineArguments.build("/game.wad", new String[]{"/mods/one.pk3"}, "/cfg", "/saves",
            new String[]{"+touch_opacity", "0.5"}, new String[]{"+vid_maxfps", "60"});
        String[] completeExpected = {"-iwad", "/game.wad", "-config", "/cfg", "-savedir", "/saves",
            "-file", "/mods/one.pk3", "+vid_preferbackend", "2", "+touch_opacity", "0.5", "+vid_maxfps", "60"};
        if (!Arrays.equals(completeExpected, complete)) throw new AssertionError(Arrays.toString(complete));
        String[] withoutOptions = EngineArguments.build("/game.wad", null, "/cfg", "/saves", null, null);
        if (!Arrays.equals(withoutOptions, new String[]{"-iwad", "/game.wad", "-config", "/cfg", "-savedir", "/saves", "+vid_preferbackend", "2"}))
            throw new AssertionError(Arrays.toString(withoutOptions));
        try { EngineArguments.build("", new String[0], "/cfg", "/saves", null, null); throw new AssertionError("invalid full launch accepted"); }
        catch (IllegalArgumentException expectedError) { }
        System.out.println("PASS: JNI ordered launch arguments and Unicode roundtrip");
    }
}
