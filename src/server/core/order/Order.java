// server/core/order/Order.java
package server.core.order;

import java.util.concurrent.atomic.AtomicLong;

/**
 * Ordine generico: ogni ordine conosce chi lo ha creato (ownerUsername).
 * L'id e il timestamp vengono generati internamente.
 */
public abstract class Order {
    private static final AtomicLong ID_GENERATOR = new AtomicLong(1000);

    private final long id;
    private final String ownerUsername;  // nuovo campo
    private final OrderType type;
    private final int size;
    private final long timestamp;

    protected Order(String ownerUsername, OrderType type, int size) {
        this.id = ID_GENERATOR.incrementAndGet();
        this.ownerUsername = ownerUsername;
        this.type = type;
        this.size = size;
        this.timestamp = System.currentTimeMillis();
    }

    public long getId() {
        return id;
    }

    public String getOwnerUsername() {
        return ownerUsername;
    }

    public OrderType getType() {
        return type;
    }

    public int getSize() {
        return size;
    }

    public long getTimestamp() {
        return timestamp;
    }

    @Override
    public String toString() {
        return this.getClass().getSimpleName() + "{" +
               "id=" + id +
               ", owner='" + ownerUsername + '\'' +
               ", type=" + type +
               ", size=" + size +
               ", timestamp=" + timestamp +
               '}';
    }
}