// server/core/ExchangeMatching.java
package server.core;

import server.core.order.LimitOrder;
import server.core.order.MarketOrder;
import server.core.order.OrderType;
import server.core.Trade;

import java.util.ArrayList;
import java.util.List;

/**
 * ExchangeMatching: gestisce il matching per LimitOrder e MarketOrder,
 * seguendo price/time priority
 * e mantiene lastMatchedPrice per attivare gli stop-order.
 */
public class ExchangeMatching {
    private final LimitOrderBook limitBook;
    private int lastMatchedPrice = 0;

    public ExchangeMatching(LimitOrderBook limitBook) {
        this.limitBook = limitBook;
    }

    public int getLastMatchedPrice() {
        return lastMatchedPrice;
    }

    /**
     * Prova a matchare un LimitOrder contro il book opposto.
     */
    public List<Trade> matchLimitOrder(LimitOrder incoming) {
        List<Trade> trades = new ArrayList<>();
        int remainingSize = incoming.getSize();

        if (incoming.getType() == OrderType.BID) {
            while (remainingSize > 0
                && limitBook.hasAsks()
                && limitBook.bestAskPrice() <= incoming.getPrice()) {

                LimitOrder bestAsk = limitBook.extractBestAsk();
                if (bestAsk == null) break;

                int askSize = bestAsk.getSize();
                int tradeSize = Math.min(remainingSize, askSize);
                int execPrice = bestAsk.getPrice();

                Trade t = new Trade(
                    incoming.getId(),
                    bestAsk.getId(),
                    incoming.getOwnerUsername(),
                    bestAsk.getOwnerUsername(),
                    execPrice,
                    tradeSize
                );
                trades.add(t);
                lastMatchedPrice = execPrice;

                remainingSize -= tradeSize;
                int askRemaining = askSize - tradeSize;
                if (askRemaining > 0) {
                    limitBook.reinsertRemaining(bestAsk, askRemaining);
                }
            }
            if (remainingSize > 0) {
                limitBook.reinsertRemaining(incoming, remainingSize);
            }
        } else {
            while (remainingSize > 0
                && limitBook.hasBids()
                && limitBook.bestBidPrice() >= incoming.getPrice()) {

                LimitOrder bestBid = limitBook.extractBestBid();
                if (bestBid == null) break;

                int bidSize = bestBid.getSize();
                int tradeSize = Math.min(remainingSize, bidSize);
                int execPrice = bestBid.getPrice();

                Trade t = new Trade(
                    bestBid.getId(),
                    incoming.getId(),
                    bestBid.getOwnerUsername(),
                    incoming.getOwnerUsername(),
                    execPrice,
                    tradeSize
                );
                trades.add(t);
                lastMatchedPrice = execPrice;

                remainingSize -= tradeSize;
                int bidRemaining = bidSize - tradeSize;
                if (bidRemaining > 0) {
                    limitBook.reinsertRemaining(bestBid, bidRemaining);
                }
            }
            if (remainingSize > 0) {
                limitBook.reinsertRemaining(incoming, remainingSize);
            }
        }
        return trades;
    }

    /**
     * Esegue un MarketOrder contro il book opposto immediatamente.
     */
    public List<Trade> matchMarketOrder(MarketOrder mkt) {
        List<Trade> trades = new ArrayList<>();
        int remainingSize = mkt.getSize();

        if (mkt.getType() == OrderType.BID) {
            if (!limitBook.hasAsks()) return trades;

            while (remainingSize > 0 && limitBook.hasAsks()) {
                LimitOrder bestAsk = limitBook.extractBestAsk();
                if (bestAsk == null) break;

                int askSize = bestAsk.getSize();
                int tradeSize = Math.min(remainingSize, askSize);
                int execPrice = bestAsk.getPrice();

                Trade t = new Trade(
                    mkt.getId(),
                    bestAsk.getId(),
                    mkt.getOwnerUsername(),
                    bestAsk.getOwnerUsername(),
                    execPrice,
                    tradeSize
                );
                trades.add(t);
                lastMatchedPrice = execPrice;

                remainingSize -= tradeSize;
                int askRemaining = askSize - tradeSize;
                if (askRemaining > 0) {
                    limitBook.reinsertRemaining(bestAsk, askRemaining);
                }
            }
        } else {
            if (!limitBook.hasBids()) return trades;

            while (remainingSize > 0 && limitBook.hasBids()) {
                LimitOrder bestBid = limitBook.extractBestBid();
                if (bestBid == null) break;

                int bidSize = bestBid.getSize();
                int tradeSize = Math.min(remainingSize, bidSize);
                int execPrice = bestBid.getPrice();

                Trade t = new Trade(
                    bestBid.getId(),
                    mkt.getId(),
                    bestBid.getOwnerUsername(),
                    mkt.getOwnerUsername(),
                    execPrice,
                    tradeSize
                );
                trades.add(t);
                lastMatchedPrice = execPrice;

                remainingSize -= tradeSize;
                int bidRemaining = bidSize - tradeSize;
                if (bidRemaining > 0) {
                    limitBook.reinsertRemaining(bestBid, bidRemaining);
                }
            }
        }
        return trades;
    }
}