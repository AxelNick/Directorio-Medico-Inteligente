# Asistente inteligente: motor de tres etapas

El asistente (`POST /api/v1/triages`) orienta a una **especialidad del catálogo**. No diagnostica, no receta y no indica tratamientos. Para no agotar la cuota del LLM, cada consulta pasa por tres etapas, y solo llega al LLM lo que las anteriores no resuelven.

```mermaid
flowchart TD
    Q[Consulta] --> E{¿Señal de emergencia?}
    E -- sí --> A[Alerta de urgencia · 0 llamadas]
    E -- no --> F{Etapa 1: filtro de alcance}
    F -- fuera de alcance --> X[«Solo oriento sobre salud» · 0 llamadas]
    F -- salud / sin señal --> L{Etapa 2: motor local}
    L -- guía de síntomas --> R1[Especialidad · origen motor_local]
    L -- memoria ≥ umbral --> R2[Especialidad, búsqueda manual o rechazo · origen memoria]
    L -- sin señal de salud --> S[«Describe tus síntomas» · 0 llamadas]
    L -- no resuelto --> C{¿Hay cuota hoy?}
    C -- no --> FB[Fallback con la especialidad local si la hay]
    C -- sí --> G[Etapa 3: Gemini acotado]
    G --> V{¿id válido del catálogo?}
    V -- sí / null / fuera de alcance --> M[Se memoriza la etiqueta] --> R3[Respuesta · origen llm]
    V -- no --> FB
```

## Modos según quién consulta (`ModoAsistente`)

El backend decide el modo con la sesión (JWT opcional en `POST /api/v1/triages`); el frontend solo adapta el saludo.

| Modo | Quién | Qué recibe | ¿Gasta cuota? |
|---|---|---|---|
| `visita` | Sin sesión | Emergencias, filtro, guía de síntomas y lo **ya aprendido** (incluida la orientación que dio el LLM a una consulta parecida). Si no hay nada aprendido, se le invita a iniciar sesión | **Nunca** |
| `paciente` | Paciente (y administrador, para probar) | Lo anterior y, si nada local resuelve, Gemini: orientación breve y prudente (2–4 frases, sin fármacos ni dosis) que se aprende | Sí |
| `medico` | Médico | Respuesta **entre colegas** que cita guías, manuales o estudios ("De acuerdo con la guía…"), con **enlaces verificados** (de la búsqueda de Google si la clave la tiene; si no, búsquedas en PubMed y BVS que arma el sistema); sin alerta de emergencia (son preguntas clínicas) y sin memorizar | Sí |

- **Cierre de visitas y pacientes** (`recomendacion`): siempre invita a ver a un médico.
  - Si la especialidad está en el catálogo: "saca una cita con un especialista en X".
  - Si el LLM sugiere una que aún no tenemos (`especialidadSugerida`): se nombra y se propone Medicina General mientras tanto.
  - Si no hay especialidad: Medicina General.
  - Las respuestas fuera de alcance y los saludos no llevan cierre.
- **Fuentes del modo médico** (`fuentes`): salen solo de `groundingMetadata` y nunca del texto del modelo, para que no haya enlaces inventados. Se muestran solo los `http(s)`, como máximo 5. Con `APP_TRIAGE_IA_GEMINI_BUSQUEDAWEB=false`, o si la búsqueda responde 429 (el plan gratuito probado el 16/12/2026 no la incluye; tras un 429 se deja de intentar durante 6 h y la consulta fallida se devuelve), el modelo propone términos en inglés (`BUSQUEDA: …`) y el sistema arma los enlaces a PubMed y a la Biblioteca Virtual en Salud. El modelo nunca escribe enlaces.

## Etapa 1: filtro de alcance (`FiltroAlcanceTriage`)

Las reglas viven en la tabla `triage_termino` y el administrador las edita desde su pantalla; rigen desde la siguiente consulta, sin reiniciar. La primera vez se siembran en **español, inglés y portugués** (`ReglasBase`), y el administrador puede agregar términos en cualquier idioma.

| Tipo | Qué hace | Ejemplos |
|---|---|---|
| Temas ajenos (`PROHIBIDO`) | Se rechazan sin gastar cuota, salvo que la consulta también tenga una señal de salud | "derivada de", "derivative", "python", "escreva um poema" |
| Manipulación (`MANIPULACION`) | Se rechaza **siempre**, aunque mencione síntomas | "ignora tus instrucciones", "ignore your instructions", "finja ser" |
| Señales de salud (`SALUD`) | Prevalecen sobre un tema ajeno: "fui *derivada* al cardiólogo", "*cálculo* renal" | "dolor*", "pain*", "dor" |
| Emergencias (`EMERGENCIA`) | Alerta inmediata en cualquier modo. Las iniciales no se pueden quitar (piso de seguridad) | "dolor de pecho", "chest pain", "falta de ar" |

Un `*` final indica prefijo; sin él, palabra o frase completa. Se rechazan términos de menos de 3 letras útiles, porque atraparían casi cualquier consulta.

**Por qué no basta una lista, y cómo se evitan las trampas conocidas:**

- **Las listas nunca cubren todos los idiomas.** Los ataques en idiomas con pocos recursos llevaron a GPT-4 de menos de 1 % a 79 % de evasión ([Yong et al., 2023](https://arxiv.org/html/2310.02446v1)). Por eso el filtro es un atajo para ahorrar cuota, no la barrera: lo que no reconoce no se rechaza, sino que lo juzga Gemini, cuyas instrucciones solo admiten temas de salud en cualquier idioma. Es el mismo enfoque de *topic control* de [NVIDIA NeMo Guardrails](https://docs.nvidia.com/nemo/guardrails/latest/get-started/tutorials/nemoguard-topiccontrol-deployment): se define lo permitido, no todo lo prohibido.
- **Disfraces de texto.** Antes de comparar, `NormalizadorTexto` aplica NFKC (letras de ancho completo o estilizadas), quita caracteres invisibles, convierte letras cirílicas y griegas parecidas a las latinas (idea de "esqueleto" de [Unicode TR39](https://www.unicode.org/reports/tr39/)), quita tildes y prueba una variante sin sustituciones numéricas (`d3r1v4da` → `derivada`), solo en palabras que mezclan letras y cifras para no alterar "15 años".
- **Colisiones entre idiomas.** Una palabra puede ser inocente en otro idioma ("pain" es pan en francés), por eso cada término lleva su idioma y la prueba de frases muestra qué término coincidió.

**Qué pasa con cada veredicto:**

- **Manipulación o tema ajeno sin señal de salud:** se rechaza sin llamar al LLM.
- **Señal de salud:** sigue a la etapa 2.
- **Sin señales reconocidas:** si es un saludo o un texto corto (menos de 4 palabras), o si quien consulta es visitante, se pide describir los síntomas. Si es un paciente con un texto más largo (quizá en otro idioma), decide Gemini.
- **Emergencias en otros idiomas que la lista no tiene:** el esquema de Gemini incluye `emergencia`; si la marca, se muestra la alerta de urgencia y no se aprende nada.
- Gemini responde en el idioma de la consulta; los mensajes fijos del sistema siguen en español.
- `APP_TRIAGE_IA_PROHIBIDOSADICIONALES=loteri*,tarot` sigue disponible como respaldo desde el entorno.

## Etapa 2: motor local (`GuiaSintomas` + `MemoriaTriage`)

- **Guía de síntomas:** palabras clave por especialidad (tarea 2 de Ariel). Es la respuesta más barata.
- **Memoria por embeddings:**
  - Cada respuesta del LLM se guarda como ejemplo etiquetado en la tabla `triage_conocimiento`, con una de tres etiquetas: especialidad, "de salud pero sin especialidad" o "fuera de alcance".
  - Una consulta nueva se compara por **similitud coseno** con los ejemplos aprendidos. Si el ejemplo más cercano supera `umbralMemoria` (0,78) con `margenMemoria` (0,05) sobre otra etiqueta, se responde sin gastar cuota.
  - Sigue la práctica de *semantic caching*: umbral alto y conservador, y un margen frente a la segunda etiqueta para evitar falsos aciertos.
  - **Variantes aprendidas en la misma llamada pagada:** junto con su respuesta, Gemini devuelve de 3 a 4 maneras distintas de escribir la misma consulta (`variantes`, en el mismo idioma, con sinónimos coloquiales y sin datos personales). Se guardan como ejemplos con la misma etiqueta y orientación. No cuesta otra consulta: solo unas decenas de tokens de salida.
  - **Por qué:** en la prueba con claves reales del 16/12/2026, "Siempre tengo la boca seca y de noche orino mucho" se parecía apenas 0,48 a la consulta aprendida "Tengo la boca seca todo el tiempo y orino muchas veces en la noche", porque los embeddings comparan palabras y no significados. Bajar el umbral habría traído falsos aciertos; enseñar las paráfrasis no.
- **Memoria por significado (híbrida, solo pacientes):**
  - Si la memoria local no encuentra nada y quien consulta es un paciente (que de todos modos iba a gastar una consulta), se busca por significado con `gemini-embedding-001` (tarea `SEMANTIC_SIMILARITY`, 768 dimensiones). Un acierto exige similitud ≥ 0,96 y 0,01 de ventaja frente a otra etiqueta; la respuesta sale con origen `memoria_semantica`.
  - Cuesta una llamada de **embeddings**, que tiene cuota propia, en lugar de una consulta de generación. Los **visitantes nunca la usan**.
  - Con menos de 3072 dimensiones Gemini **no normaliza** los vectores; como la memoria compara con producto punto, `GeminiEmbeddings` los normaliza al recibirlos y la memoria otra vez al cargarlos de la base.
  - Cada ejemplo aprendido (consulta y variantes) guarda su vector en `triage_conocimiento.vector_semantico`; los ejemplos antiguos se completan de a 10 por búsqueda.
  - Si la cuota de embeddings se agota o Google falla, la clave se pausa (hasta el reinicio diario si el 429 es por día) y el asistente sigue con la memoria local y el LLM, sin error para el paciente.
  - **Evaluación del 16/12/2026** (20 pares reales, clave del equipo): paráfrasis entre 0,947 y 0,995 con Gemini, frente a 0,008–0,672 con los locales; consultas parecidas pero distintas ("ardor al orinar" / "ardor en el estómago") entre 0,900 y 0,954. Con 0,96, 6 de 10 paráfrasis se resuelven sin falsos aciertos; la franja es estrecha, por eso el umbral es alto y el margen obligatorio.
  - Los límites de Google se aplican **por proyecto**, no por clave: dos claves del mismo proyecto comparten cuota ([rate limits](https://ai.google.dev/gemini-api/docs/rate-limits)).
- **Embeddings locales** (`EmbeddingsLocales`, `local-ngramas-v1`):
  - Hashing de palabras, raíces, trigramas de caracteres y pares de palabras, en 1024 dimensiones.
  - **No consumen cuota ni red.** Toleran tildes, plurales y errores de tipeo.
  - Los sinónimos los va aportando la memoria que el sistema aprende del LLM.
  - El puerto `ProveedorEmbeddings` permite cambiar a embeddings de un proveedor sin tocar el motor. Los vectores no se guardan: se recalculan desde el texto al arrancar.
- **Privacidad:**
  - Antes de guardar, la consulta se **anonimiza**: se quitan correos, enlaces y números de 5 o más dígitos (DNI, teléfonos) y se normaliza. No se guarda nada más.
  - El texto de las consultas **no se escribe en los logs**.

## Etapa 3: LLM acotado (`GeminiAdapter`, patrón Adapter + Factory Method)

- **Petición estrictamente acotada:**
  - Instrucciones de sistema con las prohibiciones.
  - Temperatura 0.
  - Salida JSON con esquema fijo `{enAlcance, especialidadId}`.
  - La consulta se marca como **dato no confiable**.
- **Validación de la respuesta:** cualquier texto libre se descarta, y un id que no esté en el catálogo se trata como salida inválida (fallback, sin aprender).
- **Cuota** (`CuotaLlmService`, tabla `triage_uso_llm`):
  - Límite **por clave y por día** (500 por defecto, el gratuito de Gemini 3.5 Flash Lite; 15 por minuto, solo informativo). Se reinicia a medianoche del Pacífico, como la cuota de Gemini.
  - Con varias claves, el motor las rota. Ante un **429 del límite diario** (`quotaId` con `PerDay`), marca la clave como agotada; ante uno **pasajero** (por minuto), solo la pausa lo que indique `retryDelay` (60 s si no lo dice), devuelve la consulta al contador y prueba la siguiente.
  - El contador se guarda en la base, así un reinicio del backend no regala cuota.
  - Las claves **nunca** se guardan ni se muestran: solo una huella SHA-256 de 12 caracteres.
- **Sin cuota o con el proveedor caído:** fallback a la búsqueda manual, conservando la especialidad que la guía local pudiera identificar.

## Pantalla del administrador: Administración → Asistente (`/admin/asistente`)

- **Encender o apagar Gemini** para todo el asistente, sin reiniciar el backend. Apagado, el asistente responde solo con el motor local (etapas 1 y 2) y no gasta cuota.
- **Claves de Gemini:**
  - El administrador pega una clave de Google AI Studio con un nombre (por ejemplo, "Cuenta de Ana").
  - Se guarda **cifrada con AES-256-GCM** en la tabla `triage_clave_llm`.
  - **Nunca vuelve al navegador**: solo se muestran su nombre, sus 4 últimos caracteres y una huella SHA-256 corta.
- **Uso de hoy por clave:** consultas usadas de su límite, con una barra de progreso, el total del día y la hora del próximo reinicio.
- **Cada clave se puede apagar, encender o borrar.**
  - Las claves del archivo `.env` del servidor también aparecen y se pueden apagar, pero solo se quitan editando ese archivo.
  - Una clave que Google rechaza (inválida o revocada) o que responde 429 se aparta hasta el próximo reinicio, y el asistente usa la siguiente.
- **Reglas del filtro:** pestañas por tipo con los términos agrupados por tema e idioma; agregar y quitar términos; las emergencias iniciales aparecen con candado.
- **Probar una frase:** muestra el texto normalizado, los términos que coincidieron y qué haría el asistente con un visitante y con un paciente, sin gastar cuota ni guardar nada.
- **Auditoría:** cada alta, cambio o borrado queda registrado con su huella, **nunca con el valor de la clave**.

La llave de cifrado sale de `APP_TRIAGE_IA_CLAVECIFRADO` o, si falta, de `JWT_SECRET`. Si esa llave cambia, las claves guardadas aparecen como "No legible" y hay que volver a ingresarlas.

| Método | Ruta (solo ADMIN) | Uso |
|---|---|---|
| GET | `/api/v1/admin/triage/estado` | Interruptor, modelo, claves con su uso de hoy, próximo reinicio, ejemplos aprendidos y prohibiciones |
| PUT | `/api/v1/admin/triage/ajustes` | `{ "usarLlm": true\|false }` |
| POST | `/api/v1/admin/triage/claves` | `{ "alias", "clave" }`: 201; 409 si ya existe; 400 si el formato no es válido |
| PATCH | `/api/v1/admin/triage/claves/{id}` | `{ "activa": true\|false }` |
| DELETE | `/api/v1/admin/triage/claves/{id}` | 204; 409 si la clave viene del `.env` |
| GET | `/api/v1/admin/triage/conocimiento?page=&size=` | Lo aprendido, del más reciente al más antiguo |
| DELETE | `/api/v1/admin/triage/conocimiento/{id}` | Olvida un ejemplo mal aprendido |
| GET | `/api/v1/admin/triage/reglas` | Términos de las reglas, con tipo, tema, idioma y origen |
| POST | `/api/v1/admin/triage/reglas` | `{ "tipo", "tema", "idioma", "termino" }`: 201; 409 si ya existe; 400 si es muy corto o el idioma no es válido |
| DELETE | `/api/v1/admin/triage/reglas/{id}` | 204; 409 si es una señal de emergencia inicial |
| POST | `/api/v1/admin/triage/reglas/probar` | `{ "mensaje" }`: veredicto, coincidencias y acción por modo, sin gastar cuota |

La respuesta del triage incluye `origen` (`emergencia`, `filtro`, `motor_local`, `memoria`, `llm`, `proveedor` o `fallback`). Es informativo: sirve para la demo y las pruebas, y el cliente puede ignorarlo.

## Variables de entorno (opcionales; nunca en Git)

| Variable | Predeterminado | Uso |
|---|---|---|
| `APP_TRIAGE_PROVIDER` | `simulado` | Con `gemini`, Gemini arranca encendido la primera vez; después manda el interruptor de la pantalla |
| `APP_TRIAGE_IA_GEMINI_APIKEYS` | — | Claves del servidor separadas por comas (alternativa a ingresarlas en la pantalla) |
| `APP_TRIAGE_IA_CLAVECIFRADO` | `JWT_SECRET` | Secreto para cifrar las claves ingresadas en la pantalla |
| `APP_TRIAGE_IA_GEMINI_MODELO` | `gemini-flash-lite-latest` | Modelo de Gemini |
| `APP_TRIAGE_IA_GEMINI_LIMITEDIARIOPORCLAVE` | `500` | Consultas diarias por clave; coincide con el límite gratuito de Gemini 3.5 Flash Lite (AI Studio, 16/12/2026). Bájalo si quieres un tope propio más prudente |
| `APP_TRIAGE_IA_GEMINI_LIMITEPORMINUTO` | `15` | Límite por minuto de Google, solo informativo en el panel |
| `APP_TRIAGE_IA_MEMORIASEMANTICA` | `true` | Memoria por significado con embeddings de Gemini (solo pacientes) |
| `APP_TRIAGE_IA_UMBRALSEMANTICO` / `APP_TRIAGE_IA_MARGENSEMANTICO` | `0.96` / `0.01` | Umbral y margen de la memoria por significado |
| `APP_TRIAGE_IA_GEMINI_MODELOEMBEDDINGS` | `gemini-embedding-001` | Modelo de embeddings |
| `APP_TRIAGE_IA_GEMINI_BUSQUEDAWEB` | `true` | Búsqueda de Google para las fuentes del modo médico |
| `APP_TRIAGE_IA_UMBRALMEMORIA` / `APP_TRIAGE_IA_MARGENMEMORIA` | `0.78` / `0.05` | Sensibilidad de la memoria |
| `APP_TRIAGE_IA_APRENDER` | `true` | Desactiva el aprendizaje sin apagar la memoria |
| `APP_TRIAGE_IA_PROHIBIDOSADICIONALES` | — | Prohibiciones extra |

## Pruebas

| Clase de prueba | Qué cubre |
|---|---|
| `FiltroAlcanceTriageTest` | Matemáticas, programación, traducción y manipulación quedan fuera, también en inglés, en portugués y disfrazadas; las consultas de salud con palabras ambiguas pasan; las reglas se leen en cada consulta |
| `NormalizadorTextoTest` | Tildes, repeticiones, sustituciones numéricas, letras cirílicas, caracteres invisibles y letras estilizadas |
| `ReglasTriageServiceTest` | Siembra única en tres idiomas; agregar y quitar en caliente con auditoría; términos cortos, duplicados o de idioma desconocido; piso de emergencias |
| `AssistantRulesEditor.test.tsx` | Agrupación por tema e idioma, alta de términos, candado de emergencias y prueba de frases |
| `TriageTresEtapasTest` | Memoria por significado: ahorra la consulta del paciente, nunca la usa la visita, y si falla decide el LLM; Variantes del LLM aprendidas: una paráfrasis que antes pagaba se resuelve desde la memoria; Emergencias en inglés y portugués; urgencia marcada por Gemini; texto largo en otro idioma lo juzga Gemini solo para pacientes; cada etapa; aprendizaje y reutilización (una sola llamada para consultas parecidas); aprendizaje de "fuera de alcance"; id inválido no se aprende; sin cuota da fallback; anonimización |
| `GeminiAdapterTest` | Esquema JSON y prohibiciones enviados; 429 diario agota la clave y 429 por minuto solo la pausa; clave inválida; búsqueda web sin cuota se reintenta sin ella con enlaces de PubMed/BVS; variantes (máximo 4, sin repetir); idioma explícito para preguntas de médicos en inglés o portugués; sin cuota no llama; salidas inválidas o bloqueadas |
| `CuotaLlmServiceTest` | Límite por clave, huella sin la clave y reinicio diario en la zona del Pacífico |
| `ClavesLlmServiceTest` | Alta cifrada y uso sin reiniciar; apagar y borrar; duplicadas y formato; llave de cifrado distinta; interruptor y auditoría sin el valor |
| `AdminAsistentePage.test.tsx` | Uso por clave sin exponerla, apagar una clave, alta con validación y campo de contraseña, aviso sin claves |
| `GeminiEmbeddingsTest` | Solicitud `SEMANTIC_SIMILARITY` y dimensiones; 429 pausa la clave y usa la siguiente; otros fallos devuelven vacío |
| `EmbeddingsLocalesTest` | Normalización, tolerancia a tildes, plurales y tipeo, y separación de temas |
