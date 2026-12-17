package pe.edu.uni.backend.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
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
import pe.edu.uni.backend.exception.ManejadorGlobalExcepciones;
import pe.edu.uni.backend.repository.MedicoRepository;
import pe.edu.uni.backend.repository.RolRepository;
import pe.edu.uni.backend.repository.UsuarioRepository;
import pe.edu.uni.backend.security.JwtUtils;

import java.io.InputStream;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Verificación de regla única de reseña por paciente y médico (BD) y configuración segura por defecto (tarea 12).
 */
@SpringBootTest
@ActiveProfiles("local")
class ResenaUnicaYConfigSeguraTest {

    @Autowired private WebApplicationContext context;
    @Autowired private JwtUtils jwtUtils;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private RolRepository rolRepository;
    @Autowired private MedicoRepository medicoRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private ManejadorGlobalExcepciones manejadorGlobalExcepciones;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();
    }

    @Test
    void pacienteSoloPuedeCrearUnaResenaPorMedicoYLaSegundaResponde409() throws Exception {
        Usuario medUser = crearUsuarioSiNoExiste("qa.resena.med@uni.edu.pe", "ROLE_MEDICO");
        Medico medico = medicoRepository.findByUsuarioUsername(medUser.getUsername()).orElseGet(() -> {
            Medico m = new Medico();
            m.setUsuario(medUser);
            m.setNombres("Rosa");
            m.setApellidos("Campos");
            m.setColegiatura("CMP-92001");
            m.setEstadoColegiatura(EstadoColegiatura.VERIFICADA);
            m.setEstadoPerfil(EstadoPerfilMedico.APROBADO);
            return medicoRepository.save(m);
        });

        Usuario pacUser = crearUsuarioSiNoExiste("qa.resena.pac@uni.edu.pe", "ROLE_PACIENTE");
        String tokenPaciente = jwtUtils.generarToken(pacUser.getUsername(), "ROLE_PACIENTE");

        mockMvc.perform(post("/api/v1/medicos/" + medico.getId() + "/resenas")
                        .header("Authorization", "Bearer " + tokenPaciente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"puntuacion\":5,\"comentario\":\"Primera opinion\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.puntuacion").value(5));

        mockMvc.perform(post("/api/v1/medicos/" + medico.getId() + "/resenas")
                        .header("Authorization", "Bearer " + tokenPaciente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"puntuacion\":4,\"comentario\":\"Intento duplicado\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje").exists());
    }

    @Test
    void configuracionPorDefectoDesactivaShowSqlYAdminDemoSoloHabilitadoEnLocal() throws Exception {
        Properties base = cargar("application.properties");
        Properties local = cargar("application-local.properties");

        assertThat(base.getProperty("spring.jpa.show-sql")).isEqualTo("false");
        assertThat(base.getProperty("app.demo-admin-login.enabled")).isEqualTo("false");
        assertThat(local.getProperty("app.demo-admin-login.enabled")).isEqualTo("true");
    }

    @Test
    void errorInesperadoDevuelve500GenericoSinFiltrarDetalleInterno() {
        var respuesta = manejadorGlobalExcepciones.inesperado(new IllegalStateException("detalle-interno-sensible"));

        assertThat(respuesta.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(respuesta.getBody()).containsEntry("mensaje", "Ocurrio un error interno en el servidor");
        assertThat(respuesta.getBody().get("mensaje")).doesNotContain("detalle-interno-sensible");
    }

    private static Properties cargar(String recurso) throws Exception {
        Properties props = new Properties();
        try (InputStream in = new ClassPathResource(recurso).getInputStream()) {
            props.load(in);
        }
        return props;
    }

    private Usuario crearUsuarioSiNoExiste(String username, String rolNombre) {
        return usuarioRepository.findByUsername(username).orElseGet(() -> {
            Rol rol = rolRepository.findByNombre(rolNombre).orElseThrow();
            Usuario u = new Usuario();
            u.setUsername(username);
            u.setPassword(passwordEncoder.encode("Secreta123"));
            u.setRol(rol);
            u.setHabilitado(true);
            return usuarioRepository.save(u);
        });
    }
}
