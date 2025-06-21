// server/network/UdpNotifier.java
package server.network;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import server.core.Trade;
import server.core.User;
import server.persistence.UserStore;
import shared.JsonUtils;

/**
 * Invia notifiche UDP unicast (best-effort) al client usando l'IP e la porta registrati in User.
 */
public class UdpNotifier {
        private final UserStore userStore;
    public UdpNotifier(UserStore userStore) {
        this.userStore = userStore;
    }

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

    public void notifyMultiple(List<Trade> trades, String orderType) {
    if (trades.isEmpty()) return;
    List<Map<String,Object>> payloadList = new ArrayList<>();
    for (Trade t : trades) {
        payloadList.add(createMapForTrade(t.getBuyOrderId(), "bid", t, orderType));
        payloadList.add(createMapForTrade(t.getSellOrderId(),"ask", t, orderType));
    }
    Map<String,Object> notif = Map.of(
        "notification", "closedTrades",
        "trades",       payloadList
    );
    String json = JsonUtils.toJson(notif);

    Set<String> seen = new HashSet<>();
    for (Trade t : trades) {
        String buyer = t.getBuyerUsername();
        if (seen.add(buyer)) {
            notify(userStore.getByUsername(buyer), json);
        }
        String seller = t.getSellerUsername();
        if (seen.add(seller)) {
            notify(userStore.getByUsername(seller), json);
        }
    }
}

private Map<String,Object> createMapForTrade(long orderId, String type, Trade t, String orderType) {
    return Map.of(
        "orderId",   orderId,
        "type",      type,
        "orderType", orderType,
        "size",      t.getSize(),
        "price",     t.getPrice(),
        "timestamp", t.getTimestamp()
    );
}
}