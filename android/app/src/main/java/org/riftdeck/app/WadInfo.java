package org.riftdeck.app;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.util.Enumeration;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Structural game-file validation. UZDoom identifies games at launch. */
final class WadInfo {
    final String name;
    final long size;
    final boolean needsBase;
    private WadInfo(String name, long size) { this(name, size, false); }
    private WadInfo(String name, long size, boolean needsBase) { this.name = name; this.size = size; this.needsBase = needsBase; }
    static WadInfo stored(String name, long size, boolean needsBase) { return new WadInfo(name, size, needsBase); }
    static WadInfo reference(long size) { return new WadInfo("Content (identified by UZDoom)", size); }
    private static long littleInt(RandomAccessFile f) throws IOException {
        return Integer.toUnsignedLong(Integer.reverseBytes(f.readInt()));
    }
    static WadInfo read(File file) throws IOException { return read(file, file.getName()); }
    static WadInfo readMod(File file, String filename) throws IOException {
        String lower = filename.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".deh") || lower.endsWith(".bex")) {
            if (file.length() == 0 || file.length() > 64L * 1024 * 1024) throw new IOException("Invalid patch file size");
            return new WadInfo("Patch (interpreted by UZDoom)", file.length());
        }
        return read(file, filename);
    }
    static WadInfo read(File file, String filename) throws IOException {
        String lower = filename.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".pk3") || lower.endsWith(".ipk3")) return readZip(file);
        if (!lower.endsWith(".wad") && !lower.endsWith(".iwad")) throw new IOException("Unsupported game file type");
        long size = file.length();
        if (size < 12 || size > 0xffffffffL) throw new IOException("Invalid WAD file size");
        boolean needsBase;
        try (RandomAccessFile in = new RandomAccessFile(file, "r")) {
            byte[] magic = new byte[4]; in.readFully(magic);
            String signature = new String(magic, StandardCharsets.US_ASCII);
            if (!"IWAD".equals(signature) && !"PWAD".equals(signature))
                throw new IOException("Invalid WAD signature");
            long count = littleInt(in), directory = littleInt(in);
            if (count > 2000000 || directory > size || count > (size - directory) / 16)
                throw new IOException("WAD directory is outside the file");
            in.seek(directory);
            boolean hasPalette = false, hasIwadInfo = false;
            for (long i = 0; i < count; i++) {
                long offset = littleInt(in), length = littleInt(in);
                byte[] raw = new byte[8]; in.readFully(raw);
                if (offset > size || length > size - offset) throw new IOException("WAD lump is outside the file");
                String lump = new String(raw, StandardCharsets.US_ASCII).replace("\0", "").toUpperCase(Locale.ROOT);
                if (lump.equals("PLAYPAL")) hasPalette = true;
                if (lump.equals("IWADINFO")) hasIwadInfo = true;
            }
            needsBase = signature.equals("PWAD") && !hasPalette && !hasIwadInfo;
        }
        return new WadInfo(needsBase ? "Mod (requires base game)" : "Game (identified by UZDoom)", size, needsBase);
    }
    private static WadInfo readZip(File file) throws IOException {
        long total = 0; int count = 0;
        try (ZipFile zip = new ZipFile(file)) {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                String name = entry.getName();
                if (name.isEmpty() || name.startsWith("/") || name.indexOf('\\') >= 0 || name.indexOf('\0') >= 0)
                    throw new IOException("Unsafe package entry name");
                for (String part : name.split("/"))
                    if (part.equals("..") || part.equals(".")) throw new IOException("Unsafe package entry path");
                long size = entry.getSize();
                if (++count > 200000 || size < 0 || size > 0x7fffffffL || total > 8L * 1024 * 1024 * 1024 - size)
                    throw new IOException("Package exceeds safety limits");
                total += size;
            }
            if (count == 0) throw new IOException("Empty package");
        }
        return new WadInfo("Game package (identified by UZDoom)", file.length());
    }
}
