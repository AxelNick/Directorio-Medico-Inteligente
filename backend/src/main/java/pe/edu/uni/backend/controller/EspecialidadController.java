package pe.edu.uni.backend.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import pe.edu.uni.backend.entity.Especialidad;
import pe.edu.uni.backend.service.EspecialidadService;

import java.util.List;

/**
 * US-ADM-03 / US-MED-05: Catalogo publico / medico de especialidades activas.
 */
@RestController
@RequestMapping("/especialidades")
@Tag(name = "Catálogo Público", description = "Listado público de especialidades habilitadas")
public class EspecialidadController {

    private final EspecialidadService especialidadService;

    public EspecialidadController(EspecialidadService especialidadService) {
        this.especialidadService = especialidadService;
    }

    @GetMapping
    @Operation(summary = "Listar especialidades habilitadas", description = "Devuelve el catálogo público de especialidades médicas activas ordenadas alfabéticamente")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Listado de especialidades habilitadas")
    })
    public List<Especialidad> listarHabilitadas() {
        return especialidadService.listarHabilitadas();
    }
}
