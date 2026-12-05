package vn.ltt.linkmouse;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.os.Build;
import android.graphics.drawable.Drawable;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Bộ dựng giao diện dùng chung: bảng màu cùng tông với ứng dụng trên máy tính. */
final class Ui {
    static final int BG = Color.rgb(8, 16, 30), PANEL = Color.rgb(15, 28, 48), CARD = Color.rgb(20, 38, 62), CYAN = Color.rgb(103, 232, 249),
            MUTED = Color.rgb(139, 160, 183), GREEN = Color.rgb(22, 128, 89), RED = Color.rgb(166, 55, 70), BLUE = Color.rgb(32, 96, 160),
            SLATE = Color.rgb(35, 59, 86), LINE = Color.rgb(40, 66, 98),
            ERR = Color.rgb(255, 92, 92), OK = Color.rgb(110, 231, 160), WARN = Color.rgb(255, 196, 86);

    private Ui() { }

    static int dp(Context c, float v) { return (int) (v * c.getResources().getDisplayMetrics().density + 0.5f); }

    static Drawable round(Context c, int color, int radiusDp, int strokeColor) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(c, radiusDp));
        if (strokeColor != 0) g.setStroke(dp(c, 1), strokeColor);
        return g;
    }

    static Drawable gradient(Context c, int from, int to, int radiusDp) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{from, to});
        g.setCornerRadius(dp(c, radiusDp));
        return g;
    }

    static Drawable pressable(Context c, Drawable base) {
        if (Build.VERSION.SDK_INT >= 21) return new RippleDrawable(ColorStateList.valueOf(Color.argb(60, 255, 255, 255)), base, null);
        return base;
    }

    static TextView text(Context c, String s, int sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s); t.setTextSize(sp); t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    static TextView label(Context c, String s) {
        TextView t = text(c, s, 11, Color.rgb(135, 206, 250), true);
        t.setPadding(dp(c, 2), dp(c, 14), 0, dp(c, 4));
        return t;
    }

    static EditText field(Context c, String value, int inputType) {
        EditText e = new EditText(c);
        e.setText(value); e.setInputType(inputType); e.setSingleLine(true);
        e.setTextColor(Color.WHITE); e.setHintTextColor(Color.rgb(90, 110, 135));
        e.setBackground(round(c, PANEL, 10, LINE));
        e.setPadding(dp(c, 14), dp(c, 12), dp(c, 14), dp(c, 12));
        return e;
    }

    static Button button(Context c, String s, int color) {
        Button b = new Button(c);
        b.setText(s); b.setTextColor(Color.WHITE); b.setAllCaps(false); b.setTextSize(14); b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setGravity(Gravity.CENTER);
        b.setStateListAnimator(null);
        b.setBackground(pressable(c, gradient(c, lighten(color), color, 12)));
        b.setMinHeight(dp(c, 48)); b.setMinimumHeight(dp(c, 48));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(c, 10);
        b.setLayoutParams(lp);
        return b;
    }

    static void recolor(Button b, int color) { b.setBackground(pressable(b.getContext(), gradient(b.getContext(), lighten(color), color, 12))); }

    static int lighten(int color) {
        return Color.rgb(Math.min(255, Color.red(color) + 28), Math.min(255, Color.green(color) + 28), Math.min(255, Color.blue(color) + 28));
    }

    static LinearLayout card(Context c, int fromColor, int toColor) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(c, 18), dp(c, 16), dp(c, 18), dp(c, 16));
        l.setBackground(pressable(c, gradient(c, fromColor, toColor, 18)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(c, 14);
        l.setLayoutParams(lp);
        l.setClickable(true);
        return l;
    }

    /** Hàng nút chọn một trong nhiều giá trị. */
    static LinearLayout segmented(final Context c, final String[] options, int selected, final java.util.function.IntConsumer onPick) {
        final LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setBackground(round(c, PANEL, 10, LINE));
        row.setPadding(dp(c, 3), dp(c, 3), dp(c, 3), dp(c, 3));
        final TextView[] tabs = new TextView[options.length];
        for (int i = 0; i < options.length; i++) {
            final int index = i;
            TextView t = text(c, options[i], 13, Color.WHITE, true);
            t.setGravity(Gravity.CENTER);
            t.setPadding(dp(c, 8), dp(c, 9), dp(c, 8), dp(c, 9));
            row.addView(t, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            tabs[i] = t;
            t.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { paintSegments(c, tabs, index); onPick.accept(index); }
            });
        }
        paintSegments(c, tabs, selected);
        return row;
    }

    private static void paintSegments(Context c, TextView[] tabs, int selected) {
        for (int i = 0; i < tabs.length; i++) {
            tabs[i].setBackground(i == selected ? round(c, BLUE, 8, 0) : null);
            tabs[i].setTextColor(i == selected ? Color.WHITE : MUTED);
        }
    }

    static View space(Context c, int h) { View v = new View(c); v.setLayoutParams(new LinearLayout.LayoutParams(1, dp(c, h))); return v; }
}
