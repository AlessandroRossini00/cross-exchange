// server/CROSSServer.java
package server;

import server.core.ExchangeMatching;
import server.core.LimitOrderBook;
import server.core.order.LimitOrder;
import server.core.order.MarketOrder;
import server.core.order.OrderType;
import server.core.order.StopOrder;
import server.core.Trade;
import server.core.StopOrderBook;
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
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * CROSSServer: coordina UserStore, OrderStore, LimitOrderBook,
 * StopOrderBook, ExchangeMatching, TcpServer e UdpNotifier.
 * Gestisce sessioni TCP e tutte le operazioni JSON.
 */
public class CROSSServer {
    private final ExchangeMatching exchangeMatching;
    private final LimitOrderBook limitBook;
    private final StopOrderBook stopBook;
    private final UserStore userStore;
    private final OrderStore orderStore;
    private final TcpServer tcpServer;
    private final UdpNotifier notifier;

    // Associazione Socket ↔ username (sessione)
    private final Map<Socket, String> sessionUser = new ConcurrentHashMap<>();

    // Ultimo prezzo di mercato
    private volatile int lastExecutionPrice = 0;

    public CROSSServer(ExchangeMatching exchangeMatching,
                       LimitOrderBook limitBook,
                       OrderStore orderStore,
                       UserStore userStore,
                       TcpServer tcpServer,
                       UdpNotifier notifier) {
        this.exchangeMatching = exchangeMatching;
        this.limitBook = limitBook;
        this.stopBook = new StopOrderBook(exchangeMatching, orderStore, userStore, notifier);
        this.orderStore = orderStore;
        this.userStore = userStore;
        this.tcpServer = tcpServer;
        this.notifier = notifier;

        this.tcpServer.setRequestHandler(new TcpServer.RequestHandler() {
            @Override
            public void handle(Socket client, Request req, BufferedWriter out) throws IOException {
                System.out.println("[DEBUG] handleRequest chiamato: " + req.getOperation());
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

    private void cleanupConnection(Socket client) {
        String username = sessionUser.remove(client);
        if (username != null) {
            userStore.logoutUser(username);
            System.out.println("Utente '" + username + "' disconnesso (logout automatico).");
        }
    }

    private void handleRequest(Socket client,
                            Request req,
                            BufferedWriter out) throws IOException {
        String op = req.getOperation();
        Map<String,Object> vals = req.getValues();

        // Gestione speciale per updateCredentials → ammesso solo se NON loggati
        if ("updateCredentials".equals(op)) {
            String username = (String) vals.get("username");
            if (username != null && userStore.isLoggedIn(username)) {
                sendResponse(out, new Response(104, "user currently logged in", null));
                return;
            }
            // Passa pure se non loggato
        } else if (!"register".equals(op) && !"login".equals(op)) {
            // Per tutte le altre operazioni serve sessione attiva
            String user = sessionUser.get(client);
            if (user == null) {
                sendResponse(out, new Response(101, "user not logged in", null));
                return;
            }
        }

        switch (op) {
            case "register":           handleRegister(vals, out); break;
            case "login":              handleLogin(client, vals, out); break;
            case "logout":             handleLogout(client, vals, out); break;
            case "updateCredentials":  handleUpdateCredentials(vals, out); break;
            case "insertLimitOrder":   handleInsertLimitOrder(client, vals, out); break;
            case "insertMarketOrder":  handleInsertMarketOrder(client, vals, out); break;
            case "insertStopOrder":    handleInsertStopOrder(client, vals, out); break;
            case "cancelOrder":        handleCancelOrder(client, vals, out); break;
            case "getPriceHistory":    handleGetPriceHistory(vals, out); break;
            default:
                sendResponse(out, new Response(1, "Unknown operation: " + op, null));
        }
    }

    private void handleRegister(Map<String,Object> vals, BufferedWriter out) throws IOException {
        String username = (String) vals.get("username");
        String password = (String) vals.get("password");
        boolean ok = userStore.registerUser(username, password);
        Response resp;
        if (ok) {
            resp = new Response(100, "", null);
        } else if (password == null || password.isEmpty()) {
            resp = new Response(101, "invalid password", null);
        } else {
            resp = new Response(102, "username not available", null);
        }
        sendResponse(out, resp);
    }

    private void handleLogin(Socket client, Map<String,Object> vals, BufferedWriter out) throws IOException {
        String username = (String) vals.get("username");
        String password = (String) vals.get("password");

        String udpAddress;
        int udpPort;

        try {
            udpAddress = (String) vals.get("udpAddress");
            Object portObj = vals.get("udpPort");
            if (portObj instanceof Number) {
                udpPort = ((Number) portObj).intValue();
            } else {
                throw new IllegalArgumentException("udpPort is not a number");
            }

            if (udpAddress == null || udpPort <= 0) {
                throw new IllegalArgumentException("Invalid UDP info");
            }
        } catch (Exception e) {
            System.err.println("Errore parsing UDP login: " + e.getMessage());
            sendResponse(out, new Response(103, "invalid or missing UDP info", null));
            return;
        }

        int code = userStore.loginUser(username, password, udpAddress, udpPort);
        System.out.println("Registrato UDP: username=" + username + " → " + udpAddress + ":" + udpPort);
        Response resp;
        if (code == 100) {
            sessionUser.put(client, username);
            resp = new Response(100, "", null);
        } else if (code == 101) {
            resp = new Response(101, "username/password mismatch or nonexistent", null);
        } else if (code == 102) {
            resp = new Response(102, "user already logged in", null);
        } else {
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
        OrderType type = ((String) vals.get("type")).equalsIgnoreCase("bid") ? OrderType.BID : OrderType.ASK;
        int size  = ((Number) vals.get("size")).intValue();
        int price = ((Number) vals.get("price")).intValue();
        LimitOrder order = new LimitOrder(username, type, size, price);
        List<Trade> trades = exchangeMatching.matchLimitOrder(order);
        if (trades.isEmpty()) {
            limitBook.add(order);
        } else {
            orderStore.appendExecutedOrder(trades);
            notifier.notifyMultiple(trades, "limit");
            lastExecutionPrice = exchangeMatching.getLastMatchedPrice();
            stopBook.activate(lastExecutionPrice);
        }
        sendResponse(out, new Response(100, "", Map.of("orderId", order.getId())));
    }

    private void handleInsertMarketOrder(Socket client, Map<String,Object> vals, BufferedWriter out) throws IOException {
        String username = sessionUser.get(client);
        OrderType type = ((String) vals.get("type")).equalsIgnoreCase("bid") ? OrderType.BID : OrderType.ASK;
        int size = ((Number) vals.get("size")).intValue();
        MarketOrder mkt = new MarketOrder(username, type, size);
        List<Trade> trades = exchangeMatching.matchMarketOrder(mkt);
        if (trades.isEmpty()) {
            sendResponse(out, new Response(-1, "market order could not be executed", null));
            return;
        }
        orderStore.appendExecutedOrder(trades);
        notifier.notifyMultiple(trades, "market");
        lastExecutionPrice = exchangeMatching.getLastMatchedPrice();
        stopBook.activate(lastExecutionPrice);
        sendResponse(out, new Response(100, "", Map.of("orderId", mkt.getId())));
    }

    private void handleInsertStopOrder(Socket client, Map<String,Object> vals, BufferedWriter out) throws IOException {
        String username = sessionUser.get(client);
        OrderType type = ((String) vals.get("type")).equalsIgnoreCase("bid") ? OrderType.BID : OrderType.ASK;
        int size = ((Number) vals.get("size")).intValue();
        int stopPrice = ((Number) vals.get("price")).intValue();
        StopOrder so = new StopOrder(username, type, size, stopPrice);
        stopBook.add(so);
        sendResponse(out, new Response(100, "", Map.of("orderId", so.getId())));
    }

    private void handleCancelOrder(Socket client, Map<String,Object> vals,BufferedWriter out) throws IOException {
        String username = sessionUser.get(client);
        long id = ((Number) vals.get("orderId")).longValue();
        boolean removed = stopBook.cancel(id, username) || limitBook.cancel(id, username);
        sendResponse(out, new Response(removed ? 100 : 101,
                                      removed ? "" : "order does not exist or cannot be canceled",
                                      null));
    }

    private void handleGetPriceHistory(Map<String,Object> vals, BufferedWriter out) throws IOException {
        String monthStr = (String) vals.get("month");
        int month = Integer.parseInt(monthStr.substring(0,2));
        int year  = Integer.parseInt(monthStr.substring(2));
        var hist = orderStore.getPriceHistory(year, month);
        sendResponse(out, new Response(100, "", hist));
    }

    private void sendResponse(BufferedWriter out, Response resp) throws IOException {
        try {
            String json = JsonUtils.toJson(resp);
            out.write(json);
            out.newLine();
            out.flush();
            System.out.println("[RESPONSE] " + json);
        } catch (IOException e) {
            System.err.println("[ERRORE] Invio risposta fallito: " + e.getMessage());
            throw e;
        }
    }
}