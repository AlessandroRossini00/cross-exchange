package server.core;

import server.core.order.LimitOrder;
import server.core.order.MarketOrder;
import server.core.order.OrderType;
import server.core.Trade;

import java.util.ArrayList;
import java.util.List;

/**
 * Matching exchangeMatching: price/time priority per LimitOrder, immediate per MarketOrder.
 * Tiene traccia di lastMatchedPrice per attivare eventuali StopOrder.
 */
public class ExchangeMatching {
    private final OrderBook orderBook;
    private int lastMatchedPrice = 0;

    public ExchangeMatching(OrderBook orderBook) {
        this.orderBook = orderBook;
    }

    public int getLastMatchedPrice() {
        return lastMatchedPrice;
    }

    /*
     * 1.	Inserimento di un LimitOrder
	•	Il client manda un LimitOrder (tipo BID o ASK).
	•	Il server chiama engine.matchLimitOrder(order).
	•	L’engine prova a “far incontrare” il tuo order con i book opposti: se ad esempio è un BID, 
    estrae dal book degli ASK i prezzi più bassi fino a saturare quantità e prezzo. Per ogni match genera un oggetto Trade.
	•	Alla fine, l’engine restituisce la lista dei trades eseguiti (può essere vuota) e ha ridotto la size residua del tuo order di conseguenza.
	•	Se la lista dei trades è vuota, significa che non c’era contropartita: il tuo order residuo va in book.
	•	Se ci sono trades, hai eseguito subito parte (o tutto) dell’ordine, e l’eventuale residuo (se lo supporti) 
    può andare comunque in book oppure puoi scartarlo.
     */
    public List<Trade> matchLimitOrder(LimitOrder incoming) {
        List<Trade> trades = new ArrayList<>();
        int remainingSize = incoming.getSize();

        if (incoming.getType() == OrderType.BID) {
            // ABBINO BID contro ASK finché askPrice <= incoming.price
            while (remainingSize > 0
                && orderBook.hasAsks()
                && orderBook.bestAskPrice() <= incoming.getPrice()) {

                LimitOrder bestAsk = orderBook.pollBestAskOrder();
                if (bestAsk == null) break;

                int askSize = bestAsk.getSize();
                int tradeSize = Math.min(remainingSize, askSize);
                int execPrice = bestAsk.getPrice();

                // Creo Trade con ownerUsername di entrambi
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
                    orderBook.reinsertRemaining(bestAsk, askRemaining);
                }
            }
            if (remainingSize > 0) {
                orderBook.reinsertRemaining(incoming, remainingSize);
            }
        } else {
            // ABBINO ASK contro BID finché bidPrice >= incoming.price
            while (remainingSize > 0
                && orderBook.hasBids()
                && orderBook.bestBidPrice() >= incoming.getPrice()) {

                LimitOrder bestBid = orderBook.pollBestBidOrder();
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
                    orderBook.reinsertRemaining(bestBid, bidRemaining);
                }
            }
            if (remainingSize > 0) {
                orderBook.reinsertRemaining(incoming, remainingSize);
            }
        }

        return trades;
    }

    public List<Trade> matchMarketOrder(MarketOrder mkt) {
        List<Trade> trades = new ArrayList<>();
        int remainingSize = mkt.getSize();

        if (mkt.getType() == OrderType.BID) {
            if (!orderBook.hasAsks()) return trades;

            while (remainingSize > 0 && orderBook.hasAsks()) {
                LimitOrder bestAsk = orderBook.pollBestAskOrder();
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
                    orderBook.reinsertRemaining(bestAsk, askRemaining);
                }
            }
        } else {
            if (!orderBook.hasBids()) return trades;

            while (remainingSize > 0 && orderBook.hasBids()) {
                LimitOrder bestBid = orderBook.pollBestBidOrder();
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
                    orderBook.reinsertRemaining(bestBid, bidRemaining);
                }
            }
        }

        return trades;
    }
}