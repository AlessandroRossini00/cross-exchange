// server/core/User.java
package server.core;

import java.io.UnsupportedEncodingException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/**
 * Rappresenta un utente registrato su CROSS, con hashing della password.
 */
public class User {
    private String username;
    private String passwordHash;
    private boolean loggedIn;
    private String udpAddress;  // indirizzo per notifiche UDP
    private int udpPort;        // porta per notifiche UDP

    public User() { }

    public User(String username, String password) {
        this.username = username;
        this.passwordHash = hashPassword(password);
        this.loggedIn = false;
        this.udpAddress = null;
        this.udpPort = -1;
    }

    public String getUsername() {
        return username;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    public boolean isLoggedIn() {
        return loggedIn;
    }

    public void setLoggedIn(boolean loggedIn) {
        this.loggedIn = loggedIn;
    }

    public String getUdpAddress() {
        return udpAddress;
    }

    public void setUdpAddress(String udpAddress) {
        this.udpAddress = udpAddress;
    }

    public int getUdpPort() {
        return udpPort;
    }

    public void setUdpPort(int udpPort) {
        this.udpPort = udpPort;
    }

    public static String hashPassword(String password) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(password.getBytes("UTF-8"));
            StringBuilder sb = new StringBuilder();
            for (byte b : digest) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException | UnsupportedEncodingException e) {
            throw new RuntimeException("Errore hashing password", e);
        }
    }

    @Override
    public String toString() {
        return "User{" +
               "username='" + username + '\'' +
               ", loggedIn=" + loggedIn +
               ", udpAddress='" + udpAddress + '\'' +
               ", udpPort=" + udpPort +
               '}';
    }
}

