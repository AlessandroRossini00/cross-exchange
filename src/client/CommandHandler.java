package client;

import shared.Request;
import shared.Response;

import java.util.HashMap;
import java.util.Map;
import java.util.Scanner;

/**
 * Parsea comandi da CLI in Request e stampa Response.
 */
public class CommandHandler {
    private final Scanner scanner = new Scanner(System.in);

    public void printWelcome() {
        System.out.println("=== Benvenuto in CROSS CLI ===");
        System.out.println("Comandi:");
        System.out.println("  register <username> <password>");
        System.out.println("  updateCredentials <username> <old_password> <new_password>");
        System.out.println("  login <username> <password>");
        System.out.println("  logout <username>");
        System.out.println("  insertLimitOrder <type> <size> <price>");
        System.out.println("  insertMarketOrder <type> <size>");
        System.out.println("  insertStopOrder <type> <size> <price>");
        System.out.println("  cancelOrder <orderId>");
        System.out.println("  getPriceHistory <MMYYYY>");
        System.out.println("  exit");
    }

    public String readCommand() {
        System.out.print("> ");
        return scanner.nextLine().trim();
    }

    public Request parse(String line) {
        String[] parts = line.split("\\s+");
        String op = parts[0];
        Map<String,Object> params = new HashMap<>();

        try {
            switch (op) {
                case "register":
                    if (parts.length < 3) { System.out.println("Uso: register <username> <password>"); return null; }
                    params.put("username", parts[1]);
                    params.put("password", parts[2]);
                    break;
                case "updateCredentials":
                    if (parts.length < 4) { System.out.println("Uso: updateCredentials <username> <old_password> <new_password>"); return null; }
                    params.put("username", parts[1]);
                    params.put("old_password", parts[2]);
                    params.put("new_password", parts[3]);
                    break;
                case "login":
                    if (parts.length < 3) { System.out.println("Uso: login <username> <password>"); return null; }
                    params.put("username", parts[1]);
                    params.put("password", parts[2]);
                    break;
                case "logout":
                    if (parts.length < 2) { System.out.println("Uso: logout <username>"); return null; }
                    params.put("username", parts[1]);
                    break;
                case "insertLimitOrder":
                    if (parts.length < 4) { System.out.println("Uso: insertLimitOrder <type> <size> <price>"); return null; }
                    params.put("type", parts[1]);
                    params.put("size", Integer.parseInt(parts[2]));
                    params.put("price", Integer.parseInt(parts[3]));
                    break;
                case "insertMarketOrder":
                    if (parts.length < 3) { System.out.println("Uso: insertMarketOrder <type> <size>"); return null; }
                    params.put("type", parts[1]);
                    params.put("size", Integer.parseInt(parts[2]));
                    break;
                case "insertStopOrder":
                    if (parts.length < 4) { System.out.println("Uso: insertStopOrder <type> <size> <price>"); return null; }
                    params.put("type", parts[1]);
                    params.put("size", Integer.parseInt(parts[2]));
                    params.put("price", Integer.parseInt(parts[3])); // qui chiamiamo la chiave "price"
                    break;
                case "cancelOrder":
                    if (parts.length < 2) { System.out.println("Uso: cancelOrder <orderId>"); return null; }
                    params.put("orderId", Long.parseLong(parts[1]));
                    break;
                case "getPriceHistory":
                    if (parts.length < 2) { System.out.println("Uso: getPriceHistory <MMYYYY>"); return null; }
                    params.put("month", parts[1]);
                    break;
                case "exit":
                    return new Request("exit", null);
                default:
                    System.out.println("Comando sconosciuto: " + op);
                    return null;
            }
        } catch (NumberFormatException e) {
            System.out.println("Errore di parsing: numero non valido.");
            return null;
        }
        return new Request(op, params);
    }

    public void printResponse(Response resp) {
        if (resp == null) return;
        System.out.println("[" + resp.getResponse() + "] " + resp.getErrorMessage());
        if (resp.getData() != null) {
            System.out.println("Dati: " + resp.getData());
        }
    }
}
