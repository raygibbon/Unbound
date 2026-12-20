package org.riftdeck.app;
import java.util.Arrays;
public final class LibraryMetadataTest {
    public static void main(String[] args) {
        java.util.ArrayList<String> tags = LibraryMetadata.parseTags("Co-op, horror, CO-OP, , WAD");
        if (!tags.equals(Arrays.asList("Co-op", "horror", "WAD"))) throw new AssertionError(tags);
        if (!LibraryMetadata.matches("HOR", "Example", tags) || !LibraryMetadata.matches("example", "Example", tags)) throw new AssertionError("search");
        if (LibraryMetadata.matches("other", "Example", tags)) throw new AssertionError("unexpected match");
        try { LibraryMetadata.parseTags("bad\ntag"); throw new AssertionError("control character accepted"); }
        catch (IllegalArgumentException expected) { }
        System.out.println("PASS: library tag validation and search");
    }
}
