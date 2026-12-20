package org.riftdeck.app;
import java.io.*;
import java.nio.file.Files;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public final class WadInfoTest {
    static void le(DataOutputStream out, int n) throws IOException { out.writeInt(Integer.reverseBytes(n)); }
    static File wad(File dir, String name, String magic, String[] lumps, boolean badBounds) throws Exception {
        File f = new File(dir, name);
        try (DataOutputStream out = new DataOutputStream(new FileOutputStream(f))) {
            out.writeBytes(magic); le(out, lumps.length); le(out, 12);
            for (String lump : lumps) {
                le(out, badBounds ? 0x7fffffff : 0); le(out, 0);
                byte[] b = new byte[8], value = lump.getBytes(StandardCharsets.US_ASCII);
                System.arraycopy(value, 0, b, 0, Math.min(8, value.length)); out.write(b);
            }
        }
        return f;
    }
    static File zip(File dir, String name, String entry) throws Exception {
        File file = new File(dir, name);
        try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(file))) {
            out.putNextEntry(new ZipEntry(entry)); out.write(new byte[]{1, 2, 3}); out.closeEntry();
        }
        return file;
    }
    static void rejects(File f) throws Exception {
        try { WadInfo.read(f); throw new AssertionError("accepted " + f); } catch (IOException expected) { }
    }
    public static void main(String[] args) throws Exception {
        Thread.currentThread().interrupt();
        try { ManagedGames.hash(new ByteArrayInputStream(new byte[]{1, 2, 3})); throw new AssertionError("verification interruption ignored"); }
        catch (InterruptedIOException expected) { }
        finally { Thread.interrupted(); }
        File dir = Files.createTempDirectory("riftdeck-wad-test").toFile(), root = new File(dir, "library");
        File doom = wad(dir,"DOOM.WAD","IWAD",new String[]{"E1M1","E2M1","E3M1","E4M2"},false);
        File doom2 = wad(dir,"DOOM2.WAD","IWAD",new String[]{"MAP01"},false);
        if (WadInfo.read(doom).size != doom.length() || WadInfo.read(doom2).size != doom2.length()) throw new AssertionError();
        if (!WadInfo.read(wad(dir,"pwad.wad","PWAD",new String[]{"MAP01"},false)).needsBase) throw new AssertionError("mod needs a base game");
        if (WadInfo.read(wad(dir,"standalone.wad","PWAD",new String[]{"PLAYPAL"},false)).needsBase) throw new AssertionError("standalone palette rejected");
        rejects(wad(dir,"broken.wad","IWAD",new String[]{"MAP01"},true));
        WadInfo.read(wad(dir,"unknown.wad","IWAD",new String[]{"OTHER"},false));
        WadInfo.read(wad(dir,"empty.wad","PWAD",new String[]{},false));
        rejects(wad(dir,"invalid.wad","NOPE",new String[]{"OTHER"},false));
        try (RandomAccessFile f = new RandomAccessFile(new File(dir,"truncated.wad"),"rw")) { f.writeBytes("IWAD"); f.writeInt(0x01000000); f.writeInt(0x7fffffff); }
        rejects(new File(dir,"truncated.wad"));
        if (!ManagedGames.safeName("Jeu 雪 01.wad").equals("Jeu 雪 01.wad")) throw new AssertionError("Unicode name changed");
        try { ManagedGames.safeName("../evil.wad"); throw new AssertionError("path accepted"); } catch (IOException expected) { }
        try { ManagedGames.safeName("evil\\file.wad"); throw new AssertionError("path accepted"); } catch (IOException expected) { }
        File standalone = zip(dir, "Standalone 雪.ipk3", "IWADINFO");
        WadInfo.read(standalone);
        rejects(zip(dir, "escape.pk3", "../escape"));
        rejects(zip(dir, "absolute.pk3", "/absolute"));
        try (InputStream in = new FileInputStream(standalone)) {
            ManagedGames.Game imported = ManagedGames.importGame(new File(dir, "packages"), standalone.getName(), in, standalone.length(), ignored -> {});
            if (!imported.wad.getName().equals(standalone.getName()) || ManagedGames.list(new File(dir, "packages")).size() != 1) throw new AssertionError("package import failed");
        }
        File patch = new File(dir, "changes.bex");
        try (FileOutputStream out = new FileOutputStream(patch)) { out.write("Patch File for DeHackEd v3.0".getBytes(StandardCharsets.US_ASCII)); }
        try (InputStream in = new FileInputStream(patch)) {
            File mods = new File(dir, "mods");
            ManagedGames.importMod(mods, patch.getName(), in, patch.length(), ignored -> {});
            if (ManagedGames.listMods(mods).size() != 1 || !ManagedGames.list(mods).isEmpty()) throw new AssertionError("patch catalog");
        }
        ManagedGames.Game a, b;
        try (InputStream in = new FileInputStream(doom)) { a = ManagedGames.importGame(root, doom.getName(), in, doom.length(), ignored -> {}); }
        try (InputStream in = new FileInputStream(doom2)) { b = ManagedGames.importGame(root, doom2.getName(), in, doom2.length(), ignored -> {}); }
        File cancelRoot = new File(dir, "cancelled");
        try (InputStream in = new FileInputStream(doom)) {
            try { ManagedGames.importGame(cancelRoot, doom.getName(), in, doom.length(), bytes -> { if (bytes > 0) throw new InterruptedIOException("cancelled"); }); throw new AssertionError("cancel ignored"); }
            catch (InterruptedIOException expected) { }
        }
        if (cancelRoot.list().length != 0) throw new AssertionError("cancel left partial file");
        if (!a.wad.isFile() || !b.wad.isFile() || ManagedGames.list(root).size() != 2 || a.wad.equals(b.wad)) throw new AssertionError();
        try (InputStream in = new FileInputStream(doom)) { ManagedGames.importGame(root, doom.getName(), in, doom.length() + 1, ignored -> {}); throw new AssertionError("size mismatch accepted"); } catch (IOException expected) { }
        for (String path : args) System.out.println("real sample: " + new File(path).getName() + " " + WadInfo.read(new File(path)).size + " bytes");
        System.out.println("WAD validation and multiple-file library: PASS");
    }
}
