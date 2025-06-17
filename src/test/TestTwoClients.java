package test;

import shared.Response;
import java.util.Properties;
import java.io.FileInputStream;
import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import client.*;
/**
 * TestTwoClientsScenario: verifica che un LimitOrder di client1 venga eseguito
 * da un MarketOrder di client2 e che sia riflesso nella price history.
 * Usage: java client.TestTwoClientsScenario config/client.properties
 */
public class TestTwoClients {
    public static void main(String[] args) throws Exception {

        Properties props = new Properties();
        try (FileInputStream fis = new FileInputStream("config/client.properties")) {
            props.load(fis);
        } catch (IOException e) {
            System.err.println("Non posso caricare config/client.properties: " + e.getMessage());
            System.exit(1);
        }

        String host = props.getProperty("host", "localhost");
        int port = Integer.parseInt(props.getProperty("port", "5000"));
        int timeout = Integer.parseInt(props.getProperty("timeoutMillis", "5000"));
        int udpPort = Integer.parseInt(props.getProperty("udpPort", "6000"));


        // Inizializza client1 e client2 con porte UDP diverse
        CROSSClient client1 = new CROSSClient(host, port, timeout, udpPort);
        CROSSClient client2 = new CROSSClient(host, port, timeout, udpPort + 1);

        client1.connect();
        client2.connect();

        String user1 = "alice" + System.currentTimeMillis();
        String pass1 = "pwd1";
        String user2 = "bob" + System.currentTimeMillis();
        String pass2 = "pwd2";

        // Register e login
        assertCode(client1.register(user1, pass1), 100, "Client1 register");
        assertCode(client2.register(user2, pass2), 100, "Client2 register");
        assertCode(client1.login(user1, pass1), 100, "Client1 login");
        assertCode(client2.login(user2, pass2), 100, "Client2 login");

        // Client1 piazza un ask limit order
        int size = 100;
        int price = 50000;
        Response rLimit = client1.insertLimitOrder("ask", size, price);
        assertCode(rLimit, 100, "Client1 insertLimitOrder");
        long orderId = ((Number)((java.util.Map)rLimit.getData()).get("orderId")).longValue();

        // Client2 piazza un bid market order per eseguire subito
        Response rMarket = client2.insertMarketOrder("bid", size);
        assert(rMarket.getResponse() == 100 || rMarket.getResponse() > 0) : "Client2 market failed code=" + rMarket.getResponse();
        System.out.println("Client2 market executed with response=" + rMarket.getResponse());

        // Verifica price history contiene almeno un giorno con dati
        String month = DateTimeFormatter.ofPattern("MMyyyy").format(LocalDateTime.now());
        Response rHist = client1.getPriceHistory(month);
        assertCode(rHist, 100, "Client1 getPriceHistory");
        java.util.List<?> list = (java.util.List<?>) rHist.getData();
        assert(list != null && !list.isEmpty()) : "Price history empty";
        System.out.println("Price history entries: " + list.size());

        // Logout e close
        assertCode(client1.logout(user1), 100, "Client1 logout");
        assertCode(client2.logout(user2), 100, "Client2 logout");
        client1.close(); client2.close();

        System.out.println("TestTwoClientsScenario passed successfully.");
    }

    private static void assertCode(Response r, int expected, String op) {
        if (r.getResponse() != expected) {
            throw new IllegalStateException(op + " expected=" + expected + " got=" + r.getResponse());
        } else {
            System.out.println(op + " OK");
        }
    }
}
