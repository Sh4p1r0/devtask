# DevTask — Requisitos funcionales y no funcionales (Fase 2)

- **Fecha:** 2026-12-31
- **Alcance:** requisitos del MVP de DevTask; fase de análisis y documentación.
- **Fuentes aprobadas:**
  - `docs/superpowers/specs/2026-12-31-devtask-design.md`
  - `docs/superpowers/plans/2026-12-31-devtask-plan.md`
  - `docs/setup.md`

Este documento no define código, DDL, migraciones ni el contrato OpenAPI definitivo. La base de datos se detalla en la Fase 3 y el contrato REST completo en `docs/api.md`; la implementación comienza en la Fase 4.

## 1. Propósito, alcance y definiciones

DevTask es una aplicación Full Stack para que una persona organice sus proyectos y tareas. Cada usuario autenticado gestiona exclusivamente sus propios proyectos, sus tareas, el tablero Kanban y el dashboard de su trabajo. La API REST base es `/api/v1` y usa JSON. Las rutas protegidas usan `Authorization: Bearer <JWT>`.

### 1.1 Actores

- **Usuario no autenticado:** puede registrarse e iniciar sesión. No puede acceder a proyectos, tareas, Kanban ni dashboard.
- **Usuario autenticado:** dispone de un JWT válido y puede operar sobre sus propios recursos.
- **Usuario propietario:** usuario autenticado que es dueño del proyecto o de la tarea a través de su proyecto.

### 1.2 Definiciones y aclaraciones

| Término | Definición para el MVP |
|---|---|
| Proyecto propio | Proyecto cuyo `owner_id` corresponde al UUID `sub` del JWT autenticado. |
| Tarea propia | Tarea cuyo proyecto pertenece al usuario autenticado. |
| Tarea pendiente | Tarea con estado `TODO`. Corresponde al campo `todoTasks` del dashboard; no es la suma de `TODO` e `IN_PROGRESS`. |
| Hoy UTC | Fecha actual calculada como `LocalDate.now(ZoneOffset.UTC)`; no se usa la fecha local del navegador. |
| Tarea vencida | Tarea propia con estado distinto de `DONE` y `dueDate` anterior a hoy UTC. |
| Tarea próxima a vencer | Tarea propia con estado distinto de `DONE` y `dueDate` entre hoy UTC y hoy UTC + 7 días, ambos inclusive. |
| Recurso ajeno o inexistente | Proyecto o tarea de otro usuario, o recurso que no existe. Ambos responden `404` para no revelar su existencia. |

Aclaraciones para evitar ambigüedad:

- `403` se reserva para un usuario autenticado que carece de autoridad suficiente según `AccessDeniedHandler`; no se usa para recursos ajenos, que responden `404`.
- El cierre de sesión es de lado cliente: no existe endpoint de logout ni revocación inmediata del JWT en el MVP.
- La sincronización del Kanban con PostgreSQL se realiza mediante peticiones a la API; no hay sincronización en tiempo real ni WebSockets.
- “Tareas pendientes” en el dashboard significa `status = TODO`, según el campo aprobado `todoTasks`.

## 2. Resumen funcional y trazabilidad

| Módulo | Capacidades | Historias | Endpoints principales |
|---|---|---|---|
| Autenticación | Registro, login, logout, perfil `/auth/me`, validación de credenciales, protección de rutas | AUTH-01 a AUTH-06 | `POST /api/v1/auth/register`, `POST /api/v1/auth/login`, `GET /api/v1/auth/me` |
| Proyectos | Crear, listar propios, consultar, editar y eliminar proyectos | PRJ-01 a PRJ-05 | `/api/v1/projects`, `/api/v1/projects/{id}` |
| Tareas | Crear, listar, consultar, editar, eliminar, prioridad, fecha límite y estado | TSK-01 a TSK-08 | `/api/v1/projects/{projectId}/tasks`, `/api/v1/tasks/{id}`, `/api/v1/tasks/{id}/status` |
| Kanban | Columnas por estado, tarjetas, cambio de estado, drag and drop, persistencia y rollback | KAN-01 a KAN-06 | Vista Angular del proyecto + `PATCH /api/v1/tasks/{id}/status` |
| Dashboard | Totales, conteos por estado y prioridad, vencidas y próximas a vencer | DASH-01 a DASH-08 | `GET /api/v1/dashboard/summary` |

Reglas transversales aplicables a todas las historias: las secciones 4 (reglas de negocio), 5 (validaciones y respuestas) y 6 (requisitos no funcionales). Las historias se agrupan por módulo y no se repiten funcionalidades.

## 3. Historias de usuario

Cada historia incluye identificador, nombre, formato “Como… / Quiero… / Para…” y criterios de aceptación verificables. Los criterios usan `Dado… / Cuando… / Entonces…` cuando aporta precisión.

### 3.1 Autenticación

#### AUTH-01 — Registro de usuario

- **Como** persona que quiere usar DevTask,
- **Quiero** registrarme con nombre, email y contraseña,
- **Para** crear mi cuenta y poder iniciar sesión.

**Criterios de aceptación**

1. **Dado** que no existe una cuenta con el email normalizado, **cuando** envío `POST /api/v1/auth/register` con `name` de 2–100 caracteres, un email válido de máximo 255 caracteres y una contraseña de 8–64 caracteres y máximo 72 bytes UTF-8, **entonces** recibo `201` con `UserResponse` (`id`, `name`, `email`, `createdAt`), el email se devuelve normalizado con `trim` y minúsculas, la contraseña se guarda como hash BCrypt strength 12 y la respuesta no incluye contraseña ni hash.
2. **Dado** un usuario ya registrado, **cuando** intento registrar el mismo email variando mayúsculas o espacios, **entonces** recibo `409 Conflict` con el JSON de error homogéneo y no se crea un segundo usuario.
3. **Dado** un `name`, `email` o `password` inválido, o una contraseña que supere 72 bytes UTF-8 aunque no supere 64 caracteres, **cuando** envío el registro, **entonces** recibo `400 Bad Request` con `fieldErrors` y no se crea la cuenta ni se trunca la contraseña.
4. **Dado** un cuerpo JSON mal formado o con campos desconocidos, **cuando** envío el registro, **entonces** recibo `400 Bad Request` con el JSON de error homogéneo.

#### AUTH-02 — Inicio de sesión

- **Como** usuario registrado,
- **Quiero** iniciar sesión con mi email y contraseña,
- **Para** obtener un access token y acceder a mis proyectos y tareas.

**Criterios de aceptación**

1. **Dado** una cuenta registrada y credenciales correctas, **cuando** envío `POST /api/v1/auth/login`, **entonces** recibo `200` con `accessToken`, `tokenType: "Bearer"` y `expiresIn` en segundos; la respuesta no incluye el perfil, la contraseña ni el hash.
2. **Dado** un login correcto, **cuando** se emite el token, **entonces** está firmado con HMAC-SHA256, contiene los claims `sub` (UUID del usuario), `email`, `iss` con valor `devtask`, `iat` y `exp`, y su expiración respeta `JWT_EXPIRATION_MINUTES` (60 minutos por defecto).
3. **Dado** un email registrado con mayúsculas o espacios, **cuando** inicio sesión escribiendo el email con distinto formato de mayúsculas o espacios, **entonces** el email se normaliza con `trim` y minúsculas y el login se resuelve contra la cuenta correcta.
4. **Dado** un login exitoso en el frontend, **cuando** la API devuelve el token, **entonces** el frontend lo guarda en `sessionStorage`, consulta `GET /api/v1/auth/me` y, tras obtener el perfil, navega a `/projects`; no se crea sesión HTTP en el servidor.

#### AUTH-03 — Cierre de sesión

- **Como** usuario autenticado,
- **Quiero** cerrar sesión,
- **Para** dejar de acceder a mis datos desde la interfaz actual.

**Criterios de aceptación**

1. **Dado** un usuario con sesión iniciada en el frontend, **cuando** pulsa cerrar sesión, **entonces** se eliminan el access token y el perfil de `sessionStorage`, se navega a `/login` y las rutas protegidas dejan de ser accesibles en la interfaz.
2. **Dado** que el cierre de sesión se completó, **cuando** se intenta volver a una ruta protegida sin iniciar sesión de nuevo, **entonces** el guard redirige a `/login`.
3. **Dado** el alcance del MVP, **cuando** se cierra sesión, **entonces** no se invoca un endpoint de logout ni se revoca el token en el servidor; un token ya emitido sigue siendo válido hasta su expiración, conforme al riesgo aceptado.

#### AUTH-04 — Consulta del perfil del usuario autenticado

- **Como** usuario autenticado,
- **Quiero** obtener mi perfil público mediante `GET /api/v1/auth/me`,
- **Para** mostrar mi identidad y restaurar mi sesión sin exponer datos sensibles.

**Criterios de aceptación**

1. **Dado** un JWT válido, **cuando** envío `GET /api/v1/auth/me`, **entonces** recibo `200` con `UserResponse` (`id`, `name`, `email`, `createdAt`) del usuario del claim `sub`, sin contraseña, hash ni datos internos.
2. **Dado** que falta el token o que el token es inválido o expirado, **cuando** consulto `/api/v1/auth/me`, **entonces** recibo `401 Unauthorized` con el JSON de error homogéneo.
3. **Dado** un token válido cuyo usuario ya no existe, **cuando** consulto `/api/v1/auth/me`, **entonces** recibo `401 Unauthorized` con el JSON de error homogéneo.
4. **Dado** un login recién completado o un token almacenado al restaurar una sesión, **cuando** el frontend inicia o restaura la sesión, **entonces** llama a `GET /api/v1/auth/me`; si obtiene `200`, carga el perfil, y si obtiene `401`, limpia la sesión y redirige a `/login`.

#### AUTH-05 — Validación de credenciales

- **Como** usuario del sistema,
- **Quiero** que las credenciales incorrectas y las peticiones inválidas sean rechazadas de forma segura,
- **Para** impedir accesos no autorizados sin revelar información sobre las cuentas.

**Criterios de aceptación**

1. **Dado** un email no registrado o una contraseña incorrecta, **cuando** envío `POST /api/v1/auth/login`, **entonces** recibo `401 Unauthorized` con un mensaje genérico que no revela si el email existe, sin token y sin sesión.
2. **Dado** un cuerpo de login con campos obligatorios ausentes, email con formato inválido, tipos incorrectos o JSON mal formado, **cuando** envío el login, **entonces** recibo `400 Bad Request` con `fieldErrors` y no se emite token.
3. **Dado** un email con mayúsculas o espacios, **cuando** se valida contra la cuenta almacenada, **entonces** se aplica la misma normalización `trim` y minúsculas que en el registro antes de comparar credenciales.

#### AUTH-06 — Protección de rutas y sesión

- **Como** usuario del sistema,
- **Quiero** que las rutas de interfaz y API estén protegidas y que las sesiones inválidas se gestionen de forma coherente,
- **Para** garantizar que solo usuarios autenticados accedan a sus datos.

**Criterios de aceptación**

1. **Dado** que una petición a una ruta protegida de `/api/**` no incluye token, o el token está malformado, manipulado, expirado o tiene firma o emisor inválidos, **cuando** se procesa la petición, **entonces** `AuthenticationEntryPoint` responde `401 Unauthorized` con el JSON homogéneo, nunca `500` y sin devolver datos del recurso.
2. **Dado** un usuario no autenticado, **cuando** intenta abrir `/projects`, `/projects/:projectId`, `/projects/:projectId/kanban` o `/dashboard`, **entonces** el guard de rutas lo redirige a `/login`; `/login` y `/register` son rutas públicas.
3. **Dado** un usuario autenticado con sesión válida, **cuando** accede a una ruta protegida del frontend, **entonces** el guard permite la navegación si hay token y perfil cargado o restaurado mediante `/auth/me`.
4. **Las únicas rutas públicas de la API son** `POST /api/v1/auth/register`, `POST /api/v1/auth/login` y `GET /actuator/health`; Swagger/OpenAPI (`/v3/api-docs/**`, `/swagger-ui/**`, `/swagger-ui.html`) es público únicamente en el perfil de desarrollo; el resto requiere un JWT válido.
5. **Dado** un usuario autenticado sin autoridad suficiente, **cuando** accede a una ruta que requiere una autoridad no concedida, **entonces** `AccessDeniedHandler` responde `403 Forbidden` con el JSON homogéneo; los recursos ajenos o inexistentes continúan respondiendo `404`.
6. **Dado** el frontend, **cuando** una petición protegida recibe `401`, **entonces** se limpia la sesión y se redirige a `/login` una sola vez aunque fallen varias peticiones concurrentes; **cuando** el `401` proviene de `/auth/login` o `/auth/register`, **entonces** no se limpia la sesión ni se redirige y el error permanece disponible para el formulario.

### 3.2 Gestión de proyectos

#### PRJ-01 — Crear proyecto

- **Como** usuario autenticado,
- **Quiero** crear un proyecto con nombre y descripción,
- **Para** agrupar mis tareas bajo ese proyecto.

**Criterios de aceptación**

1. **Dado** un usuario autenticado y un cuerpo válido con `name` de 2–120 caracteres y `description` opcional o `null` de máximo 2000 caracteres, **cuando** envío `POST /api/v1/projects`, **entonces** recibo `201` con `ProjectResponse` (`id`, `name`, `description`, `createdAt`, `updatedAt`) y el proyecto queda asociado al usuario del claim `sub`.
2. **Dado** una petición de creación, **cuando** el cliente intenta enviar un propietario distinto, **entonces** el propietario siempre se deriva del JWT; un campo desconocido como `ownerId` se rechaza con `400` y no se crea el proyecto.
3. **Dado** un nombre inválido, una descripción de más de 2000 caracteres, JSON mal formado o campos desconocidos, **cuando** envío la petición, **entonces** recibo `400 Bad Request` con `fieldErrors` y no se crea ningún proyecto.
4. **Dado** que falta el token o es inválido, **cuando** intento crear un proyecto, **entonces** recibo `401 Unauthorized`.

#### PRJ-02 — Listar proyectos propios

- **Como** usuario autenticado,
- **Quiero** ver un listado paginado de mis proyectos,
- **Para** localizar y abrir los proyectos que me pertenecen.

**Criterios de aceptación**

1. **Dado** un usuario autenticado con proyectos propios, **cuando** envío `GET /api/v1/projects`, **entonces** recibo `200` con `PageResponse<ProjectResponse>` (`content`, `page`, `size`, `totalElements`, `totalPages`) y `content` contiene únicamente proyectos cuyo propietario es el usuario autenticado.
2. **Dado** que existen proyectos de otros usuarios, **cuando** consulto el listado, **entonces** esos proyectos no aparecen en `content` ni en los totales.
3. **Dado** que el usuario no tiene proyectos, **cuando** consulta el listado, **entonces** recibo `200` con `content` vacío, `totalElements: 0` y los demás campos de paginación coherentes.
4. **Dado** que no se envían parámetros de paginación, **cuando** consulto el listado, **entonces** se aplican `page=0` y `size=20`; `size` debe estar entre 1 y 100 y un `page` negativo o un `size` fuera de rango o no entero responde `400`.
5. **Dado** el parámetro `sort`, **cuando** se usa un campo permitido (`name`, `createdAt`, `updatedAt`) y una dirección `asc` o `desc`, **entonces** el listado se ordena según lo solicitado; sin `sort`, se aplica `updatedAt,desc`; un campo o una dirección no permitidos responden `400`.
6. **Dado** que falta el token o es inválido, **cuando** consulto el listado, **entonces** recibo `401 Unauthorized`.

#### PRJ-03 — Consultar proyecto propio

- **Como** usuario autenticado,
- **Quiero** consultar un proyecto por su identificador,
- **Para** ver sus datos antes de gestionar sus tareas.

**Criterios de aceptación**

1. **Dado** un proyecto propio existente, **cuando** envío `GET /api/v1/projects/{id}`, **entonces** recibo `200` con `ProjectResponse` del proyecto solicitado.
2. **Dado** un proyecto que pertenece a otro usuario o que no existe, **cuando** envío `GET /api/v1/projects/{id}`, **entonces** recibo `404 Not Found` con el JSON de error homogéneo y sin datos del proyecto.
3. **Dado** un UUID inválido en la ruta, **cuando** consulto el proyecto, **entonces** recibo `400 Bad Request`.
4. **Dado** que falta el token o es inválido, **cuando** consulto el proyecto, **entonces** recibo `401 Unauthorized`.

#### PRJ-04 — Editar proyecto propio

- **Como** usuario autenticado,
- **Quiero** editar el nombre y la descripción de un proyecto propio,
- **Para** mantener actualizada su información.

**Criterios de aceptación**

1. **Dado** un proyecto propio existente y un cuerpo válido con `name` de 2–120 caracteres y `description` opcional o `null` de máximo 2000 caracteres, **cuando** envío `PUT /api/v1/projects/{id}`, **entonces** recibo `200` con el `ProjectResponse` actualizado, los cambios persisten y el propietario no cambia.
2. **Dado** datos inválidos, campos desconocidos o JSON mal formado, **cuando** envío la edición, **entonces** recibo `400 Bad Request` con `fieldErrors` y el proyecto no se modifica.
3. **Dado** un proyecto ajeno o inexistente, **cuando** envío `PUT /api/v1/projects/{id}`, **entonces** recibo `404 Not Found` y no se modifica ningún proyecto.
4. **Dado** un UUID inválido en la ruta, **cuando** edito el proyecto, **entonces** recibo `400 Bad Request`; **dado** que falta el token o es inválido, recibo `401 Unauthorized`.

#### PRJ-05 — Eliminar proyecto propio

- **Como** usuario autenticado,
- **Quiero** eliminar un proyecto propio,
- **Para** quitarlo de mi cuenta junto con todas sus tareas.

**Criterios de aceptación**

1. **Dado** un proyecto propio existente, **cuando** envío `DELETE /api/v1/projects/{id}`, **entonces** recibo `204 No Content` sin cuerpo, el proyecto deja de existir y una consulta posterior a `GET /api/v1/projects/{id}` responde `404`.
2. **Dado** un proyecto propio con tareas asociadas, **cuando** se elimina el proyecto, **entonces** PostgreSQL elimina todas sus tareas mediante `ON DELETE CASCADE`; el servicio verifica la propiedad y elimina el proyecto, sin ejecutar borrados independientes de tareas desde JPA o SQL.
3. **Dado** un proyecto ajeno o inexistente, **cuando** envío `DELETE /api/v1/projects/{id}`, **entonces** recibo `404 Not Found` y no se elimina ningún proyecto ni tarea.
4. **Dado** un UUID inválido en la ruta, **cuando** elimino el proyecto, recibo `400 Bad Request`; **dado** que falta el token o es inválido, recibo `401 Unauthorized`.
5. **Dado** el frontend, **cuando** el usuario solicita eliminar un proyecto, **entonces** la interfaz solicita confirmación antes de enviar la petición de borrado.

### 3.3 Gestión de tareas

#### TSK-01 — Crear tarea dentro de un proyecto

- **Como** usuario autenticado propietario de un proyecto,
- **Quiero** crear una tarea dentro de ese proyecto,
- **Para** registrar un trabajo pendiente asociado al proyecto.

**Criterios de aceptación**

1. **Dado** un proyecto propio existente y un cuerpo válido con `title` de 2–160 caracteres, `description` opcional o `null` de máximo 4000 caracteres, `priority` válida o no informada y `dueDate` opcional, **cuando** envío `POST /api/v1/projects/{projectId}/tasks`, **entonces** recibo `201` con `TaskResponse` (`id`, `title`, `description`, `status`, `priority`, `dueDate`, `projectId`, `createdAt`, `updatedAt`), la tarea nace con `status: "TODO"`, la prioridad por defecto es `MEDIUM` si no se informa y la tarea pertenece al proyecto indicado.
2. **Dado** un cuerpo que incluye `status` o cualquier campo desconocido, **cuando** intento crear la tarea, **entonces** recibo `400 Bad Request` porque `TaskRequest` solo contiene `title`, `description`, `priority` y `dueDate`; el estado inicial no se puede elegir en la creación.
3. **Dado** un título inválido, una descripción de más de 4000 caracteres, una prioridad inválida, una fecha inválida, JSON mal formado o campos desconocidos, **cuando** creo la tarea, **entonces** recibo `400 Bad Request` con `fieldErrors` y no se crea la tarea.
4. **Dado** un proyecto ajeno o inexistente, **cuando** intento crear la tarea, **entonces** recibo `404 Not Found`; **dado** un `projectId` con UUID inválido, recibo `400 Bad Request`; **dado** que falta el token o es inválido, recibo `401 Unauthorized`.

#### TSK-02 — Listar tareas de un proyecto propio

- **Como** usuario autenticado propietario de un proyecto,
- **Quiero** ver un listado paginado de las tareas del proyecto con filtros opcionales,
- **Para** revisar y organizar el trabajo del proyecto.

**Criterios de aceptación**

1. **Dado** un proyecto propio con tareas, **cuando** envío `GET /api/v1/projects/{projectId}/tasks`, **entonces** recibo `200` con `PageResponse<TaskResponse>` y `content` contiene únicamente tareas de ese proyecto.
2. **Dado** que el proyecto no pertenece al usuario o no existe, **cuando** consulto sus tareas, **entonces** recibo `404 Not Found`; **dado** un UUID de proyecto inválido, recibo `400 Bad Request`; **dado** que falta el token o es inválido, recibo `401 Unauthorized`.
3. **Dado** un proyecto propio sin tareas, **cuando** consulto el listado, **entonces** recibo `200` con `content` vacío y `totalElements: 0`.
4. **Dado** los filtros opcionales `status` y `priority`, **cuando** se envían valores válidos, **entonces** el resultado contiene solo tareas que cumplen los filtros indicados (si se envían ambos, cumple ambos); un valor de filtro desconocido responde `400`.
5. **Dado** que no se envían parámetros de paginación, **cuando** consulto el listado, **entonces** se aplican `page=0` y `size=20`; `size` debe estar entre 1 y 100 y un `page` negativo o un `size` fuera de rango o no entero responde `400`.
6. **Dado** el parámetro `sort`, **cuando** se usa un campo permitido (`title`, `dueDate`, `priority`, `status`, `createdAt`, `updatedAt`) y una dirección `asc` o `desc`, **entonces** el listado se ordena según lo solicitado; sin `sort`, se aplica `updatedAt,desc`; un campo o una dirección no permitidos responden `400`.

#### TSK-03 — Consultar tarea propia

- **Como** usuario autenticado,
- **Quiero** consultar una tarea por su identificador,
- **Para** ver su detalle y estado actuales.

**Criterios de aceptación**

1. **Dado** una tarea propia existente, **cuando** envío `GET /api/v1/tasks/{id}`, **entonces** recibo `200` con `TaskResponse` (`id`, `title`, `description`, `status`, `priority`, `dueDate`, `projectId`, `createdAt`, `updatedAt`).
2. **Dado** una tarea de otro usuario o una tarea inexistente, **cuando** envío `GET /api/v1/tasks/{id}`, **entonces** recibo `404 Not Found` con el JSON de error homogéneo y sin datos de la tarea.
3. **Dado** un UUID inválido en la ruta, **cuando** consulto la tarea, recibo `400 Bad Request`; **dado** que falta el token o es inválido, recibo `401 Unauthorized`.

#### TSK-04 — Editar título y descripción de una tarea propia

- **Como** usuario autenticado,
- **Quiero** editar el título y la descripción de una tarea propia,
- **Para** mantener actualizada su información sin alterar su estado.

**Criterios de aceptación**

1. **Dado** una tarea propia existente y un cuerpo `PUT /api/v1/tasks/{id}` con `title` y `description` válidos y el resto de campos de `TaskRequest` válidos, **cuando** envío la petición, **entonces** recibo `200` con el `TaskResponse` actualizado, los cambios de título y descripción persisten y `status` permanece igual.
2. **Dado** que envío `status` en el cuerpo de `PUT /api/v1/tasks/{id}`, **cuando** se procesa la petición, **entonces** recibo `400 Bad Request` por campo desconocido y la tarea no se modifica; el estado solo se cambia mediante `PATCH /api/v1/tasks/{id}/status`.
3. **Dado** un título vacío o fuera de 2–160 caracteres, una descripción de más de 4000 caracteres, JSON mal formado, campos desconocidos o valores inválidos de `priority` o `dueDate`, **cuando** edito la tarea, **entonces** recibo `400 Bad Request` con `fieldErrors` y no se modifica.
4. **Dado** una tarea ajena o inexistente, **cuando** envío la edición, recibo `404 Not Found`; **dado** un UUID inválido, recibo `400`; **dado** que falta el token o es inválido, recibo `401`.

#### TSK-05 — Eliminar tarea propia

- **Como** usuario autenticado,
- **Quiero** eliminar una tarea propia,
- **Para** quitarla de su proyecto cuando ya no es necesaria.

**Criterios de aceptación**

1. **Dado** una tarea propia existente, **cuando** envío `DELETE /api/v1/tasks/{id}`, **entonces** recibo `204 No Content` sin cuerpo, la tarea deja de existir, el proyecto permanece y las demás tareas del proyecto no se modifican.
2. **Dado** una tarea ajena o inexistente, **cuando** envío `DELETE /api/v1/tasks/{id}`, **entonces** recibo `404 Not Found` y no se elimina ninguna tarea.
3. **Dado** un UUID inválido, **cuando** elimino la tarea, recibo `400 Bad Request`; **dado** que falta el token o es inválido, recibo `401 Unauthorized`.
4. **Dado** el frontend, **cuando** el usuario solicita eliminar una tarea, **entonces** la interfaz solicita confirmación antes de enviar la petición de borrado.

#### TSK-06 — Asignar prioridad a una tarea

- **Como** usuario autenticado,
- **Quiero** asignar a una tarea propia una prioridad `LOW`, `MEDIUM` o `HIGH`,
- **Para** indicar su importancia dentro del proyecto.

**Criterios de aceptación**

1. **Dado** una tarea propia y un cuerpo `PUT /api/v1/tasks/{id}` con título válido, `priority` igual a `LOW`, `MEDIUM` o `HIGH` y los demás campos de `TaskRequest` válidos, **cuando** envío la petición, **entonces** recibo `200` con `TaskResponse` y la nueva prioridad persiste.
2. **Dado** un valor de `priority` distinto de `LOW`, `MEDIUM` o `HIGH`, **cuando** intento actualizar la tarea, **entonces** recibo `400 Bad Request` con `fieldErrors` y la prioridad no cambia.
3. **Dado** una tarea ajena o inexistente, **cuando** intento asignar la prioridad, recibo `404 Not Found`; **dado** un UUID inválido, recibo `400`; **dado** que falta el token o es inválido, recibo `401`.

#### TSK-07 — Definir fecha límite de una tarea

- **Como** usuario autenticado,
- **Quiero** definir o quitar la fecha límite de una tarea propia con formato `YYYY-MM-DD`,
- **Para** planificar cuándo debe completarse.

**Criterios de aceptación**

1. **Dado** una tarea propia y un cuerpo `PUT /api/v1/tasks/{id}` con título válido, `dueDate` con formato `YYYY-MM-DD` y fecha válida y los demás campos de `TaskRequest` válidos, **cuando** envío la petición, **entonces** recibo `200` con `TaskResponse` y la fecha persiste como fecha sin hora.
2. **Dado** una tarea propia con fecha límite y un cuerpo válido con `dueDate: null`, **cuando** envío la petición, **entonces** recibo `200` y la tarea queda sin fecha límite.
3. **Dado** un `dueDate` con formato distinto de `YYYY-MM-DD` o una fecha inexistente, **cuando** intento actualizar la tarea, **entonces** recibo `400 Bad Request` con `fieldErrors` y la fecha no cambia.
4. **Dado** una tarea ajena o inexistente, **cuando** intento definir la fecha, recibo `404 Not Found`; **dado** un UUID inválido, recibo `400`; **dado** que falta el token o es inválido, recibo `401`.

#### TSK-08 — Cambiar estado de una tarea

- **Como** usuario autenticado,
- **Quiero** cambiar el estado de una tarea propia entre `TODO`, `IN_PROGRESS` y `DONE`,
- **Para** reflejar su avance real.

**Criterios de aceptación**

1. **Dado** una tarea propia y un cuerpo `PATCH /api/v1/tasks/{id}/status` con `status` igual a `TODO`, `IN_PROGRESS` o `DONE`, **cuando** envío la petición, **entonces** recibo `200` con `TaskResponse` y el nuevo estado persiste; cualquier valor válido de destino es aceptado, sin restricciones de transición entre los tres estados.
2. **Dado** un `status` ausente o distinto de `TODO`, `IN_PROGRESS` o `DONE`, **cuando** envío la petición, **entonces** recibo `400 Bad Request` con `fieldErrors` y el estado no cambia.
3. **Dado** una tarea ajena o inexistente, **cuando** cambio su estado, recibo `404 Not Found`; **dado** un UUID inválido, recibo `400`; **dado** que falta el token o es inválido, recibo `401`.

### 3.4 Tablero Kanban

#### KAN-01 — Mostrar columnas TODO, IN_PROGRESS y DONE

- **Como** usuario autenticado propietario de un proyecto,
- **Quiero** ver un tablero Kanban con las columnas `TODO`, `IN_PROGRESS` y `DONE`,
- **Para** visualizar el trabajo del proyecto agrupado por estado.

**Criterios de aceptación**

1. **Dado** un proyecto propio, **cuando** abro `/projects/:projectId/kanban`, **entonces** el tablero muestra las tres columnas correspondientes a `TODO`, `IN_PROGRESS` y `DONE`, incluso cuando alguna está vacía.
2. **Dado** un proyecto ajeno o inexistente, **cuando** intento abrir su tablero, **entonces** la API responde `404` y la vista muestra un estado de error sin mostrar tareas de otro usuario.
3. **Dado** que no hay sesión válida, **cuando** intento abrir el tablero, **entonces** el guard redirige a `/login`.

#### KAN-02 — Mostrar las tareas correspondientes en cada columna

- **Como** usuario autenticado propietario de un proyecto,
- **Quiero** que las tareas del proyecto aparezcan en la columna de su estado actual,
- **Para** identificar qué hay pendiente, en progreso y completado.

**Criterios de aceptación**

1. **Dado** un proyecto propio con tareas, **cuando** se carga el tablero, **entonces** se muestran las tareas de ese proyecto, cada una en la columna que coincide con su `status` actual, sin incluir tareas de otros proyectos ni de otros usuarios.
2. **Dado** que una tarea tiene un solo estado, **cuando** se renderiza el tablero, **entonces** aparece en una única columna.
3. **Dado** un proyecto o una columna sin tareas, **cuando** se carga el tablero, **entonces** se muestra el estado vacío correspondiente; **mientras** carga se muestra un estado de carga y, **si** la petición falla, un estado de error.

#### KAN-03 — Cambiar el estado de una tarea desde el tablero

- **Como** usuario autenticado propietario de un proyecto,
- **Quiero** cambiar el estado de una tarea desde el tablero mediante controles accesibles,
- **Para** actualizar su avance sin depender exclusivamente del arrastrar y soltar.

**Criterios de aceptación**

1. **Dado** una tarjeta del tablero de un proyecto propio, **cuando** uso los botones accesibles para moverla a otro estado válido, **entonces** el frontend envía `PATCH /api/v1/tasks/{id}/status` con el nuevo estado y, si la respuesta es `200`, la tarjeta se mueve a la columna de destino y refleja el estado actualizado.
2. **Dado** el tablero, **cuando** se muestra una tarjeta, **entonces** existen controles accesibles para cambiarla a cualquiera de los otros estados válidos, sin restricciones de transición.
3. **Dado** que la petición de cambio devuelve error, **cuando** falla el cambio de estado, **entonces** se aplica el comportamiento de rollback definido en KAN-06.

#### KAN-04 — Arrastrar y soltar tarjetas

- **Como** usuario autenticado propietario de un proyecto,
- **Quiero** arrastrar y soltar tarjetas entre las columnas del tablero,
- **Para** cambiar su estado de forma visual y rápida.

**Criterios de aceptación**

1. **Dado** el tablero de un proyecto propio, **cuando** arrastro una tarjeta y la suelto en la columna de un estado válido distinto, **entonces** se inicia el mismo cambio de estado que en KAN-03 mediante `PATCH /api/v1/tasks/{id}/status` y, si la respuesta es exitosa, la tarjeta queda en la columna de destino.
2. **Dado** una tarjeta dentro de una columna, **cuando** la suelto en la misma columna, **entonces** su estado no cambia; no existe reordenación manual persistente dentro de una columna en el MVP.
3. **Dado** el tablero, **cuando** se implementa el arrastrar y soltar en la Fase 11, **entonces** se usa Angular CDK en una versión compatible con Angular 22 y se mantienen los botones accesibles de KAN-03 como alternativa.
4. **Dado** que la petición de movimiento falla, **cuando** se procesa el fallo, **entonces** se aplica el comportamiento de rollback definido en KAN-06.

#### KAN-05 — Mantener sincronizado el estado con PostgreSQL

- **Como** usuario autenticado propietario de un proyecto,
- **Quiero** que los cambios de estado del tablero queden persistidos en PostgreSQL,
- **Para** que el tablero y las consultas posteriores muestren el estado real tras recargar.

**Criterios de aceptación**

1. **Dado** un cambio de estado exitoso desde el tablero, **cuando** el servidor procesa `PATCH /api/v1/tasks/{id}/status`, **entonces** el nuevo estado queda persistido en PostgreSQL y la respuesta devuelve la tarea actualizada.
2. **Dado** un cambio de estado exitoso, **cuando** recargo la página del tablero, **entonces** la tarjeta aparece en la columna correspondiente al nuevo estado y `GET /api/v1/tasks/{id}` y el listado de tareas devuelven ese estado.
3. **Dado** un cambio de estado exitoso, **cuando** consulto posteriormente el dashboard, **entonces** los conteos por estado reflejan el nuevo estado de la tarea.
4. La sincronización se realiza mediante peticiones a la API; no existe sincronización en tiempo real, WebSockets ni propagación automática a otras pestañas o usuarios.

#### KAN-06 — Revertir movimientos cuando falla una petición

- **Como** usuario autenticado propietario de un proyecto,
- **Quiero** que un movimiento fallido del tablero se revierta,
- **Para** no dejar el tablero mostrando un estado que no se guardó en PostgreSQL.

**Criterios de aceptación**

1. **Dado** que inicio el movimiento de una tarjeta a otro estado, **cuando** la petición `PATCH /api/v1/tasks/{id}/status` falla por error de red o por una respuesta HTTP de error, **entonces** la tarjeta vuelve a su columna y estado anteriores, se muestra un aviso de error y el movimiento no queda reflejado como exitoso.
2. **Dado** el fallo anterior, **cuando** recargo el tablero, **entonces** la tarea sigue en su estado original persistido en PostgreSQL.
3. **Dado** el fallo anterior, **cuando** intento un nuevo movimiento válido, **entonces** el tablero sigue siendo operativo y el nuevo intento se procesa normalmente.

### 3.5 Dashboard

#### DASH-01 — Total de proyectos

- **Como** usuario autenticado,
- **Quiero** ver el total de mis proyectos en el dashboard,
- **Para** conocer el tamaño de mi espacio de trabajo.

**Criterios de aceptación**

1. **Dado** un usuario autenticado con proyectos propios, **cuando** envío `GET /api/v1/dashboard/summary`, **entonces** recibo `200` con `DashboardSummaryResponse`, el campo `totalProjects` equivale al número de proyectos cuyo propietario es el usuario autenticado y la pantalla del dashboard muestra ese valor.
2. **Dado** que existen proyectos de otros usuarios, **cuando** consulto el resumen, **entonces** no se incluyen en `totalProjects`; **dado** un usuario sin proyectos, `totalProjects` es `0`.
3. **Dado** que falta el token o es inválido, **cuando** consulto el resumen, **entonces** recibo `401 Unauthorized` con el JSON de error homogéneo.

#### DASH-02 — Total de tareas

- **Como** usuario autenticado,
- **Quiero** ver el total de mis tareas en el dashboard,
- **Para** conocer la cantidad total de trabajo registrado.

**Criterios de aceptación**

1. **Dado** un usuario autenticado con tareas en sus proyectos, **cuando** envío `GET /api/v1/dashboard/summary`, **entonces** `totalTasks` equivale al número total de tareas de todos sus proyectos y la pantalla del dashboard muestra ese valor.
2. **Dado** que existen tareas de proyectos ajenos, **cuando** consulto el resumen, **entonces** no se incluyen en `totalTasks`; **dado** un usuario sin tareas, `totalTasks` es `0`.
3. **Dado** que se elimina un proyecto con tareas, **cuando** se consulta el resumen nuevamente, **entonces** `totalTasks` refleja la desaparición de esas tareas por la cascada.

#### DASH-03 — Tareas pendientes

- **Como** usuario autenticado,
- **Quiero** ver cuántas tareas propias están pendientes,
- **Para** saber cuánto trabajo está aún por iniciar.

**Criterios de aceptación**

1. **Dado** un usuario autenticado con tareas propias, **cuando** envío `GET /api/v1/dashboard/summary`, **entonces** `todoTasks` es el número de tareas propias con `status = TODO`, y la pantalla del dashboard muestra ese valor.
2. **Dado** tareas propias en estado `IN_PROGRESS` o `DONE`, **cuando** se calcula `todoTasks`, **entonces** no se incluyen; **dado** un usuario sin tareas `TODO`, `todoTasks` es `0`.
3. **Dado** tareas de otros usuarios en estado `TODO`, **cuando** consulto el resumen, **entonces** no se incluyen.

#### DASH-04 — Tareas en progreso

- **Como** usuario autenticado,
- **Quiero** ver cuántas tareas propias están en progreso,
- **Para** saber qué trabajo está actualmente en curso.

**Criterios de aceptación**

1. **Dado** un usuario autenticado con tareas propias, **cuando** envío `GET /api/v1/dashboard/summary`, **entonces** `inProgressTasks` es el número de tareas propias con `status = IN_PROGRESS`, y la pantalla del dashboard muestra ese valor.
2. **Dado** tareas propias en estado `TODO` o `DONE`, **cuando** se calcula `inProgressTasks`, **entonces** no se incluyen; **dado** un usuario sin tareas `IN_PROGRESS`, `inProgressTasks` es `0`.
3. **Dado** tareas de otros usuarios en estado `IN_PROGRESS`, **cuando** consulto el resumen, **entonces** no se incluyen.

#### DASH-05 — Tareas completadas

- **Como** usuario autenticado,
- **Quiero** ver cuántas tareas propias están completadas,
- **Para** conocer el progreso realizado.

**Criterios de aceptación**

1. **Dado** un usuario autenticado con tareas propias, **cuando** envío `GET /api/v1/dashboard/summary`, **entonces** `doneTasks` es el número de tareas propias con `status = DONE`, y la pantalla del dashboard muestra ese valor.
2. **Dado** tareas propias en estado `TODO` o `IN_PROGRESS`, **cuando** se calcula `doneTasks`, **entonces** no se incluyen; **dado** un usuario sin tareas `DONE`, `doneTasks` es `0`.
3. **Dado** tareas de otros usuarios en estado `DONE`, **cuando** consulto el resumen, **entonces** no se incluyen.

#### DASH-06 — Conteo por prioridad

- **Como** usuario autenticado,
- **Quiero** ver cuántas tareas propias tengo de prioridad baja, media y alta,
- **Para** conocer la distribución de mis tareas según su importancia.

**Criterios de aceptación**

1. **Dado** un usuario autenticado con tareas propias, **cuando** envío `GET /api/v1/dashboard/summary`, **entonces** `lowPriorityTasks`, `mediumPriorityTasks` y `highPriorityTasks` son los conteos de tareas propias con prioridad `LOW`, `MEDIUM` y `HIGH`, respectivamente, considerando todos los estados, y la pantalla muestra esos valores.
2. **Dado** el conjunto de tareas propias, **cuando** se calculan los tres conteos por prioridad, **entonces** su suma es igual a `totalTasks`.
3. **Dado** tareas de otros usuarios, **cuando** se calculan los conteos por prioridad, **entonces** no se incluyen; **dado** un usuario sin tareas, los tres conteos son `0`.

#### DASH-07 — Tareas vencidas

- **Como** usuario autenticado,
- **Quiero** ver cuántas tareas propias están vencidas,
- **Para** atender primero el trabajo atrasado.

**Criterios de aceptación**

1. **Dado** un usuario autenticado con tareas propias, **cuando** envío `GET /api/v1/dashboard/summary`, **entonces** `overdueTasks` es el número de tareas propias con `status` distinto de `DONE` y `dueDate` anterior a la fecha actual UTC, y la pantalla muestra ese valor.
2. **Dado** una tarea propia con `dueDate` igual a hoy UTC, **cuando** se calcula `overdueTasks`, **entonces** no se cuenta como vencida; **dada** una tarea con `dueDate` anterior a hoy UTC y estado `DONE`, tampoco se cuenta; **dada** una tarea sin `dueDate` (`null`), no se cuenta.
3. **Dado** la política de fechas, **cuando** se calcula el día actual para vencimientos, **entonces** se usa `LocalDate.now(ZoneOffset.UTC)` y no la fecha local del navegador.
4. **Dado** tareas de otros usuarios, **cuando** se calcula `overdueTasks`, **entonces** no se incluyen; **dado** un usuario sin tareas vencidas, el conteo es `0`.

#### DASH-08 — Tareas próximas a vencer

- **Como** usuario autenticado,
- **Quiero** ver cuántas tareas propias vencen pronto,
- **Para** planificar el trabajo de los próximos días.

**Criterios de aceptación**

1. **Dado** un usuario autenticado con tareas propias, **cuando** envío `GET /api/v1/dashboard/summary`, **entonces** `dueSoonTasks` es el número de tareas propias con `status` distinto de `DONE` y `dueDate` entre la fecha actual UTC y esa fecha más 7 días, ambos inclusive, y la pantalla muestra ese valor.
2. **Dado** una tarea propia no completada con `dueDate` igual a hoy UTC, **cuando** se calcula `dueSoonTasks`, **entonces** se cuenta; con `dueDate` igual a hoy UTC + 7 días, también se cuenta; con `dueDate` igual a hoy UTC + 8 días, no se cuenta.
3. **Dado** una tarea propia con `status = DONE` o sin `dueDate` (`null`), **cuando** se calcula `dueSoonTasks`, **entonces** no se cuenta.
4. **Dado** la política de fechas, **cuando** se calcula el rango de próximos vencimientos, **entonces** se usa la fecha actual UTC y no la fecha local del navegador; tareas de otros usuarios no se incluyen y un usuario sin tareas próximas a vencer obtiene `0`.

Las métricas del dashboard se calculan con datos propios en cada consulta; altas, cambios de estado, cambios de fecha o prioridad y borrados deben reflejarse en la siguiente consulta.

## 4. Reglas de negocio

### 4.1 Propiedad y relaciones

- **RN-01 — Propiedad de proyectos.** Cada usuario es propietario de sus proyectos. El propietario se obtiene del UUID `sub` del JWT autenticado y nunca de un campo enviado por el cliente. El propietario de un proyecto no se modifica mediante la edición.
- **RN-02 — Aislamiento por usuario.** Un usuario no puede acceder, listar, editar ni eliminar proyectos o tareas ajenos. Las consultas de proyectos filtran por `owner_id`; las tareas se autorizan comprobando que su proyecto pertenece al usuario autenticado. La autorización se aplica en la capa `service`, no solo en el controlador.
- **RN-03 — Cardinalidad.** Un usuario puede tener muchos proyectos; un proyecto puede contener múltiples tareas; cada tarea pertenece a un único proyecto y, a través de él, a un único propietario. En el MVP no hay miembros, invitaciones, roles por proyecto ni asignación a otros usuarios.
- **RN-04 — Borrado en cascada.** Al eliminar un proyecto propio, PostgreSQL elimina sus tareas mediante la clave foránea `tasks.project_id` con `ON DELETE CASCADE`. El servicio verifica la propiedad y elimina el proyecto; no se definen borrados en cascada JPA duplicados (`cascade = REMOVE` u `orphanRemoval`).
- **RN-05 — Respuesta ante recursos ajenos o inexistentes.** Tanto un recurso de otro usuario como uno inexistente responden `404 Not Found` desde la capa `service`, sin revelar si existe ni devolver datos.

### 4.2 Estados, prioridades y fechas

- **RN-06 — Estados válidos.** Los únicos estados son `TODO`, `IN_PROGRESS` y `DONE`, en mayúsculas. La aplicación los valida y PostgreSQL los refuerza con una restricción `CHECK`. Al crear una tarea, el estado inicial es siempre `TODO`; `TaskRequest` no incluye `status`.
- **RN-07 — Transiciones de estado.** Cualquier transición entre los estados válidos (`TODO`, `IN_PROGRESS`, `DONE`) es válida. El estado solo se modifica mediante `PATCH /api/v1/tasks/{id}/status`; no se acepta `status` en `PUT /api/v1/tasks/{id}`.
- **RN-08 — Prioridades válidas.** Las únicas prioridades son `LOW`, `MEDIUM` y `HIGH`, en mayúsculas. La aplicación las valida y PostgreSQL las refuerza con una restricción `CHECK`. Si al crear una tarea no se informa la prioridad, se asigna `MEDIUM`.
- **RN-09 — Auditoría y fechas.** Los identificadores son UUID generados por la aplicación. Las fechas de auditoría `created_at` y `updated_at` se almacenan y comparan en UTC (`timestamptz`). `due_date` es una fecha sin hora. No se mezclan fechas locales del navegador con fechas UTC.
- **RN-10 — Política UTC de vencimientos.** El “día actual” es `LocalDate.now(ZoneOffset.UTC)`. `overdueTasks` cuenta tareas propias con estado distinto de `DONE` y `dueDate` anterior a hoy UTC. `dueSoonTasks` cuenta tareas propias con estado distinto de `DONE` y `dueDate` entre hoy UTC y hoy UTC + 7 días, ambos inclusive. Las tareas `DONE` y las que no tienen `dueDate` no se cuentan en ninguno de los dos campos.

### 4.3 Credenciales y sesión

- **RN-11 — Normalización y unicidad de email.** El email se normaliza con `trim` y minúsculas en registro y login y antes de comprobar duplicados. PostgreSQL refuerza la unicidad con un índice único funcional sobre `lower(email)`. Un email duplicado, incluso si solo difiere en mayúsculas o espacios, responde `409 Conflict`; una violación de unicidad en base de datos también se traduce en `409`.
- **RN-12 — Contraseñas.** Las contraseñas se cifran con `BCryptPasswordEncoder` strength 12. Tienen entre 8 y 64 caracteres y como máximo 72 bytes UTF-8. Si superan 72 bytes UTF-8 se rechazan con `400`; no se permite truncamiento silencioso. Nunca se almacenan en texto plano ni se devuelven contraseñas o hashes en respuestas.
- **RN-13 — Validación de credenciales.** Un email no registrado o una contraseña incorrecta responden `401` con mensaje genérico, sin revelar si el email existe. Los datos de entrada inválidos responden `400`.
- **RN-14 — JWT y stateless.** La emisión y validación usan `JwtEncoder` y `JwtDecoder` con Spring Security OAuth2 Resource Server y Nimbus, sin un filtro JWT completo propio. El algoritmo es HMAC-SHA256, el emisor esperado es `devtask`, los claims son `sub`, `email`, `iss`, `iat` y `exp`, y la expiración se configura con `JWT_EXPIRATION_MINUTES` (60 minutos por defecto). `JWT_SECRET` es obligatorio por variable de entorno, de al menos 32 bytes aleatorios y sin valor por defecto; la aplicación falla al arrancar si falta o no cumple el mínimo. No hay sesión HTTP ni `JSESSIONID`, ni refresh token.
- **RN-15 — Almacenamiento y cierre de sesión.** El frontend guarda el access token en `sessionStorage` y lo limpia al cerrar la pestaña y al recibir `401` en una petición protegida. El logout es solo de lado cliente: limpia token y perfil, redirige a `/login` y no revoca el token en el servidor. Un token ya emitido sigue siendo válido hasta su expiración.

### 4.4 Listados y errores

- **RN-16 — Listados paginados y ordenación.** Proyectos y tareas se listan con `page` desde 0, `size` entre 1 y 100 (20 por defecto) y `sort` restringido a una lista blanca por recurso. El orden por defecto es `updatedAt,desc`. Cualquier campo o dirección de ordenación no permitidos responden `400`. Las tareas admiten filtros opcionales `status` y `priority`; valores desconocidos responden `400`.
- **RN-17 — Errores y códigos HTTP.** Los errores de validación y las peticiones mal formadas responden `400`; la autenticación ausente o inválida y las credenciales incorrectas responden `401`; la autorización insuficiente de un usuario autenticado responde `403`; los recursos ajenos o inexistentes responden `404`; los emails duplicados responden `409`. Todos los errores usan el formato JSON homogéneo, sin trazas ni detalles internos.

## 5. Validaciones y respuestas esperadas

### 5.1 Datos de usuario, proyecto y tarea

| Ámbito | Campo | Regla | Respuesta ante valor inválido |
|---|---|---|---|
| Usuario | `name` | Obligatorio; 2–100 caracteres. | `400` con `fieldErrors`. |
| Usuario | `email` | Obligatorio; formato de email válido; máximo 255 caracteres; se normaliza con `trim` y minúsculas. | `400` si es inválido; `409` si duplicado tras normalizar. |
| Usuario | `password` | Obligatoria; 8–64 caracteres; máximo 72 bytes UTF-8; sin truncamiento. | `400` con `fieldErrors`; no se crea cuenta. |
| Proyecto | `name` | Obligatorio; 2–120 caracteres. | `400` con `fieldErrors`. |
| Proyecto | `description` | Opcional; puede ser `null`; máximo 2000 caracteres. | `400` con `fieldErrors`. |
| Tarea | `title` | Obligatorio; 2–160 caracteres. | `400` con `fieldErrors`. |
| Tarea | `description` | Opcional; puede ser `null`; máximo 4000 caracteres. | `400` con `fieldErrors`. |
| Tarea | `status` | `TODO`, `IN_PROGRESS` o `DONE`; al crear siempre es `TODO`; solo se cambia con `PATCH /tasks/{id}/status`. | `400` si es desconocido, falta en el PATCH o se intenta enviar en `TaskRequest`. |
| Tarea | `priority` | `LOW`, `MEDIUM` o `HIGH`; si no se informa al crear, se asigna `MEDIUM`. | `400` con `fieldErrors`. |
| Tarea | `dueDate` | Opcional; puede ser `null`; fecha válida con formato `YYYY-MM-DD`. | `400` con `fieldErrors`. |

Notas de validación:

- El email duplicado se evalúa después de aplicar `trim` y minúsculas; una violación de la restricción única de PostgreSQL también se traduce en `409`.
- Una contraseña que supere 72 bytes UTF-8 se rechaza con `400` aunque su número de caracteres esté entre 8 y 64; nunca se trunca.
- En creación y edición de tarea, `TaskRequest` contiene `title`, `description`, `priority` y `dueDate`; enviar `status` se considera campo desconocido y responde `400`.
- Los campos desconocidos en cualquier DTO y el JSON mal formado responden `400`; la aplicación configura Jackson para rechazar propiedades desconocidas (`FAIL_ON_UNKNOWN_PROPERTIES=true`).

### 5.2 Listados, filtros, paginación y ordenación

| Parámetro | Regla | Respuesta ante valor inválido |
|---|---|---|
| `page` | Entero desde 0; por defecto `0`. | `400`. |
| `size` | Entero entre 1 y 100; por defecto `20`. | `400`. |
| `sort` (proyectos) | Lista blanca: `name`, `createdAt`, `updatedAt`; dirección `asc` o `desc`; por defecto `updatedAt,desc`. | `400` para campo o dirección no permitidos. |
| `sort` (tareas) | Lista blanca: `title`, `dueDate`, `priority`, `status`, `createdAt`, `updatedAt`; dirección `asc` o `desc`; por defecto `updatedAt,desc`. | `400` para campo o dirección no permitidos. |
| `status` (filtro de tareas) | Opcional; valor válido `TODO`, `IN_PROGRESS` o `DONE`. | `400` si es desconocido. |
| `priority` (filtro de tareas) | Opcional; valor válido `LOW`, `MEDIUM` o `HIGH`. | `400` si es desconocido. |

- `GET /api/v1/projects` y `GET /api/v1/projects/{projectId}/tasks` devuelven `PageResponse<T>` con `content`, `page`, `size`, `totalElements` y `totalPages`.
- No se definen filtros para proyectos en el MVP.
- Los listados de tareas exigen que el proyecto sea propio; un proyecto ajeno o inexistente responde `404`.
- Un UUID inválido en cualquier ruta que espere un UUID responde `400`.

### 5.3 Formato de error y códigos HTTP

Todos los errores, incluidos `401` y `403` de seguridad, usan un JSON homogéneo con:

- `timestamp`
- `status`
- `error`
- `message`
- `path`
- `fieldErrors` (cuando aplique), con el campo y el motivo.

No se exponen trazas ni detalles internos.

| Código | Cuándo se usa | Respuesta esperada |
|---|---|---|
| `400 Bad Request` | Datos inválidos, campos obligatorios ausentes, longitudes fuera de rango, contraseña de más de 72 bytes UTF-8, JSON mal formado, campos JSON desconocidos, UUID inválido en ruta, estado o prioridad desconocidos, fecha inválida, filtros inválidos, paginación u ordenación inválidas. | JSON de error con `fieldErrors` cuando corresponda. |
| `401 Unauthorized` | Ausencia de token, token malformado, manipulado o expirado, firma o emisor inválidos, credenciales incorrectas en login, `/auth/me` con usuario inexistente. | JSON de error homogéneo; sin datos protegidos. |
| `403 Forbidden` | Usuario autenticado sin autoridad suficiente en una ruta protegida que la exige. | JSON de error homogéneo mediante `AccessDeniedHandler`. |
| `404 Not Found` | Proyecto o tarea ajeno o inexistente, según RN-05. | JSON de error homogéneo; no revela existencia ni datos. |
| `409 Conflict` | Email duplicado tras normalización o violación de unicidad en base de datos. | JSON de error homogéneo. |

Éxitos previstos: `200` en consultas, login, ediciones y cambio de estado; `201` en registro, creación de proyecto y creación de tarea; `204` sin cuerpo en eliminaciones. Los recursos ajenos o inexistentes responden `404`, no `403`, para no revelar su existencia; `403` queda reservado al caso de autorización insuficiente de un usuario autenticado definido por `AccessDeniedHandler`.

## 6. Requisitos no funcionales

### NFR-01 — Seguridad

- Las contraseñas se protegen con BCrypt strength 12 y nunca se almacenan en texto plano, no se registran en logs ni se devuelven en respuestas; las respuestas de usuario no incluyen `password` ni `password_hash`.
- `JWT_SECRET` es obligatorio, de al menos 32 bytes aleatorios y sin valor por defecto; si falta o no cumple el mínimo, la aplicación falla al arrancar. La duración del access token es configurable (`JWT_EXPIRATION_MINUTES`, 60 por defecto).
- Los secretos y credenciales (`DB_PASSWORD`, `JWT_SECRET`, etc.) se obtienen de variables de entorno y nunca se versionan en el repositorio; `.env`, `.env.*`, `application-local.yml` y archivos equivalentes quedan excluidos por `.gitignore`. El repositorio no contiene `.env` ni archivos de configuración local con secretos.
- Los errores no exponen trazas, mensajes internos ni detalles de implementación. CORS permite únicamente los orígenes configurados en `CORS_ALLOWED_ORIGINS`.
- Swagger/OpenAPI solo es accesible en el perfil de desarrollo. Actuator expone únicamente `health` y con `management.endpoint.health.show-details=never`; no se exponen `env`, `beans`, `configprops`, `info` ni otros endpoints.

### NFR-02 — Autenticación y autorización

- La autenticación usa JWT emitido con `JwtEncoder` y validado con `JwtDecoder` mediante Spring Security OAuth2 Resource Server y Nimbus; no se implementa un filtro JWT completo propio. Se valida firma, expiración, formato, emisor `devtask` y claims definidos.
- La seguridad es stateless: `SessionCreationPolicy.STATELESS`, sin sesión HTTP ni `JSESSIONID`; `formLogin` deshabilitado; `httpBasic` deshabilitado; CSRF deshabilitado por ser una API basada en `Authorization: Bearer` sin cookies de sesión.
- Las únicas rutas públicas son `POST /api/v1/auth/register`, `POST /api/v1/auth/login` y `GET /actuator/health`; Swagger/OpenAPI es público solo en desarrollo; el resto de `/api/**` exige un JWT válido.
- `AuthenticationEntryPoint` devuelve `401 Unauthorized` con JSON homogéneo y `AccessDeniedHandler` devuelve `403 Forbidden` con el mismo formato.
- La autorización por propietario se aplica en la capa `service` en todas las operaciones sobre proyectos y tareas, además de las protecciones de ruta.

### NFR-03 — Protección de datos entre usuarios

- Toda consulta de proyectos filtra por `owner_id` del usuario autenticado; las tareas se autorizan comprobando la propiedad del proyecto asociado. Ningún listado, detalle, dashboard, cambio o borrado puede incluir ni modificar datos de otro usuario.
- Los recursos ajenos o inexistentes responden `404` sin revelar su existencia ni filtrar datos.
- `GET /api/v1/auth/me` devuelve únicamente `id`, `name`, `email` y `createdAt`; el login devuelve únicamente `accessToken`, `tokenType` y `expiresIn`.
- La suite de pruebas debe incluir casos de acceso a recursos ajenos (IDOR) con resultado `404` y comprobar que los listados y el dashboard excluyen datos ajenos.

### NFR-04 — Validación de entradas

- El backend valida todos los DTOs, parámetros de ruta y query params: longitudes, formatos, enums, UUID, fechas, paginación, filtros y ordenación; la validación del servidor es la autoridad.
- Se rechazan con `400` los campos JSON desconocidos, el JSON malformado, los campos obligatorios ausentes y los valores fuera de las listas blancas. Los errores de validación se devuelven por campo en `fieldErrors`.
- El frontend valida los formularios para mejorar la experiencia, pero no sustituye la validación del backend; muestra los `fieldErrors` devueltos por la API.
- Las páginas y tamaño de listados respetan `page >= 0`, `size` entre 1 y 100 y `sort` limitado a las listas blancas por recurso.

### NFR-05 — Arquitectura mantenible

- Backend como monolito modular por capas (`Controller → Service → Repository → PostgreSQL`), con separación entre entidades JPA y DTOs, autorización por propietario en `service`, manejo global de errores y migraciones Flyway (`flyway-core` y `flyway-database-postgresql`) con `ddl-auto=validate`. No se usa `ddl-auto=update`.
- La emisión y validación de JWT se apoyan en los componentes estándar de Spring Security OAuth2 Resource Server y Nimbus; no se duplica el borrado en cascada entre JPA y PostgreSQL.
- Frontend Angular standalone basado en funcionalidades, con Signals y servicios, rutas lazy, `CanActivateFn`, interceptor HTTP funcional y `HttpClient`; no se usa NgRx.
- El repositorio es un monorepo con `backend/` y `frontend/`. No se introducen microservicios. El código y la configuración se mantienen alineados con las versiones y restricciones aprobadas.

### NFR-06 — Rendimiento razonable para una aplicación personal

- El sistema debe ofrecer un rendimiento razonable para uso personal local. El diseño no define métricas cuantitativas de latencia, throughput, concurrencia ni SLA, y este documento no inventa ninguna.
- Los listados de proyectos y tareas son paginados (`size` máximo 100, 20 por defecto) y el dashboard se calcula solo con datos del usuario autenticado.
- El esquema prevé índices en `owner_id`, `project_id` y `(project_id, status)`, y restricciones que evitan datos inconsistentes.

### NFR-07 — Diseño responsive

- La interfaz Angular debe ser utilizable en escritorio y en ventanas o viewports estrechos sin perder funcionalidades principales de autenticación, proyectos, tareas, Kanban y dashboard.
- No se definen breakpoints ni dispositivos concretos en el MVP; el diseño responsive es un requisito cualitativo. La aplicación móvil nativa queda fuera del alcance.

### NFR-08 — Accesibilidad

- Los formularios y controles deben ser operables mediante teclado y disponer de etiquetas o nombres accesibles; los mensajes de error deben poder asociarse al campo correspondiente.
- El tablero Kanban debe ofrecer botones accesibles para mover tarjetas entre estados, además del arrastrar y soltar, de modo que el cambio de estado no dependa exclusivamente del ratón.
- No se especifica un nivel de conformidad WCAG concreto en el MVP; la accesibilidad se verifica mediante revisión y pruebas de interacción, incluyendo los controles accesibles del Kanban.

### NFR-09 — Estados de carga, vacío y error

- La interfaz muestra estados de carga durante las peticiones, estados vacíos cuando no hay proyectos, tareas o datos que mostrar, y estados de error cuando una petición falla.
- Los formularios muestran los `fieldErrors` de la API por campo. Las eliminaciones de proyectos y tareas solicitan confirmación antes de ejecutarse.
- Un `401` en una petición protegida limpia la sesión y redirige a `/login` una sola vez; un `401` de login o registro no redirige y mantiene el error en el formulario.
- En el Kanban, un fallo de movimiento revierte la tarjeta a su estado anterior y muestra un aviso, sin dejar el tablero en un estado exitoso falso.

### NFR-10 — Facilidad de instalación y ejecución local

- El proyecto debe poder ejecutarse en local en Windows 11 con PowerShell, Java 21, Node.js y npm compatibles con Angular CLI 22, PostgreSQL 18 local y Maven Wrapper (`mvnw`/`mvnw.cmd`), sin necesidad de una instalación global de Maven.
- No se usa Docker, AWS, MongoDB, Testcontainers ni microservicios. Las pruebas de integración usan la base PostgreSQL local `devtask_test`; el desarrollo usa `devtask`.
- La puesta en marcha se documenta en `docs/setup.md` y en la documentación final: variables de entorno (`DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `JWT_SECRET`, `JWT_EXPIRATION_MINUTES`, `CORS_ALLOWED_ORIGINS`), bases de datos, comandos de verificación, backend en `http://localhost:8080` y frontend en `http://localhost:4200` con proxy de desarrollo hacia la API y CORS restringido.
- La documentación debe permitir a otra persona reproducir el entorno local sin acceso a información fuera del repositorio y sin credenciales versionadas.

### NFR-11 — Calidad mediante pruebas automatizadas

- Backend: JUnit 5, Mockito, MockMvc y Spring Boot Test, con pruebas unitarias de servicios y de integración de endpoints, validaciones, seguridad, propiedad, cascada y dashboard.
- Frontend: pruebas con el runner generado por Angular CLI 22 para servicios, interceptor JWT, guard, formularios, componentes y Kanban, incluyendo éxito y rollback.
- Las pruebas backend usan exclusivamente `devtask_test`, con perfil `test` y `application-test.yml`; una comprobación de arranque falla si la URL no corresponde a `devtask_test`. Se usa rollback transaccional cuando no se necesita persistencia fuera de la transacción, limpieza explícita en orden compatible con claves foráneas cuando se necesita persistencia real, y no se ejecutan en paralelo pruebas que comparten la misma base. Flyway se aplica también en `devtask_test` y nunca se usa `devtask` en pruebas.
- Casos obligatorios: acceso a recursos de otro usuario (`404`), JWT ausente/inválido/expirado (`401`), autorización insuficiente (`403`), email duplicado normalizado (`409`), contraseña de más de 72 bytes UTF-8 (`400`), campos JSON desconocidos y ordenación inválida (`400`), borrado en cascada de proyecto con tareas, rollback de Kanban ante error, persistencia tras recargar y política UTC de vencimientos.
- Se prevén colección Postman y, si Postman no está instalado, Swagger UI o `curl`; también una lista de comprobación manual del flujo completo. No se define un porcentaje mínimo de cobertura en el MVP.

## 7. No objetivos del MVP y riesgos aceptados

### 7.1 No objetivos explícitos

Quedan fuera del MVP:

- Colaboración entre usuarios, invitaciones, roles o permisos por proyecto y asignación de tareas a otros usuarios.
- Refresh tokens, revocación inmediata de sesiones, autenticación con terceros, recuperación de contraseña y verificación de correo electrónico.
- Chat, comentarios, archivos adjuntos, etiquetas, subtareas e historial de actividad.
- Columnas Kanban configurables y reordenación manual persistente dentro de una columna.
- Notificaciones en tiempo real, WebSockets y sincronización automática entre pestañas o usuarios.
- Aplicación móvil nativa.
- Despliegue en producción, CI/CD, infraestructura en la nube, Docker, AWS, MongoDB, microservicios y Testcontainers.

### 7.2 Anti-objetivos

- Exponer datos de un usuario a otro usuario autenticado.
- Guardar contraseñas en texto plano o devolver hashes en respuestas.
- Versionar secretos, credenciales o archivos `.env` en el repositorio.
- Usar Docker, AWS, MongoDB o microservicios.
- Ejecutar commits o push automáticamente; los realiza el usuario manualmente.

### 7.3 Riesgos y limitaciones aceptadas

| Riesgo o limitación | Decisión aceptada en el MVP |
|---|---|
| XSS sobre `sessionStorage` | El access token se guarda en `sessionStorage` y es accesible desde JavaScript de la página; se acepta como compromiso del MVP. Se recomienda evitar inserción de HTML no confiable y no ampliar el alcance con refresh token. |
| Ausencia de refresh token | Cuando el access token expira, el usuario debe iniciar sesión de nuevo. |
| Ausencia de revocación inmediata del JWT | El logout es solo de lado cliente; un token robado o ya emitido sigue siendo válido hasta su expiración (60 minutos por defecto). |
| Ausencia de limitación de intentos de login | No hay rate limiting ni bloqueo temporal de cuentas en el MVP; no se amplía el alcance para añadirlo. |

## 8. Matriz de cobertura de funcionalidades solicitadas

| Módulo | Funcionalidad solicitada | Historia | Endpoint o realización |
|---|---|---|---|
| Autenticación | Registro de usuario | AUTH-01 | `POST /api/v1/auth/register` |
| Autenticación | Inicio de sesión | AUTH-02 | `POST /api/v1/auth/login` |
| Autenticación | Cierre de sesión | AUTH-03 | Cliente: limpiar `sessionStorage` y redirigir a `/login` |
| Autenticación | Recuperación del perfil | AUTH-04 | `GET /api/v1/auth/me` |
| Autenticación | Validación de credenciales | AUTH-05 | `POST /api/v1/auth/login` (`401`/`400`) |
| Autenticación | Protección de rutas | AUTH-06 | Seguridad de API, guard Angular e interceptor |
| Proyectos | Crear proyecto | PRJ-01 | `POST /api/v1/projects` |
| Proyectos | Listar proyectos propios | PRJ-02 | `GET /api/v1/projects` |
| Proyectos | Consultar proyecto | PRJ-03 | `GET /api/v1/projects/{id}` |
| Proyectos | Editar proyecto | PRJ-04 | `PUT /api/v1/projects/{id}` |
| Proyectos | Eliminar proyecto | PRJ-05 | `DELETE /api/v1/projects/{id}` |
| Tareas | Crear tarea dentro de un proyecto | TSK-01 | `POST /api/v1/projects/{projectId}/tasks` |
| Tareas | Listar tareas | TSK-02 | `GET /api/v1/projects/{projectId}/tasks` |
| Tareas | Consultar tarea | TSK-03 | `GET /api/v1/tasks/{id}` |
| Tareas | Editar tarea | TSK-04 | `PUT /api/v1/tasks/{id}` |
| Tareas | Eliminar tarea | TSK-05 | `DELETE /api/v1/tasks/{id}` |
| Tareas | Asignar prioridad | TSK-06 | `PUT /api/v1/tasks/{id}` (`priority`) |
| Tareas | Definir fecha límite | TSK-07 | `PUT /api/v1/tasks/{id}` (`dueDate`) |
| Tareas | Cambiar estado | TSK-08 | `PATCH /api/v1/tasks/{id}/status` |
| Kanban | Mostrar columnas `TODO`, `IN_PROGRESS` y `DONE` | KAN-01 | `/projects/:projectId/kanban` |
| Kanban | Mostrar las tareas correspondientes | KAN-02 | Columnas del tablero según `status` |
| Kanban | Cambiar estados | KAN-03 | Botones accesibles + `PATCH /api/v1/tasks/{id}/status` |
| Kanban | Arrastrar y soltar tarjetas | KAN-04 | Angular CDK + `PATCH /api/v1/tasks/{id}/status` |
| Kanban | Mantener sincronizado el estado con PostgreSQL | KAN-05 | Persistencia del `PATCH`, recarga y consultas |
| Kanban | Revertir movimientos cuando falle una petición | KAN-06 | Rollback en tablero + aviso de error |
| Dashboard | Total de proyectos | DASH-01 | `GET /api/v1/dashboard/summary` (`totalProjects`) |
| Dashboard | Total de tareas | DASH-02 | `GET /api/v1/dashboard/summary` (`totalTasks`) |
| Dashboard | Tareas pendientes | DASH-03 | `GET /api/v1/dashboard/summary` (`todoTasks`) |
| Dashboard | Tareas en progreso | DASH-04 | `GET /api/v1/dashboard/summary` (`inProgressTasks`) |
| Dashboard | Tareas completadas | DASH-05 | `GET /api/v1/dashboard/summary` (`doneTasks`) |
| Dashboard | Conteo por prioridad | DASH-06 | `GET /api/v1/dashboard/summary` (`lowPriorityTasks`, `mediumPriorityTasks`, `highPriorityTasks`) |
| Dashboard | Tareas vencidas | DASH-07 | `GET /api/v1/dashboard/summary` (`overdueTasks`) |
| Dashboard | Tareas próximas a vencer | DASH-08 | `GET /api/v1/dashboard/summary` (`dueSoonTasks`) |

## 9. Referencia funcional de DTOs y respuestas

Los nombres y campos siguientes son los aprobados en el diseño y sirven de referencia para los requisitos; el contrato REST definitivo se documenta en la Fase 3.

| DTO | Campos |
|---|---|
| `RegisterRequest` | `name`, `email`, `password` |
| `UserResponse` | `id`, `name`, `email`, `createdAt` |
| `LoginRequest` | `email`, `password` |
| `AuthResponse` | `accessToken`, `tokenType` (`"Bearer"`), `expiresIn` (segundos) |
| `ProjectRequest` | `name`, `description` |
| `ProjectResponse` | `id`, `name`, `description`, `createdAt`, `updatedAt` |
| `TaskRequest` | `title`, `description`, `priority`, `dueDate` |
| `TaskStatusRequest` | `status` |
| `TaskResponse` | `id`, `title`, `description`, `status`, `priority`, `dueDate`, `projectId`, `createdAt`, `updatedAt` |
| `PageResponse<T>` | `content`, `page`, `size`, `totalElements`, `totalPages` |
| `DashboardSummaryResponse` | `totalProjects`, `totalTasks`, `todoTasks`, `inProgressTasks`, `doneTasks`, `lowPriorityTasks`, `mediumPriorityTasks`, `highPriorityTasks`, `overdueTasks`, `dueSoonTasks` |

No se añaden endpoints, campos, roles, filtros ni funcionalidades distintas de las definidas en el diseño, el plan y este documento.

