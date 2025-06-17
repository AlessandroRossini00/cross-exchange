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
 * Server TCP multithreaded con thread pool.
 * Ogni linea ricevuta la interpreta come JSON Request e la passa al handler.
 * Quando la connessione termina, invoca il cleanupHandler (se non nullo).
 */
public class TcpServer {
    public interface RequestHandler {
        void handle(Socket client, Request req, BufferedWriter out) throws IOException;
    }

    public interface CleanupHandler {
        void cleanup(Socket client);
    }

     private final int port;
    private final int poolSize;
    private volatile boolean running = false;

    private ServerSocket serverSocket;
    private ExecutorService pool;

    private RequestHandler requestHandler;
    private CleanupHandler cleanupHandler;

    public TcpServer(int port, int poolSize) {
        this.port = port;
        this.poolSize = poolSize;
    }

    public void setRequestHandler(RequestHandler h) {
        this.requestHandler = h;
    }
    public void setCleanupHandler(CleanupHandler h) {
        this.cleanupHandler = h;
    }

    /** Avvia il listener TCP e il thread‐pool */
    public void start() {
        running = true;
        pool = Executors.newFixedThreadPool(poolSize);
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
            stop();  // in caso di eccezione fuori dal loop
        }
    }

    private void handleClient(Socket client) {
        try(
             BufferedReader in = new BufferedReader(new InputStreamReader(client.getInputStream(), "UTF-8"));
            BufferedWriter out = new BufferedWriter(new OutputStreamWriter(client.getOutputStream(), "UTF-8"))
        ) {
            String line;
            while ((line = in.readLine()) != null) {
                Request req = JsonUtils.fromJson(line, Request.class);
                requestHandler.handle(client, req, out);
            }
        } catch (IOException e) {
            // Se si verifica un errore di I/O (compresa la chiusura inattesa), arriva qui
            System.err.println("Client connection closed or error: " + e.getMessage());
        } finally {
            if (cleanupHandler != null) {
                cleanupHandler.cleanup(client);
            }
            try { client.close(); } catch (IOException ignored) {}
        }
    }

    /** Ferma il server: chiude la ServerSocket e fa shutdown del pool */
    public void stop() {
        running = false;
        // chiudo subito il listener per uscire dal accept()
        if (serverSocket != null && !serverSocket.isClosed()) {
            try { serverSocket.close(); }
            catch (IOException e) { /* log se serve */ }
        }
        if (pool != null && !pool.isShutdown()) {
            pool.shutdown();
        }
    }
}
