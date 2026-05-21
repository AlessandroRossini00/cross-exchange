package client;

import shared.JsonUtils;
import shared.Response;
import shared.Request;

import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;

/**
 * CROSSClient unificato: gestisce CLI, richieste al server e ricezione notifiche UDP.
 * Utilizzabile sia interattivamente da linea di comando (runCli) che tramite chiamate programmate per i test.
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

    /** Avvia l'interfaccia testuale (CLI) */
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

    /** Inizializza la connessione TCP e apre il socket UDP */
    public void connect() throws IOException {
        tcpSocket = new Socket(host, port);
        tcpSocket.setSoTimeout(timeoutMillis);
        inTcp = new BufferedReader(new InputStreamReader(tcpSocket.getInputStream(), "UTF-8"));
        outTcp = new BufferedWriter(new OutputStreamWriter(tcpSocket.getOutputStream(), "UTF-8"));
        udpSocket = new DatagramSocket(udpPort);
        keepListeningUdp = true;
        udpListener = Executors.newSingleThreadExecutor();
        udpListener.submit(new Runnable() {
            public void run() {
                listenUdp();
            }
        });
    }

    /** Chiude tutte le risorse del client */
    public void close() {
        keepListeningUdp = false;
        if (udpSocket != null && !udpSocket.isClosed()) 
            udpSocket.close();
        if (udpListener != null) 
            udpListener.shutdownNow();
        try {
            if (tcpSocket != null) 
                tcpSocket.close();
        } catch (IOException ignored) {}
    }

    /** Invia una richiesta JSON al server e attende una risposta */
    private synchronized Response sendRequest(String op, Map<String, Object> vals) throws IOException {
        String json = JsonUtils.toJson(new Request(op, vals));
        outTcp.write(json);
        outTcp.newLine();
        outTcp.flush();
        String respJson = inTcp.readLine();
        if (respJson == null) throw new IOException("Server closed connection");
        return JsonUtils.fromJson(respJson, Response.class);
    }

    /** Thread dedicato all'ascolto delle notifiche UDP asincrone */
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

    // Metodi pubblici per operazioni del client sul server 
    public Response register(String username, String password) throws IOException {
        Map<String, Object> vals = new HashMap<String, Object>();
        vals.put("username", username);
        vals.put("password", password);
        return sendRequest("register", vals);
    }

    public Response login(String username, String password) throws IOException {
        Map<String, Object> vals = new HashMap<String, Object>();
        vals.put("username", username);
        vals.put("password", password);
        vals.put("udpAddress", InetAddress.getLocalHost().getHostAddress());
        vals.put("udpPort", udpPort);
        return sendRequest("login", vals);
    }

    public Response logout() throws IOException {
        Map<String, Object> vals = new HashMap<String, Object>();
        return sendRequest("logout", vals);
    }

    public Response updateCredentials(String username, String oldPwd, String newPwd) throws IOException {
        Map<String, Object> vals = new HashMap<String, Object>();
        vals.put("username", username);
        vals.put("old_password", oldPwd);
        vals.put("new_password", newPwd);
        return sendRequest("updateCredentials", vals);
    }

    public Response insertLimitOrder(String type, int size, int price) throws IOException {
        Map<String, Object> vals = new HashMap<String, Object>();
        vals.put("type", type);
        vals.put("size", size);
        vals.put("price", price);
        return sendRequest("insertLimitOrder", vals);
    }

    public Response insertMarketOrder(String type, int size) throws IOException {
        Map<String, Object> vals = new HashMap<String, Object>();
        vals.put("type", type);
        vals.put("size", size);
        return sendRequest("insertMarketOrder", vals);
    }

    public Response insertStopOrder(String type, int size, int price) throws IOException {
        Map<String, Object> vals = new HashMap<String, Object>();
        vals.put("type", type);
        vals.put("size", size);
        vals.put("price", price);
        return sendRequest("insertStopOrder", vals);
    }

    public Response cancelOrder(long orderId) throws IOException {
        Map<String, Object> vals = new HashMap<String, Object>();
        vals.put("orderId", orderId);
        return sendRequest("cancelOrder", vals);
    }

    public Response getPriceHistory(String month) throws IOException {
        Map<String, Object> vals = new HashMap<String, Object>();
        vals.put("month", month);
        return sendRequest("getPriceHistory", vals);
    }

    /** CLI per comandi manuali */
    private void parse(String line) {
        try (Scanner parser = new Scanner(line)) {
            if (!parser.hasNext()) return;

            String op = parser.next();

            switch (op) {
                case "register": {
                    if (!parser.hasNext() || !parser.hasNext()) {
                        System.out.println("Uso: register <username> <password>");
                        return;
                    }
                    String username = parser.next();
                    String password = parser.next();
                    printResponse(register(username, password));
                    break;
                }
                
                case "login": {
                    if (!parser.hasNext() || !parser.hasNext()) {
                        System.out.println("Uso: login <username> <password>");
                        return;
                    }
                    String username = parser.next();
                    String password = parser.next();
                    printResponse(login(username, password));
                    break;
                }

                case "logout": {
                    if (parser.hasNext()) {
                        System.out.println("logout non richiede argomenti");
                        return;
                    }
                    printResponse(logout());
                    break;
                }

                case "updateCredentials": {
                    if (!parser.hasNext() || !parser.hasNext() || !parser.hasNext()) {
                        System.out.println("Uso: updateCredentials <username> <old_password> <new_password>");
                        return;
                    }
                    printResponse(updateCredentials(parser.next(), parser.next(), parser.next()));
                    break;
                }

                case "insertLimitOrder": {
                    if (!parser.hasNext()) {
                        System.out.println("Uso: insertLimitOrder <type> <size> <price>");
                        break;
                    }
                    String type = parser.next();
                    try {
                        int size      = parser.nextInt();
                        int price = parser.nextInt();
                        printResponse(insertLimitOrder(type, size, price));
                    } catch (Exception e) {
                        System.out.println("Uso: insertLimitOrder <type> <size> <price>");
                    }
                    break;
                }

                case "insertMarketOrder": {
                    if (!parser.hasNext()) {
                        System.out.println("Uso: insertMarketOrder <type> <size>");
                        break;
                    }
                    String type = parser.next();
                    try {
                        int size      = parser.nextInt();
                        printResponse(insertMarketOrder(type, size));
                    } catch (Exception e) {
                        System.out.println("Uso: insertMarketOrder <type> <size>");
                    }
                    break;
                }

                case "insertStopOrder": {
                    if (!parser.hasNext()) {
                        System.out.println("Uso: insertStopOrder <type> <size> <price>");
                        break;
                    }
                    String type = parser.next();
                    try {
                        int size      = parser.nextInt();
                        int stopPrice = parser.nextInt();
                        printResponse(insertStopOrder(type, size, stopPrice));
                    } catch (Exception e) {
                        System.out.println("Uso: insertStopOrder <type> <size> <price>");
                    }
                    break;
                }

                case "cancelOrder": {
                    if (!parser.hasNextLong()) {
                        System.out.println("Uso: cancelOrder <orderId>");
                        return;
                    }
                    printResponse(cancelOrder(parser.nextLong()));
                    break;
                }

                case "getPriceHistory": {
                    if (!parser.hasNext()) {
                        System.out.println("Uso: getPriceHistory <MMYYYY>");
                        return;
                    }
                    printResponse(getPriceHistory(parser.next()));
                    break;
                }

                default:
                    System.out.println("Comando sconosciuto: " + op);
            }

        } catch (NumberFormatException e) {
            System.out.println("Errore di parsing: numero non valido.");
        } catch (IOException e) {
            System.err.println("Errore di comunicazione: " + e.getMessage());
        }
    } 
        
    /** Stampa dei comandi supportati per l'utente CLI */
    private void printWelcome() {
        System.out.println("=== CROSS CLI ===");
        System.out.println("Comandi:");
        System.out.println("  register <username> <password>");
        System.out.println("  updateCredentials <username> <old_password> <new_password>");
        System.out.println("  login <username> <password>");
        System.out.println("  logout ");
        System.out.println("  insertLimitOrder <type> <size> <price>");
        System.out.println("  insertMarketOrder <type> <size>");
        System.out.println("  insertStopOrder <type> <size> <price>");
        System.out.println("  cancelOrder <orderId>");
        System.out.println("  getPriceHistory <MMYYYY>");
        System.out.println("  exit");
    }

    /** Stampa della risposta ricevuta dal server */
    private void printResponse(Response resp) {
        if (resp == null) return;
        System.out.println("[" + resp.getResponse() + "] " + resp.getErrorMessage());
        if (resp.getData() != null) {
            System.out.println("Dati: " + resp.getData());
        }
    }
}