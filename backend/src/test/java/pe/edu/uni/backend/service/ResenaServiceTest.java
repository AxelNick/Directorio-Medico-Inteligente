package pe.edu.uni.backend.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import pe.edu.uni.backend.dto.CrearResenaRequest;
import pe.edu.uni.backend.dto.PaginaResenasResponse;
import pe.edu.uni.backend.dto.ResenaPublicaResponse;
import pe.edu.uni.backend.dto.ResumenReputacion;
import pe.edu.uni.backend.entity.EstadoVisibilidadResena;
import pe.edu.uni.backend.entity.Medico;
import pe.edu.uni.backend.entity.Resena;
import pe.edu.uni.backend.entity.Usuario;
import pe.edu.uni.backend.event.ResenaEstadoCambiadoEvent;
import pe.edu.uni.backend.exception.RecursoNoEncontradoException;
import pe.edu.uni.backend.repository.MedicoRepository;
import pe.edu.uni.backend.repository.ResenaRepository;
import pe.edu.uni.backend.repository.UsuarioRepository;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Pruebas unitarias de ResenaService con Mockito (tarea 12). */
@ExtendWith(MockitoExtension.class)
class ResenaServiceTest {

    @Mock ResenaRepository resenaRepository;
    @Mock UsuarioRepository usuarioRepository;
    @Mock MedicoRepository medicoRepository;
    @Mock DirectorioService directorioService;
    @Mock ReputacionService reputacionService;
    @Mock ApplicationEventPublisher eventos;

    private ResenaService service;

    @BeforeEach
    void setUp() {
        service = new ResenaService(resenaRepository, usuarioRepository, medicoRepository,
                directorioService, reputacionService, eventos);
    }

    @Test
    void crearGuardaResenaPendienteRecortaComentarioYPublicaEvento() {
        Medico medico = medico(15);
        Usuario paciente = usuario(7, "paciente@uni.edu.pe");
        when(directorioService.buscarPublicable(15)).thenReturn(medico);
        when(usuarioRepository.findByUsername("paciente@uni.edu.pe")).thenReturn(Optional.of(paciente));
        when(resenaRepository.saveAndFlush(any(Resena.class))).thenAnswer(inv -> {
            Resena r = inv.getArgument(0);
            r.setId(42L);
            return r;
        });

        ResenaPublicaResponse resp = service.crear(15, "paciente@uni.edu.pe",
                new CrearResenaRequest(5, "  Excelente trato profesional  "));

        assertThat(resp.id()).isEqualTo(42L);
        assertThat(resp.puntuacion()).isEqualTo(5);
        assertThat(resp.comentario()).isEqualTo("Excelente trato profesional");

        ArgumentCaptor<Resena> captor = ArgumentCaptor.forClass(Resena.class);
        verify(resenaRepository).saveAndFlush(captor.capture());
        assertThat(captor.getValue().getEstadoVisibilidad()).isEqualTo(EstadoVisibilidadResena.PENDIENTE_REVISION);
        verify(eventos).publishEvent(new ResenaEstadoCambiadoEvent(
                15, 42L, null, EstadoVisibilidadResena.PENDIENTE_REVISION));
    }

    @Test
    void crearPropagaConflictoDeIntegridadAnteResenaDuplicadaPorPacienteYMedico() {
        Medico medico = medico(15);
        Usuario paciente = usuario(7, "paciente@uni.edu.pe");
        when(directorioService.buscarPublicable(15)).thenReturn(medico);
        when(usuarioRepository.findByUsername("paciente@uni.edu.pe")).thenReturn(Optional.of(paciente));
        when(resenaRepository.saveAndFlush(any(Resena.class)))
                .thenThrow(new DataIntegrityViolationException("uk_resena_paciente_medico"));

        assertThatThrownBy(() -> service.crear(15, "paciente@uni.edu.pe", new CrearResenaRequest(4, "Segunda vez")))
                .isInstanceOf(DataIntegrityViolationException.class);
        verify(eventos, never()).publishEvent(any());
    }

    @Test
    void crearRechazaCuentaDePacienteInexistente() {
        when(directorioService.buscarPublicable(15)).thenReturn(medico(15));
        when(usuarioRepository.findByUsername("fantasma@uni.edu.pe")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.crear(15, "fantasma@uni.edu.pe", new CrearResenaRequest(5, "Bien")))
                .isInstanceOf(RecursoNoEncontradoException.class);
        verify(resenaRepository, never()).saveAndFlush(any());
    }

    @Test
    void listarPublicasConsultaSoloResenasVisiblesYDevuelveResumen() {
        when(directorioService.buscarPublicable(15)).thenReturn(medico(15));
        Resena visible = new Resena();
        visible.setId(9L);
        visible.setPuntuacion(5);
        visible.setComentario("Muy puntual");
        visible.setEstadoVisibilidad(EstadoVisibilidadResena.VISIBLE);
        when(resenaRepository.findByMedicoIdAndEstadoVisibilidad(eq(15), eq(EstadoVisibilidadResena.VISIBLE), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(visible)));
        when(reputacionService.consultar(15)).thenReturn(new ResumenReputacion(15, 5.0, 1L));

        PaginaResenasResponse pagina = service.listarPublicas(15, 0, 5);

        assertThat(pagina.total()).isEqualTo(1L);
        assertThat(pagina.promedio()).isEqualTo(5.0);
        assertThat(pagina.items()).hasSize(1);
        assertThat(pagina.items().getFirst().comentario()).isEqualTo("Muy puntual");
    }

    @Test
    void reputacionPropiaDevuelve404SiNoExistePerfilMedico() {
        when(medicoRepository.findByUsuarioUsername("sinperfil@uni.edu.pe")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.reputacionPropia("sinperfil@uni.edu.pe", 0, 5))
                .isInstanceOf(RecursoNoEncontradoException.class);
    }

    private static Medico medico(int id) {
        Medico m = new Medico();
        m.setId(id);
        return m;
    }

    private static Usuario usuario(int id, String username) {
        Usuario u = new Usuario();
        u.setId(id);
        u.setUsername(username);
        return u;
    }
}
