package pe.edu.uni.backend.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import pe.edu.uni.backend.config.TriageIaProperties;
import pe.edu.uni.backend.entity.ClaveLlm;
import pe.edu.uni.backend.entity.UsoLlm;
import pe.edu.uni.backend.repository.UsoLlmRepository;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CuotaLlmServiceTest {
    private final Map<String, UsoLlm> tabla = new HashMap<>();
    private final UsoLlmRepository repositorio = mock(UsoLlmRepository.class);
    private final TriageIaProperties propiedades = new TriageIaProperties();
    private final ClavesLlmService claves = mock(ClavesLlmService.class);

    @BeforeEach
    void preparar() {
        when(repositorio.findByFechaAndHuella(any(LocalDate.class), anyString()))
                .thenAnswer(i -> Optional.ofNullable(tabla.get(i.getArgument(0) + "|" + i.getArgument(1))));
        when(repositorio.save(any(UsoLlm.class))).thenAnswer(i -> {
            UsoLlm uso = i.getArgument(0);
            tabla.put(uso.getFecha() + "|" + uso.getHuella(), uso);
            return uso;
        });
        when(claves.activas()).thenReturn(List.of(
                new ClavesLlmService.ClaveUtilizable(ClavesLlmService.huella("clave-uno"), "clave-uno"),
                new ClavesLlmService.ClaveUtilizable(ClavesLlmService.huella("clave-dos"), "clave-dos")));
        var uno = new ClaveLlm("Uno", ClavesLlmService.huella("clave-uno"), "-uno", "x", ClaveLlm.Origen.ADMIN);
        var dos = new ClaveLlm("Dos", ClavesLlmService.huella("clave-dos"), "-dos", "y", ClaveLlm.Origen.ADMIN);
        when(claves.todas()).thenReturn(List.of(uno, dos));
        when(claves.legible(any())).thenReturn(true);
        propiedades.getGemini().setLimiteDiarioPorClave(2);
    }

    private CuotaLlmService cuotaEn(String instante) {
        return new CuotaLlmService(repositorio, claves, propiedades, Clock.fixed(Instant.parse(instante), ZoneOffset.UTC));
    }

    @Test
    void reparteElLimiteDiarioEntreClavesYSeAgota() {
        var cuota = cuotaEn("2026-12-16T18:00:00Z");

        assertThat(cuota.totalClaves()).isEqualTo(2);
        assertThat(List.of(cuota.reservarClave(), cuota.reservarClave(), cuota.reservarClave(), cuota.reservarClave()))
                .extracting(Optional::orElseThrow)
                .containsExactly("clave-uno", "clave-uno", "clave-dos", "clave-dos");
        assertThat(cuota.reservarClave()).isEmpty();
        assertThat(cuota.resumen()).allSatisfy(uso -> {
            assertThat(uso.usadas()).isEqualTo(2);
            assertThat(uso.huella()).hasSize(12).doesNotContain("clave");
            assertThat(uso.toString()).doesNotContain("clave-uno", "clave-dos");
        });
    }

    @Test
    void unaClaveCon429SeSaltaYElDiaSiguienteSeReinicia() {
        var hoy = cuotaEn("2026-12-16T18:00:00Z");
        hoy.marcarAgotada("clave-uno");
        assertThat(hoy.reservarClave()).contains("clave-dos");

        // 07:59 UTC del día 17 sigue siendo el 16 en el Pacífico; a las 08:00 UTC ya es el 17.
        assertThat(cuotaEn("2026-12-17T07:59:00Z").reservarClave()).contains("clave-dos");
        assertThat(cuotaEn("2026-12-17T08:00:00Z").reservarClave()).contains("clave-uno");
        assertThat(cuotaEn("2026-12-16T18:00:00Z").proximoReinicio()).isEqualTo(Instant.parse("2026-12-17T08:00:00Z"));
    }

    @Test
    void unaPausaPorMinutoDevuelveLaConsultaYSoloSaltaLaClaveMientrasDura() {
        var cuota = cuotaEn("2026-12-16T18:00:00Z");
        assertThat(cuota.reservarClave()).contains("clave-uno");

        cuota.pausar("clave-uno", java.time.Duration.ofSeconds(60));

        assertThat(cuota.resumen()).allSatisfy(uso -> assertThat(uso.usadas()).isZero());
        assertThat(cuota.reservarClave()).contains("clave-dos");
        // La pausa vive en memoria de esa instancia; un minuto después la clave vuelve sin quedar agotada.
        assertThat(cuota.resumen()).noneSatisfy(uso -> assertThat(uso.agotada()).isTrue());
    }
}
