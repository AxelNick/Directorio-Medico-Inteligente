package pe.edu.uni.backend.service;

import org.junit.jupiter.api.Test;
import pe.edu.uni.backend.dto.FichaMedicoPublicoResponse;
import pe.edu.uni.backend.dto.ResumenReputacion;
import pe.edu.uni.backend.entity.EstadoVisibilidadResena;
import pe.edu.uni.backend.event.DirectorioMedicoCambiadoEvent;
import pe.edu.uni.backend.event.ResenaEstadoCambiadoEvent;
import pe.edu.uni.backend.repository.ResenaRepository;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

/** Tarea 4: reputación calculada solo con reseñas visibles y cachés invalidadas por evento. */
class ReputacionServiceTest {
    private final ResenaRepository resenas = mock(ResenaRepository.class);
    private final ReputacionService servicio = new ReputacionService(resenas);

    @Test
    void elPromedioSeCalculaSoloConResenasVisibles() {
        when(resenas.resumir(List.of(7), EstadoVisibilidadResena.VISIBLE))
                .thenReturn(List.of(new ResumenReputacion(7, 4.5, 2)));

        var resumen = servicio.consultar(7);

        assertThat(resumen.promedio()).isEqualTo(4.5);
        assertThat(resumen.total()).isEqualTo(2);
        // Ningún otro estado de visibilidad participa en el cálculo.
        verify(resenas).resumir(List.of(7), EstadoVisibilidadResena.VISIBLE);
        verifyNoMoreInteractions(resenas);
    }

    @Test
    void sinResenasVisiblesElResumenQuedaVacio() {
        when(resenas.resumir(anyCollection(), eq(EstadoVisibilidadResena.VISIBLE))).thenReturn(List.of());

        var resumen = servicio.consultar(7);

        assertThat(resumen).isEqualTo(ResumenReputacion.vacio(7));
        assertThat(resumen.promedio()).isNull();
        assertThat(resumen.total()).isZero();
    }

    @Test
    void elResumenParaFichaSeReutilizaSinVolverAlRepositorio() {
        when(resenas.resumir(List.of(7), EstadoVisibilidadResena.VISIBLE))
                .thenReturn(List.of(new ResumenReputacion(7, 5.0, 1)));

        var primero = servicio.resumenParaFicha(7);
        var segundo = servicio.resumenParaFicha(7);

        assertThat(segundo).isSameAs(primero);
        verify(resenas, times(1)).resumir(List.of(7), EstadoVisibilidadResena.VISIBLE);
    }

    @Test
    void elEventoDeResenaInvalidaSoloElResumenDelMedicoAfectado() {
        when(resenas.resumir(List.of(7), EstadoVisibilidadResena.VISIBLE))
                .thenReturn(List.of(new ResumenReputacion(7, 5.0, 1)))
                .thenReturn(List.of(new ResumenReputacion(7, 3.0, 2)));
        when(resenas.resumir(List.of(8), EstadoVisibilidadResena.VISIBLE))
                .thenReturn(List.of(new ResumenReputacion(8, 4.0, 1)));
        servicio.resumenParaFicha(7);
        servicio.resumenParaFicha(8);

        servicio.actualizar(new ResenaEstadoCambiadoEvent(7, 31L,
                EstadoVisibilidadResena.PENDIENTE_REVISION, EstadoVisibilidadResena.VISIBLE));

        assertThat(servicio.resumenParaFicha(7)).isEqualTo(new ResumenReputacion(7, 3.0, 2));
        assertThat(servicio.resumenParaFicha(8)).isEqualTo(new ResumenReputacion(8, 4.0, 1));
        verify(resenas, times(2)).resumir(List.of(7), EstadoVisibilidadResena.VISIBLE);
        verify(resenas, times(1)).resumir(List.of(8), EstadoVisibilidadResena.VISIBLE);
    }

    @Test
    void laCacheDeResumenesDescartaElMenosUsadoAlSuperarSuCapacidad() {
        when(resenas.resumir(anyCollection(), eq(EstadoVisibilidadResena.VISIBLE))).thenReturn(List.of());

        for (int id = 1; id <= 257; id++) {
            servicio.resumenParaFicha(id);
        }
        servicio.resumenParaFicha(257);
        servicio.resumenParaFicha(1);

        verify(resenas, times(1)).resumir(List.of(257), EstadoVisibilidadResena.VISIBLE);
        verify(resenas, times(2)).resumir(List.of(1), EstadoVisibilidadResena.VISIBLE);
    }

    @Test
    void laCacheDeFichasSeInvalidaPorEventoDeResenaYDePerfil() {
        var cache = new CacheDirectorio();
        var cargas = new AtomicInteger();
        Runnable pedirFichas = () -> {
            cache.obtener(7, () -> ficha(cargas));
            cache.obtener(8, () -> ficha(cargas));
        };

        pedirFichas.run();
        pedirFichas.run();
        assertThat(cargas).hasValue(2);

        cache.cambiarResena(new ResenaEstadoCambiadoEvent(7, 31L,
                EstadoVisibilidadResena.VISIBLE, EstadoVisibilidadResena.PENDIENTE_REVISION));
        pedirFichas.run();
        assertThat(cargas).hasValue(3);

        cache.cambiarPerfil(new DirectorioMedicoCambiadoEvent(8));
        pedirFichas.run();
        assertThat(cargas).hasValue(4);

        // Un id nulo señala un cambio de catálogo: se descartan todas las fichas.
        cache.cambiarPerfil(new DirectorioMedicoCambiadoEvent(null));
        pedirFichas.run();
        assertThat(cargas).hasValue(6);
    }

    private static FichaMedicoPublicoResponse ficha(AtomicInteger cargas) {
        cargas.incrementAndGet();
        return new FichaMedicoPublicoResponse(null, "", null, List.of(), null);
    }
}
