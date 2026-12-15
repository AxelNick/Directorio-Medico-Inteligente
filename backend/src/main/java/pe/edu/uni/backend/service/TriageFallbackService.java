package pe.edu.uni.backend.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import pe.edu.uni.backend.dto.EspecialidadRefResponse;
import pe.edu.uni.backend.dto.TriageResponse;

/**
 * Servicio de fallback ante indisponibilidad, timeout, HTTP 429, 5xx o respuesta invalida
 * del proveedor LLM durante el triage (Sprint 4).
 * No oculta la falla ni emite diagnosticos; orienta al paciente hacia el directorio manual.
 */
@Service
public class TriageFallbackService {

    private static final Logger log = LoggerFactory.getLogger(TriageFallbackService.class);

    static final String MENSAJE_FALLBACK =
            "El asistente inteligente no esta disponible en este momento. " +
            "Por favor, continua la busqueda manualmente en el directorio de especialistas.";

    static final String MENSAJE_FALLBACK_CON_ESPECIALIDAD =
            "El asistente inteligente no esta disponible en este momento, pero tu consulta coincide con una "
                    + "especialidad del catalogo. Puedes continuar la busqueda en el directorio de especialistas.";

    static final String MENSAJE_SIN_COINCIDENCIA =
            "No encontramos una especialidad del catalogo que coincida con tu consulta. "
                    + "Puedes describirla con otras palabras o buscar manualmente en el directorio de especialistas.";

    /** El proveedor respondió sin coincidencia: no es una caída, por eso no se marca como fallback. */
    public TriageResponse construirSinCoincidencia() {
        return new TriageResponse(false, false, null, MENSAJE_SIN_COINCIDENCIA);
    }

    public TriageResponse construirFallback() {
        return construirFallback(null, "no_disponible");
    }

    public TriageResponse construirFallback(EspecialidadRefResponse especialidadSugerida) {
        return construirFallback(especialidadSugerida, "no_disponible");
    }

    public TriageResponse construirFallback(EspecialidadRefResponse especialidadSugerida, String motivo) {
        log.warn("Triage en modo fallback operativo (motivo={})", motivo != null ? motivo : "desconocido");
        return new TriageResponse(false, true, especialidadSugerida,
                especialidadSugerida != null ? MENSAJE_FALLBACK_CON_ESPECIALIDAD : MENSAJE_FALLBACK);
    }

    public boolean esErrorRecuperable(int httpStatus) {
        return httpStatus == 429 || httpStatus >= 500;
    }
}
