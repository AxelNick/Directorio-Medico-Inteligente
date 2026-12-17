package pe.edu.uni.backend.service;

import org.springframework.security.core.Authentication;

/**
 * Quién consulta al asistente:
 * <ul>
 *   <li>VISITA (sin sesión): solo lo que el motor ya sabe; nunca gasta cuota del LLM.</li>
 *   <li>PACIENTE (y administrador, para probar): orientación prudente; puede consultar al LLM y aprende.</li>
 *   <li>MEDICO: respuesta entre colegas con fuentes; consulta al LLM y no se memoriza.</li>
 * </ul>
 */
public enum ModoAsistente {
    VISITA, PACIENTE, MEDICO;

    public String clave() {
        return name().toLowerCase();
    }

    public static ModoAsistente de(Authentication auth) {
        if (auth == null || !auth.isAuthenticated() || auth.getAuthorities() == null) {
            return VISITA;
        }
        var roles = auth.getAuthorities().stream().map(Object::toString).toList();
        if (roles.contains("ROLE_MEDICO")) {
            return MEDICO;
        }
        if (roles.contains("ROLE_PACIENTE") || roles.contains("ROLE_ADMIN")) {
            return PACIENTE;
        }
        return VISITA;
    }
}
