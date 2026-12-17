package pe.edu.uni.backend.adapter;

import java.util.Optional;

/**
 * Puerto de embeddings semánticos remotos (comparan significado, no palabras). A diferencia de
 * {@link ProveedorEmbeddings}, pueden fallar o quedarse sin cuota: entonces devuelven vacío y el asistente sigue
 * solo con la memoria local.
 */
public interface EmbeddingsSemanticos {

    Optional<float[]> vectorizar(String texto);

    String modelo();

    /** Llamadas hechas hoy (aproximado, en memoria), para el panel del administrador. */
    default int llamadasHoy() {
        return 0;
    }
}
