// server/core/Trade.java
package server.core;

/**
 * Rappresenta un match avvenuto tra due ordini.
 * Contiene buyerUsername e sellerUsername per le notifiche e lo storico.
 */
public class Trade {
    private final long buyOrderId;
    private final long sellOrderId;
    private final String buyerUsername;
    private final String sellerUsername;
    private final int price;
    private final int size;
    private final long timestamp;

    public Trade(long buyOrderId,
                 long sellOrderId,
                 String buyerUsername,
                 String sellerUsername,
                 int price,
                 int size) {
        this.buyOrderId = buyOrderId;
        this.sellOrderId = sellOrderId;
        this.buyerUsername = buyerUsername;
        this.sellerUsername = sellerUsername;
        this.price = price;
        this.size = size;
        this.timestamp = System.currentTimeMillis();
    }

    public long getBuyOrderId() {
        return buyOrderId;
    }

    public long getSellOrderId() {
        return sellOrderId;
    }

    public String getBuyerUsername() {
        return buyerUsername;
    }

    public String getSellerUsername() {
        return sellerUsername;
    }

    public int getPrice() {
        return price;
    }

    public int getSize() {
        return size;
    }

    public long getTimestamp() {
        return timestamp;
    }

    @Override
    public String toString() {
        return "Trade{" +
               "buyOrderId=" + buyOrderId +
               ", sellOrderId=" + sellOrderId +
               ", buyer='" + buyerUsername + '\'' +
               ", seller='" + sellerUsername + '\'' +
               ", price=" + price +
               ", size=" + size +
               ", timestamp=" + timestamp +
               '}';
    }
}
