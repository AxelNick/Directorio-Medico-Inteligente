package pe.edu.uni.backend.adapter;

/**
 * Puerto para convertir una consulta en un vector. La implementación por defecto es local
 * ({@link EmbeddingsLocales}) y no consume cuota de ningún proveedor; otra implementación
 * (por ejemplo, embeddings de Gemini) puede conectarse sin cambiar el motor.
 */
public interface ProveedorEmbeddings {

    /** Vector normalizado (norma 1): la similitud coseno se reduce a un producto escalar. */
    float[] vectorizar(String texto);

    /** Identificador del modelo, para saber con qué se calcularon los vectores. */
    String modelo();

    static double similitud(float[] a, float[] b) {
        if (a.length != b.length) {
            throw new IllegalArgumentException("Vectores de distinta dimensión");
        }
        double suma = 0;
        for (int i = 0; i < a.length; i++) {
            suma += a[i] * b[i];
        }
        return suma;
    }
}
