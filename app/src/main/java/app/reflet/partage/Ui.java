package app.reflet.partage;

import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

/** Briques visuelles communes, reprises de la maquette. */
final class Ui {
    static final int WHITE = 0xFFFFFFFF, NIGHT_INK = 0xFF10141C, ORANGE = 0xFFFF6A45;
    static final int FILL = ViewGroup.LayoutParams.MATCH_PARENT, WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;

    interface Toggle { void set(boolean on); }

    final Context c;
    private final float density;
    final Typeface regular, semi, bold;
    final boolean dark;
    /** Fond, texte, texte secondaire, filets, surfaces, boutons, accent. */
    final int bg, ink, text, line, soft, button, accent;
    /** La scène : mur, sol, cadres, écran de l'ordinateur, page du téléphone. */
    final int stage, floor, frame, pc, card;
    /** L'écran « En direct » : fond, texte secondaire, commandes. */
    final int live, liveText, dock;

    Ui(Context c) {
        this.c = c;
        dark = (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        bg = dark ? 0xFF10141C : WHITE;
        ink = dark ? WHITE : NIGHT_INK;
        text = dark ? 0xFFB7BFCC : 0xFF4C5566;
        line = dark ? 0xFF2B3341 : 0xFFDFE3EA;
        soft = dark ? 0xFF1D2430 : 0xFFEEF1F6;
        button = dark ? 0xFF3F62F5 : 0xFF1B3FD6;
        accent = dark ? 0xFFAAB9FF : 0xFF1B3FD6;
        stage = dark ? 0xFF14277F : 0xFF1B3FD6;
        floor = dark ? 0xFF0F1E63 : 0xFF1735B5;
        frame = dark ? 0xFF05070D : 0xFF0E1530;
        pc = dark ? 0xFF2A3C94 : 0xFFC9D4FF;
        card = dark ? 0xFFDDE1EA : WHITE;
        live = dark ? bg : stage;
        liveText = dark ? text : 0xFFDDE4FF;
        dock = dark ? 0xFF232B38 : floor;
        density = c.getResources().getDisplayMetrics().density;
        regular = Typeface.createFromAsset(c.getAssets(), "fonts/sg400.ttf");
        semi = Typeface.createFromAsset(c.getAssets(), "fonts/sg600.ttf");
        bold = Typeface.createFromAsset(c.getAssets(), "fonts/sg700.ttf");
    }

    int dp(float v) { return Math.round(v * density); }

    LinearLayout col() {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    LinearLayout row() {
        LinearLayout l = new LinearLayout(c);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    LinearLayout.LayoutParams at(int w, int h, float top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.topMargin = dp(top);
        return p;
    }

    LinearLayout.LayoutParams weight(float left) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, WRAP, 1);
        p.leftMargin = dp(left);
        return p;
    }

    void space(LinearLayout l) { l.addView(new View(c), new LinearLayout.LayoutParams(1, dp(20), 1)); }

    TextView text(String s, float size, int weight, int color) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setTypeface(weight >= 700 ? bold : weight >= 600 ? semi : regular);
        t.setIncludeFontPadding(false);
        t.setLineSpacing(0, size >= 24 ? 1f : 1.12f);
        if (size >= 24) t.setLetterSpacing(-0.02f);
        return t;
    }

    TextView title(String s, float size, int color) {
        TextView t = text(s, size, 700, color);
        if (android.os.Build.VERSION.SDK_INT >= 28) t.setAccessibilityHeading(true);
        return t;
    }

    GradientDrawable shape(int color, float radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radius));
        return d;
    }

    void press(View v, GradientDrawable bg, float radius, int ripple) {
        v.setBackground(new RippleDrawable(ColorStateList.valueOf(ripple), bg, shape(WHITE, radius)));
    }

    Button button(String s, int bg, int fg, final Runnable r) {
        Button b = new Button(c);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextSize(17);
        b.setTextColor(fg);
        b.setTypeface(bold);
        b.setStateListAnimator(null);
        b.setMinHeight(dp(60));
        b.setMinimumHeight(dp(60));
        b.setPadding(dp(16), dp(8), dp(16), dp(8));
        press(b, shape(bg, 20), 20, fg == WHITE ? 0x33FFFFFF : 0x22000000);
        tap(b, r);
        return b;
    }

    Button primary(String s, Runnable r) { return button(s, button, WHITE, r); }
    Button secondary(String s, Runnable r) { return button(s, soft, ink, r); }

    void tap(View v, final Runnable r) {
        v.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View x) { r.run(); }
        });
    }

    ImageView icon(int res, int color, float size) {
        ImageView i = new ImageView(c);
        i.setImageResource(res);
        i.setColorFilter(color);
        i.setLayoutParams(new LinearLayout.LayoutParams(dp(size), dp(size)));
        return i;
    }

    View line(int color) {
        View v = new View(c);
        v.setBackgroundColor(color);
        v.setLayoutParams(new LinearLayout.LayoutParams(FILL, dp(1)));
        return v;
    }

    /** Ligne de réglage : icône (0 = aucune), titre, détail, élément à droite. */
    LinearLayout item(int icon, String title, String detail, View right) {
        LinearLayout r = row();
        r.setMinimumHeight(dp(68));
        if (icon != 0) r.addView(icon(icon, accent, 24));
        LinearLayout t = col();
        t.setPadding(0, dp(10), dp(12), dp(10));
        t.addView(text(title, 16, 600, ink));
        t.addView(text(detail, 14, 400, text), at(WRAP, WRAP, 3));
        r.addView(t, weight(icon != 0 ? 14 : 0));
        if (right != null) r.addView(right);
        if (right instanceof Switch) {
            // Toute la ligne bascule le réglage, pas seulement le petit interrupteur.
            final Switch s = (Switch) right;
            tap(r, new Runnable() {
                @Override public void run() { s.toggle(); }
            });
        }
        return r;
    }

    Switch toggle(String label, boolean on, final Toggle t) {
        Switch s = new Switch(c);
        s.setChecked(on);
        s.setContentDescription(label);
        s.setMinimumHeight(dp(48));
        int[][] st = {{android.R.attr.state_checked}, {}};
        s.setThumbTintList(new ColorStateList(st, new int[]{button, 0xFF8791A3}));
        s.setTrackTintList(new ColorStateList(st, new int[]{dark ? 0xFF2A3C94 : 0xFF9FB0F5, dark ? 0xFF3A4353 : 0xFFC3CAD8}));
        s.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(android.widget.CompoundButton b, boolean v) { t.set(v); }
        });
        return s;
    }
}
