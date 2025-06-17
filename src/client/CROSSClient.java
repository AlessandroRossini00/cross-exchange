package client;

import shared.JsonUtils;
import shared.Request;
import shared.Response;

import java.io.*;
import java.net.*;
import java.util.concurrent.*;
import java.util.*;

/**
 * Il client supporta sia la modalità interattiva (run), sia
 * API programmatiche per test (connect, register, login, etc.).
 */
public class CROSSClient {
    private final String host;
    private final int port;
    private final int timeoutMillis;
    private final int udpPort;
    private final CommandHandler handler = new CommandHandler();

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

    /**
     * Apre connessioni TCP/UDP e prepara gli stream.
     */
    public void connect() throws IOException {
        tcpSocket = new Socket(host, port);
        tcpSocket.setSoTimeout(timeoutMillis);
        inTcp = new BufferedReader(new InputStreamReader(tcpSocket.getInputStream(), "UTF-8"));
        outTcp = new BufferedWriter(new OutputStreamWriter(tcpSocket.getOutputStream(), "UTF-8"));
        // UDP per notifiche
        udpSocket = new DatagramSocket(udpPort);
        keepListeningUdp = true;
        udpListener = Executors.newSingleThreadExecutor();
        udpListener.submit(this::listenUdp);
    }

    /**
     * Chiude connessioni e thread.
     */
    public void close() {
        keepListeningUdp = false;
        if (udpSocket != null && !udpSocket.isClosed()) udpSocket.close();
        if (udpListener != null) udpListener.shutdownNow();
        try {
            if (tcpSocket != null) tcpSocket.close();
        } catch (IOException ignored) {}
    }

    /**
     * Invio di un Request e attesa di Response.
     */
    private synchronized Response sendRequest(Request req) throws IOException {
        outTcp.write(JsonUtils.toJson(req));
        outTcp.newLine();
        outTcp.flush();
        String respJson = inTcp.readLine();
        if (respJson == null) throw new IOException("Server closed connection");
        return JsonUtils.fromJson(respJson, Response.class);
    }

    // ==================== Metodi programmatici ====================

    public Response register(String username, String password) throws IOException {
        Map<String,Object> vals = new HashMap<>();
        vals.put("username", username);
        vals.put("password", password);
        return sendRequest(new Request("register", vals));
    }

    public Response updateCredentials(String username, String oldPwd, String newPwd) throws IOException {
        Map<String,Object> vals = new HashMap<>();
        vals.put("username", username);
        vals.put("old_password", oldPwd);
        vals.put("new_password", newPwd);
        return sendRequest(new Request("updateCredentials", vals));
    }

    public Response login(String username, String password) throws IOException {
        Map<String,Object> vals = new HashMap<>();
        vals.put("username", username);
        vals.put("password", password);
        vals.put("udpAddress", InetAddress.getLocalHost().getHostAddress());
        vals.put("udpPort", udpPort);
        return sendRequest(new Request("login", vals));
    }

    public Response logout(String username) throws IOException {
        return sendRequest(new Request("logout", Map.of("username", username)));
    }

    public Response insertLimitOrder(String type, int size, int price) throws IOException {
        Map<String,Object> vals = new HashMap<>();
        vals.put("type", type);
        vals.put("size", size);
        vals.put("price", price);
        return sendRequest(new Request("insertLimitOrder", vals));
    }

    public Response insertMarketOrder(String type, int size) throws IOException {
        return sendRequest(new Request("insertMarketOrder", Map.of("type", type, "size", size)));
    }

    public Response insertStopOrder(String type, int size, int price) throws IOException {
        Map<String,Object> vals = new HashMap<>();
        vals.put("type", type);
        vals.put("size", size);
        vals.put("price", price);
        return sendRequest(new Request("insertStopOrder", vals));
    }

    public Response cancelOrder(long orderId) throws IOException {
        return sendRequest(new Request("cancelOrder", Map.of("orderId", orderId)));
    }

    public Response getPriceHistory(String month) throws IOException {
        return sendRequest(new Request("getPriceHistory", Map.of("month", month)));
    }

    // =================================================================

    /**
     * Modalità interattiva: CLI + notifiche UDP.
     */
    public void run() {
        handler.printWelcome();
        try {
            connect();
            while (true) {
                String line = handler.readCommand();
                if (line == null) break;
                Request req = handler.parse(line);
                if (req == null) continue;
                if ("exit".equals(req.getOperation())) break;
                Response resp = sendRequest(req);
                handler.printResponse(resp);
            }
        } catch (IOException e) {
            System.err.println("Communication error: " + e.getMessage());
        } finally {
            close();
        }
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
}