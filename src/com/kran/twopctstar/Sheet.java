package com.kran.twopctstar;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

/** The themed panel that slides up from the bottom; every menu in the app is one. */
public final class Sheet {
    public interface Toggled { void set(boolean on); }

    private final Activity a;
    private final Theme theme;
    private final float dp;
    final Dialog dialog;
    final LinearLayout box, body;
    private LinearLayout buttons;
    private View footer;

    Sheet(Activity a, Theme theme, String title, String subtitle) {
        this.a = a;
        this.theme = theme;
        dp = a.getResources().getDisplayMetrics().density;
        dialog = new Dialog(a, android.R.style.Theme_Material_Dialog_NoActionBar);
        box = new LinearLayout(a) {
            @Override
            protected void onMeasure(int w, int h) {
                int max = (int) (a().getResources().getDisplayMetrics().heightPixels * 0.82f);
                // the keyboard leaves less room than the screen has, so stay within what is offered
                if (View.MeasureSpec.getMode(h) != View.MeasureSpec.UNSPECIFIED) max = Math.min(max, View.MeasureSpec.getSize(h));
                super.onMeasure(w, View.MeasureSpec.makeMeasureSpec(max, View.MeasureSpec.AT_MOST));
            }
        };
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(panel(a, theme, 28, true));
        box.setPadding(px(14), px(10), px(14), px(14));
        View handle = new View(a);
        handle.setBackground(round(theme.accent, 3));
        LinearLayout.LayoutParams h = new LinearLayout.LayoutParams(px(44), px(5));
        h.gravity = Gravity.CENTER_HORIZONTAL;
        h.bottomMargin = px(10);
        box.addView(handle, h);
        TextView t = text(a, title, 22, theme.accent);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        t.setPadding(px(6), 0, px(6), 0);
        box.addView(t);
        if (subtitle != null) {
            TextView s = text(a, subtitle, 14, theme.text);
            s.setAlpha(0.7f);
            s.setPadding(px(6), px(2), px(6), 0);
            box.addView(s);
        }
        body = new LinearLayout(a);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(0, px(8), 0, 0);
    }

    private Context a() { return a; }

    private int px(float v) { return Math.round(v * dp); }

    private GradientDrawable round(int color, float radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(radius * dp);
        return g;
    }

    /** Solid themed background with a faint accent glow along the top edge. */
    static GradientDrawable panel(Context c, Theme theme, float radius, boolean topOnly) {
        float r = radius * c.getResources().getDisplayMetrics().density;
        int solid = theme.panel | 0xff000000;
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{mix(solid, theme.accent, 0.09f), solid, solid});
        g.setCornerRadii(topOnly ? new float[]{r, r, r, r, 0, 0, 0, 0} : new float[]{r, r, r, r, r, r, r, r});
        g.setStroke(Math.max(1, Math.round(r / radius)), (theme.accent & 0x00ffffff) | 0x44000000);
        return g;
    }

    static int mix(int a, int b, float k) {
        int out = 0xff000000;
        for (int s = 0; s <= 16; s += 8) out |= (int) (((a >> s) & 255) * (1 - k) + ((b >> s) & 255) * k) << s;
        return out;
    }

    /** Sizes are in dp so large system fonts do not break the layout apart. */
    static TextView text(Context c, CharSequence s, float size, int color) {
        TextView t = new TextView(c);
        t.setText(s);
        float scale = Math.min(1.15f, c.getResources().getConfiguration().fontScale);
        t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, size * scale);
        t.setTextColor(color);
        return t;
    }

    static void redden(View v, Theme theme) {
        if (!theme.red) {
            v.setLayerType(View.LAYER_TYPE_NONE, null);
            return;
        }
        Paint red = new Paint();
        red.setColorFilter(new ColorMatrixColorFilter(new ColorMatrix(new float[]{
                .5f, .5f, .3f, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1, 0})));
        v.setLayerType(View.LAYER_TYPE_HARDWARE, red);
    }

    private LinearLayout rowBase() {
        LinearLayout r = new LinearLayout(a);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(px(10), px(9), px(12), px(9));
        r.setMinimumHeight(px(56));
        r.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33ffffff), round((theme.button & 0x00ffffff) | 0x99000000, 16), null));
        return r;
    }

    private void addRow(View r) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.bottomMargin = px(6);
        body.addView(r, p);
    }

    /** Icon bubble, title and optional second line. */
    private View fill(LinearLayout r, int icon, int[] swatch, String title, String sub) {
        if (icon != 0 || swatch != null) {
            ImageView i = new ImageView(a);
            if (swatch != null) {
                GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, swatch);
                g.setShape(GradientDrawable.OVAL);
                g.setStroke(px(1), 0x66ffffff);
                i.setBackground(g);
            } else {
                i.setImageResource(icon);
                i.setImageTintList(ColorStateList.valueOf(theme.accent));
                i.setPadding(px(8), px(8), px(8), px(8));
                GradientDrawable g = round((theme.accent & 0x00ffffff) | 0x26000000, 20);
                i.setBackground(g);
            }
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(px(40), px(40));
            p.rightMargin = px(12);
            r.addView(i, p);
        }
        LinearLayout words = new LinearLayout(a);
        words.setOrientation(LinearLayout.VERTICAL);
        words.addView(text(a, title, 16, theme.text));
        if (sub != null) {
            TextView s = text(a, sub, 12.5f, theme.text);
            s.setAlpha(0.65f);
            s.setMaxLines(2);
            s.setEllipsize(TextUtils.TruncateAt.END);
            words.addView(s);
        }
        r.addView(words, new LinearLayout.LayoutParams(0, -2, 1));
        return r;
    }

    Sheet section(String name) {
        TextView t = text(a, name.toUpperCase(java.util.Locale.ROOT), 11.5f, theme.accent);
        t.setLetterSpacing(0.14f);
        t.setPadding(px(8), px(8), 0, px(6));
        body.addView(t);
        return this;
    }

    /** A row that closes the sheet and then runs the action. */
    Sheet row(int icon, String title, String sub, final Runnable action) {
        LinearLayout r = rowBase();
        fill(r, icon, null, title, sub);
        TextView go = text(a, "›", 22, theme.accent);
        r.addView(go);
        r.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                dialog.dismiss();
                action.run();
            }
        });
        addRow(r);
        return this;
    }

    Sheet toggle(int icon, String title, String sub, boolean on, final Toggled change) {
        LinearLayout r = rowBase();
        fill(r, icon, null, title, sub);
        final Switch s = new Switch(a);
        s.setChecked(on);
        int[][] states = {{android.R.attr.state_checked}, {}};
        s.setThumbTintList(new ColorStateList(states, new int[]{theme.accent, 0xffb0b0b0}));
        s.setTrackTintList(new ColorStateList(states, new int[]{(theme.accent & 0x00ffffff) | 0x77000000, 0x55ffffff}));
        s.setClickable(false);
        r.addView(s);
        r.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                s.setChecked(!s.isChecked());
                change.set(s.isChecked());
            }
        });
        addRow(r);
        return this;
    }

    Sheet choice(int[] swatch, String title, String sub, boolean selected, final Runnable pick) {
        LinearLayout r = rowBase();
        fill(r, 0, swatch, title, sub);
        if (selected) {
            r.addView(text(a, "✓", 20, theme.accent));
            GradientDrawable g = round((theme.accent & 0x00ffffff) | 0x26000000, 16);
            g.setStroke(px(1.5f), theme.accent);
            r.setBackground(g);
        }
        r.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                dialog.dismiss();
                pick.run();
            }
        });
        addRow(r);
        return this;
    }

    Sheet message(String s) {
        TextView t = text(a, s, 15, theme.text);
        t.setLineSpacing(px(3), 1);
        t.setPadding(px(8), px(4), px(8), px(8));
        body.addView(t);
        return this;
    }

    /** Buttons share one line at the bottom; the primary one is filled with the accent color. */
    Sheet button(String label, boolean primary, final Runnable action) {
        if (buttons == null) buttons = new LinearLayout(a);
        TextView b = text(a, label, 15, primary ? (theme.panel | 0xff000000) : theme.text);
        b.setGravity(Gravity.CENTER);
        b.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        b.setMinimumHeight(px(48));
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x44ffffff), round(primary ? theme.accent : theme.button | 0xff000000, 24), null));
        b.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                dialog.dismiss();
                if (action != null) action.run();
            }
        });
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1);
        p.setMargins(px(3), px(6), px(3), 0);
        buttons.addView(b, p);
        return this;
    }

    /** Stays put under the scrolling rows, so it is still in view when the keyboard is up. */
    Sheet footer(View v) {
        footer = v;
        return this;
    }

    /** Shows the sheet. Pass a list to fill the middle instead of the rows. */
    void show(View list) {
        if (list != null) {
            box.addView(body);
            box.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));
        } else {
            ScrollView s = new ScrollView(a);
            s.addView(body);
            box.addView(s, new LinearLayout.LayoutParams(-1, -2, 1));
        }
        if (footer != null) box.addView(footer);
        if (buttons != null) box.addView(buttons);
        redden(box, theme);
        dialog.setContentView(box);
        Window w = dialog.getWindow();
        w.setBackgroundDrawable(new ColorDrawable(0));
        w.getDecorView().setPadding(0, 0, 0, 0);
        w.setGravity(Gravity.BOTTOM);
        w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, list != null
                ? (int) (a.getResources().getDisplayMetrics().heightPixels * 0.82f) : ViewGroup.LayoutParams.WRAP_CONTENT);
        w.setNavigationBarColor(theme.panel | 0xff000000);
        w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        dialog.show();
    }

    void show() { show(null); }
}
