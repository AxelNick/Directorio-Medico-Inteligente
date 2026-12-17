package pe.edu.uni.backend.adapter;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class EmbeddingsLocalesTest {
    private final EmbeddingsLocales embeddings = new EmbeddingsLocales();

    private double similitud(String a, String b) {
        return ProveedorEmbeddings.similitud(embeddings.vectorizar(a), embeddings.vectorizar(b));
    }

    @Test
    void vectorEstaNormalizadoYEsDeterminista() {
        var vector = embeddings.vectorizar("Me arde la garganta al tragar");
        assertThat(vector).hasSize(EmbeddingsLocales.DIMENSIONES);
        assertThat(ProveedorEmbeddings.similitud(vector, vector)).isCloseTo(1.0, org.assertj.core.data.Offset.offset(1e-5));
        assertThat(embeddings.vectorizar("Me arde la garganta al tragar")).containsExactly(vector);
    }

    @Test
    void toleraTildesMayusculasPluralesYErroresDeTipeo() {
        assertThat(similitud("Me arde la garganta al tragar", "ME ARDE LA GARGÁNTA AL TRAGAR")).isGreaterThan(0.99);
        assertThat(similitud("me arden los ojos cuando leo", "me arde el ojo cuando leo")).isGreaterThan(0.45);
        assertThat(similitud("tengo granitos en la cara", "tengo granitoz en la cara")).isGreaterThan(0.6);
    }

    @Test
    void consultasParecidasSeAcercanMasQueLasDistintas() {
        double parecidas = similitud("se me hinchan los tobillos al final del dia",
                "se me hinchan mucho los tobillos por la tarde");
        double distintas = similitud("se me hinchan los tobillos al final del dia",
                "resolver la derivada de un polinomio");
        assertThat(parecidas).isGreaterThan(distintas + 0.3);
    }

    @Test
    void textoVacioDaVectorNulo() {
        assertThat(embeddings.vectorizar("de la y")).containsOnly(0f);
        assertThat(embeddings.modelo()).isEqualTo("local-ngramas-v1");
    }
}
