// server/network/TcpServer.java
package server.network;

import shared.JsonUtils;
import shared.Request;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Server TCP multithreaded con supporto a thread pool configurabile.
 * Ogni connessione viene gestita da un thread, e ogni riga è un Request JSON.
 */
public class TcpServer {
    public interface RequestHandler {
        void handle(Socket client, Request req, BufferedWriter out) throws IOException;
    }

    public interface CleanupHandler {
        void cleanup(Socket client);
    }

    private final int port;
    private final ExecutorService pool;
    private volatile boolean running = false;

    private ServerSocket serverSocket;
    private RequestHandler requestHandler;
    private CleanupHandler cleanupHandler;

    // Costruttore consigliato: ExecutorService esterno
    public TcpServer(int port, ExecutorService executor) {
        this.port = port;
        this.pool = executor;
    }

    public void setRequestHandler(RequestHandler h) {
        this.requestHandler = h;
    }

    public void setCleanupHandler(CleanupHandler h) {
        this.cleanupHandler = h;
    }

    /** Avvia il listener TCP e gestisce le connessioni */
    public void start() {
        running = true;
        try {
            serverSocket = new ServerSocket(port);
            while (running) {
                Socket client = serverSocket.accept();
                pool.submit(() -> handleClient(client));
            }
        } catch (IOException e) {
            if (running) {
                System.err.println("TcpServer error: " + e.getMessage());
            }
        } finally {
            stop(); // per chiusura forzata
        }
    }

    private void handleClient(Socket client) {
        try (
            BufferedReader in = new BufferedReader(new InputStreamReader(client.getInputStream(), "UTF-8"));
            BufferedWriter out = new BufferedWriter(new OutputStreamWriter(client.getOutputStream(), "UTF-8"))
        ) {
            String line;
            while ((line = in.readLine()) != null) {
                Request req = JsonUtils.fromJson(line, Request.class);
                requestHandler.handle(client, req, out);
            }
        } catch (IOException e) {
            System.err.println("Client connection closed or error: " + e.getMessage());
        } finally {
            if (cleanupHandler != null) {
                cleanupHandler.cleanup(client);
            }
            try { client.close(); } catch (IOException ignored) {}
        }
    }

    /** Ferma il server e chiude il pool */
    public void stop() {
        running = false;
        if (serverSocket != null && !serverSocket.isClosed()) {
            try { serverSocket.close(); } catch (IOException ignored) {}
        }
        if (!pool.isShutdown()) {
            pool.shutdown();
        }
    }
}
