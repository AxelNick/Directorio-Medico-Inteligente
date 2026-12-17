package pe.edu.uni.backend.service;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.uni.backend.entity.TerminoTriage;
import pe.edu.uni.backend.entity.TerminoTriage.Tipo;
import pe.edu.uni.backend.exception.ApiException;
import pe.edu.uni.backend.exception.ConflictoException;
import pe.edu.uni.backend.repository.TerminoTriageRepository;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Reglas editables del asistente. La primera vez copia las reglas iniciales a la base; después el administrador
 * agrega o quita términos y el cambio rige en la siguiente consulta, sin reiniciar. Las señales de emergencia
 * iniciales no se pueden quitar: son el piso de seguridad.
 */
@Service
public class ReglasTriageService {

    public static final Set<String> IDIOMAS = Set.of("es", "en", "pt", "qu", "fr", "it", "de", "otro");

    private final TerminoTriageRepository repositorio;
    private final AuditoriaService auditoria;
    private volatile ReglasBase.Reglas cache;

    public ReglasTriageService(TerminoTriageRepository repositorio, AuditoriaService auditoria) {
        this.repositorio = repositorio;
        this.auditoria = auditoria;
    }

    public ReglasBase.Reglas reglas() {
        var actual = cache;
        if (actual == null) {
            actual = recargar();
        }
        return actual;
    }

    public List<TerminoTriage> listar() {
        reglas();
        return repositorio.findAllByOrderByTipoAscTemaAscIdiomaAscTerminoAsc();
    }

    @Transactional
    public synchronized TerminoTriage agregar(Tipo tipo, String tema, String idioma, String termino, String actor) {
        reglas();
        String normalizado = ReglasBase.normalizar(termino);
        String raiz = normalizado.endsWith("*") ? normalizado.substring(0, normalizado.length() - 1) : normalizado;
        // Un término demasiado corto atraparía casi cualquier consulta ("a*", "de").
        if (raiz.length() < 3) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "El término debe tener al menos 3 letras útiles");
        }
        String codigoIdioma = idioma == null ? "otro" : idioma.trim().toLowerCase();
        if (!IDIOMAS.contains(codigoIdioma)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Idioma no válido");
        }
        if (repositorio.existsByTipoAndNormalizado(tipo, normalizado)) {
            throw new ConflictoException("Ese término ya está en las reglas de este tipo");
        }
        String nombreTema = tema == null || tema.isBlank() ? "General" : tema.trim();
        var nuevo = repositorio.save(new TerminoTriage(tipo, nombreTema, codigoIdioma, termino.trim(), normalizado,
                TerminoTriage.Origen.ADMIN));
        cache = null;
        auditoria.registrarEvento(actor, "CREAR", "Regla del asistente", tipo.name(), null,
                nombreTema + " · " + codigoIdioma + " · " + termino.trim());
        return nuevo;
    }

    @Transactional
    public synchronized void eliminar(Long id, String actor) {
        var termino = repositorio.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Término no encontrado"));
        if (termino.getTipo() == Tipo.EMERGENCIA && termino.getOrigen() == TerminoTriage.Origen.SISTEMA) {
            throw new ConflictoException("Las señales de emergencia iniciales no se pueden quitar");
        }
        repositorio.delete(termino);
        cache = null;
        auditoria.registrarEvento(actor, "ELIMINAR", "Regla del asistente", termino.getTipo().name(),
                termino.getTema() + " · " + termino.getIdioma() + " · " + termino.getTermino(), null);
    }

    private synchronized ReglasBase.Reglas recargar() {
        if (cache != null) {
            return cache;
        }
        if (repositorio.count() == 0) {
            sembrar();
        }
        var terminos = new ArrayList<Map.Entry<Tipo, String>>();
        for (var termino : repositorio.findAll()) {
            terminos.add(Map.entry(termino.getTipo(), termino.getNormalizado()));
        }
        cache = ReglasBase.construir(terminos);
        return cache;
    }

    private void sembrar() {
        var vistos = new java.util.HashSet<String>();
        var nuevos = new ArrayList<TerminoTriage>();
        for (var semilla : ReglasBase.SEMILLAS) {
            for (String termino : semilla.terminos()) {
                String normalizado = ReglasBase.normalizar(termino);
                if (vistos.add(semilla.tipo() + "|" + normalizado)) {
                    nuevos.add(new TerminoTriage(semilla.tipo(), semilla.tema(), semilla.idioma(), termino, normalizado,
                            TerminoTriage.Origen.SISTEMA));
                }
            }
        }
        repositorio.saveAll(nuevos);
    }
}
