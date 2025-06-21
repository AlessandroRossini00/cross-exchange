// server/core/order/LimitOrder.java
package server.core.order;

/**
 * Ordine di tipo Limit: ha anche un prezzo limite.
 */
public class LimitOrder extends Order {
    private final int price;

    public LimitOrder(String ownerUsername, OrderType type, int size, int price) {
        super(ownerUsername, type, size);
        this.price = price;
    }

    public int getPrice() {
        return price;
    }

    @Override
    public String toString() {
        return "LimitOrder{" +
               "id=" + getId() +
               ", owner='" + getOwnerUsername() + '\'' +
               ", type=" + getType() +
               ", size=" + getSize() +
               ", price=" + price +
               ", timestamp=" + getTimestamp() +
               '}';
    }
}


