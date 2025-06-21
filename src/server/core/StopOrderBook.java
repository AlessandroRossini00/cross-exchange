// server/core/StopOrderBook.java
package server.core;

import server.core.ExchangeMatching;
import server.core.Trade;
import server.core.order.StopOrder;
import server.core.order.MarketOrder;
import server.core.order.OrderType;
import server.persistence.OrderStore;
import server.persistence.UserStore;
import server.network.UdpNotifier;
import shared.JsonUtils;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.ArrayList;
import java.util.List;
import java.util.Iterator;
import java.util.Map;
import java.util.Map.Entry;
import java.util.TreeMap;
import java.util.concurrent.locks.ReentrantLock;

/**
 * StopOrderBook: storage e gestione degli StopOrder usando solo TreeMap e ArrayDeque.
 */
public class StopOrderBook {
    private final TreeMap<Integer, Deque<StopOrder>> bids = new TreeMap<>();
    private final TreeMap<Integer, Deque<StopOrder>> asks = new TreeMap<>();
    private final ReentrantLock lock = new ReentrantLock();

    private final ExchangeMatching matching;
    private final OrderStore orderStore;
    private final UserStore userStore;
    private final UdpNotifier notifier;

    public StopOrderBook(ExchangeMatching matching,
                         OrderStore orderStore,
                         UserStore userStore,
                         UdpNotifier notifier) {
        this.matching = matching;
        this.orderStore = orderStore;
        this.userStore = userStore;
        this.notifier = notifier;
    }

    /** Aggiunge uno StopOrder al book. */
    public void add(StopOrder stop) {
        lock.lock();
        try {
            TreeMap<Integer, Deque<StopOrder>> map = (stop.getType() == OrderType.BID ? bids : asks);
            Deque<StopOrder> queue = map.computeIfAbsent(stop.getStopPrice(), p -> new ArrayDeque<>());
            queue.addLast(stop);
        } finally {
            lock.unlock();
        }
    }

    /**
     * Cancella uno StopOrder tramite ID e username, scorrendo le code.
     * Ritorna true se cancellato, false altrimenti.
     */
    public boolean cancel(long orderId, String username) {
        lock.lock();
        try {
            // Cerca in bids
            for (Iterator<Entry<Integer, Deque<StopOrder>>> it = bids.entrySet().iterator(); it.hasNext(); ) {
                Entry<Integer, Deque<StopOrder>> entry = it.next();
                Deque<StopOrder> queue = entry.getValue();
                for (Iterator<StopOrder> qit = queue.iterator(); qit.hasNext(); ) {
                    StopOrder so = qit.next();
                    if (so.getId() == orderId && so.getOwnerUsername().equals(username)) {
                        qit.remove();
                        if (queue.isEmpty()) it.remove();
                        return true;
                    }
                }
            }
            // Cerca in asks
            for (Iterator<Entry<Integer, Deque<StopOrder>>> it = asks.entrySet().iterator(); it.hasNext(); ) {
                Entry<Integer, Deque<StopOrder>> entry = it.next();
                Deque<StopOrder> queue = entry.getValue();
                for (Iterator<StopOrder> qit = queue.iterator(); qit.hasNext(); ) {
                    StopOrder so = qit.next();
                    if (so.getId() == orderId && so.getOwnerUsername().equals(username)) {
                        qit.remove();
                        if (queue.isEmpty()) it.remove();
                        return true;
                    }
                }
            }
            return false;
        } finally {
            lock.unlock();
        }
    }

    /**
     * Attiva tutti gli StopOrder la cui soglia viene raggiunta o superata,
     * li converte in MarketOrder, esegue matching, persiste e notifica.
     */
    public void activate(int currentPrice) {
        List<StopOrder> toActivate = new ArrayList<>();
        lock.lock();
        try {
            // Trigger bids (stopPrice <= currentPrice)
            for (Iterator<Entry<Integer, Deque<StopOrder>>> it = bids.entrySet().iterator(); it.hasNext(); ) {
                Entry<Integer, Deque<StopOrder>> entry = it.next();
                if (entry.getKey() <= currentPrice) {
                    toActivate.addAll(entry.getValue());
                    it.remove();
                } else {
                    break;
                }
            }
            // Trigger asks (stopPrice >= currentPrice)
            for (Iterator<Entry<Integer, Deque<StopOrder>>> it = asks.entrySet().iterator(); it.hasNext(); ) {
                Entry<Integer, Deque<StopOrder>> entry = it.next();
                if (entry.getKey() >= currentPrice) {
                    toActivate.addAll(entry.getValue());
                    it.remove();
                }
                // non break perché prezzie in ordine crescente
            }
        } finally {
            lock.unlock();
        }
        // Esecuzione e notifiche fuori dal lock
        for (StopOrder so : toActivate) {
            MarketOrder mkt = new MarketOrder(so.getOwnerUsername(), so.getType(), so.getSize());
            List<Trade> trades = matching.matchMarketOrder(mkt);
            if (!trades.isEmpty()) {
                orderStore.appendExecutedOrder(trades);
            }
            sendNotification(so.getOwnerUsername(), trades);
        }
    }

    private void sendNotification(String username, List<Trade> trades) {
        Map<String, Object> payload = Map.of(
            "notification", "closedTrades",
            "trades", trades
        );
        String json = JsonUtils.toJson(payload);
        var user = userStore.getByUsername(username);
        if (user != null) notifier.notify(user, json);
    }
}