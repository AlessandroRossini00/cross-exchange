// shared/Request.java
package shared;

import java.util.Map;

/**
 * Rappresenta la richiesta JSON inviata dal client al server.
 * Contiene:
 *   - operation: nome dell’operazione (“register”, “login”, “insertLimitOrder”, ecc.)
 *   - values: mappa dei parametri specifici (username, password, size, price, ecc.)
 */
public class Request {
    private String operation;
    private Map<String, Object> values;

    public Request() { }

    public Request(String operation, Map<String, Object> values) {
        this.operation = operation;
        this.values = values;
    }

    public String getOperation() {
        return operation;
    }

    public void setOperation(String operation) {
        this.operation = operation;
    }

    public Map<String, Object> getValues() {
        return values;
    }

    public void setValues(Map<String, Object> values) {
        this.values = values;
    }

    @Override
    public String toString() {
        return "Request{" +
               "operation='" + operation + '\'' +
               ", values=" + values +
               '}';
    }
}

