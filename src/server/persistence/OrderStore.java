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
 * Salva e carica la lista di Trade su data/orders.json con Gson in formato JSON.
 */
public class OrderStore {
    private static final String ORDER_FILE = "data/orders.json";
    private final Gson gson = new GsonBuilder().setPrettyPrinting().create();
    private final List<Trade> trades = new ArrayList<>();
 
    /*
     * Carica lo storico da data/orders.json (se esiste)
     */
    public void loadHistory() {
        File file = new File(ORDER_FILE);
        if (!file.exists()) 
            return;
        try (FileReader reader = new FileReader(file)) {
            Type listType = new TypeToken<List<Trade>>() {}.getType();
            List<Trade> list = gson.fromJson(reader, listType);
            if (list != null) 
                trades.addAll(list);
            System.out.println("OrderStore: caricati " + trades.size() + " trade da " + ORDER_FILE);
        } catch (IOException e) {
            System.err.println("Errore caricamento storico ordini: " + e.getMessage());
        }
    }

    /*
     * Aggiunge un singolo Trade alla lista (sincronizzato per accesso concorrente)
     */
    public synchronized void appendExecutedOrder(Trade trade) {
        trades.add(trade);
    }

    /*
     * Aggiunge una lista di Trade
     */
    public synchronized void appendExecutedOrder(List<Trade> newTrades) {
        trades.addAll(newTrades);
    }

    /*
     * Salva l’intero storico in formato JSON
     */
    public synchronized void saveHistory() {
        File dir = new File("data");
        if (!dir.exists()) 
            dir.mkdirs();
        try (FileWriter writer = new FileWriter(ORDER_FILE)) {
            gson.toJson(trades, writer);
            System.out.println("OrderStore: salvati " + trades.size() + " trade in " + ORDER_FILE);
        } catch (IOException e) {
            System.err.println("Errore salvataggio storico ordini: " + e.getMessage());
        }
    }

    /**
     * Calcola la cronologia dei prezzi per un mese specifico.
     * Per ogni giorno raccoglie i trade e calcola:
     * prezzo di apertura (primo trade)
     * prezzo di chiusura (ultimo trade)
     * prezzo massimo e minimo
     */
    public List<DailyPriceSummary> getPriceHistory(int year, int month) {
        Map<Integer, List<Trade>> dayTradesMap = new TreeMap<>();

        // Raggruppamento dei trade per giorno
        for (int i = 0; i < trades.size(); i++) {
            Trade t = trades.get(i);
            Instant ts = Instant.ofEpochMilli(t.getTimestamp());
            LocalDate date = ts.atZone(ZoneOffset.UTC).toLocalDate();
            if (date.getYear() == year && date.getMonthValue() == month) {
                int day = date.getDayOfMonth();
                List<Trade> list = dayTradesMap.get(day);
                if (list == null) {
                    list = new ArrayList<Trade>();
                    dayTradesMap.put(day, list);
                }
                list.add(t);
            }
        }

        List<DailyPriceSummary> result = new ArrayList<DailyPriceSummary>();

        /*
         * Per ogni giorno del mese, calcola i valori :
         * prezzo del primo trade della giornata
         * prezzo dell'ultimo trade della giornata
         * prezzo più alto tra tutti i trade del giorno
         * prezzo più basso tra tutti i trade del giorno
         */
        for (Iterator<Map.Entry<Integer, List<Trade>>> it = dayTradesMap.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<Integer, List<Trade>> entry = it.next();
            int day = entry.getKey();
            List<Trade> dayTrades = entry.getValue();

            // Ordina i trade per timestamp per ottenere apertura e chiusura
            Collections.sort(dayTrades, new Comparator<Trade>() {
                public int compare(Trade t1, Trade t2) {
                    return Long.compare(t1.getTimestamp(), t2.getTimestamp());
                }
            });

            int open = dayTrades.get(0).getPrice();
            int close = dayTrades.get(dayTrades.size() - 1).getPrice();

            int high = open;
            int low = open;

            // Calcola massimo e minimo
            for (int i = 0; i < dayTrades.size(); i++) {
                int p = dayTrades.get(i).getPrice();
                if (p > high) high = p;
                if (p < low) low = p;
            }

            result.add(new DailyPriceSummary(day, open, close, high, low));
        }

        return result;
    }

    /*
    * Classe che rappresenta i dati aggregati per un singolo giorno 
    */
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

    // Usato per test
    public synchronized List<Trade> getTrades() {
        return new ArrayList<>(trades);
    }
}
