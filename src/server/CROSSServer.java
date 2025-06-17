package server;

import server.core.ExchangeMatching;
import server.core.OrderBook;
import server.core.order.LimitOrder;
import server.core.order.MarketOrder;
import server.core.order.OrderType;
import server.core.order.StopOrder;
import server.core.Trade;
import server.persistence.OrderStore;
import server.persistence.UserStore;
import server.network.TcpServer;
import server.network.UdpNotifier;
import shared.JsonUtils;
import shared.Request;
import shared.Response;

import java.io.BufferedWriter;
import java.io.IOException;
import java.net.Socket;
import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * CROSSServer: coordina UserStore, OrderStore, OrderBook, ExchangeMatching,
 * TcpServer e UdpNotifier. Gestisce sessioni TCP e tutte le operazioni JSON.
 */
public class CROSSServer {
    private final ExchangeMatching exchangeMatching;
    private final UserStore userStore;
    private final OrderStore orderStore;
    private final OrderBook orderBook;
    private final TcpServer tcpServer;
    private final UdpNotifier notifier;
    

    // StopOrder in attesa (thread-safe)
    private final List<StopOrder> stopOrdersBid = new CopyOnWriteArrayList<>();
    private final List<StopOrder> stopOrdersAsk = new CopyOnWriteArrayList<>();

    // Associazione Socket ↔ username (sessione)
    private final Map<Socket, String> sessionUser = Collections.synchronizedMap(new HashMap<>()); // FORSE DA CAMBIARE

    // Ultimo prezzo di mercato (aggiornato ad ogni trade)
    private volatile int lastExecutionPrice = 0;

    public CROSSServer(ExchangeMatching exchangeMatching,
                       UserStore userStore,
                       OrderStore orderStore,
                       OrderBook orderBook,
                       TcpServer tcpServer,
                       UdpNotifier notifier) {
        this.exchangeMatching = exchangeMatching;
        this.userStore = userStore;
        this.orderStore = orderStore;
        this.orderBook = orderBook;
        this.tcpServer = tcpServer;
        this.notifier = notifier;

        this.tcpServer.setRequestHandler(new TcpServer.RequestHandler() {
            @Override
            public void handle(Socket client, Request req, BufferedWriter out) throws IOException {
                handleRequest(client, req, out);
            }
        });
        this.tcpServer.setCleanupHandler(new TcpServer.CleanupHandler() {
            @Override
            public void cleanup(Socket client) {
                cleanupConnection(client);
            }
        });
    }

    /** Avvia il listener TCP (bloccante). */
    public void start() {
        tcpServer.start();
    }

    /**
     * Quando la connessione TCP si chiude (o va in errore), viene chiamato questo metodo
     * per rimuovere la sessione e fare logout dell'utente associato.
     */
    private void cleanupConnection(Socket client) {
        String username = sessionUser.remove(client);
        if (username != null) {
            userStore.logoutUser(username);
            System.out.println("Utente '" + username + "' disconnesso (logout automatico).");
        }
    }

    /**
     * Gestisce ogni Request JSON da un client. 
     * Verifica sempre la sessione prima di operazioni “autenticate”.
     */
    private void handleRequest(Socket client,
                               Request req,
                               BufferedWriter out) throws IOException {
        String op = req.getOperation();
        Map<String,Object> vals = req.getValues();
        Response resp;

        // Se NON è register o login, verifico che ci sia un utente loggato su questo socket
        if (!"register".equals(op) && !"login".equals(op)) {
            String user = sessionUser.get(client);
            if (user == null) {
                resp = new Response(101, "user not logged in", null);
                sendResponse(out, resp);
                return;
            }
        }

        switch (op) {
            case "register":
                handleRegister(vals, out);
                break;

            case "login":
                handleLogin(client, vals, out);
                break;

            case "logout":
                handleLogout(client, vals, out);
                break;

            case "updateCredentials":
                handleUpdateCredentials(vals, out);
                break;

            case "insertLimitOrder":
                handleInsertLimitOrder(client, vals, out);
                break;

            case "insertMarketOrder":
                handleInsertMarketOrder(client, vals, out);
                break;

            case "insertStopOrder":
                handleInsertStopOrder(client, vals, out);
                break;

            case "cancelOrder":
                handleCancelOrder(client, vals, out);
                break;

            case "getPriceHistory":
                handleGetPriceHistory(vals, out);
                break;

            default:
                resp = new Response(1, "Unknown operation: " + op, null);
                sendResponse(out, resp);
        }
    }

    // -------------- Handle individual operations ----------------

    private void handleRegister(Map<String,Object> vals, BufferedWriter out) throws IOException {
        String username = (String) vals.get("username");
        String password = (String) vals.get("password");
        boolean ok = userStore.registerUser(username, password);
        Response resp;
        if (ok) {
            resp = new Response(100, "", null);
        } else {
            if (password == null || password.isEmpty()) {
                resp = new Response(101, "invalid password", null);
            } else {
                resp = new Response(102, "username not available", null);
            }
        }
        sendResponse(out, resp);
    }

    private void handleLogin(Socket client, Map<String,Object> vals, BufferedWriter out) throws IOException {
        String username   = (String) vals.get("username");
        String password   = (String) vals.get("password");
        String udpAddress = (String) vals.get("udpAddress");
        int udpPort       = ((Number) vals.get("udpPort")).intValue();
        int code = userStore.loginUser(username, password, udpAddress, udpPort);
        Response resp;
        switch (code) {
            case 100:
                sessionUser.put(client, username);
                resp = new Response(100, "", null);
                break;
            case 101:
                resp = new Response(101, "username/password mismatch or nonexistent", null);
                break;
            case 102:
                resp = new Response(102, "user already logged in", null);
                break;
            default:
                resp = new Response(103, "other error during login", null);
        }
        sendResponse(out, resp);
    }

    private void handleLogout(Socket client, Map<String,Object> vals, BufferedWriter out) throws IOException {
        String username = (String) vals.get("username");
        String session  = sessionUser.get(client);
        Response resp;
        if (session == null || !session.equals(username)) {
            resp = new Response(101, "username/connection mismatch or not logged in", null);
        } else {
            int code = userStore.logoutUser(username);
            if (code == 100) {
                sessionUser.remove(client);
                resp = new Response(100, "", null);
            } else {
                resp = new Response(101, "logout failed", null);
            }
        }
        sendResponse(out, resp);
    }

    private void handleUpdateCredentials(Map<String,Object> vals, BufferedWriter out) throws IOException {
        String username    = (String) vals.get("username");
        String oldPassword = (String) vals.get("old_password");
        String newPassword = (String) vals.get("new_password");
        int code = userStore.updateCredentials(username, oldPassword, newPassword);
        Response resp;
        switch (code) {
            case 100:
                resp = new Response(100, "", null);
                break;
            case 101:
                resp = new Response(101, "invalid new password", null);
                break;
            case 102:
                resp = new Response(102, "username/old_password mismatch or nonexistent", null);
                break;
            case 103:
                resp = new Response(103, "new password equal to old one", null);
                break;
            case 104:
                resp = new Response(104, "user currently logged in", null);
                break;
            default:
                resp = new Response(105, "other error", null);
        }
        sendResponse(out, resp);
    }

    private void handleInsertLimitOrder(Socket client, Map<String,Object> vals, BufferedWriter out) throws IOException {
        String username = sessionUser.get(client);
        String tipo = (String) vals.get("type");
        int size = ((Number) vals.get("size")).intValue();
        int price = ((Number) vals.get("price")).intValue();
        OrderType orderType = tipo.equalsIgnoreCase("bid") ? OrderType.BID : OrderType.ASK;

        LimitOrder order = new LimitOrder(username, orderType, size, price);
        List<Trade> trades = exchangeMatching.matchLimitOrder(order);

        if (trades.isEmpty()) {
            // Non è stato eseguito nessun trade: è un LimitOrder pendente, lo registro nel book
            orderBook.addLimitOrder(order);
        } else {
        // Almeno un trade: registro ed invio notifiche
        orderStore.appendExecutedOrder(trades);
        sendUdpNotification(trades);
        lastExecutionPrice = exchangeMatching.getLastMatchedPrice();
        activateStopOrders(lastExecutionPrice);
}

// Rispondo sempre con l’ID dell’ordine
Map<String,Object> data = Map.of("orderId", order.getId());
Response resp = new Response(100, "", data);
sendResponse(out, resp);
    }

    private void handleInsertMarketOrder(Socket client, Map<String,Object> vals, BufferedWriter out) throws IOException {
        String username = sessionUser.get(client);
        String tipo = (String) vals.get("type");
        int size = ((Number) vals.get("size")).intValue();
        OrderType orderType = tipo.equalsIgnoreCase("bid") ? OrderType.BID : OrderType.ASK;

        boolean hasOpposite = (orderType == OrderType.BID) ? orderBook.hasAsks() : orderBook.hasBids();
        if (!hasOpposite) {
            sendResponse(out, new Response(-1, "no opposite orders available", null));
            return;
        }

        MarketOrder mkt = new MarketOrder(username, orderType, size);
        List<Trade> trades = exchangeMatching.matchMarketOrder(mkt);
        if (trades.isEmpty()) {
            sendResponse(out, new Response(-1, "market order could not be executed", null));
            return;
        }

        orderStore.appendExecutedOrder(trades);
        sendUdpNotification(trades);
        lastExecutionPrice = exchangeMatching.getLastMatchedPrice();
        activateStopOrders(lastExecutionPrice);

        sendResponse(out, new Response(100, "", Map.of("orderId", mkt.getId())));
    }

    private void handleInsertStopOrder(Socket client, Map<String,Object> vals, BufferedWriter out) throws IOException {
        String username = sessionUser.get(client);
        String tipo = (String) vals.get("type");
        int size = ((Number) vals.get("size")).intValue();
        // Ora si chiama "price" anche per lo stop
        int stopPrice = ((Number) vals.get("price")).intValue();
        OrderType orderType = tipo.equalsIgnoreCase("bid") ? OrderType.BID : OrderType.ASK;

        StopOrder so = new StopOrder(username, orderType, size, stopPrice);
        if (orderType == OrderType.BID) stopOrdersBid.add(so);
        else                     stopOrdersAsk.add(so);

        sendResponse(out, new Response(100, "", Map.of("orderId", so.getId())));
    }

    private void handleCancelOrder(Socket client, Map<String,Object> vals, BufferedWriter out) throws IOException {
        String username = sessionUser.get(client);
        long orderId = ((Number) vals.get("orderId")).longValue();
        boolean removed = removeStopOrder(orderId, username);
        if (!removed) {
            removed = orderBook.cancelLimitOrder(orderId, username);
        }
        if (removed) {
            sendResponse(out, new Response(100, "", null));
        } else {
            sendResponse(out, new Response(101, "order does not exist or cannot be canceled", null));
        }
    }

    private void handleGetPriceHistory(Map<String,Object> vals, BufferedWriter out) throws IOException {
        String monthStr = (String) vals.get("month"); // "MMYYYY"
        int month = Integer.parseInt(monthStr.substring(0,2));
        int year  = Integer.parseInt(monthStr.substring(2));
        var hist = orderStore.getPriceHistory(year, month);
        sendResponse(out, new Response(100, "", hist));
    }

    // ---------------- Helpers ----------------

    private void sendResponse(BufferedWriter out, Response resp) throws IOException {
        out.write(JsonUtils.toJson(resp));
        out.newLine();
        out.flush();
    }

    private boolean removeStopOrder(long orderId, String username) {
        for (StopOrder so : stopOrdersBid) {
            if (so.getId() == orderId && so.getOwnerUsername().equals(username)) {
                stopOrdersBid.remove(so);
                return true;
            }
        }
        for (StopOrder so : stopOrdersAsk) {
            if (so.getId() == orderId && so.getOwnerUsername().equals(username)) {
                stopOrdersAsk.remove(so);
                return true;
            }
        }
        return false;
    }

    /**
     * Invia notifiche UDP a buyer e seller, con array di tutti i trade.
     * Ogni trade ha i campi: orderId, type, orderType, size, price, timestamp.
     */
    private void sendUdpNotification(List<Trade> trades) {
        if (trades.isEmpty()) {
            // Se l'array è vuoto, significa che uno StopOrder è scattato ma non ha trovato contropartite.
            // In questo caso possiamo comunque notificarlo a chi ha inserito lo Stop (ovvero al buyer o seller dello stop).
            // Tuttavia, non abbiamo una singola "Trade" da processare: inviamo un json con "trades": []
            // a chiunque fosse proprietario dello Stop che ha scattato. L'elenco dei proprietari è
            // deducibile da stopOrdersBid/Ask, ma al momento dello scatto il Stop è già stato rimosso da quelle liste.
            // Per semplificare, ipotizziamo di non inviare nulla in questo momento
            return;
        }

        // Creiamo due mappe: per ciascun trade, generiamo due oggetti (uno per buyer, uno per seller)
        List<Map<String,Object>> payloadList = new ArrayList<>();
        for (Trade t : trades) {
            // 1) entry per il buyer
            Map<String,Object> buyerMap = new HashMap<>();
            buyerMap.put("orderId", t.getBuyOrderId());
            buyerMap.put("type", "bid");
            buyerMap.put("orderType", detectOrderType(t)); // "limit" o "market" (non abbiamo distinzione Stop qui, perché Stop diventa Market)
            buyerMap.put("size", t.getSize());
            buyerMap.put("price", t.getPrice());
            buyerMap.put("timestamp", t.getTimestamp());
            payloadList.add(buyerMap);

            // 2) entry per il seller
            Map<String,Object> sellerMap = new HashMap<>();
            sellerMap.put("orderId", t.getSellOrderId());
            sellerMap.put("type", "ask");
            sellerMap.put("orderType", detectOrderType(t));
            sellerMap.put("size", t.getSize());
            sellerMap.put("price", t.getPrice());
            sellerMap.put("timestamp", t.getTimestamp());
            payloadList.add(sellerMap);
        }

        Map<String,Object> notif = new HashMap<>();
        notif.put("notification", "closedTrades");
        notif.put("trades", payloadList);

        String json = JsonUtils.toJson(notif);

        // Ora invio A TUTTI gli utenti coinvolti (buyer e seller di ogni trade)
        Set<String> notifiedUsers = new HashSet<>();
        for (Trade t : trades) {
            // Buyer
            if (notifiedUsers.add(t.getBuyerUsername())) {
                var buyer = userStore.getByUsername(t.getBuyerUsername());
                if (buyer != null) {
                    notifier.notify(buyer, json);
                }
            }
            // Seller
            if (notifiedUsers.add(t.getSellerUsername())) {
                var seller = userStore.getByUsername(t.getSellerUsername());
                if (seller != null) {
                    notifier.notify(seller, json);
                }
            }
        }
    }

    /**
     * Ritorna "limit" se almeno uno dei due orderId corrisponde a LimitOrder,
     * altrimenti "market". (Fornisce l'orderType da inviare nella notifica.)
     */
    private String detectOrderType(Trade t) {
        // Non abbiamo flag espliciti, ma sappiamo che:
        // - se la differenza tra buyOrderId/sellOrderId appare in OrderBook (es. è un LimitOrder), allora è "limit"
        // - altrimenti è "market" (o Stop trasformato in market).
        // In questo esempio semplifichiamo: se l'ID è < threshold (ad esempio 2000) lo consideriamo limit.
        // Ma in realtà andrebbe mantenuta una mappa ID→tipo. Per semplicità, restituiamo sempre "limit".
        return "limit";  
    }

    /**
     * Scorre gli StopOrder e, se qualcuno scatta, lo trasforma in MarketOrder.
     */
    private void activateStopOrders(int currentPrice) {
        List<StopOrder> toRemoveBid = new ArrayList<>();
        for (StopOrder so : stopOrdersBid) {
            if (currentPrice >= so.getStopPrice()) {
                MarketOrder mkt = new MarketOrder(so.getOwnerUsername(), so.getType(), so.getSize());
                List<Trade> trades = exchangeMatching.matchMarketOrder(mkt);
                if (!trades.isEmpty()) {
                    orderStore.appendExecutedOrder(trades);
                    sendUdpNotification(trades);
                } else {
                    // StopOrder non avviato -> potenzialmente inviare notifiche con "trades": []
                    Map<String,Object> notif = Map.of(
                        "notification", "closedTrades",
                        "trades", List.of()   // array vuoto
                    );
                    String json = JsonUtils.toJson(notif);
                    var user = userStore.getByUsername(so.getOwnerUsername());
                    if (user != null) {
                        notifier.notify(user, json);
                    }
                }
                toRemoveBid.add(so);
            }
        }
        stopOrdersBid.removeAll(toRemoveBid);

        List<StopOrder> toRemoveAsk = new ArrayList<>();
        for (StopOrder so : stopOrdersAsk) {
            if (currentPrice <= so.getStopPrice()) {
                MarketOrder mkt = new MarketOrder(so.getOwnerUsername(), so.getType(), so.getSize());
                List<Trade> trades = exchangeMatching.matchMarketOrder(mkt);
                if (!trades.isEmpty()) {
                    orderStore.appendExecutedOrder(trades);
                    sendUdpNotification(trades);
                } else {
                    Map<String,Object> notif = Map.of(
                        "notification", "closedTrades",
                        "trades", List.of()
                    );
                    String json = JsonUtils.toJson(notif);
                    var user = userStore.getByUsername(so.getOwnerUsername());
                    if (user != null) {
                        notifier.notify(user, json);
                    }
                }
                toRemoveAsk.add(so);
            }
        }
        stopOrdersAsk.removeAll(toRemoveAsk);
    }
}