// server/core/ExchangeMatching.java
package server.core;

import server.core.order.LimitOrder;
import server.core.order.MarketOrder;
import server.core.order.OrderType;
import server.core.Trade;

import java.util.ArrayList;
import java.util.List;

/**
 * Gestisce la logica di matching tra ordini,
 * sia LimitOrder che MarketOrder.
 * Applica la politica di matching "price/time priority".
 * Tiene traccia anche dell'ultimo prezzo eseguito (lastMatchedPrice),
 * utile per attivare StopOrder.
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
     * Gestisce l'arrivo di un LimitOrder, cercando di eseguirlo
     * contro gli ordini già presenti nel book opposto.
     * BID: compra contro ASK
     * ASK: vende contro BID
     */
    public List<Trade> matchLimitOrder(LimitOrder incoming) {
        List<Trade> trades = new ArrayList<>();
        int remainingSize = incoming.getSize();

        if (incoming.getType() == OrderType.BID) {
            // Matching di un BID contro ASK già presenti
            while (remainingSize > 0
                && limitBook.hasAsks()
                && limitBook.bestAskPrice() <= incoming.getPrice()) {

                LimitOrder bestAsk = limitBook.extractBestAsk();
                if (bestAsk == null) break;

                int askSize = bestAsk.getSize();
                int tradeSize = Math.min(remainingSize, askSize);
                int execPrice = bestAsk.getPrice();

                // Creo il trade tra i due ordini
                Trade t = new Trade(
                    incoming.getId(), bestAsk.getId(),
                    incoming.getOwnerUsername(), bestAsk.getOwnerUsername(),
                    execPrice, tradeSize
                );
                trades.add(t);
                lastMatchedPrice = execPrice;

                // Calcolo quanto manca da eseguire
                remainingSize -= tradeSize;

                // Se l'ASK era solo parzialmente eseguito, lo reinserisco nel book
                int askRemaining = askSize - tradeSize;
                if (askRemaining > 0) {
                    limitBook.reinsertRemaining(bestAsk, askRemaining);
                }
            }

            // Se il BID non è stato completamente eseguito, lo reinserisco
            if (remainingSize > 0) {
                limitBook.reinsertRemaining(incoming, remainingSize);
            }

        } else {
            // Matching di un ASK contro BID già presenti
            while (remainingSize > 0
                && limitBook.hasBids()
                && limitBook.bestBidPrice() >= incoming.getPrice()) {

                LimitOrder bestBid = limitBook.extractBestBid();
                if (bestBid == null) break;

                int bidSize = bestBid.getSize();
                int tradeSize = Math.min(remainingSize, bidSize);
                int execPrice = bestBid.getPrice();

                Trade t = new Trade(
                    bestBid.getId(), incoming.getId(),
                    bestBid.getOwnerUsername(), incoming.getOwnerUsername(),
                    execPrice, tradeSize
                );
                trades.add(t);
                lastMatchedPrice = execPrice;

                remainingSize -= tradeSize;

                // Reinserimento eventuale BID parzialmente eseguito
                int bidRemaining = bidSize - tradeSize;
                if (bidRemaining > 0) {
                    limitBook.reinsertRemaining(bestBid, bidRemaining);
                }
            }

            // Reinserisco l'ASK se non completamente eseguito
            if (remainingSize > 0) {
                limitBook.reinsertRemaining(incoming, remainingSize);
            }
        }

        return trades;
    }

    /**
     * Esegue un MarketOrder contro il book opposto:
     * viene eseguito al miglior prezzo disponibile.
     * può eseguire su più livelli fino a completare la quantità richiesta.
     */
    public List<Trade> matchMarketOrder(MarketOrder mkt) {
        List<Trade> trades = new ArrayList<>();
        int remainingSize = mkt.getSize();

        if (mkt.getType() == OrderType.BID) {
            // Market BID contro ASK disponibili
            if (!limitBook.hasAsks()) return trades;

            while (remainingSize > 0 && limitBook.hasAsks()) {
                LimitOrder bestAsk = limitBook.extractBestAsk();
                if (bestAsk == null) break;

                int askSize = bestAsk.getSize();
                int tradeSize = Math.min(remainingSize, askSize);
                int execPrice = bestAsk.getPrice();

                Trade t = new Trade(
                    mkt.getId(), bestAsk.getId(),
                    mkt.getOwnerUsername(), bestAsk.getOwnerUsername(),
                    execPrice, tradeSize
                );
                trades.add(t);
                lastMatchedPrice = execPrice;

                remainingSize -= tradeSize;

                // Se l'ASK non era completamente consumato, viene reinserito
                int askRemaining = askSize - tradeSize;
                if (askRemaining > 0) {
                    limitBook.reinsertRemaining(bestAsk, askRemaining);
                }
            }

        } else {
            // Market ASK contro BID disponibili
            if (!limitBook.hasBids()) return trades;

            while (remainingSize > 0 && limitBook.hasBids()) {
                LimitOrder bestBid = limitBook.extractBestBid();
                if (bestBid == null) break;

                int bidSize = bestBid.getSize();
                int tradeSize = Math.min(remainingSize, bidSize);
                int execPrice = bestBid.getPrice();

                Trade t = new Trade(
                    bestBid.getId(), mkt.getId(),
                    bestBid.getOwnerUsername(), mkt.getOwnerUsername(),
                    execPrice, tradeSize
                );
                trades.add(t);
                lastMatchedPrice = execPrice;

                remainingSize -= tradeSize;

                // Se il BID ha ancora quantità, la reinserisco
                int bidRemaining = bidSize - tradeSize;
                if (bidRemaining > 0) {
                    limitBook.reinsertRemaining(bestBid, bidRemaining);
                }
            }
        }

        return trades;
    }
}