# Calidad del backend: cobertura JaCoCo y análisis Sonar

Responsable: Ariel. Este documento reúne la configuración, cómo reproducir los reportes y los resultados. El análisis definitivo se repite sobre el commit de `main` que se entregue.

## 1. Cobertura JaCoCo

### Cómo generarla

```
cd backend
./mvnw -B clean verify
```

La fase `verify` ejecuta las pruebas, genera el reporte y comprueba el umbral configurado en `backend/pom.xml`: cobertura de líneas del proyecto **superior al 50 %** (`minimum` 0.500001). Si no se alcanza, el build falla.

| Reporte | Ruta |
|---|---|
| HTML | `backend/target/site/jacoco/index.html` |
| XML (lo importa Sonar) | `backend/target/site/jacoco/jacoco.xml` |
| CSV | `backend/target/site/jacoco/jacoco.csv` |

`target/` no se versiona. En GitHub, el workflow `Calidad del backend (JaCoCo y Sonar)` publica el reporte HTML/XML como artefacto `jacoco-backend` en cada ejecución.

### Línea base (`main`, commit `63deab4`, 15/12/2026)

51 pruebas, 0 fallos. Umbral cumplido.

| Paquete | Líneas cubiertas | Líneas totales | Cobertura |
|---|---:|---:|---:|
| `adapter` | 36 | 41 | 87,8 % |
| `aspect` | 31 | 90 | 34,4 % |
| `config` | 45 | 52 | 86,5 % |
| `controller` | 48 | 99 | 48,5 % |
| `dto` | 88 | 93 | 94,6 % |
| `entity` | 112 | 117 | 95,7 % |
| `event` | 2 | 2 | 100,0 % |
| `exception` | 14 | 28 | 50,0 % |
| `factory` | 8 | 17 | 47,1 % |
| `repository` | 5 | 38 | 13,2 % |
| `security` | 73 | 85 | 85,9 % |
| `service` | 363 | 536 | 67,7 % |
| (raíz) | 1 | 3 | 33,3 % |
| **Total** | **826** | **1201** | **68,8 %** |

Ramas cubiertas: 143 de 425 (33,6 %).

### Evolución con las tareas 1 a 4

Medido localmente con `./mvnw -B clean verify` sobre cada rama del bloque de Ariel:

| Estado | Pruebas | Cobertura de líneas |
|---|---:|---:|
| `main` (línea base) | 51 | 68,83 % |
| + tareas 1 y 2 (PR #26) | 62 | 70,00 % |
| + tarea 3 (PR #27) | 68 | 70,95 % |
| + tarea 4 (PR #28) | 92 | 74,13 % |

### Resultado final

Medido en GitHub Actions sobre `main`, commit `359cb23` (17/12/2026), con todo integrado, incluido el asistente con Gemini (PR #40). Ejecución [50216960666](https://github.com/AxelNick/Directorio-Medico-Inteligente/actions/runs/50216960666), artefacto `jacoco-backend`.

204 pruebas, 0 fallos, 0 errores. Umbral cumplido.

| Paquete | Líneas cubiertas | Líneas totales | Cobertura |
|---|---:|---:|---:|
| `adapter` | 425 | 478 | 88,9 % |
| `aspect` | 82 | 112 | 73,2 % |
| `config` | 112 | 138 | 81,2 % |
| `controller` | 72 | 162 | 44,4 % |
| `dto` | 106 | 109 | 97,2 % |
| `entity` | 183 | 215 | 85,1 % |
| `event` | 2 | 2 | 100,0 % |
| `exception` | 26 | 30 | 86,7 % |
| `factory` | 19 | 29 | 65,5 % |
| `repository` | 12 | 38 | 31,6 % |
| `security` | 73 | 85 | 85,9 % |
| `service` | 1011 | 1189 | 85,0 % |
| (raíz) | 1 | 3 | 33,3 % |
| **Total** | **2124** | **2590** | **82,0 %** |

Ramas cubiertas: 711 de 1099 (64,7 %).

Si `main` cambia antes de la entrega, repetir sobre el commit definitivo.

## 2. Análisis Sonar

Se usa SonarQube Cloud (`https://sonarcloud.io`), gratuito para repositorios públicos, con el SonarScanner para Maven. El alcance es el backend (`backend/src/main/java`); la cobertura se importa del XML de JaCoCo mediante `sonar.coverage.jacoco.xmlReportPaths`.

### Configuración en el repositorio

- `backend/pom.xml`: propiedades `sonar.*` y versión fija de `sonar-maven-plugin`. La organización y la clave del proyecto se leen de las variables de entorno `SONAR_ORGANIZATION` y `SONAR_PROJECT_KEY`.
- `.github/workflows/sonar.yml`: ejecuta `verify` y publica el reporte de JaCoCo. El análisis desde CI requiere el secreto `SONAR_TOKEN` y la variable `SONAR_CI_ANALYSIS_ENABLED=true`; así se evita intentar un análisis desde CI mientras SonarCloud tiene **Automatic Analysis** habilitado.
- El token **nunca** se escribe en el repositorio: solo vive como secreto de GitHub o como variable de entorno local.

### Puesta en marcha (una sola vez)

1. Entrar a SonarQube Cloud con la cuenta de GitHub y crear o elegir una organización.
2. Crear el proyecto para este repositorio y anotar la clave de la organización y la clave del proyecto.
3. En el proyecto, *Administration → Analysis Method*: desactivar **Automatic Analysis**. Es incompatible con el análisis desde CI y, además, no importa la cobertura.
4. En *My Account → Security*, generar un token.
5. En GitHub, *Settings → Secrets and variables → Actions* del repositorio:
   - secreto `SONAR_TOKEN`;
   - variables `SONAR_ORGANIZATION` y `SONAR_PROJECT_KEY`;
   - variable `SONAR_CI_ANALYSIS_ENABLED` con valor `true` (solo después de desactivar **Automatic Analysis**).

Si **Automatic Analysis** permanece habilitado, deja `SONAR_CI_ANALYSIS_ENABLED` sin configurar: el job seguirá validando y publicando JaCoCo, y SonarCloud continuará con su análisis automático.

Los pasos 2 y 5 requieren permisos de administración sobre el repositorio.

### Ejecución local

PowerShell, desde `backend/`:

```powershell
$env:SONAR_TOKEN = "<token>"
$env:SONAR_ORGANIZATION = "<organización>"
$env:SONAR_PROJECT_KEY = "<clave-del-proyecto>"
./mvnw.cmd -B clean verify org.sonarsource.scanner.maven:sonar-maven-plugin:sonar
```

`verify` debe ir antes de `sonar` en el mismo comando para que exista `jacoco.xml`.

### Resultados

Análisis completado desde GitHub Actions sobre `main`, commit `038a101` (ejecución n.º 49 del workflow `Calidad del backend (JaCoCo y Sonar)`), el 17/12/2026 (18/12 en UTC), con Automatic Analysis desactivado y `SONAR_CI_ANALYSIS_ENABLED=true`. El código fuente no cambió entre `359cb23` (medición de JaCoCo) y `038a101`: solo cambiaron el workflow de Sonar y documentación.

| Dato | Análisis inicial (`038a101`) | Análisis definitivo (`main` de entrega) |
|---|---|---|
| Fecha y commit | 17/12/2026 (18/12 UTC), `038a101` | Repetir tras integrar las correcciones |
| Enlace al panel | [Panel de Sonar](https://sonarcloud.io/project/overview?id=AxelNick_Directorio-Medico-Inteligente) | |
| Quality Gate | Aprobado | |
| Cobertura importada | 76,9 % (líneas y ramas) | |
| Bugs (Reliability) | 18 (severidad media), calificación C | |
| Vulnerabilidades (Security) | 1 (severidad alta), calificación D | |
| Security hotspots | 0, revisión A | |
| Code smells (Maintainability) | 9, calificación A | |
| Duplicación | 0,0 % | |

La cobertura de Sonar (76,9 %) y la de JaCoCo (82,0 % de líneas) son la misma medición: Sonar combina líneas y ramas, (2124 + 711) / (2590 + 1099) = 76,9 %. Hay 20 issues abiertos; las tarjetas suman 28 porque los 8 casos de inyección por campo cuentan como fiabilidad y como mantenibilidad.

### Hallazgos y correcciones

Cada responsable corrige los hallazgos de su módulo; Ariel atiende los del backend público (triage, directorio y reputación).

| Hallazgo | Severidad | Archivo | Responsable | Estado |
|---|---|---|---|---|
| Desactivar la protección CSRF de Spring Security (antiguo hotspot) | Alta | `SecurityConfig.java` (L45) | Sin asignar | Por revisar en Sonar: API sin estado con JWT y sesión `STATELESS`, decisión documentada en el código |
| Inyección por campo: usar inyección por constructor (8) | Media | `AuthController.java`, `JwtAuthFilter.java`, `SecurityConfig.java` | Axel Alberto Reyes Baldeon / sin asignar | Corregido en la rama `fix/sonar-hallazgos` (pendiente de integrar y reanalizar) |
| Expresión regular con backtracking sobre barras finales (3) | Media | `GeminiAdapter.java` (L141), `GeminiEmbeddings.java` (L52), `SupabaseFotoStorage.java` (L23) | Sin asignar | Corregido en la rama `fix/sonar-hallazgos` (método `sinBarrasFinales`) |
| Expresiones regulares con backtracking (2) y sin bandera Unicode (2) | Media | `GeminiAdapter.java` (L93, L98, L102) | Sin asignar | Corregido en la rama `fix/sonar-hallazgos` (cuantificadores posesivos y `UNICODE_CASE`) |
| Expresión regular con backtracking (validación de correo) | Media | `MedicoService.java` (L54) | Sin asignar | Abierto |
| Expresión regular con backtracking (clase de prueba) | Media | `IntegracionSeguridadYSwaggerTest.java` (L166) | Sin asignar | Abierto |
| Arreglo dentro de un record: sobrescribir `equals`, `hashCode` y `toString` | Media | `MemoriaTriage.java` (L44) | Sin asignar | Abierto |
| Un issue de mantenibilidad adicional (no figura en el listado exportado) | Por confirmar | Ver pestaña Issues de Sonar | Sin asignar | Abierto |
