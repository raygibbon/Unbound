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
    private final SnapshotCache<Inventory> cache;
    private static final class Inventory {
        final ArrayList<ManagedGames.Game> games, mods, documents;
        Inventory(ArrayList<ManagedGames.Game> games, ArrayList<ManagedGames.Game> mods, ArrayList<ManagedGames.Game> documents) {
            this.games = games; this.mods = mods; this.documents = documents;
        }
    }
    LibraryRepository(ContentCatalog catalog, File games, File mods, File launchContent) {
        this.catalog = catalog; this.games = games; this.mods = mods; this.launchContent = launchContent;
        this.cache = new SnapshotCache<>(this::loadInventory);
    }
    static ManagedGames.Game localAwareReference(ContentCatalog.Entry entry, File root) {
        return new ManagedGames.Game(new File(entry.name), WadInfo.reference(entry.size),
            entry.id, entry.fingerprint, entry.uri, entry.available ||
                PrivateContent.hasLocalCopy(root, entry.name, entry.fingerprint));
    }
    void invalidate() { cache.invalidate(); }
    private Inventory loadInventory() {
        ArrayList<ManagedGames.Game> discoveredGames = ManagedGames.list(games);
        ArrayList<ManagedGames.Game> discoveredMods = ManagedGames.listMods(mods);
        catalog.reconcileManaged(discoveredGames, discoveredMods);
        ArrayList<ManagedGames.Game> localGames = catalog.managedFiles(ContentCatalog.GAMES, games);
        ArrayList<ManagedGames.Game> localMods = catalog.managedFiles(ContentCatalog.MODS, mods);
        ArrayList<ManagedGames.Game> documents = new ArrayList<>();
        for (String category : new String[]{ContentCatalog.GAMES, ContentCatalog.MODS, ContentCatalog.UNCLASSIFIED})
            for (ContentCatalog.Entry entry : catalog.entries(category)) documents.add(localAwareReference(entry, launchContent));
        return new Inventory(localGames, localMods, documents);
    }
    ArrayList<ManagedGames.Game> localGames() { return new ArrayList<>(cache.get().games); }
    ArrayList<ManagedGames.Game> localGamesIfReady() { Inventory loaded = cache.peek(); return loaded == null ? new ArrayList<>() : new ArrayList<>(loaded.games); }
    ArrayList<ManagedGames.Game> localModsIfReady() { Inventory loaded = cache.peek(); return loaded == null ? new ArrayList<>() : new ArrayList<>(loaded.mods); }
    ArrayList<ManagedGames.Game> inventory() { return inventory(false); }
    private ArrayList<ManagedGames.Game> inventory(boolean modsFirst) {
        Inventory loaded = cache.get();
        ArrayList<ManagedGames.Game> result = new ArrayList<>(modsFirst ? loaded.mods : loaded.games);
        result.addAll(modsFirst ? loaded.games : loaded.mods);
        result.addAll(loaded.documents);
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
