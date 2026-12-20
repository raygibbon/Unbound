package org.riftdeck.app;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;

/** Draws the supplied transparent-centre frame without scaling its corners. */
final class MetalFrameDrawable extends Drawable {
    private final Bitmap image;
    private final int leftInset, topInset, rightInset, bottomInset, border;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    MetalFrameDrawable(Bitmap image, int left, int top, int right, int bottom, int border) { this.image = image; leftInset = left; topInset = top; rightInset = right; bottomInset = bottom; this.border = border; }
    @Override public void draw(Canvas canvas) {
        Rect bounds = getBounds(); int w = bounds.width(), h = bounds.height(); if (w <= 0 || h <= 0) return;
        int left = Math.min(leftInset, image.getWidth() / 2), right = Math.min(rightInset, image.getWidth() / 2);
        int top = Math.min(topInset, image.getHeight() / 2), bottom = Math.min(bottomInset, image.getHeight() / 2);
        int dx = Math.min(border, w / 2), dy = Math.min(border, h / 2);
        int[] xs = {0, left, image.getWidth() - right, image.getWidth()};
        int[] ys = {0, top, image.getHeight() - bottom, image.getHeight()};
        int[] xd = {bounds.left, bounds.left + dx, bounds.right - dx, bounds.right};
        int[] yd = {bounds.top, bounds.top + dy, bounds.bottom - dy, bounds.bottom};
        for (int y = 0; y < 3; y++) for (int x = 0; x < 3; x++) {
            if (x == 1 && y == 1) continue;
            canvas.drawBitmap(image, new Rect(xs[x], ys[y], xs[x + 1], ys[y + 1]), new Rect(xd[x], yd[y], xd[x + 1], yd[y + 1]), paint);
        }
    }
    @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); invalidateSelf(); }
    @Override public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); invalidateSelf(); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
