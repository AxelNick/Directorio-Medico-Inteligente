package pe.edu.uni.backend.config;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import pe.edu.uni.backend.exception.DemasiadasSolicitudesException;
import pe.edu.uni.backend.service.LimiteSolicitudesTriage;

/**
 * Aplica el límite de solicitudes por cliente a POST /api/v1/triages.
 * El cliente se identifica por su dirección remota; en producción, forward-headers-strategy
 * la toma de las cabeceras del proxy.
 */
@Configuration
public class LimiteTriageConfig implements WebMvcConfigurer {
    private final LimiteSolicitudesTriage limite;

    public LimiteTriageConfig(LimiteSolicitudesTriage limite) {
        this.limite = limite;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new HandlerInterceptor() {
            @Override
            public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
                if (!"POST".equalsIgnoreCase(request.getMethod())) {
                    return true;
                }
                long espera = limite.segundosDeEsperaTrasRegistrar(request.getRemoteAddr());
                if (espera > 0) {
                    response.setHeader(HttpHeaders.RETRY_AFTER, Long.toString(espera));
                    throw new DemasiadasSolicitudesException(
                            "Demasiadas consultas al asistente. Intenta de nuevo en unos segundos.");
                }
                return true;
            }
        }).addPathPatterns("/api/v1/triages");
    }
}
