package org.riftdeck.app;

public final class ArtworkSizingTest {
    public static void main(String[] args) {
        if (ArtworkSizing.sample(300, 500, 512) != 1 || ArtworkSizing.sample(4096, 2000, 512) != 8 ||
            ArtworkSizing.sample(513, 1, 512) != 2) throw new AssertionError("wrong thumbnail sample");
        try { ArtworkSizing.sample(1, 1, 0); throw new AssertionError("invalid limit accepted"); }
        catch (IllegalArgumentException expected) { }
        System.out.println("PASS: bounded artwork thumbnail sampling");
    }
}
