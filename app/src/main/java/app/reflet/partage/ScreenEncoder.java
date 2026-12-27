package app.reflet.partage;

import android.content.Context;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaFormat;
import android.media.projection.MediaProjection;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.SystemClock;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.Display;
import android.view.Surface;
import app.reflet.partage.core.LocalServer;
import java.io.IOException;
import java.nio.ByteBuffer;

/** Capture l'écran et l'encode en H.264 avec la puce vidéo du téléphone. */
final class ScreenEncoder {
    interface Failure { void onEncoderFailed(); }

    private static final String TAG = "Reflet";
    private final DisplayManager displays;
    private final MediaProjection projection;
    private final LocalServer server;
    private final int quality;
    private final Failure failure;
    private final HandlerThread thread = new HandlerThread("reflet-video");
    private final Handler handler;

    private MediaCodec codec;
    private Surface surface;
    private VirtualDisplay display;
    private int screenW, screenH, maxBitrate, bitrate;
    private long lastFrame, lastKeyRequest, lastSlow;
    private boolean released;

    ScreenEncoder(Context c, MediaProjection projection, LocalServer server, int quality, Failure failure) {
        this.displays = (DisplayManager) c.getSystemService(Context.DISPLAY_SERVICE);
        this.projection = projection;
        this.server = server;
        this.quality = quality;
        this.failure = failure;
        thread.start();
        handler = new Handler(thread.getLooper());
    }

    private final DisplayManager.DisplayListener rotation = new DisplayManager.DisplayListener() {
        @Override public void onDisplayAdded(int id) { }
        @Override public void onDisplayRemoved(int id) { }
        @Override public void onDisplayChanged(int id) {
            if (id != Display.DEFAULT_DISPLAY || released) return;
            DisplayMetrics m = metrics();
            if (m.widthPixels != screenW || m.heightPixels != screenH) open();
        }
    };

    void start() {
        handler.post(new Runnable() {
            @Override public void run() {
                displays.registerDisplayListener(rotation, handler);
                open();
            }
        });
        handler.postDelayed(recover, 10000);
    }

    /** En qualité automatique, remonte doucement le débit quand le Wi-Fi tient. */
    private final Runnable recover = new Runnable() {
        @Override public void run() {
            if (released) return;
            if (bitrate < maxBitrate && SystemClock.elapsedRealtime() - lastSlow > 10000) setBitrate(Math.min(maxBitrate, bitrate * 5 / 4));
            handler.postDelayed(this, 5000);
        }
    };

    void slowNetwork() {
        if (quality != Prefs.AUTO) return;
        handler.post(new Runnable() {
            @Override public void run() {
                long now = SystemClock.elapsedRealtime();
                if (now - lastSlow < 1500) return;
                lastSlow = now;
                setBitrate(Math.max(800000, bitrate * 3 / 5));
            }
        });
    }

    private void setBitrate(int b) {
        bitrate = b;
        if (codec == null) return;
        Bundle p = new Bundle();
        p.putInt(MediaCodec.PARAMETER_KEY_VIDEO_BITRATE, b);
        try { codec.setParameters(p); } catch (IllegalStateException ignored) { }
    }

    /** Demande une image complète, même si l'écran est immobile. */
    void requestKeyFrame() {
        handler.post(new Runnable() {
            @Override public void run() {
                long now = SystemClock.elapsedRealtime();
                if (codec == null || released || now - lastKeyRequest < 400) return;
                lastKeyRequest = now;
                try {
                    Bundle p = new Bundle();
                    p.putInt(MediaCodec.PARAMETER_KEY_REQUEST_SYNC_FRAME, 0);
                    codec.setParameters(p);
                    if (now - lastFrame > 200 && display != null) {
                        // Rebrancher la surface force Android à redessiner l'écran.
                        display.setSurface(null);
                        display.setSurface(surface);
                    }
                } catch (IllegalStateException ignored) { }
            }
        });
    }

    private DisplayMetrics metrics() {
        DisplayMetrics m = new DisplayMetrics();
        displays.getDisplay(Display.DEFAULT_DISPLAY).getRealMetrics(m);
        return m;
    }

    private void open() {
        DisplayMetrics m = metrics();
        screenW = m.widthPixels;
        screenH = m.heightPixels;
        int wanted = quality == Prefs.SHARP ? 1920 : quality == Prefs.SMOOTH ? 1280 : 1600;
        int[] sizes = {wanted, 1280, 960};
        for (int longSide : sizes) {
            if (longSide > wanted) continue;
            closeCodec();
            float k = Math.min(1f, longSide / (float) Math.max(screenW, screenH));
            int w = Math.round(screenW * k / 16) * 16, h = Math.round(screenH * k / 16) * 16;
            try {
                openCodec(w, h, m.densityDpi);
                return;
            } catch (IOException e) {
                Log.w(TAG, "Encodeur refusé en " + w + "x" + h, e);
            } catch (IllegalStateException e) {
                Log.w(TAG, "Encodeur refusé en " + w + "x" + h, e);
            } catch (IllegalArgumentException e) {
                Log.w(TAG, "Encodeur refusé en " + w + "x" + h, e);
            } catch (SecurityException e) {
                Log.w(TAG, "Capture refusée", e);
                break;
            }
        }
        closeCodec();
        failure.onEncoderFailed();
    }

    private void openCodec(int w, int h, int dpi) throws IOException {
        int fps = quality == Prefs.SMOOTH ? 60 : 30;
        maxBitrate = quality == Prefs.SHARP ? 9000000 : quality == Prefs.SMOOTH ? 7000000 : 5000000;
        if (bitrate == 0) bitrate = maxBitrate;
        MediaFormat f = MediaFormat.createVideoFormat("video/avc", w, h);
        f.setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface);
        f.setInteger(MediaFormat.KEY_BIT_RATE, bitrate);
        f.setInteger(MediaFormat.KEY_FRAME_RATE, fps);
        f.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 3);
        f.setLong(MediaFormat.KEY_REPEAT_PREVIOUS_FRAME_AFTER, 100000);
        f.setInteger("priority", 0);
        f.setInteger("latency", 1);
        f.setInteger("max-bframes", 0);
        f.setFloat("max-fps-to-encoder", fps);

        codec = MediaCodec.createEncoderByType("video/avc");
        codec.setCallback(output, handler);
        codec.configure(f, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
        surface = codec.createInputSurface();
        codec.start();
        if (display == null) {
            display = projection.createVirtualDisplay("Reflet", w, h, dpi,
                    DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, surface, null, handler);
        } else {
            display.resize(w, h, dpi);
            display.setSurface(surface);
        }
    }

    private final MediaCodec.Callback output = new MediaCodec.Callback() {
        @Override public void onInputBufferAvailable(MediaCodec c, int i) { }

        @Override public void onOutputFormatChanged(MediaCodec c, MediaFormat f) {
            if (c != codec) return;
            ByteBuffer sps = f.getByteBuffer("csd-0").duplicate(), pps = f.getByteBuffer("csd-1").duplicate();
            byte[] b = new byte[sps.remaining() + pps.remaining()];
            int n = sps.remaining();
            sps.get(b, 0, n);
            pps.get(b, n, b.length - n);
            server.media(LocalServer.VIDEO_CONFIG, 0, b, 0, b.length);
        }

        @Override public void onOutputBufferAvailable(MediaCodec c, int i, MediaCodec.BufferInfo info) {
            if (c != codec) return;
            try {
                if (info.size > 0 && (info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                    ByteBuffer buf = c.getOutputBuffer(i);
                    buf.position(info.offset);
                    buf.limit(info.offset + info.size);
                    byte[] b = new byte[info.size];
                    buf.get(b);
                    boolean key = (info.flags & MediaCodec.BUFFER_FLAG_KEY_FRAME) != 0;
                    lastFrame = SystemClock.elapsedRealtime();
                    server.media(key ? LocalServer.VIDEO_KEY : LocalServer.VIDEO_DELTA, info.presentationTimeUs, b, 0, b.length);
                }
                c.releaseOutputBuffer(i, false);
            } catch (IllegalStateException e) {
                Log.w(TAG, "Image perdue", e);
            }
        }

        @Override public void onError(MediaCodec c, MediaCodec.CodecException e) {
            Log.e(TAG, "Encodeur arrêté", e);
            if (c == codec && !released) failure.onEncoderFailed();
        }
    };

    private void closeCodec() {
        if (display != null) display.setSurface(null);
        MediaCodec c = codec;
        codec = null;
        if (c != null) {
            try { c.stop(); } catch (IllegalStateException ignored) { }
            c.release();
        }
        if (surface != null) surface.release();
        surface = null;
    }

    void release() {
        handler.post(new Runnable() {
            @Override public void run() {
                if (released) return;
                released = true;
                displays.unregisterDisplayListener(rotation);
                closeCodec();
                if (display != null) display.release();
                handler.removeCallbacksAndMessages(null);
                thread.quitSafely();
            }
        });
    }
}
