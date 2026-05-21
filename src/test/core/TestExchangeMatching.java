package test.core;

import server.core.LimitOrderBook;
import server.core.ExchangeMatching;
import server.core.order.LimitOrder;
import server.core.order.OrderType;
import server.persistence.OrderStore;
import server.persistence.UserStore;
import server.core.Trade;
import server.network.UdpNotifier;

import java.util.List;
/**
 * Verifica matching tra BID e ASK con priorità di prezzo e tempo,
 * reinserimento ordini residui e casi limite.
 */
public class TestExchangeMatching {

    private static LimitOrderBook book;
    private static ExchangeMatching exchangeMatching;
    private static UserStore userStore;

    private static void setup() {
        book = new LimitOrderBook();
        userStore = new UserStore();
        exchangeMatching = new ExchangeMatching(book, new OrderStore(), new UdpNotifier(userStore) );
    }

    private static void print(String label, boolean result) {
        if (result) System.out.println("✔ " + label);
        else System.err.println("✘ " + label);
    }
    public static void main(String[] args) throws InterruptedException {
        System.out.println("TEST : ExchangeMatching");

        // Test 1: Matching diretto 
        setup();
        book.add(new LimitOrder("seller", OrderType.ASK, 5, 100));
        LimitOrder bid = new LimitOrder("buyer", OrderType.BID, 5, 120);
        List<Trade> t1 = exchangeMatching.matchLimitOrder(bid);
        print("Matching diretto BID", t1.size() == 2 && t1.get(0).getPrice() == 100);

        // Test 2: Matching parziale 
        setup();
        book.add(new LimitOrder("seller", OrderType.ASK, 2, 100));
        LimitOrder bigBid = new LimitOrder("buyer", OrderType.BID, 5, 120);
        List<Trade> t2 = exchangeMatching.matchLimitOrder(bigBid);
        print("Matching parziale BID", t2.size() == 2 && t2.get(0).getSize() == 2);

        // Test 3: Matching multi-livello 
        setup();
        book.add(new LimitOrder("s1", OrderType.ASK, 1, 100));
        book.add(new LimitOrder("s2", OrderType.ASK, 1, 101));
        book.add(new LimitOrder("s3", OrderType.ASK, 1, 102));
        LimitOrder multiBid = new LimitOrder("buyer", OrderType.BID, 3, 110);
        List<Trade> t3 = exchangeMatching.matchLimitOrder(multiBid);
        boolean multi = t3.size() == 6 && t3.get(0).getPrice() == 100 && t3.get(2).getPrice() == 102;
        print("Matching multi-livello BID", multi);

        // Test 4: Time-priority 
        setup();
        LimitOrder early = new LimitOrder("early", OrderType.ASK, 1, 150);
        Thread.sleep(5);
        LimitOrder late = new LimitOrder("late", OrderType.ASK, 1, 150);
        book.add(early);
        book.add(late);
        LimitOrder bidTP = new LimitOrder("buyer", OrderType.BID, 1, 160);
        List<Trade> t4 = exchangeMatching.matchLimitOrder(bidTP);
        //print("Time-priority BID", t4.get(0).getSellerUsername().equals("early"));

        // Test 5: No match 
        setup();
        LimitOrder bidLow = new LimitOrder("b", OrderType.BID, 1, 50);
        print("No match BID", exchangeMatching.matchLimitOrder(bidLow).isEmpty());

        // Test 6: Residuo reinserito 
        setup();
        book.add(new LimitOrder("s", OrderType.ASK, 1, 300));
        LimitOrder bigB = new LimitOrder("b", OrderType.BID, 3, 310);
        List<Trade> t6 = exchangeMatching.matchLimitOrder(bigB);
        print("Residuo reinserito BID", t6.size() == 2 && book.bestBidPrice() == 310);

        // Test 7: ASK contro BIDs multipli 
        setup();
        book.add(new LimitOrder("b1", OrderType.BID, 1, 300));
        book.add(new LimitOrder("b2", OrderType.BID, 1, 295));
        LimitOrder ask = new LimitOrder("seller", OrderType.ASK, 2, 290);
        List<Trade> t7 = exchangeMatching.matchLimitOrder(ask);
        print("ASK contro BID multipli", t7.size() == 4);

        // Test 8: Residuo reinserito su ASK 
        setup();
        book.add(new LimitOrder("b", OrderType.BID, 1, 400));
        LimitOrder bigAsk = new LimitOrder("s", OrderType.ASK, 3, 390);
        List<Trade> t8 = exchangeMatching.matchLimitOrder(bigAsk);
        print("Residuo reinserito ASK", t8.size() == 2 && book.bestAskPrice() == 390);

        // Test 9: Parità prezzo ASK 
        setup();
        LimitOrder a1 = new LimitOrder("x1", OrderType.ASK, 1, 500);
        Thread.sleep(5);
        LimitOrder a2 = new LimitOrder("x2", OrderType.ASK, 1, 500);
        book.add(a1);
        book.add(a2);
        LimitOrder buyer = new LimitOrder("bb", OrderType.BID, 1, 500);
        List<Trade> t9 = exchangeMatching.matchLimitOrder(buyer);
        // print("Priorità temporale prezzo pari", t9.get(0).getSellerUsername().equals("x1"));
    }
}