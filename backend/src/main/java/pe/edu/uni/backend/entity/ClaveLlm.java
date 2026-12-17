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
 * Clave del LLM que el administrador puede encender o apagar. Las que ingresa desde la pantalla se
 * guardan cifradas (AES-GCM); las del entorno (.env) solo se registran por huella, nunca su valor.
 */
@Entity
@Table(name = "triage_clave_llm")
public class ClaveLlm {

    public enum Origen { ADMIN, ENTORNO }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 60)
    private String alias;

    @Column(nullable = false, unique = true, length = 16)
    private String huella;

    /** Últimos 4 caracteres, para que el administrador reconozca la clave sin verla completa. */
    @Column(nullable = false, length = 4)
    private String final4;

    @Column(length = 512)
    private String cifrada;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Origen origen;

    @Column(nullable = false)
    private boolean activa = true;

    @Column(nullable = false)
    private Instant creada = Instant.now();

    protected ClaveLlm() {}

    public ClaveLlm(String alias, String huella, String final4, String cifrada, Origen origen) {
        this.alias = alias;
        this.huella = huella;
        this.final4 = final4;
        this.cifrada = cifrada;
        this.origen = origen;
    }

    public Long getId() { return id; }
    public String getAlias() { return alias; }
    public String getHuella() { return huella; }
    public String getFinal4() { return final4; }
    public String getCifrada() { return cifrada; }
    public Origen getOrigen() { return origen; }
    public boolean isActiva() { return activa; }
    public void setActiva(boolean activa) { this.activa = activa; }
    public Instant getCreada() { return creada; }
}
