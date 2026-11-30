# Diccionario de datos — Dummy Credit

Este documento describe en español los datos que guarda la API, los vínculos que consulta OpenFGA y las palabras que se usan en la configuración. La estructura de las tablas de negocio se define en `src/main/resources/db/migration/V1__create_credit_tables.sql`.

## 1. Tabla `credit_requests`

Una fila representa una solicitud de crédito. Las columnas se encuentran en el esquema PostgreSQL `public`.

| Columna | Tipo SQL | ¿Puede ser nula? | Significado |
|---|---|---:|---|
| `id` | `UUID` | No | Identificador único de la solicitud. Se genera en la API. También forma el identificador OpenFGA `credit_request:<id>`. Es la clave primaria. |
| `creator` | `VARCHAR(120)` | No | Nombre de usuario autenticado que creó la solicitud, por ejemplo `asesor1`. Es identidad de la aplicación, no el nombre del cliente solicitante. |
| `team_id` | `VARCHAR(120)` | No | Identificador del equipo comercial al que pertenece la solicitud, por ejemplo `commercial-team-1`. En OpenFGA se representa como `team:<team_id>`. |
| `assigned_risk_analyst` | `VARCHAR(120)` | Sí | Nombre de usuario del analista de riesgo asignado. Nulo mientras no se haya asignado. |
| `amount_cents` | `BIGINT` | No | Importe solicitado expresado en centavos de USD. Ejemplo: `123456` equivale a USD `1.234,56`. La columna debe ser mayor que cero. |
| `status` | `VARCHAR(40)` | No | Estado actual del flujo de crédito. En PostgreSQL se almacena en mayúsculas; la respuesta JSON de la API lo presenta en minúsculas. |
| `suspicious` | `BOOLEAN` | No | Indica si el analista de riesgo marcó el caso como sospechoso. Comienza en `false`; una vez verdadero, el flujo actual no lo vuelve a falso. |
| `created_at` | `TIMESTAMPTZ` | No | Fecha y hora con zona horaria en que se creó la solicitud. |
| `updated_at` | `TIMESTAMPTZ` | No | Fecha y hora con zona horaria de la última transición o modificación. |

### Índices de `credit_requests`

Los índices ayudan a localizar solicitudes con más rapidez:

| Índice | Columna | Uso |
|---|---|---|
| `idx_credit_requests_creator` | `creator` | Buscar solicitudes por asesor creador. |
| `idx_credit_requests_team` | `team_id` | Buscar solicitudes por equipo. |
| `idx_credit_requests_status` | `status` | Buscar solicitudes por etapa del flujo. |
| `idx_credit_requests_risk_analyst` | `assigned_risk_analyst` | Buscar solicitudes de un analista asignado. |

## 2. Tabla `audit_events`

Una fila representa un evento del historial de una solicitud. Los eventos se agregan; la aplicación no modifica eventos anteriores.

| Columna | Tipo SQL | ¿Puede ser nula? | Significado |
|---|---|---:|---|
| `id` | `UUID` | No | Identificador único del evento. Es la clave primaria. |
| `request_id` | `UUID` | No | Identificador de la solicitud relacionada. Es una clave foránea a `credit_requests.id`. |
| `actor_username` | `VARCHAR(120)` | No | Usuario autenticado que produjo la acción. |
| `action` | `VARCHAR(80)` | No | Nombre legible del evento, por ejemplo `REQUEST_CREATED`, `DOCUMENTS_VALIDATED`, `RISK_ASSESSED`, `MANAGER_APPROVED` o `DISBURSED`. |
| `previous_status` | `VARCHAR(40)` | Sí | Estado previo a la acción. Nulo en el evento inicial de creación. Se guarda en mayúsculas. |
| `new_status` | `VARCHAR(40)` | Sí | Estado que quedó después de la acción. Se guarda en mayúsculas. |
| `details` | `TEXT` | No | Texto complementario del evento, como `amountCents=125000` o `accepted=true`. No es una columna JSON y no debe interpretarse como JSON necesariamente. |
| `occurred_at` | `TIMESTAMPTZ` | No | Fecha y hora con zona horaria en que ocurrió el evento. |

El índice `idx_audit_events_request_time` usa `request_id` y `occurred_at` para recuperar el historial de una solicitud en orden cronológico.

## 3. Estados de la solicitud

El estado se persiste en mayúsculas; la API y el contexto enviado a OpenFGA lo expresan en minúsculas.

| Valor almacenado | Valor API/OpenFGA | Significado |
|---|---|---|
| `CREATED` | `created` | Solicitud recién creada. |
| `DOCUMENT_VALIDATION` | `document_validation` | Documentos enviados; operaciones debe validarlos. |
| `RISK_ANALYSIS` | `risk_analysis` | Documentos aceptados; espera evaluación del analista asignado. |
| `APPROVAL` | `approval` | Evaluación positiva con monto mayor a USD 50.000; espera al gerente. |
| `APPROVED` | `approved` | Puede pasar a desembolso. Las solicitudes de hasta USD 50.000 llegan aquí tras evaluación positiva. |
| `DISBURSED` | `disbursed` | Crédito desembolsado. El auditor puede ver la solicitud en este estado. |
| `REJECTED` | `rejected` | Solicitud rechazada por documentos o evaluación de riesgo. |

## 4. Objetos y relaciones OpenFGA

OpenFGA no guarda una copia completa de la solicitud. Guarda el modelo de permisos y tuplas que describen relaciones entre usuarios, equipos y solicitudes.

### Tipos de objeto

| Tipo OpenFGA | Ejemplo de identificador | Representa |
|---|---|---|
| `user` | `user:asesor1` | Una identidad de usuario de Dummy Credit. |
| `team` | `team:commercial-team-1` | Un equipo comercial. |
| `credit_request` | `credit_request:8fa2...` | La solicitud cuyo UUID aparece después de los dos puntos. |

### Relaciones

| Relación | Objeto relacionado | Significado |
|---|---|---|
| `creator` | `credit_request` ← `user` | El usuario creó la solicitud. |
| `team` | `credit_request` ← `team` | La solicitud pertenece al equipo. |
| `member` | `team` ← `user` | El usuario pertenece al equipo. |
| `supervisor` | `team` ← `user` | El usuario supervisa el equipo. |
| `assigned_risk_analyst` | `credit_request` ← `user` | El usuario tiene asignado el análisis de esa solicitud. |
| `manager` | `credit_request` ← `user` condicionado | El gerente se relaciona con la solicitud; la condición exige monto superior a USD 50.000. |
| `auditor` | `credit_request` ← `user` condicionado | El auditor se relaciona con la solicitud; la condición exige estado `disbursed`. |
| `fraud_analyst` | `credit_request` ← `user` condicionado | El analista antifraude se relaciona con la solicitud; la condición exige marca sospechosa verdadera. |
| `can_view` | `credit_request` | Relación calculada que combina creador, supervisor, analista asignado, gerente, auditor y antifraude. |
| `can_evaluate` | `credit_request` | Permiso calculado desde `assigned_risk_analyst`. |
| `can_approve` | `credit_request` | Permiso calculado desde `manager`, sujeto a la condición de monto. |
| `can_review_fraud` | `credit_request` | Relación calculada desde `fraud_analyst`; está definida en el modelo, pero las rutas actuales no la consultan directamente. |

Ejemplo de tupla:

```text
user:asesor1 creator credit_request:8fa2...
```

Se lee: `asesor1` tiene la relación `creator` con esa solicitud.

## 5. Contexto que usa OpenFGA

En cada comprobación, la API envía valores actuales de la solicitud como contexto. El contexto no es una tupla ni una columna adicional: son datos de entrada a la evaluación del permiso.

| Clave del contexto | Tipo | Procedencia | Para qué se usa |
|---|---|---|---|
| `amount_cents` | Entero | `credit_requests.amount_cents` | Evalúa el umbral de aprobación del gerente: `> 5000000`. |
| `status` | Texto | Estado actual convertido a minúsculas | Comprueba que el estado sea `disbursed` para el auditor. |
| `is_suspicious` | Booleano | `credit_requests.suspicious` | Comprueba que el caso esté marcado como sospechoso. |

La API obtiene estos valores de PostgreSQL antes de preguntar a OpenFGA. Así, para autorizar no confía en un importe o estado enviado por el usuario en la petición HTTP.

## 6. Roles HTTP locales

Los roles se definen para las cuentas de desarrollo en `application.yml`; los usuarios y contraseñas efectivos se configuran mediante `.env`.

| Rol de Spring Security | Usuario local predeterminado | Uso principal |
|---|---|---|
| `ADVISOR` | `asesor1`, `asesor2`, `asesor3` | Crear solicitudes y enviar documentos. |
| `SUPERVISOR` | `supervisor1` | Consultar solicitudes relacionadas con su equipo. |
| `RISK_ANALYST` | `analista1` | Evaluar una solicitud que le asignaron. |
| `CREDIT_MANAGER` | `gerente1` | Aprobar solicitudes mayores a USD 50.000. |
| `AUDITOR` | `auditor1` | Consultar solicitudes desembolsadas. |
| `FRAUD_ANALYST` | `fraude1` | Consultar casos sospechosos. |
| `OPERATIONS` | `operaciones1` | Asignar analista, validar documentos y desembolsar. |

Un rol HTTP controla si el usuario puede llamar una ruta. OpenFGA controla, en las rutas integradas, si esa persona tiene la relación necesaria con **esa solicitud**.

## 7. Variables de configuración relacionadas con los datos

| Variable | Uso |
|---|---|
| `SUPABASE_HOST` | Host de Supabase o de su pooler. |
| `SUPABASE_PORT` | Puerto PostgreSQL; la configuración local usa sesión en `5432`. |
| `SUPABASE_DB` | Nombre de la base, normalmente `postgres` en este proyecto. |
| `SUPABASE_USER` | Usuario de conexión, normalmente el usuario del pooler que entrega Supabase. |
| `SUPABASE_PASSWORD` | Contraseña de conexión; solo en el `.env` local. |
| `SPRING_DATASOURCE_URL` | URL JDBC que usa la API; solicita SSL y configura `currentSchema=public`. |
| `SPRING_DATASOURCE_USERNAME` | Usuario JDBC de la API. |
| `OPENFGA_API_URL` | Dirección HTTP del servidor OpenFGA, localmente `http://localhost:8080`. |
| `OPENFGA_STORE_ID` | ID del store de OpenFGA. Se puede dejar vacío para que la inicialización lo busque por nombre o lo cree. |
| `OPENFGA_AUTHORIZATION_MODEL_ID` | ID del modelo deseado. Si no se especifica, la inicialización encuentra o escribe una versión equivalente. |
| `OPENFGA_STORE_NAME` | Nombre usado para encontrar o crear el store. |
| `OPENFGA_TEAM_ID` | Identificador del equipo comercial usado en las relaciones iniciales. |

## 8. Términos técnicos

| Término | En palabras sencillas |
|---|---|
| **API** | Interfaz HTTP que recibe peticiones y devuelve respuestas. |
| **HTTP Basic** | Forma de autenticación en la que el cliente envía usuario y contraseña en cada petición. Se usa aquí para desarrollo. |
| **JDBC** | Interfaz de Java para enviar consultas SQL a PostgreSQL. |
| **HikariCP** | Administrador de un conjunto reutilizable de conexiones JDBC. No almacena los datos. |
| **Flyway** | Herramienta que ejecuta SQL versionado y lleva registro de las migraciones aplicadas por la aplicación. |
| **OpenFGA Migrate** | Comando de OpenFGA que prepara su propio datastore PostgreSQL. No es Flyway. |
| **Supabase** | Servicio administrado que aloja PostgreSQL y expone conexiones directas o mediante pooler. |
| **Pooler de sesión** | Servicio intermedio que reutiliza conexiones a PostgreSQL manteniendo una sesión durante la conexión del cliente. |
| **UUID** | Identificador único de 128 bits que evita depender de números secuenciales para solicitudes y eventos. |
| **Clave primaria** | Columna que identifica de forma única una fila. |
| **Clave foránea** | Columna que apunta a una fila de otra tabla; `audit_events.request_id` apunta a una solicitud. |
| **Índice** | Estructura que acelera búsquedas por ciertas columnas. |
| **Línea base (baseline)** | Punto inicial que Flyway registra cuando encuentra un esquema existente sin historial de Flyway. Aquí se usa versión 0. |
| **Transacción** | Grupo de operaciones SQL que se confirma completo o se revierte completo en PostgreSQL. No incluye automáticamente las llamadas OpenFGA. |
| **requestId** | Identificador de correlación de una petición HTTP; se devuelve en `X-Request-Id` y aparece en logs. No es el UUID de la solicitud de crédito. |

## Archivos fuente relacionados

- Modelo de permisos: `src/main/resources/openfga/authorization-model.fga`.
- Modelo JSON cargado en OpenFGA: `src/main/resources/openfga/authorization-model.json`.
- Estructura de tablas de negocio: `src/main/resources/db/migration/V1__create_credit_tables.sql`.
- Repositorio de reglas: `Specs.md`.
- Diagramas: `diagramas/`.
