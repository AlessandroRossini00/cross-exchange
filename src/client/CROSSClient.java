// client/CROSSClient.java
package client;

import shared.JsonUtils;
import shared.Response;
import shared.Request;

import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;

/**
 * CROSSClient unificato: gestisce CLI, richieste e notifiche UDP.
 * Permette anche l'uso programmatico per test automatici.
 */
public class CROSSClient {
    private final String host;
    private final int port;
    private final int timeoutMillis;
    private final int udpPort;

    private Socket tcpSocket;
    private BufferedReader inTcp;
    private BufferedWriter outTcp;
    private DatagramSocket udpSocket;
    private volatile boolean keepListeningUdp;
    private ExecutorService udpListener;

    public CROSSClient(String host, int port, int timeoutMillis, int udpPort) {
        this.host = host;
        this.port = port;
        this.timeoutMillis = timeoutMillis;
        this.udpPort = udpPort;
    }

    public void runCli() {
        Scanner scanner = new Scanner(System.in);
        printWelcome();
        try {
            connect();
            while (true) {
                System.out.print("> ");
                String line = scanner.nextLine().trim();
                if (line.equalsIgnoreCase("exit")) break;
                parse(line);
            }
        } catch (IOException e) {
            System.err.println("Communication error: " + e.getMessage());
        } finally {
            close();
        }
        scanner.close();
    }

    public void connect() throws IOException {
        tcpSocket = new Socket(host, port);
        tcpSocket.setSoTimeout(timeoutMillis);
        inTcp = new BufferedReader(new InputStreamReader(tcpSocket.getInputStream(), "UTF-8"));
        outTcp = new BufferedWriter(new OutputStreamWriter(tcpSocket.getOutputStream(), "UTF-8"));
        udpSocket = new DatagramSocket(udpPort);
        keepListeningUdp = true;
        udpListener = Executors.newSingleThreadExecutor();
        udpListener.submit(this::listenUdp);
    }

    public void close() {
        keepListeningUdp = false;
        if (udpSocket != null && !udpSocket.isClosed()) udpSocket.close();
        if (udpListener != null) udpListener.shutdownNow();
        try {
            if (tcpSocket != null) tcpSocket.close();
        } catch (IOException ignored) {}
    }

    private synchronized Response sendRequest(String op, Map<String, Object> vals) throws IOException {
        String json = JsonUtils.toJson(new Request(op, vals));
        outTcp.write(json);
        outTcp.newLine();
        outTcp.flush();
        String respJson = inTcp.readLine();
        if (respJson == null) throw new IOException("Server closed connection");
        return JsonUtils.fromJson(respJson, Response.class);
    }

    private void listenUdp() {
        byte[] buf = new byte[4096];
        while (keepListeningUdp) {
            DatagramPacket packet = new DatagramPacket(buf, buf.length);
            try {
                udpSocket.receive(packet);
                String json = new String(packet.getData(), 0, packet.getLength(), "UTF-8");
                System.out.println("\n[NOTIFICA] " + json);
                System.out.print("> ");
            } catch (IOException e) {
                if (keepListeningUdp) System.err.println("UDP error: " + e.getMessage());
            }
        }
    }

    public Response register(String username, String password) throws IOException {
        return sendRequest("register", Map.of("username", username, "password", password));
    }

    public Response login(String username, String password) throws IOException {
        return sendRequest("login", Map.of(
            "username", username,
            "password", password,
            "udpAddress", InetAddress.getLocalHost().getHostAddress(),
            "udpPort", udpPort
        ));
    }

    public Response logout(String username) throws IOException {
        return sendRequest("logout", Map.of("username", username));
    }

    public Response updateCredentials(String username, String oldPwd, String newPwd) throws IOException {
        return sendRequest("updateCredentials", Map.of(
            "username", username,
            "old_password", oldPwd,
            "new_password", newPwd
        ));
    }

    public Response insertLimitOrder(String type, int size, int price) throws IOException {
        return sendRequest("insertLimitOrder", Map.of(
            "type", type,
            "size", size,
            "price", price
        ));
    }

    public Response insertMarketOrder(String type, int size) throws IOException {
        return sendRequest("insertMarketOrder", Map.of(
            "type", type,
            "size", size
        ));
    }

    public Response insertStopOrder(String type, int size, int price) throws IOException {
        return sendRequest("insertStopOrder", Map.of(
            "type", type,
            "size", size,
            "price", price
        ));
    }

    public Response cancelOrder(long orderId) throws IOException {
        return sendRequest("cancelOrder", Map.of("orderId", orderId));
    }

    public Response getPriceHistory(String month) throws IOException {
        return sendRequest("getPriceHistory", Map.of("month", month));
    }

    private void parse(String line) {
        String[] parts = line.split("\\s+");
        if (parts.length == 0) return;
        String op = parts[0];

        try {
            switch (op) {
                case "register" -> {
                    if (parts.length < 3) {
                        System.out.println("Uso: register <username> <password>"); return;
                    }
                    printResponse(register(parts[1], parts[2]));
                }
                case "login" -> {
                    if (parts.length < 3) {
                        System.out.println("Uso: login <username> <password>"); return;
                    }
                    printResponse(login(parts[1], parts[2]));
                }
                case "logout" -> {
                    if (parts.length < 2) {
                        System.out.println("Uso: logout <username>"); return;
                    }
                    printResponse(logout(parts[1]));
                }
                case "updateCredentials" -> {
                    if (parts.length < 4) {
                        System.out.println("Uso: updateCredentials <username> <old_password> <new_password>"); return;
                    }
                    printResponse(updateCredentials(parts[1], parts[2], parts[3]));
                }
                case "insertLimitOrder" -> {
                    if (parts.length < 4) {
                        System.out.println("Uso: insertLimitOrder <type> <size> <price>"); return;
                    }
                    printResponse(insertLimitOrder(parts[1], Integer.parseInt(parts[2]), Integer.parseInt(parts[3])));
                }
                case "insertMarketOrder" -> {
                    if (parts.length < 3) {
                        System.out.println("Uso: insertMarketOrder <type> <size>"); return;
                    }
                    printResponse(insertMarketOrder(parts[1], Integer.parseInt(parts[2])));
                }
                case "insertStopOrder" -> {
                    if (parts.length < 4) {
                        System.out.println("Uso: insertStopOrder <type> <size> <price>"); return;
                    }
                    printResponse(insertStopOrder(parts[1], Integer.parseInt(parts[2]), Integer.parseInt(parts[3])));
                }
                case "cancelOrder" -> {
                    if (parts.length < 2) {
                        System.out.println("Uso: cancelOrder <orderId>"); return;
                    }
                    printResponse(cancelOrder(Long.parseLong(parts[1])));
                }
                case "getPriceHistory" -> {
                    if (parts.length < 2) {
                        System.out.println("Uso: getPriceHistory <MMYYYY>"); return;
                    }
                    printResponse(getPriceHistory(parts[1]));
                }
                default -> System.out.println("Comando sconosciuto: " + op);
            }
        } catch (NumberFormatException e) {
            System.out.println("Errore di parsing: numero non valido.");
        } catch (IOException e) {
            System.err.println("Errore di comunicazione: " + e.getMessage());
        }
    }

    private void printWelcome() {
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

    private void printResponse(Response resp) {
        if (resp == null) return;
        System.out.println("[" + resp.getResponse() + "] " + resp.getErrorMessage());
        if (resp.getData() != null) {
            System.out.println("Dati: " + resp.getData());
        }
    }
}