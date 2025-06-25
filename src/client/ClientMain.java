// client/ClientMain.java
package client;

import java.io.FileInputStream;
import java.io.IOException;
import java.util.Properties;

/*
 * Carica la configurazione da file, crea un'istanza di CROSSClient
 * e avvia l'interfaccia a riga di comando (CLI).
 * La configurazione deve essere presente in: config/client.properties
 */
public class ClientMain {

    public static void main(String[] args) {
        Properties props = new Properties();

        // Caricamento configurazione client da file
        try (FileInputStream fis = new FileInputStream("config/client.properties")) {
            props.load(fis);
        } catch (IOException e) {
            System.err.println("Non posso caricare config/client.properties: " + e.getMessage());
            System.exit(1);
        }

        // Estrazione dei parametri con valori di default
        String host = props.getProperty("host", "localhost");
        int port = Integer.parseInt(props.getProperty("port", "5000"));
        int timeoutMillis = Integer.parseInt(props.getProperty("timeoutMillis", "5000"));
        int udpPort = Integer.parseInt(props.getProperty("udpPort", "6000"));

        // Istanziazione del client con i parametri letti da file
        CROSSClient client = new CROSSClient(host, port, timeoutMillis, udpPort);

        // Avvio dell’interfaccia a riga di comando
        client.runCli();
    }
}
