package pe.edu.uni.backend.dto;

import java.util.List;

/**
 * Contrato de respuesta para POST /api/v1/triages.
 * <ul>
 *   <li>{@code origen}: etapa que resolvió la consulta (emergencia, filtro, motor_local, memoria, llm, proveedor,
 *       visita o fallback). Informativo.</li>
 *   <li>{@code modo}: visita, paciente o medico, según la sesión.</li>
 *   <li>{@code recomendacion}: cierre que invita a sacar una cita con la especialidad adecuada.</li>
 *   <li>{@code fuentes}: enlaces verificados del modo médico (vacío en los demás).</li>
 * </ul>
 */
public record TriageResponse(
        boolean emergencia,
        boolean fallback,
        EspecialidadRefResponse especialidad,
        String orientacion,
        String origen,
        String modo,
        String recomendacion,
        List<FuenteResponse> fuentes
) {
    public TriageResponse {
        fuentes = fuentes == null ? List.of() : List.copyOf(fuentes);
    }

    public TriageResponse(boolean emergencia, boolean fallback, EspecialidadRefResponse especialidad,
            String orientacion) {
        this(emergencia, fallback, especialidad, orientacion, null, null, null, List.of());
    }

    public TriageResponse(boolean emergencia, boolean fallback, EspecialidadRefResponse especialidad,
            String orientacion, String origen) {
        this(emergencia, fallback, especialidad, orientacion, origen, null, null, List.of());
    }

    public TriageResponse conOrigen(String nuevoOrigen) {
        return new TriageResponse(emergencia, fallback, especialidad, orientacion, nuevoOrigen, modo, recomendacion, fuentes);
    }

    public TriageResponse conModo(String nuevoModo) {
        return new TriageResponse(emergencia, fallback, especialidad, orientacion, origen, nuevoModo, recomendacion, fuentes);
    }

    public TriageResponse conRecomendacion(String texto) {
        return new TriageResponse(emergencia, fallback, especialidad, orientacion, origen, modo, texto, fuentes);
    }

    public TriageResponse conOrientacion(String texto) {
        return new TriageResponse(emergencia, fallback, especialidad, texto, origen, modo, recomendacion, fuentes);
    }

    public TriageResponse conFuentes(List<FuenteResponse> lista) {
        return new TriageResponse(emergencia, fallback, especialidad, orientacion, origen, modo, recomendacion, lista);
    }
}
