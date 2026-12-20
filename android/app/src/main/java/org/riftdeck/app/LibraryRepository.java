package org.riftdeck.app;

import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.HashMap;
import android.net.Uri;
import java.util.Set;

/** Combines existing managed files and catalogue references without changing their identities. */
final class LibraryRepository {
    static final class StorageItem {
        final String hash, name; final long bytes; final boolean referenced;
        StorageItem(String hash, String name, long bytes, boolean referenced) {
            this.hash = hash; this.name = name; this.bytes = bytes; this.referenced = referenced;
        }
    }
    static final class StorageReport {
        final ArrayList<StorageItem> items = new ArrayList<>();
        long totalBytes, usableBytes, usedBytes;
    }
    static final class RegistrationReport {
        int registered; boolean cancelled;
        final ArrayList<String> errors = new ArrayList<>();
    }
    static final class ScanReport {
        int added, updated, relocated, duplicates, missing, inaccessible, availableIndividuals;
        boolean cancelled;
        final ArrayList<String> errors = new ArrayList<>();
    }
    static final class Snapshot {
        final ArrayList<ManagedGames.Game> available, visible;
        Snapshot(ArrayList<ManagedGames.Game> available, ArrayList<ManagedGames.Game> visible) {
            this.available = available; this.visible = visible;
        }
    }
    private final ContentCatalog catalog;
    private final File games, mods, launchContent;
    private final SnapshotCache<Inventory> cache;
    private final SnapshotCache<ManagedFiles> managedCache;
    private final SnapshotCache<HashMap<String, ArrayList<GamePackLibrary.Pack>>> packCache;
    private final GamePackStore packStore;
    private static final class ManagedFiles {
        final ArrayList<ManagedGames.Game> games, mods;
        ManagedFiles(ArrayList<ManagedGames.Game> games, ArrayList<ManagedGames.Game> mods) { this.games = games; this.mods = mods; }
    }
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
        this(catalog, games, mods, launchContent, null);
    }
    LibraryRepository(ContentCatalog catalog, File games, File mods, File launchContent, GamePackStore packStore) {
        this.catalog = catalog; this.games = games; this.mods = mods; this.launchContent = launchContent; this.packStore = packStore;
        this.managedCache = new SnapshotCache<>(this::loadManagedFiles);
        this.cache = new SnapshotCache<>(this::loadInventory);
        this.packCache = new SnapshotCache<>(this::loadPacks);
    }
    StorageReport storageReport() {
        Inventory loaded = cache.get(); StorageReport report = new StorageReport();
        HashSet<String> referenced = new HashSet<>();
        HashMap<String, ArrayList<String>> labels = new HashMap<>();
        for (ContentCatalog.Entry entry : loaded.entries) {
            if (entry.fingerprint == null || (!ContentCatalog.GAMES.equals(entry.category) && !ContentCatalog.MODS.equals(entry.category))) continue;
            referenced.add(entry.fingerprint);
            ArrayList<String> names = labels.get(entry.fingerprint);
            if (names == null) { names = new ArrayList<>(); labels.put(entry.fingerprint, names); }
            names.add((ContentCatalog.GAMES.equals(entry.category) ? "Game: " : "Mod: ") + entry.name);
        }
        for (ManagedGames.Game game : loaded.games) if (game.fingerprint != null) referenced.add(game.fingerprint);
        for (ManagedGames.Game mod : loaded.mods) if (mod.fingerprint != null) referenced.add(mod.fingerprint);
        for (LocalResourceStorage.Item item : LocalResourceStorage.list(launchContent)) {
            ArrayList<String> names = labels.get(item.hash);
            String name = names == null ? item.names : android.text.TextUtils.join(", ", names);
            report.items.add(new StorageItem(item.hash, name, item.bytes, referenced.contains(item.hash)));
            report.usedBytes += item.bytes;
        }
        File root = launchContent.getParentFile();
        if (root != null) { report.totalBytes = root.getTotalSpace(); report.usableBytes = root.getUsableSpace(); }
        return report;
    }
    ArrayList<Uri> folders() { return new ArrayList<>(cache.get().folders); }
    void removeFolder(Uri folder) { catalog.removeFolder(folder); }
    void registerFolder(Uri tree, String category, Uri previous) {
        if (previous == null) catalog.addFolder(tree, category);
        else catalog.reconnectFolder(previous, tree, category);
    }
    int removeMissingReferences() { return catalog.removeMissingReferences(); }
    RegistrationReport registerDocuments(java.util.List<Uri> uris, String category, android.os.CancellationSignal cancellation) {
        RegistrationReport report = new RegistrationReport();
        for (Uri uri : uris) {
            if (cancellation.isCanceled() || Thread.currentThread().isInterrupted()) break;
            try { registerDocument(uri, category, null, cancellation); report.registered++; }
            catch (Exception e) {
                if (!cancellation.isCanceled() && !Thread.currentThread().isInterrupted()) report.errors.add(uri + ": " + errorMessage(e));
            }
        }
        report.cancelled = cancellation.isCanceled() || Thread.currentThread().isInterrupted();
        return report;
    }
    void registerDocument(Uri uri, String category, String expectedId, android.os.CancellationSignal cancellation) throws java.io.IOException {
        catalog.registerDocument(uri, category, expectedId, cancellation);
    }
    ScanReport scanFolders(java.util.List<Uri> folders, android.os.CancellationSignal cancellation, ContentCatalog.Progress progress) {
        ScanReport report = new ScanReport();
        for (Uri tree : folders) {
            if (cancellation.isCanceled() || Thread.currentThread().isInterrupted()) break;
            try {
                ContentCatalog.ScanStats stats = catalog.scan(tree, cancellation, progress);
                report.added += stats.added; report.updated += stats.updated; report.relocated += stats.relocated;
                report.duplicates += stats.duplicates; report.missing += stats.missing;
            } catch (Exception e) {
                if (!cancellation.isCanceled() && !Thread.currentThread().isInterrupted()) { report.errors.add(tree + ": " + errorMessage(e)); report.inaccessible++; }
            }
        }
        if (!cancellation.isCanceled() && !Thread.currentThread().isInterrupted()) try {
            ContentCatalog.Revalidation result = catalog.revalidateIndividuals(cancellation);
            report.availableIndividuals = result.available; report.inaccessible += result.inaccessible;
        } catch (Exception e) { if (!cancellation.isCanceled() && !Thread.currentThread().isInterrupted()) report.errors.add(errorMessage(e)); }
        report.cancelled = cancellation.isCanceled() || Thread.currentThread().isInterrupted();
        return report;
    }
    private static String errorMessage(Exception e) { return e.getMessage() == null ? e.toString() : e.getMessage(); }
    static ManagedGames.Game localAwareReference(ContentCatalog.Entry entry, File root) {
        return new ManagedGames.Game(new File(entry.name), WadInfo.reference(entry.size),
            entry.id, entry.fingerprint, entry.uri, entry.available ||
                PrivateContent.hasLocalCopy(root, entry.name, entry.fingerprint));
    }
    void invalidate() { managedCache.invalidate(); invalidateCatalogue(); }
    void invalidateCatalogue() { cache.invalidate(); packCache.invalidate(); }
    void invalidatePacks() { packCache.invalidate(); }
    private ManagedFiles loadManagedFiles() {
        ManagedFiles discovered = new ManagedFiles(ManagedGames.list(games), ManagedGames.listMods(mods));
        catalog.reconcileManaged(discovered.games, discovered.mods);
        return discovered;
    }
    private Inventory loadInventory() {
        managedCache.get();
        ArrayList<ManagedGames.Game> localGames = catalog.managedFiles(ContentCatalog.GAMES, games);
        ArrayList<ManagedGames.Game> localMods = catalog.managedFiles(ContentCatalog.MODS, mods);
        ArrayList<ManagedGames.Game> documents = new ArrayList<>();
        ArrayList<ContentCatalog.Entry> entries = new ArrayList<>();
        HashMap<String, Integer> locations = new HashMap<>();
        String[] categories = {ContentCatalog.GAMES, ContentCatalog.MODS, ContentCatalog.UNCLASSIFIED};
        for (String category : categories) for (ContentCatalog.Entry entry : catalog.entries(category)) {
            entries.add(entry);
            documents.add(localAwareReference(entry, launchContent));
        }
        HashMap<String, ArrayList<String>> locationLists = catalog.locationsForEntries(entries);
        for (java.util.Map.Entry<String, ArrayList<String>> location : locationLists.entrySet())
            locations.put(location.getKey(), location.getValue().size());
        ContentCatalog.InventoryFlags flags = catalog.inventoryFlags();
        HashMap<String, String> classifications = flags.classifications;
        HashSet<String> excluded = new HashSet<>();
        ArrayList<ManagedGames.Game> all = new ArrayList<>(localGames); all.addAll(localMods); all.addAll(documents);
        for (ManagedGames.Game game : all) {
            if (flags.isExcluded(game.hash)) for (String category : categories) excluded.add(category + ":" + game.hash);
        }
        return new Inventory(localGames, localMods, documents, entries, catalog.folders(), classifications, excluded, locations, catalog.userMetadata(), catalog.folderDetails(), locationLists);
    }
    private HashMap<String, ArrayList<GamePackLibrary.Pack>> loadPacks() {
        HashMap<String, ArrayList<GamePackLibrary.Pack>> packs = new HashMap<>();
        if (packStore != null) {
            java.util.Map<String, ?> preferences = packStore.snapshot();
            HashMap<String, ContentCatalog.UserMetadata> existing = catalog.userMetadata();
            for (String base : GamePackLibrary.baseIds(preferences)) {
                ArrayList<GamePackLibrary.Pack> list = GamePackLibrary.forBase(base, preferences);
                packs.put(base, list);
                for (GamePackLibrary.Pack pack : list) {
                    Object previous = preferences.get("pack.last_played." + base + "." + pack.id);
                    ContentCatalog.UserMetadata metadata = existing.get(pack.id);
                    if (previous instanceof Long && (Long) previous > 0 && (metadata == null || metadata.lastPlayed < (Long) previous))
                        catalog.recordPlayed(pack.id, (Long) previous);
                }
            }
        }
        return packs;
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
    ArrayList<String> packBaseIds() {
        ArrayList<String> result = new ArrayList<>(packCache.get().keySet()); java.util.Collections.sort(result); return result;
    }
    ArrayList<String> packBaseIdsIfReady() {
        HashMap<String, ArrayList<GamePackLibrary.Pack>> loaded = packCache.peek(); ArrayList<String> result = loaded == null ? new ArrayList<>() : new ArrayList<>(loaded.keySet());
        java.util.Collections.sort(result); return result;
    }
    ArrayList<GamePackLibrary.Pack> packsIfReady(String base) {
        HashMap<String, ArrayList<GamePackLibrary.Pack>> loaded = packCache.peek(); ArrayList<GamePackLibrary.Pack> found = loaded == null ? null : loaded.get(base);
        return found == null ? new ArrayList<>() : new ArrayList<>(found);
    }
    int packReferenceCount(String identity, boolean baseGame) {
        int count = 0;
        HashMap<String, ArrayList<GamePackLibrary.Pack>> loaded = packCache.peek();
        if (loaded == null) return 0;
        for (java.util.Map.Entry<String, ArrayList<GamePackLibrary.Pack>> entry : loaded.entrySet())
            for (GamePackLibrary.Pack pack : entry.getValue())
                if (baseGame ? entry.getKey().equals(identity) : referencesMod(pack, identity)) count++;
        return count;
    }
    private static boolean referencesMod(GamePackLibrary.Pack pack, String identity) {
        for (String mod : pack.mods) if (mod.startsWith(identity + "/")) return true;
        return false;
    }
    ArrayList<ManagedGames.Game> localGames() { return new ArrayList<>(cache.get().games); }
    ArrayList<ManagedGames.Game> localGamesIfReady() { Inventory loaded = cache.peek(); return loaded == null ? new ArrayList<>() : new ArrayList<>(loaded.games); }
    ArrayList<ManagedGames.Game> localModsIfReady() { Inventory loaded = cache.peek(); return loaded == null ? new ArrayList<>() : new ArrayList<>(loaded.mods); }
    ArrayList<ManagedGames.Game> inventory() { return inventory(false); }
    private ArrayList<ManagedGames.Game> inventory(boolean modsFirst) {
        return inventory(cache.get(), modsFirst);
    }
    private ArrayList<ManagedGames.Game> inventory(Inventory loaded, boolean modsFirst) {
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
    private static boolean hidden(Inventory loaded, String category, String id) {
        String classification = loaded.classifications.get(id);
        return loaded.excluded.contains(category + ":" + id) || (classification != null && !category.equals(classification));
    }
    Snapshot games(Set<String> preserve) {
        packCache.get();
        return games(cache.get(), preserve);
    }
    private Snapshot games(Inventory loaded, Set<String> preserve) {
        ArrayList<ManagedGames.Game> inventory = inventory(loaded, false);
        ArrayList<ManagedGames.Game> candidates = LibrarySelection.availableGames(inventory);
        ArrayList<ManagedGames.Game> visible = LibrarySelection.deduplicateByFingerprint(
            LibrarySelection.visibleGames(candidates, id -> hidden(loaded, ContentCatalog.GAMES, id)), preserve);
        ArrayList<ManagedGames.Game> available = LibrarySelection.deduplicateByFingerprint(candidates, preserve);
        HashSet<String> present = new HashSet<>();
        for (ManagedGames.Game item : available) present.add(item.hash);
        for (ManagedGames.Game item : inventory)
            if (item.available && preserve.contains(item.hash) && present.add(item.hash)) available.add(item);
        for (ManagedGames.Game item : visible) if (present.add(item.hash)) available.add(item);
        return new Snapshot(available, visible);
    }
    PackManifest exportPack(String name, ManagedGames.Game base, java.util.List<String> selected) throws java.io.IOException {
        HashSet<String> preserve = new HashSet<>();
        for (String id : selected) { int slash = id.indexOf('/'); if (slash > 0) preserve.add(id.substring(0, slash)); }
        return PackResolution.manifest(name, base, selected, mods(preserve, false));
    }
    PackResolution resolvePack(PackManifest manifest) throws java.io.IOException {
        Inventory loaded = cache.get();
        return PackResolution.resolve(manifest, games(loaded, java.util.Collections.emptySet()).visible,
            mods(loaded, java.util.Collections.emptySet(), false));
    }
    ArrayList<ManagedGames.Game> mods(Set<String> preserve, boolean visibleOnly) {
        return mods(cache.get(), preserve, visibleOnly);
    }
    ArrayList<ManagedGames.Game> modsIfReady(Set<String> preserve, boolean visibleOnly) {
        Inventory loaded = cache.peek(); return loaded == null ? new ArrayList<>() : mods(loaded, preserve, visibleOnly);
    }
    private ArrayList<ManagedGames.Game> mods(Inventory loaded, Set<String> preserve, boolean visibleOnly) {
        ArrayList<ManagedGames.Game> candidates = LibrarySelection.availableGames(inventory(loaded, true));
        if (visibleOnly) candidates = LibrarySelection.visibleGames(candidates, id -> hidden(loaded, ContentCatalog.MODS, id));
        return LibrarySelection.deduplicateMods(candidates, preserve);
    }
}
