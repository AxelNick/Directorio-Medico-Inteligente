package pe.edu.uni.backend.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import pe.edu.uni.backend.entity.EstadoColegiatura;
import pe.edu.uni.backend.entity.EstadoPerfilMedico;
import pe.edu.uni.backend.entity.Medico;
import pe.edu.uni.backend.entity.Rol;
import pe.edu.uni.backend.entity.Usuario;
import pe.edu.uni.backend.repository.AuditoriaRepository;
import pe.edu.uni.backend.repository.MedicoRepository;
import pe.edu.uni.backend.repository.RolRepository;
import pe.edu.uni.backend.repository.UsuarioRepository;
import pe.edu.uni.backend.security.JwtUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Pruebas integrales de las tareas 9 y 10:
 * - Cambio de nombres/apellidos o CMP en perfil aprobado devuelve a PENDIENTE_REVISION,
 *   limpia la caché de ficha, retira del directorio, registra auditoría y reaparece al aprobarse.
 * - Contacto público se guarda en PUT /medicos/me/perfil, se expone en ficha pública y valida formato/longitud.
 */
@SpringBootTest
@ActiveProfiles("local")
class IdentidadYContactoIntegracionTest {

    @Autowired private WebApplicationContext context;
    @Autowired private JwtUtils jwtUtils;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private RolRepository rolRepository;
    @Autowired private MedicoRepository medicoRepository;
    @Autowired private AuditoriaRepository auditoriaRepository;
    @Autowired private PasswordEncoder passwordEncoder;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();
    }

    @Test
    void cambioDeNombreSaleDelDirectorioSeAuditaYReapareceAlAprobar() throws Exception {
        Medico medico = crearMedicoPublicado("qa.identidad.nombre@uni.edu.pe", "CMP-91001", "Lucia", "Vargas");
        String tokenMed = jwtUtils.generarToken(medico.getUsuario().getUsername(), "ROLE_MEDICO");
        String tokenAdmin = jwtUtils.generarToken("admin@uni.edu.pe", "ROLE_ADMIN");

        // Calienta la caché de ficha y comprueba visibilidad en el directorio público.
        mockMvc.perform(get("/api/v1/directorio/medicos/" + medico.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombres").value("Lucia"));
        mockMvc.perform(get("/api/v1/directorio/medicos").param("colegiatura", "CMP-91001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].id", hasItem(medico.getId())));

        // El médico cambia sus nombres: vuelve a PENDIENTE_REVISION y sale del directorio.
        mockMvc.perform(put("/medicos/me/perfil")
                        .header("Authorization", "Bearer " + tokenMed)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "nombres": "Lucia Elena",
                                  "apellidos": "Vargas",
                                  "biografia": "Cardiologa clinica",
                                  "aniosExperiencia": 8,
                                  "colegiatura": "CMP-91001",
                                  "especialidadIds": [],
                                  "contacto": "+51 1 555 0199"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombres").value("Lucia Elena"))
                .andExpect(jsonPath("$.estadoPerfil").value("PENDIENTE_REVISION"))
                .andExpect(jsonPath("$.estadoColegiatura").value("VERIFICADA"))
                .andExpect(jsonPath("$.contacto").value("+51 1 555 0199"));

        // La caché fue invalidada y el perfil ya no aparece ni en ficha ni en búsqueda pública.
        mockMvc.perform(get("/api/v1/directorio/medicos/" + medico.getId()))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/directorio/medicos").param("colegiatura", "CMP-91001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].id", not(hasItem(medico.getId()))));

        // Aparece en la cola de pendientes del administrador y queda registrado en auditoría.
        mockMvc.perform(get("/api/v1/admin/medicos")
                        .param("estadoPerfil", "PENDIENTE_REVISION")
                        .param("size", "100")
                        .header("Authorization", "Bearer " + tokenAdmin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].id", hasItem(medico.getId())));

        var eventos = auditoriaRepository.findAll();
        assertThat(eventos).anyMatch(e -> "nombres".equals(e.getCampo())
                && "Lucia".equals(e.getValorAnterior()) && "Lucia Elena".equals(e.getValorNuevo()));
        assertThat(eventos).anyMatch(e -> "estadoPerfil".equals(e.getCampo())
                && "APROBADO".equals(e.getValorAnterior()) && "PENDIENTE_REVISION".equals(e.getValorNuevo()));

        // El administrador aprueba nuevamente: vuelve a aparecer en el directorio y ficha pública.
        mockMvc.perform(patch("/api/v1/admin/medicos/" + medico.getId() + "/estado-perfil")
                        .header("Authorization", "Bearer " + tokenAdmin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"estadoPerfil\":\"APROBADO\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estadoPerfil").value("APROBADO"));

        mockMvc.perform(get("/api/v1/directorio/medicos/" + medico.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombres").value("Lucia Elena"))
                .andExpect(jsonPath("$.contacto").value("+51 1 555 0199"));
    }

    @Test
    void cambioDeCmpVuelveAVerificacionYColaPendientesHastaReaprobacion() throws Exception {
        Medico medico = crearMedicoPublicado("qa.identidad.cmp@uni.edu.pe", "CMP-91002", "Jorge", "Salazar");
        String tokenMed = jwtUtils.generarToken(medico.getUsuario().getUsername(), "ROLE_MEDICO");
        String tokenAdmin = jwtUtils.generarToken("admin@uni.edu.pe", "ROLE_ADMIN");

        mockMvc.perform(get("/api/v1/directorio/medicos/" + medico.getId()))
                .andExpect(status().isOk());

        mockMvc.perform(put("/medicos/me/perfil")
                        .header("Authorization", "Bearer " + tokenMed)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "nombres": "Jorge",
                                  "apellidos": "Salazar",
                                  "biografia": "Pediatra",
                                  "aniosExperiencia": 6,
                                  "colegiatura": "CMP-91099",
                                  "especialidadIds": []
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.colegiatura").value("CMP-91099"))
                .andExpect(jsonPath("$.estadoColegiatura").value("PENDIENTE_VERIFICACION"))
                .andExpect(jsonPath("$.estadoPerfil").value("PENDIENTE_REVISION"));

        // Sale del directorio y entra en la cola de pendientes del administrador.
        mockMvc.perform(get("/api/v1/directorio/medicos/" + medico.getId()))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/admin/medicos")
                        .param("estadoPerfil", "PENDIENTE_REVISION")
                        .param("size", "100")
                        .header("Authorization", "Bearer " + tokenAdmin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].id", hasItem(medico.getId())));

        // El administrador aprueba el perfil y verifica la nueva colegiatura -> vuelve a ser público.
        mockMvc.perform(patch("/api/v1/admin/medicos/" + medico.getId() + "/estado-perfil")
                        .header("Authorization", "Bearer " + tokenAdmin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"estadoPerfil\":\"APROBADO\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(patch("/api/v1/admin/medicos/" + medico.getId() + "/colegiatura")
                        .header("Authorization", "Bearer " + tokenAdmin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"estadoColegiatura\":\"VERIFICADA\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/directorio/medicos/" + medico.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.colegiatura").value("CMP-91099"));
    }

    @Test
    void contactoPublicoSeGuardaSeExponeEnFichaYValidaFormatoYLongitud() throws Exception {
        Medico medico = crearMedicoPublicado("qa.contacto@uni.edu.pe", "CMP-91003", "Elena", "Mendoza");
        String tokenMed = jwtUtils.generarToken(medico.getUsuario().getUsername(), "ROLE_MEDICO");

        // Rechaza formato inválido (400).
        mockMvc.perform(put("/medicos/me/perfil")
                        .header("Authorization", "Bearer " + tokenMed)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "nombres": "Elena",
                                  "apellidos": "Mendoza",
                                  "biografia": "Dermatologa",
                                  "aniosExperiencia": 5,
                                  "colegiatura": "CMP-91003",
                                  "especialidadIds": [],
                                  "contacto": "solo-texto-invalido"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensaje").exists());

        // Rechaza longitud > 120 caracteres (400).
        String contactoLargo = "a".repeat(115) + "@clinica.pe";
        mockMvc.perform(put("/medicos/me/perfil")
                        .header("Authorization", "Bearer " + tokenMed)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "nombres": "Elena",
                                  "apellidos": "Mendoza",
                                  "biografia": "Dermatologa",
                                  "aniosExperiencia": 5,
                                  "colegiatura": "CMP-91003",
                                  "especialidadIds": [],
                                  "contacto": "%s"
                                }
                                """.formatted(contactoLargo)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensaje").exists());

        // Guarda teléfono válido sin devolver el perfil a revisión y lo expone en perfil privado y ficha pública.
        mockMvc.perform(put("/medicos/me/perfil")
                        .header("Authorization", "Bearer " + tokenMed)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "nombres": "Elena",
                                  "apellidos": "Mendoza",
                                  "biografia": "Dermatologa",
                                  "aniosExperiencia": 5,
                                  "colegiatura": "CMP-91003",
                                  "especialidadIds": [],
                                  "contacto": "+51 987 654 321"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estadoPerfil").value("APROBADO"))
                .andExpect(jsonPath("$.contacto").value("+51 987 654 321"));

        mockMvc.perform(get("/medicos/me/perfil")
                        .header("Authorization", "Bearer " + tokenMed))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.contacto").value("+51 987 654 321"));

        mockMvc.perform(get("/api/v1/directorio/medicos/" + medico.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.contacto").value("+51 987 654 321"));

        // Permite limpiar el contacto enviando null.
        mockMvc.perform(put("/medicos/me/perfil")
                        .header("Authorization", "Bearer " + tokenMed)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "nombres": "Elena",
                                  "apellidos": "Mendoza",
                                  "biografia": "Dermatologa",
                                  "aniosExperiencia": 5,
                                  "colegiatura": "CMP-91003",
                                  "especialidadIds": [],
                                  "contacto": null
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.contacto").value(nullValue()));

        mockMvc.perform(get("/api/v1/directorio/medicos/" + medico.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.contacto").value(nullValue()));
    }

    private Medico crearMedicoPublicado(String username, String cmp, String nombres, String apellidos) {
        Usuario user = usuarioRepository.findByUsername(username).orElseGet(() -> {
            Rol rol = rolRepository.findByNombre("ROLE_MEDICO").orElseThrow();
            Usuario u = new Usuario();
            u.setUsername(username);
            u.setPassword(passwordEncoder.encode("Secreta123"));
            u.setRol(rol);
            u.setHabilitado(true);
            return usuarioRepository.save(u);
        });
        return medicoRepository.findByUsuarioUsername(username).orElseGet(() -> {
            Medico m = new Medico();
            m.setUsuario(user);
            m.setNombres(nombres);
            m.setApellidos(apellidos);
            m.setColegiatura(cmp);
            m.setEstadoColegiatura(EstadoColegiatura.VERIFICADA);
            m.setEstadoPerfil(EstadoPerfilMedico.APROBADO);
            return medicoRepository.save(m);
        });
    }
}
