package org.riftdeck.app;

import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;

/** Combines existing managed files and catalogue references without changing their identities. */
final class LibraryRepository {
    static final class Snapshot {
        final ArrayList<ManagedGames.Game> available, visible;
        Snapshot(ArrayList<ManagedGames.Game> available, ArrayList<ManagedGames.Game> visible) {
            this.available = available; this.visible = visible;
        }
    }
    private final ContentCatalog catalog;
    private final File games, mods, launchContent;
    LibraryRepository(ContentCatalog catalog, File games, File mods, File launchContent) {
        this.catalog = catalog; this.games = games; this.mods = mods; this.launchContent = launchContent;
    }
    static ManagedGames.Game localAwareReference(ContentCatalog.Entry entry, File root) {
        return new ManagedGames.Game(new File(entry.name), WadInfo.reference(entry.size),
            entry.id, entry.fingerprint, entry.uri, entry.available ||
                PrivateContent.hasLocalCopy(root, entry.name, entry.fingerprint));
    }
    ArrayList<ManagedGames.Game> inventory() { return inventory(false); }
    private ArrayList<ManagedGames.Game> inventory(boolean modsFirst) {
        ArrayList<ManagedGames.Game> result = modsFirst ? ManagedGames.listMods(mods) : ManagedGames.list(games);
        result.addAll(modsFirst ? ManagedGames.list(games) : ManagedGames.listMods(mods));
        for (String category : new String[]{ContentCatalog.GAMES, ContentCatalog.MODS, ContentCatalog.UNCLASSIFIED})
            for (ContentCatalog.Entry entry : catalog.entries(category)) result.add(localAwareReference(entry, launchContent));
        return result;
    }
    ArrayList<ManagedGames.Game> modInventory() { return inventory(true); }
    String classification(String id, String fallback) { return catalog.classification(id, fallback); }
    boolean isExcluded(String category, String id) { return catalog.isExcluded(category, id); }
    void classify(java.util.List<String> ids, String category) { catalog.classify(ids, category); }
    void setExcluded(String category, String id, boolean excluded) { catalog.setExcluded(category, id, excluded); }
    void setExcludedBulk(java.util.List<String> categories, java.util.List<String> ids, boolean excluded) {
        catalog.setExcludedBulk(categories, ids, excluded);
    }
    private boolean hidden(String category, String id) {
        return catalog.isExcluded(category, id) || !category.equals(catalog.classification(id, category));
    }
    Snapshot games(Set<String> preserve) {
        ArrayList<ManagedGames.Game> inventory = inventory();
        ArrayList<ManagedGames.Game> candidates = LibrarySelection.availableGames(inventory);
        ArrayList<ManagedGames.Game> visible = LibrarySelection.deduplicateByFingerprint(
            LibrarySelection.visibleGames(candidates, id -> hidden(ContentCatalog.GAMES, id)), preserve);
        ArrayList<ManagedGames.Game> available = LibrarySelection.deduplicateByFingerprint(candidates, preserve);
        HashSet<String> present = new HashSet<>();
        for (ManagedGames.Game item : available) present.add(item.hash);
        for (ManagedGames.Game item : inventory)
            if (item.available && preserve.contains(item.hash) && present.add(item.hash)) available.add(item);
        for (ManagedGames.Game item : visible) if (present.add(item.hash)) available.add(item);
        return new Snapshot(available, visible);
    }
    ArrayList<ManagedGames.Game> mods(Set<String> preserve, boolean visibleOnly) {
        ArrayList<ManagedGames.Game> candidates = LibrarySelection.availableGames(modInventory());
        if (visibleOnly) candidates = LibrarySelection.visibleGames(candidates, id -> hidden(ContentCatalog.MODS, id));
        return LibrarySelection.deduplicateByFingerprint(candidates, preserve);
    }
}
