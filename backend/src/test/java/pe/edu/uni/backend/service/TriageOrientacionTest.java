package pe.edu.uni.backend.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import pe.edu.uni.backend.adapter.GuiaSintomas;
import pe.edu.uni.backend.entity.Especialidad;
import pe.edu.uni.backend.factory.MockTriageCreator;
import pe.edu.uni.backend.repository.EspecialidadRepository;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Tarea 2: el proveedor simulado orienta por síntomas, con una orientación propia por especialidad. */
class TriageOrientacionTest {
    private static final Map<Integer, String> CATALOGO = new LinkedHashMap<>();

    static {
        CATALOGO.put(2, "Cardiología");
        CATALOGO.put(4, "Dermatología");
        CATALOGO.put(5, "Ginecología");
        CATALOGO.put(1, "Medicina General");
        CATALOGO.put(3, "Pediatría");
    }

    private final EspecialidadRepository repositorio = mock(EspecialidadRepository.class);
    private TriageService servicio;

    @BeforeEach
    void prepararCatalogoCompleto() {
        var especialidades = CATALOGO.entrySet().stream().map(entrada -> {
            Especialidad especialidad = new Especialidad();
            especialidad.setId(entrada.getKey());
            especialidad.setNombre(entrada.getValue());
            especialidad.setHabilitada(true);
            when(repositorio.findById(entrada.getKey())).thenReturn(Optional.of(especialidad));
            return especialidad;
        }).toList();
        when(repositorio.findByHabilitadaTrueOrderByNombreAsc()).thenReturn(especialidades);
        servicio = new TriageService(new EmergencyDetectionService("dolor toracico"), new TriageFallbackService(),
                new MockTriageCreator().createProvider(), repositorio);
    }

    @ParameterizedTest(name = "«{0}» orienta a {1}")
    @CsvSource(delimiter = '|', value = {
            "Siento palpitaciones y tengo la presión alta | Cardiología",
            "Me salió un sarpullido con picazón en el brazo | Dermatología",
            "Tengo un retraso en mi menstruación | Ginecología",
            "Tengo tos y dolor de garganta desde ayer | Medicina General",
            "Mi hija tiene fiebre desde anoche | Pediatría"
    })
    void consultaConSintomasComunesDevuelveLaEspecialidadEsperadaYSuOrientacion(String consulta, String esperada) {
        var respuesta = servicio.orientar(consulta);

        assertThat(respuesta.emergencia()).isFalse();
        assertThat(respuesta.fallback()).isFalse();
        assertThat(respuesta.especialidad().nombre()).isEqualTo(esperada);
        assertThat(respuesta.orientacion()).isEqualTo(GuiaSintomas.orientacion(esperada))
                .endsWith(GuiaSintomas.AVISO);
    }

    @Test
    void cadaEspecialidadDelCatalogoTieneUnaOrientacionDistintaYSinDiagnosticoNiReceta() {
        var orientaciones = new HashSet<String>();
        for (String nombre : CATALOGO.values()) {
            String orientacion = GuiaSintomas.orientacion(nombre);
            assertThat(orientaciones.add(orientacion)).as("orientación propia de %s", nombre).isTrue();
            assertThat(GuiaSintomas.normalizar(orientacion))
                    .doesNotContain("diagnostico", "padeces", "toma ", "medicamento", "dosis", "tratamiento");
        }
        assertThat(orientaciones).doesNotContain(GuiaSintomas.orientacion("Especialidad sin guía"));
    }

    @Test
    void consultaSinTerminosReconociblesNoSugiereEspecialidad() {
        var respuesta = servicio.orientar("Consulta ficticia sin especialidad");

        assertThat(respuesta.fallback()).isFalse();
        assertThat(respuesta.especialidad()).isNull();
        assertThat(respuesta.orientacion()).isEqualTo(TriageFallbackService.MENSAJE_SIN_COINCIDENCIA);
    }
}
