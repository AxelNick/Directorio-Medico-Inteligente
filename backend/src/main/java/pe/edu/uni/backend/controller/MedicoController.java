package pe.edu.uni.backend.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import pe.edu.uni.backend.dto.ActualizarPerfilRequest;
import pe.edu.uni.backend.dto.CentroAtencionRequest;
import pe.edu.uni.backend.dto.CentroAtencionResponse;
import pe.edu.uni.backend.dto.PerfilMedicoResponse;
import pe.edu.uni.backend.service.MedicoService;

import java.util.List;

/**
 * Capa de presentacion REST para la autogestion del medico.
 * Solo traduce HTTP <-> DTO y delega toda la logica a {@link MedicoService}.
 * Todas las rutas /medicos/me/** exigen ROLE_MEDICO (ver SecurityConfig) y operan sobre el medico de la sesion.
 */
@RestController
@RequestMapping("/medicos/me")
@Tag(name = "Autogestión Médica", description = "Perfil profesional, fotografía y centros de atención del médico autenticado (ROLE_MEDICO)")
@SecurityRequirement(name = "bearerAuth")
public class MedicoController {

    private final MedicoService medicoService;

    public MedicoController(MedicoService medicoService) {
        this.medicoService = medicoService;
    }

    // ---------- US-MED-02 / 03 / 05: perfil ----------

    @GetMapping("/perfil")
    @Operation(summary = "Obtener perfil profesional", description = "Devuelve el perfil completo del médico autenticado")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Perfil profesional del médico"),
            @ApiResponse(responseCode = "401", description = "No autenticado"),
            @ApiResponse(responseCode = "403", description = "Sin permisos de médico"),
            @ApiResponse(responseCode = "404", description = "Perfil médico no encontrado")
    })
    public PerfilMedicoResponse obtenerPerfil(Authentication auth) {
        return medicoService.obtenerPerfil(auth.getName());
    }

    @PutMapping("/perfil")
    @Operation(summary = "Actualizar perfil profesional", description = "Actualiza datos públicos, identidad, colegiatura y especialidades. Cambiar nombres, apellidos o CMP en un perfil aprobado lo devuelve a revisión.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Perfil actualizado correctamente"),
            @ApiResponse(responseCode = "400", description = "Datos del perfil, contacto o especialidades inválidos"),
            @ApiResponse(responseCode = "401", description = "No autenticado"),
            @ApiResponse(responseCode = "403", description = "Sin permisos de médico"),
            @ApiResponse(responseCode = "404", description = "Perfil médico no encontrado"),
            @ApiResponse(responseCode = "409", description = "Colegiatura ya registrada por otro médico")
    })
    public PerfilMedicoResponse actualizarPerfil(Authentication auth,
                                                 @Valid @RequestBody ActualizarPerfilRequest request) {
        return medicoService.actualizarPerfil(auth.getName(), request);
    }

    @PutMapping(value = "/foto", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Actualizar fotografía de perfil", description = "Sube o reemplaza la foto de perfil en formato JPG, PNG o WebP (máximo 1 MB)")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Fotografía actualizada"),
            @ApiResponse(responseCode = "400", description = "Archivo inválido, formato no soportado o tamaño superior a 1 MB"),
            @ApiResponse(responseCode = "401", description = "No autenticado"),
            @ApiResponse(responseCode = "403", description = "Sin permisos de médico"),
            @ApiResponse(responseCode = "404", description = "Perfil médico no encontrado")
    })
    public PerfilMedicoResponse actualizarFoto(Authentication auth,
                                               @RequestPart("foto") MultipartFile foto) {
        return medicoService.actualizarFoto(auth.getName(), foto);
    }

    // ---------- US-MED-04: centros de atencion ----------

    @GetMapping("/centros")
    @Operation(summary = "Listar centros de atención", description = "Devuelve los consultorios registrados por el médico autenticado")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Listado de centros de atención"),
            @ApiResponse(responseCode = "401", description = "No autenticado"),
            @ApiResponse(responseCode = "403", description = "Sin permisos de médico"),
            @ApiResponse(responseCode = "404", description = "Perfil médico no encontrado")
    })
    public List<CentroAtencionResponse> listarCentros(Authentication auth) {
        return medicoService.listarCentros(auth.getName());
    }

    @PostMapping("/centros")
    @Operation(summary = "Registrar centro de atención", description = "Agrega un nuevo consultorio al perfil del médico autenticado")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Centro de atención creado"),
            @ApiResponse(responseCode = "400", description = "Datos del centro inválidos"),
            @ApiResponse(responseCode = "401", description = "No autenticado"),
            @ApiResponse(responseCode = "403", description = "Sin permisos de médico"),
            @ApiResponse(responseCode = "404", description = "Perfil médico no encontrado")
    })
    public ResponseEntity<CentroAtencionResponse> crearCentro(Authentication auth,
                                                              @Valid @RequestBody CentroAtencionRequest request) {
        CentroAtencionResponse creado = medicoService.crearCentro(auth.getName(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(creado);
    }

    @PutMapping("/centros/{id}")
    @Operation(summary = "Actualizar centro de atención", description = "Edita un centro de atención perteneciente al médico autenticado")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Centro de atención actualizado"),
            @ApiResponse(responseCode = "400", description = "Datos del centro o identificador inválidos"),
            @ApiResponse(responseCode = "401", description = "No autenticado"),
            @ApiResponse(responseCode = "403", description = "Sin permisos de médico"),
            @ApiResponse(responseCode = "404", description = "Centro de atención no encontrado o ajeno al médico")
    })
    public CentroAtencionResponse actualizarCentro(Authentication auth,
                                                   @PathVariable Integer id,
                                                   @Valid @RequestBody CentroAtencionRequest request) {
        return medicoService.actualizarCentro(auth.getName(), id, request);
    }

    @DeleteMapping("/centros/{id}")
    @Operation(summary = "Eliminar centro de atención", description = "Elimina un centro de atención perteneciente al médico autenticado")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Centro de atención eliminado"),
            @ApiResponse(responseCode = "400", description = "Identificador inválido"),
            @ApiResponse(responseCode = "401", description = "No autenticado"),
            @ApiResponse(responseCode = "403", description = "Sin permisos de médico"),
            @ApiResponse(responseCode = "404", description = "Centro de atención no encontrado o ajeno al médico")
    })
    public ResponseEntity<Void> eliminarCentro(Authentication auth, @PathVariable Integer id) {
        medicoService.eliminarCentro(auth.getName(), id);
        return ResponseEntity.noContent().build();
    }
}
