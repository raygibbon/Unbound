package org.riftdeck.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.DocumentsContract;
import android.provider.OpenableColumns;
import android.util.Log;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.EditText;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.UUID;

/** App-private game library; originals remain in the user's document provider. */
public final class LauncherActivity extends Activity {
    private static final int SELECT_FOLDER = 0x5244, SELECT_FILES = 0x5245, SELECT_MODS = 0x5246, IMPORT_PACK = 0x5247, EXPORT_PACK = 0x5248, RUN_GAME = 0x5249, SELECT_ARTWORK = 0x524a, SELECT_MOD_FOLDER = 0x524b, SELECT_LOCATE = 0x524c, SELECT_RECONNECT = 0x524d;
    private static final String TAG = "Unbound";
    private final ArrayList<ManagedGames.Game> games = new ArrayList<>();
    private final ArrayList<ManagedGames.Game> libraryGames = new ArrayList<>();
    private TextView status, launchSummary;
    private String selectedId;
    private String selectedPackId;
    private int libraryFilter;
    private final ArrayList<android.view.View> gameCards = new ArrayList<>();
    private Button folder, rescan, files, modImport, modSelect, packButton, profileSettings, touchSettings, editLayout, physicalSettings, play, cancel;
    private Button packActionsButton;
    private final AtomicBoolean cancelImport = new AtomicBoolean();
    private LinearLayout contentPanel, detailsPanel, gameGrid;
    private android.widget.ImageView detailsArtwork;
    private int currentSection;
    private UnboundTheme theme;
    private ArtworkOverrides overrides;
    private String pendingArtworkKind, pendingArtworkHash;
    private final ArrayList<Button> navigation = new ArrayList<>();
    private final java.util.HashSet<Integer> controllerDown = new java.util.HashSet<>();
    private boolean busy;
    private boolean gameStarting;
    private ContentCatalog catalog;
    private android.os.CancellationSignal scanCancel;
    private String pendingExport;
    private String pendingLocateCategory, pendingLocateId, pendingReconnectCategory, pendingReconnectUri;
    private File library() { return new File(getFilesDir(), "iwads"); }
    private File modLibrary() { return new File(getFilesDir(), "mods"); }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        theme = new UnboundTheme(this); overrides = new ArtworkOverrides(this); catalog = new ContentCatalog(this);
        if (state != null) { pendingArtworkKind = state.getString("art_kind"); pendingArtworkHash = state.getString("art_hash"); }
        selectedId = state != null ? state.getString("selected_game") : getPreferences(MODE_PRIVATE).getString("selected_game", null);
        selectedPackId = state != null ? state.getString("selected_pack_tile") : getPreferences(MODE_PRIVATE).getString("selected_pack_tile", null);
        if (state != null) libraryFilter = state.getInt("library_filter", 0);
        if (state != null) {
            pendingExport = state.getString("pending_export"); currentSection = state.getInt("section", 0);
            pendingLocateCategory = state.getString("locate_category");
            pendingLocateId = state.getString("locate_id");
            pendingReconnectCategory = state.getString("reconnect_category");
            pendingReconnectUri = state.getString("reconnect_uri");
        }
        if (state != null) { gameStarting = state.getBoolean("game_starting"); busy = gameStarting; }
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = (int)(24 * getResources().getDisplayMetrics().density);
        layout.setPadding(pad, pad, pad, pad);
        status = new TextView(this); status.setTextSize(18); layout.addView(status);
        folder = new Button(this); folder.setText("Add Folder");
        folder.setOnClickListener(v -> {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
            try { startActivityForResult(intent, SELECT_FOLDER); }
            catch (Exception e) { showGames("Cannot open folder picker: " + message(e)); }
        });
        layout.addView(folder);
        rescan = new Button(this); rescan.setText("Rescan Library");
        rescan.setOnClickListener(v -> scanFolders(catalog.folders()));
        layout.addView(rescan);
        files = new Button(this); files.setText("Add File");
        files.setOnClickListener(v -> selectDocuments(SELECT_FILES));
        layout.addView(files);
        modImport = new Button(this); modImport.setText("Add Folder");
        modImport.setOnClickListener(v -> {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
            try { startActivityForResult(intent, SELECT_MOD_FOLDER); }
            catch (Exception e) { showGames("Cannot open folder picker: " + message(e)); }
        });
        layout.addView(modImport);
        touchSettings = new Button(this); touchSettings.setText("Touch controls");
        touchSettings.setOnClickListener(v -> showTouchSettings()); layout.addView(touchSettings);
        editLayout = new Button(this); editLayout.setText("Edit touch layout");
        editLayout.setOnClickListener(v -> showTouchLayout()); layout.addView(editLayout);
        physicalSettings = new Button(this); physicalSettings.setText("Physical controller");
        physicalSettings.setOnClickListener(v -> { ManagedGames.Game game=selectedGame(); showPhysicalController(game==null ? getPreferences(MODE_PRIVATE) : activeControllerProfile(game)); }); layout.addView(physicalSettings);
        packButton = new Button(this); packButton.setText("Game packs");
        packButton.setOnClickListener(v -> managePacks()); layout.addView(packButton);
        profileSettings = new Button(this); profileSettings.setText("Configure");
        profileSettings.setOnClickListener(v -> showProfileSettings()); layout.addView(profileSettings);
        modSelect = new Button(this); modSelect.setText("Mods");
        modSelect.setOnClickListener(v -> selectMods()); layout.addView(modSelect);
        cancel = new Button(this); cancel.setText("Cancel import");
        cancel.setOnClickListener(v -> { cancelImport.set(true); if (scanCancel != null) scanCancel.cancel(); cancel.setEnabled(false); status.setText("Cancelling import…"); });
        layout.addView(cancel);
        launchSummary = new TextView(this); layout.addView(launchSummary);
        play = new Button(this); play.setText("Play");
        play.setOnClickListener(v -> startSelectedGame()); layout.addView(play);
        layout.removeAllViews();
        buildLauncher();
        busy = true;
        refresh("Checking registered inventory…");
        busy = false;
        scanFolders(catalog.folders());
    }
    private int dp(float value) { return theme.dp(value); }
    private android.graphics.drawable.Drawable artwork(String path) { return theme.artwork(path); }
    private String coverName(ManagedGames.Game game) {
        String path = theme.config.game(game.wad.getName());
        return path.isEmpty() ? theme.config.asset("fallback", "icon") : path;
    }
    private String modCoverName(String filename) {
        String path = theme.config.mod(filename);
        return path.isEmpty() ? theme.config.asset("fallback", "icon") : path;
    }
    private TextView label(String text, int size) { return theme.label(text, size); }
    private void styleButton(Button button, boolean primary) { theme.styleButton(button, primary); }
    private void addButton(LinearLayout parent, Button button) {
        if (button.getParent() instanceof android.view.ViewGroup) ((android.view.ViewGroup)button.getParent()).removeView(button);
        styleButton(button, button == play); LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(42)); lp.setMargins(dp(3), dp(3), dp(3), dp(3)); parent.addView(button, lp);
    }
    private void buildLauncher() {
        LinearLayout root = new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL); if (theme.appearance.get("background_visible", true)) root.setBackground(theme.tiledStone()); else root.setBackgroundColor(0xff151210);
        android.widget.FrameLayout header = new android.widget.FrameLayout(this); header.setBackground(theme.asset("header", "backgrounds/hellscape"));
        android.widget.ImageView logo = new android.widget.ImageView(this); logo.setImageDrawable(theme.asset("logo", "branding/logo"));
        logo.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER); header.addView(logo, new android.widget.FrameLayout.LayoutParams(-1, -1));
        root.addView(header, new LinearLayout.LayoutParams(-1, dp(theme.appearance.get("header_height", theme.dimension("header_height", 88), 48, 150))));
        LinearLayout body = new LinearLayout(this); body.setOrientation(LinearLayout.HORIZONTAL); root.addView(body, new LinearLayout.LayoutParams(-1, 0, 1));
        int windowWidth = getResources().getDisplayMetrics().widthPixels;
        int navWidth = Math.min(dp(128), Math.max(dp(82), windowWidth * 16 / 100));
        int detailWidth = Math.min(dp(205), Math.max(dp(150), windowWidth * 24 / 100));
        ScrollView navScroll = new ScrollView(this); navScroll.setFillViewport(false); navScroll.setBackground(theme.panelBackground()); body.addView(navScroll, new LinearLayout.LayoutParams(navWidth, -1));
        LinearLayout nav = new LinearLayout(this); nav.setOrientation(LinearLayout.VERTICAL); nav.setPadding(dp(4), dp(3), dp(4), dp(3)); navScroll.addView(nav);
        String[] sections = {"Library", "Mods", "Game Packs", "Settings", "About", "Inventory"};
        String[] icons = {"library", "mods", "packs", "settings", "about", "library"};
        int iconSize = theme.appearance.get("nav_icon_size", theme.dimension("nav_icon_width", 24), 16, 40);
        for (int i = 0; i < sections.length; i++) {
            final int section = i; Button b = new Button(this); b.setText(theme.appearance.get("nav_labels", true) ? sections[i] : "");
            b.setContentDescription(sections[i]); b.setMaxLines(2); b.setEllipsize(android.text.TextUtils.TruncateAt.END); b.setPadding(dp(6), dp(4), dp(6), dp(4)); b.setOnClickListener(v -> showSection(section)); styleButton(b, false);
            android.graphics.drawable.Drawable icon = artwork("icons/" + icons[i] + "_glyph");
            if (icon == null) icon = theme.asset("fallback", "icon");
            int availableIconWidth = Math.max(dp(16), navWidth - dp(theme.appearance.get("nav_labels", true) ? 72 : 20));
            int iconWidth = Math.min(dp(iconSize), availableIconWidth);
            if (icon != null) { int iconHeight = LauncherLayout.iconHeight(iconWidth, icon.getIntrinsicWidth(), icon.getIntrinsicHeight());
                icon.setBounds(0, 0, iconWidth, iconHeight); b.setCompoundDrawables(icon, null, null, null);
                int textHeight = (int)Math.ceil(2 * 13 * theme.appearance.get("font_size", 100, 75, 140) / 100f * getResources().getDisplayMetrics().scaledDensity);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, Math.max(Math.max(dp(44), iconHeight + dp(12)), textHeight + dp(10))); lp.setMargins(dp(2), dp(2), dp(2), dp(2)); nav.addView(b, lp);
            } else nav.addView(b, new LinearLayout.LayoutParams(-1, dp(44)));
            navigation.add(b);
        }
        contentPanel = new LinearLayout(this); contentPanel.setOrientation(LinearLayout.VERTICAL); contentPanel.setBackground(theme.panelBackground()); contentPanel.setPadding(dp(12), dp(8), dp(12), dp(8)); body.addView(contentPanel, new LinearLayout.LayoutParams(0, -1, 1));
        detailsPanel = new LinearLayout(this); detailsPanel.setOrientation(LinearLayout.VERTICAL); detailsPanel.setBackground(theme.panelBackground()); detailsPanel.setPadding(dp(5), dp(4), dp(5), dp(4));
        body.addView(detailsPanel, new LinearLayout.LayoutParams(detailWidth, -1));
        detailsArtwork = new android.widget.ImageView(this); detailsArtwork.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER); detailsPanel.addView(detailsArtwork, new LinearLayout.LayoutParams(-1, 0, 1));
        launchSummary.setTextColor(android.graphics.Color.WHITE); launchSummary.setTextSize(12); detailsPanel.addView(launchSummary);
        addButton(detailsPanel, play); addButton(detailsPanel, modSelect); addButton(detailsPanel, profileSettings);
        packActionsButton = new Button(this); packActionsButton.setText("Pack actions");
        packActionsButton.setOnClickListener(v -> { ManagedGames.Game game = selectedGame(); if (game != null && selectedPackId != null) packActions(game, selectedPackId); });
        addButton(detailsPanel, packActionsButton); packActionsButton.setVisibility(android.view.View.GONE);
        TextView hints = label("A SELECT    B BACK    X MODS    Y OPTIONS    LB/RB SECTIONS    D-PAD NAVIGATE", 10); hints.setBackgroundColor(0xff332b25); if (theme.appearance.get("hints_visible", true)) root.addView(hints);
        contentPanel.addOnLayoutChangeListener((v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            if (right - left > 0 && right - left != oldRight - oldLeft && currentSection == 0) showSection(currentSection);
        });
        setContentView(root);
    }
    private void showSection(int section) {
        currentSection = section; for (int i = 0; i < navigation.size(); i++) navigation.get(i).setSelected(i == section); contentPanel.removeAllViews();
        contentPanel.addView(label(new String[]{"GAME LIBRARY", "MOD LIBRARY", "GAME PACKS", "SETTINGS", "ABOUT", "INVENTORY MANAGEMENT"}[section], 18));
        ScrollView scroll = new ScrollView(this); contentPanel.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout panel = new LinearLayout(this); panel.setOrientation(LinearLayout.VERTICAL); scroll.addView(panel);
        if (section == 0) {
            LinearLayout actions = new LinearLayout(this); panel.addView(actions);
            for (Button b : new Button[]{folder, rescan, files}) { if (b.getParent() instanceof android.view.ViewGroup) ((android.view.ViewGroup)b.getParent()).removeView(b); styleButton(b, false); actions.addView(b, new LinearLayout.LayoutParams(0, dp(44), 1)); }
            Button manageFolders = new Button(this); manageFolders.setText("Manage Folders"); manageFolders.setEnabled(!busy); manageFolders.setOnClickListener(v -> manageFolders()); addButton(panel, manageFolders);
            Button manageInventory = new Button(this); manageInventory.setText("Inventory Management"); manageInventory.setEnabled(!busy); manageInventory.setOnClickListener(v -> showSection(5)); addButton(panel, manageInventory);
            Button savePack = new Button(this); savePack.setText("Save current selection as Game Pack");
            savePack.setEnabled(!busy && selectedGame() != null); savePack.setOnClickListener(v -> editPackName(selectedGame(), true, true)); addButton(panel, savePack);
            LinearLayout filters = new LinearLayout(this); panel.addView(filters);
            String[] filterLabels = {"All games", "Base games", "Game Packs"};
            for (int i = 0; i < filterLabels.length; i++) {
                final int filter = i; Button button = new Button(this); button.setText(filterLabels[i]); styleButton(button, false);
                button.setSelected(libraryFilter == i); button.setOnClickListener(v -> { libraryFilter = filter; showSection(0); });
                filters.addView(button, new LinearLayout.LayoutParams(0, dp(44), 1));
            }
            if (games.isEmpty()) panel.addView(label("Your library is empty. Add a games folder or file to begin.", 14));
            gameCards.clear();
            android.widget.GridLayout grid = new android.widget.GridLayout(this);
            int gridWidth = contentPanel.getWidth(); if (gridWidth == 0) gridWidth = Math.max(dp(140), getResources().getDisplayMetrics().widthPixels * 60 / 100);
            int coverDp = theme.appearance.get("cover_size", theme.dimension("cover_size", 104), 64, 150);
            int cellWidth = dp(coverDp + 26) + dp(6);
            int available = Math.max(1, gridWidth - contentPanel.getPaddingLeft() - contentPanel.getPaddingRight());
            int columns = LauncherLayout.columns(available, cellWidth, theme.appearance.get("grid_columns", 0, 0, 5)); grid.setColumnCount(columns); panel.addView(grid);
            for (ManagedGames.Game game : libraryGames) {
                if (!GamePackLibrary.shown(libraryFilter, false)) continue;
                if (!ContentCatalog.GAMES.equals(catalog.classification(game.hash, ContentCatalog.GAMES))) continue;
                if (catalog.isExcluded(ContentCatalog.GAMES, game.hash)) continue;
                LinearLayout card = new LinearLayout(this); card.setOrientation(LinearLayout.VERTICAL); card.setPadding(dp(4), dp(4), dp(4), dp(4));
                card.setFocusable(true); card.setClickable(true); card.setBackground(cardBackground()); card.setSelected(selectedPackId == null && gameId(game).equals(selectedId));
                android.widget.ImageView image = new android.widget.ImageView(this); image.setImageDrawable(contentArtwork("game", game, coverName(game))); image.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
                int coverSize = theme.appearance.get("cover_size", theme.dimension("cover_size", 104), 64, 150);
                card.addView(image, new LinearLayout.LayoutParams(-1, dp(coverSize)));
                TextView name = label(overrides.name("game", game.hash, game.wad.getName()), 13); name.setMaxLines(2); name.setEllipsize(android.text.TextUtils.TruncateAt.END); card.addView(name);
                card.setContentDescription("Select " + game.wad.getName());
                card.setOnLongClickListener(v -> { contentMenu("game", game); return true; });
                card.setOnClickListener(v -> { if (!busy) { selectGame(game); for (android.view.View c : gameCards) c.setSelected(c == card); } });
                android.widget.GridLayout.LayoutParams cell = new android.widget.GridLayout.LayoutParams(); cell.width = dp(coverSize + 26); cell.height = dp(coverSize + 46); cell.setMargins(dp(3), dp(3), dp(3), dp(3)); grid.addView(card, cell); gameCards.add(card);
            }
            if (GamePackLibrary.shown(libraryFilter, true)) {
                java.util.Map<String, ?> prefs = getPreferences(MODE_PRIVATE).getAll();
                ArrayList<GamePackLibrary.Pack> visiblePacks = new ArrayList<>();
                HashMap<String, TextView> packStatuses = new HashMap<>();
                java.util.HashSet<String> knownBases = new java.util.HashSet<>();
                for (ManagedGames.Game game : games) knownBases.add(game.hash);
                for (ManagedGames.Game game : games) for (GamePackLibrary.Pack pack : GamePackLibrary.forBase(game.hash, prefs)) {
                    LinearLayout card = new LinearLayout(this); card.setOrientation(LinearLayout.VERTICAL); card.setPadding(dp(4), dp(4), dp(4), dp(4));
                    card.setFocusable(true); card.setClickable(true); card.setBackground(cardBackground());
                    card.setSelected(gameId(game).equals(selectedId) && pack.id.equals(selectedPackId));
                    android.widget.ImageView image = new android.widget.ImageView(this);
                    image.setImageDrawable(packArtwork(game, pack.id));
                    image.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
                    int coverSize = theme.appearance.get("cover_size", theme.dimension("cover_size", 104), 64, 150);
                    card.addView(image, new LinearLayout.LayoutParams(-1, dp(coverSize)));
                    TextView name = label(pack.name, 13); name.setSingleLine(true); name.setEllipsize(android.text.TextUtils.TruncateAt.END); card.addView(name);
                    TextView kind = label(pack.supported ? "Game Pack · " + pack.mods.size() + " mods" : "Unsupported pack version", 10); kind.setSingleLine(true); kind.setEllipsize(android.text.TextUtils.TruncateAt.END); card.addView(kind);
                    visiblePacks.add(pack); packStatuses.put(pack.base + "." + pack.id, kind);
                    card.setContentDescription("Select Game Pack " + pack.name);
                    card.setOnClickListener(v -> { if (!busy) { selectPack(game, pack.id); for (android.view.View c : gameCards) c.setSelected(c == card); } });
                    card.setOnLongClickListener(v -> { if (!busy) { selectPack(game, pack.id); packActions(game, pack.id); } return true; });
                    android.widget.GridLayout.LayoutParams cell = new android.widget.GridLayout.LayoutParams(); cell.width = dp(coverSize + 26); cell.height = dp(coverSize + 62); cell.setMargins(dp(3), dp(3), dp(3), dp(3)); grid.addView(card, cell); gameCards.add(card);
                }
                for (String base : GamePackLibrary.baseIds(prefs)) {
                    if (knownBases.contains(base)) continue;
                    for (GamePackLibrary.Pack pack : GamePackLibrary.forBase(base, prefs)) {
                        LinearLayout card = new LinearLayout(this); card.setOrientation(LinearLayout.VERTICAL); card.setPadding(dp(4), dp(4), dp(4), dp(4));
                        card.setFocusable(true); card.setClickable(true); card.setBackground(cardBackground());
                        android.widget.ImageView image = new android.widget.ImageView(this); android.graphics.drawable.Drawable custom = overrides.get("pack", pack.id);
                        image.setImageDrawable(custom != null ? custom : theme.asset("fallback", "icon")); image.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
                        int coverSize = theme.appearance.get("cover_size", theme.dimension("cover_size", 104), 64, 150);
                        card.addView(image, new LinearLayout.LayoutParams(-1, dp(coverSize)));
                        TextView name = label(pack.name, 13); name.setSingleLine(true); name.setEllipsize(android.text.TextUtils.TruncateAt.END); card.addView(name);
                        TextView warning = label("Base game unavailable", 10); warning.setSingleLine(true); warning.setEllipsize(android.text.TextUtils.TruncateAt.END); card.addView(warning);
                        card.setContentDescription("Game Pack " + pack.name + ": base game unavailable");
                        card.setOnClickListener(v -> new AlertDialog.Builder(this).setTitle(pack.name)
                            .setMessage("The base game is unavailable. Reconnect or locate it in Inventory Management; this pack and its saves are retained.")
                            .setNegativeButton("Close", null).setPositiveButton("Open inventory", (dialog, which) -> showSection(5)).show());
                        android.widget.GridLayout.LayoutParams cell = new android.widget.GridLayout.LayoutParams(); cell.width = dp(coverSize + 26); cell.height = dp(coverSize + 62); cell.setMargins(dp(3), dp(3), dp(3), dp(3)); grid.addView(card, cell); gameCards.add(card);
                    }
                }
                if (!visiblePacks.isEmpty()) new Thread(() -> {
                    ArrayList<ManagedGames.Game> mods = ManagedGames.listMods(modLibrary());
                    mods.addAll(ManagedGames.list(library())); mods.addAll(allDocumentReferences());
                    java.util.HashSet<String> availableMods = new java.util.HashSet<>();
                    for (ManagedGames.Game mod : mods) if (mod.available) availableMods.add(modId(mod));
                    runOnUiThread(() -> {
                        if (isDestroyed() || currentSection != 0 || !grid.isAttachedToWindow()) return;
                        for (GamePackLibrary.Pack pack : visiblePacks) if (pack.supported && !GamePackLibrary.missingMods(pack, availableMods).isEmpty()) {
                            TextView status = packStatuses.get(pack.base + "." + pack.id);
                            if (status != null) { status.setText("Missing mod · needs attention"); status.setContentDescription("Game Pack has missing mods"); }
                        }
                    });
                }, "pack-content-check").start();
            }
        } else if (section == 1) {
            addButton(panel, modImport); Button addModFile = new Button(this); addModFile.setText("Add File"); addModFile.setEnabled(!busy); addModFile.setOnClickListener(v -> selectDocuments(SELECT_MODS)); addButton(panel, addModFile); Button chooseMods = new Button(this); chooseMods.setText("Select mods and load order"); chooseMods.setOnClickListener(v -> selectMods()); addButton(panel, chooseMods); Button reorder = new Button(this); reorder.setText("Change mod order"); reorder.setOnClickListener(v -> reorderMods()); addButton(panel, reorder);
            EditText search = new EditText(this); search.setSingleLine(true); search.setHint("Search imported mods"); search.setTextColor(android.graphics.Color.WHITE); search.setHintTextColor(0xffbdb2aa); panel.addView(search);
            LinearLayout list = new LinearLayout(this); list.setOrientation(LinearLayout.VERTICAL); panel.addView(list);
            ArrayList<ManagedGames.Game> mods = new ArrayList<>();
            Runnable render = () -> { list.removeAllViews(); String query = search.getText().toString().toLowerCase(java.util.Locale.ROOT);
                for (ManagedGames.Game mod : mods) if (ContentCatalog.MODS.equals(catalog.classification(mod.hash, ContentCatalog.MODS)) && !catalog.isExcluded(ContentCatalog.MODS, mod.hash) && mod.wad.getName().toLowerCase(java.util.Locale.ROOT).contains(query)) {
                    LinearLayout row = new LinearLayout(this); row.setGravity(android.view.Gravity.CENTER_VERTICAL);
                    android.widget.ImageView cover = new android.widget.ImageView(this); cover.setImageDrawable(contentArtwork("mod", mod, modCoverName(mod.wad.getName()))); cover.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER); row.addView(cover, new LinearLayout.LayoutParams(dp(72), dp(72)));
                    row.setFocusable(true); row.setOnLongClickListener(v -> { contentMenu("mod", mod); return true; });
                    row.addView(label(overrides.name("mod", mod.hash, mod.wad.getName()) + "\n" + (mod.info.size / 1048576) + " MB · Compatibility not verified", 12), new LinearLayout.LayoutParams(0, -2, 1)); list.addView(row);
                }
            }; render.run();
            new Thread(() -> { ArrayList<ManagedGames.Game> found = visibleMods();
                runOnUiThread(() -> { if (!isDestroyed() && currentSection == 1 && list.isAttachedToWindow()) { mods.clear(); mods.addAll(found); render.run(); } });
            }, "mod-library-scan").start();
            search.addTextChangedListener(new android.text.TextWatcher() { public void beforeTextChanged(CharSequence x, int start, int count, int after) {} public void onTextChanged(CharSequence x, int start, int before, int count) { render.run(); } public void afterTextChanged(android.text.Editable x) {} });
        }
        else if (section == 2) {
            ArrayList<ManagedGames.Game> selectableGames = visibleGames();
            Button baseGame = new Button(this); baseGame.setText("Choose base game"); baseGame.setEnabled(!busy && !selectableGames.isEmpty());
            baseGame.setOnClickListener(v -> {
                CharSequence[] names = new CharSequence[selectableGames.size()];
                for (int i = 0; i < selectableGames.size(); i++) names[i] = overrides.name("game", selectableGames.get(i).hash, selectableGames.get(i).wad.getName());
                new AlertDialog.Builder(this).setTitle("Choose base game").setItems(names, (dialog, which) -> { selectGame(selectableGames.get(which)); showSection(2); }).setNegativeButton("Cancel", null).show();
            }); addButton(panel, baseGame);
            addButton(panel, packButton); Button options = new Button(this); options.setText("Configure"); options.setOnClickListener(v -> showProfileSettings()); addButton(panel, options);
            ManagedGames.Game game = selectedGame();
            if (game == null) panel.addView(label("Choose a base game to manage its packs.", 14));
            else {
                panel.addView(label("Packs for " + overrides.name("game", game.hash, game.wad.getName()), 14));
                android.content.SharedPreferences prefs = getPreferences(MODE_PRIVATE);
                ArrayList<String> packs = ModSelection.decode(prefs.getString("pack.ids." + game.hash, "")); packs.add(0, "");
                for (String id : packs) {
                    String packName = id.isEmpty() ? "Default" : prefs.getString("pack.name." + game.hash + "." + id, "Unnamed pack");
                    Button select = new Button(this); select.setText(packName); addButton(panel, select); select.setSelected(id.equals(currentPack(game)));
                    select.setOnClickListener(v -> { prefs.edit().putString("pack.current." + game.hash, id).putString("selected_pack_tile", id.isEmpty() ? null : id).apply(); selectedPackId = id.isEmpty() ? null : id; showGames("Selected pack: " + packName); showSection(2); });
                    select.setOnLongClickListener(v -> { managePacks(); return true; });
                }
                if (!currentPack(game).isEmpty()) {
                    Button edit = new Button(this); edit.setText("Actions for selected pack");
                    edit.setOnClickListener(v -> { selectPack(game, currentPack(game)); packActions(game, currentPack(game)); }); addButton(panel, edit);
                }
            }
        }
        else if (section == 3) { Button appearance = new Button(this); appearance.setText("Appearance"); appearance.setOnClickListener(v -> showAppearance()); addButton(panel, appearance); addButton(panel, touchSettings); addButton(panel, editLayout); addButton(panel, physicalSettings); Button options = new Button(this); options.setText("Configure"); options.setOnClickListener(v -> showProfileSettings()); addButton(panel, options); Button storage = new Button(this); storage.setText("Storage management"); storage.setOnClickListener(v -> showStorageManagement()); addButton(panel, storage); }
        else if (section == 4) panel.addView(label("UNBOUND\nPowered by UZDoom", 16));
        else showInventory(panel);
        if (status.getParent() instanceof android.view.ViewGroup) ((android.view.ViewGroup)status.getParent()).removeView(status);
        status.setTextColor(0xffd9c9b8); status.setTextSize(12); panel.addView(status); addButton(panel, cancel);
    }
    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (!focused) controllerDown.clear();
        if (focused) getWindow().getDecorView().setSystemUiVisibility(
            android.view.View.SYSTEM_UI_FLAG_FULLSCREEN | android.view.View.SYSTEM_UI_FLAG_HIDE_NAVIGATION |
            android.view.View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }
    @Override public boolean dispatchKeyEvent(android.view.KeyEvent event) {
        int code = event.getKeyCode();
        if (code == android.view.KeyEvent.KEYCODE_BUTTON_A || code == android.view.KeyEvent.KEYCODE_BUTTON_B ||
            code == android.view.KeyEvent.KEYCODE_BUTTON_X || code == android.view.KeyEvent.KEYCODE_BUTTON_Y ||
            code == android.view.KeyEvent.KEYCODE_BUTTON_L1 || code == android.view.KeyEvent.KEYCODE_BUTTON_R1) {
            if (event.getAction() == android.view.KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) controllerDown.add(code);
            else if (event.getAction() == android.view.KeyEvent.ACTION_UP) {
                boolean armed = controllerDown.remove(code);
                if (armed && !event.isCanceled()) {
                    if (code == android.view.KeyEvent.KEYCODE_BUTTON_A) { android.view.View focused = getCurrentFocus(); if (focused != null && focused.isEnabled()) focused.performClick(); }
                    else if (code == android.view.KeyEvent.KEYCODE_BUTTON_B) { if (currentSection != 0) showSection(0); else onBackPressed(); }
                    else if (code == android.view.KeyEvent.KEYCODE_BUTTON_X) selectMods();
                    else if (code == android.view.KeyEvent.KEYCODE_BUTTON_Y) { android.view.View focused = getCurrentFocus(); if (focused != null) focused.performLongClick(); }
                    else { int delta = code == android.view.KeyEvent.KEYCODE_BUTTON_L1 ? -1 : 1; showSection((currentSection + delta + 6) % 6); navigation.get(currentSection).requestFocus(); }
                }
            }
            return true;
        }
        return super.dispatchKeyEvent(event);
    }
    private android.graphics.drawable.Drawable contentArtwork(String kind, ManagedGames.Game game, String fallback) {
        android.graphics.drawable.Drawable custom = overrides.get(kind, game.hash); if (custom != null) return custom;
        android.graphics.drawable.Drawable themed = artwork(fallback); return themed != null ? themed : theme.asset("fallback", "icon");
    }
    private android.graphics.drawable.Drawable packArtwork(ManagedGames.Game game, String id) {
        String mode = getPreferences(MODE_PRIVATE).getString("pack.artwork." + id, "custom");
        if (mode.startsWith("bundled:")) {
            android.graphics.drawable.Drawable bundled = artwork(mode.substring("bundled:".length()));
            if (bundled != null) return bundled;
        } else if (mode.equals("custom")) {
            android.graphics.drawable.Drawable custom = overrides.get("pack", id); if (custom != null) return custom;
        }
        return contentArtwork("game", game, coverName(game));
    }
    private void contentMenu(String kind, ManagedGames.Game game) {
        if (busy) return;
        new AlertDialog.Builder(this).setTitle(overrides.name(kind, game.hash, game.wad.getName()))
            .setItems(new String[]{"Change artwork", "Change display name", "Restore default artwork", "Restore default name", "Content information", "Delete from Inventory"}, (dialog, which) -> {
                if (which == 0) {
                    pendingArtworkKind = kind; pendingArtworkHash = game.hash;
                    Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*");
                    try { startActivityForResult(intent, SELECT_ARTWORK); } catch (Exception e) { pendingArtworkKind = null; pendingArtworkHash = null; showGames("Cannot open image picker: " + message(e)); }
                } else if (which == 1) {
                    EditText input = new EditText(this); input.setSingleLine(true); input.setText(overrides.name(kind, game.hash, game.wad.getName()));
                    new AlertDialog.Builder(this).setTitle("Display name").setView(input).setPositiveButton("Save", (d, w) -> {
                        String name = input.getText().toString().trim(); if (name.isEmpty() || name.length() > 100 || name.chars().anyMatch(Character::isISOControl)) { showGames("Display name must be 1–100 characters."); return; }
                        overrides.setName(kind, game.hash, name); updateLaunchSummary(); showSection(currentSection);
                    }).setNegativeButton("Cancel", null).show();
                } else if (which == 2) {
                    try { overrides.remove(kind, game.hash); updateLaunchSummary(); showSection(currentSection); } catch (IOException e) { showGames(message(e)); }
                } else if (which == 3) { overrides.resetName(kind, game.hash); updateLaunchSummary(); showSection(currentSection);
                } else if (which == 4) new AlertDialog.Builder(this).setTitle("Content information").setMessage(game.wad.getName() + "\n" + game.info.size + " bytes\n" + (game.uri == null ? "SHA-256: " : "Reference ID: ") + game.hash + "\nCompatibility is not verified.").setPositiveButton("Close", null).show();
                else confirmExclusion("game".equals(kind) ? ContentCatalog.GAMES : ContentCatalog.MODS, game.hash);
            }).setNegativeButton("Cancel", null).show();
    }
    private void showAppearance() {
        LinearLayout panel = new LinearLayout(this); panel.setOrientation(LinearLayout.VERTICAL); int padding = dp(12); panel.setPadding(padding, 0, padding, 0);
        panel.addView(label("Theme: Classic Inferno", 14));
        SeekBar scale = settingSlider(panel, "Interface scale", 75, 125, theme.appearance.get("interface_scale", 100, 75, 125));
        SeekBar icons = settingSlider(panel, "Navigation icon size", 16, 40, theme.appearance.get("nav_icon_size", theme.dimension("nav_icon_width", 24), 16, 40), " dp");
        SeekBar cover = settingSlider(panel, "Game artwork size", 64, 150, theme.appearance.get("cover_size", theme.dimension("cover_size", 104), 64, 150), " dp");
        SeekBar font = settingSlider(panel, "Font size", 75, 140, theme.appearance.get("font_size", 100, 75, 140));
        SeekBar header = settingSlider(panel, "Header height", 48, 150, theme.appearance.get("header_height", theme.dimension("header_height", 88), 48, 150), " dp");
        TextView densityLabel = label("Grid columns (0 = automatic)", 14); panel.addView(densityLabel);
        SeekBar density = new SeekBar(this); density.setMax(5); density.setProgress(theme.appearance.get("grid_columns", 0, 0, 5)); panel.addView(density);
        android.widget.CheckBox labels = new android.widget.CheckBox(this); labels.setText("Show navigation labels"); labels.setChecked(theme.appearance.get("nav_labels", true)); panel.addView(labels);
        android.widget.CheckBox background = new android.widget.CheckBox(this); background.setText("Show background texture"); background.setChecked(theme.appearance.get("background_visible", true)); panel.addView(background);
        android.widget.CheckBox hints = new android.widget.CheckBox(this); hints.setText("Show controller hints"); hints.setChecked(theme.appearance.get("hints_visible", true)); panel.addView(hints);
        ScrollView scroll = new ScrollView(this); scroll.addView(panel);
        new AlertDialog.Builder(this).setTitle("Appearance").setView(scroll).setPositiveButton("Apply", (dialog, which) -> {
            AppearanceOptions options = theme.appearance; options.put("interface_scale", scale.getProgress() + 75); options.put("nav_icon_size", icons.getProgress() + 16);
            options.put("cover_size", cover.getProgress() + 64); options.put("font_size", font.getProgress() + 75); options.put("header_height", header.getProgress() + 48);
            options.put("grid_columns", density.getProgress()); options.put("nav_labels", labels.isChecked()); options.put("background_visible", background.isChecked()); options.put("hints_visible", hints.isChecked()); recreate();
        }).setNeutralButton("Reset all", (dialog, which) -> { theme.appearance.reset(); recreate(); }).setNegativeButton("Cancel", null).show();
    }
    private static String message(Exception e) { return e.getMessage() == null ? e.toString() : e.getMessage(); }
    private void showGames(String text) {
        status.setText(text); folder.setEnabled(!busy); files.setEnabled(!busy);
        rescan.setEnabled(!busy && (!catalog.folders().isEmpty() ||
            !catalog.entries(ContentCatalog.GAMES).isEmpty() || !catalog.entries(ContentCatalog.MODS).isEmpty()));
        cancel.setEnabled(busy && !cancelImport.get()); cancel.setVisibility(busy ? android.view.View.VISIBLE : android.view.View.GONE);
        ManagedGames.Game selected = selectedGame();
        play.setEnabled(!busy && selected != null && selected.available && !selected.info.needsBase);
        touchSettings.setEnabled(!busy); editLayout.setEnabled(!busy);
        modImport.setEnabled(!busy); modSelect.setEnabled(!busy && !games.isEmpty());
        packButton.setEnabled(!busy && !games.isEmpty()); profileSettings.setEnabled(!busy && !games.isEmpty());
        updateLaunchSummary();
    }
    private void updateLaunchSummary() {
        if (launchSummary == null) return;
        ManagedGames.Game game = selectedGame();
        if (game == null) { launchSummary.setText("No base game selected"); if (detailsArtwork != null) detailsArtwork.setImageDrawable(null); if (packActionsButton != null) packActionsButton.setVisibility(android.view.View.GONE); return; }
        if (selectedPackId != null && !selectedPackId.equals(currentPack(game))) selectedPackId = null;
        launchSummary.setText(overrides.name("game", game.hash, game.wad.getName()) + "\nEngine: UZDoom\nProfile: " + currentPackName(game) + "\nActive mods: " + selectedMods(game).size());
        if (detailsArtwork != null) detailsArtwork.setImageDrawable(selectedPackId != null ? packArtwork(game, selectedPackId) : contentArtwork("game", game, coverName(game)));
        if (packActionsButton != null) packActionsButton.setVisibility(selectedPackId == null ? android.view.View.GONE : android.view.View.VISIBLE);
    }
    private void refresh(String text) {
        ArrayList<ManagedGames.Game> inventory = ManagedGames.list(library());
        inventory.addAll(ManagedGames.listMods(modLibrary()));
        inventory.addAll(allDocumentReferences());
        java.util.HashSet<String> preserve = new java.util.HashSet<>();
        preserve.addAll(GamePackLibrary.baseIds(getPreferences(MODE_PRIVATE).getAll()));
        if (selectedId != null) preserve.add(selectedId);
        ArrayList<ManagedGames.Game> availableInventory = LibrarySelection.availableGames(inventory);
        libraryGames.clear();
        libraryGames.addAll(deduplicateByFingerprint(LibrarySelection.visibleGames(availableInventory,
            id -> catalog.isExcluded(ContentCatalog.GAMES, id) ||
                !ContentCatalog.GAMES.equals(catalog.classification(id, ContentCatalog.GAMES))), preserve));
        games.clear(); games.addAll(deduplicateByFingerprint(availableInventory, preserve));
        java.util.HashSet<String> present = new java.util.HashSet<>();
        for (ManagedGames.Game game : games) present.add(game.hash);
        for (ManagedGames.Game game : inventory)
            if (game.available && preserve.contains(game.hash) && present.add(game.hash)) games.add(game);
        for (ManagedGames.Game game : libraryGames) if (present.add(game.hash)) games.add(game);
        ArrayList<String> available = new ArrayList<>();
        for (ManagedGames.Game game : (selectedPackId == null ? visibleGames() : games)) available.add(gameId(game));
        selectedId = LibrarySelection.reconcile(selectedId, available);
        showGames(text);
        if (contentPanel != null) showSection(currentSection);
    }
    static ArrayList<ManagedGames.Game> deduplicateByFingerprint(
            ArrayList<ManagedGames.Game> source, java.util.Set<String> preserveIds) {
        ArrayList<ManagedGames.Game> result = new ArrayList<>();
        HashMap<String, Integer> byFingerprint = new HashMap<>();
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
    private void selectDocuments(int request) {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            .setType("*/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try { startActivityForResult(intent, request); }
        catch (Exception e) { showGames("Cannot open file picker: " + message(e)); }
    }
    private void retainFolderPermission(Intent result, Uri tree) {
        int flags = result.getFlags();
        if ((flags & Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION) == 0 ||
            (flags & Intent.FLAG_GRANT_READ_URI_PERMISSION) == 0)
            throw new SecurityException("Folder picker did not grant persistent read access");
        getContentResolver().takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION);
        for (android.content.UriPermission permission : getContentResolver().getPersistedUriPermissions()) {
            if (tree.equals(permission.getUri()) && permission.isReadPermission()) return;
        }
        throw new SecurityException("Android did not retain read access to the selected folder");
    }
    private void registerFiles(ArrayList<Uri> uris, String category) {
        cancelImport.set(false);
        scanCancel = new android.os.CancellationSignal();
        busy = true; showGames("Registering files…");
        new Thread(() -> {
            int count = 0; ArrayList<String> errors = new ArrayList<>();
            for (Uri uri : uris) {
                if (cancelImport.get()) break;
                try {
                getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                Source source = querySource(uri);
                    catalog.addFile(uri, category, source.name, source.size, source.modified, null, scanCancel); count++;
                } catch (Exception e) {
                    if (!cancelImport.get()) errors.add(message(e));
                    break;
                }
            }
            String result = cancelImport.get() ? "Registration cancelled; completed references were retained." :
                "Registered and fingerprinted " + count + " file(s)." +
                    (errors.isEmpty() ? "" : "\n" + android.text.TextUtils.join("\n", errors));
            runOnUiThread(() -> { if (!isDestroyed()) { busy = false; scanCancel = null; refresh(result); } });
        }, "register-documents").start();
    }
    private ArrayList<ManagedGames.Game> references(String category) {
        ArrayList<ManagedGames.Game> result = new ArrayList<>();
        for (String source : new String[]{ContentCatalog.GAMES, ContentCatalog.MODS, ContentCatalog.UNCLASSIFIED})
            for (ContentCatalog.Entry entry : catalog.entries(source))
                if (category.equals(source) || category.equals(catalog.classification(entry.id, source)))
                    result.add(localAwareReference(entry, new File(getFilesDir(), "launch-content")));
        return result;
    }
    private ArrayList<ManagedGames.Game> allDocumentReferences() {
        ArrayList<ManagedGames.Game> result = new ArrayList<>();
        for (String source : new String[]{ContentCatalog.GAMES, ContentCatalog.MODS, ContentCatalog.UNCLASSIFIED})
            for (ContentCatalog.Entry entry : catalog.entries(source))
                result.add(localAwareReference(entry, new File(getFilesDir(), "launch-content")));
        return result;
    }
    private ArrayList<ManagedGames.Game> visibleGames() {
        return new ArrayList<>(libraryGames);
    }
    static ManagedGames.Game localAwareReference(ContentCatalog.Entry entry, File root) {
        return new ManagedGames.Game(new File(entry.name), WadInfo.reference(entry.size),
            entry.id, entry.fingerprint, entry.uri, entry.available ||
                PrivateContent.hasLocalCopy(root, entry.name, entry.fingerprint));
    }
    private ArrayList<ManagedGames.Game> allMods() {
        ArrayList<ManagedGames.Game> result = ManagedGames.listMods(modLibrary());
        result.addAll(ManagedGames.list(library()));
        result.addAll(allDocumentReferences());
        java.util.HashSet<String> preserve = new java.util.HashSet<>();
        ManagedGames.Game game = selectedGame();
        if (game != null) for (String id : selectedMods(game)) {
            int slash = id.indexOf('/');
            if (slash > 0) preserve.add(id.substring(0, slash));
        }
        return deduplicateByFingerprint(LibrarySelection.availableGames(result), preserve);
    }
    private ArrayList<ManagedGames.Game> visibleMods() {
        ArrayList<ManagedGames.Game> inventory = ManagedGames.listMods(modLibrary());
        inventory.addAll(ManagedGames.list(library()));
        inventory.addAll(allDocumentReferences());
        return deduplicateByFingerprint(LibrarySelection.visibleGames(LibrarySelection.availableGames(inventory),
            id -> catalog.isExcluded(ContentCatalog.MODS, id) ||
                !ContentCatalog.MODS.equals(catalog.classification(id, ContentCatalog.MODS))), java.util.Collections.emptySet());
    }
    private void showStorageManagement() {
        if (busy) return;
        File root = new File(getFilesDir(), "launch-content");
        ArrayList<LocalResourceStorage.Item> items = LocalResourceStorage.list(root);
        java.util.HashSet<String> referenced = new java.util.HashSet<>();
        HashMap<String, ArrayList<String>> resourceLabels = new HashMap<>();
        for (String category : new String[]{ContentCatalog.GAMES, ContentCatalog.MODS})
            for (ContentCatalog.Entry entry : catalog.entries(category)) {
                if (entry.fingerprint == null) continue;
                referenced.add(entry.fingerprint);
                ArrayList<String> labels = resourceLabels.get(entry.fingerprint);
                if (labels == null) { labels = new ArrayList<>(); resourceLabels.put(entry.fingerprint, labels); }
                labels.add((ContentCatalog.GAMES.equals(category) ? "Game: " : "Mod: ") + entry.name);
            }
        for (ManagedGames.Game game : ManagedGames.list(library())) if (game.fingerprint != null) referenced.add(game.fingerprint);
        for (ManagedGames.Game mod : ManagedGames.listMods(modLibrary())) if (mod.fingerprint != null) referenced.add(mod.fingerprint);
        long used = 0; for (LocalResourceStorage.Item item : items) used += item.bytes;
        LinearLayout panel = new LinearLayout(this); panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(16), dp(8), dp(16), dp(8));
        panel.addView(label("Internal storage: " + android.text.format.Formatter.formatFileSize(this, getFilesDir().getTotalSpace()) +
            " total · " + android.text.format.Formatter.formatFileSize(this, getFilesDir().getUsableSpace()) + " available\n" +
            "Local resources: " + android.text.format.Formatter.formatFileSize(this, used), 14));
        panel.addView(label("Removing a local copy keeps its original library entry, source, profiles and saves.", 12));
        ArrayList<String> unused = new ArrayList<>(), all = new ArrayList<>();
        AlertDialog[] storageDialog = new AlertDialog[1];
        for (LocalResourceStorage.Item item : items) {
            all.add(item.hash); if (!referenced.contains(item.hash)) unused.add(item.hash);
            Button entry = new Button(this);
            ArrayList<String> labels = resourceLabels.get(item.hash);
            String displayName = labels == null ? item.names : android.text.TextUtils.join(", ", labels);
            entry.setText(displayName + " · " + android.text.format.Formatter.formatFileSize(this, item.bytes) +
                (referenced.contains(item.hash) ? "" : " · unused") + " · Remove");
            entry.setOnClickListener(v -> { storageDialog[0].dismiss(); confirmLocalRemoval("Remove local copy of " + displayName + "?", java.util.Collections.singletonList(item.hash)); });
            addButton(panel, entry);
        }
        if (items.isEmpty()) panel.addView(label("No local resource copies.", 14));
        Button removeUnused = new Button(this); removeUnused.setText("Remove unused local copies");
        removeUnused.setEnabled(!unused.isEmpty()); removeUnused.setOnClickListener(v -> { storageDialog[0].dismiss(); confirmLocalRemoval("Remove " + unused.size() + " unused local resource copies?", unused); }); addButton(panel, removeUnused);
        Button removeAll = new Button(this); removeAll.setText("Clear all local resource copies");
        removeAll.setEnabled(!all.isEmpty()); removeAll.setOnClickListener(v -> { storageDialog[0].dismiss(); confirmLocalRemoval("Remove all " + all.size() + " local resource copies?", all); }); addButton(panel, removeAll);
        ScrollView scroll = new ScrollView(this); scroll.addView(panel);
        storageDialog[0] = new AlertDialog.Builder(this).setTitle("Storage management").setView(scroll).setPositiveButton("Close", null).show();
    }
    private void confirmLocalRemoval(String question, java.util.List<String> hashes) {
        new AlertDialog.Builder(this).setTitle("Remove local copies?")
            .setMessage(question + " Original files, library entries, profiles and saves will not be removed.")
            .setNegativeButton("Cancel", null).setPositiveButton("Remove", (dialog, which) -> {
                if (busy) return;
                busy = true; showGames("Removing local resource copies…"); cancel.setEnabled(false);
                new Thread(() -> {
                    String problem = null;
                    try (EngineLock lock = EngineLock.acquire(getFilesDir(), 1000)) {
                        File root = new File(getFilesDir(), "launch-content");
                        for (String hash : hashes) LocalResourceStorage.remove(root, hash);
                    } catch (Exception e) { problem = message(e); }
                    final String error = problem;
                    runOnUiThread(() -> {
                        if (isDestroyed()) return;
                        busy = false; refresh(error == null ? "Local copies removed." : "Cannot remove local copies: " + error);
                        if (error != null) new AlertDialog.Builder(this).setTitle("Cannot remove local copies").setMessage(error).setPositiveButton("OK", null).show();
                    });
                }, "local-content-remove").start();
            }).show();
    }

    private void manageFolders() {
        if (busy) return;
        ArrayList<ContentCatalog.Folder> folders = catalog.folderDetails();
        if (folders.isEmpty()) { showGames("No folders are registered."); return; }
        CharSequence[] labels = new CharSequence[folders.size()];
        for (int i = 0; i < folders.size(); i++) {
            ContentCatalog.Folder folder = folders.get(i);
            labels[i] = folder.count + " files" +
                (folder.available ? "" : " · unavailable") + "\n" + folder.uri;
        }
        new AlertDialog.Builder(this).setTitle("Manage Folders").setItems(labels, (dialog, index) -> {
            ContentCatalog.Folder folder = folders.get(index);
            new AlertDialog.Builder(this).setTitle("Folder options")
                .setItems(new String[]{"Rescan", "Reconnect Folder", "Remove Reference"}, (choice, action) -> {
                    if (action == 0) { ArrayList<Uri> one = new ArrayList<>(); one.add(folder.uri); scanFolders(one); }
                    else if (action == 1) {
                        pendingReconnectCategory = folder.category;
                        pendingReconnectUri = folder.uri.toString();
                        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
                        try { startActivityForResult(intent, SELECT_RECONNECT); }
                        catch (Exception e) {
                            pendingReconnectCategory = null; pendingReconnectUri = null;
                            showGames("Cannot reconnect folder: " + message(e));
                        }
                    } else new AlertDialog.Builder(this).setTitle("Remove folder reference?")
                        .setMessage("Remove this folder from the library? Original files will not be deleted. Existing assignments are retained; packs may need their content reconnected.")
                        .setNegativeButton("Cancel", null).setPositiveButton("Remove Reference", (confirm, ignored) -> {
                            catalog.removeFolder(folder.uri); refresh("Folder reference removed. Original files were retained.");
                        }).show();
                }).setNegativeButton("Cancel", null).show();
        }).setNegativeButton("Close", null).show();
    }
    private void addSelectedFolder(Uri tree, String category) {
        ArrayList<ContentCatalog.Folder> unavailable = new ArrayList<>();
        for (ContentCatalog.Folder folder : catalog.folderDetails())
            if (category.equals(folder.category) && !folder.available) unavailable.add(folder);
        if (unavailable.isEmpty()) {
            catalog.addFolder(tree, category);
            ArrayList<Uri> one = new ArrayList<>(); one.add(tree); scanFolders(one);
            return;
        }

        CharSequence[] choices = new CharSequence[unavailable.size() + 1];
        for (int i = 0; i < unavailable.size(); i++)
            choices[i] = "Reconnect " + unavailable.get(i).uri;
        choices[unavailable.size()] = "Add as a separate folder";
        new AlertDialog.Builder(this).setTitle("Unavailable folders found")
            .setMessage("Reconnect one unavailable folder to this selection, or keep it as a separate location. Existing content references will be preserved.")
            .setItems(choices, (dialog, choice) -> {
                try {
                    if (choice == unavailable.size()) catalog.addFolder(tree, category);
                    else catalog.reconnectFolder(unavailable.get(choice).uri, tree, category);
                } catch (Exception e) {
                    showGames("Cannot register folder: " + message(e));
                    return;
                }
                ArrayList<Uri> one = new ArrayList<>(); one.add(tree); scanFolders(one);
            }).setNegativeButton("Cancel", null).show();
    }
    private void showInventory(LinearLayout panel) {
        Button rescanAll = new Button(this); rescanAll.setText("Rescan All");
        rescanAll.setEnabled(!busy); rescanAll.setOnClickListener(v -> scanFolders(catalog.folders())); addButton(panel, rescanAll);
        Button folders = new Button(this); folders.setText("Manage Folders");
        folders.setEnabled(!busy); folders.setOnClickListener(v -> manageFolders()); addButton(panel, folders);
        Button excluded = new Button(this); excluded.setText("Restore Excluded Content");
        excluded.setEnabled(!busy); excluded.setOnClickListener(v -> showExcludedContent()); addButton(panel, excluded);
        Button bulk = new Button(this); bulk.setText("Select Inventory Entries");
        bulk.setEnabled(!busy); addButton(panel, bulk);
        Button repair = new Button(this); repair.setText("Repair Inventory");
        repair.setEnabled(!busy); repair.setOnClickListener(v -> scanFolders(catalog.folders())); addButton(panel, repair);
        Button removeMissing = new Button(this); removeMissing.setText("Remove Missing References");
        removeMissing.setEnabled(!busy); removeMissing.setOnClickListener(v ->
            new AlertDialog.Builder(this).setTitle("Remove missing references?")
                .setMessage("Only unavailable catalogue references will be removed. Original files will never be deleted. Packs that reference them may need content reconnected.")
                .setNegativeButton("Cancel", null).setPositiveButton("Remove", (d, w) -> {
                    int removed = catalog.removeMissingReferences();
                    refresh("Removed " + removed + " missing reference(s). Original files were retained.");
                }).show());
        addButton(panel, removeMissing);

        ArrayList<ContentCatalog.Entry> entries = new ArrayList<>();
        entries.addAll(catalog.entries(ContentCatalog.GAMES));
        entries.addAll(catalog.entries(ContentCatalog.MODS));
        entries.addAll(catalog.entries(ContentCatalog.UNCLASSIFIED));
        entries.sort((a, b) -> Boolean.compare(b.available, a.available));
        ArrayList<ManagedGames.Game> localGames = ManagedGames.list(library());
        ArrayList<ManagedGames.Game> localMods = ManagedGames.listMods(modLibrary());
        EditText inventorySearch = new EditText(this); inventorySearch.setSingleLine(true); inventorySearch.setHint("Search inventory filenames");
        panel.addView(inventorySearch);
        android.widget.Spinner inventoryFilter = new android.widget.Spinner(this);
        inventoryFilter.setAdapter(new android.widget.ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item,
            new String[]{"All", "Games", "Mods", "Unclassified", "Unavailable", "Excluded"}));
        panel.addView(inventoryFilter);
        bulk.setOnClickListener(v -> selectInventoryEntries(inventoryFilter.getSelectedItemPosition(),
            inventorySearch.getText().toString().toLowerCase(java.util.Locale.ROOT)));
        LinearLayout inventoryRows = new LinearLayout(this); inventoryRows.setOrientation(LinearLayout.VERTICAL); panel.addView(inventoryRows);
        Runnable renderInventory = () -> {
        inventoryRows.removeAllViews();
        int filter = inventoryFilter.getSelectedItemPosition();
        String query = inventorySearch.getText().toString().toLowerCase(java.util.Locale.ROOT);
        java.util.HashSet<String> shown = new java.util.HashSet<>();
        for (ContentCatalog.Entry entry : entries) {
            boolean hidden = catalog.isExcluded(entry.category, entry.id);
            String assigned = catalog.classification(entry.id, entry.category);
            if (!inventoryMatches(assigned, entry.name, entry.available, hidden, filter, query)) continue;
            String key = entry.fingerprint == null ? entry.id : entry.fingerprint;
            if (!shown.add(assigned + ":" + key)) continue;
            String state = entry.available ? "Available" : "Unavailable — missing or permission revoked";
            TextView row = label(classificationLabel(assigned) + " · " +
                entry.name + "\n" + state + (hidden ? " · excluded" : "") + " · " + catalog.locations(entry.category, entry.id).size() + " location(s)", 13);
            row.setPadding(dp(8), dp(8), dp(8), dp(8));
            row.setOnClickListener(v -> { if (hidden) restoreEntry(entry.category, entry.id); else manageEntry(entry); });
            inventoryRows.addView(row);
        }
        for (String category : new String[]{ContentCatalog.GAMES, ContentCatalog.MODS}) {
            ArrayList<ManagedGames.Game> local = ContentCatalog.GAMES.equals(category) ? localGames : localMods;
            for (ManagedGames.Game item : local) {
                boolean hidden = catalog.isExcluded(category, item.hash);
                String assigned = catalog.classification(item.hash, category);
                if (!inventoryMatches(assigned, item.wad.getName(), item.available, hidden, filter, query)) continue;
                if (!shown.add(assigned + ":" + item.hash)) continue;
                TextView row = label(classificationLabel(assigned) + " · " + item.wad.getName() + "\nLocal content" + (hidden ? " · excluded" : ""), 13);
                row.setPadding(dp(8), dp(8), dp(8), dp(8));
                row.setOnClickListener(v -> { if (hidden) restoreEntry(category, item.hash); else manageLocalEntry(category, item.hash); });
                inventoryRows.addView(row);
            }
        }
        };
        inventoryFilter.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            public void onItemSelected(android.widget.AdapterView<?> parent, android.view.View view, int position, long id) { renderInventory.run(); }
            public void onNothingSelected(android.widget.AdapterView<?> parent) { }
        });
        inventorySearch.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            public void onTextChanged(CharSequence s, int start, int before, int count) { renderInventory.run(); }
            public void afterTextChanged(android.text.Editable s) { }
        });
        renderInventory.run();
    }

    private static boolean inventoryMatches(String category, String name, boolean available, boolean excluded, int filter, String query) {
        if (!name.toLowerCase(java.util.Locale.ROOT).contains(query)) return false;
        if (filter == 5) return excluded;
        if (excluded) return false;
        if (filter == 1) return ContentCatalog.GAMES.equals(category);
        if (filter == 2) return ContentCatalog.MODS.equals(category);
        if (filter == 3) return ContentCatalog.UNCLASSIFIED.equals(category);
        return filter != 4 || !available;
    }

    private static String classificationLabel(String category) {
        return ContentCatalog.GAMES.equals(category) ? "Game" : ContentCatalog.MODS.equals(category) ? "Mod" : "Unclassified";
    }
    private void chooseClassification(java.util.List<String> ids) {
        new AlertDialog.Builder(this).setTitle("Classify content")
            .setItems(new String[]{"Game", "Mod", "Unclassified"}, (d, which) -> {
                catalog.classify(ids, new String[]{ContentCatalog.GAMES, ContentCatalog.MODS, ContentCatalog.UNCLASSIFIED}[which]);
                refresh("Classification updated.");
            }).setNegativeButton("Cancel", null).show();
    }
    private void manageLocalEntry(String category, String id) {
        new AlertDialog.Builder(this).setTitle("Content options")
            .setItems(new String[]{"Change classification", "Delete from Inventory"}, (d, action) -> {
                if (action == 0) chooseClassification(java.util.Collections.singletonList(id));
                else confirmExclusion(category, id);
            }).setNegativeButton("Cancel", null).show();
    }

    private void restoreEntry(String category, String id) {
        catalog.setExcluded(category, id, false);
        refresh("Entry restored.");
    }

    private void manageEntry(ContentCatalog.Entry entry) {
        String[] actions = {"View content locations", "Locate Missing File", "Delete from Inventory", "Change classification"};
        new AlertDialog.Builder(this).setTitle(entry.name).setItems(actions, (dialog, action) -> {
            if (action == 0) {
                ArrayList<String> locations = catalog.locations(entry.category, entry.id);
                new AlertDialog.Builder(this).setTitle("Content locations")
                    .setMessage(locations.isEmpty() ? "No references remain." : android.text.TextUtils.join("\n", locations))
                    .setPositiveButton("Close", null).show();
            } else if (action == 1) {
                pendingLocateCategory = entry.category;
                pendingLocateId = entry.id;
                Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("*/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
                try { startActivityForResult(intent, SELECT_LOCATE); }
                catch (Exception e) { pendingLocateCategory = null; pendingLocateId = null; showGames("Cannot locate file: " + message(e)); }
            } else if (action == 2) {
                confirmExclusion(entry.category, entry.id);
            } else chooseClassification(java.util.Collections.singletonList(entry.id));
        }).setNegativeButton("Cancel", null).show();
    }

    private void confirmExclusion(String category, String id) {
        int packReferences = GamePackLibrary.referenceCount(getPreferences(MODE_PRIVATE).getAll(), id, ContentCatalog.GAMES.equals(category));
        new AlertDialog.Builder(this).setTitle("Delete from Inventory?")
            .setMessage("Hide this entry from the inventory? The original file and its references will be retained. You can restore it later." +
                (packReferences > 0 ? " " + packReferences + " Game Pack(s) reference this content and remain available." : ""))
            .setNegativeButton("Cancel", null).setPositiveButton("Delete", (d, w) -> {
                catalog.setExcluded(category, id, true);
                refresh("Entry excluded. Original files and references were retained.");
            }).show();
    }

    private void showExcludedContent() {
        ArrayList<ContentCatalog.Entry> excluded = new ArrayList<>();
        for (String category : new String[]{ContentCatalog.GAMES, ContentCatalog.MODS, ContentCatalog.UNCLASSIFIED})
            for (ContentCatalog.Entry entry : catalog.entries(category))
                if (catalog.isExcluded(category, entry.id)) excluded.add(entry);
        ArrayList<String> categories = new ArrayList<>(), ids = new ArrayList<>();
        ArrayList<CharSequence> labels = new ArrayList<>();
        for (ContentCatalog.Entry entry : excluded) {
            categories.add(entry.category); ids.add(entry.id);
            labels.add(classificationLabel(catalog.classification(entry.id, entry.category)) + " · " + entry.name);
        }
        for (String category : new String[]{ContentCatalog.GAMES, ContentCatalog.MODS}) {
            ArrayList<ManagedGames.Game> local = ContentCatalog.GAMES.equals(category) ? ManagedGames.list(library()) : ManagedGames.listMods(modLibrary());
            for (ManagedGames.Game item : local) if (catalog.isExcluded(category, item.hash)) {
                categories.add(category); ids.add(item.hash);
                labels.add((ContentCatalog.GAMES.equals(category) ? "Game · " : "Mod · ") + item.wad.getName() + " · local");
            }
        }
        if (labels.isEmpty()) { showGames("No excluded content."); return; }
        new AlertDialog.Builder(this).setTitle("Restore Excluded Content")
            .setItems(labels.toArray(new CharSequence[0]), (dialog, which) -> {
                catalog.setExcluded(categories.get(which), ids.get(which), false);
                refresh("Entry restored.");
            }).setNegativeButton("Close", null).show();
    }

    private void selectInventoryEntries(int filter, String query) {
        ArrayList<String> categories = new ArrayList<>(), ids = new ArrayList<>();
        ArrayList<CharSequence> labels = new ArrayList<>();
        for (String category : new String[]{ContentCatalog.GAMES, ContentCatalog.MODS, ContentCatalog.UNCLASSIFIED}) {
            for (ContentCatalog.Entry entry : catalog.entries(category)) {
                String assigned = catalog.classification(entry.id, category);
                if (!inventoryMatches(assigned, entry.name, entry.available, catalog.isExcluded(category, entry.id), filter, query)) continue;
                categories.add(category); ids.add(entry.id);
                labels.add(classificationLabel(assigned) + " · " + entry.name +
                    (catalog.isExcluded(category, entry.id) ? " · excluded" : ""));
            }
            if (ContentCatalog.UNCLASSIFIED.equals(category)) continue;
            ArrayList<ManagedGames.Game> local = ContentCatalog.GAMES.equals(category) ? ManagedGames.list(library()) : ManagedGames.listMods(modLibrary());
            for (ManagedGames.Game item : local) {
                if (!inventoryMatches(catalog.classification(item.hash, category), item.wad.getName(), item.available, catalog.isExcluded(category, item.hash), filter, query)) continue;
                categories.add(category); ids.add(item.hash);
                labels.add((ContentCatalog.GAMES.equals(category) ? "Game · " : "Mod · ") + item.wad.getName() + " · local" +
                    (catalog.isExcluded(category, item.hash) ? " · excluded" : ""));
            }
        }
        if (labels.isEmpty()) { showGames("No inventory entries."); return; }
        boolean[] selected = new boolean[labels.size()];
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle("Select inventory entries")
            .setMultiChoiceItems(labels.toArray(new CharSequence[0]), selected, (d, index, checked) -> selected[index] = checked)
            .setNeutralButton("Select all", null)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Actions", (d, ignored) -> {
                ArrayList<String> chosenCategories = new ArrayList<>(), chosenIds = new ArrayList<>();
                for (int i = 0; i < selected.length; i++) if (selected[i]) {
                    chosenCategories.add(categories.get(i)); chosenIds.add(ids.get(i));
                }
                if (chosenIds.isEmpty()) { showGames("No inventory entries selected."); return; }
                new AlertDialog.Builder(this).setTitle("Selected entries")
                    .setItems(new String[]{"Delete from Inventory", "Restore excluded content", "Change classification"}, (choice, action) -> {
                        if (action == 1) {
                            catalog.setExcludedBulk(chosenCategories, chosenIds, false);
                            refresh("Selected entries restored.");
                        } else if (action == 2) chooseClassification(chosenIds);
                        else new AlertDialog.Builder(this).setTitle("Delete selected entries?")
                            .setMessage("Hide " + chosenIds.size() + " selected entries? Original files, game packs and references are retained.")
                            .setNegativeButton("Cancel", null).setPositiveButton("Delete", (confirm, which) -> {
                                catalog.setExcludedBulk(chosenCategories, chosenIds, true);
                                refresh("Selected entries excluded.");
                            }).show();
                    }).setNegativeButton("Cancel", null).show();
            }).create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
            boolean selectAll = false;
            for (boolean value : selected) if (!value) { selectAll = true; break; }
            for (int i = 0; i < selected.length; i++) {
                selected[i] = selectAll;
                dialog.getListView().setItemChecked(i, selectAll);
            }
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setText(selectAll ? "Clear selection" : "Select all");
        }));
        dialog.show();
    }

    private void scanFolders(ArrayList<Uri> folders) {
        if (busy) return;
        final android.os.CancellationSignal cancellation = new android.os.CancellationSignal();
        scanCancel = cancellation; cancelImport.set(false); busy = true;
        showGames("Reconciling inventory…");
        new Thread(() -> {
            ArrayList<String> errors = new ArrayList<>();
            int scannedFolders = 0, added = 0, updated = 0, relocated = 0, duplicates = 0, missing = 0, inaccessible = 0;
            for (Uri tree : folders) {
                if (cancellation.isCanceled()) break;
                try {
                    ContentCatalog.ScanStats stats = catalog.scan(tree, cancellation, (dirs, files) -> runOnUiThread(() -> {
                    if (!isDestroyed()) status.setText("Scanning: " + dirs + " folders, " + files + " files");
                    }));
                    scannedFolders++; added += stats.added; updated += stats.updated; relocated += stats.relocated;
                    duplicates += stats.duplicates; missing += stats.missing;
                } catch (Exception e) { errors.add(tree + ": " + message(e)); inaccessible++; }
            }
            int accessibleIndividuals = 0;
            if (!cancellation.isCanceled()) try {
                ContentCatalog.Revalidation revalidation = catalog.revalidateIndividuals(cancellation);
                accessibleIndividuals = revalidation.available; inaccessible += revalidation.inaccessible;
            } catch (Exception e) { errors.add(message(e)); }
            String result = cancellation.isCanceled() ? "Scan cancelled; changes from completed folders were retained." :
                "Inventory scan — new " + added + ", updated " + updated + ", relocated " + relocated +
                ", duplicates " + duplicates + ", missing " + missing + ", inaccessible " + inaccessible +
                " (" + accessibleIndividuals + " individual documents available)." +
                (errors.isEmpty() ? "" : "\n" + android.text.TextUtils.join("\n", errors));
            runOnUiThread(() -> { if (!isDestroyed()) { busy = false; scanCancel = null; refresh(result); } });
        }, "catalog-scan").start();
    }
    private static final class Source {
        final Uri uri; final String name; final long size, modified;
        Source(Uri uri, String name, long size) { this(uri, name, size, -1); }
        Source(Uri uri, String name, long size, long modified) {
            this.uri = uri; this.name = name; this.size = size; this.modified = modified;
        }
    }
    private Source querySource(Uri uri) throws IOException {
        String[] projection = {OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE};
        try (Cursor c = getContentResolver().query(uri, projection, null, null, null)) {
            if (c == null || !c.moveToFirst()) throw new IOException("Cannot read selected document metadata");
            long modified = -1;
            try (Cursor document = getContentResolver().query(uri,
                new String[]{DocumentsContract.Document.COLUMN_LAST_MODIFIED}, null, null, null)) {
                if (document != null && document.moveToFirst() && !document.isNull(0))
                    modified = document.getLong(0);
            } catch (IllegalArgumentException ignored) {
                // Providers without document metadata are hashed without cache reuse.
            }
            return new Source(uri, c.getString(0), c.isNull(1) ? -1 : c.getLong(1), modified);
        }
    }
    private ArrayList<Source> folderSources(Uri tree) throws IOException {
        ArrayList<Source> result = new ArrayList<>();
        Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree));
        String[] columns = {DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_SIZE, DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED};
        try (Cursor c = getContentResolver().query(children, columns, null, null, null)) {
            if (c == null) throw new IOException("Cannot read selected folder");
            while (c.moveToNext()) {
                String id = c.getString(0), name = c.getString(1), type = c.getString(3);
                if (id != null && name != null && ManagedGames.supportedName(name) &&
                    !DocumentsContract.Document.MIME_TYPE_DIR.equals(type))
                    result.add(new Source(DocumentsContract.buildDocumentUriUsingTree(tree, id), name,
                        c.isNull(2) ? -1 : c.getLong(2), c.isNull(4) ? -1 : c.getLong(4)));
            }
        }
        return result;
    }
    private void importSources(Uri tree, ArrayList<Uri> selected, boolean mods) {
        cancelImport.set(false); busy = true; showGames("Reading selected documents…");
        new Thread(() -> {
            int imported = 0; ArrayList<String> errors = new ArrayList<>();
            try {
                ArrayList<Source> sources = new ArrayList<>();
                if (tree != null) sources.addAll(folderSources(tree));
                else for (Uri uri : selected) {
                    try { sources.add(querySource(uri)); } catch (Exception e) { errors.add(message(e)); }
                }
                if (sources.isEmpty()) errors.add("No WAD or PK3 game files found");
                for (Source source : sources) {
                    if (cancelImport.get()) { errors.add("Import cancelled"); break; }
                    try (InputStream in = getContentResolver().openInputStream(source.uri)) {
                        if (in == null) throw new IOException("Cannot open document");
                        final long[] last = {0};
                        ManagedGames.Progress progress = bytes -> {
                            if (cancelImport.get()) throw new InterruptedIOException("Import cancelled");
                            if (bytes - last[0] >= 1024 * 1024) {
                                last[0] = bytes;
                                runOnUiThread(() -> { if (!isDestroyed()) status.setText("Importing " + source.name + ": " + (bytes / 1048576) + " MB"); });
                            }
                        };
                        ManagedGames.Game game = mods ? ManagedGames.importMod(modLibrary(), source.name, in, source.size, progress)
                            : ManagedGames.importGame(library(), source.name, in, source.size, progress);
                        Log.i(TAG, "Imported " + game.wad.getName() + ", " + game.info.size + " bytes, preliminary identification " + game.info.name + ", SHA-256 " + game.hash);
                        imported++;
                    } catch (Exception e) { errors.add(source.name + ": " + message(e)); }
                    if (cancelImport.get()) break;
                }
            } catch (Exception e) { errors.add(message(e)); }
            final String result = "Imported or verified " + imported + (mods ? " mod(s)." : " game(s).") +
                (errors.isEmpty() ? "" : "\n" + android.text.TextUtils.join("\n", errors));
            runOnUiThread(() -> { if (!isDestroyed()) { busy = false; refresh(result); } });
        }, "iwad-import").start();
    }
    private SeekBar settingSlider(LinearLayout panel, String label, int min, int max, int value) { return settingSlider(panel, label, min, max, value, "%"); }
    private SeekBar settingSlider(LinearLayout panel, String label, int min, int max, int value, String suffix) {
        TextView title = new TextView(this); panel.addView(title);
        SeekBar slider = new SeekBar(this); slider.setMax(max - min); slider.setProgress(Math.max(0, Math.min(max - min, value - min)));
        slider.setTag(title);
        title.setText(label + ": " + (slider.getProgress() + min) + suffix);
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) { title.setText(label + ": " + (progress + min) + suffix); }
            public void onStartTrackingTouch(SeekBar bar) { }
            public void onStopTrackingTouch(SeekBar bar) { }
        });
        panel.addView(slider); return slider;
    }
    private void showTouchSettings() {
        showTouchSettings(getPreferences(MODE_PRIVATE));
    }
    private void showTouchSettings(android.content.SharedPreferences prefs) {
        LinearLayout panel = new LinearLayout(this); panel.setOrientation(LinearLayout.VERTICAL);
        int pad = (int)(16 * getResources().getDisplayMetrics().density); panel.setPadding(pad, 0, pad, 0);
        SeekBar opacity = settingSlider(panel, "Opacity", 5, 100, prefs.getInt("touch.opacity", 35));
        SeekBar size = settingSlider(panel, "Control size", 50, 200, prefs.getInt("touch.size", 100));
        SeekBar sensitivity = settingSlider(panel, "Aim sensitivity", 5, 400, prefs.getInt("touch.sensitivity", 100));
        SeekBar aimVertical = settingSlider(panel, "Vertical aim relative to horizontal", 5, 400, prefs.getInt("touch.aim_vertical", 100));
        android.widget.CheckBox verticalAim = new android.widget.CheckBox(this); verticalAim.setText("Enable vertical aiming");
        verticalAim.setChecked(prefs.getBoolean("touch.vertical_aim_enabled", true)); panel.addView(verticalAim);
        SeekBar aimStart = settingSlider(panel, "Swipe area starts from left", 0, 100, prefs.getInt("touch.aim_start", 45));
        android.widget.CheckBox invertVertical = new android.widget.CheckBox(this); invertVertical.setText("Invert vertical swipe");
        invertVertical.setChecked(prefs.getBoolean("touch.invert_vertical", false)); panel.addView(invertVertical);
        android.widget.CheckBox floating = new android.widget.CheckBox(this); floating.setText("Floating movement stick");
        floating.setChecked(prefs.getBoolean("touch.floating", false)); panel.addView(floating);
        android.widget.CheckBox debugInput = new android.widget.CheckBox(this); debugInput.setText("Debug input trace (logcat)");
        debugInput.setChecked(prefs.getBoolean("touch.debug", false)); panel.addView(debugInput);
        SeekBar turnSpeed = settingSlider(panel, "Turn speed", 5, 400, prefs.getInt("touch.turn_speed", 100));
        SeekBar moveSpeed = settingSlider(panel, "Movement sensitivity", 5, 400, prefs.getInt("touch.move_sensitivity", 100));
        SeekBar runOn = settingSlider(panel, "Run starts", 1, 100, prefs.getInt("touch.run_on", 80));
        SeekBar runOff = settingSlider(panel, "Run stops", 0, 100, prefs.getInt("touch.run_off", 72));
        SeekBar deadzone = settingSlider(panel, "Stick deadzone", 0, 85, prefs.getInt("touch.deadzone", 15));
        TextView schemeTitle = new TextView(this); schemeTitle.setText("Aiming mode"); panel.addView(schemeTitle);
        Spinner scheme = new Spinner(this); scheme.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"Dual analogue", "Swipe to aim"}));
        scheme.setSelection(prefs.getInt("touch.aim_scheme", prefs.getBoolean("touch.configured",false) || prefs.getBoolean("layout.configured",false) ? 1 : 0)); panel.addView(scheme);
        android.widget.CheckBox swapStrafeAim = new android.widget.CheckBox(this); swapStrafeAim.setText("Swap Strafe and Aim");
        swapStrafeAim.setChecked(prefs.getBoolean("touch.swap_strafe_aim", false)); panel.addView(swapStrafeAim);
        TextView modeTitle = new TextView(this); modeTitle.setText("Movement mode"); panel.addView(modeTitle);
        Spinner mode = new Spinner(this);
        mode.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item,
            new String[]{"Classic: move and turn", "Modern: move and strafe"}));
        mode.setSelection(Math.max(0, Math.min(1, prefs.getInt("touch.mode", 0)))); panel.addView(mode);
        TextView skinTitle = new TextView(this); skinTitle.setText("Overlay skin"); panel.addView(skinTitle);
        Spinner skin = new Spinner(this);
        skin.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item,
            new String[]{"Classic", "Tabler Outline"}));
        skin.setSelection(Math.max(0, Math.min(1, prefs.getInt("touch.skin", prefs.getBoolean("touch.configured", false) ? 0 : 1)))); panel.addView(skin);
        TextView title = new TextView(this); title.setText("Overlay visibility"); panel.addView(title);
        Spinner visibility = new Spinner(this);
        visibility.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item,
            new String[]{"Automatic with controller", "Always visible", "Disable gameplay touch", "Hidden buttons, swipe aim enabled"}));
        visibility.setSelection(Math.max(0, Math.min(3, prefs.getInt("touch.visibility", 0)))); panel.addView(visibility);
        ScrollView scroll = new ScrollView(this); scroll.addView(panel);
        new AlertDialog.Builder(this).setTitle("Touch controls").setView(scroll)
            .setPositiveButton("Save", (dialog, which) -> prefs.edit().putBoolean("touch.configured", true)
                .putInt("touch.opacity", opacity.getProgress() + 5).putInt("touch.size", size.getProgress() + 50)
                .putInt("touch.sensitivity", sensitivity.getProgress() + 5)
                .putInt("touch.aim_vertical", aimVertical.getProgress() + 5).putBoolean("touch.vertical_aim_enabled", verticalAim.isChecked()).putBoolean("touch.invert_vertical", invertVertical.isChecked())
                .putInt("touch.aim_start", aimStart.getProgress())
                .putBoolean("touch.floating", floating.isChecked()).putBoolean("touch.debug", debugInput.isChecked())
                .putInt("touch.turn_speed", turnSpeed.getProgress() + 5).putInt("touch.deadzone", deadzone.getProgress())
                .putInt("touch.move_sensitivity", moveSpeed.getProgress() + 5).putInt("touch.run_on", runOn.getProgress() + 1)
                .putInt("touch.run_off", Math.min(runOff.getProgress(), runOn.getProgress() + 1))
                .putInt("touch.mode", mode.getSelectedItemPosition()).putInt("touch.aim_scheme",scheme.getSelectedItemPosition())
                .putBoolean("touch.swap_strafe_aim", swapStrafeAim.isChecked())
                .putInt("touch.skin", skin.getSelectedItemPosition())
                .putInt("touch.visibility", visibility.getSelectedItemPosition()).apply())
            .setNeutralButton("Restore defaults", (dialog, which) -> prefs.edit().putBoolean("touch.configured", true)
                .putInt("touch.opacity", 35).putInt("touch.size", 100).putInt("touch.sensitivity", 100)
                .putInt("touch.aim_vertical", 100).putBoolean("touch.vertical_aim_enabled", true).putBoolean("touch.invert_vertical", false).putBoolean("touch.floating", false).putBoolean("touch.debug", false)
                .putInt("touch.aim_start", 45)
                .putInt("touch.turn_speed", 100).putInt("touch.deadzone", 15).putInt("touch.mode", 0).putInt("touch.aim_scheme",0)
                .putBoolean("touch.swap_strafe_aim", false)
                .putInt("touch.move_sensitivity", 100).putInt("touch.run_on", 80).putInt("touch.run_off", 72)
                .putInt("touch.skin", 1)
                .putInt("touch.visibility", 0).apply())
            .setNegativeButton("Cancel", null).show();
    }
    private TouchLayout loadTouchLayout() {
        return loadTouchLayout(getPreferences(MODE_PRIVATE));
    }
    private TouchLayout loadTouchLayout(android.content.SharedPreferences prefs) {
        TouchLayout layout = new TouchLayout();
        for (int i = 0; i < TouchLayout.NAMES.length; i++) {
            layout.x[i] = TouchLayout.clamp(prefs.getInt("layout." + TouchLayout.NAMES[i] + ".x", layout.x[i]));
            layout.y[i] = TouchLayout.clamp(prefs.getInt("layout." + TouchLayout.NAMES[i] + ".y", layout.y[i]));
            layout.scale[i] = Math.max(50, Math.min(200, prefs.getInt("layout." + TouchLayout.NAMES[i] + ".scale", 100)));
            layout.opacity[i] = Math.max(5, Math.min(100, prefs.getInt("layout." + TouchLayout.NAMES[i] + ".opacity", 100)));
            layout.enabled[i] = prefs.getBoolean("layout." + TouchLayout.NAMES[i] + ".enabled", true);
        }
        return layout;
    }
    private void saveTouchLayout(android.content.SharedPreferences.Editor edit, TouchLayout layout) {
        edit.putBoolean("layout.configured", true);
        for (int i = 0; i < TouchLayout.NAMES.length; i++) {
            edit.putInt("layout." + TouchLayout.NAMES[i] + ".x", TouchLayout.clamp(layout.x[i]));
            edit.putInt("layout." + TouchLayout.NAMES[i] + ".y", TouchLayout.clamp(layout.y[i]));
            edit.putInt("layout." + TouchLayout.NAMES[i] + ".scale", Math.max(50, Math.min(200, layout.scale[i])));
            edit.putInt("layout." + TouchLayout.NAMES[i] + ".opacity", Math.max(5, Math.min(100, layout.opacity[i])));
            edit.putBoolean("layout." + TouchLayout.NAMES[i] + ".enabled", layout.enabled[i]);
        }
    }
    private TouchLayout loadMenuLayout(android.content.SharedPreferences prefs) {
        return MenuLayoutStorage.read(prefs.getAll());
    }
    private void saveMenuLayout(android.content.SharedPreferences.Editor edit, TouchLayout layout) {
        for (java.util.Map.Entry<String,Object> item : MenuLayoutStorage.write(layout).entrySet()) {
            if (item.getValue() instanceof Boolean) edit.putBoolean(item.getKey(), (Boolean)item.getValue());
            else edit.putInt(item.getKey(), (Integer)item.getValue());
        }
    }
    private void showTouchLayout() {
        showTouchLayout(getPreferences(MODE_PRIVATE));
    }
    private void showTouchLayout(android.content.SharedPreferences prefs) {
        TouchLayout[] layouts = {loadTouchLayout(prefs), loadMenuLayout(prefs)};
        layouts[0].globalOpacity = prefs.getInt("touch.opacity",35);
        int[] context = {0};
        TouchLayoutView preview = new TouchLayoutView(this, layouts[0]);
        android.content.SharedPreferences skinPrefs = prefs;
        preview.setSkin(skinPrefs.getInt("touch.skin", skinPrefs.getBoolean("touch.configured", false) ? 0 : 1));
        LinearLayout panel = new LinearLayout(this); panel.setOrientation(LinearLayout.VERTICAL);
        Spinner selector = new Spinner(this);
        selector.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, new String[]{"Gameplay Controls","Menu Controls"}));
        panel.addView(selector); panel.addView(preview);
        TextView selected = new TextView(this); selected.setText("Tap a control to adjust it"); panel.addView(selected);
        SeekBar global = settingSlider(panel, "Global opacity", 5, 100, prefs.getInt("touch.opacity", 35));
        SeekBar scale = settingSlider(panel, "Selected size", 50, 200, 100);
        SeekBar opacity = settingSlider(panel, "Selected opacity", 5, 100, 100);
        android.widget.CheckBox enabled = new android.widget.CheckBox(this); enabled.setText("Selected control enabled");
        enabled.setEnabled(false); panel.addView(enabled);
        TextView catalogueLabel = new TextView(this); catalogueLabel.setText("Control catalogue"); panel.addView(catalogueLabel);
        Spinner catalogue = new Spinner(this);
        catalogue.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, TouchLayout.LABELS));
        panel.addView(catalogue);
        preview.setPreviewOpacity(global.getProgress() + 5);
        preview.setPreviewSize(prefs.getInt("touch.size", 100));
        selector.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            public void onItemSelected(android.widget.AdapterView<?> parent, android.view.View view, int index, long id) {
                layouts[context[0]].globalOpacity=global.getProgress()+5; context[0]=index;
                preview.setLayout(layouts[index]); preview.setPreviewSize(index==0 ? prefs.getInt("touch.size",100) : 100);
                global.setProgress(layouts[index].globalOpacity-5); preview.setPreviewOpacity(layouts[index].globalOpacity);
                catalogue.setAdapter(new ArrayAdapter<>(LauncherActivity.this, android.R.layout.simple_spinner_dropdown_item, layouts[index].labels()));
                selected.setText("Tap a control to adjust it"); enabled.setEnabled(false);
            }
            public void onNothingSelected(android.widget.AdapterView<?> parent) { }
        });
        preview.setSelectionListener(index -> { selected.setText(layouts[context[0]].labels()[index]); scale.setProgress(layouts[context[0]].scale[index] - 50); opacity.setProgress(layouts[context[0]].opacity[index] - 5); enabled.setEnabled(true); enabled.setChecked(layouts[context[0]].enabled[index]); if (catalogue.getSelectedItemPosition() != index) catalogue.setSelection(index); });
        catalogue.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            public void onItemSelected(android.widget.AdapterView<?> parent, android.view.View view, int index, long id) { if (preview.selected() != index) preview.select(index); }
            public void onNothingSelected(android.widget.AdapterView<?> parent) { }
        });
        enabled.setOnClickListener(v -> { int i = preview.selected(); if (i >= 0) { layouts[context[0]].enabled[i] = enabled.isChecked(); preview.invalidate(); } });
        scale.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar b, int p, boolean user) { ((TextView)b.getTag()).setText("Selected size: " + (p + 50) + "%"); if (user && preview.selected() >= 0) { layouts[context[0]].scale[preview.selected()] = p + 50; preview.invalidate(); } }
            public void onStartTrackingTouch(SeekBar b) { } public void onStopTrackingTouch(SeekBar b) { }
        });
        opacity.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar b, int p, boolean user) { ((TextView)b.getTag()).setText("Selected opacity: " + (p + 5) + "%"); if (user && preview.selected() >= 0) { layouts[context[0]].opacity[preview.selected()] = p + 5; preview.invalidate(); } }
            public void onStartTrackingTouch(SeekBar b) { } public void onStopTrackingTouch(SeekBar b) { }
        });
        global.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar b, int p, boolean user) { ((TextView)b.getTag()).setText("Global opacity: " + (p + 5) + "%"); preview.setPreviewOpacity(p + 5); }
            public void onStartTrackingTouch(SeekBar b) { } public void onStopTrackingTouch(SeekBar b) { }
        });
        Button resetSelected = new Button(this); resetSelected.setText("Reset selected control");
        resetSelected.setOnClickListener(v -> { int i = preview.selected(); if (i >= 0) { layouts[context[0]].reset(i); enabled.setChecked(true); scale.setProgress(50); opacity.setProgress(95); preview.invalidate(); } });
        panel.addView(resetSelected);
        Button resetAll = new Button(this); resetAll.setText("Reset all controls");
        resetAll.setOnClickListener(v -> {
            layouts[context[0]].resetAll();
            global.setProgress(30); scale.setProgress(50); opacity.setProgress(95); enabled.setChecked(true); preview.invalidate();
        });
        panel.addView(resetAll);
        ScrollView scroll = new ScrollView(this); scroll.addView(panel);
        new AlertDialog.Builder(this).setTitle("Drag controls to reposition")
            .setView(scroll).setPositiveButton("Save", (dialog, which) -> { layouts[context[0]].globalOpacity=global.getProgress()+5; android.content.SharedPreferences.Editor edit=prefs.edit().putBoolean("touch.configured", true).putInt("touch.skin", skinPrefs.getInt("touch.skin", skinPrefs.getBoolean("touch.configured", false) ? 0 : 1)).putInt("touch.opacity", layouts[0].globalOpacity); saveTouchLayout(edit,layouts[0]); saveMenuLayout(edit,layouts[1]); edit.apply(); })
            .setNegativeButton("Cancel", null).show();
    }
    private String[] touchArguments(ManagedGames.Game game) {
        android.content.SharedPreferences prefs = getSharedPreferences(assignedControllerProfileName(game, "gameplay"), MODE_PRIVATE);
        android.content.SharedPreferences menuPrefs = getSharedPreferences(assignedControllerProfileName(game, "menu"), MODE_PRIVATE);
        android.content.SharedPreferences physicalPrefs = getSharedPreferences(assignedControllerProfileName(game, "physical"), MODE_PRIVATE);
        ArrayList<String> args = new ArrayList<>();
        java.util.Collections.addAll(args,
            TouchOptions.arguments(prefs.getInt("touch.opacity", 35), prefs.getInt("touch.size", 100),
                prefs.getInt("touch.sensitivity", 100), prefs.getInt("touch.visibility", 0),
                prefs.getInt("touch.mode", 0), prefs.getInt("touch.turn_speed", 100), prefs.getInt("touch.deadzone", 15),
                prefs.getInt("touch.move_sensitivity", 100), prefs.getInt("touch.run_on", 80), prefs.getInt("touch.run_off", 72),
                prefs.getBoolean("touch.floating", false), prefs.getBoolean("touch.vertical_aim_enabled", true) ? prefs.getInt("touch.aim_vertical", 100) : 0, prefs.getBoolean("touch.invert_vertical", false),
                prefs.getInt("touch.aim_start", 45), prefs.getBoolean("touch.swap_strafe_aim", false)));
        java.util.Collections.addAll(args, loadTouchLayout(prefs).arguments());
        java.util.Collections.addAll(args, loadMenuLayout(menuPrefs).menuArguments());
        java.util.Collections.addAll(args, PhysicalBindings.read(physicalPrefs.getAll()).arguments());
        args.add("+touch_aim_scheme"); args.add(Integer.toString(Math.max(0,Math.min(1,prefs.getInt("touch.aim_scheme",prefs.getBoolean("touch.configured",false) || prefs.getBoolean("layout.configured",false) ? 1 : 0)))));
        args.add("+touch_skin"); args.add(Integer.toString(Math.max(0, Math.min(1, prefs.getInt("touch.skin", prefs.getBoolean("touch.configured", false) ? 0 : 1)))));
        args.add("+touch_debug"); args.add(prefs.getBoolean("touch.debug", false) ? "true" : "false");
        return args.toArray(new String[0]);
    }
    private static String gameId(ManagedGames.Game game) { return game.hash; }
    private void selectGame(ManagedGames.Game game) {
        selectedPackId = null; selectedId = gameId(game); getPreferences(MODE_PRIVATE).edit().putString("selected_game", selectedId).remove("selected_pack_tile").apply();
        play.setEnabled(!busy && game.available && !game.info.needsBase); updateLaunchSummary();
    }
    private void selectPack(ManagedGames.Game game, String id) {
        if (!GamePackLibrary.validId(id) || !ModSelection.decode(getPreferences(MODE_PRIVATE).getString("pack.ids." + game.hash, "")).contains(id)) return;
        selectedId = gameId(game); selectedPackId = id;
        getPreferences(MODE_PRIVATE).edit().putString("selected_game", selectedId).putString("selected_pack_tile", id).putString("pack.current." + game.hash, id).apply();
        showGames("Selected Game Pack: " + currentPackName(game));
    }
    private void packActions(ManagedGames.Game game, String id) {
        if (busy || !id.equals(currentPack(game))) return;
        new AlertDialog.Builder(this).setTitle(currentPackName(game))
            .setItems(new String[]{"Play", "Edit mods", "Change mod order", "Configure", "Rename", "Duplicate", "Change artwork", "Remove custom artwork", "Delete pack", "Edit description", "Controller assignments"}, (dialog, action) -> {
                if (action == 0) startSelectedGame();
                else if (action == 1) selectMods();
                else if (action == 2) reorderMods();
                else if (action == 3) showProfileSettings();
                else if (action == 4) editPackName(game, false);
                else if (action == 5) editPackName(game, true);
                else if (action == 6) choosePackArtwork(id);
                else if (action == 7) {
                    try { overrides.remove("pack", id); updateLaunchSummary(); showSection(0); }
                    catch (IOException e) { showGames(message(e)); }
                } else if (action == 8) deletePack(game, id);
                else if (action == 9) editPackDescription(game, id);
                else choosePackControllerAssignments(game, id);
            }).setNegativeButton("Cancel", null).show();
    }
    private void choosePackControllerAssignments(ManagedGames.Game game, String id) {
        String[] names = {"Gameplay touch", "Menu touch", "Physical controller"};
        String[] keys = {"gameplay", "menu", "physical"};
        new AlertDialog.Builder(this).setTitle("Controller assignments").setItems(names, (dialog, component) -> {
            String key = "pack.controller." + keys[component] + "." + game.hash + "." + id;
            String[] scopes = {"Inherit existing defaults", "Global profile", "Game profile", "This pack's profile"};
            new AlertDialog.Builder(this).setTitle(names[component]).setItems(scopes, (pick, choice) -> {
                if ((choice == 2 && !controllerProfile(game, "").getBoolean("profile.active", false)) ||
                    (choice == 3 && !controllerProfile(game, id).getBoolean("profile.active", false))) {
                    showGames("Create that controller profile in Configure first."); return;
                }
                android.content.SharedPreferences.Editor edit = getPreferences(MODE_PRIVATE).edit();
                if (choice == 0) edit.remove(key); else edit.putString(key, new String[]{"", "global", "game", "pack"}[choice]);
                edit.putLong("pack.modified." + game.hash + "." + id, System.currentTimeMillis()).apply();
                showGames(names[component] + ": " + scopes[choice]);
            }).setNegativeButton("Cancel", null).show();
        }).setNegativeButton("Cancel", null).show();
    }
    private void editPackDescription(ManagedGames.Game game, String id) {
        android.content.SharedPreferences prefs = getPreferences(MODE_PRIVATE);
        String key = "pack.description." + game.hash + "." + id;
        EditText input = new EditText(this); input.setMinLines(2); input.setMaxLines(5); input.setText(prefs.getString(key, ""));
        new AlertDialog.Builder(this).setTitle("Game Pack description").setView(input).setNegativeButton("Cancel", null)
            .setPositiveButton("Save", (dialog, which) -> {
                String value = input.getText().toString().trim();
                if (value.length() > 500) { showGames("Description must be at most 500 characters."); return; }
                prefs.edit().putString(key, value).putLong("pack.modified." + game.hash + "." + id, System.currentTimeMillis()).apply();
                updateLaunchSummary();
            }).show();
    }
    private void choosePackArtwork(String id) {
        new AlertDialog.Builder(this).setTitle("Game Pack artwork")
            .setItems(new String[]{"Import image", "Choose bundled game artwork", "Use default artwork"}, (dialog, which) -> {
                if (which == 0) {
                    pendingArtworkKind = "pack"; pendingArtworkHash = id;
                    Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*");
                    try { startActivityForResult(intent, SELECT_ARTWORK); }
                    catch (Exception e) { pendingArtworkKind = null; pendingArtworkHash = null; showGames("Cannot open image picker: " + message(e)); }
                } else if (which == 1) {
                    CharSequence[] names = new CharSequence[games.size()];
                    for (int i = 0; i < games.size(); i++) names[i] = games.get(i).wad.getName();
                    new AlertDialog.Builder(this).setTitle("Bundled game artwork").setItems(names, (pick, index) -> {
                        getPreferences(MODE_PRIVATE).edit().putString("pack.artwork." + id, "bundled:" + coverName(games.get(index))).apply();
                        updateLaunchSummary(); showSection(currentSection);
                    }).setNegativeButton("Cancel", null).show();
                } else {
                    getPreferences(MODE_PRIVATE).edit().putString("pack.artwork." + id, "default").apply();
                    updateLaunchSummary(); showSection(currentSection);
                }
            }).setNegativeButton("Cancel", null).show();
    }
    private void deletePack(ManagedGames.Game game, String id) {
        if (!GamePackLibrary.validId(id) || !id.equals(currentPack(game))) return;
        android.content.SharedPreferences prefs = getPreferences(MODE_PRIVATE);
        new AlertDialog.Builder(this).setTitle("Delete pack?").setMessage("Delete " + currentPackName(game) + "? Shared files and saves will be retained.")
            .setNegativeButton("Cancel", null).setPositiveButton("Delete", (confirm, ignored) -> {
                ArrayList<String> ids = ModSelection.decode(prefs.getString("pack.ids." + game.hash, "")); ids.remove(id);
                String key = "options." + game.hash + "." + id;
                prefs.edit().putString("pack.ids." + game.hash, ModSelection.encode(ids))
                    .remove("pack.name." + game.hash + "." + id).remove("mods." + game.hash + "." + id)
                    .remove("pack.version." + game.hash + "." + id).remove("pack.created." + game.hash + "." + id)
                    .remove("pack.description." + game.hash + "." + id)
                    .remove("pack.controller.gameplay." + game.hash + "." + id)
                    .remove("pack.controller.menu." + game.hash + "." + id)
                    .remove("pack.controller.physical." + game.hash + "." + id)
                    .remove("pack.modified." + game.hash + "." + id).remove("pack.last_played." + game.hash + "." + id)
                    .remove("pack.artwork." + id)
                    .remove(key + ".configured").remove(key + ".master").remove(key + ".effects")
                    .remove(key + ".music").remove(key + ".fps").remove("pack.current." + game.hash).remove("selected_pack_tile").apply();
                selectedPackId = null; showGames("Pack removed. Shared files and existing saves were retained."); showSection(currentSection);
            }).show();
    }
    private ManagedGames.Game selectedGame() {
        for (ManagedGames.Game game : games) if (gameId(game).equals(selectedId)) {
            if (selectedPackId == null && (catalog.isExcluded(ContentCatalog.GAMES, game.hash) ||
                !ContentCatalog.GAMES.equals(catalog.classification(game.hash, ContentCatalog.GAMES)))) return null;
            return game;
        }
        return null;
    }
    private android.graphics.drawable.Drawable cardBackground() { return theme.cardBackground(); }
    private String currentPack(ManagedGames.Game game) {
        android.content.SharedPreferences prefs = getPreferences(MODE_PRIVATE);
        try {
            String id = prefs.getString("pack.current." + game.hash, "");
            if (!GamePackLibrary.validId(id) || !ModSelection.decode(prefs.getString("pack.ids." + game.hash, "")).contains(id)) return "";
            return id;
        } catch (ClassCastException e) { return ""; }
    }
    private String currentPackName(ManagedGames.Game game) {
        String id = currentPack(game);
        return id.isEmpty() ? "Default" : getPreferences(MODE_PRIVATE).getString("pack.name." + game.hash + "." + id, "Unnamed pack");
    }
    private String profileOptionsKey(ManagedGames.Game game) { return "options." + game.hash + "." + currentPack(game); }
    private android.content.SharedPreferences controllerProfile(ManagedGames.Game game, String pack) {
        return getSharedPreferences("controller." + game.hash + (pack.isEmpty() ? "" : "." + pack), MODE_PRIVATE);
    }
    private android.content.SharedPreferences activeControllerProfile(ManagedGames.Game game) {
        return getSharedPreferences(activeControllerProfileName(game), MODE_PRIVATE);
    }
    private String activeControllerProfileName(ManagedGames.Game game) {
        String pack = currentPack(game);
        android.content.SharedPreferences packProfile = pack.isEmpty() ? null : controllerProfile(game, pack);
        android.content.SharedPreferences gameProfile = controllerProfile(game, "");
        int scope = ControllerProfiles.resolve(packProfile != null,
            packProfile != null && packProfile.getBoolean("profile.active", false), gameProfile.getBoolean("profile.active", false));
        return scope == ControllerProfiles.PACK ? "controller." + game.hash + "." + pack :
            scope == ControllerProfiles.GAME ? "controller." + game.hash : getLocalClassName();
    }
    private String assignedControllerProfileName(ManagedGames.Game game, String component) {
        String pack = currentPack(game);
        if (pack.isEmpty()) return activeControllerProfileName(game);
        android.content.SharedPreferences gameProfile = controllerProfile(game, ""), packProfile = controllerProfile(game, pack);
        boolean gameActive = gameProfile.getBoolean("profile.active", false), packActive = packProfile.getBoolean("profile.active", false);
        int inherited = ControllerProfiles.resolve(true, packActive, gameActive);
        String assignment;
        try { assignment = getPreferences(MODE_PRIVATE).getString("pack.controller." + component + "." + game.hash + "." + pack, ""); }
        catch (ClassCastException e) { throw new IllegalStateException("The assigned " + component + " controller profile is invalid."); }
        int scope = ControllerProfiles.resolveAssignment(assignment, inherited, gameActive, packActive);
        if (scope < 0) throw new IllegalStateException("The assigned " + component + " controller profile is unavailable. Choose an existing profile in pack actions.");
        return scope == ControllerProfiles.PACK ? "controller." + game.hash + "." + pack :
            scope == ControllerProfiles.GAME ? "controller." + game.hash : getLocalClassName();
    }
    private void copyControllerProfile(android.content.SharedPreferences from, android.content.SharedPreferences to) {
        android.content.SharedPreferences.Editor edit = to.edit().clear();
        for (java.util.Map.Entry<String, ?> entry : from.getAll().entrySet()) {
            String key = entry.getKey(); Object value = entry.getValue();
            if (!key.startsWith("touch.") && !key.startsWith("layout.") && !key.startsWith("menu_layout.") && !key.startsWith("physical.")) continue;
            if (value instanceof Integer) edit.putInt(key, (Integer)value);
            else if (value instanceof Boolean) edit.putBoolean(key, (Boolean)value);
            else if (value instanceof String) edit.putString(key, (String)value);
            else if (value instanceof Float) edit.putFloat(key, (Float)value);
            else if (value instanceof Long) edit.putLong(key, (Long)value);
        }
        edit.putBoolean("profile.active", true).apply();
    }
    private void showControllerProfile(ManagedGames.Game game) {
        String pack = currentPack(game);
        android.content.SharedPreferences global = getPreferences(MODE_PRIVATE);
        android.content.SharedPreferences gameProfile = controllerProfile(game, "");
        android.content.SharedPreferences packProfile = pack.isEmpty() ? null : controllerProfile(game, pack);
        android.content.SharedPreferences active = activeControllerProfile(game);
        String scope = active == global ? "Global default" : active == packProfile ? "Pack override" : "Game profile";
        ArrayList<String> actions = new ArrayList<>();
        java.util.Collections.addAll(actions, "Edit active profile", "Edit active layout", "Create or edit game profile", "Use global profile", "Copy profile from another game", "Apply preset");
        if (packProfile != null) { actions.add("Create or edit pack override"); actions.add("Remove pack override"); }
        new AlertDialog.Builder(this).setTitle("Controller Profile · " + scope)
            .setItems(actions.toArray(new String[0]), (dialog, which) -> {
                if (which == 0) showTouchSettings(active);
                else if (which == 1) showTouchLayout(active);
                else if (which == 2) {
                    if (!gameProfile.getBoolean("profile.active", false)) copyControllerProfile(active, gameProfile);
                    showTouchSettings(gameProfile);
                } else if (which == 3) {
                    gameProfile.edit().putBoolean("profile.active", false).apply();
                    if (packProfile != null) packProfile.edit().putBoolean("profile.active", false).apply();
                } else if (which == 4) {
                    String[] names = new String[games.size()];
                    for (int i = 0; i < games.size(); i++) names[i] = overrides.name("game", games.get(i).hash, games.get(i).wad.getName());
                    new AlertDialog.Builder(this).setTitle("Copy controller profile from").setItems(names, (d, selected) -> {
                        android.content.SharedPreferences source = activeControllerProfile(games.get(selected));
                        if (source != gameProfile) copyControllerProfile(source, gameProfile);
                        showTouchSettings(gameProfile);
                    }).setNegativeButton("Cancel", null).show();
                } else if (which == 5) showControllerPresets(active);
                else if (which == 6 && packProfile != null) {
                    if (!packProfile.getBoolean("profile.active", false)) copyControllerProfile(active, packProfile);
                    showTouchSettings(packProfile);
                } else if (which == 7 && packProfile != null) packProfile.edit().putBoolean("profile.active", false).apply();
            }).setNegativeButton("Close", null).show();
    }
    private static int physicalKey(int code) {
        switch(code) {
        case android.view.KeyEvent.KEYCODE_DPAD_UP:return 0x1b4;
        case android.view.KeyEvent.KEYCODE_DPAD_DOWN:return 0x1b5;
        case android.view.KeyEvent.KEYCODE_DPAD_LEFT:return 0x1b6;
        case android.view.KeyEvent.KEYCODE_DPAD_RIGHT:return 0x1b7;
        case android.view.KeyEvent.KEYCODE_BUTTON_START:return 0x1b8;
        case android.view.KeyEvent.KEYCODE_BUTTON_SELECT:return 0x1b9;
        case android.view.KeyEvent.KEYCODE_BUTTON_THUMBL:return 0x1ba;
        case android.view.KeyEvent.KEYCODE_BUTTON_THUMBR:return 0x1bb;
        case android.view.KeyEvent.KEYCODE_BUTTON_L1:return 0x1bc;
        case android.view.KeyEvent.KEYCODE_BUTTON_R1:return 0x1bd;
        case android.view.KeyEvent.KEYCODE_BUTTON_L2:return 0x1be;
        case android.view.KeyEvent.KEYCODE_BUTTON_R2:return 0x1bf;
        case android.view.KeyEvent.KEYCODE_BUTTON_A:return 0x1c0;
        case android.view.KeyEvent.KEYCODE_BUTTON_B:return 0x1c1;
        case android.view.KeyEvent.KEYCODE_BUTTON_X:return 0x1c2;
        case android.view.KeyEvent.KEYCODE_BUTTON_Y:return 0x1c3;
        case android.view.KeyEvent.KEYCODE_BUTTON_MODE:return 0x1c8;
        default: return code>=android.view.KeyEvent.KEYCODE_BUTTON_1 && code<=android.view.KeyEvent.KEYCODE_BUTTON_16 ? 0x108+code-android.view.KeyEvent.KEYCODE_BUTTON_1 : 0;
        }
    }
    private static String controllerName() {
        for(int id:android.view.InputDevice.getDeviceIds()) {
            android.view.InputDevice d=android.view.InputDevice.getDevice(id);
            if(d!=null && (d.getSources() & android.view.InputDevice.SOURCE_GAMEPAD)==android.view.InputDevice.SOURCE_GAMEPAD) return d.getName();
        }
        return "No controller connected";
    }
    private void capturePhysical(PhysicalBindings binding,int context,int action,Runnable refresh) {
        final boolean[] armed={false};
        AlertDialog capture=new AlertDialog.Builder(this).setTitle("Assign "+PhysicalBindings.LABELS[context][action])
            .setMessage("Release controls, then press the desired button or trigger. If you opened this with touch, press and release once to arm.")
            .setNegativeButton("Cancel",null).create();
        capture.setOnKeyListener((dialog,code,event)-> {
            android.view.InputDevice device=event.getDevice();
            if(device==null || (device.getSources() & android.view.InputDevice.SOURCE_GAMEPAD)!=android.view.InputDevice.SOURCE_GAMEPAD) return false;
            int key=physicalKey(code); if(key==0) return true;
            if(event.getAction()==android.view.KeyEvent.ACTION_UP) { armed[0]=true; return true; }
            if(armed[0] && event.getAction()==android.view.KeyEvent.ACTION_DOWN && event.getRepeatCount()==0) {
                binding.assign(context,action,key); capture.dismiss();refresh.run();
            }
            return true;
        });
        capture.setOnShowListener(ignored -> {
            android.view.View root=capture.getWindow().getDecorView(); root.setFocusableInTouchMode(true);root.requestFocus();
            root.setOnGenericMotionListener((view,event)-> {
                if((event.getSource() & android.view.InputDevice.SOURCE_JOYSTICK)!=android.view.InputDevice.SOURCE_JOYSTICK) return false;
                float left=Math.max(event.getAxisValue(android.view.MotionEvent.AXIS_LTRIGGER),event.getAxisValue(android.view.MotionEvent.AXIS_BRAKE));
                float right=Math.max(event.getAxisValue(android.view.MotionEvent.AXIS_RTRIGGER),event.getAxisValue(android.view.MotionEvent.AXIS_GAS));
                if(left<.15f && right<.15f) armed[0]=true;
                else if(armed[0] && (left>.65f || right>.65f)) { binding.assign(context,action,left>right?0x1be:0x1bf);capture.dismiss();refresh.run(); }
                return true;
            });
        });
        capture.show();
    }
    private void showPhysicalDiagnostic() {
        TextView output=new TextView(this);output.setTextIsSelectable(true);output.setPadding(dp(16),dp(8),dp(16),dp(8));
        output.setText("Android input: "+controllerName()+"\nPress buttons or move sticks. No game actions are sent from this screen.");
        ScrollView scroll=new ScrollView(this);scroll.addView(output);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Controller input test").setView(scroll).setPositiveButton("Close",null).create();
        dialog.setOnKeyListener((d,code,event)-> {
            android.view.InputDevice device=event.getDevice();
            if(device==null || (device.getSources() & android.view.InputDevice.SOURCE_GAMEPAD)!=android.view.InputDevice.SOURCE_GAMEPAD) return false;
            output.setText("Android input: "+device.getName()+"\nVendor: "+device.getVendorId()+"  Product: "+device.getProductId()+"\nDescriptor: "+device.getDescriptor()+"\nButton: "+android.view.KeyEvent.keyCodeToString(code)+" / "+PhysicalBindings.name(physicalKey(code))+"\nState: "+(event.getAction()==android.view.KeyEvent.ACTION_DOWN?"down":"up"));
            return true;
        });
        dialog.setOnShowListener(ignored -> {
            android.view.View root=dialog.getWindow().getDecorView();root.setFocusableInTouchMode(true);root.requestFocus();
            root.setOnGenericMotionListener((v,event)-> {
                if((event.getSource() & android.view.InputDevice.SOURCE_JOYSTICK)!=android.view.InputDevice.SOURCE_JOYSTICK) return false;
                android.view.InputDevice device=event.getDevice();
                output.setText(String.format(java.util.Locale.ROOT,"Android input: %s\nVendor: %d  Product: %d\nDescriptor: %s\nLeft: %.3f, %.3f\nRight: %.3f, %.3f\nTriggers: %.3f, %.3f\nD-pad: %.0f, %.0f",device.getName(),device.getVendorId(),device.getProductId(),device.getDescriptor(),event.getAxisValue(android.view.MotionEvent.AXIS_X),event.getAxisValue(android.view.MotionEvent.AXIS_Y),event.getAxisValue(android.view.MotionEvent.AXIS_Z),event.getAxisValue(android.view.MotionEvent.AXIS_RZ),Math.max(event.getAxisValue(android.view.MotionEvent.AXIS_LTRIGGER),event.getAxisValue(android.view.MotionEvent.AXIS_BRAKE)),Math.max(event.getAxisValue(android.view.MotionEvent.AXIS_RTRIGGER),event.getAxisValue(android.view.MotionEvent.AXIS_GAS)),event.getAxisValue(android.view.MotionEvent.AXIS_HAT_X),event.getAxisValue(android.view.MotionEvent.AXIS_HAT_Y)));
                return true;
            });
        });
        dialog.show();
    }
    private void showPhysicalController(android.content.SharedPreferences prefs) {
        PhysicalBindings binding=PhysicalBindings.read(prefs.getAll()); final int[] context={0},selected={0};
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);
        TextView device=new TextView(this);device.setText("Controller: "+controllerName());panel.addView(device);
        Spinner mode=new Spinner(this);mode.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"Gameplay","Menu"}));panel.addView(mode);
        Spinner action=new Spinner(this);panel.addView(action);
        TextView current=new TextView(this);panel.addView(current);
        Runnable refresh=()->current.setText("Assigned: "+PhysicalBindings.name(binding.values[context[0]][selected[0]]));
        mode.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            public void onItemSelected(android.widget.AdapterView<?> p,android.view.View v,int index,long id) { context[0]=index;selected[0]=0;action.setAdapter(new ArrayAdapter<>(LauncherActivity.this,android.R.layout.simple_spinner_dropdown_item,PhysicalBindings.LABELS[index]));refresh.run(); }
            public void onNothingSelected(android.widget.AdapterView<?> p) { }
        });
        action.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            public void onItemSelected(android.widget.AdapterView<?> p,android.view.View v,int index,long id) { selected[0]=index;refresh.run(); }
            public void onNothingSelected(android.widget.AdapterView<?> p) { }
        });
        Button diagnostic=new Button(this);diagnostic.setText("Test controller input");diagnostic.setOnClickListener(v->showPhysicalDiagnostic());panel.addView(diagnostic);
        Button assign=new Button(this);assign.setText("Press to bind");assign.setOnClickListener(v->capturePhysical(binding,context[0],selected[0],refresh));panel.addView(assign);
        Button clear=new Button(this);clear.setText("Clear binding");clear.setOnClickListener(v->{binding.assign(context[0],selected[0],0);refresh.run();});panel.addView(clear);
        Button reset=new Button(this);reset.setText("Reset selected binding");reset.setOnClickListener(v->{binding.assign(context[0],selected[0],PhysicalBindings.DEFAULTS[context[0]][selected[0]]);refresh.run();});panel.addView(reset);
        Button all=new Button(this);all.setText("Reset current controls");all.setOnClickListener(v->{binding.reset(context[0]);refresh.run();});panel.addView(all);
        SeekBar left=settingSlider(panel,"Left stick dead zone",0,85,binding.leftDeadzone);
        SeekBar right=settingSlider(panel,"Right stick dead zone",0,85,binding.rightDeadzone);
        SeekBar move=settingSlider(panel,"Movement sensitivity",25,300,binding.moveSensitivity);
        SeekBar turn=settingSlider(panel,"Turning sensitivity",25,300,binding.turnSensitivity);
        SeekBar look=settingSlider(panel,"Vertical aim sensitivity",25,300,binding.lookSensitivity);
        android.widget.CheckBox invertX=new android.widget.CheckBox(this);invertX.setText("Invert horizontal aim");invertX.setChecked(binding.invertX);panel.addView(invertX);
        android.widget.CheckBox invertY=new android.widget.CheckBox(this);invertY.setText("Invert vertical aim");invertY.setChecked(binding.invertY);panel.addView(invertY);
        android.widget.CheckBox swap=new android.widget.CheckBox(this);swap.setText("Swap sticks");swap.setChecked(binding.swapSticks);panel.addView(swap);
        android.widget.CheckBox customTrigger=new android.widget.CheckBox(this);customTrigger.setText("Use custom trigger thresholds");customTrigger.setChecked(binding.customTrigger);panel.addView(customTrigger);
        SeekBar triggerPress=settingSlider(panel,"Trigger activation threshold",5,95,binding.triggerPress);
        SeekBar triggerRelease=settingSlider(panel,"Trigger release threshold",0,90,binding.triggerRelease);
        Button resetProfile=new Button(this);resetProfile.setText("Reset all physical controls");resetProfile.setOnClickListener(v->{
            binding.reset(0);binding.reset(1);left.setProgress(0);right.setProgress(0);move.setProgress(75);turn.setProgress(75);look.setProgress(75);
            invertX.setChecked(false);invertY.setChecked(false);swap.setChecked(false);customTrigger.setChecked(false);triggerPress.setProgress(20);triggerRelease.setProgress(18);refresh.run();
        });panel.addView(resetProfile);
        ScrollView scroll=new ScrollView(this);scroll.addView(panel);
        new AlertDialog.Builder(this).setTitle("Physical controller").setView(scroll).setPositiveButton("Save",(d,w)-> {
            android.content.SharedPreferences.Editor edit=prefs.edit();
            for(int c=0;c<2;c++) for(int i=0;i<PhysicalBindings.KEYS[c].length;i++) edit.putInt("physical."+PhysicalBindings.CONTEXT[c]+"."+PhysicalBindings.KEYS[c][i],binding.values[c][i]);
            edit.putInt("physical.left_deadzone",left.getProgress()).putInt("physical.right_deadzone",right.getProgress())
                .putInt("physical.move_sensitivity",move.getProgress()+25).putInt("physical.turn_sensitivity",turn.getProgress()+25)
                .putInt("physical.look_sensitivity",look.getProgress()+25).putBoolean("physical.invert_x",invertX.isChecked())
                .putBoolean("physical.invert_y",invertY.isChecked()).putBoolean("physical.swap_sticks",swap.isChecked())
                .putBoolean("physical.custom_trigger",customTrigger.isChecked()).putInt("physical.trigger_press",triggerPress.getProgress()+5)
                .putInt("physical.trigger_release",Math.min(triggerPress.getProgress()+5,triggerRelease.getProgress())).apply();
        }).setNegativeButton("Cancel",null).show();
    }
    private void showControllerPresets(android.content.SharedPreferences prefs) {
        new AlertDialog.Builder(this).setTitle("Suggested controller profiles")
            .setItems(new String[]{"Classic Doom", "Modern Doom Mods", "Minimal", "Physical Controller"}, (dialog, choice) -> {
                android.content.SharedPreferences.Editor edit = prefs.edit().putBoolean("layout.configured", true).putBoolean("touch.configured", true);
                for (String name : TouchLayout.NAMES) {
                    boolean enabled = true;
                    if (choice == 0 && (name.equals("altfire") || name.equals("jump") || name.equals("crouch"))) enabled = false;
                    if (choice == 2) enabled = name.equals("move") || name.equals("fire") || name.equals("use") || name.equals("menu");
                    edit.putBoolean("layout." + name + ".enabled", enabled);
                }
                edit.putInt("touch.visibility", choice == 3 ? 0 : 1).apply();
            }).setNegativeButton("Cancel", null).show();
    }
    private String[] profileArguments(ManagedGames.Game game) {
        android.content.SharedPreferences prefs = getPreferences(MODE_PRIVATE); String key = profileOptionsKey(game);
        if (!prefs.getBoolean(key + ".configured", false)) return new String[0];
        return ProfileOptions.arguments(prefs.getInt(key + ".master", 50), prefs.getInt(key + ".effects", 100),
            prefs.getInt(key + ".music", 100), prefs.getInt(key + ".fps", 0));
    }
    private void showProfileSettings() {
        ManagedGames.Game game = selectedGame(); if (game == null || busy) return;
        android.content.SharedPreferences prefs = getPreferences(MODE_PRIVATE); String key = profileOptionsKey(game);
        LinearLayout panel = new LinearLayout(this); panel.setOrientation(LinearLayout.VERTICAL);
        int pad = (int)(16 * getResources().getDisplayMetrics().density); panel.setPadding(pad, 0, pad, 0);
        SeekBar master = settingSlider(panel, "Master volume", 0, 100, prefs.getInt(key + ".master", 50));
        SeekBar effects = settingSlider(panel, "Effects volume", 0, 100, prefs.getInt(key + ".effects", 100));
        SeekBar music = settingSlider(panel, "Music volume", 0, 100, prefs.getInt(key + ".music", 100));
        Button controller = new Button(this); controller.setText("Controller Profile");
        controller.setOnClickListener(v -> showControllerProfile(game)); panel.addView(controller);
        TextView label = new TextView(this); label.setText("Frame cap"); panel.addView(label);
        Spinner fps = new Spinner(this); fps.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item,
            new String[]{"Engine default", "60 FPS", "30 FPS"}));
        fps.setSelection(Math.max(0, Math.min(2, prefs.getInt(key + ".fps", 0)))); panel.addView(fps);
        ScrollView scroll = new ScrollView(this); scroll.addView(panel);
        new AlertDialog.Builder(this).setTitle("Audio and frame cap: " + currentPackName(game)).setView(scroll)
            .setPositiveButton("Save", (dialog, which) -> prefs.edit().putBoolean(key + ".configured", true)
                .putInt(key + ".master", master.getProgress()).putInt(key + ".effects", effects.getProgress())
                .putInt(key + ".music", music.getProgress()).putInt(key + ".fps", fps.getSelectedItemPosition()).apply())
            .setNeutralButton("Restore defaults", (dialog, which) -> prefs.edit().putBoolean(key + ".configured", true)
                .putInt(key + ".master", 50).putInt(key + ".effects", 100).putInt(key + ".music", 100).putInt(key + ".fps", 0).apply())
            .setNegativeButton("Cancel", null).show();
    }
    private String modPreference(ManagedGames.Game game) {
        String pack = currentPack(game);
        return "mods." + game.hash + (pack.isEmpty() ? "" : "." + pack);
    }
    private void managePacks() {
        ManagedGames.Game game = selectedGame(); if (game == null || busy) return;
        android.content.SharedPreferences prefs = getPreferences(MODE_PRIVATE);
        new AlertDialog.Builder(this).setTitle("Packs for " + game.wad.getName())
            .setItems(new String[]{"Choose pack", "Create pack", "Delete current pack", "Import manifest", "Export manifest", "Rename current pack", "Duplicate current pack"}, (dialog, action) -> {
                if (action == 0) {
                    ArrayList<String> ids = ModSelection.decode(prefs.getString("pack.ids." + game.hash, ""));
                    CharSequence[] names = new CharSequence[ids.size() + 1]; names[0] = "Default";
                    for (int i = 0; i < ids.size(); i++) names[i + 1] = prefs.getString("pack.name." + game.hash + "." + ids.get(i), "Unnamed pack");
                    new AlertDialog.Builder(this).setTitle("Choose pack").setItems(names, (pick, which) -> {
                        String selectedPack = which == 0 ? "" : ids.get(which - 1);
                        prefs.edit().putString("pack.current." + game.hash, selectedPack).putString("selected_pack_tile", selectedPack.isEmpty() ? null : selectedPack).apply();
                        selectedPackId = selectedPack.isEmpty() ? null : selectedPack;
                        showGames("Selected pack: " + names[which]);
                    }).setNegativeButton("Cancel", null).show();
                } else if (action == 1) {
                    EditText input = new EditText(this); input.setSingleLine(true); input.setHint("Pack name");
                    new AlertDialog.Builder(this).setTitle("Create pack").setView(input)
                        .setPositiveButton("Create", (create, ignored) -> {
                            String name = input.getText().toString().trim();
                            if (name.isEmpty() || name.length() > 80 || name.chars().anyMatch(Character::isISOControl)) {
                                showGames("Pack name must be 1–80 characters without control characters."); return;
                            }
                            String id = UUID.randomUUID().toString();
                            ArrayList<String> ids = ModSelection.decode(prefs.getString("pack.ids." + game.hash, "")); ids.add(id);
                            prefs.edit().putString("pack.ids." + game.hash, ModSelection.encode(ids))
                                .putString("pack.name." + game.hash + "." + id, name)
                                .putInt("pack.version." + game.hash + "." + id, 1)
                                .putString("pack.current." + game.hash, id)
                                .putString("selected_pack_tile", id)
                                .putLong("pack.created." + game.hash + "." + id, System.currentTimeMillis())
                                .putLong("pack.modified." + game.hash + "." + id, System.currentTimeMillis()).apply();
                            selectedPackId = id;
                            showGames("Created pack: " + name + ". Select its mods to continue.");
                        }).setNegativeButton("Cancel", null).show();
                } else if (action == 2) {
                    String id = currentPack(game);
                    if (id.isEmpty()) { showGames("The default pack cannot be deleted."); return; }
                    deletePack(game, id);
                } else if (action == 3) {
                    Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
                    try { startActivityForResult(intent, IMPORT_PACK); }
                    catch (Exception e) { showGames("Cannot open manifest picker: " + message(e)); }
                } else if (action == 5 || action == 6) {
                    editPackName(game, action == 6);
                } else {
                    try {
                        if (game.uri != null) throw new IOException("Export for referenced content is not available yet");
                        HashMap<String, ManagedGames.Game> available = new HashMap<>();
                        for (ManagedGames.Game mod : allMods()) available.put(modId(mod), mod);
                        ArrayList<String> hashes = new ArrayList<>();
                        for (String id : selectedMods(game)) {
                            ManagedGames.Game mod = available.get(id);
                            if (mod == null) throw new IOException("A selected mod is missing");
                            if (mod.uri != null) throw new IOException("Export for referenced content is not available yet");
                            if (mod.fingerprint == null) throw new IOException("A selected mod has not been fingerprinted; rescan the inventory");
                            hashes.add(mod.fingerprint);
                        }
                        pendingExport = new PackManifest(currentPackName(game), game.hash, hashes).encode();
                        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                            .setType("application/octet-stream").putExtra(Intent.EXTRA_TITLE, "unbound-pack.toml");
                        startActivityForResult(intent, EXPORT_PACK);
                    } catch (Exception e) { pendingExport = null; showGames("Cannot export pack: " + message(e)); }
                }
            }).setNegativeButton("Cancel", null).show();
    }
    private void editPackName(ManagedGames.Game game, boolean duplicate) {
        editPackName(game, duplicate, false);
    }
    private void editPackName(ManagedGames.Game game, boolean duplicate, boolean saveSelection) {
        if (game == null) return;
        android.content.SharedPreferences prefs = getPreferences(MODE_PRIVATE); String original = currentPack(game);
        if (!duplicate && original.isEmpty()) { showGames("The default pack cannot be renamed."); return; }
        String sourceOptions = profileOptionsKey(game); String sourceMods = prefs.getString(modPreference(game), "");
        EditText input = new EditText(this); input.setSingleLine(true);
        input.setText(saveSelection && original.isEmpty() ? game.wad.getName() + " pack" : currentPackName(game) + (duplicate ? " copy" : ""));
        new AlertDialog.Builder(this).setTitle(saveSelection ? "Save as Game Pack" : duplicate ? "Duplicate pack" : "Rename pack").setView(input).setNegativeButton("Cancel", null)
            .setPositiveButton(saveSelection ? "Save" : duplicate ? "Duplicate" : "Rename", (dialog, ignored) -> {
                String name = input.getText().toString().trim();
                if (name.isEmpty() || name.length() > 80 || name.chars().anyMatch(Character::isISOControl)) { showGames("Pack name must be 1–80 characters without control characters."); return; }
                String id = duplicate ? UUID.randomUUID().toString() : original;
                if (duplicate) {
                    try { copyEngineConfigForNewPack(game, original, ModSelection.decode(sourceMods), id); }
                    catch (IOException e) { showGames("Cannot create pack configuration: " + message(e)); return; }
                }
                long now = System.currentTimeMillis();
                android.content.SharedPreferences.Editor edit = prefs.edit().putString("pack.name." + game.hash + "." + id, name)
                    .putLong("pack.modified." + game.hash + "." + id, now);
                if (duplicate) {
                    ArrayList<String> ids = ModSelection.decode(prefs.getString("pack.ids." + game.hash, "")); ids.add(id);
                    String destination = "options." + game.hash + "." + id;
                    edit.putString("pack.ids." + game.hash, ModSelection.encode(ids)).putString("pack.current." + game.hash, id)
                        .putInt("pack.version." + game.hash + "." + id, 1)
                        .putString("pack.description." + game.hash + "." + id, original.isEmpty() ? "" : prefs.getString("pack.description." + game.hash + "." + original, ""))
                        .putLong("pack.created." + game.hash + "." + id, now)
                        .putString("mods." + game.hash + "." + id, sourceMods)
                        .putBoolean(destination + ".configured", prefs.getBoolean(sourceOptions + ".configured", false))
                        .putInt(destination + ".master", prefs.getInt(sourceOptions + ".master", 50))
                        .putInt(destination + ".effects", prefs.getInt(sourceOptions + ".effects", 100))
                        .putInt(destination + ".music", prefs.getInt(sourceOptions + ".music", 100))
                        .putInt(destination + ".fps", prefs.getInt(sourceOptions + ".fps", 0));
                    if (!original.isEmpty()) edit.putString("pack.artwork." + id, prefs.getString("pack.artwork." + original, "custom"));
                    if (!original.isEmpty()) for (String component : new String[]{"gameplay", "menu", "physical"}) {
                        String assignment = prefs.getString("pack.controller." + component + "." + game.hash + "." + original, "");
                        if (!assignment.isEmpty()) edit.putString("pack.controller." + component + "." + game.hash + "." + id, assignment);
                    }
                    if (!original.isEmpty() && controllerProfile(game, original).getBoolean("profile.active", false))
                        copyControllerProfile(controllerProfile(game, original), controllerProfile(game, id));
                }
                edit.putString("selected_pack_tile", id).apply(); selectedPackId = id;
                showGames((duplicate ? "Copied mods, audio and frame cap; engine settings and saves remain separate: " : "Renamed pack: ") + name);
                if (currentSection == 0 || currentSection == 2) showSection(currentSection);
                if (duplicate && !original.isEmpty()) new Thread(() -> {
                    String error = null;
                    try { overrides.copyPackArtwork(original, id); } catch (IOException e) { error = message(e); }
                    String problem = error; runOnUiThread(() -> {
                        if (!isDestroyed() && id.equals(selectedPackId)) {
                            if (problem != null) showGames("Pack copied; cannot copy its artwork: " + problem);
                            updateLaunchSummary(); if (currentSection == 0) showSection(0);
                        }
                    });
                }, "pack-artwork-copy").start();
            }).show();
    }
    private void copyEngineConfigForNewPack(ManagedGames.Game game, String sourcePack, ArrayList<String> mods, String newPack) throws IOException {
        PackConfigSeed.copy(new File(getFilesDir(), "profiles"), ModSelection.packProfileId(game.hash, mods, sourcePack),
            ModSelection.packProfileId(game.hash, mods, newPack));
    }
    private void importManifest(Uri uri) {
        busy = true; showGames("Reading pack manifest…"); cancel.setEnabled(false);
        new Thread(() -> {
            PackManifest manifest = null; ArrayList<String> ids = new ArrayList<>(); String error = null;
            try (InputStream in = getContentResolver().openInputStream(uri)) {
                if (in == null) throw new IOException("Cannot open manifest");
                manifest = PackManifest.read(in);
                boolean baseFound = false;
                for (ManagedGames.Game game : ManagedGames.list(library())) if (game.fingerprint.equals(manifest.base)) { baseFound = true; break; }
                if (!baseFound) throw new IOException("The required base game is not imported (SHA-256 " + manifest.base + ")");
                HashMap<String, String> byHash = new HashMap<>();
                for (ManagedGames.Game mod : allMods()) if (mod.fingerprint != null && !byHash.containsKey(mod.fingerprint))
                    byHash.put(mod.fingerprint, modId(mod));
                for (String hash : manifest.mods) {
                    String id = byHash.get(hash);
                    if (id == null) throw new IOException("A required mod is not imported (SHA-256 " + hash + ")");
                    ids.add(id);
                }
            } catch (Exception e) { error = message(e); }
            PackManifest result = manifest; String problem = error;
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                busy = false;
                if (problem != null) { showGames("Cannot import pack: " + problem); return; }
                android.content.SharedPreferences prefs = getPreferences(MODE_PRIVATE); String id = UUID.randomUUID().toString();
                ArrayList<String> packs = ModSelection.decode(prefs.getString("pack.ids." + result.base, "")); packs.add(id);
                prefs.edit().putString("pack.ids." + result.base, ModSelection.encode(packs))
                    .putString("pack.name." + result.base + "." + id, result.name)
                    .putInt("pack.version." + result.base + "." + id, 1)
                    .putString("pack.current." + result.base, id)
                    .putString("mods." + result.base + "." + id, ModSelection.encode(ids)).apply();
                refresh("Imported pack: " + result.name);
                for (ManagedGames.Game game : games) if (game.fingerprint.equals(result.base)) { selectGame(game); break; }
                if (contentPanel != null) showSection(currentSection);
            });
        }, "pack-import").start();
    }
    private void exportManifest(Uri uri, String data) {
        busy = true; showGames("Writing pack manifest…"); cancel.setEnabled(false);
        new Thread(() -> {
            String error = null;
            try (java.io.OutputStream out = getContentResolver().openOutputStream(uri, "wt")) {
                if (out == null) throw new IOException("Cannot open destination");
                out.write(data.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            } catch (Exception e) { error = message(e); }
            String problem = error;
            runOnUiThread(() -> { if (!isDestroyed()) { busy = false; showGames(problem == null ? "Pack manifest exported." : "Cannot export pack: " + problem); } });
        }, "pack-export").start();
    }
    private static String modId(ManagedGames.Game mod) { return mod.hash + "/" + mod.wad.getName(); }
    private ArrayList<String> selectedMods(ManagedGames.Game game) {
        try { return ModSelection.decode(getPreferences(MODE_PRIVATE).getString(modPreference(game), "")); }
        catch (ClassCastException e) { return new ArrayList<>(); }
    }
    private void saveModSelection(ManagedGames.Game game, ArrayList<String> chosen) {
        android.content.SharedPreferences.Editor edit = getPreferences(MODE_PRIVATE).edit();
        if (chosen.isEmpty()) edit.remove(modPreference(game)); else edit.putString(modPreference(game), ModSelection.encode(chosen));
        String id = currentPack(game);
        if (!id.isEmpty()) edit.putInt("pack.version." + game.hash + "." + id, 1)
            .putLong("pack.modified." + game.hash + "." + id, System.currentTimeMillis());
        edit.apply();
    }
    private void selectMods() {
        ManagedGames.Game game = selectedGame();
        if (busy || game == null) return;
        warnPackSaveCompatibility(game, this::selectModsUnchecked);
    }
    private void warnPackSaveCompatibility(ManagedGames.Game game, Runnable action) {
        String pack = currentPack(game);
        if (pack.isEmpty()) { action.run(); return; }
        File saves = new File(new File(getFilesDir(), "profiles/" + ModSelection.packProfileId(game.hash, selectedMods(game), pack)), "saves");
        String[] files = saves.list();
        if (files == null || files.length == 0) { action.run(); return; }
        new AlertDialog.Builder(this).setTitle("Existing pack saves")
            .setMessage("Changing the mod selection or load order may make this pack's existing saves incompatible. The saves will be kept.")
            .setNegativeButton("Cancel", null).setPositiveButton("Continue", (dialog, which) -> action.run()).show();
    }
    private void selectModsUnchecked() {
        ManagedGames.Game game = selectedGame();
        if (busy || game == null) return;
        ArrayList<String> chosen = selectedMods(game);
        ArrayList<ManagedGames.Game> available = visibleMods();
        java.util.HashSet<String> visibleIds = new java.util.HashSet<>();
        for (ManagedGames.Game mod : available) visibleIds.add(modId(mod));
        for (ManagedGames.Game mod : allMods()) if (chosen.contains(modId(mod)) && visibleIds.add(modId(mod))) available.add(mod);
        available.removeIf(mod -> !LibrarySelection.showModCandidate(
            catalog.isExcluded(ContentCatalog.MODS, mod.hash) ||
                !ContentCatalog.MODS.equals(catalog.classification(mod.hash, ContentCatalog.MODS)), chosen.contains(modId(mod))));
        ArrayList<String> candidateIds = new ArrayList<>();
        ArrayList<CharSequence> candidateLabels = new ArrayList<>();
        java.util.HashSet<String> availableIds = new java.util.HashSet<>();
        for (ManagedGames.Game mod : available) availableIds.add(modId(mod));
        for (String id : chosen) if (!availableIds.contains(id)) {
            int slash = id.indexOf('/'); candidateIds.add(id);
            candidateLabels.add((chosen.indexOf(id) + 1) + ". " + (slash < 0 ? id : id.substring(slash + 1)) + " (unavailable)");
        }
        for (ManagedGames.Game mod : available) {
            String id = modId(mod); int order = chosen.indexOf(id); candidateIds.add(id);
            candidateLabels.add((order >= 0 ? (order + 1) + ". " : "") + mod.wad.getName() +
                (catalog.isExcluded(ContentCatalog.MODS, mod.hash) || !ContentCatalog.MODS.equals(catalog.classification(mod.hash, ContentCatalog.MODS)) ? " (excluded; already assigned)" : ""));
        }
        CharSequence[] labels = candidateLabels.toArray(new CharSequence[0]); boolean[] checked = new boolean[labels.length];
        for (int i = 0; i < checked.length; i++) checked[i] = chosen.contains(candidateIds.get(i));
        new AlertDialog.Builder(this).setTitle("Mods for " + currentPackName(game) + " (patches apply last)")
            .setMultiChoiceItems(labels, checked, (dialog, which, isChecked) -> {
                if (isChecked && candidateLabels.get(which).toString().endsWith(" (excluded; already assigned)")) {
                    ((AlertDialog) dialog).getListView().setItemChecked(which, false);
                    return;
                }
                ModSelection.set(chosen, candidateIds.get(which), isChecked);
            }).setPositiveButton("Save", (dialog, which) -> {
                saveModSelection(game, chosen);
                showGames("Saved " + chosen.size() + " selected mod(s) in load order.");
            }).setNeutralButton("Clear all", (dialog, which) -> {
                saveModSelection(game, new ArrayList<>());
                showGames("Cleared selected mods.");
            }).setNegativeButton("Cancel", null).show();
    }
    private void reorderMods() {
        ManagedGames.Game game = selectedGame();
        if (busy || game == null) return;
        warnPackSaveCompatibility(game, this::reorderModsUnchecked);
    }
    private void reorderModsUnchecked() {
        ManagedGames.Game game = selectedGame();
        if (busy || game == null) return;
        ArrayList<String> chosen = selectedMods(game);
        if (chosen.isEmpty()) { showGames("No mods are selected."); return; }
        CharSequence[] labels = new CharSequence[chosen.size()];
        for (int i = 0; i < chosen.size(); i++) {
            String id = chosen.get(i); int slash = id.indexOf('/');
            labels[i] = (i + 1) + ". " + (slash < 0 ? id : id.substring(slash + 1));
        }
        new AlertDialog.Builder(this).setTitle("Choose a mod to move (patches apply last)").setItems(labels, (dialog, index) -> {
            new AlertDialog.Builder(this).setTitle(labels[index]).setItems(new String[]{"Move up", "Move down"}, (pick, direction) -> {
                int target = index + (direction == 0 ? -1 : 1);
                if (target >= 0 && target < chosen.size()) {
                    ModSelection.move(chosen, index, target);
                    saveModSelection(game, chosen);
                    showGames("Saved mod load order.");
                }
                reorderModsUnchecked();
            }).setNegativeButton("Cancel", null).show();
        }).setNegativeButton("Done", null).show();
    }
    private void startSelectedGame() {
        ManagedGames.Game game = selectedGame();
        if (busy || game == null) return;
        if (game.info.needsBase) {
            showGames("This WAD appears to be a mod and needs a base game. Import it as a mod and select a base game.");
            return;
        }
        java.util.Map<String, ?> launchPrefs = getPreferences(MODE_PRIVATE).getAll();
        Object active = launchPrefs.get("pack.current." + game.hash);
        Object ids = launchPrefs.get("pack.ids." + game.hash);
        if (!GamePackLibrary.validSelection(active, ids)) {
            showGames("The selected Game Pack record is invalid or unavailable; its data has been retained and the game was not started.");
            return;
        }
        String packId = currentPack(game);
        Object storedMods = launchPrefs.get(modPreference(game));
        if (!GamePackLibrary.validMods(storedMods)) {
            showGames("The saved mod selection is invalid; it has been retained and the game was not started.");
            return;
        }
        ArrayList<String> requestedMods = selectedMods(game);
        if (!packId.isEmpty() && !GamePackLibrary.supportedVersion(launchPrefs.get("pack.version." + game.hash + "." + packId))) {
            showGames("This Game Pack uses an unsupported or invalid version; its data has been retained.");
            return;
        }
        String[] touchOptions; String touchProfileName, menuProfileName, physicalProfileName;
        try {
            touchOptions = touchArguments(game);
            touchProfileName = assignedControllerProfileName(game, "gameplay");
            menuProfileName = assignedControllerProfileName(game, "menu");
            physicalProfileName = assignedControllerProfileName(game, "physical");
        } catch (IllegalStateException e) { showGames(message(e)); return; }
        String[] profileOptions = profileArguments(game);
        String session = UUID.randomUUID().toString();
        Log.i(TAG, "session=" + session + " phase=PREPARING content_id=" + game.hash);
        busy = true; showGames("Preparing " + game.info.name + "…"); cancel.setEnabled(false);
        AlertDialog preparation = new AlertDialog.Builder(this).setTitle("Preparing game")
            .setMessage("Checking selected content…").setCancelable(false).show();
        new Thread(() -> {
            String error = null, basePath = game.wad.getAbsolutePath();
            ArrayList<String> modPaths = new ArrayList<>();
            File profile = new File(getFilesDir(), "profiles/" + ModSelection.packProfileId(game.hash, requestedMods, packId));
            File saves = new File(profile, "saves"), config = new File(profile, "uzdoom.ini");
            try (EngineLock engineLock = EngineLock.acquire(getFilesDir(), 15000)) {
                if (!saves.isDirectory() && !saves.mkdirs()) throw new IOException("Cannot create save directory");
                File oldConfig = new File(getFilesDir(), "uzdoom.ini");
                if (!config.exists() && oldConfig.isFile()) try (InputStream in = new FileInputStream(oldConfig)) { AtomicFiles.copy(in, config); }
                String[] resources = getAssets().list("engine");
                if (resources == null) throw new IOException("Engine resources are missing from the APK");
                java.util.List<String> names = java.util.Arrays.asList(resources);
                for (String required : new String[]{"uzdoom.pk3", "game_support.pk3", "lights.pk3", "uzdoom.sf2"})
                    if (!names.contains(required)) throw new IOException("Missing engine resource: " + required);
                for (String name : resources) {
                    if (!name.matches("[A-Za-z0-9_.-]+")) throw new IOException("Invalid engine resource name");
                    File target = new File(getFilesDir(), name);
                    String expected;
                    try (InputStream in = getAssets().open("engine/" + name)) { expected = ManagedGames.hash(in); }
                    if (!target.isFile() || !expected.equals(ManagedGames.hash(target))) {
                        try (InputStream in = getAssets().open("engine/" + name)) { AtomicFiles.copy(in, target); }
                        if (!expected.equals(ManagedGames.hash(target))) throw new IOException("Engine resource checksum mismatch: " + name);
                    }
                }
                File privateRoot = new File(getFilesDir(), "launch-content");
                if (!privateRoot.isDirectory() && !privateRoot.mkdirs() && !privateRoot.isDirectory())
                    throw new IOException("Cannot create private content directory");
                final long[] lastProgress = {0};
                PrivateContent.Progress progress = (name, done, total, verifying) -> {
                    long now = android.os.SystemClock.elapsedRealtime();
                    if (done != 0 && done != total && now - lastProgress[0] < 250) return;
                    lastProgress[0] = now;
                    String detail = (verifying ? "Verifying " : "Copying ") + name + " (" +
                        (total > 0 ? Math.min(100, (long)(100.0 * done / total)) + "%" : done + " bytes") + ")…";
                    runOnUiThread(() -> {
                        if (!isDestroyed() && busy) { status.setText(detail); preparation.setMessage(detail); }
                    });
                };
                if (game.uri != null) {
                    File local = PrivateContent.forLaunch(this, privateRoot, game.wad.getName(), game.fingerprint,
                        () -> Uri.parse(catalog.resolveAccessibleLocation(ContentCatalog.GAMES, game.hash, game.fingerprint)), progress);
                    basePath = local.getAbsolutePath();
                } else {
                    if (game.fingerprint == null || !game.fingerprint.equals(ManagedGames.hash(game.wad)))
                        throw new IOException("Game checksum changed; rescan the inventory");
                    WadInfo.read(game.wad);
                }
                HashMap<String, ManagedGames.Game> available = new HashMap<>();
                for (ManagedGames.Game mod : allMods()) available.put(modId(mod), mod);
                for (String id : requestedMods) {
                    ManagedGames.Game mod = available.get(id);
                    if (mod == null) {
                        int slash = id.indexOf('/');
                        String name = slash < 0 ? id : id.substring(slash + 1);
                        throw new IOException("Required mod is unavailable: " + name + ". Locate it in Inventory Management or update this pack's selection.");
                    }
                    if (mod.uri != null) {
                        File local = PrivateContent.forLaunch(this, privateRoot, mod.wad.getName(), mod.fingerprint,
                            () -> Uri.parse(catalog.resolveAccessibleLocation(ContentCatalog.MODS, mod.hash, mod.fingerprint)), progress);
                        modPaths.add(local.getAbsolutePath());
                    } else if (mod.fingerprint == null || !mod.fingerprint.equals(ManagedGames.hash(mod.wad))) {
                        throw new IOException("Mod checksum changed: " + mod.wad.getName());
                    } else modPaths.add(mod.wad.getAbsolutePath());
                }
            } catch (Exception e) { error = message(e); }
            final String problem = error;
            final String resolvedBasePath = basePath;
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                preparation.dismiss();
                busy = false; showGames(problem == null ? "Starting game…" : "Cannot prepare game: " + problem);
                if (problem != null) new AlertDialog.Builder(this).setTitle("Cannot prepare game")
                    .setMessage(problem).setPositiveButton("OK", null).show();
                if (problem == null) {
                    Log.i(TAG, "session=" + session + " phase=STARTING content_id=" + game.hash);
                    Log.i(TAG, "session=" + session + " pack_id=" + (packId.isEmpty() ? "manual" : packId) +
                        " iwad=" + resolvedBasePath + " ordered_mods=" + modPaths + " gameplay_profile=" + touchProfileName +
                        " menu_profile=" + menuProfileName + " physical_profile=" + physicalProfileName +
                        " saves=" + saves.getAbsolutePath() + " profile_options=" + java.util.Arrays.toString(profileOptions));
                    Intent intent = new Intent(this, GameActivity.class).putExtra("iwad", resolvedBasePath)
                        .putExtra("config", config.getAbsolutePath()).putExtra("saves", saves.getAbsolutePath())
                        .putExtra("mods", modPaths.toArray(new String[0])).putExtra("touch_options", touchOptions).putExtra("profile_options", profileOptions)
                        .putExtra("session", session).putExtra("touch_profile_name", touchProfileName)
                        .putExtra("launched_pack_id", packId).putExtra("launched_pack_base", game.hash);
                    gameStarting = true; busy = true; showGames("Game is running or starting…");
                    try { startActivityForResult(intent, RUN_GAME); }
                    catch (RuntimeException e) { gameStarting = false; busy = false; showGames("Cannot start game: " + message(e)); }
                }
            });
        }, "game-prepare").start();
    }
    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        if (pendingExport != null) out.putString("pending_export", pendingExport);
        out.putString("locate_category", pendingLocateCategory);
        out.putString("locate_id", pendingLocateId);
        out.putString("reconnect_category", pendingReconnectCategory);
        out.putString("reconnect_uri", pendingReconnectUri);
        out.putBoolean("game_starting", gameStarting);
        out.putString("selected_game", selectedId);
        out.putString("selected_pack_tile", selectedPackId); out.putInt("library_filter", libraryFilter);
        out.putString("art_kind", pendingArtworkKind); out.putString("art_hash", pendingArtworkHash);
        out.putInt("section", currentSection);
    }
    @Override protected void onDestroy() {
        cancelImport.set(true);
        if (scanCancel != null) scanCancel.cancel();
        super.onDestroy();
    }
    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request == SELECT_ARTWORK) {
            String kind = pendingArtworkKind, hash = pendingArtworkHash; pendingArtworkKind = null; pendingArtworkHash = null;
            if (result == RESULT_OK && data != null && data.getData() != null && kind != null && hash != null) {
                Uri uri = data.getData(); busy = true; showGames("Importing artwork…");
                new Thread(() -> { String error = null; try { overrides.importImage(kind, hash, uri); } catch (Exception e) { error = message(e); }
                    String problem = error; runOnUiThread(() -> { if (!isDestroyed()) { if (problem == null && "pack".equals(kind)) getPreferences(MODE_PRIVATE).edit().putString("pack.artwork." + hash, "custom").apply(); busy = false; showGames(problem == null ? "Artwork saved." : "Cannot import artwork: " + problem); showSection(currentSection); } });
                }, "artwork-import").start();
            }
            return;
        }
        if (request == RUN_GAME) {
            gameStarting = false; busy = false;
            String playedPack = data == null ? null : data.getStringExtra("launched_pack_id");
            String playedBase = data == null ? null : data.getStringExtra("launched_pack_base");
            long started = data == null ? 0 : data.getLongExtra("pack_start_ms", 0);
            if (result == RESULT_OK && GamePackLibrary.validId(playedPack) && playedBase != null && playedBase.matches("[0-9a-f]{64}") &&
                started > 0 && started <= System.currentTimeMillis() &&
                ModSelection.decode(getPreferences(MODE_PRIVATE).getString("pack.ids." + playedBase, "")).contains(playedPack))
                getPreferences(MODE_PRIVATE).edit().putLong("pack.last_played." + playedBase + "." + playedPack, started).apply();
            // The engine runs in another process. Refresh this process's cached
            // SharedPreferences after the player explicitly saves touch settings.
            String touchProfile = data == null ? null : data.getStringExtra("touch_profile_name");
            if (result == RESULT_OK && touchProfile != null &&
                (touchProfile.equals(getLocalClassName()) || touchProfile.matches("controller\\.[0-9a-f]+(?:\\.[0-9a-f-]+)?")))
                getSharedPreferences(touchProfile, MODE_MULTI_PROCESS).getAll();
            String engineError = data == null ? null : data.getStringExtra("engine_error");
            showGames(engineError == null ? "Game closed. You can select a game to play again." : "Game failed: " + engineError);
            return;
        }
        if (request == SELECT_LOCATE) {
            String category = pendingLocateCategory, expectedId = pendingLocateId;
            pendingLocateCategory = null; pendingLocateId = null;
            if (result != RESULT_OK || data == null || data.getData() == null) return;
            if (category == null || expectedId == null) { showGames("Repair context was lost; choose the missing entry and retry."); return; }
            cancelImport.set(false); scanCancel = new android.os.CancellationSignal();
            Uri uri = data.getData(); busy = true; showGames("Verifying located content…");
            new Thread(() -> {
                String error = null;
                try {
                    getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    Source source = querySource(uri);
                    catalog.addFile(uri, category, source.name, source.size, source.modified, expectedId, scanCancel);
                } catch (Exception e) { error = message(e); }
                String problem = error;
                runOnUiThread(() -> { if (!isDestroyed()) { busy = false; scanCancel = null; refresh(problem == null ?
                    "Missing content reference repaired." : "Cannot repair reference: " + problem); showSection(5); } });
            }, "inventory-locate").start();
            return;
        }
        if (request == SELECT_RECONNECT) {
            String category = pendingReconnectCategory, oldUri = pendingReconnectUri;
            pendingReconnectCategory = null; pendingReconnectUri = null;
            if (result != RESULT_OK || data == null || data.getData() == null) return;
            if (category == null || oldUri == null) {
                showGames("Reconnect context was lost; choose the unavailable folder and retry.");
                return;
            }
            Uri tree = data.getData();
            try {
                retainFolderPermission(data, tree);
                catalog.reconnectFolder(Uri.parse(oldUri), tree, category);
            } catch (Exception e) { showGames("Cannot reconnect folder: " + message(e)); return; }
            ArrayList<Uri> one = new ArrayList<>(); one.add(tree); scanFolders(one);
            return;
        }
        if (result != RESULT_OK || data == null) { if (request == EXPORT_PACK) pendingExport = null; return; }
        if (request == IMPORT_PACK && data.getData() != null) { importManifest(data.getData()); return; }
        if (request == EXPORT_PACK && data.getData() != null) {
            String manifest = pendingExport; pendingExport = null;
            if (manifest == null) showGames("Export context was lost; please retry.");
            else exportManifest(data.getData(), manifest);
            return;
        }
        if ((request == SELECT_FOLDER || request == SELECT_MOD_FOLDER) && data.getData() != null) {
            Uri tree = data.getData();
            try { retainFolderPermission(data, tree); }
            catch (SecurityException e) { showGames("Cannot retain folder access: " + message(e)); return; }
            try { addSelectedFolder(tree, ContentCatalog.UNCLASSIFIED); }
            catch (Exception e) { showGames("Cannot register folder: " + message(e)); }
        } else if (request == SELECT_FILES || request == SELECT_MODS) {
            ArrayList<Uri> uris = new ArrayList<>(); ClipData clip = data.getClipData();
            if (clip != null) for (int i = 0; i < clip.getItemCount(); i++) uris.add(clip.getItemAt(i).getUri());
            else if (data.getData() != null) uris.add(data.getData());
            if (!uris.isEmpty()) registerFiles(uris, request == SELECT_MODS ? ContentCatalog.MODS : ContentCatalog.GAMES);
        }
    }
}
