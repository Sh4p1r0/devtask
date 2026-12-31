# DevTask — Configuración del entorno (Fase 1)

- **Fecha de verificación:** 2026-12-31
- **Sistema:** Windows 11, PowerShell 5.1
- **Alcance:** preparación del entorno local de desarrollo. No incluye backend, frontend, migraciones ni código de aplicación.

## 1. Requisitos de instalación

- Windows 11 con PowerShell.
- Git y una cuenta de GitHub para el control de versiones.
- Java 21.
- Node.js 24 y npm compatibles con Angular CLI 22.
- Angular CLI 22.
- PostgreSQL 18, con el servidor local y el cliente `psql`.
- Un editor o IDE (por ejemplo, VS Code o IntelliJ IDEA).
- Para la Fase 4 se usará Maven Wrapper (`mvnw`/`mvnw.cmd`); no se requiere una instalación global de Maven.

No se utiliza Docker, AWS, MongoDB, Testcontainers ni microservicios.

## 2. Versiones detectadas

Comprobaciones reales realizadas en la Fase 1:

| Herramienta | Versión detectada | Detalle |
|---|---|---|
| Git | `2.56.1.windows.2` | `git --version` |
| Java | `21.0.12.1` LTS | `java -version`; compilación 2026-08-18 LTS |
| Node.js | `v24.24.0` | `node --version` |
| npm | `11.21.3` | `npm --version` |
| Angular CLI | `22.3.1` | `ng version`; paquete global `@angular/cli@22.3.1` |
| Cliente `psql` | `18.7` | `C:\Program Files\PostgreSQL\18\bin\psql.exe --version` |
| Servidor PostgreSQL | `18.7` (x86_64-windows, 64-bit) | Consulta SQL `current_setting('server_version')` y `version()`; `server_version_num = 180007` |
| PowerShell | `5.1.26100.6584` | `$PSVersionTable.PSVersion` |

### Versiones instaladas frente a recomendadas

- **Instaladas y verificadas:** Node.js `v24.24.0`, npm `11.21.3`, Angular CLI global `22.3.1` y Java `21.0.12.1`.
- **Angular 22 (framework) y TypeScript `6.0.x`:** todavía no están instalados. Se instalarán localmente en `frontend/` en la Fase 9 con `ng new`. Angular CLI 22.3.1 declara `engines.node` `^22.22.3 || ^24.15.0 || >=26.0.0` y `engines.npm` `^6.11.0 || ^7.5.6 || >=8.0.0`; las versiones instaladas de Node.js y npm cumplen ambos rangos. `@angular/compiler-cli` 22.x exige TypeScript `>=6.0 <6.1`.
- **Spring Boot 4.2.1 y springdoc-openapi 3.3.1:** son las versiones de referencia para la Fase 4, pendientes de configurar y compilar en esa fase. Spring Boot 4.2.1 exige Java 17 o superior y admite hasta Java 27; Java 21 es compatible.
- **SPRING BOOT BOM:** gestiona Flyway `12.11.0` (incluye `flyway-core` y `flyway-database-postgresql`), PostgreSQL Driver `42.7.15`, Spring Framework `7.1.1` y Spring Security `7.2.1`.
- **Angular CDK:** no se instala en esta fase; se añadirá solo en la Fase 11 para el drag and drop del Kanban.

## 3. Herramientas disponibles y faltantes

### Disponibles

- `git`: en el `PATH`.
- `java`: en el `PATH` (Java 21).
- `node` y `npm`: en el `PATH`.
- `ng` (Angular CLI 22.3.1): en el `PATH`.
- PostgreSQL 18 en `C:\Program Files\PostgreSQL\18`: servidor, `psql.exe`, `pg_isready.exe` y `pgAdmin 4`.
- Acceso al repositorio local de DevTask y a GitHub mediante Git.

### Faltantes o fuera del `PATH`

- `psql` **no está en el `PATH`**. Se usa la ruta completa:
  `C:\Program Files\PostgreSQL\18\bin\psql.exe`.
- `pg_isready` tampoco está en el `PATH`; se usa la misma carpeta `bin`.
- Maven global no está instalado. No es necesario: la Fase 4 usará Maven Wrapper.
- Postman no está instalado. No es obligatorio: se usará Swagger UI o `curl` como alternativa, según el plan aprobado.
- El framework Angular y TypeScript local no existen todavía; se crearán en la Fase 9.

## 4. Configuración de PostgreSQL 18

- **Instalación:** `C:\Program Files\PostgreSQL\18`.
- **Directorio de datos:** `C:\Program Files\PostgreSQL\18\data`.
- **Servicio de Windows:** `postgresql-x64-18`.
  - Estado verificado: `Running`.
  - Inicio: `Automatic`.
  - Cuenta del servicio: `NT AUTHORITY\NetworkService`.
- **Puerto:** `5432`, escuchando en `0.0.0.0` y `::`.
- **Estado del servidor:** `pg_isready -h localhost -p 5432` respondió `localhost:5432 - aceptando conexiones`.
- **Versión real del servidor:** `PostgreSQL 18.7 on x86_64-windows, compiled by msvc-19.44.35230, 64-bit`.
- **Autenticación:** las conexiones TCP a `localhost` solicitan contraseña de forma interactiva. No se usan contraseñas en argumentos de comandos ni en variables como `PGPASSWORD`.

Comandos de comprobación:

```powershell
Get-Service postgresql-x64-18
& 'C:\Program Files\PostgreSQL\18\bin\pg_isready.exe' -h localhost -p 5432
& 'C:\Program Files\PostgreSQL\18\bin\psql.exe' --version
```

Si el servicio no estuviera iniciado, iniciarlo desde una PowerShell con permisos de administrador:

```powershell
Start-Service postgresql-x64-18
```

## 5. Creación de las bases devtask y devtask_test

Antes de crear recursos se comprobó que no existían ni el rol `devtask_app` ni las bases `devtask` y `devtask_test`. Se crearon una sola vez y no se borraron ni sobrescribieron recursos existentes.

DDL de referencia (sin contraseñas; ejecutado con un usuario administrador de PostgreSQL):

```sql
CREATE ROLE devtask_app
    LOGIN
    NOSUPERUSER
    NOCREATEDB
    NOCREATEROLE
    NOREPLICATION
    NOBYPASSRLS
    INHERIT;

CREATE DATABASE devtask
    OWNER devtask_app
    ENCODING 'UTF8'
    TEMPLATE template0;

CREATE DATABASE devtask_test
    OWNER devtask_app
    ENCODING 'UTF8'
    TEMPLATE template0;
```

La contraseña de `devtask_app` se estableció mediante el comando interactivo de PostgreSQL `\password devtask_app`, ejecutado en una sesión local de `psql`. La contraseña fue elegida por el usuario y no está escrita en este documento, en scripts, en el historial de comandos ni en el repositorio.

### Estado verificado

| Base | Existe | Propietario | Codificación | Versión del servidor |
|---|---|---|---|---|
| `devtask` | Sí | `devtask_app` | `UTF8` | `18.7` (`180007`) |
| `devtask_test` | Sí | `devtask_app` | `UTF8` | `18.7` (`180007`) |

## 6. Usuario devtask_app y sus privilegios

Atributos verificados mediante consulta SQL conectando como `devtask_app`:

| Atributo / privilegio | Valor verificado |
|---|---|
| `rolcanlogin` (LOGIN) | `true` (`t`) |
| `rolsuper` (SUPERUSER) | `false` (`f`) |
| `rolcreatedb` (CREATEDB) | `false` (`f`) |
| `rolcreaterole` (CREATEROLE) | `false` (`f`) |
| `rolreplication` (REPLICATION) | `false` (`f`) |
| `rolbypassrls` (BYPASSRLS) | `false` (`f`) |
| `rolinherit` (INHERIT) | `true` (`t`) |
| Pertenencia a otros roles | Ninguna (`0` filas en `pg_auth_members`) |
| Propietario de `devtask` | Sí |
| Propietario de `devtask_test` | Sí |
| `CONNECT` en su base | `true` |
| `CREATE` de objetos en su base | `true` |
| `USAGE` y `CREATE` en el esquema `public` | `true` |

Con estos permisos `devtask_app` puede crear y modificar tablas, índices y secuencias en sus dos bases para las futuras migraciones Flyway. No es superusuario y no puede crear bases de datos ni roles.

## 7. Variables de entorno necesarias

Valores de ejemplo y marcadores; **no son credenciales reales**:

| Variable | Ejemplo / marcador | Uso |
|---|---|---|
| `DB_URL` | `jdbc:postgresql://localhost:5432/devtask` | URL JDBC de desarrollo. Para pruebas debe apuntar a `devtask_test`: `jdbc:postgresql://localhost:5432/devtask_test`. |
| `DB_USERNAME` | `devtask_app` | Usuario de aplicación de PostgreSQL. |
| `DB_PASSWORD` | `<contraseña_de_devtask_app>` | Contraseña elegida para `devtask_app`. No guardarla en el repositorio. |
| `JWT_SECRET` | `<secreto_aleatorio_de_al_menos_32_bytes>` | Secreto HMAC-SHA256 obligatorio, sin valor por defecto. Generar al menos 32 bytes aleatorios. |
| `JWT_EXPIRATION_MINUTES` | `60` | Duración del access token; 60 minutos por defecto. |
| `CORS_ALLOWED_ORIGINS` | `http://localhost:4200` | Orígenes permitidos para el frontend en desarrollo. |

## 8. Cómo configurar variables en PowerShell

Configuración recomendada solo para la sesión actual de PowerShell (no persiste secretos en el repositorio ni en el registro de Windows):

```powershell
$env:DB_URL = "jdbc:postgresql://localhost:5432/devtask"
$env:DB_USERNAME = "devtask_app"
$sec = Read-Host "Introduce DB_PASSWORD" -AsSecureString
$env:DB_PASSWORD = [System.Net.NetworkCredential]::new("", $sec).Password
$env:JWT_EXPIRATION_MINUTES = "60"
$env:CORS_ALLOWED_ORIGINS = "http://localhost:4200"

$jwtBytes = New-Object byte[] 48
[System.Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($jwtBytes)
$env:JWT_SECRET = [Convert]::ToBase64String($jwtBytes)

Remove-Variable sec, jwtBytes -ErrorAction SilentlyContinue
```

Para pruebas, cambiar solo en la sesión de pruebas:

```powershell
$env:DB_URL = "jdbc:postgresql://localhost:5432/devtask_test"
```

Notas:

- No usar `setx` con `DB_PASSWORD` o `JWT_SECRET` salvo decisión consciente del usuario; si se persisten en el entorno de Windows, siguen siendo secretos locales y no deben copiarse al repositorio.
- No crear `.env`, `application-local.yml` ni scripts con contraseñas reales dentro del repositorio.
- Las propiedades `JWT_SECRET` y `JWT_EXPIRATION_MINUTES` se consumirán en la Fase 6; en esta fase solo se documentan.

## 9. Cómo conectarse mediante psql

Como `devtask_app` (solicita la contraseña de forma interactiva):

```powershell
$psql = 'C:\Program Files\PostgreSQL\18\bin\psql.exe'

& $psql -h localhost -p 5432 -U devtask_app -d devtask
& $psql -h localhost -p 5432 -U devtask_app -d devtask_test
```

Si se quiere usar `psql` sin ruta completa en la sesión actual:

```powershell
$env:Path = "C:\Program Files\PostgreSQL\18\bin;$env:Path"
psql -h localhost -p 5432 -U devtask_app -d devtask
```

Como administrador (solo para tareas administrativas; pide contraseña interactivamente):

```powershell
& 'C:\Program Files\PostgreSQL\18\bin\psql.exe' -h localhost -p 5432 -U postgres -d postgres
```

Para cambiar o establecer la contraseña de `devtask_app` desde una sesión administrativa de `psql`:

```text
\password devtask_app
```

No escribir la contraseña en el comando, en `PGPASSWORD`, en un archivo `.sql` ni en el repositorio.

## 10. Comandos para verificar el entorno

```powershell
git --version
java -version
node --version
npm --version
$env:NG_CLI_ANALYTICS = "false"
ng version
& 'C:\Program Files\PostgreSQL\18\bin\psql.exe' --version
Get-Service postgresql-x64-18
& 'C:\Program Files\PostgreSQL\18\bin\pg_isready.exe' -h localhost -p 5432
```

Consulta SQL de verificación, ejecutada conectando como `devtask_app` a cada base:

```sql
SELECT current_database() AS database,
       current_user AS connected_role,
       current_setting('server_version') AS server_version,
       current_setting('server_version_num') AS server_version_num;

SELECT rolname, rolsuper, rolinherit, rolcreaterole, rolcreatedb,
       rolcanlogin, rolreplication, rolbypassrls
FROM pg_roles
WHERE rolname = current_user;

SELECT datname, pg_get_userbyid(datdba) AS owner,
       pg_encoding_to_char(encoding) AS encoding
FROM pg_database
WHERE datname = current_database();

SELECT has_database_privilege(current_user, current_database(), 'CONNECT') AS can_connect,
       has_database_privilege(current_user, current_database(), 'CREATE') AS can_create_db_objects,
       has_schema_privilege(current_user, 'public', 'USAGE') AS can_use_public,
       has_schema_privilege(current_user, 'public', 'CREATE') AS can_create_public;
```

Resultado esperado para cada base: `current_user = devtask_app`, `server_version = 18.7`, `rolsuper/rolcreatedb/rolcreaterole/rolreplication/rolbypassrls = f`, `rolcanlogin = t`, propietario `devtask_app`, y todos los privilegios de la última consulta en `t`.

## 11. Diferencias entre la base de desarrollo y la base exclusiva de pruebas

| Aspecto | `devtask` | `devtask_test` |
|---|---|---|
| Uso | Desarrollo local | Pruebas automáticas exclusivamente |
| Perfil de aplicación previsto | Desarrollo | `test` (`application-test.yml`) |
| Datos | Datos locales de desarrollo | Datos de prueba; se limpian o revierten según la prueba |
| Uso en pruebas | **Prohibido** | Obligatorio |
| Migraciones Flyway | Se aplican | También se aplican |
| Paralelismo | No aplica | Sin ejecución paralela de pruebas sobre la misma base |

Regla obligatoria: las pruebas nunca deben apuntar a `devtask`. La configuración de pruebas debe apuntar exclusivamente a `devtask_test` y fallar si la URL no corresponde a esa base.

## 12. Advertencias para no guardar credenciales en GitHub

- No versionar `.env`, `.env.*`, `application-local.yml`, contraseñas, `JWT_SECRET`, tokens ni cadenas de conexión con credenciales reales.
- No escribir contraseñas en scripts, documentación, ejemplos de `README.md`, colecciones Postman ni historial de comandos.
- Usar el `.gitignore` de la raíz y revisar `git status` y `git diff` antes de cada commit.
- Los commits y push los realiza el usuario manualmente.
- Si una credencial se expone accidentalmente, rotarla de inmediato; no basta con borrarla de un commit.
- `JWT_SECRET` debe ser aleatorio y de al menos 32 bytes; no debe tener valor por defecto en el código.

## Estado de la Fase 1

- `.gitignore` creado en la raíz.
- `docs/setup.md` creado.
- PostgreSQL 18.7 verificado como servicio activo y mediante consulta SQL real.
- Bases `devtask` y `devtask_test` creadas y verificadas.
- Usuario `devtask_app` creado con LOGIN y sin privilegios administrativos, propietario de ambas bases.
- Conexiones de `devtask_app` a ambas bases verificadas mediante autenticación interactiva.
- Privilegios de migración verificados sobre ambas bases.
- Sin credenciales ni secretos en el repositorio.
