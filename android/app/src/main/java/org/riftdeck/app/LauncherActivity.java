package org.riftdeck.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.view.View;
import android.widget.TextView;
import android.widget.EditText;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.UUID;

/** App-private game library; originals remain in the user's document provider. */
public final class LauncherActivity extends Activity {
    private static final int SELECT_FOLDER = 0x5244, SELECT_FILES = 0x5245, SELECT_MODS = 0x5246, IMPORT_PACK = 0x5247, EXPORT_PACK = 0x5248, RUN_GAME = 0x5249, SELECT_ARTWORK = 0x524a, SELECT_MOD_FOLDER = 0x524b, SELECT_LOCATE = 0x524c, SELECT_RECONNECT = 0x524d;
    private static final String TAG = "Unbound";
    private static final int SCREEN_LIBRARY = 0;
    private static final int SCREEN_SETTINGS = 1;
    private final ArrayList<ManagedGames.Game> games = new ArrayList<>();
    private final ArrayList<ManagedGames.Game> libraryGames = new ArrayList<>();
    private TextView status, launchSummary;
    private String selectedId;
    private String selectedPackId;
    private int libraryFilter;
    private String libraryQuery = "";
    private String libraryTag = "";
    private int libraryViewMode = 0; // 0=grid 1=list 2=carousel
    private int libraryScrollY = 0;
    private String pendingBuilderPackId = null; private String pendingBuilderName = null; private ArrayList<String> pendingBuilderMods = null;
    private String pendingBuilderBase = null; private boolean pendingBuilderEditing = false;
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
    private final ArrayList<Button> playButtons = new ArrayList<>();
    private TextView selectedNameLabel;
    private Button favouriteButton, optionsButton, settingsHeaderButton;
    private LinearLayout actionBar;
    private final java.util.HashSet<Integer> controllerDown = new java.util.HashSet<>();
    private boolean busy;
    private boolean gameStarting;
    private boolean libraryLoading;
    private long libraryRefreshGeneration, packRefreshGeneration;
    private ContentCatalog catalog;
    private LibraryRepository libraryRepository;
    private GamePackStore packStore;
    private ControllerConfigStore controllerConfig;
    private ProfileConfigStore profileConfig;
    private EnginePreparation enginePreparation;
    private final BackgroundTasks background = new BackgroundTasks();
    private android.os.CancellationSignal scanCancel;
    private String pendingExport;
    private String pendingLocateCategory, pendingLocateId, pendingReconnectCategory, pendingReconnectUri;
    private File library() { return new File(getFilesDir(), "iwads"); }
    private File modLibrary() { return new File(getFilesDir(), "mods"); }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        theme = new UnboundTheme(this); overrides = new ArtworkOverrides(this); catalog = new ContentCatalog(this);
        packStore = new GamePackStore(getPreferences(MODE_PRIVATE));
        libraryRepository = new LibraryRepository(catalog, library(), modLibrary(), new File(getFilesDir(), "launch-content"), packStore);
        enginePreparation = new EnginePreparation(this, catalog, libraryRepository);
        profileConfig = new ProfileConfigStore(getPreferences(MODE_PRIVATE));
        controllerConfig = new ControllerConfigStore(this, getPreferences(MODE_PRIVATE), getLocalClassName());
        if (state != null) { pendingArtworkKind = state.getString("art_kind"); pendingArtworkHash = state.getString("art_hash"); }
        selectedId = state != null ? state.getString("selected_game") : getPreferences(MODE_PRIVATE).getString("selected_game", null);
        selectedPackId = state != null ? state.getString("selected_pack_tile") : getPreferences(MODE_PRIVATE).getString("selected_pack_tile", null);
        if (state != null) { libraryFilter = state.getInt("library_filter", 0); libraryQuery = state.getString("library_query", ""); }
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
        rescan.setOnClickListener(v -> scanFolders(libraryRepository.foldersIfReady()));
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
        background.execute(() -> {
            ArrayList<Uri> folders = null;
            String failure = null;
            try { folders = libraryRepository.folders(); } catch (RuntimeException e) { failure = message(e); }
            final ArrayList<Uri> availableFolders = folders;
            final String problem = failure;
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                busy = false;
                if (problem != null) showGames("Cannot read registered folders: " + problem);
                else if (cancelImport.get()) showGames("Inventory scan cancelled.");
                else scanFolders(availableFolders);
            });
        });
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
        playButtons.clear(); navigation.clear();
        LinearLayout root = new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL);
        if (theme.appearance.get("background_visible", true)) root.setBackground(theme.tiledStone()); else root.setBackgroundColor(UnboundTheme.BG);

        // Header
        android.widget.FrameLayout header = new android.widget.FrameLayout(this);
        header.setBackground(theme.asset("header", "backgrounds/hellscape"));
        android.widget.ImageView logo = new android.widget.ImageView(this); logo.setImageDrawable(theme.asset("logo", "branding/logo"));
        logo.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER); logo.setAdjustViewBounds(true);
        android.widget.FrameLayout.LayoutParams logoLp = new android.widget.FrameLayout.LayoutParams(-2, -1);
        logoLp.gravity = android.view.Gravity.CENTER;
        header.addView(logo, logoLp);
        settingsHeaderButton = new Button(this); settingsHeaderButton.setText("Settings"); styleButton(settingsHeaderButton, false);
        settingsHeaderButton.setOnClickListener(v -> showSection(SCREEN_SETTINGS));
        android.widget.FrameLayout.LayoutParams settingsLp = new android.widget.FrameLayout.LayoutParams(-2, dp(40));
        settingsLp.gravity = android.view.Gravity.END | android.view.Gravity.CENTER_VERTICAL; settingsLp.rightMargin = dp(10);
        header.addView(settingsHeaderButton, settingsLp);
        root.addView(header, new LinearLayout.LayoutParams(-1, dp(Math.max(56, Math.min(96, theme.appearance.get("header_height", theme.dimension("header_height", 88), 48, 150) - 20)))));

        // Content
        contentPanel = new LinearLayout(this); contentPanel.setOrientation(LinearLayout.VERTICAL);
        contentPanel.setBackground(theme.panelBackground()); contentPanel.setPadding(dp(10), dp(8), dp(10), dp(8));
        root.addView(contentPanel, new LinearLayout.LayoutParams(-1, 0, 1));

        // Hidden compat views used by existing code paths.
        detailsPanel = new LinearLayout(this);
        detailsArtwork = new android.widget.ImageView(this);
        launchSummary = new TextView(this);
        packActionsButton = new Button(this); packActionsButton.setVisibility(android.view.View.GONE);

        // Bottom action bar
        actionBar = new LinearLayout(this); actionBar.setOrientation(LinearLayout.HORIZONTAL);
        actionBar.setGravity(android.view.Gravity.CENTER_VERTICAL); actionBar.setBackground(theme.panelBackground());
        actionBar.setPadding(dp(10), dp(6), dp(10), dp(6));
        LinearLayout nameCol = new LinearLayout(this); nameCol.setOrientation(LinearLayout.VERTICAL);
        selectedNameLabel = theme.title("Select a game or game pack", 16); selectedNameLabel.setMaxLines(1); selectedNameLabel.setEllipsize(android.text.TextUtils.TruncateAt.END);
        selectedNameLabel.setPadding(dp(4), 0, dp(4), 0); nameCol.addView(selectedNameLabel);
        TextView selectedSub = theme.muted("Ready to play", 11); selectedSub.setPadding(dp(4), 0, dp(4), 0); selectedSub.setTag("selected_sub"); nameCol.addView(selectedSub);
        actionBar.addView(nameCol, new LinearLayout.LayoutParams(0, -2, 1));

        favouriteButton = new Button(this); favouriteButton.setText("★"); styleButton(favouriteButton, false);
        favouriteButton.setOnClickListener(v -> toggleSelectedFavourite());
        actionBar.addView(favouriteButton, new LinearLayout.LayoutParams(dp(52), dp(44)));

        optionsButton = new Button(this); optionsButton.setText("Options"); styleButton(optionsButton, false);
        optionsButton.setOnClickListener(v -> showSelectedOptions());
        LinearLayout.LayoutParams optLp = new LinearLayout.LayoutParams(-2, dp(44)); optLp.setMargins(dp(6), 0, dp(6), 0); actionBar.addView(optionsButton, optLp);

        Button playBar = new Button(this); playBar.setText("Play"); styleButton(playBar, true); playBar.setOnClickListener(v -> startSelectedGame());
        playBar.setMinWidth(dp(140)); actionBar.addView(playBar, new LinearLayout.LayoutParams(-2, dp(48)));
        play = playBar; playButtons.add(playBar);
        root.addView(actionBar, new LinearLayout.LayoutParams(-1, -2));

        TextView hints = label("A SELECT    B BACK    X MODS    Y OPTIONS    D-PAD NAVIGATE", 10);
        hints.setBackgroundColor(0xff332b25); if (theme.appearance.get("hints_visible", true)) root.addView(hints);

        contentPanel.addOnLayoutChangeListener((v, left, top2, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            if (right - left > 0 && right - left != oldRight - oldLeft && currentSection == SCREEN_LIBRARY) showSection(currentSection);
        });
        setContentView(root);
    }

    private void showSection(int section) {
        if (section != SCREEN_SETTINGS) section = SCREEN_LIBRARY;
        currentSection = section;
        if (actionBar != null) actionBar.setVisibility(section == SCREEN_SETTINGS ? android.view.View.GONE : android.view.View.VISIBLE);
        if (settingsHeaderButton != null) settingsHeaderButton.setVisibility(section == SCREEN_SETTINGS ? android.view.View.GONE : android.view.View.VISIBLE);
        contentPanel.removeAllViews();
        if (section == SCREEN_SETTINGS) {
            LinearLayout top = new LinearLayout(this); top.setOrientation(LinearLayout.HORIZONTAL); top.setGravity(android.view.Gravity.CENTER_VERTICAL);
            Button back = new Button(this); back.setText("← Library"); styleButton(back, false); back.setOnClickListener(v -> showSection(SCREEN_LIBRARY));
            top.addView(back, new LinearLayout.LayoutParams(-2, dp(42)));
            TextView heading = theme.title("SETTINGS", 22); heading.setPadding(dp(12), 0, 0, 0); top.addView(heading);
            contentPanel.addView(top);
            View sep = new View(this); sep.setBackgroundColor(UnboundTheme.BORDER_SOFT);
            LinearLayout.LayoutParams sepLp = new LinearLayout.LayoutParams(-1, Math.max(1, dp(1))); sepLp.setMargins(0, dp(8), 0, dp(8)); contentPanel.addView(sep, sepLp);
            ScrollView scroll = new ScrollView(this); contentPanel.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
            LinearLayout panel = new LinearLayout(this); panel.setOrientation(LinearLayout.VERTICAL); scroll.addView(panel);
            showSettingsScreen(panel);
            if (status.getParent() instanceof android.view.ViewGroup) ((android.view.ViewGroup)status.getParent()).removeView(status);
            status.setTextColor(UnboundTheme.TEXT_MUTED); status.setTextSize(theme.sp(12)); panel.addView(status);
            return;
        }

        // Library
        ScrollView scroll = new ScrollView(this); scroll.setFillViewport(false); contentPanel.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout panel = new LinearLayout(this); panel.setOrientation(LinearLayout.VERTICAL); scroll.addView(panel);
        showLibrary(panel);
        if (busy) {
            if (status.getParent() instanceof android.view.ViewGroup) ((android.view.ViewGroup)status.getParent()).removeView(status);
            status.setTextColor(UnboundTheme.TEXT_MUTED); status.setTextSize(theme.sp(12)); status.setPadding(0, dp(8), 0, 0); panel.addView(status);
            addButton(panel, cancel);
        }
    }

    private ArrayList<String> allTags() {
        java.util.LinkedHashSet<String> tags = new java.util.LinkedHashSet<>();
        for (ManagedGames.Game g : libraryGames) tags.addAll(libraryRepository.tags(g.hash));
        for (ManagedGames.Game g : games) for (GamePackLibrary.Pack p : libraryRepository.packsIfReady(g.hash)) tags.addAll(libraryRepository.tags(p.id));
        ArrayList<String> out = new ArrayList<>(tags); java.util.Collections.sort(out, String.CASE_INSENSITIVE_ORDER); return out;
    }

    private void showLibrary(LinearLayout panel) {
        final ScrollView parentScroll = panel.getParent() instanceof ScrollView ? (ScrollView) panel.getParent() : null;
        int panelWidth = contentPanel.getWidth(); if (panelWidth == 0) panelWidth = getResources().getDisplayMetrics().widthPixels;
        boolean wide = panelWidth >= dp(720);

        // Top row: search + view/size controls (and filters on wide screens)
        LinearLayout topRow = new LinearLayout(this); topRow.setOrientation(LinearLayout.HORIZONTAL); topRow.setGravity(android.view.Gravity.CENTER_VERTICAL);
        EditText librarySearch = new EditText(this); librarySearch.setSingleLine(true); librarySearch.setHint("Search games, packs, tags");
        librarySearch.setTextColor(UnboundTheme.TEXT); librarySearch.setHintTextColor(UnboundTheme.TEXT_MUTED);
        librarySearch.setBackground(theme.panelBackground()); librarySearch.setPadding(dp(12), dp(8), dp(12), dp(8));
        librarySearch.setText(libraryQuery);
        LinearLayout.LayoutParams searchLp = new LinearLayout.LayoutParams(0, dp(42), 1); searchLp.setMargins(0,0,dp(8),0);
        topRow.addView(librarySearch, searchLp);

        Button viewBtn = new Button(this); String[] viewNames = {"Grid", "List", "Carousel"};
        viewBtn.setText(viewNames[Math.max(0, Math.min(2, libraryViewMode))]); styleButton(viewBtn, false); viewBtn.setMinWidth(0); viewBtn.setMinimumWidth(0);
        viewBtn.setOnClickListener(v -> { libraryViewMode = (libraryViewMode + 1) % 3; libraryScrollY = parentScroll != null ? parentScroll.getScrollY() : 0; showSection(SCREEN_LIBRARY); });
        topRow.addView(viewBtn, new LinearLayout.LayoutParams(-2, dp(42)));
        Button sizeBtn = new Button(this); sizeBtn.setText("Art"); styleButton(sizeBtn, false); sizeBtn.setMinWidth(0); sizeBtn.setMinimumWidth(0);
        sizeBtn.setOnClickListener(v -> {
            String[] sizes = {"Small", "Medium", "Large"};
            int cur = theme.appearance.get("cover_size", theme.dimension("cover_size", 104), 64, 170);
            int idx = cur < 90 ? 0 : (cur < 130 ? 1 : 2);
            new AlertDialog.Builder(this).setTitle("Artwork size").setSingleChoiceItems(sizes, idx, (d, which) -> {
                int val = which == 0 ? 80 : (which == 1 ? 104 : 140);
                theme.appearance.put("cover_size", val); d.dismiss();
                libraryScrollY = parentScroll != null ? parentScroll.getScrollY() : 0; showSection(SCREEN_LIBRARY);
            }).setNegativeButton("Cancel", null).show();
        });
        LinearLayout.LayoutParams sizeLp = new LinearLayout.LayoutParams(-2, dp(42)); sizeLp.setMargins(dp(6),0,0,0); topRow.addView(sizeBtn, sizeLp);
        panel.addView(topRow);

        // Filters row (combined on wide by putting in topRow? we already added topRow; use second row for filters always for reliability/responsiveness)
        android.widget.HorizontalScrollView filterScroll = new android.widget.HorizontalScrollView(this);
        filterScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout filters = new LinearLayout(this); filters.setOrientation(LinearLayout.HORIZONTAL); filters.setGravity(android.view.Gravity.CENTER_VERTICAL);
        String[] filterLabels = {"All", "Games", "Game Packs", "Favourites", "Recently Played"};
        for (int i = 0; i < filterLabels.length; i++) {
            final int filter = i; Button button = new Button(this); button.setText(filterLabels[i]);
            styleButton(button, false); button.setTextSize(theme.sp(12)); button.setMinWidth(0); button.setMinimumWidth(0);
            boolean active = libraryFilter == i; button.setSelected(active);
            if (active) button.setBackground(theme.textured("button_selected", "textures/red", 0xff6c1c13, 6));
            button.setOnClickListener(v -> { libraryFilter = filter; libraryTag = ""; libraryScrollY = 0; showSection(SCREEN_LIBRARY); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, dp(40)); lp.setMargins(0,0,dp(6),0); filters.addView(button, lp);
        }
        // Tag collection filter
        ArrayList<String> tags = allTags();
        if (!tags.isEmpty()) {
            Button tagBtn = new Button(this); tagBtn.setText(libraryTag.isEmpty() ? "Tags" : "Tag: " + libraryTag);
            styleButton(tagBtn, false); tagBtn.setTextSize(theme.sp(12)); tagBtn.setMinWidth(0); tagBtn.setMinimumWidth(0);
            if (!libraryTag.isEmpty()) { tagBtn.setSelected(true); tagBtn.setBackground(theme.textured("button_selected", "textures/red", 0xff6c1c13, 6)); }
            tagBtn.setOnClickListener(v -> {
                ArrayList<String> opts = new ArrayList<>(); opts.add("All tags"); opts.addAll(tags);
                CharSequence[] items = opts.toArray(new CharSequence[0]);
                new AlertDialog.Builder(this).setTitle("Tag collection").setItems(items, (d, which) -> {
                    libraryTag = which == 0 ? "" : opts.get(which); libraryScrollY = 0; showSection(SCREEN_LIBRARY);
                }).setNegativeButton("Cancel", null).show();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, dp(40)); lp.setMargins(0,0,dp(6),0); filters.addView(tagBtn, lp);
        }
        filterScroll.addView(filters);
        LinearLayout.LayoutParams fsLp = new LinearLayout.LayoutParams(-1, -2); fsLp.setMargins(0, dp(8), 0, dp(10)); panel.addView(filterScroll, fsLp);

        if (games.isEmpty()) panel.addView(theme.muted("No games yet. Open Settings > Content Management to add games.", 14));
        gameCards.clear();
        HashMap<android.view.View, String> searchNames = new HashMap<>(), searchIds = new HashMap<>();
        int coverSize = theme.appearance.get("cover_size", theme.dimension("cover_size", 104), 64, 170);
        int cellWidth = dp(coverSize + 28) + dp(10);
        int available = Math.max(1, panelWidth - dp(20));
        int columns = libraryViewMode == 1 ? 1 : LauncherLayout.columns(available, cellWidth, theme.appearance.get("grid_columns", 0, 0, 5));

        android.view.ViewGroup itemsContainer;
        android.widget.GridLayout grid = null;
        LinearLayout list = null;
        android.widget.HorizontalScrollView carouselScroll = null;
        LinearLayout carouselRow = null;
        if (libraryViewMode == 2) {
            carouselScroll = new android.widget.HorizontalScrollView(this); carouselScroll.setHorizontalScrollBarEnabled(false);
            carouselRow = new LinearLayout(this); carouselRow.setOrientation(LinearLayout.HORIZONTAL); carouselRow.setPadding(0, dp(4), 0, dp(4));
            carouselScroll.addView(carouselRow); panel.addView(carouselScroll); itemsContainer = carouselRow;
        } else if (libraryViewMode == 1) {
            list = new LinearLayout(this); list.setOrientation(LinearLayout.VERTICAL); panel.addView(list); itemsContainer = list;
        } else {
            grid = new android.widget.GridLayout(this); grid.setColumnCount(Math.max(1, columns)); panel.addView(grid); itemsContainer = grid;
        }

        // Build entries
        class Entry { String name; String id; boolean isPack; ManagedGames.Game game; GamePackLibrary.Pack pack; boolean missingBase; String baseName; long lastPlayed; }
        ArrayList<Entry> entries = new ArrayList<>();
        for (ManagedGames.Game game : libraryGames) {
            if (!GamePackLibrary.shown(libraryFilter, false)) continue;
            if (libraryFilter == 3 && !libraryRepository.favourite(game.hash)) continue;
            if (libraryFilter == 4 && libraryRepository.lastPlayed(game.hash) == 0) continue;
            if (!libraryTag.isEmpty() && !libraryRepository.tags(game.hash).contains(libraryTag)) continue;
            if (!ContentCatalog.GAMES.equals(libraryRepository.classification(game.hash, ContentCatalog.GAMES))) continue;
            if (libraryRepository.isExcluded(ContentCatalog.GAMES, game.hash)) continue;
            Entry e = new Entry(); e.name = friendlyName("game", game, overrides.name("game", game.hash, game.wad.getName())); e.id = game.hash; e.game = game; e.lastPlayed = libraryRepository.lastPlayed(game.hash); entries.add(e);
        }
        if (GamePackLibrary.shown(libraryFilter, true)) {
            java.util.HashSet<String> knownBases = new java.util.HashSet<>();
            for (ManagedGames.Game game : games) knownBases.add(game.hash);
            for (ManagedGames.Game game : games) for (GamePackLibrary.Pack pack : libraryRepository.packsIfReady(game.hash)) {
                if (libraryFilter == 3 && !libraryRepository.favourite(pack.id)) continue;
                if (libraryFilter == 4 && libraryRepository.lastPlayed(pack.id) == 0) continue;
                if (!libraryTag.isEmpty() && !libraryRepository.tags(pack.id).contains(libraryTag)) continue;
                Entry e = new Entry(); e.name = pack.name; e.id = pack.id; e.isPack = true; e.game = game; e.pack = pack; e.lastPlayed = libraryRepository.lastPlayed(pack.id); entries.add(e);
            }
            for (String base : libraryRepository.packBaseIdsIfReady()) {
                if (knownBases.contains(base)) continue;
                for (GamePackLibrary.Pack pack : libraryRepository.packsIfReady(base)) {
                    if (libraryFilter == 3 && !libraryRepository.favourite(pack.id)) continue;
                    if (libraryFilter == 4 && libraryRepository.lastPlayed(pack.id) == 0) continue;
                    if (!libraryTag.isEmpty() && !libraryRepository.tags(pack.id).contains(libraryTag)) continue;
                    Entry e = new Entry(); e.name = pack.name; e.id = pack.id; e.isPack = true; e.pack = pack; e.missingBase = true; e.lastPlayed = libraryRepository.lastPlayed(pack.id); entries.add(e);
                }
            }
        }
        if (libraryFilter == 4) java.util.Collections.sort(entries, (a,b) -> Long.compare(b.lastPlayed, a.lastPlayed));
        else java.util.Collections.sort(entries, (a,b) -> { int c = a.name.compareToIgnoreCase(b.name); return c != 0 ? c : a.id.compareTo(b.id); });

        for (Entry entry : entries) {
            final Entry e = entry;
            boolean selected = e.isPack ? (e.game != null && gameId(e.game).equals(selectedId) && e.id.equals(selectedPackId)) : (selectedPackId == null && gameId(e.game).equals(selectedId));
            LinearLayout card = new LinearLayout(this); card.setOrientation(libraryViewMode == 1 ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
            card.setPadding(dp(6), dp(6), dp(6), dp(6)); card.setFocusable(true); card.setClickable(true); card.setBackground(cardBackground()); card.setSelected(selected);
            android.widget.ImageView image = new android.widget.ImageView(this);
            android.graphics.drawable.Drawable art;
            if (e.isPack) art = e.missingBase ? (overrides.get("pack", e.id) != null ? overrides.get("pack", e.id) : theme.asset("fallback", "icon")) : packArtwork(e.game, e.id);
            else art = contentArtwork("game", e.game, coverName(e.game));
            image.setImageDrawable(art); image.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP); image.setAdjustViewBounds(true);

            TextView name = label(((libraryRepository.favourite(e.id)) ? "★ " : "") + e.name, 13); name.setMaxLines(1); name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            String subText = e.isPack ? (e.missingBase ? "Base game unavailable" : (e.pack.supported ? "Game Pack · " + e.pack.mods.size() + " mods" : "Unsupported pack")) : "Game";
            TextView sub = theme.muted(subText, 11); sub.setMaxLines(1); sub.setEllipsize(android.text.TextUtils.TruncateAt.END);
            if (e.missingBase) sub.setTextColor(UnboundTheme.DANGER);
            if (e.isPack) card.setTag(sub);

            if (libraryViewMode == 1) {
                card.addView(image, new LinearLayout.LayoutParams(dp(Math.max(72, coverSize)), dp(Math.max(96, coverSize + 20))));
                LinearLayout textCol = new LinearLayout(this); textCol.setOrientation(LinearLayout.VERTICAL); textCol.setPadding(dp(10), dp(4), dp(4), dp(4));
                name.setTextSize(theme.sp(15)); textCol.addView(name); textCol.addView(sub);
                card.addView(textCol, new LinearLayout.LayoutParams(0, -2, 1));
                LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(-1, -2); rowLp.setMargins(0, dp(3), 0, dp(3)); itemsContainer.addView(card, rowLp);
            } else {
                card.addView(image, new LinearLayout.LayoutParams(-1, dp(coverSize + 20)));
                name.setPadding(0, dp(4), 0, 0); card.addView(name); card.addView(sub);
                android.widget.GridLayout.LayoutParams cell = new android.widget.GridLayout.LayoutParams(); cell.width = dp(coverSize + 28); cell.height = dp(coverSize + 74); cell.setMargins(dp(4), dp(4), dp(4), dp(4));
                if (libraryViewMode == 2) { LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(coverSize + 28), dp(coverSize + 74)); lp.setMargins(dp(4), dp(4), dp(4), dp(4)); itemsContainer.addView(card, lp); }
                else itemsContainer.addView(card, cell);
            }

            searchNames.put(card, e.name); searchIds.put(card, e.id);
            card.setContentDescription("Select " + e.name);
            card.setOnClickListener(v -> {
                if (busy) return;
                if (e.isPack && e.missingBase) {
                    new AlertDialog.Builder(this).setTitle(e.name).setMessage("The base game is unavailable. Reconnect or locate it in Settings > Content management; this pack and its saves are retained.")
                        .setNegativeButton("Close", null).setPositiveButton("Open settings", (dialog, which) -> showSection(SCREEN_SETTINGS)).show();
                    return;
                }
                libraryScrollY = parentScroll != null ? parentScroll.getScrollY() : 0;
                if (e.isPack) selectPack(e.game, e.id); else { selectGame(e.game); }
                for (android.view.View c : gameCards) c.setSelected(c == card);
            });
            card.setOnLongClickListener(v -> {
                if (busy) return true;
                if (e.isPack && e.missingBase) { card.performClick(); return true; }
                if (e.isPack) { selectPack(e.game, e.id); packActions(e.game, e.id); } else contentMenu("game", e.game);
                return true;
            });
            gameCards.add(card);
        }

        // Missing-mod indicator for visible packs (async)
        if (GamePackLibrary.shown(libraryFilter, true)) {
            final ArrayList<GamePackLibrary.Pack> visiblePacks = new ArrayList<>();
            final java.util.HashMap<String, TextView> packStatusViews = new java.util.HashMap<>();
            for (int i = 0; i < entries.size() && i < gameCards.size(); i++) {
                Entry e = entries.get(i);
                if (e.isPack && !e.missingBase && e.pack != null && e.pack.supported) {
                    visiblePacks.add(e.pack);
                    // subtitle is the last TextView child in the card/text column; find it by tag
                    android.view.View card = gameCards.get(i);
                    TextView sv = (TextView) card.getTag();
                    if (sv != null) packStatusViews.put(e.pack.base + "." + e.pack.id, sv);
                }
            }
            if (!visiblePacks.isEmpty()) background.execute(() -> {
                ArrayList<ManagedGames.Game> mods = libraryRepository.modInventory();
                final java.util.HashSet<String> availableMods = new java.util.HashSet<>();
                for (ManagedGames.Game mod : mods) if (mod.available) availableMods.add(modId(mod));
                runOnUiThread(() -> {
                    if (isDestroyed() || currentSection != SCREEN_LIBRARY) return;
                    for (GamePackLibrary.Pack pack : visiblePacks) {
                        if (!GamePackLibrary.missingMods(pack, availableMods).isEmpty()) {
                            TextView statusView = packStatusViews.get(pack.base + "." + pack.id);
                            if (statusView != null) { statusView.setText("Missing mod · needs attention"); statusView.setTextColor(0xffffc36a); }
                        }
                    }
                });
            });
        }

        Runnable filterCards = () -> {
            String query = librarySearch.getText().toString();
            for (android.view.View card : gameCards) {
                String id = searchIds.get(card);
                boolean match = id != null && LibraryMetadata.matches(query, searchNames.get(card), libraryRepository.tags(id));
                if (!libraryTag.isEmpty() && (id == null || !libraryRepository.tags(id).contains(libraryTag))) match = false;
                card.setVisibility(match ? android.view.View.VISIBLE : android.view.View.GONE);
            }
        };
        librarySearch.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence value, int start, int count, int after) { }
            public void onTextChanged(CharSequence value, int start, int before, int count) { libraryQuery = value.toString(); filterCards.run(); }
            public void afterTextChanged(android.text.Editable value) { }
        });
        filterCards.run();
        if (parentScroll != null) { final int y = libraryScrollY; parentScroll.post(() -> parentScroll.setScrollY(y)); }
    }

    private void packCard(LinearLayout panel, ManagedGames.Game game, String id, String name, String subtitle, boolean supported) {
        LinearLayout card = UiKit.sectionCard(this, theme); card.setOrientation(LinearLayout.HORIZONTAL); card.setGravity(android.view.Gravity.CENTER_VERTICAL);
        card.setFocusable(true); card.setClickable(true);
        boolean selected = id == null ? selectedPackId == null && gameId(game).equals(selectedId) : (id.equals(selectedPackId) && gameId(game).equals(selectedId));
        if (selected) card.setBackground(theme.rounded(UnboundTheme.CARD_RAISED, UnboundTheme.ACCENT, dp(2), dp(12)));
        android.widget.ImageView img = new android.widget.ImageView(this);
        img.setImageDrawable(id == null ? contentArtwork("game", game, coverName(game)) : packArtwork(game, id));
        img.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP); img.setAdjustViewBounds(true);
        card.addView(img, new LinearLayout.LayoutParams(dp(72), dp(96)));
        LinearLayout text = new LinearLayout(this); text.setOrientation(LinearLayout.VERTICAL); text.setPadding(dp(12), 0, dp(12), 0);
        TextView title = theme.title((id != null && libraryRepository.favourite(id) ? "★ " : "") + name, 16); text.addView(title);
        TextView sub = theme.muted(subtitle, 12); sub.setPadding(0, dp(4), 0, 0); text.addView(sub);
        if (id != null) text.addView(theme.muted("Tap to select. Actions to edit, duplicate, export, or delete.", 11));
        card.addView(text, new LinearLayout.LayoutParams(0, -2, 1));
        LinearLayout actions = new LinearLayout(this); actions.setOrientation(LinearLayout.VERTICAL);
        Button selectBtn = UiKit.actionButton(this, theme, selected ? "Selected" : "Select", !selected, v -> { if (id == null) { selectGame(game); } else { selectPack(game, id); } showSettingsSubscreen("Game Pack Builder", this::showPackBuilderSubscreen); });
        selectBtn.setEnabled(!busy); actions.addView(selectBtn, new LinearLayout.LayoutParams(dp(110), dp(40)));
        if (id != null) {
            Button more = UiKit.actionButton(this, theme, "Actions", false, v -> { selectPack(game, id); packActions(game, id); });
            LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(dp(110), dp(40)); mlp.setMargins(0, dp(8), 0, 0); actions.addView(more, mlp); more.setEnabled(!busy);
        }
        card.addView(actions);
        card.setOnClickListener(v -> { if (busy) return; if (id == null) selectGame(game); else selectPack(game, id); showSettingsSubscreen("Game Pack Builder", this::showPackBuilderSubscreen); });
        if (id != null) card.setOnLongClickListener(v -> { if (!busy) { selectPack(game, id); packActions(game, id); } return true; });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); lp.setMargins(0, dp(8), 0, 0); panel.addView(card, lp);
    }

    private void showSettingsScreen(LinearLayout panel) {
        panel.addView(theme.muted("Configure content, packs, controls, and appearance. Launch from the library.", 13));
        addSettingsSection(panel, "Content Management", "Games, mods, folders, and rescanning.", "Open", v -> showSettingsSubscreen("Content Management", this::showContentManagementSubscreen));
        addSettingsSection(panel, "Game Pack Builder", "Create and edit game packs with mods, load order, and settings.", "Open", v -> showSettingsSubscreen("Game Pack Builder", this::showPackBuilderSubscreen));
        addSettingsSection(panel, "Gameplay and Engine", "Gameplay, compatibility, and per-game or per-pack options.", "Open", v -> showProfileSettings());
        addSettingsSection(panel, "Graphics and Audio", "Video, audio, and performance options.", "Open", v -> showGraphicsAudioSettings());
        addSettingsSection(panel, "Touch Controls", "Touch layout, sensitivity, size, and aiming.", "Open", v -> showSettingsSubscreen("Touch Controls", this::showTouchControlsSubscreen));
        addSettingsSection(panel, "Controller Configuration", "Controller mapping, profiles, and diagnostics.", "Open", v -> showSettingsSubscreen("Controller Configuration", this::showControllerConfigSubscreen));
        addSettingsSection(panel, "Appearance", "Theme, artwork size, grid layout, and display preferences.", "Open", v -> showAppearance());
        addSettingsSection(panel, "Storage and Maintenance", "Storage, missing references, excluded content, repair, and diagnostics.", "Open", v -> showSettingsSubscreen("Storage and Maintenance", this::showStorageMaintenanceSubscreen));
        addSettingsSection(panel, "Backup and Restore", "Export or import game packs and settings backups.", "Open", v -> showSettingsSubscreen("Backup and Restore", this::showBackupRestoreSubscreen));
        addSettingsSection(panel, "About", "Version and project information.", "Open", v -> showSettingsSubscreen("About", this::showAboutSubscreen));
    }

    private interface Subscreen { void render(LinearLayout panel); }
    private void showSettingsSubscreen(String title, Subscreen screen) {
        contentPanel.removeAllViews();
        Button back = new Button(this); back.setText("← Back to Settings"); styleButton(back, false); back.setOnClickListener(v -> showSection(SCREEN_SETTINGS));
        contentPanel.addView(back, new LinearLayout.LayoutParams(-2, dp(42)));
        TextView heading = theme.title(title.toUpperCase(), 22); heading.setPadding(0, dp(8), 0, dp(4)); contentPanel.addView(heading);
        View sep = new View(this); sep.setBackgroundColor(UnboundTheme.BORDER_SOFT);
        LinearLayout.LayoutParams sepLp = new LinearLayout.LayoutParams(-1, Math.max(1, dp(1))); sepLp.setMargins(0, dp(8), 0, dp(8)); contentPanel.addView(sep, sepLp);
        ScrollView scroll = new ScrollView(this); contentPanel.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout panel = new LinearLayout(this); panel.setOrientation(LinearLayout.VERTICAL); scroll.addView(panel);
        screen.render(panel);
        if (status.getParent() instanceof android.view.ViewGroup) ((android.view.ViewGroup)status.getParent()).removeView(status);
        status.setTextColor(UnboundTheme.TEXT_MUTED); status.setTextSize(theme.sp(12)); panel.addView(status);
    }

    private void showContentManagementSubscreen(LinearLayout panel) {
        panel.addView(theme.muted("Original files are never deleted. Unbound stores references and only copies when needed.", 13));

        // Primary action: Rescan
        LinearLayout rescanRow = new LinearLayout(this); rescanRow.setOrientation(LinearLayout.HORIZONTAL); rescanRow.setGravity(android.view.Gravity.CENTER_VERTICAL);
        Button rescanBtn = UiKit.actionButton(this, theme, "Rescan content", true, v -> scanFolders(libraryRepository.foldersIfReady()));
        rescanBtn.setEnabled(!busy); rescanRow.addView(rescanBtn, new LinearLayout.LayoutParams(-2, dp(44)));
        TextView rescanHint = theme.muted("Scan registered folders for games and mods.", 12); rescanHint.setPadding(dp(12), 0, 0, 0);
        rescanRow.addView(rescanHint, new LinearLayout.LayoutParams(0, -2, 1));
        panel.addView(rescanRow);

        // Games
        LinearLayout gamesCard = UiKit.sectionCard(this, theme);
        gamesCard.addView(theme.title("Games", 18));
        gamesCard.addView(theme.muted("Installed base games available to play or use in packs.", 12));
        LinearLayout gameActions = new LinearLayout(this); gameActions.setOrientation(LinearLayout.HORIZONTAL);
        Button addGameFile = UiKit.actionButton(this, theme, "Add game file", false, v -> selectDocuments(SELECT_FILES));
        Button addGameFolder = UiKit.actionButton(this, theme, "Add game folder", false, v -> { Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE); intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION); try { startActivityForResult(intent, SELECT_FOLDER); } catch (Exception e) { showGames("Cannot open folder picker: " + message(e)); } });
        for (Button b : new Button[]{addGameFile, addGameFolder}) { b.setEnabled(!busy); LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, dp(42)); lp.setMargins(0, dp(8), dp(8), dp(8)); gameActions.addView(b, lp); }
        gamesCard.addView(gameActions);
        ArrayList<ManagedGames.Game> gameItems = new ArrayList<>();
        for (ManagedGames.Game g : libraryRepository.inventory()) if (ContentCatalog.GAMES.equals(libraryRepository.classification(g.hash, ContentCatalog.GAMES))) gameItems.add(g);
        addInventoryCategory(gamesCard, "Games", gameItems, "game");
        panel.addView(gamesCard);

        // Mods
        LinearLayout modsCard = UiKit.sectionCard(this, theme);
        modsCard.addView(theme.title("Mods", 18));
        modsCard.addView(theme.muted("Installed mods that can be added to game packs.", 12));
        LinearLayout modActions = new LinearLayout(this); modActions.setOrientation(LinearLayout.HORIZONTAL);
        Button addModFile = UiKit.actionButton(this, theme, "Add mod file", false, v -> selectDocuments(SELECT_MODS));
        Button addModFolder = UiKit.actionButton(this, theme, "Add mod folder", false, v -> { Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE); intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION); try { startActivityForResult(intent, SELECT_MOD_FOLDER); } catch (Exception e) { showGames("Cannot open folder picker: " + message(e)); } });
        for (Button b : new Button[]{addModFile, addModFolder}) { b.setEnabled(!busy); LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, dp(42)); lp.setMargins(0, dp(8), dp(8), dp(8)); modActions.addView(b, lp); }
        modsCard.addView(modActions);
        addInventoryCategory(modsCard, "Mods", libraryRepository.modInventory(), "mod");
        panel.addView(modsCard);

        // Folders
        LinearLayout foldersCard = UiKit.sectionCard(this, theme);
        foldersCard.addView(theme.title("Folders", 18));
        foldersCard.addView(theme.muted("Registered content locations. Unbound references these folders; originals stay in place.", 12));
        LinearLayout folderActions = new LinearLayout(this); folderActions.setOrientation(LinearLayout.HORIZONTAL);
        Button addFolder = UiKit.actionButton(this, theme, "Add folder", false, v -> { Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE); intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION); try { startActivityForResult(intent, SELECT_FOLDER); } catch (Exception e) { showGames("Cannot open folder picker: " + message(e)); } });
        Button manageFoldersBtn = UiKit.actionButton(this, theme, "Manage folders", false, v -> manageFolders());
        for (Button b : new Button[]{addFolder, manageFoldersBtn}) { b.setEnabled(!busy); LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, dp(42)); lp.setMargins(0, dp(8), dp(8), 0); folderActions.addView(b, lp); }
        foldersCard.addView(folderActions);
        // Show folder list summary
        ArrayList<ContentCatalog.Folder> folderDetails = libraryRepository.folderDetailsIfReady();
        if (folderDetails.isEmpty()) foldersCard.addView(theme.muted("No folders registered yet.", 12));
        else {
            int shown = 0;
            for (ContentCatalog.Folder f : folderDetails) {
                if (shown++ >= 8) { foldersCard.addView(theme.muted((folderDetails.size() - 8) + " more folder(s)...", 11)); break; }
                String label = f.uri.getLastPathSegment(); if (label == null || label.isEmpty()) label = f.uri.toString();
                TextView row = theme.muted((f.available ? "• " : "• [Unavailable] ") + label, 12);
                row.setPadding(0, dp(2), 0, 0); foldersCard.addView(row);
            }
        }
        panel.addView(foldersCard);

        TextView maint = theme.muted("Storage, duplicates, missing references, excluded content, and diagnostics are in Storage and Maintenance.", 12);
        maint.setPadding(dp(4), dp(8), dp(4), 0); panel.addView(maint);
    }

    private void addInventoryCategory(LinearLayout panel, String title, ArrayList<ManagedGames.Game> items, String kind) {
        if (items.isEmpty()) { panel.addView(theme.muted("No " + title.toLowerCase() + " found.", 12)); return; }
        int shown = 0;
        for (ManagedGames.Game item : items) {
            if (shown++ >= 12) { panel.addView(theme.muted((items.size() - 12) + " more...", 11)); break; }
            LinearLayout row = new LinearLayout(this); row.setOrientation(LinearLayout.HORIZONTAL); row.setGravity(android.view.Gravity.CENTER_VERTICAL);
            row.setPadding(0, dp(4), 0, dp(4));
            String name = overrides.name(kind, item.hash, item.wad.getName());
            if ("game".equals(kind)) name = friendlyName(kind, item, name);
            TextView label = theme.label(name, 13); label.setMaxLines(1); label.setEllipsize(android.text.TextUtils.TruncateAt.END);
            row.addView(label, new LinearLayout.LayoutParams(0, -2, 1));
            TextView state = theme.muted(item.available ? "Available" : "Missing", 11);
            if (!item.available) state.setTextColor(UnboundTheme.DANGER);
            row.addView(state, new LinearLayout.LayoutParams(-2, -2));
            row.setOnClickListener(v -> contentMenu(kind, item));
            row.setFocusable(true); row.setClickable(true);
            panel.addView(row);
        }
        panel.addView(theme.muted("Tap an item to rename, tag, change artwork, or manage it.", 11));
    }

    private void showPackBuilderSubscreen(LinearLayout panel) {
        panel.addView(theme.muted("A game pack saves a base game, mods, load order, and settings. Launch it directly from the library.", 13));
        ManagedGames.Game game = selectedGame();
        LinearLayout top = new LinearLayout(this); top.setOrientation(LinearLayout.HORIZONTAL); top.setGravity(android.view.Gravity.CENTER_VERTICAL);
        Button chooseBase = UiKit.actionButton(this, theme, "Choose base game", false, v -> {
            ArrayList<ManagedGames.Game> selectableGames = visibleGames();
            CharSequence[] names = new CharSequence[selectableGames.size()];
            for (int i = 0; i < selectableGames.size(); i++) names[i] = overrides.name("game", selectableGames.get(i).hash, selectableGames.get(i).wad.getName());
            new AlertDialog.Builder(this).setTitle("Choose base game").setItems(names, (dialog, which) -> { selectGame(selectableGames.get(which)); showSettingsSubscreen("Game Pack Builder", this::showPackBuilderSubscreen); }).setNegativeButton("Cancel", null).show();
        });
        Button newPack = UiKit.actionButton(this, theme, "Create game pack", true, v -> openPackBuilder(selectedGame(), null));
        Button importPack = UiKit.actionButton(this, theme, "Import manifest", false, v -> {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            try { startActivityForResult(intent, IMPORT_PACK); } catch (Exception e) { showGames("Cannot import manifest: " + message(e)); }
        });
        for (Button b : new Button[]{chooseBase, newPack, importPack}) { LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, dp(42)); lp.setMargins(0,0,dp(8),0); top.addView(b, lp); b.setEnabled(!busy); }
        newPack.setEnabled(!busy && game != null); chooseBase.setEnabled(!busy && !visibleGames().isEmpty());
        panel.addView(top);

        if (game == null) { panel.addView(theme.muted("Choose a base game to create or manage packs.", 14)); return; }
        TextView base = theme.title("Base game: " + friendlyName("game", game, overrides.name("game", game.hash, game.wad.getName())), 17);
        base.setPadding(0, dp(12), 0, dp(4)); panel.addView(base);
        panel.addView(theme.muted("Saved packs appear in the library and launch with their saved configuration.", 12));

        ArrayList<GamePackLibrary.Pack> packs = libraryRepository.packsIfReady(game.hash);
        packCard(panel, game, null, "Default profile", "Base game profile (no pack)", true);
        for (GamePackLibrary.Pack pack : packs) {
            String status = !pack.supported ? "Unsupported pack version" : ("Pack · " + pack.mods.size() + " mod(s)");
            packCard(panel, game, pack.id, pack.name, status, pack.supported);
        }
        if (packs.isEmpty()) panel.addView(theme.muted("No packs yet. Use Create game pack to build one.", 13));
    }

    private void maybeReopenPackBuilder() {
        if (pendingBuilderBase == null) return;
        String base = pendingBuilderBase; String name = pendingBuilderName; ArrayList<String> mods = pendingBuilderMods;
        String packId = pendingBuilderPackId; boolean editing = pendingBuilderEditing;
        pendingBuilderBase = null; pendingBuilderName = null; pendingBuilderMods = null; pendingBuilderPackId = null; pendingBuilderEditing = false;
        ManagedGames.Game game = null;
        for (ManagedGames.Game g : games) if (gameId(g).equals(base)) { game = g; break; }
        if (game == null) { showGames("Imported content, but the base game for the pack builder is unavailable."); return; }
        openPackBuilder(game, packId, name, mods);
    }

    private void openPackBuilder(ManagedGames.Game game, String existingPackId) {
        openPackBuilder(game, existingPackId, null, null);
    }
    private void openPackBuilder(ManagedGames.Game game, String existingPackId, String presetName, ArrayList<String> presetMods) {
        if (game == null) { showGames("Choose a base game first."); return; }
        final boolean editing = existingPackId != null && !existingPackId.isEmpty();
        final String packId = editing ? existingPackId : GamePackLibrary.newPackId();
        final EditText nameInput = new EditText(this); nameInput.setSingleLine(true);
        nameInput.setText(presetName != null ? presetName : (editing ? packStore.name(gameId(game), packId) : ""));
        nameInput.setHint("Game pack name");
        final ArrayList<ManagedGames.Game> mods = libraryRepository.modInventory();
        final ArrayList<String> selectedMods = new ArrayList<>(presetMods != null ? presetMods : (editing ? packStore.mods(gameId(game), packId) : selectedMods(game)));
        final boolean[] enabled = new boolean[mods.size()];
        for (int i = 0; i < mods.size(); i++) enabled[i] = selectedMods.contains(modId(mods.get(i)));
        final String[] modNames = new String[mods.size()];
        for (int i = 0; i < mods.size(); i++) modNames[i] = overrides.name("mod", mods.get(i).hash, mods.get(i).wad.getName());

        ScrollView scroll = new ScrollView(this);
        LinearLayout root = new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL); root.setPadding(dp(16), dp(12), dp(16), dp(12));
        root.addView(theme.title(editing ? "Edit game pack" : "Create game pack", 20));
        root.addView(theme.muted("Base game: " + friendlyName("game", game, overrides.name("game", game.hash, game.wad.getName())), 13));
        root.addView(theme.label("Name", 13)); root.addView(nameInput);
        root.addView(theme.label("Mods (select then arrange order)", 13));
        LinearLayout modList = new LinearLayout(this); modList.setOrientation(LinearLayout.VERTICAL);
        root.addView(modList);
        Runnable renderMods = () -> {
            modList.removeAllViews();
            // Selected mods in order
            if (!selectedMods.isEmpty()) {
                modList.addView(theme.muted("Load order (top loads first):", 12));
                for (int idx = 0; idx < selectedMods.size(); idx++) {
                    final int pos = idx; final String modId = selectedMods.get(idx);
                    ManagedGames.Game mod = null; for (ManagedGames.Game m : mods) if (modId(m).equals(modId)) { mod = m; break; }
                    String label = mod != null ? overrides.name("mod", mod.hash, mod.wad.getName()) : ("Missing mod: " + modId);
                    LinearLayout row = new LinearLayout(this); row.setOrientation(LinearLayout.HORIZONTAL); row.setGravity(android.view.Gravity.CENTER_VERTICAL);
                    TextView t = theme.label((pos+1) + ". " + label, 13); t.setMaxLines(1); t.setEllipsize(android.text.TextUtils.TruncateAt.END);
                    row.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
                    Button up = UiKit.actionButton(this, theme, "Up", false, v -> { if (pos > 0) { String tmp = selectedMods.get(pos-1); selectedMods.set(pos-1, selectedMods.get(pos)); selectedMods.set(pos, tmp); } });
                    Button down = UiKit.actionButton(this, theme, "Down", false, v -> { if (pos < selectedMods.size()-1) { String tmp = selectedMods.get(pos+1); selectedMods.set(pos+1, selectedMods.get(pos)); selectedMods.set(pos, tmp); } });
                    Button remove = UiKit.actionButton(this, theme, "Remove", false, v -> { selectedMods.remove(modId); });
                    for (Button b : new Button[]{up,down,remove}) { LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, dp(36)); lp.setMargins(dp(4),0,0,0); row.addView(b, lp); }
                    modList.addView(row);
                }
            } else {
                modList.addView(theme.muted("No mods selected. The pack will launch the base game only.", 12));
            }
            Button addMods = UiKit.actionButton(this, theme, "Add / select mods", false, v -> {
                boolean[] checked = new boolean[mods.size()];
                for (int i = 0; i < mods.size(); i++) checked[i] = selectedMods.contains(modId(mods.get(i)));
                new AlertDialog.Builder(this).setTitle("Select mods").setMultiChoiceItems(modNames, checked, (d, which, isChecked) -> checked[which] = isChecked)
                    .setNeutralButton("Import mod file", (d, w) -> { selectDocuments(SELECT_MODS); showGames("Import started. Reopen the pack builder after import completes."); })
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Apply", (d, w) -> {
                        // Keep existing order for already selected, append newly selected.
                        ArrayList<String> next = new ArrayList<>();
                        for (String id : selectedMods) { for (int i=0;i<mods.size();i++) if (modId(mods.get(i)).equals(id) && checked[i]) { next.add(id); break; } }
                        for (int i=0;i<mods.size();i++) { String id = modId(mods.get(i)); if (checked[i] && !next.contains(id)) next.add(id); }
                        selectedMods.clear(); selectedMods.addAll(next);
                    }).show();
                // Re-render after dialog dismiss via post
                modList.postDelayed((Runnable) () -> { /* no-op; Apply triggers on dismiss */ }, 0);
            });
            // Re-render when dialog closes by re-showing builder is disruptive; use a refresh button.
            LinearLayout addRow = new LinearLayout(this); addRow.setOrientation(LinearLayout.HORIZONTAL);
            Button refresh = UiKit.actionButton(this, theme, "Refresh list", false, v -> { /* rerender */ });
            addRow.addView(addMods, new LinearLayout.LayoutParams(-2, dp(40)));
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-2, dp(40)); rlp.setMargins(dp(8),0,0,0); addRow.addView(refresh, rlp);
            modList.addView(addRow);
        };
        // Need renderMods to be callable after addMods apply; easiest to rebuild dialog. Simpler: use a mutable holder.
        final Runnable[] renderHolder = new Runnable[1];
        renderHolder[0] = () -> {
            modList.removeAllViews();
            if (!selectedMods.isEmpty()) {
                modList.addView(theme.muted("Load order (top loads first):", 12));
                for (int idx = 0; idx < selectedMods.size(); idx++) {
                    final int pos = idx; final String modId = selectedMods.get(idx);
                    ManagedGames.Game mod = null; for (ManagedGames.Game m : mods) if (modId(m).equals(modId)) { mod = m; break; }
                    String label = mod != null ? overrides.name("mod", mod.hash, mod.wad.getName()) : ("Missing mod: " + modId);
                    LinearLayout row = new LinearLayout(this); row.setOrientation(LinearLayout.HORIZONTAL); row.setGravity(android.view.Gravity.CENTER_VERTICAL);
                    TextView t = theme.label((pos+1) + ". " + label, 13); t.setMaxLines(1); t.setEllipsize(android.text.TextUtils.TruncateAt.END);
                    if (mod == null) t.setTextColor(0xffffc36a);
                    row.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
                    Button up = UiKit.actionButton(this, theme, "Up", false, v -> { if (pos > 0) { java.util.Collections.swap(selectedMods, pos-1, pos); renderHolder[0].run(); } });
                    Button down = UiKit.actionButton(this, theme, "Down", false, v -> { if (pos < selectedMods.size()-1) { java.util.Collections.swap(selectedMods, pos+1, pos); renderHolder[0].run(); } });
                    Button remove = UiKit.actionButton(this, theme, "Remove", false, v -> { selectedMods.remove(modId); renderHolder[0].run(); });
                    for (Button b : new Button[]{up,down,remove}) { LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, dp(36)); lp.setMargins(dp(4),0,0,0); row.addView(b, lp); }
                    modList.addView(row);
                }
            } else {
                modList.addView(theme.muted("No mods selected. The pack will launch the base game only.", 12));
            }
            Button addMods = UiKit.actionButton(this, theme, "Add / select mods", false, v -> {
                boolean[] checked = new boolean[mods.size()];
                for (int i = 0; i < mods.size(); i++) checked[i] = selectedMods.contains(modId(mods.get(i)));
                new AlertDialog.Builder(this).setTitle("Select mods").setMultiChoiceItems(modNames, checked, (d, which, isChecked) -> checked[which] = isChecked)
                    .setNeutralButton("Import mod file", (d, w) -> {
                        pendingBuilderPackId = editing ? packId : null;
                        pendingBuilderName = nameInput.getText().toString().trim();
                        pendingBuilderMods = new ArrayList<>(selectedMods);
                        pendingBuilderBase = gameId(game);
                        pendingBuilderEditing = editing;
                        selectDocuments(SELECT_MODS);
                        showGames("Import started. The pack builder will reopen after import.");
                    })
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Apply", (d, w) -> {
                        ArrayList<String> next = new ArrayList<>();
                        for (String id : selectedMods) { for (int i=0;i<mods.size();i++) if (modId(mods.get(i)).equals(id) && checked[i]) { next.add(id); break; } }
                        for (int i=0;i<mods.size();i++) { String id2 = modId(mods.get(i)); if (checked[i] && !next.contains(id2)) next.add(id2); }
                        selectedMods.clear(); selectedMods.addAll(next); renderHolder[0].run();
                    }).show();
            });
            modList.addView(addMods);
        };
        renderHolder[0].run();

        root.addView(theme.muted("Pack-specific options (gameplay/engine/controls/artwork/tags) can be adjusted after saving via Options or Configure.", 12));
        scroll.addView(root);
        AlertDialog dialog = new AlertDialog.Builder(this).setView(scroll)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Save pack", null).create();
        dialog.setOnShowListener(di -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String name = nameInput.getText().toString().trim();
            if (name.isEmpty()) { nameInput.setError("Name required"); showGames("Pack name is required."); return; }
            java.util.HashSet<String> availableMods = new java.util.HashSet<>();
            for (ManagedGames.Game m : mods) if (m.available) availableMods.add(modId(m));
            ArrayList<String> missing = new ArrayList<>();
            for (String id : selectedMods) if (!availableMods.contains(id)) missing.add(id);
            if (!missing.isEmpty()) {
                new AlertDialog.Builder(this).setTitle("Missing mods").setMessage("Some selected mods are missing:\n" + android.text.TextUtils.join("\n", missing) + "\n\nSave anyway? The pack will be kept and can be fixed later.")
                    .setNegativeButton("Cancel", null).setPositiveButton("Save anyway", (dd, ww) -> { if (savePackFromBuilder(game, packId, name, selectedMods, editing)) dialog.dismiss(); }).show();
                return;
            }
            if (savePackFromBuilder(game, packId, name, selectedMods, editing)) dialog.dismiss();
        }));
        dialog.show();
    }

    private boolean savePackFromBuilder(ManagedGames.Game game, String packId, String name, ArrayList<String> mods, boolean editing) {
        try {
            String base = gameId(game);
            if (editing) {
                packStore.renameOrDuplicate(base, packId, packId, name, false, ModSelection.encode(mods), System.currentTimeMillis());
                packStore.saveMods(base, packId, mods, System.currentTimeMillis());
            } else {
                packStore.create(base, packId, name, System.currentTimeMillis());
                packStore.saveMods(base, packId, mods, System.currentTimeMillis());
            }
            libraryFilter = 0; libraryQuery = ""; libraryTag = ""; libraryScrollY = 0;
            selectPack(game, packId);
            currentSection = SCREEN_LIBRARY;
            refreshPacks(editing ? "Pack updated." : "Pack created.");
            return true;
        } catch (Exception e) {
            showGames("Cannot save game pack: " + message(e));
            return false;
        }
    }

    private void showTouchControlsSubscreen(LinearLayout panel) {
        addSettingsSection(panel, "Aiming mode", "Classic (Doom original) or Freelook. Can be set globally or per game/pack.", "Open", v -> showProfileSettings());
        addSettingsSection(panel, "Touch controls", "Sensitivity, opacity, size, floating stick, and aiming options.", "Open", v -> showTouchSettings());
        addSettingsSection(panel, "Touch layout editor", "Position controls visually, adjust size/opacity, preview changes.", "Open", v -> showTouchLayout());
    }

    private void showControllerConfigSubscreen(LinearLayout panel) {
        addSettingsSection(panel, "Controller mapping", "Physical controller bindings, presets, and per-profile assignment.", "Open", v -> { ManagedGames.Game game = selectedGame(); showPhysicalController(game == null ? getPreferences(MODE_PRIVATE) : activeControllerProfile(game)); });
        addSettingsSection(panel, "Controller diagnostics", "Check connected controller input and bindings.", "Open", v -> showPhysicalDiagnostic());
    }

    private void showStorageMaintenanceSubscreen(LinearLayout panel) {
        addSettingsSection(panel, "Storage and duplicates", "Local copies, storage use, and safe cleanup. Original files are kept.", "Open", v -> showStorageManagement());
        addSettingsSection(panel, "Missing references", "Remove unavailable catalogue references. Original files are never deleted.", "Remove", v -> new AlertDialog.Builder(this).setTitle("Remove missing references?")
            .setMessage("Only unavailable catalogue references will be removed. Original files will never be deleted. Packs that reference them may need content reconnected.")
            .setNegativeButton("Cancel", null).setPositiveButton("Remove", (d, w) -> updateLibrary(() -> libraryRepository.removeMissingReferences(), "Missing references removed. Original files were retained.")).show());
        addSettingsSection(panel, "Restore excluded content", "Restore items previously removed from the library view.", "Open", v -> showExcludedContent());
        addSettingsSection(panel, "Inventory repair / rescan", "Rescan folders and refresh the catalogue.", "Rescan", v -> scanFolders(libraryRepository.foldersIfReady()));
        addSettingsSection(panel, "Diagnostics", "Controller diagnostic and basic status.", "Open", v -> showPhysicalDiagnostic());
    }

    private void showBackupRestoreSubscreen(LinearLayout panel) {
        panel.addView(theme.muted("Back up and restore game packs. Original game files are not moved or deleted.", 13));
        addSettingsSection(panel, "Export game pack manifest", "Save a selected pack's manifest to a file.", "Export", v -> exportPack());
        addSettingsSection(panel, "Import game pack manifest", "Import a pack manifest into the selected base game.", "Import", v -> {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            try { startActivityForResult(intent, IMPORT_PACK); } catch (Exception e) { showGames("Cannot import manifest: " + message(e)); }
        });
        LinearLayout note = UiKit.sectionCard(this, theme);
        note.addView(theme.title("Backups", 16));
        note.addView(theme.muted("Custom artwork is stored in app-managed storage and included when exporting supported pack data. Full app-data backup/restore uses Android backup where available.", 12));
        panel.addView(note);
    }

    private void showAboutSubscreen(LinearLayout panel) {
        LinearLayout card = UiKit.sectionCard(this, theme);
        android.widget.ImageView logo = new android.widget.ImageView(this); logo.setImageDrawable(theme.asset("logo", "branding/logo"));
        logo.setAdjustViewBounds(true); logo.setScaleType(android.widget.ImageView.ScaleType.FIT_START);
        card.addView(logo, new LinearLayout.LayoutParams(dp(220), dp(72)));
        card.addView(theme.muted("A game launcher for classic games.", 14));
        card.addView(theme.muted("Powered by UZDoom.", 13));
        card.addView(theme.muted("Unbound manages references to your game files, mods, and packs without taking ownership of originals.", 12));
        panel.addView(card);
    }

    private void showGraphicsAudioSettings() { showProfileSettings(); }

    private void showControlsSubscreen(LinearLayout panel) {
        showTouchControlsSubscreen(panel);
        showControllerConfigSubscreen(panel);
    }

    private void showAdvancedSubscreen(LinearLayout panel) { showStorageMaintenanceSubscreen(panel); }

    private void addSettingsSection(LinearLayout panel, String title, String desc, String action, View.OnClickListener onClick) {
        LinearLayout card = UiKit.sectionCard(this, theme); card.setOrientation(LinearLayout.HORIZONTAL); card.setGravity(android.view.Gravity.CENTER_VERTICAL);
        LinearLayout text = new LinearLayout(this); text.setOrientation(LinearLayout.VERTICAL);
        text.addView(theme.title(title, 16)); TextView d = theme.muted(desc, 12); d.setPadding(0, dp(4), 0, 0); text.addView(d);
        card.addView(text, new LinearLayout.LayoutParams(0, -2, 1));
        Button b = UiKit.actionButton(this, theme, action, false, onClick); b.setEnabled(!busy);
        card.addView(b, new LinearLayout.LayoutParams(-2, dp(42)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); lp.setMargins(0, 0, 0, dp(10)); panel.addView(card, lp);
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
                    else if (code == android.view.KeyEvent.KEYCODE_BUTTON_B) { if (currentSection != SCREEN_LIBRARY) showSection(SCREEN_LIBRARY); else onBackPressed(); }
                    else if (code == android.view.KeyEvent.KEYCODE_BUTTON_X) selectMods();
                    else if (code == android.view.KeyEvent.KEYCODE_BUTTON_Y) { android.view.View focused = getCurrentFocus(); if (focused != null) focused.performLongClick(); }
                    else { int count = navigation.size(); if (count > 0) { int delta = code == android.view.KeyEvent.KEYCODE_BUTTON_L1 ? -1 : 1; showSection((currentSection + delta + count) % count); navigation.get(currentSection).requestFocus(); } }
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
            .setItems(new String[]{"Change artwork", "Change display name", "Restore default artwork", "Restore default name", "Content information", "Delete from Inventory", libraryRepository.favourite(game.hash) ? "Remove favourite" : "Add favourite", "Edit tags"}, (dialog, which) -> {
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
                else if (which == 5) confirmExclusion("game".equals(kind) ? ContentCatalog.GAMES : ContentCatalog.MODS, game.hash);
                else if (which == 6) toggleFavourite(game.hash);
                else editTags(game.hash);
            }).setNegativeButton("Cancel", null).show();
    }
    private void toggleFavourite(String id) {
        boolean value = !libraryRepository.favourite(id);
        updateLibrary(() -> libraryRepository.setFavourite(id, value), value ? "Added to favourites." : "Removed from favourites.");
    }
    private void editTags(String id) {
        EditText input = new EditText(this); input.setSingleLine(true);
        input.setText(android.text.TextUtils.join(", ", libraryRepository.tags(id)));
        new AlertDialog.Builder(this).setTitle("Tags (comma-separated)").setView(input)
            .setPositiveButton("Save", (dialog, which) -> {
                try {
                    ArrayList<String> tags = LibraryMetadata.parseTags(input.getText().toString());
                    updateLibrary(() -> libraryRepository.setTags(id, tags), "Tags saved.");
                } catch (IllegalArgumentException e) { showGames(message(e)); }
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
    private String friendlyName(String kind, ManagedGames.Game game, String current) {
        String raw = current != null ? current : "";
        String file = game.wad.getName();
        String lower = raw.toLowerCase(java.util.Locale.ROOT);
        String fileLower = file.toLowerCase(java.util.Locale.ROOT);
        if (lower.equals(fileLower) || raw.isEmpty()) {
            String base = file;
            int dot = base.lastIndexOf('.');
            if (dot > 0) base = base.substring(0, dot);
            String key = base.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9]", "");
            if ("doom2".equals(key)) return "Doom II";
            if ("doom".equals(key)) return "Doom";
            if ("plutonia".equals(key)) return "Final Doom: Plutonia";
            if ("tnt".equals(key)) return "Final Doom: TNT";
            if ("heretic".equals(key)) return "Heretic";
            if ("hexen".equals(key)) return "Hexen";
            if ("strife1".equals(key) || "strife".equals(key)) return "Strife";
            if ("chex".equals(key) || "chex3".equals(key)) return "Chex Quest";
            if ("hacx".equals(key)) return "Hacx";
            if ("freedoom1".equals(key)) return "Freedoom: Phase 1";
            if ("freedoom2".equals(key)) return "Freedoom: Phase 2";
            if ("freedm".equals(key)) return "FreeDM";
            base = base.replace('_', ' ').replace('-', ' ').trim();
            if (!base.isEmpty()) {
                String[] parts = base.split("\\s+");
                StringBuilder out = new StringBuilder();
                for (String p : parts) {
                    if (p.isEmpty()) continue;
                    if (out.length() > 0) out.append(' ');
                    out.append(Character.toUpperCase(p.charAt(0))).append(p.substring(1).toLowerCase(java.util.Locale.ROOT));
                }
                return out.toString();
            }
        }
        return raw.isEmpty() ? file : raw;
    }

    private void toggleSelectedFavourite() {
        if (busy) return;
        ManagedGames.Game game = selectedGame();
        if (game == null) return;
        String id = selectedPackId != null ? selectedPackId : gameId(game);
        toggleFavourite(id);
    }

    private void showSelectedOptions() {
        ManagedGames.Game game = selectedGame();
        if (game == null) { showGames("Select a game or game pack first."); return; }
        if (selectedPackId != null) { packActions(game, selectedPackId); return; }
        final String gid = gameId(game);
        ArrayList<String> items = new ArrayList<>(); ArrayList<Runnable> actions = new ArrayList<>();
        items.add("Play"); actions.add(this::startSelectedGame);
        items.add("Configure"); actions.add(this::showProfileSettings);
        items.add("Mods / load order"); actions.add(this::selectMods);
        items.add("Save as game pack"); actions.add(() -> editPackName(game, true, true));
        items.add("Artwork"); actions.add(() -> showArtworkDialog("game", gid, friendlyName("game", game, overrides.name("game", game.hash, game.wad.getName()))));
        items.add("Rename"); actions.add(() -> {
            EditText input = new EditText(this); input.setSingleLine(true); input.setText(overrides.name("game", game.hash, game.wad.getName()));
            new AlertDialog.Builder(this).setTitle("Display name").setView(input).setPositiveButton("Save", (d, w) -> { String name = input.getText().toString().trim(); if (name.isEmpty() || name.length() > 100 || name.chars().anyMatch(Character::isISOControl)) { showGames("Display name must be 1–100 characters."); return; } overrides.setName("game", game.hash, name); updateLaunchSummary(); showSection(currentSection); }).setNegativeButton("Cancel", null).show();
        });
        items.add("Manage tags"); actions.add(() -> editTags(gid));
        items.add(libraryRepository.favourite(gid) ? "Remove favourite" : "Add favourite"); actions.add(this::toggleSelectedFavourite);
        items.add("Reset configuration"); actions.add(() -> new AlertDialog.Builder(this).setTitle("Reset configuration?").setMessage("Reset profile settings for this game to defaults?")
            .setNegativeButton("Cancel", null).setPositiveButton("Reset", (d,w) -> { getPreferences(MODE_PRIVATE).edit().remove("options." + gid + ".configured").remove("options." + gid + ".master").remove("options." + gid + ".effects").remove("options." + gid + ".music").remove("options." + gid + ".fps").apply(); showGames("Configuration reset."); }).show());
        items.add("Remove from library"); actions.add(() -> confirmExclusion(ContentCatalog.GAMES, gid));
        CharSequence[] labels = items.toArray(new CharSequence[0]);
        new AlertDialog.Builder(this).setTitle(friendlyName("game", game, overrides.name("game", game.hash, game.wad.getName()))).setItems(labels, (d, which) -> actions.get(which).run()).setNegativeButton("Cancel", null).show();
    }

    private void showArtworkDialog(String kind, String hash, String title) {
        LinearLayout root = new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL); root.setPadding(dp(16), dp(12), dp(16), dp(12));
        android.widget.ImageView preview = new android.widget.ImageView(this); preview.setAdjustViewBounds(true); preview.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
        android.graphics.drawable.Drawable current = overrides.get(kind, hash);
        if (current == null && "game".equals(kind)) { ManagedGames.Game g = null; for (ManagedGames.Game gg : games) if (gg.hash.equals(hash)) { g = gg; break; } if (g != null) current = contentArtwork("game", g, coverName(g)); }
        if (current == null) current = theme.asset("fallback", "icon");
        preview.setImageDrawable(current);
        root.addView(preview, new LinearLayout.LayoutParams(-1, dp(220)));
        root.addView(theme.muted("PNG, JPEG or WebP. Artwork is scaled/cropped to fit without stretching.", 12));
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle("Artwork · " + title).setView(root)
            .setNegativeButton("Close", null)
            .setNeutralButton("Restore default", (d, w) -> { try { overrides.remove(kind, hash); if ("pack".equals(kind)) packStore.setArtwork(hash, "builtin"); showGames("Artwork restored."); updateLaunchSummary(); showSection(currentSection); } catch (Exception e) { showGames(message(e)); } })
            .setPositiveButton("Choose image", null).create();
        dialog.setOnShowListener(di -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            pendingArtworkKind = kind; pendingArtworkHash = hash;
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*");
            try { startActivityForResult(intent, SELECT_ARTWORK); dialog.dismiss(); } catch (Exception e) { pendingArtworkKind = null; pendingArtworkHash = null; showGames("Cannot open image picker: " + message(e)); }
        }));
        dialog.show();
    }

    private static String message(Exception e) { return e.getMessage() == null ? e.toString() : e.getMessage(); }
    private void showGames(String text) {
        if (status != null) status.setText(text);
        if (folder != null) folder.setEnabled(!busy); if (files != null) files.setEnabled(!busy);
        if (rescan != null) rescan.setEnabled(!busy && (!libraryRepository.foldersIfReady().isEmpty() ||
            !libraryRepository.entriesIfReady(ContentCatalog.GAMES).isEmpty() || !libraryRepository.entriesIfReady(ContentCatalog.MODS).isEmpty()));
        if (cancel != null) { cancel.setEnabled(busy && !cancelImport.get()); cancel.setVisibility(busy ? android.view.View.VISIBLE : android.view.View.GONE); }
        ManagedGames.Game selected = selectedGame();
        boolean canPlay = !busy && !libraryLoading && selected != null && selected.available && !selected.info.needsBase;
        if (play != null) play.setEnabled(canPlay);
        for (Button b : playButtons) if (b != null) b.setEnabled(canPlay);
        if (touchSettings != null) touchSettings.setEnabled(!busy); if (editLayout != null) editLayout.setEnabled(!busy);
        if (modImport != null) modImport.setEnabled(!busy); if (modSelect != null) modSelect.setEnabled(!busy && !libraryLoading && !games.isEmpty());
        if (packButton != null) packButton.setEnabled(!busy && !libraryLoading && !games.isEmpty()); if (profileSettings != null) profileSettings.setEnabled(!busy && !libraryLoading && !games.isEmpty());
        if (favouriteButton != null) favouriteButton.setEnabled(!busy && selected != null);
        if (optionsButton != null) optionsButton.setEnabled(!busy && selected != null);
        updateLaunchSummary();
    }
    private void updateLaunchSummary() {
        ManagedGames.Game game = selectedGame();
        String summary;
        if (game == null) {
            summary = "No game selected";
            if (selectedNameLabel != null) selectedNameLabel.setText("Select a game or game pack");
            if (favouriteButton != null) { favouriteButton.setEnabled(false); favouriteButton.setText("★"); }
            if (optionsButton != null) optionsButton.setEnabled(false);
            if (detailsArtwork != null) detailsArtwork.setImageDrawable(theme.asset("fallback", "icon"));
            if (packActionsButton != null) packActionsButton.setVisibility(android.view.View.GONE);
        } else {
            if (selectedPackId != null && !selectedPackId.equals(currentPack(game))) selectedPackId = null;
            String name = friendlyName("game", game, overrides.name("game", game.hash, game.wad.getName()));
            String pack = selectedPackId != null ? currentPackName(game) : "Base game";
            int modCount = selectedMods(game).size();
            String statusLine = !game.available ? "Missing / unavailable" : (game.info.needsBase ? "Needs base game data" : "Ready to play");
            String shownName = selectedPackId != null ? currentPackName(game) : name;
            if (selectedNameLabel != null) selectedNameLabel.setText(shownName);
            String favId = selectedPackId != null ? selectedPackId : gameId(game);
            if (favouriteButton != null) { favouriteButton.setEnabled(!busy); favouriteButton.setText(libraryRepository.favourite(favId) ? "★" : "☆"); }
            if (optionsButton != null) optionsButton.setEnabled(!busy);
            summary = shownName + "\n" + statusLine + " · " + modCount + " mod(s)";
            if (detailsArtwork != null) detailsArtwork.setImageDrawable(selectedPackId != null ? packArtwork(game, selectedPackId) : contentArtwork("game", game, coverName(game)));
            if (packActionsButton != null) packActionsButton.setVisibility(selectedPackId == null ? android.view.View.GONE : android.view.View.VISIBLE);
        }
        if (launchSummary != null) launchSummary.setText(summary);
        // Update subtitle tag if present.
        if (selectedNameLabel != null && selectedNameLabel.getParent() instanceof LinearLayout) {
            LinearLayout col = (LinearLayout) selectedNameLabel.getParent();
            for (int i = 0; i < col.getChildCount(); i++) {
                View v = col.getChildAt(i);
                if (v instanceof TextView && "selected_sub".equals(v.getTag())) { ((TextView) v).setText(summary.contains("\n") ? summary.substring(summary.indexOf('\n') + 1) : "Select a game or game pack"); break; }
            }
        }
    }

    private void refresh(String text) { refresh(text, null, true); }
    private void refresh(String text, Runnable afterRefresh) { refresh(text, afterRefresh, true); }
    private void refreshCatalogue(String text) { refresh(text, null, false); }
    private void refresh(String text, Runnable afterRefresh, boolean rescanManaged) {
        final long generation = ++libraryRefreshGeneration;
        ++packRefreshGeneration;
        final String selectedAtStart = selectedId;
        final java.util.HashSet<String> preserve = new java.util.HashSet<>();
        if (selectedAtStart != null) preserve.add(selectedAtStart);
        if (rescanManaged) libraryRepository.invalidate(); else libraryRepository.invalidateCatalogue();
        libraryLoading = true;
        showGames(text);
        background.execute(() -> {
            LibraryRepository.Snapshot snapshot = null;
            String error = null;
            try {
                preserve.addAll(libraryRepository.packBaseIds());
                snapshot = libraryRepository.games(preserve);
            }
            catch (RuntimeException e) { error = message(e); }
            final LibraryRepository.Snapshot loaded = snapshot;
            final String failure = error;
            runOnUiThread(() -> {
                if (isDestroyed() || generation != libraryRefreshGeneration) return;
                if (!java.util.Objects.equals(selectedAtStart, selectedId)) { refresh(text, afterRefresh, rescanManaged); return; }
                libraryLoading = false;
                if (failure != null) { showGames("Cannot refresh library: " + failure); return; }
                libraryGames.clear(); libraryGames.addAll(loaded.visible);
                games.clear(); games.addAll(loaded.available);
                ArrayList<String> available = new ArrayList<>();
                for (ManagedGames.Game game : (selectedPackId == null ? visibleGames() : games)) available.add(gameId(game));
                selectedId = LibrarySelection.reconcile(selectedId, available);
                showGames(text);
                if (contentPanel != null) showSection(currentSection);
                if (afterRefresh != null) afterRefresh.run();
                maybeReopenPackBuilder();
            });
        });
    }
    private void refreshPacks(String text) { refreshPacks(text, null); }
    private void refreshPacks(String text, Runnable afterRefresh) {
        final long generation = ++packRefreshGeneration;
        libraryRepository.invalidatePacks();
        background.execute(() -> {
            String error = null;
            try { libraryRepository.packBaseIds(); } catch (RuntimeException e) { error = message(e); }
            String failure = error;
            runOnUiThread(() -> {
                if (isDestroyed() || generation != packRefreshGeneration) return;
                showGames(failure == null ? text : "Cannot refresh packs: " + failure);
                if (contentPanel != null) showSection(currentSection);
                if (afterRefresh != null) afterRefresh.run();
            });
        });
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
        final android.os.CancellationSignal cancellation = new android.os.CancellationSignal();
        scanCancel = cancellation;
        busy = true; showGames("Registering files…");
        background.execute(() -> {
            LibraryRepository.RegistrationReport report = libraryRepository.registerDocuments(uris, category, cancellation);
            String result = report.cancelled ? "Registration cancelled; completed references were retained." :
                "Registered and fingerprinted " + report.registered + " file(s)." +
                    (report.errors.isEmpty() ? "" : "\n" + android.text.TextUtils.join("\n", report.errors));
            runOnUiThread(() -> { if (!isDestroyed()) { busy = false; scanCancel = null; refreshCatalogue(result); } });
        });
    }
    private ArrayList<ManagedGames.Game> visibleGames() {
        return new ArrayList<>(libraryGames);
    }
    private ArrayList<ManagedGames.Game> allMods() {
        java.util.HashSet<String> preserve = new java.util.HashSet<>();
        ManagedGames.Game game = selectedGame();
        if (game != null) for (String id : selectedMods(game)) {
            int slash = id.indexOf('/');
            if (slash > 0) preserve.add(id.substring(0, slash));
        }
        return android.os.Looper.myLooper() == android.os.Looper.getMainLooper() ?
            libraryRepository.modsIfReady(preserve, false) : libraryRepository.mods(preserve, false);
    }
    private ArrayList<ManagedGames.Game> visibleMods() {
        return android.os.Looper.myLooper() == android.os.Looper.getMainLooper() ?
            libraryRepository.modsIfReady(java.util.Collections.emptySet(), true) : libraryRepository.mods(java.util.Collections.emptySet(), true);
    }
    private void showStorageManagement() {
        if (busy) return;
        busy = true; showGames("Checking local storage…");
        background.execute(() -> {
            String error = null; LibraryRepository.StorageReport report = null;
            try { report = libraryRepository.storageReport(); }
            catch (RuntimeException e) { error = message(e); }
            LibraryRepository.StorageReport result = report; String failure = error;
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                busy = false;
                if (failure != null) { showGames("Cannot inspect local storage: " + failure); return; }
                showGames("Local storage ready."); showStorageManagement(result);
            });
        });
    }
    private void showStorageManagement(LibraryRepository.StorageReport report) {
        LinearLayout panel = new LinearLayout(this); panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(16), dp(8), dp(16), dp(8));
        panel.addView(label("Internal storage: " + android.text.format.Formatter.formatFileSize(this, report.totalBytes) +
            " total · " + android.text.format.Formatter.formatFileSize(this, report.usableBytes) + " available\n" +
            "Local resources: " + android.text.format.Formatter.formatFileSize(this, report.usedBytes), 14));
        panel.addView(label("Removing a local copy keeps its original library entry, source, profiles and saves.", 12));
        ArrayList<String> unused = new ArrayList<>(), all = new ArrayList<>();
        AlertDialog[] storageDialog = new AlertDialog[1];
        for (LibraryRepository.StorageItem item : report.items) {
            all.add(item.hash); if (!item.referenced) unused.add(item.hash);
            Button entry = new Button(this);
            String displayName = item.name;
            entry.setText(displayName + " · " + android.text.format.Formatter.formatFileSize(this, item.bytes) +
                (item.referenced ? "" : " · unused") + " · Remove");
            entry.setOnClickListener(v -> { storageDialog[0].dismiss(); confirmLocalRemoval("Remove local copy of " + displayName + "?", java.util.Collections.singletonList(item.hash)); });
            addButton(panel, entry);
        }
        if (report.items.isEmpty()) panel.addView(label("No local resource copies.", 14));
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
                background.execute(() -> {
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
                });
            }).show();
    }

    private void manageFolders() {
        if (busy) return;
        ArrayList<ContentCatalog.Folder> folders = libraryRepository.folderDetailsIfReady();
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
                            updateLibrary(() -> libraryRepository.removeFolder(folder.uri), "Folder reference removed. Original files were retained.");
                        }).show();
                }).setNegativeButton("Cancel", null).show();
        }).setNegativeButton("Close", null).show();
    }
    private void addSelectedFolder(Uri tree, String category) {
        ArrayList<ContentCatalog.Folder> unavailable = new ArrayList<>();
        for (ContentCatalog.Folder folder : libraryRepository.folderDetailsIfReady())
            if (category.equals(folder.category) && !folder.available) unavailable.add(folder);
        if (unavailable.isEmpty()) {
            registerFolder(tree, category, null);
            return;
        }

        CharSequence[] choices = new CharSequence[unavailable.size() + 1];
        for (int i = 0; i < unavailable.size(); i++)
            choices[i] = "Reconnect " + unavailable.get(i).uri;
        choices[unavailable.size()] = "Add as a separate folder";
        new AlertDialog.Builder(this).setTitle("Unavailable folders found")
            .setMessage("Reconnect one unavailable folder to this selection, or keep it as a separate location. Existing content references will be preserved.")
            .setItems(choices, (dialog, choice) -> {
                registerFolder(tree, category, choice == unavailable.size() ? null : unavailable.get(choice).uri);
            }).setNegativeButton("Cancel", null).show();
    }
    private void registerFolder(Uri tree, String category, Uri previous) {
        if (busy) return;
        busy = true; showGames("Registering folder…");
        background.execute(() -> {
            String error = null;
            try {
                libraryRepository.registerFolder(tree, category, previous);
            } catch (Exception e) { error = message(e); }
            String failure = error;
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                busy = false;
                if (failure != null) { showGames("Cannot register folder: " + failure); return; }
                ArrayList<Uri> one = new ArrayList<>(); one.add(tree); scanFolders(one);
            });
        });
    }
    private void showInventory(LinearLayout panel) {
        Button rescanAll = new Button(this); rescanAll.setText("Rescan All");
        rescanAll.setEnabled(!busy); rescanAll.setOnClickListener(v -> scanFolders(libraryRepository.foldersIfReady())); addButton(panel, rescanAll);
        Button folders = new Button(this); folders.setText("Manage Folders");
        folders.setEnabled(!busy); folders.setOnClickListener(v -> manageFolders()); addButton(panel, folders);
        Button excluded = new Button(this); excluded.setText("Restore Excluded Content");
        excluded.setEnabled(!busy); excluded.setOnClickListener(v -> showExcludedContent()); addButton(panel, excluded);
        Button bulk = new Button(this); bulk.setText("Select Inventory Entries");
        bulk.setEnabled(!busy); addButton(panel, bulk);
        Button repair = new Button(this); repair.setText("Repair Inventory");
        repair.setEnabled(!busy); repair.setOnClickListener(v -> scanFolders(libraryRepository.foldersIfReady())); addButton(panel, repair);
        Button removeMissing = new Button(this); removeMissing.setText("Remove Missing References");
        removeMissing.setEnabled(!busy); removeMissing.setOnClickListener(v ->
            new AlertDialog.Builder(this).setTitle("Remove missing references?")
                .setMessage("Only unavailable catalogue references will be removed. Original files will never be deleted. Packs that reference them may need content reconnected.")
                .setNegativeButton("Cancel", null).setPositiveButton("Remove", (d, w) -> {
                    updateLibrary(() -> libraryRepository.removeMissingReferences(), "Missing references removed. Original files were retained.");
                }).show());
        addButton(panel, removeMissing);

        ArrayList<ContentCatalog.Entry> entries = new ArrayList<>();
        entries.addAll(libraryRepository.entriesIfReady(ContentCatalog.GAMES));
        entries.addAll(libraryRepository.entriesIfReady(ContentCatalog.MODS));
        entries.addAll(libraryRepository.entriesIfReady(ContentCatalog.UNCLASSIFIED));
        entries.sort((a, b) -> Boolean.compare(b.available, a.available));
        ArrayList<ManagedGames.Game> localGames = libraryRepository.localGamesIfReady();
        ArrayList<ManagedGames.Game> localMods = libraryRepository.localModsIfReady();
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
            boolean hidden = libraryRepository.isExcluded(entry.category, entry.id);
            String assigned = libraryRepository.classification(entry.id, entry.category);
            if (!inventoryMatches(assigned, entry.name, entry.available, hidden, filter, query)) continue;
            String key = entry.fingerprint == null ? entry.id : entry.fingerprint;
            if (!shown.add(assigned + ":" + key)) continue;
            String state = entry.available ? "Available" : "Unavailable — missing or permission revoked";
            TextView row = label(classificationLabel(assigned) + " · " +
                entry.name + "\n" + state + (hidden ? " · excluded" : "") + " · " + libraryRepository.locationCount(entry.category, entry.id) + " location(s)", 13);
            row.setPadding(dp(8), dp(8), dp(8), dp(8));
            row.setOnClickListener(v -> { if (hidden) restoreEntry(entry.category, entry.id); else manageEntry(entry); });
            inventoryRows.addView(row);
        }
        for (String category : new String[]{ContentCatalog.GAMES, ContentCatalog.MODS}) {
            ArrayList<ManagedGames.Game> local = ContentCatalog.GAMES.equals(category) ? localGames : localMods;
            for (ManagedGames.Game item : local) {
                boolean hidden = libraryRepository.isExcluded(category, item.hash);
                String assigned = libraryRepository.classification(item.hash, category);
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
    private void updateLibrary(Runnable change, String success) {
        if (busy) return;
        busy = true; showGames("Updating inventory…");
        background.execute(() -> {
            String error = null;
            try { change.run(); } catch (RuntimeException e) { error = message(e); }
            final String failure = error;
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                busy = false;
                refreshCatalogue(failure == null ? success : "Cannot update inventory: " + failure);
            });
        });
    }
    private void chooseClassification(java.util.List<String> ids) {
        new AlertDialog.Builder(this).setTitle("Classify content")
            .setItems(new String[]{"Game", "Mod", "Unclassified"}, (d, which) -> {
                String category = new String[]{ContentCatalog.GAMES, ContentCatalog.MODS, ContentCatalog.UNCLASSIFIED}[which];
                updateLibrary(() -> libraryRepository.classify(ids, category), "Classification updated.");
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
        updateLibrary(() -> libraryRepository.setExcluded(category, id, false), "Entry restored.");
    }

    private void manageEntry(ContentCatalog.Entry entry) {
        String[] actions = {"View content locations", "Locate Missing File", "Delete from Inventory", "Change classification"};
        new AlertDialog.Builder(this).setTitle(entry.name).setItems(actions, (dialog, action) -> {
            if (action == 0) {
                ArrayList<String> locations = libraryRepository.locationsIfReady(entry.category, entry.id);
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
        int packReferences = libraryRepository.packReferenceCount(id, ContentCatalog.GAMES.equals(category));
        new AlertDialog.Builder(this).setTitle("Delete from Inventory?")
            .setMessage("Hide this entry from the inventory? The original file and its references will be retained. You can restore it later." +
                (packReferences > 0 ? " " + packReferences + " Game Pack(s) reference this content and remain available." : ""))
            .setNegativeButton("Cancel", null).setPositiveButton("Delete", (d, w) -> {
                updateLibrary(() -> libraryRepository.setExcluded(category, id, true), "Entry excluded. Original files and references were retained.");
            }).show();
    }

    private void showExcludedContent() {
        ArrayList<ContentCatalog.Entry> excluded = new ArrayList<>();
        for (String category : new String[]{ContentCatalog.GAMES, ContentCatalog.MODS, ContentCatalog.UNCLASSIFIED})
            for (ContentCatalog.Entry entry : libraryRepository.entriesIfReady(category))
                if (libraryRepository.isExcluded(category, entry.id)) excluded.add(entry);
        ArrayList<String> categories = new ArrayList<>(), ids = new ArrayList<>();
        ArrayList<CharSequence> labels = new ArrayList<>();
        for (ContentCatalog.Entry entry : excluded) {
            categories.add(entry.category); ids.add(entry.id);
            labels.add(classificationLabel(libraryRepository.classification(entry.id, entry.category)) + " · " + entry.name);
        }
        for (String category : new String[]{ContentCatalog.GAMES, ContentCatalog.MODS}) {
            ArrayList<ManagedGames.Game> local = ContentCatalog.GAMES.equals(category) ? libraryRepository.localGamesIfReady() : libraryRepository.localModsIfReady();
            for (ManagedGames.Game item : local) if (libraryRepository.isExcluded(category, item.hash)) {
                categories.add(category); ids.add(item.hash);
                labels.add((ContentCatalog.GAMES.equals(category) ? "Game · " : "Mod · ") + item.wad.getName() + " · local");
            }
        }
        if (labels.isEmpty()) { showGames("No excluded content."); return; }
        new AlertDialog.Builder(this).setTitle("Restore Excluded Content")
            .setItems(labels.toArray(new CharSequence[0]), (dialog, which) -> {
                updateLibrary(() -> libraryRepository.setExcluded(categories.get(which), ids.get(which), false), "Entry restored.");
            }).setNegativeButton("Close", null).show();
    }

    private void selectInventoryEntries(int filter, String query) {
        ArrayList<String> categories = new ArrayList<>(), ids = new ArrayList<>();
        ArrayList<CharSequence> labels = new ArrayList<>();
        for (String category : new String[]{ContentCatalog.GAMES, ContentCatalog.MODS, ContentCatalog.UNCLASSIFIED}) {
            for (ContentCatalog.Entry entry : libraryRepository.entriesIfReady(category)) {
                String assigned = libraryRepository.classification(entry.id, category);
                if (!inventoryMatches(assigned, entry.name, entry.available, libraryRepository.isExcluded(category, entry.id), filter, query)) continue;
                categories.add(category); ids.add(entry.id);
                labels.add(classificationLabel(assigned) + " · " + entry.name +
                    (libraryRepository.isExcluded(category, entry.id) ? " · excluded" : ""));
            }
            if (ContentCatalog.UNCLASSIFIED.equals(category)) continue;
            ArrayList<ManagedGames.Game> local = ContentCatalog.GAMES.equals(category) ? libraryRepository.localGamesIfReady() : libraryRepository.localModsIfReady();
            for (ManagedGames.Game item : local) {
                if (!inventoryMatches(libraryRepository.classification(item.hash, category), item.wad.getName(), item.available, libraryRepository.isExcluded(category, item.hash), filter, query)) continue;
                categories.add(category); ids.add(item.hash);
                labels.add((ContentCatalog.GAMES.equals(category) ? "Game · " : "Mod · ") + item.wad.getName() + " · local" +
                    (libraryRepository.isExcluded(category, item.hash) ? " · excluded" : ""));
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
                            updateLibrary(() -> libraryRepository.setExcludedBulk(chosenCategories, chosenIds, false), "Selected entries restored.");
                        } else if (action == 2) chooseClassification(chosenIds);
                        else new AlertDialog.Builder(this).setTitle("Delete selected entries?")
                            .setMessage("Hide " + chosenIds.size() + " selected entries? Original files, game packs and references are retained.")
                            .setNegativeButton("Cancel", null).setPositiveButton("Delete", (confirm, which) -> {
                                updateLibrary(() -> libraryRepository.setExcludedBulk(chosenCategories, chosenIds, true), "Selected entries excluded.");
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
        background.execute(() -> {
            LibraryRepository.ScanReport report = libraryRepository.scanFolders(folders, cancellation, (dirs, files) -> runOnUiThread(() -> {
                if (!isDestroyed()) status.setText("Scanning: " + dirs + " folders, " + files + " files");
            }));
            String result = report.cancelled ? "Scan cancelled; changes from completed folders were retained." :
                "Inventory scan — new " + report.added + ", updated " + report.updated + ", relocated " + report.relocated +
                ", duplicates " + report.duplicates + ", missing " + report.missing + ", inaccessible " + report.inaccessible +
                " (" + report.availableIndividuals + " individual documents available)." +
                (report.errors.isEmpty() ? "" : "\n" + android.text.TextUtils.join("\n", report.errors));
            runOnUiThread(() -> { if (!isDestroyed()) { busy = false; scanCancel = null; refresh(result); } });
        });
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
        ManagedGames.Game game = selectedGame();
        if (game == null) { showTouchSettings(getPreferences(MODE_PRIVATE), "Global defaults"); return; }
        String gameName = overrides.name("game", game.hash, game.wad.getName());
        String[] options = {"Global defaults", "This game/pack (" + gameName + ")"};
        new AlertDialog.Builder(this).setTitle("Touch controls").setItems(options, (d, which) -> {
            if (which == 0) showTouchSettings(getPreferences(MODE_PRIVATE), "Global defaults");
            else showTouchSettings(getSharedPreferences(assignedControllerProfileName(game, "gameplay"), MODE_PRIVATE), gameName);
        }).setNegativeButton("Cancel", null).show();
    }
    private void showTouchSettings(android.content.SharedPreferences prefs) { showTouchSettings(prefs, "Touch controls"); }
    private void showTouchSettings(android.content.SharedPreferences prefs, String profileLabel) {
        LinearLayout panel = new LinearLayout(this); panel.setOrientation(LinearLayout.VERTICAL);
        int pad = (int)(16 * getResources().getDisplayMetrics().density); panel.setPadding(pad, 0, pad, 0);
        TextView scope = theme.muted("Editing: " + profileLabel + ( "Global defaults".equals(profileLabel) ? " (applies to new/default profiles)" : " (per-game/pack override)") , 12);
        scope.setPadding(0, dp(4), 0, dp(8)); panel.addView(scope);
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
        ManagedGames.Game game = selectedGame();
        if (game == null) { showTouchLayout(getPreferences(MODE_PRIVATE), "Global defaults"); return; }
        String gameName = overrides.name("game", game.hash, game.wad.getName());
        String[] options = {"Global defaults", "This game/pack (" + gameName + ")"};
        new AlertDialog.Builder(this).setTitle("Edit touch layout").setItems(options, (d, which) -> {
            if (which == 0) showTouchLayout(getPreferences(MODE_PRIVATE), "Global defaults");
            else showTouchLayout(getSharedPreferences(assignedControllerProfileName(game, "gameplay"), MODE_PRIVATE), gameName);
        }).setNegativeButton("Cancel", null).show();
    }
    private void showTouchLayout(android.content.SharedPreferences prefs) { showTouchLayout(prefs, "Touch layout"); }
    private void showTouchLayout(android.content.SharedPreferences prefs, String profileLabel) {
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
                TextView profileInfo = theme.muted("Profile: " + profileLabel + "\nDrag controls to reposition. Use sliders for size and opacity. Preview updates live.", 12);
        profileInfo.setPadding(0, dp(6), 0, dp(6)); panel.addView(profileInfo, 0);
        new AlertDialog.Builder(this).setTitle("Touch control editor")
            .setView(scroll).setPositiveButton("Save", (dialog, which) -> { layouts[context[0]].globalOpacity=global.getProgress()+5; android.content.SharedPreferences.Editor edit=prefs.edit().putBoolean("touch.configured", true).putInt("touch.skin", skinPrefs.getInt("touch.skin", skinPrefs.getBoolean("touch.configured", false) ? 0 : 1)).putInt("touch.opacity", layouts[0].globalOpacity); saveTouchLayout(edit,layouts[0]); saveMenuLayout(edit,layouts[1]); edit.apply(); })
            .setNegativeButton("Cancel", null).show();
    }
    private String[] touchArguments(ManagedGames.Game game) {
        android.content.SharedPreferences prefs = getSharedPreferences(assignedControllerProfileName(game, "gameplay"), MODE_PRIVATE);
        android.content.SharedPreferences menuPrefs = getSharedPreferences(assignedControllerProfileName(game, "menu"), MODE_PRIVATE);
        android.content.SharedPreferences physicalPrefs = getSharedPreferences(assignedControllerProfileName(game, "physical"), MODE_PRIVATE);
        int aimVertical = prefs.getBoolean("touch.vertical_aim_enabled", true) ? prefs.getInt("touch.aim_vertical", 100) : 0;
        ArrayList<String> args = new ArrayList<>();
        java.util.Collections.addAll(args,
            TouchOptions.arguments(prefs.getInt("touch.opacity", 35), prefs.getInt("touch.size", 100),
                prefs.getInt("touch.sensitivity", 100), prefs.getInt("touch.visibility", 0),
                prefs.getInt("touch.mode", 0), prefs.getInt("touch.turn_speed", 100), prefs.getInt("touch.deadzone", 15),
                prefs.getInt("touch.move_sensitivity", 100), prefs.getInt("touch.run_on", 80), prefs.getInt("touch.run_off", 72),
                prefs.getBoolean("touch.floating", false), aimVertical, prefs.getBoolean("touch.invert_vertical", false),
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
        if (!packStore.select(game.hash, id, true)) return;
        selectedId = gameId(game); selectedPackId = id;
        showGames("Selected Game Pack: " + currentPackName(game));
    }
    private void packActions(ManagedGames.Game game, String id) {
        if (busy || !id.equals(currentPack(game))) return;
        ArrayList<String> items = new ArrayList<>(); ArrayList<Runnable> actions = new ArrayList<>();
        items.add("Play"); actions.add(this::startSelectedGame);
        items.add("Configure"); actions.add(this::showProfileSettings);
        items.add("Mods / load order"); actions.add(this::selectMods);
        items.add("Edit game pack"); actions.add(() -> openPackBuilder(game, id));
        items.add("Artwork"); actions.add(() -> showArtworkDialog("pack", id, currentPackName(game)));
        items.add("Rename"); actions.add(() -> editPackName(game, false));
        items.add("Duplicate"); actions.add(() -> editPackName(game, true));
        items.add("Manage tags"); actions.add(() -> editTags(id));
        items.add(libraryRepository.favourite(id) ? "Remove favourite" : "Add favourite"); actions.add(() -> toggleFavourite(id));
        items.add("Edit description"); actions.add(() -> editPackDescription(game, id));
        items.add("Reset configuration"); actions.add(() -> new AlertDialog.Builder(this).setTitle("Reset configuration?").setMessage("Reset pack-specific settings to defaults?")
            .setNegativeButton("Cancel", null).setPositiveButton("Reset", (d,w) -> { String rk = "options." + game.hash + "." + id; getPreferences(MODE_PRIVATE).edit().remove(rk + ".configured").remove(rk + ".master").remove(rk + ".effects").remove(rk + ".music").remove(rk + ".fps").apply(); showGames("Pack configuration reset."); }).show());
        items.add("Export manifest"); actions.add(this::exportPack);
        items.add("Delete pack"); actions.add(() -> deletePack(game, id));
        new AlertDialog.Builder(this).setTitle(currentPackName(game)).setItems(items.toArray(new CharSequence[0]), (d, which) -> actions.get(which).run()).setNegativeButton("Cancel", null).show();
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
                packStore.saveDescription(game.hash, id, value, System.currentTimeMillis());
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
                        packStore.setArtwork(id, "bundled:" + coverName(games.get(index)));
                        updateLaunchSummary(); showSection(currentSection);
                    }).setNegativeButton("Cancel", null).show();
                } else {
                    packStore.setArtwork(id, "default");
                    updateLaunchSummary(); showSection(currentSection);
                }
            }).setNegativeButton("Cancel", null).show();
    }
    private void deletePack(ManagedGames.Game game, String id) {
        if (!GamePackLibrary.validId(id) || !id.equals(currentPack(game))) return;
        android.content.SharedPreferences prefs = getPreferences(MODE_PRIVATE);
        new AlertDialog.Builder(this).setTitle("Delete pack?").setMessage("Delete " + currentPackName(game) + "? Shared files and saves will be retained.")
            .setNegativeButton("Cancel", null).setPositiveButton("Delete", (confirm, ignored) -> {
                packStore.remove(game.hash, id);
                selectedPackId = null; refreshPacks("Pack removed. Shared files and existing saves were retained.");
            }).show();
    }
    private ManagedGames.Game selectedGame() {
        for (ManagedGames.Game game : games) if (gameId(game).equals(selectedId)) {
            if (selectedPackId == null && (libraryRepository.isExcluded(ContentCatalog.GAMES, game.hash) ||
                !ContentCatalog.GAMES.equals(libraryRepository.classification(game.hash, ContentCatalog.GAMES)))) return null;
            return game;
        }
        return null;
    }
    private android.graphics.drawable.Drawable cardBackground() { return theme.cardBackground(); }
    private String currentPack(ManagedGames.Game game) {
        return packStore.current(game.hash);
    }
    private String currentPackName(ManagedGames.Game game) {
        return packStore.name(game.hash, currentPack(game));
    }
    private String profileOptionsKey(ManagedGames.Game game) { return ProfileConfigStore.key(game.hash, currentPack(game)); }
    private android.content.SharedPreferences controllerProfile(ManagedGames.Game game, String pack) {
        return controllerConfig.profile(game.hash, pack);
    }
    private android.content.SharedPreferences activeControllerProfile(ManagedGames.Game game) {
        return getSharedPreferences(activeControllerProfileName(game), MODE_PRIVATE);
    }
    private String activeControllerProfileName(ManagedGames.Game game) {
        return controllerConfig.activeName(game.hash, currentPack(game));
    }
    private String assignedControllerProfileName(ManagedGames.Game game, String component) {
        return controllerConfig.assignedName(game.hash, currentPack(game), component);
    }
    private void copyControllerProfile(android.content.SharedPreferences from, android.content.SharedPreferences to) {
        ControllerConfigStore.copy(from, to);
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
        return profileConfig.arguments(game.hash, currentPack(game));
    }
    private void showProfileSettings() {
        ManagedGames.Game game = selectedGame();
        android.content.SharedPreferences prefs = getPreferences(MODE_PRIVATE);
        LinearLayout panel = new LinearLayout(this); panel.setOrientation(LinearLayout.VERTICAL);
        int pad = (int)(16 * getResources().getDisplayMetrics().density); panel.setPadding(pad, 0, pad, 0);

        panel.addView(theme.label("Aiming mode (global default)", 14));
        Spinner globalAim = new Spinner(this);
        globalAim.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item,
            new String[]{"Classic (Doom original)", "Freelook"}));
        globalAim.setSelection(ProfileOptions.AIM_FREELOOK.equals(profileConfig.globalAimMode()) ? 1 : 0);
        panel.addView(globalAim);
        panel.addView(theme.muted("Classic: horizontal aiming only, level camera, Doom vertical autoaim. Freelook: full vertical look.", 12));
        SeekBar globalAutoaim = settingSlider(panel, "Freelook autoaim", 0, 35, profileConfig.globalAutoaim(), "°");

        final SeekBar master, effects, music, packAutoaim; final Spinner fps, packAim;
        final android.widget.CheckBox overrideAutoaim;
        final String base, pack, key;
        if (game != null && !busy) {
            base = game.hash; pack = currentPack(game); key = ProfileConfigStore.key(base, pack);
            panel.addView(theme.label("This game/pack: " + currentPackName(game), 14));
            panel.addView(theme.muted("Override the global aiming mode for this game/pack.", 12));
            packAim = new Spinner(this);
            packAim.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item,
                new String[]{"Inherit global setting", "Classic (Doom original)", "Freelook"}));
            String mode = profileConfig.aimMode(base, pack);
            packAim.setSelection(ProfileOptions.AIM_CLASSIC.equals(mode) ? 1 : ProfileOptions.AIM_FREELOOK.equals(mode) ? 2 : 0);
            panel.addView(packAim);
            overrideAutoaim = new android.widget.CheckBox(this); overrideAutoaim.setText("Override freelook autoaim");
            overrideAutoaim.setChecked(profileConfig.hasAutoaimOverride(base, pack)); panel.addView(overrideAutoaim);
            packAutoaim = settingSlider(panel, "This game/pack autoaim", 0, 35, profileConfig.autoaim(base, pack), "°");
            packAutoaim.setEnabled(overrideAutoaim.isChecked());
            overrideAutoaim.setOnCheckedChangeListener((button, checked) -> packAutoaim.setEnabled(checked));

            master = settingSlider(panel, "Master volume", 0, 100, prefs.getInt(key + ".master", 50));
            effects = settingSlider(panel, "Effects volume", 0, 100, prefs.getInt(key + ".effects", 100));
            music = settingSlider(panel, "Music volume", 0, 100, prefs.getInt(key + ".music", 100));
            Button controller = new Button(this); controller.setText("Controller Profile");
            controller.setOnClickListener(v -> showControllerProfile(game)); panel.addView(controller);
            TextView label = new TextView(this); label.setText("Frame cap"); panel.addView(label);
            fps = new Spinner(this); fps.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item,
                new String[]{"Engine default", "60 FPS", "30 FPS"}));
            fps.setSelection(Math.max(0, Math.min(2, prefs.getInt(key + ".fps", 0)))); panel.addView(fps);
        } else {
            master = effects = music = packAutoaim = null; overrideAutoaim = null; fps = packAim = null; base = pack = key = null;
            panel.addView(theme.muted("Select a game or pack in the library to configure per-game audio/frame cap and aiming override.", 12));
        }

        ScrollView scroll = new ScrollView(this); scroll.addView(panel);
        new AlertDialog.Builder(this).setTitle("Gameplay and engine").setView(scroll)
            .setPositiveButton("Save", (dialog, which) -> {
                profileConfig.setGlobalAimMode(globalAim.getSelectedItemPosition() == 1 ? ProfileOptions.AIM_FREELOOK : ProfileOptions.AIM_CLASSIC);
                profileConfig.setGlobalAutoaim(globalAutoaim.getProgress());
                if (game != null && !busy && packAim != null) {
                    String aim = packAim.getSelectedItemPosition() == 1 ? ProfileOptions.AIM_CLASSIC : packAim.getSelectedItemPosition() == 2 ? ProfileOptions.AIM_FREELOOK : ProfileOptions.AIM_INHERIT;
                    profileConfig.save(base, pack, master.getProgress(), effects.getProgress(), music.getProgress(), fps.getSelectedItemPosition(), aim);
                    profileConfig.setAutoaimOverride(base, pack, overrideAutoaim.isChecked() ? packAutoaim.getProgress() : null);
                }
                showGames("Gameplay settings saved.");
            })
            .setNeutralButton("Restore defaults", (dialog, which) -> {
                profileConfig.setGlobalAimMode(ProfileOptions.AIM_CLASSIC);
                profileConfig.setGlobalAutoaim(35);
                if (game != null && !busy) {
                    profileConfig.save(base, pack, 50, 100, 100, 0, ProfileOptions.AIM_INHERIT);
                    profileConfig.setAutoaimOverride(base, pack, null);
                }
                showGames("Gameplay settings restored to defaults.");
            })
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
                    ArrayList<GamePackLibrary.Pack> packs = libraryRepository.packsIfReady(game.hash);
                    ArrayList<String> ids = new ArrayList<>();
                    CharSequence[] names = new CharSequence[packs.size() + 1]; names[0] = "Default";
                    for (int i = 0; i < packs.size(); i++) { ids.add(packs.get(i).id); names[i + 1] = packs.get(i).name; }
                    new AlertDialog.Builder(this).setTitle("Choose pack").setItems(names, (pick, which) -> {
                        String selectedPack = which == 0 ? "" : ids.get(which - 1);
                        if (!packStore.select(game.hash, selectedPack, false)) return;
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
                            String id = GamePackLibrary.newPackId();
                            packStore.create(game.hash, id, name, System.currentTimeMillis());
                            packStore.select(game.hash, id, true);
                            selectedId = gameId(game); selectedPackId = id;
                            libraryFilter = 0; libraryQuery = ""; libraryTag = ""; libraryScrollY = 0; currentSection = SCREEN_LIBRARY;
                            refreshPacks("Created pack: " + name + ". Select its mods to continue.");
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
                    prepareManifestExport(game, currentPackName(game), selectedMods(game));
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
        String sourceMods = prefs.getString(modPreference(game), "");
        EditText input = new EditText(this); input.setSingleLine(true);
        input.setText(saveSelection && original.isEmpty() ? game.wad.getName() + " pack" : currentPackName(game) + (duplicate ? " copy" : ""));
        new AlertDialog.Builder(this).setTitle(saveSelection ? "Save as Game Pack" : duplicate ? "Duplicate pack" : "Rename pack").setView(input).setNegativeButton("Cancel", null)
            .setPositiveButton(saveSelection ? "Save" : duplicate ? "Duplicate" : "Rename", (dialog, ignored) -> {
                String name = input.getText().toString().trim();
                if (name.isEmpty() || name.length() > 80 || name.chars().anyMatch(Character::isISOControl)) { showGames("Pack name must be 1–80 characters without control characters."); return; }
                String id = duplicate ? UUID.randomUUID().toString() : original;
                if (!duplicate) { finishPackName(game, original, id, name, false, sourceMods); return; }
                busy = true; showGames("Copying pack configuration…");
                background.execute(() -> {
                    String error = null;
                    try { copyEngineConfigForNewPack(game, original, ModSelection.decode(sourceMods), id); }
                    catch (Exception e) { error = message(e); }
                    String failure = error;
                    runOnUiThread(() -> {
                        if (isDestroyed()) return;
                        busy = false;
                        if (failure != null) { showGames("Cannot create pack configuration: " + failure); return; }
                        finishPackName(game, original, id, name, true, sourceMods);
                    });
                });
            }).show();
    }
    private void finishPackName(ManagedGames.Game game, String original, String id, String name, boolean duplicate, String sourceMods) {
        if (duplicate && !original.isEmpty() && controllerProfile(game, original).getBoolean("profile.active", false))
            copyControllerProfile(controllerProfile(game, original), controllerProfile(game, id));
        packStore.renameOrDuplicate(game.hash, original, id, name, duplicate, sourceMods, System.currentTimeMillis());
        packStore.select(game.hash, id, true);
        selectedId = gameId(game); selectedPackId = id;
        libraryFilter = 0; libraryQuery = ""; libraryTag = ""; libraryScrollY = 0; currentSection = SCREEN_LIBRARY;
        refreshPacks((duplicate ? "Copied pack: " : "Renamed pack: ") + name, () -> {
            if (duplicate && !original.isEmpty()) background.execute(() -> {
                String error = null;
                try { overrides.copyPackArtwork(original, id); } catch (IOException e) { error = message(e); }
                String problem = error; runOnUiThread(() -> {
                    if (!isDestroyed() && id.equals(selectedPackId)) {
                        if (problem != null) showGames("Pack copied; cannot copy its artwork: " + problem);
                        updateLaunchSummary(); if (currentSection == SCREEN_LIBRARY) showSection(SCREEN_LIBRARY);
                    }
                });
            });
        });
    }
    private void copyEngineConfigForNewPack(ManagedGames.Game game, String sourcePack, ArrayList<String> mods, String newPack) throws IOException {
        PackConfigSeed.copy(new File(getFilesDir(), "profiles"), ModSelection.packProfileId(game.hash, mods, sourcePack),
            ModSelection.packProfileId(game.hash, mods, newPack));
    }
    private void importManifest(Uri uri) {
        busy = true; showGames("Reading pack manifest…"); cancel.setEnabled(false);
        background.execute(() -> {
            PackManifest manifest = null; PackResolution resolved = null; String error = null;
            try (InputStream in = getContentResolver().openInputStream(uri)) {
                if (in == null) throw new IOException("Cannot open manifest");
                manifest = PackManifest.read(in);
                resolved = libraryRepository.resolvePack(manifest);
            } catch (Exception e) { error = message(e); }
            PackManifest result = manifest; PackResolution selection = resolved; String problem = error;
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                busy = false;
                if (problem != null) { showGames("Cannot import pack: " + problem); return; }
                String id = GamePackLibrary.newPackId();
                packStore.importPack(selection.base, id, result.name, selection.mods);
                libraryFilter = 0; libraryQuery = ""; libraryTag = ""; libraryScrollY = 0; currentSection = SCREEN_LIBRARY;
                refreshPacks("Imported pack: " + result.name, () -> {
                    for (ManagedGames.Game game : games) if (selection.base.equals(game.hash)) { selectPack(game, id); break; }
                });
            });
        });
    }
    private void exportPack() {
        ManagedGames.Game game = selectedGame();
        if (game == null || selectedPackId == null) { showGames("Select a game pack to export."); return; }
        prepareManifestExport(game, currentPackName(game), selectedMods(game));
    }

    private void prepareManifestExport(ManagedGames.Game game, String name, ArrayList<String> mods) {
        if (busy) return;
        busy = true; showGames("Preparing pack manifest…");
        background.execute(() -> {
            String output = null, error = null;
            try { output = libraryRepository.exportPack(name, game, mods).encode(); }
            catch (Exception e) { error = message(e); }
            String manifest = output, failure = error;
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                busy = false;
                if (failure != null) { showGames("Cannot export pack: " + failure); return; }
                pendingExport = manifest;
                Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("application/octet-stream").putExtra(Intent.EXTRA_TITLE, "unbound-pack.toml");
                try { startActivityForResult(intent, EXPORT_PACK); }
                catch (Exception e) { pendingExport = null; showGames("Cannot export pack: " + message(e)); }
            });
        });
    }
    private void exportManifest(Uri uri, String data) {
        busy = true; showGames("Writing pack manifest…"); cancel.setEnabled(false);
        background.execute(() -> {
            String error = null;
            try (java.io.OutputStream out = getContentResolver().openOutputStream(uri, "wt")) {
                if (out == null) throw new IOException("Cannot open destination");
                out.write(data.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            } catch (Exception e) { error = message(e); }
            String problem = error;
            runOnUiThread(() -> { if (!isDestroyed()) { busy = false; showGames(problem == null ? "Pack manifest exported." : "Cannot export pack: " + problem); } });
        });
    }
    private static String modId(ManagedGames.Game mod) { return mod.hash + "/" + mod.wad.getName(); }
    private ArrayList<String> selectedMods(ManagedGames.Game game) {
        return packStore.mods(game.hash, currentPack(game));
    }
    private void saveModSelection(ManagedGames.Game game, ArrayList<String> chosen) {
        packStore.saveMods(game.hash, currentPack(game), chosen, System.currentTimeMillis());
        refreshPacks("Saved mod selection.");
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
            libraryRepository.isExcluded(ContentCatalog.MODS, mod.hash) ||
                !ContentCatalog.MODS.equals(libraryRepository.classification(mod.hash, ContentCatalog.MODS)), chosen.contains(modId(mod))));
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
                (libraryRepository.isExcluded(ContentCatalog.MODS, mod.hash) || !ContentCatalog.MODS.equals(libraryRepository.classification(mod.hash, ContentCatalog.MODS)) ? " (excluded; already assigned)" : ""));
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
        if (busy || libraryLoading || game == null) return;
        if (game.info.needsBase) {
            showGames("This WAD appears to be a mod and needs a base game. Import it as a mod and select a base game.");
            return;
        }
        GamePackStore.LaunchSelection selection;
        try { selection = packStore.launchSelection(game.hash); }
        catch (IllegalStateException e) { showGames(message(e)); return; }
        String packId = selection.packId;
        ArrayList<String> requestedMods = selection.mods;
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
        background.execute(() -> {
            String error = null;
            EnginePreparation.Result prepared = null;
            final long[] lastProgress = {0};
            PrivateContent.Progress progress = (name, done, total, verifying) -> {
                long now = android.os.SystemClock.elapsedRealtime();
                if (done != 0 && done != total && now - lastProgress[0] < 250) return;
                lastProgress[0] = now;
                String detail = (verifying ? "Verifying " : "Copying ") + name + " (" +
                    (total > 0 ? Math.min(100, (long)(100.0 * done / total)) + "%" : done + " bytes") + ")…";
                runOnUiThread(() -> { if (!isDestroyed() && busy) { status.setText(detail); preparation.setMessage(detail); } });
            };
            try { prepared = enginePreparation.prepare(game, requestedMods, packId, progress); }
            catch (Exception e) { error = message(e); }
            final String problem = error;
            final EnginePreparation.Result result = prepared;
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                preparation.dismiss();
                busy = false; showGames(problem == null ? "Starting game…" : "Cannot prepare game: " + problem);
                if (problem != null) new AlertDialog.Builder(this).setTitle("Cannot prepare game")
                    .setMessage(problem).setPositiveButton("OK", null).show();
                if (problem == null) {
                    Log.i(TAG, "session=" + session + " phase=STARTING content_id=" + game.hash);
                    Log.i(TAG, "session=" + session + " pack_id=" + (packId.isEmpty() ? "manual" : packId) +
                        " iwad=" + result.base + " ordered_mods=" + result.mods + " gameplay_profile=" + touchProfileName +
                        " menu_profile=" + menuProfileName + " physical_profile=" + physicalProfileName +
                        " saves=" + result.saves.getAbsolutePath() + " profile_options=" + java.util.Arrays.toString(profileOptions));
                    Intent intent = new Intent(this, GameActivity.class).putExtra("iwad", result.base)
                        .putExtra("config", result.config.getAbsolutePath()).putExtra("saves", result.saves.getAbsolutePath())
                        .putExtra("mods", result.mods.toArray(new String[0])).putExtra("touch_options", touchOptions).putExtra("profile_options", profileOptions)
                        .putExtra("session", session).putExtra("touch_profile_name", touchProfileName)
                        .putExtra("launched_pack_id", packId).putExtra("launched_pack_base", game.hash);
                    gameStarting = true; busy = true; showGames("Game is running or starting…");
                    try { startActivityForResult(intent, RUN_GAME); }
                    catch (RuntimeException e) { gameStarting = false; busy = false; showGames("Cannot start game: " + message(e)); }
                }
            });
        });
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
        out.putString("selected_pack_tile", selectedPackId); out.putInt("library_filter", libraryFilter); out.putString("library_query", libraryQuery);
        out.putString("art_kind", pendingArtworkKind); out.putString("art_hash", pendingArtworkHash);
        out.putInt("section", currentSection);
    }
    @Override protected void onDestroy() {
        cancelImport.set(true);
        if (scanCancel != null) scanCancel.cancel();
        background.close();
        super.onDestroy();
    }
    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request == SELECT_ARTWORK) {
            String kind = pendingArtworkKind, hash = pendingArtworkHash; pendingArtworkKind = null; pendingArtworkHash = null;
            if (result == RESULT_OK && data != null && data.getData() != null && kind != null && hash != null) {
                Uri uri = data.getData(); busy = true; showGames("Importing artwork…");
                background.execute(() -> { String error = null; try { overrides.importImage(kind, hash, uri); } catch (Exception e) { error = message(e); }
                    String problem = error; runOnUiThread(() -> { if (!isDestroyed()) { if (problem == null && "pack".equals(kind)) packStore.setArtwork(hash, "custom"); busy = false; showGames(problem == null ? "Artwork saved." : "Cannot import artwork: " + problem); showSection(currentSection); } });
                });
            }
            return;
        }
        if (request == RUN_GAME) {
            gameStarting = false; busy = false;
            String playedPack = data == null ? null : data.getStringExtra("launched_pack_id");
            String playedBase = data == null ? null : data.getStringExtra("launched_pack_base");
            long started = data == null ? 0 : data.getLongExtra("pack_start_ms", 0);
            boolean validPlay = result == RESULT_OK && playedBase != null && playedBase.matches("[0-9a-f]{64}") &&
                started > 0 && started <= System.currentTimeMillis();
            boolean validPack = validPlay && GamePackLibrary.validId(playedPack) &&
                ModSelection.decode(getPreferences(MODE_PRIVATE).getString("pack.ids." + playedBase, "")).contains(playedPack);
            if (validPack) getPreferences(MODE_PRIVATE).edit().putLong("pack.last_played." + playedBase + "." + playedPack, started).apply();
            if (validPlay) background.execute(() -> {
                try {
                    libraryRepository.recordPlayed(playedBase, started);
                    if (validPack) libraryRepository.recordPlayed(playedPack, started);
                    runOnUiThread(() -> { if (!isDestroyed()) refreshCatalogue("Game closed. You can select a game to play again."); });
                } catch (RuntimeException e) {
                    String failure = message(e);
                    runOnUiThread(() -> { if (!isDestroyed()) showGames("Could not save play history: " + failure); });
                }
            });
            // The engine runs in another process. Refresh this process's cached
            // SharedPreferences after the player explicitly saves touch settings.
            String touchProfile = data == null ? null : data.getStringExtra("touch_profile_name");
            if (result == RESULT_OK && touchProfile != null &&
                (touchProfile.equals(getLocalClassName()) || touchProfile.matches("controller\\.[0-9a-f]+(?:\\.[0-9a-f-]+)?")))
                getSharedPreferences(touchProfile, MODE_MULTI_PROCESS).getAll();
            getSharedPreferences(getLocalClassName(), MODE_MULTI_PROCESS).getAll();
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
            background.execute(() -> {
                String error = null;
                try {
                    libraryRepository.registerDocument(uri, category, expectedId, scanCancel);
                } catch (Exception e) { error = message(e); }
                String problem = error;
                runOnUiThread(() -> { if (!isDestroyed()) { busy = false; scanCancel = null; refreshCatalogue(problem == null ?
                    "Missing content reference repaired." : "Cannot repair reference: " + problem); showSection(5); } });
            });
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
            } catch (Exception e) { showGames("Cannot reconnect folder: " + message(e)); return; }
            registerFolder(tree, category, Uri.parse(oldUri));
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
