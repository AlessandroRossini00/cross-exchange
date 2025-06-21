// shared/JsonUtils.java
package shared;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonSyntaxException;

/**
 * Utility per serializzare/deserializzare oggetti Request e Response in JSON tramite Gson.
 */
public class JsonUtils {
    private static final Gson gson = new GsonBuilder().create();

    /**
     * Converte un oggetto Java (es. Request o Response) in una stringa JSON.
     *
     * @param obj l'oggetto da serializzare
     * @return JSON corrispondente
     */
    public static String toJson(Object obj) {
        return gson.toJson(obj);
    }
 
    /**
     * Deserializza una stringa JSON in un oggetto della classe indicata.
     *
     * @param json  la stringa JSON
     * @param clazz la classe di destinazione (Request.class o Response.class)
     * @param <T>   tipo di ritorno
     * @return istanza di tipo T deserializzata da json
     * @throws JsonSyntaxException se il JSON non corrisponde al tipo
     */
    public static <T> T fromJson(String json, Class<T> clazz) throws JsonSyntaxException {
        return gson.fromJson(json, clazz);
    }

    /**
     * Deserializza una stringa JSON in una Request.
     *
     * @param json la stringa JSON che rappresenta una Request
     * @return oggetto Request
     * @throws JsonSyntaxException se il JSON non è valido
     */
    public static Request parseRequest(String json) throws JsonSyntaxException {
        return fromJson(json, Request.class);
    }

    /**
     * Deserializza una stringa JSON in una Response.
     *
     * @param json la stringa JSON che rappresenta una Response
     * @return oggetto Response
     * @throws JsonSyntaxException se il JSON non è valido
     */
    public static Response parseResponse(String json) throws JsonSyntaxException {
        return fromJson(json, Response.class);
    }
}

