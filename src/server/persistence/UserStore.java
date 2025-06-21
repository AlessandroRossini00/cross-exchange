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
 * Ora ritorna codici più precisi per login e change password.
 */
public class UserStore {
    private static final String USER_FILE = "data/users.json";
    private final Gson gson = new GsonBuilder().setPrettyPrinting().create();
    private final Map<String, User> users = new HashMap<>();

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

    /** Registra un nuovo utente se username univoco e password non vuota. */
    public synchronized boolean registerUser(String username, String password) {
        if (username == null || username.isEmpty() ||
            password == null || password.isEmpty()) {
            return false; // password non valida o username vuoto
        }
        if (users.containsKey(username)) return false; // username già preso
        User u = new User(username, password);
        users.put(username, u);
        return true;
    }

    /**
     * Effettua il login:
     * @return  100 = OK,
     *          101 = username/pw mismatch OR utente inesistente,
     *          102 = utente già loggato,
     *          103 = altri errori
     */
    public synchronized int loginUser(String username, String password,
                                      String udpAddress, int udpPort) {
        User u = users.get(username);
        if (u == null) return 101;               // utente inesistente
        if (!u.getPasswordHash().equals(User.hashPassword(password))) {
            return 101;                          // password sbagliata
        }
        if (u.isLoggedIn()) return 102;          // già loggato
        // OK: aggiorno stato e UDP info
        u.setLoggedIn(true);
        u.setUdpAddress(udpAddress);
        u.setUdpPort(udpPort);
        return 100;
    }

    /**
     * Effettua il logout:
     * @return  100 = OK,
     *          101 = utente inesistente o non loggato,
     *          102 = altri errori
     */
    public synchronized int logoutUser(String username) {
        User u = users.get(username);
        if (u == null || !u.isLoggedIn()) return 101;
        u.setLoggedIn(false);
        return 100;
    }

    /**
     * Aggiorna la password di un utente non loggato:
     * @return  100 = OK,
     *          101 = newPassword invalida (vuota),
     *          102 = utente inesistente o oldPassword sbagliata,
     *          103 = newPassword uguale a old,
     *          104 = utente attualmente loggato,
     *          105 = altro errore
     */
    public synchronized int updateCredentials(String username,
                                              String oldPassword,
                                              String newPassword) {
        User u = users.get(username);
        if (newPassword == null || newPassword.isEmpty()) {
            return 101;  // newPassword invalida
        }
        if (u == null) {
            return 102;  // utente non esiste
        }
        if (u.isLoggedIn()) {
            return 104;  // l'utente è loggato, non può cambiare password
        }
        if (!u.getPasswordHash().equals(User.hashPassword(oldPassword))) {
            return 102;  // mismatch oldPassword
        }
        if (oldPassword.equals(newPassword)) {
            return 103;  // new = old
        }
        // OK: aggiorno
        u.setPasswordHash(User.hashPassword(newPassword));
        return 100;
    }

    public synchronized User getByUsername(String username) {
        return users.get(username);
    }

    /** Verifica se l’utente specificato è attualmente loggato. */
    public synchronized boolean isLoggedIn(String username) {
        User u = users.get(username);
        return u != null && u.isLoggedIn();
    }
}
