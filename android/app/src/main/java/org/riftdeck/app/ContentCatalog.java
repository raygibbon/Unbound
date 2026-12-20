package org.riftdeck.app;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.net.Uri;
import android.os.CancellationSignal;
import android.os.OperationCanceledException;
import android.provider.DocumentsContract;
import android.util.Log;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Locale;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/** Persistent catalogue of provider references and app-managed files. */
final class ContentCatalog extends SQLiteOpenHelper {
    interface Progress { void update(int directories, int files); }
    static final String GAMES = "games", MODS = "mods", UNCLASSIFIED = "unclassified";
    private static final int SCHEMA_VERSION = 9;
    static final class Folder {
        final Uri uri; final String category; final int count; final boolean available;
        Folder(Uri uri, String category, int count, boolean available) { this.uri = uri; this.category = category; this.count = count; this.available = available; }
    }
    static final class Entry {
        final String id, uri, folder, name, category;
        final String fingerprint;
        final long size, modified;
        final boolean available;
        Entry(String id, String uri, String folder, String name, String category, String fingerprint,
              long size, long modified, boolean available) {
            this.id = id; this.uri = uri; this.folder = folder; this.name = name; this.category = category;
            this.fingerprint = fingerprint; this.size = size; this.modified = modified; this.available = available;
        }
    }
    private final ContentResolver resolver;
    private final Context resolverContext;
    private final String databaseName;
    private boolean migrationBackupChecked;
    private static String identity(String category, String authority, String documentId) {
        try {
            MessageDigest hash = MessageDigest.getInstance("SHA-256");
            // Length prefixes avoid ambiguity without reading document contents.
            for (String value : new String[]{category, authority, documentId}) {
                byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
                hash.update(new byte[]{(byte)(bytes.length >>> 24), (byte)(bytes.length >>> 16), (byte)(bytes.length >>> 8), (byte)bytes.length});
                hash.update(bytes);
            }
            StringBuilder out = new StringBuilder();
            for (byte b : hash.digest()) out.append(String.format(Locale.ROOT, "%02x", b & 255));
            return out.toString();
        } catch (NoSuchAlgorithmException e) { throw new AssertionError(e); }
    }
    /** One logical document per category, preferring an available tree grant. */
    ArrayList<Entry> entries(String category) {
        if (!GAMES.equals(category) && !MODS.equals(category) && !UNCLASSIFIED.equals(category)) throw new IllegalArgumentException("Invalid category");
        LinkedHashMap<String, Entry> result = new LinkedHashMap<>();
        try (Cursor c = getReadableDatabase().rawQuery(
            "SELECT c.canonical_id,c.document_uri,c.folder_uri,k.name,k.size,k.modified,k.sha256,c.available,f.available " +
            "FROM content c JOIN folders f ON f.uri=c.folder_uri JOIN canonical k ON k.id=c.canonical_id WHERE f.category=? ORDER BY k.name COLLATE NOCASE,c.document_uri", new String[]{category})) {
            while (c.moveToNext()) {
                String id = c.getString(0), uri = c.getString(1), fingerprint = c.getString(6);
                String key = id;
                boolean available = c.getInt(7) != 0 && c.getInt(8) != 0;
                Entry entry = new Entry(id, uri, c.getString(2), c.getString(3), category, fingerprint,
                    c.isNull(4) ? -1 : c.getLong(4), c.isNull(5) ? -1 : c.getLong(5), available);
                Entry prior = result.get(key);
                if (prior == null || (!prior.available && available)) result.put(key, entry);
            }
        }
        try (Cursor c = getReadableDatabase().rawQuery("SELECT i.canonical_id,i.uri,k.name,k.size,k.sha256,i.available FROM individual i JOIN canonical k ON k.id=i.canonical_id WHERE i.category=? ORDER BY k.name COLLATE NOCASE,i.uri", new String[]{category})) {
            while (c.moveToNext()) {
                String id = c.getString(0), fingerprint = c.getString(4);
                String key = id;
                Entry entry = new Entry(id, c.getString(1), null, c.getString(2), category, fingerprint,
                    c.isNull(3) ? -1 : c.getLong(3), -1, c.getInt(5) != 0);
                Entry prior = result.get(key);
                if (prior == null || (!prior.available && entry.available)) result.put(key, entry);
            }
        }
        HashSet<String> availableFingerprints = null;
        ArrayList<Entry> entries = new ArrayList<>();
        for (Entry entry : result.values()) {
            if (!entry.available && entry.fingerprint != null && availableFingerprints == null)
                availableFingerprints = availableFingerprints();
            boolean available = entry.available || (entry.fingerprint != null && availableFingerprints != null && availableFingerprints.contains(entry.fingerprint));
            entries.add(available == entry.available ? entry : new Entry(entry.id, entry.uri, entry.folder, entry.name,
                entry.category, entry.fingerprint, entry.size, entry.modified, available));
        }
        return entries;
    }
    private HashSet<String> availableFingerprints() {
        HashSet<String> result = new HashSet<>();
        try (Cursor c = getReadableDatabase().rawQuery(
            "SELECT k.sha256 FROM canonical k JOIN content c ON c.canonical_id=k.id JOIN folders f ON f.uri=c.folder_uri " +
            "WHERE k.sha256 IS NOT NULL AND c.available=1 AND f.available=1 UNION " +
            "SELECT k.sha256 FROM canonical k JOIN individual i ON i.canonical_id=k.id WHERE k.sha256 IS NOT NULL AND i.available=1", null)) {
            while (c.moveToNext()) result.add(c.getString(0));
        }
        return result;
    }
    ArrayList<Uri> folders() {
        ArrayList<Uri> result = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery("SELECT uri FROM folders ORDER BY uri", null)) {
            while (c.moveToNext()) result.add(Uri.parse(c.getString(0)));
        }
        return result;
    }

    ArrayList<Folder> folderDetails() {
        ArrayList<Folder> result = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery("SELECT f.uri,f.category,f.available,COUNT(c.document_uri) FROM folders f LEFT JOIN content c ON c.folder_uri=f.uri GROUP BY f.uri,f.category,f.available ORDER BY f.uri", null)) {
            while (c.moveToNext()) result.add(new Folder(Uri.parse(c.getString(0)), c.getString(1), c.getInt(3), c.getInt(2) != 0));
        }
        return result;
    }
    void removeFolder(Uri uri) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            db.delete("content", "folder_uri=?", new String[]{uri.toString()});
            db.delete("folders", "uri=?", new String[]{uri.toString()});
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
    }

    ContentCatalog(Context context) {
        this(context, "content-catalog.db");
    }

    ContentCatalog(Context context, String databaseName) {
        super(context, databaseName, null, SCHEMA_VERSION);
        resolverContext = context.getApplicationContext();
        resolver = resolverContext.getContentResolver();
        this.databaseName = databaseName;
    }
    @Override public synchronized SQLiteDatabase getWritableDatabase() {
        ensureMigrationBackup();
        return super.getWritableDatabase();
    }
    @Override public synchronized SQLiteDatabase getReadableDatabase() {
        ensureMigrationBackup();
        return super.getReadableDatabase();
    }

    private void ensureMigrationBackup() {
        if (migrationBackupChecked) return;
        backupBeforeMigration();
        migrationBackupChecked = true;
    }

    private void backupBeforeMigration() {
        File databaseFile = resolverContext.getDatabasePath(databaseName);
        if (!databaseFile.isFile()) return;
        SQLiteDatabase source = null;
        File temporary = null;
        String backupName = null;
        boolean backupAttached = false;
        try {
            source = SQLiteDatabase.openDatabase(databaseFile.getPath(), null, SQLiteDatabase.OPEN_READWRITE);
            int version = source.getVersion();
            if (version >= SCHEMA_VERSION) return;
            String prefix = databaseName.endsWith(".db") ? databaseName.substring(0, databaseName.length() - 3) : databaseName;
            backupName = prefix + ".pre-v" + version + ".db";
            File backupDirectory = new File(resolverContext.getFilesDir(), "catalogue-backups");
            if (!backupDirectory.isDirectory() && !backupDirectory.mkdirs())
                throw new IOException("Cannot create catalogue backup directory");
            File backup = new File(backupDirectory, backupName);
            if (backup.exists()) return;
            temporary = new File(backupDirectory, backupName + ".tmp");
            if (temporary.exists() && !temporary.delete()) throw new IOException("Cannot clear incomplete catalogue backup");
            if (!temporary.createNewFile()) throw new IOException("Cannot create temporary catalogue backup");
            source.execSQL("ATTACH DATABASE '" + temporary.getPath().replace("'", "''") + "' AS catalog_backup");
            backupAttached = true;
            source.beginTransaction();
            try {
                source.execSQL("CREATE TABLE catalog_backup.backup_schema (name TEXT NOT NULL, sql TEXT NOT NULL)");
                source.execSQL("PRAGMA catalog_backup.user_version=" + version);
                try (Cursor tables = source.rawQuery(
                    "SELECT name,sql FROM main.sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%' ORDER BY name", null)) {
                    while (tables.moveToNext()) {
                        String name = tables.getString(0);
                        String quotedName = "\"" + name.replace("\"", "\"\"") + "\"";
                        source.execSQL("CREATE TABLE catalog_backup." + quotedName + " AS SELECT * FROM main." + quotedName);
                        source.execSQL("INSERT INTO catalog_backup.backup_schema(name,sql) VALUES(?,?)",
                            new Object[]{name, tables.getString(1)});
                    }
                }
                source.setTransactionSuccessful();
            } finally {
                source.endTransaction();
            }
            source.execSQL("DETACH DATABASE catalog_backup");
            backupAttached = false;
            source.close();
            source = null;
            File finalizedBackup = new File(backupDirectory, backupName);
            if (!temporary.renameTo(finalizedBackup)) throw new IOException("Cannot finalize catalogue backup");
            temporary = null;
            Log.i("Unbound", "Backed up content catalogue before schema migration from version " + version);
        } catch (Exception e) {
            throw new IllegalStateException("Cannot back up the existing catalogue before migration", e);
        } finally {
            if (backupAttached && source != null) {
                try { source.execSQL("DETACH DATABASE catalog_backup"); }
                catch (Exception e) { Log.w("Unbound", "Could not detach incomplete catalogue backup", e); }
            }
            if (source != null) source.close();
            if (temporary != null) {
                if (!temporary.delete()) Log.w("Unbound", "Could not remove incomplete catalogue backup file");
                File journal = new File(temporary.getPath() + "-journal");
                if (journal.exists() && !journal.delete()) Log.w("Unbound", "Could not remove incomplete catalogue backup journal");
            }
        }
    }
    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE folders (uri TEXT PRIMARY KEY, category TEXT NOT NULL, available INTEGER NOT NULL DEFAULT 1)");
        db.execSQL("CREATE TABLE content (folder_uri TEXT NOT NULL, document_uri TEXT NOT NULL, document_id TEXT NOT NULL, name TEXT NOT NULL, size INTEGER, modified INTEGER, canonical_id TEXT NOT NULL, available INTEGER NOT NULL DEFAULT 1, PRIMARY KEY(folder_uri, document_uri), FOREIGN KEY(folder_uri) REFERENCES folders(uri))");
        db.execSQL("CREATE INDEX content_document ON content(document_uri)");
        createIndividuals(db);
        createCanonical(db);
        createFingerprintIndex(db);
        createFingerprintCache(db);
        createAliases(db);
        createExclusions(db);
        createClassifications(db);
        createManagedFiles(db);
        createUserMetadata(db);
    }
    @Override public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (oldVersion < 2) createIndividuals(db);
        if (oldVersion < 3) createCanonicalLegacy(db);
        if (oldVersion < 5) {
            db.execSQL("ALTER TABLE canonical ADD COLUMN sha256 TEXT");
            if (oldVersion >= 2) db.execSQL("ALTER TABLE individual ADD COLUMN available INTEGER NOT NULL DEFAULT 1");
            createFingerprintIndex(db);
            createFingerprintCache(db);
            createAliases(db);
        }
        if (oldVersion < 4) {
            db.execSQL("ALTER TABLE content ADD COLUMN canonical_id TEXT");
            if (oldVersion >= 2) db.execSQL("ALTER TABLE individual ADD COLUMN canonical_id TEXT");
            try (Cursor c = db.rawQuery("SELECT c.rowid,c.document_uri,c.document_id,f.category,c.name,c.size,c.modified FROM content c JOIN folders f ON f.uri=c.folder_uri", null)) {
                while (c.moveToNext()) {
                    String id = upsertCanonical(db, c.getString(1), c.getString(2), c.getString(3), c.getString(4), c.isNull(5) ? null : c.getLong(5), c.isNull(6) ? null : c.getLong(6), null);
                    db.execSQL("UPDATE content SET canonical_id=? WHERE rowid=?", new Object[]{id, c.getLong(0)});
                }
            }
            try (Cursor c = db.rawQuery("SELECT rowid,uri,document_id,category,name,size FROM individual", null)) {
                while (c.moveToNext()) {
                    String id = upsertCanonical(db, c.getString(1), c.getString(2), c.getString(3), c.getString(4), c.isNull(5) ? null : c.getLong(5), null, null);
                    db.execSQL("UPDATE individual SET canonical_id=? WHERE rowid=?", new Object[]{id, c.getLong(0)});
                }
            }
        }
        if (oldVersion < 5) {
            db.execSQL("INSERT OR IGNORE INTO aliases(alias_id,category,canonical_id) SELECT id,category,id FROM canonical");
        }
        if (oldVersion < 6) createExclusions(db);
        if (oldVersion < 7) createClassifications(db);
        if (oldVersion < 8) createManagedFiles(db);
        if (oldVersion < 9) createUserMetadata(db);
        if (newVersion != SCHEMA_VERSION) throw new IllegalStateException("Unsupported catalogue upgrade");
    }
    static final class UserMetadata {
        boolean favourite;
        long lastPlayed;
        final ArrayList<String> tags = new ArrayList<>();
    }
    private static void createUserMetadata(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE user_metadata (id TEXT PRIMARY KEY, favourite INTEGER NOT NULL DEFAULT 0, last_played INTEGER NOT NULL DEFAULT 0)");
        db.execSQL("CREATE TABLE user_tags (id TEXT NOT NULL, tag TEXT NOT NULL, position INTEGER NOT NULL, PRIMARY KEY(id,tag))");
    }
    java.util.HashMap<String, UserMetadata> userMetadata() {
        java.util.HashMap<String, UserMetadata> result = new java.util.HashMap<>();
        SQLiteDatabase db = getReadableDatabase();
        try (Cursor c = db.rawQuery("SELECT id,favourite,last_played FROM user_metadata", null)) {
            while (c.moveToNext()) { UserMetadata data = new UserMetadata(); data.favourite = c.getInt(1) != 0; data.lastPlayed = c.getLong(2); result.put(c.getString(0), data); }
        }
        try (Cursor c = db.rawQuery("SELECT id,tag FROM user_tags ORDER BY id,position", null)) {
            while (c.moveToNext()) { UserMetadata data = result.get(c.getString(0)); if (data != null) data.tags.add(c.getString(1)); }
        }
        return result;
    }
    void setFavourite(String id, boolean favourite) {
        SQLiteDatabase db = getWritableDatabase();
        db.execSQL("INSERT OR IGNORE INTO user_metadata(id) VALUES(?)", new Object[]{id});
        db.execSQL("UPDATE user_metadata SET favourite=? WHERE id=?", new Object[]{favourite ? 1 : 0, id});
    }
    void setTags(String id, java.util.List<String> tags) {
        SQLiteDatabase db = getWritableDatabase(); db.beginTransaction();
        try {
            db.execSQL("INSERT OR IGNORE INTO user_metadata(id) VALUES(?)", new Object[]{id});
            db.execSQL("DELETE FROM user_tags WHERE id=?", new Object[]{id});
            for (int i = 0; i < tags.size(); i++) db.execSQL("INSERT INTO user_tags(id,tag,position) VALUES(?,?,?)", new Object[]{id, tags.get(i), i});
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
    }
    void recordPlayed(String id, long timestamp) {
        SQLiteDatabase db = getWritableDatabase();
        db.execSQL("INSERT OR IGNORE INTO user_metadata(id) VALUES(?)", new Object[]{id});
        db.execSQL("UPDATE user_metadata SET last_played=MAX(last_played,?) WHERE id=?", new Object[]{timestamp, id});
    }
    private static void createManagedFiles(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE managed_files (category TEXT NOT NULL, id TEXT NOT NULL, name TEXT NOT NULL, display_name TEXT NOT NULL, size INTEGER NOT NULL, needs_base INTEGER NOT NULL, available INTEGER NOT NULL, PRIMARY KEY(category,id,name))");
    }
    /** Reconcile legacy private directories atomically; unavailable records are retained. */
    void reconcileManaged(java.util.List<ManagedGames.Game> games, java.util.List<ManagedGames.Game> mods) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            db.execSQL("UPDATE managed_files SET available=0");
            for (int category = 0; category < 2; category++) {
                java.util.List<ManagedGames.Game> source = category == 0 ? games : mods;
                String kind = category == 0 ? GAMES : MODS;
                for (ManagedGames.Game game : source) {
                    if (Thread.currentThread().isInterrupted()) throw new android.os.OperationCanceledException();
                    db.execSQL("INSERT OR REPLACE INTO managed_files(category,id,name,display_name,size,needs_base,available) VALUES(?,?,?,?,?,?,1)",
                        new Object[]{kind, game.hash, game.wad.getName(), game.info.name, game.info.size, game.info.needsBase ? 1 : 0});
                }
            }
            if (Thread.currentThread().isInterrupted()) throw new android.os.OperationCanceledException();
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
    }
    ArrayList<ManagedGames.Game> managedFiles(String category, File root) {
        if (!GAMES.equals(category) && !MODS.equals(category)) throw new IllegalArgumentException("Invalid managed category");
        ArrayList<ManagedGames.Game> result = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery("SELECT id,name,display_name,size,needs_base FROM managed_files WHERE category=? AND available=1", new String[]{category})) {
            while (c.moveToNext()) {
                String id = c.getString(0), name = c.getString(1);
                if (id == null || !id.matches("[0-9a-f]{64}") || name == null || name.equals(".") || name.equals("..") || name.indexOf('/') >= 0 || name.indexOf('\\') >= 0) continue;
                File file = new File(new File(root, id), name);
                result.add(new ManagedGames.Game(file, WadInfo.stored(c.getString(2), c.getLong(3), c.getInt(4) != 0), id));
            }
        }
        result.sort(ManagedGames.INVENTORY_ORDER);
        return result;
    }
    private static void createClassifications(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE inventory_classifications (canonical_id TEXT PRIMARY KEY, category TEXT NOT NULL)");
    }
    /** Loads classification and exclusion indexes in bulk for a consistent library snapshot. */
    static final class InventoryFlags {
        final java.util.HashMap<String, String> classifications = new java.util.HashMap<>();
        final java.util.HashMap<String, String> fingerprints = new java.util.HashMap<>();
        final java.util.HashSet<String> excluded = new java.util.HashSet<>();
        boolean isExcluded(String id) {
            String fingerprint = fingerprints.get(id);
            return excluded.contains(fingerprint == null ? id : fingerprint);
        }
    }
    InventoryFlags inventoryFlags() {
        InventoryFlags flags = new InventoryFlags(); SQLiteDatabase db = getReadableDatabase();
        db.beginTransaction();
        try {
            try (Cursor c = db.rawQuery("SELECT id,category,sha256 FROM canonical", null)) {
                while (c.moveToNext()) {
                    flags.classifications.put(c.getString(0), c.getString(1));
                    if (!c.isNull(2)) flags.fingerprints.put(c.getString(0), c.getString(2));
                }
            }
            try (Cursor c = db.rawQuery("SELECT canonical_id,category FROM inventory_classifications", null)) {
                while (c.moveToNext()) flags.classifications.put(c.getString(0), c.getString(1));
            }
            try (Cursor c = db.rawQuery("SELECT COALESCE(k.sha256,e.canonical_id) FROM inventory_exclusions e LEFT JOIN canonical k ON k.id=e.canonical_id", null)) {
                while (c.moveToNext()) flags.excluded.add(c.getString(0));
            }
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
        return flags;
    }
    String classification(String id, String fallback) {
        String value = scalar(getReadableDatabase(), "SELECT category FROM inventory_classifications WHERE canonical_id=?", new String[]{id});
        if (value == null) value = scalar(getReadableDatabase(), "SELECT category FROM canonical WHERE id=?", new String[]{id});
        return value == null ? fallback : value;
    }
    void classify(java.util.List<String> ids, String category) {
        if (!GAMES.equals(category) && !MODS.equals(category) && !UNCLASSIFIED.equals(category)) throw new IllegalArgumentException("Invalid category");
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            for (String id : ids) {
                db.execSQL("INSERT OR REPLACE INTO inventory_classifications(canonical_id,category) VALUES(?,?)", new Object[]{id, category});
                db.execSQL("INSERT OR REPLACE INTO inventory_classifications(canonical_id,category) " +
                    "SELECT id,? FROM canonical WHERE sha256=COALESCE((SELECT sha256 FROM canonical WHERE id=?),?)",
                    new Object[]{category, id, id});
                String fingerprint = scalar(db, "SELECT sha256 FROM canonical WHERE id=?", new String[]{id});
                if (fingerprint != null) db.execSQL("INSERT OR REPLACE INTO inventory_classifications(canonical_id,category) VALUES(?,?)", new Object[]{fingerprint, category});
            }
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
    }
    private static void createExclusions(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE inventory_exclusions (category TEXT NOT NULL, canonical_id TEXT NOT NULL, PRIMARY KEY(category,canonical_id))");
    }
    boolean isExcluded(String category, String id) {
        try (Cursor c = getReadableDatabase().rawQuery(
            "SELECT 1 FROM inventory_exclusions e LEFT JOIN canonical k ON k.id=e.canonical_id " +
            "WHERE COALESCE(k.sha256,e.canonical_id)=COALESCE((SELECT sha256 FROM canonical WHERE id=?),?) LIMIT 1", new String[]{id, id})) {
            return c.moveToFirst();
        }
    }
    private static void restoreExcluded(SQLiteDatabase db, String id) {
        db.execSQL("DELETE FROM inventory_exclusions WHERE COALESCE((SELECT sha256 FROM canonical WHERE id=inventory_exclusions.canonical_id),canonical_id)=" +
            "COALESCE((SELECT sha256 FROM canonical WHERE id=?),?)", new Object[]{id, id});
    }
    void setExcluded(String category, String id, boolean excluded) {
        if (!GAMES.equals(category) && !MODS.equals(category) && !UNCLASSIFIED.equals(category)) throw new IllegalArgumentException("Invalid category");
        SQLiteDatabase db = getWritableDatabase();
        if (excluded) db.execSQL("INSERT OR IGNORE INTO inventory_exclusions(category,canonical_id) VALUES(?,?)", new Object[]{category, id});
        else restoreExcluded(db, id);
    }
    void setExcludedBulk(java.util.List<String> categories, java.util.List<String> ids, boolean excluded) {
        if (categories.size() != ids.size()) throw new IllegalArgumentException("Mismatched inventory selection");
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            for (int i = 0; i < ids.size(); i++) {
                String category = categories.get(i), id = ids.get(i);
                if (!GAMES.equals(category) && !MODS.equals(category) && !UNCLASSIFIED.equals(category)) throw new IllegalArgumentException("Invalid category");
                if (excluded) db.execSQL("INSERT OR IGNORE INTO inventory_exclusions(category,canonical_id) VALUES(?,?)", new Object[]{category, id});
                else restoreExcluded(db, id);
            }
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
    }
    private static void createCanonical(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE canonical (id TEXT PRIMARY KEY, category TEXT NOT NULL, authority TEXT NOT NULL, document_id TEXT NOT NULL, name TEXT NOT NULL, size INTEGER, modified INTEGER, sha256 TEXT, UNIQUE(category,authority,document_id))");
    }
    private static void createCanonicalLegacy(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE canonical (id TEXT PRIMARY KEY, category TEXT NOT NULL, authority TEXT NOT NULL, document_id TEXT NOT NULL, name TEXT NOT NULL, size INTEGER, modified INTEGER, UNIQUE(category,authority,document_id))");
    }
    private static void createFingerprintIndex(SQLiteDatabase db) {
        db.execSQL("CREATE UNIQUE INDEX canonical_fingerprint ON canonical(category,sha256) WHERE sha256 IS NOT NULL");
    }
    private static void createFingerprintCache(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE fingerprint_cache (uri TEXT NOT NULL, category TEXT NOT NULL, size INTEGER, modified INTEGER, sha256 TEXT NOT NULL, PRIMARY KEY(uri,category))");
    }
    private static void createAliases(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE aliases (alias_id TEXT NOT NULL, category TEXT NOT NULL, canonical_id TEXT NOT NULL, PRIMARY KEY(alias_id,category))");
    }
    private static String upsertCanonical(SQLiteDatabase db, String uri, String documentId, String category,
                                          String name, Object size, Object modified, String fingerprint) {
        String authority = Uri.parse(uri).getAuthority();
        if (authority == null || documentId == null) return null;
        String legacyId = identity(category, authority, documentId);
        String id = null;
        if (fingerprint != null) {
            try (Cursor c = db.rawQuery("SELECT id FROM canonical WHERE sha256=? ORDER BY id LIMIT 1",
                new String[]{fingerprint})) {
                if (c.moveToFirst()) id = c.getString(0);
            }
        }
        if (id == null) {
            id = legacyId;
            try (Cursor c = db.rawQuery("SELECT sha256 FROM canonical WHERE id=?", new String[]{id})) {
                if (c.moveToFirst() && !c.isNull(0) && fingerprint != null && !fingerprint.equals(c.getString(0)))
                    id = identity(category, "sha256", fingerprint);
            }
        }
        boolean contentAddressed = !id.equals(legacyId);
        db.execSQL("INSERT OR IGNORE INTO canonical(id,category,authority,document_id,name,size,modified,sha256) VALUES(?,?,?,?,?,?,?,?)",
            new Object[]{id, category, contentAddressed ? "sha256" : authority,
                contentAddressed ? fingerprint : documentId, name, size, modified, fingerprint});
        db.execSQL("UPDATE canonical SET name=?,size=?,modified=COALESCE(?,modified),sha256=COALESCE(sha256,?) WHERE id=?",
            new Object[]{name, size, modified, fingerprint, id});
        db.execSQL("INSERT OR IGNORE INTO aliases(alias_id,category,canonical_id) VALUES(?,?,?)",
            new Object[]{legacyId, category, id});
        return id;
    }
    private static void createIndividuals(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE individual (uri TEXT NOT NULL, category TEXT NOT NULL, document_id TEXT NOT NULL, name TEXT NOT NULL, size INTEGER, canonical_id TEXT NOT NULL, available INTEGER NOT NULL DEFAULT 1, PRIMARY KEY(uri, category))");
    }
    /** Registers a provider document after retaining access and reading its metadata. */
    String registerDocument(Uri uri, String category, String expectedCanonicalId, CancellationSignal cancel) throws IOException {
        resolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);
        String name; long size;
        try (Cursor c = resolver.query(uri, new String[]{android.provider.OpenableColumns.DISPLAY_NAME,
                android.provider.OpenableColumns.SIZE}, null, null, null)) {
            if (c == null || !c.moveToFirst()) throw new IOException("Cannot read selected document metadata");
            name = c.getString(0); size = c.isNull(1) ? -1 : c.getLong(1);
        }
        long[] metadata = documentMetadata(uri);
        return addFile(uri, category, name, size, metadata[1], expectedCanonicalId, cancel);
    }
    String addFile(Uri uri, String category, String name, long size) throws IOException {
        return addFile(uri, category, name, size, -1, null, null);
    }

    String addFile(Uri uri, String category, String name, long size, String expectedCanonicalId) throws IOException {
        return addFile(uri, category, name, size, -1, expectedCanonicalId, null);
    }

    String addFile(Uri uri, String category, String name, long size, long modified,
                   String expectedCanonicalId) throws IOException {
        return addFile(uri, category, name, size, modified, expectedCanonicalId, null);
    }

    String addFile(Uri uri, String category, String name, long size, long modified,
                   String expectedCanonicalId, CancellationSignal cancel) throws IOException {
        if ((!GAMES.equals(category) && !MODS.equals(category) && !UNCLASSIFIED.equals(category)) || !supports(name, category)) throw new IOException("Unsupported content filename");
        if (!DocumentsContract.isDocumentUri(resolverContext, uri)) throw new IOException("Selected item is not a document");
        String id;
        try { id = DocumentsContract.getDocumentId(uri); }
        catch (IllegalArgumentException e) { throw new IOException("Document has no stable identifier", e); }
        String fingerprint = fingerprint(uri, category, size, modified, cancel, null, 0, 0);
        SQLiteDatabase db = getWritableDatabase();
        if (expectedCanonicalId != null) {
            try (Cursor c = db.rawQuery("SELECT sha256 FROM canonical WHERE id=?",
                new String[]{expectedCanonicalId})) {
                if (!c.moveToFirst() || c.isNull(0) || !fingerprint.equals(c.getString(0)))
                    throw new IOException("Selected content does not match the missing entry. The existing reference was kept.");
            }
        }
        db.beginTransaction();
        try {
            Object length = size < 0 ? null : size;
            String matchingId = canonicalForFingerprint(db, category, fingerprint);
            String canonicalId = expectedCanonicalId != null ? expectedCanonicalId :
                upsertCanonical(db, uri.toString(), id, category, name, length, null, fingerprint);
            if (expectedCanonicalId == null && matchingId == null)
                db.execSQL("INSERT OR IGNORE INTO inventory_classifications(canonical_id,category) VALUES(?,?)", new Object[]{canonicalId, UNCLASSIFIED});
            db.execSQL("INSERT OR REPLACE INTO individual(uri,category,document_id,name,size,canonical_id,available) VALUES(?,?,?,?,?,?,1)", new Object[]{uri.toString(), category, id, name, length, canonicalId});
            db.setTransactionSuccessful();
            return canonicalId;
        } finally { db.endTransaction(); }
    }
    static boolean supports(String name, String category) {
        if (name == null) return false;
        String n = name.toLowerCase(Locale.ROOT);
        return n.endsWith(".wad") || n.endsWith(".iwad") || n.endsWith(".pk3") || n.endsWith(".ipk3") ||
            n.endsWith(".deh") || n.endsWith(".bex");
    }
    void addFolder(Uri tree, String category) {
        if (!GAMES.equals(category) && !MODS.equals(category) && !UNCLASSIFIED.equals(category)) throw new IllegalArgumentException("Invalid category");
        SQLiteDatabase db = getWritableDatabase();
        // A tree has one explicit category; do not silently recategorize existing assignments.
        db.execSQL("INSERT OR IGNORE INTO folders(uri,category) VALUES (?,?)", new Object[]{tree.toString(), category});
    }

    void reconnectFolder(Uri oldTree, Uri newTree, String category) {
        if (!GAMES.equals(category) && !MODS.equals(category) && !UNCLASSIFIED.equals(category)) throw new IllegalArgumentException("Invalid category");
        String oldUri = oldTree.toString(), newUri = newTree.toString();
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            String oldCategory = scalar(db, "SELECT category FROM folders WHERE uri=?", new String[]{oldUri});
            String newCategory = scalar(db, "SELECT category FROM folders WHERE uri=?", new String[]{newUri});
            if (oldCategory != null && !category.equals(oldCategory))
                throw new IllegalArgumentException("The unavailable folder has a different category");
            if (newCategory != null && !category.equals(newCategory))
                throw new IllegalArgumentException("Selected folder is already registered with a different category");

            db.execSQL("INSERT OR IGNORE INTO folders(uri,category,available) VALUES(?,?,1)",
                new Object[]{newUri, category});
            if (!oldUri.equals(newUri) && oldCategory != null) {
                db.execSQL(
                    "INSERT OR IGNORE INTO content(folder_uri,document_uri,document_id,name,size,modified,canonical_id,available) " +
                    "SELECT ?,document_uri,document_id,name,size,modified,canonical_id,0 FROM content WHERE folder_uri=?",
                    new Object[]{newUri, oldUri});
                db.delete("content", "folder_uri=?", new String[]{oldUri});
                db.delete("folders", "uri=?", new String[]{oldUri});
            }
            db.execSQL("UPDATE folders SET available=1 WHERE uri=?", new Object[]{newUri});
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    static final class ScanStats {
        final int added, updated, relocated, duplicates, missing;
        ScanStats(int added, int updated, int relocated, int duplicates, int missing) {
            this.added = added; this.updated = updated; this.relocated = relocated;
            this.duplicates = duplicates; this.missing = missing;
        }
    }

    /** All-or-nothing scan: an interrupted or failed provider query never marks entries missing. */
    ScanStats scan(Uri tree, CancellationSignal cancel, Progress progress) throws IOException {
        SQLiteDatabase db = getWritableDatabase();
        String folder = tree.toString(), category;
        try (Cursor c = db.rawQuery("SELECT category FROM folders WHERE uri=?", new String[]{folder})) {
            if (!c.moveToFirst()) throw new IOException("Folder is not registered");
            category = c.getString(0);
        }
        String[] columns = {DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE, DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED};
        ArrayDeque<String> pending = new ArrayDeque<>();
        HashSet<String> visited = new HashSet<>();
        pending.add(DocumentsContract.getTreeDocumentId(tree));
        int directories = 0, files = 0;
        int added = 0, updated = 0, relocated = 0, duplicates = 0, missing = 0;
        boolean failed = false;
        db.beginTransaction();
        try {
            db.execSQL("UPDATE content SET available=0 WHERE folder_uri=?", new Object[]{folder});
            while (!pending.isEmpty()) {
                cancel.throwIfCanceled();
                String parent = pending.removeFirst();
                if (!visited.add(parent)) continue;
                Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parent);
                try (Cursor c = resolver.query(children, columns, null, null, null, cancel)) {
                    if (c == null) throw new IOException("Provider did not return folder contents");
                    while (c.moveToNext()) {
                        cancel.throwIfCanceled();
                        String id = c.getString(0), name = c.getString(1), mime = c.getString(2);
                        if (id == null || name == null) continue;
                        if (DocumentsContract.Document.MIME_TYPE_DIR.equals(mime)) { pending.add(id); continue; }
                        if (!supports(name, category)) continue;
                        String uri = DocumentsContract.buildDocumentUriUsingTree(tree, id).toString();
                        Object size = c.isNull(3) ? null : c.getLong(3);
                        Object modified = c.isNull(4) ? null : c.getLong(4);
                        String previousId = scalar(db, "SELECT canonical_id FROM content WHERE folder_uri=? AND document_uri=?",
                            new String[]{folder, uri});
                        String previousFingerprint = previousId == null ? null :
                            scalar(db, "SELECT sha256 FROM canonical WHERE id=?", new String[]{previousId});
                        String fingerprint = fingerprint(Uri.parse(uri), category,
                            c.isNull(3) ? -1 : c.getLong(3), c.isNull(4) ? -1 : c.getLong(4),
                            cancel, progress, directories, files);
                        String matchingId = canonicalForFingerprint(db, category, fingerprint);
                        String canonicalId;
                        if (previousId != null && (previousFingerprint == null || fingerprint.equals(previousFingerprint))) {
                            canonicalId = previousId;
                            if (previousFingerprint == null) db.execSQL("UPDATE OR IGNORE canonical SET sha256=? WHERE id=?", new Object[]{fingerprint, previousId});
                        } else {
                            canonicalId = upsertCanonical(db, uri, id, category, name, size, modified, fingerprint);
                            if (previousId == null && matchingId == null)
                                db.execSQL("INSERT OR IGNORE INTO inventory_classifications(canonical_id,category) VALUES(?,?)", new Object[]{canonicalId, UNCLASSIFIED});
                        }
                        db.execSQL("INSERT OR IGNORE INTO content(folder_uri,document_uri,document_id,name,size,modified,canonical_id,available) VALUES(?,?,?,?,?,?,?,1)",
                            new Object[]{folder, uri, id, name, size, modified, canonicalId});
                        db.execSQL("UPDATE content SET document_id=?,name=?,size=?,modified=?,canonical_id=?,available=1 WHERE folder_uri=? AND document_uri=?",
                            new Object[]{id, name, size, modified, canonicalId, folder, uri});
                        files++;
                        progress.update(directories, files);
                        if (previousId != null) {
                            if (!fingerprint.equals(previousFingerprint)) updated++;
                        } else if (matchingId == null) {
                            added++;
                        } else if (hasUnavailableReference(db, category, matchingId)) {
                            relocated++;
                        } else {
                            duplicates++;
                        }
                    }
                }
                progress.update(++directories, files);
            }
            // Some providers temporarily omit accessible children from a listing.
            // Validate only previously known, unseen documents before marking them
            // unavailable; opening a descriptor does not copy or hash contents.
            try (Cursor unseen = db.rawQuery("SELECT document_uri FROM content WHERE folder_uri=? AND available=0", new String[]{folder})) {
                while (unseen.moveToNext()) {
                    cancel.throwIfCanceled();
                    String document = unseen.getString(0);
                    try (android.os.ParcelFileDescriptor fd = resolver.openFileDescriptor(Uri.parse(document), "r")) {
                        if (fd != null) db.execSQL("UPDATE content SET available=1 WHERE folder_uri=? AND document_uri=?", new Object[]{folder, document});
                    } catch (IOException | SecurityException ignored) {
                        // A removed or inaccessible document remains unavailable.
                    }
                }
            }
            try (Cursor c = db.rawQuery("SELECT COUNT(*) FROM content WHERE folder_uri=? AND available=0",
                new String[]{folder})) {
                if (c.moveToFirst()) missing = c.getInt(0);
            }
            db.execSQL("UPDATE folders SET available=1 WHERE uri=?", new Object[]{folder});
            db.setTransactionSuccessful();
        } catch (SecurityException e) {
            failed = true;
            throw new IOException("Folder permission was revoked; reconnect it", e);
        } catch (OperationCanceledException e) {
            throw new IOException("Scan cancelled", e);
        } catch (RuntimeException e) {
            failed = true;
            throw new IOException("Cannot scan folder", e);
        } catch (IOException e) {
            failed = true;
            throw e;
        } finally {
            db.endTransaction();
            if (failed) db.execSQL("UPDATE folders SET available=0 WHERE uri=?", new Object[]{folder});
        }
        return new ScanStats(added, updated, relocated, duplicates, missing);
    }

    private static String scalar(SQLiteDatabase db, String sql, String[] args) {
        try (Cursor c = db.rawQuery(sql, args)) {
            return c.moveToFirst() && !c.isNull(0) ? c.getString(0) : null;
        }
    }

    private static String canonicalForFingerprint(SQLiteDatabase db, String category, String fingerprint) {
        return scalar(db, "SELECT id FROM canonical WHERE sha256=? ORDER BY id LIMIT 1",
            new String[]{fingerprint});
    }

    private boolean hasUnavailableReference(SQLiteDatabase db, String category, String canonicalId) {
        ArrayList<String> candidates = new ArrayList<>();
        try (Cursor c = db.rawQuery(
            "SELECT x.document_uri FROM content x JOIN folders f ON f.uri=x.folder_uri " +
            "WHERE x.canonical_id=? AND f.category=? AND x.available=1 AND f.available=1 UNION ALL " +
            "SELECT i.uri FROM individual i WHERE i.canonical_id=? AND i.category=? AND i.available=1",
            new String[]{canonicalId, category, canonicalId, category})) {
            while (c.moveToNext()) candidates.add(c.getString(0));
        }
        for (String location : candidates) {
            try (android.os.ParcelFileDescriptor descriptor =
                     resolver.openFileDescriptor(Uri.parse(location), "r")) {
                if (descriptor == null) markUnavailable(category, canonicalId, location);
            } catch (IOException | SecurityException e) {
                markUnavailable(category, canonicalId, location);
            }
        }
        try (Cursor c = db.rawQuery(
            "SELECT (SELECT COUNT(*) FROM content x JOIN folders f ON f.uri=x.folder_uri " +
            "WHERE x.canonical_id=? AND f.category=? AND (x.available=0 OR f.available=0)) + " +
            "(SELECT COUNT(*) FROM individual i WHERE i.canonical_id=? AND i.category=? AND i.available=0)",
            new String[]{canonicalId, category, canonicalId, category})) {
            return c.moveToFirst() && c.getInt(0) > 0;
        }
    }

    private String fingerprint(Uri uri, String category, long size, long modified,
                               CancellationSignal cancel, Progress progress, int directories, int files) throws IOException {
        SQLiteDatabase db = getWritableDatabase();
        boolean cacheable = size >= 0 && modified > 0;
        if (cacheable) {
            try (android.os.ParcelFileDescriptor descriptor = resolver.openFileDescriptor(uri, "r")) {
                cacheable = descriptor != null && descriptor.getStatSize() == size;
            } catch (IOException e) {
                cacheable = false;
            } catch (SecurityException e) {
                throw new IOException("Document permission was revoked", e);
            } catch (UnsupportedOperationException e) {
                cacheable = false;
            }
            if (cacheable) {
                try (Cursor c = db.rawQuery("SELECT sha256 FROM fingerprint_cache WHERE uri=? AND category=? AND size=? AND modified=?",
                    new String[]{uri.toString(), category, Long.toString(size), Long.toString(modified)})) {
                    if (c.moveToFirst()) return c.getString(0);
                }
            }
        }
        String result;
        try (InputStream input = resolver.openInputStream(uri)) {
            if (input == null) throw new IOException("Provider did not open document contents");
            result = ContentFingerprint.sha256(input, () -> {
                if (cancel != null) cancel.throwIfCanceled();
            });
        } catch (SecurityException e) {
            throw new IOException("Document permission was revoked", e);
        }
        if (cancel != null) cancel.throwIfCanceled();
        if (cacheable) {
            db.execSQL("INSERT OR REPLACE INTO fingerprint_cache(uri,category,size,modified,sha256) VALUES(?,?,?,?,?)",
                new Object[]{uri.toString(), category, size, modified, result});
        } else {
            db.delete("fingerprint_cache", "uri=? AND category=?", new String[]{uri.toString(), category});
        }
        if (progress != null) progress.update(directories, files);
        return result;
    }

    /** Bulk equivalent of locations(), preserving availability and URI ordering. */
    java.util.HashMap<String, ArrayList<String>> locationsForEntries(java.util.List<Entry> entries) {
        java.util.HashMap<String, ArrayList<String>> grouped = new java.util.HashMap<>();
        try (Cursor c = getReadableDatabase().rawQuery(
            "SELECT k.id,k.sha256,c.document_uri,c.available,f.available FROM content c " +
            "JOIN folders f ON f.uri=c.folder_uri JOIN canonical k ON k.id=c.canonical_id UNION ALL " +
            "SELECT k.id,k.sha256,i.uri,i.available,1 FROM individual i JOIN canonical k ON k.id=i.canonical_id " +
            "ORDER BY 4 DESC,5 DESC,3", null)) {
            while (c.moveToNext()) {
                String key = c.isNull(1) ? "i:" + c.getString(0) : "f:" + c.getString(1);
                ArrayList<String> locations = grouped.get(key);
                if (locations == null) { locations = new ArrayList<>(); grouped.put(key, locations); }
                locations.add(c.getString(2));
            }
        }
        java.util.HashMap<String, ArrayList<String>> result = new java.util.HashMap<>();
        for (Entry entry : entries) {
            String key = entry.fingerprint == null ? "i:" + entry.id : "f:" + entry.fingerprint;
            ArrayList<String> locations = grouped.get(key);
            result.put(entry.category + ":" + entry.id, locations == null ? new ArrayList<>() : new ArrayList<>(locations));
        }
        return result;
    }
    ArrayList<String> locations(String category, String canonicalId) {
        ArrayList<String> result = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        try (Cursor c = db.rawQuery(
            "SELECT c.document_uri,c.available,f.available FROM content c JOIN folders f ON f.uri=c.folder_uri " +
            "WHERE c.canonical_id=? OR c.canonical_id IN (SELECT other.id FROM canonical other JOIN canonical original ON other.sha256=original.sha256 WHERE original.id=? AND original.sha256 IS NOT NULL) UNION ALL " +
            "SELECT i.uri,i.available,1 FROM individual i WHERE i.canonical_id=? OR i.canonical_id IN (SELECT other.id FROM canonical other JOIN canonical original ON other.sha256=original.sha256 WHERE original.id=? AND original.sha256 IS NOT NULL) " +
            "ORDER BY 2 DESC,3 DESC,1",
            new String[]{canonicalId, canonicalId, canonicalId, canonicalId})) {
            while (c.moveToNext()) result.add(c.getString(0));
        }
        return result;
    }

    String resolveAccessibleLocation(String category, String canonicalId, String expectedFingerprint) throws IOException {
        if (expectedFingerprint == null) throw new IOException("Content has no verified fingerprint; repair the inventory before launch");
        IOException lastError = null;
        for (String location : locations(category, canonicalId)) {
            Uri uri = Uri.parse(location);
            try (android.os.ParcelFileDescriptor descriptor = resolver.openFileDescriptor(uri, "r")) {
                if (descriptor == null) continue;
                long[] metadata = documentMetadata(uri);
                String actual = fingerprint(uri, category, metadata[0], metadata[1], null, null, 0, 0);
                if (expectedFingerprint.equals(actual)) return location;
                lastError = new IOException("Content at a registered location has changed; rescan the inventory");
                markUnavailable(category, canonicalId, location);
            } catch (IOException e) {
                lastError = e;
                markUnavailable(category, canonicalId, location);
            } catch (SecurityException e) {
                lastError = new IOException("Document permission was revoked", e);
                markUnavailable(category, canonicalId, location);
            }
        }
        if (lastError != null) throw new IOException("No accessible file reference remains; locate the file in Inventory Management", lastError);
        throw new IOException("No file reference remains; locate the file in Inventory Management");
    }

    private long[] documentMetadata(Uri uri) {
        try (Cursor c = resolver.query(uri, new String[]{DocumentsContract.Document.COLUMN_SIZE,
                DocumentsContract.Document.COLUMN_LAST_MODIFIED}, null, null, null)) {
            if (c != null && c.moveToFirst())
                return new long[]{c.isNull(0) ? -1 : c.getLong(0), c.isNull(1) ? -1 : c.getLong(1)};
        } catch (IllegalArgumentException ignored) {
            // Providers without document metadata are hashed without cache reuse.
        }
        return new long[]{-1, -1};
    }

    private void markUnavailable(String category, String canonicalId, String location) {
        SQLiteDatabase db = getWritableDatabase();
        db.execSQL("UPDATE individual SET available=0 WHERE uri=? AND category=? AND canonical_id=?",
            new Object[]{location, category, canonicalId});
        db.execSQL("UPDATE content SET available=0 WHERE document_uri=? AND canonical_id=?",
            new Object[]{location, canonicalId});
    }

    static final class Revalidation {
        final int available, inaccessible;
        Revalidation(int available, int inaccessible) {
            this.available = available;
            this.inaccessible = inaccessible;
        }
    }

    Revalidation revalidateIndividuals(CancellationSignal cancel) throws IOException {
        SQLiteDatabase db = getWritableDatabase();
        int available = 0, inaccessible = 0;
        db.beginTransaction();
        try {
            try (Cursor c = db.rawQuery("SELECT uri,category FROM individual", null)) {
                while (c.moveToNext()) {
                    if (cancel != null) cancel.throwIfCanceled();
                    String uri = c.getString(0), category = c.getString(1);
                    boolean accessible = false;
                    try (android.os.ParcelFileDescriptor descriptor =
                             resolver.openFileDescriptor(Uri.parse(uri), "r")) {
                        accessible = descriptor != null;
                    } catch (IOException | SecurityException ignored) {
                        // Keep the reference and expose its inaccessible state for recovery.
                    }
                    db.execSQL("UPDATE individual SET available=? WHERE uri=? AND category=?",
                        new Object[]{accessible ? 1 : 0, uri, category});
                    if (accessible) available++; else inaccessible++;
                }
            }
            db.setTransactionSuccessful();
        } catch (OperationCanceledException e) {
            throw new IOException("Inventory revalidation cancelled", e);
        } catch (RuntimeException e) {
            throw new IOException("Cannot revalidate individual documents", e);
        } finally {
            db.endTransaction();
        }
        return new Revalidation(available, inaccessible);
    }

    int removeMissingReferences() {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            int removed = db.delete("individual", "available=0", null);
            removed += db.delete("content", "available=0 AND folder_uri IN (SELECT uri FROM folders WHERE available=1)", null);
            db.setTransactionSuccessful();
            return removed;
        } finally {
            db.endTransaction();
        }
    }

    void removeEntry(String category, String canonicalId) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            db.delete("individual", "category=? AND canonical_id=?", new String[]{category, canonicalId});
            db.delete("content", "canonical_id=? AND folder_uri IN (SELECT uri FROM folders WHERE category=?)",
                new String[]{canonicalId, category});
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }
}
