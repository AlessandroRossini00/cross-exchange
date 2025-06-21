// server/core/order/MarketOrder.java
package server.core.order;

/**
 * Ordine Market: eseguito immediatamente contro il miglior livello opposto.
 */
public class MarketOrder extends Order {
    public MarketOrder(String ownerUsername, OrderType type, int size) {
        super(ownerUsername, type, size);
    }

    @Override
    public String toString() {
        return "MarketOrder{" +
               "id=" + getId() +
               ", owner='" + getOwnerUsername() + '\'' +
               ", type=" + getType() +
               ", size=" + getSize() +
               ", timestamp=" + getTimestamp() +
               '}';
    }
}


