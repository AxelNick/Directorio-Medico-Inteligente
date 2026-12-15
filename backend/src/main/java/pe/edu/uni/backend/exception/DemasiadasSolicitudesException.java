package pe.edu.uni.backend.exception;

import org.springframework.http.HttpStatus;

/** 429: el cliente superó el límite de solicitudes permitido en la ventana de tiempo. */
public class DemasiadasSolicitudesException extends ApiException {
    public DemasiadasSolicitudesException(String mensaje) {
        super(HttpStatus.TOO_MANY_REQUESTS, mensaje);
    }
}
