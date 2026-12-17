package pe.edu.uni.backend.adapter;

import java.text.Normalizer;
import java.util.Locale;
import java.util.Map;

/**
 * Normaliza el texto antes de compararlo con las reglas del asistente, para que un disfraz no esquive el filtro:
 * <ul>
 *   <li>NFKC: letras de ancho completo o estilizadas (ｄｅｒｉｖａｄａ, 𝐝𝐞𝐫𝐢𝐯𝐚𝐝𝐚) pasan a su forma básica.</li>
 *   <li>Caracteres invisibles de formato (ancho cero, marcas de dirección) se eliminan.</li>
 *   <li>Letras cirílicas y griegas parecidas a las latinas (а, е, о, р, с, ο, ι…) se convierten a latinas,
 *       según la idea de "esqueleto" de Unicode TR39 aplicada solo a la detección, nunca al texto guardado.</li>
 *   <li>Tildes y signos se quitan; letras repetidas tres o más veces se reducen ("holaaaa").</li>
 *   <li>Variante con sustituciones numéricas (d3r1v4da → derivada), solo en palabras que mezclan letras y cifras.</li>
 * </ul>
 */
public final class NormalizadorTexto {

    private static final Map<Character, Character> CONFUSABLES = Map.ofEntries(
            // Cirílico
            Map.entry('а', 'a'), Map.entry('в', 'b'), Map.entry('е', 'e'), Map.entry('ё', 'e'), Map.entry('к', 'k'),
            Map.entry('м', 'm'), Map.entry('н', 'h'), Map.entry('о', 'o'), Map.entry('р', 'p'), Map.entry('с', 'c'),
            Map.entry('т', 't'), Map.entry('у', 'y'), Map.entry('х', 'x'), Map.entry('і', 'i'), Map.entry('ї', 'i'),
            Map.entry('ј', 'j'), Map.entry('ѕ', 's'), Map.entry('ԁ', 'd'), Map.entry('ɡ', 'g'), Map.entry('һ', 'h'),
            Map.entry('ԛ', 'q'), Map.entry('ԝ', 'w'),
            // Griego
            Map.entry('α', 'a'), Map.entry('β', 'b'), Map.entry('ε', 'e'), Map.entry('η', 'n'), Map.entry('ι', 'i'),
            Map.entry('κ', 'k'), Map.entry('ν', 'v'), Map.entry('ο', 'o'), Map.entry('ρ', 'p'), Map.entry('τ', 't'),
            Map.entry('υ', 'u'), Map.entry('χ', 'x'), Map.entry('ω', 'w'));

    private static final Map<Character, Character> SUSTITUCIONES = Map.of(
            '0', 'o', '1', 'i', '3', 'e', '4', 'a', '5', 's', '7', 't', '@', 'a', '$', 's', '!', 'i', '|', 'l');

    private NormalizadorTexto() {}

    /** Forma canónica para guardar términos y comparar: minúsculas, sin tildes, solo letras, cifras y espacios. */
    public static String base(String texto) {
        if (texto == null) {
            return "";
        }
        String limpio = Normalizer.normalize(texto, Normalizer.Form.NFKC).replaceAll("\\p{Cf}", "")
                .toLowerCase(Locale.ROOT);
        var sb = new StringBuilder(limpio.length());
        for (char c : limpio.toCharArray()) {
            sb.append(CONFUSABLES.getOrDefault(c, c));
        }
        return sinSignos(sb.toString());
    }

    /**
     * Texto listo para buscar términos: la forma base y, si difiere, la variante sin sustituciones numéricas,
     * separadas por espacios y con espacios en los extremos.
     */
    public static String paraBuscar(String texto) {
        String base = base(texto);
        String sustituido = base(sustituir(texto));
        return " " + base + " " + (sustituido.equals(base) ? "" : sustituido + " ");
    }

    /** Cantidad de palabras de la forma base. */
    public static int palabras(String texto) {
        String base = base(texto);
        return base.isEmpty() ? 0 : base.split(" ").length;
    }

    private static String sustituir(String texto) {
        if (texto == null) {
            return "";
        }
        String limpio = Normalizer.normalize(texto, Normalizer.Form.NFKC).replaceAll("\\p{Cf}", "").toLowerCase(Locale.ROOT);
        var sb = new StringBuilder();
        for (String palabra : limpio.split("\\s+")) {
            boolean mezcla = palabra.chars().anyMatch(Character::isLetter)
                    && palabra.chars().anyMatch(c -> SUSTITUCIONES.containsKey((char) c));
            if (mezcla) {
                for (char c : palabra.toCharArray()) {
                    sb.append(SUSTITUCIONES.getOrDefault(c, c));
                }
            } else {
                sb.append(palabra);
            }
            sb.append(' ');
        }
        return sb.toString();
    }

    private static String sinSignos(String texto) {
        return Normalizer.normalize(texto, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .replaceAll("[^a-z0-9]+", " ").replaceAll("([a-z])\\1{2,}", "$1").trim();
    }
}
