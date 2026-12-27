package app.reflet.partage;

import android.Manifest;
import android.app.Activity;
import android.app.KeyguardManager;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.drawable.ColorDrawable;
import android.media.projection.MediaProjectionConfig;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.format.DateUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;
import app.reflet.partage.core.LocalServer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Tous les écrans de l'app. L'écran affiché dépend de l'état de {@link ShareService}. */
public final class MainActivity extends Activity {
    private static final int ASK_PERMISSIONS = 1, ASK_CAPTURE = 2, ASK_SOUND = 3, ASK_RESUME = 4;
    private static final int HOME = 0, COMPUTERS = 1, SETTINGS = 2, NO_WIFI = 3, ENDED = 4;

    private final Handler main = new Handler(Looper.getMainLooper());
    private Ui ui;
    private Prefs prefs;
    private int screen = HOME;
    private boolean sharing, remember, wantDark, front, asking;
    private LocalServer.Viewer asked, approving;
    private TextView clock;

    // ------------------------------------------------------------ cycle de vie

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        ui = new Ui(this);
        prefs = new Prefs(this);
        sharing = ShareService.current != null;
        // Android 16 n'appelle plus onBackPressed.
        if (Build.VERSION.SDK_INT >= 36) getOnBackInvokedDispatcher().registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, new OnBackInvokedCallback() {
            @Override public void onBackInvoked() { back(); }
        });
    }

    @Override protected void onStart() {
        super.onStart();
        ShareService.watcher = new Runnable() {
            @Override public void run() { refresh(); }
        };
        refresh();
        main.post(tick);
    }

    @Override protected void onStop() {
        ShareService.watcher = null;
        main.removeCallbacks(tick);
        super.onStop();
    }

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            ShareService s = ShareService.current;
            if (clock != null && s != null) clock.setText(time(s.elapsed()));
            main.postDelayed(this, 500);
        }
    };

    private static String time(long ms) {
        long s = ms / 1000;
        return s >= 3600 ? String.format(Locale.ROOT, "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60)
                : String.format(Locale.ROOT, "%02d:%02d", s / 60, s % 60);
    }

    private void refresh() {
        ShareService s = ShareService.current;
        if (sharing && s == null && ShareService.endedDuration >= 0) {
            sharing = false;
            // Annulé avant tout partage : retour simple à l'accueil.
            screen = ShareService.endedDuration > 0 || ShareService.endedError != null ? ENDED : HOME;
        }
        if (s != null) sharing = true;
        render();
        offerResume();
    }

    /** Redemande l'accord d'Android, une fois par déverrouillage. */
    private void offerResume() {
        ShareService s = ShareService.current;
        if (!front || asking || s == null || !s.suspended() || s.resumeOffered
                || ((KeyguardManager) getSystemService(Context.KEYGUARD_SERVICE)).isKeyguardLocked()) return;
        askResume();
    }

    private void askResume() {
        ShareService s = ShareService.current;
        if (asking || s == null || !s.suspended()) return;
        asking = askCapture(ASK_RESUME);
        if (asking) s.resumeShown();
    }

    @Override public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        render();
    }

    @Override protected void onPause() {
        front = false;
        super.onPause();
    }

    private void go(int to) {
        screen = to;
        render();
    }

    private Runnable to(final int target) {
        return new Runnable() {
            @Override public void run() { go(target); }
        };
    }

    @Override public void onBackPressed() { back(); }

    private void back() {
        if (ShareService.current == null && prefs.welcomed() && screen != HOME) go(HOME);
        else moveTaskToBack(true);
    }

    // ------------------------------------------------------------ actions

    private void share() {
        if (LocalNet.address() == null) {
            go(NO_WIFI);
            return;
        }
        List<String> need = new ArrayList<String>();
        if (Build.VERSION.SDK_INT >= 33) need(need, "android.permission.POST_NOTIFICATIONS");
        if (Build.VERSION.SDK_INT >= 29 && prefs.sound()) need(need, Manifest.permission.RECORD_AUDIO);
        if (need.isEmpty()) launch();
        else requestPermissions(need.toArray(new String[0]), ASK_PERMISSIONS);
    }

    private void need(List<String> l, String p) {
        if (checkSelfPermission(p) != PackageManager.PERMISSION_GRANTED) l.add(p);
    }

    /** Un refus n'empêche pas le partage : il se fait sans son ou sans notification. */
    @Override public void onRequestPermissionsResult(int code, String[] p, int[] r) {
        if (code == ASK_PERMISSIONS && p.length > 0) launch();
        if (code != ASK_SOUND || p.length == 0) return;
        ShareService s = ShareService.current;
        if (r[0] == PackageManager.PERMISSION_GRANTED) {
            if (s != null) s.startSound();
        } else if (!shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO)) {
            // Refus définitif : Android n'affiche plus la demande, seul l'écran de réglages permet d'accepter.
            Toast.makeText(this, "Ouvrez Autorisations, puis autorisez le micro.", Toast.LENGTH_LONG).show();
            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", getPackageName(), null)));
        }
    }

    private void toggleDark(ShareService s) {
        if (s.dark() || Settings.canDrawOverlays(this)) {
            s.setDark(!s.dark());
            return;
        }
        wantDark = true;
        Toast.makeText(this, "Autorisez Reflet, puis revenez ici.", Toast.LENGTH_LONG).show();
        try {
            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.fromParts("package", getPackageName(), null)));
        } catch (ActivityNotFoundException e) {
            wantDark = false;
            Toast.makeText(this, "Ce téléphone ne permet pas l’écran sombre.", Toast.LENGTH_LONG).show();
        }
    }

    /** Autorisation donnée dans les réglages d'Android pendant le partage. */
    @Override protected void onResume() {
        super.onResume();
        front = true;
        ShareService s = ShareService.current;
        if (wantDark && s != null && s.live() && Settings.canDrawOverlays(this)) s.setDark(true);
        wantDark = false;
        offerResume();
        if (s != null && s.live() && prefs.sound() && !s.soundPossible() && s.soundAllowed()) s.startSound();
    }

    private void launch() {
        sharing = true;
        screen = HOME;
        ShareService.endedDuration = -1;
        startForegroundService(new Intent(this, ShareService.class).setAction(ShareService.START));
    }

    private void accept(LocalServer.Viewer v) {
        ShareService s = ShareService.current;
        if (s == null || s.request() != v) return;
        if (remember || prefs.knows(v.browserId)) prefs.remember(v.browserId, v.name);
        if (s.live()) {
            s.approve(v);
            return;
        }
        if (approving != null) return;
        approving = v;
        if (!askCapture(ASK_CAPTURE)) {
            approving = null;
            s.end("Ce téléphone ne permet pas la capture d’écran.");
        }
    }

    private boolean askCapture(int code) {
        MediaProjectionManager m = (MediaProjectionManager) getSystemService(Context.MEDIA_PROJECTION_SERVICE);
        // Android 14 propose aussi une seule app : on demande l'écran entier, comme annoncé.
        Intent i = Build.VERSION.SDK_INT >= 34
                ? m.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay())
                : m.createScreenCaptureIntent();
        try {
            startActivityForResult(i, code);
            return true;
        } catch (ActivityNotFoundException e) {
            return false;
        }
    }

    @Override protected void onActivityResult(int code, int result, Intent data) {
        if (code == ASK_RESUME) {
            asking = false;
            if (result == RESULT_OK && data != null && ShareService.current != null) ShareService.current.resume(result, data);
            return;
        }
        if (code != ASK_CAPTURE) return;
        LocalServer.Viewer v = approving;
        approving = null;
        ShareService s = ShareService.current;
        if (s == null || v == null) return;
        if (result != RESULT_OK || data == null) {
            s.refuse(v);
            Toast.makeText(this, "Capture refusée : l’ordinateur ne voit rien.", Toast.LENGTH_LONG).show();
        } else if (s.request() != v) {
            Toast.makeText(this, "L’ordinateur n’attend plus. Rouvrez l’adresse.", Toast.LENGTH_LONG).show();
        } else {
            s.startCapture(v, result, data);
        }
    }

    private void stopSharing() {
        ShareService s = ShareService.current;
        if (s != null) s.end(null);
    }

    private void sendAddress(String url) {
        Intent i = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, url);
        startActivity(Intent.createChooser(i, "Envoyer l’adresse"));
    }

    private void openHotspot() {
        try {
            startActivity(new Intent().setClassName("com.android.settings", "com.android.settings.TetherSettings"));
        } catch (RuntimeException e) {
            // L'écran exact varie selon les marques.
            startActivity(new Intent(Settings.ACTION_WIRELESS_SETTINGS));
        }
    }

    // ------------------------------------------------------------ affichage

    private void render() {
        clock = null;
        ShareService s = ShareService.current;
        if (s != null && s.request() != null) request(s, s.request());
        else if (s != null && s.live()) live(s);
        else if (s != null && s.suspended()) suspended(s);
        else if (s != null) address(s);
        else if (!prefs.welcomed()) welcome();
        else if (screen == COMPUTERS) computers();
        else if (screen == SETTINGS) settings();
        else if (screen == NO_WIFI) noWifi();
        else if (screen == ENDED) ended();
        else home();
    }

    /** Page qui remplit l'écran et défile si le téléphone est petit ou le texte agrandi. */
    private void show(LinearLayout page, int bg, boolean lightText, View tabs) {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        // Sur tablette, Android 16 ignore le portrait imposé : la page garde une largeur de téléphone.
        int width = getResources().getDisplayMetrics().widthPixels, max = ui.dp(520);
        scroll.addView(page, new FrameLayout.LayoutParams(width > max ? max : Ui.FILL, Ui.WRAP, Gravity.CENTER_HORIZONTAL));
        final int nav = tabs != null || page.getTag() != null ? Ui.WHITE : bg;
        final LinearLayout root = ui.col();
        // Depuis Android 15, les barres sont transparentes : le fond colore aussi celle du bas.
        root.setBackground(new ColorDrawable(bg) {
            @Override public void draw(Canvas c) {
                super.draw(c);
                int save = c.save();
                c.clipRect(0, root.getHeight() - root.getPaddingBottom(), root.getWidth(), root.getHeight());
                c.drawColor(nav);
                c.restoreToCount(save);
            }
        });
        root.setFitsSystemWindows(true);
        root.addView(scroll, new LinearLayout.LayoutParams(Ui.FILL, 0, 1));
        if (tabs != null) root.addView(tabs);
        getWindow().setStatusBarColor(bg);
        getWindow().setNavigationBarColor(nav);
        int f = 0;
        if (!lightText) f |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        if (nav == Ui.WHITE) f |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        getWindow().getDecorView().setSystemUiVisibility(f);
        setContentView(root);
    }

    private LinearLayout page() {
        LinearLayout l = ui.col();
        l.setPadding(ui.dp(24), ui.dp(16), ui.dp(24), ui.dp(24));
        return l;
    }

    private View back(String title, int color, Runnable r) {
        LinearLayout h = ui.row();
        ImageView i = ui.icon(R.drawable.ic_back, color, 48);
        i.setPadding(ui.dp(12), ui.dp(12), ui.dp(12), ui.dp(12));
        i.setContentDescription("Retour");
        ui.tap(i, r);
        h.addView(i);
        h.addView(ui.text(title, 17, 600, color));
        LinearLayout.LayoutParams p = ui.at(Ui.FILL, Ui.WRAP, 0);
        p.leftMargin = -ui.dp(12);
        h.setLayoutParams(p);
        return h;
    }

    private View tabs() {
        LinearLayout bar = ui.row();
        bar.setBackgroundColor(Ui.WHITE);
        int[] icons = {R.drawable.ic_cast, R.drawable.ic_pc, R.drawable.ic_cog};
        String[] names = {"Partager", "Ordinateurs", "Réglages"};
        for (int i = 0; i < 3; i++) {
            boolean on = screen == i;
            int color = on ? Ui.COBALT : Ui.MUTED;
            LinearLayout t = ui.col();
            t.setGravity(Gravity.CENTER);
            t.setMinimumHeight(ui.dp(68));
            t.addView(ui.icon(icons[i], color, 24));
            t.addView(ui.text(names[i], 13, 600, color), ui.at(Ui.WRAP, Ui.WRAP, 4));
            t.setSelected(on);
            t.setContentDescription(names[i]);
            ui.tap(t, to(i));
            bar.addView(t, new LinearLayout.LayoutParams(0, Ui.WRAP, 1));
        }
        LinearLayout all = ui.col();
        all.addView(ui.line(Ui.LINE));
        all.addView(bar);
        return all;
    }

    // 1. Bienvenue
    private void welcome() {
        LinearLayout p = ui.col();
        p.setTag("bas blanc");
        TextView logo = ui.text("Reflet", 20, 700, Ui.WHITE);
        logo.setPadding(ui.dp(28), ui.dp(20), 0, 0);
        p.addView(logo);
        p.addView(new Art(this, Art.WELCOME), ui.at(Ui.FILL, Ui.WRAP, 0));
        LinearLayout b = ui.col();
        b.setBackgroundColor(Ui.WHITE);
        b.setPadding(ui.dp(28), ui.dp(28), ui.dp(28), ui.dp(24));
        b.addView(ui.title("Affichez votre téléphone sur un ordinateur", 32, Ui.INK));
        b.addView(ui.text("Un navigateur suffit. Rien à installer, pas de compte, et votre forfait internet n’est pas utilisé.", 17, 400, Ui.TEXT), ui.at(Ui.FILL, Ui.WRAP, 12));
        ui.space(b);
        b.addView(ui.primary("Commencer", new Runnable() {
            @Override public void run() { prefs.setWelcomed(); go(HOME); }
        }), ui.at(Ui.FILL, Ui.WRAP, 0));
        TextView n = ui.text("Personne ne voit votre écran sans votre accord.", 14, 400, Ui.MUTED);
        n.setGravity(Gravity.CENTER);
        b.addView(n, ui.at(Ui.FILL, Ui.WRAP, 12));
        p.addView(b, new LinearLayout.LayoutParams(Ui.FILL, Ui.WRAP, 1));
        show(p, Ui.COBALT, true, null);
    }

    // 2. Accueil
    private void home() {
        LinearLayout p = page();
        LinearLayout h = ui.row();
        h.setMinimumHeight(ui.dp(48));
        h.addView(ui.text("Reflet", 20, 700, Ui.INK), ui.weight(0));
        boolean net = LocalNet.address() != null;
        LinearLayout w = ui.row();
        w.setMinimumHeight(ui.dp(48));
        w.addView(ui.icon(R.drawable.ic_wifi, net ? Ui.COBALT : Ui.MUTED, 20));
        TextView wt = ui.text(net ? "Réseau prêt" : "Pas de Wi-Fi", 15, 600, Ui.INK);
        wt.setPadding(ui.dp(8), 0, 0, 0);
        w.addView(wt);
        ui.tap(w, to(NO_WIFI));
        h.addView(w);
        p.addView(h);

        LinearLayout card = ui.col();
        ui.press(card, ui.shape(Ui.COBALT, 28), 28, 0x33FFFFFF);
        card.setClipToOutline(true);
        card.addView(new Art(this, Art.SHARE), ui.at(Ui.FILL, Ui.WRAP, 0));
        LinearLayout ct = ui.col();
        ct.setPadding(ui.dp(24), ui.dp(24), ui.dp(24), ui.dp(24));
        ct.addView(ui.text("Partager mon écran", 28, 700, Ui.WHITE));
        ct.addView(ui.text("Obtenir l’adresse à ouvrir", 16, 400, Ui.WHITE), ui.at(Ui.WRAP, Ui.WRAP, 6));
        card.addView(ct);
        card.setContentDescription("Partager mon écran. Obtenir l’adresse à ouvrir");
        ui.tap(card, new Runnable() {
            @Override public void run() { share(); }
        });
        p.addView(card, ui.at(Ui.FILL, Ui.WRAP, 12));

        p.addView(ui.title("Pour ce partage", 18, Ui.INK), ui.at(Ui.WRAP, Ui.WRAP, 28));
        if (Build.VERSION.SDK_INT >= 29) {
            p.addView(ui.item(R.drawable.ic_sound, "Son du téléphone", "Musique, vidéos et jeux", soundSwitch()));
            p.addView(ui.line(Ui.LINE));
        }
        String[] q = {"Qualité automatique", "Image fluide", "Image nette"};
        String[] d = {"S’adapte à la force du Wi-Fi", "Pour les jeux et les vidéos", "Pour lire du texte"};
        View it = ui.item(R.drawable.ic_bolt, q[prefs.quality()], d[prefs.quality()], ui.icon(R.drawable.ic_chev, Ui.MUTED, 20));
        ui.tap(it, to(SETTINGS));
        p.addView(it);
        show(p, Ui.WHITE, false, tabs());
    }

    private View soundSwitch() {
        return ui.toggle("Son du téléphone", prefs.sound(), new Ui.Toggle() {
            @Override public void set(boolean on) { prefs.setSound(on); }
        });
    }

    // 3. Adresse
    private void address(final ShareService s) {
        LinearLayout p = page();
        Runnable cancel = new Runnable() {
            @Override public void run() { stopSharing(); }
        };
        p.addView(back("Partager", Ui.WHITE, cancel));
        boolean ok = s.ip() != null;
        p.addView(ui.title(ok ? "Tapez cette adresse sur l’ordinateur" : "Le Wi-Fi s’est coupé", 30, Ui.WHITE), ui.at(Ui.FILL, Ui.WRAP, 24));
        p.addView(ui.text(ok ? "Dans Chrome, Edge, Firefox ou Safari." : "L’adresse s’affichera dès que le réseau reviendra.", 17, 400, Ui.PALE), ui.at(Ui.FILL, Ui.WRAP, 10));
        if (ok) {
            LinearLayout card = ui.col();
            card.setBackground(ui.shape(Ui.WHITE, 24));
            card.setPadding(ui.dp(22), ui.dp(24), ui.dp(22), ui.dp(24));
            TextView a = ui.text(s.ip(), 46, 700, Ui.INK);
            a.setMaxLines(1);
            // Certaines adresses sont plus longues : le texte se réduit au lieu d'être coupé.
            a.setAutoSizeTextTypeUniformWithConfiguration(24, 46, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
            card.addView(a, ui.at(Ui.FILL, ui.dp(58), 0));
            card.addView(ui.text(":" + s.port(), 42, 700, Ui.COBALT));
            p.addView(card, ui.at(Ui.FILL, Ui.WRAP, 28));
            final String url = "http://" + s.ip() + ":" + s.port();
            p.addView(ui.button("Envoyer l’adresse", Ui.COBALT, Ui.WHITE, 0xFF8FA3F2, new Runnable() {
                @Override public void run() { sendAddress(url); }
            }), ui.at(Ui.FILL, Ui.WRAP, 14));
        }
        ui.space(p);
        LinearLayout w = ui.row();
        View dot = new View(this);
        dot.setBackground(ui.shape(0xFFFF8A6B, 7));
        w.addView(dot, new LinearLayout.LayoutParams(ui.dp(14), ui.dp(14)));
        LinearLayout t = ui.col();
        t.addView(ui.text("En attente d’un ordinateur", 17, 600, Ui.WHITE));
        t.addView(ui.text("Il doit être sur le même Wi-Fi que ce téléphone", 15, 400, Ui.PALE), ui.at(Ui.FILL, Ui.WRAP, 3));
        w.addView(t, ui.weight(16));
        p.addView(w);
        p.addView(ui.button("Annuler", Ui.WHITE, Ui.COBALT, 0, cancel), ui.at(Ui.FILL, Ui.WRAP, 20));
        show(p, Ui.COBALT, true, null);
    }

    // 4. Confirmation
    private void request(final ShareService s, final LocalServer.Viewer v) {
        if (asked != v) {
            asked = v;
            remember = false;
        }
        LinearLayout p = page();
        p.addView(ui.title("Autoriser cet ordinateur ?", 32, Ui.INK), ui.at(Ui.FILL, Ui.WRAP, 24));
        p.addView(ui.text("Le même nombre doit s’afficher sur l’ordinateur.", 17, 400, Ui.TEXT), ui.at(Ui.FILL, Ui.WRAP, 10));
        TextView n = ui.text(String.valueOf(v.number), 140, 700, Ui.WHITE);
        n.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 140);
        n.setGravity(Gravity.CENTER);
        n.setBackground(ui.shape(Ui.COBALT, 28));
        p.addView(n, ui.at(Ui.FILL, ui.dp(208), 24));
        boolean known = prefs.knows(v.browserId);
        p.addView(ui.item(R.drawable.ic_pc, v.name, v.ip + (known ? ", déjà enregistré" : ""), null), ui.at(Ui.FILL, Ui.WRAP, 12));
        if (!known && v.browserId.length() > 0) {
            p.addView(ui.line(Ui.LINE));
            CheckBox c = new CheckBox(this);
            c.setText("Se souvenir de cet ordinateur");
            c.setTextSize(16);
            c.setTextColor(Ui.INK);
            c.setTypeface(ui.text("", 16, 600, 0).getTypeface());
            c.setButtonTintList(android.content.res.ColorStateList.valueOf(Ui.COBALT));
            c.setMinHeight(ui.dp(56));
            c.setPadding(ui.dp(8), 0, 0, 0);
            c.setChecked(remember);
            c.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
                @Override public void onCheckedChanged(android.widget.CompoundButton b, boolean on) { remember = on; }
            });
            p.addView(c);
            p.addView(ui.text("Votre accord restera demandé à chaque fois.", 14, 400, Ui.MUTED));
        }
        ui.space(p);
        if (!s.live()) {
            TextView t = ui.text("Android vous demandera ensuite de confirmer la capture d’écran.", 14, 400, Ui.MUTED);
            t.setGravity(Gravity.CENTER);
            p.addView(t, ui.at(Ui.FILL, Ui.WRAP, 0));
        }
        LinearLayout b = ui.row();
        b.addView(ui.secondary("Refuser", new Runnable() {
            @Override public void run() { s.refuse(v); }
        }), ui.weight(0));
        b.addView(ui.primary("Autoriser", new Runnable() {
            @Override public void run() { accept(v); }
        }), ui.weight(12));
        p.addView(b, ui.at(Ui.FILL, Ui.WRAP, 14));
        show(p, Ui.WHITE, false, null);
    }

    // Téléphone verrouillé pendant le partage
    private void suspended(ShareService s) {
        LinearLayout p = page();
        int n = s.viewers().size();
        p.addView(ui.title("Partage en attente", 36, Ui.WHITE), ui.at(Ui.FILL, Ui.WRAP, 72));
        p.addView(ui.text("Android coupe la capture quand le téléphone se verrouille. "
                + (n == 0 ? "L’adresse reste la même : " + s.ip() + ":" + s.port() + "." : n == 1 ? "L’ordinateur est resté connecté." : "Les ordinateurs sont restés connectés."), 17, 400, 0xFFB7BFCC), ui.at(Ui.FILL, Ui.WRAP, 12));
        ui.space(p);
        p.addView(ui.button("Reprendre le partage", Ui.WHITE, Ui.INK, 0, new Runnable() {
            @Override public void run() { askResume(); }
        }), ui.at(Ui.FILL, Ui.WRAP, 20));
        p.addView(ui.button("Arrêter le partage", Ui.ORANGE, Ui.INK, 0, new Runnable() {
            @Override public void run() { stopSharing(); }
        }), ui.at(Ui.FILL, Ui.WRAP, 12));
        show(p, Ui.INK, true, null);
    }

    // 5. En direct
    private void live(final ShareService s) {
        LinearLayout p = page();
        LinearLayout h = ui.row();
        h.setMinimumHeight(ui.dp(44));
        boolean still = s.paused() || s.hidden();
        View dot = new View(this);
        dot.setBackground(ui.shape(still ? 0xFFAAB9FF : Ui.ORANGE, 6));
        h.addView(dot, new LinearLayout.LayoutParams(ui.dp(12), ui.dp(12)));
        h.addView(ui.text(s.hidden() ? "Écran masqué" : s.paused() ? "En pause" : "En direct", 17, 700, Ui.WHITE), ui.weight(10));
        clock = ui.text(time(s.elapsed()), 17, 600, Ui.WHITE);
        h.addView(clock);
        p.addView(h);

        List<LocalServer.Viewer> v = s.viewers();
        p.addView(ui.title(v.isEmpty() ? "Aucun ordinateur connecté" : s.hidden() ? "L’ordinateur ne voit plus rien"
                : s.paused() ? "L’ordinateur voit une image figée" : "L’ordinateur voit tout votre écran", 36, Ui.WHITE), ui.at(Ui.FILL, Ui.WRAP, 28));
        p.addView(ui.text(v.isEmpty() ? "Rouvrez l’adresse " + s.ip() + ":" + s.port() + " dans le navigateur."
                : "Vous pouvez quitter Reflet et ouvrir une autre app. Une notification permet d’arrêter à tout moment.", 17, 400, 0xFFB7BFCC), ui.at(Ui.FILL, Ui.WRAP, 12));
        for (int i = 0; i < v.size(); i++) {
            LinearLayout r = ui.row();
            r.setPadding(ui.dp(18), ui.dp(16), ui.dp(18), ui.dp(16));
            r.setBackground(ui.shape(Ui.NIGHT, 18));
            r.addView(ui.icon(R.drawable.ic_pc, 0xFFAAB9FF, 24));
            LinearLayout t = ui.col();
            t.addView(ui.text(v.get(i).name, 16, 600, Ui.WHITE));
            t.addView(ui.text(v.get(i).ip, 14, 400, 0xFFB7BFCC), ui.at(Ui.WRAP, Ui.WRAP, 3));
            r.addView(t, ui.weight(14));
            p.addView(r, ui.at(Ui.FILL, Ui.WRAP, i == 0 ? 28 : 10));
        }
        if (Build.VERSION.SDK_INT >= 29 && prefs.sound() && !s.soundPossible() && !s.soundAllowed()) {
            p.addView(ui.text("L’ordinateur n’a pas le son. Android demande l’autorisation du micro pour l’envoyer, mais Reflet n’écoute jamais le micro.", 16, 400, 0xFFB7BFCC), ui.at(Ui.FILL, Ui.WRAP, 24));
            p.addView(ui.button("Autoriser le son", Ui.WHITE, Ui.INK, 0, new Runnable() {
                @Override public void run() { requestPermissions(new String[] {Manifest.permission.RECORD_AUDIO}, ASK_SOUND); }
            }), ui.at(Ui.FILL, Ui.WRAP, 12));
        }
        ui.space(p);
        LinearLayout b = ui.row();
        b.addView(control(s.paused() ? R.drawable.ic_play : R.drawable.ic_pause, s.paused() ? "Reprendre" : "Pause", s.paused(), new Runnable() {
            @Override public void run() { s.setPaused(!s.paused()); }
        }), ui.weight(0));
        b.addView(control(R.drawable.ic_eye, s.hidden() ? "Afficher" : "Masquer", s.hidden(), new Runnable() {
            @Override public void run() { s.setHidden(!s.hidden()); }
        }), ui.weight(10));
        if (s.soundPossible()) b.addView(control(R.drawable.ic_sound, s.sound() ? "Son activé" : "Son coupé", s.sound(), new Runnable() {
            @Override public void run() { s.setSound(!s.sound()); }
        }), ui.weight(10));
        p.addView(b);
        p.addView(control(R.drawable.ic_moon, s.dark() ? "Écran sombre activé" : "Écran sombre", s.dark(), new Runnable() {
            @Override public void run() { toggleDark(s); }
        }), ui.at(Ui.FILL, Ui.WRAP, 10));
        p.addView(ui.button("Arrêter le partage", Ui.ORANGE, Ui.INK, 0, new Runnable() {
            @Override public void run() { stopSharing(); }
        }), ui.at(Ui.FILL, Ui.WRAP, 20));
        show(p, Ui.INK, true, null);
    }

    private View control(int icon, String label, boolean on, Runnable r) {
        int fg = on ? Ui.INK : Ui.WHITE;
        LinearLayout c = ui.col();
        c.setGravity(Gravity.CENTER);
        c.setMinimumHeight(ui.dp(84));
        ui.press(c, ui.shape(on ? Ui.WHITE : Ui.NIGHT, 18), 18, on ? 0x22000000 : 0x33FFFFFF);
        c.addView(ui.icon(icon, fg, 24));
        c.addView(ui.text(label, 14, 600, fg), ui.at(Ui.WRAP, Ui.WRAP, 8));
        c.setContentDescription(label);
        ui.tap(c, r);
        return c;
    }

    // 6. Fin
    private void ended() {
        LinearLayout p = page();
        String error = ShareService.endedError;
        boolean shared = ShareService.endedDuration > 0;
        ImageView i = ui.icon(R.drawable.ic_ok, Ui.WHITE, 88);
        i.setPadding(ui.dp(20), ui.dp(20), ui.dp(20), ui.dp(20));
        i.setBackground(ui.shape(error == null ? Ui.COBALT : Ui.MUTED, 28));
        LinearLayout.LayoutParams ip = ui.at(ui.dp(88), ui.dp(88), 48);
        p.addView(i, ip);
        p.addView(ui.title(shared ? "Partage terminé" : "Partage arrêté", 36, Ui.INK), ui.at(Ui.FILL, Ui.WRAP, 28));
        p.addView(ui.text(error != null ? error : "L’adresse ne fonctionne plus. L’ordinateur ne voit plus rien de votre écran.", 17, 400, Ui.TEXT), ui.at(Ui.FILL, Ui.WRAP, 12));
        if (shared) {
            p.addView(ui.line(Ui.LINE), ui.at(Ui.FILL, ui.dp(1), 28));
            fact(p, "Durée", time(ShareService.endedDuration));
            fact(p, "Ordinateur", ShareService.endedComputer);
        }
        ui.space(p);
        p.addView(ui.primary("Partager à nouveau", new Runnable() {
            @Override public void run() { share(); }
        }), ui.at(Ui.FILL, Ui.WRAP, 0));
        p.addView(ui.secondary("Retour à l’accueil", to(HOME)), ui.at(Ui.FILL, Ui.WRAP, 12));
        show(p, Ui.WHITE, false, null);
    }

    private void fact(LinearLayout p, String a, String b) {
        LinearLayout r = ui.row();
        r.setMinimumHeight(ui.dp(58));
        r.addView(ui.text(a, 16, 400, Ui.TEXT), ui.weight(0));
        r.addView(ui.text(b, 16, 600, Ui.INK));
        p.addView(r);
        p.addView(ui.line(Ui.LINE));
    }

    // Sans Wi-Fi
    private void noWifi() {
        LinearLayout p = page();
        p.addView(back("Connexion", Ui.INK, to(HOME)));
        p.addView(new Art(this, Art.HOTSPOT), ui.at(Ui.FILL, Ui.WRAP, 12));
        p.addView(ui.title("Pas de Wi-Fi ? Votre téléphone suffit", 30, Ui.INK), ui.at(Ui.FILL, Ui.WRAP, 24));
        p.addView(ui.text("Il peut créer son propre réseau, même sans internet.", 17, 400, Ui.TEXT), ui.at(Ui.FILL, Ui.WRAP, 10));
        step(p, "1", "Activez le point d’accès", "Coupez les données mobiles pour ne rien consommer.");
        step(p, "2", "Connectez l’ordinateur", "Choisissez le réseau de votre téléphone.");
        ui.space(p);
        p.addView(ui.primary("Ouvrir le point d’accès", new Runnable() {
            @Override public void run() { openHotspot(); }
        }), ui.at(Ui.FILL, Ui.WRAP, 0));
        p.addView(ui.secondary("C’est fait, continuer", new Runnable() {
            @Override public void run() {
                if (LocalNet.address() == null) Toast.makeText(MainActivity.this, "Aucun réseau détecté pour le moment.", Toast.LENGTH_LONG).show();
                else share();
            }
        }), ui.at(Ui.FILL, Ui.WRAP, 12));
        show(p, Ui.WHITE, false, null);
    }

    private void step(LinearLayout p, String n, String a, String b) {
        LinearLayout r = ui.row();
        r.setGravity(Gravity.TOP);
        TextView t = ui.text(n, 16, 700, Ui.WHITE);
        t.setGravity(Gravity.CENTER);
        t.setBackground(ui.shape(Ui.COBALT, 10));
        r.addView(t, new LinearLayout.LayoutParams(ui.dp(32), ui.dp(32)));
        LinearLayout c = ui.col();
        c.addView(ui.text(a, 17, 600, Ui.INK));
        c.addView(ui.text(b, 15, 400, Ui.MUTED), ui.at(Ui.FILL, Ui.WRAP, 3));
        r.addView(c, ui.weight(16));
        p.addView(r, ui.at(Ui.FILL, Ui.WRAP, 20));
    }

    // Ordinateurs
    private void computers() {
        LinearLayout p = page();
        p.addView(ui.title("Ordinateurs", 34, Ui.INK), ui.at(Ui.FILL, Ui.WRAP, 12));
        List<Prefs.Computer> l = prefs.computers();
        p.addView(ui.text(l.isEmpty() ? "Cochez « Se souvenir de cet ordinateur » lors d’une demande pour le retrouver ici."
                : "Aucun ne peut voir votre écran sans votre accord.", 16, 400, Ui.TEXT), ui.at(Ui.FILL, Ui.WRAP, 10));
        for (int i = 0; i < l.size(); i++) {
            final Prefs.Computer c = l.get(i);
            TextView f = ui.text("Oublier", 15, 600, Ui.COBALT);
            f.setPadding(ui.dp(12), ui.dp(14), 0, ui.dp(14));
            f.setContentDescription("Oublier " + c.name);
            ui.tap(f, new Runnable() {
                @Override public void run() { prefs.forget(c.id); render(); }
            });
            String when = DateUtils.getRelativeTimeSpanString(c.last, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString();
            p.addView(ui.item(R.drawable.ic_pc, c.name, when, f), ui.at(Ui.FILL, Ui.WRAP, i == 0 ? 20 : 0));
            p.addView(ui.line(Ui.LINE));
        }
        show(p, Ui.WHITE, false, tabs());
    }

    // Réglages
    private void settings() {
        LinearLayout p = page();
        p.addView(ui.title("Réglages", 34, Ui.INK), ui.at(Ui.FILL, Ui.WRAP, 12));
        p.addView(ui.title("Image", 18, Ui.INK), ui.at(Ui.FILL, Ui.WRAP, 28));
        LinearLayout seg = ui.row();
        seg.setBackground(ui.shape(Ui.SOFT, 14));
        seg.setPadding(ui.dp(4), ui.dp(4), ui.dp(4), ui.dp(4));
        String[] names = {"Auto", "Fluide", "Nette"};
        for (int i = 0; i < 3; i++) {
            final int q = i;
            boolean on = prefs.quality() == i;
            TextView t = ui.text(names[i], 15, 600, on ? Ui.WHITE : Ui.INK);
            t.setGravity(Gravity.CENTER);
            t.setMinHeight(ui.dp(48));
            t.setSelected(on);
            if (on) t.setBackground(ui.shape(Ui.COBALT, 10));
            ui.tap(t, new Runnable() {
                @Override public void run() { prefs.setQuality(q); render(); }
            });
            seg.addView(t, new LinearLayout.LayoutParams(0, Ui.WRAP, 1));
        }
        p.addView(seg, ui.at(Ui.FILL, Ui.WRAP, 12));
        p.addView(ui.text("Fluide pour les jeux, nette pour lire du texte.", 14, 400, Ui.MUTED), ui.at(Ui.FILL, Ui.WRAP, 10));
        p.addView(ui.title("Partage", 18, Ui.INK), ui.at(Ui.FILL, Ui.WRAP, 28));
        if (Build.VERSION.SDK_INT >= 29) {
            p.addView(ui.item(0, "Son du téléphone", "Certaines apps le bloquent", soundSwitch()));
            p.addView(ui.line(Ui.LINE));
        }
        p.addView(ui.item(0, "Arrêt automatique", "Après 10 min sans ordinateur", ui.toggle("Arrêt automatique", prefs.autoStop(), new Ui.Toggle() {
            @Override public void set(boolean on) { prefs.setAutoStop(on); }
        })));
        show(p, Ui.WHITE, false, tabs());
    }
}
