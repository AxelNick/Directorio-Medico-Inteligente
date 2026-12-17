package pe.edu.uni.backend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * Ejemplo aprendido por el asistente: consulta anonimizada y normalizada con la etiqueta que
 * devolvió el LLM. El vector no se guarda: se recalcula al cargar, así un cambio de modelo de
 * embeddings no requiere migrar datos.
 */
@Entity
@Table(name = "triage_conocimiento")
public class ConocimientoTriage {

    public enum Origen { LLM, ADMIN }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 300)
    private String texto;

    /** Id del catálogo; null significa que la consulta es de salud pero ninguna especialidad corresponde. */
    @Column(name = "especialidad_id")
    private Integer especialidadId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AlcanceTriage alcance;

    /** Orientación breve que dio el LLM; se reutiliza con consultas parecidas (también para visitas). */
    @Column(length = 700)
    private String orientacion;

    /** Especialidad que sugirió el LLM cuando el catálogo no la tiene. */
    @Column(name = "especialidad_sugerida", length = 80)
    private String especialidadSugerida;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Origen origen;

    @Column(nullable = false)
    private Instant creado = Instant.now();

    /** Vector semántico (float32 en Base64) del modelo indicado; null si aún no se calculó. */
    @Column(name = "vector_semantico", length = 8000)
    private String vectorSemantico;

    @Column(name = "modelo_semantico", length = 60)
    private String modeloSemantico;

    protected ConocimientoTriage() {}

    public ConocimientoTriage(String texto, AlcanceTriage alcance, Integer especialidadId, Origen origen) {
        this(texto, alcance, especialidadId, null, null, origen);
    }

    public ConocimientoTriage(String texto, AlcanceTriage alcance, Integer especialidadId, String orientacion,
            String especialidadSugerida, Origen origen) {
        this.texto = texto;
        this.alcance = alcance;
        this.especialidadId = especialidadId;
        this.orientacion = orientacion;
        this.especialidadSugerida = especialidadSugerida;
        this.origen = origen;
    }

    public Long getId() { return id; }
    public String getTexto() { return texto; }
    public Integer getEspecialidadId() { return especialidadId; }
    public AlcanceTriage getAlcance() { return alcance; }
    public Origen getOrigen() { return origen; }
    public String getOrientacion() { return orientacion; }
    public String getEspecialidadSugerida() { return especialidadSugerida; }
    public Instant getCreado() { return creado; }
    public String getVectorSemantico() { return vectorSemantico; }
    public String getModeloSemantico() { return modeloSemantico; }

    public void asignarVectorSemantico(String vector, String modelo) {
        this.vectorSemantico = vector;
        this.modeloSemantico = modelo;
    }
}
