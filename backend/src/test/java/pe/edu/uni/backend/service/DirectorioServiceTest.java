package pe.edu.uni.backend.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import pe.edu.uni.backend.dto.ResumenReputacion;
import pe.edu.uni.backend.entity.EstadoColegiatura;
import pe.edu.uni.backend.entity.EstadoVisibilidadResena;
import pe.edu.uni.backend.entity.Medico;
import pe.edu.uni.backend.exception.RecursoNoEncontradoException;
import pe.edu.uni.backend.exception.ValidacionException;
import pe.edu.uni.backend.repository.MedicoRepository;
import pe.edu.uni.backend.repository.ResenaRepository;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** Tarea 4: directorio público con filtros, paginación, orden y ficha solo de perfiles publicables. */
class DirectorioServiceTest {
    private final MedicoRepository medicos = mock(MedicoRepository.class);
    private final ResenaRepository resenas = mock(ResenaRepository.class);
    private final ReputacionService reputacion = mock(ReputacionService.class);
    private final DirectorioService servicio = new DirectorioService(medicos, resenas, reputacion);

    @Test
    void filtrosCombinadosConsultanUnaPaginaYAdjuntanLaReputacionVisible() {
        var ana = medico(7, "Ana", "Quispe", "CMP-70001");
        var luis = medico(9, "Luis", "Rojas", "CMP-70002");
        paginaDelRepositorio(List.of(ana, luis), 12);
        when(resenas.resumir(List.of(7, 9), EstadoVisibilidadResena.VISIBLE))
                .thenReturn(List.of(new ResumenReputacion(7, 4.5, 2)));

        var pagina = servicio.buscar("ana quispe", 2, "Lima", "CMP-7", 4.0, 1, 5, "apellidos,desc");

        assertThat(pagina.page()).isEqualTo(1);
        assertThat(pagina.size()).isEqualTo(5);
        assertThat(pagina.total()).isEqualTo(12);
        assertThat(pagina.items()).extracting("id").containsExactly(7, 9);
        assertThat(pagina.items().get(0).promedioCalificacion()).isEqualTo(4.5);
        assertThat(pagina.items().get(0).totalResenas()).isEqualTo(2);
        // Sin reseñas visibles el médico se publica igual, con reputación vacía.
        assertThat(pagina.items().get(1).promedioCalificacion()).isNull();
        assertThat(pagina.items().get(1).totalResenas()).isZero();

        var paginacion = paginacionUsada();
        assertThat(paginacion.getPageNumber()).isEqualTo(1);
        assertThat(paginacion.getPageSize()).isEqualTo(5);
        assertThat(paginacion.getSort())
                .isEqualTo(Sort.by(Sort.Direction.DESC, "apellidos").and(Sort.by("id")));
    }

    @Test
    void sinFiltrosUsaElOrdenPorDefectoDelDirectorio() {
        paginaDelRepositorio(List.of(medico(7, "Ana", "Quispe", "CMP-70001")), 1);

        servicio.buscar(null, null, "  ", "", null, 0, 20, null);

        assertThat(paginacionUsada().getSort()).isEqualTo(Sort.by("apellidos", "nombres", "id"));
    }

    @Test
    void paginaVaciaNoConsultaLasResenas() {
        paginaDelRepositorio(List.of(), 0);

        var pagina = servicio.buscar("nadie", null, null, null, null, 0, 20, "id");

        assertThat(pagina.items()).isEmpty();
        assertThat(pagina.total()).isZero();
        verifyNoInteractions(resenas);
    }

    @Test
    void fichaDePerfilNoAprobadoResponde404SinConsultarReputacion() {
        // El repositorio solo devuelve perfiles publicables (aprobados y con colegiatura verificada).
        when(medicos.findOne(anySpecification())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servicio.ficha(15))
                .isInstanceOf(RecursoNoEncontradoException.class)
                .hasMessage("El médico no está disponible")
                .extracting("status").isEqualTo(HttpStatus.NOT_FOUND);
        verifyNoInteractions(reputacion);
    }

    @Test
    void fichaDePerfilPublicableIncluyeSuReputacion() {
        var ana = medico(7, "Ana", "Quispe", "CMP-70001");
        ana.setBiografia(null);
        when(medicos.findOne(anySpecification())).thenReturn(Optional.of(ana));
        when(reputacion.resumenParaFicha(7)).thenReturn(new ResumenReputacion(7, 4.0, 3));

        var ficha = servicio.ficha(7);

        assertThat(ficha.resumen().id()).isEqualTo(7);
        assertThat(ficha.resumen().promedioCalificacion()).isEqualTo(4.0);
        assertThat(ficha.resumen().totalResenas()).isEqualTo(3);
        assertThat(ficha.biografia()).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(doubles = {0.5, 5.1, Double.NaN, Double.POSITIVE_INFINITY})
    void calificacionMinimaFueraDeRangoSeRechazaAntesDeConsultar(double calificacion) {
        assertThatThrownBy(() -> servicio.buscar(null, null, null, null, calificacion, 0, 20, null))
                .isInstanceOf(ValidacionException.class)
                .hasMessage("La calificación mínima debe estar entre 1 y 5");
        verifyNoInteractions(medicos, resenas);
    }

    @ParameterizedTest
    @CsvSource({"-1,20", "0,0", "0,101", "2147483647,100"})
    void paginacionInvalidaSeRechaza(int page, int size) {
        assertThatThrownBy(() -> servicio.buscar(null, null, null, null, null, page, size, null))
                .isInstanceOf(ValidacionException.class)
                .hasMessage("Parámetros de paginación inválidos");
        verifyNoInteractions(medicos, resenas);
    }

    @ParameterizedTest
    @ValueSource(strings = {"correo", "apellidos,arriba", "apellidos,asc,id", "usuario.password"})
    void ordenFueraDeLaListaPermitidaSeRechaza(String orden) {
        assertThatThrownBy(() -> servicio.buscar(null, null, null, null, null, 0, 20, orden))
                .isInstanceOf(ValidacionException.class)
                .hasMessage("Orden del directorio inválido");
        verifyNoInteractions(medicos, resenas);
    }

    @Test
    void nombreDeBusquedaDemasiadoLargoSeRechaza() {
        assertThatThrownBy(() -> servicio.buscar("a".repeat(201), null, null, null, null, 0, 20, null))
                .isInstanceOf(ValidacionException.class);
        verifyNoInteractions(medicos, resenas);
    }

    private void paginaDelRepositorio(List<Medico> contenido, long total) {
        when(medicos.findAll(anySpecification(), any(Pageable.class)))
                .thenAnswer(llamada -> new PageImpl<>(contenido, llamada.getArgument(1), total));
        when(resenas.resumir(anyCollection(), any())).thenReturn(List.of());
    }

    private Pageable paginacionUsada() {
        var captor = ArgumentCaptor.forClass(Pageable.class);
        verify(medicos).findAll(anySpecification(), captor.capture());
        return captor.getValue();
    }

    @SuppressWarnings("unchecked")
    private static Specification<Medico> anySpecification() {
        return any(Specification.class);
    }

    private static Medico medico(int id, String nombres, String apellidos, String colegiatura) {
        Medico medico = new Medico();
        medico.setId(id);
        medico.setNombres(nombres);
        medico.setApellidos(apellidos);
        medico.setColegiatura(colegiatura);
        medico.setEstadoColegiatura(EstadoColegiatura.VERIFICADA);
        return medico;
    }
}
