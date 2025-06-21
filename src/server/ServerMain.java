// server/ServerMain.java
package server;

import server.core.ExchangeMatching;
import server.core.LimitOrderBook;
import server.network.TcpServer;
import server.network.UdpNotifier;
import server.persistence.OrderStore;
import server.persistence.UserStore;

import java.io.File;
import java.io.FileReader;
import java.io.IOException;
import java.util.Properties;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Entry point del server. Carica la config, inizializza componenti e avvia CROSSServer.
 */
public class ServerMain {
    public static void main(String[] args) {
        // 1) Carico configurazione
        Properties props = new Properties();
        File configFile = new File("config/server.properties");
        try (FileReader reader = new FileReader(configFile)) {
            props.load(reader);
        } catch (IOException e) {
            System.err.println("Impossibile caricare config/server.properties: " + e.getMessage());
            System.exit(1);
        }

        int tcpPort          = Integer.parseInt(props.getProperty("tcpPort", "5000"));
        int threadPoolSize   = Integer.parseInt(props.getProperty("threadPoolSize", "10"));
        int persistInterval  = Integer.parseInt(props.getProperty("persistIntervalMinutes", "5"));

        // 2) Inizializzo store e carico dati da disco
        UserStore userStore   = new UserStore();
        userStore.loadUsers();

        OrderStore orderStore = new OrderStore();
        orderStore.loadHistory();

        // 3) Creo LimitOrderBook e motore di matching
        LimitOrderBook limitBook = new LimitOrderBook();
        ExchangeMatching exchangeMatching = new ExchangeMatching(limitBook);

        // 4) Configuro servizi di rete
        TcpServer tcpServer = new TcpServer(tcpPort, Executors.newFixedThreadPool(threadPoolSize));
        UdpNotifier udpNotifier = new UdpNotifier(userStore);

        // 5) Creo e avvio CROSSServer
        CROSSServer server = new CROSSServer(
            exchangeMatching,
            limitBook,
            orderStore,
            userStore,
            tcpServer,
            udpNotifier
        );

        // 6) Scheduling persistenza periodica
        ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();
        scheduler.scheduleAtFixedRate(() -> {
            try {
                userStore.saveUsers();
                orderStore.saveHistory();
            } catch (Exception e) {
                System.err.println("Errore persistenza: " + e.getMessage());
            }
        }, persistInterval, persistInterval, TimeUnit.MINUTES);

        // 7) Shutdown hook per chiusura pulita
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            System.out.println("Shutting down server...");
            // Ferma il server TCP
            tcpServer.stop();
            // Ferma il scheduler
            scheduler.shutdown();
            try {
                if (!scheduler.awaitTermination(10, TimeUnit.SECONDS)) {
                    System.err.println("Scheduler non terminato in tempo");
                }
                // Persistenza finale
                userStore.saveUsers();
                orderStore.saveHistory();
            } catch (Exception e) {
                System.err.println("Errore during shutdown: " + e.getMessage());
            }
        }));

        // 8) Avvio il listener TCP (bloccante)
        System.out.println("Avvio CROSSServer (TCP port " + tcpPort + ")");
        server.start();
    }
}
