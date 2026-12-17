package pe.edu.uni.backend.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import pe.edu.uni.backend.dto.ActualizarEspecialidadRequest;
import pe.edu.uni.backend.dto.CrearEspecialidadRequest;
import pe.edu.uni.backend.entity.Especialidad;
import pe.edu.uni.backend.event.DirectorioMedicoCambiadoEvent;
import pe.edu.uni.backend.exception.ConflictoException;
import pe.edu.uni.backend.exception.RecursoNoEncontradoException;
import pe.edu.uni.backend.exception.ValidacionException;
import pe.edu.uni.backend.repository.EspecialidadRepository;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Pruebas unitarias de EspecialidadService con Mockito (tarea 12). */
@ExtendWith(MockitoExtension.class)
class EspecialidadServiceTest {

    @Mock EspecialidadRepository especialidadRepository;
    @Mock ApplicationEventPublisher eventos;

    private EspecialidadService service;

    @BeforeEach
    void setUp() {
        service = new EspecialidadService(especialidadRepository, eventos);
    }

    @Test
    void listarHabilitadasYListarTodasDeleganAlRepositorio() {
        Especialidad cardio = especialidad(1, "Cardiologia", true);
        Especialidad inactiva = especialidad(2, "Antigua", false);
        when(especialidadRepository.findByHabilitadaTrueOrderByNombreAsc()).thenReturn(List.of(cardio));
        when(especialidadRepository.findAllByOrderByIdAsc()).thenReturn(List.of(cardio, inactiva));

        assertThat(service.listarHabilitadas()).containsExactly(cardio);
        assertThat(service.listarTodas()).containsExactly(cardio, inactiva);
    }

    @Test
    void crearNormalizaNombreYHabilitaPorDefecto() {
        when(especialidadRepository.existsByNombreIgnoreCase("Neurología")).thenReturn(false);
        when(especialidadRepository.save(any(Especialidad.class))).thenAnswer(inv -> {
            Especialidad e = inv.getArgument(0);
            e.setId(10);
            return e;
        });

        Especialidad creada = service.crear(new CrearEspecialidadRequest("  Neurología  "));

        assertThat(creada.getId()).isEqualTo(10);
        assertThat(creada.getNombre()).isEqualTo("Neurología");
        assertThat(creada.getHabilitada()).isTrue();
    }

    @Test
    void crearRechazaDuplicadoYNombreVacio() {
        when(especialidadRepository.existsByNombreIgnoreCase("Cardiología")).thenReturn(true);

        assertThatThrownBy(() -> service.crear(new CrearEspecialidadRequest("Cardiología")))
                .isInstanceOf(ConflictoException.class);
        assertThatThrownBy(() -> service.crear(new CrearEspecialidadRequest("   ")))
                .isInstanceOf(ValidacionException.class);
        verify(especialidadRepository, never()).save(any());
    }

    @Test
    void actualizarAplicaBorradoLogicoYPublicaInvalidacionDeCache() {
        Especialidad existente = especialidad(3, "Pediatría", true);
        when(especialidadRepository.findById(3)).thenReturn(Optional.of(existente));
        when(especialidadRepository.existsByNombreIgnoreCaseAndIdNot("Pediatría Clínica", 3)).thenReturn(false);
        when(especialidadRepository.save(existente)).thenReturn(existente);

        Especialidad actualizada = service.actualizar(3, new ActualizarEspecialidadRequest("  Pediatría Clínica ", false));

        assertThat(actualizada.getNombre()).isEqualTo("Pediatría Clínica");
        assertThat(actualizada.getHabilitada()).isFalse();
        verify(eventos).publishEvent(new DirectorioMedicoCambiadoEvent(null));
    }

    @Test
    void actualizarRechazaInexistenteYNombreDuplicadoDeOtraEspecialidad() {
        when(especialidadRepository.findById(99)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.actualizar(99, new ActualizarEspecialidadRequest("Traumatología", true)))
                .isInstanceOf(RecursoNoEncontradoException.class);

        Especialidad existente = especialidad(3, "Pediatría", true);
        when(especialidadRepository.findById(3)).thenReturn(Optional.of(existente));
        when(especialidadRepository.existsByNombreIgnoreCaseAndIdNot("Cardiología", 3)).thenReturn(true);

        assertThatThrownBy(() -> service.actualizar(3, new ActualizarEspecialidadRequest("Cardiología", true)))
                .isInstanceOf(ConflictoException.class);
        verify(eventos, never()).publishEvent(any());
    }

    private static Especialidad especialidad(int id, String nombre, boolean habilitada) {
        Especialidad e = new Especialidad();
        e.setId(id);
        e.setNombre(nombre);
        e.setHabilitada(habilitada);
        return e;
    }
}
