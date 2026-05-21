# Relazione Progetto CROSS

## Scelte Progettuali

### Order

E' stata definita una classe astratta `Order`, con tre sottotipi principali:

- `LimitOrder`
- `MarketOrder`
- `StopOrder`

Ogni ordine include anche il campo `ownerUsername`, che identifica in modo univoco il creatore dell'ordine, oltre a tutti gli attributi richiesti dalla specifica del progetto.

La cancellazione e' permessa solo se l'ordine e' stato effettivamente emesso dallo stesso utente loggato.

### Order Book

E' stata definita un'interfaccia `OrderBook<O>` con due implementazioni distinte:

- `LimitOrderBook`
- `StopOrderBook`

Questo separa la logica di gestione.

### Trade

E' stata introdotta una classe `Trade` per rappresentare in modo strutturato un'esecuzione avvenuta tra due ordini (matching tra un ordine bid e uno ask).

## Schema Generale dei Thread

### Lato Server

- **Main Thread (`ServerMain`)**: carica la configurazione da file, crea tutti i componenti (store, book, notifier, server) e avvia il `CROSSServer`.
- **Thread TCP Listener (`TcpServer`)**: resta in ascolto (`accept()`) su una porta configurata, accettando nuove connessioni TCP.
- **Thread Pool TCP (`ExecutorService`)**: ogni nuova connessione accettata viene gestita da un thread del pool.
- **Thread Persistenza Periodica (`ScheduledExecutorService`)**: salva periodicamente lo stato persistente su file JSON (`users.json`, `orders.json`).
- **Thread UDP Notifier (interno a `UdpNotifier`)**: per ogni messaggio UDP da inviare, viene creato un `DatagramSocket` per spedire la notifica asincrona al client.

### Lato Client

- **Main Thread (`ClientMain`)**: legge la configurazione (`client.properties`), istanzia `CROSSClient` e avvia l'interfaccia CLI.
- **CLI Thread (`runCli`)**: legge i comandi da riga di comando, costruisce richieste JSON e interagisce via TCP con il server.
- **Thread UDP Listener (`ExecutorService`)**: thread singolo dedicato all'ascolto continuo sulla porta UDP specificata. Quando riceve una notifica dal server, stampa il messaggio in console (senza bloccare il CLI).

## Strutture Dati

### Lato Server

#### LimitOrderBook

- `TreeMap<Integer, Deque<LimitOrder>> bids`: ordini BID ordinati per prezzo decrescente. La `Deque` (`ArrayDeque`) mantiene l'ordine FIFO a parita' di prezzo.
- `TreeMap<Integer, Deque<LimitOrder>> asks`: ordini ASK ordinati per prezzo crescente. Anche qui, la `Deque` mantiene la priorita' temporale.

#### StopOrderBook

- `TreeMap<Integer, Deque<StopOrder>> bids`: ordini STOP BID, ordinati per `stopPrice` crescente.
- `TreeMap<Integer, Deque<StopOrder>> asks`: ordini STOP ASK, ordinati per `stopPrice` crescente.

#### UserStore

- `HashMap<String, User> users`: mappa `username => User`, per accesso efficiente agli utenti registrati.

#### OrderStore

- `ArrayList<Trade> trades`: lista cronologica dei trade eseguiti.
- `TreeMap<Integer, List<Trade>> dayTradesMap`: mappa giorno del mese -> lista di trade, usata temporaneamente in `getPriceHistory`.

#### CROSSServer

- `ConcurrentHashMap<Socket, String> sessionUser`: mappa socket client -> username loggato, per tracciare le sessioni attive.

#### UdpNotifier

- `HashSet<String> seen`: evita duplicati durante l'invio di notifiche multiple agli utenti coinvolti nei trade.

### Lato Client

#### CROSSClient

- `HashMap<String, Object>`: struttura temporanea per costruire ogni richiesta JSON da inviare al server.
- `ArrayList<Map<String, Object>>`: usata per aggregare i dati ricevuti via UDP prima di mostrarli.

## Primitive di Sincronizzazione

- `synchronized`: in `UserStore`, `OrderStore`, `LimitOrderBook`, `StopOrderBook` per evitare race condition durante accesso/modifica a strutture condivise.
- `ReentrantLock`: usato in `StopOrderBook` per sezioni critiche (es. `activate()`) dove e' richiesto un controllo piu' granulare rispetto a `synchronized`.
- `ConcurrentHashMap`: utilizzata per `sessionUser` per consentire aggiornamenti simultanei da piu' thread TCP senza lock esterni.
- `volatile`:
  - `keepListeningUdp` (nel client): garantisce che, quando il client chiude la connessione, il thread listener venga correttamente interrotto.
  - `lastExecutionPrice` (nel server): aggiornato dopo ogni matching, usato per attivare `StopOrder`.

## Compilazione del Codice Sorgente

Posizionarsi nella directory principale del progetto (`CROSSProject`) e lanciare:

```bash
javac -cp lib/gson-2.10.1.jar -d bin src/**/*.java
```

Note:

- `-d bin`: specifica che i file `.class` compilati devono essere posizionati nella directory `bin/`.
- `-cp "lib/*"`: aggiunge tutti i JAR presenti nella cartella `lib/` (inclusa Gson) al classpath.
- `src/**/*.java`: specifica tutti i file `.java` all'interno delle sottocartelle di `src/`.

## Esecuzione

### Avvio del server

```bash
java -cp "lib/gson-2.10.1.jar:jar/server.jar" server.ServerMain
```

oppure

```bash
java -cp "bin:lib/*" server.ServerMain
```

### Avvio del client

```bash
java -cp "lib/gson-2.10.1.jar:jar/client.jar" client.ClientMain
```

oppure

```bash
java -cp "bin:lib/*" client.ClientMain
```

Su Windows usare `;` invece di `:` nel classpath.

## Sintassi dei Comandi CLI

```text
register <username> <password>
login <username> <password>
logout
updateCredentials <username> <old_password> <new_password>
insertLimitOrder <type> <size> <price>
insertMarketOrder <type> <size>
insertStopOrder <type> <size> <price>
cancelOrder <orderId>
getPriceHistory <MMYYYY>
exit
```

## Esempi

```text
> register alice 123
> login alice 123
> insertLimitOrder bid 10 120
> insertStopOrder ask 5 200
> getPriceHistory 062025
> logout alice
```

## Creazione JAR

```bash
jar cfe jar/server.jar server.ServerMain -C bin/ .
jar cfe jar/client.jar client.ClientMain -C bin/ .
```

Significato opzioni:

- `c`: create (crea un nuovo JAR)
- `f`: file (specifica il nome del file JAR da creare)
- `e`: entry point (indica la classe con il `main()` da eseguire)
- `-C bin .`: entra nella cartella `bin`, prende tutto il contenuto e lo inserisce nel JAR.
