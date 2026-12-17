package pe.edu.uni.backend.adapter;

import java.util.List;

/**
 * Respuesta acotada de un proveedor LLM para pacientes: si la consulta pertenece al propósito médico, el id de
 * especialidad del catálogo (null si ninguna corresponde), una orientación breve y prudente, la especialidad
 * sugerida si el catálogo no la tiene, si describe una urgencia (en cualquier idioma) y otras maneras de decir la
 * misma consulta, que la memoria aprende junto con la original para no volver a pagar por una paráfrasis.
 */
public record ClasificacionTriage(boolean enAlcance, Integer especialidadId, String orientacion,
        String especialidadSugerida, boolean emergencia, List<String> variantes) {

    public ClasificacionTriage {
        variantes = variantes == null ? List.of() : List.copyOf(variantes);
    }

    public ClasificacionTriage(boolean enAlcance, Integer especialidadId) {
        this(enAlcance, especialidadId, null, null, false, List.of());
    }

    public ClasificacionTriage(boolean enAlcance, Integer especialidadId, String orientacion, String especialidadSugerida) {
        this(enAlcance, especialidadId, orientacion, especialidadSugerida, false, List.of());
    }

    public ClasificacionTriage(boolean enAlcance, Integer especialidadId, String orientacion, String especialidadSugerida,
            boolean emergencia) {
        this(enAlcance, especialidadId, orientacion, especialidadSugerida, emergencia, List.of());
    }

    public ClasificacionTriage conVariantes(List<String> otras) {
        return new ClasificacionTriage(enAlcance, especialidadId, orientacion, especialidadSugerida, emergencia, otras);
    }

    public static ClasificacionTriage fueraDeAlcance() {
        return new ClasificacionTriage(false, null);
    }

    public static ClasificacionTriage urgencia() {
        return new ClasificacionTriage(true, null, null, null, true);
    }
}
