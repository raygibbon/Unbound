package org.riftdeck.app;

import java.util.ArrayList;
import java.util.List;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/** Ordered, per-game mod identities; identities are managed hashes and safe filenames. */
final class ModSelection {
    static String launchSummary(String game, String profile, List<String> ids) {
        StringBuilder text = new StringBuilder("Base game: ").append(game).append("\nProfile: ").append(profile).append("\nMods in load order:");
        if (ids.isEmpty()) return text.append(" none").toString();
        for (int i = 0; i < ids.size(); i++) {
            String id = ids.get(i); int slash = id.indexOf('/');
            text.append("\n").append(i + 1).append(". ").append(slash < 0 ? id : id.substring(slash + 1));
        }
        return text.toString();
    }
    static ArrayList<String> decode(String value) {
        ArrayList<String> result = new ArrayList<>();
        if (value == null || value.isEmpty()) return result;
        for (String id : value.split("\n")) if (!id.isEmpty() && !result.contains(id)) result.add(id);
        return result;
    }
    static void set(ArrayList<String> ids, String id, boolean selected) {
        ids.remove(id);
        if (selected) ids.add(id);
    }
    static void move(ArrayList<String> ids, int from, int to) {
        if (from < 0 || from >= ids.size() || to < 0 || to >= ids.size()) throw new IllegalArgumentException("Invalid mod position");
        if (from != to) ids.add(to, ids.remove(from));
    }
    static String packProfileId(String gameHash, List<String> ids, String packId) {
        String base = profileId(gameHash, ids);
        if (packId == null || packId.isEmpty()) return base;
        if (!packId.matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")) throw new IllegalArgumentException("Invalid pack identity");
        return gameHash + "-p-" + packId;
    }
    static String profileId(String gameHash, List<String> ids) {
        if (ids.isEmpty()) return gameHash;
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(encode(ids).getBytes(StandardCharsets.UTF_8));
            StringBuilder suffix = new StringBuilder();
            for (byte b : digest) suffix.append(String.format(java.util.Locale.ROOT, "%02x", b & 255));
            return gameHash + "-" + suffix;
        } catch (NoSuchAlgorithmException e) { throw new AssertionError(e); }
    }
    static String encode(List<String> ids) {
        StringBuilder result = new StringBuilder();
        for (String id : ids) {
            if (id.isEmpty() || id.indexOf('\n') >= 0) throw new IllegalArgumentException("Invalid mod identity");
            if (result.length() != 0) result.append('\n');
            result.append(id);
        }
        return result.toString();
    }
}
