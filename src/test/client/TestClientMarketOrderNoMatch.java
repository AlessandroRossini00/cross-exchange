package test.client;

import client.CROSSClient;
import shared.Response;
// TEST PASSATO
public class TestClientMarketOrderNoMatch {
    public static void main(String[] args) {
        System.out.println("=== TEST MarketOrder senza controparti ===");

        try {
            CROSSClient client = new CROSSClient("localhost", 5100, 3000, 6001);
            client.connect();
            client.register("nomatch", "1234");
            client.login("nomatch", "1234");

            Response r = client.insertMarketOrder("bid", 5);
            if (r.getResponse() == -1) {
                System.out.println("✔ MarketOrder rifiutato correttamente");
            } else {
                System.err.println("✘ MarketOrder accettato → Codice: " + r.getResponse());
            }

            client.close();
        } catch (Exception e) {
            System.err.println("✘ Errore: " + e.getMessage());
            e.printStackTrace();
        }
    }
}
