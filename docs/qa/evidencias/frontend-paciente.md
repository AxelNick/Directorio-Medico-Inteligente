# Evidencia del frontend del paciente y del médico (Axel)

Código en `frontend/`. Los comandos se ejecutan desde esa carpeta.

## Qué cubre cada historia

| Historia | PR en `main` | Dónde está | Cómo se comprueba |
| --- | --- | --- | --- |
| US-PAC-03 | #8 (`b0d2a9d`), #22 (`d3dfe80`) | `DirectoryPage`, `DoctorSearchFilters`, `LandingPage` | `npm run test:demo` (búsqueda con filtros combinados y paginación) |
| US-PAC-04 | #8, #24 (`fff3417`) | `DoctorDetailPage` | `npm run test:demo` (ficha con centros y contacto) |
| US-PAC-01, US-PAC-02, US-PAC-05 | #8 | `AsistentePage`, `components/asistente/` | `npm run test:demo` (orientación, emergencia, caída del servicio) y `TriageFallback.test.tsx` |
| US-PAC-06 | #8 | `components/resenas/ReviewForm.tsx` | `npm run test:demo` y `ReviewForm.test.tsx`, `StarRating.test.tsx` |
| US-PAC-07 | #8 | filtro de calificación mínima del directorio | `npm run test:demo` |
| US-MED-02 | #24, #34 | `DoctorPage`, `components/medico/ProfileStatus.tsx`, `data/contact.ts` | `npm run test:demo`, `contact.test.ts` |
| US-QA-01 | #23 (`749e56e`), #32 (`90e9c7f`) | `src/**/*.test.ts(x)`, `vitest.config.ts` | `npm run test` |

## Comandos

```
npm ci
npm run test        # Vitest + Testing Library
npm run test:demo   # contratos HTTP y reglas del modo demo, sin red
npm run build
npm run dev:api     # contra el backend real
```

## Verificación sobre `main` (17/12/2026)

Tras los PR #32, #34, #36 y #37, en `frontend/` con `npm ci`:

| Comando | Resultado |
| --- | --- |
| `npm audit --omit=dev` | 0 vulnerabilidades (`npm ci` también reporta 0) |
| `npm run test` | 7 archivos, 41 pruebas aprobadas |
| `npm run build` | `tsc --noEmit` y `vite build` correctos (Vite 7.3.8, 84 módulos) |
| `npm run test:demo` | Aprobado, sin red real |
| `npm run test:browser` | No ejecutado: Playwright no tenía el navegador instalado (`npx playwright install`) y la prueba necesita la API real en marcha |

Dependencias relevantes: `react-router-dom` 7.18.8, `vite` 7.3.8, `vitest` 5.1.2.

## Contacto público con la API real (17/12/2026)

Prueba manual de Axel con el backend en el perfil `local` y `npm run dev:api`, con un médico de prueba aprobado. Los casos 1 y 3 tienen captura; los demás son reporte de la prueba.

| # | Acción en `/medico` | Resultado |
| --- | --- | --- |
| 1 | Contacto `+51 1 555 0100` y guardar | Guarda con «Perfil guardado correctamente» ([captura](contacto-guardado.png)) |
| 2 | Contacto `consultorio@clinica.pe` y guardar | Guarda |
| 3 | Contacto `Consultorio piso 3` y guardar | No guarda; muestra «El contacto debe ser un teléfono o un correo válido.» ([captura](contacto-invalido.png)) |
| 4 | Contacto vacío y guardar | Guarda |
| 5 | Cambiar el nombre y guardar | Aviso de que el perfil volvió a revisión; insignia «Pendiente de revisión» |

Panel del administrador con el médico de prueba en «Pendiente de revisión»: [captura](moderacion-medico-pendiente.png).

## B-05 con la API real (17/12/2026)

Prueba manual de Axel con el perfil `local`: [captura](b05-fallback-cardiologia.png) del fallback con Cardiología y el botón «Buscar manualmente».

## Pendiente de registrar

- Capturas de los casos 2, 4 y 5 del contacto (correo, vacío y vuelta a revisión).
