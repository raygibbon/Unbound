package org.riftdeck.app;

import android.content.Context;
import android.net.Uri;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.UUID;
import static org.junit.Assert.*;

public final class PrivateContentTest {
    private static final Uri SOURCE = Uri.parse("content://org.riftdeck.app.test.privatecontent/source");
    private static final Uri MISSING = Uri.parse("content://org.riftdeck.app.test.privatecontent/missing");
    @Test public void copiesVerifiesReusesAndRejectsInvalidContent() throws Exception {
        Context application = InstrumentationRegistry.getInstrumentation().getTargetContext();
        PrivateContentTestProvider provider = new PrivateContentTestProvider();
        provider.attachInfo(application, null);
        android.content.ContentResolver resolver = android.content.ContentResolver.wrap(provider);
        Context context = new android.content.ContextWrapper(application) {
            @Override public android.content.ContentResolver getContentResolver() { return resolver; }
        };
        File root = new File(context.getCacheDir(), "private-content-test-" + UUID.randomUUID());
        assertTrue(root.mkdirs());
        try {
            String hash = ManagedGames.hash(new java.io.ByteArrayInputStream(PrivateContentTestProvider.DATA));
            File copy = PrivateContent.materialize(context, root, SOURCE, "test.pk3", hash, null);
            assertEquals(hash, ManagedGames.hash(copy));
            assertTrue(PrivateContent.hasLocalCopy(root, "test.pk3", hash));
            assertEquals(copy, PrivateContent.verifiedCopy(root, "test.pk3", hash, null));
            ContentCatalog.Entry offline = new ContentCatalog.Entry("stable-library-id", MISSING.toString(),
                null, "test.pk3", ContentCatalog.GAMES, hash, copy.length(), 0, false);
            ManagedGames.Game reference = LibraryRepository.localAwareReference(offline, root);
            assertTrue(reference.available);
            assertEquals("stable-library-id", reference.hash);
            assertEquals(MISSING.toString(), reference.uri);
            assertEquals(1, LibrarySelection.availableGames(java.util.Collections.singletonList(reference)).size());
            assertEquals(copy, PrivateContent.forLaunch(context, root, "test.pk3", hash,
                () -> { throw new IOException("Original source offline"); }, null));
            assertEquals(copy, PrivateContent.materialize(context, root, MISSING, "test.pk3", hash, null));
            try (FileOutputStream out = new FileOutputStream(copy)) { out.write(1); }
            assertNull(PrivateContent.verifiedCopy(root, "test.pk3", hash, null));
            try {
                PrivateContent.forLaunch(context, root, "test.pk3", hash,
                    () -> { throw new IOException("Original source offline"); }, null);
                fail("Corrupt local content must not launch when the source is offline");
            } catch (IOException expected) { assertTrue(expected.getMessage().contains("offline")); }
            try {
                PrivateContent.materialize(context, root, MISSING, "test.pk3", hash, null);
                fail("A corrupt local copy and unavailable source must not launch");
            } catch (IOException expected) { /* no provider-backed fallback */ }
            assertEquals(hash, ManagedGames.hash(PrivateContent.materialize(context, root, SOURCE, "test.pk3", hash, null)));
            File alias = PrivateContent.verifiedCopy(root, "renamed.pk3", hash, null);
            assertEquals(copy, alias);
            File duplicate = new File(copy.getParentFile(), "duplicate.pk3");
            try (FileOutputStream out = new FileOutputStream(duplicate)) { out.write(PrivateContentTestProvider.DATA); }
            PrivateContent.verifiedCopy(root, "test.pk3", hash, null);
            assertFalse(duplicate.exists());
            assertEquals(hash, ManagedGames.hash(copy));
            try {
                PrivateContent.materialize(context, root, SOURCE, "mismatch.pk3", "0000000000000000000000000000000000000000000000000000000000000000", null);
                fail("A fingerprint mismatch must fail");
            } catch (IOException expected) { assertTrue(expected.getMessage().contains("fingerprint")); }
            try {
                PrivateContent.materialize(context, root, MISSING, "missing.pk3", "1111111111111111111111111111111111111111111111111111111111111111", null);
                fail("An unavailable source must fail");
            } catch (IOException expected) { /* no provider-backed fallback */ }
            try {
                PrivateContent.materialize(context, root, SOURCE, "../bad.pk3", hash, null);
                fail("Invalid names must fail");
            } catch (IOException expected) { /* rejected */ }
            try {
                PrivateContent.materialize(context, root, Uri.parse("content://org.riftdeck.app.test.privatecontent/huge"),
                    "huge.pk3", "2222222222222222222222222222222222222222222222222222222222222222", null);
                fail("Insufficient space must prevent materialisation");
            } catch (IOException expected) { assertTrue(expected.getMessage().contains("storage")); }
            String shortHash = "3333333333333333333333333333333333333333333333333333333333333333";
            try {
                PrivateContent.materialize(context, root, Uri.parse("content://org.riftdeck.app.test.privatecontent/short"),
                    "short.pk3", shortHash, null);
                fail("A truncated copy must fail");
            } catch (IOException expected) { assertTrue(expected.getMessage().contains("size")); }
            File shortDir = new File(new File(root, "content"), shortHash);
            assertEquals(0, shortDir.list().length);
            File restartRoot = new File(root, "restart");
            File restartDir = new File(new File(restartRoot, "content"), hash);
            assertTrue(restartDir.mkdirs());
            File partial = new File(restartDir, "copy-interrupted.part");
            try (FileOutputStream out = new FileOutputStream(partial)) { out.write(1); }
            assertFalse(PrivateContent.hasLocalCopy(restartRoot, "test.pk3", hash));
            File recovered = PrivateContent.materialize(context, restartRoot, SOURCE, "test.pk3", hash, null);
            assertEquals(hash, ManagedGames.hash(recovered));
            assertTrue(partial.exists());
            File sentinel = new File(root, "profile-sentinel");
            assertTrue(sentinel.createNewFile());
            boolean listed = false;
            for (LocalResourceStorage.Item item : LocalResourceStorage.list(root)) if (hash.equals(item.hash)) listed = true;
            assertTrue(listed);
            try { LocalResourceStorage.remove(root, "../profile-sentinel"); fail("Invalid identity must fail"); }
            catch (IOException expected) { /* no traversal */ }
            try (EngineLock held = EngineLock.acquire(root, 0)) {
                try (EngineLock ignored = EngineLock.acquire(root, 0)) { fail("A running engine must block removal"); }
                catch (IOException expected) { assertTrue(copy.exists()); }
            }
            LocalResourceStorage.remove(root, hash);
            assertFalse(copy.exists());
            assertTrue(sentinel.exists());
        } finally { deleteTree(root); }
    }
    private static void deleteTree(File path) {
        File[] children = path.listFiles();
        if (children != null) for (File child : children) deleteTree(child);
        path.delete();
    }
}
