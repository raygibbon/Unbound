package org.riftdeck.app;

import android.content.Context;
import android.net.Uri;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;

/** Prepares one isolated engine session; the caller starts the activity after success. */
final class EnginePreparation {
    static final class Result {
        final String base;
        final ArrayList<String> mods;
        final File config, saves;
        Result(String base, ArrayList<String> mods, File config, File saves) {
            this.base = base; this.mods = mods; this.config = config; this.saves = saves;
        }
    }
    private final Context context;
    private final ContentCatalog catalog;
    private final LibraryRepository library;
    EnginePreparation(Context context, ContentCatalog catalog, LibraryRepository library) {
        this.context = context.getApplicationContext(); this.catalog = catalog; this.library = library;
    }
    Result prepare(ManagedGames.Game game, List<String> requestedMods, String packId, PrivateContent.Progress progress) throws IOException {
        File root = context.getFilesDir();
        File profile = new File(root, "profiles/" + ModSelection.packProfileId(game.hash, requestedMods, packId));
        File saves = new File(profile, "saves"), config = new File(profile, "uzdoom.ini");
        String base = game.wad.getAbsolutePath();
        ArrayList<String> paths = new ArrayList<>();
        try (EngineLock lock = EngineLock.acquire(root, 15000)) {
            if (!saves.isDirectory() && !saves.mkdirs()) throw new IOException("Cannot create save directory");
            File oldConfig = new File(root, "uzdoom.ini");
            if (!config.exists() && oldConfig.isFile()) try (InputStream in = new FileInputStream(oldConfig)) { AtomicFiles.copy(in, config); }
            EngineResources.stage(new EngineResources.Source() {
                public String[] list() throws IOException { return context.getAssets().list("engine"); }
                public InputStream open(String name) throws IOException { return context.getAssets().open("engine/" + name); }
            }, root);
            File privateRoot = new File(root, "launch-content");
            if (!privateRoot.isDirectory() && !privateRoot.mkdirs() && !privateRoot.isDirectory())
                throw new IOException("Cannot create private content directory");
            if (game.uri != null) {
                File local = PrivateContent.forLaunch(context, privateRoot, game.wad.getName(), game.fingerprint,
                    () -> Uri.parse(catalog.resolveAccessibleLocation(ContentCatalog.GAMES, game.hash, game.fingerprint)), progress);
                base = local.getAbsolutePath();
            } else {
                if (game.fingerprint == null || !game.fingerprint.equals(ManagedGames.hash(game.wad)))
                    throw new IOException("Game checksum changed; rescan the inventory");
                WadInfo.read(game.wad);
            }
            HashSet<String> preserve = new HashSet<>();
            for (String id : requestedMods) { int slash = id.indexOf('/'); if (slash > 0) preserve.add(id.substring(0, slash)); }
            HashMap<String, ManagedGames.Game> available = new HashMap<>();
            for (ManagedGames.Game mod : library.mods(preserve, false)) available.putIfAbsent(mod.hash + "/" + mod.wad.getName(), mod);
            for (String id : requestedMods) {
                ManagedGames.Game mod = available.get(id);
                if (mod == null) {
                    int slash = id.indexOf('/'); String name = slash < 0 ? id : id.substring(slash + 1);
                    throw new IOException("Required mod is unavailable: " + name + ". Locate it in Inventory Management or update this pack's selection.");
                }
                if (mod.uri != null) {
                    File local = PrivateContent.forLaunch(context, privateRoot, mod.wad.getName(), mod.fingerprint,
                        () -> Uri.parse(catalog.resolveAccessibleLocation(ContentCatalog.MODS, mod.hash, mod.fingerprint)), progress);
                    paths.add(local.getAbsolutePath());
                } else if (mod.fingerprint == null || !mod.fingerprint.equals(ManagedGames.hash(mod.wad))) {
                    throw new IOException("Mod checksum changed: " + mod.wad.getName());
                } else paths.add(mod.wad.getAbsolutePath());
            }
        }
        return new Result(base, paths, config, saves);
    }
}
