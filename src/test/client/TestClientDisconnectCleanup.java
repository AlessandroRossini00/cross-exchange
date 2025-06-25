package test.client;

import client.CROSSClient;
import shared.Response;

/**
 * Verifica che un client disconnesso venga rimosso dal server
 * e possa riloggare senza errori dopo riavvio connessione.
 */
public class TestClientDisconnectCleanup {
    public static void main(String[] args) {
        System.out.println("=== TEST cleanup alla disconnessione ===");

        try {
            CROSSClient client = new CROSSClient("localhost", 5100, 3000, 6006);
            client.connect();

            client.register("ghost", "ghost123");
            client.login("ghost", "ghost123");

            System.out.println(" Chiudo connessione TCP forzatamente...");
            // chiusura senza logout esplicito
            client.close(); 
            // Attendo qualche secondo per consentire cleanup server
            Thread.sleep(1000);
            // Riapro la connessione
            CROSSClient newClient = new CROSSClient("localhost", 5100, 3000, 6006);
            newClient.connect();
            Response r = newClient.login("ghost", "ghost123");

            if (r.getResponse() == 100) {
                System.out.println("✔ Login dopo chiusura forzata OK");
            } else {
                System.err.println("✘ Login fallito dopo disconnessione. Codice: " + r.getResponse());
            }

            newClient.close();
        } catch (Exception e) {
            System.err.println("✘ Errore: " + e.getMessage());
            e.printStackTrace();
        }
    }
}
