// server/persistence/OrderStore.java
package server.persistence;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;

import server.core.Trade;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;

import java.lang.reflect.Type;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;

import java.util.*;

/**
 * Gestisce lo storico dei Trade (ordini eseguiti).
 * Salva/carica la lista di Trade su data/orders.json (Gson).
 */
public class OrderStore {
    private static final String ORDER_FILE = "data/orders.json";
    private final Gson gson = new GsonBuilder().setPrettyPrinting().create();
    private final List<Trade> trades = new ArrayList<>();

    public void loadHistory() {
        File file = new File(ORDER_FILE);
        if (!file.exists()) return;
        try (FileReader reader = new FileReader(file)) {
            Type listType = new TypeToken<List<Trade>>() {}.getType();
            List<Trade> list = gson.fromJson(reader, listType);
            if (list != null) trades.addAll(list);
            System.out.println("OrderStore: caricati " + trades.size() + " trade da " + ORDER_FILE);
        } catch (IOException e) {
            System.err.println("Errore caricamento storico ordini: " + e.getMessage());
        }
    }

    public synchronized void appendExecutedOrder(Trade trade) {
        trades.add(trade);
    }

    public synchronized void appendExecutedOrder(List<Trade> newTrades) {
        trades.addAll(newTrades);
    }

    public synchronized void saveHistory() {
        File dir = new File("data");
        if (!dir.exists()) dir.mkdirs();
        try (FileWriter writer = new FileWriter(ORDER_FILE)) {
            gson.toJson(trades, writer);
            System.out.println("OrderStore: salvati " + trades.size() + " trade in " + ORDER_FILE);
        } catch (IOException e) {
            System.err.println("Errore salvataggio storico ordini: " + e.getMessage());
        }
    }

    /**
     * Calcola per ogni giorno di un mese (year,month) il prezzo di apertura, chiusura, max, min.
     * Ritorna lista di DailyPriceSummary (equivalente a un “candlestick”).
     */
    public List<DailyPriceSummary> getPriceHistory(int year, int month) {
        // Raggruppiamo i Trade per giorno
        Map<Integer, List<Trade>> dayTradesMap = new TreeMap<>();
        for (Trade t : trades) {
            Instant ts = Instant.ofEpochMilli(t.getTimestamp());
            LocalDate date = ts.atZone(ZoneOffset.UTC).toLocalDate();
            if (date.getYear() == year && date.getMonthValue() == month) {
                dayTradesMap
                    .computeIfAbsent(date.getDayOfMonth(), d -> new ArrayList<>())
                    .add(t);
            }
        }

        List<DailyPriceSummary> result = new ArrayList<>();
        for (Map.Entry<Integer, List<Trade>> entry : dayTradesMap.entrySet()) {
            int day = entry.getKey();
            List<Trade> dayTrades = entry.getValue();
            // Ordiniamo per timestamp per trovare open/close
            dayTrades.sort(Comparator.comparingLong(Trade::getTimestamp));

            int open = dayTrades.get(0).getPrice();
            int close = dayTrades.get(dayTrades.size() - 1).getPrice();

            int high = open;
            int low = open;
            for (Trade t : dayTrades) {
                int p = t.getPrice();
                if (p > high) high = p;
                if (p < low) low = p;
            }

            result.add(new DailyPriceSummary(day, open, close, high, low));
        }
        return result;
    }

    /** Classe di supporto per i dati giornalieri (Open-High-Low-Close). */
    public static class DailyPriceSummary {
        private final int day;
        private final int open;
        private final int close;
        private final int high;
        private final int low;

        public DailyPriceSummary(int day, int open, int close, int high, int low) {
            this.day = day;
            this.open = open;
            this.close = close;
            this.high = high;
            this.low = low;
        }

        public int getDay()   { return day; }
        public int getOpen()  { return open; }
        public int getClose() { return close; }
        public int getHigh()  { return high; }
        public int getLow()   { return low; }
    }

    // usato per test
    public synchronized List<Trade> getTrades() {
        return new ArrayList<>(trades);
    }
}
