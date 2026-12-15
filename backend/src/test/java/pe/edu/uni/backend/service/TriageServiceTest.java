package pe.edu.uni.backend.service;

import org.junit.jupiter.api.Test;
import pe.edu.uni.backend.adapter.ProveedorTriageException;
import pe.edu.uni.backend.adapter.TriageProvider;
import pe.edu.uni.backend.entity.Especialidad;
import pe.edu.uni.backend.factory.MockTriageCreator;
import pe.edu.uni.backend.repository.EspecialidadRepository;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class TriageServiceTest {
    private final EspecialidadRepository repositorio = mock(EspecialidadRepository.class);
    private final TriageProvider proveedor = mock(TriageProvider.class);
    private final EmergencyDetectionService emergencia = new EmergencyDetectionService("dolor toracico");

    @Test
    void emergenciaSeResuelveAntesDeLeerCatalogoOInvocarProveedor() {
        var respuesta = servicio(proveedor).orientar("Prueba de dolor torácico");
        assertThat(respuesta.emergencia()).isTrue();
        assertThat(respuesta.fallback()).isFalse();
        assertThat(respuesta.especialidad()).isNull();
        verifyNoInteractions(proveedor, repositorio);
    }

    @Test
    void simuladoOrientaSoloConIdActivoDelCatalogo() {
        var cardio = prepararCatalogo();
        var respuesta = servicio(new MockTriageCreator().createProvider()).orientar("Consulta ficticia: CARDIOLOGIA");
        assertThat(respuesta.especialidad().id()).isEqualTo(2);
        assertThat(respuesta.fallback()).isFalse();
        cardio.setHabilitada(false);
        assertThat(servicio(new MockTriageCreator().createProvider()).orientar("Cardiología").fallback()).isTrue();
    }

    @Test
    void salidaInvalidaYErroresDelProveedorDanOrientacionManual() {
        prepararCatalogo();
        when(proveedor.sugerir(anyString(), anyList())).thenReturn(Optional.of(99));
        assertThat(servicio(proveedor).orientar("Consulta ficticia").fallback()).isTrue();
        when(proveedor.sugerir(anyString(), anyList())).thenThrow(new ProveedorTriageException("timeout"));
        var resultado = servicio(proveedor).orientar("Consulta ficticia");
        assertThat(resultado.fallback()).isTrue();
        assertThat(resultado.especialidad()).isNull();
    }

    @Test
    void fallbackConservaLaEspecialidadSiElProveedorFallaYLaConsultaLaIdentifica() {
        prepararCatalogo();
        when(proveedor.sugerir(anyString(), anyList())).thenThrow(new ProveedorTriageException("timeout"));

        var respuesta = servicio(proveedor).orientar("Siento palpitaciones desde ayer");

        assertThat(respuesta.emergencia()).isFalse();
        assertThat(respuesta.fallback()).isTrue();
        assertThat(respuesta.especialidad().id()).isEqualTo(2);
        assertThat(respuesta.especialidad().nombre()).isEqualTo("Cardiología");
        assertThat(respuesta.orientacion()).isEqualTo(TriageFallbackService.MENSAJE_FALLBACK_CON_ESPECIALIDAD);
    }

    @Test
    void fallbackSinEspecialidadCuandoElProveedorFallaYLaConsultaNoLaIdentifica() {
        prepararCatalogo();
        when(proveedor.sugerir(anyString(), anyList())).thenThrow(new ProveedorTriageException("http_503"));

        var respuesta = servicio(proveedor).orientar("Consulta ficticia");

        assertThat(respuesta.fallback()).isTrue();
        assertThat(respuesta.especialidad()).isNull();
        assertThat(respuesta.orientacion()).isEqualTo(TriageFallbackService.MENSAJE_FALLBACK);
    }

    @Test
    void sinCoincidenciaNoSeInformaComoProveedorNoDisponible() {
        prepararCatalogo();
        when(proveedor.sugerir(anyString(), anyList())).thenReturn(Optional.empty());

        var respuesta = servicio(proveedor).orientar("Consulta ficticia");

        assertThat(respuesta.emergencia()).isFalse();
        assertThat(respuesta.fallback()).isFalse();
        assertThat(respuesta.especialidad()).isNull();
        assertThat(respuesta.orientacion()).isEqualTo(TriageFallbackService.MENSAJE_SIN_COINCIDENCIA)
                .isNotEqualTo(TriageFallbackService.MENSAJE_FALLBACK)
                .doesNotContain("no esta disponible");
    }

    @Test
    void simuladoConFraseDeCaidaProduceFallbackConEspecialidad() {
        prepararCatalogo();
        var simulado = new MockTriageCreator("simular caída").createProvider();

        var respuesta = servicio(simulado).orientar("Simular caida con palpitaciones");

        assertThat(respuesta.fallback()).isTrue();
        assertThat(respuesta.especialidad().id()).isEqualTo(2);
    }

    private Especialidad prepararCatalogo() {
        Especialidad cardio = new Especialidad();
        cardio.setId(2);
        cardio.setNombre("Cardiología");
        cardio.setHabilitada(true);
        when(repositorio.findByHabilitadaTrueOrderByNombreAsc()).thenReturn(List.of(cardio));
        when(repositorio.findById(2)).thenReturn(Optional.of(cardio));
        return cardio;
    }

    private TriageService servicio(TriageProvider producto) {
        return new TriageService(emergencia, new TriageFallbackService(), producto, repositorio);
    }
}
