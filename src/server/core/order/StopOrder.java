// server/core/order/StopOrder.java
package server.core.order;

/**
 * Ordine Stop: rimane inattivo finché il prezzo di mercato non raggiunge stopPrice.
 */
public class StopOrder extends Order {
    private final int stopPrice;

    public StopOrder(String ownerUsername, OrderType type, int size, int stopPrice) {
        super(ownerUsername, type, size);
        this.stopPrice = stopPrice;
    }

    public int getStopPrice() {
        return stopPrice;
    }

    @Override
    public String toString() {
        return "StopOrder{" +
               "id=" + getId() +
               ", owner='" + getOwnerUsername() + '\'' +
               ", type=" + getType() +
               ", size=" + getSize() +
               ", stopPrice=" + stopPrice +
               ", timestamp=" + getTimestamp() +
               '}';
    }
}


