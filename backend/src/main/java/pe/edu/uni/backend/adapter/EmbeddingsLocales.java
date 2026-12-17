package pe.edu.uni.backend.adapter;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Embeddings léxicos locales por hashing de rasgos: palabras, raíces de 5 letras, trigramas de
 * caracteres y pares de palabras, proyectados a 1024 dimensiones con signo y normalizados.
 * Son deterministas, no requieren modelo descargado ni red y toleran plurales, conjugaciones
 * y errores de tipeo. No capturan sinónimos por sí solos: esos los aporta la memoria que el
 * motor aprende de las respuestas del LLM.
 */
public final class EmbeddingsLocales implements ProveedorEmbeddings {

    public static final int DIMENSIONES = 1024;
    private static final String MODELO = "local-ngramas-v1";

    private static final Set<String> VACIAS = Set.of(
            "a", "al", "de", "del", "el", "la", "las", "lo", "los", "y", "e", "o", "u", "en", "con", "por",
            "para", "que", "se", "me", "mi", "mis", "te", "tu", "tus", "un", "una", "unos", "unas", "es", "son",
            "ya", "muy", "hace", "desde", "tengo", "tiene", "tienen", "estoy", "esta", "este", "esto", "estan",
            "le", "les", "su", "sus", "como", "pero", "mas", "sin", "hay", "ha", "he", "yo", "eso", "cuando");

    @Override
    public float[] vectorizar(String texto) {
        float[] vector = new float[DIMENSIONES];
        List<String> palabras = palabras(texto);
        for (int i = 0; i < palabras.size(); i++) {
            String palabra = palabras.get(i);
            agregar(vector, "p:" + palabra, 1.0f);
            if (palabra.length() > 5) {
                agregar(vector, "r:" + palabra.substring(0, 5), 0.8f);
            }
            String borde = "#" + palabra + "#";
            for (int j = 0; j + 3 <= borde.length(); j++) {
                agregar(vector, "t:" + borde.substring(j, j + 3), 0.35f);
            }
            if (i > 0) {
                agregar(vector, "b:" + palabras.get(i - 1) + "_" + palabra, 0.6f);
            }
        }
        normalizar(vector);
        return vector;
    }

    @Override
    public String modelo() {
        return MODELO;
    }

    static List<String> palabras(String texto) {
        var resultado = new ArrayList<String>();
        if (texto == null) {
            return resultado;
        }
        for (String palabra : GuiaSintomas.normalizar(texto).split(" ")) {
            if (!palabra.isBlank() && !VACIAS.contains(palabra)) {
                resultado.add(palabra);
            }
        }
        return resultado;
    }

    private static void agregar(float[] vector, String rasgo, float peso) {
        int h = mezclar(rasgo.hashCode());
        int indice = Math.floorMod(h, DIMENSIONES);
        vector[indice] += (h & 0x4000_0000) == 0 ? peso : -peso;
    }

    /** Finalizador de MurmurHash3: dispersa bien los hashCode de cadenas cortas. */
    private static int mezclar(int h) {
        h ^= h >>> 16;
        h *= 0x85eb_ca6b;
        h ^= h >>> 13;
        h *= 0xc2b2_ae35;
        h ^= h >>> 16;
        return h;
    }

    private static void normalizar(float[] vector) {
        double norma = 0;
        for (float valor : vector) {
            norma += valor * valor;
        }
        if (norma == 0) {
            return;
        }
        float factor = (float) (1.0 / Math.sqrt(norma));
        for (int i = 0; i < vector.length; i++) {
            vector[i] *= factor;
        }
    }
}
