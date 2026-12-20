package org.riftdeck.app;

import android.content.Context;
import android.graphics.Color;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;
import java.util.Locale;
import org.json.JSONObject;

/** Defensive, read-only access to the bundled theme manifest. */
final class ThemeConfig {
    private final JSONObject root;
    ThemeConfig(Context context) {
        JSONObject parsed;
        try (InputStream in = context.getAssets().open("unbound/theme.json")) {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream(); byte[] buffer = new byte[4096]; int n;
            while ((n = in.read(buffer)) != -1) { if (bytes.size() + n > 65536) throw new IllegalArgumentException("Theme manifest too large"); bytes.write(buffer, 0, n); }
            parsed = new JSONObject(new String(bytes.toByteArray(), StandardCharsets.UTF_8));
            if (parsed.optInt("format") != 1) throw new IllegalArgumentException("Unsupported theme version");
        } catch (Exception e) { parsed = new JSONObject(); }
        root = parsed;
    }
    private JSONObject section(String name) { JSONObject value = root.optJSONObject(name); return value == null ? new JSONObject() : value; }
    String asset(String key, String fallback) { return path(section("assets").optString(key, fallback), fallback); }
    int dimension(String key, int fallback) { int n = section("dimensions").optInt(key, fallback); return n >= 1 && n <= 512 ? n : fallback; }
    int frameInset(String side) { int value = section("frame").optInt(side, 56); return value >= 1 && value <= 200 ? value : 56; }
    String fontAsset() { String value = section("font").optString("asset", "fonts/PixelifySans.ttf");
        return value.matches("[a-zA-Z0-9_/-]+\\.ttf") && !value.contains("..") && !value.startsWith("/") ? value : "fonts/PixelifySans.ttf";
    }
    int color(String key, int fallback) { try { return Color.parseColor(section("colors").optString(key)); } catch (Exception e) { return fallback; } }
    String game(String filename) { return path(section("games").optString(filename.toLowerCase(Locale.ROOT), ""), ""); }
    String mod(String filename) {
        String normalized = filename.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", ""); JSONObject entries = section("mods");
        Iterator<String> keys = entries.keys(); while (keys.hasNext()) { String key = keys.next(); if (!key.isEmpty() && normalized.contains(key)) return path(entries.optString(key, ""), ""); }
        return "";
    }
    private static String path(String path, String fallback) {
        return path.matches("[a-zA-Z0-9_/-]+") && !path.contains("..") && !path.startsWith("/") ? path : fallback;
    }
}
