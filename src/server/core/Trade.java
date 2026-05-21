package server.core;

import java.time.Instant;

public class Trade {
    private long   orderId;
    private String type;
    private String orderType;
    private int    size;
    private int    price;
    private long   timestamp;
    private String buyerUsername;
    private String sellerUsername;

    public Trade(long orderId,
                 String type,
                 String orderType,
                 int size,
                 int price,
                 String buyerUsername,
                 String sellerUsername) {
        this.orderId        = orderId;
        this.type           = type;
        this.orderType      = orderType;
        this.size           = size;
        this.price          = price;
        this.timestamp      = Instant.now().getEpochSecond();
        this.buyerUsername  = buyerUsername;
        this.sellerUsername = sellerUsername;
    }

    public long   getOrderId()        { return orderId; }
    public String getType()           { return type; }
    public String getOrderType()      { return orderType; }
    public int    getSize()           { return size; }
    public int    getPrice()          { return price; }
    public long   getTimestamp()      { return timestamp; }
    public String getBuyerUsername()  { return buyerUsername; }
    public String getSellerUsername() { return sellerUsername; }
}


