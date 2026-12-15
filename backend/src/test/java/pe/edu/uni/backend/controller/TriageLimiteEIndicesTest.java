package pe.edu.uni.backend.controller;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import pe.edu.uni.backend.service.LimiteSolicitudesTriage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Tarea 3: límite de solicitudes del triage (429) e índices de los filtros del directorio. */
@SpringBootTest
@ActiveProfiles("local")
class TriageLimiteEIndicesTest {

    @Autowired private WebApplicationContext context;
    @Autowired private LimiteSolicitudesTriage limite;
    @Autowired private JdbcTemplate jdbc;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        limite.reiniciar();
    }

    @AfterEach
    void liberarConsumo() {
        limite.reiniciar();
    }

    @Test
    void superarElLimiteDeSolicitudesPorClienteResponde429() throws Exception {
        for (int i = 0; i < limite.maximo(); i++) {
            mockMvc.perform(consulta("203.0.113.10")).andExpect(status().isOk());
        }

        mockMvc.perform(consulta("203.0.113.10"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.mensaje").value("Demasiadas consultas al asistente. Intenta de nuevo en unos segundos."));

        // Otro cliente conserva su propio cupo.
        mockMvc.perform(consulta("203.0.113.11")).andExpect(status().isOk());
    }

    @Test
    void laTablaDeMedicosDeclaraLosIndicesDeLosFiltrosDelDirectorio() {
        var indices = jdbc.queryForList(
                "select lower(index_name) from information_schema.indexes where lower(table_name) = 'medicos'",
                String.class);

        assertThat(indices).contains("idx_medicos_estado_perfil", "idx_medicos_estado_colegiatura",
                "idx_medicos_colegiatura");
    }

    private static MockHttpServletRequestBuilder consulta(String cliente) {
        return post("/api/v1/triages").contentType(MediaType.APPLICATION_JSON)
                .content("{\"mensaje\":\"Consulta ficticia de Cardiología\"}")
                .with(request -> {
                    request.setRemoteAddr(cliente);
                    return request;
                });
    }
}
