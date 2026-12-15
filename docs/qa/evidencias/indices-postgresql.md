# Evidencia: índices del directorio en PostgreSQL (tarea 3)

Criterio de la tarea 3: «PostgreSQL muestra los índices después de iniciar el backend».

- **Fecha:** 15/12/2026
- **Código:** rama `feature/t3-limite-indices`, commit `058006b` (PR #30)
- **Base de datos:** PostgreSQL 15.20 (imagen `postgres:15` del `docker-compose.yml`), en un contenedor aislado creado solo para esta comprobación
- **Backend:** jar del proyecto ejecutado en Java 25 contra esa base, con `spring.jpa.hibernate.ddl-auto=update`

Los índices los declara `Medico` con `@Table(indexes = …)` y los crea Hibernate al arrancar.

## 1. Base de datos nueva

La base no tenía tablas. Tras iniciar el backend:

```
directorio_medico=# select indexname, indexdef from pg_indexes
                    where schemaname = 'public' and tablename = 'medicos' order by indexname;

           indexname            |                                            indexdef
--------------------------------+------------------------------------------------------------------------------------------------
 idx_medicos_colegiatura        | CREATE INDEX idx_medicos_colegiatura ON public.medicos USING btree (colegiatura)
 idx_medicos_estado_colegiatura | CREATE INDEX idx_medicos_estado_colegiatura ON public.medicos USING btree (estado_colegiatura)
 idx_medicos_estado_perfil      | CREATE INDEX idx_medicos_estado_perfil ON public.medicos USING btree (estado_perfil)
 medicos_pkey                   | CREATE UNIQUE INDEX medicos_pkey ON public.medicos USING btree (id)
 uk11c2dwksvnr4d7t5ob978d9l0    | CREATE UNIQUE INDEX uk11c2dwksvnr4d7t5ob978d9l0 ON public.medicos USING btree (usuario_id)
 ukk36u1kxo5ca65fw109f1pen8q    | CREATE UNIQUE INDEX ukk36u1kxo5ca65fw109f1pen8q ON public.medicos USING btree (colegiatura)
(6 rows)
```

Extracto de `\d medicos`:

```
Indexes:
    "medicos_pkey" PRIMARY KEY, btree (id)
    "idx_medicos_colegiatura" btree (colegiatura)
    "idx_medicos_estado_colegiatura" btree (estado_colegiatura)
    "idx_medicos_estado_perfil" btree (estado_perfil)
    "uk11c2dwksvnr4d7t5ob978d9l0" UNIQUE CONSTRAINT, btree (usuario_id)
    "ukk36u1kxo5ca65fw109f1pen8q" UNIQUE CONSTRAINT, btree (colegiatura)
```

## 2. Base de datos que ya existía (caso del VPS)

Para comprobar que el despliegue sobre una base con el esquema anterior también recibe los índices:

1. Se creó el esquema arrancando el backend del commit `8afd4c0` (anterior a la tarea 3).
2. Sobre la misma base se arrancó el backend con la tarea 3.

| Momento | Índices de `medicos` |
|---|---|
| Tras el backend anterior a la tarea 3 | `medicos_pkey`, `uk11c2dwksvnr4d7t5ob978d9l0`, `ukk36u1kxo5ca65fw109f1pen8q` |
| Tras el backend con la tarea 3 | los tres anteriores más `idx_medicos_colegiatura`, `idx_medicos_estado_colegiatura`, `idx_medicos_estado_perfil` |

Hibernate agrega los índices a la tabla existente sin intervención manual. Con el backend de la tarea 3 en marcha contra PostgreSQL, `POST /api/v1/triages` respondió `200`.

## Observaciones

- `colegiatura` ya tenía un índice único por la restricción `unique` de la columna; `idx_medicos_colegiatura` es un segundo índice B-tree sobre la misma columna.
- El filtro de colegiatura del directorio usa `LIKE '%texto%'` sobre `lower(colegiatura)`, que un índice B-tree no acelera. Los índices de `estado_perfil` y `estado_colegiatura` sí corresponden a comparaciones por igualdad del filtro de perfiles publicables.
- La comprobación no midió tiempos de consulta ni planes de ejecución.

## Cómo repetirla

Con el backend iniciado contra PostgreSQL (por ejemplo, el entorno de `docker-compose.yml`):

```
docker compose exec db psql -U usuario_medico -d directorio_medico -c "select indexname, indexdef from pg_indexes where schemaname = 'public' and tablename = 'medicos' order by indexname;"
```
