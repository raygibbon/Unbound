package org.riftdeck.app;

import java.io.File;
import java.util.Arrays;
import java.util.Collections;

public final class LibrarySelectionTest {
    public static void main(String[] args) {
        try {
            java.io.File file = java.io.File.createTempFile("unbound-discovery", ".tmp");
            try {
                try { ManagedGames.list(file); throw new AssertionError("non-directory root accepted"); }
                catch (IllegalStateException expected) { }
                Thread.currentThread().interrupt();
                try { ManagedGames.list(file); throw new AssertionError("interrupted scan accepted"); }
                catch (IllegalStateException expected) { }
                finally { Thread.interrupted(); }
            } finally { if (!file.delete()) throw new AssertionError("fixture cleanup failed"); }
        } catch (java.io.IOException e) { throw new AssertionError(e); }
        ManagedGames.Game modOne = new ManagedGames.Game(new java.io.File("one.pk3"), WadInfo.reference(1), "same-id", "fingerprint", "content://one", true);
        ManagedGames.Game modTwo = new ManagedGames.Game(new java.io.File("two.pk3"), WadInfo.reference(1), "same-id", "fingerprint", "content://two", true);
        ManagedGames.Game modAlias = new ManagedGames.Game(new java.io.File("alias.pk3"), WadInfo.reference(1), "alias-id", "fingerprint", "content://alias", true);
        java.util.ArrayList<ManagedGames.Game> mods = new java.util.ArrayList<>(java.util.Arrays.asList(modOne, modTwo, modAlias));
        java.util.HashSet<String> preservedMods = new java.util.HashSet<>(java.util.Arrays.asList("same-id", "alias-id"));
        java.util.ArrayList<ManagedGames.Game> keptMods = LibrarySelection.deduplicateMods(mods, preservedMods);
        if (keptMods.size() != 3 || !keptMods.contains(modOne) || !keptMods.contains(modTwo) || !keptMods.contains(modAlias))
            throw new AssertionError("selected mod identity lost during fingerprint deduplication");
        if (LibrarySelection.deduplicateMods(mods, java.util.Collections.emptySet()).size() != 1)
            throw new AssertionError("unselected duplicate mods were not deduplicated");
        ManagedGames.Game later = new ManagedGames.Game(new java.io.File("same.wad"), WadInfo.stored("Same", 1, false), "b");
        ManagedGames.Game earlier = new ManagedGames.Game(new java.io.File("same.wad"), WadInfo.stored("Same", 1, false), "a");
        java.util.ArrayList<ManagedGames.Game> tied = new java.util.ArrayList<>(java.util.Arrays.asList(later, earlier));
        tied.sort(ManagedGames.INVENTORY_ORDER);
        if (tied.get(0) != earlier) throw new AssertionError("inventory tie must use stable identity");

        String a = "hash-a/doom.wad", b = "hash-b/doom2.wad";
        if (!b.equals(LibrarySelection.reconcile(b, Arrays.asList(a, b)))) throw new AssertionError("lost selection");
        if (!b.equals(LibrarySelection.reconcile(b, Arrays.asList(b, a)))) throw new AssertionError("reordered selection");
        if (!a.equals(LibrarySelection.reconcile(b, Arrays.asList(a)))) throw new AssertionError("missing selection fallback");
        if (LibrarySelection.reconcile(a, Collections.emptyList()) != null) throw new AssertionError("empty library");
        String stable = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";
        if (!stable.equals(LibrarySelection.reconcile(stable + "/old-name.wad", Arrays.asList(stable)))) throw new AssertionError("legacy selection not migrated");
        if (!stable.equals(LibrarySelection.reconcile(stable, Arrays.asList(stable)))) throw new AssertionError("renamed game lost selection");
        ManagedGames.Game missing = new ManagedGames.Game(new File("doom.wad"), WadInfo.reference(128),
            "legacy-document-id", null, "content://provider/document/missing", false);
        ManagedGames.Game local = new ManagedGames.Game(new File("doom.wad"), WadInfo.reference(128),
            stable, stable, null, true);
        if (!LibrarySelection.availableGames(Arrays.asList(missing, local)).equals(Arrays.asList(local)))
            throw new AssertionError("unavailable legacy reference remained playable beside available content");
        if (!LibrarySelection.availableGames(Collections.singletonList(missing)).isEmpty())
            throw new AssertionError("unavailable content remained in the playable library");
        if (!LibrarySelection.visibleGames(Arrays.asList(missing, local), stable::equals).equals(Collections.singletonList(missing)))
            throw new AssertionError("excluded identity remained selectable");
        if (!LibrarySelection.visibleGames(Arrays.asList(missing, local), id -> false).equals(Arrays.asList(missing, local)))
            throw new AssertionError("restored identity did not become selectable");
        if (LibrarySelection.reconcile(stable, Collections.emptyList()) != null)
            throw new AssertionError("excluded selected game remained selected");
        if (!local.hash.equals(stable)) throw new AssertionError("visibility changed underlying identity");
        if (LibrarySelection.showModCandidate(true, false)) throw new AssertionError("excluded mod was offered as a new choice");
        if (!LibrarySelection.showModCandidate(true, true)) throw new AssertionError("assigned excluded mod was lost");
        if (!LibrarySelection.showModCandidate(false, false)) throw new AssertionError("visible mod was not offered");
        ManagedGames.Game alias = new ManagedGames.Game(new File("doom.wad"), WadInfo.reference(128),
            "alias", stable, "content://provider/alias", true);
        java.util.ArrayList<ManagedGames.Game> duplicates = new java.util.ArrayList<>(Arrays.asList(alias, local));
        if (!LibrarySelection.deduplicateByFingerprint(duplicates, Collections.emptySet()).equals(Collections.singletonList(local)))
            throw new AssertionError("local copy should win without preserved identity");
        if (!LibrarySelection.deduplicateByFingerprint(duplicates, Collections.singleton("alias")).equals(Collections.singletonList(alias)))
            throw new AssertionError("pack identity should be retained");
        System.out.println("PASS: stable library selection");
    }
}
