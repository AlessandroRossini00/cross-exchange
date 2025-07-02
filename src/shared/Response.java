package shared;

/**
 * Rappresenta la risposta JSON inviata dal server al client.   
 * response -> codice numerico (es. 100 = OK, 101 = errore, …).
 * errorMessage -> stringa descrittiva in caso di errore.
 * data -> dati di ritorno (es. orderId, lista di Trade, …).
 */
public class Response {
    private int response;
    private String errorMessage;
    private Object data;

    public Response(int response, String errorMessage, Object data) {
        this.response = response;
        this.errorMessage = errorMessage;
        this.data = data;
    }

    public int getResponse() {
        return response;
    }

    public void setResponse(int response) {
        this.response = response;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public void setErrorMessage(String errorMessage) {
        this.errorMessage = errorMessage;
    }

    public Object getData() {
        return data;
    }

    public void setData(Object data) {
        this.data = data;
    }

    @Override
    public String toString() {
        return "Response{" +
               "response=" + response +
               ", errorMessage='" + errorMessage + '\'' +
               ", data=" + data +
               '}';
    }
}
