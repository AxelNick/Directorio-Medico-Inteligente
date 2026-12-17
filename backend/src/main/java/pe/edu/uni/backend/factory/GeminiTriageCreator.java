package pe.edu.uni.backend.factory;

import pe.edu.uni.backend.adapter.CuotaLlm;
import pe.edu.uni.backend.adapter.GeminiAdapter;
import pe.edu.uni.backend.adapter.TriageProvider;
import pe.edu.uni.backend.config.TriageIaProperties;
import tools.jackson.databind.json.JsonMapper;

import java.net.http.HttpClient;
import java.time.Duration;

/** Factory Method: crea el adapter de Gemini con la cuota diaria compartida entre sus claves. */
public class GeminiTriageCreator extends TriageProviderCreator {
    private final JsonMapper json;
    private final TriageIaProperties.Gemini config;
    private final CuotaLlm cuota;

    public GeminiTriageCreator(JsonMapper json, TriageIaProperties.Gemini config, CuotaLlm cuota) {
        this.json = json;
        this.config = config;
        this.cuota = cuota;
    }

    @Override
    public TriageProvider createProvider() {
        // Las claves pueden llegar después, desde la pantalla del administrador: sin claves, la cuota responde vacía.
        if (config.getModelo() == null || config.getModelo().isBlank()) {
            throw new IllegalArgumentException("Indica el modelo de Gemini (APP_TRIAGE_IA_GEMINI_MODELO)");
        }
        return new GeminiAdapter(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build(), json,
                config.getEndpoint(), config.getModelo(), Duration.ofSeconds(config.getTimeoutSegundos()), cuota,
                config.isBusquedaWeb());
    }
}
