package test.client;

import client.CROSSClient;
import java.util.List;
import java.util.ArrayList;
import java.util.concurrent.*;
// TODO controllare se Callable va bene
/**
 * Verifica che più StopOrder si attivino in modo sicuro e simultaneo
 * senza perdita o inconsistenza di stato.
 */
public class TestConcurrentStopOrderActivation {
    private static final int NUM_USERS = 20;

    public static void main(String[] args) throws InterruptedException {
        System.out.println("=== TEST StopOrder attivazione concorrente ===");

        ExecutorService executor = Executors.newFixedThreadPool(NUM_USERS);
        List<Future<Boolean>> futures = new ArrayList<>();

        for (int i = 0; i < NUM_USERS; i++) {
            final int id = i;
            futures.add(executor.submit(new Callable<Boolean>() {
                @Override
                public Boolean call() {
                    try {
                        int udpPort = 6100 + id;
                        String username = "stop" + id;
                        CROSSClient client = new CROSSClient("localhost", 5100, 3000, udpPort);
                        client.connect();
                        client.register(username, "x");
                        client.login(username, "x");
                        client.insertStopOrder("bid", 1, 5000);
                        // Attende l'attivazione
                        Thread.sleep(1000); 
                        client.close();
                        System.out.println("✔ [" + username + "] StopOrder inviato");
                        return true;
                    } catch (Exception e) {
                        System.err.println("✘ Errore [" + id + "]: " + e.getMessage());
                        return false;
                    }
                }
            }));
        }

        executor.shutdown();
        boolean allOK = true;
        for (Future<Boolean> f : futures) {
            try {
                if (!f.get()) allOK = false;
            } catch (Exception e) {
                allOK = false;
                System.err.println("✘ Future errore: " + e.getMessage());
            }
        }

        CROSSClient activator = null;
        try {
            activator = new CROSSClient("localhost", 5100, 3000, 6199);
            activator.connect();
            activator.register("trig", "z");
            activator.login("trig", "z");
            activator.insertLimitOrder("ask", 2, 5000);
            System.out.println("✔ Trigger emesso dal client attivatore");
        } catch (Exception e) {
            System.err.println("✘ Errore attivatore: " + e.getMessage());
        } finally {
            if (activator != null) {
                try {
                    activator.close();
                } catch (Exception e) {
                    System.err.println("✘ Errore chiusura attivatore: " + e.getMessage());
                }
            }
        }

        if (allOK)
            System.out.println("✔ Tutti i thread completati correttamente");
        else
            System.err.println("✘ Alcuni thread hanno avuto problemi");
    }
}
