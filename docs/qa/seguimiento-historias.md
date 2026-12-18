# Registro versionado de seguimiento de historias de usuario

Este archivo sustituye el seguimiento externo y centraliza el estado verificable de las **22 historias de usuario** definidas en el [WBS](../wbs.md) dentro del repositorio de GitHub.

## Reglas de uso

1. **Sin respaldo no se marca como completada:** ninguna historia puede figurar como `Completada` sin un Pull Request o commit real y una evidencia verificable (ruta en `docs/qa/evidencias/`, prueba automatizada o enlace a GitHub Actions / JaCoCo / Sonar).
2. **Responsabilidad por bloque:** cada integrante actualiza únicamente las historias correspondientes a su bloque y adjunta su evidencia verificable.
3. **Consolidación y mantenimiento:** Dylan mantiene esta plantilla y los documentos técnicos vigentes; Gustavo consolida el cierre final verificando que las 22 historias cuenten con estado, responsable y evidencia.
4. **Estados permitidos:** `Pendiente` · `En progreso` · `En revisión` · `Completada`.

## Convención de evidencias

- Guardar reportes, capturas y comprobaciones en [`docs/qa/evidencias/`](evidencias/).
- Referenciar rutas relativas desde este archivo (por ejemplo, `evidencias/swagger-y-backend-admin.md`, `evidencias/calidad-backend.md`, `evidencias/indices-postgresql.md`) o enlaces permanentes a ejecuciones de CI/Sonar.

---

## Matriz de las 22 historias de usuario

| Identificador | Historia de usuario | Sprint | Estado | Responsable | PR / Commit | Evidencia |
| :--- | :--- | :---: | :--- | :--- | :--- | :--- |
| **US-1.1** | Inicialización del Proyecto, Infraestructura e Integración Base | 1 | En revisión | Gustavo / Dylan | Rama `feature/backend-admin-y-documentacion`. Despliegue: PR #40 (`0e5ba7c`) con `compose.uni.yml`, `DEPLOYMENT.md` y `scripts/abrir-vps.ps1`; publicado en el VPS con `main` en `410a9a9` | [`docs/entorno-local-postgres.md`](../entorno-local-postgres.md), [`docs/wbs.md`](../wbs.md), [`DEPLOYMENT.md`](../../DEPLOYMENT.md), [`vps.md`](vps.md) |
| **US-ADM-04** | Visualización de Auditoría AOP | 1 | En revisión | Dylan | Rama `feature/backend-admin-y-documentacion` | [`evidencias/swagger-y-backend-admin.md`](evidencias/swagger-y-backend-admin.md), `IdentidadYContactoIntegracionTest` |
| **US-MED-01** | Registro y Autenticación JWT de Médicos | 2 | En revisión | Dylan | Rama `feature/backend-admin-y-documentacion` | [`evidencias/swagger-y-backend-admin.md`](evidencias/swagger-y-backend-admin.md), `IntegracionSeguridadYSwaggerTest` |
| **US-ADM-01** | Autenticación con Privilegios (`ROLE_ADMIN`) | 2 | En revisión | Dylan | Rama `feature/backend-admin-y-documentacion` | [`evidencias/swagger-y-backend-admin.md`](evidencias/swagger-y-backend-admin.md), `ResenaUnicaYConfigSeguraTest` |
| **US-MED-02** | Gestión de Carta de Presentación y Perfil Profesional | 2 | En revisión | Dylan / Axel | PR #24 (`8a92972`) y #34 + rama `feature/backend-admin-y-documentacion` | [`evidencias/swagger-y-backend-admin.md`](evidencias/swagger-y-backend-admin.md), `IdentidadYContactoIntegracionTest`, `MedicoServiceTest`, [`evidencias/frontend-paciente.md`](evidencias/frontend-paciente.md) |
| **US-MED-03** | Registro de Colegiatura Médica | 2 | En revisión | Dylan | Rama `feature/backend-admin-y-documentacion` | [`evidencias/swagger-y-backend-admin.md`](evidencias/swagger-y-backend-admin.md), `IdentidadYContactoIntegracionTest`, `MedicoServiceTest` |
| **US-MED-04** | Gestión de Ubicaciones de Atención y Consultorios | 2 | En revisión | Dylan | Rama `feature/backend-admin-y-documentacion` | [`evidencias/swagger-y-backend-admin.md`](evidencias/swagger-y-backend-admin.md), `MedicoServiceTest`, `IntegracionSeguridadYSwaggerTest` |
| **US-MED-05** | Asignación de Especialidades Acreditadas | 2 | En revisión | Dylan | Rama `feature/backend-admin-y-documentacion` | [`evidencias/swagger-y-backend-admin.md`](evidencias/swagger-y-backend-admin.md), `MedicoServiceTest` |
| **US-ADM-03** | Gestor del Catálogo de Especialidades | 2 | En revisión | Dylan | Rama `feature/backend-admin-y-documentacion` | [`evidencias/swagger-y-backend-admin.md`](evidencias/swagger-y-backend-admin.md), `EspecialidadServiceTest` |
| **US-PAC-03** | Buscador Avanzado de Directorio con Filtros Combinados | 3 | En revisión | Ariel / Axel | Frontend: PR #8 (`b0d2a9d`), #22 (`d3dfe80`). Backend: PR #21 (`0c5e9b3`), #30 (`21eaafd`) con índices | [`evidencias/frontend-paciente.md`](evidencias/frontend-paciente.md), `DirectorioServiceTest` (PR #28), [`evidencias/indices-postgresql.md`](evidencias/indices-postgresql.md) |
| **US-PAC-04** | Ficha Técnica y Perfil del Médico | 3 | En revisión | Ariel / Axel / Dylan | Frontend: PR #8 (`b0d2a9d`), #24 (`fff3417`). Backend: PR #21 (`0c5e9b3`) y #33 (`24e4927`) con contacto público | [`evidencias/frontend-paciente.md`](evidencias/frontend-paciente.md), `IdentidadYContactoIntegracionTest` |
| **US-ADM-02** | Moderación y Verificación de Perfiles Médicos | 3 | En revisión | Gustavo / Dylan | Backend: PR #17 (`df0213a`); PR #21 (`0c5e9b3`) publica el cambio del directorio al moderar un perfil. Frontend: PR #14 (`4d1551b`). Verificación con API real (corte del 26/11) y en el VPS (PR #40) | Casos A-10 a A-17 en [`../matriz-aceptacion-sprints-3-5.md`](../matriz-aceptacion-sprints-3-5.md), [`informe.md`](informe.md), `ModeracionMedicoServiceTest` |
| **US-ADM-05** | Control de Cuentas de Usuario (Habilitar / Bloquear) | 3 | En revisión | Gustavo | Backend: PR #17 (`df0213a`). Frontend: PR #14 (`4d1551b`). Verificación con API real del bloqueo y del JWT ya emitido (corte del 26/11, PR #21) y en el VPS (PR #40) | Casos A-10 a A-17 en [`../matriz-aceptacion-sprints-3-5.md`](../matriz-aceptacion-sprints-3-5.md) |
| **US-PAC-01** | Triage Operativo por IA (Procesamiento de Lenguaje Natural) | 4 | En revisión | Ariel / Axel | Frontend: PR #8 (`b0d2a9d`). Backend: PR #21 (`0c5e9b3`), #26 (`38a4e32`) y #40 (`0e5ba7c`) con el asistente de tres etapas | [`evidencias/frontend-paciente.md`](evidencias/frontend-paciente.md), `TriageOrientacionTest`, `TriageTresEtapasTest`, [`../asistente-inteligente.md`](../asistente-inteligente.md) |
| **US-PAC-02** | Detección y Alerta de Emergencias Médicas | 4 | En revisión | Ariel / Axel | Frontend: PR #8 (`b0d2a9d`). Backend: PR #21 (`0c5e9b3`), #26 (`38a4e32`) | [`evidencias/frontend-paciente.md`](evidencias/frontend-paciente.md), `TriageTresEtapasTest` (emergencias en varios idiomas sin gastar cuota) |
| **US-PAC-05** | Fallback Manual por Caída o Timeout de IA | 4 | En revisión | Ariel / Axel | Frontend: PR #8 (`b0d2a9d`). Backend: PR #26 (`38a4e32`) conserva la especialidad en el fallback, #40 (`0e5ba7c`) | [`evidencias/frontend-paciente.md`](evidencias/frontend-paciente.md), `TriageResilienciaServiceTest`; caso B-05 de la matriz aprobado con el perfil local el 17/12/2026 (prueba manual de Axel, [captura](evidencias/b05-fallback-cardiologia.png)) |
| **US-PAC-06** | Calificación y Reseña de Médicos (1 a 5 Estrellas) | 5 | En revisión | Ariel / Axel / Dylan | Frontend: PR #8 (`b0d2a9d`). Backend: PR #21 (`0c5e9b3`) y #33 (`24e4927`) con `ResenaServiceTest` y regla de reseña única | [`evidencias/frontend-paciente.md`](evidencias/frontend-paciente.md), `ResenaServiceTest`, `ResenaUnicaYConfigSeguraTest` |
| **US-PAC-07** | Filtro de Búsqueda por Calificación Mínima | 5 | En revisión | Ariel / Axel | Frontend: PR #8 (`b0d2a9d`). Backend: PR #21 (`0c5e9b3`) con `calificacionMinima`; pruebas del cliente en PR #16 (`9f13b23`) | [`evidencias/frontend-paciente.md`](evidencias/frontend-paciente.md), `DirectorioServiceTest`, [`../matriz-aceptacion-sprints-3-5.md`](../matriz-aceptacion-sprints-3-5.md) |
| **US-MED-06** | Panel de Feedback y Reputación Profesional | 5 | En revisión | Ariel / Axel | Frontend: PR #13 (`bc0c957`). Backend: PR #21 (`0c5e9b3`) | `ReputacionServiceTest` (PR #28), [`../matriz-aceptacion-sprints-3-5.md`](../matriz-aceptacion-sprints-3-5.md) |
| **US-ADM-06** | Moderación de Reseñas por el Administrador | 5 | En revisión | Gustavo / Axel | Backend: PR #17 (`df0213a`); PR #21 (`0c5e9b3`) con el evento `ResenaEstadoCambiadoEvent` que recalcula la reputación al confirmar la moderación. Frontend: PR #13 (`bc0c957`). Verificación con API real (corte del 26/11) | Casos C-01 a C-16 en [`../matriz-aceptacion-sprints-3-5.md`](../matriz-aceptacion-sprints-3-5.md), [`informe.md`](informe.md), `OnCommitResenasTest`, `ModeracionResenasServiceTest` |
| **US-QA-01** | Pruebas Automatizadas Backend (JUnit 5 + Mockito) | 5 | Pendiente | Ariel / Dylan / Axel / Gustavo | Backend: PR #28, #29 (Sonar y JaCoCo), #33 y #40. Frontend: PR #23 (`749e56e`), #32 (`90e9c7f`) y #39. Falta el análisis final de Sonar sobre `main` | [`evidencias/calidad-backend.md`](evidencias/calidad-backend.md), [`evidencias/swagger-y-backend-admin.md`](evidencias/swagger-y-backend-admin.md), [`evidencias/frontend-paciente.md`](evidencias/frontend-paciente.md), [`.github/workflows/sonar.yml`](../../.github/workflows/sonar.yml) |
| **US-DOC-01** | Documentación Interactiva de la API (Swagger UI / OpenAPI) | 5 | En revisión | Dylan | Rama `feature/backend-admin-y-documentacion` | [`evidencias/swagger-y-backend-admin.md`](evidencias/swagger-y-backend-admin.md), `IntegracionSeguridadYSwaggerTest` |

---

## Cierre y consolidación

- **Total de historias registradas en plantilla:** 22
- **Regla de verificación final (Gustavo):** antes de marcar el cierre del proyecto, cada fila debe pasar a `Completada` únicamente con PR fusionado en `main` y evidencia verificable en [`docs/qa/evidencias/`](evidencias/) o enlace permanente.
