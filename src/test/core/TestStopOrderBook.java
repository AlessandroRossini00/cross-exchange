package test.core;

import server.core.*;
import server.core.order.*;
import server.persistence.OrderStore;
import server.persistence.UserStore;
import server.network.UdpNotifier;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Verifica attivazione, mancata attivazione, time priority, residui e cancellazioni.
 */
public class TestStopOrderBook {
    
    private static LimitOrderBook limitBook;
    private static ExchangeMatching matching;
    private static OrderStore orderStore;
    private static UserStore userStore;
    private static StopOrderBook stopBook;

    private static void setup() {
        limitBook = new LimitOrderBook();
        matching = new ExchangeMatching(limitBook);
        orderStore = new OrderStore();
        userStore = new UserStore();
        stopBook = new StopOrderBook(matching, orderStore, userStore, new UdpNotifier(userStore));
    }

    private static boolean tradeExists(String buyer, String seller, int price, int size) {
        List<Trade> trades = orderStore.getTrades();
        for (int i = 0; i < trades.size(); i++) {
            Trade t = trades.get(i);
            if (t.getBuyerUsername().equals(buyer)
                && t.getSellerUsername().equals(seller)
                && t.getPrice() == price
                && t.getSize() == size) {
                return true;
            }
        }
        return false;
    }

    private static void print(String label, boolean result) {
        if (result) System.out.println("✔ " + label);
        else System.err.println("✘ " + label);
    }

    public static void main(String[] args) throws InterruptedException {
        System.out.println("=== TEST StopOrderBook COMPLETO ===");

        // Test 1: Attivazione immediata
        setup();
        stopBook.add(new StopOrder("u1", OrderType.BID, 1, 100));
        limitBook.add(new LimitOrder("s1", OrderType.ASK, 1, 100));
        stopBook.activate(100);
        print("Attivazione diretta BID", tradeExists("u1", "s1", 100, 1));

        // Test 2: Attivazione differita
        setup();
        StopOrder so = new StopOrder("u2", OrderType.BID, 1, 150);
        stopBook.add(so);
        stopBook.activate(100);
        stopBook.activate(140);
        limitBook.add(new LimitOrder("s2", OrderType.ASK, 1, 150));
        stopBook.activate(150);
        print("Attivazione differita BID", tradeExists("u2", "s2", 150, 1));

        // Test 3: StopOrder non attivato
        setup();
        stopBook.add(new StopOrder("u3", OrderType.BID, 1, 200));
        stopBook.activate(100);
        print("Nessuna attivazione (soglia non raggiunta)", orderStore.getTrades().isEmpty());

        // Test 4: Cancellazione valida
        setup();
        StopOrder stop4 = new StopOrder("u4", OrderType.BID, 1, 100);
        stopBook.add(stop4);
        boolean cancelOk = stopBook.cancel(stop4.getId(), "u4");
        print("Cancellazione riuscita", cancelOk);

        // Test 5: Cancellazione fallita
        setup();
        print("Cancellazione fallita ID errato", !stopBook.cancel(9999L, "unknown"));

        // Test 6: Attivazione multipla
        setup();
        stopBook.add(new StopOrder("a1", OrderType.BID, 1, 100));
        stopBook.add(new StopOrder("a2", OrderType.BID, 1, 100));
        limitBook.add(new LimitOrder("seller", OrderType.ASK, 2, 100));
        stopBook.activate(100);
        List<Trade> trades = orderStore.getTrades();
        List<String> buyers = new ArrayList<>();
        for (int i = 0; i < trades.size(); i++) {
            Trade t = trades.get(i);
            buyers.add(t.getBuyerUsername());
        }
        List<String> expected = Arrays.asList("a1", "a2");
        boolean both = buyers.containsAll(expected);
        print("Attivazione multipla BID", trades.size() == 2 && both);

        // Test 7: ASK attivato
        setup();
        stopBook.add(new StopOrder("asker", OrderType.ASK, 1, 150));
        limitBook.add(new LimitOrder("b1", OrderType.BID, 1, 160));
        stopBook.activate(150);
        print("Attivazione ASK", tradeExists("b1", "asker", 160, 1));

        // Test 8: Time-priority
        setup();
        StopOrder early = new StopOrder("early", OrderType.BID, 1, 100);
        Thread.sleep(5);
        StopOrder late = new StopOrder("late", OrderType.BID, 1, 100);
        stopBook.add(early);
        stopBook.add(late);
        limitBook.add(new LimitOrder("seller", OrderType.ASK, 1, 100));
        stopBook.activate(100);
        Trade t = orderStore.getTrades().get(0);
        print("Time-priority StopOrder", t.getBuyerUsername().equals("early"));

        // Test 9: StopOrder attivato parzialmente, residuo NON reinserito
        setup();
        StopOrder big = new StopOrder("big", OrderType.BID, 3, 90);
        stopBook.add(big);
        limitBook.add(new LimitOrder("sX", OrderType.ASK, 1, 90));
        stopBook.activate(90);
        boolean matched = orderStore.getTrades().size() == 1;
        boolean leftover = !limitBook.hasBids(); // Non deve esserci reinserimento
        print("Parziale StopOrder senza reinserimento", matched && leftover);

        // Test 10: Attivazione ma nessuna controparte
        setup();
        stopBook.add(new StopOrder("nobody", OrderType.BID, 1, 500));
        stopBook.activate(500);
        print("Attivazione ma no match", orderStore.getTrades().isEmpty());
    }
}