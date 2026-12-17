package pe.edu.uni.backend.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

/**
 * Configuración del asistente en tres etapas (filtro de alcance, motor local con memoria y LLM).
 * Todos los valores tienen un predeterminado y se ajustan con variables de entorno, por ejemplo
 * {@code APP_TRIAGE_IA_GEMINI_APIKEYS=clave1,clave2} o {@code APP_TRIAGE_IA_UMBRALMEMORIA=0.8}.
 * Las claves nunca se escriben en archivos versionados.
 */
@ConfigurationProperties(prefix = "app.triage.ia")
public class TriageIaProperties {

    /** Similitud coseno mínima para resolver una consulta con un ejemplo memorizado. */
    private double umbralMemoria = 0.78;
    /** Ventaja mínima del mejor ejemplo frente a la mejor etiqueta distinta (evita empates ambiguos). */
    private double margenMemoria = 0.05;
    /**
     * Memoria semántica con embeddings de Gemini, solo para pacientes y solo si la local no encontró nada.
     * Umbral y margen salen de la evaluación del 16/12/2026: paráfrasis entre 0,947 y 0,995; consultas parecidas
     * pero distintas entre 0,900 y 0,954.
     */
    private boolean memoriaSemantica = true;
    private double umbralSemantico = 0.96;
    private double margenSemantico = 0.01;
    /** Si es false, el motor consulta la memoria pero no guarda respuestas nuevas del LLM. */
    private boolean aprender = true;
    /** Tope de ejemplos aprendidos, para acotar memoria y tiempo de búsqueda. */
    private int maxConocimiento = 5000;
    /** Términos adicionales que marcan una consulta como fuera del propósito médico. */
    private List<String> prohibidosAdicionales = new ArrayList<>();
    /** Secreto para cifrar las claves que ingresa el administrador; si falta se usa el secreto JWT. */
    private String claveCifrado = "";
    private final Gemini gemini = new Gemini();

    public static class Gemini {
        /** Una o más claves; el motor rota entre ellas al agotarse la cuota diaria de cada una. */
        private List<String> apiKeys = new ArrayList<>();
        private String modelo = "gemini-flash-lite-latest";
        private String endpoint = "https://generativelanguage.googleapis.com/v1beta";
        /** Consultas que el motor se permite por clave y por día (la cuota gratuita es reducida). */
        /**
         * Consultas por día y por clave. Por defecto, el límite gratuito de Gemini 3.5 Flash Lite según AI Studio
         * (16/12/2026); Google lo aplica por proyecto, así que dos claves del mismo proyecto lo comparten.
         */
        private int limiteDiarioPorClave = 500;
        /** Límite por minuto de Google, solo informativo: si se supera, el 429 pausa la clave unos segundos. */
        private int limitePorMinuto = 15;
        /** La cuota diaria de Gemini se reinicia a medianoche, hora del Pacífico. */
        private String zonaHoraria = "America/Los_Angeles";
        private int timeoutSegundos = 10;
        /** Modo médico: búsqueda de Google para citar fuentes con enlace. Sin ella se citan sin enlaces. */
        private boolean busquedaWeb = true;
        /** Modelo de embeddings para la memoria semántica; tiene su propia cuota, aparte de la de generación. */
        private String modeloEmbeddings = "gemini-embedding-001";
        private int dimensionesEmbeddings = 768;

        public List<String> getApiKeys() { return apiKeys; }
        public void setApiKeys(List<String> apiKeys) { this.apiKeys = apiKeys; }
        public String getModelo() { return modelo; }
        public void setModelo(String modelo) { this.modelo = modelo; }
        public String getEndpoint() { return endpoint; }
        public void setEndpoint(String endpoint) { this.endpoint = endpoint; }
        public int getLimiteDiarioPorClave() { return limiteDiarioPorClave; }
        public void setLimiteDiarioPorClave(int limiteDiarioPorClave) { this.limiteDiarioPorClave = limiteDiarioPorClave; }
        public int getLimitePorMinuto() { return limitePorMinuto; }
        public void setLimitePorMinuto(int limitePorMinuto) { this.limitePorMinuto = limitePorMinuto; }
        public String getZonaHoraria() { return zonaHoraria; }
        public void setZonaHoraria(String zonaHoraria) { this.zonaHoraria = zonaHoraria; }
        public int getTimeoutSegundos() { return timeoutSegundos; }
        public boolean isBusquedaWeb() { return busquedaWeb; }
        public String getModeloEmbeddings() { return modeloEmbeddings; }
        public void setModeloEmbeddings(String modeloEmbeddings) { this.modeloEmbeddings = modeloEmbeddings; }
        public int getDimensionesEmbeddings() { return dimensionesEmbeddings; }
        public void setDimensionesEmbeddings(int dimensionesEmbeddings) { this.dimensionesEmbeddings = dimensionesEmbeddings; }
        public void setBusquedaWeb(boolean busquedaWeb) { this.busquedaWeb = busquedaWeb; }
        public void setTimeoutSegundos(int timeoutSegundos) { this.timeoutSegundos = timeoutSegundos; }

        /** Claves no vacías, sin espacios alrededor. */
        public List<String> clavesValidas() {
            return apiKeys == null ? List.of()
                    : apiKeys.stream().map(String::trim).filter(clave -> !clave.isEmpty()).distinct().toList();
        }
    }

    public double getUmbralMemoria() { return umbralMemoria; }
    public void setUmbralMemoria(double umbralMemoria) { this.umbralMemoria = umbralMemoria; }
    public double getMargenMemoria() { return margenMemoria; }
    public boolean isMemoriaSemantica() { return memoriaSemantica; }
    public void setMemoriaSemantica(boolean memoriaSemantica) { this.memoriaSemantica = memoriaSemantica; }
    public double getUmbralSemantico() { return umbralSemantico; }
    public void setUmbralSemantico(double umbralSemantico) { this.umbralSemantico = umbralSemantico; }
    public double getMargenSemantico() { return margenSemantico; }
    public void setMargenSemantico(double margenSemantico) { this.margenSemantico = margenSemantico; }
    public void setMargenMemoria(double margenMemoria) { this.margenMemoria = margenMemoria; }
    public boolean isAprender() { return aprender; }
    public void setAprender(boolean aprender) { this.aprender = aprender; }
    public int getMaxConocimiento() { return maxConocimiento; }
    public void setMaxConocimiento(int maxConocimiento) { this.maxConocimiento = maxConocimiento; }
    public List<String> getProhibidosAdicionales() { return prohibidosAdicionales; }
    public void setProhibidosAdicionales(List<String> prohibidosAdicionales) { this.prohibidosAdicionales = prohibidosAdicionales; }
    public String getClaveCifrado() { return claveCifrado; }
    public void setClaveCifrado(String claveCifrado) { this.claveCifrado = claveCifrado; }
    public Gemini getGemini() { return gemini; }
}
