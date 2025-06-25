// server/persistence/UserStore.java
package server.persistence;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import server.core.User;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.lang.reflect.Type;
import java.util.*;

/**
 * Gestisce utenti: register, login, logout, updateCredentials.
 */
public class UserStore {
    private static final String USER_FILE = "data/users.json";
    private final Gson gson = new GsonBuilder().setPrettyPrinting().create();
    private final Map<String, User> users = new HashMap<>();

    /** Carica gli utenti dal file JSON alla mappa in memoria */
    public void loadUsers() {
        File file = new File(USER_FILE);
        if (!file.exists()) return;
        try (FileReader reader = new FileReader(file)) {
            Type listType = new TypeToken<List<User>>() {}.getType();
            List<User> list = gson.fromJson(reader, listType);
            if (list != null) {
                for (User u : list) {
                    users.put(u.getUsername(), u);
                }
            }
            System.out.println("UserStore: caricati " + users.size() + " utenti.");
        } catch (IOException e) {
            System.err.println("Errore caricamento utenti: " + e.getMessage());
        }
    }

     /** Salva gli utenti da memoria al file JSON */
    public void saveUsers() {
        File dir = new File("data");
        if (!dir.exists()) dir.mkdirs();
        List<User> list = new ArrayList<>(users.values());
        try (FileWriter writer = new FileWriter(USER_FILE)) {
            gson.toJson(list, writer);
            System.out.println("UserStore: salvati " + list.size() + " utenti.");
        } catch (IOException e) {
            System.err.println("Errore salvataggio utenti: " + e.getMessage());
        }
    }

     /**
     * Registra un nuovo utente se:
     * username non esiste già
     * password non è nulla o vuota
     */
    public synchronized boolean registerUser(String username, String password) {
        if (username == null || username.isEmpty() ||
            password == null || password.isEmpty()) {
            return false;
        }
        if (users.containsKey(username)) 
            return false;
        User u = new User(username, password);
        users.put(username, u);
        return true;
    }

    /**
     * Login utente: controlla esistenza, password corretta, e stato loggato.
     * Aggiorna anche indirizzo e porta UDP.
     * Codici di ritorno:
     * 100 = OK
     * 101 = credenziali errate o utente non esistente
     * 102 = già loggato
     */
    public synchronized int loginUser(
        String username, String password,
        String udpAddress, int udpPort
    ) {
        User u = users.get(username);
        if (u == null) return 101;
        if (!u.getPassword().equals(password)) {
            return 101;
        }
        if (u.isLoggedIn()) 
            return 102;
        u.setLoggedIn(true);
        u.setUdpAddress(udpAddress);
        u.setUdpPort(udpPort);
        return 100;
    }

    /**
     * Logout utente. Solo se esiste e risulta loggato.
     * 100 = OK
     * 101 = utente non esiste o non loggato
     */
    public synchronized int logoutUser(String username) {
        User u = users.get(username);
        if (u == null || !u.isLoggedIn()) 
            return 101;
        u.setLoggedIn(false);
        return 100;
    }

    /**
     * Cambio password possibile solo se:
     * utente non è loggato
     * oldPassword è corretta
     * newPassword è diversa e non vuota
     * Codici di ritorno:
     * 100 = OK
     * 101 = newPassword non valida
     * 102 = utente non esiste o oldPassword errata
     * 103 = new uguale a old
     * 104 = utente loggato
     */
    public synchronized int updateCredentials(
        String username,
        String oldPassword,
        String newPassword
    ) {
        User u = users.get(username);
        if (newPassword == null || newPassword.isEmpty()) {
            return 101;
        }
        if (u == null) {
            return 102;
        }
        if (u.isLoggedIn()) {
            return 104;
        }
        if (!u.getPassword().equals(oldPassword)) {
            return 102;
        }
        if (oldPassword.equals(newPassword)) {
            return 103;
        }
        u.setPassword(newPassword);
        return 100;
    }

    public synchronized User getByUsername(String username) {
        return users.get(username);
    }

    public synchronized boolean isLoggedIn(String username) {
        User u = users.get(username);
        return u != null && u.isLoggedIn();
    }
}