package app.reflet.partage;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.SocketException;
import java.util.Collections;

/** Trouve l'adresse du téléphone sur le Wi-Fi, son point d'accès ou un câble. */
final class LocalNet {
    private static final String[] GOOD = {"wlan", "swlan", "ap", "softap", "rndis", "usb", "ncm", "eth", "bt-pan"};

    static String address() {
        String best = null;
        int rank = GOOD.length;
        try {
            for (NetworkInterface n : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!n.isUp() || n.isLoopback()) continue;
                // Tout le reste (données mobiles, VPN) est ignoré.
                int r = -1;
                for (int i = 0; i < GOOD.length; i++) if (n.getName().startsWith(GOOD[i])) { r = i; break; }
                if (r < 0 || r >= rank) continue;
                for (InetAddress a : Collections.list(n.getInetAddresses())) {
                    if (a instanceof Inet4Address && a.isSiteLocalAddress()) {
                        best = a.getHostAddress();
                        rank = r;
                        break;
                    }
                }
            }
        } catch (SocketException e) {
            return null;
        }
        return best;
    }

    private LocalNet() { }
}
