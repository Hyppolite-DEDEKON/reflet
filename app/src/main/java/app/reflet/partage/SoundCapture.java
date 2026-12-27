package app.reflet.partage;

import android.annotation.TargetApi;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioPlaybackCaptureConfiguration;
import android.media.AudioRecord;
import android.media.projection.MediaProjection;
import android.util.Log;
import app.reflet.partage.core.LocalServer;

/** Capture le son des apps (Android 10 et plus). Le micro n'est jamais utilisé. */
@TargetApi(29)
final class SoundCapture {
    private volatile boolean running = true;

    /** Retourne null si le téléphone refuse : le partage continue sans le son. */
    static SoundCapture start(MediaProjection projection, final LocalServer server) {
        final AudioRecord record;
        try {
            AudioPlaybackCaptureConfiguration conf = new AudioPlaybackCaptureConfiguration.Builder(projection)
                    .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                    .addMatchingUsage(AudioAttributes.USAGE_GAME)
                    .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
                    .build();
            record = new AudioRecord.Builder()
                    .setAudioFormat(new AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(48000).setChannelMask(AudioFormat.CHANNEL_IN_STEREO).build())
                    .setBufferSizeInBytes(3840 * 8)
                    .setAudioPlaybackCaptureConfig(conf)
                    .build();
            record.startRecording();
        } catch (RuntimeException e) {
            Log.w("Reflet", "Son indisponible", e);
            return null;
        }
        final SoundCapture s = new SoundCapture();
        Thread t = new Thread(new Runnable() {
            @Override public void run() {
                byte[] b = new byte[3840];
                while (s.running) {
                    int n = record.read(b, 0, b.length);
                    if (n <= 0) break;
                    server.media(LocalServer.AUDIO, System.nanoTime() / 1000, b, 0, n);
                }
                try { record.stop(); } catch (IllegalStateException ignored) { }
                record.release();
            }
        }, "reflet-son");
        t.setDaemon(true);
        t.start();
        return s;
    }

    void stop() { running = false; }
}
