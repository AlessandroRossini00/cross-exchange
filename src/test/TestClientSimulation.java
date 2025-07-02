package test;

import client.CROSSClient;
import shared.Response;

import java.util.concurrent.*;
import java.util.*;

/*
 * Simula il comportamento reale di più client che si connettono contemporaneamente
 * al server CROSS, effettuando una sequenza di operazioni.
 */
public class TestClientSimulation {
    // Numero totale di client simulati
    private static final int NUM_CLIENTS = 20;

    public static void main(String[] args) throws InterruptedException {
        System.out.println("TEST : Simulazione Client-Server");

        ExecutorService executor = Executors.newFixedThreadPool(NUM_CLIENTS);
        List<Future<Boolean>> results = new ArrayList<>();

        // Avvia ogni client in un thread separato
        for (int i = 0; i < NUM_CLIENTS; i++) {
            final int id = i; // Necessario per la classe anonima
            results.add(executor.submit(new Callable<Boolean>() {
                @Override
                public Boolean call() throws Exception {
                    return simulateClient(id);
                }
            }));
        }

        // non accetta più nuove richieste
        executor.shutdown(); 
        // aspetta completamento entro 30 secondi
        executor.awaitTermination(30, TimeUnit.SECONDS); 

        // Verifica che tutti i client abbiano terminato con successo
        boolean allPassed = true;
        for (Future<Boolean> future : results) {
            try {
                if (!future.get()) {
                    allPassed = false;
                    break;
                }
            } catch (Exception e) {
                allPassed = false;
                break;
            }
        }

        if (allPassed) {
            System.out.println("✔ Tutti i client hanno eseguito correttamente le operazioni");
        } else {
            System.err.println("✘ Alcuni client hanno fallito");
        }
    }

    private static boolean simulateClient(int id) {

        String username = "userSuperPower" + id;
        String password = "p" + id;
        String newPassword = "new" + password;
        int udpPort = 6100 + id;

        CROSSClient client = new CROSSClient("localhost", 5100, 3000, udpPort);
        try {
            client.connect();

            // Test 1: registrazione
            Response r1 = client.register(username, password);
            if (r1.getResponse() != 100 && r1.getResponse() != 102)
                return error("[" + username + "] Register fallito");
            Thread.sleep(100); // ritardo per simulare uso reale

            // Test 2: login
            Response r2 = client.login(username, password);
            if (r2.getResponse() != 100)
                return error("[" + username + "] Login fallito");
            Thread.sleep(100);

            // Test 3: inserimento ordine BID
            Response r3 = client.insertLimitOrder("bid", 1, 1000 + id);
            if (r3.getResponse() != 100)
                return error("[" + username + "] insertLimitOrder fallito");
            Thread.sleep(100);

            // Test 4: inserimento ordine ASK
            Response r4 = client.insertLimitOrder("ask", 1, 2000 + id);
            if (r4.getResponse() != 100)
                return error("[" + username + "] insertLimitOrder (ask) fallito");
            Thread.sleep(100);

            // Test 5: inserimento StopOrder (che diventerà MarketOrder se il prezzo raggiunge la soglia)
            Response r5 = client.insertStopOrder("bid", 1, 1500);
            if (r5.getResponse() != 100)
                return error("[" + username + "] insertStopOrder fallito");
            Thread.sleep(100);

            // Test 6: MarketOrder, può non trovare controparti
            Response r6 = client.insertMarketOrder("bid", 1);
            if (r6.getResponse() != 100 && r6.getResponse() != -1)
                return error("[" + username + "] insertMarketOrder risposta inattesa");
            Thread.sleep(100);

            // Test 7: richiesta storico dei prezzi
            Response r7 = client.getPriceHistory("062025");
            if (r7.getResponse() != 100)
                return error("[" + username + "] getPriceHistory fallito");
            Thread.sleep(100);

            // Test 8: logout
            Response r9 = client.logout();
            if (r9.getResponse() != 100)
                return error("[" + username + "] Logout fallito");
            Thread.sleep(100);

            // Test 9: Cambio password (consentito solo se disconnessi)
            Response r10 = client.updateCredentials(username, password, newPassword);
            if (r10.getResponse() != 100 && r10.getResponse() != 103)
                return error("[" + username + "] Cambio password fallito (codice " + r10.getResponse() + ")");
            Thread.sleep(100);

            // Test 10: login con nuova password
            Response r11 = client.login(username, newPassword);
            if (r11.getResponse() != 100)
                return error("[" + username + "] Login con nuova password fallito");
            Thread.sleep(100);

            // Test 11: flooding test, 5 richieste rapide a getPriceHistory
            for (int i = 0; i < 5; i++) {
                Response rFlood = client.getPriceHistory("062025");
                if (rFlood.getResponse() != 100)
                    return error("[" + username + "] Flood test fallito alla richiesta #" + i);
            }
            Thread.sleep(100);

            client.close();
            return true;

        } catch (Exception e) {
            System.err.println("✘ [" + username + "] Errore: " + e.getMessage());
            return false;
        }
    }

    // Gestione centralizzata degli errori
    private static boolean error(String msg) {
        System.err.println("✘ " + msg);
        return false;
    }
}