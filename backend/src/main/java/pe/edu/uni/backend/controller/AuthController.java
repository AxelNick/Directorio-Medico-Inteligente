package pe.edu.uni.backend.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;
import pe.edu.uni.backend.dto.RegistroMedicoRequest;
import pe.edu.uni.backend.dto.RegistroMedicoResponse;
import pe.edu.uni.backend.dto.RegistroPacienteRequest;
import pe.edu.uni.backend.dto.RegistroPacienteResponse;
import pe.edu.uni.backend.entity.Usuario;
import pe.edu.uni.backend.repository.UsuarioRepository;
import pe.edu.uni.backend.security.JwtUtils;
import pe.edu.uni.backend.service.MedicoService;
import pe.edu.uni.backend.service.PacienteService;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/auth")
@Tag(name = "Autenticación", description = "Registro de médicos/pacientes, login JWT y consulta de identidad (/auth/me)")
public class AuthController {

    private final JwtUtils jwtUtils;

    private final PasswordEncoder passwordEncoder;

    private final MedicoService medicoService;

    private final PacienteService pacienteService;

    private final UsuarioRepository usuarioRepository;

    public AuthController(JwtUtils jwtUtils, PasswordEncoder passwordEncoder, MedicoService medicoService, PacienteService pacienteService, UsuarioRepository usuarioRepository) {
        this.jwtUtils = jwtUtils;
        this.passwordEncoder = passwordEncoder;
        this.medicoService = medicoService;
        this.pacienteService = pacienteService;
        this.usuarioRepository = usuarioRepository;
    }

    @Value("${app.demo-admin-login.enabled:false}")
    private boolean demoAdminLoginEnabled;

    /** US-MED-01/03: crea usuario + perfil medico con colegiatura PENDIENTE_VERIFICACION. */
    @PostMapping("/register")
    @Operation(summary = "Registrar médico", description = "Crea la cuenta ROLE_MEDICO y su perfil con colegiatura en PENDIENTE_VERIFICACION")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Médico registrado correctamente"),
            @ApiResponse(responseCode = "400", description = "Datos de registro inválidos"),
            @ApiResponse(responseCode = "409", description = "Correo electrónico o colegiatura ya registrados")
    })
    public ResponseEntity<RegistroMedicoResponse> register(@Valid @RequestBody RegistroMedicoRequest request) {
        RegistroMedicoResponse creado = medicoService.registrar(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(creado);
    }

    /** Alta de paciente sin perfil clinico ni permisos de historial. */
    @PostMapping("/register/paciente")
    @Operation(summary = "Registrar paciente", description = "Crea una cuenta pública con rol ROLE_PACIENTE")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Paciente registrado correctamente"),
            @ApiResponse(responseCode = "400", description = "Datos de registro inválidos"),
            @ApiResponse(responseCode = "409", description = "Correo electrónico ya registrado")
    })
    public ResponseEntity<RegistroPacienteResponse> registerPatient(
            @Valid @RequestBody RegistroPacienteRequest request) {
        RegistroPacienteResponse creado = pacienteService.registrar(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(creado);
    }

    @PostMapping("/login")
    @Operation(summary = "Iniciar sesión", description = "Valida credenciales y emite un token JWT Bearer")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Autenticación exitosa con token JWT"),
            @ApiResponse(responseCode = "400", description = "Solicitud inválida o cuerpo ilegible"),
            @ApiResponse(responseCode = "401", description = "Credenciales inválidas o cuenta deshabilitada")
    })
    public ResponseEntity<?> login(@RequestBody Map<String, String> request) {
        String username = request.get("username");
        String password = request.get("password");

        if (username != null && password != null) {
            String normUser = username.trim().toLowerCase();
            Optional<Usuario> usuarioOpt = usuarioRepository.findByUsername(normUser);
            
            // La cuenta de desarrollo creada por DatosIniciales nunca puede autenticarse en producción.
            if (usuarioOpt.isPresent() && (demoAdminLoginEnabled || !"admin@uni.edu.pe".equals(normUser))) {
                Usuario u = usuarioOpt.get();
                if (Boolean.TRUE.equals(u.getHabilitado()) && passwordEncoder.matches(password, u.getPassword())) {
                    String rol = u.getRol().getNombre();
                    String token = jwtUtils.generarToken(u.getUsername(), rol);
                    Map<String, String> response = new HashMap<>();
                    response.put("token", token);
                    return ResponseEntity.ok(response);
                }
            }

            // Compatibilidad con la cuenta administrativa de desarrollo creada por DatosIniciales.
            // Solo funciona mientras esa cuenta exista, conserve ROLE_ADMIN y este habilitada.
            if (demoAdminLoginEnabled && "admin@uni.edu.pe".equals(normUser) && "admin123".equals(password)
                    && usuarioOpt.filter(u -> Boolean.TRUE.equals(u.getHabilitado())
                            && "ROLE_ADMIN".equals(u.getRol().getNombre())).isPresent()) {
                return ResponseEntity.ok(Map.of("token", jwtUtils.generarToken(normUser, "ROLE_ADMIN")));
            }
        }

        return ResponseEntity.status(401).body(Map.of("mensaje", "Credenciales invalidas"));
    }

    /** GET /auth/me: requerido por el frontend para validar sesion y rol activo */
    @GetMapping("/me")
    @Operation(summary = "Consultar identidad actual", description = "Devuelve el usuario y rol activo del token JWT")
    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Identidad de la sesión autenticada"),
            @ApiResponse(responseCode = "401", description = "No autenticado, token inválido o cuenta deshabilitada")
    })
    public ResponseEntity<?> me(Authentication auth) {
        if (auth == null || !auth.isAuthenticated()) {
            return ResponseEntity.status(401).body(Map.of("mensaje", "No autenticado"));
        }
        String username = auth.getName();
        String rol = auth.getAuthorities().stream()
                .findFirst()
                .map(a -> a.getAuthority())
                .orElse("ROLE_MEDICO");
        return ResponseEntity.ok(Map.of("username", username, "rol", rol));
    }
}
