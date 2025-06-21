// server/core/LimitOrderBook.java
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
public class LimitOrderBook implements OrderBook<LimitOrder> {
    private final TreeMap<Integer, Deque<LimitOrder>> bids = new TreeMap<>(Collections.reverseOrder());
    private final TreeMap<Integer, Deque<LimitOrder>> asks = new TreeMap<>();
    private final ReentrantLock lock = new ReentrantLock();

    public LimitOrderBook() { }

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

    @Override
    public void add(LimitOrder order) {
        lock.lock();
        try {
            Map<Integer, Deque<LimitOrder>> target =
                (order.getType() == OrderType.BID ? bids : asks);
            Deque<LimitOrder> queue = target.computeIfAbsent(order.getPrice(), p -> new ArrayDeque<>());
            queue.addLast(order);
        } finally {
            lock.unlock();
        }
    }

    /**
     * Preleva e rimuove il LimitOrder più vecchio al miglior livello ASK.
     */
    public LimitOrder extractBestAsk() {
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
    public LimitOrder extractBestBid() {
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
        add(remainder);
    }

    @Override
    public boolean cancel(long orderId, String username) {
        lock.lock();
        try {
            // Scorro bids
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
            // Scorro asks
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
        } finally {
            lock.unlock();
        }
    }
}
