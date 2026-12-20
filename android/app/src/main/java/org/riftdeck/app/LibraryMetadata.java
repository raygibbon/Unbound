package org.riftdeck.app;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;

/** Validation and matching for user-supplied library tags. */
final class LibraryMetadata {
    private LibraryMetadata() { }
    static ArrayList<String> parseTags(String text) {
        LinkedHashMap<String, String> tags = new LinkedHashMap<>();
        if (text != null) for (String part : text.split(",", -1)) {
            String tag = part.trim();
            if (tag.isEmpty()) continue;
            if (tag.length() > 40 || tag.chars().anyMatch(Character::isISOControl)) throw new IllegalArgumentException("Tags must be at most 40 characters without control characters");
            tags.putIfAbsent(tag.toLowerCase(Locale.ROOT), tag);
            if (tags.size() > 20) throw new IllegalArgumentException("Use at most 20 tags");
        }
        return new ArrayList<>(tags.values());
    }
    static boolean matches(String query, String name, List<String> tags) {
        String needle = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        if (needle.isEmpty()) return true;
        if (name != null && name.toLowerCase(Locale.ROOT).contains(needle)) return true;
        for (String tag : tags) if (tag.toLowerCase(Locale.ROOT).contains(needle)) return true;
        return false;
    }
}
