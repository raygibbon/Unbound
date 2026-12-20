package org.riftdeck.app;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;

/** Synthetic read-only document for exercising production materialisation. */
public final class PrivateContentTestProvider extends ContentProvider {
    static final byte[] DATA = "private-content-test-payload".getBytes(java.nio.charset.StandardCharsets.UTF_8);
    @Override public boolean onCreate() { return true; }
    @Override public Cursor query(Uri uri, String[] projection, String selection, String[] args, String sort) {
        MatrixCursor result = new MatrixCursor(new String[]{OpenableColumns.SIZE});
        long size = "/huge".equals(uri.getPath()) ? Long.MAX_VALUE : DATA.length + ("/short".equals(uri.getPath()) ? 1 : 0);
        result.addRow(new Object[]{size});
        return result;
    }
    @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (!"/source".equals(uri.getPath()) && !"/short".equals(uri.getPath())) throw new FileNotFoundException("synthetic source unavailable");
        try {
            ParcelFileDescriptor[] pipe = ParcelFileDescriptor.createPipe();
            new Thread(() -> {
                try (FileOutputStream out = new FileOutputStream(pipe[1].getFileDescriptor())) { out.write(DATA); }
                catch (java.io.IOException ignored) { }
                finally { try { pipe[1].close(); } catch (java.io.IOException ignored) { } }
            }).start();
            return pipe[0];
        } catch (java.io.IOException e) { throw new FileNotFoundException(e.getMessage()); }
    }
    @Override public String getType(Uri uri) { return "application/octet-stream"; }
    @Override public Uri insert(Uri uri, ContentValues values) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri uri, String selection, String[] args) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri uri, ContentValues values, String selection, String[] args) { throw new UnsupportedOperationException(); }
}
