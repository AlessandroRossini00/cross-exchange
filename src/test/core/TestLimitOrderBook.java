package test.core;

import server.core.LimitOrderBook;
import server.core.order.LimitOrder;
import server.core.order.OrderType;

import java.util.concurrent.atomic.AtomicBoolean;
// TEST SUPERATO
/**
 * Test completo per LimitOrderBook.
 * Verifica inserimento, estrazione, priorità, cancellazione e thread safety.
 */
public class TestLimitOrderBook {
    private static LimitOrderBook book;

    public static void main(String[] args) {
        System.out.println("=== TEST LimitOrderBook COMPLETO ===");

        // --- Test 1: Inserimento BID e ASK ---
        setup();
        book.add(new LimitOrder("u1", OrderType.BID, 2, 100));
        book.add(new LimitOrder("u2", OrderType.ASK, 3, 200));
        print("Inserimento BID", book.bestBidPrice() == 100);
        print("Inserimento ASK", book.bestAskPrice() == 200);

        // --- Test 2: Priorità di prezzo (BID) ---
        setup();
        book.add(new LimitOrder("u1", OrderType.BID, 2, 100));
        book.add(new LimitOrder("u3", OrderType.BID, 1, 120));
        print("Priorità prezzo BID", book.bestBidPrice() == 120);

        // --- Test 3: Priorità di prezzo (ASK) ---
        setup();
        book.add(new LimitOrder("u2", OrderType.ASK, 3, 200));
        book.add(new LimitOrder("u4", OrderType.ASK, 1, 180));
        print("Priorità prezzo ASK", book.bestAskPrice() == 180);

        // --- Test 4: Estrazione miglior BID ---
        setup();
        book.add(new LimitOrder("u3", OrderType.BID, 1, 120));
        LimitOrder bestBid = book.extractBestBid();
        print("Estrazione miglior BID", bestBid != null && bestBid.getPrice() == 120);

        // --- Test 5: Estrazione miglior ASK ---
        setup();
        book.add(new LimitOrder("u4", OrderType.ASK, 1, 180));
        LimitOrder bestAsk = book.extractBestAsk();
        print("Estrazione miglior ASK", bestAsk != null && bestAsk.getPrice() == 180);

        // --- Test 6: Reinserimento residuo ---
        setup();
        LimitOrder original = new LimitOrder("res", OrderType.ASK, 5, 500);
        book.add(original);
        book.reinsertRemaining(original, 2);
        print("Reinserimento residuo", book.bestAskPrice() == 500);

        // --- Test 7: Cancellazione valida ---
        setup();
        LimitOrder cancelable = new LimitOrder("bob", OrderType.BID, 1, 300);
        book.add(cancelable);
        boolean cancelled = book.cancel(cancelable.getId(), "bob");
        print("Cancellazione esistente", cancelled);

        // --- Test 8: Cancellazione fallita ---
        setup();
        boolean notFound = !book.cancel(999999L, "nonexistent");
        print("Cancellazione inesistente", notFound);

        // --- Test 9: Time-priority su stesso prezzo ---
        setup();
        LimitOrder first = new LimitOrder("t1", OrderType.ASK, 1, 1000);
        sleep(10);
        LimitOrder second = new LimitOrder("t2", OrderType.ASK, 1, 1000);
        book.add(first);
        book.add(second);
        LimitOrder pulled = book.extractBestAsk();
        print("Time-priority ASK", pulled.getOwnerUsername().equals("t1"));

        // --- Test 10: Thread safety add+cancel ---
        setup();
        AtomicBoolean safe = new AtomicBoolean(true);
        Thread t1 = new Thread(() -> {
            for (int i = 0; i < 1000; i++) {
                try {
                    book.add(new LimitOrder("A", OrderType.BID, 1, 800 + (i % 5)));
                } catch (Exception e) { safe.set(false); }
            }
        });
        Thread t2 = new Thread(() -> {
            for (int i = 0; i < 1000; i++) {
                try {
                    book.cancel(1000 + i, "X");
                } catch (Exception e) { safe.set(false); }
            }
        });
        t1.start();
        t2.start();
        try {
            t1.join();
            t2.join();
        } catch (InterruptedException e) {
            safe.set(false);
        }
        print("Thread safety base", safe.get());
    }

    private static void setup() {
        book = new LimitOrderBook();
    }

    private static void sleep(int ms) {
        try { Thread.sleep(ms); } catch (InterruptedException ignored) {}
    }

    private static void print(String label, boolean result) {
        if (result) System.out.println("✔ " + label);
        else System.err.println("✘ " + label);
    }
}
