package org.riftdeck.app;

/** Bounded power-of-two thumbnail sampling for Android bitmap decoding. */
final class ArtworkSizing {
    private ArtworkSizing() { }
    static int sample(int width, int height, int limit) {
        if (width < 1 || height < 1 || limit < 1) throw new IllegalArgumentException("Invalid image dimensions");
        int sample = 1;
        while (Math.max(width, height) / sample > limit) sample *= 2;
        return sample;
    }
}
