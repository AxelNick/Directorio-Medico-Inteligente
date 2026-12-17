package pe.edu.uni.backend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Ajustes del asistente que el administrador cambia en caliente. Una sola fila (id = 1). */
@Entity
@Table(name = "triage_ajuste")
public class AjusteTriage {
    public static final int UNICO = 1;

    @Id
    private Integer id = UNICO;

    @Column(nullable = false)
    private boolean usarLlm;

    protected AjusteTriage() {}

    public AjusteTriage(boolean usarLlm) {
        this.usarLlm = usarLlm;
    }

    public boolean isUsarLlm() { return usarLlm; }
    public void setUsarLlm(boolean usarLlm) { this.usarLlm = usarLlm; }
}
