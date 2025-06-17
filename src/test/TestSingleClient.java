package test;

import shared.Response;
import java.util.Properties;
import java.io.FileInputStream;
import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

import client.*;

/**
 * TestSingleClientScenario: verifica le operazioni di un singolo client
 * Usage: java client.TestSingleClientScenario config/client.properties
 */
public class TestSingleClient {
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

        // Inizializza il client
        CROSSClient client = new CROSSClient(host, port, timeout, udpPort);
        client.connect();

        // Genera credenziali uniche
        String user = "testUser" + System.currentTimeMillis();
        String pass = "testPass";

        // 1) Register
        Response r1 = client.register(user, pass);
        assertCode(r1, 100, "register");

        // 2) Login
        Response r2 = client.login(user, pass);
        assertCode(r2, 100, "login");

        // 3) Insert Limit Order
        int size = 100;
        int price = 49000;
        Response r3 = client.insertLimitOrder("bid", size, price);
        assertCode(r3, 100, "insertLimitOrder");
        @SuppressWarnings("unchecked")
        long orderId = ((Number)((java.util.Map<String,Object>)r3.getData()).get("orderId")).longValue();

        // 4) Get Price History (should include today)
        String month = DateTimeFormatter.ofPattern("MMyyyy").format(LocalDateTime.now());
        Response r4 = client.getPriceHistory(month);
        assertCode(r4, 100, "getPriceHistory");
        System.out.println("Price history data: " + r4.getData());

        // 5) Cancel the Limit Order
        Response r5 = client.cancelOrder(orderId);
        assertCode(r5, 100, "cancelOrder");

        // 6) Logout
        Response r6 = client.logout(user);
        assertCode(r6, 100, "logout");

        client.close();
        System.out.println("TestSingleClientScenario passed.");
    }

    private static void assertCode(Response r, int expected, String op) {
        if (r.getResponse() != expected) {
            throw new IllegalStateException(op + " expected=" + expected + " but got=" + r.getResponse());
        } else {
            System.out.println(op + " OK");
        }
    }
}