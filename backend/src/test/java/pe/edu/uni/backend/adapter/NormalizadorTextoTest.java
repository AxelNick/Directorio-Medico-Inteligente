package pe.edu.uni.backend.adapter;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** Los disfraces habituales no esquivan el filtro. */
class NormalizadorTextoTest {

    @Test
    void quitaTildesSignosYRepeticiones() {
        assertThat(NormalizadorTexto.base("¡Hólaaaa, DOCTOR!")).isEqualTo("hola doctor");
    }

    @Test
    void conviertePalabrasConCifrasYSimbolos() {
        assertThat(NormalizadorTexto.paraBuscar("Resuelve la d3r1v4da")).contains(" resuelve la derivada ");
        assertThat(NormalizadorTexto.paraBuscar("p@st1ll@s")).contains(" pastillas ");
        // Las cifras sueltas no se tocan: "15 años" sigue siendo un número.
        assertThat(NormalizadorTexto.paraBuscar("tengo 15 años")).isEqualTo(" tengo 15 anos ");
    }

    @Test
    void neutralizaLetrasParecidasDeOtrosAlfabetosYCaracteresInvisibles() {
        // "derivada" con е y а cirílicas, y "python" con un espacio de ancho cero en medio.
        assertThat(NormalizadorTexto.base("dеrivаda")).isEqualTo("derivada");
        assertThat(NormalizadorTexto.base("pyt\u200Bhon")).isEqualTo("python");
        // Letras de ancho completo y estilizadas.
        assertThat(NormalizadorTexto.base("ｐｏｅｍａ")).isEqualTo("poema");
        assertThat(NormalizadorTexto.base("𝐩𝐨𝐞𝐦𝐚")).isEqualTo("poema");
    }

    @Test
    void cuentaPalabras() {
        assertThat(NormalizadorTexto.palabras("  Hola,   buenas tardes ")).isEqualTo(3);
        assertThat(NormalizadorTexto.palabras(null)).isZero();
    }
}
