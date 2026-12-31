# DevTask — Diseño de base de datos (Fase 3)

- **Fecha:** 2026-12-31
- **Alcance:** modelo de datos lógico y físico del MVP de DevTask; documentación técnica previa a la implementación.
- **Motor:** PostgreSQL 18.
- **Bases de datos:** `devtask` para desarrollo y `devtask_test` exclusivamente para pruebas.
- **Fuentes aprobadas:**
  - `docs/superpowers/specs/2026-12-31-devtask-design.md`
  - `docs/superpowers/plans/2026-12-31-devtask-plan.md`
  - `docs/requirements.md`
  - `docs/setup.md`

Este documento **no crea migraciones ni modifica la base de datos**. El archivo `backend/src/main/resources/db/migration/V1__init_schema.sql` se creará en la Fase 4, después de generar el proyecto Spring Boot, tomando como referencia el DDL incluido en la sección 6. Las tablas físicas de PostgreSQL usan identificadores en minúsculas (`users`, `projects`, `tasks`); las denominaciones `USERS`, `PROJECTS` y `TASKS` de la especificación corresponden a esas mismas tablas.

## 1. Modelo entidad-relación

### 1.1 Diagrama ER

```mermaid
erDiagram
    USERS ||--o{ PROJECTS : "posee (owner_id)"
    PROJECTS ||--o{ TASKS : "contiene (project_id)"

    USERS {
        uuid id PK
        varchar(100) name "NOT NULL"
        varchar(255) email "NOT NULL; único sobre lower(email)"
        varchar(255) password_hash "NOT NULL"
        timestamptz created_at "NOT NULL"
        timestamptz updated_at "NOT NULL"
    }

    PROJECTS {
        uuid id PK
        varchar(120) name "NOT NULL"
        text description "NULL"
        uuid owner_id FK "NOT NULL; REFERENCES users(id)"
        timestamptz created_at "NOT NULL"
        timestamptz updated_at "NOT NULL"
    }

    TASKS {
        uuid id PK
        varchar(160) title "NOT NULL"
        text description "NULL"
        varchar(20) status "NOT NULL; DEFAULT 'TODO'; CHECK"
        varchar(20) priority "NOT NULL; DEFAULT 'MEDIUM'; CHECK"
        date due_date "NULL"
        uuid project_id FK "NOT NULL; REFERENCES projects(id) ON DELETE CASCADE"
        timestamptz created_at "NOT NULL"
        timestamptz updated_at "NOT NULL"
    }
```

### 1.2 Relaciones y cardinalidad

| Relación | Cardinalidad | Implementación física | Regla de borrado |
|---|---|---|---|
| `USERS` — `PROJECTS` | Un usuario puede tener muchos proyectos; cada proyecto pertenece a un único usuario. | `projects.owner_id` es `UUID NOT NULL` y referencia `users.id`. | Sin `ON DELETE CASCADE`; se aplica el comportamiento por defecto de PostgreSQL (`NO ACTION`). No existe endpoint para eliminar usuarios en el MVP. |
| `PROJECTS` — `TASKS` | Un proyecto puede tener muchas tareas; cada tarea pertenece a un único proyecto. | `tasks.project_id` es `UUID NOT NULL` y referencia `projects.id`. | `ON DELETE CASCADE`: al eliminar un proyecto, PostgreSQL elimina todas sus tareas. |

No existen otras relaciones, tablas de unión, miembros de proyecto, asignaciones a otros usuarios ni jerarquías entre tareas.

## 2. Definición de tablas

### 2.1 `USERS`

Almacena las cuentas de usuario y las credenciales cifradas. El correo se guarda normalizado por la aplicación y su unicidad es insensible a mayúsculas mediante un índice funcional.

| Columna | Tipo PostgreSQL | Nulabilidad | Valor por defecto | Restricciones | Propósito |
|---|---|---|---|---|---|
| `id` | `UUID` | `NOT NULL` | Ninguno en la base de datos | `PRIMARY KEY` | Identificador único del usuario, generado por la aplicación. |
| `name` | `VARCHAR(100)` | `NOT NULL` | Ninguno | Longitud máxima 100. | Nombre visible del usuario; validación de aplicación: 2–100 caracteres. |
| `email` | `VARCHAR(255)` | `NOT NULL` | Ninguno | Longitud máxima 255; unicidad funcional mediante índice único sobre `lower(email)`. | Correo de acceso, normalizado por la aplicación con `trim` y minúsculas. |
| `password_hash` | `VARCHAR(255)` | `NOT NULL` | Ninguno | Longitud máxima 255. | Hash BCrypt strength 12; nunca se almacena la contraseña en texto plano. |
| `created_at` | `TIMESTAMPTZ` | `NOT NULL` | Ninguno | Fecha y hora con zona horaria, en UTC. | Momento de creación del usuario. |
| `updated_at` | `TIMESTAMPTZ` | `NOT NULL` | Ninguno | Fecha y hora con zona horaria, en UTC. | Momento de la última modificación del usuario. |

Índices:

| Nombre de referencia | Tipo | Definición | Finalidad |
|---|---|---|---|
| `ux_users_lower_email` | Único funcional | `UNIQUE INDEX (lower(email))` | Impedir cuentas duplicadas aunque el email difiera solo en mayúsculas y reforzar la unicidad tras la normalización. |

### 2.2 `PROJECTS`

Almacena los proyectos personales. Cada proyecto tiene un único propietario y puede contener varias tareas.

| Columna | Tipo PostgreSQL | Nulabilidad | Valor por defecto | Restricciones | Propósito |
|---|---|---|---|---|---|
| `id` | `UUID` | `NOT NULL` | Ninguno en la base de datos | `PRIMARY KEY` | Identificador único del proyecto, generado por la aplicación. |
| `name` | `VARCHAR(120)` | `NOT NULL` | Ninguno | Longitud máxima 120. | Nombre del proyecto; validación de aplicación: 2–120 caracteres. |
| `description` | `TEXT` | `NULL` | `NULL` | Sin longitud fija en PostgreSQL; validación de aplicación: máximo 2000 caracteres. | Descripción opcional del proyecto. |
| `owner_id` | `UUID` | `NOT NULL` | Ninguno | `FOREIGN KEY (owner_id) REFERENCES users(id)`. | Propietario único del proyecto. |
| `created_at` | `TIMESTAMPTZ` | `NOT NULL` | Ninguno | Fecha y hora con zona horaria, en UTC. | Momento de creación del proyecto. |
| `updated_at` | `TIMESTAMPTZ` | `NOT NULL` | Ninguno | Fecha y hora con zona horaria, en UTC. | Momento de la última modificación del proyecto. |

Índice:

| Nombre de referencia | Tipo | Definición | Finalidad |
|---|---|---|---|
| `ix_projects_owner_id` | Normal | `INDEX (owner_id)` | Acelerar el listado y la verificación de propiedad por propietario. |

No existe restricción de unicidad sobre `name` ni sobre `(owner_id, name)`: dos proyectos del mismo usuario pueden compartir nombre.

### 2.3 `TASKS`

Almacena las tareas de cada proyecto. Cada tarea pertenece a un único proyecto y tiene un estado y una prioridad validados por la aplicación y por restricciones `CHECK` de PostgreSQL.

| Columna | Tipo PostgreSQL | Nulabilidad | Valor por defecto | Restricciones | Propósito |
|---|---|---|---|---|---|
| `id` | `UUID` | `NOT NULL` | Ninguno en la base de datos | `PRIMARY KEY` | Identificador único de la tarea, generado por la aplicación. |
| `title` | `VARCHAR(160)` | `NOT NULL` | Ninguno | Longitud máxima 160. | Título de la tarea; validación de aplicación: 2–160 caracteres. |
| `description` | `TEXT` | `NULL` | `NULL` | Sin longitud fija en PostgreSQL; validación de aplicación: máximo 4000 caracteres. | Descripción opcional de la tarea. |
| `status` | `VARCHAR(20)` | `NOT NULL` | `'TODO'` | `CHECK (status IN ('TODO', 'IN_PROGRESS', 'DONE'))`. | Estado de la tarea. |
| `priority` | `VARCHAR(20)` | `NOT NULL` | `'MEDIUM'` | `CHECK (priority IN ('LOW', 'MEDIUM', 'HIGH'))`. | Prioridad de la tarea. |
| `due_date` | `DATE` | `NULL` | `NULL` | Fecha sin hora; formato de contrato `YYYY-MM-DD`. | Fecha límite opcional de la tarea. |
| `project_id` | `UUID` | `NOT NULL` | Ninguno | `FOREIGN KEY (project_id) REFERENCES projects(id) ON DELETE CASCADE`. | Proyecto único al que pertenece la tarea. |
| `created_at` | `TIMESTAMPTZ` | `NOT NULL` | Ninguno | Fecha y hora con zona horaria, en UTC. | Momento de creación de la tarea. |
| `updated_at` | `TIMESTAMPTZ` | `NOT NULL` | Ninguno | Fecha y hora con zona horaria, en UTC. | Momento de la última modificación de la tarea. |

Índices:

| Nombre de referencia | Tipo | Definición | Finalidad |
|---|---|---|---|
| `ix_tasks_project_id` | Normal | `INDEX (project_id)` | Acelerar consultas y operaciones por proyecto. |
| `ix_tasks_project_id_status` | Compuesto | `INDEX (project_id, status)` | Acelerar el listado filtrado por proyecto y estado y las columnas del Kanban. |

No existe restricción de unicidad sobre `title` ni sobre `(project_id, title)`: un proyecto puede tener varias tareas con el mismo título.

### 2.4 Resumen de restricciones e índices

| Elemento | Tabla | Definición | Efecto |
|---|---|---|---|
| Clave primaria | `users` | `PRIMARY KEY (id)` | Identifica cada usuario de forma única. |
| Clave primaria | `projects` | `PRIMARY KEY (id)` | Identifica cada proyecto de forma única. |
| Clave primaria | `tasks` | `PRIMARY KEY (id)` | Identifica cada tarea de forma única. |
| Clave foránea | `projects` | `owner_id → users(id)` | Garantiza que todo proyecto pertenezca a un usuario existente. |
| Clave foránea | `tasks` | `project_id → projects(id) ON DELETE CASCADE` | Garantiza que toda tarea pertenezca a un proyecto existente y elimina sus tareas al borrar el proyecto. |
| Índice único funcional | `users` | `UNIQUE (lower(email))` | Evita emails duplicados ignorando mayúsculas. |
| Restricción `CHECK` | `tasks` | `status IN ('TODO', 'IN_PROGRESS', 'DONE')` | Impide estados no permitidos. |
| Restricción `CHECK` | `tasks` | `priority IN ('LOW', 'MEDIUM', 'HIGH')` | Impide prioridades no permitidas. |
| Valor por defecto | `tasks.status` | `'TODO'` | Estado inicial de una tarea si no se especifica otro. |
| Valor por defecto | `tasks.priority` | `'MEDIUM'` | Prioridad inicial de una tarea si no se especifica otra. |
| Índice | `projects` | `(owner_id)` | Optimiza la consulta de proyectos propios. |
| Índice | `tasks` | `(project_id)` | Optimiza las consultas por proyecto. |
| Índice | `tasks` | `(project_id, status)` | Optimiza el filtrado por proyecto y estado. |

## 3. Convenciones y reglas

### 3.1 Identificadores UUID generados por la aplicación

- Las claves primarias `users.id`, `projects.id` y `tasks.id` son de tipo `UUID`.
- El valor se genera en la aplicación antes de persistir la entidad; la base de datos **no** define `DEFAULT gen_random_uuid()` ni secuencias para estas columnas.
- La clave primaria identifica de forma única cada fila y es la referencia de las claves foráneas.
- Los identificadores se exponen en la API como cadenas UUID en formato canónico.

### 3.2 Auditoría temporal en UTC

- `created_at` y `updated_at` son `TIMESTAMPTZ NOT NULL` y se almacenan y comparan en UTC.
- `created_at` registra la creación de la fila; `updated_at` registra la última modificación.
- `tasks.due_date` es `DATE`, una fecha sin hora y sin conversión de zona horaria. En la API usa `YYYY-MM-DD`.
- El cálculo del día actual para vencimientos se realiza con `LocalDate.now(ZoneOffset.UTC)`; no se usa la fecha local del navegador.
- La base de datos no define valores por defecto para `created_at` ni `updated_at`; la aplicación los asigna en UTC.

### 3.3 Normalización y unicidad del email

- La aplicación aplica `trim` y minúsculas al email en el registro, en el login y antes de comprobar duplicados.
- El valor almacenado en `users.email` es el email normalizado.
- PostgreSQL refuerza la unicidad con el índice único funcional `ux_users_lower_email` sobre `lower(email)`.
- Un email duplicado, incluso si solo difiere en mayúsculas o espacios, produce `409 Conflict`; una violación de la restricción única de PostgreSQL también se traduce en `409`.
- `email` tiene longitud máxima 255; no se añade una restricción `CHECK` de formato o de minúsculas porque la validación de formato y normalización corresponde a la aplicación.

### 3.4 Enums almacenados como texto

- `tasks.status` y `tasks.priority` se almacenan como `VARCHAR(20)` en mayúsculas, no como tipos ENUM nativos de PostgreSQL.
- Valores permitidos de `status`: `TODO`, `IN_PROGRESS`, `DONE`.
- Valores permitidos de `priority`: `LOW`, `MEDIUM`, `HIGH`.
- La aplicación valida los valores y PostgreSQL los refuerza con las restricciones `CHECK` indicadas.
- La creación de una tarea asigna `status = 'TODO'`; la prioridad por defecto es `MEDIUM` si no se informa.
- Cualquier transición entre los tres estados es válida; el estado solo se modifica mediante el endpoint de cambio de estado, nunca a través de `TaskRequest`.

### 3.5 Restricciones de base de datos

- `NOT NULL` en todas las columnas obligatorias: `users.id`, `users.name`, `users.email`, `users.password_hash`, `users.created_at`, `users.updated_at`, `projects.id`, `projects.name`, `projects.owner_id`, `projects.created_at`, `projects.updated_at`, `tasks.id`, `tasks.title`, `tasks.status`, `tasks.priority`, `tasks.project_id`, `tasks.created_at` y `tasks.updated_at`.
- `NULL` permitido únicamente en `projects.description`, `tasks.description` y `tasks.due_date`.
- Longitudes máximas declaradas en PostgreSQL: `users.name` 100, `users.email` 255, `users.password_hash` 255, `projects.name` 120, `tasks.title` 160, `tasks.status` 20 y `tasks.priority` 20.
- Las restricciones de longitud mínima, formato de email, rango de contraseña, formato de fecha y reglas de negocio se validan en la aplicación; la base de datos refuerza nulabilidad, longitudes máximas, claves, unicidad del email, valores de enums y la relación de propiedad.
- Las restricciones de base de datos no sustituyen la validación de la API: una entrada inválida debe responder `400` antes de alcanzar PostgreSQL; una violación de unicidad no controlada se traduce en `409`.

### 3.6 Flyway y Hibernate

- Las migraciones se administran con Flyway mediante `flyway-core` y `flyway-database-postgresql`.
- La ubicación prevista de las migraciones es `backend/src/main/resources/db/migration/`.
- `V1__init_schema.sql` se creará en la Fase 4, después de generar el proyecto backend, para evitar que el scaffolding sobrescriba archivos de migración. **En la Fase 3 no se crea ningún archivo de migración ni se ejecuta DDL.**
- Flyway se aplica tanto en `devtask` como en `devtask_test`; las pruebas usan exclusivamente `devtask_test`.
- Hibernate usa `ddl-auto=validate`: valida que el esquema gestionado por Flyway coincide con las entidades JPA, pero no crea ni modifica tablas, columnas o restricciones.
- No se usa `ddl-auto=update`.
- El DDL de la sección 6 es la referencia documental para construir `V1__init_schema.sql` en la Fase 4.

### 3.7 Eliminación de tareas mediante `ON DELETE CASCADE`

- La clave foránea `tasks.project_id` referencia `projects.id` con `ON DELETE CASCADE`.
- Al eliminar un proyecto propio, el servicio verifica la propiedad y elimina el proyecto; PostgreSQL elimina en la misma operación todas las tareas asociadas mediante la cascada de la clave foránea.
- El servicio no ejecuta borrados independientes de tareas y las entidades JPA no definen `cascade = REMOVE` ni `orphanRemoval` sobre tareas, para no duplicar el borrado entre JPA y PostgreSQL.
- La eliminación de una tarea individual no afecta al proyecto ni a las demás tareas.
- La eliminación de un usuario no forma parte de los endpoints del MVP; la clave foránea `projects.owner_id` no tiene cascada.
- La Fase 8 incluirá una prueba de integración que cree un proyecto con tareas, elimine el proyecto y confirme que las tareas ya no existen.

## 4. Estructura lógica y correspondencia JPA

### 4.1 Diagrama lógico

```mermaid
flowchart LR
    U["USERS<br/>id (PK)<br/>email único por lower(email)"] -->|"1:N — projects.owner_id (FK)"| P["PROJECTS<br/>id (PK)<br/>owner_id (FK)"]
    P -->|"1:N — tasks.project_id (FK, ON DELETE CASCADE)"| T["TASKS<br/>id (PK)<br/>project_id (FK)<br/>status, priority, due_date"]
```

La estructura lógica es una cadena de propiedad: un usuario posee proyectos y cada proyecto contiene tareas. Las tareas no se asocian directamente a usuarios en la base de datos; su propietario se determina a través de `tasks.project_id → projects.owner_id`.

### 4.2 Correspondencia con entidades JPA

El diseño previsto para la Fase 4 y siguientes es el siguiente. **No se escriben clases Java en esta fase**; esta sección fija únicamente el diseño de mapeo y las anotaciones que se utilizarán.

| Tabla | Entidad JPA prevista | Anotaciones de identidad y tabla | Relaciones |
|---|---|---|---|
| `users` | `User` | `@Entity`, `@Table(name = "users")`, `@Id` en `id` y `@GeneratedValue` para generar el UUID en la aplicación. | No requiere asociaciones para las operaciones del MVP. |
| `projects` | `Project` | `@Entity`, `@Table(name = "projects")`, `@Id` en `id` y `@GeneratedValue` para generar el UUID en la aplicación. | `@ManyToOne` hacia `User` con `@JoinColumn(name = "owner_id", nullable = false)`. |
| `tasks` | `Task` | `@Entity`, `@Table(name = "tasks")`, `@Id` en `id` y `@GeneratedValue` para generar el UUID en la aplicación. | `@ManyToOne` hacia `Project` con `@JoinColumn(name = "project_id", nullable = false)`. |

Reglas de mapeo:

- `@Entity` y `@Table` asocian cada clase con su tabla física en minúsculas.
- `@Id` marca la clave primaria y `@GeneratedValue` indica que el UUID se genera en la aplicación antes de insertar; no se delega a una secuencia ni a un valor por defecto de PostgreSQL.
- `@ManyToOne` y `@JoinColumn` implementan las relaciones muchos-a-uno del lado que contiene la clave foránea (`Project.owner` y `Task.project`). La anotación `@JoinColumn` nombra exactamente `owner_id` y `project_id` y declara `nullable = false`.
- Las asociaciones se modelan de forma unidireccional desde el lado propietario de la clave foránea. No se añaden colecciones `@OneToMany` bidireccionales ni tablas de unión porque las operaciones se resuelven mediante consultas por `owner_id` o `project_id` y no son necesarias para el modelo.
- `Project` no define cascada de borrado JPA hacia `Task`; `Task` no define cascada hacia `Project`. La eliminación de tareas al borrar un proyecto queda delegada a `ON DELETE CASCADE` de PostgreSQL.
- Los campos `status` y `priority` de `Task` se mapean como enums almacenados en texto con `@Enumerated(EnumType.STRING)`, respetando los valores en mayúsculas y las restricciones `CHECK`.
- Las columnas `created_at` y `updated_at` se mapean como timestamps con zona horaria en UTC; `due_date` se mapea como fecha sin hora.
- La búsqueda y comparación de usuarios por email se realiza con el email normalizado por la aplicación; la restricción funcional `lower(email)` respalda la unicidad.

### 4.3 Responsabilidad de claves primarias y foráneas

| Clave | Tabla | Responsabilidad |
|---|---|---|
| `users.id` (PK) | `users` | Identifica de forma única a cada usuario y es el destino de `projects.owner_id`. El valor `sub` del JWT corresponde a este UUID. |
| `projects.id` (PK) | `projects` | Identifica de forma única cada proyecto y es el destino de `tasks.project_id`. |
| `tasks.id` (PK) | `tasks` | Identifica de forma única cada tarea en los endpoints y en las respuestas. |
| `projects.owner_id` (FK) | `projects` | Garantiza que cada proyecto pertenezca a un usuario existente y que un proyecto tenga un único propietario. No es única: un usuario puede tener muchos proyectos. Se filtra por ella para aplicar el aislamiento por propietario. |
| `tasks.project_id` (FK) | `tasks` | Garantiza que cada tarea pertenezca a un proyecto existente y que una tarea tenga un único proyecto. No es única: un proyecto puede tener muchas tareas. Al eliminar el proyecto, `ON DELETE CASCADE` elimina sus tareas. |

La propiedad de una tarea se verifica en la capa `service` a través del proyecto al que pertenece; no existe una columna `owner_id` en `tasks` ni una relación directa adicional con `users`.

## 5. Integridad y trazabilidad del modelo

| Requisito o decisión aprobada | Implementación en el modelo |
|---|---|
| Tres entidades: usuarios, proyectos y tareas | Tablas `users`, `projects` y `tasks`; sin tablas adicionales. |
| Un usuario tiene muchos proyectos y cada proyecto un único usuario | `projects.owner_id NOT NULL` con FK a `users.id` e índice sobre `owner_id`. |
| Un proyecto tiene muchas tareas y cada tarea un único proyecto | `tasks.project_id NOT NULL` con FK a `projects.id`, índice sobre `project_id` e índice compuesto `(project_id, status)`. |
| Borrado de proyecto elimina sus tareas | `ON DELETE CASCADE` en `tasks.project_id`; sin borrado JPA duplicado. |
| Estados válidos | `tasks.status NOT NULL DEFAULT 'TODO'` con `CHECK` de `TODO`, `IN_PROGRESS` y `DONE`. |
| Prioridades válidas | `tasks.priority NOT NULL DEFAULT 'MEDIUM'` con `CHECK` de `LOW`, `MEDIUM` y `HIGH`. |
| Email normalizado y único | Normalización en aplicación y índice único funcional sobre `lower(email)`. |
| Fechas de auditoría UTC | `created_at` y `updated_at` como `TIMESTAMPTZ NOT NULL`; `due_date` como `DATE NULL`. |
| UUID generados por la aplicación | Columnas `UUID` sin valor por defecto en base de datos; generación mediante `@GeneratedValue` en la aplicación. |
| Contraseñas cifradas | `password_hash VARCHAR(255) NOT NULL`; el esquema no almacena contraseñas en claro. |
| Longitudes máximas alineadas con la API | `users.name` 100, `users.email` 255, `projects.name` 120, `tasks.title` 160; descripciones `TEXT` con límite de aplicación de 2000 y 4000 caracteres. |
| Migraciones controladas | Flyway en Fase 4 con `V1__init_schema.sql`; Hibernate con `ddl-auto=validate`. |

## 6. DDL de referencia

El siguiente DDL es la **referencia documental** para la futura migración `V1__init_schema.sql` de la Fase 4. No se ha creado ningún archivo SQL ni ejecutado este DDL en la Fase 3.

```sql
CREATE TABLE users (
    id UUID PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    email VARCHAR(255) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL
);

CREATE UNIQUE INDEX ux_users_lower_email
    ON users (lower(email));

CREATE TABLE projects (
    id UUID PRIMARY KEY,
    name VARCHAR(120) NOT NULL,
    description TEXT NULL,
    owner_id UUID NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT fk_projects_owner
        FOREIGN KEY (owner_id) REFERENCES users (id)
);

CREATE INDEX ix_projects_owner_id
    ON projects (owner_id);

CREATE TABLE tasks (
    id UUID PRIMARY KEY,
    title VARCHAR(160) NOT NULL,
    description TEXT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'TODO',
    priority VARCHAR(20) NOT NULL DEFAULT 'MEDIUM',
    due_date DATE NULL,
    project_id UUID NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT chk_tasks_status
        CHECK (status IN ('TODO', 'IN_PROGRESS', 'DONE')),
    CONSTRAINT chk_tasks_priority
        CHECK (priority IN ('LOW', 'MEDIUM', 'HIGH')),
    CONSTRAINT fk_tasks_project
        FOREIGN KEY (project_id) REFERENCES projects (id) ON DELETE CASCADE
);

CREATE INDEX ix_tasks_project_id
    ON tasks (project_id);

CREATE INDEX ix_tasks_project_id_status
    ON tasks (project_id, status);
```

Notas sobre el DDL de referencia:

- `projects.owner_id` no incluye `ON DELETE CASCADE`; su comportamiento por defecto es `NO ACTION`.
- `tasks.project_id` incluye explícitamente `ON DELETE CASCADE`.
- No se definen valores por defecto para `id`, `created_at` ni `updated_at`: los UUID y las marcas temporales los asigna la aplicación.
- No se añaden columnas, tablas, índices ni restricciones distintas de las aprobadas.
- La migración real deberá ser compatible con `ddl-auto=validate` y aplicarse tanto en `devtask` como en `devtask_test` mediante Flyway.
