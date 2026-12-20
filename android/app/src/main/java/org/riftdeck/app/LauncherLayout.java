package org.riftdeck.app;

/** Pixel-based sizing rules for the launcher; independent of Android display density. */
final class LauncherLayout {
    private LauncherLayout() { }
    static int columns(int availablePixels, int cellPixels, int requested) {
        int maximum = Math.max(1, Math.min(5, Math.max(0, availablePixels) / Math.max(1, cellPixels)));
        return requested <= 0 ? maximum : Math.min(maximum, requested);
    }
    static int iconHeight(int width, int intrinsicWidth, int intrinsicHeight) {
        return Math.max(1, (int)((long)Math.max(1, width) * Math.max(1, intrinsicHeight) / Math.max(1, intrinsicWidth)));
    }
}
