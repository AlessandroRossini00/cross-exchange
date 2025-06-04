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
    private final ExecutorService pool;
    private RequestHandler handler;
    private CleanupHandler cleanupHandler;  // nuovo

    public TcpServer(int port, int threadPoolSize) {
        this.port = port;
        this.pool = Executors.newFixedThreadPool(threadPoolSize);
    }

    public void setRequestHandler(RequestHandler handler) {
        this.handler = handler;
    }

    /** Imposta il callback che verrà chiamato nel finally di handleClient */
    public void setCleanupHandler(CleanupHandler cleanupHandler) {
        this.cleanupHandler = cleanupHandler;
    }

    public void start() {
        try (ServerSocket serverSocket = new ServerSocket(port)) {
            System.out.println("TcpServer listening on port " + port);
            while (true) {
                Socket client = serverSocket.accept();
                pool.submit(() -> handleClient(client));
            }
        } catch (IOException e) {
            System.err.println("TcpServer error: " + e.getMessage());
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
                handler.handle(client, req, out);
            }
        } catch (IOException e) {
            // Se si verifica un errore di I/O (compresa la chiusura inattesa), arriva qui
            System.err.println("Client connection closed or error: " + e.getMessage());
        } finally {
            // Alla fine della connessione (normale o per errore), chiamiamo il cleanupHandler
            if (cleanupHandler != null) {
                cleanupHandler.cleanup(client);
            }
            try {
                client.close();
            } catch (IOException ignored) {}
        }
    }
}
