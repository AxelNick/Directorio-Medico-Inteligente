package pe.edu.uni.backend.service;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LimiteSolicitudesTriageTest {
    private final AtomicLong ahoraMs = new AtomicLong(1_000_000);
    private final Clock reloj = new Clock() {
        @Override public java.time.ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(java.time.ZoneId zone) { return this; }
        @Override public Instant instant() { return Instant.ofEpochMilli(ahoraMs.get()); }
    };

    @Test
    void permiteHastaElMaximoYLuegoRechazaConElTiempoDeEspera() {
        var limite = new LimiteSolicitudesTriage(3, 60, reloj);

        for (int i = 0; i < 3; i++) {
            assertThat(limite.segundosDeEsperaTrasRegistrar("cliente-a")).isZero();
        }
        ahoraMs.addAndGet(20_000);
        assertThat(limite.segundosDeEsperaTrasRegistrar("cliente-a")).isEqualTo(40);
    }

    @Test
    void cadaClienteTieneSuPropioConsumo() {
        var limite = new LimiteSolicitudesTriage(1, 60, reloj);

        assertThat(limite.segundosDeEsperaTrasRegistrar("cliente-a")).isZero();
        assertThat(limite.segundosDeEsperaTrasRegistrar("cliente-a")).isPositive();
        assertThat(limite.segundosDeEsperaTrasRegistrar("cliente-b")).isZero();
    }

    @Test
    void alTerminarLaVentanaElClienteVuelveAConsultar() {
        var limite = new LimiteSolicitudesTriage(1, 60, reloj);
        limite.segundosDeEsperaTrasRegistrar("cliente-a");
        assertThat(limite.segundosDeEsperaTrasRegistrar("cliente-a")).isPositive();

        ahoraMs.addAndGet(60_000);

        assertThat(limite.segundosDeEsperaTrasRegistrar("cliente-a")).isZero();
    }

    @Test
    void rechazaUnaConfiguracionNoPositiva() {
        assertThatThrownBy(() -> new LimiteSolicitudesTriage(0, 60, reloj))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new LimiteSolicitudesTriage(5, 0, reloj))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
