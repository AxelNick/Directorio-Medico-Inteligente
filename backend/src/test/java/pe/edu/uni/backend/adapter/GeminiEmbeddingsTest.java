package pe.edu.uni.backend.adapter;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Embeddings de Gemini: solicitud correcta, rotación ante 429 y degradación silenciosa. */
class GeminiEmbeddingsTest {
    private final JsonMapper json = JsonMapper.builder().build();
    private final List<String> claves = new ArrayList<>();
    private final List<String> cuerpos = new ArrayList<>();
    private final Deque<GeminiAdapterTest.Respuesta> respuestas = new ArrayDeque<>();
    private HttpServer servidor;
    private String base;

    @BeforeEach
    void iniciar() throws IOException {
        servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        base = "http://127.0.0.1:" + servidor.getAddress().getPort() + "/v1beta";
        servidor.createContext("/v1beta/models/emb-ensayo:embedContent", intercambio -> {
            try (intercambio) {
                claves.add(intercambio.getRequestHeaders().getFirst("x-goog-api-key"));
                cuerpos.add(new String(intercambio.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                var respuesta = respuestas.poll();
                byte[] datos = respuesta.cuerpo().getBytes(StandardCharsets.UTF_8);
                intercambio.sendResponseHeaders(respuesta.estado(), datos.length);
                intercambio.getResponseBody().write(datos);
            }
        });
        servidor.start();
    }

    @AfterEach
    void detener() {
        servidor.stop(0);
    }

    private GeminiEmbeddings embeddings() {
        return new GeminiEmbeddings(HttpClient.newHttpClient(), json, base, "emb-ensayo", 3, Duration.ofSeconds(5),
                () -> List.of("clave-a", "clave-b"), ZoneId.of("America/Los_Angeles"),
                Clock.fixed(Instant.parse("2026-12-16T18:00:00Z"), ZoneOffset.UTC));
    }

    @Test
    void pideSimilitudSemanticaYLeeElVector() {
        respuestas.add(new GeminiAdapterTest.Respuesta(200, "{\"embedding\":{\"values\":[3,0,-4]}}"));
        var gemini = embeddings();

        // Gemini no normaliza los vectores de menos de 3072 dimensiones: se escalan a largo 1.
        assertThat(gemini.vectorizar("boca seca")).hasValueSatisfying(v -> assertThat(v).containsExactly(0.6f, 0f, -0.8f));
        assertThat(cuerpos.getFirst()).contains("SEMANTIC_SIMILARITY", "\"outputDimensionality\":3", "boca seca");
        assertThat(gemini.llamadasHoy()).isEqualTo(1);
        assertThat(gemini.modelo()).isEqualTo("emb-ensayo-3");
    }

    @Test
    void ante429PasaALaSiguienteClaveYLaPausada() {
        respuestas.add(new GeminiAdapterTest.Respuesta(429, "{\"error\":{\"status\":\"RESOURCE_EXHAUSTED\"}}"));
        respuestas.add(new GeminiAdapterTest.Respuesta(200, "{\"embedding\":{\"values\":[1,0,0]}}"));
        respuestas.add(new GeminiAdapterTest.Respuesta(200, "{\"embedding\":{\"values\":[0,1,0]}}"));
        var gemini = embeddings();

        assertThat(gemini.vectorizar("uno")).isPresent();
        assertThat(gemini.vectorizar("dos")).isPresent();

        // La clave A queda en pausa: la segunda consulta va directo a la B.
        assertThat(claves).containsExactly("clave-a", "clave-b", "clave-b");
    }

    @Test
    void cualquierOtroFalloDevuelveVacioSinRomperNada() {
        respuestas.add(new GeminiAdapterTest.Respuesta(500, "{}"));
        respuestas.add(new GeminiAdapterTest.Respuesta(200, "{\"inesperado\":true}"));
        var gemini = embeddings();

        assertThat(gemini.vectorizar("uno")).isEmpty();
        assertThat(gemini.vectorizar("dos")).isEmpty();
        assertThat(gemini.vectorizar("  ")).isEmpty();
    }
}
