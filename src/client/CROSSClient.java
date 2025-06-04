package client;

import shared.JsonUtils;
import shared.Request;
import shared.Response;

import java.io.*;
import java.net.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import java.util.List;
import java.util.Map;

/**
 * Il client invia comandi via TCP e ascolta notifiche UDP in un thread dedicato.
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
    private volatile boolean keepListeningUdp = true;

    public CROSSClient(String host, int port, int timeoutMillis, int udpPort) {
        this.host = host;
        this.port = port;
        this.timeoutMillis = timeoutMillis;
        this.udpPort = udpPort;
    }

    public void run() {
        handler.printWelcome();
        try {
            tcpSocket = new Socket(host, port);
            tcpSocket.setSoTimeout(timeoutMillis);
            inTcp = new BufferedReader(new InputStreamReader(tcpSocket.getInputStream(), "UTF-8"));
            outTcp = new BufferedWriter(new OutputStreamWriter(tcpSocket.getOutputStream(), "UTF-8"));

            // Apro socket UDP per notifiche
            udpSocket = new DatagramSocket(udpPort);
            ExecutorService udpListener = Executors.newSingleThreadExecutor();
            udpListener.submit(this::listenUdp);

            while (true) {
                String line = handler.readCommand();
                if (line == null) break;
                Request req = handler.parse(line);
                if (req == null) continue;
                if ("exit".equals(req.getOperation())) {
                    System.out.println("Closing client...");
                    break;
                }
                // Se è login, aggiungo udpAddress e udpPort
                if ("login".equals(req.getOperation())) {
                    req.getValues().put("udpAddress", InetAddress.getLocalHost().getHostAddress());
                    req.getValues().put("udpPort", udpPort);
                }

                outTcp.write(JsonUtils.toJson(req));
                outTcp.newLine();
                outTcp.flush();

                try {
                    String respJson = inTcp.readLine();
                    if (respJson == null) {
                        System.out.println("Server closed connection.");
                        break;
                    }
                    Response resp = JsonUtils.fromJson(respJson, Response.class);
                    handler.printResponse(resp);
                } catch (SocketTimeoutException e) {
                    System.out.println("Timeout waiting for server response.");
                }
            }

            keepListeningUdp = false;
            udpSocket.close();
            tcpSocket.close();
        } catch (IOException e) {
            System.err.println("Communication error: " + e.getMessage());
        }
    }

    private void listenUdp() {
        byte[] buf = new byte[4096];
        while (keepListeningUdp) {
            DatagramPacket packet = new DatagramPacket(buf, buf.length);
            try {
                udpSocket.receive(packet);
                String json = new String(packet.getData(), 0, packet.getLength(), "UTF-8");
                System.out.println("\n=== NOTIFICA UDP ===");
                // Verifico se è uno StopOrder fallito (trades = [])
                Map<?,?> obj = JsonUtils.fromJson(json, Map.class);
                String notifType = (String) obj.get("notification");
                if ("closedTrades".equals(notifType)) {
                    List<?> trades = (List<?>) obj.get("trades");
                    if (trades.isEmpty()) {
                        System.out.println("StopOrder not executed (no opposite orders).");
                    } else {
                        System.out.println("Trade executed: " + trades);
                    }
                } else {
                    System.out.println(json);
                }
                System.out.print("> ");
            } catch (IOException e) {
                if (keepListeningUdp) {
                    System.err.println("UDP error: " + e.getMessage());
                }
            }
        }
    }
}