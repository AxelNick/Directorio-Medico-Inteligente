package pe.edu.uni.backend.adapter;

import pe.edu.uni.backend.dto.EspecialidadRefResponse;

import java.text.Normalizer;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Correspondencias locales entre términos de una consulta y especialidades del catálogo.
 * Las usa el proveedor simulado y el fallback cuando el proveedor externo no responde.
 * Solo orienta hacia una especialidad: no diagnostica ni receta.
 */
public final class GuiaSintomas {

    public static final String AVISO =
            "Puedes buscar profesionales de esta especialidad en el directorio. "
                    + "La orientación es informativa y no sustituye una consulta médica.";

    private static final String ORIENTACION_GENERICA =
            "Un profesional de esta especialidad puede evaluar tu consulta.";

    private record Guia(List<String> terminos, String orientacion) {}

    /** El orden define la prioridad cuando dos especialidades empatan en coincidencias. */
    private static final Map<String, Guia> GUIAS = new LinkedHashMap<>();

    static {
        GUIAS.put("pediatria", new Guia(
                List.of("mi hijo", "mi hija", "mi bebe", "bebe", "nino", "nina", "lactante", "recien nacido",
                        "adolescente", "panal", "vacuna"),
                "Un pediatra puede evaluar el crecimiento y los malestares de niñas, niños y adolescentes. "
                        + "Anota desde cuándo aparecen las molestias para comentarlo en la consulta."));
        GUIAS.put("cardiologia", new Guia(
                List.of("palpitacion", "corazon", "presion alta", "presion arterial", "hipertension", "taquicardia",
                        "latido", "arritmia", "colesterol"),
                "Un cardiólogo evalúa molestias relacionadas con el corazón y la presión arterial. "
                        + "Lleva a la consulta tus controles de presión o exámenes previos si los tienes."));
        GUIAS.put("dermatologia", new Guia(
                List.of("piel", "sarpullido", "roncha", "erupcion", "picazon", "comezon", "acne", "mancha", "lunar",
                        "caspa", "caida del cabello", "hongo", "verruga"),
                "Un dermatólogo revisa cambios en la piel, el cabello y las uñas. "
                        + "Observa si la molestia cambia de tamaño o color para describirla en la consulta."));
        GUIAS.put("ginecologia", new Guia(
                List.of("menstruacion", "menstrual", "regla", "periodo", "embarazo", "embarazada", "ovario",
                        "flujo vaginal", "papanicolaou", "menopausia", "anticonceptivo"),
                "Un ginecólogo atiende consultas de salud ginecológica y controles periódicos. "
                        + "Registra las fechas y los cambios que notes para comentarlos en la consulta."));
        GUIAS.put("medicina general", new Guia(
                List.of("fiebre", "gripe", "resfrio", "resfriado", "tos", "dolor de cabeza", "dolor de garganta",
                        "malestar general", "cansancio", "dolor de estomago", "nauseas", "chequeo"),
                "Un médico general puede hacer una primera evaluación de malestares comunes "
                        + "y derivarte a otra especialidad si hace falta."));
    }

    private GuiaSintomas() {}

    /**
     * Devuelve el id de la especialidad del catálogo que mejor corresponde a la consulta:
     * primero por nombre de la especialidad y luego por términos asociados.
     */
    public static Optional<Integer> sugerir(String mensaje, List<EspecialidadRefResponse> catalogo) {
        if (mensaje == null || catalogo == null) {
            return Optional.empty();
        }
        String consulta = " " + normalizar(mensaje);
        var porNombre = catalogo.stream()
                .filter(especialidad -> consulta.contains(" " + normalizar(especialidad.nombre())))
                .findFirst().map(EspecialidadRefResponse::id);
        if (porNombre.isPresent()) {
            return porNombre;
        }
        Integer mejor = null;
        long mejorPuntaje = 0;
        for (var guia : GUIAS.entrySet()) {
            var especialidad = catalogo.stream()
                    .filter(ref -> normalizar(ref.nombre()).equals(guia.getKey())).findFirst();
            if (especialidad.isEmpty()) {
                continue;
            }
            long puntaje = guia.getValue().terminos().stream()
                    .filter(termino -> consulta.contains(" " + termino)).count();
            if (puntaje > mejorPuntaje) {
                mejorPuntaje = puntaje;
                mejor = especialidad.get().id();
            }
        }
        return Optional.ofNullable(mejor);
    }

    /** Orientación breve y propia de la especialidad, seguida del aviso informativo. */
    public static String orientacion(String nombreEspecialidad) {
        var guia = nombreEspecialidad == null ? null : GUIAS.get(normalizar(nombreEspecialidad));
        return (guia != null ? guia.orientacion() : ORIENTACION_GENERICA) + " " + AVISO;
    }

    /** Minúsculas, sin tildes y con separadores reducidos a un espacio. */
    public static String normalizar(String valor) {
        return Normalizer.normalize(valor, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", " ").trim();
    }
}
