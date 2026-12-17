# Despliegue en el VPS de la UNI

El proyecto se publica por **un único camino**: el VPS autorizado de la UNI, con Docker Compose y el nombre de proyecto **`dminteligente`**. No se usan Vercel, Render ni Supabase.

| Pieza | Dónde queda |
| --- | --- |
| SPA (nginx) | Pública en `http://<ip-del-vps>:8090`. El puerto 8090 está reservado para el equipo y ya se avisó al salón |
| API (Spring Boot, perfil `prod`) | Solo en el loopback del VPS (`127.0.0.1:38080`). Desde fuera se llega por nginx en `/api/` |
| PostgreSQL 15 | Sin puertos publicados; vive en el volumen `dminteligente_pgdata` |
| Fotos | Volumen `dminteligente_uploads`, servidas por nginx en `/uploads/` |

Los datos de conexión (IP, puerto SSH, cuenta y contraseña) están solo en la referencia privada `VPS.md`, fuera del repositorio. **No los copies en órdenes, commits ni evidencias.**

## 1. Preparar la versión

Desde la raíz local, empaqueta el commit que se va a publicar y súbelo por el canal SSH del equipo, el mismo que usa [abrir-vps.bat](abrir-vps.bat) (Plink, huella validada y contraseña por canal privado):

```sh
git archive --format=tar <SHA> > dminteligente-<SHA>.tar
```

En el VPS, extráelo en `~/dminteligente/releases/<SHA>`.

## 2. Variables (`~/dminteligente/.env`, permisos 600)

| Variable | Valor |
| --- | --- |
| `DMI_DB_PASSWORD` | Contraseña propia de PostgreSQL |
| `JWT_SECRET` | Secreto propio, de al menos 32 caracteres |
| `APP_ADMIN_BOOTSTRAP_USERNAME` / `APP_ADMIN_BOOTSTRAP_PASSWORD` | Administrador inicial. El perfil `prod` no siembra el de desarrollo |
| `APP_CORS_ALLOWED_ORIGINS` | `http://<ip-del-vps>:8090` (obligatorio) |
| `DMI_SPA_PORT` / `DMI_API_PORT` | `8090` y `38080` |
| `APP_TRIAGE_PROVIDER` | `simulado` o `gemini` |
| `APP_TRIAGE_IA_GEMINI_APIKEYS` | Opcional. Las claves también se pueden cargar cifradas desde Administración → Asistente |
| `APP_TRIAGE_IA_CLAVECIFRADO` | Secreto con el que se cifran las claves de Gemini; si falta, se usa `JWT_SECRET` |

Las demás variables del asistente están en [docs/asistente-inteligente.md](docs/asistente-inteligente.md).

## 3. Construir y levantar

```sh
base="$HOME/dminteligente"
sha=<SHA>
cd "$base/releases/$sha"
dc() { docker compose --env-file "$base/.env" -p dminteligente -f docker-compose.yml -f compose.uni.yml "$@"; }
dc config --quiet
COMPOSE_PARALLEL_LIMIT=1 dc build
dc up -d --no-build
for svc in backend frontend; do docker tag "dminteligente-$svc:latest" "dminteligente-$svc:$sha"; done
```

## 4. Verificar

```sh
curl -fsS http://127.0.0.1:38080/salud
curl -fsS http://127.0.0.1:8090/api/api/v1/directorio/medicos >/dev/null && echo directorio ok
docker inspect --format '{{json .HostConfig.PortBindings}}' "$(dc ps -q db)"   # debe ser {}
```

Desde otra red, abre `http://<ip-del-vps>:8090/directorio` y recorre el inicio de sesión, el directorio, el asistente, los perfiles, las reseñas, la administración y una ruta profunda recargada. Registra la fecha, el SHA y el resultado en [docs/qa/vps.md](docs/qa/vps.md).

La publicación es por **HTTP, sin HTTPS**: el navegador mostrará «No seguro». Evita datos personales reales en la demostración.

## 5. Respaldo y reversión

Antes de cada actualización:

```sh
umask 077
backup="$base/backups/$sha-$(date -u +%Y%m%dT%H%M%SZ)"
mkdir -p "$backup"
dc exec -T db pg_dump -U usuario_medico -Fc -d directorio_medico > "$backup/db.dump"
dc exec -T backend tar -C /app/uploads -czf - . > "$backup/uploads.tar.gz"
dc exec -T db pg_restore -l < "$backup/db.dump" >/dev/null && tar -tzf "$backup/uploads.tar.gz" >/dev/null && echo respaldo ok
```

Para volver a una versión anterior, etiqueta como `latest` sus imágenes `dminteligente-backend:<sha>` y `dminteligente-frontend:<sha>`. Luego, desde el directorio de esa release, ejecuta `dc up -d --no-build --force-recreate backend frontend` y vuelve a verificar. La base y las fotos se conservan en sus volúmenes; si una versión exige restaurar datos, prueba primero la restauración en volúmenes separados.

## Nota sobre Supabase

El backend conserva un adaptador opcional de fotos en Supabase Storage (`SupabaseFotoStorage`), pero el despliegue no lo usa: sin `APP_UPLOADS_SUPABASE_*`, las fotos van al volumen local.
