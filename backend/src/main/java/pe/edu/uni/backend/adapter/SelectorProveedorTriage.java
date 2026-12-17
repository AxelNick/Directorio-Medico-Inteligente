package pe.edu.uni.backend.adapter;

import pe.edu.uni.backend.dto.EspecialidadRefResponse;

import java.util.List;
import java.util.Optional;
import java.util.function.BooleanSupplier;

/**
 * Elige en cada consulta entre el proveedor base (simulado u OpenAI) y Gemini, según el interruptor que el
 * administrador cambia en caliente. Así encender o apagar el LLM no exige reiniciar el backend.
 */
public class SelectorProveedorTriage implements TriageProvider {
    private final TriageProvider base;
    private final TriageProvider llm;
    private final BooleanSupplier usarLlm;

    public SelectorProveedorTriage(TriageProvider base, TriageProvider llm, BooleanSupplier usarLlm) {
        this.base = base;
        this.llm = llm;
        this.usarLlm = usarLlm;
    }

    private TriageProvider activo() {
        return usarLlm.getAsBoolean() ? llm : base;
    }

    @Override
    public Optional<Integer> sugerir(String mensaje, List<EspecialidadRefResponse> catalogo) {
        return activo().sugerir(mensaje, catalogo);
    }

    @Override
    public ClasificacionTriage clasificar(String mensaje, List<EspecialidadRefResponse> catalogo) {
        return activo().clasificar(mensaje, catalogo);
    }

    @Override
    public RespuestaColega consultarColega(String mensaje) {
        return activo().consultarColega(mensaje);
    }

    @Override
    public boolean aprendible() {
        return activo().aprendible();
    }
}
