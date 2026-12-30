package app.reflet.partage.core;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.Charset;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Petit serveur HTTP + WebSocket embarqué dans le téléphone.
 * Java pur, sans dépendance Android : il se teste sur un ordinateur.
 *
 * Aucun octet de l'écran n'est envoyé à un ordinateur tant que le
 * propriétaire du téléphone ne l'a pas accepté.
 */
public final class LocalServer {
    public static final int VIDEO_CONFIG = 0, VIDEO_KEY = 1, VIDEO_DELTA = 2, AUDIO = 3;

    public static final int MAX_VIEWERS = 3;
    private static final int MAX_CONNECTIONS = 24;
    private static final int MAX_REFUSALS = 3;
    private static final int REQUEST_TIMEOUT_MS = 60000;
    private static final int SILENCE_TIMEOUT_MS = 12000;
    private static final int MAX_GOP_BYTES = 12 * 1024 * 1024;
    private static final Charset UTF8 = Charset.forName("UTF-8");

    /** Appelé depuis les fils du serveur : à renvoyer vers le fil principal. */
    public interface Listener {
        void onRequest(Viewer v);
        /** La demande a disparu (onglet fermé, délai dépassé). */
        void onRequestGone(Viewer v);
        void onViewersChanged();
        void onNeedKeyFrame();
        /** Un ordinateur ne suit plus : baisser le débit. */
        void onSlowNetwork();
    }

    /** Fichiers servis au navigateur. Retourne null si le chemin est inconnu. */
    public interface Files {
        byte[] read(String path) throws IOException;
    }

    private final Files files;
    private final Listener listener;
    private final String phoneName;
    private final SecureRandom random = new SecureRandom();
    private final AtomicInteger connections = new AtomicInteger();

    private final Object lock = new Object();
    private final List<Viewer> viewers = new ArrayList<Viewer>();
    private final Map<String, String> tokens = new HashMap<String, String>();
    private final Map<String, Integer> refusals = new HashMap<String, Integer>();
    private final List<Socket> sockets = new ArrayList<Socket>();
    private final List<byte[]> gop = new ArrayList<byte[]>();
    private int gopBytes;
    private byte[] config;
    private Viewer pending;
    private boolean paused, hidden, sound, locked;
    private volatile boolean running;
    private ServerSocket server;

    public LocalServer(String phoneName, Files files, Listener listener) {
        this.phoneName = phoneName;
        this.files = files;
        this.listener = listener;
    }

    // ---------------------------------------------------------------- vie du serveur

    /** Port tiré au hasard entre 7000 et 9999 : quatre chiffres à taper, et aucun port refusé par les navigateurs. */
    public int start(String ip) throws IOException { return start(ip, 0); }

    /** N'écoute que sur l'adresse locale donnée, jamais sur les données mobiles. fixedPort 0 : port au hasard. */
    public int start(String ip, int fixedPort) throws IOException {
        IOException last = null;
        for (int i = 0; i < (fixedPort == 0 ? 20 : 1); i++) {
            int port = fixedPort == 0 ? 7000 + random.nextInt(3000) : fixedPort;
            final ServerSocket s = new ServerSocket();
            try {
                s.setReuseAddress(true);
                s.bind(new InetSocketAddress(InetAddress.getByName(ip), port), 16);
            } catch (IOException e) {
                last = e;
                s.close();
                continue;
            }
            server = s;
            running = true;
            Thread t = new Thread(new Runnable() {
                @Override public void run() { acceptLoop(s); }
            }, "reflet-accept");
            t.setDaemon(true);
            t.start();
            return port;
        }
        throw last != null ? last : new IOException("Aucun port libre");
    }

    /** Termine la session : prévient les navigateurs et oublie tous les accords. */
    public void stop() { stop(false); }

    /** locked : le téléphone a été verrouillé, la page l'explique. */
    public void stop(boolean locked) {
        List<Viewer> all;
        synchronized (lock) {
            running = false;
            all = new ArrayList<Viewer>(viewers);
            if (pending != null) all.add(pending);
            viewers.clear();
            pending = null;
            tokens.clear();
            gop.clear();
            gopBytes = 0;
            config = null;
        }
        for (Viewer v : all) v.finish(locked ? "{\"t\":\"locked\"}" : "{\"t\":\"end\"}");
        closeQuietly(server);
        // Laisse 300 ms aux messages de fin, puis coupe tout ce qui reste.
        Thread t = new Thread(new Runnable() {
            @Override public void run() {
                try { Thread.sleep(300); } catch (InterruptedException ignored) { }
                List<Socket> rest;
                synchronized (lock) { rest = new ArrayList<Socket>(sockets); }
                for (Socket s : rest) closeQuietly(s);
            }
        }, "reflet-close");
        t.setDaemon(true);
        t.start();
    }

    private void acceptLoop(ServerSocket s) {
        while (running) {
            final Socket c;
            try {
                c = s.accept();
            } catch (IOException e) {
                return;
            }
            if (connections.incrementAndGet() > MAX_CONNECTIONS) {
                connections.decrementAndGet();
                closeQuietly(c);
                continue;
            }
            synchronized (lock) { sockets.add(c); }
            Thread t = new Thread(new Runnable() {
                @Override public void run() {
                    try {
                        handle(c);
                    } catch (IOException ignored) {
                        // Navigateur parti.
                    } finally {
                        closeQuietly(c);
                        synchronized (lock) { sockets.remove(c); }
                        connections.decrementAndGet();
                    }
                }
            }, "reflet-client");
            t.setDaemon(true);
            t.start();
        }
    }

    // ---------------------------------------------------------------- accords

    public void approve(Viewer v) {
        String token = randomHex(16);
        synchronized (lock) {
            if (!running || pending != v || v.closed) return;
            pending = null;
            tokens.put(token, v.browserId);
            admit(v, token);
        }
        listener.onViewersChanged();
    }

    public void refuse(Viewer v) {
        synchronized (lock) {
            if (pending != v) return;
            pending = null;
            Integer n = refusals.get(v.ip);
            refusals.put(v.ip, n == null ? 1 : n + 1);
        }
        v.finish("{\"t\":\"denied\"}");
    }

    /** À appeler avec le verrou. */
    private void admit(Viewer v, String token) {
        v.approved = true;
        viewers.add(v);
        v.text("{\"t\":\"ok\",\"phone\":" + json(phoneName) + ",\"token\":\"" + token + "\"}");
        v.text(stateJson());
        if (!hidden) replay(v);
    }

    private void replay(Viewer v) {
        if (config != null) v.binary(config, true);
        for (byte[] f : gop) v.binary(f, true);
        v.waitKey = gop.isEmpty();
    }

    public List<Viewer> viewers() {
        synchronized (lock) { return new ArrayList<Viewer>(viewers); }
    }

    // ---------------------------------------------------------------- flux

    public void setState(boolean paused, boolean hidden, boolean sound) { setState(paused, hidden, sound, false); }

    /** locked : téléphone verrouillé. Rien n'est envoyé, mais les ordinateurs restent connectés. */
    public void setState(boolean paused, boolean hidden, boolean sound, boolean locked) {
        hidden |= locked;
        synchronized (lock) {
            this.locked = locked;
            boolean wasStopped = this.paused || this.hidden;
            this.paused = paused;
            this.hidden = hidden;
            this.sound = sound;
            boolean stopped = paused || hidden;
            if (hidden || (wasStopped && !stopped)) {
                // Rien d'enregistré pendant ou avant une coupure ne doit ressortir après.
                gop.clear();
                gopBytes = 0;
            }
            for (Viewer v : viewers) {
                if (hidden) v.dropVideo();
                v.text(stateJson());
                if (stopped || wasStopped) v.waitKey = true;
            }
        }
        if (!paused && !hidden) listener.onNeedKeyFrame();
    }

    private String stateJson() {
        return "{\"t\":\"state\",\"paused\":" + paused + ",\"hidden\":" + hidden + ",\"sound\":" + sound + ",\"locked\":" + locked + "}";
    }

    public void media(int type, long ptsUs, byte[] data, int off, int len) {
        byte[] m = new byte[9 + len];
        m[0] = (byte) type;
        for (int i = 0; i < 8; i++) m[1 + i] = (byte) (ptsUs >>> (56 - 8 * i));
        System.arraycopy(data, off, m, 9, len);
        boolean needKey = false, slow = false;
        synchronized (lock) {
            if (!running) return;
            if (type == VIDEO_CONFIG) {
                config = m;
                gop.clear();
                gopBytes = 0;
                for (Viewer v : viewers) { v.binary(m, true); v.waitKey = true; }
                return;
            }
            if (paused || hidden) return;
            if (type == AUDIO) {
                if (sound) for (Viewer v : viewers) v.audio(m);
                return;
            }
            if (type == VIDEO_KEY) {
                gop.clear();
                gopBytes = 0;
            }
            if (type == VIDEO_KEY || !gop.isEmpty()) {
                if (gopBytes + m.length > MAX_GOP_BYTES) {
                    gop.clear();
                    gopBytes = 0;
                    needKey = true;
                } else {
                    gop.add(m);
                    gopBytes += m.length;
                }
            }
            for (Viewer v : viewers) {
                if (v.waitKey && type != VIDEO_KEY) continue;
                v.waitKey = false;
                if (!v.binary(m, false)) {
                    // Réseau trop lent : on saute jusqu'à la prochaine image complète.
                    v.dropVideo();
                    v.waitKey = true;
                    needKey = true;
                    slow = true;
                }
            }
        }
        if (slow) listener.onSlowNetwork();
        if (needKey) listener.onNeedKeyFrame();
    }

    // ---------------------------------------------------------------- HTTP

    private void handle(Socket s) throws IOException {
        s.setTcpNoDelay(true);
        s.setSoTimeout(SILENCE_TIMEOUT_MS);
        InputStream in = new BufferedInputStream(s.getInputStream());
        OutputStream out = s.getOutputStream();
        String[] first = null;
        Map<String, String> h = new HashMap<String, String>();
        int total = 0;
        while (true) {
            String line = readLine(in);
            if (line == null) return;
            total += line.length();
            if (total > 16384) return;
            if (line.length() == 0) break;
            if (first == null) {
                first = line.split(" ");
                continue;
            }
            int c = line.indexOf(':');
            if (c > 0) h.put(line.substring(0, c).trim().toLowerCase(Locale.ROOT), line.substring(c + 1).trim());
        }
        if (first == null || first.length < 2) return;
        // Un site externe ne doit pas pouvoir se faire passer pour cette page (DNS rebinding).
        String self = s.getLocalAddress().getHostAddress() + ":" + s.getLocalPort();
        if (!self.equals(h.get("host"))) {
            respond(out, "403 Forbidden", "text/plain; charset=utf-8", "Forbidden".getBytes(UTF8));
            return;
        }
        if (!"GET".equals(first[0])) {
            respond(out, "405 Method Not Allowed", "text/plain; charset=utf-8", new byte[0]);
            return;
        }
        String path = first[1];
        int q = path.indexOf('?');
        if (q >= 0) path = path.substring(0, q);
        if (path.equals("/ws")) {
            if (!("http://" + self).equals(h.get("origin")) || h.get("sec-websocket-key") == null) {
                respond(out, "403 Forbidden", "text/plain; charset=utf-8", new byte[0]);
                return;
            }
            webSocket(s, in, out, h);
            return;
        }
        byte[] body = files.read(path.equals("/") ? "/viewer.html" : path);
        if (body == null) respond(out, "404 Not Found", "text/plain; charset=utf-8", "Not found".getBytes(UTF8));
        else respond(out, "200 OK", mime(path), body);
    }

    private static String mime(String p) {
        if (p.endsWith(".woff2")) return "font/woff2";
        if (p.endsWith(".js")) return "text/javascript; charset=utf-8";
        return "text/html; charset=utf-8";
    }

    private static void respond(OutputStream out, String status, String type, byte[] body) throws IOException {
        String head = "HTTP/1.1 " + status + "\r\nContent-Type: " + type + "\r\nContent-Length: " + body.length
                + "\r\nCache-Control: no-store\r\nX-Content-Type-Options: nosniff\r\nX-Frame-Options: DENY"
                + "\r\nReferrer-Policy: no-referrer\r\nConnection: close\r\n\r\n";
        out.write(head.getBytes(UTF8));
        out.write(body);
        out.flush();
    }

    private static String readLine(InputStream in) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        int c;
        while ((c = in.read()) != '\n') {
            if (c < 0) return null;
            if (c != '\r') b.write(c);
            if (b.size() > 8192) throw new IOException("Ligne trop longue");
        }
        return new String(b.toByteArray(), UTF8);
    }

    // ---------------------------------------------------------------- WebSocket

    private void webSocket(Socket s, InputStream in, OutputStream out, Map<String, String> h) throws IOException {
        String accept;
        try {
            MessageDigest sha = MessageDigest.getInstance("SHA-1");
            accept = base64(sha.digest((h.get("sec-websocket-key") + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").getBytes(UTF8)));
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IOException(e.toString());
        }
        out.write(("HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Accept: "
                + accept + "\r\n\r\n").getBytes(UTF8));
        out.flush();

        Viewer v = new Viewer(s, out, s.getInetAddress().getHostAddress(), describe(h.get("user-agent")));
        try {
            DataInputStream din = new DataInputStream(in);
            while (!v.closed) {
                String msg = readMessage(din, v);
                if (msg == null) break;
                if (msg.startsWith("hello|") && !v.greeted) {
                    v.greeted = true;
                    hello(v, msg.split("\\|", -1));
                } else if (msg.equals("key") && v.approved) {
                    synchronized (lock) { v.waitKey = true; }
                    listener.onNeedKeyFrame();
                } else if (msg.startsWith("snd|") && v.approved) {
                    v.listening = msg.equals("snd|1");
                    listener.onViewersChanged();
                }
                if (!v.approved && v.greeted && System.currentTimeMillis() - v.since > REQUEST_TIMEOUT_MS) {
                    v.finish("{\"t\":\"timeout\"}");
                    break;
                }
            }
        } finally {
            v.close();
            boolean wasPending = false, wasViewer;
            synchronized (lock) {
                if (pending == v) { pending = null; wasPending = true; }
                wasViewer = viewers.remove(v);
            }
            if (wasPending) listener.onRequestGone(v);
            if (wasViewer) listener.onViewersChanged();
        }
    }

    private void hello(Viewer v, String[] p) {
        String id = p.length > 1 && p[1].matches("[0-9a-f]{32}") ? p[1] : "";
        String token = p.length > 2 ? p[2] : "";
        v.browserId = id;
        String answer = null;
        boolean ask = false;
        synchronized (lock) {
            if (!running) {
                answer = "end";
            } else if (viewers.size() >= MAX_VIEWERS) {
                answer = "full";
            } else if (token.length() == 32 && id.length() > 0 && id.equals(tokens.get(token))) {
                // Même navigateur, même session : la reprise ne redemande pas l'accord.
                admit(v, token);
            } else if (refusals.containsKey(v.ip) && refusals.get(v.ip) >= MAX_REFUSALS) {
                answer = "blocked";
            } else if (pending != null) {
                answer = "busy";
            } else {
                pending = v;
                v.number = 10 + random.nextInt(90);
                v.text("{\"t\":\"wait\",\"n\":" + v.number + ",\"phone\":" + json(phoneName) + "}");
                ask = true;
            }
        }
        if (answer != null) v.finish("{\"t\":\"" + answer + "\"}");
        else if (ask) listener.onRequest(v);
        else listener.onViewersChanged();
    }

    /** Lit un message texte complet. Les navigateurs n'envoient ici que de très petits messages. */
    private static String readMessage(DataInputStream in, Viewer v) throws IOException {
        while (true) {
            int b0 = in.read();
            if (b0 < 0) return null;
            int b1 = in.readUnsignedByte();
            int len = b1 & 127;
            if (len == 126) len = in.readUnsignedShort();
            else if (len == 127) return null;
            if ((b1 & 128) == 0 || len > 1024 || (b0 & 128) == 0) return null;
            byte[] mask = new byte[4];
            in.readFully(mask);
            byte[] d = new byte[len];
            in.readFully(d);
            for (int i = 0; i < len; i++) d[i] ^= mask[i & 3];
            int op = b0 & 15;
            if (op == 8) return null;
            if (op == 9) { v.pong(d); continue; }
            if (op == 1) return new String(d, UTF8);
        }
    }

    // ---------------------------------------------------------------- un ordinateur

    public final class Viewer {
        public final String ip;
        /** Par exemple « Chrome (Windows) ». */
        public final String name;
        public final long since = System.currentTimeMillis();
        /** Identifiant aléatoire gardé par le navigateur, vide s'il n'en a pas. */
        public volatile String browserId = "";
        /** Nombre affiché sur les deux appareils. */
        public volatile int number;
        /** Cet ordinateur joue le son du téléphone. */
        public volatile boolean listening;

        volatile boolean approved, closed, greeted;
        boolean waitKey = true;
        private final Socket socket;
        private final OutputStream out;
        private final java.util.ArrayDeque<byte[]> queue = new java.util.ArrayDeque<byte[]>();
        private int queued;
        private boolean closing;

        Viewer(Socket socket, OutputStream out, String ip, String name) {
            this.socket = socket;
            this.out = out;
            this.ip = ip;
            this.name = name;
            Thread t = new Thread(new Runnable() {
                @Override public void run() { writeLoop(); }
            }, "reflet-write");
            t.setDaemon(true);
            t.start();
        }

        void text(String s) { put(frame(1, s.getBytes(UTF8))); }
        void pong(byte[] d) { put(frame(10, d)); }
        void audio(byte[] m) { synchronized (queue) { if (queued < 1000000) put(frame(2, m)); } }

        /** Faux si l'ordinateur n'arrive plus à suivre. */
        boolean binary(byte[] m, boolean force) {
            synchronized (queue) {
                if (!force && queued > 3000000) return false;
                put(frame(2, m));
                return true;
            }
        }

        void dropVideo() {
            synchronized (queue) {
                java.util.Iterator<byte[]> it = queue.iterator();
                while (it.hasNext()) {
                    byte[] f = it.next();
                    int head = (f[1] & 127) < 126 ? 2 : (f[1] & 127) == 126 ? 4 : 10;
                    boolean binary = (f[0] & 15) == 2;
                    if (binary && f[head] != VIDEO_CONFIG) {
                        it.remove();
                        queued -= f.length;
                    }
                }
            }
        }

        private void put(byte[] f) {
            synchronized (queue) {
                if (closed || closing) return;
                queue.add(f);
                queued += f.length;
                queue.notifyAll();
            }
        }

        void finish(String last) {
            synchronized (queue) {
                text(last);
                put(frame(8, new byte[]{3, (byte) 0xE8}));
                closing = true;
            }
        }

        private void writeLoop() {
            try {
                while (true) {
                    byte[] f;
                    synchronized (queue) {
                        while (queue.isEmpty()) {
                            if (closed || closing) return;
                            queue.wait();
                        }
                        f = queue.poll();
                        queued -= f.length;
                    }
                    out.write(f);
                    out.flush();
                }
            } catch (IOException ignored) {
                // Navigateur parti.
            } catch (InterruptedException ignored) {
                // Arrêt.
            } finally {
                close();
            }
        }

        void close() {
            synchronized (queue) {
                closed = true;
                queue.clear();
                queued = 0;
                queue.notifyAll();
            }
            closeQuietly(socket);
        }
    }

    private static byte[] frame(int op, byte[] d) {
        int n = d.length, h = n < 126 ? 2 : n < 65536 ? 4 : 10;
        byte[] f = new byte[h + n];
        f[0] = (byte) (128 | op);
        if (h == 2) f[1] = (byte) n;
        else if (h == 4) { f[1] = 126; f[2] = (byte) (n >> 8); f[3] = (byte) n; }
        else { f[1] = 127; for (int i = 0; i < 4; i++) f[6 + i] = (byte) (n >> (24 - 8 * i)); }
        System.arraycopy(d, 0, f, h, n);
        return f;
    }

    // ---------------------------------------------------------------- outils

    public static String describe(String ua) {
        if (ua == null) return "Web";
        String b = ua.contains("Edg/") ? "Edge" : ua.contains("OPR/") ? "Opera" : ua.contains("Firefox/") ? "Firefox"
                : ua.contains("Chrome/") ? "Chrome" : ua.contains("Safari/") ? "Safari" : "Web";
        String o = ua.contains("Android") ? "Android" : ua.contains("iPhone") || ua.contains("iPad") ? "iOS"
                : ua.contains("Windows") ? "Windows" : ua.contains("CrOS") ? "Chromebook"
                : ua.contains("Mac OS X") ? "macOS" : ua.contains("Linux") ? "Linux" : "";
        return o.length() == 0 ? b : b + " (" + o + ")";
    }

    private String randomHex(int bytes) {
        byte[] b = new byte[bytes];
        random.nextBytes(b);
        StringBuilder s = new StringBuilder();
        for (byte x : b) s.append(String.format(Locale.ROOT, "%02x", x & 255));
        return s.toString();
    }

    private static String json(String s) {
        StringBuilder b = new StringBuilder("\"");
        for (char c : s.toCharArray()) {
            if (c == '"' || c == '\\') b.append('\\').append(c);
            else if (c < 32) b.append(' ');
            else b.append(c);
        }
        return b.append('"').toString();
    }

    private static String base64(byte[] d) {
        String a = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/";
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < d.length; i += 3) {
            int n = (d[i] & 255) << 16 | (i + 1 < d.length ? (d[i + 1] & 255) << 8 : 0) | (i + 2 < d.length ? d[i + 2] & 255 : 0);
            s.append(a.charAt(n >> 18)).append(a.charAt(n >> 12 & 63))
                    .append(i + 1 < d.length ? a.charAt(n >> 6 & 63) : '=').append(i + 2 < d.length ? a.charAt(n & 63) : '=');
        }
        return s.toString();
    }

    private static void closeQuietly(java.io.Closeable c) {
        try { if (c != null) c.close(); } catch (IOException ignored) { }
    }
}
