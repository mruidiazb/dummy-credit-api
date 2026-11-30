# Cómo leer `authorization-model.json`

Este documento explica el modelo de autorización de OpenFGA que usa Dummy Credit. El archivo `authorization-model.json` describe **quién puede realizar qué acciones sobre una solicitud de crédito y bajo qué condiciones**. No contiene solicitudes, usuarios reales, contraseñas ni conexiones a la base de datos.

## Dónde está y cómo se aplica

El modelo está en `src/main/resources/openfga/authorization-model.json`, y esta explicación queda en el mismo directorio. El JSON vive en `resources` porque es un recurso que la aplicación carga al iniciar. El código Java relacionado está en `src/main/java/com/org1129/dummycredit/authorization/`.

`OpenFgaInitialization` lee ese archivo al arrancar, busca o crea el store configurado y publica el modelo si el modelo más reciente no coincide con el archivo. Luego configura el cliente con el identificador del modelo activo y se asegura de que existan las relaciones del equipo comercial. Las relaciones de cada solicitud se escriben durante el flujo de negocio mediante `OpenFgaAuthorizationService`.

La base de datos de OpenFGA guarda stores, modelos y relaciones. La aplicación accede a ellos mediante el SDK de OpenFGA; este JSON no es un script SQL ni una migración Flyway.

## Estructura de primer nivel

### `schema_version`

```json
"schema_version": "1.1"
```

Indica la versión del lenguaje del modelo que OpenFGA debe interpretar. No es la versión de la API Dummy Credit ni la versión del archivo.

### `type_definitions`

Declara los tipos de objetos y las relaciones posibles para cada tipo. Este modelo define `user`, `team` y `credit_request`.

### `conditions`

Define expresiones booleanas que limitan cuándo una relación condicionada concede acceso. Aquí se evalúan el monto, el estado de desembolso y la marca de sospecha.

## Tipos y relaciones

### `user`

Representa una identidad de usuario. En las relaciones se escribe como `user:<username>`, por ejemplo `user:analista1`. Los nombres de usuario deben coincidir con los definidos para la aplicación.

### `team`

Representa un equipo, identificado como `team:<teamId>`.

- `member`: usuario que pertenece al equipo. Al inicio se agregan los tres asesores.
- `supervisor`: usuario que supervisa al equipo. Al inicio se agrega el supervisor.

### `credit_request`

Representa una solicitud, identificada como `credit_request:<id>`. Sus relaciones son:

- `creator`: asesor que creó la solicitud.
- `team`: equipo al que pertenece la solicitud.
- `assigned_risk_analyst`: analista de riesgo asignado. La asignación puede cambiarse; el servicio elimina la relación previa cuando se asigna otro analista.
- `manager`: gerente asociado a la solicitud, condicionado por el monto.
- `auditor`: auditor asociado, condicionado a que la solicitud esté desembolsada.
- `fraud_analyst`: analista de fraude asociado, condicionado a que la solicitud esté marcada como sospechosa.
- `can_approve`, `can_evaluate`, `can_review_fraud` y `can_view`: relaciones calculadas para las comprobaciones de permisos.

En OpenFGA, una relación almacenada (por ejemplo, `analista1` es el analista asignado) es un **tuple**. Una relación calculada (por ejemplo, `can_evaluate`) es una regla derivada de otras relaciones.

## Qué significan las reglas calculadas

### `can_evaluate`

```json
"can_evaluate": { "computedUserset": { "relation": "assigned_risk_analyst" } }
```

Permite evaluar la solicitud a quien tenga la relación `assigned_risk_analyst`.

### `can_approve`

Se calcula desde la relación `manager`. Esa relación solo admite al gerente cuando se cumple `amount_over_50000_usd`. En el código, el monto se expresa en centavos de dólar.

### `can_review_fraud`

Se calcula desde `fraud_analyst`; la relación del analista de fraude está condicionada a que `is_suspicious` sea verdadero.

### `can_view`

Es la unión (cualquiera de estas opciones basta) de los siguientes permisos:

1. Ser el creador.
2. Ser supervisor del equipo asociado a la solicitud.
3. Ser el analista de riesgo asignado.
4. Ser el gerente asociado y cumplir la condición de monto.
5. Ser el auditor asociado y que la solicitud esté desembolsada.
6. Ser el analista de fraude asociado y que la solicitud sea sospechosa.

La regla de supervisor sigue dos pasos: la solicitud pertenece a un equipo (`team`) y el usuario es supervisor de ese equipo (`supervisor`).

## Condiciones del modelo

### Monto: `amount_over_50000_usd`

```text
amount_cents > 5000000
```

`amount_cents` son centavos de dólar; 5.000.000 centavos equivalen a USD 50.000. Por tanto, la condición es estrictamente **mayor** a USD 50.000: un monto exacto de USD 50.000 no la cumple. El servicio envía `amount_cents` como contexto al consultar OpenFGA.

### Desembolso: `request_is_disbursed`

```text
status == "disbursed"
```

El auditor obtiene el permiso condicionado cuando el estado actual de la solicitud es `disbursed`. El servicio envía el estado en el contexto de la comprobación.

### Sospecha: `request_is_suspicious`

```text
is_suspicious
```

La relación de analista de fraude solo aplica si `is_suspicious` es verdadero. La aplicación proporciona este valor como contexto de autorización.

## Ejemplo de una comprobación

Para consultar si `analista1` puede evaluar una solicitud, la aplicación pregunta conceptualmente:

```text
¿Puede user:analista1 hacer can_evaluate sobre credit_request:<id>?
```

OpenFGA sigue `can_evaluate` hasta `assigned_risk_analyst` y responde permitido o denegado. Para `can_view`, evalúa las alternativas descritas arriba y las condiciones que correspondan. La aplicación aplica esa respuesta antes de completar la operación solicitada.

## Qué no decide este archivo

El modelo no crea ni cambia por sí solo el estado de crédito, no evalúa el riesgo financiero, no aprueba automáticamente una solicitud, no valida documentos y no ejecuta desembolsos. Esas acciones pertenecen a la lógica Java y a sus endpoints. El modelo determina las relaciones de autorización que la aplicación consulta para proteger esas acciones.

Tampoco configura usuarios ni contraseñas. Las cuentas de desarrollo se definen en la configuración de autenticación; al iniciar, el código Java utiliza los nombres configurados para crear las relaciones iniciales del equipo.

## Si se modifica el modelo

Haz coincidir los nombres de relaciones y condiciones con los que consulta y escribe el código Java. `OpenFgaInitialization` publica una nueva versión cuando detecta que el archivo y la versión más reciente difieren; los modelos anteriores de OpenFGA permanecen en el store. Por ello, revisa también la configuración del `modelId` y los logs de inicialización al desplegar cambios.

## Estado del material

La documentación del modelo y la charla de JConf Perú 2026 están completas. La presentación final incluye el caso de uso, el modelo, las comprobaciones y la integración Java; consulta [OpenFGA-charla.pptx](../../../../presentaciones/OpenFGA-charla.pptx).
