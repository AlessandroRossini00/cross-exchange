package test.client;

import client.CROSSClient;
import shared.Response;

/**
 * Verifica che una connessione TCP possa gestire più comandi consecutivi
 * senza errori di stato o disconnessioni premature.
 */
public class TestSessionPersistence {
    public static void main(String[] args) {
        System.out.println("=== TEST TCP Session Persistence ===");

        try {
            CROSSClient client = new CROSSClient("localhost", 5100, 4000, 6100);
            client.connect();
            client.register("persistUser", "pass");
            client.login("persistUser", "pass");

            Response r1 = client.insertLimitOrder("bid", 1, 1000);
            Response r2 = client.insertLimitOrder("ask", 1, 1500);
            Response r3 = client.getPriceHistory("062025");
            Response r4 = client.cancelOrder(999999); // ordine non esistente

            boolean ok = r1.getResponse() == 100 &&
                         r2.getResponse() == 100 &&
                         r3.getResponse() == 100 &&
                         r4.getResponse() == 101;

            if (ok) {
                System.out.println("✔ Tutte le richieste consecutive gestite correttamente");
            } else {
                System.err.println("✘ Alcune risposte errate o disconnessione imprevista");
            }

            client.close();
        } catch (Exception e) {
            System.err.println("✘ Errore durante il test di sessione: " + e.getMessage());
            e.printStackTrace();
        }
    }
}
