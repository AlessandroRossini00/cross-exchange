package test;

import shared.Response;
import java.util.concurrent.*;
import java.util.Properties;
import java.io.FileInputStream;
import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Random;
import java.util.HashMap;
import java.util.Map;
import client.*;
/**
 * TestMultiClients: simula client concorrenti usando l'API di CROSSClient.
 * Usage: java client.TestMultiClients config/client.properties [numClients]
 */
public class TestMultiClients {
    private static final Random RAND = new Random();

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

        if (args.length < 1) {
            System.err.println("Usage: java client.TestMultiClients <configPath> [<numClients>]");
            System.exit(1);
        }

        int numClients = args.length >= 2 ? Integer.parseInt(args[1]) : 5;

        ExecutorService pool = Executors.newFixedThreadPool(numClients);
        CompletionService<Result> ecs = new ExecutorCompletionService<>(pool);

        for (int i = 0; i < numClients; i++) {
            final int idx = i;
            ecs.submit(() -> runScenario(idx, host, port, timeout, udpPort + idx));
        }
        pool.shutdown();

        for (int i = 0; i < numClients; i++) {
            Future<Result> future = ecs.take();
            Result res = future.get();
            System.out.printf("[%s] %s => %s", res.timestamp, res.clientName,
                res.success ? "OK" : "FAIL: " + res.error);
            System.out.println();
        }
    }

    private static Result runScenario(int idx, String host, int port, int timeout, int udpPort) {
        String user = "user" + idx;
        String pass = "pass" + idx;
        Result result = new Result(user);
        try {
            CROSSClient client = new CROSSClient(host, port, timeout, udpPort);
            client.connect();

            // Register
            Response r1 = client.register(user, pass);
            check(r1, 100, "register");
            randomSleep();

            // Login
            Response r2 = client.login(user, pass);
            check(r2, 100, "login");
            randomSleep();

            // Limit Order
            Response r3 = client.insertLimitOrder("bid", 1000 + idx, 50000 + idx);
            check(r3, 100, "limit");
            @SuppressWarnings("unchecked")
            Map<String,Object> data3 = (Map<String,Object>) r3.getData();
            long orderId = ((Number) data3.get("orderId")).longValue();
            randomSleep();

            // Market Order
            Response r4 = client.insertMarketOrder("ask", 500 + idx);
            if (r4.getResponse() < 0) throw new IllegalStateException("market failed code=" + r4.getResponse());
            randomSleep();

            // Stop Order
            Response r5 = client.insertStopOrder("ask", 200 + idx, 49900);
            check(r5, 100, "stop");
            randomSleep();

            // Cancel Limit Order
            Response r7 = client.cancelOrder(orderId);
            check(r7, 100, "cancel");
            randomSleep();

            // Price History
            String month = DateTimeFormatter.ofPattern("MMyyyy").format(LocalDateTime.now());
            Response r6 = client.getPriceHistory(month);
            check(r6, 100, "history");
            randomSleep();

            // Logout
            Response r8 = client.logout(user);
            check(r8, 100, "logout");

            client.close();
            result.success = true;
        } catch (Exception e) {
            result.success = false;
            result.error = e.getMessage();
        }
        result.timestamp = LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_TIME);
        return result;
    }

    private static void check(Response r, int expected, String op) {
        if (r.getResponse() != expected) {
            throw new IllegalStateException(op + " code=" + r.getResponse());
        }
    }

    private static void randomSleep() {
        try { Thread.sleep(RAND.nextInt(200) + 500); } catch (InterruptedException ignored) {}
    }

    private static class Result {
        final String clientName;
        boolean success;
        String error;
        String timestamp;
        Result(String name) { this.clientName = name; }
    }
}