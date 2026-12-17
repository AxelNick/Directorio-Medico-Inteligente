package pe.edu.uni.backend.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import pe.edu.uni.backend.adapter.ClasificacionTriage;
import pe.edu.uni.backend.adapter.EmbeddingsLocales;
import pe.edu.uni.backend.adapter.ProveedorTriageException;
import pe.edu.uni.backend.adapter.RespuestaColega;
import pe.edu.uni.backend.dto.FuenteResponse;
import pe.edu.uni.backend.adapter.TriageProvider;
import pe.edu.uni.backend.config.TriageIaProperties;
import pe.edu.uni.backend.dto.EspecialidadRefResponse;
import pe.edu.uni.backend.entity.Especialidad;
import pe.edu.uni.backend.repository.EspecialidadRepository;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Motor en tres etapas: filtro, motor local con memoria y LLM con aprendizaje. */
class TriageTresEtapasTest {

    /** LLM de ensayo: registra cada consulta y responde según la función configurada. */
    static class LlmEnsayo implements TriageProvider {
        final List<String> consultas = new ArrayList<>();
        Function<String, ClasificacionTriage> respuesta = mensaje -> new ClasificacionTriage(true, 1);

        @Override
        public Optional<Integer> sugerir(String mensaje, List<EspecialidadRefResponse> catalogo) {
            return Optional.ofNullable(clasificar(mensaje, catalogo).especialidadId());
        }

        final List<String> preguntasColega = new ArrayList<>();
        Function<String, RespuestaColega> colega = mensaje -> new RespuestaColega(true,
                "De acuerdo con la guía de la OMS (2023), ... Verifica la información en la fuente original antes de aplicarla.",
                List.of(new FuenteResponse("who.int", "https://www.who.int/guia")));

        @Override
        public boolean aprendible() {
            return true;
        }

        @Override
        public RespuestaColega consultarColega(String mensaje) {
            preguntasColega.add(mensaje);
            return colega.apply(mensaje);
        }

        @Override
        public ClasificacionTriage clasificar(String mensaje, List<EspecialidadRefResponse> catalogo) {
            consultas.add(mensaje);
            return respuesta.apply(mensaje);
        }
    }

    private final EspecialidadRepository repositorio = mock(EspecialidadRepository.class);
    private final LlmEnsayo llm = new LlmEnsayo();
    private MemoriaTriage memoria;
    private TriageService servicio;

    @BeforeEach
    void preparar() {
        var especialidades = new ArrayList<Especialidad>();
        for (var datos : List.of(List.of(1, "Medicina General"), List.of(2, "Cardiología"), List.of(7, "Traumatología"))) {
            var especialidad = new Especialidad();
            especialidad.setId((Integer) datos.get(0));
            especialidad.setNombre((String) datos.get(1));
            especialidad.setHabilitada(true);
            especialidades.add(especialidad);
        }
        when(repositorio.findByHabilitadaTrueOrderByNombreAsc()).thenReturn(especialidades);
        memoria = MemoriaTriage.enMemoria(new EmbeddingsLocales(), new TriageIaProperties());
        servicio = new TriageService(new EmergencyDetectionService("dolor toracico"), new TriageFallbackService(),
                llm, repositorio, new FiltroAlcanceTriage(), memoria);
    }

    @Test
    void preguntaDeMatematicasSeRechazaSinConsultarAlLlmNiAprender() {
        var respuesta = servicio.orientar("Resuélveme la derivada de x^2 + 3x");

        assertThat(respuesta.origen()).isEqualTo("filtro");
        assertThat(respuesta.especialidad()).isNull();
        assertThat(respuesta.fallback()).isFalse();
        assertThat(respuesta.orientacion()).isEqualTo(TriageFallbackService.MENSAJE_FUERA_DE_ALCANCE);
        assertThat(llm.consultas).isEmpty();
        assertThat(memoria.tamano()).isZero();
    }

    @Test
    void emergenciaYSaludoNoGastanCuota() {
        assertThat(servicio.orientar("Tengo dolor torácico fuerte").emergencia()).isTrue();
        var saludo = servicio.orientar("Hola, buenas tardes");
        assertThat(saludo.origen()).isEqualTo("filtro");
        assertThat(saludo.orientacion()).isEqualTo(TriageFallbackService.MENSAJE_SIN_SENAL);
        assertThat(llm.consultas).isEmpty();
    }

    @Test
    void guiaDeSintomasResuelveLocalmenteSinLlm() {
        var respuesta = servicio.orientar("Siento palpitaciones por las noches");

        assertThat(respuesta.origen()).isEqualTo("motor_local");
        assertThat(respuesta.especialidad().id()).isEqualTo(2);
        assertThat(llm.consultas).isEmpty();
    }

    @Test
    void consultaNuevaVaAlLlmUnaVezYLaSiguienteParecidaSeResuelveConLaMemoria() {
        llm.respuesta = mensaje -> new ClasificacionTriage(true, 7);

        var primera = servicio.orientar("Me torcí el tobillo jugando y se me hinchó bastante");
        var segunda = servicio.orientar("me torci el tobillo jugando y se hincho bastante ayer");

        assertThat(primera.origen()).isEqualTo("llm");
        assertThat(primera.especialidad().nombre()).isEqualTo("Traumatología");
        assertThat(segunda.origen()).isEqualTo("memoria");
        assertThat(segunda.especialidad().id()).isEqualTo(7);
        assertThat(llm.consultas).hasSize(1);
        assertThat(memoria.tamano()).isEqualTo(1);
    }

    @Test
    void loQueElLlmMarcaFueraDeAlcanceTambienSeAprende() {
        llm.respuesta = mensaje -> ClasificacionTriage.fueraDeAlcance();

        var primera = servicio.orientar("Qué consulta de tarot me recomiendas para la suerte");
        var segunda = servicio.orientar("que consulta de tarot me recomiendas para la suerte hoy");

        assertThat(primera.origen()).isEqualTo("llm");
        assertThat(primera.orientacion()).isEqualTo(TriageFallbackService.MENSAJE_FUERA_DE_ALCANCE);
        assertThat(segunda.origen()).isEqualTo("memoria");
        assertThat(segunda.orientacion()).isEqualTo(TriageFallbackService.MENSAJE_FUERA_DE_ALCANCE);
        assertThat(llm.consultas).hasSize(1);
    }

    @Test
    void sinEspecialidadDelCatalogoSeMemorizaComoBusquedaManual() {
        llm.respuesta = mensaje -> new ClasificacionTriage(true, null);

        servicio.orientar("Necesito una consulta de medicina estética facial");
        var repetida = servicio.orientar("necesito una consulta de medicina estetica facial");

        assertThat(repetida.origen()).isEqualTo("memoria");
        assertThat(repetida.especialidad()).isNull();
        assertThat(repetida.orientacion()).isEqualTo(TriageFallbackService.MENSAJE_SIN_COINCIDENCIA);
        assertThat(llm.consultas).hasSize(1);
    }

    @Test
    void idFueraDelCatalogoNoSeAprendeYDaBusquedaManual() {
        llm.respuesta = mensaje -> new ClasificacionTriage(true, 99);

        var respuesta = servicio.orientar("Tengo molestias raras en la mandíbula al masticar");

        assertThat(respuesta.fallback()).isTrue();
        assertThat(respuesta.especialidad()).isNull();
        assertThat(memoria.tamano()).isZero();
    }

    @Test
    void cuotaAgotadaOProveedorCaidoDaFallbackSinAprender() {
        llm.respuesta = mensaje -> {
            throw new ProveedorTriageException("cuota_agotada");
        };

        var respuesta = servicio.orientar("Tengo molestias raras en la mandíbula al masticar");

        assertThat(respuesta.origen()).isEqualTo("fallback");
        assertThat(respuesta.fallback()).isTrue();
        assertThat(memoria.tamano()).isZero();
    }

    @Test
    void conAprendizajeDesactivadoElLlmSeSigueConsultandoPeroNoSeMemoriza() {
        var propiedades = new TriageIaProperties();
        propiedades.setAprender(false);
        var sinAprender = MemoriaTriage.enMemoria(new EmbeddingsLocales(), propiedades);
        var motor = new TriageService(new EmergencyDetectionService("dolor toracico"), new TriageFallbackService(),
                llm, repositorio, new FiltroAlcanceTriage(), sinAprender);

        motor.orientar("Tengo molestias raras en la mandíbula al masticar");
        motor.orientar("Tengo molestias raras en la mandíbula al masticar");

        assertThat(llm.consultas).hasSize(2);
        assertThat(sinAprender.tamano()).isZero();
    }

    @Test
    void laMemoriaGuardaLaConsultaAnonimizada() {
        assertThat(MemoriaTriage.anonimizar("Soy ana@correo.pe, DNI 45678912, me duele https://x.y/z la muela"))
                .isEqualTo("soy dni me duele la muela");
    }

    @Test
    void laVisitaSoloRecibeLoAprendidoYNuncaConsultaAlLlm() {
        llm.respuesta = mensaje -> new ClasificacionTriage(true, 7, "Podría tratarse de un esguince; observa la hinchazón.", null);

        var antes = servicio.orientar("Me torcí el tobillo jugando y se me hinchó bastante", ModoAsistente.VISITA);
        servicio.orientar("Me torcí el tobillo jugando y se me hinchó bastante", ModoAsistente.PACIENTE);
        var despues = servicio.orientar("me torci el tobillo jugando y se hincho bastante ayer", ModoAsistente.VISITA);

        assertThat(antes.origen()).isEqualTo("visita");
        assertThat(antes.modo()).isEqualTo("visita");
        assertThat(antes.orientacion()).isEqualTo(TriageFallbackService.MENSAJE_SIN_APRENDIZAJE);
        assertThat(antes.recomendacion()).contains("Medicina General", "solo un médico puede evaluarte");
        assertThat(despues.origen()).isEqualTo("memoria");
        assertThat(despues.especialidad().id()).isEqualTo(7);
        assertThat(despues.orientacion()).isEqualTo("Podría tratarse de un esguince; observa la hinchazón.");
        assertThat(llm.consultas).hasSize(1);
    }

    @Test
    void elPacienteRecibeOrientacionDelLlmYElCierreConLaEspecialidad() {
        llm.respuesta = mensaje -> new ClasificacionTriage(true, 7, "Podría ser una lesión de ligamentos.", null);

        var respuesta = servicio.orientar("Me torcí el tobillo jugando y se me hinchó bastante", ModoAsistente.PACIENTE);

        assertThat(respuesta.modo()).isEqualTo("paciente");
        assertThat(respuesta.orientacion()).isEqualTo("Podría ser una lesión de ligamentos.");
        assertThat(respuesta.recomendacion()).startsWith("Para afinar mi orientación, te recomiendo sacar una cita con un especialista en Traumatología");
        assertThat(respuesta.fuentes()).isEmpty();
    }

    @Test
    void siElCatalogoNoTieneLaEspecialidadSeRecomiendaLaSugeridaYMedicinaGeneral() {
        llm.respuesta = mensaje -> new ClasificacionTriage(true, null, "Conviene que lo revise un especialista.", "Dermatología");

        var respuesta = servicio.orientar("Me salieron manchas que pican en los brazos", ModoAsistente.PACIENTE);
        var visita = servicio.orientar("me salieron manchas que pican en los brazos hoy", ModoAsistente.VISITA);

        assertThat(respuesta.especialidad()).isNull();
        assertThat(respuesta.orientacion()).isEqualTo("Conviene que lo revise un especialista.");
        assertThat(respuesta.recomendacion()).contains("especialista en Dermatología", "todavía no está en el directorio",
                "Medicina General");
        assertThat(visita.origen()).isEqualTo("memoria");
        assertThat(visita.recomendacion()).contains("Dermatología");
    }

    @Test
    void fueraDeAlcanceYSaludosNoLlevanCierreDeCita() {
        assertThat(servicio.orientar("Resuélveme la derivada de x^2", ModoAsistente.VISITA).recomendacion()).isNull();
        assertThat(servicio.orientar("Hola", ModoAsistente.PACIENTE).recomendacion()).isNull();
    }

    @Test
    void elMedicoRecibeRespuestaDeColegaConFuentesSinMemorizarNiAlertaDeEmergencia() {
        var respuesta = servicio.orientar("¿Cuál es el manejo inicial del dolor torácico en atención primaria?", ModoAsistente.MEDICO);

        assertThat(respuesta.modo()).isEqualTo("medico");
        assertThat(respuesta.emergencia()).isFalse();
        assertThat(respuesta.origen()).isEqualTo("llm");
        assertThat(respuesta.orientacion()).startsWith("De acuerdo con la guía de la OMS");
        assertThat(respuesta.fuentes()).extracting(FuenteResponse::url).containsExactly("https://www.who.int/guia");
        assertThat(respuesta.recomendacion()).isNull();
        assertThat(llm.consultas).isEmpty();
        assertThat(memoria.tamano()).isZero();
    }

    @Test
    void elMedicoTampocoPuedeUsarloParaTemasAjenos() {
        llm.colega = mensaje -> RespuestaColega.fueraDeAlcance();

        assertThat(servicio.orientar("Escribe un código en Python", ModoAsistente.MEDICO).origen()).isEqualTo("filtro");
        assertThat(llm.preguntasColega).isEmpty();
        var porLlm = servicio.orientar("Recomiéndame una serie para el fin de semana libre", ModoAsistente.MEDICO);
        assertThat(porLlm.orientacion()).isEqualTo(TriageFallbackService.MENSAJE_FUERA_DE_ALCANCE_COLEGA);
    }

    @Test
    void sinCuotaElMedicoRecibeUnAvisoClaro() {
        llm.colega = mensaje -> {
            throw new ProveedorTriageException("cuota_agotada");
        };

        var respuesta = servicio.orientar("¿Primera línea en hipertensión estadio 1?", ModoAsistente.MEDICO);

        assertThat(respuesta.fallback()).isTrue();
        assertThat(respuesta.orientacion()).isEqualTo(TriageFallbackService.MENSAJE_COLEGA_NO_DISPONIBLE);
    }

    @Test
    void elModoSaleDeLaSesion() {
        assertThat(ModoAsistente.de(null)).isEqualTo(ModoAsistente.VISITA);
        assertThat(ModoAsistente.de(sesion("ROLE_PACIENTE"))).isEqualTo(ModoAsistente.PACIENTE);
        assertThat(ModoAsistente.de(sesion("ROLE_ADMIN"))).isEqualTo(ModoAsistente.PACIENTE);
        assertThat(ModoAsistente.de(sesion("ROLE_MEDICO"))).isEqualTo(ModoAsistente.MEDICO);
    }

    private static org.springframework.security.core.Authentication sesion(String rol) {
        return new org.springframework.security.authentication.UsernamePasswordAuthenticationToken("u", null,
                List.of(new org.springframework.security.core.authority.SimpleGrantedAuthority(rol)));
    }

    @Test
    void emergenciasEnOtrosIdiomasSeDetectanSinGastarCuota() {
        for (String mensaje : List.of("I have crushing chest pain and cannot breathe", "Estou com dor no peito e falta de ar")) {
            var respuesta = servicio.orientar(mensaje, ModoAsistente.VISITA);
            assertThat(respuesta.emergencia()).isTrue();
            assertThat(respuesta.origen()).isEqualTo("emergencia");
        }
        assertThat(llm.consultas).isEmpty();
    }

    @Test
    void siGeminiReconoceUnaUrgenciaQueLaListaNoTieneSeMuestraLaAlerta() {
        llm.respuesta = mensaje -> ClasificacionTriage.urgencia();

        var respuesta = servicio.orientar("Mi papá no puede mover la mitad de la cara y habla raro", ModoAsistente.PACIENTE);

        assertThat(respuesta.emergencia()).isTrue();
        assertThat(respuesta.origen()).isEqualTo("llm");
        assertThat(memoria.tamano()).isZero();
    }

    @Test
    void unTextoLargoEnUnIdiomaNoReconocidoLoJuzgaGeminiSoloParaPacientes() {
        llm.respuesta = mensaje -> new ClasificacionTriage(true, 1, "Ti consiglio di farti visitare.", null);
        String italiano = "Ho mal di testa forte da tre giorni";

        var visita = servicio.orientar(italiano, ModoAsistente.VISITA);
        var paciente = servicio.orientar(italiano, ModoAsistente.PACIENTE);
        var saludo = servicio.orientar("Ciao, come stai?", ModoAsistente.PACIENTE);

        assertThat(visita.origen()).isEqualTo("filtro");
        assertThat(paciente.origen()).isEqualTo("llm");
        assertThat(paciente.orientacion()).isEqualTo("Ti consiglio di farti visitare.");
        assertThat(saludo.origen()).isEqualTo("filtro");
        assertThat(llm.consultas).containsExactly(italiano);
    }

    @Test
    void lasVariantesQueDevuelveElLlmSeAprendenYUnaParafrasisNoVuelveAPagar() {
        String original = "Tengo la boca seca todo el tiempo y orino muchas veces en la noche desde hace un mes";
        String parafrasis = "Siempre tengo la boca seca y de noche orino mucho";
        // Sin variantes, la paráfrasis no se parece lo suficiente (similitud léxica de 0,48 en la prueba real).
        llm.respuesta = mensaje -> new ClasificacionTriage(true, 7, "Podría relacionarse con el azúcar en sangre.", null);
        servicio.orientar(original, ModoAsistente.PACIENTE);
        assertThat(servicio.orientar(parafrasis, ModoAsistente.VISITA).origen()).isEqualTo("visita");

        memoria = MemoriaTriage.enMemoria(new EmbeddingsLocales(), new TriageIaProperties());
        servicio = new TriageService(new EmergencyDetectionService("dolor toracico"), new TriageFallbackService(),
                llm, repositorio, new FiltroAlcanceTriage(), memoria);
        llm.respuesta = mensaje -> new ClasificacionTriage(true, 7, "Podría relacionarse con el azúcar en sangre.", null)
                .conVariantes(List.of("Siempre tengo la boca seca y orino mucho de noche",
                        "Paso con sed y me levanto varias veces a orinar en la noche",
                        "Tengo la boca reseca y voy mucho al baño por las noches"));
        servicio.orientar(original, ModoAsistente.PACIENTE);

        var visita = servicio.orientar(parafrasis, ModoAsistente.VISITA);
        assertThat(visita.origen()).isEqualTo("memoria");
        assertThat(visita.orientacion()).isEqualTo("Podría relacionarse con el azúcar en sangre.");
        assertThat(memoria.tamano()).isEqualTo(4);
    }

    /** Embeddings "semánticos" de ensayo: agrupa por la palabra clave que contenga el texto. */
    static class SemanticosEnsayo implements pe.edu.uni.backend.adapter.EmbeddingsSemanticos {
        final List<String> textos = new ArrayList<>();
        boolean caido;

        @Override
        public Optional<float[]> vectorizar(String texto) {
            textos.add(texto);
            if (caido) {
                return Optional.empty();
            }
            if (texto.contains("seca") || texto.contains("sed")) {
                return Optional.of(new float[] {1, 0.02f, 0});
            }
            if (texto.contains("tobillo") || texto.contains("pies")) {
                return Optional.of(new float[] {0, 1, 0.02f});
            }
            return Optional.of(new float[] {0.3f, 0.3f, 1});
        }

        @Override
        public String modelo() {
            return "ensayo";
        }
    }

    @Test
    void laMemoriaPorSignificadoAhorraLaConsultaDelPacienteYNuncaLaUsaLaVisita() {
        var semanticos = new SemanticosEnsayo();
        memoria.usarSemanticos(semanticos);
        llm.respuesta = mensaje -> new ClasificacionTriage(true, 7, "Podría relacionarse con el azúcar en sangre.", null);
        servicio.orientar("Tengo la boca seca todo el tiempo y orino muchas veces en la noche", ModoAsistente.PACIENTE);
        int llamadasAlAprender = semanticos.textos.size();

        var visita = servicio.orientar("Paso con sed todo el día y tengo que orinar a cada rato", ModoAsistente.VISITA);
        assertThat(visita.origen()).isEqualTo("visita");
        assertThat(semanticos.textos).hasSize(llamadasAlAprender);

        var paciente = servicio.orientar("Paso con sed todo el día y tengo que orinar a cada rato", ModoAsistente.PACIENTE);
        assertThat(paciente.origen()).isEqualTo("memoria_semantica");
        assertThat(paciente.orientacion()).isEqualTo("Podría relacionarse con el azúcar en sangre.");
        assertThat(llm.consultas).hasSize(1);
    }

    @Test
    void siLosEmbeddingsFallanOElParecidoNoAlcanzaDecideElLlm() {
        var semanticos = new SemanticosEnsayo();
        memoria.usarSemanticos(semanticos);
        llm.respuesta = mensaje -> new ClasificacionTriage(true, 7, "Orientación.", null);
        servicio.orientar("Tengo la boca seca todo el tiempo y orino muchas veces en la noche", ModoAsistente.PACIENTE);

        assertThat(servicio.orientar("Se me hinchan los tobillos al final del día", ModoAsistente.PACIENTE).origen())
                .isEqualTo("llm");
        semanticos.caido = true;
        assertThat(servicio.orientar("Paso con sed todo el día y tengo que orinar a cada rato", ModoAsistente.PACIENTE).origen())
                .isEqualTo("llm");
        assertThat(llm.consultas).hasSize(3);
    }
}
