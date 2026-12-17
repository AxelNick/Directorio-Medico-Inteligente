package pe.edu.uni.backend.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import pe.edu.uni.backend.config.TriageIaProperties;
import pe.edu.uni.backend.dto.PaginaResponse;
import pe.edu.uni.backend.entity.AlcanceTriage;
import pe.edu.uni.backend.entity.ConocimientoTriage;
import pe.edu.uni.backend.entity.TerminoTriage;
import pe.edu.uni.backend.service.EmergencyDetectionService;
import pe.edu.uni.backend.service.ReglasTriageService;
import pe.edu.uni.backend.dto.EspecialidadRefResponse;
import pe.edu.uni.backend.repository.EspecialidadRepository;
import pe.edu.uni.backend.exception.ApiException;
import pe.edu.uni.backend.repository.ConocimientoTriageRepository;
import pe.edu.uni.backend.service.ClavesLlmService;
import pe.edu.uni.backend.service.CuotaLlmService;
import pe.edu.uni.backend.service.FiltroAlcanceTriage;
import pe.edu.uni.backend.service.MemoriaTriage;

import java.time.Instant;
import java.util.List;

/**
 * Configuración del asistente: claves del LLM (nunca se devuelven), cuota del día, interruptor general,
 * lo aprendido y las prohibiciones vigentes.
 */
@RestController
@RequestMapping("/api/v1/admin/triage")
@Tag(name = "Administración del asistente")
@SecurityRequirement(name = "bearerAuth")
public class AdminTriageController {

    public record ConocimientoResponse(Long id, String texto, AlcanceTriage alcance, Integer especialidadId,
            ConocimientoTriage.Origen origen, Instant creado) {}

    public record EstadoResponse(boolean usarLlm, String modelo, int limiteDiarioPorClave, Instant proximoReinicio,
            int ejemplosAprendidos, List<CuotaLlmService.UsoClave> claves, List<String> prohibiciones,
            String modeloEmbeddings, int embeddingsHoy, int limitePorMinuto) {}

    public record AjustesRequest(@NotNull(message = "Indica si el LLM queda encendido") Boolean usarLlm) {}

    public record NuevaClaveRequest(
            @Size(max = 60, message = "El nombre admite hasta 60 caracteres") String alias,
            @NotBlank(message = "Ingresa la clave") @Size(max = 200, message = "La clave es demasiado larga") String clave) {}

    public record EstadoClaveRequest(@NotNull(message = "Indica si la clave queda encendida") Boolean activa) {}

    public record TerminoResponse(Long id, TerminoTriage.Tipo tipo, String tema, String idioma, String termino,
            TerminoTriage.Origen origen) {}

    public record NuevoTerminoRequest(
            @NotNull(message = "Indica el tipo de regla") TerminoTriage.Tipo tipo,
            @Size(max = 60, message = "El tema admite hasta 60 caracteres") String tema,
            @NotBlank(message = "Indica el idioma") @Size(max = 8) String idioma,
            @NotBlank(message = "Escribe el término") @Size(max = 80, message = "El término admite hasta 80 caracteres") String termino) {}

    public record PruebaRequest(@NotBlank(message = "Escribe una frase") @Size(max = 1000) String mensaje) {}

    /** Qué haría el asistente con una frase, sin gastar cuota ni guardar nada. */
    public record PruebaResponse(String normalizado, boolean emergencia, String veredicto, List<String> manipulacion,
            List<String> salud, List<String> prohibidos, boolean expresionMatematica, String visita, String paciente) {}

    private final ConocimientoTriageRepository conocimiento;
    private final MemoriaTriage memoria;
    private final CuotaLlmService cuota;
    private final ClavesLlmService claves;
    private final FiltroAlcanceTriage filtro;
    private final TriageIaProperties.Gemini gemini;
    private final ReglasTriageService reglas;
    private final pe.edu.uni.backend.adapter.EmbeddingsSemanticos semanticos;
    private final EmergencyDetectionService emergencias;
    private final EspecialidadRepository especialidades;

    public AdminTriageController(ConocimientoTriageRepository conocimiento, MemoriaTriage memoria,
            CuotaLlmService cuota, ClavesLlmService claves, FiltroAlcanceTriage filtro, TriageIaProperties ia,
            ReglasTriageService reglas, EmergencyDetectionService emergencias, EspecialidadRepository especialidades,
            pe.edu.uni.backend.adapter.EmbeddingsSemanticos semanticos) {
        this.semanticos = semanticos;
        this.reglas = reglas;
        this.emergencias = emergencias;
        this.especialidades = especialidades;
        this.conocimiento = conocimiento;
        this.memoria = memoria;
        this.cuota = cuota;
        this.claves = claves;
        this.filtro = filtro;
        this.gemini = ia.getGemini();
    }

    @GetMapping("/estado")
    @Operation(summary = "Interruptor del LLM, claves con su cuota de hoy (sin exponerlas), ejemplos aprendidos y prohibiciones")
    public EstadoResponse estado() {
        return new EstadoResponse(claves.usarLlm(), gemini.getModelo(), gemini.getLimiteDiarioPorClave(),
                cuota.proximoReinicio(), memoria.tamano(), cuota.resumen(), filtro.prohibiciones(),
                semanticos.modelo(), semanticos.llamadasHoy(), gemini.getLimitePorMinuto());
    }

    @PutMapping("/ajustes")
    @Operation(summary = "Enciende o apaga el LLM para todo el asistente; apagado responde solo el motor local")
    public EstadoResponse ajustes(@Valid @RequestBody AjustesRequest request, Authentication auth) {
        claves.cambiarUsarLlm(request.usarLlm(), auth.getName());
        return estado();
    }

    @PostMapping("/claves")
    @Operation(summary = "Registra una clave del LLM; se guarda cifrada y no vuelve a mostrarse")
    @ApiResponse(responseCode = "201", description = "Clave registrada")
    @ApiResponse(responseCode = "409", description = "La clave ya estaba registrada")
    public ResponseEntity<EstadoResponse> agregarClave(@Valid @RequestBody NuevaClaveRequest request, Authentication auth) {
        claves.agregar(request.alias(), request.clave(), auth.getName());
        return ResponseEntity.status(HttpStatus.CREATED).body(estado());
    }

    @PatchMapping("/claves/{id}")
    @Operation(summary = "Enciende o apaga una clave")
    public EstadoResponse cambiarClave(@PathVariable Long id, @Valid @RequestBody EstadoClaveRequest request, Authentication auth) {
        claves.cambiarEstado(id, request.activa(), auth.getName());
        return estado();
    }

    @DeleteMapping("/claves/{id}")
    @Operation(summary = "Borra una clave ingresada desde esta pantalla; las del .env solo se apagan")
    @ApiResponse(responseCode = "204", description = "Clave borrada")
    public ResponseEntity<Void> borrarClave(@PathVariable Long id, Authentication auth) {
        claves.eliminar(id, auth.getName());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/reglas")
    @Operation(summary = "Términos de las reglas del asistente (prohibidos, manipulación, salud y emergencia) por idioma")
    public List<TerminoResponse> listarReglas() {
        return reglas.listar().stream().map(AdminTriageController::aRespuesta).toList();
    }

    @PostMapping("/reglas")
    @Operation(summary = "Agrega un término; rige desde la siguiente consulta. Un «*» final indica prefijo")
    @ApiResponse(responseCode = "201", description = "Término agregado")
    @ApiResponse(responseCode = "409", description = "El término ya existe para ese tipo")
    public ResponseEntity<TerminoResponse> agregarTermino(@Valid @RequestBody NuevoTerminoRequest request, Authentication auth) {
        var nuevo = reglas.agregar(request.tipo(), request.tema(), request.idioma(), request.termino(), auth.getName());
        return ResponseEntity.status(HttpStatus.CREATED).body(aRespuesta(nuevo));
    }

    @DeleteMapping("/reglas/{id}")
    @Operation(summary = "Quita un término; las señales de emergencia iniciales no se pueden quitar")
    @ApiResponse(responseCode = "204", description = "Término quitado")
    @ApiResponse(responseCode = "409", description = "Es una señal de emergencia inicial")
    public ResponseEntity<Void> quitarTermino(@PathVariable Long id, Authentication auth) {
        reglas.eliminar(id, auth.getName());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/reglas/probar")
    @Operation(summary = "Muestra qué haría el filtro con una frase, sin gastar cuota ni guardar nada")
    public PruebaResponse probar(@Valid @RequestBody PruebaRequest request) {
        var catalogo = especialidades.findByHabilitadaTrueOrderByNombreAsc().stream()
                .map(e -> new EspecialidadRefResponse(e.getId(), e.getNombre())).toList();
        boolean emergencia = emergencias.detectarEmergencia(request.mensaje());
        var d = filtro.diagnosticar(request.mensaje(), catalogo);
        String visita;
        String paciente;
        if (emergencia) {
            visita = paciente = "Alerta de emergencia inmediata";
        } else if (d.veredicto() == FiltroAlcanceTriage.Veredicto.FUERA_DE_ALCANCE) {
            visita = paciente = "Rechazada sin consultar a Gemini";
        } else if (d.veredicto() == FiltroAlcanceTriage.Veredicto.SALUD) {
            visita = "Guía de síntomas o lo aprendido; nunca Gemini";
            paciente = "Guía de síntomas o lo aprendido; si no basta, Gemini";
        } else {
            visita = "Pide describir los síntomas";
            paciente = pe.edu.uni.backend.adapter.NormalizadorTexto.palabras(request.mensaje()) < 4
                    ? "Pide describir los síntomas" : "Sin señales reconocidas: Gemini decide si es de salud";
        }
        return new PruebaResponse(d.normalizado(), emergencia, d.veredicto().name(), d.manipulacion(), d.salud(),
                d.prohibidos(), d.expresionMatematica(), visita, paciente);
    }

    private static TerminoResponse aRespuesta(TerminoTriage t) {
        return new TerminoResponse(t.getId(), t.getTipo(), t.getTema(), t.getIdioma(), t.getTermino(), t.getOrigen());
    }

    @GetMapping("/conocimiento")
    @Operation(summary = "Ejemplos aprendidos del LLM, del más reciente al más antiguo")
    public PaginaResponse<ConocimientoResponse> listar(@RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        var pagina = conocimiento.findAll(PageRequest.of(Math.max(page, 0), Math.clamp(size, 1, 100),
                Sort.by(Sort.Direction.DESC, "id")));
        var items = pagina.getContent().stream().map(c -> new ConocimientoResponse(c.getId(), c.getTexto(),
                c.getAlcance(), c.getEspecialidadId(), c.getOrigen(), c.getCreado())).toList();
        return new PaginaResponse<>(items, pagina.getNumber(), pagina.getSize(), pagina.getTotalElements());
    }

    @DeleteMapping("/conocimiento/{id}")
    @Operation(summary = "Olvida un ejemplo aprendido incorrecto; la próxima consulta parecida vuelve a evaluarse")
    @ApiResponse(responseCode = "204", description = "Ejemplo eliminado")
    @ApiResponse(responseCode = "404", description = "No existe el ejemplo")
    public ResponseEntity<Void> olvidar(@PathVariable Long id) {
        if (!memoria.olvidar(id)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Ejemplo no encontrado");
        }
        return ResponseEntity.noContent().build();
    }
}
