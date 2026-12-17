package pe.edu.uni.backend.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import pe.edu.uni.backend.adapter.EmbeddingsSemanticos;
import pe.edu.uni.backend.adapter.GuiaSintomas;
import pe.edu.uni.backend.adapter.ProveedorEmbeddings;
import pe.edu.uni.backend.config.TriageIaProperties;
import pe.edu.uni.backend.entity.AlcanceTriage;
import pe.edu.uni.backend.entity.ConocimientoTriage;
import pe.edu.uni.backend.repository.ConocimientoTriageRepository;

import java.nio.ByteBuffer;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.regex.Pattern;

/**
 * Memoria semántica del asistente (segunda etapa). Guarda las respuestas del LLM como ejemplos
 * etiquetados y resuelve consultas nuevas por vecino más cercano: si un ejemplo supera el umbral
 * de similitud con margen suficiente sobre otra etiqueta, la consulta se responde sin gastar cuota.
 * Antes de guardar, el texto se anonimiza (correos, números largos, enlaces) y se normaliza.
 */
@Service
public class MemoriaTriage {

    private static final Logger log = LoggerFactory.getLogger(MemoriaTriage.class);
    private static final Pattern CORREO = Pattern.compile("\\S+@\\S+");
    private static final Pattern ENLACE = Pattern.compile("(https?://|www\\.)\\S+", Pattern.CASE_INSENSITIVE);
    private static final Pattern NUMERO_LARGO = Pattern.compile("\\d{5,}");
    private static final int LARGO_MAXIMO = 300;

    public record Coincidencia(Long id, AlcanceTriage alcance, Integer especialidadId, double similitud,
            String orientacion, String especialidadSugerida) {}

    private record Entrada(Long id, float[] vector, AlcanceTriage alcance, Integer especialidadId,
            String orientacion, String especialidadSugerida, AtomicReference<float[]> semantico) {
        Entrada(Long id, float[] vector, AlcanceTriage alcance, Integer especialidadId, String orientacion,
                String especialidadSugerida) {
            this(id, vector, alcance, especialidadId, orientacion, especialidadSugerida, new AtomicReference<>());
        }

        boolean mismaEtiqueta(Entrada otra) {
            return alcance == otra.alcance && Objects.equals(especialidadId, otra.especialidadId);
        }
    }

    private final ConocimientoTriageRepository repositorio;
    private final ProveedorEmbeddings embeddings;
    private final TriageIaProperties propiedades;
    private final List<Entrada> entradas = new CopyOnWriteArrayList<>();
    private volatile boolean cargada;
    /** Embeddings semánticos remotos (opcionales): sin ellos la memoria es solo local. */
    private EmbeddingsSemanticos semanticos;
    /** Vectores semánticos recientes por texto, para no pedir dos veces el de la misma consulta. */
    private final Map<String, float[]> recientes = java.util.Collections.synchronizedMap(
            new LinkedHashMap<>(16, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, float[]> mayor) {
                    return size() > 64;
                }
            });
    /** Cuántos ejemplos sin vector semántico se completan por búsqueda, para repartir el costo. */
    static final int RELLENO_POR_BUSQUEDA = 10;

    @Autowired
    public MemoriaTriage(ConocimientoTriageRepository repositorio, ProveedorEmbeddings embeddings,
            TriageIaProperties propiedades) {
        this.repositorio = repositorio;
        this.embeddings = embeddings;
        this.propiedades = propiedades;
    }

    @Autowired(required = false)
    public void usarSemanticos(EmbeddingsSemanticos semanticos) {
        this.semanticos = semanticos;
    }

    private boolean semanticaActiva() {
        return semanticos != null && propiedades.isMemoriaSemantica();
    }

    /**
     * Segunda oportunidad, por significado, cuando la búsqueda local no encontró nada. Cuesta una llamada de
     * embeddings (más el relleno de ejemplos antiguos), nunca una consulta de generación. Solo para pacientes.
     */
    public Optional<Coincidencia> buscarSemantica(String mensaje) {
        if (!semanticaActiva()) {
            return Optional.empty();
        }
        cargar();
        if (entradas.isEmpty()) {
            return Optional.empty();
        }
        var consulta = vectorSemantico(anonimizar(mensaje));
        if (consulta.isEmpty()) {
            log.info("Memoria semántica: sin vector para la consulta; se sigue al LLM");
            return Optional.empty();
        }
        rellenar();
        Entrada mejor = null;
        double mejorSimilitud = -1;
        for (Entrada entrada : entradas) {
            float[] vector = entrada.semantico().get();
            if (vector != null) {
                double similitud = ProveedorEmbeddings.similitud(consulta.get(), vector);
                if (similitud > mejorSimilitud) {
                    mejorSimilitud = similitud;
                    mejor = entrada;
                }
            }
        }
        if (mejor == null) {
            log.info("Memoria semántica: ningún ejemplo tiene vector todavía");
            return Optional.empty();
        }
        double rival = -1;
        for (Entrada entrada : entradas) {
            float[] vector = entrada.semantico().get();
            if (vector != null && !entrada.mismaEtiqueta(mejor)) {
                rival = Math.max(rival, ProveedorEmbeddings.similitud(consulta.get(), vector));
            }
        }
        long conVector = entradas.stream().filter(e -> e.semantico().get() != null).count();
        log.info("Memoria semántica: mejor {} rival {} ({} de {} ejemplos con vector)",
                String.format("%.3f", mejorSimilitud), String.format("%.3f", rival), conVector, entradas.size());
        if (mejorSimilitud < propiedades.getUmbralSemantico()
                || mejorSimilitud - rival < propiedades.getMargenSemantico()) {
            return Optional.empty();
        }
        return Optional.of(new Coincidencia(mejor.id(), mejor.alcance(), mejor.especialidadId(), mejorSimilitud,
                mejor.orientacion(), mejor.especialidadSugerida()));
    }

    private Optional<float[]> vectorSemantico(String texto) {
        float[] guardado = recientes.get(texto);
        if (guardado != null) {
            return Optional.of(guardado);
        }
        var vector = semanticos.vectorizar(texto);
        vector.ifPresent(v -> recientes.put(texto, v));
        return vector;
    }

    /** Completa vectores de ejemplos aprendidos antes de activar la memoria semántica, unos pocos por vez. */
    private void rellenar() {
        int pendientes = RELLENO_POR_BUSQUEDA;
        for (Entrada entrada : entradas) {
            if (pendientes == 0) {
                return;
            }
            if (entrada.semantico().get() != null || entrada.id() == null || repositorio == null) {
                continue;
            }
            pendientes--;
            var ejemplo = repositorio.findById(entrada.id());
            if (ejemplo.isEmpty()) {
                continue;
            }
            var vector = vectorSemantico(ejemplo.get().getTexto());
            if (vector.isEmpty()) {
                return;
            }
            entrada.semantico().set(vector.get());
            ejemplo.get().asignarVectorSemantico(codificar(vector.get()), semanticos.modelo());
            repositorio.save(ejemplo.get());
        }
    }

    static String codificar(float[] vector) {
        var buffer = ByteBuffer.allocate(vector.length * Float.BYTES);
        for (float valor : vector) {
            buffer.putFloat(valor);
        }
        return Base64.getEncoder().encodeToString(buffer.array());
    }

    static float[] decodificar(String texto) {
        var buffer = ByteBuffer.wrap(Base64.getDecoder().decode(texto));
        float[] vector = new float[buffer.remaining() / Float.BYTES];
        for (int i = 0; i < vector.length; i++) {
            vector[i] = buffer.getFloat();
        }
        return vector;
    }

    /** Memoria sin persistencia, para pruebas unitarias. */
    public static MemoriaTriage enMemoria(ProveedorEmbeddings embeddings, TriageIaProperties propiedades) {
        return new MemoriaTriage(null, embeddings, propiedades);
    }

    public Optional<Coincidencia> buscar(String mensaje) {
        cargar();
        if (entradas.isEmpty()) {
            return Optional.empty();
        }
        float[] consulta = embeddings.vectorizar(anonimizar(mensaje));
        Entrada mejor = null;
        double mejorSimilitud = -1;
        for (Entrada entrada : entradas) {
            double similitud = ProveedorEmbeddings.similitud(consulta, entrada.vector());
            if (similitud > mejorSimilitud) {
                mejorSimilitud = similitud;
                mejor = entrada;
            }
        }
        double rival = -1;
        for (Entrada entrada : entradas) {
            if (!entrada.mismaEtiqueta(mejor)) {
                rival = Math.max(rival, ProveedorEmbeddings.similitud(consulta, entrada.vector()));
            }
        }
        if (mejorSimilitud < propiedades.getUmbralMemoria()
                || mejorSimilitud - rival < propiedades.getMargenMemoria()) {
            return Optional.empty();
        }
        return Optional.of(new Coincidencia(mejor.id(), mejor.alcance(), mejor.especialidadId(), mejorSimilitud,
                mejor.orientacion(), mejor.especialidadSugerida()));
    }

    /** Memoriza la etiqueta del LLM. Un fallo al guardar nunca afecta la respuesta al paciente. */
    public void aprender(String mensaje, AlcanceTriage alcance, Integer especialidadId) {
        aprender(mensaje, alcance, especialidadId, null, null);
    }

    /**
     * Memoriza la consulta y sus variantes (otras maneras de decir lo mismo que propuso el LLM) con la misma etiqueta:
     * así una paráfrasis futura se resuelve sin gastar cuota.
     */
    public void aprender(String mensaje, AlcanceTriage alcance, Integer especialidadId, String orientacion,
            String especialidadSugerida, List<String> variantes) {
        aprender(mensaje, alcance, especialidadId, orientacion, especialidadSugerida);
        for (String variante : variantes) {
            aprender(variante, alcance, especialidadId, orientacion, especialidadSugerida);
        }
    }

    /** Memoriza también la orientación y la especialidad sugerida, para responder igual a la próxima consulta parecida. */
    public void aprender(String mensaje, AlcanceTriage alcance, Integer especialidadId, String orientacion,
            String especialidadSugerida) {
        if (!propiedades.isAprender()) {
            return;
        }
        cargar();
        String texto = anonimizar(mensaje);
        if (texto.length() < 3 || entradas.size() >= propiedades.getMaxConocimiento()) {
            return;
        }
        try {
            Long id = null;
            if (repositorio != null && repositorio.existsByTexto(texto)) {
                return;
            }
            float[] semantico = semanticaActiva() ? vectorSemantico(texto).orElse(null) : null;
            if (repositorio != null) {
                var ejemplo = new ConocimientoTriage(texto, alcance, especialidadId, orientacion,
                        especialidadSugerida, ConocimientoTriage.Origen.LLM);
                if (semantico != null) {
                    ejemplo.asignarVectorSemantico(codificar(semantico), semanticos.modelo());
                }
                id = repositorio.save(ejemplo).getId();
            }
            var entrada = new Entrada(id, embeddings.vectorizar(texto), alcance, especialidadId, orientacion,
                    especialidadSugerida);
            entrada.semantico().set(semantico);
            entradas.add(entrada);
        } catch (RuntimeException e) {
            log.warn("No se pudo memorizar la respuesta del LLM: {}", e.getClass().getSimpleName());
        }
    }

    public boolean olvidar(Long id) {
        if (repositorio == null || !repositorio.existsById(id)) {
            return false;
        }
        repositorio.deleteById(id);
        entradas.removeIf(entrada -> id.equals(entrada.id()));
        return true;
    }

    public int tamano() {
        cargar();
        return entradas.size();
    }

    private void cargar() {
        if (cargada) {
            return;
        }
        synchronized (this) {
            if (cargada) {
                return;
            }
            if (repositorio != null) {
                for (ConocimientoTriage ejemplo : repositorio.findAll()) {
                    var entrada = new Entrada(ejemplo.getId(), embeddings.vectorizar(ejemplo.getTexto()),
                            ejemplo.getAlcance(), ejemplo.getEspecialidadId(), ejemplo.getOrientacion(),
                            ejemplo.getEspecialidadSugerida());
                    if (ejemplo.getVectorSemantico() != null && semanticos != null
                            && semanticos.modelo().equals(ejemplo.getModeloSemantico())) {
                        entrada.semantico().set(pe.edu.uni.backend.adapter.GeminiEmbeddings.normalizar(
                                decodificar(ejemplo.getVectorSemantico())));
                    }
                    entradas.add(entrada);
                }
                log.info("Memoria del asistente cargada: {} ejemplos ({})", entradas.size(), embeddings.modelo());
            }
            cargada = true;
        }
    }

    /** Quita datos identificables y normaliza; es lo único que se persiste de la consulta. */
    static String anonimizar(String mensaje) {
        if (mensaje == null) {
            return "";
        }
        String limpio = ENLACE.matcher(mensaje).replaceAll(" ");
        limpio = CORREO.matcher(limpio).replaceAll(" ");
        limpio = NUMERO_LARGO.matcher(limpio).replaceAll(" ");
        limpio = GuiaSintomas.normalizar(limpio);
        return limpio.length() > LARGO_MAXIMO ? limpio.substring(0, LARGO_MAXIMO).trim() : limpio;
    }
}
