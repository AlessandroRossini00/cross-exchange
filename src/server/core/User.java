// server/core/User.java
package server.core;

/**
 * Rappresenta un utente registrato su CROSS
 */
public class User {
    private String username;
    private String password;
    private boolean loggedIn;
    private String udpAddress;
    private int udpPort;

    public User() { }

    public User(String username, String password) {
        this.username = username;
        this.password = password;
        this.loggedIn = false;
        this.udpAddress = null;
        this.udpPort = -1;
    }

    public String getUsername() {
        return username;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password){
        this.password = password;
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

