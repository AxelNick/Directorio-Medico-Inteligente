package pe.edu.uni.backend.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import pe.edu.uni.backend.config.TriageIaProperties;
import pe.edu.uni.backend.entity.AjusteTriage;
import pe.edu.uni.backend.entity.ClaveLlm;
import pe.edu.uni.backend.exception.ApiException;
import pe.edu.uni.backend.exception.ConflictoException;
import pe.edu.uni.backend.repository.AjusteTriageRepository;
import pe.edu.uni.backend.repository.ClaveLlmRepository;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Las claves se administran en caliente, se guardan cifradas y nunca se exponen. */
class ClavesLlmServiceTest {
    private static final String CLAVE = "AIzaSyEnsayoNoRealParaPruebas000001";
    private static final String DEL_ENV = "AIzaSyEnsayoNoRealDelEntorno0000002";

    private final List<ClaveLlm> tabla = new ArrayList<>();
    private final AtomicLong secuencia = new AtomicLong();
    private final ClaveLlmRepository repositorio = mock(ClaveLlmRepository.class);
    private final AjusteTriageRepository ajustes = mock(AjusteTriageRepository.class);
    private final AuditoriaService auditoria = mock(AuditoriaService.class);
    private final CifradoClaves cifrado = new CifradoClaves("secreto-de-ensayo");
    private ClavesLlmService servicio;

    @BeforeEach
    void preparar() throws Exception {
        when(repositorio.save(any(ClaveLlm.class))).thenAnswer(i -> {
            ClaveLlm clave = i.getArgument(0);
            if (clave.getId() == null) {
                Field id = ClaveLlm.class.getDeclaredField("id");
                id.setAccessible(true);
                id.set(clave, secuencia.incrementAndGet());
                tabla.add(clave);
            }
            return clave;
        });
        when(repositorio.findAllByOrderByIdAsc()).thenAnswer(i -> List.copyOf(tabla));
        when(repositorio.findByHuella(anyString()))
                .thenAnswer(i -> tabla.stream().filter(c -> c.getHuella().equals(i.getArgument(0))).findFirst());
        when(repositorio.findById(anyLong()))
                .thenAnswer(i -> tabla.stream().filter(c -> c.getId().equals(i.getArgument(0))).findFirst());
        doAnswer(i -> tabla.remove(i.<ClaveLlm>getArgument(0))).when(repositorio).delete(any(ClaveLlm.class));
        when(ajustes.findById(AjusteTriage.UNICO)).thenReturn(Optional.empty());
        servicio = crear("simulado");
    }

    private ClavesLlmService crear(String proveedor) {
        var propiedades = new TriageIaProperties();
        propiedades.getGemini().setApiKeys(List.of(DEL_ENV));
        return new ClavesLlmService(repositorio, ajustes, cifrado, propiedades, proveedor, auditoria);
    }

    @Test
    void laClaveSeGuardaCifradaYSeUsaSinReiniciar() {
        var nueva = servicio.agregar("Cuenta de Ana", "  " + CLAVE + " ", "admin");

        assertThat(nueva.getCifrada()).isNotBlank().doesNotContain(CLAVE);
        assertThat(nueva.getFinal4()).isEqualTo("0001");
        assertThat(servicio.activas()).extracting(ClavesLlmService.ClaveUtilizable::valor).containsExactlyInAnyOrder(DEL_ENV, CLAVE);
        verify(auditoria).registrarEvento(eq("admin"), eq("CREAR"), eq("Clave LLM"), eq("huella"), isNull(),
                contains(nueva.getHuella()));
        verify(auditoria, never()).registrarEvento(anyString(), anyString(), anyString(), anyString(), any(), contains(CLAVE));
    }

    @Test
    void apagarYBorrarSacanLaClaveDelUso() {
        var nueva = servicio.agregar("Ana", CLAVE, "admin");
        servicio.activas();

        servicio.cambiarEstado(nueva.getId(), false, "admin");
        assertThat(servicio.activas()).extracting(ClavesLlmService.ClaveUtilizable::valor).containsExactly(DEL_ENV);

        var delEntorno = servicio.todas().stream().filter(c -> c.getOrigen() == ClaveLlm.Origen.ENTORNO).findFirst().orElseThrow();
        servicio.cambiarEstado(delEntorno.getId(), false, "admin");
        assertThat(servicio.activas()).isEmpty();
        assertThatThrownBy(() -> servicio.eliminar(delEntorno.getId(), "admin")).isInstanceOf(ConflictoException.class);

        servicio.eliminar(nueva.getId(), "admin");
        assertThat(servicio.todas()).extracting(ClaveLlm::getOrigen).containsExactly(ClaveLlm.Origen.ENTORNO);
    }

    @Test
    void rechazaDuplicadasYFormatosInvalidos() {
        servicio.agregar("Ana", CLAVE, "admin");

        assertThatThrownBy(() -> servicio.agregar("Otra", CLAVE, "admin")).isInstanceOf(ConflictoException.class);
        assertThatThrownBy(() -> servicio.agregar("Corta", "abc", "admin")).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> servicio.agregar("Espacios", "AIza con espacios dentro 1234567", "admin"))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> servicio.cambiarEstado(99L, true, "admin")).isInstanceOf(ApiException.class);
        // Formato nuevo de Google AI Studio, con punto: "AQ." seguido de la clave (valor ficticio).
        assertThat(servicio.agregar("Formato AQ", "AQ.EnsayoNoReal_Formato-Nuevo0000000000003", "admin")).isNotNull();
    }

    @Test
    void conOtraLlaveDeCifradoLaClaveQuedaIlegibleYNoSeUsa() {
        var nueva = servicio.agregar("Ana", CLAVE, "admin");
        var otraInstalacion = new ClavesLlmService(repositorio, ajustes, new CifradoClaves("otro-secreto"),
                new TriageIaProperties(), "simulado", auditoria);

        assertThat(otraInstalacion.legible(nueva)).isFalse();
        assertThat(otraInstalacion.activas()).isEmpty();
    }

    @Test
    void elInterruptorArrancaSegunElProveedorYSeCambiaEnCaliente() {
        assertThat(servicio.usarLlm()).isFalse();
        assertThat(crear("gemini").usarLlm()).isTrue();

        assertThat(servicio.cambiarUsarLlm(true, "admin")).isTrue();
        assertThat(servicio.usarLlm()).isTrue();
        verify(ajustes).save(any(AjusteTriage.class));
        verify(auditoria).registrarEvento("admin", "ACTUALIZAR", "Asistente", "usarLlm", "false", "true");
    }
}
