// server/core/OrderBook.java
package server.core;

import server.core.order.*;;

public interface OrderBook<O extends Order> {
    /** Aggiunge un ordine al book */
    void add(O order);
    /** Cancella un ordine non ancora eseguito */
    boolean cancel(long orderId, String username);
}