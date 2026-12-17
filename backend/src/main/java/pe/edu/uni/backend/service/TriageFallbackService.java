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
            "No estoy disponible en este momento. Mientras tanto, puedes continuar la búsqueda manualmente "
                    + "en el directorio de especialistas.";

    static final String MENSAJE_FALLBACK_CON_ESPECIALIDAD =
            "No estoy disponible en este momento, pero por lo que cuentas tu consulta coincide con una especialidad "
                    + "del catálogo. Puedes continuar la búsqueda en el directorio de especialistas.";

    static final String MENSAJE_SIN_COINCIDENCIA =
            "No encontré una especialidad del catálogo que coincida con tu consulta. "
                    + "Puedes describirla con otras palabras o buscar manualmente en el directorio de especialistas.";

    static final String MENSAJE_FUERA_DE_ALCANCE =
            "Solo puedo orientarte sobre qué especialidad médica buscar según tus síntomas o molestias. "
                    + "Esta consulta está fuera de ese propósito.";

    static final String MENSAJE_SIN_SENAL =
            "Cuéntame qué síntomas o molestias tienes y desde cuándo, para orientarte hacia una especialidad. "
                    + "También puedes buscar manualmente en el directorio de especialistas.";

    static final String MENSAJE_SIN_APRENDIZAJE =
            "Como visitante te atiendo en modo básico, y con esta consulta todavía no puedo orientarte. Si inicias "
                    + "sesión como paciente puedo analizarla con más detalle; también puedes buscar manualmente en el "
                    + "directorio de especialistas.";

    static final String MENSAJE_FUERA_DE_ALCANCE_COLEGA =
            "Como asistente del directorio solo respondo preguntas de medicina y ciencias de la salud.";

    static final String MENSAJE_COLEGA_NO_DISPONIBLE =
            "Ahora no puedo responderte con fuentes: mi conexión con la IA está apagada o sin cuota por hoy. "
                    + "Te sugiero revisar directamente guías clínicas de referencia como las de la OMS, el MINSA "
                    + "o el Manual MSD.";

    /** Visita sin sesión y sin nada aprendido parecido: no se consulta al LLM. */
    public TriageResponse construirSinAprendizaje() {
        return new TriageResponse(false, false, null, MENSAJE_SIN_APRENDIZAJE);
    }

    public TriageResponse construirFueraDeAlcanceColega() {
        return new TriageResponse(false, false, null, MENSAJE_FUERA_DE_ALCANCE_COLEGA);
    }

    public TriageResponse construirColegaNoDisponible(String motivo) {
        log.warn("Consulta entre colegas no disponible (motivo={})", motivo != null ? motivo : "desconocido");
        return new TriageResponse(false, true, null, MENSAJE_COLEGA_NO_DISPONIBLE);
    }

    /** Consulta ajena al propósito médico: se responde sin consultar al proveedor y sin especialidad. */
    public TriageResponse construirFueraDeAlcance() {
        return new TriageResponse(false, false, null, MENSAJE_FUERA_DE_ALCANCE);
    }

    /** Consulta sin señales de salud (por ejemplo, un saludo): se pide describir los síntomas. */
    public TriageResponse construirSinSenal() {
        return new TriageResponse(false, false, null, MENSAJE_SIN_SENAL);
    }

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
