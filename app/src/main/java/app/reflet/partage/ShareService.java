package app.reflet.partage;

import android.Manifest;
import android.app.KeyguardManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.graphics.PixelFormat;
import android.graphics.drawable.Icon;
import android.media.AudioManager;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import app.reflet.partage.core.LocalServer;
import java.io.ByteArrayOutputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.util.Collections;
import java.util.List;

/** Le partage en cours. Vit tant que l'utilisateur ne l'arrête pas. Fil principal uniquement. */
public final class ShareService extends Service implements LocalServer.Listener, ScreenEncoder.Failure {
    static final String START = "start", STOP = "stop", REFUSE = "refuse", LIGHT = "light";
    private static final int TYPE_PROJECTION = 0x20, TYPE_DEVICE = 0x10;
    private static final int NOTE_MAIN = 1, NOTE_REQUEST = 2, NOTE_RESUME = 3;
    private static final long IDLE_LIMIT = 10 * 60 * 1000;
    /** Une capture coupée si peu de temps après l'extinction de l'écran l'a été par le verrouillage. */
    private static final long LOCK_WINDOW = 5000;

    /** Service actif, ou null. */
    static ShareService current;
    /** Écran à prévenir d'un changement, ou null. */
    static Runnable watcher;
    /** Résumé du dernier partage terminé, lu une fois par l'écran de fin. */
    static long endedDuration = -1;
    static String endedComputer = "", endedError;

    private final Handler main = new Handler(Looper.getMainLooper());
    private Prefs prefs;
    private LocalServer server;
    private MediaProjection projection;
    private ScreenEncoder encoder;
    private SoundCapture soundCapture;
    private PowerManager.WakeLock screenOn, awake;
    private LocalServer.Viewer request;
    private String ip, lastComputer = "";
    private int port;
    private long liveSince, idleSince;
    private boolean paused, hidden, sound, stopping, locked;
    /** Capture coupée par le verrouillage : les ordinateurs attendent la reprise. */
    private boolean suspended, soundBefore, speakerMuted;
    private long suspendedSince, screenOffAt = -LOCK_WINDOW;
    private boolean listening;
    /** Fenêtre d'un pixel qui impose la luminosité minimale, ou null. */
    private View dim;
    /** Reprise déjà proposée depuis le dernier verrouillage. */
    boolean resumeOffered;

    // ------------------------------------------------------------ état lu par les écrans

    boolean live() { return projection != null; }
    boolean suspended() { return suspended; }
    boolean dark() { return dim != null; }
    String ip() { return ip; }
    int port() { return port; }
    LocalServer.Viewer request() { return request; }
    List<LocalServer.Viewer> viewers() { return server == null ? Collections.<LocalServer.Viewer>emptyList() : server.viewers(); }
    boolean paused() { return paused; }
    boolean hidden() { return hidden; }
    boolean sound() { return sound; }
    boolean soundPossible() { return soundCapture != null; }
    long elapsed() { return liveSince == 0 ? 0 : SystemClock.elapsedRealtime() - liveSince; }

    // ------------------------------------------------------------ vie du service

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public void onCreate() {
        super.onCreate();
        prefs = new Prefs(this);
        channels();
    }

    private void channels() {
        NotificationManager nm = notes();
        NotificationChannel a = new NotificationChannel("partage", getString(R.string.channel_share), NotificationManager.IMPORTANCE_LOW);
        NotificationChannel b = new NotificationChannel("demandes", getString(R.string.channel_requests), NotificationManager.IMPORTANCE_HIGH);
        // Même notifications masquées, une demande d'ordinateur et le bouton « Arrêter » restent visibles.
        if (Quiet.allowed(this)) {
            a.setBypassDnd(true);
            b.setBypassDnd(true);
        }
        nm.createNotificationChannel(a);
        nm.createNotificationChannel(b);
    }

    @Override public int onStartCommand(Intent i, int flags, int id) {
        String action = i == null ? null : i.getAction();
        if (START.equals(action)) {
            if (current == null) begin();
            else foreground(live());
        } else if (REFUSE.equals(action)) {
            if (request != null) refuse(request);
        } else if (LIGHT.equals(action)) {
            setDark(false);
        } else if (STOP.equals(action)) {
            end(null);
        }
        // Vieux bouton de notification : rien à faire tourner.
        if (current != this) stopSelf();
        return START_NOT_STICKY;
    }

    private void begin() {
        current = this;
        endedDuration = -1;
        endedError = null;
        // L'adresse d'abord : Android affiche plus tard la notification donnée ici, sans ses mises à jour.
        openServer();
        foreground(false);
        idleSince = SystemClock.elapsedRealtime();
        IntentFilter f = new IntentFilter(Intent.ACTION_SCREEN_OFF);
        f.addAction(Intent.ACTION_USER_PRESENT);
        registerReceiver(lockEvents, f);
        listening = true;
        main.postDelayed(watch, 3000);
        changed();
    }

    private void foreground(boolean capture) {
        Notification n = mainNote();
        if (Build.VERSION.SDK_INT >= 29) startForeground(NOTE_MAIN, n, capture ? TYPE_DEVICE | TYPE_PROJECTION : TYPE_DEVICE);
        else startForeground(NOTE_MAIN, n);
    }

    private void openServer() {
        ip = LocalNet.address();
        if (ip == null) return;
        String phone = Settings.Global.getString(getContentResolver(), "device_name");
        final LocalServer s = new LocalServer(phone == null || phone.length() == 0 ? Build.MODEL : phone, new LocalServer.Files() {
            @Override public byte[] read(String path) throws IOException { return asset(path); }
        }, this);
        // Android interdit le réseau sur le fil principal : l'ouverture se fait à côté (quelques ms).
        final int[] opened = {0};
        final String address = ip;
        Thread t = new Thread(new Runnable() {
            @Override public void run() {
                try {
                    opened[0] = s.start(address);
                } catch (IOException e) {
                    Log.w("Reflet", "Serveur impossible", e);
                }
            }
        });
        t.start();
        try { t.join(); } catch (InterruptedException ignored) { }
        port = opened[0];
        server = port == 0 ? null : s;
        if (server == null) ip = null;
    }

    private byte[] asset(String path) throws IOException {
        if (!path.matches("/viewer\\.(html|js)|/fonts/sg\\d00\\.woff2")) return null;
        InputStream in;
        try {
            in = getAssets().open(path.substring(1));
        } catch (FileNotFoundException e) {
            return null;
        }
        try {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] b = new byte[16384];
            int n;
            while ((n = in.read(b)) > 0) o.write(b, 0, n);
            return o.toByteArray();
        } finally {
            in.close();
        }
    }

    /** Suit les changements de réseau et l'arrêt automatique. */
    private final Runnable watch = new Runnable() {
        @Override public void run() {
            if (stopping) return;
            String now = LocalNet.address();
            if (now != null && !now.equals(ip)) {
                if (live() || suspended) {
                    end(getString(R.string.err_network));
                    return;
                }
                if (server != null) server.stop();
                clearRequest();
                openServer();
                foreground(false);
                changed();
            }
            if (suspended && SystemClock.elapsedRealtime() - suspendedSince > IDLE_LIMIT) {
                locked = true;
                end(getString(R.string.err_locked));
                return;
            }
            if (prefs.autoStop() && viewers().isEmpty() && request == null
                    && SystemClock.elapsedRealtime() - idleSince > IDLE_LIMIT) {
                end(getString(R.string.err_idle));
                return;
            }
            main.postDelayed(this, 3000);
        }
    };

    void end(String error) {
        if (stopping) return;
        stopping = true;
        main.removeCallbacksAndMessages(null);
        if (listening) unregisterReceiver(lockEvents);
        listening = false;
        Quiet.set(this, false);
        endedDuration = elapsed();
        endedComputer = lastComputer;
        endedError = error;
        clearRequest();
        keepScreenOn(false);
        keepAwake(false);
        muteSpeaker(false);
        lightUp();
        notes().cancel(NOTE_RESUME);
        if (server != null) server.stop(locked);
        if (soundCapture != null) soundCapture.stop();
        if (encoder != null) encoder.release();
        MediaProjection p = projection;
        projection = null;
        if (p != null) {
            p.unregisterCallback(projectionEnd);
            p.stop();
        }
        if (current == this) current = null;
        stopForeground(true);
        stopSelf();
        changed();
    }

    @Override public void onDestroy() {
        end(null);
        super.onDestroy();
    }

    // ------------------------------------------------------------ accord et capture

    /** Le premier accord passe par la demande de capture d'Android, d'où le résultat reçu ici. */
    void startCapture(LocalServer.Viewer v, int code, Intent data) {
        if (stopping || v == null || v != request) return;
        if (capture(code, data)) approve(v);
    }

    /** Après un verrouillage : même adresse, mêmes ordinateurs, seul Android redemande son accord. */
    void resume(int code, Intent data) {
        if (stopping || !suspended) return;
        if (capture(code, data)) apply();
    }

    private boolean capture(int code, Intent data) {
        // Avant la première image, pour qu'aucune notification ne soit envoyée.
        if (prefs.quiet()) {
            channels();
            Quiet.set(this, true);
        }
        try {
            foreground(true);
            MediaProjectionManager m = (MediaProjectionManager) getSystemService(Context.MEDIA_PROJECTION_SERVICE);
            projection = m.getMediaProjection(code, data);
            projection.registerCallback(projectionEnd, main);
        } catch (RuntimeException e) {
            Log.e("Reflet", "Capture impossible", e);
            end(getString(R.string.err_capture));
            return false;
        }
        if (liveSince == 0) liveSince = SystemClock.elapsedRealtime();
        if (prefs.sound()) openSound();
        if (suspended) {
            suspended = false;
            sound = sound && soundBefore;
            keepAwake(false);
            notes().cancel(NOTE_RESUME);
        }
        server.setState(paused, hidden, sound);
        encoder = new ScreenEncoder(this, projection, server, prefs.quality(), this);
        encoder.start();
        keepScreenOn(!viewers().isEmpty());
        return true;
    }

    /** Android coupe la capture au verrouillage : on garde le serveur et les ordinateurs en attente. */
    private void suspend() {
        suspended = true;
        resumeOffered = false;
        suspendedSince = SystemClock.elapsedRealtime();
        Quiet.set(this, false);
        // Sans autorisation, le son n'avait pas démarré : il pourra le faire à la reprise.
        soundBefore = sound || soundCapture == null;
        sound = false;
        if (soundCapture != null) soundCapture.stop();
        soundCapture = null;
        if (encoder != null) encoder.release();
        encoder = null;
        projection.unregisterCallback(projectionEnd);
        projection = null;
        keepScreenOn(false);
        lightUp();
        keepAwake(true);
        foreground(false);
        apply();
        if (phoneLocked()) notes().notify(NOTE_RESUME, resumeNote());
        else offerResume();
    }

    private boolean phoneLocked() {
        return ((KeyguardManager) getSystemService(Context.KEYGUARD_SERVICE)).isKeyguardLocked()
                || !((PowerManager) getSystemService(Context.POWER_SERVICE)).isInteractive();
    }

    private final BroadcastReceiver lockEvents = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            if (stopping) return;
            if (Intent.ACTION_SCREEN_OFF.equals(i.getAction())) {
                screenOffAt = SystemClock.elapsedRealtime();
                // Chaque déverrouillage a droit à une nouvelle demande.
                resumeOffered = false;
            } else if (suspended) {
                offerResume();
            }
        }
    };

    /** Téléphone déverrouillé : la demande d'Android s'affiche sans avoir à chercher Reflet. */
    private void offerResume() {
        changed();
        if (watcher == null && Settings.canDrawOverlays(this)) {
            // Android n'autorise l'ouverture depuis l'arrière-plan qu'avec cette autorisation.
            try {
                startActivity(new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP));
            } catch (RuntimeException e) {
                Log.w("Reflet", "Ouverture impossible", e);
            }
        }
        // Sinon, ou si l'ouverture a échoué : une notification qui s'affiche par-dessus l'app en cours.
        main.postDelayed(new Runnable() {
            @Override public void run() {
                if (stopping || !suspended || resumeOffered || phoneLocked()) return;
                notes().cancel(NOTE_RESUME);
                notes().notify(NOTE_RESUME, resumeNote());
            }
        }, 1200);
    }

    /** L'écran de Reflet affiche la demande : la notification ne sert plus. */
    void resumeShown() {
        resumeOffered = true;
        notes().cancel(NOTE_RESUME);
    }

    /** Écran éteint, le téléphone doit encore répondre aux ordinateurs en attente (10 minutes au plus). */
    private void keepAwake(boolean on) {
        if (awake == null) {
            if (!on) return;
            awake = ((PowerManager) getSystemService(Context.POWER_SERVICE)).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "reflet:attente");
            awake.setReferenceCounted(false);
        }
        if (on) awake.acquire(IDLE_LIMIT + 10000);
        else if (awake.isHeld()) awake.release();
    }

    /** La luminosité ne change pas l'image envoyée : l'ordinateur voit toujours l'écran normalement. */
    void setDark(boolean on) {
        if (!on) lightUp();
        else if (dim == null && live() && Settings.canDrawOverlays(this)) {
            WindowManager.LayoutParams l = new WindowManager.LayoutParams(1, 1, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE, PixelFormat.TRANSLUCENT);
            l.gravity = Gravity.TOP | Gravity.LEFT;
            l.screenBrightness = 0f;
            View v = new View(this);
            try {
                ((WindowManager) getSystemService(Context.WINDOW_SERVICE)).addView(v, l);
                dim = v;
            } catch (RuntimeException e) {
                Log.w("Reflet", "Écran sombre impossible", e);
            }
        }
        if (stopping || current != this) return;
        updateNote();
        changed();
    }

    private void lightUp() {
        if (dim == null) return;
        ((WindowManager) getSystemService(Context.WINDOW_SERVICE)).removeViewImmediate(dim);
        dim = null;
    }

    /** Le son sort d'un seul côté : le haut-parleur se tait tant qu'un ordinateur le joue. */
    private void updateSpeaker() {
        boolean played = false;
        for (LocalServer.Viewer v : viewers()) played |= v.listening;
        muteSpeaker(played && live() && sound && !paused && !hidden);
    }

    private void muteSpeaker(boolean on) {
        if (on == speakerMuted) return;
        AudioManager a = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        // Déjà coupé par l'utilisateur : ne pas le rallumer ensuite.
        if (on && a.isStreamMute(AudioManager.STREAM_MUSIC)) return;
        a.adjustStreamVolume(AudioManager.STREAM_MUSIC, on ? AudioManager.ADJUST_MUTE : AudioManager.ADJUST_UNMUTE, 0);
        speakerMuted = on;
    }

    private void openSound() {
        if (Build.VERSION.SDK_INT < 29 || soundCapture != null || !soundAllowed()) return;
        soundCapture = SoundCapture.start(projection, server);
        sound = soundCapture != null;
    }

    boolean soundAllowed() { return checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED; }

    /** Autorisation donnée pendant le partage : le son démarre sans tout relancer. */
    void startSound() {
        if (stopping || !live()) return;
        openSound();
        apply();
    }

    /** Un écran qui s'éteint verrouille le téléphone, et Android coupe alors la capture. */
    @SuppressWarnings("deprecation")
    private void keepScreenOn(boolean on) {
        if (screenOn == null) {
            if (!on) return;
            PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
            screenOn = pm.newWakeLock(PowerManager.SCREEN_DIM_WAKE_LOCK, "reflet:partage");
            screenOn.setReferenceCounted(false);
        }
        if (on) screenOn.acquire();
        else if (screenOn.isHeld()) screenOn.release();
    }

    void approve(LocalServer.Viewer v) {
        if (v != request) return;
        lastComputer = v.name;
        clearRequest();
        server.approve(v);
        updateNote();
        changed();
    }

    void refuse(LocalServer.Viewer v) {
        if (v != request) return;
        clearRequest();
        server.refuse(v);
        changed();
    }

    private void clearRequest() {
        request = null;
        notes().cancel(NOTE_REQUEST);
    }

    private final MediaProjection.Callback projectionEnd = new MediaProjection.Callback() {
        @Override public void onStop() {
            if (stopping || projection == null) return;
            if (byLock()) {
                suspend();
                return;
            }
            // Déverrouillé très vite, l'annonce de l'extinction peut arriver juste après.
            main.postDelayed(new Runnable() {
                @Override public void run() {
                    if (stopping || projection == null) return;
                    if (byLock()) suspend();
                    else end(null);
                }
            }, 700);
        }
    };

    private boolean byLock() { return phoneLocked() || SystemClock.elapsedRealtime() - screenOffAt < LOCK_WINDOW; }

    void setPaused(boolean v) { paused = v; apply(); }
    void setHidden(boolean v) { hidden = v; apply(); }
    void setSound(boolean v) { sound = v && soundCapture != null; apply(); }

    private void apply() {
        if (server != null) server.setState(paused, hidden, sound, suspended);
        updateSpeaker();
        updateNote();
        changed();
    }

    // ------------------------------------------------------------ messages du serveur (autres fils)

    @Override public void onRequest(final LocalServer.Viewer v) {
        main.post(new Runnable() {
            @Override public void run() {
                if (stopping) return;
                request = v;
                if (watcher == null) notes().notify(NOTE_REQUEST, requestNote(v));
                changed();
            }
        });
    }

    @Override public void onRequestGone(final LocalServer.Viewer v) {
        main.post(new Runnable() {
            @Override public void run() {
                if (request != v) return;
                clearRequest();
                changed();
            }
        });
    }

    @Override public void onViewersChanged() {
        main.post(new Runnable() {
            @Override public void run() {
                if (stopping) return;
                if (viewers().isEmpty()) idleSince = SystemClock.elapsedRealtime();
                keepScreenOn(live() && !viewers().isEmpty());
                keepAwake(suspended);
                updateSpeaker();
                updateNote();
                changed();
            }
        });
    }

    @Override public void onNeedKeyFrame() {
        ScreenEncoder e = encoder;
        if (e != null) e.requestKeyFrame();
    }

    @Override public void onSlowNetwork() {
        ScreenEncoder e = encoder;
        if (e != null) e.slowNetwork();
    }

    @Override public void onEncoderFailed() {
        main.post(new Runnable() {
            @Override public void run() { end(getString(R.string.err_encoder)); }
        });
    }

    private void changed() { if (watcher != null) watcher.run(); }

    // ------------------------------------------------------------ notifications

    private NotificationManager notes() { return (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE); }

    private void updateNote() { if (!stopping) notes().notify(NOTE_MAIN, mainNote()); }

    private PendingIntent open() {
        return PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE);
    }

    private PendingIntent command(int code, String action) {
        return PendingIntent.getService(this, code, new Intent(this, ShareService.class).setAction(action), PendingIntent.FLAG_IMMUTABLE);
    }

    private Notification.Action action(String label, PendingIntent p) {
        return new Notification.Action.Builder(Icon.createWithResource(this, R.drawable.ic_cast), label, p).build();
    }

    private Notification mainNote() {
        int n = viewers().size();
        String title = suspended ? getString(R.string.on_hold) : !live() ? getString(R.string.waiting) : hidden ? getString(R.string.live_hidden) : paused ? getString(R.string.live_paused) : getString(R.string.note_shared);
        String text = suspended ? getString(R.string.note_resume) : !live() ? (ip == null ? getString(R.string.note_no_network) : ip + ":" + port)
                : n == 0 ? getString(R.string.sees_nobody) : n == 1 ? getString(R.string.note_one) : getString(R.string.note_many, n);
        Notification.Builder b = new Notification.Builder(this, "partage")
                .setSmallIcon(R.drawable.ic_cast).setColor(0xFF1B3FD6).setContentTitle(title).setContentText(text)
                .setContentIntent(open()).setOngoing(true).addAction(action(getString(R.string.stop), command(1, STOP)));
        if (dark()) b.addAction(action(getString(R.string.note_light), command(3, LIGHT)));
        return b.build();
    }

    private Notification resumeNote() {
        return new Notification.Builder(this, "demandes")
                .setSmallIcon(R.drawable.ic_cast).setColor(0xFF1B3FD6)
                .setContentTitle(getString(R.string.on_hold)).setContentText(phoneLocked() ? getString(R.string.note_unlock) : getString(R.string.note_tap))
                .setContentIntent(open()).setAutoCancel(true)
                .addAction(action(getString(R.string.stop), command(1, STOP))).build();
    }

    private Notification requestNote(LocalServer.Viewer v) {
        return new Notification.Builder(this, "demandes")
                .setSmallIcon(R.drawable.ic_cast).setColor(0xFF1B3FD6)
                .setContentTitle(getString(R.string.note_request, v.number))
                .setContentText(getString(R.string.note_request_text, v.name))
                .setContentIntent(open()).setAutoCancel(true).setTimeoutAfter(60000)
                .addAction(action(getString(R.string.refuse), command(2, REFUSE))).addAction(action(getString(R.string.note_check), open())).build();
    }
}
