package pe.edu.uni.backend.adapter;

import java.util.Optional;

/** Puerto de cuota diaria del LLM: entrega una clave con consultas disponibles y registra su uso. */
public interface CuotaLlm {

    /** Reserva una consulta en alguna clave con cuota disponible hoy; vacío si todas se agotaron. */
    Optional<String> reservarClave();

    /** El proveedor respondió 429: la clave no se vuelve a usar hasta el próximo reinicio diario. */
    void marcarAgotada(String clave);

    int totalClaves();

    /**
     * El proveedor rechazó la solicitud por un límite pasajero (por ejemplo, solicitudes por minuto): la clave se
     * salta durante la pausa y la consulta reservada se devuelve, porque el proveedor no la contó.
     */
    default void pausar(String clave, java.time.Duration pausa) {}

    /** Devuelve una consulta reservada que el proveedor rechazó sin contarla. */
    default void devolver(String clave) {}
}
