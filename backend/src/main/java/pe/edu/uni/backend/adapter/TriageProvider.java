package pe.edu.uni.backend.adapter;

import pe.edu.uni.backend.dto.EspecialidadRefResponse;

import java.util.List;
import java.util.Optional;

@FunctionalInterface
public interface TriageProvider {
    Optional<Integer> sugerir(String mensaje, List<EspecialidadRefResponse> catalogo);

    /**
     * true si es un LLM real: el motor lo reserva para la tercera etapa y memoriza sus respuestas.
     * El proveedor simulado ya es local, por eso no se considera aprendible.
     */
    default boolean aprendible() {
        return false;
    }

    /** Clasificación con alcance. Por defecto, toda consulta se considera dentro del propósito médico. */
    default ClasificacionTriage clasificar(String mensaje, List<EspecialidadRefResponse> catalogo) {
        return new ClasificacionTriage(true, sugerir(mensaje, catalogo).orElse(null));
    }

    /** Modo médico: respuesta entre colegas con fuentes. Solo la ofrecen los proveedores LLM. */
    default RespuestaColega consultarColega(String mensaje) {
        throw new ProveedorTriageException("colega_no_disponible");
    }
}
