package server.network;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;

import server.core.User;

/**
 * Invia notifiche UDP unicast (best-effort) al client usando l'IP e la porta registrati in User.
 */
public class UdpNotifier {
    public UdpNotifier() { }

    /**
     * Invia la stringa JSON msg al client u (che contiene IP e porta).
     */
    public void notify(User u, String msg) {
        if (u.getUdpAddress() == null) return;
        try {
            byte[] buf = msg.getBytes("UTF-8");
            InetAddress addr = InetAddress.getByName(u.getUdpAddress());
            DatagramPacket packet = new DatagramPacket(buf, buf.length, addr, u.getUdpPort());
            try (DatagramSocket ds = new DatagramSocket()) {
                ds.send(packet);
            }
        } catch (IOException e) {
            System.err.println("UdpNotifier error sending to " + u.getUsername() + ": " + e.getMessage());
        }
    }
}