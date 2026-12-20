package org.riftdeck.app;

import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.HashMap;
import android.net.Uri;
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
        final ArrayList<ContentCatalog.Entry> entries;
        final ArrayList<Uri> folders;
        final ArrayList<ContentCatalog.Folder> folderDetails;
        final HashMap<String, ArrayList<String>> locationLists;
        final HashMap<String, String> classifications;
        final HashSet<String> excluded;
        final HashMap<String, Integer> locations;
        final HashMap<String, ContentCatalog.UserMetadata> metadata;
        Inventory(ArrayList<ManagedGames.Game> games, ArrayList<ManagedGames.Game> mods,
                  ArrayList<ManagedGames.Game> documents, ArrayList<ContentCatalog.Entry> entries,
                  ArrayList<Uri> folders, HashMap<String, String> classifications,
                  HashSet<String> excluded, HashMap<String, Integer> locations,
                  HashMap<String, ContentCatalog.UserMetadata> metadata, ArrayList<ContentCatalog.Folder> folderDetails,
                  HashMap<String, ArrayList<String>> locationLists) {
            this.games = games; this.mods = mods; this.documents = documents; this.entries = entries;
            this.folders = folders; this.folderDetails = folderDetails; this.locationLists = locationLists; this.classifications = classifications; this.excluded = excluded; this.locations = locations; this.metadata = metadata;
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
        ArrayList<ContentCatalog.Entry> entries = new ArrayList<>();
        HashMap<String, Integer> locations = new HashMap<>();
        HashMap<String, ArrayList<String>> locationLists = new HashMap<>();
        String[] categories = {ContentCatalog.GAMES, ContentCatalog.MODS, ContentCatalog.UNCLASSIFIED};
        for (String category : categories) for (ContentCatalog.Entry entry : catalog.entries(category)) {
            entries.add(entry);
            documents.add(localAwareReference(entry, launchContent));
            ArrayList<String> found = catalog.locations(category, entry.id);
            locationLists.put(category + ":" + entry.id, found);
            locations.put(category + ":" + entry.id, found.size());
        }
        HashMap<String, String> classifications = new HashMap<>();
        HashSet<String> excluded = new HashSet<>();
        ArrayList<ManagedGames.Game> all = new ArrayList<>(localGames); all.addAll(localMods); all.addAll(documents);
        for (ManagedGames.Game game : all) {
            if (classifications.containsKey(game.hash)) continue;
            classifications.put(game.hash, catalog.classification(game.hash, null));
            for (String category : categories) if (catalog.isExcluded(category, game.hash)) excluded.add(category + ":" + game.hash);
        }
        return new Inventory(localGames, localMods, documents, entries, catalog.folders(), classifications, excluded, locations, catalog.userMetadata(), catalog.folderDetails(), locationLists);
    }
    ArrayList<ContentCatalog.Entry> entriesIfReady(String category) {
        ArrayList<ContentCatalog.Entry> result = new ArrayList<>(); Inventory loaded = cache.peek();
        if (loaded != null) for (ContentCatalog.Entry entry : loaded.entries) if (category.equals(entry.category)) result.add(entry);
        return result;
    }
    int locationCount(String category, String id) {
        Inventory loaded = cache.peek(); Integer count = loaded == null ? null : loaded.locations.get(category + ":" + id);
        return count == null ? 0 : count;
    }
    ArrayList<ContentCatalog.Folder> folderDetailsIfReady() {
        Inventory loaded = cache.peek(); return loaded == null ? new ArrayList<>() : new ArrayList<>(loaded.folderDetails);
    }
    ArrayList<String> locationsIfReady(String category, String id) {
        Inventory loaded = cache.peek(); ArrayList<String> found = loaded == null ? null : loaded.locationLists.get(category + ":" + id);
        return found == null ? new ArrayList<>() : new ArrayList<>(found);
    }
    ArrayList<Uri> foldersIfReady() { Inventory loaded = cache.peek(); return loaded == null ? new ArrayList<>() : new ArrayList<>(loaded.folders); }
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
    boolean favourite(String id) { Inventory loaded = cache.peek(); ContentCatalog.UserMetadata data = loaded == null ? null : loaded.metadata.get(id); return data != null && data.favourite; }
    long lastPlayed(String id) { Inventory loaded = cache.peek(); ContentCatalog.UserMetadata data = loaded == null ? null : loaded.metadata.get(id); return data == null ? 0 : data.lastPlayed; }
    ArrayList<String> tags(String id) { Inventory loaded = cache.peek(); ContentCatalog.UserMetadata data = loaded == null ? null : loaded.metadata.get(id); return data == null ? new ArrayList<>() : new ArrayList<>(data.tags); }
    void setFavourite(String id, boolean favourite) { catalog.setFavourite(id, favourite); }
    void setTags(String id, java.util.List<String> tags) { catalog.setTags(id, tags); }
    void recordPlayed(String id, long timestamp) { catalog.recordPlayed(id, timestamp); }
    String classification(String id, String fallback) {
        Inventory loaded = cache.peek();
        if (loaded != null && loaded.classifications.containsKey(id)) {
            String value = loaded.classifications.get(id); return value == null ? fallback : value;
        }
        return fallback;
    }
    boolean isExcluded(String category, String id) {
        Inventory loaded = cache.peek(); return loaded != null && loaded.excluded.contains(category + ":" + id);
    }
    void classify(java.util.List<String> ids, String category) { catalog.classify(ids, category); }
    void setExcluded(String category, String id, boolean excluded) { catalog.setExcluded(category, id, excluded); }
    void setExcludedBulk(java.util.List<String> categories, java.util.List<String> ids, boolean excluded) {
        catalog.setExcludedBulk(categories, ids, excluded);
    }
    private boolean hidden(String category, String id) {
        return isExcluded(category, id) || !category.equals(classification(id, category));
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
