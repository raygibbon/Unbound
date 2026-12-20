package org.riftdeck.app;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Versioned, deliberately narrow TOML interchange containing only content hashes. */
final class PackManifest {
    final String name, base;
    final ArrayList<String> mods;
    PackManifest(String name, String base, List<String> mods) throws IOException {
        if (name == null || name.trim().isEmpty() || name.length() > 80) throw new IOException("Invalid pack name");
        for (int i = 0; i < name.length(); i++) if (Character.isISOControl(name.charAt(i))) throw new IOException("Invalid pack name");
        if (!validHash(base) || mods == null || mods.size() > 512) throw new IOException("Invalid pack contents");
        java.util.HashSet<String> seen = new java.util.HashSet<>();
        for (String hash : mods) if (!validHash(hash) || !seen.add(hash)) throw new IOException("Invalid or duplicate mod hash");
        this.name = name; this.base = base; this.mods = new ArrayList<>(mods);
    }
    private static boolean validHash(String value) { return value != null && value.matches("[0-9a-f]{64}"); }
    private static String quote(String value) { return "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""; }
    String encode() {
        StringBuilder text = new StringBuilder("version = 1\nname = ").append(quote(name))
            .append("\nbase_sha256 = ").append(quote(base)).append("\nmods = [");
        for (int i = 0; i < mods.size(); i++) { if (i > 0) text.append(", "); text.append(quote(mods.get(i))); }
        return text.append("]\n").toString();
    }
    private static String unquote(String value) throws IOException {
        if (value.length() < 2 || value.charAt(0) != '"' || value.charAt(value.length() - 1) != '"') throw new IOException("Expected a quoted TOML string");
        StringBuilder out = new StringBuilder();
        for (int i = 1; i < value.length() - 1; i++) {
            char c = value.charAt(i);
            if (c == '\\') {
                if (++i >= value.length() - 1) throw new IOException("Invalid TOML escape");
                c = value.charAt(i);
                if (c != '\\' && c != '"') throw new IOException("Unsupported TOML escape");
            } else if (c == '"' || Character.isISOControl(c)) throw new IOException("Invalid TOML string");
            out.append(c);
        }
        return out.toString();
    }
    static PackManifest read(InputStream input) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream(); byte[] buffer = new byte[4096]; int n;
        while ((n = input.read(buffer)) != -1) {
            if (bytes.size() + n > 65536) throw new IOException("Manifest exceeds 64 KiB");
            bytes.write(buffer, 0, n);
        }
        final String text;
        try { text = StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes.toByteArray())).toString(); }
        catch (CharacterCodingException e) { throw new IOException("Manifest is not valid UTF-8", e); }
        String name = null, base = null; ArrayList<String> mods = null; boolean version = false;
        for (String raw : text.split("\\r?\\n", -1)) {
            String line = raw.trim(); if (line.isEmpty() || line.startsWith("#")) continue;
            int equals = line.indexOf('='); if (equals < 0) throw new IOException("Invalid manifest line");
            String key = line.substring(0, equals).trim(), value = line.substring(equals + 1).trim();
            if (key.equals("version") && !version && value.equals("1")) version = true;
            else if (key.equals("name") && name == null) name = unquote(value);
            else if (key.equals("base_sha256") && base == null) base = unquote(value);
            else if (key.equals("mods") && mods == null && value.startsWith("[") && value.endsWith("]")) {
                mods = new ArrayList<>(); String contents = value.substring(1, value.length() - 1).trim();
                if (!contents.isEmpty()) for (String part : contents.split(",", -1)) mods.add(unquote(part.trim()));
            } else throw new IOException("Unknown, duplicate or invalid manifest field: " + key);
        }
        if (!version || name == null || base == null || mods == null) throw new IOException("Manifest is missing required fields");
        return new PackManifest(name, base, mods);
    }
}
