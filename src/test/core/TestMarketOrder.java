package test.core;

import server.core.*;
import server.core.order.*;
import server.network.UdpNotifier;
import server.persistence.OrderStore;
import server.persistence.UserStore;

import java.util.List;

/**
 * Copre: esecuzione immediata, fallback su ordini multipli, residui e priorità.
 */
public class TestMarketOrder {

    private static LimitOrderBook book;
    private static ExchangeMatching exchangeMatching;

    private static void setup() {
        book = new LimitOrderBook();
        UserStore userStore = new UserStore();                 // ← istanzio un UserStore vero
        exchangeMatching = new ExchangeMatching(
            book,
            new OrderStore(),
            new UdpNotifier(userStore)                         // ← e lo passo qui
        );
    }

    private static void print(String name, boolean result) {
        if (result) System.out.println("✔ " + name);
        else        System.err.println("✘ " + name);
    }

    public static void main(String[] args) throws InterruptedException {
        System.out.println("TEST : MarketOrder");
        String mk = "market";

        // Test 1: BID match immediato
        setup();
        book.add(new LimitOrder("s1", OrderType.ASK, 1, 100));
        MarketOrder mkt1 = new MarketOrder("b1", OrderType.BID, 1, mk);
        List<Trade> t1 = exchangeMatching.matchMarketOrder(mkt1);
        print("Market BID semplice", 
              t1.size() == 2 && t1.get(0).getPrice() == 100);

        // Test 2: ASK match immediato
        setup();
        book.add(new LimitOrder("b2", OrderType.BID, 1, 150));
        MarketOrder mkt2 = new MarketOrder("s2", OrderType.ASK, 1, mk);
        List<Trade> t2 = exchangeMatching.matchMarketOrder(mkt2);
        print("Market ASK semplice", 
              t2.size() == 2 && t2.get(0).getPrice() == 150);

        // Test 3: BID senza controparti
        setup();
        MarketOrder mkt3 = new MarketOrder("b3", OrderType.BID, 1, mk);
        print("Market BID senza controparti", 
              exchangeMatching.matchMarketOrder(mkt3).isEmpty());

        // Test 4: ASK senza controparti
        setup();
        MarketOrder mkt4 = new MarketOrder("s4", OrderType.ASK, 1, mk);
        print("Market ASK senza controparti", 
              exchangeMatching.matchMarketOrder(mkt4).isEmpty());

        // Test 5: BID match su più ASK
        setup();
        book.add(new LimitOrder("s5a", OrderType.ASK, 1, 100));
        book.add(new LimitOrder("s5b", OrderType.ASK, 1, 105));
        MarketOrder mkt5 = new MarketOrder("b5", OrderType.BID, 2, mk);
        List<Trade> t5 = exchangeMatching.matchMarketOrder(mkt5);
        print("Market BID multiplo", t5.size() == 4);

        // Test 6: ASK match su più BID
        setup();
        book.add(new LimitOrder("b6a", OrderType.BID, 1, 200));
        book.add(new LimitOrder("b6b", OrderType.BID, 1, 195));
        MarketOrder mkt6 = new MarketOrder("s6", OrderType.ASK, 2, mk);
        List<Trade> t6 = exchangeMatching.matchMarketOrder(mkt6);
        print("Market ASK multiplo", t6.size() == 4);

        // Test 7: Residuo su ASK rimane
        setup();
        book.add(new LimitOrder("s7", OrderType.ASK, 3, 100));
        MarketOrder mkt7 = new MarketOrder("b7", OrderType.BID, 1, mk);
        exchangeMatching.matchMarketOrder(mkt7);
        print("Residuo ASK presente", book.bestAskPrice() == 100);

        // Test 8: Residuo su BID rimane
        setup();
        book.add(new LimitOrder("b8", OrderType.BID, 3, 150));
        MarketOrder mkt8 = new MarketOrder("s8", OrderType.ASK, 1, mk);
        exchangeMatching.matchMarketOrder(mkt8);
        print("Residuo BID presente", book.bestBidPrice() == 150);

        // Test 9: Priorità di prezzo BID
        setup();
        book.add(new LimitOrder("b9a", OrderType.BID, 1, 100));
        Thread.sleep(5);
        book.add(new LimitOrder("b9b", OrderType.BID, 1, 120));
        MarketOrder mkt9 = new MarketOrder("s9", OrderType.ASK, 1, mk);
        List<Trade> t9 = exchangeMatching.matchMarketOrder(mkt9);
        print("Priorità BID miglior prezzo", 
              t9.get(0).getBuyerUsername().equals("b9b"));

        // Test 10: Priorità di prezzo ASK
        setup();
        book.add(new LimitOrder("s10a", OrderType.ASK, 1, 130));
        Thread.sleep(5);
        book.add(new LimitOrder("s10b", OrderType.ASK, 1, 120));
        MarketOrder mkt10 = new MarketOrder("b10", OrderType.BID, 1, mk);
        List<Trade> t10 = exchangeMatching.matchMarketOrder(mkt10);
        print("Priorità ASK miglior prezzo", 
              t10.get(0).getSellerUsername().equals("s10b"));
    }
}

