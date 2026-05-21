package server.core.order;

/** Ordine Market: eseguito immediatamente contro il miglior livello opposto. */
public class MarketOrder extends Order {
    private final String orderType;

    public MarketOrder(String ownerUsername, OrderType type, int size, String orderType) {
        super(ownerUsername, type, size);
        this.orderType = orderType;
    }

    public String getOrderType() {
        return orderType;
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


