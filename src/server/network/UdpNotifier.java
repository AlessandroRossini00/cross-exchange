package server.network;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.util.List;
import java.util.Map;

import server.core.Trade;
import server.core.User;
import server.persistence.UserStore;
import shared.JsonUtils;

/**
 * Invia notifiche asincrone via UDP ai client
 * utilizzando indirizzo e porta registrati nella sessione utente.
 */
public class UdpNotifier {
    private final UserStore userStore;
    public UdpNotifier(UserStore userStore) {
        this.userStore = userStore;
    }

    /** Invia un messaggio JSON a un singolo utente tramite UDP. */
    public void notify(User u, String msg) {
        if (u == null || u.getUdpAddress() == null) return;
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

    /** Invia una notifica aggregata a tutti gli utenti coinvolti nei Trade. */
    public void notifyMultiple(List<Trade> trades) {
        if (trades.isEmpty()) return;
        String notification = "closedTrade";
        for (Trade t : trades) {
            Map<String,Object> data = Map.of(
                "orderId",   t.getOrderId(),
                "type",      t.getType(),
                "orderType", t.getOrderType(),
                "size",      t.getSize(),
                "price",     t.getPrice(),
                "timestamp", t.getTimestamp()
            );
            Map<String,Object> payload = Map.of(
                "notification", notification,
                "trade",        data
            );
            String json = JsonUtils.toJson(payload);

            // invio a buyer
            notify(userStore.getByUsername(t.getBuyerUsername()), json);
            // invio a seller solo se differente
            if (!t.getBuyerUsername().equals(t.getSellerUsername())) {
                notify(userStore.getByUsername(t.getSellerUsername()), json);
            }
        }
    }
}