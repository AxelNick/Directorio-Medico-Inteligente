package pe.edu.uni.backend.entity;

/** Alcance de una consulta memorizada por el asistente. */
public enum AlcanceTriage {
    /** Consulta de salud: orienta a la especialidad indicada o, si es null, a la búsqueda manual. */
    MEDICO,
    /** Consulta ajena al propósito médico (matemáticas, programación, etc.): se rechaza sin llamar al LLM. */
    FUERA_DE_ALCANCE
}
