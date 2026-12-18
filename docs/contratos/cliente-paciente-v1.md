# Contrato que consume el frontend del paciente (Integrante 2)

**Estado al 26/11/2026:** directorio, triage y reseñas implementados y consumidos por [`frontend/src/data/api.ts`](../../frontend/src/data/api.ts). El contrato firmado en código conserva los nombres que usa el Integrante 2. El [informe](../qa/informe.md) distingue pruebas HTTP, navegador, simulación y despliegue.

## Prefijo y rutas del navegador

Las APIs nuevas usan el prefijo `/api/v1` en el backend. El cliente concatena su base (`/api` con proxy de Vite/nginx, o `VITE_API_BASE_URL` en Vercel) a esa ruta:

| Entorno | URL del navegador | Llega al backend como |
| --- | --- | --- |
| `npm run dev:api`, Docker Compose (nginx) | `/api/api/v1/directorio/medicos` | `/api/v1/directorio/medicos` (el proxy elimina el primer `/api`) |
| Vercel + Render | `https://<servicio>.onrender.com/api/v1/directorio/medicos` | igual |

Los endpoints anteriores (`/auth/**`, `/medicos/me/**`, `/especialidades`, `/admin/**`) **no cambian de ruta**.

## Directorio público (Sprint 3) — sin `Authorization`

`GET /api/v1/directorio/medicos?nombre=&especialidadId=&ciudad=&colegiatura=&calificacionMinima=&page=0&size=9&sort=`

- Todos los filtros son opcionales y se combinan; la búsqueda y el promedio los calcula el backend. `page` es el índice desde 0. `calificacionMinima` es un número (3, 4, 4.5).
- Devuelve perfiles `APROBADO` con colegiatura `VERIFICADA` e identidad completa. La consulta es pública y usa revalidación HTTP.
- `colegiatura` busca por número de CMP. El filtro «estado de colegiatura» del plan no se ofrece porque la API pública solo contiene verificadas.

```json
{
  "items": [{
    "id": 15, "nombres": "Ana María", "apellidos": "Quispe Rojas", "fotoUrl": "/uploads/fotos/15.webp",
    "colegiatura": "CMP-12345", "estadoColegiatura": "VERIFICADA",
    "especialidades": [{ "id": 2, "nombre": "Cardiología" }], "ciudades": ["Lima"],
    "promedioCalificacion": 4.6, "totalResenas": 12
  }],
  "page": 0, "size": 9, "total": 1
}
```

`promedioCalificacion` y `totalResenas` se incluyen siempre en el backend integrado. Con cero reseñas visibles el promedio es `null`. `fotoUrl` admite `null`, rutas de la API y URL absolutas de objetos.

`GET /api/v1/directorio/medicos/{medicoId}` → misma información más `biografia`, `aniosExperiencia` (admite `null`), `centros: [{ id, nombre, direccion, ciudad }]` y `contacto` (teléfono o correo profesional público, admite `null`). `404` si el perfil no existe o no es público. Nunca incluye credenciales, usuario de cuenta ni datos privados.

## Triage (Sprint 4)

`POST /api/v1/triages` con `{ "mensaje": "texto de 1 a 1000 caracteres" }` → `200`

```json
{ "emergencia": false, "fallback": false, "especialidad": { "id": 2, "nombre": "Cardiología" }, "orientacion": "Texto breve, sin diagnóstico." }
```

- `emergencia: true` → el cliente muestra la alerta y **no** enlaza al directorio. `fallback: true` → el cliente informa que el asistente no está disponible y ofrece «Buscar manualmente». `especialidad` y `orientacion` admiten `null`.
- `fallback: true` puede traer `especialidad` cuando la consulta permite identificarla aunque el proveedor falle; «Buscar manualmente» abre entonces el directorio filtrado. `fallback: false` con `especialidad: null` significa que el asistente respondió pero no hubo coincidencia: el cliente no lo presenta como asistente no disponible.
- El cliente no reinterpreta síntomas, no guarda el texto y no lo escribe en consola. Si el contrato exigiera sesión, `api.triage(mensaje, token)` ya acepta el token.
- Errores: `400` mensaje vacío o demasiado largo; `429` si el cliente supera el límite de consultas (cabecera `Retry-After`); `5xx`/red se muestran como «Buscar manualmente».
- La sugerencia enlaza a `/directorio?especialidadId=<id>`.

### Campos que agrega el asistente de tres etapas

La respuesta puede traer, además, estos campos. Todos son opcionales para el cliente (`api.ts` los declara con `?`) y el cliente no depende de ellos para decidir la alerta ni el fallback.

| Campo | Valores | Uso en la interfaz |
| --- | --- | --- |
| `modo` | `visita`, `paciente`, `medico` | Lo decide el backend con la sesión (JWT opcional). El cliente solo cambia el saludo de la página y, en `medico`, muestra las fuentes en lugar de la especialidad sugerida. |
| `recomendacion` | texto o `null` | Cierre que invita a sacar una cita con un médico. Se muestra debajo de la orientación, salvo en emergencias. |
| `fuentes` | `[{ titulo, url }]` | Solo en modo `medico`. El cliente muestra únicamente enlaces `http(s)`, abiertos con `rel="noopener noreferrer"`. |
| `origen` | `emergencia`, `filtro`, `motor_local`, `memoria`, `memoria_semantica`, `llm`, `proveedor`, `visita`, `fallback` | Informativo (demostración y pruebas). El cliente no lo interpreta. |

- `POST /api/v1/triages` sigue siendo público. Con `Authorization`, el backend responde en modo `paciente` o `medico` según el rol; sin sesión, en modo `visita`, que nunca consume cuota del LLM.
- Detalle del motor, la memoria y la pantalla del administrador: [`docs/asistente-inteligente.md`](../asistente-inteligente.md).
- Las rutas de configuración (`/api/v1/admin/triage/...`) son solo de `ROLE_ADMIN` y las consume `AdminAsistentePage`; no forman parte del contrato del paciente.

## Reseñas (Sprint 5)

| Método y ruta | Acceso | Cuerpo / respuesta |
| --- | --- | --- |
| `POST /api/v1/medicos/{medicoId}/resenas` | `ROLE_PACIENTE` | `{ "puntuacion": 1-5, "comentario": "hasta 500 caracteres, opcional" }` → `201` con `{ id, puntuacion, comentario, fechaCreacion }` y, si procede, `Location`. `400` validación; `409` si el paciente ya calificó a ese médico (UNIQUE paciente+médico en BD). |
| `GET /api/v1/medicos/{medicoId}/resenas?page=0&size=5` | Público | `{ "items": [{ id, puntuacion, comentario, fechaCreacion }], "page": 0, "size": 5, "total": 12, "promedio": 4.6 }` solo con reseñas visibles; más recientes primero. `promedio` es `null` sin reseñas. |

El formulario valida de forma local solo para ayudar a la persona; el servidor sigue siendo la única barrera de la regla «una reseña por paciente y médico». Las reseñas no exponen datos del paciente.

## Estado del perfil y contacto público (confirmado)

El backend y el frontend confirman los campos `estadoPerfil` y `contacto` (tareas 9 y 10 del reparto):

| Campo | Dónde | Detalle |
| --- | --- | --- |
| `estadoPerfil` | `GET/PUT /medicos/me/perfil` | `PENDIENTE_REVISION`, `APROBADO`, `SUSPENDIDO` o `DESHABILITADO`. Solo lectura: lo define la moderación. Si cambian `nombres`, `apellidos` o `colegiatura` en un perfil `APROBADO`, el servidor lo devuelve a `PENDIENTE_REVISION` (y si cambia `colegiatura`, también pasa `estadoColegiatura` a `PENDIENTE_VERIFICACION`), registra los cambios en auditoría e invalida la caché del directorio para retirarlo hasta nueva aprobación. |
| `contacto` | `PUT /medicos/me/perfil`, `GET /medicos/me/perfil` y ficha pública | Texto opcional de hasta 120 caracteres con formato válido de teléfono o correo profesional. Enviar `null` o texto en blanco lo elimina; un formato o longitud inválidos devuelven `400`. Modificar únicamente `contacto` no devuelve un perfil aprobado a revisión. |

## Auditoría (corrección Sprint 1)

`api.listAdminAudit(token, page, size)` consume la ruta real actual `GET /admin/auditoria?page=&size=` (ver [auditoría v1](auditoria-v1.md)); la ruta está en la constante `ADMIN_AUDIT_PATH` para moverla a `/api/v1/admin/auditoria` si backend la migra. Respeta `page` desde 0, acota `size` a 1–100 y rechaza una respuesta sin `items`/`total`.

## Errores y códigos

El cliente muestra el campo `mensaje` si existe y, si no, un texto por código: `400` revisar datos, `401` sesión vencida, `403` sin permiso, `404` no disponible, `409` conflicto, `429`/`5xx` servicio no disponible. Error de red: «No se pudo conectar con el servidor».
