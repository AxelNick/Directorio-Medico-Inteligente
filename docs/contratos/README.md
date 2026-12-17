# Contratos de integración frontend–backend

Esta carpeta es la **ubicación compartida** de los contratos de la API. Cada contrato indica su estado, historia de usuario, ruta, autorización, petición, respuesta y casos de error. El [WBS](../wbs.md) define alcance y sprint; estos archivos concretan la interfaz para que frontend y backend trabajen alineados. El estado verificable de las 22 historias se registra en [seguimiento de historias](../qa/seguimiento-historias.md).

| Contrato | Historia | Estado |
| --- | --- | --- |
| [Auditoría v1](auditoria-v1.md) | US-ADM-04, Sprint 1 | Implementado en backend (AOP, persistencia y `GET /admin/auditoria`) y consumido por el panel admin. |
| [Integración Sprint 2 v1](sprint2-v1.md) | US-MED-01 a 05, US-ADM-01 y US-ADM-03 | Implementado en backend y frontend: registro, login, `/auth/me`, perfil (con `estadoPerfil` y `contacto`), centros y catálogo. |
| [Registro de paciente v1](registro-paciente-v1.md) | Extensión funcional de acceso paciente | Frontend y backend implementados; probado contra PostgreSQL local con Hibernate y `DatosIniciales`. |
| [Cliente del paciente v1](cliente-paciente-v1.md) | US-PAC-01 a 07 (Sprints 3 a 5) | Implementado e integrado entre backend y frontend, incluidos `estadoPerfil` y `contacto` público. |

Las tareas pendientes de auditoría están en [Sprint 1 backend](SPRINT_1_BACKEND.md). El frontend refleja ese contrato en [su tipo TypeScript](../../frontend/src/data/audit.ts); `/demo/auditoria` usa datos ficticios solo en desarrollo. [Sprint 2](sprint2-v1.md) documenta además las **cuentas de prueba locales** de médico, administrador y paciente, y el cambio al cliente HTTP. La persistencia del [registro de paciente](registro-paciente-v1.md) se verificó en PostgreSQL local. Las cuentas de prueba no son credenciales del backend.
