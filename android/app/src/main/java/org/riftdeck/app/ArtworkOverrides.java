package org.riftdeck.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;

/** Content-hash keyed presentation overrides, independent of game and mod files. */
final class ArtworkOverrides {
    private final Context context;
    private final android.util.LruCache<String, Bitmap> cache = new android.util.LruCache<String, Bitmap>(8 * 1024 * 1024) {
        @Override protected int sizeOf(String key, Bitmap bitmap) { return bitmap.getByteCount(); }
    };
    ArtworkOverrides(Context context) { this.context = context; }
    private File file(String kind, String hash) {
        if (!(kind.matches("game|mod") && hash.matches("[0-9a-f]{64}")) &&
            !(kind.equals("pack") && GamePackLibrary.validId(hash))) throw new IllegalArgumentException("Invalid content identity");
        return new File(new File(context.getFilesDir(), "appearance/artwork"), kind + "-" + hash + ".png");
    }
    String name(String kind, String hash, String fallback) {
        return context.getSharedPreferences("unbound_artwork", Context.MODE_PRIVATE).getString(kind + ".name." + hash, fallback);
    }
    void setName(String kind, String hash, String name) {
        file(kind, hash); context.getSharedPreferences("unbound_artwork", Context.MODE_PRIVATE).edit().putString(kind + ".name." + hash, name).apply();
    }
    void resetName(String kind, String hash) { file(kind, hash); context.getSharedPreferences("unbound_artwork", Context.MODE_PRIVATE).edit().remove(kind + ".name." + hash).apply(); }
    Drawable get(String kind, String hash) {
        File image = file(kind, hash); if (!image.isFile()) return null;
        String key = kind + ":" + hash + ":" + image.lastModified() + ":" + image.length();
        Bitmap bitmap = cache.get(key);
        if (bitmap == null) {
            BitmapFactory.Options bounds = new BitmapFactory.Options(); bounds.inJustDecodeBounds = true; BitmapFactory.decodeFile(image.getPath(), bounds);
            if (bounds.outWidth < 1 || bounds.outHeight < 1 || bounds.outWidth > 4096 || bounds.outHeight > 4096) return null;
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inSampleSize = ArtworkSizing.sample(bounds.outWidth, bounds.outHeight, 512);
            bitmap = BitmapFactory.decodeFile(image.getPath(), options); if (bitmap == null) return null;
            cache.put(key, bitmap);
        }
        return new BitmapDrawable(context.getResources(), bitmap);
    }
    void remove(String kind, String hash) throws IOException { File f = file(kind, hash); if (f.exists() && !f.delete()) throw new IOException("Cannot remove artwork"); cache.evictAll(); }
    boolean copyPackArtwork(String sourceId, String destinationId) throws IOException {
        File source = file("pack", sourceId), destination = file("pack", destinationId);
        if (!source.isFile()) return false;
        try (InputStream in = new java.io.FileInputStream(source)) { AtomicFiles.copy(in, destination); }
        return true;
    }
    void importImage(String kind, String hash, Uri uri) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (InputStream in = context.getContentResolver().openInputStream(uri)) {
            if (in == null) throw new IOException("Cannot open image"); byte[] buffer = new byte[32768]; int n;
            while ((n = in.read(buffer)) != -1) { if (bytes.size() + n > 12 * 1024 * 1024) throw new IOException("Image exceeds 12 MB"); bytes.write(buffer, 0, n); }
        }
        byte[] data = bytes.toByteArray(); BitmapFactory.Options opts = new BitmapFactory.Options(); opts.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(data, 0, data.length, opts);
        if (opts.outWidth < 1 || opts.outHeight < 1 || opts.outWidth > 4096 || opts.outHeight > 4096 ||
            !("image/png".equals(opts.outMimeType) || "image/jpeg".equals(opts.outMimeType) || "image/webp".equals(opts.outMimeType))) throw new IOException("Expected a PNG, JPEG or WebP image no larger than 4096 × 4096");
        opts.inJustDecodeBounds = false; opts.inSampleSize = Math.max(1, Math.max(opts.outWidth, opts.outHeight) / 1024);
        Bitmap bitmap = BitmapFactory.decodeByteArray(data, 0, data.length, opts); if (bitmap == null) throw new IOException("Image is corrupt");
        // EXIF is read only from the already bounded byte array; transforms apply before PNG storage.
        try {
            android.media.ExifInterface exif = new android.media.ExifInterface(new ByteArrayInputStream(data));
            int orientation = exif.getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, android.media.ExifInterface.ORIENTATION_NORMAL);
            android.graphics.Matrix matrix = new android.graphics.Matrix();
            switch (orientation) {
                case android.media.ExifInterface.ORIENTATION_FLIP_HORIZONTAL: matrix.setScale(-1, 1); break;
                case android.media.ExifInterface.ORIENTATION_ROTATE_180: matrix.setRotate(180); break;
                case android.media.ExifInterface.ORIENTATION_FLIP_VERTICAL: matrix.setScale(1, -1); break;
                case android.media.ExifInterface.ORIENTATION_TRANSPOSE: matrix.setRotate(90); matrix.postScale(-1, 1); break;
                case android.media.ExifInterface.ORIENTATION_ROTATE_90: matrix.setRotate(90); break;
                case android.media.ExifInterface.ORIENTATION_TRANSVERSE: matrix.setRotate(-90); matrix.postScale(-1, 1); break;
                case android.media.ExifInterface.ORIENTATION_ROTATE_270: matrix.setRotate(-90); break;
                default: break;
            }
            if (!matrix.isIdentity()) { Bitmap oriented = Bitmap.createBitmap(bitmap, 0, 0, bitmap.getWidth(), bitmap.getHeight(), matrix, true); if (oriented != bitmap) bitmap.recycle(); bitmap = oriented; }
        } catch (IOException ignored) { /* PNG and WebP may have no EXIF metadata. */ }
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        try { if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, png)) throw new IOException("Cannot encode image"); } finally { bitmap.recycle(); }
        File target = file(kind, hash), dir = target.getParentFile(); if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("Cannot create artwork directory");
        AtomicFiles.copy(new ByteArrayInputStream(png.toByteArray()), target);
        cache.evictAll();
    }
}
