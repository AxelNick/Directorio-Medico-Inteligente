package pe.edu.uni.backend.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import pe.edu.uni.backend.entity.TerminoTriage;
import pe.edu.uni.backend.entity.TerminoTriage.Tipo;
import pe.edu.uni.backend.exception.ApiException;
import pe.edu.uni.backend.exception.ConflictoException;
import pe.edu.uni.backend.repository.TerminoTriageRepository;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Las reglas se siembran una vez, se editan en caliente y conservan el piso de emergencias. */
class ReglasTriageServiceTest {
    private final List<TerminoTriage> tabla = new ArrayList<>();
    private final AtomicLong secuencia = new AtomicLong();
    private final TerminoTriageRepository repositorio = mock(TerminoTriageRepository.class);
    private final AuditoriaService auditoria = mock(AuditoriaService.class);
    private ReglasTriageService servicio;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void preparar() {
        when(repositorio.count()).thenAnswer(i -> (long) tabla.size());
        when(repositorio.findAll()).thenAnswer(i -> List.copyOf(tabla));
        when(repositorio.findAllByOrderByTipoAscTemaAscIdiomaAscTerminoAsc()).thenAnswer(i -> List.copyOf(tabla));
        when(repositorio.save(any(TerminoTriage.class))).thenAnswer(i -> guardar(i.getArgument(0)));
        when(repositorio.saveAll(any(Iterable.class))).thenAnswer(i -> {
            ((Iterable<TerminoTriage>) i.getArgument(0)).forEach(this::guardar);
            return List.of();
        });
        when(repositorio.existsByTipoAndNormalizado(any(), anyString())).thenAnswer(i -> tabla.stream()
                .anyMatch(t -> t.getTipo() == i.getArgument(0) && t.getNormalizado().equals(i.getArgument(1))));
        when(repositorio.findById(anyLong()))
                .thenAnswer(i -> tabla.stream().filter(t -> t.getId().equals(i.getArgument(0))).findFirst());
        doAnswer(i -> tabla.remove(i.<TerminoTriage>getArgument(0))).when(repositorio).delete(any(TerminoTriage.class));
        servicio = new ReglasTriageService(repositorio, auditoria);
    }

    private TerminoTriage guardar(TerminoTriage termino) {
        try {
            Field id = TerminoTriage.class.getDeclaredField("id");
            id.setAccessible(true);
            id.set(termino, secuencia.incrementAndGet());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        tabla.add(termino);
        return termino;
    }

    @Test
    void siembraLasReglasInicialesEnTresIdiomasUnaSolaVez() {
        var reglas = servicio.reglas();
        servicio.reglas();

        assertThat(reglas.de(Tipo.EMERGENCIA)).contains("dolor de pecho", "chest pain", "dor no peito");
        assertThat(tabla).extracting(TerminoTriage::getIdioma).contains("es", "en", "pt");
        verify(repositorio).saveAll(any());
    }

    @Test
    void agregarYQuitarRigeEnLaSiguienteConsulta() {
        servicio.reglas();
        var nuevo = servicio.agregar(Tipo.PROHIBIDO, "Juegos de azar", "es", "Tinká*", "admin");

        assertThat(nuevo.getNormalizado()).isEqualTo("tinka*");
        assertThat(servicio.reglas().de(Tipo.PROHIBIDO)).contains("tinka*");
        verify(auditoria).registrarEvento(eq("admin"), eq("CREAR"), eq("Regla del asistente"), eq("PROHIBIDO"), isNull(),
                eq("Juegos de azar · es · Tinká*"));

        servicio.eliminar(nuevo.getId(), "admin");
        assertThat(servicio.reglas().de(Tipo.PROHIBIDO)).doesNotContain("tinka*");
    }

    @Test
    void rechazaTerminosDemasiadoAmpliosDuplicadosOIdiomasDesconocidos() {
        assertThatThrownBy(() -> servicio.agregar(Tipo.PROHIBIDO, "x", "es", "a*", "admin")).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> servicio.agregar(Tipo.PROHIBIDO, "x", "es", " ¡! ", "admin")).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> servicio.agregar(Tipo.PROHIBIDO, "x", "klingon", "tinka", "admin")).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> servicio.agregar(Tipo.PROHIBIDO, "x", "es", "POEMA", "admin")).isInstanceOf(ConflictoException.class);
    }

    @Test
    void lasEmergenciasInicialesNoSePuedenQuitarPeroLasAgregadasSi() {
        servicio.reglas();
        var inicial = tabla.stream().filter(t -> t.getTipo() == Tipo.EMERGENCIA).findFirst().orElseThrow();
        assertThatThrownBy(() -> servicio.eliminar(inicial.getId(), "admin")).isInstanceOf(ConflictoException.class);

        var agregada = servicio.agregar(Tipo.EMERGENCIA, "Urgencias", "qu", "sunquy nanay", "admin");
        servicio.eliminar(agregada.getId(), "admin");
        assertThat(servicio.reglas().de(Tipo.EMERGENCIA)).doesNotContain("sunquy nanay");
    }
}
