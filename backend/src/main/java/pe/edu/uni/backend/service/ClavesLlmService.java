package pe.edu.uni.backend.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.uni.backend.config.TriageIaProperties;
import pe.edu.uni.backend.entity.AjusteTriage;
import pe.edu.uni.backend.entity.ClaveLlm;
import pe.edu.uni.backend.exception.ApiException;
import pe.edu.uni.backend.exception.ConflictoException;
import pe.edu.uni.backend.repository.AjusteTriageRepository;
import pe.edu.uni.backend.repository.ClaveLlmRepository;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Registro de claves del LLM y del interruptor general. El administrador ingresa, apaga, enciende o borra
 * claves en caliente; las del .env aparecen también y se pueden apagar, pero solo se quitan editando el .env.
 * Nunca devuelve ni registra el valor de una clave: solo alias, huella SHA-256 y sus 4 últimos caracteres.
 */
@Service
public class ClavesLlmService {

    /** Clave lista para usar. {@code valor} nunca sale del backend. */
    public record ClaveUtilizable(String huella, String valor) {}

    private static final Pattern FORMATO = Pattern.compile("[A-Za-z0-9._\\-]{20,200}");

    private final ClaveLlmRepository claves;
    private final AjusteTriageRepository ajustes;
    private final CifradoClaves cifrado;
    private final List<String> delEntorno;
    private final boolean usarLlmInicial;
    private final AuditoriaService auditoria;

    private volatile List<ClaveUtilizable> activas;
    private volatile Boolean usarLlm;

    public ClavesLlmService(ClaveLlmRepository claves, AjusteTriageRepository ajustes, CifradoClaves cifrado,
            TriageIaProperties propiedades, @Value("${app.triage.provider:simulado}") String proveedor,
            AuditoriaService auditoria) {
        this.claves = claves;
        this.ajustes = ajustes;
        this.cifrado = cifrado;
        this.delEntorno = propiedades.getGemini().clavesValidas();
        this.usarLlmInicial = "gemini".equals(proveedor);
        this.auditoria = auditoria;
    }

    /** Claves encendidas y legibles, en orden de alta. Se recalcula solo cuando el administrador cambia algo. */
    public List<ClaveUtilizable> activas() {
        var actuales = activas;
        if (actuales == null) {
            actuales = recargar();
        }
        return actuales;
    }

    public boolean usarLlm() {
        var actual = usarLlm;
        if (actual == null) {
            actual = ajustes.findById(AjusteTriage.UNICO).map(AjusteTriage::isUsarLlm).orElse(usarLlmInicial);
            usarLlm = actual;
        }
        return actual;
    }

    @Transactional
    public synchronized boolean cambiarUsarLlm(boolean valor, String actor) {
        boolean anterior = usarLlm();
        var ajuste = ajustes.findById(AjusteTriage.UNICO).orElseGet(() -> new AjusteTriage(anterior));
        ajuste.setUsarLlm(valor);
        ajustes.save(ajuste);
        usarLlm = valor;
        if (anterior != valor) {
            auditoria.registrarEvento(actor, "ACTUALIZAR", "Asistente", "usarLlm", String.valueOf(anterior), String.valueOf(valor));
        }
        return valor;
    }

    public List<ClaveLlm> todas() {
        sincronizarEntorno();
        return claves.findAllByOrderByIdAsc();
    }

    /** ¿Se puede usar? Falso si fue cifrada con otra llave o si salió del .env. */
    public boolean legible(ClaveLlm clave) {
        return valor(clave).isPresent();
    }

    @Transactional
    public synchronized ClaveLlm agregar(String alias, String valor, String actor) {
        String limpio = valor == null ? "" : valor.trim();
        if (!FORMATO.matcher(limpio).matches()) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "La clave debe tener entre 20 y 200 caracteres, sin espacios (letras, números, punto, guion o guion bajo)");
        }
        String nombre = alias == null || alias.isBlank() ? "Clave" : alias.trim();
        String huella = huella(limpio);
        if (claves.findByHuella(huella).isPresent()) {
            throw new ConflictoException("Esa clave ya está registrada");
        }
        var nueva = claves.save(new ClaveLlm(nombre, huella, limpio.substring(limpio.length() - 4),
                cifrado.cifrar(limpio), ClaveLlm.Origen.ADMIN));
        activas = null;
        auditoria.registrarEvento(actor, "CREAR", "Clave LLM", "huella", null, nombre + " · " + huella);
        return nueva;
    }

    @Transactional
    public synchronized ClaveLlm cambiarEstado(Long id, boolean activa, String actor) {
        var clave = buscar(id);
        if (clave.isActiva() != activa) {
            clave.setActiva(activa);
            claves.save(clave);
            activas = null;
            auditoria.registrarEvento(actor, "ACTUALIZAR", "Clave LLM", "activa · " + clave.getHuella(),
                    String.valueOf(!activa), String.valueOf(activa));
        }
        return clave;
    }

    @Transactional
    public synchronized void eliminar(Long id, String actor) {
        var clave = buscar(id);
        if (clave.getOrigen() == ClaveLlm.Origen.ENTORNO && delEntorno.stream().anyMatch(v -> huella(v).equals(clave.getHuella()))) {
            throw new ConflictoException("Esta clave viene del archivo .env del servidor: apágala aquí o quítala de ese archivo");
        }
        claves.delete(clave);
        activas = null;
        auditoria.registrarEvento(actor, "ELIMINAR", "Clave LLM", "huella", clave.getAlias() + " · " + clave.getHuella(), null);
    }

    private ClaveLlm buscar(Long id) {
        return claves.findById(id).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Clave no encontrada"));
    }

    private synchronized List<ClaveUtilizable> recargar() {
        if (activas != null) {
            return activas;
        }
        var lista = new ArrayList<ClaveUtilizable>();
        for (var clave : todas()) {
            if (clave.isActiva()) {
                valor(clave).ifPresent(v -> lista.add(new ClaveUtilizable(clave.getHuella(), v)));
            }
        }
        activas = List.copyOf(lista);
        return activas;
    }

    private Optional<String> valor(ClaveLlm clave) {
        if (clave.getOrigen() == ClaveLlm.Origen.ENTORNO) {
            return delEntorno.stream().filter(v -> huella(v).equals(clave.getHuella())).findFirst();
        }
        return clave.getCifrada() == null ? Optional.empty() : cifrado.descifrar(clave.getCifrada());
    }

    /** Las claves del .env se registran (solo huella) para poder apagarlas desde la pantalla. */
    private void sincronizarEntorno() {
        int n = 1;
        for (String valor : delEntorno) {
            String huella = huella(valor);
            if (claves.findByHuella(huella).isEmpty()) {
                claves.save(new ClaveLlm("Servidor (.env) " + n, huella, valor.substring(Math.max(0, valor.length() - 4)),
                        null, ClaveLlm.Origen.ENTORNO));
            }
            n++;
        }
    }

    public static String huella(String clave) {
        try {
            var digest = MessageDigest.getInstance("SHA-256").digest(clave.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest).substring(0, 12);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
