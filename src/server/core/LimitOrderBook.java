// server/core/LimitOrderBook.java
package server.core;

import server.core.order.LimitOrder;
import server.core.order.OrderType;

import java.util.*;

/**
 * Mantiene due mappe ordinate:
 * bids: offerte di acquisto (prezzi decrescenti), ogni prezzo ha una coda FIFO di ordini
 * asks: offerte di vendita (prezzi crescenti), ogni prezzo ha una coda FIFO di ordini
 */
public class LimitOrderBook implements OrderBook<LimitOrder> {

    // Offerte di acquisto: prezzo decrescente (priorità ai prezzi più alti)
    private final TreeMap<Integer, Deque<LimitOrder>> bids = new TreeMap<>(Collections.reverseOrder());

    // Offerte di vendita: prezzo crescente (priorità ai prezzi più bassi)
    private final TreeMap<Integer, Deque<LimitOrder>> asks = new TreeMap<>();

    public LimitOrderBook() { }

    /**
     * Ritorna true se ci sono ordini di vendita attivi.
     */
    public synchronized boolean hasAsks() {
        return !asks.isEmpty();
    }

    /**
     * Ritorna true se ci sono ordini di acquisto attivi.
     */
    public synchronized boolean hasBids() {
        return !bids.isEmpty();
    }

    /**
     * Ritorna il miglior prezzo ASK (più basso), oppure null se vuoto.
     */
    public synchronized Integer bestAskPrice() {
        return asks.isEmpty() ? null : asks.firstKey();
    }

    /**
     * Ritorna il miglior prezzo BID (più alto), oppure null se vuoto.
     */
    public synchronized Integer bestBidPrice() {
        return bids.isEmpty() ? null : bids.firstKey();
    }

    /**
     * Inserisce un nuovo LimitOrder nel book, in coda FIFO per quel livello di prezzo.
     */
    @Override
    public synchronized void add(LimitOrder order) {
        Map<Integer, Deque<LimitOrder>> target =
            (order.getType() == OrderType.BID ? bids : asks);

        int price = order.getPrice();

        // Se la chiave non è presente, creo una nuova coda
        if (!target.containsKey(price)) {
            target.put(price, new ArrayDeque<LimitOrder>());
        }

        Deque<LimitOrder> queue = target.get(price);
        queue.addLast(order);
    }

    /**
     * Estrae e rimuove l'ordine ASK più vecchio al miglior prezzo.
     * Se la coda a quel prezzo è vuota, rimuove la voce dalla mappa.
     */
    public synchronized LimitOrder extractBestAsk() {
        if (asks.isEmpty()) return null;
        int price = asks.firstKey();
        Deque<LimitOrder> queue = asks.get(price);
        LimitOrder head = queue.pollFirst();
        if (queue.isEmpty()) asks.remove(price);
        return head;
    }

    /**
     * Estrae e rimuove l'ordine BID più vecchio al miglior prezzo.
     * Se la coda a quel prezzo è vuota, rimuove la voce dalla mappa.
     */
    public synchronized LimitOrder extractBestBid() {
        if (bids.isEmpty()) return null;
        int price = bids.firstKey();
        Deque<LimitOrder> queue = bids.get(price);
        LimitOrder head = queue.pollFirst();
        if (queue.isEmpty()) bids.remove(price);
        return head;
    }

    /**
     * In caso di esecuzione parziale di un ordine, reinserisce il residuo come nuovo ordine.
     * Il residuo viene posto in coda allo stesso livello di prezzo.
     */
    public synchronized void reinsertRemaining(LimitOrder original, int remainingSize) {
        LimitOrder remainder = new LimitOrder(
            original.getOwnerUsername(),
            original.getType(),
            remainingSize,
            original.getPrice()
        );
        add(remainder);
    }

    /**
     * Cancella un ordine specifico dato il suo ID e l'username del proprietario.
     * Cerca prima nei BID e poi negli ASK. Se trovato, lo rimuove.
     * 
     * @return true se l'ordine è stato trovato e cancellato, false altrimenti.
     */
    @Override
    public synchronized boolean cancel(long orderId, String username) {
        // Cerca nei BID
        for (Iterator<Map.Entry<Integer, Deque<LimitOrder>>> it = bids.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<Integer, Deque<LimitOrder>> entry = it.next();
            Deque<LimitOrder> queue = entry.getValue();
            Iterator<LimitOrder> qit = queue.iterator();
            while (qit.hasNext()) {
                LimitOrder o = qit.next();
                if (o.getId() == orderId && o.getOwnerUsername().equals(username)) {
                    qit.remove();
                    if (queue.isEmpty()) it.remove();
                    return true;
                }
            }
        }

        // Cerca negli ASK
        for (Iterator<Map.Entry<Integer, Deque<LimitOrder>>> it = asks.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<Integer, Deque<LimitOrder>> entry = it.next();
            Deque<LimitOrder> queue = entry.getValue();
            Iterator<LimitOrder> qit = queue.iterator();
            while (qit.hasNext()) {
                LimitOrder o = qit.next();
                if (o.getId() == orderId && o.getOwnerUsername().equals(username)) {
                    qit.remove();
                    if (queue.isEmpty()) it.remove();
                    return true;
                }
            }
        }

        return false;
    }
}