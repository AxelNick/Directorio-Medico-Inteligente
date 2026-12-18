package pe.edu.uni.backend.adapter;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * Embeddings de Gemini (gemini-embedding-001, tarea SEMANTIC_SIMILARITY) para la memoria semántica.
 * Usa las mismas claves encendidas que la generación, pero la cuota de embeddings es otra: no descuenta del
 * presupuesto diario de consultas. Ante un 429 pausa la clave (hasta el reinicio diario si es el límite por día);
 * ante cualquier otro fallo devuelve vacío. Nunca registra el texto ni la clave.
 */
public class GeminiEmbeddings implements EmbeddingsSemanticos {

    private static final Logger LOG = LoggerFactory.getLogger(GeminiEmbeddings.class);

    private final HttpClient http;
    private final JsonMapper json;
    private final URI endpoint;
    private final String modelo;
    private final int dimensiones;
    private final Duration timeout;
    private final Supplier<List<String>> claves;
    private final ZoneId zona;
    private final Clock reloj;
    private final Map<String, Instant> pausas = new ConcurrentHashMap<>();
    private volatile LocalDate dia;
    private volatile int llamadas;

    public GeminiEmbeddings(HttpClient http, JsonMapper json, String base, String modelo, int dimensiones,
            Duration timeout, Supplier<List<String>> claves, ZoneId zona, Clock reloj) {
        this.http = http;
        this.json = json;
        this.endpoint = URI.create(sinBarrasFinales(base) + "/models/" + modelo + ":embedContent");
        this.modelo = modelo;
        this.dimensiones = dimensiones;
        this.timeout = timeout;
        this.claves = claves;
        this.zona = zona;
        this.reloj = reloj;
    }

    @Override
    public String modelo() {
        return modelo + "-" + dimensiones;
    }

    @Override
    public int llamadasHoy() {
        return LocalDate.now(reloj.withZone(zona)).equals(dia) ? llamadas : 0;
    }

    @Override
    public Optional<float[]> vectorizar(String texto) {
        if (texto == null || texto.isBlank()) {
            return Optional.empty();
        }
        String cuerpo;
        try {
            cuerpo = json.writeValueAsString(Map.of(
                    "model", "models/" + modelo,
                    "content", Map.of("parts", List.of(Map.of("text", texto))),
                    "taskType", "SEMANTIC_SIMILARITY",
                    "outputDimensionality", dimensiones));
        } catch (JacksonException e) {
            return Optional.empty();
        }
        for (String clave : claves.get()) {
            String id = Integer.toHexString(clave.hashCode());
            Instant pausa = pausas.get(id);
            if (pausa != null && reloj.instant().isBefore(pausa)) {
                continue;
            }
            Optional<HttpResponse<String>> respuesta = enviar(clave, cuerpo);
            if (respuesta.isEmpty()) {
                return Optional.empty();
            }
            int estado = respuesta.get().statusCode();
            if (estado == 200) {
                contar();
                return leer(respuesta.get().body());
            }
            if (estado == 429 || estado == 401 || estado == 403) {
                boolean diario = respuesta.get().body() != null && respuesta.get().body().contains("PerDay");
                Duration espera = diario || estado != 429 ? hastaReinicio() : Duration.ofSeconds(60);
                pausas.put(id, reloj.instant().plus(espera));
                LOG.warn("Embeddings de Gemini respondieron {}; se pausa una clave {} s", estado, espera.toSeconds());
                continue;
            }
            LOG.warn("Embeddings de Gemini respondieron {}; se sigue con la memoria local", estado);
            return Optional.empty();
        }
        return Optional.empty();
    }

    private Optional<HttpResponse<String>> enviar(String clave, String cuerpo) {
        var solicitud = HttpRequest.newBuilder(endpoint).timeout(timeout)
                .header("x-goog-api-key", clave)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(cuerpo)).build();
        try {
            return Optional.of(http.send(solicitud, HttpResponse.BodyHandlers.ofString()));
        } catch (IOException e) {
            LOG.warn("Embeddings de Gemini no disponibles ({})", e.getClass().getSimpleName());
            return Optional.empty();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Optional.empty();
        }
    }

    private Optional<float[]> leer(String cuerpo) {
        try {
            JsonNode valores = json.readTree(cuerpo).path("embedding").path("values");
            if (!valores.isArray() || valores.isEmpty()) {
                return Optional.empty();
            }
            float[] vector = new float[valores.size()];
            for (int i = 0; i < vector.length; i++) {
                vector[i] = (float) valores.get(i).asDouble();
            }
            // Con menos de 3072 dimensiones Gemini no entrega el vector normalizado; la memoria compara con
            // producto punto, así que se normaliza aquí.
            return Optional.of(normalizar(vector));
        } catch (JacksonException e) {
            return Optional.empty();
        }
    }

    /** Escala el vector a largo 1; un vector nulo queda igual. */
    public static float[] normalizar(float[] vector) {
        double norma = 0;
        for (float valor : vector) {
            norma += valor * valor;
        }
        if (norma == 0) {
            return vector;
        }
        float factor = (float) (1.0 / Math.sqrt(norma));
        float[] resultado = new float[vector.length];
        for (int i = 0; i < vector.length; i++) {
            resultado[i] = vector[i] * factor;
        }
        return resultado;
    }

    private synchronized void contar() {
        LocalDate hoy = LocalDate.now(reloj.withZone(zona));
        if (!hoy.equals(dia)) {
            dia = hoy;
            llamadas = 0;
        }
        llamadas++;
    }

    private Duration hastaReinicio() {
        Instant reinicio = LocalDate.now(reloj.withZone(zona)).plusDays(1).atStartOfDay(zona).toInstant();
        return Duration.between(reloj.instant(), reinicio);
    }

    /** Quita las barras finales sin usar una expresión regular (evita el backtracking de "/+$"). */
    private static String sinBarrasFinales(String texto) {
        int fin = texto.length();
        while (fin > 0 && texto.charAt(fin - 1) == '/') {
            fin--;
        }
        return texto.substring(0, fin);
    }
}
