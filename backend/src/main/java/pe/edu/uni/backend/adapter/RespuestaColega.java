package pe.edu.uni.backend.adapter;

import pe.edu.uni.backend.dto.FuenteResponse;

import java.util.List;

/** Respuesta del modo médico: texto entre colegas que cita sus fuentes y los enlaces verificados por la búsqueda. */
public record RespuestaColega(boolean enAlcance, String texto, List<FuenteResponse> fuentes) {
    public static RespuestaColega fueraDeAlcance() {
        return new RespuestaColega(false, null, List.of());
    }
}
