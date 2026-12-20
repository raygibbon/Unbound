package org.riftdeck.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.StateListDrawable;
import android.util.Log;
import android.util.LruCache;
import android.widget.Button;
import android.widget.TextView;
import java.io.IOException;
import java.io.InputStream;

/** Launcher presentation: modern dark theme with Unbound branding. */
final class UnboundTheme {
    // Palette
    static final int BG = 0xff121418;
    static final int SURFACE = 0xff1a1e25;
    static final int SURFACE_ALT = 0xff20252e;
    static final int CARD = 0xff232833;
    static final int CARD_RAISED = 0xff2a3140;
    static final int BORDER = 0xff3a4252;
    static final int BORDER_SOFT = 0xff2d3442;
    static final int ACCENT = 0xffe6a04a;
    static final int ACCENT_STRONG = 0xfff0b35a;
    static final int ACCENT_MUTED = 0xff6b4a22;
    static final int TEXT = 0xfff2f2f2;
    static final int TEXT_MUTED = 0xffa8b0bd;
    static final int DANGER = 0xffb34a4a;
    static final int SUCCESS = 0xff4a9a6a;

    private final Context context;
    final ThemeConfig config;
    final AppearanceOptions appearance;
    private final Typeface displayTypeface;
    private final Typeface bodyTypeface;
    private final LruCache<String, Bitmap> cache = new LruCache<String, Bitmap>(12 * 1024 * 1024) {
        @Override protected int sizeOf(String key, Bitmap value) { return value.getByteCount(); }
    };
    UnboundTheme(Context context) {
        this.context = context; config = new ThemeConfig(context); appearance = new AppearanceOptions(context);
        Typeface font; try { font = Typeface.createFromAsset(context.getAssets(), "unbound/" + config.fontAsset()); }
        catch (RuntimeException e) { font = Typeface.SANS_SERIF; }
        // Keep branded font for headings but prefer readable sans for body.
        displayTypeface = Typeface.create(font, Typeface.BOLD);
        bodyTypeface = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    }
    int dp(float value) { return (int)(value * context.getResources().getDisplayMetrics().density * appearance.get("interface_scale", 100, 75, 125) / 100f + .5f); }
    float sp(int base) { return base * appearance.get("font_size", 100, 75, 140) / 100f; }
    Drawable artwork(String path) {
        if (path == null || path.isEmpty()) return null;
        Bitmap bitmap = cache.get(path);
        if (bitmap == null) {
            try (InputStream in = context.getAssets().open("unbound/" + path + ".png")) {
                bitmap = BitmapFactory.decodeStream(in);
                if (bitmap == null) return null;
                cache.put(path, bitmap);
            } catch (IOException e) { Log.w("Unbound", "Missing artwork: " + path, e); return null; }
        }
        return new BitmapDrawable(context.getResources(), bitmap);
    }
    Drawable asset(String name, String fallback) { Drawable result = artwork(config.asset(name, fallback)); return result != null ? result : artwork(fallback); }
    int dimension(String name, int fallback) { return config.dimension(name, fallback); }

    // Legacy API kept for compatibility.
    Drawable tiledStone() { return new ColorDrawable(BG); }
    Drawable panelBackground() { return rounded(SURFACE, 0, BORDER_SOFT, dp(10)); }

    TextView label(String text, int size) {
        TextView view = new TextView(context); view.setText(text); view.setTextSize(sp(size)); view.setTextColor(TEXT);
        view.setTypeface(size >= 16 ? displayTypeface : bodyTypeface); view.setPadding(dp(4), dp(2), dp(4), dp(2)); return view;
    }
    TextView muted(String text, int size) { TextView v = label(text, size); v.setTextColor(TEXT_MUTED); v.setTypeface(bodyTypeface); return v; }
    TextView title(String text, int size) { TextView v = label(text, size); v.setTypeface(displayTypeface); v.setTextColor(TEXT); return v; }

    GradientDrawable rounded(int color, int strokeColor, int strokeWidthPx, int radiusPx) {
        GradientDrawable d = new GradientDrawable(); d.setColor(color);
        if (strokeWidthPx > 0) d.setStroke(strokeWidthPx, strokeColor);
        d.setCornerRadius(radiusPx); return d;
    }

    Drawable cardBackground() {
        StateListDrawable state = new StateListDrawable();
        state.addState(new int[]{android.R.attr.state_focused}, rounded(CARD_RAISED, ACCENT, dp(2), dp(12)));
        state.addState(new int[]{android.R.attr.state_selected}, rounded(CARD_RAISED, ACCENT, dp(2), dp(12)));
        state.addState(new int[]{android.R.attr.state_pressed}, rounded(CARD_RAISED, ACCENT_STRONG, dp(2), dp(12)));
        state.addState(new int[]{}, rounded(CARD, BORDER_SOFT, dp(1), dp(12)));
        return state;
    }
    Drawable navItemBackground() {
        StateListDrawable state = new StateListDrawable();
        state.addState(new int[]{android.R.attr.state_focused}, rounded(SURFACE_ALT, ACCENT, dp(2), dp(10)));
        state.addState(new int[]{android.R.attr.state_selected}, rounded(0x33e6a04a, ACCENT, dp(1), dp(10)));
        state.addState(new int[]{android.R.attr.state_pressed}, rounded(CARD_RAISED, ACCENT, dp(1), dp(10)));
        state.addState(new int[]{}, new ColorDrawable(Color.TRANSPARENT));
        return state;
    }
    Drawable chipBackground(boolean active) {
        return rounded(active ? ACCENT_MUTED : SURFACE_ALT, active ? ACCENT : BORDER_SOFT, dp(1), dp(18));
    }

    void styleButton(Button button, boolean primary) { styleButton(button, primary, false); }
    void styleButton(Button button, boolean primary, boolean danger) {
        button.setAllCaps(false); button.setTypeface(bodyTypeface);
        button.setTextSize(sp(14));
        button.setMinHeight(dp(44)); button.setPadding(dp(16), dp(8), dp(16), dp(8));
        StateListDrawable state = new StateListDrawable();
        int base = danger ? DANGER : primary ? ACCENT_MUTED : SURFACE_ALT;
        int stroke = danger ? DANGER : primary ? ACCENT : BORDER;
        int text = primary || danger ? TEXT : TEXT;
        button.setTextColor(text);
        state.addState(new int[]{-android.R.attr.state_enabled}, rounded(0xff1a1d22, 0xff2a2e36, dp(1), dp(10)));
        state.addState(new int[]{android.R.attr.state_pressed}, rounded(primary ? ACCENT : CARD_RAISED, ACCENT_STRONG, dp(2), dp(10)));
        state.addState(new int[]{android.R.attr.state_focused}, rounded(base, ACCENT_STRONG, dp(2), dp(10)));
        state.addState(new int[]{android.R.attr.state_selected}, rounded(base, ACCENT, dp(2), dp(10)));
        state.addState(new int[]{}, rounded(base, stroke, dp(1), dp(10)));
        button.setBackground(state);
        button.setStateListAnimator(null);
    }
    void styleNavButton(Button button) {
        button.setAllCaps(false); button.setTypeface(bodyTypeface); button.setTextColor(TEXT);
        button.setTextSize(sp(13)); button.setMinHeight(dp(44));
        button.setBackground(navItemBackground()); button.setStateListAnimator(null);
    }
    void stylePlayButton(Button button) {
        styleButton(button, true);
        button.setTextSize(sp(16)); button.setTypeface(displayTypeface);
        button.setMinHeight(dp(52));
        StateListDrawable state = new StateListDrawable();
        state.addState(new int[]{-android.R.attr.state_enabled}, rounded(0xff2a2e36, 0xff3a3f48, dp(1), dp(12)));
        state.addState(new int[]{android.R.attr.state_pressed}, rounded(0xffc9852f, ACCENT_STRONG, dp(2), dp(12)));
        state.addState(new int[]{android.R.attr.state_focused}, rounded(ACCENT_MUTED, ACCENT_STRONG, dp(2), dp(12)));
        state.addState(new int[]{}, rounded(ACCENT, 0xfff2c06a, dp(1), dp(12)));
        button.setBackground(state);
        button.setTextColor(0xff1a1208);
    }
}
