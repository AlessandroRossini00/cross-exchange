package test.client;

import client.CROSSClient;
import shared.Response;

import java.util.List;
// TEST SUPERATO
/**
 * Test client-server per:
 * - Registrazione, login/logout
 * - Cambio password con verifica
 * - Errori previsti (doppio login, cambio da loggato, password uguale)
 */
public class TestClientRegisterLogin {
    public static void main(String[] args) {
        System.out.println("=== TEST Client Register/Login ===");
        try {
            CROSSClient client = new CROSSClient("localhost", 5100, 3000, 6000);
            client.connect();

            // 1. Register (new or already taken)
            Response r1 = client.register("alice", "1234");
            print("Register", r1, List.of(100, 102)); // 100 = OK, 102 = già registrato

            // 2. Login
            Response r2 = client.login("alice", "1234");
            print("Login", r2, List.of(100));

            // 3. Cambio password da loggato → deve fallire (errore 104)
            Response r3 = client.updateCredentials("alice", "1234", "abcd");
            print("Cambio password mentre loggato", r3, List.of(104));

            // 4. Logout
            Response r4 = client.logout("alice");
            print("Logout", r4, List.of(100));

            // 5. Cambio password valido (da disconnesso)
            Response r5 = client.updateCredentials("alice", "1234", "abcd");
            print("Cambio password valido", r5, List.of(100));

            // 6. Login con vecchia password → errore 101
            Response r6 = client.login("alice", "1234");
            print("Login con password vecchia", r6, List.of(101));

            // 7. Login con nuova password → OK
            Response r7 = client.login("alice", "abcd");
            print("Login con nuova password", r7, List.of(100));

            // 8. Logout
            Response r8 = client.logout("alice");
            print("Logout", r8, List.of(100));

            // 9. Cambio password con stessa nuova → errore 103
            Response r9 = client.updateCredentials("alice", "abcd", "abcd");
            print("Cambio con stessa password", r9, List.of(103));

            client.close();

        } catch (Exception e) {
            System.err.println("✘ Errore: " + e.getMessage());
            e.printStackTrace();
        }
    }

    private static void print(String msg, Response r, List<Integer> expected) {
        if (r != null && expected.contains(r.getResponse())) {
            System.out.println("✔ " + msg);
        } else {
            System.err.println("✘ " + msg + " → Codice: " + (r != null ? r.getResponse() : "null") +
                    " | Messaggio: " + (r != null ? r.getErrorMessage() : "nessuna risposta"));
        }
    }
}