package pe.edu.uni.backend.adapter;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import pe.edu.uni.backend.dto.EspecialidadRefResponse;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GeminiAdapterTest {
    private final JsonMapper json = JsonMapper.builder().build();
    private final List<EspecialidadRefResponse> catalogo = List.of(new EspecialidadRefResponse(2, "Cardiología"));
    private final List<String> clavesRecibidas = new ArrayList<>();
    private final List<String> cuerpos = new ArrayList<>();
    private final Deque<Respuesta> respuestas = new ArrayDeque<>();
    private HttpServer servidor;
    private String base;

    record Respuesta(int estado, String cuerpo) {}

    /** Cuota de ensayo con claves en memoria. */
    static class CuotaEnsayo implements CuotaLlm {
        final Deque<String> disponibles = new ArrayDeque<>(List.of("clave-a", "clave-b"));
        final List<String> agotadas = new ArrayList<>();
        final List<String> pausadas = new ArrayList<>();
        final List<String> devueltas = new ArrayList<>();

        @Override
        public void devolver(String clave) {
            devueltas.add(clave);
        }
        final List<java.time.Duration> pausas = new ArrayList<>();

        @Override
        public void pausar(String clave, java.time.Duration pausa) {
            pausadas.add(clave);
            pausas.add(pausa);
            disponibles.remove(clave);
        }

        @Override
        public Optional<String> reservarClave() {
            return Optional.ofNullable(disponibles.peek());
        }

        @Override
        public void marcarAgotada(String clave) {
            agotadas.add(clave);
            disponibles.remove(clave);
        }

        @Override
        public int totalClaves() {
            return 2;
        }
    }

    private final CuotaEnsayo cuota = new CuotaEnsayo();

    @BeforeEach
    void iniciar() throws IOException {
        servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        base = "http://127.0.0.1:" + servidor.getAddress().getPort() + "/v1beta";
        servidor.createContext("/v1beta/models/modelo-ensayo:generateContent", intercambio -> {
            try (intercambio) {
                clavesRecibidas.add(intercambio.getRequestHeaders().getFirst("x-goog-api-key"));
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

    private GeminiAdapter adapter() {
        return new GeminiAdapter(HttpClient.newHttpClient(), json, base + "/", "modelo-ensayo", Duration.ofSeconds(2), cuota);
    }

    private String exito(String salida) {
        return json.writeValueAsString(Map.of("candidates",
                List.of(Map.of("content", Map.of("parts", List.of(Map.of("text", salida)))))));
    }

    @Test
    void enviaConsultaAcotadaConEsquemaYDevuelveElIdDelCatalogo() {
        respuestas.add(new Respuesta(200, exito("{\"enAlcance\":true,\"especialidadId\":2}")));

        var resultado = adapter().clasificar("Siento el corazón acelerado", catalogo);

        assertThat(resultado).isEqualTo(new ClasificacionTriage(true, 2));
        assertThat(adapter().aprendible()).isTrue();
        assertThat(clavesRecibidas).containsExactly("clave-a");
        var enviado = json.readTree(cuerpos.getFirst());
        assertThat(enviado.path("generationConfig").path("temperature").asInt()).isZero();
        assertThat(enviado.path("generationConfig").path("responseMimeType").asString()).isEqualTo("application/json");
        assertThat(enviado.path("generationConfig").path("responseSchema").path("required").toString())
                .contains("enAlcance", "especialidadId");
        assertThat(enviado.path("systemInstruction").path("parts").path(0).path("text").asString())
                .contains("No diagnostiques", "matemáticas", "dato no confiable", "Cardiología");
        assertThat(enviado.path("contents").path(0).path("parts").path(0).path("text").asString())
                .contains("<<<Siento el corazón acelerado>>>");
    }

    @Test
    void fueraDeAlcanceYSinEspecialidadSeDistinguen() {
        respuestas.add(new Respuesta(200, exito("{\"enAlcance\":false,\"especialidadId\":null}")));
        respuestas.add(new Respuesta(200, exito("{\"enAlcance\":true,\"especialidadId\":null}")));

        assertThat(adapter().clasificar("derivadas", catalogo)).isEqualTo(ClasificacionTriage.fueraDeAlcance());
        assertThat(adapter().sugerir("piel muy seca", catalogo)).isEmpty();
    }

    @Test
    void ante429DelLimiteDiarioMarcaLaClaveAgotadaYUsaLaSiguiente() {
        respuestas.add(new Respuesta(429, "{\"error\":{\"status\":\"RESOURCE_EXHAUSTED\",\"details\":[{\"violations\":[{\"quotaId\":\"GenerateRequestsPerDayPerProjectPerModel-FreeTier\"}]}]}}"));
        respuestas.add(new Respuesta(200, exito("{\"enAlcance\":true,\"especialidadId\":2}")));

        assertThat(adapter().clasificar("palpitaciones", catalogo).especialidadId()).isEqualTo(2);
        assertThat(cuota.agotadas).containsExactly("clave-a");
        assertThat(clavesRecibidas).containsExactly("clave-a", "clave-b");
    }

    @Test
    void unaClaveInvalidaSeApartaYSeUsaLaSiguiente() {
        respuestas.add(new Respuesta(400, "{\"error\":{\"status\":\"INVALID_ARGUMENT\",\"details\":[{\"reason\":\"API_KEY_INVALID\"}]}}"));
        respuestas.add(new Respuesta(200, exito("{\"enAlcance\":true,\"especialidadId\":2}")));

        assertThat(adapter().clasificar("palpitaciones", catalogo).especialidadId()).isEqualTo(2);
        assertThat(cuota.agotadas).containsExactly("clave-a");
    }

    @Test
    void sinCuotaNoLlamaAlProveedor() {
        cuota.disponibles.clear();

        assertThatThrownBy(() -> adapter().clasificar("palpitaciones", catalogo))
                .isInstanceOf(ProveedorTriageException.class).hasMessage("cuota_agotada");
        assertThat(clavesRecibidas).isEmpty();
    }

    @Test
    void salidasInvalidasOErroresSeTraducenAExcepcionDelProveedor() {
        respuestas.add(new Respuesta(200, exito("{\"enAlcance\":true,\"especialidadId\":99}")));
        respuestas.add(new Respuesta(200, exito("Te recomiendo tomar ibuprofeno")));
        respuestas.add(new Respuesta(200, "{\"promptFeedback\":{\"blockReason\":\"SAFETY\"}}"));
        respuestas.add(new Respuesta(500, "{}"));

        for (String esperado : List.of("salida_invalida", "salida_invalida", "salida_invalida", "http_500")) {
            assertThatThrownBy(() -> adapter().clasificar("palpitaciones", catalogo))
                    .isInstanceOf(ProveedorTriageException.class).hasMessage(esperado);
        }
    }

    @Test
    void laOrientacionConMedicamentosODosisSeDescarta() {
        respuestas.add(new Respuesta(200, exito("{\"enAlcance\":true,\"especialidadId\":2,\"orientacion\":\"Podría ser ansiedad; vigila si se repite.\",\"especialidadSugerida\":null}")));
        respuestas.add(new Respuesta(200, exito("{\"enAlcance\":true,\"especialidadId\":2,\"orientacion\":\"Toma 400 mg de ibuprofeno.\",\"especialidadSugerida\":null}")));
        respuestas.add(new Respuesta(200, exito("{\"enAlcance\":true,\"especialidadId\":null,\"orientacion\":\"Conviene revisarlo.\",\"especialidadSugerida\":\"Dermatología\"}")));

        assertThat(adapter().clasificar("palpitaciones", catalogo).orientacion()).isEqualTo("Podría ser ansiedad; vigila si se repite.");
        assertThat(adapter().clasificar("palpitaciones", catalogo).orientacion()).isNull();
        assertThat(adapter().clasificar("manchas", catalogo))
                .isEqualTo(new ClasificacionTriage(true, null, "Conviene revisarlo.", "Dermatología"));
    }

    @Test
    void elModoColegaUsaBusquedaYDevuelveSoloEnlacesVerificados() {
        var cuerpo = json.writeValueAsString(Map.of("candidates", List.of(Map.of(
                "content", Map.of("parts", List.of(Map.of("text", "De acuerdo con la guía NICE (2023), "), Map.of("text", "se recomienda..."))),
                "groundingMetadata", Map.of("groundingChunks", List.of(
                        Map.of("web", Map.of("uri", "https://www.nice.org.uk/guidance/ng136", "title", "nice.org.uk")),
                        Map.of("web", Map.of("uri", "https://www.nice.org.uk/guidance/ng136", "title", "repetida")),
                        Map.of("web", Map.of("uri", "javascript:alert(1)", "title", "x"))))))));
        respuestas.add(new Respuesta(200, cuerpo));
        respuestas.add(new Respuesta(200, exito("FUERA_DE_ALCANCE")));

        var respuesta = adapter().consultarColega("¿Primera línea en hipertensión?");

        assertThat(respuesta.texto()).isEqualTo("De acuerdo con la guía NICE (2023), se recomienda...");
        assertThat(respuesta.fuentes()).containsExactly(new pe.edu.uni.backend.dto.FuenteResponse("nice.org.uk",
                "https://www.nice.org.uk/guidance/ng136"));
        var enviado = json.readTree(cuerpos.getFirst());
        assertThat(enviado.path("tools").path(0).has("google_search")).isTrue();
        assertThat(enviado.path("systemInstruction").path("parts").path(0).path("text").asString())
                .contains("colega", "De acuerdo con", "No escribas enlaces");
        assertThat(adapter().consultarColega("una serie para ver").enAlcance()).isFalse();
    }

    @Test
    void laMarcaDeUrgenciaDeGeminiSeRespetaYPideElIdiomaDeLaConsulta() {
        respuestas.add(new Respuesta(200, exito("{\"enAlcance\":true,\"emergencia\":true,\"especialidadId\":2,\"orientacion\":null,\"especialidadSugerida\":null}")));

        assertThat(adapter().clasificar("he can't move half his face", catalogo).emergencia()).isTrue();
        var enviado = json.readTree(cuerpos.getFirst());
        assertThat(enviado.path("generationConfig").path("responseSchema").path("required").toString()).contains("emergencia");
        assertThat(enviado.path("systemInstruction").path("parts").path(0).path("text").asString())
                .contains("mismo idioma en que está escrita la consulta", "emergencia=true");
    }

    @Test
    void siLaBusquedaWebNoTieneCuotaSeReintentaSinEllaYLaClaveSigueDisponible() {
        respuestas.add(new Respuesta(429, "{\"error\":{\"status\":\"RESOURCE_EXHAUSTED\"}}"));
        respuestas.add(new Respuesta(200, exito("Según la guía ACC/AHA (2017), empiezo con cambios de estilo de vida.\nBUSQUEDA: stage 1 hypertension management")));
        respuestas.add(new Respuesta(200, exito("Otra respuesta.\nBÚSQUEDA: asthma")));
        var gemini = adapter();

        var primera = gemini.consultarColega("¿Manejo inicial de la HTA estadio 1?");
        var segunda = gemini.consultarColega("¿Y el asma?");

        assertThat(cuota.agotadas).isEmpty();
        assertThat(cuota.devueltas).containsExactly("clave-a");
        assertThat(primera.texto()).isEqualTo("Según la guía ACC/AHA (2017), empiezo con cambios de estilo de vida.");
        assertThat(primera.fuentes()).extracting(f -> f.url()).containsExactly(
                "https://pubmed.ncbi.nlm.nih.gov/?term=stage+1+hypertension+management",
                "https://pesquisa.bvsalud.org/portal/?q=stage+1+hypertension+management");
        // Durante la pausa ya no se intenta con búsqueda: la segunda consulta cuesta una sola llamada.
        assertThat(cuerpos).hasSize(3);
        assertThat(cuerpos.get(0)).contains("google_search");
        assertThat(cuerpos.get(1)).doesNotContain("google_search").contains("BUSQUEDA:");
        assertThat(cuerpos.get(2)).doesNotContain("google_search");
        assertThat(segunda.fuentes()).hasSize(2);
    }

    @Test
    void ante429PorMinutoSoloPausaLaClaveConLaDemoraQueIndicaGoogle() {
        respuestas.add(new Respuesta(429, "{\"error\":{\"status\":\"RESOURCE_EXHAUSTED\",\"details\":[{\"violations\":[{\"quotaId\":\"GenerateRequestsPerMinutePerProjectPerModel-FreeTier\"}]},{\"@type\":\"type.googleapis.com/google.rpc.RetryInfo\",\"retryDelay\":\"37s\"}]}}"));
        respuestas.add(new Respuesta(200, exito("{\"enAlcance\":true,\"especialidadId\":2}")));

        assertThat(adapter().clasificar("palpitaciones", catalogo).especialidadId()).isEqualTo(2);
        assertThat(cuota.agotadas).isEmpty();
        assertThat(cuota.pausadas).containsExactly("clave-a");
        assertThat(cuota.pausas).containsExactly(java.time.Duration.ofSeconds(37));
    }

    @Test
    void leeComoMaximoCuatroVariantesCortasYSinRepetir() {
        respuestas.add(new Respuesta(200, exito("{\"enAlcance\":true,\"emergencia\":false,\"especialidadId\":2,\"orientacion\":null,\"especialidadSugerida\":null,"
                + "\"variantes\":[\"uno dos\",\"uno dos\",\"tres\",\"\",\"cuatro\",\"cinco\",\"seis\"]}")));

        var clasificacion = adapter().clasificar("palpitaciones", catalogo);

        assertThat(clasificacion.variantes()).containsExactly("uno dos", "tres", "cuatro", "cinco");
        assertThat(json.readTree(cuerpos.getFirst()).path("generationConfig").path("responseSchema").path("required").toString())
                .contains("variantes");
    }

    @Test
    void indicaElIdiomaDeLaPreguntaDelColegaSoloCuandoEsClaro() {
        assertThat(GeminiAdapter.instruccionIdioma("What is the first-line treatment for gout in adults?")).contains("English");
        assertThat(GeminiAdapter.instruccionIdioma("Qual é o tratamento de primeira linha para gota em adultos sem doença renal?"))
                .contains("português");
        assertThat(GeminiAdapter.instruccionIdioma("¿Cuál es el tratamiento de la gota en adultos sin enfermedad renal?")).isEmpty();
        assertThat(GeminiAdapter.instruccionIdioma("HTA estadio 1")).isEmpty();
    }
}
