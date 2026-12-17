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
| **US-1.1** | Inicialización del Proyecto, Infraestructura e Integración Base | 1 | En revisión | Gustavo / Dylan | Rama `feature/backend-admin-y-documentacion` *(pendiente consolidación final de despliegue)* | [`docs/entorno-local-postgres.md`](../entorno-local-postgres.md), [`docs/wbs.md`](../wbs.md) |
| **US-ADM-04** | Visualización de Auditoría AOP | 1 | En revisión | Dylan | Rama `feature/backend-admin-y-documentacion` | [`evidencias/swagger-y-backend-admin.md`](evidencias/swagger-y-backend-admin.md), `IdentidadYContactoIntegracionTest` |
| **US-MED-01** | Registro y Autenticación JWT de Médicos | 2 | En revisión | Dylan | Rama `feature/backend-admin-y-documentacion` | [`evidencias/swagger-y-backend-admin.md`](evidencias/swagger-y-backend-admin.md), `IntegracionSeguridadYSwaggerTest` |
| **US-ADM-01** | Autenticación con Privilegios (`ROLE_ADMIN`) | 2 | En revisión | Dylan | Rama `feature/backend-admin-y-documentacion` | [`evidencias/swagger-y-backend-admin.md`](evidencias/swagger-y-backend-admin.md), `ResenaUnicaYConfigSeguraTest` |
| **US-MED-02** | Gestión de Carta de Presentación y Perfil Profesional | 2 | En revisión | Dylan / Axel | PR #24 (`8a92972`) y #34 + rama `feature/backend-admin-y-documentacion` | [`evidencias/swagger-y-backend-admin.md`](evidencias/swagger-y-backend-admin.md), `IdentidadYContactoIntegracionTest`, `MedicoServiceTest`, [`evidencias/frontend-paciente.md`](evidencias/frontend-paciente.md) |
| **US-MED-03** | Registro de Colegiatura Médica | 2 | En revisión | Dylan | Rama `feature/backend-admin-y-documentacion` | [`evidencias/swagger-y-backend-admin.md`](evidencias/swagger-y-backend-admin.md), `IdentidadYContactoIntegracionTest`, `MedicoServiceTest` |
| **US-MED-04** | Gestión de Ubicaciones de Atención y Consultorios | 2 | En revisión | Dylan | Rama `feature/backend-admin-y-documentacion` | [`evidencias/swagger-y-backend-admin.md`](evidencias/swagger-y-backend-admin.md), `MedicoServiceTest`, `IntegracionSeguridadYSwaggerTest` |
| **US-MED-05** | Asignación de Especialidades Acreditadas | 2 | En revisión | Dylan | Rama `feature/backend-admin-y-documentacion` | [`evidencias/swagger-y-backend-admin.md`](evidencias/swagger-y-backend-admin.md), `MedicoServiceTest` |
| **US-ADM-03** | Gestor del Catálogo de Especialidades | 2 | En revisión | Dylan | Rama `feature/backend-admin-y-documentacion` | [`evidencias/swagger-y-backend-admin.md`](evidencias/swagger-y-backend-admin.md), `EspecialidadServiceTest` |
| **US-PAC-03** | Buscador Avanzado de Directorio con Filtros Combinados | 3 | En revisión | Ariel / Axel | Frontend: PR #8 (`b0d2a9d`), #22 (`d3dfe80`). Backend: por registrar | [`evidencias/frontend-paciente.md`](evidencias/frontend-paciente.md) |
| **US-PAC-04** | Ficha Técnica y Perfil del Médico | 3 | En revisión | Ariel / Axel / Dylan | Frontend: PR #8 (`b0d2a9d`), #24 (`fff3417`). Backend: por registrar (contacto público en PR #33) | [`evidencias/frontend-paciente.md`](evidencias/frontend-paciente.md) |
| **US-ADM-02** | Moderación y Verificación de Perfiles Médicos | 3 | Pendiente | Gustavo / Dylan | *Por registrar por responsable* | *Por adjuntar en `docs/qa/evidencias/`* |
| **US-ADM-05** | Control de Cuentas de Usuario (Habilitar / Bloquear) | 3 | Pendiente | Gustavo | *Por registrar por responsable* | *Por adjuntar en `docs/qa/evidencias/`* |
| **US-PAC-01** | Triage Operativo por IA (Procesamiento de Lenguaje Natural) | 4 | En revisión | Ariel / Axel | Frontend: PR #8 (`b0d2a9d`). Backend: por registrar | [`evidencias/frontend-paciente.md`](evidencias/frontend-paciente.md) |
| **US-PAC-02** | Detección y Alerta de Emergencias Médicas | 4 | En revisión | Ariel / Axel | Frontend: PR #8 (`b0d2a9d`). Backend: por registrar | [`evidencias/frontend-paciente.md`](evidencias/frontend-paciente.md) |
| **US-PAC-05** | Fallback Manual por Caída o Timeout de IA | 4 | En revisión | Ariel / Axel | Frontend: PR #8 (`b0d2a9d`). Backend: por registrar | [`evidencias/frontend-paciente.md`](evidencias/frontend-paciente.md) |
| **US-PAC-06** | Calificación y Reseña de Médicos (1 a 5 Estrellas) | 5 | En revisión | Ariel / Axel / Dylan | Frontend: PR #8 (`b0d2a9d`). Backend: por registrar (`ResenaServiceTest` y regla única en PR #33) | [`evidencias/frontend-paciente.md`](evidencias/frontend-paciente.md) |
| **US-PAC-07** | Filtro de Búsqueda por Calificación Mínima | 5 | En revisión | Ariel / Axel | Frontend: PR #8 (`b0d2a9d`). Backend: por registrar | [`evidencias/frontend-paciente.md`](evidencias/frontend-paciente.md) |
| **US-MED-06** | Panel de Feedback y Reputación Profesional | 5 | Pendiente | Ariel / Axel | *Por registrar por responsable* | *Por adjuntar en `docs/qa/evidencias/`* |
| **US-ADM-06** | Moderación de Reseñas por el Administrador | 5 | Pendiente | Gustavo / Axel | *Por registrar por responsable* | *Por adjuntar en `docs/qa/evidencias/`* |
| **US-QA-01** | Pruebas Automatizadas Backend (JUnit 5 + Mockito) | 5 | Pendiente | Ariel / Dylan / Axel / Gustavo | Frontend: PR #23 (`749e56e`) y #32 (`90e9c7f`). Resto: por consolidar al cierre | [`evidencias/calidad-backend.md`](evidencias/calidad-backend.md), [`evidencias/swagger-y-backend-admin.md`](evidencias/swagger-y-backend-admin.md), [`evidencias/frontend-paciente.md`](evidencias/frontend-paciente.md) |
| **US-DOC-01** | Documentación Interactiva de la API (Swagger UI / OpenAPI) | 5 | En revisión | Dylan | Rama `feature/backend-admin-y-documentacion` | [`evidencias/swagger-y-backend-admin.md`](evidencias/swagger-y-backend-admin.md), `IntegracionSeguridadYSwaggerTest` |

---

## Cierre y consolidación

- **Total de historias registradas en plantilla:** 22
- **Regla de verificación final (Gustavo):** antes de marcar el cierre del proyecto, cada fila debe pasar a `Completada` únicamente con PR fusionado en `main` y evidencia verificable en [`docs/qa/evidencias/`](evidencias/) o enlace permanente.
