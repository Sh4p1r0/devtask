# DevTask Implementation Plan

> **Ejecución:** REQUIRED SUB-SKILL: superpowers:executing-plans en modalidad nativa. No usar agentes paralelos. Los commits y push los realiza el usuario manualmente; ningún paso de este plan los ejecuta.

**Goal:** Construir DevTask, una aplicación Full Stack de gestión de proyectos y tareas personales con Spring Boot, PostgreSQL y Angular, en 14 fases verificables.

**Architecture:** Monolito modular por capas en backend (`Controller → Service → Repository → PostgreSQL`) con Spring Security OAuth2 Resource Server y Nimbus para emitir y validar JWT stateless, y control de propiedad en la capa `service`. Frontend Angular standalone organizado por funcionalidades, con Signals, formularios reactivos, interceptor JWT funcional, guard de rutas y carga diferida. Un usuario es propietario de sus proyectos; cada proyecto contiene sus tareas.

**Tech Stack:** Java 21, Spring Boot 4.2.1 (referencia), Spring Security, Spring Security OAuth2 Resource Server con Nimbus JOSE + JWT, Spring Data JPA, Hibernate, Flyway (`flyway-core` + `flyway-database-postgresql`), Springdoc OpenAPI 3.3.1 (referencia), Spring Boot Actuator, Maven Wrapper, PostgreSQL 18, Angular 22, TypeScript 6.0.x, HTML, CSS.

**Spec:** `docs/superpowers/specs/2026-12-31-devtask-design.md`

## Global Constraints

- Java 21; backend con Spring Boot 4.2.1 (referencia), Spring Security, Spring Security OAuth2 Resource Server, Nimbus JOSE + JWT mediante el BOM de Spring Boot, Spring Data JPA, Hibernate, Flyway (`flyway-core` y `flyway-database-postgresql`, ambas obligatorias para PostgreSQL y gestionadas por el BOM), Springdoc OpenAPI 3.3.1 (referencia), Actuator, validación y Maven Wrapper (`mvnw`/`mvnw.cmd`).
- Versiones: Spring Boot 4.2.1 y springdoc-openapi 3.3.1 son las referencias verificadas en Maven Central. Spring Boot 4.2.1 exige Java 17 o superior y admite hasta Java 27, por lo que Java 21 es compatible. Las demás dependencias backend se gestionan con el BOM de Spring Boot 4.2.1 (Flyway 12.11.0 y PostgreSQL Driver 42.7.15 incluidos) y no se actualizan sin necesidad. La Fase 4 verifica la compilación y las pruebas reales con Java 21.
- Frontend con Angular 22, TypeScript 6.0.x, HTML y CSS; componentes standalone y Signals. Node.js y npm instalados deben cumplir los `engines` de Angular CLI 22.3.1. Angular CDK solo se añade en la Fase 11, al implementar drag and drop.
- Base de datos PostgreSQL 18; migraciones con Flyway y `ddl-auto=validate`. `V1__init_schema.sql` se crea en la Fase 4, después de generar el proyecto backend.
- Sin Docker, AWS, MongoDB ni microservicios. Sin Testcontainers: las pruebas de integración usan PostgreSQL local `devtask_test`.
- `devtask_test` es exclusiva para pruebas; `devtask` es de desarrollo. Las pruebas usan perfil `test` (`application-test.yml`), rollback transaccional cuando corresponde, limpieza explícita cuando se necesita persistencia, sin ejecución paralela sobre la misma base y con verificación de que nunca apuntan a `devtask`.
- Cada usuario solo accede a sus propios proyectos y tareas; recurso ajeno o inexistente responde `404` desde la capa `service`.
- Autenticación con JWT emitido por `JwtEncoder` y validado por `JwtDecoder` con Spring Security OAuth2 Resource Server y Nimbus; sin filtro JWT completo propio.
- JWT HMAC-SHA256, `JWT_SECRET` por entorno con mínimo 32 bytes y fallo al arrancar si falta, expiración configurable con 60 minutos por defecto, sin refresh token.
- `GET /api/v1/auth/me` devuelve `id`, `name`, `email` y `createdAt` del usuario autenticado; nunca contraseñas ni hashes.
- Seguridad inicial desde Fase 4: `SecurityFilterChain` stateless (`SessionCreationPolicy.STATELESS`), `formLogin` deshabilitado, `httpBasic` deshabilitado y CSRF deshabilitado por ser una API con Bearer tokens sin cookies. Públicas `POST /api/v1/auth/register`, `POST /api/v1/auth/login` y `GET /actuator/health`; Swagger solo en desarrollo; el resto de la API queda protegida. Fase 6 completa JWT con OAuth2 Resource Server.
- `AuthenticationEntryPoint` devuelve `401` JSON y `AccessDeniedHandler` devuelve `403` JSON, ambos con el formato homogéneo. Actuator expone solo `health` sin detalles sensibles.
- Contraseñas con BCrypt strength 12, 8–64 caracteres y máximo 72 bytes UTF-8; nunca se truncan en silencio ni se devuelve el hash.
- Borrado de proyectos: el servicio verifica propiedad y elimina el proyecto; PostgreSQL elimina las tareas mediante `ON DELETE CASCADE` en `tasks.project_id`; sin borrado en cascada JPA duplicado.
- API base `/api/v1`; IDs UUID; fechas de auditoría en UTC. Para el dashboard, el día actual es la fecha UTC (`LocalDate.now(ZoneOffset.UTC)`).
- Paginación en proyectos y tareas (`page`, `size` máximo 100, `sort` con lista blanca); campos JSON desconocidos y ordenación inválida responden `400`.
- Secretos y credenciales solo por variables de entorno; nunca en el repositorio.
- No ejecutar commits ni push: los realiza el usuario manualmente.
- No instalar dependencias ni modificar configuración fuera de la fase que lo requiera y con autorización del usuario.

## Dependencias previstas y política de versiones

**Versiones de referencia verificadas:** Spring Boot 4.2.1 y springdoc-openapi 3.3.1 existen en Maven Central. Spring Boot 4.2.1 requiere Java 17 o superior y es compatible hasta Java 27, por lo que Java 21 es compatible; su BOM gestiona Flyway 12.11.0 (con `flyway-core` y `flyway-database-postgresql`), PostgreSQL Driver 42.7.15, Spring Framework 7.1.1 y Spring Security 7.2.1. Springdoc-openapi 3.3.1 declara Spring Boot 4.2.0 como parent. La Fase 4 verifica la compilación y las pruebas con Spring Boot 4.2.1, springdoc-openapi 3.3.1 y Java 21. No se actualizan otras dependencias sin necesidad ni se inventan versiones.

**Backend (gestionadas por el BOM de Spring Boot 4.2.1 cuando aplique):**
- Spring Boot 4.2.1 (referencia).
- Spring Web.
- Spring Security.
- Spring Security OAuth2 Resource Server (incluye el soporte Nimbus JOSE + JWT para `JwtEncoder`/`JwtDecoder`).
- Spring Data JPA.
- Validación (`spring-boot-starter-validation`).
- PostgreSQL Driver.
- Flyway: `flyway-core` y `flyway-database-postgresql` explícitamente, con la misma versión gestionada por el BOM de Spring Boot 4.2.1 (Flyway 12.11.0 verificado). `flyway-database-postgresql` no es opcional en este plan.
- Springdoc OpenAPI 3.3.1 (referencia).
- Spring Boot Actuator.
- Pruebas: `spring-boot-starter-test` y `spring-security-test`.

**Frontend — versiones detectadas frente a recomendadas:**
- **Instaladas y detectadas** (comprobadas con `node --version`, `npm --version`, `ng version` y `npm list -g --depth=0`): Node.js `v24.24.0`, npm `11.21.3` y Angular CLI `22.3.1` (`@angular/cli@22.3.1`, global). TypeScript no está instalado globalmente.
- **Recomendadas / compatibilidad:** Angular 22 con TypeScript `6.0.x` (peerDependency `>=6.0 <6.1` en `@angular/compiler-cli` 22.x) y Node.js dentro de los `engines` de Angular CLI 22.3.1 (`^22.22.3 || ^24.15.0 || >=26.0.0`) y npm `^6.11.0 || ^7.5.6 || >=8.0.0`. Las versiones instaladas de Node.js y npm cumplen esos rangos.
- **Pendiente de Fase 9:** Angular 22 (paquetes del framework) y TypeScript 6.0.x se instalan localmente al generar la aplicación con `ng new`; no se afirma que estén instalados ahora. La Fase 9 verifica `package.json` y que la compilación usa Angular 22 y TypeScript 6.0.x. Angular CDK solo se añade en la Fase 11, en una versión compatible con Angular 22.
- Si alguna comprobación local no se pudiera repetir en la Fase 1, se documentaría como pendiente en esa fase; actualmente las versiones locales sí se han verificado.

## Review Focus

- Usuario autenticado solicita un proyecto o tarea de otro usuario: debe recibir `404` sin filtrar datos ni permitir modificación.
- JWT ausente, malformado, manipulado o expirado: el `JwtDecoder` estándar debe rechazarlo y `AuthenticationEntryPoint` debe responder `401` con JSON homogéneo; nunca `500` ni acceso concedido. Un usuario autenticado sin autorización suficiente recibe `403` JSON.
- Registro con email duplicado variando mayúsculas o espacios: debe responder `409` y no crear un segundo usuario; contraseña de más de 72 bytes UTF-8 debe responder `400` sin truncarse.
- Petición con UUID inválido, campos vacíos o demasiado largos, estado/prioridad desconocidos, campo JSON desconocido o `sort` fuera de la lista blanca: debe responder `400` con errores por campo.
- Mover una tarjeta Kanban a otro estado con fallo de red o error del servidor: la tarjeta debe revertirse o refrescarse desde el servidor; un `401` en petición protegida limpia la sesión y redirige una sola vez, mientras que un `401` de login/registro no redirige y conserva el error para el formulario.

---

## Fase 1: Preparación del entorno

**Entregable:** entorno local listo, bases de datos creadas y secretos fuera del repositorio.

**Archivos previstos:**
- Crear: `.gitignore` (raíz)
- Crear: `docs/setup.md`

- [ ] **Paso 1: Crear `.gitignore` raíz** con entradas para `backend/target/`, `frontend/node_modules/`, `frontend/dist/`, `frontend/.angular/`, `.env`, `application-local.yml`, `.idea/`, `.vscode/` y archivos de sistema.
- [ ] **Paso 2: Crear rol de PostgreSQL con privilegios mínimos** para la aplicación (sin superusuario) y las bases `devtask` (desarrollo) y `devtask_test` (exclusivamente pruebas); no escribir credenciales en archivos versionados.
- [ ] **Paso 3: Verificar conexión** con `psql` a ambas bases usando las variables de entorno locales.
- [ ] **Paso 4: Documentar en `docs/setup.md`** las herramientas necesarias, variables de entorno, comandos de verificación, la ruta `C:\Program Files\PostgreSQL\18\bin` si `psql` no está en PATH, la regla de que `devtask_test` es solo para pruebas y nunca debe usarse `devtask` en tests, y las versiones detectadas (Node.js, npm, Angular CLI y Java) separadas de las recomendadas (Angular 22, TypeScript 6.0.x y rangos de `engines` de Angular CLI 22.3.1). Si alguna comprobación local no se puede realizar, se deja indicada como pendiente de esta fase.
- [ ] **Paso 5: Verificar el entorno** con `git --version`, `java -version`, `node --version`, `npm --version`, `ng version` y `psql --version`.

**Verificación:** las dos bases existen y aceptan conexión con el rol de aplicación; `docs/setup.md` refleja la política de bases; `git status` no muestra secretos ni archivos de entorno.

## Fase 2: Diseño de requisitos

**Entregable:** alcance funcional cerrado y comprobable.

**Archivos previstos:**
- Crear: `docs/requirements.md`

- [ ] **Paso 1: Escribir historias de usuario** para registro, login, perfil (`/auth/me`), proyectos, tareas, Kanban y dashboard, con criterios de aceptación observables.
- [ ] **Paso 2: Cerrar reglas de negocio:** proyecto pertenece a un único usuario; tarea pertenece a un proyecto; estados `TODO`, `IN_PROGRESS`, `DONE`; prioridades `LOW`, `MEDIUM`, `HIGH`; cualquier transición de estado es válida; borrado de proyecto elimina sus tareas por cascada de PostgreSQL.
- [ ] **Paso 3: Documentar límites y validaciones:** longitudes, contraseña de 8–64 caracteres y máximo 72 bytes UTF-8, email normalizado (`trim` + minúsculas), paginación con máximo 100, listas blancas de ordenación, rechazo de campos JSON desconocidos, filtros, códigos `400`/`401`/`403`/`404`/`409` y política de fecha UTC del dashboard.
- [ ] **Paso 4: Listar explícitamente los no objetivos y riesgos aceptados** del diseño para evitar ampliación de alcance durante la implementación.

**Verificación:** cada requisito tiene criterio de aceptación verificable y no quedan decisiones funcionales abiertas para el MVP.

## Fase 3: Arquitectura y base de datos

**Entregable:** modelo de datos y contrato API documentados y aprobados antes de programar; sin archivos de migración todavía.

**Archivos previstos:**
- Crear: `docs/database.md`
- Crear: `docs/api.md`

- [ ] **Paso 1: Documentar en `docs/database.md` el modelo entidad-relación** con `users`, `projects` y `tasks`, claves, índices, restricciones `NOT NULL`, índice único funcional sobre `lower(email)`, restricciones `CHECK` de `status` y `priority`, claves foráneas y `ON DELETE CASCADE` en `tasks.project_id`.
- [ ] **Paso 2: Documentar en `docs/database.md` el DDL de referencia y la estrategia de borrado:** el servicio verifica propiedad y elimina el proyecto; PostgreSQL elimina las tareas por la FK; las entidades JPA no duplican el borrado en cascada.
- [ ] **Paso 3: Documentar en `docs/api.md` el contrato REST completo:** todos los endpoints (incluido `GET /api/v1/auth/me`), DTOs concretos de entrada y salida, paginación y listas blancas de `sort`, validaciones, códigos HTTP, formato de error homogéneo para `400`/`401`/`403`/`404`/`409`, campos del dashboard y política de fecha UTC.
- [ ] **Paso 4: Revisar coherencia** entre el modelo de datos, los endpoints, DTOs y reglas de la Fase 2.

**Verificación:** el modelo y el contrato cubren todas las entidades y operaciones; `backend/src/main/resources/db/migration/V1__init_schema.sql` no existe todavía y queda planificada para la Fase 4.

## Fase 4: Configuración de Spring Boot

**Entregable:** backend arrancando, conectado a PostgreSQL, con migración `V1`, dependencias verificadas (Spring Boot 4.2.1 y springdoc-openapi 3.3.1 como referencias; Flyway con `flyway-core` y `flyway-database-postgresql`) y seguridad base con respuestas JSON homogéneas.

**Archivos previstos:**
- Crear: `backend/pom.xml`, `backend/mvnw`, `backend/mvnw.cmd`, `backend/.mvn/`
- Crear: `backend/src/main/java/com/devtask/DevTaskApplication.java`
- Crear: `backend/src/main/resources/application.yml`
- Crear: `backend/src/test/resources/application-test.yml`
- Crear: `backend/src/main/resources/db/migration/V1__init_schema.sql`
- Crear: `backend/src/main/java/com/devtask/config/SecurityConfig.java`, `CorsConfig.java`, `OpenApiConfig.java`, `JacksonConfig.java`
- Crear: `backend/src/main/java/com/devtask/security/RestAuthenticationEntryPoint.java`, `RestAccessDeniedHandler.java`
- Crear: `backend/src/main/java/com/devtask/exception/GlobalExceptionHandler.java`, `ApiError.java`
- Crear: `backend/src/test/java/com/devtask/DevTaskApplicationTests.java`, `SecurityBaseIT.java`, `TestDatabaseGuardTest.java`

- [ ] **Paso 1: Generar el proyecto base** con Java 21, Maven Wrapper, Spring Boot 4.2.1 como referencia y las dependencias: Spring Web, Spring Security, Spring Security OAuth2 Resource Server, Spring Data JPA, Validation, PostgreSQL Driver, Flyway (`flyway-core` y `flyway-database-postgresql` explícitamente), Actuator y Springdoc OpenAPI 3.3.1 como referencia. Verificar que las versiones son compatibles con Java 21, que el BOM de Spring Boot 4.2.1 gestiona ambos artefactos de Flyway con la misma versión (12.11.0) y añadir `flyway-database-postgresql` si el generador no lo incluye. No actualizar otras dependencias sin necesidad ni inventar versiones. Verificar `backend\mvnw.cmd -v` y la compilación con Java 21.
- [ ] **Paso 2: Configurar `application.yml`** con `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` y `CORS_ALLOWED_ORIGINS`; `ddl-auto=validate`, Flyway habilitado y configuración de Jackson para rechazar propiedades desconocidas (`FAIL_ON_UNKNOWN_PROPERTIES=true`). Configurar Actuator para exponer únicamente `health` con `show-details=never`. Las propiedades JWT se incorporan en la Fase 6.
- [ ] **Paso 3: Crear `V1__init_schema.sql` después de generar el proyecto**, sin volver a regenerar el backend encima: tablas `users`, `projects` y `tasks`; `CHECK` de `status` y `priority`; índice único funcional sobre `lower(email)`; FK `tasks.project_id` con `ON DELETE CASCADE`; índices de `owner_id`, `project_id` y `(project_id, status)`.
- [ ] **Paso 4: Configurar la seguridad base** con `SecurityFilterChain`: `SessionCreationPolicy.STATELESS` (sin sesión HTTP), `formLogin` deshabilitado, `httpBasic` deshabilitado y CSRF deshabilitado por ser una API stateless basada en `Authorization: Bearer` sin cookies. Configurar CORS y permitir únicamente `POST /api/v1/auth/register`, `POST /api/v1/auth/login`, `GET /actuator/health` y Swagger/OpenAPI solo con perfil de desarrollo; proteger el resto de la API. Implementar `AuthenticationEntryPoint` (`401`) y `AccessDeniedHandler` (`403`) con el JSON de error homogéneo. No configurar todavía `oauth2ResourceServer` ni JWT; la Fase 6 lo completa manteniendo esta configuración base.
- [ ] **Paso 5: Implementar el manejo global de errores** con el formato JSON definido en el diseño (`timestamp`, `status`, `error`, `message`, `path`, `fieldErrors`) y sin exponer trazas.
- [ ] **Paso 6: Configurar OpenAPI/Swagger** accesible solo en desarrollo mediante `OpenApiConfig` y reglas de seguridad por perfil.
- [ ] **Paso 7: Configurar `application-test.yml`** apuntando exclusivamente a `devtask_test` y añadir una prueba que falle si la URL de pruebas no es `devtask_test`.
- [ ] **Paso 8: Añadir pruebas de contexto y seguridad base:** Flyway aplica `V1` en `devtask_test`; `GET /actuator/health` es público y responde `UP`; una ruta protegida sin token responde `401` con el JSON homogéneo; la configuración es stateless con `formLogin`, `httpBasic` y CSRF deshabilitados; el perfil de test no usa `devtask`.

**Verificación:** `backend\mvnw.cmd test` pasa con Spring Boot 4.2.1, springdoc-openapi 3.3.1, `flyway-core` y `flyway-database-postgresql` gestionados por el BOM; al arrancar, `/actuator/health` responde `UP`, solo `health` está expuesto y sin detalles; una ruta `/api/**` protegida sin token responde `401` JSON; la configuración es stateless con `formLogin`, `httpBasic` y CSRF deshabilitados; la migración `V1` se creó después de generar el proyecto y se aplica en `devtask_test`.

## Fase 5: Registro de usuarios y BCrypt

**Entregable:** endpoint de registro funcional, público y seguro, con BCrypt strength 12 y validación de 72 bytes.

**Archivos previstos:**
- Crear: `backend/src/main/java/com/devtask/entity/User.java`
- Crear: `backend/src/main/java/com/devtask/repository/UserRepository.java`
- Crear: `backend/src/main/java/com/devtask/dto/RegisterRequest.java`, `UserResponse.java`
- Crear: `backend/src/main/java/com/devtask/service/UserService.java`
- Crear: `backend/src/main/java/com/devtask/controller/AuthController.java`
- Crear: `backend/src/main/java/com/devtask/mapper/UserMapper.java`
- Crear: `backend/src/main/java/com/devtask/exception/EmailAlreadyExistsException.java`
- Crear pruebas en `backend/src/test/java/com/devtask/` para validación de contraseña, servicio y endpoint de registro

- [ ] **Paso 1: Escribir primero las pruebas** de registro exitoso (`201`, campos `id`, `name`, `email`, `createdAt`, sin `password` ni `password_hash`), email duplicado con mayúsculas/espacios (`409`), datos inválidos (`400`), contraseña de 7 y 65 caracteres (`400`) y contraseña de más de 72 bytes UTF-8 sin superar 64 caracteres (`400`, sin truncamiento).
- [ ] **Paso 2: Crear la entidad `User`** con UUID, email normalizado, `password_hash`, `created_at` y `updated_at`; repositorio con búsqueda por email normalizado y manejo de la restricción única.
- [ ] **Paso 3: Implementar validaciones de contraseña** de 8–64 caracteres y máximo 72 bytes en UTF-8, y `BCryptPasswordEncoder(12)`; nunca truncar la contraseña.
- [ ] **Paso 4: Implementar `UserService`** que normaliza el email (`trim` + minúsculas), comprueba duplicados, cifra la contraseña y traduce una violación de unicidad de base de datos a `409`.
- [ ] **Paso 5: Implementar `POST /api/v1/auth/register`** devolviendo `201` con `UserResponse`; la ruta ya es pública desde la Fase 4.
- [ ] **Paso 6: Probar manualmente con Postman/Swagger** el alta correcta, el duplicado, el email con mayúsculas/espacios y los errores de validación.

**Verificación:** las pruebas pasan; el usuario queda guardado con hash BCrypt strength 12, nunca en texto plano; la respuesta no contiene contraseña ni hash; una contraseña de más de 72 bytes UTF-8 se rechaza con `400`.

## Fase 6: Login y autenticación JWT

**Entregable:** login con JWT, perfil `/auth/me`, validación estándar con OAuth2 Resource Server y protección efectiva de rutas.

**Archivos previstos:**
- Crear: `backend/src/main/java/com/devtask/config/JwtConfig.java`
- Crear: `backend/src/main/java/com/devtask/security/JwtTokenService.java`, `CustomUserDetailsService.java`
- Modificar: `backend/src/main/java/com/devtask/config/SecurityConfig.java`
- Crear: `backend/src/main/java/com/devtask/dto/LoginRequest.java`, `AuthResponse.java`
- Crear: `backend/src/main/java/com/devtask/service/AuthService.java`
- Modificar: `backend/src/main/java/com/devtask/controller/AuthController.java`, `backend/src/main/java/com/devtask/service/UserService.java`
- Crear pruebas de JWT, login, `/auth/me` y seguridad en `backend/src/test/java/com/devtask/`

- [ ] **Paso 1: Escribir primero las pruebas de JWT** usando `JwtEncoder`/`JwtDecoder`: token válido con claims `sub`, `email`, `iss=devtask`, `iat`, `exp`; token expirado rechazado; firma manipulada rechazada; secreto ausente o menor de 32 bytes falla al arrancar. No crear un filtro JWT propio.
- [ ] **Paso 2: Implementar `JwtConfig`** con `NimbusJwtEncoder` y `NimbusJwtDecoder` HMAC-SHA256, `JWT_SECRET` obligatorio de mínimo 32 bytes, expiración configurable `JWT_EXPIRATION_MINUTES` (60 por defecto) y validación de emisor `devtask`.
- [ ] **Paso 3: Implementar `JwtTokenService`** para emitir tokens con `JwtEncoder` y `AuthResponse` (`accessToken`, `tokenType: "Bearer"`, `expiresIn`).
- [ ] **Paso 4: Completar `SecurityConfig`** con `oauth2ResourceServer(oauth2 -> oauth2.jwt(...))` usando los componentes estándar de Spring Security; mantener la política stateless, `formLogin` y `httpBasic` deshabilitados y CSRF deshabilitado; mantener públicas `POST /api/v1/auth/register`, `POST /api/v1/auth/login`, `GET /actuator/health` y Swagger solo en desarrollo; proteger el resto de `/api/**`; conservar `AuthenticationEntryPoint` (`401`) y `AccessDeniedHandler` (`403`) con JSON homogéneo.
- [ ] **Paso 5: Implementar login** con `AuthenticationManager`/`DaoAuthenticationProvider` y `CustomUserDetailsService`, email normalizado y comparación BCrypt; `POST /api/v1/auth/login` devuelve `200` con `AuthResponse`; credenciales incorrectas responden `401` genérico.
- [ ] **Paso 6: Implementar `GET /api/v1/auth/me`** obteniendo el UUID del claim `sub` del JWT autenticado en el `SecurityContext`, cargando el usuario y devolviendo `UserResponse` (`id`, `name`, `email`, `createdAt`); sin token o con usuario inexistente responde `401`.
- [ ] **Paso 7: Probar** login válido e inválido, `/auth/me` con token válido (sin hash) y sin token/expirado (`401`), ruta protegida sin token (`401` JSON), token manipulado/expirado (`401` JSON) y `AccessDeniedHandler` (`403` JSON, con prueba unitaria o ruta de prueba que exija autoridad).
- [ ] **Paso 8: Probar manualmente con Postman/Swagger** registro, login, llamada a `/auth/me` con Bearer y acceso denegado sin token.

**Verificación:** las pruebas pasan; existe `JwtEncoder`/`JwtDecoder` con Nimbus y no existe un filtro JWT completo propio; una ruta protegida responde `401` JSON sin token, token inválido o expirado; `/auth/me` devuelve solo `id`, `name`, `email`, `createdAt`; `403` usa el JSON homogéneo.

## Fase 7: CRUD de proyectos

**Entregable:** CRUD de proyectos aislado por propietario, con paginación, ordenación segura y borrado delegado a la cascada de PostgreSQL.

**Archivos previstos:**
- Crear: `backend/src/main/java/com/devtask/entity/Project.java`
- Crear: `backend/src/main/java/com/devtask/repository/ProjectRepository.java`
- Crear: `backend/src/main/java/com/devtask/dto/ProjectRequest.java`, `ProjectResponse.java`, `PageResponse.java`
- Crear: `backend/src/main/java/com/devtask/service/ProjectService.java`
- Crear: `backend/src/main/java/com/devtask/controller/ProjectController.java`
- Crear: `backend/src/main/java/com/devtask/mapper/ProjectMapper.java`
- Crear pruebas de servicio y controller en `backend/src/test/java/com/devtask/`

- [ ] **Paso 1: Escribir primero las pruebas** para crear, listar, obtener, actualizar y borrar proyectos propios; usuario B accediendo a un proyecto de A debe recibir `404`; listado solo con proyectos propios; `sort` fuera de `name`, `createdAt`, `updatedAt` debe responder `400`; `size` mayor que 100 o inválido debe responder `400`; campo JSON desconocido debe responder `400`.
- [ ] **Paso 2: Implementar entidad y repositorio** con UUID, `owner_id`, relación al usuario y consultas filtradas por `ownerId`; la entidad `Project` no define borrado en cascada JPA sobre tareas.
- [ ] **Paso 3: Implementar `ProjectService`** obteniendo el UUID del usuario autenticado desde el JWT en el `SecurityContext`, aplicando propiedad en todas las operaciones; en `delete`, verificar propiedad y llamar a `projectRepository.delete(project)`, delegando la eliminación de tareas en `ON DELETE CASCADE` de PostgreSQL.
- [ ] **Paso 4: Implementar `ProjectController`** con CRUD, paginación (`page` por defecto 0, `size` por defecto 20 y máximo 100), lista blanca de `sort` (`name`, `createdAt`, `updatedAt`; por defecto `updatedAt,desc`), `PageResponse<ProjectResponse>` y códigos `201`, `200`, `204`, `400`, `404`.
- [ ] **Paso 5: Documentar en Postman** las peticiones de proyectos con ejemplos y token.

**Verificación:** las pruebas pasan; un usuario no puede ver ni modificar proyectos de otro (`404`); el listado solo devuelve los propios; el borrado no realiza operaciones independientes de borrado de tareas en JPA/SQL; la prueba de cascada con tareas se completa en la Fase 8.

## Fase 8: CRUD de tareas

**Entregable:** CRUD de tareas paginado y cambio de estado, aislado por propietario del proyecto, con prueba de borrado en cascada.

**Archivos previstos:**
- Crear: `backend/src/main/java/com/devtask/entity/Task.java`, `TaskStatus.java`, `TaskPriority.java`
- Crear: `backend/src/main/java/com/devtask/repository/TaskRepository.java`
- Crear: `backend/src/main/java/com/devtask/dto/TaskRequest.java`, `TaskStatusRequest.java`, `TaskResponse.java`
- Crear: `backend/src/main/java/com/devtask/service/TaskService.java`
- Crear: `backend/src/main/java/com/devtask/controller/TaskController.java`
- Crear: `backend/src/main/java/com/devtask/mapper/TaskMapper.java`
- Crear pruebas de servicio, controller y cascada en `backend/src/test/java/com/devtask/`

- [ ] **Paso 1: Escribir primero las pruebas** para CRUD dentro de un proyecto propio, paginación y filtros por estado y prioridad, `sort` limitado a `title`, `dueDate`, `priority`, `status`, `createdAt`, `updatedAt`, cambio de estado, acceso a proyectos o tareas ajenas con `404`, estado/prioridad desconocidos con `400`, `sort` inválido con `400`, UUID inválido con `400` y campo JSON desconocido con `400`.
- [ ] **Paso 2: Escribir primero la prueba de cascada:** crear un proyecto con dos tareas, eliminar el proyecto con `DELETE /api/v1/projects/{id}` y confirmar con el repositorio o consulta directa que ambas tareas ya no existen.
- [ ] **Paso 3: Implementar entidad `Task`, enums `TaskStatus`/`TaskPriority` y repositorio** con consultas paginadas por `projectId` y filtros opcionales; `@Enumerated(EnumType.STRING)`; sin cascada de borrado JPA desde `Task` hacia `Project`.
- [ ] **Paso 4: Implementar `TaskService`** comprobando la propiedad del proyecto en cada operación; al crear, `status` es `TODO` y `priority` por defecto `MEDIUM`; `TaskRequest` solo contiene `title`, `description`, `priority`, `dueDate`; el estado solo cambia con `PATCH /tasks/{id}/status`.
- [ ] **Paso 5: Implementar endpoints** `GET/POST /projects/{projectId}/tasks`, `GET/PUT/DELETE /tasks/{id}` y `PATCH /tasks/{id}/status`; listado con `PageResponse<TaskResponse>`, paginación (`page`, `size` máximo 100) y `sort` por defecto `updatedAt,desc`.
- [ ] **Paso 6: Documentar en Postman** las peticiones de tareas y el cambio de estado.

**Verificación:** las pruebas pasan, incluida la cascada; todas las operaciones sobre tareas o proyectos ajenos responden `404`; `PATCH` actualiza el estado en PostgreSQL; los listados respetan paginación, filtros y lista blanca de ordenación; las restricciones `CHECK` de base de datos están respaldadas por validación de API.

## Fase 9: Desarrollo Angular

**Entregable:** base de la SPA Angular compilable, con servicio de autenticación, interceptor JWT, guard de rutas y sus pruebas escritas primero.

**Archivos previstos:**
- Crear: `frontend/` con Angular standalone, routing y estilos base (`package.json`, `angular.json`, `src/app/app.config.ts`, `src/app/app.routes.ts`, `src/styles.css`)
- Crear: `frontend/proxy.conf.json`
- Crear: `frontend/src/app/core/auth/auth.service.ts`, `auth.models.ts` y `auth.service.spec.ts`
- Crear: `frontend/src/app/core/interceptors/jwt.interceptor.ts` y `jwt.interceptor.spec.ts`
- Crear: `frontend/src/app/core/guards/auth.guard.ts` y `auth.guard.spec.ts`
- Crear: `frontend/src/app/shared/` (layout, cabecera, estados de carga, vacío y error)
- Crear: `frontend/src/app/features/` (estructura inicial de auth, projects, tasks, kanban y dashboard)

- [ ] **Paso 1: Generar la aplicación Angular 22** con la Angular CLI instalada 22.3.1 (comprobar antes `node --version`, `npm --version` y `ng version`; Node.js 24.24.0 y npm 11.21.3 cumplen los `engines` de CLI 22.3.1), sin NgModules, con routing y CSS; confirmar en `frontend/package.json` que Angular es 22.x y TypeScript es 6.0.x (`>=6.0 <6.1`). No instalar Angular CDK todavía; verificar `ng build` y el comando de test generado. Si la verificación de versiones no se pudo completar en la Fase 1, queda confirmada en este paso.
- [ ] **Paso 2: Configurar proxy de desarrollo** `/api` → `http://localhost:8080` sin reescritura y la URL base de API `/api/v1`.
- [ ] **Paso 3: Escribir primero las pruebas del servicio de autenticación** y luego implementarlo con Signals y token en `sessionStorage`: `login()` llama a `POST /api/v1/auth/login` y guarda el token; carga el perfil con `GET /api/v1/auth/me`; `restoreSession()` llama a `/auth/me` si hay token almacenado; `logout()` limpia token y perfil; expone token y usuario (`id`, `name`, `email`, `createdAt`).
- [ ] **Paso 4: Escribir primero las pruebas del interceptor JWT** y luego implementar un `HttpInterceptorFn`: añade `Authorization: Bearer` a las peticiones protegidas; en `401` de `/api/v1/auth/login` o `/api/v1/auth/register` no limpia sesión ni redirige y propaga el error al formulario; en `401` de una petición protegida limpia la sesión y redirige a `/login` una sola vez aunque fallen varias peticiones a la vez; no altera los errores de validación `400` ni sus `fieldErrors`.
- [ ] **Paso 5: Escribir primero las pruebas del guard** y luego implementar `CanActivateFn`: permite la ruta si hay sesión válida (token y perfil cargado o restaurado con `/auth/me`), redirige a `/login` si no hay token y redirige a `/login` si `/auth/me` falla por `401`.
- [ ] **Paso 6: Configurar rutas lazy** `/login`, `/register`, `/projects`, `/projects/:projectId`, `/projects/:projectId/kanban` y `/dashboard`, protegidas con el guard, y crear layout y componentes compartidos.

**Verificación:** el comando de test de Angular pasa incluyendo las pruebas de auth, interceptor y guard; `ng build` compila; sin token una ruta protegida redirige a `/login`; con token válido se llama a `/auth/me` y se accede a la vista; un `401` de login/registro no provoca redirección.

## Fase 10: Integración frontend y backend

**Entregable:** flujo completo de autenticación, perfil, proyectos y tareas funcionando en navegador, con pruebas de formularios y servicios.

**Archivos previstos:**
- Crear: `frontend/src/app/features/auth/login/` y `register/` (componentes, plantillas y `*.spec.ts`)
- Crear: `frontend/src/app/features/projects/projects.service.ts`, `projects.models.ts`, `projects.service.spec.ts` y componentes de lista, detalle y formulario con `*.spec.ts`
- Crear: `frontend/src/app/features/tasks/tasks.service.ts`, `tasks.models.ts`, `tasks.service.spec.ts` y componentes de lista y formulario con `*.spec.ts`

- [ ] **Paso 1: Escribir primero las pruebas de los formularios de registro y login** con Reactive Forms: validaciones de obligatoriedad, email, contraseña 8–64 caracteres y máximo 72 bytes UTF-8; mostrar `fieldErrors` de la API por campo; un `401` de login muestra el mensaje genérico sin redirigir; login exitoso carga el perfil con `/auth/me` y navega a `/projects`.
- [ ] **Paso 2: Escribir primero las pruebas de `ProjectsService` y `TasksService`** y luego implementarlos: proyectos (`GET/POST /api/v1/projects`, `GET/PUT/DELETE /api/v1/projects/{id}` con `page`, `size`, `sort`); tareas (`GET/POST /api/v1/projects/{projectId}/tasks`, `GET/PUT/DELETE /api/v1/tasks/{id}`, `PATCH /api/v1/tasks/{id}/status` con paginación, filtros y ordenación).
- [ ] **Paso 3: Implementar pantallas de registro y login** con formularios reactivos, validaciones, mensajes de error de la API y conexión con `AuthService`; mostrar el perfil del usuario en el layout.
- [ ] **Paso 4: Implementar listado, creación, edición y borrado de proyectos** consumiendo `/api/v1/projects`, con paginación, ordenación permitida y confirmaciones de borrado; añadir pruebas de componentes y formularios.
- [ ] **Paso 5: Implementar listado, creación, edición y borrado de tareas** por proyecto con filtros de estado y prioridad, paginación y ordenación permitida; añadir pruebas de componentes y formularios.
- [ ] **Paso 6: Añadir estados de carga, vacío, error y confirmaciones** de borrado, y verificar la restauración de sesión con `/auth/me` al recargar la pestaña.
- [ ] **Paso 7: Probar el flujo completo** registro → login → `/auth/me` → crear proyecto → crear tarea → editar → borrar con backend y frontend en ejecución.

**Verificación:** las pruebas frontend de formularios y servicios pasan; `ng build` compila; el flujo completo funciona contra la API real; un `401` en petición protegida devuelve al login; los errores de validación se muestran por campo; la sesión se restaura con `/auth/me`.

## Fase 11: Tablero Kanban

**Entregable:** tablero por proyecto con cambio de estado persistente, drag and drop opcional con Angular CDK y pruebas de éxito y rollback.

**Archivos previstos:**
- Crear: `frontend/src/app/features/kanban/` (board, column, card, servicio y `*.spec.ts`)
- Modificar: `frontend/package.json` para añadir `@angular/cdk` en una versión compatible con Angular 22 solo al implementar drag and drop

- [ ] **Paso 1: Escribir primero las pruebas del componente/servicio Kanban:** tres columnas (`TODO`, `IN_PROGRESS`, `DONE`); movimiento exitoso llama a `PATCH /api/v1/tasks/{id}/status` con el nuevo estado y actualiza la señal local; fallo HTTP revierte la tarjeta a su estado anterior y muestra aviso.
- [ ] **Paso 2: Implementar el tablero** con las tres columnas y tarjetas del proyecto.
- [ ] **Paso 3: Añadir arrastrar/soltar con Angular CDK** (añadir e instalar la dependencia compatible solo en esta fase, con autorización) y botones accesibles para mover entre estados.
- [ ] **Paso 4: Conectar el movimiento con `PATCH /tasks/{id}/status`** y el rollback ante error; ejecutar las pruebas.
- [ ] **Paso 5: Probar persistencia** moviendo una tarjeta y recargando la página.

**Verificación:** las pruebas de Kanban pasan incluyendo rollback; `ng build` compila; mover una tarjeta actualiza el estado en PostgreSQL, sobrevive a la recarga y un fallo de red no deja el tablero inconsistente; Angular CDK solo aparece en esta fase.

## Fase 12: Dashboard

**Entregable:** dashboard con métricas reales del usuario, con política de fecha UTC y pruebas de backend y frontend.

**Archivos previstos:**
- Crear: `backend/src/main/java/com/devtask/controller/DashboardController.java`
- Crear: `backend/src/main/java/com/devtask/service/DashboardService.java`
- Crear: `backend/src/main/java/com/devtask/dto/DashboardSummaryResponse.java`
- Crear: `backend/src/main/java/com/devtask/config/TimeConfig.java` (bean `Clock` en UTC)
- Crear pruebas de backend en `backend/src/test/java/com/devtask/`
- Crear: `frontend/src/app/features/dashboard/` (componente, servicio y `*.spec.ts`)

- [ ] **Paso 1: Escribir primero las pruebas del resumen backend** con un `Clock` fijo en UTC: conteos por estado y prioridad, tareas vencidas (`dueDate` anterior a hoy UTC y estado distinto de `DONE`), tareas próximas a vencer (`hoy UTC` hasta `hoy UTC + 7 días` inclusive, estado distinto de `DONE`), exclusión de tareas `DONE`, y solo datos de proyectos propios; incluir casos límite de fecha UTC y usuario ajeno.
- [ ] **Paso 2: Implementar `GET /api/v1/dashboard/summary`** con `DashboardSummaryResponse` y consultas filtradas por propietario; calcular el día actual con `Clock` en UTC.
- [ ] **Paso 3: Escribir primero las pruebas del servicio/componente frontend** y luego implementar la pantalla de dashboard con tarjetas de métricas, estados de carga, error y vacío.
- [ ] **Paso 4: Verificar** que los datos cambian al crear, completar o borrar tareas y proyectos.

**Verificación:** las pruebas backend y frontend pasan; el dashboard refleja datos reales del usuario autenticado sin incluir datos ajenos; vencimientos y próximos vencimientos respetan la política UTC definida.

## Fase 13: Pruebas y seguridad

**Entregable:** suite verde, cobertura de regresión y checklist de seguridad revisada.

**Archivos previstos:**
- Crear: `docs/security-checklist.md`
- Crear: `postman/DevTask.postman_collection.json`
- Ampliar pruebas backend y frontend existentes

- [ ] **Paso 1: Completar pruebas backend** de registro (incluida contraseña >72 bytes UTF-8 y email duplicado normalizado), login, `/auth/me` sin hash, JWT inválido/expirado/ausente, `401`/`403` JSON, propiedad de proyectos y tareas, validaciones (`400`), campos JSON desconocidos, ordenación inválida, cascada de borrado y dashboard; confirmar que las pruebas usan solo `devtask_test`.
- [ ] **Paso 2: Completar pruebas frontend** de auth (incluida restauración con `/auth/me`), interceptor (sin redirección en login/registro, un solo redirect en 401 protegido, errores de validación preservados), guard, formularios de registro y login, servicios de proyectos y tareas y movimiento Kanban con rollback.
- [ ] **Paso 3: Ejecutar la suite backend** con `backend\mvnw.cmd test` y la suite frontend con el comando de test de Angular en modo no interactivo; ambas deben pasar completas.
- [ ] **Paso 4: Revisar seguridad:** IDOR, `401`/`403`/`404` correctos, validación de entrada, CORS, secretos, mensajes de error sin trazas, BCrypt strength 12 y límite de 72 bytes, expiración JWT, `JWT_SECRET` obligatorio, Swagger solo en desarrollo, Actuator solo `health` sin detalles, política stateless, `formLogin` y `httpBasic` deshabilitados, CSRF deshabilitado justificado por uso de Bearer sin cookies y cabeceras básicas.
- [ ] **Paso 5: Revisar dependencias y secretos:** auditar dependencias y documentar el resultado; comprobar que no hay secretos, credenciales ni `.env` en archivos versionados ni en el historial de Git; no actualizar versiones sin autorización.
- [ ] **Paso 6: Completar la colección Postman** con registro, login, `/auth/me`, proyectos, tareas, Kanban y casos de error `400`/`401`/`403`/`404`/`409`.
- [ ] **Paso 7: Comprobar que no se han introducido** Docker, AWS, MongoDB ni microservicios.

**Verificación:** todas las pruebas pasan; la checklist de seguridad está completa; no hay secretos en archivos versionados ni en el historial; Actuator solo expone `health` sin detalles; no aparecen tecnologías descartadas.

## Fase 14: Documentación final

**Entregable:** proyecto reproducible por otra persona.

**Archivos previstos:**
- Crear/actualizar: `README.md`, `docs/architecture.md`, `docs/api.md`, `docs/database.md`, `docs/setup.md`

- [ ] **Paso 1: Actualizar `README.md`** con descripción, stack, requisitos, variables de entorno, puesta en marcha de backend y frontend, configuración de PostgreSQL y bases `devtask`/`devtask_test`, y placeholders para credenciales sin valores reales.
- [ ] **Paso 2: Documentar la arquitectura** con diagrama de componentes, estructura de carpetas, flujo JWT con OAuth2 Resource Server/Nimbus y riesgos aceptados.
- [ ] **Paso 3: Verificar documentación de API y base de datos** contra la implementación final, incluyendo `/auth/me`, DTOs, paginación, listas blancas de ordenación, códigos de error y política UTC.
- [ ] **Paso 4: Añadir capturas o descripción de las pantallas principales** y una guía breve de uso.
- [ ] **Paso 5: Revisar el repositorio** con `git status` y una comprobación desde copia limpia para confirmar que no hay secretos, artefactos ni archivos temporales pendientes y que el proyecto se levanta siguiendo la documentación.

**Verificación:** una persona puede levantar backend y frontend siguiendo `README.md` y `docs/setup.md` sin acceso a información fuera del repositorio; la documentación coincide con todos los endpoints y la implementación final; no aparecen tecnologías descartadas.
