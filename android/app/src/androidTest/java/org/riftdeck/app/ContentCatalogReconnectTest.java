package org.riftdeck.app;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.net.Uri;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import java.io.File;
import java.io.FileOutputStream;
import java.util.UUID;
import java.util.Arrays;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.assertFalse;

public final class ContentCatalogReconnectTest {
    @Test public void classifiedReferenceIsSelectedBeforeFingerprintDeduplication() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        String name = "catalog-library-" + UUID.randomUUID() + ".db";
        File databaseFile = context.getDatabasePath(name);
        ContentCatalog catalog = new ContentCatalog(context, name);
        try {
            SQLiteDatabase db = catalog.getWritableDatabase();
            String fingerprint = "bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb";
            db.execSQL("INSERT INTO canonical(id,category,authority,document_id,name,sha256) VALUES(?,?,?,?,?,?)", new Object[]{"unclassified-id", "unclassified", "provider", "a", "DOOM.WAD", fingerprint});
            db.execSQL("INSERT INTO canonical(id,category,authority,document_id,name,sha256) VALUES(?,?,?,?,?,?)", new Object[]{"game-id", "games", "provider", "b", "DOOM.WAD", fingerprint});
            db.execSQL("INSERT INTO inventory_classifications VALUES('unclassified-id','unclassified')");
            db.execSQL("INSERT INTO inventory_classifications VALUES('game-id','games')");
            ManagedGames.Game hidden = new ManagedGames.Game(new File("DOOM.WAD"), WadInfo.reference(1), "unclassified-id", fingerprint, "content://provider/a", true);
            ManagedGames.Game game = new ManagedGames.Game(new File("DOOM.WAD"), WadInfo.reference(1), "game-id", fingerprint, "content://provider/b", true);
            java.util.ArrayList<ManagedGames.Game> visible = LibrarySelection.visibleGames(Arrays.asList(hidden, game),
                id -> !ContentCatalog.GAMES.equals(catalog.classification(id, ContentCatalog.UNCLASSIFIED)));
            assertEquals("game-id", LibrarySelection.deduplicateByFingerprint(visible, java.util.Collections.emptySet()).get(0).hash);
            catalog.classify(Arrays.asList("game-id"), ContentCatalog.MODS);
            assertEquals(ContentCatalog.MODS, catalog.classification("unclassified-id", ContentCatalog.UNCLASSIFIED));
        } finally {
            catalog.close();
            delete(databaseFile);
            delete(new File(databaseFile.getPath() + "-journal"));
            delete(new File(databaseFile.getPath() + "-wal"));
            delete(new File(databaseFile.getPath() + "-shm"));
        }
    }
    @Test public void repositoryRefreshRetainsLocalIdentityAndClassification() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        String name = "catalog-managed-" + UUID.randomUUID() + ".db";
        File databaseFile = context.getDatabasePath(name);
        File root = new File(context.getCacheDir(), "catalog-managed-" + UUID.randomUUID());
        String identity = "cccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccc";
        File games = new File(root, "games"), mods = new File(root, "mods"), dir = new File(games, identity);
        assertTrue(dir.mkdirs());
        File wad = new File(dir, "test.wad"), added = new File(dir, "later.wad");
        try (java.io.DataOutputStream out = new java.io.DataOutputStream(new FileOutputStream(wad))) {
            out.writeBytes("IWAD"); out.writeInt(0); out.writeInt(Integer.reverseBytes(12));
        }
        ContentCatalog catalog = new ContentCatalog(context, name);
        try {
            String preferenceName = "pack-snapshot-" + UUID.randomUUID();
            android.content.SharedPreferences prefs = context.getSharedPreferences(preferenceName, Context.MODE_PRIVATE);
            GamePackStore packs = new GamePackStore(prefs);
            String packId = "11111111-1111-1111-1111-111111111111";
            packs.create(identity, packId, "Fixture pack", 100L);
            packs.saveMods(identity, packId, Arrays.asList("first/a.pk3", "second/b.pk3"), 101L);
            prefs.edit().putLong("pack.last_played." + identity + "." + packId, 100L).commit();
            LibraryRepository repo = new LibraryRepository(catalog, games, mods, new File(root, "launch"), packs);
            assertEquals(identity, repo.games(java.util.Collections.emptySet()).visible.get(0).hash);
            android.os.CancellationSignal cancelled = new android.os.CancellationSignal(); cancelled.cancel();
            LibraryRepository.ScanReport report = repo.scanFolders(java.util.Collections.emptyList(), cancelled, (dirs, files) -> { });
            assertTrue(report.cancelled);
            assertTrue(report.errors.isEmpty());
            LibraryRepository.RegistrationReport registration = repo.registerDocuments(
                java.util.Collections.singletonList(Uri.parse("content://unavailable/document")), ContentCatalog.GAMES, cancelled);
            assertTrue(registration.cancelled); assertEquals(0, registration.registered); assertTrue(registration.errors.isEmpty());
            Thread.currentThread().interrupt();
            try {
                report = repo.scanFolders(java.util.Collections.emptyList(), new android.os.CancellationSignal(), (dirs, files) -> { });
                assertTrue(report.cancelled);
            } finally { Thread.interrupted(); }
            assertEquals(java.util.Collections.singletonList(identity), repo.packBaseIdsIfReady());
            assertEquals(Arrays.asList("first/a.pk3", "second/b.pk3"), repo.packsIfReady(identity).get(0).mods);
            assertEquals(100L, repo.lastPlayed(packId));
            try (java.io.DataOutputStream out = new java.io.DataOutputStream(new FileOutputStream(added))) {
                out.writeBytes("IWAD"); out.writeInt(0); out.writeInt(Integer.reverseBytes(12));
            }
            repo.invalidateCatalogue(); repo.games(java.util.Collections.emptySet());
            assertEquals(1, repo.localGamesIfReady().size());
            repo.invalidate(); repo.games(java.util.Collections.emptySet());
            assertEquals(2, repo.localGamesIfReady().size());
            assertTrue(added.delete());
            repo.invalidate(); repo.games(java.util.Collections.emptySet());
            packs.renameOrDuplicate(identity, packId, packId, "Renamed", false, "", 102L);
            repo.invalidate(); repo.games(java.util.Collections.emptySet());
            assertEquals("Renamed", repo.packsIfReady(identity).get(0).name);
            assertEquals(1, repo.packReferenceCount("first", false));
            context.deleteSharedPreferences(preferenceName);
            repo.classify(java.util.Collections.singletonList(identity), ContentCatalog.MODS);
            repo.invalidate();
            assertTrue(repo.games(java.util.Collections.emptySet()).visible.isEmpty());
            assertEquals(identity, repo.mods(java.util.Collections.emptySet(), true).get(0).hash);
            repo.setExcluded(ContentCatalog.MODS, identity, true);
            repo.invalidate();
            assertTrue(repo.mods(java.util.Collections.emptySet(), true).isEmpty());
            assertEquals(2, count(catalog.getReadableDatabase(), "managed_files"));
        } finally {
            catalog.close(); delete(added); delete(wad); delete(dir); delete(games); delete(root);
            delete(databaseFile); delete(new File(databaseFile.getPath() + "-journal"));
            delete(new File(databaseFile.getPath() + "-wal")); delete(new File(databaseFile.getPath() + "-shm"));
        }
    }
    @Test public void storageReportDistinguishesReferencedAndUnusedCopies() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        String name = "catalog-storage-" + UUID.randomUUID() + ".db";
        File databaseFile = context.getDatabasePath(name);
        File root = new File(context.getCacheDir(), "catalog-storage-" + UUID.randomUUID());
        String identity = "dddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddd";
        File games = new File(root, "games"), gameDir = new File(games, identity), wad = new File(gameDir, "test.wad");
        File launch = new File(root, "launch"), content = new File(launch, "content"), copyDir = new File(content, identity), copy = new File(copyDir, "test.wad");
        assertTrue(gameDir.mkdirs()); assertTrue(copyDir.mkdirs());
        try (java.io.DataOutputStream out = new java.io.DataOutputStream(new FileOutputStream(wad))) {
            out.writeBytes("IWAD"); out.writeInt(0); out.writeInt(Integer.reverseBytes(12));
        }
        try (FileOutputStream out = new FileOutputStream(copy)) { out.write(new byte[]{1, 2, 3}); }
        ContentCatalog catalog = new ContentCatalog(context, name);
        try {
            LibraryRepository repo = new LibraryRepository(catalog, games, new File(root, "mods"), launch);
            LibraryRepository.StorageReport report = repo.storageReport();
            assertEquals(1, report.items.size()); assertEquals(identity, report.items.get(0).hash);
            assertTrue(report.items.get(0).referenced); assertEquals(3, report.usedBytes);
            delete(wad); repo.invalidate(); report = repo.storageReport();
            assertFalse(report.items.get(0).referenced);
        } finally {
            catalog.close(); delete(copy); delete(copyDir); delete(content); delete(launch);
            delete(wad); delete(gameDir); delete(games); delete(root);
            delete(databaseFile); delete(new File(databaseFile.getPath() + "-journal"));
            delete(new File(databaseFile.getPath() + "-wal")); delete(new File(databaseFile.getPath() + "-shm"));
        }
    }
    @Test public void classificationPersistsAndDoesNotReplaceCanonicalIdentity() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        String name = "catalog-classification-" + UUID.randomUUID() + ".db";
        File databaseFile = context.getDatabasePath(name);
        ContentCatalog catalog = new ContentCatalog(context, name);
        try {
            SQLiteDatabase db = catalog.getWritableDatabase();
            db.execSQL("INSERT INTO canonical(id,category,authority,document_id,name) VALUES('old-id','games','provider','doc','game.wad')");
            assertEquals(ContentCatalog.GAMES, catalog.classification("old-id", ContentCatalog.UNCLASSIFIED));
            catalog.classify(Arrays.asList("old-id", "other-id"), ContentCatalog.MODS);
            catalog.close();
            catalog = new ContentCatalog(context, name);
            assertEquals(ContentCatalog.MODS, catalog.classification("old-id", ContentCatalog.GAMES));
            assertEquals(ContentCatalog.MODS, catalog.classification("other-id", ContentCatalog.UNCLASSIFIED));
            assertEquals("old-id", scalar(catalog.getReadableDatabase(), "SELECT id FROM canonical"));
            catalog.classify(Arrays.asList("old-id"), ContentCatalog.UNCLASSIFIED);
            assertEquals(ContentCatalog.UNCLASSIFIED, catalog.classification("old-id", ContentCatalog.GAMES));
        } finally {
            catalog.close();
            delete(databaseFile);
            delete(new File(databaseFile.getPath() + "-journal"));
            delete(new File(databaseFile.getPath() + "-wal"));
            delete(new File(databaseFile.getPath() + "-shm"));
        }
    }
    @Test public void exclusionAndRestoreCoverHistoricalDuplicateIdentities() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        String name = "catalog-duplicates-" + UUID.randomUUID() + ".db";
        File databaseFile = context.getDatabasePath(name);
        ContentCatalog catalog = new ContentCatalog(context, name);
        try {
            SQLiteDatabase db = catalog.getWritableDatabase();
            String fingerprint = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa";
            db.execSQL("INSERT INTO canonical(id,category,authority,document_id,name,sha256) VALUES(?,?,?,?,?,?)", new Object[]{"game-id", "games", "provider", "a", "a.wad", fingerprint});
            db.execSQL("INSERT INTO canonical(id,category,authority,document_id,name,sha256) VALUES(?,?,?,?,?,?)", new Object[]{"mod-id", "mods", "provider", "b", "b.wad", fingerprint});
            catalog.setExcluded(ContentCatalog.GAMES, "game-id", true);
            assertTrue(catalog.isExcluded(ContentCatalog.MODS, "mod-id"));
            assertTrue(catalog.isExcluded(ContentCatalog.GAMES, fingerprint));
            ContentCatalog.InventoryFlags flags = catalog.inventoryFlags();
            assertTrue(flags.isExcluded("game-id"));
            assertTrue(flags.isExcluded("mod-id"));
            assertTrue(flags.isExcluded(fingerprint));
            assertFalse(flags.isExcluded("unrelated"));
            catalog.setExcluded(ContentCatalog.MODS, "mod-id", false);
            assertFalse(catalog.isExcluded(ContentCatalog.GAMES, "game-id"));
            assertEquals(2, count(db, "canonical"));
            catalog.classify(Arrays.asList("game-id"), ContentCatalog.UNCLASSIFIED);
            assertEquals(ContentCatalog.UNCLASSIFIED, catalog.classification("mod-id", ContentCatalog.MODS));
            assertEquals(ContentCatalog.UNCLASSIFIED, catalog.inventoryFlags().classifications.get("mod-id"));
            Uri first = Uri.parse("content://provider/tree/first");
            Uri second = Uri.parse("content://provider/tree/second");
            catalog.addFolder(first, ContentCatalog.GAMES);
            catalog.addFolder(second, ContentCatalog.MODS);
            insertReference(db, first.toString(), "content://provider/document/a", "game-id", "a");
            insertReference(db, second.toString(), "content://provider/document/b", "mod-id", "b");
            assertEquals(2, catalog.locations(ContentCatalog.GAMES, "game-id").size());
            java.util.ArrayList<ContentCatalog.Entry> entries = catalog.entries(ContentCatalog.GAMES);
            assertEquals(catalog.locations(ContentCatalog.GAMES, "game-id"),
                catalog.locationsForEntries(entries).get(ContentCatalog.GAMES + ":game-id"));
            db.execSQL("UPDATE content SET available=0 WHERE canonical_id='game-id'");
            assertTrue(catalog.entries(ContentCatalog.GAMES).get(0).available);
            db.execSQL("UPDATE content SET available=0 WHERE canonical_id='mod-id'");
            assertFalse(catalog.entries(ContentCatalog.GAMES).get(0).available);
            db.execSQL("UPDATE content SET available=1 WHERE canonical_id='mod-id'");
            db.execSQL("UPDATE folders SET available=0 WHERE uri=?", new Object[]{second.toString()});
            assertFalse(catalog.entries(ContentCatalog.GAMES).get(0).available);
            db.execSQL("UPDATE folders SET available=1 WHERE uri=?", new Object[]{second.toString()});
            assertTrue(catalog.entries(ContentCatalog.GAMES).get(0).available);
        } finally {
            catalog.close();
            delete(databaseFile);
            delete(new File(databaseFile.getPath() + "-journal"));
            delete(new File(databaseFile.getPath() + "-wal"));
            delete(new File(databaseFile.getPath() + "-shm"));
        }
    }
    @Test public void bulkExclusionsAreAtomicAndRestorable() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        String name = "catalog-bulk-" + UUID.randomUUID() + ".db";
        File databaseFile = context.getDatabasePath(name);
        ContentCatalog catalog = new ContentCatalog(context, name);
        try {
            catalog.setExcludedBulk(Arrays.asList(ContentCatalog.GAMES, ContentCatalog.MODS), Arrays.asList("game", "mod"), true);
            assertTrue(catalog.isExcluded(ContentCatalog.GAMES, "game"));
            assertTrue(catalog.isExcluded(ContentCatalog.MODS, "mod"));
            try {
                catalog.setExcludedBulk(Arrays.asList(ContentCatalog.GAMES, "invalid"), Arrays.asList("game", "mod"), false);
                throw new AssertionError("invalid selection was accepted");
            } catch (IllegalArgumentException expected) { }
            assertTrue(catalog.isExcluded(ContentCatalog.GAMES, "game"));
            catalog.close();
            catalog = new ContentCatalog(context, name);
            assertTrue(catalog.isExcluded(ContentCatalog.MODS, "mod"));
            catalog.setExcludedBulk(Arrays.asList(ContentCatalog.GAMES, ContentCatalog.MODS), Arrays.asList("game", "mod"), false);
            assertFalse(catalog.isExcluded(ContentCatalog.GAMES, "game"));
            assertFalse(catalog.isExcluded(ContentCatalog.MODS, "mod"));
        } finally {
            catalog.close();
            delete(databaseFile);
            delete(new File(databaseFile.getPath() + "-journal"));
            delete(new File(databaseFile.getPath() + "-wal"));
            delete(new File(databaseFile.getPath() + "-shm"));
        }
    }
    @Test public void exclusionSurvivesReopenAndReferenceUpdatesAndCanBeRestored() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        String name = "catalog-exclusion-" + UUID.randomUUID() + ".db";
        File databaseFile = context.getDatabasePath(name);
        Uri folder = Uri.parse("content://provider/tree/root");
        ContentCatalog catalog = new ContentCatalog(context, name);
        try {
            catalog.addFolder(folder, ContentCatalog.GAMES);
            SQLiteDatabase db = catalog.getWritableDatabase();
            insertReference(db, folder.toString(), "content://provider/document/game", "game-id", "game");
            catalog.setExcluded(ContentCatalog.GAMES, "game-id", true);
            catalog.setExcluded(ContentCatalog.MODS, "mod-id", true);
            catalog.close();
            catalog = new ContentCatalog(context, name);
            assertTrue(catalog.isExcluded(ContentCatalog.GAMES, "game-id"));
            assertTrue(catalog.isExcluded(ContentCatalog.MODS, "mod-id"));
            db = catalog.getWritableDatabase();
            db.execSQL("UPDATE content SET available=0 WHERE folder_uri=?", new Object[]{folder.toString()});
            db.execSQL("UPDATE content SET available=1 WHERE folder_uri=?", new Object[]{folder.toString()});
            assertTrue(catalog.isExcluded(ContentCatalog.GAMES, "game-id"));
            assertEquals("game-id", scalar(db, "SELECT canonical_id FROM content"));
            catalog.setExcluded(ContentCatalog.GAMES, "game-id", false);
            assertFalse(catalog.isExcluded(ContentCatalog.GAMES, "game-id"));
            assertTrue(catalog.isExcluded(ContentCatalog.MODS, "mod-id"));
            assertEquals(1, count(db, "content"));
        } finally {
            catalog.close();
            delete(databaseFile);
            delete(new File(databaseFile.getPath() + "-journal"));
            delete(new File(databaseFile.getPath() + "-wal"));
            delete(new File(databaseFile.getPath() + "-shm"));
        }
    }
    @Test public void removingFolderOnlyRemovesItsReferences() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        String name = "catalog-remove-" + UUID.randomUUID() + ".db";
        File databaseFile = context.getDatabasePath(name);
        File original = File.createTempFile("catalog-original-", ".wad", context.getCacheDir());
        Uri first = Uri.parse("content://provider/tree/first");
        Uri second = Uri.parse("content://provider/tree/second");
        ContentCatalog catalog = new ContentCatalog(context, name);
        try {
            try (FileOutputStream out = new FileOutputStream(original)) { out.write(42); }
            catalog.addFolder(first, ContentCatalog.GAMES);
            catalog.addFolder(second, ContentCatalog.MODS);
            SQLiteDatabase db = catalog.getWritableDatabase();
            insertReference(db, first.toString(), Uri.fromFile(original).toString(), "first-id", "first");
            insertReference(db, second.toString(), "content://provider/document/second", "second-id", "second");
            catalog.removeFolder(first);
            assertEquals(1, count(db, "folders"));
            assertEquals(second.toString(), scalar(db, "SELECT uri FROM folders"));
            assertEquals(1, count(db, "content"));
            assertEquals("second-id", scalar(db, "SELECT canonical_id FROM content"));
            assertTrue(original.isFile());
            assertEquals(1, original.length());
        } finally {
            catalog.close();
            delete(databaseFile);
            delete(new File(databaseFile.getPath() + "-journal"));
            delete(new File(databaseFile.getPath() + "-wal"));
            delete(new File(databaseFile.getPath() + "-shm"));
            delete(original);
        }
    }
    @Test public void reconnectMergesOldReferencesAndKeepsThemUnavailableUntilRescanned() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        String databaseName = "content-catalog-reconnect-" + UUID.randomUUID() + ".db";
        File databaseFile = context.getDatabasePath(databaseName);
        Uri oldTree = Uri.parse("content://provider/tree/old");
        Uri newTree = Uri.parse("content://provider/tree/new");
        String oldContent = "content://provider/tree/old/document/game";
        String newContent = "content://provider/tree/new/document/game";
        ContentCatalog catalog = new ContentCatalog(context, databaseName);
        try {
            catalog.addFolder(oldTree, ContentCatalog.GAMES);
            catalog.addFolder(newTree, ContentCatalog.GAMES);
            SQLiteDatabase db = catalog.getWritableDatabase();
            insertReference(db, oldTree.toString(), oldContent, "old-game-id", "old-game");
            insertReference(db, newTree.toString(), newContent, "new-game-id", "new-game");

            catalog.reconnectFolder(oldTree, newTree, ContentCatalog.GAMES);

            assertEquals(1, count(db, "folders"));
            assertEquals(newTree.toString(), scalar(db, "SELECT uri FROM folders"));
            assertEquals(2, count(db, "content"));
            assertEquals(0, scalarInt(db, "SELECT available FROM content WHERE document_uri=?",
                new String[]{oldContent}));
            assertEquals(1, scalarInt(db, "SELECT available FROM content WHERE document_uri=?",
                new String[]{newContent}));
            assertEquals("old-game-id", scalar(db,
                "SELECT canonical_id FROM content WHERE document_uri=?", new String[]{oldContent}));
            assertEquals("new-game-id", scalar(db,
                "SELECT canonical_id FROM content WHERE document_uri=?", new String[]{newContent}));
        } finally {
            catalog.close();
            delete(databaseFile);
            delete(new File(databaseFile.getPath() + "-journal"));
            delete(new File(databaseFile.getPath() + "-wal"));
            delete(new File(databaseFile.getPath() + "-shm"));
        }
    }

    private static void insertReference(SQLiteDatabase db, String folder, String uri,
                                        String canonicalId, String documentId) {
        db.execSQL(
            "INSERT INTO content(folder_uri,document_uri,document_id,name,size,modified,canonical_id,available) " +
            "VALUES(?,?,?,?,?,?,?,1)",
            new Object[]{folder, uri, documentId, documentId + ".wad", 1, 1, canonicalId});
    }

    private static int count(SQLiteDatabase db, String table) {
        return scalarInt(db, "SELECT COUNT(*) FROM " + table, null);
    }

    private static int scalarInt(SQLiteDatabase db, String query, String[] args) {
        try (Cursor cursor = db.rawQuery(query, args)) {
            if (!cursor.moveToFirst()) throw new AssertionError("Query returned no rows");
            return cursor.getInt(0);
        }
    }

    private static String scalar(SQLiteDatabase db, String query) {
        return scalar(db, query, null);
    }

    private static String scalar(SQLiteDatabase db, String query, String[] args) {
        try (Cursor cursor = db.rawQuery(query, args)) {
            if (!cursor.moveToFirst()) throw new AssertionError("Query returned no rows");
            return cursor.getString(0);
        }
    }

    private static void delete(File file) {
        if (file.exists() && !file.delete()) throw new AssertionError("Could not delete test file " + file.getName());
    }
}
