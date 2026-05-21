package server.core;

import server.core.order.LimitOrder;
import server.core.order.MarketOrder;
import server.core.order.OrderType;
import server.network.UdpNotifier;
import server.persistence.OrderStore;

import java.util.ArrayList;
import java.util.List;

/**
 * ExchangeMatching gestisce la logica di matching di ordini Limit e Market,
 * si occupa di evitare self-trade, registra i trade eseguiti su OrderStore
 * e invia notifiche UDP agli utenti coinvolti.
 */
public class ExchangeMatching {
    private final LimitOrderBook limitBook;
    private final UdpNotifier    udpNotifier;
    private final OrderStore     orderStore;
    private int lastMatchedPrice = 0;

    public ExchangeMatching(LimitOrderBook limitBook, OrderStore orderStore, UdpNotifier udpNotifier) {
        this.limitBook = limitBook;
        this.udpNotifier  = udpNotifier;
        this.orderStore = orderStore;
    }

    /** Restituisce il prezzo dell'ultimo trade eseguito */
    public int getLastMatchedPrice() { 
        return lastMatchedPrice; 
    }

    /**
     * Esegue il matching di un LimitOrder.
     * Applica la politica price/time priority, evita self-trade,
     * reinserisce residui e notifica i trade eseguiti.
    */
    public List<Trade> matchLimitOrder(LimitOrder incoming) {
        List<Trade> trades = new ArrayList<>();
        int remaining = incoming.getSize();

        // Matching BID vs ASK
        if (incoming.getType() == OrderType.BID) {
            while (remaining > 0
                && limitBook.hasAsks()
                && limitBook.bestAskPrice() <= incoming.getPrice()) {

                LimitOrder ask = limitBook.extractBestAsk();
                // evita self‐trade
                if (ask.getOwnerUsername().equals(incoming.getOwnerUsername())) {
                    // reinserisci e interrompi il loop
                    limitBook.reinsertRemaining(ask, ask.getSize());
                    break;
                }
                int execSize  = Math.min(remaining, ask.getSize());
                int execPrice = ask.getPrice();
                String buyer = incoming.getOwnerUsername();
                String seller = ask.getOwnerUsername();

                // BID
                trades.add(new Trade(
                    incoming.getId(),
                    "bid",
                    "limit",
                    execSize,
                    execPrice,
                    buyer,
                    seller
                ));
                // SELL
                trades.add(new Trade(
                    ask.getId(),
                    "ask",
                    "limit",
                    execSize,
                    execPrice,
                    buyer,
                    seller
                ));

                lastMatchedPrice = execPrice;
                remaining -= execSize;

                // Reinserisce il residuo di ask, se presente
                int remAsk = ask.getSize() - execSize;
                if (remAsk > 0) limitBook.reinsertRemaining(ask, remAsk);
            }
            if (remaining > 0) limitBook.reinsertRemaining(incoming, remaining);

        } else {
            // Matching ASK vs BID
            while (remaining > 0
                && limitBook.hasBids()
                && limitBook.bestBidPrice() >= incoming.getPrice()) {

                LimitOrder bid = limitBook.extractBestBid();
  
                if (bid.getOwnerUsername().equals(incoming.getOwnerUsername())) {
                    limitBook.reinsertRemaining(bid, bid.getSize());
                    break;
                }
                int execSize  = Math.min(remaining, bid.getSize());
                int execPrice = bid.getPrice();
                String buyer = bid.getOwnerUsername();
                String seller = incoming.getOwnerUsername();

                trades.add(new Trade(
                    bid.getId(),
                    "bid",
                    "limit",
                    execSize,
                    execPrice,
                    buyer,
                    seller
                ));

                trades.add(new Trade(
                    incoming.getId(),
                    "ask",
                    "limit",
                    execSize,
                    execPrice,
                    buyer,
                    seller
                ));

                lastMatchedPrice = execPrice;
                remaining       -= execSize;

                int remBid = bid.getSize() - execSize;
                if (remBid > 0) limitBook.reinsertRemaining(bid, remBid);
            }
            if (remaining > 0) limitBook.reinsertRemaining(incoming, remaining);
        }

        // Se ci sono trade, li salva e notifica
        if (!trades.isEmpty()) {
            orderStore.appendExecutedOrder(trades);
            udpNotifier.notifyMultiple(trades);
        }

        return trades;
    }

    /**
     * Esegue il matching di un MarketOrder.
     * Simile a limit, ma ignora il prezzo e usa l'orderType dinamico.
     * Evita self-trade e reinserisce residui.
    */
    public List<Trade> matchMarketOrder(MarketOrder mkt) {
        List<Trade> trades = new ArrayList<>();
        int remaining = mkt.getSize();

        if (mkt.getType() == OrderType.BID) {
            // BID vs ASK
            while (remaining > 0 && limitBook.hasAsks()) {
                LimitOrder ask = limitBook.extractBestAsk();
 
                if (ask.getOwnerUsername().equals(mkt.getOwnerUsername())) {
                    limitBook.reinsertRemaining(ask, ask.getSize());
                    break;
                }
                int execSize  = Math.min(remaining, ask.getSize());
                int execPrice = ask.getPrice();
                String buyer = mkt.getOwnerUsername();
                String seller = ask.getOwnerUsername();

                trades.add(new Trade(
                    mkt.getId(),
                    "bid",
                    mkt.getOrderType(),
                    execSize,
                    execPrice,
                    buyer,
                    seller
                ));

                trades.add(new Trade(
                    ask.getId(),
                    "ask",
                    "limit",
                    execSize,
                    execPrice,
                    buyer,
                    seller
                ));

                lastMatchedPrice = execPrice;
                remaining       -= execSize;

                int remAsk = ask.getSize() - execSize;
                if (remAsk > 0) limitBook.reinsertRemaining(ask, remAsk);
            }
        } else {
            // ASK vs BID
            while (remaining > 0 && limitBook.hasBids()) {
                LimitOrder bid = limitBook.extractBestBid();

                if (bid.getOwnerUsername().equals(mkt.getOwnerUsername())) {
                    limitBook.reinsertRemaining(bid, bid.getSize());
                    break;
                }
                int execSize  = Math.min(remaining, bid.getSize());
                int execPrice = bid.getPrice();
                String buyer = bid.getOwnerUsername();
                String seller = mkt.getOwnerUsername();

                trades.add(new Trade(
                    bid.getId(),
                    "bid",
                    "limit",
                    execSize,
                    execPrice,
                    buyer,
                    seller
                ));
                trades.add(new Trade(
                    mkt.getId(),
                    "ask",
                    mkt.getOrderType(),
                    execSize,
                    execPrice,
                    buyer,
                    seller
                ));

                lastMatchedPrice = execPrice;
                remaining       -= execSize;

                int remBid = bid.getSize() - execSize;
                if (remBid > 0) limitBook.reinsertRemaining(bid, remBid);
            }
        }

        if (!trades.isEmpty()) {
            orderStore.appendExecutedOrder(trades);
            udpNotifier.notifyMultiple(trades);
        }

        return trades;
    }
}