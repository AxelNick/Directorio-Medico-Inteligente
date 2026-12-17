package pe.edu.uni.backend.entity;

import jakarta.persistence.*;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Perfil profesional del medico (US-MED-02..05 y moderacion US-ADM-02).
 * Relaciones: 1:1 con Usuario, 1:N con CentroAtencion y N:M con Especialidad.
 */
@Entity
@org.hibernate.annotations.DynamicUpdate
@Table(name = "medicos", indexes = {
        // Filtros del directorio público: perfil aprobado, colegiatura verificada y búsqueda por CMP.
        @Index(name = "idx_medicos_estado_perfil", columnList = "estado_perfil"),
        @Index(name = "idx_medicos_estado_colegiatura", columnList = "estado_colegiatura"),
        @Index(name = "idx_medicos_colegiatura", columnList = "colegiatura")
})
public class Medico {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "usuario_id", nullable = false, unique = true)
    private Usuario usuario;

    @Column(length = 100)
    private String nombres;

    @Column(length = 100)
    private String apellidos;

    @Column(nullable = false, unique = true, length = 20)
    private String colegiatura;

    @Enumerated(EnumType.STRING)
    @Column(name = "estado_colegiatura", nullable = false, length = 30)
    private EstadoColegiatura estadoColegiatura = EstadoColegiatura.PENDIENTE_VERIFICACION;

    @Enumerated(EnumType.STRING)
    @Column(name = "estado_perfil", length = 30)
    private EstadoPerfilMedico estadoPerfil = EstadoPerfilMedico.PENDIENTE_REVISION;

    @Column(length = 2000)
    private String biografia;

    @Column(name = "anios_experiencia")
    private Integer aniosExperiencia;

    @Column(name = "foto_url")
    private String fotoUrl;

    @Column(length = 120)
    private String contacto;

    @ManyToMany(fetch = FetchType.LAZY)
    @org.hibernate.annotations.BatchSize(size = 64)
    @JoinTable(
            name = "medico_especialidad",
            joinColumns = @JoinColumn(name = "medico_id"),
            inverseJoinColumns = @JoinColumn(name = "especialidad_id"))
    private Set<Especialidad> especialidades = new HashSet<>();

    @OneToMany(mappedBy = "medico", cascade = CascadeType.ALL, orphanRemoval = true)
    @org.hibernate.annotations.BatchSize(size = 64)
    private List<CentroAtencion> centros = new ArrayList<>();

    public Integer getId() { return id; }
    public void setId(Integer id) { this.id = id; }
    public Usuario getUsuario() { return usuario; }
    public void setUsuario(Usuario usuario) { this.usuario = usuario; }
    public String getNombres() { return nombres; }
    public void setNombres(String nombres) { this.nombres = nombres; }
    public String getApellidos() { return apellidos; }
    public void setApellidos(String apellidos) { this.apellidos = apellidos; }
    public String getColegiatura() { return colegiatura; }
    public void setColegiatura(String colegiatura) { this.colegiatura = colegiatura; }
    public EstadoColegiatura getEstadoColegiatura() { return estadoColegiatura; }
    public void setEstadoColegiatura(EstadoColegiatura estadoColegiatura) { this.estadoColegiatura = estadoColegiatura; }
    public EstadoPerfilMedico getEstadoPerfil() {
        return estadoPerfil != null ? estadoPerfil : EstadoPerfilMedico.PENDIENTE_REVISION;
    }
    public void setEstadoPerfil(EstadoPerfilMedico estadoPerfil) { this.estadoPerfil = estadoPerfil; }
    public String getBiografia() { return biografia; }
    public void setBiografia(String biografia) { this.biografia = biografia; }
    public Integer getAniosExperiencia() { return aniosExperiencia; }
    public void setAniosExperiencia(Integer aniosExperiencia) { this.aniosExperiencia = aniosExperiencia; }
    public String getFotoUrl() { return fotoUrl; }
    public void setFotoUrl(String fotoUrl) { this.fotoUrl = fotoUrl; }
    public String getContacto() { return contacto; }
    public void setContacto(String contacto) { this.contacto = contacto; }
    public Set<Especialidad> getEspecialidades() { return especialidades; }
    public void setEspecialidades(Set<Especialidad> especialidades) { this.especialidades = especialidades; }
    public List<CentroAtencion> getCentros() { return centros; }
    public void setCentros(List<CentroAtencion> centros) { this.centros = centros; }
}
