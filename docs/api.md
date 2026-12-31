# DevTask — Contrato API REST (Fase 3)

- **Fecha:** 2026-12-31
- **Alcance:** contrato REST del MVP de DevTask, previo a la implementación del backend y del frontend.
- **Base de la API:** `/api/v1`
- **Fuentes aprobadas:**
  - `docs/superpowers/specs/2026-12-31-devtask-design.md`
  - `docs/superpowers/plans/2026-12-31-devtask-plan.md`
  - `docs/requirements.md`
  - `docs/setup.md`

Este documento define **15 endpoints**, sus DTOs, validaciones, códigos HTTP, errores, seguridad, paginación y reglas de propiedad. No crea código de aplicación, controladores, DTOs Java, migraciones ni archivos OpenAPI. No se añaden endpoints, campos, filtros, roles ni funcionalidades distintas de las aprobadas.

## 1. Configuración general

| Aspecto | Definición |
|---|---|
| Base API | `/api/v1` |
| Formato de intercambio | JSON (`application/json`), codificado en UTF-8. |
| Identificadores | UUID en formato canónico, representados como cadenas JSON. |
| Fechas | ISO-8601. `dueDate` usa `YYYY-MM-DD` (fecha sin hora). |
| Marcas de auditoría | `createdAt` y `updatedAt` en ISO-8601 UTC, por ejemplo `2026-12-31T10:15:30Z`. |
| Autenticación | JWT Bearer mediante `Authorization: Bearer <accessToken>` en las rutas protegidas. |
| Raíz de recursos | Proyectos en `/projects`; tareas anidadas en `/projects/{projectId}/tasks` y por identificador en `/tasks/{id}`; métricas en `/dashboard/summary`. |
| Campos desconocidos | El backend configura Jackson con `FAIL_ON_UNKNOWN_PROPERTIES=true`; un campo desconocido en el JSON de entrada responde `400`. |
| Respuestas sin contenido | Las eliminaciones exitosas responden `204 No Content` sin cuerpo. |
| Errores | Todos usan el JSON homogéneo de la sección 6, sin trazas ni detalles internos. |

Las rutas públicas y protegidas se detallan en la sección 5. La única ruta pública fuera de este contrato es `GET /actuator/health`; Swagger/OpenAPI es público únicamente en el perfil de desarrollo.

### 1.1 Resumen de los 15 endpoints

| ID | Método | Ruta completa | Autenticación | Éxito | Historias relacionadas |
|---|---|---|---|---|---|
| EP-01 | `POST` | `/api/v1/auth/register` | No | `201` | AUTH-01, AUTH-05 |
| EP-02 | `POST` | `/api/v1/auth/login` | No | `200` | AUTH-02, AUTH-05 |
| EP-03 | `GET` | `/api/v1/auth/me` | JWT | `200` | AUTH-04, AUTH-06 |
| EP-04 | `GET` | `/api/v1/projects` | JWT | `200` | PRJ-02 |
| EP-05 | `POST` | `/api/v1/projects` | JWT | `201` | PRJ-01 |
| EP-06 | `GET` | `/api/v1/projects/{id}` | JWT | `200` | PRJ-03 |
| EP-07 | `PUT` | `/api/v1/projects/{id}` | JWT | `200` | PRJ-04 |
| EP-08 | `DELETE` | `/api/v1/projects/{id}` | JWT | `204` | PRJ-05 |
| EP-09 | `GET` | `/api/v1/projects/{projectId}/tasks` | JWT | `200` | TSK-02, KAN-02 |
| EP-10 | `POST` | `/api/v1/projects/{projectId}/tasks` | JWT | `201` | TSK-01, TSK-06, TSK-07 |
| EP-11 | `GET` | `/api/v1/tasks/{id}` | JWT | `200` | TSK-03 |
| EP-12 | `PUT` | `/api/v1/tasks/{id}` | JWT | `200` | TSK-04, TSK-06, TSK-07 |
| EP-13 | `PATCH` | `/api/v1/tasks/{id}/status` | JWT | `200` | TSK-08, KAN-03, KAN-04, KAN-05 |
| EP-14 | `DELETE` | `/api/v1/tasks/{id}` | JWT | `204` | TSK-05 |
| EP-15 | `GET` | `/api/v1/dashboard/summary` | JWT | `200` | DASH-01 a DASH-08 |

No existen endpoints de logout, recuperación de contraseña, refresh token, miembros de proyecto, comentarios, etiquetas, subtareas ni historial. El cierre de sesión es de lado cliente.

## 2. DTOs

Los nombres JSON usan `camelCase`. Las reglas de obligatoriedad y nulabilidad se indican para el **JSON de entrada** o para el **JSON de respuesta** según corresponda.

### 2.1 Tipos comunes

| Tipo | Representación JSON | Detalle |
|---|---|---|
| UUID | `string` | UUID canónico, por ejemplo `"3f1c2a8e-6b7d-4c2f-9a10-5e8d7c6b5a41"`. |
| Fecha | `string` | `YYYY-MM-DD`; fecha de calendario válida, por ejemplo `"2027-01-15"`. |
| Fecha y hora | `string` | ISO-8601 en UTC con sufijo `Z`, por ejemplo `"2026-12-31T10:15:30Z"`. |
| Enumerado de estado | `string` | Uno de `TODO`, `IN_PROGRESS`, `DONE`. |
| Enumerado de prioridad | `string` | Uno de `LOW`, `MEDIUM`, `HIGH`. |
| Entero | `number` | Número entero JSON; en los DTOs de paginación y dashboard representa conteos no negativos. |

### 2.2 `RegisterRequest`

| Campo | Tipo JSON | Obligatorio | Nullable | Reglas |
|---|---|---|---|---|
| `name` | `string` | Sí | No | 2–100 caracteres; no vacío. |
| `email` | `string` | Sí | No | Formato de email válido; máximo 255 caracteres; se normaliza con `trim` y minúsculas antes de comprobar duplicados y persistir. |
| `password` | `string` | Sí | No | 8–64 caracteres y máximo 72 bytes en UTF-8; si supera 72 bytes se rechaza con `400` sin truncar. Se cifra con BCrypt strength 12 y nunca se devuelve. |

### 2.3 `UserResponse`

| Campo | Tipo JSON | Obligatorio en respuesta | Nullable | Reglas |
|---|---|---|---|---|
| `id` | `string` (UUID) | Sí | No | UUID del usuario. |
| `name` | `string` | Sí | No | Nombre del usuario. |
| `email` | `string` | Sí | No | Email normalizado con `trim` y minúsculas. |
| `createdAt` | `string` (fecha y hora UTC) | Sí | No | Fecha de creación en ISO-8601 UTC. |

`UserResponse` no incluye `password` ni `password_hash`.

### 2.4 `LoginRequest`

| Campo | Tipo JSON | Obligatorio | Nullable | Reglas |
|---|---|---|---|---|
| `email` | `string` | Sí | No | Formato de email válido; máximo 255 caracteres; se normaliza con `trim` y minúsculas. |
| `password` | `string` | Sí | No | Contraseña no vacía. Las credenciales incorrectas responden `401`; no se revela si el email existe. |

### 2.5 `AuthResponse`

| Campo | Tipo JSON | Obligatorio en respuesta | Nullable | Reglas |
|---|---|---|---|---|
| `accessToken` | `string` | Sí | No | JWT firmado con HMAC-SHA256. |
| `tokenType` | `string` | Sí | No | Valor constante `"Bearer"`. |
| `expiresIn` | `number` (entero) | Sí | No | Segundos de validez del token; con la configuración por defecto de 60 minutos es `3600`. |

`AuthResponse` no incluye el perfil del usuario, contraseña ni hash. El perfil se consulta después con `GET /api/v1/auth/me`.

### 2.6 `ProjectRequest`

| Campo | Tipo JSON | Obligatorio | Nullable | Reglas |
|---|---|---|---|---|
| `name` | `string` | Sí | No | 2–120 caracteres. |
| `description` | `string` | No | Sí | Máximo 2000 caracteres; si se omite o se envía `null`, la descripción queda sin valor. |

No incluye `ownerId`, `id`, fechas de auditoría ni ningún otro campo. Enviar un campo desconocido como `ownerId` responde `400`.

### 2.7 `ProjectResponse`

| Campo | Tipo JSON | Obligatorio en respuesta | Nullable | Reglas |
|---|---|---|---|---|
| `id` | `string` (UUID) | Sí | No | Identificador del proyecto. |
| `name` | `string` | Sí | No | Nombre del proyecto. |
| `description` | `string` | Sí (campo presente) | Sí | Descripción o `null`. |
| `createdAt` | `string` (fecha y hora UTC) | Sí | No | Fecha de creación en ISO-8601 UTC. |
| `updatedAt` | `string` (fecha y hora UTC) | Sí | No | Fecha de la última modificación en ISO-8601 UTC. |

### 2.8 `TaskRequest`

| Campo | Tipo JSON | Obligatorio | Nullable | Reglas |
|---|---|---|---|---|
| `title` | `string` | Sí | No | 2–160 caracteres. |
| `description` | `string` | No | Sí | Máximo 4000 caracteres; si se omite o se envía `null`, la descripción queda sin valor. |
| `priority` | `string` (enumerado) | Opcional en `POST`; obligatorio en `PUT` | No | Valores válidos: `LOW`, `MEDIUM`, `HIGH`. En `POST`, si se omite se asigna `MEDIUM`; en `PUT` no se aplica ese valor por defecto y debe enviarse un valor válido. |
| `dueDate` | `string` (fecha) | No | Sí | Formato `YYYY-MM-DD` y fecha válida; si se omite o se envía `null`, la tarea queda sin fecha límite. |

`TaskRequest` **no contiene `status`**. El estado inicial de una tarea creada es siempre `TODO`; el estado solo se modifica con `PATCH /api/v1/tasks/{id}/status` mediante `TaskStatusRequest`. Enviar `status` u otro campo desconocido en `POST` o `PUT` responde `400`. Tampoco incluye `id`, `projectId`, `ownerId` ni fechas de auditoría.

### 2.9 `TaskStatusRequest`

| Campo | Tipo JSON | Obligatorio | Nullable | Reglas |
|---|---|---|---|---|
| `status` | `string` (enumerado) | Sí | No | Valores válidos: `TODO`, `IN_PROGRESS`, `DONE`. Cualquier transición entre estos valores es válida. |

Es el único DTO que modifica el estado de una tarea. Un estado ausente o desconocido responde `400` y no cambia la tarea.

### 2.10 `TaskResponse`

| Campo | Tipo JSON | Obligatorio en respuesta | Nullable | Reglas |
|---|---|---|---|---|
| `id` | `string` (UUID) | Sí | No | Identificador de la tarea. |
| `title` | `string` | Sí | No | Título de la tarea. |
| `description` | `string` | Sí (campo presente) | Sí | Descripción o `null`. |
| `status` | `string` | Sí | No | `TODO`, `IN_PROGRESS` o `DONE`. |
| `priority` | `string` | Sí | No | `LOW`, `MEDIUM` o `HIGH`. |
| `dueDate` | `string` | Sí (campo presente) | Sí | Fecha `YYYY-MM-DD` o `null`. |
| `projectId` | `string` (UUID) | Sí | No | Identificador del proyecto al que pertenece la tarea. |
| `createdAt` | `string` (fecha y hora UTC) | Sí | No | Fecha de creación en ISO-8601 UTC. |
| `updatedAt` | `string` (fecha y hora UTC) | Sí | No | Fecha de la última modificación en ISO-8601 UTC. |

### 2.11 `PageResponse<T>`

| Campo | Tipo JSON | Obligatorio en respuesta | Nullable | Reglas |
|---|---|---|---|---|
| `content` | `array<T>` | Sí | No | Elementos de la página solicitada; puede ser un arreglo vacío. `T` es `ProjectResponse` o `TaskResponse` según el endpoint. |
| `page` | `number` (entero) | Sí | No | Número de página solicitado, base 0. |
| `size` | `number` (entero) | Sí | No | Tamaño de página solicitado, entre 1 y 100. |
| `totalElements` | `number` (entero) | Sí | No | Total de elementos que cumplen la consulta, no solo los de esta página. |
| `totalPages` | `number` (entero) | Sí | No | Total de páginas para el tamaño solicitado. |

Ejemplo de estructura:

```json
{
  "content": [],
  "page": 0,
  "size": 20,
  "totalElements": 0,
  "totalPages": 0
}
```

### 2.12 `DashboardSummaryResponse`

| Campo | Tipo JSON | Obligatorio en respuesta | Nullable | Semántica resumida |
|---|---|---|---|---|
| `totalProjects` | `number` (entero) | Sí | No | Total de proyectos propios. |
| `totalTasks` | `number` (entero) | Sí | No | Total de tareas propias. |
| `todoTasks` | `number` (entero) | Sí | No | Tareas propias con estado `TODO`. |
| `inProgressTasks` | `number` (entero) | Sí | No | Tareas propias con estado `IN_PROGRESS`. |
| `doneTasks` | `number` (entero) | Sí | No | Tareas propias con estado `DONE`. |
| `lowPriorityTasks` | `number` (entero) | Sí | No | Tareas propias con prioridad `LOW`, en cualquier estado. |
| `mediumPriorityTasks` | `number` (entero) | Sí | No | Tareas propias con prioridad `MEDIUM`, en cualquier estado. |
| `highPriorityTasks` | `number` (entero) | Sí | No | Tareas propias con prioridad `HIGH`, en cualquier estado. |
| `overdueTasks` | `number` (entero) | Sí | No | Tareas propias no `DONE` con `dueDate` anterior a hoy UTC. |
| `dueSoonTasks` | `number` (entero) | Sí | No | Tareas propias no `DONE` con `dueDate` entre hoy UTC y hoy UTC + 7 días, ambos inclusive. |

La definición completa y la política UTC se encuentran en la sección 8.

## 3. Convenciones de entrada y salida

- Los cuerpos de petición y las respuestas con contenido usan `Content-Type: application/json`.
- Los campos desconocidos en cualquier DTO se rechazan con `400` (`FAIL_ON_UNKNOWN_PROPERTIES=true`).
- Un JSON mal formado, con tipos incorrectos o con campos obligatorios ausentes responde `400`.
- Los UUID de ruta se validan antes de resolver el recurso: un UUID inválido responde `400`.
- Los DTOs de respuesta incluyen todos sus campos; `description` y `dueDate` pueden ser `null`, pero el campo correspondiente está definido en el DTO.
- Las fechas de auditoría se expresan en UTC con sufijo `Z`; no se envían fechas locales del navegador.
- No se admiten campos de propiedad en las peticiones: el propietario se deriva siempre del UUID `sub` del JWT autenticado.
- Los errores nunca incluyen trazas, excepciones internas ni detalles de implementación.

## 4. Paginación, filtros y ordenación

La paginación y la ordenación se aplican a `GET /api/v1/projects` (EP-04) y a `GET /api/v1/projects/{projectId}/tasks` (EP-09). Los filtros solo se aplican al listado de tareas (EP-09).

### 4.1 Parámetros comunes de paginación

| Parámetro | Tipo | Obligatorio | Valor por defecto | Regla | Respuesta ante valor inválido |
|---|---|---|---|---|---|
| `page` | entero | No | `0` | Número de página basado en 0; debe ser `>= 0`. | `400 Bad Request`. |
| `size` | entero | No | `20` | Debe estar entre `1` y `100`, ambos inclusive. | `400 Bad Request` si es `0`, negativo, mayor que `100` o no es entero. |
| `sort` | texto | No | `updatedAt,desc` | Formato `campo,dirección`; el campo debe pertenecer a la lista blanca del recurso y la dirección debe ser `asc` o `desc`. | `400 Bad Request` si el campo o la dirección no están permitidos. |

Las respuestas de listado usan `PageResponse<T>` con `content`, `page`, `size`, `totalElements` y `totalPages`. Una página sin elementos responde `200` con `content: []` y los totales coherentes.

### 4.2 Ordenación permitida para proyectos

| Campo JSON de `sort` | Columna de base de datos | Direcciones permitidas |
|---|---|---|
| `name` | `projects.name` | `asc`, `desc` |
| `createdAt` | `projects.created_at` | `asc`, `desc` |
| `updatedAt` | `projects.updated_at` | `asc`, `desc` |

Lista blanca de `sort` para proyectos: `name`, `createdAt`, `updatedAt`. Cualquier otro campo, o una dirección distinta de `asc` o `desc`, responde `400`. Sin `sort`, el orden es `updatedAt,desc`. No se definen filtros para proyectos en el MVP.

Ejemplo: `GET /api/v1/projects?page=0&size=20&sort=name,asc`.

### 4.3 Ordenación y filtros permitidos para tareas

| Campo JSON de `sort` | Columna de base de datos | Direcciones permitidas |
|---|---|---|
| `title` | `tasks.title` | `asc`, `desc` |
| `dueDate` | `tasks.due_date` | `asc`, `desc` |
| `priority` | `tasks.priority` | `asc`, `desc` |
| `status` | `tasks.status` | `asc`, `desc` |
| `createdAt` | `tasks.created_at` | `asc`, `desc` |
| `updatedAt` | `tasks.updated_at` | `asc`, `desc` |

Lista blanca de `sort` para tareas: `title`, `dueDate`, `priority`, `status`, `createdAt`, `updatedAt`. Cualquier otro campo, o una dirección distinta de `asc` o `desc`, responde `400`. Sin `sort`, el orden es `updatedAt,desc`.

Filtros opcionales de tareas:

| Parámetro | Tipo | Obligatorio | Valores válidos | Combinación | Respuesta ante valor inválido |
|---|---|---|---|---|---|
| `status` | texto | No | `TODO`, `IN_PROGRESS`, `DONE` | Si se envía junto con `priority`, se aplican ambos con AND. | `400 Bad Request` si el valor es desconocido. |
| `priority` | texto | No | `LOW`, `MEDIUM`, `HIGH` | Si se envía junto con `status`, se aplican ambos con AND. | `400 Bad Request` si el valor es desconocido. |

Ejemplo: `GET /api/v1/projects/{projectId}/tasks?status=TODO&priority=HIGH&page=0&size=20&sort=dueDate,asc`.

### 4.4 Respuesta ante paginación, filtros u ordenación inválidos

- Un `page` negativo, no entero o con formato inválido responde `400`.
- Un `size` fuera de `1..100`, no entero o con formato inválido responde `400`.
- Un `sort` con campo fuera de la lista blanca del recurso, o con dirección distinta de `asc` o `desc`, responde `400`.
- Un filtro `status` o `priority` con valor desconocido responde `400`.
- Un `projectId` inválido en la ruta de tareas responde `400`.
- Los errores de validación de parámetros usan el JSON homogéneo de la sección 6, con `fieldErrors` cuando corresponda al parámetro o campo afectado.
- Un valor inválido no produce una respuesta parcial: la petición se rechaza completa.

## 5. Seguridad

### 5.1 Rutas públicas y protegidas

| Ruta | Método | Acceso | Observación |
|---|---|---|---|
| `/api/v1/auth/register` | `POST` | Público | Registro de usuario. |
| `/api/v1/auth/login` | `POST` | Público | Inicio de sesión y emisión del JWT. |
| `/api/v1/auth/me` | `GET` | Protegido con JWT | Devuelve el perfil del usuario del token. |
| `/api/v1/projects`, `/api/v1/projects/**` | Todos los definidos | Protegido con JWT | Requiere `Authorization: Bearer <accessToken>`. |
| `/api/v1/tasks`, `/api/v1/tasks/**` | Todos los definidos | Protegido con JWT | Requiere `Authorization: Bearer <accessToken>`. |
| `/api/v1/dashboard/**` | Todos los definidos | Protegido con JWT | Requiere `Authorization: Bearer <accessToken>`. |
| `/actuator/health` | `GET` | Público | Fuera de los 15 endpoints de negocio; expone únicamente `health` con `show-details=never`. |
| `/v3/api-docs/**`, `/swagger-ui/**`, `/swagger-ui.html` | `GET` | Público solo en desarrollo | En otros perfiles no es público. |

El resto de `/api/**` requiere un JWT válido. No existe endpoint de logout ni de refresh token.

### 5.2 Validación del JWT

- Las rutas protegidas reciben el token en el header `Authorization: Bearer <accessToken>`.
- La emisión y validación usan los componentes estándar de Spring Security OAuth2 Resource Server y Nimbus: `JwtEncoder` para emitir en el login y `JwtDecoder` para validar los tokens Bearer. No existe un filtro JWT completo propio.
- Algoritmo: HMAC-SHA256.
- Secreto: variable de entorno `JWT_SECRET`, obligatoria, de al menos 32 bytes aleatorios y sin valor por defecto. Si falta o no cumple el mínimo, la aplicación falla al arrancar.
- Emisor esperado: `devtask`.
- Claims del token: `sub` (UUID del usuario), `email`, `iss` (`devtask`), `iat` y `exp`.
- Expiración configurable con `JWT_EXPIRATION_MINUTES`, 60 minutos por defecto.
- El `JwtDecoder` valida formato, firma, expiración y emisor. Un token ausente, malformado, manipulado, expirado o con firma o emisor inválidos produce `401`.
- La seguridad es stateless: `SessionCreationPolicy.STATELESS`, sin sesión HTTP ni `JSESSIONID`; `formLogin` y `httpBasic` están deshabilitados y CSRF está deshabilitado por ser una API basada en Bearer sin cookies de sesión.
- El `SecurityContext` contiene la autenticación basada en el JWT; los servicios obtienen el UUID del usuario desde el claim `sub` del token autenticado.
- El frontend guarda el access token en `sessionStorage`, lo limpia al recibir `401` en una petición protegida y consulta `/api/v1/auth/me` tras el login y al restaurar la sesión.
- El logout es de lado cliente: elimina token y perfil de `sessionStorage` y navega a `/login`, pero no revoca el token en el servidor. Un token emitido sigue siendo válido hasta su expiración.
- No hay refresh token; al expirar el access token el usuario debe iniciar sesión de nuevo.

### 5.3 Respuestas de autenticación y autorización

| Situación | Respuesta | Componente o regla |
|---|---|---|
| Falta el header `Authorization`, el esquema no es Bearer o el token es inválido, expirado, manipulado, o tiene firma o emisor inválidos | `401 Unauthorized` con JSON homogéneo | `AuthenticationEntryPoint`. |
| Usuario válido en el token pero que ya no existe al consultar `/api/v1/auth/me` | `401 Unauthorized` con JSON homogéneo | Servicio de autenticación/perfil. |
| Email no registrado o contraseña incorrecta en el login | `401 Unauthorized` con mensaje genérico | No revela si el email existe. |
| Usuario autenticado sin autoridad suficiente para una ruta que la exige | `403 Forbidden` con JSON homogéneo | `AccessDeniedHandler`. |
| Proyecto o tarea ajeno, o recurso inexistente | `404 Not Found` con JSON homogéneo | Verificación de propiedad en la capa `service`. |

`403` queda reservado para autorización insuficiente de un usuario autenticado detectada por `AccessDeniedHandler`. Un recurso ajeno o inexistente **no** responde `403`, sino `404`, para no revelar su existencia.

### 5.4 Verificación de propiedad en la capa `service`

- Todas las consultas de proyectos filtran por `owner_id` correspondiente al UUID `sub` del JWT autenticado.
- Las tareas se autorizan comprobando que su proyecto asociado pertenece al usuario autenticado.
- La verificación de propiedad se realiza en la capa `service`, no solo en el controlador.
- El propietario de un proyecto se obtiene del JWT; nunca se acepta un `ownerId` enviado por el cliente. El propietario no cambia al editar un proyecto.
- Los listados de proyectos y tareas y el dashboard excluyen datos de otros usuarios.
- Un recurso ajeno y uno inexistente son indistinguibles para el cliente: ambos responden `404` sin datos del recurso.
- La creación de tareas dentro de un proyecto ajeno o inexistente responde `404`.
- El cambio de estado, la edición y la eliminación de tareas exigen que el proyecto de la tarea pertenezca al usuario autenticado.

### 5.5 Credenciales y datos sensibles

- Las contraseñas se cifran con BCrypt strength 12; nunca se almacenan en texto plano, no se registran en logs y no se devuelven en respuestas.
- `RegisterRequest.password` y `LoginRequest.password` no aparecen en respuestas ni en mensajes de error.
- Las respuestas de usuario nunca incluyen `password` ni `password_hash`.
- El login devuelve únicamente `accessToken`, `tokenType` y `expiresIn`.
- Los errores no exponen trazas, excepciones internas ni detalles de implementación.
- Los secretos (`JWT_SECRET`, `DB_PASSWORD`, etc.) se obtienen de variables de entorno y no se versionan.

## 6. Formato de errores

Todos los errores, incluidos `401` y `403` de seguridad, usan el siguiente JSON homogéneo:

| Campo | Tipo JSON | Obligatorio | Descripción |
|---|---|---|---|
| `timestamp` | `string` (fecha y hora UTC) | Sí | Momento del error en ISO-8601 UTC. |
| `status` | `number` (entero) | Sí | Código HTTP: `400`, `401`, `403`, `404` o `409`. |
| `error` | `string` | Sí | Nombre del estado HTTP, por ejemplo `Bad Request`, `Unauthorized`, `Forbidden`, `Not Found` o `Conflict`. |
| `message` | `string` | Sí | Mensaje seguro y comprensible; no expone trazas ni detalles internos. |
| `path` | `string` | Sí | Ruta de la petición que produjo el error. |
| `fieldErrors` | `array<object>` | Cuando aplique | Errores de validación por campo. Cada elemento tiene `field` (`string`) y `message` (`string`). Se incluye cuando existen errores asociados a campos; en errores sin errores por campo se omite. |

No se incluyen trazas, nombres de clases, consultas SQL, credenciales ni detalles de implementación. En errores de validación con varios campos, `fieldErrors` contiene una entrada por campo afectado.

### 6.1 Ejemplo `400 Bad Request` con errores por campo

```json
{
  "timestamp": "2026-12-31T10:20:00Z",
  "status": 400,
  "error": "Bad Request",
  "message": "Error de validación",
  "path": "/api/v1/projects",
  "fieldErrors": [
    {
      "field": "name",
      "message": "debe tener entre 2 y 120 caracteres"
    },
    {
      "field": "description",
      "message": "debe tener como máximo 2000 caracteres"
    }
  ]
}
```

### 6.2 Ejemplo `401 Unauthorized`

```json
{
  "timestamp": "2026-12-31T10:21:00Z",
  "status": 401,
  "error": "Unauthorized",
  "message": "No autenticado o token inválido",
  "path": "/api/v1/auth/me"
}
```

Para credenciales incorrectas en el login, el mensaje es genérico y no revela si el email existe, por ejemplo `"Credenciales inválidas"`.

### 6.3 Ejemplo `403 Forbidden`

```json
{
  "timestamp": "2026-12-31T10:22:00Z",
  "status": 403,
  "error": "Forbidden",
  "message": "Acceso denegado",
  "path": "/api/v1/projects"
}
```

### 6.4 Ejemplo `404 Not Found`

```json
{
  "timestamp": "2026-12-31T10:23:00Z",
  "status": 404,
  "error": "Not Found",
  "message": "Recurso no encontrado",
  "path": "/api/v1/projects/8b6f0d2c-4e1a-4f5b-9c7d-2a3b4c5d6e7f"
}
```

El mismo formato y mensaje genérico se usa tanto si el recurso no existe como si pertenece a otro usuario.

### 6.5 Ejemplo `409 Conflict`

```json
{
  "timestamp": "2026-12-31T10:24:00Z",
  "status": 409,
  "error": "Conflict",
  "message": "El email ya está registrado",
  "path": "/api/v1/auth/register"
}
```

## 7. Endpoints

Cada endpoint documenta identificador, método, ruta, descripción, autenticación, headers, parámetros de ruta y consulta, cuerpo de entrada cuando corresponde, respuesta de éxito, códigos HTTP posibles, errores esperados y reglas de propiedad o autorización. Los ejemplos usan datos ficticios.

### 7.1 Autenticación

#### EP-01 — Registro de usuario

| Atributo | Valor |
|---|---|
| Identificador | EP-01 |
| Método HTTP | `POST` |
| Ruta | `/api/v1/auth/register` |
| Descripción | Registra una cuenta nueva con nombre, email y contraseña, normaliza el email, cifra la contraseña con BCrypt strength 12 y devuelve el perfil público. |
| Autenticación | No requerida. Ruta pública. |
| Historias relacionadas | AUTH-01, AUTH-05 |

**Headers**

| Header | Obligatorio | Valor |
|---|---|---|
| `Content-Type` | Sí | `application/json` |
| `Accept` | No | `application/json` |

**Parámetros de ruta:** ninguno.

**Parámetros de consulta:** ninguno.

**Cuerpo de entrada (`RegisterRequest`)**

```json
{
  "name": "Ana Pérez",
  "email": "  Ana.Perez@Example.com ",
  "password": "ClaveSegura#2026"
}
```

**Respuesta de éxito `201 Created` (`UserResponse`)**

```json
{
  "id": "3f1c2a8e-6b7d-4c2f-9a10-5e8d7c6b5a41",
  "name": "Ana Pérez",
  "email": "ana.perez@example.com",
  "createdAt": "2026-12-31T10:00:00Z"
}
```

**Códigos HTTP posibles**

| Código | Cuándo |
|---|---|
| `201 Created` | Cuenta creada correctamente. |
| `400 Bad Request` | `name`, `email` o `password` ausente o inválido; contraseña fuera de 8–64 caracteres o de más de 72 bytes UTF-8; email de más de 255 caracteres; tipos incorrectos; JSON mal formado; campo desconocido. |
| `409 Conflict` | Ya existe una cuenta con el mismo email tras normalizar (`trim` y minúsculas), o PostgreSQL rechaza la restricción única `lower(email)`. |

**Errores esperados**

- `400` con `fieldErrors` para los campos inválidos; no se crea la cuenta ni se trunca la contraseña.
- `409` con el JSON homogéneo; no se crea un segundo usuario.
- La respuesta de error nunca incluye la contraseña recibida ni detalles internos.

**Propiedad y autorización**

- Ruta pública; no requiere JWT.
- El `id` se genera en la aplicación y el propietario de la nueva cuenta es el propio usuario creado.
- No se acepta ni se devuelve `password_hash`; la contraseña solo se usa para calcular el hash BCrypt y se descarta.
- Un campo desconocido como `role`, `id` o `ownerId` en el cuerpo se rechaza con `400`.

#### EP-02 — Inicio de sesión

| Atributo | Valor |
|---|---|
| Identificador | EP-02 |
| Método HTTP | `POST` |
| Ruta | `/api/v1/auth/login` |
| Descripción | Autentica las credenciales y emite un access token JWT. No devuelve el perfil del usuario. |
| Autenticación | No requerida. Ruta pública. |
| Historias relacionadas | AUTH-02, AUTH-05 |

**Headers**

| Header | Obligatorio | Valor |
|---|---|---|
| `Content-Type` | Sí | `application/json` |
| `Accept` | No | `application/json` |

**Parámetros de ruta:** ninguno.

**Parámetros de consulta:** ninguno.

**Cuerpo de entrada (`LoginRequest`)**

```json
{
  "email": "  ANA.PEREZ@example.com ",
  "password": "ClaveSegura#2026"
}
```

El email se normaliza con `trim` y minúsculas antes de comparar las credenciales.

**Respuesta de éxito `200 OK` (`AuthResponse`)**

```json
{
  "accessToken": "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJzdWIiOiIzZjFjMmE4ZS02YjdkLTRjMmYtOWExMC01ZThkN2M2YjVhNDEiLCJlbWFpbCI6ImFuYS5wZXJlekBleGFtcGxlLmNvbSIsImlzcyI6ImRldnRhc2siLCJpYXQiOjE3OTg3MDQ4MDAsImV4cCI6MTc5ODcwODQwMH0.firma-ejemplo-no-valida",
  "tokenType": "Bearer",
  "expiresIn": 3600
}
```

**Códigos HTTP posibles**

| Código | Cuándo |
|---|---|
| `200 OK` | Credenciales correctas; se emite el token. |
| `400 Bad Request` | Campos obligatorios ausentes, email con formato inválido, tipos incorrectos, JSON mal formado o campo desconocido. |
| `401 Unauthorized` | Email no registrado o contraseña incorrecta; mensaje genérico sin revelar si el email existe. |

**Errores esperados**

- `400` con `fieldErrors` cuando corresponda; no se emite token.
- `401` con el JSON homogéneo y sin token; el mensaje no distingue entre email inexistente y contraseña incorrecta.

**Propiedad y autorización**

- Ruta pública; no requiere JWT.
- El token se emite para el usuario cuyas credenciales coinciden con el email normalizado.
- El token contiene los claims `sub` (UUID del usuario), `email`, `iss` (`devtask`), `iat` y `exp`; el algoritmo es HMAC-SHA256 y la expiración respeta `JWT_EXPIRATION_MINUTES` (60 minutos por defecto).
- La respuesta no incluye perfil, contraseña ni hash. El perfil se obtiene después con EP-03.
- Credenciales incorrectas no crean sesión HTTP ni cookie; la API es stateless.

#### EP-03 — Consulta del perfil del usuario autenticado

| Atributo | Valor |
|---|---|
| Identificador | EP-03 |
| Método HTTP | `GET` |
| Ruta | `/api/v1/auth/me` |
| Descripción | Devuelve el perfil público del usuario autenticado a partir del claim `sub` del JWT. |
| Autenticación | Requerida. JWT Bearer válido. |
| Historias relacionadas | AUTH-04, AUTH-06 |

**Headers**

| Header | Obligatorio | Valor |
|---|---|---|
| `Authorization` | Sí | `Bearer <accessToken>` |
| `Accept` | No | `application/json` |

**Parámetros de ruta:** ninguno.

**Parámetros de consulta:** ninguno.

**Cuerpo de entrada:** ninguno.

**Respuesta de éxito `200 OK` (`UserResponse`)**

```json
{
  "id": "3f1c2a8e-6b7d-4c2f-9a10-5e8d7c6b5a41",
  "name": "Ana Pérez",
  "email": "ana.perez@example.com",
  "createdAt": "2026-12-31T10:00:00Z"
}
```

**Códigos HTTP posibles**

| Código | Cuándo |
|---|---|
| `200 OK` | Token válido y usuario existente. |
| `401 Unauthorized` | Token ausente, malformado, manipulado, expirado, con firma o emisor inválidos, o usuario del claim `sub` inexistente. |
| `403 Forbidden` | Usuario autenticado sin la autoridad exigida por la ruta, según `AccessDeniedHandler`. |

**Errores esperados**

- `401` con el JSON homogéneo cuando falla la autenticación o el usuario ya no existe; no se devuelven datos del perfil.
- `403` con el JSON homogéneo si el usuario autenticado carece de autoridad suficiente.

**Propiedad y autorización**

- Ruta protegida; requiere JWT válido.
- Solo se devuelve el perfil del usuario identificado por el claim `sub`; no se acepta un identificador de usuario por ruta, query o cuerpo.
- La respuesta contiene únicamente `id`, `name`, `email` y `createdAt`; nunca contraseña ni hash.

#### EP-04 — Listar proyectos propios

| Atributo | Valor |
|---|---|
| Identificador | EP-04 |
| Método HTTP | `GET` |
| Ruta | `/api/v1/projects` |
| Descripción | Devuelve una página de proyectos cuyo propietario es el usuario autenticado. |
| Autenticación | Requerida. JWT Bearer válido. |
| Historias relacionadas | PRJ-02 |

**Headers**

| Header | Obligatorio | Valor |
|---|---|---|
| `Authorization` | Sí | `Bearer <accessToken>` |
| `Accept` | No | `application/json` |

**Parámetros de ruta:** ninguno.

**Parámetros de consulta**

| Parámetro | Tipo | Obligatorio | Valor por defecto | Reglas |
|---|---|---|---|---|
| `page` | entero | No | `0` | `>= 0`. |
| `size` | entero | No | `20` | Entre `1` y `100`. |
| `sort` | texto | No | `updatedAt,desc` | Lista blanca: `name`, `createdAt`, `updatedAt`; dirección `asc` o `desc`. |

No se definen filtros para proyectos. Ejemplo: `GET /api/v1/projects?page=0&size=20&sort=updatedAt,desc`.

**Cuerpo de entrada:** ninguno.

**Respuesta de éxito `200 OK` (`PageResponse<ProjectResponse>`)**

```json
{
  "content": [
    {
      "id": "8b6f0d2c-4e1a-4f5b-9c7d-2a3b4c5d6e7f",
      "name": "Portal de clientes",
      "description": "Rediseño del portal de autoservicio.",
      "createdAt": "2026-12-31T10:05:00Z",
      "updatedAt": "2026-12-31T10:15:00Z"
    }
  ],
  "page": 0,
  "size": 20,
  "totalElements": 1,
  "totalPages": 1
}
```

**Códigos HTTP posibles**

| Código | Cuándo |
|---|---|
| `200 OK` | Listado devuelto, incluso si está vacío. |
| `400 Bad Request` | `page` inválido, `size` fuera de rango o no entero, o `sort` con campo o dirección no permitidos. |
| `401 Unauthorized` | Token ausente, inválido o expirado. |
| `403 Forbidden` | Usuario autenticado sin la autoridad exigida por la ruta, según `AccessDeniedHandler`. |

**Errores esperados**

- `400` con el JSON homogéneo y `fieldErrors` para el parámetro inválido cuando corresponda.
- `401` con el JSON homogéneo; no se devuelven proyectos.
- `403` con el JSON homogéneo si el usuario autenticado carece de autoridad suficiente.

**Propiedad y autorización**

- Ruta protegida; requiere JWT válido.
- La consulta filtra obligatoriamente por `owner_id` igual al UUID `sub` del JWT.
- `content` y los totales incluyen únicamente proyectos propios; los proyectos de otros usuarios no aparecen.
- Un usuario sin proyectos recibe `200` con `content: []`, `totalElements: 0` y paginación coherente.
- No se acepta `ownerId` ni otro filtro de propiedad por query.

#### EP-05 — Crear proyecto

| Atributo | Valor |
|---|---|
| Identificador | EP-05 |
| Método HTTP | `POST` |
| Ruta | `/api/v1/projects` |
| Descripción | Crea un proyecto asociado al usuario autenticado. |
| Autenticación | Requerida. JWT Bearer válido. |
| Historias relacionadas | PRJ-01 |

**Headers**

| Header | Obligatorio | Valor |
|---|---|---|
| `Authorization` | Sí | `Bearer <accessToken>` |
| `Content-Type` | Sí | `application/json` |
| `Accept` | No | `application/json` |

**Parámetros de ruta:** ninguno.

**Parámetros de consulta:** ninguno.

**Cuerpo de entrada (`ProjectRequest`)**

```json
{
  "name": "Portal de clientes",
  "description": "Rediseño del portal de autoservicio."
}
```

También es válido `"description": null` u omitir `description`.

**Respuesta de éxito `201 Created` (`ProjectResponse`)**

```json
{
  "id": "8b6f0d2c-4e1a-4f5b-9c7d-2a3b4c5d6e7f",
  "name": "Portal de clientes",
  "description": "Rediseño del portal de autoservicio.",
  "createdAt": "2026-12-31T10:05:00Z",
  "updatedAt": "2026-12-31T10:05:00Z"
}
```

**Códigos HTTP posibles**

| Código | Cuándo |
|---|---|
| `201 Created` | Proyecto creado correctamente. |
| `400 Bad Request` | `name` ausente o fuera de 2–120 caracteres; `description` de más de 2000 caracteres o de tipo incorrecto; JSON mal formado; campo desconocido como `ownerId`, `id` o fechas de auditoría. |
| `401 Unauthorized` | Token ausente, inválido o expirado. |
| `403 Forbidden` | Usuario autenticado sin la autoridad exigida por la ruta, según `AccessDeniedHandler`. |

**Errores esperados**

- `400` con `fieldErrors` para los campos inválidos; no se crea el proyecto.
- `401` con el JSON homogéneo; no se crea el proyecto.
- `403` con el JSON homogéneo si el usuario autenticado carece de autoridad suficiente.

**Propiedad y autorización**

- Ruta protegida; requiere JWT válido.
- El propietario se deriva siempre del UUID `sub` del JWT y se guarda en `owner_id`; el cliente no puede elegirlo.
- Enviar `ownerId` u otro campo desconocido responde `400` y no crea el proyecto.
- El proyecto creado pertenece al usuario autenticado y será visible únicamente en sus listados.

#### EP-06 — Consultar proyecto propio

| Atributo | Valor |
|---|---|
| Identificador | EP-06 |
| Método HTTP | `GET` |
| Ruta | `/api/v1/projects/{id}` |
| Descripción | Devuelve los datos de un proyecto propio por su identificador. |
| Autenticación | Requerida. JWT Bearer válido. |
| Historias relacionadas | PRJ-03 |

**Headers**

| Header | Obligatorio | Valor |
|---|---|---|
| `Authorization` | Sí | `Bearer <accessToken>` |
| `Accept` | No | `application/json` |

**Parámetros de ruta**

| Parámetro | Tipo | Obligatorio | Reglas |
|---|---|---|---|
| `id` | UUID | Sí | UUID válido del proyecto. |

**Parámetros de consulta:** ninguno.

**Cuerpo de entrada:** ninguno.

**Respuesta de éxito `200 OK` (`ProjectResponse`)**

```json
{
  "id": "8b6f0d2c-4e1a-4f5b-9c7d-2a3b4c5d6e7f",
  "name": "Portal de clientes",
  "description": "Rediseño del portal de autoservicio.",
  "createdAt": "2026-12-31T10:05:00Z",
  "updatedAt": "2026-12-31T10:15:00Z"
}
```

**Códigos HTTP posibles**

| Código | Cuándo |
|---|---|
| `200 OK` | Proyecto propio encontrado. |
| `400 Bad Request` | `id` no es un UUID válido. |
| `401 Unauthorized` | Token ausente, inválido o expirado. |
| `403 Forbidden` | Usuario autenticado sin la autoridad exigida por la ruta, según `AccessDeniedHandler`. |
| `404 Not Found` | El proyecto no existe o pertenece a otro usuario. |

**Errores esperados**

- `400` con el JSON homogéneo si el UUID de ruta es inválido.
- `401` con el JSON homogéneo; no se devuelven datos.
- `403` con el JSON homogéneo si el usuario autenticado carece de autoridad suficiente.
- `404` con el JSON homogéneo, sin revelar si el proyecto existe o es ajeno, sin datos del proyecto.

**Propiedad y autorización**

- Ruta protegida; requiere JWT válido.
- El proyecto se busca verificando que `owner_id` corresponde al UUID `sub` del JWT en la capa `service`.
- Un proyecto ajeno y uno inexistente son indistinguibles: ambos responden `404`.

#### EP-07 — Editar proyecto propio

| Atributo | Valor |
|---|---|
| Identificador | EP-07 |
| Método HTTP | `PUT` |
| Ruta | `/api/v1/projects/{id}` |
| Descripción | Actualiza el nombre y la descripción de un proyecto propio sin modificar su propietario. |
| Autenticación | Requerida. JWT Bearer válido. |
| Historias relacionadas | PRJ-04 |

**Headers**

| Header | Obligatorio | Valor |
|---|---|---|
| `Authorization` | Sí | `Bearer <accessToken>` |
| `Content-Type` | Sí | `application/json` |
| `Accept` | No | `application/json` |

**Parámetros de ruta**

| Parámetro | Tipo | Obligatorio | Reglas |
|---|---|---|---|
| `id` | UUID | Sí | UUID válido del proyecto. |

**Parámetros de consulta:** ninguno.

**Cuerpo de entrada (`ProjectRequest`)**

```json
{
  "name": "Portal de clientes 2027",
  "description": "Rediseño y migración del portal de autoservicio."
}
```

También es válido `"description": null` u omitir `description`.

**Respuesta de éxito `200 OK` (`ProjectResponse`)**

```json
{
  "id": "8b6f0d2c-4e1a-4f5b-9c7d-2a3b4c5d6e7f",
  "name": "Portal de clientes 2027",
  "description": "Rediseño y migración del portal de autoservicio.",
  "createdAt": "2026-12-31T10:05:00Z",
  "updatedAt": "2026-12-31T10:30:00Z"
}
```

**Códigos HTTP posibles**

| Código | Cuándo |
|---|---|
| `200 OK` | Proyecto propio actualizado correctamente. |
| `400 Bad Request` | UUID de ruta inválido; `name` inválido o ausente; `description` de más de 2000 caracteres; JSON mal formado; campo desconocido como `ownerId`, `id` o fechas de auditoría. |
| `401 Unauthorized` | Token ausente, inválido o expirado. |
| `403 Forbidden` | Usuario autenticado sin la autoridad exigida por la ruta, según `AccessDeniedHandler`. |
| `404 Not Found` | El proyecto no existe o pertenece a otro usuario. |

**Errores esperados**

- `400` con `fieldErrors` para los campos inválidos; el proyecto no se modifica.
- `400` si se intenta enviar un propietario distinto mediante `ownerId` u otro campo desconocido.
- `401` con el JSON homogéneo; el proyecto no se modifica.
- `403` con el JSON homogéneo si el usuario autenticado carece de autoridad suficiente.
- `404` con el JSON homogéneo si el proyecto es ajeno o inexistente; no se modifica ningún proyecto.

**Propiedad y autorización**

- Ruta protegida; requiere JWT válido.
- El servicio verifica que el proyecto pertenece al usuario autenticado antes de actualizarlo.
- El propietario no cambia: `owner_id` permanece igual aunque el cuerpo intente influir en él; un `ownerId` enviado se rechaza como campo desconocido con `400`.

#### EP-08 — Eliminar proyecto propio

| Atributo | Valor |
|---|---|
| Identificador | EP-08 |
| Método HTTP | `DELETE` |
| Ruta | `/api/v1/projects/{id}` |
| Descripción | Elimina un proyecto propio. PostgreSQL elimina sus tareas mediante `ON DELETE CASCADE`. |
| Autenticación | Requerida. JWT Bearer válido. |
| Historias relacionadas | PRJ-05 |

**Headers**

| Header | Obligatorio | Valor |
|---|---|---|
| `Authorization` | Sí | `Bearer <accessToken>` |

**Parámetros de ruta**

| Parámetro | Tipo | Obligatorio | Reglas |
|---|---|---|---|
| `id` | UUID | Sí | UUID válido del proyecto. |

**Parámetros de consulta:** ninguno.

**Cuerpo de entrada:** ninguno.

**Respuesta de éxito `204 No Content`:** sin cuerpo.

**Códigos HTTP posibles**

| Código | Cuándo |
|---|---|
| `204 No Content` | Proyecto propio eliminado correctamente; también se eliminaron sus tareas por cascada. |
| `400 Bad Request` | `id` no es un UUID válido. |
| `401 Unauthorized` | Token ausente, inválido o expirado. |
| `403 Forbidden` | Usuario autenticado sin la autoridad exigida por la ruta, según `AccessDeniedHandler`. |
| `404 Not Found` | El proyecto no existe o pertenece a otro usuario. |

**Errores esperados**

- `400` con el JSON homogéneo si el UUID de ruta es inválido.
- `401` con el JSON homogéneo; no se elimina nada.
- `403` con el JSON homogéneo si el usuario autenticado carece de autoridad suficiente.
- `404` con el JSON homogéneo si el proyecto es ajeno o inexistente; no se elimina ningún proyecto ni tarea.

**Propiedad y autorización**

- Ruta protegida; requiere JWT válido.
- El servicio verifica que el proyecto pertenece al usuario autenticado y después elimina el proyecto.
- La eliminación de las tareas se delega en la clave foránea `tasks.project_id` con `ON DELETE CASCADE`; no se ejecutan borrados independientes de tareas desde JPA o SQL.
- Tras un `204`, una consulta posterior a `GET /api/v1/projects/{id}` y a las tareas del proyecto responde `404`.

#### EP-09 — Listar tareas de un proyecto propio

| Atributo | Valor |
|---|---|
| Identificador | EP-09 |
| Método HTTP | `GET` |
| Ruta | `/api/v1/projects/{projectId}/tasks` |
| Descripción | Devuelve una página de tareas del proyecto indicado, con filtros opcionales por estado y prioridad. |
| Autenticación | Requerida. JWT Bearer válido. |
| Historias relacionadas | TSK-02, KAN-02 |

**Headers**

| Header | Obligatorio | Valor |
|---|---|---|
| `Authorization` | Sí | `Bearer <accessToken>` |
| `Accept` | No | `application/json` |

**Parámetros de ruta**

| Parámetro | Tipo | Obligatorio | Reglas |
|---|---|---|---|
| `projectId` | UUID | Sí | UUID válido del proyecto propio. |

**Parámetros de consulta**

| Parámetro | Tipo | Obligatorio | Valor por defecto | Reglas |
|---|---|---|---|---|
| `page` | entero | No | `0` | `>= 0`. |
| `size` | entero | No | `20` | Entre `1` y `100`. |
| `sort` | texto | No | `updatedAt,desc` | Lista blanca: `title`, `dueDate`, `priority`, `status`, `createdAt`, `updatedAt`; dirección `asc` o `desc`. |
| `status` | texto | No | Sin filtro | Valores válidos: `TODO`, `IN_PROGRESS`, `DONE`. |
| `priority` | texto | No | Sin filtro | Valores válidos: `LOW`, `MEDIUM`, `HIGH`. |

Si se envían `status` y `priority`, se aplican ambos con AND. Ejemplo: `GET /api/v1/projects/8b6f0d2c-4e1a-4f5b-9c7d-2a3b4c5d6e7f/tasks?status=TODO&priority=HIGH&page=0&size=20&sort=dueDate,asc`.

**Cuerpo de entrada:** ninguno.

**Respuesta de éxito `200 OK` (`PageResponse<TaskResponse>`)**

```json
{
  "content": [
    {
      "id": "c1d2e3f4-a5b6-4c7d-8e9f-0a1b2c3d4e5f",
      "title": "Preparar guía de migración",
      "description": "Documentar los pasos para los equipos de soporte.",
      "status": "TODO",
      "priority": "HIGH",
      "dueDate": "2027-01-15",
      "projectId": "8b6f0d2c-4e1a-4f5b-9c7d-2a3b4c5d6e7f",
      "createdAt": "2026-12-31T10:40:00Z",
      "updatedAt": "2026-12-31T10:40:00Z"
    }
  ],
  "page": 0,
  "size": 20,
  "totalElements": 1,
  "totalPages": 1
}
```

**Códigos HTTP posibles**

| Código | Cuándo |
|---|---|
| `200 OK` | Listado devuelto, incluso si el proyecto no tiene tareas o los filtros no devuelven resultados. |
| `400 Bad Request` | `projectId` inválido; `page` inválido; `size` fuera de rango o no entero; `sort` con campo o dirección no permitidos; `status` o `priority` con valor desconocido. |
| `401 Unauthorized` | Token ausente, inválido o expirado. |
| `403 Forbidden` | Usuario autenticado sin la autoridad exigida por la ruta, según `AccessDeniedHandler`. |
| `404 Not Found` | El proyecto no existe o pertenece a otro usuario. |

**Errores esperados**

- `400` con el JSON homogéneo y `fieldErrors` cuando corresponda; no se devuelve una página parcial.
- `401` con el JSON homogéneo; no se devuelven tareas.
- `403` con el JSON homogéneo si el usuario autenticado carece de autoridad suficiente.
- `404` con el JSON homogéneo si el proyecto no existe o es ajeno; no se revela información del proyecto ni de sus tareas.

**Propiedad y autorización**

- Ruta protegida; requiere JWT válido.
- La capa `service` comprueba que el proyecto pertenece al usuario autenticado antes de listar sus tareas.
- `content` contiene únicamente tareas del proyecto indicado, que a su vez pertenece al usuario autenticado; no se incluyen tareas de otros proyectos ni de otros usuarios.
- Los totales `totalElements` y `totalPages` se calculan sobre el conjunto filtrado del proyecto propio.

#### EP-10 — Crear tarea dentro de un proyecto propio

| Atributo | Valor |
|---|---|
| Identificador | EP-10 |
| Método HTTP | `POST` |
| Ruta | `/api/v1/projects/{projectId}/tasks` |
| Descripción | Crea una tarea dentro de un proyecto propio. La tarea nace en estado `TODO`. |
| Autenticación | Requerida. JWT Bearer válido. |
| Historias relacionadas | TSK-01, TSK-06, TSK-07 |

**Headers**

| Header | Obligatorio | Valor |
|---|---|---|
| `Authorization` | Sí | `Bearer <accessToken>` |
| `Content-Type` | Sí | `application/json` |
| `Accept` | No | `application/json` |

**Parámetros de ruta**

| Parámetro | Tipo | Obligatorio | Reglas |
|---|---|---|---|
| `projectId` | UUID | Sí | UUID válido de un proyecto propio. |

**Parámetros de consulta:** ninguno.

**Cuerpo de entrada (`TaskRequest`)**

```json
{
  "title": "Preparar guía de migración",
  "description": "Documentar los pasos para los equipos de soporte.",
  "priority": "HIGH",
  "dueDate": "2027-01-15"
}
```

Si se omite `priority`, se asigna `MEDIUM`. Si se omite `description` o `dueDate`, o se envían como `null`, la tarea queda sin descripción o sin fecha límite respectivamente. El cuerpo no admite `status`, `projectId`, `id` ni campos de auditoría.

**Respuesta de éxito `201 Created` (`TaskResponse`)**

```json
{
  "id": "c1d2e3f4-a5b6-4c7d-8e9f-0a1b2c3d4e5f",
  "title": "Preparar guía de migración",
  "description": "Documentar los pasos para los equipos de soporte.",
  "status": "TODO",
  "priority": "HIGH",
  "dueDate": "2027-01-15",
  "projectId": "8b6f0d2c-4e1a-4f5b-9c7d-2a3b4c5d6e7f",
  "createdAt": "2026-12-31T10:40:00Z",
  "updatedAt": "2026-12-31T10:40:00Z"
}
```

**Códigos HTTP posibles**

| Código | Cuándo |
|---|---|
| `201 Created` | Tarea creada correctamente con estado inicial `TODO`. |
| `400 Bad Request` | `projectId` inválido; `title` ausente o fuera de 2–160 caracteres; `description` de más de 4000 caracteres; `priority` inválida; `dueDate` con formato distinto de `YYYY-MM-DD` o fecha inexistente; JSON mal formado; campo desconocido como `status` o `projectId` en el cuerpo. |
| `401 Unauthorized` | Token ausente, inválido o expirado. |
| `403 Forbidden` | Usuario autenticado sin la autoridad exigida por la ruta, según `AccessDeniedHandler`. |
| `404 Not Found` | El proyecto no existe o pertenece a otro usuario. |

**Errores esperados**

- `400` con `fieldErrors` para los campos inválidos; no se crea la tarea.
- `400` si el cuerpo incluye `status`, aunque su valor sea válido, porque `TaskRequest` no lo contiene; tampoco se puede elegir el estado inicial.
- `401` con el JSON homogéneo; no se crea la tarea.
- `403` con el JSON homogéneo si el usuario autenticado carece de autoridad suficiente.
- `404` con el JSON homogéneo si el proyecto es ajeno o inexistente; no se crea la tarea.

**Propiedad y autorización**

- Ruta protegida; requiere JWT válido.
- La capa `service` verifica que el proyecto indicado pertenece al usuario autenticado antes de crear la tarea.
- La tarea se asocia obligatoriamente al `projectId` de la ruta; el propietario se deriva del proyecto, que pertenece al usuario del JWT.
- El estado inicial siempre es `TODO`; la prioridad por defecto es `MEDIUM` si no se informa.

#### EP-11 — Consultar tarea propia

| Atributo | Valor |
|---|---|
| Identificador | EP-11 |
| Método HTTP | `GET` |
| Ruta | `/api/v1/tasks/{id}` |
| Descripción | Devuelve una tarea propia por su identificador. |
| Autenticación | Requerida. JWT Bearer válido. |
| Historias relacionadas | TSK-03 |

**Headers**

| Header | Obligatorio | Valor |
|---|---|---|
| `Authorization` | Sí | `Bearer <accessToken>` |
| `Accept` | No | `application/json` |

**Parámetros de ruta**

| Parámetro | Tipo | Obligatorio | Reglas |
|---|---|---|---|
| `id` | UUID | Sí | UUID válido de la tarea. |

**Parámetros de consulta:** ninguno.

**Cuerpo de entrada:** ninguno.

**Respuesta de éxito `200 OK` (`TaskResponse`)**

```json
{
  "id": "c1d2e3f4-a5b6-4c7d-8e9f-0a1b2c3d4e5f",
  "title": "Preparar guía de migración",
  "description": "Documentar los pasos para los equipos de soporte.",
  "status": "TODO",
  "priority": "HIGH",
  "dueDate": "2027-01-15",
  "projectId": "8b6f0d2c-4e1a-4f5b-9c7d-2a3b4c5d6e7f",
  "createdAt": "2026-12-31T10:40:00Z",
  "updatedAt": "2026-12-31T10:40:00Z"
}
```

**Códigos HTTP posibles**

| Código | Cuándo |
|---|---|
| `200 OK` | Tarea propia encontrada. |
| `400 Bad Request` | `id` no es un UUID válido. |
| `401 Unauthorized` | Token ausente, inválido o expirado. |
| `403 Forbidden` | Usuario autenticado sin la autoridad exigida por la ruta, según `AccessDeniedHandler`. |
| `404 Not Found` | La tarea no existe o pertenece a un proyecto de otro usuario. |

**Errores esperados**

- `400` con el JSON homogéneo si el UUID de ruta es inválido.
- `401` con el JSON homogéneo; no se devuelven datos.
- `403` con el JSON homogéneo si el usuario autenticado carece de autoridad suficiente.
- `404` con el JSON homogéneo, sin revelar si la tarea existe o es ajena, sin datos de la tarea.

**Propiedad y autorización**

- Ruta protegida; requiere JWT válido.
- La tarea se autoriza comprobando en la capa `service` que su proyecto asociado pertenece al usuario autenticado.
- Una tarea de otro usuario y una tarea inexistente son indistinguibles: ambas responden `404`.

#### EP-12 — Editar tarea propia

| Atributo | Valor |
|---|---|
| Identificador | EP-12 |
| Método HTTP | `PUT` |
| Ruta | `/api/v1/tasks/{id}` |
| Descripción | Actualiza el título, la descripción, la prioridad y la fecha límite de una tarea propia. No modifica el estado ni el proyecto. |
| Autenticación | Requerida. JWT Bearer válido. |
| Historias relacionadas | TSK-04, TSK-06, TSK-07 |

**Headers**

| Header | Obligatorio | Valor |
|---|---|---|
| `Authorization` | Sí | `Bearer <accessToken>` |
| `Content-Type` | Sí | `application/json` |
| `Accept` | No | `application/json` |

**Parámetros de ruta**

| Parámetro | Tipo | Obligatorio | Reglas |
|---|---|---|---|
| `id` | UUID | Sí | UUID válido de la tarea. |

**Parámetros de consulta:** ninguno.

**Cuerpo de entrada (`TaskRequest`)**

```json
{
  "title": "Preparar guía de migración y soporte",
  "description": "Incluir los pasos de soporte y el plan de comunicación.",
  "priority": "MEDIUM",
  "dueDate": "2027-01-20"
}
```

`priority` debe ser un valor válido (`LOW`, `MEDIUM` o `HIGH`) en el `PUT`; no se aplica el valor por defecto de creación. `description` y `dueDate` pueden omitirse o enviarse como `null` para dejar la tarea sin descripción o sin fecha límite. El cuerpo no admite `status`, `projectId`, `id` ni campos de auditoría.

**Respuesta de éxito `200 OK` (`TaskResponse`)**

```json
{
  "id": "c1d2e3f4-a5b6-4c7d-8e9f-0a1b2c3d4e5f",
  "title": "Preparar guía de migración y soporte",
  "description": "Incluir los pasos de soporte y el plan de comunicación.",
  "status": "TODO",
  "priority": "MEDIUM",
  "dueDate": "2027-01-20",
  "projectId": "8b6f0d2c-4e1a-4f5b-9c7d-2a3b4c5d6e7f",
  "createdAt": "2026-12-31T10:40:00Z",
  "updatedAt": "2026-12-31T11:00:00Z"
}
```

El estado mostrado en el ejemplo (`TODO`) es el estado previo de la tarea y permanece sin cambios tras el `PUT`.

**Códigos HTTP posibles**

| Código | Cuándo |
|---|---|
| `200 OK` | Tarea propia actualizada correctamente. |
| `400 Bad Request` | UUID de ruta inválido; `title` inválido o ausente; `description` de más de 4000 caracteres; `priority` ausente o inválida; `dueDate` con formato distinto de `YYYY-MM-DD` o fecha inexistente; JSON mal formado; campo desconocido como `status` o `projectId`. |
| `401 Unauthorized` | Token ausente, inválido o expirado. |
| `403 Forbidden` | Usuario autenticado sin la autoridad exigida por la ruta, según `AccessDeniedHandler`. |
| `404 Not Found` | La tarea no existe o pertenece a un proyecto de otro usuario. |

**Errores esperados**

- `400` con `fieldErrors` para los campos inválidos; la tarea no se modifica.
- `400` si se envía `status` en el cuerpo, aunque su valor sea válido; el estado solo se cambia con EP-13.
- `400` si se envía `projectId` u otro campo desconocido; la tarea no cambia de proyecto.
- `401` con el JSON homogéneo; la tarea no se modifica.
- `403` con el JSON homogéneo si el usuario autenticado carece de autoridad suficiente.
- `404` con el JSON homogéneo si la tarea es ajena o inexistente; no se modifica ninguna tarea.

**Propiedad y autorización**

- Ruta protegida; requiere JWT válido.
- La capa `service` verifica que el proyecto de la tarea pertenece al usuario autenticado antes de actualizarla.
- La tarea conserva su `projectId` y su `status`; el `PUT` solo actualiza los campos de `TaskRequest`.
- El estado solo puede cambiarse mediante `PATCH /api/v1/tasks/{id}/status`.

#### EP-13 — Cambiar estado de una tarea propia

| Atributo | Valor |
|---|---|
| Identificador | EP-13 |
| Método HTTP | `PATCH` |
| Ruta | `/api/v1/tasks/{id}/status` |
| Descripción | Cambia el estado de una tarea propia entre `TODO`, `IN_PROGRESS` y `DONE`. Cualquier transición entre estados válidos es aceptada. |
| Autenticación | Requerida. JWT Bearer válido. |
| Historias relacionadas | TSK-08, KAN-03, KAN-04, KAN-05 |

**Headers**

| Header | Obligatorio | Valor |
|---|---|---|
| `Authorization` | Sí | `Bearer <accessToken>` |
| `Content-Type` | Sí | `application/json` |
| `Accept` | No | `application/json` |

**Parámetros de ruta**

| Parámetro | Tipo | Obligatorio | Reglas |
|---|---|---|---|
| `id` | UUID | Sí | UUID válido de la tarea. |

**Parámetros de consulta:** ninguno.

**Cuerpo de entrada (`TaskStatusRequest`)**

```json
{
  "status": "IN_PROGRESS"
}
```

**Respuesta de éxito `200 OK` (`TaskResponse`)**

```json
{
  "id": "c1d2e3f4-a5b6-4c7d-8e9f-0a1b2c3d4e5f",
  "title": "Preparar guía de migración y soporte",
  "description": "Incluir los pasos de soporte y el plan de comunicación.",
  "status": "IN_PROGRESS",
  "priority": "MEDIUM",
  "dueDate": "2027-01-20",
  "projectId": "8b6f0d2c-4e1a-4f5b-9c7d-2a3b4c5d6e7f",
  "createdAt": "2026-12-31T10:40:00Z",
  "updatedAt": "2026-12-31T11:10:00Z"
}
```

**Códigos HTTP posibles**

| Código | Cuándo |
|---|---|
| `200 OK` | Estado actualizado y persistido en PostgreSQL. |
| `400 Bad Request` | UUID de ruta inválido; `status` ausente o distinto de `TODO`, `IN_PROGRESS` o `DONE`; JSON mal formado; campo desconocido. |
| `401 Unauthorized` | Token ausente, inválido o expirado. |
| `403 Forbidden` | Usuario autenticado sin la autoridad exigida por la ruta, según `AccessDeniedHandler`. |
| `404 Not Found` | La tarea no existe o pertenece a un proyecto de otro usuario. |

**Errores esperados**

- `400` con `fieldErrors` para `status` ausente o inválido, o con el JSON homogéneo para JSON mal formado o campos desconocidos; el estado no cambia.
- `401` con el JSON homogéneo; el estado no cambia.
- `403` con el JSON homogéneo si el usuario autenticado carece de autoridad suficiente.
- `404` con el JSON homogéneo si la tarea es ajena o inexistente; no se modifica ninguna tarea.

**Propiedad y autorización**

- Ruta protegida; requiere JWT válido.
- La capa `service` verifica que el proyecto de la tarea pertenece al usuario autenticado antes de cambiar el estado.
- El estado se persiste en PostgreSQL y la respuesta devuelve la tarea actualizada; las consultas posteriores y el dashboard reflejan el nuevo estado.
- No existen restricciones de transición entre los tres estados válidos.
- La sincronización del Kanban es mediante peticiones a la API, sin WebSockets ni tiempo real. El rollback ante fallo de la petición es responsabilidad del frontend.

#### EP-14 — Eliminar tarea propia

| Atributo | Valor |
|---|---|
| Identificador | EP-14 |
| Método HTTP | `DELETE` |
| Ruta | `/api/v1/tasks/{id}` |
| Descripción | Elimina una tarea propia. El proyecto y las demás tareas permanecen. |
| Autenticación | Requerida. JWT Bearer válido. |
| Historias relacionadas | TSK-05 |

**Headers**

| Header | Obligatorio | Valor |
|---|---|---|
| `Authorization` | Sí | `Bearer <accessToken>` |

**Parámetros de ruta**

| Parámetro | Tipo | Obligatorio | Reglas |
|---|---|---|---|
| `id` | UUID | Sí | UUID válido de la tarea. |

**Parámetros de consulta:** ninguno.

**Cuerpo de entrada:** ninguno.

**Respuesta de éxito `204 No Content`:** sin cuerpo.

**Códigos HTTP posibles**

| Código | Cuándo |
|---|---|
| `204 No Content` | Tarea propia eliminada correctamente. |
| `400 Bad Request` | `id` no es un UUID válido. |
| `401 Unauthorized` | Token ausente, inválido o expirado. |
| `403 Forbidden` | Usuario autenticado sin la autoridad exigida por la ruta, según `AccessDeniedHandler`. |
| `404 Not Found` | La tarea no existe o pertenece a un proyecto de otro usuario. |

**Errores esperados**

- `400` con el JSON homogéneo si el UUID de ruta es inválido.
- `401` con el JSON homogéneo; no se elimina nada.
- `403` con el JSON homogéneo si el usuario autenticado carece de autoridad suficiente.
- `404` con el JSON homogéneo si la tarea es ajena o inexistente; no se elimina ninguna tarea.

**Propiedad y autorización**

- Ruta protegida; requiere JWT válido.
- La capa `service` verifica que el proyecto de la tarea pertenece al usuario autenticado antes de eliminarla.
- La eliminación de una tarea no elimina el proyecto ni modifica las demás tareas del proyecto.
- Tras un `204`, una consulta posterior a `GET /api/v1/tasks/{id}` responde `404`.

#### EP-15 — Consultar resumen del dashboard

| Atributo | Valor |
|---|---|
| Identificador | EP-15 |
| Método HTTP | `GET` |
| Ruta | `/api/v1/dashboard/summary` |
| Descripción | Devuelve las métricas del usuario autenticado calculadas con sus proyectos y tareas propios. |
| Autenticación | Requerida. JWT Bearer válido. |
| Historias relacionadas | DASH-01 a DASH-08 |

**Headers**

| Header | Obligatorio | Valor |
|---|---|---|
| `Authorization` | Sí | `Bearer <accessToken>` |
| `Accept` | No | `application/json` |

**Parámetros de ruta:** ninguno.

**Parámetros de consulta:** ninguno.

**Cuerpo de entrada:** ninguno.

**Respuesta de éxito `200 OK` (`DashboardSummaryResponse`)**

```json
{
  "totalProjects": 2,
  "totalTasks": 5,
  "todoTasks": 2,
  "inProgressTasks": 1,
  "doneTasks": 2,
  "lowPriorityTasks": 1,
  "mediumPriorityTasks": 3,
  "highPriorityTasks": 1,
  "overdueTasks": 1,
  "dueSoonTasks": 2
}
```

**Códigos HTTP posibles**

| Código | Cuándo |
|---|---|
| `200 OK` | Resumen calculado; si el usuario no tiene proyectos ni tareas, todos los campos son `0`. |
| `401 Unauthorized` | Token ausente, inválido o expirado. |
| `403 Forbidden` | Usuario autenticado sin la autoridad exigida por la ruta, según `AccessDeniedHandler`. |

**Errores esperados**

- `401` con el JSON homogéneo; no se devuelven métricas.
- `403` con el JSON homogéneo si el usuario autenticado carece de autoridad suficiente.

**Propiedad y autorización**

- Ruta protegida; requiere JWT válido.
- Todas las métricas se calculan exclusivamente con proyectos cuyo `owner_id` corresponde al UUID `sub` del JWT y con tareas de esos proyectos.
- No se incluyen proyectos ni tareas de otros usuarios en ningún conteo.
- Las métricas se recalculan en cada consulta; altas, cambios de estado, prioridad o fecha y borrados se reflejan en la siguiente consulta.
- No existe endpoint de dashboard por usuario ni parámetro para consultar datos de otro usuario.

## 8. Dashboard y política UTC

`DashboardSummaryResponse` contiene exactamente los diez campos siguientes. Todos son enteros no negativos.

| Campo | Significado | Regla de cálculo |
|---|---|---|
| `totalProjects` | Total de proyectos propios. | Cuenta de proyectos cuyo `owner_id` es el UUID del usuario autenticado. |
| `totalTasks` | Total de tareas propias. | Cuenta de tareas cuyos proyectos pertenecen al usuario autenticado. |
| `todoTasks` | Tareas pendientes por iniciar. | Tareas propias con `status = TODO`; no incluye `IN_PROGRESS` ni `DONE`. |
| `inProgressTasks` | Tareas en progreso. | Tareas propias con `status = IN_PROGRESS`. |
| `doneTasks` | Tareas completadas. | Tareas propias con `status = DONE`. |
| `lowPriorityTasks` | Tareas de prioridad baja. | Tareas propias con `priority = LOW`, en cualquier estado. |
| `mediumPriorityTasks` | Tareas de prioridad media. | Tareas propias con `priority = MEDIUM`, en cualquier estado. |
| `highPriorityTasks` | Tareas de prioridad alta. | Tareas propias con `priority = HIGH`, en cualquier estado. |
| `overdueTasks` | Tareas vencidas. | Tareas propias con `status` distinto de `DONE`, `dueDate` no nulo y `dueDate` anterior a la fecha actual UTC. |
| `dueSoonTasks` | Tareas próximas a vencer. | Tareas propias con `status` distinto de `DONE`, `dueDate` no nulo y `dueDate` entre la fecha actual UTC y la fecha actual UTC + 7 días, ambos inclusive. |

### 8.1 Política de fechas UTC

- Las fechas de auditoría `createdAt` y `updatedAt` se almacenan y comparan en UTC.
- El “día actual” para vencimientos y próximos vencimientos se calcula como `LocalDate.now(ZoneOffset.UTC)`.
- No se usa la fecha local del navegador ni la zona horaria del cliente para calcular `overdueTasks` o `dueSoonTasks`.
- `dueDate` es una fecha sin hora (`DATE`) y se expresa en la API como `YYYY-MM-DD`.

Con la fecha actual UTC `2026-12-31`:

| Campo | Rango de `dueDate` | Estados incluidos |
|---|---|---|
| `overdueTasks` | `dueDate < 2026-12-31` | `TODO`, `IN_PROGRESS`; excluye `DONE`. |
| `dueSoonTasks` | `2026-12-31 <= dueDate <= 2027-01-07` | `TODO`, `IN_PROGRESS`; excluye `DONE`. |

Consecuencias de las reglas:

- Una tarea con `dueDate` igual a hoy UTC no es vencida, pero sí cuenta como próxima a vencer.
- Una tarea con `dueDate` igual a hoy UTC + 7 días cuenta como próxima a vencer; con hoy UTC + 8 días no cuenta.
- Las tareas `DONE` y las tareas con `dueDate` nulo no cuentan en `overdueTasks` ni en `dueSoonTasks`.
- `overdueTasks` y `dueSoonTasks` no se solapan porque sus rangos de fechas son disjuntos.
- La suma de `todoTasks + inProgressTasks + doneTasks` es igual a `totalTasks`.
- La suma de `lowPriorityTasks + mediumPriorityTasks + highPriorityTasks` es igual a `totalTasks`.
- Los conteos por prioridad incluyen tareas en todos los estados; los conteos por estado incluyen todas las prioridades.
- Un usuario sin proyectos ni tareas recibe todos los campos en `0`.

## 9. Trazabilidad y revisión de coherencia

### 9.1 Trazabilidad de endpoints con historias y requisitos

| Endpoint | Historias | Reglas y validaciones aplicadas |
|---|---|---|
| EP-01 `POST /auth/register` | AUTH-01, AUTH-05 | Nombre 2–100; email válido máximo 255 normalizado; contraseña 8–64 caracteres y máximo 72 bytes UTF-8; BCrypt strength 12; duplicado normalizado `409`; `UserResponse` sin hash. |
| EP-02 `POST /auth/login` | AUTH-02, AUTH-05 | Email normalizado; credenciales incorrectas `401` genérico; JWT HMAC-SHA256 con `sub`, `email`, `iss`, `iat`, `exp`; `AuthResponse` sin perfil. |
| EP-03 `GET /auth/me` | AUTH-04, AUTH-06 | JWT obligatorio; perfil del `sub`; sin contraseña ni hash; token inválido o usuario inexistente `401`. |
| EP-04 `GET /projects` | PRJ-02 | Solo proyectos propios; paginación `page=0`, `size=20` máximo 100; `sort` por `name`, `createdAt`, `updatedAt`; por defecto `updatedAt,desc`. |
| EP-05 `POST /projects` | PRJ-01 | Nombre 2–120; descripción opcional máximo 2000; propietario desde el JWT; campos desconocidos `400`. |
| EP-06 `GET /projects/{id}` | PRJ-03 | Proyecto propio; UUID inválido `400`; ajeno o inexistente `404`. |
| EP-07 `PUT /projects/{id}` | PRJ-04 | Nombre 2–120; descripción opcional máximo 2000; propietario inmutable; UUID inválido `400`; ajeno o inexistente `404`. |
| EP-08 `DELETE /projects/{id}` | PRJ-05 | Proyecto propio; `204`; tareas eliminadas por `ON DELETE CASCADE`; ajeno o inexistente `404`. |
| EP-09 `GET /projects/{projectId}/tasks` | TSK-02, KAN-02 | Proyecto propio; filtros opcionales `status` y `priority`; paginación; `sort` por `title`, `dueDate`, `priority`, `status`, `createdAt`, `updatedAt`; por defecto `updatedAt,desc`. |
| EP-10 `POST /projects/{projectId}/tasks` | TSK-01, TSK-06, TSK-07 | Proyecto propio; título 2–160; descripción opcional máximo 4000; prioridad válida o `MEDIUM` por defecto; fecha `YYYY-MM-DD` o nula; estado inicial `TODO`; `status` prohibido en el cuerpo. |
| EP-11 `GET /tasks/{id}` | TSK-03 | Tarea propia a través de su proyecto; UUID inválido `400`; ajena o inexistente `404`. |
| EP-12 `PUT /tasks/{id}` | TSK-04, TSK-06, TSK-07 | Tarea propia; título 2–160; descripción máximo 4000; prioridad válida; fecha `YYYY-MM-DD` o nula; no cambia estado ni proyecto; `status` prohibido en el cuerpo. |
| EP-13 `PATCH /tasks/{id}/status` | TSK-08, KAN-03, KAN-04, KAN-05 | Tarea propia; `TaskStatusRequest` con `status` obligatorio entre `TODO`, `IN_PROGRESS`, `DONE`; cualquier transición es válida; persistencia en PostgreSQL. |
| EP-14 `DELETE /tasks/{id}` | TSK-05 | Tarea propia; `204`; el proyecto y las demás tareas permanecen; ajena o inexistente `404`. |
| EP-15 `GET /dashboard/summary` | DASH-01 a DASH-08 | Solo datos propios; diez campos exactos; vencimientos y próximos vencimientos con `LocalDate.now(ZoneOffset.UTC)`; `todoTasks` es `status = TODO`. |

### 9.2 Comprobación de coherencia

| Comprobación | Resultado | Referencia |
|---|---|---|
| Las tres tablas coinciden con el documento de diseño | Coherente | `docs/database.md`, secciones 2 y 6. |
| Las relaciones están correctamente definidas | Coherente | `users 1—N projects` por `owner_id`; `projects 1—N tasks` por `project_id` con `ON DELETE CASCADE`. |
| Los 15 endpoints están documentados | Coherente | Resumen en la sección 1.1; detalle en EP-01 a EP-15. |
| Los DTOs coinciden con el contrato aprobado | Coherente | Sección 2; campos exactos de los 11 DTOs aprobados. |
| Los códigos HTTP son correctos | Coherente | `200`, `201`, `204`, `400`, `401`, `403`, `404`, `409`; sin códigos adicionales de negocio. |
| Los errores coinciden con los requisitos | Coherente | Sección 6: `timestamp`, `status`, `error`, `message`, `path` y `fieldErrors` cuando aplica. |
| La propiedad por usuario está documentada | Coherente | Sección 5.4 y reglas de propiedad de cada endpoint; recursos ajenos o inexistentes `404`. |
| La paginación y los filtros están definidos | Coherente | Sección 4: `page`, `size`, listas blancas de `sort`, filtros de tareas y `400` ante valores inválidos. |
| La política UTC está documentada | Coherente | Secciones 2.1, 5.2, 8 y 8.1; `LocalDate.now(ZoneOffset.UTC)`. |
| No existen funcionalidades adicionales no autorizadas | Coherente | Sin endpoints, DTOs, campos, filtros, roles ni operaciones distintas de las aprobadas. |

No se identificaron contradicciones entre el diseño aprobado, el plan, los requisitos, el modelo de datos y este contrato. Cualquier implementación de la Fase 4 en adelante debe respetar este contrato y no ampliar el alcance sin autorización.




