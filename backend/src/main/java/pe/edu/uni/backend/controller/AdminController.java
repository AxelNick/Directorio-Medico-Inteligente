package pe.edu.uni.backend.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import pe.edu.uni.backend.dto.ActualizarEspecialidadRequest;
import pe.edu.uni.backend.dto.AuditoriaPaginaResponse;
import pe.edu.uni.backend.dto.CrearEspecialidadRequest;
import pe.edu.uni.backend.entity.Especialidad;
import pe.edu.uni.backend.service.AuditoriaService;
import pe.edu.uni.backend.service.EspecialidadService;

import java.util.List;

/**
 * US-ADM-04 y US-ADM-03: Controlador administrativo.
 * Expone la consulta paginada de auditoria y el CRUD del catalogo oficial de especialidades.
 * Todas las rutas /admin/** requieren ROLE_ADMIN.
 */
@RestController
@RequestMapping("/admin")
@Tag(name = "Administración Base", description = "Auditoría AOP y catálogo de especialidades (ROLE_ADMIN)")
@SecurityRequirement(name = "bearerAuth")
public class AdminController {

    private final AuditoriaService auditoriaService;
    private final EspecialidadService especialidadService;

    public AdminController(AuditoriaService auditoriaService,
                           EspecialidadService especialidadService) {
        this.auditoriaService = auditoriaService;
        this.especialidadService = especialidadService;
    }

    // ---------- US-ADM-04: Auditoria AOP ----------

    @GetMapping("/auditoria")
    @Operation(summary = "Listar registros de auditoría", description = "Devuelve los eventos capturados por Spring AOP de forma paginada")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Página de registros de auditoría"),
            @ApiResponse(responseCode = "400", description = "Parámetros de paginación inválidos"),
            @ApiResponse(responseCode = "401", description = "No autenticado"),
            @ApiResponse(responseCode = "403", description = "Sin permisos de administrador")
    })
    public AuditoriaPaginaResponse listarAuditoria(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return auditoriaService.listar(page, size);
    }

    // ---------- US-ADM-03: Catalogo de Especialidades (Admin) ----------

    @GetMapping("/especialidades")
    @Operation(summary = "Listar catálogo completo de especialidades", description = "Devuelve todas las especialidades habilitadas y deshabilitadas")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Listado completo del catálogo de especialidades"),
            @ApiResponse(responseCode = "401", description = "No autenticado"),
            @ApiResponse(responseCode = "403", description = "Sin permisos de administrador")
    })
    public List<Especialidad> listarEspecialidadesAdmin() {
        return especialidadService.listarTodas();
    }

    @PostMapping("/especialidades")
    @Operation(summary = "Crear especialidad", description = "Agrega una nueva especialidad habilitada al catálogo oficial")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Especialidad creada"),
            @ApiResponse(responseCode = "400", description = "Datos de especialidad inválidos"),
            @ApiResponse(responseCode = "401", description = "No autenticado"),
            @ApiResponse(responseCode = "403", description = "Sin permisos de administrador"),
            @ApiResponse(responseCode = "409", description = "Ya existe una especialidad con ese nombre")
    })
    public ResponseEntity<Especialidad> crearEspecialidad(
            @Valid @RequestBody CrearEspecialidadRequest request) {
        Especialidad creada = especialidadService.crear(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(creada);
    }

    @PutMapping("/especialidades/{id}")
    @Operation(summary = "Actualizar o deshabilitar especialidad", description = "Actualiza el nombre o aplica borrado lógico (habilitada=false) a una especialidad")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Especialidad actualizada"),
            @ApiResponse(responseCode = "400", description = "Datos o identificador inválidos"),
            @ApiResponse(responseCode = "401", description = "No autenticado"),
            @ApiResponse(responseCode = "403", description = "Sin permisos de administrador"),
            @ApiResponse(responseCode = "404", description = "Especialidad no encontrada"),
            @ApiResponse(responseCode = "409", description = "Ya existe otra especialidad con ese nombre")
    })
    public Especialidad actualizarEspecialidad(
            @PathVariable Integer id,
            @Valid @RequestBody ActualizarEspecialidadRequest request) {
        return especialidadService.actualizar(id, request);
    }
}
