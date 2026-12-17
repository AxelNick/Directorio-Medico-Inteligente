# Evidencia del bloque backend administrativo, Swagger y documentación (Dylan)

**Rama de trabajo:** `feature/backend-admin-y-documentacion`  
**Tareas cubiertas:** Tareas 9, 10, 11, 12 y parte documental de la tarea 15 del Plan de trabajo.

## 1. Resumen de verificación automatizada (`mvnw clean verify`)

Comando ejecutado sobre Java 25 LTS (`backend/`):

```bash
./mvnw -B -ntp clean verify
```

| Métrica | Resultado verificado |
| --- | --- |
| Pruebas ejecutadas (JUnit 5 + Mockito + SpringBootTest) | **114 ejecutadas, 0 fallos, 0 errores, 0 omitidas** |
| Cobertura de líneas JaCoCo (`BUNDLE`, umbral > 50 %) | **80.97 %** (1 085 / 1 340 líneas) — `All coverage checks have been met.` |
| Cobertura de métodos JaCoCo | **84.06 %** (348 / 414 métodos) |
| Cobertura de ramas JaCoCo | **55.35 %** (295 / 533 ramas) |
| Cobertura de clases JaCoCo | **97.89 %** (93 / 95 clases) |

### Clases de prueba agregadas o ampliadas

| Tarea | Clase de prueba | Qué verifica |
| --- | --- | --- |
| 9 y 10 | `MedicoServiceTest` | Vuelta a `PENDIENTE_REVISION` al cambiar `nombres`, `apellidos` o `colegiatura`; conservación de `APROBADO` si no cambia identidad ni CMP; validación de formato y longitud de `contacto`; publicación de `DirectorioMedicoCambiadoEvent`. |
| 9 y 10 | `IdentidadYContactoIntegracionTest` | Flujo completo HTTP + caché + BD + auditoría AOP: perfil visible en directorio → cambia nombre o CMP → sale del directorio (`404` en ficha), entra en la cola `PENDIENTE_REVISION` del administrador y registra auditoría → reaparece al ser aprobado/verificado. También prueba guardado, borrado (`null`) y rechazos `400` de `contacto` en perfil privado y ficha pública. |
| 11 | `IntegracionSeguridadYSwaggerTest` | Verifica en `GET /v3/api-docs` las respuestas documentadas (`400`, `401`, `403`, `404`, `409`) en las **16 operaciones** de `AuthController`, `MedicoController`, `AdminController` y `EspecialidadController`. |
| 12 | `ResenaServiceTest` | 5 pruebas Mockito de `ResenaService`: creación pendiente y publicación de evento, propagación de duplicado (`DataIntegrityViolationException`), paciente inexistente, listado solo visibles con resumen y reputación propia sin perfil (`404`). |
| 12 | `EspecialidadServiceTest` | 5 pruebas Mockito de `EspecialidadService`: listados, creación normalizada, rechazo de duplicados/vacíos, borrado lógico (`habilitada=false`) con invalidación de caché y errores `404`/`409`. |
| 12 | `ResenaUnicaYConfigSeguraTest` | Regla de BD «una reseña por paciente y médico» (`201` luego `409`), `spring.jpa.show-sql=false` y `app.demo-admin-login.enabled=false` por defecto (`true` solo en `local`), y respuesta `500` genérica en `ManejadorGlobalExcepciones` registrando mensaje y traza en servidor. |

## 2. Capturas de Swagger UI (Tarea 11 — 16 operaciones documentadas)

### Autenticación (`AuthController`, 4 operaciones) y Catálogo Público (`EspecialidadController`, 1 operación)

![Swagger UI — Autenticación y Catálogo Público](swagger-ui-autenticacion.png)

### Autogestión Médica (`MedicoController`, 7 operaciones)

Se visualizan los campos `nombres`, `apellidos`, `estadoPerfil` y `contacto` en `PUT /medicos/me/perfil`, junto con los códigos `200`, `400`, `401`, `403`, `404` y `409`.

![Swagger UI — Autogestión Médica](swagger-ui-autogestion-medica.png)

### Administración Base (`AdminController`, 4 operaciones)

Se visualizan las respuestas `200`, `400`, `401`, `403`, `404` y `409` en `PUT /admin/especialidades/{id}` y las operaciones de auditoría y catálogo.

![Swagger UI — Administración Base](swagger-ui-administracion-base.png)

## 3. Documentación técnica y seguimiento versionado (Tarea 15)

- Renombrado de `docs/wbs-taiga.md` a [`docs/wbs.md`](../../wbs.md) y actualización de todos los enlaces del repositorio.
- Sustitución de referencias activas a Flyway por Hibernate (`ddl-auto=update`) y `DatosIniciales` en [`docs/wbs.md`](../../wbs.md), [`docs/sprints-planning.md`](../../sprints-planning.md), [`docs/contratos/`](../../contratos/README.md) y [`README.md`](../../../README.md).
- Creación de [`docs/entorno-local-postgres.md`](../../entorno-local-postgres.md) describiendo el entorno real con PostgreSQL 15, Hibernate y `DatosIniciales`.
- Creación de la plantilla versionada de seguimiento de las 22 historias en [`docs/qa/seguimiento-historias.md`](../seguimiento-historias.md).
