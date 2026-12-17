package pe.edu.uni.backend.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import pe.edu.uni.backend.adapter.CuotaLlm;
import pe.edu.uni.backend.adapter.EmbeddingsLocales;
import pe.edu.uni.backend.adapter.ProveedorEmbeddings;
import pe.edu.uni.backend.adapter.SelectorProveedorTriage;
import pe.edu.uni.backend.adapter.TriageProvider;
import pe.edu.uni.backend.factory.ExternalTriageCreator;
import pe.edu.uni.backend.factory.GeminiTriageCreator;
import pe.edu.uni.backend.factory.MockTriageCreator;
import pe.edu.uni.backend.factory.TriageProviderCreator;
import pe.edu.uni.backend.service.ClavesLlmService;
import tools.jackson.databind.json.JsonMapper;

@Configuration
@EnableConfigurationProperties(TriageIaProperties.class)
public class TriageConfig {

    /** Proveedor base cuando el LLM está apagado. Con "gemini" la base es el simulado y Gemini arranca encendido. */
    @Bean
    TriageProviderCreator triageProviderCreator(JsonMapper json,
            @Value("${app.triage.provider:simulado}") String proveedor,
            @Value("${app.triage.openai-key:}") String apiKey,
            @Value("${app.triage.openai-model:}") String modelo,
            @Value("${app.triage.simulado.frase-caida:}") String fraseCaida) {
        return switch (proveedor) {
            case "simulado", "gemini" -> new MockTriageCreator(fraseCaida);
            case "openai" -> new ExternalTriageCreator(json, apiKey, modelo);
            default -> throw new IllegalArgumentException("Proveedor de triage desconocido");
        };
    }

    @Bean
    TriageProvider triageProvider(TriageProviderCreator creator, JsonMapper json, TriageIaProperties ia,
            CuotaLlm cuota, ClavesLlmService claves) {
        var gemini = new GeminiTriageCreator(json, ia.getGemini(), cuota).createProvider();
        return new SelectorProveedorTriage(creator.createProvider(), gemini, claves::usarLlm);
    }

    @Bean
    pe.edu.uni.backend.adapter.EmbeddingsSemanticos embeddingsSemanticos(JsonMapper json, TriageIaProperties ia,
            ClavesLlmService claves) {
        var gemini = ia.getGemini();
        return new pe.edu.uni.backend.adapter.GeminiEmbeddings(
                java.net.http.HttpClient.newBuilder().connectTimeout(java.time.Duration.ofSeconds(3)).build(), json,
                gemini.getEndpoint(), gemini.getModeloEmbeddings(), gemini.getDimensionesEmbeddings(),
                java.time.Duration.ofSeconds(gemini.getTimeoutSegundos()),
                () -> claves.activas().stream().map(ClavesLlmService.ClaveUtilizable::valor).toList(),
                java.time.ZoneId.of(gemini.getZonaHoraria()), java.time.Clock.systemUTC());
    }

    @Bean
    ProveedorEmbeddings proveedorEmbeddings() {
        return new EmbeddingsLocales();
    }
}
