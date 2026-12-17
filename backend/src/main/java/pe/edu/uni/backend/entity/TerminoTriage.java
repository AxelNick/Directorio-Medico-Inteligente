package pe.edu.uni.backend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;

/** Término de una regla del asistente, editable por el administrador. Un "*" final indica prefijo. */
@Entity
@Table(name = "triage_termino", uniqueConstraints = @UniqueConstraint(columnNames = {"tipo", "normalizado"}))
public class TerminoTriage {

    public enum Tipo {
        /** Tema ajeno al propósito médico: se rechaza sin gastar cuota, salvo que haya señal de salud. */
        PROHIBIDO,
        /** Intento de manipular al asistente: se rechaza siempre. */
        MANIPULACION,
        /** Señal de salud: prevalece sobre un tema prohibido ("fui derivada al cardiólogo"). */
        SALUD,
        /** Señal de urgencia: alerta inmediata, en cualquier modo. */
        EMERGENCIA
    }

    public enum Origen { SISTEMA, ADMIN }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private Tipo tipo;

    @Column(nullable = false, length = 60)
    private String tema;

    @Column(nullable = false, length = 8)
    private String idioma;

    @Column(nullable = false, length = 80)
    private String termino;

    @Column(nullable = false, length = 81)
    private String normalizado;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Origen origen;

    @Column(nullable = false)
    private Instant creado = Instant.now();

    protected TerminoTriage() {}

    public TerminoTriage(Tipo tipo, String tema, String idioma, String termino, String normalizado, Origen origen) {
        this.tipo = tipo;
        this.tema = tema;
        this.idioma = idioma;
        this.termino = termino;
        this.normalizado = normalizado;
        this.origen = origen;
    }

    public Long getId() { return id; }
    public Tipo getTipo() { return tipo; }
    public String getTema() { return tema; }
    public String getIdioma() { return idioma; }
    public String getTermino() { return termino; }
    public String getNormalizado() { return normalizado; }
    public Origen getOrigen() { return origen; }
    public Instant getCreado() { return creado; }
}
