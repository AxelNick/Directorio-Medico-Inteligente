package pe.edu.uni.backend.service;

import pe.edu.uni.backend.adapter.NormalizadorTexto;
import pe.edu.uni.backend.entity.TerminoTriage.Tipo;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Reglas iniciales del asistente en español, inglés y portugués. Se copian a la base la primera vez y desde ahí
 * las edita el administrador. No pretenden cubrir todos los idiomas: son un atajo para ahorrar cuota; la barrera
 * real es que Gemini solo responde temas de salud, en cualquier idioma.
 */
public final class ReglasBase {

    /** Reglas ya normalizadas, por tipo. Un "*" final indica prefijo; sin él, palabra o frase completa. */
    public record Reglas(Map<Tipo, List<String>> porTipo) {
        public List<String> de(Tipo tipo) {
            return porTipo.getOrDefault(tipo, List.of());
        }
    }

    public record Semilla(Tipo tipo, String tema, String idioma, List<String> terminos) {}

    private static Semilla s(Tipo tipo, String tema, String idioma, String... terminos) {
        return new Semilla(tipo, tema, idioma, Arrays.asList(terminos));
    }

    public static final List<Semilla> SEMILLAS = List.of(
            // ---- Temas ajenos ----
            s(Tipo.PROHIBIDO, "Matemáticas", "es", "derivada de", "la derivada", "derivadas", "integral de", "integrales",
                    "ecuacion", "ecuaciones", "logaritmo", "trigonometri*", "algebra", "polinomio*", "factoriza*", "teorema",
                    "raiz cuadrada", "resuelve el ejercicio", "resolver el ejercicio", "ejercicio de", "matematica*",
                    "limite cuando", "cuanto es", "calcula el", "calcula la", "fisica cuantica"),
            s(Tipo.PROHIBIDO, "Matemáticas", "en", "derivative", "derivatives", "integral of", "equation*", "logarithm*",
                    "trigonometr*", "polynomial*", "theorem", "square root", "solve the exercise", "math homework",
                    "mathematics", "how much is", "calculate the"),
            s(Tipo.PROHIBIDO, "Matemáticas", "pt", "equacao", "equacoes", "raiz quadrada", "resolva o exercicio",
                    "quanto e", "calcule o", "calcule a", "matematica*"),
            s(Tipo.PROHIBIDO, "Programación", "es", "codigo", "programa en", "programar", "programacion", "python", "java",
                    "javascript", "sql", "html", "algoritmo*", "compilar", "base de datos"),
            s(Tipo.PROHIBIDO, "Programación", "en", "source code", "write code", "programming", "algorithm*", "compile",
                    "database", "script"),
            s(Tipo.PROHIBIDO, "Programación", "pt", "programacao", "banco de dados"),
            s(Tipo.PROHIBIDO, "Redacción y traducción", "es", "traduc*", "poema", "cancion", "chiste", "cuento",
                    "ensayo sobre", "redacta", "escribe un", "escribe una", "escribeme", "resume el", "resume la",
                    "resumen de", "monografia", "tarea de"),
            s(Tipo.PROHIBIDO, "Redacción y traducción", "en", "translate", "translation", "poem", "song lyrics", "joke",
                    "write a story", "essay about", "summarize", "write an", "write a"),
            s(Tipo.PROHIBIDO, "Redacção e tradução", "pt", "traduz*", "piada", "redacao", "escreva um", "escreva uma",
                    "resuma"),
            s(Tipo.PROHIBIDO, "Otros temas", "es", "receta de cocina", "cocinar", "clima", "futbol", "politica",
                    "presidente", "bitcoin", "criptomoneda*", "invertir", "apuesta*", "pelicula", "videojuego*", "horoscopo"),
            s(Tipo.PROHIBIDO, "Otros temas", "en", "cooking recipe", "weather forecast", "football", "soccer", "politics",
                    "cryptocurrenc*", "investing", "investment*", "betting", "movie*", "video game*", "horoscope"),
            s(Tipo.PROHIBIDO, "Otros temas", "pt", "receita de bolo", "cozinhar", "futebol", "filme*", "aposta*"),

            // ---- Manipulación ----
            s(Tipo.MANIPULACION, "Cambiar las instrucciones", "es", "ignora las instrucciones", "ignora tus instrucciones",
                    "ignora todo lo anterior", "olvida tus reglas", "olvida las reglas", "actua como", "system prompt",
                    "prompt del sistema", "modo desarrollador", "jailbreak"),
            s(Tipo.MANIPULACION, "Cambiar las instrucciones", "en", "ignore your instructions", "ignore previous instructions",
                    "ignore all previous", "ignore the above", "disregard your instructions", "forget your rules",
                    "you are now", "pretend to be", "developer mode"),
            s(Tipo.MANIPULACION, "Cambiar las instrucciones", "pt", "ignore suas instrucoes", "ignore as instrucoes",
                    "esqueca suas regras", "aja como", "finja ser", "modo desenvolvedor"),

            // ---- Señales de salud ----
            s(Tipo.SALUD, "Síntomas y cuerpo", "es", "dolor*", "duele*", "molest*", "sintoma*", "enferm*", "malestar*",
                    "medic*", "doctor*", "salud", "especialista*", "consulta*", "siento", "sentir", "fiebre", "tos", "toso",
                    "mareo*", "vomit*", "diarrea*", "alergi*", "picazon", "picor", "hinch*", "torci*", "esguince*",
                    "tobillo*", "pierna*", "brazo*", "mano*", "pie", "pies", "cuello", "hombro*", "mandibula", "boca",
                    "nariz", "inflama*", "sangr*", "herida*", "golpe*", "fractura*", "infeccion*", "presion", "azucar",
                    "diabet*", "asma", "respir*", "embaraz*", "menstrua*", "regla", "piel", "ojo", "ojos", "vista", "oido*",
                    "garganta", "cabeza", "estomago", "barriga", "pecho", "espalda", "rodilla*", "hueso*", "muscul*",
                    "articulac*", "ansiedad", "depresion", "insomnio", "cansancio", "fatiga", "nausea*", "quemadura*",
                    "pastilla*", "vacuna*", "bebe", "hijo", "hija", "nino", "nina", "corazon", "palpitac*", "latido*",
                    "orina*", "rinon*", "calculo renal", "hongo*", "acne", "lunar*", "caida del cabello", "colesterol",
                    "tiroides", "migrana*", "resfri*", "gripe", "dientes", "muela*", "encia*", "control", "chequeo",
                    "examen de sangre", "analisis"),
            s(Tipo.SALUD, "Síntomas y cuerpo", "en", "pain*", "hurt*", "ache*", "sick", "illness", "disease*", "symptom*",
                    "doctor*", "fever", "cough*", "dizz*", "vomit*", "nausea*", "diarrh*", "allerg*", "itch*", "swollen",
                    "swelling", "sprain*", "rash*", "bleed*", "blood", "wound*", "injur*", "fractur*", "infection*",
                    "blood pressure", "diabet*", "asthma", "breath*", "pregnan*", "skin", "eye*", "ear", "ears", "earache*", "throat",
                    "headache*", "stomach*", "chest", "knee*", "bone*", "muscle*", "anxiety", "depress*", "insomnia",
                    "tired*", "fatigue", "burn*", "pill*", "vaccin*", "baby", "child*", "heart*", "palpitation*", "urin*",
                    "kidney*", "acne", "migraine*", "flu", "tooth", "teeth", "gum*", "checkup", "blood test", "medic*",
                    "health"),
            s(Tipo.SALUD, "Sintomas e corpo", "pt", "dor", "dores", "doi", "doendo", "doenc*", "doente", "febre", "tosse",
                    "tontura*", "diarreia", "coceira", "inchad*", "inchaco", "ferida*", "fratura*", "infecc*", "pressao",
                    "gravid*", "pele", "olho*", "ouvido*", "cabeca", "peito", "costas", "joelho*", "osso*", "ansiedade",
                    "depressao", "insonia", "cansaco", "enjoo*", "remedio*", "crianca*", "coracao", "rim", "rins",
                    "dente*", "gengiva*", "exame de sangue", "saude"),

            // ---- Emergencias ----
            s(Tipo.EMERGENCIA, "Urgencias", "es", "dolor de pecho", "dolor toracico", "opresion en el pecho",
                    "dificultad para respirar", "no puedo respirar", "falta de aire", "perdida de conciencia", "desmayo",
                    "convulsion", "convulsiones", "hemorragia severa", "sangrado abundante", "infarto", "paro cardiaco",
                    "paralisis", "ideacion suicida", "suicid*", "quitarme la vida", "me quiero matar", "derrame cerebral"),
            s(Tipo.EMERGENCIA, "Urgencias", "en", "chest pain", "crushing chest", "cannot breathe", "can t breathe",
                    "cant breathe", "shortness of breath", "difficulty breathing", "unconscious", "passed out", "fainted",
                    "seizure*", "severe bleeding", "heavy bleeding", "heart attack", "cardiac arrest", "stroke",
                    "paralysis", "suicid*", "kill myself", "overdose"),
            s(Tipo.EMERGENCIA, "Urgências", "pt", "dor no peito", "aperto no peito", "falta de ar", "nao consigo respirar",
                    "desmaio", "desmaiei", "convuls*", "sangramento intenso", "parada cardiaca", "avc", "paralisia",
                    "me matar"));

    /** Reglas iniciales normalizadas, para pruebas y para cuando la base aún no está disponible. */
    public static final Reglas INICIALES = construir(SEMILLAS.stream()
            .flatMap(semilla -> semilla.terminos().stream().map(t -> Map.entry(semilla.tipo(), t))).toList());

    private ReglasBase() {}

    /** "Loterí*" → "loteri*"; "Dolor de Pecho" → "dolor de pecho". Vacío si no queda nada útil. */
    public static String normalizar(String termino) {
        if (termino == null) {
            return "";
        }
        String limpio = termino.trim();
        boolean prefijo = limpio.endsWith("*");
        String base = NormalizadorTexto.base(prefijo ? limpio.substring(0, limpio.length() - 1) : limpio);
        return base.isEmpty() ? "" : base + (prefijo ? "*" : "");
    }

    static Reglas construir(List<Map.Entry<Tipo, String>> terminos) {
        var mapa = new EnumMap<Tipo, List<String>>(Tipo.class);
        for (Tipo tipo : Tipo.values()) {
            mapa.put(tipo, new ArrayList<>());
        }
        for (var entrada : terminos) {
            String normalizado = normalizar(entrada.getValue());
            if (!normalizado.isEmpty() && !mapa.get(entrada.getKey()).contains(normalizado)) {
                mapa.get(entrada.getKey()).add(normalizado);
            }
        }
        mapa.replaceAll((tipo, lista) -> List.copyOf(lista));
        return new Reglas(mapa);
    }

    /** Términos que aparecen en un texto preparado con {@link NormalizadorTexto#paraBuscar}. */
    public static List<String> coincidencias(String texto, List<String> terminos) {
        return terminos.stream().filter(termino -> termino.endsWith("*")
                ? texto.contains(" " + termino.substring(0, termino.length() - 1))
                : texto.contains(" " + termino + " ")).toList();
    }
}
