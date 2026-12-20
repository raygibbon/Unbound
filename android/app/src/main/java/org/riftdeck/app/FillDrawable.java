package org.riftdeck.app;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;

/** Wraps a drawable for use as a background without leaking intrinsic size into view measurement. */
final class FillDrawable extends Drawable implements Drawable.Callback {
    private final Drawable inner;
    FillDrawable(Drawable inner) { this.inner = inner; if (inner != null) inner.setCallback(this); }
    @Override public int getIntrinsicWidth() { return -1; }
    @Override public int getIntrinsicHeight() { return -1; }
    @Override public int getMinimumWidth() { return 0; }
    @Override public int getMinimumHeight() { return 0; }
    @Override protected void onBoundsChange(Rect bounds) { if (inner != null) inner.setBounds(bounds); }
    @Override public void draw(Canvas canvas) { if (inner != null) { inner.setBounds(getBounds()); inner.draw(canvas); } }
    @Override public void setAlpha(int alpha) { if (inner != null) inner.setAlpha(alpha); }
    @Override public void setColorFilter(ColorFilter colorFilter) { if (inner != null) inner.setColorFilter(colorFilter); }
    @Override public int getOpacity() { return inner != null ? inner.getOpacity() : PixelFormat.TRANSLUCENT; }
    @Override public boolean isStateful() { return inner != null && inner.isStateful(); }
    @Override protected boolean onStateChange(int[] state) { if (inner != null && inner.setState(state)) { invalidateSelf(); return true; } return false; }
    @Override public void invalidateDrawable(Drawable who) { invalidateSelf(); }
    @Override public void scheduleDrawable(Drawable who, Runnable what, long when) { scheduleSelf(what, when); }
    @Override public void unscheduleDrawable(Drawable who, Runnable what) { unscheduleSelf(what); }
}
