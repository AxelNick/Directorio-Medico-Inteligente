# Entorno local con PostgreSQL, Hibernate y `DatosIniciales`

Guía de arranque y verificación del entorno local de desarrollo y pruebas contra PostgreSQL 15.

> **Nota de arquitectura vigente:** el proyecto **no utiliza Flyway**. El esquema relacional se crea y actualiza automáticamente desde las entidades JPA mediante **Hibernate** (`spring.jpa.hibernate.ddl-auto=update`), y los datos base (roles, catálogo inicial de especialidades y cuenta administrativa cuando corresponde) se cargan de forma idempotente al arrancar mediante [`DatosIniciales`](../backend/src/main/java/pe/edu/uni/backend/config/DatosIniciales.java).

## 1. Requisitos previos

- **Docker Desktop** con soporte de `docker compose`.
- **Java 25 LTS** (o imagen `maven:3.9-eclipse-temurin-25` para ejecutar el Maven Wrapper en contenedor).
- **Node.js 20+** y `npm` para el frontend.

## 2. Levantar PostgreSQL local

Desde la raíz del repositorio:

```bash
docker compose up -d db
```

El servicio `db` inicia **PostgreSQL 15** escuchando en `127.0.0.1:5433` con los parámetros locales definidos en [`docker-compose.yml`](../docker-compose.yml):

| Parámetro | Valor local por defecto |
| --- | --- |
| Host / Puerto | `localhost:5433` (configurable con `DMI_DB_PORT`) |
| Base de datos | `directorio_medico` |
| Usuario | `usuario_medico` |
| Contraseña | `password123` |
| Volumen persistente | `pgdata` |

## 3. Cómo se crean las tablas y los datos base

Al iniciar el backend Spring Boot contra una base vacía o existente:

1. **Hibernate (`ddl-auto=update`):** inspecciona las entidades JPA (`roles`, `usuarios`, `medicos`, `especialidades`, `medico_especialidad`, `centros_atencion`, `resenas`, `auditoria`) y crea o actualiza tablas, restricciones `UNIQUE` e índices (`idx_medicos_estado_perfil`, `idx_medicos_estado_colegiatura`, `idx_medicos_colegiatura`, `ix_resenas_medico_visibilidad`).
2. **`DatosIniciales` (`ApplicationRunner`):** se ejecuta de manera idempotente en cada arranque:
   - Garantiza la existencia de los roles `ROLE_ADMIN`, `ROLE_MEDICO` y `ROLE_PACIENTE`.
   - Siembra las 5 especialidades iniciales (`Medicina General`, `Cardiología`, `Pediatría`, `Dermatología`, `Ginecología`) únicamente si el catálogo está vacío.
   - Crea la cuenta administrativa de demostración (`admin@uni.edu.pe`) **solo si** `app.demo-admin-login.enabled=true` (desactivado por defecto en `application.properties` y habilitado únicamente en el perfil `local` o mediante variable de entorno explícita).
   - Permite provisionar un administrador propio con `APP_ADMIN_BOOTSTRAP_USERNAME` y `APP_ADMIN_BOOTSTRAP_PASSWORD` (16 a 72 bytes).

## 4. Ejecutar el backend localmente

### Opción A: Backend local conectado a PostgreSQL (Docker)

```bash
cd backend
./mvnw spring-boot:run
```

Configuración segura por defecto en [`application.properties`](../backend/src/main/resources/application.properties):

- `spring.jpa.show-sql=false` (no vuelca consultas SQL a los logs por defecto).
- `app.demo-admin-login.enabled=false` (el acceso administrativo de demostración permanece desactivado salvo activación explícita).
- Para habilitar la cuenta de demostración local durante pruebas manuales contra PostgreSQL, define `APP_DEMO_ADMIN_LOGIN_ENABLED=true` o provisiona un administrador con `APP_ADMIN_BOOTSTRAP_USERNAME` y `APP_ADMIN_BOOTSTRAP_PASSWORD`.

### Opción B: Perfil `local` con H2 en memoria (pruebas rápidas)

```bash
cd backend
./mvnw -B clean verify
```

El perfil [`application-local.properties`](../backend/src/main/resources/application-local.properties) usa H2 en modo PostgreSQL (`MODE=PostgreSQL`), mantiene `spring.jpa.show-sql=false` y habilita `app.demo-admin-login.enabled=true` únicamente para ese entorno local de pruebas.

### Opción C: Todo el stack en contenedores

```bash
docker compose up -d --build
```

Para ejecutar la corrida local completa (PostgreSQL, Maven + JaCoCo, frontend, pruebas HTTP, Playwright y comprobación de persistencia tras recrear contenedores), ejecuta desde la raíz en Windows:

```bat
probar-local.bat
```

## 5. Verificación rápida

- Salud y conexión a PostgreSQL: `GET http://localhost:8080/salud` → `200 OK`
- Catálogo público: `GET http://localhost:8080/especialidades` → `200 OK`
- Documentación interactiva: `http://localhost:8080/swagger-ui/index.html`
- Comprobación de tablas y restricciones en PostgreSQL: ver [`docs/qa/persistencia.sql`](qa/persistencia.sql).

Para limpiar completamente los contenedores y la base local (incluidos volúmenes):

```bash
docker compose down -v
```
