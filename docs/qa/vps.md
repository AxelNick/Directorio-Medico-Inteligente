# Despliegue en el VPS de la UNI

El procedimiento está en [DEPLOYMENT.md](../../DEPLOYMENT.md). Aquí se registran el estado del servidor y la evidencia de cada publicación.

## Estado del servidor · 16/12/2026

Revisión hecha con la cuenta del equipo, solo con órdenes de consulta, salvo una prueba de puerto que se retiró al terminar.

| Punto | Resultado |
| --- | --- |
| Acceso | SSH disponible. La cuenta pertenece al grupo `docker`, pero no tiene `sudo`: no puede tocar el firewall ni el nginx del servidor |
| Puerto público | **8090**, libre y reservado para `dminteligente` (avisado al salón). Un contenedor de prueba publicado en `0.0.0.0:8090` respondió HTTP 200 desde fuera y se eliminó enseguida |
| Puertos ocupados por otros equipos | 80, 8080, 8083 a 8086, 8096, 7788, 18080, 18081, entre otros. No se tocan |
| Despliegue anterior | Ya no existen los contenedores ni las imágenes de `dmi-integrante1-uni` (Docker se limpió al reactivar el VPS). Siguen los volúmenes `dmi-integrante1-uni_pgdata` y `dmi-integrante1-uni_uploads`, la release `106483311b5f…` y sus respaldos en `~/dmi-integrante1` |

Se decidió **empezar con una base limpia**. Los volúmenes antiguos se conservan sin uso por si hiciera falta consultarlos.

## Publicación `dminteligente`

| Fecha | SHA | Resultado |
| --- | --- | --- |
| 16/12/2026 | `6a2f140` (rama `RamaGustavo`, versión preliminar antes del merge) | Publicada con base limpia. Desde fuera del VPS: `/`, `/directorio`, `/asistente`, `/admin/asistente` y la ruta profunda `/directorio/medico/1` con 200; `/api/salud` disponible; login del administrador 200; asistente simulado y emergencia detectada; panel del asistente con 500/día y 15/min, Gemini encendido sin claves y 404 reglas del filtro. La API (38080) no responde desde fuera y PostgreSQL no tiene puertos publicados. Imágenes etiquetadas `dminteligente-backend:6a2f140…` y `dminteligente-frontend:6a2f140…` |
| 17/12/2026 | `410a9a9` (merge final en `main`, tras los PR #40 a #43) | Actualización sobre la misma base, con respaldo previo en `~/dminteligente/backups/0e5ba7c…-20261218T021204Z` (antes estuvo `0e5ba7c` unas horas; entre ambos SHA solo cambian documentos y `ci.yml`). Desde fuera del VPS: `/`, `/directorio`, `/asistente`, `/admin/asistente` y la ruta profunda `/directorio/medico/1` con 200; login de administrador, paciente y médico 200 (el médico de prueba quedó con CMP verificado y perfil aprobado) y la cuenta de demostración rechazada (401). Asistente: visita sin Gemini (`motor_local` Cardiología y solo lo aprendido), paciente con Gemini (`llm` Dermatología, luego `memoria` y `memoria_semantica` sin cuota) y médico con fuentes `https`. Casos E-01 a E-12 de la matriz aprobados. La API (38080) no responde desde fuera y PostgreSQL sigue sin puertos publicados |

La publicación es por HTTP en `http://<ip-del-vps>:8090`, **sin HTTPS**.

## Túnel SSH (opcional)

[abrir-vps.bat](../../abrir-vps.bat) sigue sirviendo para entrar sin exponer la API: reenvía `127.0.0.1:25174` a la SPA (8090 del VPS) y `127.0.0.1:28082` a la API (38080, solo loopback), por ejemplo para abrir Swagger en `http://127.0.0.1:28082/swagger-ui/index.html`. Necesita PowerShell 7, Plink y la referencia privada `VPS.md`. Con `/verificar` comprueba la conexión y cierra el túnel sin abrir el navegador.

## Antecedente: ensayo del 26/11/2026

Versión `106483311b5f8a629a18fbde516f0eea07ba7a76`, proyecto Compose `dmi-integrante1-uni`, perfil `prod` y triage `simulado`. La SPA (15173) y la API (38080) estaban solo en el loopback y se probaron por túnel SSH:

- **Dentro del VPS:** `/salud` 200, ruta profunda de la SPA 200 y `/api/api/v1/directorio/medicos` 200 a través de nginx.
- **Por túnel desde Windows:** suite HTTP y tres recorridos de Chromium aprobados (flujo, Swagger Authorize y paneles a 375 px). Se registró el médico #2 y la reseña #3, con promedio 5,0. Las 12 solicitudes filtradas tardaron entre 255,1 y 628,1 ms (p50 457,9 ms).
- **Respaldo:** dump y fotos en `~/dmi-integrante1/backups/106483311b5f…-20261127T005601Z/`. Tras recrear los contenedores se comprobaron otra vez la ruta profunda, los identificadores y el SHA-256 de la foto.
- **PostgreSQL** sin puertos publicados (`PortBindings` vacío).

En esa fecha se esperaba una URL HTTPS de la UNI; quedó reemplazada por la publicación HTTP en el puerto 8090.
