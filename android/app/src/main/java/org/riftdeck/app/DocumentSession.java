package org.riftdeck.app;

import android.content.ContentResolver;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.system.ErrnoException;
import android.system.Os;
import android.system.OsConstants;
import java.io.Closeable;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

/** Maps private, empty path markers to documents for one engine process. */
final class DocumentSession implements Closeable {
    private final ContentResolver resolver;
    private final File directory;
    private final boolean traceStorage;
    private final String session;
    private final HashMap<String, Uri> documents = new HashMap<>();
    private final List<File> markers = new ArrayList<>(), parents = new ArrayList<>();

    DocumentSession(ContentResolver resolver, File cache, boolean traceStorage, String session) throws IOException {
        this.resolver = resolver;
        this.traceStorage = traceStorage;
        this.session = session;
        File temp = File.createTempFile("documents-", ".session", cache);
        if (!temp.delete() || !temp.mkdir()) throw new IOException("Cannot create document session");
        directory = temp;
    }
    String open(Uri uri, String name) throws IOException {
        if (uri == null || !"content".equals(uri.getScheme())) throw new IOException("Expected a document URI");
        if (name == null || name.isEmpty() || name.equals(".") || name.equals("..") ||
            name.indexOf('/') >= 0 || name.indexOf('\\') >= 0 || name.indexOf('\0') >= 0)
            throw new IOException("Invalid document name");
        long validationStart = traceStorage ? android.os.SystemClock.elapsedRealtimeNanos() : 0;
        boolean valid = false;
        // Validate independently opened descriptors and fail early for streaming providers.
        try (ParcelFileDescriptor first = openSeekable(uri, name); ParcelFileDescriptor second = openSeekable(uri, name)) {
            try {
                long original = Os.lseek(first.getFileDescriptor(), 0, OsConstants.SEEK_CUR);
                Os.lseek(second.getFileDescriptor(), original == 0 ? 1 : 0, OsConstants.SEEK_SET);
                if (Os.lseek(first.getFileDescriptor(), 0, OsConstants.SEEK_CUR) != original)
                    throw new IOException("Provider cannot supply independent readers: " + name);
            } catch (ErrnoException e) { throw new IOException("Provider cannot seek: " + name, e); }
            valid = true;
        } finally {
            if (traceStorage) android.util.Log.i("UnboundPerf", "session=" + session +
                " storage_document_stage name=" + name + " elapsed_ns=" +
                (android.os.SystemClock.elapsedRealtimeNanos() - validationStart) + " success=" + valid);
        }
        File parent = new File(directory, Integer.toString(markers.size()));
        File marker = new File(parent, name);
        if (!parent.mkdir()) throw new IOException("Cannot create document marker directory");
        if (!marker.createNewFile()) { parent.delete(); throw new IOException("Cannot create document marker"); }
        documents.put(marker.getAbsolutePath(), uri); markers.add(marker); parents.add(parent);
        return marker.getAbsolutePath();
    }
    private ParcelFileDescriptor openSeekable(Uri uri, String name) throws IOException {
        long openStart = traceStorage ? android.os.SystemClock.elapsedRealtimeNanos() : 0;
        long openElapsed = 0, seekElapsed = 0;
        long size = -1;
        boolean success = false;
        ParcelFileDescriptor pfd = null;
        try {
            pfd = resolver.openFileDescriptor(uri, "r");
            openElapsed = traceStorage ? android.os.SystemClock.elapsedRealtimeNanos() - openStart : 0;
            if (pfd == null) throw new IOException("Provider could not open document");
            long seekStart = traceStorage ? android.os.SystemClock.elapsedRealtimeNanos() : 0;
            try { Os.lseek(pfd.getFileDescriptor(), 0, OsConstants.SEEK_CUR); }
            catch (ErrnoException e) { throw new IOException("Provider does not support seeking", e); }
            seekElapsed = traceStorage ? android.os.SystemClock.elapsedRealtimeNanos() - seekStart : 0;
            size = pfd.getStatSize();
            success = true;
            return pfd;
        } finally {
            if (!success && pfd != null) pfd.close();
            if (traceStorage) android.util.Log.i("UnboundPerf", "session=" + session +
                " storage_provider_open name=" + name + " open_ns=" +
                (openElapsed == 0 ? android.os.SystemClock.elapsedRealtimeNanos() - openStart : openElapsed) +
                " seek_ns=" + seekElapsed + " bytes=" + size + " success=" + success);
        }
    }
    /** -2 means an ordinary filesystem path; -1 means a registered document failed. */
    int openDescriptor(String path) {
        Uri uri = documents.get(path);
        if (uri == null) return -2;
        try { return openSeekable(uri, new File(path).getName()).detachFd(); }
        catch (IOException | SecurityException e) { android.util.Log.e("Unbound", "Cannot reopen content document", e); return -1; }
    }
    @Override public void close() {
        documents.clear();
        for (File marker : markers) marker.delete();
        for (File parent : parents) parent.delete();
        directory.delete(); markers.clear(); parents.clear();
    }
}
