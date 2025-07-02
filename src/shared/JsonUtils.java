package shared;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonSyntaxException;

/** Utility per serializzare/deserializzare oggetti Request e Response in JSON tramite Gson. */
public class JsonUtils {
    private static final Gson gson = new GsonBuilder().create();

    /** Converte un oggetto Java (es. Request o Response) in una stringa JSON. */
    public static String toJson(Object obj) {
        return gson.toJson(obj);
    }
 
    /** Deserializza una stringa JSON in un oggetto della classe indicata. */
    public static <T> T fromJson(String json, Class<T> clazz) throws JsonSyntaxException {
        return gson.fromJson(json, clazz);
    }

    /** Deserializza una stringa JSON in una Request. */
    public static Request parseRequest(String json) throws JsonSyntaxException {
        return fromJson(json, Request.class);
    }

    /** Deserializza una stringa JSON in una Response. */
    public static Response parseResponse(String json) throws JsonSyntaxException {
        return fromJson(json, Response.class);
    }
}

