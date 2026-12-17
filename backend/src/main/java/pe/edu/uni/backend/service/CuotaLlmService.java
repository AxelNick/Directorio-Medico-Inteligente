package pe.edu.uni.backend.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import pe.edu.uni.backend.adapter.CuotaLlm;
import pe.edu.uni.backend.config.TriageIaProperties;
import pe.edu.uni.backend.entity.ClaveLlm;
import pe.edu.uni.backend.entity.UsoLlm;
import pe.edu.uni.backend.repository.UsoLlmRepository;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

/**
 * Presupuesto diario del LLM. Cada clave encendida tiene un límite propio (30 por defecto) que se reinicia
 * a medianoche de la zona del proveedor. Los métodos son sincronizados: el backend corre en una
 * sola instancia y así dos solicitudes simultáneas no superan el límite.
 */
@Service
public class CuotaLlmService implements CuotaLlm {

    private static final Logger log = LoggerFactory.getLogger(CuotaLlmService.class);

    /** Lo que ve el administrador de cada clave: nunca su valor. */
    public record UsoClave(Long id, String alias, String huella, String final4, ClaveLlm.Origen origen,
            boolean activa, boolean legible, int usadas, int limite, boolean agotada) {}

    private final UsoLlmRepository usos;
    private final ClavesLlmService claves;
    private final TriageIaProperties.Gemini config;
    private final Clock reloj;
    /** Claves en pausa por un límite por minuto, por huella; solo en memoria. */
    private final java.util.Map<String, java.time.Instant> pausas = new java.util.HashMap<>();

    @Autowired
    public CuotaLlmService(UsoLlmRepository usos, ClavesLlmService claves, TriageIaProperties propiedades) {
        this(usos, claves, propiedades, Clock.systemUTC());
    }

    CuotaLlmService(UsoLlmRepository usos, ClavesLlmService claves, TriageIaProperties propiedades, Clock reloj) {
        this.usos = usos;
        this.claves = claves;
        this.config = propiedades.getGemini();
        this.reloj = reloj;
    }

    @Override
    public synchronized Optional<String> reservarClave() {
        LocalDate hoy = hoy();
        for (var clave : claves.activas()) {
            var uso = usos.findByFechaAndHuella(hoy, clave.huella()).orElseGet(() -> new UsoLlm(hoy, clave.huella()));
            var pausa = pausas.get(clave.huella());
            if (pausa != null && reloj.instant().isBefore(pausa)) {
                continue;
            }
            if (!uso.isAgotada() && uso.getUsadas() < config.getLimiteDiarioPorClave()) {
                uso.registrarUso();
                usos.save(uso);
                return Optional.of(clave.valor());
            }
        }
        log.warn("Sin claves del LLM encendidas o con cuota hoy; el asistente sigue solo con el motor local");
        return Optional.empty();
    }

    @Override
    public synchronized void marcarAgotada(String clave) {
        LocalDate hoy = hoy();
        String huella = ClavesLlmService.huella(clave);
        var uso = usos.findByFechaAndHuella(hoy, huella).orElseGet(() -> new UsoLlm(hoy, huella));
        uso.marcarAgotada();
        usos.save(uso);
        log.warn("El proveedor LLM agotó (429) o rechazó la clave {}; se omite hasta el próximo reinicio de cuota", huella);
    }

    @Override
    public synchronized void pausar(String clave, java.time.Duration pausa) {
        String huella = ClavesLlmService.huella(clave);
        pausas.put(huella, reloj.instant().plus(pausa));
        devolver(clave);
        log.warn("El proveedor LLM limitó la clave {} por unos segundos; se pausa {} s", huella, pausa.toSeconds());
    }

    @Override
    public synchronized void devolver(String clave) {
        usos.findByFechaAndHuella(hoy(), ClavesLlmService.huella(clave)).ifPresent(uso -> {
            uso.anularUso();
            usos.save(uso);
        });
    }

    @Override
    public int totalClaves() {
        return claves.activas().size();
    }

    /** Estado de hoy de todas las claves registradas, encendidas o no. */
    public List<UsoClave> resumen() {
        LocalDate hoy = hoy();
        return claves.todas().stream().map(clave -> {
            var uso = usos.findByFechaAndHuella(hoy, clave.getHuella());
            return new UsoClave(clave.getId(), clave.getAlias(), clave.getHuella(), clave.getFinal4(), clave.getOrigen(),
                    clave.isActiva(), claves.legible(clave), uso.map(UsoLlm::getUsadas).orElse(0),
                    config.getLimiteDiarioPorClave(), uso.map(UsoLlm::isAgotada).orElse(false));
        }).toList();
    }

    /** Momento en que se reinicia la cuota (medianoche en la zona del proveedor). */
    public Instant proximoReinicio() {
        ZoneId zona = ZoneId.of(config.getZonaHoraria());
        return hoy().plusDays(1).atStartOfDay(zona).toInstant();
    }

    private LocalDate hoy() {
        return LocalDate.now(reloj.withZone(ZoneId.of(config.getZonaHoraria())));
    }
}
