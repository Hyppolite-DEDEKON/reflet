import app.reflet.partage.core.LocalServer;
import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Fait tourner le serveur du téléphone sur un ordinateur, avec une vidéo H.264 en boucle. Commandes sur l'entrée standard. */
public class ServerHarness {
    static volatile boolean moving = true;
    static LocalServer srv;
    static volatile LocalServer.Viewer req;
    public static void main(String[] a) throws Exception {
        final Path assets = Paths.get(a[0]);
        final List<byte[]> f1 = split(Files.readAllBytes(Paths.get(a[1]))), f2 = split(Files.readAllBytes(Paths.get(a[2])));
        final List<List<byte[]>> src = new ArrayList<>(Arrays.asList(f1));
        srv = new LocalServer("Galaxy A54", p -> { if (!p.matches("/(viewer\\.(html|js)|fonts/sg\\d00\\.woff2)")) return null; return Files.readAllBytes(assets.resolve(p.substring(1))); },
            new LocalServer.Listener() {
                public void onRequest(LocalServer.Viewer v) { req = v; System.out.println("REQ " + v.number + " " + v.name); }
                public void onRequestGone(LocalServer.Viewer v) { System.out.println("GONE"); }
                public void onViewersChanged() { int n = 0; for (LocalServer.Viewer v : srv.viewers()) if (v.listening) n++; System.out.println("VIEWERS " + srv.viewers().size() + " SON " + n); }
                public void onSlowNetwork() { System.out.println("SLOW"); }
                public void onNeedKeyFrame() { System.out.println("KEY"); }
            });
        System.out.println("PORT " + srv.start("127.0.0.1", Integer.parseInt(a[3])));
        Thread t = new Thread(() -> {
            try {
                int i = 0; long t0 = System.nanoTime(); List<byte[]> cur = null; double ph = 0;
                while (true) {
                    if (src.get(0) != cur) { cur = src.get(0); i = 0; byte[] c = config(cur.get(0)); srv.media(0, 0, c, 0, c.length); }
                    long pts = (System.nanoTime() - t0) / 1000;
                    if (moving) { byte[] f = cur.get(i++ % cur.size()); srv.media(isKey(f) ? 1 : 2, pts, f, 0, f.length); }
                    byte[] pcm = new byte[960 * 4];
                    for (int s = 0; s < 960; s++) { short v = (short) (3000 * Math.sin(ph += 0.0576)); for (int c = 0; c < 2; c++) { pcm[s*4+c*2] = (byte) v; pcm[s*4+c*2+1] = (byte) (v >> 8); } }
                    srv.media(3, pts, pcm, 0, pcm.length);
                    Thread.sleep(32);
                }
            } catch (Exception e) { e.printStackTrace(); }
        });
        t.setDaemon(true); t.start();
        BufferedReader in = new BufferedReader(new InputStreamReader(System.in)); String l;
        while ((l = in.readLine()) != null) switch (l) {
            case "ok": srv.approve(req); break;
            case "no": srv.refuse(req); break;
            case "pause": srv.setState(true, false, true); break;
            case "hide": srv.setState(false, true, true); break;
            case "live": srv.setState(false, false, true); break;
            case "still": moving = false; break;
            case "move": moving = true; break;
            case "rotate": src.set(0, f2); break;
            case "mute": srv.setState(false, false, false); break;
            case "stop": srv.stop(); break;
            case "suspend": srv.setState(false, false, false, true); break;
            case "back": src.set(0, src.get(0) == f1 ? f2 : f1); srv.setState(false, false, true); break;
            case "lock": srv.stop(true); break;
            default: System.exit(0);
        }
    }
    static List<byte[]> split(byte[] d) {
        List<byte[]> r = new ArrayList<>(); int s = 0;
        for (int i = 4; i + 5 < d.length; i++) if (d[i]==0&&d[i+1]==0&&d[i+2]==0&&d[i+3]==1&&(d[i+4]&31)==9) { r.add(Arrays.copyOfRange(d, s, i)); s = i; }
        r.add(Arrays.copyOfRange(d, s, d.length)); return r;
    }
    static boolean isKey(byte[] d) { for (int i = 0; i + 3 < d.length && i < 4000; i++) if (d[i]==0&&d[i+1]==0&&d[i+2]==1&&(d[i+3]&31)==7) return true; return false; }
    static byte[] config(byte[] d) { for (int i = 0; i + 3 < d.length; i++) if (d[i]==0&&d[i+1]==0&&d[i+2]==1&&((d[i+3]&31)==5||(d[i+3]&31)==6)) return Arrays.copyOf(d, i); return d; }
}
