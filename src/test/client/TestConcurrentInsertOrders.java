package test.client;

import client.CROSSClient;
import shared.Response;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;

/**
 * Verifica che più client possano inserire ordini contemporaneamente
 * senza errori, usando ExecutorService per gestire concorrenza.
 */
public class TestConcurrentInsertOrders {
    private static final int NUM_CLIENTS = 5;

    public static void main(String[] args) {
        System.out.println("=== TEST Concorrenza con ExecutorService ===");

        ExecutorService executor = Executors.newFixedThreadPool(NUM_CLIENTS);
        List<Future<Boolean>> futures = new ArrayList<>();

        for (int i = 0; i < NUM_CLIENTS; i++) {
            final int id = i;
            futures.add(executor.submit(() -> {
                try {
                    int udpPort = 6020 + id;
                    CROSSClient client = new CROSSClient("localhost", 5100, 5000, udpPort);
                    String user = "user" + id;
                    client.connect();
                    client.register(user, "pass");
                    client.login(user, "pass");

                    Response r1 = client.insertLimitOrder("bid", 1, 1000 + id);
                    Response r2 = client.insertLimitOrder("ask", 1, 2000 + id);
                    client.close();

                    boolean ok = r1.getResponse() == 100 && r2.getResponse() == 100;
                    System.out.println(ok ? "✔ [" + user + "] Ordini inseriti" : "✘ [" + user + "] Inserimento fallito");
                    return ok;
                } catch (Exception e) {
                    System.err.println("✘ Errore [" + id + "]: " + e.getMessage());
                    return false;
                }
            }));
        }

        executor.shutdown();

        boolean allSuccess = true;
        for (Future<Boolean> f : futures) {
            try {
                if (!f.get()) allSuccess = false;
            } catch (Exception e) {
                allSuccess = false;
                System.err.println("✘ Errore in esecuzione futura: " + e.getMessage());
            }
        }

        if (allSuccess)
            System.out.println("✔ Tutti i client hanno completato con successo");
        else
            System.err.println("✘ Alcuni client hanno fallito");
    }
}
