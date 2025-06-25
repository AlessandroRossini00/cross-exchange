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
 * Gestisce l'inserimento, l'attivazione e la cancellazione degli StopOrder.
 * Gli StopOrder sono mantenuti in due mappe TreeMap:
 * bids: per gli ordini di tipo BID, ordinati per stopPrice crescente
 * asks: per gli ordini di tipo ASK, ordinati per stopPrice crescente
 * Ciascun prezzo mappa una coda FIFO di StopOrder (ArrayDeque).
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

    /**
     * Inserisce uno StopOrder nella struttura dati.
     * Ogni StopOrder è accodato nel livello di prezzo corrispondente al proprio stopPrice.
     */
    public synchronized void add(StopOrder stop) {
        TreeMap<Integer, Deque<StopOrder>> map = (stop.getType() == OrderType.BID ? bids : asks);
        int price = stop.getStopPrice();
        Deque<StopOrder> queue = map.get(price);
        if (queue == null) {
            queue = new ArrayDeque<StopOrder>();
            map.put(price, queue);
        }
        queue.addLast(stop);
    }

    /**
     * Cancella uno StopOrder tramite ID e username, scorrendo le code.
     * Ritorna true se cancellato, false altrimenti.
     */
    public synchronized boolean cancel(long orderId, String username) {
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
        for (Iterator<Map.Entry<Integer, Deque<StopOrder>>> it = asks.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<Integer, Deque<StopOrder>> entry = it.next();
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
    }

    /**
     * Attiva tutti gli StopOrder la cui soglia viene raggiunta o superata,
     * li converte in MarketOrder, esegue matching, persiste e notifica.
     */
    public void activate(int currentPrice) {
        List<StopOrder> toActivate = new ArrayList<>();
        lock.lock();
        try {
            // Attiva tutti i BID con stopPrice ≤ currentPrice
            for (Iterator<Entry<Integer, Deque<StopOrder>>> it = bids.entrySet().iterator(); it.hasNext(); ) {
                Entry<Integer, Deque<StopOrder>> entry = it.next();
                if (entry.getKey() <= currentPrice) {
                    toActivate.addAll(entry.getValue());
                    it.remove();
                } else {
                    // i prezzi sono ordinati -> possiamo uscire
                    break;
                }
            }
            // Attiva tutti gli ASK con stopPrice ≥ currentPrice
            for (Iterator<Entry<Integer, Deque<StopOrder>>> it = asks.entrySet().iterator(); it.hasNext(); ) {
                Entry<Integer, Deque<StopOrder>> entry = it.next();
                if (entry.getKey() >= currentPrice) {
                    toActivate.addAll(entry.getValue());
                    it.remove();
                }
                // non si fa break perché i prezzi ASK sono in ordine crescente e potremmo trovare altri validi
            }
        } finally {
            lock.unlock();
        }
        // Converte ogni StopOrder in MarketOrder, esegue il matching e notifica i client
        for (StopOrder so : toActivate) {
            MarketOrder mkt = new MarketOrder(so.getOwnerUsername(), so.getType(), so.getSize());
            List<Trade> trades = matching.matchMarketOrder(mkt);
            if (!trades.isEmpty()) {
                orderStore.appendExecutedOrder(trades);
            }
            sendNotification(so.getOwnerUsername(), trades);
        }
    }

    /**
     * Costruisce una notifica JSON e la invia tramite UDP al client corrispondente.
     */
    private void sendNotification(String username, List<Trade> trades) {
        Map<String, Object> payload = Map.of(
            "notification", "closedTrades",
            "trades", trades
        );
        String json = JsonUtils.toJson(payload);
        var user = userStore.getByUsername(username);
        if (user != null) 
            notifier.notify(user, json);
    }
}