# Sprint 1 — tareas para backend

**Referencia:** [WBS / US-1.1 y US-ADM-04](../wbs.md). **Contrato para frontend:** [consulta de auditoría](auditoria-v1.md).

## Alcance técnico vigente

### US-1.1 — Base técnica

- [x] Documentar y probar un arranque reproducible de Spring Boot con PostgreSQL, **Hibernate (`ddl-auto=update`)** y carga inicial idempotente mediante **`DatosIniciales`** (ver [`docs/entorno-local-postgres.md`](../entorno-local-postgres.md)). El POM fija Java 25 y Spring Boot 4.1.1; el proyecto ya no utiliza Flyway.

### US-ADM-04 — Auditoría de cambios de perfil

- [x] Modelar la entidad JPA `Auditoria` (tabla `auditoria` gestionada por Hibernate `ddl-auto=update`), sin migraciones Flyway.
- [x] Incorporar Spring AOP (`AuditoriaAspect`) y persistir los cambios confirmados de perfil (`nombres`, `apellidos`, `biografia`, `aniosExperiencia`, `contacto`, `colegiatura`, `estadoColegiatura`, `estadoPerfil`, `especialidadIds`, `fotoUrl`), centros de atención y especialidades: actor obtenido de la sesión, acción, entidad, campo, valor anterior/nuevo permitido y fecha con zona horaria. No registrar cambios revertidos ni contraseñas, hashes, JWT o datos clínicos.
- [x] Implementar `GET /admin/auditoria?page=0&size=20` con paginación y respuesta según el [contrato de auditoría](auditoria-v1.md).
- [x] Exigir `ROLE_ADMIN` en la API y probar acceso autorizado, sin sesión (`401`) y con rol no administrativo (`403`).
- [x] Probar creación de esquema con Hibernate, carga base con `DatosIniciales`, captura de cambios confirmados y paginación.

## Notas de evolución

- El esquema inicial que originalmente empleó Flyway fue reemplazado por Hibernate (`ddl-auto=update`) y `DatosIniciales` (ver [trazabilidad](../qa/trazabilidad.md#decisión-sobre-esquema)).
- La autenticación real con JWT, la edición de perfiles (`US-MED-02`) y la administración (`US-ADM-01` a `US-ADM-06`) se encuentran implementadas y validadas con pruebas automatizadas.
