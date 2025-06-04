package server.core;

import server.core.order.LimitOrder;
import server.core.order.OrderType;

import java.util.*;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Mantiene due mappe ordinate:
 * - bids: prezzi (chiavi) in ordine decrescente → Deque<LimitOrder>
 * - asks: prezzi (chiavi) in ordine crescente  → Deque<LimitOrder>
 *
 * Ogni Deque è FIFO per garantire “time priority” a parità di prezzo.
 */
public class OrderBook {
    private final NavigableMap<Integer, Deque<LimitOrder>> bids =
        new TreeMap<>(Comparator.reverseOrder());
    private final NavigableMap<Integer, Deque<LimitOrder>> asks =
        new TreeMap<>();
    private final ReentrantLock lock = new ReentrantLock();

    public OrderBook() { }

    public boolean hasAsks() {
        lock.lock();
        try {
            return !asks.isEmpty();
        } finally {
            lock.unlock();
        }
    }

    public boolean hasBids() {
        lock.lock();
        try {
            return !bids.isEmpty();
        } finally {
            lock.unlock();
        }
    }

    public Integer bestAskPrice() {
        lock.lock();
        try {
            return asks.isEmpty() ? null : asks.firstKey();
        } finally {
            lock.unlock();
        }
    }

    public Integer bestBidPrice() {
        lock.lock();
        try {
            return bids.isEmpty() ? null : bids.firstKey();
        } finally {
            lock.unlock();
        }
    }

    /**
     * Aggiunge un LimitOrder nel book:
     * lo mette in fondo alla Deque corrispondente al suo prezzo.
     */
    public void addLimitOrder(LimitOrder order) {
        lock.lock();
        try {
            Map<Integer, Deque<LimitOrder>> target =
                (order.getType() == OrderType.BID ? bids : asks);
            Deque<LimitOrder> queue =
                target.computeIfAbsent(order.getPrice(), p -> new ArrayDeque<>());
            queue.addLast(order);
        } finally {
            lock.unlock();
        }
    }

    /**
     * Preleva e rimuove il LimitOrder più vecchio al miglior livello ASK.
     */
    public LimitOrder pollBestAskOrder() {
        lock.lock();
        try {
            if (asks.isEmpty()) return null;
            int price = asks.firstKey();
            Deque<LimitOrder> queue = asks.get(price);
            LimitOrder head = queue.pollFirst();
            if (queue.isEmpty()) asks.remove(price);
            return head;
        } finally {
            lock.unlock();
        }
    }

    /**
     * Preleva e rimuove il LimitOrder più vecchio al miglior livello BID.
     */
    public LimitOrder pollBestBidOrder() {
        lock.lock();
        try {
            if (bids.isEmpty()) return null;
            int price = bids.firstKey();
            Deque<LimitOrder> queue = bids.get(price);
            LimitOrder head = queue.pollFirst();
            if (queue.isEmpty()) bids.remove(price);
            return head;
        } finally {
            lock.unlock();
        }
    }

    /**
     * Reinserisce un residuo di LimitOrder allo stesso livello di prezzo, in coda.
     */
    public void reinsertRemaining(LimitOrder original, int remainingSize) {
        LimitOrder remainder = new LimitOrder(
            original.getOwnerUsername(),
            original.getType(),
            remainingSize,
            original.getPrice()
        );
        addLimitOrder(remainder);
    }

    /**
     * Rimuove un LimitOrder non ancora evaso, se esiste e se appartiene a quel username.
     * Restituisce true se cancellato, false altrimenti.
     */
    public boolean cancelLimitOrder(long orderId, String username) {
        lock.lock();
        try {
            // Scorro tutti i livelli BID
            for (Map.Entry<Integer, Deque<LimitOrder>> entry : bids.entrySet()) {
                Deque<LimitOrder> queue = entry.getValue();
                Iterator<LimitOrder> it = queue.iterator();
                while (it.hasNext()) {
                    LimitOrder o = it.next();
                    if (o.getId() == orderId && o.getOwnerUsername().equals(username)) {
                        it.remove();
                        if (queue.isEmpty()) bids.remove(entry.getKey());
                        return true;
                    }
                }
            }
            // Stessa cosa per ASK
            for (Map.Entry<Integer, Deque<LimitOrder>> entry : asks.entrySet()) {
                Deque<LimitOrder> queue = entry.getValue();
                Iterator<LimitOrder> it = queue.iterator();
                while (it.hasNext()) {
                    LimitOrder o = it.next();
                    if (o.getId() == orderId && o.getOwnerUsername().equals(username)) {
                        it.remove();
                        if (queue.isEmpty()) asks.remove(entry.getKey());
                        return true;
                    }
                }
            }
            return false;
        } finally {
            lock.unlock();
        }
    }
}


/*
 * Quindi il consiglio è: continua a usare TreeMap<Integer,Deque<LimitOrder>> perché fa già tutto ciò che ti serve:
	•	ordinamento dei prezzi (chiavi)
	•	accesso in log n al migliore livello
	•	rimozione/aggiunta di un intero livello in log n.
 */