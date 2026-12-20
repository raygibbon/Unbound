package org.riftdeck.app;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/** Keeps an existing selection across reordering; falls back only when it disappears. */
final class LibrarySelection {
    private LibrarySelection() { }
    static ArrayList<ManagedGames.Game> availableGames(List<ManagedGames.Game> games) {
        ArrayList<ManagedGames.Game> available = new ArrayList<>();
        for (ManagedGames.Game game : games) if (game.available) available.add(game);
        return available;
    }

    static ArrayList<ManagedGames.Game> visibleGames(List<ManagedGames.Game> games, Predicate<String> excluded) {
        ArrayList<ManagedGames.Game> visible = new ArrayList<>();
        for (ManagedGames.Game game : games) if (!excluded.test(game.hash)) visible.add(game);
        return visible;
    }

    static ArrayList<ManagedGames.Game> deduplicateByFingerprint(
            ArrayList<ManagedGames.Game> source, java.util.Set<String> preserveIds) {
        ArrayList<ManagedGames.Game> result = new ArrayList<>();
        java.util.HashMap<String, Integer> byFingerprint = new java.util.HashMap<>();
        for (ManagedGames.Game candidate : source) {
            if (candidate.fingerprint == null) {
                result.add(candidate);
                continue;
            }
            Integer index = byFingerprint.get(candidate.fingerprint);
            if (index == null) {
                byFingerprint.put(candidate.fingerprint, result.size());
                result.add(candidate);
                continue;
            }
            ManagedGames.Game prior = result.get(index);
            boolean candidatePreserved = preserveIds.contains(candidate.hash);
            boolean priorPreserved = preserveIds.contains(prior.hash);
            if ((candidatePreserved && !priorPreserved) ||
                (candidatePreserved == priorPreserved && candidate.available && !prior.available) ||
                (candidatePreserved == priorPreserved && candidate.available == prior.available &&
                    candidate.uri == null && prior.uri != null)) {
                result.set(index, candidate);
            }
        }
        return result;
    }
    /** Preserve every explicitly referenced mod, even when content fingerprints coincide. */
    static ArrayList<ManagedGames.Game> deduplicateMods(ArrayList<ManagedGames.Game> source, java.util.Set<String> preserveIds) {
        ArrayList<ManagedGames.Game> result = deduplicateByFingerprint(source, preserveIds);
        java.util.HashSet<String> present = new java.util.HashSet<>();
        for (ManagedGames.Game mod : result) present.add(mod.hash + "/" + mod.wad.getName());
        for (ManagedGames.Game mod : source) {
            String id = mod.hash + "/" + mod.wad.getName();
            if ((preserveIds.contains(mod.hash) || preserveIds.contains(id)) && present.add(id)) result.add(mod);
        }
        return result;
    }
    static boolean showModCandidate(boolean excluded, boolean alreadyAssigned) {
        return !excluded || alreadyAssigned;
    }

    static String reconcile(String current, List<String> available) {
        if (current != null && available.contains(current)) return current;
        // Older launchers persisted <identity>/<filename>. The identity is
        // unchanged, so retain the selection even when its display name changes.
        if (current != null && current.length() > 65 && current.charAt(64) == '/') {
            String id = current.substring(0, 64);
            if (id.matches("[0-9a-f]{64}") && available.contains(id)) return id;
        }
        return available.isEmpty() ? null : available.get(0);
    }
}
