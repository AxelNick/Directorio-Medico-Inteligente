package pe.edu.uni.backend.service;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Límite de solicitudes por cliente para el triage: ventana fija en memoria, por instancia.
 * Protege al proveedor (y su costo) de ráfagas de un mismo cliente.
 */
@Component
public class LimiteSolicitudesTriage {
    private static final int MAX_CLIENTES = 10_000;

    private record Ventana(long inicioMs, int usadas) {}

    private final int maximo;
    private final long ventanaMs;
    private final Clock reloj;
    private final ConcurrentHashMap<String, Ventana> ventanas = new ConcurrentHashMap<>();

    @Autowired
    public LimiteSolicitudesTriage(@Value("${app.triage.rate-limit.max:30}") int maximo,
            @Value("${app.triage.rate-limit.window-seconds:60}") long ventanaSegundos) {
        this(maximo, ventanaSegundos, Clock.systemUTC());
    }

    LimiteSolicitudesTriage(int maximo, long ventanaSegundos, Clock reloj) {
        if (maximo < 1 || ventanaSegundos < 1) {
            throw new IllegalArgumentException("El límite de solicitudes del triage debe ser positivo");
        }
        this.maximo = maximo;
        this.ventanaMs = ventanaSegundos * 1000;
        this.reloj = reloj;
    }

    /**
     * Registra una solicitud del cliente.
     *
     * @return 0 si se permite; si se rechaza, los segundos que faltan para que se reinicie su ventana.
     */
    public long segundosDeEsperaTrasRegistrar(String cliente) {
        long ahora = reloj.millis();
        if (ventanas.size() >= MAX_CLIENTES) {
            ventanas.values().removeIf(ventana -> ahora - ventana.inicioMs() >= ventanaMs);
            if (ventanas.size() >= MAX_CLIENTES) {
                ventanas.clear();
            }
        }
        var actual = ventanas.compute(cliente, (clave, ventana) ->
                ventana == null || ahora - ventana.inicioMs() >= ventanaMs
                        ? new Ventana(ahora, 1)
                        : new Ventana(ventana.inicioMs(), Math.min(ventana.usadas() + 1, maximo + 1)));
        if (actual.usadas() <= maximo) {
            return 0;
        }
        return Math.max(1, (actual.inicioMs() + ventanaMs - ahora + 999) / 1000);
    }

    public int maximo() {
        return maximo;
    }

    /** Olvida el consumo registrado; lo usan las pruebas para aislarse entre sí. */
    public void reiniciar() {
        ventanas.clear();
    }
}
