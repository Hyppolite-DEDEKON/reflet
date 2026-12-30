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
    private static final int HOME = 0, COMPUTERS = 1, SETTINGS = 2, NO_WIFI = 3, ENDED = 4, GUIDE = 5;

    private final Handler main = new Handler(Looper.getMainLooper());
    private Ui ui;
    private Scene scene;
    /** Écran affiché, pour n'animer que les vrais changements. */
    private String shown;
    private Prefs prefs;
    private int screen = HOME, step, afterGuide = HOME;
    private boolean sharing, remember, wantDark, front, asking;
    private LocalServer.Viewer asked, approving;
    private TextView clock;

    // ------------------------------------------------------------ cycle de vie

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        ui = new Ui(this);
        scene = new Scene(ui);
        prefs = new Prefs(this);
        sharing = ShareService.current != null;
        // Android 16 n'appelle plus onBackPressed.
        if (Build.VERSION.SDK_INT >= 36) getOnBackInvokedDispatcher().registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, new OnBackInvokedCallback() {
            @Override public void onBackInvoked() { back(); }
        });
    }

    @Override protected void onStart() {
        super.onStart();
        // Retour des réglages d'Android sans l'autorisation : le réglage reste désactivé.
        if (prefs.quiet() && !Quiet.allowed(this)) prefs.setQuiet(false);
        if (ShareService.current == null) Quiet.set(this, false);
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
        // Le thème clair ou sombre a pu changer.
        ui = new Ui(this);
        scene = new Scene(ui);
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
        if (ShareService.current == null && prefs.welcomed() && screen == GUIDE) {
            if (step > 0) {
                step--;
                render();
            } else go(afterGuide);
        } else if (ShareService.current == null && prefs.welcomed() && screen != HOME) go(HOME);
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
            Toast.makeText(this, R.string.toast_mic, Toast.LENGTH_LONG).show();
            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", getPackageName(), null)));
        }
    }

    private void askQuiet() {
        Toast.makeText(this, R.string.toast_overlay, Toast.LENGTH_LONG).show();
        startSafely(new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS), getString(R.string.toast_no_overlay));
    }

    private void toggleDark(ShareService s) {
        if (s.dark() || Settings.canDrawOverlays(this)) {
            s.setDark(!s.dark());
            return;
        }
        wantDark = true;
        askOverlay();
    }

    private void askOverlay() {
        Toast.makeText(this, R.string.toast_overlay, Toast.LENGTH_LONG).show();
        try {
            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.fromParts("package", getPackageName(), null)));
        } catch (ActivityNotFoundException e) {
            wantDark = false;
            Toast.makeText(this, R.string.toast_no_overlay, Toast.LENGTH_LONG).show();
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
            s.end(getString(R.string.err_no_capture));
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
            Toast.makeText(this, R.string.toast_refused, Toast.LENGTH_LONG).show();
        } else if (s.request() != v) {
            Toast.makeText(this, R.string.toast_gone, Toast.LENGTH_LONG).show();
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
        startActivity(Intent.createChooser(i, getString(R.string.address_send)));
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
        else if (screen == GUIDE) guide();
        else if (screen == COMPUTERS) computers();
        else if (screen == SETTINGS) settings();
        else if (screen == NO_WIFI) noWifi();
        else if (screen == ENDED) ended();
        else home();
    }

    /** Le motif, gardé d'un écran à l'autre pour que son état change en douceur. */
    private Scene scene(float share, int max, int top, int image, int badge) {
        // Petit écran ou texte agrandi : le dessin laisse la place aux boutons.
        android.content.res.Configuration c = getResources().getConfiguration();
        int height = Math.max(top + 90, Math.min(max, Math.round(c.screenHeightDp * share / Math.max(1, c.fontScale))));
        if (scene.getParent() != null) ((ViewGroup) scene.getParent()).removeView(scene);
        return scene.set(height, top, image, badge);
    }

    /** En-tête posé sur la scène. */
    private View over(Scene s, View header) {
        FrameLayout f = new FrameLayout(this);
        f.addView(s, new FrameLayout.LayoutParams(Ui.FILL, Ui.WRAP));
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(Ui.FILL, Ui.WRAP);
        p.setMargins(ui.dp(24), ui.dp(8), ui.dp(20), 0);
        f.addView(header, p);
        return f;
    }

    /** Une scène pleine largeur (ou rien), puis le contenu, qui défile si le téléphone est petit ou le texte agrandi. */
    private void show(String key, View hero, LinearLayout body, final int bg) {
        LinearLayout page = ui.col();
        if (hero != null) page.addView(hero, new LinearLayout.LayoutParams(Ui.FILL, Ui.WRAP));
        // Sur tablette, Android 16 ignore le portrait imposé : le contenu garde une largeur de téléphone.
        int width = getResources().getDisplayMetrics().widthPixels, max = ui.dp(520);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(width > max ? max : Ui.FILL, Ui.WRAP, 1);
        bp.gravity = Gravity.CENTER_HORIZONTAL;
        page.addView(body, bp);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.addView(page, new FrameLayout.LayoutParams(Ui.FILL, Ui.WRAP));
        final int top = hero != null ? ui.stage : bg;
        final FrameLayout root = new FrameLayout(this);
        // Depuis Android 15, les barres sont transparentes : le fond colore aussi celle du haut.
        root.setBackground(new ColorDrawable(bg) {
            @Override public void draw(Canvas c) {
                super.draw(c);
                int save = c.save();
                c.clipRect(0, 0, root.getWidth(), root.getPaddingTop());
                c.drawColor(top);
                c.restoreToCount(save);
            }
        });
        root.setFitsSystemWindows(true);
        root.addView(scroll);
        getWindow().setStatusBarColor(top);
        getWindow().setNavigationBarColor(bg);
        int f = 0;
        if (top == Ui.WHITE) f |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        if (bg == Ui.WHITE) f |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        getWindow().getDecorView().setSystemUiVisibility(f);
        setContentView(root);
        if (!key.equals(shown) && shown != null) {
            body.setAlpha(0);
            body.setTranslationY(ui.dp(14));
            body.animate().alpha(1).translationY(0).setDuration(260);
        }
        shown = key;
    }

    private LinearLayout body(int top) {
        LinearLayout l = ui.col();
        l.setPadding(ui.dp(24), ui.dp(top), ui.dp(24), ui.dp(24));
        return l;
    }

    private void title(LinearLayout p, String s, float size, int color) { p.addView(ui.title(s, size, color), ui.at(Ui.FILL, Ui.WRAP, 0)); }
    private void text(LinearLayout p, String s, float size, int color, int top) { p.addView(ui.text(s, size, 400, color), ui.at(Ui.FILL, Ui.WRAP, top)); }
    private void add(LinearLayout p, View v, int top) {
        // Un filet a déjà sa hauteur : la garder.
        int height = v.getLayoutParams() != null ? v.getLayoutParams().height : Ui.WRAP;
        p.addView(v, ui.at(Ui.FILL, height, top));
    }

    private View square(int icon, String label, int bg, int fg, Runnable r) {
        ImageView i = ui.icon(icon, fg, 48);
        i.setPadding(ui.dp(12), ui.dp(12), ui.dp(12), ui.dp(12));
        i.setContentDescription(label);
        ui.press(i, ui.shape(bg, 16), 16, 0x33888888);
        ui.tap(i, r);
        return i;
    }

    /** Titre d'une page ouverte depuis l'accueil. */
    private void header(LinearLayout p, String s, Runnable r) {
        LinearLayout h = ui.row();
        h.addView(square(R.drawable.ic_back, getString(R.string.back), ui.soft, ui.ink, r));
        h.addView(ui.title(s, 28, ui.ink), ui.weight(16));
        add(p, h, 0);
    }

    // 1. Bienvenue
    private void welcome() {
        LinearLayout p = body(26);
        title(p, getString(R.string.welcome_title), 32, ui.ink);
        text(p, getString(R.string.welcome_text), 17, ui.text, 12);
        ui.space(p);
        add(p, ui.primary(getString(R.string.start), new Runnable() {
            @Override public void run() { prefs.setWelcomed(); openGuide(HOME); }
        }), 0);
        TextView n = ui.text(getString(R.string.welcome_note), 14, 400, ui.text);
        n.setGravity(Gravity.CENTER);
        add(p, n, 14);
        show("welcome", over(scene(.5f, 452, 108, Scene.SHARP, Scene.NONE), logo()), p, ui.bg);
    }

    private View logo() {
        TextView t = ui.text("Reflet", 22, 700, Ui.WHITE);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setMinHeight(ui.dp(48));
        return t;
    }

    private void openGuide(int after) {
        step = 0;
        afterGuide = after;
        go(GUIDE);
    }

    // Guide du premier démarrage, à revoir depuis les réglages
    private void guide() {
        int[] titles = {R.string.guide1_title, R.string.guide2_title, R.string.guide3_title};
        int[] texts = {R.string.guide1_text, R.string.guide2_text, R.string.guide3_text};
        final boolean last = step == 2;
        LinearLayout h = ui.row();
        h.setMinimumHeight(ui.dp(48));
        h.addView(ui.text(getString(R.string.step, step + 1), 16, 600, Ui.WHITE), ui.weight(0));
        if (!last) {
            TextView skip = ui.text(getString(R.string.skip), 16, 700, Ui.WHITE);
            skip.setGravity(Gravity.CENTER);
            skip.setMinHeight(ui.dp(48));
            skip.setPadding(ui.dp(18), 0, ui.dp(18), 0);
            ui.press(skip, ui.shape(ui.floor, 16), 16, 0x33FFFFFF);
            ui.tap(skip, to(afterGuide));
            h.addView(skip);
        }
        LinearLayout p = body(26);
        title(p, getString(titles[step]), 32, ui.ink);
        text(p, getString(texts[step]), 17, ui.text, 12);
        ui.space(p);
        add(p, ui.primary(getString(!last ? R.string.next : afterGuide == HOME ? R.string.start : R.string.done), new Runnable() {
            @Override public void run() {
                if (last) go(afterGuide);
                else {
                    step++;
                    render();
                }
            }
        }), 0);
        int image = step == 2 ? Scene.SHARP : Scene.BLURRED, badge = step == 0 ? Scene.WIFI : step == 1 ? Scene.NUMBER : Scene.PAUSE;
        show("guide" + step, over(scene(.5f, 452, 108, image, badge), h), p, ui.bg);
    }

    // 2. Accueil
    private void home() {
        LinearLayout h = ui.row();
        h.addView(logo(), ui.weight(0));
        h.addView(square(R.drawable.ic_cog, getString(R.string.settings), ui.floor, Ui.WHITE, to(SETTINGS)));
        LinearLayout p = body(26);
        title(p, getString(R.string.home_title), 32, ui.ink);
        add(p, ui.primary(getString(R.string.share_screen), new Runnable() {
            @Override public void run() { share(); }
        }), 20);
        LinearLayout chips = ui.row();
        if (Build.VERSION.SDK_INT >= 29) chips.addView(chip(R.drawable.ic_sound, getString(prefs.sound() ? R.string.sound_on : R.string.sound_off), prefs.sound(), new Runnable() {
            @Override public void run() { prefs.setSound(!prefs.sound()); render(); }
        }), ui.weight(0));
        int[] q = {R.string.quality_auto, R.string.quality_smooth, R.string.quality_sharp};
        chips.addView(chip(R.drawable.ic_bolt, getString(q[prefs.quality()]), true, new Runnable() {
            @Override public void run() { prefs.setQuality((prefs.quality() + 1) % 3); render(); }
        }), ui.weight(Build.VERSION.SDK_INT >= 29 ? 10 : 0));
        add(p, chips, 12);
        add(p, ui.line(ui.line), 18);
        List<Prefs.Computer> l = prefs.computers();
        if (LocalNet.address() == null) row(p, R.drawable.ic_wifi, getString(R.string.no_wifi), getString(R.string.no_wifi_detail), to(NO_WIFI));
        else if (!l.isEmpty()) row(p, R.drawable.ic_pc, l.get(0).name, getString(R.string.last_share, when(l.get(0).last)), to(COMPUTERS));
        else row(p, R.drawable.ic_pc, getString(R.string.how_it_works), getString(R.string.three_steps), new Runnable() {
            @Override public void run() { openGuide(HOME); }
        });
        show("home", over(scene(.5f, 452, 108, Scene.BLURRED, Scene.NONE), h), p, ui.bg);
    }

    private String when(long time) {
        long now = System.currentTimeMillis();
        if (now - time < DateUtils.MINUTE_IN_MILLIS) return getString(R.string.just_now);
        String s = DateUtils.getRelativeTimeSpanString(time, now, DateUtils.MINUTE_IN_MILLIS).toString();
        return s.substring(0, 1).toLowerCase(java.util.Locale.getDefault()) + s.substring(1);
    }

    private View chip(int icon, String label, boolean on, Runnable r) {
        LinearLayout c = ui.row();
        c.setGravity(Gravity.CENTER);
        c.setMinimumHeight(ui.dp(54));
        c.setPadding(ui.dp(8), 0, ui.dp(8), 0);
        ui.press(c, ui.shape(ui.soft, 16), 16, 0x33888888);
        c.addView(ui.icon(icon, on ? ui.accent : ui.text, 20));
        TextView t = ui.text(label, 15, 600, ui.ink);
        t.setPadding(ui.dp(8), 0, 0, 0);
        c.addView(t);
        c.setContentDescription(label);
        ui.tap(c, r);
        return c;
    }

    private void row(LinearLayout p, int icon, String a, String b, Runnable r) {
        LinearLayout l = ui.item(icon, a, b, ui.icon(R.drawable.ic_chev, ui.text, 20));
        ui.tap(l, r);
        p.addView(l);
    }

    private View soundSwitch() {
        return ui.toggle(getString(R.string.phone_sound), prefs.sound(), new Ui.Toggle() {
            @Override public void set(boolean on) { prefs.setSound(on); }
        });
    }

    // 3. Adresse
    private void address(final ShareService s) {
        Runnable cancel = new Runnable() {
            @Override public void run() { stopSharing(); }
        };
        boolean ok = s.ip() != null;
        LinearLayout p = body(26);
        title(p, getString(ok ? R.string.address_title : R.string.address_lost), 28, ui.ink);
        if (ok) {
            TextView a = ui.text(s.ip(), 50, 700, ui.accent);
            a.setMaxLines(1);
            // Certaines adresses sont plus longues : le texte se réduit au lieu d'être coupé.
            a.setAutoSizeTextTypeUniformWithConfiguration(24, 50, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
            p.addView(a, ui.at(Ui.FILL, ui.dp(62), 18));
            p.addView(ui.text(":" + s.port(), 44, 700, ui.ink));
            final String url = "http://" + s.ip() + ":" + s.port();
            add(p, ui.secondary(getString(R.string.address_send), new Runnable() {
                @Override public void run() { sendAddress(url); }
            }), 20);
        } else text(p, getString(R.string.address_lost_text), 17, ui.text, 12);
        ui.space(p);
        LinearLayout w = ui.row();
        View dot = new View(this);
        dot.setBackground(ui.shape(Ui.ORANGE, 7));
        w.addView(dot, new LinearLayout.LayoutParams(ui.dp(14), ui.dp(14)));
        LinearLayout t = ui.col();
        t.addView(ui.text(getString(R.string.waiting), 17, 600, ui.ink));
        t.addView(ui.text(getString(R.string.waiting_text), 15, 400, ui.text), ui.at(Ui.FILL, Ui.WRAP, 3));
        w.addView(t, ui.weight(16));
        p.addView(w);
        add(p, ui.secondary(getString(R.string.cancel), cancel), 18);
        show("address", scene(.34f, 300, 62, ok ? Scene.BLURRED : Scene.EMPTY, ok ? Scene.NONE : Scene.WIFI), p, ui.bg);
    }

    // 4. Confirmation
    private void request(final ShareService s, final LocalServer.Viewer v) {
        if (asked != v) {
            asked = v;
            remember = false;
        }
        LinearLayout p = body(24);
        title(p, getString(R.string.request_title), 28, ui.ink);
        TextView n = ui.text(String.valueOf(v.number), 116, 700, ui.accent);
        n.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 116);
        add(p, n, 10);
        add(p, ui.line(ui.line), 10);
        boolean known = prefs.knows(v.browserId);
        p.addView(ui.item(R.drawable.ic_pc, v.name, known ? getString(R.string.known, v.ip) : v.ip, null));
        if (!known && v.browserId.length() > 0) {
            CheckBox c = new CheckBox(this);
            c.setText(R.string.remember);
            c.setTextSize(16);
            c.setTextColor(ui.ink);
            c.setTypeface(ui.semi);
            c.setButtonTintList(android.content.res.ColorStateList.valueOf(ui.accent));
            c.setMinHeight(ui.dp(48));
            c.setPadding(ui.dp(8), 0, 0, 0);
            c.setChecked(remember);
            c.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
                @Override public void onCheckedChanged(android.widget.CompoundButton b, boolean on) { remember = on; }
            });
            p.addView(c);
            text(p, getString(R.string.remember_text), 14, ui.text, 0);
        }
        ui.space(p);
        if (!s.live()) text(p, getString(R.string.android_next), 14, ui.text, 0);
        LinearLayout b = ui.row();
        b.addView(ui.secondary(getString(R.string.refuse), new Runnable() {
            @Override public void run() { s.refuse(v); }
        }), ui.weight(0));
        LinearLayout.LayoutParams wide = ui.weight(12);
        wide.weight = 1.5f;
        b.addView(ui.primary(getString(R.string.allow), new Runnable() {
            @Override public void run() { accept(v); }
        }), wide);
        add(p, b, 14);
        show("request", scene(.32f, 340, 62, Scene.BLURRED, Scene.NONE), p, ui.bg);
    }

    // Téléphone verrouillé pendant le partage
    private void suspended(ShareService s) {
        LinearLayout p = body(26);
        int n = s.viewers().size();
        title(p, getString(R.string.on_hold), 30, Ui.WHITE);
        text(p, getString(R.string.on_hold_text) + " " + (n == 0 ? getString(R.string.on_hold_address, s.ip() + ":" + s.port()) : getString(R.string.on_hold_connected)), 17, ui.liveText, 12);
        if (!Settings.canDrawOverlays(this)) {
            text(p, getString(R.string.overlay_text), 15, ui.liveText, 20);
            add(p, ui.button(getString(R.string.overlay_allow), ui.dock, Ui.WHITE, new Runnable() {
                @Override public void run() { askOverlay(); }
            }), 12);
        }
        ui.space(p);
        add(p, ui.button(getString(R.string.resume_share), Ui.WHITE, Ui.NIGHT_INK, new Runnable() {
            @Override public void run() { askResume(); }
        }), 20);
        add(p, ui.button(getString(R.string.stop_share), Ui.ORANGE, Ui.NIGHT_INK, new Runnable() {
            @Override public void run() { stopSharing(); }
        }), 12);
        show("suspended", scene(.36f, 340, 62, Scene.SHARP, Scene.LOCK), p, ui.live);
    }

    // 5. En direct
    private void live(final ShareService s) {
        List<LocalServer.Viewer> v = s.viewers();
        boolean none = v.isEmpty(), still = s.paused() || s.hidden() || none;
        LinearLayout h = ui.row();
        h.setMinimumHeight(ui.dp(48));
        View dot = new View(this);
        dot.setBackground(ui.shape(still ? Ui.WHITE : Ui.ORANGE, 6));
        h.addView(dot, new LinearLayout.LayoutParams(ui.dp(12), ui.dp(12)));
        h.addView(ui.text(getString(s.hidden() ? R.string.live_hidden : s.paused() ? R.string.live_paused : R.string.live), 17, 700, Ui.WHITE), ui.weight(10));
        clock = ui.text(time(s.elapsed()), 17, 600, Ui.WHITE);
        h.addView(clock);

        LinearLayout p = body(24);
        title(p, none ? getString(R.string.sees_nobody) : s.hidden() ? getString(R.string.sees_nothing) : s.paused() ? getString(R.string.sees_frozen)
                : v.size() == 1 ? getString(R.string.sees_one) : getString(R.string.sees_many, v.size()), 30, Ui.WHITE);
        for (LocalServer.Viewer x : v) {
            LinearLayout r = ui.row();
            r.addView(ui.icon(R.drawable.ic_pc, ui.liveText, 22));
            r.addView(ui.text(x.name, 16, 400, ui.liveText), ui.weight(10));
            add(p, r, 12);
        }
        text(p, none ? getString(R.string.reopen, s.ip() + ":" + s.port()) : getString(R.string.leave_app), 15, ui.liveText, 12);
        if (prefs.quiet() && Quiet.possible() && Quiet.allowed(this)) text(p, getString(R.string.quiet_live), 15, ui.liveText, 8);
        if (Build.VERSION.SDK_INT >= 29 && prefs.sound() && !s.soundPossible() && !s.soundAllowed()) {
            text(p, getString(R.string.sound_missing), 15, ui.liveText, 18);
            add(p, ui.button(getString(R.string.sound_allow), Ui.WHITE, Ui.NIGHT_INK, new Runnable() {
                @Override public void run() { requestPermissions(new String[] {Manifest.permission.RECORD_AUDIO}, ASK_SOUND); }
            }), 12);
        }
        ui.space(p);
        LinearLayout b = ui.row();
        b.setBaselineAligned(false);
        control(b, s.paused() ? R.drawable.ic_play : R.drawable.ic_pause, getString(s.paused() ? R.string.resume : R.string.pause), s.paused(), new Runnable() {
            @Override public void run() { s.setPaused(!s.paused()); }
        });
        control(b, R.drawable.ic_eye, getString(s.hidden() ? R.string.unhide : R.string.hide), s.hidden(), new Runnable() {
            @Override public void run() { s.setHidden(!s.hidden()); }
        });
        if (s.soundPossible()) control(b, R.drawable.ic_sound, getString(R.string.sound), s.sound(), new Runnable() {
            @Override public void run() { s.setSound(!s.sound()); }
        });
        control(b, R.drawable.ic_moon, getString(R.string.dim), s.dark(), new Runnable() {
            @Override public void run() { toggleDark(s); }
        });
        add(p, b, 0);
        add(p, ui.button(getString(R.string.stop_share), Ui.ORANGE, Ui.NIGHT_INK, new Runnable() {
            @Override public void run() { stopSharing(); }
        }), 12);
        show("live", over(scene(.46f, 452, 108, none ? Scene.EMPTY : Scene.SHARP, none ? Scene.NONE : s.hidden() ? Scene.HIDE : s.paused() ? Scene.PAUSE : Scene.NONE), h), p, ui.live);
    }

    private void control(LinearLayout row, int icon, String label, boolean on, Runnable r) {
        int fg = on ? Ui.NIGHT_INK : Ui.WHITE;
        LinearLayout c = ui.col();
        c.setGravity(Gravity.CENTER);
        c.setMinimumHeight(ui.dp(84));
        ui.press(c, ui.shape(on ? Ui.WHITE : ui.dock, 20), 20, on ? 0x22000000 : 0x33FFFFFF);
        c.addView(ui.icon(icon, fg, 24));
        TextView t = ui.text(label, 14, 600, fg);
        t.setMaxLines(1);
        t.setGravity(Gravity.CENTER);
        c.setPadding(ui.dp(4), 0, ui.dp(4), 0);
        // Quatre commandes de front : un mot long ou un texte agrandi se réduit au lieu d'être coupé.
        t.setAutoSizeTextTypeUniformWithConfiguration(9, 14, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        c.addView(t, ui.at(Ui.FILL, ui.dp(22), 6));
        c.setContentDescription(label);
        c.setSelected(on);
        ui.tap(c, r);
        row.addView(c, ui.weight(row.getChildCount() == 0 ? 0 : 8));
    }

    // 6. Fin
    private void ended() {
        String error = ShareService.endedError;
        boolean shared = ShareService.endedDuration > 0;
        LinearLayout p = body(26);
        title(p, getString(R.string.ended), 32, ui.ink);
        text(p, error != null ? error : getString(R.string.ended_text), 17, ui.text, 12);
        if (shared) {
            add(p, ui.line(ui.line), 20);
            fact(p, getString(R.string.duration), time(ShareService.endedDuration));
            fact(p, getString(R.string.computer), ShareService.endedComputer);
        }
        ui.space(p);
        add(p, ui.primary(getString(R.string.share_again), new Runnable() {
            @Override public void run() { share(); }
        }), 0);
        add(p, ui.secondary(getString(R.string.go_home), to(HOME)), 12);
        show("ended", scene(.36f, 340, 62, Scene.EMPTY, Scene.NONE), p, ui.bg);
    }

    private void fact(LinearLayout p, String a, String b) {
        LinearLayout r = ui.row();
        r.setMinimumHeight(ui.dp(54));
        r.addView(ui.text(a, 16, 400, ui.text), ui.weight(0));
        r.addView(ui.text(b, 16, 600, ui.ink));
        p.addView(r);
        p.addView(ui.line(ui.line));
    }

    // Pas de Wi-Fi
    private void noWifi() {
        LinearLayout h = ui.row();
        h.addView(square(R.drawable.ic_back, getString(R.string.back), ui.floor, Ui.WHITE, to(HOME)));
        LinearLayout p = body(26);
        title(p, getString(R.string.hotspot_title), 30, ui.ink);
        text(p, getString(R.string.hotspot_text), 17, ui.text, 10);
        step(p, "1", getString(R.string.hotspot1), getString(R.string.hotspot1_text));
        step(p, "2", getString(R.string.hotspot2), getString(R.string.hotspot2_text));
        ui.space(p);
        add(p, ui.primary(getString(R.string.hotspot_open), new Runnable() {
            @Override public void run() { openHotspot(); }
        }), 0);
        add(p, ui.secondary(getString(R.string.hotspot_done), new Runnable() {
            @Override public void run() {
                if (LocalNet.address() == null) Toast.makeText(MainActivity.this, R.string.no_network, Toast.LENGTH_LONG).show();
                else share();
            }
        }), 12);
        show("nowifi", over(scene(.34f, 320, 92, Scene.EMPTY, Scene.WIFI), h), p, ui.bg);
    }

    private void step(LinearLayout p, String n, String a, String b) {
        LinearLayout r = ui.row();
        r.setGravity(Gravity.TOP);
        TextView t = ui.text(n, 16, 700, Ui.WHITE);
        t.setGravity(Gravity.CENTER);
        t.setBackground(ui.shape(ui.button, 10));
        r.addView(t, new LinearLayout.LayoutParams(ui.dp(32), ui.dp(32)));
        LinearLayout c = ui.col();
        c.addView(ui.text(a, 17, 600, ui.ink));
        c.addView(ui.text(b, 15, 400, ui.text), ui.at(Ui.FILL, Ui.WRAP, 3));
        r.addView(c, ui.weight(16));
        add(p, r, 20);
    }

    // Ordinateurs
    private void computers() {
        LinearLayout p = body(16);
        header(p, getString(R.string.computers), to(HOME));
        List<Prefs.Computer> l = prefs.computers();
        text(p, getString(l.isEmpty() ? R.string.computers_none : R.string.computers_text), 16, ui.text, 20);
        LinearLayout g = group(p, null);
        for (final Prefs.Computer c : l) {
            TextView f = ui.text(getString(R.string.forget), 15, 600, ui.accent);
            f.setPadding(ui.dp(12), ui.dp(14), 0, ui.dp(14));
            f.setContentDescription(getString(R.string.forget_name, c.name));
            ui.tap(f, new Runnable() {
                @Override public void run() { prefs.forget(c.id); render(); }
            });
            put(g, ui.item(R.drawable.ic_pc, c.name, getString(R.string.last_share, when(c.last)), f));
        }
        if (l.isEmpty()) p.removeView(g);
        show("computers", null, p, ui.bg);
    }

    /** Réglages réunis dans un bloc arrondi, avec ou sans titre. */
    private LinearLayout group(LinearLayout p, String name) {
        if (name != null) add(p, ui.title(name, 17, ui.ink), 26);
        LinearLayout g = ui.col();
        g.setBackground(ui.shape(ui.soft, 20));
        g.setPadding(ui.dp(18), ui.dp(4), ui.dp(14), ui.dp(4));
        add(p, g, name != null ? 10 : 20);
        return g;
    }

    private void put(LinearLayout g, View v) {
        if (g.getChildCount() > 0) g.addView(ui.line(ui.line));
        g.addView(v);
    }

    private View link(String title, String detail, Runnable r) {
        LinearLayout l = ui.item(0, title, detail, ui.icon(R.drawable.ic_chev, ui.text, 20));
        ui.tap(l, r);
        return l;
    }

    // Réglages
    private void settings() {
        LinearLayout p = body(16);
        header(p, getString(R.string.settings), to(HOME));
        add(p, ui.title(getString(R.string.picture), 17, ui.ink), 26);
        LinearLayout seg = ui.row();
        seg.setBackground(ui.shape(ui.soft, 20));
        seg.setPadding(ui.dp(5), ui.dp(5), ui.dp(5), ui.dp(5));
        int[] names = {R.string.q_auto, R.string.q_smooth, R.string.q_sharp};
        for (int i = 0; i < 3; i++) {
            final int q = i;
            boolean on = prefs.quality() == i;
            TextView t = ui.text(getString(names[i]), 16, 600, on ? Ui.WHITE : ui.ink);
            t.setGravity(Gravity.CENTER);
            t.setMinHeight(ui.dp(50));
            t.setSelected(on);
            if (on) t.setBackground(ui.shape(ui.button, 16));
            ui.tap(t, new Runnable() {
                @Override public void run() { prefs.setQuality(q); render(); }
            });
            seg.addView(t, new LinearLayout.LayoutParams(0, Ui.WRAP, 1));
        }
        add(p, seg, 10);
        text(p, getString(R.string.q_text), 14, ui.text, 10);

        LinearLayout g = group(p, getString(R.string.sharing));
        if (Build.VERSION.SDK_INT >= 29) put(g, ui.item(0, getString(R.string.phone_sound), getString(R.string.phone_sound_text), soundSwitch()));
        put(g, ui.item(0, getString(R.string.auto_stop), getString(R.string.auto_stop_text), ui.toggle(getString(R.string.auto_stop), prefs.autoStop(), new Ui.Toggle() {
            @Override public void set(boolean on) { prefs.setAutoStop(on); }
        })));
        if (Quiet.possible()) put(g, ui.item(0, getString(R.string.quiet), getString(R.string.quiet_text), ui.toggle(getString(R.string.quiet), prefs.quiet() && Quiet.allowed(this), new Ui.Toggle() {
            @Override public void set(boolean on) {
                prefs.setQuiet(on);
                if (on && !Quiet.allowed(MainActivity.this)) askQuiet();
            }
        })));
        put(g, link(getString(R.string.after_lock), getString(Settings.canDrawOverlays(this) ? R.string.after_lock_on : R.string.after_lock_off), new Runnable() {
            @Override public void run() { askOverlay(); }
        }));
        g = group(p, getString(R.string.help));
        put(g, link(getString(R.string.how_it_works), getString(R.string.three_steps), new Runnable() {
            @Override public void run() { openGuide(SETTINGS); }
        }));
        if (Build.VERSION.SDK_INT >= 33) put(g, link(getString(R.string.language), getString(R.string.language_name), new Runnable() {
            @Override public void run() { startSafely(new Intent(Settings.ACTION_APP_LOCALE_SETTINGS, Uri.fromParts("package", getPackageName(), null)), null); }
        }));
        put(g, link(getString(R.string.privacy), getString(R.string.privacy_text), new Runnable() {
            @Override public void run() { startSafely(new Intent(Intent.ACTION_VIEW, Uri.parse(getString(R.string.privacy_url))), getString(R.string.privacy_url)); }
        }));
        put(g, link(getString(R.string.open_source), getString(R.string.open_source_text), new Runnable() {
            @Override public void run() { startSafely(new Intent(Intent.ACTION_VIEW, Uri.parse(getString(R.string.source_url))), getString(R.string.source_url)); }
        }));
        show("settings", null, p, ui.bg);
    }

    private void startSafely(Intent i, String otherwise) {
        try {
            startActivity(i);
        } catch (ActivityNotFoundException e) {
            if (otherwise != null) Toast.makeText(this, otherwise, Toast.LENGTH_LONG).show();
        }
    }
}
