package org.riftdeck.app;

import android.content.Context;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Small reusable UI builders for the launcher screens. */
final class UiKit {
    private UiKit() {}

    static LinearLayout row(Context c, int gravity) {
        LinearLayout l = new LinearLayout(c); l.setOrientation(LinearLayout.HORIZONTAL); l.setGravity(gravity); return l;
    }
    static LinearLayout column(Context c) {
        LinearLayout l = new LinearLayout(c); l.setOrientation(LinearLayout.VERTICAL); return l;
    }
    static void addCard(LinearLayout parent, View child, UnboundTheme theme, int marginDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        int m = theme.dp(marginDp); lp.setMargins(0, m, 0, m); parent.addView(child, lp);
    }
    static LinearLayout sectionCard(Context c, UnboundTheme theme) {
        LinearLayout card = column(c);
        card.setBackground(theme.rounded(UnboundTheme.CARD, UnboundTheme.BORDER_SOFT, theme.dp(1), theme.dp(12)));
        int p = theme.dp(14); card.setPadding(p, p, p, p);
        return card;
    }
    static TextView sectionTitle(Context c, UnboundTheme theme, String text) {
        TextView t = theme.title(text, 18); t.setPadding(0, 0, 0, theme.dp(6)); return t;
    }
    static TextView sectionSub(Context c, UnboundTheme theme, String text) {
        TextView t = theme.muted(text, 13); t.setPadding(0, 0, 0, theme.dp(8)); return t;
    }
    static View divider(Context c, UnboundTheme theme) {
        View v = new View(c); v.setBackgroundColor(UnboundTheme.BORDER_SOFT);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, Math.max(1, theme.dp(1)));
        lp.setMargins(0, theme.dp(8), 0, theme.dp(8)); v.setLayoutParams(lp); return v;
    }
    static Button actionButton(Context c, UnboundTheme theme, String text, boolean primary, View.OnClickListener click) {
        Button b = new Button(c); b.setText(text); theme.styleButton(b, primary); b.setOnClickListener(click); return b;
    }
    static LinearLayout pill(Context c, UnboundTheme theme, String text, boolean active) {
        LinearLayout p = new LinearLayout(c); p.setOrientation(LinearLayout.HORIZONTAL);
        p.setBackground(theme.chipBackground(active));
        int h = theme.dp(8); int v = theme.dp(6); p.setPadding(theme.dp(12), v, theme.dp(12), v);
        TextView t = theme.label(text, 12); t.setTextColor(active ? UnboundTheme.ACCENT_STRONG : UnboundTheme.TEXT_MUTED);
        t.setPadding(0,0,0,0); p.addView(t); p.setGravity(Gravity.CENTER_VERTICAL);
        return p;
    }
    static void styleIconButton(Button b, UnboundTheme theme) {
        theme.styleButton(b, false); b.setMinWidth(theme.dp(44)); b.setPadding(theme.dp(10), theme.dp(6), theme.dp(10), theme.dp(6));
    }
}
