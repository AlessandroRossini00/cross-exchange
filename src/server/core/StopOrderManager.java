package server.core;

import server.core.order.StopOrder;
import server.core.order.MarketOrder;
import server.core.Trade;
import server.core.order.OrderType;

import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Incapsula l’insieme di StopOrder pendenti e la loro logica di "scatto" a raggiungimento di prezzo.
 */
public class StopOrderManager {
    // Usiamo CopyOnWriteArrayList perché le aggiunte/rimozioni saranno relativamente infrequenti
    // rispetto alle letture durante l’attivazione a ogni trade.
    private final List<StopOrder> bidStops = new CopyOnWriteArrayList<>();
    private final List<StopOrder> askStops = new CopyOnWriteArrayList<>();

    /** Aggiunge uno StopOrder (già validato) alla lista opportuna in base al suo tipo (BID/ASK). */
    public void addStopOrder(StopOrder so) {
        if (so.getType() == OrderType.BID) {
            bidStops.add(so);
        } else {
            askStops.add(so);
        }
    }

    /**
     * Rimuove uno StopOrder pendente in base a orderId e ownerUsername.
     * @return true se trovato e rimosso; false se non esisteva o non apparteneva all’utente.
     */
    public boolean removeStopOrder(long orderId, String ownerUsername) {
        for (StopOrder so : bidStops) {
            if (so.getId() == orderId && so.getOwnerUsername().equals(ownerUsername)) {
                bidStops.remove(so);
                return true;
            }
        }
        for (StopOrder so : askStops) {
            if (so.getId() == orderId && so.getOwnerUsername().equals(ownerUsername)) {
                askStops.remove(so);
                return true;
            }
        }
        return false;
    }

    /**
     * Controlla tutti gli StopOrder pendenti al prezzo di mercato corrente.
     * Per ogni Stop scattato, genera un MarketOrder equivalente, chiama engine.matchMarketOrder()
     * e raccoglie tutti i Trade prodotti. Rimuove infine gli Stop eseguiti.
     *
     * @param currentPrice prezzo di mercato (aggiornato dopo ogni trade o limit order)
     * @param engine       motore di matching (ExchangeMatching)
     * @return lista di Trade prodotti dagli Stop trasformati in MarketOrder
     */
    public List<Trade> activateStops(int currentPrice, ExchangeMatching engine) {
        List<Trade> allTrades = new ArrayList<>();
        List<StopOrder> toRemove = new ArrayList<>();

        // Controllo i bidStops: se currentPrice >= stopPrice, scatta (trasforma in MarketOrder buy)
        for (StopOrder so : bidStops) {
            if (currentPrice >= so.getStopPrice()) {
                // Creo MarketOrder identico a questo StopOrder
                MarketOrder mkt = new MarketOrder(
                    so.getOwnerUsername(),
                    so.getType(),
                    so.getSize()
                );
                List<Trade> trades = engine.matchMarketOrder(mkt);
                allTrades.addAll(trades);
                // Se trades è vuoto, significa Stop non evaso → handle in CROSSServer
                toRemove.add(so);
            }
        }
        bidStops.removeAll(toRemove);
        toRemove.clear();

        // Controllo gli askStops: se currentPrice <= stopPrice, scatta (trasforma in MarketOrder sell)
        for (StopOrder so : askStops) {
            if (currentPrice <= so.getStopPrice()) {
                MarketOrder mkt = new MarketOrder(
                    so.getOwnerUsername(),
                    so.getType(),
                    so.getSize()
                );
                List<Trade> trades = engine.matchMarketOrder(mkt);
                allTrades.addAll(trades);
                toRemove.add(so);
            }
        }
        askStops.removeAll(toRemove);

        return allTrades;
    }
}
