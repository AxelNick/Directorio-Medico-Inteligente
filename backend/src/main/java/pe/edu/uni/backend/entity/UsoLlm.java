package pe.edu.uni.backend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.LocalDate;

/**
 * Consultas al LLM por clave y por día. La clave se identifica solo por una huella SHA-256 corta:
 * la base nunca guarda la clave. Persistir el contador evita que un reinicio regale cuota.
 */
@Entity
@Table(name = "triage_uso_llm", uniqueConstraints = @UniqueConstraint(columnNames = {"fecha", "huella"}))
public class UsoLlm {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private LocalDate fecha;

    @Column(nullable = false, length = 16)
    private String huella;

    @Column(nullable = false)
    private int usadas;

    @Column(nullable = false)
    private boolean agotada;

    protected UsoLlm() {}

    public UsoLlm(LocalDate fecha, String huella) {
        this.fecha = fecha;
        this.huella = huella;
    }

    public LocalDate getFecha() { return fecha; }
    public String getHuella() { return huella; }
    public int getUsadas() { return usadas; }
    public boolean isAgotada() { return agotada; }
    public void registrarUso() { usadas++; }
    public void anularUso() { usadas = Math.max(0, usadas - 1); }
    public void marcarAgotada() { agotada = true; }
}
