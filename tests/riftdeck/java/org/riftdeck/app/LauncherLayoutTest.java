package org.riftdeck.app;

public final class LauncherLayoutTest {
    public static void main(String[] args) {
        if (LauncherLayout.columns(850, 180, 0) != 4) throw new AssertionError("auto grid must fit");
        if (LauncherLayout.columns(850, 180, 5) != 4) throw new AssertionError("requested grid must fit");
        if (LauncherLayout.columns(850, 180, 2) != 2) throw new AssertionError("user can reduce density");
        if (LauncherLayout.columns(40, 180, 0) != 1) throw new AssertionError("small viewport");
        if (LauncherLayout.iconHeight(40, 200, 190) != 38) throw new AssertionError("icon aspect ratio");
        System.out.println("PASS: launcher grid and icon sizing");
    }
}
