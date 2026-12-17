package pe.edu.uni.backend.service;

import org.springframework.context.ApplicationEventPublisher;
import pe.edu.uni.backend.event.DirectorioMedicoCambiadoEvent;
import java.text.Normalizer;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import pe.edu.uni.backend.dto.ActualizarPerfilRequest;
import pe.edu.uni.backend.dto.CentroAtencionRequest;
import pe.edu.uni.backend.dto.CentroAtencionResponse;
import pe.edu.uni.backend.dto.PerfilMedicoResponse;
import pe.edu.uni.backend.dto.RegistroMedicoRequest;
import pe.edu.uni.backend.dto.RegistroMedicoResponse;
import pe.edu.uni.backend.entity.CentroAtencion;
import pe.edu.uni.backend.entity.Especialidad;
import pe.edu.uni.backend.entity.EstadoColegiatura;
import pe.edu.uni.backend.entity.EstadoPerfilMedico;
import pe.edu.uni.backend.entity.Medico;
import pe.edu.uni.backend.entity.Rol;
import pe.edu.uni.backend.entity.Usuario;
import pe.edu.uni.backend.exception.ConflictoException;
import pe.edu.uni.backend.exception.RecursoNoEncontradoException;
import pe.edu.uni.backend.exception.ValidacionException;
import pe.edu.uni.backend.repository.CentroAtencionRepository;
import pe.edu.uni.backend.repository.EspecialidadRepository;
import pe.edu.uni.backend.repository.MedicoRepository;
import pe.edu.uni.backend.repository.RolRepository;
import pe.edu.uni.backend.repository.UsuarioRepository;

import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Capa de negocio del dominio del medico (US-MED-02..05).
 * Recibe DTOs del controlador, aplica las reglas y delega la persistencia a los repositorios.
 * Es la unica capa que conoce las entidades JPA y las reglas de propiedad.
 */
@Service
@Transactional
public class MedicoService {

    public static final String ROL_MEDICO = "ROLE_MEDICO";
    private static final int MAX_CONTACTO_LONGITUD = 120;
    private static final Pattern PATRON_CORREO_CONTACTO = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]{2,}$");
    private static final Pattern PATRON_TELEFONO_CONTACTO = Pattern.compile("^\\+?[\\d\\s().-]{7,20}$");

    private final MedicoRepository medicoRepository;
    private final UsuarioRepository usuarioRepository;
    private final RolRepository rolRepository;
    private final CentroAtencionRepository centroRepository;
    private final EspecialidadRepository especialidadRepository;
    private final PasswordEncoder passwordEncoder;
    private final AlmacenamientoFotoService almacenamientoFoto;
    private final ApplicationEventPublisher eventos;

    public MedicoService(MedicoRepository medicoRepository,
                         UsuarioRepository usuarioRepository,
                         RolRepository rolRepository,
                         CentroAtencionRepository centroRepository,
                         EspecialidadRepository especialidadRepository,
                         PasswordEncoder passwordEncoder,
                         AlmacenamientoFotoService almacenamientoFoto, ApplicationEventPublisher eventos) {
        this.medicoRepository = medicoRepository;
        this.usuarioRepository = usuarioRepository;
        this.rolRepository = rolRepository;
        this.centroRepository = centroRepository;
        this.especialidadRepository = especialidadRepository;
        this.passwordEncoder = passwordEncoder;
        this.almacenamientoFoto = almacenamientoFoto;
        this.eventos = eventos;
    }

    // ---------- US-MED-03: registro con colegiatura PENDIENTE_VERIFICACION ----------

    /**
     * Crea el usuario de seguridad y su perfil medico en una sola transaccion.
     * La colegiatura siempre nace en PENDIENTE_VERIFICACION; solo la moderacion (US-ADM-02) la cambia.
     */
    public RegistroMedicoResponse registrar(RegistroMedicoRequest request) {
        String username = request.username().trim().toLowerCase();
        String colegiatura = normalizarColegiatura(request.colegiatura());

        if (usuarioRepository.existsByUsername(username)) {
            throw new ConflictoException("Ya existe una cuenta con ese correo");
        }
        if (medicoRepository.existsByColegiatura(colegiatura)) {
            throw new ConflictoException("La colegiatura ya esta registrada");
        }
        Rol rolMedico = rolRepository.findByNombre(ROL_MEDICO)
                .orElseThrow(() -> new IllegalStateException("No existe el rol " + ROL_MEDICO));

        Usuario usuario = new Usuario();
        usuario.setUsername(username);
        usuario.setPassword(passwordEncoder.encode(request.password()));
        usuario.setRol(rolMedico);
        usuario.setHabilitado(true);

        Medico medico = new Medico();
        medico.setUsuario(usuario);
        medico.setColegiatura(colegiatura);
        medico.setNombres(normalizarIdentidad(request.nombres()));
        medico.setApellidos(normalizarIdentidad(request.apellidos()));
        medico.setEstadoColegiatura(EstadoColegiatura.PENDIENTE_VERIFICACION);

        usuarioRepository.save(usuario);
        Medico guardado = medicoRepository.save(medico);
        return new RegistroMedicoResponse(guardado.getId(), usuario.getUsername(), guardado.getEstadoColegiatura());
    }

    // ---------- US-MED-02 / US-MED-05: carta de presentacion y especialidades ----------

    @Transactional(readOnly = true)
    public PerfilMedicoResponse obtenerPerfil(String username) {
        return PerfilMedicoResponse.desde(medicoDe(username));
    }

    public PerfilMedicoResponse actualizarPerfil(String username, ActualizarPerfilRequest request) {
        Medico medico = medicoDe(username);

        boolean cambioIdentidad = false;
        if (request.nombres() != null || request.apellidos() != null) {
            String nuevosNombres = normalizarIdentidad(request.nombres());
            String nuevosApellidos = normalizarIdentidad(request.apellidos());
            cambioIdentidad = !Objects.equals(medico.getNombres(), nuevosNombres)
                    || !Objects.equals(medico.getApellidos(), nuevosApellidos);
            medico.setNombres(nuevosNombres);
            medico.setApellidos(nuevosApellidos);
        }
        medico.setBiografia(request.biografia() == null ? null : request.biografia().trim());
        medico.setAniosExperiencia(request.aniosExperiencia());
        medico.setContacto(normalizarContacto(request.contacto()));
        boolean cambioColegiatura = aplicarColegiatura(medico, request.colegiatura());
        if ((cambioIdentidad || cambioColegiatura) && medico.getEstadoPerfil() == EstadoPerfilMedico.APROBADO) {
            medico.setEstadoPerfil(EstadoPerfilMedico.PENDIENTE_REVISION);
        }
        medico.setEspecialidades(resolverEspecialidades(medico, request.especialidadIds()));

        var guardado = medicoRepository.save(medico);
        cambios(guardado.getId());
        return PerfilMedicoResponse.desde(guardado);
    }

    public PerfilMedicoResponse actualizarFoto(String username, MultipartFile foto) {
        Medico medico = medicoRepository.bloquearParaActualizarFoto(username)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe un perfil medico para la sesion actual"));
        String anterior = medico.getFotoUrl();
        var nueva = almacenamientoFoto.guardar(medico.getId(), foto);
        almacenamientoFoto.limpiarTrasGuardar(anterior, nueva);
        medico.setFotoUrl(nueva);
        Medico guardado = medicoRepository.save(medico);
        cambios(guardado.getId());
        return PerfilMedicoResponse.desde(guardado);
    }

    /** Un cambio de numero de colegiatura obliga a una nueva verificacion. */
    private boolean aplicarColegiatura(Medico medico, String nueva) {
        String colegiatura = normalizarColegiatura(nueva);
        if (colegiatura.equals(medico.getColegiatura())) {
            return false;
        }
        if (medicoRepository.existsByColegiaturaAndIdNot(colegiatura, medico.getId())) {
            throw new ConflictoException("La colegiatura ya esta registrada por otro medico");
        }
        medico.setColegiatura(colegiatura);
        medico.setEstadoColegiatura(EstadoColegiatura.PENDIENTE_VERIFICACION);
        return true;
    }

    /**
     * Solo se pueden asignar especialidades activas del catalogo oficial.
     * Una especialidad deshabilitada que el medico ya tenia se conserva (deshabilitar no borra asignaciones).
     */
    private Set<Especialidad> resolverEspecialidades(Medico medico, List<Integer> ids) {
        if (ids == null || ids.isEmpty()) {
            return new HashSet<>();
        }
        Set<Integer> solicitados = new LinkedHashSet<>(ids);
        Map<Integer, Especialidad> encontradas = especialidadRepository.findAllById(solicitados).stream()
                .collect(Collectors.toMap(Especialidad::getId, Function.identity()));
        Set<Integer> actuales = medico.getEspecialidades().stream()
                .map(Especialidad::getId)
                .collect(Collectors.toSet());

        Set<Especialidad> resultado = new HashSet<>();
        for (Integer id : solicitados) {
            Especialidad especialidad = encontradas.get(id);
            if (especialidad == null) {
                throw new ValidacionException("La especialidad " + id + " no existe");
            }
            if (!Boolean.TRUE.equals(especialidad.getHabilitada()) && !actuales.contains(id)) {
                throw new ValidacionException("La especialidad '" + especialidad.getNombre() + "' no esta habilitada");
            }
            resultado.add(especialidad);
        }
        return resultado;
    }

    // ---------- US-MED-04: consultorios (CRUD con aislamiento por propietario) ----------

    @Transactional(readOnly = true)
    public List<CentroAtencionResponse> listarCentros(String username) {
        Medico medico = medicoDe(username);
        return centroRepository.findByMedicoIdOrderByIdAsc(medico.getId()).stream()
                .map(CentroAtencionResponse::desde)
                .toList();
    }

    public CentroAtencionResponse crearCentro(String username, CentroAtencionRequest request) {
        Medico medico = medicoDe(username);
        CentroAtencion centro = new CentroAtencion();
        centro.setMedico(medico);
        copiar(request, centro);
        var guardado = centroRepository.save(centro);
        cambios(medico.getId());
        return CentroAtencionResponse.desde(guardado);
    }

    public CentroAtencionResponse actualizarCentro(String username, Integer centroId, CentroAtencionRequest request) {
        CentroAtencion centro = centroDe(username, centroId);
        copiar(request, centro);
        var guardado = centroRepository.save(centro);
        cambios(centro.getMedico().getId());
        return CentroAtencionResponse.desde(guardado);
    }

    public void eliminarCentro(String username, Integer centroId) {
        var centro = centroDe(username, centroId);
        centroRepository.delete(centro);
        cambios(centro.getMedico().getId());
    }

    private void copiar(CentroAtencionRequest request, CentroAtencion centro) {
        centro.setNombre(request.nombre().trim());
        centro.setDireccion(request.direccion().trim());
        centro.setCiudad(request.ciudad().trim());
    }

    // ---------- helpers ----------

    /** El medico siempre se toma de la sesion; nunca de un id enviado por el cliente. */
    private Medico medicoDe(String username) {
        return medicoRepository.findByUsuarioUsername(username)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe un perfil medico para la sesion actual"));
    }

    /** Un centro ajeno responde 404, igual que uno inexistente, para no revelar ids de otros medicos. */
    private CentroAtencion centroDe(String username, Integer centroId) {
        Medico medico = medicoDe(username);
        return centroRepository.findByIdAndMedicoId(centroId, medico.getId())
                .orElseThrow(() -> new RecursoNoEncontradoException("El centro de atencion no existe"));
    }

    private static String normalizarColegiatura(String colegiatura) {
        return colegiatura.trim().toUpperCase();
    }

    private static String normalizarIdentidad(String valor) {
        if (valor == null || valor.isBlank() || valor.contains("@")) {
            throw new ValidacionException("Indica nombres y apellidos, sin correo electrónico");
        }
        return Normalizer.normalize(valor.strip().replaceAll("\\s+", " "), Normalizer.Form.NFC);
    }

    private static String normalizarContacto(String valor) {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        String limpio = valor.strip().replaceAll("\\s+", " ");
        if (limpio.length() > MAX_CONTACTO_LONGITUD) {
            throw new ValidacionException("El contacto publico no puede superar " + MAX_CONTACTO_LONGITUD + " caracteres");
        }
        boolean esCorreo = PATRON_CORREO_CONTACTO.matcher(limpio).matches();
        long digitos = limpio.chars().filter(Character::isDigit).count();
        boolean esTelefono = PATRON_TELEFONO_CONTACTO.matcher(limpio).matches() && digitos >= 7;
        if (!esCorreo && !esTelefono) {
            throw new ValidacionException("El contacto publico debe ser un telefono o correo profesional valido");
        }
        return limpio;
    }

    private void cambios(Integer id) {
        eventos.publishEvent(new DirectorioMedicoCambiadoEvent(id));
    }
}
