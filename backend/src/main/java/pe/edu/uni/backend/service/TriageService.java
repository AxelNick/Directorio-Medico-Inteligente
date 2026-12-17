package pe.edu.uni.backend.service;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import pe.edu.uni.backend.adapter.EmbeddingsLocales;
import pe.edu.uni.backend.adapter.GuiaSintomas;
import pe.edu.uni.backend.adapter.NormalizadorTexto;
import pe.edu.uni.backend.adapter.ProveedorTriageException;
import pe.edu.uni.backend.adapter.TriageProvider;
import pe.edu.uni.backend.config.TriageIaProperties;
import pe.edu.uni.backend.dto.EspecialidadRefResponse;
import pe.edu.uni.backend.dto.TriageResponse;
import pe.edu.uni.backend.entity.AlcanceTriage;
import pe.edu.uni.backend.repository.EspecialidadRepository;

import java.util.List;
import java.util.Optional;

/**
 * Asistente de orientación en tres etapas, precedidas por la detección local de emergencias:
 * <ol>
 *   <li>Filtro de alcance: rechaza temas ajenos al propósito médico sin consultar a nadie.</li>
 *   <li>Motor local: guía de síntomas y memoria por embeddings de lo que el LLM ya respondió.</li>
 *   <li>LLM (Gemini u OpenAI): solo si las etapas anteriores no resuelven y hay señales de salud;
 *       su respuesta se valida contra el catálogo y se memoriza para no volver a pagarla.</li>
 * </ol>
 * Con el proveedor simulado la tercera etapa ya es local, así que se conserva el flujo anterior.
 */
@Service
public class TriageService {
    /** Desde cuántas palabras un texto sin señales reconocibles se deja juzgar al LLM (solo pacientes). */
    static final int PALABRAS_PARA_LLM = 4;
    private final EmergencyDetectionService emergencias;
    private final TriageFallbackService fallback;
    private final TriageProvider proveedor;
    private final EspecialidadRepository especialidades;
    private final FiltroAlcanceTriage filtro;
    private final MemoriaTriage memoria;

    @Autowired
    public TriageService(EmergencyDetectionService emergencias, TriageFallbackService fallback,
            TriageProvider proveedor, EspecialidadRepository especialidades, FiltroAlcanceTriage filtro,
            MemoriaTriage memoria) {
        this.emergencias = emergencias;
        this.fallback = fallback;
        this.proveedor = proveedor;
        this.especialidades = especialidades;
        this.filtro = filtro;
        this.memoria = memoria;
    }

    /** Variante con filtro y memoria en memoria, para pruebas unitarias del flujo base. */
    public TriageService(EmergencyDetectionService emergencias, TriageFallbackService fallback,
            TriageProvider proveedor, EspecialidadRepository especialidades) {
        this(emergencias, fallback, proveedor, especialidades, new FiltroAlcanceTriage(),
                MemoriaTriage.enMemoria(new EmbeddingsLocales(), new TriageIaProperties()));
    }

    /** Modo paciente: el flujo completo, que puede consultar al LLM. */
    public TriageResponse orientar(String mensaje) {
        return orientar(mensaje, ModoAsistente.PACIENTE);
    }

    public TriageResponse orientar(String mensaje, ModoAsistente modo) {
        var respuesta = modo == ModoAsistente.MEDICO ? responderColega(mensaje) : orientarPersona(mensaje, modo);
        return respuesta.conModo(modo.clave());
    }

    private TriageResponse orientarPersona(String mensaje, ModoAsistente modo) {
        if (emergencias.detectarEmergencia(mensaje)) {
            return emergencias.construirRespuestaEmergencia().conOrigen("emergencia");
        }
        var catalogo = catalogo();
        if (catalogo.isEmpty()) {
            return fallback.construirFallback(null, "catalogo_vacio").conOrigen("fallback");
        }

        // Etapa 1: filtro de alcance.
        var veredicto = filtro.evaluar(mensaje, catalogo);
        if (veredicto == FiltroAlcanceTriage.Veredicto.FUERA_DE_ALCANCE) {
            return fallback.construirFueraDeAlcance().conOrigen("filtro");
        }
        if (!proveedor.aprendible()) {
            return cerrar(consultarProveedor(mensaje, catalogo), null, catalogo);
        }

        // Etapa 2: motor local (guía de síntomas y memoria aprendida).
        var guia = GuiaSintomas.sugerir(mensaje, catalogo).flatMap(id -> buscarEnCatalogo(id, catalogo));
        if (guia.isPresent()) {
            return cerrar(orientarA(guia.get(), null).conOrigen("motor_local"), null, catalogo);
        }
        var recuerdo = memoria.buscar(mensaje);
        if (recuerdo.isPresent()) {
            var respuesta = desdeMemoria(recuerdo.get(), catalogo);
            if (respuesta.isPresent()) {
                return cerrar(respuesta.get().conOrigen("memoria"), recuerdo.get().especialidadSugerida(), catalogo);
            }
        }
        // Sin señales reconocibles: un saludo pide síntomas; un texto más largo (quizá en otro idioma) lo juzga
        // Gemini para pacientes, porque las listas nunca cubren todos los idiomas.
        if (veredicto == FiltroAlcanceTriage.Veredicto.SIN_SENAL
                && (modo == ModoAsistente.VISITA || NormalizadorTexto.palabras(mensaje) < PALABRAS_PARA_LLM)) {
            return fallback.construirSinSenal().conOrigen("filtro");
        }
        // Las visitas solo reciben lo aprendido: nunca gastan cuota del LLM.
        if (modo == ModoAsistente.VISITA) {
            return cerrar(fallback.construirSinAprendizaje().conOrigen("visita"), null, catalogo);
        }

        // Etapa 2b (solo pacientes): memoria por significado con embeddings de Gemini. Cuesta una llamada de
        // embeddings en lugar de una consulta de generación; si falla o no hay cuota, se sigue al LLM.
        var semantico = memoria.buscarSemantica(mensaje);
        if (semantico.isPresent()) {
            var respuesta = desdeMemoria(semantico.get(), catalogo);
            if (respuesta.isPresent()) {
                return cerrar(respuesta.get().conOrigen("memoria_semantica"), semantico.get().especialidadSugerida(),
                        catalogo);
            }
        }

        // Etapa 3: LLM acotado, con aprendizaje de su respuesta.
        try {
            var clasificacion = proveedor.clasificar(mensaje, catalogo);
            if (clasificacion.emergencia()) {
                return emergencias.construirRespuestaEmergencia().conOrigen("llm");
            }
            if (!clasificacion.enAlcance()) {
                memoria.aprender(mensaje, AlcanceTriage.FUERA_DE_ALCANCE, null);
                return fallback.construirFueraDeAlcance().conOrigen("llm");
            }
            if (clasificacion.especialidadId() == null) {
                memoria.aprender(mensaje, AlcanceTriage.MEDICO, null, clasificacion.orientacion(),
                        clasificacion.especialidadSugerida(), clasificacion.variantes());
                var sinCoincidencia = fallback.construirSinCoincidencia();
                if (clasificacion.orientacion() != null) {
                    sinCoincidencia = sinCoincidencia.conOrientacion(clasificacion.orientacion());
                }
                return cerrar(sinCoincidencia.conOrigen("llm"), clasificacion.especialidadSugerida(), catalogo);
            }
            var especialidad = buscarEnCatalogo(clasificacion.especialidadId(), catalogo);
            if (especialidad.isEmpty()) {
                return cerrar(fallback.construirFallback(null, "sin_especialidad_valida").conOrigen("fallback"), null, catalogo);
            }
            memoria.aprender(mensaje, AlcanceTriage.MEDICO, especialidad.get().id(), clasificacion.orientacion(), null,
                    clasificacion.variantes());
            return cerrar(orientarA(especialidad.get(), clasificacion.orientacion()).conOrigen("llm"), null, catalogo);
        } catch (ProveedorTriageException e) {
            return cerrar(fallback.construirFallback(sugerenciaLocal(mensaje, catalogo), e.getMessage()).conOrigen("fallback"),
                    null, catalogo);
        }
    }

    /** Modo médico: respuesta entre colegas con fuentes. No se memoriza: cada pregunta clínica es distinta. */
    private TriageResponse responderColega(String mensaje) {
        if (filtro.evaluar(mensaje, catalogo()) == FiltroAlcanceTriage.Veredicto.FUERA_DE_ALCANCE) {
            return fallback.construirFueraDeAlcanceColega().conOrigen("filtro");
        }
        if (!proveedor.aprendible()) {
            return fallback.construirColegaNoDisponible("llm_apagado").conOrigen("fallback");
        }
        try {
            var respuesta = proveedor.consultarColega(mensaje);
            if (!respuesta.enAlcance()) {
                return fallback.construirFueraDeAlcanceColega().conOrigen("llm");
            }
            return new TriageResponse(false, false, null, respuesta.texto()).conOrigen("llm").conFuentes(respuesta.fuentes());
        } catch (ProveedorTriageException e) {
            return fallback.construirColegaNoDisponible(e.getMessage()).conOrigen("fallback");
        }
    }

    private List<EspecialidadRefResponse> catalogo() {
        return especialidades.findByHabilitadaTrueOrderByNombreAsc().stream()
                .map(e -> new EspecialidadRefResponse(e.getId(), e.getNombre())).toList();
    }

    /**
     * Cierre de toda orientación a pacientes y visitas: siempre recomienda consultar con un médico, con la
     * especialidad del catálogo si la hay, la sugerida si aún no la tenemos, o Medicina General.
     */
    private TriageResponse cerrar(TriageResponse respuesta, String especialidadSugerida,
            List<EspecialidadRefResponse> catalogo) {
        var general = catalogo.stream()
                .filter(ref -> GuiaSintomas.normalizar(ref.nombre()).contains("medicina general")).findFirst();
        String opcionGeneral = general.map(ref -> "te recomiendo sacar una cita con " + ref.nombre()
                + ", que puede evaluarte y derivarte").orElse("te recomiendo buscar un médico en el directorio");
        String texto;
        if (respuesta.especialidad() != null) {
            texto = "Para afinar mi orientación, te recomiendo sacar una cita con un especialista en "
                    + respuesta.especialidad().nombre() + "; puedes encontrarlo en el directorio.";
        } else if (especialidadSugerida != null && !especialidadSugerida.isBlank()) {
            texto = "Te recomiendo consultar con un especialista en " + especialidadSugerida.trim()
                    + ", que todavía no está en el directorio; mientras tanto, " + opcionGeneral + ".";
        } else {
            texto = "Si las molestias continúan, " + opcionGeneral + ".";
        }
        return respuesta.conRecomendacion(texto + " Mi orientación es informativa: solo un médico puede evaluarte"
                + " y darte un diagnóstico.");
    }

    /** Flujo con un proveedor local (simulado): una sola consulta, sin memoria. */
    private TriageResponse consultarProveedor(String mensaje, List<EspecialidadRefResponse> catalogo) {
        try {
            var id = proveedor.sugerir(mensaje, catalogo);
            if (id.isEmpty()) {
                // El proveedor respondió, pero la consulta no corresponde a ninguna especialidad del catálogo.
                return fallback.construirSinCoincidencia().conOrigen("proveedor");
            }
            var especialidad = id.flatMap(especialidades::findById)
                    .filter(e -> Boolean.TRUE.equals(e.getHabilitada()))
                    .filter(e -> catalogo.stream().anyMatch(ref -> ref.id().equals(e.getId())));
            return especialidad.map(e -> orientarA(new EspecialidadRefResponse(e.getId(), e.getNombre()), null)
                            .conOrigen("proveedor"))
                    .orElseGet(() -> fallback.construirFallback(null, "sin_especialidad_valida").conOrigen("fallback"));
        } catch (ProveedorTriageException e) {
            return fallback.construirFallback(sugerenciaLocal(mensaje, catalogo), e.getMessage()).conOrigen("fallback");
        }
    }

    private Optional<TriageResponse> desdeMemoria(MemoriaTriage.Coincidencia recuerdo,
            List<EspecialidadRefResponse> catalogo) {
        if (recuerdo.alcance() == AlcanceTriage.FUERA_DE_ALCANCE) {
            return Optional.of(fallback.construirFueraDeAlcance());
        }
        if (recuerdo.especialidadId() == null) {
            var sinCoincidencia = fallback.construirSinCoincidencia();
            return Optional.of(recuerdo.orientacion() != null ? sinCoincidencia.conOrientacion(recuerdo.orientacion())
                    : sinCoincidencia);
        }
        // Si la especialidad aprendida se deshabilitó, el ejemplo se ignora y decide la siguiente etapa.
        return buscarEnCatalogo(recuerdo.especialidadId(), catalogo).map(e -> orientarA(e, recuerdo.orientacion()));
    }

    /** Usa la orientación del LLM (ya validada) si la hay; si no, la orientación fija de la especialidad. */
    private TriageResponse orientarA(EspecialidadRefResponse especialidad, String orientacionLlm) {
        String texto = orientacionLlm != null ? orientacionLlm : GuiaSintomas.orientacion(especialidad.nombre());
        return new TriageResponse(false, false, especialidad, texto);
    }

    private static Optional<EspecialidadRefResponse> buscarEnCatalogo(Integer id, List<EspecialidadRefResponse> catalogo) {
        return catalogo.stream().filter(ref -> ref.id().equals(id)).findFirst();
    }

    /** Con el proveedor caído, conserva la especialidad si la consulta permite identificarla localmente. */
    private static EspecialidadRefResponse sugerenciaLocal(String mensaje, List<EspecialidadRefResponse> catalogo) {
        return GuiaSintomas.sugerir(mensaje, catalogo)
                .flatMap(id -> buscarEnCatalogo(id, catalogo))
                .orElse(null);
    }
}
