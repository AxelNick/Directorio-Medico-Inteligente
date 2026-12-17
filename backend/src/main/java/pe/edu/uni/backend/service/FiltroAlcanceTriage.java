package pe.edu.uni.backend.service;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import pe.edu.uni.backend.adapter.GuiaSintomas;
import pe.edu.uni.backend.adapter.NormalizadorTexto;
import pe.edu.uni.backend.config.TriageIaProperties;
import pe.edu.uni.backend.dto.EspecialidadRefResponse;
import pe.edu.uni.backend.entity.TerminoTriage.Tipo;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Primera etapa del asistente: decide si una consulta pertenece a su propósito (orientar hacia una especialidad
 * médica) antes de gastar cuota del LLM. Es solo un atajo barato: las listas nunca cubren todos los idiomas, por eso
 * lo que el filtro no reconoce no se rechaza, sino que lo juzga Gemini (solo para pacientes con sesión).
 * <ul>
 *   <li>Manipulación: se rechaza siempre.</li>
 *   <li>Una señal de salud prevalece sobre un tema prohibido ("fui derivada al cardiólogo", "cálculo renal").</li>
 *   <li>El texto se normaliza contra disfraces (d3r1v4da, letras cirílicas, caracteres invisibles).</li>
 * </ul>
 * Las reglas son editables por el administrador ({@link ReglasTriageService}).
 */
@Service
public class FiltroAlcanceTriage {

    public enum Veredicto {
        /** Hay señales de salud: puede resolverse localmente o, si hace falta, con el LLM. */
        SALUD,
        /** Tema ajeno al propósito médico o intento de manipulación: se rechaza sin llamar al LLM. */
        FUERA_DE_ALCANCE,
        /** Sin señales reconocibles (un saludo u otro idioma): según el modo, se piden síntomas o decide el LLM. */
        SIN_SENAL
    }

    /** Resultado detallado, para la prueba de frases del administrador. */
    public record Diagnostico(Veredicto veredicto, String normalizado, List<String> manipulacion, List<String> salud,
            List<String> prohibidos, boolean expresionMatematica) {}

    private static final Pattern EXPRESION_MATEMATICA = Pattern.compile(
            "\\d\\s*[+*/^=]\\s*\\d|[a-z]\\s*\\^\\s*\\d|\\b(sin|cos|tan|log|ln)\\s*\\(|\\bdx\\b|∫");

    private final Supplier<ReglasBase.Reglas> reglas;
    private final List<String> adicionales;

    public FiltroAlcanceTriage() {
        this(new TriageIaProperties());
    }

    public FiltroAlcanceTriage(TriageIaProperties propiedades) {
        this(propiedades, () -> ReglasBase.INICIALES);
    }

    @Autowired
    public FiltroAlcanceTriage(TriageIaProperties propiedades, ReglasTriageService servicio) {
        this(propiedades, servicio::reglas);
    }

    FiltroAlcanceTriage(TriageIaProperties propiedades, Supplier<ReglasBase.Reglas> reglas) {
        this.reglas = reglas;
        var lista = new ArrayList<String>();
        for (String termino : propiedades.getProhibidosAdicionales()) {
            String normalizado = ReglasBase.normalizar(termino);
            if (!normalizado.isBlank()) {
                lista.add(normalizado);
            }
        }
        this.adicionales = List.copyOf(lista);
    }

    public Veredicto evaluar(String mensaje, List<EspecialidadRefResponse> catalogo) {
        return diagnosticar(mensaje, catalogo).veredicto();
    }

    public Diagnostico diagnosticar(String mensaje, List<EspecialidadRefResponse> catalogo) {
        if (mensaje == null || mensaje.isBlank()) {
            return new Diagnostico(Veredicto.SIN_SENAL, "", List.of(), List.of(), List.of(), false);
        }
        var actuales = reglas.get();
        String texto = NormalizadorTexto.paraBuscar(mensaje);
        var manipulacion = ReglasBase.coincidencias(texto, actuales.de(Tipo.MANIPULACION));
        var salud = new ArrayList<>(ReglasBase.coincidencias(texto, actuales.de(Tipo.SALUD)));
        catalogo.stream().map(ref -> GuiaSintomas.normalizar(ref.nombre()))
                .filter(nombre -> texto.contains(" " + nombre + " ")).forEach(salud::add);
        if (salud.isEmpty() && GuiaSintomas.sugerir(mensaje, catalogo).isPresent()) {
            salud.add("(guía de síntomas)");
        }
        var prohibidos = ReglasBase.coincidencias(texto,
                Stream.concat(actuales.de(Tipo.PROHIBIDO).stream(), adicionales.stream()).toList());
        boolean matematica = EXPRESION_MATEMATICA.matcher(mensaje.toLowerCase()).find();

        Veredicto veredicto;
        if (!manipulacion.isEmpty()) {
            veredicto = Veredicto.FUERA_DE_ALCANCE;
        } else if (!salud.isEmpty()) {
            veredicto = Veredicto.SALUD;
        } else if (!prohibidos.isEmpty() || matematica) {
            veredicto = Veredicto.FUERA_DE_ALCANCE;
        } else {
            veredicto = Veredicto.SIN_SENAL;
        }
        return new Diagnostico(veredicto, texto.trim(), manipulacion, List.copyOf(salud), prohibidos, matematica);
    }

    /** Temas que nunca llegan al LLM (prohibidos y manipulación), para el resumen del administrador. */
    public List<String> prohibiciones() {
        var actuales = reglas.get();
        return Stream.of(actuales.de(Tipo.PROHIBIDO), adicionales, actuales.de(Tipo.MANIPULACION))
                .flatMap(List::stream).distinct().toList();
    }
}
