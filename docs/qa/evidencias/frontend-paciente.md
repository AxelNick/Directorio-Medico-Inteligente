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

## Pendiente de registrar

- Resultado de `npm run test` y `npm run build` en `main` tras el PR #32.
- Prueba con la API real de guardar contacto válido e inválido y de la vuelta a revisión del perfil.
- Salida de `npm audit --omit=dev` (tarea 6).
- Capturas de las pantallas con la API real.
