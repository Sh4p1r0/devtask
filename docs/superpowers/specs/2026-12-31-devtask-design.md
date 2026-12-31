# DevTask — Documento de diseño

- **Fecha:** 2026-12-31
- **Estado:** Actualizado tras revisión técnica; pendiente de autorización para iniciar la Fase 1.
- **Alcance:** Diseño inicial de la aplicación Full Stack DevTask.

## 1. Intención y por qué

DevTask es una aplicación Full Stack para que una persona organice sus proyectos y tareas. Cada usuario entra con su cuenta, crea proyectos propios, gestiona sus tareas en listas y en un tablero Kanban, y consulta un dashboard con el estado de su trabajo.

El proyecto también sirve como aplicación de práctica Full Stack con Java 21, Spring Boot, PostgreSQL y Angular, manteniendo una arquitectura clara, segura y fácil de levantar en local sin Docker ni servicios en la nube.

## 2. Objetivos, no objetivos y anti-objetivos

### Objetivos

- Registro e inicio de sesión con contraseña cifrada mediante BCrypt y autenticación JWT emitida y validada con los componentes estándar de Spring Security OAuth2 Resource Server y Nimbus.
- Perfil público del usuario autenticado mediante `GET /api/v1/auth/me`, sin exponer contraseñas ni hashes.
- CRUD de proyectos y tareas, aislado por usuario: cada usuario solo puede ver y modificar sus propios datos.
- API REST documentada y consumida por una SPA Angular.
- Tablero Kanban con estados `TODO`, `IN_PROGRESS` y `DONE`.
- Dashboard con métricas de proyectos y tareas del usuario autenticado.
- Backend organizado por capas y frontend organizado por funcionalidades.
- Ejecución local con PostgreSQL, Maven Wrapper y Angular CLI.

### No objetivos de la primera versión

- Colaboración entre usuarios, invitaciones, roles o permisos por proyecto.
- Refresh token, revocación de sesiones o autenticación con terceros.
- Verificación de email y recuperación de contraseña.
- Adjuntos, comentarios, etiquetas, subtareas o historial de actividad.
- Columnas Kanban configurables o reordenación manual persistente dentro de una columna.
- Aplicación móvil, notificaciones en tiempo real, WebSockets.
- Despliegue en producción, CI/CD o infraestructura en la nube.

### Anti-objetivos

- Exponer datos de un usuario a otro usuario autenticado.
- Guardar contraseñas en texto plano o devolver hashes en respuestas.
- Versionar secretos, credenciales o archivos `.env` en el repositorio.
- Usar Docker, AWS, MongoDB o microservicios.
- Ejecutar commits o push automáticamente: los realiza el usuario manualmente.

## 3. Restricciones

- **Backend:** Java 21, Spring Boot 4.2.1 como referencia, Spring Security, Spring Security OAuth2 Resource Server, Nimbus JOSE + JWT mediante las dependencias gestionadas por el BOM de Spring Boot, Spring Data JPA, Hibernate, Springdoc OpenAPI 3.3.1 como referencia, Spring Boot Actuator, validación, Flyway (`flyway-core` y `flyway-database-postgresql`; ambas obligatorias para PostgreSQL y gestionadas por el BOM de Spring Boot) y Maven Wrapper.
- **Frontend:** Angular 22, TypeScript 6.0.x, HTML y CSS, con una versión de Node.js compatible con Angular 22. Angular CDK se incorporará únicamente al implementar el drag and drop del Kanban.
- **Base de datos:** PostgreSQL 18.
- **Construcción del backend:** Maven Wrapper (`mvnw` / `mvnw.cmd`), sin dependencia de una instalación global de Maven.
- **Repositorio:** monorepo con `backend/` y `frontend/` dentro del repositorio actual.
- **Sin Docker:** las pruebas de integración usan la base PostgreSQL local `devtask_test` exclusivamente para pruebas, no Testcontainers.
- **Seguridad:** secretos por variables de entorno; nunca en el repositorio.
- **Commits y push:** responsabilidad exclusiva del usuario.
- **Versiones:** Spring Boot 4.2.1 y springdoc-openapi 3.3.1 son las versiones de referencia, verificadas en Maven Central. Spring Boot 4.2.1 exige Java 17 o superior y admite hasta Java 27, por lo que Java 21 es compatible. El resto de dependencias backend se gestionan con el BOM de Spring Boot 4.2.1 (Flyway 12.11.0 y PostgreSQL Driver 42.7.15 incluidos; `flyway-core` y `flyway-database-postgresql` comparten versión) y no se actualizan sin necesidad. La Fase 4 verifica la compilación y las pruebas reales con Java 21.

### 3.1 Entorno detectado y versiones recomendadas

Versiones detectadas localmente el 2026-12-31 con `node --version`, `npm --version`, `ng version`, `npm list -g --depth=0` y `java -version`:

| Componente | Versión instalada detectada | Recomendación / compatibilidad | Estado |
|---|---|---|---|
| Node.js | v24.24.0 | Angular CLI 22.3.1 declara `engines.node`: `^22.22.3 \|\| ^24.15.0 \|\| >=26.0.0` | Compatible; cumple el rango |
| npm | 11.21.3 | Angular CLI 22.3.1 declara `engines.npm`: `^6.11.0 \|\| ^7.5.6 \|\| >=8.0.0` | Compatible; cumple el rango |
| Angular CLI | 22.3.1 global (`@angular/cli@22.3.1`, comprobada con `ng version`) | Se usa la CLI instalada; Angular 22 es la versión objetivo. `latest` en npm es 22.3.2; no se actualiza sin necesidad | Instalada y verificada |
| Angular (framework) | No instalado todavía; se generará en la Fase 9 | Paquetes Angular 22 resueltos por `ng new` (última 22.x publicada: `@angular/core` 22.3.4); no se afirma que estén instalados | Pendiente de Fase 9 |
| TypeScript | No instalado globalmente (`npm list -g` solo muestra `@angular/cli@22.3.1`) | Angular 22 requiere TypeScript 6.0.x: peerDependency `>=6.0 <6.1` de `@angular/compiler-cli` 22.x; se instalará como dependencia local en la Fase 9 | Pendiente de Fase 9 |
| Java | 21.0.12.1 LTS | Spring Boot 4.2.1 requiere Java 17 o superior y admite hasta Java 27 | Compatible |
| Spring Boot / springdoc-openapi | No instalados todavía; se configuran en la Fase 4 | Referencias verificadas en Maven Central: Spring Boot 4.2.1 y springdoc-openapi 3.3.1 (este declara Spring Boot 4.2.0 como parent). La Fase 4 verificará compilación y pruebas con Java 21 | Pendiente de Fase 4 |

La Fase 1 repite las comprobaciones locales y documenta en `docs/setup.md` las versiones detectadas separadas de las recomendadas. Si alguna comprobación local no se pudiera realizar en la Fase 1, se indicaría como pendiente de esa fase; las versiones de la tabla son las verificadas actualmente. No se afirma que Angular 22 ni TypeScript estén instalados antes de la Fase 9.

## 4. Enfoques considerados

| Decisión | Alternativas | Elección y motivo |
|---|---|---|
| Estructura del sistema | Monolito modular por capas; microservicios | **Monolito modular por capas.** Microservicios quedan descartados por reglas y por complejidad innecesaria. |
| Repositorio | Monorepo `backend/` + `frontend/`; dos repositorios separados | **Monorepo.** El repositorio ya existe y se simplifica la coordinación del contrato API y la documentación. |
| Frontend | Angular standalone + Signals; NgModules | **Standalone + Signals.** Es el enfoque actual de Angular y reduce ceremonia. |
| Propiedad de proyectos | Solo propietario; propietario + miembros | **Solo propietario.** El usuario eligió el MVP simple; se podrá añadir `project_members` más adelante. |
| Sesión JWT | Spring Security OAuth2 Resource Server + Nimbus (`JwtEncoder`/`JwtDecoder`); filtro JWT propio | **Componentes estándar de Spring Security.** Se aprovechan `JwtEncoder` y `JwtDecoder` para emitir y validar tokens sin implementar un filtro JWT completo. |
| Duración de sesión | Solo access token; access + refresh token | **Solo access token.** El usuario eligió la opción simple para el MVP. |
| Migraciones | Flyway; `ddl-auto=update` | **Flyway** con `ddl-auto=validate` para versionar el esquema. |
| Estado del frontend | Signals + servicios; NgRx | **Signals + servicios.** NgRx es innecesario para este alcance. |

## 5. Arquitectura

### 5.1 Visión general

```text
Angular SPA (http://localhost:4200)
        │  HTTP/JSON + Authorization: Bearer <JWT>
        ▼
Spring Boot API REST (http://localhost:8080/api/v1)
  Controller → Service → Repository → PostgreSQL
        │
        ├── Spring Security OAuth2 Resource Server
        │     ├── JwtEncoder (emisión en login)
        │     └── JwtDecoder (validación estándar de Bearer)
        ├── Flyway (migraciones)
        └── Actuator (solo health, sin detalles sensibles)
```

- El frontend consume la API mediante `HttpClient`; en desarrollo se recomienda un proxy de Angular hacia `http://localhost:8080`, además de CORS restringido al origen de Angular.
- Spring Security es stateless: no hay sesión HTTP ni `JSESSIONID`. La autenticación de peticiones protegidas se delega en el soporte OAuth2 Resource Server de Spring Security.
- La capa `service` comprueba la propiedad de cada recurso antes de leerlo o modificarlo.
- Los DTOs separan la API de las entidades JPA.
- El perfil del usuario se obtiene con `GET /api/v1/auth/me`; el login no devuelve el perfil.

### 5.2 Backend por capas

Paquete base: `com.devtask`.

| Paquete | Responsabilidad |
|---|---|
| `config` | `SecurityFilterChain`, CORS, configuración OAuth2 Resource Server, beans `JwtEncoder`/`JwtDecoder`, OpenAPI/Swagger y configuración general. |
| `controller` | Endpoints REST y códigos HTTP. |
| `service` | Reglas de negocio, autorización por propietario, transacciones. |
| `repository` | Repositorios Spring Data JPA. |
| `entity` | Entidades JPA. |
| `dto` | DTOs de petición y respuesta con validaciones. |
| `mapper` | Conversión entidad ↔ DTO. |
| `security` | Servicio de emisión de tokens con `JwtEncoder`, `CustomUserDetailsService`, `AuthenticationEntryPoint` y `AccessDeniedHandler`. No se implementa un filtro JWT completo propio. |
| `exception` | Excepciones propias y manejo global de errores. |

### 5.3 Frontend por funcionalidades

- `core/`: configuración de la app, servicio de autenticación y sesión, interceptor HTTP funcional, guard de rutas y cliente API.
- `shared/`: componentes reutilizables, pipes y estilos compartidos.
- `features/auth/`: login y registro; carga del perfil con `/auth/me`.
- `features/projects/`: listado, detalle, creación, edición y borrado de proyectos.
- `features/tasks/`: gestión de tareas dentro de un proyecto.
- `features/kanban/`: tablero con columnas por estado y arrastrar/soltar.
- `features/dashboard/`: resumen y métricas.

Rutas previstas:

- `/login`, `/register`
- `/projects`, `/projects/:projectId`
- `/projects/:projectId/kanban`
- `/dashboard`

Rutas protegidas con `CanActivateFn`; carga diferida por funcionalidad. Estado local con Signals; no se añade NgRx.

## 6. Modelo de datos

Bases de datos: `devtask` (desarrollo) y `devtask_test` (exclusivamente pruebas). Motor PostgreSQL 18.

### 6.1 Relaciones

- Un usuario es propietario de muchos proyectos (`users 1 — N projects`).
- Un proyecto contiene muchas tareas (`projects 1 — N tasks`).
- Cada tarea pertenece a un proyecto y, a través de él, a un propietario.
- En el MVP no existen miembros ni asignación de tareas a otros usuarios.

### 6.2 Tablas

**`users`**

| Columna | Tipo | Restricciones |
|---|---|---|
| `id` | UUID | PK |
| `name` | varchar(100) | NOT NULL |
| `email` | varchar(255) | NOT NULL; índice único funcional sobre `lower(email)`; la aplicación normaliza a minúsculas y recorta espacios |
| `password_hash` | varchar(255) | NOT NULL |
| `created_at` | timestamptz | NOT NULL |
| `updated_at` | timestamptz | NOT NULL |

**`projects`**

| Columna | Tipo | Restricciones |
|---|---|---|
| `id` | UUID | PK |
| `name` | varchar(120) | NOT NULL |
| `description` | text | NULL |
| `owner_id` | UUID | NOT NULL, FK → `users.id` |
| `created_at` | timestamptz | NOT NULL |
| `updated_at` | timestamptz | NOT NULL |

Índice en `owner_id`.

**`tasks`**

| Columna | Tipo | Restricciones |
|---|---|---|
| `id` | UUID | PK |
| `title` | varchar(160) | NOT NULL |
| `description` | text | NULL |
| `status` | varchar(20) | NOT NULL, por defecto `TODO`, `CHECK (status IN ('TODO','IN_PROGRESS','DONE'))` |
| `priority` | varchar(20) | NOT NULL, por defecto `MEDIUM`, `CHECK (priority IN ('LOW','MEDIUM','HIGH'))` |
| `due_date` | date | NULL |
| `project_id` | UUID | NOT NULL, FK → `projects.id` `ON DELETE CASCADE` |
| `created_at` | timestamptz | NOT NULL |
| `updated_at` | timestamptz | NOT NULL |

Índices en `project_id` y `(project_id, status)`.

### 6.3 Convenciones

- IDs UUID generados por la aplicación.
- Fechas y horas de auditoría en UTC (`timestamptz`); `due_date` es una fecha sin hora.
- Enums almacenados como texto en mayúsculas, validados en aplicación y reforzados con restricciones `CHECK` en PostgreSQL.
- `users.email` se normaliza de forma consistente en registro y login: `trim` y minúsculas. La base de datos refuerza la unicidad con un índice único funcional sobre `lower(email)`.
- Las migraciones viven en `backend/src/main/resources/db/migration/` y se versionan con Flyway. `V1__init_schema.sql` se crea en la Fase 4, después de generar el proyecto backend, para evitar que el scaffolding sobrescriba archivos de migración.
- Hibernate usa `ddl-auto=validate`.

### 6.4 Borrado en cascada de proyectos

- El mecanismo principal es la clave foránea `tasks.project_id` con `ON DELETE CASCADE` en PostgreSQL.
- El servicio verifica que el proyecto pertenece al usuario autenticado y después elimina el proyecto con `projectRepository.delete(project)`.
- Las entidades JPA no definen un borrado en cascada adicional sobre tareas (`cascade = REMOVE` u `orphanRemoval`) para no duplicar el borrado con operaciones independientes de JPA y SQL.
- Una prueba de integración en la Fase 8 debe confirmar que, al eliminar un proyecto, también desaparecen sus tareas.

## 7. Autenticación y autorización

### 7.1 Registro

- `POST /api/v1/auth/register`
- Cuerpo: `name`, `email` y `password`.
- Validaciones: nombre 2–100 caracteres; email válido y máximo 255; contraseña 8–64 caracteres y, además, máximo 72 bytes en UTF-8.
- Si la contraseña supera 72 bytes en UTF-8, se rechaza con `400`; no se permite truncamiento silencioso.
- El email se normaliza con `trim` y minúsculas antes de comprobar duplicados y de guardar.
- Contraseña cifrada con `BCryptPasswordEncoder` (strength 12).
- Respuesta `201` con `UserResponse` (`id`, `name`, `email`, `createdAt`); nunca se devuelve `password_hash`.
- Email duplicado: `409 Conflict`, incluyendo duplicados que solo difieran en mayúsculas o espacios; una violación de unicidad en base de datos también se traduce en `409`.

### 7.2 Login y JWT

- `POST /api/v1/auth/login` con `email` y `password`; el email se normaliza igual que en el registro.
- Respuesta `200` con `accessToken`, `tokenType: "Bearer"` y `expiresIn` en segundos. El perfil se consulta después con `GET /api/v1/auth/me`.
- Emisión y validación con componentes estándar de Spring Security:
  - `JwtEncoder` (`NimbusJwtEncoder`) para emitir el token en el login.
  - `JwtDecoder` (`NimbusJwtDecoder` con clave HMAC y algoritmo HS256) para validar los tokens Bearer.
  - Spring Security OAuth2 Resource Server procesa el header `Authorization: Bearer` y valida firma, expiración, emisor y formato mediante su infraestructura estándar. No se implementa un filtro JWT completo propio.
- Algoritmo: HMAC-SHA256.
- Secreto: `JWT_SECRET` por variable de entorno, mínimo 32 bytes aleatorios; la aplicación falla al arrancar si falta o no cumple el mínimo. No existe valor por defecto.
- Claims: `sub` = UUID del usuario, `email`, `iss = devtask`, `iat`, `exp`. El `JwtDecoder` valida el emisor `devtask`.
- Expiración configurable con `JWT_EXPIRATION_MINUTES`; valor por defecto 60 minutos.
- Sin refresh token. Al expirar, el frontend limpia la sesión y redirige a login.
- Credenciales incorrectas: `401` con mensaje genérico, sin revelar si el email existe.
- El `SecurityContext` contiene la autenticación basada en el JWT; los servicios obtienen el UUID del usuario desde el claim `sub` del token autenticado.
- En el MVP el frontend guarda el access token en `sessionStorage`; se limpia al cerrar la pestaña y al recibir `401` en una petición protegida. Es una decisión de compromiso documentada en la sección de riesgos.

### 7.3 Perfil del usuario autenticado

- `GET /api/v1/auth/me` requiere JWT válido.
- Obtiene el UUID del usuario desde el claim `sub` del JWT autenticado y carga el usuario.
- Respuesta `200` con `UserResponse`:
  - `id`
  - `name`
  - `email`
  - `createdAt`
- No devuelve contraseña, hash ni datos internos.
- Sin token, con token inválido o expirado: `401`.
- Si el usuario del token ya no existe: `401`.
- El frontend llama a `/auth/me` después del login y al restaurar una sesión almacenada en `sessionStorage`.

### 7.4 Seguridad de rutas

- Configuración de seguridad inicial desde la Fase 4:
  - **Stateless:** `SessionCreationPolicy.STATELESS`, sin sesión HTTP ni `JSESSIONID`.
  - **`formLogin` deshabilitado.**
  - **`httpBasic` deshabilitado.**
  - **CSRF deshabilitado** por ser una API stateless basada en `Authorization: Bearer`, sin cookies de sesión.
  - **Rutas públicas:** `POST /api/v1/auth/register`, `POST /api/v1/auth/login` y `GET /actuator/health`.
  - **Swagger/OpenAPI** (`/v3/api-docs/**`, `/swagger-ui/**`, `/swagger-ui.html`): pública únicamente con el perfil de desarrollo.
  - **Resto de la API:** protegida; requiere autenticación.
  - **`AuthenticationEntryPoint`:** devuelve `401 Unauthorized` con el JSON de error común cuando falta el token o es inválido o expirado.
  - **`AccessDeniedHandler`:** devuelve `403 Forbidden` con el JSON de error común cuando el usuario está autenticado pero no tiene autorización suficiente.
- La Fase 6 completa la configuración JWT con OAuth2 Resource Server: todo lo demás bajo `/api/**` requiere un JWT válido, manteniendo la política stateless, `formLogin` y `httpBasic` deshabilitados, CSRF deshabilitado y las respuestas JSON homogéneas de `401` y `403`.
- Actuator expone únicamente `health`, con `management.endpoint.health.show-details=never`; no se exponen `env`, `beans`, `configprops`, `info` ni otros endpoints.
- CORS permitido solo para los orígenes configurados en `CORS_ALLOWED_ORIGINS`.
- Los recursos ajenos o inexistentes se resuelven en la capa `service` y devuelven `404 Not Found`.

### 7.5 Autorización por propietario

- Toda consulta de proyectos filtra por `owner_id` del usuario autenticado.
- Para tareas, se comprueba que el proyecto asociado pertenezca al usuario autenticado.
- Si el recurso no existe o pertenece a otro usuario, se responde `404 Not Found` para no revelar su existencia.
- La autorización se aplica en la capa `service`, no solo en el controlador.

## 8. API REST

Base: `/api/v1`. Formato: JSON.

| Método | Ruta | Descripción | Éxito |
|---|---|---|---|
| POST | `/auth/register` | Registrar usuario | `201` |
| POST | `/auth/login` | Iniciar sesión | `200` |
| GET | `/auth/me` | Perfil público del usuario autenticado | `200` |
| GET | `/projects` | Listar proyectos propios (paginado) | `200` |
| POST | `/projects` | Crear proyecto | `201` |
| GET | `/projects/{id}` | Obtener proyecto propio | `200` |
| PUT | `/projects/{id}` | Actualizar proyecto propio | `200` |
| DELETE | `/projects/{id}` | Borrar proyecto propio y, por `ON DELETE CASCADE`, sus tareas | `204` |
| GET | `/projects/{projectId}/tasks` | Listar tareas del proyecto (paginado; filtros opcionales `status`, `priority`) | `200` |
| POST | `/projects/{projectId}/tasks` | Crear tarea | `201` |
| GET | `/tasks/{id}` | Obtener tarea propia | `200` |
| PUT | `/tasks/{id}` | Actualizar título, descripción, prioridad o fecha | `200` |
| PATCH | `/tasks/{id}/status` | Cambiar estado de la tarea | `200` |
| DELETE | `/tasks/{id}` | Borrar tarea propia | `204` |
| GET | `/dashboard/summary` | Métricas del usuario autenticado | `200` |

### 8.1 DTOs concretos

| DTO | Campos |
|---|---|
| `RegisterRequest` | `name`, `email`, `password` |
| `UserResponse` | `id`, `name`, `email`, `createdAt` |
| `LoginRequest` | `email`, `password` |
| `AuthResponse` | `accessToken`, `tokenType`, `expiresIn` |
| `ProjectRequest` | `name`, `description` |
| `ProjectResponse` | `id`, `name`, `description`, `createdAt`, `updatedAt` |
| `TaskRequest` | `title`, `description`, `priority`, `dueDate` |
| `TaskStatusRequest` | `status` |
| `TaskResponse` | `id`, `title`, `description`, `status`, `priority`, `dueDate`, `projectId`, `createdAt`, `updatedAt` |
| `PageResponse<T>` | `content`, `page`, `size`, `totalElements`, `totalPages` |
| `DashboardSummaryResponse` | `totalProjects`, `totalTasks`, `todoTasks`, `inProgressTasks`, `doneTasks`, `lowPriorityTasks`, `mediumPriorityTasks`, `highPriorityTasks`, `overdueTasks`, `dueSoonTasks` |

- `GET /projects` devuelve `PageResponse<ProjectResponse>`.
- `GET /projects/{projectId}/tasks` devuelve `PageResponse<TaskResponse>`.
- `TaskRequest` no incluye `status`: al crear, la tarea nace en `TODO`; el estado solo se modifica con `PATCH /tasks/{id}/status`.
- `description` y `dueDate` pueden ser `null`; `dueDate` usa formato ISO-8601 `YYYY-MM-DD`.

### 8.2 Validaciones y reglas

- Proyecto: nombre 2–120 caracteres; descripción máximo 2000.
- Tarea: título 2–160 caracteres; descripción máximo 4000.
- `status`: `TODO`, `IN_PROGRESS`, `DONE`. Cualquier transición entre estados es válida.
- `priority`: `LOW`, `MEDIUM`, `HIGH`.
- Listados paginados:
  - `page`: entero desde 0; por defecto 0.
  - `size`: entero entre 1 y 100; por defecto 20.
  - `sort`: lista blanca de campos; cualquier campo o dirección no permitidos responden `400`.
- Campos de ordenación permitidos:
  - Proyectos: `name`, `createdAt`, `updatedAt`; por defecto `updatedAt,desc`.
  - Tareas: `title`, `dueDate`, `priority`, `status`, `createdAt`, `updatedAt`; por defecto `updatedAt,desc`.
- Filtros de tareas: `status` y `priority` opcionales; valores desconocidos responden `400`.
- UUID inválido en la ruta: `400`.
- Cuerpo inválido, JSON mal formado o campos JSON desconocidos: `400`. La aplicación configura Jackson para rechazar propiedades desconocidas (`FAIL_ON_UNKNOWN_PROPERTIES`).
- Errores de validación por campo incluidos en `fieldErrors`.

### 8.3 Formato de error

Todos los errores, incluidos `401` y `403` de seguridad, usan un JSON homogéneo con `timestamp`, `status`, `error`, `message`, `path` y, cuando aplique, `fieldErrors` con el campo y el motivo. No se exponen trazas ni detalles internos. `401` se usa para autenticación ausente o inválida; `403` para autorización insuficiente de un usuario autenticado; `404` para recursos ajenos o inexistentes desde los servicios.

### 8.4 Resumen del dashboard y política de fechas

`GET /api/v1/dashboard/summary` devuelve:

- `totalProjects`: número total de proyectos propios.
- `totalTasks`: número total de tareas propias.
- `todoTasks`, `inProgressTasks`, `doneTasks`: conteo de tareas propias por estado.
- `lowPriorityTasks`, `mediumPriorityTasks`, `highPriorityTasks`: conteo de tareas propias por prioridad.
- `overdueTasks`: tareas propias con estado distinto de `DONE` y `due_date` anterior a la fecha actual UTC.
- `dueSoonTasks`: tareas propias con estado distinto de `DONE` y `due_date` entre la fecha actual UTC y esa fecha más 7 días, ambos inclusive.

**Política de zona horaria:** las fechas de auditoría se almacenan y comparan en UTC. El “día actual” para vencimientos y próximos vencimientos se calcula como `LocalDate.now(ZoneOffset.UTC)`. No se mezclan fechas locales del navegador con fechas UTC.

## 9. Configuración y secretos

Variables de entorno previstas:

| Variable | Uso |
|---|---|
| `DB_URL` | URL JDBC de PostgreSQL |
| `DB_USERNAME` | Usuario de la base de datos |
| `DB_PASSWORD` | Contraseña de la base de datos |
| `JWT_SECRET` | Secreto HMAC de al menos 32 bytes aleatorios; obligatorio, sin valor por defecto |
| `JWT_EXPIRATION_MINUTES` | Duración del access token; por defecto 60 |
| `CORS_ALLOWED_ORIGINS` | Orígenes permitidos; en desarrollo `http://localhost:4200` |

- `.gitignore` en la raíz debe excluir `.env`, `application-local.yml`, `backend/target/`, `frontend/node_modules/`, `frontend/dist/`, `frontend/.angular/`, `.idea/`, `.vscode/` y archivos del sistema.
- No se versionan credenciales ni secretos reales.
- En desarrollo las variables se configuran en la terminal o en el IDE.
- El perfil `test` usa `application-test.yml` y apunta exclusivamente a `devtask_test`.

## 10. Estrategia de pruebas

- **Backend:** JUnit 5, Mockito, MockMvc y Spring Boot Test. Pruebas unitarias de servicios y pruebas de integración de endpoints. Se usa la base PostgreSQL local `devtask_test`, sin Docker ni Testcontainers.
- **Aislamiento de pruebas backend:**
  - Perfil `test` con `application-test.yml` apuntando exclusivamente a `devtask_test`.
  - Una comprobación de arranque de pruebas debe fallar si la URL no corresponde a `devtask_test`, para evitar usar `devtask` accidentalmente.
  - Pruebas que no necesitan persistencia fuera de la transacción usan rollback transaccional.
  - Pruebas que necesitan persistencia real (por ejemplo, cascada o restricciones de base de datos) usan limpieza explícita entre pruebas en orden compatible con las claves foráneas.
  - Se desactiva la ejecución paralela de pruebas que comparten la misma base.
  - Las migraciones Flyway se aplican también en `devtask_test`.
- **Frontend:** pruebas unitarias con el runner que genere Angular CLI 22 para servicios, interceptor, guard, formularios y Kanban, distribuidas en las fases 9, 10 y 11. La Fase 13 amplía cobertura y regresión, no es la primera vez que se escriben estas pruebas.
- **API manual:** colección Postman en `postman/`; si no se instala Postman, se usa Swagger UI o `curl` como alternativa.
- **Flujo completo:** lista de comprobación manual con backend y frontend en ejecución.
- **Casos obligatorios:** acceso a recursos de otro usuario (`404`), JWT inválido/expirado (`401`), autorización insuficiente (`403`), email duplicado con distinto formato (`409`), contraseña de más de 72 bytes en UTF-8 (`400`), campos JSON desconocidos y ordenación inválida (`400`), borrado de proyecto con tareas (cascada), transición de estado Kanban con rollback ante error y persistencia tras recargar.

## 11. Riesgos y limitaciones aceptadas

- **Riesgo XSS de `sessionStorage`:** el access token almacenado en `sessionStorage` es accesible desde JavaScript de la página; se acepta como compromiso del MVP. Se recomienda evitar inserción de HTML no confiable y no ampliar el alcance con refresh token.
- **Ausencia de refresh token:** cuando el access token expira, el usuario debe iniciar sesión de nuevo.
- **Ausencia de revocación inmediata del JWT:** el logout es solo del lado cliente; un token robado o ya emitido sigue siendo válido hasta su expiración (60 minutos por defecto).
- **Ausencia de limitación de intentos de login en el MVP:** no hay rate limiting ni bloqueo temporal de cuentas; no se amplía el alcance para añadirlo.

## 12. Lo que queda para el constructor

- Ejecutar la Fase 1: crear base de datos, rol con privilegios mínimos, verificar conexión y configurar variables de entorno locales.
- Generar el esqueleto del backend con Spring Initializr incluyendo Maven Wrapper, o añadir el wrapper antes de compilar.
- En la Fase 4, usar Spring Boot 4.2.1 y springdoc-openapi 3.3.1 como versiones de referencia compatibles con Java 21; incluir explícitamente `flyway-core` y `flyway-database-postgresql`, ambas gestionadas por el BOM de Spring Boot 4.2.1 (Flyway 12.11.0 verificado), y verificar con compilación y pruebas `spring-boot-starter-oauth2-resource-server` con Nimbus, Flyway y Springdoc OpenAPI. No actualizar otras dependencias sin necesidad ni inventar versiones.
- Crear `V1__init_schema.sql` después de generar el proyecto backend.
- Implementar el contrato OpenAPI definitivo y las pruebas descritas.
- Desarrollar backend, frontend y pruebas siguiendo el plan de `docs/superpowers/plans/2026-12-31-devtask-plan.md`.
- Los commits y push los realizará el usuario manualmente.

## 13. Decisiones operativas pendientes para la Fase 1

- Nombre y credenciales del usuario de PostgreSQL (no se guardan en el repositorio).
- Confirmar el uso de `devtask` y `devtask_test` como nombres de bases de datos.
- Decidir si se instala Postman o se documenta Swagger UI/`curl` como herramienta principal.
