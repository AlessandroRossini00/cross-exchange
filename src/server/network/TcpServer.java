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
 * Gestisce connessioni TCP in parallelo usando un pool di thread.
 * Riceve richieste JSON (Request), e invoca un handler esterno per elaborarle.
 * Ogni riga rappresenta una richiesta.
 */
public class TcpServer {
     // Interfaccia per gestire ogni richiesta in arrivo (iniettata dall'esterno)
    public interface RequestHandler {
        void handle(Socket client, Request req, BufferedWriter out) throws IOException;
    }

    // Interfaccia per la pulizia quando una connessione viene chiusa
    public interface CleanupHandler {
        void cleanup(Socket client);
    }

    private final int port;
    private final ExecutorService pool;
    private volatile boolean running = false;
    private ServerSocket serverSocket;
    private RequestHandler requestHandler;
    private CleanupHandler cleanupHandler;

    /**
     * riceve un ExecutorService esterno per flessibilità di configurazione.
     */
    public TcpServer(int port, ExecutorService executor) {
        this.port = port;
        this.pool = executor;
    }

    /** Assegna l'handler di richiesta esterno */
    public void setRequestHandler(RequestHandler h) {
        this.requestHandler = h;
    }

    /** Assegna l'handler di pulizia esterno */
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
                pool.submit(new Runnable() {
                    @Override
                    public void run() {
                        handleClient(client);
                    }
                });
            }
        } catch (IOException e) {
            if (running) {
                System.err.println("TcpServer errore: " + e.getMessage());
            }
        } finally {
            stop(); // per chiusura forzata
        }
    }

       
    /**
     * Gestisce la comunicazione con un singolo client TCP.
     * Riceve richieste linea per linea (formato JSON) e invoca l'handler.
     */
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
            System.err.println("Client connessione chiusa o errore: " + e.getMessage());
        } finally {
            if (cleanupHandler != null) {
                cleanupHandler.cleanup(client);
            }
            try { 
                client.close(); 
            } catch (IOException ignored) {
                // Ignorato: perché il client è comunque disconnesso
            }
        }
    }

    /**
     * Ferma il server: chiude il socket TCP e arresta il pool di thread.
     */
    public void stop() {
        running = false;
        if (serverSocket != null && !serverSocket.isClosed()) {
            try { 
                serverSocket.close(); 
            } catch (IOException ignored) {
                // Ignorato: errore di chiusura del listener TCP non blocca l'arresto
            }
        }
        if (!pool.isShutdown()) {
            pool.shutdown();
        }
    }
}
